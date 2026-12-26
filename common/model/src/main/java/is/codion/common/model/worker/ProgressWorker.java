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
 * Copyright (c) 2017 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.model.worker;

import is.codion.common.model.CancelException;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.utilities.dispatch.Dispatcher;
import is.codion.common.utilities.exceptions.Exceptions;

import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static java.util.Objects.requireNonNull;

/**
 * <p>Executes a task on a background thread, invoking its lifecycle handlers on the dispatch context resolved
 * by {@link Dispatcher} — the UI thread on UI platforms, which is what the documentation below calls it.
 * </p>
 * <p>A worker performs one task at a time, of which only the latest counts: executing one cancels the one before, whose
 * result is then not handled, whether it was still running or not. So one worker is kept for a task performed again and
 * again, such as a search or a refresh:
 * {@snippet class = "is.codion.manual.javadoc.ProgressWorkerSnippets" region = "latest":
 * private final ProgressWorker search = ProgressWorker.progressWorker(); // @start region=latest
 *
 * void search(String text) {
 *   search.task(() -> matching(text))
 *           .onResult(this::display)
 *           .execute();
 * }
 *
 * void clear() {
 *   search.cancel();
 *   display(List.of());
 * } // @end}
 * <p>Tasks which must each have their result handled, ones changing something among them, are each given a worker of their
 * own, as when using {@link #progressWorker()} each time.
 * <p>A cancelled task is left to finish, unless it is {@link Builder#interruptible(boolean) interruptible}, the latest one
 * waiting for it, and those between are not performed at all. So several of them do not queue up on a database connection.
 * One which is {@link ProgressReporter#cancellable(boolean) not cancellable} finishes, its result handled, before the next
 * one starts. A task starts once the event executing it has ended.
 * <p>Each worker uses its own thread from a shared pool of daemon threads, created as needed and reaped
 * when idle, so {@code N} workers performing tasks simultaneously use {@code N} threads.</p>
 * <p>Note that this implementation does <b>NOT</b> coalesce progress reports or intermediate result publishing, but simply pushes
 * those directly to the {@code onProgress} and {@code onPublish} handlers for the {@link Dispatcher}.</p>
 * <p>The {@code onStarted} handlers are guaranteed to be called using the {@link Dispatcher} before the background task executes,
 * and the {@code onDone} handlers after the background task completes or, when cancelled, as soon as it is cancelled,
 * while it may still be running (see {@link #cancel()}).
 * <p>All handler types support multiple handlers, which are called in the order they were added.
 * <p>A handler throwing an exception neither prevents the remaining handlers from being called nor changes the outcome.
 * Once all handlers have been called, the first exception thrown by a handler is rethrown on the dispatch thread,
 * with any others added as suppressed. An exception thrown by the task without any {@code onException} handler
 * is rethrown the same way, taking precedence over any handler exceptions.
 * <p>There are two ways to use this class:
 * <ul>
 * <li><b>Builder-only</b>: pass a task and wire handlers via the builder.
 * <li><b>Handler interfaces</b>: implement one of the handler interfaces ({@link TaskHandler}, {@link ResultTaskHandler},
 * {@link ProgressTaskHandler}, {@link ProgressResultTaskHandler}) to encapsulate both the background task and its
 * handlers in a single class. Handler interface methods are wired automatically and called first.
 * Additional handlers can then be added via the builder and are called after.
 * </ul>
 * <p>On successful completion, handlers are called in this order:
 * {@code onDone} &rarr; {@code onResult(T)} (result-producing tasks only) &rarr; {@code onSuccess},
 * a success being reported once the result has been handled.
 * <p>Builder based usage example:
 * {@snippet class = "is.codion.manual.javadoc.ProgressWorkerSnippets" region = "usage":
 * ProgressWorker.progressWorker() // @start region=usage
 *         .task(this::performTask)
 *         .onStarted(this::displayDialog)
 *         .onDone(this::closeDialog)
 *         .onWorking(this::setBusy)
 *         .onSuccess(this::handleSuccess)
 *         .onResult(this::handleResult)
 *         .onProgress(this::displayProgress)
 *         .onPublish(this::displayChunks)
 *         .onCancelled(this::displayCancelledMessage)
 *         .onException(this::displayException)
 *         .execute(); // @end}
 * @see #progressWorker()
 * @see Handler
 */
public final class ProgressWorker {

	/**
	 * The maximum a progress task starts with, 100, until it sets its own.
	 * @see ProgressReporter#maximum(int)
	 */
	public static final int DEFAULT_MAXIMUM = 100;

	private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(new DaemonThreadFactory());

	private final Lock lock = new Lock() {};
	private final State active = State.state();

	// The latest one, until done or cancelled
	private @Nullable Execution<?, ?> current;
	// The latest one, until started
	private @Nullable Execution<?, ?> waiting;
	// Whether one is being performed, a cancelled one included, which stops later than it is done
	private boolean performing = false;

	private ProgressWorker() {}

	/**
	 * @return a new {@link ProgressWorker}
	 */
	public static ProgressWorker progressWorker() {
		return new ProgressWorker();
	}

