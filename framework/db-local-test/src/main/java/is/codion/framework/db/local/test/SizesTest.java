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

import is.codion.common.db.database.Database;
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.local.test.TestDomain.Child;
import is.codion.framework.db.local.test.TestDomain.CompositeKey;
import is.codion.framework.db.local.test.TestDomain.Parent;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;

import static is.codion.framework.db.local.test.TestDatabase.DATABASE;
import static is.codion.framework.domain.entity.Entity.primaryKeys;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * More keys and values than a statement takes, or than is used in one
 */
public final class SizesTest extends AbstractDatabaseTest {

	private static final Database INSTANCE = DATABASE.database();

	/**
	 * Of keys there are, and more there are not
	 */
	@Test
	void keys() {
		List<Entity> parents = parents(3);
		connection.insert(parents);
		List<Entity.Key> keys = new ArrayList<>(primaryKeys(parents));
		IntStream.rangeClosed(1, INSTANCE.maximumParameters() == Integer.MAX_VALUE ? 100_000 : INSTANCE.maximumParameters())
						.mapToObj(id -> ENTITIES.primaryKey(Parent.TYPE, -id))
						.forEach(keys::add);
		assertEquals(3, connection.select(keys).size());
	}

	@Test
	void compositeKeys() {
		int count = Math.min(INSTANCE.maximumParameters() / 2, INSTANCE.maximumCompositeKeys());
		List<Entity.Key> keys = new ArrayList<>();
		for (int first = 1; first <= Math.min(count, 2_000) + 1; first++) {
			Entity entity = ENTITIES.entity(CompositeKey.TYPE)
							.with(CompositeKey.FIRST_ID, first)
							.with(CompositeKey.SECOND_ID, "a")
							.build();
			if (first <= 3) {
				connection.insert(entity);
			}
			keys.add(entity.primaryKey());
		}
		assertEquals(3, connection.select(keys).size());
	}

	/**
	 * Selected, updated, referenced and deleted, each by the keys of all
	 */
	@Test
	void rows() {
		// Few enough to insert them one by one
		int count = Math.min(INSTANCE.maximumParameters(), 5_000) + 1;
		List<Entity> parents = parents(count);
		connection.insert(parents);
		Collection<Entity> selected = connection.select(primaryKeys(parents));
		assertEquals(count, selected.size());
		selected.forEach(parent -> parent.set(Parent.NAME, "updated"));
		assertTrue(connection.updateSelect(selected).stream()
						.allMatch(parent -> parent.get(Parent.NAME).equals("updated")));

		connection.insert(parents.stream()
						.map(parent -> child(parent.get(Parent.ID)))
						.toList());
		List<Entity> children = connection.select(Child.ID.isNotNull());
		assertEquals(count, children.stream()
						.map(child -> child.entity(Child.PARENT_FK).get(Parent.CODE))
						.filter(Objects::nonNull)
						.distinct()
						.count());
		Map<EntityType, Collection<Entity>> dependencies = connection.dependencies(selected);
		assertEquals(count, dependencies.get(Child.TYPE).size());

		connection.delete(primaryKeys(children));
		connection.delete(primaryKeys(parents));
		assertEquals(0, connection.count(Count.all(Parent.TYPE)));
	}

	/**
	 * In a condition, which is not divided between statements, more than Oracle takes in one list
	 */
	@Test
	void values() {
		connection.insert(parents(3));
		List<String> codes = IntStream.rangeClosed(1, 1_500)
						.mapToObj(String::valueOf)
						.toList();
		assertEquals(3, connection.select(Parent.CODE.in(codes)).size());
		assertEquals(0, connection.count(Count.where(Parent.CODE.notIn(codes))));
		assertEquals(3, connection.select(Parent.CODE.inIgnoreCase(codes)).size());
	}

	/**
	 * With codes counting from one
	 */
	private static List<Entity> parents(int count) {
		return IntStream.rangeClosed(1, count)
						.mapToObj(code -> parent(String.valueOf(code)))
						.toList();
	}
}
