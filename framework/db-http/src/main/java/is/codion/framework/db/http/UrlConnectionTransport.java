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

import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.CookieManager;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.spi.AbstractInterruptibleChannel;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static java.util.Objects.requireNonNull;

/**
 * A {@link HttpTransport} based on {@link HttpURLConnection}, the universally available (JVM and Android) HTTP
 * client. Used as the default when {@code java.net.http} is absent — notably Android, where {@link HttpURLConnection}
 * runs on the platform's built-in engine (OkHttp). HTTP/1.1 only, which is plenty for the EntityService's
 * request/response traffic. A per-instance {@link CookieManager} carries the session cookie across requests.
 */
final class UrlConnectionTransport implements HttpTransport {

	private static final Map<String, List<String>> NO_REQUEST_HEADERS = Collections.emptyMap();
	// the request body written this much at a time, each write watched for a pause; and the first part of it, a body
	// ending within which is sent with its length, as nearly every one does, a longer one in chunks as it is written
	private static final int PART = 64 * 1024;
	private static final int NO_BODY = -2;
	private static final int CHUNKED = -1;

	private final CookieManager cookieManager = new CookieManager();
	private final int connectTimeout;
	private final int socketTimeout;
	private final int firstPart;

	UrlConnectionTransport(int connectTimeout, int socketTimeout) {
		this(connectTimeout, socketTimeout, PART);
	}

	/**
	 * @param firstPart the most of a body sent with its length, a longer one sent in chunks, zero chunking every body
	 */
	UrlConnectionTransport(int connectTimeout, int socketTimeout, int firstPart) {
		this.connectTimeout = Math.max(connectTimeout, 0);
		this.socketTimeout = Math.max(socketTimeout, 0);
		this.firstPart = Math.max(firstPart, 0);
	}

	@Override
	public Response post(String url, String[] headers, @Nullable Body body) throws IOException {
		try (Exchange exchange = new Exchange(url, headers)) {
			try {
				if (body != null) {
					exchange.write(body);
				}

				return exchange.response(body != null);
			}
			finally {
				exchange.exit();
			}
		}
	}

	// Non-2xx/3xx bodies come from the error stream, getInputStream() throwing, which may be null, the body empty
	private static InputStream responseBody(HttpURLConnection connection, int statusCode) throws IOException {
		InputStream body = statusCode < HttpURLConnection.HTTP_BAD_REQUEST ? connection.getInputStream() : connection.getErrorStream();

		return body == null ? new ByteArrayInputStream(new byte[0]) : body;
	}

	// One request and its response. The body is written into the first part, one ending within it then sent with its
	// length; one outgrowing it starts the exchange from within the writer's write, in chunks, the first part sent, the
	// rest as it is written. A failure of the exchange is recorded as it is thrown, so it is reported whatever the writer
	// makes of it; a failure of the writer's own breaks the exchange off rather than ending the chunked body, which the
	// server would then take for the whole of it
	private final class Exchange extends OutputStream {

		private final String url;
		private final String[] headers;
		private final URI uri;

		private byte[] first;
		private int count;
		private @Nullable HttpURLConnection connection;
		private @Nullable Interruption interruption;
		private @Nullable Watchdog watchdog;
		private @Nullable OutputStream sending;
		private @Nullable IOException failure;

		private Exchange(String url, String[] headers) {
			this.url = url;
			this.headers = headers;
			this.uri = URI.create(url);
			this.first = new byte[Math.min(firstPart, 1024)];
		}

		private void write(Body body) throws IOException {
			boolean written = false;
			try {
				body.writeTo(this);
				written = true;
			}
			catch (IOException | RuntimeException exception) {
				if (failure != null) {
					throw failure;
				}
				throw exception;
			}
			finally {
				if (!written && failure == null && connection != null) {
					// the writer's own failure, the server seeing the body end midway
					connection.disconnect();
				}
			}
		}

		@Override
		public void write(int value) throws IOException {
			write(new byte[] {(byte) value}, 0, 1);
		}

		@Override
		public void write(byte[] bytes, int offset, int length) throws IOException {
			if (failure != null) {
				throw failure;
			}
			if (sending == null) {
				if (length <= firstPart - count) {
					buffer(bytes, offset, length);
					return;
				}
				start(CHUNKED);
				send(first, 0, count);
			}
			send(bytes, offset, length);
		}

		@Override
		public void close() {
			// the transport's, the body ending once the writer returns
		}

		private Response response(boolean body) throws IOException {
			if (failure != null) {
				throw failure;
			}
			try {
				if (connection == null) {
					start(body ? count : NO_BODY);
					if (body) {
						send(first, 0, count);
					}
				}
				if (sending != null) {
					sending.close();
				}
				HttpURLConnection opened = requireNonNull(connection);
				int statusCode = opened.getResponseCode();
				cookieManager.put(uri, opened.getHeaderFields());

				return new Response(statusCode, new ResponseBody(responseBody(opened, statusCode), requireNonNull(interruption)));
			}
			catch (IOException | RuntimeException exception) {
				throw failed(exception);
			}
		}

