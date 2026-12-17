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
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * A {@link HttpTransport} based on {@link HttpURLConnection}, the universally available (JVM and Android) HTTP
 * client. Used as the default when {@code java.net.http} is absent — notably Android, where {@link HttpURLConnection}
 * runs on the platform's built-in engine (OkHttp). HTTP/1.1 only, which is plenty for the EntityService's
 * request/response traffic. A per-instance {@link CookieManager} carries the session cookie across requests.
 */
final class UrlConnectionTransport implements HttpTransport {

	private static final Map<String, List<String>> NO_REQUEST_HEADERS = Collections.emptyMap();
	// the request body written this much at a time, each write watched for a pause
	private static final int PART = 64 * 1024;

	private final CookieManager cookieManager = new CookieManager();
	private final int connectTimeout;
	private final int socketTimeout;

	UrlConnectionTransport(int connectTimeout, int socketTimeout) {
		this.connectTimeout = Math.max(connectTimeout, 0);
		this.socketTimeout = Math.max(socketTimeout, 0);
	}

	@Override
	public Response post(String url, String[] headers, @Nullable Body body) throws IOException {
		// written whole first, nothing sent where it fails to, an interrupt meanwhile noticed below
		Buffer buffer = body == null ? null : new Buffer(body);
		// The thread interrupted, the request is not sent, as JdkHttpTransport does not send it, the interrupt status kept.
		// Android's HttpURLConnection, OkHttp, notices an interrupt reading, not waiting for an answer, and one reaching the
		// thread while it waited would be lost here, cleared by its check of the pooled connection's health, the request
		// sent after all; a desktop JVM's does not notice one at all
		if (Thread.currentThread().isInterrupted()) {
			throw new InterruptedIOException("Interrupted, the request not sent: " + url);
		}
		URI uri = URI.create(url);
		HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
		connection.setRequestMethod("POST");
		connection.setConnectTimeout(connectTimeout);
		connection.setReadTimeout(socketTimeout);
		// headers arrive as a flat [name, value, name, value...] array
		for (int i = 0; i < headers.length - 1; i += 2) {
			connection.addRequestProperty(headers[i], headers[i + 1]);
		}
		addCookies(connection, uri);
		Interruption interruption = new Interruption(connection, url);
		interruption.enter();
		try {
			if (buffer != null) {
				connection.setDoOutput(true);
				connection.setFixedLengthStreamingMode(buffer.length());
				try (OutputStream outputStream = requestBody(connection, url)) {
					byte[] bytes = buffer.bytes();
					for (int offset = 0; offset < buffer.length(); offset += PART) {
						outputStream.write(bytes, offset, Math.min(PART, buffer.length() - offset));
					}
				}
			}
			int statusCode = connection.getResponseCode();
			cookieManager.put(uri, connection.getHeaderFields());

			return new Response(statusCode, new ResponseBody(responseBody(connection, statusCode), interruption));
		}
		catch (IOException exception) {
			throw interruption.failed(exception);
		}
		finally {
			interruption.exit();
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
	private OutputStream requestBody(HttpURLConnection connection, String url) throws IOException {
		OutputStream body = connection.getOutputStream();

		return socketTimeout > 0 ? new RequestBody(body, new Watchdog(socketTimeout, connection::disconnect), socketTimeout, url) : body;
	}

	// Non-2xx/3xx bodies come from the error stream, getInputStream() throwing, which may be null, the body empty
	private static InputStream responseBody(HttpURLConnection connection, int statusCode) throws IOException {
		InputStream body = statusCode < HttpURLConnection.HTTP_BAD_REQUEST ? connection.getInputStream() : connection.getErrorStream();

		return body == null ? new ByteArrayInputStream(new byte[0]) : body;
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

		// A failure on an interrupted thread, or of an exchange an interrupt closed, is the interrupt's, reported as one, the
		// thread's interrupt status set again, OkHttp clearing it where it notices one, closing the request's stream after
		// a write the interrupt failed for one
		IOException failed(IOException exception) {
			boolean noticed = exception instanceof InterruptedIOException && !(exception instanceof SocketTimeoutException);
			if (noticed || Thread.currentThread().isInterrupted() || !isOpen()) {
				Thread.currentThread().interrupt();
				InterruptedIOException interrupted = new InterruptedIOException("Interrupted: " + url);
				interrupted.initCause(exception);

				return interrupted;
			}

			return exception;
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

	// The request body, a write, flush or close blocking for longer than the socket timeout disconnecting, which fails it,
	// reported as a timeout
	private static final class RequestBody extends FilterOutputStream {

		private final Watchdog watchdog;
		private final int socketTimeout;
		private final String url;

		private RequestBody(OutputStream body, Watchdog watchdog, int socketTimeout, String url) {
			super(body);
			this.watchdog = watchdog;
			this.socketTimeout = socketTimeout;
			this.url = url;
		}

		@Override
		public void write(int value) throws IOException {
			watchdog.blocking();
			try {
				out.write(value);
			}
			catch (IOException e) {
				throw stalled(e);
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
			catch (IOException e) {
				throw stalled(e);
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
			catch (IOException e) {
				throw stalled(e);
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
			catch (IOException e) {
				throw stalled(e);
			}
			finally {
				watchdog.unblocked();
				watchdog.close();
			}
		}

		private IOException stalled(IOException exception) {
			if (!watchdog.stalled()) {
				return exception;
			}
			SocketTimeoutException timeout = new SocketTimeoutException("Nothing more of the request sent within " +
							socketTimeout + " ms: " + url);
			timeout.initCause(exception);

			return timeout;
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
