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

import is.codion.common.db.exception.DatabaseException;
import is.codion.common.model.condition.ConditionModel;
import is.codion.common.model.condition.ConditionModel.Wildcard;
import is.codion.common.utilities.Operator;
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.EntityConnection.Update;
import is.codion.framework.db.EntityConnection.Values;
import is.codion.framework.db.local.test.TestDomain.Child;
import is.codion.framework.db.local.test.TestDomain.CompositeChild;
import is.codion.framework.db.local.test.TestDomain.CompositeKey;
import is.codion.framework.db.local.test.TestDomain.Parent;
import is.codion.framework.db.local.test.TestDomain.TypeValue;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.model.EntityConditions;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import static is.codion.framework.db.local.test.Difference.*;
import static is.codion.framework.db.local.test.TestDatabase.DATABASE;
import static is.codion.framework.domain.entity.condition.Condition.*;
import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Conditions of each operator on each type of column, a query selecting the rows the condition as a filter accepts,
 * and those involving more than a column
 */
public final class ConditionsTest extends AbstractDatabaseTest {

	@Test
	void longs() {
		queryAndFilterAgree(TypeValue.LONG, List.of(-5L, 0L, 1L, 5_000_000_000L), 2L);
	}

	@Test
	void doubles() {
		queryAndFilterAgree(TypeValue.DOUBLE, List.of(-1.5, 0d, 0.1, 300d), 0.3);
	}

	@Test
	void decimals() {
		queryAndFilterAgree(TypeValue.DECIMAL, List.of(new BigDecimal("-1.5"), BigDecimal.ZERO, new BigDecimal("0.1"), new BigDecimal("1000.125")),
						new BigDecimal("1.5000"));
	}

	@Test
	void booleans() {
		queryAndFilterAgree(TypeValue.BOOLEAN, List.of(true, false), true);
	}

