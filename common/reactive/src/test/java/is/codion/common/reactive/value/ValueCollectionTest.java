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
package is.codion.common.reactive.value;

import is.codion.common.reactive.observable.Change;
import is.codion.common.reactive.observer.Observer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static java.util.Arrays.asList;
import static java.util.Collections.*;
import static org.junit.jupiter.api.Assertions.*;

public class ValueCollectionTest {

	@Test
	@DisplayName("ValueSet basic operations")
	void valueSet_basicOperations_shouldWorkAsExpected() {
		ValueCollection<Integer, Set<Integer>> set = ValueSet.valueSet();
		ObservableValueCollection<Integer, Set<Integer>> observer = set.observable();
		assertTrue(observer.isEmpty());
		assertUnmodifiable(observer);

		assertFalse(observer.isNullable());
		assertFalse(observer.isNull());
		assertFalse(observer.optional().isPresent());//empty

		assertTrue(set.add(1));
		assertTrue(observer.optional().isPresent());
		assertFalse(set.add(1));
		assertTrue(set.remove(1));
		assertFalse(set.remove(1));
	}

	@Test
	@DisplayName("ValueSet with initial values")
	void valueSet_withInitialValues_shouldContainValues() {
		Set<Integer> initialValues = new HashSet<>();
		initialValues.add(1);
		initialValues.add(2);

		ValueCollection<Integer, Set<Integer>> set = ValueSet.<Integer>builder()
						.value(initialValues)
						.build();
		ObservableValueCollection<Integer, Set<Integer>> observer = set.observable();
		assertFalse(observer.isEmpty());
		assertEquals(initialValues, observer.get());
		assertUnmodifiable(observer);
		assertTrue(observer.is(initialValues));

		assertFalse(set.add(1));
		assertFalse(set.add(2));
		assertTrue(set.add(3));
		assertTrue(set.remove(1));
		assertTrue(set.remove(2));
	}

	@Test
	@DisplayName("ValueSet null handling")
	void valueSet_nullHandling_shouldAllowNullValues() {
		ValueCollection<Integer, Set<Integer>> set = ValueSet.valueSet();
		assertTrue(set.add(null));
		assertFalse(set.add(null));
		assertTrue(set.remove(null));
	}

	@Test
	@DisplayName("ValueSet single value view")
	void valueSet_singleValueView_shouldReflectChanges() {
		ValueCollection<Integer, Set<Integer>> set = ValueSet.valueSet();
		ObservableValueCollection<Integer, Set<Integer>> observer = set.observable();
		Value<Integer> value = set.value();

		value.set(1);
		assertTrue(observer.contains(1));
		value.clear();
		assertTrue(observer.isEmpty());

		set.set(singleton(2));
		assertEquals(2, value.get());

		set.clear();
		assertNull(value.get());
	}

	@Test
	@DisplayName("ValueSet bulk operations")
	void valueSet_bulkOperations_shouldWorkCorrectly() {
		ValueCollection<Integer, Set<Integer>> set = ValueSet.valueSet();
		ObservableValueCollection<Integer, Set<Integer>> observer = set.observable();

		assertTrue(set.addAll(1, 2, 3));
		assertEquals(3, observer.size());
		set.forEach(i -> {});
		assertFalse(observer.containsAll(asList(1, 2, 4)));
		assertTrue(observer.containsAll(asList(1, 2, 3)));
		assertFalse(set.addAll(1, 2, 3));
		assertTrue(set.removeAll(1, 2));
		assertFalse(set.removeAll(1, 2));
		assertTrue(set.removeAll(2, 3));
		assertUnmodifiable(observer);

		set.clear();
		set.addAll(1, 2);
	}

