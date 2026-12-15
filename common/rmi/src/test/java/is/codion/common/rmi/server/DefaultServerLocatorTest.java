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
 * Copyright (c) 2021 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.rmi.server;

import is.codion.common.utilities.user.User;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.rmi.NotBoundException;
import java.rmi.Remote;
import java.rmi.RemoteException;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test suite for DefaultServerLocator (Server.Locator).
 */
public class DefaultServerLocatorTest {

	private static final String SERVER_NAME = "DefaultServerLocatorTestServer";

	//started once, a server started for each test failing now and then on CI to bind the port of the one the test
	//before shut down, the port not yet released
	private static AbstractServer<Remote, ServerAdmin> server;

	@BeforeAll
	static void setUp() throws RemoteException {
		//the servers bind themselves into a registry of their own when started, the tests binding them into the default one
		server = new TestServer(ServerConfiguration.builder()
						.port(12345)
						.registryPort(12347)
						.serverName(SERVER_NAME)
						.sslEnabled(false)
						.objectInputFilterFactoryRequired(false)
						.build());
		server.start();
	}

	@AfterAll
	static void tearDown() {
		server.shutdown();
	}

	@Test
	void findServer() throws RemoteException, NotBoundException {
		Registry registry = Server.Locator.registry(Registry.REGISTRY_PORT);
		registry.rebind(SERVER_NAME, server);
		try {
			//not found on another port
			assertThrows(NotBoundException.class, Server.Locator.builder()
							.hostname("localhost")
							.namePrefix(SERVER_NAME)
							.registryPort(Registry.REGISTRY_PORT)
							.port(42)::locate);
			assertNotNull(locate());
		}
		finally {
			unbind(registry, SERVER_NAME);
		}
	}

	@Test
	void serverWithoutConnectionsAvailable() throws RemoteException, NotBoundException {
		//a server without connections available is found last rather than left out, its connect() telling the client
		//why, where the client found no server at all
		String fullServerName = SERVER_NAME + "Full";
		AbstractServer<Remote, ServerAdmin> fullServer = new TestServer(ServerConfiguration.builder()
						.port(12346)
						.registryPort(12348)
						.serverName(fullServerName)
						.sslEnabled(false)
						.objectInputFilterFactoryRequired(false)
						.build());
		fullServer.start();
		fullServer.connectionLimit(0);
		Registry registry = Server.Locator.registry(Registry.REGISTRY_PORT);
		try {
			registry.rebind(fullServerName, fullServer);
			assertEquals(fullServerName, locate().information().name());
			//one with connections available found first
			registry.rebind(SERVER_NAME, server);
			assertEquals(SERVER_NAME, locate().information().name());
		}
		finally {
			unbind(registry, fullServerName);
			unbind(registry, SERVER_NAME);
			fullServer.shutdown();
		}
	}

	@Test
	void informationOnlyForARequiredPort() throws RemoteException, NotBoundException {
		//a round trip, asked only where a port is required, connectionsAvailable() proving the server reachable
		AtomicInteger informations = new AtomicInteger();
		Remote counting = (Remote) Proxy.newProxyInstance(Server.class.getClassLoader(), new Class<?>[] {Server.class},
						(proxy, method, args) -> {
							if (method.getName().equals("information")) {
								informations.incrementAndGet();
							}
							try {
								return method.invoke(server, args);
							}
							catch (InvocationTargetException e) {
								throw e.getCause();
							}
						});
		Registry registry = Server.Locator.registry(Registry.REGISTRY_PORT);
		registry.rebind(SERVER_NAME, UnicastRemoteObject.exportObject(counting, 0));
		try {
			locate();
			assertEquals(0, informations.get());
			Server.Locator.builder()
							.hostname("localhost")
							.namePrefix(SERVER_NAME)
							.registryPort(Registry.REGISTRY_PORT)
							.port(12345)
							.locate();
			assertEquals(1, informations.get());
		}
		finally {
			unbind(registry, SERVER_NAME);
			UnicastRemoteObject.unexportObject(counting, true);
		}
	}

	private static Server<Remote, ServerAdmin> locate() throws RemoteException, NotBoundException {
		return Server.Locator.builder()
						.hostname("localhost")
						.namePrefix(SERVER_NAME)
						.registryPort(Registry.REGISTRY_PORT)
						.port(-1)
						.locate();
	}

	private static void unbind(Registry registry, String name) {
		try {
			registry.unbind(name);
		}
		catch (Exception e) {/*not bound*/}
	}

	/**
	 * Simple test server implementation for testing server location.
	 */
	private static class TestServer extends AbstractServer<Remote, ServerAdmin> {

		private TestServer(ServerConfiguration configuration) {
			super(configuration);
		}

		@Override
		protected Remote connect(RemoteSession session) {
			return null;
		}

		@Override
		public ServerAdmin admin(User user) {
			return null;
		}

		@Override
		protected void disconnect(Remote connection) {
			// No-op for test
		}

		@Override
		protected void maintainConnections(Collection<SessionConnection<Remote>> connections) {
			// No-op for test
		}
	}
}
