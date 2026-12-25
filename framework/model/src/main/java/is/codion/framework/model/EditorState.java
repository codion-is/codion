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
package is.codion.framework.model;

import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;

/**
 * A state of an editor, updated and notified separately, so that all of them can be updated before the first one is
 * notified. A state combined from two of them then reads both as they are, where one notified as it is updated would
 * have it read the other as it was, changing and then changing back.
 */
final class EditorState implements ObservableState {

	private final State notified;
	private final ObservableState not = new Not();

	private volatile boolean value;

	EditorState() {
		this(false);
	}

	EditorState(boolean value) {
		this.value = value;
		this.notified = State.state(value);
	}

	@Override
	public String toString() {
		return Boolean.toString(value);
	}

	@Override
	public boolean is() {
		return value;
	}

	@Override
	public ObservableState not() {
		return not;
	}

	@Override
	public Observer<Boolean> observer() {
		return notified.observer();
	}

	/**
	 * Updates this state without notifying it, see {@link #notifyChange()}
	 */
	void update(boolean value) {
		this.value = value;
	}

	/**
	 * Notifies this state in case it has changed since it was last notified
	 */
	void notifyChange() {
		notified.set(value);
	}

	private final class Not implements ObservableState {

		@Override
		public String toString() {
			return Boolean.toString(is());
		}

		@Override
		public boolean is() {
			return !value;
		}

		@Override
		public ObservableState not() {
			return EditorState.this;
		}

		@Override
		public Observer<Boolean> observer() {
			return notified.not().observer();
		}
	}
}
