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
 * Copyright (c) 2010 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.dbms.mysql;

import is.codion.common.db.database.Database.Lock;
import is.codion.common.db.exception.AuthenticationException;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.QueryTimeoutException;
import is.codion.common.db.exception.ReferentialIntegrityException;
import is.codion.common.db.exception.UniqueConstraintException;

import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.util.ResourceBundle;

import static is.codion.common.db.exception.Operation.*;
import static org.junit.jupiter.api.Assertions.*;

public class MySQLDatabaseTest {

	private static final String URL = "jdbc:mysql://host:1234/sid";

	@Test
	void maximumParameters() {
		assertEquals(2_000, new MySQLDatabase(URL).maximumParameters());
	}

	@Test
	void utcSession() {
		// an instant sent and read as UTC, the session's zone UTC, unless the url names a zone setting
		String utcSession = "connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true";
		assertEquals("jdbc:mysql://host:1234/db?" + utcSession, new MySQLDatabase("jdbc:mysql://host:1234/db").url());
		assertEquals("jdbc:mysql://host:1234/db?" + utcSession, new MySQLDatabase("jdbc:mysql://host:1234/db?").url());
		assertEquals("jdbc:mysql://host:1234/db?useSSL=false&" + utcSession,
						new MySQLDatabase("jdbc:mysql://host:1234/db?useSSL=false").url());
		assertEquals("jdbc:mysql://host:1234/db?useSSL=false&" + utcSession,
						new MySQLDatabase("jdbc:mysql://host:1234/db?useSSL=false&").url());
		for (String url : new String[] {
						"jdbc:mysql://host/db?connectionTimeZone=SERVER",
						"jdbc:mysql://host/db?useSSL=false&serverTimezone=Europe/Berlin",
						"jdbc:mysql://host/db?forceConnectionTimeZoneToSession=false",
						"jdbc:mysql://host/db?preserveInstants=false",
						"jdbc:mysql://host/db?sessionVariables=time_zone='+01:00'",
						"jdbc:mysql://host/db?ConnectionTimeZone=LOCAL"}) {
			assertEquals(url, new MySQLDatabase(url).url());
		}
		// a database named for zones names no setting
		MySQLDatabase timezones = new MySQLDatabase("jdbc:mysql://host/timezones");
		assertEquals("jdbc:mysql://host/timezones?" + utcSession, timezones.url());
		assertEquals("timezones", timezones.name());
	}

	@Test
	void name() {
		MySQLDatabase database = new MySQLDatabase("jdbc:mysql://host.com:1234/dbname");
		assertEquals("dbname", database.name());
		database = new MySQLDatabase("jdbc:mysql://host.com:1234/dbname;option=true;option2=false");
		assertEquals("dbname", database.name());
		assertEquals("dbname", new MySQLDatabase("jdbc:mysql://host.com:1234/dbname?useSSL=false").name());
		assertEquals("dbname", new MySQLDatabase("jdbc:mysql://host1:1234,host2:1234/dbname").name());
		assertEquals("dbname", new MySQLDatabase("jdbc:mysql:loadbalance://host1,host2/dbname").name());
		assertEquals("dbname", new MySQLDatabase("jdbc:mysql+srv://host.com/dbname").name());
		assertEquals("host.com:1234", new MySQLDatabase("jdbc:mysql://host.com:1234/").name());
		assertEquals("host.com:1234", new MySQLDatabase("jdbc:mysql://host.com:1234").name());
	}

	@Test
	void sequenceQuery() {
		assertThrows(UnsupportedOperationException.class, () -> new MySQLDatabase(URL).sequenceQuery("seq"));
	}

	@Test
	void autoIncrementQuery() {
		MySQLDatabase db = new MySQLDatabase(URL);
		assertEquals(MySQLDatabase.AUTO_INCREMENT_QUERY, db.autoIncrementQuery(null));
	}

	@Test
	void constructorNullUrl() {
		assertThrows(NullPointerException.class, () -> new MySQLDatabase(null));
	}

	@Test
	void limitOffsetClause() {
		MySQLDatabase database = new MySQLDatabase(URL);
		assertEquals("", database.limitOffsetClause(null, null, false));
		assertEquals("LIMIT 10", database.limitOffsetClause(10, null, false));
		assertEquals("LIMIT 10 OFFSET 5", database.limitOffsetClause(10, 5, true));
		assertEquals("LIMIT 18446744073709551615 OFFSET 5", database.limitOffsetClause(null, 5, false));
	}

	@Test
	void selectForUpdateClause() {
		assertEquals("FOR UPDATE NOWAIT", new MySQLDatabase(URL).selectForUpdateClause(Lock.NOWAIT));
		assertEquals("FOR UPDATE", new MySQLDatabase(URL).selectForUpdateClause(Lock.WAIT));
	}

	@Test
	void nullOrderClause() {
		MySQLDatabase database = new MySQLDatabase(URL);
		// nulls being the lowest
		assertEquals("", database.nullOrderClause(true, true));
		assertEquals("", database.nullOrderClause(false, false));
		assertNull(database.nullOrderClause(true, false));
		assertNull(database.nullOrderClause(false, true));
	}

