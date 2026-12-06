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
 * Copyright (c) 2023 - 2026, Björn Darri Sigurðsson.
 */
/**
 * {@link is.codion.common.db.database.DatabaseFactory} implementation for SQLite.
 * <p>
 * {@link is.codion.dbms.sqlite.SQLiteDatabaseFactory}, its schemas attached to every connection configured by
 * {@link is.codion.dbms.sqlite.SQLiteDatabaseFactory#SCHEMAS}, and whether an offset date and time keeps its offset by
 * {@link is.codion.dbms.sqlite.SQLiteDatabaseFactory#KEEP_OFFSETS}
 * @provides is.codion.common.db.database.DatabaseFactory
 */
@org.jspecify.annotations.NullMarked
module is.codion.dbms.sqlite {
	requires transitive is.codion.common.db;
	requires static org.xerial.sqlitejdbc;

	exports is.codion.dbms.sqlite;

	provides is.codion.common.db.database.DatabaseFactory
					with is.codion.dbms.sqlite.SQLiteDatabaseFactory;
}