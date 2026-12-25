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
package is.codion.common.model.filter;

import is.codion.common.model.CancelException;
import is.codion.common.model.filter.FilterModel.IncludePredicate;
import is.codion.common.model.filter.FilterModel.IncludedItems;
import is.codion.common.model.filter.FilterModel.Items;
import is.codion.common.model.filter.FilterModel.Sort;
import is.codion.common.model.selection.MultiSelection;
import is.codion.common.reactive.event.Event;
import is.codion.common.reactive.observable.ChangeObserver;
import is.codion.common.reactive.observable.Observable;
import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.signal.Signal;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Test suite for DefaultFilterModelItems.
 * Tests filtering, sorting, refresh strategies, and basic operations.
 */
public class DefaultFilterModelItemsTest {

	private static final String ITEM_PREFIX = "item";
	private static final String EXCLUDED_PREFIX = "excluded";
	private static final String INCLUDED_PREFIX = "included";

	@Nested
	@DisplayName("Basic operations")
	class BasicOperationsTest {

		private Items<String> items;
		private TestInclude includePredicate;
		private TestMultiSelection selection;

		@BeforeEach
		void setUp() {
			includePredicate = new TestInclude();
			selection = new TestMultiSelection();

			items = Items.builder()
							.<String>selection(included -> selection)
							.sort(new TestSort())
							.included(includePredicate)
							.build();
		}

		@Test
		@DisplayName("Add single item to included")
		void add_singleItem_shouldAddToVisible() {
			items.add(ITEM_PREFIX + "1");

			assertEquals(1, items.size());
			assertEquals(1, items.included().size());
			assertEquals(0, items.excluded().size());
			assertTrue(items.contains(ITEM_PREFIX + "1"));
		}

		@Test
		@DisplayName("Add single item to excluded")
		void add_singleItem_shouldAddToExcluded() {
			includePredicate.setPredicate(item -> !item.startsWith(ITEM_PREFIX));
			items.add(ITEM_PREFIX + "1");

			assertEquals(1, items.size());
			assertEquals(0, items.included().size());
			assertEquals(1, items.excluded().size());
			assertTrue(items.contains(ITEM_PREFIX + "1"));
		}

		@Test
		@DisplayName("Add multiple items mixed inclusion")
		void add_multipleItems_shouldSplitByVisibility() {
			includePredicate.setPredicate(item -> item.startsWith(INCLUDED_PREFIX));
			List<String> itemsToAdd = asList(
							INCLUDED_PREFIX + "1",
							EXCLUDED_PREFIX + "1",
							INCLUDED_PREFIX + "2",
							EXCLUDED_PREFIX + "2"
			);

			items.add(itemsToAdd);

			assertEquals(4, items.size());
			assertEquals(2, items.included().size());
			assertEquals(2, items.excluded().size());
			assertTrue(items.included().contains(INCLUDED_PREFIX + "1"));
			assertTrue(items.included().contains(INCLUDED_PREFIX + "2"));
			assertTrue(items.excluded().contains(EXCLUDED_PREFIX + "1"));
			assertTrue(items.excluded().contains(EXCLUDED_PREFIX + "2"));
		}

		@Test
		@DisplayName("Remove single item from included")
		void remove_singleItem_shouldRemoveFromVisible() {
			items.add(ITEM_PREFIX + "1");
			items.remove(ITEM_PREFIX + "1");

			assertEquals(0, items.size());
			assertFalse(items.contains(ITEM_PREFIX + "1"));
		}

		@Test
		@DisplayName("Remove single item from excluded")
		void remove_singleItem_shouldRemoveFromExcluded() {
			includePredicate.setPredicate(item -> false);
			items.add(ITEM_PREFIX + "1");

			items.remove(ITEM_PREFIX + "1");

			assertEquals(0, items.size());
			assertFalse(items.contains(ITEM_PREFIX + "1"));
		}

		@Test
		@DisplayName("Remove by predicate")
		void removeByPredicate() {
			items.add(Arrays.asList("One", "Two", "Three", "Four", "Five"));
			items.included().predicate().set(item -> !item.startsWith("T"));
			items.remove(item -> item.length() == 3);
			assertEquals(3, items.size());
			assertEquals(1, items.excluded().size());
			assertEquals(2, items.included().size());
		}

		@Test
		@DisplayName("Replace item in included")
		void replace_itemInVisible_shouldUpdateInPlace() {
			items.add(ITEM_PREFIX + "1");

			items.replace(ITEM_PREFIX + "1", ITEM_PREFIX + "1_replaced");

			assertEquals(1, items.size());
			assertFalse(items.contains(ITEM_PREFIX + "1"));
			assertTrue(items.contains(ITEM_PREFIX + "1_replaced"));
		}

		@Test
		@DisplayName("Replace item moving from included to excluded")
		void replace_itemMovingToExcluded_shouldMoveCorrectly() {
			includePredicate.setPredicate(item -> !item.contains("replaced"));
			items.add(ITEM_PREFIX + "1");

			items.replace(ITEM_PREFIX + "1", ITEM_PREFIX + "1_replaced");

			assertEquals(1, items.size());
			assertEquals(0, items.included().size());
			assertEquals(1, items.excluded().size());
			assertTrue(items.excluded().contains(ITEM_PREFIX + "1_replaced"));
		}

		@Test
		@DisplayName("Replace moving an included item to excluded fires a structural delete (F1)")
		void replace_itemMovingToExcluded_firesDeleted() {
			RangeRecorder recorder = new RangeRecorder();
			TestInclude include = new TestInclude();
			Items<String> model = Items.builder()
							.<String>selection(included -> new TestMultiSelection())
							.sort(new TestSort())
							.included(include)
							.listener(recorder)
							.build();
			model.add(asList("a", "b", "c")); // all included, at 0, 1, 2
			//once replaced, "b" -> "b_x" no longer passes the include predicate
			include.setPredicate(item -> !item.equals("b_x"));
			recorder.clear();

			model.replace("b", "b_x");

			//the row at index 1 must be reported deleted so the table row count stays in sync
			assertEquals(1, recorder.deleted.size());
			assertArrayEquals(new int[] {1, 1}, recorder.deleted.get(0));
			assertTrue(model.excluded().contains("b_x"));
			assertEquals(2, model.included().size());
		}

