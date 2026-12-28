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
package is.codion.dbms.derby;

import is.codion.common.db.database.Database.Lock;
import is.codion.common.db.database.SetValue;
import is.codion.common.db.exception.AuthenticationException;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.QueryTimeoutException;
import is.codion.common.db.exception.ReferentialIntegrityException;
import is.codion.common.db.exception.UniqueConstraintException;
import is.codion.common.utilities.proxy.ProxyBuilder;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.Time;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.TimeZone;

import static is.codion.common.db.exception.Operation.*;
import static org.junit.jupiter.api.Assertions.*;

public class DerbyDatabaseTest {

	private static final String URL = "jdbc:derby://host:1234/sid";

	@Test
	void maximumParameters() {
		assertEquals(100, new DerbyDatabase(URL).maximumParameters());
	}

	@Test
	void name() {
		DerbyDatabase database = new DerbyDatabase("jdbc:derby:C:/data/sample;option=true;option2=false");
		assertEquals("C:/data/sample", database.name());
		database = new DerbyDatabase("jdbc:derby://sample.db:1234;option=true;option2=false");
		assertEquals("sample.db:1234", database.name());
		database = new DerbyDatabase("jdbc:derby://sample.db:1234");
		assertEquals("sample.db:1234", database.name());
		database = new DerbyDatabase("jdbc:derby://sample.db:1234/dbname");
		assertEquals("dbname", database.name());
	}

	@Test
	void sequenceQuery() {
		assertEquals("VALUES NEXT VALUE FOR seq", new DerbyDatabase(URL).sequenceQuery("seq"));
		assertThrows(NullPointerException.class, () -> new DerbyDatabase(URL).sequenceQuery(null));
	}

	@Test
	void supportsNoWait() {
		DerbyDatabase db = new DerbyDatabase(URL);
		assertEquals("FOR UPDATE", db.selectForUpdateClause(Lock.NOWAIT));
		assertEquals("FOR UPDATE", db.selectForUpdateClause(Lock.WAIT));
	}

	@Test
	void autoIncrementQuery() {
		DerbyDatabase db = new DerbyDatabase(URL);
		assertEquals("VALUES IDENTITY_VAL_LOCAL()", db.autoIncrementQuery("id_source"));
	}

	@Test
	void temporalValuesViaSqlTypes() throws SQLException {
		// Derby does not support java.time
		DerbyDatabase database = new DerbyDatabase(URL);
		List<String> calls = new ArrayList<>();
		PreparedStatement statement = (PreparedStatement) Proxy.newProxyInstance(getClass().getClassLoader(),
						new Class<?>[] {PreparedStatement.class}, (proxy, method, arguments) -> {
							// a timestamp with a calendar as the fields the driver computes
							Object value = arguments.length == 3 && arguments[2] instanceof Calendar ?
											fields((Timestamp) arguments[1], (Calendar) arguments[2]) : arguments[1];
							calls.add(method.getName() + "(" + arguments[0] + ", " + value + ")");
							return null;
						});
		((SetValue<LocalDate>) database.setter(Types.DATE)).set(statement, 1, LocalDate.of(2026, 9, 26));
		((SetValue<LocalTime>) database.setter(Types.TIME)).set(statement, 2, LocalTime.of(13, 45, 30));
		((SetValue<LocalDateTime>) database.setter(Types.TIMESTAMP)).set(statement, 3, LocalDateTime.of(2026, 9, 26, 13, 45, 30, 123_456_000));
		database.setter(Types.DATE).set(statement, 4, null);
		((SetValue<Integer>) database.setter(Types.INTEGER)).set(statement, 5, 1);
		assertEquals(List.of("setDate(1, 2026-09-26)", "setTime(2, 13:45:30)", "setTimestamp(3, 2026-09-26T13:45:30.123456)",
						"setDate(4, null)", "setInt(5, 1)"), calls);

		ResultSet resultSet = ProxyBuilder.of(ResultSet.class)
						.method("getDate", int.class, parameters -> parameters.arguments().get(0).equals(1) ? Date.valueOf("2026-09-26") : null)
						.method("getTime", int.class, parameters -> Time.valueOf("13:45:30"))
						.method("getTimestamp", List.of(int.class, Calendar.class), parameters ->
										timestamp(LocalDateTime.of(2026, 9, 26, 13, 45, 30, 123_456_000), (Calendar) parameters.arguments().get(1)))
						.build();
		assertEquals(LocalDate.of(2026, 9, 26), database.getter(Types.DATE).get(resultSet, 1));
		assertNull(database.getter(Types.DATE).get(resultSet, 2));
		assertEquals(LocalTime.of(13, 45, 30), database.getter(Types.TIME).get(resultSet, 1));
		assertEquals(LocalDateTime.of(2026, 9, 26, 13, 45, 30, 123_456_000), database.getter(Types.TIMESTAMP).get(resultSet, 1));
	}

