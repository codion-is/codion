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
 * Copyright (c) 2021 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.db.local;

import is.codion.common.db.database.Database;
import is.codion.common.db.database.Database.Lock;
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.EntityConnection.Values;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.entity.query.EntitySelectQuery;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static is.codion.common.utilities.Text.nullOrEmpty;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toList;

final class SelectQueries {

	private final Database database;
	private final Entities entities;
	private final Map<EntityType, List<ColumnDefinition<?>>> defaultSelectColumnsCache = new ConcurrentHashMap<>();
	private final Map<EntityType, String> defaultColumnsClauseCache = new ConcurrentHashMap<>();
	private final Map<EntityType, String> groupByClauseCache = new ConcurrentHashMap<>();
	private final Map<EntityType, String> withClauseCache = new ConcurrentHashMap<>();

	SelectQueries(Database database, Entities entities) {
		this.database = database;
		this.entities = entities;
	}

	Builder builder(EntityDefinition definition) {
		return new Builder(definition);
	}

	static Collection<Attribute<?>> attributes(Select select, EntityDefinition definition) {
		//LinkedHashSet, so the resulting column order is stable across JVM runs (ColumnDefinitions are identity-hashed)
		Collection<Attribute<?>> selectAttributes = new LinkedHashSet<>(select.attributes().isEmpty() ?
						definition.attributes().selected() : select.attributes());
		selectAttributes.addAll(select.include());
		select.exclude().forEach(exclude -> {
			selectAttributes.remove(exclude);
			if (exclude instanceof ForeignKey) {
				// For excluded foreign keys, remove the foreign key column(s)
				((ForeignKey) exclude).references().forEach(reference -> selectAttributes.remove(reference.column()));
			}
		});

		return selectAttributes;
	}

	private static boolean ignoresCase(OrderBy orderBy) {
		return orderBy.columns().stream()
						.anyMatch(OrderBy.OrderByColumn::ignoreCase);
	}

	private static String upper(String expression) {
		return "UPPER(" + expression + ")";
	}

	private static boolean nullsFirst(OrderBy.OrderByColumn orderByColumn) {
		return orderByColumn.nullOrder() == OrderBy.NullOrder.NULLS_FIRST;
	}

	private static String isNull(String expression) {
		return "CASE WHEN " + expression + " IS NULL THEN 1 ELSE 0 END";
	}

	final class Builder {

		private static final String SELECT = "SELECT ";
		private static final String DISTINCT = "DISTINCT ";
		private static final String WITH = "WITH ";
		private static final String WITH_RECURSIVE = "WITH RECURSIVE ";
		private static final String FROM = "FROM ";
		private static final String WHERE = "WHERE ";
		private static final String AND = "AND ";
		private static final String GROUP_BY = "GROUP BY ";
		private static final String HAVING = "HAVING ";
		private static final String ORDER_BY = "ORDER BY ";
		private static final String NEWLINE = "\n";
		private static final String COUNT = "COUNT(*)";

		private final EntityDefinition definition;

		private final List<String> where = new ArrayList<>(1);

		private List<ColumnDefinition<?>> selectedColums = Collections.emptyList();

		private String with;
		private String columns;
		private String from;
		private String orderBy;
		private Lock forUpdate;
		private String groupBy;
		private String having;
		private Integer limit;
		private Integer offset;

		private boolean columnsClauseFromSelectQuery = false;

		private Builder(EntityDefinition definition) {
			this.definition = definition;
		}

		List<ColumnDefinition<?>> selectedColumns() {
			return selectedColums;
		}

		Builder select(Select select) {
			// First apply any EntitySelectQuery settings (custom columns, from, where, etc.)
			entitySelectQuery();

			// Only set columns from the Select object if they weren't already hardcoded by EntitySelectQuery
			// This prevents overriding custom column clauses like "e.empno, e.ename" with default columns
			if (!columnsClauseFromSelectQuery) {
				setColumns(select);
			}
			//default from clause is handled by from()

			where(select.where());

			// Apply GROUP BY from column definitions if not already set by EntitySelectQuery
			if (groupBy == null) {
				groupBy(groupByClause());
			}

			// Combine HAVING conditions from both Select and EntitySelectQuery
			havingCondition(select.having());

			// Apply remaining clauses from Select, which take precedence over EntitySelectQuery
			select.orderBy().ifPresent(this::setOrderBy);
			select.forUpdate().ifPresent(this::forUpdate);
			select.limit().ifPresent(this::limit);
			select.offset().ifPresent(this::offset);

			return this;
		}

