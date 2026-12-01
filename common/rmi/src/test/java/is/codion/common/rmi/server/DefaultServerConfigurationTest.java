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
 * Copyright (c) 2025 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.rmi.server;

import is.codion.common.rmi.client.Clients;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLSocket;
import javax.rmi.ssl.SslRMIServerSocketFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.rmi.registry.Registry;
import java.rmi.server.RMIClientSocketFactory;
import java.rmi.server.RMIServerSocketFactory;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.Collection;
import java.util.Optional;

import static java.util.Collections.singleton;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Test suite for DefaultServerConfiguration.
 * Tests builder pattern, property validation, and SSL configuration.
 */
public class DefaultServerConfigurationTest {

	private static final int TEST_PORT = 12345;
	private static final int TEST_REGISTRY_PORT = 1234;
	private static final int TEST_ADMIN_PORT = 5678;
	private static final String TEST_SERVER_NAME = "TestServer";
	private static final String TEST_AUXILIARY_CLASS = "com.example.AuxiliaryServer";
	private static final String TEST_FILTER_CLASS = "com.example.FilterFactory";
	private static final int TEST_MAINTENANCE_INTERVAL = 60000;
	private static final int TEST_CONNECTION_LIMIT = 100;
	private static final String TEST_TRUSTSTORE = "../../framework/server/src/main/config/truststore.jks";
	private static final String TEST_KEYSTORE = "../../framework/server/src/main/config/keystore.jks";
	private static final String TEST_KEYSTORE_PASSWORD = "crappypass";

	@Nested
	@DisplayName("Builder pattern tests")
	class BuilderPatternTest {

		@Test
		@DisplayName("Basic builder with port creates configuration")
		void builder_withPort_createsConfiguration() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT).build();

