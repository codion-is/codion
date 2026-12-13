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

import is.codion.common.reactive.observable.Observable;
import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.user.User;
import is.codion.tools.loadtest.Scenario.Result;
import is.codion.tools.loadtest.randomizer.ItemRandomizer;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Runs multiple application instances for load testing purposes.
 * <p>
 * Each application running a scenario does so on a thread of its own, never waiting for the others,
 * the load being controlled by the number of applications, their think time and the scenarios only.
 * @param <T> the type of application used by this load test.
 */
public interface LoadTest<T> {

	int DEFAULT_MINIMUM_THINKTIME = 2500;
	int DEFAULT_MAXIMUM_THINKTIME = 5000;
	int DEFAULT_LOGIN_DELAY_FACTOR = 2;
	int DEFAULT_APPLICATION_BATCH_SIZE = 10;

	/**
	 * The {@link Result#scenario()} of the results of creating an application
	 */
	String INITIALIZATION = "Initialization";

	/**
	 * Shuts down and removes all applications, the ones running a scenario once it has finished,
	 * waiting for at most a minute.
	 */
	void shutdown();

	/**
	 * @return the load test name, or an empty Optional if none is available
	 */
	Optional<String> name();

	/**
	 * @return the usage scenarios used by this load test.
	 */
	Collection<Scenario<T>> scenarios();

	/**
	 * @return an observer notified each time a run result is produced, by creating an application as well
	 * @see #INITIALIZATION
	 */
	Observer<Result> result();

	/**
	 * Returns the statistics of the runs finished so far, later runs not affecting the ones returned.
	 * Use {@link Statistics#since(Statistics)} for the runs of a certain period, after adding the applications for example.
	 * @return the statistics of the runs finished so far
	 */
	Statistics statistics();

	/**
	 * @return a sensor notified when this load test model has been shutdown.
	 */
	Sensor shuttingDown();

	/**
	 * Scenarios running when the load test is paused run until finished.
	 * @return the {@link State} controlling the paused state of this load test
	 * @see Applications#running()
	 */
	State paused();

	/**
	 * @return the {@link State} controlling if the load test is automatically paused when an exception occures in a scenario run
	 * @see Scenario#pause(Exception)
	 * @see Scenario.Builder#pause(Predicate)
	 */
	State pauseOnException();

	/**
	 * @return the {@link Applications}
	 */
	Applications applications();

	/**
	 * @return the think time
	 */
	ThinkTime thinkTime();

	/**
	 * @return the randomizer used to select scenarios
	 */
	ItemRandomizer<Scenario<T>> randomizer();

	/**
	 * @return a {@link Builder.CreateApplicationStep} instance
	 */
	static Builder.CreateApplicationStep builder() {
		return DefaultLoadTest.DefaultBuilder.CREATE_APPLICATION;
	}

	/**
	 * Controls the load test applications
	 */
	interface Applications {

		/**
		 * @return the user to use when initializing a new application batch
		 */
		Value<User> user();

		/**
		 * @return the application runners
		 */
		Collection<ApplicationRunner> runners();

		/**
		 * @return an observable notified each time the application count changes
		 */
		Observable<Integer> count();

		/**
		 * Returns the number of applications running a scenario or being created, as opposed to waiting for the think
		 * time to pass. Once the load test has been paused and this is zero, every run has finished and been reported.
		 * @return the number of applications currently running
		 * @see #paused()
		 * @see #result()
		 */
		int running();

		/**
		 * @return the {@link Value} controlling the number of applications to initialize per batch
		 */
		Value<Integer> batchSize();

		/**
		 * This value controls the factor with which to multiply the think time when logging in, this helps
		 * spread the application logins when creating a batch of application.
		 * @return the {@link Value} controlling the factor with which to multiply the think time when logging in
		 */
		Value<Integer> loginDelayFactor();

		/**
		 * Stops the given application runner and removes it
		 * @param applicationRunner the application runner to stop
		 * @see ApplicationRunner#stop()
		 */
		void stop(ApplicationRunner applicationRunner);

		/**
		 * Adds a batch of applications.
		 * @see #batchSize()
		 * @see #user()
		 */
		void addBatch();

		/**
		 * Removes a random batch of applications.
		 * @see #batchSize()
		 */
		void removeBatch();
	}

	/**
	 * Controls the load test think time
	 */
	interface ThinkTime {

		/**
		 * @return the {@link Value} controlling the minimum number of milliseconds that should pass between work requests
		 */
		Value<Integer> minimum();

		/**
		 * @return the {@link Value} controlling the maximum number of milliseconds that should pass between work requests
		 */
		Value<Integer> maximum();
	}

	/**
	 * The statistics of the runs of a load test, up until the time they were returned by {@link LoadTest#statistics()}.
	 */
	interface Statistics {

		/**
		 * @param scenarioName the scenario name, or {@link LoadTest#INITIALIZATION} for the creation of the applications
		 * @return the statistics of the given scenario
		 * @throws IllegalArgumentException in case the load test has no such scenario
		 */
		ScenarioStatistics scenario(String scenarioName);