		/**
		 * The values of a column in the rows the entity select returns: the entity's select query, its WITH, FROM, WHERE,
		 * GROUP BY and HAVING, with only the column selected.
		 * @param values the values
		 * @param column the column
		 * @param distinct true if the values are distinct, as specified, or by default
		 * @param where the WHERE condition, the column's non-null condition included where required
		 * @param having the HAVING condition, the aggregate column's non-null condition included where required
		 * @return this builder
		 */
		Builder values(Values<?> values, ColumnDefinition<?> column, boolean distinct, Condition where, Condition having) {
			entitySelectQuery();
			where(where);
			if (groupBy == null) {
				groupBy(groupByClause());
			}
			havingCondition(having);
			// the select query's order by does not apply, it may order by other columns
			orderBy = null;
			if (column.aggregate() && nullOrEmpty(groupBy)) {
				// an aggregate without a GROUP BY selects one row at most, neither distinct nor ordered,
				// Derby failing on DISTINCT, HAVING and ORDER BY together there
				columns(column.expression());
			}
			else {
				String columns = column.expression();
				if (distinct) {
					columns = DISTINCT + columns;
					// most databases require an expression ordering distinct values to be selected, the upper case and
					// whether it is null functions of the value, so the values remain distinct by the value alone
					boolean ignoreCase = values.orderBy().map(SelectQueries::ignoresCase).orElse(false);
					if (ignoreCase) {
						columns += ", " + upper(column.expression());
					}
					if (values.orderBy().map(orderBy -> nullOrder(orderBy.columns().get(0)) == null).orElse(false)) {
						columns += ", " + isNull(column.expression());
					}
					// ordered by position, most databases not recognizing a subquery repeated in ORDER BY as the one
					// selected, distinct values being ordered by the column alone
					String position = ignoreCase ? "2" : "1";
					String isNullPosition = ignoreCase ? "3" : "2";
					orderBy(values.orderBy()
									.map(orderBy -> orderByClause(position, isNullPosition, orderBy.columns().get(0)))
									.orElse(position));
					columns(columns);
				}
				else {
					columns(columns);
					selectedColums = Collections.emptyList();
					values.orderBy().ifPresent(this::setOrderBy);
				}
			}
			values.limit().ifPresent(this::limit);
			values.offset().ifPresent(this::offset);

			return this;
		}

		Builder entitySelectQuery() {
			definition.selectQuery().ifPresent(this::fromSelectQuery);
			return this;
		}

		Builder columns(String columns) {
			this.columns = columns;
			return this;
		}

		Builder count(Count count) {
			// For COUNT queries, we build a subquery that selects only the primary key columns (or the GROUP BY output)
			// and count over it, which respects WHERE and HAVING and yields correct counts for aggregate entities.
			// The rows are unique by construction (primary key / GROUP BY), there is no explicit DISTINCT.
			// The subquery is aliased, as MySQL, MariaDB, Derby, PostgreSQL and SQL Server require, without AS, which Oracle
			// rejects before a table alias. It is not ordered, the order of a select query having no place in a count,
			// and SQL Server refusing one in a subquery.
			Builder subquery = builder(definition)
							.select(Select.where(count.where())
											.having(count.having())
											.attributes(definition.primaryKey().columns())
											.build());
			subquery.orderBy = null;

			return columns(COUNT).from("(" + subquery.build() + ") row_count");
		}

		Builder from(String from) {
			this.from = from;
			return this;
		}

		Builder where(Condition condition) {
			String conditionString = condition.string(entities);
			if (!conditionString.isEmpty()) {
				where(conditionString);
			}
			return this;
		}

		Builder where(String where) {
			if (!nullOrEmpty(where)) {
				this.where.add(where);
			}
			return this;
		}

		Builder orderBy(String orderBy) {
			this.orderBy = orderBy;
			return this;
		}

		Builder forUpdate(Lock lock) {
			this.forUpdate = lock;
			return this;
		}

		Builder groupBy(String groupBy) {
			this.groupBy = groupBy;
			return this;
		}

		Builder having(String having) {
			this.having = having;
			return this;
		}

		Builder limit(int limit) {
			this.limit = limit;
			return this;
		}

		Builder offset(int offset) {
			this.offset = offset;
			return this;
		}

		String build() {
			StringBuilder builder = new StringBuilder();
			// Prepend WITH clause for Common Table Expressions (CTEs) if present
			if (with != null) {
				builder.append(with);
			}
			// Build the main SELECT statement
			builder.append(SELECT).append(columns).append(NEWLINE)
							.append(FROM).append(from());
			if (!where.isEmpty()) {
				builder.append(NEWLINE).append(WHERE).append(whereClause());
			}
			if (groupBy != null && !groupBy.isEmpty()) {
				builder.append(NEWLINE).append(GROUP_BY).append(groupBy);
			}
			if (having != null) {
				builder.append(NEWLINE).append(HAVING).append(having);
			}
			if (orderBy != null) {
				builder.append(NEWLINE).append(ORDER_BY).append(orderBy);
			}
			String limitOffsetClause = database.limitOffsetClause(limit, offset, orderBy != null);
			if (!limitOffsetClause.isEmpty()) {
				builder.append(NEWLINE).append(limitOffsetClause);
			}
			if (forUpdate != null) {
				String forUpdateClause = database.selectForUpdateClause(forUpdate);
				if (!nullOrEmpty(forUpdateClause)) {
					builder.append(NEWLINE).append(forUpdateClause);
				}
			}

			return builder.toString();
		}