		private void exit() {
			if (watchdog != null) {
				watchdog.close();
			}
			if (interruption != null) {
				interruption.exit();
			}
		}

		private void buffer(byte[] bytes, int offset, int length) {
			if (length > first.length - count) {
				first = Arrays.copyOf(first, Math.min(firstPart, Math.max(count + length, first.length * 2)));
			}
			System.arraycopy(bytes, offset, first, count, length);
			count += length;
		}

		// The connection opened, the body's length set, or chunked; the thread interrupted, the request is not sent, as
		// JdkHttpTransport does not send it, the interrupt status kept. Android's HttpURLConnection, OkHttp, notices an
		// interrupt reading, not waiting for an answer, and one reaching the thread while it waited would be lost here,
		// cleared by its check of the pooled connection's health, the request sent after all; a desktop JVM's does not
		// notice one at all
		private void start(int length) throws IOException {
			if (Thread.currentThread().isInterrupted()) {
				InterruptedIOException interrupted = new InterruptedIOException("Interrupted, the request not sent: " + url);
				failure = interrupted;

				throw interrupted;
			}
			try {
				HttpURLConnection opened = (HttpURLConnection) uri.toURL().openConnection();
				opened.setRequestMethod("POST");
				opened.setConnectTimeout(connectTimeout);
				opened.setReadTimeout(socketTimeout);
				// headers arrive as a flat [name, value, name, value...] array
				for (int i = 0; i < headers.length - 1; i += 2) {
					opened.addRequestProperty(headers[i], headers[i + 1]);
				}
				addCookies(opened, uri);
				connection = opened;
				Interruption entered = new Interruption(opened, url);
				entered.enter();
				interruption = entered;
				if (length != NO_BODY) {
					opened.setDoOutput(true);
					if (length == CHUNKED) {
						opened.setChunkedStreamingMode(PART);
					}
					else {
						opened.setFixedLengthStreamingMode(length);
					}
					sending = requestBody(opened);
				}
			}
			catch (IOException | RuntimeException exception) {
				throw failed(exception);
			}
		}

		private void addCookies(HttpURLConnection connection, URI uri) throws IOException {
			for (Map.Entry<String, List<String>> cookie : cookieManager.get(uri, NO_REQUEST_HEADERS).entrySet()) {
				for (String value : cookie.getValue()) {
					connection.addRequestProperty(cookie.getKey(), value);
				}
			}
		}

		// HttpURLConnection bounding no pause in sending, a write blocking for longer than the socket timeout ending the
		// exchange, as an interrupt does
		private OutputStream requestBody(HttpURLConnection opened) throws IOException {
			OutputStream body = opened.getOutputStream();
			if (socketTimeout == 0) {
				return body;
			}
			watchdog = new Watchdog(socketTimeout, opened::disconnect);

			return new RequestBody(body, watchdog);
		}

		// in parts, each write watched for a pause
		private void send(byte[] bytes, int offset, int length) throws IOException {
			OutputStream output = requireNonNull(sending);
			try {
				for (int sent = 0; sent < length; sent += PART) {
					output.write(bytes, offset + sent, Math.min(PART, length - sent));
				}
			}
			catch (IOException | RuntimeException exception) {
				throw failed(exception);
			}
		}

		// The exchange's failure, the first recorded, an interrupt's reported as one, and one after the watchdog ended a
		// stalled write as the timeout. Disconnected from another thread, by an interrupt or the watchdog, HttpURLConnection
		// may fail with a RuntimeException, a desktop JVM's racing its own thread, a NullPointerException reading the
		// answer; one neither the interrupt's nor the timeout's is rethrown as it is
		private IOException failed(Exception exception) {
			if (failure == null) {
				failure = failure(exception);
			}

			return failure;
		}

		private IOException failure(Exception exception) {
			if (interruption != null && interruption.interrupted(exception)) {
				return interruption.interrupt(exception);
			}
			if (watchdog != null && watchdog.stalled()) {
				SocketTimeoutException timeout = new SocketTimeoutException("Nothing more of the request sent within " +
								socketTimeout + " ms: " + url);
				timeout.initCause(exception);

				return timeout;
			}
			if (exception instanceof RuntimeException) {
				throw (RuntimeException) exception;
			}

			return (IOException) exception;
		}
	}

