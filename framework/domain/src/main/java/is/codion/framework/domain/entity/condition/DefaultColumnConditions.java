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
package is.codion.framework.domain.entity.condition;

import is.codion.framework.domain.entity.attribute.Column;

import org.jspecify.annotations.Nullable;

import java.util.Collection;

import static is.codion.common.utilities.Operator.*;
import static java.util.Arrays.asList;
import static java.util.Objects.requireNonNull;

final class DefaultColumnConditions<T> implements ColumnConditions<T> {

	private final Column<T> column;

	DefaultColumnConditions(Column<T> column) {
		this.column = requireNonNull(column);
	}

	@Override
	public ColumnCondition<T> equalTo(@Nullable T value) {
		if (value == null) {
			return isNull();
		}

		return new SingleValueColumnCondition<>(column, value, EQUAL);
	}

	@Override
	public ColumnCondition<T> notEqualTo(@Nullable T value) {
		if (value == null) {
			return isNotNull();
		}

		return new SingleValueColumnCondition<>(column, value, NOT_EQUAL);
	}

	@Override
	public ColumnCondition<String> equalToIgnoreCase(@Nullable String value) {
		if (value == null) {
			return (ColumnCondition<String>) isNull();
		}

		return new SingleValueColumnCondition<>((Column<String>) column, value, EQUAL, false, false);
	}

	@Override
	public ColumnCondition<Character> equalToIgnoreCase(@Nullable Character value) {
		if (value == null) {
			return (ColumnCondition<Character>) isNull();
		}

		return new SingleValueColumnCondition<>((Column<Character>) column, value, EQUAL, false, false);
	}

	@Override
	public ColumnCondition<String> notEqualToIgnoreCase(@Nullable String value) {
		if (value == null) {
			return (ColumnCondition<String>) isNotNull();
		}

		return new SingleValueColumnCondition<>((Column<String>) column, value, NOT_EQUAL, false, false);
	}

	@Override
	public ColumnCondition<Character> notEqualToIgnoreCase(@Nullable Character value) {
		if (value == null) {
			return (ColumnCondition<Character>) isNotNull();
		}

		return new SingleValueColumnCondition<>((Column<Character>) column, value, NOT_EQUAL, false, false);
	}

	@Override
	public ColumnCondition<String> like(@Nullable String value) {
		if (value == null) {
			return (ColumnCondition<String>) isNull();
		}

		return new SingleValueColumnCondition<>((Column<String>) column, value, EQUAL, true, true);
	}

	@Override
	public ColumnCondition<String> notLike(@Nullable String value) {
		if (value == null) {
			return (ColumnCondition<String>) isNotNull();
		}

		return new SingleValueColumnCondition<>((Column<String>) column, value, NOT_EQUAL, true, true);
	}

	@Override
	public ColumnCondition<String> likeIgnoreCase(@Nullable String value) {
		if (value == null) {
			return (ColumnCondition<String>) isNull();
		}

		return new SingleValueColumnCondition<>((Column<String>) column, value, EQUAL, false, true);
	}

	@Override
	public ColumnCondition<String> notLikeIgnoreCase(@Nullable String value) {
		if (value == null) {
			return (ColumnCondition<String>) isNotNull();
		}

		return new SingleValueColumnCondition<>((Column<String>) column, value, NOT_EQUAL, false, true);
	}

	@Override
	public ColumnCondition<T> in(T... values) {
		return in(asList(requireNonNull(values)));
	}

	@Override
	public ColumnCondition<T> notIn(T... values) {
		return notIn(asList(requireNonNull(values)));
	}

	@Override
	public ColumnCondition<T> in(Collection<? extends T> values) {
		return new MultiValueColumnCondition<>(column, values, IN);
	}

	@Override
	public ColumnCondition<T> notIn(Collection<? extends T> values) {
		return new MultiValueColumnCondition<>(column, values, NOT_IN);
	}

	@Override
	public ColumnSubqueryCondition<T> in(Column<T> source, Condition condition) {
		return new DefaultColumnSubqueryCondition<>(column, IN, source, condition);
	}

	@Override
	public ColumnSubqueryCondition<T> notIn(Column<T> source, Condition condition) {
		return new DefaultColumnSubqueryCondition<>(column, NOT_IN, source, condition);
	}

	@Override
	public ColumnCondition<T> inIgnoreCase(T... values) {
		return inIgnoreCase(asList(requireNonNull(values)));
	}

	@Override
	public ColumnCondition<T> notInIgnoreCase(T... values) {
		return notInIgnoreCase(asList(requireNonNull(values)));
	}

	@Override
	public ColumnCondition<T> inIgnoreCase(Collection<? extends T> values) {
		return new MultiValueColumnCondition<>(column, values, IN, false);
	}

	@Override
	public ColumnCondition<T> notInIgnoreCase(Collection<? extends T> values) {
		return new MultiValueColumnCondition<>(column, values, NOT_IN, false);
	}

	@Override
	public ColumnCondition<T> lessThan(T upper) {
		return new SingleValueColumnCondition<>(column, upper, LESS_THAN);
	}

	@Override
	public ColumnCondition<T> lessThanOrEqualTo(T upper) {
		return new SingleValueColumnCondition<>(column, upper, LESS_THAN_OR_EQUAL);
	}

	@Override
	public ColumnCondition<T> greaterThan(T lower) {
		return new SingleValueColumnCondition<>(column, lower, GREATER_THAN);
	}

	@Override
	public ColumnCondition<T> greaterThanOrEqualTo(T lower) {
		return new SingleValueColumnCondition<>(column, lower, GREATER_THAN_OR_EQUAL);
	}

	@Override
	public ColumnCondition<T> betweenExclusive(T lower, T upper) {
		return new DualValueColumnCondition<>(column, lower, upper, BETWEEN_EXCLUSIVE);
	}

	@Override
	public ColumnCondition<T> between(T lower, T upper) {
		return new DualValueColumnCondition<>(column, lower, upper, BETWEEN);
	}

	@Override
	public ColumnCondition<T> notBetweenExclusive(T lower, T upper) {
		return new DualValueColumnCondition<>(column, lower, upper, NOT_BETWEEN_EXCLUSIVE);
	}

	@Override
	public ColumnCondition<T> notBetween(T lower, T upper) {
		return new DualValueColumnCondition<>(column, lower, upper, NOT_BETWEEN);
	}

	@Override
	public ColumnCondition<T> isNull() {
		return new SingleValueColumnCondition<>(column, null, EQUAL);
	}

	@Override
	public ColumnCondition<T> isNotNull() {
		return new SingleValueColumnCondition<>(column, null, NOT_EQUAL);
	}
}
