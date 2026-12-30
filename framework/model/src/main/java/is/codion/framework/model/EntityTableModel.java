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

import is.codion.common.model.component.table.FilterTableModel;
import is.codion.common.model.condition.TableConditions;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ForeignKey;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.function.Consumer;
import java.util.prefs.Preferences;

import static is.codion.common.utilities.Configuration.booleanValue;
import static is.codion.common.utilities.Configuration.enumValue;
import static java.util.Objects.requireNonNull;

/**
 * Specifies a table model containing {@link Entity} instances.
 * @param <E> the {@link EntityEditModel} type
 * @param <R> the {@link EntityEditor} type
 */
public interface EntityTableModel<E extends EntityEditModel<R>, R extends EntityEditor<R>> extends FilterTableModel<Entity, Attribute<?>> {

	/**
	 * Specifies the default action a table model takes when entities are inserted via its edit model.
	 * <ul>
	 * <li>Value type: {@link OnInsert}
	 * <li>Default value: {@link OnInsert#PREPEND}
	 * </ul>
	 */
	PropertyValue<OnInsert> ON_INSERT = enumValue(EntityTableModel.class.getName() + ".onInsert", OnInsert.class, OnInsert.PREPEND);

	/**
	 * Specifies whether the {@link #sort()} model order is used as a basis for the {@link EntityQueryModel} order by clause.
	 * Note that this only applies to {@link Column} based attributes.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 */
	PropertyValue<Boolean> ORDER_QUERY = booleanValue(EntityTableModel.class.getName() + ".orderQuery", false);

	/**
	 * Defines the actions a table model can perform when entities are inserted via the associated edit model
	 */
	enum OnInsert {
		/**
		 * This table model does nothing when entities are inserted via the associated edit model
		 */
		DO_NOTHING,
		/**
		 * The entities inserted via the associated edit model are prepended to the model rows,
		 * the rows are then sorted if sorting is enabled.
		 */
		PREPEND,
		/**
		 * The entities inserted via the associated edit model are appended to the model rows,
		 * the rows are then sorted if sorting is enabled.
		 */
		APPEND
	}

	/**
	 * @return the type of the entity this table model is based on
	 */
	EntityType entityType();

	/**
	 * <p>Typically the single self-managing connection shared by all models of an application,
	 * safe to hold on to and use for its lifetime, see {@link EntityApplicationModel#connection()}.
	 * @return the connection used by this table model
	 */
	EntityConnection connection();

	/**
	 * @return the underlying domain entities
	 */
	Entities entities();

	/**
	 * @return the definition of the underlying entity
	 */
	EntityDefinition entityDefinition();

	/**
	 * Returns the {@link EntityEditModel} associated with this table model
	 * @return the edit model associated with this table model
	 */
	E editModel();

	/**
	 * Returns the {@link EntityEditor} associated with this table model
	 * @return the editor associated with this table model
	 */
	R editor();

	/**
	 * Replaces the given entities in this table model
	 * @param entities the entities to replace
	 */
	void replace(Collection<Entity> entities);

	/**
	 * Refreshes the entities with the given keys by re-selecting them from the underlying database.
	 * @param keys the keys of the entities to refresh
	 */
	void refresh(Collection<Entity.Key> keys);

	/**
	 * An entity added which the {@link #editor()} holds, one inserted without
	 * {@link EntityEditor.EditorTasks#insert(boolean) clearing} it, is selected, unless filtered out.
	 * @return the {@link Value} controlling the action to perform when entities are inserted via the associated edit model
	 * @see #ON_INSERT
	 */
	Value<OnInsert> onInsert();

	/**
	 * @return the {@link State} controlling whether entities that are deleted via the associated edit model
	 * should be automatically removed from this table model
	 */
	State removeDeleted();

	/**
	 * Selects entities according to the primary keys in {@code primaryKeys}
	 * @param keys the primary keys of the entities to select
	 */
	void select(Collection<Entity.Key> keys);

