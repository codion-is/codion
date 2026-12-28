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
package is.codion.framework.db.local;

import is.codion.common.db.database.Database;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.ErrorType;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.EntityConnection.Savepoint;
import is.codion.framework.db.EntityConnection.Update;
import is.codion.framework.db.EntityResultIterator;
import is.codion.framework.db.local.TestDomain.Department;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;

import static is.codion.framework.db.local.LocalEntityConnection.localEntityConnection;
import static org.junit.jupiter.api.Assertions.*;

/**
 * A deadlock fails the open transaction, H2 having rolled back the victim's, whether its exception is caught or not
 */
public final class DeadlockTest {

	private static final User UNIT_TEST_USER = User.parse(System.getProperty("codion.test.user", "scott:tiger"));
	private static final Database DATABASE = Database.instance();
	private static final TestDomain DOMAIN = new TestDomain();

	private LocalEntityConnection connection;
	private LocalEntityConnection other;

	@BeforeEach
	void setup() {
		connection = localEntityConnection(DATABASE, DOMAIN, UNIT_TEST_USER);
		insert(71);
		insert(72);
		other = localEntityConnection(DATABASE, DOMAIN, UNIT_TEST_USER);
		startOther();
	}

	@AfterEach
	void tearDown() {
		connection.close();
		other.close();
		try (LocalEntityConnection cleanup = localEntityConnection(DATABASE, DOMAIN, UNIT_TEST_USER)) {
			cleanup.delete(Department.DEPTNO.between(71, 79));
		}
	}

	@Test
	void failsTheTransaction() {
		connection.startTransaction();
		insert(73);
		Savepoint savepoint = connection.savepoint();
		assertDeadlock(this::deadlock);

		assertTrue(connection.transactionOpen());
		assertDeadlock(() -> insert(74));
		assertDeadlock(() -> update(connection, 71));
		assertDeadlock(() -> connection.delete(Department.DEPTNO.equalTo(71)));
		assertDeadlock(() -> connection.select(Department.DEPTNO.equalTo(71)));
		assertDeadlock(() -> connection.iterator(Department.DEPTNO.equalTo(71)));
		assertDeadlock(connection::connection);
		assertDeadlock(connection::savepoint);
		assertDeadlock(() -> connection.release(savepoint));
		assertDeadlock(() -> connection.rollback(savepoint));
		assertDeadlock(connection::commitTransaction);
		assertTrue(connection.transactionOpen());

		connection.rollbackTransaction();
		assertFalse(connection.transactionOpen());
		assertEquals(2, departments());

		// and the next one is unaffected
		EntityConnection.transaction(connection, () -> insert(74));
		assertEquals(3, departments());
	}

	@Test
	void caught() {
		assertDeadlock(() -> EntityConnection.transaction(connection, () -> {
			insert(73);
			assertDeadlock(this::deadlock);
		}));
		assertFalse(connection.transactionOpen());
		assertEquals(2, departments());

		startOther();
		assertDeadlock(() -> EntityConnection.transaction(connection, () -> {
			insert(73);
			assertDeadlock(() -> EntityConnection.savepoint(connection, this::deadlock));
			insert(74);
		}));
		assertFalse(connection.transactionOpen());
		assertEquals(2, departments());
	}

	@Test
	void joined() {
		try (LocalEntityConnection joined = connection.join(DOMAIN)) {
			connection.startTransaction();
			assertDeadlock(this::deadlock);
			assertDeadlock(() -> joined.select(Department.DEPTNO.equalTo(71)));
			assertDeadlock(joined::commitTransaction);
			joined.rollbackTransaction();
			assertEquals(1, joined.select(Department.DEPTNO.equalTo(71)).size());
		}
	}

