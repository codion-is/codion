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

import is.codion.common.utilities.property.PropertyValue;
import is.codion.framework.domain.entity.DefaultEntityDefinition.DefaultAttributes;
import is.codion.framework.domain.entity.DefaultEntityDefinition.DefaultAttributesStep;
import is.codion.framework.domain.entity.DefaultEntityDefinition.DefaultBuilder;
import is.codion.framework.domain.entity.DefaultEntityDefinition.DefaultColumns;
import is.codion.framework.domain.entity.DefaultEntityDefinition.DefaultForeignKeys;
import is.codion.framework.domain.entity.DefaultEntityDefinition.DefaultPrimaryKey;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.AttributeDefinition;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKeyDefinition;
import is.codion.framework.domain.entity.attribute.Property;
import is.codion.framework.domain.entity.condition.ConditionString;
import is.codion.framework.domain.entity.condition.ConditionType;
import is.codion.framework.domain.entity.query.EntitySelectQuery;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

import static is.codion.common.utilities.Configuration.booleanValue;

/**
 * Specifies an entity definition, encapsulating the metadata for an entity type.
 * <p>
 * An EntityDefinition contains all information about an entity's structure including:
 * <ul>
 *   <li>The underlying table name and database mapping
 *   <li>All attributes (columns, foreign keys and properties)
 *   <li>Primary key definition
 *   <li>Validation rules and behavior settings
 *   <li>Display properties (caption, description, ordering)
 * </ul>
 * <p>
 * Entity definitions are typically created using the builder pattern during domain initialization:
 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityDefinitionSnippets" region = "usage":
 * // Define entity types // @start region=usage
 * interface Genre {
 *   EntityType TYPE = DOMAIN.entityType("chinook.genre");
 *
 *   Column<Long> ID = TYPE.longColumn("id");
 *   Column<String> NAME = TYPE.stringColumn("name");
 * }
 *
 * // Define the entity structure
 * EntityDefinition genre() {
 *   return Genre.TYPE.as()
 *           .attributes(
 *                   Genre.ID.as()
 *                           .primaryKey(),
 *                   Genre.NAME.as()
 *                           .column()
 *                           .caption("Name")
 *                           .nullable(false)
 *                           .maximumLength(120))
 *           .caption("Genres")
 *           .orderBy(ascending(Genre.NAME))
 *           .formatter(Genre.NAME)
 *           .smallDataset(true)
 *           .build();
 * } // @end}
 * <p>
 * A definition a client receives from a server comes without what the server alone uses: the table names,
 * the select query, the condition strings and the optimistic locking setting, and for its columns the names,
 * expressions, converters and generators. The methods providing these throw {@link IllegalStateException}
 * in such a definition.
 * @see EntityType#as()
 * @see Builder
 */
public sealed interface EntityDefinition permits DefaultEntityDefinition {

	/**
	 * Specifies whether optimistic locking should be enabled by default for entities.
	 * This is the per-entity default; the connection-level switch is the separate
	 * {@code codion.db.optimisticLocking} property on {@code LocalEntityConnection}.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	PropertyValue<Boolean> OPTIMISTIC_LOCKING = booleanValue("codion.domain.optimisticLocking", true);

	/**
	 * @return the entity type
	 */
	EntityType type();

	/**
	 * @return the name of the underlying table, with schema prefix if applicable
	 * @throws IllegalStateException in case this definition was received from a server
	 */
	String table();

	/**
	 * Returns the {@link ConditionString} associated with the given type
	 * @param conditionType the condition type
	 * @return the {@link ConditionString} associated with the given {@link ConditionType}
	 * @throws IllegalArgumentException in case no {@link ConditionString} is associated with the given {@link ConditionType}
	 * @throws IllegalStateException in case this definition was received from a server
	 * @see EntityDefinition.Builder#condition(ConditionType, ConditionString)
	 */
	ConditionString condition(ConditionType conditionType);

	/**
	 * @return the validator for this entity type
	 */
	EntityValidator validator();

	/**
	 * The default exists predicate returns true if the entity has a non-null original primary key,
	 * which is a best-guess about an entity existing in a database.
	 * @return the predicate to use to check if an entity of this type exists in the database
	 */
	Predicate<Entity> exists();

