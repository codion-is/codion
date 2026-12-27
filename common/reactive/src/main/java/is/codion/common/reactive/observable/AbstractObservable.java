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
package is.codion.common.reactive.observable;

import is.codion.common.reactive.internal.Listeners;
import is.codion.common.reactive.observer.AbstractObserver;

import org.jspecify.annotations.Nullable;

/**
 * A base implementation of {@link Observable}, for one holding its own value. Subclasses implement {@link #get()} and
 * call {@link #notifyListeners(Object)} when the value has changed.
 * <p>{@link #get()} returns the value as it is, rather than a view of what changes later, {@link #changed()} comparing
 * it with the one before.
 * <p>A listener or consumer changing the value again supersedes the notification in progress, which ends once the
 * nested one has run, the listeners and consumers after it hearing the new value alone.
 * <p>{@link #changed()} returns the same instance on each call.
 * @param <T> the value type
 * @see Observable
 */
public abstract class AbstractObservable<T> extends AbstractObserver<T> implements Observable<T>, Listeners.Superseding {

	/**
	 * Guards the creation of every change observer: a lock no notification ever holds, unlike the monitor of an
	 * observable, which its changes may hold through their notification, so that a first call on another thread
	 * does not wait for listeners.
	 */
	private static final Lock LAZY = new Lock() {};

	private volatile @Nullable ChangeObserver<T> changeObserver;

	/**
	 * Instantiates a new {@link AbstractObservable}
	 */
	protected AbstractObservable() {}

	/**
	 * Instantiates a new {@link AbstractObservable}
	 * @param builder the builder whose listeners and consumers to add
	 */
	protected AbstractObservable(AbstractBuilder<T, ?> builder) {
		super(builder);
	}

	@Override
	public final ChangeObserver<T> changed() {
		ChangeObserver<T> result = changeObserver;
		if (result == null) {
			synchronized (LAZY) {
				result = changeObserver;
				if (result == null) {
					result = new DefaultChangeObserver<>(this);
					changeObserver = result;
				}
			}
		}

		return result;
	}

	private interface Lock {}
}
