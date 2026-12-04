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
 * Copyright (c) 2008 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.model;

import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKeyDefinition;
import is.codion.framework.domain.entity.condition.Condition;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static is.codion.common.utilities.Configuration.booleanValue;
import static is.codion.common.utilities.Configuration.integerValue;

/**
 * Searches for entities based on a search text and set of String based condition columns.
 * Factory for {@link EntitySearchModel.Builder} instances via {@link EntitySearchModel#builder()}.
 */
public interface EntitySearchModel {

	/**
	 * Specifies whether search models respond to persistence events, by replacing the selected entity when updated and clearing it when deleted
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 * @see Builder#persistenceAware(boolean)
	 * @see EntityEditor#PUBLISH_PERSISTENCE_EVENTS
	 */
	PropertyValue<Boolean> PERSISTENCE_AWARE =
					booleanValue(EntitySearchModel.class.getName() + ".persistenceAware", true);

	/**
	 * Specifies the default search result limit, that is, the maximum number of results, null meaning no limit
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: null
	 * </ul>
	 */
	PropertyValue<Integer> DEFAULT_LIMIT = integerValue(EntitySearchModel.class.getName() + ".defaultLimit");

	/**
	 * Specifies whether a wildcard is prepended to the search string by default
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 * @see Settings#wildcardPrefix()
	 */
	PropertyValue<Boolean> WILDCARD_PREFIX =
					booleanValue(EntitySearchModel.class.getName() + ".wildcardPrefix", true);

	/**
	 * Specifies whether a wildcard is appended to the search string by default
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 * @see Settings#wildcardPostfix()
	 */
	PropertyValue<Boolean> WILDCARD_POSTFIX =
					booleanValue(EntitySearchModel.class.getName() + ".wildcardPostfix", true);

	/**
	 * Specifies whether spaces in the search string are replaced with wildcards by default
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 * @see Settings#spaceAsWildcard()
	 */
	PropertyValue<Boolean> SPACE_AS_WILDCARD =
					booleanValue(EntitySearchModel.class.getName() + ".spaceAsWildcard", true);

	/**
	 * Specifies whether searching is case-sensitive by default
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 * @see Settings#caseSensitive()
	 */
	PropertyValue<Boolean> CASE_SENSITIVE =
					booleanValue(EntitySearchModel.class.getName() + ".caseSensitive", false);

	/**
	 * @return the underlying {@link EntityDefinition}
	 */
	EntityDefinition entityDefinition();

	/**
	 * @return the connection used by this search model
	 */
	EntityConnection connection();

	/**
	 * @return the {@link Search}
	 */
	Search search();

	/**
	 * @return the selection
	 */
	Selection selection();

	/**
	 * @return the columns used when performing a search
	 */
	Collection<Column<String>> columns();

	/**
	 * @return the {@link Value} controlling the search result limit
	 */
	Value<Integer> limit();

	/**
	 * <p>Controls the additional search condition supplier used when performing the next search.
	 * <p>The supplied condition is AND'ed to the actual search condition.
	 * <p>NOTE, this does not affect the currently selected value(s), if any.
	 * <p>The condition supplier may not return null, doing so will cause an exception when searching.
	 * @return the {@link Value} controlling the additional condition supplier
	 */
	Value<Supplier<Condition>> condition();

	/**
	 * @return the {@link Filter} instance
	 */
	Filter filter();

	/**
	 * @return the settings associated with each search column
	 */
	Map<Column<String>, Settings> settings();

	/**
	 * Controls the foreign key filters for a {@link EntitySearchModel}, applied when searching, AND'ed to the
	 * search condition and {@link EntitySearchModel#condition()}.
	 * <p>NOTE, these do not affect the currently selected entity, if any.
	 */
	interface Filter {

		/**
		 * Returns a filter based on the given foreign key. A strict filter without keys results in an empty
		 * search result, without querying, a non-strict one includes entities with a null reference.
		 * @param foreignKey the foreign key
		 * @return a foreign key filter
		 * @throws IllegalArgumentException in case the foreign key is not associated with the underlying entity
		 * @see ForeignKeyFilter#strict()
		 */
		ForeignKeyFilter get(ForeignKey foreignKey);
	}

	/**
	 * Manages the search strings and provides search results.
	 */
	interface Search {

		/**
		 * The search string, in which {@code %} stands for any number of characters, none included,
		 * as a space does with {@link Settings#spaceAsWildcard()}, and every other character is searched for as it is.
		 * @return the {@link Value} representing the search string
		 */
		Value<String> string();

		/**
		 * Performs a query based on the current search configuration and returns the result.
		 * Note that the number of search results may be limited via {@link #limit()}.
		 * @return a list containing the entities fulfilling the current condition
		 * @throws IllegalStateException in case no search columns are specified
		 * @see #limit()
		 * @see #string()
		 */
		List<Entity> perform();
	}

	/**
	 * Controls the selection
	 */
	interface Selection {

		/**
		 * Note that this value notifies when the selected instance changes, also when an entity equal
		 * to the selected one replaces it, as happens when the selected entity is updated.
		 * @return a {@link Value} controlling the selected entity
		 */
		Value<Entity> entity();

		/**
		 * @return an {@link ObservableState} indicating whether a selection is present
		 */
		ObservableState present();

