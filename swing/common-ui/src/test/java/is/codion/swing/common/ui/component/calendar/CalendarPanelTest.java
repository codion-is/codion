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
package is.codion.swing.common.ui.component.calendar;

import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.DefaultKeyboardFocusManager;
import java.awt.KeyboardFocusManager;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

public final class CalendarPanelTest {

	@Test
	void events() {
		AtomicInteger dateChangedCounter = new AtomicInteger();
		AtomicInteger dateTimeChangedCounter = new AtomicInteger();
		LocalDateTime startDate = LocalDateTime.of(2021, 8, 21, 16, 30);
		CalendarPanel panel = CalendarPanel.builder()
						.value(startDate)
						.build();

		Consumer<LocalDate> dateConsumer = date -> dateChangedCounter.incrementAndGet();
		Consumer<LocalDateTime> dateTimeConsumer = dateTime -> dateTimeChangedCounter.incrementAndGet();

		panel.date().addConsumer(dateConsumer);
		panel.dateTime().addConsumer(dateTimeConsumer);

		panel.date().set(startDate.toLocalDate());

		assertEquals(0, dateChangedCounter.get());
		assertEquals(0, dateTimeChangedCounter.get());//the time is left as it is

		panel.dateTime().set(startDate.minusMinutes(1));

		assertEquals(0, dateChangedCounter.get());
		assertEquals(1, dateTimeChangedCounter.get());//the minutes

		panel.dateTime().set(startDate.withMonth(7));

		assertEquals(1, dateChangedCounter.get());

		panel.dateTime().set(startDate.withMonth(7).withDayOfMonth(18));

		assertEquals(2, dateChangedCounter.get());

		panel.date().removeConsumer(dateConsumer);
		panel.dateTime().removeConsumer(dateTimeConsumer);

		assertSame(panel.date().changed(), panel.date().changed());
		assertSame(panel.dateTime().changed(), panel.dateTime().changed());
		assertSame(panel.zonedDateTime().changed(), panel.zonedDateTime().changed());
		assertSame(panel.offsetDateTime().changed(), panel.offsetDateTime().changed());
	}

	@Test
	void valueSetNotifiedOnce() {
		// the year, month, day, hour, minute and zone being values of their own, set in turn
		CalendarPanel panel = CalendarPanel.builder()
						.value(LocalDateTime.of(2024, 1, 31, 16, 30))
						.build();
		List<LocalDate> dates = new ArrayList<>();
		List<LocalDateTime> dateTimes = new ArrayList<>();
		List<ZonedDateTime> zoned = new ArrayList<>();
		panel.date().addConsumer(dates::add);
		panel.dateTime().addConsumer(dateTimes::add);
		panel.zonedDateTime().addConsumer(zoned::add);
		// not the 31st of January 2025 and the 28th of February on the way
		panel.date().set(LocalDate.of(2025, 2, 10));
		assertEquals(singletonList(LocalDate.of(2025, 2, 10)), dates);
		assertEquals(singletonList(LocalDateTime.of(2025, 2, 10, 16, 30)), dateTimes);
		assertEquals(1, zoned.size());
		panel.dateTime().set(LocalDateTime.of(2026, 3, 31, 8, 15));
		assertEquals(asList(LocalDate.of(2025, 2, 10), LocalDate.of(2026, 3, 31)), dates);
		assertEquals(asList(LocalDateTime.of(2025, 2, 10, 16, 30), LocalDateTime.of(2026, 3, 31, 8, 15)), dateTimes);
		assertEquals(2, zoned.size());
		// the date and time in another zone
		ZonedDateTime tokyo = ZonedDateTime.of(LocalDateTime.of(2027, 4, 30, 9, 45), ZoneId.of("Asia/Tokyo"));
		panel.zonedDateTime().set(tokyo);
		assertEquals(3, dates.size());
		assertEquals(3, dateTimes.size());
		assertEquals(3, zoned.size());
		assertEquals(tokyo, zoned.get(2));
		// a month without the day shown, by key
		panel.dateTime().set(LocalDateTime.of(2027, 3, 31, 9, 45));
		dates.clear();
		panel.nextMonth();
		assertEquals(singletonList(LocalDate.of(2027, 4, 30)), dates);
		// nothing changed, nothing notified
		panel.date().set(LocalDate.of(2027, 4, 30));
		assertEquals(1, dates.size());
	}

	@Test
	void dateSetKeepsTheTime() {
		LocalDateTime startDate = LocalDateTime.of(2021, 8, 21, 16, 30);
		CalendarPanel panel = CalendarPanel.builder()
						.value(startDate)
						.build();
		panel.date().set(LocalDate.of(2022, 2, 10));
		assertEquals(LocalDate.of(2022, 2, 10), panel.date().get());
		assertEquals(LocalDateTime.of(2022, 2, 10, 16, 30), panel.dateTime().get());
		// without a time
		CalendarPanel datePanel = CalendarPanel.builder()
						.value(startDate.toLocalDate())
						.build();
		datePanel.date().set(LocalDate.of(2022, 2, 10));
		assertEquals(LocalDate.of(2022, 2, 10), datePanel.date().get());
	}

