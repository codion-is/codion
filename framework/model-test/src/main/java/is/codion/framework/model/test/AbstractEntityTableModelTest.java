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

import is.codion.common.model.CancelException;
import is.codion.common.model.condition.ConditionModel;
import is.codion.common.model.condition.ConditionModel.Wildcard;
import is.codion.common.model.filter.SortOrder;
import is.codion.common.model.selection.MultiSelection;
import is.codion.common.utilities.Operator;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.exception.EntityValidationException;
import is.codion.framework.model.EntityEditModel;
import is.codion.framework.model.EntityEditor;
import is.codion.framework.model.EntityQueryModel;
import is.codion.framework.model.EntityTableModel;
import is.codion.framework.model.test.TestDomain.Department;
import is.codion.framework.model.test.TestDomain.Detail;
import is.codion.framework.model.test.TestDomain.Employee;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.prefs.Preferences;

import static is.codion.common.model.preferences.JsonPreferences.jsonPreferences;
import static java.util.Arrays.asList;
import static java.util.Collections.singleton;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * A base class for testing {@link EntityTableModel} subclasses.
 * @param <E> the {@link EntityEditModel} type
 * @param <T> the {@link EntityTableModel} type
 * @param <R> the {@link EntityEditor} type
 */
public abstract class AbstractEntityTableModelTest<E extends EntityEditModel<R>,
				T extends EntityTableModel<E, R>, R extends EntityEditor<R>> {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final EntityConnection CONNECTION = LocalEntityConnection.builder()
					.user(UNIT_TEST_USER)
					.domain(new TestDomain())
					.build();

	private static final String JONES = "JONES";
	private static final String SYNCED = "synced";
	private static final String REPLACED = "replaced";
	private static final String REFRESHED = "refreshed";

	private final EntityConnection connection;

	protected final List<Entity> testEntities = initTestEntities(CONNECTION.entities());

	protected final T testModel;

	protected AbstractEntityTableModelTest() {
		connection = CONNECTION;
		testModel = createTestTableModel();
	}

	@Test
	public void select() {
		T tableModel = createTableModel(Employee.TYPE, connection);
		tableModel.items().refresh();

		List<Entity.Key> keys = tableModel.entities().primaryKeys(Employee.TYPE, 1, 2);
		Entity.Key pk1 = keys.get(0);
		Entity.Key pk2 = keys.get(1);

		tableModel.select(singletonList(pk1));
		Entity selectedPK1 = tableModel.selection().item().get();
		assertEquals(pk1, selectedPK1.primaryKey());
		assertEquals(1, tableModel.selection().count());

		tableModel.select(singletonList(pk2));
		Entity selectedPK2 = tableModel.selection().item().get();
		assertEquals(pk2, selectedPK2.primaryKey());
		assertEquals(1, tableModel.selection().count());

		tableModel.select(keys);
		List<Entity> selectedItems = tableModel.selection().items().get();
		for (Entity selected : selectedItems) {
			assertTrue(keys.contains(selected.primaryKey()));
		}
		assertEquals(2, tableModel.selection().count());
	}

	@Test
	public void selectedEntitiesIterator() {
		T tableModel = createTableModel(Employee.TYPE, connection);
		tableModel.items().refresh();

		tableModel.selection().indexes().set(asList(0, 3, 5));
		Iterator<Entity> iterator = tableModel.selection().items().get().iterator();
		assertEquals(tableModel.items().included().get().get(0), iterator.next());
		assertEquals(tableModel.items().included().get().get(3), iterator.next());
		assertEquals(tableModel.items().included().get().get(5), iterator.next());
	}

	@Test
	public void onInsertPreservesSelection() throws EntityValidationException {
		T deptModel = createDepartmentTableModel();
		deptModel.items().refresh();
		Entities entities = deptModel.entities();

		deptModel.selection().index().set(1);
		Entity selected = deptModel.selection().item().get();
		assertNotNull(selected);

		deptModel.onInsert().set(EntityTableModel.OnInsert.PREPEND);
		Entity dept = entities.entity(Department.TYPE)
						.with(Department.ID, -40)
						.with(Department.LOCATION, "Nowhere4")
						.with(Department.NAME, "AAAAA")
						.build();
		deptModel.editor().insert(singletonList(dept));

		//the inserted rows do not invalidate the selection, which is restored by item since
		//the indexed insert shifts the rows at and below the insertion point
		assertEquals(selected, deptModel.selection().item().get());
		//and since the selection never actually changed, the editor was not defaulted via the
		//selection sync
		assertEquals(selected.primaryKey(), deptModel.editor().entity().get().primaryKey());

		deptModel.editor().delete(singletonList(dept));
	}

	@Test
	public void onInsertDoesNotSyncEditorFromSelection() throws EntityValidationException {
		T deptModel = createDepartmentTableModel();
		deptModel.items().refresh();
		Entities entities = deptModel.entities();

		deptModel.selection().index().set(1);
		Entity selected = deptModel.selection().item().get();
		Entity other = deptModel.items().included().get(2);
		assertNotEquals(selected, other);

		//set by other means than selecting it, the editor holds an entity which is not the selected row
		deptModel.editor().entity().set(other);
		assertEquals(other.primaryKey(), deptModel.editor().entity().get().primaryKey());

		deptModel.onInsert().set(EntityTableModel.OnInsert.PREPEND);
		Entity dept = entities.entity(Department.TYPE)
						.with(Department.ID, -50)
						.with(Department.LOCATION, "Nowhere5")
						.with(Department.NAME, "AAAAB")
						.build();
		deptModel.editor().insert(singletonList(dept));

		//preserving the selection re-notifies it, but the selection did not actually change,
		//so the editor must not be resynced from it, which would discard the entity it holds
		assertEquals(other.primaryKey(), deptModel.editor().entity().get().primaryKey());
		assertEquals(selected, deptModel.selection().item().get());

		deptModel.editor().delete(singletonList(dept));
	}

	@Test
	public void onInsert() throws EntityValidationException {
		T deptModel = createDepartmentTableModel();
		deptModel.items().refresh();

		Entities entities = deptModel.entities();
		deptModel.onInsert().set(EntityTableModel.OnInsert.APPEND);
		Entity dept = entities.entity(Department.TYPE)
						.with(Department.ID, -10)
						.with(Department.LOCATION, "Nowhere1")
						.with(Department.NAME, "HELLO")
						.build();
		int count = deptModel.items().included().size();
		deptModel.editor().insert(singletonList(dept));
		assertEquals(count + 1, deptModel.items().included().size());
		// Sort by name is enabled
		assertEquals(dept, deptModel.items().included().get().get(1));

		deptModel.onInsert().set(EntityTableModel.OnInsert.PREPEND);
		Entity dept2 = entities.entity(Department.TYPE)
						.with(Department.ID, -20)
						.with(Department.LOCATION, "Nowhere2")
						.with(Department.NAME, "NONAME")
						.build();
		deptModel.editor().insert(singletonList(dept2));
		assertEquals(count + 2, deptModel.items().included().size());
		assertEquals(dept2, deptModel.items().included().get().get(2));

		deptModel.onInsert().set(EntityTableModel.OnInsert.DO_NOTHING);
		Entity dept3 = entities.entity(Department.TYPE)
						.with(Department.ID, -30)
						.with(Department.LOCATION, "Nowhere3")
						.with(Department.NAME, "NONAME2")
						.build();
		deptModel.editor().insert(singletonList(dept3));
		assertEquals(count + 2, deptModel.items().included().size());

		deptModel.items().refresh();
		assertEquals(count + 3, deptModel.items().included().size());

		deptModel.editor().delete(asList(dept, dept2, dept3));
	}

	@Test
	public void insertedSelectedUnlessCleared() throws EntityValidationException {
		T tableModel = createDepartmentTableModel();
		R editor = tableModel.editor();
		EntityConnection connection = tableModel.connection();
		connection.startTransaction();
		try {
			tableModel.items().refresh();
			Entity.Key ten = tableModel.entities().primaryKey(Department.TYPE, 10);
			AtomicInteger changing = new AtomicInteger();
			editor.entity().changing().addListener(changing::incrementAndGet);

			// nothing selected
			insert(editor, 91, "New", false);
			assertHeld(tableModel, 91, 91);
			// a copy of the one selected
			insert(editor, 92, "Copy", false);
			assertHeld(tableModel, 92, 92);
			// the editor holding it already, nor is it asked about when cleared
			insert(editor, 93, "Cleared", true);
			assertHeld(tableModel, null, null);
			insert(editor, 94, "Cleared", true);
			assertHeld(tableModel, null, null);
			assertEquals(0, changing.get());
			assertEquals(1, tableModel.items().included().get().stream()
							.filter(department -> department.get(Department.ID).equals(94))
							.count());

			// filtered out, or not added, it can't be selected, trying to would clear the selection, and the editor with it
			tableModel.select(singletonList(ten));
			tableModel.filters().get(Department.NAME).set().notEqualTo("Filtered");
			insert(editor, 95, "Filtered", false);
			assertHeld(tableModel, 95, 10);
			tableModel.filters().get(Department.NAME).clear();
			tableModel.onInsert().set(EntityTableModel.OnInsert.DO_NOTHING);
			insert(editor, 96, "Not added", false);
			assertHeld(tableModel, 96, 10);

			// a new one given the key of the one inserted, by other means than the editor itself, isn't that one
			tableModel.onInsert().set(EntityTableModel.OnInsert.APPEND);
			editor.entity().defaults();
			editor.value(Department.ID).set(97);
			editor.insert(singletonList(tableModel.entities().entity(Department.TYPE)
							.with(Department.ID, 97)
							.with(Department.NAME, "Other")
							.build()));
			assertHeld(tableModel, 97, null);
			assertFalse(editor.entity().exists().is());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	private static <R extends EntityEditor<R>> void insert(R editor, int id, String name, boolean clear) throws EntityValidationException {
		editor.value(Department.ID).set(id);
		editor.value(Department.NAME).set(name);
		assertEquals(id, editor.insert(clear).get(Department.ID));
	}

	private void assertHeld(T tableModel, Integer held, Integer selected) {
		assertEquals(held, tableModel.editor().value(Department.ID).get());
		assertEquals(selected, tableModel.selection().item().optional()
						.map(department -> department.get(Department.ID))
						.orElse(null));
	}

	@Test
	public void removeDeletedEntities() {
		T tableModel = createTableModel(Employee.TYPE, connection);
		tableModel.items().refresh();

		Entities entities = tableModel.entities();
		Entity.Key pk1 = entities.primaryKey(Employee.TYPE, 1);
		Entity.Key pk2 = entities.primaryKey(Employee.TYPE, 2);
		tableModel.connection().startTransaction();
		try {
			tableModel.select(singletonList(pk1));
			tableModel.selection().index().set(0);
			Entity selected = tableModel.selection().item().get();
			tableModel.removeDeleted().set(true);
			tableModel.editor().tasks().delete(tableModel.selection().items().get()).perform().handle();
			assertFalse(tableModel.items().contains(selected));

			tableModel.select(singletonList(pk2));
			selected = tableModel.selection().item().get();
			tableModel.removeDeleted().set(false);
			assertEquals(1, tableModel.editor().tasks().delete(tableModel.selection().items().get()).perform().handle().size());
			assertTrue(tableModel.items().contains(selected));
		}
		finally {
			tableModel.connection().rollbackTransaction();
		}
	}

	@Test
	public void entityType() {
		assertEquals(Detail.TYPE, testModel.entityType());
	}

	@Test
	public void filterBooleanOperand() {
		// A non-nullable boolean filter operand starts at 'false', not null, so a fresh filter matches false rather than
		// an unsatisfiable null on a non-null column — mirroring the search condition model (via AttributeOperands).
		assertEquals(false, testModel.filters().get(Detail.BOOLEAN).operands().equal().get());
		// A nullable boolean stays null until set.
		assertNull(testModel.filters().get(Detail.BOOLEAN_NULLABLE).operands().equal().get());
	}

	@Test
	public void deleteNotEnabled() {
		testModel.editor().settings().deleteEnabled().set(false);
		testModel.items().refresh();
		testModel.selection().indexes().set(singletonList(0));
		assertThrows(IllegalStateException.class, () -> testModel.editor().tasks().delete(testModel.selection().items().get()).perform().handle());
	}

	@Test
	public void attributes() {
		T tableModel = createTableModel(Employee.TYPE, connection);
		tableModel.query().attributes().excluded().addAll(Employee.COMMISSION, Employee.DEPARTMENT_FK);
		tableModel.items().refresh();
		tableModel.items().get().forEach(employee -> {
			assertFalse(employee.contains(Employee.COMMISSION));
			assertFalse(employee.contains(Employee.DEPARTMENT_FK));
			assertTrue(employee.contains(Employee.NAME));
			assertTrue(employee.contains(Employee.HIREDATE));
		});
		assertThrows(IllegalArgumentException.class, () -> tableModel.query().attributes().included().add(Department.NAME));
	}

	@Test
	public void limit() {
		T tableModel = createTableModel(Employee.TYPE, connection);
		tableModel.query().limit().set(6);
		tableModel.items().refresh();
		assertEquals(6, tableModel.items().included().size());
		ConditionModel<Double> commissionCondition =
						tableModel.query().conditions().get(Employee.COMMISSION);
		commissionCondition.operator().set(Operator.EQUAL);
		commissionCondition.enabled().set(true);
		tableModel.items().refresh();
		commissionCondition.enabled().set(false);
		tableModel.items().refresh();
		assertEquals(6, tableModel.items().included().size());
		tableModel.query().limit().clear();
		tableModel.items().refresh();
		assertEquals(16, tableModel.items().included().size());
	}

	@Test
	public void conditionChangedListener() {
		T empModel = createTableModel(Employee.TYPE, connection);
		AtomicInteger counter = new AtomicInteger();
		Runnable conditionChangedListener = counter::incrementAndGet;
		empModel.query().conditions().modified().addListener(conditionChangedListener);
		ConditionModel<Double> commissionModel =
						empModel.query().conditions().get(Employee.COMMISSION);
		commissionModel.enabled().set(true);
		assertEquals(1, counter.get());
		commissionModel.enabled().set(false);
		assertEquals(2, counter.get());
		commissionModel.set().greaterThanOrEqualTo(1200d);
		//automatically set enabled when upper bound is set
		assertEquals(3, counter.get());
		empModel.query().conditions().modified().removeListener(conditionChangedListener);
	}

	@Test
	public void searchState() {
		T empModel = createTableModel(Employee.TYPE, connection);
		assertFalse(empModel.query().conditions().modified().is());
		ConditionModel<String> jobModel =
						empModel.query().conditions().get(Employee.JOB);
		jobModel.operands().equal().set("job");
		assertTrue(empModel.query().conditions().modified().is());
		jobModel.enabled().set(false);
		assertFalse(empModel.query().conditions().modified().is());
		jobModel.enabled().set(true);
		assertTrue(empModel.query().conditions().modified().is());
		empModel.items().refresh();
		assertFalse(empModel.query().conditions().modified().is());
	}

	@Test
	public void editorRefreshedOnRefreshWhenUnmodified() {
		// A refresh replaces the selected entity with a fresher instance, the selection notifies with it and an
		// editor with nothing to lose takes the refreshed values (AbstractEntityTableModel.onSelectionChanged).
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		E editModel = tableModel.editModel();
		tableModel.selection().index().set(0);
		Entity selected = tableModel.selection().item().get();

		EntityConnection connection = tableModel.connection();
		connection.startTransaction();
		try {
			// Update the selected row behind the model's back
			Entity changed = selected.copy().mutable();
			changed.set(Employee.NAME, REFRESHED);
			connection.update(changed);
			AtomicInteger notified = new AtomicInteger();
			tableModel.selection().item().addListener(notified::incrementAndGet);
			tableModel.items().refresh();
			assertEquals(1, notified.get());
			assertEquals(REFRESHED, tableModel.selection().item().get().get(Employee.NAME));
			assertEquals(REFRESHED, editModel.editor().value(Employee.NAME).get());
			assertFalse(editModel.editor().entity().modified().is());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	public void selectedRowUpdatedOnEditorRefresh() {
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		R editor = tableModel.editModel().editor();
		tableModel.selection().index().set(0);
		Entity selected = tableModel.selection().item().get();

		EntityConnection connection = tableModel.connection();
		connection.startTransaction();
		try {
			// Update the selected row behind the model's back
			Entity changed = selected.copy().mutable();
			changed.set(Employee.NAME, REFRESHED);
			connection.update(changed);
			AtomicInteger notified = new AtomicInteger();
			tableModel.items().included().addListener(notified::incrementAndGet);
			// performed here, entity().refresh() possibly doing so on another thread
			editor.tasks().refresh().perform().handle();
			assertEquals(REFRESHED, editor.value(Employee.NAME).get());
			assertEquals(REFRESHED, tableModel.items().included().get(0).get(Employee.NAME));
			assertEquals(1, tableModel.selection().count());
			assertEquals(1, notified.get());
			// nothing changed since
			editor.tasks().refresh().perform().handle();
			assertEquals(1, notified.get());
			// the row no longer puts the previous values back into the editor
			tableModel.selection().index().set(1);
			tableModel.selection().index().set(0);
			assertEquals(REFRESHED, editor.value(Employee.NAME).get());
			assertEquals(1, notified.get());
			// another entity than the one selected
			editor.entity().set(tableModel.items().included().get(1));
			assertEquals(1, notified.get());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	public void newEntityClearsSelectionKeepingEditor() {
		// the selection reflects what the editor holds, a new entity has no row,
		// and the cleared selection leaves the editor holding it
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		tableModel.selection().index().set(0);
		Entity newEmployee = connection().entities().entity(Employee.TYPE)
						.with(Employee.NAME, JONES)
						.build();
		tableModel.editModel().editor().entity().set(newEmployee);
		assertFalse(tableModel.selection().present().is());
		assertEquals(JONES, tableModel.editModel().editor().value(Employee.NAME).get());
		assertFalse(tableModel.editModel().editor().entity().exists().is());
	}

	@Test
	public void defaultsClearsSelectionResettingOnce() {
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		tableModel.selection().index().set(0);
		AtomicInteger changing = new AtomicInteger();
		tableModel.editModel().editor().entity().changing().addListener(changing::incrementAndGet);
		tableModel.editModel().editor().entity().defaults();
		assertFalse(tableModel.selection().present().is());
		// the cleared selection does not reset the editor a second time
		assertEquals(1, changing.get());
	}

	@Test
	public void editorKeptOnRefreshWhenModified() {
		// A refresh must not clobber an edit in progress, the modified editor keeps its values.
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		E editModel = tableModel.editModel();
		tableModel.selection().index().set(0);
		editModel.editor().value(Employee.NAME).set("dirty");

		tableModel.items().refresh();
		assertEquals("dirty", editModel.editor().value(Employee.NAME).get());
		assertTrue(editModel.editor().entity().modified().is());
	}

	@Test
	public void editorRefreshedWhenNotSelected() throws EntityValidationException {
		// An entity set by other means than selecting it is held by the editor without being selected, so the
		// selection does not bring the editor the fresher values its row is given.
		T tableModel = createTableModel(Department.TYPE, connection());
		R editor = tableModel.editModel().editor();
		EntityConnection connection = tableModel.connection();
		connection.startTransaction();
		try {
			editor.value(Department.ID).set(98);
			editor.value(Department.NAME).set("Name");
			editor.value(Department.LOCATION).set("Location");
			editor.entity().set(editor.insert(true));
			assertTrue(tableModel.selection().empty().is());
			AtomicInteger changing = new AtomicInteger();
			editor.entity().changing().addListener(changing::incrementAndGet);

			tableModel.replace(singletonList(updateName(98, SYNCED, connection)));
			assertEquals(SYNCED, tableModel.items().included().get(0).get(Department.NAME));
			assertEquals(SYNCED, editor.value(Department.NAME).get());
			assertFalse(editor.entity().modified().is());
			assertTrue(tableModel.selection().empty().is());

			// not refused, as modified by someone else
			editor.value(Department.LOCATION).set("Edited");
			editor.update();

			updateName(98, REFRESHED, connection);
			tableModel.items().refresh();
			assertTrue(tableModel.selection().empty().is());
			assertEquals(REFRESHED, editor.value(Department.NAME).get());

			// updated by other means than the editor itself, as table editing does
			Entity edited = connection.selectSingle(Department.ID.equalTo(98));
			edited.set(Department.NAME, SYNCED);
			editor.tasks().update(singletonList(edited)).perform().handle();
			assertEquals(SYNCED, editor.value(Department.NAME).get());
			assertEquals("Edited", editor.value(Department.LOCATION).get());

			// an edit in progress is kept
			editor.value(Department.LOCATION).set("dirty");
			tableModel.replace(singletonList(updateName(98, REPLACED, connection)));
			tableModel.items().refresh();
			assertEquals(SYNCED, editor.value(Department.NAME).get());
			assertEquals("dirty", editor.value(Department.LOCATION).get());

			// still the same entity, once selected as well
			tableModel.select(singleton(tableModel.entities().primaryKey(Department.TYPE, 98)));
			assertEquals("dirty", editor.value(Department.LOCATION).get());
			assertEquals(0, changing.get());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	public void editorKeptOnRefreshWhenAnotherSelected() throws EntityValidationException {
		// Another entity than the selected one, set by other means than selecting it. The selection notifies with a
		// fresher instance of the selected one when refreshed, or replaced, without another one having been selected.
		T tableModel = createTableModel(Department.TYPE, connection());
		R editor = tableModel.editModel().editor();
		EntityConnection connection = tableModel.connection();
		connection.startTransaction();
		try {
			tableModel.items().refresh();
			editor.value(Department.ID).set(98);
			editor.value(Department.NAME).set("Name");
			Entity inserted = editor.insert(true);
			tableModel.select(singleton(tableModel.entities().primaryKey(Department.TYPE, 10)));
			editor.entity().set(inserted);
			assertEquals(10, tableModel.selection().item().get().get(Department.ID));

			// neither is given the values of the other
			updateName(98, SYNCED, connection);
			updateName(10, REFRESHED, connection);
			tableModel.items().refresh();
			assertEquals(REFRESHED, tableModel.selection().item().get().get(Department.NAME));
			assertEquals(98, editor.value(Department.ID).get());
			assertEquals(SYNCED, editor.value(Department.NAME).get());

			editor.value(Department.LOCATION).set("dirty");
			tableModel.items().refresh();
			assertEquals("dirty", editor.value(Department.LOCATION).get());
			tableModel.replace(singletonList(updateName(10, REPLACED, connection)));
			assertEquals(REPLACED, tableModel.selection().item().get().get(Department.NAME));
			assertEquals("dirty", editor.value(Department.LOCATION).get());

			// another one selected, the editor holding it when the change is notified
			List<Integer> held = new ArrayList<>();
			tableModel.selection().item().changed().addListener(() -> held.add(editor.value(Department.ID).get()));
			tableModel.select(singleton(tableModel.entities().primaryKey(Department.TYPE, 20)));
			tableModel.select(singleton(tableModel.entities().primaryKey(Department.TYPE, 10)));
			assertEquals(asList(20, 10), held);
			assertEquals(REPLACED, editor.value(Department.NAME).get());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	public void selectionRestoredWhenRefused() {
		T tableModel = createTableModel(Department.TYPE, connection());
		tableModel.items().refresh();
		R editor = tableModel.editModel().editor();
		List<Entity> rows = tableModel.items().included().get();
		tableModel.selection().items().set(asList(rows.get(1), rows.get(2)));
		editor.value(Department.NAME).set("edited");
		AtomicInteger asked = new AtomicInteger();
		editor.entity().changing().addListener(() -> {
			asked.incrementAndGet();
			throw new CancelException();
		});
		List<List<Entity>> selected = new ArrayList<>();
		tableModel.selection().items().addConsumer(selected::add);

		// another one selected, one added before the one in the editor, that one deselected, and all of them
		assertThrows(CancelException.class, () -> tableModel.selection().item().set(rows.get(3)));
		assertRefused(tableModel, rows);
		assertThrows(CancelException.class, () -> tableModel.selection().items().add(rows.get(0)));
		assertRefused(tableModel, rows);
		assertThrows(CancelException.class, () -> tableModel.selection().items().remove(rows.get(1)));
		assertRefused(tableModel, rows);
		assertThrows(CancelException.class, () -> tableModel.selection().clear());
		assertRefused(tableModel, rows);
		assertEquals(4, asked.get());
		// as if nothing had been selected
		assertTrue(selected.isEmpty());

		// the editor holding the same one, there is nothing to refuse
		tableModel.selection().items().remove(rows.get(2));
		assertEquals(singletonList(singletonList(rows.get(1))), selected);
		assertEquals(4, asked.get());
	}

	@Test
	public void selectionRestoredWhenRefusedForInserted() throws EntityValidationException {
		// newly inserted, but not added, the editor holds an entity which isn't the selected one, none being selected
		// or the one it was copied from, the selection restored neither resetting nor replacing it
		T tableModel = createTableModel(Department.TYPE, connection());
		tableModel.onInsert().set(EntityTableModel.OnInsert.DO_NOTHING);
		R editor = tableModel.editModel().editor();
		AtomicInteger asked = new AtomicInteger();
		EntityConnection connection = tableModel.connection();
		connection.startTransaction();
		try {
			tableModel.items().refresh();
			Entity.Key ten = tableModel.entities().primaryKey(Department.TYPE, 10);
			for (List<Entity.Key> selected : asList(Collections.<Entity.Key>emptyList(), singletonList(ten))) {
				tableModel.select(selected);
				editor.value(Department.ID).set(98 + selected.size());
				editor.value(Department.NAME).set("Name");
				Entity inserted = editor.insert();
				editor.value(Department.NAME).set("edited");
				Runnable refuse = () -> {
					asked.incrementAndGet();
					throw new CancelException();
				};
				editor.entity().changing().addListener(refuse);
				assertThrows(CancelException.class, () -> tableModel.select(singletonList(tableModel.entities().primaryKey(Department.TYPE, 20))));
				editor.entity().changing().removeListener(refuse);
				assertEquals(1, asked.getAndSet(0));
				assertEquals(selected, new ArrayList<>(Entity.primaryKeys(tableModel.selection().items().get())));
				assertEquals(inserted, editor.entity().get());
				assertEquals("edited", editor.value(Department.NAME).get());
			}
			// not refused
			tableModel.select(singletonList(tableModel.entities().primaryKey(Department.TYPE, 20)));
			assertEquals(20, editor.value(Department.ID).get());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	private void assertRefused(T tableModel, List<Entity> rows) {
		assertEquals(asList(rows.get(1), rows.get(2)), tableModel.selection().items().get());
		assertEquals(rows.get(1), tableModel.selection().item().get());
		assertEquals("edited", tableModel.editModel().editor().value(Department.NAME).get());
	}

	@Test
	public void newSelectionRefusedForNewEntity() {
		// a new entity has no row to go back to
		T tableModel = createTableModel(Department.TYPE, connection());
		tableModel.items().refresh();
		R editor = tableModel.editModel().editor();
		editor.value(Department.NAME).set("New");
		editor.entity().changing().addListener(() -> {
			throw new CancelException();
		});
		assertThrows(CancelException.class, () -> tableModel.selection().index().set(0));
		assertTrue(tableModel.selection().empty().is());
		assertEquals("New", editor.value(Department.NAME).get());
	}

	@Test
	public void newEntityKeptOnReplace() {
		// A new entity given the key of an existing one is equal to its row, without being that one.
		T tableModel = createTableModel(Department.TYPE, connection());
		tableModel.items().refresh();
		R editor = tableModel.editModel().editor();
		editor.value(Department.ID).set(10);
		editor.value(Department.NAME).set("New");
		assertFalse(editor.entity().exists().is());

		EntityConnection connection = tableModel.connection();
		connection.startTransaction();
		try {
			tableModel.replace(singletonList(updateName(10, REPLACED, connection)));
			assertEquals("New", editor.value(Department.NAME).get());
			assertFalse(editor.entity().exists().is());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	public void selectionFollowsPrimaryKeyUpdate() throws EntityValidationException {
		// The updated entity replaces the selected one under a new key, the selection follows it.
		T tableModel = createTableModel(Department.TYPE, connection());
		E editModel = tableModel.editModel();
		EntityConnection connection = tableModel.connection();
		connection.startTransaction();
		try {
			editModel.editor().value(Department.ID).set(98);
			editModel.editor().value(Department.NAME).set("Name");
			editModel.editor().value(Department.LOCATION).set("Location");
			editModel.editor().insert();
			tableModel.items().refresh();
			tableModel.select(singleton(tableModel.entities().primaryKey(Department.TYPE, 98)));
			assertEquals(1, tableModel.selection().count());

			editModel.editor().value(Department.ID).set(99);
			editModel.editor().update();
			assertEquals(1, tableModel.selection().count());
			assertEquals(99, tableModel.selection().item().get().get(Department.ID));
			assertEquals(99, editModel.editor().value(Department.ID).get());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	protected final EntityConnection connection() {
		return connection;
	}

	@Test
	public void refreshOnForeignKeyConditionValuesSet() {
		T employeeTableModel = createTableModel(Employee.TYPE, connection());
		assertEquals(0, employeeTableModel.items().included().size());
		Entity accounting = connection().selectSingle(Department.ID.equalTo(10));
		employeeTableModel.query().conditions().get(Employee.DEPARTMENT_FK).set().in(accounting);
		employeeTableModel.items().refresh();
		assertEquals(7, employeeTableModel.items().included().size());
	}

	@Test
	public void filtering() {
		testModel.items().refresh();
		ConditionModel<String> filterModel = testModel.filters().get(Detail.STRING);
		filterModel.operands().equal().set("a");
		testModel.items().filter();
		assertEquals(4, testModel.items().excluded().size());
		testModel.filters().get(Detail.MASTER_FK);
		filterModel.clear();
		// derived attributes have filters as well
		ConditionModel<Integer> derivedFilter = testModel.filters().get(Detail.INT_DERIVED);
		derivedFilter.set().greaterThan(30);
		assertEquals(2, testModel.items().included().size());
	}

	@Test
	public void validItems() {
		T tableModel = createTableModel(Employee.TYPE, connection());
		Entity dept = tableModel.entities().entity(Department.TYPE)
						.with(Department.ID, 1)
						.with(Department.NAME, "dept")
						.build();
		assertThrows(IllegalArgumentException.class, () -> tableModel.items().add(singletonList(dept)));
		assertThrows(IllegalArgumentException.class, () -> tableModel.items().included().add(0, singletonList(dept)));

		assertThrows(NullPointerException.class, () -> tableModel.items().add(singletonList(null)));
		assertThrows(NullPointerException.class, () -> tableModel.items().included().add(0, singletonList(null)));
	}

	@Test
	public void conditionChanged() {
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		ConditionModel<String> nameCondition = tableModel.query().conditions().get(Employee.NAME);
		nameCondition.operands().equal().set(JONES);
		assertTrue(tableModel.query().conditions().modified().is());
		tableModel.items().refresh();
		assertFalse(tableModel.query().conditions().modified().is());
		nameCondition.enabled().set(false);
		assertTrue(tableModel.query().conditions().modified().is());
		nameCondition.enabled().set(true);
		assertFalse(tableModel.query().conditions().modified().is());
	}

	@Test
	public void isConditionEnabled() {
		T tableModel = createTableModel(Employee.TYPE, connection());
		EntityQueryModel queryModel = tableModel.query();
		queryModel.conditions().required().predicate().set(conditions -> conditions.get(Employee.MGR_FK).enabled().is());
		tableModel.items().refresh();
		assertEquals(16, tableModel.items().included().size());
		queryModel.conditions().required().set(true);
		tableModel.items().refresh();
		assertEquals(0, tableModel.items().included().size());
		ConditionModel<Entity> mgrCondition = queryModel.conditions().get(Employee.MGR_FK);
		mgrCondition.operands().equal().set(null);
		mgrCondition.enabled().set(true);
		tableModel.items().refresh();
		assertEquals(1, tableModel.items().included().size());
		mgrCondition.enabled().set(false);
		tableModel.items().refresh();
		assertEquals(0, tableModel.items().included().size());
	}

	@Test
	public void persistenceEvents() throws EntityValidationException {
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		E employeeEditModel = tableModel.editModel();
		employeeEditModel.editor().entity().set(tableModel.items().included().get(0));
		String newName = "new name";
		employeeEditModel.editor().value(Employee.NAME).set(newName);
		E departmentEditModel = createEditModel(Department.TYPE, connection());
		departmentEditModel.editor().entity().set(employeeEditModel.editor().value(Employee.DEPARTMENT_FK).get());
		departmentEditModel.editor().value(Department.NAME).set(newName);
		EntityConnection connection = tableModel.connection();
		connection.startTransaction();
		try {
			employeeEditModel.editor().update();
			assertEquals(newName, tableModel.items().included().get(0).get(Employee.NAME));
			departmentEditModel.editor().update();
			assertEquals(newName, tableModel.items().included().get(0).get(Employee.DEPARTMENT_FK).get(Department.NAME));
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	public void editorSyncedOnUpdate() throws EntityValidationException {
		// When the selected row is updated via the table (bulk/inline editing), the editor's active entity is
		// refreshed to the new values so the edit form reflects them (AbstractEntityTableModel.onUpdate).
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		E editModel = tableModel.editModel();
		tableModel.selection().index().set(0);
		Entity selected = tableModel.selection().item().get();
		assertEquals(selected.get(Employee.NAME), editModel.editor().value(Employee.NAME).get());

		EntityConnection connection = tableModel.connection();
		connection.startTransaction();
		try {
			// Update the selected row via a copy, as table editing does (not the editor's own active entity).
			Entity edited = selected.copy().mutable();
			editModel.editor().value(Employee.NAME).set(edited, SYNCED);
			editModel.editor().tasks().update(singletonList(edited)).perform().handle();
			assertEquals(SYNCED, editModel.editor().value(Employee.NAME).get());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	public void editorNotSyncedOnUpdateWhenModified() throws EntityValidationException {
		// A modified editor is left untouched by a table-driven update, so unsaved edits are never overwritten.
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		E editModel = tableModel.editModel();
		tableModel.selection().index().set(0);
		Entity selected = tableModel.selection().item().get();
		editModel.editor().value(Employee.NAME).set("dirty");// unsaved edit in the editor

		EntityConnection connection = tableModel.connection();
		connection.startTransaction();
		try {
			Entity edited = selected.copy().mutable();
			editModel.editor().value(Employee.NAME).set(edited, SYNCED);
			editModel.editor().tasks().update(singletonList(edited)).perform().handle();
			assertEquals("dirty", editModel.editor().value(Employee.NAME).get());
		}
		finally {
			connection.rollbackTransaction();
		}
	}

	@Test
	public void replaceByKey() {
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.query().attributes().excluded().set(asList(Employee.JOB, Employee.SALARY));
		tableModel.items().refresh();
		Entity.Key jonesKey = tableModel.entities().primaryKey(Employee.TYPE, 3);
		tableModel.refresh(singleton(jonesKey));
		tableModel.select(singleton(jonesKey));
		Entity selected = tableModel.selection().item().get();
		assertTrue(selected.contains(Employee.NAME));
		assertTrue(selected.contains(Employee.COMMISSION));
		assertFalse(selected.contains(Employee.JOB));
		assertFalse(selected.contains(Employee.SALARY));
	}

	@Test
	public void selectionItemsFreshAfterReplace() {
		// selection().item()/items() derive from the selected index, so replacing a selected row's entity in place must
		// surface the new values — the invariant behind the bulk-edit and editor-sync fixes.
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		tableModel.selection().index().set(0);
		Entity selected = tableModel.selection().item().get();
		String originalName = selected.get(Employee.NAME);
		Entity replacement = selected.copy().mutable();
		replacement.set(Employee.NAME, REPLACED);
		tableModel.replace(singletonList(replacement));
		assertEquals(REPLACED, tableModel.selection().item().get().get(Employee.NAME));
		assertEquals(REPLACED, tableModel.selection().items().get().get(0).get(Employee.NAME));
		assertNotEquals(originalName, tableModel.selection().item().get().get(Employee.NAME));
	}

	@Test
	public void selectionAfterFilter() {
		// Filtering a selected row out of the included set drops it from the selection; still-included rows stay selected.
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		tableModel.selection().selectAll();
		Entity jones = tableModel.selection().items().get().stream()
						.filter(employee -> JONES.equals(employee.get(Employee.NAME)))
						.findFirst()
						.orElseThrow(IllegalStateException::new);
		tableModel.filters().get(Employee.NAME).operands().equal().set(JONES);
		tableModel.items().filter();
		assertTrue(tableModel.selection().items().get().contains(jones));
		tableModel.selection().items().get().forEach(selected ->
						assertTrue(tableModel.items().included().contains(selected)));
	}

	@Test
	public void selectionAfterSort() {
		// Sorting keeps the same entity selected (selection follows its row); its index reflects the new position.
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		tableModel.selection().index().set(0);
		Entity selected = tableModel.selection().item().get();
		tableModel.sort().descending(Employee.NAME);
		assertEquals(selected, tableModel.selection().item().get());
		tableModel.sort().ascending(Employee.NAME);
		assertEquals(selected, tableModel.selection().item().get());
		assertEquals(tableModel.items().included().indexOf(selected), tableModel.selection().index().get().intValue());
	}

	@Test
	public void singleAndMultipleSelection() {
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		MultiSelection<Entity> selection = tableModel.selection();
		assertFalse(selection.present().is());
		assertEquals(0, selection.count());
		assertFalse(selection.single().is());
		assertFalse(selection.multiple().is());

		selection.index().set(0);
		assertTrue(selection.present().is());
		assertTrue(selection.single().is());
		assertFalse(selection.multiple().is());
		assertEquals(1, selection.count());

		selection.indexes().set(asList(0, 1, 2));
		assertTrue(selection.multiple().is());
		assertFalse(selection.single().is());
		assertEquals(3, selection.count());

		selection.clear();
		assertFalse(selection.present().is());
		assertEquals(0, selection.count());
	}

	@Test
	public void selectionNavigation() {
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		MultiSelection<Entity> selection = tableModel.selection();

		selection.selectAll();
		assertEquals(tableModel.items().included().size(), selection.count());
		selection.clear();
		assertFalse(selection.present().is());

		selection.index().set(0);
		selection.indexes().increment();
		assertEquals(1, selection.index().get().intValue());
		selection.indexes().decrement();
		assertEquals(0, selection.index().get().intValue());

		selection.indexes().add(2);
		assertTrue(selection.indexes().contains(2));
		assertEquals(asList(0, 2), selection.indexes().get());
		selection.indexes().remove(0);
		assertFalse(selection.indexes().contains(0));
		assertEquals(singletonList(2), selection.indexes().get());
	}

	@Test
	public void sortAscendingDescending() {
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		tableModel.sort().ascending(Employee.NAME);
		assertSortedByName(tableModel.items().included().get(), true);
		tableModel.sort().descending(Employee.NAME);
		assertSortedByName(tableModel.items().included().get(), false);
	}

	@Test
	public void sortClear() {
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		tableModel.sort().ascending(Employee.NAME);
		assertEquals(SortOrder.ASCENDING, tableModel.sort().columns().get(Employee.NAME).sortOrder());
		tableModel.sort().clear();
		assertEquals(SortOrder.UNSORTED, tableModel.sort().columns().get(Employee.NAME).sortOrder());
		assertTrue(tableModel.sort().columns().get().isEmpty());
	}

	@Test
	public void sortPriority() {
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		tableModel.sort().order(Employee.JOB).set(SortOrder.ASCENDING);
		tableModel.sort().order(Employee.NAME).add(SortOrder.DESCENDING);
		// JOB is the primary sort column (priority 0), NAME the secondary (priority 1).
		assertEquals(0, tableModel.sort().columns().get(Employee.JOB).priority());
		assertEquals(1, tableModel.sort().columns().get(Employee.NAME).priority());
		assertEquals(2, tableModel.sort().columns().get().size());
		assertEquals(Employee.JOB, tableModel.sort().columns().get().get(0).identifier());
		// Rows are ordered by JOB ascending, then NAME descending within an equal JOB.
		List<Entity> items = tableModel.items().included().get();
		for (int i = 1; i < items.size(); i++) {
			Entity previous = items.get(i - 1);
			Entity current = items.get(i);
			int jobComparison = previous.get(Employee.JOB).compareTo(current.get(Employee.JOB));
			assertTrue(jobComparison <= 0);
			if (jobComparison == 0) {
				assertTrue(previous.get(Employee.NAME).compareTo(current.get(Employee.NAME)) >= 0);
			}
		}
	}

	@Test
	public void filterNotEqual() {
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		int total = tableModel.items().included().size();
		ConditionModel<String> jobFilter = tableModel.filters().get(Employee.JOB);
		jobFilter.operator().set(Operator.NOT_EQUAL);
		jobFilter.operands().equal().set("SALESMAN");
		tableModel.items().filter();
		assertTrue(tableModel.items().included().size() < total);
		tableModel.items().included().get().forEach(employee ->
						assertNotEquals("SALESMAN", employee.get(Employee.JOB)));
	}

	@Test
	public void filterEnabled() {
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		int total = tableModel.items().included().size();
		ConditionModel<String> jobFilter = tableModel.filters().get(Employee.JOB);
		jobFilter.operands().equal().set("CLERK");
		tableModel.items().filter();
		assertTrue(tableModel.items().included().size() < total);
		jobFilter.enabled().set(false);
		tableModel.items().filter();
		assertEquals(total, tableModel.items().included().size());
	}

	// Behind the model's back
	private static Entity updateName(int departmentId, String name, EntityConnection connection) {
		Entity department = connection.selectSingle(Department.ID.equalTo(departmentId));
		department.set(Department.NAME, name);

		return connection.updateSelect(department);
	}

	private static void assertSortedByName(List<Entity> items, boolean ascending) {
		for (int i = 1; i < items.size(); i++) {
			int comparison = items.get(i - 1).get(Employee.NAME).compareTo(items.get(i).get(Employee.NAME));
			assertTrue(ascending ? comparison <= 0 : comparison >= 0);
		}
	}

	@Test
	public void replace() {
		T tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		Entity employee = tableModel.items().included().get().get(0);
		Entity replacement = employee.copy().mutable();
		replacement.set(Employee.NAME, "REPLACED");
		tableModel.replace(singletonList(replacement));
		Entity updated = tableModel.items().included().get().stream()
						.filter(entity -> entity.primaryKey().equals(employee.primaryKey()))
						.findFirst()
						.orElseThrow(IllegalStateException::new);
		assertEquals("REPLACED", updated.get(Employee.NAME));
	}

	@Test
	public void preferences() {
		T source = createTableModel(Employee.TYPE, connection());
		// condition settings (only the settings are persisted, not the operand values)
		ConditionModel<String> nameCondition = source.query().conditions().get(Employee.NAME);
		nameCondition.autoEnable().set(false);
		nameCondition.caseSensitive().set(true);
		nameCondition.operands().wildcard().set(Wildcard.NONE);
		// filter settings
		source.filters().get(Employee.JOB).autoEnable().set(false);
		// multi-column sort
		source.sort().order(Employee.JOB).set(SortOrder.ASCENDING);
		source.sort().order(Employee.NAME).add(SortOrder.DESCENDING);

		Preferences preferences = jsonPreferences();
		source.store(preferences);

		T target = createTableModel(Employee.TYPE, connection());
		target.restore(preferences);

		ConditionModel<String> restored = target.query().conditions().get(Employee.NAME);
		assertFalse(restored.autoEnable().is());
		assertTrue(restored.caseSensitive().is());
		assertEquals(Wildcard.NONE, restored.operands().wildcard().getOrThrow());

		assertFalse(target.filters().get(Employee.JOB).autoEnable().is());

		assertEquals(SortOrder.ASCENDING, target.sort().columns().get(Employee.JOB).sortOrder());
		assertEquals(0, target.sort().columns().get(Employee.JOB).priority());
		assertEquals(SortOrder.DESCENDING, target.sort().columns().get(Employee.NAME).sortOrder());
		assertEquals(1, target.sort().columns().get(Employee.NAME).priority());
	}

	/**
	 * @return a EntityTableModel using {@link #testEntities} with an edit model
	 * @see Detail#TYPE
	 */
	protected abstract T createTestTableModel();

	protected abstract T createDepartmentTableModel();

	protected abstract T createTableModel(EntityType entityType, EntityConnection connection);

	protected abstract T createTableModel(E editModel);

	protected abstract E createEditModel(EntityType entityType, EntityConnection connection);

	private static List<Entity> initTestEntities(Entities entities) {
		List<Entity> testEntities = new ArrayList<>(5);
		String[] stringValues = new String[] {"a", "b", "c", "d", "e"};
		for (int i = 0; i < 5; i++) {
			testEntities.add(entities.entity(Detail.TYPE)
							.with(Detail.ID, (long) i + 1)
							.with(Detail.INT, i + 1)
							.with(Detail.STRING, stringValues[i])
							.build());
		}

		return testEntities;
	}
}