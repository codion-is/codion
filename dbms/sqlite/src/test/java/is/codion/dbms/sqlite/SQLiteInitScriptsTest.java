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
 * Copyright (c) 2026, Björn Darri Sigurðsson.
 */
package is.codion.dbms.sqlite;

import is.codion.common.db.database.Database;
import is.codion.common.db.exception.DatabaseException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

public final class SQLiteInitScriptsTest {

	private static final String SCHEMA = "create table fieldbook.area (id integer primary key, name text not null);\n" +
					"create table fieldbook.area_log (entry text not null);\n" +
					"create table sync.row_state (uuid text primary key);\n" +
					"-- a trigger, its body's semicolons within it, writing only its own file, as one not TEMP must\n" +
					"create trigger fieldbook.area_logged after insert on area begin\n" +
					"  insert into area_log values ('area ' || new.id);\n" +
					"  insert into area_log values ('logged; twice');\n" +
					"end;\n";

	@Test
	void runOnceEach(@TempDir Path directory) throws Exception {
		Path schema = script(directory, "schema.sql", SCHEMA);
		Path seed = script(directory, "seed.sql", "insert into fieldbook.area (name) values ('Þórsmörk; the first');");
		String url = url(directory);
		SQLiteDatabase database = database(url, schema, seed);
		assertEquals(List.of(path(schema), path(seed)), recorded(database));
		assertEquals(List.of("Þórsmörk; the first"), query(database, "select name from fieldbook.area"));
		// the trigger ran, its body whole
		assertEquals(List.of("area 1", "logged; twice"), query(database, "select entry from fieldbook.area_log"));
		database.close();

		// the scripts run, one added
		Path more = script(directory, "more.sql", "insert into fieldbook.area (name) values ('Hekla');");
		database = database(url, schema, seed, more);
		assertEquals(List.of(path(more), path(schema), path(seed)), recorded(database));
		assertEquals(List.of("Þórsmörk; the first", "Hekla"), query(database, "select name from fieldbook.area order by id"));
		database.close();

		// once per JVM, until closed
		database = database(url, schema, seed, more);
		SQLiteDatabase again = database(url, schema, seed, more, script(directory, "not_run.sql", "insert into nowhere values (1);"));
		assertEquals(3, recorded(again).size());
		database.close();
	}

	@Test
	void refused(@TempDir Path directory) throws Exception {
		Path schema = script(directory, "schema.sql", SCHEMA);
		Path seed = script(directory, "seed.sql", "insert into fieldbook.area (name) values ('Hekla');");
		String url = url(directory);
		database(url, schema, seed).close();

		Files.write(seed, singletonList("insert into fieldbook.area (name) values ('Katla');"), StandardCharsets.UTF_8);
		assertEquals("Init script " + path(seed) + " has changed since it was run",
						assertThrows(DatabaseException.class, () -> database(url, schema, seed)).getMessage());
		assertEquals("Init scripts run, but no longer listed: " + path(seed),
						assertThrows(DatabaseException.class, () -> database(url, schema)).getMessage());
		// left as it was, and validated as opening it refuses it, read only
		Files.write(seed, singletonList("insert into fieldbook.area (name) values ('Hekla');"), StandardCharsets.UTF_8);
		try (Connection connection = DriverManager.getConnection(url + "?open_mode=1")) {
			SQLiteDatabaseFactory.validateInitScripts(connection, path(schema), path(seed));
			assertThrows(DatabaseException.class, () -> SQLiteDatabaseFactory.validateInitScripts(connection, path(schema)));
		}
		SQLiteDatabase database = database(url, schema, seed);
		assertEquals(List.of("Hekla"), query(database, "select name from fieldbook.area"));
		database.close();
		// a script path refused before the database is opened
		Path other = directory.resolve("other");
		Files.createDirectories(other);
		assertThrows(SecurityException.class, () -> new SQLiteDatabase(url(other), "fieldbook, sync", singletonList("x.sql';drop"), false));
		assertFalse(Files.exists(other.resolve("device.db")));
	}

	@Test
	void failingScriptLeavesNothing(@TempDir Path directory) throws Exception {
		Path schema = script(directory, "schema.sql", SCHEMA);
		Path failing = script(directory, "failing.sql", "create table fieldbook.observation (id integer primary key);\n" +
						"insert into fieldbook.area (name) values ('Askja');\n" +
						"insert into nowhere values (1);\n");
		String url = url(directory);
		DatabaseException exception = assertThrows(DatabaseException.class, () -> database(url, schema, failing));
		assertTrue(exception.getMessage().startsWith("Init script " + path(failing) + " failed: "));
		SQLiteDatabase database = database(url, schema);
		// the schema ran and is recorded, the failing script left nothing, its table, row or record
		assertEquals(List.of(path(schema)), recorded(database));
		assertEquals(List.of(), query(database, "select name from fieldbook.sqlite_schema where name = 'observation'"));
		assertEquals(List.of(), query(database, "select name from fieldbook.area"));
		database.close();
		// fixed, it runs
		script(directory, "failing.sql", "create table fieldbook.observation (id integer primary key);\n");
		database = database(url, schema, failing);
		assertEquals(2, recorded(database).size());
		database.close();
	}

