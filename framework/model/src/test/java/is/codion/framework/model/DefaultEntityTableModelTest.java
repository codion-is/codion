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

import is.codion.common.model.component.table.FilterTableModel;
import is.codion.common.model.selection.MultiSelection;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.Operator;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.model.EntityEditor.ComponentModels;
import is.codion.framework.model.EntityEditor.EditorTask;
import is.codion.framework.model.test.AbstractEntityTableModelTest;
import is.codion.framework.model.test.TestDomain.Department;
import is.codion.framework.model.test.TestDomain.Detail;
import is.codion.framework.model.test.TestDomain.Employee;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.prefs.Preferences;

import static is.codion.common.model.preferences.JsonPreferences.jsonPreferences;
import static is.codion.framework.domain.entity.condition.Condition.keys;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Exercises the shared {@link AbstractEntityTableModelTest} contract against a minimal, toolkit-free concrete
 * {@link AbstractEntityTableModel} (a synchronous, {@code javax.swing}-free double), so the model-layer table tests
 * run in the common module rather than only through a UI platform.
 */
public final class DefaultEntityTableModelTest extends
				AbstractEntityTableModelTest<DefaultEntityTableModelTest.TestEntityEditModel,
								DefaultEntityTableModelTest.TestEntityTableModel, DefaultEntityTableModelTest.TestEntityEditor> {

	@Test
	void config() {
		TestEntityTableModel tableModel = new TestEntityTableModel(createEditModel(Employee.TYPE, connection()), config -> config
						.conditions(conditions -> conditions
										.exclude(Employee.COMMISSION))
						.filters(filters -> filters
										.exclude(Employee.SALARY)
										.condition(Employee.NAME, name -> name.operator(Operator.NOT_EQUAL))));
		assertThrows(IllegalArgumentException.class, () -> tableModel.query().conditions().get(Employee.COMMISSION));
		assertThrows(IllegalArgumentException.class, () -> tableModel.filters().get(Employee.SALARY));
		assertEquals(Operator.NOT_EQUAL, tableModel.filters().get(Employee.NAME).operator().get());
		// the items provided by the query model, the filters applied
		tableModel.items().refresh();
		int employees = tableModel.items().included().size();
		tableModel.filters().get(Employee.NAME).operands().equal().set("KING");
		assertEquals(employees - 1, tableModel.items().included().size());
	}

	@Test
	void editModelPreferences() {
		// A table backed model persists its edit model on its behalf, so a stand-alone table model is self-sufficient
		TestEntityTableModel source = createTableModel(Employee.TYPE, connection());
		source.editModel().note.set("hello");

		Preferences preferences = jsonPreferences();
		source.store(preferences);

		TestEntityTableModel target = createTableModel(Employee.TYPE, connection());
		target.restore(preferences);
		assertEquals("hello", target.editModel().note.getOrThrow());
	}

	@Test
	void selectedRowKeptWhenEditedWhileDetailsLoad() {
		// the details are loaded in the background, the editor notifying once they are
		List<EditorTask<Entity>> loading = new ArrayList<>();
		TestEntityEditModel departmentModel = new TestEntityEditModel(new TestEntityEditor(Department.TYPE, connection()) {
			@Override
			protected void execute(EditorTask<Entity> task) {
				loading.add(task);
			}
		});
		departmentModel.editor().detail().add(EditorLink.builder()
						.editor(new TestEntityEditor(Employee.TYPE, connection()))
						.foreignKey(Employee.DEPARTMENT_FK)
						.build());
		TestEntityTableModel tableModel = createTableModel(departmentModel);
		tableModel.items().refresh();
		// without employees, a detail editor taking one at most
		tableModel.select(singletonList(tableModel.entities().primaryKey(Department.TYPE, 40)));
		assertEquals(1, loading.size());

		// edited, and the row fetched again meanwhile, modified by someone else
		departmentModel.editor().value(Department.LOCATION).set("edited");
		Entity fresher = tableModel.selection().item().get().copy().mutable();
		fresher.set(Department.NAME, "fresher");
		fresher.save();
		tableModel.replace(singletonList(fresher));
		loading.get(0).perform().handle();
		assertEquals("edited", departmentModel.editor().value(Department.LOCATION).get());
		assertEquals("fresher", tableModel.selection().item().get().get(Department.NAME));
	}

	@Test
	void populatedValueLoadedOnceOnReplace() {
		// loaded in the background each time the editor is given a fresher instance of the entity it holds,
		// the editor notifying once it has been
		List<EditorTask<Entity>> loading = new ArrayList<>();
		TestEntityEditModel editModel = new TestEntityEditModel(new TestEntityEditor(Employee.TYPE, connection()) {
			@Override
			protected void execute(EditorTask<Entity> task) {
				loading.add(task);
			}
		});
		TestEntityEditor editor = editModel.editor();
		editor.value(Employee.DATA).populate().set(true);
		TestEntityTableModel tableModel = createTableModel(editModel);
		tableModel.items().refresh();
		tableModel.selection().index().set(0);
		loading.remove(0).perform().handle();
		List<Entity> replaced = new ArrayList<>();
		editor.entity().replaced().addConsumer(replaced::add);

		Entity fresher = tableModel.selection().item().get().copy().mutable();
		fresher.set(Employee.NAME, "fresher");
		fresher.save();
		tableModel.replace(singletonList(fresher));
		assertEquals("fresher", editor.value(Employee.NAME).get());
		assertEquals(1, loading.size());
		assertTrue(replaced.isEmpty());
		loading.remove(0).perform().handle();
		assertEquals(1, replaced.size());
	}

	@Override
	protected TestEntityTableModel createTestTableModel() {
		return new TestEntityTableModel(Detail.TYPE, testEntities, connection());
	}

	@Override
	protected TestEntityTableModel createDepartmentTableModel() {
		TestEntityTableModel deptModel = createTableModel(Department.TYPE, testModel.connection());
		deptModel.sort().ascending(Department.NAME);

		return deptModel;
	}

	@Override
	protected TestEntityTableModel createTableModel(EntityType entityType, EntityConnection connection) {
		return createTableModel(createEditModel(entityType, connection));
	}

	@Override
	protected TestEntityTableModel createTableModel(TestEntityEditModel editModel) {
		return new TestEntityTableModel(editModel);
	}

	@Override
	protected TestEntityEditModel createEditModel(EntityType entityType, EntityConnection connection) {
		return new TestEntityEditModel(entityType, connection);
	}

	/**
	 * A minimal concrete {@link AbstractEntityTableModel}: the UI-agnostic {@link FilterTableModel} default
	 * (synchronous) refresher, an empty {@link #orderBy()} and no-op {@link #onRowsUpdated}. Mirrors the shape of
	 * {@code AndroidEntityTableModel}, the real minimal implementation.
	 */
	public static final class TestEntityTableModel extends AbstractEntityTableModel<TestEntityEditModel, TestEntityEditor> {

		private final EntityRowEditor rowEditor;

		TestEntityTableModel(TestEntityEditModel editModel) {
			this(editModel, config -> {});
		}

		private TestEntityTableModel(TestEntityEditModel editModel, Consumer<Config> config) {
			super(editModel, filterModel(editModel), config);
			this.rowEditor = new AbstractEntityRowEditor<TestEntityEditor>(editModel.editor()) {};
		}

		private TestEntityTableModel(EntityType entityType, Collection<Entity> entities, EntityConnection connection) {
			this(new TestEntityEditModel(entityType, connection), entities);
		}

		private TestEntityTableModel(TestEntityEditModel editModel, Collection<Entity> entities) {
			super(editModel, filterModel(editModel).build());
			this.rowEditor = new AbstractEntityRowEditor<TestEntityEditor>(editModel.editor()) {};
			items().add(entities);
		}

		@Override
		public MultiSelection<Entity> selection() {
			return filterModel().selection();
		}

		@Override
		public EntityRowEditor rowEditor() {
			return rowEditor;
		}

		@Override
		public void refresh(Collection<Entity.Key> keys) {
			if (!keys.isEmpty()) {
				replace(connection().select(Select.where(keys(keys))
								.attributes(query().attributes().defaults().get())
								.include(query().attributes().included().get())
								.exclude(query().attributes().excluded().get())
								.build()));
			}
		}

		@Override
		protected void onRowsUpdated(int fromIndex, int toIndex) {}

		private static FilterTableModel.Builder<Entity, Attribute<?>, ?> filterModel(TestEntityEditModel editModel) {
			return FilterTableModel.<Entity, Attribute<?>>builder()
							.columns(tableColumns(editModel.entityDefinition()))
							.validator(itemValidator(editModel.entityDefinition().type()));
		}
	}

	public static final class TestEntityEditModel extends AbstractEntityEditModel<TestEntityEditor> {

		// Exercises the edit model preferences hook, persisted by the table model on its behalf.
		final Value<String> note = Value.nullable();

		public TestEntityEditModel(EntityType entityType, EntityConnection connection) {
			this(new TestEntityEditor(entityType, connection));
		}

		private TestEntityEditModel(TestEntityEditor editor) {
			super(editor);
		}

		@Override
		public void store(Preferences preferences) {
			note.optional().ifPresent(value -> preferences.put("note", value));
		}

		@Override
		public void restore(Preferences preferences) {
			note.set(preferences.get("note", null));
		}
	}

	public static class TestEntityEditor extends AbstractEntityEditor<TestEntityEditor> {

		public TestEntityEditor(EntityType entityType, EntityConnection connection) {
			this(entityType, connection, new TestComponentModels() {});
		}

		public TestEntityEditor(EntityType entityType, EntityConnection connection, TestComponentModels componentModels) {
			super(entityType, connection, componentModels);
		}

		@Override
		public TestEntityEditor create(EntityType entityType) {
			return new TestEntityEditor(entityType, connection());
		}

		@Override
		public TestEntityEditor create(EntityType entityType, ComponentModels componentModels) {
			return new TestEntityEditor(entityType, connection(), (TestComponentModels) componentModels);
		}
	}

	public interface TestComponentModels extends ComponentModels {}
}
