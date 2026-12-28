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
 * Copyright (c) 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.db.local.test;

import is.codion.common.db.database.Database;
import is.codion.common.db.database.DatabaseFactory;
import is.codion.common.db.exception.ErrorType;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.local.LocalEntityConnection;

import org.testcontainers.containers.JdbcDatabaseContainer;
import org.testcontainers.db2.Db2Container;
import org.testcontainers.mariadb.MariaDBContainer;
import org.testcontainers.mssqlserver.MSSQLServerContainer;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.oracle.OracleContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

import static is.codion.common.db.exception.ErrorType.*;
import static is.codion.framework.db.local.test.Difference.*;
import static java.util.Arrays.asList;

/**
 * The databases the tests run on, one for each JVM, the one named by the system property {@code codion.test.database},
 * started, and its script run, when first connected to, or one started already, by another JVM, the one
 * {@link #URL} and {@link #USER} give access to.
 */
enum TestDatabase {

	H2(EnumSet.of(NULL_VALUE, VALUE_TOO_LARGE, PARENT_MISSING, CHILD_EXISTS, CHECK_CONSTRAINT, TABLE_NOT_FOUND),
					UUID_TYPE, OFFSET_KEPT, TIME_FRACTIONS, EXACT_DECIMALS, IDENTITY_GIVEN, SEQUENCES, DEFAULT_KEY_RETURNED, SIZES_ENFORCED, OWN_ROWS_DELETED,
					FOREIGN_KEY_DIRECTION, MISSING_TABLE_REPORTED, USERS, MISSING_PRIVILEGES_REPORTED,
					ROWS_LOCKED, NOWAIT, QUERY_TIMEOUT, LOCK_TIMEOUT) {
		@Override
		Access start() {
			return new Access("jdbc:h2:mem:test", User.user("sa"));
		}

		@Override
		void lockTimeout(Connection connection) throws SQLException {
			execute(connection, "set lock_timeout 1000");
		}
	},

	HSQLDB(EnumSet.of(NULL_VALUE, UNIQUE_CONSTRAINT, PARENT_MISSING, CHILD_EXISTS, CHECK_CONSTRAINT),
					UUID_TYPE, OFFSET_KEPT, TIME_FRACTIONS, EXACT_DECIMALS, IDENTITY_GIVEN, SEQUENCES, AUTO_INCREMENT_QUERY, DEFAULT_KEY_RETURNED, SIZES_ENFORCED, OWN_ROWS_DELETED,
					FOREIGN_KEY_DIRECTION, USERS, TRAILING_SPACES_IGNORED,
					ROWS_LOCKED, QUERY_TIMEOUT) {
		@Override
		Access start() {
			return new Access("jdbc:hsqldb:mem:test", User.user("SA"));
		}
	},

	DERBY(EnumSet.of(NULL_VALUE, UNIQUE_CONSTRAINT, REFERENTIAL_INTEGRITY, CHECK_CONSTRAINT, TABLE_NOT_FOUND),
					EXACT_DECIMALS, IDENTITY_GIVEN, SEQUENCES, AUTO_INCREMENT_QUERY, SIZES_ENFORCED, NULLS_LAST, OWN_ROWS_DELETED, MISSING_TABLE_REPORTED, TRAILING_SPACES_IGNORED,
					QUERY_TIMEOUT, LOCK_TIMEOUT, LOCK_TIMEOUT_ENDS_TRANSACTION) {
		@Override
		Access start() {
			// looked for after waiting this many seconds, 20 by default
			System.setProperty("derby.locks.deadlockTimeout", "1");
			// 60 by default
			System.setProperty("derby.locks.waitTimeout", "3");

			return new Access("jdbc:derby:memory:test;create=true", User.parse("scott:tiger"));
		}

		@Override
		void kill(Connection connection) throws SQLException {
			// refuses to close one in a transaction
			connection.abort(Runnable::run);
		}
	},

	SQLITE(EnumSet.of(NULL_VALUE, CHECK_CONSTRAINT, TABLE_NOT_FOUND),
					UUID_TYPE, TIME_FRACTIONS, IDENTITY_GIVEN, AUTO_INCREMENT_QUERY, OWN_ROWS_DELETED, MISSING_TABLE_REPORTED,
					DATABASE_LOCKED, SHARED) {
		@Override
		Access start() throws IOException {
			// in the build directory, Gradle's temporary one
			return new Access("jdbc:sqlite:" + Files.createTempDirectory("sqlite").resolve("test.db") + "?foreign_keys=true&busy_timeout=500", User.user("sa"));
		}
	},

