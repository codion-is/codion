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
package is.codion.framework.model;

import is.codion.common.model.condition.ConditionModel;
import is.codion.common.reactive.state.State;
import is.codion.common.utilities.Conjunction;
import is.codion.common.utilities.Operator;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.entity.condition.Condition.Combination;
import is.codion.framework.model.test.TestDomain;
import is.codion.framework.model.test.TestDomain.Department;
import is.codion.framework.model.test.TestDomain.Employee;
import is.codion.framework.model.test.TestDomain.Job;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singleton;
import static org.junit.jupiter.api.Assertions.*;

public final class DefaultEntityQueryModelTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final EntityConnection CONNECTION = LocalEntityConnection.builder()
					.domain(new TestDomain())
					.user(UNIT_TEST_USER)
					.build();

	@Test
	void condition() {
		DefaultEntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());
		EntityConditions conditionModel = queryModel.conditions();
		assertFalse(conditionModel.get(Employee.DEPARTMENT_FK).enabled().is());
		conditionModel.get(Employee.NAME).set().in("Scott", "John");
		Condition condition = queryModel.select().where();
		assertFalse(condition instanceof Combination);
		queryModel.conditions().additional().where().set(Employee.CONDITION_2_TYPE.get());
		assertNotNull(queryModel.conditions().additional().where().get());
		condition = queryModel.select().where();
		assertInstanceOf(Combination.class, condition);
		assertEquals(Conjunction.AND, ((Combination) condition).conjunction());
		queryModel.conditions().additional().where().conjunction().set(Conjunction.OR);
		condition = queryModel.select().where();
		assertEquals(Conjunction.OR, ((Combination) condition).conjunction());
		queryModel.conditions().additional().where().set(null);
		condition = queryModel.select().where();
		assertFalse(condition instanceof Combination);
	}

	@Test
	void typeInference() {
		DefaultEntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());
		Collection<String> employeeNames = emptyList();
		// breaks without EntityConditions.get(Column<T> column).
		queryModel.conditions().get(Employee.NAME).set().in(employeeNames);
		queryModel.query();
	}

	@Test
	void conditionChanged() {
		DefaultEntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());

		ConditionModel<String> nameCondition = queryModel.conditions().get(Employee.NAME);

		queryModel.limit().set(10);
		nameCondition.operands().equal().set(null);
		assertFalse(queryModel.conditions().modified().is());
		queryModel.limit().clear();

		queryModel.orderBy().set(OrderBy.descending(Employee.NAME));
		nameCondition.operands().equal().set(null);
		assertFalse(queryModel.conditions().modified().is());
		queryModel.orderBy().clear();

		queryModel.attributes().included().set(asList(Employee.NAME, Employee.JOB));
		nameCondition.operands().equal().set(null);
		assertFalse(queryModel.conditions().modified().is());
		queryModel.attributes().included().clear();

		nameCondition.operands().equal().set("Scott");
		assertTrue(queryModel.conditions().modified().is());

		nameCondition.clear();
		assertFalse(queryModel.conditions().modified().is());

		queryModel.conditions().additional().where().set(Employee.CONDITION_2_TYPE.get());
		assertTrue(queryModel.conditions().modified().is());
		queryModel.query();
		assertFalse(queryModel.conditions().modified().is());
		queryModel.conditions().additional().where().conjunction().set(Conjunction.OR);
		assertTrue(queryModel.conditions().modified().is());
		queryModel.query();
		assertFalse(queryModel.conditions().modified().is());

		queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Job.TYPE)
						.connection(CONNECTION)
						.build());
		assertFalse(queryModel.conditions().modified().is());
		queryModel.conditions().additional().having().set(Job.ADDITIONAL_HAVING.get());
		assertTrue(queryModel.conditions().modified().is());
		queryModel.query();
		assertFalse(queryModel.conditions().modified().is());
		queryModel.conditions().additional().having().conjunction().set(Conjunction.OR);
		assertTrue(queryModel.conditions().modified().is());
		queryModel.query();
		assertFalse(queryModel.conditions().modified().is());
	}

	@Test
	void preparedFetchedDelivered() {
		DefaultEntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());
		EntityConditions conditions = queryModel.conditions();
		ConditionModel<String> nameCondition = conditions.get(Employee.NAME);
		nameCondition.set().equalTo("SCOTT");
		assertTrue(conditions.modified().is());
		assertEquals(1, queryModel.query().size());
		assertFalse(conditions.modified().is());

		// A query under way is the one about to be presented, modified is relative to it
		nameCondition.set().equalTo("JONES");
		assertTrue(conditions.modified().is());
		DefaultEntityQueryModel.Query query = queryModel.prepare();
		assertFalse(conditions.modified().is());
		// A condition changed while the fetch runs: the rows are those of the query as prepared
		nameCondition.set().equalTo("SCOTT");
		// the rows presented are SCOTT's, the ones on their way are not: a refresh is called for
		assertTrue(conditions.modified().is());
		List<Entity> entities = query.fetch();
		assertEquals("JONES", entities.get(0).get(Employee.NAME));
		assertTrue(conditions.modified().is());
		query.delivered();
		assertTrue(conditions.modified().is());
		nameCondition.set().equalTo("JONES");
		assertFalse(conditions.modified().is());

		// Changed and changed back while the fetch runs
		query = queryModel.prepare();
		nameCondition.set().equalTo("SCOTT");
		assertTrue(conditions.modified().is());
		nameCondition.set().equalTo("JONES");
		assertFalse(conditions.modified().is());
		assertEquals("JONES", query.fetch().get(0).get(Employee.NAME));
		query.delivered();
		assertFalse(conditions.modified().is());

		// A query superseded is no longer the one under way, whether it then returns or fails
		DefaultEntityQueryModel.Query superseded = queryModel.prepare();
		nameCondition.set().equalTo("SCOTT");
		assertTrue(conditions.modified().is());
		query = queryModel.prepare();
		assertFalse(conditions.modified().is());
		superseded.fetch();
		superseded.failed();
		assertFalse(conditions.modified().is());
		assertEquals("SCOTT", query.fetch().get(0).get(Employee.NAME));
		query.delivered();
		assertFalse(conditions.modified().is());

		// A query which fails is no longer under way, modified is relative to the one last delivered again
		EntityQueryModel.DataSource dataSource = queryModel.source().getOrThrow();
		queryModel.source().set(select -> () -> {
			throw new IllegalStateException("fetch failed");
		});
		nameCondition.set().equalTo("JONES");
		assertTrue(conditions.modified().is());
		DefaultEntityQueryModel.Query failing = queryModel.prepare();
		assertFalse(conditions.modified().is());
		assertFalse(failing.fetchFailed());
		assertThrows(IllegalStateException.class, failing::fetch);
		assertTrue(failing.fetchFailed());
		failing.failed();
		assertTrue(conditions.modified().is());
		assertThrows(IllegalStateException.class, queryModel::query);
		assertTrue(conditions.modified().is());
		nameCondition.set().equalTo("SCOTT");
		assertFalse(conditions.modified().is());

		// A query which can not be prepared is never under way, the one which is carries on
		queryModel.source().set(dataSource);
		nameCondition.set().equalTo("JONES");
		query = queryModel.prepare();
		assertFalse(conditions.modified().is());
		queryModel.source().set(select -> {
			throw new IllegalStateException("prepare failed");
		});
		assertThrows(IllegalStateException.class, queryModel::prepare);
		assertFalse(conditions.modified().is());
		nameCondition.set().equalTo("SCOTT");
		assertTrue(conditions.modified().is());
		assertThrows(IllegalStateException.class, queryModel::prepare);
		assertTrue(conditions.modified().is());
		query.fetch();
		query.delivered();
		assertTrue(conditions.modified().is());
		nameCondition.set().equalTo("JONES");
		assertFalse(conditions.modified().is());
	}

	@Test
	void dataSource() throws InterruptedException {
		DefaultEntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());
		EntityConditions conditions = queryModel.conditions();
		conditions.get(Employee.NAME).set().equalTo("SCOTT");
		queryModel.limit().set(10);
		// Something from elsewhere the fetch is based on, the selection of another model say
		AtomicReference<String> elsewhere = new AtomicReference<>("CLERK");
		List<String> steps = new ArrayList<>();
		Thread preparing = Thread.currentThread();
		queryModel.source().set(select -> {
			// on the thread asking for the query, with the query as the model has it
			steps.add("prepare " + (Thread.currentThread() == preparing));
			assertEquals(conditions.where(), select.where());
			assertEquals(10, select.limit().orElse(-1));
			String job = elsewhere.get();

			return () -> {
				steps.add("fetch " + (Thread.currentThread() == preparing));

				return CONNECTION.select(Employee.JOB.equalTo(job));
			};
		});
		DefaultEntityQueryModel.Query query = queryModel.prepare();
		// changed after the query was prepared, not a part of it
		elsewhere.set("MANAGER");
		List<Entity> entities = new ArrayList<>();
		Thread fetching = new Thread(() -> entities.addAll(query.fetch()));
		fetching.start();
		fetching.join();
		query.delivered();
		assertEquals(asList("prepare true", "fetch false"), steps);
		assertFalse(entities.isEmpty());
		entities.forEach(entity -> assertEquals("CLERK", entity.get(Employee.JOB)));
		assertFalse(conditions.modified().is());

		// Nothing is prepared when a condition is required and none is enabled
		steps.clear();
		conditions.get(Employee.NAME).clear();
		queryModel.conditions().required().set(true);
		assertTrue(queryModel.query().isEmpty());
		assertTrue(steps.isEmpty());
		assertFalse(conditions.modified().is());
	}

	@Test
	void dataSourceSettingConditionIsTooLate() {
		DefaultEntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());
		EntityConditions conditions = queryModel.conditions();
		// A data source setting a condition as it prepares, then running the original, as a data source
		// could before the query was prepared ahead of it: the select it is given is built already,
		// so the rows are those of the conditions as they were, one query behind
		String[] job = {"CLERK"};
		queryModel.source().update(original -> select -> {
			conditions.additional().where().set(Employee.JOB.equalTo(job[0]));

			return original.prepare(select);
		});
		int all = CONNECTION.select(Condition.all(Employee.TYPE)).size();
		assertEquals(all, queryModel.query().size());
		// and modified says so
		assertTrue(conditions.modified().is());
		job[0] = "MANAGER";
		List<Entity> entities = queryModel.query();
		assertFalse(entities.isEmpty());
		entities.forEach(entity -> assertEquals("CLERK", entity.get(Employee.JOB)));
		assertTrue(conditions.modified().is());
		// The condition set before the query is asked for is the one queried by
		queryModel.source().clear();
		conditions.additional().where().set(Employee.JOB.equalTo("MANAGER"));
		entities = queryModel.query();
		assertFalse(entities.isEmpty());
		entities.forEach(entity -> assertEquals("MANAGER", entity.get(Employee.JOB)));
		assertFalse(conditions.modified().is());
	}

	@Test
	void additionalCondition() {
		EntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());
		EntityConditions conditions = queryModel.conditions();
		AtomicInteger changed = new AtomicInteger();
		conditions.changed().addListener(changed::incrementAndGet);
		assertNull(conditions.additional().where().get());

		// A part of the conditions, compared as the conditions of the condition models are
		conditions.additional().where().set(Employee.JOB.equalTo("CLERK"));
		assertEquals(1, changed.get());
		assertTrue(conditions.modified().is());
		conditions.additional().where().set(Employee.JOB.equalTo("CLERK"));
		assertEquals(1, changed.get());
		List<Entity> clerks = queryModel.query();
		assertFalse(clerks.isEmpty());
		clerks.forEach(clerk -> assertEquals("CLERK", clerk.get(Employee.JOB)));
		assertFalse(conditions.modified().is());
		conditions.additional().where().set(Employee.JOB.equalTo("CLERK"));
		assertFalse(conditions.modified().is());
		conditions.additional().where().set(Employee.JOB.equalTo("MANAGER"));
		assertEquals(2, changed.get());
		assertTrue(conditions.modified().is());
		conditions.additional().where().set(Employee.JOB.equalTo("CLERK"));
		assertFalse(conditions.modified().is());
		conditions.additional().where().clear();
		assertTrue(conditions.modified().is());
		assertEquals(Condition.all(Employee.TYPE), conditions.where());
		assertTrue(queryModel.query().size() > clerks.size());
		assertFalse(conditions.modified().is());

		// The conjunction matters when there is a condition to add
		conditions.additional().where().conjunction().set(Conjunction.OR);
		assertFalse(conditions.modified().is());
		conditions.additional().where().set(Employee.JOB.equalTo("CLERK"));
		conditions.get(Employee.NAME).set().equalTo("SCOTT");
		queryModel.query();
		assertFalse(conditions.modified().is());
		conditions.additional().where().conjunction().set(Conjunction.AND);
		assertTrue(conditions.modified().is());

		// Of the entity type of the conditions
		assertThrows(IllegalArgumentException.class, () -> conditions.additional().where().set(Department.NAME.equalTo("SALES")));
		assertThrows(IllegalArgumentException.class, () -> conditions.additional().having().set(Department.NAME.equalTo("SALES")));
		assertEquals(Employee.JOB.equalTo("CLERK"), conditions.additional().where().get());
		assertNull(conditions.additional().having().get());
	}

	@Test
	void attributes() {
		DefaultEntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());
		queryModel.limit().set(1);
		Entity employee = queryModel.query().get(0);
		assertTrue(employee.contains(Employee.NAME));
		assertTrue(employee.contains(Employee.JOB));
		assertNull(employee.get(Employee.DATA));// not selected by default
		assertTrue(employee.contains(Employee.MGR_FK));

		queryModel.attributes().included().set(asList(Employee.NAME, Employee.JOB, Employee.DATA));
		employee = queryModel.query().get(0);
		assertTrue(employee.contains(Employee.NAME));
		assertTrue(employee.contains(Employee.JOB));
		assertNotNull(employee.get(Employee.DATA)); // included manually

		State excludeJob = queryModel.attributes().excluded(Employee.JOB);
		assertFalse(excludeJob.is());

		queryModel.attributes().included().clear();
		excludeJob.set(true);
		assertTrue(queryModel.attributes().excluded().contains(Employee.JOB));
		employee = queryModel.query().get(0);
		assertTrue(employee.contains(Employee.NAME));
		assertFalse(employee.contains(Employee.JOB));
		assertTrue(employee.contains(Employee.MGR));
		assertTrue(employee.contains(Employee.MGR_FK));

		queryModel.attributes().included().set(asList(Employee.NAME, Employee.JOB, Employee.MGR_FK));
		employee = queryModel.query().get(0);
		assertTrue(employee.contains(Employee.NAME));
		assertFalse(employee.contains(Employee.JOB));
		assertTrue(employee.contains(Employee.MGR));
		assertTrue(employee.contains(Employee.MGR_FK));

		queryModel.attributes().included().set(singleton(Employee.JOB));
		employee = queryModel.query().get(0);
		assertTrue(employee.contains(Employee.NAME));
		assertTrue(employee.contains(Employee.MGR));
		assertTrue(employee.contains(Employee.MGR_FK));
		assertTrue(employee.contains(Employee.COMMISSION));

		excludeJob.set(false);
		employee = queryModel.query().get(0);
		assertTrue(employee.contains(Employee.JOB));

		assertThrows(IllegalArgumentException.class, () -> queryModel.attributes().included().set(singleton(Department.NAME)));
		assertThrows(IllegalArgumentException.class, () -> queryModel.attributes().excluded().set(singleton(Department.NAME)));

		assertThrows(IllegalArgumentException.class, () -> queryModel.attributes().included(Department.NAME));
		assertThrows(IllegalArgumentException.class, () -> queryModel.attributes().excluded(Department.NAME));
	}

	@Test
	void orderBy() {
		// Test order by clause functionality
		DefaultEntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());

		// Store initial order by (may have default)
		OrderBy initialOrderBy = queryModel.orderBy().get();

		// Set order by
		OrderBy orderByName = OrderBy.ascending(Employee.NAME);
		queryModel.orderBy().set(orderByName);
		assertEquals(orderByName, queryModel.orderBy().get());

		// Verify it affects the query
		queryModel.limit().set(3);
		List<Entity> results = queryModel.query();
		assertEquals(3, results.size());
		// Verify ordering by checking names are in ascending order
		String previousName = "";
		for (Entity employee : results) {
			String name = employee.get(Employee.NAME);
			assertTrue(name.compareTo(previousName) >= 0);
			previousName = name;
		}

		// Test descending order
		OrderBy orderByNameDesc = OrderBy.descending(Employee.NAME);
		queryModel.orderBy().set(orderByNameDesc);
		results = queryModel.query();
		previousName = "ZZZZZ"; // Start with high value
		for (Entity employee : results) {
			String name = employee.get(Employee.NAME);
			assertTrue(name.compareTo(previousName) <= 0);
			previousName = name;
		}

		// Test clearing order by (reverts to default/initial)
		queryModel.orderBy().clear();
		assertEquals(initialOrderBy, queryModel.orderBy().get());

		// Test multiple column order by
		OrderBy multiOrder = OrderBy.builder()
						.ascending(Employee.DEPARTMENT)
						.descending(Employee.NAME)
						.build();
		queryModel.orderBy().set(multiOrder);
		assertEquals(multiOrder, queryModel.orderBy().get());
	}

	@Test
	void limit() {
		// Test query limit functionality
		EntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());

		// Test default limit from configuration
		Integer defaultLimit = EntityQueryModel.LIMIT.get();
		assertEquals(defaultLimit, queryModel.limit().get());

		// Set specific limit
		queryModel.limit().set(5);
		assertEquals(5, queryModel.limit().get());
		List<Entity> results = queryModel.query();
		assertTrue(results.size() <= 5);

		// Test with limit 0 (should return empty)
		queryModel.limit().set(0);
		results = queryModel.query();
		assertTrue(results.isEmpty());

		// Test with null limit (fetch all)
		queryModel.limit().clear();
		assertNull(queryModel.limit().get());
		results = queryModel.query();
		// Should have all employees (assuming test data has more than 5)
		assertTrue(results.size() > 5);

		// Test that limit affects query results
		queryModel.limit().set(10);
		results = queryModel.query();
		assertTrue(results.size() <= 10);
	}

	@Test
	void conditionRequired() {
		// Test condition required functionality - prevents fetching all rows accidentally
		EntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());

		// Default should be false
		assertFalse(queryModel.conditions().required().is());

		// With no condition and not required, should fetch all
		queryModel.limit().set(100); // Set high limit to ensure we get results
		List<Entity> results = queryModel.query();
		assertFalse(results.isEmpty());
		int allRowsCount = results.size();

		// Enable condition required
		queryModel.conditions().required().set(true);
		assertTrue(queryModel.conditions().required().is());

		// Override conditionEnabled to require the NAME condition specifically
		queryModel.conditions().required().predicate().set(c -> c.get(Employee.NAME).enabled().is());

		// Now with NAME condition not enabled, should return empty
		results = queryModel.query();
		assertTrue(results.isEmpty());

		// Set a value in the NAME condition
		queryModel.conditions().get(Employee.NAME).operands().equal().set("SCOTT");
		results = queryModel.query();
		assertFalse(results.isEmpty());
		assertTrue(results.size() < allRowsCount); // Should have fewer results

		// Clear the NAME condition value - should return empty again
		queryModel.conditions().get(Employee.NAME).clear();
		results = queryModel.query();
		assertTrue(results.isEmpty());

		// Test with custom conditionEnabled logic - require either NAME or DEPARTMENT
		queryModel.conditions().required().predicate().set(c ->
						c.get(Employee.NAME).enabled().is() || c.get(Employee.DEPARTMENT).enabled().is());

		// Still empty (neither condition has values)
		results = queryModel.query();
		assertTrue(results.isEmpty());

		// Add department condition
		queryModel.conditions().get(Employee.DEPARTMENT).set().in(10, 20);
		results = queryModel.query();
		assertFalse(results.isEmpty()); // Now works because DEPARTMENT is enabled

		// Clear conditions and disable conditionRequired
		queryModel.conditions().get(Employee.DEPARTMENT).clear();
		queryModel.conditions().required().set(false);
		results = queryModel.query();
		assertEquals(allRowsCount, results.size()); // Back to all rows
	}

	@Test
	void requiredPredicate() {
		EntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());
		EntityConditions conditions = queryModel.conditions();
		conditions.required().set(true);
		conditions.get(Employee.NAME).operands().equal().set("SCOTT");
		assertEquals(1, queryModel.query().size());

		// A predicate set while another condition is enabled applies to the next query
		conditions.required().predicate().set(c -> c.get(Employee.DEPARTMENT).enabled().is());
		assertTrue(queryModel.query().isEmpty());

		// null restores the default, any condition enabled
		conditions.required().predicate().set(null);
		assertEquals(1, queryModel.query().size());

		// A predicate testing something besides the conditions, tested as the query is prepared
		conditions.get(Employee.NAME).clear();
		State own = State.state();
		conditions.required().predicate().set(c -> own.is());
		assertTrue(queryModel.query().isEmpty());
		own.set(true);
		assertFalse(queryModel.query().isEmpty());
	}

	@Test
	void additionalOr() {
		EntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());
		EntityConditions conditions = queryModel.conditions();
		int all = queryModel.query().size();
		int clerks = CONNECTION.count(Count.where(Employee.JOB.equalTo("CLERK")));
		assertTrue(clerks < all);
		conditions.additional().where().conjunction().set(Conjunction.OR);
		conditions.additional().where().set(Employee.JOB.equalTo("CLERK"));
		// No condition enabled, the additional one alone
		assertEquals(clerks, queryModel.query().size());
		conditions.get(Employee.NAME).set().equalTo("KING");
		assertEquals(clerks + 1, queryModel.query().size());
		// One enabled, missing its operand, matches every row, and so either of the two does
		conditions.get(Employee.NAME).clear();
		conditions.get(Employee.SALARY).operator().set(Operator.GREATER_THAN);
		conditions.get(Employee.SALARY).enabled().set(true);
		assertEquals(all, queryModel.query().size());
	}

	@Test
	void having() {
		// Test HAVING clause functionality (for aggregate queries)
		EntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Job.TYPE)
						.connection(CONNECTION)
						.build());

		// Job entity has aggregate columns (MAX_SALARY, MIN_SALARY, etc.)
		// Initial query should return all job groups
		List<Entity> results = queryModel.query();
		int initialCount = results.size();
		assertTrue(initialCount > 0);

		// Add HAVING condition
		queryModel.conditions().additional().having().set(Job.MAX_SALARY.greaterThan(5000.0));
		results = queryModel.query();
		assertTrue(results.size() < initialCount); // Should filter out some jobs

		// Check conjunction
		assertEquals(Conjunction.AND, queryModel.conditions().additional().having().conjunction().get());

		// Change to OR conjunction (though with single condition it doesn't matter)
		queryModel.conditions().additional().having().conjunction().set(Conjunction.OR);
		assertEquals(Conjunction.OR, queryModel.conditions().additional().having().conjunction().get());

		// Add another HAVING condition using the Job.ADDITIONAL_HAVING ConditionType
		queryModel.conditions().additional().having().set(Job.ADDITIONAL_HAVING.get());
		queryModel.query();

		// Clear having
		queryModel.conditions().additional().having().clear();
		results = queryModel.query();
		assertEquals(initialCount, results.size()); // Back to original count

		// Test that having is included in the Select
		queryModel.conditions().additional().having().set(Job.MIN_SALARY.greaterThan(1000.0));
		Select select = queryModel.select();
		assertNotNull(select.having());
	}

	@Test
	void complexConditions() {
		// Test complex WHERE conditions combining table conditions and additional where
		EntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());

		// Set a limit to make results predictable
		queryModel.limit().set(100);

		// Get baseline count
		int allCount = queryModel.query().size();

		// Add table condition
		queryModel.conditions().get(Employee.DEPARTMENT).set().in(10, 20, 30);
		int withDeptCondition = queryModel.query().size();
		assertTrue(withDeptCondition <= allCount);

		// Add additional WHERE condition (should AND with table conditions by default)
		queryModel.conditions().additional().where().set(Employee.JOB.in("CLERK", "MANAGER"));
		int withBothConditions = queryModel.query().size();
		assertTrue(withBothConditions <= withDeptCondition);

		// Change conjunction to OR
		queryModel.conditions().additional().where().conjunction().set(Conjunction.OR);
		int withOrConditions = queryModel.query().size();
		// OR should give more or equal results than AND
		assertTrue(withOrConditions >= withBothConditions);

		// Test with condition supplier that returns null
		queryModel.conditions().additional().where().set(null);
		int withNullAdditional = queryModel.query().size();
		assertEquals(withDeptCondition, withNullAdditional); // Should be same as just dept condition

		// Test conditionChanged state
		queryModel.query(); // Reset conditionChanged
		assertFalse(queryModel.conditions().modified().is());

		// Change condition
		queryModel.conditions().get(Employee.NAME).set().in("SCOTT", "KING");
		assertTrue(queryModel.conditions().modified().is());

		// Query resets conditionChanged
		queryModel.query();
		assertFalse(queryModel.conditions().modified().is());
	}

	@Test
	void referenceDepth() {
		DefaultEntityQueryModel queryModel = new DefaultEntityQueryModel(EntityConditions.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build());
		queryModel.conditions().get(Employee.JOB).set().notEqualTo("PRESIDENT");

		queryModel.referenceDepth().set(0);
		List<Entity> entities = queryModel.query();
		for (Entity entity : entities) {
			assertNull(entity.get(Employee.DEPARTMENT_FK));
			assertNull(entity.get(Employee.MGR_FK));
		}
		queryModel.referenceDepth(Employee.DEPARTMENT_FK).set(1);
		entities = queryModel.query();
		for (Entity entity : entities) {
			assertNotNull(entity.get(Employee.DEPARTMENT_FK));
			assertNull(entity.get(Employee.MGR_FK));
		}
		queryModel.referenceDepth(Employee.MGR_FK).set(1);
		entities = queryModel.query();
		for (Entity entity : entities) {
			assertNotNull(entity.get(Employee.DEPARTMENT_FK));
			Entity mgr = entity.get(Employee.MGR_FK);
			assertNotNull(mgr);
			if (entity.get(Employee.JOB).equals("MANAGER")) {
				assertNull(mgr.get(Employee.MGR_FK));
			}
		}
		queryModel.referenceDepth(Employee.MGR_FK).set(2);
		entities = queryModel.query();
		for (Entity entity : entities) {
			assertNotNull(entity.get(Employee.DEPARTMENT_FK));
			Entity mgr = entity.get(Employee.MGR_FK);
			assertNotNull(mgr);
			if (!mgr.get(Employee.JOB).equals("PRESIDENT")) {
				assertNotNull(mgr.get(Employee.MGR_FK));
			}
		}
	}
}
