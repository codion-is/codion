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
 * Copyright (c) 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.db;

import is.codion.framework.db.EntityConnection.Values;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.condition.Condition;

import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.io.Serializable;
import java.util.Optional;
import java.util.OptionalInt;

import static java.util.Objects.requireNonNull;

final class DefaultValues<T> implements Values<T>, Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private final Column<T> column;
	private final Condition where;
	private final Condition having;
	private final @Nullable Boolean distinct;
	private final @Nullable Boolean nulls;
	private final @Nullable OrderBy orderBy;
	private final @Nullable Integer limit;
	private final @Nullable Integer offset;
	private final @Nullable Integer timeout;

	private DefaultValues(DefaultBuilder<T> builder) {
		this.column = builder.column;
		this.where = builder.where;
		this.having = builder.having;
		this.distinct = builder.distinct;
		this.nulls = builder.nulls;
		this.orderBy = builder.orderBy;
		this.limit = builder.limit;
		this.offset = builder.offset;
		this.timeout = builder.timeout;
	}

	@Override
	public Column<T> column() {
		return column;
	}

	@Override
	public Condition where() {
		return where;
	}

	@Override
	public Condition having() {
		return having;
	}

	@Override
	public Optional<Boolean> distinct() {
		return Optional.ofNullable(distinct);
	}

	@Override
	public Optional<Boolean> nulls() {
		return Optional.ofNullable(nulls);
	}

	@Override
	public Optional<OrderBy> orderBy() {
		return Optional.ofNullable(orderBy);
	}

	@Override
	public OptionalInt limit() {
		return limit == null ? OptionalInt.empty() : OptionalInt.of(limit);
	}

	@Override
	public OptionalInt offset() {
		return offset == null ? OptionalInt.empty() : OptionalInt.of(offset);
	}

	@Override
	public OptionalInt timeout() {
		return timeout == null ? OptionalInt.empty() : OptionalInt.of(timeout);
	}

	@Override
	public String toString() {
		return "Values{" +
						"column=" + column +
						", where=" + where +
						", having=" + having +
						", distinct=" + distinct +
						", nulls=" + nulls +
						", orderBy=" + orderBy +
						", limit=" + limit +
						", offset=" + offset +
						", timeout=" + timeout + "}";
	}

	/**
	 * @param values the values
	 * @param <T> the value type
	 * @return the given values with the defaults of {@link EntityConnection#value(Values)} where not specified, the
	 * value in each row, null included, and a limit of two where none is specified, enough to tell one value from more
	 */
	static <T> Values<T> single(Values<T> values) {
		DefaultBuilder<T> builder = new DefaultBuilder<>(values.column());
		builder.where = values.where();
		builder.having = values.having();
		builder.distinct = values.distinct().orElse(false);
		builder.nulls = values.nulls().orElse(true);
		builder.orderBy = values.orderBy().orElse(null);
		builder.limit = values.limit().isPresent() ? values.limit().getAsInt() : 2;
		builder.offset = values.offset().isPresent() ? values.offset().getAsInt() : null;
		builder.timeout = values.timeout().isPresent() ? values.timeout().getAsInt() : null;

		return new DefaultValues<>(builder);
	}

	static final class DefaultBuilder<T> implements Values.Builder<T> {

		private final Column<T> column;

		private Condition where;
		private Condition having;
		private @Nullable Boolean distinct;
		private @Nullable Boolean nulls;
		private @Nullable OrderBy orderBy;
		private @Nullable Integer limit;
		private @Nullable Integer offset;
		private @Nullable Integer timeout;

		DefaultBuilder(Column<T> column) {
			this.column = requireNonNull(column);
			this.where = Condition.all(column.entityType());
			this.having = where;
		}

		@Override
		public Builder<T> where(Condition where) {
			this.where = validate(where, "WHERE");
			return this;
		}

		@Override
		public Builder<T> having(Condition having) {
			this.having = validate(having, "HAVING");
			return this;
		}

		@Override
		public Builder<T> distinct(boolean distinct) {
			this.distinct = distinct;
			return this;
		}

		@Override
		public Builder<T> nulls(boolean nulls) {
			this.nulls = nulls;
			return this;
		}

		@Override
		public Builder<T> orderBy(@Nullable OrderBy orderBy) {
			this.orderBy = orderBy;
			return this;
		}

		@Override
		public Builder<T> limit(@Nullable Integer limit) {
			this.limit = limit;
			return this;
		}

		@Override
		public Builder<T> offset(@Nullable Integer offset) {
			this.offset = offset;
			return this;
		}

		@Override
		public Builder<T> timeout(int timeout) {
			if (timeout < 0) {
				throw new IllegalArgumentException("Query timeout must be greater than or equal to 0");
			}
			this.timeout = timeout;
			return this;
		}

		@Override
		public Values<T> build() {
			if (Boolean.TRUE.equals(distinct) && orderBy != null && orderBy.columns().stream()
							.anyMatch(orderByColumn -> !orderByColumn.column().equals(column))) {
				throw new IllegalStateException("Distinct values of " + column + " can only be ordered by the column itself: " + orderBy);
			}

			return new DefaultValues<>(this);
		}

		private Condition validate(Condition condition, String clause) {
			if (!requireNonNull(condition).entityType().equals(column.entityType())) {
				throw new IllegalArgumentException(clause + " condition entity type " + condition.entityType() +
								" does not match the column entity type " + column.entityType());
			}

			return condition;
		}
	}
}