	/**
	 * @param task the task to perform, if it implements {@link TaskHandler} its handler methods are wired automatically
	 * @return a new {@link Builder} instance
	 */
	public Builder<?, ?> task(Task task) {
		DefaultBuilder<?, ?> builder = new DefaultBuilder<>(this, task);
		if (task instanceof TaskHandler) {
			TaskHandler handler = (TaskHandler) task;
			builder.onStarted(handler::onStarted)
							.onDone(handler::onDone)
							.onWorking(handler::onWorking)
							.onSuccess(handler::onSuccess)
							.onCancelled(handler::onCancelled)
							.onException(handler::onException);
		}

		return builder;
	}

	/**
	 * @param task the task to perform, if it implements {@link ResultTaskHandler} its handler methods are wired automatically
	 * @param <T> the result type
	 * @return a new {@link Builder} instance
	 */
	public <T extends @Nullable Object> Builder<T, ?> task(ResultTask<T> task) {
		DefaultBuilder<T, ?> builder = new DefaultBuilder<>(this, task);
		if (task instanceof ResultTaskHandler) {
			ResultTaskHandler<T> handler = (ResultTaskHandler<T>) task;
			builder.onStarted(handler::onStarted)
							.onDone(handler::onDone)
							.onWorking(handler::onWorking)
							.onSuccess(handler::onSuccess)
							.onResult(handler::onResult)
							.onCancelled(handler::onCancelled)
							.onException(handler::onException);
		}

		return builder;
	}

	/**
	 * @param task the task to perform, if it implements {@link ProgressTaskHandler} its handler methods are wired automatically
	 * @param <V> the intermediate result type
	 * @return a new {@link Builder} instance
	 */
	public <V> Builder<?, V> task(ProgressTask<V> task) {
		DefaultBuilder<?, V> builder = new DefaultBuilder<>(this, task);
		if (task instanceof ProgressTaskHandler) {
			ProgressTaskHandler<V> handler = (ProgressTaskHandler<V>) task;
			builder.onStarted(handler::onStarted)
							.onProgress(handler::onProgress)
							.onPublish(handler::onPublish)
							.onDone(handler::onDone)
							.onWorking(handler::onWorking)
							.onSuccess(handler::onSuccess)
							.onCancelled(handler::onCancelled)
							.onException(handler::onException);
		}

		return builder;
	}

	/**
	 * @param task the task to perform, if it implements {@link ProgressResultTaskHandler} its handler methods are wired automatically
	 * @param <T> the result type
	 * @param <V> the intermediate result type
	 * @return a new {@link Builder} instance
	 */
	public <T extends @Nullable Object, V> Builder<T, V> task(ProgressResultTask<T, V> task) {
		DefaultBuilder<T, V> builder = new DefaultBuilder<>(this, task);
		if (task instanceof ProgressResultTaskHandler) {
			ProgressResultTaskHandler<T, V> handler = (ProgressResultTaskHandler<T, V>) task;
			builder.onStarted(handler::onStarted)
							.onProgress(handler::onProgress)
							.onPublish(handler::onPublish)
							.onDone(handler::onDone)
							.onWorking(handler::onWorking)
							.onSuccess(handler::onSuccess)
							.onResult(handler::onResult)
							.onCancelled(handler::onCancelled)
							.onException(handler::onException);
		}

		return builder;
	}

	/**
	 * <p>Only changes on the dispatch context, so when cancelled where none is bound, by another thread for example,
	 * a worker is active until the {@code onDone} handlers have been called.
	 * @return true from when a task is executed until the latest one is done, or cancelled, before its outcome is handled
	 */
	public ObservableState active() {
		return active.observable();
	}

	/**
	 * Attempts to cancel the task being performed, if any, discarding its outcome, whether a result or an exception.
	 * <p>This is possible until the outcome is handled, so also once the task has completed.
	 * <p>The {@code onDone} and {@code onCancelled} handlers are called as soon as the task is cancelled,
	 * while it may still be running, until it notices the interruption or completes. Any progress it reports or chunks it
	 * publishes once cancelled are dropped. A task cancelled before its {@code onStarted} and {@code onWorking} handlers have
	 * been called is not run, nor are they called.
	 * <p>A task which has changed something may be reported as cancelled although it completed, unless it refuses to be
	 * cancelled from then on, see {@link ProgressReporter#cancellable(boolean)}.
	 * <p>A progress task notices a cancel by {@link ProgressReporter#cancelled()}, checked between its steps. The thread
	 * running the task is only interrupted if the task is {@link Builder#interruptible(boolean) interruptible}.
	 * <p>May be called from any thread.
	 * @return true if a task was cancelled, false if none is being performed, or if it is not cancellable
	 */
	public boolean cancel() {
		Execution<?, ?> execution;
		synchronized (lock) {
			execution = current;
		}
		if (execution == null || !execution.cancel()) {
			return false;
		}
		if (execution.dispatcher.bound()) {
			// otherwise once finished, active changing on the dispatch context only, never on two threads at once
			done(execution);
		}

		return true;
	}

	private void execute(Execution<?, ?> execution) {
		Execution<?, ?> previous;
		boolean idle;
		synchronized (lock) {
			previous = current;
			current = execution;
			waiting = execution;
			idle = !performing;
		}
		try {
			active.set(true);
		}
		finally {
			// performed even if a listener throws an exception, active until done
			if (previous != null) {
				previous.supersede();
			}
			if (idle) {
				dispatchStart(execution);
			}
			// otherwise dispatched by performed(), so that the handlers of the one being performed are called first
		}
	}

	private void dispatchStart(Execution<?, ?> execution) {
		execution.dispatchExecutor.execute(() -> start(execution));
	}

