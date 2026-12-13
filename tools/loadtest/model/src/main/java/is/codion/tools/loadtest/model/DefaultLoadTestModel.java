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
package is.codion.tools.loadtest.model;

import is.codion.common.model.component.table.FilterTableModel.TableColumns;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.scheduler.TaskScheduler;
import is.codion.swing.common.model.component.table.SwingFilterTableModel;
import is.codion.tools.loadtest.LoadTest;
import is.codion.tools.loadtest.LoadTest.ApplicationRunner;
import is.codion.tools.loadtest.LoadTest.Durations;
import is.codion.tools.loadtest.LoadTest.Statistics;
import is.codion.tools.loadtest.Scenario;
import is.codion.tools.loadtest.Scenario.Result;

import org.jfree.data.xy.IntervalXYDataset;
import org.jfree.data.xy.XYDataset;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;
import org.jfree.data.xy.YIntervalSeries;
import org.jfree.data.xy.YIntervalSeriesCollection;

import java.lang.management.ManagementFactory;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static java.lang.System.currentTimeMillis;
import static java.util.Arrays.asList;
import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toList;

final class DefaultLoadTestModel<T> implements LoadTestModel<T> {

	private static final int DEFAULT_CHART_DATA_UPDATE_INTERVAL_MS = 2000;
	private static final double HUNDRED = 100d;
	private static final double THOUSAND = 1000d;
	private static final double K = 1024;
	private static final Runtime RUNTIME = Runtime.getRuntime();

	private final LoadTest<T> loadTest;

	private final SwingFilterTableModel<ApplicationRow, String> applicationTableModel;
	private final State chartStatistics = State.state();
	private final State autoRefreshApplications = State.state(true);
	private final ObservableState chartUpdateSchedulerEnabled;
	private final ObservableState applicationsRefreshSchedulerEnabled;
	private final ChartUpdateTask chartUpdateTask;
	private final TaskScheduler chartUpdateScheduler;
	private final TaskScheduler applicationsRefreshScheduler;

	private final XYSeriesCollection scenarioFailureCollection = new XYSeriesCollection();

	private final XYSeries minimumThinkTimeSeries = new XYSeries("Minimum think time");
	private final XYSeries maximumThinkTimeSeries = new XYSeries("Maximum think time");
	private final XYSeriesCollection thinkTimeCollection = new XYSeriesCollection();

	private final XYSeries numberOfApplicationsSeries = new XYSeries("Application count");
	private final XYSeries runningApplicationsSeries = new XYSeries("Running");
	private final XYSeriesCollection numberOfApplicationsCollection = new XYSeriesCollection();

	private final XYSeriesCollection scenarioCollection = new XYSeriesCollection();

	private final XYSeries totalMemoryCollection = new XYSeries("Total");
	private final XYSeries usedMemoryCollection = new XYSeries("Used");
	private final XYSeries maxMemoryCollection = new XYSeries("Available");
	private final XYSeriesCollection memoryUsageCollection = new XYSeriesCollection();
	private final Collection<XYSeries> usageSeries = new ArrayList<>();
	// The average, minimum and maximum, and the 95th percentile
	private final Map<String, YIntervalSeriesCollection> durationSeries = new HashMap<>();
	private final Collection<XYSeries> failureSeries = new ArrayList<>();
	private final XYSeries systemLoadSeries = new XYSeries("System Load");
	private final XYSeries processLoadSeries = new XYSeries("Process Load");
	private final XYSeriesCollection systemLoadCollection = new XYSeriesCollection();