			assertEquals(TEST_PORT, config.port());
			assertEquals(Registry.REGISTRY_PORT, config.registryPort());
			assertNotNull(config.serverName());
			assertTrue(config.sslEnabled());
		}

		@Test
		@DisplayName("Builder with port and registry port creates configuration")
		void builder_withPortAndRegistryPort_createsConfiguration() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT).registryPort(TEST_REGISTRY_PORT).build();

			assertEquals(TEST_PORT, config.port());
			assertEquals(TEST_REGISTRY_PORT, config.registryPort());
		}

		@Test
		@DisplayName("Builder without a port rejects build")
		void builder_withoutPort_rejectsBuild() {
			assertThrows(IllegalStateException.class, () -> ServerConfiguration.builder().build());
			assertThrows(IllegalStateException.class, () -> ServerConfiguration.builder().port(-1).build());
		}

		@Test
		@DisplayName("RMI is enabled by default")
		void rmi_defaultsToTrue() {
			assertTrue(ServerConfiguration.builder().port(TEST_PORT).build().rmi());
		}

		@Test
		@DisplayName("RMI disabled without RMI or admin needs no port")
		void rmiDisabled_withoutAdmin_needsNoPort() {
			ServerConfiguration config = ServerConfiguration.builder().rmi(false).build();
			assertFalse(config.rmi());
			assertEquals(-1, config.port());
		}

		@Test
		@DisplayName("RMI disabled but admin exported still needs a port")
		void rmiDisabled_withAdmin_needsPort() {
			assertThrows(IllegalStateException.class, () ->
							ServerConfiguration.builder().rmi(false).adminPort(TEST_ADMIN_PORT).build());
			// with a port it builds, exporting the server for the admin/monitor interface
			ServerConfiguration config = ServerConfiguration.builder()
							.rmi(false).adminPort(TEST_ADMIN_PORT).port(TEST_PORT).build();
			assertFalse(config.rmi());
			assertEquals(TEST_ADMIN_PORT, config.adminPort());
		}

		@Test
		@DisplayName("Builder fluent interface works correctly")
		void builder_fluentInterface_worksCorrectly() {
			Collection<String> auxiliaryClasses = Arrays.asList(TEST_AUXILIARY_CLASS);

			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.adminPort(TEST_ADMIN_PORT)
							.serverName(TEST_SERVER_NAME)
							.auxiliaryServerFactories(auxiliaryClasses)
							.sslEnabled(false)
							.objectInputFilterFactory(TEST_FILTER_CLASS)
							.connectionMaintenanceInterval(TEST_MAINTENANCE_INTERVAL)
							.connectionLimit(TEST_CONNECTION_LIMIT)
							.build();

			assertEquals(TEST_PORT, config.port());
			assertEquals(TEST_ADMIN_PORT, config.adminPort());
			assertEquals(TEST_SERVER_NAME, config.serverName());
			assertTrue(config.auxiliaryServerFactories().containsAll(auxiliaryClasses));
			assertEquals(auxiliaryClasses.size(), config.auxiliaryServerFactories().size());
			assertFalse(config.sslEnabled());
			assertEquals(Optional.of(TEST_FILTER_CLASS), config.objectInputFilterFactory());
			assertEquals(TEST_MAINTENANCE_INTERVAL, config.connectionMaintenanceInterval());
			assertEquals(TEST_CONNECTION_LIMIT, config.connectionLimit());
		}
	}

	@Nested
	@DisplayName("Server name configuration")
	class ServerNameConfigurationTest {

		@Test
		@DisplayName("String server name is stored correctly")
		void serverName_withString_isStoredCorrectly() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.serverName(TEST_SERVER_NAME)
							.build();

			assertEquals(TEST_SERVER_NAME, config.serverName());
		}

		@Test
		@DisplayName("Supplier server name is stored correctly")
		void serverName_withSupplier_isStoredCorrectly() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.serverName(() -> TEST_SERVER_NAME)
							.build();

			assertEquals(TEST_SERVER_NAME, config.serverName());
		}

		@Test
		@DisplayName("Null string server name throws exception")
		void serverName_withNullString_throwsException() {
			assertThrows(IllegalArgumentException.class, () ->
							ServerConfiguration.builder().port(TEST_PORT).serverName((String) null));
		}

		@Test
		@DisplayName("Empty string server name throws exception")
		void serverName_withEmptyString_throwsException() {
			assertThrows(IllegalArgumentException.class, () ->
							ServerConfiguration.builder().port(TEST_PORT).serverName(""));
		}

		@Test
		@DisplayName("Null supplier throws NPE")
		void serverName_withNullSupplier_throwsNPE() {
			assertThrows(NullPointerException.class, () ->
							ServerConfiguration.builder().port(TEST_PORT).serverName((java.util.function.Supplier<String>) null));
		}

		@Test
		@DisplayName("Supplier returning null throws exception on access")
		void serverName_supplierReturningNull_throwsExceptionOnAccess() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.serverName(() -> null)
							.build();

			assertThrows(IllegalArgumentException.class, config::serverName);
		}

		@Test
		@DisplayName("Supplier returning empty string throws exception on access")
		void serverName_supplierReturningEmpty_throwsExceptionOnAccess() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.serverName(() -> "")
							.build();

			assertThrows(IllegalArgumentException.class, config::serverName);
		}
	}

	@Nested
	@DisplayName("SSL configuration")
	class SSLConfigurationTest {

		@Test
		@DisplayName("SSL enabled by default")
		void ssl_enabledByDefault() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT).build();

			assertTrue(config.sslEnabled());
			assertTrue(config.rmiClientSocketFactory().isPresent());
			assertTrue(config.rmiServerSocketFactory().isPresent());
			assertInstanceOf(SslClientSocketFactory.class, config.rmiClientSocketFactory().get());
			assertInstanceOf(SslServerSocketFactory.class, config.rmiServerSocketFactory().get());
		}

		@Test
		@DisplayName("SSL can be disabled")
		void ssl_canBeDisabled() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.sslEnabled(false)
							.build();

			assertFalse(config.sslEnabled());
			assertFalse(config.rmiClientSocketFactory().isPresent());
			assertFalse(config.rmiServerSocketFactory().isPresent());
		}

		@Test
		@DisplayName("SSL re-enabled after being disabled")
		void ssl_reEnabledAfterDisabling() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.sslEnabled(false)
							.sslEnabled(true)
							.build();

			assertTrue(config.sslEnabled());
			assertTrue(config.rmiClientSocketFactory().isPresent());
			assertTrue(config.rmiServerSocketFactory().isPresent());
		}

		@Test
		@DisplayName("Client socket factory trusts the truststore of the client, whatever the default context trusts")
		void ssl_clientSocketFactoryTrustsTrustStore() throws Exception {
			Clients.TRUSTSTORE.set(TEST_TRUSTSTORE);
			try {
				assertDoesNotThrow(() -> handshake(clientSocketFactory(), "localhost"));
			}
			finally {
				Clients.TRUSTSTORE.set(null);
			}
		}

		@Test
		@DisplayName("Client socket factory identifies the endpoint, the certificate naming localhost, not its address")
		void ssl_clientSocketFactoryIdentifiesEndpoint() throws Exception {
			Clients.TRUSTSTORE.set(TEST_TRUSTSTORE);
			try {
				SSLHandshakeException exception = assertThrows(SSLHandshakeException.class,
								() -> handshake(clientSocketFactory(), "127.0.0.1"));
				assertTrue(exception.getMessage().contains("subject alternative names"), exception.getMessage());
				System.setProperty("jdk.rmi.ssl.client.enableEndpointIdentification", "false");
				assertDoesNotThrow(() -> handshake(clientSocketFactory(), "127.0.0.1"));
			}
			finally {
				System.clearProperty("jdk.rmi.ssl.client.enableEndpointIdentification");
				Clients.TRUSTSTORE.set(null);
			}
		}

		@Test
		@DisplayName("Server socket factory serves with the keystore specified, whatever the default context holds")
		void ssl_serverSocketFactoryServesKeyStore() throws Exception {
			//ssl used and a builder created before the keystore is specified
			SSLContext.getDefault();
			ServerConfiguration.builder();
			ServerConfiguration.KEYSTORE.set(TEST_KEYSTORE);
			ServerConfiguration.KEYSTORE_PASSWORD.set(TEST_KEYSTORE_PASSWORD);
			Clients.TRUSTSTORE.set(TEST_TRUSTSTORE);
			try {
				RMIServerSocketFactory serverSocketFactory = ServerConfiguration.builder().port(TEST_PORT).build()
								.rmiServerSocketFactory().orElseThrow();
				assertDoesNotThrow(() -> handshake(serverSocketFactory, clientSocketFactory(), "localhost"));
			}
			finally {
				ServerConfiguration.KEYSTORE.set(null);
				ServerConfiguration.KEYSTORE_PASSWORD.set(null);
				Clients.TRUSTSTORE.set(null);
			}
		}

		@Test
		@DisplayName("Server socket factory serves with the keystore specified on the classpath")
		void ssl_serverSocketFactoryServesClasspathKeyStore() throws Exception {
			//ssl used and a builder created before the keystore is specified
			SSLContext.getDefault();
			ServerConfiguration.builder();
			ServerConfiguration.CLASSPATH_KEYSTORE.set("keystore.jks");
			ServerConfiguration.KEYSTORE_PASSWORD.set(TEST_KEYSTORE_PASSWORD);
			Clients.TRUSTSTORE.set(TEST_TRUSTSTORE);
			try {
				RMIServerSocketFactory serverSocketFactory = ServerConfiguration.builder().port(TEST_PORT).build()
								.rmiServerSocketFactory().orElseThrow();
				assertDoesNotThrow(() -> handshake(serverSocketFactory, clientSocketFactory(), "localhost"));
			}
			finally {
				ServerConfiguration.CLASSPATH_KEYSTORE.set(null);
				ServerConfiguration.KEYSTORE_PASSWORD.set(null);
				Clients.TRUSTSTORE.set(null);
			}
		}

		@Test
		@DisplayName("Server socket factory fails with a keystore which can not be read, naming it")
		void ssl_serverSocketFactoryKeyStoreNotFound() throws Exception {
			ServerConfiguration.CLASSPATH_KEYSTORE.set("no/such/keystore.jks");
			try {
				RMIServerSocketFactory serverSocketFactory = ServerConfiguration.builder().port(TEST_PORT).build()
								.rmiServerSocketFactory().orElseThrow();
				IOException exception = assertThrows(IOException.class, () -> serverSocketFactory.createServerSocket(0));
				assertTrue(exception.getMessage().contains("no/such/keystore.jks"), exception.getMessage());
			}
			finally {
				ServerConfiguration.CLASSPATH_KEYSTORE.set(null);
			}
		}

		/**
		 * @return the client socket factory of a configuration, serialized and deserialized, as a client receives it
		 */
		private RMIClientSocketFactory clientSocketFactory() throws Exception {
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			try (ObjectOutputStream outputStream = new ObjectOutputStream(bytes)) {
				outputStream.writeObject(ServerConfiguration.builder().port(TEST_PORT).build().rmiClientSocketFactory().orElseThrow());
			}
			try (ObjectInputStream inputStream = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
				return (RMIClientSocketFactory) inputStream.readObject();
			}
		}

		private void handshake(RMIClientSocketFactory clientSocketFactory, String host) throws Exception {
			handshake(new SslRMIServerSocketFactory(serverContext(), null, null, false), clientSocketFactory, host);
		}

		private void handshake(RMIServerSocketFactory serverSocketFactory, RMIClientSocketFactory clientSocketFactory,
													 String host) throws Exception {
			try (ServerSocket serverSocket = serverSocketFactory.createServerSocket(0)) {
				Thread server = new Thread(() -> {
					try (SSLSocket socket = (SSLSocket) serverSocket.accept()) {
						socket.startHandshake();
					}
					catch (IOException e) {/*the handshake failing*/}
				});
				server.start();
				try (SSLSocket socket = (SSLSocket) clientSocketFactory.createSocket(host, serverSocket.getLocalPort())) {
					socket.startHandshake();
				}
				server.join(10_000);
			}
		}

		private SSLContext serverContext() throws Exception {
			KeyStore keyStore = KeyStore.getInstance(new File(TEST_KEYSTORE), TEST_KEYSTORE_PASSWORD.toCharArray());
			KeyManagerFactory keyManagerFactory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
			keyManagerFactory.init(keyStore, TEST_KEYSTORE_PASSWORD.toCharArray());
			SSLContext context = SSLContext.getInstance("TLS");
			context.init(keyManagerFactory.getKeyManagers(), null, null);

			return context;
		}
	}

	@Nested
	@DisplayName("Auxiliary server configuration")
	class AuxiliaryServerConfigurationTest {

		@Test
		@DisplayName("Empty auxiliary server list by default")
		void auxiliaryServers_emptyByDefault() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT).build();

			assertTrue(config.auxiliaryServerFactories().isEmpty());
		}

		@Test
		@DisplayName("Auxiliary server class names are stored")
		void auxiliaryServers_classNamesStored() {
			Collection<String> classNames = Arrays.asList("com.example.Server1", "com.example.Server2");

			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.auxiliaryServerFactories(classNames)
							.build();

			assertTrue(config.auxiliaryServerFactories().containsAll(classNames));
			assertEquals(classNames.size(), config.auxiliaryServerFactories().size());
		}

		@Test
		@DisplayName("Auxiliary server collection is immutable")
		void auxiliaryServers_collectionIsImmutable() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.auxiliaryServerFactories(Arrays.asList(TEST_AUXILIARY_CLASS))
							.build();

			assertThrows(UnsupportedOperationException.class, () ->
							config.auxiliaryServerFactories().add("new.class"));
		}

		@Test
		@DisplayName("Null auxiliary server collection throws NPE")
		void auxiliaryServers_nullCollection_throwsNPE() {
			assertThrows(NullPointerException.class, () ->
							ServerConfiguration.builder().port(TEST_PORT).auxiliaryServerFactories(null));
		}
	}

	@Nested
	@DisplayName("Authenticator exemptions configuration")
	class AuthenticatorExemptionsConfigurationTest {

		@Test
		@DisplayName("No client type exempt by default")
		void authenticatorExemptions_emptyByDefault() {
			assertTrue(ServerConfiguration.builder().port(TEST_PORT).build().authenticatorExemptions().isEmpty());
		}

		@Test
		@DisplayName("Exempt client types are stored, immutable")
		void authenticatorExemptions_stored() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.authenticatorExemptions(Arrays.asList("Employees", "The Pet Store"))
							.build();

			assertTrue(config.authenticatorExemptions().containsAll(Arrays.asList("Employees", "The Pet Store")));
			assertEquals(2, config.authenticatorExemptions().size());
			assertThrows(UnsupportedOperationException.class, () -> config.authenticatorExemptions().add("World"));
		}

		@Test
		@DisplayName("Exempt client types are read from the comma separated property, trimmed")
		void authenticatorExemptions_fromProperty() {
			ServerConfiguration.AUTHENTICATOR_EXEMPTIONS.set("Employees, The Pet Store");
			try {
				ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT).build();

				assertTrue(config.authenticatorExemptions().containsAll(Arrays.asList("Employees", "The Pet Store")));
				assertEquals(2, config.authenticatorExemptions().size());
				//an explicit value replaces the one from the property, the last call wins
				config = ServerConfiguration.builder().port(TEST_PORT)
								.authenticatorExemptions(Arrays.asList("World"))
								.build();
				assertEquals(singleton("World"), config.authenticatorExemptions());
				config = ServerConfiguration.builder().port(TEST_PORT)
								.authenticatorExemptions(Arrays.asList("World"))
								.authenticatorExemptions(Arrays.asList("Chinook"))
								.build();
				assertEquals(singleton("Chinook"), config.authenticatorExemptions());
			}
			finally {
				ServerConfiguration.AUTHENTICATOR_EXEMPTIONS.remove();
			}
		}
	}

	@Nested
	@DisplayName("Port configuration")
	class PortConfigurationTest {

		@Test
		@DisplayName("Server port is stored correctly")
		void port_serverPortStored() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT).build();

			assertEquals(TEST_PORT, config.port());
		}

		@Test
		@DisplayName("Registry port defaults to standard port")
		void port_registryPortDefaultsToStandard() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT).build();

			assertEquals(Registry.REGISTRY_PORT, config.registryPort());
		}

		@Test
		@DisplayName("Custom registry port is stored")
		void port_customRegistryPortStored() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT).registryPort(TEST_REGISTRY_PORT).build();

			assertEquals(TEST_REGISTRY_PORT, config.registryPort());
		}

		@Test
		@DisplayName("Admin port defaults to 0")
		void port_adminPortDefaultsToZero() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT).build();

			assertEquals(0, config.adminPort());
		}

		@Test
		@DisplayName("Custom admin port is stored")
		void port_customAdminPortStored() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.adminPort(TEST_ADMIN_PORT)
							.build();

			assertEquals(TEST_ADMIN_PORT, config.adminPort());
		}
	}

	@Nested
	@DisplayName("Filter and maintenance configuration")
	class FilterAndMaintenanceConfigurationTest {

		@Test
		@DisplayName("Object input filter factory class name is optional")
		void filter_objectInputFilterOptional() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT).build();

			// May be present due to system property, but test that it's at least accessible
			assertNotNull(config.objectInputFilterFactory());
		}

		@Test
		@DisplayName("Custom object input filter factory class name is stored")
		void filter_customObjectInputFilterStored() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.objectInputFilterFactory(TEST_FILTER_CLASS)
							.build();

			assertEquals(Optional.of(TEST_FILTER_CLASS), config.objectInputFilterFactory());
		}

		@Test
		@DisplayName("Null object input filter factory class name clears value")
		void filter_nullObjectInputFilterClears() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.objectInputFilterFactory(null)
							.build();

			assertEquals(Optional.empty(), config.objectInputFilterFactory());
		}

		@Test
		@DisplayName("Connection maintenance interval has default")
		void maintenance_intervalHasDefault() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT).build();

			assertEquals(ServerConfiguration.DEFAULT_CONNECTION_MAINTENANCE_INTERVAL,
							config.connectionMaintenanceInterval());
		}

		@Test
		@DisplayName("Custom connection maintenance interval is stored")
		void maintenance_customIntervalStored() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.connectionMaintenanceInterval(TEST_MAINTENANCE_INTERVAL)
							.build();

			assertEquals(TEST_MAINTENANCE_INTERVAL, config.connectionMaintenanceInterval());
		}

		@Test
		@DisplayName("Connection limit defaults to -1")
		void limit_connectionLimitDefaultsToNegativeOne() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT).build();

			assertEquals(-1, config.connectionLimit());
		}

		@Test
		@DisplayName("Custom connection limit is stored")
		void limit_customConnectionLimitStored() {
			ServerConfiguration config = ServerConfiguration.builder().port(TEST_PORT)
							.connectionLimit(TEST_CONNECTION_LIMIT)
							.build();

			assertEquals(TEST_CONNECTION_LIMIT, config.connectionLimit());
		}
	}

	@Nested
	@DisplayName("System properties builder")
	class SystemPropertiesBuilderTest {

		@Test
		@DisplayName("Builder seeds defaults from system properties")
		void systemProperties_builderWorks() {
			// The plain builder seeds its remaining defaults from system properties
			// The actual system property values are environment-dependent
			ServerConfiguration.Builder<?> builder = ServerConfiguration.builder().port(12345);

			assertNotNull(builder);

			// Build and verify it creates a valid configuration
			ServerConfiguration config = builder.build();
			assertNotNull(config);
		}
	}
}