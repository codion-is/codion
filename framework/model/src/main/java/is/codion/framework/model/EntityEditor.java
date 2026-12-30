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

import is.codion.common.db.exception.DatabaseException;
import is.codion.common.model.component.combobox.FilterComboBoxModel;
import is.codion.common.reactive.observable.Observable;
import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.ObservableValueSet;
import is.codion.common.reactive.value.Value;
import is.codion.common.reactive.value.ValueSet;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.common.utilities.proxy.ProxyBuilder;
import is.codion.common.utilities.proxy.ProxyBuilder.ProxyMethod;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.exception.EntityModifiedException;
import is.codion.framework.db.exception.UpdateEntityException;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.EntityValidator;
import is.codion.framework.domain.entity.EntityValidator.Operation;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKeyDefinition;
import is.codion.framework.domain.entity.attribute.PropertyDefinition;
import is.codion.framework.domain.entity.attribute.ValueAttributeDefinition;
import is.codion.framework.domain.entity.exception.AttributeValidationException;
import is.codion.framework.domain.entity.exception.EntityValidationException;
import is.codion.framework.domain.entity.exception.UncheckedEntityValidationException;
import is.codion.framework.model.AbstractEntityEditor.DefaultDetailEditors;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static is.codion.common.utilities.Configuration.booleanValue;
import static java.util.Objects.requireNonNull;

/**
 * Provides edit access to an underlying entity.
 * @param <R> the editor type
 */
public interface EntityEditor<R extends EntityEditor<R>> {

	/**
	 * Specifies whether editors publish their insert, update and delete events to {@link PersistenceEvents}
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 * @see EntityEditor.Settings#publishPersistenceEvents()
	 */
	PropertyValue<Boolean> PUBLISH_PERSISTENCE_EVENTS = booleanValue(EntityEditor.class.getName() + ".publishPersistenceEvents", true);

	/**
	 * Specifies whether foreign key values should persist by default when defaults are set
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 * @see EditorEntity#defaults()
	 */
	PropertyValue<Boolean> PERSIST_FOREIGN_KEYS = booleanValue(EntityEditor.class.getName() + ".persistForeignKeys", true);

	/**
	 * @return the underlying domain entities
	 */
	Entities entities();

	/**
	 * @return the entity definition
	 */
	EntityDefinition entityDefinition();

	/**
	 * @return the connection
	 */
	EntityConnection connection();

	/**
	 * @return the editor settings
	 */
	Settings settings();

	/**
	 * @return the {@link PersistEvents}
	 */
	PersistEvents events();

	/**
	 * @return the {@link EditorEntity} instance
	 */
	EditorEntity entity();

	/**
	 * Controls the validator used by this editor.
	 * @return the {@link Value} controlling the validator
	 * @see #validate(Entity)
	 */
	Value<EntityValidator> validator();

	/**
	 * Validates the current state of the entity
	 * @throws EntityValidationException in case the entity is invalid
	 */
	void validate() throws EntityValidationException;

	/**
	 * Validates the value associated with the given attribute, using the underlying validator.
	 * @param attribute the attribute the value is associated with
	 * @throws AttributeValidationException if the given value is not valid for the given attribute
	 */
	void validate(Attribute<?> attribute) throws AttributeValidationException;

	/**
	 * Validates the given entities, using the underlying validator.
	 * For entities of a type other than this editor is based on,
	 * their respective validators are used.
	 * @param entities the entities to validate
	 * @throws EntityValidationException on finding the first invalid entity
	 * @see EntityDefinition#validator()
	 */
	void validate(Collection<Entity> entities) throws EntityValidationException;

	/**
	 * Validates the given entity, using the underlying validator.
	 * For entities of a type other than this editor is based on,
	 * their respective validators are used.
	 * <p>An existing entity is validated for {@link Operation#UPDATE}, others for {@link Operation#INSERT}.
	 * @param entity the entity to validate
	 * @throws EntityValidationException in case the entity is invalid
	 * @throws NullPointerException in case the entity is null
	 */
	void validate(Entity entity) throws EntityValidationException;

	/**
	 * Returns the {@link EditorValue} instance representing {@code attribute} in this {@link EntityEditor}.
	 * @param attribute the attribute
	 * @param <T> the value type
	 * @return the {@link EditorValue} representing the given attribute
	 */
	<T> EditorValue<T> value(Attribute<T> attribute);

	/**
	 * @return the {@link SearchModels} instance
	 */
	SearchModels searchModels();

	/**
	 * @return the {@link ComboBoxModels} instance
	 */
	ComboBoxModels comboBoxModels();

	/**
	 * @return the {@link DetailEditors} instance
	 */
	DetailEditors<R> detail();

	/**
	 * @return the {@link EditorPersistence} used by this editor
	 */
	EditorPersistence persistence();

	/**
	 * @return the {@link EditorValues}
	 */
	EditorValues values();

	/**
	 * @return the {@link EditorTasks} instance
	 */
	EditorTasks tasks();

	/**
	 * @param connection the connection to use
	 * @return the {@link EditorTasks} instance
	 */
	EditorTasks tasks(EntityConnection connection);

	/**
	 * Note: This method must be called on the UI thread in case a panel has been based on this editor.
	 * Performs an insert on the active entity, sets the primary key values of the active entity
	 * according to the primary key of the inserted entity
	 * <p>A null in a column whose default the database provides is left out of the insert, see {@link EditorTasks#insert()}.
	 * @return the inserted entity
	 * @throws DatabaseException in case of a database exception
	 * @throws EntityValidationException in case validation fails, or the {@link #persistence()} refuses
	 * @throws IllegalStateException in case inserting is not enabled
	 * @see PersistEvents.BeforePersist#insert()
	 * @see PersistEvents.AfterPersist#insert()
	 * @see EntityEditor.Settings#insertEnabled()
	 * @see EntityEditor#validate(Entity)
	 */
	Entity insert() throws EntityValidationException;

	/**
	 * Note: This method must be called on the UI thread in case a panel has been based on this editor.
	 * Performs an insert on the active entity, as {@link #insert()} does, the editor then reset to its default values in
	 * case {@code clear} is true, see {@link EditorTasks#insert(boolean)}.
	 * @param clear true if the editor is to be reset, false if it is to hold the entity inserted
	 * @return the inserted entity
	 * @throws DatabaseException in case of a database exception
	 * @throws EntityValidationException in case validation fails, or the {@link #persistence()} refuses
	 * @throws IllegalStateException in case inserting is not enabled
	 * @see #insert()
	 */
	Entity insert(boolean clear) throws EntityValidationException;

	/**
	 * Note: This method must be called on the UI thread in case a panel has been based on this editor.
	 * Performs an insert on the given entities.
	 * @param entities the entities to insert
	 * @return a list containing the inserted entities
	 * @throws DatabaseException in case of a database exception
	 * @throws EntityValidationException in case validation fails, or the {@link #persistence()} refuses
	 * @throws IllegalStateException in case inserting is not enabled
	 * @see PersistEvents.BeforePersist#insert()
	 * @see PersistEvents.AfterPersist#insert()
	 * @see EntityEditor.Settings#insertEnabled()
	 * @see EntityEditor#validate(Entity)
	 */
	Collection<Entity> insert(Collection<Entity> entities) throws EntityValidationException;

	/**
	 * Note: This method must be called on the UI thread in case a panel has been based on this editor.
	 * Performs an update on the active entity
	 * @return the updated entity
	 * @throws DatabaseException in case of a database exception
	 * @throws EntityModifiedException in case the entity has been modified since it was loaded
	 * @throws EntityValidationException in case validation fails, or the {@link #persistence()} refuses
	 * @throws IllegalStateException in case updating is not enabled, or the active entity is not modified
	 * @throws UpdateEntityException in case there is a mismatch between expected and actual number of updated rows
	 * @see PersistEvents.BeforePersist#update()
	 * @see PersistEvents.AfterPersist#update()
	 * @see EntityEditor.Settings#updateEnabled()
	 * @see EntityEditor#validate(Entity)
	 */
	Entity update() throws EntityValidationException;

	/**
	 * Note: This method must be called on the UI thread in case a panel has been based on this editor.
	 * Updates the given entities.
	 * @param entities the entities to update
	 * @return the updated entities
	 * @throws DatabaseException in case of a database exception
	 * @throws EntityModifiedException in case an entity has been modified since it was loaded
	 * @throws EntityValidationException in case validation fails, or the {@link #persistence()} refuses
	 * @throws IllegalStateException in case updating is not enabled, or any of the given entities are not modified
	 * @throws UpdateEntityException in case there is a mismatch between expected and actual number of updated rows
	 * @see PersistEvents.BeforePersist#update()
	 * @see PersistEvents.AfterPersist#update()
	 * @see EntityEditor.Settings#updateEnabled()
	 * @see EntityEditor#validate(Entity)
	 */
	Collection<Entity> update(Collection<Entity> entities) throws EntityValidationException;

