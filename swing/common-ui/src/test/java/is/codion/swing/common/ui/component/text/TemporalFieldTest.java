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

import is.codion.common.reactive.value.Value;
import is.codion.swing.common.ui.component.value.ComponentValue;

import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.KeyStroke;
import java.awt.event.ActionEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.Year;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.TimeZone;

import static java.awt.event.KeyEvent.VK_UP;
import static org.junit.jupiter.api.Assertions.*;

public final class TemporalFieldTest {

	@Test
	void quotedLiteral() {
		LocalDateTime dateTime = LocalDateTime.of(2026, 1, 15, 12, 0);
		TemporalField<LocalDateTime> field = TemporalField.builder()
						.type(LocalDateTime.class)
						.dateTimePattern("yyyy-MM-dd'T'HH:mm")
						.adjustable(true)
						.build();
		field.set(dateTime);
		assertEquals("2026-01-15T12:00", field.getText());
		assertEquals(dateTime, field.get());
		// adjusted by the part under the caret, the hours following the literal
		field.setCaretPosition(11);
		perform(field, KeyStroke.getKeyStroke(VK_UP, 0));
		assertEquals(dateTime.plusHours(1), field.get());
		// a quote, within a literal and outside one
		TemporalField<LocalTime> time = TemporalField.builder()
						.type(LocalTime.class)
						.dateTimePattern("HH:mm 'o''clock' ''")
						.build();
		time.set(LocalTime.of(12, 0));
		assertEquals("12:00 o'clock '", time.getText());
		assertEquals(LocalTime.of(12, 0), time.get());
	}

	@Test
	void otherTypeGivenAParser() {
		TemporalField<Year> field = TemporalField.builder()
						.type(Year.class)
						.dateTimePattern("yyyy")
						.dateTimeParser(Year::parse)
						.adjustable(true)
						.build();
		field.set(Year.of(2026));
		assertEquals("2026", field.getText());
		assertEquals(Year.of(2026), field.get());
		perform(field, KeyStroke.getKeyStroke(VK_UP, 0));
		assertEquals(Year.of(2027), field.get());
		// without one
		assertThrows(IllegalStateException.class, () -> TemporalField.builder()
						.type(Year.class)
						.dateTimePattern("yyyy")
						.build());
	}

	@Test
	void valueSetReadsBackAsItself() {
		// what the pattern does not show is kept while the text is as it was set
		LocalDateTime dateTime = LocalDateTime.of(2026, 6, 15, 12, 30, 45, 123_000_000);
		TemporalField<LocalDateTime> field = TemporalField.builder()
						.type(LocalDateTime.class)
						.dateTimePattern("dd-MM-yyyy HH:mm")
						.adjustable(true)
						.build();
		field.set(dateTime);
		assertEquals("15-06-2026 12:30", field.getText());
		assertEquals(dateTime, field.get());
		assertEquals(dateTime, field.optional().orElse(null));
		// another value shown the same
		field.set(dateTime.plusSeconds(1));
		assertEquals("15-06-2026 12:30", field.getText());
		assertEquals(dateTime.plusSeconds(1), field.get());
		assertEquals(dateTime.plusSeconds(1), field.optional().orElse(null));
		// adjusted
		field.setCaretPosition(0);
		perform(field, KeyStroke.getKeyStroke(VK_UP, 0));
		assertEquals("16-06-2026 12:30", field.getText());
		assertEquals(dateTime.plusSeconds(1).plusDays(1), field.get());
		// edited, the value is the one the text shows
		field.setText("17-06-2026 12:30");
		assertEquals(LocalDateTime.of(2026, 6, 17, 12, 30), field.get());
		assertEquals(LocalDateTime.of(2026, 6, 17, 12, 30), field.optional().orElse(null));

		// the year of the era and a two-digit year
		TemporalField<LocalDate> eraField = TemporalField.builder()
						.type(LocalDate.class)
						.dateTimePattern("dd-MM-yyyy")
						.build();
		eraField.set(LocalDate.of(-44, 3, 15));
		assertEquals("15-03-0045", eraField.getText());
		assertEquals(LocalDate.of(-44, 3, 15), eraField.get());
		TemporalField<LocalDate> twoDigitField = TemporalField.builder()
						.type(LocalDate.class)
						.dateTimePattern("dd-MM-yy")
						.build();
		twoDigitField.set(LocalDate.of(1985, 6, 15));
		assertEquals("15-06-85", twoDigitField.getText());
		assertEquals(LocalDate.of(1985, 6, 15), twoDigitField.get());

		// linked, nothing typed
		Value<LocalDateTime> linked = Value.nullable(dateTime);
		ComponentValue<TemporalField<LocalDateTime>, LocalDateTime> componentValue = TemporalField.builder()
						.type(LocalDateTime.class)
						.dateTimePattern("dd-MM-yyyy HH:mm")
						.link(linked)
						.buildValue();
		assertEquals(dateTime, componentValue.get());
		assertEquals(dateTime, linked.get());
	}

