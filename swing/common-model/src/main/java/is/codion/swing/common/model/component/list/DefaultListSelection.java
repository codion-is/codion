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
package is.codion.swing.common.model.component.list;

import is.codion.common.model.filter.FilterModel.IncludedItems;
import is.codion.common.model.selection.MultiSelection;
import is.codion.common.reactive.event.Event;
import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;

import javax.swing.DefaultListSelectionModel;
import java.util.Collection;
import java.util.NavigableSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

import static is.codion.common.model.selection.MultiSelection.multiSelection;
import static java.util.Collections.singleton;
import static java.util.Collections.unmodifiableSet;
import static java.util.Objects.requireNonNull;

/**
 * A {@link DefaultListSelectionModel} serving as the {@link IndexStore} of a common {@link MultiSelection}, whose index
 * and item facades it forwards to. The keyboard actions moving the lead without changing the selection are enabled
 * only for a {@link DefaultListSelectionModel} (BasicTableUI and BasicListUI), hence the extension.
 */
final class DefaultListSelection<R> extends DefaultListSelectionModel implements FilterListSelection<R> {

	private final Event changing = Event.event();
	private final Event changed = Event.event();
	private final Event adjusting = Event.event();
	private final State singleSelection = State.state(false);
	private final Grouping grouping = new DefaultGrouping();
	private final MultiSelection<R> selection;

	private boolean endingGroup = false;
	//true while DefaultListSelectionModel carries out a mode change or an addition via setSelectionInterval(), a change
	//notified by the addition or the store already, or a restore not to notify, the selection already allowed by the new mode
	private boolean delegating = false;

	DefaultListSelection(IncludedItems<R> items) {
		this.selection = multiSelection(requireNonNull(items), new ListStore());
		//only where the state and the mode disagree, a single interval mode set being as much not single as multiple
		singleSelection.addConsumer(singleSelectionMode -> {
			if (singleSelectionMode != (getSelectionMode() == SINGLE_SELECTION)) {
				setSelectionMode(singleSelectionMode ? SINGLE_SELECTION : MULTIPLE_INTERVAL_SELECTION);
			}
		});
	}

	@Override
	public State singleSelection() {
		return singleSelection;
	}

	@Override
	public ObservableState multiple() {
		return selection.multiple();
	}

	@Override
	public ObservableState single() {
		return selection.single();
	}

	@Override
	public ObservableState present() {
		return selection.present();
	}

	@Override
	public ObservableState empty() {
		return selection.empty();
	}

	@Override
	public Sensor changing() {
		return changing.sensor();
	}

	@Override
	public Value<Integer> index() {
		return selection.index();
	}

	@Override
	public Indexes indexes() {
		return selection.indexes();
	}

	@Override
	public Value<R> item() {
		return selection.item();
	}

	@Override
	public Items<R> items() {
		return selection.items();
	}

	@Override
	public int count() {
		return selection.count();
	}

	@Override
	public void selectAll() {
		selection.selectAll();
	}

	@Override
	public Grouping grouping() {
		return grouping;
	}

	@Override
	public Sensor adjusting() {
		return adjusting.sensor();
	}

	@Override
	public void clear() {
		clearSelection();
	}

	@Override
	public void setSelectionMode(int selectionMode) {
		if (getSelectionMode() != selectionMode) {
			//keeps what is still valid, a selection the new mode does not allow narrowed to the highest selected index,
			//as the selection does in single selection mode, notifying changing()
			if (!allowed(selectionMode)) {
				int highest = getMaxSelectionIndex();
				setSelectionInterval(highest, highest);
			}
			//DefaultListSelectionModel narrows the selection to the mode itself, via setSelectionInterval(),
			//changing nothing now that the selection is allowed, so changing() is not notified again
			delegating = true;
			try {
				super.setSelectionMode(selectionMode);
			}
			finally {
				delegating = false;
			}
			singleSelection.set(selectionMode == SINGLE_SELECTION);
		}
	}

	//the methods below are called by a JTable or JList on every click and arrow key, notifying changing() only when the
	//selected indexes are to change, a click on a selected row or moving the lead within the selection being no change

	@Override
	public void addSelectionInterval(int fromIndex, int toIndex) {
		if (addChanges(fromIndex, toIndex)) {
			changing.run();
		}
		//in single selection, and in single interval selection apart from the selection, carried out via setSelectionInterval()
		delegating = true;
		try {
			super.addSelectionInterval(fromIndex, toIndex);
		}
		finally {
			delegating = false;
		}
	}

	@Override
	public void setSelectionInterval(int fromIndex, int toIndex) {
		if (!delegating && setChanges(fromIndex, toIndex)) {
			changing.run();
		}
		super.setSelectionInterval(fromIndex, toIndex);
	}

