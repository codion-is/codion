/*
 * This file is part of Codion.
 *
 * Codion is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Codion is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Codion.  If not, see <https://www.gnu.org/licenses/>.
 *
 * Copyright (c) 2010 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.tools.monitor.model;

import is.codion.common.db.pool.ConnectionPoolState;
import is.codion.common.db.pool.ConnectionPoolStatistics;
import is.codion.common.db.pool.ConnectionPoolWrapper;
import is.codion.common.reactive.event.Event;
import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.scheduler.TaskScheduler;

import org.jfree.data.xy.XYDataset;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.SwingUtilities;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static java.util.Objects.requireNonNull;

/**
 * A ConnectionPoolMonitor.
 * <p>The rates and the average check-out time charted are derived from two consecutive readings of the pool's
 * cumulative statistics, over this monitor's own update interval.
 * <p>The statistics are read on the update thread, and the chart datasets and {@link #connectionPoolStatistics()}
 * updated on the Event Dispatch Thread, {@link #statisticsUpdated()} notified there once they have been.
 */
public final class ConnectionPoolMonitor {

	private static final Logger LOG = LoggerFactory.getLogger(ConnectionPoolMonitor.class);

	private static final double THOUSAND = 1_000d;

	private final Event statisticsUpdated = Event.event();

	private final String username;
	private final ConnectionPoolWrapper connectionPool;
	private volatile @Nullable ConnectionPoolStatistics poolStatistics;
	private volatile @Nullable ConnectionPoolStatistics resetStatistics;
	private @Nullable ConnectionPoolStatistics previousStatistics;

	private final Value<Integer> pooledConnectionTimeoutValue;
	private final Value<Integer> pooledCleanupIntervalValue;
	private final Value<Integer> minimumPoolSizeValue;
	private final Value<Integer> maximumPoolSizeValue;
	private final Value<Integer> maximumValue;
	private final State collectSnapshotStatisticsState;

	private final XYSeries poolSizeSeries = new XYSeries("Size");
	private final XYSeries minimumPoolSizeSeries = new XYSeries("Min. size");
	private final XYSeries maximumPoolSizeSeries = new XYSeries("Max. size");
	private final XYSeries inPoolSeries = new XYSeries("Available");
	private final XYSeries inUseSeries = new XYSeries("In use");
	private final XYSeriesCollection snapshotStatisticsCollection = new XYSeriesCollection();
	private final XYSeriesCollection statisticsCollection = new XYSeriesCollection();
	private final XYSeries failedRequestsPerSecond = new XYSeries("Failed requests/sec");
	private final XYSeries connectionRequestsPerSecond = new XYSeries("Requests/sec");
	private final XYSeriesCollection connectionRequestsPerSecondCollection = new XYSeriesCollection();
	private final XYSeries averageTime = new XYSeries("Average check out time (μs)");
	private final XYSeriesCollection checkOutTimeCollection = new XYSeriesCollection();

	private final TaskScheduler updateScheduler;

	private long lastStatisticsUpdateTime = 0;

	/**
	 * Instantiates a new {@link ConnectionPoolMonitor}
	 * @param connectionPool the connection pool to monitor
	 * @param updateRate the initial statistics update rate in seconds
	 */
	public ConnectionPoolMonitor(ConnectionPoolWrapper connectionPool, int updateRate) {
		this.username = requireNonNull(connectionPool).user().username();
		this.connectionPool = connectionPool;
		this.pooledConnectionTimeoutValue = Value.builder()
						.nonNull(0)
						.value(connectionPool.idleTimeout())
						.consumer(connectionPool::idleTimeout)
						.build();
		this.pooledCleanupIntervalValue = Value.builder()
						.nonNull(0)
						.value(connectionPool.cleanupInterval())
						.consumer(connectionPool::cleanupInterval)
						.build();
		this.minimumPoolSizeValue = Value.builder()
						.nonNull(0)
						.value(connectionPool.minimumPoolSize())
						.consumer(connectionPool::minimumPoolSize)
						.build();
		this.maximumPoolSizeValue = Value.builder()
						.nonNull(0)
						.value(connectionPool.maximumPoolSize())
						.consumer(connectionPool::maximumPoolSize)
						.build();
		this.maximumValue = Value.builder()
						.nonNull(0)
						.value(connectionPool.maximumCheckOutTime())
						.consumer(connectionPool::maximumCheckOutTime)
						.build();
		this.collectSnapshotStatisticsState = State.state(connectionPool.collectSnapshotStatistics());
		this.collectSnapshotStatisticsState.addConsumer(connectionPool::collectSnapshotStatistics);

		this.statisticsCollection.addSeries(inPoolSeries);
		this.statisticsCollection.addSeries(inUseSeries);
		this.statisticsCollection.addSeries(poolSizeSeries);
		this.statisticsCollection.addSeries(minimumPoolSizeSeries);
		this.statisticsCollection.addSeries(maximumPoolSizeSeries);
		this.connectionRequestsPerSecondCollection.addSeries(connectionRequestsPerSecond);
		this.connectionRequestsPerSecondCollection.addSeries(failedRequestsPerSecond);
		this.checkOutTimeCollection.addSeries(averageTime);
		this.updateScheduler = TaskScheduler.builder()
						.task(this::doUpdateStatistics)
						.interval(updateRate, TimeUnit.SECONDS)
						.start();
	}

