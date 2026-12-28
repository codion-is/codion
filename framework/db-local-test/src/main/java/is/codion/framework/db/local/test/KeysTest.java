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
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.local.test.TestDomain.AutomaticKey;
import is.codion.framework.db.local.test.TestDomain.CompositeKey;
import is.codion.framework.db.local.test.TestDomain.DefaultKey;
import is.codion.framework.db.local.test.TestDomain.DefaultValue;
import is.codion.framework.db.local.test.TestDomain.GeneratedKey;
import is.codion.framework.db.local.test.TestDomain.IdentityKey;
import is.codion.framework.db.local.test.TestDomain.QuotedKey;
import is.codion.framework.db.local.test.TestDomain.SequenceKey;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.attribute.Column;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;

import static is.codion.framework.db.local.test.Difference.*;
import static is.codion.framework.db.local.test.TestDatabase.DATABASE;
import static is.codion.framework.domain.entity.condition.Condition.all;
import static is.codion.framework.domain.entity.condition.Condition.key;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Keys generated in each of the ways there are, composite ones, and the values columns get by default
 */
public final class KeysTest extends AbstractDatabaseTest {

	@Test
	void identity() {
		generated(IdentityKey.ID, IdentityKey.NAME);
	}

	@Test
	void identityPreserved() {
		Entity entity = ENTITIES.entity(IdentityKey.TYPE)
						.with(IdentityKey.ID, 1_000_000)
						.with(IdentityKey.NAME, "preserved")
						.build();
		if (DATABASE.has(IDENTITY_GIVEN)) {
			assertEquals(1_000_000, connection.insert(entity).get(IdentityKey.ID));
			assertEquals("preserved", connection.select(entity.primaryKey()).get(IdentityKey.NAME));
		}
		else {
			assertThrows(DatabaseException.class, () -> connection.insert(entity));
		}
	}

	@Test
	void sequence() {
		if (DATABASE.has(SEQUENCES)) {
			generated(SequenceKey.ID, SequenceKey.NAME);
		}
		else {
			assertThrows(UnsupportedOperationException.class, () -> generated(SequenceKey.ID, SequenceKey.NAME));
		}
	}

	@Test
	void automatic() {
		if (DATABASE.has(AUTO_INCREMENT_QUERY)) {
			generated(AutomaticKey.ID, AutomaticKey.NAME);
		}
		else {
			assertThrows(UnsupportedOperationException.class, () -> generated(AutomaticKey.ID, AutomaticKey.NAME));
			assertEquals(0, connection.count(Count.all(AutomaticKey.TYPE)));
		}
	}

	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "oracle",
					disabledReason = "The key is read from the generated keys by its name, which the driver does not support")
	void defaultKey() {
		if (DATABASE.has(DEFAULT_KEY_RETURNED)) {
			generated(DefaultKey.ID, DefaultKey.NAME);
		}
		else {
			assertThrows(DatabaseException.class, () -> generated(DefaultKey.ID, DefaultKey.NAME));
			assertEquals(0, connection.count(Count.all(DefaultKey.TYPE)));
		}
	}

	/**
	 * An entity whose only value is generated
	 */
	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "hsqldb|derby|sqlite|postgresql|oracle|sqlserver|db2",
					disabledReason = "The insert is without columns, insert into t () values (), which few databases accept")
	void generatedOnly() {
		Entity entity = ENTITIES.entity(GeneratedKey.TYPE).build();
		assertNotNull(connection.insert(entity).get(GeneratedKey.ID));
		assertEquals(1, connection.count(Count.where(key(entity.primaryKey()))));
	}

	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "oracle|db2",
					disabledReason = "The generated key is asked for by its name without the quotes, which the driver does not add, ID")
	void quoted() {
		generated(QuotedKey.ID, QuotedKey.ORDER);
	}

	@Test
	void composite() {
		List<Entity> entities = new ArrayList<>();
		for (int i = 1; i <= 3; i++) {
			entities.add(compositeKey(i, "a"));
			entities.add(compositeKey(i, "b"));
		}
		connection.insert(entities);
		assertEquals("2a", connection.select(compositeKey(2, "a").primaryKey()).get(CompositeKey.NAME));

		List<Entity.Key> keys = List.of(compositeKey(1, "b").primaryKey(), compositeKey(3, "a").primaryKey());
		assertEquals(new HashSet<>(keys), new HashSet<>(Entity.primaryKeys(connection.select(keys))));
		connection.delete(keys);
		assertEquals(4, connection.count(Count.all(CompositeKey.TYPE)));
	}

	@Test
	void updated() {
		Entity entity = connection.insertSelect(compositeKey(1, "a"));
		entity.set(CompositeKey.FIRST_ID, 2);
		entity.set(CompositeKey.SECOND_ID, "b");
		entity = connection.updateSelect(entity);
		assertEquals("1a", connection.select(compositeKey(2, "b").primaryKey()).get(CompositeKey.NAME));
		assertEquals(1, connection.count(Count.all(CompositeKey.TYPE)));
	}

	/**
	 * A column with a default gets it where the entity holds no value for it, the entity selected having it
	 */
	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "derby|sqlserver",
					disabledReason = "The insert asks the driver for the value of a column which is no identity, Generator.defaulting(), which it refuses")
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "oracle",
					disabledReason = "The key, one of two generated values, is read by its name, which the driver does not support")
	void defaultValues() {
		Entity entity = connection.insertSelect(named(DefaultValue.NAME, "defaults"));
		assertEquals("NEW", entity.get(DefaultValue.STATUS));
		assertNotNull(entity.get(DefaultValue.CREATED));

		entity = connection.insertSelect(ENTITIES.entity(DefaultValue.TYPE)
						.with(DefaultValue.STATUS, null)
						.build());
		assertNull(entity.get(DefaultValue.STATUS));
	}

	/**
	 * Three at once, each getting a key of its own, the one of its row, and one more, selected
	 */
	private void generated(Column<?> key, Column<String> name) {
		List<Entity> entities = List.of(named(name, "one"), named(name, "two"), named(name, "three"));
		Collection<Entity.Key> keys = connection.insert(entities);
		assertEquals(3, new HashSet<>(keys).size());
		assertEquals(keys, Entity.primaryKeys(entities));
		for (Entity entity : entities) {
			assertNotNull(entity.get(key));
			assertEquals(entity.get(name), connection.select(entity.primaryKey()).get(name));
		}
		assertEquals("four", connection.insertSelect(named(name, "four")).get(name));
		assertEquals(4, connection.count(Count.where(all(name.entityType()))));
	}

	private static Entity named(Column<String> column, String name) {
		return ENTITIES.entity(column.entityType())
						.with(column, name)
						.build();
	}

	private static Entity compositeKey(int first, String second) {
		return ENTITIES.entity(CompositeKey.TYPE)
						.with(CompositeKey.FIRST_ID, first)
						.with(CompositeKey.SECOND_ID, second)
						.with(CompositeKey.NAME, first + second)
						.build();
	}
}
