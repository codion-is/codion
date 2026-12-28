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

import is.codion.common.db.exception.AuthenticationException;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.ErrorType;
import is.codion.common.db.exception.Operation;
import is.codion.common.db.exception.ReferentialIntegrityException;
import is.codion.common.db.exception.UniqueConstraintException;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.EntityConnection.Update;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.db.local.test.TestDomain.Child;
import is.codion.framework.db.local.test.TestDomain.Exclusion;
import is.codion.framework.db.local.test.TestDomain.MissingColumn;
import is.codion.framework.db.local.test.TestDomain.MissingTable;
import is.codion.framework.db.local.test.TestDomain.Parent;
import is.codion.framework.domain.entity.Entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.function.Executable;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.stream.Stream;

import static is.codion.common.db.exception.ErrorType.*;
import static is.codion.framework.db.local.test.Difference.*;
import static is.codion.framework.db.local.test.TestDatabase.DATABASE;
import static is.codion.framework.domain.entity.condition.Condition.all;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Each type of error provoked, apart from those of locks and timeouts, and the connection usable after it
 */
public final class ErrorsTest extends AbstractDatabaseTest {

	private static final User READER = User.parse("reader:Reader_12345");

	@Test
	void uniqueConstraint() {
		connection.insert(parent("one"));
		Entity two = connection.insertSelect(parent("two"));
		// a detail is either the name of the constraint or the value
		assertInstanceOf(UniqueConstraintException.class, assertError(UNIQUE_CONSTRAINT, () -> connection.insert(parent("one")), "parent_uk", "one"));
		two.set(Parent.CODE, "one");
		assertInstanceOf(UniqueConstraintException.class, assertError(UNIQUE_CONSTRAINT, () -> connection.update(two), "parent_uk", "one"));
	}

	@Test
	void primaryKey() {
		Entity parent = parent("one");
		connection.insert(parent);
		Entity duplicate = parent("two");
		duplicate.set(Parent.ID, parent.get(Parent.ID));
		assertInstanceOf(UniqueConstraintException.class, assertError(UNIQUE_CONSTRAINT, () -> connection.insert(duplicate)));
	}

	@Test
	void parentMissing() {
		assertForeignKeyError(PARENT_MISSING, Operation.INSERT, () -> connection.insert(child(-1)));
		Entity child = connection.insertSelect(child(connection.insert(parent("one")).get(Parent.ID)));
		child.set(Child.PARENT_ID, -1);
		assertForeignKeyError(PARENT_MISSING, Operation.UPDATE, () -> connection.update(child));
	}

	@Test
	void childExists() {
		Entity parent = connection.insertSelect(parent("one"));
		connection.insert(child(parent.get(Parent.ID)));
		assertForeignKeyError(CHILD_EXISTS, Operation.DELETE, () -> connection.delete(parent.primaryKey()));
		assertForeignKeyError(CHILD_EXISTS, Operation.DELETE, () -> connection.delete(all(Parent.TYPE)));
		parent.set(Parent.ID, -1);
		assertForeignKeyError(CHILD_EXISTS, Operation.UPDATE, () -> connection.update(parent));
	}

	@Test
	void nullValue() {
		Entity parent = parent("one");
		parent.set(Parent.NAME, null);
		assertError(NULL_VALUE, () -> connection.insert(parent), "name");
		// left out of the insert
		parent.remove(Parent.NAME);
		assertError(NULL_VALUE, () -> connection.insert(parent), "name");
		Entity.Key key = connection.insert(parent("one"));
		assertError(NULL_VALUE, () -> connection.update(Update.where(Parent.ID.equalTo(key.get(Parent.ID)))
						.set(Parent.NAME, null)
						.build()), "name");
	}

	@Test
	void checkConstraint() {
		Entity parent = parent("one");
		parent.set(Parent.AMOUNT, 0);
		assertError(CHECK_CONSTRAINT, () -> connection.insert(parent), "parent_ck");
		Entity inserted = connection.insertSelect(parent("one"));
		inserted.set(Parent.AMOUNT, -1);
		assertError(CHECK_CONSTRAINT, () -> connection.update(inserted), "parent_ck");
	}

	@Test
	void exclusionConstraint() {
		assumeTrue(DATABASE.has(EXCLUSION_CONSTRAINTS));
		connection.insert(exclusion(1, 10));
		connection.insert(exclusion(10, 20));
		assertError(EXCLUSION_CONSTRAINT, () -> connection.insert(exclusion(9, 11)), "exclusion_ex");
	}

