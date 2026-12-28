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
package is.codion.swing.framework.ui;

import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityValidator;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.model.EditorLink;
import is.codion.swing.common.ui.component.Components;
import is.codion.swing.common.ui.component.text.NumberField;
import is.codion.swing.common.ui.component.value.ComponentValue;
import is.codion.swing.framework.model.SwingEntityEditModel;
import is.codion.swing.framework.ui.EditorComponents.ComponentFactory;
import is.codion.swing.framework.ui.TestDomain.Department;
import is.codion.swing.framework.ui.TestDomain.Detail;
import is.codion.swing.framework.ui.TestDomain.Employee;
import is.codion.swing.framework.ui.component.EntitySearchField;
import is.codion.swing.framework.ui.component.EntitySearchInput;

import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static is.codion.framework.domain.entity.condition.Condition.and;
import static org.junit.jupiter.api.Assertions.*;

public final class EditorComponentsTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final EntityConnection CONNECTION = LocalEntityConnection.builder()
					.domain(new TestDomain())
					.user(UNIT_TEST_USER)
					.build();

	@Test
	void test() {
		SwingEntityEditModel editModel = new SwingEntityEditModel(Employee.TYPE, CONNECTION);
		EditorComponents components = EditorComponents.editorComponents(editModel.editor());
		ComponentFactory create = new ComponentFactory(components);
		create.textField(Employee.NAME);
		assertThrows(IllegalStateException.class, () -> create.textField(Employee.NAME));
		JTextField nameField = (JTextField) components.component(Employee.NAME).get();
		assertNotNull(nameField);
		assertThrows(IllegalStateException.class, () -> create.textField(Employee.NAME));
		assertFalse(components.component(Employee.JOB).optional().isPresent());
		assertThrows(IllegalStateException.class, () -> components.component(Employee.NAME).set(new JLabel()));

		ComponentValue<NumberField<Double>, Double> salary = Components.doubleField().buildValue();
		components.component(Employee.SALARY).set(salary);
		salary.set(2000d);
		assertEquals(salary.get(), editModel.editor().value(Employee.SALARY).get());
	}

	@Test
	void labelConfigurationKeepsTheCaption() {
		SwingEntityEditModel editModel = new SwingEntityEditModel(Employee.TYPE, CONNECTION);
		EditorComponents components = EditorComponents.editorComponents(editModel.editor());
		ComponentFactory create = new ComponentFactory(components);
		//the caption comes from the attribute definition, configuring the label must not discard it
		create.textField(Employee.NAME)
						.label(label -> label.horizontalAlignment(SwingConstants.TRAILING));
		JLabel label = components.component(Employee.NAME).label();
		assertEquals(editModel.entityDefinition().attributes().definition(Employee.NAME).caption(), label.getText());
		assertEquals(SwingConstants.TRAILING, label.getHorizontalAlignment());
	}

	@Test
	void detailComponentsShareTheSettings() {
		SwingEntityEditModel departmentEditModel = new SwingEntityEditModel(Department.TYPE, CONNECTION);
		SwingEntityEditModel employeeEditModel = new SwingEntityEditModel(Employee.TYPE, CONNECTION);
		departmentEditModel.editor().detail().add(EditorLink.builder()
						.editor(employeeEditModel.editor())
						.foreignKey(Employee.DEPARTMENT_FK)
						.build());
		EditorComponents components = EditorComponents.editorComponents(departmentEditModel.editor());
		components.defaults().textFieldColumns().set(7);
		EditorComponents detailComponents = components.detail().get(Employee.DEPARTMENT_FK);
		assertSame(components.defaults(), detailComponents.defaults());
		JTextField nameField = detailComponents.create().textField(Employee.NAME).build();
		assertEquals(7, nameField.getColumns());
	}

	@Test
	void unfinishedTextCleared() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			SwingEntityEditModel editModel = new SwingEntityEditModel(Employee.TYPE, CONNECTION);
			EditorComponents components = EditorComponents.editorComponents(editModel.editor());
			ComponentFactory create = components.create();
			JTextField hiredate = create.temporalField(Employee.HIREDATE).build();
			JTextField name = create.maskedTextField(Employee.NAME).mask("##-##").build();
			EntitySearchField department = create.searchField(Employee.DEPARTMENT_FK).build();
			EntitySearchInput manager = create.searchInput(Employee.MGR_FK).build();
			ComponentValue<NumberField<Double>, Double> commission = Components.doubleField().buildValue();
			components.component(Employee.COMMISSION).set(commission);

			editModel.editor().entity().set(employee(1));
			String hiredateEmpty = hiredate.getText();
			String nameEmpty = name.getText();
			Runnable type = () -> {
				hiredate.setText("0102");
				name.setText("12");
				department.setText("acc");
				manager.searchField().setText("bla");
				commission.component().setText("-");
				// no values yet
				assertFalse(editModel.editor().entity().modified().is());
				assertNotEquals(hiredateEmpty, hiredate.getText());
				assertNotEquals(nameEmpty, name.getText());
				assertFalse(commission.component().getText().isEmpty());
			};
			Runnable assertCleared = () -> {
				assertEquals(hiredateEmpty, hiredate.getText());
				assertEquals(nameEmpty, name.getText());
				assertEquals("", department.getText());
				assertFalse(department.pending().is());
				assertEquals("", manager.searchField().getText());
				assertEquals("", commission.component().getText());
			};

			// left alone as long as the same one is being edited
			type.run();
			editModel.editor().entity().replace(employee(1));
			assertEquals("acc", department.getText());
			assertNotEquals(hiredateEmpty, hiredate.getText());
			// another one, without values as well
			editModel.editor().entity().set(employee(2));
			assertCleared.run();
			type.run();
			editModel.editor().entity().defaults();
			assertCleared.run();
			type.run();
			editModel.editor().entity().clear();
			assertCleared.run();
			assertFalse(editModel.editor().entity().modified().is());
		});
	}

	@Test
	void unfinishedDetailTextCleared() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			SwingEntityEditModel departmentEditModel = new SwingEntityEditModel(Department.TYPE, CONNECTION);
			SwingEntityEditModel employeeEditModel = new SwingEntityEditModel(Employee.TYPE, CONNECTION);
			departmentEditModel.editor().detail().add(EditorLink.builder()
							.editor(employeeEditModel.editor())
							.foreignKey(Employee.DEPARTMENT_FK)
							.build());
			EditorComponents components = EditorComponents.editorComponents(departmentEditModel.editor());
			ComponentFactory create = components.detail().get(Employee.DEPARTMENT_FK).create();
			JTextField hiredate = create.temporalField(Employee.HIREDATE).build();
			EntitySearchField manager = create.searchField(Employee.MGR_FK).build();
			String hiredateEmpty = hiredate.getText();

			// the detail editor does not notify that its entity has changed
			hiredate.setText("0102");
			manager.setText("bla");
			departmentEditModel.editor().entity().defaults();
			assertEquals(hiredateEmpty, hiredate.getText());
			assertEquals("", manager.getText());
			hiredate.setText("0102");
			manager.setText("bla");
			departmentEditModel.editor().entity().clear();
			assertEquals(hiredateEmpty, hiredate.getText());
			assertEquals("", manager.getText());
		});
	}

	@Test
	void pendingSearchCleared() throws Exception {
		Entity department = CONNECTION.selectSingle(Department.NAME.equalTo("SALES"));
		Entity manager = CONNECTION.selectSingle(Employee.NAME.equalTo("BLAKE"));
		List<Entity> employees = CONNECTION.select(and(Employee.DEPARTMENT_FK.equalTo(department), Employee.MGR_FK.equalTo(manager)));
		SwingUtilities.invokeAndWait(() -> {
			SwingEntityEditModel editModel = new SwingEntityEditModel(Employee.TYPE, CONNECTION);
			ComponentFactory create = EditorComponents.editorComponents(editModel.editor()).create();
			EntitySearchField departmentField = create.searchField(Employee.DEPARTMENT_FK).build();
			EntitySearchField managerField = create.searchInput(Employee.MGR_FK).build().searchField();
			editModel.editor().entity().set(employees.get(0));
			String departmentText = departmentField.getText();
			String managerText = managerField.getText();
			Runnable type = () -> {
				departmentField.setText("acc");
				managerField.setText("");
				assertTrue(departmentField.pending().is());
				assertTrue(managerField.pending().is());
				// the ones selected still are
				assertFalse(editModel.editor().entity().modified().is());
			};
			Runnable assertCleared = () -> {
				assertEquals(department, editModel.editor().value(Employee.DEPARTMENT_FK).get());
				assertEquals(manager, editModel.editor().value(Employee.MGR_FK).get());
				assertEquals(departmentText, departmentField.getText());
				assertEquals(managerText, managerField.getText());
				assertFalse(departmentField.pending().is());
				assertFalse(managerField.pending().is());
			};

			// left alone as long as the same one is being edited
			type.run();
			editModel.editor().entity().replace(employees.get(0));
			assertEquals("acc", departmentField.getText());
			// another one with the same department and manager
			editModel.editor().entity().set(employees.get(1));
			assertCleared.run();
			// a new one, both persisted
			type.run();
			editModel.editor().entity().defaults();
			assertCleared.run();
		});
	}

	@Test
	void searchCancelled() throws Exception {
		// neither has a department
		searchCancelled(employee(2));
		// another department
		searchCancelled(CONNECTION.selectSingle(Employee.NAME.equalTo("MARTIN")));
	}

	private static void searchCancelled(Entity next) throws Exception {
		SwingEntityEditModel editModel = new SwingEntityEditModel(Employee.TYPE, CONNECTION);
		CountDownLatch searching = new CountDownLatch(1);
		CountDownLatch changed = new CountDownLatch(1);
		CountDownLatch selected = new CountDownLatch(1);
		editModel.editor().searchModels().get(Employee.DEPARTMENT_FK).condition().set(() -> {
			searching.countDown();
			await(changed);

			return Department.ID.isNotNull();
		});
		SwingUtilities.invokeAndWait(() -> {
			EntitySearchField department = EditorComponents.editorComponents(editModel.editor()).create()
							.searchField(Employee.DEPARTMENT_FK)
							.build();
			editModel.editor().entity().set(employee(1));
			department.setText("accounting");
			KeyEvent enter = new KeyEvent(department, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_ENTER, KeyEvent.CHAR_UNDEFINED);
			for (KeyListener listener : department.getKeyListeners()) {
				listener.keyPressed(enter);
			}
		});
		await(searching);
		SwingUtilities.invokeAndWait(() -> {
			editModel.editor().entity().set(next);
			editModel.editor().value(Employee.DEPARTMENT_FK).addListener(selected::countDown);
		});
		changed.countDown();
		assertFalse(selected.await(200, TimeUnit.MILLISECONDS));
		assertEquals(next.get(Employee.DEPARTMENT_FK), editModel.editor().value(Employee.DEPARTMENT_FK).get());
		assertFalse(editModel.editor().entity().modified().is());
	}

	private static void await(CountDownLatch latch) {
		try {
			assertTrue(latch.await(10, TimeUnit.SECONDS));
		}
		catch (InterruptedException e) {
			throw new RuntimeException(e);
		}
	}

	private static Entity employee(int id) {
		Entity.Builder builder = CONNECTION.entities().entity(Employee.TYPE);
		CONNECTION.entities().definition(Employee.TYPE).columns().definitions().stream()
						.map(ColumnDefinition::attribute)
						.forEach(column -> builder.with(column, null));

		return builder.with(Employee.ID, id).build();
	}

	@Test
	void textFieldColumns() {
		SwingEntityEditModel editModel = new SwingEntityEditModel(Employee.TYPE, CONNECTION);
		EditorComponents components = EditorComponents.editorComponents(editModel.editor());
		components.defaults().textFieldColumns().set(7);
		ComponentFactory create = components.create();
		assertEquals(7, create.textField(Employee.NAME).build().getColumns());
		assertEquals(7, create.searchField(Employee.DEPARTMENT_FK).build().getColumns());
		assertEquals(7, create.textInput(Employee.JOB).build().textField().getColumns());
		assertEquals(7, create.temporalInput(Employee.HIREDATE).build().temporalField().getColumns());
		// explicitly specified columns win
		assertEquals(3, create.textField(Employee.SALARY).columns(3).build().getColumns());
		// 0 disables the default, the field sizing to its contents
		components.defaults().textFieldColumns().set(0);
		assertEquals(0, create.textField(Employee.COMMISSION).build().getColumns());
		// the application wide default initializes the panel default
		EditorComponents.TEXT_FIELD_COLUMNS.set(20);
		try {
			assertEquals(20, EditorComponents.editorComponents(editModel.editor()).defaults().textFieldColumns().getOrThrow());
		}
		finally {
			EditorComponents.TEXT_FIELD_COLUMNS.set(12);
		}
	}

	@Test
	void form() {
		SwingEntityEditModel editModel = new SwingEntityEditModel(Employee.TYPE, CONNECTION);
		EditorComponents components = EditorComponents.editorComponents(editModel.editor());
		ComponentFactory create = components.create();
		create.textField(Employee.NAME);
		create.textField(Employee.JOB);
		// a component set directly comes without a label, the form supplies the caption based one
		JTextField salaryField = new JTextField();
		components.component(Employee.SALARY).set(salaryField);
		// the attribute based add() is available after an inherited builder method, the builder being self-typed,
		// and attribute based inputs mix with plain ones
		JTextField plainField = new JTextField();
		JPanel form = create.form()
						.name("form")
						.add(Employee.NAME, Employee.JOB)
						.add(new JLabel("Plain"), plainField)
						.add(Employee.SALARY)
						.columns(2)
						.build();
		assertEquals("form", form.getName());
		assertTrue(form.isAncestorOf(plainField));
		assertTrue(form.isAncestorOf(components.component(Employee.NAME).get()));
		assertTrue(form.isAncestorOf(components.component(Employee.NAME).label()));
		assertTrue(form.isAncestorOf(components.component(Employee.JOB).get()));
		JLabel salaryLabel = components.component(Employee.SALARY).label();
		assertEquals(editModel.entityDefinition().attributes().definition(Employee.SALARY).caption(), salaryLabel.getText());
		assertSame(salaryField, salaryLabel.getLabelFor());
		assertTrue(form.isAncestorOf(salaryLabel));
		// no component associated with the attribute
		assertThrows(IllegalStateException.class, () -> create.form().add(Employee.HIREDATE));
	}

	@Test
	void toolTipEscapesTheLinesWhenTheyAreHtml() {
		SwingEntityEditModel editModel = new SwingEntityEditModel(Detail.TYPE, CONNECTION);
		editModel.editor().validator().set(new EntityValidator() {
			@Override
			public Optional<String> warning(Entity entity, Attribute<?> attribute) {
				return attribute.equals(Detail.BOOLEAN) || attribute.equals(Detail.BOOLEAN_NULLABLE) ?
								Optional.of("must be < 10 & > 1") : Optional.empty();
			}
		});
		editModel.editor().value(Detail.BOOLEAN).set(true);
		ComponentFactory factory = new ComponentFactory(EditorComponents.editorComponents(editModel.editor()));
		// beside the description
		assertEquals("<html>must be &lt; 10 &amp; &gt; 1<br>A boolean attribute</html>",
						factory.checkBox(Detail.BOOLEAN).build().getToolTipText());
		// on its own, plain text
		assertEquals("must be < 10 & > 1", factory.nullableCheckBox(Detail.BOOLEAN_NULLABLE).build().getToolTipText());
	}

	@Test
	void derived() {
		SwingEntityEditModel editModel = new SwingEntityEditModel(Detail.TYPE, CONNECTION);
		EditorComponents components = EditorComponents.editorComponents(editModel.editor());
		ComponentFactory factory = new ComponentFactory(components);
		JTextField textField = factory.textField(Detail.INT_DERIVED).build();
		assertFalse(textField.isEnabled());
	}

	@Test
	void inputPanelLabel() {
		SwingEntityEditModel editModel = new SwingEntityEditModel(Employee.TYPE, CONNECTION);
		EditorComponents components = EditorComponents.editorComponents(editModel.editor());
		ComponentFactory create = new ComponentFactory(components);
		create.textField(Employee.NAME);
		create.textField(Employee.JOB);
		create.textField(Employee.SALARY);

		// The caption based label the factory supplies, when nothing else is specified.
		assertEquals(Employee.NAME.name(), ((JLabel) labelOf(create.inputPanel(Employee.NAME).build())).getText());

		// Overriding it, through an inherited overload and through one of the panel builder's own. Which of the
		// five label() overloads a call binds to follows from the argument's static type, so any of them has to
		// be able to replace the factory's - it is the last call that counts, not which overload was used.
		assertEquals("The job", ((JLabel) labelOf(create.inputPanel(Employee.JOB)
						.label("The job")
						.build())).getText());
		JTextField ownLabel = new JTextField("The salary");
		assertSame(ownLabel, labelOf(create.inputPanel(Employee.SALARY)
						.label(() -> ownLabel)
						.build()));
	}

	// The label is the panel's first child, the input component its second - see InputPanelLayout.
	private static JComponent labelOf(JPanel inputPanel) {
		assertEquals(2, inputPanel.getComponentCount());

		return (JComponent) inputPanel.getComponent(0);
	}
}
