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

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static java.util.stream.Collectors.toList;
import static org.junit.jupiter.api.Assertions.*;

public final class DefaultStatisticsTest {

	private static final String SYNC = "sync";
	private static final double[] PERCENTILES = new double[] {0.1, 1, 10, 25, 50, 75, 90, 95, 99, 99.9, 100};

	@Test
	void empty() {
		ScenarioStatistics statistics = new DefaultStatistics.Collector(singletonList(SYNC)).statistics().scenario(SYNC);
		assertNoDurations(statistics.successful());
		assertNoDurations(statistics.failed());
		assertTrue(statistics.failures().isEmpty());
	}

	@Test
	void shortDurationsAreExact() {
		DefaultStatistics.Collector collector = new DefaultStatistics.Collector(singletonList(SYNC));
		for (long duration = 1; duration <= 100; duration++) {
			collector.add(Result.success(SYNC, 0, duration));
		}
		Durations durations = collector.statistics().scenario(SYNC).successful();
		assertEquals(1, durations.percentile(0.5));
		assertEquals(50, durations.percentile(50));
		assertEquals(95, durations.percentile(95));
		assertEquals(96, durations.percentile(95.1));
		assertEquals(100, durations.percentile(100));
	}

	@Test
	void durations() {
		Random random = new Random(42);
		DefaultStatistics.Collector collector = new DefaultStatistics.Collector(singletonList(SYNC));
		// From a microsecond to around 5 hours
		List<Long> first = durations(random, 10_000, 24);
		List<Long> second = durations(random, 5_000, 34);
		first.forEach(duration -> collector.add(Result.success(SYNC, 0, duration)));
		Statistics earlier = collector.statistics();
		second.forEach(duration -> collector.add(Result.success(SYNC, 0, duration)));
		Statistics statistics = collector.statistics();

		// Not affected by the later ones
		assertDurations(first, earlier.scenario(SYNC).successful(), true);
		assertDurations(second, statistics.since(earlier).scenario(SYNC).successful(), false);
		List<Long> both = new ArrayList<>(first);
		both.addAll(second);
		assertDurations(both, statistics.scenario(SYNC).successful(), true);
		assertNoDurations(statistics.since(statistics).scenario(SYNC).successful());
	}

	@Test
	void longestDuration() {
		DefaultStatistics.Collector collector = new DefaultStatistics.Collector(singletonList(SYNC));
		collector.add(Result.success(SYNC, 0, 0));
		collector.add(Result.success(SYNC, 0, Long.MAX_VALUE));
		assertEquals(0, collector.statistics().scenario(SYNC).successful().percentile(50));
		assertEquals(Long.MAX_VALUE, collector.statistics().scenario(SYNC).successful().percentile(100));
	}

	@Test
	void failures() {
		DefaultStatistics.Collector collector = new DefaultStatistics.Collector(asList(SYNC, "other"));
		List<Result> failures = new ArrayList<>();
		for (int i = 0; i < 25; i++) {
			failures.add(Result.failure(SYNC, i, 1_000_000 + i, new Exception()));
		}
		failures.subList(0, 22).forEach(collector::add);
		collector.add(Result.success(SYNC, 0, 1000));
		Statistics earlier = collector.statistics();
		failures.subList(22, 25).forEach(collector::add);
		Statistics statistics = collector.statistics();

		// The durations of every failed run, apart from those of the successful ones
		assertDurations(failures.stream().map(Result::duration).collect(toList()), statistics.scenario(SYNC).failed(), true);
		assertDurations(singletonList(1000L), statistics.scenario(SYNC).successful(), true);
		assertEquals(failures.subList(5, 25), statistics.scenario(SYNC).failures());

		assertDurations(failures.subList(22, 25).stream().map(Result::duration).collect(toList()),
						statistics.since(earlier).scenario(SYNC).failed(), false);
		assertNoDurations(statistics.since(earlier).scenario(SYNC).successful());
		assertEquals(failures.subList(22, 25), statistics.since(earlier).scenario(SYNC).failures());
		assertNoDurations(statistics.scenario("other").failed());
	}

	@Test
	void elapsed() throws Exception {
		DefaultStatistics.Collector collector = new DefaultStatistics.Collector(singletonList(SYNC));
		Thread.sleep(20);
		Statistics earlier = collector.statistics();
		assertTrue(earlier.elapsed().toMillis() >= 20);
		Thread.sleep(20);
		Statistics statistics = collector.statistics();
		Duration elapsed = statistics.since(earlier).elapsed();
		assertTrue(elapsed.toMillis() >= 20);
		// The earlier ones are not affected, the two adding up
		assertEquals(statistics.elapsed(), earlier.elapsed().plus(elapsed));
		assertEquals(Duration.ZERO, statistics.since(statistics).elapsed());
		// Without any runs as well
		assertThrows(IllegalArgumentException.class, () -> earlier.since(statistics));
	}

	@Test
	void illegalArguments() {
		DefaultStatistics.Collector collector = new DefaultStatistics.Collector(singletonList(SYNC));
		Statistics earlier = collector.statistics();
		collector.add(Result.success(SYNC, 0, 1));
		Statistics statistics = collector.statistics();
		assertThrows(IllegalArgumentException.class, () -> statistics.scenario("snyc"));
		assertThrows(IllegalArgumentException.class, () -> earlier.since(statistics));
		assertThrows(IllegalArgumentException.class, () -> statistics.scenario(SYNC).successful().percentile(0));
		assertThrows(IllegalArgumentException.class, () -> statistics.scenario(SYNC).successful().percentile(100.1));
		assertThrows(IllegalArgumentException.class, () -> statistics.scenario(SYNC).successful().percentile(Double.NaN));
	}

	private static void assertNoDurations(Durations durations) {
		assertEquals(0, durations.count());
		assertEquals(0, durations.minimum());
		assertEquals(0, durations.average());
		assertEquals(0, durations.maximum());
		assertEquals(0, durations.percentile(95));
	}

	private static void assertDurations(List<Long> expected, Durations durations, boolean exact) {
		List<Long> sorted = expected.stream().sorted().collect(toList());
		long minimum = sorted.get(0);
		long maximum = sorted.get(sorted.size() - 1);
		assertEquals(sorted.size(), durations.count());
		assertEquals(sorted.stream().mapToLong(Long::longValue).sum() / sorted.size(), durations.average());
		assertEquals(minimum, durations.minimum(), exact ? 0 : minimum / 64d);
		assertEquals(maximum, durations.maximum(), exact ? 0 : maximum / 64d);
		for (double percentile : PERCENTILES) {
			long exactDuration = sorted.get((int) Math.ceil(sorted.size() * percentile / 100) - 1);
			long duration = durations.percentile(percentile);
			assertTrue(duration >= exactDuration && duration <= exactDuration + exactDuration / 64d,
							() -> percentile + ": exactly " + exactDuration + ", was " + duration);
		}
	}

	// Evenly distributed over the powers of two
	private static List<Long> durations(Random random, int count, int maximumPower) {
		return random.doubles(count, 0, maximumPower)
						.mapToObj(power -> (long) Math.pow(2, power))
						.collect(toList());
	}
}