	// Lets an interrupt abort an exchange, which HttpURLConnection does not: a desktop JVM's ignores one, and Android's,
	// OkHttp, notices one only as it reads, not while it waits for data. The JDK's hook for interruptible I/O, a channel
	// the thread blocks on between begin() and end(), an interrupt closing it, which here disconnects the connection,
	// failing what waits on it. The disconnect runs on a thread of its own: the interrupting thread may be a UI thread,
	// where closing a TLS socket is network I/O, and a desktop JVM's disconnect waits for a read of the response body to
	// end, the stream locked while it reads
	static final class Interruption extends AbstractInterruptibleChannel {

		private final HttpURLConnection connection;
		private final String url;

		Interruption(HttpURLConnection connection, String url) {
			this.connection = connection;
			this.url = url;
		}

		// Nothing closes it but an interrupt, a cancel, so where closed the exchange fails at once, whatever the platform's
		// disconnect does, an interrupt reaching the thread since it last read caught here as well
		void enter() throws InterruptedIOException {
			begin();
			if (!isOpen()) {
				exit();
				Thread.currentThread().interrupt();

				throw new InterruptedIOException("Interrupted: " + url);
			}
		}

		void exit() {
			try {
				end(true);
			}
			catch (AsynchronousCloseException e) {
				// closed by an interrupt, which failed() reports
			}
		}

		// A failure on an interrupted thread, or of an exchange an interrupt closed, is the interrupt's, reported as one
		IOException failed(IOException exception) {
			return interrupted(exception) ? interrupt(exception) : exception;
		}

		boolean interrupted(Exception exception) {
			boolean noticed = exception instanceof InterruptedIOException && !(exception instanceof SocketTimeoutException);

			return noticed || Thread.currentThread().isInterrupted() || !isOpen();
		}

		// The interrupt, the thread's interrupt status set again, OkHttp clearing it where it notices one, closing the
		// request's stream after a write the interrupt failed for one
		InterruptedIOException interrupt(Exception cause) {
			Thread.currentThread().interrupt();
			InterruptedIOException interrupted = new InterruptedIOException("Interrupted: " + url);
			interrupted.initCause(cause);

			return interrupted;
		}

		private void disconnect() {
			connection.disconnect();
		}

		@Override
		protected void implCloseChannel() {
			Thread disconnect = new Thread(connection::disconnect, "Disconnect " + url);
			disconnect.setDaemon(true);
			disconnect.start();
		}
	}

	// The request body, each write, flush and close watched, the watchdog disconnecting where one blocks for longer than
	// the socket timeout, which fails it, the exchange reporting the timeout
	private static final class RequestBody extends FilterOutputStream {

		private final Watchdog watchdog;

		private RequestBody(OutputStream body, Watchdog watchdog) {
			super(body);
			this.watchdog = watchdog;
		}

		@Override
		public void write(int value) throws IOException {
			watchdog.blocking();
			try {
				out.write(value);
			}
			finally {
				watchdog.unblocked();
			}
		}

		@Override
		public void write(byte[] bytes, int offset, int length) throws IOException {
			watchdog.blocking();
			try {
				out.write(bytes, offset, length);
			}
			finally {
				watchdog.unblocked();
			}
		}

		@Override
		public void flush() throws IOException {
			watchdog.blocking();
			try {
				out.flush();
			}
			finally {
				watchdog.unblocked();
			}
		}

		@Override
		public void close() throws IOException {
			watchdog.blocking();
			try {
				out.close();
			}
			finally {
				watchdog.unblocked();
				watchdog.close();
			}
		}
	}

	// The response body, an interrupt aborting a read, and closing it on an interrupted thread, a cancel, dropping the
	// connection rather than reading off the rest of the response, as OkHttp does, clearing the interrupt status, which is
	// set again
	private static final class ResponseBody extends FilterInputStream {

		private final Interruption interruption;

		private ResponseBody(InputStream body, Interruption interruption) {
			super(body);
			this.interruption = interruption;
		}

		@Override
		public int read() throws IOException {
			interruption.enter();
			try {
				return super.read();
			}
			catch (IOException exception) {
				throw interruption.failed(exception);
			}
			finally {
				interruption.exit();
			}
		}

		@Override
		public int read(byte[] bytes, int offset, int length) throws IOException {
			interruption.enter();
			try {
				return super.read(bytes, offset, length);
			}
			catch (IOException exception) {
				throw interruption.failed(exception);
			}
			finally {
				interruption.exit();
			}
		}

		@Override
		public long skip(long count) throws IOException {
			interruption.enter();
			try {
				return super.skip(count);
			}
			catch (IOException exception) {
				throw interruption.failed(exception);
			}
			finally {
				interruption.exit();
			}
		}

		@Override
		public void close() throws IOException {
			if (!Thread.currentThread().isInterrupted()) {
				super.close();
				return;
			}
			interruption.disconnect();
			try {
				super.close();
			}
			finally {
				Thread.currentThread().interrupt();
			}
		}
	}
}