	POSTGRESQL(EnumSet.of(NULL_VALUE, UNIQUE_CONSTRAINT, PARENT_MISSING, CHILD_EXISTS, CHECK_CONSTRAINT, EXCLUSION_CONSTRAINT, TABLE_NOT_FOUND),
					UUID_TYPE, TIME_FRACTIONS, EXACT_DECIMALS, IDENTITY_GIVEN, SEQUENCES, AUTO_INCREMENT_QUERY, DEFAULT_KEY_RETURNED, SIZES_ENFORCED, NULLS_LAST, OWN_ROWS_DELETED,
					FOREIGN_KEY_DIRECTION, EXCLUSION_CONSTRAINTS, MISSING_TABLE_REPORTED, USERS, MISSING_PRIVILEGES_REPORTED,
					FAILURE_ABORTS_TRANSACTION,
					ROWS_LOCKED, NOWAIT, QUERY_TIMEOUT, LOCK_WAIT_TIMEOUT, LOCK_TIMEOUT, SHARED) {
		@Override
		Access start() {
			PostgreSQLContainer container = new PostgreSQLContainer("postgres:18");
			container.start();

			return new Access(container.getJdbcUrl(), containerUser(container));
		}

		@Override
		void lockTimeout(Connection connection) throws SQLException {
			execute(connection, "set lock_timeout = 1000");
		}

		@Override
		void kill(Connection connection) throws SQLException {
			kill(connection, "select pg_backend_pid()", "select pg_terminate_backend(%s)");
		}
	},

	ORACLE(EnumSet.of(NULL_VALUE, VALUE_TOO_LARGE, UNIQUE_CONSTRAINT, PARENT_MISSING, CHILD_EXISTS, CHECK_CONSTRAINT, TABLE_NOT_FOUND),
					TIME_FRACTIONS, EXACT_DECIMALS, OFFSET_KEPT, IDENTITY_GIVEN, SEQUENCES, AUTO_INCREMENT_QUERY, DEFAULT_KEY_RETURNED, SIZES_ENFORCED, NULLS_LAST, OWN_ROWS_DELETED,
					FOREIGN_KEY_DIRECTION, MISSING_TABLE_REPORTED, USERS, MISSING_PRIVILEGES_REPORTED, ACCOUNTS_LOCKED, PASSWORDS_EXPIRE,
					EMPTY_NULL,
					ROWS_LOCKED, NOWAIT, QUERY_TIMEOUT, SHARED) {
		@Override
		Access start() throws SQLException {
			OracleContainer container = new OracleContainer("gvenzl/oracle-free:23-slim");
			container.start();
			// the user of the tests creates the others and ends sessions
			execute(container, "system", "grant dba to " + container.getUsername());

			return new Access(container.getJdbcUrl(), containerUser(container));
		}

		@Override
		void kill(Connection connection) throws SQLException {
			kill(connection, "select sid || ',' || serial# from v$session where sid = sys_context('userenv', 'sid')",
							"alter system kill session '%s' immediate");
		}
	},

	SQLSERVER(EnumSet.of(NULL_VALUE, VALUE_TOO_LARGE, UNIQUE_CONSTRAINT, PARENT_MISSING, CHILD_EXISTS, CHECK_CONSTRAINT, TABLE_NOT_FOUND),
					UUID_TYPE, TIME_FRACTIONS, EXACT_DECIMALS, OFFSET_KEPT, SEQUENCES, SIZES_ENFORCED, OWN_ROWS_DELETED,
					FOREIGN_KEY_DIRECTION, MISSING_TABLE_REPORTED, USERS, MISSING_PRIVILEGES_REPORTED, ACCOUNTS_LOCKED, PASSWORDS_EXPIRE,
					CASE_IGNORED, TRAILING_SPACES_IGNORED, BRACKETS_SET,
					CONVERSION_ENDS_TRANSACTION,
					ROWS_LOCKED, NOWAIT, QUERY_TIMEOUT, LOCK_WAIT_TIMEOUT, LOCK_TIMEOUT, SHARED) {
		@Override
		Access start() throws SQLException {
			MSSQLServerContainer container = new MSSQLServerContainer("mcr.microsoft.com/mssql/server:2022-latest").acceptLicense();
			container.start();
			execute(container, container.getUsername(), "create database test");

			return new Access(container.getJdbcUrl() + ";databaseName=test", containerUser(container));
		}

		@Override
		void lockTimeout(Connection connection) throws SQLException {
			execute(connection, "set lock_timeout 1000");
		}

		@Override
		void kill(Connection connection) throws SQLException {
			kill(connection, "select @@spid", "kill %s");
		}
	},

