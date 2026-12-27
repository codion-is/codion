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
 * Copyright (c) 2025 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.model.component.list;

import is.codion.common.model.filter.SortOrder;
import is.codion.common.utilities.Text;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the UI-agnostic logic of {@link FilterListModel} — the {@code ListModel} coat is tested in
 * {@code is.codion.swing.common.model.component.list.DefaultSwingListModelTest}.
 */
final class DefaultFilterListModelTest {

	private static final String ONE = "One";
	private static final String TWO = "Two";
	private static final String THREE = "Three";
	private static final String FOUR = "Four";

	@Test
	void subtypes() {
		//a model of numbers given integers, and functions of objects
		List<Integer> integers = asList(3, 1, 2);
		Comparator<Object> byString = Comparator.comparing(Object::toString);
		Predicate<Object> notTwo = item -> !item.equals(2);
		List<Object> selected = new ArrayList<>();
		Consumer<Object> onSelected = selected::add;
		FilterListModel<Number> model = FilterListModel.builder()
						.<Number>items(integers)
						.comparator(byString)
						.included(notTwo)
						.onSelectedItem(onSelected)
						.build();
		assertEquals(asList(1, 3), model.items().included().get());
		model.items().add(singletonList(4));
		model.items().remove(singletonList(3));
		model.selection().items().set(singletonList(4));
		assertEquals(singletonList(4), selected);
		model.items().remove(notTwo);
		assertTrue(model.items().get().contains(2));
		assertFalse(model.items().get().contains(1));
	}

	@Test
	void test() {
		List<String> items = asList(ONE, TWO, THREE);
		FilterListModel<String> unsorted = FilterListModel.builder()
						.items(() -> items)
						.comparator(null)
						.build();
		assertFalse(unsorted.sort().sorted());
		assertEquals(SortOrder.UNSORTED, unsorted.sort().order());
		unsorted.sort().descending();
		assertFalse(unsorted.sort().sorted());
		assertEquals(SortOrder.UNSORTED, unsorted.sort().order());
		unsorted.sort().clear();
		assertFalse(unsorted.sort().sorted());

		FilterListModel<String> model = FilterListModel.builder()
						.items(items)
						.comparator(Text.collator())
						.build();
		model.selection().item().set(TWO);
		assertEquals(items.size(), model.items().size());
		assertEquals(items.size(), model.items().included().size());
		assertTrue(model.sort().sorted());
		assertEquals(SortOrder.ASCENDING, model.sort().order());
		model.sort().descending();
		assertTrue(model.sort().sorted());
		assertEquals(SortOrder.DESCENDING, model.sort().order());
		assertEquals(0, model.items().included().indexOf(TWO));
		assertEquals(THREE, model.items().included().get(1));
		assertEquals(TWO, model.selection().item().get());
		model.sort().ascending();
		assertEquals(SortOrder.ASCENDING, model.sort().order());
		assertEquals(2, model.items().included().indexOf(TWO));
		assertEquals(TWO, model.selection().item().get());
		model.sort().clear();
		assertFalse(model.sort().sorted());
		assertEquals(SortOrder.UNSORTED, model.sort().order());
		// back in the original order
		assertEquals(asList(ONE, TWO, THREE), model.items().included().get());
		model.items().refresh();
		assertEquals(0, model.items().included().indexOf(ONE));

		model.items().replace(TWO, FOUR);
		assertEquals(FOUR, model.items().included().get(1));
		assertEquals(FOUR, model.selection().item().get());

		model.items().included().predicate().set(string -> !string.startsWith("T"));
		assertEquals(2, model.items().included().size());
		assertEquals(1, model.items().excluded().size());
		assertTrue(model.items().included().contains(ONE));
		assertTrue(model.items().included().contains(FOUR));
		assertTrue(model.items().excluded().contains(THREE));
	}

