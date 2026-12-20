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

import is.codion.common.model.condition.ConditionModel;
import is.codion.common.model.condition.TableConditions;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.Conjunction;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.condition.Condition;

import java.util.function.Consumer;
import java.util.function.Predicate;

import static is.codion.common.utilities.Configuration.booleanValue;

/**
 * Manages the condition models associated with an entity's attributes, providing the combined
 * WHERE and HAVING conditions used when querying entities.
 * Use {@link EntityConditions#builder()} for an instance.
 */
public interface EntityConditions extends TableConditions<Attribute<?>> {

	/**
	 * Specifies whether the negative operators {@link is.codion.common.utilities.Operator#NOT_EQUAL},
	 * {@link is.codion.common.utilities.Operator#NOT_IN}, {@link is.codion.common.utilities.Operator#NOT_BETWEEN} and
	 * {@link is.codion.common.utilities.Operator#NOT_BETWEEN_EXCLUSIVE} include null values when translated to a query condition,
	 * matching exactly the rows their positive counterparts do not, the way a {@link ConditionModel} used as a filter does.
	 * If false the condition follows SQL, where no comparison to null holds, excluding rows without a value.
	 * Note that this only affects conditions based on nullable columns and foreign keys, and only the conditions created
	 * by this model, conditions created via {@link Column} and {@link ForeignKey} are always plain SQL.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 * @see ColumnConditionModel.Builder#negationIncludesNull(boolean)
	 * @see ForeignKeyConditionModel.Builder#negationIncludesNull(boolean)
	 */
	PropertyValue<Boolean> NEGATION_INCLUDES_NULL = booleanValue(EntityConditions.class.getName() + ".negationIncludesNull", true);

	/**
	 * @return the type of the entity this table condition model is based on
	 */
	EntityType entityType();

	/**
	 * @return the connection
	 */
	EntityConnection connection();

	/**
	 * Controls whether a query based on these conditions requires a condition, false by default.
	 * Requiring one keeps a query from fetching all of a large dataset by accident.
	 * <p>While a condition is required and the conditions do not satisfy the {@link Required#predicate() predicate}
	 * there is no query: the result is empty and the {@link EntityQueryModel.DataSource data source} is not asked,
	 * whichever one it is. A detail table model relies on this, being configured to require a condition when added
	 * to a master model, and thereby empty while nothing is selected in the master, see {@link EntityModel.DetailModels}.
	 * @return the {@link Required} instance
	 */
	Required required();

	/**
	 * Returns a WHERE condition based on enabled condition models which are based on non-aggregate function columns.
	 * Uses the conjunction managed by {@link #conjunction()}
	 * <p>A missing operand in an enabled condition model, a null equal operand or no in operands, means null,
	 * as in {@link ConditionModel#accepts(Object)}: equal and in become 'is null', not equal and not in 'is not null'.
	 * A comparison missing its operand, a between operator both its bounds, is no condition, every row matching it:
	 * left out with {@link Conjunction#AND}, and with {@link Conjunction#OR} leaving no condition at all.
	 * A between operator missing one bound is the comparison with the other.
	 * <p>The {@link ConditionModel#caseSensitive() case sensitivity} of a condition model applies to its equal, not equal,
	 * in and not in operators. A less than, greater than or between operator on a string or character column is
	 * compared by the database, in the order of the column's collation, whatever the case sensitivity: a database
	 * ordering text by its character codes puts every upper case letter before any lower case one, where
	 * {@link ConditionModel#accepts(Object)} compares in lower case when not case-sensitive.
	 * <p>In a string equal operand the {@link ConditionModel#WILDCARD_CHARACTER} is a wildcard and every other character
	 * is itself, as in {@link ConditionModel#accepts(Object)}, an underscore and the escape character of
	 * {@link Column#like(String)} included.
	 * <p>This is the rule of the condition models only, {@link Column#in(java.util.Collection)} and {@link ForeignKey#in(java.util.Collection)}
	 * refuse an empty collection.
	 * @return the current WHERE condition based on the state of the underlying condition models
	 */
	Condition where();

	/**
	 * Returns a HAVING condition based on enabled condition models which are based on aggregate function columns.
	 * Uses the conjunction managed by {@link #conjunction()}
	 * @return the current HAVING condition based on the state of the underlying condition models
	 */
	Condition having();

	/**
	 * Default {@link Conjunction#AND}
	 * @return the {@link Value} managing the conjunction to use in case of multiple conditions
	 */
	Value<Conjunction> conjunction();

	/**
	 * Returns the {@link ColumnConditionModel} associated with the given column.
	 * @param <T> the column value type
	 * @param column the column for which to retrieve the {@link ColumnConditionModel}
	 * @return the {@link ColumnConditionModel} associated with {@code column}
	 * @throws IllegalArgumentException in case no condition model exists for the given column
	 */
	<T> ColumnConditionModel<T> get(Column<T> column);

