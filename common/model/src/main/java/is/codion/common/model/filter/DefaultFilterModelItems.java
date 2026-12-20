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
package is.codion.common.model.filter;

import is.codion.common.model.filter.FilterModel.ExcludedItems;
import is.codion.common.model.filter.FilterModel.IncludePredicate;
import is.codion.common.model.filter.FilterModel.IncludedItems;
import is.codion.common.model.filter.FilterModel.IncludedItems.ItemsListener;
import is.codion.common.model.filter.FilterModel.ItemSource;
import is.codion.common.model.filter.FilterModel.Items;
import is.codion.common.model.filter.FilterModel.Refresher;
import is.codion.common.model.filter.FilterModel.Sort;
import is.codion.common.model.selection.MultiSelection;
import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.signal.Signal;
import is.codion.common.reactive.value.AbstractValue;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import static is.codion.common.reactive.value.Value.Notify.SET;
import static is.codion.common.utilities.Nulls.rejectNulls;
import static java.lang.Boolean.TRUE;
import static java.util.Collections.*;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toList;

final class DefaultFilterModelItems<R> implements Items<R> {

	private final Lock lock = new Lock() {};

	private final Predicate<? super R> validator;
	//every item, in the order the items were set, added and inserted, which filtering and sorting leave as is,
	//the included ones also held by the included items, sorted when sorting is enabled, otherwise in this order
	private final List<Entry<R>> entries = new ArrayList<>();
	private final DefaultIncludedItems included;
	private final DefaultExcludedItems excluded;
	private final Collection<ItemsListener> listeners;

	private final MultiSelection<R> selection;
	private final Sort<R> sort;
	private final Comparator<Entry<R>> entrySort;
	private final Refresher<R> refresher;

	//true while a mutation is grouping its notifications, see preserveSelection(). Like the selection's
	//adjusting bracket this assumes mutations happen on a single thread, the UI thread where refresh results
	//are delivered - the lock protects readers, not concurrent mutators: a second mutator running concurrently
	//would inherit this flag, restore it in its own finally and skip the flush, losing its notifications
	private boolean grouping = false;

	private DefaultFilterModelItems(DefaultBuilder<R> builder) {
		this.sort = builder.sort;
		this.entrySort = (entry, other) -> {
			int comparison = sort.compare(entry.item, other.item);

			return comparison == 0 ? Integer.compare(entry.rank, other.rank) : comparison;
		};
		this.validator = builder.validator;
		this.included = new DefaultIncludedItems(builder.included);
		this.excluded = new DefaultExcludedItems();
		this.selection = builder.selection.apply(included);
		this.listeners = new ArrayList<>(builder.listeners);
		//the refresher feeds these items, hence built here rather than handed in
		this.refresher = Refresher.<R>builder()
						.source(builder.source)
						.onResult(this::set)
						.onException(builder.onRefreshException)
						.build();
		this.included.predicate.addListener(DefaultFilterModelItems.this::filter);
		this.sort.observer().addListener(this::sortChanged);
	}

	@Override
	public Refresher<R> refresher() {
		return refresher;
	}

	@Override
	public Sort<R> sort() {
		return sort;
	}

	@Override
	public void refresh() {
		refresher.refresh();
	}

	@Override
	public void refresh(Consumer<Collection<R>> onResult) {
		refresher.refresh(requireNonNull(onResult));
	}

	@Override
	public Collection<R> get() {
		synchronized (lock) {
			return unmodifiableList(items(entries));
		}
	}

	@Override
	public void set(Collection<? extends R> items) {
		//before the current items are cleared, an invalid item leaving them as they were
		validate(items);
		preserveSelection(() -> {
			synchronized (lock) {
				clearInternal();
				// a replacement, not an addition: these items are the model's new contents, which included().changed() reports.
				// Reporting them as added as well would have a listener acting on additions treat every refresh as one.
				addInternal(0, items, false);
			}

			return null;
		});
	}

	@Override
	public void add(Collection<? extends R> items) {
		if (requireNonNull(items).isEmpty()) {
			return;
		}
		validate(items);
		//appending moves no selected index, but the notifications are delivered once, after the sort
		preserveSelection(() -> {
			synchronized (lock) {
				return addInternal(included.entries.size(), items);
			}
		});
	}

	@Override
	public void remove(R item) {
		requireNonNull(item);
		removeIf(item::equals);
	}

