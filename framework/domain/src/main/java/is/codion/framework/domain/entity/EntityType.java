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

import is.codion.common.utilities.TypeReference;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.Property;
import is.codion.framework.domain.entity.condition.ConditionType;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static java.util.Objects.requireNonNull;

/**
 * Defines an Entity type and serves as a Factory for {@link Attribute} instances associated with this entity type.
 * <p>
 * EntityType instances are the foundation of the domain model, representing database tables or queries.
 * They serve as factories for creating typed attributes: columns, foreign keys and properties,
 * and provide the starting point for defining entity structure.
 * <p>
 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityTypeSnippets" region = "usage":
 * // The domain API // @start region=usage
 * public interface Chinook {
 *
 *   DomainType DOMAIN = domainType(Chinook.class);
 *
 *   // Define entity types as interfaces for organization
 *   interface Customer {
 *     EntityType TYPE = DOMAIN.entityType("chinook.customer");
 *
 *     // Define typed columns
 *     Column<Long> ID = TYPE.longColumn("id");
 *     Column<String> FIRSTNAME = TYPE.stringColumn("firstname");
 *     Column<String> LASTNAME = TYPE.stringColumn("lastname");
 *     Column<String> EMAIL = TYPE.stringColumn("email");
 *   }
 *
 *   interface Invoice {
 *     EntityType TYPE = DOMAIN.entityType("chinook.invoice");
 *
 *     Column<Long> ID = TYPE.longColumn("id");
 *     Column<LocalDate> DATE = TYPE.localDateColumn("invoicedate");
 *     Column<BigDecimal> TOTAL = TYPE.bigDecimalColumn("total");
 *
 *     // Define foreign key to Customer
 *     Column<Long> CUSTOMER_ID = TYPE.longColumn("customer_id");
 *     ForeignKey CUSTOMER_FK = TYPE.foreignKey("customer_fk", CUSTOMER_ID, Customer.ID);
 *   }
 * } // @end}
 * @see #as()
 * @see DomainType#entityType(String)
 */
public sealed interface EntityType permits DefaultEntityType {

	/**
	 * @return the domain type this entity type is associated with
	 */
	DomainType domainType();

	/**
	 * @return the entity type name, unique within a domain.
	 */
	String name();

	/**
	 * @return the name of the resource bundle, containing captions for this entity type, if any
	 */
	Optional<String> resourceBundleName();

	/**
	 * @return an {@link EntityDefinition.Builder.AttributesStep}
	 */
	EntityDefinition.Builder.AttributesStep as();

	/**
	 * Creates a new {@link Property}, associated with this EntityType.
	 * @param name the property name
	 * @param type the class representing the property value type
	 * @param <T> the property type
	 * @return a new {@link Property}
	 */
	<T> Property<T> property(String name, Class<T> type);

	/**
	 * Creates a new {@link Property}, associated with this EntityType.
	 * @param name the property name
	 * @param typeReference the {@link TypeReference} representing the property value type
	 * @param <T> the property type
	 * @return a new {@link Property}
	 */
	<T> Property<T> property(String name, TypeReference<T> typeReference);

	/**
	 * Creates a new Long based property, associated with this EntityType.
	 * @param name the property name.
	 * @return a new Long based property.
	 */
	Property<Long> longProperty(String name);

	/**
	 * Creates a new Integer based property, associated with this EntityType.
	 * @param name the property name.
	 * @return a new Integer based property.
	 */
	Property<Integer> integerProperty(String name);

	/**
	 * Creates a new BigInteger based property, associated with this EntityType.
	 * @param name the property name.
	 * @return a new BigInteger based property.
	 */
	Property<BigInteger> bigIntegerProperty(String name);

	/**
	 * Creates a new Short based property, associated with this EntityType.
	 * @param name the property name.
	 * @return a new Short based property.
	 */
	Property<Short> shortProperty(String name);

	/**
	 * Creates a new Double based property, associated with this EntityType.
	 * @param name the property name.
	 * @return a new Double based property.
	 */
	Property<Double> doubleProperty(String name);

	/**
	 * Creates a new BigDecimal based property, associated with this EntityType.
	 * @param name the property name.
	 * @return a new BigDecimal based property.
	 */
	Property<BigDecimal> bigDecimalProperty(String name);

	/**
	 * Creates a new LocalDate based property, associated with this EntityType.
	 * @param name the property name.
	 * @return a new LocalDate based property.
	 */
	Property<LocalDate> localDateProperty(String name);

