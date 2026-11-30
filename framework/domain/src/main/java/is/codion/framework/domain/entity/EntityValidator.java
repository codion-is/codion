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
package is.codion.framework.domain.entity;

import is.codion.common.utilities.property.PropertyValue;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.AttributeDefinition;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKeyDefinition;
import is.codion.framework.domain.entity.attribute.ValueAttributeDefinition;
import is.codion.framework.domain.entity.exception.AttributeValidationException;
import is.codion.framework.domain.entity.exception.EntityValidationException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static is.codion.common.utilities.Configuration.booleanValue;
import static java.util.Objects.requireNonNull;

/**
 * Responsible for providing validation for entities.
 * <p>
 * Entity validators enforce business rules and data integrity constraints beyond basic database constraints.
 * They validate entity values before insert/update operations and can provide context-aware validation
 * that considers the entity's current state and relationships.
 * <p>
 * Custom validators can be implemented for complex business logic:
 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityValidatorSnippets" region = "usage":
 * // Custom validator for Customer entity // @start region=usage
 * class CustomerValidator implements EntityValidator {
 *
 *   @Override
 *   public void validate(Entity customer, Attribute<?> attribute) throws AttributeValidationException {
 *     // Start with super.validate(), which performs null validation
 *     EntityValidator.super.validate(customer, attribute);
 *     // Validate email format
 *     if (attribute.equals(Customer.EMAIL)) {
 *       String email = customer.get(Customer.EMAIL);
 *       // Email is non-null, since super.validate() checks that
 *       if (!isValidEmail(email)) {
 *         throw new AttributeValidationException(Customer.EMAIL, email, "Invalid email format");
 *       }
 *     }
 *   }
 *
 *   private static boolean isValidEmail(String email) {
 *     return email.contains("@") && email.contains(".");
 *   }
 * }
 *
 * // Usage in domain definition
 * Customer.TYPE.as()
 *         .attributes(
 *                 Customer.ID.as()
 *                         .primaryKey(),
 *                 Customer.EMAIL.as()
 *                         .column()
 *                         .caption("Email")
 *                         .nullable(false))
 *         .validator(new CustomerValidator())
 *         .build(); // @end}
 * <p>The validator of an entity definition must be serializable where clients fetch the entity definitions
 * from a server, see {@link EntityDefinition.Builder}.
 * @see EntityDefinition.Builder#validator(EntityValidator)
 * @see EntityValidationException
 */
public interface EntityValidator {

	/**
	 * Specifies whether the default validator performs strict validation or not.
	 * By default, all non-read-only attribute values are validated if the entity
	 * is being inserted (as in, when it does not exist according to {@link Entity#exists()}).
	 * If the entity exists and is being updated, only modified values are validated by default.
	 * With strict validation enabled all values are always validated, regardless of whether the entity exists or not
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 */
	PropertyValue<Boolean> STRICT_VALIDATION = booleanValue("codion.domain.strictValidation", false);

	/**
	 * Returns true if the value based on the given attribute accepts a null value for the given entity,
	 * by default this method simply returns the nullable state of the underlying attribute.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityValidatorSnippets" region = "nullable":
	 * // Context-aware nullable validation // @start region=nullable
	 * class CustomerValidator implements EntityValidator {
	 *
	 *   @Override
	 *   public boolean nullable(Entity customer, Attribute<?> attribute) {
	 *     // Normally nullable, but not for customers in the USA
	 *     if (attribute.equals(Customer.STATE)) {
	 *       return !"USA".equals(customer.get(Customer.COUNTRY));
	 *     }
	 *
	 *     // Use default nullable behavior for other attributes
	 *     return EntityValidator.super.nullable(customer, attribute);
	 *   }
	 * }
	 *
	 * // Usage during validation
	 * EntityValidator validator = new CustomerValidator();
	 *
	 * Entity customer = entities.entity(Customer.TYPE)
	 *         .with(Customer.COUNTRY, "USA")
	 *         .build(); // No state
	 *
	 * boolean nullable = validator.nullable(customer, Customer.STATE); // false // @end}
	 * @param entity the entity being validated
	 * @param attribute the attribute
	 * @return true if the attribute is non-value based or accepts a null value
	 * @see ValueAttributeDefinition#nullable()
	 */
	default boolean nullable(Entity entity, Attribute<?> attribute) {
		AttributeDefinition<?> definition = requireNonNull(entity).definition().attributes().definition(attribute);
		if (definition instanceof ValueAttributeDefinition<?>) {
			return ((ValueAttributeDefinition<?>) definition).nullable();
		}
		else if (attribute instanceof ForeignKey) {
			return ((ForeignKey) attribute).references().stream()
							.map(ForeignKey.Reference::column)
							.map(entity.definition().columns()::definition)
							.anyMatch(ValueAttributeDefinition::nullable);
		}

		return true;
	}

	/**
	 * Returns true if the given entity contains only valid values according to this validator.
	 * @param entity the entity
	 * @return true if the given entity contains only valid values
	 */
	default boolean valid(Entity entity) {
		try {
			validate(entity);
			return true;
		}
		catch (EntityValidationException e) {
			return false;
		}
	}

