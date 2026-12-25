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
package is.codion.common.model.component.table;

import is.codion.common.model.component.table.FilterTableModel.TableColumns;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static java.util.Comparator.comparing;
import static org.junit.jupiter.api.Assertions.*;

public final class DefaultTableColumnsTest {

	private enum PersonColumn {
		NAME, AGE, ADDRESS
	}

	private static final TableColumns<Person, PersonColumn> COLUMNS = TableColumns.builder()
					.column(PersonColumn.NAME, String.class, "Full name", Person::name)
					.column(PersonColumn.AGE, Integer.class, person -> person.age)
					.column(PersonColumn.ADDRESS, Object.class, person -> person.address)
					.build();

	private static final Person JOHN = new Person("John", 42);
	private static final Person ANNA = new Person("Anna", null);

	@Test
	void columns() {
		assertEquals(asList(PersonColumn.NAME, PersonColumn.AGE, PersonColumn.ADDRESS), COLUMNS.identifiers());
		assertThrows(UnsupportedOperationException.class, () -> COLUMNS.identifiers().remove(0));
		assertSame(PersonColumn.AGE, COLUMNS.identifier(1));
		assertEquals(String.class, COLUMNS.type(PersonColumn.NAME));
		assertEquals(Integer.class, COLUMNS.type(PersonColumn.AGE));
		assertEquals("Full name", COLUMNS.caption(PersonColumn.NAME));
		// the string representation of the identifier, unless specified
		assertEquals("AGE", COLUMNS.caption(PersonColumn.AGE));
		assertEquals("John", COLUMNS.value(JOHN, PersonColumn.NAME));
		assertEquals(42, COLUMNS.value(JOHN, PersonColumn.AGE));
		assertNull(COLUMNS.value(ANNA, PersonColumn.AGE));
		// the rest by the defaults, a column which is not comparable having no filter
		assertEquals("42", COLUMNS.formatted(JOHN, PersonColumn.AGE));
		assertEquals("", COLUMNS.formatted(ANNA, PersonColumn.AGE));
		assertEquals(Optional.empty(), COLUMNS.description(PersonColumn.NAME));
		assertTrue(COLUMNS.filter(PersonColumn.AGE).isPresent());
		assertFalse(COLUMNS.filter(PersonColumn.ADDRESS).isPresent());
	}

	@Test
	void tableModel() {
		FilterTableModel<Person, PersonColumn> tableModel = FilterTableModel.builder()
						.columns(COLUMNS)
						.items(() -> asList(JOHN, ANNA))
						.refresh(true)
						.build();
		assertSame(COLUMNS, tableModel.columns());
		tableModel.sort().ascending(PersonColumn.NAME);
		assertEquals(asList(ANNA, JOHN), tableModel.items().included().get());
		tableModel.filters().get(PersonColumn.AGE).set().equalTo(42);
		assertEquals(singletonList(JOHN), tableModel.items().included().get());
	}

	@Test
	void exceptions() {
		TableColumns<Person, PersonColumn> columns = TableColumns.builder()
						.column(PersonColumn.NAME, String.class, Person::name)
						.column(PersonColumn.AGE, Integer.class, person -> person.age)
						.description(PersonColumn.AGE, "In years")
						.formatter(PersonColumn.AGE, person -> person.age + " years")
						// the last one specified
						.comparator(PersonColumn.NAME, String.CASE_INSENSITIVE_ORDER)
						.comparator(PersonColumn.NAME, comparing(String::length))
						.build();
		assertEquals(Optional.of("In years"), columns.description(PersonColumn.AGE));
		assertEquals(Optional.empty(), columns.description(PersonColumn.NAME));
		assertEquals("42 years", columns.formatted(JOHN, PersonColumn.AGE));
		// not called without a value
		assertEquals("", columns.formatted(ANNA, PersonColumn.AGE));
		assertEquals("John", columns.formatted(JOHN, PersonColumn.NAME));

		Person christine = new Person("Christine", 7);
		Person bo = new Person("bo", 100);
		FilterTableModel<Person, PersonColumn> tableModel = FilterTableModel.builder()
						.columns(columns)
						.items(() -> asList(christine, JOHN, ANNA, bo))
						.refresh(true)
						.build();
		tableModel.sort().ascending(PersonColumn.NAME);
		assertEquals(asList(bo, JOHN, ANNA, christine), tableModel.items().included().get());
		// by the value, not its string representation, by which 100 is less than 42
		tableModel.sort().ascending(PersonColumn.AGE);
		assertEquals(asList(ANNA, christine, JOHN, bo), tableModel.items().included().get());
		assertTrue(tableModel.export().get().contains("John\t42 years"));
	}

	@Test
	void unknownColumn() {
		TableColumns<Person, PersonColumn> columns = TableColumns.builder()
						.column(PersonColumn.NAME, String.class, Person::name)
						.build();
		assertThrows(IllegalArgumentException.class, () -> columns.type(PersonColumn.AGE));
		assertThrows(IllegalArgumentException.class, () -> columns.caption(PersonColumn.AGE));
		assertThrows(IllegalArgumentException.class, () -> columns.value(JOHN, PersonColumn.AGE));
	}

	@Test
	void builder() {
		TableColumns.Builder<Person, String> builder = TableColumns.builder()
						.column("name", String.class, (Person person) -> person.name);
		assertThrows(IllegalArgumentException.class, () -> builder.column("name", Integer.class, person -> person.age));
		assertThrows(NullPointerException.class, () -> builder.column(null, Integer.class, person -> person.age));
		TableColumns<Person, String> name = builder.build();
		TableColumns<Person, String> both = builder
						.column("age", Integer.class, person -> person.age)
						.build();
		builder.description("name", "First and last")
						.formatter("name", person -> person.name.toUpperCase())
						.comparator("name", String.CASE_INSENSITIVE_ORDER);
		assertThrows(IllegalArgumentException.class, () -> builder.description("address", "Not there"));
		assertThrows(IllegalArgumentException.class, () -> builder.formatter("address", Person::name));
		assertThrows(IllegalArgumentException.class, () -> builder.comparator("address", String.CASE_INSENSITIVE_ORDER));
		// what is specified later is not in the ones already built
		assertEquals(Optional.empty(), both.description("name"));
		assertEquals("John", both.formatted(JOHN, "name"));
		assertNotSame(String.CASE_INSENSITIVE_ORDER, both.comparator("name"));
		assertEquals(singletonList("name"), name.identifiers());
		assertEquals(asList("name", "age"), both.identifiers());
		assertEquals("John", both.value(JOHN, "name"));
	}

	private static final class Person {

		private final String name;
		private final @Nullable Integer age;
		private final List<String> address = singletonList("Street");

		private Person(String name, @Nullable Integer age) {
			this.name = name;
			this.age = age;
		}

		private String name() {
			return name;
		}
	}
}
