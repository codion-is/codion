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
 * Copyright (c) 2008 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.model.component.combobox;

import is.codion.common.model.selection.SingleSelection;
import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.signal.Signal;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.AbstractValue;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.item.Item;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static is.codion.common.reactive.value.Value.Notify.SET;
import static is.codion.common.utilities.Nulls.rejectNulls;
import static java.util.Collections.*;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toList;

final class DefaultFilterComboBoxModel<T> implements FilterComboBoxModel<T> {

	static final Function<Object, ?> DEFAULT_SELECTED_ITEM_TRANSLATOR = new DefaultSelectedItemTranslator<>();
	static final Comparator<?> NULL_COMPARATOR = new NullComparator<>();

	private final DefaultComboBoxSelection selection;
	private final DefaultComboBoxItems modelItems;

	DefaultFilterComboBoxModel(AbstractFilterComboBoxModelBuilder<T, ?> builder) {
		selection = new DefaultComboBoxSelection(builder.translator);
		builder.onSelectedItem.forEach(selection.item()::addConsumer);
		modelItems = new DefaultComboBoxItems(builder, new DefaultComboBoxSort<>(builder.comparator));
		selection.item().set(builder.selectedItem);
	}

	@Override
	public ComboBoxItems<T> items() {
		return modelItems;
	}

	@Override
	public Sort<T> sort() {
		return modelItems.sort();
	}

	@Override
	public SingleSelection<T> selection() {
		return selection;
	}

	@Override
	public @Nullable T selectedItem() {
		if (selection.selected.item == null) {
			return modelItems.nullItem;
		}

		return selection.selected.item;
	}

	@Override
	public <V> Value<V> selector(Function<T, @Nullable V> value) {
		return new SelectorValue<>(value);
	}

	private static final class DefaultItemsStep implements Builder.ItemsStep {

		@Override
		public <T> Builder<T, ?> items(Collection<? extends T> items) {
			return new DefaultBuilder<>(items);
		}

		@Override
		public <T> Builder<T, ?> items(Supplier<Collection<T>> items) {
			requireNonNull(items);
			//nothing to prepare, the supplier is the fetch
			return new DefaultBuilder<>(() -> items);
		}

		@Override
		public <T> Builder<T, ?> source(ItemSource<T> source) {
			return new DefaultBuilder<>(source);
		}

		@Override
		public <T> ItemComboBoxModelBuilder<T, ?> items(List<Item<T>> items) {
			return new DefaultItemComboBoxModelBuilder<>(items);
		}
	}

	/**
	 * @param items the items
	 * @param <T> the item type
	 * @return a builder for the given items, the {@link Item} based overload notwithstanding
	 */
	static <T> Builder<T, ?> builder(Collection<T> items) {
		return new DefaultBuilder<>(items);
	}

	static final class DefaultBuilder<T> extends AbstractFilterComboBoxModelBuilder<T, DefaultBuilder<T>> {

		static final DefaultItemsStep ITEMS = new DefaultItemsStep();

		private DefaultBuilder(Collection<? extends T> items) {
			super(items);
		}

		private DefaultBuilder(ItemSource<T> supplier) {
			super(supplier);
		}
	}

	static final class DefaultItemComboBoxModelBuilder<T> extends AbstractItemComboBoxModelBuilder<T, DefaultItemComboBoxModelBuilder<T>> {

		private DefaultItemComboBoxModelBuilder(List<Item<T>> items) {
			super(items);
		}
	}

	private static final class DefaultComboBoxSort<T> implements Sort<T> {

		private final Comparator<? super T> comparator;
		//the comparator is immutable so the sort never changes, this signal is never fired
		private final Signal<Boolean> signal = Signal.signal();

		private DefaultComboBoxSort(Comparator<? super T> comparator) {
			this.comparator = comparator;
		}

		@Override
		public int compare(T o1, T o2) {
			return comparator.compare(o1, o2);
		}

		@Override
		public boolean sorted() {
			return comparator != NULL_COMPARATOR;
		}

		@Override
		public Observer<Boolean> observer() {
			return signal.observer();
		}
	}

	private final class DefaultComboBoxItems implements ComboBoxItems<T> {

		private final Lock lock = new Lock() {};

