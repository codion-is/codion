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
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.AttributeIdentity.DefaultDataType;

import org.jspecify.annotations.Nullable;


/**
 * A named, typed value of an entity, of one of three kinds:
 * <ul>
 * <li>a {@link Column}, mapped to a table column
 * <li>a {@link ForeignKey}, referencing another entity
 * <li>a {@link Property}, a value the entity holds which its table does not
 * </ul>
 * <p>
 * Attributes are the building blocks of entity definitions. Each attribute has a name, type, and is associated
 * with a specific entity type.
 * <p>
 * Note that attribute names are case-sensitive and attributes of one kind are equal if their
 * names and entityTypes are equal, the attribute value type does not factor into equality.
 * <p>
 * Attributes are created through the entity type factory methods and then configured
 * using the {@code as()} method of their kind to create attribute definitions:
 * {@snippet class = "is.codion.demos.chinook.javadoc.AttributeSnippets" region = "usage":
 * interface InvoiceLine { // @start region=usage
 *   EntityType TYPE = DOMAIN.entityType("chinook.invoiceline");
 *
 *   // Typed columns, mapped to table columns
 *   Column<Long> ID = TYPE.longColumn("id");
 *   Column<BigDecimal> UNITPRICE = TYPE.bigDecimalColumn("unitprice");
 *   Column<Integer> QUANTITY = TYPE.integerColumn("quantity");
 *
 *   // A property, not mapped to a column, here a derived one
 *   Property<BigDecimal> TOTAL = TYPE.bigDecimalProperty("total");
 * }
 *
 * EntityDefinition invoiceLine() {
 *   return InvoiceLine.TYPE.as()
 *           .attributes(
 *                   InvoiceLine.ID.as()
 *                           .primaryKey(),
 *                   InvoiceLine.UNITPRICE.as()
 *                           .column()
 *                           .caption("Price")
 *                           .nullable(false),
 *                   InvoiceLine.QUANTITY.as()
 *                           .column()
 *                           .caption("Quantity")
 *                           .nullable(false)
 *                           .defaultValue(1),
 *                   InvoiceLine.TOTAL.as()
 *                           .derived()
 *                           .from(InvoiceLine.QUANTITY, InvoiceLine.UNITPRICE)
 *                           .with(new InvoiceLineTotal())
 *                           .caption("Total"))
 *           .build();
 * }
 *
 * void attributes(Entities entities) {
 *   // Usage with entities
 *   Entity invoiceLine = entities.entity(InvoiceLine.TYPE)
 *           .with(InvoiceLine.UNITPRICE, BigDecimal.valueOf(0.99))
 *           .with(InvoiceLine.QUANTITY, 2)
 *           .build();
 *
 *   // Type-safe value access
 *   BigDecimal unitPrice = invoiceLine.get(InvoiceLine.UNITPRICE);
 *   Integer quantity = invoiceLine.get(InvoiceLine.QUANTITY);
 *   BigDecimal total = invoiceLine.get(InvoiceLine.TOTAL); // 1.98
 *
 *   // Attribute type information
 *   Class<BigDecimal> priceType = InvoiceLine.UNITPRICE.type().get(); // BigDecimal.class
 *   boolean numeric = InvoiceLine.QUANTITY.type().isNumeric();      // true
 *   boolean decimal = InvoiceLine.UNITPRICE.type().isDecimal();     // true
 * } // @end}
 * @param <T> the attribute type
 * @see Column#as()
 * @see ForeignKey#as()
 * @see Property#as()
 * @see #type()
 * @see EntityType
 */
public sealed interface Attribute<T> permits Column, ForeignKey, Property {

	/**
	 * @return the attribute type
	 */
	DataType<T> type();

	/**
	 * @return the name of this attribute.
	 */
	String name();

	/**
	 * @return the entity type this Attribute is associated with
	 */
	EntityType entityType();

	/**
	 * Defines the data-type of an Attribute
	 * @param <T> the attribute data type
	 */
	sealed interface DataType<T> permits DefaultDataType {

		/**
		 * @return the Class representing the attribute value type
		 */
		Class<T> get();

		/**
		 * @param value the value to validate
		 * @return the validated value
		 * @throws IllegalArgumentException in case {@code value} is of a type incompatible with this attribute
		 * @see #get()
		 */
		@Nullable T validate(@Nullable T value);

		/**
		 * @return true if this attribute represents a numerical value.
		 */
		boolean isNumeric();

		/**
		 * @return true if this attribute represents a {@link java.time.temporal.Temporal} value.
		 */
		boolean isTemporal();

		/**
		 * @return true if this attribute represents a {@link java.time.LocalDate} value.
		 */
		boolean isLocalDate();

		/**
		 * @return true if this attribute represents a {@link java.time.LocalDateTime} value.
		 */
		boolean isLocalDateTime();

		/**
		 * @return true if this attribute represents a {@link java.time.LocalTime} value.
		 */
		boolean isLocalTime();

		/**
		 * @return true if this attribute represents a {@link java.time.OffsetDateTime} value.
		 */
		boolean isOffsetDateTime();

		/**
		 * @return true if this attribute represents an {@link java.time.Instant} value.
		 */
		boolean isInstant();

		/**
		 * @return true if this attribute represents a {@link Character} value.
		 */
		boolean isCharacter();

		/**
		 * @return true if this attribute represents a {@link String} value.
		 */
		boolean isString();

		/**
		 * @return true if this attribute represents a {@link Long} value.
		 */
		boolean isLong();

		/**
		 * @return true if this attribute represents a {@link Integer} value.
		 */
		boolean isInteger();

		/**
		 * @return true if this attribute represents a {@link java.math.BigInteger} value.
		 */
		boolean isBigInteger();

		/**
		 * @return true if this attribute represents a {@link Short} value.
		 */
		boolean isShort();

		/**
		 * @return true if this attribute represents a {@link Double} value.
		 */
		boolean isDouble();

		/**
		 * @return true if this attribute represents a {@link java.math.BigDecimal} value.
		 */
		boolean isBigDecimal();

		/**
		 * @return true if this attribute represents a decimal number value.
		 */
		boolean isDecimal();

		/**
		 * @return true if this attribute represents a {@link Boolean} value.
		 */
		boolean isBoolean();

		/**
		 * @return true if this attribute represents a byte array value.
		 */
		boolean isByteArray();

		/**
		 * @return true if this attribute represents an enum value.
		 */
		boolean isEnum();

		/**
		 * @return true if this attribute represents a {@link Entity} value.
		 */
		boolean isEntity();
	}
}
