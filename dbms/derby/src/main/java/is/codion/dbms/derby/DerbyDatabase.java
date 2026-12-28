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
 * Copyright (c) 2009 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.dbms.derby;

import is.codion.common.db.database.AbstractDatabase;
import is.codion.common.db.database.GetValue;
import is.codion.common.db.database.SetValue;
import is.codion.common.db.exception.ErrorType;

import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Map;
import java.util.TimeZone;

import static java.util.Objects.requireNonNull;

/**
 * A Database implementation based on the Derby database.
 */
final class DerbyDatabase extends AbstractDatabase {

	// Derby answers a single IN list, a hundred values, from the index, and lists joined by OR by reading the table,
	// and finds a statement of 1,000 for 500 keys of two columns too complex, a condition on such keys being one
	// branch a key
	private static final int MAXIMUM_STATEMENT_PARAMETERS = 100;
	private static final String SHUTDOWN = "08006";
	private static final String STATEMENT_TIMEOUT = "XCL52";
	// the class of the sql states, not one of them
	private static final String TRANSACTION_ROLLBACK = "40";
	private static final String LOCK_TIMEOUT = "40XL1";
	private static final String DEADLOCK = "40001";
	private static final String AUTHENTICATION_FAILURE = "08004";
	private static final String TABLE_NOT_FOUND = "42X05";

	private static final String JDBC_URL_PREFIX_TCP = "jdbc:derby://";
	private static final String JDBC_URL_PREFIX_FILE = "jdbc:derby:";
	private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

	static final String AUTO_INCREMENT_QUERY = "VALUES IDENTITY_VAL_LOCAL()";

	private static final Map<Integer, GetValue<?>> GETTERS = Map.of(
					Types.DATE, new GetLocalDate(),
					Types.TIME, new GetLocalTime(),
					Types.TIMESTAMP, new GetLocalDateTime(),
					Types.TIMESTAMP_WITH_TIMEZONE, new GetOffsetDateTime());
	private static final Map<Integer, SetValue<?>> SETTERS = Map.of(
					Types.DATE, new SetLocalDate(),
					Types.TIME, new SetLocalTime(),
					Types.TIMESTAMP, new SetLocalDateTime(),
					Types.TIMESTAMP_WITH_TIMEZONE, new SetOffsetDateTime());

	DerbyDatabase(String url) {
		super(url);
	}

	@Override
	public String name() {
		String name = url();
		boolean tcp = name.startsWith(JDBC_URL_PREFIX_TCP);
		name = removeUrlPrefixOptionsAndParameters(name, JDBC_URL_PREFIX_TCP, JDBC_URL_PREFIX_FILE);
		if (tcp && name.contains("/")) {
			name = name.substring(name.indexOf('/') + 1);
		}

		return name;
	}

	@Override
	public String sequenceQuery(String sequenceName) {
		return "VALUES NEXT VALUE FOR " + requireNonNull(sequenceName);
	}

	@Override
	public String selectForUpdateClause(Lock lock) {
		return FOR_UPDATE;
	}

	@Override
	public String limitOffsetClause(@Nullable Integer limit, @Nullable Integer offset, boolean ordered) {
		return createOffsetFetchNextClause(limit, offset);
	}

	/**
	 * Derby ignores {@code NULLS FIRST} in ascending order when the rows are distinct or grouped, ordering nulls last
	 */
	@Override
	public @Nullable String nullOrderClause(boolean ascending, boolean nullsFirst) {
		return ascending && nullsFirst ? null : super.nullOrderClause(ascending, nullsFirst);
	}

	/**
	 * A lock timeout rolls the transaction back, as a deadlock does
	 */
	@Override
	public boolean transactionEnded(Connection connection, SQLException exception) {
		String sqlState = exception.getSQLState();

		return sqlState != null && sqlState.startsWith(TRANSACTION_ROLLBACK);
	}

	@Override
	public int maximumParameters() {
		return MAXIMUM_STATEMENT_PARAMETERS;
	}

