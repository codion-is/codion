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

import is.codion.common.model.component.combobox.FilterComboBoxModel;
import is.codion.common.model.worker.Worker;
import is.codion.common.reactive.event.Event;
import is.codion.common.reactive.observable.AbstractObservable;
import is.codion.common.reactive.observable.Change;
import is.codion.common.reactive.observable.Observable;
import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.signal.Signal;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.AbstractValue;
import is.codion.common.reactive.value.ObservableValueSet;
import is.codion.common.reactive.value.Value;
import is.codion.common.reactive.value.Value.Validator;
import is.codion.common.reactive.value.ValueSet;
import is.codion.common.utilities.dispatch.Dispatcher;
import is.codion.common.utilities.exceptions.Exceptions;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.EntityValidator;
import is.codion.framework.domain.entity.EntityValidator.Operation;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.AttributeDefinition;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKeyDefinition;
import is.codion.framework.domain.entity.attribute.PropertyDefinition;
import is.codion.framework.domain.entity.attribute.ValueAttributeDefinition;
import is.codion.framework.domain.entity.exception.AttributeValidationException;
import is.codion.framework.domain.entity.exception.EntityValidationException;
import is.codion.framework.domain.entity.exception.NullValueException;
import is.codion.framework.domain.entity.exception.UncheckedEntityValidationException;
import is.codion.framework.model.EditorLink.BeforeInsert;
import is.codion.framework.model.EditorLink.DetailCondition;
import is.codion.framework.model.EditorLink.DetailEntity;
import is.codion.framework.model.EditorLink.DetailSelect;
import is.codion.framework.model.EntityEditor.EditorTask.Result;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static is.codion.common.model.worker.Worker.worker;
import static is.codion.common.reactive.event.Event.event;
import static is.codion.common.reactive.signal.Signal.signal;
import static is.codion.common.reactive.state.State.state;
import static is.codion.common.reactive.value.ValueSet.valueSet;
import static is.codion.common.utilities.Configuration.booleanValue;
import static is.codion.common.utilities.Text.nullOrEmpty;
import static is.codion.framework.db.EntityConnection.Select.where;
import static is.codion.framework.db.EntityConnection.transaction;
import static is.codion.framework.domain.entity.Entity.groupByType;
import static is.codion.framework.domain.entity.condition.Condition.key;
import static is.codion.framework.model.PersistenceEvents.persistenceEvents;
import static java.util.Collections.*;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.*;
import static java.util.stream.StreamSupport.stream;

/**
 * An abstract {@link EntityEditor} implementation.
 * @param <R> the editor type
 */
public abstract class AbstractEntityEditor<R extends AbstractEntityEditor<R>> implements EntityEditor<R> {

	/**
	 * Specifies whether {@link AbstractEntityEditor} instances load registered detail editors on a background
	 * thread when setting, replacing or refreshing the active entity. The active entity's own values are
	 * always applied synchronously; this only governs the loading of detail editors.
	 * <p>Subclasses are responsible for following this directive.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 * @see #async()
	 */
	public static final PropertyValue<Boolean> ASYNC = booleanValue(AbstractEntityEditor.class.getName() + ".async", true);

	private static final Logger LOG = LoggerFactory.getLogger(AbstractEntityEditor.class);

	private final Map<Attribute<?>, Signal<?>> editSignals = new HashMap<>();
	private final DefaultPersistEvents persistEvents = new DefaultPersistEvents();
	private final DefaultEditorValues values = new DefaultEditorValues();
	private final State async = state(ASYNC.getOrThrow());

	private final Worker loading = worker();

	private final Map<Attribute<?>, EditorValue<?>> editorValues = new HashMap<>();
	private final Map<Attribute<?>, State> persistValues = new HashMap<>();
	private final Map<Attribute<?>, State> populateValues = new HashMap<>();
	private final Map<Attribute<?>, EditorState> attributeModified = new HashMap<>();
	private final Map<Attribute<?>, EditorState> attributePresent = new HashMap<>();
	private final Map<Attribute<?>, EditorState> attributeValid = new HashMap<>();
	private final Map<Attribute<?>, State> attributeEditable = new HashMap<>();
	private final Map<Attribute<?>, Value<String>> errors = new HashMap<>();
	private final Map<Attribute<?>, Value<String>> warnings = new HashMap<>();
	private final Map<Attribute<?>, State> attributeWarned = new HashMap<>();

	//the columns populated, their own value or that of a foreign key they belong to being so, replaced when a
	//populate state changes, as the tasks read it on the thread performing them, see EditorValue.populate()
	private volatile Set<Column<?>> populatedColumns = emptySet();

	//the attributes the entity was found invalid in by its last validation, with their messages, see updateValidity()
	private Map<Attribute<?>, String> invalidAttributes = emptyMap();

	//we keep references to these listeners, since they will only be referenced via a WeakReference elsewhere
	private final Consumer<Map<Entity, Entity>> updateListener = new UpdateListener();
	private final Consumer<Collection<Entity>> deleteListener = new DeleteListener();

	private final EntityDefinition entityDefinition;
	private final EntityConnection connection;
	private final DefaultSettings settings;
	private final Value<EntityValidator> validator;
	private final ComponentModels componentModels;
	private final SearchModels searchModels = new DefaultSearchModels();
	private final ComboBoxModels comboBoxModels;
	private final DefaultDetailEditors detail = new DefaultDetailEditors();
	private final EditorPersistence persistence;

	/**
	 * The master editor while this editor is registered as its detail editor, null otherwise. Registration borrows
	 * the editor's present predicate, validator and foreign key persistence, so it takes part in one
	 * registration at a time — see {@link DefaultDetailEditors#add(EditorLink)}.
	 */
	private @Nullable AbstractEntityEditor<?> master;

	final DefaultEditorEntity entity;

	/**
	 * Instantiates an {@link AbstractEntityEditor}
	 * @param entityType the entity type
	 * @param connection the connection
	 * @param componentModels the editor component models
	 */
	protected AbstractEntityEditor(EntityType entityType, EntityConnection connection,
																 ComponentModels componentModels) {
		this(entityType, connection, componentModels, DefaultComboBoxModels::new);
	}

	/**
	 * Instantiates an {@link AbstractEntityEditor}
	 * @param entityType the entity type
	 * @param connection the connection
	 * @param componentModels the editor component models
	 * @param comboBoxModels supplies the {@link ComboBoxModels} instance to use
	 */
	protected AbstractEntityEditor(EntityType entityType, EntityConnection connection,
																 ComponentModels componentModels, Function<AbstractEntityEditor<R>, ComboBoxModels> comboBoxModels) {
		this.entityDefinition = requireNonNull(connection).entities().definition(entityType);
		this.connection = requireNonNull(connection);
		this.settings = new DefaultSettings(entityDefinition);
		this.componentModels = requireNonNull(componentModels);
		this.comboBoxModels = requireNonNull(comboBoxModels).apply(this);
		this.persistence = new DefaultEditorPersistence(entityType);
		this.entity = new DefaultEditorEntity();
		this.validator = Value.builder()
						.nonNull(entityDefinition.validator())
						.listener(this::revalidate)
						.build();
		configurePersistentForeignKeys();
		addEditListeners();
		updateStates();
	}

	@Override
	public final Entities entities() {
		return connection.entities();
	}

	@Override
	public final EntityDefinition entityDefinition() {
		return entityDefinition;
	}

	@Override
	public final EntityConnection connection() {
		return connection;
	}

	@Override
	public final Settings settings() {
		return settings;
	}

	@Override
	public final PersistEvents events() {
		return persistEvents;
	}

	@Override
	public final EditorEntity entity() {
		return entity;
	}

	@Override
	public final EditorValues values() {
		return values;
	}

	@Override
	public final Value<EntityValidator> validator() {
		return validator;
	}

	@Override
	public final void validate() throws EntityValidationException {
		validate(entity.get());
	}

	@Override
	public final void validate(Attribute<?> attribute) throws AttributeValidationException {
		validator.getOrThrow().validate(entity.get(), attribute, operation(entity.get()));
	}

	@Override
	public final void validate(Collection<Entity> entities) throws EntityValidationException {
		for (Entity entityToValidate : requireNonNull(entities)) {
			validate(entityToValidate);
		}
	}

	@Override
	public final void validate(Entity entity) throws EntityValidationException {
		validate(entity, operation(entity));
	}

	@Override
	public final <T> EditorValue<T> value(Attribute<T> attribute) {
		return (EditorValue<T>) editorValues.computeIfAbsent(attribute, DefaultEditorValue::new);
	}

	@Override
	public final SearchModels searchModels() {
		return searchModels;
	}

	/**
	 * Returns the {@link ComboBoxModels} instance.
	 * <p>Intentionally non-final, unlike the other editor sub-model accessors: combo box models are the only
	 * editor sub-model with toolkit-specific variants, so subclasses may narrow the return type — for example
	 * {@code SwingEntityEditor} narrows it to {@code SwingComboBoxModels}. To supply a custom {@link ComboBoxModels}
	 * implementation, pass a factory to the protected constructor rather than overriding this accessor's behaviour.
	 * @return the {@link ComboBoxModels} instance
	 */
	@Override
	public ComboBoxModels comboBoxModels() {
		return comboBoxModels;
	}

	@Override
	public final DetailEditors<R> detail() {
		return detail;
	}

	@Override
	public final EditorPersistence persistence() {
		return persistence;
	}

	@Override
	public final EditorTasks tasks() {
		return new DefaultEditorTasks(connection);
	}

	@Override
	public final EditorTasks tasks(EntityConnection connection) {
		requireNonNull(connection);

		return new DefaultEditorTasks(connection);
	}

	@Override
	public final Entity insert() throws EntityValidationException {
		return perform(tasks().insert());
	}

	@Override
	public final Entity insert(boolean clear) throws EntityValidationException {
		return perform(tasks().insert(clear));
	}

	@Override
	public final Collection<Entity> insert(Collection<Entity> entities) throws EntityValidationException {
		return perform(tasks().insert(entities));
	}

	@Override
	public final Entity update() throws EntityValidationException {
		return perform(tasks().update());
	}

	@Override
	public final Collection<Entity> update(Collection<Entity> entities) throws EntityValidationException {
		return perform(tasks().update(entities));
	}

	@Override
	public final Entity delete() {
		return tasks().delete().perform().handle();
	}

	@Override
	public final Collection<Entity> delete(Collection<Entity> entities) {
		return tasks().delete(entities).perform().handle();
	}

	@Override
	public final String toString() {
		return getClass() + ", " + entityDefinition.type();
	}

	/**
	 * <p>Controls whether registered detail editors, and the values to {@link EditorValue#populate() populate},
	 * are loaded on a background thread when the active
	 * entity is set, replaced or refreshed on the user interface thread. The active entity's own values
	 * are always applied synchronously; this governs only the loading of detail editors. When enabled
	 * (the default), setting or replacing the active entity returns before the detail subtree is in place.
	 * <p>Disabling makes detail loading synchronous as well, so the full detail subtree is in place before
	 * the operation returns. This is useful in tests, or when subsequent logic must observe the loaded
	 * detail subtree immediately rather than after {@link EditorEntity#observer() changed} fires.
	 * <p>The window this opens belongs to the detail editors. Until the load lands they still hold the
	 * outgoing master's detail, and whatever they hold is replaced when it does — an edit made in a detail
	 * editor while its master's load is in flight is overwritten, not merged. The master's own values are
	 * not re-applied, so an edit made there survives.
	 * <p>Until the load lands the active entity can not be inserted, updated or deleted via {@link #tasks()}, which
	 * would persist the outgoing master's detail along with it, and {@link EditorEntity#modified()} does not count
	 * the detail editors. A load which fails clears the detail editors and leaves it so, until the entity is set
	 * again or {@link EditorEntity#refresh() refreshed}.
	 * @return the {@link State} controlling whether detail editors are loaded asynchronously
	 * @see #ASYNC
	 */
	public final State async() {
		return async;
	}

	/**
	 * @return the {@link ComponentModels} instance
	 */
	protected ComponentModels componentModels() {
		return componentModels;
	}

	/**
	 * Executes the given task, asynchronously via a {@link Worker} when {@link #async()} is enabled and
	 * a dispatch context is bound, the UI thread on UI platforms (see {@link Dispatcher#bound()}), otherwise
	 * synchronously on the calling thread.
	 * <p>An in-flight task is superseded when a new one is executed, its result dropped unhandled, the new one performed
	 * once it has ended, see {@link Worker}. The task must therefore commit nothing, and the framework passes only
	 * the detail loads behind {@link EditorEntity#set(Entity)}, {@link EditorEntity#replace(Entity)} and
	 * {@link EditorEntity#refresh()}, where dropping a result discards a stale load and nothing else. A persisting task
	 * superseded here would leave the work done and nothing notified, see {@link EditorTask}.
	 * <p>A detail load which fails does so when its result is handled, clearing the detail editors, so that they do not show
	 * the details of the previous active entity, and rethrowing the exception. An override need only perform the task,
	 * and handle the result on the UI thread, unless superseded, see {@link #supersede()}.
	 * @param task the task to execute
	 */
	protected void execute(EditorTask<Entity> task) {
		requireNonNull(task);
		if (async().is() && Dispatcher.instance().bound()) {
			loading.task(task::perform)
							.onResult(Result::handle)
							.execute();
		}
		else {
			loading.cancel();
			task.perform().handle();
		}
	}

	/**
	 * Supersedes any ongoing asynchronous execution. Called before applying a synchronous state
	 * change (defaults/clear) so that an in-flight asynchronous set or replace does not complete
	 * afterwards and clobber it.
	 */
	protected void supersede() {
		loading.cancel();
	}

	private <T> DefaultEditorValue<T> editorValue(Attribute<T> attribute) {
		return (DefaultEditorValue<T>) value(attribute);
	}

	/**
	 * Replaces a foreign key value in response to the referenced entity having been updated or deleted elsewhere.
	 * <p>This is not a user edit; it bypasses the editability check and the value equality check, both of which
	 * would otherwise get in the way, the former by throwing and the latter by discarding the notification.
	 * @param foreignKey the foreign key
	 * @param value the replacement value
	 */
	private void replaceValue(ForeignKey foreignKey, @Nullable Entity value) {
		editorValue(foreignKey).replace(value);
	}

	private void updatePopulatedColumns() {
		populatedColumns = unmodifiableSet(entityDefinition.columns().definitions().stream()
						.map(ColumnDefinition::attribute)
						.filter(column -> populated(column) || entityDefinition.foreignKeys().definitions(column).stream()
										.anyMatch(foreignKeyDefinition -> populated(foreignKeyDefinition.attribute())))
						.collect(toSet()));
	}

	/**
	 * @return the foreign keys the given columns belong to
	 */
	private Collection<ForeignKey> foreignKeys(Collection<Column<?>> columns) {
		return columns.stream()
						.flatMap(column -> entityDefinition.foreignKeys().definitions(column).stream())
						.map(ForeignKeyDefinition::attribute)
						.collect(toCollection(LinkedHashSet::new));
	}

	private boolean populated(Attribute<?> attribute) {
		State populate = populateValues.get(attribute);

		return populate != null && populate.is();
	}

	/**
	 * @param entity the entity
	 * @param exists true if the entity exists
	 * @return the columns populated which the given entity does not hold, none unless it exists and has a key to load them by
	 * @see EditorValue#populate()
	 */
	private List<Column<?>> lacking(Entity entity, boolean exists) {
		Set<Column<?>> populated = populatedColumns;
		if (populated.isEmpty() || !exists || !entity.originalPrimaryKey().present()) {
			return emptyList();
		}

		return entityDefinition.columns().definitions().stream()
						.map(ColumnDefinition::attribute)
						.filter(populated::contains)
						.filter(column -> !entity.contains(column))
						.collect(toList());
	}

	private void notifyValueChange(Attribute<?> attribute) {
		notifyAttributeStates(attribute);
		DefaultEditorValue<?> editorValue = (DefaultEditorValue<?>) editorValues.get(attribute);
		if (editorValue != null) {
			editorValue.valueChanged();
		}
		values.changed.accept(attribute);
	}

