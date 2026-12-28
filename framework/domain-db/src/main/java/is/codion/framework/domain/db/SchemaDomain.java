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
import is.codion.framework.domain.DomainModel;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.AttributeDefinition;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKeyDefinition;

import org.jspecify.annotations.Nullable;

import java.sql.DatabaseMetaData;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static is.codion.common.utilities.Text.nullOrEmpty;
import static is.codion.framework.domain.DomainType.domainType;
import static is.codion.framework.domain.entity.attribute.Column.Generator.identity;
import static is.codion.framework.domain.entity.attribute.ForeignKey.reference;
import static java.util.Collections.emptySet;
import static java.util.Collections.unmodifiableSet;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.*;

/**
 * A {@link DomainModel} generated from a database schema's {@link DatabaseMetaData}, with an
 * {@link is.codion.framework.domain.entity.EntityDefinition} per table and foreign keys derived
 * from the schema's referential constraints. The basis for the domain generator tooling.
 * For instances use the available factory methods.
 * <p>
 * The domain is named after the schema. A database reporting neither schemas nor catalogs, SQLite, has its tables in the
 * schema {@code NO_SCHEMA}, the domain then named after the database file, without its extension, {@code library} for
 * {@code jdbc:sqlite:/data/library.db}, a character not valid in a java name replaced by an underscore, or after the
 * schema for a database without a file, in memory or temporary.
 * @see #schemaDomain(DatabaseMetaData, String)
 * @see #schemaDomain(DatabaseMetaData, String, SchemaSettings)
 */
public final class SchemaDomain extends DomainModel {

	private static final int MAXIMUM_COLUMN_SIZE = 2_147_483_647;

	private final Map<MetaDataTable, EntityType> tableEntityTypes = new HashMap<>();

	private final SchemaSettings settings;
	private final Identifiers identifiers;

	private SchemaDomain(DatabaseMetaData metaData, String schemaName, SchemaSettings settings) throws SQLException {
		this(metaData, new MetaDataModel(metaData, schemaName).schema(), settings,
						new Identifiers(metaData, settings.lowerCaseIdentifiers()));
	}

	private SchemaDomain(DatabaseMetaData metaData, MetaDataSchema schema, SchemaSettings settings,
											 Identifiers identifiers) throws SQLException {
		super(domainType(domainName(metaData, schema, identifiers)));
		this.settings = settings;
		this.identifiers = identifiers;
		validateForeignKeys(false);
		schema.tables().values().forEach(this::defineEntity);
	}

	/**
	 * Factory method for creating a new {@link SchemaDomain} instance.
	 * @param metaData the database metadata
	 * @param schemaName the schema name
	 * @return a new {@link SchemaDomain} instance
	 */
	public static SchemaDomain schemaDomain(DatabaseMetaData metaData, String schemaName) {
		return schemaDomain(metaData, schemaName, SchemaSettings.builder().build());
	}

	/**
	 * Factory method for creating a new {@link SchemaDomain} instance.
	 * @param metaData the database metadata
	 * @param schemaName the schema name
	 * @param settings the configuration
	 * @return a new {@link SchemaDomain} instance
	 */
	public static SchemaDomain schemaDomain(DatabaseMetaData metaData, String schemaName, SchemaSettings settings) {
		try {
			return new SchemaDomain(requireNonNull(metaData), requireNonNull(schemaName), requireNonNull(settings));
		}
		catch (SQLException e) {
			throw new DatabaseException(e);
		}
	}

	/**
	 * Returns the types the columns of a result map to, as the columns of a table do, from the type code and the type
	 * name the driver reports for each, the precision and scale standing for the column size and decimal digits.
	 * Some types depend on the database, a MySQL or MariaDB {@code timestamp} being an {@link java.time.Instant}.
	 * @param metaData the metadata of a result
	 * @param productName the database product name, see {@link DatabaseMetaData#getDatabaseProductName()}
	 * @return the type of each column of the result, in order, {@link Object} for an unknown type
	 * @throws DatabaseException in case of an exception
	 */
	public static List<Class<?>> columnTypes(ResultSetMetaData metaData, String productName) {
		requireNonNull(metaData);
		requireNonNull(productName);
		try {
			List<Class<?>> types = new ArrayList<>(metaData.getColumnCount());
			for (int column = 1; column <= metaData.getColumnCount(); column++) {
				types.add(MetaDataColumn.columnType(metaData.getColumnType(column), metaData.getColumnTypeName(column),
								metaData.getPrecision(column), metaData.getScale(column), productName));
			}

			return types;
		}
		catch (SQLException e) {
			throw new DatabaseException(e);
		}
	}

