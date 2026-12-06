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
 * Copyright (c) 2010 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.model.condition;

import is.codion.common.model.condition.ConditionModel.Operands;
import is.codion.common.model.condition.ConditionModel.Wildcard;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.Operator;
import is.codion.common.utilities.format.LocaleDateTimePattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

public class DefaultConditionModelTest {

	private static final Integer TEST_VALUE_1 = 1;
	private static final Integer TEST_VALUE_2 = 2;

	final AtomicInteger equalCounter = new AtomicInteger();
	final AtomicInteger inCounter = new AtomicInteger();
	final AtomicInteger upperCounter = new AtomicInteger();
	final AtomicInteger lowerCounter = new AtomicInteger();
	final AtomicInteger conditionChangedCounter = new AtomicInteger();
	final AtomicInteger operatorCounter = new AtomicInteger();
	final AtomicInteger enabledCounter = new AtomicInteger();

	final Consumer<String> equalConsumer = value -> equalCounter.incrementAndGet();
	final Consumer<Set<String>> inConsumer = value -> inCounter.incrementAndGet();
	final Consumer<String> upperConsumer = value -> upperCounter.incrementAndGet();
	final Consumer<String> lowerConsumer = value -> lowerCounter.incrementAndGet();
	final Runnable conditionChangedListener = conditionChangedCounter::incrementAndGet;
	final Consumer<Operator> operatorConsumer = data -> operatorCounter.incrementAndGet();
	final Runnable enabledListener = enabledCounter::incrementAndGet;

	@Test
	void testOperands() {
		ConditionModel<String> model = ConditionModel.builder()
						.type(String.class)
						.autoEnable(false)
						.build();
		model.caseSensitive().set(false);
		model.operands().wildcard().set(Wildcard.NONE);

		Operands<String> operands = model.operands();
		operands.equal().addConsumer(equalConsumer);
		operands.in().addConsumer(inConsumer);
		operands.upper().addConsumer(upperConsumer);
		operands.lower().addConsumer(lowerConsumer);
		model.changed().addListener(conditionChangedListener);

		operands.upper().set("hello");
		assertEquals(1, conditionChangedCounter.get());
		assertFalse(model.enabled().is());
		assertEquals(1, upperCounter.get());
		assertEquals("hello", operands.upper().get());
		operands.lower().set("hello");
		assertEquals(2, conditionChangedCounter.get());
		assertEquals(1, lowerCounter.get());
		assertEquals("hello", operands.lower().get());

		operands.equal().set("test");
		assertEquals(1, equalCounter.get());
		assertEquals("test", operands.equal().get());

		operands.wildcard().set(Wildcard.PREFIX_AND_POSTFIX);
		assertEquals("%test%", operands.equalWithWildcards());

		operands.wildcard().set(Wildcard.PREFIX);
		assertEquals("%test", operands.equalWithWildcards());

		operands.wildcard().set(Wildcard.POSTFIX);
		assertEquals("test%", operands.equalWithWildcards());

		operands.wildcard().set(Wildcard.NONE);
		assertEquals("test", operands.equalWithWildcards());

		model.clear();

		operands.equal().removeConsumer(equalConsumer);
		operands.in().removeConsumer(inConsumer);
		operands.upper().removeConsumer(upperConsumer);
		operands.lower().removeConsumer(lowerConsumer);
		model.changed().removeListener(conditionChangedListener);
	}

	@Test
	void caseInsensitiveNotEqual() {
		// A case-insensitive NOT_EQUAL condition must reject a value that equals the operand ignoring case; a
		// regression fence for the isNotEqual ordering bug where the operand's lowercasing was discarded by the
		// subsequent equalWithWildcards() call, leaving NOT_EQUAL matching everything.
		ConditionModel<String> model = ConditionModel.builder()
						.type(String.class)
						.build();
		model.caseSensitive().set(false);
		model.operator().set(Operator.NOT_EQUAL);
		model.operands().equal().set("SCOTT");

		// Direct comparison (no wildcards)
		model.operands().wildcard().set(Wildcard.NONE);
		assertFalse(model.accepts("scott"));
		assertFalse(model.accepts("SCOTT"));
		assertTrue(model.accepts("king"));

		// Wildcard path
		model.operands().wildcard().set(Wildcard.PREFIX_AND_POSTFIX);
		assertFalse(model.accepts("scott"));
		assertTrue(model.accepts("king"));
	}

	@Test
	void testMisc() {
		ConditionModel<String> model = ConditionModel.builder()
						.type(String.class).build();
		model.operands().wildcard().set(Wildcard.PREFIX_AND_POSTFIX);
		model.set().equalTo("upper");
		assertEquals("%upper%", model.operands().equalWithWildcards());

		assertThrows(NullPointerException.class, () -> model.set().in((Collection<String>) null));
		assertThrows(NullPointerException.class, () -> model.set().in("test", null));
	}

	@Test
	void testOperator() {
		assertThrows(IllegalArgumentException.class, () -> ConditionModel.builder()
						.type(String.class)
						.operators(Arrays.asList(Operator.EQUAL, Operator.NOT_BETWEEN))
						.operator(Operator.IN)
						.build());
		assertThrows(IllegalArgumentException.class, () -> ConditionModel.builder()
						.type(String.class)
						.operator(Operator.IN)
						.operators(Arrays.asList(Operator.EQUAL, Operator.NOT_BETWEEN))
						.build());
		// validated when built, regardless of the order
		assertEquals(Operator.NOT_EQUAL, ConditionModel.builder()
						.type(Boolean.class)
						.operators(Arrays.asList(Operator.NOT_EQUAL, Operator.IN))
						.operator(Operator.NOT_EQUAL)
						.build()
						.operator().get());
		// no initial operator specified, the first of the operators
		assertEquals(Operator.GREATER_THAN, ConditionModel.builder()
						.type(String.class)
						.operators(Arrays.asList(Operator.GREATER_THAN, Operator.LESS_THAN))
						.build()
						.operator().get());

		ConditionModel<String> model = ConditionModel.builder()
						.type(String.class)
						.operators(Arrays.asList(Operator.EQUAL, Operator.NOT_EQUAL, Operator.LESS_THAN_OR_EQUAL, Operator.NOT_BETWEEN))
						.build();
		model.operator().addConsumer(operatorConsumer);
		assertEquals(Operator.EQUAL, model.operator().get());
		model.operator().set(Operator.LESS_THAN_OR_EQUAL);
		assertEquals(1, operatorCounter.get());
		assertEquals(Operator.LESS_THAN_OR_EQUAL, model.operator().get());
		model.operator().clear();
		assertEquals(Operator.EQUAL, model.operator().get());
		model.operator().set(Operator.NOT_BETWEEN);
		assertEquals(3, operatorCounter.get());
		model.operator().removeConsumer(operatorConsumer);

		assertThrows(IllegalArgumentException.class, () -> model.operator().set(Operator.BETWEEN));

		assertThrows(IllegalArgumentException.class, () -> model.operator().set(Operator.BETWEEN));
	}

	@Test
	void defaultOperators() {
		assertEquals(Arrays.asList(Operator.values()), ConditionModel.builder()
						.type(Integer.class)
						.build()
						.operators());
		assertEquals(singletonList(Operator.EQUAL), ConditionModel.builder()
						.type(Boolean.class)
						.build()
						.operators());
		// an enum compares by declaration order, so no range operators
		ConditionModel<Ordered> model = ConditionModel.builder()
						.type(Ordered.class)
						.build();
		assertEquals(Arrays.asList(Operator.EQUAL, Operator.NOT_EQUAL, Operator.IN, Operator.NOT_IN), model.operators());
		model.operands().equal().set(Ordered.TWO);
		assertTrue(model.enabled().is());
		assertTrue(model.accepts(Ordered.TWO));
		assertFalse(model.accepts(Ordered.ONE));
		model.operator().set(Operator.NOT_IN);
		model.operands().in().set(Arrays.asList(Ordered.ONE, Ordered.THREE));
		assertTrue(model.accepts(Ordered.TWO));
		assertFalse(model.accepts(Ordered.THREE));
		assertThrows(IllegalArgumentException.class, () -> model.operator().set(Operator.LESS_THAN));
	}

	private enum Ordered {
		ONE, TWO, THREE
	}

