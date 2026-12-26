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
import is.codion.common.model.worker.Worker.Progress;
import is.codion.common.model.worker.Worker.ProgressResultTask;
import is.codion.common.model.worker.Worker.ProgressTask;
import is.codion.common.model.worker.Worker.ResultTask;
import is.codion.common.model.worker.Worker.Task;
import is.codion.common.model.worker.Worker.TaskHandler;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.dispatch.Dispatcher;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static is.codion.common.model.worker.Worker.worker;
import static java.util.Arrays.asList;
import static java.util.Arrays.stream;
import static java.util.Collections.singletonList;
import static java.util.Collections.synchronizedList;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;

public final class WorkerTest {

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
		awaitInactive(worker()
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
						.execute());
	}

	@Test
	void exception() throws Exception {
		AtomicBoolean onStartedCalled = new AtomicBoolean();
		AtomicBoolean onDoneCalled = new AtomicBoolean();
		AtomicBoolean onExceptionCalled = new AtomicBoolean();
		AtomicReference<Exception> caughtException = new AtomicReference<>();

		CountDownLatch latch = new CountDownLatch(1);

		Exception testException = new RuntimeException("Test exception");

		ResultTask<Integer> task = () -> {
			throw testException;
		};

		worker()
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
	}

	@Test
	void cancellation() throws Exception {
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

		Worker worker = worker()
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
		assertFalse(worker.active().is());
	}

	@Test
	void cancelException() throws Exception {
		CountDownLatch latch = new CountDownLatch(1);
		AtomicBoolean onCancelledCalled = new AtomicBoolean();

		// Test CancelException handling
		ResultTask<Integer> task = () -> {
			throw new CancelException();
		};

		worker()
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
	void interruption() throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());

			// a task throwing InterruptedException, without having been cancelled, is cancelled
			CountDownLatch interruptedLatch = new CountDownLatch(1);
			dispatcher.execute(worker()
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
			Worker worker = dispatcher.execute(worker()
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
	void working() throws Exception {
		// true before started, false after done, before the result is handled
		List<String> calls = synchronizedList(new ArrayList<>());
		CountDownLatch latch = new CountDownLatch(1);
		worker()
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
		worker()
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
		worker()
						.task(new Worker.ResultTaskHandler<String>() {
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
	}

	@Test
	void multipleCallbacks() throws Exception {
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

		worker()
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
	void resultTask() throws Exception {
		CountDownLatch latch = new CountDownLatch(1);
		AtomicReference<String> resultRef = new AtomicReference<>();

		ResultTask<String> task = () -> {
			Thread.sleep(50);
			return "Result from task";
		};

		worker()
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
	void voidTask() throws Exception {
		CountDownLatch latch = new CountDownLatch(1);
		AtomicBoolean taskExecuted = new AtomicBoolean();

		Task task = () -> {
			Thread.sleep(50);
			taskExecuted.set(true);
		};

		worker()
						.task(task)
						.onDone(latch::countDown)
						.execute();

		assertTrue(latch.await(5, TimeUnit.SECONDS));
		assertTrue(taskExecuted.get());
	}

	@Test
	void progressTask() throws Exception {
		List<Integer> progressReports = new ArrayList<>();
		CountDownLatch latch = new CountDownLatch(1);

		ProgressTask<String> task = progress -> {
			for (int i = 0; i <= 100; i += 25) {
				progress.report(i);
				progress.publish("Progress: " + i + "%");
				Thread.sleep(20);
			}
		};

		worker()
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
			dispatcher.execute(worker()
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
			dispatcher.execute(worker()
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
			dispatcher.execute(worker()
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
			dispatcher.execute(worker()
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
			dispatcher.execute(worker()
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
			dispatcher.execute(worker()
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
			dispatcher.execute(worker()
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
			dispatcher.execute(worker()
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
			dispatcher.execute(worker()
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
	void onStartedError() throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());
			CountDownLatch exceptionLatch = new CountDownLatch(1);
			// an Error thrown by an onStarted handler fails the task, which is not run
			dispatcher.execute(worker()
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
	void startHandlersThrow() throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());
			AtomicReference<Exception> failure = new AtomicReference<>();
			CountDownLatch exceptionLatch = new CountDownLatch(1);
			// the first one fails the task, which is not run, the remaining ones called regardless
			dispatcher.execute(worker()
							.task(() -> {
								calls.add("task");
							})
							.dispatcher(dispatcher)
							.onWorking(working -> {
								if (working) {
									throw new IllegalStateException("onWorking");
								}
							})
							.onWorking(working -> calls.add("working " + working))
							.onStarted(() -> {
								throw new IllegalStateException("onStarted");
							})
							.onStarted(() -> calls.add("started"))
							.onDone(() -> calls.add("done"))
							.onException(exception -> {
								failure.set(exception);
								exceptionLatch.countDown();
							}));
			assertTrue(exceptionLatch.await(5, SECONDS));
			dispatcher.flush();
			assertEquals(asList("working true", "started", "done", "working false"), calls);
			assertEquals("onWorking", failure.get().getMessage());
			assertEquals("onStarted", failure.get().getSuppressed()[0].getMessage());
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
			Worker worker = dispatcher.execute(worker()
							.task(task)
							.dispatcher(dispatcher)
							.onProgress(reported::add));
			awaitInactive(worker);
			dispatcher.flush();
			assertEquals(6, reported.size());
			assertProgress(reported.get(0), 0, Progress.DEFAULT_MAXIMUM, "Downloading");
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
			Worker worker = dispatcher.execute(worker()
							.task(task)
							.dispatcher(dispatcher)
							.onProgress(reported::add));
			awaitInactive(worker);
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
	void negativeMaximum() throws Exception {
		ProgressTask<String> task = progress -> progress.maximum(-1);
		CompletableFuture<Exception> exception = new CompletableFuture<>();
		worker()
						.task(task)
						.onException(exception::complete)
						.execute();
		assertInstanceOf(IllegalArgumentException.class, exception.get(5, SECONDS));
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
		Worker worker = worker()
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
		Worker worker = worker()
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
			Worker worker = dispatcher.execute(worker()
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
		List<String> calls = new ArrayList<>();
		QueueDispatcher dispatcher = new QueueDispatcher();
		CountDownLatch performed = new CountDownLatch(1);
		Task task = performed::countDown;
		Worker worker = worker()
						.task(task)
						.dispatcher(dispatcher)
						.onWorking(working -> calls.add("working " + working))
						.onStarted(() -> calls.add("started"))
						.onDone(() -> calls.add("done"))
						.onCancelled(() -> calls.add("cancelled"))
						.execute();
		// during the event executing it
		assertTrue(worker.cancel());
		dispatcher.run();
		assertEquals(asList("done", "cancelled"), calls);
		assertFalse(performed.await(100, TimeUnit.MILLISECONDS));
	}

	@Test
	void dispatchContextGone() throws Exception {
		// that of a closed browser tab for example, what is dispatched then never run
		List<String> calls = new ArrayList<>();
		QueueDispatcher dispatcher = new QueueDispatcher();
		Worker worker = worker();
		CountDownLatch started = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		ResultTask<String> first = () -> {
			started.countDown();
			release.await();

			return "first";
		};
		ResultTask<String> second = () -> "second";
		worker.task(first)
						.dispatcher(dispatcher)
						.onResult(calls::add)
						.execute();
		dispatcher.run();
		assertTrue(started.await(5, SECONDS));
		// waiting for the first one, when the context goes
		worker.task(second)
						.dispatcher(dispatcher)
						.onStarted(() -> calls.add("second started"))
						.onResult(calls::add)
						.execute();
		dispatcher.gone = true;
		release.countDown();
		// no thread is left waiting for it
		for (int i = 0; i < 500 && performing(); i++) {
			Thread.sleep(10);
		}
		assertFalse(performing());
		assertTrue(calls.isEmpty());
		// the worker used with another one, that of the browser tab once reloaded for example
		QueueDispatcher another = new QueueDispatcher();
		worker.task(second)
						.dispatcher(another)
						.onResult(calls::add)
						.execute();
		another.run();
		for (int i = 0; i < 500 && calls.isEmpty(); i++) {
			Thread.sleep(10);
			another.run();
		}
		assertEquals(singletonList("second"), calls);
	}

	// Whether a background thread is performing a task, or doing anything else for a worker
	private static boolean performing() {
		return Thread.getAllStackTraces().values().stream()
						.anyMatch(stackTrace -> stream(stackTrace)
										.anyMatch(element -> element.getClassName().startsWith(Worker.class.getName() + "$Execution")));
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
			CountDownLatch started = new CountDownLatch(1);
			CountDownLatch proceed = new CountDownLatch(1);
			ResultTask<String> proceeding = () -> {
				started.countDown();
				proceed.await();

				return task.execute();
			};
			Worker worker = dispatcher.call(() -> worker()
								.task(proceeding)
								.onDone(() -> calls.add("done"))
								.onResult(calls::add)
								.onSuccess(() -> calls.add("success"))
								.onException(e -> calls.add(e.getMessage()))
								.onCancelled(() -> calls.add("cancelled"))
								.dispatcher(dispatcher)
								.execute());
			assertTrue(started.await(5, SECONDS));
			dispatcher.call(() -> {
				// completes while the dispatch thread is occupied here
				proceed.countDown();
				Thread.sleep(50);
				assertTrue(worker.active().is());
				assertTrue(worker.cancel());
				assertFalse(worker.active().is());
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
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());
			Worker worker = worker();
			CountDownLatch handled = new CountDownLatch(1);
			ResultTask<String> task = () -> "result";
			// too late once the first one is called
			dispatcher.execute(worker.task(task)
							.dispatcher(dispatcher)
							.onDone(() -> calls.add("done " + worker.cancel()))
							.onResult(result -> calls.add(result + " " + worker.cancel()))
							.onCancelled(() -> calls.add("cancelled"))
							.onSuccess(handled::countDown));
			assertTrue(handled.await(5, SECONDS));
			assertEquals(asList("done false", "result false"), calls);
			assertFalse(worker.active().is());
		}
	}

	@Test
	void latestExecutedByHandler() throws Exception {
		// the outcome of the one before handled, whichever handler executes the next
		assertLatestExecutedByHandler((builder, next) -> builder.onDone(next));
		assertLatestExecutedByHandler((builder, next) -> builder.onWorking(working -> {
			if (!working) {
				next.run();
			}
		}));
		assertLatestExecutedByHandler((builder, next) -> builder.onResult(result -> next.run()));
		assertLatestExecutedByHandler((builder, next) -> builder.onSuccess(next));
	}

	private static void assertLatestExecutedByHandler(BiConsumer<Worker.Builder<String, ?>, Runnable> executedBy) throws Exception {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());
			Worker latest = worker();
			CountDownLatch handled = new CountDownLatch(1);
			ResultTask<String> first = () -> "first";
			ResultTask<String> next = () -> "next";
			Worker.Builder<String, ?> builder = latest.task(first)
							.dispatcher(dispatcher)
							.onResult(calls::add)
							.onCancelled(() -> calls.add("first cancelled"));
			executedBy.accept(builder, () -> latest.task(next)
							.dispatcher(dispatcher)
							.onResult(result -> {
								calls.add(result);
								handled.countDown();
							})
							.execute());
			dispatcher.execute(builder);
			assertTrue(handled.await(5, SECONDS));
			assertEquals(asList("first", "next"), calls);
			assertFalse(latest.active().is());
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
			Worker worker = dispatcher.execute(worker()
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
			assertTrue(worker.active().is());
			proceed.add(true);
			assertTrue(declared.take());
			proceed.add(true);
			assertFalse(declared.take());
			proceed.add(true);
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
			Worker worker = dispatcher.execute(worker()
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
			Worker worker = dispatcher.execute(worker()
							.task(task)
							.dispatcher(dispatcher)
							.onSuccess(() -> calls.add("success"))
							.onCancelled(() -> calls.add("cancelled")));
			assertTrue(started.await(5, SECONDS));
			assertTrue(worker.cancel());
			cancelled.countDown();
			assertTrue(noticed.await(5, SECONDS));
			dispatcher.flush();
			assertFalse(worker.active().is());
			assertEquals(singletonList("cancelled"), calls);
		}
	}

	@Test
	void latest() throws Throwable {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			Worker latest = worker();
			List<String> calls = synchronizedList(new ArrayList<>());
			latest.active().addConsumer(active -> calls.add("active " + active));
			CountDownLatch started = new CountDownLatch(1);
			CountDownLatch release = new CountDownLatch(1);
			CountDownLatch handled = new CountDownLatch(1);
			ResultTask<String> first = () -> {
				calls.add("first performed");
				started.countDown();
				release.await();

				return "first";
			};
			latest(latest, dispatcher, first, calls::add);
			assertTrue(started.await(5, SECONDS));
			// waiting for the first one, the second one replaced by the third
			latest(latest, dispatcher, () -> {
				calls.add("second performed");

				return "second";
			}, calls::add);
			latest(latest, dispatcher, () -> {
				calls.add("third performed");

				return "third";
			}, result -> {
				calls.add(result);
				handled.countDown();
			});
			dispatcher.flush();
			assertEquals(asList("active true", "first performed"), calls);
			release.countDown();
			assertTrue(handled.await(5, SECONDS));
			assertEquals(asList("active true", "first performed", "third performed", "active false", "third"), calls);
		}
	}

	@Test
	void latestDuringTheSameEvent() throws Throwable {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			Worker latest = worker();
			List<Integer> performed = synchronizedList(new ArrayList<>());
			List<Integer> results = synchronizedList(new ArrayList<>());
			CountDownLatch handled = new CountDownLatch(1);
			dispatcher.call(() -> {
				for (int i = 0; i < 5; i++) {
					int number = i;
					ResultTask<Integer> task = () -> {
						performed.add(number);

						return number;
					};
					latest.task(task)
									.dispatcher(dispatcher)
									.onResult(result -> {
										results.add(result);
										handled.countDown();
									})
									.execute();
					Thread.sleep(10);
				}
				// not until the event executing them has ended
				assertTrue(performed.isEmpty());

				return null;
			});
			assertTrue(handled.await(5, SECONDS));
			assertEquals(singletonList(4), performed);
			assertEquals(singletonList(4), results);
		}
	}

	@Test
	void latestCancelled() throws Throwable {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			Worker latest = worker();
			List<String> calls = synchronizedList(new ArrayList<>());
			// nothing to cancel
			latest.cancel();
			latest(latest, dispatcher, () -> "result", calls::add);
			dispatcher.call(() -> {
				// completed or not
				latest.cancel();
				assertFalse(latest.active().is());

				return null;
			});
			// by the task itself
			calls.clear();
			CountDownLatch cancelled = new CountDownLatch(1);
			ResultTask<String> cancelling = () -> {
				throw new CancelException();
			};
			dispatcher.call(() -> latest.task(cancelling)
							.dispatcher(dispatcher)
							.onResult(calls::add)
							.onCancelled(cancelled::countDown)
							.execute());
			assertTrue(cancelled.await(5, SECONDS));
			assertFalse(latest.active().is());
			assertTrue(calls.isEmpty());
		}
	}

	@Test
	void latestCancelledFromAnotherThread() throws Throwable {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			Worker latest = worker();
			List<String> calls = synchronizedList(new ArrayList<>());
			latest.active().addConsumer(active -> calls.add("active " + active + ", " + dispatcher.bound()));
			CountDownLatch started = new CountDownLatch(1);
			CountDownLatch release = new CountDownLatch(1);
			CountDownLatch cancelled = new CountDownLatch(1);
			ResultTask<String> first = () -> {
				started.countDown();
				release.await();

				return "first";
			};
			dispatcher.call(() -> latest.task(first)
							.dispatcher(dispatcher)
							.onResult(calls::add)
							.onCancelled(cancelled::countDown)
							.execute());
			assertTrue(started.await(5, SECONDS));
			dispatcher.call(() -> {
				Thread cancelling = new Thread(latest::cancel);
				cancelling.start();
				cancelling.join();
				// changed by the dispatch thread only, which is busy
				assertTrue(latest.active().is());

				return null;
			});
			assertTrue(cancelled.await(5, SECONDS));
			assertFalse(latest.active().is());
			// the one before cancelled, and another executed before the dispatch thread is told
			latest(latest, dispatcher, () -> "second", calls::add);
			dispatcher.call(() -> {
				Thread cancelling = new Thread(latest::cancel);
				cancelling.start();
				cancelling.join();

				return latest.task(() -> "third")
								.dispatcher(dispatcher)
								.onResult(calls::add)
								.execute();
			});
			dispatcher.flush();
			assertTrue(latest.active().is());
			release.countDown();
			awaitInactive(latest);
			dispatcher.flush();
			assertEquals(asList("active true, true", "active false, true", "active true, true", "active false, true", "third"), calls);
		}
	}

	@Test
	void latestNotCancellable() throws Throwable {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			Worker latest = worker();
			List<String> calls = synchronizedList(new ArrayList<>());
			CountDownLatch declared = new CountDownLatch(1);
			CountDownLatch release = new CountDownLatch(1);
			CountDownLatch handled = new CountDownLatch(1);
			ProgressResultTask<String, String> notCancellable = progress -> {
				progress.cancellable(false);
				declared.countDown();
				release.await();

				return "not cancellable";
			};
			dispatcher.call(() -> latest.task(notCancellable)
							.dispatcher(dispatcher)
							.onResult(calls::add)
							.execute());
			assertTrue(declared.await(5, SECONDS));
			dispatcher.call(() -> {
				latest.cancel();
				// still active, its result being handled
				assertTrue(latest.active().is());

				return null;
			});
			latest(latest, dispatcher, () -> {
				calls.add("performed");

				return "latest";
			}, result -> {
				calls.add(result);
				handled.countDown();
			});
			release.countDown();
			assertTrue(handled.await(5, SECONDS));
			assertEquals(asList("not cancellable", "performed", "latest"), calls);
		}
	}

	@Test
	void latestCancellableAgain() throws Throwable {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			Worker latest = worker();
			List<String> calls = synchronizedList(new ArrayList<>());
			CountDownLatch declared = new CountDownLatch(1);
			CountDownLatch superseded = new CountDownLatch(1);
			CountDownLatch handled = new CountDownLatch(1);
			ProgressResultTask<String, String> cancellableAgain = progress -> {
				progress.cancellable(false);
				declared.countDown();
				superseded.await();
				calls.add("cancelled " + progress.cancelled());
				progress.cancellable(true);
				calls.add("cancelled " + progress.cancelled());

				return "superseded";
			};
			dispatcher.call(() -> latest.task(cancellableAgain)
							.dispatcher(dispatcher)
							.onResult(calls::add)
							.execute());
			assertTrue(declared.await(5, SECONDS));
			latest(latest, dispatcher, () -> "latest", result -> {
				calls.add(result);
				handled.countDown();
			});
			superseded.countDown();
			assertTrue(handled.await(5, SECONDS));
			assertEquals(asList("cancelled false", "cancelled true", "latest"), calls);
		}
	}

	@Test
	void builderExecutedAgain() throws Throwable {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			List<String> calls = synchronizedList(new ArrayList<>());
			ResultTask<String> task = () -> "result";
			Worker.Builder<String, ?> builder = worker()
							.task(task)
							.dispatcher(dispatcher)
							.onResult(calls::add);
			awaitInactive(dispatcher.call(() -> {
				Worker worker = builder.execute();
				// not called for the one just executed
				builder.onResult(result -> calls.add("added " + result));

				return worker;
			}));
			dispatcher.flush();
			assertEquals(singletonList("result"), calls);
			awaitInactive(dispatcher.execute(builder));
			dispatcher.flush();
			assertEquals(asList("result", "result", "added result"), calls);
		}
	}

	@Test
	void latestExecutedAsNotCancellableEnds() throws Throwable {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			Worker latest = worker();
			List<String> calls = synchronizedList(new ArrayList<>());
			CountDownLatch declared = new CountDownLatch(1);
			CountDownLatch release = new CountDownLatch(1);
			CountDownLatch handled = new CountDownLatch(1);
			ProgressResultTask<String, String> notCancellable = progress -> {
				progress.cancellable(false);
				declared.countDown();
				release.await();

				return "not cancellable";
			};
			ResultTask<String> next = () -> "latest";
			dispatcher.call(() -> latest.task(notCancellable)
							.dispatcher(dispatcher)
							.onWorking(working -> calls.add("not cancellable " + working))
							.onResult(calls::add)
							.execute());
			assertTrue(declared.await(5, SECONDS));
			dispatcher.call(() -> {
				latest.task(next)
								.dispatcher(dispatcher)
								.onWorking(working -> calls.add("latest " + working))
								.onResult(result -> {
									calls.add(result);
									handled.countDown();
								})
								.execute();
				// the first one ends while the dispatch thread is occupied here
				release.countDown();
				Thread.sleep(50);

				return null;
			});
			assertTrue(handled.await(5, SECONDS));
			assertEquals(asList("not cancellable true", "not cancellable false", "not cancellable",
							"latest true", "latest false", "latest"), calls);
		}
	}

	@Test
	void activeListenerThrows() throws Throwable {
		try (TestDispatcher dispatcher = new TestDispatcher()) {
			Worker latest = worker();
			latest.active().addListener(() -> {
				throw new IllegalStateException("active " + latest.active().is());
			});
			List<String> calls = synchronizedList(new ArrayList<>());
			CountDownLatch handled = new CountDownLatch(1);
			// performed regardless
			assertEquals("active true", assertThrows(IllegalStateException.class, () ->
							latest(latest, dispatcher, () -> "result", result -> {
								calls.add(result);
								handled.countDown();
							})).getMessage());
			assertTrue(handled.await(5, SECONDS));
			assertEquals(singletonList("result"), calls);
			assertEquals("active false", dispatcher.nextUncaught().getMessage());
			assertFalse(latest.active().is());
		}
	}

	private static void awaitInactive(Worker worker) throws InterruptedException {
		while (worker.active().is()) {
			Thread.sleep(1);
		}
	}

	private static Worker latest(Worker latest, TestDispatcher dispatcher, ResultTask<String> task,
															 Consumer<String> onResult) throws Throwable {
		return dispatcher.call(() -> latest.task(task)
						.dispatcher(dispatcher)
						.onResult(onResult)
						.execute());
	}

	/**
	 * Holds what is dispatched until run by the test, the thread running it standing in for a UI thread
	 */
	private static final class QueueDispatcher implements Dispatcher {

		private final BlockingQueue<Runnable> dispatched = new LinkedBlockingQueue<>();

		private volatile boolean gone = false;

		@Override
		public Executor executor() {
			return runnable -> {
				if (!gone) {
					dispatched.add(runnable);
				}
			};
		}

		@Override
		public boolean bound() {
			return true;
		}

		private void run() {
			Runnable next = dispatched.poll();
			while (next != null) {
				next.run();
				next = dispatched.poll();
			}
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
		private Worker execute(Worker.Builder<?, ?> builder) throws Exception {
			Callable<Worker> execute = builder::execute;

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
