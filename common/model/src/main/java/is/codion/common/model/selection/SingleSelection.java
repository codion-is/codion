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
 * Copyright (c) 2024 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.model.selection;

import is.codion.common.model.CancelException;
import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.value.Value;

/**
 * A selection model managing a single selected item.
 * @param <T> the item type
 */
public interface SingleSelection<T> {

	/**
	 * @return an {@link ObservableState} indicating whether a selection is present
	 * @see #empty()
	 */
	ObservableState present();

	/**
	 * @return an {@link ObservableState} indicating whether the selection is empty
	 * @see #present()
	 */
	ObservableState empty();

	/**
	 * To prevent a selection change, add a listener throwing a {@link CancelException}.
	 * <p>
	 * Note that this is a best-effort warning mechanism, not a transactional revert: throwing a
	 * {@link CancelException} lets a listener react before the change (for example to save unsaved edits),
	 * but does not roll the selection or model back to a consistent state - temporary inconsistency is tolerated.
	 * @return a sensor notified when the selection is about to change
	 */
	Sensor changing();

	/**
	 * <p>Returns the {@link Value} controlling the selected item.
	 * <p>Notifies when the selected item changes, and when the instance the selection refers to is replaced, as
	 * happens when the items are refreshed or replaced, the replacement being the same item by {@code equals()}
	 * but not the same object, which suits state derived from the item. A listener acting on another item being
	 * selected, loading it or moving to it, belongs on {@link Value#changed()}, notified only when the item differs
	 * by {@code equals()}: {@code item().changed().current().addConsumer(this::load)}.
	 * @return the {@link Value} controlling the selected item
	 */
	Value<T> item();

	/**
	 * Clears the selection
	 */
	void clear();

	/**
	 * @return a default {@link SingleSelection} implementation
	 * @param <T> the item type
	 */
	static <T> SingleSelection<T> singleSelection() {
		return new DefaultSingleSelection<>();
	}
}