	/**
	 * Creates a new LocalTime based property, associated with this EntityType.
	 * @param name the property name.
	 * @return a new LocalTime based property.
	 */
	Property<LocalTime> localTimeProperty(String name);

	/**
	 * Creates a new LocalDateTime based property, associated with this EntityType.
	 * @param name the property name.
	 * @return a new LocalDateTime based property.
	 */
	Property<LocalDateTime> localDateTimeProperty(String name);

	/**
	 * Creates a new OffsetDateTime based property, associated with this EntityType.
	 * @param name the property name.
	 * @return a new OffsetDateTime based property.
	 */
	Property<OffsetDateTime> offsetDateTimeProperty(String name);

	/**
	 * Creates a new Instant based property, associated with this EntityType.
	 * @param name the property name.
	 * @return a new Instant based property.
	 */
	Property<Instant> instantProperty(String name);

	/**
	 * Creates a new String based property, associated with this EntityType.
	 * @param name the property name.
	 * @return a new String based property.
	 */
	Property<String> stringProperty(String name);

	/**
	 * Creates a new Character based property, associated with this EntityType.
	 * @param name the property name.
	 * @return a new Character based property.
	 */
	Property<Character> characterProperty(String name);

	/**
	 * Creates a new Boolean based property, associated with this EntityType.
	 * @param name the property name.
	 * @return a new Boolean based property.
	 */
	Property<Boolean> booleanProperty(String name);

	/**
	 * Creates a new {@link Property}, associated with this EntityType.
	 * @param name the property name
	 * @return a new {@link Property}
	 */
	Property<Entity> entityProperty(String name);

	/**
	 * Creates a new {@link Property}, associated with this EntityType.
	 * @param name the property name
	 * @return a new {@link Property}
	 */
	Property<byte[]> byteArrayProperty(String name);

	/**
	 * Creates a new {@link Column}, associated with this EntityType.
	 * @param name the column name
	 * @param type the class representing the column value type
	 * @param <T> the column type
	 * @return a new {@link Column}
	 */
	<T> Column<T> column(String name, Class<T> type);

	/**
	 * Creates a new {@link Column}, associated with this EntityType.
	 * @param name the column name
	 * @param typeReference the {@link TypeReference} representing the column value type
	 * @param <T> the column type
	 * @return a new {@link Column}
	 */
	<T> Column<T> column(String name, TypeReference<T> typeReference);

	/**
	 * Creates a new Long based column, associated with this EntityType.
	 * @param name the column name.
	 * @return a new Long based column.
	 */
	Column<Long> longColumn(String name);

	/**
	 * Creates a new Integer based column, associated with this EntityType.
	 * @param name the column name.
	 * @return a new Integer based column.
	 */
	Column<Integer> integerColumn(String name);

	/**
	 * Creates a new Short based column, associated with this EntityType.
	 * @param name the column name.
	 * @return a new Short based column.
	 */
	Column<Short> shortColumn(String name);

	/**
	 * Creates a new Double based column, associated with this EntityType.
	 * @param name the column name.
	 * @return a new Double based column.
	 */
	Column<Double> doubleColumn(String name);

	/**
	 * Creates a new BigInteger based column, associated with this EntityType.
	 * @param name the column name.
	 * @return a new BigInteger based column.
	 */
	Column<BigInteger> bigIntegerColumn(String name);

	/**
	 * Creates a new BigDecimal based column, associated with this EntityType.
	 * @param name the column name.
	 * @return a new BigDecimal based column.
	 */
	Column<BigDecimal> bigDecimalColumn(String name);

	/**
	 * Creates a new LocalDate based column, associated with this EntityType.
	 * @param name the column name.
	 * @return a new LocalDate based column.
	 */
	Column<LocalDate> localDateColumn(String name);

	/**
	 * Creates a new LocalTime based column, associated with this EntityType.
	 * @param name the column name.
	 * @return a new LocalTime based column.
	 */
	Column<LocalTime> localTimeColumn(String name);

