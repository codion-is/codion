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
package is.codion.framework.domain.entity.attribute;

import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.entity.condition.ForeignKeySubqueryCondition;

import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static is.codion.framework.domain.entity.condition.ForeignKeyConditions.conditions;
import static java.util.Objects.requireNonNull;

final class DefaultForeignKey implements ForeignKey, Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private final AttributeIdentity<Entity> identity;
	private final List<Reference<?>> references;

	DefaultForeignKey(String name, EntityType entityType, List<Reference<?>> references) {
		this.identity = new AttributeIdentity<>(name, Entity.class, entityType);
		this.references = validate(requireNonNull(references));
	}

	@Override
	public DataType<Entity> type() {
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
		if (!(object instanceof DefaultForeignKey)) {
			return false;
		}
		DefaultForeignKey that = (DefaultForeignKey) object;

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
	public ForeignKeyDefiner as() {
		return new DefaultForeignKeyDefiner(this);
	}

	@Override
	public EntityType referencedType() {
		return references.get(0).referenced().entityType();
	}

	@Override
	public List<Reference<?>> references() {
		return references;
	}

	@Override
	public <T> Reference<T> reference(Column<T> column) {
		requireNonNull(column);
		for (int i = 0; i < references.size(); i++) {
			Reference<?> reference = references.get(i);
			if (reference.column().equals(column)) {
				return (Reference<T>) reference;
			}
		}

		throw new IllegalArgumentException("Column " + column + " is not part of foreign key " + name());
	}

	@Override
	public Condition equalTo(@Nullable Entity value) {
		return conditions(this).equalTo(value);
	}

	@Override
	public Condition notEqualTo(@Nullable Entity value) {
		return conditions(this).notEqualTo(value);
	}

	@Override
	public Condition in(Entity... values) {
		return conditions(this).in(values);
	}

	@Override
	public Condition notIn(Entity... values) {
		return conditions(this).notIn(values);
	}

	@Override
	public Condition in(Collection<Entity> values) {
		return conditions(this).in(values);
	}

	@Override
	public Condition notIn(Collection<Entity> values) {
		return conditions(this).notIn(values);
	}

	@Override
	public ForeignKeySubqueryCondition in(Condition condition) {
		return conditions(this).in(condition);
	}

	@Override
	public ForeignKeySubqueryCondition notIn(Condition condition) {
		return conditions(this).notIn(condition);
	}

	@Override
	public Condition isNull() {
		return conditions(this).isNull();
	}

	@Override
	public Condition isNotNull() {
		return conditions(this).isNotNull();
	}

	private List<Reference<?>> validate(List<Reference<?>> references) {
		if (references.isEmpty()) {
			throw new IllegalArgumentException("No references provided for foreign key: " + name());
		}
		EntityType referencedEntityType = references.get(0).referenced().entityType();
		List<Reference<?>> referenceList = new ArrayList<>(references.size());
		for (Reference<?> reference : references) {
			if (!entityType().equals(reference.column().entityType())) {
				throw new IllegalArgumentException("Column " + reference.column() + " of foreign key " + name()
								+ " is not from the entity of the foreign key: " + entityType());
			}
			if (!referencedEntityType.equals(reference.referenced().entityType())) {
				throw new IllegalArgumentException("Foreign key " + name() + " references more than one entity: "
								+ referencedEntityType + " and " + reference.referenced().entityType());
			}
			if (referenceList.stream().anyMatch(existingReference -> existingReference.column().equals(reference.column()))) {
				throw new IllegalArgumentException("Foreign key already contains a reference for column: " + reference.column());
			}

			referenceList.add(reference);
		}

		return Collections.unmodifiableList(referenceList);
	}

	static final class DefaultReference<T> implements Reference<T>, Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		private final Column<T> column;
		private final Column<T> referenced;

		DefaultReference(Column<T> column, Column<T> referenced) {
			if (requireNonNull(column).equals(requireNonNull(referenced))) {
				throw new IllegalArgumentException("A column may not reference itself: " + column);
			}
			this.column = column;
			this.referenced = referenced;
		}

		@Override
		public Column<T> column() {
			return column;
		}

		@Override
		public Column<T> referenced() {
			return referenced;
		}
	}

	static final class DefaultForeignKeyDefiner implements ForeignKeyDefiner {

		private final ForeignKey foreignKey;

		private DefaultForeignKeyDefiner(ForeignKey foreignKey) {
			this.foreignKey = foreignKey;
		}

		@Override
		public ForeignKeyDefinition.Builder foreignKey() {
			return new DefaultForeignKeyDefinition.DefaultForeignKeyDefinitionBuilder(foreignKey);
		}
	}
}
