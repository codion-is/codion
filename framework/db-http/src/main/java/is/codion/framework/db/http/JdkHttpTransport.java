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

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.io.PushbackInputStream;
import java.net.ConnectException;
import java.net.CookieManager;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.GZIPInputStream;

import static java.util.Objects.requireNonNull;
import static java.util.concurrent.TimeUnit.MILLISECONDS;

/**
 * The default {@link HttpTransport} implementation, based on {@link java.net.http.HttpClient}.
 * This, and {@link Streaming}, which only this uses, are the only places {@code java.net.http} is referenced,
 * isolating it from platforms where the module is unavailable.
 * <p>A request body within its first 64 KB, as nearly every one is, is sent with its length; a longer one is streamed
 * as it is written, the writer waiting while the client catches up, see {@link Streaming}.
 * <p>{@link java.net.http.HttpClient} neither asks for a compressed response nor decompresses one, so this transport
 * does both: it asks for gzip, which the EntityService compresses a response with when asked, entities in JSON
 * shrinking to about a tenth, and decompresses a gzip response, as it is read.
 * <p>The socket timeout bounds each pause in sending the request or reading the response, and the wait for the response,
 * not the request or the response as a whole, so it is applied here rather than as the request's timeout, which
 * {@link java.net.http.HttpClient} applies from the start of the request, until the response body has been read from
 * JDK 26, a large upload or download outlasting it failing every time.
 */
final class JdkHttpTransport implements HttpTransport {

	private static final String ACCEPT_ENCODING = "Accept-Encoding";
	private static final String CONTENT_ENCODING = "Content-Encoding";
	private static final String GZIP = "gzip";

	// the most of a body sent with its length, as nearly every one is, a longer one streamed as it is written
	private static final int FIRST_PART = 64 * 1024;

	private final HttpClient httpClient;
	private final int socketTimeout;
	private final int firstPart;

	JdkHttpTransport(int connectTimeout, int socketTimeout) {
		this(connectTimeout, socketTimeout, FIRST_PART);
	}

	/**
	 * @param firstPart the most of a body sent with its length, a longer one streamed, zero streaming every body
	 */
	JdkHttpTransport(int connectTimeout, int socketTimeout, int firstPart) {
		HttpClient.Builder builder = HttpClient.newBuilder()
						.executor(new SynchronousExecutor())
						.cookieHandler(new CookieManager());
		// The builder rejects a non-positive duration, so zero (no timeout) is expressed by leaving the value
		// unset - which is the HttpClient default.
		if (connectTimeout > 0) {
			builder.connectTimeout(Duration.ofMillis(connectTimeout));
		}
		this.httpClient = builder.build();
		this.socketTimeout = Math.max(socketTimeout, 0);
		this.firstPart = Math.max(firstPart, 0);
	}

	@Override
	public Response post(String url, String[] headers, @Nullable Body body) throws IOException {
		Exchange exchange = new Exchange(url, headers);
		if (body != null) {
			exchange.write(body);
		}

		return exchange.response(body != null);
	}

	// One request and its response. The body is written into the first part, one ending within it then sent with its
	// length; one outgrowing it starts the exchange from within the writer's write, streamed, the first part sent, the
	// rest as it is written. A failure of the exchange is recorded as it is thrown, so it is reported whatever the writer
	// makes of it, as is the exchange ending first, answered or failed; a failure of the writer's own breaks the exchange
	// off rather than ending the body, which the server would then take for the whole of it
	private final class Exchange extends OutputStream {

		private final String url;
		private final String[] headers;

		private byte[] first;
		private int count;
		private @Nullable Streaming streaming;
		private @Nullable Sending sending;
		private @Nullable CompletableFuture<HttpResponse<InputStream>> response;
		private @Nullable IOException failure;
		private boolean ended;

