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
 * Copyright (c) 2024 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.model.condition;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public final class DefaultTableConditionsTest {

	@Test
	void persist() {
		Map<String, ConditionModel<?>> conditions = new HashMap<>();
		ConditionModel<String> one = ConditionModel.builder().type(String.class).build();
		conditions.put("one", one);
		ConditionModel<String> two = ConditionModel.builder().type(String.class).build();
		conditions.put("two", two);
		ConditionModel<String> three = ConditionModel.builder().type(String.class).build();
		conditions.put("three", three);
		DefaultTableConditions<String> model = new DefaultTableConditions<>(conditions);
		one.enabled().set(true);
		two.enabled().set(true);
		three.enabled().set(true);

		model.clear();
		assertFalse(one.enabled().is());
		assertFalse(two.enabled().is());
		assertFalse(three.enabled().is());

		assertThrows(IllegalArgumentException.class, () -> model.persist().add("four"));

		model.persist().add("two");

		one.enabled().set(true);
		two.enabled().set(true);
		three.enabled().set(true);

		model.clear();
		assertFalse(one.enabled().is());
		assertTrue(two.enabled().is());
		assertFalse(three.enabled().is());
	}

	@Test
	void clearNotifiesOnce() {
		Map<String, ConditionModel<?>> conditions = new HashMap<>();
		ConditionModel<String> one = ConditionModel.builder().type(String.class).build();
		conditions.put("one", one);
		ConditionModel<String> two = ConditionModel.builder().type(String.class).build();
		conditions.put("two", two);
		ConditionModel<String> three = ConditionModel.builder().type(String.class).build();
		conditions.put("three", three);
		DefaultTableConditions<String> model = new DefaultTableConditions<>(conditions);
		AtomicInteger changed = new AtomicInteger();
		// the conditions as a listener finds them when notified
		AtomicInteger enabledWhenNotified = new AtomicInteger();
		model.changed().addListener(() -> {
			changed.incrementAndGet();
			enabledWhenNotified.set((int) conditions.values().stream().filter(condition -> condition.enabled().is()).count());
		});
		one.set().equalTo("one");
		two.set().equalTo("two");
		three.set().equalTo("three");
		assertEquals(3, changed.get());

		// one change, all of them cleared by then
		model.clear();
		assertEquals(4, changed.get());
		assertEquals(0, enabledWhenNotified.get());
		// nothing to clear, no change
		model.clear();
		assertEquals(4, changed.get());
		// a condition changing on its own notifies as before
		one.set().equalTo("one");
		assertEquals(5, changed.get());
	}

	@Test
	void clearLeavesLocked() {
		Map<String, ConditionModel<?>> conditions = new HashMap<>();
		ConditionModel<String> one = ConditionModel.builder().type(String.class).build();
		conditions.put("one", one);
		ConditionModel<String> two = ConditionModel.builder().type(String.class).build();
		conditions.put("two", two);
		ConditionModel<String> three = ConditionModel.builder().type(String.class).build();
		conditions.put("three", three);
		DefaultTableConditions<String> model = new DefaultTableConditions<>(conditions);
		one.set().equalTo("one");
		two.set().equalTo("two");
		three.set().equalTo("three");
		two.locked().set(true);

		// the locked one left as it is, each of the others cleared, whichever comes first
		model.clear();
		assertFalse(one.enabled().is());
		assertNull(one.operands().equal().get());
		assertTrue(two.enabled().is());
		assertEquals("two", two.operands().equal().get());
		assertFalse(three.enabled().is());
		assertNull(three.operands().equal().get());

		two.locked().set(false);
		model.clear();
		assertFalse(two.enabled().is());
	}
}
