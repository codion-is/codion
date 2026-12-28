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
package is.codion.dbms.oracle;

import is.codion.common.db.database.AbstractDatabase;
import is.codion.common.db.database.ClientInfo;
import is.codion.common.db.database.SetValue;
import is.codion.common.db.exception.ErrorType;

import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.util.Objects.requireNonNull;

/**
 * A Database implementation based on the Oracle database.
 */
final class OracleDatabase extends AbstractDatabase {

	private static final String CLIENT_IDENTIFIER = "OCSID.CLIENTID";
	private static final String MODULE = "OCSID.MODULE";
	private static final Pattern DESCRIPTOR_NAME = Pattern.compile("\\(\\s*(?:SERVICE_NAME|SID)\\s*=\\s*([^)\\s]+)", Pattern.CASE_INSENSITIVE);

	// the first in parentheses with a schema, on the first line, the messages being in the language of the JVM
	private static final Pattern CONSTRAINT_NAME = Pattern.compile("^[^\\n]*?\\(([^()\\n]+\\.[^()\\n]+)\\)");
	private static final String DOCUMENTATION_LINK = "https://docs.oracle.com/error-help";
	// Oracle accepts 65,535, the time it takes to parse a statement growing with the square of their number
	// past a few thousand, to minutes at that limit, while statements with the same number share a parsed one.
	// Not fewer either: a condition on keys of two columns is one branch a key, and between a hundred and a
	// thousand branches Oracle reads the table rather than its index, which 2,000 keys a statement stay clear of
	private static final int MAXIMUM_STATEMENT_PARAMETERS = 4_000;
	private static final SetValue<Boolean> SET_BOOLEAN = new SetBoolean();
	private static final SetValue<String> SET_STRING = new SetString();
	/**
	 * The length of the longest text the driver does not divide
	 */
	private static final int MAXIMUM_STRING_LENGTH = 32_766;

	private static final Map<Integer, ErrorType> ERROR_TYPES = new HashMap<>();

	static {
		ERROR_TYPES.put(1, ErrorType.UNIQUE_CONSTRAINT);
		ERROR_TYPES.put(2291, ErrorType.PARENT_MISSING);
		ERROR_TYPES.put(2292, ErrorType.CHILD_EXISTS);
		ERROR_TYPES.put(1400, ErrorType.NULL_VALUE);// cannot insert NULL
		ERROR_TYPES.put(1407, ErrorType.NULL_VALUE);// cannot update to NULL
		ERROR_TYPES.put(2290, ErrorType.CHECK_CONSTRAINT);
		ERROR_TYPES.put(12899, ErrorType.VALUE_TOO_LARGE);// value too large for column
		ERROR_TYPES.put(1438, ErrorType.VALUE_TOO_LARGE);// value larger than specified precision
		ERROR_TYPES.put(1031, ErrorType.MISSING_PRIVILEGES);
		ERROR_TYPES.put(41900, ErrorType.MISSING_PRIVILEGES);// missing privilege on object, since Oracle 23, 1031 before it
		ERROR_TYPES.put(1045, ErrorType.MISSING_PRIVILEGES);// user lacks CREATE SESSION privilege
		ERROR_TYPES.put(1017, ErrorType.AUTHENTICATION);
		ERROR_TYPES.put(28000, ErrorType.ACCOUNT_LOCKED);
		ERROR_TYPES.put(28001, ErrorType.PASSWORD_EXPIRED);
		ERROR_TYPES.put(54, ErrorType.ROW_LOCKED);// resource busy and acquire with NOWAIT specified
		ERROR_TYPES.put(60, ErrorType.DEADLOCK);// deadlock detected while waiting for resource
		ERROR_TYPES.put(942, ErrorType.TABLE_NOT_FOUND);
	}

	OracleDatabase(String url) {
		super(url);
	}

	@Override
	public String name() {
		// what follows the @, being preceded by the driver type and optionally the credentials
		String name = url().substring(url().indexOf('@') + 1);
		if (name.startsWith("(")) {
			// (DESCRIPTION=(ADDRESS=...)(CONNECT_DATA=(SERVICE_NAME=service)))
			Matcher matcher = DESCRIPTOR_NAME.matcher(name);

			return matcher.find() ? matcher.group(1) : name;
		}
		name = removeUrlPrefixOptionsAndParameters(name);
		if (name.contains("/")) {
			// //host:port/service:server mode
			name = name.substring(name.lastIndexOf('/') + 1);

			return name.contains(":") ? name.substring(0, name.indexOf(':')) : name;
		}

		// host:port:sid or a tns alias
		return name.substring(name.lastIndexOf(':') + 1);
	}

	@Override
	public String autoIncrementQuery(String idSource) {
		return "SELECT " + requireNonNull(idSource) + ".CURRVAL FROM DUAL";
	}

	@Override
	public String sequenceQuery(String sequenceName) {
		return "SELECT " + requireNonNull(sequenceName) + ".NEXTVAL FROM DUAL";
	}

	@Override
	public String selectForUpdateClause(Lock lock) {
		return lock == Lock.NOWAIT ? FOR_UPDATE_NOWAIT : FOR_UPDATE;
	}

	@Override
	public String limitOffsetClause(@Nullable Integer limit, @Nullable Integer offset, boolean ordered) {
		return createOffsetFetchNextClause(limit, offset);
	}

	@Override
	public int maximumParameters() {
		return MAXIMUM_STATEMENT_PARAMETERS;
	}

	/**
	 * Oracle has no release savepoint statement, ojdbc throwing {@code ORA-17023: Unsupported feature: releaseSavepoint}.
	 * @return false
	 */
	@Override
	public boolean releasesSavepoints() {
		return false;
	}

