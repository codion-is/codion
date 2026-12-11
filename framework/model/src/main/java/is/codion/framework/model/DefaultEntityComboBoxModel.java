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
import is.codion.common.model.selection.SingleSelection;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKeyDefinition;
import is.codion.framework.domain.entity.condition.Condition;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static is.codion.common.reactive.value.Value.Notify.SET;
import static is.codion.framework.db.EntityConnection.Select.where;
import static is.codion.framework.domain.entity.Entity.primaryKeys;
import static is.codion.framework.domain.entity.condition.Condition.and;
import static is.codion.framework.domain.entity.condition.Condition.keys;
import static is.codion.framework.model.PersistenceEvents.persistenceEvents;
import static java.text.MessageFormat.format;
import static java.util.Collections.*;
import static java.util.Objects.requireNonNull;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;

final class DefaultEntityComboBoxModel implements EntityComboBoxModel {

	private static final Logger LOG = LoggerFactory.getLogger(DefaultEntityComboBoxModel.class);

	private final FilterComboBoxModel<Entity> comboBoxModel;

	private final DefaultFilter filter;
	private final EntityItems entityItems;

	//we keep references to these listeners, since they will only be referenced via a WeakReference elsewhere
	private final Consumer<Collection<Entity>> insertListener = new InsertListener();
	private final Consumer<Map<Entity, Entity>> updateListener = new UpdateListener();
	private final Consumer<Collection<Entity>> deleteListener = new DeleteListener();

	DefaultEntityComboBoxModel(AbstractEntityComboBoxModelBuilder<?> builder) {
		//a fresh copy per build() so that reusing the builder yields independent models
		this.entityItems = new EntityItems(builder.items);
		FilterComboBoxModel.Builder<Entity, ?> modelBuilder = FilterComboBoxModel.builder()
						.items(entityItems)
						// otherwise the sorting overrides the order by
						.comparator(entityItems.orderBy == null ? builder.comparator : null)
						.validator(new EntityTypeValidator(entityItems.entityDefinition.type()))
						.filterSelected(builder.filterSelected)
						.selectedItem(builder.selectedItem)
						.nullItem(builder.nullItem)
						.refresh(builder.refresh);
		if (builder.onSelectedItem != null) {
			modelBuilder.onSelectedItem(builder.onSelectedItem);
		}
		this.comboBoxModel = modelBuilder.build();
		this.filter = new DefaultFilter();
		builder.filterLinks.forEach((foreignKey, link) -> link.accept(filter.get(foreignKey)));
		this.comboBoxModel.items().included().predicate().set(filter);
		this.comboBoxModel.items().included().predicate().addValidator(predicate -> {
			if (predicate != filter) {
				throw new UnsupportedOperationException("EntityComboBoxModel include item predicate can only be set via filter().predicate().set()");
			}
		});
		if (builder.persistenceAware) {
			PersistenceEvents persistenceEvents = persistenceEvents(entityItems.entityDefinition.type());
			persistenceEvents.inserted().addWeakConsumer(insertListener);
			persistenceEvents.updated().addWeakConsumer(updateListener);
			persistenceEvents.deleted().addWeakConsumer(deleteListener);
		}
	}

	@Override
	public String toString() {
		return getClass().getSimpleName() + " [entityType: " + entityItems.entityDefinition.type() + "]";
	}

	@Override
	public EntityConnection connection() {
		return entityItems.connection;
	}

	@Override
	public EntityDefinition entityDefinition() {
		return entityItems.entityDefinition;
	}

	@Override
	public void select(Entity.Key primaryKey) {
		validateType(requireNonNull(primaryKey), entityItems.entityDefinition.type());
		find(primaryKey).ifPresent(selection().item()::set);
	}

	/**
	 * Controls the condition supplier to use when querying data, set to null to fetch all underlying entities.
	 * @return a value controlling the condition supplier
	 */
	@Override
	public Value<Supplier<Condition>> condition() {
		return entityItems.condition;
	}

	@Override
	public Filter filter() {
		return filter;
	}

	@Override
	public <T> Value<T> selector(Attribute<T> attribute) {
		entityItems.entityDefinition.attributes().definition(attribute);

		return selector(new EntityFinder<>(attribute));
	}

	@Override
	public SingleSelection<Entity> selection() {
		return comboBoxModel.selection();
	}

