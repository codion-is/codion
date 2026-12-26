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
package is.codion.common.model.filter;

import is.codion.common.model.filter.FilterModel.ItemSource;
import is.codion.common.model.filter.FilterModel.Refresher;
import is.codion.common.model.worker.ProgressWorker;
import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.signal.Signal;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.dispatch.Dispatcher;
import is.codion.common.utilities.exceptions.Exceptions;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static is.codion.common.model.worker.ProgressWorker.progressWorker;
import static java.util.Objects.requireNonNull;
import static java.util.concurrent.TimeUnit.MILLISECONDS;

/**
 * The default {@link Refresher} implementation, performing an async refresh via {@link ProgressWorker} when
 * {@link #async()} is enabled and the refresh is triggered where a dispatch context is bound, the UI thread on
 * UI platforms (see {@link Dispatcher#bound()}), otherwise a synchronous refresh on the calling thread.
 * <p>One asynchronous fetch runs at a time. A superseded fetch is left to finish, as interrupting a thread using a
 * database connection can destroy the connection, and does not stop the statement otherwise, and its result is discarded.
 * The latest refresh asked for meanwhile starts when it ends, so a burst keeps nothing queued on the connection.
 * @param <T> the model item type
 */
final class DefaultRefresher<T> implements Refresher<T> {

	//One thread for the whole JVM, it only hands the start back to a dispatch context, never blocking.
	//Its thread starts on the first delayed refresh, not here - an application leaving delay() at zero,
	//which is the default, never starts it, so do not prestart the core thread.
	private static final ScheduledExecutorService SCHEDULER =
					Executors.newSingleThreadScheduledExecutor(runnable -> {
						Thread thread = new Thread(runnable, "RefreshScheduler");
						thread.setDaemon(true);

						return thread;
					});

	private final Signal<Collection<T>> resultSignal = Signal.signal();
	private final Signal<Exception> exceptionSignal = Signal.signal();
	private final ProgressWorker fetch = progressWorker();
	// Waiting out the delay, or refreshing synchronously
	private final State busy = State.state();
	private final ObservableState active = State.or(fetch.active(), busy);
	private final @Nullable ItemSource<T> source;
	private final State async;
	private final Value<Integer> delay;
	private final @Nullable Consumer<Collection<T>> onResult;
	private final Consumer<Exception> onException;

	private @Nullable ScheduledRefresh scheduledRefresh;
	// Starts the latest asynchronous refresh again, called only while it is active
	private Runnable restart = () -> {};

	private DefaultRefresher(DefaultBuilder<T> builder) {
		this.source = builder.source;
		this.async = State.state(FilterModel.ASYNC.getOrThrow());
		this.delay = Value.builder()
						.nonNull(0)
						.value(FilterModel.REFRESH_DELAY.getOrThrow())
						.validator(new DelayValidator())
						.build();
		this.onResult = builder.onResult;
		this.onException = builder.onException == null ? new RethrowExceptionHandler() : builder.onException;
	}

	@Override
	public State async() {
		return async;
	}

	@Override
	public Value<Integer> delay() {
		return delay;
	}

	@Override
	public ObservableState active() {
		return active;
	}

	@Override
	public Observer<Collection<T>> result() {
		return resultSignal.observer();
	}

	@Override
	public Observer<Exception> exception() {
		return exceptionSignal.observer();
	}

	@Override
	public void refresh() {
		doRefresh(null);
	}

	@Override
	public void refresh(Consumer<Collection<T>> onResult) {
		doRefresh(requireNonNull(onResult));
	}

	@Override
	public void restart() {
		if (fetch.active().is() && Dispatcher.instance().bound()) {
			restart.run();
		}
	}

	private void doRefresh(@Nullable Consumer<Collection<T>> onResult) {
		if (source == null) {
			return;
		}
		Supplier<Collection<T>> fetch;
		try {
			//prepared here, on the thread refreshing, whichever way the fetch is then performed
			fetch = requireNonNull(source.prepare());
		}
		catch (Exception e) {
			//a refresh which could not be prepared has failed, as one which could not be fetched,
			//a refresh under way, should there be one, carrying on
			exceptionSignal.accept(e);
			onException.accept(e);
			return;
		}
		if (async.is() && Dispatcher.instance().bound()) {
			refreshAsync(fetch, onResult);
		}
		else {
			refreshSync(fetch, onResult);
		}
	}

