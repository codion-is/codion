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

/**
 * A condition based on a subquery instead of values, the rows it selects specified by a condition of their own.
 */
public sealed interface SubqueryCondition extends Condition permits ColumnSubqueryCondition, ForeignKeySubqueryCondition {

	/**
	 * @return the operator, {@link Operator#IN} or {@link Operator#NOT_IN}
	 */
	Operator operator();

	/**
	 * @return the condition specifying the rows the subquery selects
	 */
	Condition condition();
}
