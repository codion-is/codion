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
 * Copyright (c) 2021 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.model.worker;

import is.codion.common.model.CancelException;
import is.codion.common.model.worker.ProgressWorker.Progress;
import is.codion.common.model.worker.ProgressWorker.ProgressResultTask;
import is.codion.common.model.worker.ProgressWorker.ProgressTask;
import is.codion.common.model.worker.ProgressWorker.ResultTask;
import is.codion.common.model.worker.ProgressWorker.Task;
import is.codion.common.model.worker.ProgressWorker.TaskHandler;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.dispatch.Dispatcher;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static java.util.Collections.synchronizedList;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;

public final class ProgressWorkerTest {

	@Test
	void test() throws Exception {
		Value<Integer> progressValue = Value.nullable();
		Value<String> messageValue = Value.nullable();

		List<Integer> stateChanges = new ArrayList<>();

		ProgressResultTask<Integer, String> task = progress -> {
			Thread.sleep(100);
			progress.report(100);
			progress.publish("Done");

			return 42;
		};
		ProgressWorker.builder()
						.task(task)
						.onStarted(() -> stateChanges.add(0))
						.onProgress(progress -> progressValue.set(progress.value()))
						.onPublish(chunks -> messageValue.set(chunks.get(0)))
						.onDone(() -> {
							stateChanges.add(1);
							assertEquals(100, progressValue.get());
							assertEquals("Done", messageValue.get());
						})
						.onResult(result -> {
							stateChanges.add(2);
							assertEquals(42, result);
							assertEquals(3, stateChanges.size());
							//sanity check the order of state changes
							for (int i = 0; i < stateChanges.size(); i++) {
								assertEquals(Integer.valueOf(i), stateChanges.get(i));
							}
						})
						.onCancelled(() -> {})
						.onException(exception -> {})
						.execute()
						.get();
	}

	@Test
	void progressWorkerException() throws Exception {
		AtomicBoolean onStartedCalled = new AtomicBoolean();
		AtomicBoolean onDoneCalled = new AtomicBoolean();
		AtomicBoolean onExceptionCalled = new AtomicBoolean();
		AtomicReference<Exception> caughtException = new AtomicReference<>();

		CountDownLatch latch = new CountDownLatch(1);

		Exception testException = new RuntimeException("Test exception");

		ResultTask<Integer> task = () -> {
			throw testException;
		};

		ProgressWorker<Integer, ?> worker = ProgressWorker.builder()
						.task(task)
						.onStarted(() -> onStartedCalled.set(true))
						.onDone(() -> onDoneCalled.set(true))
						.onException(exception -> {
							onExceptionCalled.set(true);
							caughtException.set(exception);
							latch.countDown();
						})
						.execute();

		assertTrue(latch.await(5, TimeUnit.SECONDS));

		assertTrue(onStartedCalled.get());
		assertTrue(onDoneCalled.get());
		assertTrue(onExceptionCalled.get());
		assertEquals(testException, caughtException.get());

		// onResult should not be called when exception occurs
		assertThrows(Exception.class, worker::get);
	}

	@Test
	void progressWorkerCancellation() throws Exception {
		CountDownLatch taskStartedLatch = new CountDownLatch(1);
		CountDownLatch cancelledLatch = new CountDownLatch(1);

		AtomicBoolean onCancelledCalled = new AtomicBoolean();
		AtomicBoolean onDoneCalled = new AtomicBoolean();
		AtomicBoolean onResultCalled = new AtomicBoolean();

		Task task = () -> {
			taskStartedLatch.countDown();
			// Sleep long enough to allow cancellation
			Thread.sleep(1000);
		};

		ProgressWorker<?, ?> worker = ProgressWorker.builder()
						.task(task)
						.interruptible(true)
						.onDone(() -> onDoneCalled.set(true))
						.onCancelled(() -> {
							onCancelledCalled.set(true);
							cancelledLatch.countDown();
						})
						.onResult(result -> onResultCalled.set(true))
						.execute();

		// Wait for task to start
		assertTrue(taskStartedLatch.await(5, TimeUnit.SECONDS));

		// Cancel the worker
		worker.cancel();

		// Wait for cancellation to be processed
		assertTrue(cancelledLatch.await(5, TimeUnit.SECONDS));

		assertTrue(onDoneCalled.get());
		assertTrue(onCancelledCalled.get());
		assertFalse(onResultCalled.get());
		assertTrue(worker.cancelled());
	}

