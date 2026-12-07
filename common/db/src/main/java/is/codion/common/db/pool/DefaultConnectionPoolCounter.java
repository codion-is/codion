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
 * Copyright (c) 2013 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.db.pool;

import is.codion.common.utilities.scheduler.TaskScheduler;

import java.util.LinkedList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import static java.util.stream.Collectors.toList;

/**
 * A connection pool statistics collector.
 */
final class DefaultConnectionPoolCounter {

	private static final double THOUSAND = 1000d;
	private static final int SNAPSHOT_STATS_SIZE = 1000;
	private static final int SNAPSHOT_COLLECTION_INTERVAL_MS = 10;
	private static final int CHECK_OUT_TIMES_MAX_SIZE = 10000;

	private final AbstractConnectionPoolWrapper<?> connectionPool;
	private final LinkedList<Integer> checkOutTimes = new LinkedList<>();
	private final LinkedList<DefaultConnectionPoolState> snapshotStatistics = new LinkedList<>();
	private volatile boolean collectSnapshotStatistics = false;
	private volatile boolean collectCheckOutTimes = false;
	private final TaskScheduler snapshotStatisticsCollector = TaskScheduler.builder()
					.task(new StatisticsCollector())
					.interval(SNAPSHOT_COLLECTION_INTERVAL_MS, TimeUnit.MILLISECONDS)
					.name("Connection pool counter")
					.build();

	private final AtomicLong resetDate = new AtomicLong(System.currentTimeMillis());
	private final AtomicLong requestsPerSecondTime = new AtomicLong(resetDate.get());
	private final AtomicLong connectionsCreated = new AtomicLong();
	private final AtomicLong connectionsDestroyed = new AtomicLong();
	private final AtomicLong connectionRequests = new AtomicLong();
	// counted between collections, which may be far apart where nothing monitors the pool
	private final AtomicLong requestsPerSecondCounter = new AtomicLong();
	private final AtomicLong connectionRequestsFailed = new AtomicLong();
	private final AtomicLong requestsFailedPerSecondCounter = new AtomicLong();

	DefaultConnectionPoolCounter(AbstractConnectionPoolWrapper<?> connectionPool) {
		this.connectionPool = connectionPool;
	}

	boolean isCollectSnapshotStatistics() {
		return collectSnapshotStatistics;
	}

	void setCollectSnapshotStatistics(boolean collectSnapshotStatistics) {
		synchronized (snapshotStatistics) {
			if (collectSnapshotStatistics) {
				IntStream.range(0, SNAPSHOT_STATS_SIZE).forEach(i -> snapshotStatistics.add(new DefaultConnectionPoolState()));
				snapshotStatisticsCollector.start();
			}
			else {
				snapshotStatisticsCollector.stop();
				snapshotStatistics.clear();
			}
			this.collectSnapshotStatistics = collectSnapshotStatistics;
		}
	}

	boolean isCollectCheckOutTimes() {
		return collectCheckOutTimes;
	}

	void setCollectCheckOutTimes(boolean collectCheckOutTimes) {
		synchronized (checkOutTimes) {
			if (!collectCheckOutTimes) {
				checkOutTimes.clear();
			}
			this.collectCheckOutTimes = collectCheckOutTimes;
		}
	}

	void addCheckOutTime(int time) {
		if (collectCheckOutTimes) {
			synchronized (checkOutTimes) {
				checkOutTimes.add(time);
				if (checkOutTimes.size() > CHECK_OUT_TIMES_MAX_SIZE) {
					checkOutTimes.removeFirst();
				}
			}
		}
	}

	void incrementConnectionsDestroyedCounter() {
		connectionsDestroyed.incrementAndGet();
	}

	void incrementConnectionsCreatedCounter() {
		connectionsCreated.incrementAndGet();
	}

	void incrementFailedRequestCounter() {
		connectionRequestsFailed.incrementAndGet();
		requestsFailedPerSecondCounter.incrementAndGet();
	}

	void incrementRequestCounter() {
		connectionRequests.incrementAndGet();
		requestsPerSecondCounter.incrementAndGet();
	}

	void resetStatistics() {
		connectionsCreated.set(0);
		connectionsDestroyed.set(0);
		connectionRequests.set(0);
		connectionRequestsFailed.set(0);
		requestsPerSecondCounter.set(0);
		requestsFailedPerSecondCounter.set(0);
		requestsPerSecondTime.set(System.currentTimeMillis());
		synchronized (checkOutTimes) {
			checkOutTimes.clear();
		}
		resetDate.set(System.currentTimeMillis());
	}

	ConnectionPoolStatistics collectStatistics(long since) {
		DefaultConnectionPoolStatistics statistics = new DefaultConnectionPoolStatistics();
		long current = System.currentTimeMillis();
		statistics.timestamp(current);
		statistics.resetTime(resetDate.get());
		statistics.available(connectionPool.available());
		statistics.inUse(connectionPool.inUse());
		statistics.created(connectionsCreated.get());
		statistics.destroyed(connectionsDestroyed.get());
		statistics.requests(connectionRequests.get());
		statistics.failedRequests(connectionRequestsFailed.get());
		double seconds = (current - requestsPerSecondTime.getAndSet(current)) / THOUSAND;
		if (seconds > 0) {
			statistics.requestsPerSecond((int) (requestsPerSecondCounter.getAndSet(0) / seconds));
			statistics.failedRequestsPerSecond((int) (requestsFailedPerSecondCounter.getAndSet(0) / seconds));
		}
		populateCheckOutTime(statistics);
		if (collectSnapshotStatistics && since >= 0) {
			synchronized (snapshotStatistics) {
				statistics.snapshot(snapshotStatistics.stream()
								.filter(state -> state.timestamp() > 0 && state.timestamp() >= since)
								.map(DefaultConnectionPoolState::new)
								.collect(toList()));
			}
		}

		return statistics;
	}

	private void populateCheckOutTime(DefaultConnectionPoolStatistics statistics) {
		long total = 0;
		int min = -1;
		int max = -1;
		synchronized (checkOutTimes) {
			if (checkOutTimes.isEmpty()) {
				return;
			}
			for (Integer time : checkOutTimes) {
				total += time;
				if (min == -1) {
					min = time;
					max = time;
				}
				else {
					min = Math.min(min, time);
					max = Math.max(max, time);
				}
			}
			statistics.averageTime((int) (total / checkOutTimes.size()));
			statistics.minimumTime(min);
			statistics.maximumTime(max);
			checkOutTimes.clear();
		}
	}

	/**
	 * Cleans up resources associated with statistics collection.
	 * Should be called when the connection pool is closed to prevent resource leaks.
	 */
	void close() {
		snapshotStatisticsCollector.stop();
		synchronized (snapshotStatistics) {
			snapshotStatistics.clear();
		}
		synchronized (checkOutTimes) {
			checkOutTimes.clear();
		}
	}

	private final class StatisticsCollector implements Runnable {

		/**
		 * Adds the current state of the pool to the snapshot connection pool log
		 */
		@Override
		public void run() {
			synchronized (snapshotStatistics) {
				snapshotStatistics.addLast(connectionPool.updateState(snapshotStatistics.removeFirst()));
			}
		}
	}
}
