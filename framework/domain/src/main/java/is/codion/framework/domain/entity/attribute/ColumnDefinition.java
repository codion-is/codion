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

import is.codion.common.db.database.Database;
import is.codion.common.db.database.GetValue;
import is.codion.common.db.database.SetValue;
import is.codion.framework.domain.entity.attribute.Column.Converter;
import is.codion.framework.domain.entity.attribute.Column.Generator;
import is.codion.framework.domain.entity.attribute.DefaultColumnDefinition.DefaultColumnDefinitionBuilder;

import org.jspecify.annotations.Nullable;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Specifies an attribute definition based on a table column.
 * <p>
 * ColumnDefinition extends {@link ValueAttributeDefinition} with column-specific configuration
 * such as primary key properties, SQL expressions, insertable/updatable flags, and
 * database value conversion logic.
 * <p>
 * Column definitions are created through the column builder API:
 * {@snippet class = "is.codion.demos.chinook.javadoc.ColumnDefinitionSnippets" region = "usage":
 * interface Invoice { // @start region=usage
 *   EntityType TYPE = DOMAIN.entityType("chinook.invoice");
 *
 *   Column<Long> ID = TYPE.longColumn("id");
 *   Column<LocalDate> DATE = TYPE.localDateColumn("invoicedate");
 *   Column<String> BILLINGCITY = TYPE.stringColumn("billingcity");
 *   Column<BigDecimal> TOTAL = TYPE.bigDecimalColumn("total");
 *   Column<LocalDateTime> INSERT_TIME = TYPE.localDateTimeColumn("insert_time");
 * }
 *
 * EntityDefinition invoice() {
 *   return Invoice.TYPE.as()
 *           .attributes(
 *                   // Primary key with auto-generation
 *                   Invoice.ID.as()
 *                           .primaryKey()
 *                           .generator(Generator.identity()),
 *
 *                   // Required column
 *                   Invoice.DATE.as()
 *                           .column()
 *                           .caption("Date")
 *                           .nullable(false),
 *
 *                   // String column with length constraint
 *                   Invoice.BILLINGCITY.as()
 *                           .column()
 *                           .caption("Billing city")
 *                           .maximumLength(40),
 *
 *                   // Decimal column with precision and range validation,
 *                   // the database providing a default value
 *                   Invoice.TOTAL.as()
 *                           .column()
 *                           .caption("Total")
 *                           .nullable(false)
 *                           .minimum(0)
 *                           .fractionDigits(2)
 *                           .withDefault(true),
 *
 *                   // Audit column (database-managed)
 *                   Invoice.INSERT_TIME.as()
 *                           .column()
 *                           .caption("Inserted")
 *                           .insertable(false)  // Not included in INSERT
 *                           .updatable(false)   // Not included in UPDATE
 *                           .withDefault(true)) // Database provides a default value
 *           .build();
 * } // @end}
 * @param <T> the underlying type
 * @see ValueAttributeDefinition
 * @see Column#as()
 */
public sealed interface ColumnDefinition<T> extends ValueAttributeDefinition<T> permits DefaultColumnDefinition {

	@Override
	Column<T> attribute();

	/**
	 * @return the column name
	 * @throws IllegalStateException in case this definition was received from a server
	 */
	String name();

	/**
	 * @return the column expression to use when selecting or the column name if no expression has been set
	 * @throws IllegalStateException in case this definition was received from a server
	 */
	String expression();

	/**
	 * @return the sql data type of the underlying column ({@link java.sql.Types}).
	 */
	int sqlType();

	/**
	 * @return true if the value of this column is generated.
	 * @see ColumnDefinition.Builder#generator(Generator)
	 */
	boolean generated();

	/**
	 * @return the {@link Generator} used to populate the value of this column
	 * @throws IllegalStateException in case a generator is not available or this definition was received from a server
	 * @see #generated()
	 */
	Generator<T> generator();

	/**
	 * @param <C> the column value type
	 * @return the {@link Converter} for this column.
	 * @throws IllegalStateException in case this definition was received from a server
	 */
	<C> Converter<T, C> converter();

	/**
	 * @return this columns zero based index in the primary key, -1 if this column is not part of a primary key
	 */
	int keyIndex();

	/**
	 * @return true if this column is part of a primary key
	 */
	boolean primaryKey();

	/**
	 * @return true if this column should be grouped by
	 */
	boolean groupBy();

	/**
	 * @return true if this column is based on an aggregate function
	 */
	boolean aggregate();

	/**
	 * @return true if this column should be selected by default
	 */
	boolean selected();

	/**
	 * Specifies whether this column is insertable
	 * @return true if this column is insertable
	 */
	boolean insertable();

	/**
	 * Indicates whether this column is updatable
	 * @return true if this column is updatable
	 */
	boolean updatable();

	/**
	 * @return true if this column is neither insertable nor updatable.
	 */
	boolean readOnly();

	/**
	 * @return true if the underlying database column has a default value
	 */
	boolean withDefault();

	/**
	 * @return true if this column should be included when searching by string
	 */
	boolean searchable();

	/**
	 * Fetches a value for this column from a {@link ResultSet}
	 * @param resultSet the {@link ResultSet}
	 * @param index this columns index in the result
	 * @param database the {@link Database} providing the default value getters
	 * @return a single value fetched from the given {@link ResultSet}
	 * @throws SQLException in case of an exception
	 * @throws IllegalStateException in case this definition was received from a server
	 */
	@Nullable T get(ResultSet resultSet, int index, Database database) throws SQLException;

	/**
	 * Fetches a value for this column from a {@link ResultSet} by name
	 * @param resultSet the {@link ResultSet}
	 * @param database the {@link Database} providing the default value getters
	 * @return a single value fetched from the given {@link ResultSet}
	 * @throws SQLException in case of an exception
	 * @throws IllegalStateException in case this definition was received from a server
	 */
	@Nullable T get(ResultSet resultSet, Database database) throws SQLException;

	/**
	 * Sets a parameter for this column in a {@link PreparedStatement}
	 * @param statement the statement
	 * @param index the parameter index
	 * @param value the value to set, may be null
	 * @param database the {@link Database} providing the default parameter setters
	 * @throws SQLException in case of an exception
	 * @throws IllegalStateException in case this definition was received from a server
	 */
	void set(PreparedStatement statement, int index, @Nullable T value, Database database) throws SQLException;

	/**
	 * Builds a {@link ColumnDefinition}
	 * @param <T> the underlying type
	 * @param <B> the builder type
	 */
	sealed interface Builder<T, B extends Builder<T, B>>
					extends ValueAttributeDefinition.Builder<T, B>
					permits DefaultColumnDefinitionBuilder {

		/**
		 * Specifies that this column value is generated automatically.
		 * @param generator the value generator
		 * @return this builder
		 */
		B generator(Generator<T> generator);

		/**
		 * Sets the actual column type, and the required {@link Converter}.
		 * <p>An enum column is held by the name of its constant, as text, without a converter. A converter replaces that,
		 * for an enum held as a code for example, or in a PostgreSQL enum type, which takes its value bound as
		 * {@link java.sql.Types#OTHER}, see {@link #converter(Class, Converter, SetValue)}.
		 * @param <C> the column type
		 * @param columnType the underlying column type class
		 * @param converter the converter to use when converting to and from column values
		 * @return this instance
		 */
		<C> B converter(Class<C> columnType, Converter<T, C> converter);

		/**
		 * Sets the actual column type, and the required {@link Converter}.
		 * @param <C> the column type
		 * @param columnType the underlying column type class
		 * @param converter the converter to use when converting to and from column values
		 * @param getValue the getter to use to retrieve the value from a {@link ResultSet}
		 * @return this instance
		 */
		<C> B converter(Class<C> columnType, Converter<T, C> converter, GetValue<C> getValue);

		/**
		 * Sets the actual column type, and the required {@link Converter}.
		 * @param <C> the column type
		 * @param columnType the underlying column type class
		 * @param converter the converter to use when converting to and from column values
		 * @param setValue the setter to use when setting parameters in a {@link PreparedStatement}
		 * @return this instance
		 */
		<C> B converter(Class<C> columnType, Converter<T, C> converter, SetValue<C> setValue);

		/**
		 * Sets the actual column type, and the required {@link Converter}.
		 * @param <C> the column type
		 * @param columnType the underlying column type class
		 * @param converter the converter to use when converting to and from column values
		 * @param getValue the getter to use to retrieve the value from a {@link ResultSet}
		 * @param setValue the setter to use when setting parameters in a {@link PreparedStatement}
		 * @return this instance
		 */
		<C> B converter(Class<C> columnType, Converter<T, C> converter, GetValue<C> getValue, SetValue<C> setValue);

		/**
		 * Sets the actual string used as column name when inserting and updating.
		 * This column name is also used when selecting unless an {@link #expression(String)} has been specified.
		 * <p>A name which must be quoted in SQL, one which isn't in the case the database folds names to for example,
		 * is given quoted, {@code "\"verbatimLocality\""}.
		 * @param name the column name
		 * @return this instance
		 */
		B name(String name);

		/**
		 * The expression is used when the column is being selected or used in query conditions.
		 * @param expression the column expression to use when selecting
		 * @return this instance
		 */
		B expression(String expression);

		/**
		 * Specifies whether this column should be included during insert and update operations
		 * @param readOnly true if this column should be read-only
		 * @return this instance
		 */
		B readOnly(boolean readOnly);

		/**
		 * @param insertable specifies whether this column should be included during insert operations
		 * @return this instance
		 */
		B insertable(boolean insertable);

		/**
		 * @param updatable specifies whether this column is updatable
		 * @return this instance
		 */
		B updatable(boolean updatable);

		/**
		 * Specifies that the underlying table column has a default value
		 * @param withDefault true if the database column has a default value
		 * @return this instance
		 */
		B withDefault(boolean withDefault);

		/**
		 * Specifies whether this column should be grouped by.
		 * A column grouped by is not an aggregate function column, so true also specifies
		 * that this is not one, false leaving that as it is.
		 * @param groupBy true if this is a grouping column
		 * @return this instance
		 */
		B groupBy(boolean groupBy);

		/**
		 * Specifies whether this column is an aggregate function column.
		 * An aggregate function column is not grouped by, so true also specifies
		 * that this one is not, false leaving that as it is.
		 * @param aggregate true if this is an aggregate function column
		 * @return this instance
		 */
		B aggregate(boolean aggregate);

		/**
		 * <p>Specifies whether this column should be included by default when selecting.
		 * <p>Default true. A primary key column is always selected, an entity without it having no key.
		 * @param selected false if this column should not be selected by default
		 * @return this instance
		 * @throws IllegalStateException in case this is a primary key column and {@code selected} is false
		 */
		B selected(boolean selected);

		/**
		 * Specifies whether this column should be included when searching for an entity by a string value.
		 * Only applicable to attributes of type {@link java.sql.Types#VARCHAR}.
		 * @param searchable true if this column is a searchable column
		 * @return this instance
		 * @throws IllegalStateException in case this column type is not String
		 */
		B searchable(boolean searchable);
	}
}
