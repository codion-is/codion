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
package is.codion.framework.domain.entity.condition;

import is.codion.common.utilities.Operator;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKey.Reference;
import is.codion.framework.domain.internal.Subquery;

import java.io.Serial;
import java.util.List;
import java.util.Objects;

import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toList;

final class DefaultForeignKeySubqueryCondition extends AbstractCondition implements ForeignKeySubqueryCondition {

	@Serial
	private static final long serialVersionUID = 1;

	private final ForeignKey foreignKey;
	private final Operator operator;
	private final Condition condition;

	/**
	 * @param foreignKey the foreign key
	 * @param operator {@link Operator#IN} or {@link Operator#NOT_IN}
	 * @param condition the condition specifying the referenced entities
	 * @throws IllegalArgumentException in case the condition is not based on the entity type the foreign key references
	 */
	DefaultForeignKeySubqueryCondition(ForeignKey foreignKey, Operator operator, Condition condition) {
		super(requireNonNull(foreignKey).entityType(), requireNonNull(condition).columns(), condition.values());
		if (!condition.entityType().equals(foreignKey.referencedType())) {
			throw new IllegalArgumentException("Condition based on " + foreignKey.referencedType() +
							" expected for " + foreignKey + ", got one based on " + condition.entityType());
		}
		this.foreignKey = foreignKey;
		this.operator = requireNonNull(operator);
		this.condition = condition;
	}

	@Override
	public ForeignKey foreignKey() {
		return foreignKey;
	}

	@Override
	public Operator operator() {
		return operator;
	}

	@Override
	public Condition condition() {
		return condition;
	}

	@Override
	public String string(Entities entities) {
		EntityDefinition definition = requireNonNull(entities).definition(entityType());
		EntityDefinition referenced = entities.definition(foreignKey.referencedType());
		List<String> columns = foreignKey.references().stream()
						.map(Reference::column)
						.map(column -> definition.columns().definition(column).expression())
						.collect(toList());
		List<String> referencedColumns = foreignKey.references().stream()
						.map(Reference::referenced)
						.map(column -> referenced.columns().definition(column).expression())
						.collect(toList());

		return Subquery.condition(columns, operator, referencedColumns, referenced, condition.string(entities));
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof DefaultForeignKeySubqueryCondition)) {
			return false;
		}
		DefaultForeignKeySubqueryCondition that = (DefaultForeignKeySubqueryCondition) object;

		return foreignKey.equals(that.foreignKey) &&
						operator == that.operator &&
						condition.equals(that.condition);
	}

	@Override
	public int hashCode() {
		return Objects.hash(foreignKey, operator, condition);
	}

	@Override
	public String toString() {
		return "DefaultForeignKeySubqueryCondition{" +
						"foreignKey=" + foreignKey +
						", operator=" + operator +
						", condition=" + condition + "}";
	}
}
