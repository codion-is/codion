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
 * Copyright (c) 2010 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.model.filter;

import is.codion.common.model.filter.FilterModel.IncludedItems.ItemsListener;
import is.codion.common.model.selection.MultiSelection;
import is.codion.common.model.selection.MultiSelection.IndexedItems;
import is.codion.common.model.selection.SingleSelection;
import is.codion.common.model.worker.Worker;
import is.codion.common.reactive.observable.Observable;
import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.property.PropertyValue;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static is.codion.common.utilities.Configuration.booleanValue;
import static is.codion.common.utilities.Configuration.integerValue;

/**
 * Specifies a data model that can be filtered to exclude some or all of the items it contains.
 * @param <T> the type of items in the model.
 */
public interface FilterModel<T> {

	/**
	 * Specifies whether data models should refresh data asynchronously or on the UI thread
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 * @see Refresher#async()
	 */
	PropertyValue<Boolean> ASYNC = booleanValue(FilterModel.class.getName() + ".async", true);

	/**
	 * Specifies the number of milliseconds an asynchronous refresh waits before it starts, during which a
	 * further refresh replaces it, so that a burst of them results in a single fetch once they stop.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 0
	 * </ul>
	 * @see Refresher#delay()
	 */
	PropertyValue<Integer> REFRESH_DELAY = integerValue(FilterModel.class.getName() + ".refreshDelay", 0);

	/**
	 * @return the model items
	 */
	Items<T> items();

	/**
	 * @return the {@link SingleSelection} instance used by this model
	 */
	SingleSelection<T> selection();

	/**
	 * @return the {@link Sort} instance used by this model
	 */
	Sort<T> sort();

	/**
	 * Manages the items in {@link FilterModel}.
	 * <p>The items keep the order in which they were set, added and inserted, which filtering and sorting leave
	 * as is: items included again by a filter take their place in it, items equal by the sort are in it, and the
	 * included items return to it once sorting is no longer enabled.
	 * <p>Equal items are allowed. The methods taking an item act on every equal occurrence of it, removing or
	 * replacing them all, the index based ones of {@link IncludedItems} on the one at the index.
	 * @param <T> the item type
	 */
	interface Items<T> {

		/**
		 * @return this models {@link Refresher} instance
		 */
		Refresher<T> refresher();

		/**
		 * @return the {@link Sort} instance used by this items instance
		 */
		Sort<T> sort();

		/**
		 * <p>Refreshes the data in this model using its {@link Refresher}.
		 * <br><br>
		 * Retains the selection and filtering. Sorts the refreshed data.
		 * <p>A selected item still present in the refreshed data stays selected, at whichever index it lands on, and the
		 * selection's item observers are notified with the refreshed instance, the same item by {@code equals()} but not
		 * the same object, while its index observers are notified only if the indexes changed. Selected items no longer
		 * present are dropped from the selection.
		 * @see Refresher#active()
		 * @see Refresher#result()
		 * @see Refresher#async()
		 */
		void refresh();

		/**
		 * <p>Refreshes the data in this model using its {@link Refresher}.
		 * <br><br>
		 * Retains the selection and filtering. Sorts the refreshed data.
		 * <p>Note that a refresh superseded by a subsequent refresh invokes no callbacks, and that a model
		 * built from a fixed collection rather than an items supplier has nothing to refresh from, so this
		 * does nothing at all, see {@link Refresher#refresh(Consumer)}.
		 * @param onResult called after a successful refresh (on the UI thread when refreshed asynchronously)
		 * @see Refresher#active()
		 * @see Refresher#result()
		 * @see Refresher#async()
		 */
		void refresh(Consumer<Collection<T>> onResult);

		/**
		 * @return all items, included and excluded, in order
		 */
		Collection<T> get();

		/**
		 * Sets the items, replacing the current ones.
		 * @param items the items
		 * @throws IllegalArgumentException in case an item is invalid, the current items left as they were
		 * @see Builder#validator(Predicate)
		 */
		void set(Collection<? extends T> items);

		/**
		 * <p>Adds the given item to this model.
		 * <p>If the item passes the {@link IncludedItems#predicate()} it is appended
		 * to the included items, which are then sorted if sorting is enabled.
		 * <p>If the item does not pass the {@link IncludedItems#predicate()},
		 * it will be excluded right away.
		 * @param item the item to add
		 */
		void add(T item);