	/**
	 * Note: This method must be called on the UI thread in case a panel has been based on this editor.
	 * Performs a delete on the active entity.
	 * @return the deleted entity
	 * @throws DatabaseException in case of a database exception
	 * @throws IllegalStateException in case deleting is not enabled
	 * @throws UncheckedEntityValidationException in case the {@link #persistence()} refuses
	 * @see PersistEvents.BeforePersist#delete()
	 * @see PersistEvents.AfterPersist#delete()
	 * @see EntityEditor.Settings#deleteEnabled()
	 */
	Entity delete();

	/**
	 * Note: This method must be called on the UI thread in case a panel has been based on this editor.
	 * Deletes the given entities.
	 * @param entities the entities to delete
	 * @return the deleted entities
	 * @throws DatabaseException in case of a database exception
	 * @throws IllegalStateException in case deleting is not enabled
	 * @throws UncheckedEntityValidationException in case the {@link #persistence()} refuses
	 * @see PersistEvents.BeforePersist#delete()
	 * @see PersistEvents.AfterPersist#delete()
	 * @see EntityEditor.Settings#deleteEnabled()
	 */
	Collection<Entity> delete(Collection<Entity> entities);

	/**
	 * @param entityType the entity type
	 * @return an editor based on the given type
	 */
	R create(EntityType entityType);

	/**
	 * @param entityType the entity type
	 * @param componentModels the component models
	 * @return an editor based on the given type
	 */
	R create(EntityType entityType, ComponentModels componentModels);

	/**
	 * <p>Represents a background enabled task for entities, used for inserting, updating, deleting, refreshing, setting or replacing,
	 * split up for use with a background thread.
	 * <p>A {@link EditorTask} captures entity state and, where applicable, fires "before" events at creation time.
	 * It should be executed promptly after creation, not cached for later use.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityEditorSnippets" region = "task":
	 * // Must be called on the UI thread, fires "before" events and captures entity state // @start region=task
	 * EditorTask<Entity> task = editor.tasks().insert();
	 *
	 * // Can safely be called in a background thread
	 * EditorTask.Result<Entity> result = task.perform();
	 *
	 * // Must be called on the UI thread, fires "after" events
	 * Entity insertedEntity = result.handle(); // @end}
	 * <p>The split is not a transaction boundary. {@link #perform()} does the work and commits it where the task
	 * persists; {@link Result#handle()} only announces it. A result that is never handled therefore leaves the work
	 * done and nothing notified - no "after" event, no {@link PersistenceEvents} publication, no editor state
	 * refreshed. Handle every result you perform.
	 * @param <T> the result type
	 * @see EditorTasks
	 */
	@FunctionalInterface
	interface EditorTask<T> {

		/**
		 * Performs the task. May be called on a background thread.
		 * @return the task result
		 * @throws UncheckedEntityValidationException in case the {@link EntityPersistence} refuses
		 */
		Result<T> perform();

		/**
		 * The task result
		 * @param <T> the result type
		 */
		@FunctionalInterface
		interface Result<T> {

			/**
			 * Notifies listeners that the task has been performed.
			 * Must be called on the UI thread if the editor is linked to UI components.
			 * @return the entities involved
			 */
			T handle();
		}
	}

	/**
	 * Manages the {@link EntityPersistence} used by this editor, by default the one provided for the entity type by the
	 * {@link EntityPersistence.Factory} registered for its domain, if any.
	 */
	interface EditorPersistence {

		/**
		 * @return the {@link EntityPersistence} used by this editor
		 */
		EntityPersistence get();

		/**
		 * Replaces the persistence this editor uses, by default the one the domain's {@link EntityPersistence.Factory}
		 * provides for its entity type. Where that one does something of its own, recording each change for example, wrap
		 * it rather than replace it: the one set calling the one {@link #get()} returns before.
		 * @param persistence the {@link EntityPersistence} to use, null for the factory's
		 */
		void set(@Nullable EntityPersistence persistence);
	}

	/**
	 * <p>Provides factory methods for creating {@link EditorTask} instances.
	 * <p>Each factory method validates the input, captures entity state and fires "before" events.
	 * Must be called on the UI thread if the editor is linked to UI components.
	 * The returned task should be executed promptly, not cached for later use.
	 * <p>The result of a task persisting the active entity replaces it with the one persisted, or resets it after a
	 * delete, or an insert {@link #insert(boolean) clearing} it, unless the editor has moved on to another entity since the
	 * task was created, being set, replaced by one with another primary key, or reset, which it then leaves alone, the
	 * "after" events firing all the same. An edit made to the active entity meanwhile does not move it on, and is overwritten.
	 */
	interface EditorTasks {

		/**
		 * <p>A null the active entity holds in a column whose default the database provides,
		 * {@link is.codion.framework.domain.entity.attribute.ColumnDefinition#withDefault() withDefault()}, is left out of
		 * the entity inserted, so the database fills it in, whether the value was never given, given and then cleared,
		 * or reverted. Such a column can therefore not be inserted as null via the active entity, the entities given to
		 * {@link #insert(Entity)} and {@link #insert(Collection)} being inserted as they are.
		 * <p>An existing active entity is inserted as a new row, its generated values, a generated primary key included,
		 * left out of the entity inserted where unmodified, so that the generators make them, as for a new entity, whatever
		 * the generator, one preserving a value given included, {@link Column.Generator#preserving(Column.Generator) preserving()}.
		 * A value changed, a key typed in for example, is inserted as it is.
		 * @return a task for inserting the active entity
		 * @throws EntityValidationException in case of validation failure
		 * @throws IllegalStateException in case inserting is not enabled, or the detail editors do not hold the
		 * details of the active entity, see {@link DetailEditors}
		 */
		EditorTask<Entity> insert() throws EntityValidationException;

		/**
		 * As {@link #insert()}, the editor then reset to its default values in case {@code clear} is true, where it
		 * otherwise holds the entity inserted. As for a {@link #delete()}, it is reset before the "after" events are
		 * fired, {@link EditorEntity#changing()} not being notified.
		 * @param clear true if the editor is to be reset, false if it is to hold the entity inserted
		 * @return a task for inserting the active entity
		 * @throws EntityValidationException in case of validation failure
		 * @throws IllegalStateException in case inserting is not enabled, or the detail editors do not hold the
		 * details of the active entity, see {@link DetailEditors}
		 */
		EditorTask<Entity> insert(boolean clear) throws EntityValidationException;

		/**
		 * As {@link #insert()}, with the given consumer called on the entity inserted, on the thread performing the task.
		 * @param before called on the entity before it is inserted
		 * @return a task for inserting the active entity
		 * @throws EntityValidationException in case of validation failure
		 * @throws IllegalStateException in case inserting is not enabled, or the detail editors do not hold the
		 * details of the active entity, see {@link DetailEditors}
		 */
		EditorTask<Entity> insert(Consumer<Entity> before) throws EntityValidationException;

		/**
		 * @param entity the entity
		 * @return a task for inserting the given entity
		 * @throws EntityValidationException in case of validation failure
		 * @throws IllegalStateException in case inserting is not enabled
		 */
		EditorTask<Entity> insert(Entity entity) throws EntityValidationException;

		/**
		 * @param entities the entities
		 * @return a task for inserting the given entities
		 * @throws EntityValidationException in case of validation failure
		 * @throws IllegalStateException in case inserting is not enabled
		 */
		EditorTask<Collection<Entity>> insert(Collection<Entity> entities) throws EntityValidationException;

		/**
		 * @return a task for updating the active entity
		 * @throws EntityValidationException in case of validation failure
		 * @throws IllegalStateException in case updating is not enabled, the active entity is not modified, or the
		 * detail editors do not hold its details, see {@link DetailEditors}
		 */
		EditorTask<Entity> update() throws EntityValidationException;

		/**
		 * @param entity the entity
		 * @return a task for updating the given entity
		 * @throws IllegalStateException in case the entity is not modified or if updating is not enabled
		 * @throws EntityValidationException in case of validation failure
		 */
		EditorTask<Entity> update(Entity entity) throws EntityValidationException;

		/**
		 * @param entities the entities
		 * @return a task for updating the given entities
		 * @throws IllegalStateException in case the entity is not modified or if updating is not enabled
		 * @throws EntityValidationException in case of validation failure
		 */
		EditorTask<Collection<Entity>> update(Collection<Entity> entities) throws EntityValidationException;

