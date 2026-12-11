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
package is.codion.framework.model;

import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.QueryCache;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.model.test.TestDomain;
import is.codion.framework.model.test.TestDomain.Department;
import is.codion.framework.model.test.TestDomain.Employee;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

import static is.codion.framework.model.PersistenceEvents.persistenceEvents;
import static java.util.Arrays.asList;
import static java.util.Collections.singleton;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

public final class DefaultEntityComboBoxModelTest {

	private static final Entities ENTITIES = new TestDomain().entities();

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final EntityConnection CONNECTION = LocalEntityConnection.builder()
					.domain(new TestDomain())
					.user(UNIT_TEST_USER)
					.build();

	@Test
	void validation() {
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.build();

		Entity employee = ENTITIES.entity(Employee.TYPE)
						.with(Employee.ID, -42)
						.with(Employee.NAME, "Noname")
						.build();

		assertThrows(IllegalArgumentException.class, () -> comboBoxModel.items().add(employee));
		assertThrows(IllegalArgumentException.class, () -> comboBoxModel.selection().item().set(employee));

		Entity department = ENTITIES.entity(Department.TYPE)
						.with(Department.ID, -42)
						.with(Department.NAME, "Noname")
						.build();

		comboBoxModel.items().add(department);

		Map<Entity, Entity> replace = new HashMap<>();
		replace.put(department, employee);

		assertThrows(IllegalArgumentException.class, () -> comboBoxModel.items().replace(replace));
	}

	@Test
	void persistenceAware() {
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build();
		comboBoxModel.items().refresh();

		Entity temp = ENTITIES.entity(Employee.TYPE)
						.with(Employee.ID, -42)
						.with(Employee.NAME, "Noname")
						.build();

		PersistenceEvents persistenceEvents = persistenceEvents(Employee.TYPE);
		persistenceEvents.inserted().accept(singletonList(temp));
		assertTrue(comboBoxModel.items().included().contains(temp));

		temp.set(Employee.NAME, "Newname");
		Entity tempUpdated = temp.copy().mutable();
		tempUpdated.save(Employee.NAME);

		Map<Entity, Entity> updated = new HashMap<>();
		updated.put(temp, tempUpdated);

		persistenceEvents.updated().accept(updated);
		comboBoxModel.select(temp.primaryKey());
		assertEquals("Newname", comboBoxModel.selection().item().getOrThrow().get(Employee.NAME));

		persistenceEvents.deleted().accept(singletonList(temp));
		assertFalse(comboBoxModel.items().included().contains(temp));
	}

	@Test
	void persistenceAwareCondition() {
		//with a condition, only the inserted entities passing it are added
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.condition(() -> Employee.JOB.equalTo("MANAGER"))
						.build();
		comboBoxModel.items().refresh();
		Entity blake = CONNECTION.selectSingle(Employee.NAME.equalTo("BLAKE"));
		Entity adams = CONNECTION.selectSingle(Employee.NAME.equalTo("ADAMS"));
		assertEquals("MANAGER", blake.get(Employee.JOB));
		assertNotEquals("MANAGER", adams.get(Employee.JOB));
		comboBoxModel.items().remove(blake);

		persistenceEvents(Employee.TYPE).inserted().accept(asList(blake, adams));
		assertTrue(comboBoxModel.items().contains(blake));
		assertFalse(comboBoxModel.items().contains(adams));
	}

	@Test
	void persistenceAwareConditionUpdate() {
		//with a condition, the updated entities passing it are replaced or added, the rest removed, apart from the selected one
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.condition(() -> Employee.JOB.equalTo("MANAGER"))
						.build();
		comboBoxModel.items().refresh();
		CONNECTION.startTransaction();
		try {
			Entity blake = CONNECTION.selectSingle(Employee.NAME.equalTo("BLAKE"));
			Entity jones = CONNECTION.selectSingle(Employee.NAME.equalTo("JONES"));
			Entity clark = CONNECTION.selectSingle(Employee.NAME.equalTo("CLARK"));
			Entity adams = CONNECTION.selectSingle(Employee.NAME.equalTo("ADAMS"));
			comboBoxModel.selection().item().set(jones);

			Map<Entity, Entity> updated = new HashMap<>();
			//blake renamed, jones and clark no longer managers, adams now one
			updated.put(blake, update(blake, Employee.NAME, "BLAKER"));
			updated.put(jones, update(jones, Employee.JOB, "CLERK"));
			updated.put(clark, update(clark, Employee.JOB, "CLERK"));
			updated.put(adams, update(adams, Employee.JOB, "MANAGER"));
			persistenceEvents(Employee.TYPE).updated().accept(updated);

			//the selected one stays, updated
			assertTrue(comboBoxModel.items().contains(jones));
			assertEquals("CLERK", comboBoxModel.selection().item().getOrThrow().get(Employee.JOB));
			assertFalse(comboBoxModel.items().contains(clark));
			assertTrue(comboBoxModel.items().contains(adams));
			comboBoxModel.select(blake.primaryKey());
			assertEquals("BLAKER", comboBoxModel.selection().item().getOrThrow().get(Employee.NAME));
		}
		finally {
			CONNECTION.rollbackTransaction();
		}
	}