		/**
		 * <p>Adds the given items to this model.
		 * <p>Items that pass the {@link IncludedItems#predicate()} are appended
		 * to the included items, which are then sorted if sorting is enabled.
		 * <p>If no items pass the {@link IncludedItems#predicate()}, they will
		 * be excluded right away.
		 * @param items the items to add
		 */
		void add(Collection<? extends T> items);

		/**
		 * <p>Removes the given item from this model, every equal occurrence of it.
		 * @param item the item to remove from the model
		 */
		void remove(T item);

		/**
		 * <p>Removes the given items from this model, every equal occurrence of each.
		 * @param items the items to remove from the model
		 */
		void remove(Collection<? extends T> items);

		/**
		 * <p>Removes all the items fulfilling the given predicate from this model, equal ones included.
		 * @param predicate the {@link Predicate} specifying the items to remove from the model
		 */
		void remove(Predicate<? super T> predicate);

		/**
		 * <p>Replaces the given item, every equal occurrence of it. If the item is not found this method has no effect.
		 * <p>Note that this method respects the include predicate, so a
		 * currently excluded item may be replaced with an included item and vice versa.
		 * <p>If the included items change they are sorted if sorting is enabled.
		 * <p>A selected item being replaced stays selected as its replacement, the selection's item observers being
		 * notified with it, unless the replacement is no longer included, in which case it is dropped from the selection.
		 * @param item the item to replace
		 * @param replacement the replacement item
		 * @see IncludedItems#predicate()
		 */
		void replace(T item, T replacement);

		/**
		 * <p>Replaces the given map keys with their respective values, every equal occurrence of each.
		 * <p>Note that this method respects the include predicate, so a
		 * currently excluded item may be replaced with an included item and vice versa.
		 * <p>If the included items change they are sorted if sorting is enabled.
		 * <p>Selected items being replaced stay selected as their replacements, see {@link #replace(Object, Object)}.
		 * @param replacements the items to replace mapped to their replacements
		 */
		void replace(Map<? extends T, ? extends T> replacements);

		/**
		 * Clears the items, and the selection with them.
		 */
		void clear();

		/**
		 * @return a {@link IncludedItems} providing access to the included items, in the order they appear in the model
		 */
		IncludedItems<T> included();

		/**
		 * @return a {@link ExcludedItems} providing access to the excluded items
		 */
		ExcludedItems<T> excluded();

		/**
		 * Returns true if the model contains the given item, as included or excluded.
		 * @param item the item
		 * @return true if this model contains the item
		 */
		boolean contains(T item);

		/**
		 * @return the total number of items, included and excluded
		 */
		int size();

		/**
		 * <p>Filters the items according to the {@link IncludedItems#predicate()}.
		 * <p>If no predicate is specified calling this method has no effect.
		 * <p>In a sorted model the included items are sorted, otherwise they are in order, items included again
		 * taking their place in it.
		 * @see IncludedItems#predicate()
		 */
		void filter();

		/**
		 * @return a new {@link Builder.SelectionStep} instance
		 */
		static Builder.SelectionStep builder() {
			return DefaultFilterModelItems.DefaultBuilder.SELECTION;
		}

		/**
		 * Builds a {@link FilterModel.Items} instance
		 * @param <T> the item type
		 */
		interface Builder<T> {

			/**
			 * Provides a {@link SortStep}
			 */
			interface SelectionStep {

				/**
				 * @param selection provides the {@link MultiSelection} instance to use
				 * @param <T> the item type
				 * @return a new {@link SortStep} instance
				 */
				<T> SortStep<T> selection(Function<IncludedItems<T>, MultiSelection<T>> selection);
			}

			/**
			 * Provides a {@link Builder}
			 * @param <T> the item type
			 */
			interface SortStep<T> {

				/**
				 * @param sort the {@link Sort} instance to use
				 * @return the {@link Builder}
				 */
				Builder<T> sort(Sort<T> sort);
			}

			/**
			 * Specifies the items supplier for the {@link Refresher} driving {@link Items#refresh()},
			 * replacing any {@link #source(ItemSource) item source}. Without either, refreshing does nothing.
			 * @param items supplies the items during refresh, in one step, see {@link Refresher.Builder#items(Supplier)}
			 * @return this builder
			 */
			Builder<T> items(Supplier<Collection<T>> items);