	/**
	 * Returns the caption, resolved in the following order of precedence:
	 * <ol>
	 *   <li>the caption specified via {@link Builder#caption(String)}, if any
	 *   <li>the caption from the entity resource bundle, if a matching key is available
	 *   <li>the entity type name ({@link EntityType#name()})
	 * </ol>
	 * @return the caption to use when presenting entities of this type
	 * @see Builder#caption(String)
	 * @see Builder#captionResource(String)
	 */
	String caption();

	/**
	 * Returns the description, resolved in the following order of precedence:
	 * <ol>
	 *   <li>the description specified via {@link Builder#description(String)}, if any
	 *   <li>the description from the entity resource bundle, if a matching key is available
	 * </ol>
	 * @return the entity description, an empty Optional if none is available
	 * @see Builder#description(String)
	 * @see Builder#descriptionResource(String)
	 */
	Optional<String> description();

	/**
	 * @return true if the underlying table is small enough for displaying the contents in a combo box
	 */
	boolean smallDataset();

	/**
	 * @return true if this entity type is read only
	 */
	boolean readOnly();

	/**
	 * @return true if optimistic locking should be used during updates
	 * @throws IllegalStateException in case this definition was received from a server
	 */
	boolean optimisticLocking();

	/**
	 * Returns the order by clause query and search models use by default, see {@link Builder#orderBy(OrderBy)}.
	 * @return the default order by clause for this entity type, an empty Optional if none is available
	 */
	Optional<OrderBy> orderBy();

	/**
	 * @return the name of the table to use when selecting entities of this type
	 * @throws IllegalStateException in case this definition was received from a server
	 */
	String selectTable();

	/**
	 * @return the select query to use when selecting entities of this type, an empty Optional if none is available
	 * @throws IllegalStateException in case this definition was received from a server
	 */
	Optional<EntitySelectQuery> selectQuery();

	/**
	 * Returns the formatter responsible for providing toString values for this entity type.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityDefinitionSnippets" region = "formatter":
	 * // Define custom string representation // @start region=formatter
	 * Customer.TYPE.as()
	 *         .attributes(
	 *                 Customer.ID.as()
	 *                         .primaryKey(),
	 *                 Customer.FIRSTNAME.as()
	 *                         .column()
	 *                         .caption("First name"),
	 *                 Customer.LASTNAME.as()
	 *                         .column()
	 *                         .caption("Last name"),
	 *                 Customer.EMAIL.as()
	 *                         .column()
	 *                         .caption("Email"))
	 *         .formatter(customer ->
	 *                 customer.get(Customer.LASTNAME) + ", " +
	 *                         customer.get(Customer.FIRSTNAME) +
	 *                         " (" + customer.get(Customer.EMAIL) + ")")
	 *         .build();
	 *
	 * // Usage
	 * Entity customer = entities.entity(Customer.TYPE)
	 *         .with(Customer.FIRSTNAME, "John")
	 *         .with(Customer.LASTNAME, "Doe")
	 *         .with(Customer.EMAIL, "john@example.com")
	 *         .build();
	 *
	 * System.out.println(customer); // "Doe, John (john@example.com)" // @end}
	 * @return the function responsible for formatting entities of this type
	 */
	Function<Entity, String> formatter();

	/**
	 * True by default.
	 * @return true if the result of toString() is cached
	 */
	boolean cacheToString();

	/**
	 * @return the comparator used when comparing this entity type to other entities
	 */
	Comparator<Entity> comparator();

	/**
	 * @return the {@link Attributes} instance
	 */
	Attributes attributes();

	/**
	 * @return the {@link Columns} instance
	 */
	Columns columns();

	/**
	 * @return the {@link ForeignKeys} instance
	 */
	ForeignKeys foreignKeys();

	/**
	 * @return the {@link PrimaryKey} instance
	 */
	PrimaryKey primaryKey();

	/**
	 * Creates a new {@link Entity} instance based on this definition
	 * @return a new {@link Entity} instance
	 */
	Entity entity();

	/**
	 * Creates a new {@link Entity} instance based on this definition
	 * @param values the initial values, an empty map in case of no values
	 * @return a new {@link Entity} instance
	 * @throws IllegalArgumentException in case any of the value attributes are not part of the entity.
	 */
	Entity entity(Map<? extends Attribute<?>, ?> values);

