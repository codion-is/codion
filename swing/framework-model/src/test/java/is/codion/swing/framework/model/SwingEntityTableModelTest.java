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
package is.codion.swing.framework.model;

import is.codion.common.model.condition.ConditionModel;
import is.codion.common.model.filter.SortOrder;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.utilities.Operator;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.model.test.AbstractEntityTableModelTest;
import is.codion.framework.model.test.TestDomain;
import is.codion.framework.model.test.TestDomain.Department;
import is.codion.framework.model.test.TestDomain.Detail;
import is.codion.framework.model.test.TestDomain.Employee;

import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static java.util.concurrent.TimeUnit.SECONDS;
import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.*;

public final class SwingEntityTableModelTest extends AbstractEntityTableModelTest<
				SwingEntityEditModel, SwingEntityTableModel, SwingEntityEditor> {

	@Override
	protected SwingEntityTableModel createTestTableModel() {
		return SwingEntityTableModel.of(testEntities, connection());
	}

	@Override
	protected SwingEntityTableModel createDepartmentTableModel() {
		SwingEntityTableModel deptModel = createTableModel(Department.TYPE, testModel.connection());
		deptModel.sort().ascending(Department.NAME);

		return deptModel;
	}

	@Override
	protected SwingEntityTableModel createTableModel(EntityType entityType, EntityConnection connection) {
		return createTableModel(createEditModel(entityType, connection));
	}

	@Override
	protected SwingEntityTableModel createTableModel(SwingEntityEditModel editModel) {
		return new SwingEntityTableModel(editModel);
	}

	@Override
	protected SwingEntityEditModel createEditModel(EntityType entityType, EntityConnection connection) {
		return new SwingEntityEditModel(entityType, connection);
	}


	@Test
	void nullConnection() {
		assertThrows(NullPointerException.class, () -> new SwingEntityTableModel(Employee.TYPE, null));
	}

	@Test
	void of() {
		SwingEntityTableModel tableModel = SwingEntityTableModel.of(testEntities, connection());
		assertTrue(tableModel.query().conditions().get().isEmpty());
		tableModel.items().refresh();
		assertEquals(testEntities.size(), tableModel.items().get().size());
		assertTrue(SwingEntityTableModel.of(Detail.TYPE, emptyList(), connection()).items().get().isEmpty());
		assertThrows(IllegalArgumentException.class, () -> SwingEntityTableModel.of(emptyList(), connection()));
	}

	@Test
	void selectedWithoutPrimaryKey() {
		// a primary key column holding null without being nullable(true), as a view's outer join may leave it: the entity
		// equals no other and the editor takes it for a new one, clearing the selection, the model warning of it once
		Entity keyless = connection().entities().entity(Detail.TYPE)
						.with(Detail.STRING, "keyless")
						.build();
		SwingEntityTableModel tableModel = SwingEntityTableModel.of(List.of(keyless), connection());
		tableModel.items().refresh();
		tableModel.selection().index().set(0);
		assertFalse(tableModel.selection().present().is());
		tableModel.selection().index().set(0);
		assertFalse(tableModel.selection().present().is());
	}

	@Test
	void config() {
		SwingEntityTableModel tableModel = new SwingEntityTableModel(createEditModel(Employee.TYPE, connection()), config -> config
						.conditions(conditions -> conditions
										.condition(Employee.JOB, job -> job.operator(Operator.NOT_EQUAL)))
						.filters(filters -> filters
										.exclude(Employee.SALARY)));
		assertEquals(Operator.NOT_EQUAL, tableModel.query().conditions().get(Employee.JOB).operator().get());
		assertThrows(IllegalArgumentException.class, () -> tableModel.filters().get(Employee.SALARY));

		SwingEntityTableModel typeTableModel = new SwingEntityTableModel(Employee.TYPE, connection(), config -> config
						.conditions(conditions -> conditions
										.condition(Employee.JOB, job -> job.operator(Operator.NOT_EQUAL)))
						.filters(filters -> filters
										.exclude(Employee.SALARY)));
		assertEquals(Employee.TYPE, typeTableModel.entityType());
		assertEquals(Operator.NOT_EQUAL, typeTableModel.query().conditions().get(Employee.JOB).operator().get());
		assertThrows(IllegalArgumentException.class, () -> typeTableModel.filters().get(Employee.SALARY));
	}


	@Test
	void getValueAt() {
		testModel.items().refresh();
		assertEquals(1, testModel.getValueAt(0, 0));
		assertEquals(2, testModel.getValueAt(1, 0));
		assertEquals(3, testModel.getValueAt(2, 0));
		assertEquals(4, testModel.getValueAt(3, 0));
		assertEquals(5, testModel.getValueAt(4, 0));
		assertEquals("a", testModel.getValueAt(0, 2));
		assertEquals("b", testModel.getValueAt(1, 2));
		assertEquals("c", testModel.getValueAt(2, 2));
		assertEquals("d", testModel.getValueAt(3, 2));
		assertEquals("e", testModel.getValueAt(4, 2));
	}

	@Test
	void editable() {
		testModel.rowEditor().enabled().set(true);
		assertTrue(testModel.isCellEditable(0, 0));
		assertFalse(testModel.isCellEditable(0, testModel.columns().identifiers().indexOf(Detail.INT_DERIVED)));
		testModel.rowEditor().enabled().set(false);
	}

	@Test
	void setValueAt() {
		SwingEntityTableModel tableModel = createTableModel(Employee.TYPE, connection());
		tableModel.items().refresh();
		assertThrows(IllegalStateException.class, () -> tableModel.setValueAt("newname", 0, 1));
		tableModel.rowEditor().enabled().set(true);
		tableModel.setValueAt("newname", 0, 1);
		Entity entity = tableModel.items().included().get(0);
		assertEquals("newname", entity.get(Employee.NAME));
		assertThrows(RuntimeException.class, () -> tableModel.setValueAt("newname", 0, 0));
	}

	@Test
	void getColumnName() {
		// the attribute caption
		assertEquals("Detail string", testModel.getColumnName(testModel.columns().identifiers().indexOf(Detail.STRING)));
	}

	@Test
	void getColumnClass() {
		assertEquals(Integer.class, testModel.getColumnClass(0));
		assertEquals(Double.class, testModel.getColumnClass(1));
		assertEquals(String.class, testModel.getColumnClass(2));
		assertEquals(LocalDate.class, testModel.getColumnClass(3));
		assertEquals(LocalDateTime.class, testModel.getColumnClass(4));
		assertEquals(Boolean.class, testModel.getColumnClass(5));
		assertEquals(Boolean.class, testModel.getColumnClass(6));
		assertEquals(Entity.class, testModel.getColumnClass(7));
	}






	@Test
	void orderQuery() {
		SwingEntityTableModel tableModel = new SwingEntityTableModel(Employee.TYPE, testModel.connection());
		OrderBy orderBy = tableModel.query().orderBy().getOrThrow();
		//default order by for entity
		assertEquals(2, orderBy.columns().size());
		assertTrue(orderBy.columns().get(0).ascending());
		assertEquals(Employee.DEPARTMENT, orderBy.columns().get(0).column());
		assertTrue(orderBy.columns().get(1).ascending());
		assertEquals(Employee.NAME, orderBy.columns().get(1).column());

		tableModel.sort().ascending(Employee.NAME);

		orderBy = tableModel.query().orderBy().getOrThrow();
		//still default order by for entity
		assertEquals(2, orderBy.columns().size());
		assertTrue(orderBy.columns().get(0).ascending());
		assertEquals(Employee.DEPARTMENT, orderBy.columns().get(0).column());
		assertTrue(orderBy.columns().get(1).ascending());
		assertEquals(Employee.NAME, orderBy.columns().get(1).column());

		tableModel.orderQuery().set(true);
		orderBy = tableModel.query().orderBy().getOrThrow();
		assertEquals(1, orderBy.columns().size());
		assertTrue(orderBy.columns().get(0).ascending());
		assertEquals(Employee.NAME, orderBy.columns().get(0).column());

		tableModel.sort().order(Employee.HIREDATE).set(SortOrder.DESCENDING);
		tableModel.sort().order(Employee.NAME).add(SortOrder.ASCENDING);

		orderBy = tableModel.query().orderBy().getOrThrow();
		assertEquals(2, orderBy.columns().size());
		assertFalse(orderBy.columns().get(0).ascending());
		assertEquals(Employee.HIREDATE, orderBy.columns().get(0).column());
		assertTrue(orderBy.columns().get(1).ascending());
		assertEquals(Employee.NAME, orderBy.columns().get(1).column());

		tableModel.sort().clear();
		orderBy = tableModel.query().orderBy().getOrThrow();
		//back to default order by for entity
		assertEquals(2, orderBy.columns().size());
		assertTrue(orderBy.columns().get(0).ascending());
		assertEquals(Employee.DEPARTMENT, orderBy.columns().get(0).column());
		assertTrue(orderBy.columns().get(1).ascending());
		assertEquals(Employee.NAME, orderBy.columns().get(1).column());
	}


	@Test
	void conditionChangedWhileRefreshing() throws Exception {
		SwingEntityTableModel tableModel = createTableModel(Employee.TYPE, connection());
		EntityConnection connection = tableModel.connection();
		ConditionModel<String> nameCondition = tableModel.query().conditions().get(Employee.NAME);
		List<String> steps = Collections.synchronizedList(new ArrayList<>());
		AtomicReference<CountDownLatch> fetching = new AtomicReference<>(new CountDownLatch(1));
		AtomicReference<CountDownLatch> proceed = new AtomicReference<>(new CountDownLatch(1));
		SwingUtilities.invokeAndWait(() -> {
			assertTrue(tableModel.items().refresher().async().is());
			tableModel.query().source().set(select -> {
				steps.add("prepare, on the event thread: " + SwingUtilities.isEventDispatchThread());
				CountDownLatch started = fetching.get();
				CountDownLatch wait = proceed.get();

				return () -> {
					steps.add("fetch, on the event thread: " + SwingUtilities.isEventDispatchThread());
					started.countDown();
					try {
						wait.await();
					}
					catch (InterruptedException e) {
						throw new RuntimeException(e);
					}

					return connection.select(select);
				};
			});
			nameCondition.set().equalTo("SCOTT");
			tableModel.items().refresh();
		});
		// The user changes the condition while the fetch runs
		fetching.get().await();
		SwingUtilities.invokeAndWait(() -> nameCondition.set().equalTo("JONES"));
		proceed.get().countDown();
		awaitRefresh(tableModel);
		SwingUtilities.invokeAndWait(() -> {
			assertEquals(asList("prepare, on the event thread: true", "fetch, on the event thread: false"), steps);
			assertEquals(1, tableModel.items().get().size());
			assertEquals("SCOTT", tableModel.items().get().iterator().next().get(Employee.NAME));
			// the rows are SCOTT's and the condition says JONES
			assertTrue(tableModel.query().conditions().modified().is());
		});

		// A refresh superseded while its fetch runs: its rows are discarded, and it settles nothing
		CountDownLatch superseded = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		fetching.set(superseded);
		proceed.set(release);
		SwingUtilities.invokeAndWait(() -> tableModel.items().refresh());// JONES
		superseded.await();
		SwingUtilities.invokeAndWait(() -> {
			fetching.set(new CountDownLatch(1));
			proceed.set(new CountDownLatch(0));
			nameCondition.set().equalTo("ADAMS");
			tableModel.items().refresh();
		});
		release.countDown();
		awaitRefresh(tableModel);
		SwingUtilities.invokeAndWait(() -> {
			assertEquals(1, tableModel.items().get().size());
			assertEquals("ADAMS", tableModel.items().get().iterator().next().get(Employee.NAME));
			assertFalse(tableModel.query().conditions().modified().is());
		});
	}

	@Test
	void refreshWhenModifiedWhileRefreshing() throws Exception {
		SwingEntityTableModel tableModel = createTableModel(Employee.TYPE, connection());
		EntityConnection connection = tableModel.connection();
		ConditionModel<String> nameCondition = tableModel.query().conditions().get(Employee.NAME);
		ObservableState modified = tableModel.query().conditions().modified();
		AtomicReference<CountDownLatch> fetching = new AtomicReference<>(new CountDownLatch(0));
		AtomicReference<CountDownLatch> proceed = new AtomicReference<>(new CountDownLatch(0));
		AtomicReference<RuntimeException> prepareException = new AtomicReference<>();
		AtomicReference<RuntimeException> fetchException = new AtomicReference<>();
		// What an application does when something a condition is based on changes: sets it and refreshes if modified
		Consumer<String> select = name -> {
			nameCondition.set().equalTo(name);
			if (modified.is()) {
				tableModel.items().refresh();
			}
		};
		List<Throwable> uncaught = Collections.synchronizedList(new ArrayList<>());
		SwingUtilities.invokeAndWait(() -> {
			// a refresh which fails is rethrown on the event thread by default
			Thread.currentThread().setUncaughtExceptionHandler((thread, exception) -> uncaught.add(exception));
			tableModel.query().source().set(query -> {
				if (prepareException.get() != null) {
					throw prepareException.get();
				}
				CountDownLatch started = fetching.get();
				CountDownLatch wait = proceed.get();
				RuntimeException exception = fetchException.get();

				return () -> {
					started.countDown();
					try {
						wait.await();
					}
					catch (InterruptedException e) {
						throw new RuntimeException(e);
					}
					if (exception != null) {
						throw exception;
					}

					return connection.select(query);
				};
			});
			select.accept("SCOTT");
			// the query under way is SCOTT's
			assertFalse(modified.is());
		});
		try {
			awaitRefresh(tableModel);
			SwingUtilities.invokeAndWait(() -> assertEquals("SCOTT", name(tableModel)));

			// Changed and changed back while the fetch runs: the rows on their way are JONES's, a refresh is called for
			CountDownLatch started = new CountDownLatch(1);
			CountDownLatch release = new CountDownLatch(1);
			fetching.set(started);
			proceed.set(release);
			SwingUtilities.invokeAndWait(() -> {
				select.accept("JONES");
				assertFalse(modified.is());
			});
			started.await();
			fetching.set(new CountDownLatch(0));
			proceed.set(new CountDownLatch(0));
			SwingUtilities.invokeAndWait(() -> {
				nameCondition.set().equalTo("SCOTT");
				assertTrue(modified.is());
				select.accept("SCOTT");
				assertFalse(modified.is());
			});
			release.countDown();
			awaitRefresh(tableModel);
			SwingUtilities.invokeAndWait(() -> {
				assertEquals("SCOTT", name(tableModel));
				assertFalse(modified.is());
			});

			// A fetch which fails: the rows are still SCOTT's and modified says so
			fetchException.set(new IllegalStateException("fetch failed"));
			SwingUtilities.invokeAndWait(() -> {
				select.accept("JONES");
				assertFalse(modified.is());
			});
			awaitRefresh(tableModel);
			fetchException.set(null);
			SwingUtilities.invokeAndWait(() -> {
				assertEquals("SCOTT", name(tableModel));
				assertTrue(modified.is());
				// and trying again is what the application does
				select.accept("JONES");
			});
			awaitRefresh(tableModel);
			SwingUtilities.invokeAndWait(() -> {
				assertEquals("JONES", name(tableModel));
				assertFalse(modified.is());
			});
			assertEquals(1, uncaught.size());
			assertEquals("fetch failed", uncaught.get(0).getMessage());

			// A refresh which can not be prepared while a fetch runs: the query under way carries on
			started = new CountDownLatch(1);
			release = new CountDownLatch(1);
			fetching.set(started);
			proceed.set(release);
			SwingUtilities.invokeAndWait(() -> select.accept("ADAMS"));
			started.await();
			prepareException.set(new IllegalStateException("prepare failed"));
			SwingUtilities.invokeAndWait(() -> {
				assertFalse(modified.is());
				assertThrows(IllegalStateException.class, () -> tableModel.items().refresh());
				// ADAMS is still on the way
				assertFalse(modified.is());
			});
			prepareException.set(null);
			release.countDown();
			awaitRefresh(tableModel);
			SwingUtilities.invokeAndWait(() -> {
				assertEquals("ADAMS", name(tableModel));
				assertFalse(modified.is());
			});
		}
		finally {
			SwingUtilities.invokeAndWait(() -> Thread.currentThread().setUncaughtExceptionHandler(null));
		}
	}

	@Test
	void refreshWhenModifiedWithDelay() throws Exception {
		SwingEntityTableModel tableModel = createTableModel(Employee.TYPE, connection());
		EntityConnection connection = tableModel.connection();
		ConditionModel<String> nameCondition = tableModel.query().conditions().get(Employee.NAME);
		ObservableState modified = tableModel.query().conditions().modified();
		List<String> prepared = Collections.synchronizedList(new ArrayList<>());
		List<String> fetched = Collections.synchronizedList(new ArrayList<>());
		Consumer<String> select = name -> {
			nameCondition.set().equalTo(name);
			if (modified.is()) {
				tableModel.items().refresh();
			}
		};
		SwingUtilities.invokeAndWait(() -> {
			tableModel.items().refresher().delay().set(500);
			tableModel.query().source().set(query -> {
				String name = nameCondition.operands().equal().get();
				prepared.add(name);

				return () -> {
					fetched.add(name);

					return connection.select(query);
				};
			});
			// A refresh waiting out the delay is under way, each one replacing the one waiting
			select.accept("SCOTT");
			assertFalse(modified.is());
			select.accept("JONES");
			assertFalse(modified.is());
			// changed and changed back while the last one waits, no refresh called for
			nameCondition.set().equalTo("ADAMS");
			assertTrue(modified.is());
			select.accept("JONES");
			assertFalse(modified.is());
			assertTrue(tableModel.items().refresher().active().is());
		});
		awaitRefresh(tableModel);
		SwingUtilities.invokeAndWait(() -> {
			assertEquals(asList("SCOTT", "JONES"), prepared);
			// a single fetch, of the refresh asked for last
			assertEquals(singletonList("JONES"), fetched);
			assertEquals("JONES", name(tableModel));
			assertFalse(modified.is());
		});
	}

	private static String name(SwingEntityTableModel tableModel) {
		assertEquals(1, tableModel.items().get().size());

		return tableModel.items().get().iterator().next().get(Employee.NAME);
	}

	@Test
	void editedWhileRefreshing() throws Exception {
		try (EntityConnection connection = LocalEntityConnection.builder()
						.domain(new TestDomain())
						.user(User.parse(System.getProperty("codion.test.user", "scott:tiger")))
						.build()) {
			connection.startTransaction();
			SwingEntityTableModel departments = new SwingEntityTableModel(Department.TYPE, connection);
			SwingEntityEditor editor = departments.editModel().editor();
			editWhileRefreshing(departments, () -> {
				editor.value(Department.ID).set(-42);
				editor.value(Department.NAME).set("Inserted");
				editor.value(Department.LOCATION).set("Here");
				departments.selection().item().set(editor.insert());
			});
			assertEquals("Inserted", departmentName(departments));
			assertEquals("Inserted", editor.value(Department.NAME).get());

			editWhileRefreshing(departments, () -> {
				editor.value(Department.NAME).set("Updated");
				editor.update();
			});
			assertEquals("Updated", departmentName(departments));
			assertEquals("Updated", editor.value(Department.NAME).get());

			// by another client for example, the row then refreshed, see refresh(Collection)
			editWhileRefreshing(departments, () -> departments.replace(List.of(connection.updateSelect(departments.selection().item().getOrThrow().copy().builder()
							.with(Department.NAME, "Replaced")
							.build()))));
			assertEquals("Replaced", departmentName(departments));

			// a foreign key value
			SwingEntityTableModel employees = new SwingEntityTableModel(Employee.TYPE, connection);
			Entity accounting = connection.selectSingle(Department.NAME.equalTo("ACCOUNTING"));
			editWhileRefreshing(employees, () -> {
				editor.entity().set(accounting);
				editor.value(Department.NAME).set("Audit");
				editor.update();
			});
			assertEquals(Set.of("Audit"), employees.items().get().stream()
							.map(employee -> employee.get(Employee.DEPARTMENT_FK))
							.filter(accounting::equals)
							.map(department -> department.get(Department.NAME))
							.collect(toSet()));

			SwingUtilities.invokeAndWait(() -> editor.entity().set(connection.selectSingle(Department.ID.equalTo(-42))));
			editWhileRefreshing(departments, editor::delete);
			assertTrue(departments.items().get().stream().noneMatch(department -> department.get(Department.ID).equals(-42)));
			connection.rollbackTransaction();
		}
	}

	private static String departmentName(SwingEntityTableModel departments) {
		Entity selected = departments.selection().item().getOrThrow();
		assertEquals(-42, selected.get(Department.ID));

		return selected.get(Department.NAME);
	}

	private interface Edit {

		void perform() throws Exception;
	}

	// The edit made once the refresh has fetched the rows, but before it is done
	private static void editWhileRefreshing(SwingEntityTableModel tableModel, Edit edit) throws Exception {
		AtomicInteger fetches = new AtomicInteger();
		AtomicInteger callbacks = new AtomicInteger();
		CountDownLatch fetched = new CountDownLatch(1);
		CountDownLatch edited = new CountDownLatch(1);
		tableModel.query().source().set(select -> () -> {
			List<Entity> rows = tableModel.connection().select(select);
			if (fetches.incrementAndGet() == 1) {
				fetched.countDown();
				try {
					edited.await(10, SECONDS);
				}
				catch (InterruptedException e) {
					throw new RuntimeException(e);
				}
			}

			return rows;
		});
		SwingUtilities.invokeAndWait(() -> tableModel.items().refresh(rows -> callbacks.incrementAndGet()));
		assertTrue(fetched.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> {
			try {
				edit.perform();
			}
			catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
		edited.countDown();
		awaitRefresh(tableModel);
		assertEquals(2, fetches.get());
		assertEquals(1, callbacks.get());
	}

	private static void awaitRefresh(SwingEntityTableModel tableModel) throws Exception {
		boolean[] active = {true};
		for (int i = 0; i < 500 && active[0]; i++) {
			Thread.sleep(10);
			SwingUtilities.invokeAndWait(() -> active[0] = tableModel.items().refresher().active().is());
		}
		assertFalse(active[0], "refresh did not finish");
	}

//	@Test
//	void replacePerformance() {
//		Entities entities = testModel.connection().entities();
//		List<Entity> items = IntStream.range(0, 100_000)
//						.mapToObj(i -> entities.entity(Department.TYPE)
//										.with(Department.ID, i)
//										.with(Department.NAME, "dept" + i)
//										.build())
//						.toList();
//		SwingEntityTableModel tableModel = new SwingEntityTableModel(Department.TYPE, testModel.connection()) {
//			@Override
//			protected Collection<Entity> refreshItems() {
//				return items;
//			}
//		};
//		tableModel.refresh();
//		Random random = new Random();
//		List<Entity> listItems = new ArrayList<>(tableModel.includedItems());
//		while (true) {
//			List<Entity> toReplace = IntStream.range(0, 1000)
//							.mapToObj(i -> listItems.remove(random.nextInt(100_000 - i)))
//							.toList();
//			long millis = System.currentTimeMillis();
//			tableModel.replace(toReplace);
//			System.out.println(System.currentTimeMillis() - millis);
//			tableModel.refresh();
//			listItems.clear();
//			listItems.addAll(tableModel.visibleItems());
//		}
//	}
}