	@Test
	void progressWorkerCancelException() throws Exception {
		CountDownLatch latch = new CountDownLatch(1);
		AtomicBoolean onCancelledCalled = new AtomicBoolean();

		// Test CancelException handling
		ResultTask<Integer> task = () -> {
			throw new CancelException();
		};

		ProgressWorker.builder()
						.task(task)
						.onCancelled(() -> {
							onCancelledCalled.set(true);
							latch.countDown();
						})
						.execute();

		assertTrue(latch.await(5, TimeUnit.SECONDS));
		assertTrue(onCancelledCalled.get());
	}

	@Test
	void progressWorkerInterruption() throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());

			// a task throwing InterruptedException, without having been cancelled, is cancelled
			CountDownLatch interruptedLatch = new CountDownLatch(1);
			dispatcher.execute(ProgressWorker.builder()
							.task(() -> {
								throw new InterruptedException();
							})
							.dispatcher(dispatcher)
							.onException(exception -> calls.add("exception"))
							.onCancelled(() -> {
								calls.add("cancelled");
								interruptedLatch.countDown();
							}));
			assertTrue(interruptedLatch.await(5, SECONDS));
			dispatcher.flush();
			assertEquals(asList("cancelled"), calls);

			// cancelled with interruption
			calls.clear();
			CountDownLatch startedLatch = new CountDownLatch(1);
			CountDownLatch cancelledLatch = new CountDownLatch(1);
			ProgressWorker<?, ?> worker = dispatcher.execute(ProgressWorker.builder()
							.task(() -> {
								startedLatch.countDown();
								Thread.sleep(5000);
							})
							.interruptible(true)
							.dispatcher(dispatcher)
							.onDone(() -> calls.add("done"))
							.onException(exception -> calls.add("exception"))
							.onCancelled(() -> {
								calls.add("cancelled");
								cancelledLatch.countDown();
							}));
			assertTrue(startedLatch.await(5, SECONDS));
			worker.cancel();
			assertTrue(cancelledLatch.await(5, SECONDS));
			dispatcher.flush();
			assertEquals(asList("done", "cancelled"), calls);
			assertTrue(dispatcher.uncaught.isEmpty());
		}
	}

	@Test
	void progressWorkerWorking() throws Exception {
		// true before started, false after done, before the result is handled
		List<String> calls = synchronizedList(new ArrayList<>());
		CountDownLatch latch = new CountDownLatch(1);
		ProgressWorker.builder()
						.task(() -> "result")
						.onStarted(() -> calls.add("started"))
						.onWorking(working -> calls.add("working " + working))
						.onDone(() -> calls.add("done"))
						.onResult(result -> {
							calls.add(result);
							latch.countDown();
						})
						.execute();
		assertTrue(latch.await(10, TimeUnit.SECONDS));
		assertEquals(asList("working true", "started", "done", "working false", "result"), calls);

		// without an onStarted handler, and with an exception
		calls.clear();
		CountDownLatch exceptionLatch = new CountDownLatch(1);
		ProgressWorker.builder()
						.task(() -> {
							throw new IllegalStateException("failed");
						})
						.onWorking(working -> calls.add("working " + working))
						.onException(exception -> {
							calls.add(exception.getMessage());
							exceptionLatch.countDown();
						})
						.execute();
		assertTrue(exceptionLatch.await(10, TimeUnit.SECONDS));
		assertEquals(asList("working true", "working false", "failed"), calls);

		// a handler based task
		calls.clear();
		CountDownLatch handlerLatch = new CountDownLatch(1);
		ProgressWorker.builder()
						.task(new ProgressWorker.ResultTaskHandler<String>() {
							@Override
							public String execute() {
								return "handled";
							}

							@Override
							public void onWorking(boolean working) {
								calls.add("working " + working);
							}

							@Override
							public void onResult(String result) {
								calls.add(result);
								handlerLatch.countDown();
							}
						})
						.execute();
		assertTrue(handlerLatch.await(10, TimeUnit.SECONDS));
		assertEquals(asList("working true", "working false", "handled"), calls);

		// cancelled before it started, never working
		calls.clear();
		CountDownLatch cancelledLatch = new CountDownLatch(1);
		ProgressWorker<String, ?> cancelled = ProgressWorker.builder()
						.task(() -> "never")
						.onWorking(working -> calls.add("working " + working))
						.onCancelled(() -> {
							calls.add("cancelled");
							cancelledLatch.countDown();
						})
						.build();
		cancelled.cancel();
		cancelled.execute();
		assertTrue(cancelledLatch.await(10, TimeUnit.SECONDS));
		assertEquals(asList("cancelled"), calls);
	}

	@Test
	void progressWorkerMultipleCallbacks() throws Exception {
		Value<Integer> progressValue = Value.nullable();
		List<String> publishedMessages = new ArrayList<>();
		CountDownLatch latch = new CountDownLatch(1);

		ProgressResultTask<String, String> task = progress -> {
			progress.report(25);
			progress.publish("25% complete");
			Thread.sleep(50);

			progress.report(50);
			progress.publish("50% complete");
			Thread.sleep(50);

			progress.report(75);
			progress.publish("75% complete");
			Thread.sleep(50);

			progress.report(100);
			progress.publish("100% complete");

			return "Task completed";
		};

		ProgressWorker.builder()
						.task(task)
						.onProgress(progress -> progressValue.set(progress.value()))
						.onPublish(publishedMessages::addAll)
						.onResult(result -> {
							assertEquals("Task completed", result);
							assertEquals(100, progressValue.get());
							// Due to SwingWorker behavior, we should have received all messages
							assertTrue(publishedMessages.contains("100% complete"));
							latch.countDown();
						})
						.execute();

		assertTrue(latch.await(10, TimeUnit.SECONDS));
	}

	@Test
	void progressWorkerResultTask() throws Exception {
		CountDownLatch latch = new CountDownLatch(1);
		AtomicReference<String> resultRef = new AtomicReference<>();

		ResultTask<String> task = () -> {
			Thread.sleep(50);
			return "Result from task";
		};

		ProgressWorker.builder()
						.task(task)
						.onResult(result -> {
							resultRef.set(result);
							latch.countDown();
						})
						.execute();

		assertTrue(latch.await(5, TimeUnit.SECONDS));
		assertEquals("Result from task", resultRef.get());
	}

	@Test
	void progressWorkerVoidTask() throws Exception {
		CountDownLatch latch = new CountDownLatch(1);
		AtomicBoolean taskExecuted = new AtomicBoolean();

		Task task = () -> {
			Thread.sleep(50);
			taskExecuted.set(true);
		};

		ProgressWorker.builder()
						.task(task)
						.onDone(latch::countDown)
						.execute();

		assertTrue(latch.await(5, TimeUnit.SECONDS));
		assertTrue(taskExecuted.get());
	}

	@Test
	void progressWorkerProgressTask() throws Exception {
		List<Integer> progressReports = new ArrayList<>();
		CountDownLatch latch = new CountDownLatch(1);

		ProgressTask<String> task = progress -> {
			for (int i = 0; i <= 100; i += 25) {
				progress.report(i);
				progress.publish("Progress: " + i + "%");
				Thread.sleep(20);
			}
		};

		ProgressWorker.builder()
						.task(task)
						.onProgress(progress -> progressReports.add(progress.value()))
						.onDone(latch::countDown)
						.execute();

		assertTrue(latch.await(5, TimeUnit.SECONDS));
		assertFalse(progressReports.isEmpty());
		assertTrue(progressReports.contains(100));
	}

	@Test
	void handlerOnExceptionWiredOnlyWhenOverridden() throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());
			TaskHandler notOverriding = () -> {
				throw new IllegalStateException("failed");
			};

			// the default does not rethrow before the builder handler
			CountDownLatch builderLatch = new CountDownLatch(1);
			dispatcher.execute(ProgressWorker.builder()
							.task(notOverriding)
							.dispatcher(dispatcher)
							.onException(exception -> {
								calls.add("builder " + exception.getMessage());
								builderLatch.countDown();
							}));
			assertTrue(builderLatch.await(5, SECONDS));
			dispatcher.flush();
			assertEquals(asList("builder failed"), calls);
			assertTrue(dispatcher.uncaught.isEmpty());

			// an override calling the default does not handle it either, as R8 adds one to an implementation not declaring it
			calls.clear();
			CountDownLatch forwardingLatch = new CountDownLatch(1);
			dispatcher.execute(ProgressWorker.builder()
							.task(new TaskHandler() {
								@Override
								public void execute() {
									throw new IllegalStateException("failed");
								}

								@Override
								public void onException(Exception exception) {
									TaskHandler.super.onException(exception);
								}
							})
							.dispatcher(dispatcher)
							.onException(exception -> {
								calls.add("builder " + exception.getMessage());
								forwardingLatch.countDown();
							}));
			assertTrue(forwardingLatch.await(5, SECONDS));
			dispatcher.flush();
			assertEquals(asList("builder failed"), calls);
			assertTrue(dispatcher.uncaught.isEmpty());

			// an override is called before the builder handler
			calls.clear();
			CountDownLatch overridingLatch = new CountDownLatch(1);
			dispatcher.execute(ProgressWorker.builder()
							.task(new TaskHandler() {
								@Override
								public void execute() {
									throw new IllegalStateException("failed");
								}

								@Override
								public void onException(Exception exception) {
									calls.add("handler " + exception.getMessage());
								}
							})
							.dispatcher(dispatcher)
							.onException(exception -> {
								calls.add("builder " + exception.getMessage());
								overridingLatch.countDown();
							}));
			assertTrue(overridingLatch.await(5, SECONDS));
			dispatcher.flush();
			assertEquals(asList("handler failed", "builder failed"), calls);
			assertTrue(dispatcher.uncaught.isEmpty());

			// without any onException handler, the exception is rethrown on the dispatch thread
			dispatcher.execute(ProgressWorker.builder()
							.task(notOverriding)
							.dispatcher(dispatcher));
			assertEquals("failed", dispatcher.nextUncaught().getMessage());
		}
	}

	@Test
	void handlerExceptionKeepsLifecycle() throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());

			// a throwing onDone handler prevents neither the remaining handlers nor onWorking(false)
			dispatcher.execute(ProgressWorker.builder()
							.task(() -> "result")
							.dispatcher(dispatcher)
							.onWorking(working -> calls.add("working " + working))
							.onDone(() -> {
								throw new IllegalStateException("onDone");
							})
							.onDone(() -> calls.add("done"))
							.onSuccess(() -> calls.add("success"))
							.onResult(calls::add));
			assertEquals("onDone", dispatcher.nextUncaught().getMessage());
			assertEquals(asList("working true", "done", "working false", "result", "success"), calls);
		}
	}

	@Test
	void handlerExceptionKeepsOutcome() throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());

			// a handler exception does not change the outcome
			dispatcher.execute(ProgressWorker.builder()
							.task(() -> "result")
							.dispatcher(dispatcher)
							.onResult(result -> {
								throw new CancellationException("onResult");
							})
							.onResult(calls::add)
							.onCancelled(() -> calls.add("cancelled")));
			assertEquals("onResult", dispatcher.nextUncaught().getMessage());
			assertEquals(asList("result"), calls);
		}
	}

	@Test
	void handlerExceptionsRethrown() throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());

			// the first handler exception is rethrown, the others suppressed
			dispatcher.execute(ProgressWorker.builder()
							.task(() -> {
								throw new IllegalStateException("task");
							})
							.dispatcher(dispatcher)
							.onException(exception -> {
								throw new IllegalArgumentException("first");
							})
							.onException(exception -> {
								calls.add(exception.getMessage());
								throw new IllegalArgumentException("second");
							}));
			Throwable uncaught = dispatcher.nextUncaught();
			assertEquals("first", uncaught.getMessage());
			assertEquals("second", uncaught.getSuppressed()[0].getMessage());
			assertEquals(asList("task"), calls);

			// handlers rethrowing the same exception
			RuntimeException taskException = new IllegalStateException("task");
			dispatcher.execute(ProgressWorker.builder()
							.task(() -> {
								throw taskException;
							})
							.dispatcher(dispatcher)
							.onException(exception -> {
								throw (RuntimeException) exception;
							})
							.onException(exception -> {
								throw (RuntimeException) exception;
							}));
			uncaught = dispatcher.nextUncaught();
			assertSame(taskException, uncaught);
			assertEquals(0, uncaught.getSuppressed().length);

			// an unhandled task exception takes precedence over handler exceptions
			dispatcher.execute(ProgressWorker.builder()
							.task(() -> {
								throw new IllegalStateException("task");
							})
							.dispatcher(dispatcher)
							.onDone(() -> {
								throw new IllegalArgumentException("onDone");
							}));
			uncaught = dispatcher.nextUncaught();
			assertEquals("task", uncaught.getMessage());
			assertEquals("onDone", uncaught.getSuppressed()[0].getMessage());

			dispatcher.flush();
			assertTrue(dispatcher.uncaught.isEmpty());
		}
	}

	@Test
	void executeOnce() throws Throwable {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			ProgressWorker<?, ?> worker = dispatcher.execute(ProgressWorker.builder()
							.task(() -> {})
							.dispatcher(dispatcher));
			assertThrows(IllegalStateException.class, () -> dispatcher.call(() -> {
				worker.execute();

				return null;
			}));
		}
	}

	@Test
	void getOnDispatchThread() throws Throwable {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			CountDownLatch releaseLatch = new CountDownLatch(1);
			ProgressWorker<?, ?> worker = dispatcher.execute(ProgressWorker.builder()
							.task(() -> {
								releaseLatch.await();

								return "result";
							})
							.dispatcher(dispatcher));
			try {
				// would block the dispatch thread until the task is done
				assertTimeoutPreemptively(Duration.ofSeconds(5), () ->
								assertThrows(IllegalStateException.class, () -> dispatcher.call(worker::get)));
			}
			finally {
				releaseLatch.countDown();
			}
			// off the dispatch thread, or once done
			assertEquals("result", worker.get());
			assertEquals("result", dispatcher.call(worker::get));
		}
	}

	@Test
	void onStartedError() throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());
			CountDownLatch exceptionLatch = new CountDownLatch(1);
			// an Error thrown by an onStarted handler fails the task, which is not run
			dispatcher.execute(ProgressWorker.builder()
							.task(() -> {
								calls.add("task");
							})
							.dispatcher(dispatcher)
							.onWorking(working -> calls.add("working " + working))
							.onStarted(() -> {
								throw new AssertionError("onStarted");
							})
							.onDone(() -> calls.add("done"))
							.onException(exception -> {
								calls.add(exception.getCause().getMessage());
								exceptionLatch.countDown();
							}));
			assertTrue(exceptionLatch.await(5, SECONDS));
			dispatcher.flush();
			assertEquals(asList("working true", "done", "working false", "onStarted"), calls);
			assertTrue(dispatcher.uncaught.isEmpty());
		}
	}

	@Test
	void progressStages() throws Exception {
		// each change reaching the handlers as the whole of the progress, a new maximum starting from 0, 0 indeterminate
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<Progress> reported = synchronizedList(new ArrayList<>());
			ProgressTask<String> task = progress -> {
				progress.message("Downloading");
				progress.maximum(10);
				progress.report(5);
				progress.message("Installing");
				progress.maximum(0);
				progress.cancellable(false);
			};
			ProgressWorker<?, ?> worker = dispatcher.execute(ProgressWorker.builder()
							.task(task)
							.dispatcher(dispatcher)
							.onProgress(reported::add));
			worker.get();
			dispatcher.flush();
			assertEquals(6, reported.size());
			assertProgress(reported.get(0), 0, ProgressWorker.DEFAULT_MAXIMUM, "Downloading");
			assertProgress(reported.get(1), 0, 10, "Downloading");
			assertProgress(reported.get(2), 5, 10, "Downloading");
			assertProgress(reported.get(3), 5, 10, "Installing");
			assertProgress(reported.get(4), 0, 0, "Installing");
			assertFalse(reported.get(3).indeterminate());
			assertTrue(reported.get(4).indeterminate());
			// cancellable until the task says otherwise, the rest as it was
			assertTrue(reported.get(4).cancellable());
			assertProgress(reported.get(5), 0, 0, "Installing");
			assertFalse(reported.get(5).cancellable());
		}
	}

	@Test
	void progressFromSeveralThreads() throws Exception {
		// changes made from two threads, each its own field rising, delivered in the order they were made, never an older
		// state after a newer one, the latest last
		int count = 20_000;
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<Progress> reported = synchronizedList(new ArrayList<>());
			ProgressTask<String> task = progress -> {
				Thread reporting = new Thread(() -> {
					for (int i = 1; i <= count; i++) {
						progress.report(i);
					}
				});
				reporting.start();
				for (int i = 1; i <= count; i++) {
					progress.message(String.valueOf(i));
				}
				reporting.join();
			};
			ProgressWorker<?, ?> worker = dispatcher.execute(ProgressWorker.builder()
							.task(task)
							.dispatcher(dispatcher)
							.onProgress(reported::add));
			worker.get();
			dispatcher.flush();
			int value = 0;
			int message = 0;
			for (Progress progress : reported) {
				int reportedMessage = progress.message().map(Integer::parseInt).orElse(0);
				assertTrue(progress.value() >= value && reportedMessage >= message,
								progress + " delivered after " + value + ", " + message);
				value = progress.value();
				message = reportedMessage;
			}
			assertEquals(count, value);
			assertEquals(count, message);
		}
	}

	@Test
	void negativeMaximum() {
		ProgressTask<String> task = progress -> progress.maximum(-1);
		ExecutionException exception = assertThrows(ExecutionException.class, () -> ProgressWorker.builder()
						.task(task)
						.onException(e -> {})
						.execute()
						.get());
		assertInstanceOf(IllegalArgumentException.class, exception.getCause());
	}

	@Test
	void cancelledNoticedByTheTask() throws Exception {
		// cancelled without an interrupt, which a task using a database connection must not get, noticed between its steps
		CountDownLatch started = new CountDownLatch(1);
		CountDownLatch noticed = new CountDownLatch(1);
		AtomicBoolean interrupted = new AtomicBoolean();
		ProgressTask<String> task = progress -> {
			started.countDown();
			long until = System.nanoTime() + SECONDS.toNanos(5);
			while (!progress.cancelled() && System.nanoTime() < until) {
				Thread.onSpinWait();
			}
			interrupted.set(Thread.currentThread().isInterrupted());
			if (progress.cancelled()) {
				noticed.countDown();
			}
		};
		ProgressWorker<?, ?> worker = ProgressWorker.builder()
						.task(task)
						.execute();
		assertTrue(started.await(5, SECONDS));
		assertTrue(worker.cancel());
		assertTrue(noticed.await(5, SECONDS));
		assertFalse(interrupted.get());
	}

	@Test
	void interruptible() throws Exception {
		CountDownLatch started = new CountDownLatch(1);
		CountDownLatch interrupted = new CountDownLatch(1);
		ProgressWorker<?, ?> worker = ProgressWorker.builder()
						.task(() -> {
							started.countDown();
							try {
								new CountDownLatch(1).await(5, SECONDS);
							}
							catch (InterruptedException e) {
								interrupted.countDown();
							}
						})
						.interruptible(true)
						.execute();
		assertTrue(started.await(5, SECONDS));
		assertTrue(worker.cancel());
		assertTrue(interrupted.await(5, SECONDS));
	}

	private static void assertProgress(Progress progress, int value, int maximum, String message) {
		assertEquals(value, progress.value());
		assertEquals(maximum, progress.maximum());
		assertEquals(message, progress.message().orElse(null));
	}

	@Test
	void cancelledProgressDropped() throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());
			CountDownLatch startedLatch = new CountDownLatch(1);
			CountDownLatch cancelledLatch = new CountDownLatch(1);
			CountDownLatch reportedLatch = new CountDownLatch(1);
			ProgressTask<String> task = progress -> {
				startedLatch.countDown();
				// ignores the interruption, still running when cancelled
				boolean cancelled = false;
				while (!cancelled) {
					try {
						cancelledLatch.await();
						cancelled = true;
					}
					catch (InterruptedException e) {/*ignored*/}
				}
				progress.report(50);
				progress.maximum(10);
				progress.message("message");
				progress.publish("chunk");
				reportedLatch.countDown();
			};
			ProgressWorker<?, ?> worker = dispatcher.execute(ProgressWorker.builder()
							.task(task)
							.interruptible(true)
							.dispatcher(dispatcher)
							.onDone(() -> calls.add("done"))
							.onCancelled(() -> calls.add("cancelled"))
							.onProgress(progress -> calls.add("progress"))
							.onPublish(chunks -> calls.add("publish")));
			assertTrue(startedLatch.await(5, SECONDS));
			worker.cancel();
			cancelledLatch.countDown();
			assertTrue(reportedLatch.await(5, SECONDS));
			dispatcher.flush();
			assertEquals(asList("done", "cancelled"), calls);
		}
	}

	@Test
	void cancelledBeforeStarted() throws Exception {
		// whichever is dispatched first, the onStarted handlers or the ones called when cancelled
		assertNotStarted(true);
		assertNotStarted(false);
	}

	private static void assertNotStarted(boolean startedFirst) throws Exception {
		List<String> calls = new ArrayList<>();
		// what is dispatched, for this thread to run, standing in for a UI thread
		BlockingQueue<Runnable> dispatched = new LinkedBlockingQueue<>();
		CountDownLatch starting = new CountDownLatch(1);
		CountDownLatch cancelled = new CountDownLatch(1);
		CountDownLatch performed = new CountDownLatch(1);
		Thread dispatchThread = Thread.currentThread();
		Dispatcher dispatcher = new Dispatcher() {
			@Override
			public Executor executor() {
				return runnable -> {
					if (Thread.currentThread() != dispatchThread && !startedFirst) {
						starting.countDown();
						try {
							cancelled.await(5, SECONDS);
						}
						catch (InterruptedException e) {
							throw new IllegalStateException(e);
						}
					}
					dispatched.add(runnable);
					starting.countDown();
				};
			}

			@Override
			public boolean bound() {
				return Thread.currentThread() == dispatchThread;
			}
		};
		Task task = performed::countDown;
		ProgressWorker<?, ?> worker = ProgressWorker.builder()
						.task(task)
						.dispatcher(dispatcher)
						.onWorking(working -> calls.add("working " + working))
						.onStarted(() -> calls.add("started"))
						.onDone(() -> calls.add("done"))
						.onCancelled(() -> calls.add("cancelled"))
						.execute();
		assertTrue(starting.await(5, SECONDS));
		assertTrue(worker.cancel());
		cancelled.countDown();
		for (int i = 0; i < 2; i++) {
			Runnable next = dispatched.poll(5, SECONDS);
			assertNotNull(next);
			next.run();
		}
		assertEquals(asList("done", "cancelled"), calls);
		assertFalse(performed.await(100, TimeUnit.MILLISECONDS));
	}

	@Test
	void cancelledOnceCompleted() throws Throwable {
		ResultTask<String> result = () -> "result";
		ResultTask<String> exception = () -> {
			throw new IllegalStateException("exception");
		};
		assertCancelledOnceCompleted(result);
		assertCancelledOnceCompleted(exception);
	}

	private static void assertCancelledOnceCompleted(ResultTask<String> task) throws Throwable {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = new ArrayList<>();
			dispatcher.call(() -> {
				// no handlers called before the task, so it completes while the dispatch thread is occupied here
				ProgressWorker<String, ?> worker = ProgressWorker.builder()
								.task(task)
								.onDone(() -> calls.add("done"))
								.onResult(calls::add)
								.onSuccess(() -> calls.add("success"))
								.onException(e -> calls.add(e.getMessage()))
								.onCancelled(() -> calls.add("cancelled"))
								.dispatcher(dispatcher)
								.execute();
				while (!worker.done()) {
					Thread.sleep(1);
				}
				assertFalse(worker.cancelled());
				assertTrue(worker.cancel());
				assertTrue(worker.cancelled());
				assertTrue(worker.done());
				assertThrows(CancellationException.class, worker::get);
				assertFalse(worker.cancel());
				assertTrue(calls.isEmpty());

				return null;
			});
			dispatcher.flush();
			assertEquals(asList("done", "cancelled"), calls);
		}
	}

	@Test
	void cancelledByHandler() throws Exception {
		// not too late until the outcome is handled
		assertEquals(asList("done true", "cancelled"), cancelledByHandler(true));
		assertEquals(asList("result", "result false", "success"), cancelledByHandler(false));
	}

	private static List<String> cancelledByHandler(boolean onDone) throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());
			AtomicReference<ProgressWorker<?, ?>> worker = new AtomicReference<>();
			CountDownLatch built = new CountDownLatch(1);
			CountDownLatch handled = new CountDownLatch(1);
			ResultTask<String> task = () -> {
				built.await();

				return "result";
			};
			worker.set(dispatcher.execute(ProgressWorker.builder()
							.task(task)
							.dispatcher(dispatcher)
							.onDone(() -> {
								if (onDone) {
									calls.add("done " + worker.get().cancel());
								}
							})
							.onResult(calls::add)
							.onResult(result -> calls.add("result " + worker.get().cancel()))
							.onSuccess(() -> {
								calls.add("success");
								handled.countDown();
							})
							.onCancelled(() -> {
								calls.add("cancelled");
								handled.countDown();
							})));
			built.countDown();
			assertTrue(handled.await(5, SECONDS));

			return calls;
		}
	}

	@Test
	void notCancellable() throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());
			BlockingQueue<Boolean> declared = new LinkedBlockingQueue<>();
			BlockingQueue<Boolean> proceed = new LinkedBlockingQueue<>();
			CountDownLatch handled = new CountDownLatch(1);
			// a stage which must finish, one which need not and one more which must, the last one
			ProgressResultTask<String, String> task = progress -> {
				for (boolean cancellable : new boolean[] {false, true, false}) {
					progress.cancellable(cancellable);
					declared.add(cancellable);
					// not interrupted
					proceed.take();
					if (progress.cancelled()) {
						calls.add("noticed");
					}
				}

				return "result";
			};
			ProgressWorker<?, ?> worker = dispatcher.execute(ProgressWorker.builder()
							.task(task)
							.interruptible(true)
							.dispatcher(dispatcher)
							.onResult(result -> {
								calls.add(result);
								handled.countDown();
							})
							.onCancelled(() -> calls.add("cancelled")));
			assertFalse(declared.take());
			assertFalse(worker.cancel());
			assertFalse(worker.cancelled());
			proceed.add(true);
			assertTrue(declared.take());
			proceed.add(true);
			assertFalse(declared.take());
			proceed.add(true);
			while (!worker.done()) {
				Thread.sleep(1);
			}
			// refused once completed as well, whether its result has been handled or not
			assertFalse(worker.cancel());
			assertTrue(handled.await(5, SECONDS));
			dispatcher.flush();
			assertEquals(singletonList("result"), calls);
		}
	}

	@Test
	void cancellableAgain() throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			CountDownLatch declared = new CountDownLatch(1);
			CountDownLatch cancelled = new CountDownLatch(1);
			ProgressTask<String> task = progress -> {
				progress.cancellable(false);
				progress.cancellable(true);
				declared.countDown();
				cancelled.await();
			};
			ProgressWorker<?, ?> worker = dispatcher.execute(ProgressWorker.builder()
							.task(task)
							.dispatcher(dispatcher)
							.onCancelled(cancelled::countDown));
			assertTrue(declared.await(5, SECONDS));
			assertTrue(worker.cancel());
			assertTrue(cancelled.await(5, SECONDS));
		}
	}

	@Test
	void notCancellableOnceCancelled() throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());
			CountDownLatch started = new CountDownLatch(1);
			CountDownLatch cancelled = new CountDownLatch(1);
			CountDownLatch noticed = new CountDownLatch(1);
			ProgressTask<String> task = progress -> {
				started.countDown();
				cancelled.await();
				// too late, as the task learns by checking
				progress.cancellable(false);
				if (progress.cancelled()) {
					noticed.countDown();
				}
			};
			ProgressWorker<?, ?> worker = dispatcher.execute(ProgressWorker.builder()
							.task(task)
							.dispatcher(dispatcher)
							.onSuccess(() -> calls.add("success"))
							.onCancelled(() -> calls.add("cancelled")));
			assertTrue(started.await(5, SECONDS));
			assertTrue(worker.cancel());
			cancelled.countDown();
			assertTrue(noticed.await(5, SECONDS));
			assertTrue(worker.cancelled());
			dispatcher.flush();
			assertEquals(singletonList("cancelled"), calls);
		}
	}

	/**
	 * A single dispatch thread standing in for a UI thread, bound only on itself,
	 * collecting any exception escaping a dispatched runnable.
	 */
	private static final class TestDispatcher implements Dispatcher, AutoCloseable {

		private final BlockingQueue<Throwable> uncaught = new LinkedBlockingQueue<>();

		private volatile Thread dispatchThread;

		private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
			dispatchThread = new Thread(runnable, "dispatch");

			return dispatchThread;
		});

		@Override
		public Executor executor() {
			return runnable -> executor.execute(() -> {
				try {
					runnable.run();
				}
				catch (Throwable throwable) {
					uncaught.add(throwable);
				}
			});
		}

		@Override
		public boolean bound() {
			return Thread.currentThread() == dispatchThread;
		}

		/**
		 * Executes the worker on the dispatch thread, where a dispatch context is bound
		 */
		private ProgressWorker<?, ?> execute(ProgressWorker.Builder<?, ?> builder) throws Exception {
			Callable<ProgressWorker<?, ?>> execute = builder::execute;

			return executor.submit(execute).get();
		}

		/**
		 * Calls the given callable on the dispatch thread, where a dispatch context is bound
		 */
		private <T> T call(Callable<T> callable) throws Throwable {
			try {
				return executor.submit(callable).get();
			}
			catch (ExecutionException e) {
				throw e.getCause();
			}
		}

		/**
		 * @return the next exception escaping a dispatched runnable, waiting for it if necessary
		 */
		private Throwable nextUncaught() throws InterruptedException {
			Throwable next = uncaught.poll(5, SECONDS);
			assertNotNull(next);

			return next;
		}

		/**
		 * Waits for everything dispatched so far to run
		 */
		private void flush() throws Exception {
			executor.submit(() -> {}).get();
		}

		@Override
		public void close() {
			executor.shutdownNow();
		}
	}
}