	/**
	 * Starts the given one, unless replaced by a later one, called on the dispatch context, so once the event executing it
	 * has ended, the last one executed during an event being the only one started. No thread waits for this, as the
	 * dispatch context may be gone, that of a closed browser tab for example, this then never being called.
	 */
	private void start(Execution<?, ?> execution) {
		synchronized (lock) {
			if (waiting != execution) {
				return;
			}
			waiting = null;
			performing = true;
		}
		execution.started();
		EXECUTOR.execute(() -> {
			try {
				execution.future.run();
			}
			finally {
				performed();
			}
		});
	}

	private void performed() {
		Execution<?, ?> next;
		synchronized (lock) {
			performing = false;
			next = waiting;
		}
		if (next != null) {
			dispatchStart(next);
		}
	}

	private void done(Execution<?, ?> execution) {
		synchronized (lock) {
			if (current != execution) {
				return;
			}
			current = null;
		}
		active.set(false);
	}

	/**
	 * A background task.
	 */
	@FunctionalInterface
	public interface Task extends WorkerTask {

		/**
		 * Executes the task.
		 * @throws Exception in case of an exception
		 */
		void execute() throws Exception;
	}

	/**
	 * A background task producing a result.
	 * @param <T> the task result type, nullable where the task may return null
	 */
	@FunctionalInterface
	public interface ResultTask<T extends @Nullable Object> extends WorkerTask {

		/**
		 * Executes the task.
		 * @return the task result
		 * @throws Exception in case of an exception
		 */
		T execute() throws Exception;
	}

	/**
	 * A progress aware background task.
	 * @param <V> the intermediate result type
	 */
	@FunctionalInterface
	public interface ProgressTask<V> extends WorkerTask {

		/**
		 * Executes the task.
		 * @param progress the progress reporter, for reporting the progress, its maximum and a message, publishing
		 * intermediate results, and noticing a cancel
		 * @throws Exception in case of an exception
		 */
		void execute(ProgressReporter<V> progress) throws Exception;
	}

	/**
	 * A progress aware background task producing a result.
	 * @param <T> the task result type, nullable where the task may return null
	 * @param <V> the intermediate result type
	 */
	@FunctionalInterface
	public interface ProgressResultTask<T extends @Nullable Object, V> extends WorkerTask {

		/**
		 * Executes the task.
		 * @param progress the progress reporter, for reporting the progress, its maximum and a message, publishing
		 * intermediate results, and noticing a cancel
		 * @return the task result
		 * @throws Exception in case of an exception
		 */
		T execute(ProgressReporter<V> progress) throws Exception;
	}

	/**
	 * <p>Provides default handler methods for the {@link ProgressWorker} lifecycle.
	 * <p>All handler methods are called using the {@link Dispatcher}.
	 * <p>Combined with a task interface (via {@link TaskHandler}, {@link ResultTaskHandler}, etc.),
	 * this allows a single class to encapsulate both the background task and its handlers.
	 * Handler methods from this interface are automatically wired when the task is passed to
	 * {@link ProgressWorker#task(Task)}, and called first. Any handlers added via the {@link Builder}
	 * are called after, in the order they were added.
	 * @see TaskHandler
	 * @see ResultTaskHandler
	 * @see ProgressTaskHandler
	 * @see ProgressResultTaskHandler
	 */
	public interface Handler {

		/**
		 * Called using the {@link Dispatcher} before the background task executes.
		 */
		default void onStarted() {}

		/**
		 * Called using the {@link Dispatcher} when the task is done, successfully or not, or as soon as it is cancelled,
		 * before the result is processed.
		 */
		default void onDone() {}

		/**
		 * Called using the {@link Dispatcher} with {@code true} before {@link #onStarted()} and
		 * with {@code false} after {@link #onDone()}, that is, before the result, exception or cancellation
		 * is handled. Only called with {@code false} in case it was called with {@code true},
		 * which is not the case for a task cancelled before it started.
		 * @param working true when the task is about to start, false when it is done
		 */
		default void onWorking(boolean working) {}

		/**
		 * Called using the {@link Dispatcher} after a successful task execution,
		 * after {@link ResultTaskHandler#onResult(Object)} or
		 * {@link ProgressResultTaskHandler#onResult(Object)} for result-producing tasks.
		 */
		default void onSuccess() {}

		/**
		 * Called using the {@link Dispatcher} if an exception occurred during the background task, before any
		 * {@code onException} handlers added via the builder.
		 * <p>The default implementation rethrows the exception as a {@link RuntimeException}, which the worker takes as
		 * leaving the exception to the {@code onException} handlers added via the builder, an exception without any
		 * rethrown on the dispatch thread. Override to handle the exception, for example by displaying it.
		 * @param exception the exception
		 */
		default void onException(Exception exception) {
			throw new Unhandled(exception);
		}

		/**
		 * Called using the {@link Dispatcher} if the background task was cancelled
		 * via {@link ProgressWorker#cancel()} or if it threw a {@link CancelException}
		 * or an {@link InterruptedException}.
		 */
		default void onCancelled() {}
	}

	/**
	 * A {@link Task} combined with {@link Handler}, for encapsulating a background task and its handlers in a single class.
	 * @see ProgressWorker#task(Task)
	 */
	@FunctionalInterface
	public interface TaskHandler extends Task, Handler {}