		private final Sort<T> sort;
		private final Refresher<T> refresher;
		//every item, included and excluded, in natural order: as set, then added, the order an unsorted model shows
		private final List<T> natural = new ArrayList<>();
		private final DefaultIncludedItems included;
		private final DefaultExcludedItems excluded = new DefaultExcludedItems();
		private final Predicate<? super T> validator;

		private final boolean filterSelected;
		private final boolean nullable;
		private final @Nullable T nullItem;

		private boolean cleared = true;

		private DefaultComboBoxItems(AbstractFilterComboBoxModelBuilder<T, ?> builder, Sort<T> sort) {
			this.nullable = builder.nullable;
			this.nullItem = builder.nullItem;
			this.filterSelected = builder.filterSelected;
			this.validator = builder.validator;
			this.sort = sort;
			this.included = new DefaultIncludedItems();
			if (nullable) {
				included.items.add(null);
			}
			included.predicate.addListener(this::filter);
			if (builder.items != null) {
				set(builder.items);
			}
			refresher = Refresher.<T>builder()
							.source(builder.source)
							.onResult(this::set)
							.onException(builder.onRefreshException)
							.build();
			if (builder.items == null && builder.refresh) {
				refresher.refresh();
			}
		}

		@Override
		public Refresher<T> refresher() {
			return refresher;
		}

		@Override
		public Sort<T> sort() {
			return sort;
		}

		@Override
		public void refresh() {
			refresher.refresh();
		}

		@Override
		public void refresh(Consumer<Collection<T>> onResult) {
			refresher.refresh(requireNonNull(onResult));
		}

		@Override
		public Collection<T> get() {
			synchronized (lock) {
				return unmodifiableList(new ArrayList<>(natural));
			}
		}

		@Override
		public void set(Collection<? extends T> items) {
			//null is the reserved sentinel (see nullable), it must not appear among the actual items
			requireNonNull(items).forEach(this::validate);
			synchronized (lock) {
				natural.clear();
				//remove duplicates while preserving the original order
				natural.addAll(new LinkedHashSet<>(items));
				filterInternal();
				cleared = items.isEmpty();
				notifyChanges(() -> {
					filterSelection();
					replaceSelectedItem();
				});
			}
		}

		@Override
		public void add(T item) {
			add(singleton(requireNonNull(item)));
		}

		@Override
		public void add(Collection<? extends T> items) {
			if (requireNonNull(items).isEmpty()) {
				return;
			}
			// All validated before any is added, so a rejected item leaves the model as it was
			items.forEach(this::validate);
			synchronized (lock) {
				Set<T> present = new HashSet<>(natural);
				Map<T, T> replacements = new HashMap<>();
				List<T> added = new ArrayList<>();
				boolean excludedAdded = false;
				//of equal items given, the first, as set() keeps
				for (T item : new LinkedHashSet<>(items)) {
					if (present.contains(item)) {
						//an item equal to one in the model replaces it, see replace()
						replacements.put(item, item);
					}
					else {
						//a new item, last in the order of the items
						natural.add(item);
						if (included.predicate.test(item)) {
							added.add(item);
						}
						else {
							excluded.items.add(item);
							excludedAdded = true;
						}
					}
				}
				replaceInternal(replacements);
				includeInternal();
				try {
					replaceSelected(replacements);
				}
				finally {
					//notified even in case a listener vetoes the selection change
					if (!added.isEmpty()) {
						included.added.accept(unmodifiableList(added));
					}
					if (!added.isEmpty() || !replacements.isEmpty()) {
						included.notifyChanges();
					}
					if (excludedAdded || !replacements.isEmpty()) {
						excluded.notifyChanges();
					}
				}
			}
		}

		@Override
		public void remove(T item) {
			remove(singleton(requireNonNull(item)));
		}

		@Override
		public void remove(Collection<? extends T> items) {
			Set<T> toRemove = new HashSet<>(rejectNulls(items));
			if (toRemove.isEmpty()) {
				return;
			}
			synchronized (lock) {
				T selected = selection.selected.item;
				boolean selectedRemoved = selected != null && toRemove.contains(selected) && included.items.contains(selected);
				//the null item, first when nullable, is no item
				boolean includedRemoved = included.items.removeIf(item -> item != null && toRemove.contains(item));
				boolean excludedRemoved = excluded.items.removeIf(toRemove::contains);
				natural.removeIf(toRemove::contains);
				try {
					if (selectedRemoved) {
						selectAfterRemoval();
					}
				}
				finally {
					//notified even in case a listener vetoes the selection change
					if (includedRemoved) {
						included.notifyChanges();
					}
					if (excludedRemoved) {
						excluded.notifyChanges();
					}
				}
			}
		}

