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
 * Copyright (c) 2019 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.db.local;

import is.codion.common.db.database.Database;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.AbstractEntityConnection;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityResultIterator;
import is.codion.framework.domain.Domain;
import is.codion.framework.domain.entity.condition.Condition;

import java.sql.Connection;

import static is.codion.common.utilities.Configuration.booleanValue;
import static is.codion.common.utilities.Configuration.integerValue;

/**
 * EntityConnection implementation based on a local JDBC connection.
 * A factory for {@link LocalEntityConnection} instances.
 * {@snippet class = "is.codion.demos.chinook.javadoc.LocalEntityConnectionSnippets" region = "usage":
 * Domain domain = new ChinookImpl(); // @start region=usage
 * String url = "jdbc:h2:file:/path/to/database";
 * Database database = DatabaseFactory.instance(url).create(url);
 * User user = User.parse("scott:tiger");
 *
 * try (EntityConnection connection = localEntityConnection(database, domain, user)) {
 *   List<Entity> customers = connection.select(Condition.all(Customer.TYPE));
 * } // @end}
 * <p>
 * A thread using a local connection should not be interrupted. An interrupt does not stop a statement. The JDBC driver
 * either carries on, or fails: Oracle's and Derby's close the connection, and on an H2 file database, {@code jdbc:h2:file:},
 * every connection fails until the database is reopened, which {@code jdbc:h2:async:} avoids.
 */
public interface LocalEntityConnection extends EntityConnection {

	/**
	 * Specifies whether method tracing is enabled by default.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 * @see #builder()
	 */
	PropertyValue<Boolean> TRACING = booleanValue("codion.db.tracing.enabled", false);

	/**
	 * Specifies the number of log traces to keep while tracing is enabled.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 50
	 * </ul>
	 */
	PropertyValue<Integer> TRACES = integerValue("codion.db.tracing.retained", 50);

	/**
	 * Specifies the query timeout in seconds
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 120
	 * </ul>
	 */
	PropertyValue<Integer> QUERY_TIMEOUT = integerValue("codion.db.queryTimeout", 120);

	/**
	 * Specifies the buffer size to use when iterating over entities.
	 * <p>
	 * When iterating, entities are fetched in batches of this size to allow for
	 * efficient population of foreign key references. Each batch has its foreign
	 * keys populated before the entities are returned via {@link EntityResultIterator#next()}.
	 * <p>
	 * Note that buffering is only performed when there are foreign keys to populate.
	 * If the select does not include any foreign keys (or all have reference depth 0),
	 * the iterator returns entities directly without buffering, minimizing memory overhead.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 200
	 * </ul>
	 * @see EntityConnection#iterator(Select)
	 * @see EntityConnection#iterator(Condition)
	 * @see #iteratorBufferSize()
	 * @see #iteratorBufferSize(int)
	 */
	PropertyValue<Integer> ITERATOR_BUFFER_SIZE = integerValue("codion.db.iteratorBufferSize", 200);

	/**
	 * Specifies whether optimistic locking should be performed, that is, if entities should
	 * be selected for update and checked for modification before being updated.
	 * An {@link java.time.OffsetDateTime} is compared by its instant, a database keeping the instant alone
	 * returning it in an offset of its own.
	 * This is the connection-level switch; the per-entity default is specified by
	 * {@link is.codion.framework.domain.entity.EntityDefinition#OPTIMISTIC_LOCKING}.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 * @see is.codion.framework.domain.entity.EntityDefinition#OPTIMISTIC_LOCKING
	 */
	PropertyValue<Boolean> OPTIMISTIC_LOCKING = booleanValue("codion.db.optimisticLocking", true);

	/**
	 * Specifies whether the foreign key value graph depth should be limited
	 * by the foreign key reference depth setting instead of being fully populated.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	PropertyValue<Boolean> LIMIT_REFERENCE_DEPTH = booleanValue("codion.db.limitReferenceDepth", true);

	/**
	 * Returns the underlying connection, throwing in case it is closed.
	 * <p>Statements executed on the returned connection are not guarded by this connection's monitor,
	 * so they may interleave with operations performed by other threads, see {@link EntityConnection}.
	 * <p>Work left uncommitted on the returned connection is committed, or rolled back, along with the next
	 * operation performed via this connection outside a transaction, and rolled back when this connection is closed.
	 * @return the underlying connection
	 * @throws DatabaseException in case this connection is closed
	 */
	Connection connection();

	/**
	 * @return the underlying database
	 */
	Database database();

	/**
	 * @return true if optimistic locking is enabled
	 */
	boolean optimisticLocking();

	/**
	 * @param optimisticLocking true if optimistic locking should be enabled
	 */
	void optimisticLocking(boolean optimisticLocking);

	/**
	 * Returns the buffer size used when iterating over entities with foreign keys to populate.
	 * @return the iterator buffer size
	 * @see #ITERATOR_BUFFER_SIZE
	 * @see EntityConnection#iterator(Select)
	 * @see EntityConnection#iterator(Condition)
	 */
	int iteratorBufferSize();

	/**
	 * Sets the buffer size to use when iterating over entities with foreign keys to populate.
	 * @param iteratorBufferSize the buffer size
	 * @throws IllegalArgumentException in case the buffer size is less than one
	 * @see #ITERATOR_BUFFER_SIZE
	 * @see EntityConnection#iterator(Select)
	 * @see EntityConnection#iterator(Condition)
	 */
	void iteratorBufferSize(int iteratorBufferSize);

	/**
	 * @return true if foreign key reference depths are being limited
	 */
	boolean limitReferenceDepth();

