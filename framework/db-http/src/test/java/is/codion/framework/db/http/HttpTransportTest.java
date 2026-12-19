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
import java.io.EOFException;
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
import java.util.Random;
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
	// for a test whose own steps must take place within the timeout, a CI runner pausing for a few hundred ms now and then
	private static final int LENIENT_TIMEOUT = 1_000;
	// a request of 40 MB read at 16 MB/s, two and a half seconds against a timeout of half a second, the client's send
	// buffer, which the system sizes up to 4 MB, emptied within the timeout once the request is written to it
	private static final int UPLOAD = 40_000_000;
	private static final int UPLOAD_RATE = 16_000_000;
	private static final int UPLOAD_TIMEOUT = 500;
	private static final int SERVER_TIMEOUT = 10_000;
	// the most of a body sent with its length, a longer one sent in chunks
	private static final int FIRST_PART = 64 * 1024;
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
		interruptReading(new UrlConnectionTransport(SERVER_TIMEOUT, LENIENT_TIMEOUT));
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
		flowingPastTimeout(new JdkHttpTransport(SERVER_TIMEOUT, LENIENT_TIMEOUT));
	}

	@Test
	void flowingPastTimeout_urlConnection() throws IOException {
		flowingPastTimeout(new UrlConnectionTransport(SERVER_TIMEOUT, LENIENT_TIMEOUT));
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

	@Test
	void firstPart_jdk() throws Exception {
		firstPart(new JdkHttpTransport(SERVER_TIMEOUT, SERVER_TIMEOUT));
	}

	@Test
	void firstPart_urlConnection() throws Exception {
		firstPart(new UrlConnectionTransport(SERVER_TIMEOUT, SERVER_TIMEOUT));
	}

	@Test
	void writerFailing_jdk() throws Exception {
		writerFailing(new JdkHttpTransport(SERVER_TIMEOUT, SERVER_TIMEOUT));
	}

	@Test
	void writerFailing_urlConnection() throws Exception {
		writerFailing(new UrlConnectionTransport(SERVER_TIMEOUT, SERVER_TIMEOUT));
	}

	@Test
	void refusedWhileWriting_jdk() throws Exception {
		assertNamesTheServer(refusedWhileWriting(new JdkHttpTransport(SERVER_TIMEOUT, SERVER_TIMEOUT)));
	}

	@Test
	void refused_jdk() throws Exception {
		String url = "http://localhost:" + closedPort() + "/";
		assertNamesTheServer(assertThrows(java.net.ConnectException.class, () ->
						new JdkHttpTransport(SERVER_TIMEOUT, SERVER_TIMEOUT).post(url, HEADERS, null).close()));
	}

	// The JDK's ConnectException having no message before JDK 26, the server named, the JDK's kept as the cause
	private static void assertNamesTheServer(IOException refused) {
		assertTrue(String.valueOf(refused.getMessage()).matches(".+: http://localhost:\\d+"), refused.getMessage());
		assertInstanceOf(java.net.ConnectException.class, refused.getCause());
	}

	@Test
	void refusedWhileWriting_urlConnection() throws Exception {
		refusedWhileWriting(new UrlConnectionTransport(SERVER_TIMEOUT, SERVER_TIMEOUT));
	}

	@Test
	void answeredWhileWriting_jdk() throws Exception {
		answeredWhileWriting(new JdkHttpTransport(SERVER_TIMEOUT, SERVER_TIMEOUT));
	}

	@Test
	void answeredWhileWriting_urlConnection() throws Exception {
		answeredWhileWriting(new UrlConnectionTransport(SERVER_TIMEOUT, SERVER_TIMEOUT));
	}

	// The server answering after reading part of a streamed request, refusing it as too large, then reading the rest and discarding
	// it before closing, as Jetty does, so the client's request is never reset: the answer reported
	private static void answeredWhileWriting(HttpTransport transport) throws Exception {
		try (ServerSocket server = new ServerSocket(0)) {
			Thread serving = new Thread(() -> {
				try (Socket socket = server.accept()) {
					InputStream body = body(new BufferedInputStream(socket.getInputStream()));
					body.readNBytes(1_000_000);
					OutputStream output = socket.getOutputStream();
					output.write("HTTP/1.1 413 Content Too Large\r\nContent-Length: 5\r\nConnection: close\r\n\r\nearly".getBytes(UTF_8));
					output.flush();
					body.transferTo(OutputStream.nullOutputStream());
				}
				catch (IOException e) {
					// the client gone
				}
			});
			serving.setDaemon(true);
			serving.start();
			try (HttpTransport.Response response = transport.post("http://localhost:" + server.getLocalPort() + "/", HEADERS, writing(new byte[UPLOAD]))) {
				assertEquals(413, response.statusCode());
				assertEquals("early", new String(response.body().readAllBytes(), UTF_8));
			}
		}
	}

	@Test
	void interruptSending_jdk() throws Exception {
		interruptSending(new JdkHttpTransport(SERVER_TIMEOUT, 0));
	}

	// Nothing listening, the connection refused while the writer writes past the first part, failing promptly as
	// refused, the writer stopped
	private static IOException refusedWhileWriting(HttpTransport transport) throws Exception {
		int port = closedPort();
		long start = System.nanoTime();
		IOException refused = assertThrows(IOException.class, () ->
						transport.post("http://localhost:" + port + "/", HEADERS, writing(new byte[UPLOAD])).close());
		assertInstanceOf(java.net.ConnectException.class, refused);
		assertTrue(System.nanoTime() - start < MILLISECONDS.toNanos(SERVER_TIMEOUT / 4));

		return refused;
	}

	// A port nothing listens on
	private static int closedPort() throws IOException {
		try (ServerSocket closed = new ServerSocket(0)) {
			return closed.getLocalPort();
		}
	}

	@Test
	void interruptSending_urlConnection() throws Exception {
		interruptSending(new UrlConnectionTransport(SERVER_TIMEOUT, 0));
	}

	// An interrupt, a cancel, while sending a request the server has stopped reading, no socket timeout to end it,
	// failing it promptly as an interrupt, the interrupt status kept
	private static void interruptSending(HttpTransport transport) throws Exception {
		CountDownLatch released = new CountDownLatch(1);
		try (ServerSocket server = slowServer(100_000, released)) {
			AtomicReference<Exception> thrown = new AtomicReference<>();
			AtomicBoolean interrupted = new AtomicBoolean();
			Thread posting = new Thread(() -> {
				try {
					transport.post("http://localhost:" + server.getLocalPort() + "/", HEADERS, writing(new byte[UPLOAD])).close();
				}
				catch (Exception e) {
					thrown.set(e);
					interrupted.set(Thread.currentThread().isInterrupted());
				}
			});
			posting.start();
			// the server's and the system's buffers filled, the client blocked writing
			Thread.sleep(1000);
			long start = System.nanoTime();
			posting.interrupt();
			posting.join(SERVER_TIMEOUT / 2);
			assertFalse(posting.isAlive());
			assertTrue(System.nanoTime() - start < MILLISECONDS.toNanos(SERVER_TIMEOUT / 4));
			assertInstanceOf(InterruptedIOException.class, thrown.get());
			assertFalse(thrown.get() instanceof SocketTimeoutException);
			assertTrue(interrupted.get());
		}
		finally {
			released.countDown();
		}
	}

	// A body within the first part sent with its length, a longer one in chunks, either arriving whole, written a
	// thousand bytes and a byte at a time
	private static void firstPart(HttpTransport transport) throws Exception {
		AtomicReference<String> framing = new AtomicReference<>();
		AtomicReference<byte[]> received = new AtomicReference<>();
		HttpServer server = server(exchange -> {
			received.set(exchange.getRequestBody().readAllBytes());
			String length = exchange.getRequestHeaders().getFirst("Content-Length");
			framing.set(length == null ? exchange.getRequestHeaders().getFirst("Transfer-Encoding") : length);
			exchange.sendResponseHeaders(200, -1);
			exchange.close();
		});
		try {
			String url = "http://localhost:" + server.getAddress().getPort() + "/";
			Random random = new Random(1);
			for (int size : new int[] {0, 1, FIRST_PART - 1, FIRST_PART, FIRST_PART + 1, 3 * FIRST_PART + 5}) {
				byte[] bytes = new byte[size];
				random.nextBytes(bytes);
				for (int piece : new int[] {1000, 1}) {
					try (HttpTransport.Response response = transport.post(url, HEADERS, output -> write(output, bytes, piece))) {
						assertEquals(200, response.statusCode());
					}
					assertArrayEquals(bytes, received.get(), size + " bytes, " + piece + " at a time");
					assertEquals(size <= FIRST_PART ? String.valueOf(size) : "chunked", framing.get(), size + " bytes");
				}
			}
		}
		finally {
			server.stop(0);
		}
	}

	private static void write(OutputStream output, byte[] bytes, int piece) throws IOException {
		for (int offset = 0; offset < bytes.length; offset += piece) {
			if (piece == 1) {
				output.write(bytes[offset]);
			}
			else {
				output.write(bytes, offset, Math.min(piece, bytes.length - offset));
			}
		}
	}

	// A writer failing within the first part, nothing sent; past it, the exchange broken off, the server seeing the body
	// end midway rather than whole; the writer's own exception thrown, and the transport usable afterwards
	private static void writerFailing(HttpTransport transport) throws Exception {
		List<String> outcomes = new CopyOnWriteArrayList<>();
		HttpServer server = server(exchange -> {
			try {
				outcomes.add("complete, " + exchange.getRequestBody().readAllBytes().length + " bytes");
				exchange.sendResponseHeaders(200, -1);
			}
			catch (IOException e) {
				outcomes.add("broken off");
			}
			exchange.close();
		});
		try {
			String url = "http://localhost:" + server.getAddress().getPort() + "/";
			IOException failure = new IOException("The writer failed");
			assertSame(failure, assertThrows(IOException.class, () -> transport.post(url, HEADERS, output -> {
				output.write(new byte[100]);
				throw failure;
			})));
			assertSame(failure, assertThrows(IOException.class, () -> transport.post(url, HEADERS, output -> {
				output.write(new byte[1_000_000]);
				throw failure;
			})));
			IllegalStateException unchecked = new IllegalStateException("The writer failed");
			assertSame(unchecked, assertThrows(IllegalStateException.class, () -> transport.post(url, HEADERS, output -> {
				output.write(new byte[1_000_000]);
				throw unchecked;
			})));
			try (HttpTransport.Response response = transport.post(url, HEADERS, writing(new byte[10]))) {
				assertEquals(200, response.statusCode());
			}
			assertFalse(Thread.currentThread().isInterrupted());
			assertEquals(List.of("broken off", "broken off", "complete, 10 bytes"), outcomes);
		}
		finally {
			server.stop(0);
		}
	}

	// The socket timeout bounds the wait for the response, not the response as a whole: one arriving for longer than the
	// timeout, never pausing as long, read whole, as a download outlasting it is; JDK 26's HttpClient applying its request
	// timeout until the body is read
	private static void flowingPastTimeout(HttpTransport transport) throws IOException {
		// a part every 50 ms, for half as long again as the timeout
		int pause = 50;
		int parts = LENIENT_TIMEOUT * 3 / 2 / pause;
		HttpServer server = server(exchange -> {
			exchange.getRequestBody().readAllBytes();
			exchange.sendResponseHeaders(200, 0);
			try (OutputStream output = exchange.getResponseBody()) {
				for (int i = 0; i < parts; i++) {
					output.write(new byte[1_000]);
					output.flush();
					Thread.sleep(pause);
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
		try (ServerSocket server = slowServer(Integer.MAX_VALUE, released);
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
				InputStream body = body(new BufferedInputStream(socket.getInputStream()));
				long read = 0;
				long start = System.nanoTime();
				byte[] buffer = new byte[16 * 1024];
				int count;
				while ((count = body.read(buffer, 0, (int) Math.min(buffer.length, limit - read))) > 0) {
					read += count;
					long wait = start + read * 1_000_000_000L / UPLOAD_RATE - System.nanoTime();
					if (wait > 0) {
						Thread.sleep(wait / 1_000_000, (int) (wait % 1_000_000));
					}
				}
				if (count == 0) {
					// the limit reached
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

	// The request's headers read, its body returned, of its content length or chunked, ending where the body ends, an
	// EOFException where the client is gone first
	private static InputStream body(InputStream input) throws IOException {
		long length = 0;
		boolean chunked = false;
		for (String header = line(input); !header.isEmpty(); header = line(input)) {
			String lowerCase = header.toLowerCase(Locale.ROOT);
			if (lowerCase.startsWith("content-length:")) {
				length = Long.parseLong(header.substring("content-length:".length()).trim());
			}
			chunked |= lowerCase.startsWith("transfer-encoding:") && lowerCase.contains("chunked");
		}

		return chunked ? new Chunked(input) : new Bounded(input, length);
	}

	private static String line(InputStream input) throws IOException {
		StringBuilder line = new StringBuilder();
		int character;
		while ((character = input.read()) != '\n') {
			if (character == -1) {
				throw new EOFException();
			}
			line.append((char) character);
		}

		return line.toString().trim();
	}

	private static final class Bounded extends InputStream {

		private final InputStream input;

		private long left;

		private Bounded(InputStream input, long length) {
			this.input = input;
			this.left = length;
		}

		@Override
		public int read() throws IOException {
			byte[] one = new byte[1];

			return read(one, 0, 1) == -1 ? -1 : one[0] & 0xff;
		}

		@Override
		public int read(byte[] bytes, int offset, int length) throws IOException {
			if (left == 0) {
				return -1;
			}
			if (length == 0) {
				return 0;
			}
			int count = input.read(bytes, offset, (int) Math.min(length, left));
			if (count == -1) {
				throw new EOFException();
			}
			left -= count;

			return count;
		}
	}

	private static final class Chunked extends InputStream {

		private final InputStream input;

		private long left;
		private boolean ended;

		private Chunked(InputStream input) {
			this.input = input;
		}

		@Override
		public int read() throws IOException {
			byte[] one = new byte[1];

			return read(one, 0, 1) == -1 ? -1 : one[0] & 0xff;
		}

		@Override
		public int read(byte[] bytes, int offset, int length) throws IOException {
			if (ended) {
				return -1;
			}
			if (length == 0) {
				return 0;
			}
			if (left == 0) {
				left = Long.parseLong(line(input).split(";")[0].trim(), 16);
				if (left == 0) {
					while (!line(input).isEmpty()) {
						// trailers
					}
					ended = true;

					return -1;
				}
			}
			int count = input.read(bytes, offset, (int) Math.min(length, left));
			if (count == -1) {
				throw new EOFException();
			}
			left -= count;
			if (left == 0) {
				line(input);
			}

			return count;
		}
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
			String url = "http://localhost:" + silent.getLocalPort() + "/";
			Thread posting = new Thread(() -> {
				try {
					transport.post(url, HEADERS, null);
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
			assertEquals("Interrupted: " + url, thrown.get().getMessage());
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
