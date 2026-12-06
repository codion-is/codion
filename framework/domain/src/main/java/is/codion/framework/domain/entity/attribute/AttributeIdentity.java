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
 * Copyright (c) 2020 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity.attribute;

import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Attribute.DataType;

import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.temporal.Temporal;
import java.util.Objects;

import static is.codion.common.utilities.Text.nullOrEmpty;
import static java.util.Objects.requireNonNull;

/**
 * The identity shared by the three kinds of attribute: the name, the entity type and the {@link DataType},
 * equal by name and entity type.
 * @param <T> the attribute value type
 */
final class AttributeIdentity<T> implements Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private final String name;
	private final DefaultDataType<T> type;
	private final int hashCode;

	AttributeIdentity(String name, Class<T> type, EntityType entityType) {
		if (nullOrEmpty(name)) {
			throw new IllegalArgumentException("name must be a non-empty string");
		}
		this.name = name;
		this.type = new DefaultDataType<>(requireNonNull(entityType), requireNonNull(type));
		this.hashCode = Objects.hash(name, entityType);
	}

	DataType<T> type() {
		return type;
	}

	String name() {
		return name;
	}

	EntityType entityType() {
		return type.entityType;
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof AttributeIdentity)) {
			return false;
		}
		AttributeIdentity<?> that = (AttributeIdentity<?>) object;

		return hashCode == that.hashCode && name.equals(that.name) && type.entityType.equals(that.type.entityType);
	}

	@Override
	public int hashCode() {
		return hashCode;
	}

	@Override
	public String toString() {
		return type.entityType.name() + "." + name;
	}

	final class DefaultDataType<T> implements DataType<T>, Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		private final EntityType entityType;
		private final Class<T> type;

		private DefaultDataType(EntityType entityType, Class<T> type) {
			this.entityType = entityType;
			this.type = type;
		}

		@Override
		public Class<T> get() {
			return type;
		}

		@Override
		public @Nullable T validate(@Nullable T value) {
			if (value != null && type != value.getClass() && !type.isAssignableFrom(value.getClass())) {
				throw new IllegalArgumentException("Value of type " + type +
								" expected for attribute " + AttributeIdentity.this + ", got: " + value.getClass());
			}

			return value;
		}

		@Override
		public boolean isNumeric() {
			return Number.class.isAssignableFrom(type);
		}

		@Override
		public boolean isTemporal() {
			return Temporal.class.isAssignableFrom(type);
		}

		@Override
		public boolean isLocalDate() {
			return isType(LocalDate.class);
		}

		@Override
		public boolean isLocalDateTime() {
			return isType(LocalDateTime.class);
		}

		@Override
		public boolean isLocalTime() {
			return isType(LocalTime.class);
		}

		@Override
		public boolean isOffsetDateTime() {
			return isType(OffsetDateTime.class);
		}

		@Override
		public boolean isInstant() {
			return isType(Instant.class);
		}

		@Override
		public boolean isCharacter() {
			return isType(Character.class);
		}

		@Override
		public boolean isString() {
			return isType(String.class);
		}

		@Override
		public boolean isLong() {
			return isType(Long.class);
		}

		@Override
		public boolean isInteger() {
			return isType(Integer.class);
		}

		@Override
		public boolean isBigInteger() {
			return isType(BigInteger.class);
		}

		@Override
		public boolean isShort() {
			return isType(Short.class);
		}

		@Override
		public boolean isDouble() {
			return isType(Double.class);
		}

		@Override
		public boolean isBigDecimal() {
			return isType(BigDecimal.class);
		}

		@Override
		public boolean isDecimal() {
			return isDouble() || isBigDecimal();
		}

		@Override
		public boolean isBoolean() {
			return isType(Boolean.class);
		}

		@Override
		public boolean isByteArray() {
			return isType(byte[].class);
		}

		@Override
		public boolean isEnum() {
			return type.isEnum();
		}

		@Override
		public boolean isEntity() {
			return isType(Entity.class);
		}

		private boolean isType(Class<?> type) {
			return this.type.equals(type);
		}
	}
}