	/**
	 * @param entityType the entity type
	 * @return the table type for the given entity type, table or view
	 */
	public String tableType(EntityType entityType) {
		return tableEntityTypes.entrySet().stream()
						.filter(entry -> entry.getValue().equals(entityType))
						.findFirst()
						.map(Map.Entry::getKey)
						.map(MetaDataTable::tableType)
						.orElseThrow(IllegalArgumentException::new);
	}

	private void defineEntity(MetaDataTable table) {
		if (!tableEntityTypes.containsKey(table)) {
			boolean view = table.tableType().toLowerCase(Locale.ROOT).contains("view");
			String tableName = table.tableName();
			// For views, create a clean name for caption by removing prefix/suffix
			String captionName = tableName;
			if (view) {
				captionName = removePrefix(captionName, settings.viewPrefix());
				captionName = removeSuffix(captionName, settings.viewSuffix());
			}
			String entityTypeName = identifiers.tableName(table.schema(), tableName);
			EntityType entityType = type().entityType(table.schema().none() ? entityTypeName :
							identifiers.tableName(table.schema(), table.schema().name()) + "." + entityTypeName);
			tableEntityTypes.put(table, entityType);
			table.foreignKeys().stream()
							.map(MetaDataForeignKeyConstraint::referencedTable)
							.filter(referencedTable -> !referencedTable.equals(table))
							.forEach(this::defineEntity);
			defineEntity(table, entityType, captionName, view);
		}
	}

	private void defineEntity(MetaDataTable table, EntityType entityType, String captionName, boolean view) {
		List<AttributeDefinition.Builder<?, ?>> attributeDefinitionBuilders = defineAttributes(table, entityType, new ArrayList<>(table.foreignKeys()));
		if (!attributeDefinitionBuilders.isEmpty()) {
			EntityDefinition.Builder entityDefinitionBuilder = entityType.as().attributes(attributeDefinitionBuilders);
			String tableName = table.schema().none() ? identifiers.tableSql(table.schema(), table.tableName()) :
							identifiers.tableSql(table.schema(), table.schema().name()) + "." + identifiers.tableSql(table.schema(), table.tableName());
			if (!tableName.equals(entityType.name())) {
				entityDefinitionBuilder.table(tableName);
			}
			entityDefinitionBuilder.caption(caption(captionName));
			if (!nullOrEmpty(table.comment())) {
				entityDefinitionBuilder.description(table.comment());
			}
			entityDefinitionBuilder.readOnly(view);
			add(entityDefinitionBuilder.build());
		}
	}

	private List<AttributeDefinition.Builder<?, ?>> defineAttributes(MetaDataTable table, EntityType entityType,
																																	 Collection<MetaDataForeignKeyConstraint> foreignKeyConstraints) {
		Map<MetaDataColumn, MetaDataForeignKeyConstraint> owners = owners(foreignKeyConstraints);
		Map<MetaDataForeignKeyConstraint, String> foreignKeyNames = foreignKeyNames(foreignKeyConstraints);
		List<AttributeDefinition.Builder<?, ?>> builders = new ArrayList<>();
		List<AttributeDefinition.Builder<?, ?>> auditColumnBuilders = new ArrayList<>();
		table.columns().forEach(column -> {
			ColumnDefinition.Builder<?, ?> columnDefinitionBuilder = columnDefinitionBuilder(column, entityType);
			if (settings.auditColumnNames().contains(column.name().toLowerCase(Locale.ROOT))) {
				columnDefinitionBuilder.readOnly(true);
				if (settings.hideAuditColumns()) {
					columnDefinitionBuilder.hidden(true);
				}
				auditColumnBuilders.add(columnDefinitionBuilder);
			}
			else {
				builders.add(columnDefinitionBuilder);
			}
			if (column.foreignKeyColumn()) {
				//each foreign key this is the last column of, two of them ending on the same column
				List<MetaDataForeignKeyConstraint> ending = foreignKeyConstraints.stream()
								.filter(foreignKeyConstraint -> lastKeyColumn(foreignKeyConstraint, column))
								.collect(toList());
				ending.forEach(foreignKeyConstraint -> {
					//we add the foreign key just below it
					foreignKeyConstraints.remove(foreignKeyConstraint);
					builders.add(foreignKeyDefinitionBuilder(foreignKeyConstraint, foreignKeyNames.get(foreignKeyConstraint), entityType, owners));
				});
			}
		});
		builders.addAll(auditColumnBuilders);

		return builders;
	}

