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

import is.codion.common.db.database.Database.Lock;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.ErrorType;
import is.codion.common.db.exception.QueryTimeoutException;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.EntityConnection.Update;
import is.codion.framework.db.exception.EntityModifiedException;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.db.local.test.TestDomain.CompositeKey;
import is.codion.framework.db.local.test.TestDomain.Parent;
import is.codion.framework.db.local.test.TestDomain.SlowQuery;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.condition.Condition;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.function.Executable;

import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static is.codion.common.db.exception.ErrorType.DEADLOCK;
import static is.codion.common.db.exception.ErrorType.ROW_LOCKED;
import static is.codion.framework.db.local.test.Difference.*;
import static is.codion.framework.db.local.test.TestDatabase.DATABASE;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Two connections after the same rows, and queries taking too long
 */
public final class LocksTest extends AbstractDatabaseTest {

	private static final Condition ONE = Parent.CODE.equalTo("one");

	private LocalEntityConnection other;

	@BeforeEach
	void connectOther() {
		connection.insert(parent("one"));
		other = DATABASE.connection();
	}

	@AfterEach
	void closeOther() {
		other.close();
	}

	/**
	 * One selecting for update what the other has, not waiting for it where the database can be told not to
	 */
	@Test
	void nowait() {
		assumeTrue(DATABASE.has(NOWAIT));
		Entity one = other.selectSingle(ONE);
		connection.startTransaction();
		select(connection, Lock.NOWAIT);
		assertError(ROW_LOCKED, () -> select(other, Lock.NOWAIT));
		// as an update does first
		one.set(Parent.NAME, "other");
		assertError(ROW_LOCKED, () -> other.update(one));
		connection.rollbackTransaction();
		other.update(one);
		assertEquals("other", connection.selectSingle(ONE).get(Parent.NAME));
	}

	@Test
	void waiting() throws Exception {
		assumeTrue(!DATABASE.has(DATABASE_LOCKED));
		// waited for whether told to or not, where the database can not be told
		for (Lock lock : DATABASE.has(NOWAIT) ? List.of(Lock.WAIT) : List.of(Lock.WAIT, Lock.NOWAIT)) {
			connection.startTransaction();
			select(connection, lock);
			CompletableFuture<List<Entity>> waiting = CompletableFuture.supplyAsync(() -> select(other, lock));
			if (DATABASE.has(ROWS_LOCKED)) {
				assertThrows(TimeoutException.class, () -> waiting.get(500, TimeUnit.MILLISECONDS));
				update(connection, ONE, Parent.NAME, lock.name());
				connection.commitTransaction();
				// the row as it now is
				assertEquals(lock.name(), waiting.get(1, TimeUnit.MINUTES).get(0).get(Parent.NAME));
			}
			else {
				assertEquals(1, waiting.get(1, TimeUnit.MINUTES).size());
				connection.rollbackTransaction();
			}
			// releasing it, a select for update being left open
			other.connection().rollback();
		}
	}

	@Test
	void waitingTimesOut() {
		assumeTrue(DATABASE.has(LOCK_WAIT_TIMEOUT));
		connection.startTransaction();
		select(connection, Lock.WAIT);
		other.queryTimeout(1);
		assertThrows(QueryTimeoutException.class, () -> select(other, Lock.WAIT));
		connection.rollbackTransaction();
		assertEquals(1, select(other, Lock.WAIT).size());
	}

	/**
	 * What preceded it is either kept or the commit refused, not lost without a word
	 */
	@Test
	void lockTimeout() throws SQLException {
		assumeTrue(DATABASE.has(LOCK_TIMEOUT));
		// by the key, MariaDB otherwise locking every row, the table being a small one
		Condition one = Condition.key(connection.selectSingle(ONE).primaryKey());
		DATABASE.lockTimeout(other.connection());
		other.connection().commit();
		connection.startTransaction();
		update(connection, one, Parent.NAME, "connection");
		other.startTransaction();
		other.insert(parent("two"));
		assertError(ROW_LOCKED, () -> update(other, one, Parent.NAME, "other"));
		if (DATABASE.has(FAILURE_ABORTS_TRANSACTION) || DATABASE.has(LOCK_TIMEOUT_ENDS_TRANSACTION)) {
			assertThrows(DatabaseException.class, () -> other.insert(parent("three")));
			assertError(ROW_LOCKED, other::commitTransaction);
			other.rollbackTransaction();
			connection.rollbackTransaction();
			assertEquals(List.of("one"), connection.values(Parent.CODE));
		}
		else {
			other.insert(parent("three"));
			other.commitTransaction();
			connection.rollbackTransaction();
			assertEquals(List.of("one", "three", "two"), connection.values(Parent.CODE));
		}
	}

