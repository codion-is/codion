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
package is.codion.framework.server;

import is.codion.common.db.database.Database;
import is.codion.common.db.exception.AuthenticationException;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.ErrorType;
import is.codion.common.rmi.client.Clients;
import is.codion.common.rmi.client.ConnectionRequest;
import is.codion.common.rmi.server.RemoteSession;
import is.codion.common.rmi.server.SerializationFilterFactory;
import is.codion.common.rmi.server.Server;
import is.codion.common.rmi.server.ServerConfiguration;
import is.codion.common.rmi.server.exception.ConnectionNotAvailableException;
import is.codion.common.rmi.server.exception.LoginException;
import is.codion.common.rmi.server.exception.ServerAuthenticationException;
import is.codion.common.utilities.logging.MethodTrace;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.EntityConnection.Savepoint;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.rmi.RemoteEntityConnection;
import is.codion.framework.db.rmi.ServerEntityConnection;
import is.codion.framework.db.rmi.ServerEntityResultIterator;
import is.codion.framework.domain.DomainModel;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.server.ConfigureDb.Configured;
import is.codion.framework.server.TestDomain.Department;
import is.codion.framework.server.TestDomain.Employee;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static is.codion.framework.domain.entity.condition.Condition.all;
import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static java.util.Collections.singletonMap;
import static org.junit.jupiter.api.Assertions.*;

