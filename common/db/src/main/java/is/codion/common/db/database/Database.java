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
 * Copyright (c) 2009 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.db.database;

import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.Operation;
import is.codion.common.db.pool.ConnectionPoolFactory;
import is.codion.common.db.pool.ConnectionPoolWrapper;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.common.utilities.user.User;

import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collection;

import static is.codion.common.utilities.Configuration.*;

/**
 * Defines DBMS specific functionality as well as basic database configuration settings.
 * <p>Note that the {@link PropertyValue} configuration settings declared here are read once, when the
 * {@link Database} implementation is loaded or constructed; changing them afterwards has no effect.
 * <p>Connection pool management ({@link #createConnectionPool}, {@link #closeConnectionPool},
 * {@link #closeConnectionPools}) is expected to be performed at application startup from a single thread
 * and is not synchronized.
 * @see Database#instance()
 * @see DatabaseFactory#instance()
 * @see DatabaseFactory#instance(String)
 * @see DatabaseFactory#create(String)
 */
public interface Database extends ConnectionFactory {

	/**
	 * Specifies the jdbc url of the database.
	 */
	PropertyValue<String> URL = stringValue("codion.db.url");

	/**
	 * Specifies whether {@link #instance()} should create a new instance each time the database URL has changed.
	 * This is convenient when running tests using in-memory databases.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 * @see #URL
	 */
	PropertyValue<Boolean> URL_SCOPED_INSTANCE = booleanValue("codion.db.urlScopedInstance", false);

	/**
	 * A comma separated list of paths to scripts initializing the database, run by an embedded database's dialect,
	 * H2's and SQLite's, when an instance is created for it, see {@code H2DatabaseFactory} and {@code SQLiteDatabaseFactory},
	 * and ignored by the others. A script's path is
	 * a file's, or a {@code classpath:} resource's. Each script runs once in the database's life:
	 * <ul>
	 *   <li>a new database runs them all, in the order listed;
	 *   <li>an existing database runs those it has not yet run, in the order listed, so a script added to the list
	 *   brings it up to date;
	 *   <li>each script run is recorded by the database, by its path as listed, with a SHA-256 checksum of its content,
	 *   line endings aside;
	 *   <li>a script moved, listed by another path, with the content of one recorded but no longer listed, does not run
	 *   again, its record taking the new path.
	 * </ul>
	 * The database is refused with a {@link is.codion.common.db.exception.DatabaseException}, and left as it was, where a
	 * script has changed since it ran, where a script has run but is no longer listed, or where a script not yet run is
	 * listed before one that has. A script that fails is not recorded, and runs again the next time.
	 * <p>
	 * An existing database without the record, created before the scripts were recorded, or with none listed, ran none
	 * since its creation, so the first time it records every script listed as run, running none, and only scripts added to
	 * the list later run. It is taken to hold what the list says, so:
	 * <ul>
	 *   <li>a script added in the same release as the upgrade to recorded scripts, or as the first scripts listed, is
	 *   recorded without having run: add it in a later release;
	 *   <li>a database restored from a copy taken before the upgrade, into a release whose list has grown since, records
	 *   the scripts added since without having run them: restore such a copy only into a release listing the same scripts.
	 * </ul>
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: null
	 * </ul>
	 */
	PropertyValue<String> INIT_SCRIPTS = stringValue("codion.db.initScripts");

	/**
	 * Specifies the timeout (in seconds) to use when checking if database connections are valid.
	 * This determines how long to wait for a connection validity check before considering it failed.
	 * Lower values detect failed connections faster but may timeout prematurely on slow networks.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 2 seconds
	 * <li>Property name: codion.db.validityCheckTimeout
	 * </ul>
	 */
	PropertyValue<Integer> CONNECTION_VALIDITY_CHECK_TIMEOUT = integerValue("codion.db.validityCheckTimeout", 2);

