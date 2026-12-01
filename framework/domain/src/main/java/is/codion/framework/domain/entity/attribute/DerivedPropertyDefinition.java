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
 * Copyright (c) 2023 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity.attribute;

import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.attribute.DefaultDerivedPropertyDefinition.DefaultDenormalizedFromStep;
import is.codion.framework.domain.entity.attribute.DefaultDerivedPropertyDefinition.DefaultDenormalizedPropertyDefinitionBuilder;
import is.codion.framework.domain.entity.attribute.DefaultDerivedPropertyDefinition.DefaultDenormalizedUsingStep;
import is.codion.framework.domain.entity.attribute.DefaultDerivedPropertyDefinition.DefaultDerivedFromStep;
import is.codion.framework.domain.entity.attribute.DefaultDerivedPropertyDefinition.DefaultDerivedPropertyDefinitionBuilder;
import is.codion.framework.domain.entity.attribute.DefaultDerivedPropertyDefinition.DefaultDerivedWithStep;

import java.util.List;

/**
 * A definition for a {@link Property} which value is derived from the values of one or more attributes,
 * defined via {@link Property.PropertyDefiner#derived()}, or taken from a referenced entity, via
 * {@link Property.PropertyDefiner#denormalized()}.
 * <p>
 * DerivedAttributeDefinition extends {@link AttributeDefinition} and configures attributes
 * that compute their values from other attributes within the same entity or from related entities.
 * These attributes provide calculated fields, formatting, aggregation, and other computed values.
 * <p>
 * Derived attributes can be cached for performance or computed on-demand:
 * {@snippet class = "is.codion.demos.chinook.javadoc.DerivedPropertyDefinitionSnippets" region = "usage":
 * interface Employee { // @start region=usage
 *   EntityType TYPE = DOMAIN.entityType("chinook.employee");
 *
 *   Column<Long> ID = TYPE.longColumn("id");
 *   Column<String> FIRSTNAME = TYPE.stringColumn("firstname");
 *   Column<String> LASTNAME = TYPE.stringColumn("lastname");
 *   Column<LocalDate> HIREDATE = TYPE.localDateColumn("hiredate");
 *
 *   // Derived attributes
 *   Property<String> NAME = TYPE.stringProperty("name");
 *   Property<Integer> YEARS_EMPLOYED = TYPE.integerProperty("years_employed");
 * }
 *
 * EntityDefinition employee() {
 *   return Employee.TYPE.as()
 *           .attributes(
 *                   Employee.ID.as()
 *                           .primaryKey(),
 *                   Employee.FIRSTNAME.as()
 *                           .column()
 *                           .caption("First name"),
 *                   Employee.LASTNAME.as()
 *                           .column()
 *                           .caption("Last name"),
 *                   Employee.HIREDATE.as()
 *                           .column()
 *                           .caption("Hire date"),
 *
 *                   // Simple derived attribute (cached by default)
 *                   Employee.NAME.as()
 *                           .derived()
 *                           .from(Employee.FIRSTNAME, Employee.LASTNAME)
 *                           .with(values -> values.optional(Employee.FIRSTNAME).orElse("") + " " +
 *                                   values.optional(Employee.LASTNAME).orElse(""))
 *                           .caption("Name"),
 *
 *                   // Time-dependent derived attribute (not cached)
 *                   Employee.YEARS_EMPLOYED.as()
 *                           .derived()
 *                           .from(Employee.HIREDATE)
 *                           .with(values -> values.optional(Employee.HIREDATE)
 *                                   .map(hireDate -> Period.between(hireDate, LocalDate.now()).getYears())
 *                                   .orElse(null))
 *                           .cached(false) // Changes over time
 *                           .caption("Years employed"))
 *           .build();
 * }
 *
 * void employees(Entities entities) {
 *   // Usage
 *   Entity employee = entities.entity(Employee.TYPE)
 *           .with(Employee.FIRSTNAME, "Jane")
 *           .with(Employee.LASTNAME, "Peacock")
 *           .with(Employee.HIREDATE, LocalDate.of(2002, 4, 1))
 *           .build();
 *
 *   // Derived values are computed automatically
 *   String name = employee.get(Employee.NAME);                     // "Jane Peacock" (cached)
 *   Integer yearsEmployed = employee.get(Employee.YEARS_EMPLOYED); // Computed on each access
 *
 *   // Modifying source attributes updates derived values
 *   employee.set(Employee.LASTNAME, "Park");
 *   String newName = employee.get(Employee.NAME);                  // "Jane Park"
 * } // @end}
 * @param <T> the underlying type
 * @see DerivedValue
 * @see #sources()
 * @see #cached()
 */
