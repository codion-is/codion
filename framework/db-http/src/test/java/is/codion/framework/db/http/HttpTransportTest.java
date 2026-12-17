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

import java.io.BufferedInputStream;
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
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPOutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Objects.requireNonNull;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static org.junit.jupiter.api.Assertions.*;

public final class HttpTransportTest {

	private static final int TIMEOUT = 200;
	// a request of 40 MB read at 16 MB/s, two and a half seconds against a timeout of half a second, the client's send
	// buffer, which the system sizes up to 4 MB, emptied within the timeout once the request is written to it
	private static final int UPLOAD = 40_000_000;
	private static final int UPLOAD_RATE = 16_000_000;
	private static final int UPLOAD_TIMEOUT = 500;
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
	void timeoutWithoutBody_jdk() throws IOException {
		// a request without a body, or with an empty one, which HttpClient never asks for, is sent whole, so one not
		// answered in time fails for the response, not for nothing of it having been sent, as one with a body does
		HttpTransport transport = new JdkHttpTransport(SERVER_TIMEOUT, TIMEOUT);
		try (ServerSocket silent = new ServerSocket(0)) {
			String url = "http://localhost:" + silent.getLocalPort() + "/";
			for (byte[] body : new byte[][] {null, new byte[0], new byte[100]}) {
				SocketTimeoutException timeout = assertThrows(SocketTimeoutException.class, () -> transport.post(url, HEADERS, writing(body)));
				assertTrue(timeout.getMessage().startsWith("No response within"), timeout.getMessage());
			}
		}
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
	void flowingPastTimeout_jdk() throws IOException {
		flowingPastTimeout(new JdkHttpTransport(SERVER_TIMEOUT, TIMEOUT));
	}

	@Test
	void flowingPastTimeout_urlConnection() throws IOException {
		flowingPastTimeout(new UrlConnectionTransport(SERVER_TIMEOUT, TIMEOUT));
	}

	@Test
	void stalledDownload_jdk() throws Exception {
		stalledDownload(new JdkHttpTransport(SERVER_TIMEOUT, TIMEOUT));
	}

	@Test
	void stalledDownload_urlConnection() throws Exception {
		stalledDownload(new UrlConnectionTransport(SERVER_TIMEOUT, TIMEOUT));
	}

	@Test
	void slowReader_jdk() throws Exception {
		slowReader(new JdkHttpTransport(SERVER_TIMEOUT, TIMEOUT));
	}

	@Test
	void slowReader_urlConnection() throws Exception {
		slowReader(new UrlConnectionTransport(SERVER_TIMEOUT, TIMEOUT));
	}

	@Test
	void slowUpload_jdk() throws Exception {
		slowUpload(new JdkHttpTransport(SERVER_TIMEOUT, UPLOAD_TIMEOUT));
	}

	@Test
	void slowUpload_urlConnection() throws Exception {
		slowUpload(new UrlConnectionTransport(SERVER_TIMEOUT, UPLOAD_TIMEOUT));
	}

	@Test
	void stalledUpload_jdk() throws Exception {
		stalledUpload(new JdkHttpTransport(SERVER_TIMEOUT, UPLOAD_TIMEOUT));
	}

	@Test
	void stalledUpload_urlConnection() throws Exception {
		stalledUpload(new UrlConnectionTransport(SERVER_TIMEOUT, UPLOAD_TIMEOUT));
	}

	// The socket timeout bounds the wait for the response, not the response as a whole: one arriving for longer than the
	// timeout, never pausing as long, read whole, as a download outlasting it is; JDK 26's HttpClient applying its request
	// timeout until the body is read
	private static void flowingPastTimeout(HttpTransport transport) throws IOException {
		int parts = 20;
		HttpServer server = server(exchange -> {
			exchange.getRequestBody().readAllBytes();
			exchange.sendResponseHeaders(200, 0);
			try (OutputStream output = exchange.getResponseBody()) {
				for (int i = 0; i < parts; i++) {
					output.write(new byte[1_000]);
					output.flush();
					Thread.sleep(TIMEOUT / 4);
				}
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
		try (HttpTransport.Response response = transport.post("http://localhost:" + server.getAddress().getPort() + "/", HEADERS, null)) {
			assertEquals(parts * 1_000, response.body().readAllBytes().length);
		}
		finally {
			server.stop(0);
		}
	}

	// A response stalled midway, a read waiting for longer than the socket timeout failing as a timeout, promptly
	private static void stalledDownload(HttpTransport transport) throws Exception {
		CountDownLatch released = new CountDownLatch(1);
		HttpServer server = server(exchange -> {
			exchange.getRequestBody().readAllBytes();
			exchange.sendResponseHeaders(200, 0);
			OutputStream output = exchange.getResponseBody();
			output.write(new byte[1_000]);
			output.flush();
			try {
				released.await(SERVER_TIMEOUT, MILLISECONDS);
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			exchange.close();
		});
		try (HttpTransport.Response response = transport.post("http://localhost:" + server.getAddress().getPort() + "/", HEADERS, null)) {
			response.body().readNBytes(1_000);
			long start = System.nanoTime();
			assertThrows(SocketTimeoutException.class, () -> response.body().read());
			assertTrue(System.nanoTime() - start < MILLISECONDS.toNanos(SERVER_TIMEOUT / 2));
		}
		finally {
			released.countDown();
			server.stop(0);
		}
	}

	// The time between reads not a pause: the caller reading slower than the timeout, the response there to read, read whole
	private static void slowReader(HttpTransport transport) throws Exception {
		HttpServer server = server(exchange -> respond(exchange, new byte[10_000]));
		try (HttpTransport.Response response = transport.post("http://localhost:" + server.getAddress().getPort() + "/", HEADERS, null)) {
			response.body().readNBytes(1_000);
			Thread.sleep(TIMEOUT * 3);
			assertEquals(9_000, response.body().readAllBytes().length);
		}
		finally {
			server.stop(0);
		}
	}

	// The socket timeout bounds a pause in sending, not the request as a whole: one sent for longer than the timeout, as a
	// large push over a slow link is, sent whole
	private static void slowUpload(HttpTransport transport) throws Exception {
		CountDownLatch released = new CountDownLatch(1);
		try (ServerSocket server = slowServer(UPLOAD, released);
				 HttpTransport.Response response = transport.post("http://localhost:" + server.getLocalPort() + "/", HEADERS, writing(new byte[UPLOAD]))) {
			assertEquals(200, response.statusCode());
			assertEquals(String.valueOf(UPLOAD), new String(response.body().readAllBytes(), UTF_8));
		}
		finally {
			released.countDown();
		}
	}

	// Sending stopped, the server no longer reading, failing as a timeout, promptly, a pause no longer than the timeout
	private static void stalledUpload(HttpTransport transport) throws Exception {
		CountDownLatch released = new CountDownLatch(1);
		try (ServerSocket server = slowServer(100_000, released)) {
			long start = System.nanoTime();
			assertThrows(SocketTimeoutException.class, () ->
							transport.post("http://localhost:" + server.getLocalPort() + "/", HEADERS, writing(new byte[UPLOAD])).close());
			assertTrue(System.nanoTime() - start < MILLISECONDS.toNanos(SERVER_TIMEOUT / 2));
		}
		finally {
			released.countDown();
		}
	}

	// A server reading a request body no faster than UPLOAD_RATE, its receive buffer small, so the client's sending follows
	// the reading, as over a slow link, rather than filling the system's buffers; reading no more than the given bytes, then
	// waiting to be released, or answering with the bytes read
	private static ServerSocket slowServer(int limit, CountDownLatch released) throws IOException {
		ServerSocket server = new ServerSocket();
		server.setReceiveBufferSize(64 * 1024);
		server.bind(new InetSocketAddress("localhost", 0));
		Thread serving = new Thread(() -> {
			try (Socket socket = server.accept()) {
				InputStream input = new BufferedInputStream(socket.getInputStream());
				long length = contentLength(input);
				long read = 0;
				long start = System.nanoTime();
				byte[] buffer = new byte[16 * 1024];
				while (read < length && read < limit) {
					int count = input.read(buffer, 0, (int) Math.min(buffer.length, length - read));
					if (count == -1) {
						return;
					}
					read += count;
					long wait = start + read * 1_000_000_000L / UPLOAD_RATE - System.nanoTime();
					if (wait > 0) {
						Thread.sleep(wait / 1_000_000, (int) (wait % 1_000_000));
					}
				}
				if (read < length) {
					released.await(SERVER_TIMEOUT, MILLISECONDS);
					return;
				}
				byte[] answer = String.valueOf(read).getBytes(UTF_8);
				OutputStream output = socket.getOutputStream();
				output.write(("HTTP/1.1 200 OK\r\nContent-Length: " + answer.length + "\r\nConnection: close\r\n\r\n").getBytes(UTF_8));
				output.write(answer);
				output.flush();
			}
			catch (IOException e) {
				// the client gone
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
		serving.setDaemon(true);
		serving.start();

		return server;
	}

	// The request's headers read, its content length returned
	private static long contentLength(InputStream input) throws IOException {
		long length = 0;
		StringBuilder line = new StringBuilder();
		int character;
		while ((character = input.read()) != -1) {
			if (character == '\n') {
				String header = line.toString().trim();
				if (header.isEmpty()) {
					return length;
				}
				if (header.toLowerCase(Locale.ROOT).startsWith("content-length:")) {
					length = Long.parseLong(header.substring("content-length:".length()).trim());
				}
				line.setLength(0);
			}
			else {
				line.append((char) character);
			}
		}

		return length;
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
	// and send the request after all. A request before it pools the connection, which a transport may write the request
	// to at once, the request after it showing the interrupted one never arrived.
	private static void interruptedNotSent(HttpTransport transport) throws IOException {
		List<String> requests = new CopyOnWriteArrayList<>();
		HttpServer server = server(exchange -> {
			requests.add(exchange.getRequestURI().getPath());
			respond(exchange, new byte[0]);
		});
		try {
			String url = "http://localhost:" + server.getAddress().getPort();
			try (HttpTransport.Response response = transport.post(url + "/before", HEADERS, null)) {
				response.body().readAllBytes();
			}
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
			assertEquals(List.of("/before", "/after"), requests);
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

	// a body writing the given bytes, null for none
	private static HttpTransport.Body writing(byte[] bytes) {
		return bytes == null ? null : output -> output.write(bytes);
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