	@Test
	void offsetDateTimeInATimestamp() throws SQLException {
		// no type of its own for an offset, an instant kept in UTC in a timestamp, its fields computed in UTC, before 1582 too
		OffsetDateTime tokyo = OffsetDateTime.parse("2026-01-15T12:00:15.123456+09:00");
		OffsetDateTime berlin = OffsetDateTime.parse("1000-01-01T12:00+01:00");
		DerbyDatabase database = new DerbyDatabase(URL);
		List<LocalDateTime> stored = new ArrayList<>();
		PreparedStatement statement = ProxyBuilder.of(PreparedStatement.class)
						.method("setTimestamp", List.of(int.class, Timestamp.class, Calendar.class), parameters ->
										stored.add(fields((Timestamp) parameters.arguments().get(1), (Calendar) parameters.arguments().get(2))))
						.build();
		((SetValue<OffsetDateTime>) database.setter(Types.TIMESTAMP_WITH_TIMEZONE)).set(statement, 1, tokyo);
		((SetValue<OffsetDateTime>) database.setter(Types.TIMESTAMP_WITH_TIMEZONE)).set(statement, 1, berlin);
		assertEquals(List.of(LocalDateTime.of(2026, 1, 15, 3, 0, 15, 123_456_000), LocalDateTime.of(1000, 1, 1, 11, 0)), stored);
		ResultSet resultSet = ProxyBuilder.of(ResultSet.class)
						.method("getTimestamp", List.of(int.class, Calendar.class), parameters -> (Integer) parameters.arguments().get(0) <= stored.size() ?
										timestamp(stored.get((Integer) parameters.arguments().get(0) - 1), (Calendar) parameters.arguments().get(1)) : null)
						.build();
		assertEquals(tokyo.withOffsetSameInstant(ZoneOffset.UTC), database.getter(Types.TIMESTAMP_WITH_TIMEZONE).get(resultSet, 1));
		assertEquals(berlin.withOffsetSameInstant(ZoneOffset.UTC), database.getter(Types.TIMESTAMP_WITH_TIMEZONE).get(resultSet, 2));
		assertNull(database.getter(Types.TIMESTAMP_WITH_TIMEZONE).get(resultSet, 3));
	}

	@Test
	void localDateTimeTheJvmZoneSkips() throws SQLException {
		// Derby computes a timestamp's fields in the zone of the calendar given, the JVM's otherwise
		TimeZone timeZone = TimeZone.getDefault();
		try {
			TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
			LocalDateTime skipped = LocalDateTime.of(2026, 3, 8, 2, 30, 15, 123_456_000);
			DerbyDatabase database = new DerbyDatabase(URL);
			List<LocalDateTime> stored = new ArrayList<>();
			PreparedStatement statement = ProxyBuilder.of(PreparedStatement.class)
							.method("setTimestamp", List.of(int.class, Timestamp.class), parameters ->
											stored.add(((Timestamp) parameters.arguments().get(1)).toLocalDateTime()))
							.method("setTimestamp", List.of(int.class, Timestamp.class, Calendar.class), parameters ->
											stored.add(fields((Timestamp) parameters.arguments().get(1), (Calendar) parameters.arguments().get(2))))
							.build();
			((SetValue<LocalDateTime>) database.setter(Types.TIMESTAMP)).set(statement, 1, skipped);
			assertEquals(List.of(skipped), stored);
			ResultSet resultSet = ProxyBuilder.of(ResultSet.class)
							.method("getTimestamp", int.class, parameters -> Timestamp.valueOf(skipped))
							.method("getTimestamp", List.of(int.class, Calendar.class), parameters ->
											timestamp(skipped, (Calendar) parameters.arguments().get(1)))
							.build();
			assertEquals(skipped, database.getter(Types.TIMESTAMP).get(resultSet, 1));
		}
		finally {
			TimeZone.setDefault(timeZone);
		}
	}