		private String whereClause() {
			if (where.size() == 1) {
				return where.get(0);
			}

			// The select query's own and the condition, either of which may contain an OR
			return where.stream()
							.collect(joining(")" + NEWLINE + AND + "(", "(", ")"));
		}

		private void setColumns(Select select) {
			Collection<Attribute<?>> attributes = select.attributes();
			Collection<Attribute<?>> include = select.include();
			Collection<Attribute<?>> exclude = select.exclude();
			if (attributes.isEmpty() && include.isEmpty() && exclude.isEmpty()) {
				// No specific attributes requested - use default selectable columns (marked with .selected(true))
				this.selectedColums = defaultSelectColumns();
				columns(defaultColumnsClause());
			}
			else {
				// Attributes, includes or excludes specified - resolve columns and foreign key references
				this.selectedColums = columnsToSelect(select);
				columns(columnsClause(selectedColums));
			}
		}

		private void fromSelectQuery(EntitySelectQuery selectQuery) {
			if (!selectQuery.with().isEmpty()) {
				// Extract WITH clauses (CTEs) from EntitySelectQuery
				with = withClause(selectQuery);
			}
			if (selectQuery.columns() != null) {
				// EntitySelectQuery has custom column clause (e.g., "e.empno, e.ename") - use it directly
				columns(selectQuery.columns());
				selectedColums = defaultSelectColumns();
				columnsClauseFromSelectQuery = true; // Flag to prevent overriding with Select.attributes()
			}
			else {
				// No custom columns - use default selectable columns
				columns(defaultColumnsClause());
			}

			// Apply all clauses from EntitySelectQuery - these form the base query structure
			from(selectQuery.from());
			where(selectQuery.where());
			orderBy(selectQuery.orderBy());
			groupBy(selectQuery.groupBy());
			having(selectQuery.having());
		}

		private String withClause(EntitySelectQuery selectQuery) {
			//cached since EntitySelectQuery is immutable and per entityType
			return withClauseCache.computeIfAbsent(definition.type(), k -> createWithClause(selectQuery));
		}

		private static String createWithClause(EntitySelectQuery selectQuery) {
			return selectQuery.with().entrySet().stream()
							.map(entry -> entry.getKey() + " AS (" + entry.getValue() + ")")
							.collect(joining(", " + NEWLINE + "     ", selectQuery.withRecursive() ? WITH_RECURSIVE : WITH, NEWLINE));
		}

		private String from() {
			// Use custom FROM clause if provided by EntitySelectQuery, otherwise use appropriate table name
			if (from == null) {
				// For a FOR UPDATE select we select from the base table, otherwise from the (possibly view based) select table.
				// Note that this means an entity combining optimistic locking with a select table must keep its column
				// expressions valid against the base table as well, since the FROM switches but the column clause does not.
				return forUpdate != null ? forUpdateTable() : definition.selectTable();
			}

			return from;
		}

		private String forUpdateTable() {
			String tableHint = database.selectForUpdateTableHint(forUpdate);

			return tableHint.isEmpty() ? definition.table() : definition.table() + " " + tableHint;
		}

		private List<ColumnDefinition<?>> columnsToSelect(Select select) {
			Collection<Attribute<?>> selectAttributes = attributes(select, definition);
			// Always include primary key columns to ensure entities can be properly constructed
			//LinkedHashSet, so the resulting column order is stable across JVM runs (ColumnDefinitions are identity-hashed)
			Set<ColumnDefinition<?>> columnsToSelect = new LinkedHashSet<>(definition.primaryKey().definitions());
			// Add columns for each requested attribute
			selectAttributes.forEach(attribute -> {
				if (attribute instanceof ForeignKey) {
					// For foreign keys, include the foreign key column(s)
					((ForeignKey) attribute).references().forEach(reference ->
									columnsToSelect.add(definition.columns().definition(reference.column())));
				}
				else if (attribute instanceof Column) {
					// For regular columns, just include the column itself
					columnsToSelect.add(definition.columns().definition((Column<?>) attribute));
				}
			});

			return new ArrayList<>(columnsToSelect);
		}

