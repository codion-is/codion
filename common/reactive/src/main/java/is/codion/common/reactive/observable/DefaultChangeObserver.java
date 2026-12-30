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
 * Copyright (c) 2025 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.reactive.observable;

import is.codion.common.reactive.internal.Listeners;
import is.codion.common.reactive.observer.AbstractObserver;
import is.codion.common.reactive.observer.Observer;

import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;
import java.util.function.Function;

import static is.codion.common.reactive.observable.Change.change;
import static java.util.Objects.deepEquals;

/**
 * Subscribes to the observable only while it has listeners or consumers, {@link #previous()} and {@link #current()}
 * subscribing to this one in turn, on the first and unsubscribing on the last, as a conditional does, so that the
 * values are neither read nor compared while nobody is listening.
 * @param <T> the value type
 */
final class DefaultChangeObserver<T> extends AbstractObserver<Change<T>>
				implements ChangeObserver<T>, Listeners.Hooks, Listeners.Superseding {

	private final Observable<T> observable;
	private final Runnable notifyChange = this::notifyChange;
	private final ValueObserver previous = new ValueObserver(Change::previous);
	private final ValueObserver current = new ValueObserver(Change::current);

	private @Nullable T value;

	DefaultChangeObserver(Observable<T> observable) {
		this.observable = observable;
	}

	@Override
	public Observer<T> previous() {
		return previous;
	}

	@Override
	public Observer<T> current() {
		return current;
	}

	@Override
	public void onFirstListener() {
		//the value as it is now, the previous value of the first change from here on
		T currentValue = observable.get();
		synchronized (this) {
			value = currentValue;
		}
		observable.addListener(notifyChange);
	}

	@Override
	public void onLastListener() {
		observable.removeListener(notifyChange);
	}

	//a listener rather than a consumer, reading the current value, not the one notified, which a listener before
	//it may have changed since, the change to the new one then reported already
	private void notifyChange() {
		T newValue = observable.get();
		T previousValue;
		synchronized (this) {
			previousValue = value;
			//an equal value replaces the one held without notifying, so previous() is the latest instance notified
			value = newValue;
		}
		if (!deepEquals(previousValue, newValue)) {
			notifyListeners(change(previousValue, newValue));
		}
	}

	private final class ValueObserver extends AbstractObserver<T> implements Listeners.Hooks, Listeners.Superseding {

		private final Function<Change<T>, @Nullable T> value;
		private final Consumer<Change<T>> consumer = this::notify;

		private ValueObserver(Function<Change<T>, @Nullable T> value) {
			this.value = value;
		}

		@Override
		public void onFirstListener() {
			DefaultChangeObserver.this.addConsumer(consumer);
		}

		@Override
		public void onLastListener() {
			DefaultChangeObserver.this.removeConsumer(consumer);
		}

		private void notify(Change<T> change) {
			notifyListeners(value.apply(change));
		}
	}
}
