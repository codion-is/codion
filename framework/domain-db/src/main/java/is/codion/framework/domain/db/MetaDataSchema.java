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
 * Copyright (c) 2020 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.db;

import is.codion.common.db.exception.DatabaseException;
import is.codion.framework.domain.db.MetaDataTable.TablePacker;

import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static java.util.Collections.unmodifiableMap;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toMap;

final class MetaDataSchema {

	/**
	 * The name of the schema holding the tables of a database reporting neither schemas nor catalogs, SQLite
	 */
	static final String NO_SCHEMA = "NO_SCHEMA";

	private final String name;
	private final boolean catalog;
	private final boolean none;
	private final Map<String, MetaDataTable> tables = new HashMap<>();

	/**
	 * @param name the schema name
	 * @param catalog true if this is a catalog, for databases reporting catalogs instead of schemas, MySQL and MariaDB
	 */
	MetaDataSchema(String name, boolean catalog) {
		this(name, catalog, false);
	}

	private MetaDataSchema(String name, boolean catalog, boolean none) {
		this.name = requireNonNull(name);
		this.catalog = catalog;
		this.none = none;
	}

	String name() {
		return name;
	}

	/**
	 * @return the catalog argument for the metadata queries, the name if this is a catalog, null otherwise
	 */
	String catalog() {
		return catalog ? name : null;
	}

	/**
	 * @return the schema pattern argument for the metadata queries, null if this is a catalog or no schema
	 */
	String schemaPattern() {
		return catalog || none() ? null : name;
	}

	/**
	 * The name being a pattern to the metadata queries, an underscore in it matching any character, so that they
	 * return what is in other schemas as well. Compared here, since not every driver supports escaping it.
	 * @param resultSet the result of a metadata query by {@link #schemaPattern()}
	 * @return true if the current row is from this schema
	 * @throws SQLException in case of an exception
	 */
	boolean contains(ResultSet resultSet) throws SQLException {
		return schemaPattern() == null || schemaPattern().equals(resultSet.getString("TABLE_SCHEM"));
	}

	/**
	 * @return true if this schema holds the tables of a database reporting neither schemas nor catalogs
	 */
	boolean none() {
		return none;
	}

	Map<String, MetaDataTable> tables() {
		return unmodifiableMap(tables);
	}

	void populate(DatabaseMetaData metaData, Map<String, MetaDataSchema> schemas) {
		populate(metaData, schemas, new HashSet<>());
	}

	private void populate(DatabaseMetaData metaData, Map<String, MetaDataSchema> schemas, Set<String> populatedSchemas) {
		if (!populatedSchemas.contains(name)) {
			tables.clear();
			try (ResultSet resultSet = metaData.getTables(catalog(), schemaPattern(), null, new String[] {"TABLE", "VIEW"})) {
				tables.putAll(new TablePacker(this, metaData).pack(resultSet).stream()
								.collect(toMap(MetaDataTable::tableName, Function.identity())));
				tables.values().stream()
								.flatMap(table -> table.referencedSchemaNames().stream())
								.map(schemas::get)
								.forEach(schema -> schema.populate(metaData, schemas, populatedSchemas));
				tables.values().forEach(table -> table.resolveForeignKeys(schemas));
				populatedSchemas.add(name);
			}
			catch (SQLException e) {
				throw new DatabaseException(e);
			}
		}
	}

	/**
	 * @return a schema holding the tables of a database reporting neither schemas nor catalogs, one per database
	 * @see #NO_SCHEMA
	 */
	static MetaDataSchema noSchema() {
		return new MetaDataSchema(NO_SCHEMA, false, true);
	}

	@Override
	public String toString() {
		return name;
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (object == null || getClass() != object.getClass()) {
			return false;
		}
		MetaDataSchema schema = (MetaDataSchema) object;

		return name.equals(schema.name);
	}

	@Override
	public int hashCode() {
		return name.hashCode();
	}
}
