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
 * Copyright (c) 2018 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.dbms.sqlite;

import is.codion.common.db.database.AbstractDatabase;
import is.codion.common.db.database.GetValue;
import is.codion.common.db.database.SetValue;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.ErrorType;
import is.codion.common.db.exception.Operation;

import org.jspecify.annotations.Nullable;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.time.chrono.IsoChronology;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

import static java.util.Collections.emptyList;

/**
 * A SQLite embedded database implementation, quite experimental, based on the xerial/sqlite-jdbc driver.
 */
final class SQLiteDatabase extends AbstractDatabase {

	private static final Set<String> INITIALIZED_DATABASES = new HashSet<>();
	private static final InitScripts INIT_SCRIPTS = new SQLiteInitScripts(false);

	private static final String AUTO_INCREMENT_QUERY = "SELECT LAST_INSERT_ROWID()";
	private static final String DEFAULT_VALUES = "DEFAULT VALUES";
	// SQLite refuses an expression deeper than 1,000, a condition on keys of more than one column being one branch a key
	private static final int MAXIMUM_STATEMENT_PARAMETERS = 1_000;
	// SQLite's own format, as its date and time functions write it, a fraction of a second only where there is one,
	// to the microsecond, what is past it left out
	private static final int FRACTION_DIGITS = 6;
	private static final DateTimeFormatter TIME_FORMAT = new DateTimeFormatterBuilder()
					.appendPattern("HH:mm:ss")
					.appendFraction(ChronoField.NANO_OF_SECOND, 0, FRACTION_DIGITS, true)
					.toFormatter();
	private static final DateTimeFormatter DATE_TIME_FORMAT = new DateTimeFormatterBuilder()
					.append(DateTimeFormatter.ISO_LOCAL_DATE)
					.appendLiteral(' ')
					.append(TIME_FORMAT)
					.toFormatter();
	// SQLite's own format followed by the offset, which its date and time functions understand, none for UTC, as they
	// write it, current_timestamp and current_time for example
	private static final DateTimeFormatter OFFSET_DATE_TIME_TEXT = new DateTimeFormatterBuilder()
					.append(DATE_TIME_FORMAT)
					.appendOffset("+HH:MM:ss", "")
					.toFormatter();
	private static final DateTimeFormatter OFFSET_TIME_TEXT = new DateTimeFormatterBuilder()
					.append(TIME_FORMAT)
					.appendOffset("+HH:MM:ss", "")
					.toFormatter();
	// That, or ISO text, as the driver stored offset values before, UTC where the text has no offset, as SQLite's date
	// and time functions mean it
	private static final DateTimeFormatter OFFSET_DATE_TIME_FORMAT = offsetFormat(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
	private static final DateTimeFormatter OFFSET_TIME_FORMAT = offsetFormat(DateTimeFormatter.ISO_LOCAL_TIME);
	private static final SetValue<LocalDate> SET_LOCAL_DATE = new SetTemporal<>(Types.DATE, DateTimeFormatter.ISO_LOCAL_DATE, date -> date);
	private static final SetValue<LocalTime> SET_LOCAL_TIME = new SetTemporal<>(Types.TIME, TIME_FORMAT,
					time -> time.truncatedTo(ChronoUnit.MICROS));
	private static final SetValue<LocalDateTime> SET_LOCAL_DATE_TIME = new SetTemporal<>(Types.TIMESTAMP, DATE_TIME_FORMAT,
					dateTime -> dateTime.truncatedTo(ChronoUnit.MICROS));
	private static final SetValue<OffsetDateTime> SET_OFFSET_DATE_TIME = new SetTemporal<>(Types.TIMESTAMP_WITH_TIMEZONE,
					OFFSET_DATE_TIME_TEXT, dateTime -> dateTime.truncatedTo(ChronoUnit.MICROS));
	// in UTC, every value then written in one offset, the text of each ordering as the instants do
	private static final SetValue<OffsetDateTime> SET_OFFSET_DATE_TIME_UTC = new SetTemporal<>(Types.TIMESTAMP_WITH_TIMEZONE,
					OFFSET_DATE_TIME_TEXT, dateTime -> dateTime.truncatedTo(ChronoUnit.MICROS).withOffsetSameInstant(ZoneOffset.UTC));
	private static final SetValue<OffsetTime> SET_OFFSET_TIME = new SetTemporal<>(Types.TIME_WITH_TIMEZONE,
					OFFSET_TIME_TEXT, time -> time.truncatedTo(ChronoUnit.MICROS));
	private static final GetValue<BigDecimal> GET_BIG_DECIMAL = new GetBigDecimal();
	private static final GetValue<LocalDate> GET_LOCAL_DATE = new GetLocalDate();
	private static final GetValue<LocalTime> GET_LOCAL_TIME = new GetLocalTime();
	private static final GetValue<LocalDateTime> GET_LOCAL_DATE_TIME = new GetLocalDateTime();
	private static final GetValue<OffsetDateTime> GET_OFFSET_DATE_TIME = new GetOffsetDateTime();
	private static final GetValue<OffsetTime> GET_OFFSET_TIME = new GetOffsetTime();
	private static final GetValue<UUID> GET_UUID = new GetUUID();
	// the driver reports the primary result code only, SQLITE_CONSTRAINT for all constraints,
	// the extended one being available as the name the message starts with
	private static final String UNIQUE = "[SQLITE_CONSTRAINT_UNIQUE]";
	private static final String PRIMARY_KEY = "[SQLITE_CONSTRAINT_PRIMARYKEY]";
	private static final String FOREIGN_KEY = "[SQLITE_CONSTRAINT_FOREIGNKEY]";
	// a delete refused by ON DELETE RESTRICT is reported as raised by a trigger
	private static final String TRIGGER = "[SQLITE_CONSTRAINT_TRIGGER]";
	private static final String FOREIGN_KEY_FAILED = "(FOREIGN KEY constraint failed)";
	private static final String NOT_NULL = "[SQLITE_CONSTRAINT_NOTNULL]";
	private static final String CHECK = "[SQLITE_CONSTRAINT_CHECK]";
	private static final String BUSY = "[SQLITE_BUSY";// along with its extended codes
	private static final String LOCKED = "[SQLITE_LOCKED";
	private static final String NO_SUCH_TABLE = "(no such table: ";
	private static final String NOT_NULL_FAILED = "NOT NULL constraint failed: ";
	private static final String CHECK_FAILED = "CHECK constraint failed: ";

	/**
	 * An offset requires a limit, a negative one meaning no limit
	 */
	private static final String NO_LIMIT = "-1";

	private static final String JDBC_URL_PREFIX = "jdbc:sqlite:";
	private static final String FILE_PREFIX = "file:";
	private static final String WAL = "wal";
	private static final String FOREIGN_KEYS = "foreign_keys";
	private static final String ON = "1";
	private static final String PRAGMA = "PRAGMA ";
	private static final Pattern SCHEMA_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

	private final List<Schema> schemas;
	private final boolean keepOffsets;

	SQLiteDatabase(String url) {
		this(url, null);
	}

	SQLiteDatabase(String url, @Nullable String schemas) {
		this(url, schemas, emptyList(), false);
	}

	SQLiteDatabase(String url, @Nullable String schemas, List<String> initScripts, boolean keepOffsets) {
		super(url);
		this.schemas = schemas(url, schemas);
		this.keepOffsets = keepOffsets;
		// refused before the database is opened, a file not created then
		List<String> scriptPaths = SQLiteInitScripts.sanitized(initScripts);
		if (!scriptPaths.isEmpty()) {
			synchronized (INITIALIZED_DATABASES) {
				if (!INITIALIZED_DATABASES.contains(url)) {
					initialize(scriptPaths);
					INITIALIZED_DATABASES.add(url);
				}
			}
		}
	}

	static void validateInitScripts(Connection connection, List<String> scriptPaths) throws SQLException {
		INIT_SCRIPTS.validate(connection, scriptPaths);
	}

	@Override
	public String name() {
		return removeUrlPrefixOptionsAndParameters(url(), JDBC_URL_PREFIX);
	}

	@Override
	public String autoIncrementQuery(String idSource) {
		return AUTO_INCREMENT_QUERY;
	}

	@Override
	public String selectForUpdateClause(Lock lock) {
		return "";
	}

	@Override
	public String limitOffsetClause(@Nullable Integer limit, @Nullable Integer offset, boolean ordered) {
		return createLimitOffsetClause(limit, offset, NO_LIMIT);
	}

	@Override
	public String defaultValuesClause(String columnName) {
		return DEFAULT_VALUES;
	}

	@Override
	public int maximumParameters() {
		return MAXIMUM_STATEMENT_PARAMETERS;
	}

	/**
	 * Temporal values are parsed from the text they are stored as, ISO or SQLite's own format with a space separating
	 * the date and time, the one {@link #setter(int)} writes {@link LocalDate}, {@link LocalTime} and
	 * {@link LocalDateTime} values in, with or without {@link #LEGACY_JDBC}. An {@link OffsetDateTime} or an
	 * {@link OffsetTime} without an offset, as SQLite's date and time functions write them, {@code current_timestamp}
	 * and {@code current_time} for example, is read as UTC, as those functions mean it.
	 * The driver does not support reading {@link OffsetDateTime} and {@link OffsetTime} via {@code getObject(index, type)},
	 * and its {@code getDate()}, {@code getTime()} and {@code getTimestamp()}, which {@link #LEGACY_JDBC} reads
	 * {@link LocalDate}, {@link LocalTime} and {@link LocalDateTime} with, parse its own format only, not ISO text.
	 * <p>
	 * A {@link BigDecimal} stored as a double is the shortest decimal the double stands for, the one stored if it had no
	 * more than 15 digits, where the driver reads the double's 17 digits, {@code 12345678901.2345} as
	 * {@code 12345678901.234501}.
	 */
	@Override
	public GetValue<?> getter(int sqlType) {
		switch (sqlType) {
			case Types.DECIMAL:
				return GET_BIG_DECIMAL;
			case Types.DATE:
				return GET_LOCAL_DATE;
			case Types.TIME:
				return GET_LOCAL_TIME;
			case Types.TIMESTAMP:
				return GET_LOCAL_DATE_TIME;
			case Types.TIMESTAMP_WITH_TIMEZONE:
				return GET_OFFSET_DATE_TIME;
			case Types.TIME_WITH_TIMEZONE:
				return GET_OFFSET_TIME;
			default:
				return super.getter(sqlType);
		}
	}

	/**
	 * {@link LocalDate}, {@link LocalTime} and {@link LocalDateTime} values are written as text in SQLite's own format,
	 * as its date and time functions write them, {@code current_timestamp} for example: {@code yyyy-MM-dd},
	 * {@code HH:mm:ss} and {@code yyyy-MM-dd HH:mm:ss}, a fraction of a second following where there is one, without
	 * trailing zeros. A value is then always the same text, which orders as the values do, so that conditions,
	 * comparing the text in SQL, compare the values, those written by SQLite's functions or in a script in the same
	 * format included.
	 * <p>
	 * {@link OffsetDateTime} and {@link OffsetTime} values are written in the same format followed by their offset,
	 * {@code +HH:MM}, which SQLite's functions understand, and none for UTC, as those functions write it, so that values
	 * of one offset order as they do, where their ISO text, which the driver stores, leaves out zero seconds and has
	 * {@code Z} for UTC, sorting after digits. Values of different offsets do not compare as text, so an
	 * {@link OffsetDateTime} is written in UTC, its offset lost, unless {@link SQLiteDatabaseFactory#KEEP_OFFSETS}.
	 * <p>
	 * A time is written to the microsecond, what is past it left out, offset values included: a column of SQLite's has no
	 * precision, so that a value would otherwise be stored with every digit it has, nine from a clock counting
	 * nanoseconds, where a database with a precision, a server the database is synced with say, keeps six, the two then
	 * differing.
	 */
	@Override
	public SetValue<?> setter(int sqlType) {
		switch (sqlType) {
			case Types.DATE:
				return SET_LOCAL_DATE;
			case Types.TIME:
				return SET_LOCAL_TIME;
			case Types.TIMESTAMP:
				return SET_LOCAL_DATE_TIME;
			case Types.TIMESTAMP_WITH_TIMEZONE:
				return keepOffsets ? SET_OFFSET_DATE_TIME : SET_OFFSET_DATE_TIME_UTC;
			case Types.TIME_WITH_TIMEZONE:
				return SET_OFFSET_TIME;
			default:
				return super.setter(sqlType);
		}
	}

	/**
	 * The driver neither supports reading a {@link UUID} via {@code getObject(index, UUID.class)}, nor returns one from
	 * {@code getObject(index)}, with {@link #LEGACY_JDBC}. A {@link UUID} is therefore parsed from the text the driver
	 * stores it as, its {@link UUID#toString()}, written via {@code setObject()}.
	 */
	@Override
	public <T> GetValue<T> getter(Class<T> type) {
		if (type == UUID.class) {
			return (GetValue<T>) GET_UUID;
		}

		return super.getter(type);
	}

	/**
	 * Begins a transaction taking the write lock at once, {@code BEGIN IMMEDIATE}, ending the empty one the driver begins
	 * whenever auto-commit is disabled, so that a transaction reading before it writes waits for another writer, within
	 * the busy timeout, rather than failing or deadlocking. The driver's own commit and rollback end it, beginning its own
	 * again. Another writer not finishing in time fails it as {@link ErrorType#ROW_LOCKED}.
	 */
	@Override
	public void startTransaction(Connection connection) {
		try {
			if (!connection.getAutoCommit()) {
				try (Statement statement = connection.createStatement()) {
					statement.execute("commit");
					try {
						statement.execute("begin immediate");
					}
					catch (SQLException e) {
						// the driver's own begun again, which it expects open
						statement.execute("begin");
						throw e;
					}
				}
			}
		}
		catch (SQLException e) {
			throw exception(e, Operation.OTHER);
		}
	}

	@Override
	protected @Nullable ErrorType errorType(SQLException exception) {
		String message = exception.getMessage();
		if (message == null) {
			return super.errorType(exception);
		}
		if (message.startsWith(UNIQUE) || message.startsWith(PRIMARY_KEY)) {
			return ErrorType.UNIQUE_CONSTRAINT;
		}
		if (message.startsWith(FOREIGN_KEY) || message.startsWith(TRIGGER) && message.endsWith(FOREIGN_KEY_FAILED)) {
			// which way is not reported
			return ErrorType.REFERENTIAL_INTEGRITY;
		}
		if (message.startsWith(NOT_NULL)) {
			return ErrorType.NULL_VALUE;
		}
		if (message.startsWith(CHECK)) {
			return ErrorType.CHECK_CONSTRAINT;
		}
		if (message.startsWith(BUSY) || message.startsWith(LOCKED)) {
			return ErrorType.ROW_LOCKED;
		}
		if (message.contains(NO_SUCH_TABLE)) {
			return ErrorType.TABLE_NOT_FOUND;
		}

		return super.errorType(exception);
	}

	@Override
	protected @Nullable String errorDetail(SQLException exception, ErrorType errorType) {
		String message = exception.getMessage();
		if (errorType == ErrorType.NULL_VALUE && message != null) {
			// [SQLITE_CONSTRAINT_NOTNULL] A NOT NULL constraint failed (NOT NULL constraint failed: table.column)
			int beginIndex = message.indexOf(NOT_NULL_FAILED);
			int endIndex = message.lastIndexOf(')');
			if (beginIndex != -1 && endIndex > beginIndex) {
				String column = message.substring(beginIndex + NOT_NULL_FAILED.length(), endIndex);

				return column.substring(column.lastIndexOf('.') + 1);
			}
		}
		if (errorType == ErrorType.CHECK_CONSTRAINT && message != null) {
			// [SQLITE_CONSTRAINT_CHECK] A CHECK constraint failed (CHECK constraint failed: parent_ck)
			return between(message, CHECK_FAILED, ")");
		}
		if (errorType == ErrorType.TABLE_NOT_FOUND && message != null) {
			// [SQLITE_ERROR] SQL error or missing database (no such table: name)
			return between(message, NO_SUCH_TABLE, ")");
		}

		return null;
	}

	/**
	 * Makes {@code LIKE} case-sensitive, {@code PRAGMA case_sensitive_like = on}, where SQLite's ignores the case of an
	 * ASCII letter, and registers {@code upper()} and {@code lower()} as Java has them, where SQLite's change the
	 * letters of ASCII alone, so that conditions compare text as on other databases, see {@link CaseFunctions}.
	 * A connection the functions can not be registered on is refused: one neither the driver's nor wrapping it, and any
	 * where the driver's classes are not accessible to this module, on the class path with this module on the module path.
	 * <p>
	 * Keeps a transaction's changes in memory until it commits, {@code PRAGMA cache_spill = off}, in a rollback journal
	 * mode: one changing more than the page cache holds, 2 MB by default, otherwise makes room by writing the database
	 * file, taking its exclusive lock, which it keeps until it ends, so that no other connection reads the file meanwhile,
	 * where one fitting the cache leaves readers alone until it commits. In WAL mode it makes room by writing the log,
	 * which readers ignore until it commits, so there the setting is left as it is, a large transaction not held in memory.
	 * <p>
	 * Attaches the schemas, see {@link SQLiteDatabaseFactory#SCHEMAS}, with the main database's journal mode and
	 * synchronous setting, refusing a main database in WAL mode, in which a transaction writing several of the files is
	 * not atomic across them, a crash committing it in some and not in others.
	 * @throws IllegalStateException in case schemas are to be attached to a database in WAL mode, or the driver's classes
	 * are not accessible to this module
	 */
	@Override
	protected void configure(Connection connection) throws SQLException {
		try (Statement statement = connection.createStatement()) {
			// before the functions are registered, being without effect after
			statement.execute("PRAGMA case_sensitive_like = on");
			registerCaseFunctions(connection);
			String journalMode = pragma(statement, "main.journal_mode");
			boolean wal = WAL.equalsIgnoreCase(journalMode);
			if (!wal) {
				// in WAL mode a transaction makes room by writing the log, which readers ignore until it commits
				statement.execute("PRAGMA cache_spill = off");
			}
			if (!schemas.isEmpty()) {
				if (wal) {
					throw new IllegalStateException("Schemas can not be attached to a database in WAL mode, in which a transaction " +
									"writing several of the files is not atomic across them, use a rollback journal, journal_mode=DELETE: " + url());
				}
				String synchronous = pragma(statement, "main.synchronous");
				for (Schema schema : schemas) {
					statement.execute("ATTACH DATABASE '" + schema.file.replace("'", "''") + "' AS " + schema.name);
					statement.execute(PRAGMA + schema.name + ".journal_mode = " + journalMode);
					statement.execute(PRAGMA + schema.name + ".synchronous = " + synchronous);
				}
			}
		}
	}

	// The driver's classes are not this module's to read with this module on the module path and the driver on the class
	// path: refused, saying so, rather than left with SQLite's own functions, conditions then meaning one thing on one
	// installation and another on the next
	private void registerCaseFunctions(Connection connection) throws SQLException {
		try {
			CaseFunctions.register(connection);
		}
		catch (LinkageError e) {
			throw new IllegalStateException("The SQLite driver's classes are not accessible to the SQLite dialect, which registers " +
							"upper() and lower() by them: with the dialect on the module path the driver belongs there as well, as the module " +
							"org.xerial.sqlitejdbc, not on the class path: " + url(), e);
		}
	}

	@Override
	protected void closeDatabase() {
		synchronized (INITIALIZED_DATABASES) {
			INITIALIZED_DATABASES.remove(url());
		}
	}

	private static final class GetOffsetDateTime implements GetValue<OffsetDateTime> {

		@Override
		public @Nullable OffsetDateTime get(ResultSet resultSet, int index) throws SQLException {
			String value = resultSet.getString(index);

			return value == null ? null : OffsetDateTime.parse(value.replace(' ', 'T'), OFFSET_DATE_TIME_FORMAT);
		}
	}

	/**
	 * @param mainFile the main database file
	 * @param schema the schema name
	 * @return the file of the given schema, beside the main one, named after it and the schema
	 */
	static String schemaFile(String mainFile, String schema) {
		int separator = Math.max(mainFile.lastIndexOf('/'), mainFile.lastIndexOf(File.separatorChar));
		int extension = mainFile.lastIndexOf('.');
		if (extension > separator + 1) {
			return mainFile.substring(0, extension) + "-" + schema + mainFile.substring(extension);
		}

		return mainFile + "-" + schema;
	}

	private void initialize(List<String> scriptPaths) {
		String mainFile = mainFile(url());
		boolean existing = mainFile != null && Files.exists(Paths.get(mainFile));
		try (Connection connection = createConnection()) {
			// a database whose files hold nothing is a new one: a first start killed before it committed anything leaves
			// them behind, empty, the driver creating a file as it opens or attaches it
			// the foreign keys, where enforced, off while the scripts run, each script's checked before it is committed
			new SQLiteInitScripts(foreignKeysOff(connection)).run(connection, scriptPaths, existing && !empty(connection));
		}
		catch (SQLException e) {
			throw new DatabaseException(e);
		}
	}

	/**
	 * Turns the enforcing of foreign keys off on a connection enforcing them, so that a script can replace a table other
	 * tables reference, as SQLite documents a change of a table {@code ALTER TABLE} can not make, which is refused while
	 * they are enforced, and they can not be turned off within the transaction a script runs in.
	 * @param connection the connection running the init scripts, not in a transaction
	 * @return true if the foreign keys were enforced and no longer are
	 */
	private static boolean foreignKeysOff(Connection connection) throws SQLException {
		try (Statement statement = connection.createStatement()) {
			if (!ON.equals(pragma(statement, FOREIGN_KEYS))) {
				return false;
			}
			statement.execute(PRAGMA + FOREIGN_KEYS + " = off");

			return !ON.equals(pragma(statement, FOREIGN_KEYS));
		}
	}

	/**
	 * @param connection the connection, its schemas attached
	 * @return true if neither the main database nor any attached to it holds a table, or anything else
	 */
	private static boolean empty(Connection connection) throws SQLException {
		try (Statement statement = connection.createStatement()) {
			List<String> databases = new ArrayList<>();
			try (ResultSet resultSet = statement.executeQuery("PRAGMA database_list")) {
				while (resultSet.next()) {
					databases.add(resultSet.getString("name"));
				}
			}
			for (String database : databases) {
				try (ResultSet resultSet = statement.executeQuery("select 1 from " + database + ".sqlite_schema limit 1")) {
					if (resultSet.next()) {
						return false;
					}
				}
			}

			return true;
		}
	}

	/**
	 * @param url the url
	 * @return the main database file, null for a database without one, in memory or temporary
	 */
	private static @Nullable String mainFile(String url) {
		String mainFile = removeUrlPrefixOptionsAndParameters(url, JDBC_URL_PREFIX);
		if (mainFile.startsWith(FILE_PREFIX)) {
			mainFile = mainFile.substring(FILE_PREFIX.length());
		}
		if (mainFile.isEmpty() || mainFile.startsWith(":memory:") || url.contains("mode=memory")) {
			return null;
		}

		return mainFile;
	}

	private static List<Schema> schemas(String url, @Nullable String schemas) {
		List<Schema> attached = new ArrayList<>();
		if (schemas == null || schemas.trim().isEmpty()) {
			return attached;
		}
		String mainFile = mainFile(url);
		if (mainFile == null) {
			throw new IllegalArgumentException("Schemas can only be attached to a database file: " + url);
		}
		for (String name : schemas.split(",")) {
			String schema = name.trim();
			if (!SCHEMA_NAME.matcher(schema).matches() || "main".equalsIgnoreCase(schema) || "temp".equalsIgnoreCase(schema)) {
				throw new IllegalArgumentException("Invalid schema name: '" + schema + "'");
			}
			attached.add(new Schema(schema, schemaFile(mainFile, schema)));
		}

		return attached;
	}

	private static String pragma(Statement statement, String pragma) throws SQLException {
		try (ResultSet resultSet = statement.executeQuery(PRAGMA + pragma)) {
			resultSet.next();

			return resultSet.getString(1);
		}
	}

	// as the ISO formatters parse an offset, apart from the offset being optional
	private static DateTimeFormatter offsetFormat(DateTimeFormatter localFormat) {
		return new DateTimeFormatterBuilder()
						.parseCaseInsensitive()
						.append(localFormat)
						.optionalStart()
						.parseLenient()
						.appendOffsetId()
						.parseStrict()
						.optionalEnd()
						.parseDefaulting(ChronoField.OFFSET_SECONDS, 0)
						.toFormatter()
						.withResolverStyle(ResolverStyle.STRICT)
						.withChronology(IsoChronology.INSTANCE);
	}

	private static final class Schema {

		private final String name;
		private final String file;

		private Schema(String name, String file) {
			this.name = name;
			this.file = file;
		}
	}

	private static final class SQLiteInitScripts extends InitScripts {

		// In the main database, its schemas attached
		private static final String CREATE_TABLE = "create table if not exists main.codion_init_script (" +
						"path text primary key, " +
						"checksum blob not null, " +
						"run_at text default current_timestamp not null)";
		private static final String SELECT_TABLE =
						"select 1 from main.sqlite_schema where type = 'table' and name = 'codion_init_script'";
		private static final String CLASSPATH_PREFIX = "classpath:";

		// true where the scripts run with the enforcing of foreign keys turned off, each then checked before it is committed
		private final boolean checkForeignKeys;

		private SQLiteInitScripts(boolean checkForeignKeys) {
			super("main.codion_init_script");
			this.checkForeignKeys = checkForeignKeys;
		}

		private static List<String> sanitized(List<String> scriptPaths) {
			return sanitize(scriptPaths);
		}

		@Override
		protected void create(Statement statement) throws SQLException {
			statement.execute(CREATE_TABLE);
		}

		@Override
		protected boolean exists(Connection connection) throws SQLException {
			try (Statement statement = connection.createStatement();
					 ResultSet resultSet = statement.executeQuery(SELECT_TABLE)) {
				return resultSet.next();
			}
		}

		// A classpath: resource via the context class loader, an application's, and this one's
		@Override
		protected InputStream open(String scriptPath) throws IOException {
			if (scriptPath.startsWith(CLASSPATH_PREFIX)) {
				String resource = scriptPath.substring(CLASSPATH_PREFIX.length());
				if (resource.startsWith("/")) {
					resource = resource.substring(1);
				}
				ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();
				InputStream input = contextClassLoader == null ? null : contextClassLoader.getResourceAsStream(resource);
				if (input == null) {
					input = SQLiteDatabase.class.getClassLoader().getResourceAsStream(resource);
				}
				if (input == null) {
					throw new FileNotFoundException(scriptPath);
				}

				return input;
			}

			return Files.newInputStream(Paths.get(scriptPath));
		}

		// The statements one by one, the driver running only the first of several, in the transaction recording the
		// script, SQLite's DDL included, so a script failing leaves nothing behind. A script beginning or ending a
		// transaction is refused before any of it runs, its commit otherwise ending the one recording it
		@Override
		protected void run(Statement statement, String scriptPath, String script) throws SQLException {
			List<String> statements;
			try {
				statements = Statements.split(script);
			}
			catch (IllegalArgumentException e) {
				throw new SQLException(e.getMessage(), e);
			}
			// the rows referencing none from before, written while the foreign keys were not enforced, are not the script's
			Set<String> violationsBefore = checkForeignKeys ? foreignKeyViolations(statement) : new HashSet<>();
			for (String sql : statements) {
				statement.execute(sql);
			}
			if (checkForeignKeys) {
				Set<String> violations = foreignKeyViolations(statement);
				violations.removeAll(violationsBefore);
				if (!violations.isEmpty()) {
					throw new SQLException("FOREIGN KEY constraint failed, a row left referencing none: " + String.join(", ", violations));
				}
			}
		}

		// The rows referencing a row that does not exist, in the main database and those attached, by PRAGMA foreign_key_check
		private static Set<String> foreignKeyViolations(Statement statement) throws SQLException {
			List<String> databases = new ArrayList<>();
			try (ResultSet resultSet = statement.executeQuery("PRAGMA database_list")) {
				while (resultSet.next()) {
					databases.add(resultSet.getString("name"));
				}
			}
			Set<String> violations = new LinkedHashSet<>();
			for (String database : databases) {
				try (ResultSet resultSet = statement.executeQuery(PRAGMA + database + ".foreign_key_check")) {
					while (resultSet.next()) {
						violations.add(database + "." + resultSet.getString(1) + " row " + resultSet.getString(2) +
										" referencing " + resultSet.getString(3));
					}
				}
			}

			return violations;
		}
	}

	private static final class SetTemporal<T extends TemporalAccessor> implements SetValue<T> {

		private final int sqlType;
		private final DateTimeFormatter formatter;
		// what the format leaves out removed first, a value with nothing but that past the second otherwise written
		// with a fraction of zeros, unlike the same value without
		private final UnaryOperator<T> truncate;

		private SetTemporal(int sqlType, DateTimeFormatter formatter, UnaryOperator<T> truncate) {
			this.sqlType = sqlType;
			this.formatter = formatter;
			this.truncate = truncate;
		}

		@Override
		public void set(PreparedStatement statement, int index, @Nullable T value) throws SQLException {
			if (value == null) {
				statement.setNull(index, sqlType);
			}
			else {
				statement.setString(index, formatter.format(truncate.apply(value)));
			}
		}
	}

	private static final class GetBigDecimal implements GetValue<BigDecimal> {

		@Override
		public @Nullable BigDecimal get(ResultSet resultSet, int index) throws SQLException {
			Object value = resultSet.getObject(index);
			BigDecimal decimal = value instanceof Double ? BigDecimal.valueOf((Double) value) : resultSet.getBigDecimal(index);

			//without trailing zeros, as the default getter reads one
			return decimal == null ? null : decimal.stripTrailingZeros();
		}
	}

	private static final class GetLocalDate implements GetValue<LocalDate> {

		@Override
		public @Nullable LocalDate get(ResultSet resultSet, int index) throws SQLException {
			String value = resultSet.getString(index);

			return value == null ? null : LocalDate.parse(value);
		}
	}

	private static final class GetLocalTime implements GetValue<LocalTime> {

		@Override
		public @Nullable LocalTime get(ResultSet resultSet, int index) throws SQLException {
			String value = resultSet.getString(index);

			return value == null ? null : LocalTime.parse(value);
		}
	}

	private static final class GetLocalDateTime implements GetValue<LocalDateTime> {

		@Override
		public @Nullable LocalDateTime get(ResultSet resultSet, int index) throws SQLException {
			String value = resultSet.getString(index);

			return value == null ? null : LocalDateTime.parse(value.replace(' ', 'T'));
		}
	}

	private static final class GetUUID implements GetValue<UUID> {

		@Override
		public @Nullable UUID get(ResultSet resultSet, int index) throws SQLException {
			String value = resultSet.getString(index);

			return value == null ? null : UUID.fromString(value);
		}
	}

	private static final class GetOffsetTime implements GetValue<OffsetTime> {

		@Override
		public @Nullable OffsetTime get(ResultSet resultSet, int index) throws SQLException {
			String value = resultSet.getString(index);

			return value == null ? null : OffsetTime.parse(value, OFFSET_TIME_FORMAT);
		}
	}
}