		@Override
		public void remove(Predicate<? super T> predicate) {
			requireNonNull(predicate);
			synchronized (lock) {
				remove(natural.stream()
								.filter(predicate)
								.collect(toList()));
			}
		}

		@Override
		public IncludedItems<T> included() {
			return included;
		}

		@Override
		public ExcludedItems<T> excluded() {
			return excluded;
		}

		@Override
		public boolean contains(T item) {
			synchronized (lock) {
				//the null item is no item, see nullable()
				return item != null && natural.contains(item);
			}
		}

		@Override
		public int size() {
			synchronized (lock) {
				return natural.size();
			}
		}

		@Override
		public void filter() {
			synchronized (lock) {
				if (size() > 0) {
					filterInternal();
					notifyChanges(this::filterSelection);
				}
			}
		}

		@Override
		public void clear() {
			selection.item().clear();
			synchronized (lock) {
				set(emptyList());
			}
		}

		@Override
		public void replace(T item, T replacement) {
			replace(singletonMap(requireNonNull(item), requireNonNull(replacement)));
		}

		@Override
		public void replace(Map<? extends T, ? extends T> items) {
			if (requireNonNull(items).isEmpty()) {
				return;
			}
			// Note: Similar logic exists in DefaultFilterModelItems.
			// Both implementations handle item replacement with filtering but have different collection types
			// and threading requirements, making extraction to a common utility non-trivial.
			items.values().forEach(this::validate);
			synchronized (lock) {
				validateDistinct(items);
				replaceInternal(items);
				includeInternal();
				notifyChanges(() -> replaceSelected(items));
			}
		}

		@Override
		public boolean cleared() {
			return cleared;
		}

		@Override
		public boolean nullable() {
			return nullable;
		}

		@Override
		public @Nullable T nullItem() {
			return nullItem;
		}

		// Excludes the items not passing the predicate, in natural order, and includes the rest
		private void filterInternal() {
			excluded.items.clear();
			Predicate<T> predicate = included.predicate.get();
			if (predicate != null) {
				for (T item : natural) {
					if (!predicate.test(item)) {
						excluded.items.add(item);
					}
				}
			}
			includeInternal();
		}

		// The included items, the ones not excluded, in natural order, then sorted when sorting
		private void includeInternal() {
			included.items.clear();
			if (nullable) {
				included.items.add(null);
			}
			for (T item : natural) {
				if (!excluded.items.contains(item)) {
					included.items.add(item);
				}
			}
			included.sortInternal();
		}

		// The items distinct after the replacement, a replacement equal to an item not replaced, or to another replacement, refused
		private void validateDistinct(Map<? extends T, ? extends T> replacements) {
			Set<T> replaced = new HashSet<>(natural.size());
			for (T item : natural) {
				T replacement = replacements.get(item);
				if (!replaced.add(replacement == null ? item : replacement)) {
					throw new IllegalArgumentException("Replacing would leave two equal items: " + (replacement == null ? item : replacement));
				}
			}
		}

		// Replaces the given items in place, excluded or included by the predicate, followed by includeInternal()
		private void replaceInternal(Map<? extends T, ? extends T> replacements) {
			if (replacements.isEmpty()) {
				return;
			}
			for (int i = 0; i < natural.size(); i++) {
				T item = natural.get(i);
				T replacement = replacements.get(item);
				if (replacement != null) {
					natural.set(i, replacement);
					excluded.items.remove(item);
					if (!included.predicate.test(replacement)) {
						excluded.items.add(replacement);
					}
				}
			}
		}

		// The items complete, the selected item replaced in case it is among those replaced, or the selection cleared,
		// with filterSelected and the replacement excluded
		private void replaceSelected(Map<? extends T, ? extends T> replacements) {
			T selectedItem = selection.selected.item;
			if (selectedItem != null && replacements.containsKey(selectedItem)) {
				T replacement = replacements.get(selectedItem);
				if (filterSelected && !included.items.contains(replacement)) {
					selection.selected.setSelectedItem(null);
				}
				else {
					selection.selected.replaceWith(replacement);
				}
			}
		}

