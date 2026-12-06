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
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKeyDefinition;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.model.DefaultEntityConditions.ConditionState;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static is.codion.framework.domain.entity.attribute.ForeignKeyDefinition.REFERENCE_DEPTH;
import static java.util.Collections.singleton;
import static java.util.Objects.requireNonNull;

final class DefaultEntityQueryModel implements EntityQueryModel {

	private final DefaultEntityConditions conditions;
	private final EntityDefinition entityDefinition;
	private final Value<ObservableState> conditionEnabled;
	private final State conditionRequired = State.state();
	private final DefaultSelectAttributes attributes = new DefaultSelectAttributes();

	private final Value<OrderBy> orderBy;
	private final Value<Integer> limit = Value.nullable(LIMIT.get());
	private final Value<Integer> referenceDepth = Value.nullable();
	private final Map<ForeignKey, Value<Integer>> foreignKeyReferenceDepth = new HashMap<>();
	private final Value<DataSource> dataSource;

	DefaultEntityQueryModel(EntityConditions conditions) {
		// Always from EntityConditions.Builder
		this.conditions = (DefaultEntityConditions) requireNonNull(conditions);
		this.dataSource = Value.nonNull(new DefaultDataSource(conditions.connection()));
		this.entityDefinition = conditions.connection().entities().definition(conditions.entityType());
		this.conditionEnabled = Value.nonNull(conditions.enabled());
		this.orderBy = entityDefinition.orderBy()
						.map(Value::nonNull)
						.orElse(Value.nullable());
	}

	@Override
	public EntityType entityType() {
		return conditions.entityType();
	}

	@Override
	public EntityConnection connection() {
		return conditions.connection();
	}

	@Override
	public List<Entity> query() {
		Query query = prepare();
		List<Entity> entities;
		try {
			entities = query.fetch();
			query.delivered();
		}
		catch (RuntimeException e) {
			query.failed();
			throw e;
		}

		return entities;
	}

	@Override
	public EntityConditions conditions() {
		return conditions;
	}

	@Override
	public SelectAttributes attributes() {
		return attributes;
	}

	@Override
	public Value<Integer> limit() {
		return limit;
	}

	@Override
	public Value<OrderBy> orderBy() {
		return orderBy;
	}

	@Override
	public Value<Integer> referenceDepth() {
		return referenceDepth;
	}

	@Override
	public Value<Integer> referenceDepth(ForeignKey foreignKey) {
		ForeignKeyDefinition definition = entityDefinition.foreignKeys().definition(foreignKey);

		return foreignKeyReferenceDepth.computeIfAbsent(foreignKey, k ->
						Value.nonNull(definition.referenceDepth().orElseGet(REFERENCE_DEPTH::getOrThrow)));
	}

	@Override
	public State conditionRequired() {
		return conditionRequired;
	}

	@Override
	public Value<ObservableState> conditionEnabled() {
		return conditionEnabled;
	}

	@Override
	public Value<DataSource> dataSource() {
		return dataSource;
	}

	@Override
	public Select select() {
		return select(conditions.where(), conditions.having());
	}

	/**
	 * Prepares a query, on the thread asking for it: reads what it is based on and returns it, to be fetched,
	 * in the background perhaps, and {@link Query#delivered()} called when its rows are the ones presented,
	 * or {@link Query#failed()} in case its fetch failed. The query is the one under way from here on,
	 * {@link EntityConditions#modified()} being relative to it, until then or until another one is prepared.
	 * @return the query prepared
	 */
	Query prepare() {
		Condition where = conditions.where();
		Condition having = conditions.having();
		Supplier<List<Entity>> fetch = conditionRequired.is() && !conditionEnabled.getOrThrow().is() ?
						Collections::emptyList :
						requireNonNull(dataSource.getOrThrow().prepare(select(where, having)));

		// Not under way unless prepared, the data source may throw
		return new Query(conditions.prepared(where, having), fetch);
	}

