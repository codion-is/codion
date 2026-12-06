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
 * Copyright (c) 2021 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.utilities.format;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static is.codion.common.utilities.format.LocaleDateTimePattern.dateTimeFormatter;
import static org.junit.jupiter.api.Assertions.*;

public final class LocaleDateTimePatternTest {

	@Test
	void locale() {
		LocaleDateTimePattern pattern = LocaleDateTimePattern.builder()
						.delimiterDash()
						.yearFourDigits()
						.hoursMinutes()
						.build();

		Locale iceland = new Locale("is", "IS");
		Locale us = new Locale("en", "US");

		assertEquals("HH:mm", pattern.timePattern().orElseThrow(IllegalStateException::new));
		assertEquals("dd-MM-yyyy", pattern.datePattern(iceland));
		assertEquals("MM-dd-yyyy", pattern.datePattern(us));
		assertEquals("dd-MM-yyyy HH:mm", pattern.dateTimePattern(iceland));
		assertEquals("MM-dd-yyyy HH:mm", pattern.dateTimePattern(us));

		pattern = LocaleDateTimePattern.builder()
						.delimiterDot()
						.yearTwoDigits()
						.hoursMinutesSeconds()
						.build();
		assertEquals("HH:mm:ss", pattern.timePattern().orElseThrow(IllegalStateException::new));
		assertEquals("dd.MM.yy", pattern.datePattern(iceland));
		assertEquals("MM.dd.yy", pattern.datePattern(us));
		assertEquals("dd.MM.yy HH:mm:ss", pattern.dateTimePattern(iceland));
		assertEquals("MM.dd.yy HH:mm:ss", pattern.dateTimePattern(us));

		pattern = LocaleDateTimePattern.builder()
						.delimiterSlash()
						.yearFourDigits()
						.hoursMinutesSecondsMilliseconds()
						.build();

		assertEquals("HH:mm:ss.SSS", pattern.timePattern().orElseThrow(IllegalStateException::new));
		assertEquals("dd/MM/yyyy", pattern.datePattern(iceland));
		assertEquals("MM/dd/yyyy", pattern.datePattern(us));
		assertEquals("dd/MM/yyyy HH:mm:ss.SSS", pattern.dateTimePattern(iceland));
		assertEquals("MM/dd/yyyy HH:mm:ss.SSS", pattern.dateTimePattern(us));

		//a bit of coverage
		assertNotNull(pattern.formatter());
		pattern.datePattern();
		pattern.dateTimePattern();
	}

	@Test
	void zonedDateTimeFormatter() {
		ZoneId newYork = ZoneId.of("America/New_York");
		OffsetDateTime tokyo = OffsetDateTime.parse("2026-01-15T12:00+09:00");
		// a value holding an instant shown in the zone
		assertEquals("14-01-2026 22:00", dateTimeFormatter("dd-MM-yyyy HH:mm", newYork).format(tokyo));
		// an offset in the pattern, shown in its own offset
		assertEquals("15-01-2026 12:00 +09:00", dateTimeFormatter("dd-MM-yyyy HH:mm XXX", newYork).format(tokyo));
		assertEquals("15-01-2026 12:00 +0900", dateTimeFormatter("dd-MM-yyyy HH:mm xx", newYork).format(tokyo));
		assertEquals("15-01-2026 12:00 +0900", dateTimeFormatter("dd-MM-yyyy HH:mm Z", newYork).format(tokyo));
		assertEquals(DateTimeFormatter.ofPattern("HH:mm O").format(tokyo), dateTimeFormatter("HH:mm O", newYork).format(tokyo));
		// a quoted letter is no offset, and an escaped quote starts no literal
		assertEquals("14-01-2026 22:00 Z", dateTimeFormatter("dd-MM-yyyy HH:mm 'Z'", newYork).format(tokyo));
		assertEquals("15-01-2026 12:00 '+0900'", dateTimeFormatter("dd-MM-yyyy HH:mm ''Z''", newYork).format(tokyo));
		// a value without an instant shown as it is
		assertEquals("15-01-2026 12:00", dateTimeFormatter("dd-MM-yyyy HH:mm", newYork).format(LocalDateTime.of(2026, 1, 15, 12, 0)));
		assertThrows(IllegalArgumentException.class, () -> dateTimeFormatter("dd-MM-yyyy HH:mm bb", newYork));
	}
}