	@Test
	void dateOrTimeWhichDoesNotExist() {
		TemporalField<LocalDate> dateField = TemporalField.builder()
						.type(LocalDate.class)
						.dateTimePattern("dd-MM-yyyy")
						.build();
		dateField.setText("28-02-2026");
		assertEquals(LocalDate.of(2026, 2, 28), dateField.get());
		// a day beyond the end of the month
		dateField.setText("31-02-2026");
		assertNull(dateField.get());
		assertFalse(dateField.optional().isPresent());
		dateField.setText("29-02-2025");
		assertNull(dateField.get());
		dateField.setText("29-02-2024");
		assertEquals(LocalDate.of(2024, 2, 29), dateField.get());
		dateField.setText("31-04-2026");
		assertNull(dateField.get());
		dateField.setText("30-04-2026");
		assertEquals(LocalDate.of(2026, 4, 30), dateField.get());

		// the end of the day
		TemporalField<LocalTime> timeField = TemporalField.builder()
						.type(LocalTime.class)
						.dateTimePattern("HH:mm")
						.build();
		timeField.setText("24:00");
		assertNull(timeField.get());
		timeField.setText("00:00");
		assertEquals(LocalTime.MIDNIGHT, timeField.get());
		TemporalField<LocalDateTime> dateTimeField = TemporalField.builder()
						.type(LocalDateTime.class)
						.dateTimePattern("dd-MM-yyyy HH:mm")
						.build();
		dateTimeField.setText("31-12-2026 24:00");
		assertNull(dateTimeField.get());
		dateTimeField.setText("31-12-2026 23:59");
		assertEquals(LocalDateTime.of(2026, 12, 31, 23, 59), dateTimeField.get());

		// a day the year of the value being edited does not have
		TemporalField<LocalDate> twoDigitField = TemporalField.builder()
						.type(LocalDate.class)
						.dateTimePattern("dd-MM-yy")
						.build();
		twoDigitField.set(LocalDate.of(1900, 2, 28));
		twoDigitField.setText("29-02-00");
		assertNull(twoDigitField.get());

		inZone(NEW_YORK, () -> {
			TemporalField<OffsetDateTime> offsetField = offsetDateTimeField();
			offsetField.setText("31-02-2026 12:00");
			assertNull(offsetField.get());
			offsetField.setText("28-02-2026 24:00");
			assertNull(offsetField.get());
			offsetField.setText("28-02-2026 12:00");
			assertEquals(OffsetDateTime.parse("2026-02-28T12:00-05:00"), offsetField.get());
			offsetField = offsetDateTimeField("dd-MM-yyyy HH:mm xxx");
			offsetField.setText("31-02-2026 12:00 +09:00");
			assertNull(offsetField.get());
			offsetField.setText("28-02-2026 12:00 +09:00");
			assertEquals(OffsetDateTime.parse("2026-02-28T12:00+09:00"), offsetField.get());

			TemporalField<Instant> instantField = instantField("dd-MM-yyyy HH:mm");
			instantField.setText("31-02-2026 12:00");
			assertNull(instantField.get());
			instantField.setText("28-02-2026 12:00");
			assertEquals(Instant.parse("2026-02-28T17:00:00Z"), instantField.get());
			// an offset typed, other than the one the zone has
			instantField = instantField("dd-MM-yyyy HH:mm xxx");
			instantField.setText("31-02-2026 12:00 +09:00");
			assertNull(instantField.get());
			instantField.setText("28-02-2026 12:00 +09:00");
			assertEquals(Instant.parse("2026-02-28T03:00:00Z"), instantField.get());
		});
	}

	private static final String NEW_YORK = "America/New_York";

