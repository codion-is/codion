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

import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Column;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Defines a custom condition type that can be used to create complex SQL WHERE clauses
 * that cannot be expressed using the standard {@link Condition} API.
 * <p>
 * Custom conditions are particularly useful for:
 * <ul>
 *   <li>Subqueries beyond {@link ForeignKeyConditions#in(Condition)} and {@link ColumnConditions#in(Column, Condition)},
 *   grouping or aggregating the rows for example</li>
 *   <li>Complex joins or correlations</li>
 *   <li>Database-specific functions or syntax</li>
 *   <li>Conditions that require multiple columns or complex value transformations</li>
 * </ul>
 * <p>
 * A {@link ConditionType} is created on an {@link EntityType} and serves as a named identifier
 * for a custom condition. The actual SQL generation logic is provided via a {@link ConditionString}
 * when defining the entity.
 * <p>
 * {@snippet class = "is.codion.demos.chinook.javadoc.ConditionTypeSnippets" region = "soldAtLeast":
 * // Define a custom condition type for finding tracks by the quantity sold // @start region=soldAtLeast
 * interface Track {
 *   EntityType TYPE = DOMAIN.entityType("chinook.track");
 *
 *   Column<Long> ID = TYPE.longColumn("id");
 *   Column<String> NAME = TYPE.stringColumn("name");
 *
 *   // Define a custom condition for complex subquery logic
 *   ConditionType SOLD_AT_LEAST = TYPE.conditionType("sold_at_least");
 * }
 *
 * // In the entity definition, provide the SQL generation logic
 * EntityDefinition track() {
 *   return Track.TYPE.as()
 *           .attributes(
 *                   Track.ID.as()
 *                           .primaryKey(),
 *                   Track.NAME.as()
 *                           .column()
 *                           .caption("Name"))
 *           .condition(Track.SOLD_AT_LEAST, (columns, values) ->
 *                   "track.id IN (SELECT track_id FROM chinook.invoiceline " +
 *                           "GROUP BY track_id HAVING SUM(quantity) >= ?)")
 *           .build();
 * }
 *
 * // Usage - find tracks sold twice or more, the column used when binding the value
 * List<Entity> tracks(EntityConnection connection) {
 *   return connection.select(Track.SOLD_AT_LEAST.get(InvoiceLine.QUANTITY, 2));
 * } // @end}
 * <p>
 * Example with multiple columns:
 * {@snippet class = "is.codion.demos.chinook.javadoc.ConditionTypeSnippets" region = "multipleColumns":
 * interface Track { // @start region=multipleColumns
 *   EntityType TYPE = DOMAIN.entityType("chinook.track");
 *
 *   Column<Long> ID = TYPE.longColumn("id");
 *
 *   // Define a condition that uses multiple columns
 *   ConditionType SOLD_SINCE = TYPE.conditionType("sold_since");
 * }
 *
 * // In the entity definition
 * EntityDefinition track() {
 *   return Track.TYPE.as()
 *           .attributes(
 *                   Track.ID.as()
 *                           .primaryKey())
 *           .condition(Track.SOLD_SINCE, (columns, values) ->
 *                   "track.id IN (SELECT track_id FROM chinook.invoiceline " +
 *                           "JOIN chinook.invoice ON invoice.id = invoiceline.invoice_id " +
 *                           "WHERE invoicedate >= ? GROUP BY track_id HAVING SUM(quantity) >= ?)")
 *           .build();
 * }
 *
 * // Usage - a column for each value, used when binding it
 * List<Entity> tracks(EntityConnection connection, LocalDate since) {
 *   return connection.select(Track.SOLD_SINCE.get(
 *           List.of(Invoice.DATE, InvoiceLine.QUANTITY),
 *           List.of(since, 2)));
 * } // @end}
 * <p>
 * Example without columns or values:
 * {@snippet class = "is.codion.demos.chinook.javadoc.ConditionTypeSnippets" region = "noValues":
 * interface Track { // @start region=noValues
 *   EntityType TYPE = DOMAIN.entityType("chinook.track");
 *
 *   Column<Long> ID = TYPE.longColumn("id");
 *
 *   // Define a condition without columns or values
 *   ConditionType LONGER_THAN_AVERAGE = TYPE.conditionType("longer_than_average");
 * }
 *
 * // In the entity definition
 * EntityDefinition track() {
 *   return Track.TYPE.as()
 *           .attributes(
 *                   Track.ID.as()
 *                           .primaryKey())
 *           .condition(Track.LONGER_THAN_AVERAGE, (columns, values) ->
 *                   "track.milliseconds > (SELECT AVG(milliseconds) FROM chinook.track)")
 *           .build();
 * }
 *
 * // Usage
 * List<Entity> tracks(EntityConnection connection) {
 *   return connection.select(Track.LONGER_THAN_AVERAGE.get());
 * } // @end}
 * @see CustomCondition
 * @see ConditionString
 * @see EntityDefinition#condition(ConditionType)
 * @see EntityDefinition.Builder#condition(ConditionType, ConditionString)
 */
public sealed interface ConditionType permits DefaultConditionType {

	/**
	 * @return the entity type
	 */
	EntityType entityType();

	/**
	 * @return the name
	 */
	String name();

	/**
	 * Returns a {@link CustomCondition} based on the {@link ConditionString} associated with this {@link ConditionType}
	 * @return a {@link CustomCondition} instance
	 * @see EntityDefinition#condition(ConditionType)
	 */
	CustomCondition get();

	/**
	 * Returns a {@link CustomCondition} based on the {@link ConditionString} associated with this {@link ConditionType}
	 * @param column the column representing the value used by this condition
	 * @param value the value used by this condition string
	 * @param <T> the column type
	 * @return a {@link CustomCondition} instance
	 * @see EntityDefinition#condition(ConditionType)
	 */
	<T> CustomCondition get(Column<T> column, @Nullable T value);

	/**
	 * Returns a {@link CustomCondition} based on the {@link ConditionString} associated with this {@link ConditionType}
	 * @param column the column representing the values used by this condition, assuming all the values are for the same column
	 * @param values the values used by this condition string
	 * @param <T> the column type
	 * @return a {@link CustomCondition} instance
	 * @see EntityDefinition#condition(ConditionType)
	 */
	<T> CustomCondition get(Column<T> column, List<? extends T> values);

	/**
	 * Returns a {@link CustomCondition} based on the {@link ConditionString} associated with this {@link ConditionType}
	 * @param columns the columns representing the values used by this condition, in the same order as their respective values
	 * @param values the values used by this condition string in the same order as their respective columns
	 * @return a {@link CustomCondition} instance
	 * @throws IllegalArgumentException in case the number of columns does not match the number of values
	 * @see EntityDefinition#condition(ConditionType)
	 */
	CustomCondition get(List<? extends Column<?>> columns, List<?> values);

	/**
	 * Instantiates a new {@link ConditionType} for the given entity type
	 * <p>Used by {@link EntityType}, applications use {@link EntityType#conditionType(String)}.
	 * @param entityType the entityType
	 * @param name the name
	 * @return a new condition type
	 */
	static ConditionType conditionType(EntityType entityType, String name) {
		return new DefaultConditionType(entityType, name);
	}
}
