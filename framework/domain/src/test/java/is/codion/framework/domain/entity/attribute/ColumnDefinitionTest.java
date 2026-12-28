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
package is.codion.framework.domain.entity.attribute;

import is.codion.common.db.database.Database;
import is.codion.common.db.database.GetValue;
import is.codion.common.utilities.proxy.ProxyBuilder;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.EntityType;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public final class ColumnDefinitionTest {

	private static final DomainType DOMAIN_TYPE = DomainType.domainType("columnDefinitionTest");
	private static final EntityType ENTITY_TYPE = DOMAIN_TYPE.entityType("entityType");

	@Test
	void readsAndWritesTheColumnClass() throws SQLException {
		Timestamp timestamp = Timestamp.valueOf("2026-09-26 13:45:30.123456");
		ResultSet resultSet = ProxyBuilder.of(ResultSet.class)
						.method("getObject", Arrays.asList(int.class, Class.class),
										parameters -> parameters.arguments().get(1) == Timestamp.class ? timestamp : null)
						.build();
		List<Object> getters = new ArrayList<>();
		Database database = database(getters);
		// not the LocalDateTime based default getter for the TIMESTAMP type it shares
		ColumnDefinition<Timestamp> column = (ColumnDefinition<Timestamp>) ENTITY_TYPE.column("timestamp", Timestamp.class).as()
						.column()
						.build();
		assertEquals(timestamp, column.get(resultSet, 1, database));
		// and not the LocalDateTime based default setter either, with a TIMESTAMP typed null
		List<String> calls = new ArrayList<>();
		PreparedStatement statement = (PreparedStatement) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {PreparedStatement.class},
						(proxy, method, arguments) -> {
							calls.add(method.getName() + "(" + arguments[0] + ", " + arguments[1] + ")");
							return null;
						});
		column.set(statement, 1, timestamp, null);
		column.set(statement, 2, null, null);
		assertEquals(Arrays.asList("setObject(1, " + timestamp + ")", "setNull(2, " + Types.TIMESTAMP + ")"), calls);
		// the class of the converter's column, not the attribute's
		ColumnDefinition<LocalDateTime> converted = (ColumnDefinition<LocalDateTime>) ENTITY_TYPE.localDateTimeColumn("converted").as()
						.column()
						.converter(Timestamp.class, new Column.Converter<LocalDateTime, Timestamp>() {
							@Override
							public Timestamp toColumn(LocalDateTime value, Statement statement) {
								return Timestamp.valueOf(value);
							}

							@Override
							public LocalDateTime fromColumn(Timestamp columnValue) {
								return columnValue.toLocalDateTime();
							}
						})
						.build();
		assertEquals(timestamp.toLocalDateTime(), converted.get(resultSet, 1, database));
		assertEquals(Arrays.asList(Timestamp.class, Timestamp.class), getters);
	}

	@Test
	void readsAClassWithoutAnSqlTypeOfItsOwnAsAnObject() throws SQLException {
		UUID uuid = UUID.randomUUID();
		ResultSet resultSet = ProxyBuilder.of(ResultSet.class)
						.method("getObject", Arrays.asList(int.class, Class.class), parameters -> uuid)
						.method("getString", int.class, parameters -> uuid.toString())
						.build();
		List<Object> getters = new ArrayList<>();
		Database database = database(getters);
		// via the getter the database provides for the class, which under LEGACY_JDBC avoids getObject(int, Class)
		ColumnDefinition<UUID> column = (ColumnDefinition<UUID>) ENTITY_TYPE.column("uuid", UUID.class).as()
						.column()
						.build();
		assertEquals(uuid, column.get(resultSet, 1, database));
		// a converter to a class with an SQL type of its own reads via the getter for that type
		ColumnDefinition<UUID> converted = (ColumnDefinition<UUID>) ENTITY_TYPE.column("converted", UUID.class).as()
						.column()
						.converter(String.class, new Column.Converter<UUID, String>() {
							@Override
							public String toColumn(UUID value, Statement statement) {
								return value.toString();
							}

							@Override
							public UUID fromColumn(String columnValue) {
								return UUID.fromString(columnValue);
							}
						})
						.build();
		assertEquals(uuid, converted.get(resultSet, 1, database));
		assertEquals(Arrays.asList(UUID.class, Types.VARCHAR), getters);
	}

	enum Color {
		RED, GREEN
	}

	@Test
	void enumByName() throws SQLException {
		// held by the name of its constant, as text, without a converter, a CHAR column's padding trimmed
		ResultSet resultSet = ProxyBuilder.of(ResultSet.class)
						.method("getString", int.class, parameters -> "GREEN  ")
						.build();
		List<Object> getters = new ArrayList<>();
		ColumnDefinition<Color> column = (ColumnDefinition<Color>) ENTITY_TYPE.column("color", Color.class).as()
						.column()
						.build();
		assertEquals(Types.VARCHAR, column.sqlType());
		assertEquals(Color.GREEN, column.get(resultSet, 1, database(getters)));
		assertEquals(Arrays.asList(Types.VARCHAR), getters);
		Column.Converter<Color, String> converter = column.converter();
		Statement statement = ProxyBuilder.of(Statement.class).build();
		assertEquals("RED", converter.toColumn(Color.RED, statement));
		assertThrows(IllegalArgumentException.class, () -> converter.fromColumn("PURPLE"));
		// a converter replaces it, an enum held as a code
		ColumnDefinition<Color> coded = (ColumnDefinition<Color>) ENTITY_TYPE.column("coded", Color.class).as()
						.column()
						.converter(Integer.class, new Column.Converter<Color, Integer>() {
							@Override
							public Integer toColumn(Color value, Statement statement) {
								return value.ordinal() + 1;
							}

							@Override
							public Color fromColumn(Integer columnValue) {
								return Color.values()[columnValue - 1];
							}
						})
						.build();
		assertEquals(Types.INTEGER, coded.sqlType());
		assertEquals(2, coded.<Integer>converter().toColumn(Color.GREEN, statement));
	}

	@Test
	void bigIntegerAsDecimal() throws SQLException {
		// few drivers supporting a BigInteger as an object
		BigInteger value = new BigInteger("123456789012345678901234567890");
		ResultSet resultSet = ProxyBuilder.of(ResultSet.class)
						.method("getBigDecimal", int.class, parameters -> new BigDecimal(value))
						.build();
		List<Object> getters = new ArrayList<>();
		ColumnDefinition<BigInteger> column = (ColumnDefinition<BigInteger>) ENTITY_TYPE.bigIntegerColumn("big_integer").as()
						.column()
						.build();
		assertEquals(Types.DECIMAL, column.sqlType());
		assertEquals(value, column.get(resultSet, 1, database(getters)));
		assertEquals(Arrays.asList(Types.DECIMAL), getters);
		Column.Converter<BigInteger, BigDecimal> converter = column.converter();
		assertEquals(new BigDecimal(value), converter.toColumn(value, ProxyBuilder.of(Statement.class).build()));
		// trailing zeros stripped, a fraction left out
		assertEquals(BigInteger.valueOf(1000), converter.fromColumn(new BigDecimal("1E+3")));
		assertEquals(BigInteger.valueOf(-1), converter.fromColumn(new BigDecimal("-1.9")));
	}

	// A database providing the getters a modern driver supports, recording the class or SQL type of each one asked for
	private static Database database(List<Object> getters) {
		return ProxyBuilder.of(Database.class)
						.method("getter", Class.class, parameters -> {
							Class<?> type = (Class<?>) parameters.arguments().get(0);
							getters.add(type);

							return (GetValue<Object>) (resultSet, index) -> resultSet.getObject(index, type);
						})
						.method("getter", int.class, parameters -> {
							int sqlType = (int) parameters.arguments().get(0);
							getters.add(sqlType);
							if (sqlType == Types.DECIMAL) {
								return (GetValue<BigDecimal>) ResultSet::getBigDecimal;
							}
							if (sqlType != Types.VARCHAR) {
								throw new IllegalArgumentException("Unexpected SQL type: " + sqlType);
							}

							return (GetValue<String>) ResultSet::getString;
						})
						.build();
	}

	@Test
	void groupByAndAggregate() {
		ColumnDefinition<Integer> column = column(ENTITY_TYPE.integerColumn("neither").as().column());
		assertFalse(column.groupBy());
		assertFalse(column.aggregate());
		// false is neither, not the other one
		column = column(ENTITY_TYPE.integerColumn("neither").as().column().groupBy(false));
		assertFalse(column.groupBy());
		assertFalse(column.aggregate());
		column = column(ENTITY_TYPE.integerColumn("neither").as().column().aggregate(false));
		assertFalse(column.groupBy());
		assertFalse(column.aggregate());
		// a column is one or the other, the last one set
		column = column(ENTITY_TYPE.integerColumn("group_by").as().column().aggregate(true).groupBy(true));
		assertTrue(column.groupBy());
		assertFalse(column.aggregate());
		column = column(ENTITY_TYPE.integerColumn("aggregate").as().column().groupBy(true).aggregate(true));
		assertFalse(column.groupBy());
		assertTrue(column.aggregate());
		// false leaves the other one as it is
		column = column(ENTITY_TYPE.integerColumn("group_by").as().column().groupBy(true).aggregate(false));
		assertTrue(column.groupBy());
		assertFalse(column.aggregate());
		column = column(ENTITY_TYPE.integerColumn("aggregate").as().column().aggregate(true).groupBy(false));
		assertFalse(column.groupBy());
		assertTrue(column.aggregate());
	}

	private static <T> ColumnDefinition<T> column(ColumnDefinition.Builder<T, ?> builder) {
		return (ColumnDefinition<T>) builder.build();
	}

	@Test
	void primaryKeyColumnNotSelected() {
		// a key column not selected leaves every entity without a key
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.integerColumn("id").as().primaryKey().selected(false));
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.integerColumn("id").as().primaryKey(1).selected(false));
		assertTrue(column(ENTITY_TYPE.integerColumn("id").as().primaryKey().selected(true)).selected());
		assertFalse(column(ENTITY_TYPE.integerColumn("lazy").as().column().selected(false)).selected());
	}

	@Test
	void setColumnName() {
		assertEquals("hello", ((ColumnDefinition<?>) ENTITY_TYPE.integerColumn("attribute").as().column().name("hello").build()).name());
	}

	@Test
	void setColumnNameNull() {
		assertThrows(NullPointerException.class, () -> ENTITY_TYPE.integerColumn("attribute").as().column().name(null));
	}

	@Test
	void subqueryColumns() {
		assertThrows(UnsupportedOperationException.class, () -> ENTITY_TYPE.integerColumn("test").as().subquery("select").readOnly(true));
		assertThrows(UnsupportedOperationException.class, () -> ENTITY_TYPE.integerColumn("test").as().subquery("select").readOnly(false));
		assertThrows(UnsupportedOperationException.class, () -> ENTITY_TYPE.integerColumn("test").as().subquery("select").updatable(false));
		assertThrows(UnsupportedOperationException.class, () -> ENTITY_TYPE.integerColumn("test")
						.as()
						.subquery("select")
						.insertable(false));
		assertThrows(UnsupportedOperationException.class, () -> ENTITY_TYPE.integerColumn("test")
						.as()
						.subquery("select")
						.expression("expression"));
	}

	@Test
	void searchableNonVarchar() {
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.integerColumn("attribute").as().column().searchable(true));
	}

	@Test
	void unquote() {
		assertEquals("verbatimLocality", DefaultColumnDefinition.unquote("\"verbatimLocality\""));
		assertEquals("verbatimLocality", DefaultColumnDefinition.unquote("`verbatimLocality`"));
		assertEquals("verbatimLocality", DefaultColumnDefinition.unquote("[verbatimLocality]"));
		//a closing quote within the name doubled
		assertEquals("a\"b", DefaultColumnDefinition.unquote("\"a\"\"b\""));
		assertEquals("a`b", DefaultColumnDefinition.unquote("`a``b`"));
		assertEquals("a]b", DefaultColumnDefinition.unquote("[a]]b]"));
		//not quoted
		assertEquals("remarks", DefaultColumnDefinition.unquote("remarks"));
		assertEquals("\"remarks", DefaultColumnDefinition.unquote("\"remarks"));
		assertEquals("\"remarks`", DefaultColumnDefinition.unquote("\"remarks`"));
		assertEquals("\"", DefaultColumnDefinition.unquote("\""));
		assertEquals("", DefaultColumnDefinition.unquote(""));
	}
}
