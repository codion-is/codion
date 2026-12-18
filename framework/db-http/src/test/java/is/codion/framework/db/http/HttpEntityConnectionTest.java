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
package is.codion.framework.db.http;

import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.domain.entity.condition.Condition;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.NoRouteToHostException;
import java.net.ServerSocket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

public class HttpEntityConnectionTest {

	private static final int TIMEOUT = 200;
	private static final String IS_TRANSACTION_OPEN = "isTransactionOpen";
	private static final String CLOSE = "close";
	private static final String SELECT = "select";

	@Test
	void connectionTypeHttp_resolvesHttpBuilder() {
		EntityConnection.CLIENT_CONNECTION_TYPE.set(EntityConnection.CONNECTION_TYPE_HTTP);
		try {
			//building would connect, there being no server to connect to here
			assertInstanceOf(HttpEntityConnection.Builder.class, EntityConnection.builder()
							.domain(TestDomain.DOMAIN)
							.clientType("test")
							.user(User.parse("scott:tiger")));
		}
		finally {
			EntityConnection.CLIENT_CONNECTION_TYPE.set(null);
		}
	}

	@Test
	void buildRequestsOnce() throws IOException {
		//the connection established on the server by a single request, which asks whether a transaction is open
		List<String> requests = new CopyOnWriteArrayList<>();
		ExecutorService executor = Executors.newCachedThreadPool();
		HttpServer server = server(executor, exchange -> {
			requests.add(operation(exchange));
			respond(exchange, "false");
		});
		try {
			EntityConnection connection = builder(server).build();
			assertEquals(List.of(IS_TRANSACTION_OPEN), requests);
			connection.close();
			assertEquals(List.of(IS_TRANSACTION_OPEN, CLOSE), requests);
		}
		finally {
			server.stop(0);
			executor.shutdownNow();
		}
	}

