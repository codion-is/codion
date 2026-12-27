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
package is.codion.dbms.postgresql;

import is.codion.common.db.database.SetValue;
import is.codion.common.db.exception.AuthenticationException;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.ErrorType;
import is.codion.common.db.exception.QueryTimeoutException;
import is.codion.common.db.exception.ReferentialIntegrityException;
import is.codion.common.db.exception.UniqueConstraintException;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;

import static is.codion.common.db.exception.Operation.*;
import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.*;

public class PostgreSQLDatabaseTest {

	private static final String URL = "jdbc:postgresql://host:1234/sid";

	@Test
	void otherBoundAsOther() throws SQLException {
		List<String> calls = new ArrayList<>();
		PreparedStatement statement = (PreparedStatement) Proxy.newProxyInstance(getClass().getClassLoader(),
						new Class<?>[] {PreparedStatement.class}, (proxy, method, arguments) -> {
							StringBuilder call = new StringBuilder(method.getName()).append("(").append(arguments[0]);
							for (int i = 1; i < arguments.length; i++) {
								call.append(", ").append(arguments[i]);
							}
							calls.add(call.append(")").toString());
							return null;
						});
		SetValue<Object> setter = (SetValue<Object>) new PostgreSQLDatabase(URL).setter(Types.OTHER);
		setter.set(statement, 1, null);
		setter.set(statement, 2, "SRID=4326;POINT(-20 64)");
		assertEquals(asList("setObject(1, null)", "setObject(2, SRID=4326;POINT(-20 64), " + Types.OTHER + ")"), calls);
	}

	@Test
	void name() {
		PostgreSQLDatabase database = new PostgreSQLDatabase("jdbc:postgresql://host.db:1234/sid");
		assertEquals("sid", database.name());
		database = new PostgreSQLDatabase("jdbc:postgresql://host.db:1234/sid;options");
		assertEquals("sid", database.name());
		database = new PostgreSQLDatabase("jdbc:postgresql://host.db:1234/sid?parameters");
		assertEquals("sid", database.name());
		database = new PostgreSQLDatabase("jdbc:postgresql://host.db:1234/sid?parameters;options");
		assertEquals("sid", database.name());
		assertEquals("sid", new PostgreSQLDatabase("jdbc:postgresql:sid").name());
		assertEquals("sid", new PostgreSQLDatabase("jdbc:postgresql:sid?parameters").name());
		assertEquals("sid", new PostgreSQLDatabase("jdbc:postgresql://host1:1234,host2:1234/sid").name());
		assertEquals("sid", new PostgreSQLDatabase("jdbc:postgresql://[::1]:1234/sid").name());
		assertEquals("host.db:1234", new PostgreSQLDatabase("jdbc:postgresql://host.db:1234/").name());
		assertEquals("host.db", new PostgreSQLDatabase("jdbc:postgresql://host.db").name());
	}

	@Test
	void sequenceQueryNullSequence() {
		assertThrows(NullPointerException.class, () -> new PostgreSQLDatabase(URL).sequenceQuery(null));
	}

	@Test
	void autoIncrementQuery() {
		PostgreSQLDatabase db = new PostgreSQLDatabase(URL);
		assertEquals("SELECT CURRVAL('seq')", db.autoIncrementQuery("seq"));
	}

	@Test
	void sequenceQuery() {
		PostgreSQLDatabase db = new PostgreSQLDatabase(URL);
		assertEquals("SELECT NEXTVAL('seq')", db.sequenceQuery("seq"));
	}

	@Test
	void constructorNullHost() {
		assertThrows(NullPointerException.class, () -> new PostgreSQLDatabase(null));
	}