		/**
		 * @return a task for deleting the active entity
		 * @throws IllegalStateException in case deleting is not enabled, or the detail editors do not hold the
		 * details of the active entity, see {@link DetailEditors}
		 */
		EditorTask<Entity> delete();

		/**
		 * @param entity the entity
		 * @return a task for deleting the given entity
		 * @throws IllegalStateException in case deleting is not enabled
		 */
		EditorTask<Entity> delete(Entity entity);

		/**
		 * @param entities the entities
		 * @return a task for deleting the given entities
		 * @throws IllegalStateException in case deleting is not enabled
		 */
		EditorTask<Collection<Entity>> delete(Collection<Entity> entities);

		/**
		 * @return a task for refreshing the active entity
		 * @throws IllegalStateException in case the active entity does not exist
		 * @see EditorEntity#exists()
		 */
		EditorTask<Entity> refresh();
	}

	/**
	 * Provides persistence event observers for the editor
	 */
	interface PersistEvents {

		/**
		 * @return the {@link BeforePersist}
		 */
		BeforePersist before();

		/**
		 * @return the {@link AfterPersist}
		 */
		AfterPersist after();

		/**
		 * @return an observer notified each time one or more entities have been persisted, as in, inserted, updated or deleted via this editor
		 */
		Observer<Collection<Entity>> persisted();

		/**
		 * Events triggered before entities are persisted.
		 */
		interface BeforePersist {

			/**
			 * @return an observer notified before insert is performed, after validation, of the details inserted with
			 * the entity as well
			 */
			Observer<Collection<Entity>> insert();

			/**
			 * @return an observer notified before update is performed, after validation, of the details persisted with
			 * the entity as well
			 */
			Observer<Collection<Entity>> update();

			/**
			 * @return an observer notified before delete is performed
			 */
			Observer<Collection<Entity>> delete();
		}

		/**
		 * Events triggered after entities are persisted.
		 */
		interface AfterPersist {

			/**
			 * @return an observer notified after insert is performed
			 */
			Observer<Collection<Entity>> insert();

			/**
			 * @return an observer notified after update is performed, with the updated entities, mapped to their state before the update
			 */
			Observer<Map<Entity, Entity>> update();

			/**
			 * @return an observer notified after delete is performed
			 */
			Observer<Collection<Entity>> delete();
		}
	}

	/**
	 * Provides access to the entity instance being edited.
	 * <p>A new editor starts out holding a null valued entity, <b>not</b> a defaulted one — {@link #present()} reports
	 * no value for every attribute, including those specifying a default value. Applying the defaults is left to
	 * whatever presents the editor, which calls {@link #defaults()} once it is set up to edit a new record, as the
	 * Swing edit panel and the Android edit view both do on construction. The editor can not do so itself: a default
	 * value supplied via {@link EditorValue#defaultValue()} is resolved when the defaults are applied, and the edit
	 * model must have had the chance to configure those first.
	 * <p>Its consumers receive the entity the editor holds once it has changed, as {@link #get()} returns it: the one
	 * set via {@link #set(Entity)}, or the defaulted or cleared one after {@link #defaults()} or {@link #clear()}, or the
	 * defaulted one after the entity has been deleted, never null. Whether it is an existing entity or a new one is told by {@link Entity#exists()}, or by this editor's
	 * {@link #exists()} where its predicate has been replaced, up to date when the consumers are notified.
	 * An insert or an update does not notify them, the entity then being replaced, see {@link #replaced()}.
	 * <p>When the entity changes as a whole, via {@link #set(Entity)}, {@link #replace(Entity)}, {@link #defaults()}
	 * or {@link #clear()}, the editor holds every new value before any is notified, the values which changed being
	 * notified one at a time, in the order of the attributes. An edit made while they are notified is ignored, so
	 * setting an entity never modifies it, whether the edit comes from a component still showing a value from the
	 * previous entity, a combo box filtered by an earlier value clearing its selection for example, or from a consumer
	 * of one value setting another. Such a consumer reacts to edits via {@link EditorValue#edited()}, and to the
	 * entity having been set via this editor entity's consumers, notified once every value has been.
	 * <p>The states, such as {@link #exists()} and {@link EditorValue#present()}, {@link EditorValue#warned()} aside, are
	 * likewise all up to date before any is notified, so one combined from several of them reads each as it is.
	 * <p>The consumers are notified once the entity is complete. With detail editors registered, or values to
	 * {@link EditorValue#populate() populate} which the entity came without, that is once those have been loaded,
	 * which with a UI bound is on a background thread, the consumers then being notified after {@link #set(Entity)}
	 * has returned, not before, see {@link #set(Entity)}. The values populated are notified when they arrive, as
	 * when an entity is set, an edit made meanwhile likewise ignored.
	 * @see #defaults()
	 * @see #replaced()
	 */
	interface EditorEntity extends Observable<Entity> {

		/**
		 * @return an immutable copy of the entity being edited
		 */
		@Override
		Entity get();

		/**
		 * <p>Populates this editor entity with the values from the given entity, making it the active
		 * entity. Use {@link #defaults()} or {@link #clear()} to reset the editor.
		 * <p>{@link #changing()} fires synchronously, before any loading begins; throwing a
		 * {@link is.codion.common.model.CancelException} from a {@link #changing()} listener cancels
		 * the operation. The active entity itself is then applied synchronously, after which detail editors
		 * registered via {@link DetailEditors#add(EditorLink)} are reloaded via their link's load action,
		 * with {@link #changed()} firing once the full detail subtree is in place.
		 * Use {@link #replace(Entity)} for silent post-persist refreshes that should not re-fire change events.
		 * <p>The active entity is applied synchronously, so {@link #get()} reflects the new values as soon
		 * as this method returns. Without registered detail editors, and with no value to
		 * {@link EditorValue#populate() populate} which the entity does not hold, there is nothing to load and the
		 * operation is fully synchronous, {@link #changed()} having fired by the time this method returns.
		 * <p>With registered detail editors, or values to populate, and the editor bound to UI components, these are
		 * loaded asynchronously, on a background thread; the method then returns before the detail subtree
		 * and the values populated are in place and before {@link #changed()} fires. Note that consecutive calls supersede one
		 * another in that case, an in-flight load is abandoned when a new one begins and only the last
		 * fires {@link #changed()}, so it does not necessarily fire once per call. Otherwise the operation
		 * is fully synchronous.
		 * <p>The entity the event carries is the one that was set, captured before the load began, along with
		 * the values populated which were loaded for it. It is not
		 * re-read when the event fires, so it does not reflect an edit made while the load was in flight;
		 * {@link #get()} does. The values of a detail editor edited in that window do not survive the load,
		 * see {@link AbstractEntityEditor#async()}.
		 * <p>For master editors with registered detail editors the events are ordered bottom-up:
		 * {@link #changing()} fires before the detail subtree is touched; each detail editor is then set
		 * (firing {@link #changed()}, never {@link #changing()}); finally {@link #changed()}
		 * fires on the master once every detail editor is in its post-set state. This makes
		 * {@link #changed()} the "everything done" signal for the full master/detail tree.
		 * @param entity the entity to set
		 * @throws NullPointerException in case the entity is null
		 * @throws IllegalArgumentException in case the entity is not of the correct type
		 * @see EditorValue#defaultValue()
		 * @see EditorValue#persist()
		 * @see ValueAttributeDefinition#defaultValue()
		 * @see #changing()
		 */
		void set(Entity entity);

		/**
		 * <p>Notified, without data, synchronously when the active entity is about to change via {@link #set(Entity)},
		 * {@link #defaults()} or {@link #clear()} — before any loading begins and before the detail
		 * subtree is touched. The post-change counterpart is {@link #changed()}.
		 * <p>Throwing a {@link is.codion.common.model.CancelException} from a listener cancels the
		 * change. Note that {@link #replace(Entity)} does not notify it, nor do detail editors
		 * when reset as part of a master operation, nor a delete, or an insert {@link EditorTasks#insert(boolean) clearing}
		 * it, which reset the editor to its defaults notifying {@link #changed()}, neither being cancellable.
		 * @return a sensor notified each time the entity is about to change
		 * @see #set(Entity)
		 * @see #defaults()
		 * @see #clear()
		 */
		Sensor changing();

