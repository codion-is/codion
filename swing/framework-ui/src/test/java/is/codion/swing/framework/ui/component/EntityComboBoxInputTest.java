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
 * Copyright (c) 2023 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.framework.ui.component;

import is.codion.common.reactive.state.State;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.swing.common.ui.component.text.NumberField;
import is.codion.swing.common.ui.component.value.ComponentValue;
import is.codion.swing.common.ui.control.CommandControl;
import is.codion.swing.common.ui.control.Control;
import is.codion.swing.common.ui.key.KeyEvents;
import is.codion.swing.framework.model.component.SwingEntityComboBoxModel;
import is.codion.swing.framework.ui.TestDomain;
import is.codion.swing.framework.ui.TestDomain.Department;
import is.codion.swing.framework.ui.TestDomain.Employee;

import org.junit.jupiter.api.Test;

import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusListener;

import static is.codion.swing.common.ui.key.KeyEvents.MENU_SHORTCUT_MASK;
import static is.codion.swing.common.ui.key.KeyEvents.keyStroke;
import static java.awt.event.InputEvent.SHIFT_DOWN_MASK;
import static java.awt.event.KeyEvent.*;
import static java.util.Arrays.asList;
import static javax.swing.JComponent.WHEN_FOCUSED;
import static org.junit.jupiter.api.Assertions.*;