	@Test
	void transactionStatementRefused(@TempDir Path directory) throws Exception {
		Path schema = script(directory, "schema.sql", SCHEMA);
		String url = url(directory);
		// a script ending its own transaction, as one written for another database may: refused before any of it runs,
		// where its commit left what came before it committed and the rest outside the transaction recording the script
		for (String statement : asList("commit", "end", "rollback", "begin")) {
			Path committing = script(directory, "committing.sql", "create table fieldbook.observation (id integer primary key);\n" +
							statement + ";\n" +
							"create table fieldbook.visit (id integer primary key);\n");
			DatabaseException exception = assertThrows(DatabaseException.class, () -> database(url, schema, committing));
			assertTrue(exception.getMessage().startsWith("Init script " + path(committing) + " failed: "), exception.getMessage());
			assertTrue(exception.getMessage().toLowerCase().contains(statement), exception.getMessage());
			SQLiteDatabase database = database(url, schema);
			assertEquals(List.of(path(schema)), recorded(database));
			assertEquals(List.of(), query(database, "select name from fieldbook.sqlite_schema where name in ('observation', 'visit')"));
			database.close();
		}
		// a savepoint is within the script's transaction
		Path savepoint = script(directory, "savepoint.sql", "savepoint added;\n" +
						"insert into fieldbook.area (name) values ('Askja');\n" +
						"rollback to added;\n" +
						"insert into fieldbook.area (name) values ('Hekla');\n" +
						"release added;\n");
		SQLiteDatabase database = database(url, schema, savepoint);
		assertEquals(List.of("Hekla"), query(database, "select name from fieldbook.area"));
		database.close();
	}

	@Test
	void referencedTableReplaced(@TempDir Path directory) throws Exception {
		Path schema = script(directory, "schema.sql", "create table fieldbook.area (id integer primary key, name text not null);\n" +
						"create table fieldbook.visit (id integer primary key, area_id integer not null references area (id) on delete restrict);\n" +
						"insert into fieldbook.area (id, name) values (1, 'Hekla');\n" +
						"insert into fieldbook.visit (id, area_id) values (1, 1);");
		String url = url(directory) + "?foreign_keys=true";
		database(url, schema).close();
		// a table other rows reference replaced, as SQLite documents a change ALTER TABLE can not make, which a connection
		// enforcing foreign keys refuses, in a transaction, where they can not be turned off
		Path replace = script(directory, "replace.sql", "create table fieldbook.area_new (id integer primary key, name text not null, code text);\n" +
						"insert into fieldbook.area_new (id, name) select id, name from fieldbook.area;\n" +
						"drop table fieldbook.area;\n" +
						"alter table fieldbook.area_new rename to area;");
		SQLiteDatabase database = database(url, schema, replace);
		assertEquals(List.of("id", "name", "code"), query(database, "select name from fieldbook.pragma_table_info('area')"));
		// the row referencing it kept, its foreign key as it was, and enforced on the database's connections
		assertEquals(List.of("1"), query(database, "select area_id from fieldbook.visit"));
		assertEquals(List.of("area RESTRICT"), query(database, "select \"table\" || ' ' || on_delete from fieldbook.pragma_foreign_key_list('visit')"));
		assertEquals(List.of("1"), query(database, "pragma foreign_keys"));
		assertThrows(SQLException.class, () -> query(database, "insert into fieldbook.visit (id, area_id) values (2, 99) returning id"));
		assertThrows(SQLException.class, () -> query(database, "delete from fieldbook.area where id = 1 returning id"));
		database.close();

		// a script leaving a row without the one it references is refused, nothing of it left
		Path orphaning = script(directory, "orphaning.sql", "create table fieldbook.observation (id integer primary key);\n" +
						"insert into fieldbook.visit (id, area_id) values (3, 99);");
		DatabaseException exception = assertThrows(DatabaseException.class, () -> database(url, schema, replace, orphaning));
		assertTrue(exception.getMessage().startsWith("Init script " + path(orphaning) + " failed: "), exception.getMessage());
		assertTrue(exception.getMessage().contains("visit"), exception.getMessage());
		SQLiteDatabase after = database(url, schema, replace);
		assertEquals(List.of(path(replace), path(schema)), recorded(after));
		assertEquals(List.of(), query(after, "select name from fieldbook.sqlite_schema where name = 'observation'"));
		assertEquals(List.of("1"), query(after, "select id from fieldbook.visit"));
		after.close();

		// a row without its parent from before, written past the foreign keys, is not the script's
		try (Connection connection = DriverManager.getConnection(url(directory)); Statement statement = connection.createStatement()) {
			statement.execute("attach database '" + directory.resolve("device-fieldbook.db") + "' as fieldbook");
			statement.execute("insert into fieldbook.visit (id, area_id) values (4, 98)");
		}
		Path added = script(directory, "added.sql", "create table fieldbook.observation (id integer primary key);");
		SQLiteDatabase before = database(url, schema, replace, added);
		assertEquals(3, recorded(before).size());
		before.close();
	}

