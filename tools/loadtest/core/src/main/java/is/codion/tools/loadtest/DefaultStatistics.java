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
 * Copyright (c) 2026, Björn Darri Sigurðsson.
 */
package is.codion.tools.loadtest;

import is.codion.tools.loadtest.LoadTest.Durations;
import is.codion.tools.loadtest.LoadTest.ScenarioStatistics;
import is.codion.tools.loadtest.LoadTest.Statistics;
import is.codion.tools.loadtest.Scenario.Result;

import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;

final class DefaultStatistics implements Statistics {

	private static final String NOT_EARLIER = "The statistics are not from an earlier time";

	private final Map<String, DefaultScenarioStatistics> scenarios;
	private final Duration elapsed;

	private DefaultStatistics(Map<String, DefaultScenarioStatistics> scenarios, Duration elapsed) {
		this.scenarios = scenarios;
		this.elapsed = elapsed;
	}

	@Override
	public ScenarioStatistics scenario(String scenarioName) {
		DefaultScenarioStatistics statistics = scenarios.get(requireNonNull(scenarioName));
		if (statistics == null) {
			throw new IllegalArgumentException("Unknown scenario: " + scenarioName);
		}

		return statistics;
	}

	@Override
	public Duration elapsed() {
		return elapsed;
	}

	@Override
	public Statistics since(Statistics earlier) {
		DefaultStatistics statistics = (DefaultStatistics) requireNonNull(earlier);
		if (statistics.elapsed.compareTo(elapsed) > 0) {
			throw new IllegalArgumentException(NOT_EARLIER);
		}

		return new DefaultStatistics(scenarios.entrySet().stream()
						.collect(toMap(Map.Entry::getKey, entry -> entry.getValue().since(statistics.scenarios.get(entry.getKey())))),
						elapsed.minus(statistics.elapsed));
	}

	/**
	 * Collects the results of a load test
	 */
	static final class Collector {

		private final Map<String, ScenarioCollector> scenarios;
		private final long created = System.nanoTime();

		Collector(Collection<String> scenarioNames) {
			scenarios = new ConcurrentHashMap<>(scenarioNames.stream()
							.collect(toMap(identity(), name -> new ScenarioCollector())));
		}

		void add(Result result) {
			scenarios.computeIfAbsent(result.scenario(), name -> new ScenarioCollector()).add(result);
		}

		Statistics statistics() {
			return new DefaultStatistics(scenarios.entrySet().stream()
							.collect(toMap(Map.Entry::getKey, entry -> entry.getValue().statistics())),
							Duration.ofNanos(System.nanoTime() - created));
		}
	}

	private static final class ScenarioCollector {

		private static final int MAXIMUM_FAILURES = 20;

		private final DurationCollector successful = new DurationCollector();
		private final DurationCollector failed = new DurationCollector();
		private final List<Result> failures = new ArrayList<>();

		private synchronized void add(Result result) {
			if (result.successful()) {
				successful.add(result.duration());
			}
			else {
				failed.add(result.duration());
				failures.add(result);
				if (failures.size() > MAXIMUM_FAILURES) {
					failures.remove(0);
				}
			}
		}

		private synchronized DefaultScenarioStatistics statistics() {
			return new DefaultScenarioStatistics(successful.durations(), failed.durations(), unmodifiableList(new ArrayList<>(failures)));
		}
	}

	private static final class DurationCollector {

		private final long[] buckets = new long[Buckets.COUNT];

		private long count = 0;
		private long total = 0;
		private long minimum = 0;
		private long maximum = 0;

		private void add(long duration) {
			buckets[Buckets.bucket(duration)]++;
			minimum = count == 0 ? duration : Math.min(minimum, duration);
			maximum = Math.max(maximum, duration);
			total += duration;
			count++;
		}

		private DefaultDurations durations() {
			return new DefaultDurations(buckets.clone(), count, total, minimum, maximum);
		}
	}

	private static final class DefaultScenarioStatistics implements ScenarioStatistics {