	@Test
	void test() {
		ConditionModel<String> model = ConditionModel.builder()
						.type(String.class).build();
		assertTrue(model.autoEnable().is());
		model.operands().equal().set("test");
		assertTrue(model.enabled().is());
		model.caseSensitive().set(false);
		assertFalse(model.caseSensitive().is());
		assertEquals(String.class, model.type());

		model.operands().wildcard().set(Wildcard.PREFIX_AND_POSTFIX);
		assertEquals(Wildcard.PREFIX_AND_POSTFIX, model.operands().wildcard().get());

		model.enabled().addListener(enabledListener);
		model.enabled().set(false);
		assertEquals(1, enabledCounter.get());
		model.enabled().set(true);
		assertEquals(2, enabledCounter.get());

		model.enabled().removeListener(enabledListener);
	}

	@Test
	void lockedModelPreventsModification() {
		ConditionModel<String> model = ConditionModel.builder()
						.type(String.class).build();
		model.locked().set(true);

		// Verify all modification attempts throw IllegalStateException when locked
		assertThrows(IllegalStateException.class, () -> model.operands().upper().set("test"));
		assertThrows(IllegalStateException.class, () -> model.operands().lower().set("test"));
		assertThrows(IllegalStateException.class, () -> model.operands().equal().set("test"));
		assertThrows(IllegalStateException.class, () -> model.operands().in().set(Collections.singletonList("test")));
		assertThrows(IllegalStateException.class, () -> model.enabled().set(true));
		assertThrows(IllegalStateException.class, () -> model.operator().set(Operator.NOT_EQUAL));
		assertThrows(IllegalStateException.class, () -> model.caseSensitive().set(true));
	}

	@Test
	void lockedIncludesWildcardAndAutoEnable() {
		ConditionModel<String> model = ConditionModel.builder()
						.type(String.class)
						.autoEnable(false)
						.build();
		model.operands().wildcard().set(Wildcard.PREFIX_AND_POSTFIX);
		model.set().equalTo("abc");
		model.enabled().set(false);
		AtomicInteger notifications = new AtomicInteger();
		model.changed().addListener(notifications::incrementAndGet);
		model.locked().set(true);

		// the wildcard is part of the condition
		assertThrows(IllegalStateException.class, () -> model.operands().wildcard().set(Wildcard.NONE));
		assertEquals(Wildcard.PREFIX_AND_POSTFIX, model.operands().wildcard().get());
		// auto enabling would enable it, having an operand
		assertThrows(IllegalStateException.class, () -> model.autoEnable().set(true));
		assertFalse(model.autoEnable().is());
		assertFalse(model.enabled().is());
		assertEquals(0, notifications.get());

		model.locked().set(false);
		model.operands().wildcard().set(Wildcard.NONE);
		model.autoEnable().set(true);
		assertTrue(model.enabled().is());
	}

	@Test
	void multiConditionString() {
		ConditionModel<String> condition = ConditionModel.builder()
						.type(String.class).build();
		condition.caseSensitive().set(false);
		condition.operands().wildcard().set(Wildcard.NONE);

		Collection<String> strings = asList("abc", "def");
		condition.operands().in().set(strings);

		assertTrue(condition.operands().in().get().containsAll(strings));
	}

	@Test
	void autoEnable_equal_enablesWithEqualValue() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		condition.operator().set(Operator.EQUAL);
		Operands<Integer> operands = condition.operands();

		assertFalse(condition.enabled().is());
		operands.equal().set(TEST_VALUE_1);
		assertTrue(condition.enabled().is());
		operands.equal().set(null);
		assertFalse(condition.enabled().is());