	private Select select(Condition where, Condition having) {
		Select.Builder builder = Select
						.where(where)
						.having(having)
						.attributes(attributes.defaults.get())
						.include(attributes.included.get())
						.exclude(attributes.excluded.get())
						.limit(limit.get())
						.orderBy(orderBy.get());
		referenceDepth.optional().ifPresent(builder::referenceDepth);
		foreignKeyReferenceDepth.forEach((foreignKey, fkReferenceDepth) ->
						fkReferenceDepth.optional().ifPresent(depth -> builder.referenceDepth(foreignKey, depth)));

		return builder.build();
	}

	private class AttributeValidator implements Value.Validator<Set<Attribute<?>>> {

		@Override
		public void validate(Set<Attribute<?>> attributes) {
			for (Attribute<?> attribute : attributes) {
				if (!attribute.entityType().equals(conditions.entityType())) {
					throw new IllegalArgumentException(attribute + " is not part of entity: " + conditions.entityType());
				}
			}
		}
	}

	/**
	 * A query prepared: the conditions it is based on, and its fetch.
	 */
	final class Query {

		private final ConditionState conditionState;
		private final Supplier<List<Entity>> fetch;

		private volatile boolean fetchFailed = false;

		private Query(ConditionState conditionState, Supplier<List<Entity>> fetch) {
			this.conditionState = conditionState;
			this.fetch = fetch;
		}

		/**
		 * @return the entities, this may be called on a background thread
		 */
		List<Entity> fetch() {
			try {
				return fetch.get();
			}
			catch (RuntimeException e) {
				fetchFailed = true;
				throw e;
			}
		}

		/**
		 * @return true if {@link #fetch()} has thrown an exception, wherever it was called
		 */
		boolean fetchFailed() {
			return fetchFailed;
		}

		/**
		 * The rows fetched are the ones presented, {@link EntityConditions#modified()} is relative to this query from here on.
		 */
		void delivered() {
			conditions.delivered(conditionState);
		}

		/**
		 * The fetch failed and no rows are forthcoming, {@link EntityConditions#modified()} is relative
		 * to the query last delivered again, unless a later query is under way.
		 */
		void failed() {
			conditions.failed(conditionState);
		}
	}

	private static final class DefaultDataSource implements DataSource {

		private final EntityConnection connection;

		private DefaultDataSource(EntityConnection connection) {
			this.connection = connection;
		}

		@Override
		public Supplier<List<Entity>> prepare(Select select) {
			return () -> connection.select(select);
		}
	}

	private final class DefaultSelectAttributes implements SelectAttributes {

		private final AttributeValidator attributeValidator = new AttributeValidator();
		private final ValueSet<Attribute<?>> defaults = ValueSet.<Attribute<?>>builder()
						.validator(attributeValidator)
						.build();
		private final ValueSet<Attribute<?>> included = ValueSet.<Attribute<?>>builder()
						.validator(attributeValidator)
						.build();
		private final ValueSet<Attribute<?>> excluded = ValueSet.<Attribute<?>>builder()
						.validator(attributeValidator)
						.build();
		private final Map<Attribute<?>, State> includedStates = new HashMap<>();
		private final Map<Attribute<?>, State> excludedStates = new HashMap<>();

		@Override
		public ValueSet<Attribute<?>> defaults() {
			return defaults;
		}

		@Override
		public ValueSet<Attribute<?>> included() {
			return included;
		}

		@Override
		public ValueSet<Attribute<?>> excluded() {
			return excluded;
		}

		@Override
		public State included(Attribute<?> attribute) {
			attributeValidator.validate(singleton(requireNonNull(attribute)));

			return includedStates.computeIfAbsent(attribute, k -> State.contains(included, attribute));
		}

		@Override
		public State excluded(Attribute<?> attribute) {
			attributeValidator.validate(singleton(requireNonNull(attribute)));

			return excludedStates.computeIfAbsent(attribute, k -> State.contains(excluded, attribute));
		}
	}
}
