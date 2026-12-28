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
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.DefaultColumn.DefaultColumnDefiner;
import is.codion.framework.domain.entity.condition.ColumnConditions;

import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;


/**
 * An {@link Attribute} representing a table column.
 * <p>
 * Columns are attributes that map directly to database table columns, providing type-safe
 * access to column values and enabling query condition creation. They extend the base
 * {@link Attribute} interface with column-specific functionality for database operations.
 * <p>
 * Columns are declared in the domain API, and defined in the domain model:
 * {@snippet class = "is.codion.demos.chinook.javadoc.ColumnSnippets" region = "usage":
 * interface Track { // @start region=usage
 *   EntityType TYPE = DOMAIN.entityType("chinook.track");
 *
 *   // Column definitions
 *   Column<Long> ID = TYPE.longColumn("id");
 *   Column<String> NAME = TYPE.stringColumn("name");
 *   Column<String> COMPOSER = TYPE.stringColumn("composer");
 *   Column<Integer> MILLISECONDS = TYPE.integerColumn("milliseconds");
 *   Column<Integer> RATING = TYPE.integerColumn("rating");
 *   Column<BigDecimal> UNITPRICE = TYPE.bigDecimalColumn("unitprice");
 * }
 *
 * EntityDefinition track() {
 *   return Track.TYPE.as()
 *           .attributes(
 *                   Track.ID.as()
 *                           .primaryKey()
 *                           .generator(Generator.identity()),
 *                   Track.NAME.as()
 *                           .column()
 *                           .caption("Name")
 *                           .nullable(false)
 *                           .maximumLength(200),
 *                   Track.COMPOSER.as()
 *                           .column()
 *                           .caption("Composer")
 *                           .maximumLength(220),
 *                   Track.MILLISECONDS.as()
 *                           .column()
 *                           .caption("Duration")
 *                           .nullable(false),
 *                   Track.RATING.as()
 *                           .column()
 *                           .caption("Rating")
 *                           .nullable(false)
 *                           .defaultValue(5)
 *                           .range(1, 10),
 *                   Track.UNITPRICE.as()
 *                           .column()
 *                           .caption("Price")
 *                           .nullable(false)
 *                           .minimum(0)
 *                           .fractionDigits(2))
 *           .build();
 * } // @end}
 * <p>
 * Columns inherit from {@link ColumnConditions} to provide condition creation methods:
 * {@snippet class = "is.codion.demos.chinook.javadoc.ColumnSnippets" region = "conditions":
 * // Query condition usage (inherited from ColumnConditions) // @start region=conditions
 * List<Entity> bachTracks = connection.select(
 *         Track.COMPOSER.equalTo("Johann Sebastian Bach"));
 *
 * List<Entity> loveSongs = connection.select(
 *         Track.NAME.likeIgnoreCase("%love%"));
 *
 * List<Entity> longTracks = connection.select(
 *         Track.MILLISECONDS.greaterThanOrEqualTo(600_000));
 *
 * List<Entity> expensiveTracks = connection.select(
 *         Track.UNITPRICE.greaterThan(BigDecimal.valueOf(0.99)));
 *
 * // Complex conditions
 * List<Entity> liveAlbums = connection.select(and(
 *         Album.ARTIST_FK.in(artists),
 *         Album.TITLE.likeIgnoreCase("%live%"))); // @end}
 * @param <T> the column value type
 * @see ColumnConditions
 * @see #as()
 */
public sealed interface Column<T> extends Attribute<T>, ColumnConditions<T> permits DefaultColumn {

	/**
	 * @return a {@link ColumnDefiner} for this column
	 */
	ColumnDefiner<T> as();

	/**
	 * Returns a {@link ColumnDefinition.Builder} for this column, configured by the given template.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.ColumnSnippets" region = "template":
	 * Customer.LASTNAME.as(REQUIRED_SEARCHABLE) // @start region=template
	 *         .maximumLength(20); // @end}
	 * <p>The template is applied first, any subsequent configuration overriding it.
	 * @param template the column template
	 * @return a {@link ColumnDefinition.Builder} configured by the given template
	 */
	ColumnDefinition.Builder<T, ?> as(ColumnTemplate<T> template);