	@Override
	public void remove(Collection<? extends R> items) {
		rejectNulls(items);
		Set<R> toRemove = new HashSet<>(items);
		if (!toRemove.isEmpty()) {
			removeIf(toRemove::contains);
		}
	}

	@Override
	public void remove(Predicate<? super R> predicate) {
		removeIf(requireNonNull(predicate));
	}

	@Override
	public void replace(R item, R replacement) {
		replace(singletonMap(requireNonNull(item), requireNonNull(replacement)));
	}

	@Override
	public void replace(Map<? extends R, ? extends R> replacements) {
		if (requireNonNull(replacements).isEmpty()) {
			return;
		}
		Map<R, R> items = unmodifiableMap(replacements);
		// Note: Similar logic exists in DefaultFilterComboBoxModel.
		// Both implementations handle item replacement with filtering but have different collection types
		// and threading requirements, making extraction to a common utility non-trivial.
		items.values().forEach(this::validate);
		//a selected item being replaced stays selected as its replacement, a replacement no longer included is dropped
		preserveSelection(() -> {
			synchronized (lock) {
				//every equal occurrence, the entries replaced identified by identity, not overriding equals()
				Set<Entry<R>> replaced = new HashSet<>();
				//the excluded items first, a replacement now included taking its place in the order among the included ones
				int includedBefore = 0;
				for (Entry<R> entry : entries) {
					if (entry.included) {
						includedBefore++;
					}
					else if (items.containsKey(entry.item)) {
						entry.item = items.get(entry.item);
						replaced.add(entry);
						if (included.predicate.test(entry.item)) {
							entry.included = true;
							//unsorted, the included items are in the order of the entries, and sorted just below otherwise
							int index = sort.sorted() ? included.entries.size() : includedBefore;
							included.entries.add(index, entry);
							notifyInserted(index, index);
							includedBefore++;
						}
					}
				}
				ListIterator<Entry<R>> iterator = included.entries.listIterator();
				while (iterator.hasNext()) {
					Entry<R> entry = iterator.next();
					R replacement = replaced.contains(entry) ? null : items.get(entry.item);
					if (replacement != null) {
						int index = iterator.previousIndex();
						entry.item = replacement;
						if (included.predicate.test(replacement)) {
							notifyUpdated(index, index);
						}
						else {
							//the replacement no longer passes the include predicate, move it to excluded.
							//notify per-item as we go: previousIndex() tracks the live shrinking list, so
							//each deleted(index, index) is valid at fire time (as in remove(Collection))
							iterator.remove();
							entry.included = false;
							notifyDeleted(index, index);
						}
					}
				}
				excluded.notifyChanges();
				included.notifyChanges();
				included.sort();
			}

			return null;
		}, selectedItems -> selectedItems.stream()
						.map(selectedItem -> items.getOrDefault(selectedItem, selectedItem))
						.collect(toList()));
	}

	// Removes the items passing the predicate, every equal occurrence, adjacent included ones reported as one deletion,
	// a JList measuring all its cells for each
	private void removeIf(Predicate<? super R> predicate) {
		preserveSelection(() -> {
			synchronized (lock) {
				int excludedSize = excluded.size();
				//entries are identified by identity, not overriding equals()
				Set<Entry<R>> removed = new HashSet<>();
				ListIterator<Entry<R>> iterator = included.entries.listIterator(included.entries.size());
				int firstIndex = -1;
				int lastIndex = -1;
				while (iterator.hasPrevious()) {
					int index = iterator.previousIndex();
					Entry<R> entry = iterator.previous();
					if (predicate.test(entry.item)) {
						if (removed.isEmpty()) {
							lastIndex = index;
						}
						else if (index != firstIndex - 1) {
							notifyDeleted(firstIndex, lastIndex);
							lastIndex = index;
						}
						firstIndex = index;
						iterator.remove();
						removed.add(entry);
					}
				}
				if (!removed.isEmpty()) {
					notifyDeleted(firstIndex, lastIndex);
				}
				entries.removeIf(entry -> removed.contains(entry) || (!entry.included && predicate.test(entry.item)));
				if (!removed.isEmpty()) {
					included.notifyChanges();
				}
				if (excluded.size() != excludedSize) {
					excluded.notifyChanges();
				}
			}

			return null;
		});
	}

	@Override
	public void add(R item) {
		validate(item);
		//appending moves no selected index, but the notifications are delivered once, after the sort
		preserveSelection(() -> {
			synchronized (lock) {
				return addInternal(included.entries.size(), singleton(item));
			}
		});
	}