		@Test
		@DisplayName("Adding N items fires an inclusive inserted range (F2)")
		void add_firesInclusiveInsertedRange() {
			RangeRecorder recorder = new RangeRecorder();
			Items<String> model = Items.builder()
							.<String>selection(included -> new TestMultiSelection())
							.sort(new TestSort())
							.included(new TestInclude())
							.listener(recorder)
							.build();

			model.add(asList("a", "b", "c")); // 3 items at 0, 1, 2

			//the inclusive range for 3 items starting at 0 is [0, 2], not [0, 3]
			assertEquals(1, recorder.inserted.size());
			assertArrayEquals(new int[] {0, 2}, recorder.inserted.get(0));
		}

		@Test
		@DisplayName("Removing items fires one inclusive deleted range per adjacent run, once the run is gone")
		void remove_firesOneDeletedRangePerAdjacentRun() {
			RangeRecorder recorder = new RangeRecorder();
			Items<String> model = Items.builder()
							.<String>selection(included -> new TestMultiSelection())
							.sort(new TestSort())
							.included(new TestInclude())
							.listener(recorder)
							.build();
			model.add(asList("a", "b", "c", "d", "e", "f", "g"));
			List<Integer> sizes = new ArrayList<>();
			recorder.onDeleted = () -> sizes.add(model.included().size());

			model.remove(asList("a", "b", "d", "f", "g"));

			assertEquals(3, recorder.deleted.size());
			assertArrayEquals(new int[] {5, 6}, recorder.deleted.get(0));
			assertArrayEquals(new int[] {3, 3}, recorder.deleted.get(1));
			assertArrayEquals(new int[] {0, 1}, recorder.deleted.get(2));
			//a listener must find the model without the run reported, and with the ones below it still there
			assertEquals(asList(5, 4, 2), sizes);
			assertEquals(asList("c", "e"), model.included().get());
		}

		@Test
		@DisplayName("Clear all items")
		void clear_shouldRemoveAll() {
			items.add(asList("a", "b", "c"));
			includePredicate.setPredicate(item -> false);
			items.add(asList("d", "e", "f")); // These go to excluded

			items.clear();

			assertEquals(0, items.size());
			assertEquals(0, items.included().size());
			assertEquals(0, items.excluded().size());
		}

		@Test
		@DisplayName("Get returns unmodifiable collection")
		void get_shouldReturnUnmodifiableCollection() {
			items.add(asList("a", "b", "c"));

			Collection<String> allItems = items.get();

			assertThrows(UnsupportedOperationException.class, () -> allItems.add("d"));
			assertThrows(UnsupportedOperationException.class, () -> allItems.remove("a"));
		}

		@Test
		@DisplayName("Null item handling")
		void nullItem_shouldThrowException() {
			assertThrows(NullPointerException.class, () -> items.add((String) null));
			assertThrows(NullPointerException.class, () -> items.remove((String) null));
			assertThrows(NullPointerException.class, () -> items.replace(null, "replacement"));
			assertThrows(NullPointerException.class, () -> items.replace("item", null));
		}

		@Test
		@DisplayName("Null collection handling")
		void nullCollection_shouldThrowException() {
			assertThrows(NullPointerException.class, () -> items.add((Collection<String>) null));
			assertThrows(NullPointerException.class, () -> items.remove((Collection<String>) null));
			assertThrows(NullPointerException.class, () -> items.set(null));
		}
	}

	@Nested
	@DisplayName("Filtering operations")
	class FilteringOperationsTest {

		private Items<String> items;
		private TestInclude includePredicate;

		@BeforeEach
		void setUp() {
			includePredicate = new TestInclude();
			TestMultiSelection selection = new TestMultiSelection();

			items = Items.builder()
							.<String>selection(included -> selection)
							.sort(new TestSort())
							.included(includePredicate)
							.build();
		}

		@Test
		@DisplayName("Filter moves items from included to excluded")
		void filter_movesItemsToExcluded() {
			items.add(asList("keep1", "filter1", "keep2", "filter2"));
			includePredicate.setPredicate(item -> item.startsWith("keep"));

			items.filter();

			assertEquals(4, items.size());
			assertEquals(2, items.included().size());
			assertEquals(2, items.excluded().size());
			assertTrue(items.included().contains("keep1"));
			assertTrue(items.included().contains("keep2"));
			assertTrue(items.excluded().contains("filter1"));
			assertTrue(items.excluded().contains("filter2"));
		}

		@Test
		@DisplayName("Filter moves items from excluded to included")
		void filter_movesItemsToVisible() {
			includePredicate.setPredicate(item -> false);
			items.add(asList("item1", "item2", "item3"));
			assertEquals(3, items.excluded().size());

			includePredicate.setPredicate(item -> true);
			items.filter();

			assertEquals(3, items.included().size());
			assertEquals(0, items.excluded().size());
		}

		@Test
		@DisplayName("Filter keeps equal items")
		void filter_equalItems_shouldKeepAll() {
			// the same instance twice, and an equal one
			items.add(asList("a", "b", "a", new String("a")));
			includePredicate.setPredicate(item -> !item.equals("a"));
			items.filter();

			assertEquals(4, items.size());
			assertEquals(3, items.excluded().size());

			includePredicate.setPredicate(item -> true);
			items.filter();

			assertEquals(4, items.included().size());
			assertEquals(0, items.excluded().size());
		}