		private List<ColumnDefinition<?>> defaultSelectColumns() {
			// Cache the default selectable columns (those marked with .selected(true) in entity definition)
			return defaultSelectColumnsCache.computeIfAbsent(definition.type(), entityType ->
							definition.columns().definitions().stream()
											.filter(ColumnDefinition::selected)
											.collect(toList()));
		}

		private String defaultColumnsClause() {
			// Cache the default columns clause (e.g., "e.empno, e.ename AS name, d.dname")
			return defaultColumnsClauseCache.computeIfAbsent(definition.type(), type -> columnsClause(defaultSelectColumns()));
		}

		private String groupByClause() {
			// Cache the GROUP BY clause from columns marked with .groupBy(true) in entity definition
			// This is used for aggregate entities (like reporting views)
			return groupByClauseCache.computeIfAbsent(definition.type(), type ->
							definition.columns().definitions().stream()
											.filter(ColumnDefinition::groupBy)
											.map(ColumnDefinition::expression)
											.collect(joining(", ")));
		}

		private String columnsClause(List<ColumnDefinition<?>> columnDefinitions) {
			// Build the SELECT columns clause with proper aliasing
			// e.g., "e.empno, e.ename AS name, d.dname" 
			StringBuilder stringBuilder = new StringBuilder();
			for (int i = 0; i < columnDefinitions.size(); i++) {
				ColumnDefinition<?> columnDefinition = columnDefinitions.get(i);
				String columnName = columnDefinition.name();
				String columnExpression = columnDefinition.expression();
				stringBuilder.append(columnExpression);

				// Add AS alias only if column name differs from expression (e.g., "e.ename AS name")
				if (!columnName.equals(columnExpression)) {
					stringBuilder.append(" AS ").append(columnName);
				}
				if (i < columnDefinitions.size() - 1) {
					stringBuilder.append(", ");
				}
			}

			return stringBuilder.toString();
		}

		private void havingCondition(Condition condition) {
			String conditionString = condition.string(entities);
			if (!conditionString.isEmpty()) {
				// Combine HAVING conditions with AND - useful when both EntitySelectQuery and Select have HAVING clauses
				having(having == null ? conditionString : "(" + having + ") AND (" + conditionString + ")");
			}
		}

		private void setOrderBy(OrderBy orderBy) {
			if (!database.ordersBySubquery()) {
				// ordered by name, so the ones not selected are added, after those which are, and not read
				orderBy.columns().stream()
								.map(orderByColumn -> definition.columns().definition(orderByColumn.column()))
								.filter(column -> !selectedColums.contains(column) && !column.name().equals(column.expression()))
								.forEach(column -> columns(columns + ", " + column.expression() + " AS " + column.name()));
			}
			orderBy(createOrderByClause(orderBy));
		}

		private String createOrderByClause(OrderBy orderBy) {
			// Convert structured OrderBy object to SQL ORDER BY clause
			List<OrderBy.OrderByColumn> orderByColumns = orderBy.columns();
			if (orderByColumns.size() == 1) {
				return columnOrderByClause(definition, orderByColumns.get(0));
			}

			return orderByColumns.stream()
							.map(orderByColumn -> columnOrderByClause(definition, orderByColumn))
							.collect(joining(", "));
		}

		private String columnOrderByClause(EntityDefinition entityDefinition, OrderBy.OrderByColumn orderByColumn) {
			// Build ORDER BY clause for a single column (e.g., "UPPER(e.ename) DESC NULLS LAST")
			ColumnDefinition<?> column = entityDefinition.columns().definition(orderByColumn.column());
			String columnExpression = database.ordersBySubquery() ? column.expression() : column.name();

			return orderByClause(orderByColumn.ignoreCase() ? upper(columnExpression) : columnExpression, isNull(columnExpression), orderByColumn);
		}

		/**
		 * @param expression the expression to order by
		 * @param isNull the expression ordering the nulls, where the database has no clause for it
		 * @param orderByColumn the column
		 */
		private String orderByClause(String expression, String isNull, OrderBy.OrderByColumn orderByColumn) {
			String orderBy = expression + (orderByColumn.ascending() ? "" : " DESC");
			String nullOrder = nullOrder(orderByColumn);
			if (nullOrder == null) {
				return isNull + (nullsFirst(orderByColumn) ? " DESC, " : ", ") + orderBy;
			}

			return nullOrder.isEmpty() ? orderBy : orderBy + " " + nullOrder;
		}

		/**
		 * @return the clause ordering the nulls, empty if none is required, null if the database has none for it
		 */
		private @Nullable String nullOrder(OrderBy.OrderByColumn orderByColumn) {
			return orderByColumn.nullOrder() == OrderBy.NullOrder.DEFAULT ? "" :
							database.nullOrderClause(orderByColumn.ascending(), nullsFirst(orderByColumn));
		}
	}
}