		/**
		 * <p>Returns an observer notified each time the entity is silently replaced, via {@link #replace(Entity)}. Unlike
		 * {@link #changed()}, it is not preceded by {@link #changing()}. A detail editor reset as part of its master's
		 * {@link #defaults()} or {@link #clear()}, which a detail load on the replace path finds empty, or whose detail load
		 * fails, notifies it as well. It is notified with the entity held, never null.
		 * <p>For master editors with registered detail editors, this fires <em>after</em> the detail
		 * subtree has been replaced — by the time listeners run, every detail editor is in its
		 * post-persist state. This makes {@link #replaced()} the "everything done" signal for the
		 * full master/detail tree. Likewise it fires after the values to {@link EditorValue#populate() populate}
		 * which the replacement came without have been loaded.
		 * @return an observer notified each time the entity is silently replaced
		 * @see #replace(Entity)
		 */
		Observer<Entity> replaced();

		/**
		 * <p>Silently replaces the editor entity values without firing {@link #changing()} or
		 * {@link #changed()} events; only {@link #replaced()} fires.
		 * <p>If the new entity has the same primary key as the current one (the typical post-persist
		 * refresh case), detail editors are <em>not</em> touched — their state is owned by their own
		 * persist tasks — and the replacement is fully synchronous, as it is when no detail editors are
		 * registered, unless the replacement comes without values to {@link EditorValue#populate() populate}. Those
		 * are loaded anew, as for {@link #set(Entity)}, the editor holding the ones it had until they arrive, with
		 * {@link #replaced()} firing once they have. A load still in flight for the entity, which has the same
		 * primary key, is left to land. If the primary key changes, registered detail editors are reloaded via their link's
		 * load action, since the master's identity has changed; the entity values are applied
		 * synchronously, while as with {@link #set(Entity)} that detail reload may be performed
		 * asynchronously when the editor is bound to UI components, with {@link #replaced()} firing once
		 * the full detail subtree is in place. The same goes for the values to {@link EditorValue#populate() populate}
		 * which an entity with another primary key comes without: they are loaded as the detail editors are, and
		 * {@link #replaced()} fires once they have arrived.
		 * @param entity the replacement entity
		 * @throws NullPointerException in case the entity is null
		 * @throws IllegalArgumentException in case the entity is not of the correct type
		 * @see #replaced()
		 * @see #set(Entity)
		 */
		void replace(Entity entity);

		/**
		 * Refreshes the active Entity from the database, discarding all changes.
		 * @throws IllegalStateException in case the active entity does not exist
		 * @see #exists()
		 */
		void refresh();

		/**
		 * <p>Resets this editor to its default values, retaining values flagged to
		 * {@link EditorValue#persist()}. Registered detail editors are reset to their defaults as well.
		 * <p>A persisted value which isn't null applies its propagators, as if it had just been set, in the order of
		 * the attributes, so the values derived from it are derived rather than given their defaults, a persisted
		 * one included. A persisted null propagates nothing. The derived values are defaults, not edits.
		 * <p>A new editor, or one which has been cleared, see {@link #clear()}, has no values to persist, so a persistent
		 * one gets its default value as well, unless it has been given a value since.
		 * <p>A column whose default the database provides,
		 * {@link is.codion.framework.domain.entity.attribute.ColumnDefinition#withDefault() withDefault()}, and which has
		 * no default value of its own, is left out of the entity, so the database fills it in on insert. So is a foreign
		 * key column whose default the database provides, where its foreign key gets no value, the other columns of
		 * such a foreign key being null. A default value of a foreign key column does not apply, as the foreign key
		 * would then reference an entity which is not loaded, which nothing shows. A foreign key is given a default
		 * value via its {@link EditorValue#defaultValue()}. A value given for such a column and then cleared leaves a
		 * null in the entity, which the insert leaves out as well, see {@link EditorTasks#insert()}.
		 * <p>Fires {@link #changing()} and then {@link #changed()} on this editor; throwing a
		 * {@link is.codion.common.model.CancelException} from a {@link #changing()} listener cancels the
		 * operation. Detail editors are reset silently, firing only {@link #replaced()}. This is an
		 * in-memory reset and is always performed synchronously, even when the editor is bound to UI components.
		 * <p>Note that this is also how a new editor arrives at its default values in the first place, since it
		 * starts out holding a null valued entity, see {@link EditorEntity}.
		 * @see #clear()
		 * @see EditorValue#defaultValue()
		 * @see EditorValue#persist()
		 * @see ValueAttributeDefinition#defaultValue()
		 * @see #changing()
		 */
		void defaults();

		/**
		 * <p>Clears all values, disregarding the {@link EditorValue#persist()} directive — the difference
		 * from {@link #defaults()}, which retains persistent values. Registered detail editors are cleared
		 * as well.
		 * <p>Fires {@link #changing()} and then {@link #changed()} on this editor; throwing a
		 * {@link is.codion.common.model.CancelException} from a {@link #changing()} listener cancels the
		 * operation. Detail editors are cleared silently, firing only {@link #replaced()}. Like
		 * {@link #defaults()}, this is an in-memory reset and is always performed synchronously.
		 * @see #defaults()
		 * @see #changing()
		 */
		void clear();

		/**
		 * Reverts all attribute value changes, restoring the original values as they were, not applying
		 * propagators and regardless of {@link EditorValue#editable()}, unlike {@link EditorValue#revert()}.
		 */
		void revert();

		/**
		 * @return an {@link ObservableState} indicating whether the entity exists in the database
		 * @see Exists#predicate()
		 */
		Exists exists();

		/**
		 * <p>Returns an {@link ObservableState} indicating whether any values have been modified.
		 * <p>Note that only existing entities are modified, new, or non-existing entities are never modified.
		 * @return an {@link ObservableState} indicating the modified state of this editor entity
		 * @see Modified#additional()
		 * @see Exists
		 */
		Modified modified();

		/**
		 * @return the {@link Present} instance
		 */
		Present present();

		/**
		 * @return an {@link ObservableState} indicating whether the value of the entity primary key is present
		 */
		ObservableState primaryKeyPresent();

		/**
		 * @return an {@link ObservableState} indicating the valid status of the underlying Entity.
		 * @see #validate(Attribute)
		 * @see #validate(Entity)
		 */
		ObservableState valid();
	}

	/**
	 * <p>Indicates whether an entity is present, according to the predicate specified via
	 * {@link #predicate()}. Presence answers the question "should a row for this entity currently
	 * exist in the database?" and is reactive — it re-evaluates whenever the underlying entity
	 * value changes.
	 * <p>For standalone editors the predicate defaults to "always present" and is freely settable.
	 * For editors registered as a detail editor via {@link DetailEditors#add(EditorLink)}, the
	 * predicate is supplied through {@link EditorLink.Builder#present(Predicate)} at registration
	 * time and locked thereafter — subsequent attempts to replace it via {@link #predicate()} will
	 * fail.
	 */
	interface Present extends ObservableState {

		/**
		 * <p>Controls the predicate used to evaluate presence.
		 * <p>For detail editors the predicate is set by the link builder at registration time and
		 * cannot be replaced afterwards; supply the predicate via
		 * {@link EditorLink.Builder#present(Predicate)} instead.
		 * @return a {@link Value} controlling the present predicate
		 */
		Value<Predicate<Entity>> predicate();
	}

	/**
	 * Manages the {@link EntitySearchModel}s used by a {@link EntityEditor}
	 */
	interface SearchModels {

		/**
		 * <p>Returns the {@link EntitySearchModel} associated with the given foreign key.
		 * If no such search model exists, one is created by calling {@link #create(ForeignKey)}.
		 * <p>This method always returns the same {@link EntitySearchModel} instance, once one has been created.
		 * @param foreignKey the foreign key for which to retrieve the {@link EntitySearchModel}
		 * @return the {@link EntitySearchModel} associated with the given foreign key
		 */
		EntitySearchModel get(ForeignKey foreignKey);

		/**
		 * <p>Creates a {@link EntitySearchModel} for looking up entities of the type referenced by the given foreign key,
		 * using the search attributes defined for that entity type.
		 * @param foreignKey the foreign key for which to create a {@link EntitySearchModel}
		 * @return a new {@link EntitySearchModel} for looking up entities of the type referenced by the given foreign key attribute,
		 * @throws IllegalStateException in case no searchable attributes can be found for the entity type referenced by the given foreign key
		 */
		EntitySearchModel create(ForeignKey foreignKey);
	}

	/**
	 * Manages the {@link FilterComboBoxModel}s used by a {@link EntityEditor}
	 */
	interface ComboBoxModels {

		/**
		 * Returns the foreign key based combo box models initialized via {@link #get(ForeignKey)}.
		 * @return an unmodifiable view of the foreign key based combo box models
		 */
		Map<ForeignKey, ? extends EntityComboBoxModel> foreignKey();

