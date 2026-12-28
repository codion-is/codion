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
import is.codion.framework.db.local.test.TestDomain.Child;
import is.codion.framework.db.local.test.TestDomain.CompositeChild;
import is.codion.framework.db.local.test.TestDomain.Parent;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.util.concurrent.atomic.AtomicInteger;

import static is.codion.framework.db.local.test.TestDatabase.DATABASE;
import static is.codion.framework.domain.entity.condition.Condition.all;

/**
 * A connection for each test, and every table emptied after it, so that neither their order nor one failing matters
 */
abstract class AbstractDatabaseTest {

	protected static final Entities ENTITIES = TestDomain.INSTANCE.entities();

	private static final AtomicInteger PARENT_ID = new AtomicInteger();

	protected LocalEntityConnection connection;

	@BeforeEach
	final void connect() {
		connection = DATABASE.connection();
	}

	@AfterEach
	final void clear() {
		connection.close();
		try (LocalEntityConnection clear = DATABASE.connection()) {
			// referencing others, so before them
			clear.delete(all(Child.TYPE));
			clear.delete(all(CompositeChild.TYPE));
			for (EntityDefinition definition : ENTITIES.definitions()) {
				if (!definition.readOnly()) {
					clear.delete(all(definition.type()));
				}
			}
		}
	}

	/**
	 * @return a parent with a key of its own
	 */
	protected static Entity parent(String code) {
		return ENTITIES.entity(Parent.TYPE)
						.with(Parent.ID, PARENT_ID.incrementAndGet())
						.with(Parent.NAME, "name")
						.with(Parent.CODE, code)
						.build();
	}

	protected static Entity child(Integer parentId) {
		return ENTITIES.entity(Child.TYPE)
						.with(Child.PARENT_ID, parentId)
						.build();
	}
}
