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
package is.codion.tools.loadtest.randomizer;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class DefaultItemRandomizerTest {

	@Test
	void test() {
		Object one = "one";
		Object two = "two";
		Object three = "three";

		DefaultItemRandomizer<Object> model = new DefaultItemRandomizer<>(Arrays.asList(
						ItemRandomizer.RandomItem.randomItem(one, 0),
						ItemRandomizer.RandomItem.randomItem(two, 0),
						ItemRandomizer.RandomItem.randomItem(three, 0)
		));
		assertEquals(3, model.items().size());

		model.weight(three).update(value -> value + 1);
		assertEquals(three, model.get().orElse(null));

		model.weight(three).update(value -> value - 1);

		model.weight(one).update(value -> value + 1);
		assertTrue(model.weight(one).is(1));
		model.weight(two).update(value -> value + 1);
		assertTrue(model.weight(two).is(1));
		model.weight(three).update(value -> value + 1);
		assertTrue(model.weight(three).is(1));

		model.weight(three).update(value -> value + 1);
		assertTrue(model.weight(three).is(2));
		model.weight(three).update(value -> value + 1);
		assertTrue(model.weight(three).is(3));
		model.weight(three).update(value -> value + 1);
		assertTrue(model.weight(three).is(4));

		model.weight(one).update(value -> value + 1);
		assertTrue(model.weight(one).is(2));

		model.weight(two).update(value -> value + 1);
		assertTrue(model.weight(two).is(2));

		model.weight(one).update(value -> value - 1);
		assertTrue(model.weight(one).is(1));
		model.weight(two).update(value -> value - 1);
		assertTrue(model.weight(two).is(1));

		model.weight(one).update(value -> value - 1);
		assertTrue(model.weight(one).is(0));
		model.weight(two).update(value -> value - 1);
		assertTrue(model.weight(two).is(0));

		model.enabled(one).set(false);

		model.enabled(one).set(true);

		try {
			model.weight(one).update(value -> value - 1);
			fail();
		}
		catch (IllegalStateException ignored) {/*ignored*/}
	}

	@Test
	void itemsAreChosenByTheirWeight() {
		ItemRandomizer<String> randomizer = ItemRandomizer.randomizer(Arrays.asList(
						ItemRandomizer.RandomItem.randomItem("zero", 0),
						ItemRandomizer.RandomItem.randomItem("one", 1),
						ItemRandomizer.RandomItem.randomItem("disabled", 5),
						ItemRandomizer.RandomItem.randomItem("another", 1),
						ItemRandomizer.RandomItem.randomItem("two", 2)));
		randomizer.enabled("disabled").set(false);

		int runs = 100_000;
		Map<String, Integer> counts = new HashMap<>();
		for (int i = 0; i < runs; i++) {
			counts.merge(randomizer.get().orElse("none"), 1, Integer::sum);
		}

		assertEquals(new HashSet<>(Arrays.asList("one", "another", "two")), counts.keySet());
		assertEquals(0.25, counts.get("one") / (double) runs, 0.02);
		assertEquals(0.25, counts.get("another") / (double) runs, 0.02);
		assertEquals(0.5, counts.get("two") / (double) runs, 0.02);
	}
}
