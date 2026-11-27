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
package is.codion.common.reactive.value;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;

/**
 * <p>An observable wrapper for one or more values.
 * <p><b>Thread Safety:</b> Unlike {@link Value}, a {@link ValueCollection} can be modified from more than one thread.
 * Each change is atomic, made and notified while holding the collection's lock, so changes take turns, none lost,
 * notified in the order they were made. Reading the collection takes no lock, never waiting for a change being
 * notified. Listeners run on the thread making the change, so a listener must not wait for another thread changing
 * the same collection, which waits for it in turn. A {@link #link(Value) link} is not atomic across threads, so two
 * linked collections changed from two threads at once can lose a change.
 * @param <T> the value type
 * @param <C> the collection type
 * @see ValueSet
 * @see ValueList
 */
public interface ValueCollection<T, C extends Collection<T>> extends Value<C>, ObservableValueCollection<T, C> {

	@Override
	C get();

	@Override
	default boolean isNullable() {
		return false;
	}

	/**
	 * Sets the values.
	 * @param values the values to set
	 */
	void set(@Nullable Collection<? extends T> values);

	/**
	 * Adds a value to this {@link ValueCollection} instance.
	 * @param value the value to add
	 * @return true if the value was added
	 * @see Collection#add(Object)
	 */
	boolean add(@Nullable T value);

	/**
	 * Adds the given values to this {@link ValueCollection} instance.
	 * @param values the values to add
	 * @return true if a value was added
	 * @see Collection#addAll(Collection)
	 */
	boolean addAll(T... values);

	/**
	 * Adds the given values to this {@link ValueCollection} instance.
	 * @param values the values to add
	 * @return true if a value was added
	 * @see Collection#addAll(Collection)
	 */
	boolean addAll(Collection<? extends T> values);

	/**
	 * Removes a single instance of the given value from this {@link ValueCollection} instance.
	 * @param value the value to remove
	 * @return true if the value was removed
	 * @see Collection#remove(Object)
	 */
	boolean remove(@Nullable T value);

	/**
	 * Removes the given values from this {@link ValueCollection} instance.
	 * @param values the values to remove
	 * @return true if a value was removed
	 * @see Collection#removeAll(Collection)
	 */
	boolean removeAll(T... values);

	/**
	 * Removes the given values from this {@link ValueCollection} instance.
	 * @param values the values to remove
	 * @return true if a value was removed
	 * @see Collection#removeAll(Collection)
	 */
	boolean removeAll(Collection<? extends T> values);

	/**
	 * Returns a {@link Value} instance based on this {@link ValueCollection}.
	 * <p>Note that setting this value causes the underlying {@link ValueCollection} to contain only
	 * that single value and setting this value to null clears the {@link ValueCollection}.
	 * <p>This value consistently returns the first value from the
	 * underlying {@link ValueCollection} in case it is sequenced and contains multiple items.
	 * @return a single item value based on this {@link ValueCollection} instance
	 */
	Value<T> value();

	/**
	 * @return the values or an empty Optional if the collection is empty.
	 */
	@Override
	Optional<C> optional();

	/**
	 * Returns an {@link ObservableValueCollection} notified each time this value changes.
	 * @return an {@link ObservableValueCollection} for this value
	 */
	@Override
	ObservableValueCollection<T, C> observable();

	/**
	 * <p>Sorts the items according to the given comparator, notifying observers if the order changed,
	 * or in any case, once, for a value notifying each time it is set.
	 * <p>Note that the underlying collection may not preserve the item order.
	 * Refer to the implementation javadocs for details.
	 * @param comparator the comparator to use to sort
	 * @throws IllegalStateException in case this value is {@link #locked() locked} and the order would change,
	 * a set included, although a set differing only in order is equal
	 */
	void sort(Comparator<? super T> comparator);

	/**
	 * Builds a {@link ValueCollection} instance.
	 * @param <T> the value type
	 * @param <C> the Collection type
	 * @param <B> the builder type
	 */
	interface Builder<T, C extends Collection<T>, B extends Builder<T, C, B>> extends Value.Builder<C, B> {

		/**
		 * Sets the initial value to a copy of the given values. This is the value {@link #value(Object)} sets,
		 * so the last call of the two prevails.
		 * @param values the initial values
		 * @return this builder instance
		 * @throws NullPointerException in case {@code values} is null
		 */
		B values(Collection<? extends T> values);

		/**
		 * @return a new {@link ValueCollection} instance based on this builder
		 */
		ValueCollection<T, C> build();
	}
}