	/**
	 * A {@link ResultTask} combined with {@link Handler}, for encapsulating a result-producing background task
	 * and its handlers in a single class.
	 * @param <T> the task result type
	 * @see ProgressWorker#task(ResultTask)
	 */
	@FunctionalInterface
	public interface ResultTaskHandler<T extends @Nullable Object> extends ResultTask<T>, Handler {

		/**
		 * Called using the {@link Dispatcher} after a successful execution,
		 * before {@link Handler#onSuccess()}.
		 * @param result the task result
		 */
		default void onResult(T result) {}
	}

	/**
	 * Extends {@link Handler} with progress and publish handlers.
	 * @param <V> the intermediate result type
	 * @see ProgressTaskHandler
	 * @see ProgressResultTaskHandler
	 */
	public interface ProgressHandler<V> extends Handler {

		/**
		 * Called using the {@link Dispatcher} when the progress, its maximum or its message changes, unless the task has
		 * been cancelled.
		 * @param progress the progress, as a whole
		 */
		default void onProgress(Progress progress) {}

		/**
		 * Called using the {@link Dispatcher} when intermediate results are available, unless the task has been cancelled.
		 * @param chunks the published chunks
		 */
		default void onPublish(List<V> chunks) {}
	}

	/**
	 * A {@link ProgressTask} combined with {@link ProgressHandler}, for encapsulating a progress-aware
	 * background task and its handlers in a single class.
	 * @param <V> the intermediate result type
	 * @see ProgressWorker#task(ProgressTask)
	 */
	@FunctionalInterface
	public interface ProgressTaskHandler<V> extends ProgressTask<V>, ProgressHandler<V> {}

	/**
	 * A {@link ProgressResultTask} combined with {@link ProgressHandler}, for encapsulating a progress-aware,
	 * result-producing background task and its handlers in a single class.
	 * @param <T> the task result type
	 * @param <V> the intermediate result type
	 * @see ProgressWorker#task(ProgressResultTask)
	 */
	@FunctionalInterface
	public interface ProgressResultTaskHandler<T extends @Nullable Object, V> extends ProgressResultTask<T, V>, ProgressHandler<V> {

		/**
		 * Called using the {@link Dispatcher} after a successful execution,
		 * before {@link Handler#onSuccess()}.
		 * @param result the task result
		 */
		default void onResult(T result) {}
	}

	/**
	 * A task's progress, its maximum, a message and whether it may be cancelled, for a progress task to report,
	 * intermediate results for it to publish, and whether it has been cancelled.
	 * <p>A task starts determinate, at {@link #DEFAULT_MAXIMUM}, without a message, cancellable. Each change reaches the
	 * {@code onProgress} handlers as a {@link Progress}, the whole of it as it is, so a task may move through stages,
	 * one it counts, checking for a cancel between its steps, followed by an indeterminate one, which it must finish once
	 * begun:
	 * {@snippet class = "is.codion.manual.javadoc.ProgressWorkerSnippets" region = "stages":
	 * progress.message("Downloading"); // @start region=stages
	 * progress.maximum(size);
	 * for (int downloaded = 0; downloaded < size; downloaded++) {
	 *   if (progress.cancelled()) {
	 *     return;
	 *   }
	 *   progress.report(downloaded);
	 * }
	 * progress.cancellable(false);
	 * if (progress.cancelled()) {
	 *   return;
	 * }
	 * progress.message("Installing");
	 * progress.maximum(0); // @end}
	 * @param <V> the intermediate result type
	 */
	public interface ProgressReporter<V> {

		/**
		 * @param progress the progress, 0 - maximum
		 */
		void report(int progress);

		/**
		 * Sets the maximum progress, the progress starting from 0 again: a positive maximum renders the progress
		 * determinate, 0 indeterminate.
		 * @param maximum the maximum progress, 0 for indeterminate
		 * @throws IllegalArgumentException in case the maximum is negative
		 */
		void maximum(int maximum);

		/**
		 * @param message a message describing what the task is doing, null for none
		 */
		void message(@Nullable String message);

		/**
		 * Whether the task may be cancelled now, false for a stage it must finish once begun,
		 * {@link ProgressWorker#cancel()} then being refused, a progress dialog offering a cancel enabling it accordingly.
		 * A task cancelled before this is called remains so, checking {@link #cancelled()} right after it tells.
		 * <p>The outcome of a task completing without being cancellable is always handled. One superseded by the next one
		 * while not cancellable is cancelled once it is again.
		 * @param cancellable true if the task may be cancelled now
		 */
		void cancellable(boolean cancellable);

		/**
		 * Publishes intermediate results, for the {@code onPublish} handlers.
		 * @param chunks the chunks to publish
		 */
		void publish(V... chunks);

		/**
		 * Whether the task has been cancelled, for it to check between its steps and stop, {@link ProgressWorker#cancel()}
		 * interrupting the task's thread only when {@link Builder#interruptible(boolean) interruptible}.
		 * @return true if the task has been cancelled
		 */
		boolean cancelled();
	}

	/**
	 * A task's progress as it reported it last, see {@link ProgressReporter}.
	 */
	public interface Progress {

		/**
		 * @return the progress, 0 - {@link #maximum()}
		 */
		int value();

		/**
		 * @return the maximum progress, 0 when indeterminate
		 */
		int maximum();

		/**
		 * @return true if the progress is indeterminate, its maximum 0
		 */
		boolean indeterminate();

		/**
		 * @return the message describing what the task is doing, an empty {@link Optional} for none
		 */
		Optional<String> message();

