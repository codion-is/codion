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
 * Copyright (c) 2016 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.model;

import is.codion.common.model.condition.ConditionModel;
import is.codion.common.model.condition.ConditionModel.Wildcard;
import is.codion.common.utilities.Conjunction;
import is.codion.common.utilities.Operator;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.model.test.TestDomain;
import is.codion.framework.model.test.TestDomain.CharacterTest;
import is.codion.framework.model.test.TestDomain.DateTimeTest;
import is.codion.framework.model.test.TestDomain.Department;
import is.codion.framework.model.test.TestDomain.Detail;
import is.codion.framework.model.test.TestDomain.Employee;
import is.codion.framework.model.test.TestDomain.OffsetDateTimeTest;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TimeZone;

import static java.util.Arrays.asList;
import static java.util.Collections.*;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.*;

public class DefaultEntityConditionsTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final EntityConnection CONNECTION = LocalEntityConnection.builder()
					.domain(new TestDomain())
					.user(UNIT_TEST_USER)
					.build();

	private final EntityConditions conditionModel = EntityConditions.builder()
					.entityType(Employee.TYPE)
					.connection(CONNECTION)
					.build();

	@Test
	void test() {
		assertEquals(Employee.TYPE, conditionModel.entityType());
		assertEquals(11, conditionModel.get().size());

		assertFalse(conditionModel.get(Employee.DEPARTMENT_FK).enabled().is());

		// the default required predicate, any condition enabled
		assertFalse(conditionModel.required().predicate().getOrThrow().test(conditionModel));
		conditionModel.get(Employee.DEPARTMENT_FK).enabled().set(true);
		assertTrue(conditionModel.required().predicate().getOrThrow().test(conditionModel));
	}

	@Test
	void noSearchColumnsDefined() {
		EntityConditions conditions = EntityConditions.builder()
						.entityType(Detail.TYPE)
						.connection(CONNECTION)
						.build();
		//no search columns defined for master entity
		ForeignKeyConditionModel masterModel = conditions.get(Detail.MASTER_FK);
		assertThrows(IllegalStateException.class, () ->
						masterModel.models().equal().searchModel().search().perform());
	}

	@Test
	void conditionModel() {
		assertNotNull(conditionModel.get(Employee.COMMISSION));
		//the attribute condition models, by their attributes
		assertEquals(Employee.COMMISSION, conditionModel.get(Employee.COMMISSION).attribute());
		assertEquals(Employee.DEPARTMENT_FK, conditionModel.get(Employee.DEPARTMENT_FK).attribute());
	}

	@Test
	void conditionModelNonExisting() {
		assertThrows(IllegalArgumentException.class, () -> conditionModel.get(Department.ID));
	}

	@Test
	void exclude() {
		EntityConditions conditions = EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.exclude(Employee.COMMISSION, Employee.MGR_FK)
						.build();
		assertEquals(9, conditions.get().size());
		assertThrows(IllegalArgumentException.class, () -> conditions.get(Employee.COMMISSION));
		assertThrows(IllegalArgumentException.class, () -> conditions.get(Employee.MGR_FK));
		assertNotNull(conditions.get(Employee.SALARY));
		//the last call wins
		EntityConditions replaced = EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.exclude(Employee.COMMISSION)
						.exclude(Employee.MGR_FK)
						.build();
		assertNotNull(replaced.get(Employee.COMMISSION));
		assertThrows(IllegalArgumentException.class, () -> replaced.get(Employee.MGR_FK));
	}

	@Test
	void configure() {
		EntityConditions conditions = EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.condition(Employee.SALARY, condition -> condition
										.operators(asList(Operator.GREATER_THAN, Operator.LESS_THAN, Operator.BETWEEN)))
						.condition(Employee.COMMISSION, condition -> condition
										.operators(asList(Operator.EQUAL, Operator.NOT_EQUAL))
										.operator(Operator.NOT_EQUAL))
						.build();
		ConditionModel<Double> salary = conditions.get(Employee.SALARY);
		assertEquals(asList(Operator.GREATER_THAN, Operator.LESS_THAN, Operator.BETWEEN), salary.operators());
		// the first of the operators when no operator is specified
		assertEquals(Operator.GREATER_THAN, salary.operator().get());
		assertEquals(Operator.NOT_EQUAL, conditions.get(Employee.COMMISSION).operator().get());
		salary.operator().set(Operator.BETWEEN);
		salary.clear();
		assertEquals(Operator.GREATER_THAN, salary.operator().get());
		// the column defaults still applied
		assertEquals(CONNECTION.entities().definition(Employee.TYPE).columns().definition(Employee.SALARY).caption(),
						salary.caption().orElseThrow());
		assertTrue(conditions.get(Employee.NAME).operators().contains(Operator.EQUAL));

		assertThrows(IllegalArgumentException.class, () -> EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.condition(Employee.SALARY, condition -> condition
										.operators(asList(Operator.GREATER_THAN, Operator.LESS_THAN))
										.operator(Operator.EQUAL))
						.build());
	}

	@Test
	void excludeAndConfigureValidated() {
		// not part of the entity
		assertThrows(IllegalArgumentException.class, () -> EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.exclude(Department.NAME)
						.build());
		assertThrows(IllegalArgumentException.class, () -> EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.condition(Department.NAME, condition -> {})
						.build());
		// neither a column nor a foreign key
		assertThrows(IllegalArgumentException.class, () -> EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.exclude(Employee.DEPARTMENT_LOCATION)
						.build());
		// both excluded and configured
		assertThrows(IllegalArgumentException.class, () -> EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.exclude(Employee.SALARY)
						.condition(Employee.SALARY, condition -> {})
						.build());
		assertThrows(IllegalArgumentException.class, () -> EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.condition(Employee.DEPARTMENT_FK, condition -> {})
						.exclude(Employee.DEPARTMENT_FK)
						.build());
	}

	@Test
	void setEqualOperand() {
		Entity sales = CONNECTION.selectSingle(Department.NAME.equalTo("SALES"));
		assertFalse(conditionModel.get(Employee.DEPARTMENT_FK).enabled().is());
		boolean searchStateChanged = conditionModel.get(Employee.DEPARTMENT_FK).set().equalTo(sales);
		assertTrue(searchStateChanged);
		assertTrue(conditionModel.get(Employee.DEPARTMENT_FK).enabled().is());
		ForeignKeyConditionModel deptModel =
						conditionModel.get(Employee.DEPARTMENT_FK);
		assertSame(deptModel.operands().equal().get(), sales);
		searchStateChanged = conditionModel.get(Employee.DEPARTMENT_FK).set().equalTo(null);
		assertTrue(searchStateChanged);
		assertFalse(conditionModel.get(Employee.DEPARTMENT_FK).enabled().is());
	}

	@Test
	void setInOperands() {
		Entity sales = CONNECTION.selectSingle(Department.NAME.equalTo("SALES"));
		Entity accounting = CONNECTION.selectSingle(Department.NAME.equalTo("ACCOUNTING"));
		assertFalse(conditionModel.get(Employee.DEPARTMENT_FK).enabled().is());
		boolean searchStateChanged = conditionModel.get(Employee.DEPARTMENT_FK).set().in(sales, accounting);
		assertTrue(searchStateChanged);
		assertTrue(conditionModel.get(Employee.DEPARTMENT_FK).enabled().is());
		ForeignKeyConditionModel deptModel = conditionModel.get(Employee.DEPARTMENT_FK);
		assertTrue(deptModel.operands().in().get().contains(sales));
		assertTrue(deptModel.operands().in().get().contains(accounting));
		searchStateChanged = conditionModel.get(Employee.DEPARTMENT_FK).set().in(emptyList());
		assertTrue(searchStateChanged);
		assertFalse(conditionModel.get(Employee.DEPARTMENT_FK).enabled().is());
		conditionModel.get(Employee.DEPARTMENT_FK).enabled().set(true);
		assertEquals(Employee.DEPARTMENT_FK.isNull(), conditionModel.where());
		conditionModel.get(Employee.DEPARTMENT_FK).operator().set(Operator.NOT_IN);
		conditionModel.get(Employee.DEPARTMENT_FK).enabled().set(true);
		assertEquals(Employee.DEPARTMENT_FK.isNotNull(), conditionModel.where());
	}

	@Test
	void negationIncludesNull() {
		// 16 employees, 6 without a commission, 1 without a manager, the department is not nullable
		List<Entity> employees = CONNECTION.select(Condition.all(Employee.TYPE));
		Entity sales = CONNECTION.selectSingle(Department.NAME.equalTo("SALES"));
		Entity king = CONNECTION.selectSingle(Employee.NAME.equalTo("KING"));
		Entity blake = CONNECTION.selectSingle(Employee.NAME.equalTo("BLAKE"));

		EntityConditions conditions = EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build();
		ConditionModel<Double> commission = conditions.get(Employee.COMMISSION);
		commission.set().notEqualTo(0d);
		assertEquals(Condition.or(Employee.COMMISSION.notEqualTo(0d), Employee.COMMISSION.isNull()), conditions.where());
		assertQueryAndFilterAgree(15, conditions, commission, employees, Employee.COMMISSION);
		commission.set().notIn(0d, 300d);
		assertEquals(Condition.or(Employee.COMMISSION.notIn(0d, 300d), Employee.COMMISSION.isNull()), conditions.where());
		assertQueryAndFilterAgree(14, conditions, commission, employees, Employee.COMMISSION);
		commission.set().notBetween(300d, 1500d);
		assertEquals(Condition.or(Employee.COMMISSION.notBetween(300d, 1500d), Employee.COMMISSION.isNull()), conditions.where());
		assertQueryAndFilterAgree(7, conditions, commission, employees, Employee.COMMISSION);
		commission.set().notBetweenExclusive(300d, 1500d);
		assertEquals(Condition.or(Employee.COMMISSION.notBetweenExclusive(300d, 1500d), Employee.COMMISSION.isNull()), conditions.where());
		assertQueryAndFilterAgree(11, conditions, commission, employees, Employee.COMMISSION);
		// without an operand the negation is 'not null', which must not include null
		commission.set().notEqualTo(null);
		commission.enabled().set(true);
		assertEquals(Employee.COMMISSION.isNotNull(), conditions.where());
		assertQueryAndFilterAgree(10, conditions, commission, employees, Employee.COMMISSION);
		// without operands, as without an operand, null
		commission.set().notIn(emptyList());
		commission.enabled().set(true);
		assertEquals(Employee.COMMISSION.isNotNull(), conditions.where());
		assertQueryAndFilterAgree(10, conditions, commission, employees, Employee.COMMISSION);
		commission.set().in(emptyList());
		commission.enabled().set(true);
		assertEquals(Employee.COMMISSION.isNull(), conditions.where());
		assertQueryAndFilterAgree(6, conditions, commission, employees, Employee.COMMISSION);
		commission.set().isNotNull();
		assertEquals(Employee.COMMISSION.isNotNull(), conditions.where());
		assertQueryAndFilterAgree(10, conditions, commission, employees, Employee.COMMISSION);
		// the positive operators are unaffected
		commission.set().in(0d, 300d);
		assertEquals(Employee.COMMISSION.in(0d, 300d), conditions.where());
		assertQueryAndFilterAgree(2, conditions, commission, employees, Employee.COMMISSION);
		commission.clear();

		ForeignKeyConditionModel manager = conditions.get(Employee.MGR_FK);
		manager.set().notEqualTo(king);
		assertEquals(Condition.or(Employee.MGR_FK.notEqualTo(king), Employee.MGR_FK.isNull()), conditions.where());
		assertQueryAndFilterAgree(13, conditions, manager, employees, Employee.MGR_FK);
		manager.set().notIn(king, blake);
		assertEquals(Condition.or(Employee.MGR_FK.notIn(king, blake), Employee.MGR_FK.isNull()), conditions.where());
		assertQueryAndFilterAgree(8, conditions, manager, employees, Employee.MGR_FK);
		manager.set().in(emptyList());
		manager.enabled().set(true);
		assertEquals(Employee.MGR_FK.isNull(), conditions.where());
		assertQueryAndFilterAgree(1, conditions, manager, employees, Employee.MGR_FK);
		manager.set().notIn(emptyList());
		manager.enabled().set(true);
		assertEquals(Employee.MGR_FK.isNotNull(), conditions.where());
		assertQueryAndFilterAgree(15, conditions, manager, employees, Employee.MGR_FK);
		manager.clear();

		// not nullable, nothing to include
		ForeignKeyConditionModel department = conditions.get(Employee.DEPARTMENT_FK);
		department.set().notEqualTo(sales);
		assertEquals(Employee.DEPARTMENT_FK.notEqualTo(sales), conditions.where());
		assertQueryAndFilterAgree(12, conditions, department, employees, Employee.DEPARTMENT_FK);
		department.clear();
		ConditionModel<String> name = conditions.get(Employee.NAME);
		name.set().notEqualTo("KING");
		assertFalse(conditions.where().string(CONNECTION.entities().definition(Employee.TYPE)).contains("IS NULL"));
		assertQueryAndFilterAgree(15, conditions, name, employees, Employee.NAME);

		// disabled per condition, the query follows SQL and no longer agrees with the filter
		conditions = EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.condition(Employee.COMMISSION, condition -> condition.negationIncludesNull(false))
						.condition(Employee.MGR_FK, condition -> condition.negationIncludesNull(false))
						.build();
		commission = conditions.get(Employee.COMMISSION);
		commission.set().notEqualTo(0d);
		assertEquals(Employee.COMMISSION.notEqualTo(0d), conditions.where());
		assertEquals(9, CONNECTION.count(Count.where(conditions.where())));
		commission.set().notIn(0d, 300d);
		assertEquals(Employee.COMMISSION.notIn(0d, 300d), conditions.where());
		assertEquals(8, CONNECTION.count(Count.where(conditions.where())));
		commission.set().notBetween(300d, 1500d);
		assertEquals(Employee.COMMISSION.notBetween(300d, 1500d), conditions.where());
		assertEquals(1, CONNECTION.count(Count.where(conditions.where())));
		commission.clear();
		manager = conditions.get(Employee.MGR_FK);
		manager.set().notEqualTo(king);
		assertEquals(Employee.MGR_FK.notEqualTo(king), conditions.where());
		assertEquals(12, CONNECTION.count(Count.where(conditions.where())));
		manager.clear();
		// the other conditions unaffected
		ConditionModel<Integer> managerId = conditions.get(Employee.MGR);
		managerId.set().notEqualTo(king.get(Employee.ID));
		assertEquals(Condition.or(Employee.MGR.notEqualTo(king.get(Employee.ID)), Employee.MGR.isNull()), conditions.where());
		assertQueryAndFilterAgree(13, conditions, managerId, employees, Employee.MGR);
	}

	@Test
	void negationIncludesNullDefault() {
		EntityConditions.NEGATION_INCLUDES_NULL.set(false);
		try {
			Entity king = CONNECTION.selectSingle(Employee.NAME.equalTo("KING"));
			EntityConditions conditions = EntityConditions.builder()
							.entityType(Employee.TYPE)
							.connection(CONNECTION)
							.condition(Employee.MGR_FK, condition -> condition.negationIncludesNull(true))
							.build();
			ConditionModel<Double> commission = conditions.get(Employee.COMMISSION);
			commission.set().notEqualTo(0d);
			assertEquals(Employee.COMMISSION.notEqualTo(0d), conditions.where());
			commission.clear();
			ForeignKeyConditionModel manager = conditions.get(Employee.MGR_FK);
			manager.set().notEqualTo(king);
			assertEquals(Condition.or(Employee.MGR_FK.notEqualTo(king), Employee.MGR_FK.isNull()), conditions.where());
		}
		finally {
			EntityConditions.NEGATION_INCLUDES_NULL.set(true);
		}
	}

	private static <T> void assertQueryAndFilterAgree(int expected, EntityConditions model, ConditionModel<T> condition,
																										List<Entity> entities, Attribute<T> attribute) {
		assertEquals(expected, CONNECTION.count(Count.where(model.where())));
		assertEquals(expected, entities.stream()
						.filter(entity -> condition.accepts(entity.get(attribute)))
						.count());
	}

	@Test
	void conditions() {
		ConditionModel<Double> condition = conditionModel.get(Employee.COMMISSION);
		condition.set().between(0d, null);
		condition.enabled().set(true);
		assertEquals(Employee.COMMISSION.greaterThanOrEqualTo(0d), conditionModel.where());
		condition.set().between(null, 0d);
		condition.enabled().set(true);
		assertEquals(Employee.COMMISSION.lessThanOrEqualTo(0d), conditionModel.where());
		condition.set().betweenExclusive(0d, null);
		condition.enabled().set(true);
		assertEquals(Employee.COMMISSION.greaterThan(0d), conditionModel.where());
		condition.set().betweenExclusive(null, 0d);
		condition.enabled().set(true);
		assertEquals(Employee.COMMISSION.lessThan(0d), conditionModel.where());

		// the complements of the above, null included, the column being nullable
		condition.set().notBetween(0d, null);
		condition.enabled().set(true);
		assertEquals(Condition.or(Employee.COMMISSION.lessThan(0d), Employee.COMMISSION.isNull()), conditionModel.where());
		condition.set().notBetween(null, 0d);
		condition.enabled().set(true);
		assertEquals(Condition.or(Employee.COMMISSION.greaterThan(0d), Employee.COMMISSION.isNull()), conditionModel.where());
		condition.set().notBetweenExclusive(0d, null);
		condition.enabled().set(true);
		assertEquals(Condition.or(Employee.COMMISSION.lessThanOrEqualTo(0d), Employee.COMMISSION.isNull()), conditionModel.where());
		condition.set().notBetweenExclusive(null, 0d);
		condition.enabled().set(true);
		assertEquals(Condition.or(Employee.COMMISSION.greaterThanOrEqualTo(0d), Employee.COMMISSION.isNull()), conditionModel.where());
	}

	@Test
	void betweenComplements() {
		// 16 employees, 6 without a commission, the rest 0, 300, 500, 1200 (x3), 1400 and 1500 (x3),
		// each employee matched by exactly one of each pair, the ones without a commission by the negation
		List<Entity> employees = CONNECTION.select(Condition.all(Employee.TYPE));
		ConditionModel<Double> commission = conditionModel.get(Employee.COMMISSION);

		commission.set().between(300d, 1500d);
		assertQueryAndFilterAgree(9, conditionModel, commission, employees, Employee.COMMISSION);
		commission.set().notBetween(300d, 1500d);
		assertQueryAndFilterAgree(7, conditionModel, commission, employees, Employee.COMMISSION);
		commission.set().betweenExclusive(300d, 1500d);
		assertQueryAndFilterAgree(5, conditionModel, commission, employees, Employee.COMMISSION);
		commission.set().notBetweenExclusive(300d, 1500d);
		assertQueryAndFilterAgree(11, conditionModel, commission, employees, Employee.COMMISSION);

		// a missing bound, the value at the remaining bound matched by exactly one of each pair,
		// enabled explicitly, a missing bound not auto enabling the condition
		commission.set().between(1200d, null);
		commission.enabled().set(true);
		assertQueryAndFilterAgree(7, conditionModel, commission, employees, Employee.COMMISSION);
		commission.set().notBetween(1200d, null);
		commission.enabled().set(true);
		assertQueryAndFilterAgree(9, conditionModel, commission, employees, Employee.COMMISSION);
		commission.set().between(null, 1200d);
		commission.enabled().set(true);
		assertQueryAndFilterAgree(6, conditionModel, commission, employees, Employee.COMMISSION);
		commission.set().notBetween(null, 1200d);
		commission.enabled().set(true);
		assertQueryAndFilterAgree(10, conditionModel, commission, employees, Employee.COMMISSION);
		commission.set().betweenExclusive(1200d, null);
		commission.enabled().set(true);
		assertQueryAndFilterAgree(4, conditionModel, commission, employees, Employee.COMMISSION);
		commission.set().notBetweenExclusive(1200d, null);
		commission.enabled().set(true);
		assertQueryAndFilterAgree(12, conditionModel, commission, employees, Employee.COMMISSION);
		commission.set().betweenExclusive(null, 1200d);
		commission.enabled().set(true);
		assertQueryAndFilterAgree(3, conditionModel, commission, employees, Employee.COMMISSION);
		commission.set().notBetweenExclusive(null, 1200d);
		commission.enabled().set(true);
		assertQueryAndFilterAgree(13, conditionModel, commission, employees, Employee.COMMISSION);
	}

	@Test
	void clearConditions() {
		Entity sales = CONNECTION.selectSingle(Department.NAME.equalTo("SALES"));
		Entity accounting = CONNECTION.selectSingle(Department.NAME.equalTo("ACCOUNTING"));
		assertFalse(conditionModel.get(Employee.DEPARTMENT_FK).enabled().is());
		conditionModel.get(Employee.DEPARTMENT_FK).set().in(sales, accounting);
		assertTrue(conditionModel.get(Employee.DEPARTMENT_FK).enabled().is());
		conditionModel.clear();
		assertFalse(conditionModel.get(Employee.DEPARTMENT_FK).enabled().is());
	}

	@Test
	void dateTimeEqualTo() {
		EntityConditions condition = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();
		EntityDefinition entityDefinition = CONNECTION.entities().definition(DateTimeTest.TYPE);

		ConditionModel<LocalTime> timeConditionModel = condition.get(DateTimeTest.TIME_HH_MM);
		timeConditionModel.set().equalTo(LocalTime.of(11, 00));
		Condition where = condition.where();
		assertEquals("(time_hh_mm >= ? AND time_hh_mm < ?)", where.string(entityDefinition));
		assertEquals(2, where.values().size());
		assertEquals(LocalTime.of(11, 00), where.values().get(0));
		assertEquals(LocalTime.of(11, 01), where.values().get(1));

		condition = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();

		timeConditionModel = condition.get(DateTimeTest.TIME_HH_MM_SS);
		timeConditionModel.set().equalTo(LocalTime.of(11, 00, 2));
		where = condition.where();
		assertEquals("(time_hh_mm_ss >= ? AND time_hh_mm_ss < ?)", where.string(entityDefinition));
		assertEquals(2, where.values().size());
		assertEquals(LocalTime.of(11, 00, 2), where.values().get(0));
		assertEquals(LocalTime.of(11, 00, 3), where.values().get(1));

		condition = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();

		timeConditionModel = condition.get(DateTimeTest.TIME_HH_MM_SS_SSS);
		timeConditionModel.set().equalTo(LocalTime.of(11, 00, 3, 999_000_000));
		where = condition.where();
		assertEquals("time_hh_mm_ss_sss = ?", where.string(entityDefinition));
		assertEquals(1, where.values().size());
		assertEquals(LocalTime.of(11, 00, 3, 999_000_000), where.values().get(0));

		condition = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();

		ConditionModel<LocalDateTime> dateTimeConditionModel = condition.get(DateTimeTest.DATE_TIME_HH_MM);
		dateTimeConditionModel.set().equalTo(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 45));
		where = condition.where();
		assertEquals("(date_time_hh_mm >= ? AND date_time_hh_mm < ?)", where.string(entityDefinition));
		assertEquals(2, where.values().size());
		assertEquals(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 45), where.values().get(0));
		assertEquals(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 46), where.values().get(1));

		condition = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();

		dateTimeConditionModel = condition.get(DateTimeTest.DATE_TIME_HH_MM_SS);
		dateTimeConditionModel.set().equalTo(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 45, 15));
		where = condition.where();
		assertEquals("(date_time_hh_mm_ss >= ? AND date_time_hh_mm_ss < ?)", where.string(entityDefinition));
		assertEquals(2, where.values().size());
		assertEquals(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 45, 15), where.values().get(0));
		assertEquals(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 45, 16), where.values().get(1));

		condition = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();

		dateTimeConditionModel = condition.get(DateTimeTest.DATE_TIME_HH_MM_SS_SSS);
		dateTimeConditionModel.set().equalTo(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 45, 15, 999_000_000));
		where = condition.where();
		assertEquals("date_time_hh_mm_ss_sss = ?", where.string(entityDefinition));
		assertEquals(1, where.values().size());
		assertEquals(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 45, 15, 999_000_000), where.values().get(0));
	}

	@Test
	void dateTimeNotEqualTo() {
		EntityConditions condition = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();
		EntityDefinition entityDefinition = CONNECTION.entities().definition(DateTimeTest.TYPE);

		ConditionModel<LocalTime> timeConditionModel = condition.get(DateTimeTest.TIME_HH_MM);
		timeConditionModel.set().notEqualTo(LocalTime.of(11, 00));
		Condition where = condition.where();
		assertEquals("((time_hh_mm < ? OR time_hh_mm >= ?) OR time_hh_mm IS NULL)", where.string(entityDefinition));
		assertEquals(2, where.values().size());
		assertEquals(LocalTime.of(11, 00), where.values().get(0));
		assertEquals(LocalTime.of(11, 01), where.values().get(1));

		condition = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();

		timeConditionModel = condition.get(DateTimeTest.TIME_HH_MM_SS);
		timeConditionModel.set().notEqualTo(LocalTime.of(11, 00, 2));
		where = condition.where();
		assertEquals("((time_hh_mm_ss < ? OR time_hh_mm_ss >= ?) OR time_hh_mm_ss IS NULL)", where.string(entityDefinition));
		assertEquals(2, where.values().size());
		assertEquals(LocalTime.of(11, 00, 2), where.values().get(0));
		assertEquals(LocalTime.of(11, 00, 3), where.values().get(1));

		condition = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();

		timeConditionModel = condition.get(DateTimeTest.TIME_HH_MM_SS_SSS);
		timeConditionModel.set().notEqualTo(LocalTime.of(11, 00, 3, 999_000_000));
		where = condition.where();
		assertEquals("(time_hh_mm_ss_sss <> ? OR time_hh_mm_ss_sss IS NULL)", where.string(entityDefinition));
		assertEquals(1, where.values().size());
		assertEquals(LocalTime.of(11, 00, 3, 999_000_000), where.values().get(0));

		condition = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();

		ConditionModel<LocalDateTime> dateTimeConditionModel = condition.get(DateTimeTest.DATE_TIME_HH_MM);
		dateTimeConditionModel.set().notEqualTo(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 45));
		where = condition.where();
		assertEquals("((date_time_hh_mm < ? OR date_time_hh_mm >= ?) OR date_time_hh_mm IS NULL)", where.string(entityDefinition));
		assertEquals(2, where.values().size());
		assertEquals(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 45), where.values().get(0));
		assertEquals(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 46), where.values().get(1));

		condition = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();

		dateTimeConditionModel = condition.get(DateTimeTest.DATE_TIME_HH_MM_SS);
		dateTimeConditionModel.set().notEqualTo(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 45, 15));
		where = condition.where();
		assertEquals("((date_time_hh_mm_ss < ? OR date_time_hh_mm_ss >= ?) OR date_time_hh_mm_ss IS NULL)", where.string(entityDefinition));
		assertEquals(2, where.values().size());
		assertEquals(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 45, 15), where.values().get(0));
		assertEquals(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 45, 16), where.values().get(1));

		condition = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();

		dateTimeConditionModel = condition.get(DateTimeTest.DATE_TIME_HH_MM_SS_SSS);
		dateTimeConditionModel.set().notEqualTo(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 45, 15, 999_000_000));
		where = condition.where();
		assertEquals("(date_time_hh_mm_ss_sss <> ? OR date_time_hh_mm_ss_sss IS NULL)", where.string(entityDefinition));
		assertEquals(1, where.values().size());
		assertEquals(LocalDateTime.of(1975, Month.OCTOBER, 3, 10, 45, 15, 999_000_000), where.values().get(0));
	}

	@Test
	void temporalEqualWrappingAroundMidnight() {
		EntityConditions condition = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();
		EntityDefinition entityDefinition = CONNECTION.entities().definition(DateTimeTest.TYPE);

		//the last second of the day, a period without an end, 00:00:00 not being after it
		ConditionModel<LocalTime> timeConditionModel = condition.get(DateTimeTest.TIME_HH_MM_SS);
		timeConditionModel.set().equalTo(LocalTime.of(23, 59, 59));
		Condition where = condition.where();
		assertEquals("time_hh_mm_ss >= ?", where.string(entityDefinition));
		assertEquals(1, where.values().size());
		assertEquals(LocalTime.of(23, 59, 59), where.values().get(0));
		// 23:59:59.900
		assertEquals(1, CONNECTION.count(Count.where(where)));

		//the last minute of the day likewise
		condition = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();
		timeConditionModel = condition.get(DateTimeTest.TIME_HH_MM);
		timeConditionModel.set().equalTo(LocalTime.of(23, 59));
		where = condition.where();
		assertEquals("time_hh_mm >= ?", where.string(entityDefinition));
		// 23:59:30 and 23:59:59.900
		assertEquals(2, CONNECTION.count(Count.where(where)));
		timeConditionModel.set().notEqualTo(LocalTime.of(23, 59));
		// the complement, the row without a time included
		assertEquals(6, CONNECTION.count(Count.where(condition.where())));
	}

	@Test
	void temporalConditionsAsDisplayed() {
		// 10:15:00, 10:15:30, 10:15:30.500, 10:16:00, 23:59:30, 23:59:59.900, 00:00:00 the next day, and a row without
		List<Entity> rows = CONNECTION.select(Condition.all(DateTimeTest.TYPE));
		assertEquals(8, rows.size());

		// a pattern to the minute, the values to the millisecond: compared as displayed
		EntityConditions conditions = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();
		ConditionModel<LocalDateTime> minutes = conditions.get(DateTimeTest.DATE_TIME_HH_MM);
		LocalDate date = LocalDate.of(2026, 1, 1);
		minutes.set().lessThanOrEqualTo(date.atTime(10, 15));
		assertEquals(3, CONNECTION.count(Count.where(conditions.where())));
		minutes.set().greaterThan(date.atTime(10, 15));
		assertEquals(4, CONNECTION.count(Count.where(conditions.where())));
		minutes.set().between(date.atTime(10, 15), date.atTime(10, 15));
		assertEquals(3, CONNECTION.count(Count.where(conditions.where())));
		minutes.set().in(date.atTime(10, 15), date.atTime(23, 59));
		assertEquals(5, CONNECTION.count(Count.where(conditions.where())));
		minutes.set().notIn(date.atTime(10, 15), date.atTime(23, 59));
		assertEquals(3, CONNECTION.count(Count.where(conditions.where())));
		// an operand finer than the pattern, the minute it is in
		minutes.set().equalTo(date.atTime(10, 15, 45));
		assertEquals(3, CONNECTION.count(Count.where(conditions.where())));
		minutes.clear();
		// a date and time displayed as a date
		ConditionModel<LocalDateTime> days = conditions.get(DateTimeTest.DATE_TIME_DATE);
		days.set().equalTo(date.atStartOfDay());
		assertEquals(6, CONNECTION.count(Count.where(conditions.where())));
		days.set().greaterThan(date.atTime(12, 0));
		assertEquals(1, CONNECTION.count(Count.where(conditions.where())));

		// and every operator, on every pattern, the query against the filter, row for row
		List<LocalTime> times = rows.stream()
						.map(row -> row.get(DateTimeTest.TIME_HH_MM_SS_SSS))
						.filter(Objects::nonNull)
						.collect(toList());
		times.add(LocalTime.of(12, 0));
		List<LocalDateTime> dateTimes = rows.stream()
						.map(row -> row.get(DateTimeTest.DATE_TIME_HH_MM_SS_SSS))
						.filter(Objects::nonNull)
						.collect(toList());
		dateTimes.add(date.atTime(12, 0));
		assertTemporalQueryAndFilterAgree(DateTimeTest.TIME_HH_MM, DateTimeTest.ID, times, rows);
		assertTemporalQueryAndFilterAgree(DateTimeTest.TIME_HH_MM_SS, DateTimeTest.ID, times, rows);
		assertTemporalQueryAndFilterAgree(DateTimeTest.TIME_HH_MM_SS_SSS, DateTimeTest.ID, times, rows);
		assertTemporalQueryAndFilterAgree(DateTimeTest.DATE_TIME_HH_MM, DateTimeTest.ID, dateTimes, rows);
		assertTemporalQueryAndFilterAgree(DateTimeTest.DATE_TIME_HH_MM_SS, DateTimeTest.ID, dateTimes, rows);
		assertTemporalQueryAndFilterAgree(DateTimeTest.DATE_TIME_HH_MM_SS_SSS, DateTimeTest.ID, dateTimes, rows);
		assertTemporalQueryAndFilterAgree(DateTimeTest.DATE_TIME_DATE, DateTimeTest.ID, dateTimes, rows);
	}

	@Test
	void offsetDateTimeConditionsInTheDisplayZone() {
		TimeZone timeZone = TimeZone.getDefault();
		try {
			// the display zone, the JVM's, its autumn change making 2026-11-01 a day of 25 hours
			TimeZone.setDefault(TimeZone.getTimeZone("America/St_Johns"));
			List<Entity> rows = CONNECTION.select(Condition.all(OffsetDateTimeTest.TYPE));
			assertEquals(8, rows.size());
			EntityConditions conditions = EntityConditions.builder()
							.entityType(OffsetDateTimeTest.TYPE)
							.connection(CONNECTION)
							.build();
			// a day of the display zone, its last half hour included, noon in Tokyo the day before there
			ConditionModel<OffsetDateTime> days = conditions.get(OffsetDateTimeTest.DATE_TIME_DATE);
			days.set().equalTo(OffsetDateTime.parse("2026-11-01T12:00-03:30"));
			assertEquals(new HashSet<>(asList(1, 2, 3, 4, 7)), ids(conditions));
			// an operand in another offset, the day it is displayed in
			days.set().equalTo(OffsetDateTime.parse("2026-11-01T02:00+09:00"));
			assertEquals(singleton(6), ids(conditions));
			days.clear();
			// the second 01:00 of the change, an hour of the display zone
			ConditionModel<OffsetDateTime> hours = conditions.get(OffsetDateTimeTest.DATE_TIME_HH);
			hours.set().equalTo(OffsetDateTime.parse("2026-11-01T01:15-03:30"));
			assertEquals(singleton(3), ids(conditions));
			// 12:05 in Nepal displayed as 02:50, in the hour of 02:00, not the one of 12:00 in Nepal
			hours.set().equalTo(OffsetDateTime.parse("2026-11-01T02:10-03:30"));
			assertEquals(singleton(7), ids(conditions));
			hours.clear();

			// and every operator, on every pattern, the query against the filter, row for row
			List<OffsetDateTime> dateTimes = rows.stream()
							.map(row -> row.get(OffsetDateTimeTest.DATE_TIME_HH_MM))
							.filter(Objects::nonNull)
							.collect(toList());
			dateTimes.add(OffsetDateTime.parse("2026-11-01T12:00+09:00"));
			assertTemporalQueryAndFilterAgree(OffsetDateTimeTest.DATE_TIME_HH_MM, OffsetDateTimeTest.ID, dateTimes, rows);
			assertTemporalQueryAndFilterAgree(OffsetDateTimeTest.DATE_TIME_HH, OffsetDateTimeTest.ID, dateTimes, rows);
			assertTemporalQueryAndFilterAgree(OffsetDateTimeTest.DATE_TIME_DATE, OffsetDateTimeTest.ID, dateTimes, rows);
		}
		finally {
			TimeZone.setDefault(timeZone);
		}
	}

	@Test
	void instantConditionsInTheDisplayZone() {
		TimeZone timeZone = TimeZone.getDefault();
		try {
			// the display zone, the JVM's, its autumn change making 2026-11-01 a day of 25 hours
			TimeZone.setDefault(TimeZone.getTimeZone("America/St_Johns"));
			List<Entity> rows = CONNECTION.select(Condition.all(OffsetDateTimeTest.TYPE));
			EntityConditions conditions = EntityConditions.builder()
							.entityType(OffsetDateTimeTest.TYPE)
							.connection(CONNECTION)
							.build();
			// a day of the display zone, its last half hour included, noon in Tokyo the day before there
			ConditionModel<Instant> days = conditions.get(OffsetDateTimeTest.INSTANT_DATE);
			days.set().equalTo(OffsetDateTime.parse("2026-11-01T12:00-03:30").toInstant());
			assertEquals(new HashSet<>(asList(1, 2, 3, 4, 7)), ids(conditions));
			days.set().equalTo(OffsetDateTime.parse("2026-11-01T02:00+09:00").toInstant());
			assertEquals(singleton(6), ids(conditions));
			days.clear();
			// the second 01:00 of the change, an hour of the display zone
			ConditionModel<Instant> hours = conditions.get(OffsetDateTimeTest.INSTANT_HH);
			hours.set().equalTo(OffsetDateTime.parse("2026-11-01T01:15-03:30").toInstant());
			assertEquals(singleton(3), ids(conditions));
			// 12:05 in Nepal displayed as 02:50, in the hour of 02:00
			hours.set().equalTo(OffsetDateTime.parse("2026-11-01T02:10-03:30").toInstant());
			assertEquals(singleton(7), ids(conditions));
			hours.clear();

			// and every operator, on every pattern, the query against the filter, row for row
			List<Instant> instants = rows.stream()
							.map(row -> row.get(OffsetDateTimeTest.INSTANT_HH_MM))
							.filter(Objects::nonNull)
							.collect(toList());
			instants.add(Instant.parse("2026-11-01T03:00:00Z"));
			assertTemporalQueryAndFilterAgree(OffsetDateTimeTest.INSTANT_HH_MM, OffsetDateTimeTest.ID, instants, rows);
			assertTemporalQueryAndFilterAgree(OffsetDateTimeTest.INSTANT_HH, OffsetDateTimeTest.ID, instants, rows);
			assertTemporalQueryAndFilterAgree(OffsetDateTimeTest.INSTANT_DATE, OffsetDateTimeTest.ID, instants, rows);
		}
		finally {
			TimeZone.setDefault(timeZone);
		}
	}

	private static Set<Integer> ids(EntityConditions conditions) {
		return CONNECTION.select(conditions.where()).stream()
						.map(row -> row.get(OffsetDateTimeTest.ID))
						.collect(toSet());
	}

	private static <T> void assertTemporalQueryAndFilterAgree(Column<T> column, Column<Integer> id, List<T> operands, List<Entity> rows) {
		EntityConditions conditions = EntityConditions.builder()
						.entityType(column.entityType())
						.connection(CONNECTION)
						.build();
		ConditionModel<T> condition = conditions.get(column);
		for (T operand : operands) {
			assertAgree(conditions, condition, column, id, rows, "equal " + operand, () -> condition.set().equalTo(operand));
			assertAgree(conditions, condition, column, id, rows, "not equal " + operand, () -> condition.set().notEqualTo(operand));
			assertAgree(conditions, condition, column, id, rows, "less than " + operand, () -> condition.set().lessThan(operand));
			assertAgree(conditions, condition, column, id, rows, "less than or equal " + operand, () -> condition.set().lessThanOrEqualTo(operand));
			assertAgree(conditions, condition, column, id, rows, "greater than " + operand, () -> condition.set().greaterThan(operand));
			assertAgree(conditions, condition, column, id, rows, "greater than or equal " + operand, () -> condition.set().greaterThanOrEqualTo(operand));
			assertAgree(conditions, condition, column, id, rows, "in " + operand, () -> condition.set().in(singletonList(operand)));
			assertAgree(conditions, condition, column, id, rows, "not in " + operand, () -> condition.set().notIn(singletonList(operand)));
		}
		assertAgree(conditions, condition, column, id, rows, "in all", () -> condition.set().in(operands));
		assertAgree(conditions, condition, column, id, rows, "not in the first three", () -> condition.set().notIn(operands.subList(0, 3)));
		assertAgree(conditions, condition, column, id, rows, "in none", () -> condition.set().in(emptyList()));
		assertAgree(conditions, condition, column, id, rows, "not in none", () -> condition.set().notIn(emptyList()));
		assertAgree(conditions, condition, column, id, rows, "is null", () -> condition.set().isNull());
		assertAgree(conditions, condition, column, id, rows, "is not null", () -> condition.set().isNotNull());
		List<T> bounds = new ArrayList<>(operands);
		bounds.add(null);
		for (T lower : bounds) {
			for (T upper : bounds) {
				if (lower != null || upper != null) {
					String between = lower + " and " + upper;
					assertAgree(conditions, condition, column, id, rows, "between " + between, () -> condition.set().between(lower, upper));
					assertAgree(conditions, condition, column, id, rows, "between exclusive " + between, () -> condition.set().betweenExclusive(lower, upper));
					assertAgree(conditions, condition, column, id, rows, "not between " + between, () -> condition.set().notBetween(lower, upper));
					assertAgree(conditions, condition, column, id, rows, "not between exclusive " + between, () -> condition.set().notBetweenExclusive(lower, upper));
				}
			}
		}
	}

	private static <T> void assertAgree(EntityConditions conditions, ConditionModel<T> condition, Column<T> column,
																			Column<Integer> id, List<Entity> rows, String description, Runnable set) {
		set.run();
		condition.enabled().set(true);
		Set<Integer> filter = rows.stream()
						.filter(row -> condition.accepts(row.get(column)))
						.map(row -> row.get(id))
						.collect(toSet());
		Set<Integer> query = CONNECTION.select(conditions.where()).stream()
						.map(row -> row.get(id))
						.collect(toSet());
		assertEquals(filter, query, column + " " + description);
	}

	@Test
	void stringConditionsAsEntered() {
		CONNECTION.startTransaction();
		try {
			List<String> locations = asList("abc", "a_c", "a%c", "a\\c", "a!c", "axc", "ac", "a\\xc", "A_C", "a[bc]", "_", "!", "\\", "ab\nc");
			for (int i = 0; i < locations.size(); i++) {
				CONNECTION.insert(CONNECTION.entities().entity(Department.TYPE)
								.with(Department.ID, 100 + i)
								.with(Department.NAME, "like" + i)
								.with(Department.LOCATION, locations.get(i))
								.build());
			}
			List<Entity> rows = CONNECTION.select(Condition.all(Department.TYPE));
			EntityConditions conditions = EntityConditions.builder()
							.entityType(Department.TYPE)
							.connection(CONNECTION)
							.build();
			ConditionModel<String> condition = conditions.get(Department.LOCATION);

			// The underscore, the exclamation mark and the backslash are the characters entered
			condition.operands().wildcard().set(Wildcard.NONE);
			condition.caseSensitive().set(true);
			for (String location : locations) {
				if (!location.contains("%")) {
					condition.set().equalTo(location);
					assertEquals(singletonList(location), CONNECTION.values(Department.LOCATION, conditions.where()));
				}
			}
			condition.operands().wildcard().set(Wildcard.PREFIX_AND_POSTFIX);
			condition.set().equalTo("_");
			assertEquals(3, CONNECTION.count(Count.where(conditions.where())));// a_c, A_C and _
			condition.set().equalTo("!");
			assertEquals(2, CONNECTION.count(Count.where(conditions.where())));// a!c and !
			condition.set().equalTo("\\");
			assertEquals(3, CONNECTION.count(Count.where(conditions.where())));// a\c, a\xc and \
			condition.set().equalTo("a_c");
			assertEquals(1, CONNECTION.count(Count.where(conditions.where())));
			condition.caseSensitive().set(false);
			assertEquals(2, CONNECTION.count(Count.where(conditions.where())));// a_c and A_C

			// As a query and as a filter, the same rows
			List<String> operands = new ArrayList<>(locations);
			operands.addAll(asList("a_", "_c", "a!", "!c", "a\\", "\\c", "a%", "%c", "%_%", "%!%", "%\\%", "a%c%", "a_%",
							"a!%", "a\\%", "a[bc]%", "[", "a!_c", "a!%c", "a!!c", "!!", "!_", "!%", "%", "%%", "A_c", "b%C"));
			for (Wildcard wildcard : Wildcard.values()) {
				for (boolean caseSensitive : new boolean[] {true, false}) {
					condition.operands().wildcard().set(wildcard);
					condition.caseSensitive().set(caseSensitive);
					for (String operand : operands) {
						String description = wildcard + (caseSensitive ? " case sensitive '" : " case insensitive '") + operand + "'";
						condition.set().equalTo(operand);
						assertStringQueryAndFilterAgree(conditions, condition, rows, "equal " + description);
						condition.set().notEqualTo(operand);
						assertStringQueryAndFilterAgree(conditions, condition, rows, "not equal " + description);
					}
				}
			}
		}
		finally {
			CONNECTION.rollbackTransaction();
		}
	}

	private static void assertStringQueryAndFilterAgree(EntityConditions conditions, ConditionModel<String> condition,
																												List<Entity> rows, String description) {
		condition.enabled().set(true);
		Set<Integer> filter = rows.stream()
						.filter(row -> condition.accepts(row.get(Department.LOCATION)))
						.map(row -> row.get(Department.ID))
						.collect(toSet());
		Set<Integer> query = CONNECTION.select(conditions.where()).stream()
						.map(row -> row.get(Department.ID))
						.collect(toSet());
		assertEquals(filter, query, description);
	}

	@Test
	void characterConditions() {
		// a, A, b, B, _, % and a row without
		List<Entity> rows = CONNECTION.select(Condition.all(CharacterTest.TYPE));
		assertEquals(7, rows.size());
		EntityConditions conditions = EntityConditions.builder()
						.entityType(CharacterTest.TYPE)
						.connection(CONNECTION)
						.build();
		ConditionModel<Character> condition = conditions.get(CharacterTest.CODE);

		// Not case sensitive by default, a list as an equal
		assertFalse(condition.caseSensitive().is());
		condition.set().equalTo('a');
		assertEquals(2, CONNECTION.count(Count.where(conditions.where())));
		condition.set().in('a', 'B');
		assertEquals(4, CONNECTION.count(Count.where(conditions.where())));
		condition.set().notIn('a', 'B');
		assertEquals(3, CONNECTION.count(Count.where(conditions.where())));// _, % and the row without
		condition.caseSensitive().set(true);
		condition.set().in('a', 'B');
		assertEquals(2, CONNECTION.count(Count.where(conditions.where())));
		condition.set().notIn('a', 'B');
		assertEquals(5, CONNECTION.count(Count.where(conditions.where())));

		// As a query and as a filter, the same rows
		List<Character> operands = asList('a', 'A', 'b', 'B', '_', '%', 'z', 'Z');
		for (boolean caseSensitive : new boolean[] {true, false}) {
			condition.caseSensitive().set(caseSensitive);
			for (Character first : operands) {
				assertCharacterQueryAndFilterAgree(conditions, condition, rows, "equal " + first + " " + caseSensitive, () -> condition.set().equalTo(first));
				assertCharacterQueryAndFilterAgree(conditions, condition, rows, "not equal " + first + " " + caseSensitive, () -> condition.set().notEqualTo(first));
				assertCharacterQueryAndFilterAgree(conditions, condition, rows, "in " + first + " " + caseSensitive, () -> condition.set().in(first));
				assertCharacterQueryAndFilterAgree(conditions, condition, rows, "not in " + first + " " + caseSensitive, () -> condition.set().notIn(first));
				for (Character second : operands) {
					String description = first + ", " + second + " " + caseSensitive;
					assertCharacterQueryAndFilterAgree(conditions, condition, rows, "in " + description, () -> condition.set().in(first, second));
					assertCharacterQueryAndFilterAgree(conditions, condition, rows, "not in " + description, () -> condition.set().notIn(first, second));
				}
			}
		}
	}

	private static void assertCharacterQueryAndFilterAgree(EntityConditions conditions, ConditionModel<Character> condition,
																												 List<Entity> rows, String description, Runnable set) {
		set.run();
		condition.enabled().set(true);
		Set<Integer> filter = rows.stream()
						.filter(row -> condition.accepts(row.get(CharacterTest.CODE)))
						.map(row -> row.get(CharacterTest.ID))
						.collect(toSet());
		Set<Integer> query = CONNECTION.select(conditions.where()).stream()
						.map(row -> row.get(CharacterTest.ID))
						.collect(toSet());
		assertEquals(filter, query, description);
	}

	@Test
	void comparisonMissingOperandIsNoCondition() {
		List<Entity> employees = CONNECTION.select(Condition.all(Employee.TYPE));
		EntityConditions conditions = EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build();
		ConditionModel<Integer> id = conditions.get(Employee.ID);
		id.autoEnable().set(false);
		// a comparison enabled without the operand it compares to: no condition, as a filter, every row
		for (Operator operator : asList(Operator.LESS_THAN, Operator.LESS_THAN_OR_EQUAL, Operator.GREATER_THAN, Operator.GREATER_THAN_OR_EQUAL,
						Operator.BETWEEN, Operator.BETWEEN_EXCLUSIVE, Operator.NOT_BETWEEN, Operator.NOT_BETWEEN_EXCLUSIVE)) {
			id.operator().set(operator);
			id.enabled().set(true);
			assertEquals(Condition.all(Employee.TYPE), conditions.where(), operator.toString());
			assertQueryAndFilterAgree(employees.size(), conditions, id, employees, Employee.ID);
			// which is no change to what is selected
			assertFalse(conditions.modified().is(), operator.toString());
			id.enabled().set(false);
		}
		// a between missing one bound is the comparison with the other
		id.set().between(null, 3);
		id.enabled().set(true);
		assertEquals(Employee.ID.lessThanOrEqualTo(3), conditions.where());
		assertQueryAndFilterAgree(3, conditions, id, employees, Employee.ID);

		// left out where all the conditions must hold
		id.operator().set(Operator.LESS_THAN);
		id.operands().upper().clear();
		id.enabled().set(true);
		ConditionModel<String> name = conditions.get(Employee.NAME);
		name.caseSensitive().set(true);
		name.operands().wildcard().set(ConditionModel.Wildcard.NONE);
		name.set().equalTo("KING");
		assertEquals(Employee.NAME.equalTo("KING"), conditions.where());
		assertEquals(1, CONNECTION.count(Count.where(conditions.where())));
		// and all there is where any of them may
		conditions.conjunction().set(Conjunction.OR);
		assertEquals(Condition.all(Employee.TYPE), conditions.where());
		assertEquals(employees.size(), CONNECTION.count(Count.where(conditions.where())));

		// a time or a date and time compared as displayed likewise
		EntityConditions dateTimes = EntityConditions.builder()
						.entityType(DateTimeTest.TYPE)
						.connection(CONNECTION)
						.build();
		ConditionModel<LocalDateTime> minutes = dateTimes.get(DateTimeTest.DATE_TIME_HH_MM);
		minutes.operator().set(Operator.GREATER_THAN);
		minutes.enabled().set(true);
		assertEquals(Condition.all(DateTimeTest.TYPE), dateTimes.where());
		minutes.operator().set(Operator.NOT_BETWEEN);
		minutes.enabled().set(true);
		assertEquals(Condition.all(DateTimeTest.TYPE), dateTimes.where());
		assertEquals(8, CONNECTION.count(Count.where(dateTimes.where())));
	}
}