	@Override
	public IncludedItems<R> included() {
		return included;
	}

	@Override
	public ExcludedItems<R> excluded() {
		return excluded;
	}

	@Override
	public boolean contains(R item) {
		requireNonNull(item);
		synchronized (lock) {
			for (Entry<R> entry : entries) {
				if (entry.item.equals(item)) {
					return true;
				}
			}

			return false;
		}
	}

	@Override
	public int size() {
		synchronized (lock) {
			return entries.size();
		}
	}

	@Override
	public void filter() {
		preserveSelection(() -> {
			synchronized (lock) {
				//rebuilt from the entries, so that items included again take their place in the order
				int previousSize = included.entries.size();
				included.entries.clear();
				for (Entry<R> entry : entries) {
					entry.included = included.predicate.test(entry.item);
					if (entry.included) {
						included.entries.add(entry);
					}
				}
				if (sort.sorted()) {
					sortEntries(included.entries);
				}
				//the rows removed or added at the end, then the rows updated, rather than a change of all the rows, which
				//a JTable answers by clearing the selection, ending the group preserveSelection() restores it in
				int size = included.entries.size();
				if (size < previousSize) {
					notifyDeleted(size, previousSize - 1);
				}
				else if (size > previousSize) {
					notifyInserted(previousSize, size - 1);
				}
				if (Math.min(size, previousSize) > 0) {
					notifyUpdated(0, Math.min(size, previousSize) - 1);
				}
				included.notifyChanges();
				excluded.notifyChanges();
			}

			return null;
		});
	}

	@Override
	public void clear() {
		//the selection restored to nothing, a selection without a view removing the indexes deleted holding them otherwise
		preserveSelection(() -> {
			synchronized (lock) {
				clearInternal();
			}

			return null;
		});
	}

	private void clearInternal() {
		int includedSize = included.entries.size();
		int excludedSize = excluded.size();
		entries.clear();
		included.entries.clear();
		if (includedSize > 0) {
			notifyDeleted(0, includedSize - 1);
			included.notifyChanges();
		}
		if (excludedSize > 0) {
			excluded.notifyChanges();
		}
	}

	/**
	 * Runs the given mutation, preserving the selection by item.
	 * <p>Inserting or removing items shifts the indexes of the items at and after the mutation point, but not the
	 * selected indexes, leaving the selection pointing at the wrong items. Restoring the selection by item is
	 * idempotent with respect to any view which shifts the indexes on its own, such as a {@code JTable}, and
	 * items which were removed are dropped from the selection since they no longer have an index.
	 * <p>The item notifications are grouped along with the selection ones and delivered once the selection has
	 * been restored, since a listener reading the selection while responding to one would otherwise see the
	 * momentarily empty selection the mutation leaves behind, a state the model is never actually in at rest.
	 * @param mutation the mutation to perform
	 * @return the mutation result
	 */
	private <T> @Nullable T preserveSelection(Supplier<@Nullable T> mutation) {
		return preserveSelection(mutation, UnaryOperator.identity());
	}

	/**
	 * @param mutation the mutation to perform
	 * @param replacements maps the selected items to the ones to restore, for a mutation replacing items
	 * @return the mutation result
	 * @see #preserveSelection(Supplier)
	 */
	private <T> @Nullable T preserveSelection(Supplier<@Nullable T> mutation, UnaryOperator<List<R>> replacements) {
		List<R> selectedItems = selection.items().get();
		//save and restore, a caller already grouping must not have its group terminated here
		boolean selectionGrouping = selection.grouping().is();
		boolean wasGrouping = grouping;
		selection.grouping().set(true);
		grouping = true;
		try {
			T result = mutation.get();
			selection.items().restore(replacements.apply(selectedItems));

			return result;
		}
		finally {
			grouping = wasGrouping;
			try {
				selection.grouping().set(selectionGrouping);
			}
			finally {
				//the mutation has been made, whether or not a selection listener threw ending the group, vetoing
				//the selection change following it for example, in which case it must still be notified
				if (!grouping) {
					included.notifyPending();
					excluded.notifyPending();
				}
			}
		}
	}

	/**
	 * Sorts the given included entries, entries equal by the sort in the order of the items, whatever their order before,
	 * which is sorted as it is, a single item added to sorted ones not sorting them all over.
	 * @param includedEntries the included entries to sort
	 */
	private void sortEntries(List<Entry<R>> includedEntries) {
		int rank = 0;
		for (Entry<R> entry : entries) {
			entry.rank = rank++;
		}
		includedEntries.sort(entrySort);
	}