	/**
	 * Creates a new {@link Column}, associated with the given entityType.
	 * <p>Used by {@link EntityType}, applications use {@link EntityType#column(String, Class)}.
	 * @param entityType the entityType owning this column
	 * @param name the column name
	 * @param type the class representing the column value type
	 * @param <T> the column type
	 * @return a new {@link Column}
	 */
	static <T> Column<T> column(EntityType entityType, String name, Class<T> type) {
		return new DefaultColumn<>(name, type, entityType);
	}

	/**
	 * Provides {@link ColumnDefinition.Builder} instances.
	 * @param <T> the column type
	 */
	sealed interface ColumnDefiner<T> permits DefaultColumnDefiner {

		/**
		 * Creates a new {@link ColumnDefinition.Builder} instance.
		 * @param <B> the builder type
		 * @return a new {@link ColumnDefinition.Builder}
		 */
		<B extends ColumnDefinition.Builder<T, B>> ColumnDefinition.Builder<T, B> column();

		/**
		 * Returns a new {@link ColumnDefinition.Builder} instance, with the primary key index 0.
		 * Note that this renders this column non-null and non-updatable by default, this can be
		 * reverted by setting it as updatable and/or nullable after defining a primary key column.
		 * {@snippet class = "is.codion.demos.world.javadoc.ColumnSnippets" region = "primaryKey":
		 * Country.CODE.as() // @start region=primaryKey
		 *         .primaryKey()
		 *         .caption("Code")
		 *         .updatable(true); // @end}
		 * @param <B> the builder type
		 * @return a new {@link ColumnDefinition.Builder} with primary key index 0
		 * @see ColumnDefinition.Builder#nullable(boolean)
		 * @see ColumnDefinition.Builder#updatable(boolean)
		 */
		<B extends ColumnDefinition.Builder<T, B>> ColumnDefinition.Builder<T, B> primaryKey();

		/**
		 * Returns a new {@link ColumnDefinition.Builder} instance, with the given primary key index.
		 * Note that this renders this column non-null and non-updatable by default, this can be
		 * reverted by setting it as updatable and/or nullable after defining a primary key column.
		 * {@snippet class = "is.codion.demos.world.javadoc.ColumnSnippets" region = "primaryKeyIndex":
		 * CountryLanguage.TYPE.as() // @start region=primaryKeyIndex
		 *         .attributes(
		 *                 CountryLanguage.COUNTRY_CODE.as()
		 *                         .primaryKey(0)
		 *                         .updatable(true),
		 *                 CountryLanguage.LANGUAGE.as()
		 *                         .primaryKey(1)
		 *                         .caption("Language")
		 *                         .updatable(true))
		 *         .build(); // @end}
		 * @param index the zero-based index of this column in the primary key
		 * @param <B> the builder type
		 * @return a new {@link ColumnDefinition.Builder} with the given primary key index
		 * @throws IllegalArgumentException in case index is a negative number
		 * @see ColumnDefinition.Builder#nullable(boolean)
		 * @see ColumnDefinition.Builder#updatable(boolean)
		 */
		<B extends ColumnDefinition.Builder<T, B>> ColumnDefinition.Builder<T, B> primaryKey(int index);

		/**
		 * Creates a new {@link ColumnDefinition.Builder} instance, based on a subquery.
		 * @param subquery the sql query
		 * @param <B> the builder type
		 * @return a new {@link ColumnDefinition.Builder}
		 */
		<B extends ColumnDefinition.Builder<T, B>> ColumnDefinition.Builder<T, B> subquery(String subquery);

		/**
		 * Creates a new {@link ColumnDefinition.Builder} instance, based on a subquery selecting the value of the given
		 * column from the row the given foreign key references, null in case it references none.
		 * {@snippet class = "is.codion.demos.world.javadoc.ColumnSnippets" region = "referencedValue":
		 * City.CONTINENT.as() // @start region=referencedValue
		 *         .subquery(City.COUNTRY_FK, Country.CONTINENT)
		 *         .caption("Continent"); // @end}
		 * <p>The column is read-only and, unlike a {@link Property.PropertyDefiner#denormalized() denormalized} property, it can
		 * be used in a condition and to order by, and a foreign key can be based on it. Its value is the one in the database
		 * when the entity was selected, not changing with the foreign key in memory.
		 * <p>The foreign key, as well as the value, can be based on such a column in turn, for a value more than one
		 * reference away.
		 * <p>A {@link ColumnDefinition.Builder#converter(Class, Converter) converter} specified for the column containing the
		 * value must be specified for this one as well, defining the entities failing in case their SQL types differ.
		 * @param foreignKey the foreign key, from the same entity as this column
		 * @param value the column containing the value, from the entity referenced
		 * @param <B> the builder type
		 * @return a new {@link ColumnDefinition.Builder}
		 * @throws IllegalArgumentException in case the foreign key is not from the same entity as this column, or the value
		 * is not from the entity it references
		 */
		<B extends ColumnDefinition.Builder<T, B>> ColumnDefinition.Builder<T, B> subquery(ForeignKey foreignKey, Column<T> value);
	}