	@Test
	void twoDigitYear() {
		TemporalField<LocalDate> field = TemporalField.builder()
						.type(LocalDate.class)
						.dateTimePattern("dd-MM-yy")
						.build();
		// a new value, of 2000 to 2099
		field.setText("16-06-85");
		assertEquals(LocalDate.of(2085, 6, 16), field.get());
		// edited, the digits of the year as shown, in the century of the value being edited
		field.set(LocalDate.of(1985, 6, 15));
		field.setText("16-06-85");
		assertEquals(LocalDate.of(1985, 6, 16), field.get());
		assertEquals(LocalDate.of(1985, 6, 16), field.optional().orElse(null));
		// other digits
		field.setText("16-06-86");
		assertEquals(LocalDate.of(2086, 6, 16), field.get());
		field.set(LocalDate.of(2100, 1, 1));
		field.setText("02-01-00");
		assertEquals(LocalDate.of(2100, 1, 2), field.get());
		// a day the year of the value being edited does not have
		field.set(LocalDate.of(1900, 2, 28));
		field.setText("29-02-00");
		assertNotEquals(LocalDate.of(2000, 2, 29), field.get());
		// a year before the common era, its two digits those of the year of the era, 45 BCE
		field.set(LocalDate.of(-44, 3, 15));
		assertEquals("15-03-45", field.getText());
		field.setText("16-03-45");
		assertEquals(LocalDate.of(-44, 3, 16), field.get());
		field.setText("16-03-44");
		assertEquals(LocalDate.of(2044, 3, 16), field.get());
		// 1 BCE
		field.set(LocalDate.of(0, 3, 15));
		assertEquals("15-03-01", field.getText());
		field.setText("16-03-01");
		assertEquals(LocalDate.of(0, 3, 16), field.get());
		// nothing being edited
		field.set(null);
		field.setText("16-06-85");
		assertEquals(LocalDate.of(2085, 6, 16), field.get());

		// four digits, as typed
		TemporalField<LocalDate> fourDigits = TemporalField.builder()
						.type(LocalDate.class)
						.dateTimePattern("dd-MM-yyyy")
						.build();
		fourDigits.set(LocalDate.of(1985, 6, 15));
		fourDigits.setText("15-06-2085");
		assertEquals(LocalDate.of(2085, 6, 15), fourDigits.get());

		// linked, the day typed over
		Value<LocalDateTime> linked = Value.nullable(LocalDateTime.of(1985, 6, 15, 12, 30));
		TemporalField<LocalDateTime> linkedField = TemporalField.builder()
						.type(LocalDateTime.class)
						.dateTimePattern("dd.MM.yy HH:mm")
						.link(linked)
						.build();
		linkedField.setText("16.06.85 12:30");
		assertEquals(LocalDateTime.of(1985, 6, 16, 12, 30), linked.get());

		inZone(NEW_YORK, () -> {
			// shown in the zone, which was not on daylight saving time on this day in 1985, and is in 2085
			TemporalField<OffsetDateTime> offsetField = offsetDateTimeField("dd-MM-yy HH:mm");
			offsetField.set(OffsetDateTime.parse("1985-04-10T12:00-05:00"));
			assertEquals("10-04-85 12:00", offsetField.getText());
			offsetField.setText("11-04-85 12:00");
			assertEquals(OffsetDateTime.parse("1985-04-11T12:00-05:00"), offsetField.get());
			offsetField.setText("11-04-86 12:00");
			assertEquals(OffsetDateTime.parse("2086-04-11T12:00-04:00").toInstant(), offsetField.get().toInstant());
			// in its own offset
			offsetField = offsetDateTimeField("dd-MM-yy HH:mm xxx");
			offsetField.set(OffsetDateTime.parse("1985-04-10T12:00+09:00"));
			offsetField.setText("11-04-85 12:00 +09:00");
			assertEquals(OffsetDateTime.parse("1985-04-11T12:00+09:00"), offsetField.get());

			TemporalField<Instant> instantField = instantField("dd-MM-yy HH:mm");
			instantField.set(Instant.parse("1985-04-10T17:00:00Z"));
			assertEquals("10-04-85 12:00", instantField.getText());
			instantField.setText("11-04-85 12:00");
			assertEquals(Instant.parse("1985-04-11T17:00:00Z"), instantField.get());
			instantField = instantField("dd-MM-yy HH:mm xxx");
			instantField.set(Instant.parse("1985-04-10T17:00:00Z"));
			assertEquals("10-04-85 12:00 -05:00", instantField.getText());
			instantField.setText("11-04-85 12:00 -05:00");
			assertEquals(Instant.parse("1985-04-11T17:00:00Z"), instantField.get());
		});
	}

	@Test
	void offsetDateTimeAdjustedInTheDisplayZone() {
		inZone(NEW_YORK, () -> {
			TemporalField<OffsetDateTime> field = TemporalField.builder()
							.type(OffsetDateTime.class)
							.dateTimePattern("dd-MM-yyyy HH:mm")
							.adjustable(true)
							.build();
			// the day before the autumn change, the day under the caret
			field.set(OffsetDateTime.parse("2026-10-31T12:00-04:00"));
			field.setCaretPosition(0);
			perform(field, KeyStroke.getKeyStroke(VK_UP, 0));
			assertEquals("01-11-2026 12:00", field.getText());
			// the instant shown, in the offset of the value edited
			assertEquals(OffsetDateTime.parse("2026-11-01T13:00-04:00"), field.get());
			// an offset in the pattern, adjusted in the value's own offset
			field = TemporalField.builder()
							.type(OffsetDateTime.class)
							.dateTimePattern("dd-MM-yyyy HH:mm xxx")
							.adjustable(true)
							.build();
			field.set(OffsetDateTime.parse("2026-10-31T12:00-04:00"));
			field.setCaretPosition(0);
			perform(field, KeyStroke.getKeyStroke(VK_UP, 0));
			assertEquals("01-11-2026 12:00 -04:00", field.getText());
		});
	}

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
			// edited within the hour, still the second
			field.setText("01-11-2026 01:45");
			assertEquals(OffsetDateTime.parse("2026-11-01T01:45-05:00"), field.get());
			OffsetDateTime first = OffsetDateTime.parse("2026-11-01T01:30-04:00");
			field.set(first);
			assertEquals(first, field.get());
			// typed while a value outside the hour is edited, the earlier, whatever the offset of that value,
			// in which it is kept
			field.set(OffsetDateTime.parse("2026-01-15T12:00-05:00"));
			field.setText("01-11-2026 01:30");
			assertEquals(OffsetDateTime.parse("2026-11-01T00:30-05:00"), field.get());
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