			/**
			 * Specifies the item source for the {@link Refresher} driving {@link Items#refresh()}, in two steps,
			 * replacing any {@link #items(Supplier) items supplier}.
			 * @param source the source of the items, prepared and fetched during refresh
			 * @return this builder
			 * @see ItemSource
			 */
			Builder<T> source(ItemSource<T> source);

			/**
			 * By default, exceptions during refresh are rethrown,
			 * use this method to handle async exceptions differently
			 * @param onRefreshException the exception handler to use during refresh
			 * @return this builder
			 */
			Builder<T> onRefreshException(Consumer<Exception> onRefreshException);

			/**
			 * @param validator the item validator
			 * @return this builder
			 */
			Builder<T> validator(Predicate<? super T> validator);

			/**
			 * @param included the include predicate
			 * @return this builder
			 */
			Builder<T> included(IncludePredicate<T> included);

			/**
			 * @param itemsListener the {@link ItemsListener} to add
			 * @return this builder
			 */
			Builder<T> listener(ItemsListener itemsListener);

			/**
			 * @return a new {@link Items} instance
			 */
			Items<T> build();
		}
	}

	/**
	 * Controls which items should be included.
	 * Tests the predicate set as its value, but subclasses may provide additional tests.
	 */
	interface IncludePredicate<T> extends Value<Predicate<T>>, Predicate<T> {

		/**
		 * @param item the item to test
		 * @return true if the given item should be included
		 */
		default boolean test(T item) {
			Predicate<T> predicate = get();

			return predicate == null || predicate.test(item);
		}
	}

	/**
	 * <p>The included items, the ones passing the {@link IncludePredicate}, in their current order.
	 * <p>Notifications, {@link #observer()} and {@link #added()}, are delivered once a mutation has completed
	 * and the selection has been restored, so a listener may read the selection while responding to one - it
	 * never sees the selection a mutation momentarily empties. A mutation notifies once, not once per internal
	 * step: a refresh, which clears and re-adds the items, notifies a single time.
	 * @param <T> the item type
	 */
	interface IncludedItems<T> extends Observable<List<T>>, IndexedItems<T> {

		/**
		 * Returns an unmodifiable snapshot, stable and safe to iterate; it does not reflect subsequent changes
		 * to the model. Use {@link #get(int)} and {@link #size()} for indexed access, which avoids the copy.
		 * @return the included items or an empty list if all items are excluded
		 */
		@Override
		List<T> get();

		/**
		 * @return the {@link IncludePredicate} controlling which items should be included
		 */
		IncludePredicate<T> predicate();

		/**
		 * <p>Notified when items have been added to the ones already included, with the items added.
		 * <p>Not notified when the items are replaced wholesale via {@link Items#set(Collection)}, a refresh
		 * for example - those are the model's new contents rather than additions to it, and are reported by {@link #changed()}.
		 * @return an {@link Observer} notified when items have been added
		 * @see #changed()
		 */
		Observer<Collection<T>> added();

		/**
		 * @return the {@link SingleSelection} instance for these items
		 */
		SingleSelection<T> selection();

		/**
		 * Returns true if the given item is included
		 * @param item the item
		 * @return true if the item is included
		 */
		boolean contains(T item);

		/**
		 * @param index the row index
		 * @return the item at the given index in this model
		 * @throws IndexOutOfBoundsException in case the index is out of bounds
		 */
		T get(int index);

		/**
		 * <p>Adds the given item at the given index and sorts the included items if sorting is enabled.
		 * <p>Note that if the item does not pass the {@link IncludedItems#predicate()} it is excluded right away and the method returns false.
		 * @param index the index
		 * @param item the item to add
		 * @return true if the item was added to the included items
		 * @throws IndexOutOfBoundsException in case the index is out of bounds
		 */
		boolean add(int index, T item);

		/**
		 * <p>Adds the given items at the given index and sorts the included items if sorting is enabled.
		 * <p>Note that if an item does not pass the {@link IncludedItems#predicate()} it is excluded right away.
		 * @param index the index at which to add the items
		 * @param items the items to add
		 * @return true if one or more of the items was added to the included items
		 * @throws IndexOutOfBoundsException in case the index is out of bounds
		 */
		boolean add(int index, Collection<? extends T> items);

