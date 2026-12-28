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
 * Copyright (c) 2019 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity.attribute;

import is.codion.common.db.database.Database;
import is.codion.common.db.database.GetValue;
import is.codion.common.db.database.SetValue;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.attribute.Column.Converter;
import is.codion.framework.domain.entity.attribute.Column.Generator;
import is.codion.framework.domain.internal.ReferencedValue;
import is.codion.framework.domain.internal.Subquery;

import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Time;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static java.util.Arrays.asList;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toList;

sealed class DefaultColumnDefinition<T> extends AbstractValueAttributeDefinition<T> implements ColumnDefinition<T>
				permits DefaultColumnDefinition.ReferencedValueDefinition {

	@Serial
	private static final long serialVersionUID = 1;

	private static final String COLUMN_EXPRESSION = "column expression";
	private static final Converter<Object, Object> DEFAULT_CONVERTER = new DefaultConverter();
	private static final Converter<Instant, OffsetDateTime> INSTANT_CONVERTER = new InstantConverter();
	private static final Converter<BigInteger, BigDecimal> BIG_INTEGER_CONVERTER = new BigIntegerConverter();
	private static final Map<Class<?>, Integer> TYPE_MAP = createTypeMap();
	// Share their SQL type with a java.time class, which the database getter and setter for that type handle,
	// these are therefore read and written as objects
	private static final Set<Class<?>> JAVA_SQL_TEMPORAL = new HashSet<>(asList(java.sql.Date.class, Time.class, Timestamp.class));

	private final int sqlType;
	private final int keyIndex;
	private final boolean withDefault;
	private final boolean insertable;
	private final boolean updatable;
	private final boolean searchable;
	private final boolean groupBy;
	private final boolean aggregate;
	private final boolean selected;
	private final boolean generated;

	// Transient, and thereby false in a definition a client receives from a server,
	// the transient fields below staying on the server, null in such a definition
	private final transient boolean local;
	private final transient String name;
	private final transient String label;// The name a result set knows the column by, the name unquoted
	private final transient String expression;
	private final transient Converter<T, Object> converter;
	private final transient @Nullable Generator<T> generator;
	private final transient @Nullable Class<?> objectType;// The class of the raw column value when read as an object

	// Given, or null to resolve them from the database, the one a value is read from or written to, a domain possibly
	// used with more than one, such as a row copied from one to another
	private final transient @Nullable GetValue<Object> getValue;
	private final transient @Nullable SetValue<Object> setValue;
	private transient volatile @Nullable Resolved<GetValue<Object>> resolvedGetValue;
	private transient volatile @Nullable Resolved<SetValue<Object>> resolvedSetValue;

	private DefaultColumnDefinition(DefaultColumnDefinitionBuilder<T, ?> builder) {
		super(builder);
		this.sqlType = builder.sqlType;
		this.keyIndex = builder.keyIndex;
		this.withDefault = builder.withDefault;
		this.insertable = builder.insertable;
		this.updatable = builder.updatable;
		this.searchable = builder.searchable;
		this.local = true;
		this.name = builder.name;
		this.label = unquote(builder.name);
		this.expression = builder.expression == null ? builder.name : builder.expression;
		this.objectType = builder.objectType;
		this.getValue = builder.getValue;
		this.setValue = builder.setValue;
		this.converter = builder.converter;
		this.generator = builder.generator;
		this.generated = builder.generator != null;
		this.groupBy = builder.groupBy;
		this.aggregate = builder.aggregate;
		this.selected = builder.selected;
	}

	@Override
	public Column<T> attribute() {
		return (Column<T>) super.attribute();
	}

	@Override
	public String name() {
		requireLocal("column name");

		return name;
	}

	@Override
	public String expression() {
		requireLocal(COLUMN_EXPRESSION);

		return expression;
	}

	@Override
	public int sqlType() {
		return sqlType;
	}

	@Override
	public boolean generated() {
		return generated;
	}

	@Override
	public Generator<T> generator() {
		requireLocal("generator");
		if (generator == null) {
			throw new IllegalStateException("Generator is not available");
		}

		return generator;
	}

	@Override
	public <C> Converter<T, C> converter() {
		requireLocal("converter");

		return (Converter<T, C>) converter;
	}

	@Override
	public boolean withDefault() {
		return withDefault;
	}

	@Override
	public boolean insertable() {
		return insertable;
	}

	@Override
	public boolean updatable() {
		return updatable;
	}

	@Override
	public boolean readOnly() {
		return !insertable && !updatable;
	}

	@Override
	public int keyIndex() {
		return keyIndex;
	}

	@Override
	public boolean groupBy() {
		return groupBy;
	}

	@Override
	public boolean aggregate() {
		return aggregate;
	}

	@Override
	public boolean selected() {
		return selected;
	}

	@Override
	public boolean primaryKey() {
		return keyIndex >= 0;
	}

	@Override
	public boolean searchable() {
		return searchable;
	}

	@Override
	public @Nullable T get(ResultSet resultSet, int index, Database database) throws SQLException {
		requireLocal("result set getter");
		Object value = (getValue == null ? getValue(database) : getValue).get(resultSet, index);
		if (value != null || converter.handlesNull()) {
			return converter.fromColumn(value);
		}

		return null;
	}

	@Override
	public @Nullable T get(ResultSet resultSet, Database database) throws SQLException {
		requireLocal("result set getter");

		return get(resultSet, columnIndex(resultSet), database);
	}

	@Override
	public void set(PreparedStatement statement, int index, @Nullable T value, Database database) throws SQLException {
		requireLocal("statement parameter setter");
		(setValue == null ? setValue(database) : setValue).set(statement, index, columnValue(value, statement));
	}

	private int columnIndex(ResultSet resultSet) throws SQLException {
		try {
			return resultSet.findColumn(label);
		}
		catch (SQLException e) {
			// not supported for generated keys by Oracle, whose metadata does name them
			ResultSetMetaData metaData = resultSet.getMetaData();
			for (int i = 1; i <= metaData.getColumnCount(); i++) {
				if (label.equalsIgnoreCase(metaData.getColumnLabel(i))) {
					return i;
				}
			}
			throw e;
		}
	}

	private void requireLocal(String description) {
		if (!local) {
			throw new IllegalStateException("The " + description + " of " + attribute() +
							" is not available in a column definition received from a server");
		}
	}

	private @Nullable Object columnValue(@Nullable T value, PreparedStatement statement) throws SQLException {
		if (value != null || converter.handlesNull()) {
			return converter.toColumn(value, statement);
		}

		return null;
	}

	private static final class DefaultConverter implements Converter<Object, Object> {
		@Override
		public @Nullable Object toColumn(@Nullable Object value, Statement statement) {
			return value;
		}

		@Override
		public @Nullable Object fromColumn(@Nullable Object value) {
			return value;
		}
	}

	// An enum by the name of its constant, trimmed when read, as a CHAR column pads it, no constant's name having spaces
	private static final class EnumConverter<E extends Enum<E>> implements Converter<E, String> {

		private final Class<E> enumType;

		private EnumConverter(Class<E> enumType) {
			this.enumType = enumType;
		}

		@Override
		public String toColumn(E value, Statement statement) {
			return value.name();
		}

		@Override
		public E fromColumn(String columnValue) {
			return Enum.valueOf(enumType, columnValue.trim());
		}

		private static <T> Converter<T, String> instance(Column<T> column) {
			//noinspection rawtypes
			return new EnumConverter(column.type().get());
		}
	}

	/**
	 * An instant read and written as an offset date and time in UTC, which every database takes in a type holding an
	 * offset or an instant, the dialects of those without one keeping it in a timestamp, in UTC.
	 */
	private static final class InstantConverter implements Converter<Instant, OffsetDateTime> {

		@Override
		public OffsetDateTime toColumn(Instant value, Statement statement) {
			return value.atOffset(ZoneOffset.UTC);
		}

		@Override
		public Instant fromColumn(OffsetDateTime columnValue) {
			return columnValue.toInstant();
		}
	}

	/**
	 * A big integer read and written as a decimal, few drivers supporting one otherwise, any fraction left out when read.
	 */
	private static final class BigIntegerConverter implements Converter<BigInteger, BigDecimal> {

		@Override
		public BigDecimal toColumn(BigInteger value, Statement statement) {
			return new BigDecimal(value);
		}

		@Override
		public BigInteger fromColumn(BigDecimal columnValue) {
			return columnValue.toBigInteger();
		}
	}

	/**
	 * @param name the column name
	 * @return the name unquoted, the name itself if not quoted
	 */
	static String unquote(String name) {
		int last = name.length() - 1;
		if (last > 0) {
			char open = name.charAt(0);
			char close = name.charAt(last);
			if (((open == '"' || open == '`') && close == open) || (open == '[' && close == ']')) {
				// a closing quote within the name is doubled
				return name.substring(1, last).replace(new String(new char[] {close, close}), String.valueOf(close));
			}
		}

		return name;
	}

	private GetValue<Object> getValue(Database database) {
		Resolved<GetValue<Object>> resolved = resolvedGetValue;
		if (resolved == null || resolved.database != database) {
			resolved = new Resolved<>(database, (GetValue<Object>) (objectType == null ? database.getter(sqlType) : database.getter(objectType)));
			resolvedGetValue = resolved;
		}

		return resolved.value;
	}

	private SetValue<Object> setValue(Database database) {
		Resolved<SetValue<Object>> resolved = resolvedSetValue;
		if (resolved == null || resolved.database != database) {
			resolved = new Resolved<>(database, (SetValue<Object>) database.setter(sqlType));
			resolvedSetValue = resolved;
		}

		return resolved.value;
	}

	// A getter or setter with the database it was resolved from, together, so a thread never takes another's pair apart
	private static final class Resolved<V> {

		private final Database database;
		private final V value;

		private Resolved(Database database, V value) {
			this.database = database;
			this.value = value;
		}
	}

	private static Map<Class<?>, Integer> createTypeMap() {
		Map<Class<?>, Integer> typeMap = new HashMap<>();
		typeMap.put(Long.class, Types.BIGINT);
		typeMap.put(Integer.class, Types.INTEGER);
		typeMap.put(Short.class, Types.SMALLINT);
		typeMap.put(Double.class, Types.DOUBLE);
		typeMap.put(BigDecimal.class, Types.DECIMAL);
		typeMap.put(LocalDate.class, Types.DATE);
		typeMap.put(LocalTime.class, Types.TIME);
		typeMap.put(LocalDateTime.class, Types.TIMESTAMP);
		typeMap.put(OffsetTime.class, Types.TIME_WITH_TIMEZONE);
		typeMap.put(OffsetDateTime.class, Types.TIMESTAMP_WITH_TIMEZONE);
		typeMap.put(java.sql.Date.class, Types.DATE);
		typeMap.put(Time.class, Types.TIME);
		typeMap.put(Timestamp.class, Types.TIMESTAMP);
		typeMap.put(String.class, Types.VARCHAR);
		typeMap.put(Character.class, Types.CHAR);
		typeMap.put(Boolean.class, Types.BOOLEAN);
		typeMap.put(byte[].class, Types.BLOB);

		return typeMap;
	}

	static sealed class DefaultColumnDefinitionBuilder<T, B extends ColumnDefinition.Builder<T, B>>
					extends AbstractValueAttributeDefinitionBuilder<T, B> implements ColumnDefinition.Builder<T, B>
					permits AbstractReadOnlyColumnDefinitionBuilder {

		private final int keyIndex;

		private int sqlType;
		private boolean withDefault;
		private boolean insertable;
		private boolean updatable;
		private boolean searchable;
		private String name;
		private @Nullable String expression;
		private @Nullable Class<?> objectType;
		private @Nullable GetValue<Object> getValue;
		private @Nullable SetValue<Object> setValue;
		private Converter<T, Object> converter;
		private boolean groupBy;
		private boolean aggregate;
		private boolean selected;
		private @Nullable Generator<T> generator;

		DefaultColumnDefinitionBuilder(Column<T> column) {
			this(column, -1);
		}

		DefaultColumnDefinitionBuilder(Column<T> column, int keyIndex) {
			super(column, keyIndex < 0);
			this.keyIndex = keyIndex;
			this.sqlType = sqlType(column.type().get());
			this.withDefault = false;
			this.insertable = true;
			this.updatable = keyIndex < 0;
			this.searchable = false;
			this.name = column.name();
			this.objectType = objectType(column.type().get());
			this.setValue = setter(column.type().get());
			this.converter = (Converter<T, Object>) DEFAULT_CONVERTER;
			this.groupBy = false;
			this.aggregate = false;
			this.selected = true;
			if (column.type().isEnum()) {
				converter(String.class, EnumConverter.instance(column));
			}
			else if (column.type().isInstant()) {
				converter(OffsetDateTime.class, (Converter<T, OffsetDateTime>) INSTANT_CONVERTER);
			}
			else if (column.type().isBigInteger()) {
				converter(BigDecimal.class, (Converter<T, BigDecimal>) BIG_INTEGER_CONVERTER);
			}
		}

		@Override
		public ValueAttributeDefinition<T> build() {
			return new DefaultColumnDefinition<>(this);
		}

		@Override
		public final B generator(Generator<T> generator) {
			this.generator = requireNonNull(generator);
			return self();
		}

		@Override
		public final <C> B converter(Class<C> columnType, Converter<T, C> converter) {
			this.sqlType = sqlType(columnType);
			this.converter = (Converter<T, Object>) requireNonNull(converter);
			this.objectType = objectType(columnType);
			this.getValue = null;
			this.setValue = setter(columnType);
			return self();
		}

		@Override
		public final <C> B converter(Class<C> columnType, Converter<T, C> converter,
																 GetValue<C> getValue) {
			this.sqlType = sqlType(columnType);
			this.converter = (Converter<T, Object>) requireNonNull(converter);
			this.objectType = null;
			this.getValue = (GetValue<Object>) requireNonNull(getValue);
			this.setValue = setter(columnType);
			return self();
		}

		@Override
		public final <C> B converter(Class<C> columnType, Converter<T, C> converter,
																 SetValue<C> setValue) {
			this.sqlType = sqlType(columnType);
			this.converter = (Converter<T, Object>) requireNonNull(converter);
			this.objectType = objectType(columnType);
			this.getValue = null;
			this.setValue = (SetValue<Object>) requireNonNull(setValue);
			return self();
		}

		@Override
		public final <C> B converter(Class<C> columnType, Converter<T, C> converter,
																 GetValue<C> getValue, SetValue<C> setValue) {
			this.sqlType = sqlType(columnType);
			this.converter = (Converter<T, Object>) requireNonNull(converter);
			this.objectType = null;
			this.getValue = (GetValue<Object>) requireNonNull(getValue);
			this.setValue = (SetValue<Object>) requireNonNull(setValue);
			return self();
		}

		@Override
		public final B name(String name) {
			this.name = requireNonNull(name);
			return self();
		}

		@Override
		public B expression(String expression) {
			this.expression = requireNonNull(expression);
			return self();
		}

		@Override
		public final B withDefault(boolean withDefault) {
			this.withDefault = withDefault;
			return self();
		}

		@Override
		public B readOnly(boolean readOnly) {
			this.insertable = !readOnly;
			this.updatable = !readOnly;
			return self();
		}

		@Override
		public B insertable(boolean insertable) {
			this.insertable = insertable;
			return self();
		}

		@Override
		public B updatable(boolean updatable) {
			this.updatable = updatable;
			return self();
		}

		@Override
		public final B groupBy(boolean groupBy) {
			this.groupBy = groupBy;
			if (groupBy) {
				this.aggregate = false;
			}
			return self();
		}

		@Override
		public final B aggregate(boolean aggregate) {
			this.aggregate = aggregate;
			if (aggregate) {
				this.groupBy = false;
			}
			return self();
		}

		@Override
		public final B selected(boolean selected) {
			if (!selected && keyIndex >= 0) {
				throw new IllegalStateException("A primary key column is always selected: " + super.attribute());
			}
			this.selected = selected;
			return self();
		}

		@Override
		public final B searchable(boolean searchable) {
			if (searchable && !super.attribute().type().isString()) {
				throw new IllegalStateException("Searchable columns must be String based: " + super.attribute());
			}
			this.searchable = searchable;
			return self();
		}

		/**
		 * Returns the default sql type for the given class.
		 * @param columnType the column type class
		 * @return the corresponding sql type
		 */
		private static int sqlType(Class<?> columnType) {
			return TYPE_MAP.getOrDefault(requireNonNull(columnType), Types.OTHER);
		}

		// The class to read the raw column value as, via Database.getter(Class), or null to read it via the getter for
		// its SQL type, both resolved from the Database at read time. A class without an SQL type of its own is read as
		// an object, columnType being the class of the raw column value, the converter's if one is used, not the
		// attribute's.
		private static @Nullable Class<?> objectType(Class<?> columnType) {
			if (sqlType(columnType) == Types.OTHER || JAVA_SQL_TEMPORAL.contains(columnType)) {
				return columnType;
			}

			return null;
		}

		// A column-specific setter for the raw column value, or null to resolve the default setter for the SQL type
		// from the Database at write time.
		private static @Nullable SetValue<Object> setter(Class<?> columnType) {
			if (JAVA_SQL_TEMPORAL.contains(columnType)) {
				return new SetObject(sqlType(columnType));
			}

			return null;
		}
	}

	abstract static sealed class AbstractReadOnlyColumnDefinitionBuilder<T, B extends ColumnDefinition.Builder<T, B>>
					extends DefaultColumnDefinitionBuilder<T, B>
					permits DefaultSubqueryColumnDefinitionBuilder {

		protected AbstractReadOnlyColumnDefinitionBuilder(Column<T> column) {
			super(column);
			super.readOnly(true);
		}

		@Override
		public final B readOnly(boolean readOnly) {
			throw new UnsupportedOperationException("Read only by default: " + super.attribute());
		}

		@Override
		public final B insertable(boolean insertable) {
			throw new UnsupportedOperationException("Column is not insertable: " + super.attribute());
		}

		@Override
		public final B updatable(boolean updatable) {
			throw new UnsupportedOperationException("Column is not updatable: " + super.attribute());
		}
	}

	static final class DefaultSubqueryColumnDefinitionBuilder<T, B extends ColumnDefinition.Builder<T, B>>
					extends AbstractReadOnlyColumnDefinitionBuilder<T, B> {

		private final @Nullable ForeignKey foreignKey;
		private final @Nullable Column<T> value;

		DefaultSubqueryColumnDefinitionBuilder(Column<T> column, String subquery) {
			super(column);
			super.expression("(" + subquery + ")");
			this.foreignKey = null;
			this.value = null;
		}

		DefaultSubqueryColumnDefinitionBuilder(Column<T> column, ForeignKey foreignKey, Column<T> value) {
			super(column);
			if (!requireNonNull(foreignKey).entityType().equals(column.entityType())) {
				throw new IllegalArgumentException("Foreign key " + foreignKey + " is not from the same entity as " + column);
			}
			if (!requireNonNull(value).entityType().equals(foreignKey.referencedType())) {
				throw new IllegalArgumentException("Column " + value + " is not from the entity referenced by " + foreignKey);
			}
			this.foreignKey = foreignKey;
			this.value = value;
		}

		@Override
		public ValueAttributeDefinition<T> build() {
			return foreignKey == null || value == null ? super.build() : new ReferencedValueDefinition<>(this, foreignKey, value);
		}

		@Override
		public B expression(String expression) {
			throw new UnsupportedOperationException("Column expression can not be set on a subquery column: " + super.attribute());
		}
	}

	/**
	 * A subquery column containing a value from the row a foreign key references.
	 */
	static final class ReferencedValueDefinition<T> extends DefaultColumnDefinition<T> implements ReferencedValue {

		@Serial
		private static final long serialVersionUID = 1;

		private final transient ForeignKey foreignKey;
		private final transient Column<T> value;

		private transient @Nullable EntityDefinition definition;
		private transient @Nullable EntityDefinition referenced;

		private ReferencedValueDefinition(DefaultColumnDefinitionBuilder<T, ?> builder, ForeignKey foreignKey, Column<T> value) {
			super(builder);
			this.foreignKey = foreignKey;
			this.value = value;
		}

		@Override
		public ForeignKey foreignKey() {
			return foreignKey;
		}

		@Override
		public void referenced(EntityDefinition definition, EntityDefinition referenced) {
			// a different SQL type being a converter missing from either one
			if (referenced.columns().definition(value).sqlType() != sqlType()) {
				throw new IllegalArgumentException("The SQL type of " + attribute() + " differs from the one of " + value +
								", which it contains the value of, a converter must be specified for both");
			}
			this.definition = definition;
			this.referenced = referenced;
			preventCycle(new LinkedHashSet<>());
		}

		@Override
		public String expression() {
			super.requireLocal(COLUMN_EXPRESSION);
			if (definition == null || referenced == null) {
				throw new IllegalStateException("The expression of " + attribute() + " is not available, the entity referenced by "
								+ foreignKey + " has not been defined");
			}
			EntityDefinition.Columns columns = definition.columns();
			EntityDefinition.Columns referencedColumns = referenced.columns();

			return Subquery.value(foreignKey.references().stream()
											.map(reference -> columns.definition(reference.column()).expression())
											.collect(toList()),
							referencedColumns.definition(value).expression(),
							foreignKey.references().stream()
											.map(reference -> referencedColumns.definition(reference.referenced()).expression())
											.collect(toList()), referenced);
		}

		// The value referenced, or a foreign key column, may be such a column as well
		private void preventCycle(Set<Column<?>> path) {
			if (definition == null || referenced == null) {
				return;
			}
			if (!path.add(attribute())) {
				throw new IllegalStateException("Column containing its own value: " + path);
			}
			EntityDefinition.Columns columns = definition.columns();
			Stream.concat(foreignKey.references().stream()
											.map(reference -> columns.definition(reference.column())),
											Stream.of(referenced.columns().definition(value)))
							.filter(ReferencedValueDefinition.class::isInstance)
							.forEach(column -> ((ReferencedValueDefinition<?>) column).preventCycle(path));
			path.remove(attribute());
		}
	}

	private static final class SetObject implements SetValue<Object> {

		private final int sqlType;

		private SetObject(int sqlType) {
			this.sqlType = sqlType;
		}

		@Override
		public void set(PreparedStatement statement, int index, @Nullable Object value) throws SQLException {
			if (value == null) {
				statement.setNull(index, sqlType);
			}
			else {
				statement.setObject(index, value);
			}
		}
	}
}