	/**
	 * Updates every state from the entity held before notifying the first one, so that none is out of date when read by
	 * a listener of another, such as a state combined from both. The present and modified states of a value are notified
	 * along with it, see {@link #notifyValueChange(Attribute)}.
	 */
	private void updateStates() {
		Entity instance = entity.get();
		entity.exists.update(instance);
		entity.present.update(instance);
		entity.primaryKeyPresent.update(entity.instance.primaryKey().present());
		attributePresent.forEach((attribute, present) -> present.update(entity.instance.present(attribute)));
		attributeModified.forEach((attribute, modified) -> modified.update(entity.instance.modified(attribute)));
		updateValidity(instance);
		//last, reading whether the entity exists, and any of the others in case it is one of the additional states
		entity.modified.update();
		entity.exists.state.notifyChange();
		entity.present.state.notifyChange();
		entity.modified.notifyChange();
		entity.primaryKeyPresent.notifyChange();
		notifyValidity();
	}

	private void notifyAttributeStates(Attribute<?> attribute) {
		EditorState presentState = attributePresent.get(attribute);
		if (presentState != null) {
			presentState.notifyChange();
		}
		EditorState modifiedState = attributeModified.get(attribute);
		if (modifiedState != null) {
			modifiedState.notifyChange();
		}
	}

	private void validate(Entity entity, Operation operation) throws EntityValidationException {
		EntityValidator entityValidator = entity.type().equals(entityDefinition.type()) ? validator.getOrThrow() : entity.definition().validator();
		entityValidator.validate(entity, operation);
	}

	/**
	 * Validates the entity anew, as for a validator depending on something outside the entity
	 */
	private void revalidate() {
		updateValidity(entity.get());
		notifyValidity();
	}

	/**
	 * Validates the entity, updating its valid state and every valid state held from that one validation. A rule
	 * frequently spans attributes, a value required above a threshold of another for example, so updating only the
	 * attribute which changed would leave the others stale, and validating an attribute on its own would disagree with
	 * the entity, which validates an unmodified value of an existing entity only where its validator says so, see
	 * {@link EntityValidator#validated(Entity, Attribute, Operation)}.
	 */
	private void updateValidity(Entity instance) {
		invalidAttributes = invalidAttributes(instance);
		attributeValid.forEach((attribute, valid) -> valid.update(!invalidAttributes.containsKey(attribute)));
	}

	/**
	 * Notifies the valid states, refreshing every warning and error held along with them
	 */
	private void notifyValidity() {
		updateWarnings();
		entity.valid.notifyChange();
		attributeValid.values().forEach(EditorState::notifyChange);
		errors.forEach((attribute, error) -> error.set(invalidAttributes.get(attribute)));
	}

	/**
	 * Validates the given entity, setting the entity's valid state.
	 * @return the attributes the entity is invalid in, with their messages, the first one kept for an attribute given
	 * more than one
	 */
	private Map<Attribute<?>, String> invalidAttributes(Entity instance) {
		try {
			validate(instance);
			entity.valid.update(true);

			return emptyMap();
		}
		catch (EntityValidationException e) {
			entity.valid.update(false);

			return e.exceptions().stream()
							.collect(toMap(AttributeValidationException::attribute, Throwable::getMessage, (first, second) -> first));
		}
	}

	/**
	 * Recomputes every warning anyone has asked for. Warnings are refreshed wholesale on each revalidation, as the valid
	 * states and errors are — a warning frequently depends on more than the value carrying it (a weight is odd <em>for
	 * this species</em>), so refreshing only the attribute that moved would leave the others stale. Only attributes some
	 * caller holds a warning for are visited, and the entity is being validated in full alongside this anyway, so the
	 * added cost is of the same order.
	 */
	private void updateWarnings() {
		if (!warnings.isEmpty()) {
			Entity instance = entity.get();
			warnings.forEach((attribute, warning) -> warning.set(warning(instance, attribute)));
		}
	}

	/**
	 * The warning for one attribute, or null.
	 * <p>Deliberately not gated on {@link EntityValidator#validated(Entity, Attribute, Operation)} the way validation is.
	 * That rule exists so loading an existing record does not spray errors about fields nobody has touched — but a
	 * warning on load is the whole point of the tier: "this record you just opened holds an odd value" is exactly the
	 * review case. So a warning applies to an unmodified value of an existing entity, where an error would not.
	 */
	private @Nullable String warning(Entity instance, Attribute<?> attribute) {
		return validator.getOrThrow().warning(instance, attribute).orElse(null);
	}

	private void configurePersistentForeignKeys() {
		if (PERSIST_FOREIGN_KEYS.getOrThrow()) {
			entityDefinition.foreignKeys().get().forEach(foreignKey ->
							value(foreignKey).persist().set(foreignKeyWritable(foreignKey)));
		}
	}

	private boolean foreignKeyWritable(ForeignKey foreignKey) {
		return foreignKey.references().stream()
						.map(ForeignKey.Reference::column)
						.map(entityDefinition.columns()::definition)
						.map(ColumnDefinition.class::cast)
						.anyMatch(columnDefinition -> !columnDefinition.readOnly());
	}

	private void addEditListeners() {
		entityDefinition.foreignKeys().get().stream()
						.map(ForeignKey::referencedType)
						.distinct()
						.forEach(entityType -> {
							PersistenceEvents persistenceEvents = persistenceEvents(entityType);
							persistenceEvents.updated().addWeakConsumer(updateListener);
							persistenceEvents.deleted().addWeakConsumer(deleteListener);
						});
	}

	private Entity validateType(Entity entity) {
		if (!entityDefinition.type().equals(requireNonNull(entity).type())) {
			throw new IllegalArgumentException("Entity type mismatch for entity: " + entity);
		}

		return entity;
	}

	/**
	 * The one likely to follow, for when that is not known, while an entity is being edited for example. An insert for an
	 * entity which does not exist, or one without a primary key, such as a copy of a row with its key set to null.
	 */
	private static Operation operation(Entity entity) {
		return entity.exists() && entity.primaryKey().present() ? Operation.UPDATE : Operation.INSERT;
	}

	private static <T> T perform(EditorTask<T> task) throws EntityValidationException {
		Result<T> result;
		try {
			result = task.perform();
		}
		catch (UncheckedEntityValidationException e) {
			// the persistence refusing, as an invalid entity is before it gets there
			throw e.getCause();
		}

		return result.handle();
	}

	private interface ValueSupplier {
		<T> @Nullable T get(AttributeDefinition<T> attributeDefinition);
	}

	private final class DeleteListener implements Consumer<Collection<Entity>> {

		@Override
		public void accept(Collection<Entity> deleted) {
			groupByType(deleted).forEach((key, value) ->
							entityDefinition.foreignKeys().get(key)
											.forEach(foreignKey -> deleted(foreignKey, value)));
		}

		private void deleted(ForeignKey foreignKey, Collection<Entity> entities) {
			Entity currentForeignKeyValue = value(foreignKey).get();
			if (currentForeignKeyValue != null && entities.contains(currentForeignKeyValue)) {
				replaceValue(foreignKey, null);
				LOG.debug("{} - cleared FK {} (referenced entity deleted)", this, foreignKey);
			}
		}
	}

	private final class UpdateListener implements Consumer<Map<Entity, Entity>> {

		@Override
		public void accept(Map<Entity, Entity> updated) {
			Map<EntityType, Map<Entity.Key, Entity>> grouped = new HashMap<>();
			updated.forEach((beforeUpdate, afterUpdate) ->
							grouped.computeIfAbsent(beforeUpdate.type(), k -> new HashMap<>())
											.put(beforeUpdate.originalPrimaryKey(), afterUpdate));
			grouped.forEach((entityType, entities) ->
							entityDefinition.foreignKeys().get(entityType)
											.forEach(foreignKey -> updated(foreignKey, entities)));
		}

		private void updated(ForeignKey foreignKey, Map<Entity.Key, Entity> entities) {
			Entity currentForeignKeyValue = value(foreignKey).get();
			if (currentForeignKeyValue != null && entities.containsKey(currentForeignKeyValue.primaryKey())) {
				replaceValue(foreignKey, entities.get(currentForeignKeyValue.primaryKey()));
				LOG.debug("{} - updated FK {}", this, foreignKey);
			}
		}
	}

	private final class DefaultEditorEntity extends AbstractObservable<Entity> implements EditorEntity {

		private final Event changing = event();
		private final Signal<Entity> replaced = signal();
		private final EditorState primaryKeyPresent = new EditorState();
		private final EditorState valid = new EditorState();
		private final DefaultExists exists;
		private final DefaultModified modified;
		private final DefaultPresent present = new DefaultPresent();
		private final Entity instance = createEntity(DefaultEditorEntity::nullValue);

		/**
		 * True in a new editor, and a cleared one, until an entity is set. A null is then not a value to persist, see
		 * {@link #persistedOrDefaultValue(AttributeDefinition)}.
		 */
		private boolean empty = true;

		/**
		 * True while the values of the entity being set are notified, see {@link #setEntity(Entity)}
		 */
		private boolean notifying = false;

		/**
		 * True while the detail editors do not hold the details of the entity held, from when its detail load is handed
		 * to {@link #execute(EditorTask)} until the load is handled, and for good if it fails, until the entity is set
		 * again, replaced by another, refreshed or reset, and while they are reset ahead of it, see
		 * {@link #resetDetails(Consumer)}. Nothing then persists with the entity, see {@link DetailEditor#updateUpdatable()}.
		 */
		private boolean detailsPending = false;

		/**
		 * True while a load of the values populated which the entity held lacks is in progress, from when it is handed
		 * to {@link #execute(EditorTask)} until it is handled or fails, so that a fresher instance of the same row
		 * arriving meanwhile leaves it to land, see {@link #replace(Entity)}.
		 */
		private boolean populating = false;

		/**
		 * Incremented each time the editor moves on to another entity, see {@link #movedOn()}.
		 */
		private int generation = 0;

		private DefaultEditorEntity() {
			this.exists = new DefaultExists(entityDefinition);
			this.modified = new DefaultModified();
		}

		@Override
		public Entity get() {
			return instance.immutable();
		}

		@Override
		public void set(Entity entity) {
			Entity validated = validateType(entity).immutable();
			changing.run();
			movedOn();
			detailsPending = !detail.editors.isEmpty();
			setEntity(validated);
			List<Column<?>> lacking = lacking(validated, exists.is());
			populating = !lacking.isEmpty();
			if (detailsPending || populating) {
				// the detail editors must be loaded for the new entity, and the values populated which it does not hold,
				// on a background thread
				execute(load(defaultTasks().setDetails(validated, lacking)));
			}
			else {
				// nothing to load; supersede any in-flight load and fire changed
				supersede();
				notifyListeners(validated);
			}
		}

		@Override
		public Sensor changing() {
			return changing.sensor();
		}

		@Override
		public Observer<Entity> replaced() {
			return replaced.observer();
		}

		@Override
		public void replace(Entity entity) {
			boolean identityChanged = !instance.primaryKey().equals(validateType(entity).primaryKey());
			// the same row keeps the values populated which the fresher instance does not bring, while they are loaded anew
			Entity validated = identityChanged ? entity.immutable() : keepPopulated(entity).immutable();
			// a load in progress for this very entity, the same row, is left to land, superseding it would leave the
			// previous one's details, and the values being loaded not arriving
			boolean loading = !identityChanged && (detailsPending || populating);
			if (identityChanged) {
				movedOn();
			}
			boolean loadDetails = identityChanged && !detail.editors.isEmpty();
			if (loadDetails) {
				detailsPending = true;
			}
			setEntity(validated);
			// what the entity given came without is loaded, anew for the same row: a value kept is as old as its load, and
			// an update is refused, as modified by someone else, once it has changed since
			List<Column<?>> lacking = loading ? emptyList() : lacking(identityChanged ? validated : entity, exists.is());
			if (!loading) {
				populating = !lacking.isEmpty();
			}
			if (loadDetails || !lacking.isEmpty()) {
				// the detail editors must be reloaded for the new identity, and the values populated which the entity does
				// not hold loaded, on a background thread
				execute(load(defaultTasks().replaceDetails(validated, lacking, loadDetails)));
			}
			else {
				// nothing to load; supersede any in-flight refresh and fire replaced
				if (!loading) {
					supersede();
				}
				replaced.accept(validated);
			}
		}

		@Override
		public void refresh() {
			execute(load(tasks().refresh()));
		}

		@Override
		public void defaults() {
			changing.run();
			movedOn();
			supersede();
			resetDetails(detailEntity -> detailEntity.resetDefaults(false, true));
			setEntity(defaultEntity(true));
			notifyListeners(get());
		}

		@Override
		public void clear() {
			changing.run();
			movedOn();
			supersede();
			resetDetails(detailEntity -> detailEntity.resetCleared(false));
			clearEntity();
			notifyListeners(get());
		}

		@Override
		public Exists exists() {
			return exists;
		}

		@Override
		public Modified modified() {
			return modified;
		}

		@Override
		public Present present() {
			return present;
		}

		@Override
		public ObservableState primaryKeyPresent() {
			return primaryKeyPresent;
		}

		@Override
		public ObservableState valid() {
			return valid;
		}

		@Override
		public void revert() {
			detail.editors.values().forEach(detail -> detail.editor.entity().revert());
			//the foreign keys first, each restoring its columns along with the entity it references, a column
			//restored first leaving its foreign key without it, then the attributes still modified
			restore(entityDefinition.foreignKeys().get());
			restore(entityDefinition.attributes().get());
		}

		/**
		 * Restores the given attributes which are modified, giving a value only to those.
		 * @param attributes the attributes to restore
		 */
		private void restore(Collection<? extends Attribute<?>> attributes) {
			for (Attribute<?> attribute : attributes) {
				if (instance.modified(attribute)) {
					editorValue(attribute).restore();
				}
			}
		}

		/**
		 * Sets the entity, every value at once, notifying the values which changed one at a time, in the order of
		 * the attributes. An edit made while they are notified is ignored, so setting an entity never modifies it.
		 * Until a value has been notified, whatever reflects it still shows the value it replaces, a combo box
		 * filtered by an earlier value clearing a selection left over from the previous entity for example.
		 * @param entity the entity to set
		 */
		private void setEntity(Entity entity) {
			setEntity(entity, false);
		}

		private void clearEntity() {
			setEntity(createEntity(DefaultEditorEntity::nullValue), true);
		}

		private void setEntity(Entity entity, boolean empty) {
			this.empty = empty;
			Map<Attribute<?>, Object> affectedAttributes = instance.set(entity);
			notifyValues(affectedAttributes::containsKey);
		}

		/**
		 * Notifies the values affected, one at a time, in the order of the attributes, an edit made meanwhile ignored,
		 * see {@link #setEntity(Entity)}.
		 * @param affected the attributes whose values changed
		 */
		private void notifyValues(Predicate<Attribute<?>> affected) {
			updateStates();
			boolean wasNotifying = notifying;
			notifying = true;
			try {
				entityDefinition.attributes().get().stream()
								.filter(affected)
								.forEach(AbstractEntityEditor.this::notifyValueChange);
			}
			finally {
				notifying = wasNotifying;
			}
			//those of the values which did not change, one being modified in only one of the two entities for example
			attributePresent.values().forEach(EditorState::notifyChange);
			attributeModified.values().forEach(EditorState::notifyChange);
		}

		/**
		 * Gives the entity held the values loaded for it, those of the given columns and the entities their foreign
		 * keys reference, as values it holds, not as changes, notifying them as when an entity is set. A value edited
		 * since the load began is overwritten. A referenced entity is taken only if its key is the one this entity
		 * holds, the row possibly having changed since this one was read.
		 * @param completed the entity set, with the values loaded, or without them in case there was no row
		 * @param lacking the columns the entity lacked when it was set
		 * @see EditorValue#populate()
		 */
		private void populate(Entity completed, List<Column<?>> lacking) {
			populating = false;
			List<Column<?>> loaded = lacking.stream()
							.filter(completed::contains)
							.collect(toList());
			if (loaded.isEmpty()) {
				return;
			}
			Map<Attribute<?>, @Nullable Object> before = new HashMap<>();
			entityDefinition.attributes().get().forEach(attribute -> before.put(attribute, instance.get(attribute)));
			loaded.forEach(column -> {
				if (instance.contains(column)) {
					//edited since, removed so that the value loaded goes in as the one held
					instance.remove(column);
				}
				instance.set((Column<Object>) column, completed.get(column));
			});
			foreignKeys(loaded).forEach(foreignKey -> {
				Entity referenced = completed.get(foreignKey);
				if (referenced != null && !instance.contains(foreignKey) && referenced.primaryKey().equals(instance.key(foreignKey))) {
					instance.set(foreignKey, referenced);
				}
			});
			notifyValues(attribute -> !Objects.deepEquals(before.get(attribute), instance.get(attribute)));
		}