		/**
		 * <p>Replaces the item at the given index, as a row editor replaces an immutable row, the one at the index alone,
		 * where {@link Items#replace(Object, Object)} replaces every equal item. The included items are then sorted if
		 * sorting is enabled.
		 * <p>A selected item stays selected as its replacement, the selection's item observers being notified with it.
		 * <p>A replacement not passing the {@link IncludedItems#predicate()} is excluded, and dropped from the selection.
		 * @param index the index
		 * @param item the replacement
		 * @return true if the replacement is included, false if it was excluded
		 * @throws IndexOutOfBoundsException in case the index is out of bounds
		 * @see IncludedItems#predicate()
		 */
		boolean set(int index, T item);

		/**
		 * <p>Removes from this model the included element at the given index
		 * @param index the index of the row to be removed
		 * @return the removed item
		 * @throws IndexOutOfBoundsException in case the index is out of bounds
		 */
		T remove(int index);

		/**
		 * <p>Removes from this model all included elements whose index is between {@code fromIndex}, inclusive and {@code toIndex}, exclusive
		 * @param fromIndex index of first row to be removed
		 * @param toIndex index after last row to be removed
		 * @return the removed items
		 * @throws IndexOutOfBoundsException in case the indexes are out of bounds
		 */
		List<T> remove(int fromIndex, int toIndex);


		/**
		 * Sorts the included items using this {@link Sort} instance, preserving the selection.
		 * @see FilterModel#sort()
		 */
		void sort();

		/**
		 * Provides a way to respond to changes to the included items.
		 * <p>
		 * The index ranges reported are <b>both indices inclusive</b>, matching the standard
		 * table-model {@code fireTableRowsInserted/Updated/Deleted} contract.
		 */
		interface ItemsListener {

			/**
			 * Called when included items are inserted
			 * @param firstIndex the first index, inclusive
			 * @param lastIndex the last index, inclusive
			 */
			void inserted(int firstIndex, int lastIndex);

			/**
			 * Called when included items are updated
			 * @param firstIndex the first index, inclusive
			 * @param lastIndex the last index, inclusive
			 */
			void updated(int firstIndex, int lastIndex);

			/**
			 * Called when included items are deleted
			 * @param firstIndex the first index, inclusive
			 * @param lastIndex the last index, inclusive
			 */
			void deleted(int firstIndex, int lastIndex);
		}
	}

	/**
	 * <p>The excluded items, the ones not passing the {@link IncludePredicate}.
	 * <p>Notifications are delivered once a mutation has completed and the selection has been
	 * restored, and once per mutation, see {@link IncludedItems}.
	 * @param <T> the item type
	 */
	interface ExcludedItems<T> extends Observable<Collection<T>> {

		/**
		 * Returns an unmodifiable snapshot, stable and safe to iterate; it does not reflect subsequent changes
		 * to the model.
		 * @return the excluded items or an empty collection in case of no excluded items
		 */
		@Override
		Collection<T> get();

		/**
		 * Returns true if the given item is excluded.
		 * @param item the item
		 * @return true if the item is excluded
		 */
		boolean contains(T item);

		/**
		 * @return the number of excluded items
		 */
		int size();
	}

	/**
	 * Provides the items of a model, in two steps: what a fetch is based on is read where it lives,
	 * and the fetch performed where it may take its time.
	 * <p>{@link #prepare()} is called by each {@link Refresher#refresh()}, on the thread calling it, the UI thread as a rule,
	 * which is where a model, a selection or a value the fetch depends on is read. The supplier it returns performs the fetch,
	 * on a background thread when refreshing asynchronously, using what was prepared in place of reading it again.
	 * <p>A result is that of the fetch last prepared, a refresh superseded by another having its result discarded.
	 * <p>A plain {@link Supplier}, see {@link Refresher.Builder#items(Supplier)}, reads what it reads when the fetch runs.
	 * An {@link ItemSource} is for a fetch which is to be based on things as they were when the refresh was asked for,
	 * or on several things read at one moment: a fetch may run some time after it was asked for, a refresh under way
	 * or a {@link Refresher#delay()} holding it up.
	 * @param <T> the type of items
	 */
	interface ItemSource<T> {

		/**
		 * Prepares a fetch, on the thread refreshing.
		 * @return the supplier of the items, performing the fetch, called again in case the refresh is restarted, see
		 * {@link Refresher#restart()}
		 */
		Supplier<Collection<T>> prepare();
	}

	/**
	 * Handles refreshing data for a {@link FilterModel}.
	 * @param <T> the type of items produced by this {@link Refresher}
	 */
	interface Refresher<T> {