	DefaultLoadTestModel(LoadTest<T> loadTest) {
		this.loadTest = requireNonNull(loadTest);
		applicationTableModel = SwingFilterTableModel.builder()
						.columns(new ApplicationColumns())
						.items(new ApplicationItems())
						.build();
		chartUpdateSchedulerEnabled = State.and(loadTest.paused().not(), chartStatistics);
		applicationsRefreshSchedulerEnabled = State.and(autoRefreshApplications);
		initializeChartModels();
		chartUpdateTask = new ChartUpdateTask();
		chartUpdateScheduler = TaskScheduler.builder()
						.task(chartUpdateTask)
						.interval(DEFAULT_CHART_DATA_UPDATE_INTERVAL_MS, TimeUnit.MILLISECONDS)
						.build();
		applicationsRefreshScheduler = TaskScheduler.builder()
						.task(applicationTableModel.items()::refresh)
						.interval(DEFAULT_CHART_DATA_UPDATE_INTERVAL_MS, TimeUnit.MILLISECONDS)
						.start();
		bindEvents();
	}

	@Override
	public LoadTest<T> loadTest() {
		return loadTest;
	}

	@Override
	public void removeSelectedApplications() {
		applicationTableModel.selection().items().get().stream()
						.map(DefaultApplicationRow.class::cast)
						.forEach(application -> loadTest.applications().stop(application.applicationRunner));
	}

	@Override
	public SwingFilterTableModel<ApplicationRow, String> applicationTableModel() {
		return applicationTableModel;
	}

	@Override
	public IntervalXYDataset scenarioDurationDataset(String name) {
		YIntervalSeriesCollection durations = durationSeries.get(requireNonNull(name));
		if (durations == null) {
			throw new IllegalArgumentException("Unknown scenario: " + name);
		}

		return durations;
	}

	@Override
	public XYDataset thinkTimeDataset() {
		return thinkTimeCollection;
	}

	@Override
	public XYDataset numberOfApplicationsDataset() {
		return numberOfApplicationsCollection;
	}

	@Override
	public XYDataset scenarioDataset() {
		return scenarioCollection;
	}

	@Override
	public XYDataset scenarioFailureDataset() {
		return scenarioFailureCollection;
	}

	@Override
	public XYDataset memoryUsageDataset() {
		return memoryUsageCollection;
	}

	@Override
	public XYDataset systemLoadDataset() {
		return systemLoadCollection;
	}

	@Override
	public void clearCharts() {
		minimumThinkTimeSeries.clear();
		maximumThinkTimeSeries.clear();
		numberOfApplicationsSeries.clear();
		runningApplicationsSeries.clear();
		totalMemoryCollection.clear();
		usedMemoryCollection.clear();
		maxMemoryCollection.clear();
		systemLoadSeries.clear();
		processLoadSeries.clear();
		for (XYSeries series : usageSeries) {
			series.clear();
		}
		for (XYSeries series : failureSeries) {
			series.clear();
		}
		for (YIntervalSeriesCollection series : durationSeries.values()) {
			series.getSeries(0).clear();
			series.getSeries(1).clear();
		}
	}

	@Override
	public Value<Integer> chartUpdateInterval() {
		return chartUpdateScheduler.interval();
	}

	@Override
	public State chartStatistics() {
		return chartStatistics;
	}

	@Override
	public State autoRefreshApplications() {
		return autoRefreshApplications;
	}

	private void initializeChartModels() {
		thinkTimeCollection.addSeries(minimumThinkTimeSeries);
		thinkTimeCollection.addSeries(maximumThinkTimeSeries);
		numberOfApplicationsCollection.addSeries(numberOfApplicationsSeries);
		numberOfApplicationsCollection.addSeries(runningApplicationsSeries);
		memoryUsageCollection.addSeries(maxMemoryCollection);
		memoryUsageCollection.addSeries(totalMemoryCollection);
		memoryUsageCollection.addSeries(usedMemoryCollection);
		systemLoadCollection.addSeries(systemLoadSeries);
		systemLoadCollection.addSeries(processLoadSeries);
		for (Scenario<T> scenario : loadTest.scenarios()) {
			XYSeries series = new XYSeries(scenario.name());
			scenarioCollection.addSeries(series);
			usageSeries.add(series);
			YIntervalSeriesCollection durations = new YIntervalSeriesCollection();
			durations.addSeries(new YIntervalSeries(scenario.name()));
			durations.addSeries(new YIntervalSeries("95th percentile"));
			durationSeries.put(scenario.name(), durations);
			XYSeries failSeries = new XYSeries(scenario.name());
			scenarioFailureCollection.addSeries(failSeries);
			failureSeries.add(failSeries);
		}
	}

