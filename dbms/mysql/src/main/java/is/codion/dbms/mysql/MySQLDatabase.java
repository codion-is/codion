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
package is.codion.dbms.mysql;

import is.codion.common.db.database.AbstractDatabase;
import is.codion.common.db.database.SetValue;
import is.codion.common.db.exception.ErrorType;

import org.jspecify.annotations.Nullable;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * A Database implementation based on the MySQL database.
 */
final class MySQLDatabase extends AbstractDatabase {

	private static final Map<Integer, ErrorType> ERROR_TYPES = new HashMap<>();

	static {
		ERROR_TYPES.put(1062, ErrorType.UNIQUE_CONSTRAINT);// duplicate entry
		ERROR_TYPES.put(1586, ErrorType.UNIQUE_CONSTRAINT);// duplicate entry, with key name
		ERROR_TYPES.put(1452, ErrorType.PARENT_MISSING);// cannot add or update a child row
		ERROR_TYPES.put(1216, ErrorType.PARENT_MISSING);// the same, without the detail
		ERROR_TYPES.put(1451, ErrorType.CHILD_EXISTS);// cannot delete or update a parent row
		ERROR_TYPES.put(1217, ErrorType.CHILD_EXISTS);// the same, without the detail
		ERROR_TYPES.put(1048, ErrorType.NULL_VALUE);// column cannot be null
		ERROR_TYPES.put(1364, ErrorType.NULL_VALUE);// field does not have a default value
		ERROR_TYPES.put(3819, ErrorType.CHECK_CONSTRAINT);
		ERROR_TYPES.put(1406, ErrorType.VALUE_TOO_LARGE);// data too long for column
		ERROR_TYPES.put(1264, ErrorType.VALUE_TOO_LARGE);// out of range value for column
		ERROR_TYPES.put(1044, ErrorType.MISSING_PRIVILEGES);// access denied to database
		ERROR_TYPES.put(1142, ErrorType.MISSING_PRIVILEGES);// command denied for table
		ERROR_TYPES.put(1143, ErrorType.MISSING_PRIVILEGES);// command denied for column
		ERROR_TYPES.put(1045, ErrorType.AUTHENTICATION);// access denied for user
		ERROR_TYPES.put(3118, ErrorType.ACCOUNT_LOCKED);
		ERROR_TYPES.put(1862, ErrorType.PASSWORD_EXPIRED);// when logging in
		ERROR_TYPES.put(1820, ErrorType.PASSWORD_EXPIRED);// when executing a statement, logging in being allowed
		ERROR_TYPES.put(1205, ErrorType.ROW_LOCKED);// lock wait timeout exceeded
		ERROR_TYPES.put(3572, ErrorType.ROW_LOCKED);// lock could not be acquired immediately and NOWAIT is set
		ERROR_TYPES.put(1213, ErrorType.DEADLOCK);// deadlock found when trying to get lock
		ERROR_TYPES.put(3024, ErrorType.TIMEOUT);// max_execution_time exceeded
		ERROR_TYPES.put(1146, ErrorType.TABLE_NOT_FOUND);
	}

	// A condition on keys of more than one column is one branch a key, tens of thousands of which take close to a
	// minute. Not fewer either, each statement being a trip to the server
	private static final int MAXIMUM_STATEMENT_PARAMETERS = 2_000;
	private static final String DUPLICATE_ENTRY = "Duplicate entry ";
	private static final String FOR_KEY = " for key";
	private static final String CONSTRAINT = "CONSTRAINT `";
	private static final String CHECK_CONSTRAINT = "Check constraint '";
	private static final String JDBC_URL_PREFIX = "jdbc:mysql://";

	/**
	 * An offset requires a limit, this being the maximum one
	 */
	private static final String NO_LIMIT = "18446744073709551615";

	static final String AUTO_INCREMENT_QUERY = "SELECT LAST_INSERT_ID() FROM DUAL";

	// An instant sent and read as UTC, in a session in UTC, every instant as written whatever the zones of the JVMs and
	// of the server, where the driver's defaults send it as the JVM's wall clock and read it in the reading JVM's zone
	private static final String UTC_SESSION = "connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true";

	private static final SetValue<OffsetDateTime> SET_OFFSET_DATE_TIME = new SetOffsetDateTime();

