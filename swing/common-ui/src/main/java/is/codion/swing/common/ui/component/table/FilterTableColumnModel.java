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
 * Copyright (c) 2013 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.common.ui.component.table;

import is.codion.common.reactive.observable.Observable;
import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.ObservableValueList;

import javax.swing.DefaultListSelectionModel;
import javax.swing.ListSelectionModel;
import javax.swing.table.TableColumn;
import javax.swing.table.TableColumnModel;
import java.util.Collection;
import java.util.List;

/**
 * A TableColumnModel handling hidden columns.
 * Note that this column model does not support dynamically adding or removing columns,
 * {@link #addColumn(TableColumn)} and {@link #removeColumn(TableColumn)} both throw {@link UnsupportedOperationException}.
 * @param <C> the type of column identifier
 */
public interface FilterTableColumnModel<C> extends TableColumnModel {

	/**
	 * @return an unmodifiable view of all columns in this model, both hidden and visible, in no particular order
	 */
	Collection<FilterTableColumn<C>> all();

	/**
	 * @return an unmodifiable view of all column identifiers in this model, both hidden and visible, in no particular order
	 */
	Collection<C> identifiers();

	/**
	 * @return the visible columns
	 */
	VisibleColumns<C> visible();

	/**
	 * @return the hidden columns
	 */
	HiddenColumns<C> hidden();

	/**
	 * @return the {@link ColumnSelection}
	 * @see #getSelectionModel()
	 */
	ColumnSelection<C> selection();

	@Override
	ColumnSelection<C> getSelectionModel();

	/**
	 * Returns a {@link State} instance controlling whether this model is locked or not.
	 * A locked column model does not allow adding or removing of columns, but columns can be reordered.
	 * The visible state of a column rejects a change with an {@link IllegalArgumentException} while locked.
	 * @return a {@link State} controlling whether this model is locked or not
	 */
	State locked();

	/**
	 * Returns the TableColumn with the given identifier
	 * @param identifier the column identifier
	 * @return the TableColumn with the given identifier
	 * @throws IllegalArgumentException in case this table model does not contain a column with the given identifier
	 */
	FilterTableColumn<C> get(C identifier);

	/**
	 * Returns the visible column at the given index, the index being the column's position among the visible
	 * columns, as {@link #indexOf(Object)} returns and {@link #moveColumn(int, int)} takes - not its model index.
	 * @param columnIndex the column index
	 * @return the column at the given index
	 * @throws ArrayIndexOutOfBoundsException in case no visible column occupies the given index
	 */
	FilterTableColumn<C> columnAt(int columnIndex);

	@Override
	FilterTableColumn<C> getColumn(int columnIndex);

	/**
	 * Returns the {@link State} for controlling the column visibility.
	 * <p>A hidden column keeps its place among the others, shown again where it was, after the columns
	 * which were before it, a column moved passing only the visible columns it is moved over.
	 * @param identifier the column identifier
	 * @return a {@link State} for controlling the column visibility
	 * @throws IllegalArgumentException in case the column is not found
	 */
	State visible(C identifier);

	/**
	 * Returns the column's position among the visible columns, which changes as columns are moved, hidden and
	 * shown - not its model index. The inverse of {@link #columnAt(int)}.
	 * @param identifier the column identifier
	 * @return the column index
	 * @throws IllegalArgumentException in case no visible column has the given identifier
	 */
	int indexOf(C identifier);

	/**
	 * @param identifier the column identifier
	 * @return true if this column model contains a column with the given identifier
	 */
	boolean contains(C identifier);

	/**
	 * Shows all the columns, in the order the model was created with.
	 */
	void reset();

	/**
	 * @return an observer notified each time a column is hidden
	 */
	Observer<C> columnHidden();

	/**
	 * @return an observer notified each time a column is shown
	 */
	Observer<C> columnShown();

	/**
	 * Controls the visible columns
	 * @param <C> the column identifier type
	 */
	interface VisibleColumns<C> extends Observable<List<C>> {

		/**
		 * @return the visible columns or an empty list in case no columns are visible
		 */
		@Override
		List<C> get();

		/**
		 * Arranges the columns so that only the given columns are visible and in the given order
		 * @param identifiers the column identifiers
		 * @throws IllegalArgumentException in case a column is not found
		 */
		void set(C... identifiers);

		/**
		 * Arranges the columns so that only the given columns are visible and in the given order
		 * @param identifiers the column identifiers
		 * @throws IllegalArgumentException in case a column is not found
		 */
		void set(List<? extends C> identifiers);

		/**
		 * @return an unmodifiable view of the currently visible columns
		 */
		List<FilterTableColumn<C>> columns();
	}

	/**
	 * Observes the hidden columns
	 * @param <C> the column identifier type
	 */
	interface HiddenColumns<C> extends Observable<Collection<C>> {

		/**
		 * @return the hidden columns or an empty list in case no columns are hidden
		 */
		@Override
		Collection<C> get();

		/**
		 * @return an unmodifiable view of the currently hidden columns
		 */
		Collection<FilterTableColumn<C>> columns();
	}

	/**
	 * A column selection model
	 * @param <C> the column identifier type
	 */
	interface ColumnSelection<C> extends ListSelectionModel {

		/**
		 * @return an {@link ObservableState} indicating whether a column selection is present
		 */
		ObservableState present();

		/**
		 * @return the selected column indexes
		 */
		ObservableValueList<Integer> indexes();

		/**
		 * @return the selected column identifiers
		 */
		ObservableValueList<C> identifiers();

		/**
		 * @return the anchor selection index
		 * @see DefaultListSelectionModel#getAnchorSelectionIndex()
		 */
		ColumnIndex anchor();

		/**
		 * @return the lead selection index
		 * @see DefaultListSelectionModel#getLeadSelectionIndex()
		 */
		ColumnIndex lead();

		/**
		 * Represents an anchor or lead selection index.
		 */
		interface ColumnIndex extends Observable<Integer> {

			/**
			 * @return an {@link ObservableState} indicating whether an index is present
			 */
			ObservableState present();
		}
	}
}