		/**
		 * Returns the column based combo box models initialized via {@link #get(Column)}.
		 * @return an unmodifiable view of the column based combo box models
		 */
		Map<Column<?>, ? extends FilterComboBoxModel<?>> column();

		/**
		 * Creates and refreshes combo box models for the given attributes. Doing this in an edit model
		 * constructor avoids the models being refreshed when the combo boxes using them are initialized
		 * @param attributes the attributes for which to initialize combo box models
		 * @see #create(Column)
		 * @see #create(ForeignKey)
		 */
		void initialize(Attribute<?>... attributes);

		/**
		 * <p>Returns the {@link EntityComboBoxModel} associated with the given foreign key.
		 * If no such combo box model exists, one is created by calling {@link #create(ForeignKey)}.
		 * <p>This method always returns the same {@link EntityComboBoxModel} instance, once one has been created.
		 * @param foreignKey the foreign key
		 * @return the {@link EntityComboBoxModel} associated with the given foreign key
		 * @see ComboBoxModels#create(ForeignKey)
		 */
		EntityComboBoxModel get(ForeignKey foreignKey);

		/**
		 * <p>Returns the {@link FilterComboBoxModel} associated with the given column.
		 * If no such combo box model exists, one is created by calling {@link #create(Column)}.
		 * <p>This method always returns the same {@link FilterComboBoxModel} instance, once one has been created.
		 * @param column the column
		 * @param <T> the value type
		 * @return the {@link FilterComboBoxModel} associated with the given column
		 * @see #create(Column)
		 */
		<T> FilterComboBoxModel<T> get(Column<T> column);

		/**
		 * <p>Creates a new {@link EntityComboBoxModel} for the given foreign key.
		 * @param foreignKey the foreign key for which to create a {@link EntityComboBoxModel}
		 * @return a {@link EntityComboBoxModel} for the given foreign key
		 * @see ComponentModels#comboBoxModel(ForeignKey, EntityConnection)
		 * @see FilterComboBoxModel#NULL_CAPTION
		 * @see EntityComboBoxModel.Builder#nullCaption(String)
		 * @see EntityComboBoxModel.Builder#nullable(boolean)
		 * @see ValueAttributeDefinition#nullable()
		 * @see EntityComboBoxModel.Builder#attributes(Collection)
		 * @see ForeignKeyDefinition#include()
		 */
		EntityComboBoxModel create(ForeignKey foreignKey);

		/**
		 * Creates a combo box model containing the current values of the given column.
		 * @param column the column
		 * @param <T> the value type
		 * @return a combo box model based on the given column
		 * @see FilterComboBoxModel#NULL_CAPTION
		 */
		<T> FilterComboBoxModel<T> create(Column<T> column);
	}

	/**
	 * Provides models for editor components requiring database access.
	 */
	interface ComponentModels {

		/**
		 * <p>Creates a {@link EntitySearchModel} for looking up entities of the type referenced by the given foreign key,
		 * using the search attributes defined for that entity type.
		 * @param foreignKey the foreign key for which to create a {@link EntitySearchModel}
		 * @param connection the connection
		 * @return a new {@link EntitySearchModel} for looking up entities of the type referenced by the given foreign key attribute,
		 * @throws IllegalStateException in case no searchable attributes can be found for the entity type referenced by the given foreign key
		 * @see EntityDefinition.Columns#searchable()
		 */
		default EntitySearchModel searchModel(ForeignKey foreignKey, EntityConnection connection) {
			Collection<Column<String>> searchable = requireNonNull(connection).entities()
							.definition(requireNonNull(foreignKey).referencedType())
							.columns()
							.searchable();
			if (searchable.isEmpty()) {
				throw new IllegalStateException("No searchable columns defined for entity: " + foreignKey.referencedType());
			}

			return EntitySearchModel.builder()
							.entityType(foreignKey.referencedType())
							.connection(connection)
							.build();
		}

		/**
		 * <p>Creates a new {@link EntityComboBoxModel} for the given foreign key, override to
		 * provide a custom {@link EntityComboBoxModel} implementation.
		 * <p>This default implementation returns a sorted {@link EntityComboBoxModel} using the default
		 * null item caption if the underlying attribute is nullable.
		 * <p>If the foreign key has select attributes defined, those are set in the combo box model.
		 * @param foreignKey the foreign key for which to create a {@link EntityComboBoxModel}
		 * @param connection the connection
		 * @return a {@link EntityComboBoxModel} for the given foreign key
		 * @see FilterComboBoxModel#NULL_CAPTION
		 * @see EntityComboBoxModel.Builder#nullCaption(String)
		 * @see EntityComboBoxModel.Builder#nullable(boolean)
		 * @see ValueAttributeDefinition#nullable()
		 * @see EntityComboBoxModel.Builder#attributes(Collection)
		 * @see ForeignKeyDefinition#include()
		 */
		default EntityComboBoxModel comboBoxModel(ForeignKey foreignKey, EntityConnection connection) {
			return EntityComboBoxModel.builder()
							.foreignKey(foreignKey)
							.connection(requireNonNull(connection))
							.build();
		}

		/**
		 * Creates a combo box model containing the current values of the given column.
		 * This default implementation returns a sorted {@link FilterComboBoxModel} using the default
		 * null item caption if the underlying column is nullable
		 * @param column the column
		 * @param connection the connection
		 * @param <T> the value type
		 * @return a combo box model based on the given column
		 * @see FilterComboBoxModel#NULL_CAPTION
		 */
		default <T> FilterComboBoxModel<T> comboBoxModel(Column<T> column, EntityConnection connection) {
			EntityDefinition entityDefinition = requireNonNull(connection).entities()
							.definition(requireNonNull(column).entityType());
			boolean nullable = entityDefinition.columns().definition(column).nullable();

			return FilterComboBoxModel.builder()
							.items(() -> connection.values(column))
							.nullItem(nullable ? createNullItem(column) : null)
							.nullable(nullable)
							.build();
		}

		/**
		 * Creates a null item for a combo box based on the given column, for use as the {@link FilterComboBoxModel} null item.
		 * For interface-typed columns this is a proxy whose {@code toString()} returns {@link FilterComboBoxModel#NULL_CAPTION};
		 * for other types null is returned, since no toString() override is required.
		 * @param column the column
		 * @param <T> the value type
		 * @return a null item for the given column, or null if the column value type is not an interface
		 * @see FilterComboBoxModel#NULL_CAPTION
		 */
		static <T> @Nullable T createNullItem(Column<T> column) {
			requireNonNull(column);

			ProxyMethod<Object> nullItemToString = parameters -> FilterComboBoxModel.NULL_CAPTION.getOrThrow();

			return column.type().get().isInterface() ? ProxyBuilder.of(column.type().get())
							.method("toString", (ProxyMethod<T>) nullItemToString)
							.build() : null;
		}
	}

	/**
	 * Indicates whether the active entity exists in the database.
	 * @see #predicate()
	 */
	interface Exists extends ObservableState {

		/**
		 * Controls the 'exists' predicate for this {@link Exists} instance, which is responsible for providing
		 * the exists state of the underlying entity.
		 * @return the {@link Value} controlling the predicate used to check if the entity exists
		 * @see EntityDefinition#exists()
		 * @see Entity#exists()
		 */
		Value<Predicate<Entity>> predicate();
	}

	/**
	 * Indicates whether the active entity is modified, that is, exists and has one or more modified attribute values.
	 * @see #attributes()
	 * @see #additional()
	 */
	interface Modified extends ObservableState {

		/**
		 * Indicates which editor attributes are modified.
		 * <p>Only attributes with an associated {@link EditorValue} are reported, that is, attributes which have
		 * been accessed via {@link #value(Attribute)}, typically by binding them to a component, so any attribute
		 * the editor never touched is absent. A column underlying a foreign key reported as modified is absent as well,
		 * the foreign key standing for it, even when the column has an {@link EditorValue} of its own, as is a transient
		 * attribute which does not make the entity modified, see
		 * {@link PropertyDefinition#modifies()}.
		 * <p>Note that modified attributes are included, regardless of whether the entity exists, and that this
		 * set may be empty while {@link #is()} is true, since the modified state also reflects
		 * {@link #additional()} states.
		 * @return an {@link ObservableValueSet} indicating the currently modified attributes
		 * @see #value(Attribute)
		 */
		ObservableValueSet<Attribute<?>> attributes();

		/**
		 * Controls the 'additional' modified states for this {@link Modified} instance,
		 * which are combined with the entity modified state using OR.
		 * @return the {@link ValueSet} controlling the additional modified states
		 */
		ValueSet<ObservableState> additional();
	}