		@Test
		@DisplayName("Removing an item removes every equal occurrence, included and excluded")
		void remove_equalItems_shouldRemoveAll() {
			// the same instance twice, an equal one excluded
			String excludedA = new String("a");
			items.add(asList("a", "b", "a", "c", excludedA));
			includePredicate.setPredicate(item -> item != excludedA);
			items.filter();
			assertEquals(1, items.excluded().size());

			items.remove("a");
			assertEquals(asList("b", "c"), items.included().get());
			assertEquals(0, items.excluded().size());

			items.add(asList("b", "d"));
			items.remove(asList("b", "c"));
			assertEquals(singletonList("d"), items.included().get());
		}

		@Test
		@DisplayName("Removing by index removes that occurrence only")
		void removeIndex_equalItems_shouldRemoveOne() {
			items.add(asList("a", "b", "a"));
			items.included().remove(2);
			assertEquals(asList("a", "b"), items.included().get());
		}

		@Test
		@DisplayName("Replacing an item replaces every equal occurrence, included and excluded")
		void replace_equalItems_shouldReplaceAll() {
			String excludedA = new String("a");
			items.add(asList("a", "b", "a", excludedA));
			includePredicate.setPredicate(item -> item != excludedA);
			items.filter();

			String replacement = "x";
			items.replace("a", replacement);
			//the excluded one included, its replacement passing the predicate, at its position
			assertEquals(asList(replacement, "b", replacement, replacement), items.included().get());
			assertEquals(0, items.excluded().size());
			assertFalse(items.contains("a"));
		}

		@Test
		@DisplayName("Filter with sorting applied")
		void filter_withSorting_shouldSortVisible() {
			TestSort sort = new TestSort();
			sort.setComparator(Comparator.reverseOrder());

			items = Items.builder()
							.<String>selection(included -> new TestMultiSelection())
							.sort(sort)
							.included(includePredicate)
							.build();

			items.add(asList("a", "b", "c", "d"));

			includePredicate.setPredicate(item -> item.compareTo("c") <= 0);
			items.filter();

			List<String> included = items.included().get();
			assertEquals(asList("c", "b", "a"), included);
		}
	}

	@Nested
	@DisplayName("Refresh")
	class RefreshTest {

		private final List<String> source = new ArrayList<>();

		private Items<String> items;

		@BeforeEach
		void setUp() {
			items = Items.builder()
							.<String>selection(included -> new TestMultiSelection())
							.sort(new TestSort())
							.items(() -> new ArrayList<>(source))
							.build();
			//refresh synchronously, so each refresh has landed by the time the assertions run
			items.refresher().async().set(false);
		}

		@Test
		@DisplayName("Clear refresh strategy replaces all items")
		void refresh_clearStrategy_replacesAll() {
			items.add(asList("old1", "old2", "old3"));

			source.addAll(asList("new1", "new2", "new3", "new4"));
			items.refresh();

			assertEquals(4, items.size());
			assertTrue(items.contains("new1"));
			assertTrue(items.contains("new2"));
			assertTrue(items.contains("new3"));
			assertTrue(items.contains("new4"));
			assertFalse(items.contains("old1"));
			assertFalse(items.contains("old2"));
			assertFalse(items.contains("old3"));
		}

		@Test
		@DisplayName("Refresh with callback")
		void refresh_withCallback_shouldNotifyResult() {
			source.addAll(asList("a", "b", "c"));

			CountDownLatch latch = new CountDownLatch(1);
			List<String> result = new ArrayList<>();

			items.refresh(refreshedItems -> {
				result.addAll(refreshedItems);
				latch.countDown();
			});

			try {
				assertTrue(latch.await(1, TimeUnit.SECONDS));
				assertEquals(asList("a", "b", "c"), result);
			}
			catch (InterruptedException e) {
				fail("Refresh callback was not called");
			}
		}
	}

	@Nested
	@DisplayName("Sorting operations")
	class SortingOperationsTest {

		private Items<String> items;
		private TestSort sort;

		@BeforeEach
		void setUp() {
			sort = new TestSort();

			items = Items.builder()
							.<String>selection(included -> new TestMultiSelection())
							.sort(sort)
							.build();
		}

		@Test
		@DisplayName("Sort included items on add")
		void add_withSorting_shouldSortVisible() {
			sort.setComparator(Comparator.naturalOrder());
			items.add(asList("c", "a", "b"));

			assertEquals(asList("a", "b", "c"), items.included().get());
		}

		@Test
		@DisplayName("Manual sort")
		void sort_manually_shouldSort() {
			items.add(asList("c", "a", "b"));

			sort.setComparator(Comparator.naturalOrder());
			items.included().sort();

			assertEquals(asList("a", "b", "c"), items.included().get());
		}

		@Test
		@DisplayName("Disable sorting")
		void sort_disabled_maintainsInsertionOrder() {
			sort.setSorted(false);
			items.add(asList("c", "a", "b"));

			assertEquals(asList("c", "a", "b"), items.included().get());
		}
	}

	@Nested
	@DisplayName("Visible items operations")
	class IncludedItemsOperationsTest {

		private Items<String> items;
		private IncludedItems<String> included;

		@BeforeEach
		void setUp() {
			items = Items.builder()
							.<String>selection(v -> new TestMultiSelection())
							.sort(new TestSort())
							.build();

			included = items.included();
		}

		@Test
		@DisplayName("Add at specific index")
		void add_atIndex_shouldInsertCorrectly() {
			items.add(asList("a", "c"));
			included.add(1, "b");

			assertEquals(asList("a", "b", "c"), included.get());
			assertEquals(1, included.indexOf("b"));
		}

		@Test
		@DisplayName("Set at specific index")
		void set_atIndex_shouldReplace() {
			items.add(asList("a", "b", "c"));
			included.set(1, "B");

			assertEquals(asList("a", "B", "c"), included.get());
		}

		@Test
		@DisplayName("Remove at specific index")
		void remove_atIndex_shouldRemove() {
			items.add(asList("a", "b", "c"));

			String removed = included.remove(1);

			assertEquals("b", removed);
			assertEquals(asList("a", "c"), included.get());
		}

