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
package is.codion.framework.db.local.test;

import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.db.local.test.TestDomain.TypeValue;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.condition.Condition;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import static is.codion.framework.db.local.test.Difference.SHARED;
import static is.codion.framework.db.local.test.TestDatabase.DATABASE;
import static is.codion.framework.domain.entity.condition.Condition.all;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Dates, times and instants written in one time zone, read and found in another, by a JVM of its own, since what a driver
 * takes the zone from, and when, is up to it
 */
public final class TimeZonesTest extends AbstractDatabaseTest {

	private static final LocalDate DATE = LocalDate.of(2026, 3, 29);
	private static final LocalTime TIME = LocalTime.of(2, 30, 15);
	// skipped in the zone the tests run in
	private static final LocalDateTime DATE_TIME = LocalDateTime.of(2026, 3, 8, 2, 30, 15, 123_456_000);
	private static final OffsetDateTime OFFSET_DATE_TIME = OffsetDateTime.parse("2026-01-15T12:00:15.123456+09:00");
	private static final Instant INSTANT = Instant.parse("2026-07-01T23:45:30.5Z");

	@Test
	void anotherZone() throws Exception {
		assumeTrue(DATABASE.has(SHARED));
		insert(connection);
		Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
						"-cp", System.getProperty("java.class.path"),
						"-Duser.timezone=Asia/Kolkata",
						"-D" + TestDatabase.NAME + "=" + DATABASE.name(),
						"-D" + TestDatabase.URL + "=" + DATABASE.url(),
						"-D" + TestDatabase.USER + "=" + DATABASE.user().username() + ":" + String.valueOf(DATABASE.user().password()),
						AnotherZone.class.getName())
						.redirectErrorStream(true)
						.start();
		String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		assertEquals(0, process.waitFor(), output);
		// the row the other one inserted in place of this one's
		verify(connection);
	}

	private static void insert(LocalEntityConnection connection) {
		connection.insert(ENTITIES.entity(TypeValue.TYPE)
						.with(TypeValue.DATE, DATE)
						.with(TypeValue.TIME, TIME)
						.with(TypeValue.DATE_TIME, DATE_TIME)
						.with(TypeValue.OFFSET_DATE_TIME, OFFSET_DATE_TIME)
						.with(TypeValue.INSTANT, INSTANT)
						.with(TypeValue.STRING, ZoneId.systemDefault().getId())
						.build());
	}

	/**
	 * Verifies the one row there is, by another zone
	 */
	private static void verify(LocalEntityConnection connection) {
		Entity row = connection.selectSingle(all(TypeValue.TYPE));
		assertNotEquals(ZoneId.systemDefault().getId(), row.get(TypeValue.STRING));
		assertEquals(DATE, row.get(TypeValue.DATE));
		assertEquals(TIME, row.get(TypeValue.TIME));
		assertEquals(DATE_TIME, row.get(TypeValue.DATE_TIME));
		assertEquals(OFFSET_DATE_TIME.toInstant(), row.get(TypeValue.OFFSET_DATE_TIME).toInstant());
		assertEquals(INSTANT, row.get(TypeValue.INSTANT));
		for (Condition condition : List.of(
						TypeValue.DATE.equalTo(DATE),
						TypeValue.TIME.equalTo(TIME),
						TypeValue.DATE_TIME.equalTo(DATE_TIME),
						TypeValue.OFFSET_DATE_TIME.equalTo(OFFSET_DATE_TIME),
						TypeValue.INSTANT.equalTo(INSTANT),
						TypeValue.INSTANT.between(INSTANT.minusSeconds(1), INSTANT.plusSeconds(1)))) {
			assertEquals(1, connection.count(Count.where(condition)), condition::toString);
		}
	}

	/**
	 * What the other JVM runs
	 */
	static final class AnotherZone {

		private AnotherZone() {}

		public static void main(String[] args) {
			try (LocalEntityConnection connection = DATABASE.connection()) {
				verify(connection);
				connection.delete(all(TypeValue.TYPE));
				insert(connection);
			}
		}
	}
}
