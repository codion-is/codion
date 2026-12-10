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
package is.codion.swing.common.model.component.table;

import is.codion.common.model.component.table.FilterTableModel.TableColumns;
import is.codion.common.model.filter.FilterModel.Items;
import is.codion.swing.common.model.component.list.FilterListSelection;
import is.codion.swing.common.model.component.table.SwingFilterTableModel.RowEditor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JTable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static java.util.Arrays.asList;
import static java.util.Collections.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * User: Björn Darri
 * Date: 25.7.2010
 * Time: 13:54:59
 */
public final class DefaultSwingFilterTableModelTest {

	private static final TestRow A = new TestRow("a");
	private static final TestRow B = new TestRow("b");
	private static final TestRow C = new TestRow("c");
	private static final TestRow D = new TestRow("d");
	private static final TestRow E = new TestRow("e");
	private static final TestRow F = new TestRow("f");
	private static final TestRow G = new TestRow("g");
	private static final List<TestRow> ITEMS = unmodifiableList(asList(A, B, C, D, E));

	private SwingFilterTableModel<TestRow, Integer> tableModel;

	private static final class TestRow {
		private final String value;

		private TestRow(String value) {
			this.value = value;
		}

		@Override
		public boolean equals(Object object) {
			if (object == null || getClass() != object.getClass()) {
				return false;
			}
			TestRow testRow = (TestRow) object;
			return Objects.equals(value, testRow.value);
		}

		@Override
		public int hashCode() {
			return Objects.hashCode(value);
		}

		@Override
		public String toString() {
			return value;
		}
	}

	private static final class TestColumns implements TableColumns<TestRow, Integer> {
		@Override
		public List<Integer> identifiers() {
			return singletonList(0);
		}

		@Override
		public Class<?> type(Integer identifier) {
			return String.class;
		}

		@Override
		public Object value(TestRow row, Integer identifier) {
			return row.value;
		}
	}

	@Test
	void selectionPreservedAcrossIndexedMutationsWithoutJTable() {
		// Without a JTable nothing shifts the selected indexes on insertion, the items model must
		tableModel.items().refresh();
		tableModel.selection().index().set(1);// B
		assertEquals(B, tableModel.selection().item().get());

		tableModel.items().included().add(0, new TestRow("0"));
		assertEquals(B, tableModel.selection().item().get());
		assertEquals(2, tableModel.selection().index().get());

		tableModel.items().included().remove(0);
		assertEquals(B, tableModel.selection().item().get());
		assertEquals(1, tableModel.selection().index().get());
	}

	@Test
	void selectionPreservedAcrossIndexedMutationsWithJTable() {
		// A JTable shifts the selected indexes of the selection model it shares with this table model,
		// and DefaultSwingFilterTableModel unregisters its own remove-selection listener while one is
		// attached. Preserving the selection by item must be idempotent with respect to both, this
		// pins that: it would break if the items model shifted the indexes itself instead.
		tableModel.items().refresh();
		JTable table = new JTable(tableModel);
		table.setSelectionModel(tableModel.selection());

		tableModel.selection().index().set(1);// B
		assertEquals(B, tableModel.selection().item().get());

		TestRow inserted = new TestRow("0");
		tableModel.items().included().add(0, inserted);
		assertEquals(B, tableModel.selection().item().get());
		assertEquals(2, tableModel.selection().index().get());

		tableModel.items().included().remove(0);
		assertEquals(B, tableModel.selection().item().get());
		assertEquals(1, tableModel.selection().index().get());

		tableModel.items().remove(A);
		assertEquals(B, tableModel.selection().item().get());
		assertEquals(0, tableModel.selection().index().get());

		tableModel.items().remove(B);
		assertFalse(tableModel.selection().present().is());
	}

	@Test
	void filterKeepsSelectionWithJTable() {
		// A JTable answers a change of all rows by clearing the selection, ending the group the items model restores it in,
		// so a filter must report the rows removed, added and updated instead, which the JTable re-indexes within the group
		tableModel.items().refresh();
		JTable table = new JTable(tableModel);
		table.setSelectionModel(tableModel.selection());
		tableModel.selection().item().set(C);
		AtomicInteger item = new AtomicInteger();
		AtomicInteger index = new AtomicInteger();
		AtomicInteger changing = new AtomicInteger();
		tableModel.selection().item().addListener(item::incrementAndGet);
		tableModel.selection().index().addListener(index::incrementAndGet);
		tableModel.selection().changing().addListener(changing::incrementAndGet);

		// fewer rows, C moving
		tableModel.items().included().predicate().set(row -> row != A && row != D);
		assertEquals(asList(B, C, E), tableModel.items().included().get());
		assertEquals(C, tableModel.selection().item().get());
		assertEquals(1, tableModel.selection().index().get());
		assertEquals(3, table.getRowCount());
		// more rows, C moving back
		tableModel.items().included().predicate().clear();
		assertEquals(ITEMS, tableModel.items().included().get());
		assertEquals(C, tableModel.selection().item().get());
		assertEquals(5, table.getRowCount());
		// as many rows, C kept
		tableModel.items().included().predicate().set(row -> row != A);
		tableModel.items().included().predicate().set(row -> row != B);
		assertEquals(C, tableModel.selection().item().get());

		assertEquals(0, item.get());
		assertEquals(3, index.get());
		assertEquals(0, changing.get());
	}

	private static SwingFilterTableModel<TestRow, Integer> createTestModel() {
		return SwingFilterTableModel.builder()
						.columns(new TestColumns())
						.items(() -> ITEMS)
						.build();
	}

