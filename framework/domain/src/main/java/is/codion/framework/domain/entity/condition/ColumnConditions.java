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
package is.codion.framework.domain.entity.condition;

import is.codion.framework.domain.entity.attribute.Column;

import org.jspecify.annotations.Nullable;

import java.util.Collection;

import static java.util.Objects.requireNonNull;

/**
 * Creates {@link ColumnCondition}s and {@link ColumnSubqueryCondition}s.
 * <p>An 'in' or 'notIn' condition requires at least one value, an empty collection is refused with an
 * {@link IllegalArgumentException}. Where the values may be empty the caller decides what none means,
 * typically no rows for 'in', without a query, and no condition for 'notIn'.
 * <p>In the pattern of a 'like' or 'notLike' condition {@code %} stands for any number of characters, none included,
 * and {@code _} for a single one. {@code !} is the escape character: {@code !%}, {@code !_} and {@code !!} are the
 * characters themselves, and a {@code !} followed by anything else is refused with an {@link IllegalArgumentException}.
 * Every other character is itself, a backslash and a bracket included, on every database but SQL Server,
 * where an opening bracket starts a set of characters. See {@link #escape(String)} for a value to be found as it is,
 * and {@link #pattern(String)} for text as typed, {@code %} its one wildcard.
 * @param <T> the attribute value type
 */
public sealed interface ColumnConditions<T> permits DefaultColumnConditions, Column {

	/**
	 * Returns an 'equalTo' {@link ColumnCondition} or 'isNull' in case {@code value} is null.
	 * @param value the value to use in the condition
	 * @return a {@link ColumnCondition}
	 */
	ColumnCondition<T> equalTo(@Nullable T value);

	/**
	 * Returns a 'notEqualTo' {@link ColumnCondition} or 'isNotNull' in case {@code value} is null.
	 * @param value the value to use in the condition
	 * @return a {@link ColumnCondition}
	 */
	ColumnCondition<T> notEqualTo(@Nullable T value);

	/**
	 * Returns a case-insensitive 'equalTo' {@link ColumnCondition} or 'isNull' in case {@code value} is null.
	 * @param value the value to use in the condition
	 * @return a {@link ColumnCondition}
	 */
	ColumnCondition<String> equalToIgnoreCase(@Nullable String value);

	/**
	 * Returns a case-insensitive 'equalTo' {@link ColumnCondition} or 'isNull' in case {@code value} is null.
	 * @param value the value to use in the condition
	 * @return a {@link ColumnCondition}
	 */
	ColumnCondition<Character> equalToIgnoreCase(@Nullable Character value);

	/**
	 * Returns a case-insensitive 'notEqualTo' {@link ColumnCondition} or 'isNotNull' in case {@code value} is null.
	 * @param value the value to use in the condition
	 * @return a {@link ColumnCondition}
	 */
	ColumnCondition<String> notEqualToIgnoreCase(@Nullable String value);

	/**
	 * Returns a case-insensitive 'notEqualTo' {@link ColumnCondition} or 'isNotNull' in case {@code value} is null.
	 * @param value the value to use in the condition
	 * @return a {@link ColumnCondition}
	 */
	ColumnCondition<Character> notEqualToIgnoreCase(@Nullable Character value);

	/**
	 * Returns a 'like' {@link ColumnCondition} or 'isNull' in case {@code value} is null.
	 * @param value the pattern, with {@code %} and {@code _} as wildcards and {@code !} as the escape character
	 * @return a {@link ColumnCondition}
	 * @throws IllegalArgumentException in case of a {@code !} which is not followed by {@code %}, {@code _} or {@code !}
	 * @see #escape(String)
	 * @see #pattern(String)
	 */
	ColumnCondition<String> like(@Nullable String value);

	/**
	 * Returns a 'notLike' {@link ColumnCondition} or 'isNotNull' in case {@code value} is null.
	 * @param value the pattern, with {@code %} and {@code _} as wildcards and {@code !} as the escape character
	 * @return a {@link ColumnCondition}
	 * @throws IllegalArgumentException in case of a {@code !} which is not followed by {@code %}, {@code _} or {@code !}
	 * @see #escape(String)
	 * @see #pattern(String)
	 */
	ColumnCondition<String> notLike(@Nullable String value);

	/**
	 * Returns a case-insensitive 'like' {@link ColumnCondition} or 'isNull' in case {@code value} is null.
	 * @param value the pattern, with {@code %} and {@code _} as wildcards and {@code !} as the escape character
	 * @return a {@link ColumnCondition}
	 * @throws IllegalArgumentException in case of a {@code !} which is not followed by {@code %}, {@code _} or {@code !}
	 * @see #escape(String)
	 * @see #pattern(String)
	 */
	ColumnCondition<String> likeIgnoreCase(@Nullable String value);

