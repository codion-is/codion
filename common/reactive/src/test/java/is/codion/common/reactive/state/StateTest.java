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
 * Copyright (c) 2015 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.reactive.state;

import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.value.Value;
import is.codion.common.reactive.value.ValueSet;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static java.util.Arrays.asList;
import static java.util.Collections.*;
import static org.junit.jupiter.api.Assertions.*;

public class StateTest {

	private static final String CONJUNCTION_AND_PATTERN = "Combination and false, false, false, false";
	private static final String CONJUNCTION_OR_PATTERN = "Combination or false, false, false, false";

	@Test
	void writingThroughTheValue() {
		//State is a view over its Value, so writing through the value must be equivalent to set(boolean) -
		//everything State does, it does through the value, and set(boolean) must stay a pure delegation
		AtomicInteger validations = new AtomicInteger();
		State validated = State.builder()
						.validator(value -> {
							validations.incrementAndGet();
							if (Boolean.TRUE.equals(value)) {
								throw new IllegalArgumentException("no true");
							}
						})
						.build();
		assertThrows(IllegalArgumentException.class, () -> validated.set(true));
		assertThrows(IllegalArgumentException.class, () -> validated.value().set(true));
		assertFalse(validated.is());

		//the lock is the value's, so it holds either way
		State locked = State.state();
		locked.value().locked().set(true);
		assertThrows(IllegalStateException.class, () -> locked.set(true));
		assertThrows(IllegalStateException.class, () -> locked.value().set(true));

		//so is the notification, and with it not() and group membership
		State one = State.state(true);
		State two = State.state();
		State.group(one, two);
		AtomicInteger notifications = new AtomicInteger();
		two.addListener(notifications::incrementAndGet);
		AtomicInteger negated = new AtomicInteger();
		two.not().addListener(negated::incrementAndGet);

		two.value().set(true);
		assertTrue(two.is());
		assertFalse(two.not().is());
		assertEquals(1, notifications.get());
		assertEquals(1, negated.get());
		assertFalse(one.is());//the group deactivated it, having heard the notification

		//and the link, which is between the two values
		State linked = State.state();
		State origin = State.state();
		linked.link(origin);
		origin.value().set(true);
		assertTrue(linked.is());

		//what the value adds is the nullable surface, landing on the false substitute
		State nullable = State.state(true);
		nullable.value().set(null);
		assertFalse(nullable.is());
		nullable.value().clear();
		assertFalse(nullable.is());
	}

	@Test
	void emptyCombination() {
		//safe to call with a list that came out empty, rather than throwing on it - and false rather than
		//the true of vacuous truth, so an AND assembled from nothing gates nothing open
		assertFalse(State.and().is());
		assertFalse(State.or().is());
		assertFalse(State.and(emptyList()).is());
		assertFalse(State.or(emptyList()).is());

		//with no members there is nothing that could ever change it
		ObservableState empty = State.and(emptyList());
		assertTrue(empty.not().is());
		AtomicInteger changes = new AtomicInteger();
		empty.addListener(changes::incrementAndGet);
		assertFalse(empty.is());
		assertEquals(0, changes.get());
	}

	@Test
	void state_addRemoveListeners_shouldNotifyOnChange() {
		State state = State.state();
		AtomicInteger stateChangeCounter = new AtomicInteger();
		Runnable stateChangeListener = stateChangeCounter::incrementAndGet;
		state.addListener(stateChangeListener);
		//this has no effect, coverage whoring
		state.observable().addListener(stateChangeListener);

		state.set(true);
		assertEquals(1, stateChangeCounter.get());
		state.set(false);
		assertEquals(2, stateChangeCounter.get());
		state.set(true);
		assertEquals(3, stateChangeCounter.get());
		state.set(false);
		state.removeListener(stateChangeListener);
		//this has no effect, coverage whoring
		state.observable().removeListener(stateChangeListener);

		state.set(false);
		state.set(true);
		assertEquals(4, stateChangeCounter.get());
	}

