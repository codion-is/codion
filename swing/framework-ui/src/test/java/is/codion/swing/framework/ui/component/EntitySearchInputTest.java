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
import is.codion.framework.model.EntitySearchModel;
import is.codion.swing.common.ui.component.value.ComponentValue;
import is.codion.swing.common.ui.control.CommandControl;
import is.codion.swing.common.ui.control.Control;
import is.codion.swing.common.ui.key.KeyEvents;
import is.codion.swing.framework.ui.TestDomain;
import is.codion.swing.framework.ui.TestDomain.Department;

import org.junit.jupiter.api.Test;

import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusListener;

import static java.awt.event.KeyEvent.VK_F5;
import static java.util.Arrays.asList;
import static javax.swing.JComponent.WHEN_FOCUSED;
import static org.junit.jupiter.api.Assertions.*;

public final class EntitySearchInputTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final EntityConnection CONNECTION = LocalEntityConnection.builder()
					.domain(new TestDomain())
					.user(UNIT_TEST_USER)
					.build();

	@Test
	void baseline() {
		EntitySearchModel model = EntitySearchModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.build();
		EntitySearchInput panel = EntitySearchInput.builder()
						.model(model)
						.build();
		Dimension size = panel.getPreferredSize();
		assertEquals(panel.searchField().getBaseline(size.width, size.height), panel.getBaseline(size.width, size.height));
		assertTrue(panel.getBaseline(size.width, size.height) >= 0);
		assertEquals(panel.searchField().getBaselineResizeBehavior(), panel.getBaselineResizeBehavior());
	}

	@Test
	void test() {
		EntitySearchModel model = EntitySearchModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.build();
		ComponentValue<EntitySearchInput, Entity> value = EntitySearchInput.builder()
						.model(model)
						.buildValue();
		Entity sales = CONNECTION.selectSingle(
						Department.NAME.equalTo("SALES"));
		model.selection().entity().set(sales);
		assertEquals(sales, value.get());
		value.clear();
		Entity entity = model.selection().entity().get();
		assertNull(entity);
		value.set(sales);
		assertEquals(sales, model.selection().entity().get());
	}

	@Test
	void namePropagatesToSearchField() {
		EntitySearchModel model = EntitySearchModel.builder()
						.entityType(Department.TYPE)
						.connection(CONNECTION)
						.build();
		EntitySearchInput panel = EntitySearchInput.builder()
						.model(model)
						.name("test.name")
						.build();
		//the panel never receives focus, so the name must reach the focusable inner search field,
		//the way a tool driving the UI identifies a plain search field
		assertEquals("test.name", panel.searchField().getName());
	}

	@Test
	void keyEventsAndListenersLandOnTheSearchField() {
		FocusListener focusListener = new FocusAdapter() {};
		EntitySearchInput panel = EntitySearchInput.builder()
						.model(EntitySearchModel.builder()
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
		assertNotNull(panel.searchField().getInputMap(WHEN_FOCUSED).get(f5));
		assertFalse(asList(panel.getFocusListeners()).contains(focusListener));
		assertTrue(asList(panel.searchField().getFocusListeners()).contains(focusListener));
	}

	@Test
	void enabledAndToolTipReachTheSearchField() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			State enabled = State.state();
			EntitySearchInput panel = EntitySearchInput.builder()
							.model(EntitySearchModel.builder()
											.entityType(Department.TYPE)
											.connection(CONNECTION)
											.build())
							.editPanel(() -> null)
							.includeSearchButton(true)
							.includeAddButton(true)
							.enabled(enabled)
							.toolTipText("tip")
							.build();
			EntitySearchField searchField = panel.searchField();
			Control searchControl = searchField.searchControl();
			CommandControl addControl = searchField.addControl().orElseThrow(IllegalStateException::new);
			// search text pending
			searchField.setText("sales");
			assertFalse(searchField.isEnabled());
			assertFalse(searchControl.isEnabled());
			assertFalse(addControl.isEnabled());
			enabled.set(true);
			assertTrue(searchField.isEnabled());
			assertTrue(searchControl.isEnabled());
			assertTrue(addControl.isEnabled());
			assertEquals("tip", searchField.getToolTipText());
		});
	}

	@Test
	void noEditPanel() {
		EntitySearchInput panel = EntitySearchInput.builder()
						.model(EntitySearchModel.builder()
										.entityType(Department.TYPE)
										.connection(CONNECTION)
										.build())
						.includeAddButton(true)
						.includeEditButton(true)
						.build();
		assertFalse(panel.searchField().addControl().isPresent());
		assertFalse(panel.searchField().editControl().isPresent());
		// no buttons, the search field alone
		assertEquals(1, panel.getComponentCount());
		assertSame(panel.searchField(), panel.getComponent(0));
	}
}