public class EntityServerTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final User ADMIN_USER = User.parse("scott:tiger");
	private static Server<ServerEntityConnection, EntityServerAdmin> server;
	private static EntityServerAdmin admin;

	private static final EntityServerConfiguration CONFIGURATION = configure();

	@BeforeAll
	public static synchronized void setUp() throws Exception {
		String serverName = CONFIGURATION.serverName();
		EntityServer.startServer(CONFIGURATION);
		server = (Server<ServerEntityConnection, EntityServerAdmin>)
						LocateRegistry.getRegistry(Clients.SERVER_HOSTNAME.get(), CONFIGURATION.registryPort()).lookup(serverName);
		admin = server.admin(ADMIN_USER);
	}

	@AfterAll
	public static synchronized void tearDown() throws Exception {
		admin.shutdown();
		server = null;
	}

	@Test
	void customCondition() throws Exception {
		//Fix side effect from remoteEntityConnection() test,
		//which registers the entities received from the server
		//thus overwriting the entities containing the custom conditions
		new TestDomain();
		ConnectionRequest connectionRequestOne = ConnectionRequest.builder()
						.user(UNIT_TEST_USER)
						.clientType("ClientType")
						.parameter(ServerEntityConnection.REMOTE_CLIENT_DOMAIN_TYPE, "TestDomain").build();
		ServerEntityConnection connection = server.connect(connectionRequestOne);

		Condition condition = Employee.MGR_CONDITION_TYPE.get(Employee.MGR, 4);

		connection.select(condition);

		connection.close();
	}

	@Test
	void remoteIteratorPooledConnection() throws Exception {
		//UNIT_TEST_USER is a pooled user (see configure()), so this exercises the pooled iterator path:
		//the checked-out connection must stay pinned to the handler while the iterator is open, rather than
		//being returned to the pool the moment iterator() returns (which would close the streaming ResultSet).
		new TestDomain();
		ServerEntityConnection connection = server.connect(ConnectionRequest.builder()
						.user(UNIT_TEST_USER)
						.clientType("ClientType")
						.parameter(ServerEntityConnection.REMOTE_CLIENT_DOMAIN_TYPE, "TestDomain").build());
		try {
			Select select = Select.all(Employee.TYPE).build();
			int expected = connection.select(select).size();
			assertTrue(expected > 0);

			int count = 0;
			ServerEntityResultIterator iterator = connection.iterator(select);
			try {
				while (iterator.hasNext()) {
					assertNotNull(iterator.next());
					count++;
				}
			}
			finally {
				iterator.close();
			}
			assertEquals(expected, count);
			//the connection must be usable again after the iterator is closed (returned to the pool)
			assertEquals(expected, connection.select(select).size());
		}
		finally {
			connection.close();
		}
	}

	@Test
	void testWrongPassword() {
		ServerAuthenticationException exception = assertThrows(ServerAuthenticationException.class, () -> server.connect(ConnectionRequest.builder()
						.user(User.user(UNIT_TEST_USER.username(), "foobar".toCharArray()))
						.clientType(getClass().getSimpleName())
						.parameter(ServerEntityConnection.REMOTE_CLIENT_DOMAIN_TYPE, "TestDomain").build()));
		// the database authentication error is the cause, providing the message in the language of the client reading it
		AuthenticationException cause = assertInstanceOf(AuthenticationException.class, exception.getCause());
		assertEquals(ErrorType.AUTHENTICATION, cause.errorType().orElseThrow());
		assertEquals(cause.getMessage(), exception.getMessage());
	}

	@Test
	void serverAdminEmptyPassword() {
		assertThrows(ServerAuthenticationException.class, () -> server.admin(User.user("test", "".toCharArray())));
	}

	@Test
	void serverAdminNullPassword() {
		assertThrows(ServerAuthenticationException.class, () -> server.admin(User.user("test")));
	}

	@Test
	void serverAdminWrongPassword() {
		assertThrows(ServerAuthenticationException.class, () -> server.admin(User.user("test", "test".toCharArray())));
	}

	@Test
	void serverAdminWrongUsername() {
		assertThrows(ServerAuthenticationException.class, () -> server.admin(User.user("test", "test".toCharArray())));
	}

	@Test
	void configureConnection() throws Exception {
		ConnectionRequest connectionRequestTwo = ConnectionRequest.builder()
						.user(UNIT_TEST_USER)
						.clientType("ClientType")
						.parameter(ServerEntityConnection.REMOTE_CLIENT_DOMAIN_TYPE, ConfigureDb.class.getSimpleName()).build();
		try (ServerEntityConnection connection = server.connect(connectionRequestTwo)) {
			//throws exception if table does not exist, which is created during connection configuration
			connection.select(all(Configured.TYPE));
		}
	}

	@Test
	void test() throws Exception {
		ConnectionRequest connectionRequestOne = ConnectionRequest.builder()
						.user(UNIT_TEST_USER)
						.clientType("ClientType").parameter(ServerEntityConnection.REMOTE_CLIENT_DOMAIN_TYPE, "TestDomain").build();

		ServerEntityConnection remoteConnectionOne = server.connect(connectionRequestOne);
		assertTrue(remoteConnectionOne.connected());
		assertEquals(1, admin.connectionCount());
		admin.pooledConnectionIdleTimeout(UNIT_TEST_USER.username(), 60005);
		assertEquals(60005, admin.pooledConnectionIdleTimeout(UNIT_TEST_USER.username()));
		admin.maximumPoolCheckOutTime(UNIT_TEST_USER.username(), 2005);
		assertEquals(2005, admin.maximumPoolCheckOutTime(UNIT_TEST_USER.username()));

		//no domain type, and a domain type not hosted here
		assertThrows(IllegalArgumentException.class, () ->
						server.connect(ConnectionRequest.builder().user(UNIT_TEST_USER).clientType("ClientType").build()));
		assertThrows(IllegalArgumentException.class, () ->
						server.connect(ConnectionRequest.builder()
										.user(UNIT_TEST_USER)
										.clientType("ClientType")
										.parameter(ServerEntityConnection.REMOTE_CLIENT_DOMAIN_TYPE,
														new EmptyDomain().type().name()).build()));

		ConnectionRequest connectionRequestTwo = ConnectionRequest.builder()
						.user(UNIT_TEST_USER)
						.clientType("ClientType")
						.parameter(ServerEntityConnection.REMOTE_CLIENT_DOMAIN_TYPE, "TestDomain").build();
		ServerEntityConnection remoteConnectionTwo = server.connect(connectionRequestTwo);
		admin.tracingEnabled(connectionRequestTwo.connectionId(), true);
		assertTrue(admin.tracingEnabled(connectionRequestOne.connectionId()));
		assertThrows(IllegalArgumentException.class, () -> admin.tracingEnabled(UUID.randomUUID()));
		assertThrows(IllegalArgumentException.class, () -> admin.tracingEnabled(UUID.randomUUID(), true));
		assertTrue(remoteConnectionTwo.connected());
		assertEquals(2, admin.connectionCount());
		assertEquals(2, admin.sessions().size());

		Collection<User> users = admin.users();
		assertEquals(1, users.size());
		assertEquals(UNIT_TEST_USER, users.iterator().next());

		Select select = Select.all(Employee.TYPE)
						.orderBy(OrderBy.ascending(Employee.NAME))
						.build();
		remoteConnectionTwo.select(select);

		admin.databaseStatistics();

		List<MethodTrace> traces = admin.methodTraces(connectionRequestTwo.connectionId());

		MethodTrace entry = traces.get(0);
		assertEquals("select", entry.method());
		assertTrue(entry.duration() >= 0);

		admin.disconnectTimedOutSessions();

		server.disconnect(connectionRequestOne.connectionId());
		assertEquals(1, admin.connectionCount());

		server.disconnect(connectionRequestTwo.connectionId());
		assertEquals(0, admin.connectionCount());

		admin.connectionLimit(1);
		server.connect(connectionRequestOne);
		try {
			server.connect(connectionRequestTwo);
			fail("Server should be full");
		}
		catch (ConnectionNotAvailableException ignored) {/*ignored*/}

		assertEquals(1, admin.connectionCount());
		admin.connectionLimit(2);
		server.connect(connectionRequestTwo);
		assertEquals(2, admin.connectionCount());

		server.disconnect(connectionRequestOne.connectionId());
		assertEquals(1, admin.connectionCount());
		server.disconnect(connectionRequestTwo.connectionId());
		assertEquals(0, admin.connectionCount());

		//testing with the TestAuthenticator
		admin.connectionLimit(3);
		assertEquals(3, admin.connectionLimit());
		String testClientType = "TestAuthenticator";
		User john = User.parse("john:hello");
		ConnectionRequest connectionRequestJohn = ConnectionRequest.builder()
						.user(john)
						.clientType(testClientType)
						.parameter(ServerEntityConnection.REMOTE_CLIENT_DOMAIN_TYPE, "TestDomain").build();
		ConnectionRequest connectionRequestHelen = ConnectionRequest.builder()
						.user(User.parse("helen:juno"))
						.clientType(testClientType)
						.parameter(ServerEntityConnection.REMOTE_CLIENT_DOMAIN_TYPE, "TestDomain").build();
		ConnectionRequest connectionRequestInvalid = ConnectionRequest.builder()
						.user(User.parse("foo:bar"))
						.clientType(testClientType)
						.parameter(ServerEntityConnection.REMOTE_CLIENT_DOMAIN_TYPE, "TestDomain").build();
		server.connect(connectionRequestJohn);
		server.connect(connectionRequestHelen);
		try {
			server.connect(connectionRequestInvalid);
			fail("Should not be able to connect with an invalid user");
		}
		catch (LoginException ignored) {/*ignored*/}
		Collection<RemoteSession> employeesClients = admin.sessions();
		assertEquals(2, employeesClients.size());
		for (RemoteSession employeesClient : employeesClients) {
			assertEquals(UNIT_TEST_USER, employeesClient.databaseUser());
		}
		server.disconnect(connectionRequestJohn.connectionId());
		assertEquals(1, admin.connectionCount());
		server.disconnect(connectionRequestHelen.connectionId());
		assertEquals(0, admin.connectionCount());
	}

	@Test
	void unknownDomainType() {
		//a domain not hosted by the server, the IllegalArgumentException itself, the server passing it through rather
		//than a LoginException with its message, which once was 'LoginException: null'
		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
						RemoteEntityConnection.builder()
										.hostname("localhost")
										.port(CONFIGURATION.port())
										.registryPort(CONFIGURATION.registryPort())
										.domain(DomainType.domainType("unknownDomainType"))
										.clientType("TestClient")
										.user(UNIT_TEST_USER)
										.build());
		assertTrue(exception.getMessage().contains("unknownDomainType"), exception.getMessage());
		//the domains hosted here not told, the client not yet authenticated
		assertFalse(exception.getMessage().contains(TestDomain.DOMAIN.name()), exception.getMessage());
	}

	@Test
	void sessionLostInATransaction() throws Exception {
		EntityConnection connection =
						RemoteEntityConnection.builder()
										.hostname("localhost")
										.port(CONFIGURATION.port())
										.registryPort(CONFIGURATION.registryPort())
										.domain(TestDomain.DOMAIN)
										.clientType("TestClient")
										.user(UNIT_TEST_USER)
										.build();
		try {
			connection.startTransaction();
			admin.disconnect(connection.id());
			//the connection is not replaced during a transaction, its operations failing on the session lost
			DatabaseException exception = assertThrows(DatabaseException.class, () -> connection.select(all(Employee.TYPE)));
			assertInstanceOf(RemoteException.class, exception.getCause());
			connection.rollbackTransaction();
			//replaced once the transaction has ended
			connection.select(all(Employee.TYPE));
		}
		finally {
			connection.close();
		}
	}

	@Test
	void remoteEntityConnection() throws Exception {
		//this asserts reconnection the moment the server disconnects the client,
		//so the connection must be checked on every call rather than once per interval
		EntityConnection.VALIDITY_CHECK_INTERVAL.set(0L);
		try {
			remoteEntityConnectionTest();
		}
		finally {
			EntityConnection.VALIDITY_CHECK_INTERVAL.remove();
		}
	}

	private void remoteEntityConnectionTest() throws Exception {
		EntityConnection connection =
						RemoteEntityConnection.builder()
										.hostname("localhost")
										.port(CONFIGURATION.port())
										.registryPort(CONFIGURATION.registryPort())
										.domain(TestDomain.DOMAIN)
										.clientType("TestClient")
										.user(UNIT_TEST_USER)
										.build();

		//established when built
		assertTrue(connection.connected());

		//disconnected server side, which connected() reports without healing, it being a question
		admin.disconnect(connection.id());
		assertFalse(connection.connected());

		//an operation re-establishes it, through the same instance
		connection.select(all(Employee.TYPE));
		assertTrue(connection.connected());

		connection.close();
		assertFalse(connection.connected());

		//close is terminal
		assertThrows(IllegalStateException.class, () -> connection.select(all(Employee.TYPE)));
	}

	@Test
	void connectionPerBuild() {
		//a builder configures a client, each build() is a connection of its own, sharing the
		//builder must not collapse them into a single connection server side
		RemoteEntityConnection.Builder builder = RemoteEntityConnection.builder()
						.hostname("localhost")
						.port(CONFIGURATION.port())
						.registryPort(CONFIGURATION.registryPort())
						.domain(TestDomain.DOMAIN)
						.clientType("TestClient")
						.user(UNIT_TEST_USER);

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
		}
		finally {
			one.close();
			two.close();
		}
	}

	@Test
	void savepoints() {
		//UNIT_TEST_USER is a pooled user, so the transaction keeps its pooled connection between invocations
		EntityConnection connection = RemoteEntityConnection.builder()
						.hostname("localhost")
						.port(CONFIGURATION.port())
						.registryPort(CONFIGURATION.registryPort())
						.domain(TestDomain.DOMAIN)
						.clientType("TestClient")
						.user(UNIT_TEST_USER)
						.build();
		try {
			connection.startTransaction();
			insertDepartment(connection, 81);
			Savepoint savepoint = connection.savepoint();
			insertDepartment(connection, 82);
			connection.rollback(savepoint);
			assertEquals(1, connection.count(Count.where(Department.ID.between(81, 89))));
			assertThrows(IllegalStateException.class, () -> connection.rollback(savepoint));
			connection.release(connection.savepoint());
			connection.rollbackTransaction();
			assertThrows(IllegalStateException.class, connection::savepoint);
		}
		finally {
			connection.close();
		}
	}

	@Test
	void methodTracesNotConnected() {
		assertThrows(IllegalArgumentException.class, () -> admin.methodTraces(UUID.randomUUID()));
	}

	private static void insertDepartment(EntityConnection connection, int deptno) {
		connection.insert(connection.entities().entity(Department.TYPE)
						.with(Department.ID, deptno)
						.with(Department.NAME, "SAVEPOINT" + deptno)
						.build());
	}

	private static EntityServerConfiguration configure() {
		Clients.SERVER_HOSTNAME.set("localhost");
		Clients.TRUSTSTORE.set("src/main/config/truststore.jks");
		Clients.resolveTrustStore();
		ServerConfiguration.RMI_SERVER_HOSTNAME.set("localhost");
		ServerConfiguration.KEYSTORE.set("src/main/config/keystore.jks");
		ServerConfiguration.KEYSTORE_PASSWORD.set("crappypass");
		SerializationFilterFactory.SERIALIZATION_FILTER_PATTERN_FILE.set("classpath:serialization-whitelist-test.txt");

		return EntityServerConfiguration.builder()
						.database(Database.instance())
						.port(3223)
						.registryPort(3221)
						.adminPort(3223)
						.adminUser(User.parse("scott:tiger"))
						.connectionPoolUsers(singletonList(UNIT_TEST_USER))
						.clientTypeIdleConnectionTimeouts(singletonMap("ClientType", 10000))
						.domainClasses(asList("is.codion.framework.server.TestDomain", "is.codion.framework.server.ConfigureDb"))
						.methodTracing(true)
						.sslEnabled(true)
						.objectInputFilterFactory(SerializationFilterFactory.class.getName())
						.authenticator(TestAuthenticator.class.getName())
						//a mixed setup, the TestAuthenticator authenticating its own client type, the database the others
						.authenticatorExemptions(asList("ClientType", "TestClient", EntityServerTest.class.getSimpleName()))
						.build();
	}

	public static class EmptyDomain extends DomainModel {
		private EmptyDomain() {
			super(DomainType.domainType(EmptyDomain.class));
		}
	}
}
