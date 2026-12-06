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
 * Copyright (c) 2008 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.test;

import is.codion.common.db.exception.DatabaseException;
import is.codion.common.utilities.proxy.ProxyBuilder;
import is.codion.common.utilities.proxy.ProxyBuilder.ProxyMethod;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.exception.EntityNotFoundException;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.Domain;
import is.codion.framework.domain.db.SchemaDomain;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;

import org.junit.jupiter.api.AfterEach;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * A class for unit testing a domain model.
 * <p>The connection is closed via {@link #close()}, which runs automatically after each test
 * method when this class is extended, being {@link AfterEach} annotated. When used programmatically,
 * close explicitly or via try-with-resources.
 */
public class DomainTest implements AutoCloseable {

	private static final String TEST_USER = "codion.test.user";
	private static final int SELECT_LIMIT = 10;
	// the products of the databases without a type keeping an offset or the instant, keeping an OffsetDateTime or an
	// Instant in a timestamp or as text, Db2 including the platform, DB2/LINUXX8664 for example
	private static final List<String> WITHOUT_ZONED_TYPES = asList("Apache Derby", "DB2", "SQLite");

	private final LocalEntityConnection connection;
	private final Function<EntityConnection, EntityFactory> entityFactory;

	/**
	 * Instantiates a new DomainTest, using the user specified by the 'codion.test.user' system property.
	 * @param domain the domain model
	 */
	public DomainTest(Domain domain) {
		this(domain, testUser());
	}

	/**
	 * Instantiates a new DomainTest.
	 * @param domain the domain model
	 * @param entityFactory provides the factory used to create test entities
	 */
	public DomainTest(Domain domain, Function<EntityConnection, EntityFactory> entityFactory) {
		this(domain, entityFactory, testUser());
	}

	/**
	 * Instantiates a new DomainTest.
	 * @param domain the domain model
	 * @param user the user to use when running the tests
	 */
	public DomainTest(Domain domain, User user) {
		this(domain, EntityFactory::entityFactory, user);
	}

	/**
	 * Instantiates a new DomainTest.
	 * @param domain the domain model
	 * @param entityFactory provides the factory used to create test entities
	 * @param user the user to use when running the tests
	 */
	public DomainTest(Domain domain, Function<EntityConnection, EntityFactory> entityFactory, User user) {
		this.connection = LocalEntityConnection.builder()
						.domain(requireNonNull(domain))
						.user(requireNonNull(user))
						.build();
		this.entityFactory = requireNonNull(entityFactory);
	}

	/**
	 * @return the domain entities
	 */
	public final Entities entities() {
		return connection.entities();
	}

	/**
	 * Runs the insert/update/select/delete tests for the given entityType, within a
	 * transaction which is rolled back, leaving the connection ready for the next call.
	 * The values inserted and updated are compared with those selected afterwards, a {@link BigDecimal}
	 * regardless of its scale and an {@link OffsetDateTime} by its instant, a database keeping the instant
	 * alone returning it in an offset of its own.
	 * <p>
	 * Before that, a timestamp column written with a zone, an {@link OffsetDateTime} or an {@link Instant}, fails when
	 * its database type has none, and one written without, a {@link LocalDateTime}, when its database type has one,
	 * the types as the domain generator maps them, on a database with types of both kinds, not Derby, Db2 or SQLite.
	 * Either way the values written would pass the tests in one time zone and be wrong across zones. A read-only entity,
	 * only selected, is not checked.
	 * @param entityType the type of the entity to test
	 * @throws DatabaseException in case of an exception
	 */
	public final void test(EntityType entityType) {
		EntityConnection connection = this.connection;
		connection.startTransaction();
		try {
			EntityConnection proxyConnection = proxyConnection(connection);
			if (entities().definition(entityType).readOnly()) {
				testSelect(entityType, proxyConnection);
			}
			else {
				testColumnTypes(entities().definition(entityType));
				EntityFactory factory = entityFactory.apply(proxyConnection);
				Entity entity = testInsert(factory.entity(entityType), proxyConnection);
				factory.modify(entity);
				testUpdate(entity, proxyConnection);
				testSelect(entity, proxyConnection);
				testDelete(entity, proxyConnection);
			}
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	/**
	 * Closes the connection. Runs automatically after each test method when this class is extended.
	 */
	@AfterEach
	@Override
	public final void close() {
		connection.close();
	}

	/**
	 * Handles creating and modifying entities used for testing.
	 */
	public interface EntityFactory {

		/**
		 * Initializes the Entity instance on which to run the tests, by default this method creates an instance filled with random values.
		 * @param entityType the entityType for which to initialize an entity instance for testing
		 * @return the entity instance to use for testing the entity type
		 * @throws DatabaseException in case of an exception
		 */
		Entity entity(EntityType entityType);

		/**
		 * Initializes an Entity instance to reference via the given foreign key. The entity returned by this method must exist
		 * in the database, so it can either return an entity with a known hard-coded primary key value or return a newly inserted one.
		 * By default, this method returns a newly inserted Entity populated with random values.
		 * Note that this default implementation returns an empty Optional in case the referenced entity type is read-only.
		 * @param foreignKey the foreign key referencing the entity
		 * @return an entity for the given foreign key or an empty Optional if none is required
		 * @throws DatabaseException in case of an exception
		 */
		Optional<Entity> entity(ForeignKey foreignKey);

		/**
		 * Modifies one or more values in {@code entity}, for the update test.
		 * If the returned entity is not modified, the update test will not be run.
		 * The default implementation populates the entity with random values.
		 * @param entity the entity to modify
		 * @throws DatabaseException in case of an exception
		 */
		void modify(Entity entity);

		/**
		 * Returns an {@link EntityFactory} creating and modifying entities with random values, inserting the
		 * ones referenced via foreign keys, the one a {@link DomainTest} uses unless given another.
		 * Extend {@link AbstractEntityFactory} to control the values for a domain.
		 * @param connection the connection to use
		 * @return a new {@link EntityFactory} instance
		 */
		static EntityFactory entityFactory(EntityConnection connection) {
			return new DefaultEntityFactory(connection);
		}
	}

	/**
	 * @return the EntityConnection instance used by this DomainTest
	 */
	protected final EntityConnection connection() {
		return connection;
	}

	private void testColumnTypes(EntityDefinition definition) {
		List<ColumnDefinition<?>> columns = definition.columns().definitions().stream()
						.filter(column -> column.insertable() || column.updatable())
						.filter(column -> column.sqlType() == Types.TIMESTAMP || column.sqlType() == Types.TIMESTAMP_WITH_TIMEZONE)
						.collect(toList());
		if (columns.isEmpty()) {
			return;
		}
		try {
			Connection jdbcConnection = connection.connection();
			String productName = jdbcConnection.getMetaData().getDatabaseProductName();
			if (WITHOUT_ZONED_TYPES.stream().anyMatch(productName::startsWith)) {
				return;
			}
			try (Statement statement = jdbcConnection.createStatement();
					 ResultSet resultSet = statement.executeQuery("select " + columns.stream()
									 .map(ColumnDefinition::name)
									 .collect(joining(", ")) + " from " + definition.table() + " where 1 = 0")) {
				ResultSetMetaData metaData = resultSet.getMetaData();
				List<Class<?>> types = SchemaDomain.columnTypes(metaData, productName);
				for (int i = 0; i < columns.size(); i++) {
					ColumnDefinition<?> column = columns.get(i);
					boolean zoned = column.sqlType() == Types.TIMESTAMP_WITH_TIMEZONE;
					boolean zonedType = types.get(i).equals(OffsetDateTime.class) || types.get(i).equals(Instant.class);
					if (zoned && types.get(i).equals(LocalDateTime.class) || !zoned && zonedType) {
						fail("Column " + column.attribute() + ", " + column.attribute().type().get().getSimpleName()
										+ (zoned ? ", written with a zone, is of a database type without one, " :
										", written without a zone, is of a database type with one, ") + metaData.getColumnTypeName(i + 1));
					}
				}
			}
		}
		catch (SQLException e) {
			throw new DatabaseException(e);
		}
	}

	/**
	 * Tests inserting the given entity
	 * @param entity the entity to test insert for
	 * @param connection the connection to use
	 * @return the same entity retrieved from the database after the insert
	 * @throws DatabaseException in case of an exception
	 */
	private static Entity testInsert(Entity entity, EntityConnection connection) {
		if (entity == null) {
			throw new IllegalStateException("EntityFactory.entity() must return a non-null entity");
		}
		try {
			Entity insertedEntity = connection.insertSelect(entity);
			assertEquals(entity.primaryKey(), insertedEntity.primaryKey());
			assertTrue(entity.primaryKey().present());
			entity.definition().columns().definitions().stream()
							.filter(ColumnDefinition::insertable)
							.forEach(columnDefinition -> assertValueEqual(columnDefinition, entity, insertedEntity));

			return insertedEntity;
		}
		catch (EntityNotFoundException e) {
			fail("Inserted entity of type " + entity.type() + " not returned by select after insert");
			throw e;
		}
	}

	/**
	 * Tests selecting the given entity.
	 * @param entity the entity to test selecting
	 * @param connection the connection to use
	 * @throws DatabaseException in case of an exception
	 */
	private static void testSelect(Entity entity, EntityConnection connection) {
		assertEquals(entity, connection.select(entity.primaryKey()),
						"Entity of type " + entity.type() + " failed equals comparison");
	}

	/**
	 * Tests selecting multiple entities of the given type.
	 * @param entityType the entityType
	 * @param connection the connection to use
	 * @throws DatabaseException in case of an exception
	 */
	private static void testSelect(EntityType entityType, EntityConnection connection) {
		connection.select(Select.all(entityType)
						.limit(SELECT_LIMIT));
	}

	/**
	 * Test updating the given entity, if the entity is not modified this test does nothing
	 * @param entity the entity to test updating
	 * @param foreignKeyEntities the entities referenced via foreign keys
	 * @param connection the connection to use
	 * @throws DatabaseException in case of an exception
	 */
	private static void testUpdate(Entity entity, EntityConnection connection) {
		if (!entity.modified()) {
			return;
		}

		Entity updatedEntity = connection.updateSelect(entity);
		assertEquals(entity.primaryKey(), updatedEntity.primaryKey());
		entity.definition().columns().definitions().stream()
						.filter(ColumnDefinition::updatable)
						.forEach(columnDefinition -> assertValueEqual(columnDefinition, entity, updatedEntity));
	}

	/**
	 * Test deleting the given entity
	 * @param entity the entity to test deleting
	 * @param connection the connection to use
	 * @throws DatabaseException in case of an exception
	 */
	private static void testDelete(Entity entity, EntityConnection connection) {
		connection.delete(Entity.primaryKeys(singletonList(entity)));
		boolean caught = false;
		try {
			connection.select(entity.primaryKey());
		}
		catch (EntityNotFoundException e) {
			caught = true;
		}
		assertTrue(caught, "Entity of type " + entity.type() + " failed delete test");
	}

	private static void assertValueEqual(ColumnDefinition<?> columnDefinition, Entity original, Entity updated) {
		Object originalValue = original.get(columnDefinition.attribute());
		Object updatedValue = updated.get(columnDefinition.attribute());
		String message = createMessage(columnDefinition.attribute(), originalValue, updatedValue);
		if (columnDefinition.attribute().type().isBigDecimal()) {//special case, scale is not necessarily the same, hence not equal
			assertTrue((updatedValue == originalValue) || (updatedValue != null
							&& ((BigDecimal) updatedValue).compareTo((BigDecimal) originalValue) == 0));
		}
		else if (columnDefinition.attribute().type().isByteArray() && columnDefinition.selected()) {
			assertArrayEquals((byte[]) originalValue, (byte[]) updatedValue, message);
		}
		else if (columnDefinition.attribute().type().isOffsetDateTime() && originalValue != null && updatedValue != null) {
			// by instant, a database keeping the instant alone returning it in an offset of its own
			assertTrue(((OffsetDateTime) originalValue).isEqual((OffsetDateTime) updatedValue), message);
		}
		else {
			assertEquals(originalValue, updatedValue, message);
		}
	}

	private static String createMessage(Column<?> column, Object originalValue, Object updatedValue) {
		return "Values of column " + column + " should be equal ["
						+ originalValue + (originalValue != null ? (" (" + originalValue.getClass() + ")") : "") + ", "
						+ updatedValue + (updatedValue != null ? (" (" + updatedValue.getClass() + ")") : "") + "]";
	}

	private static EntityConnection proxyConnection(EntityConnection connection) {
		ProxyMethod<EntityConnection> throwException = parameters -> {
			throw new IllegalStateException("Neither transaction or connection can be closed during a test");
		};

		return ProxyBuilder.of(EntityConnection.class)
						.delegate(connection)
						.method("commitTransaction", throwException)
						.method("rollbackTransaction", throwException)
						.method("close", throwException)
						.build();
	}

	private static User testUser() {
		String testUser = System.getProperty(TEST_USER);
		if (testUser == null) {
			throw new IllegalStateException("Required property '" + TEST_USER + "' not set");
		}

		return User.parse(testUser);
	}
}
