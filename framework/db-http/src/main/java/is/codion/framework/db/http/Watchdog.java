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

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;

import static java.util.concurrent.TimeUnit.MILLISECONDS;

/**
 * Ends an exchange stalled, a read or a write blocked for longer than the socket timeout: the pause bounded, not the
 * exchange as a whole, nor the time between two reads. Each blocking call is marked as it starts and ends, a daemon
 * thread checking, a quarter of the timeout apart, whether one under way has gone on too long, then running the abort,
 * which fails the call, once.
 */
final class Watchdog implements AutoCloseable {

	private static final long NOT_BLOCKED = Long.MIN_VALUE;

	private final long timeout;
	private final Runnable abort;
	private final ScheduledFuture<?> check;

	private volatile long blockedSince = NOT_BLOCKED;
	private volatile boolean stalled;

	/**
	 * @param timeout the longest a call may block, in milliseconds, positive
	 * @param abort ends the exchange, failing the blocked call, run on a thread of its own
	 */
	Watchdog(int timeout, Runnable abort) {
		this.timeout = MILLISECONDS.toNanos(timeout);
		this.abort = abort;
		long period = Math.max(timeout / 4, 1);
		this.check = Checks.EXECUTOR.scheduleAtFixedRate(this::check, period, period, MILLISECONDS);
	}

	/**
	 * A blocking call starting
	 */
	void blocking() {
		blockedSince = System.nanoTime();
	}

	/**
	 * The blocking call ended
	 */
	void unblocked() {
		blockedSince = NOT_BLOCKED;
	}

	/**
	 * @return true if a call blocked for longer than the timeout, the exchange then ended
	 */
	boolean stalled() {
		return stalled;
	}

	/**
	 * No more calls to watch
	 */
	@Override
	public void close() {
		check.cancel(false);
	}

	// The abort runs on a thread of its own, as it may block: on a desktop JVM HttpURLConnection's disconnect of a TLS
	// connection waits for the lock the stalled write holds, so one blocked abort costs a thread, not every watchdog's
	// checks
	private void check() {
		long since = blockedSince;
		if (since != NOT_BLOCKED && System.nanoTime() - since > timeout) {
			stalled = true;
			check.cancel(false);
			Thread aborting = new Thread(this::abort, "Codion HTTP watchdog abort");
			aborting.setDaemon(true);
			aborting.start();
		}
	}

	private void abort() {
		try {
			abort.run();
		}
		catch (RuntimeException e) {
			// the exchange ending regardless, its call failing
		}
	}

	// One thread for every watchdog, created along with the first
	private static final class Checks {

		private static final ScheduledExecutorService EXECUTOR = executor();

		private static ScheduledExecutorService executor() {
			ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1, runnable -> {
				Thread thread = new Thread(runnable, "Codion HTTP watchdog");
				thread.setDaemon(true);

				return thread;
			});
			executor.setRemoveOnCancelPolicy(true);

			return executor;
		}
	}
}