	@Test
	void localDateTimeFieldsInAnyLocale() throws SQLException {
		// Derby computes a timestamp's fields with the calendar given, a Thai locale's being Buddhist, its years counted
		// from 543 BC, and a Gregorian one being Julian before 1582
		Locale locale = Locale.getDefault();
		try {
			Locale.setDefault(Locale.forLanguageTag("th-TH"));
			List<LocalDateTime> values = List.of(LocalDateTime.of(2026, 1, 15, 12, 0, 15, 123_456_000), LocalDateTime.of(1000, 1, 1, 12, 0));
			DerbyDatabase database = new DerbyDatabase(URL);
			List<LocalDateTime> stored = new ArrayList<>();
			PreparedStatement statement = ProxyBuilder.of(PreparedStatement.class)
							.method("setTimestamp", List.of(int.class, Timestamp.class, Calendar.class), parameters ->
											stored.add(fields((Timestamp) parameters.arguments().get(1), (Calendar) parameters.arguments().get(2))))
							.build();
			for (LocalDateTime value : values) {
				((SetValue<LocalDateTime>) database.setter(Types.TIMESTAMP)).set(statement, 1, value);
			}
			assertEquals(values, stored);
			// as stored, by a script for example
			ResultSet resultSet = ProxyBuilder.of(ResultSet.class)
							.method("getTimestamp", List.of(int.class, Calendar.class), parameters ->
											timestamp(values.get((Integer) parameters.arguments().get(0) - 1), (Calendar) parameters.arguments().get(1)))
							.build();
			assertEquals(values.get(0), database.getter(Types.TIMESTAMP).get(resultSet, 1));
			assertEquals(values.get(1), database.getter(Types.TIMESTAMP).get(resultSet, 2));
		}
		finally {
			Locale.setDefault(locale);
		}
	}

	// the fields as Derby computes them, with the calendar given, its zone and its kind
	static LocalDateTime fields(Timestamp timestamp, Calendar calendar) {
		Calendar fields = (Calendar) calendar.clone();
		fields.setTimeInMillis(timestamp.getTime());

		return LocalDateTime.of(fields.get(Calendar.YEAR), fields.get(Calendar.MONTH) + 1, fields.get(Calendar.DAY_OF_MONTH),
						fields.get(Calendar.HOUR_OF_DAY), fields.get(Calendar.MINUTE), fields.get(Calendar.SECOND), timestamp.getNanos());
	}

	// the timestamp of the fields as Derby computes it, with the calendar given
	static Timestamp timestamp(LocalDateTime fields, Calendar calendar) {
		Calendar time = (Calendar) calendar.clone();
		time.clear();
		time.set(fields.getYear(), fields.getMonthValue() - 1, fields.getDayOfMonth(), fields.getHour(), fields.getMinute(), fields.getSecond());
		Timestamp timestamp = new Timestamp(time.getTimeInMillis());
		timestamp.setNanos(fields.getNano());

		return timestamp;
	}

	@Test
	void constructorNullUrl() {
		assertThrows(NullPointerException.class, () -> new DerbyDatabase(null));
	}

	@Test
	void supports() {
		DerbyDatabaseFactory factory = new DerbyDatabaseFactory();
		// 10.14 and earlier
		assertTrue(factory.supports("org.apache.derby.jdbc.AutoloadedDriver"));
		assertTrue(factory.supports("org.apache.derby.jdbc.ClientDriver"));
		// 10.15 and later
		assertTrue(factory.supports("org.apache.derby.iapi.jdbc.AutoloadedDriver"));
		assertTrue(factory.supports("org.apache.derby.client.ClientAutoloadedDriver"));
		assertFalse(factory.supports("org.h2.Driver"));
	}

	@Test
	void nullOrderClause() {
		DerbyDatabase database = new DerbyDatabase(URL);
		assertNull(database.nullOrderClause(true, true));
		assertEquals("NULLS LAST", database.nullOrderClause(true, false));
		assertEquals("NULLS FIRST", database.nullOrderClause(false, true));
		assertEquals("NULLS LAST", database.nullOrderClause(false, false));
	}

