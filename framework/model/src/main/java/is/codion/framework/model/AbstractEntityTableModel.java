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

import is.codion.common.model.CancelException;
import is.codion.common.model.component.table.FilterTableModel;
import is.codion.common.model.component.table.FilterTableSort;
import is.codion.common.model.condition.ConditionModel;
import is.codion.common.model.condition.TableConditions;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.exceptions.Exceptions;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.AttributeDefinition;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ValueAttributeDefinition;
import is.codion.framework.model.DefaultEntityQueryModel.Query;
import is.codion.framework.model.EntityEditor.EditorEntity;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.prefs.Preferences;

import static java.util.Collections.*;
import static java.util.Objects.requireNonNull;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;

/**
 * An abstract {@link EntityTableModel} implementation.
 * @param <E> the {@link EntityEditModel} type
 * @param <R> the {@link EntityEditor} type
 */
public abstract class AbstractEntityTableModel<E extends EntityEditModel<R>, R extends EntityEditor<R>> implements EntityTableModel<E, R> {

	private static final Logger LOG = LoggerFactory.getLogger(AbstractEntityTableModel.class);

	private final FilterTableModel<Entity, Attribute<?>> filterModel;
	private final E editModel;
	private final DefaultEntityQueryModel queryModel;
	private final State removeDeleted = State.state(true);
	private final State orderQuery = State.state(ORDER_QUERY.getOrThrow());
	private final Value<OnInsert> onInsert = Value.nonNull(ON_INSERT.getOrThrow());

	//we keep a reference to this listener, since it will only be referenced via a WeakReference elsewhere
	private final Consumer<Map<Entity, Entity>> updateListener = new UpdateListener();

	// The query last prepared, the one a result delivered is of, a refresh superseded having its result discarded
	private @Nullable Query query;
	private boolean missingKeyWarned = false;
	// The entities selected, as last notified, which is after the editor has been given the selected one
	private List<Entity> selected = emptyList();
	private boolean restoringSelection = false;

	/**
	 * Instantiates a table model whose items are not provided by its query model, the query model having no conditions.
	 * @param editModel the edit model
	 * @param filterModel the filter model
	 */
	protected AbstractEntityTableModel(E editModel, FilterTableModel<Entity, Attribute<?>> filterModel) {
		this.editModel = requireNonNull(editModel);
		this.queryModel = queryModel(editModel, conditions -> excludeAll(conditions, editModel.entityDefinition()));
		this.filterModel = requireNonNull(filterModel);
		bindEvents();
	}

	/**
	 * Instantiates a table model whose items are provided by its query model, see {@link #query()}.
	 * @param editModel the edit model
	 * @param filterModel the filter model builder, its items and filters provided by this table model
	 * @param config the table model configuration
	 */
	protected AbstractEntityTableModel(E editModel, FilterTableModel.Builder<Entity, Attribute<?>, ?> filterModel,
																		 Consumer<Config> config) {
		this.editModel = requireNonNull(editModel);
		DefaultConfig configuration = new DefaultConfig(config);
		this.queryModel = queryModel(editModel, configuration.conditions);
		this.filterModel = requireNonNull(filterModel)
						.source(this::prepare)
						.filters(configuration.filters)
						.build();
		bindEvents();
	}

	@Override
	public final Entities entities() {
		return editModel.connection().entities();
	}

	@Override
	public final EntityDefinition entityDefinition() {
		return editModel.entityDefinition();
	}

	@Override
	public final String toString() {
		return getClass().getSimpleName() + ": " + editModel.entityType();
	}

	@Override
	public final Value<OnInsert> onInsert() {
		return onInsert;
	}

	@Override
	public final State removeDeleted() {
		return removeDeleted;
	}

	@Override
	public final EntityType entityType() {
		return editModel.entityType();
	}

	@Override
	public final E editModel() {
		return editModel;
	}

	@Override
	public final R editor() {
		return editModel.editor();
	}

	@Override
	public final EntityConnection connection() {
		return editModel.connection();
	}

	@Override
	public final State orderQuery() {
		return orderQuery;
	}

	@Override
	public final EntityQueryModel query() {
		return queryModel;
	}

	@Override
	public void store(Preferences preferences) {
		EntityTableModelPreferences.store(preferences, this);
		editModel.store(preferences.node(AbstractEntityModel.EDIT));
	}

