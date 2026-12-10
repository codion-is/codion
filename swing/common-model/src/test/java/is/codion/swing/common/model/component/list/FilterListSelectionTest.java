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
 * Copyright (c) 2013 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.common.model.component.list;

import is.codion.common.model.component.table.FilterTableModel.TableColumns;
import is.codion.swing.common.model.component.table.SwingFilterTableModel;

import org.junit.jupiter.api.Test;

import javax.swing.JTable;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static is.codion.swing.common.model.component.list.FilterListSelection.filterListSelection;
import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static javax.swing.ListSelectionModel.*;
import static org.junit.jupiter.api.Assertions.*;

public class FilterListSelectionTest {

	private final FilterListSelection<String> testModel;

	public FilterListSelectionTest() {
		List<String> data = asList("A", "B", "C");
		SwingFilterTableModel<String, Integer> tableModel =
						SwingFilterTableModel.builder()
										.columns(new TableColumns<String, Integer>() {
											@Override
											public List<Integer> identifiers() {
												return singletonList(0);
											}

											@Override
											public Class<?> type(Integer identifier) {
												return String.class;
											}

											@Override
											public Object value(String row, Integer identifier) {
												return row;
											}
										})
										.items(() -> data)
										.refresh(true)
										.build();

		testModel = filterListSelection(tableModel.items().included());
	}

	@Test
	void test() {
		testModel.index().set(0);
		assertTrue(testModel.items().contains("A"));
		assertNotNull(testModel.item().get());
		testModel.clearSelection();
		assertFalse(testModel.items().contains("A"));
		assertNull(testModel.item().get());
	}

	@Test
	void singleSelection() {
		assertFalse(testModel.singleSelection().is());
		testModel.setSelectionMode(SINGLE_SELECTION);
		assertTrue(testModel.singleSelection().is());
		testModel.setSelectionMode(SINGLE_INTERVAL_SELECTION);
		assertFalse(testModel.singleSelection().is());
		// the mode set, not the multiple interval one the state not single stands for
		assertEquals(SINGLE_INTERVAL_SELECTION, testModel.getSelectionMode());
		testModel.singleSelection().set(false);
		assertEquals(SINGLE_INTERVAL_SELECTION, testModel.getSelectionMode());
		testModel.setSelectionMode(MULTIPLE_INTERVAL_SELECTION);
		assertFalse(testModel.singleSelection().is());
		testModel.setSelectionMode(SINGLE_SELECTION);
		assertTrue(testModel.singleSelection().is());
		testModel.singleSelection().set(false);
		assertEquals(MULTIPLE_INTERVAL_SELECTION, testModel.getSelectionMode());
		testModel.setSelectionMode(SINGLE_SELECTION);
		assertTrue(testModel.singleSelection().is());
		assertEquals(SINGLE_SELECTION, testModel.getSelectionMode());
	}

	@Test
	void events() {
		AtomicInteger presentCounter = new AtomicInteger();
		testModel.present().addListener(presentCounter::incrementAndGet);
		testModel.index().set(0);
		assertEquals(1, presentCounter.get());
		testModel.indexes().add(1);
		assertEquals(1, presentCounter.get());
		testModel.indexes().set(asList(1, 2));
		assertEquals(1, presentCounter.get());
		testModel.addSelectionInterval(0, 1);
		assertEquals(1, presentCounter.get());
		testModel.indexes().increment();
		assertEquals(1, presentCounter.get());
		testModel.clearSelection();
		assertEquals(2, presentCounter.get());
	}

	@Test
	void addedRemovedByTheView() {
		List<List<Integer>> added = new ArrayList<>();
		List<List<Integer>> removed = new ArrayList<>();
		testModel.indexes().added().addConsumer(added::add);
		testModel.indexes().removed().addConsumer(removed::add);
		// through the ListSelectionModel, as a JTable changes it
		testModel.setSelectionInterval(0, 1);
		testModel.addSelectionInterval(1, 2);
		testModel.removeSelectionInterval(0, 0);
		testModel.setValueIsAdjusting(true);
		testModel.setSelectionInterval(0, 0);
		testModel.addSelectionInterval(2, 2);
		testModel.setValueIsAdjusting(false);
		assertEquals(asList(asList(0, 1), singletonList(2), singletonList(0)), added);
		assertEquals(asList(singletonList(0), singletonList(1)), removed);
	}

