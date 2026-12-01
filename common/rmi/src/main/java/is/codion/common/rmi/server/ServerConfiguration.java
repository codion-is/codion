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
 * Copyright (c) 2020 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.rmi.server;

import is.codion.common.utilities.property.PropertyValue;

import org.jspecify.annotations.Nullable;

import java.rmi.registry.Registry;
import java.rmi.server.RMIClientSocketFactory;
import java.rmi.server.RMIServerSocketFactory;
import java.util.Collection;
import java.util.Optional;
import java.util.function.Supplier;

import static is.codion.common.utilities.Configuration.*;

/**
 * Configuration values for a {@link Server}.
 * @see #builder()
 */
public interface ServerConfiguration {

	/**
	 * The default idle connection timeout in milliseconds.
	 */
	int DEFAULT_IDLE_CONNECTION_TIMEOUT = 120_000;

	/**
	 * The default connection maintenance interval in milliseconds.
	 */
	int DEFAULT_CONNECTION_MAINTENANCE_INTERVAL = 30_000;

	/**
	 * The system property key for specifying a ssl keystore
	 */
	String JAVAX_NET_KEYSTORE = "javax.net.ssl.keyStore";

	/**
	 * The system property key for specifying a ssl keystore password
	 */
	String JAVAX_NET_KEYSTORE_PASSWORD = "javax.net.ssl.keyStorePassword";

	/**
	 * Localhost
	 */
	String LOCALHOST = "localhost";

	/**
	 * Specifies the rmi server hostname<br>
	 * Note that this is the standard Java property 'java.rmi.server.hostname'
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: localhost
	 * </ul>
	 */
	PropertyValue<String> RMI_SERVER_HOSTNAME = stringValue("java.rmi.server.hostname", LOCALHOST);

	/**
	 * Specifies the prefix used when exporting/looking up the Codion server
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: Codion Server
	 * </ul>
	 */
	PropertyValue<String> SERVER_NAME_PREFIX = stringValue("codion.server.namePrefix", "Codion Server");

	/**
	 * The port on which the server is made available to clients.<br>
	 * If specified on the client side, the client will only connect to a server running on this port,
	 * use -1 or no value if the client should connect to any available server
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: -1
	 * </ul>
	 */
	PropertyValue<Integer> SERVER_PORT = integerValue("codion.server.port", -1);

	/**
	 * The port on which to locate the server registry
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: {@link Registry#REGISTRY_PORT} (1099)
	 * </ul>
	 */
	PropertyValue<Integer> REGISTRY_PORT = integerValue("codion.server.registryPort", Registry.REGISTRY_PORT);

	/**
	 * Specifies whether the server participates in RMI at all — whether it exports itself for remote data
	 * connections, exports each client connection, and binds itself into an RMI registry.
	 * <p>When false the server serves only via its auxiliary servers (typically HTTP), no RMI data connection is
	 * exported and a remote {@code connect()} is refused; the RMI admin interface stays available independently
	 * (see {@link #ADMIN_PORT}), so the server can still be introspected with the {@code EntityServerMonitor}.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	PropertyValue<Boolean> RMI = booleanValue("codion.server.rmi", true);

	/**
	 * The rmi ssl keystore to use, on the classpath, read when the server starts, with the password
	 * specified by {@link #KEYSTORE_PASSWORD}, not to be combined with {@link #KEYSTORE}
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: null
	 * </ul>
	 */
	PropertyValue<String> CLASSPATH_KEYSTORE = stringValue("codion.server.classpathKeyStore");

	/**
	 * The rmi ssl keystore to use, in the filesystem, read when the server starts<br>
	 * Note that this is the standard Java property 'javax.net.ssl.keyStore'
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: null
	 * </ul>
	 * @see #CLASSPATH_KEYSTORE
	 */
	PropertyValue<String> KEYSTORE = stringValue(JAVAX_NET_KEYSTORE);

	/**
	 * The rmi ssl keystore password to use
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: null
	 * </ul>
	 */
	PropertyValue<String> KEYSTORE_PASSWORD = stringValue(JAVAX_NET_KEYSTORE_PASSWORD);

	/**
	 * The port on which the server should export the remote admin interface
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 0 (admin not exported)
	 * </ul>
	 */
	PropertyValue<Integer> ADMIN_PORT = integerValue("codion.server.admin.port", 0);

	/**
	 * Specifies a username:password combination representing the server admin user<br>
	 * Example: scott:tiger<br>
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: none
	 * </ul>
	 */
	PropertyValue<String> ADMIN_USER = stringValue("codion.server.admin.user");

	/**
	 * Specifies whether the server should establish connections using a secure sockets layer, true (on) or false (off)
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	PropertyValue<Boolean> SSL_ENABLED = booleanValue("codion.server.connection.sslEnabled", true);

	/**
	 * Specifies the default idle client connection timeout in milliseconds.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 120_000ms (2 minutes)
	 * </ul>
	 */
	PropertyValue<Integer> IDLE_CONNECTION_TIMEOUT = integerValue("codion.server.connection.idleTimeout", DEFAULT_IDLE_CONNECTION_TIMEOUT);