	/**
	 * Returns the {@link ForeignKeyConditionModel} associated with the given foreignKey.
	 * @param foreignKey the foreignKey for which to retrieve the {@link ForeignKeyConditionModel}
	 * @return the {@link ConditionModel} associated with {@code foreignKey}
	 * @throws IllegalArgumentException in case no condition model exists for the given foreignKey
	 */
	ForeignKeyConditionModel get(ForeignKey foreignKey);

	/**
	 * @return the {@link AdditionalConditions} instance, for managing additional conditions
	 */
	AdditionalConditions additional();

	/**
	 * Indicates whether the conditions differ from those of the query under way or, when none is, from those
	 * of the query whose result is the one presented: whether a refresh is called for, in order for what is presented,
	 * or about to be, to be based on the conditions as they are.
	 * <p>A query is under way from when it is prepared, as a refresh is asked for, until its result is delivered,
	 * a refresh waiting out a delay included. When it fails this state is relative to the query before it again,
	 * and when another refresh is asked for in the meantime, to the query of that one, the earlier one being discarded.
	 * <p>Until a query has been performed, and for conditions which are not those of an {@link EntityQueryModel},
	 * this state is relative to the conditions as they were when created.
	 * @return an {@link ObservableState} active when a refresh is called for
	 */
	ObservableState modified();

	/**
	 * Whether a condition is required, and which.
	 * @see #required()
	 */
	interface Required extends State {

		/**
		 * Controls the predicate the conditions must satisfy for a query while a condition is required,
		 * by default whether any condition model is enabled, null restoring the default.
		 * <p>The predicate is tested as each query is prepared, on the thread preparing it, so it may test something
		 * besides the conditions: a {@link EntityQueryModel.DataSource} bringing a condition of its own, which no
		 * condition model shows, is only asked while a condition is required when the predicate includes that condition.
		 * @return the {@link Value} controlling the predicate
		 */
		Value<Predicate<EntityConditions>> predicate();
	}

	/**
	 * Manages the additional WHERE and HAVING conditions.
	 */
	interface AdditionalConditions {

		/**
		 * Controls the additional WHERE condition, null meaning none.
		 * @return the {@link ConditionValue} instance controlling the additional WHERE condition
		 */
		ConditionValue where();

		/**
		 * Controls the additional HAVING condition, null meaning none.
		 * @return the {@link ConditionValue} instance controlling the additional HAVING condition
		 */
		ConditionValue having();
	}

	/**
	 * Manages an additional condition, null meaning none, combined with the condition of the condition models
	 * using {@link #conjunction()}.
	 * <p>The additional condition is a part of the conditions, as the condition models are: setting one which is
	 * not equal to the current one is a change, notified by {@link EntityConditions#changed()} and reflected
	 * by {@link EntityConditions#modified()}. A condition depending on something else is set again when that changes.
	 * <p>Setting a condition which is not based on the entity type of the conditions throws {@link IllegalArgumentException}.
	 */
	interface ConditionValue extends Value<Condition> {

		/**
		 * Default {@link Conjunction#AND}.
		 * @return the {@link Value} controlling the {@link Conjunction} to use when adding the additional condition
		 */
		Value<Conjunction> conjunction();
	}

	/**
	 * Builds an {@link EntityConditions}
	 */
	interface Builder {

		/**
		 * The first step in building an {@link EntityConditions}
		 */
		interface EntityTypeStep {

			/**
			 * @param entityType the underlying entity type
			 * @return the {@link ConnectionStep}
			 */
			ConnectionStep entityType(EntityType entityType);
		}

		/**
		 * The second step in building an {@link EntityConditions}
		 */
		interface ConnectionStep {

			/**
			 * @param connection a {@link EntityConnection} instance
			 * @return the {@link Builder}
			 */
			Builder connection(EntityConnection connection);
		}

		/**
		 * Excludes the given columns and foreign keys, no condition model being created for them, replacing those
		 * excluded before.
		 * @param attributes the columns and foreign keys to exclude
		 * @return this builder
		 */
		Builder exclude(Attribute<?>... attributes);

		/**
		 * Configures the condition model for the given column, the builder received being initialized with the
		 * column defaults. Replaces any previous configuration of the given column.
		 * @param column the column
		 * @param condition configures the condition model builder
		 * @param <T> the column type
		 * @return this builder
		 */
		<T> Builder condition(Column<T> column, Consumer<ColumnConditionModel.Builder<T>> condition);

		/**
		 * Configures the condition model for the given foreign key, the builder received being initialized with the
		 * foreign key defaults, the caption included. Replaces any previous configuration of the given foreign key.
		 * @param foreignKey the foreign key
		 * @param condition configures the condition model builder
		 * @return this builder
		 */
		Builder condition(ForeignKey foreignKey, Consumer<ForeignKeyConditionModel.Builder> condition);

		/**
		 * @return a new {@link EntityConditions} instance
		 * @throws IllegalArgumentException in case an excluded or configured attribute is not a column or foreign key
		 * of the underlying entity, or is both excluded and configured
		 */
		EntityConditions build();
	}

	/**
	 * @return a {@link Builder.EntityTypeStep}
	 */
	static Builder.EntityTypeStep builder() {
		return DefaultEntityConditions.DefaultBuilder.ENTITY_TYPE_STEP;
	}
}