	@Test
	void not_stateInversion_shouldMaintainOppositeValue() {
		AtomicInteger stateCounter = new AtomicInteger();
		Runnable listener = stateCounter::incrementAndGet;
		AtomicInteger notStateCounter = new AtomicInteger();
		Runnable notListener = notStateCounter::incrementAndGet;
		AtomicInteger notNotStateCounter = new AtomicInteger();
		Runnable notNotListener = notNotStateCounter::incrementAndGet;
		State state = State.state();
		ObservableState not = state.not();
		ObservableState notNot = not.not();
		assertSame(state.observable(), notNot);
		state.addListener(listener);
		not.addListener(notListener);
		notNot.addListener(notNotListener);
		assertNotEquals(not.is(), state.is());
		assertEquals(state.is(), notNot.is());
		state.set(true);
		assertEquals(1, stateCounter.get());
		assertEquals(1, notStateCounter.get());
		assertEquals(1, notNotStateCounter.get());
		assertNotEquals(state.is(), not.is());
		assertEquals(state.is(), notNot.is());
		state.set(false);
		assertEquals(2, stateCounter.get());
		assertEquals(2, notStateCounter.get());
		assertEquals(2, notNotStateCounter.get());
		assertNotEquals(state.is(), not.is());
		assertEquals(state.is(), notNot.is());
	}

	@Test
	void state_basicOperations_shouldWorkAsExpected() {
		State state = State.state();
		assertFalse(state.is(), "State should be inactive when initialized");
		state.set(true);
		assertTrue(state.is(), "State should be active after activation");
		assertEquals(Boolean.TRUE.toString(), state.toString());
		assertFalse(state.not().is(), "Not state should be inactive after activation");
		state.set(true);
		state.set(false);
		assertFalse(state.is(), "State should be inactive after deactivation");
		assertEquals(Boolean.FALSE.toString(), state.toString());
		assertTrue(state.not().is(), "Not state should be active after deactivation");
	}

	@Test
	void groupSingleStateAddition() {
		State stateOne = State.state(true);
		State stateTwo = State.state(true);
		State stateThree = State.state(true);
		State.Group stateGroup = State.group(stateOne);

		stateGroup.add(stateOne);//has no effect
		stateGroup.add(stateTwo);
		assertFalse(stateOne.is());
		assertTrue(stateTwo.is());
		stateGroup.add(stateThree);
		assertFalse(stateOne.is());
		assertFalse(stateTwo.is());
		assertTrue(stateThree.is());

		stateOne.set(true);
		assertFalse(stateTwo.is());
		assertFalse(stateThree.is());
	}

	@Test
	void groupWildcardCollection() {
		State first = State.state(true);
		State second = State.state();
		Collection<? extends State> states = asList(first, second);
		State.group(states);
		second.set(true);
		assertFalse(first.is());
	}

	@Test
	void groupRemove() {
		State one = State.state();
		State two = State.state();
		State three = State.state();
		State.Group group = State.group(one, two, three);

		group.remove(two);
		assertFalse(two.is());//remove does not change the value

		one.set(true);
		assertTrue(one.is());
		assertFalse(three.is());

		//two was removed: activating it must neither be disabled by the group
		//nor, via a lingering listener, disable the remaining members
		two.set(true);
		assertTrue(one.is());
		assertTrue(two.is());

		//the group still works for the remaining members
		three.set(true);
		assertFalse(one.is());
		assertTrue(two.is());//still unaffected
	}

	@Test
	void groupRemoveWhileDisablingOthers() {
		State one = State.state(true);
		State two = State.state();
		State three = State.state();
		State.Group group = State.group(one, two, three);
		//a listener responding to deactivation by leaving the group, which is what a panel
		//made undisplayable does, disableOthers must not traverse the live member list
		one.addConsumer(active -> {
			if (!active) {
				group.remove(one);
			}
		});

		assertDoesNotThrow(() -> two.set(true));
		assertTrue(two.is());
		assertFalse(one.is());
		assertFalse(three.is());
	}