	/**
	 * Provides a value change listener.
	 */
	interface EditorValues {

		/**
		 * Returns an observer notified each time a value is changed, either via its associated {@link EditorValue}
		 * instance or when the entity is changed via {@link EditorEntity}.
		 * @return an observer notified each time a value is changed
		 */
		Observer<Attribute<?>> changed();
	}

	/**
	 * Provides edit access to an {@link Attribute} value in the underlying entity being edited.
	 * @param <T> the attribute value type
	 */
	interface EditorValue<T> extends Value<T> {

		/**
		 * @return the attribute
		 */
		Attribute<T> attribute();

		/**
		 * Sets this value, an edit. Ignored while the values of an entity being set are notified, setting an entity
		 * never modifying it, see {@link EditorEntity}.
		 * <p>The entity may not hold the value, a column whose default the database provides being left out of a new
		 * entity, see {@link EditorEntity#defaults()}, and a column not selected out of an existing one. A new entity
		 * has no value which is not in it, so the first one set is a change from null, as any other edit:
		 * {@link #modified()}, its {@link #original()} null, and {@link #revert() reverted} to null. An existing entity
		 * has one, which is not known, so there is nothing to compare an edit with, neither for the editor nor for the
		 * optimistic lock of an update, and it is refused, see {@link #populate()}.
		 * @throws IllegalArgumentException in case the entity being edited exists and does not hold the value, a foreign
		 * key being held when its columns are
		 * @throws IllegalStateException in case the value is not editable
		 * @param value the value
		 * @see #editable()
		 * @see #populate()
		 */
		@Override
		void set(@Nullable T value);

		/**
		 * @return the original value, or the current one if not modified
		 * @see #modified()
		 */
		@Nullable T original();

		/**
		 * Reverts to the original value if modified. This is an edit of this value, like {@link #set(Object)},
		 * applying its propagators, which give their targets their original values back, and throwing an
		 * exception if not {@link #editable()}.
		 * @see EditorEntity#revert()
		 */
		void revert();

		/**
		 * Validates the entity anew, updating the valid state and error of this value, and of every other, according to
		 * the underlying validator, for a rule depending on something outside the entity which has changed. The entity is
		 * validated on each edit, each entity set and each change of validator without this.
		 * @see #valid()
		 * @see #error()
		 */
		void validate();

		/**
		 * <p>Returns a {@link State} controlling whether the editor populates this value, false by default, so that it
		 * can be edited where the entity being edited comes without it: a column which is not selected by default,
		 * {@link is.codion.framework.domain.entity.attribute.ColumnDefinition#selected() selected(false)}, a large one
		 * typically, or one the table query leaves out. Editing a value an existing entity does not hold is refused,
		 * see {@link #set(Object)}.
		 * <p>A value populated is one the editor holds:
		 * <ul>
		 * <li>A new entity holds it, as null, {@link EditorEntity#defaults()} and {@link EditorEntity#clear()} including
		 * it, where a column not selected is otherwise left out, so the entity inserted holds it as well.
		 * <li>An existing entity which is set or replaced without it gets it loaded, by its primary key, along with the
		 * detail editors if any: on a background thread when {@link AbstractEntityEditor#async()} is enabled and a UI is
		 * bound, the events firing once it has arrived, otherwise before the call returns. It arrives as a value the
		 * entity holds, not as a change, and is notified as when an entity is set. An edit of it made before it arrives
		 * is overwritten. Nothing is loaded for an entity without a row.
		 * <li>A fresher instance of the same entity which does not bring it, {@link EditorEntity#replace(Entity)}, as
		 * when a table is refreshed, gets it loaded anew, so that the value is as fresh as the rest. The editor holds
		 * the value it had until the new one arrives, which is notified only if it differs.
		 * </ul>
		 * <p>For a foreign key it covers the foreign key's columns, the entity referenced loaded along with them.
		 * <p><b>Populating a value makes setting an entity asynchronous</b>, as registering a detail editor does. With a
		 * UI bound, {@link EditorEntity#set(Entity)} and {@link EditorEntity#replace(Entity)} of an
		 * existing entity which comes without the value return before it has arrived and before
		 * {@link EditorEntity#changed()} or {@link EditorEntity#replaced()} fires, where without it the event has fired
		 * by the time the call returns. The entity's other values are in place when the call returns, the value
		 * populated is not, so whatever needs the entity complete reacts to the event, not to the call returning.
		 * Consecutive calls supersede one another, only the last one's event firing. An entity which holds the value
		 * already, a new one included, is set synchronously as before. Disabling {@link AbstractEntityEditor#async()}
		 * loads the value before the call returns.
		 * <p>A change of this state applies from the next entity set, it loads nothing for the one held.
		 * <p>Note that a value the editor holds travels with the entity, to the database and back on each update, and
		 * to the consumers of this editor's own {@link PersistEvents}, a table model based on it taking the row persisted
		 * from there. The entity published to {@link PersistenceEvents} is without the values populated which are not
		 * selected by default, so that such a value does not reach whatever holds the entity as a foreign key reference,
		 * a row of another table model, a combo box item or another editor's value, which are selected without it.
		 * @return a {@link State} controlling whether the editor populates this value
		 * @throws IllegalArgumentException when enabled for an attribute which is neither a column nor a foreign key
		 */
		State populate();

		/**
		 * <p>Returns a {@link State} controlling whether the last used value for this attribute should persist when defaults are set.
		 * A new editor has no last used value, the default one being used the first time, see {@link #defaultValue()}.
		 * <p>A detail editor which a load finds empty, or whose detail is deleted when its master is updated, gets the default
		 * values without the persisted ones, which would otherwise make the missing detail present, leaving the master
		 * modified as loaded or updated, see {@link EditorLink.Builder#clearEmpty(boolean)}.
		 * <p>For the master foreign key of a detail editor registered via
		 * {@link DetailEditors#add(EditorLink)} this state is framework-managed: it is held false and
		 * locked for as long as the editor is registered.
		 * @return a {@link State} controlling whether the given attribute value should persist when defaults are set
		 * @see EditorEntity#defaults()
		 * @see EntityEditor#PERSIST_FOREIGN_KEYS
		 */
		State persist();

		/**
		 * <p>The valid state of every value, as its {@link #error()}, follows the last validation of the entity as a whole,
		 * so a rule spanning attributes is reflected by each value it involves, and an unmodified value of an existing
		 * entity is valid unless the validator validates it, see
		 * {@link EntityValidator#validated(Entity, Attribute, Operation)}.
		 * @return an {@link ObservableState} indicating the valid status of this attribute value.
		 */
		ObservableState valid();

		/**
		 * @return an {@link ObservableState} indicating whether the value of this attribute is non-null
		 */
		ObservableState present();

		/**
		 * <p>Returns the validation message for this value, present only while the value is invalid.
		 * @return an {@link Observable} holding the validation message while this value is invalid, empty otherwise
		 * @see #valid()
		 */
		Observable<String> error();

		/**
		 * <p>Returns an {@link ObservableState} indicating whether this value carries a warning — a soft constraint
		 * ({@link is.codion.framework.domain.entity.EntityValidator#warning(Entity, Attribute)}).
		 * <p>Independent of {@link #valid()}: a warned value is a permitted one. Nothing is blocked by this being true.
		 * @return an {@link ObservableState} indicating whether this value carries a warning
		 * @see #warning()
		 */
		ObservableState warned();

		/**
		 * <p>Returns the warning for this value, present only while it carries one.
		 * <p>The soft counterpart to {@link #error()}: where an error says the value may not be saved, a warning says it
		 * may be, and that someone should look at it first.
		 * @return an {@link Observable} holding the warning for this value, empty when there is none
		 * @see #warned()
		 */
		Observable<String> warning();

		/**
		 * <p>Returns an {@link ObservableState} instance indicating whether the value of the given attribute has been modified,
		 * that is, if the current value differs from its default value, in case of a new entity, or the original
		 * value, in case of an existing entity.
		 * <p>Note that unlike {@link EditorEntity#modified()} this state does not depend on whether the underlying entity exists.
		 * @return an {@link ObservableState} indicating the modified state of the value of the given attribute
		 * @see EditorEntity#modified()
		 */
		ObservableState modified();