	private static <T> Entity update(Entity entity, Attribute<T> attribute, T value) {
		Entity copy = entity.copy().mutable();
		copy.set(attribute, value);

		return CONNECTION.updateSelect(copy);
	}

	@Test
	void builderReuseProducesIndependentModels() {
		EntityComboBoxModel.Builder<?> builder = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION);
		EntityComboBoxModel modelA = builder.build();
		EntityComboBoxModel modelB = builder.build();
		//each built model gets its own query state, they must not share the condition Value
		assertNotSame(modelA.condition(), modelB.condition());
		modelA.condition().set(() -> Employee.JOB.equalTo("MANAGER"));
		modelA.items().refresh();
		modelB.items().refresh();
		assertEquals(3, modelA.items().included().size());//three managers
		assertEquals(16, modelB.items().included().size());//all employees, unaffected by modelA's condition
	}

	@Test
	void persistenceUpdateRefreshesSelection() {
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build();
		comboBoxModel.items().refresh();
		Entity blake = CONNECTION.selectSingle(Employee.NAME.equalTo("BLAKE"));
		comboBoxModel.select(blake.primaryKey());
		Entity selected = comboBoxModel.selection().item().getOrThrow();

		Entity updated = selected.copy().mutable();
		updated.set(Employee.NAME, "BLAKISH");

		Map<Entity, Entity> updateMap = new HashMap<>();
		updateMap.put(selected, updated);
		persistenceEvents(Employee.TYPE).updated().accept(updateMap);
		//the selected item reflects the update in place, without re-selecting
		assertEquals("BLAKISH", comboBoxModel.selection().item().getOrThrow().get(Employee.NAME));
	}

	@Test
	void persistenceUpdateStaleKey() {
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build();
		comboBoxModel.items().refresh();
		Entity blake = CONNECTION.selectSingle(Employee.NAME.equalTo("BLAKE"));
		Entity adams = CONNECTION.selectSingle(Employee.NAME.equalTo("ADAMS"));
		//blake's key changed to that of adams, whom the model holds, stale, the key being unique
		Entity updated = blake.copy().mutable();
		updated.set(Employee.ID, adams.get(Employee.ID));
		Map<Entity, Entity> updateMap = new HashMap<>();
		updateMap.put(blake, updated);
		persistenceEvents(Employee.TYPE).updated().accept(updateMap);
		assertFalse(comboBoxModel.items().contains(blake));
		assertEquals(1, comboBoxModel.items().get().stream()
						.filter(entity -> entity.equals(adams))
						.count());
		assertEquals("BLAKE", comboBoxModel.items().get().stream()
						.filter(entity -> entity.equals(adams))
						.findFirst()
						.orElseThrow(IllegalStateException::new)
						.get(Employee.NAME));
	}

	@Test
	void linkPreservesPresetKeysWhenMasterUnrefreshed() {
		EntityComboBoxModel employeeComboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION).build();
		employeeComboBoxModel.items().refresh();
		Entity.Key accountingKey = ENTITIES.primaryKey(Department.TYPE, 10);
		employeeComboBoxModel.filter().get(Employee.DEPARTMENT_FK).set(accountingKey);
		assertEquals(7, employeeComboBoxModel.items().included().size());//seven in accounting
		//link an unrefreshed (empty, no selection) master, the pre-set keys must survive
		EntityComboBoxModel departmentComboBoxModel = EntityComboBoxModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION).build();
		employeeComboBoxModel.filter().get(Employee.DEPARTMENT_FK).link(departmentComboBoxModel);
		assertEquals(new HashSet<>(singleton(accountingKey)),
						new HashSet<>(employeeComboBoxModel.filter().get(Employee.DEPARTMENT_FK).get()));
		assertEquals(7, employeeComboBoxModel.items().included().size());
	}

	@Test
	void attributesDefensivelyCopied() {
		List<Attribute<?>> attributes = new ArrayList<>();
		attributes.add(Employee.NAME);
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.attributes(attributes)
						.build();
		attributes.add(Employee.JOB);//mutate the caller's collection after build
		comboBoxModel.items().refresh();
		Entity employee = comboBoxModel.items().get().iterator().next();
		assertTrue(employee.contains(Employee.NAME));
		assertFalse(employee.contains(Employee.JOB));//unaffected by the post-build mutation
	}

	@Test
	void constructorNullEntityType() {
		assertThrows(NullPointerException.class, () -> EntityComboBoxModel.builder().entityType(null));
		assertThrows(NullPointerException.class, () -> EntityComboBoxModel.builder().foreignKey(null));
	}

	@Test
	void constructorNullConnectionProvider() {
		assertThrows(NullPointerException.class, () -> EntityComboBoxModel.builder().entityType(Employee.TYPE).connection(null));
	}

	@Test
	void foreignKeyFilter() {
		Entities entities = CONNECTION.entities();
		EntityComboBoxModel departmentComboBoxModel = EntityComboBoxModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION).build();
		EntityComboBoxModel managerComboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.nullable(true)
						.condition(() -> Employee.JOB.in("MANAGER", "PRESIDENT"))
						.filterSelected(true)
						.selectedItem(CONNECTION.selectSingle(Employee.NAME.equalTo("BLAKE")))
						.filter(Employee.DEPARTMENT_FK, departmentComboBoxModel)
						.build();
		EntityComboBoxModel employeeComboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.filterSelected(true)
						.filter(Employee.MGR_FK, managerComboBoxModel)
						.build();
		managerComboBoxModel.selection().clear();
		employeeComboBoxModel.items().refresh();
		employeeComboBoxModel.filter().get(Employee.DEPARTMENT_FK).strict().set(true);
		assertEquals(0, employeeComboBoxModel.items().included().size());
		assertEquals(16, employeeComboBoxModel.items().excluded().size());
		assertTrue(managerComboBoxModel.items().nullable());
		assertEquals(0, managerComboBoxModel.items().included().size());
		assertEquals(4, managerComboBoxModel.items().excluded().size());
		assertFalse(departmentComboBoxModel.items().included().contains(null));
		assertEquals(4, departmentComboBoxModel.items().included().size());
		assertEquals(0, departmentComboBoxModel.items().excluded().size());

		departmentComboBoxModel.select(entities.primaryKey(Department.TYPE, 10));
		//three managers in the accounting department
		assertEquals(3, managerComboBoxModel.items().included().size());
		assertEquals(1, managerComboBoxModel.items().excluded().size());

		managerComboBoxModel.select(entities.primaryKey(Employee.TYPE, 5));//Blake, Manager, Accounting
		assertEquals(5, employeeComboBoxModel.items().included().size());
		assertEquals(11, employeeComboBoxModel.items().excluded().size());

		employeeComboBoxModel.select(entities.primaryKey(Employee.TYPE, 7));//Scott, Analyst, Research
		assertEquals(3, managerComboBoxModel.selection().item().getOrThrow().get(Employee.ID));//Jones, Manager, Research
		assertEquals(20, departmentComboBoxModel.selection().item().getOrThrow().get(Department.ID));// Research
		//one manager in the research department
		assertEquals(1, managerComboBoxModel.items().included().size());
		assertEquals(3, managerComboBoxModel.items().excluded().size());
		//six employees under Jones
		assertEquals(6, employeeComboBoxModel.items().included().size());
		assertEquals(10, employeeComboBoxModel.items().excluded().size());

		departmentComboBoxModel.select(entities.primaryKey(Department.TYPE, 40));// Operations
		//no managers or employees in the Operations department
		assertEquals(0, managerComboBoxModel.items().included().size());
		assertEquals(4, managerComboBoxModel.items().excluded().size());
		assertEquals(0, employeeComboBoxModel.items().included().size());
		assertEquals(16, employeeComboBoxModel.items().excluded().size());
	}

	@Test
	void buildFromForeignKey() {
		EntityComboBoxModel employeeComboBoxModel = EntityComboBoxModel.builder()
						.foreignKey(Employee.MGR_FK)
						.connection(CONNECTION)
						.condition(() -> Employee.JOB.in("MANAGER"))
						.build();
		// Foreign key is nullable
		assertTrue(employeeComboBoxModel.items().nullable());
		employeeComboBoxModel.items().refresh();
		Entity entity = employeeComboBoxModel.items().included().get(0);
		// Foreign key included attributes specified, should only contain NAME, JOB (and MGR_FK)
		assertTrue(entity.contains(Employee.NAME));
		assertTrue(entity.contains(Employee.JOB));
		assertFalse(entity.contains(Employee.HIREDATE));
		assertFalse(entity.contains(Employee.SALARY));

		EntityComboBoxModel departmentComboBoxModel = EntityComboBoxModel.builder()
						.foreignKey(Employee.DEPARTMENT_FK)
						.connection(CONNECTION).build();
		// Foreign key is not nullable
		assertFalse(departmentComboBoxModel.items().included().contains(null));
	}

	@Test
	void buildFromForeignKeyReferencingNonKeyColumn() {
		EntityConnection connection = LocalEntityConnection.builder()
						.domain(new NonKeyReferenceDomain())
						.user(UNIT_TEST_USER)
						.build();
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.foreignKey(NonKeyReferenceDomain.Employee.DEPARTMENT_FK)
						.connection(connection)
						.build();
		comboBoxModel.items().refresh();
		Entity department = comboBoxModel.items().get().stream()
						.filter(Objects::nonNull)
						.findFirst()
						.orElseThrow(IllegalStateException::new);
		// the location included, the referenced number selected along with it
		assertTrue(department.contains(NonKeyReferenceDomain.Department.LOCATION));
		assertTrue(department.contains(NonKeyReferenceDomain.Department.NUMBER));
		Entity employee = connection.entities().entity(NonKeyReferenceDomain.Employee.TYPE).build();
		employee.set(NonKeyReferenceDomain.Employee.DEPARTMENT_FK, department);
		assertEquals(department.get(NonKeyReferenceDomain.Department.NUMBER), employee.get(NonKeyReferenceDomain.Employee.DEPARTMENT));
		assertNotNull(employee.get(NonKeyReferenceDomain.Employee.DEPARTMENT));
	}

	@Test
	void foreignKeyFilterWithIncludedAttributes() {
		// the manager foreign key includes the name, job and manager, not the department
		EntityComboBoxModel managers = EntityComboBoxModel.builder()
						.foreignKey(Employee.MGR_FK)
						.connection(CONNECTION)
						.build();
		EntityComboBoxModel departments = EntityComboBoxModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.build();
		managers.filter().get(Employee.DEPARTMENT_FK).link(departments);
		managers.items().refresh();//refreshes both
		// the department column selected, though not included, so the department filters
		assertTrue(managers.items().get().stream().allMatch(employee -> employee.contains(Employee.DEPARTMENT)));
		assertTrue(managers.items().get().stream().noneMatch(employee -> employee.contains(Employee.HIREDATE)));
		departments.select(CONNECTION.entities().primaryKey(Department.TYPE, 20));
		assertEquals(CONNECTION.select(Employee.DEPARTMENT.equalTo(20)).size(), managers.items().included().size());
		// and the manager selected selects its department
		Entity allen = managers.items().get().stream()
						.filter(employee -> "ALLEN".equals(employee.get(Employee.NAME)))
						.findFirst()
						.orElseThrow();
		managers.selection().item().set(allen);
		assertEquals(allen.get(Employee.DEPARTMENT), departments.selection().item().getOrThrow().get(Department.ID));
	}

	@Test
	void foreignKeyFilterComboBoxModel() {
		EntityComboBoxModel employeeComboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.nullable(true)
						.build();
		EntityComboBoxModel departmentComboBoxModel = EntityComboBoxModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION).build();
		employeeComboBoxModel.filter().get(Employee.DEPARTMENT_FK).link(departmentComboBoxModel);
		employeeComboBoxModel.items().refresh();//refreshes both
		assertFalse(departmentComboBoxModel.items().included().contains(null));
		assertEquals(0, employeeComboBoxModel.items().included().size());
		Entity.Key accountingKey = CONNECTION.entities().primaryKey(Department.TYPE, 10);
		departmentComboBoxModel.select(accountingKey);
		assertEquals(7, employeeComboBoxModel.items().included().size());
		departmentComboBoxModel.selection().item().set(null);
		assertEquals(0, employeeComboBoxModel.items().included().size());
		Entity.Key salesKey = CONNECTION.entities().primaryKey(Department.TYPE, 30);
		departmentComboBoxModel.select(salesKey);
		assertEquals(4, employeeComboBoxModel.items().included().size());
		employeeComboBoxModel.selection().item().set(employeeComboBoxModel.items().included().get().get(1));
		employeeComboBoxModel.selection().item().set(null);
	}

	@Test
	void linkSearchModelKeepsReferencedEntity() {
		// the department not loaded, as with the foreign key value an editor sets, the entity it references by key only
		Entity scott = CONNECTION.selectSingle(Select.where(Employee.NAME.equalTo("SCOTT"))
						.referenceDepth(0)
						.build());
		assertNull(scott.get(Employee.DEPARTMENT_FK));
		Entity research = CONNECTION.selectSingle(Department.ID.equalTo(20));
		EntitySearchModel departments = EntitySearchModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.build();
		EntityComboBoxModel employees = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build();
		employees.filter().get(Employee.DEPARTMENT_FK).link(departments);
		departments.selection().entity().set(research);
		employees.selection().item().set(scott);
		// the department held not replaced by one holding only its key
		assertSame(research, departments.selection().entity().get());
		// not held, the department referenced is selected as such
		departments.selection().clear();
		employees.selection().item().clear();
		employees.selection().item().set(scott);
		assertEquals(research.primaryKey(), departments.selection().entity().getOrThrow().primaryKey());
	}

	@Test
	void linkSearchModel() {
		EntityComboBoxModel employees = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build();
		employees.items().refresh();
		int all = employees.items().included().size();
		Entity sales = CONNECTION.selectSingle(Department.NAME.equalTo("SALES"));
		Entity accounting = CONNECTION.selectSingle(Department.NAME.equalTo("ACCOUNTING"));
		EntitySearchModel departments = EntitySearchModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.build();
		departments.selection().entity().set(sales);
		ForeignKeyFilter filter = employees.filter().get(Employee.DEPARTMENT_FK);
		filter.link(departments);
		assertEquals(singleton(sales.primaryKey()), new HashSet<>(filter.get()));
		assertTrue(employees.items().included().get().stream().allMatch(employee -> employee.entity(Employee.DEPARTMENT_FK).equals(sales)));
		departments.selection().entity().set(accounting);
		assertTrue(employees.items().included().get().stream().allMatch(employee -> employee.entity(Employee.DEPARTMENT_FK).equals(accounting)));
		// strict, no master selection, nothing
		departments.selection().clear();
		assertEquals(0, employees.items().included().size());
		filter.strict().set(false);
		assertEquals(all, employees.items().included().size());
		// the entity selected selects the one it references in the master
		Entity blake = CONNECTION.selectSingle(Employee.NAME.equalTo("BLAKE"));
		Entity blakesDepartment = blake.entity(Employee.DEPARTMENT_FK);
		employees.selection().item().set(blake);
		assertEquals(blakesDepartment, departments.selection().entity().get());
		assertTrue(employees.items().included().get().stream().allMatch(employee -> employee.entity(Employee.DEPARTMENT_FK).equals(blakesDepartment)));

		// linked when built
		EntityComboBoxModel built = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.filter(Employee.DEPARTMENT_FK, departments)
						.build();
		built.items().refresh();
		assertFalse(built.items().included().get().isEmpty());
		assertTrue(built.items().included().get().stream().allMatch(employee -> employee.entity(Employee.DEPARTMENT_FK).equals(blakesDepartment)));
		EntitySearchModel employeeSearch = EntitySearchModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.build();
		assertThrows(IllegalArgumentException.class, () -> filter.link(employeeSearch));
		assertThrows(IllegalArgumentException.class, () -> EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.filter(Employee.DEPARTMENT_FK, employeeSearch));
	}

	@Test
	void setForeignKeyFilterEntities() {
		EntityComboBoxModel employeeComboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION).build();
		employeeComboBoxModel.items().refresh();
		Entity blake = employeeComboBoxModel.connection().selectSingle(Employee.NAME.equalTo("BLAKE"));
		assertThrows(IllegalArgumentException.class, () -> employeeComboBoxModel.filter().get(Employee.DEPARTMENT_FK).set(blake.primaryKey()));

		employeeComboBoxModel.filter().get(Employee.MGR_FK).set(blake.primaryKey());
		assertEquals(5, employeeComboBoxModel.items().included().size());
		for (int i = 0; i < employeeComboBoxModel.items().included().size(); i++) {
			Entity item = employeeComboBoxModel.items().included().get().get(i);
			assertEquals(item.entity(Employee.MGR_FK), blake);
		}

		Entity sales = employeeComboBoxModel.connection().selectSingle(Department.NAME.equalTo("SALES"));
		employeeComboBoxModel.filter().get(Employee.DEPARTMENT_FK).set(sales.primaryKey());
		assertEquals(2, employeeComboBoxModel.items().included().size());
		for (int i = 0; i < employeeComboBoxModel.items().included().size(); i++) {
			Entity item = employeeComboBoxModel.items().included().get().get(i);
			assertEquals(item.entity(Employee.DEPARTMENT_FK), sales);
			assertEquals(item.entity(Employee.MGR_FK), blake);
		}

		Entity accounting = employeeComboBoxModel.connection().selectSingle(Department.NAME.equalTo("ACCOUNTING"));
		EntityComboBoxModel deptComboBoxModel = EntityComboBoxModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.selectedItem(accounting)
						.build();
		employeeComboBoxModel.filter().get(Employee.DEPARTMENT_FK).link(deptComboBoxModel);
		assertEquals(3, employeeComboBoxModel.items().included().size());
		for (int i = 0; i < employeeComboBoxModel.items().included().size(); i++) {
			Entity item = employeeComboBoxModel.items().included().get().get(i);
			assertEquals(item.entity(Employee.DEPARTMENT_FK), accounting);
			assertEquals(item.entity(Employee.MGR_FK), blake);
		}
		employeeComboBoxModel.items().get().stream()
						.filter(employee -> employee.entity(Employee.DEPARTMENT_FK).equals(accounting))
						.findFirst()
						.ifPresent(employeeComboBoxModel.selection().item()::set);
		assertEquals(accounting, deptComboBoxModel.selection().item().get());

		//non strict filtering
		employeeComboBoxModel.filter().get(Employee.MGR_FK).strict().set(false);//now shows employees without a manager, as in, Mr King
		employeeComboBoxModel.filter().get(Employee.DEPARTMENT_FK).clear();
		assertEquals(6, employeeComboBoxModel.items().included().size());
		boolean kingFound = false;
		for (int i = 0; i < employeeComboBoxModel.items().included().size(); i++) {
			Entity item = employeeComboBoxModel.items().included().get().get(i);
			if (Objects.equals(item.get(Employee.NAME), "KING")) {
				kingFound = true;
			}
			else {
				assertEquals(item.entity(Employee.MGR_FK), blake);
			}
		}
		assertTrue(kingFound);

		employeeComboBoxModel.filter().predicate().set(entity -> false);
		assertEquals(0, employeeComboBoxModel.items().included().size());
	}

	@Test
	void setSelectedEntityByKey() {
		Entity clark = CONNECTION.selectSingle(Employee.NAME.equalTo("CLARK"));
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.selectedItem(clark)
						.build();
		comboBoxModel.items().refresh();
		comboBoxModel.select(clark.primaryKey());
		assertEquals(clark, comboBoxModel.selection().item().get());
		comboBoxModel.selection().item().set(null);
		assertNull(comboBoxModel.selection().item().get());
		comboBoxModel.filter().predicate().set(entity -> false);
		comboBoxModel.select(clark.primaryKey());
		assertEquals(clark, comboBoxModel.selection().item().get());
		Entity.Key nobodyPK = ENTITIES.primaryKey(Employee.TYPE, -1);
		comboBoxModel.select(nobodyPK);
		assertEquals(clark, comboBoxModel.selection().item().get());
	}

	@Test
	void setSelectedEntityByPrimaryKeyNullValue() {
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION).build();
		assertThrows(NullPointerException.class, () -> comboBoxModel.select(null));
	}

	@Test
	void refresh() {
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.refresh(true)
						.build();
		assertEquals(16, comboBoxModel.items().size());
	}

	@Test
	void selectorValue() {
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION).build();
		comboBoxModel.items().refresh();
		assertThrows(IllegalArgumentException.class, () -> comboBoxModel.selector(Department.ID));
		Value<Integer> empIdValue = comboBoxModel.selector(Employee.ID);
		assertNull(empIdValue.get());
		Entity.Key jonesKey = comboBoxModel.connection().entities().primaryKey(Employee.TYPE, 5);
		comboBoxModel.select(jonesKey);
		assertEquals(5, empIdValue.get());
		comboBoxModel.selection().item().set(null);
		assertNull(empIdValue.get());
		empIdValue.set(10);
		assertEquals("ADAMS", comboBoxModel.selection().item().getOrThrow().get(Employee.NAME));
		empIdValue.clear();
		assertNull(comboBoxModel.selection().item().get());
	}

	@Test
	void attributes() {
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.attributes(Arrays.asList(Employee.NAME, Employee.DEPARTMENT_FK))
						.build();
		comboBoxModel.items().refresh();
		for (Entity emp : comboBoxModel.items().get()) {
			assertTrue(emp.contains(Employee.ID));
			assertTrue(emp.contains(Employee.NAME));
			assertTrue(emp.contains(Employee.DEPARTMENT));
			assertTrue(emp.contains(Employee.DEPARTMENT_FK));
			assertFalse(emp.contains(Employee.JOB));
			// the foreign key columns always included
			assertTrue(emp.contains(Employee.MGR));
			assertFalse(emp.contains(Employee.COMMISSION));
			assertFalse(emp.contains(Employee.HIREDATE));
			assertFalse(emp.contains(Employee.SALARY));
		}
		comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION).build();
		comboBoxModel.items().refresh();
		for (Entity emp : comboBoxModel.items().get()) {
			assertTrue(emp.contains(Employee.ID));
			assertTrue(emp.contains(Employee.NAME));
			assertTrue(emp.contains(Employee.DEPARTMENT));
			assertTrue(emp.contains(Employee.DEPARTMENT_FK));
			assertTrue(emp.contains(Employee.JOB));
			assertTrue(emp.contains(Employee.MGR));
			assertTrue(emp.contains(Employee.COMMISSION));
			assertTrue(emp.contains(Employee.HIREDATE));
			assertTrue(emp.contains(Employee.SALARY));
		}
	}

	@Test
	void test() {
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION).build();
		AtomicInteger refreshed = new AtomicInteger();
		Runnable refreshListener = refreshed::incrementAndGet;
		comboBoxModel.items().refresher().result().addListener(refreshListener);
		assertEquals(Employee.TYPE, comboBoxModel.entityDefinition().type());
		comboBoxModel.toString();
		assertEquals(0, comboBoxModel.items().included().size());
		assertNull(comboBoxModel.selectedItem());
		comboBoxModel.items().refresh();
		assertTrue(comboBoxModel.items().included().size() > 0);
		assertFalse(comboBoxModel.items().cleared());

		Entity clark = comboBoxModel.connection().selectSingle(Employee.NAME.equalTo("CLARK"));
		comboBoxModel.selection().item().set(clark);
		assertEquals(clark, comboBoxModel.selection().item().get());

		comboBoxModel.items().clear();
		assertEquals(0, comboBoxModel.items().included().size());

		comboBoxModel.condition().set(() -> null);
		assertThrows(IllegalArgumentException.class, comboBoxModel.items()::refresh);
		comboBoxModel.condition().set(Department.NAME::isNotNull);
		assertThrows(IllegalArgumentException.class, comboBoxModel.items()::refresh);
		comboBoxModel.condition().set(Employee.ENAME_CLARK::get);
		comboBoxModel.filter().get(Employee.DEPARTMENT_FK).set(singleton(ENTITIES.primaryKey(Department.TYPE, 10)));//accounting
		assertThrows(UnsupportedOperationException.class, () -> comboBoxModel.items().included().predicate().set(entity -> false));

		comboBoxModel.items().refresh();
		assertEquals(1, comboBoxModel.items().included().size());
		assertEquals(2, refreshed.get());
		comboBoxModel.condition().clear();
		comboBoxModel.items().refresh();
		assertEquals(7, comboBoxModel.items().included().size());// 7 in acounting
		assertEquals(3, refreshed.get());
		comboBoxModel.items().refresher().result().removeListener(refreshListener);
	}

	@Test
	void orderBy() {
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.orderBy(OrderBy.ascending(Employee.NAME))
						.build();
		comboBoxModel.items().refresh();
		assertEquals("ADAMS", comboBoxModel.items().included().get().get(0).get(Employee.NAME));
		comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.orderBy(OrderBy.descending(Employee.NAME))
						.build();
		comboBoxModel.items().refresh();
		assertEquals("WARD", comboBoxModel.items().included().get().get(0).get(Employee.NAME));
	}

	@Test
	void orderByForeignKeyFilter() {
		//the order of the query survives foreign key filtering
		EntityComboBoxModel departmentComboBoxModel = EntityComboBoxModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.build();
		departmentComboBoxModel.items().refresh();
		EntityComboBoxModel employeeComboBoxModel = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.orderBy(OrderBy.descending(Employee.NAME))
						.filter(Employee.DEPARTMENT_FK, departmentComboBoxModel)
						.build();
		//not strict, all included without a department selected
		employeeComboBoxModel.filter().get(Employee.DEPARTMENT_FK).strict().set(false);
		employeeComboBoxModel.items().refresh();
		List<Entity> ordered = employeeComboBoxModel.items().included().get();
		assertEquals(16, ordered.size());
		departmentComboBoxModel.select(CONNECTION.entities().primaryKey(Department.TYPE, 10));
		assertTrue(employeeComboBoxModel.items().included().size() < ordered.size());
		departmentComboBoxModel.selection().clear();
		assertEquals(ordered, employeeComboBoxModel.items().included().get());
	}

	@Test
	void comparator() {
		EntityComboBoxModel comboBoxModel = EntityComboBoxModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.comparator(Comparator.comparing(employee -> employee.get(Department.ID)))
						.build();
		comboBoxModel.items().refresh();

		EntityConnection connection = CONNECTION;

		assertEquals(0, comboBoxModel.items().included().indexOf(connection.selectSingle(Department.NAME.equalTo("ACCOUNTING"))));
		assertEquals(1, comboBoxModel.items().included().indexOf(connection.selectSingle(Department.NAME.equalTo("RESEARCH"))));
		assertEquals(2, comboBoxModel.items().included().indexOf(connection.selectSingle(Department.NAME.equalTo("SALES"))));
		assertEquals(3, comboBoxModel.items().included().indexOf(connection.selectSingle(Department.NAME.equalTo("OPERATIONS"))));
	}

	@Test
	void nullCaption() {
		EntityComboBoxModel model = EntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.nullable(true)
						.build();
		model.items().refresh();
		assertTrue(model.items().nullable());
		assertEquals("-", model.selectedItem().toString());
		assertNull(model.selection().item().get());
	}

	@Test
	void refreshWithinQueryCacheScope() {
		// The query cache's motivating scenario: several combo box models over the same
		// lookup entities, initialized in one scope, selecting identical rows.
		EntityConnection connection = CONNECTION;
		EntityComboBoxModel departments = EntityComboBoxModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.build();
		EntityComboBoxModel moreDepartments = EntityComboBoxModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.build();

		try (QueryCache cache = connection.cacheQueries()) {
			departments.items().refresh();
			moreDepartments.items().refresh();
		}

		Entity department = departments.items().get().stream()
						.filter(Objects::nonNull)
						.findFirst()
						.orElseThrow(IllegalStateException::new);

		// cached entities reach the model layer immutable
		assertFalse(department.mutable());

		// selecting one and using it as a foreign key value on a mutable entity works
		departments.selection().item().set(department);
		Entity employee = ENTITIES.entity(Employee.TYPE)
						.with(Employee.NAME, "Name")
						.with(Employee.DEPARTMENT_FK, department)
						.build();
		assertTrue(employee.mutable());
		assertEquals(department, employee.get(Employee.DEPARTMENT_FK));

		// and the model still refreshes normally outside the scope, with mutable entities
		departments.items().refresh();
		assertTrue(departments.items().get().stream()
						.filter(Objects::nonNull)
						.allMatch(Entity::mutable));
	}
}