	@Test
	void offsetDateTimeOffsetTyped() {
		inZone(NEW_YORK, () -> {
			// an offset in the pattern, shown in the value's own offset and typed
			TemporalField<OffsetDateTime> field = offsetDateTimeField("dd-MM-yyyy HH:mm xxx");
			OffsetDateTime tokyo = OffsetDateTime.parse("2026-01-15T12:00+09:00");
			field.set(tokyo);
			assertEquals("15-01-2026 12:00 +09:00", field.getText());
			assertEquals(tokyo, field.get());
			field.setText("15-01-2026 12:00 -03:30");
			assertEquals(OffsetDateTime.parse("2026-01-15T12:00-03:30"), field.get());
			field.setText("15-01-2026 12:00 ?03:30");
			assertNull(field.get());
			// without a colon
			field = offsetDateTimeField("dd-MM-yyyy HH:mm Z");
			field.set(tokyo);
			assertEquals("15-01-2026 12:00 +0900", field.getText());
			assertEquals(tokyo, field.get());
			// XXX taken as xxx, a mask having no room for the Z it formats UTC as
			OffsetDateTime utc = OffsetDateTime.parse("2026-01-15T12:00Z");
			field = offsetDateTimeField("dd-MM-yyyy HH:mm XXX");
			field.set(utc);
			assertEquals("15-01-2026 12:00 +00:00", field.getText());
			assertEquals(utc, field.get());
			// a quoted offset letter is a literal
			field = offsetDateTimeField("dd-MM-yyyy HH:mm 'Z'");
			field.set(utc);
			assertEquals("15-01-2026 07:00 Z", field.getText());
			assertEquals(utc, field.get());
		});
		// an offset of a variable width, refused
		for (String pattern : new String[] {"HH:mm X", "HH:mm x", "HH:mm XXXX", "HH:mm xxxxx", "HH:mm ZZZZ", "HH:mm ZZZZZ", "HH:mm O", "HH:mm OOOO"}) {
			assertThrows(IllegalArgumentException.class, () -> offsetDateTimeField(pattern), pattern);
		}
	}

	@Test
	void instant() {
		inZone(NEW_YORK, () -> {
			TemporalField<Instant> field = instantField("dd-MM-yyyy HH:mm");
			// typed in the display zone
			field.setText("15-01-2026 12:00");
			assertEquals(Instant.parse("2026-01-15T17:00:00Z"), field.get());
			// a new value, the earlier of the two 01:30 of the autumn change
			field.setText("01-11-2026 01:30");
			assertEquals(Instant.parse("2026-11-01T05:30:00Z"), field.get());
			// shown in the display zone
			Instant instant = Instant.parse("2026-01-15T03:00:00Z");
			field.set(instant);
			assertEquals("14-01-2026 22:00", field.getText());
			assertEquals(instant, field.get());
			// typed while it is edited, still the earlier
			field.setText("01-11-2026 01:30");
			assertEquals(Instant.parse("2026-11-01T05:30:00Z"), field.get());
			// the second, shown as the first, read back as itself
			Instant second = Instant.parse("2026-11-01T06:30:00Z");
			field.set(second);
			assertEquals("01-11-2026 01:30", field.getText());
			assertEquals(second, field.get());
			// the spring change skips from 02:00 to 03:00
			field.setText("08-03-2026 02:30");
			assertNull(field.get());
			// an offset in the pattern, the display zone's shown, one typed taken as typed
			field = instantField("dd-MM-yyyy HH:mm xxx");
			field.set(instant);
			assertEquals("14-01-2026 22:00 -05:00", field.getText());
			assertEquals(instant, field.get());
			field.setText("15-01-2026 12:00 +09:00");
			assertEquals(instant, field.get());
		});
	}

	@Test
	void instantAdjustedInTheDisplayZone() {
		inZone(NEW_YORK, () -> {
			TemporalField<Instant> field = TemporalField.builder()
							.type(Instant.class)
							.dateTimePattern("dd-MM-yyyy HH:mm")
							.adjustable(true)
							.build();
			// the day before the autumn change, the day, month and year under the caret
			field.set(Instant.parse("2026-10-31T16:00:00Z"));
			field.setCaretPosition(0);
			perform(field, KeyStroke.getKeyStroke(VK_UP, 0));
			assertEquals("01-11-2026 12:00", field.getText());
			assertEquals(Instant.parse("2026-11-01T17:00:00Z"), field.get());
			field.setCaretPosition(3);
			perform(field, KeyStroke.getKeyStroke(VK_UP, 0));
			assertEquals("01-12-2026 12:00", field.getText());
			field.setCaretPosition(6);
			perform(field, KeyStroke.getKeyStroke(VK_UP, 0));
			assertEquals("01-12-2027 12:00", field.getText());
		});
	}