	private void sortChanged() {
		if (sort.sorted()) {
			included.sort();
		}
		else {
			included.unsort();
		}
	}

	private boolean addInternal(int index, Collection<? extends R> items) {
		return addInternal(index, items, true);
	}

	// the items validated by the caller, before anything is changed
	private boolean addInternal(int index, Collection<? extends R> items, boolean notifyAdded) {
		List<Entry<R>> addedEntries = new ArrayList<>(items.size());
		List<Entry<R>> includedEntries = new ArrayList<>(items.size());
		for (R item : items) {
			Entry<R> entry = new Entry<>(item, included.predicate.test(item));
			addedEntries.add(entry);
			if (entry.included) {
				includedEntries.add(entry);
			}
		}
		//in the order of the entries, before the one at the given index, at the end when appending
		int position = index >= 0 && index < included.entries.size() ? entries.indexOf(included.entries.get(index)) : entries.size();
		if (!includedEntries.isEmpty()) {
			//before the entries are touched, an invalid index leaving the items as they were
			included.entries.addAll(index, includedEntries);
		}
		entries.addAll(position, addedEntries);
		if (!includedEntries.isEmpty()) {
			notifyInserted(index, index + includedEntries.size() - 1);
			included.notifyChanges();
			included.sort();
			if (notifyAdded) {
				included.notifyAdded(items(includedEntries));
			}
		}
		if (includedEntries.size() < addedEntries.size()) {
			excluded.notifyChanges();
		}

		return !includedEntries.isEmpty();
	}

	private void notifyInserted(int firstIndex, int lastIndex) {
		listeners.forEach(itemsListener -> itemsListener.inserted(firstIndex, lastIndex));
	}

	private void notifyUpdated(int firstIndex, int lastIndex) {
		listeners.forEach(itemsListener -> itemsListener.updated(firstIndex, lastIndex));
	}

	private void notifyDeleted(int firstIndex, int lastIndex) {
		listeners.forEach(itemsListener -> itemsListener.deleted(firstIndex, lastIndex));
	}

	private void validate(Collection<? extends R> items) {
		for (R item : requireNonNull(items)) {
			validate(item);
		}
	}

	private void validate(R item) {
		if (!validator.test(requireNonNull(item))) {
			throw new IllegalArgumentException("Invalid item: " + item);
		}
	}

	private static <R> List<R> items(List<Entry<R>> entries) {
		List<R> items = new ArrayList<>(entries.size());
		for (Entry<R> entry : entries) {
			items.add(entry.item);
		}

		return items;
	}

	private final class DefaultIncludedItems implements IncludedItems<R> {

		private final List<Entry<R>> entries = new ArrayList<>();
		private final IncludePredicate<R> predicate;
		private final Signal<List<R>> changed = Signal.signal();
		private final Signal<Collection<R>> added = Signal.signal();

		private boolean pendingChanges = false;
		private @Nullable Collection<R> pendingAdded;

		private DefaultIncludedItems(IncludePredicate<R> predicate) {
			this.predicate = predicate;
		}

		@Override
		public IncludePredicate<R> predicate() {
			return predicate;
		}

		@Override
		public List<R> get() {
			synchronized (lock) {
				return unmodifiableList(items(entries));
			}
		}

		@Override
		public Observer<List<R>> observer() {
			return changed.observer();
		}

		@Override
		public Observer<Collection<R>> added() {
			return added.observer();
		}

		@Override
		public MultiSelection<R> selection() {
			return selection;
		}

		@Override
		public boolean contains(R item) {
			return indexOf(item) >= 0;
		}

		@Override
		public int indexOf(R item) {
			requireNonNull(item);
			synchronized (lock) {
				for (int i = 0; i < entries.size(); i++) {
					if (entries.get(i).item.equals(item)) {
						return i;
					}
				}

				return -1;
			}
		}

		@Override
		public R get(int index) {
			synchronized (lock) {
				return entries.get(index).item;
			}
		}

		@Override
		public boolean add(int index, Collection<? extends R> items) {
			validate(items);
			return TRUE.equals(preserveSelection(() -> {
				synchronized (lock) {
					return addInternal(index, items);
				}
			}));
		}