	private void bindEvents() {
		loadTest.shuttingDown().addListener(() -> {
			applicationsRefreshScheduler.stop();
			chartUpdateScheduler.stop();
		});
		TaskSchedulerController chartUpdateController = new TaskSchedulerController(chartUpdateScheduler);
		chartUpdateSchedulerEnabled.addConsumer(enabled -> {
			// The time paused or without chart statistics is not a part of the interval
			chartUpdateTask.startInterval();
			chartUpdateController.accept(enabled);
		});
		applicationsRefreshSchedulerEnabled.addConsumer(new TaskSchedulerController(applicationsRefreshScheduler));
	}

	private static double systemCpuLoad() {
		return ((com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean()).getCpuLoad();
	}

	private static double processCpuLoad() {
		return ((com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean()).getProcessCpuLoad();
	}

	private final class ChartUpdateTask implements Runnable {

		private static final int SCENARIO_UPDATE_INTERVAL = 5;
		private static final double PERCENTILE = 95;

		private Statistics intervalStatistics = loadTest.statistics();
		private long intervalStarted = currentTimeMillis();

		@Override
		public void run() {
			updateChartData();
			updateScenarioChartData();
		}

		private synchronized void startInterval() {
			intervalStatistics = loadTest.statistics();
			intervalStarted = currentTimeMillis();
		}

		private void updateChartData() {
			long time = currentTimeMillis();
			minimumThinkTimeSeries.add(time, loadTest.thinkTime().minimum().get());
			maximumThinkTimeSeries.add(time, loadTest.thinkTime().maximum().get());
			numberOfApplicationsSeries.add(time, loadTest.applications().count().get());
			runningApplicationsSeries.add(time, loadTest.applications().running());
			totalMemoryCollection.add(time, RUNTIME.totalMemory() / K / K);
			usedMemoryCollection.add(time, (RUNTIME.totalMemory() - RUNTIME.freeMemory()) / K / K);
			maxMemoryCollection.add(time, RUNTIME.maxMemory() / K / K);
			systemLoadSeries.add(time, systemCpuLoad() * HUNDRED);
			processLoadSeries.add(time, processCpuLoad() * HUNDRED);
		}

		private synchronized void updateScenarioChartData() {
			long time = currentTimeMillis();
			double elapsedSeconds = (time - intervalStarted) / THOUSAND;
			if (elapsedSeconds < SCENARIO_UPDATE_INTERVAL) {
				return;
			}
			Statistics current = loadTest.statistics();
			Statistics statistics = current.since(intervalStatistics);
			intervalStatistics = current;
			intervalStarted = time;
			for (XYSeries series : usageSeries) {
				series.add(time, statistics.scenario((String) series.getKey()).successful().count() / elapsedSeconds);
			}
			for (XYSeries series : failureSeries) {
				series.add(time, statistics.scenario((String) series.getKey()).failed().count() / elapsedSeconds);
			}
			durationSeries.forEach((scenarioName, series) -> {
				Durations durations = statistics.scenario(scenarioName).successful();
				// No duration without a successful run
				if (durations.count() > 0) {
					long percentile = durations.percentile(PERCENTILE);
					series.getSeries(0).add(time, durations.average(), durations.minimum(), durations.maximum());
					series.getSeries(1).add(time, percentile, percentile, percentile);
				}
			});
		}
	}

	private final class ApplicationItems implements Supplier<Collection<ApplicationRow>> {

		@Override
		public Collection<ApplicationRow> get() {
			return unmodifiableList(loadTest.applications().runners().stream()
							.map(DefaultApplicationRow::new)
							.collect(toList()));
		}
	}

	private static final class TaskSchedulerController implements Consumer<Boolean> {

		private final TaskScheduler taskScheduler;

		private TaskSchedulerController(TaskScheduler taskScheduler) {
			this.taskScheduler = taskScheduler;
		}

		@Override
		public void accept(Boolean enabled) {
			if (enabled) {
				taskScheduler.start();
			}
			else {
				taskScheduler.stop();
			}
		}
	}

	private static final class DefaultApplicationRow implements ApplicationRow {

		private final ApplicationRunner applicationRunner;
		private final String user;
		private final LocalDateTime created;
		private final List<Result> results;

		private DefaultApplicationRow(ApplicationRunner applicationRunner) {
			this.applicationRunner = applicationRunner;
			this.user = applicationRunner.user().username();
			this.created = applicationRunner.created();
			this.results = applicationRunner.results();
		}

		@Override
		public String name() {
			return applicationRunner.name();
		}

		@Override
		public String username() {
			return user;
		}

		@Override
		public LocalDateTime created() {
			return created;
		}

		@Override
		public List<Result> results() {
			return results;
		}

		@Override
		public boolean equals(Object object) {
			if (this == object) {
				return true;
			}
			if (!(object instanceof DefaultLoadTestModel.DefaultApplicationRow)) {
				return false;
			}
			DefaultApplicationRow that = (DefaultApplicationRow) object;

			return applicationRunner == that.applicationRunner;
		}

		@Override
		public int hashCode() {
			return Objects.hash(applicationRunner);
		}
	}

	public static final class ApplicationColumns implements TableColumns<ApplicationRow, String> {

		private static final List<String> IDENTIFIERS = unmodifiableList(asList(
						ApplicationRow.NAME, ApplicationRow.USERNAME, ApplicationRow.SCENARIO,
						ApplicationRow.SUCCESSFUL, ApplicationRow.DURATION, ApplicationRow.EXCEPTION,
						ApplicationRow.MESSAGE, ApplicationRow.CREATED
		));

		@Override
		public List<String> identifiers() {
			return IDENTIFIERS;
		}

		@Override
		public Class<?> type(String identifier) {
			switch (identifier) {
				case ApplicationRow.NAME:
					return String.class;
				case ApplicationRow.USERNAME:
					return String.class;
				case ApplicationRow.SCENARIO:
					return String.class;
				case ApplicationRow.SUCCESSFUL:
					return Boolean.class;
				case ApplicationRow.DURATION:
					return Long.class;
				case ApplicationRow.EXCEPTION:
					return Exception.class;
				case ApplicationRow.MESSAGE:
					return String.class;
				case ApplicationRow.CREATED:
					return LocalDateTime.class;
				default:
					throw new IllegalArgumentException();
			}
		}

		@Override
		public Object value(ApplicationRow application, String identifier) {
			List<Result> results = application.results();
			Result result = results.isEmpty() ? null : results.get(results.size() - 1);
			Exception exception = result == null ? null : result.exception().orElse(null);
			switch (identifier) {
				case ApplicationRow.NAME:
					return application.name();
				case ApplicationRow.USERNAME:
					return application.username();
				case ApplicationRow.SCENARIO:
					return result == null ? null : result.scenario();
				case ApplicationRow.SUCCESSFUL:
					return result == null ? null : result.successful();
				case ApplicationRow.DURATION:
					return result == null ? null : result.duration();
				case ApplicationRow.EXCEPTION:
					return exception;
				case ApplicationRow.MESSAGE:
					return exception == null ? null : exception.getMessage();
				case ApplicationRow.CREATED:
					return application.created();
				default:
					throw new IllegalArgumentException();
			}
		}
	}
}