		// Setting other operands should not affect auto-enable for EQUAL
		condition.enabled().set(false);
		operands.upper().set(TEST_VALUE_1);
		operands.lower().set(TEST_VALUE_1);
		assertFalse(condition.enabled().is());
	}

	@Test
	void autoEnable_notEqual_enablesWithEqualValue() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		condition.operator().set(Operator.NOT_EQUAL);
		Operands<Integer> operands = condition.operands();

		assertFalse(condition.enabled().is());
		operands.equal().set(TEST_VALUE_1);
		assertTrue(condition.enabled().is());
		operands.equal().set(null);
		assertFalse(condition.enabled().is());

		// Setting other operands should not affect auto-enable for NOT_EQUAL
		condition.enabled().set(false);
		operands.upper().set(TEST_VALUE_1);
		operands.lower().set(TEST_VALUE_1);
		assertFalse(condition.enabled().is());
	}

	@Test
	void autoEnable_lessThan_enablesWithUpperValue() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		condition.operator().set(Operator.LESS_THAN);
		Operands<Integer> operands = condition.operands();

		assertFalse(condition.enabled().is());
		operands.upper().set(TEST_VALUE_1);
		assertTrue(condition.enabled().is());
		operands.upper().set(null);
		assertFalse(condition.enabled().is());

		// Setting lower operand should not affect auto-enable for LESS_THAN
		operands.lower().set(TEST_VALUE_1);
		assertFalse(condition.enabled().is());
	}

	@Test
	void autoEnable_lessThanOrEqual_enablesWithUpperValue() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		condition.operator().set(Operator.LESS_THAN_OR_EQUAL);
		Operands<Integer> operands = condition.operands();

		assertFalse(condition.enabled().is());
		operands.upper().set(TEST_VALUE_1);
		assertTrue(condition.enabled().is());
		operands.upper().set(null);
		assertFalse(condition.enabled().is());

		// Setting lower operand should not affect auto-enable for LESS_THAN_OR_EQUAL
		operands.lower().set(TEST_VALUE_1);
		assertFalse(condition.enabled().is());
	}

	@Test
	void autoEnable_greaterThan_enablesWithLowerValue() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		condition.operator().set(Operator.GREATER_THAN);
		Operands<Integer> operands = condition.operands();

		assertFalse(condition.enabled().is());
		operands.lower().set(TEST_VALUE_1);
		assertTrue(condition.enabled().is());
		operands.lower().set(null);
		assertFalse(condition.enabled().is());

		// Setting upper operand should not affect auto-enable for GREATER_THAN
		operands.upper().set(TEST_VALUE_1);
		assertFalse(condition.enabled().is());
	}

	@Test
	void autoEnable_greaterThanOrEqual_enablesWithLowerValue() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		condition.operator().set(Operator.GREATER_THAN_OR_EQUAL);
		Operands<Integer> operands = condition.operands();

		assertFalse(condition.enabled().is());
		operands.lower().set(TEST_VALUE_1);
		assertTrue(condition.enabled().is());
		operands.lower().set(null);
		assertFalse(condition.enabled().is());

		// Setting upper operand should not affect auto-enable for GREATER_THAN_OR_EQUAL
		operands.upper().set(TEST_VALUE_1);
		assertFalse(condition.enabled().is());
	}

	@Test
	void autoEnable_between_enablesWithBothBounds() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		condition.operator().set(Operator.BETWEEN);
		Operands<Integer> operands = condition.operands();

		assertFalse(condition.enabled().is());

		// Equal operand should not affect auto-enable for BETWEEN
		operands.equal().set(TEST_VALUE_1);
		assertFalse(condition.enabled().is());
		operands.equal().set(null);

		// Single bound is not sufficient
		operands.lower().set(TEST_VALUE_1);
		assertFalse(condition.enabled().is());

		// Both bounds required for auto-enable
		operands.upper().set(TEST_VALUE_2);
		assertTrue(condition.enabled().is());

		// Removing either bound disables
		operands.lower().set(null);
		assertFalse(condition.enabled().is());
		operands.lower().set(TEST_VALUE_1);
		assertTrue(condition.enabled().is());
	}

	@Test
	void autoEnable_betweenExclusive_enablesWithBothBounds() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		condition.operator().set(Operator.BETWEEN_EXCLUSIVE);
		Operands<Integer> operands = condition.operands();

		assertFalse(condition.enabled().is());

		// Equal operand should not affect auto-enable for BETWEEN_EXCLUSIVE
		operands.equal().set(TEST_VALUE_1);
		assertFalse(condition.enabled().is());
		operands.equal().set(null);

		// Single bound is not sufficient
		operands.lower().set(TEST_VALUE_1);
		assertFalse(condition.enabled().is());

		// Both bounds required for auto-enable
		operands.upper().set(TEST_VALUE_2);
		assertTrue(condition.enabled().is());

		// Removing either bound disables
		operands.lower().set(null);
		assertFalse(condition.enabled().is());
		operands.lower().set(TEST_VALUE_1);
		assertTrue(condition.enabled().is());
	}

	@Test
	void autoEnable_notBetween_enablesWithBothBounds() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		condition.operator().set(Operator.NOT_BETWEEN);
		Operands<Integer> operands = condition.operands();

		assertFalse(condition.enabled().is());

		// Equal operand should not affect auto-enable for NOT_BETWEEN
		operands.equal().set(TEST_VALUE_1);
		assertFalse(condition.enabled().is());
		operands.equal().set(null);

		// Single bound is not sufficient
		operands.lower().set(TEST_VALUE_1);
		assertFalse(condition.enabled().is());

		// Both bounds required for auto-enable
		operands.upper().set(TEST_VALUE_2);
		assertTrue(condition.enabled().is());

		// Removing either bound disables
		operands.lower().set(null);
		assertFalse(condition.enabled().is());
		operands.lower().set(TEST_VALUE_1);
		assertTrue(condition.enabled().is());
	}

	@Test
	void autoEnable_notBetweenExclusive_enablesWithBothBounds() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		condition.operator().set(Operator.NOT_BETWEEN_EXCLUSIVE);
		Operands<Integer> operands = condition.operands();

		assertFalse(condition.enabled().is());

		// Equal operand should not affect auto-enable for NOT_BETWEEN_EXCLUSIVE
		operands.equal().set(TEST_VALUE_1);
		assertFalse(condition.enabled().is());
		operands.equal().set(null);

		// Single bound is not sufficient
		operands.lower().set(TEST_VALUE_1);
		assertFalse(condition.enabled().is());

		// Both bounds required for auto-enable
		operands.upper().set(TEST_VALUE_2);
		assertTrue(condition.enabled().is());

		// Removing either bound disables
		operands.lower().set(null);
		assertFalse(condition.enabled().is());
		operands.lower().set(TEST_VALUE_1);
		assertTrue(condition.enabled().is());
	}

	@Test
	void noOperators() {
		assertThrows(IllegalArgumentException.class, () -> ConditionModel.builder()
						.type(String.class)
						.operators(emptyList()));
	}

	@Test
	void includeInteger() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.autoEnable(false)
						.operator(Operator.EQUAL)
						.build();
		condition.enabled().set(true);

		Operands<Integer> operands = condition.operands();
		operands.equal().set(null);
		assertTrue(condition.accepts(null));
		assertFalse(condition.accepts(1));

		condition.operator().set(Operator.NOT_EQUAL);
		assertFalse(condition.accepts(null));
		assertTrue(condition.accepts(1));

		condition.operator().set(Operator.EQUAL);

		operands.equal().set(10);
		assertFalse(condition.accepts(null));
		assertFalse(condition.accepts(9));
		assertTrue(condition.accepts(10));
		assertFalse(condition.accepts(11));

		condition.operator().set(Operator.NOT_EQUAL);
		assertTrue(condition.accepts(null));
		assertTrue(condition.accepts(9));
		assertFalse(condition.accepts(10));
		assertTrue(condition.accepts(11));

		operands.lower().set(10);
		condition.operator().set(Operator.GREATER_THAN_OR_EQUAL);
		assertFalse(condition.accepts(null));
		assertFalse(condition.accepts(9));
		assertTrue(condition.accepts(10));
		assertTrue(condition.accepts(11));
		condition.operator().set(Operator.GREATER_THAN);
		assertFalse(condition.accepts(null));
		assertFalse(condition.accepts(9));
		assertFalse(condition.accepts(10));
		assertTrue(condition.accepts(11));

		operands.upper().set(10);
		condition.operator().set(Operator.LESS_THAN_OR_EQUAL);
		assertFalse(condition.accepts(null));
		assertTrue(condition.accepts(9));
		assertTrue(condition.accepts(10));
		assertFalse(condition.accepts(11));
		condition.operator().set(Operator.LESS_THAN);
		assertFalse(condition.accepts(null));
		assertTrue(condition.accepts(9));
		assertFalse(condition.accepts(10));
		assertFalse(condition.accepts(11));

		operands.lower().set(6);
		condition.operator().set(Operator.BETWEEN);
		assertFalse(condition.accepts(null));
		assertTrue(condition.accepts(6));
		assertTrue(condition.accepts(7));
		assertTrue(condition.accepts(9));
		assertTrue(condition.accepts(10));
		assertFalse(condition.accepts(11));
		assertFalse(condition.accepts(5));
		condition.operator().set(Operator.BETWEEN_EXCLUSIVE);
		assertFalse(condition.accepts(null));
		assertFalse(condition.accepts(6));
		assertTrue(condition.accepts(7));
		assertTrue(condition.accepts(9));
		assertFalse(condition.accepts(10));
		assertFalse(condition.accepts(11));
		assertFalse(condition.accepts(5));

		// NOT_BETWEEN is the true complement of BETWEEN [6, 10]: the bounds are excluded from the match, null included
		condition.operator().set(Operator.NOT_BETWEEN);
		assertTrue(condition.accepts(null));
		assertFalse(condition.accepts(6));
		assertFalse(condition.accepts(7));
		assertFalse(condition.accepts(9));
		assertFalse(condition.accepts(10));
		assertTrue(condition.accepts(11));
		assertTrue(condition.accepts(5));
		// NOT_BETWEEN_EXCLUSIVE is the true complement of BETWEEN_EXCLUSIVE (6, 10): the bounds are included, null as well
		condition.operator().set(Operator.NOT_BETWEEN_EXCLUSIVE);
		assertTrue(condition.accepts(null));
		assertTrue(condition.accepts(6));
		assertFalse(condition.accepts(7));
		assertFalse(condition.accepts(9));
		assertTrue(condition.accepts(10));
		assertTrue(condition.accepts(11));
		assertTrue(condition.accepts(5));

		operands.upper().set(null);
		operands.lower().set(null);
		condition.operator().set(Operator.BETWEEN);
		assertTrue(condition.accepts(1));
		assertTrue(condition.accepts(8));
		assertTrue(condition.accepts(11));
		condition.operator().set(Operator.BETWEEN_EXCLUSIVE);
		assertTrue(condition.accepts(1));
		assertTrue(condition.accepts(8));
		assertTrue(condition.accepts(11));
		condition.operator().set(Operator.NOT_BETWEEN);
		assertTrue(condition.accepts(1));
		assertTrue(condition.accepts(8));
		assertTrue(condition.accepts(11));
		condition.operator().set(Operator.NOT_BETWEEN_EXCLUSIVE);
		assertTrue(condition.accepts(1));
		assertTrue(condition.accepts(8));
		assertTrue(condition.accepts(11));

		assertTrue(condition.accepts(null));
		assertTrue(condition.accepts(5));
		assertTrue(condition.accepts(6));
		assertTrue(condition.accepts(7));

		condition.operator().set(Operator.IN);
		operands.in().set(asList(1, 2, 3));
		assertTrue(condition.accepts(1));
		assertTrue(condition.accepts(2));
		assertTrue(condition.accepts(3));
		assertFalse(condition.accepts(4));
		condition.operator().set(Operator.NOT_IN);
		assertFalse(condition.accepts(1));
		assertFalse(condition.accepts(2));
		assertFalse(condition.accepts(3));
		assertTrue(condition.accepts(4));
	}

	@Test
	void acceptsString() {
		ConditionModel<String> condition = ConditionModel.builder()
						.type(String.class)
						.autoEnable(false)
						.build();
		condition.enabled().set(true);

		condition.operator().set(Operator.EQUAL);
		Operands<String> operands = condition.operands();
		operands.equal().set("hello");
		assertTrue(condition.accepts("hello"));
		operands.equal().set("hell%");
		assertTrue(condition.accepts("hello"));
		assertFalse(condition.accepts("helo"));
		operands.equal().set("%ell%");
		assertTrue(condition.accepts("hello"));
		assertFalse(condition.accepts("helo"));

		condition.caseSensitive().set(false);
		assertTrue(condition.accepts("HELlo"));
		assertFalse(condition.accepts("heLo"));
		assertFalse(condition.accepts(null));

		operands.equal().set("%");
		assertTrue(condition.accepts("hello"));
		assertTrue(condition.accepts("helo"));

		condition.caseSensitive().set(true);
		operands.equal().set("hello");
		condition.operator().set(Operator.NOT_EQUAL);
		assertFalse(condition.accepts("hello"));
		operands.equal().set("hell%");
		assertFalse(condition.accepts("hello"));
		assertTrue(condition.accepts("helo"));
		operands.equal().set("%ell%");
		assertFalse(condition.accepts("hello"));
		assertTrue(condition.accepts("helo"));

		condition.caseSensitive().set(false);
		assertFalse(condition.accepts("HELlo"));
		assertTrue(condition.accepts("heLo"));
		assertTrue(condition.accepts(null));

		operands.equal().set("%");
		assertFalse(condition.accepts("hello"));
		assertFalse(condition.accepts("helo"));

		operands.equal().set("hell");
		condition.operator().set(Operator.EQUAL);
		condition.operands().wildcard().set(Wildcard.NONE);
		assertTrue(condition.accepts("HELl"));
		assertTrue(condition.accepts("hElL"));
		condition.operator().set(Operator.NOT_EQUAL);
		assertFalse(condition.accepts("HELl"));
		assertFalse(condition.accepts("hElL"));

		condition.operator().set(Operator.EQUAL);
		condition.operands().wildcard().set(Wildcard.PREFIX_AND_POSTFIX);
		assertTrue(condition.accepts("hELlo"));
		assertTrue(condition.accepts("rhElLoo"));
		condition.operator().set(Operator.NOT_EQUAL);
		assertFalse(condition.accepts("hELlo"));
		assertFalse(condition.accepts("rhElLoo"));
	}

	@Test
	void acceptCharacter() {
		ConditionModel<Character> condition = ConditionModel.builder()
						.type(Character.class)
						.build();
		condition.autoEnable().set(false);
		condition.enabled().set(true);

		condition.caseSensitive().set(true);
		condition.operator().set(Operator.EQUAL);
		condition.operands().equal().set('h');
		assertTrue(condition.accepts('h'));
		assertFalse(condition.accepts('H'));

		condition.caseSensitive().set(false);
		assertTrue(condition.accepts('H'));
	}

	@Nested
	@DisplayName("Set operations")
	class SetOperationsTest {

		private ConditionModel<Integer> condition;

		@BeforeEach
		void setUp() {
			condition = ConditionModel.builder()
							.type(Integer.class)
							.autoEnable(false)
							.build();
		}

		@Nested
		@DisplayName("Null operations")
		class NullOperationsTest {

			@Test
			@DisplayName("isNull operation")
			void set_isNull_enablesCondition() {
				// The operand and the operator as they were, enabling it the change
				boolean changed = condition.set().isNull();

				assertTrue(changed);
				assertTrue(condition.enabled().is());
				assertFalse(condition.set().isNull());
			}

			@Test
			@DisplayName("isNotNull operation")
			void set_isNotNull_enablesCondition() {
				boolean changed = condition.set().isNotNull();

				assertTrue(changed);
				assertTrue(condition.enabled().is());
				assertEquals(Operator.NOT_EQUAL, condition.operator().get());
				assertNull(condition.operands().equal().get());
				assertTrue(condition.accepts(TEST_VALUE_1));
				assertFalse(condition.accepts(null));
			}

			@Test
			@DisplayName("isNotNull operation after in")
			void set_isNotNullAfterIn_rejectsNullOnly() {
				// The in operands left as they were, not part of the condition
				condition.set().in(TEST_VALUE_1, TEST_VALUE_2);
				condition.set().isNotNull();

				assertTrue(condition.accepts(TEST_VALUE_1));
				assertTrue(condition.accepts(TEST_VALUE_2));
				assertFalse(condition.accepts(null));
			}
		}

		@Nested
		@DisplayName("Equality operations")
		class EqualityOperationsTest {

			@Test
			@DisplayName("equals and hashCode throw exceptions")
			void use_equals_instead_of_equalTo_throwsException() {
				assertThrows(UnsupportedOperationException.class, () -> condition.set().equals(TEST_VALUE_1));
				assertThrows(UnsupportedOperationException.class, () -> condition.set().hashCode());
			}

			@Test
			@DisplayName("equalTo with value enables condition")
			void set_equalToWithValue_enablesCondition() {
				boolean changed = condition.set().equalTo(TEST_VALUE_1);

				assertTrue(changed);
				assertTrue(condition.enabled().is());
			}

			@Test
			@DisplayName("equalTo with null disables condition")
			void set_equalToWithNull_disablesCondition() {
				// First set a non-null value to ensure state change
				condition.set().equalTo(TEST_VALUE_1);

				boolean changed = condition.set().equalTo(null);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("notEqualTo with value enables condition")
			void set_notEqualToWithValue_enablesCondition() {
				boolean changed = condition.set().notEqualTo(TEST_VALUE_1);

				assertTrue(changed);
				assertTrue(condition.enabled().is());
			}

			@Test
			@DisplayName("notEqualTo with null disables condition")
			void set_notEqualToWithNull_disablesCondition() {
				// First set a non-null value to ensure state change
				condition.set().notEqualTo(TEST_VALUE_1);

				boolean changed = condition.set().notEqualTo(null);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}
		}

		@Nested
		@DisplayName("Comparison operations")
		class ComparisonOperationsTest {

			@Test
			@DisplayName("greaterThan with value enables condition")
			void set_greaterThanWithValue_enablesCondition() {
				boolean changed = condition.set().greaterThan(TEST_VALUE_1);

				assertTrue(changed);
				assertTrue(condition.enabled().is());
			}

			@Test
			@DisplayName("greaterThan with null disables condition")
			void set_greaterThanWithNull_disablesCondition() {
				// First set a non-null value to ensure state change
				condition.set().greaterThan(TEST_VALUE_1);

				boolean changed = condition.set().greaterThan(null);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("greaterThanOrEqualTo with value enables condition")
			void set_greaterThanOrEqualToWithValue_enablesCondition() {
				boolean changed = condition.set().greaterThanOrEqualTo(TEST_VALUE_1);

				assertTrue(changed);
				assertTrue(condition.enabled().is());
			}

			@Test
			@DisplayName("greaterThanOrEqualTo with null disables condition")
			void set_greaterThanOrEqualToWithNull_disablesCondition() {
				// First set a non-null value to ensure state change
				condition.set().greaterThanOrEqualTo(TEST_VALUE_1);

				boolean changed = condition.set().greaterThanOrEqualTo(null);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("lessThan with value enables condition")
			void set_lessThanWithValue_enablesCondition() {
				boolean changed = condition.set().lessThan(TEST_VALUE_1);

				assertTrue(changed);
				assertTrue(condition.enabled().is());
			}

			@Test
			@DisplayName("lessThan with null disables condition")
			void set_lessThanWithNull_disablesCondition() {
				// First set a non-null value to ensure state change
				condition.set().lessThan(TEST_VALUE_1);

				boolean changed = condition.set().lessThan(null);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("lessThanOrEqualTo with value enables condition")
			void set_lessThanOrEqualToWithValue_enablesCondition() {
				boolean changed = condition.set().lessThanOrEqualTo(TEST_VALUE_1);

				assertTrue(changed);
				assertTrue(condition.enabled().is());
			}

			@Test
			@DisplayName("lessThanOrEqualTo with null disables condition")
			void set_lessThanOrEqualToWithNull_disablesCondition() {
				// First set a non-null value to ensure state change
				condition.set().lessThanOrEqualTo(TEST_VALUE_1);

				boolean changed = condition.set().lessThanOrEqualTo(null);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}
		}

		@Nested
		@DisplayName("Collection operations")
		class CollectionOperationsTest {

			@Test
			@DisplayName("in with values enables condition")
			void set_inWithValues_enablesCondition() {
				boolean changed = condition.set().in(TEST_VALUE_1, TEST_VALUE_2);

				assertTrue(changed);
				assertTrue(condition.enabled().is());
			}

			@Test
			@DisplayName("in with empty list disables condition")
			void set_inWithEmptyList_disablesCondition() {
				boolean changed = condition.set().in(emptyList());

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("notIn with values enables condition")
			void set_notInWithValues_enablesCondition() {
				boolean changed = condition.set().notIn(TEST_VALUE_1, TEST_VALUE_2);

				assertTrue(changed);
				assertTrue(condition.enabled().is());
			}

			@Test
			@DisplayName("notIn with empty list disables condition")
			void set_notInWithEmptyList_disablesCondition() {
				boolean changed = condition.set().notIn(emptyList());

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}
		}

		@Nested
		@DisplayName("Range operations")
		class RangeOperationsTest {

			@Test
			@DisplayName("betweenExclusive with both values enables condition")
			void set_betweenExclusiveWithBothValues_enablesCondition() {
				boolean changed = condition.set().betweenExclusive(TEST_VALUE_1, TEST_VALUE_2);

				assertTrue(changed);
				assertTrue(condition.enabled().is());
			}

			@Test
			@DisplayName("betweenExclusive with lower null disables condition")
			void set_betweenExclusiveWithLowerNull_disablesCondition() {
				// First set valid range to ensure state change
				condition.set().betweenExclusive(TEST_VALUE_1, TEST_VALUE_2);

				boolean changed = condition.set().betweenExclusive(TEST_VALUE_1, null);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("betweenExclusive with upper null disables condition")
			void set_betweenExclusiveWithUpperNull_disablesCondition() {
				// First set valid range to ensure state change
				condition.set().betweenExclusive(TEST_VALUE_1, TEST_VALUE_2);

				boolean changed = condition.set().betweenExclusive(null, TEST_VALUE_2);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("betweenExclusive with both null disables condition")
			void set_betweenExclusiveWithBothNull_disablesCondition() {
				// First set valid range to ensure state change
				condition.set().betweenExclusive(TEST_VALUE_1, TEST_VALUE_2);

				boolean changed = condition.set().betweenExclusive(null, null);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("notBetweenExclusive with both values enables condition")
			void set_notBetweenExclusiveWithBothValues_enablesCondition() {
				boolean changed = condition.set().notBetweenExclusive(TEST_VALUE_1, TEST_VALUE_2);

				assertTrue(changed);
				assertTrue(condition.enabled().is());
			}

			@Test
			@DisplayName("notBetweenExclusive with lower null disables condition")
			void set_notBetweenExclusiveWithLowerNull_disablesCondition() {
				// First set valid range to ensure state change
				condition.set().notBetweenExclusive(TEST_VALUE_1, TEST_VALUE_2);

				boolean changed = condition.set().notBetweenExclusive(TEST_VALUE_1, null);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("notBetweenExclusive with upper null disables condition")
			void set_notBetweenExclusiveWithUpperNull_disablesCondition() {
				// First set valid range to ensure state change
				condition.set().notBetweenExclusive(TEST_VALUE_1, TEST_VALUE_2);

				boolean changed = condition.set().notBetweenExclusive(null, TEST_VALUE_2);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("notBetweenExclusive with both null disables condition")
			void set_notBetweenExclusiveWithBothNull_disablesCondition() {
				// First set valid range to ensure state change
				condition.set().notBetweenExclusive(TEST_VALUE_1, TEST_VALUE_2);

				boolean changed = condition.set().notBetweenExclusive(null, null);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("between with both values enables condition")
			void set_betweenWithBothValues_enablesCondition() {
				boolean changed = condition.set().between(TEST_VALUE_1, TEST_VALUE_2);

				assertTrue(changed);
				assertTrue(condition.enabled().is());
			}

			@Test
			@DisplayName("between with lower null disables condition")
			void set_betweenWithLowerNull_disablesCondition() {
				// First set valid range to ensure state change
				condition.set().between(TEST_VALUE_1, TEST_VALUE_2);

				boolean changed = condition.set().between(TEST_VALUE_1, null);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("between with upper null disables condition")
			void set_betweenWithUpperNull_disablesCondition() {
				// First set valid range to ensure state change
				condition.set().between(TEST_VALUE_1, TEST_VALUE_2);

				boolean changed = condition.set().between(null, TEST_VALUE_2);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("between with both null disables condition")
			void set_betweenWithBothNull_disablesCondition() {
				// First set valid range to ensure state change
				condition.set().between(TEST_VALUE_1, TEST_VALUE_2);

				boolean changed = condition.set().between(null, null);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("notBetween with both values enables condition")
			void set_notBetweenWithBothValues_enablesCondition() {
				boolean changed = condition.set().notBetween(TEST_VALUE_1, TEST_VALUE_2);

				assertTrue(changed);
				assertTrue(condition.enabled().is());
			}

			@Test
			@DisplayName("notBetween with lower null disables condition")
			void set_notBetweenWithLowerNull_disablesCondition() {
				// First set valid range to ensure state change
				condition.set().notBetween(TEST_VALUE_1, TEST_VALUE_2);

				boolean changed = condition.set().notBetween(TEST_VALUE_1, null);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("notBetween with upper null disables condition")
			void set_notBetweenWithUpperNull_disablesCondition() {
				// First set valid range to ensure state change
				condition.set().notBetween(TEST_VALUE_1, TEST_VALUE_2);

				boolean changed = condition.set().notBetween(null, TEST_VALUE_2);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}

			@Test
			@DisplayName("notBetween with both null disables condition")
			void set_notBetweenWithBothNull_disablesCondition() {
				// First set valid range to ensure state change
				condition.set().notBetween(TEST_VALUE_1, TEST_VALUE_2);

				boolean changed = condition.set().notBetween(null, null);

				assertTrue(changed);
				assertFalse(condition.enabled().is());
			}
		}
	}

	@Test
	void temporalEquality() {
		LocalTime localTime = LocalTime.of(10, 30, 15, 541_000_000);

		ConditionModel<LocalTime> timeModel = ConditionModel.builder()
						.type(LocalTime.class)
						.dateTimePattern("HH:mm:ss.SSS")
						.build();
		timeModel.set().equalTo(localTime);
		assertTrue(timeModel.accepts(localTime));

		timeModel = ConditionModel.builder()
						.type(LocalTime.class)
						.dateTimePattern("HH:mm:ss")
						.build();
		timeModel.set().equalTo(LocalTime.of(10, 30, 15));
		assertTrue(timeModel.accepts(localTime));

		timeModel = ConditionModel.builder()
						.type(LocalTime.class)
						.dateTimePattern("HH:mm")
						.build();
		timeModel.set().equalTo(LocalTime.of(10, 30));
		assertTrue(timeModel.accepts(localTime));

		timeModel = ConditionModel.builder()
						.type(LocalTime.class)
						.dateTimePattern("HH")
						.build();
		timeModel.set().equalTo(LocalTime.of(10, 0));
		assertTrue(timeModel.accepts(localTime));

		OffsetDateTime offsetDateTime = OffsetDateTime.of(
						LocalDate.of(2025, Month.OCTOBER, 15),
						LocalTime.of(10, 30, 15, 541_000_000), ZoneOffset.UTC);

		ConditionModel<OffsetDateTime> dateTimeModel = ConditionModel.builder()
						.type(OffsetDateTime.class)
						.dateTimePattern("dd-MM-yyyy HH:mm:ss.SSS")
						.build();
		dateTimeModel.set().equalTo(offsetDateTime);
		assertTrue(dateTimeModel.accepts(offsetDateTime));

		dateTimeModel = ConditionModel.builder()
						.type(OffsetDateTime.class)
						.dateTimePattern("dd-MM-yyyy HH:mm:ss")
						.build();
		dateTimeModel.set().equalTo(OffsetDateTime.of(
						LocalDate.of(2025, Month.OCTOBER, 15),
						LocalTime.of(10, 30, 15), ZoneOffset.UTC));
		assertTrue(dateTimeModel.accepts(offsetDateTime));

		dateTimeModel = ConditionModel.builder()
						.type(OffsetDateTime.class)
						.dateTimePattern("dd-MM-yyyy HH:mm")
						.build();
		dateTimeModel.set().equalTo(OffsetDateTime.of(
						LocalDate.of(2025, Month.OCTOBER, 15),
						LocalTime.of(10, 30), ZoneOffset.UTC));
		assertTrue(dateTimeModel.accepts(offsetDateTime));

		TimeZone timeZone = TimeZone.getDefault();
		try {
			// the hour as displayed, in the JVM's zone, half an hour off UTC's in St. John's
			TimeZone.setDefault(TimeZone.getTimeZone("America/St_Johns"));
			dateTimeModel = ConditionModel.builder()
							.type(OffsetDateTime.class)
							.dateTimePattern("dd-MM-yyyy HH")
							.build();
			// 10:30 UTC displayed as 08:00 -02:30, 10:00 UTC as 07:30
			dateTimeModel.set().equalTo(OffsetDateTime.of(
							LocalDate.of(2025, Month.OCTOBER, 15),
							LocalTime.of(10, 0), ZoneOffset.UTC));
			assertFalse(dateTimeModel.accepts(offsetDateTime));
			// 11:00 UTC as 08:30
			dateTimeModel.set().equalTo(OffsetDateTime.of(
							LocalDate.of(2025, Month.OCTOBER, 15),
							LocalTime.of(11, 0), ZoneOffset.UTC));
			assertTrue(dateTimeModel.accepts(offsetDateTime));

			// an instant the same, the default pattern to the minute
			Instant instant = offsetDateTime.toInstant();
			ConditionModel<Instant> instantModel = ConditionModel.builder()
							.type(Instant.class)
							.build();
			assertEquals(LocaleDateTimePattern.DATE_TIME_PATTERN.getOrThrow(), instantModel.dateTimePattern().orElse(null));
			instantModel.set().equalTo(Instant.parse("2025-10-15T10:30:00Z"));
			assertTrue(instantModel.accepts(instant));
			instantModel = ConditionModel.builder()
							.type(Instant.class)
							.dateTimePattern("dd-MM-yyyy HH")
							.build();
			instantModel.set().equalTo(Instant.parse("2025-10-15T10:00:00Z"));
			assertFalse(instantModel.accepts(instant));
			instantModel.set().equalTo(Instant.parse("2025-10-15T11:00:00Z"));
			assertTrue(instantModel.accepts(instant));
			// a day of the display zone, 08:00 there, starting at 02:30 UTC
			instantModel = ConditionModel.builder()
							.type(Instant.class)
							.dateTimePattern("dd-MM-yyyy")
							.build();
			instantModel.set().equalTo(Instant.parse("2025-10-15T02:30:00Z"));
			assertTrue(instantModel.accepts(instant));
			instantModel.set().equalTo(Instant.parse("2025-10-15T02:29:00Z"));
			assertFalse(instantModel.accepts(instant));
		}
		finally {
			TimeZone.setDefault(timeZone);
		}
	}

	@Test
	void clearNonNull() {
		ConditionModel<Boolean> conditionModel = ConditionModel.builder()
						.type(Boolean.class)
						.operands(new Operands<Boolean>() {
							@Override
							public Value<Boolean> equal() {
								return Value.nonNull(false);
							}
						})
						.build();
		conditionModel.operands().equal().set(true);
		assertTrue(conditionModel.enabled().is());
		conditionModel.clear();
		assertFalse(conditionModel.enabled().is());
	}

	@Test
	void caseInsensitiveWithWildcard() {
		ConditionModel<String> conditionModel = ConditionModel.builder()
						.type(String.class)
						.build();
		conditionModel.caseSensitive().set(false);
		conditionModel.set().equalTo("B%");
		assertTrue(conditionModel.accepts("Brazil"));
	}

	@Test
	void setNotifiesOnce() {
		ConditionModel<String> condition = ConditionModel.builder()
						.type(String.class)
						.build();
		List<String> notified = new ArrayList<>();
		condition.changed().addListener(() -> notified.add(condition.operator().getOrThrow() + " "
						+ condition.operands().equal().get() + " " + condition.operands().lower().get() + " "
						+ condition.operands().upper().get() + " " + condition.enabled().is()));

		assertTrue(condition.set().equalTo("a"));
		assertEquals(singletonList("EQUAL a null null true"), notified);
		// Nothing changed, nothing notified
		assertFalse(condition.set().equalTo("a"));
		assertEquals(1, notified.size());
		assertTrue(condition.set().between("b", "c"));
		assertEquals(asList("EQUAL a null null true", "BETWEEN a b c true"), notified);
		assertTrue(condition.set().equalTo(null));
		assertEquals("EQUAL null b c false", notified.get(2));
		assertEquals(3, notified.size());
	}

	@Test
	void operandNotifiesOnceAutoEnabled() {
		ConditionModel<String> condition = ConditionModel.builder()
						.type(String.class)
						.build();
		List<Boolean> enabledWhenNotified = new ArrayList<>();
		condition.changed().addListener(() -> enabledWhenNotified.add(condition.enabled().is()));

		// The operand and the enabling it causes one change, notified enabled
		condition.operands().equal().set("a");
		assertEquals(singletonList(true), enabledWhenNotified);
		condition.operands().equal().set(null);
		assertEquals(asList(true, false), enabledWhenNotified);
		// An equal operand, which the operand notifies, is no change to the condition
		condition.operands().equal().set(null);
		assertEquals(2, enabledWhenNotified.size());
	}

	@Test
	void clearNotifiesOnce() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		condition.set().between(1, 2);
		condition.operands().equal().set(3);
		condition.operands().in().set(asList(4, 5));
		AtomicInteger notifications = new AtomicInteger();
		condition.changed().addListener(notifications::incrementAndGet);

		condition.clear();
		assertEquals(1, notifications.get());
		assertFalse(condition.enabled().is());
		condition.clear();
		assertEquals(1, notifications.get());
	}

	@Test
	void enabledSetOnceWithinSet() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		condition.set().equalTo(1);
		List<Boolean> enabled = new ArrayList<>();
		condition.enabled().addConsumer(enabled::add);

		// The operand set to null first, which used to disable it on the way, the operator still EQUAL
		condition.set().isNull();
		assertTrue(enabled.isEmpty());
		assertTrue(condition.enabled().is());
	}

	@Test
	void listenerSettingTheCondition() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		AtomicInteger notifications = new AtomicInteger();
		condition.changed().addListener(() -> {
			notifications.incrementAndGet();
			Integer value = condition.operands().equal().get();
			// A listener correcting the condition, as one bound to it may
			if (value != null && value > 10) {
				condition.set().equalTo(10);
			}
		});

		condition.set().equalTo(20);
		assertEquals(10, condition.operands().equal().get());
		assertEquals(2, notifications.get());
	}

	@Test
	void autoEnableNotifiesOnce() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.autoEnable(false)
						.build();
		condition.operands().equal().set(1);
		assertFalse(condition.enabled().is());
		AtomicInteger notifications = new AtomicInteger();
		condition.changed().addListener(notifications::incrementAndGet);

		condition.autoEnable().set(true);
		assertTrue(condition.enabled().is());
		assertEquals(1, notifications.get());
	}

	@Test
	void emptyInMeansNull() {
		// As a null equal operand does, and as the query condition does, IS NULL and IS NOT NULL
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		condition.set().in(emptyList());
		condition.enabled().set(true);
		assertTrue(condition.accepts(null));
		assertFalse(condition.accepts(1));
		condition.set().notIn(emptyList());
		condition.enabled().set(true);
		assertFalse(condition.accepts(null));
		assertTrue(condition.accepts(1));
	}

	@Test
	void update() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.build();
		AtomicInteger notifications = new AtomicInteger();
		condition.changed().addListener(notifications::incrementAndGet);
		// several changes, one notification, the condition not enabled by the operands set
		assertTrue(condition.change(() -> {
			condition.operator().set(Operator.BETWEEN);
			condition.operands().lower().set(1);
			condition.operands().upper().set(10);
		}));
		assertEquals(1, notifications.get());
		assertFalse(condition.enabled().is());
		// unless the changes enable it
		assertTrue(condition.change(() -> {
			condition.operands().upper().set(20);
			condition.enabled().set(true);
		}));
		assertEquals(2, notifications.get());
		assertTrue(condition.enabled().is());
		// nor disabled by an operand cleared
		assertTrue(condition.change(() -> condition.operands().upper().clear()));
		assertTrue(condition.enabled().is());
		assertEquals(3, notifications.get());
		// no change, no notification
		assertFalse(condition.change(() -> condition.operands().lower().set(1)));
		assertEquals(3, notifications.get());
		// an operand set on its own still enables and disables
		condition.operands().upper().set(20);
		assertTrue(condition.enabled().is());
		condition.operands().upper().clear();
		assertFalse(condition.enabled().is());
		assertThrows(NullPointerException.class, () -> condition.change(null));
	}

	@Test
	void inComparesValuesNotTheirForm() {
		// a BigDecimal as an entity holds it, without trailing zeros, the operand as typed
		ConditionModel<BigDecimal> decimal = ConditionModel.builder()
						.type(BigDecimal.class)
						.build();
		decimal.set().equalTo(new BigDecimal("1.50"));
		assertTrue(decimal.accepts(new BigDecimal("1.5")));
		decimal.set().in(new BigDecimal("1.50"), new BigDecimal("0.000"));
		assertTrue(decimal.accepts(new BigDecimal("1.5")));
		assertTrue(decimal.accepts(new BigDecimal("1.500")));
		assertTrue(decimal.accepts(BigDecimal.ZERO));
		assertFalse(decimal.accepts(new BigDecimal("1.51")));
		decimal.set().notIn(new BigDecimal("1.50"));
		assertFalse(decimal.accepts(new BigDecimal("1.5")));
		assertTrue(decimal.accepts(new BigDecimal("1.51")));

		// the operands as compared follow the operands and the case sensitivity
		decimal.set().in(new BigDecimal("2"));
		assertFalse(decimal.accepts(new BigDecimal("1.5")));
		assertTrue(decimal.accepts(new BigDecimal("2.0")));
		decimal.operands().in().add(new BigDecimal("1.5"));
		assertTrue(decimal.accepts(new BigDecimal("1.5")));
		decimal.operands().in().remove(new BigDecimal("2"));
		assertFalse(decimal.accepts(new BigDecimal("2.0")));
		ConditionModel<String> string = ConditionModel.builder()
						.type(String.class)
						.caseSensitive(false)
						.build();
		string.set().in("Brazil");
		assertTrue(string.accepts("brazil"));
		string.caseSensitive().set(true);
		assertFalse(string.accepts("brazil"));
		assertTrue(string.accepts("Brazil"));
		string.caseSensitive().set(false);
		assertTrue(string.accepts("BRAZIL"));
	}

	@Test
	void wildcardMatchesLineBreaks() {
		ConditionModel<String> condition = ConditionModel.builder()
						.type(String.class)
						.build();
		condition.operands().wildcard().set(Wildcard.PREFIX_AND_POSTFIX);
		condition.set().equalTo("abc");
		assertTrue(condition.accepts("xabcx"));
		// a value of several lines, a wildcard matching what a query condition's does
		assertTrue(condition.accepts("one\nabc\nthree"));
		assertTrue(condition.accepts("abc\n"));
		assertTrue(condition.accepts("one\r\nABC"));
		assertFalse(condition.accepts("one\nab\nc"));
		condition.set().notEqualTo("abc");
		assertFalse(condition.accepts("one\nabc\nthree"));
		assertTrue(condition.accepts("one\ntwo"));
		condition.set().equalTo("one%three");
		assertTrue(condition.accepts("one\nabc\nthree"));
		// the pattern follows the operand, the wildcard and the case sensitivity
		condition.set().equalTo("two");
		assertFalse(condition.accepts("one\nabc\nthree"));
		assertTrue(condition.accepts("one\nTWO"));
		condition.caseSensitive().set(true);
		assertFalse(condition.accepts("one\nTWO"));
		condition.operands().wildcard().set(Wildcard.POSTFIX);
		assertFalse(condition.accepts("one\ntwo"));
		assertTrue(condition.accepts("two\none"));
	}

	@Test
	void rangeCaseInsensitive() {
		// not case sensitive, the bounds are compared as the value is, an upper case bound included
		ConditionModel<String> condition = ConditionModel.builder()
						.type(String.class)
						.caseSensitive(false)
						.build();
		condition.set().lessThan("M");
		assertTrue(condition.accepts("Adam"));
		assertTrue(condition.accepts("adam"));
		assertFalse(condition.accepts("Zoe"));
		assertFalse(condition.accepts("m"));
		condition.set().lessThanOrEqualTo("M");
		assertTrue(condition.accepts("m"));
		condition.set().greaterThan("M");
		assertFalse(condition.accepts("Adam"));
		assertTrue(condition.accepts("Zoe"));
		assertTrue(condition.accepts("zoe"));
		condition.set().greaterThanOrEqualTo("M");
		assertTrue(condition.accepts("m"));
		condition.set().between("A", "M");
		assertTrue(condition.accepts("Bob"));
		assertTrue(condition.accepts("a"));
		assertFalse(condition.accepts("Zoe"));
		condition.set().betweenExclusive("A", "M");
		assertTrue(condition.accepts("Bob"));
		assertFalse(condition.accepts("a"));
		condition.set().notBetween("A", "M");
		assertFalse(condition.accepts("Bob"));
		assertTrue(condition.accepts("Zoe"));
		condition.set().notBetweenExclusive("A", "M");
		assertFalse(condition.accepts("Bob"));
		assertTrue(condition.accepts("a"));

		// case sensitive, as the values are, an upper case letter before any lower case one
		condition.caseSensitive().set(true);
		condition.set().lessThan("M");
		assertTrue(condition.accepts("Adam"));
		assertFalse(condition.accepts("adam"));

		ConditionModel<Character> character = ConditionModel.builder()
						.type(Character.class)
						.caseSensitive(false)
						.build();
		character.set().lessThan('B');
		assertTrue(character.accepts('A'));
		assertTrue(character.accepts('a'));
		assertFalse(character.accepts('c'));
	}

	@Test
	void defaultDateTimePattern() {
		// the pattern each temporal type is displayed in by default, none for other types
		assertEquals(LocaleDateTimePattern.DATE_PATTERN.get(),
						ConditionModel.builder().type(LocalDate.class).build().dateTimePattern().orElse(null));
		assertEquals(LocaleDateTimePattern.TIME_PATTERN.get(),
						ConditionModel.builder().type(LocalTime.class).build().dateTimePattern().orElse(null));
		assertEquals(LocaleDateTimePattern.DATE_TIME_PATTERN.get(),
						ConditionModel.builder().type(LocalDateTime.class).build().dateTimePattern().orElse(null));
		assertEquals(LocaleDateTimePattern.DATE_TIME_PATTERN.get(),
						ConditionModel.builder().type(OffsetDateTime.class).build().dateTimePattern().orElse(null));
		assertFalse(ConditionModel.builder().type(String.class).build().dateTimePattern().isPresent());

		// a date is compared as it is, without or with a pattern, one with a time included
		LocalDate date = LocalDate.of(2026, 1, 1);
		ConditionModel<LocalDate> condition = ConditionModel.builder()
						.type(LocalDate.class)
						.build();
		condition.set().equalTo(date);
		assertTrue(condition.accepts(date));
		assertFalse(condition.accepts(date.plusDays(1)));
		condition.set().between(date, date.plusDays(2));
		assertTrue(condition.accepts(date.plusDays(1)));
		ConditionModel<LocalDate> withTime = ConditionModel.builder()
						.type(LocalDate.class)
						.dateTimePattern("yyyy-MM-dd HH:mm:ss")
						.build();
		withTime.set().equalTo(date);
		assertTrue(withTime.accepts(date));

		// a date and time to the minute by default, as it is displayed
		ConditionModel<LocalDateTime> dateTime = ConditionModel.builder()
						.type(LocalDateTime.class)
						.dateTimePattern("yyyy-MM-dd HH:mm")
						.build();
		dateTime.set().equalTo(date.atTime(10, 15));
		assertTrue(dateTime.accepts(date.atTime(10, 15, 30)));
	}

	@Test
	void temporalAtPatternPrecision() {
		LocalDate date = LocalDate.of(2026, 1, 1);
		// an operand finer than the pattern, set in code, is compared at the precision of the pattern as the values are
		ConditionModel<LocalDateTime> minutes = ConditionModel.builder()
						.type(LocalDateTime.class)
						.dateTimePattern("yyyy-MM-dd HH:mm")
						.build();
		minutes.set().equalTo(date.atTime(10, 15, 30));
		assertTrue(minutes.accepts(date.atTime(10, 15, 45)));
		assertTrue(minutes.accepts(date.atTime(10, 15)));
		assertFalse(minutes.accepts(date.atTime(10, 16)));
		minutes.set().notEqualTo(date.atTime(10, 15, 30));
		assertFalse(minutes.accepts(date.atTime(10, 15, 45)));
		minutes.set().lessThanOrEqualTo(date.atTime(10, 15, 30));
		assertTrue(minutes.accepts(date.atTime(10, 15, 59)));
		assertFalse(minutes.accepts(date.atTime(10, 16)));
		minutes.set().lessThan(date.atTime(10, 15, 30));
		assertFalse(minutes.accepts(date.atTime(10, 15, 10)));
		minutes.set().greaterThan(date.atTime(10, 15, 30));
		assertFalse(minutes.accepts(date.atTime(10, 15, 59)));
		assertTrue(minutes.accepts(date.atTime(10, 16)));
		minutes.set().in(date.atTime(10, 15, 30), date.atTime(11, 0, 1));
		assertTrue(minutes.accepts(date.atTime(10, 15, 10)));
		assertTrue(minutes.accepts(date.atTime(11, 0, 59)));
		assertFalse(minutes.accepts(date.atTime(10, 16)));
		minutes.set().between(date.atTime(10, 15, 30), date.atTime(10, 15, 40));
		assertTrue(minutes.accepts(date.atTime(10, 15, 5)));
		assertTrue(minutes.accepts(date.atTime(10, 15, 59)));
		minutes.set().notBetween(date.atTime(10, 15, 30), date.atTime(10, 15, 40));
		assertFalse(minutes.accepts(date.atTime(10, 15, 59)));

		// a date and time displayed as a date is compared as one
		ConditionModel<LocalDateTime> days = ConditionModel.builder()
						.type(LocalDateTime.class)
						.dateTimePattern("yyyy-MM-dd")
						.build();
		days.set().equalTo(date.atStartOfDay());
		assertTrue(days.accepts(date.atTime(10, 15)));
		assertTrue(days.accepts(date.atTime(23, 59, 59)));
		assertFalse(days.accepts(date.plusDays(1).atStartOfDay()));
		days.set().lessThanOrEqualTo(date.atTime(8, 0));
		assertTrue(days.accepts(date.atTime(23, 59)));

		// the hour as any of its pattern letters, single ones included, quoted text not being pattern letters
		for (String pattern : asList("yyyy-MM-dd hh a", "yyyy-MM-dd H", "yyyy-MM-dd 'um' HH")) {
			ConditionModel<LocalDateTime> hours = ConditionModel.builder()
							.type(LocalDateTime.class)
							.dateTimePattern(pattern)
							.build();
			hours.set().equalTo(date.atTime(10, 0));
			assertTrue(hours.accepts(date.atTime(10, 15)), pattern);
			assertFalse(hours.accepts(date.atTime(11, 0)), pattern);
		}
		// minutes and seconds as single letters
		ConditionModel<LocalTime> time = ConditionModel.builder()
						.type(LocalTime.class)
						.dateTimePattern("H:m")
						.build();
		time.set().equalTo(LocalTime.of(10, 15));
		assertTrue(time.accepts(LocalTime.of(10, 15, 30)));
		assertFalse(time.accepts(LocalTime.of(10, 16)));
		// fractions of a second, nothing left out
		time = ConditionModel.builder()
						.type(LocalTime.class)
						.dateTimePattern("HH:mm:ss.S")
						.build();
		time.set().equalTo(LocalTime.of(10, 15, 30));
		assertFalse(time.accepts(LocalTime.of(10, 15, 30, 500_000_000)));
		// a time with a pattern displaying none is left as it is
		time = ConditionModel.builder()
						.type(LocalTime.class)
						.dateTimePattern("yyyy-MM-dd")
						.build();
		time.set().equalTo(LocalTime.of(10, 15, 30));
		assertTrue(time.accepts(LocalTime.of(10, 15, 30)));
		assertFalse(time.accepts(LocalTime.of(10, 15, 31)));
	}

	@Test
	void operatorsCopied() {
		List<Operator> operators = new ArrayList<>(asList(Operator.EQUAL, Operator.IN));
		ConditionModel.Builder<Integer> builder = ConditionModel.builder()
						.type(Integer.class)
						.operators(operators);
		// the list given is the caller's to change, without changing the operators of the builder or a model built
		operators.add(Operator.BETWEEN);
		ConditionModel<Integer> condition = builder.build();
		operators.add(Operator.LESS_THAN);
		assertEquals(asList(Operator.EQUAL, Operator.IN), condition.operators());
		assertThrows(IllegalArgumentException.class, () -> condition.set().between(1, 2));
		assertThrows(UnsupportedOperationException.class, () -> condition.operators().add(Operator.BETWEEN));
	}

	@Test
	void initialOperator() {
		// equal unless operators are specified, then the first of them, as the entity framework's condition builders have it
		assertEquals(Operator.EQUAL, ConditionModel.builder().type(Integer.class).build().operator().get());
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.operators(asList(Operator.IN, Operator.NOT_IN, Operator.EQUAL))
						.build();
		assertEquals(Operator.IN, condition.operator().get());
		condition.set().equalTo(1);
		condition.clear();
		assertEquals(Operator.IN, condition.operator().get());
		// one specified, whichever is specified first
		condition = ConditionModel.builder()
						.type(Integer.class)
						.operator(Operator.NOT_IN)
						.operators(asList(Operator.IN, Operator.NOT_IN))
						.build();
		assertEquals(Operator.NOT_IN, condition.operator().get());
		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> ConditionModel.builder()
						.type(Integer.class)
						.operators(asList(Operator.IN, Operator.NOT_IN))
						.operator(Operator.EQUAL)
						.build());
		assertTrue(exception.getMessage().contains("EQUAL"));
	}

	@Test
	void acceptsValueType() {
		// a value of the type of the condition, one which is Comparable to a supertype of its own included
		ConditionModel<LocalDate> date = ConditionModel.builder()
						.type(LocalDate.class)
						.build();
		date.set().lessThanOrEqualTo(LocalDate.of(2026, 1, 1));
		assertTrue(date.accepts(LocalDate.of(2026, 1, 1)));
		assertFalse(date.accepts(LocalDate.of(2026, 1, 2)));
		assertFalse(date.accepts(null));
		// a type which is not Comparable can be asked whether it is null, and not compared
		ConditionModel<byte[]> bytes = ConditionModel.builder()
						.type(byte[].class)
						.build();
		bytes.set().isNull();
		assertTrue(bytes.accepts(null));
		assertFalse(bytes.accepts(new byte[] {1}));
		bytes.set().equalTo(new byte[] {1});
		assertThrows(IllegalStateException.class, () -> bytes.accepts(new byte[] {1}));
	}

	@Test
	void refusedSetChangesNothing() {
		ConditionModel<Integer> condition = ConditionModel.builder()
						.type(Integer.class)
						.operators(asList(Operator.BETWEEN, Operator.EQUAL))
						.operator(Operator.BETWEEN)
						.build();
		condition.set().between(1, 10);
		AtomicInteger notifications = new AtomicInteger();
		condition.changed().addListener(notifications::incrementAndGet);
		// an operator not available, the lower bound is the operand it would set
		assertThrows(IllegalArgumentException.class, () -> condition.set().greaterThan(5));
		assertEquals(Operator.BETWEEN, condition.operator().get());
		assertEquals(1, condition.operands().lower().get());
		assertEquals(10, condition.operands().upper().get());
		assertTrue(condition.enabled().is());
		assertEquals(0, notifications.get());
		assertThrows(IllegalArgumentException.class, () -> condition.set().in(1, 2));
		assertTrue(condition.operands().in().isEmpty());
		assertThrows(IllegalArgumentException.class, () -> condition.set().notBetween(2, 3));
		assertEquals(1, condition.operands().lower().get());

		// a boolean condition has equal only, is not null must not leave it is null
		ConditionModel<Boolean> bool = ConditionModel.builder()
						.type(Boolean.class)
						.build();
		bool.set().equalTo(true);
		assertThrows(IllegalArgumentException.class, () -> bool.set().isNotNull());
		assertEquals(Boolean.TRUE, bool.operands().equal().get());
		assertEquals(Operator.EQUAL, bool.operator().get());
		assertTrue(bool.enabled().is());
	}

	@Test
	void offsetDateTimeComparedByInstant() {
		// The same instant, as a database returns it and as typed in another time zone
		OffsetDateTime utc = OffsetDateTime.of(2026, 1, 1, 10, 15, 0, 0, ZoneOffset.UTC);
		OffsetDateTime typed = utc.withOffsetSameInstant(ZoneOffset.ofHours(1));
		OffsetDateTime later = typed.plusHours(1);
		ConditionModel<OffsetDateTime> condition = ConditionModel.builder()
						.type(OffsetDateTime.class)
						.dateTimePattern("yyyy-MM-dd HH:mm")
						.build();
		condition.set().equalTo(typed);
		assertTrue(condition.accepts(utc));
		// truncated to the pattern in its own offset, as it is displayed
		assertTrue(condition.accepts(utc.plusSeconds(30)));
		assertFalse(condition.accepts(utc.plusMinutes(1)));
		condition.set().notEqualTo(typed);
		assertFalse(condition.accepts(utc));
		assertTrue(condition.accepts(utc.plusMinutes(1)));
		condition.set().in(typed, later);
		assertTrue(condition.accepts(utc));
		assertTrue(condition.accepts(utc.plusHours(1)));
		assertFalse(condition.accepts(utc.plusMinutes(1)));
		condition.set().notIn(typed, later);
		assertFalse(condition.accepts(utc));
		assertTrue(condition.accepts(utc.plusMinutes(1)));
		condition.set().between(typed, typed);
		assertTrue(condition.accepts(utc));
		condition.set().notBetween(typed, typed);
		assertFalse(condition.accepts(utc));
		condition.set().betweenExclusive(typed.minusMinutes(1), typed.plusMinutes(1));
		assertTrue(condition.accepts(utc));
		condition.set().notBetweenExclusive(typed.minusMinutes(1), typed.plusMinutes(1));
		assertFalse(condition.accepts(utc));
		condition.set().lessThanOrEqualTo(typed);
		assertTrue(condition.accepts(utc));
		condition.set().lessThan(typed);
		assertFalse(condition.accepts(utc));
		condition.set().greaterThanOrEqualTo(typed);
		assertTrue(condition.accepts(utc));
		condition.set().greaterThan(typed);
		assertFalse(condition.accepts(utc));
	}

	@Test
	void inCaseInsensitive() {
		ConditionModel<String> conditionModel = ConditionModel.builder()
						.type(String.class)
						.build();
		conditionModel.caseSensitive().set(false);
		conditionModel.set().in(asList("Brazil", "USA"));
		assertTrue(conditionModel.accepts("braZil"));
		assertTrue(conditionModel.accepts("uSa"));
	}
}
