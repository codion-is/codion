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
 * Copyright (c) 2019 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.db;

import is.codion.common.db.database.Database.Lock;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.condition.Condition;

import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

import static java.util.Arrays.asList;
import static java.util.Collections.*;
import static java.util.Objects.requireNonNull;

final class DefaultSelect implements Select, Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private final Condition where;
	private final Condition having;
	private final @Nullable Map<ForeignKey, Integer> foreignKeyReferenceDepths;
	private final Collection<Attribute<?>> attributes;
	private final Collection<Attribute<?>> include;
	private final Collection<Attribute<?>> exclude;
	private final @Nullable OrderBy orderBy;
	private final @Nullable Integer referenceDepth;
	private final @Nullable Lock forUpdate;
	private final @Nullable Integer limit;
	private final @Nullable Integer offset;
	private final @Nullable Integer timeout;

	private DefaultSelect(DefaultBuilder builder) {
		this.where = builder.where;
		this.having = builder.having;
		this.foreignKeyReferenceDepths = builder.foreignKeyReferenceDepths == null ?
						null :
						unmodifiableMap(builder.foreignKeyReferenceDepths);
		this.attributes = builder.attributes;
		this.include = builder.include;
		this.exclude = builder.exclude;
		this.orderBy = builder.orderBy;
		this.referenceDepth = builder.referenceDepth;
		this.forUpdate = builder.forUpdate;
		this.limit = builder.limit;
		this.offset = builder.offset;
		this.timeout = builder.timeout;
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
	public Optional<Lock> forUpdate() {
		return Optional.ofNullable(forUpdate);
	}

	@Override
	public OptionalInt referenceDepth() {
		return referenceDepth == null ? OptionalInt.empty() : OptionalInt.of(referenceDepth);
	}

	@Override
	public OptionalInt referenceDepth(ForeignKey foreignKey) {
		Integer foreignKeyReferenceDepth = foreignKeyReferenceDepths().get(requireNonNull(foreignKey));
		if (foreignKeyReferenceDepth != null) {
			return OptionalInt.of(foreignKeyReferenceDepth);
		}

		return referenceDepth();
	}

	@Override
	public Map<ForeignKey, Integer> foreignKeyReferenceDepths() {
		return foreignKeyReferenceDepths == null ? emptyMap() : foreignKeyReferenceDepths;
	}

	@Override
	public OptionalInt timeout() {
		return timeout == null ? OptionalInt.empty() : OptionalInt.of(timeout);
	}

	@Override
	public Collection<Attribute<?>> attributes() {
		return attributes;
	}

	@Override
	public Collection<Attribute<?>> include() {
		return include;
	}

	@Override
	public Collection<Attribute<?>> exclude() {
		return exclude;
	}

	@Override
	public CopyBuilder copy() {
		return new DefaultCopyBuilder(this);
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof DefaultSelect)) {
			return false;
		}
		DefaultSelect that = (DefaultSelect) object;
		return Objects.equals(forUpdate, that.forUpdate) &&
						Objects.equals(limit,  that.limit) &&
						Objects.equals(offset, that.offset) &&
						where.equals(that.where) &&
						having.equals(that.having) &&
						Objects.equals(foreignKeyReferenceDepths, that.foreignKeyReferenceDepths) &&
						attributes.equals(that.attributes) &&
						include.equals(that.include) &&
						exclude.equals(that.exclude) &&
						Objects.equals(orderBy, that.orderBy) &&
						Objects.equals(referenceDepth, that.referenceDepth);
	}

	@Override
	public int hashCode() {
		return Objects.hash(forUpdate, limit, offset, where, having, foreignKeyReferenceDepths, attributes, include, exclude, orderBy, referenceDepth);
	}

	@Override
	public String toString() {
		return "Select{" +
						"where=" + where +
						", having=" + having +
						", foreignKeyReferenceDepths=" + foreignKeyReferenceDepths +
						", attributes=" + attributes +
						", include=" + include +
						", exclude=" + exclude +
						", orderBy=" + orderBy +
						", referenceDepth=" + referenceDepth +
						", forUpdate=" + forUpdate +
						", limit=" + limit +
						", offset=" + offset +
						", timeout=" + timeout + "}";
	}

	static Condition validateHaving(Condition where, Condition having) {
		if (!requireNonNull(having).entityType().equals(where.entityType())) {
			throw new IllegalArgumentException("HAVING condition entity type " + having.entityType() +
							" does not match the WHERE condition entity type " + where.entityType());
		}

		return having;
	}

	static class DefaultBuilder implements Select.Builder {

		// Replaced by DefaultCopyBuilder only
		private Condition where;

		private @Nullable Map<ForeignKey, Integer> foreignKeyReferenceDepths;
		private Collection<Attribute<?>> attributes = emptyList();
		private Collection<Attribute<?>> include = emptyList();
		private Collection<Attribute<?>> exclude = emptyList();

		private Condition having;
		private @Nullable OrderBy orderBy;
		private @Nullable Integer referenceDepth;
		private @Nullable Lock forUpdate;
		private @Nullable Integer limit;
		private @Nullable Integer offset;
		private @Nullable Integer timeout;

		private DefaultBuilder(DefaultSelect select) {
			this.where = select.where;
			this.having = select.having;
			if (select.foreignKeyReferenceDepths != null) {
				this.foreignKeyReferenceDepths = new HashMap<>(select.foreignKeyReferenceDepths);
			}
			this.attributes = select.attributes;
			this.include = select.include;
			this.exclude = select.exclude;
			this.orderBy = select.orderBy;
			this.referenceDepth = select.referenceDepth;
			this.forUpdate = select.forUpdate;
			this.limit = select.limit;
			this.offset = select.offset;
			this.timeout = select.timeout;
		}

		DefaultBuilder(Condition where, Condition having) {
			this.where = requireNonNull(where);
			this.having = validateHaving(where, having);
		}

		@Override
		public final Builder orderBy(@Nullable OrderBy orderBy) {
			this.orderBy = orderBy;
			return this;
		}

		@Override
		public final Builder limit(@Nullable Integer limit) {
			this.limit = limit;
			return this;
		}

		@Override
		public final Builder offset(@Nullable Integer offset) {
			this.offset = offset;
			return this;
		}

		@Override
		public final Builder forUpdate(Lock lock) {
			this.forUpdate = requireNonNull(lock);
			this.referenceDepth = 0;
			return this;
		}

		@Override
		public final Builder referenceDepth(int referenceDepth) {
			this.referenceDepth = referenceDepth;
			return this;
		}

		@Override
		public final Builder referenceDepth(ForeignKey foreignKey, int referenceDepth) {
			requireNonNull(foreignKey);
			if (foreignKeyReferenceDepths == null) {
				foreignKeyReferenceDepths = new HashMap<>();
			}
			foreignKeyReferenceDepths.put(foreignKey, referenceDepth);
			return this;
		}

		@Override
		public final <T extends Attribute<?>> Builder attributes(T... attributes) {
			this.attributes = requireNonNull(attributes).length == 0 ? emptyList() : unmodifiableList(asList(attributes));
			return this;
		}

		@Override
		public final Builder attributes(Collection<? extends Attribute<?>> attributes) {
			this.attributes = requireNonNull(attributes).isEmpty() ? emptyList() : unmodifiableList(new ArrayList<>(attributes));
			return this;
		}

		@Override
		public final <T extends Attribute<?>> Builder include(T... attributes) {
			this.include = requireNonNull(attributes).length == 0 ? emptyList() : unmodifiableList(asList(attributes));
			return this;
		}

		@Override
		public final Builder include(Collection<? extends Attribute<?>> attributes) {
			this.include = requireNonNull(attributes).isEmpty() ? emptyList() : unmodifiableList(new ArrayList<>(attributes));
			return this;
		}

		@Override
		public final <T extends Attribute<?>> Builder exclude(T... attributes) {
			this.exclude = requireNonNull(attributes).length == 0 ? emptyList() : unmodifiableList(asList(attributes));
			return this;
		}

		@Override
		public final Builder exclude(Collection<? extends Attribute<?>> attributes) {
			this.exclude = requireNonNull(attributes).isEmpty() ? emptyList() : unmodifiableList(new ArrayList<>(attributes));
			return this;
		}

		@Override
		public final Builder timeout(int timeout) {
			if (timeout < 0) {
				throw new IllegalArgumentException("Query timeout must be greater than or equal to 0");
			}
			this.timeout = timeout;
			return this;
		}

		@Override
		public Builder having(Condition having) {
			this.having = validateHaving(where, having);
			return this;
		}

		@Override
		public final Select build() {
			return new DefaultSelect(this);
		}
	}

	private static final class DefaultCopyBuilder extends DefaultBuilder implements CopyBuilder {

		private DefaultCopyBuilder(DefaultSelect select) {
			super(select);
		}

		@Override
		public CopyBuilder where(Condition where) {
			if (!requireNonNull(where).entityType().equals(super.where.entityType())) {
				throw new IllegalArgumentException("WHERE condition entity type " + where.entityType() +
								" does not match the entity type of the Select being copied " + super.where.entityType());
			}
			super.where = where;
			return this;
		}

		@Override
		public CopyBuilder having(Condition having) {
			super.having(having);
			return this;
		}
	}
}
