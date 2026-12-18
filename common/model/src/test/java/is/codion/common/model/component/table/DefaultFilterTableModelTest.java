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
import is.codion.common.model.condition.ConditionModel;
import is.codion.common.utilities.Operator;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

import static is.codion.common.utilities.format.LocaleDateTimePattern.*;
import static java.time.format.DateTimeFormatter.ofPattern;
import static java.util.Arrays.asList;
import static java.util.Collections.*;
import static org.junit.jupiter.api.Assertions.*;

public final class DefaultFilterTableModelTest {

	private static final int NAME = 0;
	private static final int AGE = 1;
	private static final int OTHER = 2;

	@Test
	void defaultFilters() {
		FilterTableModel<Row, Integer> model = FilterTableModel.builder()
						.columns(new RowColumns())
						.build();
		// none for the column which is not Comparable
		assertEquals(new HashSet<>(asList(NAME, AGE)), model.filters().get().keySet());
		assertEquals(String.class, model.filters().get(NAME).type());
		assertEquals(Integer.class, model.filters().get(AGE).type());
		assertEquals("Age", model.filters().get(AGE).caption().orElse(null));
	}

	@Test
	void excludeAndConfigure() {
		FilterTableModel<Row, Integer> model = FilterTableModel.builder()
						.columns(new RowColumns())
						.items(() -> asList(new Row("John", 42), new Row("Mary", 33)))
						.filters(filters -> filters
										.exclude(NAME)
										.condition(AGE, age -> age
														.operators(asList(Operator.EQUAL, Operator.GREATER_THAN))
														.operator(Operator.GREATER_THAN)))
						.build();
		assertEquals(singleton(AGE), model.filters().get().keySet());
		//the last call wins
		assertEquals(singleton(NAME), FilterTableModel.builder()
						.columns(new RowColumns())
						.filters(filters -> filters
										.exclude(NAME)
										.exclude(AGE))
						.build()
						.filters().get().keySet());
		ConditionModel<Integer> age = model.filters().get(AGE);
		assertEquals(asList(Operator.EQUAL, Operator.GREATER_THAN), age.operators());
		assertEquals(Operator.GREATER_THAN, age.operator().get());
		// the defaults kept
		assertEquals("Age", age.caption().orElse(null));
		model.items().refresh();
		age.operands().lower().set(40);
		assertEquals(1, model.items().included().size());
	}

	@Test
	void invalidFilters() {
		// not a column
		assertThrows(IllegalArgumentException.class, () -> FilterTableModel.builder()
						.columns(new RowColumns())
						.filters(filters -> filters.exclude(3))
						.build());
		// not a filterable column
		assertThrows(IllegalArgumentException.class, () -> FilterTableModel.builder()
						.columns(new RowColumns())
						.filters(filters -> filters.condition(OTHER, other -> {}))
						.build());
		// both excluded and configured
		assertThrows(IllegalArgumentException.class, () -> FilterTableModel.builder()
						.columns(new RowColumns())
						.filters(filters -> filters
										.exclude(AGE)
										.condition(AGE, age -> {}))
						.build());
	}

	@Test
	void filterType() {
		// a String filter is applied to the formatted value, whatever the column type
		FilterTableModel<Row, Integer> model = FilterTableModel.builder()
						.columns(new RowColumns() {
							@Override
							public Optional<ConditionModel.Builder<?>> filter(Integer identifier) {
								return identifier == AGE ? Optional.of(ConditionModel.builder().type(String.class)) : super.filter(identifier);
							}
						})
						.items(() -> asList(new Row("John", 42), new Row("Mary", 33)))
						.build();
		model.items().refresh();
		model.filters().<String>get(AGE).set().equalTo("42");
		assertEquals(1, model.items().included().size());
		// neither String nor the column type
		assertThrows(IllegalArgumentException.class, () -> FilterTableModel.builder()
						.columns(new RowColumns() {
							@Override
							public Optional<ConditionModel.Builder<?>> filter(Integer identifier) {
								return identifier == AGE ? Optional.of(ConditionModel.builder().type(Long.class)) : super.filter(identifier);
							}
						})
						.build());
	}

	@Test
	void tiesInTheOrderOfTheItems() {
		// rows equal by the sort in the order of the items, whatever the order before
		FilterTableModel<Row, Integer> model = FilterTableModel.builder()
						.columns(new RowColumns())
						.build();
		Row john = new Row("John", 42);
		Row mary = new Row("Mary", 42);
		Row paul = new Row("Paul", 42);
		Row anna = new Row("Anna", 42);
		model.items().set(asList(john, mary, paul, anna));
		model.sort().ascending(NAME);
		assertEquals(asList(anna, john, mary, paul), model.items().included().get());
		model.sort().ascending(AGE);
		assertEquals(asList(john, mary, paul, anna), model.items().included().get());
		model.sort().descending(AGE);
		assertEquals(asList(john, mary, paul, anna), model.items().included().get());
		model.items().included().predicate().set(row -> true);
		assertEquals(asList(john, mary, paul, anna), model.items().included().get());
		Row bob = new Row("Bob", 42);
		model.items().included().add(0, bob);
		assertEquals(asList(bob, john, mary, paul, anna), model.items().included().get());
		Row eve = new Row("Eve", 42);
		model.items().add(eve);
		assertEquals(asList(bob, john, mary, paul, anna, eve), model.items().included().get());
	}

