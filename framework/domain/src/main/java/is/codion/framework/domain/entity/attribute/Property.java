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

import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.DefaultProperty.DefaultPropertyDefiner;
import is.codion.framework.domain.entity.attribute.DerivedAttributeDefinition.DenormalizedBuilder;
import is.codion.framework.domain.entity.attribute.DerivedAttributeDefinition.DerivedBuilder;

/**
 * An {@link Attribute} which is neither a {@link Column} nor a {@link ForeignKey}: a value the entity holds
 * which its table does not.
 * <p>
 * A property is defined as one of three kinds:
 * <ul>
 * <li>{@link PropertyDefiner#property()}, a value the entity carries along, never selected nor written,
 * see {@link TransientAttributeDefinition}
 * <li>{@link PropertyDefiner#derived()}, a value derived from other attributes of the entity,
 * see {@link DerivedAttributeDefinition}
 * <li>{@link PropertyDefiner#denormalized()}, a value taken from a referenced entity
 * </ul>
 * <p>
 * Note that property names are case-sensitive and properties are equal if their names and entity types are equal,
 * the value type not factoring into equality. A property is never equal to a column or a foreign key.
 * @param <T> the property value type
 * @see EntityType#property(String, Class)
 * @see #as()
 */
public sealed interface Property<T> extends Attribute<T> permits DefaultProperty {

	/**
	 * @return a {@link PropertyDefiner} for this property
	 */
	PropertyDefiner<T> as();

	/**
	 * Returns an {@link AttributeDefinition.Builder} for this property, configured by the given template.
	 * <p>The template is applied first, any subsequent configuration overriding it.
	 * @param template the property template
	 * @return a {@link AttributeDefinition.Builder} configured by the given template
	 */
	AttributeDefinition.Builder<T, ?> as(PropertyTemplate<T> template);

	/**
	 * Creates a new {@link Property}, associated with the given entityType.
	 * <p>Used by {@link EntityType}, applications use {@link EntityType#property(String, Class)}.
	 * @param entityType the entityType owning this property
	 * @param name the property name
	 * @param type the class representing the property value type
	 * @param <T> the property type
	 * @return a new {@link Property}
	 */
	static <T> Property<T> property(EntityType entityType, String name, Class<T> type) {
		return new DefaultProperty<>(name, type, entityType);
	}

	/**
	 * Provides {@link AttributeDefinition.Builder} instances for a property.
	 * @param <T> the property type
	 */
	sealed interface PropertyDefiner<T> permits DefaultPropertyDefiner {

		/**
		 * Creates a new {@link TransientAttributeDefinition.Builder} instance, for a value the entity carries along,
		 * never selected nor written.
		 * @param <B> the builder type
		 * @return a new {@link TransientAttributeDefinition.Builder}
		 */
		<B extends TransientAttributeDefinition.Builder<T, B>> TransientAttributeDefinition.Builder<T, B> property();

		/**
		 * Instantiates a {@link DenormalizedBuilder.DenormalizedFromStep} instance, for a value taken from
		 * an attribute of a referenced {@link Entity}.
		 * @param <B> the builder type
		 * @return a new {@link DenormalizedBuilder.DenormalizedFromStep}
		 */
		<B extends DenormalizedBuilder<T, B>> DenormalizedBuilder.DenormalizedFromStep<T, B> denormalized();

		/**
		 * Instantiates a {@link DerivedBuilder.DerivedFromStep} instance, for a value derived from zero or more
		 * source attributes.
		 * @param <B> the builder type
		 * @return a new {@link DerivedBuilder.DerivedFromStep}
		 */
		<B extends DerivedBuilder<T, B>> DerivedBuilder.DerivedFromStep<T, B> derived();
	}
}
