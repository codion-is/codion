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
package is.codion.swing.common.model.component.combobox;

import is.codion.common.model.component.combobox.AbstractFilterComboBoxModelBuilder;
import is.codion.common.model.component.combobox.AbstractItemComboBoxModelBuilder;
import is.codion.common.model.component.combobox.FilterComboBoxModel;
import is.codion.common.model.selection.SingleSelection;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.item.Item;

import org.jspecify.annotations.Nullable;

import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Supplier;

import static java.util.Objects.requireNonNull;

/**
 * A Swing {@link javax.swing.ComboBoxModel} coat over the UI-agnostic
 * {@link FilterComboBoxModel}: delegates the rich model surface to a
 * common instance and adds the {@link javax.swing.ListModel}/{@code ComboBoxModel} methods, firing
 * {@link ListDataEvent}s off the common model's own observable items + selection.
 */
final class DefaultSwingFilterComboBoxModel<T> implements SwingFilterComboBoxModel<T> {

	/**
	 * Due to a java.util.ConcurrentModificationException in OSX
	 */
	private final CopyOnWriteArrayList<ListDataListener> listDataListeners = new CopyOnWriteArrayList<>();

	private final FilterComboBoxModel<T> model;

	private DefaultSwingFilterComboBoxModel(FilterComboBoxModel<T> model) {
		this.model = model;
		// Bridge the common model's observables to Swing list-data events.
		model.items().included().observer().addListener(this::fireContentsChanged);
		model.selection().item().addListener(this::fireSelectionChanged);
	}

	static <T> SwingFilterComboBoxModel<T> model(FilterComboBoxModel<T> model) {
		return new DefaultSwingFilterComboBoxModel<>(model);
	}

	@Override
	public ComboBoxItems<T> items() {
		return model.items();
	}

	@Override
	public Sort<T> sort() {
		return model.sort();
	}

	@Override
	public SingleSelection<T> selection() {
		return model.selection();
	}

	@Override
	public @Nullable T selectedItem() {
		return model.selectedItem();
	}

	@Override
	public <V> Value<V> selector(Function<T, @Nullable V> value) {
		return model.selector(value);
	}

	@Override
	public @Nullable Object getSelectedItem() {
		return selectedItem();
	}

	@Override
	public void setSelectedItem(@Nullable Object item) {
		// The common selection applies the translator + null-item handling via its Object-aware setValue.
		// An empty string is what an editable combo box commits from an empty editor, so it means no item.
		model.selection().item().set((T) ("".equals(item) ? null : item));
	}

	@Override
	public int getSize() {
		ComboBoxItems<T> items = model.items();
		return items.included().size() + (items.nullable() ? 1 : 0);
	}

	@Override
	public @Nullable T getElementAt(int index) {
		ComboBoxItems<T> items = model.items();
		if (items.nullable()) {
			//the null item first, the included items indexed without it
			return index == 0 ? items.nullItem() : items.included().get(index - 1);
		}

		return items.included().get(index);
	}

	@Override
	public void addListDataListener(ListDataListener listener) {
		listDataListeners.add(requireNonNull(listener));
	}

	@Override
	public void removeListDataListener(ListDataListener listener) {
		listDataListeners.remove(requireNonNull(listener));
	}

	private void fireContentsChanged() {
		fireListDataEvent(new ListDataEvent(this, ListDataEvent.CONTENTS_CHANGED, 0, Integer.MAX_VALUE));
	}

	private void fireSelectionChanged() {
		//the Swing convention for a combo box selection change is (-1, -1), not a full-list invalidation
		fireListDataEvent(new ListDataEvent(this, ListDataEvent.CONTENTS_CHANGED, -1, -1));
	}

	private void fireListDataEvent(ListDataEvent event) {
		for (ListDataListener dataListener : listDataListeners) {
			dataListener.contentsChanged(event);
		}
	}

	private static final class DefaultItemsStep implements Builder.ItemsStep {

		@Override
		public <T> Builder<T> items(Collection<? extends T> items) {
			return new DefaultBuilder<>(items);
		}

		@Override
		public <T> Builder<T> items(Supplier<Collection<T>> items) {
			requireNonNull(items);
			//nothing to prepare, the supplier is the fetch
			return new DefaultBuilder<>(() -> items);
		}

		@Override
		public <T> Builder<T> source(ItemSource<T> source) {
			return new DefaultBuilder<>(source);
		}

		@Override
		public <T> SwingItemComboBoxModelBuilder<T> items(List<Item<T>> items) {
			return new DefaultItemComboBoxModelBuilder<>(items);
		}
	}

	static final class DefaultBuilder<T> extends AbstractFilterComboBoxModelBuilder<T, Builder<T>> implements Builder<T> {

		static final DefaultItemsStep ITEMS = new DefaultItemsStep();

		private DefaultBuilder(Collection<? extends T> items) {
			super(items);
		}

		private DefaultBuilder(ItemSource<T> itemSource) {
			super(itemSource);
		}

		@Override
		public SwingFilterComboBoxModel<T> build() {
			return new DefaultSwingFilterComboBoxModel<>(super.build());
		}
	}

	static final class DefaultItemComboBoxModelBuilder<T> extends AbstractItemComboBoxModelBuilder<T, SwingItemComboBoxModelBuilder<T>>
					implements SwingItemComboBoxModelBuilder<T> {

		private DefaultItemComboBoxModelBuilder(List<Item<T>> items) {
			super(items);
		}

		@Override
		public SwingFilterComboBoxModel<Item<T>> build() {
			return new DefaultSwingFilterComboBoxModel<>(super.build());
		}
	}
}