		@Override
		public boolean add(int index, R item) {
			validate(item);
			return TRUE.equals(preserveSelection(() -> {
				synchronized (lock) {
					return addInternal(index, singleton(item));
				}
			}));
		}

		@Override
		public boolean set(int index, R item) {
			validate(item);
			get(index);//out of bounds before anything changes
			//the selected item at the index restored as its replacement, by its position among the selected items, equal
			//items or the same instance elsewhere told apart that way
			int position = selection.indexes().get().indexOf(index);

			return TRUE.equals(preserveSelection(() -> {
				synchronized (lock) {
					return setInternal(index, item);
				}
			}, selectedItems -> {
				if (position < 0) {
					return selectedItems;
				}
				List<R> replaced = new ArrayList<>(selectedItems);
				replaced.set(position, item);

				return replaced;
			}));
		}

		@Override
		public R remove(int index) {
			return preserveSelection(() -> {
				synchronized (lock) {
					Entry<R> removed = entries.remove(index);
					DefaultFilterModelItems.this.entries.remove(removed);
					notifyDeleted(index, index);
					notifyChanges();

					return removed.item;
				}
			});
		}

		@Override
		public List<R> remove(int fromIndex, int toIndex) {
			return preserveSelection(() -> {
				synchronized (lock) {
					List<Entry<R>> subList = entries.subList(fromIndex, toIndex);
					List<Entry<R>> removedEntries = new ArrayList<>(subList);
					subList.clear();
					Set<Entry<R>> removed = new HashSet<>(removedEntries);
					DefaultFilterModelItems.this.entries.removeIf(removed::contains);
					if (toIndex > fromIndex) {
						//toIndex is exclusive, the ItemsListener range is inclusive
						notifyDeleted(fromIndex, toIndex - 1);
					}
					notifyChanges();

					return unmodifiableList(items(removedEntries));
				}
			});
		}

		@Override
		public int size() {
			synchronized (lock) {
				return entries.size();
			}
		}

		@Override
		public void sort() {
			if (sort.sorted()) {
				preserveSelection(() -> {
					synchronized (lock) {
						sortEntries(entries);
						notifyReordered();
					}

					return null;
				});
			}
		}

		/**
		 * Restores the order of the entries, once sorting is no longer enabled.
		 */
		private void unsort() {
			preserveSelection(() -> {
				synchronized (lock) {
					List<Entry<R>> unsorted = new ArrayList<>(entries.size());
					for (Entry<R> entry : DefaultFilterModelItems.this.entries) {
						if (entry.included) {
							unsorted.add(entry);
						}
					}
					if (!unsorted.equals(entries)) {
						entries.clear();
						entries.addAll(unsorted);
						notifyReordered();
					}
				}

				return null;
			});
		}

		private void notifyReordered() {
			if (!entries.isEmpty()) {
				notifyUpdated(0, entries.size() - 1);
			}
			notifyChanges();
		}

		private void notifyAdded(Collection<R> addedItems) {
			if (grouping) {
				if (pendingAdded == null) {
					pendingAdded = new ArrayList<>();
				}
				pendingAdded.addAll(addedItems);
			}
			else {
				added.accept(addedItems);
			}
		}

		private void notifyChanges() {
			if (grouping) {
				pendingChanges = true;
			}
			else {
				changed.accept(get());
			}
		}

		private void notifyPending() {
			if (pendingChanges) {
				pendingChanges = false;
				changed.accept(get());
			}
			if (pendingAdded != null) {
				Collection<R> addedItems = pendingAdded;
				pendingAdded = null;
				added.accept(addedItems);
			}
		}

		private boolean setInternal(int index, R item) {
			Entry<R> entry = entries.get(index);
			entry.item = item;
			if (predicate.test(item)) {
				notifyUpdated(index, index);
				notifyChanges();
				sort();

				return true;
			}
			entries.remove(index);
			entry.included = false;
			notifyDeleted(index, index);
			notifyChanges();
			excluded.notifyChanges();

			return false;
		}
	}

	private final class DefaultExcludedItems implements ExcludedItems<R> {

		private final Signal<Collection<R>> changed = Signal.signal();

		private boolean pendingChanges = false;

		@Override
		public Collection<R> get() {
			synchronized (lock) {
				List<R> items = new ArrayList<>(size());
				for (Entry<R> entry : entries) {
					if (!entry.included) {
						items.add(entry.item);
					}
				}

				return unmodifiableList(items);
			}
		}

