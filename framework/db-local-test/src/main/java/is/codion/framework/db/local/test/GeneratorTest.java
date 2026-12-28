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
package is.codion.framework.db.local.test;

import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.db.local.test.TestDomain.BigIntegerValue;
import is.codion.framework.db.local.test.TestDomain.Child;
import is.codion.framework.db.local.test.TestDomain.CompositeChild;
import is.codion.framework.db.local.test.TestDomain.CompositeKey;
import is.codion.framework.db.local.test.TestDomain.DefaultValue;
import is.codion.framework.db.local.test.TestDomain.IdentityKey;
import is.codion.framework.db.local.test.TestDomain.Parent;
import is.codion.framework.db.local.test.TestDomain.TypeValue;
import is.codion.framework.domain.db.SchemaDomain;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static is.codion.framework.db.local.test.Difference.EXACT_DECIMALS;
import static is.codion.framework.db.local.test.TestDatabase.DATABASE;
import static is.codion.framework.domain.entity.condition.Condition.all;
import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The domain model generated from the schema, compared with the one written by hand, and used on the same rows
 */
public final class GeneratorTest extends AbstractDatabaseTest {

	private SchemaDomain domain;
	private LocalEntityConnection generated;

	@BeforeEach
	void generate() throws SQLException {
		Connection jdbc = connection.connection();
		// those without schemas have catalogs, SQLite neither
		String schema = jdbc.getSchema() == null ? jdbc.getCatalog() : jdbc.getSchema();
		domain = SchemaDomain.schemaDomain(jdbc.getMetaData(), schema == null ? "NO_SCHEMA" : schema);
		// reading the metadata starts a transaction
		jdbc.rollback();
		generated = LocalEntityConnection.localEntityConnection(DATABASE.database(), domain, DATABASE.user());
	}

	@AfterEach
	void closeGenerated() {
		if (generated != null) {
			generated.close();
		}
	}

	@Test
	void keys() {
		for (EntityType entityType : List.of(TypeValue.TYPE, IdentityKey.TYPE, CompositeKey.TYPE, Parent.TYPE, Child.TYPE, CompositeChild.TYPE)) {
			EntityDefinition expected = ENTITIES.definition(entityType);
			EntityDefinition definition = definition(entityType);
			assertEquals(expected.primaryKey().columns().stream().map(Attribute::name).toList(),
							definition.primaryKey().columns().stream().map(Attribute::name).toList());
			assertEquals(references(expected), references(definition));
		}
		assertEquals(Set.of("id"), columns(TypeValue.TYPE, ColumnDefinition::generated));
		assertEquals(Set.of("id"), columns(Child.TYPE, ColumnDefinition::generated));
		assertEquals(Set.of(), columns(Parent.TYPE, ColumnDefinition::generated));
		assertEquals(Set.of(), columns(CompositeKey.TYPE, ColumnDefinition::generated));
	}

	/**
	 * Two of two columns each, to the same table
	 */
	@Test
	void foreignKeysToTheSameTable() {
		assertEquals(Set.of(List.of("one_first_id", "one_second_id"), List.of("another_first_id", "another_second_id")),
						definition("double_child").foreignKeys().get().stream()
										.map(foreignKey -> foreignKey.references().stream()
														.map(reference -> reference.column().name())
														.toList())
										.collect(toSet()));
	}

	@Test
	void constraints() {
		assertEquals(Set.of("id", "name", "code"), columns(Parent.TYPE, column -> !column.nullable()));
		assertEquals(Set.of("id", "parent_id"), columns(Child.TYPE, column -> !column.nullable()));
		assertEquals(Map.of("name", 10, "code", 10), definition(Parent.TYPE).columns().definitions().stream()
						.filter(column -> column.maximumLength() > 0)
						.collect(toMap(column -> column.attribute().name(), ColumnDefinition::maximumLength)));
	}

	@Test
	void defaults() {
		assertEquals(Set.of("status", "created"), columns(DefaultValue.TYPE, ColumnDefinition::withDefault));
		assertEquals(Set.of(), columns(Parent.TYPE, ColumnDefinition::withDefault));
		assertEquals(Set.of(), columns(TypeValue.TYPE, ColumnDefinition::withDefault));
	}

