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
import is.codion.common.db.exception.UniqueConstraintException;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Savepoint;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.db.local.test.TestDomain.Child;
import is.codion.framework.db.local.test.TestDomain.Parent;
import is.codion.framework.domain.entity.Entity;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static is.codion.framework.db.local.test.Difference.FAILURE_ABORTS_TRANSACTION;
import static is.codion.framework.db.local.test.TestDatabase.DATABASE;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Transactions and savepoints, what remains verified by another connection
 */
public final class TransactionsTest extends AbstractDatabaseTest {

	@Test
	void commit() {
		connection.startTransaction();
		connection.insert(parent("one"));
		connection.insert(parent("two"));
		connection.commitTransaction();
		assertFalse(connection.transactionOpen());
		assertCodes("one", "two");
	}

	@Test
	void rollback() {
		connection.insert(parent("one"));
		connection.startTransaction();
		connection.insert(parent("two"));
		Entity one = connection.selectSingle(Parent.CODE.equalTo("one"));
		one.set(Parent.CODE, "changed");
		connection.update(one);
		connection.rollbackTransaction();
		assertFalse(connection.transactionOpen());
		assertCodes("one");
	}

	/**
	 * An operation of several statements, one of them failing, is rolled back as a whole
	 */
	@Test
	void failureOutsideTransaction() {
		assertThrows(UniqueConstraintException.class, () -> connection.insert(List.of(parent("one"), parent("two"), parent("one"))));
		assertCodes();

		List<Entity> parents = new ArrayList<>(connection.insertSelect(List.of(parent("one"), parent("two"), parent("three"))));
		parents.get(0).set(Parent.CODE, "changed");
		parents.get(1).set(Parent.CODE, "three");
		assertThrows(UniqueConstraintException.class, () -> connection.update(parents));
		assertCodes("one", "three", "two");
	}

	@Test
	void failureInTransaction() {
		connection.startTransaction();
		connection.insert(parent("one"));
		assertThrows(UniqueConstraintException.class, () -> connection.insert(parent("one")));
		assertTrue(connection.transactionOpen());
		if (DATABASE.has(FAILURE_ABORTS_TRANSACTION)) {
			assertThrows(DatabaseException.class, () -> connection.insert(parent("two")));
			assertThrows(DatabaseException.class, () -> connection.select(Parent.CODE.equalTo("one")));
			assertTrue(connection.transactionOpen());
			connection.rollbackTransaction();
			assertCodes();
		}
		else {
			connection.insert(parent("two"));
			connection.commitTransaction();
			assertCodes("one", "two");
		}
	}

	/**
	 * What preceded the failure is either committed or the commit refused, not rolled back without a word
	 */
	@Test
	void commitAfterFailure() {
		connection.startTransaction();
		// one undone has no say
		Savepoint savepoint = connection.savepoint();
		assertThrows(DatabaseException.class, () -> connection.insert(child(-1)));
		connection.rollback(savepoint);
		connection.insert(parent("one"));
		assertThrows(UniqueConstraintException.class, () -> connection.insert(parent("one")));
		if (DATABASE.has(FAILURE_ABORTS_TRANSACTION)) {
			// the failure again, not what the database says of the transaction
			assertThrows(UniqueConstraintException.class, connection::commitTransaction);
			assertTrue(connection.transactionOpen());
			connection.rollbackTransaction();
			assertCodes();
		}
		else {
			connection.commitTransaction();
			assertCodes("one");
		}
	}

	/**
	 * By a procedure using JDBC directly, throwing an exception of its own
	 */
	@Test
	void commitAfterProcedureFailure() {
		connection.startTransaction();
		connection.insert(parent("one"));
		assertThrows(DatabaseException.class, () -> connection.execute(TestDomain.FAILING));
		if (DATABASE.has(FAILURE_ABORTS_TRANSACTION)) {
			assertEquals("failing", assertThrows(DatabaseException.class, connection::commitTransaction).getMessage());
			connection.rollbackTransaction();
			assertCodes();
		}
		else {
			connection.commitTransaction();
			assertCodes("one");
		}
	}

	@Test
	void savepointRollback() {
		connection.startTransaction();
		connection.insert(parent("one"));
		Savepoint first = connection.savepoint();
		connection.insert(parent("two"));
		Savepoint second = connection.savepoint();
		connection.insert(parent("three"));
		connection.rollback(second);
		connection.insert(parent("four"));
		assertEquals(List.of("four", "one", "two"), connection.values(Parent.CODE));
		connection.rollback(first);
		assertTrue(connection.transactionOpen());
		connection.insert(parent("five"));
		connection.commitTransaction();
		assertCodes("five", "one");
	}

	@Test
	void savepointRelease() {
		connection.startTransaction();
		Savepoint savepoint = connection.savepoint();
		connection.insert(parent("one"));
		connection.release(savepoint);
		connection.insert(parent("two"));
		connection.commitTransaction();
		assertCodes("one", "two");
	}

	/**
	 * A savepoint ends once rolled back to or released, along with those set after it, and with its transaction
	 */
	@Test
	void savepointEnded() {
		connection.startTransaction();
		Savepoint first = connection.savepoint();
		Savepoint second = connection.savepoint();
		connection.rollback(first);
		assertEnded(first);
		assertEnded(second);

		first = connection.savepoint();
		second = connection.savepoint();
		connection.release(first);
		assertEnded(first);
		assertEnded(second);

		Savepoint committed = connection.savepoint();
		connection.commitTransaction();
		connection.startTransaction();
		assertEnded(committed);
		Savepoint rolledBack = connection.savepoint();
		connection.rollbackTransaction();
		connection.startTransaction();
		assertEnded(rolledBack);
		connection.rollbackTransaction();
	}

	/**
	 * A failure undone by a savepoint leaves the transaction usable, on every database, the rows refused left out
	 */
	@Test
	void failureInSavepoint() {
		List<String> refused = new ArrayList<>();
		EntityConnection.transaction(connection, () -> {
			for (String code : List.of("one", "two", "one", "three", "three")) {
				try {
					EntityConnection.savepoint(connection, () -> {
						Entity.Key key = connection.insert(parent("in " + code));
						connection.insert(child(key.get(Parent.ID)));
						connection.insert(parent(code));
					});
				}
				catch (UniqueConstraintException e) {
					refused.add(code);
				}
			}
		});
		assertEquals(List.of("one", "three"), refused);
		assertCodes("in one", "in three", "in two", "one", "three", "two");
		assertEquals(3, connection.values(Child.PARENT_ID).size());
	}

	private void assertEnded(Savepoint savepoint) {
		assertThrows(IllegalStateException.class, () -> connection.rollback(savepoint));
		assertThrows(IllegalStateException.class, () -> connection.release(savepoint));
	}

	private static void assertCodes(String... codes) {
		try (LocalEntityConnection other = DATABASE.connection()) {
			assertEquals(List.of(codes), other.values(Parent.CODE));
		}
	}
}