		/**
		 * @param entity a fresher instance of the row held
		 * @return the given entity, along with the values populated which it does not hold and this one does, as this
		 * one loaded them, an edit of one discarded, as a replace discards every edit. They are kept until loaded anew,
		 * so that what shows them does not lose them meanwhile, and is notified only of one which changed
		 */
		private Entity keepPopulated(Entity entity) {
			List<Column<?>> kept = populatedColumns.stream()
							.filter(column -> !entity.contains(column) && instance.contains(column))
							.collect(toList());
			if (kept.isEmpty()) {
				return entity;
			}
			Entity merged = entity.copy().mutable();
			kept.forEach(column -> merged.set((Column<Object>) column, instance.original(column)));
			foreignKeys(kept).forEach(foreignKey -> {
				Entity referenced = instance.original(foreignKey);
				if (referenced != null && !merged.contains(foreignKey) && referenced.primaryKey().equals(merged.key(foreignKey))) {
					merged.set(foreignKey, referenced);
				}
			});

			return merged;
		}

		/**
		 * A load which fails, whether when performed or when its result is handled, clears the detail editors and throws the
		 * exception as its result is handled, on the UI thread. So whatever executes it, see {@link #execute(EditorTask)}, need
		 * not know of it, and a superseded one, its result not handled, leaves the detail editors to the one superseding it.
		 * @param task the task performing the load
		 * @return a task performing the load, which does not throw
		 */
		private EditorTask<Entity> load(EditorTask<Entity> task) {
			return () -> {
				Result<Entity> result = perform(task);

				return () -> {
					try {
						return result.handle();
					}
					catch (RuntimeException | Error e) {
						loadFailed();
						throw e;
					}
				};
			};
		}

		private Result<Entity> perform(EditorTask<Entity> task) {
			try {
				return task.perform();
			}
			catch (RuntimeException | Error e) {
				return () -> {
					throw e;
				};
			}
		}

		/**
		 * A load failed, whichever, the values being loaded not arriving, and the detail editors cleared in case they
		 * do not hold the details of the entity held.
		 */
		private void loadFailed() {
			populating = false;
			clearPendingDetails();
		}

		private <T> @Nullable T persistedOrDefaultValue(AttributeDefinition<T> attributeDefinition) {
			if (value(attributeDefinition.attribute()).persist().is()) {
				T persistedValue = persistedValue(attributeDefinition);
				if (persistedValue != null || !empty) {
					return persistedValue;
				}
			}

			return defaultValue(attributeDefinition);
		}

		private <T> @Nullable T persistedValue(AttributeDefinition<T> attributeDefinition) {
			if (attributeDefinition instanceof ForeignKeyDefinition) {
				return (T) instance.entity((ForeignKey) attributeDefinition.attribute());
			}

			return instance.get(attributeDefinition.attribute());
		}

		private <T> @Nullable T defaultValue(AttributeDefinition<T> attributeDefinition) {
			return value(attributeDefinition.attribute()).defaultValue().getOrThrow().get();
		}

		/**
		 * The editor moves on to another entity, set, replaced by one of another identity, or reset, its detail editors
		 * along with it, so that the result of a persist task created before leaves the editor alone, see {@link DefaultEditorTasks.Held}.
		 */
		private void movedOn() {
			generation++;
			detail.editors.values().forEach(detailEditor -> detailEditor.editor.entity.movedOn());
		}

		/**
		 * The detail load of the entity held has been handled, the detail editors now holding its details.
		 */
		private void detailsLoaded() {
			detailsPending = false;
			populating = false;
			modified.refresh();
		}

		/**
		 * Resets the detail editors ahead of the entity held, which they no longer hold the details of. Not pending, one
		 * present after its reset would be a detail to insert, an existing entity modified until it had been reset as well.
		 * @param reset resets a detail editor
		 */
		private void resetDetails(Consumer<DefaultEditorEntity> reset) {
			populating = false;
			detailsPending = true;
			detail.editors.values().forEach(detailEditor -> reset.accept(detailEditor.editor.entity));
			detailsPending = false;
		}

		/**
		 * Clears the detail editors in case they do not hold the details of the entity held, a load of them pending,
		 * so that a failed task, whichever, does not leave the details of a previous entity on display. The details
		 * remain pending.
		 */
		private void clearPendingDetails() {
			if (detailsPending) {
				detail.editors.values().forEach(detailEditor -> detailEditor.editor.entity.resetCleared(false));
			}
		}

		/**
		 * Resets the entity to its defaults, as {@link #defaults()} does but without {@link #changing()}, the detail editors
		 * reset silently, see {@link #notifyReset(boolean)}.
		 * <p>A detail editor which a load finds empty, or whose detail an update deletes, gets the default values without
		 * the persisted ones, which carry over to a new entity, not to the missing detail of an existing master, which
		 * they would make present, so that loading or updating the master would leave it modified.
		 * @param notifyChanged true to notify {@link #observer()}, false for {@link #replaced()}
		 * @param persisted true to include the persisted values, false for the default values only
		 */
		private void resetDefaults(boolean notifyChanged, boolean persisted) {
			movedOn();
			supersede();
			resetDetails(detailEntity -> detailEntity.resetDefaults(false, persisted));
			setEntity(defaultEntity(persisted));
			notifyReset(notifyChanged);
		}

		/**
		 * A delete, which can not be cancelled, and a detail editor which a load finds empty on the set path notify
		 * {@link #observer()}, as a detail found does, not preceded by {@link #changing()}. A detail editor reset as part of
		 * its master's {@link #defaults()} or {@link #clear()}, or which a load finds empty on the replace path, or which a
		 * load fails, notifies {@link #replaced()}. Either with the entity held, never null.
		 * @param notifyChanged true to notify {@link #observer()}, false for {@link #replaced()}
		 */
		private void notifyReset(boolean notifyChanged) {
			if (notifyChanged) {
				notifyListeners(get());
			}
			else {
				replaced.accept(get());
			}
		}

		/**
		 * Notifies {@link #observer()}, for the tasks, out of reach of {@link #notifyListeners(Object)}.
		 * @param entity the entity held
		 */
		private void notifyChanged(Entity entity) {
			notifyListeners(entity);
		}

		/**
		 * Creates an entity holding the default values and, if requested, the persisted ones, each persisted value which
		 * isn't null applying its propagators, as if it had just been set, in the order of the attributes. A persisted null
		 * propagates nothing, the targets keeping their default values.
		 * @param persisted true to include the persisted values
		 * @return a new entity holding the default values
		 */
		private Entity defaultEntity(boolean persisted) {
			Entity defaultEntity = createEntity(persisted ? this::persistedOrDefaultValue : this::defaultValue);
			if (persisted) {
				entityDefinition.attributes().get().stream()
								.filter(attribute -> persisted(attribute) && defaultEntity.get(attribute) != null)
								.forEach(attribute -> editorValue(attribute).propagate(defaultEntity));
			}
			//the derived values are defaults as well
			defaultEntity.save();

			return defaultEntity;
		}

		private boolean persisted(Attribute<?> attribute) {
			State persist = persistValues.get(attribute);

			return persist != null && persist.is();
		}

		/**
		 * Clears the entity, as {@link #clear()} does but without {@link #changing()}, the detail editors cleared silently,
		 * see {@link #notifyReset(boolean)}.
		 * @param notifyChanged true to notify {@link #observer()}, false for {@link #replaced()}
		 */
		private void resetCleared(boolean notifyChanged) {
			movedOn();
			supersede();
			resetDetails(detailEntity -> detailEntity.resetCleared(false));
			clearEntity();
			notifyReset(notifyChanged);
		}

		private DefaultEditorTasks defaultTasks() {
			return new DefaultEditorTasks(connection);
		}

		private static <T> @Nullable T nullValue(AttributeDefinition<T> attributeDefinition) {
			return null;
		}

		/**
		 * Instantiates a new {@link Entity} using the values provided by {@code valueSupplier}.
		 * Values are populated for {@link ValueAttributeDefinition} and its descendants.
		 * If a {@link ColumnDefinition}s underlying column has a default value the attribute is
		 * skipped unless the attribute itself has a default value, which then overrides the columns default value.
		 * The columns of a foreign key given no value differ, see {@link #addForeignKeyValues(ValueSupplier, Entity)}.
		 * @return an entity instance populated with default values
		 * @see ValueAttributeDefinition.Builder#withDefault(boolean)
		 * @see ValueAttributeDefinition.Builder#defaultValue(Object)
		 */
		private Entity createEntity(ValueSupplier valueSupplier) {
			Entity newEntity = entityDefinition.entity();
			addColumnValues(valueSupplier, newEntity);
			addTransientValues(valueSupplier, newEntity);
			addForeignKeyValues(valueSupplier, newEntity);

			newEntity.save();

			return newEntity;
		}

		private void addColumnValues(ValueSupplier valueSupplier, Entity newEntity) {
			entityDefinition.columns().definitions().stream()
							//these are set via their respective parent foreign key
							.filter(columnDefinition -> !entityDefinition.foreignKeys().contains(columnDefinition.attribute()))
							.filter(columnDefinition -> !columnDefinition.withDefault() || columnDefinition.hasDefaultValue())
							// lazy loaded values are left out, unless populated, a new entity then holding them
							.filter(columnDefinition -> columnDefinition.selected() || populatedColumns.contains(columnDefinition.attribute()))
							.map(columnDefinition -> (ColumnDefinition<Object>) columnDefinition)
							.forEach(columnDefinition -> newEntity.set(columnDefinition.attribute(), valueSupplier.get(columnDefinition)));
		}

		private void addTransientValues(ValueSupplier valueSupplier, Entity newEntity) {
			entityDefinition.attributes().definitions().stream()
							.filter(PropertyDefinition.class::isInstance)
							.map(PropertyDefinition.class::cast)
							.map(attributeDefinition -> (PropertyDefinition<Object>) attributeDefinition)
							.forEach(attributeDefinition -> newEntity.set(attributeDefinition.attribute(), valueSupplier.get(attributeDefinition)));
		}

		/**
		 * Sets each foreign key given a value, along with its columns. The columns of a foreign key given none are set to
		 * null, except a column whose default the database provides, which is left out, so the database fills it in, and a
		 * column set by another foreign key, which is left as is. The supplier is not asked for the columns, as a value,
		 * a default value or a persisted one, would reference an entity which is not loaded, which nothing shows.
		 */
		private void addForeignKeyValues(ValueSupplier valueSupplier, Entity newEntity) {
			List<ForeignKey> withoutValue = new ArrayList<>();
			entityDefinition.foreignKeys().definitions().forEach(foreignKeyDefinition -> {
				Entity value = valueSupplier.get(foreignKeyDefinition);
				if (value == null) {
					withoutValue.add(foreignKeyDefinition.attribute());
				}
				else {
					newEntity.set(foreignKeyDefinition.attribute(), value);
				}
			});
			withoutValue.stream()
							.flatMap(foreignKey -> foreignKey.references().stream())
							.map(ForeignKey.Reference::column)
							.distinct()
							.filter(column -> !newEntity.contains(column))
							.filter(column -> !entityDefinition.columns().definition(column).withDefault())
							.forEach(column -> newEntity.set(column, null));
		}
	}

	private final class DefaultEditorTasks implements EditorTasks {

		private static final String NOT_MODIFIED = "Entity is not modified: ";
		private static final String DETAILS_PENDING = "The detail editors do not hold the details of the entity, " +
						"their load in progress or having failed, set or refresh it to load them: ";
		private static final String REFRESH = "refresh {}";
		private static final String INSERT = "insert {}";
		private static final String UPDATE = "update {}";
		private static final String DELETE = "delete {}";

		private final EntityConnection connection;

		private DefaultEditorTasks(EntityConnection connection) {
			this.connection = connection;
		}

		@Override
		public EditorTask<Entity> insert() throws EntityValidationException {
			return insert(false);
		}

		@Override
		public EditorTask<Entity> insert(boolean clear) throws EntityValidationException {
			return insert(e -> {}, clear);
		}

		@Override
		public EditorTask<Entity> insert(Consumer<Entity> before) throws EntityValidationException {
			return insert(before, false);
		}

		private EditorTask<Entity> insert(Consumer<Entity> before, boolean clear) throws EntityValidationException {
			verifyInsert();
			Entity entity = entity().get().copy().mutable();
			removeGeneratedValues(entity);
			removeDatabaseDefaultNulls(entity);
			persistEvents.beforeInsert(entity);

			return detail.editors.isEmpty() ? new InsertEditor(entity, before, clear) : new InsertDetail(entity, before, clear);
		}

		@Override
		public EditorTask<Entity> insert(Entity entity) throws EntityValidationException {
			settings.verifyInsertEnabled();
			validate(requireNonNull(entity), Operation.INSERT);
			entity = entity.copy().mutable();
			persistEvents.beforeInsert(entity);

			return new InsertEntity(entity);
		}

		@Override
		public EditorTask<Collection<Entity>> insert(Collection<Entity> entities) throws EntityValidationException {
			settings.verifyInsertEnabled();
			for (Entity entity : requireNonNull(entities)) {
				validate(entity, Operation.INSERT);
			}
			entities = unmodifiableList(new ArrayList<>(entities));
			persistEvents.beforeInsert(entities);

			return new InsertEntities(entities);
		}

		@Override
		public EditorTask<Entity> update() throws EntityValidationException {
			verifyUpdate();
			Entity entity = entity().get().copy().mutable();
			persistEvents.beforeUpdate(entity);

			return detail.editors.isEmpty() ? new UpdateEditor(entity) : new UpdateDetail(entity);
		}

		@Override
		public EditorTask<Entity> update(Entity entity) throws EntityValidationException {
			settings.verifyUpdateEnabled(1);
			validate(requireNonNull(entity), Operation.UPDATE);
			if (!entity.modified()) {
				throw new IllegalStateException(NOT_MODIFIED + entity);
			}
			entity = entity.copy().mutable();
			persistEvents.beforeUpdate(entity);

			return new UpdateEntity(entity);
		}

		@Override
		public EditorTask<Collection<Entity>> update(Collection<Entity> entities) throws EntityValidationException {
			settings.verifyUpdateEnabled(requireNonNull(entities).size());
			for (Entity entity : entities) {
				validate(entity, Operation.UPDATE);
			}
			for (Entity entity : entities) {
				if (!entity.modified()) {
					throw new IllegalStateException(NOT_MODIFIED + entity);
				}
			}
			entities = unmodifiableList(new ArrayList<>(entities));
			persistEvents.beforeUpdate(entities);

			return new UpdateEntities(entities);
		}

		@Override
		public EditorTask<Entity> delete() {
			return delete(() -> AbstractEntityEditor.this.entity.resetDefaults(true, true));
		}

		/**
		 * @param reset resets the editor once the entity it holds has been deleted
		 */
		private EditorTask<Entity> delete(Runnable reset) {
			verifyDelete();
			Entity entity = entity().get().copy().mutable();
			entity.revert();// in case of a modified primary key
			persistEvents.beforeDelete(entity);

			return detail.editors.isEmpty() ? new DeleteEditor(entity, reset) : new DeleteDetail(entity, reset);
		}

		@Override
		public EditorTask<Entity> delete(Entity entity) {
			settings.verifyDeleteEnabled();
			entity = requireNonNull(entity).copy().mutable();
			entity.revert();// in case of a modified primary key
			persistEvents.beforeDelete(entity);

			return new DeleteEntity(entity);
		}

		@Override
		public EditorTask<Collection<Entity>> delete(Collection<Entity> entities) {
			settings.verifyDeleteEnabled();
			entities = unmodifiableList(requireNonNull(entities).stream()
							.map(entity -> entity.copy().builder()
											.original()// in case of a modified primary key
											.build())
							.collect(toList()));
			persistEvents.beforeDelete(entities);

			return new DeleteEntities(entities);
		}

		@Override
		public EditorTask<Entity> refresh() {
			if (!entity.exists().is()) {
				throw new IllegalStateException("Can not refresh a non-existing entity");
			}

			return new RefreshEditor();
		}

		private EditorTask<Entity> set(Entity entity) {
			return new SetEntity(entity);
		}

		/**
		 * Verifies that the entity held can be inserted, along with the details inserted with it, before anything is
		 * notified, so that no before event fires for an insert then refused. The detail tasks verify again when created,
		 * after the before event, which a listener may have used to change the details.
		 */
		private void verifyInsert() throws EntityValidationException {
			settings.verifyInsertEnabled();
			verifyDetailsLoaded();
			validate(entity().get(), Operation.INSERT);
			for (DetailEditor detailEditor : detail.editors.values()) {
				if (detailEditor.editor.entity().present().is()) {
					detailTasks(detailEditor).verifyInsert();
				}
			}
		}