	@Test
	void multipleSelectionOperations() {
		// Test multiple selection mode operations
		testModel.setSelectionMode(MULTIPLE_INTERVAL_SELECTION);

		assertFalse(testModel.index().optional().isPresent());
		assertFalse(testModel.indexes().optional().isPresent());
		assertFalse(testModel.items().optional().isPresent());

		// Test selectAll
		testModel.selectAll();
		assertTrue(testModel.index().optional().isPresent());
		assertTrue(testModel.indexes().optional().isPresent());
		assertTrue(testModel.items().optional().isPresent());
		assertEquals(3, testModel.count());
		assertEquals(asList(0, 1, 2), testModel.indexes().get());

		// Test contains operations
		assertTrue(testModel.indexes().contains(1));
		assertFalse(testModel.indexes().contains(3));
		assertTrue(testModel.items().contains("B"));
		assertFalse(testModel.items().contains("D"));

		// Test remove operations
		testModel.indexes().remove(1);
		assertEquals(2, testModel.count());
		assertEquals(asList(0, 2), testModel.indexes().get());

		testModel.indexes().remove(asList(0, 2));
		assertEquals(0, testModel.count());
		assertFalse(testModel.index().optional().isPresent());
		assertFalse(testModel.indexes().optional().isPresent());
		assertFalse(testModel.items().optional().isPresent());
		assertFalse(testModel.present().is());
	}

	@Test
	void itemSelectionOperations() {
		// Test selecting by item
		testModel.item().set("B");
		assertEquals(1, testModel.index().get());
		assertEquals("B", testModel.item().get());

		// Test selecting multiple items
		testModel.items().set(asList("A", "C"));
		assertEquals(asList(0, 2), testModel.indexes().get());
		assertEquals(asList("A", "C"), testModel.items().get());

		// Test adding items
		testModel.items().add("B");
		assertEquals(asList(0, 1, 2), testModel.indexes().get());

		// Test removing items
		testModel.items().remove("B");
		assertEquals(asList(0, 2), testModel.indexes().get());

		testModel.items().remove(asList("A", "C"));
		assertFalse(testModel.present().is());
	}

	@Test
	void predicateSelection() {
		// Test selecting by predicate
		testModel.items().set(item -> item.compareTo("B") >= 0);
		assertEquals(asList(1, 2), testModel.indexes().get());
		assertEquals(asList("B", "C"), testModel.items().get());

		// Test adding by predicate
		testModel.clearSelection();
		testModel.items().add(item -> item.equals("A") || item.equals("C"));
		assertEquals(asList(0, 2), testModel.indexes().get());
	}

	@Test
	void incrementDecrement() {
		// Test increment on empty selection
		testModel.clearSelection();
		testModel.indexes().increment();
		assertEquals(0, testModel.index().get());

		// Test increment wrap around
		testModel.index().set(2);
		testModel.indexes().increment();
		assertEquals(0, testModel.index().get());

		// Test decrement on empty selection
		testModel.clearSelection();
		testModel.indexes().decrement();
		assertEquals(2, testModel.index().get());

		// Test decrement wrap around
		testModel.index().set(0);
		testModel.indexes().decrement();
		assertEquals(2, testModel.index().get());

		// Test with multiple selections
		testModel.indexes().set(asList(0, 1));
		testModel.indexes().increment();
		assertEquals(asList(1, 2), testModel.indexes().get());

		testModel.indexes().set(asList(1, 2));
		testModel.indexes().decrement();
		assertEquals(asList(0, 1), testModel.indexes().get());
	}

	@Test
	void selectionBounds() {
		// Test out of bounds index
		assertThrows(IndexOutOfBoundsException.class, () -> testModel.index().set(3));
		assertThrows(IndexOutOfBoundsException.class, () -> testModel.index().set(-1));
		assertThrows(IndexOutOfBoundsException.class, () -> testModel.indexes().add(3));
		assertThrows(IndexOutOfBoundsException.class, () -> testModel.indexes().set(asList(0, 4)));
	}

