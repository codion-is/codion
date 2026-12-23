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

import is.codion.common.utilities.Operator;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.attribute.Column;

import java.io.Serial;
import java.util.Collection;
import java.util.Objects;

import static java.util.Collections.nCopies;
import static java.util.Objects.requireNonNull;

abstract sealed class AbstractColumnCondition<T> extends AbstractCondition implements ColumnCondition<T>
				permits SingleValueColumnCondition, DualValueColumnCondition, MultiValueColumnCondition {

	@Serial
	private static final long serialVersionUID = 1;

	private final Column<T> column;
	private final Operator operator;
	private final boolean wildcard;
	private final boolean caseSensitive;

	protected AbstractColumnCondition(Column<T> column, Operator operator, Collection<? extends T> values,
																		boolean caseSensitive, boolean wildcard) {
		super(requireNonNull(column).entityType(), nCopies(requireNonNull(values).size(), requireNonNull(column)), values);
		if (!caseSensitive && !(column.type().isString() || column.type().isCharacter())) {
			throw new IllegalStateException("Case insensitivity only applies to String and Character based columns: " + column);
		}
		if (wildcard && !column.type().isString()) {
			throw new IllegalStateException("Wildcard only applies to String based columns: " + column);
		}
		this.column = column;
		this.operator = requireNonNull(operator);
		this.wildcard = wildcard;
		this.caseSensitive = caseSensitive;
	}

	public final Column<T> column() {
		return column;
	}

	@Override
	public final Operator operator() {
		return operator;
	}

	@Override
	public final boolean wildcard() {
		return wildcard;
	}

	@Override
	public final boolean caseSensitive() {
		return caseSensitive;
	}

	@Override
	public final String string(Entities entities) {
		return string(requireNonNull(entities).definition(entityType()).columns().definition(column).expression());
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof AbstractColumnCondition)) {
			return false;
		}
		if (!super.equals(object)) {
			return false;
		}
		AbstractColumnCondition<?> that = (AbstractColumnCondition<?>) object;
		return Objects.equals(operator, that.operator) &&
						wildcard == that.wildcard &&
						caseSensitive == that.caseSensitive;
	}

	@Override
	public int hashCode() {
		return Objects.hash(super.hashCode(), operator, wildcard, caseSensitive);
	}

	/**
	 * @param columnExpression the column expression
	 * @return a condition string based on this condition
	 */
	protected abstract String string(String columnExpression);
}