	@Test
	void filterPredicate() {
		List<String> items = asList("apple", "banana", "cherry", "date", "elderberry");
		FilterListModel<String> model = FilterListModel.builder()
						.items(items).build();

		// Initially all included
		assertEquals(5, model.items().included().size());
		assertEquals(0, model.items().excluded().size());

		// Filter items containing 'e' - apple, cherry, date, elderberry
		model.items().included().predicate().set(s -> s.contains("e"));
		assertEquals(4, model.items().included().size());
		assertEquals(1, model.items().excluded().size()); // only banana
		assertTrue(model.items().included().contains("apple"));
		assertTrue(model.items().included().contains("cherry"));
		assertTrue(model.items().included().contains("date"));
		assertTrue(model.items().included().contains("elderberry"));

		// Chain filters - only items with 'e' and length > 5
		model.items().included().predicate().set(s -> s.contains("e") && s.length() > 5);
		assertEquals(2, model.items().included().size());
		assertTrue(model.items().included().contains("cherry"));
		assertTrue(model.items().included().contains("elderberry"));

		// Clear filter
		model.items().included().predicate().clear();
		assertEquals(5, model.items().included().size());
		assertEquals(0, model.items().excluded().size());
	}

	@Test
	void concurrentModification() throws Exception {
		List<String> items = new ArrayList<>(asList(ONE, TWO, THREE, FOUR));
		FilterListModel<String> model = FilterListModel.<String>builder()
						.items(() -> new ArrayList<>(items))
						.build();

		CountDownLatch latch = new CountDownLatch(2);
		AtomicBoolean error = new AtomicBoolean(false);

		// Thread 1: Continuously filter
		Thread filterThread = new Thread(() -> {
			try {
				for (int i = 0; i < 100; i++) {
					if (i % 2 == 0) {
						model.items().included().predicate().set(s -> s.length() > 3);
					}
					else {
						model.items().included().predicate().clear();
					}
					Thread.sleep(1);
				}
			}
			catch (Exception e) {
				error.set(true);
			}
			finally {
				latch.countDown();
			}
		});

		// Thread 2: Continuously modify selection
		Thread selectionThread = new Thread(() -> {
			try {
				for (int i = 0; i < 100; i++) {
					int size = model.items().included().size();
					if (size > 0) {
						int index = i % size;
						model.selection().index().set(index);
					}
					Thread.sleep(1);
				}
			}
			catch (Exception e) {
				error.set(true);
			}
			finally {
				latch.countDown();
			}
		});

		filterThread.start();
		selectionThread.start();

		assertTrue(latch.await(5, TimeUnit.SECONDS));
		assertFalse(error.get());
	}

	@Test
	void emptyModel() {
		FilterListModel<String> model = FilterListModel.builder()
						.<String>items()
						.build();

		assertEquals(0, model.items().size());
		assertEquals(0, model.items().included().size());
		assertEquals(0, model.items().excluded().size());

		// Operations on empty model should not throw
		model.items().included().predicate().set(s -> true);
		model.items().refresh();
		model.selection().clear();

		// Add items to empty model
		model.items().add(asList(ONE, TWO));
		assertEquals(2, model.items().included().size());
	}

	@Test
	void selectionPreservation() {
		List<String> items = asList(ONE, TWO, THREE, FOUR);
		FilterListModel<String> model = FilterListModel.builder()
						.items(items).build();

		// Select multiple items
		model.selection().indexes().set(asList(0, 2));
		assertTrue(model.selection().items().contains(ONE));
		assertTrue(model.selection().items().contains(THREE));

		// Filter - selection should be preserved for included items
		model.items().included().predicate().set(s -> !s.equals(TWO));
		assertTrue(model.selection().items().contains(ONE));
		assertTrue(model.selection().items().contains(THREE));

		// Clear filter - selection still preserved
		model.items().included().predicate().clear();
		assertTrue(model.selection().items().contains(ONE));
		assertTrue(model.selection().items().contains(THREE));
	}