	/**
	 * @return the user the connection pool is based on
	 */
	public String username() {
		return username;
	}

	/**
	 * @return the latest pool statistics, null before the first update
	 */
	public @Nullable ConnectionPoolStatistics connectionPoolStatistics() {
		return poolStatistics;
	}

	/**
	 * @return the pool's counts since this monitor's last {@link #resetStatistics()}, or since the pool's creation
	 */
	public Counts counts() {
		ConnectionPoolStatistics statistics = poolStatistics;
		if (statistics == null) {
			return new DefaultCounts(0, 0, 0, 0, null);
		}
		ConnectionPoolStatistics reset = resetStatistics;
		if (reset == null) {
			return new DefaultCounts(statistics.requests(), statistics.failedRequests(),
							statistics.created(), statistics.destroyed(), null);
		}

		return new DefaultCounts(statistics.requests() - reset.requests(),
						statistics.failedRequests() - reset.failedRequests(),
						statistics.created() - reset.created(),
						statistics.destroyed() - reset.destroyed(),
						Instant.ofEpochMilli(reset.timestamp()));
	}

	/**
	 * @return the pool connection timeout in milliseconds
	 */
	public Value<Integer> pooledConnectionTimeout() {
		return pooledConnectionTimeoutValue;
	}

	/**
	 * @return the pool maintenance interval in seconds
	 */
	public Value<Integer> poolCleanupInterval() {
		return pooledCleanupIntervalValue;
	}

	/**
	 * @return the minimum pool size to maintain
	 */
	public Value<Integer> minimumPoolSize() {
		return minimumPoolSizeValue;
	}

	/**
	 * @return the maximum allowed pool size
	 */
	public Value<Integer> maximumPoolSize() {
		return maximumPoolSizeValue;
	}

	/**
	 * @return the maximum wait time for a connection
	 */
	public Value<Integer> maximumCheckOutTime() {
		return maximumValue;
	}

	/**
	 * @return true if the graph datasets contain data
	 */
	public boolean datasetContainsData() {
		return snapshotStatisticsCollection.getSeriesCount() > 0
						&& snapshotStatisticsCollection.getSeries(0).getItemCount() > 0
						&& snapshotStatisticsCollection.getSeries(1).getItemCount() > 0;
	}

	/**
	 * @return the dataset for snapshot pool stats
	 */
	public XYDataset snapshotDataset() {
		XYSeriesCollection poolDataset = new XYSeriesCollection();
		poolDataset.addSeries(snapshotStatisticsCollection.getSeries(0));
		poolDataset.addSeries(snapshotStatisticsCollection.getSeries(1));
		poolDataset.addSeries(snapshotStatisticsCollection.getSeries(2));

		return poolDataset;
	}

	/**
	 * @return the dataset for the number of connections in the pool
	 */
	public XYDataset inPoolDataset() {
		return statisticsCollection;
	}

	/**
	 * @return the dataset for the number of connection requests per second
	 */
	public XYDataset requestsPerSecondDataset() {
		return connectionRequestsPerSecondCollection;
	}

	/**
	 * @return the dataset for the average connection check out time
	 */
	public XYDataset checkOutTimeDataset() {
		return checkOutTimeCollection;
	}

	/**
	 * Resets this monitor's {@link #counts()}, which then run from the latest statistics. The pool's own
	 * statistics are not affected, nor what any other reader sees.
	 */
	public void resetStatistics() {
		resetStatistics = poolStatistics;
	}

	/**
	 * Clears all graph data sets
	 */
	public void clearStatistics() {
		inPoolSeries.clear();
		inUseSeries.clear();
		connectionRequestsPerSecond.clear();
		failedRequestsPerSecond.clear();
		poolSizeSeries.clear();
		minimumPoolSizeSeries.clear();
		maximumPoolSizeSeries.clear();
		averageTime.clear();
	}

	/**
	 * @return the {@link State} controlling whether snapshot statistics are collected
	 */
	public State collectSnapshotStatistics() {
		return collectSnapshotStatisticsState;
	}

	/**
	 * Notified on the Event Dispatch Thread, once the chart datasets have been updated.
	 * @return a sensor notified each time the statistics are updated
	 */
	public Sensor statisticsUpdated() {
		return statisticsUpdated.sensor();
	}

	/**
	 * @return the {@link Value} controlling the update interval
	 */
	public Value<Integer> updateInterval() {
		return updateScheduler.interval();
	}

