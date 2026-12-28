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
 * Copyright (c) 2022 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.dbms.db2;

import is.codion.common.db.database.SetValue;
import is.codion.common.db.exception.AuthenticationException;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.QueryTimeoutException;
import is.codion.common.db.exception.ReferentialIntegrityException;
import is.codion.common.db.exception.UniqueConstraintException;
import is.codion.common.utilities.proxy.ProxyBuilder;
import is.codion.common.utilities.proxy.ProxyBuilder.ProxyMethod;

import org.junit.jupiter.api.Test;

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
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.TimeZone;

import static is.codion.common.db.exception.Operation.*;
import static org.junit.jupiter.api.Assertions.*;

public class Db2DatabaseTest {

	private static final String URL = "jdbc:db2://server:6789/database";

	@Test
	void name() {
		Db2Database database = new Db2Database(URL);
		assertEquals("database", database.name());
		database = new Db2Database(URL + ";options");
		assertEquals("database", database.name());
		assertEquals("database", new Db2Database("jdbc:db2://server:6789/database:user=scott;password=tiger;").name());
		assertEquals("database", new Db2Database("jdbc:db2://server:6789/database:retrieveMessagesFromServerOnGetMessage=true;").name());
		assertEquals("database", new Db2Database("jdbc:db2:database").name());
	}

	@Test
	void autoIncrementQuery() {
		Db2Database database = new Db2Database("test");
		assertEquals("VALUES PREVIOUS VALUE FOR seq", database.autoIncrementQuery("seq"));
	}

	@Test
	void maximumParameters() {
		// Db2 fails on a statement of 40,000 parameters, and of 20,000 for 10,000 keys of two columns, too complex
		assertEquals(4_000, new Db2Database(URL).maximumParameters());
	}

	@Test
	void quotedGeneratedKeys() {
		assertTrue(new Db2Database(URL).quotedGeneratedKeys());
	}

	@Test
	void maximumCompositeKeys() {
		assertEquals(50, new Db2Database(URL).maximumCompositeKeys());
	}

	@Test
	void sequenceSQLNullSequence() {
		assertThrows(NullPointerException.class, () -> new Db2Database(URL).sequenceQuery(null));
	}

	@Test
	void sequenceQuery() {
		assertEquals("VALUES NEXT VALUE FOR seq", new Db2Database(URL).sequenceQuery("seq"));
	}

	@Test
	void autoIncrementQueryNullIdSource() {
		assertThrows(NullPointerException.class, () -> new Db2Database(URL).autoIncrementQuery(null));
	}

	@Test
	void temporalValuesViaSqlTypes() throws SQLException {
		// drivers before 12 throw a NullPointerException from getObject(index, LocalDate.class) for a null value
		Db2Database database = new Db2Database(URL);
		ResultSet resultSet = ProxyBuilder.of(ResultSet.class)
						.method("getDate", List.of(int.class, Calendar.class), parameters -> parameters.arguments().get(0).equals(1) ?
										new Date(timestamp(LocalDate.of(2026, 9, 26).atStartOfDay(), (Calendar) parameters.arguments().get(1)).getTime()) : null)
						.method("getTime", int.class, atIndexOne(Time.valueOf("13:45:30")))
						.method("getTimestamp", List.of(int.class, Calendar.class), parameters -> parameters.arguments().get(0).equals(1) ?
										timestamp(LocalDateTime.of(2026, 9, 26, 13, 45, 30, 123_456_000), (Calendar) parameters.arguments().get(1)) : null)
						.build();
		assertEquals(LocalDate.of(2026, 9, 26), database.getter(Types.DATE).get(resultSet, 1));
		assertEquals(LocalTime.of(13, 45, 30), database.getter(Types.TIME).get(resultSet, 1));
		assertEquals(LocalDateTime.of(2026, 9, 26, 13, 45, 30, 123_456_000), database.getter(Types.TIMESTAMP).get(resultSet, 1));
		assertNull(database.getter(Types.DATE).get(resultSet, 2));
		assertNull(database.getter(Types.TIME).get(resultSet, 2));
		assertNull(database.getter(Types.TIMESTAMP).get(resultSet, 2));
	}