	@BeforeEach
	void setUp() {
		tableModel = createTestModel();
	}

	@Test
	void selectionVisibleToItemsListeners() {
		JTable table = new JTable(tableModel);
		table.setSelectionModel(tableModel.selection());
		tableModel.items().refresh();
		tableModel.selection().item().set(B);

		// A refresh empties the selection before restoring it by item. The notification must be delivered
		// once the selection is back, since a listener reading the selection while responding to one would
		// otherwise see a state the model is never in at rest. See EntityTablePanel's status message.
		List<Integer> counts = new ArrayList<>();
		tableModel.items().included().addListener(() -> counts.add(tableModel.selection().count()));

		tableModel.items().refresh();

		assertEquals(B, tableModel.selection().item().get());
		assertFalse(counts.isEmpty());
		counts.forEach(count -> assertEquals(1, count));
	}

	@Test
	void adjustingNotifiesOnEveryChange() {
		// adjusting() is the raw stream, notified whether or not the change is grouped, where the index and item
		// values notify once a group has ended. A keyboard driven selection change goes through changeSelection()
		// with no grouping at all, a mouse drag is grouped by BasicTableUI via setValueIsAdjusting().
		JTable table = new JTable(tableModel);
		table.setSelectionModel(tableModel.selection());
		tableModel.items().refresh();
		AtomicInteger adjusting = new AtomicInteger();
		AtomicInteger indexes = new AtomicInteger();
		tableModel.selection().adjusting().addListener(adjusting::incrementAndGet);
		tableModel.selection().indexes().addListener(indexes::incrementAndGet);

		// keyboard, as BasicTableUI does for an arrow key: no group
		table.changeSelection(1, 0, false, false);
		assertEquals(1, adjusting.get());
		assertEquals(1, indexes.get());

		// mouse drag, as BasicTableUI does: press starts a group, each drag step extends, release ends it
		adjusting.set(0);
		indexes.set(0);
		tableModel.selection().grouping().set(true);
		table.changeSelection(0, 0, false, false);
		table.changeSelection(2, 0, false, true);
		table.changeSelection(3, 0, false, true);
		assertEquals(3, adjusting.get());
		assertEquals(0, indexes.get());
		tableModel.selection().grouping().set(false);
		assertEquals(3, adjusting.get());
		assertEquals(1, indexes.get());
		assertEquals(asList(0, 1, 2, 3), tableModel.selection().indexes().get());
	}

	@Test
	void nonUniqueColumnIdentifiers() {
		assertThrows(IllegalArgumentException.class, () -> SwingFilterTableModel.builder()
						.columns(new TableColumns<Object, Object>() {
							@Override
							public List<Object> identifiers() {
								return List.of(0, 1, 0);
							}

							@Override
							public Class<?> type(Object o) {
								return Object.class;
							}

							@Override
							public Object value(Object row, Object o) {
								return null;
							}
						}));
	}

	@Test
	void getColumnCount() {
		assertEquals(1, tableModel.getColumnCount());
	}

	@Test
	void filterItems() {
		tableModel.items().refresh();
		tableModel.items().included().predicate().set(item -> !item.equals(B) && !item.equals(F));
		assertFalse(tableModel.items().included().contains(B));
		assertTrue(tableModel.items().contains(B));
		assertFalse(tableModel.items().included().add(0, Collections.singletonList(F)));
		assertFalse(tableModel.items().included().contains(F));
		assertTrue(tableModel.items().contains(F));
		tableModel.items().included().predicate().clear();
		assertTrue(tableModel.items().included().contains(B));
		assertTrue(tableModel.items().included().contains(F));
	}

	@Test
	void conditionModel() {
		tableModel.items().refresh();
		assertEquals(5, tableModel.items().included().size());
		tableModel.filters().get(0).operands().equal().set("a");
		assertEquals(1, tableModel.items().included().size());
		tableModel.filters().get(0).operands().equal().set("b");
		assertEquals(1, tableModel.items().included().size());
		tableModel.filters().get(0).clear();
	}

	@Test
	void addItemsAt() {
		tableModel.items().refresh();
		assertTrue(tableModel.items().included().add(2, asList(F, G)));
		assertEquals(2, tableModel.items().included().indexOf(F));
		assertEquals(3, tableModel.items().included().indexOf(G));
		assertEquals(4, tableModel.items().included().indexOf(C));
	}

	@Test
	void nullColumns() {
		assertThrows(NullPointerException.class, () -> SwingFilterTableModel.<String, Integer>builder().columns(null));
	}

	@Test
	void noColumns() {
		assertThrows(IllegalArgumentException.class, () ->
						SwingFilterTableModel.builder().columns(new TableColumns<String, Integer>() {
							@Override
							public List<Integer> identifiers() {
								return emptyList();
							}

							@Override
							public Class<?> type(Integer integer) {
								return null;
							}

							@Override
							public Object value(String row, Integer integer) {
								return null;
							}
						}));
	}

	@Test
	void refreshEvents() {
		AtomicInteger done = new AtomicInteger();
		Runnable onResult = done::incrementAndGet;
		tableModel.items().refresher().result().addListener(onResult);
		tableModel.items().refresh();
		assertFalse(tableModel.items().included().get().isEmpty());
		assertEquals(1, done.get());

		done.set(0);
		tableModel.items().refresh();
		assertEquals(1, done.get());

		tableModel.items().refresher().result().removeListener(onResult);
	}