	/**
	 * A comma separated list of auxiliary server factories, providing servers to run alongside this Server<br>
	 * Those must implement {@link AuxiliaryServerFactory}
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: none
	 * </ul>
	 * @see AuxiliaryServer
	 */
	PropertyValue<String> AUXILIARY_SERVER_FACTORIES = stringValue("codion.server.auxiliaryServerFactories");

	/**
	 * A comma separated list of client types exempt from authentication by an {@link Authenticator}.
	 * <p>A server with authenticators refuses a connection passing none of them, one with no shared authenticator
	 * to pass and none for its client type, unless its client type is exempt, the connection then authenticated by
	 * the server itself, an entity server delegating to the database. Note that the client type is the client's own
	 * claim, so a server exempting one is no stricter than that path, whatever its authenticators require.
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: none
	 * </ul>
	 * @see Authenticator#clientType()
	 */
	PropertyValue<String> AUTHENTICATOR_EXEMPTIONS = stringValue("codion.server.authenticatorExemptions");

	/**
	 * Specifies the {@link ObjectInputFilterFactory} class to use
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: none
	 * </ul>
	 * @see ObjectInputFilterFactory
	 */
	PropertyValue<String> OBJECT_INPUT_FILTER_FACTORY = stringValue("codion.server.objectInputFilterFactory");

	/**
	 * Specifies whether an {@link ObjectInputFilterFactory} is required for the server to run.
	 * <p>If this is true and no {@link Builder#objectInputFilterFactory(String)} is specified, an exception is thrown on startup.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 * @see ObjectInputFilterFactory
	 */
	PropertyValue<Boolean> OBJECT_INPUT_FILTER_FACTORY_REQUIRED = booleanValue("codion.server.objectInputFilterFactoryRequired", true);

	/**
	 * Specifies the interval between server connection maintenance runs, in milliseconds
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 30_000ms (30 seconds)
	 * </ul>
	 */
	PropertyValue<Integer> CONNECTION_MAINTENANCE_INTERVAL = integerValue("codion.server.connection.maintenanceInterval", DEFAULT_CONNECTION_MAINTENANCE_INTERVAL);

	/**
	 * Specifies whether the server supplies its system properties via {@link ServerAdmin#systemProperties()}.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 */
	PropertyValue<Boolean> SYSTEM_PROPERTIES = booleanValue("codion.server.systemProperties", false);

	/**
	 * Note that the configured server name supplier is evaluated on each call.
	 * @return the server name
	 * @throws IllegalArgumentException in case the supplied server name is null or empty
	 * @see Builder#serverName(Supplier)
	 */
	String serverName();

	/**
	 * @return true if the server participates in RMI (exports itself and its connections and binds into a registry)
	 * @see #RMI
	 */
	boolean rmi();

	/**
	 * @return the server port
	 */
	int port();

	/**
	 * @return the registry port to use
	 */
	int registryPort();

	/**
	 * @return the port on which to make the server admin interface accessible
	 */
	int adminPort();

	/**
	 * @return the class names of auxiliary server factories, providing the servers to run alongside this server
	 */
	Collection<String> auxiliaryServerFactories();

	/**
	 * @return the class names of {@link Authenticator}s to use
	 */
	Collection<String> authenticators();

	/**
	 * @return the client types exempt from authentication by an {@link Authenticator}
	 * @see #AUTHENTICATOR_EXEMPTIONS
	 */
	Collection<String> authenticatorExemptions();

	/**
	 * @return true if ssl is enabled
	 */
	boolean sslEnabled();

	/**
	 * @return the rmi client socket factory to use, or an empty Optional if none is specified
	 */
	Optional<RMIClientSocketFactory> rmiClientSocketFactory();

	/**
	 * @return the rmi server socket factory to use, or an empty Optional if none is specified
	 */
	Optional<RMIServerSocketFactory> rmiServerSocketFactory();

	/**
	 * @return the object input filter factory class name, or an empty Optional if none is specified
	 */
	Optional<String> objectInputFilterFactory();

	/**
	 * @return true if an {@link ObjectInputFilterFactory} is required for the server to run
	 */
	boolean objectInputFilterFactoryRequired();

	/**
	 * @return the interval between server connection maintenance runs, in milliseconds.
	 */
	int connectionMaintenanceInterval();

	/**
	 * @return the maximum number of concurrent connections, -1 for no limit
	 */
	int connectionLimit();

	/**
	 * @return true if the server should provide its system properties via the admin interface
	 */
	boolean systemProperties();

	/**
	 * A Builder for ServerConfiguration
	 * @param <B> the builder type
	 */
	interface Builder<B extends Builder<B>> {

		/**
		 * @param port the port on which the server is made available to clients
		 * @return this builder instance
		 * @see ServerConfiguration#SERVER_PORT
		 */
		B port(int port);