		/**
		 * @return true if the task may be cancelled now, see {@link ProgressReporter#cancellable(boolean)}
		 */
		boolean cancellable();
	}

	/**
	 * <p>Configures and executes a task.
	 * <p>Each handler method can be called multiple times to add multiple handlers.
	 * All handlers are called in the order they were added. When using a task that implements
	 * a handler interface (e.g. {@link TaskHandler}), those handler methods are added first,
	 * and any handlers added via this builder are called after.
	 * @param <T> the worker result type
	 * @param <V> the intermediate result type
	 */
	public sealed interface Builder<T extends @Nullable Object, V> {

		/**
		 * Adds a handler called using the {@link Dispatcher} before background processing is started.
		 * @param onStarted the handler to add
		 * @return this builder instance
		 */
		Builder<T, V> onStarted(Runnable onStarted);

		/**
		 * Adds a handler called using the {@link Dispatcher} when the task is done running,
		 * successfully or not, or as soon as it is cancelled, before the result is processed.
		 * @param onDone the handler to add
		 * @return this builder instance
		 */
		Builder<T, V> onDone(Runnable onDone);

		/**
		 * Adds a handler called using the {@link Dispatcher} with {@code true} before any {@link #onStarted(Runnable)}
		 * handlers and with {@code false} after any {@link #onDone(Runnable)} handlers, that is, before the result,
		 * exception or cancellation is handled, convenient for a state indicating that work is being performed:
		 * {@code onWorking(working::set)}. Only called with {@code false} in case it was called with {@code true},
		 * which is not the case for a task cancelled before it started.
		 * <p>Note that this represents a single worker, a state shared by workers which
		 * may overlap is reset when the first one is done, the others still working.
		 * @param onWorking the handler to add
		 * @return this builder instance
		 */
		Builder<T, V> onWorking(Consumer<Boolean> onWorking);

		/**
		 * Adds a handler called using the {@link Dispatcher} after a successful task run,
		 * after any {@link #onResult(Consumer)} handlers.
		 * @param onSuccess the handler to add
		 * @return this builder instance
		 */
		Builder<T, V> onSuccess(Runnable onSuccess);

		/**
		 * Adds a handler called using the {@link Dispatcher} when the result of a successful run is available,
		 * before any {@link #onSuccess(Runnable)} handlers.
		 * @param onResult the handler to add
		 * @return this builder instance
		 */
		Builder<T, V> onResult(Consumer<? super T> onResult);

		/**
		 * Adds a handler called using the {@link Dispatcher} when the progress, its maximum or its message changes,
		 * with all three as they are, unless the task has been cancelled.
		 * @param onProgress the handler to add
		 * @return this builder instance
		 */
		Builder<T, V> onProgress(Consumer<Progress> onProgress);

		/**
		 * Adds a handler called using the {@link Dispatcher} when chunks are available for publishing,
		 * unless the task has been cancelled.
		 * @param onPublish the handler to add
		 * @return this builder instance
		 */
		Builder<T, V> onPublish(Consumer<List<V>> onPublish);

		/**
		 * Adds a handler called using the {@link Dispatcher} if an exception occurred.
		 * <p>An exception without any {@code onException} handler is rethrown on the dispatch thread.
		 * @param onException the handler to add
		 * @return this builder instance
		 */
		Builder<T, V> onException(Consumer<Exception> onException);

		/**
		 * Adds a handler called using the {@link Dispatcher} if the background task is cancelled
		 * via {@link ProgressWorker#cancel()} or if it throws a {@link CancelException}
		 * or an {@link InterruptedException}.
		 * @param onCancelled the handler to add
		 * @return this builder instance
		 */
		Builder<T, V> onCancelled(Runnable onCancelled);

		/**
		 * Whether cancelling the worker interrupts the thread running the task, for a task which is blocked waiting, or which
		 * checks for it, to stop at once.
		 * <p>Not for a task using a database connection, interrupting one does not stop the statement it is running, and can
		 * destroy the connection, see {@code LocalEntityConnection}. Nor for a task in a transaction on an HTTP connection,
		 * which can not roll it back once interrupted, the request refused, the server rolling it back at the connection's next
		 * request, or at its idle timeout where none comes, its locks held until then.
		 * @param interruptible true if the task may be interrupted, false by default
		 * @return this builder instance
		 * @see ProgressWorker#cancel()
		 */
		Builder<T, V> interruptible(boolean interruptible);

		/**
		 * Overrides the {@link Dispatcher} used to run the handlers, {@link Dispatcher#instance()} by default.
		 * <p>Provided primarily for testing, {@link Dispatcher#SYNCHRONOUS} runs the handlers synchronously
		 * on the calling thread.
		 * @param dispatcher the dispatcher to use
		 * @return this builder instance
		 */
		Builder<T, V> dispatcher(Dispatcher dispatcher);

		/**
		 * Executes the task, on a background thread, cancelling the one being performed by the same worker, if any.
		 * <p>Must be called where a dispatch context is bound ({@link Dispatcher#bound()}), since the handler
		 * executor is resolved for the caller at this point, and implementations binding a context per request
		 * or session must resolve the right one.
		 * @return the worker performing the task
		 * @throws IllegalStateException if no dispatch context is bound (except when using {@link Dispatcher#SYNCHRONOUS})
		 */
		ProgressWorker execute();
	}

	private interface WorkerTask {}

