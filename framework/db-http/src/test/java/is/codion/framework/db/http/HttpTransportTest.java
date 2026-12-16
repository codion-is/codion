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

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPOutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Objects.requireNonNull;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public final class HttpTransportTest {

	private static final int TIMEOUT = 200;
	private static final int SERVER_TIMEOUT = 10_000;
	private static final String[] HEADERS = {"Content-Type", "text/plain"};

	@Test
	void r8RulesIgnoreHttpClient() throws IOException {
		//java.net.http is absent on Android, where JdkHttpTransport is never loaded, the module's R8 rules not warning of it
		String rules;
		try (InputStream input = HttpTransport.class.getResourceAsStream("/META-INF/proguard/codion-framework-db-http.pro")) {
			rules = new String(requireNonNull(input).readAllBytes(), UTF_8);
		}
		// a whole line, the file checked out with Windows line endings on Windows
		assertTrue(rules.lines().anyMatch(line -> line.equals("-dontwarn " + HttpClient.class.getPackageName() + ".**")));
	}

	@Test
	void timeout_jdk() throws IOException {
		timeout(new JdkHttpTransport(TIMEOUT, TIMEOUT));
	}

	@Test
	void timeout_urlConnection() throws IOException {
		timeout(new UrlConnectionTransport(TIMEOUT, TIMEOUT));
	}

	@Test
	void interrupt_jdk() throws Exception {
		interrupt(new JdkHttpTransport(SERVER_TIMEOUT, SERVER_TIMEOUT));
	}

	@Test
	void interrupt_urlConnection() throws Exception {
		interrupt(new UrlConnectionTransport(SERVER_TIMEOUT, SERVER_TIMEOUT));
	}

	@Test
	void interruptReading_jdk() throws Exception {
		interruptReading(new JdkHttpTransport(SERVER_TIMEOUT, SERVER_TIMEOUT));
	}

	@Test
	void interruptReading_urlConnection() throws Exception {
		// a desktop JVM's HttpURLConnection disconnecting only once the read ends, its stream locked while it reads, the
		// read ending here at the socket timeout, reported as the interrupt; Android's, OkHttp, disconnecting under the read
		interruptReading(new UrlConnectionTransport(SERVER_TIMEOUT, TIMEOUT));
	}

	@Test
	void interruptedNotSent_jdk() throws IOException {
		interruptedNotSent(new JdkHttpTransport(SERVER_TIMEOUT, SERVER_TIMEOUT));
	}

	@Test
	void interruptedNotSent_urlConnection() throws IOException {
		interruptedNotSent(new UrlConnectionTransport(SERVER_TIMEOUT, SERVER_TIMEOUT));
	}

	@Test
	void interruptedBetweenReads_urlConnection() throws IOException {
		// an interrupt reaching the thread between two reads, the rest of the response received already, the next read
		// failing at once, whatever the platform's disconnect does, a desktop JVM's waiting for the stream's lock
		HttpServer server = server(exchange -> respond(exchange, new byte[10_000]));
		try (HttpTransport.Response response = new UrlConnectionTransport(SERVER_TIMEOUT, SERVER_TIMEOUT)
						.post("http://localhost:" + server.getAddress().getPort() + "/", HEADERS, null)) {
			response.body().readNBytes(1_000);
			Thread.currentThread().interrupt();
			try {
				assertThrows(InterruptedIOException.class, () -> response.body().read());
				assertTrue(Thread.currentThread().isInterrupted());
			}
			finally {
				Thread.interrupted();
			}
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void gzip_jdk() throws IOException {
		// a response compressed when asked for, as the EntityService compresses one
		byte[] body = body();
		AtomicReference<String> acceptEncoding = new AtomicReference<>();
		HttpServer server = server(exchange -> {
			acceptEncoding.set(exchange.getRequestHeaders().getFirst("Accept-Encoding"));
			exchange.getResponseHeaders().add("Content-Encoding", "gzip");
			respond(exchange, gzip(body));
		});
		try {
			HttpTransport.Response response = new JdkHttpTransport(SERVER_TIMEOUT, SERVER_TIMEOUT)
							.post("http://localhost:" + server.getAddress().getPort() + "/", HEADERS, null);
			assertEquals("gzip", acceptEncoding.get());
			assertEquals(200, response.statusCode());
			assertArrayEquals(body, response.body().readAllBytes());
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void uncompressed_jdk() throws IOException {
		// a response left uncompressed, though asked for, returned as it is
		byte[] body = body();
		HttpServer server = server(exchange -> respond(exchange, body));
		try {
			HttpTransport.Response response = new JdkHttpTransport(SERVER_TIMEOUT, SERVER_TIMEOUT)
							.post("http://localhost:" + server.getAddress().getPort() + "/", HEADERS, null);
			assertArrayEquals(body, response.body().readAllBytes());
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void timeoutReading_jdk() throws Exception {
		// from JDK 26 the request's timeout covers the response body, which the JDK reports reading it as an IOException
		// caused by an HttpTimeoutException, reported as HttpURLConnection reports a timeout; up to JDK 25 the read waits
		assumeTrue(Runtime.version().feature() >= 26);
		CountDownLatch stalled = new CountDownLatch(1);
		HttpServer server = server(exchange -> {
			exchange.getRequestBody().readAllBytes();
			exchange.sendResponseHeaders(200, 0);
			OutputStream output = exchange.getResponseBody();
			output.write(new byte[1_000]);
			output.flush();
			try {
				stalled.await();
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			exchange.close();
		});
		try {
			JdkHttpTransport transport = new JdkHttpTransport(SERVER_TIMEOUT, TIMEOUT);
			assertThrows(SocketTimeoutException.class, () -> {
				try (HttpTransport.Response response = transport.post("http://localhost:" + server.getAddress().getPort() + "/", HEADERS, null)) {
					response.body().readAllBytes();
				}
			});
		}
		finally {
			stalled.countDown();
			server.stop(0);
		}
	}

	@Test
	void timeoutMapped_jdk() {
		// a timeout while the body is read, as the JDK reports it from JDK 26, testable on any JDK
		IOException closed = new IOException("closed", new HttpTimeoutException("request timed out"));
		IOException mapped = JdkHttpTransport.timeout(closed);
		assertInstanceOf(SocketTimeoutException.class, mapped);
		assertSame(closed, mapped.getCause());
		IOException other = new IOException("closed");
		assertSame(other, JdkHttpTransport.timeout(other));
	}

	// A server never answering, the connection accepted by the system's backlog alone, each transport reporting it alike
	private static void timeout(HttpTransport transport) throws IOException {
		try (ServerSocket silent = new ServerSocket(0)) {
			assertThrows(SocketTimeoutException.class, () ->
							transport.post("http://localhost:" + silent.getLocalPort() + "/", HEADERS, null));
		}
	}

	// The exchange cancelled while waiting for an answer, reported as an interrupt rather than a timeout, the thread's
	// interrupt status kept; HttpURLConnection noticing no interrupt there, on a desktop JVM nor on Android
	private static void interrupt(HttpTransport transport) throws Exception {
		try (ServerSocket silent = new ServerSocket(0)) {
			silent.setSoTimeout(SERVER_TIMEOUT);
			AtomicReference<Exception> thrown = new AtomicReference<>();
			AtomicBoolean interrupted = new AtomicBoolean();
			Thread posting = new Thread(() -> {
				try {
					transport.post("http://localhost:" + silent.getLocalPort() + "/", HEADERS, null);
				}
				catch (Exception e) {
					thrown.set(e);
					interrupted.set(Thread.currentThread().isInterrupted());
				}
			});
			posting.start();
			try (Socket accepted = silent.accept()) {
				// the request arriving, the client waiting for an answer
				accepted.getInputStream().read();
				posting.interrupt();
				posting.join(SERVER_TIMEOUT / 2);
			}
			assertFalse(posting.isAlive());
			assertInstanceOf(InterruptedIOException.class, thrown.get());
			assertFalse(thrown.get() instanceof SocketTimeoutException);
			assertTrue(interrupted.get());
		}
	}

	// The exchange cancelled while reading an answer, stalled midway, reported as an interrupt rather than a timeout, the
	// thread's interrupt status kept through closing the answer, which Android's HttpURLConnection, OkHttp, would clear,
	// reading off the rest
	private static void interruptReading(HttpTransport transport) throws Exception {
		int part = 1_000;
		CountDownLatch stalled = new CountDownLatch(1);
		HttpServer server = server(exchange -> {
			exchange.getRequestBody().readAllBytes();
			exchange.sendResponseHeaders(200, 0);
			OutputStream output = exchange.getResponseBody();
			output.write(new byte[part]);
			output.flush();
			try {
				stalled.await(SERVER_TIMEOUT, MILLISECONDS);
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			exchange.close();
		});
		try {
			AtomicReference<Exception> thrown = new AtomicReference<>();
			AtomicBoolean interrupted = new AtomicBoolean();
			CountDownLatch partRead = new CountDownLatch(1);
			Thread reading = new Thread(() -> {
				try (HttpTransport.Response response = transport.post("http://localhost:" + server.getAddress().getPort() + "/", HEADERS, null)) {
					response.body().readNBytes(part);
					partRead.countDown();
					response.body().read();
				}
				catch (Exception e) {
					thrown.set(e);
					interrupted.set(Thread.currentThread().isInterrupted());
				}
			});
			reading.start();
			assertTrue(partRead.await(SERVER_TIMEOUT, MILLISECONDS));
			// the reading thread blocked, waiting for the rest
			Thread.sleep(100);
			reading.interrupt();
			reading.join(SERVER_TIMEOUT / 2);
			assertFalse(reading.isAlive());
			assertTrue(AbstractHttpEntityConnection.interrupted(thrown.get()));
			assertTrue(interrupted.get());
		}
		finally {
			stalled.countDown();
			server.stop(0);
		}
	}

	// A request on an interrupted thread not sent, failing as an interrupt, the thread's interrupt status kept, so an
	// interrupt reaching the thread while it waited for an answer, which a transport may not notice, cancels the next
	// request at the latest: Android's HttpURLConnection, OkHttp, would clear it checking its pooled connection's health,
	// and send the request after all. The request after it shows the interrupted one never arrived.
	private static void interruptedNotSent(HttpTransport transport) throws IOException {
		List<String> requests = new CopyOnWriteArrayList<>();
		HttpServer server = server(exchange -> {
			requests.add(exchange.getRequestURI().getPath());
			respond(exchange, new byte[0]);
		});
		try {
			String url = "http://localhost:" + server.getAddress().getPort();
			Thread.currentThread().interrupt();
			try {
				assertThrows(InterruptedIOException.class, () -> transport.post(url + "/interrupted", HEADERS, null));
				assertTrue(Thread.currentThread().isInterrupted());
			}
			finally {
				Thread.interrupted();
			}
			try (HttpTransport.Response response = transport.post(url + "/after", HEADERS, null)) {
				assertEquals(200, response.statusCode());
			}
			assertEquals(List.of("/after"), requests);
		}
		finally {
			server.stop(0);
		}
	}

	private static HttpServer server(HttpHandler handler) throws IOException {
		HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		server.createContext("/", handler);
		server.start();

		return server;
	}

	private static void respond(HttpExchange exchange, byte[] body) throws IOException {
		exchange.getRequestBody().readAllBytes();
		exchange.sendResponseHeaders(200, body.length);
		try (OutputStream output = exchange.getResponseBody()) {
			output.write(body);
		}
	}

	private static byte[] body() {
		StringBuilder body = new StringBuilder();
		for (int i = 0; i < 1000; i++) {
			body.append("{\"entityType\":\"employees.employee\",\"values\":{\"empno\":").append(i).append("}}");
		}

		return body.toString().getBytes(UTF_8);
	}

	private static byte[] gzip(byte[] bytes) throws IOException {
		ByteArrayOutputStream compressed = new ByteArrayOutputStream();
		try (GZIPOutputStream output = new GZIPOutputStream(compressed)) {
			output.write(bytes);
		}

		return compressed.toByteArray();
	}
}