	@Test
	void closeWithoutAnswer() throws IOException {
		//a connection the server never answered has no session there to end, so it is closed without a request, which
		//would wait on a server out of reach as long as the one which failed
		List<String> requests = new CopyOnWriteArrayList<>();
		CountDownLatch released = new CountDownLatch(1);
		ExecutorService executor = Executors.newCachedThreadPool();
		HttpServer server = server(executor, exchange -> {
			String operation = operation(exchange);
			requests.add(operation);
			if (operation.equals(IS_TRANSACTION_OPEN)) {
				try {
					released.await(10, TimeUnit.SECONDS);
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
			respond(exchange, "false");
		});
		try {
			assertThrows(RuntimeException.class, () -> builder(server).socketTimeout(TIMEOUT).build());
			assertEquals(List.of(IS_TRANSACTION_OPEN), requests);
		}
		finally {
			released.countDown();
			server.stop(0);
			executor.shutdownNow();
		}
	}

	@Test
	void closeInterrupted() throws IOException {
		//closed on an interrupted thread, a cancel, without a request, which would fail, the session left to the server's
		//idle timeout, the thread's interrupt status kept
		List<String> requests = new CopyOnWriteArrayList<>();
		ExecutorService executor = Executors.newCachedThreadPool();
		HttpServer server = server(executor, exchange -> {
			requests.add(operation(exchange));
			respond(exchange, "false");
		});
		try {
			EntityConnection connection = builder(server).build();
			Thread.currentThread().interrupt();
			try {
				assertDoesNotThrow(() -> connection.close());
				assertTrue(Thread.currentThread().isInterrupted());
			}
			finally {
				Thread.interrupted();
			}
			assertFalse(connection.connected());
			assertEquals(List.of(IS_TRANSACTION_OPEN), requests);
		}
		finally {
			server.stop(0);
			executor.shutdownNow();
		}
	}

	@Test
	void closeAfterNoAnswer() throws IOException {
		//closed after a request the server left unanswered, a timeout here, without a request, which would wait as long,
		//the session left to the server's idle timeout; a request answered since, the close ending the session again
		List<String> requests = new CopyOnWriteArrayList<>();
		AtomicBoolean answering = new AtomicBoolean();
		CountDownLatch released = new CountDownLatch(1);
		ExecutorService executor = Executors.newCachedThreadPool();
		HttpServer server = server(executor, exchange -> {
			String operation = operation(exchange);
			requests.add(operation);
			if (operation.equals(SELECT) && !answering.get()) {
				try {
					released.await(10, TimeUnit.SECONDS);
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
			respond(exchange, operation.equals(SELECT) ? "[]" : "false");
		});
		try {
			EntityConnection connection = builder(server).socketTimeout(TIMEOUT).build();
			assertThrows(RuntimeException.class, () -> connection.select(Condition.all(TestDomain.Department.TYPE)));
			long closing = System.nanoTime();
			assertDoesNotThrow(connection::close);
			assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - closing) < TIMEOUT);
			assertFalse(connection.connected());
			assertEquals(List.of(IS_TRANSACTION_OPEN, SELECT), requests);

			requests.clear();
			EntityConnection answered = builder(server).socketTimeout(TIMEOUT).build();
			assertThrows(RuntimeException.class, () -> answered.select(Condition.all(TestDomain.Department.TYPE)));
			answering.set(true);
			assertTrue(answered.select(Condition.all(TestDomain.Department.TYPE)).isEmpty());
			answered.close();
			assertEquals(List.of(IS_TRANSACTION_OPEN, SELECT, SELECT, CLOSE), requests);
		}
		finally {
			released.countDown();
			server.stop(0);
			executor.shutdownNow();
		}
	}

	@Test
	void interruptedRequest() throws Exception {
		//a request interrupted fails with the transport's InterruptedIOException, the thread's interrupt status kept
		CountDownLatch requested = new CountDownLatch(1);
		CountDownLatch released = new CountDownLatch(1);
		ExecutorService executor = Executors.newCachedThreadPool();
		HttpServer server = server(executor, exchange -> {
			if (operation(exchange).equals("select")) {
				requested.countDown();
				try {
					released.await(10, TimeUnit.SECONDS);
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
			respond(exchange, "false");
		});
		try (EntityConnection connection = builder(server).build()) {
			AtomicReference<Exception> thrown = new AtomicReference<>();
			AtomicBoolean interrupted = new AtomicBoolean();
			Thread selecting = new Thread(() -> {
				try {
					connection.select(Condition.all(TestDomain.Department.TYPE));
				}
				catch (Exception e) {
					thrown.set(e);
					interrupted.set(Thread.currentThread().isInterrupted());
				}
			});
			selecting.start();
			assertTrue(requested.await(10, TimeUnit.SECONDS));
			selecting.interrupt();
			selecting.join(10_000);
			assertInstanceOf(InterruptedIOException.class, thrown.get().getCause());
			assertTrue(interrupted.get());
		}
		finally {
			released.countDown();
			server.stop(0);
			executor.shutdownNow();
		}
	}

	@Test
	void interruptedReadingTheResponse() throws Exception {
		//the response read as it arrives, an interrupt reaching the client while it waits for the rest, which the JDK
		//reports as an IOException caused by the InterruptedException, a parser wrapping it in turn: still an interrupt,
		//the thread's interrupt status kept
		CountDownLatch sent = new CountDownLatch(1);
		CountDownLatch released = new CountDownLatch(1);
		ExecutorService executor = Executors.newCachedThreadPool();
		HttpServer server = server(executor, exchange -> {
			if (operation(exchange).equals("select")) {
				exchange.getRequestBody().readAllBytes();
				exchange.sendResponseHeaders(200, 0);
				OutputStream output = exchange.getResponseBody();
				output.write("[{\"entityType\":\"employees.department\",\"values\":{".getBytes(UTF_8));
				output.flush();
				sent.countDown();
				try {
					released.await(10, TimeUnit.SECONDS);
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
				output.close();
			}
			else {
				respond(exchange, "false");
			}
		});
		try (EntityConnection connection = builder(server).build()) {
			AtomicReference<Exception> thrown = new AtomicReference<>();
			AtomicBoolean interrupted = new AtomicBoolean();
			Thread selecting = new Thread(() -> {
				try {
					connection.select(Condition.all(TestDomain.Department.TYPE));
				}
				catch (Exception e) {
					thrown.set(e);
					interrupted.set(Thread.currentThread().isInterrupted());
				}
			});
			selecting.start();
			assertTrue(sent.await(10, TimeUnit.SECONDS));
			Thread.sleep(200);
			selecting.interrupt();
			selecting.join(10_000);
			assertFalse(selecting.isAlive());
			assertTrue(AbstractHttpEntityConnection.interrupted(thrown.get()), thrown.get().toString());
			assertTrue(interrupted.get());
		}
		finally {
			released.countDown();
			server.stop(0);
			executor.shutdownNow();
		}
	}

	@Test
	void interruptedNotFailed() {
		//an interrupt goes unlogged, a timeout, an InterruptedIOException as well, being a failure
		assertTrue(AbstractHttpEntityConnection.interrupted(new InterruptedException()));
		assertTrue(AbstractHttpEntityConnection.interrupted(new InterruptedIOException()));
		assertFalse(AbstractHttpEntityConnection.interrupted(new SocketTimeoutException()));
		assertFalse(AbstractHttpEntityConnection.interrupted(new IOException()));
		//reading the response, the JDK's, wrapped by a parser
		assertTrue(AbstractHttpEntityConnection.interrupted(new IOException("parsing", new IOException(new InterruptedException()))));
		assertFalse(AbstractHttpEntityConnection.interrupted(new IOException("parsing", new SocketTimeoutException())));
	}

	@Test
	void unansweredNotFailed() {
		//the server not reachable or not answering in time, logged at WARN, measured on the desktop and on Android
		assertTrue(AbstractHttpEntityConnection.unanswered(new ConnectException()));
		assertTrue(AbstractHttpEntityConnection.unanswered(new NoRouteToHostException()));
		assertTrue(AbstractHttpEntityConnection.unanswered(new UnknownHostException()));
		assertTrue(AbstractHttpEntityConnection.unanswered(new SocketTimeoutException()));
		//a connection reset, the request possibly having reached the server, is a failure
		assertFalse(AbstractHttpEntityConnection.unanswered(new SocketException("Connection reset")));
		assertFalse(AbstractHttpEntityConnection.unanswered(new IOException()));
		//a timeout reading the response, wrapped by a parser
		assertTrue(AbstractHttpEntityConnection.unanswered(new IOException("parsing", new SocketTimeoutException())));
	}

	@Test
	void refusedNamesTheServer() throws IOException {
		//nothing listening, the failure a user sees naming the server, the JDK's ConnectException having no message before JDK 26
		int port;
		try (ServerSocket closed = new ServerSocket(0)) {
			port = closed.getLocalPort();
		}
		RuntimeException refused = assertThrows(RuntimeException.class, () -> {
			try (EntityConnection connection = builder(port).build()) {
				connection.select(Condition.all(TestDomain.Department.TYPE));
			}
		});
		assertTrue(String.valueOf(refused.getMessage()).endsWith(": http://localhost:" + port), refused.getMessage());
	}

	private static HttpEntityConnection.Builder builder(HttpServer server) {
		return builder(server.getAddress().getPort());
	}

	private static HttpEntityConnection.Builder builder(int port) {
		return HttpEntityConnection.builder()
						.hostname("localhost")
						.port(port)
						.https(false)
						.json(true)
						.domain(new TestDomain())
						.clientType("HttpEntityConnectionTest")
						.user(User.parse("scott:tiger"));
	}

	// each request on a thread of its own, so one waiting does not hold up the next
	private static HttpServer server(ExecutorService executor, HttpHandler handler) throws IOException {
		HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		server.createContext("/", handler);
		server.setExecutor(executor);
		server.start();

		return server;
	}

	private static String operation(HttpExchange exchange) {
		String path = exchange.getRequestURI().getPath();

		return path.substring(path.lastIndexOf('/') + 1);
	}

	private static void respond(HttpExchange exchange, String body) throws IOException {
		exchange.getRequestBody().readAllBytes();
		byte[] bytes = body.getBytes(UTF_8);
		exchange.sendResponseHeaders(200, bytes.length);
		try (OutputStream output = exchange.getResponseBody()) {
			output.write(bytes);
		}
	}
}