	/**
	 * Specifies whether the current {@link #sort()} order is used as a basis for the {@link EntityQueryModel} order by clause.
	 * Note that this only applies to column attributes.
	 * @return the {@link State} controlling whether the current sort order should be used as a basis for the query order by clause
	 */
	State orderQuery();

	/**
	 * @return the underlying query model
	 */
	EntityQueryModel query();

	/**
	 * Stores the model-owned persistent state of this table model - the query condition settings,
	 * filter settings and sort order - to the given preferences node.
	 * May be overridden to persist custom state, in which case {@code super.store(preferences)} should
	 * be called in order to retain the default state.
	 * <p>The keys {@code conditions}, {@code filters} and {@code sort} are stored in the given node, along with
	 * the {@code edit} child node of the edit model, so custom state needs other names.
	 * @param preferences the preferences node to store to
	 * @see #restore(Preferences)
	 */
	void store(Preferences preferences);

	/**
	 * Restores the model-owned persistent state of this table model - the query condition settings,
	 * filter settings and sort order - from the given preferences node.
	 * @param preferences the preferences node to restore from
	 * @see #store(Preferences)
	 */
	void restore(Preferences preferences);

	/**
	 * @return the {@link EntityRowEditor}
	 */
	EntityRowEditor rowEditor();

	/**
	 * Configures an {@link EntityTableModel} when instantiated.
	 */
	interface Config {

		/**
		 * Configures the query condition model, the builder received being initialized with the entity type and
		 * connection of the edit model. Replaces any previous configuration.
		 * @param conditions configures the condition model builder
		 * @return this Config instance
		 * @see EntityConditions.Builder#exclude(Attribute[])
		 * @see EntityConditions.Builder#condition(Column, Consumer)
		 */
		Config conditions(Consumer<EntityConditions.Builder> conditions);

		/**
		 * Configures the column filters, the builder received providing a filter for each filterable column,
		 * initialized with its defaults. Replaces any previous configuration.
		 * @param filters configures the filters
		 * @return this Config instance
		 * @see FilterTableModel.Builder#filters(Consumer)
		 */
		Config filters(Consumer<TableConditions.Builder<Attribute<?>>> filters);
	}

	/**
	 * Controls table model editing
	 */
	interface EntityRowEditor {

		/**
		 * @return the {@link State} controlling whether editing is enabled
		 */
		State enabled();

		/**
		 * @return the {@link Value} managing the {@link Editable} instance, which specifies whether an attribute is editable for a given entity instance
		 */
		Value<Editable> editable();

		/**
		 * @param entity the entity
		 * @param attribute the attribute
		 * @return true if the given attribute is editable for the given entity
		 * @see #enabled()
		 * @see #editable()
		 */
		default boolean editable(Entity entity, Attribute<?> attribute) {
			return enabled().is() && editable().getOrThrow().is(entity, attribute);
		}

		/**
		 * Updates the value of the given attribute in the given entity.
		 * @param value the value to set
		 * @param entity the entity
		 * @param attribute the attribute
		 * @param <T> the attribute type
		 * @throws IllegalArgumentException in case the entity does not hold the value, the table query leaving it out for example
		 * @throws IllegalStateException in case the attribute is not editable
		 * @see #editable(Entity, Attribute)
		 */
		<T> void set(@Nullable T value, Entity entity, Attribute<T> attribute);

		/**
		 * Specifies whether an attribute is editable for a given entity instance.
		 */
		interface Editable {

			/**
			 * @param entity the entity
			 * @param attribute the attribute
			 * @return true if the given attribute is editable for the given entity
			 */
			default boolean is(Entity entity, Attribute<?> attribute) {
				requireNonNull(entity);
				requireNonNull(attribute);
				if (attribute instanceof ForeignKey) {
					return entity.definition().foreignKeys().updatable((ForeignKey) attribute);
				}
				if (attribute instanceof Column) {
					return entity.definition().columns().definition((Column<?>) attribute).updatable();
				}

				return false;
			}
		}
	}
}