	/**
	 * Note that disabling the reference depth limit fetches the full foreign key graph, including foreign keys
	 * specifying a reference depth of 0, which are otherwise never populated automatically.
	 * <p>
	 * Note also that disabling the reference depth limit (or specifying a reference depth of -1) removes the only
	 * bound on foreign key population; a cyclic foreign key reference in the data then causes unbounded
	 * recursion and a {@link StackOverflowError}, since no cycle detection is performed.
	 * @param limitReferenceDepth false to override the reference depth limit specified by conditions or entities
	 * @see Select.Builder#referenceDepth(int)
	 */
	void limitReferenceDepth(boolean limitReferenceDepth);

	/**
	 * @return the default query timeout being used
	 */
	int queryTimeout();

	/**
	 * @param queryTimeout the query timeout in seconds
	 */
	void queryTimeout(int queryTimeout);

	/**
	 * <p>Constructs a new {@link LocalEntityConnection} for the given domain, joined to this connection:
	 * sharing its database, JDBC connection and transaction. For a domain kept apart from the application's,
	 * such as a module's own tables, written in the application's transaction.
	 * <ul>
	 * <li>A transaction started, committed or rolled back on either is the other's too. An operation outside
	 *     a transaction commits, on either, as it does on this connection.
	 * <li>The operations of the two are serialized, as those of a single connection.
	 * <li>A JDBC connection attached to this connection, see {@link ConnectionHolder}, is the joined one's
	 *     too, and is configured by its domain before it uses it, see {@link Domain#configure(Connection)}.
	 *     A joined connection throws {@link UnsupportedOperationException} from the {@link ConnectionHolder} methods.
	 * <li>Closing the joined connection leaves this connection, and any open transaction, as they are.
	 *     Closing this connection closes the joined one as well.
	 * </ul>
	 * <p>The joined connection starts with this connection's settings, its query timeout for example,
	 * and shares its method tracer. It has its own query cache, see {@link #cacheQueries()}.
	 * <p>A connection joined to a self-managing one, see {@link #builder()}, is joined to the JDBC connection
	 * that one holds at the time. Should it re-establish its connection, the statements of the joined one fail
	 * as on a closed connection, as does starting a transaction or using a savepoint through it, while a transaction
	 * the self-managing one is in can still be committed or rolled back through it. A connection joined to a joined
	 * one is joined to the same connection.
	 * @param domain the domain model
	 * @return a new {@link LocalEntityConnection}, joined to this one
	 * @throws IllegalStateException in case this is a self-managing connection which has been closed
	 */
	LocalEntityConnection join(Domain domain);

	/**
	 * <p>Instantiates a builder for a self-managing {@link LocalEntityConnection}, one which connects on
	 * demand and reconnects when the underlying connection has gone bad, serving for the lifetime of a client.
	 * <p>Contrast with {@link #localEntityConnection(Database, Domain, Connection)}, which wraps a connection
	 * supplied by the caller, for scoped use such as a pooled connection on a server.
	 * @return a new builder
	 * @see AbstractEntityConnection
	 */
	static Builder builder() {
		return new DefaultLocalEntityConnectionBuilder();
	}

	/**
	 * Builds a self-managing {@link LocalEntityConnection}.
	 * @see LocalEntityConnection#builder()
	 */
	interface Builder extends EntityConnection.Builder<LocalEntityConnection, Builder> {

		/**
		 * @param database the database instance to use
		 * @return this builder instance
		 */
		Builder database(Database database);

		/**
		 * @param queryTimeout the default query timeout in seconds
		 * @return this builder instance
		 */
		Builder queryTimeout(int queryTimeout);
	}

	/**
	 * Constructs a new {@link LocalEntityConnection} instance
	 * @param database the Database instance
	 * @param domain the domain model
	 * @param user the user used for connecting to the database
	 * @return a new {@link LocalEntityConnection} instance
	 * @throws DatabaseException in case there is a problem connecting to the database
	 * @throws is.codion.common.db.exception.AuthenticationException in case of an authentication error
	 */
	static LocalEntityConnection localEntityConnection(Database database, Domain domain, User user) {
		return new DefaultLocalEntityConnection(database, domain, user);
	}

	/**
	 * Constructs a new {@link LocalEntityConnection} instance.
	 * Note that auto-commit is disabled on the given connection.
	 * <p>Closing the returned connection closes the given one, rolling back first only where the returned connection
	 * may itself hold uncommitted work. Work done directly on the given connection is the caller's to commit or roll
	 * back before that: left uncommitted, what becomes of it when closing is up to the driver, Oracle's committing it,
	 * Db2's and Derby's refusing to close. Not so for a connection handed out by {@link #connection()}, which the
	 * returned connection then knows may hold such work, and rolls back.
	 * @param database the Database instance
	 * @param domain the domain model
	 * @param connection the connection object to base the entity connection on, it is assumed to be in a valid state
	 * @return a new {@link LocalEntityConnection} instance, wrapping the given connection
	 * @throws DatabaseException in case there is a problem with the supplied connection
	 */
	static LocalEntityConnection localEntityConnection(Database database, Domain domain, Connection connection) {
		return new DefaultLocalEntityConnection(database, domain, connection);
	}

	/**
	 * Runs the database configuration for the given domain on the given database.
	 * Prevents multiple runs for the same domain/database combination.
	 * @param database the database to configure
	 * @param domain the domain doing the configuring
	 * @return the Database instance
	 * @throws DatabaseException in case of an exception
	 */
	static Database configureDatabase(Database database, Domain domain) {
		return DefaultLocalEntityConnection.configureDatabase(database, domain);
	}
}
