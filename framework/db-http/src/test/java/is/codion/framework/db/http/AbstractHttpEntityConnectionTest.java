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
 * Copyright (c) 2017 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.db.http;

import is.codion.common.db.database.Database;
import is.codion.common.db.database.Database.Lock;
import is.codion.common.db.exception.AuthenticationException;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.ErrorType;
import is.codion.common.db.exception.Operation;
import is.codion.common.db.exception.ReferentialIntegrityException;
import is.codion.common.db.exception.UniqueConstraintException;
import is.codion.common.rmi.client.Clients;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.QueryCache;
import is.codion.framework.db.EntityConnection.Savepoint;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.EntityConnection.Update;
import is.codion.framework.db.EntityConnection.Values;
import is.codion.framework.db.exception.EntityModifiedException;
import is.codion.framework.db.exception.EntityNotFoundException;
import is.codion.framework.db.exception.MultipleEntitiesFoundException;
import is.codion.framework.db.http.TestDomain.Department;
import is.codion.framework.db.http.TestDomain.Employee;
import is.codion.framework.db.http.TestDomain.Locations.Location;
import is.codion.framework.db.rmi.ServerEntityConnection;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.report.Report;
import is.codion.framework.server.AbstractServerEntityConnection;
import is.codion.framework.server.EntityServer;
import is.codion.framework.server.EntityServerConfiguration;
import is.codion.framework.servlet.EntityService;
import is.codion.framework.servlet.EntityServiceFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.ResourceBundle;

import static is.codion.framework.db.EntityConnection.Count.all;
import static is.codion.framework.db.EntityConnection.Count.where;
import static is.codion.framework.db.EntityConnection.transaction;
import static is.codion.framework.domain.entity.condition.Condition.key;
import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.*;

abstract class AbstractHttpEntityConnectionTest {

	private static EntityServer server;

	private final HttpEntityConnection.Builder builder;
	private final EntityConnection connection;

	protected AbstractHttpEntityConnectionTest(HttpEntityConnection.Builder builder) {
		this.builder = builder;
		this.connection = builder.build();
	}

	@BeforeAll
	public static void setUp() throws Exception {
		server = EntityServer.startServer(configure());
	}

	@AfterAll
	public static void tearDown() {
		server.shutdown();
		deconfigure();
	}

	@Test
	void executeProcedure() {
		connection.execute(TestDomain.PROCEDURE, asList("one", "two"));
	}

	@Test
	void executeFunction() {
		assertEquals(asList(1, 2, 3), connection.execute(TestDomain.FUNCTION, asList("one", "two")));
	}

	@Test
	void executeFunctionReturningEntity() {
		Entity department = connection.execute(TestDomain.ENTITY_FUNCTION, 10L);
		assertEquals(Department.TYPE, department.type());
		assertEquals("ACCOUNTING", department.get(Department.NAME));
	}

	@Test
	void executeFunctionReturningEntities() {
		List<Entity> departments = connection.execute(TestDomain.ENTITIES_FUNCTION, null);
		assertEquals(4, departments.size());
		//the element type survives, a raw List would hold LinkedHashMaps
		assertEquals(Department.TYPE, departments.get(0).type());
	}

	@Test
	void executeFunctionReturningGenericDtoList() {
		List<TestDomain.Dto> parameter = asList(new TestDomain.Dto("one", 1), new TestDomain.Dto("two", 2));
		List<TestDomain.Dto> result = connection.execute(TestDomain.DTO_FUNCTION, parameter);
		//guards the generics fix, a TypeReference<List<Dto>> registered as its raw type
		//leaves both the parameter and the return value a List<LinkedHashMap>
		assertEquals(parameter, result);
		assertEquals(TestDomain.Dto.class, result.get(0).getClass());
	}

	@Test
	void executeFunctionReturningPrimitive() {
		assertEquals(42, connection.execute(TestDomain.INTEGER_FUNCTION, 41));
	}

	@Test
	void executeFunctionWithTemporalValues() {
		assertEquals(LocalDate.of(2026, 11, 28), connection.execute(TestDomain.DATE_FUNCTION, LocalDate.of(2026, 11, 27)));
	}