	@Override
	public @Nullable Entity selectedItem() {
		return comboBoxModel.selectedItem();
	}

	@Override
	public <V> Value<V> selector(ItemFinder<Entity, V> itemFinder) {
		return comboBoxModel.selector(itemFinder);
	}

	@Override
	public ComboBoxItems<Entity> items() {
		return comboBoxModel.items();
	}

	@Override
	public Sort<Entity> sort() {
		return comboBoxModel.sort();
	}

	private Optional<Entity> find(Entity.Key primaryKey) {
		return items().get().stream()
						.filter(entity -> entity.primaryKey().equals(primaryKey))
						.findFirst();
	}

	private final class InsertListener implements Consumer<Collection<Entity>> {

		@Override
		public void accept(Collection<Entity> inserted) {
			if (inserted.isEmpty()) {
				return;
			}
			if (entityItems.condition.getOrThrow() instanceof DefaultConditionSupplier) {
				items().add(inserted);
				LOG.debug("{} - added {} inserted entities", DefaultEntityComboBoxModel.this, inserted.size());
			}
			else {
				//only the ones passing the condition, selected by their primary keys, as the model refreshes
				Refresher<Entity> refresher = Refresher.<Entity>builder()
								.items(() -> entityItems.select(inserted))
								.onResult(this::add)
								.build();
				refresher.async().set(items().refresher().async().is());
				refresher.refresh();
			}
		}

		private void add(Collection<Entity> inserted) {
			items().add(inserted);
			LOG.debug("{} - added {} inserted entities passing the condition", DefaultEntityComboBoxModel.this, inserted.size());
		}
	}

	private final class UpdateListener implements Consumer<Map<Entity, Entity>> {

		@Override
		public void accept(Map<Entity, Entity> updated) {
			if (updated.isEmpty()) {
				return;
			}
			//keyed by their original primary keys, the ones in this model
			Map<Entity, Entity> replacements = updated.entrySet().stream()
							.collect(toMap(entry -> entry.getKey().copy().builder()
											.originalPrimaryKey()
											.build(), Map.Entry::getValue));
			if (entityItems.condition.getOrThrow() instanceof DefaultConditionSupplier) {
				replaceItems(replacements);
				LOG.debug("{} - replaced {} updated entities", DefaultEntityComboBoxModel.this, updated.size());
			}
			else {
				//the ones passing the condition, selected by their primary keys, as the model refreshes
				Refresher<Entity> refresher = Refresher.<Entity>builder()
								.items(() -> entityItems.select(replacements.values()))
								.onResult(passing -> update(replacements, passing))
								.build();
				refresher.async().set(items().refresher().async().is());
				refresher.refresh();
			}
		}

		// Replaces or adds the ones passing the condition, removing the rest, apart from the selected one, which is
		// replaced, staying selected until the next refresh, as the selection is when refreshing
		private void update(Map<Entity, Entity> replacements, Collection<Entity> passing) {
			Map<Entity.Key, Entity> passingByKey = passing.stream()
							.collect(toMap(Entity::primaryKey, identity()));
			Entity selected = selection().item().get();
			Map<Entity, Entity> replace = new HashMap<>();
			List<Entity> add = new ArrayList<>();
			List<Entity> remove = new ArrayList<>();
			replacements.forEach((original, updated) -> {
				Entity entity = passingByKey.get(updated.primaryKey());
				if (entity != null) {
					if (items().contains(original)) {
						replace.put(original, entity);
					}
					else {
						add.add(entity);
					}
				}
				else if (original.equals(selected)) {
					replace.put(original, updated);
				}
				else {
					remove.add(original);
				}
			});
			if (!replace.isEmpty()) {
				replaceItems(replace);
			}
			if (!remove.isEmpty()) {
				items().remove(remove);
			}
			if (!add.isEmpty()) {
				items().add(add);
			}
			LOG.debug("{} - updated entities, {} replaced, {} removed, {} added", DefaultEntityComboBoxModel.this,
							replace.size(), remove.size(), add.size());
		}

		// An entity updated to hold the key of another in this model, that one stale, the key being unique, removed
		// first, the model refusing a replacement which would leave two equal items
		private void replaceItems(Map<Entity, Entity> replacements) {
			List<Entity> stale = replacements.values().stream()
							.filter(entity -> !replacements.containsKey(entity) && items().contains(entity))
							.collect(toList());
			if (!stale.isEmpty()) {
				items().remove(stale);
			}
			items().replace(replacements);
		}
	}

