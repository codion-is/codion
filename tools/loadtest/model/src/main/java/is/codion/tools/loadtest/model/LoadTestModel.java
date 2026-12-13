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

import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.swing.common.model.component.table.SwingFilterTableModel;
import is.codion.tools.loadtest.LoadTest;
import is.codion.tools.loadtest.Scenario.Result;

import org.jfree.data.xy.IntervalXYDataset;
import org.jfree.data.xy.XYDataset;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Collects chart data for a load test.
 * @param <T> the load test application type
 * @see #loadTestModel(LoadTest)
 */
public interface LoadTestModel<T> {

	/**
	 * @return the underlying {@link LoadTest} instance
	 */
	LoadTest<T> loadTest();

	/**
	 * @return a table model for displaying the active application instances
	 */
	SwingFilterTableModel<ApplicationRow, String> applicationTableModel();

	/**
	 * @return the {@link Value} controlling the chart data update interval in milliseconds
	 */
	Value<Integer> chartUpdateInterval();

	/**
	 * @return the {@link State} controlling whether this load test displays statistics in charts
	 */
	State chartStatistics();

	/**
	 * @return the {@link State} controlling whether the applications table model is automatically refreshed
	 */
	State autoRefreshApplications();

	/**
	 * Removes the selected applications
	 */
	void removeSelectedApplications();

	/**
	 * Clears the accumulated chart data
	 */
	void clearCharts();

	/**
	 * @param scenarioName the scenario name
	 * @return the total number of runs since the counter was reset
	 */
	int totalRunCount(String scenarioName);

	/**
	 * @param scenarioName the scenario name
	 * @return the total number of successful runs since the counter was reset
	 */
	int successfulRunCount(String scenarioName);

	/**
	 * @param scenarioName the scenario name
	 * @return the total number of unsuccessful runs since the counter was reset
	 */
	int unsuccessfulRunCount(String scenarioName);

	/**
	 * Resets the statistics
	 */
	void resetStatistics();

	/**
	 * @param scenarioName the scenario name
	 * @return the exceptions collected from running the scenario
	 */
	List<ExceptionTimestamp> exceptions(String scenarioName);

	/**
	 * Clears the exceptions collected from running the given scenario
	 * @param scenarioName the scenario name
	 */
	void clearExceptions(String scenarioName);

	/**
	 * @param name the scenario name
	 * @return a dataset plotting the average, minimum and maximum duration of the successful scenario runs, in microseconds
	 */
	IntervalXYDataset scenarioDurationDataset(String name);

	/**
	 * @return a dataset plotting the think time
	 */
	XYDataset thinkTimeDataset();

	/**
	 * @return a dataset plotting the number of active applications, and the number of those running a scenario
	 */
	XYDataset numberOfApplicationsDataset();

	/**
	 * @return a dataset plotting the number of successful runs per second of each usage scenario
	 */
	XYDataset scenarioDataset();

	/**
	 * @return a dataset plotting the memory usage of this load test model
	 */
	XYDataset memoryUsageDataset();

	/**
	 * @return a dataset plotting the system load of this load test model
	 */
	XYDataset systemLoadDataset();

	/**
	 * @return a dataset plotting the number of failed runs per second of each usage scenario
	 */
	XYDataset scenarioFailureDataset();

	/**
	 * @param loadTest the load test
	 * @param <T> the application type
	 * @return a new {@link LoadTestModel} instance based on the given load test
	 */
	static <T> LoadTestModel<T> loadTestModel(LoadTest<T> loadTest) {
		return new DefaultLoadTestModel<>(loadTest);
	}

	/**
	 * A scenario exception
	 */
	interface ExceptionTimestamp {

		/**
		 * @return the timestamp
		 */
		long timestamp();

		/**
		 * @return the exception
		 */
		Exception exception();
	}

	/**
	 * Table model row describing a load test application.
	 */
	interface ApplicationRow {

		/**
		 * Identifies the application table columns
		 */
		String NAME = "Name";
		String USERNAME = "User";
		String SCENARIO = "Scenario";
		String SUCCESSFUL = "Success";
		String DURATION = "Duration (μs)";
		String EXCEPTION = "Exception";
		String MESSAGE = "Message";
		String CREATED = "Created";

		/**
		 * @return the name of the application
		 */
		String name();

		/**
		 * @return the application username
		 */
		String username();

		/**
		 * @return the application create time
		 */
		LocalDateTime created();

		/**
		 * @return the available run results
		 */
		List<Result> results();
	}
}