	@Test
	void exceptions() {
		// states and messages as reported by Derby 10.17, the error code being a severity
		DerbyDatabase database = new DerbyDatabase(URL);
		SQLException unique = new SQLException("The statement was aborted because it would have caused a duplicate key value in a unique or "
						+ "primary key constraint or unique index identified by 'PARENT_UK' defined on 'PARENT'.", "23505", 30000);
		assertInstanceOf(UniqueConstraintException.class, database.exception(unique, INSERT));
		assertEquals(message("unique_constraint") + ": PARENT_UK", database.exception(unique, INSERT).getMessage());
		// which way is not reported, the operation deciding
		SQLException parentMissing = new SQLException("INSERT on table 'CHILD' caused a violation of foreign key constraint 'CHILD_FK' for key (99).  "
						+ "The statement has been rolled back.", "23503", 30000);
		assertInstanceOf(ReferentialIntegrityException.class, database.exception(parentMissing, INSERT));
		assertEquals(message("parent_missing") + ": CHILD_FK", database.exception(parentMissing, INSERT).getMessage());
		SQLException childExists = new SQLException("DELETE on table 'PARENT' caused a violation of foreign key constraint 'CHILD_FK' for key (1).  "
						+ "The statement has been rolled back.", "23503", 30000);
		assertInstanceOf(ReferentialIntegrityException.class, database.exception(childExists, DELETE));
		assertEquals(message("child_exists") + ": CHILD_FK", database.exception(childExists, DELETE).getMessage());
		assertEquals(message("referential_integrity") + ": CHILD_FK", database.exception(childExists, UPDATE).getMessage());
		assertEquals(message("null_value") + ": NAME", database.exception(new SQLException("Column 'NAME'  cannot accept a NULL value.", "23502", 30000), INSERT).getMessage());
		assertEquals(message("null_value"), database.exception(new SQLException(null, "23502", 30000), INSERT).getMessage());
		assertEquals(message("check_constraint") + ": PARENT_CK", database.exception(new SQLException(
						"The check constraint 'PARENT_CK' was violated while performing an INSERT or UPDATE on table '\"APP\".\"PARENT\"'.", "23513", 30000), UPDATE).getMessage());
		assertEquals(message("value_too_large"), database.exception(new SQLException(
						"A truncation error was encountered trying to shrink VARCHAR 'abcdefghijklmnop' to length 10.", "22001", 30000), UPDATE).getMessage());
		assertEquals(message("table_not_found") + ": MISSING", database.exception(new SQLException("Table/View 'MISSING' does not exist.", "42X05", 30000), SELECT).getMessage());
		assertEquals(message("row_locked"), database.exception(new SQLException("A lock could not be obtained within the time requested", "40XL1", 30000), UPDATE).getMessage());
		assertEquals(message("deadlock"), database.exception(new SQLException("A lock could not be obtained due to a deadlock, cycle of locks and waiters is: "
						+ "Lock : ROW, PARENT, (1,7) ... The selected victim is XID : 200.", "40001", 30000), UPDATE).getMessage());
		assertInstanceOf(QueryTimeoutException.class, database.exception(new SQLException("The statement has been cancelled or timed out.", "XCL52", 30000), SELECT));
		assertInstanceOf(QueryTimeoutException.class, database.exception(new SQLTimeoutException("timeout"), SELECT));
		assertInstanceOf(AuthenticationException.class, database.exception(new SQLException("Connection authentication failure occurred.  Reason: Invalid authentication..", "08004", 40000), OTHER));
		SQLException unknown = new SQLException("Syntax error: Encountered \"selec\" at line 1, column 1.", "42X01", 30000);
		assertSame(DatabaseException.class, database.exception(unknown, SELECT).getClass());
		assertEquals(unknown.getMessage(), database.exception(unknown, SELECT).getMessage());
	}

	@Test
	void transactionEnded() {
		DerbyDatabase database = new DerbyDatabase(URL);
		Connection connection = ProxyBuilder.of(Connection.class).build();
		assertTrue(database.transactionEnded(connection, new SQLException("A lock could not be obtained within the time requested", "40XL1", 30000)));
		assertTrue(database.transactionEnded(connection, new SQLException("A lock could not be obtained due to a deadlock", "40001", 30000)));
		assertFalse(database.transactionEnded(connection, new SQLException("The statement has been cancelled or timed out.", "XCL52", 20000)));
		assertFalse(database.transactionEnded(connection, new SQLException("by a procedure")));
	}

	// independent of the default locale
	@Test
	void tableNotFoundDetail() {
		DerbyDatabase database = new DerbyDatabase(URL);
		assertEquals(message("table_not_found") + ": APP.PROBE_MISSING", database.exception(new SQLException(
						"Table/View 'APP.PROBE_MISSING' does not exist.", "42X05", 30000), SELECT).getMessage());
		assertEquals(message("table_not_found"), database.exception(new SQLException(null, "42X05", 30000), SELECT).getMessage());
	}

	private static String message(String key) {
		return ResourceBundle.getBundle(DatabaseException.class.getName()).getString(key);
	}
}