	/**
	 * Whether the task can be cancelled, until it either has been or its outcome is handled, whichever comes first
	 */
	private enum Status {
		CANCELLABLE, NOT_CANCELLABLE, CANCELLED, HANDLED
	}

	private interface Lock {}

	/**
	 * A single execution of a task
	 */
	private static final class Execution<T extends @Nullable Object, V> {

		private final ProgressWorker worker;
		private final WorkerTask task;
		private final List<Runnable> onStarted;
		private final List<Runnable> onDone;
		private final List<Consumer<Boolean>> onWorking;
		private final List<Runnable> onSuccess;
		private final List<Consumer<? super T>> onResult;
		private final List<Consumer<Progress>> onProgress;
		private final List<Consumer<List<V>>> onPublish;
		private final List<Consumer<Exception>> onException;
		private final List<Runnable> onCancelled;
		private final Dispatcher dispatcher;
		private final Executor dispatchExecutor;
		private final boolean interruptible;

		private final AtomicReference<Status> status = new AtomicReference<>(Status.CANCELLABLE);

		private volatile boolean superseded = false;
		private volatile boolean working = false;// set and read by the handlers only, which are all run by the dispatch executor
		private @Nullable Throwable startedException;// set before the task is performed
		private final FutureTask<T> future = new FutureTask<>(this::doInBackground) {
			@Override
			protected void done() {
				dispatchExecutor.execute(Execution.this::finished);
			}
		};

		private Execution(DefaultBuilder<T, V> builder) {
			this.worker = builder.worker;
			this.task = builder.task;
			this.onStarted = builder.onStarted();
			this.onDone = builder.onDone();
			this.onWorking = builder.onWorking();
			this.onSuccess = builder.onSuccess();
			this.onResult = builder.onResult();
			this.onProgress = builder.onProgress();
			this.onPublish = builder.onPublish();
			this.onException = builder.onException();
			this.onCancelled = builder.onCancelled();
			this.dispatcher = builder.dispatcher();
			this.dispatchExecutor = dispatcher.executor();
			this.interruptible = builder.interruptible;
		}

		private boolean cancel() {
			if (!status.compareAndSet(Status.CANCELLABLE, Status.CANCELLED)) {
				return false;
			}
			// does nothing if the task has completed, finished() being about to be called
			future.cancel(interruptible);

			return true;
		}

		// Cancelled now, or once cancellable again
		private void supersede() {
			superseded = true;
			cancel();
		}

		private boolean cancelled() {
			return status.get() == Status.CANCELLED;
		}

		private T doInBackground() throws Exception {
			if (startedException instanceof Error) {
				throw (Error) startedException;
			}
			if (startedException != null) {
				throw Exceptions.runtime(startedException);
			}
			if (cancelled()) {
				throw new CancellationException();
			}
			if (task instanceof Task) {
				((Task) task).execute();
				return null;
			}
			else if (task instanceof ProgressTask) {
				((ProgressTask<V>) task).execute(new TaskProgressReporter());
				return null;
			}
			else if (task instanceof ResultTask) {
				return ((ResultTask<T>) task).execute();
			}
			else if (task instanceof ProgressResultTask) {
				return ((ProgressResultTask<T, V>) task).execute(new TaskProgressReporter());
			}

			throw new IllegalStateException("Unknown task type: " + task.getClass());
		}

		private void finished() {
			HandlerExceptions exceptions = new HandlerExceptions();
			Runnable outcome = outcome(exceptions);
			exceptions.run(onDone);
			if (working) {
				working = false;
				exceptions.accept(onWorking, false);
			}
			exceptions.run(singletonList(() -> worker.done(this)));
			if (handle()) {
				outcome.run();
			}
			else {
				exceptions.run(onCancelled);
			}
			exceptions.rethrow();
		}

		/**
		 * @return true if the outcome should be handled, after which it is too late to cancel, false if cancelled
		 */
		private boolean handle() {
			return status.getAndUpdate(current -> current == Status.CANCELLED ? current : Status.HANDLED) != Status.CANCELLED;
		}

		/**
		 * Determines the outcome before any handler is called, so that a handler exception can not change it.
		 * @return the outcome handlers to run
		 */
		private Runnable outcome(HandlerExceptions exceptions) {
			try {
				T result = future.get();

				return () -> {
					exceptions.accept(onResult, result);
					exceptions.run(onSuccess);
				};
			}
			catch (CancellationException e) {
				return () -> exceptions.run(onCancelled);
			}
			catch (InterruptedException e) {
				// not thrown by a done future
				Thread.currentThread().interrupt();

				return () -> exceptions.run(onCancelled);
			}
			catch (ExecutionException e) {
				Throwable cause = e.getCause();
				// the worker threads are only interrupted by cancel(), when interruptible
				if (cause instanceof CancelException || cause instanceof InterruptedException) {
					return () -> exceptions.run(onCancelled);
				}
				Exception exception = cause instanceof Exception ? (Exception) cause : new RuntimeException(cause);

				return () -> exceptions.failed(onException, exception);
			}
		}

		// An exception thrown by a handler fails the task, which is not performed
		private void started() {
			if (!cancelled()) {
				try {
					working = true;
					onWorking.forEach(handler -> handler.accept(true));
					onStarted.forEach(Runnable::run);
				}
				catch (Throwable e) {
					startedException = e;
				}
			}
		}

		private final class TaskProgressReporter implements ProgressReporter<V> {

			private DefaultProgress current = new DefaultProgress(0, DEFAULT_MAXIMUM, null, true);