	@Test
	void navigation() {
		LocalDateTime startDate = LocalDateTime.of(2021, 8, 21, 16, 30);
		CalendarPanel panel = CalendarPanel.builder()
						.value(startDate)
						.build();

		panel.previousYear();
		assertEquals(startDate.withYear(2020), panel.dateTime().get());
		panel.nextYear();
		assertEquals(startDate, panel.dateTime().get());

		panel.previousMonth();
		assertEquals(startDate.withMonth(7), panel.dateTime().get());
		panel.nextMonth();
		assertEquals(startDate, panel.dateTime().get());

		panel.previousWeek();
		assertEquals(startDate.withDayOfMonth(14), panel.dateTime().get());
		panel.nextWeek();
		assertEquals(startDate, panel.dateTime().get());

		panel.previousDay();
		assertEquals(startDate.withDayOfMonth(20), panel.dateTime().get());
		panel.nextDay();
		assertEquals(startDate, panel.dateTime().get());

		panel.previousHour();
		assertEquals(startDate.withHour(15), panel.dateTime().get());
		panel.nextHour();
		assertEquals(startDate, panel.dateTime().get());

		panel.previousMinute();
		assertEquals(startDate.withMinute(29), panel.dateTime().get());
		panel.nextMinute();
		assertEquals(startDate, panel.dateTime().get());

		LocalDateTime date = LocalDateTime.of(2021, 12, 31, 23, 59);
		panel.dateTime().set(date);

		panel.nextHour();
		assertEquals(date.withYear(2022).withMonth(1).withDayOfMonth(1).withHour(0).withMinute(59), panel.dateTime().get());
		panel.previousHour();
		assertEquals(date, panel.dateTime().get());

		panel.nextMinute();
		assertEquals(date.withYear(2022).withMonth(1).withDayOfMonth(1).withHour(0).withMinute(0), panel.dateTime().get());
		panel.previousMinute();
		assertEquals(date, panel.dateTime().get());
	}

	@Test
	void weekNumbers() {
		LocalDateTime startDate = LocalDateTime.of(2022, 6, 14, 0, 0);

		CalendarPanel panel = CalendarPanel.builder()
						.value(startDate)
						.includeWeekNumbers(true)
						.build();

		assertEquals(startDate, panel.dateTime().get());

		panel.dateTime().set(startDate.withMonth(1));
		assertEquals(startDate.withMonth(1), panel.dateTime().get());
	}