	private void refreshAsync(Supplier<Collection<T>> items, @Nullable Consumer<Collection<T>> onResult) {
		int delayMillis = delay.getOrThrow();
		if (delayMillis == 0) {
			cancelScheduledRefresh();
			startRefresh(items, onResult);
		}
		else {
			//a refresh is under way from the moment it is asked for, waiting is part of it
			busy.set(true);
			cancelScheduledRefresh();
			fetch.cancel();
			//the executor is resolved here, on the dispatch context this was called from, so that an
			//implementation binding one per request or session resolves the right one
			scheduledRefresh = new ScheduledRefresh(items, onResult, Dispatcher.instance().executor());
			scheduledRefresh.schedule(delayMillis);
		}
	}

	private void startRefresh(Supplier<Collection<T>> items, @Nullable Consumer<Collection<T>> onResult) {
		restart = () -> startRefresh(items, onResult);
		fetch.task(items::get)
						.onResult(result -> onRefreshResult(result, onResult))
						.onException(this::onRefreshException)
						.execute();
		busy.set(false);
	}

	private void refreshSync(Supplier<Collection<T>> items, @Nullable Consumer<Collection<T>> onResult) {
		//a synchronous refresh supersedes like any other: a fetch in flight or one waiting out
		//delay() is cancelled rather than left to fetch and deliver after this one has
		busy.set(true);
		cancelScheduledRefresh();
		fetch.cancel();
		Collection<T> result;
		try {
			//only the refresh itself is guarded; a result consumer throwing must propagate,
			//as it does on the async path, rather than being reported as a refresh failure
			result = items.get();
		}
		catch (Exception e) {
			onRefreshException(e);
			return;
		}
		onRefreshResult(result, onResult);
	}

	private void onRefreshException(Exception exception) {
		busy.set(false);
		exceptionSignal.accept(exception);
		onException.accept(exception);
	}

	private void onRefreshResult(Collection<T> result, @Nullable Consumer<Collection<T>> onResult) {
		busy.set(false);
		if (this.onResult != null) {
			this.onResult.accept(result);
		}
		if (onResult != null) {
			onResult.accept(result);
		}
		resultSignal.accept(result);
	}

	private void cancelScheduledRefresh() {
		ScheduledRefresh scheduled = scheduledRefresh;
		if (scheduled != null) {
			scheduledRefresh = null;
			scheduled.cancel();
		}
	}

	/**
	 * A refresh waiting out {@link #delay()}, replaced by each one arriving while it waits, so that a burst
	 * results in a single fetch once they stop.
	 */
	private final class ScheduledRefresh implements Runnable {

		private final Supplier<Collection<T>> items;
		private final @Nullable Consumer<Collection<T>> onResult;
		private final Executor executor;

		private @Nullable ScheduledFuture<?> future;

		private ScheduledRefresh(Supplier<Collection<T>> items, @Nullable Consumer<Collection<T>> onResult,
														 Executor executor) {
			this.items = items;
			this.onResult = onResult;
			this.executor = executor;
		}

		@Override
		public void run() {
			//on the scheduler thread, which hands the start back to the dispatch context, where
			//ProgressWorker.execute() requires to be called
			executor.execute(this::start);
		}

		private void schedule(int delayMillis) {
			future = SCHEDULER.schedule(this, delayMillis, MILLISECONDS);
		}

		private void cancel() {
			ScheduledFuture<?> scheduledFuture = future;
			if (scheduledFuture != null) {
				scheduledFuture.cancel(false);
			}
		}

		private void start() {
			//cancel() may have arrived too late to stop this one, so the identity check has the final say
			if (scheduledRefresh == this) {
				scheduledRefresh = null;
				startRefresh(items, onResult);
			}
		}
	}

	private static final class DelayValidator implements Value.Validator<Integer> {

		@Override
		public void validate(@Nullable Integer delay) {
			if (delay != null && delay < 0) {
				throw new IllegalArgumentException("Refresh delay can not be negative: " + delay);
			}
		}
	}

	private static final class RethrowExceptionHandler implements Consumer<Exception> {

		@Override
		public void accept(Exception exception) {
			throw Exceptions.runtime(exception);
		}
	}

	static final class DefaultBuilder<T> implements Builder<T> {

		private @Nullable ItemSource<T> source;
		private @Nullable Consumer<Collection<T>> onResult;
		private @Nullable Consumer<Exception> onException;

		@Override
		public Builder<T> items(@Nullable Supplier<Collection<T>> items) {
			this.source = items == null ? null : () -> items;
			return this;
		}

		@Override
		public Builder<T> source(@Nullable ItemSource<T> source) {
			this.source = source;
			return this;
		}

		@Override
		public Builder<T> onResult(@Nullable Consumer<Collection<T>> onResult) {
			this.onResult = onResult;
			return this;
		}

		@Override
		public Builder<T> onException(@Nullable Consumer<Exception> onException) {
			this.onException = onException;
			return this;
		}

		@Override
		public Refresher<T> build() {
			return new DefaultRefresher<>(this);
		}
	}
}
