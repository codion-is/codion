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

import is.codion.tools.loadtest.Scenario.Performer;
import is.codion.tools.loadtest.Scenario.Result;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;

import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.*;

public final class DefaultScenarioTest {

	private static final Exception EXCEPTION = new Exception("perform");
	private static final RuntimeException BEFORE_EXCEPTION = new RuntimeException("before");
	private static final RuntimeException AFTER_EXCEPTION = new RuntimeException("after");
	private static final Error ERROR = new AssertionError("error");

	@Test
	void run() {
		List<String> calls = new ArrayList<>();
		Result result = Scenario.builder()
						.performer((String application) -> calls.add("perform " + application))
						.name("scenario")
						.beforeRun(application -> calls.add("before " + application))
						.afterRun(application -> calls.add("after " + application))
						.build()
						.run("app");
		assertEquals(asList("before app", "perform app", "after app"), calls);
		assertTrue(result.successful());
		assertEquals("scenario", result.scenario());
		assertTrue(result.duration() >= 0);
		assertFalse(result.exception().isPresent());
	}

	@Test
	void exceptionsFailTheRun() {
		List<String> calls = new ArrayList<>();
		Result result = Scenario.builder()
						.performer(application -> {
							throw EXCEPTION;
						})
						.afterRun(application -> calls.add("after"))
						.build()
						.run("app");
		assertFalse(result.successful());
		assertSame(EXCEPTION, result.exception().orElse(null));
		assertEquals(asList("after"), calls);

		result = Scenario.builder()
						.performer(application -> calls.add("perform"))
						.beforeRun(application -> {
							throw BEFORE_EXCEPTION;
						})
						.afterRun(application -> calls.add("after"))
						.build()
						.run("app");
		assertFalse(result.successful());
		assertSame(BEFORE_EXCEPTION, result.exception().orElse(null));
		assertEquals(asList("after"), calls);

		result = Scenario.builder()
						.performer(application -> {})
						.afterRun(application -> {
							throw AFTER_EXCEPTION;
						})
						.build()
						.run("app");
		assertFalse(result.successful());
		assertSame(AFTER_EXCEPTION, result.exception().orElse(null));
	}

	@Test
	void durationIsThatOfThePerformer() {
		Performer<Object> performer = application -> Thread.sleep(20);
		Result successful = Scenario.builder()
						.performer(performer)
						.beforeRun(application -> sleep(500))
						.afterRun(application -> sleep(500))
						.build()
						.run("app");
		assertTrue(successful.successful());
		assertDuration(successful);

		Result failed = Scenario.builder()
						.performer(application -> {
							performer.perform(application);
							throw EXCEPTION;
						})
						.afterRun(application -> sleep(500))
						.build()
						.run("app");
		assertFalse(failed.successful());
		assertDuration(failed);

		Result afterRunFailed = Scenario.builder()
						.performer(performer)
						.afterRun(application -> {
							sleep(500);
							throw AFTER_EXCEPTION;
						})
						.build()
						.run("app");
		assertFalse(afterRunFailed.successful());
		assertDuration(afterRunFailed);

		Result notPerformed = Scenario.builder()
						.performer(performer)
						.beforeRun(application -> {
							throw BEFORE_EXCEPTION;
						})
						.build()
						.run("app");
		assertFalse(notPerformed.successful());
		assertEquals(0, notPerformed.duration());
	}

	@Test
	void afterRunDoesNotHideTheException() {
		Exception exception = new Exception("perform");
		Result result = Scenario.builder()
						.performer(application -> {
							throw exception;
						})
						.afterRun(application -> {
							throw AFTER_EXCEPTION;
						})
						.build()
						.run("app");
		assertSame(exception, result.exception().orElse(null));
		assertArrayEquals(new Throwable[] {AFTER_EXCEPTION}, exception.getSuppressed());
	}

	@Test
	void errorsFailTheRun() {
		Result result = Scenario.builder()
						.performer(application -> {
							throw ERROR;
						})
						.build()
						.run("app");
		assertFalse(result.successful());
		Exception exception = result.exception().orElse(null);
		assertInstanceOf(ExecutionException.class, exception);
		assertSame(ERROR, exception.getCause());
	}

	private static void assertDuration(Result result) {
		assertTrue(result.duration() >= 20_000 && result.duration() < 500_000, () -> "Duration: " + result.duration());
	}

	private static void sleep(long milliseconds) {
		try {
			Thread.sleep(milliseconds);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