		@Override
		public boolean contains(R item) {
			requireNonNull(item);
			synchronized (lock) {
				return entry(item) != null;
			}
		}

		@Override
		public int size() {
			synchronized (lock) {
				return entries.size() - included.entries.size();
			}
		}

		@Override
		public Observer<Collection<R>> observer() {
			return changed.observer();
		}

		/**
		 * @param item the item
		 * @return the first excluded entry holding the given item, null if none is found
		 */
		private @Nullable Entry<R> entry(R item) {
			for (Entry<R> entry : entries) {
				if (!entry.included && entry.item.equals(item)) {
					return entry;
				}
			}

			return null;
		}

		private void notifyChanges() {
			if (grouping) {
				pendingChanges = true;
			}
			else {
				changed.accept(get());
			}
		}

		private void notifyPending() {
			if (pendingChanges) {
				pendingChanges = false;
				changed.accept(get());
			}
		}
	}

	/**
	 * An item along with whether it is included, identified by identity, since equal items are distinct items.
	 * @param <R> the item type
	 */
	private static final class Entry<R> {

		private R item;
		private boolean included;
		//the position in the order of the items, as of the last sort, breaking ties
		private int rank;

		private Entry(R item, boolean included) {
			this.item = item;
			this.included = included;
		}
	}

	private static final class DefaultSelectionStep implements Builder.SelectionStep {

		@Override
		public <T> Builder.SortStep<T> selection(Function<IncludedItems<T>, MultiSelection<T>> selection) {
			return new DefaultSortStep<>(requireNonNull(selection));
		}
	}

	private static final class DefaultSortStep<T> implements Builder.SortStep<T> {

		private final Function<IncludedItems<T>, MultiSelection<T>> selectionFunction;

		private DefaultSortStep(Function<IncludedItems<T>, MultiSelection<T>> selection) {
			this.selectionFunction = selection;
		}

		@Override
		public Builder<T> sort(Sort<T> sort) {
			return new DefaultBuilder<>(selectionFunction, requireNonNull(sort));
		}
	}

	static final class DefaultBuilder<T> implements Builder<T> {

		static final Builder.SelectionStep SELECTION = new DefaultSelectionStep();

		private final Function<IncludedItems<T>, MultiSelection<T>> selection;
		private final Collection<ItemsListener> listeners = new ArrayList<>(1);
		private final Sort<T> sort;

		private @Nullable ItemSource<T> source;
		private @Nullable Consumer<Exception> onRefreshException;
		private IncludePredicate<T> included = new DefaultIncludePredicate<>();
		private Predicate<? super T> validator = new ValidPredicate<>();

		private DefaultBuilder(Function<IncludedItems<T>, MultiSelection<T>> selection, Sort<T> sort) {
			this.selection = requireNonNull(selection);
			this.sort = requireNonNull(sort);
		}

		@Override
		public Builder<T> items(Supplier<Collection<T>> items) {
			requireNonNull(items);
			//nothing to prepare, the supplier is the fetch
			return source(() -> items);
		}

		@Override
		public Builder<T> source(ItemSource<T> source) {
			this.source = requireNonNull(source);
			return this;
		}

		@Override
		public Builder<T> onRefreshException(Consumer<Exception> onRefreshException) {
			this.onRefreshException = requireNonNull(onRefreshException);
			return this;
		}

		@Override
		public Builder<T> validator(Predicate<? super T> validator) {
			this.validator = requireNonNull(validator);
			return this;
		}

		@Override
		public Builder<T> included(IncludePredicate<T> included) {
			this.included = requireNonNull(included);
			return this;
		}

		@Override
		public Builder<T> listener(ItemsListener itemsListener) {
			listeners.add(requireNonNull(itemsListener));
			return this;
		}

		@Override
		public Items<T> build() {
			return new DefaultFilterModelItems<>(this);
		}
	}

	private static final class ValidPredicate<R> implements Predicate<R> {

		@Override
		public boolean test(R item) {
			return true;
		}
	}

	private static final class DefaultIncludePredicate<R>
					extends AbstractValue<Predicate<R>> implements IncludePredicate<R> {

		private @Nullable Predicate<R> predicate;

		private DefaultIncludePredicate() {
			super(SET);
		}

		@Override
		protected @Nullable Predicate<R> getValue() {
			return predicate;
		}

		@Override
		protected void setValue(@Nullable Predicate<R> predicate) {
			this.predicate = predicate;
		}
	}

	private interface Lock {}
}
