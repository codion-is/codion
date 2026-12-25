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
package is.codion.swing.common.model.component.tree;

import is.codion.common.model.component.tree.AbstractFilterTreeModelBuilder.SelectionContext;
import is.codion.common.model.component.tree.FilterTreeModel.VisibleNodes;
import is.codion.common.model.component.tree.NodePath;
import is.codion.common.model.component.tree.TreeSelection;
import is.codion.common.model.selection.MultiSelection;
import is.codion.common.reactive.event.Event;
import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;

import org.jspecify.annotations.Nullable;

import javax.swing.event.TreeSelectionEvent;
import javax.swing.tree.DefaultTreeSelectionModel;
import javax.swing.tree.TreePath;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

import static is.codion.common.model.selection.MultiSelection.multiSelection;
import static is.codion.swing.common.model.component.tree.DefaultSwingFilterTreeModel.createTreePath;
import static java.util.Arrays.asList;
import static java.util.Collections.emptySet;
import static java.util.Collections.unmodifiableSet;

/**
 * <p>A {@link DefaultTreeSelectionModel} serving as the {@link IndexStore} of a common {@link MultiSelection} of
 * paths, the indexes being the rows of the visible nodes of the model, forwarding to the {@link TreeSelection} the
 * model bases on it, see {@link SelectionContext#treeSelection(MultiSelection)}.
 * <p>The selected paths are the canonical state, as in any {@link DefaultTreeSelectionModel}, the rows derived from
 * them via {@link VisibleNodes#indexOf(Object)}, not via the {@link javax.swing.tree.RowMapper} of a {@code JTree},
 * so the selection is correct whether a {@code JTree} is attached or not.
 */
final class DefaultTreeSelection<T> extends DefaultTreeSelectionModel implements FilterTreeSelection<T> {

	private final Event changing = Event.event();
	private final Event changed = Event.event();
	private final Event adjusting = Event.event();
	private final State singleSelection = State.state(false);
	private final DefaultGrouping grouping = new DefaultGrouping();
	private final VisibleNodes<T> visible;
	private final TreeSelection<T> selection;

	//true while the model notifies its listeners of structural changes, during which a JTree removes
	//the selected paths below the nodes changed, re-indexing rather than changing the selection
	private boolean structural = false;
	//true while a change, for which changing() has been notified, is being made
	private boolean changingNotified = false;

	DefaultTreeSelection(SelectionContext<T> context) {
		this.visible = context.visible();
		this.selection = context.treeSelection(multiSelection(visible, new TreeStore()));
		singleSelection.addConsumer(singleSelectionMode ->
						setSelectionMode(singleSelectionMode ? SINGLE_TREE_SELECTION : DISCONTIGUOUS_TREE_SELECTION));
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
	public Value<T> item() {
		return selection.item();
	}

	@Override
	public Items<T> items() {
		return selection.items();
	}

	@Override
	public Value<NodePath<T>> path() {
		return selection.path();
	}

	@Override
	public Items<NodePath<T>> paths() {
		return selection.paths();
	}

	@Override
	public Pending<T> pending() {
		return selection.pending();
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
			//keeps what is still valid, switching to single selection narrowing the selection to its highest row, as the
			//selection does in single selection mode, notifying changing(), the tree model handling contiguous selection
			if (selectionMode == SINGLE_TREE_SELECTION && getSelectionCount() > 1) {
				setSelectionPath(highestPath());
			}
			super.setSelectionMode(selectionMode);
			singleSelection.set(selectionMode == SINGLE_TREE_SELECTION);
		}
	}

	//the methods below are called by a JTree on every click and arrow key, notifying changing() only when the selected
	//paths are to change, a click on a selected node being no change

	@Override
	public void setSelectionPaths(TreePath @Nullable [] paths) {
		boolean notified = notifyChanging(setChanges(paths));
		try {
			super.setSelectionPaths(paths);
		}
		finally {
			changingNotified(notified);
		}
	}

	@Override
	public void addSelectionPaths(TreePath @Nullable [] paths) {
		boolean notified = notifyChanging(addChanges(paths));
		try {
			super.addSelectionPaths(paths);
		}
		finally {
			changingNotified(notified);
		}
	}

	@Override
	public void removeSelectionPaths(TreePath @Nullable [] paths) {
		boolean notified = notifyChanging(removeChanges(paths));
		try {
			super.removeSelectionPaths(paths);
		}
		finally {
			changingNotified(notified);
		}
	}

	@Override
	public void clearSelection() {
		boolean notified = notifyChanging(!isSelectionEmpty());
		try {
			super.clearSelection();
		}
		finally {
			changingNotified(notified);
		}
	}

	@Override
	protected void fireValueChanged(TreeSelectionEvent event) {
		//the change has been made, one made by a listener in response is a change of its own
		changingNotified = false;
		super.fireValueChanged(event);
		adjusting.run();
		if (!grouping.grouping) {
			changed.run();
		}
	}

	/**
	 * @param structural true while the model notifies its listeners of structural changes
	 * @return the previous value
	 */
	boolean structural(boolean structural) {
		boolean previous = this.structural;
		this.structural = structural;

		return previous;
	}