	/**
	 * Specifies the default login timeout (in seconds).
	 * <p>Applied JVM-wide via {@link java.sql.DriverManager#setLoginTimeout(int)} when the {@link Database}
	 * implementation is loaded, affecting all JDBC usage in the process, not only Codion's.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 2
	 * </ul>
	 */
	PropertyValue<Integer> LOGIN_TIMEOUT = integerValue("codion.db.loginTimeout", 2);

	/**
	 * Specifies the transaction isolation to set for created connections
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: null
	 * </ul>
	 * @see java.sql.Connection#setTransactionIsolation(int)
	 */
	PropertyValue<Integer> TRANSACTION_ISOLATION = integerValue("codion.db.transactionIsolation");

	/**
	 * Specifies whether values are read without {@link java.sql.ResultSet#getObject(int, Class)}, for platforms whose
	 * {@code java.sql.ResultSet} predates JDBC 4.2 — notably Android, whose {@code ResultSet} does not declare it.
	 * Temporal columns are then read using the pre-JDBC-4.2 {@code java.sql} accessors
	 * ({@link java.sql.ResultSet#getTimestamp(int)} etc.), and values read as objects, see {@link #getter(Class)}, using
	 * {@link java.sql.ResultSet#getObject(int)}. Leaves every other column type unchanged.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 */
	PropertyValue<Boolean> LEGACY_JDBC = booleanValue("codion.db.legacyJdbc", false);

	/**
	 * Specifies whether connections are stamped with the identity of the client using them, see
	 * {@link #clientInfo(Connection, ClientInfo)}. What that costs depends on the database: nothing where
	 * the dialect does not implement it, nothing on Db2 and Oracle, whose drivers send the values along with
	 * the next statement, and one round trip per connection check out on PostgreSQL, whose driver issues a
	 * {@code SET application_name} of its own. Disable it to opt out entirely, whether for the cost or in
	 * favour of an application specific scheme.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	PropertyValue<Boolean> CLIENT_INFO = booleanValue("codion.db.clientInfo", true);

	/**
	 * The key used to specify the username in connection properties
	 */
	String USER = "user";

	/**
	 * The key used to specify the password in connection properties
	 */
	String PASSWORD = "password";

	/**
	 * @return a name identifying this database
	 */
	String name();

	/**
	 * Returns the {@link GetValue} for reading a value of the given {@link java.sql.Types SQL type} from a {@link java.sql.ResultSet}.
	 * @param sqlType the {@link java.sql.Types SQL type}
	 * @return the {@link GetValue} for the given SQL type
	 * @throws IllegalArgumentException in case no getter is available for the given type
	 * @see #LEGACY_JDBC
	 */
	GetValue<?> getter(int sqlType);

	/**
	 * Returns the {@link GetValue} for reading a value of the given class as an object from a {@link java.sql.ResultSet},
	 * via {@link java.sql.ResultSet#getObject(int, Class)}, the driver converting the value to the class, or with
	 * {@link #LEGACY_JDBC} via {@link java.sql.ResultSet#getObject(int)}, the value as the driver maps it, cast to the
	 * class.
	 * @param type the value class
	 * @param <T> the value type
	 * @return the {@link GetValue} for the given class
	 * @see #LEGACY_JDBC
	 */
	<T> GetValue<T> getter(Class<T> type);

	/**
	 * Returns the {@link SetValue} for setting a value of the given {@link java.sql.Types SQL type} on a {@link java.sql.PreparedStatement}.
	 * @param sqlType the {@link java.sql.Types SQL type}
	 * @return the {@link SetValue} for the given SQL type
	 * @throws IllegalArgumentException in case no setter is available for the given type
	 */
	SetValue<?> setter(int sqlType);

	/**
	 * Returns a query string for retrieving the last automatically generated id from the given id source
	 * @param idSource the source for the id, for example a sequence name or in the case of Derby, the name of the table auto generating the value
	 * @return a query string for retrieving the last auto-increment value from idSource
	 * @throws UnsupportedOperationException in case the underlying database provides no reliable way of querying for the value,
	 * the value then being available via {@link java.sql.Statement#getGeneratedKeys()}
	 * @throws NullPointerException in case {@code idSource} is null
	 */
	String autoIncrementQuery(String idSource);

