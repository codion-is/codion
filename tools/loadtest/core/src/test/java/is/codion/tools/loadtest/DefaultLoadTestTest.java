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
package is.codion.tools.loadtest;

import is.codion.common.utilities.user.User;
import is.codion.tools.loadtest.LoadTest.ApplicationRunner;
import is.codion.tools.loadtest.LoadTest.ScenarioStatistics;
import is.codion.tools.loadtest.Scenario.Performer;
import is.codion.tools.loadtest.Scenario.Result;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;

import static java.util.Arrays.asList;
import static java.util.Collections.synchronizedList;
import static org.junit.jupiter.api.Assertions.*;

public final class DefaultLoadTestTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final Scenario<Object> SCENARIO = Scenario.scenario(new Performer<Object>() {
		int counter = 0;

		@Override
		public void perform(Object application) throws Exception {
			if (counter++ % 2 == 0) {
				throw new Exception();
			}
		}
	});

	private static final Scenario<Object> SCENARIO_II = Scenario.scenario(application -> {});

	@Test
	void thinkTimeInEitherOrder() {
		// both above the default maximum, then both below the default minimum
		LoadTest<Object> slow = builder()
						.minimumThinkTime(10_000)
						.maximumThinkTime(20_000)
						.build();
		assertEquals(10_000, slow.thinkTime().minimum().get());
		assertEquals(20_000, slow.thinkTime().maximum().get());
		LoadTest<Object> fast = builder()
						.maximumThinkTime(800)
						.minimumThinkTime(200)
						.build();
		assertEquals(200, fast.thinkTime().minimum().get());
		assertEquals(800, fast.thinkTime().maximum().get());
		// the two compared once both are known, a default included
		LoadTest.Builder<Object> reversed = builder()
						.minimumThinkTime(800)
						.maximumThinkTime(200);
		assertThrows(IllegalArgumentException.class, reversed::build);
		LoadTest.Builder<Object> aboveDefault = builder()
						.minimumThinkTime(LoadTest.DEFAULT_MAXIMUM_THINKTIME + 1);
		assertThrows(IllegalArgumentException.class, aboveDefault::build);
		slow.shutdown();
		fast.shutdown();
	}

	@Test
	void scenariosReplaced() {
		List<Scenario<Object>> scenarios = new ArrayList<>(asList(SCENARIO));
		LoadTest.Builder<Object> builder = builder()
						.scenarios(asList(SCENARIO, SCENARIO_II))
						.scenarios(scenarios);
		// copied, so as they were when given
		scenarios.add(SCENARIO_II);
		LoadTest<Object> loadTest = builder.build();
		assertEquals(1, loadTest.scenarios().size());
		assertTrue(loadTest.scenarios().contains(SCENARIO));
		loadTest.shutdown();
	}

	@Test
	void invalidBuilderValues() {
		assertThrows(IllegalArgumentException.class, () -> builder().minimumThinkTime(0));
		assertThrows(IllegalArgumentException.class, () -> builder().maximumThinkTime(0));
		assertThrows(IllegalArgumentException.class, () -> builder().loginDelayFactor(0));
		assertThrows(IllegalArgumentException.class, () -> builder().applicationBatchSize(0));
	}

	@Test
	void test() throws Exception {
		LoadTest<Object> model = LoadTest.builder()
						.createApplication(user -> new Object())
						.closeApplication(object -> {})
						.user(UNIT_TEST_USER)
						.scenarios(asList(SCENARIO, SCENARIO_II))
						.minimumThinkTime(25)
						.maximumThinkTime(50)
						.loginDelayFactor(2)
						.applicationBatchSize(2)
						.build();
		Map<String, List<Scenario.Result>> results = new HashMap<>();
		model.result().addConsumer(result -> results.computeIfAbsent(result.scenario(), scenarioName -> new ArrayList<>()).add(result));
		assertEquals(2, model.applications().batchSize().get());

		assertEquals(2, model.applications().loginDelayFactor().get());
		model.applications().loginDelayFactor().set(3);
		assertEquals(3, model.applications().loginDelayFactor().get());
		assertEquals(2, model.applications().batchSize().get());

		assertEquals(25, model.thinkTime().minimum().get());
		assertEquals(50, model.thinkTime().maximum().get());
		model.thinkTime().maximum().set(40);
		model.thinkTime().minimum().set(20);
		assertEquals(20, model.thinkTime().minimum().get());
		assertEquals(40, model.thinkTime().maximum().get());

		model.applications().batchSize().set(5);
		assertTrue(model.scenarios().contains(SCENARIO));
		model.applications().user().set(UNIT_TEST_USER);
		assertEquals(UNIT_TEST_USER, model.applications().user().get());
		assertNotNull(model.randomizer());
		model.randomizer().weight(SCENARIO).set(2);
		model.randomizer().enabled(SCENARIO_II).set(false);
		model.applications().addBatch();
		Thread.sleep(500);
		model.paused().set(true);
		Thread.sleep(200);
		model.paused().set(false);
		assertEquals(5, model.applications().count().get());
		assertNull(results.get(SCENARIO_II.name()));
		assertFalse(results.get(SCENARIO.name()).isEmpty());

		model.applications().removeBatch();
		assertEquals(0, model.applications().count().get());

		results.values().forEach(result -> assertFalse(result.isEmpty()));

		AtomicInteger exitCounter = new AtomicInteger();
		model.shuttingDown().addListener(exitCounter::incrementAndGet);
		model.shutdown();
		assertEquals(1, exitCounter.get());
	}

	@Test
	void setLoginDelayFactorNegative() {
		LoadTest<Object> model = LoadTest.builder()
						.createApplication(user -> new Object())
						.closeApplication(object -> {})
						.user(User.user("test"))
						.build();
		assertThrows(IllegalArgumentException.class, () -> model.applications().loginDelayFactor().set(-1));
	}

	@Test
	void applicationKeepsRunning() throws Exception {
		AtomicInteger created = new AtomicInteger();
		AtomicInteger runs = new AtomicInteger();
		CountDownLatch latch = new CountDownLatch(10);
		LoadTest<Object> model = LoadTest.builder()
						.createApplication(user -> {
							if (created.incrementAndGet() == 1) {
								throw new AssertionError("create");
							}
							return new Object();
						})
						.closeApplication(object -> {})
						.user(UNIT_TEST_USER)
						.minimumThinkTime(1)
						.maximumThinkTime(1)
						.applicationBatchSize(1)
						.scenarios(asList(Scenario.scenario(application -> {
							latch.countDown();
							if (runs.incrementAndGet() % 2 == 0) {
								throw new AssertionError("perform");
							}
						})))
						.build();
		model.result().addConsumer(result -> {
			throw new IllegalStateException("consumer");
		});
		model.applications().addBatch();
		assertTrue(latch.await(10, TimeUnit.SECONDS));
		assertEquals(2, created.get());
		ApplicationRunner runner = model.applications().runners().iterator().next();
		assertEquals(LoadTest.INITIALIZATION, runner.results().get(0).scenario());
		assertFalse(runner.results().get(0).successful());
		assertTrue(runner.results().get(1).successful());
		model.shutdown();
	}

	@Test
	void initializationIsReported() throws Exception {
		List<Result> results = synchronizedList(new ArrayList<>());
		CountDownLatch latch = new CountDownLatch(3);
		LoadTest<Object> model = LoadTest.builder()
						.createApplication(user -> {
							sleep();
							if (results.isEmpty()) {
								throw new IllegalStateException("create");
							}
							return new Object();
						})
						.closeApplication(object -> {})
						.user(UNIT_TEST_USER)
						.minimumThinkTime(1)
						.maximumThinkTime(1)
						.applicationBatchSize(1)
						.scenarios(asList(SCENARIO_II))
						.build();
		model.result().addConsumer(result -> {
			results.add(result);
			latch.countDown();
		});
		model.applications().addBatch();
		assertTrue(latch.await(10, TimeUnit.SECONDS));
		model.shutdown();

		assertEquals(LoadTest.INITIALIZATION, results.get(0).scenario());
		assertFalse(results.get(0).successful());
		assertTrue(results.get(0).duration() >= 5000);
		assertEquals(LoadTest.INITIALIZATION, results.get(1).scenario());
		assertTrue(results.get(1).successful());
		assertTrue(results.get(1).duration() >= 5000);
		assertEquals(SCENARIO_II.name(), results.get(2).scenario());

		ScenarioStatistics statistics = model.statistics().scenario(LoadTest.INITIALIZATION);
		assertEquals(1, statistics.successful().count());
		assertEquals(results.get(1).duration(), statistics.successful().maximum());
		assertEquals(1, statistics.failed().count());
		assertEquals(results.get(0).duration(), statistics.failed().maximum());
		assertEquals(asList(results.get(0)), statistics.failures());
	}

	@Test
	void applicationsRunConcurrently() throws Exception {
		int applicationCount = Runtime.getRuntime().availableProcessors() * 2 + 20;
		CountDownLatch running = new CountDownLatch(applicationCount);
		LoadTest<Object> model = LoadTest.builder()
						.createApplication(user -> new Object())
						.closeApplication(object -> {})
						.user(UNIT_TEST_USER)
						.minimumThinkTime(1)
						.maximumThinkTime(1)
						.applicationBatchSize(applicationCount)
						.scenarios(asList(Scenario.scenario(application -> {
							// Each application waits here until all of them are running
							running.countDown();
							running.await(30, TimeUnit.SECONDS);
						})))
						.build();
		model.applications().addBatch();
		assertTrue(running.await(10, TimeUnit.SECONDS));
		model.shutdown();
	}

	@Test
	void running() throws Exception {
		AtomicInteger started = new AtomicInteger();
		AtomicInteger finished = new AtomicInteger();
		AtomicInteger reported = new AtomicInteger();
		CountDownLatch running = new CountDownLatch(20);
		CountDownLatch finish = new CountDownLatch(1);
		LoadTest<Object> model = LoadTest.builder()
						.createApplication(user -> new Object())
						.closeApplication(object -> {})
						.user(UNIT_TEST_USER)
						.minimumThinkTime(1)
						.maximumThinkTime(1)
						.applicationBatchSize(20)
						.scenarios(asList(Scenario.scenario(application -> {
							started.incrementAndGet();
							running.countDown();
							finish.await(10, TimeUnit.SECONDS);
							finished.incrementAndGet();
						})))
						.build();
		model.result().addConsumer(result -> {
			if (!result.scenario().equals(LoadTest.INITIALIZATION)) {
				reported.incrementAndGet();
			}
		});
		assertEquals(0, model.applications().running());
		model.applications().addBatch();
		assertTrue(running.await(10, TimeUnit.SECONDS));
		assertEquals(20, model.applications().running());
		model.paused().set(true);
		assertEquals(20, model.applications().running());
		finish.countDown();

		for (int i = 0; i < 100; i++) {
			while (model.applications().running() > 0) {
				Thread.sleep(1);
			}
			// Paused and none running, every run has finished and been reported
			int runs = started.get();
			assertEquals(runs, finished.get());
			assertEquals(runs, reported.get());
			assertEquals(runs, model.scenarios().stream()
							.mapToLong(scenario -> model.statistics().scenario(scenario.name()).successful().count())
							.sum());
			Thread.sleep(1);
			assertEquals(runs, started.get());
			model.paused().set(false);
			Thread.sleep(1);
			model.paused().set(true);
		}
		assertTrue(started.get() > 20);
		model.shutdown();
	}

	@Test
	void shutdownClosesWaitingApplications() throws Exception {
		int hour = 3_600_000;
		CountDownLatch created = new CountDownLatch(10);
		AtomicInteger closed = new AtomicInteger();
		LoadTest<Object> model = LoadTest.builder()
						.createApplication(user -> {
							created.countDown();
							return new Object();
						})
						.closeApplication(object -> {
							if (closed.incrementAndGet() == 1) {
								throw new IllegalStateException("close");
							}
						})
						.user(UNIT_TEST_USER)
						.minimumThinkTime(1)
						.maximumThinkTime(1)
						.applicationBatchSize(10)
						.scenarios(asList(SCENARIO_II))
						.build();
		model.applications().addBatch();
		assertTrue(created.await(10, TimeUnit.SECONDS));
		model.thinkTime().maximum().set(hour);
		model.thinkTime().minimum().set(hour);
		// Never created
		model.applications().addBatch();
		assertTimeoutPreemptively(Duration.ofSeconds(10), model::shutdown);
		assertEquals(10, closed.get());
		assertEquals(0, model.applications().count().get());
	}

	@Test
	void stoppedApplicationIsClosedAfterItsRun() throws Exception {
		CountDownLatch running = new CountDownLatch(1);
		CountDownLatch finish = new CountDownLatch(1);
		CountDownLatch closed = new CountDownLatch(1);
		List<String> events = synchronizedList(new ArrayList<>());
		LoadTest<Object> model = LoadTest.builder()
						.createApplication(user -> new Object())
						.closeApplication(object -> {
							events.add("closed");
							closed.countDown();
						})
						.user(UNIT_TEST_USER)
						.minimumThinkTime(1)
						.maximumThinkTime(1)
						.applicationBatchSize(1)
						.scenarios(asList(Scenario.scenario(application -> {
							running.countDown();
							finish.await(10, TimeUnit.SECONDS);
							events.add("finished");
						})))
						.build();
		model.applications().addBatch();
		assertTrue(running.await(10, TimeUnit.SECONDS));
		ApplicationRunner runner = model.applications().runners().iterator().next();
		model.applications().removeBatch();
		runner.stop();
		assertTrue(runner.stopped());
		assertFalse(closed.await(100, TimeUnit.MILLISECONDS));
		finish.countDown();
		assertTrue(closed.await(10, TimeUnit.SECONDS));
		model.shutdown();
		assertEquals(asList("finished", "closed"), events);
	}

	@Test
	void functionsOfSubtypesAndSupertypes() {
		Function<User, String> createApplication = user -> "application";
		Consumer<Object> closeApplication = application -> {};
		LoadTest<CharSequence> model = LoadTest.builder()
						.<CharSequence>createApplication(createApplication)
						.closeApplication(closeApplication)
						.user(User.user("test"))
						.build();
		assertNotNull(model);
		Consumer<Object> run = application -> {};
		Scenario<CharSequence> scenario = Scenario.builder()
						.performer((CharSequence application) -> {})
						.beforeRun(run)
						.afterRun(run)
						.build();
		assertNotNull(scenario);
	}

	private static void sleep() {
		try {
			Thread.sleep(5);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static LoadTest.Builder<Object> builder() {
		return LoadTest.builder()
						.createApplication(user -> new Object())
						.closeApplication(object -> {});
	}
}