	private final class DeleteListener implements Consumer<Collection<Entity>> {

		@Override
		public void accept(Collection<Entity> deleted) {
			int sizeBefore = items().included().size();
			items().remove(deleted);
			int removed = sizeBefore - items().included().size();
			if (removed > 0) {
				LOG.debug("{} - removed {} deleted entities", DefaultEntityComboBoxModel.this, removed);
			}
		}
	}

	private final class DefaultFilter implements Filter, Predicate<Entity> {

		private final Map<ForeignKey, DefaultForeignKeyFilter> foreignKeyFilters = new HashMap<>();
		private final Value<Predicate<Entity>> predicate = Value.builder()
						.<Predicate<Entity>>nullable()
						.notify(SET)
						.listener(() -> items().filter())
						.build();

		@Override
		public Value<Predicate<Entity>> predicate() {
			return predicate;
		}

		@Override
		public ForeignKeyFilter get(ForeignKey foreignKey) {
			entityItems.entityDefinition.foreignKeys().definition(foreignKey);

			return foreignKeyFilters.computeIfAbsent(foreignKey, DefaultForeignKeyFilter::new);
		}

		@Override
		public boolean test(Entity entity) {
			for (Map.Entry<ForeignKey, DefaultForeignKeyFilter> entry : foreignKeyFilters.entrySet()) {
				if (!entry.getValue().test(entity)) {
					return false;
				}
			}

			return predicate.isNull() || predicate.getOrThrow().test(entity);
		}
	}

	private final class DefaultForeignKeyFilter implements ForeignKeyFilter, Predicate<Entity> {

		private final ForeignKey foreignKey;
		private final State strict = State.builder()
						.value(true)
						.listener(items()::filter)
						.build();

		private @Nullable Set<Entity.Key> foreignKeys;

		private DefaultForeignKeyFilter(ForeignKey foreignKey) {
			this.foreignKey = foreignKey;
		}

		@Override
		public boolean test(Entity item) {
			if (foreignKeys == null) {
				//cleared and disabled
				return true;
			}
			Entity.Key key = item.key(foreignKey);
			if (key == null || foreignKeys.isEmpty()) {
				return !strict.is();
			}

			return foreignKeys.contains(key);
		}

		@Override
		public void set(Entity.Key key) {
			set(singleton(requireNonNull(key)));
		}

		@Override
		public void set(Collection<Entity.Key> keys) {
			foreignKeys = unmodifiableSet(new HashSet<>(validateKeys(keys)));
			items().filter();
		}

		@Override
		public Collection<Entity.Key> get() {
			return foreignKeys == null ? emptySet() : foreignKeys;
		}

		@Override
		public void clear() {
			this.foreignKeys = null;
			items().filter();
		}

		@Override
		public State strict() {
			return strict;
		}

		@Override
		public void link(EntityComboBoxModel filterModel) {
			entityItems.entityDefinition.foreignKeys().definition(foreignKey);
			validateLink(foreignKey, requireNonNull(filterModel).entityDefinition().type());
			//if foreign key filter keys have been set previously, initialize with one of those
			Collection<Entity.Key> filterKeys = get();
			boolean hadFilterKeys = !filterKeys.isEmpty();
			if (hadFilterKeys) {
				filterModel.select(filterKeys.iterator().next());
			}
			Entity masterSelection = filterModel.selection().item().get();
			//preserve any pre-set filter keys when the master has no selection to sync from,
			//e.g. it has not been refreshed yet, instead of wiping them via set(null)
			if (masterSelection != null || !hadFilterKeys) {
				set(masterSelection);
			}
			filterModel.selection().item().addConsumer(this::set);
			selection().item().addConsumer(selected -> select(filterModel, selected));
			items().refresher().result().addListener(filterModel.items()::refresh);
			// Select the correct foreign key item according to the selected item after refresh
			filterModel.items().refresher().result().addListener(() -> select(filterModel, selectedItem()));
		}

