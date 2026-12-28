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

import is.codion.common.db.exception.DatabaseException;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.db.local.test.TestDomain.Parent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.List;

import static is.codion.framework.db.local.test.TestDatabase.DATABASE;
import static org.junit.jupiter.api.Assertions.*;

/**
 * A connection going bad, its session ended by the database, and the self-managing one establishing another
 */
public final class ReconnectTest extends AbstractDatabaseTest {

	private final Long interval = EntityConnection.VALIDITY_CHECK_INTERVAL.getOrThrow();

	private LocalEntityConnection managed;

	@BeforeEach
	void createManaged() {
		// validated before each operation
		EntityConnection.VALIDITY_CHECK_INTERVAL.set(0L);
		managed = LocalEntityConnection.builder()
						.database(DATABASE.database())
						.domain(TestDomain.INSTANCE)
						.user(DATABASE.user())
						.build();
	}

	@AfterEach
	void closeManaged() {
		managed.close();
		EntityConnection.VALIDITY_CHECK_INTERVAL.set(interval);
	}

	@Test
	void notValid() throws SQLException {
		assertTrue(connection.connected());
		DATABASE.kill(connection.connection());
		assertFalse(connection.connected());
		assertThrows(DatabaseException.class, () -> connection.insert(parent("one")));
	}

	@Test
	void reestablished() throws SQLException {
		managed.insert(parent("one"));
		DATABASE.kill(managed.connection());
		assertFalse(managed.connected());
		managed.insert(parent("two"));
		assertTrue(managed.connected());

		// as able to roll back as the one before it
		managed.startTransaction();
		managed.insert(parent("three"));
		managed.rollbackTransaction();
		assertEquals(List.of("one", "two"), connection.values(Parent.CODE));
	}

	/**
	 * An open transaction is not carried over to a new connection, but fails until rolled back
	 */
	@Test
	void transactionLost() throws SQLException {
		managed.startTransaction();
		managed.insert(parent("one"));
		DATABASE.kill(managed.connection());
		assertThrows(DatabaseException.class, () -> managed.insert(parent("two")));
		assertThrows(DatabaseException.class, managed::commitTransaction);
		assertTrue(managed.transactionOpen());
		managed.rollbackTransaction();
		assertFalse(managed.transactionOpen());

		managed.insert(parent("three"));
		assertEquals(List.of("three"), connection.values(Parent.CODE));
	}
}
