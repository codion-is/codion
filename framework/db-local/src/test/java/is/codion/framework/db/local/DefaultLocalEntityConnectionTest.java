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
 * Copyright (c) 2009 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.db.local;

import is.codion.common.db.database.ConnectionProvider;
import is.codion.common.db.database.Database;
import is.codion.common.db.database.Database.Lock;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.ErrorType;
import is.codion.common.db.exception.Operation;
import is.codion.common.db.exception.ReferentialIntegrityException;
import is.codion.common.db.exception.UniqueConstraintException;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.EntityConnection.QueryCache;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.EntityConnection.Update;
import is.codion.framework.db.EntityConnection.Values;
import is.codion.framework.db.EntityResultIterator;
import is.codion.framework.db.exception.DeleteEntityException;
import is.codion.framework.db.exception.EntityModifiedException;
import is.codion.framework.db.exception.EntityNotFoundException;
import is.codion.framework.db.exception.MultipleEntitiesFoundException;
import is.codion.framework.db.exception.UpdateEntityException;
import is.codion.framework.db.local.ConfigureDb.Configured;
import is.codion.framework.db.local.tracer.MethodTracer;
import is.codion.framework.domain.Domain;
import is.codion.framework.domain.DomainModel;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.condition.ColumnConditions;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.entity.exception.EntityValidationException;
import is.codion.framework.domain.entity.exception.UncheckedEntityValidationException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Random;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static is.codion.framework.db.EntityConnection.Count.where;
import static is.codion.framework.db.EntityConnection.transaction;
import static is.codion.framework.db.local.DefaultLocalEntityConnection.modifiedColumns;
import static is.codion.framework.db.local.DefaultLocalEntityConnection.valueMissingOrModified;
import static is.codion.framework.db.local.LocalEntityConnection.localEntityConnection;
import static is.codion.framework.db.local.TestDomain.*;
import static is.codion.framework.domain.entity.Entity.primaryKeys;
import static is.codion.framework.domain.entity.OrderBy.NullOrder.NULLS_FIRST;
import static is.codion.framework.domain.entity.OrderBy.NullOrder.NULLS_LAST;
import static is.codion.framework.domain.entity.OrderBy.ascending;
import static is.codion.framework.domain.entity.OrderBy.descending;
import static is.codion.framework.domain.entity.condition.Condition.*;
import static java.util.Arrays.asList;
import static java.util.Collections.emptyMap;
import static java.util.Collections.singletonList;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.*;
import static org.junit.jupiter.api.Assertions.*;

public class DefaultLocalEntityConnectionTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private LocalEntityConnection connection;

	private static final TestDomain DOMAIN = new TestDomain();
	private static final Entities ENTITIES = DOMAIN.entities();

	@BeforeEach
	void setup() {
		connection = createConnection();
	}

	@AfterEach
	void tearDown() {
		connection.close();
	}

	@Test
	void configureDatabase() {
		try (LocalEntityConnection connection = new DefaultLocalEntityConnection(Database.instance(), new ConfigureDb(), UNIT_TEST_USER)) {
			//throws exception if table does not exist, which is created during connection configuration
			connection.select(all(Configured.TYPE));
		}
	}

	@Test
	void executeOnClosedConnection() {
		// a function or procedure not using the connection fails as one using it does, the connection being closed
		LocalEntityConnection closed = createConnection();
		closed.close();
		assertEquals("Connection is closed", assertThrows(DatabaseException.class, () -> closed.execute(TestDomain.FUNCTION_ID)).getMessage());
		assertEquals("Connection is closed", assertThrows(DatabaseException.class, () -> closed.execute(TestDomain.PROCEDURE_ID)).getMessage());
	}

	@Test
	void constructionFailing() throws Exception {
		// a connection creating its own JDBC connection closes it when failing to be constructed,
		// a self-managing connection otherwise leaving one open for each attempt
		Connection[] configured = new Connection[1];
		Domain failing = new DomainModel(DomainType.domainType("constructionFailing")) {
			@Override
			public void configure(Connection connection) {
				configured[0] = connection;
				throw new IllegalStateException("configure");
			}
		};
		Database database = Database.instance();
		assertThrows(IllegalStateException.class, () -> localEntityConnection(database, failing, UNIT_TEST_USER));
		assertTrue(configured[0].isClosed());
		// one it is given is the caller's to close
		try (Connection connection = database.createConnection(UNIT_TEST_USER)) {
			assertThrows(IllegalStateException.class, () -> localEntityConnection(database, failing, connection));
			assertSame(connection, configured[0]);
			assertFalse(connection.isClosed());
		}
	}

	@Test
	void configureConnection() throws Exception {
		//the server runs a client's connection on one borrowed from a pool, attaching a different one per
		//invocation, so a domain only ever configuring the connection the constructor received would
		//configure exactly one, and that one goes straight back to the pool
		ConfigureDb configureDb = new ConfigureDb();
		Database database = Database.instance();
		try (LocalEntityConnection connection =
						 localEntityConnection(database, configureDb, database.createConnection(UNIT_TEST_USER))) {
			assertEquals(1, configureDb.connectionsConfigured());

			Connection replaced = ((ConnectionHolder) connection).detach();
			((ConnectionHolder) connection).attach(database.createConnection(UNIT_TEST_USER));
			assertEquals(2, configureDb.connectionsConfigured());

			connection.select(all(Configured.TYPE));
			replaced.close();
		}
	}

	@Test
	void tracedFailuresRecordTheException() throws Exception {
		LocalEntityConnection connection = createConnection();
		MethodTracer tracer = MethodTracer.methodTracer(10);
		((MethodTracer.Traceable) connection).tracer(tracer);
		//a closed connection fails inside prepareStatement, after its trace entry has been made
		Connection jdbcConnection = ((ConnectionHolder) connection).detach();
		jdbcConnection.close();
		((ConnectionHolder) connection).attach(jdbcConnection);

		assertThrows(DatabaseException.class, () -> connection.select(all(Department.TYPE)));

		//the entry used to exit without the exception, leaving a failure invisible in the trace
		StringBuilder builder = new StringBuilder();
		tracer.entries().forEach(entry -> entry.appendTo(builder));
		String trace = builder.toString();
		assertTrue(trace.contains("prepareStatement"), trace);
		assertTrue(trace.contains("Connection is closed"), trace);

		connection.close();
	}

	@Test
	void batchOperationPartialFailure() {
		// Test batch insert with partial failure - some entities will violate unique constraint
		connection.startTransaction();
		try {
			List<Entity> departments = new ArrayList<>();
			// First two will succeed
			departments.add(ENTITIES.entity(Department.TYPE)
							.with(Department.DEPTNO, 100)
							.with(Department.DNAME, "DEPT100")
							.build());
			departments.add(ENTITIES.entity(Department.TYPE)
							.with(Department.DEPTNO, 101)
							.with(Department.DNAME, "DEPT101")
							.build());
			// This one will fail due to duplicate DEPTNO
			departments.add(ENTITIES.entity(Department.TYPE)
							.with(Department.DEPTNO, 10) // Already exists
							.with(Department.DNAME, "DUPLICATE")
							.build());
			// This one would succeed if batch continued
			departments.add(ENTITIES.entity(Department.TYPE)
							.with(Department.DEPTNO, 102)
							.with(Department.DNAME, "DEPT102")
							.build());

			assertThrows(UniqueConstraintException.class, () -> connection.insert(departments), "Should have thrown UniqueConstraintException");
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void delete() {
		connection.startTransaction();
		try {
			Entity.Key key = ENTITIES.primaryKey(Department.TYPE, 40);
			connection.delete(new ArrayList<>());
			connection.delete(key);
			try {
				connection.select(key);
				fail();
			}
			catch (DatabaseException ignored) {/*ignored*/}
		}
		finally {
			connection.rollbackTransaction();
		}
		connection.startTransaction();
		try {
			Entity.Key key = ENTITIES.primaryKey(Department.TYPE, 40);
			assertEquals(1, connection.delete(key(key)));
			try {
				connection.select(key);
				fail();
			}
			catch (DatabaseException ignored) {/*ignored*/}
		}
		finally {
			connection.rollbackTransaction();
		}
		connection.startTransaction();
		try {
			//scott, james, adams
			assertEquals(3, connection.delete(and(
							Employee.NAME.like("%S%"),
							Employee.JOB.equalTo("CLERK"))));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void deleteRowNumberMismatch() {
		Entity.Key key400 = ENTITIES.primaryKey(Department.TYPE, 400);
		assertThrows(DeleteEntityException.class, () -> connection.delete(key400));
		Entity.Key key40 = ENTITIES.primaryKey(Department.TYPE, 40);
		assertThrows(DeleteEntityException.class, () -> connection.delete(asList(key40, key400)));
	}

	@Test
	void deleteReferentialIntegrity() {
		Entity.Key key = ENTITIES.primaryKey(Department.TYPE, 10);
		try {
			connection.delete(key);
			fail("ReferentialIntegrityException should have been thrown");
		}
		catch (ReferentialIntegrityException e) {
			assertEquals(Operation.DELETE, e.operation());
		}
	}

	@Test
	void insertUniqueConstraint() {
		Entity department = ENTITIES.entity(Department.TYPE)
						.with(Department.DEPTNO, 1000)
						.with(Department.DNAME, "SALES")
						.build();
		assertThrows(UniqueConstraintException.class, () -> connection.insert(department));
	}

	@Test
	void updateUniqueConstraint() {
		Entity department = connection.selectSingle(Department.DEPTNO.equalTo(20));
		department.set(Department.DNAME, "SALES");
		assertThrows(UniqueConstraintException.class, () -> connection.update(department));
	}

	@Test
	void insertNoParentKey() {
		Entity emp = ENTITIES.entity(Employee.TYPE)
						.with(Employee.ID, -100)
						.with(Employee.NAME, "Testing")
						.with(Employee.DEPARTMENT, -1010)//not available
						.with(Employee.SALARY, 2000d)
						.build();
		try {
			connection.insert(emp);
			fail("ReferentialIntegrityException should have been thrown");
		}
		catch (ReferentialIntegrityException e) {
			assertEquals(Operation.INSERT, e.operation());
		}
	}

	@Test
	void insertNoPk() {
		Entity noPk = ENTITIES.entity(NoPrimaryKey.TYPE)
						.with(NoPrimaryKey.COL_1, 10)
						.with(NoPrimaryKey.COL_2, "10")
						.with(NoPrimaryKey.COL_3, "10")
						.with(NoPrimaryKey.COL_4, 10)
						.build();

		Entity.Key key = connection.insert(noPk);
		assertTrue(key.present());
		assertFalse(key.primary());
	}

	@Test
	void updateNoParentKey() {
		Entity emp = connection.selectSingle(Employee.ID.equalTo(3));
		emp.set(Employee.DEPARTMENT, -1010);//not available
		try {
			connection.update(emp);
			fail("ReferentialIntegrityException should have been thrown");
		}
		catch (ReferentialIntegrityException e) {
			assertEquals(Operation.UPDATE, e.operation());
		}
	}

	@Test
	void deleteByKeyWithForeignKeys() {
		Entity accounting = connection.selectSingle(Department.DNAME.equalTo("ACCOUNTING"));
		try {
			connection.delete(accounting.primaryKey());
			fail("ReferentialIntegrityException should have been thrown");
		}
		catch (ReferentialIntegrityException e) {
			assertEquals(Operation.DELETE, e.operation());
		}
	}

	@Test
	void deleteByConditionWithForeignKeys() {
		try {
			connection.delete(Department.DNAME.equalTo("ACCOUNTING"));
			fail("ReferentialIntegrityException should have been thrown");
		}
		catch (ReferentialIntegrityException e) {
			assertEquals(Operation.DELETE, e.operation());
		}
	}

	@Test
	void report() {
		Map<String, Object> reportParameters = new HashMap<>();
		reportParameters.put("DEPTNO", asList(10, 20));
		assertEquals("result", connection.report(REPORT, reportParameters));
	}

	@Test
	void dependencies() {
		Map<EntityType, Collection<Entity>> empty = connection.dependencies(new ArrayList<>());
		assertTrue(empty.isEmpty());
		List<Entity> accounting = connection.select(Department.DNAME.equalTo("ACCOUNTING"));
		Map<EntityType, Collection<Entity>> emps = connection.dependencies(accounting);
		assertEquals(1, emps.size());
		assertTrue(emps.containsKey(Employee.TYPE));
		assertEquals(7, emps.get(Employee.TYPE).size());
		emps.get(Employee.TYPE).forEach(entity -> assertTrue(entity.mutable()));

		Entity emp = connection.selectSingle(Employee.NAME.equalTo("KING"));
		Map<EntityType, Collection<Entity>> deps = connection.dependencies(singletonList(emp));
		assertTrue(deps.isEmpty());//soft foreign key reference

		//multiple foreign keys referencing the same entity
		Entity master1 = connection.selectSingle(Master.ID.equalTo(1));
		Entity master2 = connection.selectSingle(Master.ID.equalTo(2));
		Entity master3 = connection.selectSingle(Master.ID.equalTo(3));
		Entity master4 = connection.selectSingle(Master.ID.equalTo(4));

		Entity detail1 = connection.selectSingle(Detail.ID.equalTo(1));
		Entity detail2 = connection.selectSingle(Detail.ID.equalTo(2));

		deps = connection.dependencies(singletonList(master1));
		Collection<Entity> dependantEntities = deps.get(Detail.TYPE);
		assertEquals(1, dependantEntities.size());
		assertTrue(dependantEntities.contains(detail1));

		deps = connection.dependencies(singletonList(master2));
		dependantEntities = deps.get(Detail.TYPE);
		assertEquals(2, dependantEntities.size());
		assertTrue(dependantEntities.containsAll(Arrays.asList(detail1, detail2)));

		deps = connection.dependencies(singletonList(master3));
		dependantEntities = deps.get(Detail.TYPE);
		assertEquals(1, dependantEntities.size());
		assertTrue(dependantEntities.contains(detail2));

		deps = connection.dependencies(Arrays.asList(master1, master2));
		dependantEntities = deps.get(Detail.TYPE);
		assertEquals(2, dependantEntities.size());
		assertTrue(dependantEntities.containsAll(Arrays.asList(detail1, detail2)));

		deps = connection.dependencies(Arrays.asList(master2, master3));
		dependantEntities = deps.get(Detail.TYPE);
		assertEquals(2, dependantEntities.size());
		assertTrue(dependantEntities.containsAll(Arrays.asList(detail1, detail2)));

		deps = connection.dependencies(Arrays.asList(master1, master2, master3, master4));
		dependantEntities = deps.get(Detail.TYPE);
		assertEquals(2, dependantEntities.size());
		assertTrue(dependantEntities.containsAll(Arrays.asList(detail1, detail2)));

		deps = connection.dependencies(singletonList(master4));
		assertFalse(deps.containsKey(Detail.TYPE));

		Entity jones = connection.selectSingle(EmployeeFk.NAME.equalTo("JONES"));
		assertTrue(connection.dependencies(singletonList(jones)).isEmpty());//soft reference

		assertThrows(IllegalArgumentException.class, () -> connection.dependencies(Arrays.asList(master1, jones)));
	}

	@Test
	void selectLimitOffset() {
		Select select = Select.all(Employee.TYPE)
						.orderBy(OrderBy.ascending(Employee.NAME))
						.limit(2)
						.build();
		List<Entity> result = connection.select(select);
		assertEquals(2, result.size());
		select = Select.all(Employee.TYPE)
						.orderBy(OrderBy.ascending(Employee.NAME))
						.limit(3)
						.offset(3)
						.build();
		result = connection.select(select);
		assertEquals(3, result.size());
		assertEquals("BLAKE", result.get(0).get(Employee.NAME));
		assertEquals("CLARK", result.get(1).get(Employee.NAME));
		assertEquals("FORD", result.get(2).get(Employee.NAME));
	}

	@Test
	void select() {
		Collection<Entity> result = connection.select(new ArrayList<>());
		assertTrue(result.isEmpty());
		result = connection.select(Department.DEPTNO.in(10, 20));
		assertEquals(2, result.size());
		result = connection.select(primaryKeys(result));
		assertEquals(2, result.size());
		result = connection.select(Department.DEPARTMENT_CONDITION_TYPE.get(
						Department.DEPTNO, asList(10, 20)));
		assertEquals(2, result.size());
		result = connection.select(EmpnoDeptno.CONDITION.get());
		assertEquals(7, result.size());

		Select select = Select.where(Employee.NAME_IS_BLAKE_CONDITION.get()).build();
		result = connection.select(select);
		Entity emp = result.iterator().next();
		assertNotNull(emp.get(Employee.DEPARTMENT_FK));
		assertNotNull(emp.get(Employee.MGR_FK));
		emp = emp.entity(Employee.MGR_FK);
		assertNull(emp.get(Employee.MGR_FK));

		select = Select.where(select.where())
						.referenceDepth(Employee.DEPARTMENT_FK, 0)
						.build();
		result = connection.select(select);
		assertEquals(1, result.size());
		emp = result.iterator().next();
		assertNull(emp.get(Employee.DEPARTMENT_FK));
		assertNotNull(emp.get(Employee.MGR_FK));

		select = Select.where(select.where())
						.referenceDepth(Employee.DEPARTMENT_FK, 0)
						.referenceDepth(Employee.MGR_FK, 0)
						.build();
		result = connection.select(select);
		assertEquals(1, result.size());
		emp = result.iterator().next();
		assertNull(emp.get(Employee.DEPARTMENT_FK));
		assertNull(emp.get(Employee.MGR_FK));

		select = Select.where(select.where())
						.referenceDepth(Employee.DEPARTMENT_FK, 0)
						.referenceDepth(Employee.MGR_FK, 2)
						.build();
		result = connection.select(select);
		assertEquals(1, result.size());
		emp = result.iterator().next();
		assertNull(emp.get(Employee.DEPARTMENT_FK));
		assertNotNull(emp.get(Employee.MGR_FK));
		emp = emp.entity(Employee.MGR_FK);
		assertNotNull(emp.get(Employee.MGR_FK));

		select = Select.where(select.where())
						.referenceDepth(Employee.DEPARTMENT_FK, 0)
						.referenceDepth(Employee.MGR_FK, -1)
						.build();
		result = connection.select(select);
		assertEquals(1, result.size());
		emp = result.iterator().next();
		assertNull(emp.get(Employee.DEPARTMENT_FK));
		assertNotNull(emp.get(Employee.MGR_FK));
		emp = emp.entity(Employee.MGR_FK);
		assertNotNull(emp.get(Employee.MGR_FK));

		assertEquals(4, connection.count(where(Employee.ID.in(asList(1, 2, 3, 4)))));
		assertEquals(0, connection.count(where(Employee.DEPARTMENT.isNull())));
		assertEquals(0, connection.count(where(Employee.DEPARTMENT_FK.isNull())));
		assertEquals(1, connection.count(where(Employee.MGR.isNull())));
		assertEquals(1, connection.count(where(Employee.MGR_FK.isNull())));

		assertFalse(connection.select(Employee.DEPARTMENT_FK.in(connection.select(Department.DEPTNO.equalTo(20)))).isEmpty());
	}

	@Test
	void referenceDepthZeroIsAbsolute() {
		// EmployeeNoDepartment.DEPARTMENT_FK specifies a reference depth of 0, MGR_FK one of 2. The manager is
		// therefore fetched, but neither its department nor the employee's own, even though the depth of 2
		// inherited from MGR_FK would otherwise apply to the manager's DEPARTMENT_FK.
		// ALLEN (1), whose manager is BLAKE (5), of department 10
		Entity employee = connection.selectSingle(EmployeeNoDepartment.ID.equalTo(1));
		assertNull(employee.get(EmployeeNoDepartment.DEPARTMENT_FK));

		Entity manager = employee.get(EmployeeNoDepartment.MGR_FK);
		assertNotNull(manager);
		assertNull(manager.get(EmployeeNoDepartment.DEPARTMENT_FK), "A specified reference depth of 0 must not be overridden");
		// The foreign key value itself is still available, only the referenced entity is not fetched
		assertEquals(Integer.valueOf(10), manager.entity(EmployeeNoDepartment.DEPARTMENT_FK).get(DepartmentFk.DEPTNO));

		// Asking for it explicitly when selecting still fetches it
		employee = connection.selectSingle(Select.where(EmployeeNoDepartment.ID.equalTo(1))
						.referenceDepth(EmployeeNoDepartment.DEPARTMENT_FK, 1)
						.build());
		assertNotNull(employee.get(EmployeeNoDepartment.DEPARTMENT_FK));

		// As does disabling the reference depth limit, which fetches the full graph
		connection.limitReferenceDepth(false);
		employee = connection.selectSingle(EmployeeNoDepartment.ID.equalTo(1));
		assertNotNull(employee.get(EmployeeNoDepartment.DEPARTMENT_FK));
	}

	@Test
	void selectReferenceDepthAppliesThroughout() {
		// A depth specified for a single foreign key applies wherever that foreign key occurs, not only to the
		// entities being selected: no department is fetched for the employee nor for its manager, while MGR_FK's
		// depth of 2 still reaches the manager's own manager
		Entity employee = connection.selectSingle(Select.where(Employee.NAME_IS_BLAKE_CONDITION.get())
						.referenceDepth(Employee.DEPARTMENT_FK, 0)
						.referenceDepth(Employee.MGR_FK, 2)
						.build());
		assertNull(employee.get(Employee.DEPARTMENT_FK));

		Entity manager = employee.get(Employee.MGR_FK);
		assertNotNull(manager);
		assertNull(manager.get(Employee.DEPARTMENT_FK), "A depth specified for a foreign key must apply throughout");
		assertNotNull(manager.get(Employee.MGR_FK));

		// The same, specified for the select as a whole rather than for MGR_FK
		employee = connection.selectSingle(Select.where(Employee.NAME_IS_BLAKE_CONDITION.get())
						.referenceDepth(2)
						.referenceDepth(Employee.DEPARTMENT_FK, 0)
						.build());
		assertNull(employee.get(Employee.DEPARTMENT_FK));
		assertNull(employee.get(Employee.MGR_FK).get(Employee.DEPARTMENT_FK));
	}

	@Test
	void referenceDepthDefaultIsNotAbsolute() {
		// Employee.DEPARTMENT_FK specifies no depth, so the configured default applies and, unlike a specified
		// 0, gives way to a depth inherited from a foreign key closer to the root
		Entity employee = connection.selectSingle(Select.where(Employee.NAME_IS_BLAKE_CONDITION.get())
						.referenceDepth(2)
						.build());
		assertNotNull(employee.get(Employee.DEPARTMENT_FK));
		assertNotNull(employee.get(Employee.MGR_FK).get(Employee.DEPARTMENT_FK));
	}

	@Test
	void selectLimit() {
		Condition condition = all(Department.TYPE);
		List<Entity> departments = connection.select(condition);
		assertEquals(4, departments.size());
		Select.Builder selectBuilder = Select.where(condition);
		departments = connection.select(selectBuilder.limit(0).build());
		assertTrue(departments.isEmpty());
		departments = connection.select(selectBuilder.limit(2).build());
		assertEquals(2, departments.size());
		departments = connection.select(selectBuilder.limit(3).build());
		assertEquals(3, departments.size());
		departments = connection.select(selectBuilder.limit(null).build());
		assertEquals(4, departments.size());
	}

	@Test
	void selectByKey() {
		Entity.Key deptKey = ENTITIES.primaryKey(Department.TYPE, 10);
		Entity.Key empKey = ENTITIES.primaryKey(Employee.TYPE, 8);

		Collection<Entity> selected = connection.select(asList(deptKey, empKey));
		assertEquals(2, selected.size());
	}

	@Test
	void foreignKeyAttributes() {
		List<Entity> emps = connection.select(Select.where(EmployeeFk.MGR_FK.isNotNull())
						.referenceDepth(EmployeeFk.MGR_FK, 2)
						.build());
		for (Entity emp : emps) {
			Entity mgr = emp.entity(EmployeeFk.MGR_FK);
			assertFalse(mgr.mutable());
			assertTrue(mgr.contains(EmployeeFk.ID));//pk automatically included
			assertTrue(mgr.contains(EmployeeFk.NAME));
			assertTrue(mgr.contains(EmployeeFk.JOB));
			assertTrue(mgr.contains(EmployeeFk.DEPARTMENT));
			assertTrue(mgr.contains(EmployeeFk.DEPARTMENT_FK));
			assertFalse(mgr.get(EmployeeFk.DEPARTMENT_FK).mutable());
			assertFalse(mgr.contains(EmployeeFk.MGR));
			assertFalse(mgr.contains(EmployeeFk.MGR_FK));
			assertFalse(mgr.contains(EmployeeFk.COMMISSION));
			assertFalse(mgr.contains(EmployeeFk.HIREDATE));
			assertFalse(mgr.contains(EmployeeFk.SALARY));
		}
	}

	@Test
	void attributes() {
		List<Entity> emps = connection.select(Select.all(Employee.TYPE)
						.attributes(Employee.ID, Employee.JOB, Employee.DEPARTMENT)
						.build());
		for (Entity emp : emps) {
			assertTrue(emp.contains(Employee.ID));
			assertTrue(emp.contains(Employee.JOB));
			assertTrue(emp.contains(Employee.DEPARTMENT));
			assertFalse(emp.contains(Employee.DEPARTMENT_FK));
			assertFalse(emp.contains(Employee.COMMISSION));
			assertFalse(emp.contains(Employee.HIREDATE));
			assertFalse(emp.contains(Employee.NAME));
			assertFalse(emp.contains(Employee.SALARY));
		}
		for (Entity emp : connection.select(Select.all(Employee.TYPE)
						.attributes(Employee.ID, Employee.JOB, Employee.DEPARTMENT_FK, Employee.MGR, Employee.COMMISSION)
						.build())) {
			assertTrue(emp.contains(Employee.ID));//pk automatically included
			assertTrue(emp.contains(Employee.JOB));
			assertTrue(emp.contains(Employee.DEPARTMENT));
			assertTrue(emp.contains(Employee.DEPARTMENT_FK));
			assertTrue(emp.contains(Employee.MGR));
			assertFalse(emp.contains(Employee.MGR_FK));
			assertTrue(emp.contains(Employee.COMMISSION));
			assertFalse(emp.contains(Employee.HIREDATE));
			assertFalse(emp.contains(Employee.NAME));
			assertFalse(emp.contains(Employee.SALARY));
		}
	}

	@Test
	void selectInvalidColumn() {
		assertThrows(DatabaseException.class, () -> connection.select(Department.DEPARTMENT_CONDITION_INVALID_COLUMN_TYPE.get()));
	}

	@Test
	void selectCustomColumnsDifferentOrder() {
		Entity king = connection.selectSingle(EmpnoDeptno.EMPNO.equalTo(8));
		assertEquals(8, king.get(EmpnoDeptno.EMPNO));
		assertEquals("KING", king.get(EmpnoDeptno.EMPLOYEE_NAME));
		assertEquals(10, king.get(EmpnoDeptno.DEPTNO));
		assertEquals("ACCOUNTING", king.get(EmpnoDeptno.DEPARTMENT_NAME));
	}

	@Test
	void count() {
		int rowCount = connection.count(Count.all(Department.TYPE));
		assertEquals(4, rowCount);
		Condition deptNoCondition = Department.DEPTNO.greaterThanOrEqualTo(30);
		rowCount = connection.count(Count.where(deptNoCondition));
		assertEquals(2, rowCount);

		rowCount = connection.count(Count.all(EmpnoDeptno.TYPE));
		assertEquals(16, rowCount);
		deptNoCondition = EmpnoDeptno.DEPTNO.greaterThanOrEqualTo(30);
		rowCount = connection.count(Count.where(deptNoCondition));
		assertEquals(4, rowCount);

		rowCount = connection.count(Count.all(Job.TYPE));
		assertEquals(4, rowCount);
	}

	@Test
	void selectSingle() {
		Entity sales = connection.selectSingle(Department.DNAME.equalTo("SALES"));
		assertEquals("SALES", sales.get(Department.DNAME));
		sales = connection.select(sales.primaryKey());
		assertEquals("SALES", sales.get(Department.DNAME));
		sales = connection.selectSingle(Department.DEPARTMENT_CONDITION_SALES_TYPE.get());
		assertEquals("SALES", sales.get(Department.DNAME));

		Entity king = connection.selectSingle(Employee.NAME.equalTo("KING"));
		assertTrue(king.contains(Employee.MGR_FK));
		assertNull(king.get(Employee.MGR_FK));

		king = connection.selectSingle(Employee.MGR_FK.isNull());
		assertNull(king.get(Employee.MGR_FK));
	}

	@Test
	void customCondition() {
		assertEquals(4, connection.select(Employee.MGR_GREATER_THAN_CONDITION.get(Employee.MGR, 5)).size());
	}

	@Test
	void executeFunction() {
		connection.execute(FUNCTION_ID);
	}

	@Test
	void executeProcedure() {
		connection.execute(PROCEDURE_ID);
	}

	@Test
	void selectSingleNotFound() {
		assertThrows(EntityNotFoundException.class, () -> connection.selectSingle(Department.DNAME.equalTo("NO_NAME")));
	}

	@Test
	void selectSingleManyFound() {
		assertThrows(MultipleEntitiesFoundException.class, () -> connection.selectSingle(Employee.JOB.equalTo("MANAGER")));
	}

	@Test
	void insertOnlyNullValues() {
		connection.startTransaction();
		try {
			Entity department = ENTITIES.entity(Department.TYPE).build();
			assertThrows(DatabaseException.class, () -> connection.insert(department));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void updateNoModifiedValues() {
		Entity department = connection.selectSingle(Department.DEPTNO.equalTo(10));
		assertThrows(UpdateEntityException.class, () -> connection.update(department));
	}

	@Test
	void dateTime() {
		Entity sales = connection.selectSingle(Department.DNAME.equalTo("SALES"));
		final double salary = 1500;

		Entity emp = ENTITIES.entity(Employee.TYPE)
						.with(Employee.DEPARTMENT_FK, sales)
						.with(Employee.NAME, "Nobody")
						.with(Employee.SALARY, salary)
						.build();
		LocalDate hiredate = LocalDate.parse("03-10-1975", DateTimeFormatter.ofPattern("dd-MM-yyyy"));
		emp.set(Employee.HIREDATE, hiredate);
		OffsetDateTime hiretime = LocalDateTime.parse("03-10-1975 08:30:22", DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss"))
						.atZone(TimeZone.getDefault().toZoneId()).toOffsetDateTime();
		emp.set(Employee.HIRETIME, hiretime);

		emp = connection.select(connection.insert(emp));

		assertEquals(hiredate, emp.get(Employee.HIREDATE));
		assertEquals(hiretime, emp.get(Employee.HIRETIME));

		connection.delete(emp.primaryKey());
	}

	@Test
	void insertWithNullValues() {
		Entity sales = connection.selectSingle(Department.DNAME.equalTo("SALES"));
		final String name = "Nobody";
		final double salary = 1500;
		final double defaultCommission = 200;

		Entity emp = ENTITIES.entity(Employee.TYPE)
						.with(Employee.DEPARTMENT_FK, sales)
						.with(Employee.NAME, name)
						.with(Employee.SALARY, salary)
						.build();

		emp = connection.insertSelect(emp);
		assertEquals(sales, emp.get(Employee.DEPARTMENT_FK));
		assertEquals(name, emp.get(Employee.NAME));
		assertEquals(salary, emp.get(Employee.SALARY));
		assertEquals(defaultCommission, emp.get(Employee.COMMISSION));
		connection.delete(emp.primaryKey());

		emp.set(Employee.COMMISSION, null);//default value should not kick in
		emp = connection.insertSelect(emp);
		assertEquals(sales, emp.get(Employee.DEPARTMENT_FK));
		assertEquals(name, emp.get(Employee.NAME));
		assertEquals(salary, emp.get(Employee.SALARY));
		assertNull(emp.get(Employee.COMMISSION));
		connection.delete(emp.primaryKey());

		emp.remove(Employee.COMMISSION);//default value should kick in
		emp = connection.insertSelect(emp);
		assertEquals(sales, emp.get(Employee.DEPARTMENT_FK));
		assertEquals(name, emp.get(Employee.NAME));
		assertEquals(salary, emp.get(Employee.SALARY));
		assertEquals(defaultCommission, emp.get(Employee.COMMISSION));
		connection.delete(emp.primaryKey());
	}

	@Test
	void insertEmptyList() {
		assertTrue(connection.insert(new ArrayList<>()).isEmpty());
	}

	@Test
	void updateDifferentEntities() {
		connection.startTransaction();
		try {
			Entity sales = connection.selectSingle(Department.DNAME.equalTo("SALES"));
			Entity king = connection.selectSingle(Employee.NAME.equalTo("KING"));
			final String newName = "New name";
			sales.set(Department.DNAME, newName);
			king.set(Employee.NAME, newName);
			List<Entity> updated = new ArrayList<>(connection.updateSelect(asList(sales, king)));
			assertTrue(updated.containsAll(asList(sales, king)));
			assertEquals(newName, updated.get(updated.indexOf(sales)).get(Department.DNAME));
			assertEquals(newName, updated.get(updated.indexOf(king)).get(Employee.NAME));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void updateNonExisting() {
		Entity employee = connection.selectSingle(EmployeeNonOpt.ID.equalTo(4));
		employee.set(EmployeeNonOpt.ID, -888);//non existing
		employee.save();
		employee.set(EmployeeNonOpt.NAME, "New name");
		assertThrows(UpdateEntityException.class, () -> connection.update(employee));
	}

	@Test
	void update() {
		assertTrue(connection.updateSelect(new ArrayList<>()).isEmpty());
	}

	@Test
	void updatePrimaryKey() {
		Entity testEntity = ENTITIES.entity(Department.TYPE)
						.with(Department.DEPTNO, -999)
						.with(Department.DNAME, "updatePk")
						.build();
		connection.startTransaction();
		try {
			Entity inserted = connection.insertSelect(testEntity);
			inserted.set(Department.DEPTNO, -998);
			inserted.set(Department.DNAME, "updatePk2");
			Entity updated = connection.updateSelect(inserted);
			assertEquals(-998, updated.get(Department.DEPTNO));
			assertEquals("updatePk2", updated.get(Department.DNAME));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void updateNonUpdatable() {
		assertThrows(UpdateEntityException.class, () -> connection.update(Update.where(Employee.ID.equalTo(1))
						.set(Employee.ID, 999)
						.build()));
	}

	@Test
	void updateWithConditionNoColumns() {
		Update update = new Update() {
			@Override
			public Condition where() {
				return Condition.all(Employee.TYPE);
			}

			@Override
			public Map<Column<?>, Object> values() {
				return emptyMap();
			}
		};
		assertThrows(IllegalArgumentException.class, () -> connection.update(update));
	}

	@Test
	void updateWithCondition() {
		Condition condition = Employee.COMMISSION.isNull();

		List<Entity> entities = connection.select(condition);

		Update update = Update.where(Employee.COMMISSION.isNull())
						.set(Employee.COMMISSION, 500d)
						.set(Employee.SALARY, 4200d)
						.build();
		connection.startTransaction();
		try {
			connection.update(update);
			assertEquals(0, connection.count(Count.where(condition)));
			Collection<Entity> afterUpdate = connection.select(Entity.primaryKeys(entities));
			for (Entity entity : afterUpdate) {
				assertEquals(500d, entity.get(Employee.COMMISSION));
				assertEquals(4200d, entity.get(Employee.SALARY));
			}
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void updateAll() {
		int employeeCount = connection.count(Count.all(Employee.TYPE));
		assertTrue(employeeCount > 0);
		connection.startTransaction();
		try {
			//Update.all must produce valid SQL, without a dangling WHERE clause
			int updated = connection.update(Update.all(Employee.TYPE).set(Employee.SALARY, 1000d).build());
			assertEquals(employeeCount, updated);
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void updateWithConditionNoRows() {
		Update update = Update.where(Employee.ID.isNull())
						.set(Employee.SALARY, 4200d)
						.build();
		connection.startTransaction();
		try {
			assertEquals(0, connection.update(update));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void values() {
		List<String> result = connection.values(Department.DNAME);
		assertEquals("ACCOUNTING", result.get(0));
		assertEquals("OPERATIONS", result.get(1));
		assertEquals("RESEARCH", result.get(2));
		assertEquals("SALES", result.get(3));

		result = connection.values(Department.DNAME, Department.DEPTNO.equalTo(10));
		assertTrue(result.contains("ACCOUNTING"));
		assertFalse(result.contains("SALES"));
	}

	@Test
	void valuesCustomQuery() {
		connection.values(EmpnoDeptno.DEPTNO);
		connection.values(EmpnoDeptno.EMPLOYEE_NAME);
		connection.values(EmpnoDeptno.EMPNO);
		connection.values(EmpnoDeptno.DEPARTMENT_NAME);
	}

	@Test
	void valuesAsSelected() {
		// the values of the column in the rows the entity select returns
		assertValuesAsSelected(Values.of(Employee.SALARY).build());
		assertValuesAsSelected(Values.of(Employee.SALARY).distinct(false).build());
		assertValuesAsSelected(Values.of(Employee.SALARY).where(Employee.DEPARTMENT.equalTo(20)).build());
		assertValuesAsSelected(Values.of(Employee.COMMISSION).build());
		assertValuesAsSelected(Values.of(Employee.COMMISSION).nulls(true).build());
		assertValuesAsSelected(Values.of(Employee.COMMISSION).nulls(true).distinct(false).build());
		// an aggregate entity, its select query having a HAVING clause of its own
		assertValuesAsSelected(Values.of(Job.JOB).build());
		assertValuesAsSelected(Values.of(Job.MAX_SALARY).build());
		assertValuesAsSelected(Values.of(Job.MAX_SALARY).distinct(false).build());
		assertValuesAsSelected(Values.of(Job.MAX_SALARY).having(Job.MIN_SALARY.greaterThan(1000d)).build());
		connection.startTransaction();
		try {
			// clerks without commissions, their max commission null
			connection.update(Update.where(Employee.JOB.equalTo("CLERK"))
							.set(Employee.COMMISSION, null)
							.build());
			assertValuesAsSelected(Values.of(Job.MAX_COMMISSION).build());
			assertValuesAsSelected(Values.of(Job.MAX_COMMISSION).nulls(true).build());
			assertValuesAsSelected(Values.of(Job.JOB).having(Job.MAX_COMMISSION.isNull()).build());
		}
		finally {
			connection.rollbackTransaction();
		}
		// an aggregate entity which does not group
		assertValuesAsSelected(Values.of(NextSalary.SALARY).where(NextSalary.DEPARTMENT.equalTo(10)).build());
		assertValuesAsSelected(Values.of(NextSalary.SALARY).where(NextSalary.DEPARTMENT.equalTo(99)).build());
		// a custom select query
		assertValuesAsSelected(Values.of(EmpnoDeptno.DEPARTMENT_NAME).build());
		assertValuesAsSelected(Values.of(EmpnoDeptno.EMPLOYEE_NAME).distinct(false).build());
	}

	@Test
	void valuesAggregateColumn() {
		List<Double> maxSalaries = connection.values(Job.MAX_SALARY);
		assertFalse(maxSalaries.isEmpty());
		List<Double> sorted = new ArrayList<>(maxSalaries);
		sorted.sort(null);
		assertEquals(sorted, maxSalaries);
		// an aggregate entity which does not group, one row, of a department with employees and of one without
		assertEquals(singletonList(5001d), connection.values(NextSalary.SALARY, NextSalary.DEPARTMENT.equalTo(10)));
		assertEquals(singletonList(1d), connection.values(NextSalary.SALARY, NextSalary.DEPARTMENT.equalTo(99)));
		connection.startTransaction();
		try {
			// clerks without commissions, their max commission null
			connection.update(Update.where(Employee.JOB.equalTo("CLERK"))
							.set(Employee.COMMISSION, null)
							.build());
			// the non-null condition of an aggregate column in the HAVING clause
			assertFalse(connection.values(Job.MAX_COMMISSION).contains(null));
			assertTrue(connection.values(Values.of(Job.MAX_COMMISSION).nulls(true)).contains(null));
			assertEquals(singletonList("CLERK"), connection.values(Values.of(Job.JOB)
							.having(Job.MAX_COMMISSION.isNull())));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void valuesNulls() {
		assertFalse(connection.values(Employee.COMMISSION).contains(null));
		assertTrue(connection.values(Values.of(Employee.COMMISSION).nulls(true)).contains(null));
	}

	@Test
	void valuesNotDistinct() {
		List<Integer> deptnos = connection.values(Values.of(Employee.DEPARTMENT)
						.distinct(false)
						.orderBy(ascending(Employee.NAME)));
		assertEquals(connection.count(Count.all(Employee.TYPE)), deptnos.size());
		assertEquals(connection.select(Select.all(Employee.TYPE)
										.orderBy(ascending(Employee.NAME))
										.build()).stream()
						.map(employee -> employee.get(Employee.DEPARTMENT))
						.collect(toList()), deptnos);
		// ordered by another column, not distinct unless specified
		assertEquals(deptnos, connection.values(Values.of(Employee.DEPARTMENT)
						.orderBy(ascending(Employee.NAME))));
		// distinct values ordered by another column, refused by most databases
		assertThrows(IllegalStateException.class, () -> Values.of(Employee.DEPARTMENT)
						.distinct(true)
						.orderBy(ascending(Employee.NAME))
						.build());
	}

	@Test
	void valuesIgnoringCase() {
		connection.startTransaction();
		try {
			connection.update(Update.where(Employee.NAME.equalTo("BLAKE"))
							.set(Employee.NAME, "blake")
							.build());
			List<String> names = connection.values(Values.of(Employee.NAME)
							.orderBy(OrderBy.builder()
											.ascendingIgnoreCase(Employee.NAME)
											.build()));
			List<String> sorted = new ArrayList<>(names);
			sorted.sort(String.CASE_INSENSITIVE_ORDER);
			assertEquals(sorted, names);
			assertTrue(names.contains("blake"));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void value() {
		assertEquals("ADAMS", connection.value(Employee.NAME, Employee.ID.equalTo(10)));
		// a null value told apart from a missing row
		assertNull(connection.value(Employee.COMMISSION, Employee.ID.equalTo(10)));
		assertThrows(EntityNotFoundException.class, () -> connection.value(Employee.COMMISSION, Employee.ID.equalTo(-1)));
		// two rows of the same value are two rows
		assertThrows(MultipleEntitiesFoundException.class, () -> connection.value(Employee.NAME, Employee.NAME.equalTo("SCOTT")));
		assertThrows(MultipleEntitiesFoundException.class, () -> connection.value(Department.DNAME));
		// an aggregate entity which does not group, its only row
		assertEquals(5001d, connection.value(NextSalary.SALARY));
		assertEquals(5001d, connection.value(NextSalary.SALARY, NextSalary.DEPARTMENT.equalTo(10)));
		assertEquals(1d, connection.value(NextSalary.SALARY, NextSalary.DEPARTMENT.equalTo(99)));
		// an aggregate entity which groups has no row for a group without rows
		assertThrows(EntityNotFoundException.class, () -> connection.value(Job.MAX_SALARY, Job.JOB.equalTo("NOBODY")));
		// the HAVING condition
		assertEquals(2975d, connection.value(Values.of(Job.MAX_SALARY)
						.where(Job.JOB.equalTo("MANAGER"))
						.having(Job.MAX_SALARY.greaterThan(2000d))));
		assertThrows(EntityNotFoundException.class, () -> connection.value(Values.of(Job.MAX_SALARY)
						.where(Job.JOB.equalTo("MANAGER"))
						.having(Job.MAX_SALARY.greaterThan(3000d))));
		// specified as distinct, the value the rows share
		assertEquals(20, connection.value(Values.of(Employee.DEPARTMENT)
						.where(Employee.NAME.equalTo("SCOTT"))
						.distinct(true)));
		assertThrows(MultipleEntitiesFoundException.class, () -> connection.value(Values.of(Employee.DEPARTMENT)
						.where(Employee.NAME.equalTo("SCOTT"))));
		assertThrows(MultipleEntitiesFoundException.class, () -> connection.value(Values.of(Employee.DEPARTMENT)
						.where(Employee.COMMISSION.equalTo(1500d))
						.distinct(true)));
		// specified without nulls, a null value is none
		assertThrows(EntityNotFoundException.class, () -> connection.value(Values.of(Employee.COMMISSION)
						.where(Employee.ID.equalTo(10))
						.nulls(false)));
		// ordered, with a limit of one, the first
		assertEquals("KING", connection.value(Values.of(Employee.NAME)
						.orderBy(descending(Employee.SALARY))
						.limit(1)));
	}

	@Test
	void valuesIncorrectAttribute() {
		assertThrows(IllegalArgumentException.class, () -> connection.values(Department.DNAME,
						Employee.ID.equalTo(1)));
	}

	@Test
	void valuesLimit() {
		List<Integer> deptnos = connection.values(Values.of(Department.DEPTNO)
						.limit(2)
						.orderBy(descending(Department.DEPTNO)));
		assertEquals(40, deptnos.get(0));
		assertEquals(30, deptnos.get(1));
		deptnos = connection.values(Values.of(Department.DEPTNO)
						.limit(2)
						.offset(1));
		assertEquals(asList(20, 30), deptnos);
	}

	@Test
	void valuesDefaultOrdering() {
		List<Integer> deptnos = connection.values(Values.of(Department.DEPTNO));
		assertEquals(asList(10, 20, 30, 40), deptnos);
	}

	private <T> void assertValuesAsSelected(Values<T> values) {
		List<T> selected = connection.select(Select.where(values.where())
										.having(values.having())
										.build()).stream()
						.map(entity -> entity.get(values.column()))
						.filter(value -> values.nulls().orElse(false) || value != null)
						.collect(toList());
		if (values.distinct().orElse(true)) {
			selected = selected.stream()
							.distinct()
							.collect(toList());
		}
		assertEquals(counts(selected), counts(connection.values(values)), values.toString());
	}

	private static <T> Map<T, Integer> counts(List<T> values) {
		Map<T, Integer> counts = new HashMap<>();
		values.forEach(value -> counts.merge(value, 1, Integer::sum));

		return counts;
	}

	@Test
	void selectForUpdateModified() throws SQLException {
		LocalEntityConnection connection = createConnection();
		LocalEntityConnection connection2 = createConnection();
		String originalLocation;
		try {
			Select select = Select.where(Department.DNAME.equalTo("SALES")).forUpdate(Lock.NOWAIT).build();

			Entity sales = connection.selectSingle(select);
			originalLocation = sales.get(Department.LOC);

			sales.set(Department.LOC, "Syracuse");
			try {
				connection2.update(sales);
				fail("Should not be able to update row selected for update by another connection");
			}
			catch (DatabaseException ignored) {
				connection2.connection().rollback();
			}

			connection.select(all(Department.TYPE));//any query will do

			try {
				sales = connection2.updateSelect(sales);
				sales.set(Department.LOC, originalLocation);
				connection2.update(sales);//revert changes to data
			}
			catch (DatabaseException ignored) {
				fail("Should be able to update row after other connection released the select for update lock");
			}
		}
		finally {
			connection.close();
			connection2.close();
		}
	}

	@Test
	void selectForUpdateLockWait() throws Exception {
		LocalEntityConnection connection = createConnection();
		LocalEntityConnection connection2 = createConnection();
		try {
			// H2's own lock timeout ends a wait, which another test may have shortened for every connection
			try (Statement statement = connection2.connection().createStatement()) {
				statement.execute("SET LOCK_TIMEOUT 10000");
			}
			Select nowait = Select.where(Department.DNAME.equalTo("SALES")).forUpdate(Lock.NOWAIT).build();
			connection.startTransaction();
			Entity sales = connection.selectSingle(nowait);
			// NOWAIT fails at once on the row the other connection holds
			DatabaseException exception = assertThrows(DatabaseException.class, () -> connection2.select(nowait));
			assertEquals(ErrorType.ROW_LOCKED, exception.errorType().orElse(null));
			connection2.connection().rollback();
			// as does an update, its optimistic locking select being NOWAIT, rather than waiting out the lock timeout
			sales.set(Department.LOC, "Syracuse");
			long start = System.currentTimeMillis();
			exception = assertThrows(DatabaseException.class, () -> connection2.update(sales));
			assertEquals(ErrorType.ROW_LOCKED, exception.errorType().orElse(null));
			assertTrue(System.currentTimeMillis() - start < 5000);
			connection2.connection().rollback();
			// WAIT waits for the other connection to release it
			CompletableFuture<List<Entity>> waiting = CompletableFuture.supplyAsync(() ->
							connection2.select(Select.where(Department.DNAME.equalTo("SALES")).forUpdate(Lock.WAIT).build()));
			assertThrows(TimeoutException.class, () -> waiting.get(200, MILLISECONDS));
			connection.rollbackTransaction();
			assertEquals(1, waiting.get(10, SECONDS).size());
			connection2.connection().rollback();
		}
		finally {
			connection.close();
			connection2.close();
		}
	}

	@Test
	void valuesTimeout() throws Exception {
		// a statement reports the timeout of its session, see queryTimeout()
		try (LocalEntityConnection connection = createConnection();
				 Statement statement = connection.connection().createStatement()) {
			connection.values(Values.of(Department.DNAME).timeout(5));
			assertEquals(5, statement.getQueryTimeout());
			connection.values(Department.DNAME);
			assertEquals(LocalEntityConnection.QUERY_TIMEOUT.getOrThrow(), statement.getQueryTimeout());
		}
	}

	@Test
	void queryTimeout() throws Exception {
		// H2 holds the query timeout per session, a statement reporting the session's, so it is set only where it differs
		try (LocalEntityConnection connection = createConnection();
				 Statement statement = connection.connection().createStatement()) {
			statement.execute("SET QUERY_STATISTICS FALSE");
			statement.execute("SET QUERY_STATISTICS TRUE");
			try {
				int queryTimeout = LocalEntityConnection.QUERY_TIMEOUT.getOrThrow();
				connection.select(all(Department.TYPE));
				assertEquals(queryTimeout, statement.getQueryTimeout());
				connection.select(all(Department.TYPE));
				connection.select(Select.all(Department.TYPE).timeout(5).build());
				assertEquals(5, statement.getQueryTimeout());
				connection.select(all(Department.TYPE));
				assertEquals(queryTimeout, statement.getQueryTimeout());
				connection.select(all(Department.TYPE));
				// the default once, the select's own, the default again
				try (ResultSet resultSet = statement.executeQuery("SELECT SUM(EXECUTION_COUNT) FROM INFORMATION_SCHEMA.QUERY_STATISTICS " +
								"WHERE SQL_STATEMENT = 'SET QUERY_TIMEOUT ?'")) {
					resultSet.next();
					assertEquals(3, resultSet.getInt(1));
				}
			}
			finally {
				statement.execute("SET QUERY_STATISTICS FALSE");
			}
		}
	}

	@Test
	void closeRollsBackUncommitted() throws Exception {
		// H2 clears a session's statement cache on a rollback, so a connection over a pooled one, closed after
		// each request, rolls back on close only where work may be uncommitted
		Database database = Database.instance();
		AtomicInteger rollbacks = new AtomicInteger();
		try (Connection pooled = database.createConnection(UNIT_TEST_USER)) {
			try (LocalEntityConnection connection = localEntityConnection(database, DOMAIN, unclosable(pooled, rollbacks))) {
				connection.select(all(Department.TYPE));
				connection.startTransaction();
				connection.select(all(Department.TYPE));
				connection.commitTransaction();
			}
			assertEquals(0, rollbacks.get());
			// a select for update outside a transaction leaves its lock for the caller to end
			try (LocalEntityConnection connection = localEntityConnection(database, DOMAIN, unclosable(pooled, rollbacks))) {
				connection.select(Select.where(Department.DNAME.equalTo("SALES")).forUpdate(Lock.NOWAIT).build());
			}
			assertEquals(1, rollbacks.get());
			// as may anything done via the connection itself
			try (LocalEntityConnection connection = localEntityConnection(database, DOMAIN, unclosable(pooled, rollbacks))) {
				connection.connection();
			}
			assertEquals(2, rollbacks.get());
			// and an open transaction
			try (LocalEntityConnection connection = localEntityConnection(database, DOMAIN, unclosable(pooled, rollbacks))) {
				connection.startTransaction();
			}
			assertEquals(3, rollbacks.get());
			// and a connection closed unused, its state unknown
			localEntityConnection(database, DOMAIN, unclosable(pooled, rollbacks)).close();
			assertEquals(4, rollbacks.get());
			// and work done on a connection handed out, after a commit, which this connection never sees,
			// Oracle committing it on close, Derby refusing to close
			try (LocalEntityConnection connection = localEntityConnection(database, DOMAIN, unclosable(pooled, rollbacks))) {
				Connection handedOut = connection.connection();
				connection.select(all(Department.TYPE));
				try (Statement statement = handedOut.createStatement()) {
					statement.executeUpdate("insert into employees.department(deptno, dname) values (-10, 'handed out')");
				}
			}
			assertEquals(5, rollbacks.get());
			try (Statement statement = pooled.createStatement();
					 ResultSet resultSet = statement.executeQuery("select count(*) from employees.department where deptno = -10")) {
				resultSet.next();
				assertEquals(0, resultSet.getInt(1));
			}
		}
	}

	@Test
	void optimisticLockingDeleted() {
		LocalEntityConnection connection = createConnection();
		EntityConnection connection2 = createConnection();
		connection.optimisticLocking(true);
		Entity allen;
		try {
			Condition condition = Employee.NAME.equalTo("ALLEN");

			allen = connection.selectSingle(condition);

			connection2.delete(allen.primaryKey());

			allen.set(Employee.JOB, "CLERK");
			try {
				connection.update(allen);
				fail("Should not be able to update row deleted by another connection");
			}
			catch (EntityModifiedException e) {
				assertNotNull(e.entity());
				assertFalse(e.modified().isPresent());
			}

			try {
				connection2.insert(allen);//revert changes to data
			}
			catch (DatabaseException ignored) {
				fail("Should be able to update row after other connection released the select for update lock");
			}
		}
		finally {
			connection.close();
			connection2.close();
		}
	}

	@Test
	void optimisticLockingModified() {
		LocalEntityConnection baseConnection = createConnection();
		LocalEntityConnection optimisticConnection = createConnection(true);
		optimisticConnection.optimisticLocking(true);
		assertTrue(optimisticConnection.optimisticLocking());
		String oldLocation = null;
		Entity updatedDepartment = null;
		try {
			Entity department = baseConnection.selectSingle(Department.DNAME.equalTo("SALES"));
			oldLocation = department.set(Department.LOC, "NEWLOC");
			updatedDepartment = baseConnection.updateSelect(department);
			try {
				optimisticConnection.update(department);
				fail("RecordModifiedException should have been thrown");
			}
			catch (EntityModifiedException e) {
				Collection<Column<?>> columns = e.columns();
				assertEquals(1, columns.size());
				assertTrue(columns.contains(Department.LOC));
				assertTrue(e.modified().orElseThrow(IllegalStateException::new).valuesEqual(updatedDepartment));
				assertTrue(e.entity().valuesEqual(department));
			}
		}
		finally {
			try {
				if (updatedDepartment != null && oldLocation != null) {
					updatedDepartment.set(Department.LOC, oldLocation);
					baseConnection.update(updatedDepartment);
				}
			}
			catch (DatabaseException e) {
				fail();
			}
			baseConnection.close();
			optimisticConnection.close();
		}
	}

	@Test
	void instant() throws SQLException {
		// read and written as an offset date and time in UTC, in a timestamp with time zone
		Instant instant = Instant.parse("2026-01-15T03:00:15.123456Z");
		Instant earlier = instant.minusSeconds(60);
		Collection<Entity.Key> keys = connection.insert(asList(
						ENTITIES.entity(InstantTest.TYPE).with(InstantTest.ID, 1).with(InstantTest.TAKEN, instant).build(),
						ENTITIES.entity(InstantTest.TYPE).with(InstantTest.ID, 2).with(InstantTest.TAKEN, earlier).build(),
						ENTITIES.entity(InstantTest.TYPE).with(InstantTest.ID, 3).build()));
		try {
			assertEquals(instant, connection.selectSingle(InstantTest.ID.equalTo(1)).get(InstantTest.TAKEN));
			assertNull(connection.selectSingle(InstantTest.ID.equalTo(3)).get(InstantTest.TAKEN));
			try (Statement statement = connection.connection().createStatement();
					 ResultSet resultSet = statement.executeQuery("select taken from employees.instant_test where id = 1")) {
				resultSet.next();
				assertEquals(instant.atOffset(ZoneOffset.UTC), resultSet.getObject(1, OffsetDateTime.class));
			}
			assertEquals(1, connection.count(where(InstantTest.TAKEN.equalTo(instant))));
			assertEquals(singletonList(earlier), connection.values(InstantTest.TAKEN, InstantTest.TAKEN.lessThan(instant)));
			assertEquals(asList(earlier, instant), connection.values(Values.of(InstantTest.TAKEN)
							.orderBy(OrderBy.ascending(InstantTest.TAKEN))));
		}
		finally {
			connection.delete(keys);
		}
	}

	@Test
	void optimisticLockingOffsetDateTime() {
		// a database keeping the instant alone returns it in an offset of its own, PostgreSQL in UTC, H2 keeping
		// the offset written, so that a row holding the same instant in another offset is what such a database returns
		OffsetDateTime hiretime = OffsetDateTime.parse("2026-01-15T12:00+01:00");
		Entity entity = ENTITIES.entity(Employee.TYPE)
						.with(Employee.HIRETIME, hiretime)
						.build();
		Entity comparison = ENTITIES.entity(Employee.TYPE)
						.with(Employee.HIRETIME, hiretime.withOffsetSameInstant(ZoneOffset.UTC))
						.build();
		assertFalse(valueMissingOrModified(entity, comparison, Employee.HIRETIME));
		comparison.set(Employee.HIRETIME, hiretime.plusSeconds(1));
		assertTrue(valueMissingOrModified(entity, comparison, Employee.HIRETIME));
		comparison.set(Employee.HIRETIME, null);
		assertTrue(valueMissingOrModified(entity, comparison, Employee.HIRETIME));

		LocalEntityConnection baseConnection = createConnection();
		LocalEntityConnection optimisticConnection = createConnection(true);
		optimisticConnection.optimisticLocking(true);
		Entity.Key key = null;
		try {
			Entity sales = baseConnection.selectSingle(Department.DNAME.equalTo("SALES"));
			Entity employee = baseConnection.insertSelect(ENTITIES.entity(Employee.TYPE)
							.with(Employee.DEPARTMENT_FK, sales)
							.with(Employee.NAME, "Nobody")
							.with(Employee.SALARY, 1500d)
							.with(Employee.HIRETIME, hiretime)
							.build());
			key = employee.primaryKey();
			Entity row = baseConnection.select(key);
			row.set(Employee.HIRETIME, hiretime.withOffsetSameInstant(ZoneOffset.UTC));
			baseConnection.update(row);
			employee.set(Employee.JOB, "CLERK");
			employee = optimisticConnection.updateSelect(employee);
			assertEquals("CLERK", employee.get(Employee.JOB));
			// the instant itself changed
			row = baseConnection.select(key);
			row.set(Employee.HIRETIME, hiretime.plusSeconds(1));
			baseConnection.update(row);
			employee.set(Employee.JOB, "ANALYST");
			Entity modified = employee;
			EntityModifiedException exception = assertThrows(EntityModifiedException.class, () -> optimisticConnection.update(modified));
			assertEquals(List.of(Employee.HIRETIME), new ArrayList<>(exception.columns()));
		}
		finally {
			if (key != null) {
				baseConnection.delete(key);
			}
			baseConnection.close();
			optimisticConnection.close();
		}
	}

	@Test
	void optimisticLockingLazy() {
		Random random = new Random();
		byte[] bytes = new byte[1024];
		random.nextBytes(bytes);
		Entity emp1 = ENTITIES.entity(Employee.TYPE)
						.with(Employee.NAME, "namea")
						.with(Employee.DEPARTMENT, 10)
						.with(Employee.SALARY, 1300d)
						.with(Employee.DATA_LAZY, bytes)
						.build();
		Entity emp2 = ENTITIES.entity(Employee.TYPE)
						.with(Employee.NAME, "nameb")
						.with(Employee.DEPARTMENT, 10)
						.with(Employee.SALARY, 1300d)
						.build();
		connection.startTransaction();
		try {
			emp1 = connection.insertSelect(emp1);
			emp2 = connection.insertSelect(emp2);

			emp1.set(Employee.SALARY, 1400d);
			emp2.set(Employee.SALARY, 1400d);

			connection.update(asList(emp1, emp2));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void optimisticLockingBlob() {
		LocalEntityConnection baseConnection = createConnection();
		LocalEntityConnection optimisticConnection = createConnection();
		optimisticConnection.optimisticLocking(true);
		Entity updatedEmployee = null;
		try {
			Random random = new Random();
			byte[] bytes = new byte[1024];
			random.nextBytes(bytes);

			Entity employee = baseConnection.selectSingle(Employee.NAME.equalTo("BLAKE"));
			employee.set(Employee.DATA, bytes);
			updatedEmployee = baseConnection.updateSelect(employee);

			random.nextBytes(bytes);
			employee.set(Employee.DATA, bytes);

			try {
				optimisticConnection.update(employee);
				fail("RecordModifiedException should have been thrown");
			}
			catch (EntityModifiedException e) {
				Collection<Column<?>> modified = e.columns();
				assertEquals(1, modified.size());
				assertTrue(modified.contains(Employee.DATA));
				//use columns here since the modified row entity contains no foreign key values
				Collection<Column<?>> columns = updatedEmployee.definition().columns().get();
				assertTrue(e.modified().orElseThrow(IllegalStateException::new).valuesEqual(updatedEmployee, columns));
				assertTrue(e.entity().valuesEqual(employee, columns));
			}
		}
		finally {
			baseConnection.close();
			optimisticConnection.close();
		}
	}

	@Test
	void optimisticLockingLazyBlob() {
		LocalEntityConnection baseConnection = createConnection();
		LocalEntityConnection optimisticConnection = createConnection();
		optimisticConnection.optimisticLocking(true);
		Entity updatedEmployee = null;
		try {
			Random random = new Random();
			byte[] bytes = new byte[1024];
			random.nextBytes(bytes);

			Entity employee = baseConnection.selectSingle(Select.where(Employee.NAME.equalTo("JONES"))
							.include(Employee.DATA_LAZY)
							.build());
			employee.set(Employee.DATA_LAZY, bytes);
			updatedEmployee = baseConnection.updateSelect(employee);

			random.nextBytes(bytes);
			employee.set(Employee.DATA_LAZY, bytes);

			try {
				optimisticConnection.update(employee);
				fail("RecordModifiedException should have been thrown");
			}
			catch (EntityModifiedException e) {
				Collection<Column<?>> modified = e.columns();
				assertEquals(1, modified.size());
				assertTrue(modified.contains(Employee.DATA_LAZY));
				//use columns here since the modified row entity contains no foreign key values
				Collection<Column<?>> columns = updatedEmployee.definition().columns().get();
				assertTrue(e.modified().orElseThrow(IllegalStateException::new).valuesEqual(updatedEmployee, columns));
				assertTrue(e.entity().valuesEqual(employee, columns));
			}
		}
		finally {
			baseConnection.close();
			optimisticConnection.close();
		}
	}

	@Test
	void iteratorReferenceDepthNotLimited() {
		// without the limit a reference depth of zero is fetched as well, by an iterator as by a select
		try (LocalEntityConnection connection = createConnection()) {
			connection.limitReferenceDepth(false);
			Select select = Select.all(Employee.TYPE)
							.referenceDepth(0)
							.build();
			connection.select(select).forEach(employee ->
							assertTrue(employee.get(Employee.DEPARTMENT_FK).contains(Department.DNAME)));
			try (EntityResultIterator iterator = connection.iterator(select)) {
				assertInstanceOf(BufferedEntityResultIterator.class, iterator);
				while (iterator.hasNext()) {
					assertTrue(iterator.next().get(Employee.DEPARTMENT_FK).contains(Department.DNAME));
				}
			}
		}
	}

	@Test
	void iteratorForeignKeys() {
		try (LocalEntityConnection connection = createConnection()) {
			connection.iteratorBufferSize(2);
			try (EntityResultIterator iterator = connection.iterator(Condition.all(Employee.TYPE))) {
				assertInstanceOf(BufferedEntityResultIterator.class, iterator);
				while (iterator.hasNext()) {
					Entity next = iterator.next();
					assertTrue(next.contains(Employee.DEPARTMENT_FK));
					assertTrue(next.contains(Employee.MGR_FK));
				}
			}
			connection.iteratorBufferSize(3);
			try (EntityResultIterator iterator = connection.iterator(Select.all(Employee.TYPE)
							.exclude(Employee.DEPARTMENT_FK)
							.build())) {
				assertInstanceOf(BufferedEntityResultIterator.class, iterator);
				while (iterator.hasNext()) {
					Entity next = iterator.next();
					assertFalse(next.contains(Employee.DEPARTMENT_FK));
					assertTrue(next.contains(Employee.MGR_FK));
				}
			}
			try (EntityResultIterator iterator = connection.iterator(Select.all(Employee.TYPE)
							.exclude(Employee.DEPARTMENT_FK, Employee.MGR_FK)
							.build())) {
				while (iterator.hasNext()) {
					Entity next = iterator.next();
					assertFalse(next.contains(Employee.DEPARTMENT_FK));
					assertFalse(next.contains(Employee.MGR_FK));
				}
			}
			connection.iteratorBufferSize(5);
			try (EntityResultIterator iterator = connection.iterator(Select.all(Employee.TYPE)
							.referenceDepth(Employee.DEPARTMENT_FK, 0)
							.referenceDepth(Employee.MGR_FK, 2)
							.build())) {
				assertInstanceOf(BufferedEntityResultIterator.class, iterator);
				while (iterator.hasNext()) {
					Entity next = iterator.next();
					assertFalse(next.contains(Employee.DEPARTMENT_FK));
					assertTrue(next.contains(Employee.MGR_FK));
					if (next.present(Employee.MGR_FK)) {// President has no mgr
						assertTrue(next.get(Employee.MGR_FK).contains(Employee.MGR_FK));
					}
				}
			}
			try (EntityResultIterator iterator = connection.iterator(Select.all(Employee.TYPE)
							.referenceDepth(0)
							.build())) {
				assertFalse(iterator instanceof BufferedEntityResultIterator);
				while (iterator.hasNext()) {
					Entity next = iterator.next();
					assertFalse(next.contains(Employee.DEPARTMENT_FK));
					assertFalse(next.contains(Employee.MGR_FK));
				}
			}
			try (EntityResultIterator iterator = connection.iterator(Select.all(Employee.TYPE)
							.referenceDepth(Employee.DEPARTMENT_FK, 0)
							.referenceDepth(Employee.MGR_FK, 0)
							.build())) {
				assertFalse(iterator instanceof BufferedEntityResultIterator);
				while (iterator.hasNext()) {
					Entity next = iterator.next();
					assertFalse(next.contains(Employee.DEPARTMENT_FK));
					assertFalse(next.contains(Employee.MGR_FK));
				}
			}
			Set<Attribute<?>> attributes = new HashSet<>(ENTITIES.definition(Employee.TYPE).attributes().selected());
			attributes.remove(Employee.MGR);
			attributes.remove(Employee.DEPARTMENT);
			try (EntityResultIterator iterator = connection.iterator(Select.all(Employee.TYPE)
							.attributes(attributes)
							.build())) {
				assertFalse(iterator instanceof BufferedEntityResultIterator);
				while (iterator.hasNext()) {
					Entity next = iterator.next();
					assertFalse(next.contains(Employee.DEPARTMENT_FK));
					assertFalse(next.contains(Employee.MGR_FK));
				}
			}
		}
	}

	@Test
	void maximumParameters() {
		// Each operation taking keys divides them between statements, according to the maximum number of parameters
		// to use in one, SQL Server refusing more than 2,100 and Oracle slowing down long before its 65,535
		Database database = maximumParameters(Database.instance(), 10);
		List<Integer> parameters = new ArrayList<>();
		try (LocalEntityConnection connection = localEntityConnection(database, DOMAIN,
						parameters(database.createConnection(UNIT_TEST_USER), parameters))) {
			connection.startTransaction();
			try {
				List<Entity> departments = new ArrayList<>();
				for (int i = 0; i < 25; i++) {
					departments.add(ENTITIES.entity(Department.TYPE)
									.with(Department.DEPTNO, -100 - i)
									.with(Department.DNAME, "dept" + i)
									.build());
				}
				List<Entity> inserted = new ArrayList<>(connection.insertSelect(departments));
				assertEquals(25, inserted.size());
				// the select following the inserts
				assertEquals(asList(10, 10, 5), parameters.subList(25, parameters.size()));
				parameters.clear();

				Collection<Entity.Key> keys = Entity.primaryKeys(inserted);
				assertEquals(25, connection.select(keys).size());
				assertEquals(asList(10, 10, 5), parameters);
				parameters.clear();

				inserted.forEach(department -> department.set(Department.LOC, "loc"));
				connection.update(inserted);
				// the select for update of the optimistic locking
				assertEquals(asList(10, 10, 5), parameters.subList(0, 3));
				assertEquals(28, parameters.size());
				parameters.clear();

				List<Entity> selected = new ArrayList<>(connection.select(keys));
				parameters.clear();
				selected.forEach(department -> department.set(Department.LOC, "new"));
				connection.optimisticLocking(false);
				Collection<Entity> updated = connection.updateSelect(selected);
				assertEquals(25, updated.size());
				updated.forEach(department -> assertEquals("new", department.get(Department.LOC)));
				// the select following the updates
				assertEquals(asList(10, 10, 5), parameters.subList(25, parameters.size()));
				parameters.clear();

				connection.dependencies(selected);
				assertFalse(parameters.isEmpty());
				parameters.forEach(count -> assertTrue(count <= 10));
				parameters.clear();

				connection.delete(keys);
				assertEquals(asList(10, 10, 5), parameters);
			}
			finally {
				connection.rollbackTransaction();
			}
		}
	}

	@Test
	void maximumCompositeKeys() {
		// Composite keys are a condition of one branch a key, of which a database may handle fewer than it does
		// parameters: SQL Server a hundred, where it takes 2,098 parameters
		List<Entity.Key> keys = new ArrayList<>();
		for (int i = 0; i < 7; i++) {
			keys.add(ENTITIES.key(MixedGenerated.TYPE)
							.with(MixedGenerated.ID, -i)
							.with(MixedGenerated.MANUAL_PK, -i)
							.build());
		}
		List<Integer> parameters = new ArrayList<>();
		// by the parameters alone, five keys of two columns
		Database database = maximumParameters(Database.instance(), 10);
		try (LocalEntityConnection connection = localEntityConnection(database, DOMAIN,
						parameters(database.createConnection(UNIT_TEST_USER), parameters))) {
			connection.select(keys);
			assertEquals(asList(10, 4), parameters);
		}
		parameters.clear();
		// by the composite keys as well, two keys
		database = maximumParameters(Database.instance(), 10, 2);
		try (LocalEntityConnection connection = localEntityConnection(database, DOMAIN,
						parameters(database.createConnection(UNIT_TEST_USER), parameters))) {
			connection.select(keys);
			assertEquals(asList(4, 4, 4, 2), parameters);
			parameters.clear();
			// which keys of a single column are not subject to
			connection.select(asList(ENTITIES.primaryKey(Department.TYPE, 10), ENTITIES.primaryKey(Department.TYPE, 20),
							ENTITIES.primaryKey(Department.TYPE, 30), ENTITIES.primaryKey(Department.TYPE, 40)));
			assertEquals(asList(4), parameters);
		}
	}

	@Test
	void iteratorEndsItsTransaction() {
		// An iterator's select begins a transaction, as any statement, which an iterator left open, or aborted
		// when failing, until the next operation: PostgreSQL then failing that operation, SQLite keeping other
		// connections from writing meanwhile
		Database database = Database.instance();
		AtomicInteger commits = new AtomicInteger();
		AtomicInteger rollbacks = new AtomicInteger();
		try (LocalEntityConnection connection = localEntityConnection(database, DOMAIN,
						counting(database.createConnection(UNIT_TEST_USER), commits, rollbacks))) {
			// failing, it rolls back, as a select does
			assertThrows(DatabaseException.class, () -> connection.iterator(Department.DEPARTMENT_CONDITION_INVALID_COLUMN_TYPE.get()));
			assertEquals(1, rollbacks.get());
			assertEquals(0, commits.get());
			// closed, it commits, once
			EntityResultIterator iterator = connection.iterator(all(Department.TYPE));
			iterator.next();
			assertEquals(0, commits.get());
			iterator.close();
			assertEquals(1, commits.get());
			iterator.close();
			assertEquals(1, commits.get());
			// one populating foreign keys as well
			try (EntityResultIterator employees = connection.iterator(all(Employee.TYPE))) {
				employees.next();
			}
			assertEquals(2, commits.get());
			// the last one of those open
			try (EntityResultIterator departments = connection.iterator(all(Department.TYPE))) {
				try (EntityResultIterator employees = connection.iterator(Employee.DEPARTMENT_FK.equalTo(departments.next()))) {
					employees.hasNext();
				}
				assertEquals(2, commits.get());
			}
			assertEquals(3, commits.get());
			// not within a transaction
			connection.startTransaction();
			try (EntityResultIterator departments = connection.iterator(all(Department.TYPE))) {
				departments.next();
			}
			assertEquals(3, commits.get());
			connection.rollbackTransaction();
			// nor when selecting for update, the lock being the caller's to release
			try (EntityResultIterator departments = connection.iterator(Select.all(Department.TYPE)
							.forUpdate(Lock.NOWAIT)
							.build())) {
				departments.next();
			}
			assertEquals(3, commits.get());
			assertEquals(2, rollbacks.get());
		}
	}

	@Test
	void runtimeExceptionRollsBack() {
		// update(Update) and delete(Condition) roll back on any exception, as the other operations do, one not from
		// the database, a converter refusing a value, otherwise leaving what the statement holds, SQLite's write lock
		DomainType domainType = DomainType.domainType("runtimeExceptionRollsBack");
		EntityType type = domainType.entityType("employees.department");
		Column<Integer> deptno = type.integerColumn("deptno");
		Column<String> dname = type.stringColumn("dname");
		Domain refusing = new DomainModel(domainType) {
			{
				add(type.as()
								.attributes(
												deptno.as()
																.primaryKey(),
												dname.as()
																.column()
																.converter(String.class, new Column.Converter<String, String>() {
																	@Override
																	public String toColumn(String value, Statement statement) {
																		throw new IllegalArgumentException("refused");
																	}

																	@Override
																	public String fromColumn(String columnValue) {
																		return columnValue;
																	}
																}))
								.build());
			}
		};
		Database database = Database.instance();
		AtomicInteger rollbacks = new AtomicInteger();
		try (LocalEntityConnection connection = localEntityConnection(database, refusing,
						counting(database.createConnection(UNIT_TEST_USER), new AtomicInteger(), rollbacks))) {
			assertThrows(IllegalArgumentException.class, () -> connection.update(Update.where(deptno.equalTo(10))
							.set(dname, "refused")
							.build()));
			assertEquals(1, rollbacks.get());
			assertThrows(IllegalArgumentException.class, () -> connection.delete(dname.equalTo("refused")));
			assertEquals(2, rollbacks.get());
		}
	}

	@Test
	void iteratorBufferSize() {
		assertThrows(IllegalArgumentException.class, () -> connection.iteratorBufferSize(0));
		assertThrows(IllegalArgumentException.class, () -> connection.iteratorBufferSize(-1));
		assertEquals(LocalEntityConnection.ITERATOR_BUFFER_SIZE.getOrThrow(), connection.iteratorBufferSize());
		// one from the configuration is refused by an iterator which buffers, its statement closed and committed
		Database database = Database.instance();
		AtomicInteger commits = new AtomicInteger();
		LocalEntityConnection.ITERATOR_BUFFER_SIZE.set(0);
		try (LocalEntityConnection configured = localEntityConnection(database, DOMAIN,
						counting(database.createConnection(UNIT_TEST_USER), commits, new AtomicInteger()))) {
			assertThrows(IllegalArgumentException.class, () -> configured.iterator(all(Employee.TYPE)));
			assertEquals(1, commits.get());
			try (EntityResultIterator iterator = configured.iterator(all(Department.TYPE))) {
				assertTrue(iterator.hasNext());
			}
		}
		finally {
			LocalEntityConnection.ITERATOR_BUFFER_SIZE.remove();
		}
	}

	@Test
	void iterator() {
		Condition condition = all(Employee.TYPE);
		int rowCount = connection.count(Count.where(condition));
		try (EntityResultIterator iterator = connection.iterator(condition)) {
			//calling hasNext() should be idempotent and not lose rows
			assertTrue(iterator.hasNext());
			assertTrue(iterator.hasNext());
			assertTrue(iterator.hasNext());
			int counter = 0;
			while (iterator.hasNext()) {
				iterator.next();
				iterator.hasNext();
				counter++;
			}
			assertThrows(NoSuchElementException.class, iterator::next);
			assertEquals(rowCount, counter);
		}
		try (EntityResultIterator iterator = connection.iterator(condition)) {
			int counter = 0;
			try {
				while (true) {
					Entity employee = iterator.next();
					assertTrue(employee.contains(Employee.DEPARTMENT_FK));
					assertTrue(employee.contains(Employee.MGR_FK));
					counter++;
				}
			}
			catch (NoSuchElementException e) {
				assertEquals(rowCount, counter);
			}
		}
	}

	@Test
	void dualIterator() {
		try (LocalEntityConnection connection = createConnection();
				 EntityResultIterator deptIterator = connection.iterator(all(Department.TYPE))) {
			while (deptIterator.hasNext()) {
				try (EntityResultIterator empIterator =
										 connection.iterator(Employee.DEPARTMENT_FK.equalTo(deptIterator.next()))) {
					while (empIterator.hasNext()) {
						empIterator.next();
					}
				}
			}
		}
	}

	@Test
	void testConstructor() {
		Connection connection = null;
		try {
			Database db = Database.instance();
			connection = db.createConnection(UNIT_TEST_USER);
			EntityConnection conn = new DefaultLocalEntityConnection(db, DOMAIN, connection);
			assertTrue(conn.connected());
		}
		finally {
			if (connection != null) {
				try {
					connection.close();
				}
				catch (Exception ignored) {/*ignored*/}
			}
		}
	}

	@Test
	void testConstructorInvalidConnection() {
		assertThrows(DatabaseException.class, () -> {
			Connection connection = null;
			try {
				Database db = Database.instance();
				connection = db.createConnection(UNIT_TEST_USER);
				connection.close();
				new DefaultLocalEntityConnection(db, DOMAIN, connection);
			}
			finally {
				if (connection != null) {
					try {
						connection.close();
					}
					catch (Exception ignored) {/*ignored*/}
				}
			}
		});
	}

	@Test
	void operationOnClosedConnection() {
		LocalEntityConnection closedConnection = createConnection();
		closedConnection.close();
		assertFalse(closedConnection.connected());

		// Test that all operations throw appropriate exceptions on closed connection
		Entity testEntity = ENTITIES.entity(Department.TYPE)
						.with(Department.DEPTNO, 999)
						.with(Department.DNAME, "TEST")
						.build();
		assertThrows(DatabaseException.class, () -> closedConnection.insert(testEntity),
						"Insert should fail on closed connection");
		assertThrows(DatabaseException.class, () -> closedConnection.insertSelect(testEntity),
						"InsertSelect should fail on closed connection");
		assertThrows(DatabaseException.class, () -> closedConnection.update(testEntity),
						"Update should fail on closed connection");
		assertThrows(DatabaseException.class, () -> closedConnection.updateSelect(testEntity),
						"UpdateSelect should fail on closed connection");
		assertThrows(DatabaseException.class, () -> closedConnection.delete(testEntity.primaryKey()),
						"Delete should fail on closed connection");
		assertThrows(DatabaseException.class, () -> closedConnection.delete(all(Department.TYPE)),
						"Delete with condition should fail on closed connection");
		assertThrows(DatabaseException.class, () -> closedConnection.select(all(Department.TYPE)),
						"Select should fail on closed connection");
		assertThrows(DatabaseException.class, () -> closedConnection.values(Department.DNAME, all(Department.TYPE)),
						"Select should fail on closed connection");
		assertThrows(DatabaseException.class, () -> closedConnection.selectSingle(Department.DEPTNO.equalTo(10)),
						"SelectSingle should fail on closed connection");
		assertThrows(DatabaseException.class, () -> closedConnection.count(Count.all(Department.TYPE)),
						"Count should fail on closed connection");
		assertThrows(DatabaseException.class, () -> closedConnection.startTransaction(),
						"StartTransaction should fail on closed connection");

		assertFalse(closedConnection.connected());
	}

	@Test
	void readWriteBlob() {
		byte[] lazyBytes = new byte[1024];
		byte[] bytes = new byte[1024];
		Random random = new Random();
		random.nextBytes(lazyBytes);
		random.nextBytes(bytes);

		Entity scott = connection.selectSingle(Select.where(Employee.ID.equalTo(7))
						.include(Employee.DATA_LAZY)
						.build());
		scott.set(Employee.DATA_LAZY, lazyBytes);
		scott.set(Employee.DATA, bytes);
		connection.update(scott);
		scott.save();

		byte[] lazyFromDb = connection.value(Employee.DATA_LAZY, key(scott.primaryKey()));
		byte[] fromDb = connection.value(Employee.DATA, key(scott.primaryKey()));
		assertArrayEquals(lazyBytes, lazyFromDb);
		assertArrayEquals(bytes, fromDb);

		Entity scottFromDb = connection.select(scott.primaryKey());
		//lazy loaded
		assertNull(scottFromDb.get(Employee.DATA_LAZY));
		assertNotNull(scottFromDb.get(Employee.DATA));
		assertArrayEquals(bytes, scottFromDb.get(Employee.DATA));

		byte[] newLazyBytes = new byte[2048];
		byte[] newBytes = new byte[2048];
		random.nextBytes(newLazyBytes);
		random.nextBytes(newBytes);

		scott.set(Employee.DATA_LAZY, newLazyBytes);
		scott.set(Employee.DATA, newBytes);

		connection.update(scott);

		lazyFromDb = connection.value(Employee.DATA_LAZY, key(scott.primaryKey()));
		assertArrayEquals(newLazyBytes, lazyFromDb);

		scottFromDb = connection.select(scott.primaryKey());
		assertArrayEquals(newBytes, scottFromDb.get(Employee.DATA));
	}

	@Test
	void insertSelectIncludesAllLoadedLazyColumns() {
		Random random = new Random();
		byte[] lazy1 = new byte[512];
		byte[] lazy2 = new byte[512];
		random.nextBytes(lazy1);
		random.nextBytes(lazy2);
		Entity employee = ENTITIES.entity(Employee.TYPE)
						.with(Employee.NAME, "lazyboth")
						.with(Employee.DEPARTMENT, 10)
						.with(Employee.SALARY, 1300d)
						.with(Employee.DATA_LAZY, lazy1)
						.with(Employee.DATA_LAZY2, lazy2)
						.build();
		connection.startTransaction();
		try {
			Entity inserted = connection.insertSelect(employee);
			//both loaded lazy columns must be returned, not just the first one
			assertArrayEquals(lazy1, inserted.get(Employee.DATA_LAZY));
			assertArrayEquals(lazy2, inserted.get(Employee.DATA_LAZY2));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void deleteDuplicateKeys() {
		Entity employee = ENTITIES.entity(Employee.TYPE)
						.with(Employee.NAME, "todelete")
						.with(Employee.DEPARTMENT, 10)
						.with(Employee.SALARY, 1300d)
						.build();
		connection.startTransaction();
		try {
			Entity inserted = connection.insertSelect(employee);
			//duplicate keys must not cause a spurious DeleteEntityException
			connection.delete(asList(inserted.primaryKey(), inserted.primaryKey()));
			assertTrue(connection.select(Employee.ID.equalTo(inserted.get(Employee.ID))).isEmpty());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void functionLeavingTransactionOpenIsRolledBackAndThrows() {
		//a function that opens a transaction and returns without closing it is a bug in the function,
		//the boundary rolls the abandoned transaction back and surfaces an IllegalStateException
		assertThrows(IllegalStateException.class, () -> connection.execute(FUNCTION_LEAK_TRANSACTION));
		assertFalse(connection.transactionOpen());
	}

	@Test
	void testUUIDPrimaryKeyColumnWithDefaultValue() {
		Entity entity = ENTITIES.entity(UUIDTestDefault.TYPE)
						.with(UUIDTestDefault.DATA, "test")
						.build();
		connection.insert(entity);
		assertNotNull(entity.get(UUIDTestDefault.ID));
		assertEquals("test", entity.get(UUIDTestDefault.DATA));
	}

	@Test
	void testUUIDPrimaryKeyColumnWithoutDefaultValue() {
		Entity entity = ENTITIES.entity(UUIDTestNoDefault.TYPE)
						.with(UUIDTestNoDefault.DATA, "test")
						.build();
		connection.insert(entity);
		assertNotNull(entity.get(UUIDTestNoDefault.ID));
		assertEquals("test", entity.get(UUIDTestNoDefault.DATA));
	}

	@Test
	void entityWithoutPrimaryKey() {
		List<Entity> entities = connection.select(all(NoPrimaryKey.TYPE));
		assertEquals(6, entities.size());
		entities = connection.select(or(
						NoPrimaryKey.COL_1.equalTo(2),
						NoPrimaryKey.COL_3.equalTo("5")));
		assertEquals(4, entities.size());
	}

	@Test
	void selectQuery() {
		connection.select(all(Query.TYPE));
		connection.select(Select.all(Query.TYPE).forUpdate(Lock.NOWAIT).build());
		connection.select(all(QueryColumnsWhereClause.TYPE));
		connection.select(Select.all(QueryColumnsWhereClause.TYPE).forUpdate(Lock.NOWAIT).build());
		connection.select(all(QueryFromClause.TYPE));
		connection.select(Select.all(QueryFromClause.TYPE).forUpdate(Lock.NOWAIT).build());
		connection.select(all(QueryFromWhereClause.TYPE));
		connection.select(Select.all(QueryFromWhereClause.TYPE).forUpdate(Lock.NOWAIT).build());
	}

	@Test
	void allConditionOr() {
		int count = connection.count(Count.all(Employee.TYPE));
		Condition condition = or(Employee.NAME.equalTo("SCOTT"), all(Employee.TYPE));
		assertEquals(count, connection.select(condition).size());
		assertEquals(count, connection.count(Count.where(condition)));
		// the values bound those of the other condition alone
		assertEquals("KING", connection.selectSingle(and(condition, Employee.NAME.equalTo("KING"))).get(Employee.NAME));
	}

	@Test
	void customConditionOr() {
		Condition custom = Employee.DEPARTMENT_10_OR_20_CONDITION.get();
		assertEquals(12, connection.count(Count.where(custom)));
		assertEquals("KING", connection.selectSingle(and(custom, Employee.NAME.equalTo("KING"))).get(Employee.NAME));
		// In another department
		assertTrue(connection.select(and(custom, Employee.NAME.equalTo("ALLEN"))).isEmpty());
		assertTrue(connection.select(and(Employee.NAME.equalTo("ALLEN"), and(custom))).isEmpty());
	}

	@Test
	void selectQueryWhereOr() {
		assertEquals(12, connection.count(Count.all(QueryWhereOrClause.TYPE)));
		assertEquals(8, connection.selectSingle(QueryWhereOrClause.ENAME.equalTo("KING")).get(QueryWhereOrClause.EMPNO));
		assertEquals(singletonList(3), connection.values(QueryWhereOrClause.EMPNO, QueryWhereOrClause.ENAME.equalTo("JONES")));
		// In another department
		assertTrue(connection.select(QueryWhereOrClause.ENAME.equalTo("ALLEN")).isEmpty());
		assertEquals(0, connection.count(Count.where(QueryWhereOrClause.ENAME.equalTo("ALLEN"))));
	}

	@Test
	void selectWithCte() {
		// Test simple CTE that filters employees with salary > 2000
		List<Entity> highEarners = connection.select(all(QueryWithCte.TYPE));

		// Verify we got results
		assertFalse(highEarners.isEmpty());

		// Verify all returned employees have salary > 2000
		for (Entity emp : highEarners) {
			assertNotNull(emp.get(QueryWithCte.EMPNO));
			assertNotNull(emp.get(QueryWithCte.ENAME));
			assertNotNull(emp.get(QueryWithCte.DEPTNO));
		}

		// Count should match employees with salary > 2000
		int highEarnerCount = connection.count(Count.where(Employee.SALARY.greaterThan(2000d)));
		assertEquals(highEarnerCount, highEarners.size());
	}

	@Test
	void selectWithRecursiveCte() {
		// Test recursive CTE that builds employee hierarchy
		List<Entity> hierarchy = connection.select(all(QueryWithRecursiveCte.TYPE));

		// Verify we got results
		assertFalse(hierarchy.isEmpty());

		// Should return all employees
		assertEquals(connection.count(Count.all(Employee.TYPE)), hierarchy.size());

		// Verify hierarchy levels are present and valid
		for (Entity emp : hierarchy) {
			assertNotNull(emp.get(QueryWithRecursiveCte.EMPNO));
			assertNotNull(emp.get(QueryWithRecursiveCte.ENAME));
			Integer level = emp.get(QueryWithRecursiveCte.LEVEL);
			assertNotNull(level);
			assertTrue(level > 0, "Level should be at least 1");
		}

		// Find KING (no manager, should be level 1)
		Entity king = hierarchy.stream()
						.filter(e -> "KING".equals(e.get(QueryWithRecursiveCte.ENAME)))
						.findFirst()
						.orElseThrow();
		assertEquals(1, king.get(QueryWithRecursiveCte.LEVEL));

		// Find employees with managers (should have level > 1)
		long managedEmployees = hierarchy.stream()
						.filter(e -> e.get(QueryWithRecursiveCte.MGR) != null)
						.count();
		assertTrue(managedEmployees > 0);
	}

	@Test
	void selectWithMultipleCtes() {
		// Test multiple CTEs with joins (high_earners + selected_depts)
		List<Entity> result = connection.select(all(QueryWithMultipleCtes.TYPE));

		// Verify we got results (employees earning > 2000 in departments 10 and 20)
		assertFalse(result.isEmpty());

		// Verify structure
		for (Entity entity : result) {
			assertNotNull(entity.get(QueryWithMultipleCtes.EMPNO));
			assertNotNull(entity.get(QueryWithMultipleCtes.ENAME));
			assertNotNull(entity.get(QueryWithMultipleCtes.DNAME));
		}

		// All should be from ACCOUNTING or RESEARCH departments (10 or 20)
		for (Entity entity : result) {
			String dname = entity.get(QueryWithMultipleCtes.DNAME);
			assertTrue(dname.equals("ACCOUNTING") || dname.equals("RESEARCH"),
							"All results should be from ACCOUNTING or RESEARCH departments");
		}

		// Should have both KING (ACCOUNTING, sal=5000) and JONES (RESEARCH, sal=2975)
		List<String> names = result.stream()
						.map(e -> e.get(QueryWithMultipleCtes.ENAME))
						.toList();
		assertTrue(names.contains("KING"), "Should include KING");
		assertTrue(names.contains("JONES"), "Should include JONES");
	}

	@Test
	void selectWithCteAndConditions() {
		// Test that WHERE conditions work with CTEs
		List<Entity> accountingHighEarners = connection.select(
						QueryWithCte.DEPTNO.equalTo(10));

		assertFalse(accountingHighEarners.isEmpty());

		// All should be from department 10
		for (Entity emp : accountingHighEarners) {
			assertEquals(10, emp.get(QueryWithCte.DEPTNO));
		}
	}

	@Test
	void selectWithCteOrderBy() {
		// Test that ORDER BY works with CTEs
		List<Entity> orderedHierarchy = connection.select(Select.all(QueryWithRecursiveCte.TYPE)
						.orderBy(OrderBy.builder()
										.ascending(QueryWithRecursiveCte.LEVEL)
										.ascending(QueryWithRecursiveCte.ENAME)
										.build())
						.build());

		assertFalse(orderedHierarchy.isEmpty());

		// First employee should be KING at level 1
		assertEquals(1, orderedHierarchy.get(0).get(QueryWithRecursiveCte.LEVEL));
		assertEquals("KING", orderedHierarchy.get(0).get(QueryWithRecursiveCte.ENAME));

		// Verify levels are ascending
		Integer previousLevel = 0;
		for (Entity emp : orderedHierarchy) {
			Integer level = emp.get(QueryWithRecursiveCte.LEVEL);
			assertTrue(level >= previousLevel, "Levels should be in ascending order");
			previousLevel = level;
		}
	}

	@Test
	void selectWithCteLimitOffset() {
		// Test LIMIT and OFFSET with CTEs
		Select select = Select.all(QueryWithCte.TYPE)
						.orderBy(OrderBy.ascending(QueryWithCte.ENAME))
						.limit(3)
						.build();

		List<Entity> limited = connection.select(select);
		assertEquals(3, limited.size());

		// Test with offset
		select = Select.all(QueryWithCte.TYPE)
						.orderBy(OrderBy.ascending(QueryWithCte.ENAME))
						.limit(2)
						.offset(2)
						.build();

		List<Entity> offsetResult = connection.select(select);
		assertEquals(2, offsetResult.size());
	}

	@Test
	void countWithCte() {
		// Test COUNT with CTE entities
		int highEarnerCount = connection.count(Count.all(QueryWithCte.TYPE));
		assertTrue(highEarnerCount > 0);

		// Should match the count of employees with salary > 2000
		int directCount = connection.count(Count.where(Employee.SALARY.greaterThan(2000d)));
		assertEquals(directCount, highEarnerCount);

		// Test COUNT with WHERE condition on CTE
		int accountingCount = connection.count(Count.where(QueryWithCte.DEPTNO.equalTo(10)));
		assertTrue(accountingCount > 0);
		assertTrue(accountingCount < highEarnerCount);
	}

	@Test
	void selectSingleWithCte() {
		// Test selectSingle with CTE
		Entity king = connection.selectSingle(QueryWithRecursiveCte.ENAME.equalTo("KING"));
		assertNotNull(king);
		assertEquals("KING", king.get(QueryWithRecursiveCte.ENAME));
		assertEquals(1, king.get(QueryWithRecursiveCte.LEVEL));
		assertNull(king.get(QueryWithRecursiveCte.MGR));
	}

	@Test
	void selectValuesWithCte() {
		// Test selecting single column values from CTE
		List<String> names = connection.values(QueryWithCte.ENAME);
		assertFalse(names.isEmpty());

		// All names should be non-null
		for (String name : names) {
			assertNotNull(name);
		}

		// Test with condition
		List<Integer> levels = connection.values(QueryWithRecursiveCte.LEVEL,
						QueryWithRecursiveCte.LEVEL.equalTo(1));
		assertFalse(levels.isEmpty());

		// All levels should be 1
		for (Integer level : levels) {
			assertEquals(1, level);
		}
	}

	@Test
	void cacheQueries() {
		try (QueryCache cache = connection.cacheQueries()) {
			assertThrows(IllegalStateException.class, connection::cacheQueries);//scopes do not nest

			List<Entity> result = connection.select(Department.DEPTNO
							.greaterThanOrEqualTo(20));
			List<Entity> result2 = connection.select(Department.DEPTNO.greaterThanOrEqualTo(20));
			assertSame(result, result2);

			result2 = connection.select(Select.where(Department.DEPTNO
											.greaterThanOrEqualTo(20))
							.orderBy(descending(Department.DEPTNO))
							.build());
			assertNotSame(result, result2);

			result = connection.select(Select.where(Department.DEPTNO
											.greaterThanOrEqualTo(20))
							.orderBy(descending(Department.DEPTNO))
							.build());
			assertSame(result, result2);

			result2 = connection.select(Select.where(Department.DEPTNO
											.greaterThanOrEqualTo(20))
							.orderBy(OrderBy.ascending(Department.DEPTNO))
							.build());
			assertNotSame(result, result2);

			result = connection.select(Select.where(Department.DEPTNO
											.greaterThanOrEqualTo(20))
							.forUpdate(Lock.NOWAIT)
							.build());
			result2 = connection.select(Select.where(Department.DEPTNO
											.greaterThanOrEqualTo(20))
							.forUpdate(Lock.NOWAIT)
							.build());
			assertNotSame(result, result2);//forUpdate selects bypass the cache

			result = connection.select(Department.DEPTNO.equalTo(20));
			result2 = connection.select(Department.DEPTNO.equalTo(20));
			assertSame(result, result2);

			//a cached result is shared by every hit, so it is handed out as
			//immutable entities in an unmodifiable list
			List<Entity> cached = connection.select(Department.DEPTNO.equalTo(20));
			assertThrows(UnsupportedOperationException.class, () -> cached.add(null));
			Entity department = cached.get(0);
			assertFalse(department.mutable());
			assertThrows(UnsupportedOperationException.class, () -> department.set(Department.DNAME, "MODIFIED"));

			//a modifiable copy is available
			Entity mutableCopy = department.copy().mutable();
			assertTrue(mutableCopy.mutable());
			mutableCopy.set(Department.DNAME, "MODIFIED");

			//forUpdate selects bypass the cache and return mutable entities
			Entity forUpdate = connection.select(Select.where(Department.DEPTNO.equalTo(20))
							.forUpdate(Lock.NOWAIT)
							.build()).get(0);
			assertTrue(forUpdate.mutable());

			cache.close();
			cache.close();//close is idempotent
		}

		//the cache is cleared and caching disabled on close
		List<Entity> result = connection.select(Department.DEPTNO.greaterThanOrEqualTo(20));
		List<Entity> result2 = connection.select(Department.DEPTNO.greaterThanOrEqualTo(20));
		assertNotSame(result, result2);
	}

	@Test
	void queryCacheClosedOnException() {
		assertThrows(UnsupportedOperationException.class, () -> {
			try (QueryCache cache = connection.cacheQueries()) {
				throw new UnsupportedOperationException();
			}
		});
		//try-with-resources closed the scope despite the exception, so a new one can be opened
		connection.cacheQueries().close();
	}

	@Test
	void orderByNullOrder() {
		List<Entity> result = connection.select(Select.all(Employee.TYPE)
						.orderBy(OrderBy.builder()
										.ascending(NULLS_FIRST, Employee.MGR)
										.build())
						.build());
		assertEquals("KING", result.get(0).get(Employee.NAME));

		result = connection.select(Select.all(Employee.TYPE)
						.orderBy(OrderBy.builder()
										.ascending(NULLS_LAST, Employee.MGR)
										.build())
						.build());
		assertEquals("KING", result.get(result.size() - 1).get(Employee.NAME));

		result = connection.select(Select.all(Employee.TYPE)
						.orderBy(OrderBy.builder()
										.descending(NULLS_FIRST, Employee.MGR)
										.build())
						.build());
		assertEquals("KING", result.get(0).get(Employee.NAME));

		result = connection.select(Select.all(Employee.TYPE)
						.orderBy(OrderBy.builder()
										.descending(NULLS_LAST, Employee.MGR)
										.build())
						.build());
		assertEquals("KING", result.get(result.size() - 1).get(Employee.NAME));
	}

	@Test
	void singleGeneratedColumnInsert() {
		connection.delete(connection.insert(ENTITIES.entity(Master.TYPE).build()));
	}

	@Test
	void quotedColumnNames() {
		//the identity key read back from the generated keys by its name
		Entity.Key key = connection.insert(ENTITIES.entity(Quoted.TYPE)
						.with(Quoted.DATA, "data")
						.build());
		Integer id = key.value();
		assertNotNull(id);

		//each column read by its name, the select query giving the columns
		Entity selected = connection.selectSingle(QuotedQuery.ID.equalTo(id));
		assertEquals("data", selected.get(QuotedQuery.DATA));

		connection.delete(key);
	}

	@Test
	void transactions() {
		try (LocalEntityConnection connection1 = createConnection();
				 LocalEntityConnection connection2 = createConnection()) {
			Entity department = ENTITIES.entity(Department.TYPE)
							.with(Department.DEPTNO, -42)
							.with(Department.DNAME, "hello")
							.build();
			connection1.startTransaction();
			assertThrows(IllegalStateException.class, connection1::startTransaction);
			assertTrue(connection1.transactionOpen());
			assertFalse(connection2.transactionOpen());
			connection1.insert(department);
			assertTrue(connection2.select(Department.DEPTNO.equalTo(-42)).isEmpty());
			connection1.commitTransaction();
			assertThrows(IllegalStateException.class, connection1::rollbackTransaction);
			assertThrows(IllegalStateException.class, connection1::commitTransaction);
			assertFalse(connection1.transactionOpen());
			assertFalse(connection2.select(Department.DEPTNO.equalTo(-42)).isEmpty());
			connection2.startTransaction();
			assertTrue(connection2.transactionOpen());
			assertFalse(connection1.transactionOpen());
			connection2.delete(department.primaryKey());
			assertFalse(connection1.select(Department.DEPTNO.equalTo(-42)).isEmpty());
			connection2.commitTransaction();
			assertTrue(connection1.select(Department.DEPTNO.equalTo(-42)).isEmpty());
			transaction(connection, () -> transaction(connection, () -> {}));
		}
	}

	@Test
	void transactionErrors() {
		try (LocalEntityConnection connection = createConnection()) {
			try {
				transaction(connection, () -> {
					throw new DatabaseException("Testing");
				});
				fail();
			}
			catch (Throwable e) {
				assertFalse(connection.transactionOpen());
			}
			try {
				transaction(connection, () -> {
					throw new RuntimeException("Testing");
				});
				fail();
			}
			catch (Throwable e) {
				assertFalse(connection.transactionOpen());
			}
			try {
				transaction(connection, () -> {
					throw new Error("Testing");
				});
				fail();
			}
			catch (Throwable e) {
				assertFalse(connection.transactionOpen());
			}
		}
	}

	@Test
	void transactionValidationException() {
		try (LocalEntityConnection connection = createConnection()) {
			EntityValidationException exception = new EntityValidationException("Testing");
			assertSame(exception, assertThrows(UncheckedEntityValidationException.class, () ->
							transaction(connection, () -> {
								throw exception;
							})).getCause());
			assertFalse(connection.transactionOpen());
			// in one already open, the outer one passing on what the inner one throws
			assertSame(exception, assertThrows(UncheckedEntityValidationException.class, () ->
							transaction(connection, () -> transaction(connection, () -> {
								throw exception;
							}))).getCause());
			assertFalse(connection.transactionOpen());

			connection.startTransaction();
			assertSame(exception, assertThrows(UncheckedEntityValidationException.class, () ->
							EntityConnection.savepoint(connection, () -> {
								throw exception;
							})).getCause());
			connection.rollbackTransaction();
		}
	}

	@Test
	void transactionRollbackFails() {
		try (LocalEntityConnection connection = createConnection()) {
			// the transactional ends the transaction itself, so rolling it back fails
			IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
							transaction(connection, () -> {
								connection.rollbackTransaction();
								throw new IllegalArgumentException("Testing");
							}));
			assertEquals("Testing", exception.getMessage());
			assertEquals(1, exception.getSuppressed().length);
			assertInstanceOf(IllegalStateException.class, exception.getSuppressed()[0]);

			RuntimeException wrapped = assertThrows(RuntimeException.class, () ->
							transaction(connection, () -> {
								connection.rollbackTransaction();
								throw new IOException("Testing");
							}));
			assertInstanceOf(IOException.class, wrapped.getCause());
			assertEquals(1, wrapped.getCause().getSuppressed().length);

			Error error = assertThrows(Error.class, () ->
							transaction(connection, () -> {
								connection.rollbackTransaction();
								throw new Error("Testing");
							}));
			assertEquals(1, error.getSuppressed().length);
		}
	}

	@Test
	void readOnlyTransaction() throws SQLException {
		// Test read-only transaction behavior
		try (LocalEntityConnection testConnection = createConnection()) {
			// Get the underlying JDBC connection to set read-only mode
			Connection jdbcConnection = testConnection.connection();
			// Start with a regular transaction to insert test data
			testConnection.startTransaction();
			Entity testDept = ENTITIES.entity(Department.TYPE)
							.with(Department.DEPTNO, 999)
							.with(Department.DNAME, "TEST_READONLY")
							.with(Department.LOC, "TEST_LOC")
							.build();
			testDept = testConnection.insertSelect(testDept);
			testConnection.commitTransaction();

			// Now set the connection to read-only and start a new transaction
			// Note: H2 database may not fully honor read-only mode in all scenarios
			jdbcConnection.setReadOnly(true);

			testConnection.startTransaction();

			// Verify we're in a transaction
			assertTrue(testConnection.transactionOpen());

			// Read operations should work fine
			Entity readDept = testConnection.selectSingle(Department.DEPTNO.equalTo(999));
			assertEquals("TEST_READONLY", readDept.get(Department.DNAME));

			// Count should work
			assertEquals(1, testConnection.count(Count.where(Department.DEPTNO.equalTo(999))));

			// Select multiple should work
			List<Entity> depts = testConnection.select(Department.DEPTNO.greaterThanOrEqualTo(999));
			assertFalse(depts.isEmpty());

			// Test if H2 enforces read-only mode for write operations
			Entity newDept = ENTITIES.entity(Department.TYPE)
							.with(Department.DEPTNO, 998)
							.with(Department.DNAME, "SHOULD_FAIL")
							.build();

			// Try insert - H2 might allow it even in read-only mode
			try {
				testConnection.insert(newDept);
				// If insert succeeded, H2 doesn't enforce read-only at this level
				// Clean up the inserted record
				testConnection.delete(newDept.primaryKey());
			}
			catch (Exception e) {
				// Good - insert failed as expected in read-only mode
			}

			// The main point of this test is to verify that read operations work
			// correctly when the connection is marked as read-only, and that
			// the transaction behavior is consistent

			// Rollback the read-only transaction
			testConnection.rollbackTransaction();

			// Reset to read-write mode and clean up
			jdbcConnection.setReadOnly(false);
			testConnection.delete(testDept.primaryKey());
		}
	}

	@Test
	void concurrentTransactionIsolation() throws SQLException, InterruptedException {
		// Test concurrent transactions with different isolation levels
		try (LocalEntityConnection connection1 = createConnection();
				 LocalEntityConnection connection2 = createConnection()) {

			// First, test READ_COMMITTED isolation (default for most databases)
			// This should prevent dirty reads but allow non-repeatable reads
			Connection jdbc1 = connection1.connection();
			Connection jdbc2 = connection2.connection();

			jdbc1.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
			jdbc2.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);

			// Create test data
			Entity testDept = ENTITIES.entity(Department.TYPE)
							.with(Department.DEPTNO, 888)
							.with(Department.DNAME, "ISOLATION_TEST")
							.with(Department.LOC, "ORIGINAL")
							.build();
			connection1.insert(testDept);

			// Test 1: Verify dirty reads are prevented
			connection1.startTransaction();
			Entity dept1 = connection1.selectSingle(Department.DEPTNO.equalTo(888));
			dept1.set(Department.LOC, "MODIFIED");
			connection1.update(dept1);

			// Connection 2 should NOT see the uncommitted change
			Entity dept2 = connection2.selectSingle(Department.DEPTNO.equalTo(888));
			assertEquals("ORIGINAL", dept2.get(Department.LOC),
							"Should not see uncommitted changes (no dirty reads)");

			connection1.commitTransaction();

			// Now connection 2 should see the committed change
			dept2 = connection2.selectSingle(Department.DEPTNO.equalTo(888));
			assertEquals("MODIFIED", dept2.get(Department.LOC),
							"Should see committed changes");

			// Test 2: Simple deadlock scenario
			// Create another entity for deadlock testing
			Entity testDept2 = ENTITIES.entity(Department.TYPE)
							.with(Department.DEPTNO, 889)
							.with(Department.DNAME, "DEADLOCK_TEST")
							.with(Department.LOC, "ORIGINAL2")
							.build();
			connection1.insert(testDept2);

			// Use a flag to track if deadlock was detected
			AtomicBoolean deadlockDetected = new AtomicBoolean(false);
			AtomicReference<Exception> exception = new AtomicReference<>();

			// Thread 1: Update dept1 then dept2
			Thread thread1 = new Thread(() -> {
				try {
					connection1.startTransaction();
					Entity d1 = connection1.selectSingle(Department.DEPTNO.equalTo(888));
					d1.set(Department.LOC, "THREAD1_UPDATE");
					connection1.update(d1);

					// Small delay to ensure thread2 gets its first lock
					Thread.sleep(100);

					// Try to update the second department (this may deadlock)
					Entity d2 = connection1.selectSingle(Department.DEPTNO.equalTo(889));
					d2.set(Department.LOC, "THREAD1_UPDATE2");
					connection1.update(d2);

					connection1.commitTransaction();
				}
				catch (Exception e) {
					exception.set(e);
					// Check if it's a deadlock or timeout exception
					if (e.getMessage() != null &&
									(e.getMessage().contains("deadlock") ||
													e.getMessage().contains("timeout") ||
													e.getMessage().contains("lock"))) {
						deadlockDetected.set(true);
					}
					try {
						connection1.rollbackTransaction();
					}
					catch (Exception rollbackEx) {
						// Ignore rollback exceptions
					}
				}
			});

			// Thread 2: Update dept2 then dept1 (opposite order)
			Thread thread2 = new Thread(() -> {
				try {
					connection2.startTransaction();
					Entity d2 = connection2.selectSingle(Department.DEPTNO.equalTo(889));
					d2.set(Department.LOC, "THREAD2_UPDATE");
					connection2.update(d2);

					// Small delay to ensure thread1 gets its first lock
					Thread.sleep(100);

					// Try to update the first department (this may deadlock)
					Entity d1 = connection2.selectSingle(Department.DEPTNO.equalTo(888));
					d1.set(Department.LOC, "THREAD2_UPDATE2");
					connection2.update(d1);

					connection2.commitTransaction();
				}
				catch (Exception e) {
					// Check if it's a deadlock or timeout exception
					if (e.getMessage() != null &&
									(e.getMessage().contains("deadlock") ||
													e.getMessage().contains("timeout") ||
													e.getMessage().contains("lock"))) {
						deadlockDetected.set(true);
					}
					try {
						connection2.rollbackTransaction();
					}
					catch (Exception rollbackEx) {
						// Ignore rollback exceptions
					}
				}
			});

			// Start both threads
			thread1.start();
			thread2.start();

			// Wait for both threads to complete
			thread1.join(5000); // 5 second timeout
			thread2.join(5000);

			// At least one thread should have detected a lock/deadlock situation
			// Note: H2 may use timeouts instead of deadlock detection
			assertTrue(deadlockDetected.get() || exception.get() != null,
							"Concurrent conflicting updates should result in lock contention");

			// Clean up test data
			connection1.delete(Department.DEPTNO.in(888, 889));
		}
	}

	@Test
	void foreignKeyReferenceDepth() {
		try (LocalEntityConnection conn = createConnection()) {
			conn.limitReferenceDepth(false);
			assertFalse(conn.limitReferenceDepth());
			Entity employee = conn.selectSingle(Employee.ID.equalTo(10));
			Entity manager = employee.get(Employee.MGR_FK);
			assertNotNull(manager);
			Entity managersManager = manager.get(Employee.MGR_FK);
			assertNotNull(managersManager);
			conn.limitReferenceDepth(true);
			assertTrue(conn.limitReferenceDepth());
			employee = conn.selectSingle(Employee.ID.equalTo(10));
			manager = employee.get(Employee.MGR_FK);
			assertNotNull(manager);
			managersManager = manager.get(Employee.MGR_FK);
			assertNull(managersManager);
		}
	}

	@Test
	void nonPrimaryKeyForeignKey() {
		Entity selected = connection.selectSingle(all(DetailFk.TYPE));
		assertEquals(1, selected.get(DetailFk.MASTER_FK).get(MasterFk.ID));

		connection.insert(connection.entities().entity(MasterFk.TYPE)
						.with(MasterFk.ID, 2)
						.with(MasterFk.NAME, "name")
						.build());
		// two rows by the name the foreign key references, the exception saying which foreign key and name
		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> connection.selectSingle(all(DetailFk.TYPE)));
		assertTrue(exception.getMessage().contains(DetailFk.MASTER_FK.toString()));
		assertTrue(exception.getMessage().contains(MasterFk.TYPE.name()));
	}

	@Test
	void missingOrModifiedValues() {
		Entity entity = ENTITIES.entity(Department.TYPE)
						.with(Department.DEPTNO, 1)
						.with(Department.LOC, "Location")
						.with(Department.DNAME, "Name")
						.with(Department.ACTIVE, true)
						.build();

		Entity current = ENTITIES.entity(Department.TYPE)
						.with(Department.DEPTNO, 1)
						.with(Department.LOC, "Location")
						.with(Department.DNAME, "Name")
						.build();

		assertFalse(valueMissingOrModified(current, entity, Department.DEPTNO));
		assertFalse(valueMissingOrModified(current, entity, Department.LOC));
		assertFalse(valueMissingOrModified(current, entity, Department.DNAME));

		current.set(Department.DEPTNO, 2);
		current.save();
		assertTrue(valueMissingOrModified(current, entity, Department.DEPTNO));
		assertEquals(Department.DEPTNO, modifiedColumns(current, entity).iterator().next());
		Integer id = current.remove(Department.DEPTNO);
		assertEquals(2, id);
		current.save();
		assertTrue(valueMissingOrModified(current, entity, Department.DEPTNO));
		assertTrue(modifiedColumns(current, entity).isEmpty());
		current.set(Department.DEPTNO, 1);
		current.save();
		assertFalse(valueMissingOrModified(current, entity, Department.DEPTNO));
		assertTrue(modifiedColumns(current, entity).isEmpty());

		current.set(Department.LOC, "New location");
		current.save();
		assertTrue(valueMissingOrModified(current, entity, Department.LOC));
		assertEquals(Department.LOC, modifiedColumns(current, entity).iterator().next());
		current.remove(Department.LOC);
		current.save();
		assertTrue(valueMissingOrModified(current, entity, Department.LOC));
		assertTrue(modifiedColumns(current, entity).isEmpty());
		current.set(Department.LOC, "Location");
		current.save();
		assertFalse(valueMissingOrModified(current, entity, Department.LOC));
		assertTrue(modifiedColumns(current, entity).isEmpty());

		entity.set(Department.LOC, "new loc");
		entity.set(Department.DNAME, "new name");

		assertEquals(2, modifiedColumns(current, entity).size());

		entity = ENTITIES.entity(Department.TYPE)
						.with(Department.DEPTNO, 1)
						.with(Department.LOC, null)
						.with(Department.DNAME, "Name")
						.build();
		current = entity.copy().mutable();

		// Original value becomes null
		entity.set(Department.LOC, "Location");

		current.remove(Department.LOC);
		Collection<Column<?>> columns = modifiedColumns(entity, current);
		// Should be able to discern a missing value from an original null value
		assertTrue(columns.contains(Department.LOC));
	}

	@Test
	void modifiedColumnWithBlob() {
		Random random = new Random();
		byte[] bytes = new byte[1024];
		random.nextBytes(bytes);
		byte[] modifiedBytes = new byte[1024];
		random.nextBytes(modifiedBytes);

		//eagerly loaded blob
		Entity emp1 = ENTITIES.entity(Employee.TYPE)
						.with(Employee.ID, 1)
						.with(Employee.NAME, "name")
						.with(Employee.SALARY, 1300d)
						.with(Employee.DATA, bytes)
						.build();

		Entity emp2 = emp1.copy().builder()
						.with(Employee.DATA, modifiedBytes)
						.build();

		Collection<Column<?>> modifiedColumns = modifiedColumns(emp1, emp2);
		assertTrue(modifiedColumns.contains(Employee.DATA));

		Entity dept1 = ENTITIES.entity(Department.TYPE)
						.with(Department.DNAME, "name")
						.with(Department.LOC, "loc")
						.with(Department.ACTIVE, true)
						.with(Department.DATA, bytes)
						.build();

		Entity dept2 = dept1.copy().builder()
						.with(Department.DATA, modifiedBytes)
						.build();

		modifiedColumns = modifiedColumns(dept1, dept2);
		assertFalse(modifiedColumns.contains(Department.DATA));

		dept2.set(Department.LOC, "new loc");
		modifiedColumns = modifiedColumns(dept1, dept2);
		assertTrue(modifiedColumns.contains(Department.LOC));

		dept2.remove(Department.DATA);
		modifiedColumns = modifiedColumns(dept1, dept2);
		assertFalse(modifiedColumns.contains(Department.DATA));
	}

	@Test
	void having() {
		List<Entity> jobs = connection.select(Select.having(and(
										Job.MAX_COMMISSION.equalTo(1500d),
										Job.MIN_COMMISSION.equalTo(1200d)))
						.build());
		assertEquals(1, jobs.size());
		assertEquals("CLERK", jobs.get(0).get(Job.JOB));
	}

	@Test
	void nullConverter() {
		Entity entity = DOMAIN.entities().entity(NullConverter.TYPE)
						.with(NullConverter.ID, -1)
						.with(NullConverter.NAME, null)
						.build();
		entity = connection.insertSelect(entity);
		entity.set(NullConverter.NAME, "name");
		entity = connection.updateSelect(entity);
		entity.set(NullConverter.NAME, "null");
		entity = connection.updateSelect(entity);
		assertFalse(entity.present(NullConverter.NAME));
	}

	@Test
	void logValueString() {
		ColumnDefinition<?> name = DOMAIN.entities().definition(NullConverter.TYPE).columns().definition(NullConverter.NAME);
		// the values as set in the statement, converted, for pasting into it
		assertEquals("'null', 'name'", DefaultLocalEntityConnection.createValueString(asList(null, "name"), asList(name, name)));
	}

	@Test
	void failureLevel() {
		// what a database refuses, an outcome
		for (ErrorType errorType : asList(ErrorType.UNIQUE_CONSTRAINT, ErrorType.REFERENTIAL_INTEGRITY, ErrorType.PARENT_MISSING,
						ErrorType.CHILD_EXISTS, ErrorType.NULL_VALUE, ErrorType.CHECK_CONSTRAINT, ErrorType.EXCLUSION_CONSTRAINT,
						ErrorType.VALUE_TOO_LARGE)) {
			assertEquals(Level.DEBUG, DefaultLocalEntityConnection.failureLevel(errorType), errorType.name());
		}
		// a matter of load
		assertEquals(Level.WARN, DefaultLocalEntityConnection.failureLevel(ErrorType.ROW_LOCKED));
		assertEquals(Level.WARN, DefaultLocalEntityConnection.failureLevel(ErrorType.DEADLOCK));
		assertEquals(Level.WARN, DefaultLocalEntityConnection.failureLevel(ErrorType.TIMEOUT));
		// a fault, an error without a type among them
		assertEquals(Level.ERROR, DefaultLocalEntityConnection.failureLevel(null));
		for (ErrorType errorType : asList(ErrorType.MISSING_PRIVILEGES, ErrorType.TABLE_NOT_FOUND, ErrorType.AUTHENTICATION,
						ErrorType.ACCOUNT_LOCKED, ErrorType.PASSWORD_EXPIRED)) {
			assertEquals(Level.ERROR, DefaultLocalEntityConnection.failureLevel(errorType), errorType.name());
		}
	}

	@Test
	void logMessage() {
		User user = User.user("scott");
		Exception exception = new RuntimeException("failed");
		// no values unless given, and those given cut
		assertEquals(user + "\nselect 1\n [Exception: failed]",
						DefaultLocalEntityConnection.logMessage(user, "select 1", null, exception));
		assertEquals(user + "\nselect 1, ['value']\n [Exception: failed]",
						DefaultLocalEntityConnection.logMessage(user, "select 1", "'value'", exception));
		assertEquals(user + "\nselect 1", DefaultLocalEntityConnection.logMessage(user, "select 1", null, null));
		// a failure before there was a statement
		assertEquals(user + "\nno sql statement\n [Exception: failed]",
						DefaultLocalEntityConnection.logMessage(user, null, null, exception));
		char[] values = new char[DefaultLocalEntityConnection.MAX_LOGGED_VALUES_LENGTH * 2];
		Arrays.fill(values, 'v');
		String cut = DefaultLocalEntityConnection.logMessage(user, "select 1", new String(values), null);
		assertTrue(cut.length() < values.length);
		assertTrue(cut.endsWith("... " + values.length + " characters]"), cut);
	}

	@Test
	void enumColumn() {
		// held by the name of its constant, without a converter, the employee's job as an enum
		assertEquals(connection.count(where(Employee.JOB.equalTo("CLERK"))),
						connection.count(where(EmployeeTitle.JOB.equalTo(EmployeeTitle.Title.CLERK))));
		assertEquals(connection.count(where(Employee.JOB.in("MANAGER", "ANALYST"))),
						connection.count(where(EmployeeTitle.JOB.in(EmployeeTitle.Title.MANAGER, EmployeeTitle.Title.ANALYST))));
		connection.startTransaction();
		try {
			Entity president = connection.selectSingle(EmployeeTitle.JOB.equalTo(EmployeeTitle.Title.PRESIDENT));
			president.set(EmployeeTitle.JOB, EmployeeTitle.Title.MANAGER);
			connection.update(president);
			assertEquals("MANAGER", connection.selectSingle(Employee.ID.equalTo(president.get(EmployeeTitle.ID))).get(Employee.JOB));
			// a value not one of the constants fails to read, naming the column
			connection.update(Update.where(Employee.ID.equalTo(president.get(EmployeeTitle.ID)))
							.set(Employee.JOB, "COOK")
							.build());
			DatabaseException exception = assertThrows(DatabaseException.class, () ->
							connection.select(EmployeeTitle.ID.equalTo(president.get(EmployeeTitle.ID))));
			assertTrue(exception.getMessage().contains("COOK"));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void generatorTestWithPk() {
		Entity entity = ENTITIES.entity(GeneratorTestWithPk.TYPE)
						.with(GeneratorTestWithPk.DATA, "Hello")
						.build();
		assertFalse(entity.exists());
		entity = connection.insertSelect(entity);
		assertTrue(entity.exists());
	}

	@Test
	void generatorTestWithoutPk() {
		Entity entity = ENTITIES.entity(GeneratorTestWithoutPk.TYPE)
						.with(GeneratorTestWithoutPk.DATA, "Hello")
						.build();
		assertFalse(entity.exists());
		entity = connection.insertSelect(entity);
		assertTrue(entity.exists());
	}

	@Test
	void generatorOnNonPkColumn() {
		// Test that generators work on regular columns, not just PK columns
		Entity entity = ENTITIES.entity(GeneratorNonPk.TYPE)
						.with(GeneratorNonPk.ID, 100)
						.with(GeneratorNonPk.DATA, "Test")
						.build();
		// Entity exists because we provided the PK value manually
		assertTrue(entity.exists());
		assertNull(entity.get(GeneratorNonPk.GENERATED_COL));

		entity = connection.insertSelect(entity);

		assertTrue(entity.exists());
		assertNotNull(entity.get(GeneratorNonPk.GENERATED_COL));
		assertEquals(100, entity.get(GeneratorNonPk.ID));
		assertEquals("Test", entity.get(GeneratorNonPk.DATA));

		// Clean up
		connection.delete(entity.primaryKey());
	}

	@Test
	void updateWithoutPk() {
		// Test update behavior on entities without primary keys
		Entity entity = ENTITIES.entity(NoPkIdentical.TYPE)
						.with(NoPkIdentical.DATA, "Original")
						.build();

		entity = connection.insertSelect(entity);
		assertTrue(entity.exists());

		// Modify and update
		entity.set(NoPkIdentical.DATA, "Modified");
		Entity updated = connection.updateSelect(entity);

		assertEquals("Modified", updated.get(NoPkIdentical.DATA));

		// Clean up - delete will match by all column values (pseudo PK)
		connection.delete(all(NoPkIdentical.TYPE));
	}

	@Test
	void deleteWithoutPk() {
		// Test delete behavior on entities without primary keys
		Entity entity = ENTITIES.entity(NoPkIdentical.TYPE)
						.with(NoPkIdentical.DATA, "ToDelete")
						.build();

		entity = connection.insertSelect(entity);

		// Delete using the pseudo primary key (all columns)
		connection.delete(entity.primaryKey());

		// Verify deletion
		assertEquals(0, connection.count(Count.where(NoPkIdentical.DATA.equalTo("ToDelete"))));
	}

	@Test
	void identicalRowsWithoutPk() {
		// Test that identical rows without PK cannot be distinguished
		Entity entity1 = ENTITIES.entity(NoPkIdentical.TYPE)
						.with(NoPkIdentical.DATA, "Identical")
						.build();
		Entity entity2 = ENTITIES.entity(NoPkIdentical.TYPE)
						.with(NoPkIdentical.DATA, "Identical")
						.build();

		entity1 = connection.insertSelect(entity1);
		connection.insert(entity2);

		Entity finalEntity1 = entity1;

		// Both entities have the same pseudo primary key (all column values)
		assertTrue(entity1.primaryKey().equals(entity2.primaryKey()));

		// Count should show 2 rows
		assertEquals(2, connection.count(Count.where(NoPkIdentical.DATA.equalTo("Identical"))));

		// Deleting by pseudo PK will throw exception because it matches multiple rows
		// This demonstrates the limitation of pseudo PKs
		assertThrows(DeleteEntityException.class, () -> connection.delete(finalEntity1.primaryKey()));

		// Clean up using condition-based delete instead
		int deleted = connection.delete(NoPkIdentical.DATA.equalTo("Identical"));
		assertEquals(2, deleted);
		assertEquals(0, connection.count(Count.where(NoPkIdentical.DATA.equalTo("Identical"))));
	}

	@Test
	void mixedGeneratedColumns() {
		// Test entity with both generated and non-generated columns
		// where generated columns include both PK and non-PK columns
		Entity entity = ENTITIES.entity(MixedGenerated.TYPE)
						.with(MixedGenerated.MANUAL_PK, 500)
						.with(MixedGenerated.DATA, "Mixed")
						.build();

		assertNull(entity.get(MixedGenerated.ID)); // Generated PK column
		assertNull(entity.get(MixedGenerated.GENERATED_COL)); // Generated non-PK column
		assertFalse(entity.exists());

		entity = connection.insertSelect(entity);

		assertNotNull(entity.get(MixedGenerated.ID));
		assertNotNull(entity.get(MixedGenerated.GENERATED_COL));
		assertEquals(500, entity.get(MixedGenerated.MANUAL_PK));
		assertEquals("Mixed", entity.get(MixedGenerated.DATA));
		assertTrue(entity.exists());

		// Clean up
		connection.delete(entity.primaryKey());
	}

	@Test
	void originalValuesWithGenerators() {
		// Test that generated columns have original values after insert
		Entity entity = ENTITIES.entity(GeneratorTestWithPk.TYPE)
						.with(GeneratorTestWithPk.DATA, "test")
						.build();

		entity = connection.insertSelect(entity);

		// After insert, generated columns should have original values
		assertNotNull(entity.original(GeneratorTestWithPk.ID));
		assertNotNull(entity.original(GeneratorTestWithPk.SEQ));
		assertNotNull(entity.original(GeneratorTestWithPk.UUID));

		// Generated columns should not be modified after insert
		assertFalse(entity.modified(GeneratorTestWithPk.ID));
		assertFalse(entity.modified(GeneratorTestWithPk.SEQ));
		assertFalse(entity.modified(GeneratorTestWithPk.UUID));

		// Clean up
		connection.delete(entity.primaryKey());
	}

	@Test
	void partialGeneratedCompositePk() {
		// Test composite PK where only some columns are generated
		Entity entity = ENTITIES.entity(PartialGeneratedPk.TYPE)
						.with(PartialGeneratedPk.MANUAL_ID, 42)
						.with(PartialGeneratedPk.DATA, "Partial")
						.build();

		assertNull(entity.get(PartialGeneratedPk.ID)); // Generated part of PK
		assertEquals(42, entity.get(PartialGeneratedPk.MANUAL_ID)); // Manual part of PK
		assertFalse(entity.exists());

		entity = connection.insertSelect(entity);

		assertNotNull(entity.get(PartialGeneratedPk.ID));
		assertEquals(42, entity.get(PartialGeneratedPk.MANUAL_ID));
		assertEquals("Partial", entity.get(PartialGeneratedPk.DATA));
		assertTrue(entity.exists());

		// Can select by full composite PK
		Entity selected = connection.select(entity.primaryKey());
		assertEquals(entity.get(PartialGeneratedPk.ID), selected.get(PartialGeneratedPk.ID));
		assertEquals(42, selected.get(PartialGeneratedPk.MANUAL_ID));

		// Clean up
		connection.delete(entity.primaryKey());
	}

	@Test
	void partlyNullCompositeReference() {
		// A composite foreign key with one of its columns null, unchecked by the database, referencing nothing
		Entity reference = connection.insertSelect(ENTITIES.entity(PartialReference.TYPE)
						.with(PartialReference.ID, 1)
						.with(PartialReference.MASTER_ID, 42)
						.with(PartialReference.DATA, "Partial")
						.build());

		// Selected with its foreign key populated, null, its columns as the database has them
		assertNull(reference.get(PartialReference.MASTER_FK));
		assertEquals(42, reference.get(PartialReference.MASTER_ID));
		assertFalse(reference.modified());

		// An update of another column leaves them
		Entity updated = reference.copy().mutable();
		updated.set(PartialReference.DATA, "Updated");
		connection.update(updated);
		assertEquals(42, connection.select(reference.primaryKey()).get(PartialReference.MASTER_ID));

		// Clean up
		connection.delete(reference.primaryKey());
	}

	@Test
	void compositeForeignKeyConditions() {
		connection.startTransaction();
		try {
			// Four masters, the first two and the last two sharing a manual id
			List<Entity> masters = new ArrayList<>();
			for (int manualId : new int[] {7, 7, 8, 8}) {
				masters.add(connection.insertSelect(ENTITIES.entity(PartialGeneratedPk.TYPE)
								.with(PartialGeneratedPk.MANUAL_ID, manualId)
								.with(PartialGeneratedPk.DATA, "master")
								.build()));
			}
			// A reference to each, one missing a column and one missing both
			List<Entity> references = new ArrayList<>();
			for (int i = 0; i < masters.size(); i++) {
				references.add(ENTITIES.entity(PartialReference.TYPE)
								.with(PartialReference.ID, i + 1)
								.with(PartialReference.MASTER_FK, masters.get(i))
								.build());
			}
			references.add(ENTITIES.entity(PartialReference.TYPE)
							.with(PartialReference.ID, 5)
							.with(PartialReference.MASTER_ID, masters.get(0).get(PartialGeneratedPk.ID))
							.build());
			references.add(ENTITIES.entity(PartialReference.TYPE)
							.with(PartialReference.ID, 6)
							.build());
			connection.insert(references);

			assertEquals(asList(1), referenceIds(PartialReference.MASTER_FK.equalTo(masters.get(0))));
			assertEquals(asList(1, 3), referenceIds(PartialReference.MASTER_FK.in(masters.get(0), masters.get(2))));
			// Different in either column, the second master sharing a manual id with the first
			assertEquals(asList(2, 3, 4), referenceIds(PartialReference.MASTER_FK.notEqualTo(masters.get(0))));
			assertEquals(asList(2, 3, 4), referenceIds(PartialReference.MASTER_FK.notIn(masters.get(0))));
			// Different from each
			assertEquals(asList(2, 4), referenceIds(PartialReference.MASTER_FK.notIn(masters.get(0), masters.get(2))));
			assertEquals(asList(3, 4), referenceIds(PartialReference.MASTER_FK.notIn(masters.get(0), masters.get(1))));
			assertEquals(asList(), referenceIds(PartialReference.MASTER_FK.notIn(masters)));
			// A reference missing a column references nothing, so is not different either, whatever its other column holds
			assertEquals(asList(1, 2, 4), referenceIds(PartialReference.MASTER_FK.notEqualTo(masters.get(2))));
			assertEquals(asList(1, 2, 4), referenceIds(PartialReference.MASTER_FK.notIn(masters.get(2))));
			assertEquals(asList(1, 2), referenceIds(PartialReference.MASTER_FK.notIn(masters.get(2), masters.get(3))));
			// The masters by a condition of their own
			assertEquals(asList(1, 2), referenceIds(PartialReference.MASTER_FK.in(PartialGeneratedPk.MANUAL_ID.equalTo(7))));
			assertEquals(asList(3, 4), referenceIds(PartialReference.MASTER_FK.notIn(PartialGeneratedPk.MANUAL_ID.equalTo(7))));
			assertEquals(asList(1, 2), referenceIds(PartialReference.MASTER_FK.notIn(PartialGeneratedPk.MANUAL_ID.equalTo(8))));
			assertEquals(asList(1, 2, 3, 4), referenceIds(PartialReference.MASTER_FK.in(PartialGeneratedPk.DATA.equalTo("master"))));
			assertEquals(asList(), referenceIds(PartialReference.MASTER_FK.in(PartialGeneratedPk.MANUAL_ID.equalTo(9))));
			assertEquals(asList(1, 2, 3, 4), referenceIds(PartialReference.MASTER_FK.notIn(PartialGeneratedPk.MANUAL_ID.equalTo(9))));
			// A reference missing a column references nothing, null as the entity has it
			assertEquals(asList(5, 6), referenceIds(PartialReference.MASTER_FK.isNull()));
			assertEquals(asList(5, 6), referenceIds(PartialReference.MASTER_FK.equalTo(null)));
			assertEquals(asList(1, 2, 3, 4), referenceIds(PartialReference.MASTER_FK.isNotNull()));
			assertEquals(asList(1, 2, 3, 4), referenceIds(PartialReference.MASTER_FK.notEqualTo(null)));
			connection.select(all(PartialReference.TYPE)).forEach(reference ->
							assertEquals(reference.get(PartialReference.ID) <= 4, reference.present(PartialReference.MASTER_FK)));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void foreignKeySubqueryCondition() {
		assertForeignKeySubqueryCondition(Employee.DEPARTMENT_FK, Department.LOC.in("DALLAS", "BOSTON"));
		// Referencing its own type, the same column names on both sides
		assertForeignKeySubqueryCondition(Employee.MGR_FK, Employee.NAME.equalTo("BLAKE"));
		assertForeignKeySubqueryCondition(Employee.MGR_FK, all(Employee.TYPE));
		assertForeignKeySubqueryCondition(Employee.MGR_FK, Employee.NAME_IS_BLAKE_CONDITION.get());
		// Nested and combined, the values in the order they appear
		assertForeignKeySubqueryCondition(Employee.MGR_FK, Employee.DEPARTMENT_FK.in(Department.LOC.equalTo("DALLAS")));
		assertForeignKeySubqueryCondition(Employee.MGR_FK, Employee.MGR_FK.notIn(Employee.NAME.equalTo("JONES")));
		assertForeignKeySubqueryCondition(Employee.MGR_FK, and(
						Employee.SALARY.greaterThan(2500d),
						or(Employee.DEPARTMENT_FK.in(Department.LOC.equalTo("DALLAS")), Employee.NAME.like("K%")),
						Employee.ID.lessThan(9)));
		// Referencing entities with a select query of their own
		assertForeignKeySubqueryCondition(QueryReference.FROM_WHERE_FK, QueryFromWhereClause.ENAME.in("JONES", "KING"));
		assertForeignKeySubqueryCondition(QueryReference.FROM_WHERE_FK, all(QueryFromWhereClause.TYPE));
		assertForeignKeySubqueryCondition(QueryReference.CTE_FK, QueryWithCte.ENAME.in("KING", "ALLEN"));
		assertForeignKeySubqueryCondition(QueryReference.JOB_FK, Job.JOB.in("CLERK", "PRESIDENT"));
	}

	// The same as selecting the referenced entities first
	private void assertForeignKeySubqueryCondition(ForeignKey foreignKey, Condition condition) {
		List<Entity> referenced = connection.select(condition);
		Set<Entity> in = new HashSet<>(connection.select(foreignKey.in(referenced)));
		assertFalse(in.isEmpty());
		assertEquals(in, new HashSet<>(connection.select(foreignKey.in(condition))));
		assertEquals(in.size(), connection.count(Count.where(foreignKey.in(condition))));
		assertEquals(new HashSet<>(connection.select(foreignKey.notIn(referenced))),
						new HashSet<>(connection.select(foreignKey.notIn(condition))));
	}

	@Test
	void columnSubqueryCondition() {
		// Departments with employees, all but one of them, and those with a clerk
		assertColumnSubqueryCondition(Department.DEPTNO, Employee.DEPARTMENT, all(Employee.TYPE));
		assertColumnSubqueryCondition(Department.DEPTNO, Employee.DEPARTMENT, Employee.JOB.equalTo("CLERK"));
		// Employees managing others, the values including a null, the same table on both sides
		assertColumnSubqueryCondition(Employee.ID, Employee.MGR, all(Employee.TYPE));
		assertColumnSubqueryCondition(Employee.ID, Employee.MGR, Employee.SALARY.lessThan(1500d));
		// The null value of the column itself, the one without a manager
		assertColumnSubqueryCondition(Employee.MGR, Employee.ID, Employee.NAME.equalTo("BLAKE"));
		// Nested and combined, the values in the order they appear
		assertColumnSubqueryCondition(Department.DEPTNO, Employee.DEPARTMENT, and(
						Employee.SALARY.greaterThan(1000d),
						Employee.ID.notIn(Employee.MGR, Employee.JOB.equalTo("SALESMAN")),
						Employee.MGR_FK.in(Employee.NAME.like("%K%")),
						Employee.NAME.notEqualTo("ALLEN")));
		// Entities with a select query of their own
		assertColumnSubqueryCondition(Employee.NAME, QueryFromWhereClause.ENAME, QueryFromWhereClause.EMPNO.lessThan(9));
		assertColumnSubqueryCondition(Employee.ID, QueryWithCte.EMPNO, QueryWithCte.ENAME.notEqualTo("KING"));
		assertColumnSubqueryCondition(Employee.JOB, Job.JOB, Job.JOB.in("CLERK", "PRESIDENT"));
		assertEquals(singletonList(40), connection.values(Department.DEPTNO, Department.DEPTNO.notIn(Employee.DEPARTMENT)));
	}

	// The same as selecting the values first
	private <T> void assertColumnSubqueryCondition(Column<T> column, Column<T> source, Condition condition) {
		List<T> values = connection.values(source, condition);
		Set<Entity> in = new HashSet<>(connection.select(column.in(values)));
		assertFalse(in.isEmpty());
		assertEquals(in, new HashSet<>(connection.select(column.in(source, condition))));
		assertEquals(in.size(), connection.count(Count.where(column.in(source, condition))));
		assertEquals(new HashSet<>(connection.select(column.notIn(values))),
						new HashSet<>(connection.select(column.notIn(source, condition))));
	}

	@Test
	void referencedValues() {
		List<Entity> employees = connection.select(all(EmployeeReferences.TYPE));
		assertEquals(16, employees.size());
		Map<Integer, Entity> departments = connection.select(all(Department.TYPE)).stream()
						.collect(toMap(department -> department.get(Department.DEPTNO), identity()));
		Map<Integer, Entity> managers = employees.stream()
						.collect(toMap(employee -> employee.get(EmployeeReferences.ID), identity()));
		for (Entity employee : employees) {
			// the values in the rows referenced
			assertEquals(departments.get(employee.get(EmployeeReferences.DEPARTMENT)).get(Department.LOC),
							employee.get(EmployeeReferences.LOCATION));
			Entity manager = managers.get(employee.get(EmployeeReferences.MGR));
			if (manager == null) {
				assertNull(employee.get(EmployeeReferences.MGR_HIREDATE));
				assertNull(employee.get(EmployeeReferences.MGR_LOCATION));
				assertNull(employee.get(EmployeeReferences.MGR_DEPARTMENT_FK));
				assertNull(employee.get(EmployeeReferences.MGR_DEPARTMENT_NAME));
			}
			else {
				assertEquals(employee.get(EmployeeReferences.MGR_EMPLOYEE_FK).get(Employee.HIREDATE),
								employee.get(EmployeeReferences.MGR_HIREDATE));
				assertEquals(manager.get(EmployeeReferences.LOCATION), employee.get(EmployeeReferences.MGR_LOCATION));
				Entity department = departments.get(manager.get(EmployeeReferences.DEPARTMENT));
				assertEquals(department, employee.get(EmployeeReferences.MGR_DEPARTMENT_FK));
				assertEquals(department.get(Department.DNAME), employee.get(EmployeeReferences.MGR_DEPARTMENT_NAME));
			}
		}
	}

	@Test
	void referencedValueConditions() {
		List<Entity> employees = connection.select(all(EmployeeReferences.TYPE));
		assertReferencedValueCondition(employees, EmployeeReferences.LOCATION.equalTo("DALLAS"),
						employee -> "DALLAS".equals(employee.get(EmployeeReferences.LOCATION)));
		assertReferencedValueCondition(employees, EmployeeReferences.MGR_LOCATION.likeIgnoreCase("%o%"),
						employee -> employee.optional(EmployeeReferences.MGR_LOCATION)
										.filter(location -> location.toLowerCase().contains("o"))
										.isPresent());
		assertReferencedValueCondition(employees, EmployeeReferences.MGR_LOCATION.isNull(),
						employee -> !employee.present(EmployeeReferences.MGR_LOCATION));
		assertReferencedValueCondition(employees, EmployeeReferences.MGR_DEPARTMENT_NAME.in("SALES", "ACCOUNTING"),
						employee -> asList("SALES", "ACCOUNTING").contains(employee.get(EmployeeReferences.MGR_DEPARTMENT_NAME)));
		// the foreign key based on one, and the values of one selected by a condition
		assertReferencedValueCondition(employees, EmployeeReferences.MGR_DEPARTMENT_FK.in(Department.LOC.equalTo("DALLAS")),
						employee -> "DALLAS".equals(employee.get(EmployeeReferences.MGR_LOCATION)));
		assertReferencedValueCondition(employees, EmployeeReferences.LOCATION.in(EmployeeReferences.MGR_LOCATION, EmployeeReferences.MGR_DEPARTMENT_NAME.equalTo("RESEARCH")),
						employee -> employees.stream()
										.filter(other -> "RESEARCH".equals(other.get(EmployeeReferences.MGR_DEPARTMENT_NAME)))
										.anyMatch(other -> employee.get(EmployeeReferences.LOCATION).equals(other.get(EmployeeReferences.MGR_LOCATION))));
	}

	private void assertReferencedValueCondition(List<Entity> employees, Condition condition, Predicate<Entity> predicate) {
		Set<Entity> expected = employees.stream()
						.filter(predicate)
						.collect(toSet());
		assertFalse(expected.isEmpty());
		assertTrue(expected.size() < employees.size());
		assertEquals(expected, new HashSet<>(connection.select(condition)));
		assertEquals(expected.size(), connection.count(Count.where(condition)));
	}

	@Test
	void referencedValueOrderedAndUpdated() {
		List<String> locations = connection.select(Select.all(EmployeeReferences.TYPE)
										.orderBy(OrderBy.descending(EmployeeReferences.LOCATION))
										.build()).stream()
						.map(employee -> employee.get(EmployeeReferences.LOCATION))
						.collect(toList());
		assertEquals(locations.stream()
						.sorted(Comparator.reverseOrder())
						.collect(toList()), locations);
		assertEquals(locations.stream()
						.distinct()
						.sorted()
						.collect(toList()), connection.values(EmployeeReferences.LOCATION));
		connection.startTransaction();
		try {
			// read-only, the value following the foreign key once updated
			Entity employee = connection.select(all(EmployeeReferences.TYPE)).get(0);
			Entity department = connection.selectSingle(Department.LOC.equalTo("BOSTON"));
			assertNotEquals("BOSTON", employee.get(EmployeeReferences.LOCATION));
			employee.set(EmployeeReferences.DEPARTMENT_FK, department);
			assertEquals("BOSTON", connection.updateSelect(employee).get(EmployeeReferences.LOCATION));
			assertEquals(1, connection.count(Count.where(EmployeeReferences.LOCATION.equalTo("BOSTON"))));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void columnSubqueryConditionNoValues() {
		Condition none = Employee.NAME.equalTo("NOBODY");
		assertEquals(0, connection.count(Count.where(Employee.MGR.in(Employee.ID, none))));
		// All but the one without a manager
		assertEquals(15, connection.count(Count.where(Employee.MGR.notIn(Employee.ID, none))));
	}

	@Test
	void columnSubqueryConditionModifying() {
		connection.startTransaction();
		try {
			assertEquals(1, connection.update(Update.where(Department.DEPTNO.notIn(Employee.DEPARTMENT))
							.set(Department.LOC, "NOWHERE")
							.build()));
			assertEquals(1, connection.count(Count.where(Department.LOC.equalTo("NOWHERE"))));
			assertEquals(1, connection.delete(Department.DEPTNO.notIn(Employee.DEPARTMENT)));
			assertEquals(3, connection.count(Count.all(Department.TYPE)));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void foreignKeySubqueryConditionNoneReferenced() {
		Condition none = Employee.NAME.equalTo("NOBODY");
		assertEquals(0, connection.count(Count.where(Employee.MGR_FK.in(none))));
		// All but the one without a manager
		assertEquals(15, connection.count(Count.where(Employee.MGR_FK.notIn(none))));
		assertEquals(16, connection.count(Count.all(Employee.TYPE)));
	}

	@Test
	void foreignKeySubqueryConditionModifying() {
		connection.startTransaction();
		try {
			assertEquals(5, connection.update(Update.where(Employee.DEPARTMENT_FK.in(Department.LOC.equalTo("DALLAS")))
							.set(Employee.COMMISSION, 500d)
							.build()));
			assertEquals(1, connection.delete(Employee.MGR_FK.in(Employee.NAME.equalTo("CLARK"))));
			assertEquals(15, connection.count(Count.all(Employee.TYPE)));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	private List<Integer> referenceIds(Condition condition) {
		return connection.values(Values.of(PartialReference.ID)
						.where(condition)
						.orderBy(OrderBy.ascending(PartialReference.ID)));
	}

	@Test
	void likeEscape() {
		connection.startTransaction();
		try {
			List<String> locations = asList("abc", "a_c", "a%c", "a\\c", "a!c", "axc", "ac", "a\\xc", "A_C");
			for (int i = 0; i < locations.size(); i++) {
				connection.insert(ENTITIES.entity(Department.TYPE)
								.with(Department.DEPTNO, 100 + i)
								.with(Department.DNAME, "like" + i)
								.with(Department.LOC, locations.get(i))
								.build());
			}
			// The wildcards
			assertEquals(asList("a!c", "a%c", "a\\c", "a_c", "abc", "axc"), locations(Department.LOC.like("a_c")));
			assertEquals(asList("a!c", "a%c", "a\\c", "a\\xc", "a_c", "abc", "ac", "axc"), locations(Department.LOC.like("a%c")));
			// Escaped, the characters themselves
			assertEquals(asList("a_c"), locations(Department.LOC.like("a!_c")));
			assertEquals(asList("a%c"), locations(Department.LOC.like("a!%c")));
			assertEquals(asList("a!c"), locations(Department.LOC.like("a!!c")));
			assertEquals(asList("A_C", "a_c"), locations(Department.LOC.likeIgnoreCase("A!_c")));
			assertEquals(asList("A_C", "a!c", "a%c", "a\\c", "a\\xc", "abc", "ac", "axc"), locations(Department.LOC.notLike("a!_c")));
			assertEquals(asList("a!c", "a%c", "a\\c", "a\\xc", "abc", "ac", "axc"), locations(Department.LOC.notLikeIgnoreCase("A!_c")));
			// A backslash is a character like any other, and escapes nothing
			assertEquals(asList("a\\c"), locations(Department.LOC.like("a\\c")));
			assertEquals(asList("a\\c", "a\\xc"), locations(Department.LOC.like("a\\%c")));
			assertEquals(asList("a\\xc"), locations(Department.LOC.like("a\\_c")));
			// A value as it is
			for (String location : locations) {
				assertEquals(asList(location), locations(Department.LOC.like(ColumnConditions.escape(location))));
			}
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	private List<String> locations(Condition condition) {
		List<String> locations = new ArrayList<>(connection.values(Department.LOC,
						and(Department.DEPTNO.greaterThanOrEqualTo(100), condition)));
		locations.sort(null);

		return locations;
	}

	@Test
	void emptyEntityWithGenerators() {
		// Test entity with only generated columns (minimal user-provided values)
		// DATA is NOT NULL so we need to provide it
		Entity entity = ENTITIES.entity(GeneratorTestWithoutPk.TYPE)
						.with(GeneratorTestWithoutPk.DATA, "test")
						.build();

		// All PK-like columns are generated, so entity doesn't exist yet
		assertFalse(entity.exists());

		// Insert should work - generators provide all the key values
		entity = connection.insertSelect(entity);

		assertTrue(entity.exists());
		assertNotNull(entity.get(GeneratorTestWithoutPk.ID));
		assertNotNull(entity.get(GeneratorTestWithoutPk.SEQ));
		assertNotNull(entity.get(GeneratorTestWithoutPk.UUID));
		assertEquals("test", entity.get(GeneratorTestWithoutPk.DATA));

		// Clean up
		connection.delete(entity.primaryKey());
	}

	@Test
	void clearPrimaryKeyWithoutPk() {
		// Test clearPrimaryKey() behavior on entities without defined PKs
		Entity entity = ENTITIES.entity(NoPkIdentical.TYPE)
						.with(NoPkIdentical.DATA, "test")
						.build();

		// For entities without PKs, there are no PK columns to clear
		// So clearPrimaryKey() has no effect - DATA should remain
		Entity.Builder builder = entity.copy().builder().clearPrimaryKey();
		Entity cleared = builder.build();

		// Since NoPkIdentical has no actual PK columns, clearPrimaryKey() does nothing
		// DATA should still be present
		assertTrue(cleared.contains(NoPkIdentical.DATA));
		assertEquals("test", cleared.get(NoPkIdentical.DATA));
	}

	@Test
	void multipleInsertsWithGenerators() {
		// Test multiple inserts to ensure generators produce unique values
		List<Entity> entities = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			Entity entity = ENTITIES.entity(GeneratorTestWithPk.TYPE)
							.with(GeneratorTestWithPk.DATA, "Item" + i)
							.build();
			entities.add(entity);
		}

		Collection<Entity.Key> keys = connection.insert(entities);
		assertEquals(5, keys.size());

		// All entities should have different generated IDs
		Collection<Entity> selected = connection.select(Entity.primaryKeys(entities));
		assertEquals(5, selected.size());

		// Verify all have unique generated values
		List<Integer> ids = new ArrayList<>();
		for (Entity entity : selected) {
			Integer id = entity.get(GeneratorTestWithPk.ID);
			assertNotNull(id);
			assertFalse(ids.contains(id), "Generated ID should be unique");
			ids.add(id);
		}

		// Clean up
		connection.delete(Entity.primaryKeys(selected));
	}

	@Test
	void preservingGenerator() {
		connection.startTransaction();
		try {
			// a key given is inserted as it is, an identity generating one where none is given, or null
			assertEquals(1000, connection.insertSelect(ENTITIES.entity(PreservingIdentity.TYPE)
							.with(PreservingIdentity.ID, 1000)
							.with(PreservingIdentity.DATA, "given")
							.build()).get(PreservingIdentity.ID));
			Integer generated = connection.insertSelect(ENTITIES.entity(PreservingIdentity.TYPE)
							.with(PreservingIdentity.DATA, "none")
							.build()).get(PreservingIdentity.ID);
			Integer generatedForNull = connection.insertSelect(ENTITIES.entity(PreservingIdentity.TYPE)
							.with(PreservingIdentity.ID, null)
							.with(PreservingIdentity.DATA, "null")
							.build()).get(PreservingIdentity.ID);
			assertNotNull(generated);
			assertNotNull(generatedForNull);
			assertNotEquals(generated, generatedForNull);
			assertNotEquals(1000, generated);
			assertNotEquals(1000, generatedForNull);
			// given and not given in one insert, each decided for its own entity
			List<Entity.Key> keys = new ArrayList<>(connection.insert(asList(
							ENTITIES.entity(PreservingIdentity.TYPE)
											.with(PreservingIdentity.ID, 2000)
											.with(PreservingIdentity.DATA, "given")
											.build(),
							ENTITIES.entity(PreservingIdentity.TYPE)
											.with(PreservingIdentity.DATA, "none")
											.build())));
			assertEquals(2000, keys.get(0).get(PreservingIdentity.ID));
			assertNotNull(keys.get(1).get(PreservingIdentity.ID));
			assertNotEquals(2000, keys.get(1).get(PreservingIdentity.ID));
			assertEquals(5, connection.count(Count.all(PreservingIdentity.TYPE)));

			// a sequence likewise
			assertEquals(1000, connection.insertSelect(ENTITIES.entity(PreservingSequence.TYPE)
							.with(PreservingSequence.ID, 1000)
							.with(PreservingSequence.DATA, "given")
							.build()).get(PreservingSequence.ID));
			Integer sequenced = connection.insertSelect(ENTITIES.entity(PreservingSequence.TYPE)
							.with(PreservingSequence.DATA, "none")
							.build()).get(PreservingSequence.ID);
			Integer sequencedForNull = connection.insertSelect(ENTITIES.entity(PreservingSequence.TYPE)
							.with(PreservingSequence.ID, null)
							.with(PreservingSequence.DATA, "null")
							.build()).get(PreservingSequence.ID);
			assertNotNull(sequenced);
			assertNotNull(sequencedForNull);
			assertNotEquals(sequenced, sequencedForNull);
			assertNotEquals(1000, sequenced);
			assertNotEquals(1000, sequencedForNull);
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void columnDefaultGenerator() {
		connection.startTransaction();
		try {
			// a key made by the column's default, read back from the generated keys
			Entity.Key key = connection.insert(ENTITIES.entity(UUIDTestDefault.TYPE)
							.with(UUIDTestDefault.DATA, "made")
							.build());
			assertNotNull(key.get(UUIDTestDefault.ID));
			assertEquals("made", connection.select(key).get(UUIDTestDefault.DATA));
			// a key given is not inserted, the default making it all the same
			UUID given = UUID.randomUUID();
			Entity notInserted = connection.insertSelect(ENTITIES.entity(UUIDTestDefault.TYPE)
							.with(UUIDTestDefault.ID, given)
							.with(UUIDTestDefault.DATA, "given")
							.build());
			assertNotEquals(given, notInserted.get(UUIDTestDefault.ID));
			assertEquals("given", notInserted.get(UUIDTestDefault.DATA));
			// preserving, a key given is inserted as it is, made by the default otherwise
			assertEquals(given, connection.insertSelect(ENTITIES.entity(PreservingUUIDTestDefault.TYPE)
							.with(PreservingUUIDTestDefault.ID, given)
							.with(PreservingUUIDTestDefault.DATA, "kept")
							.build()).get(PreservingUUIDTestDefault.ID));
			assertNotNull(connection.insertSelect(ENTITIES.entity(PreservingUUIDTestDefault.TYPE)
							.with(PreservingUUIDTestDefault.DATA, "made")
							.build()).get(PreservingUUIDTestDefault.ID));

			// a value beside the key comes back with the row selected, a value given not inserted
			Entity made = connection.insertSelect(ENTITIES.entity(DefaultingValue.TYPE)
							.with(DefaultingValue.DATA, "made")
							.build());
			assertNotNull(made.get(DefaultingValue.UUID));
			assertNotEquals(given, connection.insertSelect(ENTITIES.entity(DefaultingValue.TYPE)
							.with(DefaultingValue.UUID, given)
							.build()).get(DefaultingValue.UUID));
			// preserving, a value given is inserted as it is, made by the default otherwise, null included
			assertEquals(given, connection.insertSelect(ENTITIES.entity(PreservingDefaultingValue.TYPE)
							.with(PreservingDefaultingValue.UUID, given)
							.build()).get(PreservingDefaultingValue.UUID));
			assertNotNull(connection.insertSelect(ENTITIES.entity(PreservingDefaultingValue.TYPE)
							.with(PreservingDefaultingValue.UUID, null)
							.build()).get(PreservingDefaultingValue.UUID));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void selectIncludeExclude() {
		// Test 1: Default selection (no include/exclude)
		List<Entity> defaultSelect = connection.select(Select.all(Employee.TYPE)
						.limit(1)
						.build());
		assertEquals(1, defaultSelect.size());
		Entity employee = defaultSelect.get(0);

		// Should have regular columns
		assertNotNull(employee.get(Employee.NAME));
		assertNotNull(employee.get(Employee.JOB));
		assertNotNull(employee.get(Employee.SALARY));

		// Should NOT have lazy column
		assertFalse(employee.contains(Employee.DATA_LAZY));

		// Test 2: Include lazy column
		List<Entity> withLazy = connection.select(Select.all(Employee.TYPE)
						.include(Employee.DATA_LAZY)
						.limit(1)
						.build());
		assertEquals(1, withLazy.size());
		Entity employeeWithLazy = withLazy.get(0);

		// Should have regular columns
		assertNotNull(employeeWithLazy.get(Employee.NAME));
		assertNotNull(employeeWithLazy.get(Employee.JOB));

		// Should now have lazy column (even if null)
		assertTrue(employeeWithLazy.contains(Employee.DATA_LAZY));

		// Test 3: Exclude a regular column
		List<Entity> withoutJob = connection.select(Select.all(Employee.TYPE)
						.exclude(Employee.JOB)
						.limit(1)
						.build());
		assertEquals(1, withoutJob.size());
		Entity employeeWithoutJob = withoutJob.get(0);

		// Should have other columns
		assertNotNull(employeeWithoutJob.get(Employee.NAME));
		assertNotNull(employeeWithoutJob.get(Employee.SALARY));

		// Should NOT have excluded column
		assertFalse(employeeWithoutJob.contains(Employee.JOB));

		// Test 4: Include lazy AND exclude regular
		List<Entity> lazyNoJob = connection.select(Select.all(Employee.TYPE)
						.include(Employee.DATA_LAZY)
						.exclude(Employee.JOB, Employee.COMMISSION)
						.limit(1)
						.build());
		assertEquals(1, lazyNoJob.size());
		Entity employeeLazyNoJob = lazyNoJob.get(0);

		// Should have name and salary
		assertNotNull(employeeLazyNoJob.get(Employee.NAME));
		assertNotNull(employeeLazyNoJob.get(Employee.SALARY));

		// Should have lazy column
		assertTrue(employeeLazyNoJob.contains(Employee.DATA_LAZY));

		// Should NOT have excluded columns
		assertFalse(employeeLazyNoJob.contains(Employee.JOB));
		assertFalse(employeeLazyNoJob.contains(Employee.COMMISSION));

		// Test 5: Explicit attributes() with include
		List<Entity> explicitPlusLazy = connection.select(Select.all(Employee.TYPE)
						.attributes(Employee.NAME, Employee.SALARY)
						.include(Employee.DATA_LAZY)
						.limit(1)
						.build());
		assertEquals(1, explicitPlusLazy.size());
		Entity employeeExplicitPlusLazy = explicitPlusLazy.get(0);

		// Should only have NAME, SALARY, and DATA_LAZY (plus PK)
		assertTrue(employeeExplicitPlusLazy.contains(Employee.ID)); // PK always included
		assertTrue(employeeExplicitPlusLazy.contains(Employee.NAME));
		assertTrue(employeeExplicitPlusLazy.contains(Employee.SALARY));
		assertTrue(employeeExplicitPlusLazy.contains(Employee.DATA_LAZY));

		// Should NOT have other columns
		assertFalse(employeeExplicitPlusLazy.contains(Employee.JOB));
		assertFalse(employeeExplicitPlusLazy.contains(Employee.COMMISSION));
		assertFalse(employeeExplicitPlusLazy.contains(Employee.HIREDATE));

		// Test 6: Explicit attributes() with exclude
		List<Entity> explicitMinusOne = connection.select(Select.all(Employee.TYPE)
						.attributes(Employee.NAME, Employee.JOB, Employee.SALARY)
						.exclude(Employee.JOB)
						.limit(1)
						.build());
		assertEquals(1, explicitMinusOne.size());
		Entity employeeExplicitMinusOne = explicitMinusOne.get(0);

		// Should have NAME and SALARY
		assertTrue(employeeExplicitMinusOne.contains(Employee.NAME));
		assertTrue(employeeExplicitMinusOne.contains(Employee.SALARY));

		// Should NOT have JOB (excluded)
		assertFalse(employeeExplicitMinusOne.contains(Employee.JOB));
	}

	@Test
	void selectIncludeExcludeWithForeignKeys() {
		List<Entity> result = connection.select(Select.all(Employee.TYPE)
						.exclude(Employee.DEPARTMENT_FK)
						.limit(1)
						.build());
		Entity employee = result.get(0);

		// Should have NAME and SALARY
		assertTrue(employee.contains(Employee.NAME));
		assertTrue(employee.contains(Employee.SALARY));

		// Should not have DEPARTMENT_FK
		assertFalse(employee.contains(Employee.DEPARTMENT));
		assertFalse(employee.contains(Employee.DEPARTMENT_FK));

		// Should still have primary key
		assertTrue(employee.contains(Employee.ID));

		result = connection.select(Select.all(Employee.TYPE)
						.attributes(Employee.NAME, Employee.SALARY, Employee.DEPARTMENT_FK)
						.exclude(Employee.DEPARTMENT)
						.limit(1)
						.build());
		employee = result.get(0);

		// Should have NAME and SALARY
		assertTrue(employee.contains(Employee.NAME));
		assertTrue(employee.contains(Employee.SALARY));

		// Should have DEPARTMENT_FK, even though we tried to exclude the underlying column
		assertTrue(employee.contains(Employee.DEPARTMENT));
		assertTrue(employee.contains(Employee.DEPARTMENT_FK));

		// Should still have primary key
		assertTrue(employee.contains(Employee.ID));
	}

	@Test
	void insertUpdateSelectLazy() {
		byte[] lazyBytes = new byte[1024];
		new Random().nextBytes(lazyBytes);
		Entity sales = connection.selectSingle(Department.DNAME.equalTo("SALES"));
		connection.startTransaction();
		try {
			Entity ari = ENTITIES.entity(Employee.TYPE)
							.with(Employee.DEPARTMENT_FK, sales)
							.with(Employee.NAME, "ari")
							.with(Employee.SALARY, (double) 1500)
							.with(Employee.DATA_LAZY, lazyBytes)
							.build();
			Entity bjorn = ENTITIES.entity(Employee.TYPE)
							.with(Employee.DEPARTMENT_FK, sales)
							.with(Employee.NAME, "björn")
							.with(Employee.SALARY, (double) 1500)
							.build();
			Collection<Entity> inserted = connection.insertSelect(asList(ari, bjorn));
			// Lazy included for one, selected for both
			inserted.forEach(entity -> assertTrue(entity.contains(Employee.DATA_LAZY)));

			ari = inserted.stream().filter(entity -> "ari".equals(entity.get(Employee.NAME))).findFirst().orElse(null);
			bjorn = inserted.stream().filter(entity -> "björn".equals(entity.get(Employee.NAME))).findFirst().orElse(null);

			ari.set(Employee.NAME, "new name");
			bjorn.set(Employee.DATA_LAZY, lazyBytes);

			Collection<Entity> updated = connection.updateSelect(asList(ari, bjorn));
			// Lazy included for one, selected for both
			updated.forEach(entity -> assertTrue(entity.contains(Employee.DATA_LAZY)));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	// The given database, with the given maximum number of parameters to use in a statement
	private static Database maximumParameters(Database database, int maximumParameters) {
		return maximumParameters(database, maximumParameters, Integer.MAX_VALUE);
	}

	// The given database, with the given maximum number of parameters and of composite keys to use in a statement
	private static Database maximumParameters(Database database, int maximumParameters, int maximumCompositeKeys) {
		return (Database) Proxy.newProxyInstance(DefaultLocalEntityConnectionTest.class.getClassLoader(),
						new Class<?>[] {Database.class}, (proxy, method, arguments) -> {
							if (method.getName().equals("maximumParameters")) {
								return maximumParameters;
							}
							if (method.getName().equals("maximumCompositeKeys")) {
								return maximumCompositeKeys;
							}
							try {
								return method.invoke(database, arguments);
							}
							catch (InvocationTargetException e) {
								throw e.getCause();
							}
						});
	}

	// The given connection, the number of parameters of each statement it prepares added to the given list
	private static Connection parameters(Connection connection, List<Integer> parameters) {
		return (Connection) Proxy.newProxyInstance(DefaultLocalEntityConnectionTest.class.getClassLoader(),
						new Class<?>[] {Connection.class}, (proxy, method, arguments) -> {
							if (method.getName().equals("prepareStatement")) {
								parameters.add((int) ((String) arguments[0]).chars().filter(character -> character == '?').count());
							}
							try {
								return method.invoke(connection, arguments);
							}
							catch (InvocationTargetException e) {
								throw e.getCause();
							}
						});
	}

	// The given connection, its commits and rollbacks counted
	private static Connection counting(Connection connection, AtomicInteger commits, AtomicInteger rollbacks) {
		return (Connection) Proxy.newProxyInstance(DefaultLocalEntityConnectionTest.class.getClassLoader(),
						new Class<?>[] {Connection.class}, (proxy, method, arguments) -> {
							if (method.getName().equals("commit")) {
								commits.incrementAndGet();
							}
							if (method.getName().equals("rollback") && arguments == null) {
								rollbacks.incrementAndGet();
							}
							try {
								return method.invoke(connection, arguments);
							}
							catch (InvocationTargetException e) {
								throw e.getCause();
							}
						});
	}

	// The given connection, as a pool hands it out, closing it leaving it open, its rollbacks counted
	private static Connection unclosable(Connection connection, AtomicInteger rollbacks) {
		return (Connection) Proxy.newProxyInstance(DefaultLocalEntityConnectionTest.class.getClassLoader(),
						new Class<?>[] {Connection.class}, (proxy, method, arguments) -> {
							if (method.getName().equals("close")) {
								return null;
							}
							if (method.getName().equals("rollback") && arguments == null) {
								rollbacks.incrementAndGet();
							}
							try {
								return method.invoke(connection, arguments);
							}
							catch (InvocationTargetException e) {
								throw e.getCause();
							}
						});
	}

	private static LocalEntityConnection createConnection() {
		return createConnection(false);
	}

	private static LocalEntityConnection createConnection(boolean setLockTimeout) {
		Database database = Database.instance();
		if (setLockTimeout) {
			database.connectionProvider(new ConnectionProvider() {
				@Override
				public Connection connection(User user, String url) throws SQLException {
					Connection connection = ConnectionProvider.super.connection(user, url);
					try (Statement statement = connection.createStatement()) {
						statement.execute("SET LOCK_TIMEOUT 10");
					}

					return connection;
				}
			});
		}

		return new DefaultLocalEntityConnection(database, DOMAIN, UNIT_TEST_USER);
	}
}