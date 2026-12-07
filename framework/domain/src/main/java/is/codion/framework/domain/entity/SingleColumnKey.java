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
 * Copyright (c) 2025 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity;

import is.codion.framework.domain.entity.attribute.Column;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serial;
import java.io.Serializable;
import java.util.Arrays;
import java.util.Collection;
import java.util.Objects;

import static java.util.Collections.singletonList;

final class SingleColumnKey implements Entity.Key, Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	EntityDefinition definition;
	@Nullable Object value;
	Column<?> column;
	boolean primaryKey;
	int hashCode;

	SingleColumnKey(EntityDefinition definition, Column<?> column, @Nullable Object value, boolean primaryKey) {
		this.definition = definition;
		this.column = column;
		this.value = value;
		this.primaryKey = primaryKey;
		this.hashCode = computeHashCode(value);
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
		return singletonList(column);
	}

	@Override
	public boolean primary() {
		return primaryKey;
	}

	@Override
	public boolean present() {
		return value != null;
	}

	@Override
	public boolean present(Column<?> column) {
		validate(column);

		return present();
	}

	@Override
	public <T> Column<T> column() {
		return (Column<T>) column;
	}

	@Override
	public <T> @Nullable T value() {
		return (T) value;
	}

	@Override
	public <T> @Nullable T get(Column<T> column) {
		validate(column);

		return (T) value;
	}

	@Override
	public Builder copy() {
		return new DefaultKeyBuilder(this);
	}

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
		if (object instanceof SingleColumnKey) {
			SingleColumnKey that = (SingleColumnKey) object;

			return Objects.deepEquals(value, that.value) && Objects.equals(column, that.column);
		}
		if (object instanceof CompositeColumnKey) {
			CompositeColumnKey that = (CompositeColumnKey) object;

			return that.columns.size() == 1 && column.equals(that.column()) && Objects.deepEquals(value, that.value());
		}

		return false;
	}

	@Override
	public int hashCode() {
		return hashCode;
	}

	/**
	 * Used by {@code CompositeColumnKey.computeHashCode()} for each value: a single-column key hashes on its value
	 * alone (the integer value directly for integer keys), since {@code key.copy()} converts a single-column composite
	 * key to a {@link SingleColumnKey} and the two must agree - equal keys must have equal hash codes. An array hashes
	 * on its contents, as {@link Objects#deepEquals(Object, Object)} compares it.
	 * @param value the key value
	 * @return the hash code for the given single-column key value
	 */
	static int computeHashCode(@Nullable Object value) {
		if (value == null) {
			return 0;
		}

		return value.getClass().isArray() ? Arrays.deepHashCode(new Object[] {value}) : value.hashCode();
	}

	@Override
	public String toString() {
		return column.name() + ":" + value;
	}

	private void validate(Column<?> column) {
		if (!column.equals(this.column)) {
			throw new IllegalArgumentException("Column " + column + " is not part of key: " + definition.type());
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