public final class EntityComboBoxInputTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final EntityConnection CONNECTION = LocalEntityConnection.builder()
					.domain(new TestDomain())
					.user(UNIT_TEST_USER)
					.build();

	@Test
	void baseline() {
		SwingEntityComboBoxModel model = SwingEntityComboBoxModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.build();
		EntityComboBoxInput panel = EntityComboBoxInput.builder()
						.model(model)
						.build();
		Dimension size = panel.getPreferredSize();
		assertEquals(panel.comboBox().getBaseline(size.width, size.height), panel.getBaseline(size.width, size.height));
		assertTrue(panel.getBaseline(size.width, size.height) >= 0);
		assertEquals(panel.comboBox().getBaselineResizeBehavior(), panel.getBaselineResizeBehavior());
	}

	@Test
	void test() {
		SwingEntityComboBoxModel model = SwingEntityComboBoxModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.build();
		model.items().refresh();
		ComponentValue<EntityComboBoxInput, Entity> value = EntityComboBoxInput.builder()
						.model(model)
						.buildValue();
		Entity sales = CONNECTION.selectSingle(
						Department.NAME.equalTo("SALES"));
		model.selection().item().set(sales);
		assertEquals(sales, value.get());
		value.clear();
		Entity entity = model.selection().item().get();
		assertNull(entity);
		value.set(sales);
		assertEquals(sales, model.selection().item().get());
	}

	@Test
	void keyEventsAndListenersLandOnTheComboBox() {
		FocusListener focusListener = new FocusAdapter() {};
		EntityComboBoxInput panel = EntityComboBoxInput.builder()
						.model(SwingEntityComboBoxModel.builder()
										.entityType(Department.TYPE)
										.connection(CONNECTION)
										.build())
						.keyEvent(KeyEvents.builder()
										.keyCode(VK_F5)
										.action(Control.action(e -> {})))
						.focusListener(focusListener)
						.build();
		KeyStroke f5 = KeyStroke.getKeyStroke(VK_F5, 0);
		assertNull(panel.getInputMap(WHEN_FOCUSED).get(f5));
		assertNotNull(panel.comboBox().getInputMap(WHEN_FOCUSED).get(f5));
		assertFalse(asList(panel.getFocusListeners()).contains(focusListener));
		assertTrue(asList(panel.comboBox().getFocusListeners()).contains(focusListener));
	}

	@Test
	void enabledAndToolTipReachTheComboBox() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			State enabled = State.state();
			EntityComboBoxInput panel = EntityComboBoxInput.builder()
							.model(SwingEntityComboBoxModel.builder()
											.entityType(Department.TYPE)
											.connection(CONNECTION)
											.build())
							.editPanel(() -> null)
							.includeAddButton(true)
							.enabled(enabled)
							.toolTipText("tip")
							.build();
			CommandControl addControl = panel.comboBox().addControl().orElseThrow(IllegalStateException::new);
			assertFalse(panel.comboBox().isEnabled());
			assertFalse(addControl.isEnabled());
			enabled.set(true);
			assertTrue(panel.comboBox().isEnabled());
			assertTrue(addControl.isEnabled());
			assertEquals("tip", panel.comboBox().getToolTipText());
		});
	}

	@Test
	void noEditPanel() {
		EntityComboBoxInput panel = EntityComboBoxInput.builder()
						.model(SwingEntityComboBoxModel.builder()
										.entityType(Department.TYPE)
										.connection(CONNECTION)
										.build())
						.includeAddButton(true)
						.includeEditButton(true)
						.build();
		assertFalse(panel.comboBox().addControl().isPresent());
		assertFalse(panel.comboBox().editControl().isPresent());
		// no buttons, the combo box alone
		assertEquals(1, panel.getComponentCount());
		assertSame(panel.comboBox(), panel.getComponent(0));
	}

	@Test
	void selectorField() throws Exception {
		SwingEntityComboBoxModel model = SwingEntityComboBoxModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.build();
		// off the EDT, where a refresh runs in the background
		model.items().refresh();
		SwingUtilities.invokeAndWait(() -> {
			State enabled = State.state(true);
			EntityComboBoxInput panel = EntityComboBoxInput.builder()
							.model(model)
							.editPanel(() -> null)
							.selectorField(Department.ID, field -> field.columns(4))
							.transferFocusOnEnter(true)
							.enabled(enabled)
							.toolTipText("tip")
							.name("department")
							.build();
			NumberField<Integer> field = (NumberField<Integer>) panel.selectorField().orElseThrow(IllegalStateException::new);
			assertSame(field, ((BorderLayout) panel.getLayout()).getLayoutComponent(BorderLayout.WEST));
			assertEquals(4, field.getColumns());
			assertEquals("department:selector", field.getName());
			assertEquals("tip", field.getToolTipText());
			// a value selects the item with an equal one
			field.set(30);
			assertEquals("SALES", model.selection().item().getOrThrow().get(Department.NAME));
			// a value no item has clears the selection
			field.set(50);
			assertNull(model.selection().item().get());
			// the field displays the value of the item selected
			model.selection().item().set(CONNECTION.selectSingle(Department.ID.equalTo(20)));
			assertEquals(20, field.get());
			model.selection().item().set(null);
			assertNull(field.get());
			// the add and edit key strokes, and Enter in both directions
			assertNotNull(field.getInputMap(WHEN_FOCUSED).get(keyStroke(VK_INSERT)));
			assertNotNull(field.getInputMap(WHEN_FOCUSED).get(keyStroke(VK_INSERT, MENU_SHORTCUT_MASK)));
			assertNotNull(field.getInputMap(WHEN_FOCUSED).get(keyStroke(VK_ENTER)));
			assertNotNull(field.getInputMap(WHEN_FOCUSED).get(keyStroke(VK_ENTER, SHIFT_DOWN_MASK)));
			enabled.set(false);
			assertFalse(field.isEnabled());
		});
	}

	@Test
	void selectorFieldAttribute() {
		EntityComboBoxInput.Builder builder = EntityComboBoxInput.builder()
						.model(SwingEntityComboBoxModel.builder()
										.entityType(Department.TYPE)
										.connection(CONNECTION)
										.build());
		assertThrows(IllegalArgumentException.class, () -> builder.selectorField(Employee.NAME));
		assertFalse(builder.build().selectorField().isPresent());
		// a string attribute
		JTextField field = builder.selectorField(Department.NAME).build().selectorField().orElseThrow(IllegalStateException::new);
		assertFalse(field instanceof NumberField);
	}
}