	MYSQL(EnumSet.of(NULL_VALUE, VALUE_TOO_LARGE, UNIQUE_CONSTRAINT, PARENT_MISSING, CHILD_EXISTS, CHECK_CONSTRAINT, TABLE_NOT_FOUND),
					OFFSET_SINCE_1970, TIME_FRACTIONS, EXACT_DECIMALS, IDENTITY_GIVEN, AUTO_INCREMENT_QUERY, SIZES_ENFORCED,
					FOREIGN_KEY_DIRECTION, MISSING_TABLE_REPORTED, USERS, MISSING_PRIVILEGES_REPORTED, ACCOUNTS_LOCKED, PASSWORDS_EXPIRE,
					BACKTICKS, SPACE_LOST, CASE_IGNORED,
					ROWS_LOCKED, NOWAIT, QUERY_TIMEOUT, LOCK_WAIT_TIMEOUT, LOCK_TIMEOUT, SHARED) {
		@Override
		Access start() {
			MySQLContainer container = new MySQLContainer("mysql:8.4").withUsername("root");
			container.start();

			return new Access(container.getJdbcUrl(), containerUser(container));
		}

		@Override
		void lockTimeout(Connection connection) throws SQLException {
			execute(connection, "set session innodb_lock_wait_timeout = 1");
		}

		@Override
		void kill(Connection connection) throws SQLException {
			kill(connection, "select connection_id()", "kill %s");
		}
	},

	MARIADB(EnumSet.of(NULL_VALUE, VALUE_TOO_LARGE, UNIQUE_CONSTRAINT, PARENT_MISSING, CHILD_EXISTS, CHECK_CONSTRAINT, TABLE_NOT_FOUND),
					UUID_TYPE, OFFSET_SINCE_1970, TIME_FRACTIONS, EXACT_DECIMALS, IDENTITY_GIVEN, SEQUENCES, AUTO_INCREMENT_QUERY, SIZES_ENFORCED, OWN_ROWS_DELETED,
					FOREIGN_KEY_DIRECTION, MISSING_TABLE_REPORTED, USERS, MISSING_PRIVILEGES_REPORTED, ACCOUNTS_LOCKED, PASSWORDS_EXPIRE,
					BACKTICKS, SPACE_LOST, CASE_IGNORED, TRAILING_SPACES_IGNORED,
					ROWS_LOCKED, NOWAIT, QUERY_TIMEOUT, LOCK_WAIT_TIMEOUT, LOCK_TIMEOUT, SHARED) {
		@Override
		Access start() {
			MariaDBContainer container = new MariaDBContainer("mariadb:11").withUsername("root");
			container.start();

			return new Access(container.getJdbcUrl(), containerUser(container));
		}

		@Override
		void lockTimeout(Connection connection) throws SQLException {
			execute(connection, "set session innodb_lock_wait_timeout = 1");
		}

		@Override
		void kill(Connection connection) throws SQLException {
			kill(connection, "select connection_id()", "kill %s");
		}
	},

	DB2(EnumSet.of(PARENT_MISSING, CHILD_EXISTS, CHECK_CONSTRAINT, TABLE_NOT_FOUND),
					EXACT_DECIMALS, IDENTITY_GIVEN, SEQUENCES, AUTO_INCREMENT_QUERY, DEFAULT_KEY_RETURNED, SIZES_ENFORCED, NULLS_LAST, OWN_ROWS_DELETED,
					FOREIGN_KEY_DIRECTION, MISSING_TABLE_REPORTED, USERS, MISSING_PRIVILEGES_REPORTED,
					TRAILING_SPACES_IGNORED,
					QUERY_TIMEOUT, LOCK_TIMEOUT, LOCK_TIMEOUT_ENDS_TRANSACTION, SHARED) {
		@Override
		Access start() throws IOException {
			Db2Container container = new Db2Container("icr.io/db2_community/db2:latest").acceptLicense();
			container.start();
			try {
				// its users are those of the operating system
				container.execInContainer("bash", "-c", "useradd reader && echo reader:Codion_12345 | chpasswd");
				// kept active, where connecting to it otherwise takes a second when no one else is connected
				container.execInContainer("su", "-", container.getUsername(), "-c", "db2 activate database " + container.getDatabaseName());
			}
			catch (InterruptedException e) {
				throw new IllegalStateException(e);
			}

			return new Access(container.getJdbcUrl(), containerUser(container));
		}

		@Override
		void lockTimeout(Connection connection) throws SQLException {
			execute(connection, "set current lock timeout 1");
		}

		@Override
		void kill(Connection connection) throws SQLException {
			kill(connection, "values mon_get_application_handle()", "call sysproc.admin_cmd('force application (%s)')");
		}
	};