	@Test
	void foreignKeysNotEnforcedNotChecked(@TempDir Path directory) throws Exception {
		// a database whose connections do not enforce foreign keys has its scripts run as they are
		Path schema = script(directory, "schema.sql", "create table fieldbook.area (id integer primary key);\n" +
						"create table fieldbook.visit (id integer primary key, area_id integer not null references area (id));\n" +
						"insert into fieldbook.visit (id, area_id) values (1, 99);");
		SQLiteDatabase database = database(url(directory), schema);
		assertEquals(List.of("99"), query(database, "select area_id from fieldbook.visit"));
		database.close();
	}

	@Test
	void classpathAndBaseline(@TempDir Path directory) throws Exception {
		String url = url(directory);
		Database database = SQLiteDatabaseFactory.database(url, "fieldbook, sync", "classpath:init_scripts/schema.sql");
		assertEquals(List.of("classpath:init_scripts/schema.sql"), recorded(database));
		assertEquals(List.of("area"), query(database, "select name from fieldbook.sqlite_schema where type = 'table'"));
		database.close();

		// an existing database without the record, all listed recorded as run, none running
		Path without = directory.resolve("without");
		Files.createDirectories(without);
		try (Connection connection = DriverManager.getConnection(url(without));
				 Statement statement = connection.createStatement()) {
			statement.execute("create table existing (id integer)");
		}
		Path schema = script(directory, "schema.sql", SCHEMA);
		database = database(url(without), schema);
		assertEquals(List.of(path(schema)), recorded(database));
		assertEquals(List.of(), query(database, "select name from fieldbook.sqlite_schema where type = 'table'"));
		database.close();
	}

	@Test
	void emptyFilesAreANewDatabase(@TempDir Path directory) throws Exception {
		Path schema = script(directory, "schema.sql", SCHEMA);
		Path seed = script(directory, "seed.sql", "insert into fieldbook.area (name) values ('Hekla');");
		String url = url(directory);
		// a first start killed before it committed anything: the files created by the driver, as the connection was opened
		// and the schemas attached, and nothing in them
		try (Connection connection = DriverManager.getConnection(url); Statement statement = connection.createStatement()) {
			statement.execute("attach database '" + directory.resolve("device-fieldbook.db") + "' as fieldbook");
			statement.execute("attach database '" + directory.resolve("device-sync.db") + "' as sync");
		}
		for (String file : asList("device.db", "device-fieldbook.db", "device-sync.db")) {
			assertEquals(0, Files.size(directory.resolve(file)));
		}
		// not an existing database without the record of its scripts, which records them as run, running none
		SQLiteDatabase database = database(url, schema, seed);
		assertEquals(List.of(path(schema), path(seed)), recorded(database));
		assertEquals(List.of("Hekla"), query(database, "select name from fieldbook.area"));
		database.close();
	}

	private static SQLiteDatabase database(String url, Path... scripts) {
		List<String> paths = new ArrayList<>();
		for (Path script : scripts) {
			paths.add(path(script));
		}

		return new SQLiteDatabase(url, "fieldbook, sync", paths, false);
	}

	private static List<String> recorded(Database database) throws SQLException {
		return query(database, "select path from main.codion_init_script order by path");
	}

	private static List<String> query(Database database, String query) throws SQLException {
		List<String> values = new ArrayList<>();
		try (Connection connection = database.createConnection(); Statement statement = connection.createStatement();
				 ResultSet resultSet = statement.executeQuery(query)) {
			while (resultSet.next()) {
				values.add(resultSet.getString(1));
			}
		}

		return values;
	}

	private static Path script(Path directory, String name, String content) throws IOException {
		return Files.write(directory.resolve(name), asList(content.split("\n")), StandardCharsets.UTF_8);
	}

	private static String url(Path directory) {
		return "jdbc:sqlite:" + directory.resolve("device.db");
	}

	private static String path(Path script) {
		return script.toAbsolutePath().toString().replace("\\", "/");
	}
}