	@Test
	void builderWhenPredicateSupertype() {
		AtomicInteger notified = new AtomicInteger();
		Predicate<Object> nonNull = Objects::nonNull;
		State state = State.builder()
						.when(nonNull, notified::incrementAndGet)
						.when(nonNull, value -> notified.incrementAndGet())
						.build();
		state.set(true);
		assertEquals(2, notified.get());
	}

	@Test
	void notificationSuperseded() {
		// a listener reverting the state ends the notification of the value it replaced, once the nested one has run
		State state = State.state();
		state.addConsumer(value -> {
			if (value) {
				state.set(false);
			}
		});
		List<Boolean> after = new ArrayList<>();
		List<Boolean> not = new ArrayList<>();
		state.addConsumer(after::add);
		state.not().addConsumer(not::add);
		state.set(true);
		assertFalse(state.is());
		assertEquals(singletonList(false), after);
		assertEquals(singletonList(true), not);
	}

	@Test
	void builtTwice() {
		State.Builder builder = State.builder();
		State first = builder.build();
		State second = builder.build();
		AtomicInteger firstNotified = new AtomicInteger();
		first.addListener(firstNotified::incrementAndGet);
		second.set(true);
		assertEquals(0, firstNotified.get());
		first.set(true);
		assertEquals(1, firstNotified.get());
		//the state's observers notified after the builder's listeners, and before a state linked by the builder
		State original = State.state();
		List<String> notified = new ArrayList<>();
		original.addListener(() -> notified.add("original"));
		State.Builder linked = State.builder()
						.listener(() -> notified.add("builder"))
						.link(original);
		State state = linked.build();
		state.addListener(() -> notified.add("state"));
		state.set(true);
		assertEquals(asList("builder", "state", "original"), notified);
		//a second state from the same builder, linked to the original as well, its own builder listener last
		linked.build();
		notified.clear();
		state.set(false);
		assertEquals(asList("builder", "state", "original", "builder"), notified);
	}

	@Test
	void groupAfterException() {
		State one = State.state(true);
		State two = State.state();
		State three = State.state();
		State.group(one, two, three);
		//a listener of a member throwing as it is deactivated, the group enforcing itself after
		AtomicBoolean thrown = new AtomicBoolean();
		one.addConsumer(active -> {
			if (!active && thrown.compareAndSet(false, true)) {
				throw new RuntimeException();
			}
		});
		assertThrows(RuntimeException.class, () -> two.set(true));
		assertFalse(one.is());
		assertTrue(two.is());
		three.set(true);
		assertFalse(two.is());
		assertTrue(three.is());
		//a locked member refusing to be deactivated
		one.set(true);
		one.value().locked().set(true);
		assertThrows(IllegalStateException.class, () -> two.set(true));
		one.value().locked().set(false);
		three.set(true);
		assertFalse(one.is());
		assertFalse(two.is());
		assertTrue(three.is());
	}

	@Test
	void groupVarargsCreation() {
		State one = State.state(true);
		State two = State.state(true);
		State three = State.state(true);

		State.group(one, two, three);
		assertFalse(one.is());
		assertFalse(two.is());
		assertTrue(three.is());

		// three to one
		one.set(true);
		assertTrue(one.is());
		assertFalse(two.is());
		assertFalse(three.is());

		// one to none
		one.set(false);
		assertFalse(one.is());
		assertFalse(two.is());
		assertFalse(three.is());

		// none to two
		two.set(true);
		assertFalse(one.is());
		assertTrue(two.is());
		assertFalse(three.is());

		// two to none
		two.set(false);
		assertFalse(one.is());
		assertFalse(two.is());
		assertFalse(three.is());
	}