	/**
	 * Returns a query string for selecting the next value from the given sequence.
	 * @param sequenceName the name of the sequence
	 * @return a query for selecting the next value from the given sequence
	 * @throws UnsupportedOperationException in case the underlying database does not support sequences
	 * @throws NullPointerException in case {@code sequenceName} is null
	 */
	String sequenceQuery(String sequenceName);

	/**
	 * Returns a select for update clause, an empty string if not supported.
	 * @param lock how a row locked by another transaction is treated
	 * @return a select for update clause
	 * @see #selectForUpdateTableHint(Lock)
	 */
	String selectForUpdateClause(Lock lock);

	/**
	 * Returns a table hint for locking the selected rows, appended to the table name in the from clause of a select for update query,
	 * for databases which lock rows via a table hint instead of a select for update clause, an empty string if not applicable.
	 * Note that the hint is not applied when selecting from a custom from clause, there being no single table to apply it to.
	 * @param lock how a row locked by another transaction is treated
	 * @return a select for update table hint
	 * @see #selectForUpdateClause(Lock)
	 */
	String selectForUpdateTableHint(Lock lock);

	/**
	 * Returns a limit/offset clause variation for this database, based on the given limit and offset values.
	 * If both are null an empty string is returned.
	 * @param limit the limit
	 * @param offset the offset
	 * @param ordered true if the query the clause is being appended to has an order by clause,
	 * some databases requiring one in order to limit the result
	 * @return a limit/offset clause
	 */
	String limitOffsetClause(@Nullable Integer limit, @Nullable Integer offset, boolean ordered);

	/**
	 * Returns true if a subquery in an order by clause can refer to the row being ordered. A database where it can not
	 * orders by the name of the column, which must then be selected.
	 * @return true if this database can order by a subquery referring to the row
	 */
	boolean ordersBySubquery();

	/**
	 * Returns the clause following an expression in an order by clause, and its direction, for ordering nulls first or last,
	 * {@code NULLS FIRST} or {@code NULLS LAST}, an empty string if that is where this database orders them without one.
	 * @param ascending true if the order is ascending, false for descending
	 * @param nullsFirst true for ordering nulls first, false for last
	 * @return the clause, null if this database has none, the nulls then having to be ordered by an expression of their own
	 */
	@Nullable String nullOrderClause(boolean ascending, boolean nullsFirst);

	/**
	 * Returns the clause following the table name in an insert without values, each column getting its default,
	 * {@code (id) VALUES(DEFAULT)} or {@code DEFAULT VALUES}.
	 * @param columnName the name of a column with a default or an identity, for a database requiring one
	 * @return the clause for inserting a row without values
	 */
	String defaultValuesClause(String columnName);

	/**
	 * Returns true if this database releases savepoints, {@link Connection#releaseSavepoint(java.sql.Savepoint)}.
	 * A database which does not keeps a savepoint until its transaction ends.
	 * @return true if this database releases savepoints
	 */
	boolean releasesSavepoints();

	/**
	 * Returns true if a quoted column name must keep its quotes when asking an insert for the value generated for the
	 * column, {@link Connection#prepareStatement(String, String[])}. Most drivers take the name as it is stored,
	 * quoting it themselves, or comparing it with those of the table's columns, and do not find it with quotes.
	 * @return true if the driver takes the name of a generated column as SQL, a quoted one with its quotes
	 */
	boolean quotedGeneratedKeys();

	/**
	 * Returns the maximum number of parameters to use in a prepared statement on this database, {@link Integer#MAX_VALUE}
	 * indicating no maximum. An operation on more keys than a statement then takes is divided between statements.
	 * Note that this is not necessarily the number the database accepts, which may be more than it handles well.
	 * @return the maximum number of parameters to use in a prepared statement on this database
	 * @see #maximumCompositeKeys()
	 */
	int maximumParameters();

