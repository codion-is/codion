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

import is.codion.common.reactive.value.Value;
import is.codion.common.reactive.value.Value.Validator;

import org.jspecify.annotations.Nullable;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

import static java.util.Objects.requireNonNull;

/**
 * A task scheduler based on a {@link ScheduledExecutorService}, scheduled at a fixed rate,
 * using a daemon thread by default.
 * A TaskScheduler can be stopped and restarted, the task never running more than once at a time.
 * An exception thrown by the task stops the scheduler and is passed on to the thread's {@link Thread.UncaughtExceptionHandler},
 * unless a handler is specified, see {@link Builder#onException(BiConsumer)}.
 * {@snippet class = "is.codion.manual.javadoc.TaskSchedulerSnippets" region = "usage":
 * TaskScheduler scheduler = builder() // @start region=usage
 *         .task(() -> System.out.println("Running wild..."))
 *         .interval(2, TimeUnit.SECONDS)
 *         .build();
 *
 * scheduler.start();
 * // ...
 * scheduler.interval().set(1); // task restarted using the new interval
 * // ...
 * scheduler.stop(); // @end}
 * @see TaskScheduler#builder()
 */
public final class TaskScheduler {

	private static final Validator<Integer> INTERVAL_VALIDATOR = new IntervalValidator();

	private final Lock lock = new Lock() {};
	private final Lock taskLock = new Lock() {};
	private final Task task;
	private final @Nullable BiConsumer<TaskScheduler, Exception> onException;
	private final Value<Integer> interval;
	private final int initialDelay;
	private final TimeUnit timeUnit;
	private final ThreadFactory threadFactory;

	private @Nullable ScheduledExecutorService executorService;

	private TaskScheduler(DefaultBuilder builder) {
		this.task = builder.task;
		this.onException = builder.onException;
		this.interval = Value.builder()
						.nonNull(builder.interval)
						.validator(INTERVAL_VALIDATOR)
						.listener(this::onIntervalChanged)
						.build();
		this.initialDelay = builder.initialDelay;
		this.timeUnit = builder.timeUnit;
		this.threadFactory = builder.threadFactory();
	}

	/**
	 * Controls the task interval and when set, in case this scheduler was running, re-schedules the task.
	 * If the scheduler was stopped it will remain so, the new interval coming into effect on next start.
	 * @return the {@link Value} controlling the interval
	 */
	public Value<Integer> interval() {
		return interval;
	}

	/**
	 * @return the time unit
	 */
	public TimeUnit timeUnit() {
		return timeUnit;
	}

	/**
	 * Starts this TaskScheduler, if it is running it is restarted, using the initial delay specified during construction.
	 * @return this TaskScheduler instance
	 */
	public TaskScheduler start() {
		synchronized (lock) {
			stop();
			ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(threadFactory);
			executor.scheduleAtFixedRate(() -> run(executor), initialDelay, interval.getOrThrow(), timeUnit);
			executorService = executor;

			return this;
		}
	}

	/**
	 * Stops this TaskScheduler, if it is not running calling this method has no effect.
	 * The task, in case it is running, is neither interrupted nor waited for.
	 */
	public void stop() {
		synchronized (lock) {
			if (running() && executorService != null) {
				executorService.shutdown();
				executorService = null;
			}
		}
	}

	/**
	 * @return true if this TaskScheduler is running
	 */
	public boolean running() {
		synchronized (lock) {
			return executorService != null && !executorService.isShutdown();
		}
	}

	/**
	 * @return a new {@link Builder.TaskStep} instance.
	 */
	public static Builder.TaskStep builder() {
		return DefaultBuilder.TASK;
	}

	/**
	 * A task run by a {@link TaskScheduler}
	 */
	@FunctionalInterface
	public interface Task {

		/**
		 * Executes the task.
		 * @throws Exception in case of an exception
		 * @see Builder#onException(BiConsumer)
		 */
		void execute() throws Exception;
	}

	/**
	 * A builder for {@link TaskScheduler}
	 */
	public sealed interface Builder {

		/**
		 * Provides a {@link Builder.IntervalStep}
		 */
		sealed interface TaskStep {

			/**
			 * @param task the task to run
			 * @return a new {@link Builder.IntervalStep} instance.
			 */
			Builder.IntervalStep task(Task task);
		}

		/**
		 * Provides a {@link Builder}
		 */
		sealed interface IntervalStep {

			/**
			 * @param interval the interval
			 * @param timeUnit the time unit
			 * @return a builder instance
			 */
			Builder interval(int interval, TimeUnit timeUnit);
		}

		/**
		 * @param initialDelay the initial start delay, used on restarts as well
		 * @return this builder instance
		 */
		Builder initialDelay(int initialDelay);