			@Override
			public void report(int progress) {
				update(previous -> new DefaultProgress(progress, previous.maximum, previous.message, previous.cancellable));
			}

			@Override
			public void maximum(int maximum) {
				if (maximum < 0) {
					throw new IllegalArgumentException("Maximum progress must not be negative: " + maximum);
				}
				update(previous -> new DefaultProgress(0, maximum, previous.message, previous.cancellable));
			}

			@Override
			public void message(@Nullable String message) {
				update(previous -> new DefaultProgress(previous.value, previous.maximum, message, previous.cancellable));
			}

			@Override
			public void cancellable(boolean cancellable) {
				if (cancellable) {
					if (status.compareAndSet(Status.NOT_CANCELLABLE, Status.CANCELLABLE) && superseded) {
						cancel();
					}
				}
				else {
					status.compareAndSet(Status.CANCELLABLE, Status.NOT_CANCELLABLE);
				}
				update(previous -> new DefaultProgress(previous.value, previous.maximum, previous.message, cancellable));
			}

			@Override
			public void publish(V... chunks) {
				if (!onPublish.isEmpty() && !cancelled()) {
					dispatchExecutor.execute(() -> {
						if (!cancelled()) {
							onPublish.forEach(c -> c.accept(asList(chunks)));
						}
					});
				}
			}

			@Override
			public boolean cancelled() {
				return Execution.this.cancelled();
			}

			// The change and its dispatch as one, changes made from several threads reaching the handlers in the order made
			private synchronized void update(UnaryOperator<DefaultProgress> change) {
				current = change.apply(current);
				dispatch(current);
			}

			private void dispatch(Progress progress) {
				if (!onProgress.isEmpty() && !cancelled()) {
					dispatchExecutor.execute(() -> {
						// dispatched before the task was cancelled but run after, when the handlers may no longer expect it
						if (!cancelled()) {
							onProgress.forEach(c -> c.accept(progress));
						}
					});
				}
			}
		}
	}

	private static final class DefaultProgress implements Progress {

		private final int value;
		private final int maximum;
		private final @Nullable String message;
		private final boolean cancellable;

		private DefaultProgress(int value, int maximum, @Nullable String message, boolean cancellable) {
			this.value = value;
			this.maximum = maximum;
			this.message = message;
			this.cancellable = cancellable;
		}

		@Override
		public int value() {
			return value;
		}

		@Override
		public int maximum() {
			return maximum;
		}

		@Override
		public boolean indeterminate() {
			return maximum == 0;
		}

		@Override
		public Optional<String> message() {
			return Optional.ofNullable(message);
		}

		@Override
		public boolean cancellable() {
			return cancellable;
		}

		@Override
		public String toString() {
			return value + "/" + maximum + (message == null ? "" : " " + message) + (cancellable ? "" : ", not cancellable");
		}
	}

	private static final class DefaultBuilder<T extends @Nullable Object, V> implements Builder<T, V> {

		private final ProgressWorker worker;
		private final WorkerTask task;

		private @Nullable List<Runnable> onStarted;
		private @Nullable List<Runnable> onDone;
		private @Nullable List<Consumer<Boolean>> onWorking;
		private @Nullable List<Runnable> onSuccess;
		private @Nullable List<Consumer<? super T>> onResult;
		private @Nullable List<Consumer<Progress>> onProgress;
		private @Nullable List<Consumer<List<V>>> onPublish;
		private @Nullable List<Consumer<Exception>> onException;
		private @Nullable List<Runnable> onCancelled;
		private @Nullable Dispatcher dispatcher;
		private boolean interruptible = false;

		private DefaultBuilder(ProgressWorker worker, Task task) {
			this.worker = worker;
			this.task = requireNonNull(task);
		}

		private DefaultBuilder(ProgressWorker worker, ProgressTask<V> progressTask) {
			this.worker = worker;
			this.task = requireNonNull(progressTask);
		}

		private DefaultBuilder(ProgressWorker worker, ResultTask<T> resultTask) {
			this.worker = worker;
			this.task = requireNonNull(resultTask);
		}

		private DefaultBuilder(ProgressWorker worker, ProgressResultTask<T, V> progressResultTask) {
			this.worker = worker;
			this.task = requireNonNull(progressResultTask);
		}

		@Override
		public Builder<T, V> onStarted(Runnable onStarted) {
			this.onStarted = initialize(this.onStarted);
			this.onStarted.add(requireNonNull(onStarted));
			return this;
		}

		@Override
		public Builder<T, V> onDone(Runnable onDone) {
			this.onDone = initialize(this.onDone);
			this.onDone.add(requireNonNull(onDone));
			return this;
		}

		@Override
		public Builder<T, V> onWorking(Consumer<Boolean> onWorking) {
			this.onWorking = initialize(this.onWorking);
			this.onWorking.add(requireNonNull(onWorking));
			return this;
		}

		@Override
		public Builder<T, V> onSuccess(Runnable onSuccess) {
			this.onSuccess = initialize(this.onSuccess);
			this.onSuccess.add(requireNonNull(onSuccess));
			return this;
		}

		@Override
		public Builder<T, V> onResult(Consumer<? super T> onResult) {
			this.onResult = initialize(this.onResult);
			this.onResult.add(requireNonNull(onResult));
			return this;
		}

		@Override
		public Builder<T, V> onProgress(Consumer<Progress> onProgress) {
			this.onProgress = initialize(this.onProgress);
			this.onProgress.add(requireNonNull(onProgress));
			return this;
		}

