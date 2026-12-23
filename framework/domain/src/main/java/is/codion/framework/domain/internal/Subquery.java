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
package is.codion.framework.domain.internal;

import is.codion.common.utilities.Operator;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.query.EntitySelectQuery;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static is.codion.common.utilities.Text.nullOrEmpty;
import static java.util.stream.Collectors.joining;

/**
 * The subqueries selecting from the rows of another entity: the string of a condition on those rows, one being among those
 * a subquery selects, or not, and the expression of a column holding a value from one of them.
 */
public final class Subquery {

	// Names no column expression uses, see renamed()
	private static final String SUBQUERY = "codion_s";
	private static final String COLUMN = "codion_";
	private static final String VALUE = "codion_v";

	private Subquery() {}

	/**
	 * A single column is matched by IN, which H2, HSQLDB and SQLite are many times faster at than EXISTS, others no slower.
	 * Several are matched by EXISTS, SQL Server and Derby not supporting IN for those, and so is NOT_IN, NOT IN being
	 * hopeless on Derby, and on PostgreSQL once the rows selected no longer fit in memory, and finding nothing in case one
	 * of them is null. A row with a null in one of its own columns is excluded, in NOT EXISTS explicitly.
	 * @param columns the expressions of the columns to match
	 * @param operator {@link Operator#IN} or {@link Operator#NOT_IN}
	 * @param selected the expressions of the columns selected, in the same order
	 * @param definition the definition of the entity to select from
	 * @param condition the condition string specifying the rows to select, empty for all
	 * @return the condition string
	 */
	public static String condition(List<String> columns, Operator operator, List<String> selected,
																 EntityDefinition definition, String condition) {
		switch (operator) {
			case IN:
				return columns.size() == 1 ?
								columns.get(0) + " IN (" + select(selected.get(0), definition, condition) + ")" :
								exists(columns, selected, definition, condition);
			case NOT_IN:
				return columns.stream()
								.map(column -> column + " IS NOT NULL AND ")
								.collect(joining("", "(", "NOT " + exists(columns, selected, definition, condition) + ")"));
			default:
				throw new IllegalArgumentException("Unsupported subquery operator: " + operator);
		}
	}

	/**
	 * The value in the row of the given entity matching the columns, null for none.
	 * @param columns the expressions of the columns to match
	 * @param value the expression of the column containing the value
	 * @param selected the expressions of the columns selected to match, in the same order
	 * @param definition the definition of the entity to select from
	 * @return the column expression
	 */
	public static String value(List<String> columns, String value, List<String> selected, EntityDefinition definition) {
		return "(SELECT " + SUBQUERY + "." + VALUE + " " + renamed(columns, selected, value + " AS " + VALUE, definition, "") + ")";
	}

	private static String exists(List<String> columns, List<String> selected, EntityDefinition definition, String condition) {
		return "EXISTS (SELECT 1 " + renamed(columns, selected, null, definition, condition) + ")";
	}

	/**
	 * Column expressions don't name their table, so in a plain correlated subquery one present in both would be the inner
	 * one on both sides. The columns selected are therefore renamed, leaving the expressions to match only one meaning.
	 */
	private static String renamed(List<String> columns, List<String> selected, @Nullable String value,
																EntityDefinition definition, String condition) {
		List<String> renamed = new ArrayList<>();
		if (value != null) {
			renamed.add(value);
		}
		List<String> matched = new ArrayList<>();
		for (int i = 0; i < columns.size(); i++) {
			String name = COLUMN + (i + 1);
			renamed.add(selected.get(i) + " AS " + name);
			matched.add(SUBQUERY + "." + name + " = " + columns.get(i));
		}

		return "FROM (" + select(String.join(", ", renamed), definition, condition) + ") " + SUBQUERY +
						" WHERE " + String.join(" AND ", matched);
	}

	private static String select(String columns, EntityDefinition definition, String condition) {
		EntitySelectQuery selectQuery = definition.selectQuery().orElse(null);
		StringBuilder builder = new StringBuilder();
		String from = null;
		String where = condition;
		String groupBy = null;
		String having = null;
		if (selectQuery != null) {
			builder.append(with(selectQuery));
			from = selectQuery.from();
			where = and(selectQuery.where(), condition);
			groupBy = selectQuery.groupBy();
			having = selectQuery.having();
		}
		if (groupBy == null) {
			groupBy = definition.columns().definitions().stream()
							.filter(ColumnDefinition::groupBy)
							.map(ColumnDefinition::expression)
							.collect(joining(", "));
		}
		builder.append("SELECT ").append(columns).append(" FROM ").append(from == null ? definition.selectTable() : from);
		append(builder, " WHERE ", where);
		append(builder, " GROUP BY ", groupBy);
		append(builder, " HAVING ", having);

		return builder.toString();
	}

	private static String with(EntitySelectQuery selectQuery) {
		if (selectQuery.with().isEmpty()) {
			return "";
		}

		return selectQuery.with().entrySet().stream()
						.map(entry -> entry.getKey() + " AS (" + entry.getValue() + ")")
						.collect(joining(", ", selectQuery.withRecursive() ? "WITH RECURSIVE " : "WITH ", " "));
	}

	private static String and(@Nullable String where, String condition) {
		if (nullOrEmpty(where)) {
			return condition;
		}

		return condition.isEmpty() ? where : "(" + where + ") AND (" + condition + ")";
	}

	private static void append(StringBuilder builder, String keyword, @Nullable String clause) {
		if (!nullOrEmpty(clause)) {
			builder.append(keyword).append(clause);
		}
	}
}