	// The selected path at the highest visible row, the lead selection path when none is visible
	private @Nullable TreePath highestPath() {
		TreePath highest = null;
		int highestRow = -1;
		TreePath[] paths = getSelectionPaths();
		if (paths != null) {
			for (TreePath path : paths) {
				int row = visible.indexOf((NodePath<T>) path.getLastPathComponent());
				if (row > highestRow) {
					highestRow = row;
					highest = path;
				}
			}
		}

		return highest == null ? getLeadSelectionPath() : highest;
	}

	/**
	 * Notifies {@link #changing()}, unless the change is structural or part of one already notified,
	 * {@link DefaultTreeSelectionModel} implementing some of its methods in terms of others overridden here,
	 * adding a path in single selection mode sets it for example.
	 * @return true if this call is the one to end the change, see {@link #changingNotified(boolean)}
	 */
	private boolean notifyChanging(boolean changes) {
		if (changingNotified || !changes) {
			return false;
		}
		if (!structural) {
			changing.run();
		}
		changingNotified = true;

		return true;
	}

	// Whether setSelectionPaths() changes the selected paths, selecting the first path given in single selection, and in
	// contiguous selection in case the paths are not contiguous, as DefaultTreeSelectionModel does
	private boolean setChanges(TreePath @Nullable [] paths) {
		Set<TreePath> selected = new HashSet<>();
		if (paths != null && paths.length > 0) {
			if (getSelectionMode() == SINGLE_TREE_SELECTION && paths.length > 1
							|| getSelectionMode() == CONTIGUOUS_TREE_SELECTION && !arePathsContiguous(paths)) {
				paths = new TreePath[] {paths[0]};
			}
			for (TreePath path : paths) {
				if (path != null) {
					selected.add(path);
				}
			}
		}
		TreePath[] current = getSelectionPaths();

		return !selected.equals(current == null ? emptySet() : new HashSet<>(asList(current)));
	}

	// Whether addSelectionPaths() changes the selected paths, setting them in single selection, and in contiguous selection
	// in case they can not be added, adding them otherwise, as DefaultTreeSelectionModel does
	private boolean addChanges(TreePath @Nullable [] paths) {
		if (paths == null || paths.length == 0) {
			return false;
		}
		if (getSelectionMode() == SINGLE_TREE_SELECTION || getSelectionMode() == CONTIGUOUS_TREE_SELECTION && !canPathsBeAdded(paths)) {
			return setChanges(paths);
		}
		for (TreePath path : paths) {
			if (path != null && !isPathSelected(path)) {
				return true;
			}
		}

		return false;
	}

	// Whether removeSelectionPaths() changes the selected paths, clearing the selection in case they can not be removed,
	// removing them otherwise, as DefaultTreeSelectionModel does
	private boolean removeChanges(TreePath @Nullable [] paths) {
		if (paths == null || paths.length == 0 || isSelectionEmpty()) {
			return false;
		}
		if (!canPathsBeRemoved(paths)) {
			return true;
		}
		for (TreePath path : paths) {
			if (path != null && isPathSelected(path)) {
				return true;
			}
		}

		return false;
	}

	private void changingNotified(boolean notified) {
		if (notified) {
			changingNotified = false;
		}
	}

	private final class DefaultGrouping implements Grouping {

		private boolean grouping = false;

		@Override
		public void set(boolean grouping) {
			boolean ended = this.grouping && !grouping;
			this.grouping = grouping;
			if (ended) {
				//the facades are consulted regardless of whether the paths changed during the group,
				//the instances the selected rows refer to may have been replaced meanwhile
				changed.run();
			}
		}

		@Override
		public boolean is() {
			return grouping;
		}
	}

	/**
	 * The selected paths as an {@link IndexStore}, the rows of the visible nodes.
	 */
	private final class TreeStore implements IndexStore {

		@Override
		public Set<Integer> get() {
			Set<Integer> rows = new TreeSet<>();
			TreePath[] paths = getSelectionPaths();
			if (paths != null) {
				for (TreePath path : paths) {
					int row = visible.indexOf((NodePath<T>) path.getLastPathComponent());
					if (row >= 0) {
						rows.add(row);
					}
				}
			}

			return unmodifiableSet(rows);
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
			TreeSet<Integer> rows = new TreeSet<>(indexes);
			if (singleSelection.is() && rows.size() > 1) {
				Integer keep = rows.last();
				rows.clear();
				rows.add(keep);
			}
			boolean rowsChanged = !rows.equals(get());
			if (!rowsChanged && rows.size() == getSelectionCount()) {
				return;
			}
			TreePath[] paths = new TreePath[rows.size()];
			int index = 0;
			for (Integer row : rows) {
				paths[index++] = createTreePath(visible.get(row));
			}
			//the selection does not change when the rows are unchanged, only the paths without a row being dropped,
			//the paths of nodes removed or excluded with no JTree attached to remove them
			if (notifyChanging && rowsChanged) {
				changing.run();
			}
			if (paths.length == 0) {
				DefaultTreeSelection.super.clearSelection();
			}
			else {
				DefaultTreeSelection.super.setSelectionPaths(paths);
			}
		}

		@Override
		public int size() {
			return get().size();
		}

		@Override
		public boolean contains(int index) {
			return index >= 0 && index < visible.size() && isPathSelected(createTreePath(visible.get(index)));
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
