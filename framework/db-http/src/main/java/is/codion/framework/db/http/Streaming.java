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

import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.Serial;
import java.net.SocketTimeoutException;
import java.net.http.HttpRequest.BodyPublisher;
import java.nio.ByteBuffer;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.NANOSECONDS;

/**
 * A request body of unknown length for {@link JdkHttpTransport}, sent as it is written. The writer, the thread sending
 * the request, fills parts and queues them, a few at most, waiting while the queue is full. The client takes them as it
 * asks for them, on its own threads, its selector's included, so taking never blocks: a drain loop, guarded by a
 * counter rather than a lock, the client asking for more from within {@code onNext()}, on the same thread.
 * <p>The writer fails as a timeout where nothing is taken within the socket timeout, as an interrupt where interrupted,
 * and with {@link Ended} where the exchange ends first, answered or failed, which the caller then reports. Written once:
 * a second subscription fails.
 */
final class Streaming implements BodyPublisher {

	private static final int PART = 64 * 1024;
	private static final int QUEUED = 4;

	private final String url;
	private final int timeout;
	private final Queue<ByteBuffer> parts = new ConcurrentLinkedQueue<>();
	private final AtomicInteger queued = new AtomicInteger();
	private final AtomicLong taken = new AtomicLong();
	private final AtomicLong demand = new AtomicLong();
	private final AtomicInteger work = new AtomicInteger();
	private final AtomicBoolean subscribed = new AtomicBoolean();
	private final Object handed = new Object();

	private volatile Flow.@Nullable Subscriber<? super ByteBuffer> subscriber;
	private volatile boolean completed;
	private volatile boolean ended;
	private volatile @Nullable Throwable failure;

	// the drain loop's
	private boolean terminated;
	// the writer's
	private ByteBuffer part = ByteBuffer.allocate(PART);

	/**
	 * @param url the request's url, for messages
	 * @param timeout the longest the writer waits for the client to take a part, in milliseconds, zero for no limit
	 */
	Streaming(String url, int timeout) {
		this.url = url;
		this.timeout = timeout;
	}

	@Override
	public long contentLength() {
		return -1;
	}

	@Override
	public void subscribe(Flow.Subscriber<? super ByteBuffer> subscriber) {
		if (!subscribed.compareAndSet(false, true)) {
			subscriber.onSubscribe(new Flow.Subscription() {
				@Override
				public void request(long n) {}

				@Override
				public void cancel() {}
			});
			subscriber.onError(new IllegalStateException("A streamed request body is sent once: " + url));
			return;
		}
		// published once onSubscribe() returns, nothing delivered before, a writer failing meanwhile included, a request
		// from within onSubscribe() delivered by the drain after it
		subscriber.onSubscribe(new Flow.Subscription() {
			@Override
			public void request(long n) {
				if (n <= 0) {
					fail(new IllegalArgumentException("A non-positive request: " + n));
					return;
				}
				demand.getAndAccumulate(n, (current, added) -> current + added < 0 ? Long.MAX_VALUE : current + added);
				drain();
			}

			@Override
			public void cancel() {
				end();
			}
		});
		this.subscriber = subscriber;
		drain();
	}

	/**
	 * Writes to the body, the writer's, waiting while the queue is full
	 * @param bytes the bytes
	 * @param offset the offset
	 * @param length the length
	 * @throws SocketTimeoutException in case nothing is taken within the timeout
	 * @throws InterruptedIOException in case the thread is interrupted, the interrupt status kept
	 * @throws Ended in case the exchange has ended
	 */
	void write(byte[] bytes, int offset, int length) throws IOException {
		while (length > 0) {
			int count = Math.min(length, part.remaining());
			part.put(bytes, offset, count);
			offset += count;
			length -= count;
			if (!part.hasRemaining()) {
				hand(part);
				part = ByteBuffer.allocate(PART);
			}
		}
	}

	/**
	 * Ends the body, the writer's, the last part queued
	 * @throws SocketTimeoutException in case nothing is taken within the timeout
	 * @throws InterruptedIOException in case the thread is interrupted, the interrupt status kept
	 * @throws Ended in case the exchange has ended
	 */
	void complete() throws IOException {
		if (part.position() > 0) {
			hand(part);
			part = ByteBuffer.allocate(0);
		}
		completed = true;
		drain();
	}

	/**
	 * Fails the body, the writer having failed, the client then breaking the exchange off
	 * @param failure the failure
	 */
	void fail(Throwable failure) {
		this.failure = failure;
		wake();
		drain();
	}

	/**
	 * The exchange ended, answered, failed or cancelled, the writer woken
	 */
	void end() {
		ended = true;
		wake();
		drain();
	}

	private void hand(ByteBuffer full) throws IOException {
		full.flip();
		synchronized (handed) {
			long seen = taken.get();
			long deadline = System.nanoTime() + MILLISECONDS.toNanos(timeout);
			while (queued.get() >= QUEUED && !ended) {
				long remaining = deadline - System.nanoTime();
				if (timeout > 0 && remaining <= 0) {
					throw new SocketTimeoutException("Nothing more of the request sent within " + timeout + " ms: " + url);
				}
				try {
					if (timeout > 0) {
						NANOSECONDS.timedWait(handed, remaining);
					}
					else {
						handed.wait();
					}
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					throw new InterruptedIOException("Interrupted while sending: " + url);
				}
				long now = taken.get();
				if (now != seen) {
					seen = now;
					deadline = System.nanoTime() + MILLISECONDS.toNanos(timeout);
				}
			}
		}
		if (ended) {
			throw new Ended(url);
		}
		if (Thread.currentThread().isInterrupted()) {
			throw new InterruptedIOException("Interrupted while sending: " + url);
		}
		queued.incrementAndGet();
		parts.offer(full);
		drain();
	}

	private void wake() {
		synchronized (handed) {
			handed.notifyAll();
		}
	}

	private void drain() {
		if (work.getAndIncrement() != 0) {
			return;
		}
		int missed = 1;
		while (missed != 0) {
			Flow.Subscriber<? super ByteBuffer> current = subscriber;
			if (current != null && !terminated) {
				deliver(current);
			}
			missed = work.addAndGet(-missed);
		}
	}

	private void deliver(Flow.Subscriber<? super ByteBuffer> current) {
		while (true) {
			if (ended) {
				terminated = true;
				parts.clear();
				return;
			}
			Throwable failed = failure;
			if (failed != null) {
				terminated = true;
				parts.clear();
				current.onError(failed);
				return;
			}
			if (demand.get() > 0) {
				ByteBuffer next = parts.poll();
				if (next != null) {
					demand.decrementAndGet();
					queued.decrementAndGet();
					taken.incrementAndGet();
					wake();
					current.onNext(next);
					continue;
				}
			}
			if (completed && parts.isEmpty()) {
				terminated = true;
				current.onComplete();
			}
			return;
		}
	}

	/**
	 * The exchange ended before the body was written, answered or failed, which the caller reports
	 */
	static final class Ended extends IOException {

		@Serial
		private static final long serialVersionUID = 1;

		private Ended(String url) {
			super("The exchange ended before the request was sent: " + url);
		}
	}
}