	/**
	 * Returns the maximum number of composite keys, keys of more than one column, to use in a statement on this database,
	 * {@link Integer#MAX_VALUE} indicating no maximum beyond the one {@link #maximumParameters()} amounts to.
	 * A condition on such keys is one branch for each key, where keys of a single column are a list of values, and a
	 * database may handle far fewer branches well than it does parameters.
	 * @return the maximum number of composite keys to use in a statement on this database
	 * @see #maximumParameters()
	 */
	int maximumCompositeKeys();

	/**
	 * Wraps the given SQLException in a relevant {@link DatabaseException}, with a user-friendly
	 * message in case the error is recognized, otherwise the message from {@code exception}.
	 * @param exception the SQL exception
	 * @param operation the current operation
	 * @return a {@link DatabaseException}
	 * @throws NullPointerException in case {@code exception} or {@code operation} is null
	 * @see is.codion.common.db.exception.AuthenticationException
	 * @see is.codion.common.db.exception.UniqueConstraintException
	 * @see is.codion.common.db.exception.ReferentialIntegrityException
	 * @see is.codion.common.db.exception.QueryTimeoutException
	 */
	DatabaseException exception(SQLException exception, Operation operation);

	/**
	 * <p>Stamps the given connection with the identity of the client about to use it, so that the database
	 * can attribute the work to the end user rather than to the database user, which with a shared user is
	 * the same one for everybody. What that means is dialect specific - a client identifier, an application
	 * name, or nothing at all where the database has nowhere to put it, which is the default.
	 * <p>Called for every connection before a client uses it, which with a connection pool means on every
	 * check out, so implementations should be as cheap as the driver allows. Implementations must not throw:
	 * a connection which could not be stamped is still a perfectly good connection.
	 * <p>Public rather than internal, being the dialect portable way to do this, for callers configuring a
	 * connection themselves.
	 * <p>There is deliberately no counterpart clearing this again. A stamp is a label, not privilege, and
	 * the next client to borrow the connection overwrites it, so clearing would buy nothing but an idle
	 * pooled connection which claims no one - at the price of a second round trip per connection check out
	 * on the drivers where this costs one at all.
	 * @param connection the connection to stamp
	 * @param clientInfo identifies the client the connection is being used on behalf of
	 * @see #CLIENT_INFO
	 */
	default void clientInfo(Connection connection, ClientInfo clientInfo) {}

	/**
	 * Starts a transaction on a connection, its auto-commit disabled, called by a connection before a transaction is
	 * started on it and before a write outside of one. The default implementation does nothing, a transaction being open
	 * whenever auto-commit is disabled.
	 * @param connection the connection, its auto-commit disabled
	 * @throws DatabaseException in case the transaction can not be started, another
	 * writer not finishing in time, for example
	 */
	default void startTransaction(Connection connection) {}

	/**
	 * Returns true if the given exception, thrown by a statement in a transaction, has ended the transaction, the database
	 * having rolled it back, the next statement beginning another without a sign of it. Not called for a deadlock, which
	 * is taken to have done so on every database.
	 * @param connection the connection
	 * @param exception the exception
	 * @return true if the transaction has ended
	 */
	boolean transactionEnded(Connection connection, SQLException exception);

	/**
	 * @return the {@link QueryCounter} for collecting query statistics
	 */
	QueryCounter queryCounter();

	/**
	 * Returns the statistics collected via {@link #queryCounter()}, counted from this database's creation.
	 * @return the collected statistics
	 * @see Statistics
	 */
	Statistics statistics();