	@Test
	void offsetDateTimeCalendar() {
		inZone(NEW_YORK, () -> {
			TemporalField<OffsetDateTime> field = offsetDateTimeField();
			assertTrue(field.calendarControl().isPresent());
			// the date and time shown
			OffsetDateTime tokyo = OffsetDateTime.parse("2026-01-15T12:00+09:00");
			field.set(tokyo);
			assertEquals(LocalDateTime.parse("2026-01-14T22:00"), field.calendarValue());
			// selected as if typed, in the offset of the value edited
			field.calendarSelected(LocalDateTime.parse("2026-01-14T22:01"));
			assertEquals("14-01-2026 22:01", field.getText());
			assertEquals(OffsetDateTime.parse("2026-01-15T12:01+09:00"), field.get());
			// a local time the zone skips refused
			field.calendarSelected(LocalDateTime.parse("2026-03-08T02:30"));
			assertEquals("08-03-2026 02:30", field.getText());
			assertNull(field.get());
			// a new value
			field.set(null);
			assertNull(field.calendarValue());
			field.calendarSelected(LocalDateTime.parse("2026-07-15T12:00"));
			assertEquals(OffsetDateTime.parse("2026-07-15T12:00-04:00"), field.get());

			// an offset in the pattern, its own date and time, the offset in the text kept
			field = offsetDateTimeField("dd-MM-yyyy HH:mm xxx");
			field.set(tokyo);
			assertEquals(LocalDateTime.parse("2026-01-15T12:00"), field.calendarValue());
			field.calendarSelected(LocalDateTime.parse("2026-01-16T12:00"));
			assertEquals("16-01-2026 12:00 +09:00", field.getText());
			assertEquals(OffsetDateTime.parse("2026-01-16T12:00+09:00"), field.get());
			// a new value, the zone's offset
			field.set(null);
			field.calendarSelected(LocalDateTime.parse("2026-07-15T12:00"));
			assertEquals("15-07-2026 12:00 -04:00", field.getText());
			// a local time the zone skips refused, its offset left out
			field.set(null);
			field.calendarSelected(LocalDateTime.parse("2026-03-08T02:30"));
			assertEquals("08-03-2026 02:30 ___:__", field.getText());
			assertNull(field.get());
		});
	}

	@Test
	void instantCalendar() {
		inZone(NEW_YORK, () -> {
			TemporalField<Instant> field = instantField("dd-MM-yyyy HH:mm");
			assertTrue(field.calendarControl().isPresent());
			field.set(Instant.parse("2026-01-15T03:00:00Z"));
			assertEquals(LocalDateTime.parse("2026-01-14T22:00"), field.calendarValue());
			field.calendarSelected(LocalDateTime.parse("2026-07-15T12:00"));
			assertEquals(Instant.parse("2026-07-15T16:00:00Z"), field.get());
			field.calendarSelected(LocalDateTime.parse("2026-03-08T02:30"));
			assertNull(field.get());
			// an offset in the pattern, the zone's shown, at the date and time selected
			field = instantField("dd-MM-yyyy HH:mm xxx");
			field.set(Instant.parse("2026-01-15T03:00:00Z"));
			assertEquals(LocalDateTime.parse("2026-01-14T22:00"), field.calendarValue());
			field.calendarSelected(LocalDateTime.parse("2026-01-16T12:00"));
			assertEquals("16-01-2026 12:00 -05:00", field.getText());
			assertEquals(Instant.parse("2026-01-16T17:00:00Z"), field.get());
			// across the spring change, not the offset of the value edited
			field.calendarSelected(LocalDateTime.parse("2026-07-15T12:00"));
			assertEquals("15-07-2026 12:00 -04:00", field.getText());
			assertEquals(Instant.parse("2026-07-15T16:00:00Z"), field.get());
			// a local time the zone skips refused, its offset left out
			field.calendarSelected(LocalDateTime.parse("2026-03-08T02:30"));
			assertEquals("08-03-2026 02:30 ___:__", field.getText());
			assertNull(field.get());
			// in the hour the zone repeats, the earlier, the value edited not in it
			field.calendarSelected(LocalDateTime.parse("2026-11-01T01:30"));
			assertEquals(Instant.parse("2026-11-01T05:30:00Z"), field.get());
			// the second, edited, stays the second
			field.set(Instant.parse("2026-11-01T06:30:00Z"));
			field.calendarSelected(LocalDateTime.parse("2026-11-01T01:45"));
			assertEquals("01-11-2026 01:45 -05:00", field.getText());
			assertEquals(Instant.parse("2026-11-01T06:45:00Z"), field.get());
		});
	}

