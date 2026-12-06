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
package is.codion.common.model.component.list;

import is.codion.common.model.filter.FilterModel.IncludedItems.ItemsListener;
import is.codion.common.model.filter.SortOrder;
import is.codion.common.model.selection.MultiSelection;
import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.signal.Signal;
import is.codion.common.reactive.value.Value;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Comparator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static java.util.Collections.emptyList;
import static java.util.Objects.requireNonNull;

final class DefaultFilterListModel<T> implements FilterListModel<T> {

	private final Items<T> items;
	private final MultiSelection<T> selection;
	private final FilterListSort<T> sort;

	DefaultFilterListModel(AbstractFilterListModelBuilder<T, ?> builder,
												 Function<IncludedItems<T>, MultiSelection<T>> selectionFactory, @Nullable ItemsListener listener) {
		this.sort = new DefaultListSort(builder.comparator);
		Items.Builder<T> itemsBuilder = Items.builder()
						.selection(selectionFactory)
						.sort(sort);
		if (builder.itemSource != null) {
			itemsBuilder.items(builder.itemSource);
		}
		if (builder.onRefreshException != null) {
			itemsBuilder.onRefreshException(builder.onRefreshException);
		}
		if (listener != null) {
			itemsBuilder.listener(listener);
		}
		this.items = itemsBuilder.build();
		this.items.included().predicate().set((Predicate<T>) builder.included);
		this.selection = (MultiSelection<T>) items.included().selection();
		builder.selectionListeners.forEach(selection.indexes()::addListener);
		builder.itemSelectedListeners.forEach(selection.item()::addConsumer);
		builder.itemsSelectedListeners.forEach(selection.items()::addConsumer);
		builder.indexSelectedListeners.forEach(selection.index()::addConsumer);
		builder.indexesSelectedListeners.forEach(selection.indexes()::addConsumer);
		this.items.set(builder.items);
		this.items.included().sort();
	}

	@Override
	public Items<T> items() {
		return items;
	}

	@Override
	public MultiSelection<T> selection() {
		return selection;
	}

	@Override
	public FilterListSort<T> sort() {
		return sort;
	}

	private final class DefaultListSort implements FilterListSort<T> {

		private final @Nullable Comparator<? super T> comparator;
		private final Signal<Boolean> changed = Signal.signal();
		private final Value<SortOrder> order = Value.builder()
						.nonNull(SortOrder.ASCENDING)
						.consumer(sortOrder -> changed.accept(sortOrder != SortOrder.UNSORTED))
						.build();

		private DefaultListSort(@Nullable Comparator<? super T> comparator) {
			this.comparator = comparator;
		}

		@Override
		public int compare(T o1, T o2) {
			if (comparator == null) {
				return 0;
			}
			switch (order.getOrThrow()) {
				case ASCENDING:
					return comparator.compare(o1, o2);
				case DESCENDING:
					return comparator.compare(o2, o1);
				default:
					return 0;
			}
		}

		@Override
		public void ascending() {
			order.set(SortOrder.ASCENDING);
		}

		@Override
		public void descending() {
			order.set(SortOrder.DESCENDING);
		}

		@Override
		public void clear() {
			order.set(SortOrder.UNSORTED);
		}

		@Override
		public SortOrder order() {
			return comparator == null ? SortOrder.UNSORTED : order.getOrThrow();
		}

		@Override
		public boolean sorted() {
			return comparator != null && order.getOrThrow() != SortOrder.UNSORTED;
		}

		@Override
		public Observer<Boolean> observer() {
			return changed.observer();
		}
	}

	private static final class DefaultItemsStep implements Builder.ItemsStep {

		@Override
		public <T> Builder<T, ?> items() {
			return new DefaultBuilder<>(emptyList());
		}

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
		public <T> Builder<T, ?> items(ItemSource<T> items) {
			return new DefaultBuilder<>(items);
		}
	}

	static final class DefaultBuilder<T> extends AbstractFilterListModelBuilder<T, DefaultBuilder<T>> {

		static final Builder.ItemsStep ITEMS = new DefaultItemsStep();

		private DefaultBuilder(Collection<? extends T> items) {
			super(items);
		}

		private DefaultBuilder(ItemSource<T> itemSource) {
			super(itemSource);
		}
	}
}