	@Override
	public String autoIncrementQuery(String idSource) {
		return AUTO_INCREMENT_QUERY;
	}

	/**
	 * Derby does not support java.time, the temporal values are read via {@link Date}, {@link Time} and {@link Timestamp}.
	 * <p>A {@link Timestamp} has its fields computed in UTC, which skips no local time, where in the default time zone a
	 * local date time falling into a daylight saving gap was moved forward.
	 * <p>Derby has no type for an offset, an {@link OffsetDateTime} being kept in a {@code timestamp} as its instant in
	 * UTC, and read in UTC, the offset it was written with not kept.
	 */
	@Override
	public GetValue<?> getter(int sqlType) {
		GetValue<?> getter = GETTERS.get(sqlType);

		return getter == null ? super.getter(sqlType) : getter;
	}

	/**
	 * Derby does not support java.time, the temporal values are set via {@link Date}, {@link Time} and {@link Timestamp}.
	 */
	@Override
	public SetValue<?> setter(int sqlType) {
		SetValue<?> setter = SETTERS.get(sqlType);

		return setter == null ? super.setter(sqlType) : setter;
	}

	/**
	 * The error code is a severity, the sql state identifying the error, most being covered by the defaults
	 */
	@Override
	protected @Nullable ErrorType errorType(SQLException exception) {
		String sqlState = exception.getSQLState();
		if (sqlState == null) {
			return super.errorType(exception);
		}
		switch (sqlState) {
			case STATEMENT_TIMEOUT:
				return ErrorType.TIMEOUT;
			case LOCK_TIMEOUT:
				return ErrorType.ROW_LOCKED;
			case DEADLOCK:
				return ErrorType.DEADLOCK;
			case AUTHENTICATION_FAILURE:
				return ErrorType.AUTHENTICATION;
			case TABLE_NOT_FOUND:
				return ErrorType.TABLE_NOT_FOUND;
			default:
				return super.errorType(exception);
		}
	}

	@Override
	protected @Nullable String errorDetail(SQLException exception, ErrorType errorType) {
		String message = exception.getMessage();
		if (message == null) {
			return null;
		}
		switch (errorType) {
			case NULL_VALUE:
				// Column 'NAME'  cannot accept a NULL value.
				return between(message, "'", "'");
			case UNIQUE_CONSTRAINT:
				// ... a duplicate key value in a unique or primary key constraint or unique index identified by 'PARENT_UK' defined on 'PARENT'.
				return between(message, "identified by '", "'");
			case REFERENTIAL_INTEGRITY:
				// DELETE on table 'PARENT' caused a violation of foreign key constraint 'CHILD_FK' for key (1).
			case CHECK_CONSTRAINT:
				// The check constraint 'PARENT_CK' was violated while performing an INSERT or UPDATE on table '"APP"."PARENT"'.
				return between(message, "constraint '", "'");
			case TABLE_NOT_FOUND:
				// Table/View 'APP.NAME' does not exist.
				return between(message, "'", "'");
			default:
				return null;
		}
	}

	@Override
	protected void closeDatabase() throws SQLException {
		if (url().startsWith(JDBC_URL_PREFIX_TCP)) {
			return;// shutting down a database on a server closes it for all its clients
		}
		try {
			DriverManager.getConnection(url() + ";shutdown=true");
		}
		catch (SQLException e) {
			if (!SHUTDOWN.equals(e.getSQLState())) {
				throw e;
			}
		}
	}

	private static final class GetLocalDate implements GetValue<LocalDate> {

		@Override
		public @Nullable LocalDate get(ResultSet resultSet, int index) throws SQLException {
			Date date = resultSet.getDate(index);

			return date == null ? null : date.toLocalDate();
		}
	}

	private static final class GetLocalTime implements GetValue<LocalTime> {

		@Override
		public @Nullable LocalTime get(ResultSet resultSet, int index) throws SQLException {
			Time time = resultSet.getTime(index);

			return time == null ? null : time.toLocalTime();
		}
	}

