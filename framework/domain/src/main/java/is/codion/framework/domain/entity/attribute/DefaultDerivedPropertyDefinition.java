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
package is.codion.framework.domain.entity.attribute;

import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.attribute.DerivedPropertyDefinition.DenormalizedBuilder.DenormalizedFromStep;
import is.codion.framework.domain.entity.attribute.DerivedPropertyDefinition.DenormalizedBuilder.DenormalizedUsingStep;
import is.codion.framework.domain.entity.attribute.DerivedPropertyDefinition.DerivedBuilder.DerivedFromStep;

import java.io.Serial;
import java.util.ArrayList;
import java.util.List;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;

final class DefaultDerivedPropertyDefinition<T> extends AbstractAttributeDefinition<T> implements DerivedPropertyDefinition<T> {

	@Serial
	private static final long serialVersionUID = 1;

	private final DerivedValue<T> value;
	private final List<Attribute<?>> sources;
	private final boolean cached;

	private DefaultDerivedPropertyDefinition(DefaultDerivedPropertyDefinitionBuilder<T, ?> builder) {
		super(builder);
		this.value = builder.derivedValue;
		this.sources = builder.sources;
		this.cached = builder.cached;
	}

	private DefaultDerivedPropertyDefinition(DefaultDenormalizedPropertyDefinitionBuilder<T, ?> builder) {
		super(builder);
		this.sources = singletonList(builder.source);
		this.value = builder.denormalizedValue;
		this.cached = false;
	}

	@Override
	public Property<T> attribute() {
		return (Property<T>) super.attribute();
	}

	@Override
	public DerivedValue<T> value() {
		return value;
	}

	@Override
	public List<Attribute<?>> sources() {
		return sources;
	}

	@Override
	public boolean cached() {
		return cached;
	}

	@Override
	public boolean derived() {
		return true;
	}

	static final class DefaultDerivedFromStep<T, B extends DerivedBuilder<T, B>> implements DerivedFromStep<T, B> {

		private final Property<T> property;

		DefaultDerivedFromStep(Property<T> property) {
			this.property = requireNonNull(property);
		}

		@Override
		public DerivedBuilder.DerivedWithStep<T, B> from(Attribute<?>... attributes) {
			return new DefaultDerivedWithStep<>(property, asList(attributes));
		}
	}

	static final class DefaultDerivedWithStep<T, B extends DerivedBuilder<T, B>>
					implements DerivedBuilder.DerivedWithStep<T, B> {

		private final Property<T> property;
		private final List<Attribute<?>> sources;

		private DefaultDerivedWithStep(Property<T> property, List<Attribute<?>> sources) {
			this.property = requireNonNull(property);
			this.sources = requireNonNull(sources);
		}

		@Override
		public DerivedBuilder<T, B> with(DerivedValue<? extends T> value) {
			//a derived value only supplies values, so one of a subtype supplies them as well
			return new DefaultDerivedPropertyDefinitionBuilder<>(property, sources, (DerivedValue<T>) requireNonNull(value));
		}
	}

	static final class DefaultDerivedPropertyDefinitionBuilder<T, B extends DerivedBuilder<T, B>>
					extends AbstractAttributeDefinitionBuilder<T, B> implements DerivedBuilder<T, B> {

		private final DerivedValue<T> derivedValue;
		private final List<Attribute<?>> sources;

		private boolean cached;

		DefaultDerivedPropertyDefinitionBuilder(Property<T> property,
																						List<Attribute<?>> sources,
																						DerivedValue<T> derivedValue) {
			super(property);
			this.derivedValue = requireNonNull(derivedValue);
			for (Attribute<?> sourceAttribute : sources) {
				if (!property.entityType().equals(sourceAttribute.entityType())) {
					throw new IllegalArgumentException("Source attribute " + sourceAttribute
									+ " must be from the same entity as the derived property: " + property);
				}
				if (property.equals(sourceAttribute)) {
					throw new IllegalArgumentException("Property can not be derived from itself: " + property);
				}
			}
			this.sources = unmodifiableList(new ArrayList<>(sources));
			this.cached = !sources.isEmpty();
		}

		@Override
		public B cached(boolean cached) {
			this.cached = cached;
			return self();
		}

		@Override
		public AttributeDefinition<T> build() {
			return new DefaultDerivedPropertyDefinition<>(this);
		}
	}

	static final class DefaultDenormalizedFromStep<T, B extends DenormalizedBuilder<T, B>> implements DenormalizedFromStep<T, B> {

		private final Property<T> property;

		DefaultDenormalizedFromStep(Property<T> property) {
			this.property = requireNonNull(property);
		}

		@Override
		public DenormalizedUsingStep<T, B> from(Attribute<Entity> source) {
			return new DefaultDenormalizedUsingStep<>(property, source);
		}
	}

	static final class DefaultDenormalizedUsingStep<T, B extends DenormalizedBuilder<T, B>> implements DenormalizedUsingStep<T, B> {

		private final Property<T> property;
		private final Attribute<Entity> source;

		private DefaultDenormalizedUsingStep(Property<T> property, Attribute<Entity> source) {
			this.property = requireNonNull(property);
			this.source = requireNonNull(source);
		}

		@Override
		public DenormalizedBuilder<T, B> using(Attribute<T> denormalized) {
			return new DefaultDenormalizedPropertyDefinitionBuilder<>(property, source, denormalized);
		}
	}

	static final class DefaultDenormalizedPropertyDefinitionBuilder<T, B extends DenormalizedBuilder<T, B>>
					extends AbstractAttributeDefinitionBuilder<T, B> implements DenormalizedBuilder<T, B> {

		private final Attribute<Entity> source;
		private final DenormalizedValue<T> denormalizedValue;

		DefaultDenormalizedPropertyDefinitionBuilder(Property<T> property,
																								 Attribute<Entity> source,
																								 Attribute<T> denormalized) {
			super(property);
			if (!property.entityType().equals(source.entityType())) {
				throw new IllegalArgumentException("Source attribute " + source
								+ " must be from the same entity as the denormalized property: " + property);
			}
			if (property.equals(source)) {
				throw new IllegalArgumentException("Property can not be denormalized from itself: " + property);
			}
			this.source = source;
			this.denormalizedValue = new DenormalizedValue<>(source, denormalized);
		}

		@Override
		public AttributeDefinition<T> build() {
			return new DefaultDerivedPropertyDefinition<>(this);
		}
	}
}