	private AttributeDefinition.Builder<?, ?> foreignKeyDefinitionBuilder(MetaDataForeignKeyConstraint foreignKeyConstraint, String name,
																																				EntityType entityType, Map<MetaDataColumn, MetaDataForeignKeyConstraint> owners) {
		MetaDataTable referencedTable = foreignKeyConstraint.referencedTable();
		EntityType referencedEntityType = tableEntityTypes.get(referencedTable);
		ForeignKey foreignKey = entityType.foreignKey(name,
						foreignKeyConstraint.references().entrySet().stream()
										.map(entry -> reference(column(entityType, entry.getKey()), column(referencedEntityType, entry.getValue())))
										.collect(toList()));
		ForeignKeyDefinition.Builder builder = foreignKey.as().foreignKey()
						.caption(caption(referencedTable.tableName()));
		//reading the columns it shares with a foreign key setting them
		foreignKeyConstraint.references().keySet().stream()
						.filter(column -> owners.get(column) != foreignKeyConstraint)
						.forEach(column -> builder.readOnly(column(entityType, column)));

		return builder;
	}

	// The foreign key setting each column the given ones reference by, a column shared by foreign keys being read-only in
	// all of them but one: the one with the fewest columns, the first among equals, the others reading it
	private static Map<MetaDataColumn, MetaDataForeignKeyConstraint> owners(Collection<MetaDataForeignKeyConstraint> foreignKeyConstraints) {
		Map<MetaDataColumn, MetaDataForeignKeyConstraint> owners = new HashMap<>();
		for (MetaDataForeignKeyConstraint foreignKeyConstraint : foreignKeyConstraints) {
			for (MetaDataColumn column : foreignKeyConstraint.references().keySet()) {
				MetaDataForeignKeyConstraint owner = owners.get(column);
				if (owner == null || foreignKeyConstraint.references().size() < owner.references().size()) {
					owners.put(column, foreignKeyConstraint);
				}
			}
		}

		return owners;
	}

	private ColumnDefinition.Builder<?, ?> columnDefinitionBuilder(MetaDataColumn metadataColumn, EntityType entityType) {
		String caption = caption(metadataColumn.name());
		Column<?> column = column(entityType, metadataColumn);
		ColumnDefinition.Builder<?, ?> builder;
		if (metadataColumn.primaryKeyColumn()) {
			builder = column.as().primaryKey(metadataColumn.primaryKeyIndex() - 1);
		}
		else {
			builder = column.as().column().caption(caption);
		}
		if (identifiers.quoted(metadataColumn.name())) {
			builder.name(identifiers.sql(metadataColumn.name()));
		}
		if (metadataColumn.autoIncrement()) {
			builder.generator(identity());
		}
		if (!metadataColumn.primaryKeyColumn() && metadataColumn.nullable() == DatabaseMetaData.columnNoNulls) {
			builder.nullable(false);
		}
		if (column.type().isString() && metadataColumn.columnSize() > 0 && metadataColumn.columnSize() < MAXIMUM_COLUMN_SIZE) {
			builder.maximumLength(metadataColumn.columnSize());
		}
		if (column.type().isDecimal() && metadataColumn.decimalDigits() >= 1) {
			builder.fractionDigits(metadataColumn.decimalDigits());
		}
		if (!metadataColumn.primaryKeyColumn() && metadataColumn.defaultValue() != null) {
			builder.withDefault(true);
		}
		if (!nullOrEmpty(metadataColumn.comment())) {
			builder.description(metadataColumn.comment());
		}

		return builder;
	}