	@Test
	void valueTooLong() {
		Entity parent = parent("one");
		parent.set(Parent.NAME, "eleven char");
		if (DATABASE.has(SIZES_ENFORCED)) {
			assertError(VALUE_TOO_LARGE, () -> connection.insert(parent), "name");
		}
		else {
			assertEquals("eleven char", connection.insertSelect(parent).get(Parent.NAME));
		}
	}

	@Test
	void valueTooLarge() {
		Entity parent = parent("one");
		parent.set(Parent.PERCENTAGE, new BigDecimal("1000.5"));
		if (DATABASE.has(SIZES_ENFORCED)) {
			assertEquals(VALUE_TOO_LARGE, assertThrows(DatabaseException.class, () -> connection.insert(parent)).errorType().orElse(null));
		}
		else {
			assertEquals(new BigDecimal("1000.5"), connection.insertSelect(parent).get(Parent.PERCENTAGE));
		}
	}

	@Test
	void tableNotFound() {
		if (DATABASE.has(MISSING_TABLE_REPORTED)) {
			assertError(TABLE_NOT_FOUND, () -> connection.select(all(MissingTable.TYPE)), "missing_table");
		}
		else {
			assertFalse(assertThrows(DatabaseException.class, () -> connection.select(all(MissingTable.TYPE))).errorType().isPresent());
		}
	}

	/**
	 * Not of a type of its own, the message then being the database's, without what the driver adds to it
	 */
	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "hsqldb",
					disabledReason = "The message has the statement, which the database adds to it, in statement [select id, missing from parent]")
	void unrecognized() {
		DatabaseException exception = assertThrows(DatabaseException.class, () -> connection.select(all(MissingColumn.TYPE)));
		assertFalse(exception.errorType().isPresent());
		String message = exception.getMessage().toLowerCase(Locale.ROOT);
		assertTrue(message.contains("missing"), message);
		assertFalse(message.contains("select") || message.contains("http") || message.contains("conn="), message);
	}

	@Test
	void missingPrivileges() {
		assumeTrue(DATABASE.has(USERS));
		connection.insert(parent("one"));
		try (LocalEntityConnection reader = DATABASE.connection(READER)) {
			for (Executable operation : new Executable[] {
							() -> reader.select(all(Parent.TYPE)),
							() -> reader.insert(parent("two")),
							() -> reader.delete(all(Parent.TYPE))}) {
				DatabaseException exception = assertThrows(DatabaseException.class, operation);
				assertEquals(DATABASE.has(MISSING_PRIVILEGES_REPORTED) ? MISSING_PRIVILEGES : null, exception.errorType().orElse(null), exception.getMessage());
			}
		}
	}

	@Test
	void authentication() {
		assumeTrue(DATABASE.has(USERS));
		for (User user : new User[] {User.parse("reader:wrong"), User.parse("nobody:Reader_12345")}) {
			assertEquals(AUTHENTICATION, assertThrows(AuthenticationException.class, () -> DATABASE.connection(user)).errorType().orElse(null));
		}
	}

	private void assertForeignKeyError(ErrorType errorType, Operation operation, Executable executable) {
		DatabaseException exception = assertError(DATABASE.has(FOREIGN_KEY_DIRECTION) ? errorType : REFERENTIAL_INTEGRITY, executable, "child_fk");
		assertEquals(operation, assertInstanceOf(ReferentialIntegrityException.class, exception).operation());
	}

	/**
	 * @param named what the detail, where there is one, names one of, none given in case that varies
	 */
	private DatabaseException assertError(ErrorType errorType, Executable executable, String... named) {
		int rows = rows(connection);
		DatabaseException exception = assertThrows(DatabaseException.class, executable);
		assertEquals(errorType, exception.errorType().orElse(null), exception.getMessage());
		assertEquals(DATABASE.detailed(errorType), exception.detail().isPresent(), exception.getMessage());
		exception.detail().map(detail -> detail.toLowerCase(Locale.ROOT)).ifPresent(detail ->
						assertTrue(named.length == 0 || Stream.of(named).anyMatch(detail::contains), detail));
		// rolled back, the connection as usable as before
		assertEquals(rows, rows(connection));

		return exception;
	}

	private static int rows(EntityConnection connection) {
		return connection.count(Count.all(Parent.TYPE)) + connection.count(Count.all(Child.TYPE));
	}

	private static Entity exclusion(int from, int to) {
		return ENTITIES.entity(Exclusion.TYPE)
						.with(Exclusion.FROM, from)
						.with(Exclusion.TO, to)
						.build();
	}
}