	/**
	 * Creates a new {@link Entity} instance based on this definition
	 * @param values the initial values, an empty map in case of no values
	 * @param originalValues the original values, an empty map in case of no original values
	 * @return a new {@link Entity} instance
	 * @throws IllegalArgumentException in case any of the value attributes are not part of the entity.
	 */
	Entity entity(Map<? extends Attribute<?>, ?> values, Map<? extends Attribute<?>, ?> originalValues);

	/**
	 * Creates an empty, immutable entity with a custom string representation.
	 * This is useful for placeholder entities such as null items in combo boxes.
	 * <p>The returned entity has no attribute values set and cannot be modified.
	 * @param caption the string to return when {@code toString()} is called
	 * @return an empty entity with the specified caption
	 */
	Entity entity(String caption);

	/**
	 * Builds a EntityDefinition
	 * <p>A client connecting to a server fetches the entity definitions from it, serialized, an RMI client always
	 * and an HTTP client unless given its domain. What a definition is given must therefore be serializable
	 * in a domain served that way: its {@link #validator(EntityValidator) validator}, {@link #comparator(Comparator) comparator},
	 * {@link #exists(Predicate) exists predicate} and {@link #formatter(Function) formatter}, and the
	 * {@link AttributeDefinition.Builder#comparator(Comparator) comparators} of its attributes. A class implements
	 * {@link java.io.Serializable} and a lambda expression is cast to a serializable type,
	 * {@code (Comparator<Entity> & Serializable) (entity1, entity2) -> ...}. Otherwise no client can connect,
	 * the server logging a warning for such a domain when it starts. A domain no client fetches needs none of this.
	 * @see EntityType#as()
	 */
	sealed interface Builder permits DefaultBuilder {

		/**
		 * Specifies the attributes to base an entity on.
		 */
		sealed interface AttributesStep permits DefaultAttributesStep {

			/**
			 * Creates a {@link EntityDefinition.Builder} instance based on the given attribute definition builders.
			 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityDefinitionSnippets" region = "attributes":
			 * EntityDefinition definition = Customer.TYPE.as() // @start region=attributes
			 *         .attributes(
			 *                 Customer.ID.as()
			 *                         .primaryKey(),
			 *                 Customer.LASTNAME.as()
			 *                         .column()
			 *                         .caption("Last name")
			 *                         .nullable(false)
			 *                         .maximumLength(20),
			 *                 Customer.FIRSTNAME.as()
			 *                         .column()
			 *                         .caption("First name")
			 *                         .nullable(false)
			 *                         .maximumLength(40),
			 *                 Customer.EMAIL.as()
			 *                         .column()
			 *                         .caption("Email")
			 *                         .nullable(false)
			 *                         .maximumLength(60),
			 *                 Customer.COMPANY.as()
			 *                         .column()
			 *                         .caption("Company")
			 *                         .maximumLength(80))
			 *         .caption("Customer")
			 *         .description("Customer information")
			 *         .orderBy(ascending(Customer.LASTNAME, Customer.FIRSTNAME))
			 *         .formatter(customer ->
			 *                 customer.get(Customer.LASTNAME) + " (" + customer.get(Customer.EMAIL) + ")")
			 *         .build(); // @end}
			 * @param definitionBuilder builder for an attribute definition
			 * @param additional additional builders for the attribute definitions comprising the entity
			 * @return a {@link EntityDefinition.Builder} instance
			 * @throws IllegalArgumentException in case of an entityType mismatch
			 */
			Builder attributes(AttributeDefinition.Builder<?, ?> definitionBuilder, AttributeDefinition.Builder<?, ?>... additional);

			/**
			 * Creates a {@link EntityDefinition.Builder} instance based on the given attribute definition builders.
			 * @param definitionBuilders builders for the attribute definitions comprising the entity
			 * @return a {@link EntityDefinition.Builder} instance
			 * @throws IllegalArgumentException in case {@code definitionBuilders} is empty
			 * @throws IllegalArgumentException in case of an entityType mismatch
			 */
			Builder attributes(List<? extends AttributeDefinition.Builder<?, ?>> definitionBuilders);
		}

		/**
		 * @param table the table name
		 * @return this {@link Builder} instance
		 */
		Builder table(String table);