		/**
		 * Clears the selection
		 */
		void clear();
	}

	/**
	 * Column search settings
	 */
	interface Settings {

		/**
		 * @return a State representing whether a wildcard is automatically prepended to the search string
		 * @see #WILDCARD_PREFIX
		 */
		State wildcardPrefix();

		/**
		 * @return a State representing whether a wildcard is automatically appended to the search string
		 * @see #WILDCARD_POSTFIX
		 */
		State wildcardPostfix();

		/**
		 * @return a State representing whether spaces in the search string are automatically replaced with wildcards
		 * @see #SPACE_AS_WILDCARD
		 */
		State spaceAsWildcard();

		/**
		 * @return a State representing whether the search is case-sensitive
		 * @see #CASE_SENSITIVE
		 */
		State caseSensitive();
	}

	/**
	 * A builder for a {@link EntitySearchModel}.
	 */
	interface Builder {

		/**
		 * Specifies the entity type, either directly or derived from a {@link ForeignKey}.
		 * Provides a {@link ConnectionStep}
		 */
		interface EntityTypeStep {

			/**
			 * @param entityType the type of the entity this search model should represent
			 * @return a new {@link ConnectionStep} instance
			 */
			ConnectionStep entityType(EntityType entityType);

			/**
			 * <p>This method configures the resulting {@link EntitySearchModel} according to the given foreign key.
			 * <p>If the foreign key has select attributes defined, those are set in the search model, along with the
			 * columns the foreign key references, so that the entity selected sets them, the primary key and foreign key
			 * columns always included, see {@link EntitySearchModel.Builder#attributes(Collection)}.
			 * @param foreignKey the foreign key which referenced entity type this search model should represent
			 * @return a new {@link ConnectionStep} instance
			 * @see ForeignKeyDefinition#include()
			 * @see EntitySearchModel.Builder#attributes(Collection)
			 */
			ConnectionStep foreignKey(ForeignKey foreignKey);
		}

		/**
		 * Provides a {@link Builder}
		 */
		interface ConnectionStep {

			/**
			 * @param connection an EntityConnection instance
			 * @return a new {@link Builder} instance
			 */
			Builder connection(EntityConnection connection);
		}

		/**
		 * @param columns the columns to search
		 * @return this builder
		 * @throws IllegalArgumentException in case {@code columns} is empty or a column is not associated with the underlying entity
		 */
		Builder search(Column<String>... columns);

		/**
		 * @param columns the columns to search
		 * @return this builder
		 * @throws IllegalArgumentException in case {@code columns} is empty or a column is not associated with the underlying entity
		 */
		Builder search(Collection<Column<String>> columns);

		/**
		 * <p>The condition supplier may not return null, doing so will cause an exception when searching.
		 * @param condition the additional condition supplier to use when performing the search
		 * @return this builder instance
		 */
		Builder condition(Supplier<Condition> condition);

		/**
		 * Note that the primary key and foreign key column values are always included, the latter so that the entity
		 * selected can select the one it references in a linked model, see {@link ForeignKeyFilter#link(EntityComboBoxModel)}.
		 * @param attributes the attributes to include when querying entities from the database, an empty Collection means all
		 * @return this builder
		 * @throws IllegalArgumentException in case an attribute is not associated with the underlying entity
		 */
		Builder attributes(Collection<? extends Attribute<?>> attributes);

		/**
		 * Links the given combo box model representing foreign key entities to this search model
		 * so that selection in the foreign key model filters this model.
		 * @param foreignKey the foreign key
		 * @param filterModel the combo box model filtering this model
		 * @return this builder instance
		 * @see ForeignKeyFilter#link(EntityComboBoxModel)
		 */
		Builder filter(ForeignKey foreignKey, EntityComboBoxModel filterModel);

		/**
		 * Links the given search model representing foreign key entities to this search model
		 * so that selection in the foreign key model filters this model.
		 * @param foreignKey the foreign key
		 * @param filterModel the search model filtering this model
		 * @return this builder instance
		 * @see ForeignKeyFilter#link(EntitySearchModel)
		 */
		Builder filter(ForeignKey foreignKey, EntitySearchModel filterModel);

		/**
		 * Defaults to {@link EntityDefinition#orderBy()}.
		 * @param orderBy the {@link OrderBy} to use when querying entities from the database
		 * @return this builder
		 */
		Builder orderBy(OrderBy orderBy);

		/**
		 * @param persistenceAware controls whether this search model should respond to entity persistence events,
		 * by replacing the selected entity when updated and clearing it when deleted
		 * @return this builder instance
		 * @see PersistenceEvents
		 */
		Builder persistenceAware(boolean persistenceAware);

		/**
		 * @param limit the search result limit, null for no limit
		 * @return this builder
		 */
		Builder limit(@Nullable Integer limit);

		/**
		 * @return a new {@link EntitySearchModel} based on this builder
		 */
		EntitySearchModel build();
	}

	/**
	 * @return a {@link Builder.EntityTypeStep} instance
	 * @see is.codion.framework.domain.entity.EntityDefinition.Columns#searchable()
	 */
	static Builder.EntityTypeStep builder() {
		return DefaultEntitySearchModel.DefaultBuilder.ENTITY_TYPE;
	}
}