	/**
	 * Shuts down this pool monitor
	 */
	public void shutdown() {
		updateScheduler.stop();
	}

	private void doUpdateStatistics() {
		try {
			updateStatistics();
		}
		catch (Exception e) {
			LOG.error("Error while updating connection pool statistics", e);
		}
	}

	private void updateStatistics() {
		ConnectionPoolStatistics statistics = connectionPool.statistics(lastStatisticsUpdateTime);
		ConnectionPoolStatistics previous = previousStatistics;
		previousStatistics = statistics;
		lastStatisticsUpdateTime = statistics.timestamp();
		int minimumPoolSize = connectionPool.minimumPoolSize();
		int maximumPoolSize = connectionPool.maximumPoolSize();
		pooledConnectionTimeoutValue.set(connectionPool.idleTimeout());
		pooledCleanupIntervalValue.set(connectionPool.cleanupInterval());
		minimumPoolSizeValue.set(minimumPoolSize);
		maximumPoolSizeValue.set(maximumPoolSize);
		maximumValue.set(connectionPool.maximumCheckOutTime());
		SwingUtilities.invokeLater(() -> addStatistics(previous, statistics, minimumPoolSize, maximumPoolSize));
	}

	private void addStatistics(@Nullable ConnectionPoolStatistics previous, ConnectionPoolStatistics statistics,
														 int minimumPoolSize, int maximumPoolSize) {
		poolStatistics = statistics;
		long timestamp = statistics.timestamp();
		poolSizeSeries.add(timestamp, statistics.size());
		minimumPoolSizeSeries.add(timestamp, minimumPoolSize);
		maximumPoolSizeSeries.add(timestamp, maximumPoolSize);
		inPoolSeries.add(timestamp, statistics.available());
		inUseSeries.add(timestamp, statistics.inUse());
		if (previous != null) {
			addRates(previous, statistics);
		}
		List<ConnectionPoolState> snapshotStatistics = statistics.snapshot();
		if (!snapshotStatistics.isEmpty()) {
			XYSeries snapshotSizeSeries = new XYSeries("Size");
			XYSeries snapshotInUseSeries = new XYSeries("In use");
			XYSeries snapshotWaitingSeries = new XYSeries("Waiting");
			for (ConnectionPoolState inPool : snapshotStatistics) {
				snapshotSizeSeries.add(inPool.timestamp(), inPool.size());
				snapshotInUseSeries.add(inPool.timestamp(), inPool.inUse());
				snapshotWaitingSeries.add(inPool.timestamp(), inPool.waiting());
			}

			this.snapshotStatisticsCollection.removeAllSeries();
			this.snapshotStatisticsCollection.addSeries(snapshotSizeSeries);
			this.snapshotStatisticsCollection.addSeries(snapshotInUseSeries);
			this.snapshotStatisticsCollection.addSeries(snapshotWaitingSeries);
		}
		statisticsUpdated.run();
	}

	private void addRates(ConnectionPoolStatistics previous, ConnectionPoolStatistics current) {
		double seconds = (current.timestamp() - previous.timestamp()) / THOUSAND;
		if (seconds > 0) {
			long timestamp = current.timestamp();
			long requests = current.requests() - previous.requests();
			connectionRequestsPerSecond.add(timestamp, requests / seconds);
			failedRequestsPerSecond.add(timestamp, (current.failedRequests() - previous.failedRequests()) / seconds);
			averageTime.add(timestamp, requests == 0 ? 0 : (current.checkOutTime() - previous.checkOutTime()) / (double) requests);
		}
	}

	/**
	 * The pool's counts since a monitor's last reset, or since the pool's creation.
	 * @see #counts()
	 */
	public interface Counts {

		/**
		 * @return the number of connection requests, failed ones included
		 */
		long requests();

		/**
		 * @return the number of failed connection requests
		 */
		long failedRequests();

		/**
		 * @return the number of connections created
		 */
		long created();

		/**
		 * @return the number of connections destroyed
		 */
		long destroyed();

		/**
		 * @return the time of the monitor's last reset, an empty Optional if the counts run from the pool's creation
		 */
		Optional<Instant> since();
	}

	private static final class DefaultCounts implements Counts {

		private final long requests;
		private final long failedRequests;
		private final long created;
		private final long destroyed;
		private final @Nullable Instant since;

		private DefaultCounts(long requests, long failedRequests, long created, long destroyed, @Nullable Instant since) {
			this.requests = requests;
			this.failedRequests = failedRequests;
			this.created = created;
			this.destroyed = destroyed;
			this.since = since;
		}

		@Override
		public long requests() {
			return requests;
		}

		@Override
		public long failedRequests() {
			return failedRequests;
		}

		@Override
		public long created() {
			return created;
		}

		@Override
		public long destroyed() {
			return destroyed;
		}

		@Override
		public Optional<Instant> since() {
			return Optional.ofNullable(since);
		}
	}
}