		@Test
		@DisplayName("Get at specific index")
		void get_atIndex_shouldReturnItem() {
			items.add(asList("a", "b", "c"));

			assertEquals("a", included.get(0));
			assertEquals("b", included.get(1));
			assertEquals("c", included.get(2));
		}

		@Test
		@DisplayName("get() returns a stable snapshot, unaffected by a later mutation")
		void get_returnsStableSnapshot() {
			items.add(asList("a", "b", "c"));

			List<String> snapshot = included.get();
			assertEquals(asList("a", "b", "c"), snapshot);

			//set() clears and repopulates the backing list in place, the refresh path. A live view would
			//reflect that mutation, and race it when the refresh runs off the reading thread; a snapshot does not
			items.set(asList("x", "y"));

			assertEquals(asList("a", "b", "c"), snapshot);
			assertEquals(asList("x", "y"), included.get());
		}

		@Test
		@DisplayName("Index bounds checking")
		void indexOperations_boundsChecking() {
			items.add(asList("a", "b", "c"));

			assertThrows(IndexOutOfBoundsException.class, () -> included.get(-1));
			assertThrows(IndexOutOfBoundsException.class, () -> included.get(3));
			assertThrows(IndexOutOfBoundsException.class, () -> included.remove(-1));
			assertThrows(IndexOutOfBoundsException.class, () -> included.set(3, "d"));
		}
	}

	@Nested
	@DisplayName("Validation")
	class ValidationTest {

		@Test
		@DisplayName("Validator rejects invalid items")
		void validator_rejectsInvalid() {
			Predicate<String> validator = item -> !item.contains("invalid");

			Items<String> items = Items.builder()
							.<String>selection(included -> new TestMultiSelection())
							.sort(new TestSort())
							.validator(validator)
							.build();

			items.add("valid");
			assertEquals(1, items.size());

			assertThrows(IllegalArgumentException.class, () -> items.add("invalid_item"));
			assertEquals(1, items.size());
		}

		@Test
		@DisplayName("Default validator accepts all")
		void defaultValidator_acceptsAll() {
			Items<String> items = Items.builder()
							.<String>selection(included -> new TestMultiSelection())
							.sort(new TestSort())
							.build();

			// Should accept any non-null string
			items.add("anything");
			items.add("123456789012345678901234567890");
			items.add("");

			assertEquals(3, items.size());
		}
	}

	@Nested
	@DisplayName("Order")
	class OrderTest {

		private final ObservableSort sort = new ObservableSort();

		private Items<String> items;

		@BeforeEach
		void setUp() {
			items = Items.builder()
							.<String>selection(included -> new TestMultiSelection())
							.sort(sort)
							.build();
			items.set(asList("a", "b", "c", "d", "e"));
		}

		@Test
		@DisplayName("Filtering keeps the order")
		void filter_shouldKeepOrder() {
			items.included().predicate().set(item -> item.equals("b") || item.equals("d"));
			assertEquals(asList("b", "d"), items.included().get());
			items.included().predicate().clear();
			assertEquals(asList("a", "b", "c", "d", "e"), items.included().get());
			items.included().predicate().set(item -> !item.equals("a"));
			items.included().predicate().clear();
			assertEquals(asList("a", "b", "c", "d", "e"), items.included().get());
		}

		@Test
		@DisplayName("Clearing the sort restores the order")
		void sortCleared_shouldRestoreOrder() {
			sort.comparator(Comparator.reverseOrder());
			assertEquals(asList("e", "d", "c", "b", "a"), items.included().get());
			sort.comparator(null);
			assertEquals(asList("a", "b", "c", "d", "e"), items.included().get());
		}

		@Test
		@DisplayName("All items in order, included and excluded alike")
		void get_shouldKeepOrder() {
			items.included().predicate().set(item -> !item.equals("b"));
			assertEquals(asList("a", "b", "c", "d", "e"), new ArrayList<>(items.get()));
			assertEquals(singletonList("b"), new ArrayList<>(items.excluded().get()));
		}

		@Test
		@DisplayName("A replaced excluded item keeps its place")
		void replaceExcluded_shouldKeepPlace() {
			items.included().predicate().set(item -> !item.equals("b"));
			items.replace("b", "x");
			assertEquals(asList("a", "x", "c", "d", "e"), items.included().get());
		}

		@Test
		@DisplayName("An inserted item takes its place before the item at the index")
		void insert_shouldTakePlace() {
			items.included().predicate().set(item -> !item.equals("b"));
			items.included().add(1, "x");
			assertEquals(asList("a", "x", "c", "d", "e"), items.included().get());
			items.included().predicate().clear();
			assertEquals(asList("a", "b", "x", "c", "d", "e"), items.included().get());
		}

		@Test
		@DisplayName("Removing by index removes from the order")
		void removeIndex_shouldRemoveFromOrder() {
			items.included().predicate().set(item -> !item.equals("b"));
			items.included().remove(0);
			items.included().remove(1, 3);
			items.included().predicate().clear();
			assertEquals(asList("b", "c"), items.included().get());
		}

		@Test
		@DisplayName("Removing by predicate removes equal items")
		void removePredicate_shouldRemoveEqualItems() {
			String equal = new String("a");
			items.set(asList("a", "b", "a", equal));
			items.included().predicate().set(item -> item != equal);
			assertEquals(1, items.excluded().size());
			items.remove(item -> item.equals("a"));
			assertEquals(singletonList("b"), new ArrayList<>(items.get()));
			assertEquals(0, items.excluded().size());
		}
	}

	@Nested
	@DisplayName("Concurrent access")
	class ConcurrentAccessTest {

		private static final int THREAD_COUNT = 10;
		private static final int OPERATIONS_PER_THREAD = 100;

		private Items<String> items;
		private ExecutorService executor;

		@BeforeEach
		void setUp() {
			items = Items.builder()
							.<String>selection(included -> new TestMultiSelection())
							.sort(new TestSort())
							.build();
			executor = Executors.newFixedThreadPool(THREAD_COUNT);
		}