		@Override
		public void link(EntitySearchModel filterModel) {
			entityItems.entityDefinition.foreignKeys().definition(foreignKey);
			validateLink(foreignKey, requireNonNull(filterModel).entityDefinition().type());
			Entity masterSelection = filterModel.selection().entity().get();
			//preserve any pre-set filter keys when the master has no selection to sync from
			if (masterSelection != null || get().isEmpty()) {
				set(masterSelection);
			}
			filterModel.selection().entity().addConsumer(this::set);
			selection().item().addConsumer(selected -> select(filterModel, selected));
		}

		private void select(EntityComboBoxModel filterModel, @Nullable Entity selected) {
			if (selected != null && selected.present(foreignKey)) {
				filterModel.select(selected.key(foreignKey));
			}
		}

		private void select(EntitySearchModel filterModel, @Nullable Entity selected) {
			selectReferenced(filterModel, foreignKey, selected);
		}

		private void set(@Nullable Entity selected) {
			if (selected != null) {
				set(selected.primaryKey());
			}
			else if (strict.is()) {
				set(emptyList());
			}
			else {
				clear();
			}
		}

		private Collection<Entity.Key> validateKeys(Collection<Entity.Key> keys) {
			for (Entity.Key key : requireNonNull(keys)) {
				validateType(key, foreignKey.referencedType());
			}

			return keys;
		}
	}

	private static void validateType(Entity.Key key, EntityType entityType) {
		if (!key.type().equals(entityType)) {
			throw new IllegalArgumentException("Key " + key + " is not of the correct type (" + entityType + ")");
		}
	}

	static final class EntityItems implements Supplier<Collection<Entity>> {

		final EntityDefinition entityDefinition;
		final EntityConnection connection;
		final Value<Supplier<Condition>> condition;

		@Nullable OrderBy orderBy;
		Collection<Attribute<?>> attributes = emptyList();

		EntityItems(EntityDefinition entityDefinition, EntityConnection connection) {
			this.entityDefinition = entityDefinition;
			this.connection = connection;
			this.condition = Value.nonNull(new DefaultConditionSupplier(entityDefinition.type()));
		}

		private EntityItems(EntityItems entityItems) {
			this.entityDefinition = entityItems.entityDefinition;
			this.connection = entityItems.connection;
			this.condition = Value.nonNull(new DefaultConditionSupplier(entityDefinition.type()));
			this.condition.set(entityItems.condition.get());
			this.orderBy = entityItems.orderBy;
			this.attributes = entityItems.attributes;
		}

		@Override
		public Collection<Entity> get() {
			return connection.select(where(validate(condition.getOrThrow().get()))
							.attributes(selectAttributes(entityDefinition, attributes))
							.orderBy(orderBy));
		}

		// The given entities passing the condition, selected by their primary keys
		private Collection<Entity> select(Collection<Entity> entities) {
			return connection.select(where(and(validate(condition.getOrThrow().get()), keys(primaryKeys(entities))))
							.attributes(selectAttributes(entityDefinition, attributes)));
		}

		private Condition validate(Condition queryCondition) {
			if (queryCondition == null) {
				throw new IllegalArgumentException(format("EntityComboBoxModel condition supplier returned null: {0}", entityDefinition.type()));
			}
			if (!queryCondition.entityType().equals(entityDefinition.type())) {
				throw new IllegalArgumentException(format("EntityComboBoxModel condition supplier returned a condition for the incorrect type {0}, expecting: {1}",
								queryCondition.entityType(), entityDefinition.type()));
			}

			return queryCondition;
		}
	}

	/**
	 * Returns the attributes to select, the given ones along with the foreign key columns, so that the entities can be
	 * filtered by any of their foreign keys, and the entity selected can select the one it references in a linked model,
	 * see {@link ForeignKeyFilter}.
	 * @param entityDefinition the definition of the entities selected
	 * @param attributes the attributes to select, an empty collection for the default ones
	 * @return the attributes to select, empty if {@code attributes} is
	 */
	static Collection<Attribute<?>> selectAttributes(EntityDefinition entityDefinition, Collection<Attribute<?>> attributes) {
		if (attributes.isEmpty()) {
			return attributes;
		}
		Set<Attribute<?>> selectAttributes = new LinkedHashSet<>(attributes);
		entityDefinition.foreignKeys().get().forEach(foreignKey ->
						foreignKey.references().forEach(reference -> selectAttributes.add(reference.column())));

		return unmodifiableList(new ArrayList<>(selectAttributes));
	}

