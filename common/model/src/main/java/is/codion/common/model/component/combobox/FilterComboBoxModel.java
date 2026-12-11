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

import is.codion.common.model.filter.FilterModel;
import is.codion.common.model.selection.SingleSelection;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.item.Item;
import is.codion.common.utilities.property.PropertyValue;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static is.codion.common.utilities.Configuration.stringValue;
import static java.util.Objects.requireNonNull;

/**
 * A UI-agnostic combo box model based on {@link FilterModel}. The Swing-specific
 * {@code is.codion.swing.common.model.component.combobox.SwingFilterComboBoxModel} extends this with
 * {@code javax.swing.ComboBoxModel} (mirroring how {@code SwingFilterTableModel} extends {@code TableModel}).
 * @param <T> the type of values in this combo box model
 * @see #builder()
 * @see IncludedItems#predicate()
 */
public interface FilterComboBoxModel<T> extends FilterModel<T> {

	/**
	 * Specifies the caption used by default to represent the null item in combo box models.
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: -
	 * </ul>
	 * @see Builder#nullable(boolean)
	 */
	PropertyValue<String> NULL_CAPTION = stringValue(FilterComboBoxModel.class.getName() + ".nullCaption", "-");

	@Override
	ComboBoxItems<T> items();

	/**
	 * @return the selected item, N.B. this can include the {@code nullItem} in case it has been set
	 * via {@link Builder#nullItem(Object)}, {@link SingleSelection#item()} is usually what you want
	 */
	@Nullable T selectedItem();

	/**
	 * @param itemFinder responsible for finding the item to select
	 * @param <V> the value type
	 * @return a new {@link Value} linked to the selected item using the given {@link ItemFinder} instance
	 */
	<V> Value<V> selector(ItemFinder<T, V> itemFinder);

	/**
	 * @return a new {@link Builder.ItemsStep} instance
	 */
	static Builder.ItemsStep builder() {
		return DefaultFilterComboBoxModel.DefaultBuilder.ITEMS;
	}

	/**
	 * Builds a {@link FilterComboBoxModel}
	 * @param <T> the item type
	 * @param <B> the builder type
	 * @see AbstractFilterComboBoxModelBuilder
	 */
	interface Builder<T, B extends Builder<T, B>> {

		/**
		 * Provides a {@link Builder}
		 */
		interface ItemsStep {

			/**
			 * @param <T> the item type
			 * @param items the items to add to the model
			 * @return a new {@link Builder} instance
			 */
			<T> Builder<T, ?> items(Collection<? extends T> items);

			/**
			 * @param <T> the item type
			 * @param items the item supplier, called in the background when refreshing asynchronously,
			 * see {@link ItemSource} for a fetch based on things as they were when the refresh was asked for
			 * @return a new {@link Builder} instance
			 */
			<T> Builder<T, ?> items(Supplier<Collection<T>> items);

			/**
			 * @param <T> the item type
			 * @param source the item source, prepared where the refresh is asked for and then fetched
			 * @return a new {@link Builder} instance
			 * @see ItemSource
			 */
			<T> Builder<T, ?> source(ItemSource<T> source);

			/**
			 * Returns a {@link ItemComboBoxModelBuilder}, by default unsorted.
			 * @param items the items to display in the model
			 * @param <T> the item type
			 * @return a new {@link ItemComboBoxModelBuilder}
			 */
			<T> ItemComboBoxModelBuilder<T, ?> items(List<Item<T>> items);
		}

		/**
		 * Items failing validation can not be added to the model, nor selected.
		 * @param validator the item validator
		 * @return this builder instance
		 */
		B validator(Predicate<? super T> validator);

		/**
		 * @param comparator the comparator, null for unsorted
		 * @return this builder
		 */
		B comparator(@Nullable Comparator<? super T> comparator);

		/**
		 * @param nullable true if null should be selectable, via a null item shown first
		 * @return this builder
		 */
		B nullable(boolean nullable);

		/**
		 * Sets {@link #nullable(boolean)} to true if {@code nullItem} is non-null, false otherwise.
		 * @param nullItem the item representing null
		 * @return this builder
		 */
		B nullItem(@Nullable T nullItem);

		/**
		 * @param item the item to select initially, null for none
		 * @return this builder
		 */
		B selectedItem(@Nullable T item);

		/**
		 * Provides a way for a combo box model to translate an item received via {@link SingleSelection#item()} to an actual item to select,
		 * such as selecting the String "1" in a String based model when selected item is set to the Integer 1.
		 * @param translator the selected item translator
		 * @return this builder
		 */
		B translator(Function<Object, ? extends T> translator);

		/**
		 * <p>Specifies whether filtering the model affects the currently selected item.
		 * If true, the selection is cleared when the selected item is excluded from
		 * the model, otherwise the selected item can potentially represent a value
		 * which is not currently included in the model
		 * @param filterSelected true if the selection is cleared when the selected item is excluded, false by default
		 * @return this builder instance
		 * @see IncludedItems#predicate()
		 */
		B filterSelected(boolean filterSelected);

		/**
		 * @param item receives the selected item, note that this item may be null
		 * @return this builder instance
		 */
		B onSelectedItem(Consumer<? super @Nullable T> item);

