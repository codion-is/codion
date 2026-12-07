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
 * Copyright (c) 2021 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity;

import is.codion.framework.domain.entity.Entity.Key;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.AttributeDefinition;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.Property;
import is.codion.framework.domain.entity.attribute.ValueAttributeDefinition;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static java.util.Collections.EMPTY_MAP;
import static java.util.Collections.emptyList;
import static java.util.Objects.requireNonNull;

final class DefaultEntityBuilder implements Entity.Builder {

	private final EntityDefinition definition;
	private final Map<Attribute<?>, @Nullable Object> values;
	private final Map<Attribute<?>, @Nullable Object> originalValues;
	private final Map<Attribute<?>, @Nullable Object> builderValues = new LinkedHashMap<>();
	// the columns of an entity without a primary key a new builder initializes to null
	private final Collection<Column<?>> initialized;

	DefaultEntityBuilder(Key key) {
		this(requireNonNull(key).definition());
		key.columns().forEach(attribute -> with((Attribute<Object>) attribute, key.get(attribute)));
	}

	DefaultEntityBuilder(EntityDefinition definition) {
		this.definition = definition;
		this.values = new HashMap<>();
		//safe only because originalValues is never mutated in place while empty; a defaulted original
		//value replaces it with a mutable map first (see setOriginalValue)
		this.originalValues = EMPTY_MAP;
		this.initialized = initialize();
	}

	DefaultEntityBuilder(EntityDefinition definition, Map<Attribute<?>, Object> values,
											 @Nullable Map<Attribute<?>, Object> originalValues) {
		this.definition = definition;
		this.values = new HashMap<>(values);
		// the derived values cached, derived again from the values as built, which clear() and original() may change
		this.values.keySet().removeIf(attribute ->
						attribute instanceof Property && definition.attributes().definition(attribute).derived());
		this.originalValues = originalValues == null ? EMPTY_MAP : new HashMap<>(originalValues);
		this.initialized = emptyList();
	}

	@Override
	public <T> Entity.Builder with(Attribute<T> attribute, @Nullable T value) {
		AttributeDefinition<T> attributeDefinition = definition.attributes().definition(attribute);
		if (attributeDefinition.derived()) {
			throw new IllegalArgumentException("Can not set the value of a derived property");
		}
		if (nonGeneratedPrimaryKeyColumn(attributeDefinition)) {
			values.put(attribute, value);// overwrite the default null value
		}
		else {
			builderValues.put(attribute, value);
		}

		return this;
	}

	@Override
	public Entity.Builder clear(Attribute<?> attribute) {
		remove(requireNonNull(attribute));

		return this;
	}

	@Override
	public Entity.Builder withDefaults() {
		definition.attributes().definitions().stream()
						.filter(ValueAttributeDefinition.class::isInstance)
						.map(ValueAttributeDefinition.class::cast)
						.filter(ValueAttributeDefinition::hasDefaultValue)
						.forEach(attributeDefinition -> builderValues.put(attributeDefinition.attribute(), attributeDefinition.defaultValue()));

		return this;
	}

	@Override
	public Entity.Builder original() {
		definition.attributes().get().forEach(this::original);

		return this;
	}

	@Override
	public Entity.Builder clearPrimaryKey() {
		definition.primaryKey().columns().forEach(this::remove);

		return this;
	}

	@Override
	public Entity.Builder originalPrimaryKey() {
		definition.primaryKey().columns().forEach(this::original);

		return this;
	}

	@Override
	public Entity build() {
		Entity entity = definition.entity(values, originalValues);
		builderValues.forEach((attribute, value) -> entity.set((Attribute<Object>) attribute, value));
		// a value given replaces the null initialized, which the entity never held, so it is no change
		initialized.forEach(entity::save);

		return entity;
	}

	private void remove(Attribute<?> column) {
		values.remove(column);
		originalValues.remove(column);
	}

	private void original(Attribute<?> attribute) {
		if (originalValues.containsKey(attribute)) {
			values.put(attribute, originalValues.remove(attribute));
		}
	}

	/**
	 * Initializes the non-generated primary key columns to null, of an entity without a primary key all its
	 * non-generated columns, which its pseudo key comprises.
	 * @return the columns initialized of an entity without a primary key, an empty list for one with a primary key
	 */
	private Collection<Column<?>> initialize() {
		if (definition.primaryKey().columns().isEmpty()) {
			List<Column<?>> columns = new ArrayList<>();
			definition.columns().definitions().stream()
							.filter(columnDefinition -> !columnDefinition.generated())
							.forEach(columnDefinition -> {
								values.put(columnDefinition.attribute(), null);
								columns.add(columnDefinition.attribute());
							});

			return columns;
		}
		definition.primaryKey().columns().stream()
						.map(column -> definition.columns().definition(column))
						.filter(columnDefinition -> !columnDefinition.generated())
						.forEach(columnDefinition -> values.put(columnDefinition.attribute(), null));

		return emptyList();
	}

	private static <T> boolean nonGeneratedPrimaryKeyColumn(AttributeDefinition<T> attributeDefinition) {
		if (!(attributeDefinition instanceof ColumnDefinition<T>)) {
			return false;
		}
		ColumnDefinition<T> columnDefinition = (ColumnDefinition<T>) attributeDefinition;

		return columnDefinition.primaryKey() && !columnDefinition.generated();
	}
}
