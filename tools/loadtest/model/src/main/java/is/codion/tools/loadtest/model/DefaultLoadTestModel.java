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
import java.util.LongSummaryStatistics;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static java.lang.System.currentTimeMillis;
import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toList;

final class DefaultLoadTestModel<T> implements LoadTestModel<T> {

	private static final int DEFAULT_CHART_DATA_UPDATE_INTERVAL_MS = 2000;
	private static final double HUNDRED = 100d;
	private static final double THOUSAND = 1000d;
	private static final double K = 1024;
	private static final int MAXIMUM_EXCEPTIONS = 20;
	private static final AtomicInteger ZERO = new AtomicInteger();
	private static final Runtime RUNTIME = Runtime.getRuntime();

	private final LoadTest<T> loadTest;

	private final SwingFilterTableModel<ApplicationRow, String> applicationTableModel;
	private final Statistics statistics = new Statistics();
	private final State chartStatistics = State.state();
	private final State autoRefreshApplications = State.state(true);
	private final ObservableState chartUpdateSchedulerEnabled;
	private final ObservableState applicationsRefreshSchedulerEnabled;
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
	private final Map<String, YIntervalSeries> durationSeries = new HashMap<>();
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
		chartUpdateScheduler = TaskScheduler.builder()
						.task(new ChartUpdateTask())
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
		YIntervalSeriesCollection scenarioDurationCollection = new YIntervalSeriesCollection();
		scenarioDurationCollection.addSeries(durationSeries.get(name));