	/**
	 * Converts to and from SQL values, such as integers being used to represent booleans in a database.
	 * <p> By default, a {@link Converter} is not expected to handle null values, with null values automatically converted to/from null column values.
	 * <p> If a {@link Converter} needs to handle null values as well as non-null values {@link #handlesNull()} must be overridden to return true.
	 * @param <T> the type of the value
	 * @param <C> the type of the underlying column
	 */
	interface Converter<T, C> {

		/**
		 * Unless a Converter handles null, null values are automatically converted to null column values.
		 * @return true if this Converter handles the null value, default false
		 */
		default boolean handlesNull() {
			return false;
		}

		/**
		 * Translates the given value into a sql value, usually this is not required
		 * but for certain types this may be necessary, such as boolean values where
		 * the values are represented by a non-boolean data type in the underlying database
		 * @param value the value to translate, not null unless {@link #handlesNull()} is overridden
		 * @param statement the statement using the value
		 * @return the sql value used to represent the given value
		 * @throws SQLException in case of an exception
		 */
		@Nullable C toColumn(@Nullable T value, Statement statement) throws SQLException;

		/**
		 * Translates the given sql column value into a column value.
		 * @param columnValue the sql value to translate from, not null unless {@link #handlesNull()} is overridden
		 * @return the value of sql {@code columnValue}
		 * @throws SQLException in case of an exception
		 */
		@Nullable T fromColumn(@Nullable C columnValue) throws SQLException;
	}

	/**
	 * Generates column values for entities on insert.
	 * <p>
	 * Generators fall into two categories:
	 * <ol>
	 *   <li><strong>Pre-insert generators</strong> - Fetch or generate the column value before the row is inserted
	 *   <li><strong>Post-insert generators</strong> - The database automatically sets the column value on insert (identity columns, triggers)
	 * </ol>
	 * <p>
	 * Implementations should override either {@code beforeInsert()} or {@code afterInsert()}:
	 * <ul>
	 *   <li>If {@link #inserted()} returns true, the generated value is included in the insert statement
	 *       and {@link #beforeInsert(Entity, Column, Database, Connection)} should be used
	 *   <li>If {@link #inserted()} returns false, the database generates the value automatically
	 *       and {@link #afterInsert(Entity, Column, Database, Statement)} should be used
	 * </ul>
	 * <p>
	 * The common generators are provided by {@link #identity()}, {@link #sequence(String)} and {@link #queried(String)}.
	 * A custom generator, setting a random UUID as the key:
	 * {@snippet class = "is.codion.demos.chinook.javadoc.ColumnSnippets" region = "generator":
	 * class UUIDGenerator implements Generator<String> { // @start region=generator
	 *
	 *   @Override
	 *   public void beforeInsert(Entity entity, Column<String> column, Database database, Connection connection) {
	 *     // Only generate if not already set
	 *     if (!entity.present(column)) {
	 *       entity.set(column, UUID.randomUUID().toString());
	 *     }
	 *   }
	 * } // @end}
	 * @param <T> the generated column type
	 * @see #sequence(String)
	 * @see #identity()
	 * @see #queried(String)
	 * @see #automatic(String)
	 * @see #defaulting()
	 * @see #preserving(Generator)
	 */
	interface Generator<T> {

		/**
		 * The default implementation returns true.
		 * <p>
		 * An insert writes the columns the entity holds a value for once {@link #beforeInsert(Entity, Column, Database, Connection)}
		 * has run, null included, so a generator returning true can leave its column out of an insert by removing its value.
		 * @return true if the generated value should be included in the
		 * insert query when entities using this generator are inserted
		 */
		default boolean inserted() {
			return true;
		}