	@Test
	void refreshWithClearStrategyPreservesSelectionWhenItemsRemain() {
		AtomicInteger selectionPresentEvents = new AtomicInteger();
		AtomicInteger selectionChangeEvents = new AtomicInteger();

		List<TestRow> items = new ArrayList<>(ITEMS);
		SwingFilterTableModel<TestRow, Integer> testModel =
						SwingFilterTableModel.builder()
										.columns(new TestColumns())
										.items(() -> items)
										.build();

		testModel.selection().present()
						.when(false)
						.addListener(selectionPresentEvents::incrementAndGet);

		testModel.selection().indexes().addListener(selectionChangeEvents::incrementAndGet);

		testModel.items().refresh();
		testModel.selection().items().set(asList(B, D));

		assertEquals(1, selectionChangeEvents.get());
		assertEquals(0, selectionPresentEvents.get());
		assertEquals(asList(B, D), testModel.selection().items().get());

		// Test 1: Refresh with same data - should preserve selection without present event
		testModel.items().refresh();

		assertEquals(asList(B, D), testModel.selection().items().get());
		assertEquals(0, selectionPresentEvents.get()); // No selection present event!
		// Note: We may get an extra selection event due to the surgical update process,
		// but the important thing is that selection is preserved without present events
		assertTrue(selectionChangeEvents.get() <= 2);

		// Test 2: Refresh with partial data - only D remains, selection should update but not go empty
		items.clear();
		items.addAll(asList(A, D, E)); // B is removed, D remains
		testModel.items().refresh();

		assertEquals(asList(D), testModel.selection().items().get());
		assertEquals(0, selectionPresentEvents.get()); // Still no present event!
		assertTrue(selectionChangeEvents.get() >= 2); // Selection changed from [B,D] to [D]

		// Test 3: Refresh removing all selected items - should trigger empty selection
		int changeEventsBefore = selectionChangeEvents.get();
		items.clear();
		items.addAll(asList(A, B, C)); // D is removed
		testModel.items().refresh();

		assertFalse(testModel.selection().present().is());
		assertEquals(1, selectionPresentEvents.get()); // Now we get present event
		assertTrue(selectionChangeEvents.get() > changeEventsBefore); // Selection cleared

		// Test 4: Select multiple items and refresh with reordered data
		testModel.selection().items().set(asList(A, C));
		assertEquals(1, selectionPresentEvents.get()); // Still just one

		items.clear();
		items.addAll(asList(C, B, A)); // Same items, different order
		testModel.items().refresh();

		// Selection should be preserved even with different order
		assertEquals(2, testModel.selection().items().get().size());
		assertTrue(testModel.selection().items().get().contains(A));
		assertTrue(testModel.selection().items().get().contains(C));
		assertEquals(1, selectionPresentEvents.get()); // No new present event

		// Test 5: With sorting enabled
		testModel.sort().ascending(0);
		testModel.selection().items().set(asList(A, B));

		items.clear();
		items.addAll(asList(E, D, C, B, A)); // Reverse order
		testModel.items().refresh();

		// After sort, A and B should still be selected
		assertEquals(asList(A, B), testModel.selection().items().get());
		assertEquals(1, selectionPresentEvents.get()); // Still no new present event
	}

	@Test
	void addItems() {
		tableModel.sort().ascending(0);
		Items<TestRow> items = tableModel.items();
		items.add(asList(A, B));
		// sorts
		assertTrue(items.included().add(0, C));
		assertEquals(2, items.included().indexOf(C));

		items.remove(C);
		// sorts
		items.add(C);
		assertEquals(2, items.included().indexOf(C));
		items.included().predicate().set(item -> !item.equals(C));
		// not included when removed
		items.remove(C);

		items.add(C);
		items.included().predicate().clear();
		assertEquals(2, items.included().indexOf(C));

		// sorts
		assertTrue(items.included().add(0, asList(D, E)));
		assertEquals(3, items.included().indexOf(D));
		assertEquals(4, items.included().indexOf(E));

		items.included().predicate().set(item -> !item.equals(E));
		assertEquals(3, items.included().indexOf(D));
		assertEquals(-1, items.included().indexOf(E));

		// not visible when removed
		items.remove(E);

		items.included().predicate().clear();
		assertEquals(asList(A, B, C, D), items.included().get());

		items.set(asList(B, A, D, C));
		assertEquals(asList(A, B, C, D), items.included().get());
	}

	@Test
	void removeItems() {
		AtomicInteger events = new AtomicInteger();
		Runnable listener = events::incrementAndGet;
		tableModel.items().included().addListener(listener);
		tableModel.items().refresh();
		assertEquals(1, events.get());
		//one event, the filter's operand and the enabling it causes a single change, filtering once
		tableModel.filters().get(0).operands().equal().set("a");
		tableModel.items().remove(B);
		assertEquals(2, events.get());
		assertFalse(tableModel.items().included().contains(B));
		assertTrue(tableModel.items().contains(A));
		tableModel.items().remove(A);
		assertEquals(3, events.get());
		assertFalse(tableModel.items().contains(A));
		tableModel.items().remove(asList(D, E));
		assertEquals(3, events.get());//no change event when removing excluded items
		assertFalse(tableModel.items().included().contains(D));
		assertFalse(tableModel.items().included().contains(E));
		assertFalse(tableModel.items().excluded().contains(D));
		assertFalse(tableModel.items().excluded().contains(E));
		tableModel.filters().get(0).operands().equal().set(null);
		tableModel.items().refresh();//one event, the refresh groups its notifications
		assertEquals(5, events.get());
		tableModel.items().included().remove(0, 2);
		assertEquals(6, events.get());//just a single event when removing multiple items
		tableModel.items().included().remove(0);
		assertEquals(7, events.get());
		tableModel.items().refresh();
		assertEquals(8, events.get());
		tableModel.items().remove(asList(B, D, E, G));//does not contain G
		assertEquals(9, events.get());//just a single event when removing multiple items
		tableModel.items().included().removeListener(listener);
	}