	/**
	 * The fields of a timestamp computed in UTC, which skips no local time, where in the JVM's zone a local date and
	 * time the zone skips, in its spring change, becomes the one an hour later.
	 */
	private static final class GetLocalDateTime implements GetValue<LocalDateTime> {

		@Override
		public @Nullable LocalDateTime get(ResultSet resultSet, int index) throws SQLException {
			Timestamp timestamp = resultSet.getTimestamp(index, utc());

			return timestamp == null ? null : localDateTime(timestamp);
		}
	}

	private static final class SetLocalDate implements SetValue<LocalDate> {

		@Override
		public void set(PreparedStatement statement, int index, @Nullable LocalDate value) throws SQLException {
			statement.setDate(index, value == null ? null : Date.valueOf(value));
		}
	}

	private static final class SetLocalTime implements SetValue<LocalTime> {

		@Override
		public void set(PreparedStatement statement, int index, @Nullable LocalTime value) throws SQLException {
			statement.setTime(index, value == null ? null : Time.valueOf(value));
		}
	}

	// the fields of the timestamp computed in UTC, see GetLocalDateTime
	private static final class SetLocalDateTime implements SetValue<LocalDateTime> {

		@Override
		public void set(PreparedStatement statement, int index, @Nullable LocalDateTime value) throws SQLException {
			if (value == null) {
				statement.setTimestamp(index, null);
			}
			else {
				statement.setTimestamp(index, timestamp(value), utc());
			}
		}
	}

	/**
	 * Derby has no type for an offset, an {@link OffsetDateTime} being kept in a {@code timestamp} as its instant in UTC,
	 * the fields computed in UTC, and read in UTC.
	 */
	private static final class GetOffsetDateTime implements GetValue<OffsetDateTime> {

		@Override
		public @Nullable OffsetDateTime get(ResultSet resultSet, int index) throws SQLException {
			Timestamp timestamp = resultSet.getTimestamp(index, utc());

			return timestamp == null ? null : localDateTime(timestamp).atOffset(ZoneOffset.UTC);
		}
	}

	// the instant in UTC, see GetOffsetDateTime
	private static final class SetOffsetDateTime implements SetValue<OffsetDateTime> {

		@Override
		public void set(PreparedStatement statement, int index, @Nullable OffsetDateTime value) throws SQLException {
			if (value == null) {
				statement.setTimestamp(index, null);
			}
			else {
				statement.setTimestamp(index, timestamp(value.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime()), utc());
			}
		}
	}

	// a calendar of its own each time, a calendar being mutable and handed to the driver, a database shared between threads
	private static Calendar utc() {
		// Gregorian whatever the locale, where Calendar.getInstance() gives a Thai locale a Buddhist one, its years
		// counted from 543 BC
		return new GregorianCalendar(UTC);
	}

	/**
	 * The fields of a date and time in a Gregorian calendar, Julian before 1582, as the driver computes the fields of a
	 * timestamp, where its instant in UTC would have them in the proleptic one, a date before then stored days off.
	 * @param value the date and time
	 * @return a timestamp with the fields of the given date and time in UTC
	 */
	private static Timestamp timestamp(LocalDateTime value) {
		Calendar calendar = utc();
		calendar.clear();
		calendar.set(value.getYear(), value.getMonthValue() - 1, value.getDayOfMonth(), value.getHour(), value.getMinute(), value.getSecond());
		Timestamp timestamp = new Timestamp(calendar.getTimeInMillis());
		timestamp.setNanos(value.getNano());

		return timestamp;
	}

	/**
	 * @param timestamp the timestamp
	 * @return the date and time of the fields of the given timestamp in UTC, see {@link #timestamp(LocalDateTime)}
	 */
	private static LocalDateTime localDateTime(Timestamp timestamp) {
		Calendar calendar = utc();
		calendar.setTimeInMillis(timestamp.getTime());

		return LocalDateTime.of(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH),
						calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), calendar.get(Calendar.SECOND), timestamp.getNanos());
	}
}