	@Test
	void addNotifiesOnce() {
		// in a sorted model, once the rows added are sorted
		FilterTableModel<Row, Integer> model = FilterTableModel.builder()
						.columns(new RowColumns())
						.build();
		model.items().set(asList(new Row("John", 42), new Row("Mary", 33)));
		model.sort().ascending(AGE);
		List<List<Row>> included = new ArrayList<>();
		List<Collection<Row>> added = new ArrayList<>();
		model.items().included().addConsumer(included::add);
		model.items().included().added().addConsumer(added::add);

		Row paul = new Row("Paul", 22);
		model.items().add(paul);
		assertEquals(1, included.size());
		assertSame(paul, included.get(0).get(0));
		assertEquals(singletonList(singletonList(paul)), added);

		Row anna = new Row("Anna", 50);
		Row bob = new Row("Bob", 10);
		model.items().add(asList(anna, bob));
		assertEquals(2, included.size());
		assertSame(bob, included.get(1).get(0));
		assertSame(anna, included.get(1).get(4));
		assertEquals(2, added.size());
	}

	@Test
	void clearClearsSelection() {
		// without a view adjusting the selected indexes, clearing the items must clear the selection itself
		FilterTableModel<Row, Integer> model = FilterTableModel.builder()
						.columns(new RowColumns())
						.build();
		Row mary = new Row("Mary", 33);
		model.items().set(asList(new Row("John", 42), mary));
		model.selection().index().set(1);
		List<Row> notified = new ArrayList<>();
		model.selection().item().addConsumer(notified::add);

		model.items().clear();

		assertFalse(model.selection().present().is());
		assertNull(model.selection().index().get());
		assertEquals(0, model.selection().count());
		assertEquals(emptyList(), model.values().selected(NAME));
		assertEquals(singletonList(null), notified);
	}

	@Test
	void setValidatesFirst() {
		// an invalid item leaves the items and the selection as they were
		FilterTableModel<Row, Integer> model = FilterTableModel.builder()
						.columns(new RowColumns())
						.validator(row -> row.age >= 0)
						.build();
		Row john = new Row("John", 42);
		Row mary = new Row("Mary", 33);
		model.items().set(asList(john, mary));
		model.selection().item().set(mary);

		assertThrows(IllegalArgumentException.class, () -> model.items().set(asList(new Row("Paul", 22), new Row("Invalid", -1))));

		assertEquals(asList(john, mary), model.items().get());
		assertSame(mary, model.selection().item().get());
		assertEquals(1, model.selection().index().get());
	}

	@Test
	void formatted() {
		TableColumns<Object, Integer> columns = new TableColumns<Object, Integer>() {
			@Override
			public List<Integer> identifiers() {
				return singletonList(0);
			}

			@Override
			public Class<?> type(Integer identifier) {
				return Object.class;
			}

			@Override
			public Object value(Object row, Integer identifier) {
				return row;
			}
		};
		// the temporal types by the locale patterns, an offset date time and an instant in the JVM's zone
		LocalTime time = LocalTime.of(10, 15, 42);
		assertEquals(ofPattern(TIME_PATTERN.getOrThrow()).format(time), columns.formatted(time, 0));
		LocalDate date = LocalDate.of(2026, 12, 18);
		assertEquals(ofPattern(DATE_PATTERN.getOrThrow()).format(date), columns.formatted(date, 0));
		LocalDateTime dateTime = LocalDateTime.of(2026, 12, 18, 10, 15, 42);
		assertEquals(ofPattern(DATE_TIME_PATTERN.getOrThrow()).format(dateTime), columns.formatted(dateTime, 0));
		OffsetDateTime offsetDateTime = OffsetDateTime.of(dateTime, ZoneOffset.ofHours(5));
		assertEquals(ofPattern(DATE_TIME_PATTERN.getOrThrow()).format(offsetDateTime.atZoneSameInstant(ZoneId.systemDefault())),
						columns.formatted(offsetDateTime, 0));
		Instant instant = offsetDateTime.toInstant();
		assertEquals(ofPattern(DATE_TIME_PATTERN.getOrThrow()).format(instant.atZone(ZoneId.systemDefault())),
						columns.formatted(instant, 0));
		// any other value by toString()
		ZonedDateTime zonedDateTime = dateTime.atZone(ZoneId.systemDefault());
		assertEquals(zonedDateTime.toString(), columns.formatted(zonedDateTime, 0));
		assertEquals("42", columns.formatted(42, 0));
	}

	@Test
	void primitiveColumnType() {
		assertThrows(IllegalArgumentException.class, () -> FilterTableModel.builder()
						.columns(new RowColumns() {
							@Override
							public Class<?> type(Integer identifier) {
								return identifier == AGE ? int.class : super.type(identifier);
							}
						}));
	}

	private static final class Row {

		private final String name;
		private final Integer age;
		private final Object other = new Object();

		private Row(String name, Integer age) {
			this.name = name;
			this.age = age;
		}
	}

	private static class RowColumns implements TableColumns<Row, Integer> {

		@Override
		public List<Integer> identifiers() {
			return asList(NAME, AGE, OTHER);
		}

		@Override
		public String caption(Integer identifier) {
			switch (identifier) {
				case NAME:
					return "Name";
				case AGE:
					return "Age";
				case OTHER:
					return "Other";
				default:
					throw new IllegalArgumentException();
			}
		}

		@Override
		public Class<?> type(Integer identifier) {
			switch (identifier) {
				case NAME:
					return String.class;
				case AGE:
					return Integer.class;
				case OTHER:
					return Object.class;
				default:
					throw new IllegalArgumentException();
			}
		}

		@Override
		public Object value(Row row, Integer identifier) {
			switch (identifier) {
				case NAME:
					return row.name;
				case AGE:
					return row.age;
				case OTHER:
					return row.other;
				default:
					throw new IllegalArgumentException();
			}
		}
	}
}
