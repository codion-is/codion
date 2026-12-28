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
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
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
	 * The types of errors reported with a detail, the name of a constraint or a column for example
	 */
	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "oracle",
					disabledReason = "A constraint is found by the English message, constraint (, where the driver asks for messages in the JVM's language, Norwegian here")
	void details() {
		Entity one = connection.insertSelect(parent("one"));
		connection.insert(child(one.get(Parent.ID)));
		Entity withoutName = parent("two");
		withoutName.set(Parent.NAME, null);
		Entity withoutAmount = parent("two");
		withoutAmount.set(Parent.AMOUNT, 0);
		Entity withLongName = parent("two");
		withLongName.set(Parent.NAME, "eleven char");
		List<Executable> failing = new ArrayList<>(List.of(
						() -> connection.insert(parent("one")),
						() -> connection.insert(child(-1)),
						() -> connection.delete(one.primaryKey()),
						() -> connection.insert(withoutName),
						() -> connection.insert(withoutAmount),
						() -> connection.select(all(MissingTable.TYPE))));
		if (DATABASE.has(SIZES_ENFORCED)) {
			failing.add(() -> connection.insert(withLongName));
		}
		if (DATABASE.has(EXCLUSION_CONSTRAINTS)) {
			connection.insert(exclusion(1, 10));
			failing.add(() -> connection.insert(exclusion(1, 10)));
		}
		Set<ErrorType> detailed = EnumSet.noneOf(ErrorType.class);
		for (Executable executable : failing) {
			DatabaseException exception = assertThrows(DatabaseException.class, executable);
			if (exception.detail().isPresent()) {
				detailed.add(exception.errorType().orElseThrow());
			}
		}
		assertEquals(DATABASE.detailed(), detailed);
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
		assertFalse(message.contains("from parent") || message.contains("http") || message.contains("conn="), message);
	}

	/**
	 * A user allowed to select only
	 */
	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "oracle",
					disabledReason = "Reported as ORA-41900 since Oracle 23, missing INSERT privilege on, which is not recognized")
	void missingPrivileges() {
		assumeTrue(DATABASE.has(USERS));
		Entity.Key key = connection.insert(parent("one"));
		try (LocalEntityConnection reader = DATABASE.connection(user("reader"))) {
			Entity parent = reader.select(key);
			assertMissingPrivileges(() -> reader.insert(parent("two")));
			assertMissingPrivileges(() -> reader.delete(key));
			parent.set(Parent.CODE, "two");
			assertMissingPrivileges(() -> reader.update(parent));
		}
	}

	@Test
	void authentication() {
		assumeTrue(DATABASE.has(USERS));
		assertAuthenticationError(AUTHENTICATION, User.parse("reader:wrong"));
		assertAuthenticationError(AUTHENTICATION, user("nobody"));
	}

	@Test
	void accountLocked() {
		assumeTrue(DATABASE.has(ACCOUNTS_LOCKED));
		assertAuthenticationError(ACCOUNT_LOCKED, user("locked"));
	}

	@Test
	void passwordExpired() {
		assumeTrue(DATABASE.has(PASSWORDS_EXPIRE));
		assertAuthenticationError(PASSWORD_EXPIRED, user("expired"));
	}

	private static void assertAuthenticationError(ErrorType errorType, User user) {
		AuthenticationException exception = assertThrows(AuthenticationException.class, () -> {
			try (LocalEntityConnection connection = DATABASE.connection(user)) {
				// MariaDB lets a user whose password has expired log in, but execute nothing
				connection.select(all(Parent.TYPE));
			}
		});
		assertEquals(errorType, exception.errorType().orElse(null), exception.getMessage());
	}

	private static void assertMissingPrivileges(Executable executable) {
		DatabaseException exception = assertThrows(DatabaseException.class, executable);
		assertEquals(DATABASE.has(MISSING_PRIVILEGES_REPORTED) ? MISSING_PRIVILEGES : null, exception.errorType().orElse(null), exception.getMessage());
	}

	/**
	 * @return one of the users the script creates, all with the same password
	 */
	private static User user(String name) {
		return User.parse(name + ":Codion_12345");
	}

	private void assertForeignKeyError(ErrorType errorType, Operation operation, Executable executable) {
		DatabaseException exception = assertError(DATABASE.has(FOREIGN_KEY_DIRECTION) ? errorType : REFERENTIAL_INTEGRITY, executable, "child_fk");
		assertEquals(operation, assertInstanceOf(ReferentialIntegrityException.class, exception).operation());
	}

	/**
	 * @param named what the detail, where there is one, see {@link #details()}, names one of, none given in case that varies
	 */
	private DatabaseException assertError(ErrorType errorType, Executable executable, String... named) {
		int rows = rows(connection);
		DatabaseException exception = assertThrows(DatabaseException.class, executable);
		assertEquals(errorType, exception.errorType().orElse(null), exception.getMessage());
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