	@Test
	void setItemAt() {
		// the row at the index replaced, as a row editor replaces an immutable row, a selected row staying selected
		// as its replacement, the selection notified with it, and sorted
		tableModel.items().refresh();
		JTable table = new JTable(tableModel);
		table.setSelectionModel(tableModel.selection());
		AtomicInteger included = new AtomicInteger();
		tableModel.items().included().addListener(included::incrementAndGet);
		List<TestRow> selected = new ArrayList<>();
		tableModel.selection().item().addConsumer(selected::add);
		tableModel.selection().item().set(B);
		selected.clear();

		TestRow h = new TestRow("h");
		assertTrue(tableModel.items().included().set(1, h));
		assertEquals(1, included.get());
		assertSame(h, tableModel.selection().item().get());
		assertEquals(singletonList(h), selected);

		// a row equal to another, the one at the index replaced, the selection staying with it
		TestRow newB = new TestRow("b");
		tableModel.items().included().set(3, B);
		tableModel.items().included().set(1, newB);
		assertEquals(asList(A, newB, C, B, E), tableModel.items().included().get());
		assertSame(newB, tableModel.items().included().get(1));
		assertSame(newB, tableModel.selection().item().get());
		assertEquals(1, tableModel.selection().index().get());
		assertEquals(asList(h, newB), selected);

		// sorted, the selection following
		tableModel.sort().ascending(0);
		TestRow z = new TestRow("z");
		tableModel.items().included().set(tableModel.items().included().indexOf(newB), z);
		assertEquals(asList(A, B, C, E, z), tableModel.items().included().get());
		assertSame(z, tableModel.selection().item().get());
		assertEquals(4, tableModel.selection().index().get());

		// a replacement not included excluded, dropped from the selection
		tableModel.items().included().predicate().set(row -> !row.value.equals("x"));
		assertFalse(tableModel.items().included().set(4, new TestRow("x")));
		assertEquals(asList(A, B, C, E), tableModel.items().included().get());
		assertEquals(singletonList(new TestRow("x")), new ArrayList<>(tableModel.items().excluded().get()));
		assertFalse(tableModel.selection().present().is());

		assertThrows(IndexOutOfBoundsException.class, () -> tableModel.items().included().set(4, A));
	}

	@Test
	void removeItemsRange() {
		AtomicInteger events = new AtomicInteger();
		Runnable listener = events::incrementAndGet;
		tableModel.items().included().addListener(listener);
		tableModel.items().refresh();
		assertEquals(1, events.get());
		List<TestRow> removed = tableModel.items().included().remove(1, 3);
		assertEquals(2, events.get());
		assertTrue(tableModel.items().contains(A));
		assertFalse(tableModel.items().contains(B));
		assertTrue(removed.contains(B));
		assertFalse(tableModel.items().contains(C));
		assertTrue(removed.contains(C));
		assertTrue(tableModel.items().contains(D));
		assertTrue(tableModel.items().contains(E));

		events.set(0);
		tableModel.items().refresh();
		assertEquals(1, events.get());//one event, the refresh groups its notifications

		tableModel.items().included().removeListener(listener);
	}

	@Test
	void clear() {
		tableModel.items().refresh();
		assertTrue(tableModel.items().included().size() > 0);
		tableModel.items().clear();
		assertEquals(0, tableModel.items().included().size());
	}

	@Test
	void selectionBoundsValidation() {
		// Single index bounds checking
		assertThrows(IndexOutOfBoundsException.class, () -> tableModel.selection().index().set(-1));
		assertThrows(IndexOutOfBoundsException.class, () -> tableModel.selection().index().set(10));
		assertThrows(IndexOutOfBoundsException.class, () -> tableModel.selection().indexes().add(-1));
		assertThrows(IndexOutOfBoundsException.class, () -> tableModel.selection().indexes().add(10));

		// Multiple indexes bounds checking
		List<Integer> negativeIndexes = Arrays.asList(1, -1);
		List<Integer> outOfBoundsIndexes = Arrays.asList(1, 10);

		assertThrows(IndexOutOfBoundsException.class, () -> tableModel.selection().indexes().add(negativeIndexes));
		assertThrows(IndexOutOfBoundsException.class, () -> tableModel.selection().indexes().add(outOfBoundsIndexes));
		assertThrows(IndexOutOfBoundsException.class, () -> tableModel.selection().indexes().set(negativeIndexes));
		assertThrows(IndexOutOfBoundsException.class, () -> tableModel.selection().indexes().set(outOfBoundsIndexes));
	}

