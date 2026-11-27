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
 * Copyright (c) 2020 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.reactive.value;

import java.util.Collection;
import java.util.Comparator;
import java.util.Set;

/**
 * <p>An observable wrapper for an ordered Set of values.
 * <p>A factory for {@link ValueSet} instances.
 * <p>Thread-safe, as described in {@link ValueCollection}.
 * <p>This set maintains item ordering and can be sorted via {@link #sort(Comparator)}, which notifies
 * when it changes the order. Note that a reorder is not a change as far as {@link Notify#CHANGED} is
 * concerned, item ordering not factoring into Set equality, so the notification comes from the sort
 * itself rather than from the assignment behind it. For the same reason it does not cross a
 * {@link Value#link(Value) link}: the far end is assigned the sorted collection and holds it from then
 * on, but equality hides the reorder there as well, so its own observers are not notified.</p>
 * @param <T> the value type
 */
public interface ValueSet<T> extends ValueCollection<T, Set<T>> {

	@Override
	ObservableValueSet<T> observable();

	/**
	 * Creates a new empty {@link ValueSet}, using {@link Notify#CHANGED}.
	 * @param <T> the value type
	 * @return a new {@link ValueSet}
	 */
	static <T> ValueSet<T> valueSet() {
		return ValueSet.<T>builder().build();
	}

	/**
	 * Creates a new {@link ValueSet}, using {@link Notify#CHANGED}.
	 * @param values the initial values, may not be null
	 * @param <T> the value type
	 * @return a new {@link ValueSet}
	 * @throws NullPointerException in case {@code values} is null
	 */
	static <T> ValueSet<T> valueSet(Collection<? extends T> values) {
		return ValueSet.<T>builder()
						.values(values)
						.build();
	}

	/**
	 * Creates a new {@link ValueSet.Builder} instance.
	 * @param <T> the value type
	 * @return a new builder
	 */
	static <T> Builder<T> builder() {
		return new DefaultValueSet.DefaultBuilder<T>();
	}

	/**
	 * Builds a {@link ValueSet} instance.
	 * @param <T> the value type
	 */
	interface Builder<T> extends ValueCollection.Builder<T, Set<T>, Builder<T>> {

		/**
		 * @return a new {@link ValueSet} instance based on this builder
		 */
		ValueSet<T> build();
	}
}
