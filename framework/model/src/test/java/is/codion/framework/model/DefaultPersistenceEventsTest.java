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
package is.codion.framework.model;

import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.model.test.TestDomain;
import is.codion.framework.model.test.TestDomain.Department;
import is.codion.framework.model.test.TestDomain.Employee;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static java.util.Arrays.asList;
import static java.util.Collections.*;
import static org.junit.jupiter.api.Assertions.*;

public final class DefaultPersistenceEventsTest {

	private static final Entities ENTITIES = new TestDomain().entities();

	private final PersistenceEvents events = new DefaultPersistenceEvents(Department.TYPE);
	private final List<String> notified = new ArrayList<>();

	DefaultPersistenceEventsTest() {
		events.inserted().addListener(() -> notified.add("inserted"));
		events.updated().addListener(() -> notified.add("updated"));
		events.deleted().addListener(() -> notified.add("deleted"));
		events.persisted().addConsumer(entities -> notified.add("persisted " + entities.size()));
	}

	@Test
	void accept() {
		Entity department = ENTITIES.entity(Department.TYPE)
						.with(Department.ID, 1)
						.build();
		events.inserted().accept(singletonList(department));
		events.updated().accept(singletonMap(department, department));
		events.deleted().accept(singletonList(department));
		assertEquals(asList("inserted", "persisted 1", "updated", "persisted 1", "deleted", "persisted 1"), notified);
	}

	@Test
	void acceptEmpty() {
		events.inserted().accept(emptyList());
		events.updated().accept(emptyMap());
		events.deleted().accept(emptyList());
		assertTrue(notified.isEmpty());
	}

	@Test
	void acceptInvalid() {
		assertThrows(NullPointerException.class, () -> events.inserted().accept(null));
		assertThrows(NullPointerException.class, () -> events.updated().accept(null));
		assertThrows(NullPointerException.class, () -> events.deleted().accept(null));
		Entity employee = ENTITIES.entity(Employee.TYPE)
						.with(Employee.ID, 1)
						.build();
		assertThrows(IllegalArgumentException.class, () -> events.inserted().accept(singletonList(employee)));
		assertThrows(IllegalArgumentException.class, () -> events.updated().accept(singletonMap(employee, employee)));
		assertThrows(IllegalArgumentException.class, () -> events.deleted().accept(singletonList(employee)));
		assertTrue(notified.isEmpty());
	}
}