		/**
		 * <p>Returns an observer notified each time this value is modified via {@link EditorValue#set(Object)}, and each
		 * time it changes along with another value so modified: a value derived from it, a foreign key one of whose columns
		 * is modified, a column of a modified foreign key, and so on, transitively, a value derived from a foreign key of a
		 * modified column for example.
		 * <p>This event is NOT triggered when the value changes due to the entity being set
		 * via {@link EditorEntity#set(Entity)}, {@link EditorEntity#defaults()} or {@link EditorEntity#clear()}, nor
		 * when a foreign key value is replaced because the referenced entity was updated or deleted elsewhere, nor by
		 * {@link EditorEntity#revert()}, none of these being an edit, as for {@link #propagate(Attribute, Function)}.
		 * {@link #revert()} is an edit, a value set back to its original.
		 * <p>Note that this event is only triggered if the value actually changes.
		 * @return an observer notified when the given attribute value is edited
		 */
		Observer<T> edited();

		/**
		 * <p>Returns a {@link State} instance controlling whether the value of the given attribute is editable.
		 * Non-editable values throw an exception on {@link EditorValue#set(Object)},
		 * values derived via {@link #propagate(Attribute, Function)} excepted.
		 * @return a {@link State} controlling the editable state of the value of the given attribute
		 * @see EditorEntity#modified()
		 */
		State editable();

		/**
		 * <p>Returns the {@link Value} instance controlling the default value supplier for the given attribute.
		 * <p>Used when the underlying value is not persistent, and for a persistent one without a value in a new editor
		 * or a cleared one, there being none to persist.
		 * <p>Use {@link EditorEntity#defaults()} to populate the editor with default values.
		 * @return the {@link Value} instance controlling the default value supplier
		 * @see #persist()
		 */
		Value<Supplier<@Nullable T>> defaultValue();

		/**
		 * <p>Adds a propagation mapping from this attribute to the given attribute.
		 * Each time this attribute is changed via {@link #set(Object)} or in an entity
		 * via {@link #set(Entity, Object)}, the function is applied to derive the target attribute value, as it is each
		 * time this attribute changes along with another attribute so changed, as for {@link #edited()}: a value derived
		 * from it, a foreign key one of whose columns is changed, a column of a changed foreign key, and so on,
		 * transitively. A foreign key changing along with one of its columns, one it may share with another foreign key,
		 * holds null until its entity is loaded, its key set, so the function is given null.
		 * Setting the value it already has does not propagate. Setting it back to its original value gives the
		 * target attribute its original value back, rather than a derived one, which may differ from what the
		 * entity held, so an edit undone, by hand or via {@link #revert()}, leaves the entity as it was.
		 * A value {@link #persist() persisted} when {@link EditorEntity#defaults()} resets the editor, unless null,
		 * propagates as if it had just been set, along with the values depending on it which are not null.
		 * A foreign key value replaced because the referenced entity was updated or deleted elsewhere
		 * is not an edit and does not propagate, nor does {@link EditorEntity#revert()}.
		 * <p>When editing via the editor, derived values are set via their respective {@link EditorValue}
		 * instances, triggering edit events. When setting values in an entity, derived values are
		 * set directly on the entity via {@link Entity#set(Attribute, Object)}. Either way the target attribute
		 * need not be {@link #editable()}.
		 * <p>A target attribute has one propagation mapping, adding another replaces it.
		 * The mappings apply in the order their target attributes were added.
		 * <p>The function should depend only on the value it is given. When setting a value in an entity the
		 * editor holds a different entity, so the editor's own values say nothing about the one being set.
		 * <p>Propagation is transitive, a value derived for a target attribute in turn applies that attribute's
		 * own propagators. It stops as soon as a derived value equals the current one, and an attribute already
		 * propagating in the current cascade is given its derived value but propagates no further - so a pair
		 * deriving from each other settles after one lap whether or not it ever reaches a fixpoint.
		 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityEditorSnippets" region = "propagate":
		 * // Populate billing address fields when customer changes // @start region=propagate
		 * editor.value(Invoice.CUSTOMER_FK).propagate(Invoice.BILLINGADDRESS,
		 *         customer -> customer == null ? null : customer.get(Customer.ADDRESS));
		 * editor.value(Invoice.CUSTOMER_FK).propagate(Invoice.BILLINGCITY,
		 *         customer -> customer == null ? null : customer.get(Customer.CITY)); // @end}
		 * @param attribute the target attribute to propagate to
		 * @param deriver the function deriving the target value from the source attribute's value
		 * @param <V> the target attribute value type
		 */
		<V> void propagate(Attribute<V> attribute, Function<? super @Nullable T, ? extends @Nullable V> deriver);

		/**
		 * <p>Adds a conditional propagation mapping from this attribute to the given attribute. It behaves as
		 * {@link #propagate(Attribute, Function)} when the condition holds for the value, and otherwise leaves
		 * the target attribute as it is, nothing propagating from it.
		 * <p>Like the function, the condition should depend only on the value it is given.
		 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityEditorSnippets" region = "propagateConditional":
		 * // Populate the billing address when a customer is selected, keeping it when the customer is cleared // @start region=propagateConditional
		 * editor.value(Invoice.CUSTOMER_FK).propagate(Invoice.BILLINGADDRESS,
		 *         Objects::nonNull, customer -> customer.get(Customer.ADDRESS)); // @end}
		 * @param attribute the target attribute to propagate to
		 * @param condition the condition the value must satisfy to be propagated
		 * @param deriver the function deriving the target value from the source attribute's value
		 * @param <V> the target attribute value type
		 */
		<V> void propagate(Attribute<V> attribute, Predicate<? super @Nullable T> condition,
											 Function<? super @Nullable T, ? extends @Nullable V> deriver);

		/**
		 * <p>Sets the given value for the underlying attribute in the given entity,
		 * applying the associated propagators, if any are specified, in case the value changes.
		 * <p>This method is used by components providing edit functionality outside the editor,
		 * such as editable table cells or multi-item editing dialogs, to ensure that
		 * derived values are updated along with the primary attribute value.
		 * <p>Note that {@code value} may be null.
		 * @param entity the entity
		 * @param value the value to set
		 * @throws IllegalArgumentException in case the entity exists and does not hold the value, see {@link #set(Object)}
		 * @see #propagate(Attribute, Function)
		 * @see #propagate(Attribute, Predicate, Function)
		 */
		void set(Entity entity, @Nullable T value);
	}

	/**
	 * The editor settings.
	 */
	interface Settings {

		/**
		 * Making this editor read-only prevents any changes from being
		 * persisted to the database, trying to insert, update or delete will
		 * cause an exception being thrown, it does not prevent editing.
		 * Use {@link #insertEnabled()}, {@link #updateEnabled()} and {@link #deleteEnabled()}
		 * to configure the enabled state of those specific actions.
		 * @return the {@link State} controlling whether this editor is read only
		 */
		State readOnly();

		/**
		 * Disabling insert causes an exception being thrown when inserting.
		 * @return the {@link State} controlling whether inserting is enabled via this editor
		 */
		State insertEnabled();

		/**
		 * Disabling update causes an exception being thrown when updating.
		 * @return the {@link State} controlling whether updating is enabled via this editor
		 */
		State updateEnabled();

		/**
		 * Disabling updating multiple entities causes an exception being thrown when
		 * trying to update multiple entities at a time.
		 * @return the {@link State} controlling whether updating multiple entities is enabled
		 */
		State updateMultipleEnabled();

		/**
		 * Disabling delete causes an exception being thrown when deleting.
		 * @return the {@link State} controlling whether deleting is enabled via this editor
		 */
		State deleteEnabled();

		/**
		 * An entity inserted or updated is published without the values this editor
		 * {@link EditorValue#populate() populates} which are not selected by default.
		 * @return a state controlling whether this editor publishes insert, update and delete events
		 * on the {@link PersistenceEvents} event bus.
		 * @see #PUBLISH_PERSISTENCE_EVENTS
		 */
		State publishPersistenceEvents();
	}