	@Override
	public boolean quotedGeneratedKeys() {
		return true;
	}

	/**
	 * Boolean nulls are bound as {@link Types#BIT}, since drivers before 23 do not support {@link Types#BOOLEAN},
	 * ojdbc11 21.9 failing with {@code Invalid column type: 16}.
	 * <p>A text longer than 32,766 chars is bound by {@link PreparedStatement#setNString(int, String)}, the driver otherwise
	 * sending it 8,192 chars at a time, replacing a character of two chars divided between two of those, an emoji for example.
	 */
	@Override
	public SetValue<?> setter(int sqlType) {
		switch (sqlType) {
			case Types.BOOLEAN:
				return SET_BOOLEAN;
			case Types.VARCHAR:
				return SET_STRING;
			default:
				return super.setter(sqlType);
		}
	}

	/**
	 * A query timeout is reported as {@code ORA-01013: user requested cancel of current operation},
	 * which is not mapped, the driver throwing a {@link java.sql.SQLTimeoutException} for a timeout only.
	 */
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
				// ORA-01400: cannot insert NULL into ("SCHEMA"."TABLE"."COLUMN")
				// ORA-01407: cannot update ("SCHEMA"."TABLE"."COLUMN") to NULL
				return lastQuoted(message);
			case VALUE_TOO_LARGE:
				// ORA-12899: value too large for column "SCHEMA"."TABLE"."COLUMN" (actual: 16, maximum: 10)
				return lastQuoted(message);
			case UNIQUE_CONSTRAINT:
				// ORA-00001: unique constraint (SCHEMA.CONSTRAINT) violated
			case PARENT_MISSING:
				// ORA-02291: integrity constraint (SCHEMA.CONSTRAINT) violated - parent key not found
			case CHILD_EXISTS:
				// ORA-02292: integrity constraint (SCHEMA.CONSTRAINT) violated - child record found
			case CHECK_CONSTRAINT:
				// ORA-02290: check constraint (SCHEMA.CONSTRAINT) violated
				return constraint(message);
			case TABLE_NOT_FOUND:
				// ORA-00942: table or view "SCHEMA"."TABLE" does not exist, since Oracle 23
				// ORA-00942: table or view does not exist, before it
				return quotedName(message);
			default:
				return null;
		}
	}

	/**
	 * The driver appends a link to the documentation of the error in question
	 */
	@Override
	protected @Nullable String message(SQLException exception) {
		String message = exception.getMessage();
		if (message == null) {
			return null;
		}
		int linkIndex = message.indexOf(DOCUMENTATION_LINK);

		return linkIndex == -1 ? message : message.substring(0, linkIndex).trim();
	}

	/**
	 * <p>The client identifier is what auditing reads, via
	 * {@code SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER')}, and it shows up in {@code V$SESSION.CLIENT_IDENTIFIER}
	 * along with the module. The host needs no stamping, the driver reporting it as {@code V$SESSION.MACHINE}.
	 * <p>The driver rejects the standard JDBC property names outright, with {@code ORA-17253}, and declares
	 * none of its own, so these {@code OCSID} names are the only way in. It sends them with the next
	 * statement rather than on their own, so the stamp costs no round trip.
	 * <p>Verified against ojdbc11 23.7.0.25.01 and the {@code gvenzl/oracle-xe} image, 2026-08-22.
	 */
	@Override
	public void clientInfo(Connection connection, ClientInfo clientInfo) {
		clientInfoProperty(connection, CLIENT_IDENTIFIER, clientInfo.user());
		clientInfoProperty(connection, MODULE, clientInfo.clientType());
	}

	/**
	 * @return the name of the constraint in parentheses, without its schema, null if not found
	 */
	private static @Nullable String constraint(String message) {
		Matcher matcher = CONSTRAINT_NAME.matcher(message);
		if (!matcher.find()) {
			return null;
		}
		String constraint = matcher.group(1);

		return constraint.substring(constraint.lastIndexOf('.') + 1);
	}

	private static final class SetString implements SetValue<String> {

		@Override
		public void set(PreparedStatement statement, int index, @Nullable String value) throws SQLException {
			if (value == null) {
				statement.setNull(index, Types.VARCHAR);
			}
			else if (value.length() > MAXIMUM_STRING_LENGTH) {
				statement.setNString(index, value);
			}
			else {
				statement.setString(index, value);
			}
		}
	}

	private static final class SetBoolean implements SetValue<Boolean> {

		@Override
		public void set(PreparedStatement statement, int index, @Nullable Boolean value) throws SQLException {
			if (value == null) {
				statement.setNull(index, Types.BIT);
			}
			else {
				statement.setBoolean(index, value);
			}
		}
	}

	// "SCHEMA"."TABLE" as SCHEMA.TABLE, from the first quote to the last, null if not quoted
	private static @Nullable String quotedName(String message) {
		int beginIndex = message.indexOf('"');
		int endIndex = message.lastIndexOf('"');
		if (beginIndex == -1 || endIndex <= beginIndex) {
			return null;
		}

		return message.substring(beginIndex + 1, endIndex).replace("\".\"", ".");
	}

	/**
	 * @return the last quoted text, the column of {@code "SCHEMA"."TABLE"."COLUMN"}, null if not found
	 */
	private static @Nullable String lastQuoted(String message) {
		int endIndex = message.lastIndexOf('"');
		if (endIndex == -1) {
			return null;
		}
		int beginIndex = message.lastIndexOf('"', endIndex - 1);

		return beginIndex == -1 ? null : message.substring(beginIndex + 1, endIndex);
	}
}