	/**
	 * Checks if the values in the given entity are valid.
	 * Note that by default, if the entity instance does not exist according to
	 * {@link Entity#exists()} all values are validated, otherwise only modified values are validated.
	 * Use the {@link #STRICT_VALIDATION} configuration value to change the default behaviour
	 * or override {@link #strict()} in order to configure the strictness of a specific instance.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityValidatorSnippets" region = "validate":
	 * // Validation during entity lifecycle // @start region=validate
	 * Entity customer = entities.entity(Customer.TYPE)
	 *         .with(Customer.FIRSTNAME, "John")
	 *         .with(Customer.LASTNAME, "Doe")
	 *         .with(Customer.EMAIL, "invalid-email") // Invalid format
	 *         .build();
	 *
	 * EntityValidator validator = entities.definition(Customer.TYPE).validator();
	 *
	 * try {
	 *   validator.validate(customer);
	 *   // Validation passed
	 *   connection.insert(customer);
	 * }
	 * catch (EntityValidationException e) {
	 *   // Handle validation error
	 *   System.err.println("Validation failed " + e.getMessage());
	 * }
	 *
	 * // Check if entity is valid without throwing exception
	 * if (validator.valid(customer)) {
	 *   connection.insert(customer);
	 * }
	 * else {
	 *   // Handle invalid entity
	 * } // @end}
	 * @param entity the entity
	 * @throws EntityValidationException in case of one or more invalid values
	 * @see #strict()
	 */
	default void validate(Entity entity) throws EntityValidationException {
		List<Attribute<?>> attributes = requireNonNull(entity).definition().attributes().get().stream()
						.filter(attribute -> validated(entity, attribute))
						.collect(Collectors.toList());
		Collection<AttributeValidationException> invalid = new ArrayList<>();
		for (Attribute<?> attribute : attributes) {
			try {
				validate(entity, attribute);
			}
			catch (AttributeValidationException e) {
				invalid.add(e);
			}
		}
		if (!invalid.isEmpty()) {
			throw new EntityValidationException(invalid);
		}
	}

	/**
	 * Checks if the value associated with the given attribute is valid, throws an {@link AttributeValidationException} if not
	 * @param entity the entity to validate
	 * @param attribute the attribute the value is associated with
	 * @throws AttributeValidationException if the given value is not valid for the given attribute
	 */
	default void validate(Entity entity, Attribute<?> attribute) throws AttributeValidationException {
		AttributeDefinition<?> definition = requireNonNull(entity).definition().attributes().definition(attribute);
		if (definition instanceof ValueAttributeDefinition<?>) {
			((ValueAttributeDefinition<?>) definition).validate(entity, nullable(entity, attribute));
		}
		else if (definition instanceof ForeignKeyDefinition) {
			((ForeignKeyDefinition) definition).validate(entity, nullable(entity, attribute));
		}
	}

	/**
	 * <p>Returns a warning for the value associated with the given attribute, a soft constraint.
	 * <p>Where {@link #validate(Entity, Attribute)} rejects a value the entity may not carry, this reports one it may
	 * carry but probably should not, an unusually large measurement or an out-of-season record for example.
	 * A warning blocks nothing: insert and update proceed and {@link #valid(Entity)} stays true, the warning
	 * only shown to whoever is looking at the value.
	 * <p>Called whenever the entity is revalidated, which is on every value change, so keep implementations cheap.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityValidatorSnippets" region = "warning":
	 * class TrackValidator implements EntityValidator { // @start region=warning
	 *
	 *   private static final int HOUR_MS = 3_600_000;
	 *
	 *   @Override
	 *   public Optional<String> warning(Entity track, Attribute<?> attribute) {
	 *     if (attribute.equals(Track.MILLISECONDS)) {
	 *       Integer milliseconds = track.get(Track.MILLISECONDS);
	 *       if (milliseconds != null && milliseconds > HOUR_MS) {
	 *         return Optional.of("Unusually long for a track - is this a whole album?");
	 *       }
	 *     }
	 *
	 *     return EntityValidator.super.warning(track, attribute);
	 *   }
	 * } // @end}
	 * @param entity the entity being validated
	 * @param attribute the attribute
	 * @return a warning for the value, or an empty {@link Optional} if there is nothing to say
	 */
	default Optional<String> warning(Entity entity, Attribute<?> attribute) {
		requireNonNull(entity);
		requireNonNull(attribute);

		return Optional.empty();
	}

	/**
	 * Specifies whether the given attribute should be validated. A derived attribute is not, nor is a read-only column
	 * or a foreign key all of whose columns are read-only, none of them being set by the one editing the entity.
	 * Of the others, all are validated when the entity does not exist, see {@link Entity#exists()}, and the
	 * modified ones when it does, or all of them, see {@link #strict()}.
	 * @param entity the entity
	 * @param attribute the attribute
	 * @return true if the value of the given attribute should be validated
	 * @see #strict()
	 */
	default boolean validated(Entity entity, Attribute<?> attribute) {
		AttributeDefinition<?> definition = requireNonNull(entity).definition().attributes().definition(attribute);
		if (definition.derived()) {
			return false;
		}
		if (definition instanceof ColumnDefinition && ((ColumnDefinition<?>) definition).readOnly()) {
			return false;
		}
		if (definition instanceof ForeignKeyDefinition && ((ForeignKeyDefinition) definition).references().stream()
						.map(reference -> entity.definition().columns().definition(reference.column()))
						.allMatch(ColumnDefinition::readOnly)) {
			return false;
		}
		if (!entity.exists()) {
			// validate all values when inserting
			return true;
		}

		// only validate modified values when updating
		return entity.modified(definition.attribute()) || strict();
	}

	/**
	 * <p>Specifies whether this validator performs strict validation or not.
	 * By default, all non-read-only attribute values are validated if the entity
	 * is being inserted (as in, when it does not exist according to {@link Entity#exists()}).
	 * If the entity exists and is being updated, only modified values are validated by default.
	 * <p>With strict validation enabled all values are always validated, regardless of whether the entity exists or not.
	 * <p>The default implementation simply returns the value of {@link #STRICT_VALIDATION}, override to specify
	 * validator specific strictness.
	 * @return true if strict validation is enabled
	 * @see #STRICT_VALIDATION
	 */
	default boolean strict() {
		return STRICT_VALIDATION.getOrThrow();
	}
}
