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
package is.codion.dbms.db2;

import is.codion.common.db.database.AbstractDatabase;
import is.codion.common.db.database.ClientInfo;
import is.codion.common.db.database.GetValue;
import is.codion.common.db.database.SetValue;
import is.codion.common.db.exception.ErrorType;

import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.Date;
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
import java.util.HashMap;
import java.util.Map;
import java.util.TimeZone;

import static java.util.Objects.requireNonNull;

/**
 * A Db2 database implementation.
 */
final class Db2Database extends AbstractDatabase {

	private static final int ROLLED_BACK = -911;
	private static final int UNSUCCESSFUL = -913;
	private static final String DEADLOCK_REASON = "2";
	private static final Map<Integer, ErrorType> ERROR_TYPES = new HashMap<>();
	private static final Map<Integer, GetValue<?>> GETTERS = new HashMap<>();
	private static final SetValue<LocalDate> SET_LOCAL_DATE = new SetLocalDate();
	private static final SetValue<LocalDateTime> SET_LOCAL_DATE_TIME = new SetLocalDateTime();
	private static final SetValue<OffsetDateTime> SET_OFFSET_DATE_TIME = new SetOffsetDateTime();
	private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

	static {
		// the error codes not covered by the sql state defaults
		ERROR_TYPES.put(-530, ErrorType.PARENT_MISSING);// 23503, a child row being referenced reported with 23504
		ERROR_TYPES.put(ROLLED_BACK, ErrorType.ROW_LOCKED);// rolled back due to a lock timeout, reason code 68, or a deadlock, reason code 2
		ERROR_TYPES.put(UNSUCCESSFUL, ErrorType.ROW_LOCKED);// the statement alone rolled back, with the same reason codes
		ERROR_TYPES.put(-952, ErrorType.TIMEOUT);// processing cancelled due to an interrupt
		ERROR_TYPES.put(-551, ErrorType.MISSING_PRIVILEGES);
		ERROR_TYPES.put(-30082, ErrorType.AUTHENTICATION);// security processing failed, -4214 being covered by its sql state
		ERROR_TYPES.put(-204, ErrorType.TABLE_NOT_FOUND);
		GETTERS.put(Types.DATE, new GetLocalDate());
		GETTERS.put(Types.TIME, new GetLocalTime());
		GETTERS.put(Types.TIMESTAMP, new GetLocalDateTime());
		GETTERS.put(Types.TIMESTAMP_WITH_TIMEZONE, new GetOffsetDateTime());
	}

	private static final String APPLICATION_NAME = "ApplicationName";
	private static final String MESSAGE_TOKENS = "SQLERRMC=";
	private static final String CLIENT_USER = "ClientUser";
	private static final String CLIENT_HOSTNAME = "ClientHostname";
	private static final String JDBC_URL_PREFIX = "jdbc:db2:";
	// Db2 fails on a statement of 40,000 parameters, a protocol error, and on one far smaller where it is complex, a
	// condition on keys of more than one column being one branch a key: 10,000 keys of two columns, SQLCODE -973,
	// the agent's stack exhausted
	private static final int MAXIMUM_STATEMENT_PARAMETERS = 4_000;
	// Db2 reads the whole table rather than its index for many such branches, from between fifty and a few hundred,
	// the smaller the table the fewer
	private static final int MAXIMUM_COMPOSITE_KEYS = 50;

	Db2Database(String url) {
		super(url);
	}

	@Override
	public String name() {
		// jdbc:db2://host:port/database:property=value; or jdbc:db2:database
		String name = databaseOrHost(removeUrlPrefixOptionsAndParameters(url(), JDBC_URL_PREFIX));
		int propertiesIndex = name.indexOf(':');

		return propertiesIndex == -1 ? name : name.substring(0, propertiesIndex);
	}

