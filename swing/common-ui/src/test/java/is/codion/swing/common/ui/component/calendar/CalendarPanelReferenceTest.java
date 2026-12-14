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
package is.codion.swing.common.ui.component.calendar;

import is.codion.swing.common.ui.key.KeyEvents;

import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;

import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * The calendar panel under a reference model: random sequences of dates and times set and of the keyboard
 * navigation, in a number of locales, with and without a time, the date and time of the panel, the days it lays out
 * and its week numbers compared after every step with plain date arithmetic. A key is the action its key binding calls.
 * <p>Run {@link #main(String[])} for a longer run: {@code [sequences] [steps] [seed]}.
 */
public final class CalendarPanelReferenceTest {

	private static final int SEQUENCES = 300;
	private static final int STEPS = 60;
	private static final long SEED = 1;

	private static final String[] LOCALES = {"en-US", "is-IS", "de-DE", "ar-EG", "fr-CA", "pt-BR", "he-IL", "ja-JP"};

	@Test
	void reference() throws Exception {
		String failure = onEDT(SEQUENCES, STEPS, SEED);
		if (failure != null) {
			fail(failure);
		}
	}

	public static void main(String[] args) throws Exception {
		int sequences = args.length > 0 ? Integer.parseInt(args[0]) : 1_000;
		int steps = args.length > 1 ? Integer.parseInt(args[1]) : STEPS;
		long seed = args.length > 2 ? Long.parseLong(args[2]) : SEED;
		String failure = onEDT(sequences, steps, seed);
		System.out.println(failure == null ? sequences + " sequences of " + steps + " steps" : failure);
		System.exit(0);
	}

	// on the Event Dispatch Thread, where the panel lays out its days at once
	private static String onEDT(int sequences, int steps, long seed) throws Exception {
		AtomicReference<String> failure = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> failure.set(run(sequences, steps, seed)));

		return failure.get();
	}

	private static String run(int sequences, int steps, long seed) {
		for (int sequence = 0; sequence < sequences; sequence++) {
			// consecutive seeds give nearly the same first draws
			Random random = new Random((seed * 1_000_003 + sequence) * 0x9E3779B97F4A7C15L);
			Locale locale = Locale.forLanguageTag(LOCALES[random.nextInt(LOCALES.length)]);
			boolean time = random.nextBoolean();
			LocalDateTime expected = dateTime(random);
			CalendarPanel.Builder builder = CalendarPanel.builder()
							.locale(locale)
							.includeWeekNumbers(true);
			if (time) {
				builder.value(expected);
			}
			else {
				builder.value(expected.toLocalDate());
				expected = expected.toLocalDate().atStartOfDay();
			}
			CalendarPanel panel = builder.build();
			WeekFields weekFields = WeekFields.of(locale);
			List<String> log = new ArrayList<>();
			log.add("built with " + expected);
			List<LocalDate> dates = new ArrayList<>();
			List<LocalDateTime> dateTimes = new ArrayList<>();
			panel.date().addConsumer(dates::add);
			panel.dateTime().addConsumer(dateTimes::add);
			try {
				check(panel, expected, weekFields);
				for (int step = 0; step < steps; step++) {
					LocalDateTime previous = expected;
					int choice = random.nextInt(16);
					if (choice == 0) {
						LocalDate date = dateTime(random).toLocalDate();
						log.add("date().set(" + date + ")");
						panel.date().set(date);
						// the time left as it is
						expected = LocalDateTime.of(date, expected.toLocalTime());
					}
					else if (choice == 1) {
						LocalDateTime dateTime = dateTime(random);
						log.add("dateTime().set(" + dateTime + ")");
						panel.dateTime().set(dateTime);
						expected = time ? dateTime : dateTime.toLocalDate().atStartOfDay();
					}
					else {
						int control = random.nextInt(time ? 12 : 8);
						ChronoUnit unit = new ChronoUnit[] {ChronoUnit.YEARS, ChronoUnit.MONTHS, ChronoUnit.WEEKS,
										ChronoUnit.DAYS, ChronoUnit.HOURS, ChronoUnit.MINUTES}[control / 2];
						boolean next = control % 2 == 1;
						log.add((next ? "next " : "previous ") + unit);
						perform(panel, keyStroke(unit, next));
						expected = unit.isDateBased()
										? LocalDateTime.of(expected.toLocalDate().plus(next ? 1 : -1, unit), expected.toLocalTime())
										: expected.plus(next ? 1 : -1, unit);
					}
					check(panel, expected, weekFields);
					// a change notified once, with the new value and no other on the way
					List<LocalDateTime> expectedDateTimes = expected.equals(previous) ? emptyList() : singletonList(expected);
					if (!expectedDateTimes.equals(dateTimes)) {
						fail("NOTIFIED " + dateTimes + " where " + expectedDateTimes + " expected");
					}
					List<LocalDate> expectedDates = expected.toLocalDate().equals(previous.toLocalDate()) ? emptyList() : singletonList(expected.toLocalDate());
					if (!expectedDates.equals(dates)) {
						fail("NOTIFIED " + dates + " where " + expectedDates + " expected");
					}
					dates.clear();
					dateTimes.clear();
				}
			}
			catch (RuntimeException | AssertionError e) {
				return "seed " + seed + ", sequence " + sequence + " [" + locale.toLanguageTag() + (time ? ", with a time" : "") + "]: " + message(e)
								+ "\nthe last steps:\n  " + String.join("\n  ", log.subList(Math.max(0, log.size() - 8), log.size()));
			}
		}

		return null;
	}

	private static String message(Throwable exception) {
		return exception instanceof AssertionError ? exception.getMessage() : exception.toString();
	}

	private static void check(CalendarPanel panel, LocalDateTime expected, WeekFields weekFields) {
		if (!expected.equals(panel.dateTime().get())) {
			fail("DATE AND TIME " + panel.dateTime().get() + " where " + expected + " expected");
		}
		if (!expected.toLocalDate().equals(panel.date().get())) {
			fail("DATE " + panel.date().get() + " where " + expected.toLocalDate() + " expected");
		}
		// the days laid out, six weeks from the first day of the week the month starts in
		DayOfWeek firstDayOfWeek = weekFields.getFirstDayOfWeek();
		LocalDate firstOfMonth = expected.toLocalDate().withDayOfMonth(1);
		LocalDate first = firstOfMonth.minusDays(Math.floorMod(firstOfMonth.getDayOfWeek().getValue() - firstDayOfWeek.getValue(), 7));
		List<String> days = new ArrayList<>();
		List<String> weeks = new ArrayList<>();
		for (int i = 0; i < 42; i++) {
			days.add(String.valueOf(first.plusDays(i).getDayOfMonth()));
		}
		for (int i = 0; i < 6; i++) {
			weeks.add(String.valueOf(first.plusWeeks(i).get(weekFields.weekOfWeekBasedYear())));
		}
		List<String> shownDays = labels(grid(panel, 6, 7));
		if (!days.equals(shownDays)) {
			fail("DAYS " + shownDays + " where " + days + " expected, " + expected);
		}
		List<String> shownWeeks = labels(grid(panel, 6, 1));
		if (!weeks.equals(shownWeeks)) {
			fail("WEEKS " + shownWeeks + " where " + weeks + " expected, " + expected);
		}
	}

	private static KeyStroke keyStroke(ChronoUnit unit, boolean next) {
		switch (unit) {
			case YEARS:
				return KeyStroke.getKeyStroke(next ? KeyEvent.VK_UP : KeyEvent.VK_DOWN, KeyEvents.MENU_SHORTCUT_MASK);
			case MONTHS:
				return KeyStroke.getKeyStroke(next ? KeyEvent.VK_UP : KeyEvent.VK_DOWN, InputEvent.SHIFT_DOWN_MASK);
			case WEEKS:
				return KeyStroke.getKeyStroke(next ? KeyEvent.VK_DOWN : KeyEvent.VK_UP, 0);
			case DAYS:
				return KeyStroke.getKeyStroke(next ? KeyEvent.VK_RIGHT : KeyEvent.VK_LEFT, 0);
			case HOURS:
				return KeyStroke.getKeyStroke(next ? KeyEvent.VK_UP : KeyEvent.VK_DOWN, InputEvent.SHIFT_DOWN_MASK | InputEvent.ALT_DOWN_MASK);
			default:
				return KeyStroke.getKeyStroke(next ? KeyEvent.VK_UP : KeyEvent.VK_DOWN, KeyEvents.MENU_SHORTCUT_MASK | InputEvent.ALT_DOWN_MASK);
		}
	}

	private static void perform(CalendarPanel panel, KeyStroke keyStroke) {
		Object key = panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(keyStroke);
		if (key == null) {
			throw new IllegalStateException("No key binding: " + keyStroke);
		}
		panel.getActionMap().get(key).actionPerformed(new ActionEvent(panel, ActionEvent.ACTION_PERFORMED, null));
	}

	private static JPanel grid(Container container, int rows, int columns) {
		for (Component component : container.getComponents()) {
			if (component instanceof JPanel && ((JPanel) component).getLayout() instanceof GridLayout) {
				GridLayout layout = (GridLayout) ((JPanel) component).getLayout();
				if (layout.getRows() == rows && layout.getColumns() == columns && ((JPanel) component).getComponentCount() == rows * columns) {
					return (JPanel) component;
				}
			}
			if (component instanceof Container) {
				JPanel grid = grid((Container) component, rows, columns);
				if (grid != null) {
					return grid;
				}
			}
		}

		return null;
	}

	private static List<String> labels(JPanel panel) {
		List<String> labels = new ArrayList<>();
		if (panel != null) {
			for (Component component : panel.getComponents()) {
				labels.add(((JLabel) component).getText());
			}
		}

		return labels;
	}

	private static LocalDateTime dateTime(Random random) {
		LocalDate date = LocalDate.of(1900 + random.nextInt(200), 1 + random.nextInt(12), 1).plusDays(random.nextInt(31));
		if (random.nextInt(4) == 0) {
			date = date.withDayOfMonth(date.lengthOfMonth());
		}

		return LocalDateTime.of(date, LocalTime.of(random.nextInt(24), random.nextInt(60)));
	}
}