	@Override
	public void restore(Preferences preferences) {
		EntityTableModelPreferences.restore(preferences, this);
		editModel.restore(preferences.node(AbstractEntityModel.EDIT));
	}

	@Override
	public final void replace(Collection<Entity> entities) {
		items().replace(requireNonNull(entities).stream()
						.collect(toMap(identity(), identity())));
		refreshEditor(entities);
		restartRefresh();
	}

	@Override
	public final void select(Collection<Entity.Key> keys) {
		selection().items().set(new SelectByKeyPredicate(requireNonNull(keys)));
	}

	@Override
	public final Items<Entity> items() {
		return filterModel.items();
	}

	@Override
	public final ColumnValues<Attribute<?>> values() {
		return filterModel.values();
	}

	@Override
	public final TableColumns<Entity, Attribute<?>> columns() {
		return filterModel.columns();
	}

	@Override
	public final TableConditions<Attribute<?>> filters() {
		return filterModel.filters();
	}

	@Override
	public final FilterTableSort<Entity, Attribute<?>> sort() {
		return filterModel.sort();
	}

	@Override
	public final Export<Attribute<?>> export() {
		return filterModel.export();
	}

	/**
	 * @return the underlying model
	 */
	protected FilterTableModel<Entity, Attribute<?>> filterModel() {
		return filterModel;
	}

	/**
	 * @param entityDefinition the entity definition
	 * @return {@link TableColumns} based on the visible attributes of the given entity definition
	 */
	protected static TableColumns<Entity, Attribute<?>> tableColumns(EntityDefinition entityDefinition) {
		return new EntityTableColumns(entityDefinition);
	}

	/**
	 * @param entityType the entity type
	 * @return a {@link Predicate} validating that items are of the given entity type
	 */
	protected static Predicate<Entity> itemValidator(EntityType entityType) {
		return new EntityTypeValidator(entityType);
	}

	/**
	 * Notifies all listeners that the given rows have changed
	 * @param fromIndex the from index
	 * @param toIndex the to index
	 */
	protected abstract void onRowsUpdated(int fromIndex, int toIndex);

	/**
	 * Called when entities of the type referenced by the given foreign key are updated.
	 * <p>The foreign key values are replaced in place on the affected rows, which are then repainted.
	 * Note that the rows are neither re-sorted nor re-filtered, so a table sorted or filtered by the
	 * given foreign key retains its order and membership until the next sort or refresh.
	 * @param foreignKey the foreign key
	 * @param entities the updated entities, mapped to their original primary key
	 */
	private void updated(ForeignKey foreignKey, Map<Entity.Key, Entity> entities) {
		for (Entity entity : items().excluded().get()) {
			for (Map.Entry<Entity.Key, Entity> entry : entities.entrySet()) {
				replace(foreignKey, entity, entry.getKey(), entry.getValue());
			}
		}
		List<Entity> includedItems = items().included().get();
		for (int i = 0; i < includedItems.size(); i++) {
			Entity entity = includedItems.get(i);
			for (Map.Entry<Entity.Key, Entity> entry : entities.entrySet()) {
				if (replace(foreignKey, entity, entry.getKey(), entry.getValue())) {
					onRowsUpdated(i, i);
				}
			}
		}
		restartRefresh();
	}

	/**
	 * @return a {@link OrderBy} instance based on the sort order according to the {@link #sort()} model, an empty {@link Optional} if unsorted
	 */
	private Optional<OrderBy> orderBy() {
		List<FilterTableSort.ColumnSortOrder<Attribute<?>>> columnSortOrder = sort().columns().get().stream()
						.filter(sortOrder -> sortOrder.identifier() instanceof Column)
						.collect(toList());
		if (columnSortOrder.isEmpty()) {
			return Optional.empty();
		}
		OrderBy.Builder builder = OrderBy.builder();
		columnSortOrder.forEach(sortOrder -> {
			switch (sortOrder.sortOrder()) {
				case ASCENDING:
					builder.ascending((Column<?>) sortOrder.identifier());
					break;
				case DESCENDING:
					builder.descending((Column<?>) sortOrder.identifier());
					break;
				default:
					break;
			}
		});

		return Optional.of(builder.build());
	}

