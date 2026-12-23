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

import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Column;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;

/**
 * A base class for Condition implementations.
 */
abstract sealed class AbstractCondition implements Condition, Serializable
				permits AbstractColumnCondition, DefaultAllCondition, DefaultConditionCombination, DefaultCustomCondition,
				DefaultColumnSubqueryCondition, DefaultForeignKeySubqueryCondition {

	@Serial
	private static final long serialVersionUID = 1;

	private final EntityType entityType;
	private final List<Column<?>> columns;
	private final List<?> values;

	/**
	 * @param entityType the entity type
	 * @param columns the columns used by this condition
	 * @param values the values matching their columns in the columns list
	 * @throws IllegalArgumentException in case the number of columns does not match the number of values
	 */
	protected AbstractCondition(EntityType entityType, List<? extends Column<?>> columns, Collection<?> values) {
		this.entityType = requireNonNull(entityType);
		this.columns = unmodifiableList(new ArrayList<>(columns));
		this.values = unmodifiableList(new ArrayList<>(values));
		if (columns.size() != values.size()) {
			throw new IllegalArgumentException("Number of condition columns must match the number of values");
		}
	}

	@Override
	public final EntityType entityType() {
		return entityType;
	}

	@Override
	public final List<Column<?>> columns() {
		return columns;
	}

	@Override
	public final List<?> values() {
		return values;
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof AbstractCondition)) {
			return false;
		}
		AbstractCondition that = (AbstractCondition) object;
		return entityType.equals(that.entityType()) &&
						Objects.equals(columns, that.columns()) &&
						Objects.equals(values, that.values());
	}

	@Override
	public int hashCode() {
		return Objects.hash(entityType, columns, values);
	}
}