	@Test
	void localDates() throws SQLException {
		// the driver computes a date's fields in the zone of the calendar given, Samoa skipping one of these days,
		// and with a Gregorian calendar, Julian before 1582
		TimeZone timeZone = TimeZone.getDefault();
		try {
			TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Apia"));
			List<LocalDate> dates = List.of(LocalDate.of(2026, 9, 26), LocalDate.of(2011, 12, 30), LocalDate.of(1582, 10, 4), LocalDate.of(1500, 6, 15));
			SetValue<LocalDate> setter = (SetValue<LocalDate>) new Db2Database(URL).setter(Types.DATE);
			List<LocalDate> stored = new ArrayList<>();
			PreparedStatement statement = ProxyBuilder.of(PreparedStatement.class)
							.method("setDate", List.of(int.class, Date.class, Calendar.class), parameters ->
											stored.add(fields(new Timestamp(((Date) parameters.arguments().get(1)).getTime()), (Calendar) parameters.arguments().get(2)).toLocalDate()))
							.method("setNull", List.of(int.class, int.class), parameters -> {
								assertEquals(Types.DATE, parameters.arguments().get(1));
								return stored.add(null);
							})
							.build();
			for (LocalDate date : dates) {
				setter.set(statement, 1, date);
			}
			assertEquals(dates, stored);
			setter.set(statement, 1, null);
			assertNull(stored.get(dates.size()));
			ResultSet resultSet = ProxyBuilder.of(ResultSet.class)
							.method("getDate", List.of(int.class, Calendar.class), parameters -> new Date(timestamp(
											dates.get((Integer) parameters.arguments().get(0) - 1).atStartOfDay(), (Calendar) parameters.arguments().get(1)).getTime()))
							.build();
			for (int i = 0; i < dates.size(); i++) {
				assertEquals(dates.get(i), new Db2Database(URL).getter(Types.DATE).get(resultSet, i + 1));
			}
		}
		finally {
			TimeZone.setDefault(timeZone);
		}
	}