		@Test
		@DisplayName("Concurrent adds are thread-safe")
		void concurrentAdds_threadSafe() throws InterruptedException {
			CountDownLatch startLatch = new CountDownLatch(1);
			CountDownLatch doneLatch = new CountDownLatch(THREAD_COUNT);

			for (int i = 0; i < THREAD_COUNT; i++) {
				final int threadId = i;
				executor.submit(() -> {
					try {
						startLatch.await();
						for (int j = 0; j < OPERATIONS_PER_THREAD; j++) {
							items.add("thread" + threadId + "_item" + j);
						}
					}
					catch (InterruptedException e) {
						Thread.currentThread().interrupt();
					}
					finally {
						doneLatch.countDown();
					}
				});
			}

			startLatch.countDown();
			assertTrue(doneLatch.await(5, TimeUnit.SECONDS));

			assertEquals(THREAD_COUNT * OPERATIONS_PER_THREAD, items.size());
		}
	}

	// Test implementations

	private static final class RangeRecorder implements IncludedItems.ItemsListener {

		private final List<int[]> inserted = new ArrayList<>();
		private final List<int[]> updated = new ArrayList<>();
		private final List<int[]> deleted = new ArrayList<>();

		private Runnable onDeleted = () -> {};

		@Override
		public void inserted(int firstIndex, int lastIndex) {
			inserted.add(new int[] {firstIndex, lastIndex});
		}

		@Override
		public void updated(int firstIndex, int lastIndex) {
			updated.add(new int[] {firstIndex, lastIndex});
		}

		@Override
		public void deleted(int firstIndex, int lastIndex) {
			deleted.add(new int[] {firstIndex, lastIndex});
			onDeleted.run();
		}

		private void clear() {
			inserted.clear();
			updated.clear();
			deleted.clear();
		}
	}

	@Test
	@DisplayName("An items mutation does not terminate a group its caller opened")
	void itemsMutationPreservesTheCallersAdjustingGroup() {
		List<MultiSelection<String>> holder = new ArrayList<>(1);
		Items<String> model = Items.builder()
						.<String>selection(included -> {
							MultiSelection<String> selection = MultiSelection.multiSelection(included);
							holder.add(selection);

							return selection;
						})
						.sort(new TestSort())
						.included(new TestInclude())
						.build();
		MultiSelection<String> selection = holder.get(0);
		model.add(asList("a", "b", "c"));
		selection.index().set(1);

		List<String> notifiedItems = new ArrayList<>();
		selection.item().addConsumer(notifiedItems::add);

		//a caller grouping around an items mutation, the mutation groups internally as well
		selection.grouping().set(true);
		model.included().add(0, "z");
		assertTrue(selection.grouping().is(), "the caller's group was terminated by the mutation");
		assertTrue(notifiedItems.isEmpty(), "the group notified while still open");
		selection.grouping().set(false);

		assertEquals("b", selection.item().get());
	}

	@Test
	@DisplayName("The selection is preserved by item across indexed insertion and removal")
	void selectionPreservedAcrossIndexedMutations() {
		List<MultiSelection<String>> holder = new ArrayList<>(1);
		Items<String> model = Items.builder()
						.<String>selection(included -> {
							MultiSelection<String> selection = MultiSelection.multiSelection(included);
							holder.add(selection);

							return selection;
						})
						.sort(new TestSort())
						.included(new TestInclude())
						.build();
		MultiSelection<String> selection = holder.get(0);

		model.add(asList("b", "c", "d"));
		selection.index().set(1);
		assertEquals("c", selection.item().get());

		//inserting before the selection shifts its index, the selected item must not change
		model.included().add(0, "a");
		assertEquals("c", selection.item().get());
		assertEquals(2, selection.index().get());

		//removing before the selection shifts it back
		model.included().remove(0);
		assertEquals("c", selection.item().get());
		assertEquals(1, selection.index().get());

		//removing by item likewise
		model.remove("b");
		assertEquals("c", selection.item().get());
		assertEquals(0, selection.index().get());

		//removing the selected item drops it from the selection, it no longer has an index
		model.remove("c");
		assertFalse(selection.present().is());
	}

	@Test
	void selectionNotifiesReplacedInstancesOnRefresh() {
		// rows equal by key only, as entities are, refreshed into fresher instances with new contents
		AtomicInteger version = new AtomicInteger();
		AtomicBoolean fresh = new AtomicBoolean(true);
		List<Versioned> fixed = asList(new Versioned("a", 0), new Versioned("b", 0), new Versioned("c", 0));
		AtomicReference<MultiSelection<Versioned>> selection = new AtomicReference<>();
		Items<Versioned> items = Items.builder()
						.<Versioned>selection(included -> selection.updateAndGet(current -> MultiSelection.multiSelection(included)))
						.sort(new VersionedSort())
						.items(() -> fresh.get() ? asList(new Versioned("a", version.get()),
										new Versioned("b", version.get()), new Versioned("c", version.get())) : fixed)
						.build();
		items.refresh();
		selection.get().items().set(asList(new Versioned("b", 0), new Versioned("c", 0)));
		AtomicInteger item = new AtomicInteger();
		AtomicInteger selectedItems = new AtomicInteger();
		AtomicInteger index = new AtomicInteger();
		AtomicInteger indexes = new AtomicInteger();
		AtomicInteger present = new AtomicInteger();
		selection.get().item().addListener(item::incrementAndGet);
		selection.get().items().addListener(selectedItems::incrementAndGet);
		selection.get().index().addListener(index::incrementAndGet);
		selection.get().indexes().addListener(indexes::incrementAndGet);
		selection.get().present().addListener(present::incrementAndGet);

		version.set(1);
		items.refresh();
		// the same rows, fresher instances: item()/items() notify once, index()/indexes()/empty() not at all
		assertEquals(1, item.get());
		assertEquals(1, selectedItems.get());
		assertEquals(0, index.get());
		assertEquals(0, indexes.get());
		assertEquals(0, present.get());
		assertEquals(1, selection.get().item().get().version);
		assertEquals(asList(1, 2), selection.get().indexes().get());

		// the same instances again: nothing changed, nothing notifies
		fresh.set(false);
		items.refresh();
		item.set(0);
		selectedItems.set(0);
		items.refresh();
		assertEquals(0, item.get());
		assertEquals(0, selectedItems.get());
		assertEquals(0, index.get());
		assertEquals(0, indexes.get());
		assertEquals(0, present.get());
	}