		private final DefaultDurations successful;
		private final DefaultDurations failed;
		private final List<Result> failures;

		private DefaultScenarioStatistics(DefaultDurations successful, DefaultDurations failed, List<Result> failures) {
			this.successful = successful;
			this.failed = failed;
			this.failures = failures;
		}

		@Override
		public Durations successful() {
			return successful;
		}

		@Override
		public Durations failed() {
			return failed;
		}

		@Override
		public List<Result> failures() {
			return failures;
		}

		private DefaultScenarioStatistics since(@Nullable DefaultScenarioStatistics earlier) {
			if (earlier == null) {
				return this;
			}

			return new DefaultScenarioStatistics(successful.since(earlier.successful), failed.since(earlier.failed),
							unmodifiableList(failures.stream()
											.filter(failure -> !earlier.failures.contains(failure))
											.collect(toList())));
		}
	}

	private static final class DefaultDurations implements Durations {

		private static final double HUNDRED = 100d;

		private final long[] buckets;
		private final long count;
		private final long total;
		private final long minimum;
		private final long maximum;

		private DefaultDurations(long[] buckets, long count, long total, long minimum, long maximum) {
			this.buckets = buckets;
			this.count = count;
			this.total = total;
			this.minimum = minimum;
			this.maximum = maximum;
		}

		@Override
		public long count() {
			return count;
		}

		@Override
		public long minimum() {
			return minimum;
		}

		@Override
		public long average() {
			return count == 0 ? 0 : total / count;
		}

		@Override
		public long maximum() {
			return maximum;
		}

		@Override
		public long percentile(double percentile) {
			if (!(percentile > 0 && percentile <= HUNDRED)) {
				throw new IllegalArgumentException("Percentile must be larger than 0 and at most 100: " + percentile);
			}
			long runs = (long) Math.ceil(count * percentile / HUNDRED);
			long counted = 0;
			for (int bucket = 0; bucket < buckets.length && counted < runs; bucket++) {
				counted += buckets[bucket];
				if (counted >= runs) {
					return Math.min(Buckets.highest(bucket), maximum);
				}
			}

			return maximum;
		}

		private DefaultDurations since(DefaultDurations earlier) {
			if (earlier.count > count) {
				throw new IllegalArgumentException(NOT_EARLIER);
			}
			long[] difference = new long[buckets.length];
			int lowest = -1;
			int highest = -1;
			for (int bucket = 0; bucket < buckets.length; bucket++) {
				difference[bucket] = buckets[bucket] - earlier.buckets[bucket];
				if (difference[bucket] > 0) {
					lowest = lowest == -1 ? bucket : lowest;
					highest = bucket;
				}
			}

			return new DefaultDurations(difference, count - earlier.count, total - earlier.total,
							lowest == -1 ? 0 : Math.max(Buckets.lowest(lowest), minimum),
							highest == -1 ? 0 : Math.min(Buckets.highest(highest), maximum));
		}
	}

	/**
	 * Durations are counted in buckets, so that the memory required does not depend on the number of runs.
	 * Durations below 128 have a bucket each, above that each power of two is divided into 64 buckets,
	 * a bucket spanning at most 1/64 of the durations in it.
	 */
	private static final class Buckets {

		private static final int BITS = 6;
		private static final int SIZE = 1 << BITS;
		private static final int COUNT = (Long.SIZE - BITS) * SIZE;

		private static int bucket(long duration) {
			if (duration < SIZE) {
				return (int) Math.max(0, duration);
			}
			int shift = Long.SIZE - 1 - BITS - Long.numberOfLeadingZeros(duration);

			return shift * SIZE + (int) (duration >>> shift);
		}

		private static long lowest(int bucket) {
			if (bucket < SIZE) {
				return bucket;
			}
			int shift = bucket / SIZE - 1;

			return (long) (SIZE + bucket % SIZE) << shift;
		}

		private static long highest(int bucket) {
			return lowest(bucket + 1) - 1;
		}
	}
}