	@Override
	public void removeSelectionInterval(int fromIndex, int toIndex) {
		if (removeChanges(fromIndex, toIndex)) {
			changing.run();
		}
		super.removeSelectionInterval(fromIndex, toIndex);
	}

	@Override
	public void setLeadSelectionIndex(int leadIndex) {
		//shift+click and shift+arrow extension go through here (JTable.changeSelection with extend=true),
		//changing the anchor-to-lead selection range, so it must fire the changing() veto point too
		if (changes(copy -> copy.setLeadSelectionIndex(leadIndex))) {
			changing.run();
		}
		super.setLeadSelectionIndex(leadIndex);
	}

	@Override
	public void clearSelection() {
		if (!isSelectionEmpty()) {
			changing.run();
		}
		super.clearSelection();
	}

	@Override
	public void setValueIsAdjusting(boolean isAdjusting) {
		boolean wasAdjusting = getValueIsAdjusting();
		endingGroup = wasAdjusting && !isAdjusting;
		try {
			super.setValueIsAdjusting(isAdjusting);
		}
		finally {
			endingGroup = false;
		}
		if (wasAdjusting && !isAdjusting) {
			//DefaultListSelectionModel fires at the end of an adjustment only if an index changed during it, the facades
			//are consulted regardless, the instances the selected indexes refer to may have been replaced meanwhile
			changed.run();
		}
	}

	@Override
	protected void fireValueChanged(int firstIndex, int lastIndex, boolean isAdjusting) {
		super.fireValueChanged(firstIndex, lastIndex, isAdjusting);
		if (!endingGroup) {
			//the summary event ending a group repeats changes delivered as they happened, one notification per change
			adjusting.run();
		}
		if (!isAdjusting) {
			changed.run();
		}
	}

	// Whether the given selection mode allows the current selection
	private boolean allowed(int selectionMode) {
		int min = getMinSelectionIndex();
		int max = getMaxSelectionIndex();
		if (min == max || selectionMode == MULTIPLE_INTERVAL_SELECTION) {
			return true;
		}
		if (selectionMode == SINGLE_SELECTION) {
			return false;
		}
		for (int index = min; index <= max; index++) {
			if (!isSelectedIndex(index)) {
				return false;
			}
		}

		return true;
	}

	// Whether setSelectionInterval() changes the selected indexes, selecting the interval, its second index in single selection
	private boolean setChanges(int fromIndex, int toIndex) {
		if (fromIndex == -1 || toIndex == -1) {
			return false;
		}
		int from = getSelectionMode() == SINGLE_SELECTION ? toIndex : fromIndex;
		int min = Math.min(from, toIndex);
		int max = Math.max(from, toIndex);

		return getMinSelectionIndex() != min || getMaxSelectionIndex() != max || !allSelected(min, max);
	}

	// Whether addSelectionInterval() changes the selected indexes, setting the interval in single selection, and in single
	// interval selection unless it touches the selection, adding it otherwise
	private boolean addChanges(int fromIndex, int toIndex) {
		if (fromIndex == -1 || toIndex == -1) {
			return false;
		}
		int min = Math.min(fromIndex, toIndex);
		int max = Math.max(fromIndex, toIndex);
		if (getSelectionMode() == SINGLE_SELECTION || getSelectionMode() == SINGLE_INTERVAL_SELECTION
						&& (isSelectionEmpty() || max < getMinSelectionIndex() - 1 || min > getMaxSelectionIndex() + 1)) {
			return setChanges(fromIndex, toIndex);
		}

		return !allSelected(min, max);
	}

	// Whether removeSelectionInterval() changes the selected indexes, removing the interval, to the end of the selection in
	// a mode allowing a single interval, where it would split it
	private boolean removeChanges(int fromIndex, int toIndex) {
		if (fromIndex == -1 || toIndex == -1 || isSelectionEmpty()) {
			return false;
		}
		int min = Math.min(fromIndex, toIndex);
		int max = Math.max(fromIndex, toIndex);
		if (getSelectionMode() != MULTIPLE_INTERVAL_SELECTION && min > getMinSelectionIndex() && max < getMaxSelectionIndex()) {
			max = getMaxSelectionIndex();
		}
		int to = Math.min(max, getMaxSelectionIndex());
		for (int index = Math.max(min, getMinSelectionIndex()); index <= to; index++) {
			if (isSelectedIndex(index)) {
				return true;
			}
		}

		return false;
	}

	private boolean allSelected(int min, int max) {
		if (isSelectionEmpty() || min < getMinSelectionIndex() || max > getMaxSelectionIndex()) {
			return false;
		}
		for (int index = min; index <= max; index++) {
			if (!isSelectedIndex(index)) {
				return false;
			}
		}

		return true;
	}