		/**
		 * By default, exceptions during refresh are rethrown,
		 * use this method to handle async exceptions differently
		 * @param onRefreshException the exception handler to use during refresh
		 * @return this builder instance
		 */
		B onRefreshException(Consumer<Exception> onRefreshException);

		/**
		 * @param refresh true if the model items should be refreshed on initialization, false by default
		 * @return this builder instance
		 */
		B refresh(boolean refresh);

		/**
		 * @return a new {@link FilterComboBoxModel} instance
		 */
		FilterComboBoxModel<T> build();
	}

	/**
	 * <p>Builds {@link FilterComboBoxModel} implementations based on the {@link Item} class.
	 * <p>Note that item combo box models are unsorted by default, the provided items are assumed to be ordered.
	 * <p>Use {@link #sorted(boolean)} or {@link #sorted(Comparator)} for a sorted combo box model.
	 * @param <T> the item type
	 * @param <B> the builder type
	 * @see AbstractItemComboBoxModelBuilder
	 */
	interface ItemComboBoxModelBuilder<T, B extends ItemComboBoxModelBuilder<T, B>> {

		/**
		 * @param sorted true if the items should be sorted, false by default
		 * @return this builder instance
		 */
		B sorted(boolean sorted);

		/**
		 * @param comparator the comparator to sort by
		 * @return this builder instance
		 */
		B sorted(Comparator<Item<T>> comparator);

		/**
		 * Sets the initially selected item, by its value
		 * @param value the value of the item to select initially, null for none, the null item representing it, if any
		 * @return this builder
		 * @throws IllegalArgumentException in case the model does not contain an item with the given value
		 */
		B selectedValue(@Nullable T value);

		/**
		 * Sets the initially selected item
		 * @param item the item to select initially, null for none, the null item representing it, if any
		 * @return this builder
		 * @throws IllegalArgumentException in case the model does not contain the given item
		 */
		B selectedItem(@Nullable Item<T> item);

		/**
		 * @param item receives the selected item
		 * @return this builder instance
		 */
		B onSelectedItem(Consumer<Item<T>> item);

		/**
		 * @return a new {@link FilterComboBoxModel}
		 */
		FilterComboBoxModel<Item<T>> build();
	}

	/**
	 * The items of a {@link FilterComboBoxModel}.
	 * <p>The items are distinct: {@link #set(Collection)} keeps the first of equal items, and {@link #add(Object)} of an
	 * item equal to one in the model replaces it, in its place, as {@link #replace(Object, Object)} does, the item
	 * replaced not being reported as added. A replacement which would leave two equal items, being equal to an item not
	 * replaced or to another replacement, is refused with an {@link IllegalArgumentException}, the items left as they were.
	 * <p>
	 * Note that the {@link #included()} items do not support indexed mutation - the index based
	 * {@code add}, {@code set} and {@code remove} methods throw {@link UnsupportedOperationException},
	 * since a combo box model manages its own item order (including the null item sentinel).
	 * <p>
	 * The null item of a {@link #nullable()} model is not among the {@link #included()} items, which are indexed
	 * without it, {@code size()}, {@code get(int)} and {@code indexOf()} alike. The UI models present it first.
	 * @param <T> the item type
	 */
	interface ComboBoxItems<T> extends Items<T> {

		/**
		 * @return true if the items have been cleared and need to be refreshed
		 */
		boolean cleared();

		/**
		 * @return true if null is selectable, via a null item shown first, which is not among the items
		 * @see FilterComboBoxModel.Builder#nullable(boolean)
		 * @see FilterComboBoxModel.Builder#nullItem(Object)
		 */
		boolean nullable();

		/**
		 * @return the item representing null, possibly null itself (then rendered using {@link #NULL_CAPTION})
		 * @see FilterComboBoxModel.Builder#nullItem(Object)
		 */
		@Nullable T nullItem();
	}

	/**
	 * Responsible for finding an item of type {@link T} by a single value of type {@link V}.
	 * @param <T> the combo box model item type
	 * @param <V> the type of the value to search by
	 */
	interface ItemFinder<T, V> {

		/**
		 * Returns the value representing the given item.
		 * <p>Note that a null return value is ambiguous between "nothing selected" and
		 * "the selected item has a null value", see {@link #selector(ItemFinder)}.
		 * @param item the item, never null
		 * @return the value representing the given item, possibly null
		 */
		@Nullable V value(T item);

		/**
		 * Returns the {@link Predicate} to use when searching for an item represented by the given value
		 * @param value the value to search for, never null
		 * @return a {@link Predicate} for finding the item that is represented by the given value
		 */
		Predicate<T> predicate(V value);

		/**
		 * Returns the first item in the given collection containing the given {@code value}. Only called for non-null {@code value}s.
		 * @param items the items to search
		 * @param value the value to search for, never null
		 * @return the first item in the given list containing the given value, an empty Optional if none is found.
		 */
		default Optional<T> findItem(Collection<T> items, V value) {
			requireNonNull(value);

			return requireNonNull(items).stream()
							.filter(predicate(value))
							.findFirst();
		}
	}
}