	@Test
	void twoDigitYearBase() {
		TemporalField<LocalDate> field = TemporalField.builder()
						.type(LocalDate.class)
						.dateTimePattern("dd-MM-yy")
						.twoDigitYearBase(1940)
						.build();
		// of 1940 to 2039
		field.setText("16-06-85");
		assertEquals(LocalDate.of(1985, 6, 16), field.get());
		field.setText("16-06-40");
		assertEquals(LocalDate.of(1940, 6, 16), field.get());
		field.setText("16-06-39");
		assertEquals(LocalDate.of(2039, 6, 16), field.get());
		// shown the same
		field.set(LocalDate.of(1985, 6, 15));
		assertEquals("15-06-85", field.getText());
		// a value of another century edited keeps it, its digits being the ones shown
		field.set(LocalDate.of(2085, 6, 15));
		field.setText("16-06-85");
		assertEquals(LocalDate.of(2085, 6, 16), field.get());
		field.setText("16-06-86");
		assertEquals(LocalDate.of(1986, 6, 16), field.get());
		// a day the year does not have
		field.set(null);
		field.setText("29-02-00");
		assertEquals(LocalDate.of(2000, 2, 29), field.get());
		field.setText("29-02-41");
		assertNull(field.get());

		// set before the pattern, a literal with the letter in it
		field = TemporalField.builder()
						.type(LocalDate.class)
						.twoDigitYearBase(1940)
						.dateTimePattern("'yy' dd.MM.yy")
						.build();
		field.setText("yy 16.06.85");
		assertEquals(LocalDate.of(1985, 6, 16), field.get());
		// four digits, as typed
		field = TemporalField.builder()
						.type(LocalDate.class)
						.dateTimePattern("dd-MM-yyyy")
						.twoDigitYearBase(1940)
						.build();
		field.setText("16-06-2085");
		assertEquals(LocalDate.of(2085, 6, 16), field.get());
		// a formatter set replaces it
		field = TemporalField.builder()
						.type(LocalDate.class)
						.dateTimePattern("dd-MM-yy")
						.twoDigitYearBase(1940)
						.dateTimeFormatter(DateTimeFormatter.ofPattern("dd-MM-yy"))
						.build();
		field.setText("16-06-85");
		assertEquals(LocalDate.of(2085, 6, 16), field.get());

		// with a time, and in a zone
		TemporalField<LocalDateTime> dateTimeField = TemporalField.builder()
						.type(LocalDateTime.class)
						.dateTimePattern("dd.MM.yy HH:mm")
						.twoDigitYearBase(1940)
						.build();
		dateTimeField.setText("16.06.85 12:30");
		assertEquals(LocalDateTime.of(1985, 6, 16, 12, 30), dateTimeField.get());
		inZone(NEW_YORK, () -> {
			TemporalField<OffsetDateTime> offsetField = TemporalField.builder()
							.type(OffsetDateTime.class)
							.dateTimePattern("dd-MM-yy HH:mm")
							.twoDigitYearBase(1940)
							.build();
			offsetField.setText("16-06-85 12:30");
			assertEquals(OffsetDateTime.parse("1985-06-16T12:30-04:00"), offsetField.get());
			TemporalField<Instant> instantField = TemporalField.builder()
							.type(Instant.class)
							.dateTimePattern("dd-MM-yy HH:mm")
							.twoDigitYearBase(1940)
							.build();
			instantField.setText("16-06-85 12:30");
			assertEquals(Instant.parse("1985-06-16T16:30:00Z"), instantField.get());
		});

		// the input
		TemporalInput<LocalDate> input = TemporalInput.builder()
						.type(LocalDate.class)
						.dateTimePattern("dd-MM-yy")
						.twoDigitYearBase(1940)
						.build();
		input.temporalField().setText("16-06-85");
		assertEquals(LocalDate.of(1985, 6, 16), input.get());

		// the default
		assertEquals(2000, TemporalField.TWO_DIGIT_YEAR_BASE.getOrThrow());
		TemporalField.TWO_DIGIT_YEAR_BASE.set(1940);
		try {
			field = TemporalField.builder()
							.type(LocalDate.class)
							.dateTimePattern("dd-MM-yy")
							.build();
			field.setText("16-06-85");
			assertEquals(LocalDate.of(1985, 6, 16), field.get());
		}
		finally {
			TemporalField.TWO_DIGIT_YEAR_BASE.set(2000);
		}
		assertThrows(IllegalArgumentException.class, () -> TemporalField.builder().type(LocalDate.class).twoDigitYearBase(0));
	}

