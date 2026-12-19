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
 * Copyright (c) 2011 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.rmi.server;

import is.codion.common.rmi.client.ConnectionRequest;
import is.codion.common.rmi.server.ServerAdmin.ServerStatistics;
import is.codion.common.rmi.server.ServerAdmin.ThreadStatistics;
import is.codion.common.rmi.server.exception.ConnectionNotAvailableException;
import is.codion.common.rmi.server.exception.LoginException;
import is.codion.common.rmi.server.exception.ServerAuthenticationException;
import is.codion.common.rmi.server.exception.ServerException;
import is.codion.common.utilities.user.User;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.rmi.NoSuchObjectException;
import java.rmi.NotBoundException;
import java.rmi.Remote;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.server.UnicastRemoteObject;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static java.util.Collections.singletonList;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;

public class AbstractServerTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));
	private static final int PORT = 1234;
	private static final String CLIENT_TYPE = "AbstractServerTest";

	private static TestServer server;

	@BeforeAll
	static void startServer() throws RemoteException {
		server = new TestServer();
	}

	@AfterAll
	static void stopServer() {
		server.shutdown();
		assertEquals(1, TestAuthenticator.CLOSE_COUNTER.get());
	}

	@Test
	void testConnectionCount() throws RemoteException, ServerException {
		ConnectionRequest connectionRequest = ConnectionRequest.builder().user(UNIT_TEST_USER).clientType(CLIENT_TYPE).build();
		ConnectionRequest connectionRequest2 = ConnectionRequest.builder().user(UNIT_TEST_USER).clientType(CLIENT_TYPE).build();
		ConnectionRequest connectionRequest3 = ConnectionRequest.builder().user(UNIT_TEST_USER).clientType(CLIENT_TYPE).build();
		server.connect(connectionRequest);
		assertEquals(1, server.connectionCount());
		server.connect(connectionRequest2);
		assertEquals(2, server.connectionCount());
		server.disconnect(connectionRequest.connectionId());
		assertEquals(1, server.connectionCount());
		server.connect(connectionRequest);
		assertEquals(2, server.connectionCount());
		server.connect(connectionRequest3);
		assertEquals(3, server.connectionCount());
		server.disconnect(connectionRequest3.connectionId());
		assertEquals(2, server.connectionCount());
		server.disconnect(connectionRequest2.connectionId());
		assertEquals(1, server.connectionCount());
		server.disconnect(connectionRequest.connectionId());
		assertEquals(0, server.connectionCount());
	}

	@Test
	void testConnectionLimitReached() throws RemoteException, ServerException {
		ConnectionRequest connectionRequest = ConnectionRequest.builder().user(UNIT_TEST_USER).clientType(CLIENT_TYPE).build();
		ConnectionRequest connectionRequest2 = ConnectionRequest.builder().user(UNIT_TEST_USER).clientType(CLIENT_TYPE).build();
		server.connectionLimit(1);
		assertEquals(1, server.connectionLimit());
		server.connect(connectionRequest);
		assertThrows(ConnectionNotAvailableException.class, () -> server.connect(connectionRequest2));
		server.disconnect(connectionRequest.connectionId());
		server.connectionLimit(-1);
	}

	@Test
	void testConnect() throws RemoteException, ServerException {
		ConnectionRequest connectionRequest = ConnectionRequest.builder().user(UNIT_TEST_USER).clientType(CLIENT_TYPE).build();
		ServerTest connection = server.connect(connectionRequest);
		assertNotNull(connection);
		ServerTest connection2 = server.connect(connectionRequest);
		assertSame(connection, connection2);
		Map<RemoteSession, ServerTest> connections = server.connections();
		assertEquals(1, connections.size());
		assertSame(connection, server.connection(connectionRequest.connectionId()));

		ServerAdmin admin = server.getAdmin();
		Collection<RemoteSession> sessions = admin.sessions();
		assertFalse(sessions.isEmpty());
		sessions.forEach(session -> assertEquals(0, session.request().user().password().length));
		sessions.forEach(session -> assertEquals(0, session.databaseUser().password().length));
		admin.users().forEach(user -> assertEquals(0, user.password().length));

		RemoteSession session = server.sessions().iterator().next();
		session.request();
		session.clientHost();
		session.request().version();
		session.request().frameworkVersion();
		session.databaseUser();
		session.toString();
		server.disconnect(connectionRequest.connectionId());
		assertThrows(IllegalArgumentException.class, () -> server.connection(connectionRequest.connectionId()));
		ServerTest connection3 = server.connect(connectionRequest);
		assertNotSame(connection, connection3);
		assertNotNull(server.information());
		admin.disconnect(connection3.session().id());
		assertThrows(IllegalArgumentException.class, () -> server.connection(connection3.session().id()));
		assertThrows(NullPointerException.class, () -> server.connect((ConnectionRequest) null));
	}

	@Test
	void testAuthenticator() throws RemoteException, ServerException {
		TestAuthenticator.LOGIN_COUNTER.set(0);
		TestAuthenticator.LOGOUT_COUNTER.set(0);
		TestAuthenticator.CLOSE_COUNTER.set(0);

		ConnectionRequest connectionRequest = ConnectionRequest.builder().user(UNIT_TEST_USER).clientType(CLIENT_TYPE).build();
		ServerTest connection = server.connect(connectionRequest);
		assertNotNull(connection);
		assertEquals(connectionRequest.connectionId(), connection.session().id());

		server.disconnect(connectionRequest.connectionId());

		connection = server.connect(connectionRequest);
		assertEquals(2, TestAuthenticator.LOGIN_COUNTER.get());
		assertNotNull(connection);
		assertEquals(connectionRequest.connectionId(), connection.session().id());

		server.disconnect(connectionRequest.connectionId());
		assertEquals(2, TestAuthenticator.LOGOUT_COUNTER.get());

		connection = server.connect(connectionRequest);
		assertEquals(3, TestAuthenticator.LOGIN_COUNTER.get());
		assertNotNull(connection);
		assertEquals(connectionRequest.connectionId(), connection.session().id());

		server.disconnect(connectionRequest.connectionId());
	}

	@Test
	void authenticatorReturningForeignSession() throws RemoteException, ServerException {
		//the server keys the connection by the id the client knows, so a session for some other
		//connection, however it came about, is a login failure rather than an unreachable connection
		ConnectionRequest connectionRequest = ConnectionRequest.builder().user(UNIT_TEST_USER).clientType(CLIENT_TYPE).build();
		TestAuthenticator.FOREIGN_SESSION = true;
		try {
			assertThrows(LoginException.class, () -> server.connect(connectionRequest));
			assertEquals(0, server.connectionCount());
		}
		finally {
			TestAuthenticator.FOREIGN_SESSION = false;
		}
		server.connect(connectionRequest);
		assertEquals(1, server.connectionCount());
		server.disconnect(connectionRequest.connectionId());
	}

	@Test
	void connectionTheftWrongPassword() throws RemoteException, ServerException {
		UUID connectionId = UUID.randomUUID();
		ConnectionRequest connectionRequest = ConnectionRequest.builder()
						.user(UNIT_TEST_USER)
						.clientType(CLIENT_TYPE)
						.connectionId(connectionId)
						.build();
		ConnectionRequest connectionRequest2 = ConnectionRequest.builder()
						.user(User.user(UNIT_TEST_USER.username(), "test".toCharArray()))
						.clientType(CLIENT_TYPE)
						.connectionId(connectionId)
						.build();

		server.connect(connectionRequest);

		//try to steal the connection using the same connectionId, but incorrect user credentials
		assertThrows(ServerAuthenticationException.class, () -> server.connect(connectionRequest2));

		server.disconnect(connectionRequest.connectionId());
	}

	@Test
	void connectionTheftWrongUsername() throws RemoteException, ServerException {
		UUID connectionId = UUID.randomUUID();
		ConnectionRequest connectionRequest = ConnectionRequest.builder()
						.user(UNIT_TEST_USER)
						.clientType(CLIENT_TYPE)
						.connectionId(connectionId)
						.build();
		ConnectionRequest connectionRequest2 = ConnectionRequest.builder()
						.user(User.user("test", UNIT_TEST_USER.password()))
						.clientType(CLIENT_TYPE)
						.connectionId(connectionId)
						.build();

		server.connect(connectionRequest);

		//try to steal the connection using the same connectionId, but incorrect user credentials
		assertThrows(ServerAuthenticationException.class, () -> server.connect(connectionRequest2));

		server.disconnect(connectionRequest.connectionId());
		System.out.println(server.connectionCount());
	}

	@Test
	void admin() throws RemoteException {
		ServerAdmin admin = server.getAdmin();
		admin.sessions();
		admin.connectionLimit(10);
		admin.connectionLimit();
		admin.users();
		admin.systemProperties();
		ServerInformation serverInformation = admin.serverInformation();
		serverInformation.name();
		serverInformation.id();
		serverInformation.port();
		serverInformation.version();
		serverInformation.locale();
		serverInformation.timeZone();
		serverInformation.startTime();
		ServerStatistics serverStatistics = admin.statistics(System.currentTimeMillis());
		serverStatistics.connectionCount();
		serverStatistics.connectionLimit();
		serverStatistics.usedMemory();
		try {
			ThreadStatistics threadStatistics = serverStatistics.threadStatistics();
			threadStatistics.threadCount();
			threadStatistics.daemonThreadCount();
			threadStatistics.threadStateCount();
		}
		catch (NullPointerException e) {/*See above*/}
		serverStatistics.totalMemory();
		serverStatistics.gcEvents();
		serverStatistics.connectionCount();
		serverStatistics.maximumMemory();
		serverStatistics.connectionLimit();
		serverStatistics.processCpuLoad();
		serverStatistics.systemCpuLoad();
		serverStatistics.requestCount();
		serverStatistics.timestamp();
	}

	@Test
	void rmiDisabledServerNotExported() throws RemoteException, ServerException {
		TestServer rmiDisabled = new TestServer(ServerConfiguration.builder()
						.rmi(false)
						.port(PORT + 1)
						.serverName("rmiDisabledTestServer")
						.objectInputFilterFactoryRequired(false)
						.build());
		try {
			rmiDisabled.start();
			//the server object is not exported for RMI: unexporting a never-exported object throws
			//(the admin is exported by TestServer regardless, but the server itself is not)
			assertThrows(NoSuchObjectException.class, () -> UnicastRemoteObject.unexportObject(rmiDisabled, true));
			//an in-process connect() still works: no active RMI client host, so it is not treated as a remote call
			ServerTest connection = rmiDisabled.connect(ConnectionRequest.builder()
							.user(UNIT_TEST_USER).clientType("rmiDisabledClient").build());
			assertNotNull(connection);
		}
		finally {
			rmiDisabled.shutdown();
		}
	}

	@Test
	void shuttingDown() throws RemoteException {
		//a server shutting down refuses a connection as one not accepting more, rather than as a login failing
		TestServer shuttingDown = new TestServer(ServerConfiguration.builder()
						.port(PORT + 2)
						.serverName("shuttingDownTestServer")
						.objectInputFilterFactoryRequired(false)
						.build());
		shuttingDown.shutdown();
		assertThrows(ConnectionNotAvailableException.class, () -> shuttingDown.connect(ConnectionRequest.builder()
						.user(UNIT_TEST_USER).clientType(CLIENT_TYPE).build()));
	}

	@Test
	void clientTypeWithoutAuthenticator() {
		//the client type being the client's own claim, one without an authenticator, on a server with authenticators, is
		//refused rather than connected unauthenticated, the message naming nothing but the client's own claim
		ServerAuthenticationException exception = assertThrows(ServerAuthenticationException.class,
						() -> server.connect(connectionRequest("UnknownClientType")));
		assertEquals("Client type not accepted: UnknownClientType", exception.getMessage());
	}

	@Test
	void authenticatorExemptions() throws RemoteException, ServerException {
		//a mixed setup, one client type authenticated by its authenticator, an exempt one by connect() alone
		TestServer mixed = new TestServer(ServerConfiguration.builder()
						.port(PORT + 3)
						.serverName("authenticatorExemptionsTestServer")
						.objectInputFilterFactoryRequired(false)
						.authenticator(OtherAuthenticator.class.getName())
						.authenticatorExemptions(singletonList("ExemptClientType"))
						.build());
		try {
			assertNotNull(mixed.connect(connectionRequest(OtherAuthenticator.CLIENT_TYPE)));
			assertNotNull(mixed.connect(connectionRequest("ExemptClientType")));
			assertThrows(ServerAuthenticationException.class, () -> mixed.connect(connectionRequest("UnknownClientType")));
		}
		finally {
			mixed.shutdown();
		}
	}

	@Test
	void sharedAuthenticator() throws RemoteException, ServerException {
		//a shared authenticator authenticating every connection, no client type is refused, one without an authenticator
		//of its own included, beside one with
		TestServer shared = new TestServer(ServerConfiguration.builder()
						.port(PORT + 4)
						.serverName("sharedAuthenticatorTestServer")
						.objectInputFilterFactoryRequired(false)
						.authenticator(SharedAuthenticator.class.getName())
						.authenticator(OtherAuthenticator.class.getName())
						.build());
		try {
			assertNotNull(shared.connect(connectionRequest("AnyClientType")));
		}
		finally {
			shared.shutdown();
		}
	}

	@Test
	void start() throws RemoteException, NotBoundException {
		TestServer started = new TestServer(ServerConfiguration.builder()
						.port(PORT + 5)
						.registryPort(PORT + 6)
						.serverName("startTestServer")
						.objectInputFilterFactoryRequired(false)
						.authenticator(OtherAuthenticator.class.getName())
						.auxiliaryServerFactories(singletonList(EarlyAuxiliaryServerFactory.class.getName()))
						.build());
		try {
			//nothing published before start(), the server not exported, the auxiliary server not created
			assertThrows(NoSuchObjectException.class, () -> UnicastRemoteObject.unexportObject(started, true));
			assertTrue(started.auxiliaryServers().isEmpty());
			started.start();
			assertNotNull(LocateRegistry.getRegistry(PORT + 6).lookup("startTestServer"));
			//the auxiliary server, connecting as soon as it starts, reaches a fully constructed server, its authenticators
			//loaded, refusing a client type without one, and its admin, set by the subclass constructor, available
			EarlyAuxiliaryServer auxiliaryServer = (EarlyAuxiliaryServer) started.auxiliaryServers().iterator().next();
			assertInstanceOf(ServerAuthenticationException.class, auxiliaryServer.connectResult);
			assertInstanceOf(ServerAdmin.class, auxiliaryServer.adminResult);
			assertThrows(IllegalStateException.class, started::start);
		}
		finally {
			started.shutdown();
		}
		assertThrows(IllegalStateException.class, started::start);
	}

	@Test
	void connectWhileCreating() throws Exception {
		//a connection being created, waiting for a pooled database connection held by a client in a transaction for
		//example, must not keep that client from reaching its connection, which an http client does with every request
		ConnectionRequest existing = connectionRequest(CLIENT_TYPE);
		ServerTest connection = server.connect(existing);
		ConnectionRequest blocked = ConnectionRequest.builder()
						.user(UNIT_TEST_USER)
						.clientType(CLIENT_TYPE)
						.parameter(TestServer.BLOCK, true)
						.build();
		TestServer.creating = new CountDownLatch(1);
		TestServer.created = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(2);
		try {
			Future<ServerTest> created = executor.submit(() -> server.connect(blocked));
			assertTrue(TestServer.creating.await(10, SECONDS));
			//the same connection id, waiting for the connection being created rather than creating another
			Future<ServerTest> createdToo = executor.submit(() -> server.connect(blocked));
			assertSame(connection, assertTimeoutPreemptively(Duration.ofSeconds(10), () -> server.connect(existing)));
			TestServer.created.countDown();
			assertSame(created.get(10, SECONDS), createdToo.get(10, SECONDS));
		}
		finally {
			TestServer.created.countDown();
			executor.shutdownNow();
			server.disconnect(existing.connectionId());
			server.disconnect(blocked.connectionId());
		}
	}

	@Test
	void emptyServerName() {
		assertThrows(IllegalArgumentException.class, () -> ServerConfiguration.builder().port(PORT).serverName((String) null).build());
		assertThrows(IllegalArgumentException.class, () -> ServerConfiguration.builder().port(PORT).serverName("").build());

		assertThrows(IllegalArgumentException.class, () -> new TestServer(ServerConfiguration.builder().port(PORT).serverName(() -> null).build()));
		assertThrows(IllegalArgumentException.class, () -> new TestServer(ServerConfiguration.builder().port(PORT).serverName(() -> "").build()));
	}

	private static class ServerTestImpl implements ServerTest {

		private final RemoteSession session;

		public ServerTestImpl(RemoteSession session) {
			this.session = session;
		}

		@Override
		public RemoteSession session() throws RemoteException {
			return session;
		}
	}

	private interface ServerTest extends Remote {
		RemoteSession session() throws RemoteException;
	}

	private static ConnectionRequest connectionRequest(String clientType) {
		return ConnectionRequest.builder()
						.user(UNIT_TEST_USER)
						.clientType(clientType)
						.build();
	}

	private static ServerConfiguration configuration() {
		return ServerConfiguration.builder()
						.port(PORT)
						.serverName("remoteServerTestServer")
						.objectInputFilterFactoryRequired(false)
						.authenticator(TestAuthenticator.class.getName())
						.build();
	}

	private static final class TestServer extends AbstractServer<ServerTest, ServerAdmin> {

		private static final ServerConfiguration CONFIGURATION = configuration();
		private static final String BLOCK = "block";

		//a connection requested with the BLOCK parameter counts down creating, then waits for created
		private static volatile CountDownLatch creating = new CountDownLatch(0);
		private static volatile CountDownLatch created = new CountDownLatch(0);

		private TestServer() throws RemoteException {
			this(CONFIGURATION);
		}

		private TestServer(ServerConfiguration configuration) throws RemoteException {
			super(configuration);
			setAdmin(new AbstractServerAdmin(this, configuration) {});
		}

		@Override
		protected ServerTest connect(RemoteSession session) {
			if (session.request().parameters().containsKey(BLOCK)) {
				creating.countDown();
				try {
					created.await();
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					throw new RuntimeException(e);
				}
			}

			return new ServerTestImpl(session);
		}

		@Override
		public ServerAdmin admin(User user) throws RemoteException {
			return getAdmin();
		}

		@Override
		protected void disconnect(ServerTest connection) {}

		@Override
		protected void maintainConnections(Collection<SessionConnection<ServerTest>> connections) throws RemoteException {}
	}

	public static final class EarlyAuxiliaryServerFactory implements AuxiliaryServerFactory<Remote, ServerAdmin, EarlyAuxiliaryServer> {

		@Override
		public EarlyAuxiliaryServer create(Server<Remote, ServerAdmin> server) {
			return new EarlyAuxiliaryServer(server);
		}
	}

	// Connects as soon as it starts, as a client of an HTTP server may, recording the results
	static final class EarlyAuxiliaryServer implements AuxiliaryServer {

		private final Server<Remote, ServerAdmin> server;

		private volatile Object connectResult;
		private volatile Object adminResult;

		private EarlyAuxiliaryServer(Server<Remote, ServerAdmin> server) {
			this.server = server;
		}

		@Override
		public void start() {
			connectResult = result(() -> server.connect(connectionRequest("UnknownClientType")));
			adminResult = result(() -> server.admin(UNIT_TEST_USER));
		}

		@Override
		public void stop() {}

		@Override
		public String information() {
			return "EarlyAuxiliaryServer";
		}

		private static Object result(Callable<?> callable) {
			try {
				return callable.call();
			}
			catch (Exception e) {
				return e;
			}
		}
	}

	public static final class OtherAuthenticator implements Authenticator {

		static final String CLIENT_TYPE = "OtherClientType";

		@Override
		public Optional<String> clientType() {
			return Optional.of(CLIENT_TYPE);
		}

		@Override
		public RemoteSession login(RemoteSession session) {
			return session;
		}
	}

	public static final class SharedAuthenticator implements Authenticator {

		@Override
		public RemoteSession login(RemoteSession session) {
			return session;
		}
	}

	public static final class TestAuthenticator implements Authenticator {

		static final AtomicInteger LOGIN_COUNTER = new AtomicInteger();
		static final AtomicInteger LOGOUT_COUNTER = new AtomicInteger();
		static final AtomicInteger CLOSE_COUNTER = new AtomicInteger();
		static volatile boolean FOREIGN_SESSION = false;

		@Override
		public Optional<String> clientType() {
			return Optional.of(CLIENT_TYPE);
		}

		@Override
		public RemoteSession login(RemoteSession session) {
			LOGIN_COUNTER.incrementAndGet();
			if (FOREIGN_SESSION) {
				//a session for some other connection, which the server must refuse
				return RemoteSession.builder()
								.request(ConnectionRequest.builder()
												.user(session.request().user())
												.clientType(session.request().clientType())
												.build())
								.clientHost(session.clientHost())
								.build();
			}

			return session;
		}

		@Override
		public void logout(RemoteSession session) {
			LOGOUT_COUNTER.incrementAndGet();
		}

		@Override
		public void close() {
			CLOSE_COUNTER.incrementAndGet();
		}
	}
}