		/**
		 * <p>Must be serializable where clients fetch the entity definitions from a server, see {@link Builder}.
		 * @param validator the validator for this entity type
		 * @return this {@link Builder} instance
		 */
		Builder validator(EntityValidator validator);

		/**
		 * Adds a {@link ConditionString} which provides a dynamic query condition string.
		 * The condition string should not include the WHERE keyword and use the ?
		 * substitution character where values should be inserted.
		 * @param conditionType the condition type
		 * @param conditionString the condition string provider
		 * @return this {@link Builder} instance
		 */
		Builder condition(ConditionType conditionType, ConditionString conditionString);

		/**
		 * Sets the caption for this entity type. A caption specified via this method takes precedence
		 * over any caption available from the entity resource bundle, and is mutually exclusive with
		 * {@link #captionResource(String)}.
		 * @param caption the caption
		 * @return this {@link Builder} instance
		 * @throws IllegalStateException in case a caption resource key has already been specified via {@link #captionResource(String)}
		 * @see #captionResource(String)
		 */
		Builder caption(String caption);

		/**
		 * Specifies the resource bundle key associated with the caption.
		 * Defaults to {@code entityType.name()}. Mutually exclusive with {@link #caption(String)}.
		 * @param captionResource the name of the resource bundle key associated with the caption for this entity
		 * @return this {@link Builder} instance
		 * @throws IllegalStateException in case the caption has already been set via {@link #caption(String)}
		 * @see EntityType#resourceBundleName()
		 * @see #caption(String)
		 */
		Builder captionResource(String captionResource);

		/**
		 * Specifies the resource bundle key associated with the description.
		 * Defaults to {@code entityType.name() + ".description"}. Mutually exclusive with {@link #description(String)}.
		 * @param descriptionResource the name of the resource bundle key associated with the description for this entity
		 * @return this {@link Builder} instance
		 * @throws IllegalStateException in case the description has already been set via {@link #description(String)}
		 * @see EntityType#resourceBundleName()
		 * @see #description(String)
		 */
		Builder descriptionResource(String descriptionResource);

		/**
		 * Specifies a description for this entity. A description specified via this method takes precedence
		 * over any description available from the entity resource bundle, and is mutually exclusive with
		 * {@link #descriptionResource(String)}.
		 * @param description the description, null for none
		 * @return this {@link Builder} instance
		 * @throws IllegalStateException in case a non-null description is specified after a description resource key
		 * has been specified via {@link #descriptionResource(String)}
		 * @see #descriptionResource(String)
		 */
		Builder description(@Nullable String description);

		/**
		 * Specifies whether this entity should be regarded as being based on a small dataset,
		 * which primarily means that combo box models can be based on this entity.
		 * @param smallDataset true if this entity is based on a small dataset
		 * @return this {@link Builder} instance
		 */
		Builder smallDataset(boolean smallDataset);

		/**
		 * Specifies whether this entity should be read-only, that it should not be possible to
		 * insert, update or delete entities of this type
		 * @param readOnly true if this entity is read-only
		 * @return this {@link Builder} instance
		 */
		Builder readOnly(boolean readOnly);

		/**
		 * Use this to disable optimistic locking for this entity type
		 * @param optimisticLocking true if optimistic locking should be used during updates, false to disable
		 * @return this {@link Builder} instance
		 * @see #OPTIMISTIC_LOCKING
		 */
		Builder optimisticLocking(boolean optimisticLocking);

		/**
		 * Sets the default order by clause for this entity type, the one used by {@code EntityQueryModel}, and thereby
		 * by table models, and by {@code EntitySearchModel}, unless another one is specified there.
		 * <p>Note that it is not used by {@code EntityConnection}, entities selected without specifying an order by clause
		 * are in no particular order, nor by combo box models, which by default sort using the {@link #comparator(Comparator) comparator}.
		 * @param orderBy the default order by clause
		 * @return this {@link Builder} instance
		 * @throws IllegalArgumentException in case the order by clause is based on a column which is not a column of this entity
		 */
		Builder orderBy(OrderBy orderBy);

		/**
		 * Sets the name of the table to use when selecting entities of this type,
		 * when it differs from the one used to update/insert, such as a view.
		 * @param selectTable the name of the table
		 * @return this {@link Builder} instance
		 * @throws IllegalArgumentException in case the name is empty
		 */
		Builder selectTable(String selectTable);