		/**
		 * Sometimes we'd like to be able to refresh one or more models and perform some action on
		 * the refreshed data, after the refresh has finished, such as selecting a particular item or such.
		 * This is quite difficult to achieve with asynchronous refresh enabled, so here's a way to temporarily
		 * disable asynchronous refresh, for a more predictable behaviour.
		 * @return the {@link State} controlling whether asynchronous refreshing is enabled
		 * @see #ASYNC
		 */
		State async();

		/**
		 * <p>Controls how long an asynchronous refresh waits before it starts, in milliseconds, zero by default.
		 * <p>A refresh arriving during the wait replaces the one waiting, so a burst of them results in a single
		 * fetch, once they stop. Without it a burst results in two, see {@link #refresh()}: the first, whose result
		 * is discarded, and the last, once the first has ended.
		 * <p>Read when the refresh is requested, so changing it leaves one already waiting alone. Ignored by a
		 * synchronous refresh, which exists to be immediate and predictable.
		 * @return the {@link Value} controlling the refresh delay in milliseconds
		 * @see #REFRESH_DELAY
		 */
		Value<Integer> delay();

		/**
		 * <p>Changes to this state are triggered on the UI thread when refreshed asynchronously,
		 * otherwise on the calling thread (see {@link #refresh()}).
		 * <p>Active from the moment a refresh is requested, so it covers the {@link #delay()} wait as well as
		 * the fetch, and stays active across a burst rather than flickering between them.
		 * @return an observable indicating that a refresh is in progress
		 */
		ObservableState active();

		/**
		 * <p>This event is triggered on the UI thread when refreshed asynchronously,
		 * otherwise on the calling thread (see {@link #refresh()}).
		 * @return an observer notified with the result after a successful refresh
		 */
		Observer<Collection<T>> result();

		/**
		 * @return an observer notified on an exception during refresh
		 */
		Observer<Exception> exception();

		/**
		 * <p>Refreshes the data. Async refresh is performed when it is enabled ({@link #async()}) and this method is called
		 * where a dispatch context is bound, the UI thread on UI platforms.
		 * <p>An {@link ItemSource} is prepared here, on the calling thread, before this method returns, whether the fetch
		 * is then performed in the background or not and whether or not it waits out a {@link #delay()}: what the fetch is
		 * based on may be changed once this method returns, without affecting it. A prepare which throws is a failed refresh,
		 * {@link #exception()} being notified and the exception handler called, see {@link Builder#onException(Consumer)},
		 * a refresh already under way carrying on.
		 * <p>One asynchronous fetch runs at a time. A refresh asked for during one starts when that one ends, replacing
		 * any already waiting, so a burst of them leaves no fetches queued on the connection behind the last.
		 * <p>Note that a refresh superseded by a subsequent refresh invokes no callbacks, whether it was
		 * already fetching or still waiting, and whichever path the refresh that superseded it took - a synchronous
		 * refresh supersedes an asynchronous one in flight, or waiting, without waiting for it.
		 * <p>A {@link Refresher} without an items supplier does nothing here: no fetch, no callbacks, no
		 * {@link #result()} event, and {@link #active()} never activates. That is an ordinary model rather
		 * than a mis-built one - a {@link is.codion.common.model.component.combobox.FilterComboBoxModel}
		 * built from a fixed collection has nothing to refresh from.
		 * @see #active()
		 * @see #result()
		 * @see #exception()
		 * @see #async()
		 */
		void refresh();

		/**
		 * <p>Refreshes the data. Async refresh is performed when it is enabled ({@link #async()}) and this method is called
		 * where a dispatch context is bound, the UI thread on UI platforms.
		 * <p>An {@link ItemSource} is prepared here, on the calling thread, before this method returns, whether the fetch
		 * is then performed in the background or not and whether or not it waits out a {@link #delay()}: what the fetch is
		 * based on may be changed once this method returns, without affecting it. A prepare which throws is a failed refresh,
		 * {@link #exception()} being notified and the exception handler called, see {@link Builder#onException(Consumer)},
		 * a refresh already under way carrying on.
		 * <p>One asynchronous fetch runs at a time. A refresh asked for during one starts when that one ends, replacing
		 * any already waiting, so a burst of them leaves no fetches queued on the connection behind the last.
		 * <p>Note that a refresh superseded by a subsequent refresh invokes no callbacks, whether it was
		 * already fetching or still waiting, and whichever path the refresh that superseded it took - a synchronous
		 * refresh supersedes an asynchronous one in flight, or waiting, without waiting for it.
		 * <p>A {@link Refresher} without an items supplier does nothing here: no fetch, no callbacks, no
		 * {@link #result()} event, and {@link #active()} never activates. That is an ordinary model rather
		 * than a mis-built one - a {@link is.codion.common.model.component.combobox.FilterComboBoxModel}
		 * built from a fixed collection has nothing to refresh from.
		 * @param onResult called with the result after a successful refresh (on the UI thread when refreshed asynchronously)
		 * @see #active()
		 * @see #result()
		 * @see #exception()
		 * @see #async()
		 */
		void refresh(Consumer<Collection<T>> onResult);