	MySQLDatabase(String url) {
		super(utcSession(url));
	}

	@Override
	public String name() {
		return databaseOrHost(removeUrlPrefixOptionsAndParameters(url(), JDBC_URL_PREFIX));
	}

	@Override
	public String autoIncrementQuery(String idSource) {
		return AUTO_INCREMENT_QUERY;
	}

	@Override
	public String selectForUpdateClause(Lock lock) {
		return lock == Lock.NOWAIT ? FOR_UPDATE_NOWAIT : FOR_UPDATE;
	}

	@Override
	public String limitOffsetClause(@Nullable Integer limit, @Nullable Integer offset, boolean ordered) {
		return createLimitOffsetClause(limit, offset, NO_LIMIT);
	}

	/**
	 * Nulls are lower than any value
	 */
	@Override
	public @Nullable String nullOrderClause(boolean ascending, boolean nullsFirst) {
		return ascending == nullsFirst ? "" : null;
	}

	@Override
	public int maximumParameters() {
		return MAXIMUM_STATEMENT_PARAMETERS;
	}

	/**
	 * Writes an {@link OffsetDateTime} by its instant, the driver writing one by its date and time in the zone of the JVM,
	 * so that an instant in the first of the two hours repeated when the clocks go back was stored an hour late.
	 */
	@Override
	public SetValue<?> setter(int sqlType) {
		return sqlType == Types.TIMESTAMP_WITH_TIMEZONE ? SET_OFFSET_DATE_TIME : super.setter(sqlType);
	}

	@Override
	protected @Nullable ErrorType errorType(SQLException exception) {
		ErrorType errorType = ERROR_TYPES.get(exception.getErrorCode());

		return errorType == null ? super.errorType(exception) : errorType;
	}

	@Override
	protected @Nullable String errorDetail(SQLException exception, ErrorType errorType) {
		String message = exception.getMessage();
		if (message == null) {
			return null;
		}
		switch (errorType) {
			case NULL_VALUE:
				// Column 'name' cannot be null
				// Field 'name' doesn't have a default value
			case VALUE_TOO_LARGE:
				// Data too long for column 'name' at row 1
				// Out of range value for column 'name' at row 1
				return between(message, "'", "'");
			case UNIQUE_CONSTRAINT:
				// Duplicate entry 'A-b' for key 'name'
				return between(message, DUPLICATE_ENTRY, FOR_KEY);
			case PARENT_MISSING:
			case CHILD_EXISTS:
				// Cannot add or update a child row: a foreign key constraint fails (`db`.`child`, CONSTRAINT `child_fk` FOREIGN KEY ...
				// Cannot delete or update a parent row: a foreign key constraint fails (`db`.`child`, CONSTRAINT `child_fk` FOREIGN KEY ...
				return between(message, CONSTRAINT, "`");
			case CHECK_CONSTRAINT:
				// Check constraint 'table_ck' is violated.
				return between(message, CHECK_CONSTRAINT, "'");
			case TABLE_NOT_FOUND:
				// Table 'db.name' doesn't exist
				return between(message, "'", "'");
			default:
				return null;
		}
	}

	/**
	 * @param url the url
	 * @return the url with a session in UTC added, unless its parameters name a zone setting, which are then left as they are
	 */
	private static String utcSession(String url) {
		int parameters = url.indexOf('?');
		String named = parameters < 0 ? "" : url.substring(parameters + 1).toLowerCase(Locale.ROOT);
		if (named.contains("timezone") || named.contains("time_zone") || named.contains("preserveinstants")) {
			return url;
		}
		if (parameters < 0) {
			return url + "?" + UTC_SESSION;
		}

		return url + (url.endsWith("?") || url.endsWith("&") ? "" : "&") + UTC_SESSION;
	}

	private static final class SetOffsetDateTime implements SetValue<OffsetDateTime> {

		@Override
		public void set(PreparedStatement statement, int index, @Nullable OffsetDateTime value) throws SQLException {
			if (value == null) {
				statement.setNull(index, Types.TIMESTAMP);
			}
			else {
				statement.setTimestamp(index, Timestamp.from(value.toInstant()));
			}
		}
	}
}