		// Updates the selection after a mutation, then notifies the items, even in case a listener vetoes the selection change
		private void notifyChanges(Runnable updateSelection) {
			try {
				updateSelection.run();
			}
			finally {
				included.notifyChanges();
				excluded.notifyChanges();
			}
		}

		// Clears the selection in case the selected item is not included, with filterSelected
		private void filterSelection() {
			if (filterSelected && selection.selected.item != null && !included.items.contains(selection.selected.item)) {
				selection.selected.setSelectedItem(null);
			}
		}

		// The selected item removed from the included items: the null item selected in a nullable model, otherwise the
		// first item left included, none in case of none
		private void selectAfterRemoval() {
			if (nullable || included.items.isEmpty()) {
				selection.selected.setSelectedItem(null);
			}
			else {
				selection.selected.setSelectedItem(included.items.get(0));
			}
		}

		private void replaceSelectedItem() {
			if (selection.selected.item != null) {
				//among all the items, a selected item may be excluded
				int index = natural.indexOf(selection.selected.item);
				if (index != -1) {
					//replace the selected item since the underlying data could have changed
					selection.selected.replaceWith(natural.get(index));
				}
			}
		}

		private void validate(T item) {
			if (!validator.test(requireNonNull(item))) {
				throw new IllegalArgumentException("Invalid item: " + item);
			}
		}

		private final class DefaultIncludedItems implements IncludedItems<T> {

			private final IncludePredicate<T> predicate = new DefaultIncludePredicate<>();
			private final List<@Nullable T> items = new ArrayList<>();
			private final Signal<List<T>> changed = Signal.signal();
			private final Signal<Collection<T>> added = Signal.signal();

			@Override
			public IncludePredicate<T> predicate() {
				return predicate;
			}

			@Override
			public List<T> get() {
				synchronized (lock) {
					if (items.isEmpty()) {
						return emptyList();
					}
					if (!nullable) {
						return unmodifiableList(new ArrayList<>(items));
					}

					return unmodifiableList(new ArrayList<>(items.subList(1, items.size())));
				}
			}

			@Override
			public Observer<List<T>> observer() {
				return changed.observer();
			}

			@Override
			public Observer<Collection<T>> added() {
				return added.observer();
			}

			@Override
			public SingleSelection<T> selection() {
				return selection;
			}

			@Override
			public boolean contains(T item) {
				if (item == null) {
					//the null item is no item, see nullable()
					return false;
				}
				synchronized (lock) {
					return items.contains(item);
				}
			}

			@Override
			public int indexOf(T item) {
				synchronized (lock) {
					//the null item, first when nullable, has no index
					int index = items.indexOf(item);

					return nullable && index != -1 ? index - 1 : index;
				}
			}

			@Override
			public T get(int index) {
				synchronized (lock) {
					int size = size();
					if (index < 0 || index >= size) {
						throw new IndexOutOfBoundsException("Index: " + index + ", size: " + size);
					}

					return items.get(nullable ? index + 1 : index);
				}
			}

			@Override
			public boolean add(int index, T item) {
				throw new UnsupportedOperationException();
			}

			@Override
			public boolean add(int index, Collection<? extends T> items) {
				throw new UnsupportedOperationException();
			}

			@Override
			public T remove(int index) {
				throw new UnsupportedOperationException();
			}

			@Override
			public List<T> remove(int fromIndex, int toIndex) {
				throw new UnsupportedOperationException();
			}

			@Override
			public boolean set(int index, T item) {
				throw new UnsupportedOperationException();
			}

			@Override
			public int size() {
				synchronized (lock) {
					if (items.isEmpty()) {
						return 0;
					}
					if (!nullable) {
						return items.size();
					}

					return items.size() - 1;
				}
			}

			@Override
			public void sort() {
				synchronized (lock) {
					if (sortInternal()) {
						notifyChanges();
					}
				}
			}

			private boolean sortInternal() {
				if (sort.sorted() && size() > 0) {
					items.subList(nullable ? 1 : 0, items.size()).sort(sort);
					return true;
				}

				return false;
			}

			private void notifyChanges() {
				changed.accept(get());
			}
		}

		private final class DefaultExcludedItems implements ExcludedItems<T> {

			private final Signal<Collection<T>> changed = Signal.signal();
			private final Set<T> items = new LinkedHashSet<>();

			@Override
			public Collection<T> get() {
				synchronized (lock) {
					return unmodifiableList(new ArrayList<>(items));
				}
			}