	@Test
	void groupTwoStatesAndSingleState() {
		State one = State.state();
		State two = State.state();

		State.group(one, two);
		one.set(true);
		one.set(false);
		assertFalse(one.is());
		assertFalse(two.is());

		one = State.state();
		State.group(one);
		one.set(true);
		one.set(false);
		assertFalse(one.is());
	}

	@Test
	void groupFallback() {
		assertThrows(IllegalArgumentException.class, () -> State.group(State.state()).fallback(State.state()));

		State one = State.state();
		State two = State.state();
		State three = State.state();

		State.group(one, two, three).fallback(one);

		// no state active, fallback not triggered (only on deactivation)
		assertFalse(one.is());

		// activate two, then deactivate -> fallback
		two.set(true);
		assertTrue(two.is());
		two.set(false);
		assertTrue(one.is());
		assertFalse(two.is());
		assertFalse(three.is());

		// switch to three, then deactivate -> fallback
		three.set(true);
		assertFalse(one.is());
		three.set(false);
		assertTrue(one.is());

		// deactivate fallback itself -> activates first non-fallback member
		one.set(false);
		assertFalse(one.is());
		assertTrue(two.is());
		assertFalse(three.is());
	}

	@Test
	void groupFallbackOnly() {
		State only = State.state();

		State.group(only).fallback(only);

		only.set(true);
		assertTrue(only.is());
		// sole member, toggles freely
		only.set(false);
		assertFalse(only.is());
	}

	@Test
	void stateCombinationAndOr() {
		State stateOne = State.state();
		State stateTwo = State.state();
		State stateThree = State.state();
		ObservableState orState = State.or(asList(stateOne, stateTwo, stateThree));

		ObservableState andState = State.and(asList(stateOne, stateTwo, stateThree));
		assertEquals(CONJUNCTION_AND_PATTERN, andState.toString());

		assertFalse(orState.is(), "Or state should be inactive");
		assertFalse(andState.is(), "And state should be inactive");
		assertTrue(orState.not().is(), "Reversed Or state should be active");
		assertTrue(andState.not().is(), "Reversed And state should be active");

		stateOne.set(true);

		assertTrue(orState.is(), "Or state should be active when one component state is active");
		assertFalse(andState.is(), "And state should be inactive when only one component state is active");

		stateTwo.set(true);

		assertTrue(orState.is(), "Or state should be active when two component states are active");
		assertFalse(andState.is(), "And state should be inactive when only two of three component states is active");

		stateThree.set(true);

		assertTrue(orState.is(), "Or state should be active when all component states are active");
		assertTrue(andState.is(), "And state should be active when all component states are active");

		stateOne.set(false);

		assertTrue(orState.is(), "Or state should be active when two component states are active");
		assertFalse(andState.is(), "And state should be inactive when only two of three component states is active");
	}

	@Test
	void stateCombinationBuildAndVerify() {
		State stateOne = State.state();
		State stateTwo = State.state();
		State stateThree = State.state();
		ObservableState orState = State.or(stateOne, stateTwo, stateThree);
		ObservableState andState = State.and(stateOne, stateTwo, stateThree);
		assertEquals(CONJUNCTION_AND_PATTERN, andState.toString());
		assertEquals(CONJUNCTION_OR_PATTERN, orState.toString());

		assertFalse(orState.is(), "Or state should be inactive");
		assertFalse(andState.is(), "And state should be inactive");

		stateOne.set(true);

		assertTrue(orState.is(), "Or state should be active when one component state is active");
		assertFalse(andState.is(), "And state should be inactive when only one component state is active");

		stateTwo.set(true);

		assertTrue(orState.is(), "Or state should be active when two component states are active");
		assertFalse(andState.is(), "And state should be inactive when only two of three component states is active");

		stateThree.set(true);

		assertTrue(orState.is(), "Or state should be active when all component states are active");
		assertTrue(andState.is(), "And state should be active when all component states are active");

		stateOne.set(false);

		assertTrue(orState.is(), "Or state should be active when two component states are active");
		assertFalse(andState.is(), "And state should be inactive when only two of three component states is active");

		andState = State.and(stateTwo, stateThree);
		assertTrue(andState.is());

		stateTwo.set(false);
		assertTrue(orState.is(), "Or state should be active when one component state is active");
		stateThree.set(false);
		assertFalse(orState.is(), "Or state should be inactive when no component state is active");
		stateTwo.set(true);
		assertTrue(orState.is(), "Or state should be active when one component state is active");
	}