	@Test
	void selection() {
		AtomicInteger events = new AtomicInteger();
		Runnable listener = events::incrementAndGet;
		Consumer consumer = data -> listener.run();
		FilterListSelection<TestRow> selection = tableModel.selection();
		selection.index().addConsumer(consumer);
		selection.indexes().addListener(listener);
		selection.item().addConsumer(consumer);
		selection.items().addConsumer(consumer);

		assertFalse(selection.single().is());
		assertFalse(selection.present().is());
		assertFalse(selection.multiple().is());

		tableModel.items().refresh();
		selection.index().set(2);
		assertEquals(4, events.get());
		assertTrue(selection.single().is());
		assertTrue(selection.present().is());
		assertFalse(selection.multiple().is());
		assertEquals(2, selection.index().get());
		selection.indexes().increment();
		assertEquals(8, events.get());
		assertEquals(3, selection.index().get());
		selection.indexes().decrement();
		selection.indexes().decrement();
		assertEquals(1, selection.index().get());

		selection.indexes().increment();
		selection.indexes().increment();

		assertEquals(3, selection.index().get());

		selection.index().set(0);
		selection.indexes().decrement();
		assertEquals(tableModel.items().included().size() - 1, selection.index().get());

		selection.index().set(tableModel.items().included().size() - 1);
		selection.indexes().increment();
		assertEquals(0, selection.index().get());

		selection.clearSelection();
		selection.indexes().decrement();
		assertEquals(tableModel.items().included().size() - 1, selection.index().get());

		selection.clearSelection();
		selection.indexes().increment();
		assertEquals(0, selection.index().get());

		selection.selectAll();
		assertEquals(5, selection.items().get().size());
		selection.clearSelection();
		assertFalse(selection.single().is());
		assertFalse(selection.present().is());
		assertFalse(selection.multiple().is());
		assertEquals(0, selection.items().get().size());

		selection.item().set(ITEMS.get(0));
		assertFalse(selection.multiple().is());
		assertEquals(ITEMS.get(0), selection.item().get());
		assertEquals(0, selection.index().get());
		assertEquals(1, selection.count());
		assertFalse(selection.isSelectionEmpty());
		selection.indexes().add(1);
		assertTrue(selection.multiple().is());
		assertEquals(ITEMS.get(0), selection.item().get());
		assertEquals(asList(0, 1), selection.indexes().get());
		assertEquals(0, selection.index().get());
		selection.indexes().add(4);
		assertTrue(selection.multiple().is());
		assertEquals(asList(0, 1, 4), selection.indexes().get());
		selection.removeIndexInterval(1, 4);
		assertEquals(singletonList(0), selection.indexes().get());
		assertEquals(0, selection.index().get());
		selection.clearSelection();
		assertEquals(new ArrayList<Integer>(), selection.indexes().get());
		assertEquals(-1, selection.getMinSelectionIndex());
		selection.indexes().add(asList(0, 3, 4));
		assertEquals(asList(0, 3, 4), selection.indexes().get());
		assertEquals(0, selection.getMinSelectionIndex());
		assertEquals(3, selection.count());
		selection.removeSelectionInterval(0, 0);
		assertEquals(3, selection.getMinSelectionIndex());
		selection.removeSelectionInterval(3, 3);
		assertEquals(4, selection.getMinSelectionIndex());

		selection.indexes().add(asList(0, 3, 4));
		assertEquals(0, selection.getMinSelectionIndex());
		selection.removeSelectionInterval(3, 3);
		assertEquals(0, selection.getMinSelectionIndex());
		selection.clearSelection();
		assertEquals(-1, selection.getMinSelectionIndex());

		selection.indexes().add(asList(0, 1, 2, 3, 4));
		assertEquals(0, selection.getMinSelectionIndex());
		selection.removeSelectionInterval(0, 0);
		assertEquals(1, selection.getMinSelectionIndex());
		selection.indexes().remove(1);
		assertEquals(2, selection.getMinSelectionIndex());
		selection.indexes().remove(singletonList(2));
		assertEquals(3, selection.getMinSelectionIndex());
		selection.removeSelectionInterval(3, 3);
		assertEquals(4, selection.getMinSelectionIndex());
		selection.indexes().remove(4);
		assertEquals(-1, selection.getMinSelectionIndex());

		selection.items().add(ITEMS.get(0));
		assertEquals(1, selection.count());
		assertEquals(0, selection.getMinSelectionIndex());
		selection.items().add(asList(ITEMS.get(1), ITEMS.get(2)));
		assertEquals(3, selection.count());
		assertEquals(0, selection.getMinSelectionIndex());
		selection.items().remove(ITEMS.get(1));
		assertEquals(2, selection.count());
		assertEquals(0, selection.getMinSelectionIndex());
		selection.items().remove(ITEMS.get(2));
		assertEquals(1, selection.count());
		assertEquals(0, selection.getMinSelectionIndex());
		selection.items().add(asList(ITEMS.get(1), ITEMS.get(2)));
		assertEquals(3, selection.count());
		assertEquals(0, selection.getMinSelectionIndex());
		selection.items().add(ITEMS.get(4));
		assertEquals(4, selection.count());
		assertEquals(0, selection.getMinSelectionIndex());
		tableModel.items().remove(ITEMS.get(0));
		assertEquals(3, selection.count());
		assertEquals(0, selection.getMinSelectionIndex());

		tableModel.items().clear();
		assertFalse(selection.present().is());
		assertNull(selection.item().get());

		selection.clearSelection();
		selection.index().removeConsumer(consumer);
		selection.indexes().removeListener(listener);
		selection.item().removeConsumer(consumer);
		selection.items().removeConsumer(consumer);
	}