		private Exchange(String url, String[] headers) {
			this.url = url;
			this.headers = headers;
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
				if (ended) {
					// answered or failed, which response() reports
					return;
				}
				throw exception;
			}
			finally {
				if (!written && failure == null && !ended && streaming != null) {
					// the writer's own failure, the server seeing the body end midway
					streaming.fail(new IOException("The request's body failed to write itself: " + url));
					requireNonNull(response).cancel(true);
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
			if (streaming == null) {
				if (length <= firstPart - count) {
					buffer(bytes, offset, length);
					return;
				}
				start();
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
			if (response == null) {
				notInterrupted();
				sending = new Sending(body ? BodyPublishers.ofByteArray(first, 0, count) : BodyPublishers.noBody());
				response = httpClient.sendAsync(request(url, headers, sending), BodyHandlers.ofInputStream());
			}
			else if (!ended) {
				try {
					requireNonNull(streaming).complete();
				}
				catch (Streaming.Ended e) {
					// answered or failed, reported below
				}
				catch (IOException e) {
					throw failed(e);
				}
			}
			HttpResponse<InputStream> answered = response(response, requireNonNull(sending), url);
			try {
				return new Response(answered.statusCode(), body(answered));
			}
			catch (IOException | RuntimeException e) {
				answered.body().close();
				throw e;
			}
		}

		private void buffer(byte[] bytes, int offset, int length) {
			if (length > first.length - count) {
				first = Arrays.copyOf(first, Math.min(firstPart, Math.max(count + length, first.length * 2)));
			}
			System.arraycopy(bytes, offset, first, count, length);
			count += length;
		}

		private void start() throws IOException {
			notInterrupted();
			Streaming started = new Streaming(url, socketTimeout);
			sending = new Sending(started);
			response = httpClient.sendAsync(request(url, headers, sending), BodyHandlers.ofInputStream());
			response.whenComplete((answered, failed) -> started.end());
			streaming = started;
		}

		// The thread interrupted, the request is not sent, sendAsync() writing it to a pooled connection at once, before
		// the wait for the response notices the interrupt, the interrupt status kept
		private void notInterrupted() throws InterruptedIOException {
			if (Thread.currentThread().isInterrupted()) {
				InterruptedIOException interrupted = new InterruptedIOException("Interrupted, the request not sent: " + url);
				failure = interrupted;

				throw interrupted;
			}
		}

		private void send(byte[] bytes, int offset, int length) throws IOException {
			try {
				requireNonNull(streaming).write(bytes, offset, length);
			}
			catch (Streaming.Ended e) {
				ended = true;
				throw e;
			}
			catch (IOException e) {
				throw failed(e);
			}
		}

		// The exchange's failure, a timeout or an interrupt, the first recorded, the exchange cancelled, closing its
		// connection
		private IOException failed(IOException exception) {
			if (failure == null) {
				failure = exception;
				requireNonNull(response).cancel(true);
			}

			return failure;
		}

		private HttpRequest request(String url, String[] headers, Sending sending) {
			return HttpRequest.newBuilder()
							.uri(URI.create(url))
							.POST(sending)
							.headers(headers)
							.header(ACCEPT_ENCODING, GZIP)
							.build();
		}

		// The response, the request sent first, then waited for no longer than the socket timeout; the exchange cancelled,
		// closing its connection, where it times out or the thread is interrupted, as HttpClient.send() cancels it
		private HttpResponse<InputStream> response(CompletableFuture<HttpResponse<InputStream>> response, Sending sending,
																							 String url) throws IOException {
			try {
				if (socketTimeout == 0) {
					return response.get();
				}
				send(response, sending, url);

				return response.get(socketTimeout, MILLISECONDS);
			}
			catch (TimeoutException e) {
				throw timeout(response, "No response within " + socketTimeout + " ms: " + url, e);
			}
			catch (InterruptedException e) {
				response.cancel(true);
				// Reported as an IOException reports an interrupt, the thread's interrupt status kept
				Thread.currentThread().interrupt();
				InterruptedIOException interrupted = new InterruptedIOException("Interrupted: " + url);
				interrupted.initCause(e);

				throw interrupted;
			}
			catch (ExecutionException e) {
				throw failure(e.getCause(), url);
			}
		}

		// Waits for the request to be sent, or answered before it is, for as long as sending it goes on, failing where nothing
		// more of it is sent within the socket timeout, its length and the link's speed not bounded
		private void send(CompletableFuture<HttpResponse<InputStream>> response, Sending sending, String url)
						throws InterruptedException, ExecutionException, SocketTimeoutException {
			CompletableFuture<Object> sentOrAnswered = CompletableFuture.anyOf(sending.sent, response);
			long sent = sending.bytes.get();
			while (true) {
				try {
					sentOrAnswered.get(socketTimeout, MILLISECONDS);

					return;
				}
				catch (TimeoutException e) {
					long sentSince = sending.bytes.get();
					if (sentSince == sent) {
						throw timeout(response, "Nothing more of the request sent within " + socketTimeout + " ms: " + url, e);
					}
					sent = sentSince;
				}
			}
		}

		// Decompressed as it is read, an empty body left as it is, GZIPInputStream reading a header on construction; a read
		// blocking for longer than the socket timeout ending the exchange
		private InputStream body(HttpResponse<InputStream> response) throws IOException {
			InputStream received = socketTimeout > 0 ? new ResponseBody(response.body(), socketTimeout) : response.body();
			boolean gzip = response.headers().firstValue(CONTENT_ENCODING)
							.map(GZIP::equalsIgnoreCase)
							.orElse(false);
			if (!gzip) {
				return received;
			}
			try {
				PushbackInputStream body = new PushbackInputStream(received);
				int first = body.read();
				if (first == -1) {
					return body;
				}
				body.unread(first);

				return new GZIPInputStream(body);
			}
			catch (IOException | RuntimeException e) {
				received.close();
				throw e;
			}
		}
	}

	// The exchange cancelled, closing its connection, a timeout reported as HttpURLConnection reports one, callers not
	// having to know of java.net.http
	private static SocketTimeoutException timeout(CompletableFuture<?> response, String message, TimeoutException cause) {
		response.cancel(true);
		SocketTimeoutException timeout = new SocketTimeoutException(message);
		timeout.initCause(cause);

		return timeout;
	}

	// What the exchange failed with, a timeout connecting reported as HttpURLConnection reports one; a failure to connect
	// naming the server, the JDK's ConnectException having no message before JDK 26, a refusal shown as nothing but its type
	private static IOException failure(Throwable cause, String url) {
		if (cause instanceof HttpTimeoutException) {
			SocketTimeoutException timeout = new SocketTimeoutException(cause.getMessage() + ": " + server(url));
			timeout.initCause(cause);

			return timeout;
		}
		if (cause instanceof ConnectException) {
			String message = cause.getMessage();
			ConnectException connect = new ConnectException((message == null || message.isBlank() ? "Unable to connect" : message) + ": " + server(url));
			connect.initCause(cause);

			return connect;
		}
		if (cause instanceof IOException) {
			return (IOException) cause;
		}
		if (cause instanceof RuntimeException) {
			throw (RuntimeException) cause;
		}
		if (cause instanceof Error) {
			throw (Error) cause;
		}

		return new IOException(cause);
	}

	// The server of the given url, its scheme, host and port, http://localhost:8080 say
	private static String server(String url) {
		URI uri = URI.create(url);

		return uri.getScheme() + "://" + uri.getRawAuthority();
	}

	// The response body as received, a read blocking for longer than the socket timeout closing it, which fails the read,
	// reported as a timeout, as HttpURLConnection reports one
	private static final class ResponseBody extends FilterInputStream {

		private final int socketTimeout;
		private final Watchdog watchdog;

		private ResponseBody(InputStream body, int socketTimeout) {
			super(body);
			this.socketTimeout = socketTimeout;
			this.watchdog = new Watchdog(socketTimeout, this::abort);
		}

		@Override
		public int read() throws IOException {
			watchdog.blocking();
			try {
				return ended(super.read());
			}
			catch (IOException e) {
				throw stalled(e);
			}
			finally {
				watchdog.unblocked();
			}
		}

		@Override
		public int read(byte[] bytes, int offset, int length) throws IOException {
			watchdog.blocking();
			try {
				return ended(super.read(bytes, offset, length));
			}
			catch (IOException e) {
				throw stalled(e);
			}
			finally {
				watchdog.unblocked();
			}
		}

		@Override
		public long skip(long count) throws IOException {
			watchdog.blocking();
			try {
				return super.skip(count);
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
			watchdog.close();
			super.close();
		}

		// the end of the body, nothing more to watch
		private int ended(int read) {
			if (read == -1) {
				watchdog.close();
			}

			return read;
		}

		private IOException stalled(IOException exception) {
			if (!watchdog.stalled()) {
				return exception;
			}
			SocketTimeoutException timeout = new SocketTimeoutException("Nothing more of the response received within " +
							socketTimeout + " ms");
			timeout.initCause(exception);

			return timeout;
		}

		private void abort() {
			try {
				in.close();
			}
			catch (IOException e) {
				// closed regardless, the read failing
			}
		}
	}

	// The request body as it is handed on to be sent, counted, which the client does as it writes it, and when all of it
	// has been; an empty one, which the client never asks for, sent from the start
	private static final class Sending implements BodyPublisher {

		private final BodyPublisher body;
		private final AtomicLong bytes = new AtomicLong();
		private final CompletableFuture<@Nullable Void> sent = new CompletableFuture<>();

		private Sending(BodyPublisher body) {
			this.body = body;
			if (body.contentLength() == 0) {
				sent.complete(null);
			}
		}

		@Override
		public long contentLength() {
			return body.contentLength();
		}

		@Override
		public void subscribe(Flow.Subscriber<? super ByteBuffer> subscriber) {
			body.subscribe(new Flow.Subscriber<ByteBuffer>() {

				@Override
				public void onSubscribe(Flow.Subscription subscription) {
					subscriber.onSubscribe(subscription);
				}

				@Override
				public void onNext(ByteBuffer item) {
					bytes.addAndGet(item.remaining());
					subscriber.onNext(item);
				}

				@Override
				public void onError(Throwable throwable) {
					subscriber.onError(throwable);
				}

				@Override
				public void onComplete() {
					subscriber.onComplete();
					sent.complete(null);
				}
			});
		}
	}

	private static final class SynchronousExecutor implements Executor {

		@Override
		public void execute(Runnable command) {
			command.run();
		}
	}
}