	@Test
	@DisplayName("ValueSet containsOnly and containsNone")
	void containsAllNone() {
		ValueCollection<Integer, Set<Integer>> set = ValueSet.valueSet();
		ObservableValueCollection<Integer, Set<Integer>> observer = set.observable();

		// Empty collection tests
		assertTrue(observer.containsOnly(emptyList()));
		assertTrue(observer.containsNone(emptyList()));
		assertFalse(observer.containsOnly(singleton(1)));
		assertTrue(observer.containsNone(singleton(1)));

		// Single element tests
		set.add(1);
		assertTrue(observer.containsOnly(singleton(1)));
		assertFalse(observer.containsOnly(emptyList()));
		assertFalse(observer.containsOnly(asList(1, 2)));
		assertTrue(observer.containsNone(singleton(2)));
		assertTrue(observer.containsNone(asList(2, 3)));
		assertFalse(observer.containsNone(singleton(1)));
		assertFalse(observer.containsNone(asList(1, 2)));

		// Multiple elements tests
		set.add(2);
		set.add(3);
		assertTrue(observer.containsOnly(asList(1, 2, 3)));
		assertTrue(observer.containsOnly(asList(3, 2, 1))); // Order independent
		assertFalse(observer.containsOnly(asList(1, 2)));    // Missing element
		assertFalse(observer.containsOnly(asList(1, 2, 3, 4))); // Extra element
		assertFalse(observer.containsOnly(asList(1, 1, 2))); // Missing element, a duplicate in its place
		assertTrue(observer.containsOnly(asList(1, 2, 3, 3))); // Duplicates aside

		ValueList<Integer> list = ValueList.valueList(asList(1, 2));
		assertFalse(list.containsOnly(asList(1, 1)));
		assertTrue(list.containsOnly(asList(2, 1, 1)));
		list.add(1);
		assertTrue(list.containsOnly(asList(1, 2)));
		assertTrue(observer.containsNone(asList(4, 5, 6)));
		assertTrue(observer.containsNone(emptyList()));
		assertFalse(observer.containsNone(asList(3, 4, 5))); // Partial overlap
		assertFalse(observer.containsNone(asList(1, 2, 3))); // Complete overlap

		// Modification tests
		set.remove(2);
		assertTrue(observer.containsOnly(asList(1, 3)));
		assertFalse(observer.containsOnly(asList(1, 2, 3)));
		assertTrue(observer.containsNone(singleton(2)));

		// Clear and verify
		set.clear();
		assertTrue(observer.containsOnly(emptyList()));
		assertTrue(observer.containsNone(asList(1, 2, 3)));
	}

	@Test
	void setTheCollectionTypeItself() {
		//Value.set(C) is the more specific overload whenever the declared type is passed, so valueSet.set(aSet)
		//lands there rather than on ValueCollection.set(Collection) - it used to store the caller's collection
		//as it stood, leaving the value's contents mutable from the outside and able to change behind its back
		ValueSet<String> valueSet = ValueSet.valueSet();
		Set<String> mutableSet = new LinkedHashSet<>(singletonList("a"));
		valueSet.set(mutableSet);
		assertThrows(UnsupportedOperationException.class, () -> valueSet.get().add("b"));
		mutableSet.add("c");
		assertEquals(singleton("a"), valueSet.get());

		ValueList<String> valueList = ValueList.valueList();
		List<String> mutableList = new ArrayList<>(singletonList("a"));
		valueList.set(mutableList);
		assertThrows(UnsupportedOperationException.class, () -> valueList.get().add("b"));
		mutableList.add("c");
		assertEquals(singletonList("a"), valueList.get());

		//and it notifies like any other set
		AtomicInteger notifications = new AtomicInteger();
		valueSet.addListener(notifications::incrementAndGet);
		valueSet.set(new LinkedHashSet<>(asList("a", "b")));
		assertEquals(1, notifications.get());
		valueSet.set(new LinkedHashSet<>(asList("a", "b")));
		assertEquals(1, notifications.get());
	}

	@Test
	void readWhileNotifying() throws InterruptedException {
		//a reader on another thread does not wait for the listeners of a change
		ValueSet<String> set = ValueSet.valueSet();
		CountDownLatch notifying = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		set.addListener(() -> {
			notifying.countDown();
			await(release);
		});
		Thread adder = daemon(() -> set.add("a"));
		adder.start();
		assertTrue(notifying.await(2, TimeUnit.SECONDS));
		AtomicBoolean contains = new AtomicBoolean();
		Thread reader = daemon(() -> contains.set(set.contains("a") && set.get().size() == 1));
		reader.start();
		reader.join(2000);
		assertFalse(reader.isAlive());
		assertTrue(contains.get());
		release.countDown();
		assertFinished(adder);
	}