	/**
	 * Creates a new LocalDateTime based column, associated with this EntityType.
	 * <p>A date and time in no zone, never converted, for a type without one, {@code timestamp}, {@code datetime} or
	 * {@code datetime2}: values typed in different zones, or written by a database's current timestamp in a session's
	 * zone, do not compare, see {@link #instantColumn(String)}. Of a type with a zone, most databases convert it through
	 * the session's zone, reading or comparing it differently in another, PostgreSQL failing to read it at all, which
	 * {@code DomainTest} fails.
	 * <p>Note that some drivers convert a LocalDateTime via {@link java.sql.Timestamp}, in the default time zone,
	 * a value falling into a daylight saving gap in that zone being moved forward, 02:30 on the day clocks go
	 * from 02:00 to 03:00 being read back as 03:30. Measured with MariaDB Connector/J 3.5.6, ojdbc 21.9 and HSQLDB 2.7.2,
	 * not with MariaDB Connector/J 4.0, ojdbc 23, HSQLDB 2.7.4, H2, SQLite, PostgreSQL, MySQL or SQL Server, nor on
	 * Derby and Db2, whose timestamps Codion has computed in UTC.
	 * @param name the column name.
	 * @return a new LocalDateTime based column.
	 */
	Column<LocalDateTime> localDateTimeColumn(String name);

	/**
	 * Creates a new OffsetDateTime based column, associated with this EntityType.
	 * <p>An instant and the offset it was recorded with, kept as the database returns it, for a type with a zone:
	 * {@code timestamp with time zone} and {@code datetimeoffset} keep the offset, PostgreSQL's {@code timestamptz},
	 * Oracle's {@code timestamp with local time zone} and MySQL's and MariaDB's {@code timestamp} the instant alone,
	 * for which {@link #instantColumn(String)} is the honest type. On Derby and Db2, which have no such type, it is
	 * kept in a {@code timestamp} as its instant in UTC, and on SQLite as text in UTC unless configured to keep the
	 * offset. Of a type without a zone, most databases lose its offset or convert it, reading it hours off across zones,
	 * Oracle and SQL Server failing to read it at all, which {@code DomainTest} fails. It is shown in the zone of the JVM
	 * showing it, unless its pattern shows an offset.
	 * @param name the column name.
	 * @return a new OffsetDateTime based column.
	 */
	Column<OffsetDateTime> offsetDateTimeColumn(String name);

	/**
	 * Creates a new Instant based column, associated with this EntityType.
	 * <p>An instant is read and written as an {@link OffsetDateTime} in UTC, the column's default converter, in a type
	 * holding an offset or an instant, {@code timestamp with time zone}, {@code timestamptz}, {@code datetimeoffset},
	 * or MySQL's and MariaDB's {@code timestamp}; on Derby and Db2, which have none, in a {@code timestamp}, holding the
	 * instant in UTC; on SQLite as text in UTC. It is shown in the zone of the JVM showing it.
	 * @param name the column name.
	 * @return a new Instant based column.
	 */
	Column<Instant> instantColumn(String name);

	/**
	 * Creates a new String based column, associated with this EntityType.
	 * @param name the column name.
	 * @return a new String based column.
	 */
	Column<String> stringColumn(String name);

	/**
	 * Creates a new Character based column, associated with this EntityType.
	 * @param name the column name.
	 * @return a new Character based column.
	 */
	Column<Character> characterColumn(String name);

	/**
	 * Creates a new Boolean based column, associated with this EntityType.
	 * @param name the column name.
	 * @return a new Boolean based column.
	 */
	Column<Boolean> booleanColumn(String name);

	/**
	 * Creates a new {@link Column}, associated with this EntityType.
	 * @param name the column name
	 * @return a new {@link Column}
	 */
	Column<byte[]> byteArrayColumn(String name);

	/**
	 * Creates a new {@link ForeignKey} based on the given attributes.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityTypeSnippets" region = "foreignKey":
	 * // Single column foreign key // @start region=foreignKey
	 * interface Invoice {
	 *   EntityType TYPE = DOMAIN.entityType("chinook.invoice");
	 *
	 *   Column<Long> ID = TYPE.longColumn("id");
	 *   Column<Long> CUSTOMER_ID = TYPE.longColumn("customer_id");
	 *
	 *   // Define foreign key to Customer entity
	 *   ForeignKey CUSTOMER_FK = TYPE.foreignKey("customer_fk",
	 *           CUSTOMER_ID, Customer.ID);
	 * }
	 *
	 * // Usage in entity definition
	 * EntityDefinition invoice() {
	 *   return Invoice.TYPE.as()
	 *           .attributes(
	 *                   Invoice.ID.as()
	 *                           .primaryKey(),
	 *                   Invoice.CUSTOMER_ID.as()
	 *                           .column(),
	 *                   Invoice.CUSTOMER_FK.as()
	 *                           .foreignKey()
	 *                           .caption("Customer"))
	 *           .build();
	 * } // @end}
	 * @param name the attribute name
	 * @param column the column
	 * @param referencedColumn the referenced column
	 * @param <A> the attribute type
	 * @return a new {@link ForeignKey}
	 */
	<A> ForeignKey foreignKey(String name, Column<A> column, Column<A> referencedColumn);