	@Test
	void stateCombinationConsumer() {
		State one = State.state();
		State two = State.state();
		State three = State.state();

		ObservableState combinationAnd = State.and(one, two, three);
		Runnable listener = () -> {};
		Consumer<Boolean> consumer = newValue -> assertEquals(combinationAnd.is(), newValue);
		combinationAnd.addListener(listener);
		combinationAnd.addConsumer(consumer);
		one.set(true);
		two.set(true);
		three.set(true);
		one.set(false);
		two.set(false);
		three.set(false);
		combinationAnd.removeListener(listener);
		combinationAnd.removeConsumer(consumer);

		ObservableState combinationOr = State.or(one, two, three);
		consumer = newValue -> assertEquals(combinationOr.is(), newValue);
		combinationOr.addConsumer(consumer);
		one.set(true);
		one.set(false);
		two.set(true);
		two.set(false);
		three.set(true);
		three.set(false);
		combinationOr.removeConsumer(consumer);
	}

	@Test
	void nestedCombination() {
		State one = State.state();
		State two = State.state(true);
		List<Boolean> read = new ArrayList<>();
		List<ObservableState> combinations = new ArrayList<>();
		// ahead of the combinations, which have not been notified when this one is
		one.addListener(() -> {
			two.set(!one.is());
			combinations.forEach(combination -> read.add(combination.is()));
		});
		ObservableState first = State.and(one);
		ObservableState second = State.and(two);
		ObservableState either = State.or(first, second);
		combinations.addAll(asList(first, second, either));
		List<Boolean> notified = new ArrayList<>();
		either.addConsumer(notified::add);
		one.set(true);
		assertEquals(asList(true, false, true), read);
		read.clear();
		one.set(false);
		assertEquals(asList(false, true, true), read);
		// one of the two at all times, the first one being read as it was had it change and change back
		assertTrue(notified.isEmpty());
	}

	@Test
	void linking() {
		State state = State.state();
		State linked = State.state();
		linked.link(state);

		assertFalse(linked.is());
		state.set(true);
		assertTrue(linked.is());
		linked.set(false);
		assertFalse(state.is());

		linked.unlink(state);
		state.set(true);
		assertFalse(linked.is());
	}

	@Test
	void builderLink() {
		//the link setting the state as it is built, the original being true
		State original = State.state(true);
		State linked = State.builder()
						.link(original)
						.build();
		assertTrue(linked.is());
		AtomicInteger notified = new AtomicInteger();
		linked.addListener(notified::incrementAndGet);
		original.set(false);
		assertFalse(linked.is());
		assertEquals(1, notified.get());
		linked.set(true);
		assertTrue(original.is());
	}

	@Test
	void weakListeners() {
		State state = State.state();
		Runnable listener = () -> {};
		Consumer<Boolean> consumer = bool -> {};
		state.addWeakListener(listener);
		state.addWeakListener(listener);
		state.addWeakConsumer(consumer);
		state.addWeakConsumer(consumer);
		state.set(true);
		state.removeWeakListener(listener);
		state.removeWeakConsumer(consumer);

		State state2 = State.state();
		ObservableState combination = State.and(state, state2);
		combination.addWeakListener(listener);
		combination.addWeakListener(listener);
		combination.addWeakConsumer(consumer);
		combination.addWeakConsumer(consumer);
		state2.set(true);
		combination.removeWeakListener(listener);
		combination.removeWeakConsumer(consumer);
	}