	@Test
	void selectionAndFiltering() {
		tableModel.items().refresh();
		tableModel.selection().indexes().add(singletonList(3));
		assertEquals(3, tableModel.selection().getMinSelectionIndex());

		tableModel.filters().get(0).operands().equal().set("d");
		assertEquals(0, tableModel.selection().getMinSelectionIndex());
		assertEquals(singletonList(0), tableModel.selection().indexes().get());
		tableModel.filters().get(0).enabled().set(false);
		// back in its original place
		assertEquals(3, tableModel.selection().getMinSelectionIndex());
		assertEquals(ITEMS.get(3), tableModel.selection().item().get());
	}

	@Test
	void includePredicate() {
		tableModel.items().refresh();
		tableModel.items().included().predicate().set(item -> false);
		assertEquals(0, tableModel.items().included().size());
	}

	@Test
	void filterAndRemove() {
		tableModel.items().refresh();
		tableModel.filters().get(0).operands().equal().set("a");
		assertTrue(tableModel.items().contains(B));
		tableModel.items().remove(B);
		assertFalse(tableModel.items().contains(B));
		tableModel.items().remove(A);
		assertFalse(tableModel.items().contains(A));
	}

	@Test
	void filtering() {
		tableModel.items().refresh();
		assertTrue(tableModelContainsAll(ITEMS, false, tableModel));
		assertTrue(tableModel.items().included().predicate().isNull());

		//test filters
		assertNotNull(tableModel.filters().get(0));
		assertTrue(tableModel.items().included().contains(B));
		tableModel.filters().get(0).operands().equal().set("a");
		assertTrue(tableModel.items().included().contains(A));
		assertFalse(tableModel.items().included().contains(B));
		assertTrue(tableModel.items().excluded().contains(D));

		tableModel.items().included().predicate().set(strings -> !strings.equals(A));
		assertFalse(tableModel.items().included().predicate().isNull());
		assertFalse(tableModel.items().included().contains(A));
		tableModel.items().included().predicate().clear();
		assertTrue(tableModel.items().included().contains(A));

		assertFalse(tableModel.items().included().contains(B));
		assertTrue(tableModel.items().contains(B));
		assertTrue(tableModel.filters().get(0).enabled().is());
		assertEquals(4, tableModel.items().excluded().size());
		assertFalse(tableModelContainsAll(ITEMS, false, tableModel));
		assertTrue(tableModelContainsAll(ITEMS, true, tableModel));

		assertFalse(tableModel.items().included().get().isEmpty());
		assertFalse(tableModel.items().excluded().get().isEmpty());
		assertFalse(tableModel.items().get().isEmpty());

		tableModel.filters().get(0).enabled().set(false);
		assertFalse(tableModel.filters().get(0).enabled().is());

		assertTrue(tableModelContainsAll(ITEMS, false, tableModel));

		tableModel.filters().get(0).operands().equal().set("t"); // ekki til
		assertTrue(tableModel.filters().get(0).enabled().is());
		assertEquals(5, tableModel.items().excluded().size());
		assertFalse(tableModelContainsAll(ITEMS, false, tableModel));
		assertTrue(tableModelContainsAll(ITEMS, true, tableModel));
		tableModel.filters().get(0).enabled().set(false);
		assertTrue(tableModelContainsAll(ITEMS, false, tableModel));
		assertFalse(tableModel.filters().get(0).enabled().is());

		tableModel.filters().get(0).operands().equal().set("b");
		int rowCount = tableModel.items().included().size();
		tableModel.items().included().add(0, singletonList(new TestRow("x")));
		assertEquals(rowCount, tableModel.items().included().size());

		assertThrows(IllegalArgumentException.class, () -> tableModel.filters().get(1));
	}

	@Test
	void clearFilterModels() {
		assertFalse(tableModel.filters().get(0).enabled().is());
		tableModel.filters().get(0).operands().equal().set("SCOTT");
		assertTrue(tableModel.filters().get(0).enabled().is());
		tableModel.filters().clear();
		assertFalse(tableModel.filters().get(0).enabled().is());
	}

	@Test
	void values() {
		tableModel.items().refresh();
		tableModel.selection().indexes().set(asList(0, 2));
		List<String> values = tableModel.values().selected(0);
		assertEquals(2, values.size());
		assertEquals(0, values.indexOf("a"));
		assertEquals(1, values.indexOf("c"));

		values = tableModel.values().get(0);
		assertEquals(5, values.size());
		assertEquals(0, values.indexOf("a"));
		assertEquals(1, values.indexOf("b"));
		assertEquals(2, values.indexOf("c"));
		assertEquals(3, values.indexOf("d"));
		assertEquals(4, values.indexOf("e"));
		assertFalse(values.contains("zz"));

		// Unknown identifier
		assertThrows(IllegalArgumentException.class, () -> tableModel.values().get(1));
		assertThrows(IllegalArgumentException.class, () -> tableModel.values().selected(1));
	}

	@Test
	void getColumnClass() {
		assertEquals(String.class, tableModel.getColumnClass(0));
	}

	@Test
	void getColumnName() {
		// the column caption, the identifier by default
		assertEquals("0", tableModel.getColumnName(0));
	}