	@Test
	void selectionModeChanges() {
		// Set multiple selections
		testModel.setSelectionMode(MULTIPLE_INTERVAL_SELECTION);
		testModel.indexes().set(asList(0, 1, 2));
		assertEquals(3, testModel.count());

		// Change to single selection keeps the highest selected index, notifying changing()
		AtomicInteger changing = new AtomicInteger();
		testModel.changing().addListener(changing::incrementAndGet);
		testModel.setSelectionMode(SINGLE_SELECTION);
		assertEquals(singletonList(2), testModel.indexes().get());
		assertEquals(1, changing.get());
		assertTrue(testModel.singleSelection().is());

		// Change back to multiple selection leaves the selection as is
		testModel.singleSelection().set(false);
		assertEquals(singletonList(2), testModel.indexes().get());
		assertEquals(1, changing.get());

		// A single interval keeps a contiguous selection, narrows another
		testModel.indexes().set(asList(0, 1));
		testModel.setSelectionMode(SINGLE_INTERVAL_SELECTION);
		assertEquals(asList(0, 1), testModel.indexes().get());
		testModel.setSelectionMode(MULTIPLE_INTERVAL_SELECTION);
		testModel.indexes().set(asList(0, 2));
		testModel.setSelectionMode(SINGLE_INTERVAL_SELECTION);
		assertEquals(singletonList(2), testModel.indexes().get());
		testModel.setSelectionMode(SINGLE_SELECTION);

		// In single selection mode, adding multiple should only keep last
		testModel.index().set(0);
		testModel.indexes().add(1);
		assertEquals(1, testModel.index().get());
		assertEquals(1, testModel.count());
	}