		/**
		 * Prepares the given entity for insert, that is, generates and fetches any required values
		 * and populates the column value in the entity.
		 * The default implementation does nothing, override to implement.
		 * @param entity the entity about to be inserted
		 * @param column the column which value is being generated
		 * @param database the database
		 * @param connection the connection to use
		 * @throws SQLException in case of an exception
		 */
		default void beforeInsert(Entity entity, Column<T> column, Database database, Connection connection) throws SQLException {/*for overriding*/}

		/**
		 * Prepares the given entity after insert, that is, fetches automatically generated values
		 * and populates the column value in the entity.
		 * The default implementation does nothing, override to implement.
		 * @param entity the inserted entity
		 * @param column the column which value is being generated
		 * @param database the database
		 * @param statement the insert statement
		 * @throws SQLException in case of an exception
		 */
		default void afterInsert(Entity entity, Column<T> column, Database database, Statement statement) throws SQLException {/*for overriding*/}

		/**
		 * Specifies whether this {@link Generator} relies on the insert statement to return the generated column values via the resulting
		 * {@link Statement#getGeneratedKeys()} resultSet, accessible in {@link #afterInsert(Entity, Column, Database, Statement)}.
		 * The insert asks for the columns of such generators by name, in the case the database stores an unquoted name in.
		 * The default implementation returns false.
		 * @param columnDefinition the definition of the column which value is being generated
		 * @return true if the generated column values should be returned via the insert statement resultSet
		 * @see Statement#getGeneratedKeys()
		 * @see java.sql.Connection#prepareStatement(String, String[])
		 */
		default boolean generatedKeys(ColumnDefinition<T> columnDefinition) {
			return false;
		}

		/**
		 * Indicates an identity column based generator.
		 * @param <T> the column type
		 */
		sealed interface Identity<T> extends Generator<T> permits IdentityGenerator {}

		/**
		 * Indicates a preserving column based generator.
		 * @param <T> the column type
		 */
		sealed interface Preserving<T> extends Generator<T> permits PreservingGenerator {}

		/**
		 * Instantiates a generator which fetches column values from a sequence prior to insert.
		 * {@snippet class = "is.codion.demos.world.javadoc.ColumnSnippets" region = "sequence":
		 * // Oracle or PostgreSQL sequence // @start region=sequence
		 * City.TYPE.as()
		 *         .attributes(
		 *                 City.ID.as()
		 *                         .primaryKey()
		 *                         .generator(Generator.sequence("world.city_seq")))
		 *         .build();
		 *
		 * // Usage - the key is fetched from the sequence before insert
		 * Entity city = entities.entity(City.TYPE)
		 *         .with(City.NAME, "Akureyri")
		 *         .with(City.COUNTRY_FK, iceland)
		 *         .with(City.POPULATION, 20_000)
		 *         .build();
		 *
		 * Entity.Key key = connection.insert(city);
		 * Integer generatedId = key.get(City.ID); // @end}
		 * @param <T> the generated column type
		 * @param sequenceName the sequence name
		 * @return a sequence based generator
		 */
		static <T> Generator<T> sequence(String sequenceName) {
			return new SequenceGenerator<>(sequenceName);
		}

		/**
		 * Instantiates a generator which fetches column values using the given query prior to insert.
		 * {@snippet class = "is.codion.demos.chinook.javadoc.ColumnSnippets" region = "queried":
		 * // Custom query-based key generation, such as a function call // @start region=queried
		 * Invoice.TYPE.as()
		 *         .attributes(
		 *                 Invoice.ID.as()
		 *                         .primaryKey()
		 *                         .generator(Generator.queried("SELECT chinook.next_invoice_id()")))
		 *         .build();
		 *
		 * // Usage - the key is fetched before insert
		 * Entity invoice = entities.entity(Invoice.TYPE)
		 *         .with(Invoice.CUSTOMER_FK, customer)
		 *         .with(Invoice.DATE, LocalDate.now())
		 *         .build();
		 *
		 * Entity.Key key = connection.insert(invoice);
		 * Long generatedId = key.get(Invoice.ID); // @end}
		 * @param <T> the generated column type
		 * @param query a query for retrieving the column value
		 * @return a query based column generator
		 */
		static <T> Generator<T> queried(String query) {
			return new QueryGenerator<>(query);
		}

