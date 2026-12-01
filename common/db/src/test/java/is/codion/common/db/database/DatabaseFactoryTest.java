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

import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

public final class DatabaseFactoryTest {

	@Test
	void noDriverForUrl() throws SQLException {
		assertNotNull(DatabaseFactory.instance("jdbc:h2:mem:h2db"));
		// no driver accepting the url, misspelled here, the driver's own message naming neither the url nor why
		SQLException exception = assertThrows(SQLException.class, () -> DatabaseFactory.instance("jdbc:h2mem:h2db"));
		assertTrue(exception.getMessage().contains("jdbc:h2mem:h2db"), exception.getMessage());
	}
}
