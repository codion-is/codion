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

/**
 * What differs between the databases, declared for each in {@link TestDatabase}. A test asks for the difference, never
 * for the database, and verifies it both ways, so that a database no longer differing is noticed.
 */
enum Difference {

	/**
	 * Another JVM can connect to the database, it not being in the memory of this one
	 */
	SHARED,

	/**
	 * A column can have the type {@code uuid}, or one the driver takes a {@link java.util.UUID} for
	 */
	UUID_TYPE,

	/**
	 * A timestamp with an offset is read back with the offset it was written with, where others keep its instant alone
	 */
	OFFSET_KEPT,

	/**
	 * A timestamp with an offset can not be from before 1970
	 */
	OFFSET_SINCE_1970,

	/**
	 * A time keeps the fraction of its second
	 */
	TIME_FRACTIONS,

	/**
	 * A decimal is read back as written whatever its digits, where others keep the 15 a double does
	 */
	EXACT_DECIMALS,

	/**
	 * The database has sequences
	 */
	SEQUENCES,

	/**
	 * An identity column takes a value given
	 */
	IDENTITY_GIVEN,

	/**
	 * The last value generated can be queried for, as {@code Generator.automatic()} does
	 */
	AUTO_INCREMENT_QUERY,

	/**
	 * The driver returns a key made by the default of its column, as {@code Generator.defaulting()} relies on
	 */
	DEFAULT_KEY_RETURNED,

	/**
	 * A value longer than its column, or larger, is refused
	 */
	SIZES_ENFORCED,

	/**
	 * A foreign key violated is reported with which way, {@code PARENT_MISSING} or {@code CHILD_EXISTS}
	 */
	FOREIGN_KEY_DIRECTION,

	/**
	 * The database has exclusion constraints
	 */
	EXCLUSION_CONSTRAINTS,

	/**
	 * A table missing is reported as such
	 */
	MISSING_TABLE_REPORTED,

	/**
	 * The database authenticates its users and has privileges
	 */
	USERS,

	/**
	 * A privilege missing is reported as such
	 */
	MISSING_PRIVILEGES_REPORTED,

	/**
	 * An account can be locked, a user {@code locked} there for it
	 */
	ACCOUNTS_LOCKED,

	/**
	 * A password can expire, that of a user {@code expired} having done so
	 */
	PASSWORDS_EXPIRE,

	/**
	 * A name is quoted by backticks, not double quotes
	 */
	BACKTICKS,

	/**
	 * Text differing only in case is equal, the default collation ignoring it
	 */
	CASE_IGNORED,

	/**
	 * Spaces at the end of a text are ignored when comparing it, though not by {@code like}
	 */
	TRAILING_SPACES_IGNORED,

	/**
	 * Brackets in a pattern of {@code like} are a set of characters
	 */
	BRACKETS_SET,

	/**
	 * Nulls come after the values in ascending order, unless told where
	 */
	NULLS_LAST,

	/**
	 * Rows can be updated and deleted by a condition on rows of the same table
	 */
	OWN_ROWS_DELETED,

	/**
	 * A space in a {@code char(1)} is lost, read back as null
	 */
	SPACE_LOST,

	/**
	 * An empty string is a null, as is an empty array of bytes
	 */
	EMPTY_NULL,

	/**
	 * A statement failing fails every one after it, until the transaction is rolled back, or to a savepoint set before it
	 */
	FAILURE_ABORTS_TRANSACTION,

	/**
	 * A failed conversion rolls the transaction back
	 */
	CONVERSION_ENDS_TRANSACTION,

	/**
	 * A wait for a lock can be limited, other than by the query timeout
	 */
	LOCK_TIMEOUT,

	/**
	 * A lock timeout rolls the transaction back
	 */
	LOCK_TIMEOUT_ENDS_TRANSACTION,

	/**
	 * A select for update locks the rows, once read, until its transaction ends
	 */
	ROWS_LOCKED,

	/**
	 * A row locked by another transaction fails a select for update at once with {@code NOWAIT}
	 */
	NOWAIT,

	/**
	 * A transaction locks the whole database when it starts, for others to write to
	 */
	DATABASE_LOCKED,

	/**
	 * The query timeout ends a query taking longer
	 */
	QUERY_TIMEOUT,

	/**
	 * The query timeout ends a wait for a lock
	 */
	LOCK_WAIT_TIMEOUT
}