		/**
		 * Verifies that the entity held can be updated, along with the details persisted with it, see {@link #verifyInsert()}.
		 */
		private void verifyUpdate() throws EntityValidationException {
			settings.verifyUpdateEnabled(1);
			verifyDetailsLoaded();
			validate(entity().get(), Operation.UPDATE);
			if (!entity.modified().is()) {
				throw new IllegalStateException(NOT_MODIFIED + entity().get());
			}
			for (DetailEditor detailEditor : detail.editors.values()) {
				if (detailEditor.insert) {
					detailTasks(detailEditor).verifyInsert();
				}
				else if (detailEditor.update) {
					detailTasks(detailEditor).verifyUpdate();
				}
				else if (detailEditor.delete) {
					detailTasks(detailEditor).verifyDelete();
				}
			}
		}

		/**
		 * Verifies that the entity held can be deleted, along with the details deleted with it, see {@link #verifyInsert()}.
		 */
		private void verifyDelete() {
			settings.verifyDeleteEnabled();
			verifyDetailsLoaded();
			for (DetailEditor detailEditor : detail.editors.values()) {
				if (detailEditor.editor.entity().exists().is()) {
					detailTasks(detailEditor).verifyDelete();
				}
			}
		}

		private DefaultEditorTasks detailTasks(DetailEditor detailEditor) {
			return (DefaultEditorTasks) detailEditor.editor.tasks(connection);
		}

		/**
		 * A task persisting the entity held persists its detail editors along with it, so they must hold its details.
		 */
		private void verifyDetailsLoaded() {
			if (entity.detailsPending && !detail.editors.isEmpty()) {
				throw new IllegalStateException(DETAILS_PENDING + entity().get());
			}
		}

		/**
		 * Removes the generated values an existing active entity holds unmodified from the entity about to be inserted,
		 * so that the insert is a new row, its generators making them as for a new entity, whatever the generator: one
		 * preserving a value given, {@link Column.Generator#preserving(Column.Generator)}, would otherwise insert the
		 * existing entity's key, refused as a duplicate, or recreating the row where it has been deleted since. A value
		 * changed, a key typed in, is kept. Reads {@link ColumnDefinition#generated()} only, the generator being unknown
		 * to a client of a server.
		 * @param entity the entity about to be inserted
		 */
		private void removeGeneratedValues(Entity entity) {
			if (entity().exists().is()) {
				entityDefinition.columns().definitions().stream()
								.filter(ColumnDefinition::generated)
								.map(ColumnDefinition::attribute)
								.filter(column -> entity.contains(column) && !entity.modified(column))
								.collect(toList())
								.forEach(entity::remove);
			}
		}

		/**
		 * Removes each null held for a column whose default the database provides from the entity about to be inserted,
		 * so that the database fills it in, as it does for one the entity never held. A value given and then cleared, or
		 * reverted, is a null the entity holds, which would otherwise be inserted as null, failing the insert where the
		 * column is not nullable, validation exempting such a column for a new entity.
		 * @param entity the entity about to be inserted
		 */
		private void removeDatabaseDefaultNulls(Entity entity) {
			entityDefinition.columns().definitions().stream()
							.filter(ColumnDefinition::withDefault)
							.map(ColumnDefinition::attribute)
							.filter(column -> entity.contains(column) && entity.get(column) == null)
							.collect(toList())
							.forEach(entity::remove);
		}

		private EditorTask<Entity> replace(Entity entity) {
			return new ReplaceEntity(entity, null);
		}

		private EditorTask<Entity> replace(Entity entity, Held held) {
			return new ReplaceEntity(entity, held);
		}

		private Result<Entity> reset(Entity inserted, Held held) {
			return () -> {
				if (held.current()) {
					entity.resetDefaults(true, true);
				}

				return inserted;
			};
		}

		private final class InsertDetail implements EditorTask<Entity> {

			private final Entity entity;
			private final Held held = new Held();
			private final Collection<EditorTask<Entity>> tasks = new ArrayList<>(detail.editors.size());
			private final Consumer<Entity> before;
			private final boolean clear;

			private @Nullable Entity inserted;

			private InsertDetail(Entity entity, Consumer<Entity> before, boolean clear) throws EntityValidationException {
				this.entity = entity;
				this.before = requireNonNull(before);
				this.clear = clear;
				for (DetailEditor detailEditor : detail.editors.values()) {
					if (detailEditor.editor.entity().present().is()) {
						tasks.add(detailTasks(detailEditor).insert(detail ->
										detailEditor.link.beforeInsert.apply(detail, inserted(), connection), clear));
					}
				}
			}

			@Override
			public Result<Entity> perform() {
				LOG.debug(INSERT, entity);
				return transaction(connection, this::insert);
			}

			private Result<Entity> insert() {
				before.accept(entity);
				inserted = persistence.get().insert(entity, connection);
				Collection<Result<Entity>> detail = detail();
				Result<Entity> result = clear ? reset(inserted, held) : replace(inserted, held).perform();
				return () -> {
					if (clear && held.current()) {
						//the details are reset as they are handled, ahead of the entity, see DefaultEditorEntity.resetDetails()
						AbstractEntityEditor.this.entity.detailsPending = true;
					}
					detail.forEach(Result::handle);
					result.handle();
					persistEvents.afterInsert(inserted);

					return inserted;
				};
			}

			private Collection<Result<Entity>> detail() {
				return tasks.stream()
								.map(EditorTask::perform)
								.collect(toList());
			}

			private @Nullable Entity inserted() {
				return inserted;
			}
		}

		private final class UpdateDetail implements EditorTask<Entity> {

			private final Entity entity;
			private final Held held = new Held();
			private final Collection<EditorTask<Entity>> tasks = new ArrayList<>(detail.editors.size());

			private @Nullable Entity updated;

			private UpdateDetail(Entity entity) throws EntityValidationException {
				this.entity = entity;
				for (DetailEditor detailEditor : detail.editors.values()) {
					if (detailEditor.insert) {
						tasks.add(detailEditor.editor.tasks(connection).insert(detail ->
										detailEditor.link.beforeInsert.apply(detail, updated(), connection)));
					}
					else if (detailEditor.update) {
						tasks.add(detailEditor.editor.tasks(connection).update());
					}
					else if (detailEditor.delete) {
						tasks.add(detailTasks(detailEditor).delete(() -> detailEditor.resetEmpty(true)));
					}
				}
			}

			@Override
			public Result<Entity> perform() {
				LOG.debug(UPDATE, entity);
				return transaction(connection, this::update);
			}

			private Result<Entity> update() {
				updated = entity;
				if (entity.modified()) {
					updated = persistence.get().update(entity, connection);
				}
				Collection<Result<Entity>> detail = detail();
				Result<Entity> replace = replace(updated, held).perform();
				return () -> {
					detail.forEach(Result::handle);
					replace.handle();
					persistEvents.afterUpdate(entity, updated);

					return updated;
				};
			}

			private Collection<Result<Entity>> detail() {
				return tasks.stream()
								.map(EditorTask::perform)
								.collect(toList());
			}

			private @Nullable Entity updated() {
				return updated;
			}
		}

		private final class DeleteDetail implements EditorTask<Entity> {

			private final Entity entity;
			private final Runnable reset;
			private final Held held = new Held();
			private final Collection<EditorTask<Entity>> tasks = new ArrayList<>(detail.editors.size());

			private DeleteDetail(Entity entity, Runnable reset) {
				this.entity = entity;
				this.reset = reset;
				for (DetailEditor detailEditor : detail.editors.values()) {
					if (detailEditor.editor.entity().exists().is()) {
						tasks.add(detailEditor.editor.tasks(connection).delete());
					}
				}
			}

			@Override
			public Result<Entity> perform() {
				LOG.debug(DELETE, entity);
				return transaction(connection, this::delete);
			}

			private Result<Entity> delete() {
				Collection<Result<Entity>> detail = detail();
				persistence.get().delete(entity, connection);
				return () -> {
					if (held.current()) {
						//the details are reset as they are handled, ahead of the entity, see DefaultEditorEntity.resetDetails()
						AbstractEntityEditor.this.entity.detailsPending = true;
					}
					detail.forEach(Result::handle);
					if (held.current()) {
						reset.run();
					}
					persistEvents.afterDelete(entity);

					return entity;
				};
			}

			private Collection<Result<Entity>> detail() {
				return tasks.stream()
								.map(EditorTask::perform)
								.collect(toList());
			}
		}

		private final class InsertEditor implements EditorTask<Entity> {

			private final Entity entity;
			private final Held held = new Held();
			private final Consumer<Entity> before;
			private final boolean clear;

			private InsertEditor(Entity entity, Consumer<Entity> before, boolean clear) {
				this.entity = entity;
				this.before = requireNonNull(before);
				this.clear = clear;
			}

			@Override
			public Result<Entity> perform() {
				LOG.debug(INSERT, entity);
				before.accept(entity);
				Entity inserted = persistence.get().insert(entity, connection);
				Result<Entity> result = clear ? reset(inserted, held) : replace(inserted, held).perform();
				return () -> {
					result.handle();
					persistEvents.afterInsert(inserted);

					return inserted;
				};
			}
		}

		private final class UpdateEditor implements EditorTask<Entity> {

			private final Entity entity;
			private final Held held = new Held();

			private UpdateEditor(Entity entity) {
				this.entity = entity;
			}

			@Override
			public Result<Entity> perform() {
				LOG.debug(UPDATE, entity);
				Entity updated = persistence.get().update(entity, connection);
				Result<Entity> replace = replace(updated, held).perform();
				return () -> {
					replace.handle();
					persistEvents.afterUpdate(entity, updated);

					return updated;
				};
			}
		}

		private final class DeleteEditor implements EditorTask<Entity> {

			private final Entity entity;
			private final Runnable reset;
			private final Held held = new Held();

			private DeleteEditor(Entity entity, Runnable reset) {
				this.entity = entity;
				this.reset = reset;
			}

			@Override
			public Result<Entity> perform() {
				LOG.debug(DELETE, entity);
				persistence.get().delete(entity, connection);
				return () -> {
					if (held.current()) {
						reset.run();
					}
					persistEvents.afterDelete(entity);

					return entity;
				};
			}
		}

		private final class InsertEntity implements EditorTask<Entity> {

			private final Entity entity;

			private InsertEntity(Entity entity) {
				this.entity = entity;
			}

			@Override
			public Result<Entity> perform() {
				LOG.debug(INSERT, entity);
				Entity inserted = persistence.get().insert(entity, connection);
				return () -> {
					persistEvents.afterInsert(inserted);

					return inserted;
				};
			}
		}

		private final class InsertEntities implements EditorTask<Collection<Entity>> {

			private final Collection<Entity> entities;

			private InsertEntities(Collection<Entity> entities) {
				this.entities = entities;
			}

			@Override
			public Result<Collection<Entity>> perform() {
				LOG.debug(INSERT, entities);
				Collection<Entity> inserted = persistence.get().insert(entities, connection);
				return () -> {
					persistEvents.afterInsert(inserted);

					return inserted;
				};
			}
		}

		private final class UpdateEntity implements EditorTask<Entity> {

			private final Entity entity;

			private UpdateEntity(Entity entity) {
				this.entity = entity;
			}

			@Override
			public Result<Entity> perform() {
				LOG.debug(UPDATE, entity);
				Entity updated = persistence.get().update(entity, connection);
				return () -> {
					persistEvents.afterUpdate(entity, updated);

					return updated;
				};
			}
		}

		private final class UpdateEntities implements EditorTask<Collection<Entity>> {

			private final Collection<Entity> entities;

			private UpdateEntities(Collection<Entity> entities) {
				this.entities = entities;
			}

			@Override
			public Result<Collection<Entity>> perform() {
				LOG.debug(UPDATE, entities);
				Collection<Entity> updated = persistence.get().update(entities, connection);
				return () -> {
					persistEvents.afterUpdate(originalEntityMap(entities, updated));

					return updated;
				};
			}

			/**
			 * Maps the given entities and their updated counterparts, assumes a single copy of each entity in the given lists.
			 * @param entitiesBeforeUpdate the entities before update
			 * @param entitiesAfterUpdate the entities after update
			 * @return the updated entities mapped to their respective state before the update
			 */
			private static Map<Entity, Entity> originalEntityMap(Collection<Entity> entitiesBeforeUpdate,
																													 Collection<Entity> entitiesAfterUpdate) {
				List<Entity> entitiesAfterUpdateCopy = new ArrayList<>(entitiesAfterUpdate);
				Map<Entity, Entity> entityMap = new HashMap<>(entitiesBeforeUpdate.size());
				for (Entity entity : entitiesBeforeUpdate) {
					entityMap.put(entity.immutable(), findAndRemove(entity.primaryKey(), entitiesAfterUpdateCopy.listIterator()));
				}

				return unmodifiableMap(entityMap);
			}

			private static Entity findAndRemove(Entity.Key primaryKey, ListIterator<Entity> iterator) {
				while (iterator.hasNext()) {
					Entity current = iterator.next();
					if (current.primaryKey().equals(primaryKey)) {
						iterator.remove();

						return current;
					}
				}

				throw new IllegalStateException("Updated entity not found");
			}
		}

		private final class DeleteEntity implements EditorTask<Entity> {

			private final Entity entity;

			private DeleteEntity(Entity entity) {
				this.entity = entity;
			}

			@Override
			public Result<Entity> perform() {
				LOG.debug(DELETE, entity);
				persistence.get().delete(entity, connection);
				return () -> {
					persistEvents.afterDelete(entity);

					return entity;
				};
			}
		}

		private final class DeleteEntities implements EditorTask<Collection<Entity>> {

			private final Collection<Entity> entities;

			private DeleteEntities(Collection<Entity> entities) {
				this.entities = entities;
			}

			@Override
			public Result<Collection<Entity>> perform() {
				LOG.debug(DELETE, entities);
				persistence.get().delete(entities, connection);
				return () -> {
					persistEvents.afterDelete(entities);

					return entities;
				};
			}
		}

		private final class RefreshEditor implements EditorTask<Entity> {

			private final Entity.Key key;

			private RefreshEditor() {
				this.key = entity.instance.originalPrimaryKey();
			}

			@Override
			public Result<Entity> perform() {
				LOG.debug(REFRESH, key);
				Entity refreshed = connection.selectSingle(where(key(key))
												.include(entityDefinition.columns().definitions().stream()
																.filter(definition -> !definition.selected())
																.map(ColumnDefinition::attribute)
																.filter(entity.instance::contains)
																.collect(toSet())))
								.immutable();// passed on to detail Select providers
				Result<Entity> set = set(refreshed).perform();
				return () -> {
					set.handle();

					return refreshed;
				};
			}
		}

		private List<Result<Entity>> loadDetails(Entity master, boolean replace) {
			return detail.load(master, connection).stream()
							.map(detail -> detail.editor.populate(master, detail.entity, connection, replace))
							.map(EditorTask::perform)
							.collect(toList());
		}

		/**
		 * Loads the values of the given columns, populated ones the given entity does not hold, and the entities their
		 * foreign keys reference, by the entity's original primary key.
		 * @param entity an existing entity
		 * @param lacking the columns to load, see {@link #lacking(Entity, boolean)}
		 * @return the given entity along with the values loaded, as values it holds, or the entity itself in case
		 * there is nothing to load or no such row
		 * @see EditorValue#populate()
		 */
		private Entity complete(Entity entity, List<Column<?>> lacking) {
			if (lacking.isEmpty()) {
				return entity;
			}
			Collection<ForeignKey> foreignKeys = foreignKeys(lacking);
			//the foreign keys along with their columns, or the entities they reference are not loaded
			List<Attribute<?>> attributes = new ArrayList<>(lacking);
			attributes.addAll(foreignKeys);
			List<Entity> rows = connection.select(where(key(entity.originalPrimaryKey()))
							.attributes(attributes)
							.build());
			if (rows.isEmpty()) {
				return entity;
			}
			Entity loaded = rows.get(0);
			Entity completed = entity.copy().mutable();
			lacking.forEach(column -> completed.set((Column<Object>) column, loaded.get(column)));
			foreignKeys.forEach(foreignKey -> {
				Entity referenced = loaded.get(foreignKey);
				if (referenced != null && !completed.contains(foreignKey) && referenced.primaryKey().equals(completed.key(foreignKey))) {
					completed.set(foreignKey, referenced);
				}
			});

			return completed.immutable();
		}

