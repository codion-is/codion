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
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.internal.Subquery;

import java.io.Serial;
import java.util.Objects;

import static java.util.Collections.singletonList;
import static java.util.Objects.requireNonNull;

final class DefaultColumnSubqueryCondition<T> extends AbstractCondition implements ColumnSubqueryCondition<T> {

	@Serial
	private static final long serialVersionUID = 1;

	private final Column<T> column;
	private final Operator operator;
	private final Column<T> source;
	private final Condition condition;

	/**
	 * @param column the column
	 * @param operator {@link Operator#IN} or {@link Operator#NOT_IN}
	 * @param source the column providing the values
	 * @param condition the condition specifying the rows providing the values
	 * @throws IllegalArgumentException in case the condition is based on another entity type than the source
	 */
	DefaultColumnSubqueryCondition(Column<T> column, Operator operator, Column<T> source, Condition condition) {
		super(requireNonNull(column).entityType(), requireNonNull(condition).columns(), condition.values());
		if (!condition.entityType().equals(requireNonNull(source).entityType())) {
			throw new IllegalArgumentException("Condition based on " + source.entityType() +
							" expected for the values of " + source + ", got one based on " + condition.entityType());
		}
		this.column = column;
		this.operator = requireNonNull(operator);
		this.source = source;
		this.condition = condition;
	}

	@Override
	public Column<T> column() {
		return column;
	}

	@Override
	public Operator operator() {
		return operator;
	}

	@Override
	public Column<T> source() {
		return source;
	}

	@Override
	public Condition condition() {
		return condition;
	}

	@Override
	public String string(Entities entities) {
		EntityDefinition definition = requireNonNull(entities).definition(entityType());
		EntityDefinition sourceDefinition = entities.definition(source.entityType());

		return Subquery.condition(singletonList(definition.columns().definition(column).expression()), operator,
						singletonList(sourceDefinition.columns().definition(source).expression()), sourceDefinition,
						condition.string(entities));
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof DefaultColumnSubqueryCondition)) {
			return false;
		}
		DefaultColumnSubqueryCondition<?> that = (DefaultColumnSubqueryCondition<?>) object;

		return column.equals(that.column) &&
						operator == that.operator &&
						source.equals(that.source) &&
						condition.equals(that.condition);
	}

	@Override
	public int hashCode() {
		return Objects.hash(column, operator, source, condition);
	}

	@Override
	public String toString() {
		return "DefaultColumnSubqueryCondition{" +
						"column=" + column +
						", operator=" + operator +
						", source=" + source +
						", condition=" + condition + "}";
	}
}