	@Test
	void databaseLocked() {
		assumeTrue(DATABASE.has(DATABASE_LOCKED));
		connection.startTransaction();
		connection.insert(parent("two"));
		assertError(ROW_LOCKED, other::startTransaction);
		assertError(ROW_LOCKED, () -> other.insert(parent("three")));
		assertFalse(other.transactionOpen());
		// reading what was there before
		assertEquals(List.of("one"), other.values(Parent.CODE));
		connection.commitTransaction();
		other.insert(parent("three"));
		assertEquals(3, connection.values(Parent.CODE).size());
	}

	/**
	 * A row changed since it was selected is not overwritten
	 */
	@Test
	void modified() {
		Entity one = connection.selectSingle(ONE);
		Entity same = other.selectSingle(ONE);
		one.set(Parent.NAME, "first");
		connection.update(one);
		same.set(Parent.NAME, "second");
		EntityModifiedException exception = assertThrows(EntityModifiedException.class, () -> other.update(same));
		assertEquals(List.of(Parent.NAME), List.copyOf(exception.columns()));
		assertEquals("first", connection.selectSingle(ONE).get(Parent.NAME));

		connection.delete(one.primaryKey());
		assertThrows(EntityModifiedException.class, () -> other.update(same));
	}

	/**
	 * Each with a row the other wants, of tables of their own, one of them failing, its transaction with it
	 */
	@Test
	void deadlock() throws Exception {
		assumeTrue(!DATABASE.has(DATABASE_LOCKED));
		connection.insert(ENTITIES.entity(CompositeKey.TYPE)
						.with(CompositeKey.FIRST_ID, 1)
						.with(CompositeKey.SECOND_ID, "a")
						.build());
		connection.startTransaction();
		other.startTransaction();
		update(connection, ONE, Parent.NAME, "connection");
		update(other, CompositeKey.FIRST_ID.equalTo(1), CompositeKey.NAME, "other");
		CompletableFuture<Boolean> waiting = CompletableFuture.supplyAsync(() ->
						deadlocked(connection, CompositeKey.FIRST_ID.equalTo(1), CompositeKey.NAME, "connection"));
		boolean otherDeadlocked = deadlocked(other, ONE, Parent.NAME, "other");
		boolean connectionDeadlocked = waiting.get(1, TimeUnit.MINUTES);
		assertTrue(otherDeadlocked != connectionDeadlocked);

		(otherDeadlocked ? connection : other).commitTransaction();
		String remaining = otherDeadlocked ? "connection" : "other";
		assertEquals(remaining, connection.selectSingle(ONE).get(Parent.NAME));
		assertEquals(List.of(remaining), connection.values(CompositeKey.NAME));
	}

	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "hsqldb",
					disabledReason = "Reported as error -4872, statement execution aborted: timeout reached, which is not recognized")
	void queryTimeout() {
		// enough to take forever, or a few seconds where it is not ended
		int parents = DATABASE.has(QUERY_TIMEOUT) ? 100 : 18;
		for (int i = 1; i < parents; i++) {
			connection.insert(parent("slow" + i));
		}
		connection.queryTimeout(1);
		if (DATABASE.has(QUERY_TIMEOUT)) {
			assertThrows(QueryTimeoutException.class, () -> connection.values(SlowQuery.MAXIMUM));
		}
		else {
			assertEquals(1, connection.values(SlowQuery.MAXIMUM).size());
		}
		assertEquals(parents, connection.values(Parent.CODE).size());
	}

	/**
	 * @return true if the update failed for a deadlock, the transaction then rolled back
	 */
	private static boolean deadlocked(LocalEntityConnection connection, Condition condition, Column<String> column, String value) {
		try {
			update(connection, condition, column, value);

			return false;
		}
		catch (DatabaseException e) {
			assertEquals(DEADLOCK, e.errorType().orElse(null), e.getMessage());
			// of no use until rolled back, what preceded it lost
			assertError(DEADLOCK, connection::commitTransaction);
			connection.rollbackTransaction();

			return true;
		}
	}

	private static void update(LocalEntityConnection connection, Condition condition, Column<String> column, String value) {
		assertEquals(1, connection.update(Update.where(condition)
						.set(column, value)
						.build()));
	}

	private static List<Entity> select(LocalEntityConnection connection, Lock lock) {
		return connection.select(Select.where(ONE)
						.forUpdate(lock)
						.build());
	}

	private static void assertError(ErrorType errorType, Executable executable) {
		DatabaseException exception = assertThrows(DatabaseException.class, executable);
		assertEquals(errorType, exception.errorType().orElse(null), exception.getMessage());
	}
}
