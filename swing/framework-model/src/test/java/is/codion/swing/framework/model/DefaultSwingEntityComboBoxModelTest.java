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
package is.codion.swing.framework.model;

import is.codion.common.model.worker.ProgressWorker.Task;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.model.test.TestDomain;
import is.codion.framework.model.test.TestDomain.Department;
import is.codion.framework.model.test.TestDomain.Employee;
import is.codion.swing.framework.model.component.SwingEntityComboBoxModel;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static java.util.concurrent.TimeUnit.SECONDS;
import static java.util.stream.Collectors.toList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the Swing {@code ComboBoxModel} coat of {@link SwingEntityComboBoxModel} — the entity logic is tested in
 * {@code is.codion.framework.model.DefaultEntityComboBoxModelTest}.
 */
public final class DefaultSwingEntityComboBoxModelTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final EntityConnection CONNECTION = LocalEntityConnection.builder()
					.domain(new TestDomain())
					.user(UNIT_TEST_USER)
					.build();

	@Test
	void comboBoxModelCoat() {
		SwingEntityComboBoxModel model = SwingEntityComboBoxModel.builder()
						.entityType(Employee.TYPE)
						.connection(CONNECTION)
						.nullable(true)
						.build();
		model.items().refresh();
		// getSize/getElementAt expose the null item + the entities, the ListModel surface a JComboBox needs
		assertEquals(model.items().included().size() + 1, model.getSize());// + null item
		assertEquals("-", model.getElementAt(0).toString());// null item first
		Entity first = model.items().included().get().get(0);
		assertEquals(first, model.getElementAt(1));
		// the Object-based ComboBoxModel setter delegates to the wrapped model
		model.setSelectedItem(first);
		assertEquals(first, model.selection().item().get());
		assertEquals(first, model.selectedItem());
		model.setSelectedItem(null);
		assertNull(model.selection().item().get());
		assertEquals("-", model.selectedItem().toString());// the null item representation
	}

	@Test
	void editedWhileRefreshing() throws Exception {
		// what is inserted and updated is added and replaced as is without a condition, otherwise selected first
		editedWhileRefreshing(null);
		editedWhileRefreshing(() -> Department.NAME.notEqualTo("None"));
	}

	private static void editedWhileRefreshing(@Nullable Supplier<Condition> condition) throws Exception {
		CONNECTION.startTransaction();
		try {
			AtomicReference<@Nullable CountDownLatch> fetched = new AtomicReference<>();
			AtomicReference<@Nullable CountDownLatch> edited = new AtomicReference<>();
			SwingEntityComboBoxModel model = SwingEntityComboBoxModel.builder()
							.entityType(Department.TYPE)
							.connection(holding(fetched, edited))
							.condition(condition)
							.build();
			SwingEntityEditor editor = new SwingEntityEditor(Department.TYPE, CONNECTION);
			List<Task> edits = asList(
							() -> {
								editor.value(Department.ID).set(-42);
								editor.value(Department.NAME).set("Inserted");
								editor.value(Department.LOCATION).set("Here");
								editor.insert();
							},
							() -> {
								editor.value(Department.NAME).set("Updated");
								editor.update();
							},
							editor::delete);
			List<List<String>> names = new ArrayList<>();
			for (Task edit : edits) {
				CountDownLatch rowsFetched = new CountDownLatch(1);
				CountDownLatch editMade = new CountDownLatch(1);
				edited.set(editMade);
				fetched.set(rowsFetched);
				SwingUtilities.invokeAndWait(() -> model.items().refresh());
				assertTrue(rowsFetched.await(10, SECONDS));
				SwingUtilities.invokeAndWait(() -> {
					try {
						edit.execute();
					}
					catch (Exception e) {
						throw new RuntimeException(e);
					}
				});
				editMade.countDown();
				boolean[] active = {true};
				for (int i = 0; i < 500 && active[0]; i++) {
					Thread.sleep(10);
					SwingUtilities.invokeAndWait(() -> active[0] = model.items().refresher().active().is());
				}
				assertFalse(active[0]);
				SwingUtilities.invokeAndWait(() -> names.add(model.items().get().stream()
								.filter(department -> department.get(Department.ID).equals(-42))
								.map(department -> department.get(Department.NAME))
								.collect(toList())));
			}
			assertEquals(asList(singletonList("Inserted"), singletonList("Updated"), emptyList()), names);
		}
		finally {
			CONNECTION.rollbackTransaction();
		}
	}

	// A connection holding the first select once it has fetched the rows, until the edit has been made
	private static EntityConnection holding(AtomicReference<@Nullable CountDownLatch> fetched, AtomicReference<@Nullable CountDownLatch> edited) {
		return (EntityConnection) Proxy.newProxyInstance(EntityConnection.class.getClassLoader(), new Class<?>[] {EntityConnection.class},
						(proxy, method, arguments) -> {
							Object result = method.invoke(CONNECTION, arguments);
							CountDownLatch rowsFetched = method.getName().equals("select") ? fetched.getAndSet(null) : null;
							if (rowsFetched != null) {
								rowsFetched.countDown();
								edited.get().await(10, SECONDS);
							}

							return result;
						});
	}
}
