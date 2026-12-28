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

import is.codion.common.db.result.ResultPacker;
import is.codion.framework.domain.db.MetaDataColumn.ColumnPacker;
import is.codion.framework.domain.db.MetaDataForeignKeyColumn.ForeignKeyColumnPacker;

import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toSet;

final class MetaDataTable {

	private final MetaDataSchema schema;
	private final String tableName;
	private final String tableType;
	private final String comment;
	private final List<MetaDataForeignKeyColumn> foreignKeyColumns;
	private final Map<String, MetaDataColumn> columns = new LinkedHashMap<>();
	private final List<MetaDataForeignKeyConstraint> foreignKeys = new ArrayList<>();

	private MetaDataTable(MetaDataSchema schema, String tableName, String tableType, String comment,
												List<MetaDataColumn> columns, List<MetaDataForeignKeyColumn> foreignKeyColumns) {
		this.schema = requireNonNull(schema);
		this.tableName = requireNonNull(tableName);
		this.tableType = requireNonNull(tableType);
		this.comment = comment == null ? null : comment.trim().replace("\"", "\\\"");
		this.foreignKeyColumns = requireNonNull(foreignKeyColumns);
		requireNonNull(columns).forEach(column -> this.columns.put(column.name(), column));
	}

	String tableName() {
		return tableName;
	}

	MetaDataSchema schema() {
		return schema;
	}

	String tableType() {
		return tableType;
	}

	String comment() {
		return comment;
	}

	List<MetaDataColumn> columns() {
		return unmodifiableList(new ArrayList<>(columns.values()));
	}

	Collection<String> referencedSchemaNames() {
		return foreignKeyColumns.stream()
						.filter(this::referencesExternalSchema)
						.map(MetaDataForeignKeyColumn::pkSchemaName)
						.collect(toSet());
	}

	Collection<MetaDataForeignKeyConstraint> foreignKeys() {
		return unmodifiableList(foreignKeys);
	}

	@Override
	public String toString() {
		return schema.name() + "." + tableName;
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (object == null || getClass() != object.getClass()) {
			return false;
		}

		MetaDataTable table = (MetaDataTable) object;

		return Objects.equals(schema, table.schema()) && Objects.equals(tableName, table.tableName());
	}

	@Override
	public int hashCode() {
		return Objects.hash(schema, tableName);
	}

	void resolveForeignKeys(Map<String, MetaDataSchema> schemas) {
		for (MetaDataForeignKeyColumn foreignKeyColumn : foreignKeyColumns) {
			if (referencesAlias(foreignKeyColumn, schemas)) {
				continue;
			}
			MetaDataTable referencedTable = referencedTable(foreignKeyColumn, schemas).orElseThrow(() ->
							new IllegalStateException("Referenced table not found: " + foreignKeyColumn.pkSchemaName() + "." + foreignKeyColumn.pkTableName()));
			if (foreignKeyColumn.keySeq() == 1) {
				foreignKeys.add(new MetaDataForeignKeyConstraint(foreignKeyColumn.fkName(), referencedTable));
			}
			foreignKeyConstraint(foreignKeyColumn, referencedTable).addReference(columns.get(foreignKeyColumn.fkColumnName()),
							referencedTable.columns.get(foreignKeyColumn.pkColumnName()));
		}
	}

	//The first one of the name, to the table, next in line for a column in this position, the columns being ordered by the
	//table and the position, those of foreign keys to the same table taking turns, in the order of the keys if unnamed
	private MetaDataForeignKeyConstraint foreignKeyConstraint(MetaDataForeignKeyColumn foreignKeyColumn, MetaDataTable referencedTable) {
		return foreignKeys.stream()
						.filter(foreignKey -> Objects.equals(foreignKey.name(), foreignKeyColumn.fkName()))
						.filter(foreignKey -> foreignKey.referencedTable().equals(referencedTable))
						.filter(foreignKey -> foreignKey.references().size() == foreignKeyColumn.keySeq() - 1)
						.findFirst()
						.orElseThrow(() -> new IllegalStateException("Foreign key not found: " + foreignKeyColumn.fkName() + ", " + foreignKeyColumn.fkColumnName()));
	}