	@Test
	void selectTemporalColumnValues() {
		List<LocalDate> hiredates = connection.values(Employee.HIREDATE, Employee.HIREDATE.isNotNull());
		assertFalse(hiredates.isEmpty());
		//distinct values
		assertEquals(connection.select(Employee.HIREDATE.isNotNull()).stream()
						.map(employee -> employee.get(Employee.HIREDATE))
						.collect(toSet()), new HashSet<>(hiredates));
	}

	@Test
	void executeFunctionReturningNull() {
		assertNull(connection.execute(TestDomain.NULL_FUNCTION, null));
	}

	@Test
	void report() {
		String result = connection.report(TestDomain.REPORT, "");
		assertNotNull(result);
	}

	@Test
	void byteArrayReport() {
		//the bytes cross both tiers, JSON base64-encodes them, the serial tier serializes them
		byte[] result = connection.report(TestDomain.BYTE_ARRAY_REPORT, "");
		assertArrayEquals(new byte[] {'%', 'P', 'D', 'F'}, result);
	}

	@Test
	void insert() {
		Entity entity = connection.entities().entity(Department.TYPE)
						.with(Department.ID, 33L)
						.with(Department.NAME, "name")
						.with(Department.LOCATION, "loc")
						.build();
		Entity.Key key = connection.insert(entity);
		assertEquals(Long.valueOf(33), key.value());
		connection.delete(key);
	}

	@Test
	void insertMultiple() {
		Entity dept1 = connection.entities().entity(Department.TYPE)
						.with(Department.ID, 77L)
						.with(Department.NAME, "dept1")
						.with(Department.LOCATION, "loc1")
						.build();
		Entity dept2 = connection.entities().entity(Department.TYPE)
						.with(Department.ID, 78L)
						.with(Department.NAME, "dept2")
						.with(Department.LOCATION, "loc2")
						.build();
		Collection<Entity.Key> keys = connection.insert(asList(dept1, dept2));
		assertEquals(2, keys.size());
		connection.delete(keys);
	}

	@Test
	void insertSelectMultiple() {
		Entity dept1 = connection.entities().entity(Department.TYPE)
						.with(Department.ID, 79L)
						.with(Department.NAME, "dept3")
						.with(Department.LOCATION, "loc3")
						.build();
		Entity dept2 = connection.entities().entity(Department.TYPE)
						.with(Department.ID, 80L)
						.with(Department.NAME, "dept4")
						.with(Department.LOCATION, "loc4")
						.build();
		Collection<Entity> inserted = connection.insertSelect(asList(dept1, dept2));
		assertEquals(2, inserted.size());
		connection.delete(Entity.primaryKeys(inserted));
	}

	@Test
	void selectByKey() {
		Entity.Key key = connection.entities().primaryKey(Department.TYPE, 10L);
		Collection<Entity> depts = connection.select(singletonList(key));
		assertEquals(1, depts.size());
	}

	@Test
	void selectByKeyDifferentEntityTypes() {
		Entity.Key deptKey = connection.entities().primaryKey(Department.TYPE, 10L);
		Entity.Key empKey = connection.entities().primaryKey(Employee.TYPE, 8);

		Collection<Entity> selected = connection.select(asList(deptKey, empKey));
		assertEquals(2, selected.size());
	}

	@Test
	void update() {
		Entity department = connection.selectSingle(Department.NAME.equalTo("ACCOUNTING"));
		department.set(Department.NAME, "TEstING");
		connection.update(department);
		department = connection.selectSingle(Department.ID.equalTo(department.get(Department.ID)));
		assertEquals("TEstING", department.get(Department.NAME));
		department.set(Department.NAME, "ACCOUNTING");
		connection.update(department);
	}

	@Test
	void updateSelect() {
		Entity department = connection.selectSingle(Department.NAME.equalTo("ACCOUNTING"));
		department.set(Department.NAME, "TEstING");
		department = connection.updateSelect(department);
		department = connection.selectSingle(Department.ID.equalTo(department.get(Department.ID)));
		assertEquals("TEstING", department.get(Department.NAME));
		department.set(Department.NAME, "ACCOUNTING");
		department = connection.updateSelect(department);
	}

