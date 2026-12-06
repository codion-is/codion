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
package is.codion.swing.common.ui.component.text;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

public final class TemporalFieldTest {

	private static final String NEW_YORK = "America/New_York";

	@Test
	void offsetDateTimeKeepsTheOffsetOfTheValueEdited() {
		inZone(NEW_YORK, () -> {
			TemporalField<OffsetDateTime> field = offsetDateTimeField();
			// a new value, in the offset of the display zone
			field.setText("15-01-2026 12:00");
			assertEquals(OffsetDateTime.parse("2026-01-15T12:00-05:00"), field.get());
			// recorded in Tokyo, shown in New York
			OffsetDateTime tokyo = OffsetDateTime.parse("2026-01-15T12:00+09:00");
			field.set(tokyo);
			assertEquals("14-01-2026 22:00", field.getText());
			assertEquals(tokyo, field.get());
			// typed as it is, equal
			field.setText("14-01-2026 22:00");
			assertEquals(tokyo, field.get());
			// edited, the instant typed in the offset it was recorded with
			field.setText("14-01-2026 22:01");
			assertEquals(OffsetDateTime.parse("2026-01-15T12:01+09:00"), field.get());
		});
	}

	@Test
	void offsetDateTimeInTheRepeatedHour() {
		inZone(NEW_YORK, () -> {
			TemporalField<OffsetDateTime> field = offsetDateTimeField();
			// typed, the earlier of the two
			field.setText("01-11-2026 01:30");
			assertEquals(OffsetDateTime.parse("2026-11-01T01:30-04:00"), field.get());
			// the second 01:30 of the autumn change, shown as the first, read back as itself
			OffsetDateTime second = OffsetDateTime.parse("2026-11-01T01:30-05:00");
			field.set(second);
			assertEquals("01-11-2026 01:30", field.getText());
			assertEquals(second, field.get());
			OffsetDateTime first = OffsetDateTime.parse("2026-11-01T01:30-04:00");
			field.set(first);
			assertEquals(first, field.get());
		});
	}

	@Test
	void offsetDateTimeSkippedRefused() {
		inZone(NEW_YORK, () -> {
			TemporalField<OffsetDateTime> field = offsetDateTimeField();
			// the spring change skips from 02:00 to 03:00
			field.setText("08-03-2026 02:30");
			assertNull(field.get());
			field.setText("08-03-2026 03:30");
			assertEquals(OffsetDateTime.parse("2026-03-08T03:30-04:00"), field.get());
		});
	}

	private static TemporalField<OffsetDateTime> offsetDateTimeField() {
		return TemporalField.builder()
						.type(OffsetDateTime.class)
						.dateTimePattern("dd-MM-yyyy HH:mm")
						.build();
	}

	// the display zone being the JVM's, when the field is built
	private static void inZone(String zone, Runnable test) {
		TimeZone timeZone = TimeZone.getDefault();
		try {
			TimeZone.setDefault(TimeZone.getTimeZone(zone));
			test.run();
		}
		finally {
			TimeZone.setDefault(timeZone);
		}
	}
}