	private <T> Column<T> column(EntityType entityType, MetaDataColumn column) {
		return (Column<T>) entityType.column(identifiers.name(column.name()), column.type());
	}

	// verbatimLocality -> Verbatim locality, COUNTRY_CITY -> Country city
	private static String caption(String name) {
		String caption = name
						.replaceAll("([a-z0-9])([A-Z])", "$1 $2")
						.replaceAll("([A-Z]+)([A-Z][a-z])", "$1 $2")
						.toLowerCase(Locale.ROOT).replace("_", " ");

		return caption.substring(0, 1).toUpperCase(Locale.ROOT) + caption.substring(1);
	}

	private static boolean lastKeyColumn(MetaDataForeignKeyConstraint foreignKeyConstraint, MetaDataColumn column) {
		return foreignKeyConstraint.references().keySet().stream()
						.mapToInt(MetaDataColumn::position)
						.max()
						.orElse(-1) == column.position();
	}

	// The name of each foreign key, its columns' names joined, the referenced table's name added where another of the
	// given ones has the same columns, two foreign keys from one column say
	private Map<MetaDataForeignKeyConstraint, String> foreignKeyNames(Collection<MetaDataForeignKeyConstraint> foreignKeyConstraints) {
		Map<String, Long> columnNameCounts = foreignKeyConstraints.stream()
						.collect(groupingBy(this::createForeignKeyName, counting()));
		Map<MetaDataForeignKeyConstraint, String> names = new HashMap<>();
		for (MetaDataForeignKeyConstraint foreignKeyConstraint : foreignKeyConstraints) {
			String name = createForeignKeyName(foreignKeyConstraint);
			if (columnNameCounts.get(name) > 1) {
				name = name + "_" + foreignKeyNamePart(foreignKeyConstraint.referencedTable().tableName());
			}
			names.put(foreignKeyConstraint, name + (settings.lowerCaseIdentifiers() ? "_fk" : "_FK"));
		}

		return names;
	}

	private String createForeignKeyName(MetaDataForeignKeyConstraint foreignKeyConstraint) {
		return foreignKeyConstraint.references().keySet().stream()
						.map(MetaDataColumn::name)
						.map(this::foreignKeyNamePart)
						.map(this::removePrimaryKeyColumnSuffix)
						.collect(joining("_"));
	}

	// a case sensitive name keeping its case, the others in upper case, or lower case with lowerCaseIdentifiers()
	private String foreignKeyNamePart(String name) {
		if (identifiers.caseSensitive(name)) {
			return name;
		}

		return settings.lowerCaseIdentifiers() ? name.toLowerCase(Locale.ROOT) : name.toUpperCase(Locale.ROOT);
	}

	private String removePrimaryKeyColumnSuffix(String columnName) {
		return removeSuffix(columnName, settings.primaryKeyColumnSuffix());
	}

	private static String removeSuffix(String name, String suffix) {
		return name.toLowerCase(Locale.ROOT).endsWith(suffix.toLowerCase(Locale.ROOT)) ?
						name.substring(0, name.length() - suffix.length()) : name;
	}

