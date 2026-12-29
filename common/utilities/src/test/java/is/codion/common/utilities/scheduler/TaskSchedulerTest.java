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
 * Copyright (c) 2012 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.utilities.scheduler;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static java.util.stream.Collectors.toList;
import static org.junit.jupiter.api.Assertions.*;

public class TaskSchedulerTest {

	private final TaskScheduler.Task task = () -> {};

	@Test
	void constructorNegativeInterval() {
		assertThrows(IllegalArgumentException.class, () -> TaskScheduler.builder().task(task).interval(-1, TimeUnit.SECONDS));
	}

	@Test
	void constructorNegativeInitialDelay() {
		assertThrows(IllegalArgumentException.class, () -> TaskScheduler.builder().task(task)
						.interval(1, TimeUnit.SECONDS)
						.initialDelay(-1));
	}

	@Test
	void constructorNullTask() {
		assertThrows(NullPointerException.class, () -> TaskScheduler.builder().task(null));
	}

	@Test
	void constructorNullTimUnit() {
		assertThrows(NullPointerException.class, () -> TaskScheduler.builder().task(task)
						.interval(1, null));
	}

	@Test
	void constructorNullThreadFactory() {
		assertThrows(NullPointerException.class, () -> TaskScheduler.builder().task(task)
						.interval(1, TimeUnit.SECONDS)
						.threadFactory(null));
	}

	@Test
	void constructorNullOnException() {
		assertThrows(NullPointerException.class, () -> TaskScheduler.builder().task(task)
						.interval(1, TimeUnit.SECONDS)
						.onException(null));
	}

	@Test
	void setIntervalNegative() {
		assertThrows(IllegalArgumentException.class, () -> TaskScheduler.builder()
						.task(task)
						.interval(1, TimeUnit.SECONDS)
						.build()
						.interval()
						.set(-1));
	}

	@Test
	void startStop() throws InterruptedException {
		AtomicInteger counter = new AtomicInteger();
		TaskScheduler scheduler = TaskScheduler.builder()
						.task(counter::incrementAndGet)
						.interval(1, TimeUnit.MILLISECONDS).build();
		assertFalse(scheduler.running());
		assertEquals(TimeUnit.MILLISECONDS, scheduler.timeUnit());
		scheduler.start();
		assertTrue(scheduler.running());
		Thread.sleep(100);
		assertTrue(scheduler.running());
		assertNotEquals(0, counter.get());
		scheduler.stop();
		int currentCount = counter.get();
		assertFalse(scheduler.running());
		Thread.sleep(100);
		assertEquals(currentCount, counter.get());
		scheduler.interval().set(2);//still stopped
		assertFalse(scheduler.running());
		scheduler.start();
		assertTrue(scheduler.running());
		Thread.sleep(100);
		assertTrue(scheduler.running());
		assertTrue(counter.get() > currentCount);
		scheduler.stop();
		assertFalse(scheduler.running());
	}

	@Test
	void stopDoesNotInterrupt() throws InterruptedException {
		BlockingTask task = new BlockingTask();
		TaskScheduler scheduler = TaskScheduler.builder()
						.task(task)
						.interval(1, TimeUnit.MILLISECONDS)
						.start();
		task.started.acquire();
		scheduler.stop();
		assertFalse(scheduler.running());
		task.proceed.release();
		assertTrue(task.ended.tryAcquire(5, TimeUnit.SECONDS));
		assertFalse(task.interrupted.get());
	}

	@Test
	void restartDoesNotInterrupt() throws InterruptedException {
		BlockingTask task = new BlockingTask();
		TaskScheduler scheduler = TaskScheduler.builder()
						.task(task)
						.interval(1, TimeUnit.MILLISECONDS)
						.start();
		task.started.acquire();
		scheduler.interval().set(2);
		assertTrue(scheduler.running());
		// The next one waits for the one from before the restart
		assertFalse(task.started.tryAcquire(100, TimeUnit.MILLISECONDS));
		task.proceed.release();
		assertTrue(task.ended.tryAcquire(5, TimeUnit.SECONDS));
		assertFalse(task.interrupted.get());
		assertTrue(task.started.tryAcquire(5, TimeUnit.SECONDS));
		scheduler.stop();
		task.proceed.release();
	}

	@Test
	void stoppedWhileWaiting() throws InterruptedException {
		BlockingTask task = new BlockingTask();
		TaskScheduler scheduler = TaskScheduler.builder()
						.task(task)
						.interval(1, TimeUnit.MILLISECONDS)
						.start();
		task.started.acquire();
		scheduler.start();
		Thread.sleep(50);// the next one now waiting
		scheduler.stop();
		task.proceed.release();
		assertTrue(task.ended.tryAcquire(5, TimeUnit.SECONDS));
		assertFalse(task.started.tryAcquire(100, TimeUnit.MILLISECONDS));
	}