	/**
	 * <p>Manages detail editors for one-to-one entity composition within an {@link EntityEditor}.
	 * <p>A detail editor represents a detail entity that is edited alongside the master and persisted
	 * within the same transaction. The relationship between master and detail is described by an
	 * {@link EditorLink}, which can be either {@link ForeignKeyEditorLink foreign-key based}
	 * or {@link EditorLink condition-based}.
	 *
	 * <h2>Foreign-key based links</h2>
	 * <p>When the link is a {@link ForeignKeyEditorLink}, the foreign key to the master is
	 * declared <em>framework-managed</em> via three coordinated configurations on the detail editor:
	 * <ul>
	 * <li>The foreign key value is not reset by defaults — its {@link EditorValue#persist()} is set to false
	 *     and locked, so it survives {@link EditorEntity#defaults()}.
	 * <li>The detail editor's validator is wrapped so a null foreign key is silently accepted during validation.
	 *     This applies both to the reactive {@link EditorEntity#valid()} state (for UI binding) and to the validation gate
	 *     in {@link EditorTasks#insert(java.util.function.Consumer)} (which must throw synchronously, before
	 *     the framework has populated the foreign key). The wrapper also silences validation and
	 *     {@link EntityValidator#warning(Entity, Attribute) warnings}
	 *     entirely while the detail is not {@link EditorEntity#present() present}, there being nothing to say about a
	 *     row that is not going to exist. The wrapped validator is locked to prevent replacement.
	 * <li>The framework sets the foreign key on the detail entity during persistence, linking it to the
	 *     freshly-inserted master (via the link's {@link EditorLink.BeforeInsert beforeInsert} action).
	 * </ul>
	 * <p>Together, these make the foreign key invisible to user-supplied logic — it is filled in by the framework
	 * at persistence time and ignored everywhere else.
	 *
	 * <h2>Condition-based links</h2>
	 * <p>When the link has no foreign key, none of the framework-managed declarations apply. The user supplies
	 * the {@link EditorLink.DetailCondition load condition} (how to load the detail row given the master) and
	 * the {@link EditorLink.BeforeInsert beforeInsert} action (how to prepare the detail for insertion). It is
	 * the user's responsibility to ensure these two stay consistent: any row created via {@code beforeInsert}
	 * must match the load condition, otherwise the row will persist but never load back on subsequent master
	 * selection.
	 *
	 * <h2>Persistence flow</h2>
	 * <p>The detail entity is loaded from the database when the master entity changes, and the master editor's
	 * {@link Modified} state aggregates the detail editor's state.
	 *
	 * <p>During master persistence, detail editors participate within the same transaction
	 * (see {@link is.codion.framework.db.EntityConnection#transaction(is.codion.framework.db.EntityConnection,
	 * is.codion.framework.db.EntityConnection.Transactional)} — a {@code transaction} call on a connection that
	 * already has an open transaction joins the outer one rather than starting a new one):
	 * <ul>
	 * <li><b>Insert</b>: A present detail entity is inserted, with the link's
	 *     {@link EditorLink.BeforeInsert beforeInsert} applied with the freshly-inserted master.
	 * <li><b>Update</b>: Depending on the detail's presence and existence, the detail is inserted, updated, or deleted.
	 * <li><b>Delete</b>: An existing detail entity is deleted before the master.
	 * </ul>
	 * <p>Each detail editor is the authority on its own mutability, and the master's persist runs through it:
	 * a present detail's {@link Settings#readOnly() readOnly}, {@link Settings#insertEnabled() insertEnabled},
	 * {@link Settings#updateEnabled() updateEnabled} and {@link Settings#deleteEnabled() deleteEnabled} gate the
	 * master operation, so a present detail that may not be persisted fails the master's persist. Absent details
	 * are not persisted and so do not gate anything. The exception names the entity type it came from, the
	 * operation having been started on the master.
	 * <p>The details persisted with the master are validated, and their settings checked, before the master's
	 * {@link PersistEvents#before() before} event fires, so it does not fire for a persist which a detail refuses.
	 * The master's {@link EditorEntity#valid()} state covers the master only, a master which is valid being refused
	 * on account of an invalid detail.
	 * <p>Presence is determined by the detail editor's {@link EditorEntity#present()} state, configured
	 * at registration time via {@link EditorLink.Builder#present(Predicate)}. A detail that is present but
	 * does not yet exist triggers an insert. A detail that exists but is no longer present triggers a
	 * delete. A detail that exists, is present, and is modified triggers an update.
	 * <p>The master persists only along with its own details. From when it is set until its details are loaded the
	 * detail editors hold the details of the previous master, and a load which fails clears them, until the master is
	 * set again or {@link EditorEntity#refresh() refreshed}. Meanwhile its {@link EditorTasks#insert() insert},
	 * {@link EditorTasks#update() update} and {@link EditorTasks#delete() delete} tasks are refused and its
	 * {@link Modified} state does not aggregate theirs.
	 *
	 * <h2>Removal</h2>
	 * <p>Registration reaches into the detail editor, so {@link #remove(ForeignKey)} and {@link #remove(String)}
	 * reach back in and undo it: the listeners are detached and the present predicate, the validator and the
	 * foreign key's {@link EditorValue#persist() persistence} are restored to what they were at registration
	 * time, all three unlocked again. A removed detail editor is left as it was found and can be used standalone
	 * or registered elsewhere. Its entity is <em>not</em> reset — removal restores configuration, not content.
	 * @param <R> {@link EntityEditor} type
	 * @see #detail()
	 * @see EditorLink
	 */
	sealed interface DetailEditors<R extends EntityEditor<R>> permits DefaultDetailEditors {

		/**
		 * <p>Registers a detail editor described by the given link.
		 * <p>For {@link ForeignKeyEditorLink foreign-key based} links the framework-managed FK
		 * declarations described in the class javadoc are applied to the detail editor. For
		 * condition-based links no automatic FK management is applied — the user-supplied
		 * {@link EditorLink.DetailCondition load condition} and
		 * {@link EditorLink.BeforeInsert beforeInsert} drive the relationship.
		 * <p>A link describes a single registration and can not be reused — build one per registration.
		 * @param link the detail editor link
		 * @throws IllegalArgumentException if a detail editor with the same name is already registered,
		 * if the link is already registered with a master editor, if the detail editor is this editor or one of its
		 * master editors, a cycle, or, for an FK-based link, if the foreign key's referenced or owning entity types
		 * don't match the master and detail editors respectively
		 * @see EditorLink#builder()
		 */
		void add(EditorLink link);

		/**
		 * <p>Looks up a previously registered detail editor by foreign key.
		 * <p>Returns the registered {@link ForeignKeyEditorLink}-based detail editor whose foreign key
		 * matches, regardless of any explicit name override. For multi-slot configurations where
		 * several detail editors share the same foreign key, this method throws — use
		 * {@link #get(String)} with an explicit name instead.
		 * @param foreignKey the foreign key
		 * @return the detail editor previously registered for the given foreign key
		 * @throws IllegalArgumentException if no detail editor is registered for the foreign key
		 * @throws IllegalStateException if multiple detail editors are registered for it
		 */
		R get(ForeignKey foreignKey);

		/**
		 * @param name the link name
		 * @return the detail editor previously registered with the given name
		 * @throws IllegalArgumentException if no detail editor is registered under the given name
		 * @throws IllegalStateException if multiple detail editors share the name
		 */
		R get(String name);

		/**
		 * <p>Removes the detail editor associated with the given foreign key from this {@link EntityEditor} instance,
		 * leaving it in the state it was in when it was registered, see the class javadoc.
		 * @param foreignKey the foreign key
		 * @throws IllegalArgumentException in case no detail editor is associated with the given foreign key
		 * @throws IllegalStateException if multiple detail editors are registered for it
		 */
		void remove(ForeignKey foreignKey);

		/**
		 * <p>Removes the detail editor associated with the given name from this {@link EntityEditor} instance,
		 * leaving it in the state it was in when it was registered, see the class javadoc.
		 * @param name the name
		 * @throws IllegalArgumentException in case no detail editor is associated with the given name
		 * @throws IllegalStateException if multiple detail editors share the name
		 */
		void remove(String name);

		/**
		 * @param name the link name
		 * @return the caption of the link registered with the given name
		 * @throws IllegalArgumentException if no detail editor is registered under the given name
		 * @throws IllegalStateException if multiple detail editors share the name (use {@link #caption(ForeignKey)})
		 */
		String caption(String name);

		/**
		 * @param foreignKey the foreign key
		 * @return the caption of the link registered for the given foreign key
		 * @throws IllegalArgumentException if no detail editor is registered for the foreign key
		 * @throws IllegalStateException if multiple detail editors are registered for it (use {@link #caption(String)})
		 */
		String caption(ForeignKey foreignKey);

		/**
		 * @param foreignKey the foreign key
		 * @return the name of the link registered for the given foreign key
		 * @throws IllegalArgumentException if no detail editor is registered for the foreign key
		 * @throws IllegalStateException if multiple detail editors are registered for it
		 */
		String name(ForeignKey foreignKey);

		/**
		 * @param name the link name
		 * @return the foreign key of the link registered with the given name, or {@code null}
		 * if the link is not foreign-key based
		 * @throws IllegalArgumentException if no detail editor is registered under the given name
		 * @throws IllegalStateException if multiple detail editors share the name
		 */
		@Nullable ForeignKey foreignKey(String name);
	}
}