		/**
		 * Sets the select query to use when selecting entities of this type, use with care.
		 * @param selectQuery the select query to use for this entity type
		 * @return this {@link Builder} instance
		 */
		Builder selectQuery(EntitySelectQuery selectQuery);

		/**
		 * Sets the formatter, based the value of the given attribute. Shortcut for:
		 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityDefinitionSnippets" region = "formatterAttribute":
		 * builder.formatter(EntityFormatter.builder() // @start region=formatterAttribute
		 *         .value(attribute)
		 *         .build()); // @end}
		 * @param attribute the attribute which value to use when formatting
		 * @return this {@link Builder} instance
		 * @throws IllegalArgumentException in case the attribute is not part of this entity
		 */
		Builder formatter(Attribute<?> attribute);

		/**
		 * Sets the formatter, that is, the function responsible for creating toString() values for this entity type.
		 * Note that if for some reason this formatter returns null, the default formatter is used as fallback,
		 * which simply returns the entity type name and primary key value.
		 * <p>Must be serializable where clients fetch the entity definitions from a server, see {@link Builder}.
		 * A lambda expression given in place is, being taken as an {@link EntityFormatter}.
		 * @param formatter the formatter
		 * @return this {@link Builder} instance
		 * @see #cacheToString(boolean)
		 */
		Builder formatter(Function<Entity, String> formatter);

		/**
		 * Sets the formatter, that is, the function responsible for creating toString() values for this entity type.
		 * Note that if for some reason this formatter returns null, the default formatter is used as fallback,
		 * which simply returns the entity type name and primary key value.
		 * @param formatter the formatter
		 * @return this {@link Builder} instance
		 * @see #cacheToString(boolean)
		 */
		Builder formatter(EntityFormatter formatter);

		/**
		 * Default true.
		 * @param cacheToString true if the result of toString() should be cached
		 * @return this {@link Builder} instance
		 */
		Builder cacheToString(boolean cacheToString);

		/**
		 * Sets the comparator to use when comparing entities of this type
		 * <p>Must be serializable where clients fetch the entity definitions from a server, see {@link Builder}.
		 * @param comparator the comparator
		 * @return this {@link Builder} instance
		 */
		Builder comparator(Comparator<Entity> comparator);

		/**
		 * Sets the predicate to use when checking if an entity of this type exists in the database.
		 * The default predicate returns true if the entity has a non-null original primary key,
		 * which is a best-guess about an entity existing in a database.
		 * <p>For an entity without a primary key, it returns true if the generated columns selected by default,
		 * those the database fills on insert, all hold a value in their original state. Without generated columns,
		 * it returns true if the original pseudo key is present, which a new entity's may well be, so an entity of
		 * such a type which is inserted needs a predicate of its own to tell a new one from one selected.
		 * <p>Must be serializable where clients fetch the entity definitions from a server, see {@link Builder}.
		 * @param exists the entity exists predicate
		 * @return this {@link Builder} instance
		 */
		Builder exists(Predicate<Entity> exists);

		/**
		 * @return a new {@link EntityDefinition} instance based on this builder
		 */
		EntityDefinition build();
	}

	/**
	 * Holds the attribute definitions for an entity type
	 */
	sealed interface Attributes permits DefaultAttributes {

		/**
		 * @return all attributes for this entity type
		 */
		Collection<Attribute<?>> get();

		/**
		 * @return an unmodifiable view of the attribute definitions
		 */
		Collection<AttributeDefinition<?>> definitions();

		/**
		 * Returns the properties which values are derived from the value of the given attribute,
		 * an empty collection if no such derived properties exist
		 * @param attribute the attribute
		 * @return a collection containing the properties which are derived from the given attribute
		 */
		Collection<Property<?>> derivedFrom(Attribute<?> attribute);

		/**
		 * @param attribute the attribute
		 * @return true if this entity definition contains the given attribute
		 */
		boolean contains(Attribute<?> attribute);

		/**
		 * Returns the attribute with the given name, null if none is found.
		 * @param attributeName the name of the attribute to fetch
		 * @param <T> the attribute type
		 * @return the attribute with the given name, null if none is found
		 */
		<T> @Nullable Attribute<T> get(String attributeName);

