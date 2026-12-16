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
package is.codion.framework.db.http;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class WatchdogTest {

	@Test
	void blockedAbort() throws InterruptedException {
		// An abort blocking, as a desktop JVM's HttpURLConnection disconnecting a TLS connection does, waiting for the
		// stalled write's lock, leaves the other watchdogs working
		CountDownLatch aborting = new CountDownLatch(1);
		CountDownLatch released = new CountDownLatch(1);
		try (Watchdog blocked = new Watchdog(50, () -> {
			aborting.countDown();
			try {
				released.await();
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		})) {
			blocked.blocking();
			assertTrue(aborting.await(10, SECONDS));
			CountDownLatch aborted = new CountDownLatch(1);
			try (Watchdog watchdog = new Watchdog(50, aborted::countDown)) {
				watchdog.blocking();
				assertTrue(aborted.await(10, SECONDS));
				assertTrue(watchdog.stalled());
			}
		}
		finally {
			released.countDown();
		}
	}
}