	// Whether the given call changes the selected indexes, tried on a copy, DefaultListSelectionModel deciding the outcome
	// by mode, anchor and lead, for the calls whose outcome depends on the anchor
	private boolean changes(Consumer<DefaultListSelectionModel> call) {
		DefaultListSelectionModel copy = new DefaultListSelectionModel();
		//the mode first, narrowing a selection only when there is one
		copy.setSelectionMode(getSelectionMode());
		int max = getMaxSelectionIndex();
		for (int index = getMinSelectionIndex(); index >= 0 && index <= max; index++) {
			if (isSelectedIndex(index)) {
				int end = index;
				while (end < max && isSelectedIndex(end + 1)) {
					end++;
				}
				copy.addSelectionInterval(index, end);
				index = end;
			}
		}
		copy.setAnchorSelectionIndex(getAnchorSelectionIndex());
		copy.moveLeadSelectionIndex(getLeadSelectionIndex());
		call.accept(copy);

		return !sameSelection(copy);
	}

	private boolean sameSelection(DefaultListSelectionModel other) {
		int min = getMinSelectionIndex();
		int max = getMaxSelectionIndex();
		if (min != other.getMinSelectionIndex() || max != other.getMaxSelectionIndex()) {
			return false;
		}
		for (int index = min; index >= 0 && index <= max; index++) {
			if (isSelectedIndex(index) != other.isSelectedIndex(index)) {
				return false;
			}
		}

		return true;
	}

	private final class DefaultGrouping implements Grouping {

		@Override
		public void set(boolean grouping) {
			setValueIsAdjusting(grouping);
		}

		@Override
		public boolean is() {
			return getValueIsAdjusting();
		}
	}

	/**
	 * The {@link DefaultListSelectionModel} as a {@link IndexStore}. Structural changes made by a JTable or JList,
	 * insertIndexInterval() and removeIndexInterval(), reach {@link #changed()} via fireValueChanged() without
	 * passing {@link #changing()}, they re-index the selection rather than change it, as does a model restoring
	 * the selection via {@link #restore(Collection)}.
	 */
	private final class ListStore implements IndexStore {

		@Override
		public Set<Integer> get() {
			Set<Integer> selected = new TreeSet<>();
			if (!isSelectionEmpty()) {
				for (int index = getMinSelectionIndex(); index <= getMaxSelectionIndex(); index++) {
					if (isSelectedIndex(index)) {
						selected.add(index);
					}
				}
			}

			return unmodifiableSet(selected);
		}

		@Override
		public void set(Collection<Integer> indexes) {
			set(indexes, true);
		}

		@Override
		public void restore(Collection<Integer> indexes) {
			set(indexes, false);
		}

		private void set(Collection<Integer> indexes, boolean notifyChanging) {
			NavigableSet<Integer> target = new TreeSet<>(indexes);
			if (getSelectionMode() == SINGLE_SELECTION && target.size() > 1) {
				//the highest, as the common selection selects, DefaultListSelectionModel selecting each one added in turn
				target = new TreeSet<>(singleton(target.last()));
			}
			Set<Integer> current = get();
			Set<Integer> toRemove = new TreeSet<>(current);
			toRemove.removeAll(target);
			Set<Integer> toAdd = new TreeSet<>(target);
			toAdd.removeAll(current);
			if (toRemove.isEmpty() && toAdd.isEmpty()) {
				return;
			}
			if (notifyChanging) {
				changing.run();
			}
			//save/restore so a caller already grouping (adjusting == true) is not terminated early
			boolean wasAdjusting = getValueIsAdjusting();
			setValueIsAdjusting(true);
			for (Integer index : toRemove) {
				DefaultListSelection.super.removeSelectionInterval(index, index);
			}
			delegating = true;
			try {
				for (Integer index : toAdd) {
					DefaultListSelection.super.addSelectionInterval(index, index);
				}
			}
			finally {
				delegating = false;
			}
			setValueIsAdjusting(wasAdjusting);
		}

		@Override
		public int size() {
			return DefaultListSelection.this.getSelectedItemsCount();
		}

		@Override
		public boolean contains(int index) {
			return isSelectedIndex(index);
		}

		@Override
		public State singleSelection() {
			return singleSelection;
		}

		@Override
		public Grouping grouping() {
			return grouping;
		}

		@Override
		public Sensor changing() {
			return changing.sensor();
		}

		@Override
		public Sensor changed() {
			return changed.sensor();
		}

		@Override
		public Sensor adjusting() {
			return adjusting.sensor();
		}
	}
}