	@Override
	public String autoIncrementQuery(String idSource) {
		return "VALUES PREVIOUS VALUE FOR " + requireNonNull(idSource);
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
	 * An order by clause only knows the columns of the tables outside a subquery, {@code SQLCODE=-206} inside one
	 * @return false
	 */
	@Override
	public boolean ordersBySubquery() {
		return false;
	}

	/**
	 * A lock timeout reported as {@code -911} rolls the transaction back, as a deadlock does
	 */
	@Override
	public boolean transactionEnded(Connection connection, SQLException exception) {
		return exception.getErrorCode() == ROLLED_BACK;
	}

	@Override
	public int maximumParameters() {
		return MAXIMUM_STATEMENT_PARAMETERS;
	}

	@Override
	public int maximumCompositeKeys() {
		return MAXIMUM_COMPOSITE_KEYS;
	}

	@Override
	public boolean quotedGeneratedKeys() {
		return true;
	}

	/**
	 * <p>Db2 carries this better than most, the driver mapping the standard properties onto the client
	 * special registers - {@code CURRENT CLIENT_USERID}, {@code CURRENT CLIENT_APPLNAME} and
	 * {@code CURRENT CLIENT_WRKSTNNAME} - which are readable from SQL, so a trigger auditing on behalf of a
	 * shared database user can name the actual user. The driver sends them with the next request rather
	 * than on their own, so the stamp costs no round trip.
	 * <p>Verified against JCC 4.33.31 and the {@code ibmcom/db2} image, 2026-08-22.
	 */
	@Override
	public void clientInfo(Connection connection, ClientInfo clientInfo) {
		clientInfoProperty(connection, CLIENT_USER, clientInfo.user());
		clientInfoProperty(connection, APPLICATION_NAME, clientInfo.clientType());
		clientInfoProperty(connection, CLIENT_HOSTNAME, clientInfo.host().orElse(""));
	}

	/**
	 * The temporal values are read via {@link Date}, {@link Time} and {@link Timestamp}, since drivers before 12 throw
	 * a {@link NullPointerException} when reading a null value via {@code getObject(index, LocalDate.class)} and the like,
	 * jcc 11.5.9 for one.
	 */
	@Override
	public GetValue<?> getter(int sqlType) {
		GetValue<?> getter = GETTERS.get(sqlType);

		return getter == null ? super.getter(sqlType) : getter;
	}

	/**
	 * A {@link LocalDateTime} is set via {@link Timestamp}, with its fields computed in UTC, which skips no local time,
	 * where the driver computes them in the JVM's zone, a local date time falling into a daylight saving gap being
	 * moved forward. So is a {@link LocalDate}, via {@link Date}, the driver otherwise storing one from before 1582 days off.
	 * Db2 has no type for an offset, an {@link OffsetDateTime} being kept in a {@code timestamp} as its
	 * instant in UTC, and read in UTC, the offset it was written with not kept.
	 */
	@Override
	public SetValue<?> setter(int sqlType) {
		switch (sqlType) {
			case Types.DATE:
				return SET_LOCAL_DATE;
			case Types.TIMESTAMP:
				return SET_LOCAL_DATE_TIME;
			case Types.TIMESTAMP_WITH_TIMEZONE:
				return SET_OFFSET_DATE_TIME;
			default:
				return super.setter(sqlType);
		}
	}

	/**
	 * A transaction rolled back, -911, or a statement, -913, is a deadlock when the reason code, the message token, is 2,
	 * a lock timeout otherwise.
	 */
	@Override
	protected @Nullable ErrorType errorType(SQLException exception) {
		if (deadlock(exception)) {
			return ErrorType.DEADLOCK;
		}
		ErrorType errorType = ERROR_TYPES.get(exception.getErrorCode());

		return errorType == null ? super.errorType(exception) : errorType;
	}

	/**
	 * Note that the messages contain tokens only, unless the {@code retrieveMessagesFromServerOnGetMessage} driver property
	 * is enabled. The token names the constraint in case of a foreign key or check constraint violation,
	 * {@code SQLCODE=-530, SQLSTATE=23503, SQLERRMC=SCHEMA.TABLE.CONSTRAINT}, but not the column missing a value,
	 * {@code SQLCODE=-407, SQLSTATE=23502, SQLERRMC=TBSPACEID=2, TABLEID=4, COLNO=1}, for which no detail is provided.
	 */
	@Override
	protected @Nullable String errorDetail(SQLException exception, ErrorType errorType) {
		String message = exception.getMessage();
		if (message == null) {
			return null;
		}
		switch (errorType) {
			case REFERENTIAL_INTEGRITY:
			case PARENT_MISSING:
			case CHILD_EXISTS:
			case CHECK_CONSTRAINT:
				String constraint = between(message, MESSAGE_TOKENS, ",");

				return constraint == null ? null : constraint.substring(constraint.lastIndexOf('.') + 1);
			case TABLE_NOT_FOUND:
				// SQLCODE=-204, SQLSTATE=42704, SQLERRMC=SCHEMA.TABLE, DRIVER=...
				return between(message, MESSAGE_TOKENS, ",");
			default:
				return null;
		}
	}

	private static boolean deadlock(SQLException exception) {
		int errorCode = exception.getErrorCode();
		String message = exception.getMessage();

		return (errorCode == ROLLED_BACK || errorCode == UNSUCCESSFUL) && message != null
						&& DEADLOCK_REASON.equals(between(message, MESSAGE_TOKENS, ","));
	}

	private static final class GetLocalDate implements GetValue<LocalDate> {

		@Override
		public @Nullable LocalDate get(ResultSet resultSet, int index) throws SQLException {
			Date date = resultSet.getDate(index, utc());

			return date == null ? null : localDateTime(new Timestamp(date.getTime())).toLocalDate();
		}
	}

	// the fields of the date computed in UTC, see GetLocalDateTime
	private static final class SetLocalDate implements SetValue<LocalDate> {

		@Override
		public void set(PreparedStatement statement, int index, @Nullable LocalDate value) throws SQLException {
			if (value == null) {
				statement.setNull(index, Types.DATE);
			}
			else {
				statement.setDate(index, new Date(timestamp(value.atStartOfDay()).getTime()), utc());
			}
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

	// the fields of the timestamp computed in UTC, see GetLocalDateTime
	private static final class SetLocalDateTime implements SetValue<LocalDateTime> {

		@Override
		public void set(PreparedStatement statement, int index, @Nullable LocalDateTime value) throws SQLException {
			if (value == null) {
				statement.setNull(index, Types.TIMESTAMP);
			}
			else {
				statement.setTimestamp(index, timestamp(value), utc());
			}
		}
	}

	// Db2 has no type for an offset, an OffsetDateTime kept in a timestamp as its instant in UTC, and read in UTC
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
				statement.setNull(index, Types.TIMESTAMP);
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