		@Override
		public Builder<T, V> onPublish(Consumer<List<V>> onPublish) {
			this.onPublish = initialize(this.onPublish);
			this.onPublish.add(requireNonNull(onPublish));
			return this;
		}

		@Override
		public Builder<T, V> onException(Consumer<Exception> onException) {
			this.onException = initialize(this.onException);
			this.onException.add(requireNonNull(onException));
			return this;
		}

		@Override
		public Builder<T, V> onCancelled(Runnable onCancelled) {
			this.onCancelled = initialize(this.onCancelled);
			this.onCancelled.add(requireNonNull(onCancelled));
			return this;
		}

		@Override
		public Builder<T, V> interruptible(boolean interruptible) {
			this.interruptible = interruptible;
			return this;
		}

		@Override
		public Builder<T, V> dispatcher(Dispatcher dispatcher) {
			this.dispatcher = requireNonNull(dispatcher);
			return this;
		}

		@Override
		public ProgressWorker execute() {
			if (dispatcher() != Dispatcher.SYNCHRONOUS && !dispatcher().bound()) {
				throw new IllegalStateException("ProgressWorker.execute() must be called where a dispatch context is bound");
			}
			worker.execute(new Execution<>(this));

			return worker;
		}

		private Dispatcher dispatcher() {
			return dispatcher == null ? Dispatcher.instance() : dispatcher;
		}

		private List<Runnable> onStarted() {
			return onStarted == null ? emptyList() : onStarted;
		}

		private List<Runnable> onDone() {
			return onDone == null ? emptyList() : onDone;
		}

		private List<Consumer<Boolean>> onWorking() {
			return onWorking == null ? emptyList() : onWorking;
		}

		private List<Runnable> onSuccess() {
			return onSuccess == null ? emptyList() : onSuccess;
		}

		private List<Consumer<? super T>> onResult() {
			return onResult == null ? emptyList() : onResult;
		}

		private List<Consumer<Progress>> onProgress() {
			return onProgress == null ? emptyList() : onProgress;
		}

		private List<Consumer<List<V>>> onPublish() {
			return onPublish == null ? emptyList() : onPublish;
		}

		private List<Consumer<Exception>> onException() {
			return onException == null ? emptyList() : onException;
		}

		private List<Runnable> onCancelled() {
			return onCancelled == null ? emptyList() : onCancelled;
		}

		private static <B> List<B> initialize(@Nullable List<B> list) {
			return list == null ? new ArrayList<>(1) : list;
		}
	}

	/**
	 * Thrown by the default {@link Handler#onException(Exception)}, leaving the exception to the other handlers. Telling
	 * the default from an override this way, rather than by reflection, holds in an application minified by R8 as well,
	 * which renames the method, and adds it to an implementation not declaring it.
	 */
	private static final class Unhandled extends RuntimeException {

		@Serial
		private static final long serialVersionUID = 1;

		private Unhandled(Exception exception) {
			super(exception);
		}
	}

	/**
	 * Runs handlers, each one even if another throws, collecting the exceptions thrown,
	 * to be rethrown once all handlers have run.
	 */
	private static final class HandlerExceptions {

		private final List<Throwable> exceptions = new ArrayList<>(0);

		private @Nullable Exception unhandled;

		private void run(List<Runnable> handlers) {
			for (Runnable handler : handlers) {
				try {
					handler.run();
				}
				catch (Throwable exception) {
					exceptions.add(exception);
				}
			}
		}

		private <A> void accept(List<? extends Consumer<? super A>> handlers, A argument) {
			for (Consumer<? super A> handler : handlers) {
				try {
					handler.accept(argument);
				}
				catch (Throwable exception) {
					exceptions.add(exception);
				}
			}
		}

		/**
		 * Calls the handlers, the exception unhandled when there are none, or when the only ones are
		 * the default {@link Handler#onException(Exception)}, which leaves it to the others.
		 */
		private void failed(List<Consumer<Exception>> handlers, Exception exception) {
			boolean handled = false;
			for (Consumer<Exception> handler : handlers) {
				try {
					handler.accept(exception);
					handled = true;
				}
				catch (Unhandled e) {
					if (e.getCause() != exception) {
						exceptions.add(e);
						handled = true;
					}
				}
				catch (Throwable e) {
					exceptions.add(e);
					handled = true;
				}
			}
			if (!handled) {
				unhandled = exception;
			}
		}

		/**
		 * Rethrows an unhandled task exception, or else the first handler exception,
		 * with any handler exceptions not rethrown added as suppressed.
		 */
		private void rethrow() {
			if (unhandled == null && exceptions.isEmpty()) {
				return;
			}
			Throwable primary = unhandled == null ? exceptions.remove(0) : Exceptions.runtime(unhandled);
			exceptions.stream()
							// handlers may rethrow the same exception
							.filter(exception -> exception != primary)
							.forEach(primary::addSuppressed);
			if (primary instanceof Error) {
				throw (Error) primary;
			}

			throw Exceptions.runtime(primary);
		}
	}

	private static final class DaemonThreadFactory implements ThreadFactory {

		private final AtomicLong counter = new AtomicLong();

		@Override
		public Thread newThread(Runnable runnable) {
			Thread thread = new Thread(runnable, "ProgressWorker-" + counter.incrementAndGet());
			thread.setDaemon(true);

			return thread;
		}
	}
}