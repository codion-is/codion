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

import is.codion.framework.domain.entity.attribute.Column;

/**
 * A condition on the value of a column being among those of another, in the rows a condition of their own specifies,
 * the database finding them.
 * <p>
 * Created with {@link ColumnConditions#in(Column, Condition)} and {@link ColumnConditions#notIn(Column, Condition)}.
 * @param <T> the column type
 * @see ColumnConditions
 */
public sealed interface ColumnSubqueryCondition<T> extends SubqueryCondition permits DefaultColumnSubqueryCondition {

	/**
	 * @return the column
	 */
	Column<T> column();

	/**
	 * @return the column providing the values
	 */
	Column<T> source();
}