	/**
	 * Returns a case-insensitive 'notLike' {@link ColumnCondition} or 'isNotNull' in case {@code value} is null.
	 * @param value the pattern, with {@code %} and {@code _} as wildcards and {@code !} as the escape character
	 * @return a {@link ColumnCondition}
	 * @throws IllegalArgumentException in case of a {@code !} which is not followed by {@code %}, {@code _} or {@code !}
	 * @see #escape(String)
	 * @see #pattern(String)
	 */
	ColumnCondition<String> notLikeIgnoreCase(@Nullable String value);

	/**
	 * Returns an 'in' {@link ColumnCondition}.
	 * @param values the values to use in the condition
	 * @return a {@link ColumnCondition}
	 * @throws NullPointerException in case {@code values} is null or contains a null value
	 * @throws IllegalArgumentException in case {@code values} is empty
	 */
	ColumnCondition<T> in(T... values);

	/**
	 * Returns a 'notIn' {@link ColumnCondition}.
	 * @param values the values to use in the condition
	 * @return a {@link ColumnCondition}
	 * @throws NullPointerException in case {@code values} is null or contains a null value
	 * @throws IllegalArgumentException in case {@code values} is empty
	 */
	ColumnCondition<T> notIn(T... values);

	/**
	 * Returns an 'in' {@link ColumnCondition}.
	 * @param values the values to use in the condition
	 * @return a {@link ColumnCondition}
	 * @throws NullPointerException in case {@code values} is null or contains a null value
	 * @throws IllegalArgumentException in case {@code values} is empty
	 */
	ColumnCondition<T> in(Collection<? extends T> values);

	/**
	 * Returns a 'notIn' {@link ColumnCondition}.
	 * @param values the values to use in the condition
	 * @return a {@link ColumnCondition}
	 * @throws NullPointerException in case {@code values} is null or contains a null value
	 * @throws IllegalArgumentException in case {@code values} is empty
	 */
	ColumnCondition<T> notIn(Collection<? extends T> values);

	/**
	 * Returns a condition specifying the values found in the given column.
	 * @param source the column providing the values
	 * @return a {@link ColumnSubqueryCondition}
	 * @see #in(Column, Condition)
	 */
	default ColumnSubqueryCondition<T> in(Column<T> source) {
		return in(source, Condition.all(requireNonNull(source).entityType()));
	}

	/**
	 * Returns a condition specifying the values not found in the given column.
	 * @param source the column providing the values
	 * @return a {@link ColumnSubqueryCondition}
	 * @see #notIn(Column, Condition)
	 */
	default ColumnSubqueryCondition<T> notIn(Column<T> source) {
		return notIn(source, Condition.all(requireNonNull(source).entityType()));
	}

	/**
	 * Returns a condition specifying the values found in the given column, in the rows the given condition applies to, as
	 * {@link #in(Collection)} does given those values, without selecting them first.
	 * <p>The values are compared as the database holds them, no {@link Column.Converter} involved.
	 * @param source the column providing the values
	 * @param condition the condition specifying the rows providing the values
	 * @return a {@link ColumnSubqueryCondition}
	 * @throws IllegalArgumentException in case the condition is based on another entity type than the column
	 */
	ColumnSubqueryCondition<T> in(Column<T> source, Condition condition);

	/**
	 * Returns a condition specifying the values not found in the given column, in the rows the given condition applies to.
	 * <p>A null value is not included, see {@link #isNull()}, and those in the given column are disregarded.
	 * <p>The values are compared as the database holds them, no {@link Column.Converter} involved.
	 * @param source the column providing the values
	 * @param condition the condition specifying the rows providing the values
	 * @return a {@link ColumnSubqueryCondition}
	 * @throws IllegalArgumentException in case the condition is based on another entity type than the column
	 */
	ColumnSubqueryCondition<T> notIn(Column<T> source, Condition condition);

	/**
	 * Returns a case-insensitive 'in' {@link ColumnCondition}, for a String or Character based column.
	 * @param values the values to use in the condition
	 * @return a {@link ColumnCondition}
	 * @throws NullPointerException in case {@code values} is null or contains a null value
	 * @throws IllegalArgumentException in case {@code values} is empty
	 * @throws IllegalStateException in case the column is neither String nor Character based
	 */
	ColumnCondition<T> inIgnoreCase(T... values);

	/**
	 * Returns a case-insensitive 'notIn' {@link ColumnCondition}, for a String or Character based column.
	 * @param values the values to use in the condition
	 * @return a {@link ColumnCondition}
	 * @throws NullPointerException in case {@code values} is null or contains a null value
	 * @throws IllegalArgumentException in case {@code values} is empty
	 * @throws IllegalStateException in case the column is neither String nor Character based
	 */
	ColumnCondition<T> notInIgnoreCase(T... values);

	/**
	 * Returns a case-insensitive 'in' {@link ColumnCondition}, for a String or Character based column.
	 * @param values the values to use in the condition
	 * @return a {@link ColumnCondition}
	 * @throws NullPointerException in case {@code values} is null or contains a null value
	 * @throws IllegalArgumentException in case {@code values} is empty
	 * @throws IllegalStateException in case the column is neither String nor Character based
	 */
	ColumnCondition<T> inIgnoreCase(Collection<? extends T> values);