	@Test
	void dates() {
		queryAndFilterAgree(TypeValue.DATE, List.of(LocalDate.of(2025, 12, 31), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 15)),
						LocalDate.of(2026, 3, 1));
	}

	/**
	 * To the minute, as they are displayed, the values having seconds
	 */
	@Test
	void times() {
		queryAndFilterAgree(TypeValue.TIME, List.of(LocalTime.MIDNIGHT, LocalTime.of(10, 15), LocalTime.of(10, 15, 30), LocalTime.of(23, 59, 59)),
						LocalTime.of(12, 0));
	}

	@Test
	void dateTimes() {
		queryAndFilterAgree(TypeValue.DATE_TIME, List.of(LocalDateTime.of(2026, 1, 1, 0, 0), LocalDateTime.of(2026, 1, 1, 10, 15),
										LocalDateTime.of(2026, 1, 1, 10, 15, 30, 500_000_000), LocalDateTime.of(2026, 1, 1, 23, 59, 59, 999_999_000)),
						LocalDateTime.of(2026, 3, 1, 12, 0));
	}

	/**
	 * The same instants in several offsets
	 */
	@Test
	void offsetDateTimes() {
		queryAndFilterAgree(TypeValue.OFFSET_DATE_TIME, List.of(OffsetDateTime.parse("2026-01-01T00:00Z"), OffsetDateTime.parse("2026-01-01T09:00+09:00"),
						OffsetDateTime.parse("2026-01-01T10:15:30.5-03:30"), OffsetDateTime.parse("2026-01-01T16:00+05:30")), OffsetDateTime.parse("2025-12-31T20:30-03:30"));
	}

	@Test
	void instants() {
		queryAndFilterAgree(TypeValue.INSTANT, List.of(Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-01T10:15:00Z"),
						Instant.parse("2026-01-01T10:15:30.5Z")), Instant.parse("2026-03-01T12:00:00Z"));
	}

	/**
	 * Letters in one case, which every collation has in the same order
	 */
	@Test
	void strings() {
		queryAndFilterAgree(TypeValue.STRING, List.of("abc", "abd", "b", "cde", "cdefg"), "bcd");
	}

	@Test
	void characters() {
		queryAndFilterAgree(TypeValue.CHARACTER, List.of('a', 'b', 'd'), 'c');
	}

	/**
	 * What a pattern has a meaning for is text to the one searching for it
	 */
	@Test
	void wildcards() {
		insert(TypeValue.STRING, List.of("abc", "a_c", "a%c", "a!c", "a\\c", "axc", "a[bx]c", "xabcx", "a", "line\nabc\nline"));
		List<String> operands = new ArrayList<>(List.of("a", "a_", "a%", "a!", "a\\", "a!_", "c", "a%c", "_", "!"));
		if (!DATABASE.has(BRACKETS_SET)) {
			operands.add("a[bx]");
		}
		for (Wildcard wildcard : Wildcard.values()) {
			for (String operand : operands) {
				assertAgree(TypeValue.STRING, wildcard + " " + operand, condition -> {
					condition.operands().wildcard().set(wildcard);
					condition.set().equalTo(operand);
				});
				assertAgree(TypeValue.STRING, "not " + wildcard + " " + operand, condition -> {
					condition.operands().wildcard().set(wildcard);
					condition.set().notEqualTo(operand);
				});
			}
		}
		assertEquals(DATABASE.has(BRACKETS_SET) ? Set.of("abc", "axc") : Set.of("a[bx]c"), strings(TypeValue.STRING.like("a[bx]c")));
	}

	@Test
	void stringCase() {
		insert(TypeValue.STRING, List.of("abc", "ABC", "Þór", "ÞÓR"));
		assertEquals(DATABASE.has(CASE_IGNORED) ? Set.of("abc", "ABC") : Set.of("abc"), strings(TypeValue.STRING.equalTo("abc")));
		assertEquals(DATABASE.has(CASE_IGNORED) ? Set.of("abc", "ABC") : Set.of("ABC"), strings(TypeValue.STRING.like("AB%")));
		// and the same on every one
		assertEquals(Set.of("abc", "ABC"), strings(TypeValue.STRING.equalToIgnoreCase("Abc")));
		assertEquals(Set.of("Þór", "ÞÓR"), strings(TypeValue.STRING.equalToIgnoreCase("þór")));
		assertEquals(Set.of("Þór", "ÞÓR"), strings(TypeValue.STRING.likeIgnoreCase("þó%")));
		assertEquals(Set.of("abc", "ABC", "Þór", "ÞÓR"), strings(TypeValue.STRING.inIgnoreCase("aBC", "þÓr")));
		assertEquals(Set.of("Þór", "ÞÓR"), strings(TypeValue.STRING.notInIgnoreCase("aBC", "x")));
	}

	@Test
	void trailingSpaces() {
		insert(TypeValue.STRING, List.of("abc", "abc "));
		assertEquals(DATABASE.has(TRAILING_SPACES_IGNORED) ? Set.of("abc", "abc ") : Set.of("abc"), strings(TypeValue.STRING.equalTo("abc")));
		assertEquals(Set.of("abc "), strings(TypeValue.STRING.like("%c ")));
	}

	@Test
	void foreignKeys() {
		Entity one = connection.insertSelect(parent("one"));
		Entity two = connection.insertSelect(parent("two"));
		Entity three = connection.insertSelect(parent("three"));
		for (Entity parent : List.of(one, one, two)) {
			connection.insert(child(parent.get(Parent.ID)));
		}
		queryAndFilterAgree(Child.PARENT_FK, List.of(one, two), three);
	}

	/**
	 * By references of two columns, both missing in one, equal to those of another in the one or the other
	 */
	@Test
	void compositeForeignKeys() {
		insertCompositeChildren();
		List<Entity> keys = connection.select(all(CompositeKey.TYPE));
		queryAndFilterAgree(CompositeChild.KEY_FK, keys.subList(0, 3), keys.get(3));
	}

	/**
	 * Conditions on the rows of others, each selecting what it does with those rows, or their values, selected first
	 */
	@Test
	void subqueries() {
		insertFamilies();
		Condition some = Parent.CODE.in("p1", "p3");
		List<Entity> parents = connection.select(some);
		assertEquals(2, parents.size());
		assertSame(Child.PARENT_FK.in(parents), Child.PARENT_FK.in(some));
		assertSame(Child.PARENT_FK.notIn(parents), Child.PARENT_FK.notIn(some));

		Condition children = Child.PARENT_CODE.notEqualTo("p2");
		List<Integer> values = connection.values(Values.of(Child.PARENT_ID).where(children).build());
		assertSame(Parent.ID.in(values), Parent.ID.in(Child.PARENT_ID, children));
		assertSame(Parent.ID.notIn(values), Parent.ID.notIn(Child.PARENT_ID, children));

		// one in another, along with others
		assertSame(and(Child.PARENT_FK.in(parents), Child.ID.isNotNull()),
						and(Child.PARENT_FK.in(and(Parent.ID.in(Child.PARENT_ID, Child.PARENT_FK.in(some)), Parent.AMOUNT.isNull())), Child.ID.isNotNull()));
		assertEquals(0, connection.count(Count.where(Child.PARENT_FK.in(Parent.CODE.equalTo("none")))));
		assertEquals(connection.count(Count.all(Child.TYPE)), connection.count(Count.where(Child.PARENT_FK.notIn(Parent.CODE.equalTo("none")))));
	}

	@Test
	void compositeSubqueries() {
		insertCompositeChildren();
		Condition some = CompositeKey.FIRST_ID.equalTo(1);
		List<Entity> keys = connection.select(some);
		assertEquals(2, keys.size());
		assertSame(CompositeChild.KEY_FK.in(keys), CompositeChild.KEY_FK.in(some));
		// without the one referencing none, as null is not in, nor not in, the rows of a subquery
		assertSame(and(CompositeChild.KEY_FK.notIn(keys), CompositeChild.KEY_FK.isNotNull()), CompositeChild.KEY_FK.notIn(some));
	}

	@Test
	void subqueryUpdateDelete() {
		insertFamilies();
		Condition childless = Parent.ID.notIn(Child.PARENT_ID);
		assertEquals(1, connection.update(Update.where(childless)
						.set(Parent.NAME, "childless")
						.build()));
		assertEquals(1, connection.count(Count.where(Parent.NAME.equalTo("childless"))));
		assertEquals(1, connection.delete(childless));
		assertEquals(3, connection.count(Count.all(Parent.TYPE)));
		assertEquals(2, connection.delete(Child.PARENT_FK.in(Parent.CODE.equalTo("p2"))));
	}

	/**
	 * By a condition on rows of the table deleted from
	 */
	@Test
	void subqueryDeleteOwn() {
		insertFamilies();
		Condition own = Child.ID.in(Child.ID, Child.PARENT_CODE.equalTo("p3"));
		if (DATABASE.has(OWN_ROWS_DELETED)) {
			assertEquals(3, connection.delete(own));
		}
		else {
			assertThrows(DatabaseException.class, () -> connection.delete(own));
		}
	}

	/**
	 * A column with its value from the row referenced
	 */
	@Test
	void referencedValue() {
		insertFamilies();
		for (Entity child : connection.select(all(Child.TYPE))) {
			assertEquals(child.entity(Child.PARENT_FK).get(Parent.CODE), child.get(Child.PARENT_CODE));
		}
		assertEquals(3, connection.count(Count.where(Child.PARENT_CODE.equalTo("p3"))));
		assertEquals(List.of("p1", "p2", "p3"), connection.values(Child.PARENT_CODE));
	}

	/**
	 * Parents p1 to p4, with as many children each, apart from the last having none
	 */
	private void insertFamilies() {
		for (int i = 1; i <= 4; i++) {
			Entity parent = parent("p" + i);
			connection.insert(parent);
			for (int k = 0; k < i && i < 4; k++) {
				connection.insert(child(parent.get(Parent.ID)));
			}
		}
	}

	/**
	 * Keys 1a, 1b, 2a and 2b, all but the last referenced, one twice
	 */
	private void insertCompositeChildren() {
		for (int first = 1; first <= 2; first++) {
			for (String second : List.of("a", "b")) {
				connection.insert(ENTITIES.entity(CompositeKey.TYPE)
								.with(CompositeKey.FIRST_ID, first)
								.with(CompositeKey.SECOND_ID, second)
								.build());
			}
		}
		connection.insert(List.of(compositeChild(1, 1, "a"), compositeChild(2, 1, "b"), compositeChild(3, 2, "a"),
						compositeChild(4, 1, "a"), compositeChild(5, null, null)));
	}

	private static Entity compositeChild(int id, Integer first, String second) {
		return ENTITIES.entity(CompositeChild.TYPE)
						.with(CompositeChild.ID, id)
						.with(CompositeChild.FIRST_ID, first)
						.with(CompositeChild.SECOND_ID, second)
						.build();
	}

	private void assertSame(Condition expected, Condition condition) {
		Set<Entity> entities = Set.copyOf(connection.select(expected));
		assertEquals(entities, Set.copyOf(connection.select(condition)));
		assertEquals(entities.size(), connection.count(Count.where(condition)));
	}

	private Set<String> strings(Condition condition) {
		return connection.select(condition).stream()
						.map(entity -> entity.get(TypeValue.STRING))
						.filter(Objects::nonNull)
						.collect(toSet());
	}

	/**
	 * Inserts a row for each value and one without
	 */
	private <T> void insert(Column<T> column, List<T> values) {
		connection.insert(ENTITIES.entity(column.entityType()).with(column, null).build());
		values.forEach(value -> connection.insert(ENTITIES.entity(column.entityType()).with(column, value).build()));
	}

	private <T> void queryAndFilterAgree(Column<T> column, List<T> values, T other) {
		insert(column, values);
		queryAndFilterAgree((Attribute<T>) column, values, other);
	}

	/**
	 * Each operator of the condition model with the values, one more, and none, for operands
	 */
	private <T> void queryAndFilterAgree(Attribute<T> attribute, List<T> values, T other) {
		List<T> operands = new ArrayList<>(values);
		operands.add(other);
		List<T> operandsAndNone = new ArrayList<>(operands);
		operandsAndNone.add(null);
		for (Operator operator : conditions(attribute).<T>get(attribute).operators()) {
			switch (operator) {
				// without an operand, null
				case EQUAL, NOT_EQUAL -> operandsAndNone.forEach(operand ->
								assertAgree(attribute, operator + " " + operand, condition -> {
									condition.operator().set(operator);
									condition.operands().equal().set(operand);
								}));
				case LESS_THAN, LESS_THAN_OR_EQUAL, GREATER_THAN, GREATER_THAN_OR_EQUAL ->
								operands.forEach(operand -> assertAgree(attribute, operator + " " + operand, condition -> {
									condition.operator().set(operator);
									// the one of the two the operator is for
									condition.operands().lower().set(operand);
									condition.operands().upper().set(operand);
								}));
				case IN, NOT_IN -> List.of(operands, values, values.subList(0, 1), List.<T>of()).forEach(in ->
								assertAgree(attribute, operator + " " + in, condition -> {
									condition.operator().set(operator);
									condition.operands().in().set(Set.copyOf(in));
								}));
				case BETWEEN, BETWEEN_EXCLUSIVE, NOT_BETWEEN, NOT_BETWEEN_EXCLUSIVE -> operandsAndNone.forEach(lower -> operandsAndNone.stream()
								.filter(upper -> lower != null || upper != null)
								.forEach(upper -> assertAgree(attribute, operator + " " + lower + " and " + upper, condition -> {
									condition.operator().set(operator);
									condition.operands().lower().set(lower);
									condition.operands().upper().set(upper);
								})));
			}
		}
	}

	private <T> void assertAgree(Attribute<T> attribute, String description, Consumer<ConditionModel<T>> set) {
		EntityConditions conditions = conditions(attribute);
		ConditionModel<T> condition = conditions.get(attribute);
		set.accept(condition);
		condition.enabled().set(true);
		Set<Entity> filtered = connection.select(all(attribute.entityType())).stream()
						.filter(row -> condition.accepts(row.get(attribute)))
						.collect(toSet());
		assertEquals(filtered, Set.copyOf(connection.select(conditions.where())), () -> attribute + " " + description);
	}

	private EntityConditions conditions(Attribute<?> attribute) {
		return EntityConditions.builder()
						.entityType(attribute.entityType())
						.connection(connection)
						.build();
	}
}