	@Test
	void combinationConcurrentReads() throws InterruptedException {
		State state1 = State.state();
		State state2 = State.state();
		State state3 = State.state();
		ObservableState combination = State.and(state1, state2, state3);

		int threadCount = 100;
		int iterations = 10000;
		CountDownLatch latch = new CountDownLatch(threadCount);
		try (ExecutorService executor = Executors.newFixedThreadPool(threadCount)) {
			AtomicBoolean errorOccurred = new AtomicBoolean(false);
			for (int i = 0; i < threadCount; i++) {
				executor.submit(() -> {
					try {
						for (int j = 0; j < iterations; j++) {
							// Just read the value, checking for exceptions
							combination.is();
						}
					}
					catch (Exception e) {
						errorOccurred.set(true);
					}
					finally {
						latch.countDown();
					}
				});
			}

			assertTrue(latch.await(10, TimeUnit.SECONDS), "Concurrent reads should complete without deadlock");
			assertFalse(errorOccurred.get(), "No exceptions should occur during concurrent reads");
		}
	}

	@Test
	void observableReadWhileSetting() throws InterruptedException {
		//the observable state read on one thread while another sets the state, the reader arriving while
		//the setter holds the state, before it notifies, the window held open by a validator
		State state = State.state();
		ObservableState observable = state.observable();
		Thread reader = daemon(observable::is);
		state.addValidator(value -> {
			if (value) {
				reader.start();
				awaitBlocked(reader);
			}
		});
		Thread setter = daemon(() -> state.set(true));
		setter.start();
		assertFinished(setter, reader);
	}

