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

	private static final int SNAPSHOT_STATS_SIZE = 1000;
	private static final int SNAPSHOT_COLLECTION_INTERVAL_MS = 10;

	private final AbstractConnectionPoolWrapper<?> connectionPool;
	private final int snapshotSize;
	private final LinkedList<DefaultConnectionPoolState> snapshotStatistics = new LinkedList<>();
	private volatile boolean collectSnapshotStatistics = false;
	private final TaskScheduler snapshotStatisticsCollector = TaskScheduler.builder()
					.task(new StatisticsCollector())
					.interval(SNAPSHOT_COLLECTION_INTERVAL_MS, TimeUnit.MILLISECONDS)
					.name("Connection pool counter")
					.build();

	private final AtomicLong connectionsCreated = new AtomicLong();
	private final AtomicLong connectionsDestroyed = new AtomicLong();
	private final AtomicLong connectionRequests = new AtomicLong();
	private final AtomicLong connectionRequestsFailed = new AtomicLong();
	private final AtomicLong checkOutTimeNanoseconds = new AtomicLong();

	DefaultConnectionPoolCounter(AbstractConnectionPoolWrapper<?> connectionPool) {
		this(connectionPool, SNAPSHOT_STATS_SIZE);
	}

	/**
	 * @param connectionPool the connection pool
	 * @param snapshotSize the number of states the snapshot holds
	 */
	DefaultConnectionPoolCounter(AbstractConnectionPoolWrapper<?> connectionPool, int snapshotSize) {
		this.connectionPool = connectionPool;
		this.snapshotSize = snapshotSize;
	}

	boolean isCollectSnapshotStatistics() {
		return collectSnapshotStatistics;
	}

	void setCollectSnapshotStatistics(boolean collectSnapshotStatistics) {
		synchronized (snapshotStatistics) {
			if (this.collectSnapshotStatistics == collectSnapshotStatistics) {
				return;
			}
			if (collectSnapshotStatistics) {
				IntStream.range(0, snapshotSize).forEach(i -> snapshotStatistics.add(new DefaultConnectionPoolState()));
				snapshotStatisticsCollector.start();
			}
			else {
				snapshotStatisticsCollector.stop();
				snapshotStatistics.clear();
			}
			this.collectSnapshotStatistics = collectSnapshotStatistics;
		}
	}

	void addCheckOutTime(long nanoseconds) {
		checkOutTimeNanoseconds.addAndGet(nanoseconds);
	}

	void incrementConnectionsDestroyedCounter() {
		connectionsDestroyed.incrementAndGet();
	}

	void incrementConnectionsCreatedCounter() {
		connectionsCreated.incrementAndGet();
	}

	void incrementFailedRequestCounter() {
		connectionRequestsFailed.incrementAndGet();
	}

	void incrementRequestCounter() {
		connectionRequests.incrementAndGet();
	}

	ConnectionPoolStatistics collectStatistics(long since) {
		DefaultConnectionPoolStatistics statistics = new DefaultConnectionPoolStatistics();
		statistics.timestamp(System.currentTimeMillis());
		statistics.available(connectionPool.available());
		statistics.inUse(connectionPool.inUse());
		statistics.created(connectionsCreated.get());
		statistics.destroyed(connectionsDestroyed.get());
		statistics.requests(connectionRequests.get());
		statistics.failedRequests(connectionRequestsFailed.get());
		statistics.checkOutTime(TimeUnit.NANOSECONDS.toMicros(checkOutTimeNanoseconds.get()));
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

	/**
	 * Cleans up resources associated with statistics collection.
	 * Should be called when the connection pool is closed to prevent resource leaks.
	 */
	void close() {
		snapshotStatisticsCollector.stop();
		synchronized (snapshotStatistics) {
			snapshotStatistics.clear();
		}
	}

	private final class StatisticsCollector implements TaskScheduler.Task {

		/**
		 * Adds the current state of the pool to the snapshot connection pool log
		 */
		@Override
		public void execute() {
			synchronized (snapshotStatistics) {
				snapshotStatistics.addLast(connectionPool.updateState(snapshotStatistics.removeFirst()));
			}
		}
	}
}