		/**
		 * Fetches again for the asynchronous refresh under way, if any, what it is based on having changed since it was fetched,
		 * a row having been inserted for example, which the refresh would otherwise undo.
		 * <p>The fetch is the one already prepared, see {@link ItemSource}, and the callbacks called are those of the refresh
		 * restarted. As when superseded, the fetch running is left to finish, its result discarded, see {@link #refresh()}.
		 * A refresh restarted again and again does not finish until that stops.
		 * <p>Does nothing in case no asynchronous refresh is under way, nor where no dispatch context is bound, on a background
		 * thread for example, the refresh under way then carrying on.
		 */
		void restart();

		/**
		 * @param <T> the item type
		 * @return a new {@link Builder} instance
		 */
		static <T> Builder<T> builder() {
			return new DefaultRefresher.DefaultBuilder<>();
		}

		/**
		 * Builds a {@link Refresher}.
		 * @param <T> the item type
		 */
		interface Builder<T> {

			/**
			 * Specifies the items in one step: the supplier is called on a background thread when refreshing asynchronously,
			 * and what it reads it reads then. A fetch to be based on things as they were when the refresh was asked for
			 * is given as an {@link ItemSource}, which reads them when prepared, see {@link #source(ItemSource)}.
			 * Replaces any item source.
			 * @param items supplies the items during refresh, null for a {@link Refresher} which does nothing
			 * @return this builder instance
			 */
			Builder<T> items(@Nullable Supplier<Collection<T>> items);

			/**
			 * Specifies the items in two steps, replacing any {@link #items(Supplier) items supplier}.
			 * <p>The source is prepared by each refresh, on the thread refreshing, see {@link ItemSource}. The supplier it returns
			 * is called on a background thread when refreshing asynchronously, one call at a time, see
			 * {@link Refresher#refresh()}. A refresh superseded by another one has its result discarded, but it is not
			 * interrupted, as that can destroy a database connection, see
			 * {@link Worker.Builder#interruptible(boolean)}. So the supplier runs to completion, and
			 * so does whatever it is waiting on - a query, a request to a remote backend - and the refresh superseding it
			 * starts once it has. A supplier which never returns holds up every later asynchronous refresh. Give the
			 * refresher a {@link Refresher#delay()} where a superseded refresh should not start in the first place.
			 * <p>An exception from preparing is handled as one from the supplier, see {@link #onException(Consumer)}.
			 * <p>A supplier throwing a {@link is.codion.common.model.CancelException} cancels the refresh when refreshing
			 * asynchronously, which then ends without any callbacks. A synchronous one fails as with any other exception.
			 * @param source the source of the items, null for a {@link Refresher} which does nothing
			 * @return this builder instance
			 */
			Builder<T> source(@Nullable ItemSource<T> source);

			/**
			 * @param onResult called with the result on each successful refresh, typically to replace the model items
			 * @return this builder instance
			 */
			Builder<T> onResult(@Nullable Consumer<Collection<T>> onResult);

			/**
			 * @param onException called in case of a failed refresh, rethrows by default
			 * @return this builder instance
			 */
			Builder<T> onException(@Nullable Consumer<Exception> onException);

			/**
			 * @return a new {@link Refresher} instance
			 */
			Refresher<T> build();
		}
	}

	/**
	 * Implements the sorting for a {@link FilterModel}
	 * @param <T> the model item type
	 */
	interface Sort<T> extends Comparator<T> {

		/**
		 * @return true if sorting is active
		 */
		boolean sorted();

		/**
		 * @return an observer notified each time the sorting changes, the event data indicating whether the sort is active
		 */
		Observer<Boolean> observer();
	}
}
