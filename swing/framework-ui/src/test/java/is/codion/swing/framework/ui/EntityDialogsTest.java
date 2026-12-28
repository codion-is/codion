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
package is.codion.swing.framework.ui;

import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.swing.framework.model.SwingEntityEditor;
import is.codion.swing.framework.model.component.SwingEntityComboBoxModel;
import is.codion.swing.framework.ui.TestDomain.Department;
import is.codion.swing.framework.ui.TestDomain.Employee;

import org.junit.jupiter.api.Test;

import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

public final class EntityDialogsTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final EntityConnection CONNECTION = LocalEntityConnection.builder()
					.domain(new TestDomain())
					.user(UNIT_TEST_USER)
					.build();

	@Test
	void editIncompleteEntity() {
		Entity blake = CONNECTION.selectSingle(Employee.NAME.equalTo("BLAKE"));

		// a combo box model selecting the name only
		SwingEntityComboBoxModel comboBoxModel = SwingEntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.attributes(singletonList(Employee.NAME))
						.build();
		comboBoxModel.items().refresh();
		Entity item = comboBoxModel.items().get().stream()
						.filter(blake::equals)
						.findFirst()
						.orElseThrow();
		assertFalse(item.contains(Employee.SALARY));
		SwingEntityEditor editor = new SwingEntityEditor(Employee.TYPE, CONNECTION);
		EntityDialogs.edit(item, editor);
		assertEquals(blake.get(Employee.SALARY), editor.value(Employee.SALARY).get());
		assertFalse(editor.entity().modified().is());
		editor.value(Employee.SALARY).set(1234d);
		assertTrue(editor.entity().modified().is());

		// the manager of an employee, his department not loaded along with him
		Entity manager = CONNECTION.selectSingle(Employee.NAME.equalTo("ALLEN")).get(Employee.MGR_FK);
		assertEquals(blake, manager);
		assertFalse(manager.contains(Employee.DEPARTMENT_FK));
		editor = new SwingEntityEditor(Employee.TYPE, CONNECTION);
		EntityDialogs.edit(manager, editor);
		assertEquals(blake.get(Employee.DEPARTMENT_FK), editor.value(Employee.DEPARTMENT_FK).get());
	}

	@Test
	void editCompleteEntity() {
		// nothing missing, so nothing selected, the entity edited being the one given
		Entity blake = CONNECTION.selectSingle(Employee.NAME.equalTo("BLAKE")).copy().mutable();
		blake.set(Employee.SALARY, 1500d);
		blake.save();
		SwingEntityEditor editor = new SwingEntityEditor(Employee.TYPE, CONNECTION);
		EntityDialogs.edit(blake, editor);
		assertEquals(1500d, editor.value(Employee.SALARY).get());

		// nor for one which does not exist
		editor = new SwingEntityEditor(Department.TYPE, CONNECTION);
		EntityDialogs.edit(CONNECTION.entities().entity(Department.TYPE)
						.with(Department.NAME, "New")
						.build(), editor);
		assertEquals("New", editor.value(Department.NAME).get());
	}
}