	@Test
	void replaceKeepsSelectedItemSelectedAsReplacement() {
		AtomicReference<MultiSelection<Versioned>> selection = new AtomicReference<>();
		Items<Versioned> items = Items.builder()
						.<Versioned>selection(included -> selection.updateAndGet(current -> MultiSelection.multiSelection(included)))
						.sort(new VersionedSort())
						.build();
		Versioned b = new Versioned("b", 0);
		items.add(asList(new Versioned("a", 0), b, new Versioned("c", 0)));
		selection.get().item().set(b);
		AtomicInteger item = new AtomicInteger();
		AtomicInteger index = new AtomicInteger();
		selection.get().item().addListener(item::incrementAndGet);
		selection.get().index().addListener(index::incrementAndGet);

		// the same item by equals(), a new instance: item() notifies, index() does not, the replacement is selected
		Versioned fresher = new Versioned("b", 1);
		items.replace(b, fresher);
		assertEquals(1, item.get());
		assertEquals(0, index.get());
		assertSame(fresher, selection.get().item().get());
		assertEquals(singletonList(1), selection.get().indexes().get());

		// a replacement under another key, as an updated primary key: the selection follows it, here past c by the sort
		Versioned renamed = new Versioned("d", 1);
		items.replace(fresher, renamed);
		assertSame(renamed, selection.get().item().get());
		assertEquals(singletonList(2), selection.get().indexes().get());
	}

	@Test
	void replaceIntoExcludedDropsFromSelection() {
		AtomicReference<MultiSelection<Versioned>> selection = new AtomicReference<>();
		Items<Versioned> items = Items.builder()
						.<Versioned>selection(included -> selection.updateAndGet(current -> MultiSelection.multiSelection(included)))
						.sort(new VersionedSort())
						.build();
		items.included().predicate().set(row -> row.version == 0);
		Versioned b = new Versioned("b", 0);
		items.add(asList(new Versioned("a", 0), b, new Versioned("c", 0)));
		selection.get().item().set(b);

		// the replacement is filtered out: the selection is dropped, not left pointing at the row after it
		items.replace(b, new Versioned("b", 1));
		assertEquals(asList(new Versioned("a", 0), new Versioned("c", 0)), items.included().get());
		assertFalse(selection.get().present().is());
		assertTrue(selection.get().indexes().get().isEmpty());
	}

