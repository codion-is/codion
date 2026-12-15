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
 * Copyright (c) 2010 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.db.rmi;

import is.codion.common.db.database.Database.Lock;
import is.codion.common.db.exception.AuthenticationException;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.ReferentialIntegrityException;
import is.codion.common.rmi.client.Clients;
import is.codion.common.rmi.server.Server;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.QueryCache;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.EntityConnection.Values;
import is.codion.framework.db.EntityResultIterator;
import is.codion.framework.db.exception.EntityNotFoundException;
import is.codion.framework.db.exception.MultipleEntitiesFoundException;
import is.codion.framework.db.rmi.ManagedRemoteEntityConnection.RemoteCallFailed;
import is.codion.framework.db.rmi.TestDomain.Department;
import is.codion.framework.db.rmi.TestDomain.Employee;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.server.EntityServer;
import is.codion.framework.server.EntityServerAdmin;
import is.codion.framework.server.EntityServerConfiguration;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.rmi.ConnectException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Random;
import java.util.stream.Collectors;

import static is.codion.framework.db.EntityConnection.Count.all;
import static is.codion.framework.db.EntityConnection.Count.where;
import static is.codion.framework.db.EntityConnection.transaction;
import static is.codion.framework.domain.entity.condition.Condition.key;
import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

public class RemoteEntityConnectionTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static Server<ServerEntityConnection, EntityServerAdmin> server;
	private static EntityServerAdmin admin;
	private static EntityServerConfiguration configuration;
	private static EntityConnection connection;

	@BeforeAll
	public static void setUp() throws Exception {
		//check on every call
		EntityConnection.VALIDITY_CHECK_INTERVAL.set(0L);
		configuration = RemoteEntityConnectionBuilderTest.configure();
		EntityServer.startServer(configuration);
		server = (Server<ServerEntityConnection, EntityServerAdmin>)
						LocateRegistry.getRegistry(Clients.SERVER_HOSTNAME.get(), configuration.registryPort()).lookup(configuration.serverName());
		admin = server.admin(User.parse("scott:tiger"));
		connection = createConnection();
	}

	private static EntityConnection createConnection() {
		return builder()
						.user(UNIT_TEST_USER)
						.build();
	}

	private static RemoteEntityConnection.Builder builder() {
		return RemoteEntityConnection.builder()
						.hostname(Clients.SERVER_HOSTNAME.get())
						.port(configuration.port())
						.registryPort(configuration.registryPort())
						.clientType("RemoteEntityConnectionTest")
						.domain(TestDomain.DOMAIN);
	}

	@AfterAll
	public static void tearDown() throws RemoteException {
		admin.shutdown();
		EntityConnection.VALIDITY_CHECK_INTERVAL.remove();
	}

	@Test
	void buildValidatesCredentials() {
		//an AuthenticationException, as the http connections throw, rather than the server's checked
		//ServerAuthenticationException, wrapped
		assertThrows(AuthenticationException.class, () -> builder()
						.user(User.parse("scott:lion"))
						.build());
	}

	@Test
	void buildConnectionNotAvailable() throws RemoteException {
		//a server not accepting more connections, the only one, found rather than hidden from discovery: its refusal, as
		//a DatabaseException with its message, as the http connections throw, rather than a server 'not available'
		int connectionLimit = admin.connectionLimit();
		admin.connectionLimit(0);
		try {
			assertThrowsExactly(DatabaseException.class, () -> builder()
							.user(UNIT_TEST_USER)
							.build());
		}
		finally {
			admin.connectionLimit(connectionLimit);
		}
	}

	@Test
	void sessionEndedReconnects() throws RemoteException {
		//the server no longer knowing the connection's object, a NoSuchObjectException, the call never having run: run
		//again on a new connection, the connection not validated before a call, which, an hour apart, could not heal it
		EntityConnection.VALIDITY_CHECK_INTERVAL.set(3_600_000L);
		EntityConnection reconnecting = createConnection();
		try {
			int departments = reconnecting.count(all(Department.TYPE));
			admin.disconnect(reconnecting.id());
			assertEquals(departments, reconnecting.count(all(Department.TYPE)));
		}
		finally {
			EntityConnection.VALIDITY_CHECK_INTERVAL.set(0L);
			reconnecting.close();
		}
	}

	@Test
	void reconnectConnectionNotAvailable() throws RemoteException {
		//a server not accepting more connections hides from discovery, a new client finding none available, but a client
		//reconnecting by name, its session ended, an idle timeout say, reaches it: a DatabaseException with the server's
		//message, as the http connections throw, rather than the server's checked ConnectionNotAvailableException, wrapped
		EntityConnection reconnecting = createConnection();
		int connectionLimit = admin.connectionLimit();
		try {
			admin.disconnect(reconnecting.id());
			admin.connectionLimit(0);
			assertThrowsExactly(DatabaseException.class, () -> reconnecting.count(all(Department.TYPE)));
		}
		finally {
			admin.connectionLimit(connectionLimit);
			reconnecting.close();
		}
	}

	@Test
	void executeProcedure() {
		connection().execute(TestDomain.PROCEDURE_ID);
	}

	@Test
	void executeFunction() {
		assertNotNull(connection().execute(TestDomain.FUNCTION_ID));
	}

	@Test
	void executeFunctionUnreadableResult() {
		// the server answers, the client can not read the answer, the reason in the message, not only in the chain
		DatabaseException exception = assertThrows(DatabaseException.class,
						() -> connection().execute(TestDomain.UNREADABLE_FUNCTION));
		assertTrue(exception.getMessage().contains("Unreadable on the client"), exception.getMessage());
	}

	@Test
	void serverFailureNotRetried() {
		// a function failing on the server for a remote call of its own, its cause a ConnectException, as this connection's
		// own remote call failing would be: the function ran, the server having answered, so it is not run again
		TestDomain.UNREACHABLE_CALLS.set(0);
		assertThrows(DatabaseException.class, () -> connection().execute(TestDomain.UNREACHABLE_FUNCTION));
		assertEquals(1, TestDomain.UNREACHABLE_CALLS.get());
	}

	@Test
	void remoteCallFailedFromServerNotRetried() throws Exception {
		// this connection's own remote call failing is retried, the same failure arriving from a server, a server calling
		// another through a connection of its own, is not
		RemoteCallFailed own = new RemoteCallFailed("Remote call failed", new ConnectException("Connection refused"));
		assertTrue(own.gone());
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ObjectOutputStream output = new ObjectOutputStream(bytes)) {
			output.writeObject(own);
		}
		try (ObjectInputStream input = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
			assertFalse(((RemoteCallFailed) input.readObject()).gone());
		}
	}

	@Test
	void report() {
		String result = connection().report(TestDomain.REPORT, "");
		assertNotNull(result);
	}

	@Test
	void insert() {
		EntityConnection connection = connection();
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
		EntityConnection connection = connection();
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
		EntityConnection connection = connection();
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
		EntityConnection connection = connection();
		Entity.Key key = connection.entities().primaryKey(Department.TYPE, 10L);
		Collection<Entity> depts = connection.select(singletonList(key));
		assertEquals(1, depts.size());
	}

	@Test
	void selectByKeyDifferentEntityTypes() {
		EntityConnection connection = connection();
		Entity.Key deptKey = connection.entities().primaryKey(Department.TYPE, 10L);
		Entity.Key empKey = connection.entities().primaryKey(Employee.TYPE, 8);

		Collection<Entity> selected = connection.select(asList(deptKey, empKey));
		assertEquals(2, selected.size());
	}

	@Test
	void update() {
		EntityConnection connection = connection();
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
		EntityConnection connection = connection();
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
		EntityConnection connection = connection();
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
		EntityConnection connection = connection();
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
		EntityConnection connection = connection();
		List<Entity> entities = connection.select(Employee.COMMISSION.isNull());

		EntityConnection.Update update = EntityConnection.Update.where(Employee.COMMISSION.isNull())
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
		EntityConnection connection = connection();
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
		EntityConnection connection = connection();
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
		EntityConnection connection = connection();
		Entity department = connection.selectSingle(Department.NAME.equalTo("SALES"));
		Map<EntityType, Collection<Entity>> dependentEntities = connection.dependencies(singletonList(department));
		assertNotNull(dependentEntities);
		assertTrue(dependentEntities.containsKey(Employee.TYPE));
		assertFalse(dependentEntities.get(Employee.TYPE).isEmpty());
	}

	@Test
	void rowCount() {
		assertEquals(4, connection().count(all(Department.TYPE)));
	}

	@Test
	void values() {
		EntityConnection connection = connection();
		List<String> values = connection.values(Department.NAME);
		assertEquals(4, values.size());
		List<Long> ids = connection.values(Department.ID);
		assertInstanceOf(Long.class, ids.get(0));
	}

	@Test
	void value() {
		assertEquals("ACCOUNTING", connection().value(Department.NAME, Department.ID.equalTo(10L)));
		assertThrows(EntityNotFoundException.class, () -> connection().value(Department.NAME, Department.ID.equalTo(-1L)));
		assertThrows(MultipleEntitiesFoundException.class, () -> connection().value(Department.NAME));
		// ordered, with a limit of one, the first
		assertEquals("ACCOUNTING", connection().value(Values.of(Department.NAME)
						.orderBy(OrderBy.ascending(Department.NAME))
						.limit(1)));
	}

	@Test
	void valuesOptions() {
		List<String> names = connection().values(Values.of(Department.NAME)
						.where(Department.LOCATION.equalTo("NEW YORK")));
		assertEquals(1, names.size());
		assertEquals("ACCOUNTING", names.get(0));
		List<String> locations = connection().values(Values.of(Department.LOCATION)
						.distinct(false)
						.nulls(true)
						.orderBy(OrderBy.descending(Department.NAME))
						.limit(2)
						.offset(1)
						.timeout(10));
		assertEquals(2, locations.size());
		// distinct not specified, so ordered by another column, not made distinct
		assertEquals(connection().count(all(Department.TYPE)), connection().values(Values.of(Department.LOCATION)
						.nulls(true)
						.orderBy(OrderBy.descending(Department.NAME))).size());
	}

	@Test
	void iterator() {
		//not try-with-resources, closing the shared connection is terminal
		EntityConnection connection = connection();
		Condition condition = Condition.all(Employee.TYPE);
		try (EntityResultIterator iterator = connection.iterator(condition)) {
			//calling hasNext() should be idempotent and not lose rows
			assertTrue(iterator.hasNext());
			assertTrue(iterator.hasNext());
			assertTrue(iterator.hasNext());
			int counter = 0;
			while (iterator.hasNext()) {
				iterator.next();
				iterator.hasNext();
				counter++;
			}
			assertThrows(NoSuchElementException.class, iterator::next);
			int rowCount = connection.count(EntityConnection.Count.where(condition));
			assertEquals(rowCount, counter);
			try (EntityResultIterator secondIterator = connection.iterator(condition)) {
				counter = 0;
				try {
					while (true) {
						secondIterator.next();
						counter++;
					}
				}
				catch (NoSuchElementException e) {
					assertEquals(rowCount, counter);
				}
			}
		}
	}

	@Test
	void transactions() {
		EntityConnection connection = connection();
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
	void transactional() {
		EntityConnection connection = connection();
		transaction(connection, () -> {
			connection.select(Condition.all(Department.TYPE));
		});
		Collection<Entity> departments = transaction(connection, () -> connection.select(Condition.all(Department.TYPE)));
		assertFalse(departments.isEmpty());
		transaction(connection, () -> transaction(connection, () -> {}));
	}

	@Test
	void writeReadBlob() {
		byte[] bytes = new byte[1024];
		new Random().nextBytes(bytes);

		EntityConnection connection = connection();
		Entity scott = connection.selectSingle(Employee.ID.equalTo(7));
		scott.set(Employee.DATA, bytes);
		connection.update(scott);
		assertArrayEquals(bytes, connection.value(Employee.DATA, key(scott.primaryKey())));
	}

	@Test
	void close() {
		//close is terminal, so this test builds its own connection instead of using the shared one
		EntityConnection connection = createConnection();
		connection.close();
		assertFalse(connection.connected());
		assertThrows(IllegalStateException.class, connection::cacheQueries);
	}

	@Test
	void deleteDepartmentWithEmployees() {
		EntityConnection connection = connection();
		Entity department = connection.selectSingle(Department.NAME.equalTo("SALES"));
		assertThrows(ReferentialIntegrityException.class, () -> connection.delete(key(department.primaryKey())));
	}

	@Test
	void foreignKeyValues() {
		Entity employee = connection().selectSingle(Employee.ID.equalTo(5));
		assertNotNull(employee.get(Employee.DEPARTMENT_FK));
		assertNotNull(employee.get(Employee.MGR_FK));
	}

	@Test
	void cacheQueries() {
		EntityConnection connection = connection();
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
	void cacheQueriesSelectSingle() {
		EntityConnection connection = connection();
		try (QueryCache cache = connection.cacheQueries()) {
			//a selectSingle cache hit returns the identical Entity instance, no server round-trip
			Entity department = connection.selectSingle(Department.ID.equalTo(10L));
			assertSame(department, connection.selectSingle(Department.ID.equalTo(10L)));
			assertFalse(department.mutable());

			//select(Key) normalizes to the same cache key, as it does in the local and http tiers
			assertSame(department, connection.select(department.primaryKey()));

			//and the equivalent list select is served from the same entry
			List<Entity> selected = connection.select(Department.ID.equalTo(10L));
			assertEquals(1, selected.size());
			assertSame(department, selected.get(0));

			//a cached multi row result still yields MultipleEntitiesFoundException from selectSingle
			connection.select(Department.ID.greaterThanOrEqualTo(20L));
			assertThrows(MultipleEntitiesFoundException.class,
							() -> connection.selectSingle(Department.ID.greaterThanOrEqualTo(20L)));

			//forUpdate selects bypass the cache and return mutable entities
			Select forUpdate = Select.where(Department.ID.equalTo(10L))
							.forUpdate(Lock.NOWAIT)
							.build();
			assertTrue(connection.selectSingle(forUpdate).mutable());
			assertNotSame(connection.selectSingle(forUpdate), connection.selectSingle(forUpdate));
		}

		//the cache is cleared and caching disabled on close, each selectSingle round-trips again
		assertNotSame(connection.selectSingle(Department.ID.equalTo(10L)),
						connection.selectSingle(Department.ID.equalTo(10L)));
	}

	@Test
	void rollbackWithNoOpenTransaction() {
		assertThrows(IllegalStateException.class, connection()::rollbackTransaction);
	}

	@Test
	void supplier() {
		// sanity check for calling default methods on a proxy, see ServerEntityConnectionHandler
		connection().select(Select.where(Employee.ID.equalTo(7)));
	}

	@Test
	void replacedConnection() {
		ManagedRemoteEntityConnection managed = (ManagedRemoteEntityConnection) createConnection();
		EntityConnection replaced = managed.connect();
		replaced.startTransaction();
		//the server hands the session it holds for an id back to a client connecting with it, the client keeping its
		//place on the server, along with a transaction left open in it, which a self-managing connection rolls back
		//as it establishes the connection
		EntityConnection replacement = managed.connect();
		assertTrue(replacement.transactionOpen());
		replacement.rollbackTransaction();
		//and closing the replaced connection afterwards, as a replacement does, does not end the replacement's session
		managed.close(replaced);
		replacement.startTransaction();
		assertTrue(replacement.transactionOpen());
		managed.close(replacement);
		managed.close();
	}

	private static EntityConnection connection() {
		return connection;
	}

	/* A sanity check since {@link ServerEntityConnection} can not extend {@link EntityConnection}. */
	@Test
	void entityConnectionCompatibility() {
		List<Method> remoteEntityConnectionMethods = Arrays.stream(ServerEntityConnection.class.getDeclaredMethods())
						.filter(method -> !Modifier.isStatic(method.getModifiers())).collect(Collectors.toList());
		List<Method> entityConnectionMethods = Arrays.stream(EntityConnection.class.getDeclaredMethods())
						.filter(method -> !Modifier.isStatic(method.getModifiers()))
						// the query cache is client-side only, it never crosses the wire
						.filter(method -> !method.getName().equals("cacheQueries"))
						.collect(Collectors.toList());
		// every method crossing the wire, the conveniences, the default methods, running on the client
		for (Method entityConnectionMethod : entityConnectionMethods) {
			if (!entityConnectionMethod.isDefault() && !entityConnectionMethod.getName().equals("iterator") && // these don't have the same return type
							remoteEntityConnectionMethods.stream().noneMatch(remoteConnectionMethod ->
											remoteConnectionMethod.getReturnType().equals(entityConnectionMethod.getReturnType())
															&& remoteConnectionMethod.getName().equals(entityConnectionMethod.getName())
															&& Arrays.equals(remoteConnectionMethod.getParameterTypes(), entityConnectionMethod.getParameterTypes())
															&& asList(remoteConnectionMethod.getExceptionTypes()).containsAll(asList(entityConnectionMethod.getExceptionTypes())))) {
				fail(EntityConnection.class.getSimpleName() + " method " + entityConnectionMethod.getName()
								+ " not found in " + ServerEntityConnection.class.getSimpleName());
			}
		}
		// and none on the server without a counterpart, nor a default, the client running those of EntityConnection
		for (Method remoteConnectionMethod : remoteEntityConnectionMethods) {
			if (remoteConnectionMethod.isDefault()) {
				fail(ServerEntityConnection.class.getSimpleName() + " method " + remoteConnectionMethod.getName()
								+ " is a default method, which the client never calls");
			}
			if (entityConnectionMethods.stream().noneMatch(entityConnectionMethod ->
							entityConnectionMethod.getName().equals(remoteConnectionMethod.getName())
											&& Arrays.equals(entityConnectionMethod.getParameterTypes(), remoteConnectionMethod.getParameterTypes()))) {
				fail(ServerEntityConnection.class.getSimpleName() + " method " + remoteConnectionMethod.getName()
								+ " not found in " + EntityConnection.class.getSimpleName());
			}
		}
	}
}
