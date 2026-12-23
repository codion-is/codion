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

import is.codion.framework.domain.entity.attribute.Column;

import java.util.List;

/**
 * Provides condition strings for custom conditions
 */
@FunctionalInterface
public interface ConditionString {

	/**
	 * Returns a query condition string based on the given columns and values
	 * @param columns the condition columns, one for each value
	 * @param values the values, each bound to a {@code ?} placeholder in the string, in the order they appear there
	 * @return a query condition string, an empty one specifying all entities, as {@link Condition.All} does
	 */
	String get(List<Column<?>> columns, List<?> values);
}