	/**
	 * Returns a case-insensitive 'notIn' {@link ColumnCondition}, for a String or Character based column.
	 * @param values the values to use in the condition
	 * @return a {@link ColumnCondition}
	 * @throws NullPointerException in case {@code values} is null or contains a null value
	 * @throws IllegalArgumentException in case {@code values} is empty
	 * @throws IllegalStateException in case the column is neither String nor Character based
	 */
	ColumnCondition<T> notInIgnoreCase(Collection<? extends T> values);

	/**
	 * Returns a 'lessThan' {@link ColumnCondition}.
	 * @param upper the upper bound
	 * @return a {@link ColumnCondition}
	 * @throws IllegalArgumentException in case {@code upper} is null
	 */
	ColumnCondition<T> lessThan(T upper);

	/**
	 * Returns a 'lessThanOrEqualTo' {@link ColumnCondition}.
	 * @param upper the upper bound
	 * @return a {@link ColumnCondition}
	 * @throws IllegalArgumentException in case {@code upper} is null
	 */
	ColumnCondition<T> lessThanOrEqualTo(T upper);

	/**
	 * Returns a 'greaterThan' {@link ColumnCondition}.
	 * @param lower the lower bound
	 * @return a {@link ColumnCondition}
	 * @throws IllegalArgumentException in case {@code lower} is null
	 */
	ColumnCondition<T> greaterThan(T lower);

	/**
	 * Returns a 'greaterThanOrEqualTo' {@link ColumnCondition}.
	 * @param lower the lower bound
	 * @return a {@link ColumnCondition}
	 * @throws IllegalArgumentException in case {@code lower} is null
	 */
	ColumnCondition<T> greaterThanOrEqualTo(T lower);

	/**
	 * Returns a 'betweenExclusive' {@link ColumnCondition}.
	 * @param lower the lower bound
	 * @param upper the upper bound
	 * @return a {@link ColumnCondition}
	 * @throws IllegalArgumentException in case either {@code lower} or {@code upper} is null
	 */
	ColumnCondition<T> betweenExclusive(T lower, T upper);

	/**
	 * Returns a 'between' {@link ColumnCondition}.
	 * @param lower the lower bound
	 * @param upper the upper bound
	 * @return a {@link ColumnCondition}
	 * @throws IllegalArgumentException in case either {@code lower} or {@code upper} is null
	 */
	ColumnCondition<T> between(T lower, T upper);

	/**
	 * Returns a 'notBetweenExclusive' {@link ColumnCondition}.
	 * @param lower the lower bound
	 * @param upper the upper bound
	 * @return a {@link ColumnCondition}
	 * @throws IllegalArgumentException in case either {@code lower} or {@code upper} is null
	 */
	ColumnCondition<T> notBetweenExclusive(T lower, T upper);

	/**
	 * Returns a 'notBetween' {@link ColumnCondition}.
	 * @param lower the lower bound
	 * @param upper the upper bound
	 * @return a {@link ColumnCondition}
	 * @throws IllegalArgumentException in case either {@code lower} or {@code upper} is null
	 */
	ColumnCondition<T> notBetween(T lower, T upper);

	/**
	 * Returns an 'isNull' {@link ColumnCondition}.
	 * @return a {@link ColumnCondition}
	 */
	ColumnCondition<T> isNull();

	/**
	 * Returns an 'isNotNull' {@link ColumnCondition}.
	 * @return a {@link ColumnCondition}
	 */
	ColumnCondition<T> isNotNull();

	/**
	 * Instantiates a new {@link ColumnConditions} instance
	 * <p>Used by {@link Column}, which provides these conditions itself, applications create them from the column.
	 * @param column the column
	 * @param <T> the column type
	 * @return a new {@link ColumnConditions} instance
	 */
	static <T> ColumnConditions<T> conditions(Column<T> column) {
		return new DefaultColumnConditions<>(column);
	}

	/**
	 * Escapes the characters which have a meaning in the pattern of a 'like' condition, {@code %}, {@code _} and {@code !},
	 * the result being a pattern for the given value as it is, to which wildcards can be added:
	 * {@code like("%" + escape(value) + "%")} for the rows containing the value.
	 * @param value the value to escape
	 * @return the value with {@code %}, {@code _} and {@code !} escaped
	 * @see #like(String)
	 * @see #pattern(String)
	 */
	static String escape(String value) {
		return SingleValueColumnCondition.escape(value);
	}

	/**
	 * Returns the pattern for text as typed, {@code %} its one wildcard and every other character itself, {@code _} and {@code !}
	 * escaped, as the condition models and the search model of the framework have it: {@code like(pattern("100%"))} for the rows
	 * starting with {@code 100}, and {@code like(pattern("a_c"))} for the rows equal to {@code a_c}.
	 * @param text the text, {@code %} standing for any number of characters
	 * @return a pattern for the text, with {@code _} and {@code !} escaped
	 * @see #like(String)
	 * @see #escape(String)
	 */
	static String pattern(String text) {
		return SingleValueColumnCondition.pattern(text);
	}
}