		/**
		 * @return the given entity, completed in case it exists and lacks values populated, see {@link #complete(Entity, List)}
		 */
		private Entity complete(Entity entity) {
			return complete(entity, lacking(entity, AbstractEntityEditor.this.entity.exists.predicate.getOrThrow().test(entity)));
		}

		private final class SetEntity implements EditorTask<Entity> {

			private final Entity entityToSet;

			private SetEntity(Entity entityToSet) {
				this.entityToSet = validateType(entityToSet).immutable();
			}

			@Override
			public Result<Entity> perform() {
				Entity completed = complete(entityToSet);
				List<Result<Entity>> details = loadDetails(completed, false);
				return () -> {
					details.forEach(Result::handle);
					entity.detailsPending = false;
					entity.populating = false;
					entity.setEntity(completed);
					entity.notifyChanged(completed);

					return completed;
				};
			}
		}

		/**
		 * Replaces the entity held, a persisted one or a detail being loaded.
		 */
		private final class ReplaceEntity implements EditorTask<Entity> {

			private final Entity entityToSet;
			private final @Nullable Held held;
			private final boolean identityChanged;

			/**
			 * @param entityToSet the entity to set
			 * @param held what the editor held when the persist task was created, null for a detail being loaded
			 */
			private ReplaceEntity(Entity entityToSet, @Nullable Held held) {
				this.entityToSet = validateType(entityToSet).immutable();
				this.held = held;
				Entity.Key primaryKey = held == null ? entity.instance.primaryKey() : held.primaryKey;
				this.identityChanged = !primaryKey.equals(entityToSet.primaryKey());
			}

			@Override
			public Result<Entity> perform() {
				Entity completed = complete(entityToSet);
				List<Result<Entity>> details = identityChanged ? loadDetails(completed, true) : emptyList();
				return () -> {
					if (held == null || held.current()) {
						details.forEach(Result::handle);
						if (identityChanged) {
							entity.detailsPending = false;
							entity.populating = false;
						}
						entity.setEntity(completed);
						entity.replaced.accept(completed);
					}

					return completed;
				};
			}
		}

		/**
		 * What the editor held when a persist task was created, captured on the thread creating it, as the task is
		 * performed on another. The result of the task applies to the editor only if it has not moved on since, as it
		 * would otherwise replace or reset the entity moved on to.
		 */
		private final class Held {

			private final Entity.Key primaryKey = entity.instance.primaryKey();
			private final int generation = entity.generation;

			/**
			 * @return true if the editor has not moved on to another entity since
			 */
			private boolean current() {
				return entity.generation == generation;
			}
		}

		/**
		 * Loads what the entity just set is without, its details and the values populated which it does not hold, the
		 * entity itself having been applied already.
		 * @param entityToSet the entity set
		 * @param lacking the columns populated which it does not hold
		 */
		private EditorTask<Entity> setDetails(Entity entityToSet, List<Column<?>> lacking) {
			return () -> {
				Entity completed = complete(entityToSet, lacking);
				List<Result<Entity>> details = loadDetails(completed, false);
				return () -> {
					details.forEach(Result::handle);
					entity.populate(completed, lacking);
					entity.detailsLoaded();
					entity.notifyChanged(completed);

					return completed;
				};
			};
		}

		/**
		 * As {@link #setDetails(Entity, List)}, for an entity replaced.
		 * @param loadDetails true if the details are to be loaded, the entity being another row
		 */
		private EditorTask<Entity> replaceDetails(Entity entityToSet, List<Column<?>> lacking, boolean loadDetails) {
			return () -> {
				Entity completed = complete(entityToSet, lacking);
				List<Result<Entity>> details = loadDetails ? loadDetails(completed, true) : emptyList();
				return () -> {
					details.forEach(Result::handle);
					entity.populate(completed, lacking);
					if (loadDetails) {
						entity.detailsLoaded();
					}
					entity.replaced.accept(completed);

					return completed;
				};
			};
		}
	}

	final class DefaultDetailEditors implements DetailEditors<R> {

		private final Map<LinkKey, DetailEditor> editors = new LinkedHashMap<>();

		@Override
		public void add(EditorLink editorLink) {
			requireNonNull(editorLink);
			DefaultEditorLink link = (DefaultEditorLink) editorLink;
			ForeignKey foreignKey = null;
			if (link instanceof ForeignKeyEditorLink) {
				foreignKey = ((DefaultForeignKeyEditorLink) link).foreignKey();
				if (!entityDefinition.type().equals(foreignKey.referencedType())) {
					throw new IllegalArgumentException("Master editor entity type " + foreignKey.referencedType() +
									" expected, got: " + entityDefinition.type());
				}
				if (!foreignKey.entityType().equals(link.editor.entityDefinition().type())) {
					throw new IllegalArgumentException("Detail editor entity type " + foreignKey.entityType() +
									" expected, got: " + link.editor.entityDefinition().type());
				}
			}
			LinkKey key = new LinkKey(foreignKey, link.name);
			if (editors.containsKey(key)) {
				throw new IllegalArgumentException("Detail editor already exists for " + key);
			}
			if (link.editor.master != null) {
				throw new IllegalArgumentException("Detail editor " + link.editor.entityDefinition.type() +
								" is already registered with a master editor; a detail editor takes part in one registration");
			}
			//a cycle runs back through this editor or one of its masters, every reset and load recursing for good
			for (AbstractEntityEditor<?> editor = AbstractEntityEditor.this; editor != null; editor = editor.master) {
				if (editor == link.editor) {
					throw new IllegalArgumentException("Detail editor " + link.editor.entityDefinition.type() +
									" is this editor or one of its master editors; a detail editor can not be registered in a cycle");
				}
			}
			editors.put(key, new DetailEditor(link, key));
		}

		@Override
		public R get(ForeignKey foreignKey) {
			return findByForeignKey(foreignKey).editor;
		}

		@Override
		public R get(String name) {
			return findByName(name).editor;
		}

		@Override
		public void remove(ForeignKey foreignKey) {
			editors.remove(findByForeignKey(foreignKey).key).unlink();
		}

		@Override
		public void remove(String name) {
			editors.remove(findByName(name).key).unlink();
		}

		@Override
		public String caption(String name) {
			return findByName(name).link.caption;
		}

		@Override
		public String caption(ForeignKey foreignKey) {
			return findByForeignKey(foreignKey).link.caption;
		}

		@Override
		public String name(ForeignKey foreignKey) {
			return findByForeignKey(foreignKey).link.name;
		}

		@Override
		public @Nullable ForeignKey foreignKey(String name) {
			DefaultEditorLink link = findByName(name).link;
			if (link instanceof ForeignKeyEditorLink) {
				return ((DefaultForeignKeyEditorLink) link).foreignKey();
			}

			return null;
		}

		private DetailEditor findByForeignKey(ForeignKey foreignKey) {
			requireNonNull(foreignKey);
			List<DetailEditor> matches = editors.entrySet().stream()
							.filter(entry -> foreignKey.equals(entry.getKey().foreignKey))
							.map(Map.Entry::getValue)
							.collect(toList());
			if (matches.isEmpty()) {
				throw new IllegalArgumentException("No detail editor is associated with foreign key: " + foreignKey);
			}
			if (matches.size() > 1) {
				throw new IllegalStateException("Multiple detail editors are associated with foreign key " +
								foreignKey + "; use get(String) with one of: " + matches.stream()
								.map(detail -> detail.link.name)
								.collect(toList()));
			}

			return matches.get(0);
		}

		private DetailEditor findByName(String name) {
			requireNonNull(name);
			List<DetailEditor> matches = editors.entrySet().stream()
							.filter(entry -> entry.getKey().name.equals(name))
							.map(Map.Entry::getValue)
							.collect(toList());
			if (matches.isEmpty()) {
				throw new IllegalArgumentException("No detail editor is associated with the given name: " + name);
			}
			if (matches.size() > 1) {
				throw new IllegalStateException("Multiple detail editors share the name " + name +
								"; use get(ForeignKey) with one of: " + matches.stream()
												.map(detail -> detail.link instanceof ForeignKeyEditorLink
																? ((DefaultForeignKeyEditorLink) detail.link).foreignKey().toString()
																: "(non-FK link)")
												.collect(toList()));
			}

			return matches.get(0);
		}

		private List<DetailEditorEntity> load(Entity master, EntityConnection connection) {
			if (editors.isEmpty()) {
				return emptyList();
			}

			boolean masterExists = master.exists();
			return editors.values().stream()
							.map(detail -> new DetailEditorEntity(detail, masterExists ? detail.link.entity.get(master, connection) : null))
							.collect(toList());
		}

		private final class DetailEditorEntity {

			private final DetailEditor editor;
			private final @Nullable Entity entity;

			private DetailEditorEntity(DetailEditor editor, @Nullable Entity entity) {
				this.editor = editor;
				this.entity = entity;
			}
		}
	}

	private static final class LinkKey {

		private final @Nullable ForeignKey foreignKey;
		private final String name;

		private LinkKey(@Nullable ForeignKey foreignKey, String name) {
			this.foreignKey = foreignKey;
			this.name = name;
		}

		@Override
		public boolean equals(Object object) {
			if (this == object) {
				return true;
			}
			if (!(object instanceof LinkKey)) {
				return false;
			}
			LinkKey key = (LinkKey) object;

			return Objects.equals(foreignKey, key.foreignKey) && name.equals(key.name);
		}

		@Override
		public int hashCode() {
			return Objects.hash(foreignKey, name);
		}

		@Override
		public String toString() {
			return foreignKey == null ? "name=" + name : "foreignKey=" + foreignKey + ", name=" + name;
		}
	}

	static sealed class DefaultEditorLink implements EditorLink {

		private final PreventPresentModification preventPresentModification = new PreventPresentModification();

		private final AbstractEntityEditor<?> editor;
		private final String name;
		private final String caption;
		private final Predicate<Entity> present;
		private final DetailEntity entity;
		private final BeforeInsert beforeInsert;
		private final boolean clearEmpty;

		private @Nullable Predicate<Entity> previousPresent;

		private DefaultEditorLink(DefaultEditorLinkBuilder builder) {
			this.editor = builder.editor;
			this.name = builder.name;
			this.caption = builder.caption == null ? builder.name : builder.caption;
			this.present = builder.present;
			this.entity = builder.entity;
			this.beforeInsert = builder.beforeInsert;
			this.clearEmpty = builder.clearEmpty;
		}

		/**
		 * Claims the detail editor's present predicate, preventing further modification.
		 * <p>Called from {@link DetailEditors#add(EditorLink)}, not from the constructor, a link
		 * which is built but never added must not leave the editor's predicate locked.
		 * <p>The predicate in place at registration time is remembered, {@link #releasePresent()}
		 * puts it back.
		 */
		private void claimPresent() {
			Value<Predicate<Entity>> predicate = editor.entity().present().predicate();
			previousPresent = predicate.get();
			predicate.set(present);
			predicate.addValidator(preventPresentModification);
		}

		/**
		 * Unlocks the detail editor's present predicate and restores the one in place before
		 * {@link #claimPresent()}, leaving the editor as it was found.
		 */
		private void releasePresent() {
			Value<Predicate<Entity>> predicate = editor.entity().present().predicate();
			predicate.removeValidator(preventPresentModification);
			predicate.set(previousPresent);
			previousPresent = null;
		}

		private class PreventPresentModification implements Validator<Predicate<Entity>> {

			@Override
			public void validate(@Nullable Predicate<Entity> value) {
				if (value != present) {
					throw new IllegalArgumentException("Detail editor present predicate can not be replaced after registration; " +
									"supply it via EditorLink.Builder.present() before calling DetailEditors.add()");
				}
			}
		}
	}

	static final class DefaultForeignKeyEditorLink
					extends DefaultEditorLink implements ForeignKeyEditorLink {

		private final ForeignKey foreignKey;

		private DefaultForeignKeyEditorLink(DefaultEditorLinkBuilder builder, ForeignKey foreignKey) {
			super(builder);
			this.foreignKey = foreignKey;
		}

		private ForeignKey foreignKey() {
			return foreignKey;
		}
	}

	static class DefaultEditorLinkBuilder
					implements EditorLink.Builder {

		static final EditorStep EDITOR = new DefaultEditorStep();

		private final AbstractEntityEditor<?> editor;

		protected String name;
		protected DetailEntity entity;
		protected @Nullable String caption;
		private Predicate<Entity> present = entity -> true;
		private BeforeInsert beforeInsert = (d, m, connection) -> {};
		private boolean clearEmpty = false;

		private DefaultEditorLinkBuilder(AbstractEntityEditor<?> editor, String name, DetailEntity entity) {
			this.editor = editor;
			this.name = name;
			this.entity = entity;
		}

		@Override
		public EditorLink.Builder present(Predicate<Entity> present) {
			this.present = requireNonNull(present);
			return this;
		}

		@Override
		public EditorLink.Builder beforeInsert(BeforeInsert beforeInsert) {
			this.beforeInsert = requireNonNull(beforeInsert);
			return this;
		}

		@Override
		public EditorLink.Builder caption(String caption) {
			if (nullOrEmpty(caption)) {
				throw new IllegalArgumentException("caption must be a non-empty string");
			}
			this.caption = caption;
			return this;
		}

		@Override
		public EditorLink.Builder clearEmpty(boolean clearEmpty) {
			this.clearEmpty = clearEmpty;
			return this;
		}

		@Override
		public EditorLink build() {
			return new DefaultEditorLink(this);
		}

		static final class DefaultEditorStep implements EditorStep {

			@Override
			public ForeignKeyNameStep editor(EntityEditor<?> editor) {
				return new DefaultForeignKeyNameStep((AbstractEntityEditor<?>) requireNonNull(editor));
			}
		}

		private static final class DefaultForeignKeyNameStep implements ForeignKeyNameStep {

			private final AbstractEntityEditor<?> editor;

			private DefaultForeignKeyNameStep(AbstractEntityEditor<?> editor) {
				this.editor = editor;
			}

			@Override
			public ForeignKeyEditorLink.Builder foreignKey(ForeignKey foreignKey) {
				return new DefaultForeignKeyEditorLinkBuilder(editor, requireNonNull(foreignKey).name(),
								foreignKey, new DefaultDetailEntity(foreignKey))
								.beforeInsert(new ForeignKeyBeforeInsert(foreignKey));
			}

			@Override
			public LoadStep name(String name) {
				if (nullOrEmpty(name)) {
					throw new IllegalArgumentException("Detail editor name can't be empty");
				}
				return new DefaultLoadStep(editor, name);
			}
		}

		private static final class DefaultLoadStep implements LoadStep {

			private final AbstractEntityEditor<?> editor;
			private final String name;

			private DefaultLoadStep(AbstractEntityEditor<?> editor, String name) {
				this.editor = editor;
				this.name = name;
			}

			@Override
			public EditorLink.Builder condition(DetailCondition condition) {
				requireNonNull(condition);
				return select(master -> where(condition.get(master)).build());
			}

			@Override
			public EditorLink.Builder select(DetailSelect select) {
				requireNonNull(select);
				return new DefaultEditorLinkBuilder(editor, name, new DefaultDetailEntity(select));
			}

			@Override
			public EditorLink.Builder entity(DetailEntity entity) {
				return new DefaultEditorLinkBuilder(editor, name, requireNonNull(entity));
			}
		}
	}

	private static final class DefaultForeignKeyEditorLinkBuilder
					extends DefaultEditorLinkBuilder implements ForeignKeyEditorLink.Builder {

		private final ForeignKey foreignKey;

		private DefaultForeignKeyEditorLinkBuilder(AbstractEntityEditor<?> editor, String name, ForeignKey foreignKey, DetailEntity entity) {
			super(editor, name, entity);
			this.foreignKey = foreignKey;
		}

		@Override
		public ForeignKeyEditorLink.Builder name(String name) {
			if (nullOrEmpty(name)) {
				throw new IllegalArgumentException("Detail editor name can't be empty");
			}
			this.name = name;
			return this;
		}

		@Override
		public ForeignKeyEditorLink.Builder condition(DetailCondition condition) {
			requireNonNull(condition);
			return select(master -> where(condition.get(master)).build());
		}

		@Override
		public ForeignKeyEditorLink.Builder select(DetailSelect select) {
			requireNonNull(select);
			return entity(new DefaultDetailEntity(select));
		}

		@Override
		public ForeignKeyEditorLink.Builder entity(DetailEntity entity) {
			this.entity = requireNonNull(entity);
			return this;
		}

		@Override
		public ForeignKeyEditorLink.Builder present(Predicate<Entity> present) {
			super.present(present);
			return this;
		}

		@Override
		public ForeignKeyEditorLink.Builder beforeInsert(BeforeInsert beforeInsert) {
			super.beforeInsert(beforeInsert);
			return this;
		}

		@Override
		public ForeignKeyEditorLink.Builder caption(String caption) {
			super.caption(caption);
			return this;
		}

		@Override
		public ForeignKeyEditorLink.Builder clearEmpty(boolean clearEmpty) {
			super.clearEmpty(clearEmpty);
			return this;
		}

		@Override
		public ForeignKeyEditorLink build() {
			return new DefaultForeignKeyEditorLink(this, foreignKey);
		}
	}

