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
package is.codion.common.db.database;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.util.Properties;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

public final class DatabaseFactoryTest {

	@Test
	void noDriverForUrl() throws SQLException {
		assertNotNull(DatabaseFactory.instance("jdbc:h2:mem:h2db"));
		// no driver accepting the url, misspelled here, the driver's own message naming neither the url nor why
		SQLException exception = assertThrows(SQLException.class, () -> DatabaseFactory.instance("jdbc:h2mem:h2db"));
		assertTrue(exception.getMessage().contains("jdbc:h2mem:h2db"), exception.getMessage());
	}

	@Test
	void noFactoryForDriver() throws SQLException {
		// a driver without a codion-dbms module
		Driver driver = new NoDbmsDriver();
		DriverManager.registerDriver(driver);
		try {
			IllegalStateException exception = assertThrows(IllegalStateException.class,
							() -> DatabaseFactory.instance("jdbc:nodbms:test"));
			assertTrue(exception.getMessage().contains(NoDbmsDriver.class.getName()), exception.getMessage());
			assertTrue(exception.getMessage().contains("codion-dbms"), exception.getMessage());
		}
		finally {
			DriverManager.deregisterDriver(driver);
		}
	}

	private static final class NoDbmsDriver implements Driver {

		@Override
		public @Nullable Connection connect(String url, Properties info) {
			return null;
		}

		@Override
		public boolean acceptsURL(String url) {
			return url.startsWith("jdbc:nodbms:");
		}

		@Override
		public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) {
			return new DriverPropertyInfo[0];
		}

		@Override
		public int getMajorVersion() {
			return 1;
		}

		@Override
		public int getMinorVersion() {
			return 0;
		}

		@Override
		public boolean jdbcCompliant() {
			return false;
		}

		@Override
		public Logger getParentLogger() {
			return Logger.getGlobal();
		}
	}
}
