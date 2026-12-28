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
package is.codion.dbms.hsqldb;

import is.codion.common.db.database.AbstractDatabase;
import is.codion.common.db.database.SetValue;
import is.codion.common.db.exception.ErrorType;

import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;
import java.util.Locale;

import static is.codion.common.utilities.user.User.user;
import static java.util.Objects.requireNonNull;

/**
 * A Database implementation based on the HSQL database.
 */
final class HSQLDatabase extends AbstractDatabase {

	// HSQLDB fails on a statement of 20,000 for 10,000 keys of two columns, a condition on such keys being one
	// branch a key, and is faster with fewer
	private static final int MAXIMUM_STATEMENT_PARAMETERS = 1_000;
	private static final String JDBC_URL_PREFIX = "jdbc:hsqldb:";
	private static final String JDBC_URL_PREFIX_MEM = "jdbc:hsqldb:mem:";
	private static final String JDBC_URL_PREFIX_FILE = "jdbc:hsqldb:file:";
	private static final String JDBC_URL_PREFIX_RES = "jdbc:hsqldb:res:";
	private static final String[] JDBC_URL_PREFIXES_SERVER = {"jdbc:hsqldb:hsql:", "jdbc:hsqldb:hsqls:", "jdbc:hsqldb:http:", "jdbc:hsqldb:https:"};
	private static final String COLUMN = "column: ";
	private static final String IN_STATEMENT = " in statement [";
	private static final int FOREIGN_KEY_NO_PARENT = -177;
	private static final int USER_NOT_FOUND = -4001;
	private static final int SERIALIZATION_FAILURE = -4861;
	private static final int STATEMENT_TIMEOUT = -4872;
	private static final String SHUTDOWN = "SHUTDOWN";
	private static final String SYSADMIN_USERNAME = "sa";

	private static final LocalDate GREGORIAN_CALENDAR = LocalDate.of(1582, 10, 15);
	private static final SetValue<LocalDate> SET_LOCAL_DATE = new SetTemporal<>(Types.DATE, "uuuu-MM-dd");
	private static final SetValue<LocalDateTime> SET_LOCAL_DATE_TIME = new SetTemporal<>(Types.TIMESTAMP, "uuuu-MM-dd HH:mm:ss.SSSSSSSSS");
	private static final SetValue<OffsetDateTime> SET_OFFSET_DATE_TIME = new SetTemporal<>(Types.TIMESTAMP_WITH_TIMEZONE, "uuuu-MM-dd HH:mm:ss.SSSSSSSSSxxx");

	static final String AUTO_INCREMENT_QUERY = "CALL IDENTITY()";
	static final String SEQUENCE_VALUE_QUERY = "CALL NEXT VALUE FOR ";

	HSQLDatabase(String url) {
		super(url);
	}

	@Override
	public String name() {
		String name = removeUrlPrefixOptionsAndParameters(url(), JDBC_URL_PREFIX_FILE, JDBC_URL_PREFIX_MEM,
						JDBC_URL_PREFIX_RES, JDBC_URL_PREFIX);

		return name.isEmpty() ? "private" : name;
	}

	@Override
	public String selectForUpdateClause(Lock lock) {
		return FOR_UPDATE;
	}

	@Override
	public String limitOffsetClause(@Nullable Integer limit, @Nullable Integer offset, boolean ordered) {
		return createLimitOffsetClause(limit, offset);
	}

	@Override
	public int maximumParameters() {
		return MAXIMUM_STATEMENT_PARAMETERS;
	}

	@Override
	public String autoIncrementQuery(String idSource) {
		return AUTO_INCREMENT_QUERY;
	}

	@Override
	public String sequenceQuery(String sequenceName) {
		return SEQUENCE_VALUE_QUERY + requireNonNull(sequenceName);
	}

	/**
	 * A date from before the Gregorian calendar, with or without a time, is bound as its text, the driver otherwise
	 * storing it days off, 1500-06-15 as 1500-06-05.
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
	 * The sql state defaults cover all but which way a foreign key is violated, an unknown user, a deadlock and a timeout
	 */
	@Override
	protected @Nullable ErrorType errorType(SQLException exception) {
		switch (exception.getErrorCode()) {
			case FOREIGN_KEY_NO_PARENT:
				return ErrorType.PARENT_MISSING;
			case USER_NOT_FOUND:
				return ErrorType.AUTHENTICATION;
			case SERIALIZATION_FAILURE:
				// reported for a deadlock, and for a serializable transaction's conflict in MVCC mode
				return ErrorType.DEADLOCK;
			case STATEMENT_TIMEOUT:
				// not a SQLTimeoutException, but a SQLTransactionRollbackException, although the transaction is not rolled back
				return ErrorType.TIMEOUT;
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
				// integrity constraint violation: NOT NULL check constraint ; SYS_CT_10093 table: PARENT column: NAME
				int columnIndex = message.indexOf(COLUMN);

				return columnIndex == -1 ? null : message.substring(columnIndex + COLUMN.length()).trim();
			case UNIQUE_CONSTRAINT:
				// integrity constraint violation: unique constraint or index violation ; PARENT_UK table: PARENT
			case PARENT_MISSING:
				// integrity constraint violation: foreign key no parent ; CHILD_FK table: CHILD value: 99
			case CHILD_EXISTS:
				// integrity constraint violation: foreign key no action ; CHILD_FK table: CHILD
			case CHECK_CONSTRAINT:
				// integrity constraint violation: check constraint ; PARENT_CK table: PARENT
				return between(message, " ; ", " table:");
			default:
				return null;
		}
	}

	/**
	 * The statement is appended to the message when it can not be prepared
	 */
	@Override
	protected @Nullable String message(SQLException exception) {
		String message = exception.getMessage();
		if (message == null) {
			return null;
		}
		int statementIndex = message.indexOf(IN_STATEMENT);

		return statementIndex == -1 ? message : message.substring(0, statementIndex);
	}

	@Override
	protected void closeDatabase() throws SQLException {
		for (String serverPrefix : JDBC_URL_PREFIXES_SERVER) {
			if (url().regionMatches(true, 0, serverPrefix, 0, serverPrefix.length())) {
				return;// shutting down a database on a server closes it for all its clients
			}
		}
		try (Connection connection = createConnection(user(SYSADMIN_USERNAME));
				 Statement statement = connection.createStatement()) {
			statement.execute(SHUTDOWN);
		}
	}

	private static final class SetTemporal<T extends TemporalAccessor> implements SetValue<T> {

		private final int sqlType;
		private final DateTimeFormatter formatter;

		private SetTemporal(int sqlType, String pattern) {
			this.sqlType = sqlType;
			this.formatter = DateTimeFormatter.ofPattern(pattern, Locale.ROOT);
		}

		@Override
		public void set(PreparedStatement statement, int index, @Nullable T value) throws SQLException {
			if (value == null) {
				statement.setNull(index, sqlType);
			}
			else if (LocalDate.from(value).isBefore(GREGORIAN_CALENDAR)) {
				statement.setString(index, formatter.format(value));
			}
			else {
				statement.setObject(index, value);
			}
		}
	}
}