	@Test
	void builderConfiguration() {
		// With predicate
		FilterListModel<String> filteredModel = FilterListModel.builder()
						.items(asList(ONE, TWO, THREE, FOUR))
						.included(s -> s.length() > 3)
						.build();
		assertEquals(2, filteredModel.items().included().size()); // THREE and FOUR
		assertEquals(2, filteredModel.items().excluded().size()); // ONE and TWO
	}

	@Test
	void sortingWithSelection() {
		List<String> items = asList("Charlie", "Alice", "Bob", "David");
		FilterListModel<String> model = FilterListModel.builder()
						.items(items)
						.comparator(String::compareTo)
						.build();

		// Select Bob
		model.selection().item().set("Bob");
		assertEquals("Bob", model.selection().item().get());

		// Sort ascending - Bob should still be selected
		model.sort().ascending();
		assertEquals("Bob", model.selection().item().get());
		assertEquals(1, model.items().included().indexOf("Bob"));

		// Sort descending - Bob should still be selected
		model.sort().descending();
		assertEquals("Bob", model.selection().item().get());
		assertEquals(2, model.items().included().indexOf("Bob"));

		// Clear sort - selection preserved
		model.sort().clear();
		assertEquals("Bob", model.selection().item().get());
	}

	@Test
	void restoringSelectionNotChanging() {
		FilterListModel<String> model = FilterListModel.builder()
						.items(asList(ONE, TWO, THREE, FOUR))
						.comparator(Text.collator())
						.build();
		model.selection().items().set(asList(THREE, TWO));
		AtomicInteger changing = new AtomicInteger();
		model.selection().changing().addListener(changing::incrementAndGet);
		//the selection following the items is not a change by request: the indexes of the selected items shifting,
		model.items().remove(FOUR);
		model.sort().descending();
		assertEquals(asList(TWO, THREE), model.selection().items().get());
		//or a selected item being removed
		model.items().remove(TWO);
		assertEquals(singletonList(THREE), model.selection().items().get());
		assertEquals(0, changing.get());
		model.selection().item().set(ONE);
		assertEquals(1, changing.get());
	}

	@Test
	void removeSelectedItem() {
		List<String> items = new ArrayList<>(asList(ONE, TWO, THREE));
		FilterListModel<String> model = FilterListModel.builder()
						.items(items).build();

		model.selection().items().set(asList(ONE, TWO));
		assertEquals(ONE, model.selection().item().get());

		// removing one of the selected items leaves the other selected
		model.items().remove(TWO);
		assertEquals(2, model.items().included().size());
		assertTrue(model.selection().present().is());
		assertEquals(asList(ONE), model.selection().items().get());

		// removing the last selected item clears the selection
		model.items().remove(ONE);
		assertFalse(model.selection().present().is());
		assertTrue(model.selection().items().get().isEmpty());
	}

	@Test
	void nestedChange() {
		//a listener changing the items again, those after it hearing the current ones alone
		FilterListModel<String> model = FilterListModel.builder()
						.items(asList(ONE, TWO, THREE))
						.build();
		model.items().refresh();
		model.items().included().addListener(() -> model.items().remove(THREE));
		List<List<String>> included = new ArrayList<>();
		model.items().included().addConsumer(included::add);
		model.items().remove(ONE);
		assertEquals(singletonList(singletonList(TWO)), included);

		FilterListModel<String> filtered = FilterListModel.builder()
						.items(asList(ONE, TWO, THREE))
						.build();
		filtered.items().refresh();
		filtered.items().excluded().addListener(() -> filtered.items().remove(THREE));
		List<Collection<String>> excluded = new ArrayList<>();
		filtered.items().excluded().addConsumer(excluded::add);
		filtered.items().included().predicate().set(ONE::equals);
		assertEquals(singletonList(singletonList(TWO)), excluded);
	}
}