	static final String NAME = "codion.test.database";
	static final String URL = "codion.test.database.url";
	static final String USER = "codion.test.database.user";

	/**
	 * The database the tests are running on
	 */
	static final TestDatabase DATABASE = valueOf(System.getProperty(NAME).toUpperCase(Locale.ROOT));

	private final Set<ErrorType> detailed;
	private final Set<Difference> differences = EnumSet.noneOf(Difference.class);

	/**
	 * @param detailed the types of errors reported with a detail, the name of a constraint or a column for example
	 * @param differences the differences which apply to this database
	 */
	TestDatabase(Set<ErrorType> detailed, Difference... differences) {
		this.detailed = detailed;
		this.differences.addAll(asList(differences));
	}

	boolean has(Difference difference) {
		return differences.contains(difference);
	}

	/**
	 * @return the types of errors reported with a detail
	 */
	Set<ErrorType> detailed() {
		return detailed;
	}

	Database database() {
		return Started.INSTANCE;
	}

	LocalEntityConnection connection() {
		return connection(user());
	}

	LocalEntityConnection connection(User user) {
		return LocalEntityConnection.localEntityConnection(Started.INSTANCE, TestDomain.INSTANCE, user);
	}

	User user() {
		return Started.ACCESS.user;
	}

	String url() {
		return Started.ACCESS.url;
	}

	/**
	 * Limits the time the given connection waits for a lock to a second, or does nothing where every connection has a limit
	 */
	void lockTimeout(Connection connection) throws SQLException {}

	/**
	 * Ends the session of the given connection, as a server's administrator may, by closing it where there is no server
	 */
	void kill(Connection connection) throws SQLException {
		connection.close();
	}

	/**
	 * @param query selects what identifies the session of a connection
	 * @param kill ends the session identified, by another connection
	 */
	final void kill(Connection connection, String query, String kill) throws SQLException {
		String session;
		try (Statement statement = connection.createStatement(); ResultSet resultSet = statement.executeQuery(query)) {
			resultSet.next();
			session = resultSet.getString(1);
		}
		try (Connection other = Started.INSTANCE.createConnection(user()); Statement statement = other.createStatement()) {
			statement.execute(String.format(kill, session));
		}
	}

	/**
	 * Starts this database, stopped along with the JVM
	 */
	abstract Access start() throws IOException, SQLException;

	private static User containerUser(JdbcDatabaseContainer<?> container) {
		return User.parse(container.getUsername() + ":" + container.getPassword());
	}

	private static void execute(JdbcDatabaseContainer<?> container, String username, String sql) throws SQLException {
		try (Connection connection = DriverManager.getConnection(container.getJdbcUrl(), username, container.getPassword());
				 Statement statement = connection.createStatement()) {
			statement.execute(sql);
		}
	}

	private static void execute(Connection connection, String sql) throws SQLException {
		try (Statement statement = connection.createStatement()) {
			statement.execute(sql);
		}
	}

	record Access(String url, User user) {}

	private static final class Started {

		private static final Access ACCESS;
		private static final Database INSTANCE;

		static {
			String url = System.getProperty(URL);
			try {
				ACCESS = url == null ? TestDatabase.DATABASE.start() : new Access(url, User.parse(System.getProperty(USER)));
				INSTANCE = DatabaseFactory.instance(ACCESS.url).create(ACCESS.url);
				if (url == null) {
					runScript();
				}
			}
			catch (IOException | SQLException e) {
				throw new ExceptionInInitializerError(e);
			}
		}

		private static void runScript() throws IOException, SQLException {
			try (InputStream script = TestDatabase.class.getResourceAsStream(TestDatabase.DATABASE.name().toLowerCase(Locale.ROOT) + ".sql");
					 Connection connection = INSTANCE.createConnection(ACCESS.user);
					 Statement statement = connection.createStatement()) {
				for (String sql : new String(script.readAllBytes(), StandardCharsets.UTF_8).split(";\\s*(\n|$)")) {
					statement.execute(sql);
				}
			}
		}
	}
}