	@Test
	void outsideTransaction() {
		try (LocalEntityConnection deadlocked = localEntityConnection(DATABASE, DOMAIN, deadlocked(connection.connection()))) {
			// rolled back on its own
			assertDeadlock(() -> deadlocked.select(Department.DEPTNO.equalTo(71)));
			deadlocked.startTransaction();
			deadlocked.commitTransaction();
		}
	}

	@Test
	void whileFetching() {
		try (LocalEntityConnection deadlocked = localEntityConnection(DATABASE, DOMAIN, deadlocked(connection.connection()))) {
			deadlocked.startTransaction();
			assertDeadlock(() -> deadlocked.select(Department.DEPTNO.equalTo(71)));
			assertDeadlock(deadlocked::commitTransaction);
			deadlocked.rollbackTransaction();

			deadlocked.startTransaction();
			try (EntityResultIterator iterator = deadlocked.iterator(Department.DEPTNO.equalTo(71))) {
				assertDeadlock(iterator::hasNext);
			}
			assertDeadlock(deadlocked::commitTransaction);
			deadlocked.rollbackTransaction();
		}
	}

	@Test
	void savepointRollbackFails() throws SQLException {
		connection.startTransaction();
		insert(73);
		Savepoint savepoint = connection.savepoint();
		// ends the savepoint in the database
		connection.connection().rollback();
		String failure = assertThrows(DatabaseException.class, () -> connection.rollback(savepoint)).getMessage();
		// the failure again, its message without the statement
		assertTrue(failure.startsWith(assertThrows(DatabaseException.class, () -> insert(74)).getMessage()));
		assertTrue(failure.startsWith(assertThrows(DatabaseException.class, connection::commitTransaction).getMessage()));
		connection.rollbackTransaction();
		assertEquals(2, departments());
	}

	// The older transaction, H2 choosing the younger one as the victim, whichever closes the cycle
	private void startOther() {
		other.startTransaction();
		update(other, 72);
	}

	// This connection holds 71 and wants 72, the other one the opposite
	private void deadlock() {
		update(connection, 71);
		CompletableFuture<Void> waiting = CompletableFuture.runAsync(() -> update(other, 71));
		try {
			update(connection, 72);
		}
		finally {
			waiting.join();
			other.rollbackTransaction();
		}
	}

	private void insert(int deptno) {
		connection.insert(connection.entities().entity(Department.TYPE)
						.with(Department.DEPTNO, deptno)
						.with(Department.DNAME, "DEADLOCK" + deptno)
						.build());
	}

	private static void update(EntityConnection connection, int deptno) {
		connection.update(Update.where(Department.DEPTNO.equalTo(deptno))
						.set(Department.LOC, "UPDATED")
						.build());
	}

	private static void assertDeadlock(Executable executable) {
		assertEquals(ErrorType.DEADLOCK, assertThrows(DatabaseException.class, executable).errorType().orElse(null));
	}

	private static int departments() {
		try (LocalEntityConnection third = localEntityConnection(DATABASE, DOMAIN, UNIT_TEST_USER)) {
			return third.count(Count.where(Department.DEPTNO.between(71, 79)));
		}
	}

	private static Connection deadlocked(Connection connection) {
		return deadlocked(connection, Connection.class);
	}

	// The deadlock arriving with the first row, as one may from a database sending the rows as they are read
	private static <T> T deadlocked(T target, Class<T> type) {
		return type.cast(Proxy.newProxyInstance(DeadlockTest.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, arguments) -> {
			if (type.equals(ResultSet.class) && method.getName().equals("next")) {
				throw new SQLException("Deadlock detected", "40001", 40001);
			}
			try {
				Object result = method.invoke(target, arguments);
				if (method.getName().equals("prepareStatement")) {
					return deadlocked((PreparedStatement) result, PreparedStatement.class);
				}
				if (method.getName().equals("executeQuery")) {
					return deadlocked((ResultSet) result, ResultSet.class);
				}

				return result;
			}
			catch (InvocationTargetException e) {
				throw e.getCause();
			}
		}));
	}
}