		return scenarioDurationCollection;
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
		for (YIntervalSeries series : durationSeries.values()) {
			series.clear();
		}
	}

	@Override
	public int totalRunCount(String scenarioName) {
		synchronized (statistics) {
			return statistics.scenarioRunCounts.getOrDefault(scenarioName, ZERO).get() +
							statistics.scenarioFailureCounts.getOrDefault(scenarioName, ZERO).get();
		}
	}

	@Override
	public int successfulRunCount(String scenarioName) {
		synchronized (statistics) {
			return statistics.scenarioRunCounts.getOrDefault(scenarioName, ZERO).get();
		}
	}

	@Override
	public int unsuccessfulRunCount(String scenarioName) {
		synchronized (statistics) {
			return statistics.scenarioFailureCounts.getOrDefault(scenarioName, ZERO).get();
		}
	}

	@Override
	public void resetStatistics() {
		synchronized (statistics) {
			statistics.reset();
		}
	}

	@Override
	public List<ExceptionTimestamp> exceptions(String scenarioName) {
		synchronized (statistics) {
			List<ExceptionTimestamp> exceptions = statistics.scenarioExceptions.get(scenarioName);
			return exceptions == null ? emptyList() : unmodifiableList(new ArrayList<>(exceptions));
		}
	}

	@Override
	public void clearExceptions(String scenarioName) {
		synchronized (statistics) {
			List<ExceptionTimestamp> exceptions = statistics.scenarioExceptions.get(scenarioName);
			if (exceptions != null) {
				exceptions.clear();
			}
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
			YIntervalSeries avgDurSeries = new YIntervalSeries(scenario.name());
			durationSeries.put(scenario.name(), avgDurSeries);
			XYSeries failSeries = new XYSeries(scenario.name());
			scenarioFailureCollection.addSeries(failSeries);
			failureSeries.add(failSeries);
		}
	}

	private void bindEvents() {
		loadTest.result().addConsumer(statistics::addScenarioResults);
		loadTest.shuttingDown().addListener(() -> {
			applicationsRefreshScheduler.stop();
			chartUpdateScheduler.stop();
		});
		TaskSchedulerController chartUpdateController = new TaskSchedulerController(chartUpdateScheduler);
		chartUpdateSchedulerEnabled.addConsumer(enabled -> {
			// The time paused or without chart statistics is not a part of the interval
			statistics.startInterval();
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

		@Override
		public void run() {
			updateChartData();
			if (statistics.update()) {
				updateScenarioChartData();
			}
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

		private void updateScenarioChartData() {
			long time = currentTimeMillis();
			for (XYSeries series : usageSeries) {
				series.add(time, statistics.scenarioRates.get(series.getKey()));
			}
			for (XYSeries series : failureSeries) {
				series.add(time, statistics.scenarioFailureRates.get(series.getKey()));
			}
			for (YIntervalSeries series : durationSeries.values()) {
				LongSummaryStatistics durations = statistics.scenarioDurations.get(series.getKey());
				// No duration without a successful run
				if (durations != null) {
					series.add(time, durations.getAverage(), durations.getMin(), durations.getMax());
				}
			}
		}
	}

	private final class Statistics {

		private static final int UPDATE_INTERVAL = 5;

		// Since the last reset
		private final Map<String, AtomicInteger> scenarioRunCounts = new HashMap<>();
		private final Map<String, AtomicInteger> scenarioFailureCounts = new HashMap<>();
		private final Map<String, List<ExceptionTimestamp>> scenarioExceptions = new HashMap<>();

		// During the current interval, the durations of the successful runs
		private final Map<String, LongSummaryStatistics> intervalDurations = new HashMap<>();
		private final Map<String, AtomicInteger> intervalFailureCounts = new HashMap<>();

		private long intervalStarted = currentTimeMillis();

		// During the last interval
		private final Map<String, LongSummaryStatistics> scenarioDurations = new HashMap<>();
		private final Map<String, Double> scenarioRates = new HashMap<>();
		private final Map<String, Double> scenarioFailureRates = new HashMap<>();

		private synchronized void addScenarioResults(Result result) {
			if (result.successful()) {
				scenarioRunCounts.computeIfAbsent(result.scenario(), k -> new AtomicInteger()).incrementAndGet();
				intervalDurations.computeIfAbsent(result.scenario(), k -> new LongSummaryStatistics()).accept(result.duration());
			}
			else {
				scenarioFailureCounts.computeIfAbsent(result.scenario(), k -> new AtomicInteger()).incrementAndGet();
				intervalFailureCounts.computeIfAbsent(result.scenario(), k -> new AtomicInteger()).incrementAndGet();
				result.exception().ifPresent(exception -> {
					List<ExceptionTimestamp> exceptions = scenarioExceptions.computeIfAbsent(result.scenario(), k -> new ArrayList<>());
					exceptions.add(new DefaultExceptionTimestamp(result.started(), exception));
					if (exceptions.size() > MAXIMUM_EXCEPTIONS) {
						exceptions.remove(0);
					}
				});
			}
		}

		/**
		 * @return true if an interval ended and the next one started
		 */
		private synchronized boolean update() {
			double elapsedSeconds = (currentTimeMillis() - intervalStarted) / THOUSAND;
			if (elapsedSeconds < UPDATE_INTERVAL) {
				return false;
			}
			scenarioDurations.clear();
			scenarioDurations.putAll(intervalDurations);
			for (Scenario<T> scenario : loadTest.scenarios()) {
				LongSummaryStatistics durations = intervalDurations.get(scenario.name());
				scenarioRates.put(scenario.name(), durations == null ? 0 : durations.getCount() / elapsedSeconds);
				scenarioFailureRates.put(scenario.name(), intervalFailureCounts.getOrDefault(scenario.name(), ZERO).get() / elapsedSeconds);
			}
			startInterval();

			return true;
		}

		private synchronized void startInterval() {
			intervalDurations.clear();
			intervalFailureCounts.clear();
			intervalStarted = currentTimeMillis();
		}

		private synchronized void reset() {
			scenarioRunCounts.clear();
			scenarioFailureCounts.clear();
			scenarioExceptions.clear();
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

	private static final class DefaultExceptionTimestamp implements ExceptionTimestamp {

		private final long timestamp;
		private final Exception exception;

		private DefaultExceptionTimestamp(long timestamp, Exception exception) {
			this.timestamp = timestamp;
			this.exception = exception;
		}

		@Override
		public long timestamp() {
			return timestamp;
		}

		@Override
		public Exception exception() {
			return exception;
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