	@Test
	void formatterWithoutZone() {
		inZone(NEW_YORK, () -> {
			// shown and read in the zone of the JVM, as with the formatter of a pattern
			DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");
			TemporalField<OffsetDateTime> offsetField = TemporalField.builder()
							.type(OffsetDateTime.class)
							.dateTimePattern("dd-MM-yyyy HH:mm")
							.dateTimeFormatter(formatter)
							.build();
			offsetField.set(OffsetDateTime.parse("2026-06-15T12:30+09:00"));
			assertEquals("14-06-2026 23:30", offsetField.getText());
			offsetField.setText("14-06-2026 23:31");
			assertEquals(OffsetDateTime.parse("2026-06-15T12:31+09:00"), offsetField.get());
			TemporalField<Instant> instantField = TemporalField.builder()
							.type(Instant.class)
							.dateTimePattern("dd-MM-yyyy HH:mm")
							.dateTimeFormatter(formatter)
							.build();
			instantField.set(Instant.parse("2026-06-15T03:30:00Z"));
			assertEquals("14-06-2026 23:30", instantField.getText());
			instantField.setText("14-06-2026 23:31");
			assertEquals(Instant.parse("2026-06-15T03:31:00Z"), instantField.get());
			// an offset in the pattern, an OffsetDateTime in its own, an Instant in the zone's
			DateTimeFormatter offsetFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm xxx");
			offsetField = TemporalField.builder()
							.type(OffsetDateTime.class)
							.dateTimePattern("dd-MM-yyyy HH:mm xxx")
							.dateTimeFormatter(offsetFormatter)
							.build();
			offsetField.set(OffsetDateTime.parse("2026-06-15T12:30+09:00"));
			assertEquals("15-06-2026 12:30 +09:00", offsetField.getText());
			instantField = TemporalField.builder()
							.type(Instant.class)
							.dateTimePattern("dd-MM-yyyy HH:mm xxx")
							.dateTimeFormatter(offsetFormatter)
							.build();
			instantField.set(Instant.parse("2026-06-15T03:30:00Z"));
			assertEquals("14-06-2026 23:30 -04:00", instantField.getText());
			// the zone of a formatter with one is kept
			offsetField = TemporalField.builder()
							.type(OffsetDateTime.class)
							.dateTimePattern("dd-MM-yyyy HH:mm")
							.dateTimeFormatter(formatter.withZone(ZoneId.of("Europe/Berlin")))
							.build();
			offsetField.set(OffsetDateTime.parse("2026-06-15T12:30+09:00"));
			assertEquals("15-06-2026 05:30", offsetField.getText());
			// a zone which is an offset: a time typed is brought to the offset of the value edited, as in any zone
			offsetField = TemporalField.builder()
							.type(OffsetDateTime.class)
							.dateTimePattern("dd-MM-yyyy HH:mm")
							.dateTimeFormatter(formatter.withZone(ZoneOffset.UTC))
							.build();
			offsetField.set(OffsetDateTime.parse("2026-06-15T12:30+09:00"));
			assertEquals("15-06-2026 03:30", offsetField.getText());
			offsetField.setText("15-06-2026 03:31");
			assertEquals(OffsetDateTime.parse("2026-06-15T12:31+09:00"), offsetField.get());
			// a new value gets the offset of the zone
			offsetField.set(null);
			offsetField.setText("15-06-2026 03:31");
			assertEquals(OffsetDateTime.parse("2026-06-15T03:31Z"), offsetField.get());
			instantField = TemporalField.builder()
							.type(Instant.class)
							.dateTimePattern("dd-MM-yyyy HH:mm")
							.dateTimeFormatter(formatter.withZone(ZoneOffset.ofHours(9)))
							.build();
			instantField.set(Instant.parse("2026-06-15T03:30:00Z"));
			assertEquals("15-06-2026 12:30", instantField.getText());
			instantField.setText("15-06-2026 12:31");
			assertEquals(Instant.parse("2026-06-15T03:31:00Z"), instantField.get());
			// an offset in the pattern, the one typed taken
			offsetField = TemporalField.builder()
							.type(OffsetDateTime.class)
							.dateTimePattern("dd-MM-yyyy HH:mm xxx")
							.dateTimeFormatter(offsetFormatter.withZone(ZoneOffset.UTC))
							.build();
			offsetField.setText("15-06-2026 12:31 +09:00");
			assertEquals(OffsetDateTime.parse("2026-06-15T12:31+09:00"), offsetField.get());
			// a type without an instant is left as it is
			TemporalField<LocalDateTime> localField = TemporalField.builder()
							.type(LocalDateTime.class)
							.dateTimePattern("dd-MM-yyyy HH:mm")
							.dateTimeFormatter(formatter)
							.build();
			localField.set(LocalDateTime.of(2026, 6, 15, 12, 30));
			assertEquals("15-06-2026 12:30", localField.getText());
		});
	}

