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
 * Copyright (c) 2019 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity;

import is.codion.framework.domain.entity.attribute.Column;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.Function;

import static java.util.Collections.unmodifiableList;
import static java.util.Collections.unmodifiableMap;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.joining;

final class CompositeColumnKey implements Entity.Key, Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	List<Column<?>> columns;
	boolean primary;
	Map<Column<?>, @Nullable Object> values;
	private @Nullable Integer cachedHashCode = null;
	boolean hashCodeDirty = true;
	EntityDefinition definition;

	CompositeColumnKey(EntityDefinition definition, Map<Column<?>, Object> values, boolean primary) {
		values.forEach((column, value) -> ((Column<Object>) column).type().validate(value));
		this.values = unmodifiableMap(values);
		this.columns = unmodifiableList(new ArrayList<>(values.keySet()));
		this.definition = definition;
		this.primary = primary;
	}

	@Override
	public EntityType type() {
		return definition.type();
	}

	@Override
	public EntityDefinition definition() {
		return definition;
	}

	@Override
	public Collection<Column<?>> columns() {
		return columns;
	}

	@Override
	public boolean primary() {
		return primary;
	}

	@Override
	public <T> Column<T> column() {
		assertSingleValueKey();

		return (Column<T>) columns.get(0);
	}

	@Override
	public @Nullable <T> T value() {
		assertSingleValueKey();

		return (T) values.get(columns.get(0));
	}

	@Override
	public @Nullable <T> T get(Column<T> column) {
		if (!values.containsKey(requireNonNull(column))) {
			throw new IllegalArgumentException("Column " + column + " is not part of key: " + definition.type());
		}

		return (T) values.get(column);
	}

	@Override
	public Builder copy() {
		return new DefaultKeyBuilder(this);
	}

	@Override
	public String toString() {
		return columns.stream()
						.map(attribute -> attribute.name() + ":" + values.get(attribute))
						.collect(joining(","));
	}

	/**
	 * Keys are equal if all attributes and their associated values are equal.
	 * Empty and null keys are only equal to themselves.
	 * @param object the object to check for equality
	 * @return true if object is equal to this key
	 */
	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof Entity.Key)) {
			return false;
		}
		Entity.Key entityKey = (Entity.Key) object;
		if (!present() || !entityKey.present()) {
			return false;
		}
		if (object instanceof CompositeColumnKey) {
			CompositeColumnKey otherKey = (CompositeColumnKey) object;
			if (columns.size() == 1 && otherKey.columns.size() == 1) {
				Column<?> column = columns.get(0);
				Column<?> otherColumn = otherKey.columns.get(0);

				return Objects.deepEquals(values.get(column), otherKey.values.get(otherColumn)) && column.equals(otherColumn);
			}

			return valuesEqual(otherKey);
		}
		if (object instanceof SingleColumnKey && columns.size() == 1) {
			SingleColumnKey singleColumnKey = (SingleColumnKey) object;
			Column<?> column = columns.get(0);

			return column.equals(singleColumnKey.column) && Objects.deepEquals(values.get(column), singleColumnKey.value);
		}

		return false;
	}

	/**
	 * @return a hash code based on the values of this key, for single integer keys the hash code is simply the key value,
	 * an array value hashing on its contents
	 */
	@Override
	public int hashCode() {
		if (hashCodeDirty) {
			cachedHashCode = computeHashCode();
			hashCodeDirty = false;
		}

		return cachedHashCode == null ? 0 : cachedHashCode;
	}

	@Override
	public boolean present() {
		if (hashCodeDirty) {
			cachedHashCode = computeHashCode();
			hashCodeDirty = false;
		}

		return cachedHashCode != null;
	}

	@Override
	public boolean present(Column<?> column) {
		return get(column) != null;
	}

	/**
	 * Computes the hash code of a key of the given columns, null if the key is not present: one with no columns, a single
	 * column holding null, or a column which is not nullable holding null. A single value hashes as a {@link SingleColumnKey}
	 * does, the key of more than one column on the sum of its values, an array on its contents.
	 * Shared with {@link DefaultEntity}, for the pseudo key of an entity without a primary key.
	 * @param definition the entity definition
	 * @param columns the key columns
	 * @param values provides the value of each column
	 * @return the hash code, null if the key is not present
	 */
	static @Nullable Integer computeHashCode(EntityDefinition definition, List<Column<?>> columns, Function<Column<?>, @Nullable Object> values) {
		if (columns.isEmpty()) {
			return null;
		}
		if (columns.size() == 1) {
			Object value = values.apply(columns.get(0));

			return value == null ? null : SingleColumnKey.computeHashCode(value);
		}
		int hash = 0;
		for (Column<?> column : columns) {
			Object value = values.apply(column);
			if (value == null) {
				if (!definition.columns().definition(column).nullable()) {
					return null;
				}
			}
			else {
				hash = hash + SingleColumnKey.computeHashCode(value);
			}
		}

		return hash;
	}

	private @Nullable Integer computeHashCode() {
		return computeHashCode(definition, columns, values::get);
	}

	private boolean valuesEqual(CompositeColumnKey key) {
		if (values.size() != key.values.size()) {
			return false;
		}
		for (Map.Entry<Column<?>, @Nullable Object> entry : values.entrySet()) {
			if (!key.values.containsKey(entry.getKey()) || !Objects.deepEquals(entry.getValue(), key.values.get(entry.getKey()))) {
				return false;
			}
		}

		return true;
	}

	private void assertSingleValueKey() {
		if (columns.isEmpty()) {
			throw new NoSuchElementException("Key contains no values");
		}
		if (columns.size() > 1) {
			throw new IllegalStateException("Key is a composite key");
		}
	}

	@Serial
	private void writeObject(ObjectOutputStream stream) throws IOException {
		EntitySerializer.serialize(this, stream);
	}

	@Serial
	private void readObject(ObjectInputStream stream) throws IOException, ClassNotFoundException {
		EntitySerializer.deserialize(this, stream);
	}
}