	@Test
	void exceptionStops() throws InterruptedException {
		Exception exception = new Exception("The second run");
		AtomicInteger runs = new AtomicInteger();
		AtomicReference<TaskScheduler> scheduler = new AtomicReference<>();
		List<Throwable> uncaught = new CopyOnWriteArrayList<>();
		List<Boolean> running = new CopyOnWriteArrayList<>();
		Semaphore handled = new Semaphore(0);
		scheduler.set(TaskScheduler.builder()
						.task(() -> {
							if (runs.incrementAndGet() == 2) {
								throw exception;
							}
						})
						.interval(1, TimeUnit.MILLISECONDS)
						.threadFactory(threadFactory(e -> {
							uncaught.add(e);
							running.add(scheduler.get().running());
							handled.release();
						}))
						.build());
		scheduler.get().start();
		assertTrue(handled.tryAcquire(5, TimeUnit.SECONDS));
		assertEquals(singletonList(exception), uncaught);
		// Already stopped when the exception is handled
		assertEquals(singletonList(false), running);
		Thread.sleep(50);
		assertEquals(2, runs.get());
		scheduler.get().interval().set(2);// still stopped
		assertFalse(scheduler.get().running());
		// and can be started again
		scheduler.get().start();
		assertTrue(scheduler.get().running());
		Thread.sleep(50);
		assertTrue(runs.get() > 2);
		assertTrue(scheduler.get().running());
		scheduler.get().stop();
	}

	@Test
	void onExceptionCarriesOn() throws InterruptedException {
		List<Throwable> uncaught = new CopyOnWriteArrayList<>();
		List<TaskScheduler> schedulers = new CopyOnWriteArrayList<>();
		List<Exception> exceptions = new CopyOnWriteArrayList<>();
		AtomicInteger runs = new AtomicInteger();
		Semaphore fourth = new Semaphore(0);
		TaskScheduler scheduler = TaskScheduler.builder()
						.task(() -> {
							if (runs.incrementAndGet() == 4) {
								fourth.release();
							}
							else if (runs.get() < 4) {
								throw new Exception("Run " + runs.get());
							}
						})
						.interval(1, TimeUnit.MILLISECONDS)
						.threadFactory(threadFactory(uncaught::add))
						.onException((taskScheduler, exception) -> {
							schedulers.add(taskScheduler);
							exceptions.add(exception);
						})
						.start();
		assertTrue(fourth.tryAcquire(5, TimeUnit.SECONDS));
		assertTrue(scheduler.running());
		scheduler.stop();
		assertEquals(asList("Run 1", "Run 2", "Run 3"), exceptions.stream()
						.map(Exception::getMessage)
						.collect(toList()));
		schedulers.forEach(taskScheduler -> assertSame(scheduler, taskScheduler));
		assertTrue(uncaught.isEmpty());
	}

	@Test
	void onExceptionStops() throws InterruptedException {
		List<Throwable> uncaught = new CopyOnWriteArrayList<>();
		AtomicInteger runs = new AtomicInteger();
		Semaphore handled = new Semaphore(0);
		TaskScheduler scheduler = TaskScheduler.builder()
						.task(() -> {
							throw new Exception("Run " + runs.incrementAndGet());
						})
						.interval(1, TimeUnit.MILLISECONDS)
						.threadFactory(threadFactory(uncaught::add))
						.onException((taskScheduler, exception) -> {
							if (runs.get() == 3) {
								taskScheduler.stop();
								handled.release();
							}
						})
						.start();
		assertTrue(handled.tryAcquire(5, TimeUnit.SECONDS));
		assertFalse(scheduler.running());
		Thread.sleep(50);
		assertEquals(3, runs.get());
		assertTrue(uncaught.isEmpty());
	}

	@Test
	void onExceptionNotHandled() throws InterruptedException {
		// Thrown by the handler, and an error, which does not reach it
		RuntimeException exception = new RuntimeException("The handler");
		assertUncaught(() -> {
			throw new Exception("The task");
		}, exception, exception);
		Error error = new AssertionError("The task");
		assertUncaught(() -> {
			throw error;
		}, exception, error);
	}

	private static void assertUncaught(TaskScheduler.Task task, RuntimeException thrownByHandler, Throwable expected) throws InterruptedException {
		List<Throwable> uncaught = new CopyOnWriteArrayList<>();
		Semaphore handled = new Semaphore(0);
		TaskScheduler scheduler = TaskScheduler.builder()
						.task(task)
						.interval(1, TimeUnit.MILLISECONDS)
						.threadFactory(threadFactory(e -> {
							uncaught.add(e);
							handled.release();
						}))
						.onException((taskScheduler, exception) -> {
							throw thrownByHandler;
						})
						.start();
		assertTrue(handled.tryAcquire(5, TimeUnit.SECONDS));
		assertFalse(scheduler.running());
		Thread.sleep(50);
		assertEquals(singletonList(expected), uncaught);
	}

	private static ThreadFactory threadFactory(Consumer<Throwable> uncaught) {
		return runnable -> {
			Thread thread = new Thread(runnable);
			thread.setDaemon(true);
			thread.setUncaughtExceptionHandler((t, e) -> uncaught.accept(e));

			return thread;
		};
	}

	private static final class BlockingTask implements TaskScheduler.Task {

		private final Semaphore started = new Semaphore(0);
		private final Semaphore proceed = new Semaphore(0);
		private final Semaphore ended = new Semaphore(0);
		private final AtomicBoolean interrupted = new AtomicBoolean();

		@Override
		public void execute() {
			started.release();
			try {
				proceed.acquire();
			}
			catch (InterruptedException e) {
				interrupted.set(true);
			}
			ended.release();
		}
	}
}
