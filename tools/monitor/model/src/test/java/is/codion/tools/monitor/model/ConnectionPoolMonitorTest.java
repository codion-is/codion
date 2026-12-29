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
 * Copyright (c) 2026, Björn Darri Sigurðsson.
 */
package is.codion.tools.monitor.model;

import is.codion.common.db.pool.ConnectionPoolState;
import is.codion.common.db.pool.ConnectionPoolStatistics;
import is.codion.common.db.pool.ConnectionPoolWrapper;
import is.codion.common.utilities.user.User;

import org.jfree.data.xy.XYDataset;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.lang.reflect.InvocationTargetException;
import java.sql.Connection;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

public final class ConnectionPoolMonitorTest {

	@Test
	void ratesFromTwoReadings() throws InterruptedException, InvocationTargetException {
		// two seconds apart: 100 requests, 4 of them failed, 5,000 microseconds spent checking out
		StubPool pool = new StubPool(asList(
						new Statistics(1_000, 10, 1, 2_000),
						new Statistics(3_000, 110, 5, 7_000)));
		ConnectionPoolMonitor monitor = new ConnectionPoolMonitor(pool, 1);
		List<Boolean> notifiedOnEdt = new CopyOnWriteArrayList<>();
		monitor.statisticsUpdated().addListener(() -> notifiedOnEdt.add(SwingUtilities.isEventDispatchThread()));
		try {
			XYDataset requests = monitor.requestsPerSecondDataset();
			long timeout = System.currentTimeMillis() + 5_000;
			while (requests.getItemCount(0) == 0 && System.currentTimeMillis() < timeout) {
				Thread.sleep(50);
			}
			// the datasets are updated on the Event Dispatch Thread, wait for the update in progress
			SwingUtilities.invokeAndWait(() -> {});
			assertFalse(notifiedOnEdt.isEmpty());
			assertFalse(notifiedOnEdt.contains(false));
			assertEquals(1, requests.getItemCount(0));
			assertEquals(3_000, requests.getXValue(0, 0));
			assertEquals(50, requests.getYValue(0, 0));
			assertEquals(2, requests.getYValue(1, 0));
			assertEquals(50, monitor.checkOutTimeDataset().getYValue(0, 0));

			ConnectionPoolMonitor.Counts counts = monitor.counts();
			assertEquals(110, counts.requests());
			assertEquals(5, counts.failedRequests());
			assertFalse(counts.since().isPresent());
			// the reset is the monitor's own, counting from the latest reading
			monitor.resetStatistics();
			counts = monitor.counts();
			assertEquals(0, counts.requests());
			assertEquals(0, counts.failedRequests());
			assertEquals(3_000, counts.since().orElseThrow(IllegalStateException::new).toEpochMilli());
		}
		finally {
			monitor.shutdown();
		}
	}

	@Test
	void updatedAfterFailedReading() throws InterruptedException, InvocationTargetException {
		// the second reading fails, as when there is no connection to the server
		StubPool pool = new StubPool(asList(
						new Statistics(1_000, 10, 1, 2_000),
						null,
						new Statistics(3_000, 110, 5, 7_000)));
		ConnectionPoolMonitor monitor = new ConnectionPoolMonitor(pool, 1);
		try {
			XYDataset requests = monitor.requestsPerSecondDataset();
			long timeout = System.currentTimeMillis() + 5_000;
			while (requests.getItemCount(0) == 0 && System.currentTimeMillis() < timeout) {
				Thread.sleep(50);
			}
			SwingUtilities.invokeAndWait(() -> {});
			assertEquals(1, requests.getItemCount(0));
			assertEquals(50, requests.getYValue(0, 0));
		}
		finally {
			monitor.shutdown();
		}
	}

	private static final class StubPool implements ConnectionPoolWrapper {

		private final Deque<Statistics> statistics;

		private Statistics latest;

		private StubPool(List<Statistics> statistics) {
			this.statistics = new LinkedList<>(statistics);
			this.latest = this.statistics.peekFirst();
		}

		@Override
		public synchronized ConnectionPoolStatistics statistics(long since) {
			if (!statistics.isEmpty()) {
				Statistics next = statistics.removeFirst();
				if (next == null) {
					throw new RuntimeException("No connection");
				}
				latest = next;
			}

			return latest;
		}

		@Override
		public Connection connection(User user) {
			throw new UnsupportedOperationException();
		}

		@Override
		public User user() {
			return User.user("scott");
		}

		@Override
		public void close() {}

		@Override
		public boolean collectSnapshotStatistics() {
			return false;
		}

		@Override
		public void collectSnapshotStatistics(boolean collectSnapshotStatistics) {}

		@Override
		public int cleanupInterval() {
			return 0;
		}

		@Override
		public void cleanupInterval(int poolCleanupInterval) {}

		@Override
		public int idleTimeout() {
			return 0;
		}

		@Override
		public void idleTimeout(int idleTimeout) {}

		@Override
		public int minimumPoolSize() {
			return 0;
		}

		@Override
		public void minimumPoolSize(int minimumPoolSize) {}

		@Override
		public int maximumPoolSize() {
			return 0;
		}

		@Override
		public void maximumPoolSize(int maximumPoolSize) {}

		@Override
		public int maximumCheckOutTime() {
			return 0;
		}

		@Override
		public void maximumCheckOutTime(int maximumCheckOutTime) {}
	}

	private static final class Statistics implements ConnectionPoolStatistics {

		private final long timestamp;
		private final long requests;
		private final long failedRequests;
		private final long checkOutTime;

		private Statistics(long timestamp, long requests, long failedRequests, long checkOutTime) {
			this.timestamp = timestamp;
			this.requests = requests;
			this.failedRequests = failedRequests;
			this.checkOutTime = checkOutTime;
		}

		@Override
		public List<ConnectionPoolState> snapshot() {
			return Collections.emptyList();
		}

		@Override
		public int size() {
			return 0;
		}

		@Override
		public int available() {
			return 0;
		}

		@Override
		public int inUse() {
			return 0;
		}

		@Override
		public long timestamp() {
			return timestamp;
		}

		@Override
		public long created() {
			return 0;
		}

		@Override
		public long destroyed() {
			return 0;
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
		public long checkOutTime() {
			return checkOutTime;
		}
	}
}