	private void bindEvents() {
		filterModel.items().refresher().result().addListener(this::delivered);
		filterModel.items().refresher().exception().addListener(this::failed);
		editModel.editor().events().after().insert().addConsumer(this::onInsert);
		editModel.editor().events().after().update().addConsumer(this::onUpdate);
		editModel.editor().events().after().delete().addConsumer(this::onDelete);
		editModel.editor().entity().addListener(this::onEntityChanged);
		selection().item().addConsumer(this::onSelectionReplaced);
		selection().item().changed().current().addConsumer(this::onSelectionChanged);
		selection().items().addConsumer(entities -> selected = entities);

		orderQuery.addConsumer(enabled ->
						queryModel.orderBy().set(enabled ? orderBy().orElse(null) : null));
		sort().observer().addListener(() ->
						queryModel.orderBy().set(orderQuery.is() ? orderBy().orElse(null) : null));
		entityDefinition().foreignKeys().get().stream()
						.map(ForeignKey::referencedType)
						.distinct()
						.map(PersistenceEvents::persistenceEvents)
						.map(PersistenceEvents::updated)
						.forEach(updated -> updated.addWeakConsumer(updateListener));
	}

	/**
	 * Warns, once, of a selected entity whose primary key is missing, a column of it holding null without being
	 * {@code nullable(true)}, as a view's outer join may leave it. Such an entity equals no other, itself included, and
	 * the editor taking it for a new one clears the selection, see {@link #onEntityChanged()}: a row deselected as soon as
	 * it is selected, with nothing saying why.
	 * @param selected the selected entity
	 */
	private void warnOnMissingKey(Entity selected) {
		Entity.Key primaryKey = selected.primaryKey();
		if (!missingKeyWarned && primaryKey.primary() && !primaryKey.present()) {
			missingKeyWarned = true;
			LOG.warn("{} - the selected entity's primary key is missing, null in {}, so it equals no other entity, and by the " +
											"default exists() predicate the editor takes it for a new one, clearing the selection; a primary key " +
											"column which may hold null must be declared nullable(true)", this,
							entityDefinition().primaryKey().columns().stream()
											.filter(column -> primaryKey.get(column) == null)
											.filter(column -> !entityDefinition().columns().definition(column).nullable())
											.collect(toList()));
		}
	}

	private void onInsert(Collection<Entity> insertedEntities) {
		Collection<Entity> entitiesToAdd = insertedEntities.stream()
						.filter(entity -> entity.type().equals(entityType()))
						.collect(toList());
		OnInsert onInsertAction = onInsert.getOrThrow();
		if (onInsertAction != OnInsert.DO_NOTHING && !entitiesToAdd.isEmpty()) {
			// The inserted rows do not invalidate the selection, which the items model preserves by item.
			items().included().add(onInsertAction == OnInsert.PREPEND ? 0 : items().included().size(), entitiesToAdd);
			selectInserted(entitiesToAdd);
			restartRefresh();
		}
	}

	/**
	 * Selects the entity in the editor in case it is among the ones inserted, the editor not having been reset. One
	 * filtered out is left alone, selecting it would clear the selection, and the editor with it.
	 */
	private void selectInserted(Collection<Entity> inserted) {
		EditorEntity editorEntity = editModel.editor().entity();
		Entity entity = editorEntity.get();
		//a new entity given the key of an existing one is equal to that one
		if (editorEntity.exists().is() && inserted.contains(entity) && items().included().contains(entity)) {
			selection().item().set(entity);
		}
	}

	private void onUpdate(Map<Entity, Entity> updatedEntities) {
		items().replace(updatedEntities.entrySet().stream()
						.filter(entry -> entry.getValue().type().equals(entityType()))
						.collect(toMap(entry -> entry.getKey().copy()
										.builder()
										.originalPrimaryKey()
										.build(), Map.Entry::getValue)));
		refreshEditor(updatedEntities.values());
		restartRefresh();
	}

	private void onDelete(Collection<Entity> deletedEntities) {
		if (removeDeleted.is()) {
			items().remove(deletedEntities);
			restartRefresh();
		}
	}

	// The rows a refresh under way has fetched are from before the edit, which they would undo
	private void restartRefresh() {
		items().refresher().restart();
	}