	@Test
	void exceptions() {
		// states and messages as reported by PostgreSQL 18.4, pgjdbc 42.7.11
		PostgreSQLDatabase database = new PostgreSQLDatabase(URL);
		SQLException unique = new SQLException("ERROR: duplicate key value violates unique constraint \"parent_uk\"\n"
						+ "  Detail: Key (code, name)=(A, b) already exists.", "23505");
		assertInstanceOf(UniqueConstraintException.class, database.exception(unique, INSERT));
		assertEquals(message("unique_constraint") + ": (code, name)=(A, b)", database.exception(unique, INSERT).getMessage());

		SQLException parentMissing = new SQLException("ERROR: insert or update on table \"child\" violates foreign key constraint \"child_fk\"\n"
						+ "  Detail: Key (parent_id)=(99) is not present in table \"parent\".", "23503");
		assertInstanceOf(ReferentialIntegrityException.class, database.exception(parentMissing, UPDATE));
		assertEquals(message("parent_missing") + ": child_fk", database.exception(parentMissing, UPDATE).getMessage());

		SQLException childExists = new SQLException("ERROR: update or delete on table \"parent\" violates foreign key constraint \"child_fk\" on table \"child\"\n"
						+ "  Detail: Key (id)=(1) is still referenced from table \"child\".", "23503");
		assertInstanceOf(ReferentialIntegrityException.class, database.exception(childExists, DELETE));
		assertEquals(message("child_exists") + ": child_fk", database.exception(childExists, DELETE).getMessage());
		// updating a referenced key, not a missing parent
		assertEquals(message("child_exists") + ": child_fk", database.exception(childExists, UPDATE).getMessage());

		// a server with translated messages, the operation then deciding
		SQLException translated = new SQLException("FEHLER: Aktualisieren oder L\u00F6schen in Tabelle \u00BBparent\u00AB verletzt Fremdschl\u00FCssel-Constraint", "23503");
		assertInstanceOf(ReferentialIntegrityException.class, database.exception(translated, DELETE));
		assertEquals(message("child_exists"), database.exception(translated, DELETE).getMessage());
		assertEquals(message("referential_integrity"), database.exception(translated, UPDATE).getMessage());

		SQLException nullValue = new SQLException("ERROR: null value in column \"name\" of relation \"parent\" violates not-null constraint\n"
						+ "  Detail: Failing row contains (3, null, null, null).", "23502");
		assertEquals(message("null_value") + ": name", database.exception(nullValue, INSERT).getMessage());
		// before version 13
		assertEquals(message("null_value") + ": name", database.exception(
						new SQLException("ERROR: null value in column \"name\" violates not-null constraint", "23502"), INSERT).getMessage());
		assertEquals(message("null_value"), database.exception(
						new SQLException("FEHLER: NULL-Wert in Spalte \u00BBname\u00AB verletzt Not-Null-Constraint", "23502"), INSERT).getMessage());
		assertEquals(message("null_value"), database.exception(new SQLException(null, "23502"), INSERT).getMessage());

		assertEquals(message("check_constraint") + ": parent_ck", database.exception(
						new SQLException("ERROR: new row for relation \"parent\" violates check constraint \"parent_ck\"\n"
										+ "  Detail: Failing row contains (1, a, A, -1.00).", "23514"), UPDATE).getMessage());
		assertEquals(message("check_constraint"), database.exception(new SQLException("check", "23514"), UPDATE).getMessage());

		// by a unique constraint or a primary key without overlaps as well
		SQLException exclusion = new SQLException("ERROR: conflicting key value violates exclusion constraint \"booking_excl\"\n"
						+ "  Detail: Key (room, during)=(1, [\"2026-01-02 00:00:00\",\"2026-01-04 00:00:00\"))"
						+ " conflicts with existing key (room, during)=(1, [\"2026-01-01 00:00:00\",\"2026-01-03 00:00:00\")).", "23P01");
		assertEquals(ErrorType.EXCLUSION_CONSTRAINT, database.exception(exclusion, INSERT).errorType().orElseThrow());
		assertEquals(message("exclusion_constraint") + ": booking_excl", database.exception(exclusion, INSERT).getMessage());
		assertEquals(message("exclusion_constraint"), database.exception(new SQLException("exclusion", "23P01"), UPDATE).getMessage());

		assertEquals(message("value_too_large"), database.exception(new SQLException("too long", "22001"), UPDATE).getMessage());
		assertEquals(message("value_too_large"), database.exception(new SQLException("numeric field overflow", "22003"), UPDATE).getMessage());
		assertEquals(message("missing_privileges"), database.exception(new SQLException("permission denied", "42501"), SELECT).getMessage());
		assertEquals(message("table_not_found"), database.exception(new SQLException("relation does not exist", "42P01"), SELECT).getMessage());
		assertEquals(message("row_locked"), database.exception(new SQLException("could not obtain lock on row", "55P03"), SELECT).getMessage());
		assertEquals(message("deadlock"), database.exception(new SQLException("ERROR: deadlock detected", "40P01"), UPDATE).getMessage());

		SQLException timeout = new SQLException("ERROR: canceling statement due to user request", "57014");
		assertInstanceOf(QueryTimeoutException.class, database.exception(timeout, SELECT));
		assertEquals(message("timeout"), database.exception(timeout, SELECT).getMessage());

		SQLException authentication = new SQLException("FATAL: password authentication failed for user \"scott\"", "28P01");
		assertInstanceOf(AuthenticationException.class, database.exception(authentication, OTHER));
		assertEquals(message("authentication"), database.exception(authentication, OTHER).getMessage());

		SQLException unknown = new SQLException("ERROR: syntax error at or near \"selec\"", "42601");
		assertSame(DatabaseException.class, database.exception(unknown, SELECT).getClass());
		assertEquals(unknown.getMessage(), database.exception(unknown, SELECT).getMessage());
		assertEquals("connection refused", database.exception(new SQLException("connection refused"), OTHER).getMessage());
	}

	// independent of the default locale
	@Test
	void tableNotFoundDetail() {
		PostgreSQLDatabase database = new PostgreSQLDatabase(URL);
		// the relation, as the database names it, the schema included where it was
		assertEquals(message("table_not_found") + ": probe_missing", database.exception(new SQLException(
						"ERROR: relation \"probe_missing\" does not exist\n  Position: 15", "42P01"), SELECT).getMessage());
		assertEquals(message("table_not_found") + ": public.probe_missing", database.exception(new SQLException(
						"ERROR: relation \"public.probe_missing\" does not exist\n  Position: 15", "42P01"), SELECT).getMessage());
		// a translated message has no detail
		assertEquals(message("table_not_found"), database.exception(new SQLException(
						"FEHLER: Relation \u00BBprobe_missing\u00AB existiert nicht", "42P01"), SELECT).getMessage());
	}

	private static String message(String key) {
		return ResourceBundle.getBundle(DatabaseException.class.getName()).getString(key);
	}
}