	private static final class ForeignKeyDetailSelect implements DetailSelect {

		private final ForeignKey foreignKey;

		private ForeignKeyDetailSelect(ForeignKey foreignKey) {
			this.foreignKey = foreignKey;
		}

		@Override
		public Select get(Entity master) {
			return where(foreignKey.equalTo(master)).build();
		}
	}

	private static final class DefaultDetailEntity implements DetailEntity {

		private final DetailSelect select;

		private DefaultDetailEntity(ForeignKey foreignKey) {
			this(new ForeignKeyDetailSelect(foreignKey));
		}

		private DefaultDetailEntity(DetailSelect select) {
			this.select = select;
		}

		@Override
		public @Nullable Entity get(Entity master, EntityConnection connection) {
			List<Entity> entities = requireNonNull(connection).select(select.get(requireNonNull(master)));
			if (entities.size() > 1) {
				throw new IllegalStateException("Multiple detail rows found for master entity " + master +
								", detail editors require 0-or-1 cardinality");
			}

			return entities.isEmpty() ? null : entities.get(0);
		}
	}

	private static final class ForeignKeyBeforeInsert implements BeforeInsert {

		private final ForeignKey foreignKey;

		private ForeignKeyBeforeInsert(ForeignKey foreignKey) {
			this.foreignKey = foreignKey;
		}

		@Override
		public void apply(Entity detail, Entity master, EntityConnection connection) {
			detail.set(foreignKey, master);
		}
	}

	private final class DetailEditor {

		private final R editor;
		private final DefaultEditorLink link;
		//whether this detail persists with the master, one of insert, update and delete
		private final EditorState updatable = new EditorState();
		private final Runnable refreshStates = this::refreshStates;
		private final LinkKey key;

		private final PreventValidatorModification preventValidatorModification = new PreventValidatorModification();
		private final PreventPersistModification preventPersistModification = new PreventPersistModification();

		private volatile boolean insert = false;
		private volatile boolean update = false;
		private volatile boolean delete = false;

		private @Nullable EntityValidator previousValidator;
		private boolean previousPersist;

		@SuppressWarnings("unchecked")
		private DetailEditor(DefaultEditorLink link, LinkKey key) {
			this.editor = (R) link.editor;
			this.link = link;
			this.key = key;
			link();
		}

		/**
		 * Applies the framework-managed declarations to the detail editor, remembering what each replaces,
		 * so {@link #unlink()} can hand the editor back in the state it was in when it was registered.
		 * <p>The claims write to values the application can have put validators on, so any of them can
		 * throw; what was claimed by then is released again, a registration that could not complete
		 * leaves the editor as it was found and registrable elsewhere.
		 */
		private void link() {
			if (link instanceof ForeignKeyEditorLink) {
				//captured before anything is written, so a failure below hands back exactly what was found
				previousValidator = editor.validator().getOrThrow();
				previousPersist = editor.value(((DefaultForeignKeyEditorLink) link).foreignKey()).persist().is();
			}
			link.editor.master = AbstractEntityEditor.this;
			try {
				link.claimPresent();
				if (link instanceof ForeignKeyEditorLink) {
					ForeignKey foreignKey = ((DefaultForeignKeyEditorLink) link).foreignKey();
					editor.validator().set(new DetailForeignKeyValidator(editor.validator().getOrThrow(),
									foreignKey, link.present));
					editor.validator().addValidator(preventValidatorModification);
					State persist = editor.value(foreignKey).persist();
					persist.set(false);
					persist.addValidator(preventPersistModification);
				}
				editor.values().changed().addListener(refreshStates);
				editor.entity().addListener(refreshStates);
				editor.entity().replaced().addListener(refreshStates);
				editor.entity().modified().addListener(refreshStates);
				entity().modified().additional().add(updatable);
			}
			catch (RuntimeException e) {
				//unlink() tolerates the parts never reached, releasing a claim is a no-op where
				//the claim was never made
				unlink();
				throw e;
			}
		}

		/**
		 * Reverses {@link #link()}, detaching the listeners and putting back the present predicate,
		 * validator and foreign key persistence in place when the detail editor was registered.
		 */
		private void unlink() {
			link.editor.master = null;
			link.releasePresent();
			if (link instanceof ForeignKeyEditorLink) {
				ForeignKey foreignKey = ((DefaultForeignKeyEditorLink) link).foreignKey();
				editor.validator().removeValidator(preventValidatorModification);
				editor.validator().set(previousValidator);
				previousValidator = null;
				State persist = editor.value(foreignKey).persist();
				persist.removeValidator(preventPersistModification);
				persist.set(previousPersist);
			}
			editor.values().changed().removeListener(refreshStates);
			editor.entity().removeListener(refreshStates);
			editor.entity().replaced().removeListener(refreshStates);
			editor.entity().modified().removeListener(refreshStates);
			entity().modified().additional().remove(updatable);
		}

		private void refreshStates() {
			AbstractEntityEditor.this.entity.modified.refresh();
		}

		/**
		 * Updates what persists with the master, nothing while this detail editor holds the details of a previous master.
		 */
		private void updateUpdatable() {
			boolean masterExists = entity().exists().is() && !AbstractEntityEditor.this.entity.detailsPending;
			boolean exists = editor.entity().exists().is();
			boolean modified = editor.entity().modified().is();
			insert = masterExists && editor.entity().present().is() && !exists;
			update = masterExists && editor.entity().present().is() && exists && modified;
			delete = masterExists && !editor.entity().present().is() && exists;
			updatable.update(insert || update || delete);
		}

		/**
		 * Resets the detail editor, the master existing but having no detail, one not found by a load or deleted by an update.
		 * @see EditorLink.Builder#clearEmpty(boolean)
		 */
		private void resetEmpty(boolean notifyChanged) {
			if (link.clearEmpty) {
				editor.entity.resetCleared(notifyChanged);
			}
			else {
				editor.entity.resetDefaults(notifyChanged, false);
			}
		}

		private EditorTask<Entity> populate(Entity master, @Nullable Entity detail, EntityConnection connection, boolean replace) {
			if (detail == null) {
				return () -> () -> {
					//as a detail found, changed on the set path, replaced on the replace path
					resetEmpty(!replace);

					return master;
				};
			}

			DefaultEditorTasks tasks = (DefaultEditorTasks) editor.tasks(connection);

			return replace ? tasks.replace(detail) : tasks.set(detail);
		}
	}

	private static final class PopulateValidator implements Validator<Boolean> {

		private final Attribute<?> attribute;

		private PopulateValidator(Attribute<?> attribute) {
			this.attribute = attribute;
		}

		@Override
		public void validate(@Nullable Boolean populate) {
			if (Boolean.TRUE.equals(populate) && !(attribute instanceof Column) && !(attribute instanceof ForeignKey)) {
				throw new IllegalArgumentException("Only a column or a foreign key can be populated, there being nothing to load for: " + attribute);
			}
		}
	}

	private static final class PreventPersistModification implements Validator<Boolean> {

		@Override
		public void validate(@Nullable Boolean persist) {
			if (Boolean.TRUE.equals(persist)) {
				throw new IllegalArgumentException("A detail editor's master foreign key is framework-managed and can not be made persistent; " +
								"it is populated from the master during persistence");
			}
		}
	}

	private static final class PreventValidatorModification implements Validator<EntityValidator> {

		@Override
		public void validate(@Nullable EntityValidator validator) {
			if (!(validator instanceof DetailForeignKeyValidator)) {
				throw new IllegalArgumentException("Detail editor validator can not be replaced after registration; " +
								"set a custom validator before calling DetailEditors.add()");
			}
		}
	}

	/**
	 * Wraps a detail editor's validator with two detail-specific exemptions:
	 * <ul>
	 * <li>A detail that is not {@link EditorEntity#present() present} will not be created, so it is neither validated nor
	 * warned about — an absent detail's empty required fields are not errors (its {@code present()} predicate typically
	 * keys on exactly such a field), and there is nothing to say about the values of a row that is not going to exist.
	 * Both resume as normal once it becomes present. Presence is the link's predicate tested on the entity validated,
	 * not the detail editor's present state, so validating another entity, a row of a table model the editor serves
	 * for example, judges that entity.
	 * <li>While present, a {@link NullValueException} on the master {@link ForeignKey} (and its reference columns) is still
	 * exempt — it is null during editing and populated from the master at insert.
	 * </ul>
	 * <p>The second exemption has no warning counterpart. It excludes one flavour of error, a complaint about a null the
	 * framework fills in, and lets every other error on the foreign key through; a warning carries no such flavour, so
	 * warnings on the foreign key are delegated like any other.
	 */
	static final class DetailForeignKeyValidator implements EntityValidator {

		private final EntityValidator validator;
		private final ForeignKey foreignKey;
		private final Predicate<Entity> present;

		private DetailForeignKeyValidator(EntityValidator validator, ForeignKey foreignKey, Predicate<Entity> present) {
			this.validator = validator;
			this.foreignKey = foreignKey;
			this.present = present;
		}

		@Override
		public boolean nullable(Entity entity, Attribute<?> attribute) {
			return validator.nullable(entity, attribute);
		}

		@Override
		public void validate(Entity entity, Attribute<?> attribute, Operation operation) throws AttributeValidationException {
			if (!present.test(entity)) {
				return;
			}
			try {
				validator.validate(entity, attribute, operation);
			}
			catch (AttributeValidationException e) {
				if (notExcluded(e)) {
					throw e;
				}
			}
		}

		@Override
		public void validate(Entity entity, Operation operation) throws EntityValidationException {
			if (!present.test(entity)) {
				return;
			}
			try {
				validator.validate(entity, operation);
			}
			catch (EntityValidationException e) {
				if (e.exceptions().isEmpty()) {
					throw e;
				}
				List<AttributeValidationException> filtered = e.exceptions().stream()
								.filter(this::notExcluded)
								.collect(toList());
				if (!filtered.isEmpty()) {
					throw new EntityValidationException(filtered);
				}
			}
		}

		@Override
		public Optional<String> warning(Entity entity, Attribute<?> attribute) {
			if (!present.test(entity)) {
				return Optional.empty();
			}

			return validator.warning(entity, attribute);
		}

		@Override
		public boolean validated(Entity entity, Attribute<?> attribute, Operation operation) {
			return validator.validated(entity, attribute, operation);
		}

		@Override
		public boolean strict() {
			return validator.strict();
		}

		private boolean notExcluded(AttributeValidationException e) {
			if (!(e instanceof NullValueException)) {
				return true;
			}
			Attribute<?> attribute = e.attribute();
			if (attribute.equals(foreignKey)) {
				return false;
			}
			return foreignKey.references().stream()
							.map(ForeignKey.Reference::column)
							.noneMatch(column -> column.equals(attribute));
		}
	}

	private static final class DefaultEditorPersistence implements EditorPersistence {

		private static final Map<DomainType, EntityPersistence.Factory> FACTORIES = new ConcurrentHashMap<>();
		// Stands in for a domain without a factory, the map taking no nulls
		private static final EntityPersistence.Factory NO_FACTORY = new EntityPersistence.Factory() {

			@Override
			public EntityPersistence persistence(EntityType entityType) {
				return DEFAULT;
			}

			@Override
			public boolean supports(DomainType domainType) {
				return true;
			}
		};

		private final EntityPersistence defaultPersistence;

		private EntityPersistence instance;

		private DefaultEditorPersistence(EntityType entityType) {
			this.defaultPersistence = requireNonNull(factory(entityType.domainType()).persistence(entityType));
			this.instance = defaultPersistence;
		}

		@Override
		public EntityPersistence get() {
			return instance;
		}

		@Override
		public void set(@Nullable EntityPersistence persistence) {
			this.instance = persistence == null ? defaultPersistence : persistence;
		}

		private static EntityPersistence.Factory factory(DomainType domainType) {
			EntityPersistence.Factory factory = FACTORIES.get(domainType);
			if (factory == null) {
				// Not computeIfAbsent, a factory being free to create editors when instantiated
				factory = resolve(domainType);
				// Another thread may have resolved it meanwhile, its factory then shared
				EntityPersistence.Factory existing = FACTORIES.putIfAbsent(domainType, factory);
				if (existing != null) {
					factory = existing;
				}
			}

			return factory;
		}

		private static EntityPersistence.Factory resolve(DomainType domainType) {
			try {
				Optional<EntityPersistence.Factory> factory = stream(ServiceLoader.load(EntityPersistence.Factory.class).spliterator(), false)
								.filter(candidate -> candidate.supports(domainType))
								.findFirst();
				// Most domains have none, so not a warning, but a factory not found is otherwise silent
				LOG.debug("EntityPersistence.Factory for domain {}: {}", domainType, factory.map(Object::getClass).orElse(null));

				return factory.orElse(NO_FACTORY);
			}
			catch (ServiceConfigurationError e) {
				throw Exceptions.runtime(e, ServiceConfigurationError.class);
			}
		}
	}

	private static final class DefaultEditorValues implements EditorValues {

		private final Signal<Attribute<?>> changed = signal();

		@Override
		public Observer<Attribute<?>> changed() {
			return changed.observer();
		}
	}

	private final class DefaultSearchModels implements SearchModels {

		private final Map<ForeignKey, EntitySearchModel> searchModels = new HashMap<>();

		@Override
		public EntitySearchModel get(ForeignKey foreignKey) {
			entityDefinition().foreignKeys().definition(foreignKey);
			synchronized (searchModels) {
				// can't use computeIfAbsent() here, since that prevents recursive initialization of interdepending combo
				// box models, create() may for example call this function
				// see javadoc: must not attempt to update any other mappings of this map
				EntitySearchModel entitySearchModel = searchModels.get(foreignKey);
				if (entitySearchModel == null) {
					entitySearchModel = create(foreignKey);
					searchModels.put(foreignKey, entitySearchModel);
				}

				return entitySearchModel;
			}
		}

		@Override
		public EntitySearchModel create(ForeignKey foreignKey) {
			return componentModels.searchModel(foreignKey, connection);
		}
	}

	/**
	 * Provides default ComboBoxModel management.
	 * <p>Parameterized on the two combo box model families so toolkit layers can narrow the foreign key based
	 * models ({@code F}) and the map accessors without re-casting: a Swing subclass simply parameterizes this
	 * with its toolkit types and only the column based {@code get}/{@code create} need narrowing overrides (Java
	 * can't express "the {@code C} family at element type {@code T}" as a type parameter).
	 * @param <F> the foreign key based combo box model type
	 * @param <C> the column based combo box model type
	 */
	protected static class DefaultComboBoxModels<F extends EntityComboBoxModel, C extends FilterComboBoxModel<?>> implements ComboBoxModels {

		private final AbstractEntityEditor<?> editor;
		private final Map<ForeignKey, F> foreignKeyComboBoxModels = new HashMap<>();
		private final Map<Column<?>, C> columnComboBoxModels = new HashMap<>();
		//we keep references to these listeners, since they will only be referenced via a WeakReference elsewhere
		private final Collection<PersistenceListener<?>> persistenceListeners = new ArrayList<>();

		/**
		 * @param editor the editor
		 */
		protected DefaultComboBoxModels(AbstractEntityEditor<?> editor) {
			this.editor = requireNonNull(editor);
		}

		@Override
		public Map<ForeignKey, F> foreignKey() {
			synchronized (foreignKeyComboBoxModels) {
				return unmodifiableMap(foreignKeyComboBoxModels);
			}
		}

		@Override
		public Map<Column<?>, C> column() {
			synchronized (columnComboBoxModels) {
				return unmodifiableMap(columnComboBoxModels);
			}
		}

		@Override
		public final void initialize(Attribute<?>... attributes) {
			for (Attribute<?> attribute : requireNonNull(attributes)) {
				if (attribute instanceof ForeignKey) {
					get((ForeignKey) attribute).items().refresh();
				}
				else if (attribute instanceof Column<?>) {
					get((Column<?>) attribute).items().refresh();
				}
			}
		}

