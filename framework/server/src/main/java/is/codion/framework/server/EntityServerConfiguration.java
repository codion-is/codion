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
package is.codion.framework.server;


import is.codion.common.db.database.Database;
import is.codion.common.db.pool.ConnectionPoolFactory;
import is.codion.common.rmi.server.ServerConfiguration;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.common.utilities.user.User;

import java.util.Collection;
import java.util.Map;

import static is.codion.common.utilities.Configuration.*;

/**
 * Configuration values for a {@link EntityServer}.
 * @see #builder()
 */
public interface EntityServerConfiguration extends ServerConfiguration {

	/**
	 * Specifies maximum number of concurrent connections the server accepts
	 * -1 indicates no limit and 0 indicates a closed server.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: -1
	 * </ul>
	 */
	PropertyValue<Integer> CONNECTION_LIMIT = integerValue("codion.server.connection.limit", -1);

	/**
	 * Specifies the class name of the connection pool factory to use.
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: none
	 * </ul>
	 * @see ConnectionPoolFactory
	 */
	PropertyValue<String> CONNECTION_POOL_FACTORY = stringValue("codion.server.pool.factory");

	/**
	 * Specifies the default client connection timeout (ms) in a comma separated list.
	 * <ul>
	 * <li>Example: is.codion.demos.employees.client.ui.EmployeesAppPanel:60000,is.codion.demos.chinook.ui.ChinookAppPanel:120000
	 * <li>Value type: String
	 * <li>Default value: none
	 * </ul>
	 */
	PropertyValue<String> CLIENT_CONNECTION_TIMEOUT = stringValue("codion.server.connection.clientTimeouts");

	/**
	 * The initial connection method tracing status on the server, either true (on) or false (off)
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 */
	PropertyValue<Boolean> METHOD_TRACING = booleanValue("codion.server.methodTracing", false);

	/**
	 * Specifies whether the server should register its metrics as JMX MBeans on the platform MBean server,
	 * making them available to standard tooling (Prometheus/Grafana via the JMX exporter, JConsole, VisualVM).
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 * @see EntityServerMetricsMXBean
	 * @see ConnectionPoolMetricsMXBean
	 */
	PropertyValue<Boolean> JMX = booleanValue("codion.server.jmx", false);

	/**
	 * Specifies a comma separated list of username:password combinations for which to create connection pools on startup
	 * Example: scott:tiger,john:foo,paul:bar
	 */
	PropertyValue<String> CONNECTION_POOL_USERS = stringValue("codion.server.pool.users");

	/**
	 * Specifies a comma separated list of domain model class names, these classes must be
	 * available on the server classpath
	 */
	PropertyValue<String> DOMAIN_CLASSES = stringValue("codion.server.domain.classes");

	/**
	 * @return the Database implementation
	 */
	Database database();

	/**
	 * @return the admin user
	 */
	User adminUser();

	/**
	 * @return true if method tracing should be enabled on startup
	 */
	boolean methodTracing();

	/**
	 * @return the idle connection timeout in milliseconds
	 */
	int idleConnectionTimeout();

	/**
	 * @return the connection pool factory classname
	 */
	String connectionPoolFactory();

	/**
	 * @return the domain model classes to load on startup
	 */
	Collection<String> domainClasses();

	/**
	 * @return the users for which to initialize connection pools on startup
	 */
	Collection<User> connectionPoolUsers();

	/**
	 * @return client type specific idle connection timeouts in milliseconds, mapped to clientType
	 */
	Map<String, Integer> clientTypeIdleConnectionTimeouts();

	/**
	 * A Builder for EntityServerConfiguration
	 */
	interface Builder extends ServerConfiguration.Builder<EntityServerConfiguration.Builder> {

		/**
		 * The first step in building a {@link EntityServerConfiguration}
		 */
		interface DatabaseStep {

			/**
			 * @param database the Database implementation
			 * @return a new {@link Builder} instance
			 */
			Builder database(Database database);
		}

		/**
		 * @param adminUser the admin user
		 * @return this builder instance
		 */
		Builder adminUser(User adminUser);

		/**
		 * @param methodTracing if true then method tracing is enabled on startup
		 * @return this builder instance
		 */
		Builder methodTracing(boolean methodTracing);

		/**
		 * @param idleConnectionTimeout the idle client connection timeout
		 * @return this builder instance
		 */
		Builder idleConnectionTimeout(int idleConnectionTimeout);

		/**
		 * @param connectionPoolFactory the connection pool factory classname
		 * @return this builder instance
		 */
		Builder connectionPoolFactory(String connectionPoolFactory);

		/**
		 * Sets the domain model classes, replacing those configured via {@link #DOMAIN_CLASSES} or set before.
		 * @param domainClasses the domain model classes to load on startup
		 * @return this builder instance
		 * @see #domainClass(String)
		 */
		Builder domainClasses(Collection<String> domainClasses);

		/**
		 * Adds a domain model class, to those configured via {@link #DOMAIN_CLASSES} or set before.
		 * @param domainClass a domain model class to load on startup
		 * @return this builder instance
		 * @see #domainClasses(Collection)
		 */
		Builder domainClass(String domainClass);

		/**
		 * Sets the connection pool users, replacing those configured via {@link #CONNECTION_POOL_USERS} or set before.
		 * @param connectionPoolUsers the users for which to initialize connection pools on startup
		 * @return this builder instance
		 * @see #connectionPoolUser(User)
		 */
		Builder connectionPoolUsers(Collection<User> connectionPoolUsers);

		/**
		 * Adds a connection pool user, to those configured via {@link #CONNECTION_POOL_USERS} or set before.
		 * @param connectionPoolUser a user for which to initialize a connection pool on startup
		 * @return this builder instance
		 * @see #connectionPoolUsers(Collection)
		 */
		Builder connectionPoolUser(User connectionPoolUser);

		/**
		 * Sets the client type specific idle connection timeouts, replacing those configured via
		 * {@link #CLIENT_CONNECTION_TIMEOUT} or set before.
		 * @param clientTypeIdleConnectionTimeouts client type specific idle connection timeouts, mapped to clientType
		 * @return this builder instance
		 * @see #clientTypeIdleConnectionTimeout(String, int)
		 */
		Builder clientTypeIdleConnectionTimeouts(Map<String, Integer> clientTypeIdleConnectionTimeouts);

		/**
		 * Sets the idle connection timeout for the given client type, replacing any configured for it via
		 * {@link #CLIENT_CONNECTION_TIMEOUT} or set before, leaving the other client types as they are.
		 * @param clientType the client type
		 * @param idleConnectionTimeout the idle connection timeout for the client type
		 * @return this builder instance
		 * @see #clientTypeIdleConnectionTimeouts(Map)
		 */
		Builder clientTypeIdleConnectionTimeout(String clientType, int idleConnectionTimeout);

		/**
		 * @return a new EntityServerConfiguration instance based on this builder
		 */
		EntityServerConfiguration build();
	}

	/**
	 * @return a {@link Builder.DatabaseStep}
	 */
	static Builder.DatabaseStep builder() {
		return DefaultEntityServerConfiguration.DefaultBuilder.DATABASE;
	}
}
