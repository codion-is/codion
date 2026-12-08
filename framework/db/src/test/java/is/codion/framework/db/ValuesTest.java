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
package is.codion.framework.db;

import is.codion.framework.db.EntityConnection.Values;
import is.codion.framework.db.TestDomain.Department;
import is.codion.framework.db.TestDomain.Employee;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.condition.Condition;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public final class ValuesTest {

	@Test
	void defaults() {
		Values<String> values = Values.of(Department.NAME).build();

		assertEquals(Department.NAME, values.column());
		assertEquals(Condition.all(Department.TYPE), values.where());
		assertEquals(Condition.all(Department.TYPE), values.having());
		assertTrue(values.distinct());
		assertFalse(values.nulls());
		assertFalse(values.orderBy().isPresent());
		assertFalse(values.limit().isPresent());
		assertFalse(values.offset().isPresent());
		assertFalse(values.timeout().isPresent());
	}

	@Test
	void options() {
		Condition where = Department.LOCATION.equalTo("New York");
		Values<String> values = Values.of(Department.NAME)
						.where(where)
						.distinct(false)
						.nulls(true)
						.orderBy(OrderBy.ascending(Department.LOCATION))
						.limit(10)
						.offset(5)
						.timeout(42)
						.build();

		assertEquals(where, values.where());
		assertFalse(values.distinct());
		assertTrue(values.nulls());
		assertEquals(OrderBy.ascending(Department.LOCATION), values.orderBy().orElse(null));
		assertEquals(10, values.limit().getAsInt());
		assertEquals(5, values.offset().getAsInt());
		assertEquals(42, values.timeout().getAsInt());
	}

	@Test
	void otherEntityType() {
		assertThrows(IllegalArgumentException.class, () -> Values.of(Department.NAME).where(Employee.ID.equalTo(1)));
		assertThrows(IllegalArgumentException.class, () -> Values.of(Department.NAME).having(Employee.ID.equalTo(1)));
	}

	@Test
	void distinctOrderedByAnotherColumn() {
		Values.Builder<String> builder = Values.of(Department.NAME)
						.orderBy(OrderBy.ascending(Department.LOCATION));
		assertThrows(IllegalStateException.class, builder::build);
		builder.distinct(false).build();
		Values.of(Department.NAME)
						.orderBy(OrderBy.descending(Department.NAME))
						.build();
	}

	@Test
	void negativeTimeout() {
		assertThrows(IllegalArgumentException.class, () -> Values.of(Department.NAME).timeout(-1));
	}
}