public sealed interface DerivedPropertyDefinition<T> extends AttributeDefinition<T> permits DefaultDerivedPropertyDefinition {

	@Override
	Property<T> attribute();

	/**
	 * @return the source attributes this attribute derives from.
	 */
	List<Attribute<?>> sources();

	/**
	 * @return the derived value
	 */
	DerivedValue<T> value();

	/**
	 * Note that cached attribute values are included when an entity is serialized.
	 * @return true if the value of this derived attribute is cached, false if computed on each access
	 */
	boolean cached();

	/**
	 * Builds a derived AttributeDefinition instance
	 * @param <T> the attribute value type
	 * @param <B> the builder type
	 */
	sealed interface DerivedBuilder<T, B extends DerivedBuilder<T, B>>
					extends AttributeDefinition.Builder<T, B>
					permits DefaultDerivedPropertyDefinitionBuilder {

		/**
		 * Default true unless no source attributes are specified or this is a denormalized attribute.
		 * Note that cached attribute values are included when an entity is serialized.
		 * @param cached true if the value of this derived attribute should be cached, false if it should be computed on each access
		 * @return this builder instance
		 */
		B cached(boolean cached);

		/**
		 * The first step in building a {@link DerivedPropertyDefinition}
		 * @param <T> the attribute value type
		 * @param <B> the builder type
		 */
		sealed interface DerivedFromStep<T, B extends DerivedBuilder<T, B>> permits DefaultDerivedFromStep {

			/**
			 * @param attributes the attributes to derive the value from
			 * @return a {@link DerivedWithStep} instance
			 */
			DerivedWithStep<T, B> from(Attribute<?>... attributes);
		}

		/**
		 * The second step in building a {@link DerivedPropertyDefinition}
		 * @param <T> the attribute value type
		 * @param <B> the builder type
		 */
		sealed interface DerivedWithStep<T, B extends DerivedBuilder<T, B>> permits DefaultDerivedWithStep {

			/**
			 * @param value a {@link DerivedValue} instance responsible for providing the derived value
			 * @return a {@link DerivedBuilder} instance
			 */
			DerivedBuilder<T, B> with(DerivedValue<? extends T> value);
		}
	}

	/**
	 * Builds a denormalized AttributeDefinition instance
	 * @param <T> the attribute value type
	 * @param <B> the builder type
	 */
	sealed interface DenormalizedBuilder<T, B extends DenormalizedBuilder<T, B>>
					extends AttributeDefinition.Builder<T, B>
					permits DefaultDenormalizedPropertyDefinitionBuilder {

		/**
		 * The first step in building a denormalized attribute
		 * @param <T> the attribute value type
		 * @param <B> the builder type
		 */
		sealed interface DenormalizedFromStep<T, B extends DenormalizedBuilder<T, B>> permits DefaultDenormalizedFromStep {

			/**
			 * @param source the source attribute to denormalize from
			 * @return a {@link DenormalizedUsingStep} instance
			 */
			DenormalizedUsingStep<T, B> from(Attribute<Entity> source);
		}

		/**
		 * The second step in building a denormalized attribute
		 * @param <T> the attribute value type
		 * @param <B> the builder type
		 */
		sealed interface DenormalizedUsingStep<T, B extends DenormalizedBuilder<T, B>> permits DefaultDenormalizedUsingStep {

			/**
			 * @param denormalized the denormalized attribute
			 * @return a {@link DenormalizedBuilder} instance
			 */
			DenormalizedBuilder<T, B> using(Attribute<T> denormalized);
		}
	}
}