	@Test
	void calendarKeepsTheSeconds() {
		// the calendar having hours and minutes only
		TemporalField<LocalDateTime> field = TemporalField.builder()
						.type(LocalDateTime.class)
						.dateTimePattern("dd-MM-yyyy HH:mm:ss")
						.build();
		// no value
		field.calendarSelected(LocalDateTime.of(2026, 6, 15, 12, 30));
		assertEquals(LocalDateTime.of(2026, 6, 15, 12, 30), field.get());
		field.set(LocalDateTime.of(2026, 6, 15, 12, 30, 45));
		assertEquals(LocalDateTime.of(2026, 6, 15, 12, 30, 45), field.calendarValue());
		field.calendarSelected(LocalDateTime.of(2026, 6, 16, 13, 31));
		assertEquals("16-06-2026 13:31:45", field.getText());
		assertEquals(LocalDateTime.of(2026, 6, 16, 13, 31, 45), field.get());
		// and those the pattern does not show
		TemporalField<LocalDateTime> minutes = TemporalField.builder()
						.type(LocalDateTime.class)
						.dateTimePattern("dd-MM-yyyy HH:mm")
						.build();
		LocalDateTime dateTime = LocalDateTime.of(2026, 6, 15, 12, 30, 45, 123_000_000);
		minutes.set(dateTime);
		// confirmed as it was
		minutes.calendarSelected(LocalDateTime.of(2026, 6, 15, 12, 30));
		assertEquals(dateTime, minutes.get());
		minutes.calendarSelected(LocalDateTime.of(2026, 6, 16, 12, 30));
		assertEquals(dateTime.plusDays(1), minutes.get());

		inZone(NEW_YORK, () -> {
			TemporalField<OffsetDateTime> offsetField = offsetDateTimeField("dd-MM-yyyy HH:mm:ss");
			offsetField.set(OffsetDateTime.parse("2026-06-15T12:30:45-04:00"));
			offsetField.calendarSelected(LocalDateTime.of(2026, 6, 16, 13, 31));
			assertEquals("16-06-2026 13:31:45", offsetField.getText());
			assertEquals(OffsetDateTime.parse("2026-06-16T13:31:45-04:00"), offsetField.get());

			// those the pattern does not show, in the offset of the value edited
			OffsetDateTime tokyo = OffsetDateTime.parse("2026-06-15T12:30:45.123+09:00");
			TemporalField<OffsetDateTime> offsetMinutes = offsetDateTimeField();
			offsetMinutes.set(tokyo);
			offsetMinutes.calendarSelected(LocalDateTime.of(2026, 6, 16, 0, 31));
			assertEquals("16-06-2026 00:31", offsetMinutes.getText());
			assertEquals(OffsetDateTime.parse("2026-06-16T13:31:45.123+09:00"), offsetMinutes.get());
			// the value notified being the one with them
			Value<OffsetDateTime> linked = Value.nullable(tokyo);
			TemporalField<OffsetDateTime> linkedField = TemporalField.builder()
							.type(OffsetDateTime.class)
							.dateTimePattern("dd-MM-yyyy HH:mm")
							.link(linked)
							.build();
			linkedField.calendarSelected(LocalDateTime.of(2026, 6, 16, 0, 31));
			assertEquals(OffsetDateTime.parse("2026-06-16T13:31:45.123+09:00"), linked.get());
			// a time the zone skips is still no value
			offsetMinutes.calendarSelected(LocalDateTime.of(2026, 3, 8, 2, 30));
			assertNull(offsetMinutes.get());
			// an offset in the pattern, its own date and time
			TemporalField<OffsetDateTime> offsetShown = offsetDateTimeField("dd-MM-yyyy HH:mm xxx");
			offsetShown.set(tokyo);
			offsetShown.calendarSelected(LocalDateTime.of(2026, 6, 16, 13, 31));
			assertEquals("16-06-2026 13:31 +09:00", offsetShown.getText());
			assertEquals(OffsetDateTime.parse("2026-06-16T13:31:45.123+09:00"), offsetShown.get());

			Instant instant = Instant.parse("2026-06-15T16:30:45.123Z");
			TemporalField<Instant> instantMinutes = instantField("dd-MM-yyyy HH:mm");
			instantMinutes.set(instant);
			instantMinutes.calendarSelected(LocalDateTime.of(2026, 6, 16, 13, 31));
			assertEquals("16-06-2026 13:31", instantMinutes.getText());
			assertEquals(Instant.parse("2026-06-16T17:31:45.123Z"), instantMinutes.get());
			// an offset in the pattern, the zone's
			TemporalField<Instant> instantOffsetShown = instantField("dd-MM-yyyy HH:mm xxx");
			instantOffsetShown.set(instant);
			instantOffsetShown.calendarSelected(LocalDateTime.of(2026, 1, 16, 13, 31));
			assertEquals("16-01-2026 13:31 -05:00", instantOffsetShown.getText());
			assertEquals(Instant.parse("2026-01-16T18:31:45.123Z"), instantOffsetShown.get());

			TemporalField<Instant> instantField = instantField("dd-MM-yyyy HH:mm:ss");
			instantField.set(Instant.parse("2026-06-15T16:30:45Z"));
			instantField.calendarSelected(LocalDateTime.of(2026, 6, 16, 13, 31));
			assertEquals(Instant.parse("2026-06-16T17:31:45Z"), instantField.get());
		});
	}

	private static TemporalField<Instant> instantField(String dateTimePattern) {
		return TemporalField.builder()
						.type(Instant.class)
						.dateTimePattern(dateTimePattern)
						.build();
	}

	private static TemporalField<OffsetDateTime> offsetDateTimeField(String dateTimePattern) {
		return TemporalField.builder()
						.type(OffsetDateTime.class)
						.dateTimePattern(dateTimePattern)
						.build();
	}

	private static TemporalField<OffsetDateTime> offsetDateTimeField() {
		return TemporalField.builder()
						.type(OffsetDateTime.class)
						.dateTimePattern("dd-MM-yyyy HH:mm")
						.build();
	}

	private static void perform(JComponent component, KeyStroke keyStroke) {
		component.getActionMap().get(component.getInputMap().get(keyStroke))
						.actionPerformed(new ActionEvent(component, ActionEvent.ACTION_PERFORMED, null));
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
