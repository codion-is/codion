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

import is.codion.swing.common.ui.component.value.ComponentValue;

import org.junit.jupiter.api.Test;

import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.text.DefaultEditorKit;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * The temporal field under a reference model: random sequences of typing, deleting, moving the caret, selecting,
 * setting a value or the text and adjusting, on fields of {@link LocalDate}, {@link LocalTime} and
 * {@link LocalDateTime} over a number of patterns, two-digit years and patterns without separators among them.
 * After every step the value of the field is compared with the rules: the value last set while the text is as it
 * was set, otherwise the date and time the text shows, read position by position, none unless complete and existing,
 * a two-digit year being that of the value last set if its digits are the same, otherwise of 2000 to 2099;
 * and a value adjusted is the value with one of the unit under the caret added or subtracted.
 * A key is the action its key binding calls.
 * <p>Run {@link #main(String[])} for a longer run: {@code [sequences] [steps] [seed]}.
 */
public final class TemporalFieldReferenceTest {

	private static final int SEQUENCES = 1_000;
	private static final int STEPS = 80;
	private static final long SEED = 1;

	private static final String[] DATE_PATTERNS = {"dd-MM-yyyy", "MM/dd/yyyy", "yyyy.MM.dd", "dd.MM.yy", "yyyyMMdd"};
	private static final String[] TIME_PATTERNS = {"HH:mm", "HH:mm:ss", "HH:mm:ss.SSS", "HHmm"};

	@Test
	void reference() throws Exception {
		String failure = onEDT(SEQUENCES, STEPS, SEED);
		if (failure != null) {
			fail(failure);
		}
	}

	public static void main(String[] args) throws Exception {
		int sequences = args.length > 0 ? Integer.parseInt(args[0]) : 2_000;
		int steps = args.length > 1 ? Integer.parseInt(args[1]) : STEPS;
		long seed = args.length > 2 ? Long.parseLong(args[2]) : SEED;
		String failure = onEDT(sequences, steps, seed);
		System.out.println(failure == null ? sequences + " sequences of " + steps + " steps" : failure);
		System.exit(0);
	}

	// on the Event Dispatch Thread, where the controls of the field follow its value at once
	private static String onEDT(int sequences, int steps, long seed) throws Exception {
		AtomicReference<String> failure = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> failure.set(run(sequences, steps, seed)));

		return failure.get();
	}

	private static String run(int sequences, int steps, long seed) {
		for (int sequence = 0; sequence < sequences; sequence++) {
			// consecutive seeds give nearly the same first draws
			Random random = new Random((seed * 1_000_003 + sequence) * 0x9E3779B97F4A7C15L);
			int kind = random.nextInt(3);
			String datePattern = DATE_PATTERNS[random.nextInt(DATE_PATTERNS.length)];
			String timePattern = TIME_PATTERNS[random.nextInt(TIME_PATTERNS.length)];
			Sequence<?> generated;
			if (kind == 0) {
				generated = new Sequence<>(LocalDate.class, datePattern, random);
			}
			else if (kind == 1) {
				generated = new Sequence<>(LocalTime.class, timePattern, random);
			}
			else {
				generated = new Sequence<>(LocalDateTime.class, datePattern + (random.nextBoolean() ? " " : "'T'") + timePattern, random);
			}
			try {
				generated.run(steps);
			}
			catch (RuntimeException | AssertionError e) {
				return "seed " + seed + ", sequence " + sequence + " [" + generated.type.getSimpleName() + " " + generated.pattern + "]: " + message(e)
								+ "\nthe last steps:\n  " + String.join("\n  ", generated.trace);
			}
		}

		return null;
	}

	private static String message(Throwable exception) {
		return exception instanceof AssertionError ? exception.getMessage() : exception.toString();
	}

	private static final class Sequence<T extends Temporal> {

		private final Class<T> type;
		private final String pattern;
		// a letter for each character of a field, a space for each one of a literal
		private final String textPattern;
		private final Random random;
		private final ComponentValue<TemporalField<T>, T> componentValue;
		private final TemporalField<T> field;
		private final Deque<String> trace = new ArrayDeque<>();

		private int notifications = 0;
		// the value last set, and the text it was shown as
		private Temporal edited;
		private String editedText;

		private Sequence(Class<T> type, String pattern, Random random) {
			this.type = type;
			this.pattern = pattern;
			this.random = random;
			StringBuilder builder = new StringBuilder();
			boolean quoted = false;
			for (char character : pattern.toCharArray()) {
				if (character == '\'') {
					quoted = !quoted;
				}
				else {
					builder.append(!quoted && Character.isLetter(character) ? character : ' ');
				}
			}
			this.textPattern = builder.toString();
			this.componentValue = TemporalField.builder()
							.type(type)
							.dateTimePattern(pattern)
							.adjustable(true)
							.buildValue();
			this.field = componentValue.component();
			this.componentValue.addListener(() -> notifications++);
		}

		private void run(int steps) {
			for (int step = 0; step < steps; step++) {
				String text = field.getText();
				T before = field.get();
				int caret = field.getCaretPosition();
				notifications = 0;
				String operation;
				Temporal set = null;
				boolean wasSet = false;
				Temporal adjusted = null;
				int choice = random.nextInt(100);
				if (choice < 45) {
					char digit = (char) ('0' + random.nextInt(10));
					operation = "type " + digit;
					type(digit);
				}
				else if (choice < 48) {
					char character = new char[] {'-', '.', ':', ' ', 'x', '/'}[random.nextInt(6)];
					operation = "type " + character;
					type(character);
				}
				else if (choice < 56) {
					operation = "backspace";
					action(DefaultEditorKit.deletePrevCharAction);
				}
				else if (choice < 60) {
					operation = "delete";
					action(DefaultEditorKit.deleteNextCharAction);
				}
				else if (choice < 72) {
					int position = random.nextInt(text.length() + 1);
					operation = "caret to " + position;
					field.setCaretPosition(position);
				}
				else if (choice < 76) {
					int from = random.nextInt(text.length() + 1);
					int to = random.nextBoolean() ? text.length() : random.nextInt(text.length() + 1);
					operation = "select " + Math.min(from, to) + " to " + Math.max(from, to);
					field.select(Math.min(from, to), Math.max(from, to));
				}
				else if (choice < 86) {
					set = random.nextInt(8) == 0 ? null : value();
					wasSet = true;
					operation = "set " + set;
					edited(set);
					if (random.nextBoolean()) {
						field.set((T) set);
					}
					else {
						componentValue.set((T) set);
					}
				}
				else if (choice < 90) {
					// what the field would show, as text, and a text cut short
					String shown = shown(value());
					String pasted = random.nextInt(3) == 0 ? shown.substring(0, random.nextInt(shown.length() + 1)) : shown;
					int hour = textPattern.indexOf('H');
					if (hour >= 0 && random.nextInt(5) == 0) {
						// 24:00, the end of a day
						Temporal midnight = type.equals(LocalTime.class) ? LocalTime.MIDNIGHT : ((LocalDateTime) value()).toLocalDate().atStartOfDay();
						shown = shown(midnight);
						pasted = shown.substring(0, hour) + "24" + shown.substring(hour + 2);
					}
					operation = "set the text '" + pasted + "'";
					field.setText(pasted);
				}
				else {
					boolean up = random.nextBoolean();
					operation = up ? "increment" : "decrement";
					adjusted = before == null ? null : adjusted(before, caret, up ? 1 : -1);
					if (adjusted != null && !adjusted.equals(before)) {
						// set by the field
						edited(adjusted);
					}
					perform(KeyStroke.getKeyStroke(up ? KeyEvent.VK_UP : KeyEvent.VK_DOWN, 0));
				}
				trace.addLast(operation + " -> '" + field.getText() + "' caret " + field.getCaretPosition());
				if (trace.size() > 6) {
					trace.removeFirst();
				}
				check(before, wasSet, set, adjusted);
			}
		}

		private void check(T before, boolean wasSet, Temporal set, Temporal adjusted) {
			String text = field.getText();
			T value = field.get();
			// the field with itself
			if (!Objects.equals(value, field.observable().get())) {
				fail("OBSERVABLE the value " + value + ", observable() holds " + field.observable().get());
			}
			if (!Objects.equals(value, componentValue.get())) {
				fail("COMPONENT VALUE the value " + value + ", the component value " + componentValue.get());
			}
			int expectedNotifications = Objects.equals(before, value) ? 0 : 1;
			if (notifications != expectedNotifications) {
				fail("NOTIFICATIONS " + notifications + " where " + expectedNotifications + " expected");
			}
			// the text and the value
			// the value last set while the text is as it was set, with what the text does not show
			Temporal shown = edited != null && text.equals(editedText) ? edited : read(text);
			if (!Objects.equals(shown, value)) {
				fail("TEXT AND VALUE the text '" + text + "' shows " + shown + ", the value " + value);
			}
			// a value set and the value read back
			if (wasSet && !Objects.equals(set, value)) {
				fail("SET " + set + ", the value " + value);
			}
			// a value adjusted
			if (adjusted != null && !Objects.equals(adjusted, value)) {
				fail("ADJUSTED to " + value + " where " + adjusted + " expected");
			}
		}

		private void edited(Temporal temporal) {
			edited = temporal;
			editedText = temporal == null ? null : shown(temporal);
		}

		/**
		 * The rules: the value a text shows, read position by position, null unless complete and an existing date and time.
		 */
		private Temporal read(String text) {
			if (text.length() != textPattern.length()) {
				return null;
			}
			Map<Character, Integer> fields = new LinkedHashMap<>();
			Map<Character, Integer> widths = new LinkedHashMap<>();
			for (int i = 0; i < text.length(); i++) {
				char letter = textPattern.charAt(i);
				if (letter != ' ') {
					int digit = text.charAt(i) >= '0' && text.charAt(i) <= '9' ? text.charAt(i) - '0' : -1;
					if (digit < 0) {
						return null;
					}
					fields.merge(letter, digit, (current, next) -> current * 10 + next);
					widths.merge(letter, 1, Integer::sum);
				}
			}
			LocalDate date = null;
			if (fields.containsKey('y')) {
				int year = fields.get('y');
				if (widths.get('y') == 2) {
					// of the century of the value being edited, if these are its digits, otherwise of 2000 to 2099
					int editedYear = edited instanceof LocalDate ? ((LocalDate) edited).getYear() : edited instanceof LocalDateTime ? ((LocalDateTime) edited).getYear() : 2000;
					if (Math.floorMod(editedYear, 100) == year && editedYear / 100 != 20) {
						year = editedYear;
					}
					else {
						year = 2000 + year;
					}
				}
				int month = fields.get('M');
				int day = fields.get('d');
				if (year < 1 || month < 1 || month > 12 || day < 1 || day > 31) {
					return null;
				}
				if (day > YearMonth.of(year, month).lengthOfMonth()) {
					// a day the month does not have
					return null;
				}
				date = LocalDate.of(year, month, day);
			}
			LocalTime time = null;
			if (fields.containsKey('H')) {
				int hour = fields.get('H');
				int minute = fields.get('m');
				int second = fields.getOrDefault('s', 0);
				int millis = fields.getOrDefault('S', 0);
				if (hour == 24 && minute == 0 && second == 0 && millis == 0) {
					// the end of the day, not a time
					return null;
				}
				if (hour > 23 || minute > 59 || second > 59) {
					return null;
				}
				time = LocalTime.of(hour, minute, second, millis * 1_000_000);
			}
			if (type.equals(LocalDate.class)) {
				return date;
			}
			if (type.equals(LocalTime.class)) {
				return time;
			}

			return LocalDateTime.of(date, time);
		}

		private Temporal adjusted(T before, int caret, int amount) {
			if (caret > textPattern.length()) {
				return null;
			}
			char letter = caret == textPattern.length() ? textPattern.charAt(textPattern.length() - 1) : textPattern.charAt(caret);
			ChronoUnit unit;
			switch (letter) {
				case 'd':
					unit = ChronoUnit.DAYS;
					break;
				case 'M':
					unit = ChronoUnit.MONTHS;
					break;
				case 'y':
					unit = ChronoUnit.YEARS;
					break;
				case 'H':
					unit = ChronoUnit.HOURS;
					break;
				case 'm':
					unit = ChronoUnit.MINUTES;
					break;
				case 's':
					unit = ChronoUnit.SECONDS;
					break;
				default:
					return before;
			}
			Temporal adjusted = before.plus(amount, unit);
			int year = adjusted instanceof LocalDate ? ((LocalDate) adjusted).getYear() : adjusted instanceof LocalDateTime ? ((LocalDateTime) adjusted).getYear() : 2000;

			return year < 1 || year > 9999 ? null : adjusted;
		}

		private Temporal value() {
			int year;
			switch (random.nextInt(6)) {
				case 0:
					year = 1 + random.nextInt(9999);
					break;
				case 1:
					year = 1900 + random.nextInt(100);
					break;
				default:
					year = 2000 + random.nextInt(100);
					break;
			}
			LocalDate date = LocalDate.of(year, 1 + random.nextInt(12), 1).plusDays(random.nextInt(31));
			if (random.nextInt(8) == 0) {
				date = date.withDayOfMonth(date.lengthOfMonth());
			}
			if (date.getYear() < 1 || date.getYear() > 9999) {
				date = LocalDate.of(2026, 1, 1);
			}
			LocalTime time;
			switch (random.nextInt(4)) {
				case 0:
					time = LocalTime.of(random.nextInt(24), random.nextInt(60));
					break;
				case 1:
					time = LocalTime.of(random.nextInt(24), random.nextInt(60), random.nextInt(60));
					break;
				case 2:
					time = LocalTime.of(random.nextInt(24), random.nextInt(60), random.nextInt(60), random.nextInt(1000) * 1_000_000);
					break;
				default:
					time = LocalTime.of(random.nextInt(24), random.nextInt(60), random.nextInt(60), random.nextInt(1_000_000_000));
					break;
			}
			if (type.equals(LocalDate.class)) {
				return date;
			}
			if (type.equals(LocalTime.class)) {
				return time;
			}

			return LocalDateTime.of(date, time);
		}

		private String shown(Temporal value) {
			return DateTimeFormatter.ofPattern(pattern).format(value);
		}

		private void type(char character) {
			field.getKeymap().getDefaultAction().actionPerformed(new ActionEvent(field, ActionEvent.ACTION_PERFORMED, String.valueOf(character)));
		}

		private void action(String name) {
			field.getActionMap().get(name).actionPerformed(new ActionEvent(field, ActionEvent.ACTION_PERFORMED, ""));
		}

		private void perform(KeyStroke keyStroke) {
			Object key = field.getInputMap().get(keyStroke);
			if (key != null && field.getActionMap().get(key).isEnabled()) {
				field.getActionMap().get(key).actionPerformed(new ActionEvent(field, ActionEvent.ACTION_PERFORMED, null));
			}
		}
	}
}