	/**
	 * Syncs the selection with the editor, the selection reflecting what the editor holds: an entity which doesn't
	 * exist, a defaulted, cleared or new one, has no row, so the selection is cleared.
	 * <p>Syncs the selected row as well, an entity refreshed holding fresher values than its row, which would otherwise
	 * put the previous ones back into the editor once selected again. One edited while its details were being loaded,
	 * which notifies as well, is left as is.
	 */
	private void onEntityChanged() {
		EditorEntity editorEntity = editModel.editor().entity();
		if (!editorEntity.exists().is()) {
			selection().clear();
		}
		else if (!editorEntity.modified().is()) {
			Entity entity = editorEntity.get();
			Entity selected = selection().item().get();
			if (entity.equals(selected) && !entity.valuesEqual(selected, attributes(selected))) {
				replace(singleton(entity.copy().mutable()));
			}
		}
	}

	private static Collection<Attribute<?>> attributes(Entity entity) {
		return entity.entrySet().stream()
						.map(Map.Entry::getKey)
						.collect(toList());
	}

	/**
	 * <p>Syncs the editor with the selection when another entity is selected, setting it as the editor entity, unless it
	 * is the one the editor holds.
	 * <p>A cleared selection resets an editor holding an existing entity, one holding an entity which doesn't exist
	 * is left as is, the selection having been cleared for it, see {@link #onEntityChanged()}.
	 * <p>An editor refusing it, one being modified for example, has the selection go back to what it was.
	 * @param selected the selected entity, null if the selection was cleared
	 */
	private void onSelectionChanged(@Nullable Entity selected) {
		if (!restoringSelection) {
			try {
				setEntity(selected);
			}
			catch (CancelException e) {
				restoreSelection();
				throw e;
			}
		}
	}

	// The entity in the editor isn't necessarily among those restored, a newly inserted one for example, which the
	// selection would then replace or reset
	private void restoreSelection() {
		restoringSelection = true;
		try {
			selection().items().restore(selected);
		}
		finally {
			restoringSelection = false;
		}
	}

	private void setEntity(@Nullable Entity selected) {
		EditorEntity editorEntity = editModel.editor().entity();
		if (selected == null) {
			if (editorEntity.exists().is()) {
				editorEntity.defaults();
			}
		}
		else {
			warnOnMissingKey(selected);
			if (!selected.equals(editorEntity.get())) {
				editorEntity.set(selected);
			}
		}
	}

	/**
	 * Syncs the editor with the selected instance. The selection also notifies when the instance it refers to is
	 * replaced, as a refresh or an update does, the replacement being the same entity by {@link Entity#equals(Object)};
	 * an unmodified editor holding it then takes the fresher values, while an edit in progress is kept, a refresh must
	 * not clobber it. A write based on the stale instance is caught by optimistic locking. An editor holding another
	 * entity, one just inserted for example, is left as is, no other entity having been selected.
	 * @param selected the selected entity, null if the selection was cleared
	 */
	private void onSelectionReplaced(@Nullable Entity selected) {
		EditorEntity editorEntity = editModel.editor().entity();
		if (selected != null && selected.equals(editorEntity.get())) {
			replaceUnmodified(editorEntity, selected);
		}
	}

	/**
	 * Gives the editor the fresher values of the entity it holds when that one isn't selected, a newly inserted one
	 * for example, a selected one bringing its own, see {@link #onSelectionReplaced(Entity)}.
	 * @param entities the entities possibly containing a fresher instance of the one the editor holds
	 */
	private void refreshEditor(Collection<Entity> entities) {
		EditorEntity editorEntity = editModel.editor().entity();
		Entity entity = editorEntity.get();
		//a new entity given the key of an existing one is equal to that one
		if (editorEntity.exists().is() && !entity.equals(selection().item().get())) {
			entities.stream()
							.filter(entity::equals)
							.findFirst()
							.ifPresent(fresher -> replaceUnmodified(editorEntity, fresher));
		}
	}

	//the same entity, a fresher instance, the editor takes its values unless an edit is in progress
	private static void replaceUnmodified(EditorEntity editorEntity, Entity fresher) {
		if (!editorEntity.modified().is() && !editorEntity.get().valuesEqual(fresher)) {
			editorEntity.replace(fresher);
		}
	}