	/**
	 * Creates a new {@link ForeignKey} based on the given columns.
	 * {@snippet class = "is.codion.demos.schemabrowser.javadoc.EntityTypeSnippets" region = "compositeForeignKey":
	 * // Composite foreign key (two columns) // @start region=compositeForeignKey
	 * interface TableColumn {
	 *   EntityType TYPE = DOMAIN.entityType("column");
	 *
	 *   Column<String> NAME = TYPE.stringColumn("column_name");
	 *
	 *   // Foreign key columns, referencing the composite primary key of Table
	 *   Column<String> SCHEMA = TYPE.stringColumn("table_schema");
	 *   Column<String> TABLE_NAME = TYPE.stringColumn("table_name");
	 *
	 *   // Composite foreign key
	 *   ForeignKey TABLE_FK = TYPE.foreignKey("table_fk",
	 *           SCHEMA, Table.SCHEMA,
	 *           TABLE_NAME, Table.NAME);
	 * } // @end}
	 * @param name the attribute name
	 * @param firstColumn the first column
	 * @param firstReferencedColumn the first referenced column
	 * @param secondColumn the second column
	 * @param secondReferencedColumn the second referenced column
	 * @param <A> the first column type
	 * @param <B> the second column type
	 * @return a new {@link ForeignKey}
	 */
	<A, B> ForeignKey foreignKey(String name,
															 Column<A> firstColumn, Column<A> firstReferencedColumn,
															 Column<B> secondColumn, Column<B> secondReferencedColumn);

	/**
	 * Creates a new {@link ForeignKey} based on the given columns.
	 * @param name the attribute name
	 * @param firstColumn the first column
	 * @param firstReferencedColumn the first referenced column
	 * @param secondColumn the second column
	 * @param secondReferencedColumn the second referenced column
	 * @param thirdColumn the third column
	 * @param thirdReferencedColumn the third referenced column
	 * @param <A> the first column type
	 * @param <B> the second column type
	 * @param <C> the third column type
	 * @return a new {@link ForeignKey}
	 */
	<A, B, C> ForeignKey foreignKey(String name,
																	Column<A> firstColumn, Column<A> firstReferencedColumn,
																	Column<B> secondColumn, Column<B> secondReferencedColumn,
																	Column<C> thirdColumn, Column<C> thirdReferencedColumn);

	/**
	 * Creates a new {@link ForeignKey} based on the given references.
	 * @param name the attribute name
	 * @param references the references
	 * @return a new {@link ForeignKey}
	 * @see ForeignKey#reference(Column, Column)
	 */
	ForeignKey foreignKey(String name, List<ForeignKey.Reference<?>> references);

	/**
	 * Instantiates a new {@link ConditionType} for this entity type
	 * @param name the name
	 * @return a new condition type
	 */
	ConditionType conditionType(String name);

	/**
	 * Creates a new EntityType instance.
	 * <p>Used by {@link DomainType}, applications use {@link DomainType#entityType(String)},
	 * which keeps the entity types it creates, returning the same instance for a given name.
	 * @param name the entity type name
	 * @param domainType the domainType to associate this entity type with
	 * @return a {@link EntityType} instance with the given name
	 */
	static EntityType entityType(String name, DomainType domainType) {
		return new DefaultEntityType(domainType, name, null);
	}

	/**
	 * Creates a new EntityType instance.
	 * <p>Used by {@link DomainType}, applications use {@link DomainType#entityType(String, String)},
	 * which keeps the entity types it creates, returning the same instance for a given name.
	 * @param name the entity type name
	 * @param domainType the domainType to associate this entity type with
	 * @param resourceBundleName the name of a resource bundle to use for captions
	 * @return a {@link EntityType} instance with the given name
	 * @throws NullPointerException in case {@code resourceBundleName} is null
	 */
	static EntityType entityType(String name, DomainType domainType,
															 String resourceBundleName) {
		return new DefaultEntityType(domainType, name, requireNonNull(resourceBundleName));
	}
}
