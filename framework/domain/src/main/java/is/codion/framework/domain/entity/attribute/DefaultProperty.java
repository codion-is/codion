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
 * Copyright (c) 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity.attribute;

import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.DefaultDerivedAttributeDefinition.DefaultDenormalizedFromStep;
import is.codion.framework.domain.entity.attribute.DefaultDerivedAttributeDefinition.DefaultDerivedFromStep;
import is.codion.framework.domain.entity.attribute.DefaultTransientAttributeDefinition.DefaultTransientAttributeDefinitionBuilder;
import is.codion.framework.domain.entity.attribute.DerivedAttributeDefinition.DenormalizedBuilder;
import is.codion.framework.domain.entity.attribute.DerivedAttributeDefinition.DerivedBuilder;

import java.io.Serial;
import java.io.Serializable;

import static java.util.Objects.requireNonNull;

final class DefaultProperty<T> implements Property<T>, Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private final AttributeIdentity<T> identity;

	DefaultProperty(String name, Class<T> type, EntityType entityType) {
		this.identity = new AttributeIdentity<>(name, type, entityType);
	}

	@Override
	public PropertyDefiner<T> as() {
		return new DefaultPropertyDefiner<>(this);
	}

	@Override
	public AttributeDefinition.Builder<T, ?> as(PropertyTemplate<T> template) {
		return requireNonNull(template).apply(this);
	}

	@Override
	public DataType<T> type() {
		return identity.type();
	}

	@Override
	public String name() {
		return identity.name();
	}

	@Override
	public EntityType entityType() {
		return identity.entityType();
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof DefaultProperty)) {
			return false;
		}
		DefaultProperty<?> that = (DefaultProperty<?>) object;

		return identity.equals(that.identity);
	}

	@Override
	public int hashCode() {
		return identity.hashCode();
	}

	@Override
	public String toString() {
		return identity.toString();
	}

	static final class DefaultPropertyDefiner<T> implements PropertyDefiner<T> {

		private final Property<T> property;

		private DefaultPropertyDefiner(Property<T> property) {
			this.property = property;
		}

		@Override
		public <B extends TransientAttributeDefinition.Builder<T, B>> TransientAttributeDefinition.Builder<T, B> property() {
			return new DefaultTransientAttributeDefinitionBuilder<>(property);
		}

		@Override
		public <B extends DenormalizedBuilder<T, B>> DenormalizedBuilder.DenormalizedFromStep<T, B> denormalized() {
			return new DefaultDenormalizedFromStep<>(property);
		}

		@Override
		public <B extends DerivedBuilder<T, B>> DerivedBuilder.DerivedFromStep<T, B> derived() {
			return new DefaultDerivedFromStep<>(property);
		}
	}
}