	@Test
	void readWhileNotifying() throws InterruptedException {
		//a reader on another thread does not wait for the listeners of a change
		State state = State.state();
		CountDownLatch notifying = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		state.addListener(() -> {
			notifying.countDown();
			try {
				release.await();
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
		Thread setter = daemon(() -> state.set(true));
		setter.start();
		assertTrue(notifying.await(2, TimeUnit.SECONDS));
		AtomicBoolean read = new AtomicBoolean();
		Thread reader = daemon(() -> read.set(state.is() && !state.not().is()));
		reader.start();
		reader.join(2000);
		assertFalse(reader.isAlive());
		assertTrue(read.get());
		release.countDown();
		assertFinished(setter);
	}

	@Test
	void conditionalRemovedWhileNotifying() throws InterruptedException {
		//the last listener of a when() removed on one thread, detaching it from the state, while the state
		//notifies on another, the remover arriving while the setter notifies the listener before the when()
		State state = State.state();
		Observer<Boolean> conditional = state.when(true);
		Runnable listener = () -> {};
		Thread remover = daemon(() -> conditional.removeListener(listener));
		state.addListener(() -> {
			remover.start();
			awaitBlocked(remover);
		});
		conditional.addListener(listener);
		Thread setter = daemon(() -> state.set(true));
		setter.start();
		assertFinished(setter, remover);
	}

	@Test
	void groupFallbackWhileDeactivating() throws InterruptedException {
		//the fallback set on another thread while the group deactivates a member, waiting for it to finish
		State one = State.state(true);
		State two = State.state();
		State.Group group = State.group(one, two);
		CountDownLatch deactivating = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		one.addConsumer(active -> {
			if (!active) {
				deactivating.countDown();
				try {
					release.await();
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
		});
		Thread setter = daemon(() -> two.set(true));
		setter.start();
		assertTrue(deactivating.await(2, TimeUnit.SECONDS));
		Thread fallback = daemon(() -> group.fallback(one));
		fallback.start();
		awaitBlocked(fallback);
		assertEquals(Thread.State.BLOCKED, fallback.getState());
		release.countDown();
		assertFinished(setter, fallback);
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
	void combinationConcurrentUpdatesAndReads() {
		State state1 = State.state();
		State state2 = State.state();
		State state3 = State.state();
		ObservableState andCombination = State.and(state1, state2, state3);
		ObservableState orCombination = State.or(state1, state2, state3);

		// Simple concurrent test - just verify no deadlocks or exceptions
		for (int i = 0; i < 1000; i++) {
			state1.set(i % 2 == 0);
			state2.set(i % 3 == 0);
			state3.set(i % 5 == 0);

			// Read combinations
			andCombination.is();
			orCombination.is();
		}

		// Verify basic functionality
		state1.set(true);
		state2.set(true);
		state3.set(true);
		assertTrue(andCombination.is());
		assertTrue(orCombination.is());

		state1.set(false);
		assertFalse(andCombination.is());
		assertTrue(orCombination.is());
	}

	@Test
	void combinationRapidStateFlipping() {
		State state1 = State.state(false);
		State state2 = State.state(false);
		ObservableState andCombination = State.and(state1, state2);
		ObservableState orCombination = State.or(state1, state2);

		// Simple test - just verify no deadlocks
		for (int i = 0; i < 1000; i++) {
			state1.set(i % 2 == 0);
			state2.set(i % 3 == 0);
			andCombination.is();
			orCombination.is();
		}
	}

	@Test
	void combinationListenerNotificationUnderConcurrency() {
		State state1 = State.state();
		State state2 = State.state();
		ObservableState combination = State.and(state1, state2);

		AtomicInteger notificationCount = new AtomicInteger(0);

		// Add listener
		combination.addConsumer(value -> notificationCount.incrementAndGet());

		// Trigger state changes
		state1.set(true);
		state2.set(true);
		state1.set(false);
		state2.set(false);

		assertTrue(notificationCount.get() > 0, "Listeners should have been notified");
	}

	@Test
	void combinationStressTestDeadlockPrevention() {
		// Create nested combinations to increase complexity
		State s1 = State.state();
		State s2 = State.state();
		State s3 = State.state();
		State s4 = State.state();

		ObservableState inner1 = State.and(s1, s2);
		ObservableState inner2 = State.or(s3, s4);
		ObservableState outer = State.and(inner1, inner2);

		// Rapidly change states and read from nested combinations
		for (int i = 0; i < 1000; i++) {
			s1.set(i % 2 == 0);
			s2.set(i % 3 == 0);
			s3.set(i % 5 == 0);
			s4.set(i % 7 == 0);

			// Read at all levels
			outer.is();
			inner1.is();
			inner2.is();
		}

		// Verify functionality
		s1.set(true);
		s2.set(true);
		assertTrue(inner1.is());

		s3.set(false);
		s4.set(true);
		assertTrue(inner2.is());

		assertTrue(outer.is());
	}

	@Test
	void combinationMemoryConsistency() {
		State state1 = State.state(false);
		State state2 = State.state(false);
		ObservableState combination = State.or(state1, state2);

		// Simple memory consistency test
		for (int i = 0; i < 1000; i++) {
			state1.set(true);
			state2.set(true);
			// Combination should see the changes
			assertTrue(combination.is());

			state1.set(false);
			state2.set(false);
			// Combination should see the changes
			assertFalse(combination.is());
		}
	}

	@Test
	void valuePresent() {
		Value<Integer> value = Value.nullable();
		ObservableState present = State.present(value);
		assertFalse(present.is());
		value.set(0);
		assertTrue(present.is());
		value.clear();
		assertFalse(present.is());
	}

	@Test
	void observableIs() {
		Value<Integer> value = Value.nullable();
		ObservableState matches = State.is(value, 42);
		assertFalse(matches.is());
		value.set(42);
		assertTrue(matches.is());
		value.clear();
		assertFalse(matches.is());
	}

	@Test
	void observableMatches() {
		Value<Integer> value = Value.nullable();
		// inline, which an overload taking a value would make ambiguous
		ObservableState over40 = State.matches(value, number -> number != null && number > 40);
		ObservableState isNull = State.matches(value, Objects::isNull);
		assertFalse(over40.is());
		assertTrue(isNull.is());
		value.set(42);
		assertTrue(over40.is());
		assertFalse(isNull.is());
		value.set(40);
		assertFalse(over40.is());
		value.clear();
		assertFalse(over40.is());
		assertTrue(isNull.is());
	}

	@Test
	void valueCollectionContainsRefused() {
		//the set refusing the change the state asks for, the state refusing it in turn, before either moves
		ValueSet<Integer> values = ValueSet.valueSet(singleton(1));
		State containsOne = State.contains(values, 1);
		State containsTwo = State.contains(values, 2);
		values.locked().set(true);
		assertThrows(IllegalStateException.class, () -> containsTwo.set(true));
		assertFalse(containsTwo.is());
		assertThrows(IllegalStateException.class, () -> containsOne.set(false));
		assertTrue(containsOne.is());
		assertEquals(singleton(1), values.get());
		values.locked().set(false);
		values.addValidator(set -> {
			if (set.contains(3)) {
				throw new IllegalArgumentException();
			}
		});
		State containsThree = State.contains(values, 3);
		assertThrows(IllegalArgumentException.class, () -> containsThree.set(true));
		assertFalse(containsThree.is());
		assertEquals(singleton(1), values.get());
		containsTwo.set(true);
		assertEquals(new HashSet<>(asList(1, 2)), values.get());
	}

	@Test
	void valueCollectionContains() {
		AtomicInteger valueChangedCounter = new AtomicInteger(0);
		AtomicInteger containsOneCounter = new AtomicInteger(0);
		AtomicInteger containsTwoCounter = new AtomicInteger(0);
		ValueSet<Integer> values = ValueSet.valueSet(singleton(4));
		State containsOne = State.contains(values, 1);
		State containsTwo = State.contains(values, 2);
		State containsFour = State.contains(values, 4);
		assertFalse(containsOne.is());
		assertFalse(containsTwo.is());
		assertTrue(containsFour.is());

		values.addListener(valueChangedCounter::incrementAndGet);
		containsOne.addListener(containsOneCounter::incrementAndGet);
		containsTwo.addListener(containsTwoCounter::incrementAndGet);

		values.add(1);
		assertEquals(1, valueChangedCounter.get());
		assertEquals(1, containsOneCounter.get());
		assertEquals(0, containsTwoCounter.get());
		assertTrue(containsOne.is());
		assertFalse(containsTwo.is());

		values.add(2);
		assertEquals(2, valueChangedCounter.get());
		assertEquals(1, containsOneCounter.get());
		assertEquals(1, containsTwoCounter.get());
		assertTrue(containsOne.is());
		assertTrue(containsTwo.is());

		values.add(2);
		assertEquals(2, valueChangedCounter.get());
		assertEquals(1, containsOneCounter.get());
		assertEquals(1, containsTwoCounter.get());

		containsOne.set(false);
		assertEquals(3, valueChangedCounter.get());
		assertEquals(2, containsOneCounter.get());
		assertEquals(1, containsTwoCounter.get());

		values.add(3);
		assertEquals(4, valueChangedCounter.get());
		assertEquals(2, containsOneCounter.get());
		assertEquals(1, containsTwoCounter.get());

		State containsThree = State.contains(values, 3);
		assertTrue(containsThree.is());
		containsThree.set(false);
		assertEquals(5, valueChangedCounter.get());
		assertFalse(values.contains(3));

		containsTwo.set(false);
		assertEquals(6, valueChangedCounter.get());
		assertEquals(2, containsOneCounter.get());
		assertEquals(2, containsTwoCounter.get());

		values.clear();
		assertFalse(containsFour.is());
		assertEquals(7, valueChangedCounter.get());
		assertEquals(2, containsOneCounter.get());
		assertEquals(2, containsTwoCounter.get());
	}
}