		/**
		 * Instantiates a generator which fetches automatically incremented column values after insert.
		 * Note that H2 and SQL Server do not support this, use {@link #identity()} for those.
		 * @param <T> the generated column type
		 * @param valueSource the value source, whether a sequence or a table name
		 * @return an auto-increment based column value generator
		 */
		static <T> Generator<T> automatic(String valueSource) {
			return new AutomaticGenerator<>(valueSource);
		}

		/**
		 * Returns a column value generator based on an IDENTITY type column.
		 * {@snippet class = "is.codion.demos.chinook.javadoc.ColumnSnippets" region = "identity":
		 * // SQL Server, MySQL auto-increment, or similar // @start region=identity
		 * Customer.TYPE.as()
		 *         .attributes(
		 *                 Customer.ID.as()
		 *                         .primaryKey()
		 *                         .generator(Generator.identity()))
		 *         .build();
		 *
		 * // Usage - the database generates the key on insert
		 * Entity customer = entities.entity(Customer.TYPE)
		 *         .with(Customer.FIRSTNAME, "John")
		 *         .with(Customer.LASTNAME, "Doe")
		 *         .with(Customer.EMAIL, "john@example.com")
		 *         .build();
		 *
		 * Entity.Key key = connection.insert(customer);
		 * Long generatedId = key.get(Customer.ID); // @end}
		 * The value is read from the insert's {@link Statement#getGeneratedKeys()}, by the column's name, or the one
		 * column there is, whatever the driver names it, SQLite's {@code last_insert_rowid()} for an
		 * {@code INTEGER PRIMARY KEY} for example.
		 * @param <T> the generated column type
		 * @return an identity based generated column value generator
		 * @see Statement#getGeneratedKeys()
		 */
		static <T> Identity<T> identity() {
			return new IdentityGenerator<>();
		}

		/**
		 * Returns a generator inserting the value the entity holds as it is, the given generator making one where it holds
		 * none, or null: a key copied from another database kept, as a row copied to an embedded one, while a row
		 * inserted without one gets a key generated.
		 * <p>
		 * An entity copied to be inserted as a new row therefore keeps the key of the one copied, refused as a duplicate,
		 * unless cleared, {@link is.codion.framework.domain.entity.Entity.Builder#clearPrimaryKey()}. An editor's insert of
		 * an existing entity leaves its generated values out, a new row whatever the generator.
		 * <p>
		 * A key given does not advance the database's identity or sequence, so a database where both are inserted must
		 * keep the two apart, its identity column accepting a value given, {@code generated by default as identity}, not
		 * {@code generated always}.
		 * @param generator the generator making the value where the entity holds none
		 * @param <T> the generated column type
		 * @return a generator preserving a value given
		 */
		static <T> Preserving<T> preserving(Generator<T> generator) {
			return new PreservingGenerator<>(generator);
		}

		/**
		 * Returns a generator leaving the column out of the insert, so that its default makes the value, a UUID made by
		 * {@code default random_uuid()} or a time by {@code default current_timestamp} for example, rather than the
		 * application. A value the entity holds is not inserted, the column's default making it all the same, and
		 * {@link #preserving(Generator) preserving(defaulting())} inserts a value given, as a row copied from
		 * another database keeping its UUID.
		 * <p>
		 * A value which is not part of the primary key comes back with the row where the insert selects it, as
		 * {@code insertSelect()} and an editor's insert do. A key, by which the row is selected, is read back from the
		 * generated keys the JDBC driver returns, so the driver must return a column made by its default there, as H2's
		 * does. Some return identity or auto-increment columns only.
		 * @param <T> the generated column type
		 * @return a generator leaving the value to the column's default
		 */
		static <T> Generator<T> defaulting() {
			return new DefaultingGenerator<>();
		}

		/**
		 * Returns a generator making a random UUID, {@link UUID#randomUUID()}, before insert, for a database without a
		 * function making one, SQLite for example, or where the value is wanted without reading it back.
		 * Each insert gets a new one, replacing a value the entity holds, as {@link #sequence(String)} does, and
		 * {@link #preserving(Generator) preserving(uuid())} inserts a value given, as a row copied from another database
		 * keeping its UUID.
		 * @return a random UUID generator
		 */
		static Generator<UUID> uuid() {
			return new UuidGenerator();
		}
	}
}
