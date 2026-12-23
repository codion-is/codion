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
 * Copyright (c) 2023 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity.attribute;

import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.condition.ColumnCondition;
import is.codion.framework.domain.entity.condition.ColumnSubqueryCondition;
import is.codion.framework.domain.entity.condition.Condition;

import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;

import static is.codion.framework.domain.entity.condition.ColumnConditions.conditions;
import static java.util.Objects.requireNonNull;

final class DefaultColumn<T> implements Column<T>, Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private final AttributeIdentity<T> identity;

	DefaultColumn(String name, Class<T> type, EntityType entityType) {
		this.identity = new AttributeIdentity<>(name, type, entityType);
	}

	@Override
	public DataType<T> type() {
		return identity.type();
	}

	@Override
	public String name() {
		return identity.name();
	}

	@Override
	public EntityType entityType() {
		return identity.entityType();
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof DefaultColumn)) {
			return false;
		}
		DefaultColumn<?> that = (DefaultColumn<?>) object;

		return identity.equals(that.identity);
	}

	@Override
	public int hashCode() {
		return identity.hashCode();
	}

	@Override
	public String toString() {
		return identity.toString();
	}

	@Override
	public ColumnDefiner<T> as() {
		return new DefaultColumnDefiner<>(this);
	}

	@Override
	public ColumnDefinition.Builder<T, ?> as(ColumnTemplate<T> template) {
		return requireNonNull(template).apply(this);
	}

	@Override
	public ColumnCondition<T> equalTo(@Nullable T value) {
		return conditions(this).equalTo(value);
	}

	@Override
	public ColumnCondition<T> notEqualTo(@Nullable T value) {
		return conditions(this).notEqualTo(value);
	}

	@Override
	public ColumnCondition<String> equalToIgnoreCase(@Nullable String value) {
		return conditions(this).equalToIgnoreCase(value);
	}

	@Override
	public ColumnCondition<Character> equalToIgnoreCase(@Nullable Character value) {
		return conditions(this).equalToIgnoreCase(value);
	}

	@Override
	public ColumnCondition<String> notEqualToIgnoreCase(@Nullable String value) {
		return conditions(this).notEqualToIgnoreCase(value);
	}

	@Override
	public ColumnCondition<Character> notEqualToIgnoreCase(@Nullable Character value) {
		return conditions(this).notEqualToIgnoreCase(value);
	}

	@Override
	public ColumnCondition<String> like(@Nullable String value) {
		return conditions(this).like(value);
	}

	@Override
	public ColumnCondition<String> notLike(@Nullable String value) {
		return conditions(this).notLike(value);
	}

	@Override
	public ColumnCondition<String> likeIgnoreCase(@Nullable String value) {
		return conditions(this).likeIgnoreCase(value);
	}

	@Override
	public ColumnCondition<String> notLikeIgnoreCase(@Nullable String value) {
		return conditions(this).notLikeIgnoreCase(value);
	}

	@Override
	public ColumnCondition<T> in(T... values) {
		return conditions(this).in(values);
	}

	@Override
	public ColumnCondition<T> notIn(T... values) {
		return conditions(this).notIn(values);
	}

	@Override
	public ColumnCondition<T> in(Collection<? extends T> values) {
		return conditions(this).in(values);
	}

	@Override
	public ColumnCondition<T> notIn(Collection<? extends T> values) {
		return conditions(this).notIn(values);
	}

	@Override
	public ColumnSubqueryCondition<T> in(Column<T> source, Condition condition) {
		return conditions(this).in(source, condition);
	}

	@Override
	public ColumnSubqueryCondition<T> notIn(Column<T> source, Condition condition) {
		return conditions(this).notIn(source, condition);
	}

	@Override
	public ColumnCondition<T> inIgnoreCase(T... values) {
		return conditions(this).inIgnoreCase(values);
	}

	@Override
	public ColumnCondition<T> notInIgnoreCase(T... values) {
		return conditions(this).notInIgnoreCase(values);
	}

	@Override
	public ColumnCondition<T> inIgnoreCase(Collection<? extends T> values) {
		return conditions(this).inIgnoreCase(values);
	}

	@Override
	public ColumnCondition<T> notInIgnoreCase(Collection<? extends T> values) {
		return conditions(this).notInIgnoreCase(values);
	}

	@Override
	public ColumnCondition<T> lessThan(T upper) {
		return conditions(this).lessThan(upper);
	}

	@Override
	public ColumnCondition<T> lessThanOrEqualTo(T upper) {
		return conditions(this).lessThanOrEqualTo(upper);
	}

	@Override
	public ColumnCondition<T> greaterThan(T lower) {
		return conditions(this).greaterThan(lower);
	}

	@Override
	public ColumnCondition<T> greaterThanOrEqualTo(T lower) {
		return conditions(this).greaterThanOrEqualTo(lower);
	}

	@Override
	public ColumnCondition<T> betweenExclusive(T lower, T upper) {
		return conditions(this).betweenExclusive(lower, upper);
	}

	@Override
	public ColumnCondition<T> between(T lower, T upper) {
		return conditions(this).between(lower, upper);
	}

	@Override
	public ColumnCondition<T> notBetweenExclusive(T lower, T upper) {
		return conditions(this).notBetweenExclusive(lower, upper);
	}

	@Override
	public ColumnCondition<T> notBetween(T lower, T upper) {
		return conditions(this).notBetween(lower, upper);
	}

	@Override
	public ColumnCondition<T> isNull() {
		return conditions(this).isNull();
	}

	@Override
	public ColumnCondition<T> isNotNull() {
		return conditions(this).isNotNull();
	}

	static final class DefaultColumnDefiner<T> implements ColumnDefiner<T> {

		private final Column<T> column;

		private DefaultColumnDefiner(Column<T> column) {
			this.column = column;
		}

		@Override
		public <B extends ColumnDefinition.Builder<T, B>> ColumnDefinition.Builder<T, B> column() {
			return new DefaultColumnDefinition.DefaultColumnDefinitionBuilder<>(column);
		}

		@Override
		public <B extends ColumnDefinition.Builder<T, B>> ColumnDefinition.Builder<T, B> primaryKey() {
			return new DefaultColumnDefinition.DefaultColumnDefinitionBuilder<>(column, 0);
		}

		@Override
		public <B extends ColumnDefinition.Builder<T, B>> ColumnDefinition.Builder<T, B> primaryKey(int index) {
			if (index < 0) {
				throw new IllegalArgumentException("Primary key index must be at least 0: " + column);
			}

			return new DefaultColumnDefinition.DefaultColumnDefinitionBuilder<>(column, index);
		}

		@Override
		public <B extends ColumnDefinition.Builder<T, B>> ColumnDefinition.Builder<T, B> subquery(String subquery) {
			return new DefaultColumnDefinition.DefaultSubqueryColumnDefinitionBuilder<>(column, subquery);
		}

		@Override
		public <B extends ColumnDefinition.Builder<T, B>> ColumnDefinition.Builder<T, B> subquery(ForeignKey foreignKey, Column<T> value) {
			return new DefaultColumnDefinition.DefaultSubqueryColumnDefinitionBuilder<>(column, foreignKey, value);
		}
	}
}
