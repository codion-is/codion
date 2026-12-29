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
import is.codion.swing.common.ui.control.Control;
import is.codion.swing.framework.model.SwingEntityModel;
import is.codion.swing.framework.ui.EntityPanel.PanelState;
import is.codion.swing.framework.ui.TestDomain.Department;
import is.codion.swing.framework.ui.TestDomain.Employee;

import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static is.codion.swing.framework.ui.EntityPanel.ControlKeys.*;
import static java.awt.event.InputEvent.*;
import static java.awt.event.KeyEvent.VK_R;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

public final class EntityPanelTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final EntityConnection CONNECTION = LocalEntityConnection.builder()
					.domain(new TestDomain())
					.user(UNIT_TEST_USER)
					.build();

	@Test
	void test() {
		SwingEntityModel deptModel = new SwingEntityModel(Department.TYPE, CONNECTION);
		EntityPanel deptPanel = new EntityPanel(deptModel, null, (EntityTablePanel) null);
		assertFalse(deptPanel.containsEditPanel());
		assertThrows(IllegalStateException.class, deptPanel::editPanel);
		assertFalse(deptPanel.containsTablePanel());
		assertThrows(IllegalStateException.class, deptPanel::tablePanel);
		assertNotNull(deptPanel.model().editModel());
		assertNotNull(deptPanel.model().tableModel());

		// panel with a default table panel
		deptPanel = new EntityPanel(deptModel, new EntityEditPanel(deptModel.editModel()) {
			@Override
			protected void initializeUI() {}
		});
		deptPanel.initialize();
		assertNotNull(deptPanel.editPanel());
		assertNotNull(deptPanel.tablePanel());

		deptPanel = new EntityPanel(deptModel, new EntityEditPanel(deptModel.editModel()) {
			@Override
			protected void initializeUI() {}
		}, (EntityTablePanel) null);
		deptPanel.initialize();
		assertNotNull(deptPanel.editPanel());
		assertThrows(IllegalStateException.class, deptPanel::tablePanel);

		EntityPanel testPanel = deptPanel;
		assertThrows(IllegalArgumentException.class, () -> testPanel.detail().add(testPanel));
	}

	@Test
	void keyStrokes() {
		// every control given a key stroke is bound on the panel, the navigation controls only with keyboard navigation
		SwingEntityModel deptModel = new SwingEntityModel(Department.TYPE, CONNECTION);
		KeyStroke refresh = KeyStroke.getKeyStroke(VK_R, CTRL_DOWN_MASK | ALT_DOWN_MASK | SHIFT_DOWN_MASK);
		EntityPanel panel = new EntityPanel(deptModel, new EntityEditPanel(deptModel.editModel()) {
			@Override
			protected void initializeUI() {}
		}, config -> config
						.keyStroke(REFRESH, keyStroke -> keyStroke.set(refresh))
						.keyboardNavigation(false));
		panel.initialize();
		assertTrue(bound(panel, refresh, panel.control(REFRESH).get()));
		assertTrue(bound(panel, FOCUS_EDIT_PANEL.defaultKeystroke().get(), panel.control(FOCUS_EDIT_PANEL).get()));
		assertNotNull(panel.control(NAVIGATE_UP).get());
		assertNull(panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(NAVIGATE_UP.defaultKeystroke().get()));
	}

	@Test
	void keyStrokeCollision() {
		// with a table panel control the entity panel makes available
		SwingEntityModel deptModel = new SwingEntityModel(Department.TYPE, CONNECTION);
		EntityPanel panel = new EntityPanel(deptModel, config -> config.keyStroke(REFRESH, keyStroke ->
						keyStroke.set(EntityTablePanel.ControlKeys.FOCUS_TABLE.defaultKeystroke().get())));
		assertThrows(IllegalStateException.class, panel::initialize);
	}

	@Test
	void editPanelStateValidator() {
		SwingEntityModel deptModel = new SwingEntityModel(Department.TYPE, CONNECTION);
		//a disabled edit state is rejected instead of silently desyncing the value from the UI
		EntityPanel panel = new EntityPanel(deptModel, new EntityEditPanel(deptModel.editModel()) {
			@Override
			protected void initializeUI() {}
		}, config -> config.enabledEditPanelStates(PanelState.EMBEDDED, PanelState.WINDOW));
		assertThrows(IllegalArgumentException.class, () -> panel.editPanelState().set(PanelState.HIDDEN));

		//a panel without an edit panel rejects an edit state change instead of an obscure NPE
		EntityPanel tableOnly = new EntityPanel(deptModel, null, (EntityTablePanel) null);
		assertThrows(IllegalArgumentException.class, () -> tableOnly.editPanelState().set(PanelState.HIDDEN));
	}

	@Test
	void initialFocus() throws InterruptedException, InvocationTargetException {
		SwingEntityModel deptModel = new SwingEntityModel(Department.TYPE, CONNECTION);
		List<String> requests = new ArrayList<>();
		FocusField form = new FocusField("form", requests);
		FocusField view = new FocusField("view", requests);
		EntityPanel panel = new EntityPanel(deptModel, new EntityEditPanel(deptModel.editModel()) {
			@Override
			protected void initializeUI() {
				focus().initial().set(form);
				add(form);
			}

			@Override
			public boolean isShowing() {
				// no windows are displayed
				return SwingUtilities.getAncestorOfClass(EntityPanel.class, this) != null;
			}
		}, (EntityTablePanel) null) {
			@Override
			protected void initializeUI() {
				super.initializeUI();
				add(view, BorderLayout.EAST);
			}
		};
		panel.initialize();
		SwingUtilities.invokeAndWait(requests::clear);

		// the edit panel by default
		assertRequested("form", requests, panel::requestInitialFocus);
		assertSame(form, panel.getFocusTraversalPolicy().getDefaultComponent(panel));

		panel.initialFocus().set(view);
		assertRequested("view", requests, panel::requestInitialFocus);
		assertSame(view, panel.getFocusTraversalPolicy().getDefaultComponent(panel));
		// the edit panel when displayed
		assertRequested("view", requests, () -> panel.editPanelState().set(PanelState.HIDDEN));
		assertRequested("form", requests, () -> panel.editPanelState().set(PanelState.EMBEDDED));

		panel.initialFocus().clear();
		assertRequested("form", requests, panel::requestInitialFocus);
	}

	@Test
	void detailPanels() {
		SwingEntityModel deptModel = new SwingEntityModel(Department.TYPE, CONNECTION);
		SwingEntityModel empModel = new SwingEntityModel(Employee.TYPE, CONNECTION);
		deptModel.detail().add(empModel);

		EntityPanel deptPanel = new EntityPanel(deptModel);
		EntityPanel empPanel = new EntityPanel(empModel);

		deptPanel.detail().add(empPanel);
		assertThrows(IllegalArgumentException.class, () -> deptPanel.detail().add(empPanel));
		assertNotNull(deptPanel.detail().get(Employee.TYPE));
		assertEquals(0, deptPanel.detail().active().size());

		assertSame(deptPanel, empPanel.parentPanel().orElseThrow(IllegalStateException::new));

		// activates the detail panel
		deptPanel.initialize();
		assertThrows(IllegalStateException.class, () -> deptPanel.detail().add(empPanel));
		assertEquals(1, deptPanel.detail().active().size());

		deptModel.detail().active(empModel).set(false);
		assertEquals(0, deptPanel.detail().active().size());
	}

	@Test
	void panelsMustBelongToTheEntityModel() {
		SwingEntityModel deptModel = new SwingEntityModel(Department.TYPE, CONNECTION);
		SwingEntityModel empModel = new SwingEntityModel(Employee.TYPE, CONNECTION);

		EntityEditPanel empEditPanel = new EntityEditPanel(empModel.editModel()) {
			@Override
			protected void initializeUI() {}
		};
		EntityTablePanel empTablePanel = new EntityTablePanel(empModel.tableModel());

		// the mistake this guards against: the panels are consistent with each other,
		// but built against a different entity model than the one given to EntityPanel
		String editMessage = assertThrows(IllegalArgumentException.class,
						() -> new EntityPanel(deptModel, empEditPanel)).getMessage();
		assertTrue(editMessage.contains(Department.TYPE.name()) && editMessage.contains(Employee.TYPE.name()), editMessage);

		String tableMessage = assertThrows(IllegalArgumentException.class,
						() -> new EntityPanel(deptModel, empTablePanel)).getMessage();
		assertTrue(tableMessage.contains(Department.TYPE.name()) && tableMessage.contains(Employee.TYPE.name()), tableMessage);

		// a second model of the same type is still the wrong instance
		SwingEntityModel otherDeptModel = new SwingEntityModel(Department.TYPE, CONNECTION);
		assertThrows(IllegalArgumentException.class,
						() -> new EntityPanel(deptModel, new EntityEditPanel(otherDeptModel.editModel()) {
							@Override
							protected void initializeUI() {}
						}));

		// the matching panels are accepted
		assertNotNull(new EntityPanel(empModel, empEditPanel, empTablePanel));
	}

	@Test
	void initializeReentrant() {
		SwingEntityModel deptModel = new SwingEntityModel(Department.TYPE, CONNECTION);
		AtomicInteger initializations = new AtomicInteger();
		EntityPanel deptPanel = new EntityPanel(deptModel) {
			@Override
			protected void initializeUI() {
				initializations.incrementAndGet();
				//as a nested event loop pumped during the initialization might
				initialize();
				super.initializeUI();
			}
		};
		deptPanel.initialize();
		assertEquals(1, initializations.get());
	}

	private static boolean bound(JComponent component, KeyStroke keyStroke, Control control) {
		Object actionKey = component.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(keyStroke);

		return actionKey != null && component.getActionMap().get(actionKey) == control;
	}

	private static void assertRequested(String expected, List<String> requests, Runnable request) throws InterruptedException, InvocationTargetException {
		SwingUtilities.invokeAndWait(request);
		// the edit panel requests the focus later
		SwingUtilities.invokeAndWait(() -> {});
		assertEquals(singletonList(expected), requests);
		requests.clear();
	}

	private static final class FocusField extends JTextField {

		private final String name;
		private final List<String> requests;

		private FocusField(String name, List<String> requests) {
			this.name = name;
			this.requests = requests;
		}

		@Override
		public boolean requestFocusInWindow() {
			return requests.add(name);
		}
	}
}