	private boolean referencesExternalSchema(MetaDataForeignKeyColumn foreignKeyColumn) {
		return !foreignKeyColumn.pkSchemaName().equals(schema.name());
	}

	//Db2 reports a foreign key for each alias of the table it references, along with the table, the aliases not among the tables
	private boolean referencesAlias(MetaDataForeignKeyColumn foreignKeyColumn, Map<String, MetaDataSchema> schemas) {
		return !referencedTable(foreignKeyColumn, schemas).isPresent() && foreignKeyColumns.stream()
						.filter(column -> Objects.equals(column.fkName(), foreignKeyColumn.fkName()))
						.anyMatch(column -> referencedTable(column, schemas).isPresent());
	}

	private static Optional<MetaDataTable> referencedTable(MetaDataForeignKeyColumn foreignKeyColumn, Map<String, MetaDataSchema> schemas) {
		return Optional.ofNullable(schemas.get(foreignKeyColumn.pkSchemaName()).tables().get(foreignKeyColumn.pkTableName()));
	}

	static final class TablePacker implements ResultPacker<MetaDataTable> {

		private final MetaDataSchema schema;
		private final DatabaseMetaData metaData;

		TablePacker(MetaDataSchema schema, DatabaseMetaData metaData) {
			this.schema = schema;
			this.metaData = metaData;
		}

		@Override
		public List<MetaDataTable> pack(ResultSet resultSet) throws SQLException {
			List<MetaDataTable> tables = new ArrayList<>();
			while (resultSet.next()) {
				if (schema.contains(resultSet)) {
					tables.add(get(resultSet));
				}
			}

			return tables;
		}

		@Override
		public MetaDataTable get(ResultSet resultSet) throws SQLException {
			String tableName = resultSet.getString("TABLE_NAME");
			String remarks = resultSet.getString("REMARKS");
			String tableType = resultSet.getString("TABLE_TYPE");
			List<MetaDataPrimaryKeyColumn> primaryKeyColumns = primaryKeyColumns(schema, metaData, tableName);
			List<MetaDataForeignKeyColumn> foreignKeyColumns = foreignKeyColumns(schema, metaData, tableName);
			List<MetaDataColumn> columns = columns(schema, metaData, tableName, primaryKeyColumns, foreignKeyColumns);

			return new MetaDataTable(schema, tableName, tableType, remarks, columns, foreignKeyColumns);
		}

		private static List<MetaDataPrimaryKeyColumn> primaryKeyColumns(MetaDataSchema schema, DatabaseMetaData metaData,
																																		String tableName) throws SQLException {
			try (ResultSet resultSet = metaData.getPrimaryKeys(schema.catalog(), schema.schemaPattern(), tableName)) {
				return new MetaDataPrimaryKeyColumn.PrimaryKeyColumnPacker().pack(resultSet);
			}
		}

		private static List<MetaDataForeignKeyColumn> foreignKeyColumns(MetaDataSchema schema, DatabaseMetaData metaData,
																																		String tableName) throws SQLException {
			try (ResultSet resultSet = metaData.getImportedKeys(schema.catalog(), schema.schemaPattern(), tableName)) {
				return new ForeignKeyColumnPacker(schema).pack(resultSet);
			}
		}

		private static List<MetaDataColumn> columns(MetaDataSchema schema, DatabaseMetaData metaData,
																								String tableName, List<MetaDataPrimaryKeyColumn> primaryKeyColumns,
																								List<MetaDataForeignKeyColumn> foreignKeyColumns) throws SQLException {
			try (ResultSet resultSet = metaData.getColumns(schema.catalog(), schema.schemaPattern(), tableName, null)) {
				ColumnPacker packer = new ColumnPacker(primaryKeyColumns, foreignKeyColumns, metaData.getDatabaseProductName());
				List<MetaDataColumn> columns = new ArrayList<>();
				while (resultSet.next()) {
					//the table name being a pattern as well, see MetaDataSchema.contains()
					if (schema.contains(resultSet) && tableName.equals(resultSet.getString("TABLE_NAME"))) {
						columns.add(packer.get(resultSet));
					}
				}

				return columns;
			}
		}
	}
}