	@Test
	void lazyAccessorsWhileNotifying() throws InterruptedException {
		//the first call to observable(), changed(), locked() or value() on another thread does not wait for the
		//listeners of a change, each created lazily
		ValueList<String> list = ValueList.valueList();
		CountDownLatch notifying = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		list.addListener(() -> {
			notifying.countDown();
			await(release);
		});
		Thread adder = daemon(() -> list.add("a"));
		adder.start();
		assertTrue(notifying.await(2, TimeUnit.SECONDS));
		AtomicBoolean created = new AtomicBoolean();
		Thread accessor = daemon(() -> created.set(list.observable() != null && list.changed() != null
						&& !list.locked().is() && list.value() != null));
		accessor.start();
		accessor.join(2000);
		assertFalse(accessor.isAlive());
		assertTrue(created.get());
		release.countDown();
		assertFinished(adder);
		assertSame(list.observable(), list.observable());
		assertSame(list.changed(), list.changed());
		assertSame(list.locked(), list.locked());
		assertSame(list.value(), list.value());
	}

	@Test
	void changesTakeTurns() throws InterruptedException {
		//a change on another thread waits for the listeners of the one before it
		ValueList<String> list = ValueList.valueList();
		CountDownLatch notifying = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		List<List<String>> notified = new ArrayList<>();
		list.addConsumer(values -> {
			if (values.equals(singletonList("a"))) {
				notifying.countDown();
				await(release);
			}
			notified.add(values);
		});
		Thread first = daemon(() -> list.add("a"));
		first.start();
		assertTrue(notifying.await(2, TimeUnit.SECONDS));
		Thread second = daemon(() -> list.add("b"));
		second.start();
		awaitBlocked(second);
		assertEquals(Thread.State.BLOCKED, second.getState());
		release.countDown();
		assertFinished(first, second);
		assertEquals(asList(singletonList("a"), asList("a", "b")), notified);
	}

	@Test
	void conditionalRemovedWhileNotifying() throws InterruptedException {
		//the last listener of a when() removed on one thread, detaching it from the set, while the set notifies on
		//another, the remover arriving while the setter notifies the listener before the when()
		ValueSet<String> set = ValueSet.valueSet();
		Observer<Set<String>> conditional = set.when(values -> values.contains("a"));
		Runnable listener = () -> {};
		Thread remover = daemon(() -> conditional.removeListener(listener));
		set.addListener(() -> {
			remover.start();
			awaitBlocked(remover);
		});
		conditional.addListener(listener);
		Thread adder = daemon(() -> set.add("a"));
		adder.start();
		assertFinished(adder, remover);
	}

	@Test
	void updateAtomic() throws InterruptedException {
		//an add on another thread while update() applies its function waits for it, rather than being lost
		ValueList<String> list = ValueList.valueList();
		CountDownLatch updating = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		Thread updater = daemon(() -> list.update(values -> {
			updating.countDown();
			await(release);
			List<String> updated = new ArrayList<>(values);
			updated.add("a");

			return updated;
		}));
		updater.start();
		assertTrue(updating.await(2, TimeUnit.SECONDS));
		Thread adder = daemon(() -> list.add("b"));
		adder.start();
		awaitBlocked(adder);
		release.countDown();
		assertFinished(updater, adder);
		assertEquals(asList("a", "b"), list.get());
	}