	private static boolean replace(ForeignKey foreignKey, Entity entity, Entity.Key key, Entity foreignKeyValue) {
		Entity currentForeignKeyValue = entity.entity(foreignKey);
		if (currentForeignKeyValue != null && currentForeignKeyValue.primaryKey().equals(key)) {
			entity.set(foreignKey, foreignKeyValue.immutable());

			return true;
		}

		return false;
	}

	// On the thread refreshing
	private Supplier<Collection<Entity>> prepare() {
		Query prepared = queryModel.prepare();
		query = prepared;

		return prepared::fetch;
	}

	// On the UI thread, the rows of the query last prepared having been set
	private void delivered() {
		Query delivered = query;
		if (delivered != null) {
			query = null;
			delivered.delivered();
			refreshEditor(items().get());
		}
	}

	// A refresh has failed: the fetch of the query last prepared, or the preparation
	// of a later one, in which case the query last prepared is still under way
	private void failed() {
		Query failed = query;
		if (failed != null && failed.fetchFailed()) {
			query = null;
			failed.failed();
		}
	}

	private static DefaultEntityQueryModel queryModel(EntityEditModel<?> editModel, Consumer<EntityConditions.Builder> conditions) {
		EntityConditions.Builder builder = EntityConditions.builder()
						.entityType(editModel.entityType())
						.connection(editModel.connection());
		conditions.accept(builder);

		return new DefaultEntityQueryModel(builder.build());
	}

	private static void excludeAll(EntityConditions.Builder conditions, EntityDefinition definition) {
		//in one call, exclude() replacing those excluded before
		List<Attribute<?>> attributes = new ArrayList<>(definition.columns().get());
		attributes.addAll(definition.foreignKeys().get());
		conditions.exclude(attributes.toArray(new Attribute<?>[0]));
	}

	private static final class DefaultConfig implements Config {

		private Consumer<EntityConditions.Builder> conditions = builder -> {};
		private Consumer<TableConditions.Builder<Attribute<?>>> filters = builder -> {};

		private DefaultConfig(Consumer<Config> config) {
			requireNonNull(config).accept(this);
		}

		@Override
		public Config conditions(Consumer<EntityConditions.Builder> conditions) {
			this.conditions = requireNonNull(conditions);
			return this;
		}

		@Override
		public Config filters(Consumer<TableConditions.Builder<Attribute<?>>> filters) {
			this.filters = requireNonNull(filters);
			return this;
		}
	}

	private final class UpdateListener implements Consumer<Map<Entity, Entity>> {

		@Override
		public void accept(Map<Entity, Entity> updated) {
			Map<EntityType, Map<Entity.Key, Entity>> grouped = new HashMap<>();
			updated.forEach((beforeUpdate, afterUpdate) ->
							grouped.computeIfAbsent(beforeUpdate.type(), k -> new HashMap<>())
											.put(beforeUpdate.originalPrimaryKey(), afterUpdate));
			grouped.forEach(this::updated);
		}

		private void updated(EntityType entityType, Map<Entity.Key, Entity> entities) {
			entityDefinition().foreignKeys().get(entityType)
							.forEach(foreignKey -> AbstractEntityTableModel.this.updated(foreignKey, entities));
		}
	}

	/**
	 * An abstract {@link EntityRowEditor} implementation.
	 * @param <R> the {@link EntityEditor} type
	 */
	protected abstract static class AbstractEntityRowEditor<R extends EntityEditor<R>> implements EntityRowEditor {

		private final R editor;
		private final State enabled = State.state();
		private final Value<Editable> editable;

		protected AbstractEntityRowEditor(R editor) {
			this.editor = requireNonNull(editor);
			this.editable = Value.nonNull(new Editable() {});
		}

		@Override
		public final State enabled() {
			return enabled;
		}

		@Override
		public final Value<Editable> editable() {
			return editable;
		}

		@Override
		public final boolean editable(Entity entity, Attribute<?> attribute) {
			if (editor.settings().readOnly().is() || !editor.settings().updateEnabled().is()) {
				return false;
			}

			return EntityRowEditor.super.editable(entity, attribute);
		}