		/**
		 * @param rmi whether the server participates in RMI; when false it serves only via its auxiliary servers
		 * (typically HTTP), exporting no RMI data connection and refusing a remote {@code connect()}
		 * @return this builder instance
		 * @see ServerConfiguration#RMI
		 */
		B rmi(boolean rmi);

		/**
		 * @param registryPort the port on which to locate the server registry
		 * @return this builder instance
		 * @see ServerConfiguration#REGISTRY_PORT
		 */
		B registryPort(int registryPort);

		/**
		 * @param adminPort the port on which to make the server admin interface accessible
		 * @return this builder instance
		 */
		B adminPort(int adminPort);

		/**
		 * @param serverName the server name supplier, must return a non-empty string
		 * @return this builder instance
		 */
		B serverName(Supplier<String> serverName);

		/**
		 * @param serverName the server name
		 * @return this builder instance
		 * @throws IllegalArgumentException in case serverName is null or empty
		 */
		B serverName(String serverName);

		/**
		 * Sets the auxiliary server factories, replacing those configured via {@link #AUXILIARY_SERVER_FACTORIES}
		 * or set before.
		 * @param auxiliaryServerFactories the class names of auxiliary server factories,
		 * providing the servers to run alongside this server
		 * @return this builder instance
		 * @see #auxiliaryServerFactory(String)
		 */
		B auxiliaryServerFactories(Collection<String> auxiliaryServerFactories);

		/**
		 * Adds an auxiliary server factory, to those configured via {@link #AUXILIARY_SERVER_FACTORIES} or set before.
		 * @param auxiliaryServerFactory the class name of an auxiliary server factory,
		 * providing a server to run alongside this server
		 * @return this builder instance
		 * @see #auxiliaryServerFactories(Collection)
		 */
		B auxiliaryServerFactory(String auxiliaryServerFactory);

		/**
		 * Specifies an {@link Authenticator} class name, instantiated on server start, must have a parameterless constructor
		 * @param authenticatorClass the authenticator class name
		 * @return this builder instance
		 */
		B authenticator(String authenticatorClass);

		/**
		 * Sets the client types exempt from authentication, replacing those configured via
		 * {@link #AUTHENTICATOR_EXEMPTIONS} or set before.
		 * @param clientTypes client types exempt from authentication by an {@link Authenticator}
		 * @return this builder instance
		 * @see #AUTHENTICATOR_EXEMPTIONS
		 * @see #authenticatorExemption(String)
		 */
		B authenticatorExemptions(Collection<String> clientTypes);

		/**
		 * Adds a client type exempt from authentication, to those configured via {@link #AUTHENTICATOR_EXEMPTIONS}
		 * or set before.
		 * @param clientType a client type exempt from authentication by an {@link Authenticator}
		 * @return this builder instance
		 * @see #authenticatorExemptions(Collection)
		 */
		B authenticatorExemption(String clientType);

		/**
		 * When set to true this also sets the rmi client/server socket factories, the client socket factory
		 * creating its sockets, in the JVM of the client, with {@link is.codion.common.rmi.client.Clients#sslContext()},
		 * the server socket factory serving with the keystore specified by {@link #KEYSTORE} or {@link #CLASSPATH_KEYSTORE}
		 * as the configuration is built, read when the server starts.
		 * @param sslEnabled if true then ssl is enabled
		 * @return this builder instance
		 */
		B sslEnabled(boolean sslEnabled);

		/**
		 * @param objectInputFilterFactory the object input filter factory class name
		 * @return this builder instance
		 */
		B objectInputFilterFactory(@Nullable String objectInputFilterFactory);

		/**
		 * Specifies whether an {@link ObjectInputFilterFactory} is required for the server to run.
		 * @param objectInputFilterFactoryRequired true if an {@link ObjectInputFilterFactory} is required for the server to run
		 * @return this builder instance
		 */
		B objectInputFilterFactoryRequired(boolean objectInputFilterFactoryRequired);

		/**
		 * @param connectionMaintenanceInterval the interval between server connection maintenance runs, in milliseconds.
		 * @return this builder instance
		 */
		B connectionMaintenanceInterval(int connectionMaintenanceInterval);

		/**
		 * @param connectionLimit the maximum number of concurrent connections, -1 for no limit
		 * @return this builder instance
		 */
		B connectionLimit(int connectionLimit);

		/**
		 * @param systemProperties specifies whether the server should provide its system properties via the admin interface
		 * @return this builder instance
		 * @see ServerConfiguration#SYSTEM_PROPERTIES
		 * @see ServerAdmin#systemProperties()
		 */
		B systemProperties(boolean systemProperties);

		/**
		 * @return a new ServerConfiguration instance based on this builder
		 */
		ServerConfiguration build();
	}

	/**
	 * @param <B> the builder type
	 * @return a default server configuration builder
	 */
	static <B extends Builder<B>> Builder<B> builder() {
		return (Builder<B>) new DefaultServerConfiguration.DefaultBuilder();
	}
}