	@Test
	void updateMultiple() {
		Entity dept1 = connection.selectSingle(Department.NAME.equalTo("ACCOUNTING"));
		Entity dept2 = connection.selectSingle(Department.NAME.equalTo("SALES"));
		dept1.set(Department.NAME, "ACC_TEST");
		dept2.set(Department.NAME, "SALES_TEST");
		connection.startTransaction();
		try {
			connection.update(asList(dept1, dept2));
			Entity updated1 = connection.selectSingle(Department.ID.equalTo(dept1.get(Department.ID)));
			Entity updated2 = connection.selectSingle(Department.ID.equalTo(dept2.get(Department.ID)));
			assertEquals("ACC_TEST", updated1.get(Department.NAME));
			assertEquals("SALES_TEST", updated2.get(Department.NAME));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void updateSelectMultiple() {
		Entity dept1 = connection.selectSingle(Department.NAME.equalTo("ACCOUNTING"));
		Entity dept2 = connection.selectSingle(Department.NAME.equalTo("SALES"));
		dept1.set(Department.NAME, "ACC_TEST2");
		dept2.set(Department.NAME, "SALES_TEST2");
		connection.startTransaction();
		try {
			Collection<Entity> updated = connection.updateSelect(asList(dept1, dept2));
			assertEquals(2, updated.size());
			for (Entity entity : updated) {
				assertTrue(entity.get(Department.NAME).endsWith("_TEST2"));
			}
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void updateByCondition() {
		List<Entity> entities = connection.select(Employee.COMMISSION.isNull());

		Update update = Update.where(Employee.COMMISSION.isNull())
						.set(Employee.COMMISSION, 500d)
						.set(Employee.SALARY, 4200d)
						.build();
		connection.startTransaction();
		try {
			connection.update(update);
			assertEquals(0, connection.count(where(Employee.COMMISSION.isNull())));
			Collection<Entity> afterUpdate = connection.select(Entity.primaryKeys(entities));
			for (Entity entity : afterUpdate) {
				assertEquals(500d, entity.get(Employee.COMMISSION));
				assertEquals(4200d, entity.get(Employee.SALARY));
			}
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void deleteByKey() {
		Entity employee = connection.selectSingle(Employee.NAME.equalTo("ADAMS"));
		connection.startTransaction();
		try {
			connection.delete(employee.primaryKey());
			Collection<Entity> selected = connection.select(singletonList(employee.primaryKey()));
			assertTrue(selected.isEmpty());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void deleteByKeyDifferentEntityTypes() {
		Entity.Key deptKey = connection.entities().primaryKey(Department.TYPE, 40L);
		Entity.Key empKey = connection.entities().primaryKey(Employee.TYPE, 1);
		connection.startTransaction();
		try {
			assertEquals(2, connection.select(asList(deptKey, empKey)).size());
			connection.delete(asList(deptKey, empKey));
			Collection<Entity> selected = connection.select(asList(deptKey, empKey));
			assertTrue(selected.isEmpty());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void dependencies() {
		Entity department = connection.selectSingle(Department.NAME.equalTo("SALES"));
		Map<EntityType, Collection<Entity>> dependentEntities = connection.dependencies(singletonList(department));
		assertNotNull(dependentEntities);
		assertTrue(dependentEntities.containsKey(Employee.TYPE));
		assertFalse(dependentEntities.get(Employee.TYPE).isEmpty());
	}

	@Test
	void rowCount() {
		assertEquals(4, connection.count(all(Department.TYPE)));
	}

	@Test
	void values() {
		List<String> values = connection.values(Department.NAME);
		assertEquals(4, values.size());
		List<Long> ids = connection.values(Department.ID);
		assertInstanceOf(Long.class, ids.get(0));
	}

	@Test
	void value() {
		assertEquals("ACCOUNTING", connection.value(Department.NAME, Department.ID.equalTo(10L)));
		assertThrows(EntityNotFoundException.class, () -> connection.value(Department.NAME, Department.ID.equalTo(-1L)));
		assertThrows(MultipleEntitiesFoundException.class, () -> connection.value(Department.NAME));
		// ordered, with a limit of one, the first
		assertEquals("ACCOUNTING", connection.value(Values.of(Department.NAME)
						.orderBy(OrderBy.ascending(Department.NAME))
						.limit(1)));
	}

	@Test
	void valuesOptions() {
		List<String> names = connection.values(Values.of(Department.NAME)
						.where(Department.LOCATION.equalTo("NEW YORK")));
		assertEquals(1, names.size());
		assertEquals("ACCOUNTING", names.get(0));
		List<String> locations = connection.values(Values.of(Department.LOCATION)
						.distinct(false)
						.nulls(true)
						.orderBy(OrderBy.descending(Department.NAME))
						.limit(2)
						.offset(1)
						.timeout(10));
		assertEquals(2, locations.size());
		// distinct not specified, so ordered by another column, not made distinct
		assertEquals(connection.count(all(Department.TYPE)), connection.values(Values.of(Department.LOCATION)
						.nulls(true)
						.orderBy(OrderBy.descending(Department.NAME))).size());
	}

	@Test
	void iteratorNotSupported() {
		assertThrows(UnsupportedOperationException.class,
						() -> connection.iterator(Condition.all(Department.TYPE)));
	}

	@Test
	void iteratorWithSelectNotSupported() {
		assertThrows(UnsupportedOperationException.class,
						() -> connection.iterator(EntityConnection.Select.all(Department.TYPE).build()));
	}

	@Test
	void transactions() {
		assertFalse(connection.transactionOpen());
		connection.startTransaction();
		assertTrue(connection.transactionOpen());
		connection.rollbackTransaction();
		assertFalse(connection.transactionOpen());
		connection.startTransaction();
		assertTrue(connection.transactionOpen());
		connection.commitTransaction();
		assertFalse(connection.transactionOpen());
	}

	@Test
	void sessionLostInATransaction() {
		EntityConnection lost = builder.build();
		try {
			lost.startTransaction();
			insertDepartment(lost, 70);
			//as the server does for a session idle for too long
			server.disconnect(lost.id());
			//a request creates the session it does not find, the transaction not open in it, where this insert
			//would be committed, the one before it having been rolled back along with its session
			assertThrows(DatabaseException.class, () -> insertDepartment(lost, 71));
			assertThrows(DatabaseException.class, lost::commitTransaction);
			lost.rollbackTransaction();
			assertFalse(lost.transactionOpen());
			assertEquals(0, lost.count(where(Department.ID.in(70L, 71L))));
		}
		finally {
			lost.close();
		}
	}

	@Test
	void refusedBeforeTheBodyIsRead() {
		EntityConnection lost = builder.build();
		try {
			lost.startTransaction();
			server.disconnect(lost.id());
			//refused before the server reads the body, which is larger than the server receives unread, the refusal
			//reaching the client, rather than an IOException from the stream being reset under a body still being sent
			char[] name = new char[4_000_000];
			Arrays.fill(name, 'x');
			Entity department = lost.entities().entity(Department.TYPE)
							.with(Department.ID, 71L)
							.with(Department.NAME, new String(name))
							.build();
			assertThrows(DatabaseException.class, () -> lost.insert(department));
			lost.rollbackTransaction();
		}
		finally {
			lost.close();
		}
	}

	@Test
	void transactionUnknownToTheClient() throws Exception {
		EntityConnection unknowing = builder.build();
		EntityConnection other = builder.build();
		try {
			//a transaction started on the server without the client knowing, as by a request failing on its way back,
			//in which every operation of the client's would go uncommitted
			((ServerEntityConnection) server.connection(unknowing.id())).startTransaction();
			insertDepartment(unknowing, 72);
			assertEquals(1, other.count(where(Department.ID.equalTo(72L))));
			unknowing.delete(Department.ID.equalTo(72L));
		}
		finally {
			other.close();
			unknowing.close();
		}
	}

	@Test
	void replacedConnection() {
		ManagedHttpEntityConnection managed = (ManagedHttpEntityConnection) builder.build();
		EntityConnection replaced = managed.connect();
		AbstractServerEntityConnection session = server.connection(managed.id());
		replaced.startTransaction();
		//the server hands the session it holds for an id back, the client keeping its place on the server, a transaction
		//left open in it rolled back by the server, the replacement stating that it has none with its first request
		EntityConnection replacement = managed.connect();
		assertSame(session, server.connection(managed.id()));
		assertFalse(replacement.transactionOpen());
		replacement.startTransaction();
		//and closing the replaced connection afterwards, as a replacement does, does not end the replacement's session
		managed.close(replaced);
		assertTrue(replacement.transactionOpen());
		managed.close(replacement);
		managed.close();
	}

	@Test
	void savepoints() {
		assertThrows(IllegalStateException.class, connection::savepoint);
		connection.startTransaction();
		try {
			insertDepartment(81);
			Savepoint savepoint = connection.savepoint();
			insertDepartment(82);
			connection.rollback(savepoint);
			assertEquals(1, connection.count(EntityConnection.Count.where(Department.ID.between(81L, 89L))));
			assertThrows(IllegalStateException.class, () -> connection.rollback(savepoint));
			Savepoint released = connection.savepoint();
			insertDepartment(83);
			connection.release(released);
			assertThrows(IllegalStateException.class, () -> connection.release(released));
			assertEquals(2, connection.count(EntityConnection.Count.where(Department.ID.between(81L, 89L))));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void transactional() {
		transaction(connection, () -> {
			connection.select(Condition.all(Department.TYPE));
		});
		Collection<Entity> departments = transaction(connection, () -> connection.select(Condition.all(Department.TYPE)));
		assertFalse(departments.isEmpty());
		transaction(connection, () -> transaction(connection, () -> {}));
	}

	@Test
	void largeResponse() {
		//written to the response as it is serialized, its first part held back, the rest passed on, compressed
		assertEquals(TestDomain.strings(2_000), connection.execute(TestDomain.STRINGS_FUNCTION, 2_000));
	}

	@Test
	void serializationFailsLate() {
		//past the part held back, the response broken off, which the client fails to read, rather than taking it for an answer
		assertThrows(RuntimeException.class, () -> connection.execute(TestDomain.UNSERIALIZABLE_FUNCTION, 100_000));
		assertEquals(2, connection.execute(TestDomain.INTEGER_FUNCTION, 1));
	}

	@Test
	void writeReadBlob() {
		byte[] bytes = new byte[1024];
		new Random().nextBytes(bytes);

		Entity scott = connection.selectSingle(Employee.ID.equalTo(7));
		scott.set(Employee.DATA, bytes);
		connection.update(scott);
		assertArrayEquals(bytes, connection.value(Employee.DATA, key(scott.primaryKey())));
	}

	@Test
	void close() {
		connection.close();
		assertFalse(connection.connected());
	}

	@Test
	void connectionPerBuild() {
		//each build() is a connection of its own, with a session of its own: the servlet binds the
		//connection id to the http session, so two connections from one JVM need two cookie jars
		EntityConnection one = builder.build();
		EntityConnection two = builder.build();
		try {
			assertNotEquals(one.id(), two.id());

			one.startTransaction();
			assertTrue(one.transactionOpen());
			assertFalse(two.transactionOpen());
			one.rollbackTransaction();

			one.close();
			assertTrue(two.connected());
			assertFalse(two.select(Condition.all(Department.TYPE)).isEmpty());
		}
		finally {
			one.close();
			two.close();
		}
	}

	@Test
	void buildValidatesCredentials() {
		//with the entities fetched from the server, and with a domain instance given, fetching nothing
		//an AuthenticationException in either mode, the serial one included, which would otherwise get the server's
		//checked ServerAuthenticationException, wrapped
		User invalid = User.parse("scott:lion");
		assertThrows(AuthenticationException.class, () -> builder.user(invalid).build());
		assertThrows(AuthenticationException.class, () -> builder.domain(new TestDomain()).user(invalid).build());
	}

	@Test
	void buildUnknownDomain() {
		//a domain not hosted by the server, an IllegalArgumentException with its message in either mode, which the
		//server passes through rather than a LoginException, the json mode hiding its message as an internal error;
		//the domains it does host not told, the client not yet authenticated
		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
						() -> builder.domain(DomainType.domainType("unknownDomainType")).build());
		assertTrue(exception.getMessage().contains("unknownDomainType"), exception.getMessage());
		assertFalse(exception.getMessage().contains(TestDomain.DOMAIN.name()), exception.getMessage());
	}

	@Test
	void buildConnectionNotAvailable() {
		//a DatabaseException with the server's message in either mode, the serial one included, which would otherwise
		//get the server's checked ConnectionNotAvailableException, wrapped
		int connectionLimit = server.connectionLimit();
		server.connectionLimit(0);
		try {
			assertThrowsExactly(DatabaseException.class, builder::build);
			assertThrowsExactly(DatabaseException.class, () -> builder.domain(new TestDomain()).build());
		}
		finally {
			server.connectionLimit(connectionLimit);
		}
	}

	@Test
	void deleteDepartmentWithEmployees() {
		Entity department = connection.selectSingle(Department.NAME.equalTo("SALES"));
		ReferentialIntegrityException exception = assertThrows(ReferentialIntegrityException.class,
						() -> connection.delete(key(department.primaryKey())));
		//EntityEditPanel.onReferentialIntegrityException branches on the operation, so it must survive the wire
		assertEquals(Operation.DELETE, exception.operation());
	}

	@Test
	void errorTypeSurvivesTheWire() {
		//the exception carries the error type and detail, not only the message the server put
		//together in its language, the client thereby presenting the message in its own
		Locale icelandic = new Locale("is", "IS");
		ResourceBundle messages = ResourceBundle.getBundle(DatabaseException.class.getName(), icelandic);

		Entity department = connection.selectSingle(Department.NAME.equalTo("SALES"));
		ReferentialIntegrityException referential = assertThrows(ReferentialIntegrityException.class,
						() -> connection.delete(key(department.primaryKey())));
		assertEquals(ErrorType.CHILD_EXISTS, referential.errorType().orElseThrow());
		assertEquals("EMP_DEPT_FK", referential.detail().orElseThrow());
		assertEquals(messages.getString("child_exists") + ": EMP_DEPT_FK", referential.message(icelandic));

		Entity duplicate = connection.entities().entity(Department.TYPE)
						.with(Department.ID, department.get(Department.ID))
						.with(Department.NAME, "DUPLICATE")
						.build();
		UniqueConstraintException unique = assertThrows(UniqueConstraintException.class, () -> connection.insert(duplicate));
		assertEquals(ErrorType.UNIQUE_CONSTRAINT, unique.errorType().orElseThrow());
		assertTrue(unique.message(icelandic).startsWith(messages.getString("unique_constraint")));

		//an error type without an exception class or an error kind of its own
		Entity nameless = connection.entities().entity(Department.TYPE)
						.with(Department.ID, 9999L)
						.build();
		DatabaseException nullValue = assertThrows(DatabaseException.class, () -> connection.insert(nameless));
		assertEquals(ErrorType.NULL_VALUE, nullValue.errorType().orElseThrow());
		assertEquals("DNAME", nullValue.detail().orElseThrow());
		assertEquals(messages.getString("null_value") + ": DNAME", nullValue.message(icelandic));
	}

	@Test
	void updateModifiedElsewhere() {
		connection.startTransaction();
		try {
			Entity department = connection.selectSingle(Department.NAME.equalTo("SALES"));
			Entity stale = department.copy().mutable();

			Entity current = department.copy().mutable();
			current.set(Department.LOCATION, "ELSEWHERE");
			connection.update(current);

			stale.set(Department.LOCATION, "STALE");
			EntityModifiedException exception = assertThrows(EntityModifiedException.class, () -> connection.update(stale));
			assertEquals(department.primaryKey(), exception.entity().primaryKey());
			assertEquals("ELSEWHERE", exception.modified().orElseThrow().get(Department.LOCATION));
			assertEquals(singletonList(Department.LOCATION), new ArrayList<>(exception.columns()));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void updateModifiedElsewhereComposed() {
		//an entity of a composed domain, its type of a domain other than the one connected with
		connection.startTransaction();
		try {
			Entity location = connection.selectSingle(Location.ID.equalTo(30L));
			Entity stale = location.copy().mutable();

			Entity current = location.copy().mutable();
			current.set(Location.NAME, "ELSEWHERE");
			connection.update(current);

			stale.set(Location.NAME, "STALE");
			EntityModifiedException exception = assertThrows(EntityModifiedException.class, () -> connection.update(stale));
			assertEquals(location.primaryKey(), exception.entity().primaryKey());
			assertEquals("ELSEWHERE", exception.modified().orElseThrow().get(Location.NAME));
			assertEquals(singletonList(Location.NAME), new ArrayList<>(exception.columns()));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void foreignKeyValues() {
		Entity employee = connection.selectSingle(Employee.ID.equalTo(5));
		assertNotNull(employee.get(Employee.DEPARTMENT_FK));
		assertNotNull(employee.get(Employee.MGR_FK));
	}

	@Test
	void selectSingleMessages() {
		//a missing message bundle key silently resolves to "!key!", assert the messages actually resolve
		EntityNotFoundException notFound = assertThrows(EntityNotFoundException.class,
						() -> connection.selectSingle(Employee.ID.equalTo(-1)));
		assertFalse(notFound.getMessage().startsWith("!"), notFound.getMessage());

		MultipleEntitiesFoundException multipleFound = assertThrows(MultipleEntitiesFoundException.class,
						() -> connection.selectSingle(Employee.JOB.equalTo("MANAGER")));
		assertFalse(multipleFound.getMessage().startsWith("!"), multipleFound.getMessage());
	}

	@Test
	void cacheQueries() {
		try (QueryCache cache = connection.cacheQueries()) {
			assertThrows(IllegalStateException.class, connection::cacheQueries);//scopes do not nest

			//a cache hit returns the identical List instance, a round-trip would deserialize a new one
			List<Entity> result = connection.select(Department.ID.greaterThanOrEqualTo(20L));
			assertSame(result, connection.select(Department.ID.greaterThanOrEqualTo(20L)));
			//select(Condition) and the equivalent select(Select) share the cache key
			assertSame(result, connection.select(Select.where(Department.ID.greaterThanOrEqualTo(20L)).build()));

			//a cached result is shared by every hit, so it is handed out as
			//immutable entities in an unmodifiable list
			assertThrows(UnsupportedOperationException.class, () -> result.add(null));
			Entity department = result.get(0);
			assertFalse(department.mutable());
			assertThrows(UnsupportedOperationException.class, () -> department.set(Department.NAME, "MODIFIED"));

			//forUpdate selects bypass the cache and return mutable entities
			Select forUpdate = Select.where(Department.ID.greaterThanOrEqualTo(20L))
							.forUpdate(Lock.NOWAIT)
							.build();
			assertNotSame(connection.select(forUpdate), connection.select(forUpdate));
			assertTrue(connection.select(forUpdate).get(0).mutable());

			cache.close();
			cache.close();//close is idempotent
		}

		//the cache is cleared and caching disabled on close, each select round-trips again
		assertNotSame(connection.select(Department.ID.greaterThanOrEqualTo(20L)),
						connection.select(Department.ID.greaterThanOrEqualTo(20L)));
	}

	@Test
	void rollbackWithNoOpenTransaction() {
		assertThrows(IllegalStateException.class, connection::rollbackTransaction);
	}

	private static EntityServerConfiguration configure() {
		Clients.SERVER_HOSTNAME.set("localhost");
		Report.REPORT_PATH.set("report/path");
		HttpEntityConnection.SECURE.set(true);
		EntityService.SERIALIZATION.set(true);
		EntityService.KEYSTORE_PATH.set("../../framework/server/src/main/config/keystore.jks");
		EntityService.KEYSTORE_PASSWORD.set("crappypass");

		return EntityServerConfiguration.builder()
						.database(Database.instance())
						.port(3223)
						.registryPort(3221)
						.adminPort(3223)
						.domainClasses(singletonList(TestDomain.class.getName()))
						.sslEnabled(false)
						.auxiliaryServerFactories(singletonList(EntityServiceFactory.class.getName()))
						.objectInputFilterFactoryRequired(false)
						.build();
	}

	/**
	 * A wrong password, to a request with a body, through HttpURLConnection, which drops the body of a 401 for a request
	 * it streams, as it does any request with a body
	 * @param path the mode's path, serial or json
	 * @return the response
	 */
	static HttpTransport.Response unauthorizedWithABody(String path) throws IOException {
		String[] headers = {"domainType", TestDomain.DOMAIN.name(), "clientType", "unauthorizedWithABody",
						"connectionId", java.util.UUID.randomUUID().toString(),
						"Authorization", "Basic " + java.util.Base64.getEncoder().encodeToString("scott:wrong".getBytes(java.nio.charset.StandardCharsets.UTF_8))};

		return new UrlConnectionTransport(10_000, 10_000).post("https://localhost:" + HttpEntityConnection.SECURE_PORT.getOrThrow()
						+ "/entities/" + path + "/count", headers, output -> output.write(new byte[100]));
	}

	private void insertDepartment(long deptno) {
		insertDepartment(connection, deptno);
	}

	private static void insertDepartment(EntityConnection connection, long deptno) {
		connection.insert(connection.entities().entity(Department.TYPE)
						.with(Department.ID, deptno)
						.with(Department.NAME, "SAVEPOINT" + deptno)
						.build());
	}

	private static void deconfigure() {
		Clients.SERVER_HOSTNAME.set(null);
		Report.REPORT_PATH.set(null);
		EntityService.SERIALIZATION.set(false);
		EntityService.KEYSTORE_PATH.set(null);
		EntityService.KEYSTORE_PASSWORD.set(null);
		HttpEntityConnection.SECURE.set(false);
	}
}
