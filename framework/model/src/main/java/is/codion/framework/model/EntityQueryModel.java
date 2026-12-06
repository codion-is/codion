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
 * Copyright (c) 2024 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.model;

import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.reactive.value.ValueSet;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.ForeignKey;

import java.util.List;
import java.util.function.Supplier;

import static is.codion.common.utilities.Configuration.integerValue;

/**
 * Provides entities based on query conditions.
 * <p>A query is prepared on the thread asking for it, where the state it is based on lives: {@link #select()} is
 * built from the conditions, the attributes, the limit and the order as they are then. The {@link DataSource}
 * is given that {@link Select} and returns the fetch, which a table model refreshing asynchronously performs
 * on a background thread. When the rows are delivered {@link EntityConditions#modified()} becomes relative
 * to the conditions of the {@link Select} they were fetched by.
 * <p>The default data source can be overridden by using {@link #dataSource()}.
 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityQueryModelSnippets" region = "dataSource":
 * EntityConnection connection = tableModel.connection(); // @start region=dataSource
 * tableModel.query().dataSource().set(select ->
 *         () -> connection.select(Employee.LASTNAME.equalTo("Peacock"))); // @end}
 * @see EntityTableModel#query()
 */
public interface EntityQueryModel {

	/**
	 * Specifies a default {@link #limit()} to set for query models.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: null
	 * </ul>
	 */
	PropertyValue<Integer> LIMIT = integerValue(EntityQueryModel.class.getName() + ".limit");

	/**
	 * @return the type of the entity this query model is based on
	 */
	EntityType entityType();

	/**
	 * @return the connection
	 */
	EntityConnection connection();

	/**
	 * Prepares a query, fetches and returns the result, on the calling thread.
	 * Note that if a query condition is required ({@link #conditionRequired()})
	 * and the condition is not enabled ({@link #conditionEnabled()}) an empty list is returned.
	 * @return entities selected from the database according to the query condition.
	 * @see #select()
	 */
	List<Entity> query();

	/**
	 * @return a {@link Select} instance based on the current state of this {@link EntityQueryModel}
	 */
	Select select();

	/**
	 * @return the {@link EntityConditions} instance used by this query model
	 */
	EntityConditions conditions();

	/**
	 * Returns a {@link State} controlling whether this query model should query all underlying entities
	 * when no query condition has been set. Setting this value to 'true' prevents all rows from
	 * being fetched by accident, when no condition has been set, which is recommended for queries
	 * with a large underlying dataset.
	 * <p>When a condition is required and {@link #conditionEnabled()} is not active there is no query:
	 * the result is empty and the {@link #dataSource() data source} is not asked, whichever one it is.
	 * A detail table model relies on this, being configured to require a condition when added to a master model,
	 * and thereby empty while nothing is selected in the master, see {@link EntityModel.DetailModels}.
	 * @return a {@link State} controlling whether this query model requires a query condition
	 * @see #conditionEnabled()
	 */
	State conditionRequired();

	/**
	 * @return the {@link SelectAttributes} instance
	 */
	SelectAttributes attributes();

	/**
	 * Returns the {@link Value} controlling the maximum number of rows to fetch, a null value means all rows should be fetched
	 * @return the {@link Value} controlling the query limit
	 */
	Value<Integer> limit();

	/**
	 * Controls the order by clause to use when selecting the data for this model.
	 * Setting this value to null reverts back to the default order by
	 * for the underlying entity, if one has been specified
	 * @return the {@link Value} controlling the order by clause
	 * @see EntityDefinition#orderBy()
	 */
	Value<OrderBy> orderBy();

	/**
	 * Controls the reference depth used when querying, set to override the default.
	 * Setting this value to null reverts back to the default.
	 * @return the {@link Value} controlling the reference depth
	 */
	Value<Integer> referenceDepth();

	/**
	 * Controls the reference depth for the given foreign key when querying, set to override the default.
	 * Setting this value to null reverts back to the default.
	 * @param foreignKey the foreign key
	 * @return the {@link Value} controlling the reference depth for the given foreign key
	 */
	Value<Integer> referenceDepth(ForeignKey foreignKey);

	/**
	 * It can be necessary to prevent the user from selecting too much data, when working with a large dataset.
	 * This can be done by enabling the {@link EntityQueryModel#conditionRequired()} {@link State}, which prevents a refresh as long as the
	 * {@link ObservableState} controlled via this method is disabled. The default {@link ObservableState} is simply {@link EntityConditions#enabled()}.
	 * Override for a more fine-grained control, such as requiring a specific column condition to be enabled.
	 * <p>A {@link DataSource} bringing a condition of its own, which no condition model shows, is not asked while this
	 * state is inactive and a condition is required: a state of its own combined with the default one says when it is.
	 * @return the {@link Value} controlling the {@link ObservableState} specifying if enough conditions are enabled for a safe refresh
	 * @see #conditionRequired()
	 */
	Value<ObservableState> conditionEnabled();

	/**
	 * A {@link Value} controlling the data source. Use this to replace the default one.
	 * @return the {@link Value} controlling the data source
	 */
	Value<DataSource> dataSource();