	@Test
	void offsetDateTimeInATimestamp() throws SQLException {
		// no type of its own for an offset, an instant kept in UTC in a timestamp, its fields computed in UTC, before 1582 too
		OffsetDateTime tokyo = OffsetDateTime.parse("2026-01-15T12:00:15.123456+09:00");
		OffsetDateTime berlin = OffsetDateTime.parse("1000-01-01T12:00+01:00");
		Db2Database database = new Db2Database(URL);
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
		// the driver computes a timestamp's fields in the zone of the calendar given, the JVM's otherwise
		TimeZone timeZone = TimeZone.getDefault();
		try {
			TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
			LocalDateTime skipped = LocalDateTime.of(2026, 3, 8, 2, 30, 15, 123_456_000);
			Db2Database database = new Db2Database(URL);
			List<LocalDateTime> stored = new ArrayList<>();
			PreparedStatement statement = ProxyBuilder.of(PreparedStatement.class)
							.method("setObject", List.of(int.class, Object.class), parameters ->
											stored.add(Timestamp.valueOf((LocalDateTime) parameters.arguments().get(1)).toLocalDateTime()))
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
		// the driver computes a timestamp's fields with a Gregorian calendar of its own, in the zone of the calendar given,
		// Julian before 1582, whatever the calendar's kind, a Thai locale's being Buddhist
		Locale locale = Locale.getDefault();
		try {
			Locale.setDefault(Locale.forLanguageTag("th-TH"));
			List<LocalDateTime> values = List.of(LocalDateTime.of(2026, 1, 15, 12, 0, 15, 123_456_000), LocalDateTime.of(1000, 1, 1, 12, 0));
			Db2Database database = new Db2Database(URL);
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

	// the fields as the driver computes them, with a Gregorian calendar in the zone of the calendar given
	private static LocalDateTime fields(Timestamp timestamp, Calendar calendar) {
		Calendar fields = new GregorianCalendar(calendar.getTimeZone());
		fields.setTimeInMillis(timestamp.getTime());

		return LocalDateTime.of(fields.get(Calendar.YEAR), fields.get(Calendar.MONTH) + 1, fields.get(Calendar.DAY_OF_MONTH),
						fields.get(Calendar.HOUR_OF_DAY), fields.get(Calendar.MINUTE), fields.get(Calendar.SECOND), timestamp.getNanos());
	}

	// the timestamp of the fields as the driver computes it, with a Gregorian calendar in the zone of the calendar given
	private static Timestamp timestamp(LocalDateTime fields, Calendar calendar) {
		Calendar time = new GregorianCalendar(calendar.getTimeZone());
		time.clear();
		time.set(fields.getYear(), fields.getMonthValue() - 1, fields.getDayOfMonth(), fields.getHour(), fields.getMinute(), fields.getSecond());
		Timestamp timestamp = new Timestamp(time.getTimeInMillis());
		timestamp.setNanos(fields.getNano());

		return timestamp;
	}

	private static ProxyMethod<ResultSet> atIndexOne(Object value) {
		return parameters -> parameters.arguments().get(0).equals(1) ? value : null;
	}

	@Test
	void constructorNullUrl() {
		assertThrows(NullPointerException.class, () -> new Db2Database(null));
	}

	@Test
	void limitOffsetClause() {
		Db2Database database = new Db2Database(URL);
		assertEquals("", database.limitOffsetClause(null, null, false));
		assertEquals("FETCH NEXT 10 ROWS ONLY", database.limitOffsetClause(10, null, false));
		assertEquals("OFFSET 5 ROWS", database.limitOffsetClause(null, 5, false));
		assertEquals("OFFSET 5 ROWS FETCH NEXT 10 ROWS ONLY", database.limitOffsetClause(10, 5, true));
	}

	@Test
	void exceptions() {
		// codes and states as reported by Db2 11.5.8, JCC 4.33
		Db2Database database = new Db2Database(URL);
		SQLException unique = exception(-803, "23505", "2;DB2INST1.PARENT");
		assertInstanceOf(UniqueConstraintException.class, database.exception(unique, INSERT));
		assertEquals(message("unique_constraint"), database.exception(unique, INSERT).getMessage());

		SQLException parentMissing = exception(-530, "23503", "DB2INST1.CHILD.CHILD_FK");
		assertInstanceOf(ReferentialIntegrityException.class, database.exception(parentMissing, UPDATE));
		assertEquals(message("parent_missing") + ": CHILD_FK", database.exception(parentMissing, UPDATE).getMessage());
		SQLException childExists = exception(-532, "23504", "DB2INST1.CHILD.CHILD_FK");
		assertInstanceOf(ReferentialIntegrityException.class, database.exception(childExists, DELETE));
		assertEquals(message("child_exists") + ": CHILD_FK", database.exception(childExists, DELETE).getMessage());
		// updating a referenced key
		SQLException referencedKey = exception(-531, "23504", "DB2INST1.CHILD.CHILD_FK");
		assertInstanceOf(ReferentialIntegrityException.class, database.exception(referencedKey, UPDATE));
		assertEquals(message("child_exists") + ": CHILD_FK", database.exception(referencedKey, UPDATE).getMessage());

		assertEquals(message("null_value"), database.exception(exception(-407, "23502", "TBSPACEID=2, TABLEID=4, COLNO=1"), INSERT).getMessage());
		assertEquals(message("check_constraint") + ": PARENT_CK", database.exception(exception(-545, "23513", "DB2INST1.PARENT.PARENT_CK"), UPDATE).getMessage());
		assertEquals(message("value_too_large"), database.exception(exception(-433, "22001", "abcdefghijklmnop"), UPDATE).getMessage());
		assertEquals(message("value_too_large"), database.exception(exception(-413, "22003", "null"), UPDATE).getMessage());
		assertEquals(message("table_not_found") + ": DB2INST1.MISSING", database.exception(exception(-204, "42704", "DB2INST1.MISSING"), SELECT).getMessage());
		assertEquals(message("missing_privileges"), database.exception(exception(-551, "42501", "SCOTT;SELECT;DB2INST1.PARENT"), SELECT).getMessage());
		// a lock timeout, reason code 68, or a deadlock, reason code 2, no longer a query timeout
		assertSame(DatabaseException.class, database.exception(exception(-911, "40001", "68"), UPDATE).getClass());
		assertEquals(message("row_locked"), database.exception(exception(-911, "40001", "68"), UPDATE).getMessage());
		assertEquals(message("row_locked"), database.exception(exception(-913, "57033", "68"), UPDATE).getMessage());
		assertSame(DatabaseException.class, database.exception(exception(-911, "40001", "2"), UPDATE).getClass());
		assertEquals(message("deadlock"), database.exception(exception(-911, "40001", "2"), UPDATE).getMessage());
		assertEquals(message("deadlock"), database.exception(exception(-913, "57033", "2"), UPDATE).getMessage());
		assertInstanceOf(QueryTimeoutException.class, database.exception(exception(-952, "57014", "null"), SELECT));
		assertInstanceOf(QueryTimeoutException.class, database.exception(new SQLTimeoutException("timeout"), SELECT));

		SQLException authentication = new SQLException("[jcc][t4][2013][11249][4.33.31] Connection authorization failure occurred.  "
						+ "Reason: User ID or Password invalid. ERRORCODE=-4214, SQLSTATE=28000", "28000", -4214);
		assertInstanceOf(AuthenticationException.class, database.exception(authentication, OTHER));
		assertEquals(message("authentication"), database.exception(authentication, OTHER).getMessage());

		SQLException unknown = exception(-104, "42601", "END-OF-STATEMENT");
		assertSame(DatabaseException.class, database.exception(unknown, SELECT).getClass());
		assertEquals(unknown.getMessage(), database.exception(unknown, SELECT).getMessage());
	}

	@Test
	void transactionEnded() {
		Db2Database database = new Db2Database(URL);
		Connection connection = ProxyBuilder.of(Connection.class).build();
		// rolled back, for a lock timeout as well as a deadlock
		assertTrue(database.transactionEnded(connection, exception(-911, "40001", "68")));
		assertTrue(database.transactionEnded(connection, exception(-911, "40001", "2")));
		// the statement alone
		assertFalse(database.transactionEnded(connection, exception(-913, "57033", "68")));
		assertFalse(database.transactionEnded(connection, exception(-803, "23505", "1")));
	}

	private static SQLException exception(int sqlCode, String sqlState, String tokens) {
		return new SQLException("DB2 SQL Error: SQLCODE=" + sqlCode + ", SQLSTATE=" + sqlState + ", SQLERRMC=" + tokens + ", DRIVER=4.33.31", sqlState, sqlCode);
	}

	// independent of the default locale
	@Test
	void tableNotFoundDetail() {
		Db2Database database = new Db2Database(URL);
		assertEquals(message("table_not_found") + ": DB2INST1.PROBE_MISSING",
						database.exception(exception(-204, "42704", "DB2INST1.PROBE_MISSING"), SELECT).getMessage());
		assertEquals(message("table_not_found"), database.exception(new SQLException(null, "42704", -204), SELECT).getMessage());
	}

	private static String message(String key) {
		return ResourceBundle.getBundle(DatabaseException.class.getName()).getString(key);
	}
}
