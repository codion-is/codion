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
 * Copyright (c) 2019 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.json.db;

import is.codion.common.db.database.Database.Lock;
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.EntityConnection.Savepoint;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.EntityConnection.Update;
import is.codion.framework.db.EntityConnection.Values;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.json.TestDomain;
import is.codion.framework.json.TestDomain.Department;
import is.codion.framework.json.TestDomain.Employee;
import is.codion.framework.json.domain.EntityObjectMapper;

import com.fasterxml.jackson.core.JsonProcessingException;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

import static is.codion.framework.domain.entity.OrderBy.NullOrder.NULLS_FIRST;
import static is.codion.framework.domain.entity.OrderBy.NullOrder.NULLS_LAST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

public final class EntityConnectionSerializersTest {

	private final Entities entities = new TestDomain().entities();
	private final EntityObjectMapper mapper = EntityObjectMapper.builder()
					.entities(entities)
					.configure(EntityConnectionSerializers::configure)
					.build();

	@Test
	void select() throws JsonProcessingException {
		Select select = Select.where(Employee.EMPNO.equalTo(1))
						.having(Employee.COMMISSION.greaterThan(200d))
						.orderBy(OrderBy.builder()
										.ascending(Employee.EMPNO)
										.descending(NULLS_LAST, Employee.NAME)
										.ascending(NULLS_FIRST, Employee.JOB)
										.build())
						.limit(2)
						.offset(1)
						.forUpdate(Lock.WAIT)
						.timeout(42)
						.referenceDepth(2)
						.referenceDepth(Employee.DEPARTMENT_FK, 0)
						.attributes(Employee.COMMISSION, Employee.DEPARTMENT)
						.include(Employee.JOB)
						.exclude(Employee.SALARY)
						.build();

		String jsonString = mapper.writeValueAsString(select);
		Select readCondition = mapper.readValue(jsonString, Select.class);

		assertEquals(select.where(), readCondition.where());
		assertEquals(select.having(), readCondition.having());
		assertEquals(select.orderBy().orElse(null).columns(), readCondition.orderBy().get().columns());
		assertEquals(select.limit(), readCondition.limit());
		assertEquals(select.offset(), readCondition.offset());
		assertEquals(select.referenceDepth(), readCondition.referenceDepth());
		for (ForeignKey foreignKey : entities.definition(select.where().entityType()).foreignKeys().get()) {
			assertEquals(select.foreignKeyReferenceDepths().get(foreignKey), readCondition.foreignKeyReferenceDepths().get(foreignKey));
		}
		assertEquals(select.attributes(), readCondition.attributes());
		assertEquals(select.include(), readCondition.include());
		assertEquals(select.exclude(), readCondition.exclude());
		assertEquals(Lock.WAIT, readCondition.forUpdate().orElse(null));
		assertEquals(42, readCondition.timeout().orElseThrow());
		assertEquals(select, readCondition);

		select = Select.where(Employee.EMPNO.equalTo(1)).build();

		jsonString = mapper.writeValueAsString(select);
		readCondition = mapper.readValue(jsonString, Select.class);

		assertFalse(readCondition.orderBy().isPresent());
		assertFalse(readCondition.referenceDepth().isPresent());

		select = Select.where(Employee.EMPNO.equalTo(2)).build();
		jsonString = mapper.writeValueAsString(select);

		select = mapper.readValue(jsonString, Select.class);
	}

	@Test
	void selectUnlimitedReferenceDepth() throws JsonProcessingException {
		// -1 (unlimited) is a legal reference depth, so it must survive the round trip
		// instead of being mistaken for 'unspecified' and dropped
		Select select = Select.where(Employee.EMPNO.equalTo(1))
						.referenceDepth(-1)
						.referenceDepth(Employee.DEPARTMENT_FK, -1)
						.build();

		Select readCondition = mapper.readValue(mapper.writeValueAsString(select), Select.class);

		assertEquals(OptionalInt.of(-1), readCondition.referenceDepth());
		assertEquals(Integer.valueOf(-1), readCondition.foreignKeyReferenceDepths().get(Employee.DEPARTMENT_FK));
		assertEquals(select, readCondition);
	}

	@Test
	void update() throws JsonProcessingException {
		Update update = Update.where(Department.DEPTNO
										.between(1, 2))
						.set(Department.LOCATION, "loc")
						.set(Department.DEPTNO, 3)
						.build();

		String jsonString = mapper.writeValueAsString(update);
		Update readCondition = mapper.readValue(jsonString, Update.class);

		assertEquals(update.where(), readCondition.where());
		assertEquals(update.values(), readCondition.values());
	}

	@Test
	void count() throws JsonProcessingException {
		Count count = Count.where(Department.DEPTNO.between(1, 2))
						.having(Department.NAME.equalTo("TEST"))
						.build();

		String jsonString = mapper.writeValueAsString(count);
		Count readCount = mapper.readValue(jsonString, Count.class);

		assertEquals(count.where(), readCount.where());
		assertEquals(count.having(), readCount.having());
	}

	@Test
	void values() throws JsonProcessingException {
		Values<String> values = Values.of(Employee.NAME)
						.where(Employee.EMPNO.equalTo(1))
						.having(Employee.COMMISSION.greaterThan(200d))
						.distinct(false)
						.nulls(true)
						.orderBy(OrderBy.builder()
										.descending(NULLS_LAST, Employee.JOB)
										.ascending(Employee.NAME)
										.build())
						.limit(2)
						.offset(1)
						.timeout(42)
						.build();

		String jsonString = mapper.writeValueAsString(values);
		Values<?> readValues = mapper.readValue(jsonString, Values.class);

		assertEquals(values.column(), readValues.column());
		assertEquals(values.where(), readValues.where());
		assertEquals(values.having(), readValues.having());
		assertEquals(Optional.of(false), readValues.distinct());
		assertEquals(Optional.of(true), readValues.nulls());
		assertEquals(values.orderBy(), readValues.orderBy());
		assertEquals(values.limit(), readValues.limit());
		assertEquals(values.offset(), readValues.offset());
		assertEquals(values.timeout(), readValues.timeout());

		// the defaults, distinct and nulls not specified, so the method's
		values = Values.of(Employee.NAME).build();
		jsonString = mapper.writeValueAsString(values);
		assertFalse(jsonString.contains("distinct"));
		assertFalse(jsonString.contains("nulls"));
		readValues = mapper.readValue(jsonString, Values.class);
		assertFalse(readValues.distinct().isPresent());
		assertFalse(readValues.nulls().isPresent());
		assertFalse(readValues.orderBy().isPresent());
		assertFalse(readValues.limit().isPresent());
		assertFalse(readValues.offset().isPresent());
		assertFalse(readValues.timeout().isPresent());
	}

	@Test
	void savepoint() throws JsonProcessingException {
		Savepoint savepoint = Savepoint.savepoint(UUID.randomUUID());
		String jsonString = mapper.writeValueAsString(savepoint);
		assertEquals("{\"id\":\"" + savepoint.id() + "\"}", jsonString);
		assertEquals(savepoint, mapper.readValue(jsonString, Savepoint.class));
	}
}