	private static void await(CountDownLatch latch) {
		try {
			latch.await();
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static Thread daemon(Runnable runnable) {
		Thread thread = new Thread(runnable);
		thread.setDaemon(true);

		return thread;
	}

	private static void awaitBlocked(Thread thread) {
		long timeout = System.currentTimeMillis() + 1000;
		while (thread.getState() != Thread.State.BLOCKED && thread.isAlive() && System.currentTimeMillis() < timeout) {
			Thread.onSpinWait();
		}
	}

	private static void assertFinished(Thread... threads) throws InterruptedException {
		for (Thread thread : threads) {
			thread.join(2000);
			assertFalse(thread.isAlive(), "Deadlocked");
		}
	}

	@Test
	void subtypes() {
		List<Integer> integers = asList(1, 2);
		ValueList<Number> numberList = ValueList.valueList(integers);
		ValueSet<Number> numberSet = ValueSet.<Number>builder()
						.values(integers)
						.build();
		assertTrue(numberList.containsAll(integers));
		assertTrue(numberSet.containsOnly(integers));
		assertTrue(numberSet.containsNone(singletonList(3)));
		numberList.set(singletonList(3));
		assertEquals(singletonList(3), numberList.get());
		numberSet.set(new HashSet<>(integers));
		assertTrue(numberSet.observable().containsOnly(integers));
	}

	@Test
	void builderValue() {
		//the builder's value is copied, as set() copies
		List<String> mutableList = new ArrayList<>(singletonList("a"));
		ValueList<String> valueList = ValueList.<String>builder()
						.value(mutableList)
						.build();
		mutableList.add("b");
		assertEquals(singletonList("a"), valueList.get());
		assertThrows(UnsupportedOperationException.class, () -> valueList.get().add("b"));

		Set<String> mutableSet = new LinkedHashSet<>(singletonList("a"));
		ValueSet<String> valueSet = ValueSet.<String>builder()
						.value(mutableSet)
						.build();
		mutableSet.add("b");
		assertEquals(singleton("a"), valueSet.get());
		assertThrows(UnsupportedOperationException.class, () -> valueSet.get().add("b"));
	}

	@Test
	void builderValues() {
		List<String> values = new ArrayList<>(asList("a", "b", "a"));
		ValueList<String> valueList = ValueList.<String>builder()
						.values(values)
						.build();
		ValueSet<String> valueSet = ValueSet.<String>builder()
						.values(values)
						.build();
		values.add("c");
		assertEquals(asList("a", "b", "a"), valueList.get());
		assertEquals(new LinkedHashSet<>(asList("a", "b")), valueSet.get());
		assertThrows(UnsupportedOperationException.class, () -> valueList.get().add("c"));
		assertThrows(UnsupportedOperationException.class, () -> valueSet.get().add("c"));

		//the last of value() and values() prevails
		assertEquals(singletonList("b"), ValueList.<String>builder()
						.value(singletonList("a"))
						.values(singleton("b"))
						.build().get());
		assertEquals(singleton("a"), ValueSet.<String>builder()
						.values(singletonList("b"))
						.value(singleton("a"))
						.build().get());

		assertThrows(NullPointerException.class, () -> ValueList.builder().values(null));
		assertThrows(NullPointerException.class, () -> ValueSet.builder().values(null));
		assertThrows(NullPointerException.class, () -> ValueList.valueList(null));
		assertThrows(NullPointerException.class, () -> ValueSet.valueSet(null));
	}

	@Test
	void builderLink() {
		ValueList<String> originalList = ValueList.valueList(asList("a", "b"));
		ValueList<String> linkedList = ValueList.<String>builder()
						.link(originalList)
						.build();
		assertEquals(asList("a", "b"), linkedList.get());
		linkedList.add("c");
		assertEquals(asList("a", "b", "c"), originalList.get());
		ValueList<String> observingList = ValueList.<String>builder()
						.link(originalList.observable())
						.build();
		assertEquals(asList("a", "b", "c"), observingList.get());

		ValueSet<String> originalSet = ValueSet.valueSet(asList("a", "b"));
		ValueSet<String> linkedSet = ValueSet.<String>builder()
						.link(originalSet)
						.build();
		assertEquals(new LinkedHashSet<>(asList("a", "b")), linkedSet.get());
		linkedSet.add("c");
		assertEquals(new LinkedHashSet<>(asList("a", "b", "c")), originalSet.get());
		ValueSet<String> observingSet = ValueSet.<String>builder()
						.link(originalSet.observable())
						.build();
		assertEquals(new LinkedHashSet<>(asList("a", "b", "c")), observingSet.get());
	}

	@Test
	void builderMethods() {
		assertBuilderMethods(ValueList.builder(), ValueList.valueList(singletonList("a")), ValueList.valueList(singletonList("a")));
		assertBuilderMethods(ValueSet.builder(), ValueSet.valueSet(singletonList("a")), ValueSet.valueSet(singletonList("a")));
	}

	private static <C extends Collection<String>, B extends ValueCollection.Builder<String, C, B>> void assertBuilderMethods(
					B builder, ValueCollection<String, C> original, ValueCollection<String, C> observed) {
		//every builder method at once, several of which run while the value is constructed
		AtomicInteger listened = new AtomicInteger();
		AtomicInteger consumed = new AtomicInteger();
		AtomicInteger whenListened = new AtomicInteger();
		AtomicInteger whenConsumed = new AtomicInteger();
		AtomicInteger changes = new AtomicInteger();
		Runnable weakListener = listened::incrementAndGet;
		Consumer<C> weakConsumer = values -> consumed.incrementAndGet();
		Runnable weakChangeListener = changes::incrementAndGet;
		Consumer<Change<C>> weakChangeConsumer = change -> changes.incrementAndGet();
		ValueCollection<String, C> value = builder
						.value(original.get())
						.notify(Value.Notify.CHANGED)
						.validator(values -> {
							if (values != null && values.contains("x")) {
								throw new IllegalArgumentException();
							}
						})
						.link(original)
						.link(observed.observable())
						.listener(listened::incrementAndGet)
						.consumer(values -> consumed.incrementAndGet())
						.weakListener(weakListener)
						.weakConsumer(weakConsumer)
						.when(values -> values != null && values.contains("b"), whenListened::incrementAndGet)
						.when(values -> values != null && values.contains("b"), values -> whenConsumed.incrementAndGet())
						.changeListener(changes::incrementAndGet)
						.changeConsumer(change -> changes.incrementAndGet())
						.weakChangeListener(weakChangeListener)
						.weakChangeConsumer(weakChangeConsumer)
						.build();
		assertEquals(original.get(), value.get());
		value.add("b");
		assertTrue(original.contains("b"));
		assertEquals(2, listened.get());
		assertEquals(2, consumed.get());
		assertEquals(1, whenListened.get());
		assertEquals(1, whenConsumed.get());
		assertEquals(4, changes.get());
		assertThrows(IllegalArgumentException.class, () -> value.add("x"));
		assertThrows(IllegalArgumentException.class, () -> original.add("x"));
		observed.add("c");
		assertTrue(value.contains("c"));
		assertTrue(original.contains("c"));
		assertTrue(builder.locked(true).build().locked().is());
	}

	@Test
	void setEvents() {
		ValueCollection<Integer, Set<Integer>> set = ValueSet.valueSet();
		Value<Integer> singleValue = set.value();

		AtomicInteger valueEventCounter = new AtomicInteger();
		Consumer<Integer> consumer = integer -> valueEventCounter.incrementAndGet();
		singleValue.addConsumer(consumer);

		AtomicInteger valueSetEventCounter = new AtomicInteger();
		Consumer<Set<Integer>> setConsumer = integers -> valueSetEventCounter.incrementAndGet();
		set.addConsumer(setConsumer);

		set.add(1);

		assertEquals(1, valueEventCounter.get());
		assertEquals(1, valueSetEventCounter.get());

		singleValue.set(2);

		assertEquals(2, valueEventCounter.get());
		assertEquals(2, valueSetEventCounter.get());

		set.clear();

		assertEquals(3, valueEventCounter.get());
		assertEquals(3, valueSetEventCounter.get());
	}

	@Test
	@DisplayName("ValueList basic operations")
	void valueList_basicOperations_shouldWorkAsExpected() {
		ValueCollection<Integer, List<Integer>> list = ValueList.valueList();
		ObservableValueCollection<Integer, List<Integer>> observable = list.observable();
		assertTrue(observable.isEmpty());
		assertUnmodifiable(observable);

		assertFalse(observable.isNullable());
		assertFalse(observable.isNull());
		assertFalse(observable.optional().isPresent());

		assertTrue(list.add(1));
		assertTrue(observable.optional().isPresent());
		assertTrue(list.add(1));
		assertTrue(list.remove(1));
		assertTrue(list.remove(1));

	}

	@Test
	@DisplayName("ValueList with initial values")
	void valueList_withInitialValues_shouldContainValues() {
		List<Integer> initialValues = new ArrayList<>();
		initialValues.add(1);
		initialValues.add(2);

		ValueCollection<Integer, List<Integer>> list = ValueList.<Integer>builder()
						.value(initialValues)
						.build();
		ObservableValueCollection<Integer, List<Integer>> observable = list.observable();
		assertFalse(observable.isEmpty());
		assertEquals(initialValues, observable.get());
		assertUnmodifiable(observable);
		assertTrue(observable.is(initialValues));

		assertTrue(list.add(1));
		assertTrue(list.add(2));
		assertTrue(list.add(3));
		assertTrue(list.remove(1));
		assertTrue(list.remove(2));
	}

	@Test
	@DisplayName("ValueList duplicate and null handling")
	void valueList_duplicatesAndNull_shouldAllowBoth() {
		ValueCollection<Integer, List<Integer>> list = ValueList.valueList();
		// Lists allow duplicates
		assertTrue(list.add(1));
		assertTrue(list.add(1));
		assertTrue(list.remove(1));
		assertTrue(list.remove(1));

		// Lists allow null values
		assertTrue(list.add(null));
		assertTrue(list.add(null));
		assertTrue(list.remove(null));
	}

	@Test
	@DisplayName("ValueList single value view")
	void valueList_singleValueView_shouldReflectChanges() {
		ValueCollection<Integer, List<Integer>> list = ValueList.valueList();
		ObservableValueCollection<Integer, List<Integer>> observable = list.observable();
		Value<Integer> value = list.value();

		value.set(1);
		assertTrue(observable.contains(1));
		value.clear();
		assertTrue(observable.isEmpty());

		list.set(singleton(2));
		assertEquals(2, value.get());

		list.clear();
		assertNull(value.get());
	}

	@Test
	@DisplayName("ValueList bulk operations")
	void valueList_bulkOperations_shouldWorkCorrectly() {
		ValueCollection<Integer, List<Integer>> list = ValueList.valueList();
		ObservableValueCollection<Integer, List<Integer>> observable = list.observable();

		assertTrue(list.addAll(1, 2, 3));
		assertEquals(3, observable.size());
		list.forEach(i -> {});
		assertFalse(observable.containsAll(asList(1, 2, 4)));
		assertTrue(observable.containsAll(asList(1, 2, 3)));
		assertTrue(list.addAll(1, 2, 3)); // Lists allow duplicates
		assertTrue(list.removeAll(1, 2));
		assertFalse(list.removeAll(1, 2));
		assertTrue(list.removeAll(2, 3));
		assertUnmodifiable(observable);

		list.clear();
		list.addAll(1, 2);
	}

	@Test
	void listEvents() {
		ValueCollection<Integer, List<Integer>> list = ValueList.valueList();
		Value<Integer> singleValue = list.value();

		AtomicInteger valueEventCounter = new AtomicInteger();
		Consumer<Integer> consumer = integer -> valueEventCounter.incrementAndGet();
		singleValue.addConsumer(consumer);

		AtomicInteger valueListEventCounter = new AtomicInteger();
		Consumer<List<Integer>> setConsumer = integers -> valueListEventCounter.incrementAndGet();
		list.addConsumer(setConsumer);

		list.add(1);

		assertEquals(1, valueEventCounter.get());
		assertEquals(1, valueListEventCounter.get());

		singleValue.set(2);

		assertEquals(2, valueEventCounter.get());
		assertEquals(2, valueListEventCounter.get());

		list.clear();

		assertEquals(3, valueEventCounter.get());
		assertEquals(3, valueListEventCounter.get());
	}

	private static void assertUnmodifiable(ObservableValueCollection<Integer, ? extends Collection<Integer>> observable) {
		assertThrows(UnsupportedOperationException.class, () -> observable.get().remove(1));
	}
}