	@Test
	void focusLeftWhereItIs() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			AtomicReference<Component> focusOwner = new AtomicReference<>(new JTextField());
			AtomicInteger cleared = new AtomicInteger();
			KeyboardFocusManager focusManager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
			KeyboardFocusManager.setCurrentKeyboardFocusManager(new DefaultKeyboardFocusManager() {
				@Override
				public Component getFocusOwner() {
					return focusOwner.get();
				}

				@Override
				public void clearFocusOwner() {
					cleared.incrementAndGet();
				}
			});
			try {
				// the focus elsewhere, in a field of the form the calendar is in
				CalendarPanel panel = CalendarPanel.builder()
								.value(LocalDate.of(2026, 5, 15))
								.build();
				assertEquals(0, cleared.get());
				panel.date().set(LocalDate.of(2026, 7, 10));
				panel.nextYear();
				assertEquals(0, cleared.get());
				// on a day, which is about to be removed and laid out again
				focusOwner.set(dayLabel(panel, "10", true));
				panel.date().set(LocalDate.of(2026, 8, 10));
				assertEquals(1, cleared.get());
				// the same month, the days as they are
				panel.date().set(LocalDate.of(2026, 8, 11));
				assertEquals(1, cleared.get());
			}
			finally {
				KeyboardFocusManager.setCurrentKeyboardFocusManager(focusManager);
			}
		});
	}

	@Test
	void doubleClick() throws Exception {
		// on the Event Dispatch Thread, where the days are laid out at once
		SwingUtilities.invokeAndWait(() -> {
			CalendarPanel panel = CalendarPanel.builder()
							.value(LocalDate.of(2026, 5, 15))
							.firstDayOfWeek(DayOfWeek.MONDAY)
							.build();
			List<Integer> doubleClicked = new ArrayList<>();
			panel.doubleClicked().addConsumer(doubleClicked::add);
			// April 29th, a day of the previous month, the first click moving to it,
			// the second one on the day then at its place, April 1st
			JLabel april29 = dayLabel(panel, "29", false);
			Container days = april29.getParent();
			int index = days.getComponentZOrder(april29);
			click(april29, 1);
			assertEquals(LocalDate.of(2026, 4, 29), panel.date().get());
			assertEquals("1", ((JLabel) days.getComponent(index)).getText());
			click(days.getComponent(index), 2);
			assertEquals(LocalDate.of(2026, 4, 29), panel.date().get());
			assertEquals(0, doubleClicked.size());
			// a day of the next month, the day then at its place one of the month before
			panel.date().set(LocalDate.of(2026, 2, 15));
			JLabel march4 = dayLabel(panel, "4", false);
			index = days.getComponentZOrder(march4);
			click(march4, 1);
			assertEquals(LocalDate.of(2026, 3, 4), panel.date().get());
			click(days.getComponent(index), 2);
			assertEquals(LocalDate.of(2026, 3, 4), panel.date().get());
			assertEquals(0, doubleClicked.size());
			// a day of the month
			JLabel march20 = dayLabel(panel, "20", true);
			click(march20, 1);
			assertEquals(LocalDate.of(2026, 3, 20), panel.date().get());
			click(march20, 2);
			assertEquals(LocalDate.of(2026, 3, 20), panel.date().get());
			assertEquals(1, doubleClicked.size());
			assertEquals(20, doubleClicked.get(0));
		});
	}

	@Test
	void localDateTimeInAnHourTheZoneSkips() {
		TimeZone timeZone = TimeZone.getDefault();
		try {
			TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
			// the day daylight saving time begins, 02:00 to 03:00 skipped
			LocalDateTime skipped = LocalDateTime.of(2026, 3, 8, 2, 30);
			CalendarPanel panel = CalendarPanel.builder()
							.value(skipped)
							.build();
			assertEquals(skipped, panel.dateTime().get());
			assertEquals(skipped.toLocalDate(), panel.date().get());
			panel.dateTime().set(skipped.plusMinutes(1));
			assertEquals(skipped.plusMinutes(1), panel.dateTime().get());
			// the zoned one being in the zone
			assertEquals(ZonedDateTime.of(skipped.plusMinutes(1), ZoneId.systemDefault()), panel.zonedDateTime().get());
		}
		finally {
			TimeZone.setDefault(timeZone);
		}
	}

	@Test
	void customWeekConfiguration() {
		LocalDateTime startDate = LocalDateTime.of(2022, 1, 1, 0, 0);

		// Test custom week configuration
		CalendarPanel panel = CalendarPanel.builder()
						.value(startDate)
						.firstDayOfWeek(DayOfWeek.SUNDAY)
						.minimalDaysInFirstWeek(1)
						.includeWeekNumbers(true)
						.build();

		assertEquals(startDate, panel.dateTime().get());
	}

	@Test
	void timeZones() {
		LocalDateTime localDateTime = LocalDateTime.of(2022, 1, 1, 0, 0);
		ZoneId america = ZoneId.of("America/Los_Angeles");
		ZonedDateTime americanDateTime = ZonedDateTime.of(localDateTime, america);

		CalendarPanel panel = CalendarPanel.builder()
						.includeTime(true)
						.build();

		panel.dateTime().set(localDateTime);
		assertEquals(localDateTime, panel.dateTime().get());
		assertEquals(ZonedDateTime.of(localDateTime, ZoneId.systemDefault()), panel.zonedDateTime().get());

		panel.zonedDateTime().set(americanDateTime);

		LocalDateTime anotherDateTime = LocalDateTime.of(2025, 6, 3, 13, 40);
		panel.dateTime().set(anotherDateTime);

		assertEquals(ZonedDateTime.of(anotherDateTime, america), panel.zonedDateTime().get());

		panel.zonedDateTime().set(americanDateTime);
		assertEquals(americanDateTime.toLocalDate(), panel.date().get());
		assertEquals(americanDateTime.toLocalDateTime(), panel.dateTime().get());
	}

	private static void click(Component label, int clickCount) {
		MouseEvent clicked = new MouseEvent(label, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 1, 1,
						clickCount, false, MouseEvent.BUTTON1);
		for (MouseListener listener : label.getMouseListeners()) {
			listener.mouseClicked(clicked);
		}
	}

	// a day of the month being enabled, the days of the months before and after it not
	private static JLabel dayLabel(Container container, String day, boolean enabled) {
		for (Component component : container.getComponents()) {
			if (component instanceof JLabel && component.getMouseListeners().length > 0
							&& component.isEnabled() == enabled && ((JLabel) component).getText().equals(day)) {
				return (JLabel) component;
			}
			if (component instanceof Container) {
				JLabel label = dayLabel((Container) component, day, enabled);
				if (label != null) {
					return label;
				}
			}
		}

		return null;
	}
}