	@Test
	void nullItems() {
		assertThrows(NullPointerException.class, () -> tableModel.items().add((TestRow) null));
		assertThrows(NullPointerException.class, () -> tableModel.items().remove((TestRow) null));
		assertThrows(NullPointerException.class, () -> tableModel.items().add((List<TestRow>) null));
		Set<TestRow> singleNull = singleton(null);
		assertThrows(NullPointerException.class, () -> tableModel.items().add(singleNull));
		assertThrows(NullPointerException.class, () -> tableModel.items().remove(singleNull));
		assertThrows(NullPointerException.class, () -> tableModel.items().contains(null));

		assertThrows(NullPointerException.class, () -> tableModel.items().included().add(0, (TestRow) null));
		assertThrows(NullPointerException.class, () -> tableModel.items().included().add(0, (List<TestRow>) null));
		assertThrows(NullPointerException.class, () -> tableModel.items().included().add(0, singleNull));
		assertThrows(NullPointerException.class, () -> tableModel.items().included().contains(null));
		assertThrows(NullPointerException.class, () -> tableModel.items().included().indexOf(null));
		tableModel.items().add(new TestRow("test"));
		assertThrows(NullPointerException.class, () -> tableModel.items().included().set(0, null));

		assertThrows(NullPointerException.class, () -> tableModel.items().excluded().contains(null));

		FilterListSelection<TestRow> selection = tableModel.selection();
		assertThrows(NullPointerException.class, () -> selection.items().remove((TestRow) null));
		assertThrows(NullPointerException.class, () -> selection.items().remove((Collection<TestRow>) null));
		assertThrows(NullPointerException.class, () -> selection.items().remove(singleNull));
		assertThrows(NullPointerException.class, () -> selection.items().set(singleNull));
		assertThrows(NullPointerException.class, () -> selection.items().add(singleNull));
		assertThrows(NullPointerException.class, () -> selection.items().contains(null));
	}

	@Test
	void refreshNotifiesReplacedSelectedInstancesWithoutJTable() {
		refreshNotifiesReplacedSelectedInstances(false);
	}

	@Test
	void refreshNotifiesReplacedSelectedInstancesWithJTable() {
		refreshNotifiesReplacedSelectedInstances(true);
	}

	@Test
	void replaceNotifiesSelectedItem() {
		SwingFilterTableModel<Versioned, Integer> model = SwingFilterTableModel.builder()
						.columns(new VersionedColumns())
						.items(() -> asList(new Versioned("a", 0), new Versioned("b", 0), new Versioned("c", 0)))
						.build();
		model.items().refresh();
		model.selection().item().set(new Versioned("b", 0));
		AtomicInteger item = new AtomicInteger();
		AtomicInteger index = new AtomicInteger();
		model.selection().item().addListener(item::incrementAndGet);
		model.selection().index().addListener(index::incrementAndGet);

		Versioned replacement = new Versioned("b", 1);
		model.items().replace(new Versioned("b", 0), replacement);
		// the same item by equals(), a new instance: item() notifies, index() does not, the replacement is selected
		assertEquals(1, item.get());
		assertEquals(0, index.get());
		assertSame(replacement, model.selection().item().get());
		assertEquals(1, model.selection().index().get());
	}

	private static void refreshNotifiesReplacedSelectedInstances(boolean attachTable) {
		// rows equal by key only, as entities are, refreshed into fresher instances with new contents
		AtomicInteger version = new AtomicInteger();
		AtomicBoolean fresh = new AtomicBoolean(true);
		List<Versioned> fixed = asList(new Versioned("a", 0), new Versioned("b", 0), new Versioned("c", 0));
		SwingFilterTableModel<Versioned, Integer> model = SwingFilterTableModel.builder()
						.columns(new VersionedColumns())
						.items(() -> fresh.get() ? asList(new Versioned("a", version.get()),
										new Versioned("b", version.get()), new Versioned("c", version.get())) : fixed)
						.build();
		if (attachTable) {
			new JTable(model).setSelectionModel(model.selection());
		}
		model.items().refresh();
		model.selection().items().set(asList(new Versioned("b", 0), new Versioned("c", 0)));
		AtomicInteger item = new AtomicInteger();
		AtomicInteger items = new AtomicInteger();
		AtomicInteger index = new AtomicInteger();
		AtomicInteger indexes = new AtomicInteger();
		AtomicInteger present = new AtomicInteger();
		model.selection().item().addListener(item::incrementAndGet);
		model.selection().items().addListener(items::incrementAndGet);
		model.selection().index().addListener(index::incrementAndGet);
		model.selection().indexes().addListener(indexes::incrementAndGet);
		model.selection().present().addListener(present::incrementAndGet);

		version.set(1);
		model.items().refresh();
		// the same rows, fresher instances: item()/items() notify once, index()/indexes()/present() not at all
		assertEquals(1, item.get());
		assertEquals(1, items.get());
		assertEquals(0, index.get());
		assertEquals(0, indexes.get());
		assertEquals(0, present.get());
		assertEquals(1, model.selection().item().get().version);
		assertEquals(asList(1, 2), model.selection().indexes().get());

		// the same instances again: nothing changed, nothing notifies
		fresh.set(false);
		model.items().refresh();
		item.set(0);
		items.set(0);
		model.items().refresh();
		assertEquals(0, item.get());
		assertEquals(0, items.get());
		assertEquals(0, index.get());
		assertEquals(0, indexes.get());
		assertEquals(0, present.get());
	}