	@Test
	void grouping() {
		// Test adjusting flag
		assertFalse(testModel.getValueIsAdjusting());

		testModel.grouping().set(true);
		assertTrue(testModel.getValueIsAdjusting());

		// Test that selection interval changes with adjusting true still update values
		// but should not fire final value changed events
		AtomicInteger selectionEventCounter = new AtomicInteger();
		testModel.addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting()) {
				selectionEventCounter.incrementAndGet();
			}
		});

		// Change selection while adjusting
		testModel.grouping().set(true);
		testModel.setSelectionInterval(0, 0);
		assertEquals(0, selectionEventCounter.get()); // No final event while adjusting

		// Setting adjusting to false fires a value changed event with the current selection
		testModel.grouping().set(false);
		assertEquals(1, selectionEventCounter.get()); // Final event fired when adjusting set to false

		// Another selection change while not adjusting
		testModel.setSelectionInterval(1, 1);
		assertEquals(2, selectionEventCounter.get()); // Another final event
	}

	@Test
	void nullHandling() {
		// Test null item selection
		testModel.item().set(null);
		assertFalse(testModel.present().is());

		// Test null in collections
		assertThrows(NullPointerException.class, () -> testModel.items().add((String) null));
		assertThrows(NullPointerException.class, () -> testModel.items().set(asList("A", null)));
		assertThrows(NullPointerException.class, () -> testModel.items().remove((String) null));
	}

	@Test
	void emptyCollectionOperations() {
		// Test operations with empty collections
		testModel.indexes().set(asList(0, 1));
		testModel.indexes().add(emptyList());
		assertEquals(asList(0, 1), testModel.indexes().get());

		testModel.indexes().remove(emptyList());
		assertEquals(asList(0, 1), testModel.indexes().get());

		testModel.items().add(emptyList());
		assertEquals(asList("A", "B"), testModel.items().get());
	}

	@Test
	void stateObservables() {
		// Test empty state
		assertFalse(testModel.present().is());
		testModel.index().set(0);
		assertTrue(testModel.present().is());

		// Test single state
		assertTrue(testModel.single().is());
		testModel.indexes().add(1);
		assertFalse(testModel.single().is());

		// Test multiple state
		assertTrue(testModel.multiple().is());
		testModel.clearSelection();
		assertFalse(testModel.multiple().is());
		testModel.index().set(0);
		assertFalse(testModel.multiple().is());
	}

	@Test
	void changingEvent() {
		// Test changing event notifications
		AtomicInteger changingCounter = new AtomicInteger();
		testModel.changing().addListener(changingCounter::incrementAndGet);

		testModel.addSelectionInterval(0, 1);
		assertEquals(1, changingCounter.get());

		testModel.setSelectionInterval(1, 2);
		assertEquals(2, changingCounter.get());

		testModel.removeSelectionInterval(0, 2);
		assertEquals(3, changingCounter.get());

		//structural re-indexing is not a selection change and must not fire changing()
		testModel.insertIndexInterval(0, 1, true);
		assertEquals(3, changingCounter.get());

		testModel.removeIndexInterval(0, 1);
		assertEquals(3, changingCounter.get());

		//shift-extension goes through setLeadSelectionIndex, which must fire changing()
		testModel.setSelectionInterval(0, 0);
		assertEquals(4, changingCounter.get());
		testModel.setLeadSelectionIndex(2);
		assertEquals(5, changingCounter.get());

		//nor is a model restoring the selection after its items changed
		testModel.items().restore(asList("B", "C"));
		assertEquals(asList("B", "C"), testModel.items().get());
		assertEquals(5, changingCounter.get());
	}

	@Test
	void changingOnlyForChanges() {
		// the ListSelectionModel methods a JTable or JList calls on every click and arrow key, notifying changing()
		// only when the selected indexes are to change, a lead moving within the selection being no change
		AtomicInteger changing = new AtomicInteger();
		testModel.changing().addListener(changing::incrementAndGet);
		testModel.clearSelection();
		testModel.removeSelectionInterval(0, 2);
		assertEquals(0, changing.get());

		testModel.setSelectionInterval(1, 1);
		assertEquals(1, changing.get());
		testModel.setSelectionInterval(1, 1);
		testModel.addSelectionInterval(1, 1);
		testModel.setLeadSelectionIndex(1);
		testModel.removeSelectionInterval(0, 0);
		assertEquals(1, changing.get());

		testModel.addSelectionInterval(0, 1);
		assertEquals(2, changing.get());
		testModel.removeSelectionInterval(2, 2);
		testModel.addSelectionInterval(0, 0);
		testModel.setSelectionInterval(0, 1);
		assertEquals(2, changing.get());

		// the anchor at the selected 0, extending to 2 selects it
		testModel.setLeadSelectionIndex(2);
		assertEquals(asList(0, 1, 2), testModel.indexes().get());
		assertEquals(3, changing.get());
		// the anchor at the unselected 2, extending to 1 deselects it
		testModel.removeSelectionInterval(2, 2);
		assertEquals(4, changing.get());
		testModel.setLeadSelectionIndex(1);
		assertEquals(singletonList(0), testModel.indexes().get());
		assertEquals(5, changing.get());

		testModel.clearSelection();
		assertEquals(6, changing.get());
		testModel.clearSelection();
		assertEquals(6, changing.get());

		testModel.singleSelection().set(true);
		testModel.setSelectionInterval(0, 2);
		assertEquals(singletonList(2), testModel.indexes().get());
		assertEquals(7, changing.get());
		testModel.setSelectionInterval(1, 2);
		testModel.addSelectionInterval(0, 2);
		testModel.removeSelectionInterval(0, 1);
		assertEquals(7, changing.get());
		// an addition, which DefaultListSelectionModel carries out via setSelectionInterval(), notified once
		testModel.addSelectionInterval(1, 1);
		assertEquals(singletonList(1), testModel.indexes().get());
		assertEquals(8, changing.get());

		// a single interval, an addition next to it extending it, one apart replacing it, a removal within it to its end
		testModel.singleSelection().set(false);
		testModel.setSelectionMode(SINGLE_INTERVAL_SELECTION);
		assertEquals(SINGLE_INTERVAL_SELECTION, testModel.getSelectionMode());
		testModel.setSelectionInterval(0, 1);
		assertEquals(9, changing.get());
		testModel.addSelectionInterval(0, 1);
		testModel.removeSelectionInterval(2, 2);
		assertEquals(9, changing.get());
		testModel.addSelectionInterval(2, 2);
		assertEquals(asList(0, 1, 2), testModel.indexes().get());
		assertEquals(10, changing.get());
		testModel.removeSelectionInterval(1, 1);
		assertEquals(singletonList(0), testModel.indexes().get());
		assertEquals(11, changing.get());
		testModel.addSelectionInterval(2, 2);
		assertEquals(singletonList(2), testModel.indexes().get());
		assertEquals(12, changing.get());
	}

	@Test
	void singleSelectionKeepsHighest() {
		// under single selection only the highest of the indexes given is selected, as by the common selection,
		// whatever was selected before, a restore not notifying changing()
		AtomicInteger changing = new AtomicInteger();
		testModel.changing().addListener(changing::incrementAndGet);
		testModel.singleSelection().set(true);
		testModel.index().set(2);
		assertEquals(1, changing.get());
		testModel.indexes().set(asList(0, 2));
		testModel.indexes().add(0);
		testModel.indexes().add(singletonList(1));
		testModel.items().set(asList("A", "C"));
		testModel.items().add("B");
		testModel.selectAll();
		assertEquals(singletonList(2), testModel.indexes().get());
		assertEquals(1, changing.get());

		testModel.index().set(0);
		assertEquals(2, changing.get());
		testModel.selectAll();
		assertEquals(singletonList(2), testModel.indexes().get());
		assertEquals(3, changing.get());
		testModel.indexes().set(asList(0, 1));
		assertEquals(singletonList(1), testModel.indexes().get());
		assertEquals(4, changing.get());

		testModel.items().restore(asList("A", "C"));
		assertEquals(singletonList(2), testModel.indexes().get());
		assertEquals(4, changing.get());
	}

	@Test
	void changingOnlyForChangesWithJTable() {
		SwingFilterTableModel<String, Integer> tableModel = SwingFilterTableModel.builder()
						.columns(new TableColumns<String, Integer>() {
							@Override
							public List<Integer> identifiers() {
								return asList(0, 1);
							}

							@Override
							public Class<?> type(Integer identifier) {
								return String.class;
							}

							@Override
							public Object value(String row, Integer identifier) {
								return row;
							}
						})
						.items(() -> asList("A", "B", "C"))
						.refresh(true)
						.build();
		JTable table = new JTable(tableModel);
		table.setSelectionModel(tableModel.selection());
		AtomicInteger changing = new AtomicInteger();
		tableModel.selection().changing().addListener(changing::incrementAndGet);
		table.changeSelection(1, 0, false, false);
		assertEquals(1, changing.get());
		// a click on the selected row, on another cell of it, and shift+click back to it
		table.changeSelection(1, 0, false, false);
		table.changeSelection(1, 1, false, false);
		table.changeSelection(1, 0, false, true);
		assertEquals(singletonList(1), tableModel.selection().indexes().get());
		assertEquals(1, changing.get());
		// shift+click on another row
		table.changeSelection(2, 0, false, true);
		assertEquals(asList(1, 2), tableModel.selection().indexes().get());
		assertEquals(2, changing.get());
	}

	@Test
	void removeAbsentItemIsNoOp() {
		//removing an item not currently included must be a no-op, not throw IndexOutOfBoundsException
		testModel.items().set(asList("A", "B"));
		assertEquals(asList("A", "B"), testModel.items().get());

		assertDoesNotThrow(() -> testModel.items().remove("Z")); // never in the model
		assertEquals(asList("A", "B"), testModel.items().get());

		assertDoesNotThrow(() -> testModel.items().remove(asList("Z", "A"))); // mix of absent and present
		assertEquals(singletonList("B"), testModel.items().get()); // only "A" was removed
	}

	@Test
	void surgicalSelectionUpdate() {
		// Test that setting the same selection doesn't trigger unnecessary events
		AtomicInteger presentEventCount = new AtomicInteger();
		AtomicInteger changeEventCount = new AtomicInteger();

		testModel.present()
						.when(false)
						.addListener(presentEventCount::incrementAndGet);

		testModel.addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting()) {
				changeEventCount.incrementAndGet();
			}
		});

		// Set initial selection
		testModel.indexes().set(asList(0, 1, 2));
		assertEquals(1, changeEventCount.get());
		assertEquals(0, presentEventCount.get());

		// Set same selection - should not trigger any events
		testModel.indexes().set(asList(0, 1, 2));
		assertEquals(1, changeEventCount.get());
		assertEquals(0, presentEventCount.get());

		// Set overlapping selection - should only trigger change, not empty
		testModel.indexes().set(asList(1, 2));
		assertEquals(2, changeEventCount.get());
		assertEquals(0, presentEventCount.get());

		// Set different selection - should only trigger change, not empty
		testModel.indexes().set(asList(0));
		assertEquals(3, changeEventCount.get());
		assertEquals(0, presentEventCount.get());

		// Clear selection - should trigger both change and empty
		testModel.indexes().set(emptyList());
		assertEquals(4, changeEventCount.get());
		assertEquals(1, presentEventCount.get());

		// Clear already empty selection - should not trigger any events
		testModel.indexes().set(emptyList());
		assertEquals(4, changeEventCount.get());
		assertEquals(1, presentEventCount.get());

		// Test with items as well
		testModel.items().set(asList("A", "B"));
		assertEquals(5, changeEventCount.get());

		// Set same items - should not trigger events
		testModel.items().set(asList("A", "B"));
		assertEquals(5, changeEventCount.get());

		// Set overlapping items
		testModel.items().set(asList("B", "C"));
		assertEquals(6, changeEventCount.get());
		assertEquals(1, presentEventCount.get()); // Still 1, no new empty event
	}
}
