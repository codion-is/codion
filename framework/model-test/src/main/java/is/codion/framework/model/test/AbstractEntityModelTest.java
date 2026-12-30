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
 * Copyright (c) 2008 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.model.test;

import is.codion.common.model.condition.ConditionModel;
import is.codion.common.reactive.value.Value;
import is.codion.common.reactive.value.ValueSet;
import is.codion.common.utilities.Operator;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.exception.EntityValidationException;
import is.codion.framework.model.EntityEditModel;
import is.codion.framework.model.EntityEditor;
import is.codion.framework.model.EntityModel;
import is.codion.framework.model.EntityTableModel;
import is.codion.framework.model.ForeignKeyModelLink;
import is.codion.framework.model.ModelLink;
import is.codion.framework.model.test.TestDomain.Department;
import is.codion.framework.model.test.TestDomain.Employee;

import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

import static java.util.Arrays.asList;
import static java.util.Collections.singleton;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * A base class for testing {@link EntityModel} subclasses.
 * @param <M> the {@link EntityModel} type
 * @param <E> the {@link EntityEditModel} type
 * @param <T> the {@link EntityTableModel} type
 * @param <R> the {@link EntityEditor} type
 */
public abstract class AbstractEntityModelTest<M extends EntityModel<M, E, T, R>,
				E extends EntityEditModel<R>, T extends EntityTableModel<E, R>, R extends EntityEditor<R>> {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	protected static final EntityConnection CONNECTION = LocalEntityConnection.builder()
					.user(UNIT_TEST_USER)
					.domain(new TestDomain())
					.build();

	@Test
	public void updatePrimaryKey() throws EntityValidationException {
		M departmentModel = createDepartmentModel();
		if (!departmentModel.containsTableModel()) {
			return;
		}
		departmentModel.tableModel().items().refresh();
		E deptEditModel = departmentModel.editModel();
		T deptTableModel = departmentModel.tableModel();
		Entity.Key operationsKey = deptEditModel.entities().primaryKey(Department.TYPE, 40);//operations
		deptTableModel.select(singletonList(operationsKey));

		assertTrue(deptTableModel.selection().present().is());
		deptEditModel.editor().value(Department.ID).set(80);
		assertTrue(deptTableModel.selection().present().is());
		deptEditModel.editor().update();

		assertTrue(deptTableModel.selection().present().is());
		Entity operations = deptTableModel.selection().item().get();
		assertEquals(80, operations.get(Department.ID));

		M employeeModel = departmentModel.detail().get(Employee.TYPE);
		if (employeeModel.containsTableModel()) {
			//the selection holds the updated entity, whose primary key differs from the previous one,
			//so it notifies, carrying the detail's foreign key condition along with it
			assertEquals(singleton(operations), employeeModel.tableModel().query()
							.conditions().get(Employee.DEPARTMENT_FK).operands().in().get());
		}

		deptTableModel.items().included().predicate().set(item ->
						!Objects.equals(80, item.get(Department.ID)));

		deptEditModel.editor().entity().set(operations);
		deptEditModel.editor().value(Department.ID).set(40);
		deptEditModel.editor().update();

		deptTableModel.items().filter();

		assertTrue(deptTableModel.items().excluded().get().isEmpty());
	}

	@Test
	public void detailModels() throws EntityValidationException {
		M departmentModel = createDepartmentModel();
		assertEquals(1, departmentModel.detail().active().size());
		departmentModel.detail().active(departmentModel.detail().get(Employee.TYPE)).set(false);
		assertTrue(departmentModel.detail().active().isEmpty());
		departmentModel.detail().active(departmentModel.detail().get(Employee.TYPE)).set(true);
	}

	@Test
	public void detailModelNotFound() {
		M departmentModel = createDepartmentModel();
		assertThrows(IllegalArgumentException.class, () -> departmentModel.detail().get(Department.TYPE));
	}

	@Test
	public void clear() {
		M departmentModel = createDepartmentModel();
		if (!departmentModel.containsTableModel()) {
			return;
		}
		departmentModel.tableModel().items().refresh();
		assertTrue(departmentModel.tableModel().items().included().size() > 0);

		M employeeModel = departmentModel.detail().get(Employee.TYPE);
		employeeModel.tableModel().items().refresh();
		assertTrue(employeeModel.tableModel().items().included().size() > 0);

		departmentModel.detail().get().keySet().forEach(detailModel -> detailModel.tableModel().items().clear());
		assertEquals(0, employeeModel.tableModel().items().included().size());

		departmentModel.tableModel().items().clear();
		assertEquals(0, departmentModel.tableModel().items().included().size());
	}

	@Test
	public void clearEditModelClearTableSelection() {
		M departmentModel = createDepartmentModel();
		if (!departmentModel.containsTableModel()) {
			return;
		}
		departmentModel.tableModel().items().refresh();
		departmentModel.tableModel().selection().indexes().set(asList(1, 2, 3));
		assertTrue(departmentModel.tableModel().selection().present().is());
		assertTrue(departmentModel.editor().entity().exists().is());
		departmentModel.editor().entity().defaults();
		assertFalse(departmentModel.tableModel().selection().present().is());
	}

	@Test
	public void editModel() {
		M departmentModel = createDepartmentModel();
		assertNotNull(departmentModel.editModel());
	}

	@Test
	public void detailModel() {
		M departmentModel = createDepartmentModel();
		departmentModel.detail().get((Class<? extends M>) departmentModel.detail().get(Employee.TYPE).getClass());
		M detailModel = departmentModel.detail().get(Employee.TYPE);
		assertTrue(departmentModel.detail().contains(detailModel));
		assertEquals(1, departmentModel.detail()
						.get()
						.size(), "Only one detail EntityModel<EditModel, TableModel>should be in DepartmentModel");
		assertEquals(1, departmentModel.detail().active().size());

		departmentModel.detail().get(Employee.TYPE);

		assertTrue(departmentModel.detail().active().contains(departmentModel.detail().get(Employee.TYPE)));
		assertNotNull(departmentModel.detail().get(Employee.TYPE));
		if (!departmentModel.containsTableModel()) {
			return;
		}

		departmentModel.tableModel().items().refresh();
		departmentModel.detail().get(Employee.TYPE).tableModel().items().refresh();
		assertTrue(departmentModel.detail().get(Employee.TYPE).tableModel().items().included().size() > 0);

		EntityConnection connection = departmentModel.connection();
		Entity department = connection.selectSingle(Department.NAME.equalTo("SALES"));

		departmentModel.tableModel().selection().item().set(department);

		List<Entity> salesEmployees = connection.select(Employee.DEPARTMENT_FK.equalTo(department));
		assertFalse(salesEmployees.isEmpty());
		departmentModel.tableModel().selection().item().set(department);
		Collection<Entity> employeesFromDetailModel =
						departmentModel.detail().get(Employee.TYPE).tableModel().items().get();
		assertTrue(salesEmployees.containsAll(employeesFromDetailModel), "Filtered list should contain all employees for department");
	}

	@Test
	public void addSameDetailModelTwice() {
		M model = createDepartmentModelWithoutDetailModel();
		M employeeModel = createEmployeeModel();
		assertThrows(IllegalArgumentException.class, () -> model.detail().add(employeeModel, employeeModel));
	}

	@Test
	public void addModelAsItsOwnDetailModel() {
		M model = createDepartmentModelWithoutDetailModel();
		assertThrows(IllegalArgumentException.class, () -> model.detail().add(model));
	}

	@Test
	public void foreignKeyModelLinkBuildReturnsForeignKeyModelLink() {
		ModelLink link = ForeignKeyModelLink.builder()
						.model(createEmployeeModel())
						.foreignKey(Employee.DEPARTMENT_FK)
						.build();
		assertInstanceOf(ForeignKeyModelLink.class, link);
	}

	@Test
	public void addDetailModelValidatesForeignKey() {
		M departmentModel = createDepartmentModelWithoutDetailModel();
		//MGR_FK is based on Employee, but references Employee, not Department
		assertThrows(IllegalArgumentException.class, () ->
						departmentModel.detail().add(createEmployeeModel(), Employee.MGR_FK));
		//DEPARTMENT_FK is based on Employee, adding it to a link for a Department model is nonsense
		assertThrows(IllegalArgumentException.class, () ->
						createEmployeeModel().detail().add(createDepartmentModelWithoutDetailModel(), Employee.DEPARTMENT_FK));
	}

	@Test
	public void unaddedForeignKeyModelLinkDoesNotConfigureDetailModel() {
		M employeeModel = createEmployeeModel();
		if (!employeeModel.containsTableModel()) {
			return;
		}
		ForeignKeyModelLink.builder()
						.model(employeeModel)
						.foreignKey(Employee.DEPARTMENT_FK)
						.build();
		assertFalse(employeeModel.tableModel().query().conditions().required().is());
		assertFalse(employeeModel.tableModel().query().conditions().persist().contains(Employee.DEPARTMENT_FK));
	}

	@Test
	public void activateDeactivateDetailModel() {
		M departmentModel = createDepartmentModel();
		departmentModel.detail().active(departmentModel.detail().get(Employee.TYPE)).set(false);
		assertTrue(departmentModel.detail().active().get().isEmpty());
		departmentModel.detail().active(departmentModel.detail().get(Employee.TYPE)).set(true);
		assertFalse(departmentModel.detail().active().isEmpty());
		assertTrue(departmentModel.detail().active().contains(departmentModel.detail().get(Employee.TYPE)));
	}

	@Test
	public void initializeActiveDetailModel() {
		M departmentModel = createDepartmentModelWithoutDetailModel();
		if (!departmentModel.containsTableModel()) {
			return;
		}
		departmentModel.tableModel().items().refresh();
		departmentModel.tableModel().selection().indexes().set(asList(1, 2));
		M employeeModel = createEmployeeModel();
		departmentModel.detail().add(ForeignKeyModelLink.builder()
						.model(employeeModel)
						.foreignKey(Employee.DEPARTMENT_FK)
						.active(true)
						.build());
		assertEquals(new HashSet<>(departmentModel.tableModel().selection().items().get()),
						employeeModel.tableModel().query().conditions().get(Employee.DEPARTMENT_FK).operands().in().get());
	}

	@Test
	public void setConditionOnInsert() throws EntityValidationException {
		M departmentModel = createDepartmentModelWithoutDetailModel();
		if (!departmentModel.containsTableModel()) {
			return;
		}
		M employeeModel = createEmployeeModel();
		departmentModel.detail().add(ForeignKeyModelLink.builder()
						.model(employeeModel)
						.foreignKey(Employee.DEPARTMENT_FK)
						.active(true)
						.clearValueOnEmptySelection(false)
						.clearConditionOnEmptySelection(false)
						.refreshOnSelection(false)
						.setConditionOnInsert(true)
						.setValueOnInsert(false)
						.build());

		EntityConnection connection = departmentModel.connection();
		connection.startTransaction();
		try {
			ConditionModel<Entity> deptCondition = employeeModel.tableModel().query()
							.conditions()
							.get(Employee.DEPARTMENT_FK);

			departmentModel.editor().value(Department.ID).set(-10);
			departmentModel.editor().value(Department.NAME).set("New dept");
			Entity inserted = departmentModel.editor().insert(true);

			assertEquals(deptCondition.operands().in().get(), singleton(inserted));
		}
		finally {
			connection.rollbackTransaction();
		}

		departmentModel = createDepartmentModelWithoutDetailModel();
		employeeModel = createEmployeeModel();
		departmentModel.detail().add(ForeignKeyModelLink.builder()
						.model(employeeModel)
						.foreignKey(Employee.DEPARTMENT_FK)
						.active(true)
						.clearValueOnEmptySelection(false)
						.clearConditionOnEmptySelection(false)
						.refreshOnSelection(false)
						.setConditionOnInsert(false)
						.setValueOnInsert(false)
						.build());

		connection.startTransaction();
		try {
			ConditionModel<Entity> deptCondition = employeeModel.tableModel().query()
							.conditions()
							.get(Employee.DEPARTMENT_FK);

			deptCondition.clear();

			departmentModel.editor().value(Department.ID).set(-11);
			departmentModel.editor().value(Department.NAME).set("New dept2");

			departmentModel.editor().insert(true);
			assertTrue(deptCondition.operands().in().get().isEmpty());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	public void setValueOnInsert() throws EntityValidationException {
		M departmentModel = createDepartmentModelWithoutDetailModel();
		if (!departmentModel.containsTableModel()) {
			return;
		}
		M employeeModel = createEmployeeModel();
		departmentModel.detail().add(ForeignKeyModelLink.builder()
						.model(employeeModel)
						.foreignKey(Employee.DEPARTMENT_FK)
						.active(true)
						.clearValueOnEmptySelection(false)
						.clearConditionOnEmptySelection(false)
						.refreshOnSelection(false)
						.setConditionOnInsert(false)
						.setValueOnInsert(true)
						.build());
		Value<Entity> departmentEditModelValue = employeeModel.editor().value(Employee.DEPARTMENT_FK);

		EntityConnection connection = departmentModel.connection();
		connection.startTransaction();
		try {
			departmentModel.editor().value(Department.ID).set(-10);
			departmentModel.editor().value(Department.NAME).set("New dept");
			Entity inserted = departmentModel.editor().insert(true);

			assertEquals(departmentEditModelValue.get(), inserted);

			// but not when an existing entity is active
			employeeModel.tableModel().query().conditions().required().set(false);
			employeeModel.tableModel().items().refresh();
			employeeModel.tableModel().selection().index().set(0);// select existing

			Entity currentDept = departmentEditModelValue.get();

			departmentModel.editor().value(Department.ID).set(-12);
			departmentModel.editor().value(Department.NAME).set("New dept3");
			departmentModel.editor().insert(true);

			assertSame(currentDept, departmentEditModelValue.get());
		}
		finally {
			connection.rollbackTransaction();
		}

		departmentModel = createDepartmentModelWithoutDetailModel();
		employeeModel = createEmployeeModel();
		departmentModel.detail().add(ForeignKeyModelLink.builder()
						.model(employeeModel)
						.foreignKey(Employee.DEPARTMENT_FK)
						.active(true)
						.clearValueOnEmptySelection(false)
						.clearConditionOnEmptySelection(false)
						.refreshOnSelection(false)
						.setConditionOnInsert(false)
						.setValueOnInsert(false)
						.build());
		departmentEditModelValue = employeeModel.editor().value(Employee.DEPARTMENT_FK);

		connection.startTransaction();
		try {
			employeeModel.tableModel().selection().clear();
			departmentEditModelValue.clear();

			departmentModel.editor().value(Department.ID).set(-11);
			departmentModel.editor().value(Department.NAME).set("New dept2");

			departmentModel.editor().insert(true);
			assertTrue(departmentEditModelValue.isNull());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	public void detailOfInserted() throws EntityValidationException {
		M departmentModel = createDepartmentModelWithoutDetailModel();
		if (!departmentModel.containsTableModel()) {
			return;
		}
		M employeeModel = createEmployeeModel();
		departmentModel.detail().add(ForeignKeyModelLink.builder()
						.model(employeeModel)
						.foreignKey(Employee.DEPARTMENT_FK)
						.active(true)
						.clearValueOnEmptySelection(true)
						.clearConditionOnEmptySelection(true)
						.setConditionOnInsert(false)
						.setValueOnInsert(true)
						.build());
		Value<Entity> departmentValue = employeeModel.editor().value(Employee.DEPARTMENT_FK);
		ValueSet<Entity> departmentCondition = employeeModel.tableModel().query().conditions()
						.get(Employee.DEPARTMENT_FK).operands().in();

		EntityConnection connection = departmentModel.connection();
		connection.startTransaction();
		try {
			departmentModel.tableModel().items().refresh();
			Entity.Key ten = connection.entities().primaryKey(Department.TYPE, 10);

			// each a copy of the one selected, the one kept is then selected, its details along with it
			departmentModel.tableModel().select(singletonList(ten));
			departmentModel.editor().value(Department.ID).set(-10);
			Entity kept = departmentModel.editor().insert();
			assertEquals(singleton(kept), departmentCondition.get());
			assertEquals(kept, departmentValue.get());
			departmentModel.editor().entity().defaults();
			assertTrue(departmentCondition.get().isEmpty());
			assertNull(departmentValue.get());

			// the one cleared is the one the next detail is for
			departmentModel.tableModel().select(singletonList(ten));
			departmentModel.editor().value(Department.ID).set(-11);
			Entity cleared = departmentModel.editor().insert(true);
			assertTrue(departmentCondition.get().isEmpty());
			assertEquals(cleared, departmentValue.get());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	void clearValueOnEmptySelection() {
		M departmentModel = createDepartmentModelWithoutDetailModel();
		if (!departmentModel.containsTableModel()) {
			return;
		}
		M employeeModel = createEmployeeModel();
		departmentModel.detail().add(ForeignKeyModelLink.builder()
						.model(employeeModel)
						.foreignKey(Employee.DEPARTMENT_FK)
						.active(true)
						.clearValueOnEmptySelection(true)
						.clearConditionOnEmptySelection(false)
						.refreshOnSelection(false)
						.setConditionOnInsert(false)
						.setValueOnInsert(false)
						.build());
		Value<Entity> departmentEditModelValue = employeeModel.editor().value(Employee.DEPARTMENT_FK);

		departmentModel.tableModel().items().refresh();
		departmentModel.tableModel().selection().index().set(0);
		departmentModel.tableModel().selection().clear();
		assertTrue(departmentEditModelValue.isNull());

		// but not when an existing entity is active
		departmentModel.tableModel().selection().index().set(0);

		employeeModel.tableModel().items().refresh();
		employeeModel.tableModel().selection().index().set(0);// select existing

		departmentModel.tableModel().selection().clear();
		assertFalse(departmentEditModelValue.isNull());

		departmentModel = createDepartmentModelWithoutDetailModel();
		employeeModel = createEmployeeModel();
		departmentModel.detail().add(ForeignKeyModelLink.builder()
						.model(employeeModel)
						.foreignKey(Employee.DEPARTMENT_FK)
						.active(true)
						.clearValueOnEmptySelection(false)
						.clearConditionOnEmptySelection(false)
						.refreshOnSelection(false)
						.setConditionOnInsert(false)
						.setValueOnInsert(false)
						.build());
		departmentEditModelValue = employeeModel.editor().value(Employee.DEPARTMENT_FK);

		departmentModel.tableModel().items().refresh();
		departmentModel.tableModel().selection().index().set(0);
		Entity selected = departmentModel.tableModel().selection().item().get();
		assertSame(selected, departmentEditModelValue.get());
		departmentModel.tableModel().selection().clear();
		assertSame(selected, departmentEditModelValue.get());
	}

	@Test
	void clearConditionOnEmptySelection() {
		M departmentModel = createDepartmentModelWithoutDetailModel();
		if (!departmentModel.containsTableModel()) {
			return;
		}
		M employeeModel = createEmployeeModel();
		departmentModel.detail().add(ForeignKeyModelLink.builder()
						.model(employeeModel)
						.foreignKey(Employee.DEPARTMENT_FK)
						.active(true)
						.clearValueOnEmptySelection(false)
						.clearConditionOnEmptySelection(true)
						.refreshOnSelection(false)
						.setConditionOnInsert(false)
						.setValueOnInsert(false)
						.build());
		ConditionModel<Entity> deptCondition = employeeModel.tableModel().query()
						.conditions()
						.get(Employee.DEPARTMENT_FK);

		departmentModel.tableModel().items().refresh();
		departmentModel.tableModel().selection().indexes().set(asList(2, 3));
		Collection<Entity> selectedEntities = departmentModel.tableModel().selection().items().get();
		assertEquals(new HashSet<>(selectedEntities), deptCondition.operands().in().get());
		departmentModel.tableModel().selection().clear();
		assertTrue(deptCondition.operands().in().get().isEmpty());

		departmentModel = createDepartmentModelWithoutDetailModel();
		employeeModel = createEmployeeModel();
		departmentModel.detail().add(ForeignKeyModelLink.builder()
						.model(employeeModel)
						.foreignKey(Employee.DEPARTMENT_FK)
						.active(true)
						.clearValueOnEmptySelection(false)
						.clearConditionOnEmptySelection(false)
						.refreshOnSelection(false)
						.setConditionOnInsert(false)
						.setValueOnInsert(false)
						.build());
		deptCondition = employeeModel.tableModel().query()
						.conditions()
						.get(Employee.DEPARTMENT_FK);

		departmentModel.tableModel().items().refresh();
		departmentModel.tableModel().selection().indexes().set(asList(0, 1));
		selectedEntities = departmentModel.tableModel().selection().items().get();
		assertEquals(new HashSet<>(selectedEntities), deptCondition.operands().in().get());
		departmentModel.tableModel().selection().clear();
		assertEquals(new HashSet<>(selectedEntities), deptCondition.operands().in().get());
	}

	@Test
	public void insertDifferentTypes() throws EntityValidationException {
		M departmentModel = createDepartmentModel();
		if (!departmentModel.containsTableModel()) {
			return;
		}
		Entity dept = departmentModel.entities().entity(Department.TYPE)
						.with(Department.ID, -42)
						.with(Department.NAME, "Name")
						.with(Department.LOCATION, "Loc")
						.build();

		Entity emp = connection().selectSingle(Employee.ID.equalTo(8)).copy().builder().clearPrimaryKey().build();
		emp.set(Employee.NAME, "NewName");

		M model = createDepartmentModelWithoutDetailModel();
		model.editor().insert(asList(dept, emp));
		assertTrue(model.tableModel().items().contains(dept));
		assertFalse(model.tableModel().items().contains(emp));

		model.editor().delete(asList(dept, emp));

		assertFalse(model.tableModel().items().contains(dept));
	}

	@Test
	public void masterRefreshDoesNotRefreshDetail() {
		// The master selection notifies with the refreshed instances, the detail condition is unchanged, no detail refresh
		M departmentModel = createDepartmentModel();
		if (!departmentModel.containsTableModel()) {
			return;
		}
		M employeeModel = departmentModel.detail().get(Employee.TYPE);
		departmentModel.tableModel().items().refresh();
		departmentModel.tableModel().selection().index().set(0);
		AtomicInteger detailRefreshes = new AtomicInteger();
		employeeModel.tableModel().items().refresher().result().addListener(detailRefreshes::incrementAndGet);
		AtomicInteger masterNotified = new AtomicInteger();
		departmentModel.tableModel().selection().items().addListener(masterNotified::incrementAndGet);

		departmentModel.tableModel().items().refresh();
		assertEquals(1, masterNotified.get());
		assertEquals(0, detailRefreshes.get());
	}

	@Test
	public void manualDetailConditionSurvivesMasterRefresh() {
		M departmentModel = createDepartmentModel();
		if (!departmentModel.containsTableModel()) {
			return;
		}
		M employeeModel = departmentModel.detail().get(Employee.TYPE);
		departmentModel.tableModel().items().refresh();
		departmentModel.tableModel().selection().index().set(0);
		Entity other = departmentModel.tableModel().items().included().get(1);
		ConditionModel<Entity> condition = employeeModel.tableModel().query().conditions().get(Employee.DEPARTMENT_FK);
		condition.set().equalTo(other);
		AtomicInteger detailRefreshes = new AtomicInteger();
		employeeModel.tableModel().items().refresher().result().addListener(detailRefreshes::incrementAndGet);

		// the master selection notifies with the refreshed instances of the same rows, which the link has applied already
		departmentModel.tableModel().items().refresh();
		assertEquals(Operator.EQUAL, condition.operator().get());
		assertEquals(other, condition.operands().equal().get());
		assertEquals(0, detailRefreshes.get());
	}

	@Test
	public void manualDetailConditionSurvivesReactivation() {
		M departmentModel = createDepartmentModel();
		if (!departmentModel.containsTableModel()) {
			return;
		}
		M employeeModel = departmentModel.detail().get(Employee.TYPE);
		departmentModel.tableModel().items().refresh();
		departmentModel.tableModel().selection().index().set(0);
		Entity other = departmentModel.tableModel().items().included().get(1);
		ConditionModel<Entity> condition = employeeModel.tableModel().query().conditions().get(Employee.DEPARTMENT_FK);
		condition.set().equalTo(other);
		AtomicInteger detailRefreshes = new AtomicInteger();
		employeeModel.tableModel().items().refresher().result().addListener(detailRefreshes::incrementAndGet);

		// the link activated anew with the master selection it has applied already
		departmentModel.detail().active(employeeModel).set(false);
		departmentModel.detail().active(employeeModel).set(true);
		assertEquals(Operator.EQUAL, condition.operator().get());
		assertEquals(other, condition.operands().equal().get());
		assertEquals(0, detailRefreshes.get());

		// a changed master selection overrules it
		departmentModel.tableModel().selection().index().set(1);
		assertEquals(Operator.IN, condition.operator().get());
		assertEquals(singleton(other), condition.operands().in().get());
		assertEquals(1, detailRefreshes.get());
	}

	protected final EntityConnection connection() {
		return CONNECTION;
	}

	/**
	 * @return a EntityModel based on the department entity
	 * @see Department#TYPE
	 */
	protected abstract M createDepartmentModel();

	/**
	 * @return a EntityModel based on the department entity, without detail models
	 * @see Department#TYPE
	 */
	protected abstract M createDepartmentModelWithoutDetailModel();

	/**
	 * @return a EntityModel based on the employee entity
	 * @see Employee#TYPE
	 */
	protected abstract M createEmployeeModel();
}