	/**
	 * Creates a connection pool for the given user in this database.
	 * The pool is keyed on the username, case-insensitively.
	 * @param connectionPoolFactory the ConnectionPoolFactory implementation to use
	 * @param poolUser the user for which to create a connection pool
	 * @return a new {@link ConnectionPoolWrapper}
	 * @throws DatabaseException in case of a database exception
	 * @throws IllegalStateException in case a connection pool already exists for the given user
	 */
	ConnectionPoolWrapper createConnectionPool(ConnectionPoolFactory connectionPoolFactory, User poolUser);

	/**
	 * The username is case-insensitive.
	 * @param username the username
	 * @return true if a connection pool exists for the given username
	 */
	boolean containsConnectionPool(String username);

	/**
	 * The username is case-insensitive.
	 * @param username the username
	 * @return the connection pool for the given user
	 * @throws IllegalArgumentException in case no connection pool exists for the given user
	 */
	ConnectionPoolWrapper connectionPool(String username);

	/**
	 * Note that the returned usernames are lower case.
	 * @return the usernames of all available connection pools
	 */
	Collection<String> connectionPoolUsernames();

	/**
	 * Closes and removes the pool associated with the given user.
	 * The username is case-insensitive.
	 * @param username the username of the pool that should be removed
	 */
	void closeConnectionPool(String username);

	/**
	 * Closes and removes all available connection pools
	 */
	void closeConnectionPools();

	/**
	 * Sets the {@link ConnectionProvider} instance to use when creating connections.
	 * @param connectionProvider the connection provider
	 */
	void connectionProvider(ConnectionProvider connectionProvider);

	/**
	 * Closes this database, releasing any local resources, like connection pools or in memory storage.
	 * @see #closeConnectionPools()
	 */
	void close();

	/**
	 * Returns a {@link Database} instance based on the currently configured JDBC URL ({@link Database#URL}).
	 * Subsequent changes to {@link Database#URL} will cause an exception to be thrown
	 * unless {@link #URL_SCOPED_INSTANCE} is enabled, then a new instance is created and returned.
	 * The URL is compared with the one the instance was created from, not its {@link #url()}, which the
	 * database implementation may have added parameters to.
	 * @return a Database instance based on the current jdbc url
	 * @throws IllegalStateException in case an unsupported database type is specified
	 * @throws RuntimeException in case of an exception occurring while instantiating the database implementation
	 * @throws DatabaseException in case {@link Database#URL} has changed and {@link #URL_SCOPED_INSTANCE} is not enabled
	 * @see Database#URL
	 */
	static Database instance() {
		return AbstractDatabase.instance();
	}

	/**
	 * How a select for update treats a row locked by another transaction.
	 */
	enum Lock {

		/**
		 * Waits until the lock is released, or until the wait is ended by the database's own lock timeout, where it has one,
		 * or by the query timeout, where the database honours it during a lock wait.
		 */
		WAIT,

		/**
		 * Fails at once, where the database supports it, waiting otherwise.
		 */
		NOWAIT
	}

	/**
	 * Counts queries for statistics.
	 */
	interface QueryCounter {

		/**
		 * Count one select query
		 */
		void select();

		/**
		 * Count one insert query
		 */
		void insert();

		/**
		 * Count one update query
		 */
		void update();

		/**
		 * Count one delete query
		 */
		void delete();
	}

	/**
	 * Basic database usage statistics.
	 * <p>The counts only grow, from the database's creation, and reading them changes nothing, so each reader
	 * derives the rates over its own interval from two of its own readings: the difference in a count over the
	 * seconds between their {@link #timestamp()}s.
	 */
	interface Statistics {

		/**
		 * @return the number of queries, the selects, inserts, updates and deletes together
		 */
		long queries();

		/**
		 * @return the number of select queries
		 */
		long selects();

		/**
		 * @return the number of insert queries
		 */
		long inserts();

		/**
		 * @return the number of update queries
		 */
		long updates();

		/**
		 * @return the number of delete queries
		 */
		long deletes();

		/**
		 * @return the timestamp of these statistics
		 */
		long timestamp();
	}
}
