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

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.HttpURLConnection;
import java.net.SocketException;
import java.net.URI;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;

public final class UrlConnectionTransportTest {

	@Test
	void interruptClearedReportedAsInterrupt() throws Exception {
		// An exchange an interrupt closed, the failure that follows the interrupt's, though the platform cleared the
		// interrupt status meanwhile: Android's HttpURLConnection, OkHttp, clears it closing the request's stream after a
		// write the interrupt failed, the failure then a SocketException
		HttpURLConnection connection = (HttpURLConnection) URI.create("http://localhost:1/").toURL().openConnection();
		UrlConnectionTransport.Interruption interruption = new UrlConnectionTransport.Interruption(connection, "http://localhost:1/");
		CountDownLatch entered = new CountDownLatch(1);
		CountDownLatch interrupted = new CountDownLatch(1);
		AtomicReference<IOException> reported = new AtomicReference<>();
		AtomicBoolean statusKept = new AtomicBoolean();
		Thread exchange = new Thread(() -> {
			try {
				interruption.enter();
				entered.countDown();
				interrupted.await(10, SECONDS);
			}
			catch (Exception e) {
				// interrupted while waiting for the interrupt, as intended
			}
			interruption.exit();
			// cleared, as OkHttp clears it
			Thread.interrupted();
			reported.set(interruption.failed(new SocketException("Socket closed")));
			statusKept.set(Thread.currentThread().isInterrupted());
		});
		exchange.start();
		assertTrue(entered.await(10, SECONDS));
		exchange.interrupt();
		interrupted.countDown();
		exchange.join(10_000);
		assertInstanceOf(InterruptedIOException.class, reported.get());
		assertTrue(statusKept.get());
	}
}