		/**
		 * Note that this overrides {@link #name(String)}
		 * @param threadFactory the thread factory to use
		 * @return this builder instance
		 */
		Builder threadFactory(ThreadFactory threadFactory);

		/**
		 * Note that this is overridden by {@link #threadFactory(ThreadFactory)}
		 * @param name the name to use for the scheduler thread
		 * @return this builder instance
		 */
		Builder name(String name);

		/**
		 * <p>Specifies a handler for an exception thrown by the task, called on the scheduler thread,
		 * the scheduler carrying on unless the handler stops it.
		 * <p>By default, the scheduler stops and the exception is passed on to the thread's {@link Thread.UncaughtExceptionHandler},
		 * as is always the case for an {@link Error}, and for an exception thrown by the handler.
		 * @param onException receives this scheduler and the exception
		 * @return this builder instance
		 */
		Builder onException(BiConsumer<TaskScheduler, Exception> onException);

		/**
		 * Builds and starts a new {@link TaskScheduler}.
		 * @return a new {@link TaskScheduler}.
		 */
		TaskScheduler start();

		/**
		 * @return a new {@link TaskScheduler}.
		 */
		TaskScheduler build();
	}

	private void run(ScheduledExecutorService executor) {
		try {
			synchronized (taskLock) {
				//may have been stopped while waiting for a run from before a restart
				if (!executor.isShutdown()) {
					execute();
				}
			}
		}
		catch (Throwable e) {
			//the executor would drop the task without a word, while seemingly still running
			executor.shutdown();
			Thread thread = Thread.currentThread();
			thread.getUncaughtExceptionHandler().uncaughtException(thread, e);
		}
	}

	private void execute() throws Exception {
		try {
			task.execute();
		}
		catch (Exception e) {
			if (onException == null) {
				throw e;
			}
			onException.accept(this, e);
		}
	}

	private void onIntervalChanged() {
		synchronized (lock) {
			if (running()) {
				start();
			}
		}
	}

	private static final class DefaultTaskStep implements Builder.TaskStep {

		@Override
		public Builder.IntervalStep task(Task task) {
			return new DefaultIntervalStep(requireNonNull(task));
		}
	}

	private static final class DefaultIntervalStep implements Builder.IntervalStep {

		private final Task task;

		private DefaultIntervalStep(Task task) {
			this.task = task;
		}

		@Override
		public Builder interval(int interval, TimeUnit timeUnit) {
			return new DefaultBuilder(task, interval, requireNonNull(timeUnit));
		}
	}

	private static final class DefaultBuilder implements Builder {

		private static final Builder.TaskStep TASK = new DefaultTaskStep();

		private final Task task;
		private final int interval;
		private final TimeUnit timeUnit;

		private int initialDelay;
		private @Nullable ThreadFactory threadFactory;
		private @Nullable String name;
		private @Nullable BiConsumer<TaskScheduler, Exception> onException;

		private DefaultBuilder(Task task, int interval, TimeUnit timeUnit) {
			if (interval <= 0) {
				throw new IllegalArgumentException("Interval must be a positive integer");
			}
			this.task = task;
			this.interval = interval;
			this.timeUnit = timeUnit;
		}

		@Override
		public Builder initialDelay(int initialDelay) {
			if (initialDelay < 0) {
				throw new IllegalArgumentException("Initial delay can not be negative");
			}
			this.initialDelay = initialDelay;
			return this;
		}

		@Override
		public Builder threadFactory(ThreadFactory threadFactory) {
			this.threadFactory = requireNonNull(threadFactory);
			return this;
		}

		@Override
		public Builder name(String name) {
			this.name = requireNonNull(name);
			return this;
		}

		@Override
		public Builder onException(BiConsumer<TaskScheduler, Exception> onException) {
			this.onException = requireNonNull(onException);
			return this;
		}

		@Override
		public TaskScheduler start() {
			TaskScheduler taskScheduler = build();
			taskScheduler.start();

			return taskScheduler;
		}

		@Override
		public TaskScheduler build() {
			return new TaskScheduler(this);
		}

		private ThreadFactory threadFactory() {
			return threadFactory == null ? new DaemonThreadFactory(name) : threadFactory;
		}
	}

	private static final class DaemonThreadFactory implements ThreadFactory {

		private final @Nullable String name;

		private DaemonThreadFactory(@Nullable String name) {
			this.name = name;
		}

		@Override
		public Thread newThread(Runnable runnable) {
			Thread thread = new Thread(runnable);
			thread.setDaemon(true);
			if (name != null) {
				thread.setName(name);
			}

			return thread;
		}
	}

	private static final class IntervalValidator implements Validator<Integer> {

		@Override
		public void validate(@Nullable Integer interval) {
			if (interval == null || interval <= 0) {
				throw new IllegalArgumentException("Interval must be a positive integer");
			}
		}
	}

	private interface Lock {}
}