		/**
		 * Returns the attribute with the given name.
		 * @param attributeName the name of the attribute to fetch
		 * @param <T> the attribute type
		 * @return the attribute with the given name
		 * @throws IllegalArgumentException in case the attribute was not found
		 */
		<T> Attribute<T> getOrThrow(String attributeName);

		/**
		 * Returns the attributes selected by default for this entity type.
		 * Contains the selectable columns and foreign keys, excluding lazy loaded columns
		 * and foreign keys based on lazy loaded columns.
		 * @return the default select attributes
		 * @see ColumnDefinition.Builder#selected(boolean)
		 */
		Collection<Attribute<?>> selected();

		/**
		 * @param attribute the attribute
		 * @param <T> the attribute type
		 * @return the attribute definition associated with {@code attribute}.
		 * @throws IllegalArgumentException in case no such attribute exists
		 * @throws NullPointerException in case {@code attribute} is null
		 */
		<T> AttributeDefinition<T> definition(Attribute<T> attribute);
	}

	/**
	 * Holds the column definitions for an entity type
	 */
	sealed interface Columns permits DefaultColumns {

		/**
		 * @return all columns for this entity type
		 */
		Collection<Column<?>> get();

		/**
		 * @return all the column definitions for this entity type
		 */
		Collection<ColumnDefinition<?>> definitions();

		/**
		 * Returns the columns to search by when searching for entities of this type by a string value
		 * @return the columns to use when searching by string
		 * @see ColumnDefinition.Builder#searchable(boolean)
		 */
		Collection<Column<String>> searchable();

		/**
		 * @param column the column
		 * @param <T> the column type
		 * @return the column definition associated with the column
		 * @throws IllegalArgumentException in case no such column exists
		 * @throws NullPointerException in case {@code column} is null
		 */
		<T> ColumnDefinition<T> definition(Column<T> column);
	}

	/**
	 * Holds the foreign key definitions for an entity type
	 */
	sealed interface ForeignKeys permits DefaultForeignKeys {

		/**
		 * @return the foreign key definitions for this entity type
		 */
		Collection<ForeignKeyDefinition> definitions();

		/**
		 * @return all foreign keys for this entity type
		 */
		Collection<ForeignKey> get();

		/**
		 * Returns the {@link EntityDefinition} of the entity referenced by the given foreign key.
		 * @param foreignKey the foreign key
		 * @return the definition of the referenced entity
		 */
		EntityDefinition referencedBy(ForeignKey foreignKey);

		/**
		 * @param foreignKey the foreign key
		 * @return true if all the underlying columns are updatable
		 */
		boolean updatable(ForeignKey foreignKey);

		/**
		 * A foreign key is nullable if one or more of its columns is nullable.
		 * @param foreignKey the foreign key
		 * @return true if this attribute is nullable
		 */
		boolean nullable(ForeignKey foreignKey);

		/**
		 * @param column the column
		 * @return true if the given column is part of a foreign key
		 */
		boolean contains(Column<?> column);

		/**
		 * Returns the foreign keys referencing entities of the given type
		 * @param referencedEntityType the referenced entity type
		 * @return the foreign keys referencing the given entity type, an empty collection is returned in case no foreign keys are found
		 */
		Collection<ForeignKey> get(EntityType referencedEntityType);

		/**
		 * @param foreignKey the foreign key
		 * @return the ForeignKeyDefinition for the given foreign key
		 * @throws IllegalArgumentException in case no such foreign key exists
		 */
		ForeignKeyDefinition definition(ForeignKey foreignKey);

		/**
		 * @param column the column
		 * @return the ForeignKeyDefinitions associated with the given column, an empty collection in case none are found
		 */
		Collection<ForeignKeyDefinition> definitions(Column<?> column);
	}

	/**
	 * Holds the primary key definition for an entity type
	 */
	sealed interface PrimaryKey permits DefaultPrimaryKey {

		/**
		 * Returns a list containing all primary key columns associated with this entity type.
		 * If the entity has no primary key columns defined, an empty list is returned.
		 * @return the primary key columns of this entity type, sorted by primary key column index
		 */
		List<Column<?>> columns();

		/**
		 * Returns a list containing the definitions of all primary key columns associated with this entity type.
		 * If the entity has no primary key columns defined, an empty list is returned.
		 * @return the primary key column definitions of this entity type, sorted by primary key column index
		 */
		List<ColumnDefinition<?>> definitions();
	}
}