		/**
		 * Returns the time these statistics cover, from when the load test was created, or from when the earlier ones
		 * were returned in case of {@link #since(Statistics)}, any time the load test was paused included.
		 * @return the time these statistics cover
		 */
		Duration elapsed();

		/**
		 * Returns the statistics of the runs finished since the given ones were returned.
		 * @param earlier the statistics returned earlier by the same load test
		 * @return the statistics of the runs finished since then
		 * @throws IllegalArgumentException in case the given statistics are not from an earlier time
		 */
		Statistics since(Statistics earlier);
	}

	/**
	 * The statistics of the runs of a single scenario.
	 */
	interface ScenarioStatistics {

		/**
		 * @return the durations of the successful runs
		 */
		Durations successful();

		/**
		 * @return the durations of the failed runs, the time until each one failed
		 */
		Durations failed();

		/**
		 * @return the results of the last failed runs, at most 20, the latest one last
		 */
		List<Result> failures();
	}

	/**
	 * The durations of a number of runs, in microseconds, zero in case there are none.
	 * <p>
	 * The durations are counted in ranges, so {@link #percentile(double)} may exceed the actual duration by up to 1.6%, and the minimum
	 * and maximum deviate as much when these are the statistics {@link Statistics#since(Statistics)} an earlier time, otherwise being exact.
	 */
	interface Durations {

		/**
		 * @return the number of runs
		 */
		long count();

		/**
		 * @return the duration of the shortest run
		 */
		long minimum();

		/**
		 * @return the average duration
		 */
		long average();

		/**
		 * @return the duration of the longest run
		 */
		long maximum();

		/**
		 * @param percentile the percentile, larger than 0 and at most 100
		 * @return the duration within which the given percentage of the runs finished
		 * @throws IllegalArgumentException in case the percentile is not larger than 0 and at most 100
		 */
		long percentile(double percentile);
	}

	/**
	 * Builds a {@link LoadTest}.
	 * @param <T> the load test application type
	 */
	interface Builder<T> {

		/**
		 * Provides an {@link CloseApplicationStep}
		 */
		interface CreateApplicationStep {

			/**
			 * @param createApplication creates the application
			 * @param <T> the application type
			 * @return a {@link CloseApplicationStep}
			 */
			<T> CloseApplicationStep<T> createApplication(Function<User, ? extends T> createApplication);
		}

		/**
		 * @param <T> the application type
		 */
		interface CloseApplicationStep<T> {

			/**
			 * @param closeApplication closes the application
			 * @return a builder instance
			 */
			Builder<T> closeApplication(Consumer<? super T> closeApplication);
		}

		/**
		 * @param user the initial application user
		 * @return this builder
		 */
		Builder<T> user(User user);

		/**
		 * @param minimumThinkTime the initial minimum think time, in milliseconds
		 * @return this builder
		 * @throws IllegalArgumentException in case the minimum think time is not a positive integer
		 * @see #DEFAULT_MINIMUM_THINKTIME
		 */
		Builder<T> minimumThinkTime(int minimumThinkTime);

		/**
		 * @param maximumThinkTime the initial maximum think time, in milliseconds
		 * @return this builder
		 * @throws IllegalArgumentException in case the maximum think time is not a positive integer
		 * @see #DEFAULT_MAXIMUM_THINKTIME
		 */
		Builder<T> maximumThinkTime(int maximumThinkTime);

		/**
		 * @param loginDelayFactor the login delay factor
		 * @return this builder
		 * @throws IllegalArgumentException in case the login delay factor is less than one
		 */
		Builder<T> loginDelayFactor(int loginDelayFactor);

		/**
		 * @param applicationBatchSize the initial application batch size
		 * @return this builder
		 * @throws IllegalArgumentException in case the application batch size is less than one
		 */
		Builder<T> applicationBatchSize(int applicationBatchSize);

		/**
		 * @param scenarios the usage scenarios
		 * @return this builder
		 */
		Builder<T> scenarios(Collection<? extends Scenario<T>> scenarios);

		/**
		 * @param name the load test name
		 * @return this builder
		 */
		Builder<T> name(String name);

		/**
		 * @return a new load test instance
		 * @throws IllegalArgumentException in case the minimum think time exceeds the maximum
		 */
		LoadTest<T> build();
	}

	/**
	 * Handles running a load test application
	 */
	interface ApplicationRunner extends Runnable {

		/**
		 * @return the name
		 */
		String name();

		/**
		 * @return the user
		 */
		User user();

		/**
		 * @return the creation time
		 */
		LocalDateTime created();

		/**
		 * @return the available run results
		 */
		List<Result> results();

		/**
		 * @return true if this runner has been stopped
		 */
		boolean stopped();

		/**
		 * Stops this application runner, closing the application, in case
		 * it is running a scenario once that has finished.
		 */
		void stop();
	}
}