			@Override
			public boolean contains(T item) {
				synchronized (lock) {
					return items.contains(item);
				}
			}

			@Override
			public int size() {
				synchronized (lock) {
					return items.size();
				}
			}

			@Override
			public Observer<Collection<T>> observer() {
				return changed.observer();
			}

			private void notifyChanges() {
				changed.accept(get());
			}
		}
	}

	private final class DefaultComboBoxSelection implements SingleSelection<T> {

		private final SelectedItem selected;

		private DefaultComboBoxSelection(Function<Object, ? extends T> translator) {
			selected = new SelectedItem(translator);
		}

		@Override
		public ObservableState present() {
			return selected.present.observable();
		}

		@Override
		public ObservableState empty() {
			return selected.present.not();
		}

		@Override
		public Sensor changing() {
			return selected.changing;
		}

		@Override
		public Value<T> item() {
			return selected;
		}

		@Override
		public void clear() {
			selected.clear();
		}
	}

	private final class SelectedItem extends AbstractValue<T> {

		private final Signal<T> changing = Signal.signal();
		private final State present = State.state();
		private final Function<@Nullable Object, ? extends T> translator;

		private @Nullable T item = null;

		private SelectedItem(Function<Object, ? extends T> translator) {
			this.translator = translator;
		}

		@Override
		protected @Nullable T getValue() {
			return item;
		}

		@Override
		protected void setValue(@Nullable T value) {
			setSelectedItem(value);
		}

		private void setSelectedItem(@Nullable Object item) {
			T toSelect = translator.apply(Objects.equals(modelItems.nullItem, item) ? null : item);
			// The selection may be an item that is not among the items, so it is validated in its own right
			if (toSelect != null && !Objects.equals(modelItems.nullItem, toSelect)) {
				modelItems.validate(toSelect);
			}
			if (!Objects.equals(this.item, toSelect)) {
				changing.accept(toSelect);
				this.item = toSelect;
				present.set(toSelect != null);
				notifyObserver();
			}
		}

		// The selected item replaced, by another instance of the same item, which item() notifies of and changing() does
		// not, the selection being the same, or by another item, a change of the selection
		private void replaceWith(T replacement) {
			T toSelect = translator.apply(Objects.equals(modelItems.nullItem, replacement) ? null : replacement);
			if (toSelect != null && toSelect.equals(item)) {
				item = toSelect;
				notifyObserver();
			}
			else {
				setSelectedItem(replacement);
			}
		}
	}

	private final class SelectorValue<V> extends AbstractValue<V> {

		private final Function<T, @Nullable V> value;

		private SelectorValue(Function<T, @Nullable V> value) {
			this.value = requireNonNull(value);
			selection.selected.addListener(this::notifyObserver);
		}

		@Override
		protected @Nullable V getValue() {
			if (selection.selected.present.is()) {
				return value.apply(selection.item().getOrThrow());
			}

			return null;
		}

		@Override
		protected void setValue(@Nullable V itemValue) {
			//search all items, not just included ones, since the selection tolerates excluded items (filterSelected=false)
			selection.selected.setSelectedItem(itemValue == null ? null : modelItems.get().stream()
							.filter(item -> Objects.equals(value.apply(item), itemValue))
							.findFirst()
							.orElse(null));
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

	private static final class DefaultSelectedItemTranslator<T> implements Function<Object, T> {

		@Override
		public T apply(Object item) {
			return (T) item;
		}
	}

	// Translates an item, or a value, to the item of the model with that value, none in case of none, the items of the
	// model set once it is built
	static final class SelectedItemTranslator<T> implements Function<Object, Item<T>> {

		private @Nullable ComboBoxItems<Item<T>> items;

		void items(ComboBoxItems<Item<T>> items) {
			this.items = requireNonNull(items);
		}

		@Override
		public @Nullable Item<T> apply(@Nullable Object item) {
			if (item == null || items == null) {
				return null;
			}
			Object value = item instanceof Item ? ((Item<?>) item).get() : item;
			for (Item<T> candidate : items.get()) {
				if (Objects.equals(candidate.get(), value)) {
					return candidate;
				}
			}

			return null;
		}
	}

	private static final class NullComparator<T> implements Comparator<T> {

		@Override
		public int compare(T o1, T o2) {
			return 0;
		}
	}

	private interface Lock {}
}