	@Test
	void notifiesWhenSelectionListenerThrows() {
		AtomicReference<MultiSelection<Versioned>> selection = new AtomicReference<>();
		Items<Versioned> items = Items.builder()
						.<Versioned>selection(included -> selection.updateAndGet(current -> MultiSelection.multiSelection(included)))
						.sort(new VersionedSort())
						.build();
		items.included().predicate().set(row -> row.version == 0);
		Versioned b = new Versioned("b", 0);
		Versioned excluded = new Versioned("d", 1);
		items.add(asList(new Versioned("a", 0), b, new Versioned("c", 0), excluded));
		selection.get().item().set(b);
		AtomicInteger includedChanged = new AtomicInteger();
		AtomicInteger excludedChanged = new AtomicInteger();
		items.included().addListener(includedChanged::incrementAndGet);
		items.excluded().addListener(excludedChanged::incrementAndGet);
		// vetoing the selection change following the removal, as an editor with unsaved changes does
		selection.get().item().addListener(() -> {
			throw new CancelException();
		});

		assertThrows(CancelException.class, () -> items.remove(asList(b, excluded)));
		// the removal has been made, and is notified regardless
		assertEquals(asList(new Versioned("a", 0), new Versioned("c", 0)), items.included().get());
		assertTrue(items.excluded().get().isEmpty());
		assertEquals(1, includedChanged.get());
		assertEquals(1, excludedChanged.get());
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

	private static final class VersionedSort implements Sort<Versioned> {

		@Override
		public int compare(Versioned first, Versioned second) {
			return first.key.compareTo(second.key);
		}

		@Override
		public boolean sorted() {
			return true;
		}

		@Override
		public Observer<Boolean> observer() {
			return Signal.signal();
		}
	}

	private static class TestInclude implements IncludePredicate<String> {
		private final Value<Predicate<String>> predicate = Value.nullable(item -> true);

		void setPredicate(Predicate<String> newPredicate) {
			predicate.set(newPredicate);
		}

		@Override
		public boolean test(String item) {
			Predicate<String> current = predicate.get();
			return current != null && current.test(item);
		}

		@Override
		public void set(Predicate<String> value) {
			predicate.set(value);
		}

		@Override
		public void clear() {
			predicate.clear();
		}

		@Override
		public Predicate<String> get() {
			return predicate.get();
		}

		@Override
		public boolean addListener(Runnable listener) {
			return predicate.addListener(listener);
		}

		@Override
		public boolean addConsumer(Consumer<? super Predicate<String>> consumer) {
			return predicate.addConsumer(consumer);
		}

		@Override
		public boolean addWeakListener(Runnable listener) {
			return predicate.addWeakListener(listener);
		}

		@Override
		public boolean addWeakConsumer(Consumer<? super Predicate<String>> consumer) {
			return predicate.addWeakConsumer(consumer);
		}

		@Override
		public boolean removeListener(Runnable listener) {
			return predicate.removeListener(listener);
		}

		@Override
		public boolean removeConsumer(Consumer<? super Predicate<String>> consumer) {
			return predicate.removeConsumer(consumer);
		}

		@Override
		public boolean removeWeakListener(Runnable listener) {
			return predicate.removeWeakListener(listener);
		}

		@Override
		public boolean removeWeakConsumer(Consumer<? super Predicate<String>> consumer) {
			return predicate.removeWeakConsumer(consumer);
		}

		@Override
		public void update(UnaryOperator<Predicate<String>> updateFunction) {
			predicate.update(updateFunction);
		}

		@Override
		public void validate(Predicate<String> value) {
			predicate.validate(value);
		}

		@Override
		public Locked locked() {
			return predicate.locked();
		}

		@Override
		public ChangeObserver<Predicate<String>> changed() {
			return predicate.changed();
		}

		@Override
		public boolean addValidator(Validator<? super Predicate<String>> validator) {
			return predicate.addValidator(validator);
		}

		@Override
		public boolean removeValidator(Validator<? super Predicate<String>> validator) {
			return predicate.removeValidator(validator);
		}

		@Override
		public Observable<Predicate<String>> observable() {
			return predicate.observable();
		}

		@Override
		public Observer<Predicate<String>> observer() {
			return predicate.observer();
		}

		@Override
		public void link(Value<Predicate<String>> originalValue) {
			predicate.link(originalValue);
		}

		@Override
		public void unlink(Value<Predicate<String>> originalValue) {
			predicate.unlink(originalValue);
		}

		@Override
		public void link(Observable<Predicate<String>> observable) {
			predicate.link(observable);
		}

		@Override
		public void unlink(Observable<Predicate<String>> observable) {
			predicate.unlink(observable);
		}

		@Override
		public boolean isNullable() {
			return predicate.isNullable();
		}
	}

	private static final class ObservableSort implements Sort<String> {

		private final Signal<Boolean> signal = Signal.signal();

		private Comparator<String> comparator;

		void comparator(Comparator<String> comparator) {
			this.comparator = comparator;
			signal.accept(sorted());
		}

		@Override
		public int compare(String item, String other) {
			return comparator == null ? 0 : comparator.compare(item, other);
		}

		@Override
		public boolean sorted() {
			return comparator != null;
		}

		@Override
		public Observer<Boolean> observer() {
			return signal.observer();
		}
	}

	private static class TestSort implements Sort<String> {
		private Comparator<String> comparator = null;
		private boolean sorted = true;
		private final List<Runnable> listeners = new ArrayList<>();

		void setComparator(Comparator<String> comparator) {
			this.comparator = comparator;
			listeners.forEach(Runnable::run);
		}

		void setSorted(boolean sorted) {
			this.sorted = sorted;
		}

		@Override
		public int compare(String o1, String o2) {
			if (comparator != null) {
				return comparator.compare(o1, o2);
			}
			return 0;
		}

		@Override
		public boolean sorted() {
			return sorted && comparator != null;
		}

		@Override
		public Observer<Boolean> observer() {
			return Signal.signal();
		}
	}

	private static class TestMultiSelection implements MultiSelection<String> {
		private final Value<List<String>> selectedItems = Value.nonNull(new ArrayList<String>());
		private final Event adjusting = Event.event();
		private final State singleSelection = State.state();
		private final Grouping grouping = new DefaultGrouping();

		@Override
		public ObservableState present() {
			return State.state(!selectedItems.get().isEmpty());
		}

		@Override
		public ObservableState empty() {
			return present().not();
		}

		@Override
		public Sensor changing() {
			return selectedItems.observer();
		}

		@Override
		public Sensor adjusting() {
			return adjusting.sensor();
		}

		@Override
		public Value<String> item() {
			return Value.nullable(selectedItems.get().isEmpty() ? null : selectedItems.get().get(0));
		}

		@Override
		public void clear() {
			selectedItems.set(new ArrayList<>());
		}

		@Override
		public ObservableState multiple() {
			return State.state(selectedItems.get().size() > 1);
		}

		@Override
		public ObservableState single() {
			return State.state(selectedItems.get().size() == 1);
		}

		@Override
		public State singleSelection() {
			return singleSelection;
		}

		@Override
		public Value<Integer> index() {
			return Value.nonNull(selectedItems.get().isEmpty() ? -1 : 0);
		}

		@Override
		public Indexes indexes() {
			// Simplified implementation for tests
			return new TestIndexes();
		}

		@Override
		public Items<String> items() {
			return new TestItems();
		}

		@Override
		public void selectAll() {}

		@Override
		public int count() {
			return selectedItems.get().size();
		}

		@Override
		public Grouping grouping() {
			return grouping;
		}

		private static final class DefaultGrouping implements Grouping {

			private boolean grouping = false;

			@Override
			public void set(boolean grouping) {
				this.grouping = grouping;
			}

			@Override
			public boolean is() {
				return grouping;
			}
		}

		private static class TestIndexes implements Indexes {
			private final Value<List<Integer>> indexes = Value.nonNull(new ArrayList<Integer>());

			@Override
			public List<Integer> get() {
				return indexes.getOrThrow();
			}

			@Override
			public void set(List<Integer> indexList) {
				indexes.set(indexList);
			}

			@Override
			public void clear() {
				indexes.clear();
			}

			@Override
			public void add(int index) {}

			@Override
			public void remove(int index) {}

			@Override
			public void add(Collection<Integer> indexList) {}

			@Override
			public void remove(Collection<Integer> indexList) {}

			@Override
			public boolean contains(int index) {
				return false;
			}

			@Override
			public void increment() {}

			@Override
			public void decrement() {}

			@Override
			public boolean addListener(Runnable listener) {
				return indexes.addListener(listener);
			}

			@Override
			public boolean addConsumer(Consumer<? super List<Integer>> consumer) {
				return indexes.addConsumer(consumer);
			}

			@Override
			public boolean addWeakListener(Runnable listener) {
				return indexes.addWeakListener(listener);
			}

			@Override
			public boolean addWeakConsumer(Consumer<? super List<Integer>> consumer) {
				return indexes.addWeakConsumer(consumer);
			}

			@Override
			public boolean removeListener(Runnable listener) {
				return indexes.removeListener(listener);
			}

			@Override
			public boolean removeConsumer(Consumer<? super List<Integer>> consumer) {
				return indexes.removeConsumer(consumer);
			}

			@Override
			public boolean removeWeakListener(Runnable listener) {
				return indexes.removeWeakListener(listener);
			}

			@Override
			public boolean removeWeakConsumer(Consumer<? super List<Integer>> consumer) {
				return indexes.removeWeakConsumer(consumer);
			}

			@Override
			public void update(UnaryOperator<List<Integer>> updateFunction) {
				indexes.update(updateFunction);
			}

			@Override
			public void validate(List<Integer> value) {
				indexes.validate(value);
			}

			@Override
			public Locked locked() {
				return indexes.locked();
			}

			@Override
			public ChangeObserver<List<Integer>> changed() {
				return indexes.changed();
			}

			@Override
			public boolean addValidator(Validator<? super List<Integer>> validator) {
				return indexes.addValidator(validator);
			}

			@Override
			public boolean removeValidator(Validator<? super List<Integer>> validator) {
				return indexes.removeValidator(validator);
			}

			@Override
			public Observable<List<Integer>> observable() {
				return indexes.observable();
			}

			@Override
			public Observer<List<Integer>> observer() {
				return indexes.observer();
			}

			@Override
			public void link(Value<List<Integer>> originalValue) {
				indexes.link(originalValue);
			}

			@Override
			public void unlink(Value<List<Integer>> originalValue) {
				indexes.unlink(originalValue);
			}

			@Override
			public void link(Observable<List<Integer>> observable) {
				indexes.link(observable);
			}

			@Override
			public void unlink(Observable<List<Integer>> observable) {
				indexes.unlink(observable);
			}

			@Override
			public boolean isNullable() {
				return indexes.isNullable();
			}

			@Override
			public Observer<List<Integer>> added() {
				return Signal.signal();
			}

			@Override
			public Observer<List<Integer>> removed() {
				return Signal.signal();
			}
		}

		private class TestItems implements Items<String> {
			@Override
			public List<String> get() {
				return new ArrayList<>(selectedItems.get());
			}

			@Override
			public void set(List<String> items) {
				selectedItems.set(new ArrayList<>(items));
			}

			@Override
			public void clear() {
				selectedItems.clear();
			}

			@Override
			public void set(Collection<? extends String> items) {
				selectedItems.set(new ArrayList<>(items));
			}

			@Override
			public void set(Predicate<? super String> predicate) {}

			@Override
			public void restore(Collection<? extends String> items) {
				selectedItems.set(new ArrayList<>(items));
			}

			@Override
			public void add(Predicate<? super String> predicate) {}

			@Override
			public void add(String item) {
				List<String> current = new ArrayList<>(selectedItems.get());
				current.add(item);
				selectedItems.set(current);
			}

			@Override
			public void add(Collection<? extends String> items) {
				List<String> current = new ArrayList<>(selectedItems.get());
				current.addAll(items);
				selectedItems.set(current);
			}

			@Override
			public void remove(String item) {
				List<String> current = new ArrayList<>(selectedItems.get());
				current.remove(item);
				selectedItems.set(current);
			}

			@Override
			public void remove(Collection<? extends String> items) {
				List<String> current = new ArrayList<>(selectedItems.get());
				current.removeAll(items);
				selectedItems.set(current);
			}

			@Override
			public boolean contains(String item) {
				return selectedItems.get().contains(item);
			}

			@Override
			public boolean addListener(Runnable listener) {
				return selectedItems.addListener(listener);
			}

			@Override
			public boolean addConsumer(Consumer<? super List<String>> consumer) {
				return selectedItems.addConsumer(consumer);
			}

			@Override
			public boolean addWeakListener(Runnable listener) {
				return selectedItems.addWeakListener(listener);
			}

			@Override
			public boolean addWeakConsumer(Consumer<? super List<String>> consumer) {
				return selectedItems.addWeakConsumer(consumer);
			}

			@Override
			public boolean removeListener(Runnable listener) {
				return selectedItems.removeListener(listener);
			}

			@Override
			public boolean removeConsumer(Consumer<? super List<String>> consumer) {
				return selectedItems.removeConsumer(consumer);
			}

			@Override
			public boolean removeWeakListener(Runnable listener) {
				return selectedItems.removeWeakListener(listener);
			}

			@Override
			public boolean removeWeakConsumer(Consumer<? super List<String>> consumer) {
				return selectedItems.removeWeakConsumer(consumer);
			}

			@Override
			public void update(UnaryOperator<List<String>> updateFunction) {
				selectedItems.update(updateFunction);
			}

			@Override
			public void validate(List<String> value) {
				selectedItems.validate(value);
			}

			@Override
			public Locked locked() {
				return selectedItems.locked();
			}

			@Override
			public ChangeObserver<List<String>> changed() {
				return selectedItems.changed();
			}

			@Override
			public boolean addValidator(Validator<? super List<String>> validator) {
				return selectedItems.addValidator(validator);
			}

			@Override
			public boolean removeValidator(Validator<? super List<String>> validator) {
				return selectedItems.removeValidator(validator);
			}

			@Override
			public Observable<List<String>> observable() {
				return selectedItems.observable();
			}

			@Override
			public Observer<List<String>> observer() {
				return selectedItems.observer();
			}

			@Override
			public void link(Value<List<String>> originalValue) {
				selectedItems.link(originalValue);
			}

			@Override
			public void unlink(Value<List<String>> originalValue) {
				selectedItems.unlink(originalValue);
			}

			@Override
			public void link(Observable<List<String>> observable) {
				selectedItems.link(observable);
			}

			@Override
			public void unlink(Observable<List<String>> observable) {
				selectedItems.unlink(observable);
			}

			@Override
			public boolean isNullable() {
				return selectedItems.isNullable();
			}
		}
	}
}