	/**
	 * Returns the attributes to select for the entities referenced via the given foreign key: those it includes, along
	 * with the columns it references, as the connection selects them, so that an entity selected sets the foreign key's
	 * columns, a referenced column other than the primary key included.
	 * @param foreignKeyDefinition the foreign key definition
	 * @return the attributes to select, empty in case the foreign key includes all attributes
	 * @see ForeignKeyDefinition#include()
	 */
	static Collection<Attribute<?>> includedAttributes(ForeignKeyDefinition foreignKeyDefinition) {
		List<Attribute<?>> include = foreignKeyDefinition.include();
		if (include.isEmpty()) {
			return include;
		}
		Set<Attribute<?>> attributes = new LinkedHashSet<>(include);
		foreignKeyDefinition.references().forEach(reference -> attributes.add(reference.referenced()));

		return unmodifiableList(new ArrayList<>(attributes));
	}

	/**
	 * Selects the entity referenced via the given foreign key by the entity selected, in the given search model,
	 * unless it already holds it. The referenced entity holds only its key when it wasn't loaded, as with the
	 * domain-loaded foreign key value an editor sets, which must not replace the entity the search model holds.
	 * @param filterModel the search model filtering the model the entity is selected in
	 * @param foreignKey the foreign key
	 * @param selected the entity selected, if any
	 * @see Entity#entity(ForeignKey)
	 */
	static void selectReferenced(EntitySearchModel filterModel, ForeignKey foreignKey, @Nullable Entity selected) {
		if (selected != null && selected.present(foreignKey)) {
			Entity current = filterModel.selection().entity().get();
			if (current == null || !current.primaryKey().equals(selected.key(foreignKey))) {
				filterModel.selection().entity().set(selected.entity(foreignKey));
			}
		}
	}

	static void validateLink(ForeignKey foreignKey, EntityType entityType) {
		if (!foreignKey.referencedType().equals(requireNonNull(entityType))) {
			throw new IllegalArgumentException("Filter model is of type: " + entityType + ", should be: " + foreignKey.referencedType());
		}
	}

	private static final class DefaultConditionSupplier implements Supplier<Condition> {

		private final Condition condition;

		private DefaultConditionSupplier(EntityType entityType) {
			this.condition = Condition.all(entityType);
		}

		@Override
		public Condition get() {
			return condition;
		}
	}

	private static final class EntityFinder<T> implements ItemFinder<Entity, T> {

		private final Attribute<T> attribute;

		private EntityFinder(Attribute<T> attribute) {
			this.attribute = attribute;
		}

		@Override
		public @Nullable T value(Entity item) {
			return item.get(attribute);
		}

		@Override
		public Predicate<Entity> predicate(@Nullable T value) {
			return entity -> Objects.equals(entity.get(attribute), value);
		}
	}

	private static final class DefaultEntityTypeStep implements Builder.EntityTypeStep {

		@Override
		public Builder.ConnectionStep entityType(EntityType entityType) {
			return new DefaultConnectionStep(requireNonNull(entityType), null);
		}

		@Override
		public Builder.ConnectionStep foreignKey(ForeignKey foreignKey) {
			return new DefaultConnectionStep(requireNonNull(foreignKey).referencedType(), foreignKey);
		}
	}

	private static final class DefaultConnectionStep implements Builder.ConnectionStep {

		private final EntityType entityType;
		private final @Nullable ForeignKey foreignKey;

		private DefaultConnectionStep(EntityType entityType, @Nullable ForeignKey foreignKey) {
			this.entityType = entityType;
			this.foreignKey = foreignKey;
		}

		@Override
		public Builder<?> connection(EntityConnection connection) {
			return foreignKey == null ? new DefaultBuilder(entityType, connection) : new DefaultBuilder(foreignKey, connection);
		}
	}

	static final class DefaultBuilder extends AbstractEntityComboBoxModelBuilder<DefaultBuilder> {

		static final Builder.EntityTypeStep ENTITY_TYPE = new DefaultEntityTypeStep();

		private DefaultBuilder(EntityType entityType, EntityConnection connection) {
			super(entityType, connection);
		}

		private DefaultBuilder(ForeignKey foreignKey, EntityConnection connection) {
			super(foreignKey, connection);
		}
	}
}