	/**
	 * Provides the entities of a query, in two steps.
	 * <p>{@link #prepare(Select)} is called on the thread asking for the query, the UI thread when a table is refreshed,
	 * and is where anything the fetch is based on is read: a value, the selection of another model. It returns the fetch,
	 * which is performed on a background thread when the refresh is asynchronous, and uses what was prepared: what it
	 * read then instead would be read some time after the query was asked for.
	 * <p>A data source does not change the conditions: the {@link Select} it is given is what the query is, and what
	 * {@link EntityConditions#modified()} is compared with. A condition from elsewhere is set as
	 * {@link EntityConditions#additional() an additional condition} when its source changes, and is then a part of the {@link Select}.
	 * A condition for this query alone is added to a {@link Select#copy() copy} of the {@link Select}, the conditions unaffected.
	 * <p>A data source is asked only when there is a query: whether a {@link #conditionRequired() required condition} is
	 * {@link #conditionEnabled() enabled} is decided by the query model, before the data source and whichever one it is,
	 * the result being empty when it is not.
	 */
	interface DataSource {

		/**
		 * @param select the query as prepared by the query model, from its conditions, attributes, limit and order as they are
		 * @return the fetch, returning the entities
		 */
		Supplier<List<Entity>> prepare(Select select);
	}

	/**
	 * Manages the attributes to include and exclude when querying.
	 * <p>
	 * The final set of attributes is computed as: {@code (defaults ∪ included) \ excluded}
	 * <p>
	 * Provides runtime configuration of which attributes to load:
	 * <ul>
	 *   <li>{@link #defaults()} - Override the base set of attributes (normally those with {@code .selected(true)})</li>
	 *   <li>{@link #included()} - Add attributes beyond the defaults (e.g., lazy-loaded columns)</li>
	 *   <li>{@link #excluded()} - Remove attributes from the final set</li>
	 * </ul>
	 */
	interface SelectAttributes {

		/**
		 * Returns the {@link ValueSet} controlling the default attributes to use as the base set when querying entities.
		 * <p>
		 * When empty, the entity definition's default selected attributes (those marked with {@code .selected(true)})
		 * are used. When non-empty, these attributes completely replace the entity definition defaults.
		 * <p>
		 * This allows complete control over the base attribute set, rather than just adding to or removing from defaults.
		 * <p>
		 * The final attribute set is: {@code (defaults ∪ included) \ excluded}
		 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityQueryModelSnippets" region = "defaults":
		 * // Replace defaults with a minimal set // @start region=defaults
		 * EntityQueryModel query = tableModel.query();
		 * query.attributes().defaults().set(List.of(Employee.ID, Employee.LASTNAME));
		 * tableModel.items().refresh();
		 *
		 * // Revert to entity definition defaults
		 * query.attributes().defaults().clear();
		 * tableModel.items().refresh(); // @end}
		 * @return the {@link ValueSet} controlling the default base attributes
		 * @see #included()
		 * @see #excluded()
		 */
		ValueSet<Attribute<?>> defaults();

		/**
		 * Returns the {@link ValueSet} controlling additional attributes to include when querying entities,
		 * beyond the default selected attributes.
		 * <p>
		 * An empty {@link ValueSet} means no additional attributes will be included - only the defaults
		 * (those marked with {@code .selected(true)}) will be loaded.
		 * <p>
		 * This is particularly useful for including lazy-loaded attributes on-demand without having to
		 * replace the entire default attribute set.
		 * <p>
		 * The final attribute set is: {@code (defaults ∪ included) \ excluded}
		 * {@snippet class = "is.codion.demos.world.javadoc.EntityQueryModelSnippets" region = "included":
		 * // Include a lazy blob column on-demand // @start region=included
		 * EntityQueryModel query = tableModel.query();
		 * query.attributes().included().add(Country.FLAG);
		 * tableModel.items().refresh();
		 *
		 * // Remove the lazy attribute
		 * query.attributes().included().remove(Country.FLAG);
		 * tableModel.items().refresh(); // @end}
		 * @return the {@link ValueSet} controlling additional attributes to include
		 * @see #excluded()
		 */
		ValueSet<Attribute<?>> included();

		/**
		 * Returns the {@link ValueSet} controlling attributes to exclude when querying entities.
		 * <p>
		 * These attributes are removed from the final set after applying defaults and {@link #included()}.
		 * <p>
		 * Note that primary key attributes are always included regardless of exclusions,
		 * and attributes required by included foreign keys cannot be excluded.
		 * <p>
		 * The final attribute set is: {@code (defaults ∪ included) \ excluded}
		 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityQueryModelSnippets" region = "excluded":
		 * // Exclude expensive computed columns // @start region=excluded
		 * EntityQueryModel query = tableModel.query();
		 * query.attributes().excluded().add(Artist.NUMBER_OF_TRACKS);
		 * tableModel.items().refresh();
		 *
		 * // Re-include the column
		 * query.attributes().excluded().remove(Artist.NUMBER_OF_TRACKS);
		 * tableModel.items().refresh(); // @end}
		 * @return the {@link ValueSet} controlling attributes to exclude
		 * @see #included()
		 */
		ValueSet<Attribute<?>> excluded();

		/**
		 * @param attribute the attribute
		 * @return a {@link State} controlling whether the given attribute is included
		 * @see #included()
		 */
		State included(Attribute<?> attribute);

		/**
		 * @param attribute the attribute
		 * @return a {@link State} controlling whether the given attribute is excluded
		 * @see #excluded()
		 */
		State excluded(Attribute<?> attribute);
	}
}
