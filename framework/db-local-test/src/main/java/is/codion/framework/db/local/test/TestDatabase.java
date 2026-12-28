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
import is.codion.common.utilities.user.User;
import is.codion.framework.db.local.LocalEntityConnection;

import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

import static is.codion.framework.db.local.test.Difference.*;
import static java.util.Arrays.asList;

/**
 * The databases the tests run on, one for each JVM, the one named by the system property {@code codion.test.database},
 * started, and its script run, when first connected to.
 */
enum TestDatabase {

	H2(UUID_TYPE, OFFSET_KEPT, TIME_FRACTIONS, EXACT_DECIMALS, SEQUENCES, DEFAULT_KEY_RETURNED) {
		@Override
		Access start() {
			return new Access("jdbc:h2:mem:test", User.user("sa"));
		}
	},

	HSQLDB(UUID_TYPE, OFFSET_KEPT, TIME_FRACTIONS, EXACT_DECIMALS, SEQUENCES, AUTO_INCREMENT_QUERY, DEFAULT_KEY_RETURNED) {
		@Override
		Access start() {
			return new Access("jdbc:hsqldb:mem:test", User.user("SA"));
		}
	},

	DERBY(EXACT_DECIMALS, SEQUENCES, AUTO_INCREMENT_QUERY) {
		@Override
		Access start() {
			return new Access("jdbc:derby:memory:test;create=true", User.parse("scott:tiger"));
		}
	},

	SQLITE(UUID_TYPE, TIME_FRACTIONS, AUTO_INCREMENT_QUERY) {
		@Override
		Access start() throws IOException {
			// in the build directory, Gradle's temporary one
			return new Access("jdbc:sqlite:" + Files.createTempDirectory("sqlite").resolve("test.db") + "?foreign_keys=true", User.user("sa"));
		}
	},

	POSTGRESQL(UUID_TYPE, TIME_FRACTIONS, EXACT_DECIMALS, SEQUENCES, AUTO_INCREMENT_QUERY, DEFAULT_KEY_RETURNED) {
		@Override
		Access start() {
			PostgreSQLContainer container = new PostgreSQLContainer("postgres:18");
			container.start();

			return new Access(container.getJdbcUrl(), User.parse(container.getUsername() + ":" + container.getPassword()));
		}
	};

	/**
	 * The database the tests are running on
	 */
	static final TestDatabase DATABASE = valueOf(System.getProperty("codion.test.database").toUpperCase(Locale.ROOT));

	private final Set<Difference> differences = EnumSet.noneOf(Difference.class);

	TestDatabase(Difference... differences) {
		this.differences.addAll(asList(differences));
	}

	boolean has(Difference difference) {
		return differences.contains(difference);
	}

	Database database() {
		return Started.INSTANCE;
	}

	LocalEntityConnection connection() {
		return LocalEntityConnection.localEntityConnection(Started.INSTANCE, TestDomain.INSTANCE, Started.ACCESS.user);
	}

	/**
	 * Starts this database, stopped along with the JVM
	 */
	abstract Access start() throws IOException;

	record Access(String url, User user) {}

	private static final class Started {

		private static final Access ACCESS;
		private static final Database INSTANCE;

		static {
			try {
				ACCESS = TestDatabase.DATABASE.start();
				INSTANCE = DatabaseFactory.instance(ACCESS.url).create(ACCESS.url);
				try (InputStream script = TestDatabase.class.getResourceAsStream(TestDatabase.DATABASE.name().toLowerCase(Locale.ROOT) + ".sql");
						 Connection connection = INSTANCE.createConnection(ACCESS.user);
						 Statement statement = connection.createStatement()) {
					for (String sql : new String(script.readAllBytes(), StandardCharsets.UTF_8).split(";\\s*(\n|$)")) {
						statement.execute(sql);
					}
				}
			}
			catch (IOException | SQLException e) {
				throw new ExceptionInInitializerError(e);
			}
		}
	}
}