		@Override
		public F get(ForeignKey foreignKey) {
			editor.entityDefinition.foreignKeys().definition(foreignKey);
			synchronized (foreignKeyComboBoxModels) {
				// can't use computeIfAbsent() here, since that prevents recursive initialization of interdepending combo
				// box models, create() may for example call this function
				// see javadoc: must not attempt to update any other mappings of this map
				F comboBoxModel = foreignKeyComboBoxModels.get(foreignKey);
				if (comboBoxModel == null) {
					comboBoxModel = create(requireNonNull(foreignKey));
					foreignKeyComboBoxModels.put(foreignKey, comboBoxModel);
				}

				return comboBoxModel;
			}
		}

		@Override
		public <T> FilterComboBoxModel<T> get(Column<T> column) {
			editor.entityDefinition.columns().definition(column);
			synchronized (columnComboBoxModels) {
				// can't use computeIfAbsent() here, since that prevents recursive initialization of interdepending combo
				// box models, create() may for example call this function
				// see javadoc: must not attempt to update any other mappings of this map
				FilterComboBoxModel<T> comboBoxModel = (FilterComboBoxModel<T>) columnComboBoxModels.get(column);
				if (comboBoxModel == null) {
					comboBoxModel = create(requireNonNull(column));
					addPersistenceListener(comboBoxModel, column);
					columnComboBoxModels.put(column, (C) comboBoxModel);
				}

				return comboBoxModel;
			}
		}

		@Override
		public F create(ForeignKey foreignKey) {
			return (F) editor.componentModels.comboBoxModel(requireNonNull(foreignKey), editor.connection);
		}

		@Override
		public <T> FilterComboBoxModel<T> create(Column<T> column) {
			return editor.componentModels.comboBoxModel(requireNonNull(column), editor.connection);
		}

		private <T> void addPersistenceListener(FilterComboBoxModel<T> comboBoxModel, Column<T> column) {
			PersistenceListener<T> listener = new PersistenceListener<>(comboBoxModel, column);
			persistenceListeners.add(listener);
			PersistenceEvents events = persistenceEvents(column.entityType());
			events.inserted().addWeakListener(listener);
			events.deleted().addWeakListener(listener);
			events.updated().addWeakConsumer(listener);
		}

		private static final class PersistenceListener<T> implements Runnable, Consumer<Map<Entity, Entity>> {

			private final FilterComboBoxModel<T> comboBoxModel;
			private final Column<T> column;

			private PersistenceListener(FilterComboBoxModel<T> comboBoxModel, Column<T> column) {
				this.comboBoxModel = comboBoxModel;
				this.column = column;
			}

			@Override
			public void run() {
				comboBoxModel.items().refresh();
			}

			@Override
			public void accept(Map<Entity, Entity> updated) {
				if (updated.keySet().stream().anyMatch(entity -> entity.modified(column))) {
					comboBoxModel.items().refresh();
				}
			}
		}
	}

	private final class DefaultExists implements Exists {

		private final EditorState state = new EditorState();
		private final Value<Predicate<Entity>> predicate;

		private DefaultExists(EntityDefinition definition) {
			predicate = Value.builder()
							.nonNull(definition.exists())
							.listener(this::update)
							.build();
		}

		@Override
		public Value<Predicate<Entity>> predicate() {
			return predicate;
		}

		@Override
		public ObservableState not() {
			return state.not();
		}

		@Override
		public boolean is() {
			return state.is();
		}

		@Override
		public Observer<Boolean> observer() {
			return state.observer();
		}

		private void update() {
			update(entity.get());
			state.notifyChange();
		}

		private void update(Entity instance) {
			state.update(predicate.getOrThrow().test(instance));
		}
	}

	private final class DefaultModified implements Modified {

		private final EditorState modified = new EditorState();
		private final ValueSet<Attribute<?>> attributes = valueSet();
		private final Runnable additionalListener = this::refresh;
		private final ValueSet<ObservableState> additional = ValueSet.<ObservableState>builder()
						.changeConsumer(this::additionalChanged)
						.build();

		@Override
		public ObservableValueSet<Attribute<?>> attributes() {
			return attributes.observable();
		}

		@Override
		public ValueSet<ObservableState> additional() {
			return additional;
		}

		@Override
		public ObservableState not() {
			return modified.not();
		}

		@Override
		public boolean is() {
			return modified.is();
		}

		@Override
		public Observer<Boolean> observer() {
			return modified.observer();
		}

		private void update() {
			//what persists with the master is a part of the additional states
			detail.editors.values().forEach(DetailEditor::updateUpdatable);
			modified.update(entity.exists.is() && (entity.instance.modified() || additional.get().stream()
							.anyMatch(ObservableState::is)));
		}

		private void notifyChange() {
			detail.editors.values().forEach(detailEditor -> detailEditor.updatable.notifyChange());
			//attributes before modified, a modified() listener describing what changed must see the current attributes
			attributes.set(modifiedAttributes());
			modified.notifyChange();
		}

		private void refresh() {
			update();
			notifyChange();
		}

		private Set<Attribute<?>> modifiedAttributes() {
			//editorValues, not the entity definition, only attributes with an EditorValue are reportable
			Set<Attribute<?>> modifiedAttributes = new HashSet<>(editorValues.keySet().stream()
							.filter(entity.instance::modified)
							.filter(this::modifiesEntity)
							.collect(toSet()));
			//the instance also reports the columns underlying a modified foreign key, the foreign key standing for them
			modifiedAttributes.stream()
							.filter(ForeignKey.class::isInstance)
							.flatMap(foreignKey -> ((ForeignKey) foreignKey).references().stream())
							.map(ForeignKey.Reference::column)
							.collect(toList())
							.forEach(modifiedAttributes::remove);
			if (!entity.detailsPending) {
				//not those of a previous master's details
				detail.editors.values().stream()
								.map(editor -> editor.editor.entity().modified().attributes().get())
								.forEach(modifiedAttributes::addAll);
			}

			return modifiedAttributes;
		}

		/**
		 * @return false for a property which does not make the entity modified
		 */
		private boolean modifiesEntity(Attribute<?> attribute) {
			AttributeDefinition<?> definition = entityDefinition.attributes().definition(attribute);

			return !(definition instanceof PropertyDefinition) || ((PropertyDefinition<?>) definition).modifies();
		}

		private void additionalChanged(Change<Set<ObservableState>> change) {
			change.previous().forEach(state -> state.removeListener(additionalListener));
			change.current().forEach(state -> state.addListener(additionalListener));
			refresh();
		}
	}

	private final class DefaultPresent implements Present {

		private final Value<Predicate<Entity>> predicate = Value.builder()
						.nonNull((Predicate<Entity>) entity -> true)
						.listener(this::update)
						.build();

		private final EditorState state = new EditorState();

		@Override
		public Value<Predicate<Entity>> predicate() {
			return predicate;
		}

		@Override
		public boolean is() {
			return state.is();
		}

		@Override
		public ObservableState not() {
			return state.not();
		}

		@Override
		public Observer<Boolean> observer() {
			return state.observer();
		}

		private void update() {
			update(entity.get());
			state.notifyChange();
		}

		private void update(Entity entity) {
			state.update(predicate.get().test(entity));
		}
	}

	private final class DefaultEditorValue<T> extends AbstractValue<T> implements EditorValue<T> {

		private final Attribute<T> attribute;
		private final Value<Supplier<@Nullable T>> defaultValue;
		private final Map<Attribute<?>, Propagator<?>> propagators = new LinkedHashMap<>();

		private boolean propagating;
		private boolean deriving;

		private DefaultEditorValue(Attribute<T> attribute) {
			super(nullValue(entityDefinition.attributes().definition(attribute)));
			this.attribute = attribute;
			this.defaultValue = Value.nonNull(new DefaultValue(entityDefinition.attributes().definition(attribute)));
			addValidator(new HeldValidator());
		}

		@Override
		public Attribute<T> attribute() {
			return attribute;
		}

		@Override
		public @Nullable T original() {
			return entity.instance.original(attribute);
		}

		@Override
		public void revert() {
			if (modified().is()) {
				super.set(original());
			}
		}

		@Override
		public void validate() {
			revalidate();
		}

		@Override
		public State populate() {
			return populateValues.computeIfAbsent(attribute, k -> State.builder()
							.validator(new PopulateValidator(attribute))
							.listener(AbstractEntityEditor.this::updatePopulatedColumns)
							.build());
		}

		@Override
		public State persist() {
			return persistValues.computeIfAbsent(attribute, k -> state());
		}

		@Override
		public ObservableState valid() {
			return attributeValid.computeIfAbsent(attribute,
							k -> new EditorState(!invalidAttributes.containsKey(attribute)));
		}

		@Override
		public ObservableState present() {
			return attributePresent.computeIfAbsent(attribute,
							k -> new EditorState(entity.instance.present(attribute)));
		}

		@Override
		public Observable<String> error() {
			return errors.computeIfAbsent(attribute,
							k -> Value.nullable(invalidAttributes.get(attribute))).observable();
		}

		@Override
		public ObservableState warned() {
			// Derived from the warning itself rather than held alongside it, so the two can not disagree and only one
			// of them has to be refreshed.
			return attributeWarned.computeIfAbsent(attribute, k -> {
				Value<String> warning = warningValue();
				State warned = state(warning.get() != null);
				warning.addConsumer(message -> warned.set(message != null));

				return warned;
			}).observable();
		}

		@Override
		public Observable<String> warning() {
			return warningValue().observable();
		}

		private Value<String> warningValue() {
			return warnings.computeIfAbsent(attribute,
							k -> Value.nullable(AbstractEntityEditor.this.warning(entity.get(), attribute)));
		}

		@Override
		public ObservableState modified() {
			return attributeModified.computeIfAbsent(attribute,
							k -> new EditorState(entity.instance.modified(attribute)));
		}

		@Override
		public Observer<T> edited() {
			return ((Signal<T>) editSignals.computeIfAbsent(attribute, k -> signal())).observer();
		}

		@Override
		public State editable() {
			return attributeEditable.computeIfAbsent(attribute,
							k -> state(true));
		}

		@Override
		public Value<Supplier<@Nullable T>> defaultValue() {
			return defaultValue;
		}

		@Override
		public <V> void propagate(Attribute<V> attribute, Function<? super @Nullable T, ? extends @Nullable V> deriver) {
			propagate(attribute, value -> true, deriver);
		}

		@Override
		public <V> void propagate(Attribute<V> attribute, Predicate<? super @Nullable T> condition,
															Function<? super @Nullable T, ? extends @Nullable V> deriver) {
			entityDefinition.attributes().definition(attribute);
			propagators.put(attribute, new Propagator<>(attribute, requireNonNull(condition), requireNonNull(deriver)));
		}

		@Override
		public void set(Entity entity, @Nullable T value) {
			set(requireNonNull(entity), value, new HashSet<>());
		}

		/**
		 * Propagates as {@link #setValue(Object)} and {@link #propagate(boolean, Collection, Set)} do, the values which
		 * changed along with this one included, an unchanged value not propagating and an attribute already propagating
		 * further up the cascade given its value, going no further.
		 */
		private void set(Entity entity, @Nullable T value, Set<Attribute<?>> propagating) {
			Map<Attribute<?>, Object> dependingValues = dependingValues(entity);
			Set<Attribute<?>> dependingModified = modifiedAttributes(entity, dependingValues.keySet());
			boolean modified = entity.modified(attribute);
			if (change(entity, value) && propagating.add(attribute)) {
				List<Attribute<?>> changed = changedAttributes(entity, dependingValues);
				propagate(entity, modified, propagating);
				changed.forEach(depending -> propagate(entity, depending, dependingModified.contains(depending), propagating));
				propagating.remove(attribute);
			}
		}

		/**
		 * Applies the propagators to the given entity, as if this value had just been set in it, along with the values
		 * depending on it which are not null.
		 * @param entity the entity
		 */
		private void propagate(Entity entity) {
			Set<Attribute<?>> propagating = new HashSet<>();
			propagating.add(attribute);
			propagate(entity, false, propagating);
			dependingValues(entity).forEach((depending, value) -> {
				if (value != null) {
					propagate(entity, depending, false, propagating);
				}
			});
		}

		/**
		 * Applies this value's propagators to the given entity.
		 */
		private void propagate(Entity entity, boolean modified, Set<Attribute<?>> propagating) {
			propagators.values().forEach(propagator -> propagator.propagate(entity, modified, propagating));
		}

		/**
		 * Applies the propagators of a value which changed along with this one to the given entity, unless it is already
		 * propagating further up the cascade.
		 */
		private void propagate(Entity entity, Attribute<?> depending, boolean modified, Set<Attribute<?>> propagating) {
			DefaultEditorValue<?> dependingValue = (DefaultEditorValue<?>) editorValues.get(depending);
			if (dependingValue != null && propagating.add(depending)) {
				dependingValue.propagate(entity, modified, propagating);
				propagating.remove(depending);
			}
		}

		@Override
		protected @Nullable T getValue() {
			return entity.instance.get(attribute);
		}

		@Override
		protected void setValue(@Nullable T value) {
			if (entity.notifying) {
				//setting an entity never modifies it, see DefaultEditorEntity.setEntity()
				return;
			}
			if (!deriving && !editable().is()) {
				throw new IllegalStateException("Attribute is not editable");
			}
			Map<Attribute<?>, Object> dependingValues = dependingValues(entity.instance);
			Set<Attribute<?>> dependingModified = modifiedAttributes(entity.instance, dependingValues.keySet());
			boolean modified = entity.instance.modified(attribute);
			if (change(entity.instance, value)) {
				List<Attribute<?>> changed = changedAttributes(entity.instance, dependingValues);
				//the value the entity ends up with, which it may adjust, a trimmed string for example
				notifyValues(attribute, entity.instance.get(attribute), dependingValues, true);
				//an unchanged value is not propagated, which settles a cycle that converges
				//one that does not is stopped by propagate() itself
				propagate(modified, changed, dependingModified);
			}
		}

		/**
		 * Sets the value in the given entity.
		 * <p>A foreign key may change without its value changing, since its value is null when the referenced
		 * entity isn't loaded, even though it references one. So what it references is compared as well.
		 * <p>An entity takes the first value of an attribute it does not hold for its initial value, recording no
		 * original. A new entity has no value which is not in it, a column whose default the database provides being
		 * left out of it for example, so it is given null first, the value then being a change from null: modified, its
		 * original null, and reverted to null. A foreign key holding a key but not its entity references something, and
		 * is left as it is.
		 * <p>An existing entity does not take a value it does not hold, see {@link #validateHeld(Entity, Object)}.
		 * @param entity the entity
		 * @param value the value
		 * @return true if the given value changed the entity
		 * @throws IllegalArgumentException in case the entity exists and does not hold the value being changed
		 */
		private boolean change(Entity entity, @Nullable T value) {
			if (exists(entity)) {
				validateHeld(entity, value);
				if (!held(entity)) {
					return false;
				}
			}
			else if (!entity.contains(attribute) && referencedKey(entity) == null) {
				entity.set(attribute, null);
			}
			Entity.Key previousKey = referencedKey(entity);
			T previousValue = entity.set(attribute, value);

			return !Objects.deepEquals(entity.get(attribute), previousValue) || !Objects.equals(referencedKey(entity), previousKey);
		}

		/**
		 * An existing entity has a value it does not hold, not known here, which the one given would be taken for, and so
		 * never saved, or reported as modified by someone else. No value is let through, changing nothing, being what a
		 * component showing none passes on.
		 * @throws IllegalArgumentException in case the given entity exists and does not hold this value
		 */
		private void validateHeld(Entity entity, @Nullable T value) {
			if (value != null && !value.equals(nullValue(entityDefinition.attributes().definition(attribute)))
							&& exists(entity) && !held(entity)) {
				throw new IllegalArgumentException("Unable to edit " + attribute +
								", the entity being edited does not contain it, see EditorValue.populate()");
			}
		}

		/**
		 * A foreign key is held when its columns are, the entity it references being loaded or not, and an attribute
		 * which is neither a column nor a foreign key always, there being nothing in the database to load.
		 * @return true if the given entity holds this value, or it is on its way, see {@link #populate()}
		 */
		private boolean held(Entity entity) {
			if (attribute instanceof ForeignKey) {
				return ((ForeignKey) attribute).references().stream()
								.allMatch(reference -> held(entity, reference.column()));
			}

			return !(attribute instanceof Column) || held(entity, (Column<?>) attribute);
		}

