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
 * Copyright (c) 2010 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.tools.loadtest.model;

import is.codion.common.model.component.table.FilterTableModel.TableColumns;
import is.codion.common.utilities.format.LocaleDateTimePattern;
import is.codion.common.utilities.user.User;
import is.codion.tools.loadtest.LoadTest;
import is.codion.tools.loadtest.Scenario;
import is.codion.tools.loadtest.Scenario.Performer;
import is.codion.tools.loadtest.Scenario.Result;
import is.codion.tools.loadtest.model.LoadTestModel.ApplicationRow;

import org.jfree.data.xy.IntervalXYDataset;
import org.jfree.data.xy.XYDataset;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static is.codion.tools.loadtest.Scenario.scenario;
import static is.codion.tools.loadtest.model.LoadTestModel.loadTestModel;
import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.*;

public class DefaultLoadTestModelTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final Scenario<Object> SCENARIO = scenario(new Performer<Object>() {
		int counter = 0;

		@Override
		public void perform(Object application) throws Exception {
			if (counter++ % 2 == 0) {
				throw new Exception();
			}
		}
	});

	private static final Scenario<Object> SCENARIO_II = scenario(application -> {});

	@Test
	void test() throws Exception {
		LoadTest<Object> loadTest = LoadTest.builder()
						.createApplication(user -> new Object())
						.closeApplication(object -> {})
						.user(UNIT_TEST_USER)
						.scenarios(asList(SCENARIO, SCENARIO_II))
						.minimumThinkTime(25)
						.maximumThinkTime(50)
						.loginDelayFactor(2)
						.applicationBatchSize(2)
						.build();
		LoadTestModel<Object> model = loadTestModel(loadTest);
		assertEquals(2, loadTest.applications().batchSize().get());
		model.chartStatistics().set(true);

		assertNotNull(model.memoryUsageDataset());
		assertNotNull(model.numberOfApplicationsDataset());
		assertNotNull(model.thinkTimeDataset());
		assertNotNull(model.scenarioDataset());

		assertEquals(2, loadTest.applications().loginDelayFactor().get());
		loadTest.applications().loginDelayFactor().set(3);
		assertEquals(3, loadTest.applications().loginDelayFactor().get());
		assertEquals(2, loadTest.applications().batchSize().get());

		assertEquals(25, loadTest.thinkTime().minimum().get());
		assertEquals(50, loadTest.thinkTime().maximum().get());
		loadTest.thinkTime().maximum().set(40);
		loadTest.thinkTime().minimum().set(20);
		assertEquals(20, loadTest.thinkTime().minimum().get());
		assertEquals(40, loadTest.thinkTime().maximum().get());

		loadTest.applications().batchSize().set(5);
		assertTrue(loadTest.scenarios().contains(SCENARIO));
		loadTest.applications().user().set(UNIT_TEST_USER);
		assertEquals(UNIT_TEST_USER, loadTest.applications().user().get());
		assertNotNull(loadTest.randomizer());
		loadTest.randomizer().weight(SCENARIO).set(2);
		loadTest.randomizer().enabled(SCENARIO_II).set(false);
		loadTest.applications().addBatch();
		Thread.sleep(500);
		loadTest.paused().set(true);
		Thread.sleep(200);
		loadTest.paused().set(false);
		assertEquals(5, loadTest.applications().count().get());

		model.applicationTableModel().items().refresh();
		model.applicationTableModel().selection().index().set(0);
		model.removeSelectedApplications();
//    assertEquals(4, loadTest.applicationCount().get()); //todo flaky in CI

		model.clearCharts();
		loadTest.applications().removeBatch();
//    assertEquals(0, loadTest.applicationCount().get()); //flaky in CI

		AtomicInteger exitCounter = new AtomicInteger();
		loadTest.shuttingDown().addListener(exitCounter::incrementAndGet);
		loadTest.shutdown();
		assertEquals(1, exitCounter.get());
	}

	@Test
	void applicationColumns() {
		TableColumns<ApplicationRow, String> columns = loadTestModel(LoadTest.builder()
						.createApplication(user -> new Object())
						.closeApplication(object -> {})
						.user(UNIT_TEST_USER)
						.build())
						.applicationTableModel().columns();
		List<Result> results = new ArrayList<>();
		ApplicationRow row = new ApplicationRow() {
			@Override
			public String name() {
				return "Application";
			}

			@Override
			public String username() {
				return "scott";
			}

			@Override
			public LocalDateTime created() {
				return LocalDateTime.of(2026, 12, 25, 13, 5, 7);
			}

			@Override
			public List<Result> results() {
				return results;
			}
		};
		// including the seconds
		assertEquals(LocaleDateTimePattern.builder()
						.hoursMinutesSeconds()
						.build()
						.formatter()
						.format(row.created()), columns.formatted(row, ApplicationRow.CREATED));
		assertNull(columns.value(row, ApplicationRow.DURATION));
		results.add(Result.success("first", 0, 7));
		results.add(Result.failure("second", 0, 1234567, new Exception("message")));
		// the last one
		assertEquals("second", columns.value(row, ApplicationRow.SCENARIO));
		assertEquals("message", columns.value(row, ApplicationRow.MESSAGE));
		assertEquals(1234567L, columns.value(row, ApplicationRow.DURATION));
		// the number as it is, for copying and exporting, the panel formatting the one displayed
		assertEquals("1234567", columns.formatted(row, ApplicationRow.DURATION));
	}

	@Test
	void chartStatistics() throws Exception {
		// Run before the chart statistics are enabled
		CountDownLatch before = new CountDownLatch(5);
		Scenario<Object> beforeScenario = Scenario.builder()
						.performer(application -> before.countDown())
						.name("before")
						.build();
		// Two successful runs of at least 5 milliseconds, one failed
		CountDownLatch during = new CountDownLatch(3);
		AtomicReference<LoadTest<Object>> loadTestReference = new AtomicReference<>();
		Scenario<Object> duringScenario = Scenario.builder()
						.performer(application -> {
							during.countDown();
							if (during.getCount() == 1) {
								throw new Exception();
							}
							Thread.sleep(5);
						})
						.name("during")
						.afterRun(application -> {
							if (during.getCount() == 0) {
								loadTestReference.get().randomizer().items().forEach(item -> item.enabled().set(false));
							}
						})
						.build();
		LoadTest<Object> loadTest = LoadTest.builder()
						.createApplication(user -> new Object())
						.closeApplication(object -> {})
						.user(UNIT_TEST_USER)
						.scenarios(asList(beforeScenario, duringScenario))
						.minimumThinkTime(1)
						.maximumThinkTime(1)
						.applicationBatchSize(1)
						.build();
		loadTestReference.set(loadTest);
		LoadTestModel<Object> model = loadTestModel(loadTest);
		model.chartUpdateInterval().set(100);
		loadTest.randomizer().enabled(duringScenario).set(false);
		loadTest.applications().addBatch();
		assertTrue(before.await(10, TimeUnit.SECONDS));
		loadTest.randomizer().enabled(beforeScenario).set(false);
		Thread.sleep(100);

		model.chartStatistics().set(true);
		loadTest.randomizer().enabled(duringScenario).set(true);

		XYDataset rates = model.scenarioDataset();
		XYDataset failureRates = model.scenarioFailureDataset();
		long timeout = System.currentTimeMillis() + 20_000;
		while (rates.getItemCount(rates.indexOf("during")) == 0 || rates.getYValue(rates.indexOf("during"), 0) == 0) {
			assertTrue(System.currentTimeMillis() < timeout);
			Thread.sleep(50);
		}
		model.chartStatistics().set(false);
		loadTest.shutdown();

		// The first interval is a little more than 5 seconds
		assertEquals(0.38, rates.getYValue(rates.indexOf("during"), 0), 0.1);
		assertEquals(0.19, failureRates.getYValue(failureRates.indexOf("during"), 0), 0.05);
		assertEquals(0, rates.getYValue(rates.indexOf("before"), 0));

		// The duration is that of the successful runs, in microseconds
		IntervalXYDataset durations = model.scenarioDurationDataset("during");
		assertTrue(durations.getStartYValue(0, 0) >= 5000);
		assertTrue(durations.getYValue(0, 0) >= durations.getStartYValue(0, 0));
		assertTrue(durations.getEndYValue(0, 0) >= durations.getYValue(0, 0));
		// The 95th percentile
		assertEquals(durations.getEndYValue(0, 0), durations.getYValue(1, 0));
		assertEquals(0, model.scenarioDurationDataset("before").getItemCount(0));
		assertEquals(0, model.scenarioDurationDataset("before").getItemCount(1));
		model.clearCharts();
		assertEquals(0, durations.getItemCount(0));
		assertEquals(0, durations.getItemCount(1));
	}

	@Test
	void setUpdateIntervalNegative() {
		LoadTest<Object> loadTest = LoadTest.builder()
						.createApplication(user -> new Object())
						.closeApplication(object -> {})
						.user(User.user("test"))
						.build();
		LoadTestModel<Object> model = loadTestModel(loadTest);
		assertThrows(IllegalArgumentException.class, () -> model.chartUpdateInterval().set(-1));
	}
}