	@Test
	void exceptions() {
		// codes, states and messages as reported by MySQL 8.4, Connector/J 9.1
		MySQLDatabase database = new MySQLDatabase(URL);
		SQLException unique = new SQLException("Duplicate entry 'A-b' for key 'parent_uk'", "23000", 1062);
		assertInstanceOf(UniqueConstraintException.class, database.exception(unique, INSERT));
		assertEquals(message("unique_constraint") + ": 'A-b'", database.exception(unique, INSERT).getMessage());

		SQLException parentMissing = new SQLException("Cannot add or update a child row: a foreign key constraint fails "
						+ "(`db`.`child`, CONSTRAINT `child_fk` FOREIGN KEY (`parent_id`) REFERENCES `parent` (`id`))", "23000", 1452);
		assertInstanceOf(ReferentialIntegrityException.class, database.exception(parentMissing, INSERT));
		assertEquals(message("parent_missing") + ": child_fk", database.exception(parentMissing, INSERT).getMessage());
		// deleting a referenced row
		SQLException childExists = new SQLException("Cannot delete or update a parent row: a foreign key constraint fails "
						+ "(`db`.`child`, CONSTRAINT `child_fk` FOREIGN KEY (`parent_id`) REFERENCES `parent` (`id`))", "23000", 1451);
		assertInstanceOf(ReferentialIntegrityException.class, database.exception(childExists, DELETE));
		assertEquals(message("child_exists") + ": child_fk", database.exception(childExists, DELETE).getMessage());
		assertEquals(message("child_exists") + ": child_fk", database.exception(childExists, UPDATE).getMessage());

		assertEquals(message("null_value") + ": name", database.exception(
						new SQLException("Column 'name' cannot be null", "23000", 1048), INSERT).getMessage());
		assertEquals(message("null_value") + ": name", database.exception(
						new SQLException("Field 'name' doesn't have a default value", "HY000", 1364), INSERT).getMessage());
		assertEquals(message("null_value"), database.exception(new SQLException(null, "23000", 1048), INSERT).getMessage());
		assertEquals(message("check_constraint") + ": parent_ck", database.exception(new SQLException("Check constraint 'parent_ck' is violated.", "HY000", 3819), UPDATE).getMessage());
		assertEquals(message("value_too_large") + ": name", database.exception(
						new SQLException("Data too long for column 'name' at row 1", "22001", 1406), UPDATE).getMessage());
		assertEquals(message("value_too_large") + ": amount", database.exception(
						new SQLException("Out of range value for column 'amount' at row 1", "22003", 1264), UPDATE).getMessage());
		assertEquals(message("table_not_found") + ": db.missing", database.exception(
						new SQLException("Table 'db.missing' doesn't exist", "42S02", 1146), SELECT).getMessage());
		assertEquals(message("missing_privileges"), database.exception(
						new SQLException("SELECT command denied to user 'scott'@'localhost' for table 'parent'", "42000", 1142), SELECT).getMessage());
		// NOWAIT
		assertEquals(message("row_locked"), database.exception(new SQLException(
						"Statement aborted because lock(s) could not be acquired immediately and NOWAIT is set.", "HY000", 3572), SELECT).getMessage());
		assertEquals(message("row_locked"), database.exception(
						new SQLException("Lock wait timeout exceeded; try restarting transaction", "HY000", 1205), SELECT).getMessage());
		assertEquals(message("deadlock"), database.exception(
						new SQLException("Deadlock found when trying to get lock; try restarting transaction", "40001", 1213), UPDATE).getMessage());
		// the driver reports neither an error code nor a state for a query timeout
		SQLException timeout = new SQLTimeoutException("Statement cancelled due to timeout or client request");
		assertInstanceOf(QueryTimeoutException.class, database.exception(timeout, SELECT));
		assertEquals(message("timeout"), database.exception(timeout, SELECT).getMessage());
		assertInstanceOf(QueryTimeoutException.class, database.exception(
						new SQLException("Query execution was interrupted, maximum statement execution time exceeded", "HY000", 3024), SELECT));

		SQLException authentication = new SQLException("Access denied for user 'scott'@'172.17.0.1' (using password: YES)", "28000", 1045);
		assertInstanceOf(AuthenticationException.class, database.exception(authentication, OTHER));
		assertEquals(message("authentication"), database.exception(authentication, OTHER).getMessage());
		SQLException accountLocked = new SQLException("Access denied for user 'scott'@'172.17.0.1'. Account is locked.", "HY000", 3118);
		assertInstanceOf(AuthenticationException.class, database.exception(accountLocked, OTHER));
		assertEquals(message("account_locked"), database.exception(accountLocked, OTHER).getMessage());
		SQLException passwordExpired = new SQLException("Your password has expired. To log in you must change it using a client that supports expired passwords.", "S1000", 1862);
		assertInstanceOf(AuthenticationException.class, database.exception(passwordExpired, OTHER));
		assertEquals(message("password_expired"), database.exception(passwordExpired, OTHER).getMessage());

		SQLException unknown = new SQLException("You have an error in your SQL syntax", "42000", 1064);
		assertSame(DatabaseException.class, database.exception(unknown, SELECT).getClass());
		assertEquals("You have an error in your SQL syntax", database.exception(unknown, SELECT).getMessage());
	}

	// independent of the default locale
	@Test
	void tableNotFoundDetail() {
		MySQLDatabase database = new MySQLDatabase(URL);
		assertEquals(message("table_not_found") + ": probe.probe_missing", database.exception(new SQLException(
						"Table 'probe.probe_missing' doesn't exist", "42S02", 1146), SELECT).getMessage());
		assertEquals(message("table_not_found"), database.exception(new SQLException(null, "42S02", 1146), SELECT).getMessage());
	}

	private static String message(String key) {
		return ResourceBundle.getBundle(DatabaseException.class.getName()).getString(key);
	}
}