	/**
	 * A copy of a row, made by the generated one, having the same values, whatever their types there
	 */
	@Test
	void values() {
		Entity.Key key = connection.insert(ENTITIES.entity(TypeValue.TYPE)
						.with(TypeValue.LONG, 9_007_199_254_740_993L)
						.with(TypeValue.INTEGER, Integer.MAX_VALUE)
						.with(TypeValue.SHORT, Short.MIN_VALUE)
						.with(TypeValue.DOUBLE, 0.1)
						.with(TypeValue.DECIMAL, new BigDecimal("1234.5678"))
						.with(TypeValue.STRING, "Þór")
						.with(TypeValue.CHARACTER, 'Þ')
						.with(TypeValue.BOOLEAN, true)
						.with(TypeValue.DATE, LocalDate.of(2026, 3, 29))
						.with(TypeValue.TIME, LocalTime.of(23, 59, 59))
						.with(TypeValue.DATE_TIME, LocalDateTime.of(2026, 3, 8, 2, 30, 15, 123_456_000))
						.with(TypeValue.OFFSET_DATE_TIME, OffsetDateTime.parse("2026-01-15T12:00:15.123456+09:00"))
						.with(TypeValue.INSTANT, Instant.parse("2026-07-01T23:45:30.5Z"))
						.with(TypeValue.BYTES, new byte[] {1, 2, 3})
						.with(TypeValue.TEXT, "text")
						.build());
		Entity row = generated.selectSingle(all(definition(TypeValue.TYPE).type()));
		generated.insert(row.copy().builder()
						.clearPrimaryKey()
						.build());

		Entity expected = connection.select(key);
		Entity copy = connection.selectSingle(TypeValue.ID.notEqualTo(key.value()));
		assertArrayEquals(expected.get(TypeValue.BYTES), copy.get(TypeValue.BYTES));
		for (Column<?> column : ENTITIES.definition(TypeValue.TYPE).columns().get()) {
			if (!column.equals(TypeValue.ID) && !column.equals(TypeValue.BYTES)) {
				assertEquals(expected.get(column), copy.get(column), column::name);
			}
		}
	}

	@Test
	void references() {
		connection.insert(parent("one"));
		connection.insert(child(connection.selectSingle(all(Parent.TYPE)).get(Parent.ID)));
		Entity child = generated.selectSingle(all(definition(Child.TYPE).type()));
		ForeignKey foreignKey = definition(Child.TYPE).foreignKeys().get().iterator().next();
		assertEquals("one", child.entity(foreignKey).get(column(Parent.CODE)));
	}

	/**
	 * More digits than a {@code long} has
	 */
	@Test
	@Disabled("A Long, however many digits the column has, the value failing or, on SQL Server and Db2, being another one")
	void largeInteger() throws SQLException {
		assumeTrue(DATABASE.has(EXACT_DECIMALS));
		String largest = "123456789012345678901234567890";
		try (Statement statement = generated.connection().createStatement()) {
			statement.execute("insert into big_integer_value (big_integer_value) values (" + largest + ")");
		}
		assertEquals(largest, String.valueOf(generated.selectSingle(all(definition(BigIntegerValue.TYPE).type()))
						.get(column(BigIntegerValue.BIG_INTEGER))));
	}

	/**
	 * With a space in the name of the table, that of a column a keyword
	 */
	@Test
	void quoted() throws SQLException {
		String quote = generated.connection().getMetaData().getIdentifierQuoteString();
		try (Statement statement = generated.connection().createStatement()) {
			statement.execute("insert into " + quote + "Quoted Key" + quote + " (" + quote + "order" + quote + ") values ('first')");
		}
		EntityDefinition definition = definition("quoted key");
		Entity row = generated.selectSingle(all(definition.type()));
		assertEquals("first", row.get(definition.columns().get().stream()
						.filter(column -> column.name().equals("order"))
						.findFirst()
						.orElseThrow()));
	}

	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "mysql|mariadb",
					disabledReason = "In lower case by default, table names being case sensitive on Linux")
	void mixedCase() {
		assertEquals(0, generated.select(all(definition("mixedcase").type())).size());
	}

	/**
	 * An underscore in the name of a table being a wildcard to the metadata
	 */
	@Test
	void underscore() {
		assertEquals(List.of("id"), definition("wild_card").columns().definitions().stream()
						.map(column -> column.attribute().name())
						.toList());
	}

	private EntityDefinition definition(EntityType entityType) {
		return definition(entityType.name());
	}

	/**
	 * @param tableName in lower case, the generated name being qualified by the schema, if there is one
	 */
	private EntityDefinition definition(String tableName) {
		return domain.entities().definitions().stream()
						.filter(definition -> ("." + definition.type().name().toLowerCase(Locale.ROOT)).endsWith("." + tableName))
						.findFirst()
						.orElseThrow();
	}

	private <T> Column<?> column(Column<T> column) {
		return definition(column.entityType()).columns().get().stream()
						.filter(generatedColumn -> generatedColumn.name().equals(column.name()))
						.findFirst()
						.orElseThrow();
	}

	private Set<String> columns(EntityType entityType, Predicate<ColumnDefinition<?>> predicate) {
		return definition(entityType).columns().definitions().stream()
						.filter(predicate)
						.map(column -> column.attribute().name())
						.collect(toSet());
	}

	/**
	 * @return the names of the columns referenced, by those of the ones referencing them
	 */
	private static Map<String, String> references(EntityDefinition definition) {
		return definition.foreignKeys().get().stream()
						.flatMap(foreignKey -> foreignKey.references().stream())
						.collect(toMap(reference -> reference.column().name(), reference -> reference.referenced().name()));
	}
}