		@Override
		public final <T> void set(@Nullable T value, Entity entity, Attribute<T> attribute) {
			if (!editable(entity, attribute)) {
				throw new IllegalStateException("Attribute is not editable, entity: " + entity + ", attribute: " + attribute);
			}
			Entity copy = entity.copy().mutable();
			editor.value(attribute).set(copy, value);
			try {
				if (copy.modified()) {
					editor.update(singleton(copy));
				}
			}
			catch (Exception e) {
				throw Exceptions.runtime(e);
			}
		}
	}

	private static final class SelectByKeyPredicate implements Predicate<Entity> {

		private final List<Entity.Key> keyList;

		private SelectByKeyPredicate(Collection<Entity.Key> keys) {
			this.keyList = new ArrayList<>(keys);
		}

		@Override
		public boolean test(Entity entity) {
			if (keyList.isEmpty()) {
				return false;
			}
			int index = keyList.indexOf(entity.primaryKey());
			if (index >= 0) {
				keyList.remove(index);
				return true;
			}

			return false;
		}
	}

	private static final class EntityTableColumns implements TableColumns<Entity, Attribute<?>> {

		private final EntityDefinition entityDefinition;
		private final List<Attribute<?>> identifiers;

		private EntityTableColumns(EntityDefinition entityDefinition) {
			this.entityDefinition = entityDefinition;
			this.identifiers = unmodifiableList(entityDefinition.attributes().definitions().stream()
							.filter(attributeDefinition -> !attributeDefinition.hidden())
							.map(AttributeDefinition::attribute)
							.collect(toList()));
			if (this.identifiers.isEmpty()) {
				throw new IllegalArgumentException("No visible attributes found for entity '" +
								entityDefinition.type() + "'. Ensure at least one attribute has a caption() " +
								"defined to make it visible in table views. Attributes without captions are " +
								"hidden by default.");
			}
		}

		@Override
		public List<Attribute<?>> identifiers() {
			return identifiers;
		}

		@Override
		public String caption(Attribute<?> identifier) {
			return entityDefinition.attributes().definition(identifier).caption();
		}

		@Override
		public Optional<String> description(Attribute<?> identifier) {
			return entityDefinition.attributes().definition(identifier).description();
		}

		@Override
		public Class<?> type(Attribute<?> identifier) {
			return requireNonNull(identifier).type().get();
		}

		@Override
		public @Nullable Object value(Entity entity, Attribute<?> attribute) {
			return requireNonNull(entity).get(attribute);
		}

		@Override
		public String formatted(Entity entity, Attribute<?> attribute) {
			return requireNonNull(entity).formatted(attribute);
		}

		@Override
		public Comparator<?> comparator(Attribute<?> attribute) {
			if (attribute instanceof ForeignKey) {
				return entityDefinition.foreignKeys().referencedBy((ForeignKey) attribute).comparator();
			}

			return entityDefinition.attributes().definition(attribute).comparator();
		}

		@Override
		public Optional<ConditionModel.Builder<?>> filter(Attribute<?> attribute) {
			if (attribute.type().isByteArray()) {
				return Optional.empty();
			}
			AttributeDefinition<?> definition = entityDefinition.attributes().definition(attribute);
			if (stringFilter(definition)) {
				// Covers foreign keys
				return Optional.of(ConditionModel.builder()
								.type(String.class)
								.caption(definition.caption()));
			}

			return Optional.of(valueFilter(definition));
		}

		private static <T> ConditionModel.Builder<T> valueFilter(AttributeDefinition<T> definition) {
			ConditionModel.Builder<T> builder = ConditionModel.builder()
							.type(definition.attribute().type().get())
							.format(definition.format().orElse(null))
							.caption(definition.caption())
							.dateTimePattern(definition.dateTimePattern().orElse(null));
			if (definition instanceof ValueAttributeDefinition<?>) {
				// Derived attributes use the default operands
				builder.operands(new AttributeOperands<>((ValueAttributeDefinition<T>) definition));
			}

			return builder;
		}

		private static boolean stringFilter(AttributeDefinition<?> definition) {
			return definition.attribute().type().isEntity() || // entities
							itemBased(definition) || // items
							!Comparable.class.isAssignableFrom(definition.attribute().type().get()); // non-comparables
		}

		private static boolean itemBased(AttributeDefinition<?> definition) {
			return definition instanceof ValueAttributeDefinition<?> && !((ValueAttributeDefinition<?>) definition).items().isEmpty();
		}
	}
}