		private boolean held(Entity entity, Column<?> column) {
			DefaultEditorEntity editorEntity = AbstractEntityEditor.this.entity;

			return entity.contains(column) ||
							(entity == editorEntity.instance && editorEntity.populating && populatedColumns.contains(column));
		}

		/**
		 * @return true if the given entity exists, according to this editor for the one it holds
		 */
		private boolean exists(Entity entity) {
			return entity == AbstractEntityEditor.this.entity.instance ? AbstractEntityEditor.this.entity.exists.is() : entity.exists();
		}

		private Entity.@Nullable Key referencedKey(Entity entity) {
			return attribute instanceof ForeignKey ? entity.key((ForeignKey) attribute) : null;
		}

		/**
		 * Replaces the value without regard for editability or value equality, notifying it and the values depending on
		 * it as changed, not edited.
		 * <p>Used when a referenced entity has been updated or deleted elsewhere. On update the replacement is equal
		 * to the current value according to {@link Entity#equals(Object)} (same primary key), so {@link #setValue(Object)}
		 * would discard the notification and leave the UI showing the stale entity.
		 * <p>Neither fires {@link #edited()} nor applies propagators, this entity not having been edited. A value
		 * derived from the previous one, or entered over it, stands.
		 * @param value the replacement value
		 */
		private void replace(@Nullable T value) {
			Map<Attribute<?>, Object> dependingValues = dependingValues(entity.instance);
			entity.instance.set(attribute, value);
			notifyValues(attribute, value, dependingValues, false);
		}

		/**
		 * Restores the original value if modified, as part of reverting the entity as a whole, not an edit. Applying the
		 * propagators here, or notifying the {@link #edited()} consumers, which may set values as propagators do, would
		 * derive anew a value already restored, depending on the order of the attributes.
		 */
		private void restore() {
			if (modified().is()) {
				replace(original());
			}
		}

		private void propagate(boolean modified) {
			propagate(modified, emptyList(), emptySet());
		}

		/**
		 * Applies this value's propagators, and those of the values which changed along with it, transitively,
		 * guarding against a cycle that never reaches a fixpoint.
		 * <p>Re-entering an attribute already propagating further up the cascade returns without propagating
		 * again. The derived value it was just given stands - it is a real value, derived by a real propagator -
		 * it simply goes no further. A pair deriving from each other therefore settles after one lap rather than
		 * recursing until the stack gives out. The values which changed along with this one propagate within its
		 * cascade, so one coming back round to it goes no further either.
		 * @param modified true if this value was modified before the change being propagated
		 * @param changed the values which changed along with this one
		 * @param changedModified those of them which were modified before the change
		 */
		private void propagate(boolean modified, Collection<Attribute<?>> changed, Set<Attribute<?>> changedModified) {
			if (propagating) {
				return;
			}
			propagating = true;
			try {
				propagators.values().forEach(propagator -> propagator.propagate(modified));
				changed.forEach(depending -> {
					DefaultEditorValue<?> dependingValue = (DefaultEditorValue<?>) editorValues.get(depending);
					if (dependingValue != null) {
						dependingValue.propagate(changedModified.contains(depending));
					}
				});
			}
			finally {
				propagating = false;
			}
		}

		/**
		 * Sets a value derived by a propagator. Editability concerns what the user can edit, and a value
		 * which isn't editable is often just that, derived, so it doesn't apply here. Throwing would also
		 * leave the edit half applied, the source value already set and notified, which happens only for
		 * a value the entity does not hold, see {@link #change(Entity, Object)}, there being no way to save it.
		 * @param value the derived value
		 */
		private void derive(@Nullable T value) {
			deriving = true;
			try {
				set(value);
			}
			finally {
				deriving = false;
			}
		}

		/**
		 * Notifies the value and those of the depending values which changed, firing their {@link #edited()} signals
		 * in case of an edit.
		 * @param attribute the attribute which changed
		 * @param value its value
		 * @param dependingValues the depending values, as they were before the change
		 * @param edited true in case of an edit
		 */
		private <T> void notifyValues(Attribute<T> attribute, @Nullable T value, Map<Attribute<?>, Object> dependingValues, boolean edited) {
			updateStates();
			notifyValue(attribute, value, edited);
			dependingValues.forEach((dependingAttribute, previousValue) -> {
				Object currentValue = entity.instance.get(dependingAttribute);
				if (!Objects.deepEquals(previousValue, currentValue)) {
					notifyValue((Attribute<Object>) dependingAttribute, currentValue, edited);
				}
			});
		}

		private <T> void notifyValue(Attribute<T> attribute, @Nullable T value, boolean edited) {
			notifyValueChange(attribute);
			if (edited) {
				Signal<T> editSignal = (Signal<T>) editSignals.get(attribute);
				if (editSignal != null) {
					editSignal.accept(value);
				}
			}
		}

		/**
		 * The values which change along with this one, transitively, with their present values in the given entity:
		 * those derived from it, a column's foreign keys and a foreign key's columns, and those depending on these in
		 * turn, this one excluded. A whole entity being set gets its changed values from the entity, see
		 * {@link DefaultEditorEntity#setEntity(Entity)}, a single edit from here.
		 * @param entity the entity holding the values
		 * @return the depending values, in the order found
		 */
		private Map<Attribute<?>, Object> dependingValues(Entity entity) {
			Map<Attribute<?>, @Nullable Object> dependingValues = new LinkedHashMap<>();
			Deque<Attribute<?>> pending = new ArrayDeque<>(singleton(attribute));
			while (!pending.isEmpty()) {
				for (Attribute<?> depending : depending(pending.remove())) {
					if (!depending.equals(attribute) && !dependingValues.containsKey(depending)) {
						dependingValues.put(depending, entity.get(depending));
						pending.add(depending);
					}
				}
			}

			return dependingValues;
		}

		/**
		 * @return those of the given attributes which are modified in the given entity
		 */
		private Set<Attribute<?>> modifiedAttributes(Entity entity, Collection<Attribute<?>> attributes) {
			return attributes.stream()
							.filter(entity::modified)
							.collect(toSet());
		}

		/**
		 * @return the attributes whose values in the given entity differ from the given previous ones
		 */
		private List<Attribute<?>> changedAttributes(Entity entity, Map<Attribute<?>, Object> previousValues) {
			return previousValues.entrySet().stream()
							.filter(entry -> !Objects.deepEquals(entry.getValue(), entity.get(entry.getKey())))
							.map(Map.Entry::getKey)
							.collect(toList());
		}

		/**
		 * @param attribute the attribute
		 * @return the attributes depending directly on the given one, derived from it, a column's foreign keys and a
		 * foreign key's columns
		 */
		private List<Attribute<?>> depending(Attribute<?> attribute) {
			List<Attribute<?>> depending = new ArrayList<>(entityDefinition.attributes().derivedFrom(attribute));
			if (attribute instanceof Column) {
				entityDefinition.foreignKeys().definitions((Column<?>) attribute).forEach(foreignKeyDefinition ->
								depending.add(foreignKeyDefinition.attribute()));
			}
			else if (attribute instanceof ForeignKey) {
				((ForeignKey) attribute).references().forEach(reference -> depending.add(reference.column()));
			}

			return depending;
		}

		/**
		 * A validator, for the edit to be refused before it is made in a component linked to this value, which would
		 * otherwise keep showing it, for the next entity as well.
		 */
		private final class HeldValidator implements Validator<T> {

			@Override
			public void validate(@Nullable T value) {
				if (!entity.notifying) {
					//an edit made while an entity is being set is ignored, see setValue()
					validateHeld(entity.instance, value);
				}
			}
		}

		private final class DefaultValue implements Supplier<T> {

			private final AttributeDefinition<T> definition;

			private DefaultValue(AttributeDefinition<T> definition) {
				this.definition = definition;
			}

			@Override
			public @Nullable T get() {
				if (definition instanceof ValueAttributeDefinition) {
					return ((ValueAttributeDefinition<T>) definition).defaultValue();
				}

				return null;
			}
		}

		private final class Propagator<V> {

			private final Attribute<V> target;
			private final Predicate<? super @Nullable T> condition;
			private final Function<? super @Nullable T, ? extends @Nullable V> deriver;

			private Propagator(Attribute<V> target, Predicate<? super @Nullable T> condition,
												 Function<? super @Nullable T, ? extends @Nullable V> deriver) {
				this.target = target;
				this.condition = condition;
				this.deriver = deriver;
			}

			private void propagate(boolean modified) {
				T value = entity.instance.get(attribute);
				if (condition.test(value)) {
					editorValue(target).derive(value(entity.instance, value, modified));
				}
			}

			private void propagate(Entity entity, boolean modified, Set<Attribute<?>> propagating) {
				T value = entity.get(attribute);
				if (condition.test(value)) {
					editorValue(target).set(entity, value(entity, value, modified), propagating);
				}
			}

			/**
			 * A value set back to its original gives the target its original back, rather than a derived one,
			 * which may differ from what the entity held, so an edit undone leaves the entity as it was.
			 * The entity records no original for a value it didn't hold, so being unmodified only means
			 * being back at the original if the value was modified before the change.
			 */
			private @Nullable V value(Entity entity, @Nullable T value, boolean modified) {
				if (modified && !entity.modified(attribute)) {
					return entity.original(target);
				}

				return deriver.apply(value);
			}
		}

		private void valueChanged() {
			notifyObserver();
		}
	}

	private static <T> @Nullable T nullValue(AttributeDefinition<T> attributeDefinition) {
		if (attributeDefinition instanceof ValueAttributeDefinition<?>) {
			ValueAttributeDefinition<T> valueAttributeDefinition = (ValueAttributeDefinition<T>) attributeDefinition;
			if (valueAttributeDefinition.attribute().type().isBoolean() && !valueAttributeDefinition.nullable()) {
				return (T) Boolean.FALSE;
			}
		}

		return null;
	}

	private final class DefaultPersistEvents implements PersistEvents {

		private final DefaultBeforePersist before = new DefaultBeforePersist();
		private final DefaultAfterPersist after = new DefaultAfterPersist();
		private final Signal<Collection<Entity>> persisted = signal();

		@Override
		public BeforePersist before() {
			return before;
		}

		@Override
		public AfterPersist after() {
			return after;
		}

		@Override
		public Observer<Collection<Entity>> persisted() {
			return persisted.observer();
		}

		private void beforeInsert(Entity entity) {
			beforeInsert(singleton(entity));
		}

		private void beforeInsert(Collection<Entity> entities) {
			before.insert.accept(entities);
		}

		private void afterInsert(Entity entity) {
			afterInsert(singleton(entity));
		}

		private void afterInsert(Collection<Entity> inserted) {
			after.insert.accept(inserted);
			persisted.accept(inserted);
			if (settings.publishPersistenceEvents.is()) {
				notifyInserted(inserted);
			}
		}

		private void beforeUpdate(Entity entity) {
			beforeUpdate(singleton(entity));
		}

		private void beforeUpdate(Collection<Entity> entities) {
			before.update.accept(entities);
		}

		private void afterUpdate(Entity before, Entity after) {
			afterUpdate(singletonMap(before, after));
		}

		private void afterUpdate(Map<Entity, Entity> updated) {
			after.update.accept(updated);
			persisted.accept(updated.values());
			if (settings.publishPersistenceEvents.is()) {
				notifyUpdated(updated);
			}
		}

		private void beforeDelete(Entity entity) {
			beforeDelete(singleton(entity));
		}

		private void beforeDelete(Collection<Entity> entities) {
			before.delete.accept(entities);
		}

		private void afterDelete(Entity deleted) {
			afterDelete(singleton(deleted));
		}

		private void afterDelete(Collection<Entity> deleted) {
			after.delete.accept(deleted);
			persisted.accept(deleted);
			if (settings.publishPersistenceEvents.is()) {
				notifyDeleted(deleted);
			}
		}

		private void notifyInserted(Collection<Entity> inserted) {
			groupByType(inserted.stream()
							.map(this::published)
							.collect(toList())).forEach((entityType, entities) ->
							persistenceEvents(entityType).inserted().accept(entities));
		}

		private void notifyUpdated(Map<Entity, Entity> updated) {
			updated.entrySet().stream()
							.collect(groupingBy(entry -> entry.getKey().type(), LinkedHashMap::new,
											toMap(Map.Entry::getKey, entry -> published(entry.getValue()))))
							.forEach((entityType, entities) ->
											persistenceEvents(entityType).updated().accept(entities));
		}

		/**
		 * The entity as published to {@link PersistenceEvents}: without the values this editor populates which are
		 * not selected by default, so that such a value, a large one typically, does not travel into whatever holds the
		 * entity as a foreign key reference, which is selected without it. This editor's own events carry the entity
		 * as it is.
		 * @param entity the entity persisted
		 * @return the entity to publish, the given one unless it holds such a value
		 * @see EditorValue#populate()
		 */
		private Entity published(Entity entity) {
			Set<Column<?>> populated = populatedColumns;
			if (populated.isEmpty() || !entity.type().equals(entityDefinition.type())) {
				return entity;
			}
			List<Column<?>> held = populated.stream()
							.filter(column -> !entityDefinition.columns().definition(column).selected() && entity.contains(column))
							.collect(toList());
			if (held.isEmpty()) {
				return entity;
			}
			Entity published = entity.copy().mutable();
			held.forEach(published::remove);

			return entity.mutable() ? published : published.immutable();
		}

		private static void notifyDeleted(Collection<Entity> deleted) {
			groupByType(deleted).forEach((entityType, entities) ->
							persistenceEvents(entityType).deleted().accept(entities));
		}

		private static final class DefaultBeforePersist implements BeforePersist {

			private final Signal<Collection<Entity>> insert = signal();
			private final Signal<Collection<Entity>> update = signal();
			private final Signal<Collection<Entity>> delete = signal();

			@Override
			public Observer<Collection<Entity>> insert() {
				return insert.observer();
			}

			@Override
			public Observer<Collection<Entity>> update() {
				return update.observer();
			}

			@Override
			public Observer<Collection<Entity>> delete() {
				return delete.observer();
			}
		}

		private static final class DefaultAfterPersist implements AfterPersist {

			private final Signal<Collection<Entity>> insert = signal();
			private final Signal<Map<Entity, Entity>> update = signal();
			private final Signal<Collection<Entity>> delete = signal();

			@Override
			public Observer<Collection<Entity>> insert() {
				return insert.observer();
			}

			@Override
			public Observer<Map<Entity, Entity>> update() {
				return update.observer();
			}

			@Override
			public Observer<Collection<Entity>> delete() {
				return delete.observer();
			}
		}
	}

	private static final class DefaultSettings implements Settings {

		private final EntityType entityType;
		private final State readOnly;
		private final State insertEnabled = state(true);
		private final State updateEnabled = state(true);
		private final State updateMultipleEnabled = state(true);
		private final State deleteEnabled = state(true);
		private final State publishPersistenceEvents = state(PUBLISH_PERSISTENCE_EVENTS.getOrThrow());

		private DefaultSettings(EntityDefinition definition) {
			this.entityType = definition.type();
			this.readOnly = state(definition.readOnly());
		}

		@Override
		public State readOnly() {
			return readOnly;
		}

		@Override
		public State insertEnabled() {
			return insertEnabled;
		}

		@Override
		public State updateEnabled() {
			return updateEnabled;
		}

		@Override
		public State updateMultipleEnabled() {
			return updateMultipleEnabled;
		}

		@Override
		public State deleteEnabled() {
			return deleteEnabled;
		}

		@Override
		public State publishPersistenceEvents() {
			return publishPersistenceEvents;
		}

		/**
		 * The entity type is in each message because a master editor's persist runs these guards on every
		 * present detail editor too, so the exception can come from an editor the caller never touched.
		 */
		private void verifyInsertEnabled() {
			verifyNotReadOnly();
			if (!insertEnabled.is()) {
				throw new IllegalStateException("Inserting is not enabled for " + entityType);
			}
		}

		private void verifyUpdateEnabled(int entityCount) {
			verifyNotReadOnly();
			if (!updateEnabled.is()) {
				throw new IllegalStateException("Updating is not enabled for " + entityType);
			}
			if (entityCount > 1 && !updateMultipleEnabled.is()) {
				throw new IllegalStateException("Updating multiple entities is not enabled for " + entityType);
			}
		}

		private void verifyDeleteEnabled() {
			verifyNotReadOnly();
			if (!deleteEnabled.is()) {
				throw new IllegalStateException("Deleting is not enabled for " + entityType);
			}
		}

		private void verifyNotReadOnly() {
			if (readOnly.is()) {
				throw new IllegalStateException("The " + entityType + " editor is read-only");
			}
		}
	}
}