	@Test
	void replace() {
		tableModel.sort().ascending(0);
		tableModel.items().refresh();
		//a, b, c, d, e
		//replace d with f
		tableModel.items().replace(D, F);
		assertTrue(tableModel.items().contains(F));
		assertTrue(tableModel.items().included().contains(F));
		assertEquals(4, tableModel.items().included().indexOf(F));
		assertFalse(tableModel.items().contains(D));
		assertFalse(tableModel.items().included().contains(D));
		//filter f and replace with d
		tableModel.items().included().predicate().set(testRow -> testRow != F);
		tableModel.items().replace(F, D);
		assertTrue(tableModel.items().contains(D));
		assertTrue(tableModel.items().included().contains(D));
		assertEquals(3, tableModel.items().included().indexOf(D));
		assertFalse(tableModel.items().contains(F));
		assertFalse(tableModel.items().excluded().contains(F));
		//replace d with f
		tableModel.items().replace(D, F);
		assertFalse(tableModel.items().contains(D));
		assertFalse(tableModel.items().included().contains(D));
		assertTrue(tableModel.items().contains(F));
		assertTrue(tableModel.items().excluded().contains(F));
		//filter both d and f and replace f with d
		tableModel.items().included().predicate().set(testRow -> testRow != F && testRow != D);
		tableModel.items().replace(F, D);
		assertFalse(tableModel.items().contains(F));
		assertFalse(tableModel.items().excluded().contains(F));
		assertTrue(tableModel.items().contains(D));
		assertTrue(tableModel.items().excluded().contains(D));

		tableModel.items().refresh();
		//a, b, c, d, e
		//replace d with f and b with g
		Map<TestRow, TestRow> replacements = new HashMap<>();
		replacements.put(D, F);
		replacements.put(B, G);

		tableModel.items().replace(replacements);
		assertFalse(tableModel.items().contains(D));
		assertTrue(tableModel.items().contains(F));
		assertFalse(tableModel.items().contains(B));
		assertTrue(tableModel.items().contains(G));

		//filter f and b and replace f and g with d an b
		tableModel.items().included().predicate().set(testRow -> testRow != F && testRow != B);
		replacements.clear();
		replacements.put(F, D);
		replacements.put(G, B);

		tableModel.items().replace(replacements);
		assertTrue(tableModel.items().contains(D));
		assertTrue(tableModel.items().included().contains(D));
		assertFalse(tableModel.items().contains(F));
		assertTrue(tableModel.items().contains(B));
		assertTrue(tableModel.items().excluded().contains(B));
		assertFalse(tableModel.items().contains(G));
	}

	@Test
	void export() {
		SwingFilterTableModel<TestRow, Integer> table = createTestModel();
		table.items().refresh();

		String expected = "0\n" +
						"a\n" +
						"b\n" +
						"c\n" +
						"d\n" +
						"e";
		assertEquals(expected, table.export()
						.delimiter('\t')
						.get());

		table.selection().indexes().set(asList(0, 1, 3));

		String selected = "a\n" +
						"b\n" +
						"d";
		assertEquals(selected, table.export()
						.delimiter('\t')
						.header(false)
						.selected(true)
						.get());

		table.items().clear();

		table.items().add(asList(
						new TestRow("\nf\ng"),
						new TestRow("g\r\nh\n"),
						new TestRow("\ni\rj k")));

		String result = "f g\n" +
						"g h\n" +
						"i j k";

		assertEquals(result, table.export()
						.header(false)
						.get());

		result = "f\ng\n" +
						"g\r\nh\n" +
						"i\rj k";
		assertEquals(result, table.export()
						.header(false)
						.replaceNewline(null)
						.get());
	}

	@Test
	void editor() {
		class ItemEditor implements RowEditor<TestRow, Integer> {

			private final Items<TestRow> items;

			private ItemEditor(SwingFilterTableModel<TestRow, Integer> model) {
				items = model.items();
			}

			@Override
			public boolean editable(TestRow row, Integer identifier) {
				return true;
			}

			@Override
			public void set(Object value, int rowIndex, TestRow row, Integer identifier) {
				items.replace(row, new TestRow((String) value));
			}
		}
		SwingFilterTableModel<TestRow, Integer> model = SwingFilterTableModel.builder()
						.columns(new TestColumns())
						.items(() -> ITEMS)
						.rowEditor(ItemEditor::new)
						.refresh(true)
						.build();

		model.sort().ascending(0);

		assertTrue(model.items().contains(A));
		assertFalse(model.items().contains(G));
		assertTrue(model.isCellEditable(0, 0));
		model.setValueAt("g", 0, 0);
		assertFalse(model.items().contains(A));
		assertTrue(model.items().contains(G));
		assertEquals(4, model.items().included().indexOf(G));
	}

	private static boolean tableModelContainsAll(List<TestRow> rows, boolean includeExcluded,
																							 SwingFilterTableModel<TestRow, Integer> model) {
		for (TestRow row : rows) {
			if (includeExcluded) {
				if (!model.items().contains(row)) {
					return false;
				}
			}
			else if (!model.items().included().contains(row)) {
				return false;
			}
		}

		return true;
	}

	// equal by key only, the shape of a row a refresh replaces with a fresher instance
	private static final class Versioned {

		private final String key;
		private final int version;

		private Versioned(String key, int version) {
			this.key = key;
			this.version = version;
		}

		@Override
		public boolean equals(Object object) {
			return object instanceof Versioned && ((Versioned) object).key.equals(key);
		}

		@Override
		public int hashCode() {
			return key.hashCode();
		}
	}

	private static final class VersionedColumns implements TableColumns<Versioned, Integer> {

		@Override
		public List<Integer> identifiers() {
			return singletonList(0);
		}

		@Override
		public Class<?> type(Integer identifier) {
			return String.class;
		}

		@Override
		public Object value(Versioned row, Integer identifier) {
			return row.key;
		}
	}
}