	private static String removePrefix(String name, String prefix) {
		return name.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT)) ?
						name.substring(prefix.length()) : name;
	}

	// the schema name, or for a database without schemas the name of its file, see databaseName()
	private static String domainName(DatabaseMetaData metaData, MetaDataSchema schema, Identifiers identifiers) throws SQLException {
		if (schema.none()) {
			String url = metaData.getURL();
			String databaseName = url == null ? null : databaseName(url);
			if (databaseName != null) {
				return databaseName;
			}
		}

		return identifiers.tableName(schema, schema.name());
	}

	/**
	 * @param url the database url
	 * @return the name of the database file, without its extension and any parameters, a character not valid in a java
	 * name replaced by an underscore, {@code jdbc:sqlite:/data/fieldbook-sync.db?mode=ro} being {@code fieldbook_sync},
	 * null for a database without a file, in memory or temporary, or a name not starting as a java name does
	 */
	static @Nullable String databaseName(String url) {
		String path = url;
		int parameters = path.indexOf('?');
		if (parameters >= 0) {
			path = path.substring(0, parameters);
		}
		String name = path.substring(Math.max(path.lastIndexOf(':'), Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'))) + 1);
		int extension = name.lastIndexOf('.');
		if (extension > 0) {
			name = name.substring(0, extension);
		}
		if (name.isEmpty() || !Character.isJavaIdentifierStart(name.charAt(0))) {
			return null;
		}
		StringBuilder builder = new StringBuilder(name.length());
		name.chars().forEach(character -> builder.append(Character.isJavaIdentifierPart(character) ? (char) character : '_'));

		return builder.toString();
	}

	/**
	 * How the database stores identifiers, folding unquoted ones to upper or lower case, so that one which isn't in
	 * that case was created quoted, its case part of its name, and can only be reached quoted.
	 */
	private static final class Identifiers {

		private static final Pattern PLAIN = Pattern.compile("\\p{L}[\\p{L}\\p{N}_]*");

		private final boolean upperCase;
		private final boolean lowerCase;
		private final boolean mixedCase;
		private final String quote;
		private final boolean lowerCaseNames;

		private Identifiers(DatabaseMetaData metaData, boolean lowerCaseNames) throws SQLException {
			this.upperCase = metaData.storesUpperCaseIdentifiers();
			this.lowerCase = metaData.storesLowerCaseIdentifiers();
			this.mixedCase = metaData.supportsMixedCaseIdentifiers();
			String quoteString = metaData.getIdentifierQuoteString();
			// a space if quoting identifiers isn't supported
			this.quote = quoteString == null ? "" : quoteString.trim();
			this.lowerCaseNames = lowerCaseNames;
		}

		/**
		 * @param identifier the identifier
		 * @return true if the identifier isn't in the case the database folds unquoted identifiers to
		 */
		private boolean caseSensitive(String identifier) {
			return !quote.isEmpty() && ((upperCase && !identifier.equals(identifier.toUpperCase(Locale.ROOT)))
							|| (lowerCase && !identifier.equals(identifier.toLowerCase(Locale.ROOT))));
		}

		/**
		 * @param identifier the identifier
		 * @return true if the identifier can only be reached quoted, being case sensitive, a reserved word or containing
		 * a character other than letters, digits and underscores, or starting with other than a letter
		 */
		private boolean quoted(String identifier) {
			return !quote.isEmpty() && (caseSensitive(identifier) || ReservedWords.reserved(identifier) || !PLAIN.matcher(identifier).matches());
		}

		/**
		 * @param identifier the identifier
		 * @return the name in the domain, in lower case if configured so, unless case sensitive
		 */
		private String name(String identifier) {
			return lowerCaseNames && !caseSensitive(identifier) ? identifier.toLowerCase(Locale.ROOT) : identifier;
		}

		/**
		 * @param identifier the identifier
		 * @return the identifier as used in SQL, quoted if required, otherwise its name in the domain
		 */
		private String sql(String identifier) {
			return quoted(identifier) ? quote(identifier) : name(identifier);
		}

		/**
		 * MySQL and MariaDB have case sensitive table and catalog names on Linux, quoted or not, but not column names.
		 * The drivers of SQL Server and SQLite always report names as case sensitive, by default they are not.
		 * @param schema the schema
		 * @param identifier the name of the schema or of a table in it
		 * @return the name in the domain, in its own case if table names are case sensitive, see {@link #name(String)}
		 */
		private String tableName(MetaDataSchema schema, String identifier) {
			return mixedCase && schema.catalog() != null ? identifier : name(identifier);
		}

		/**
		 * @param schema the schema
		 * @param identifier the name of the schema or of a table in it
		 * @return the identifier as used in SQL, quoted if required, otherwise its name in the domain
		 */
		private String tableSql(MetaDataSchema schema, String identifier) {
			return quoted(identifier) ? quote(identifier) : tableName(schema, identifier);
		}

		private String quote(String identifier) {
			return quote + identifier.replace(quote, quote + quote) + quote;
		}
	}

	/**
	 * Specifies the settings used when deriving a domain model from a database schema.
	 * @see #builder()
	 */
	public interface SchemaSettings {

		String primaryKeyColumnSuffix();

		String viewSuffix();

		String viewPrefix();

		Collection<String> auditColumnNames();

		boolean hideAuditColumns();

		boolean lowerCaseIdentifiers();

		/**
		 * @return a new builder
		 */
		static Builder builder() {
			return new DefaultSchemaSettings.DefaultBuilder();
		}

		/**
		 * Builds a {@link SchemaSettings} instance.
		 */
		interface Builder {

			Builder primaryKeyColumnSuffix(String primaryKeyColumnSuffix);

			Builder viewSuffix(String viewSuffix);

			Builder viewPrefix(String viewPrefix);

			Builder auditColumnNames(String... auditColumnNames);

			Builder hideAuditColumns(boolean hideAuditColumns);

			Builder lowerCaseIdentifiers(boolean lowerCaseIdentifiers);

			SchemaSettings build();
		}
	}

	private static final class DefaultSchemaSettings implements SchemaSettings {

		private final String primaryKeyColumnSuffix;
		private final String viewSuffix;
		private final String viewPrefix;
		private final Collection<String> auditColumnNames;
		private final boolean hideAuditColumns;
		private final boolean lowerCaseIdentifiers;

		private DefaultSchemaSettings(DefaultBuilder builder) {
			this.primaryKeyColumnSuffix = builder.primaryKeyColumnSuffix;
			this.auditColumnNames = builder.auditColumnNames;
			this.hideAuditColumns = builder.hideAuditColumns;
			this.viewSuffix = builder.viewSuffix;
			this.viewPrefix = builder.viewPrefix;
			this.lowerCaseIdentifiers = builder.lowerCaseIdentifiers;
		}

		@Override
		public String primaryKeyColumnSuffix() {
			return primaryKeyColumnSuffix;
		}

		@Override
		public String viewSuffix() {
			return viewSuffix;
		}

		@Override
		public String viewPrefix() {
			return viewPrefix;
		}

		@Override
		public Collection<String> auditColumnNames() {
			return auditColumnNames;
		}

		@Override
		public boolean lowerCaseIdentifiers() {
			return lowerCaseIdentifiers;
		}

		@Override
		public boolean hideAuditColumns() {
			return hideAuditColumns;
		}

		private static final class DefaultBuilder implements Builder {

			private String primaryKeyColumnSuffix = "";
			private String viewSuffix = "";
			private String viewPrefix = "";
			private Collection<String> auditColumnNames = emptySet();
			private boolean hideAuditColumns = false;
			private boolean lowerCaseIdentifiers = true;

			@Override
			public Builder primaryKeyColumnSuffix(String primaryKeyColumnSuffix) {
				this.primaryKeyColumnSuffix = primaryKeyColumnSuffix == null ? "" : primaryKeyColumnSuffix;
				return this;
			}

			@Override
			public Builder viewSuffix(String viewSuffix) {
				this.viewSuffix = viewSuffix == null ? "" : viewSuffix;
				return this;
			}

			@Override
			public Builder viewPrefix(String viewPrefix) {
				this.viewPrefix = viewPrefix == null ? "" : viewPrefix;
				return this;
			}

			@Override
			public Builder auditColumnNames(String... auditColumnNames) {
				requireNonNull(auditColumnNames);
				this.auditColumnNames = unmodifiableSet(Arrays.stream(auditColumnNames)
								.map(String::trim)
								.map(columnName -> columnName.toLowerCase(Locale.ROOT))
								.collect(toSet()));
				return this;
			}

			@Override
			public Builder hideAuditColumns(boolean hideAuditColumns) {
				this.hideAuditColumns = hideAuditColumns;
				return this;
			}

			@Override
			public Builder lowerCaseIdentifiers(boolean lowerCaseIdentifiers) {
				this.lowerCaseIdentifiers = lowerCaseIdentifiers;
				return this;
			}

			@Override
			public SchemaSettings build() {
				return new DefaultSchemaSettings(this);
			}
		}
	}
}
