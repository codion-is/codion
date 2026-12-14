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

import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.plaf.metal.MetalLookAndFeel;
import javax.swing.text.DefaultEditorKit;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * The number field under a reference model: random sequences of typing, deleting, moving the caret, selecting,
 * pasting and setting, on fields of every number type, with and without grouping, fraction digits and a range,
 * in a number of locales, some writing the minus sign with direction marks and digits of their own. After every
 * step the text, the value, the caret and the notifications of the field are compared with what a naive model
 * makes of the same step, the model holding the rules: the text of a field is what was typed, grouped by the
 * format, its value is the number the text shows, and the caret stays by the digits it was by. A key is the action
 * its key binding calls, a paste is {@code replaceSelection()}.
 * <p>Run {@link #main(String[])} for a longer run: {@code [sequences] [steps] [seed]}.
 */
public final class NumberFieldReferenceTest {

	private static final int SEQUENCES = 1_000;
	private static final int STEPS = 60;
	private static final long SEED = 1;

	private static final String[] LOCALES = {"en-US", "is-IS", "fr-FR", "de-CH", "nb-NO", "sl-SI", "cs-CZ", "he-IL", "ar-MA", "ar-EG", "fa-IR", "ps-AF", "ckb-IQ"};

	@Test
	void reference() {
		String failure = run(SEQUENCES, STEPS, SEED);
		if (failure != null) {
			fail(failure);
		}
	}

	public static void main(String[] args) {
		int sequences = args.length > 0 ? Integer.parseInt(args[0]) : 2_000;
		int steps = args.length > 1 ? Integer.parseInt(args[1]) : STEPS;
		long seed = args.length > 2 ? Long.parseLong(args[2]) : SEED;
		String failure = run(sequences, steps, seed);
		System.out.println(failure == null ? sequences + " sequences of " + steps + " steps" : failure);
	}

	// the error feedback given, counted by the look and feel
	private static final AtomicInteger FEEDBACK = new AtomicInteger();

	private static String run(int sequences, int steps, long seed) {
		// the fields take their symbols from the default locale
		Locale defaultLocale = Locale.getDefault();
		LookAndFeel lookAndFeel = UIManager.getLookAndFeel();
		try {
			UIManager.setLookAndFeel(new MetalLookAndFeel() {
				@Override
				public void provideErrorFeedback(Component component) {
					FEEDBACK.incrementAndGet();
				}
			});
			for (int sequence = 0; sequence < sequences; sequence++) {
				// consecutive seeds give nearly the same first draws
				Random random = new Random((seed * 1_000_003 + sequence) * 0x9E3779B97F4A7C15L);
				Config config = config(random);
				Locale.setDefault(Locale.forLanguageTag(config.locale));
				Sequence generated = new Sequence(config, random);
				try {
					generated.run(steps);
				}
				catch (RuntimeException | AssertionError e) {
					return "seed " + seed + ", sequence " + sequence + " [" + config + "]: " + message(e)
									+ "\nthe last steps:\n  " + String.join("\n  ", generated.trace);
				}
			}

			return null;
		}
		catch (UnsupportedLookAndFeelException e) {
			throw new RuntimeException(e);
		}
		finally {
			Locale.setDefault(defaultLocale);
			try {
				UIManager.setLookAndFeel(lookAndFeel);
			}
			catch (UnsupportedLookAndFeelException e) {
				throw new RuntimeException(e);
			}
		}
	}

	private static String message(Throwable exception) {
		return exception instanceof AssertionError ? exception.getMessage() : exception.toString();
	}

	enum Kind {
		SHORT(Short.class, false, BigDecimal.valueOf(Short.MIN_VALUE), BigDecimal.valueOf(Short.MAX_VALUE)),
		INTEGER(Integer.class, false, BigDecimal.valueOf(Integer.MIN_VALUE), BigDecimal.valueOf(Integer.MAX_VALUE)),
		LONG(Long.class, false, BigDecimal.valueOf(Long.MIN_VALUE), BigDecimal.valueOf(Long.MAX_VALUE)),
		BIG_INTEGER(BigInteger.class, false, null, null),
		DOUBLE(Double.class, true, null, null),
		BIG_DECIMAL(BigDecimal.class, true, null, null);

		final Class<? extends Number> type;
		final boolean decimal;
		final BigDecimal typeMinimum;
		final BigDecimal typeMaximum;

		Kind(Class<? extends Number> type, boolean decimal, BigDecimal typeMinimum, BigDecimal typeMaximum) {
			this.type = type;
			this.decimal = decimal;
			this.typeMinimum = typeMinimum;
			this.typeMaximum = typeMaximum;
		}
	}

	static final class Config {

		final String locale;
		final Kind kind;
		final boolean grouping;
		final int fractionDigits;
		final BigDecimal minimum;
		final BigDecimal maximum;
		final boolean convert;
		final char decimal;
		final char groupingSeparator;
		final char minus;
		// the minus sign, with direction marks in some locales
		final String negativePrefix;
		final char zero;

		Config(String locale, Kind kind, boolean grouping, int fractionDigits, BigDecimal minimum, BigDecimal maximum, boolean convert) {
			this.locale = locale;
			this.kind = kind;
			this.grouping = grouping;
			this.fractionDigits = fractionDigits;
			this.minimum = minimum;
			this.maximum = maximum;
			this.convert = convert;
			DecimalFormat format = (DecimalFormat) NumberFormat.getNumberInstance(Locale.forLanguageTag(locale));
			DecimalFormatSymbols symbols = format.getDecimalFormatSymbols();
			this.decimal = symbols.getDecimalSeparator();
			this.groupingSeparator = symbols.getGroupingSeparator();
			this.minus = symbols.getMinusSign();
			this.negativePrefix = format.getNegativePrefix();
			this.zero = symbols.getZeroDigit();
		}

		int maximumFractionDigits() {
			if (!kind.decimal) {
				return 0;
			}

			return fractionDigits < 0 ? 340 : fractionDigits;
		}

		BigDecimal minimum() {
			return minimum == null ? kind.typeMinimum : minimum;
		}

		BigDecimal maximum() {
			return maximum == null ? kind.typeMaximum : maximum;
		}

		@Override
		public String toString() {
			return locale + " " + kind + (grouping ? " grouping" : "") + (kind.decimal ? " fractionDigits " + fractionDigits : "")
							+ (minimum == null && maximum == null ? "" : " range " + minimum + ".." + maximum) + (convert ? "" : " no conversion");
		}
	}

	// what the model expects of a step
	static final class Expected {

		boolean rejected;
		boolean exception;
		String text;
		BigDecimal value;
		// the number of characters other than grouping separators before the caret, -1 if not checked
		int caret = -1;
		// the caret exactly, -1 if not checked
		int textCaret = -1;
		// true if the text component itself gives error feedback, for a backspace or a delete with nothing to remove
		boolean nothingToRemove;

		static Expected rejected() {
			Expected expected = new Expected();
			expected.rejected = true;

			return expected;
		}

		static Expected exception() {
			Expected expected = new Expected();
			expected.rejected = true;
			expected.exception = true;

			return expected;
		}
	}

	private static Config config(Random random) {
		Kind kind = Kind.values()[random.nextInt(Kind.values().length)];
		int fractionDigits = new int[] {-1, -1, 0, 2, 3}[random.nextInt(5)];
		BigDecimal minimum = null;
		BigDecimal maximum = null;
		switch (random.nextInt(12)) {
			case 0:
				minimum = BigDecimal.ZERO;
				maximum = BigDecimal.valueOf(100);
				break;
			case 1:
				minimum = BigDecimal.valueOf(-50);
				maximum = BigDecimal.valueOf(50);
				break;
			case 2:
				minimum = BigDecimal.TEN;
				maximum = BigDecimal.valueOf(1000);
				break;
			case 3:
				minimum = BigDecimal.valueOf(-1000);
				maximum = BigDecimal.valueOf(-10);
				break;
			case 4:
				minimum = BigDecimal.ZERO;
				break;
			case 5:
				maximum = BigDecimal.ZERO;
				break;
			default:
				break;
		}

		return new Config(LOCALES[random.nextInt(LOCALES.length)], kind, random.nextInt(3) > 0, fractionDigits, minimum, maximum, random.nextInt(4) > 0);
	}

	private static final class Sequence {

		private final Config config;
		private final Random random;
		private final ComponentValue<? extends NumberField<?>, ? extends Number> componentValue;
		private final NumberField<Number> field;
		private final Deque<String> trace = new ArrayDeque<>();

		private int notifications = 0;

		private Sequence(Config config, Random random) {
			this.config = config;
			this.random = random;
			this.componentValue = create(config, config.kind.type);
			this.field = (NumberField<Number>) componentValue.component();
			this.componentValue.addListener(() -> notifications++);
		}

		private static <T extends Number> ComponentValue<NumberField<T>, T> create(Config config, Class<T> type) {
			NumberField.Builder<T> builder = NumberField.builder()
							.type(type)
							.grouping(config.grouping)
							.lenientDecimalSeparator(config.convert);
			if (config.kind.decimal && config.fractionDigits >= 0) {
				builder.fractionDigits(config.fractionDigits);
			}
			if (config.minimum != null || config.maximum != null) {
				builder.range(config.minimum, config.maximum);
			}

			return builder.buildValue();
		}

		private void run(int steps) {
			for (int step = 0; step < steps; step++) {
				String text = field.getText();
				int selectionStart = field.getSelectionStart();
				int selectionEnd = field.getSelectionEnd();
				int caret = field.getCaretPosition();
				Number value = field.get();
				notifications = 0;
				FEEDBACK.set(0);
				Expected expected;
				String operation;
				Runnable action;
				// a single character inserted, typed or pasted
				boolean single = false;
				int choice = random.nextInt(100);
				if (choice < 45) {
					// of the keyboard or of the locale
					char digit = (char) ((random.nextBoolean() ? '0' : config.zero) + random.nextInt(10));
					operation = "type " + show(String.valueOf(digit));
					expected = edit(text, selectionStart, selectionEnd, transform(String.valueOf(digit)), true, false);
					single = true;
					action = () -> type(field, digit);
				}
				else if (choice < 55) {
					char character = new char[] {config.decimal, config.groupingSeparator, '.', ',', '-', '-', config.minus, ' ', 'e', 'E'}[random.nextInt(10)];
					operation = "type " + show(String.valueOf(character));
					expected = edit(text, selectionStart, selectionEnd, transform(String.valueOf(character)), true, false);
					single = true;
					action = () -> type(field, character);
				}
				else if (choice < 67) {
					operation = "backspace";
					expected = backspace(text, selectionStart, selectionEnd, caret);
					action = () -> key(field, KeyEvent.VK_BACK_SPACE, DefaultEditorKit.deletePrevCharAction);
				}
				else if (choice < 73) {
					operation = "delete";
					expected = delete(text, selectionStart, selectionEnd, caret);
					action = () -> key(field, KeyEvent.VK_DELETE, DefaultEditorKit.deleteNextCharAction);
				}
				else if (choice < 83) {
					int position = random.nextInt(text.length() + 1);
					operation = "caret to " + position;
					expected = unchanged(text, value);
					expected.textCaret = outsideSign(text, position);
					action = () -> field.setCaretPosition(position);
				}
				else if (choice < 88) {
					int from = random.nextInt(text.length() + 1);
					int to = random.nextBoolean() ? text.length() : random.nextInt(text.length() + 1);
					operation = "select " + Math.min(from, to) + " to " + Math.max(from, to);
					expected = unchanged(text, value);
					action = () -> field.select(Math.min(from, to), Math.max(from, to));
				}
				else if (choice < 94) {
					String pasted = pasted();
					operation = "paste " + show(pasted);
					expected = edit(text, selectionStart, selectionEnd, transform(pasted), pasted.length() <= 1, true);
					single = pasted.length() == 1;
					action = () -> field.replaceSelection(pasted);
				}
				else {
					Number number = random.nextInt(8) == 0 ? null : toType(number());
					operation = "set " + number;
					expected = set(number == null ? null : new BigDecimal(number.toString()).stripTrailingZeros(),
									number instanceof Double ? new BigDecimal((Double) number) : null);
					action = () -> field.set(number);
				}
				boolean threw = false;
				try {
					action.run();
				}
				catch (IllegalArgumentException e) {
					threw = true;
				}
				trace.addLast(operation + " -> '" + show(field.getText()) + "' caret " + field.getCaretPosition());
				if (trace.size() > 8) {
					trace.removeFirst();
				}
				check(expected, text, caret, value, threw);
				// error feedback: an edit refused without an exception, a character inserted which leaves the text as it was,
				// and the text component's own for a backspace or a delete with nothing to remove
				boolean withoutEffect = single && selectionStart == selectionEnd && !expected.rejected && text.equals(expected.text);
				int expectedFeedback = expected.nothingToRemove || (expected.rejected && !expected.exception) || withoutEffect ? 1 : 0;
				if (FEEDBACK.get() != expectedFeedback) {
					fail("FEEDBACK " + FEEDBACK.get() + " where " + expectedFeedback + " expected");
				}
			}
		}

		private Expected edit(String text, int selectionStart, int selectionEnd, String inserted, boolean single, boolean paste) {
			if (inserted.isEmpty() && selectionStart == selectionEnd) {
				// nothing pasted over nothing, no edit
				Expected unchanged = unchanged(text, field.get());
				unchanged.textCaret = selectionStart;

				return unchanged;
			}
			if (config.grouping && inserted.length() > 1 && misplacedGrouping(inserted)) {
				// 1.5 pasted where the grouping separator is a period is not 15
				return Expected.exception();
			}
			if (config.grouping) {
				// the format adds them
				inserted = inserted.replace(String.valueOf(config.groupingSeparator), "");
			}

			return replaced(text, selectionStart, selectionEnd, inserted, single);
		}

		private Expected replaced(String text, int start, int end, String inserted, boolean single) {
			String prefix = config.negativePrefix;
			if (prefix.length() > 1 && end > start && start < prefix.length() && text.startsWith(prefix)) {
				// a part of the minus sign and its marks removed, all of it is
				return evaluate(inserted + text.substring(Math.max(end, prefix.length())), inserted.length(), single);
			}

			return evaluate(text.substring(0, start) + inserted + text.substring(end), start + inserted.length(), single);
		}

		private Expected backspace(String text, int selectionStart, int selectionEnd, int caret) {
			Expected expected;
			if (selectionStart != selectionEnd) {
				expected = replaced(text, selectionStart, selectionEnd, "", true);
			}
			else if (caret == 0) {
				expected = unchanged(text, field.get());
				expected.textCaret = 0;
				expected.nothingToRemove = true;
			}
			else if (config.grouping && text.charAt(caret - 1) == config.groupingSeparator) {
				// the caret moves past the separator
				expected = unchanged(text, field.get());
				expected.textCaret = caret - 1;
			}
			else {
				expected = replaced(text, caret - 1, caret, "", true);
			}

			return expected;
		}

		private Expected delete(String text, int selectionStart, int selectionEnd, int caret) {
			Expected expected;
			if (selectionStart != selectionEnd) {
				expected = replaced(text, selectionStart, selectionEnd, "", true);
			}
			else if (caret == text.length()) {
				expected = unchanged(text, field.get());
				expected.textCaret = caret;
				expected.nothingToRemove = true;
			}
			else if (config.grouping && text.charAt(caret) == config.groupingSeparator) {
				// the caret moves past the separator
				expected = unchanged(text, field.get());
				expected.textCaret = caret + 1;
			}
			else {
				expected = replaced(text, caret, caret + 1, "", true);
			}

			return expected;
		}

		private Expected set(BigDecimal number, BigDecimal exact) {
			Expected expected;
			if (number == null) {
				expected = new Expected();
				expected.text = "";
			}
			else if (config.minimum() != null && number.compareTo(config.minimum()) < 0 || config.maximum() != null && number.compareTo(config.maximum()) > 0) {
				expected = Expected.exception();
			}
			else {
				// rounded to the maximum fraction digits, half even as a format rounds, a Double by its exact value, and no trailing zeros
				int scale = Math.min(Math.max(number.scale(), 0), config.maximumFractionDigits());
				BigDecimal shown = (exact != null && number.scale() > scale ? exact : number).setScale(scale, RoundingMode.HALF_EVEN);
				if (shown.signum() == 0) {
					shown = BigDecimal.ZERO;
				}
				else if (shown.scale() > 0) {
					shown = shown.stripTrailingZeros();
				}
				String plain = ((number.signum() < 0 && shown.signum() == 0 ? "-" : "")
								+ (shown.scale() < 0 ? shown.setScale(0) : shown).toPlainString()).replace('-', config.minus).replace('.', config.decimal);
				expected = evaluate(plain, plain.length(), false);
				expected.caret = -1;
			}

			return expected;
		}

		private Expected unchanged(String text, Number value) {
			Expected expected = new Expected();
			expected.text = text;
			expected.value = value == null ? null : new BigDecimal(value.toString());

			return expected;
		}

		/**
		 * The rules: what a text means, edited to the candidate, the caret at the given index of the candidate.
		 */
		private Expected evaluate(String candidate, int caretInCandidate, boolean single) {
			String prefix = config.negativePrefix;
			if (prefix.length() > 1 && candidate.startsWith(prefix)) {
				// the minus sign and its marks as one, the minus sign alone at the start standing for them
				int afterPrefix = caretInCandidate - prefix.length() + 1;
				caretInCandidate = caretInCandidate >= prefix.length() ? afterPrefix : caretInCandidate > prefix.indexOf(config.minus) ? 1 : 0;
				candidate = config.minus + candidate.substring(prefix.length());
			}
			StringBuilder plain = new StringBuilder();
			int caret = -1;
			boolean decimalSeen = false;
			for (int i = 0; i < candidate.length(); i++) {
				if (i == caretInCandidate) {
					caret = plain.length();
				}
				char character = candidate.charAt(i);
				if (character == config.groupingSeparator) {
					// those of the text are the format's, one typed is left out, those pasted are checked before
					if (!config.grouping) {
						return Expected.rejected();
					}
				}
				else if (character == config.minus) {
					if (i != 0) {
						return Expected.rejected();
					}
					plain.append('-');
				}
				else if (character == config.decimal) {
					if (!config.kind.decimal || decimalSeen) {
						return Expected.rejected();
					}
					decimalSeen = true;
					plain.append('.');
				}
				else if (Character.digit(character, 10) >= 0) {
					plain.append((char) ('0' + Character.digit(character, 10)));
				}
				else {
					// the exponent symbol included
					return Expected.rejected();
				}
			}
			if (caret == -1) {
				caret = plain.length();
			}
			Expected expected = new Expected();
			boolean negative = plain.length() > 0 && plain.charAt(0) == '-';
			int start = negative ? 1 : 0;
			String body = plain.substring(start);
			if (body.isEmpty()) {
				if (negative && !negativeAllowed()) {
					return Expected.rejected();
				}
				expected.text = negative ? config.negativePrefix : "";
				// after the sign
				expected.caret = negative ? 1 : 0;

				return expected;
			}
			int maximumFractionDigits = config.maximumFractionDigits();
			int dot = body.indexOf('.');
			String integerPart = dot < 0 ? body : body.substring(0, dot);
			String fraction = dot < 0 ? "" : body.substring(dot + 1);
			if (integerPart.isEmpty()) {
				if (fraction.isEmpty() && maximumFractionDigits == 0) {
					return Expected.rejected();
				}
				// a zero in front of the decimal separator
				integerPart = "0";
			}
			int leadingZeros = 0;
			while (leadingZeros < integerPart.length() - 1 && integerPart.charAt(leadingZeros) == '0') {
				leadingZeros++;
			}
			if (leadingZeros > 0) {
				integerPart = integerPart.substring(leadingZeros);
			}
			if (fraction.length() > maximumFractionDigits) {
				fraction = fraction.substring(0, maximumFractionDigits);
			}
			boolean separator = dot >= 0 && maximumFractionDigits > 0;
			BigDecimal value = new BigDecimal((negative ? "-" : "") + integerPart + (fraction.isEmpty() ? "" : "." + fraction));
			if (negative && value.signum() == 0 && !config.kind.decimal) {
				// an integer has no negative zero
				negative = false;
			}
			if (config.kind.typeMinimum != null && (value.compareTo(config.kind.typeMinimum) < 0 || value.compareTo(config.kind.typeMaximum) > 0)) {
				return single ? Expected.rejected() : Expected.exception();
			}
			BigDecimal minimum = config.minimum();
			BigDecimal maximum = config.maximum();
			if (single) {
				// the range widened to include zero
				if (minimum != null && minimum.signum() > 0) {
					minimum = BigDecimal.ZERO;
				}
				if (maximum != null && maximum.signum() < 0) {
					maximum = BigDecimal.ZERO;
				}
			}
			if (minimum != null && value.compareTo(minimum) < 0 || maximum != null && value.compareTo(maximum) > 0) {
				return single ? Expected.rejected() : Expected.exception();
			}
			expected.text = (negative ? config.negativePrefix : "") + digits(grouped(integerPart)) + (separator ? config.decimal + digits(fraction) : "");
			expected.value = value;
			expected.caret = caret(plain.toString(), caret, (negative ? "-" : "") + integerPart + (separator ? "." + fraction : ""));

			return expected;
		}

		/**
		 * The caret, both texts without grouping separators: within the fraction after as many characters of it,
		 * otherwise before as many digits of the integer part, which may have gained or lost a zero in front, or its sign.
		 */
		private static int caret(String edited, int position, String formatted) {
			int editedEnd = edited.indexOf('.') < 0 ? edited.length() : edited.indexOf('.');
			int formattedEnd = formatted.indexOf('.') < 0 ? formatted.length() : formatted.indexOf('.');
			if (position > editedEnd) {
				return Math.min(formattedEnd + position - editedEnd, formatted.length());
			}
			int digits = 0;
			for (int i = position; i < editedEnd; i++) {
				if (edited.charAt(i) != '-') {
					digits++;
				}
			}

			return formattedEnd - Math.min(digits, formattedEnd - (formatted.startsWith("-") ? 1 : 0));
		}

		private void check(Expected expected, String textBefore, int caretBefore, Number valueBefore, boolean threw) {
			String text = field.getText();
			Number value = field.get();
			// the field with itself
			if (!Objects.equals(value, field.observable().get())) {
				fail("OBSERVABLE the value " + value + ", observable() holds " + field.observable().get());
			}
			if (!Objects.equals(value, componentValue.get())) {
				fail("COMPONENT VALUE the value " + value + ", the component value " + componentValue.get());
			}
			int expectedNotifications = Objects.equals(valueBefore, value) ? 0 : 1;
			if (notifications != expectedNotifications) {
				fail("NOTIFICATIONS " + notifications + " where " + expectedNotifications + " expected");
			}
			// the text and the value: what the text shows, read without the format
			BigDecimal shown = shown(text);
			if (shown == null ? value != null : value == null || !numericallyEqual(shown, value)) {
				fail("TEXT AND VALUE the text '" + show(text) + "', the value " + value);
			}
			// the field with the model
			if (threw != expected.exception) {
				fail(threw ? "THREW, not expected to" : "DID NOT THROW");
			}
			String expectedText = expected.rejected ? textBefore : expected.text;
			if (!text.equals(expectedText)) {
				fail("TEXT '" + show(text) + "' where '" + show(expectedText) + "' expected" + (expected.rejected ? ", the edit to be refused" : ""));
			}
			if (!expected.rejected && expected.value != null && (value == null || !numericallyEqual(expected.value, value))) {
				fail("VALUE " + value + " where " + expected.value.toPlainString() + " expected");
			}
			int caret = field.getCaretPosition();
			if (expected.rejected) {
				// the caret moves past a grouping separator when backspace or delete is released, a refused one included
				if (caret != caretBefore && !(config.grouping && Math.abs(caret - caretBefore) == 1
								&& text.charAt(Math.min(caret, caretBefore)) == config.groupingSeparator)) {
					fail("CARET of a refused edit " + caret + " where " + caretBefore + " expected");
				}
			}
			else if (expected.textCaret != -1) {
				if (caret != expected.textCaret) {
					fail("CARET " + caret + " where " + expected.textCaret + " expected");
				}
			}
			else if (expected.caret != -1 && plainCaret(text, caret) != expected.caret) {
				fail("CARET after " + plainCaret(text, caret) + " characters where after " + expected.caret + " expected");
			}
		}

		private boolean negativeAllowed() {
			return config.minimum() == null || config.minimum().signum() < 0;
		}

		// what the field does with a string before parsing it
		private String transform(String string) {
			String transformed = string;
			if (config.convert && string.length() == 1) {
				// a period, a comma or the grouping separator typed is the decimal separator
				transformed = transformed.replace(config.groupingSeparator, config.decimal).replace('.', config.decimal).replace(',', config.decimal);
			}

			return transformed.replace('-', config.minus);
		}

		// a grouping separator stands between a digit and three digits, before the decimal separator
		private boolean misplacedGrouping(String string) {
			int decimal = string.indexOf(config.decimal);
			for (int i = 0; i < string.length(); i++) {
				if (string.charAt(i) == config.groupingSeparator) {
					int digits = 0;
					while (i + 1 + digits < string.length() && Character.digit(string.charAt(i + 1 + digits), 10) >= 0) {
						digits++;
					}
					if (digits != 3 || i == 0 || Character.digit(string.charAt(i - 1), 10) < 0 || decimal >= 0 && i > decimal) {
						return true;
					}
				}
			}

			return false;
		}

		private String pasted() {
			switch (random.nextInt(10)) {
				case 0:
					return "1.5";
				case 1:
					return "1,5";
				case 2:
					return "-5";
				case 3:
					return new String[] {"12 345", " 12", "1e5", "abc", "", "12-", "0x1F", "\u0663"}[random.nextInt(8)];
				case 4:
					return String.valueOf(random.nextInt(10));
				default:
					// a number as the locale writes it, with or without grouping
					BigDecimal number = number();
					String integerPart = number.abs().toBigInteger().toString();
					String fraction = number.abs().remainder(BigDecimal.ONE).signum() == 0 ? "" : number.abs().toPlainString().substring(integerPart.length() + 1);

					String unsigned = (random.nextBoolean() ? grouped(integerPart) : integerPart) + (fraction.isEmpty() ? "" : config.decimal + fraction);
					if (random.nextBoolean()) {
						// with its own minus sign and digits
						return (number.signum() < 0 ? config.negativePrefix : "") + digits(unsigned);
					}

					return (number.signum() < 0 ? "-" : "") + unsigned;
			}
		}

		private BigDecimal number() {
			long unscaled;
			switch (random.nextInt(4)) {
				case 0:
					unscaled = random.nextInt(200) - 100;
					break;
				case 1:
					unscaled = random.nextInt(2_000_000) - 1_000_000;
					break;
				case 2:
					unscaled = random.nextInt(60_000) - 30_000;
					break;
				default:
					unscaled = random.nextLong() % 1_000_000_000_000L;
					break;
			}
			int scale = config.kind.decimal ? random.nextInt(5) : 0;

			return BigDecimal.valueOf(unscaled, scale);
		}

		private Number toType(BigDecimal number) {
			switch (config.kind) {
				case SHORT:
					return number.shortValue();
				case INTEGER:
					return number.intValue();
				case LONG:
					return number.longValue();
				case BIG_INTEGER:
					return number.toBigInteger();
				case DOUBLE:
					return number.doubleValue();
				default:
					return number;
			}
		}

		// the number a text shows, read character by character, null if none
		private BigDecimal shown(String text) {
			if (config.negativePrefix.length() > 1 && text.startsWith(config.negativePrefix)) {
				text = config.minus + text.substring(config.negativePrefix.length());
			}
			StringBuilder plain = new StringBuilder();
			for (char character : text.toCharArray()) {
				if (character == config.minus) {
					plain.append('-');
				}
				else if (character == config.decimal) {
					plain.append('.');
				}
				else if (Character.digit(character, 10) >= 0) {
					plain.append((char) ('0' + Character.digit(character, 10)));
				}
				else if (character != config.groupingSeparator) {
					return null;
				}
			}
			String string = plain.toString();
			if (string.isEmpty() || string.equals("-")) {
				return null;
			}
			if (string.endsWith(".")) {
				string = string.substring(0, string.length() - 1);
			}

			return new BigDecimal(string);
		}

		private boolean numericallyEqual(BigDecimal expected, Number value) {
			if (value instanceof Double) {
				return expected.doubleValue() == (Double) value;
			}

			return expected.compareTo(new BigDecimal(value.toString())) == 0;
		}

		private String grouped(String integerPart) {
			if (!config.grouping) {
				return integerPart;
			}
			StringBuilder builder = new StringBuilder();
			for (int i = 0; i < integerPart.length(); i++) {
				if (i > 0 && (integerPart.length() - i) % 3 == 0) {
					builder.append(config.groupingSeparator);
				}
				builder.append(integerPart.charAt(i));
			}

			return builder.toString();
		}

		// no caret among a minus sign and its marks, which have no width: after them if after the minus sign, otherwise before
		private int outsideSign(String text, int position) {
			String prefix = config.negativePrefix;
			if (prefix.length() > 1 && text.startsWith(prefix) && position > 0 && position < prefix.length()) {
				return position > prefix.indexOf(config.minus) ? prefix.length() : 0;
			}

			return position;
		}

		// the digits as the locale writes them
		private String digits(String string) {
			if (config.zero == '0') {
				return string;
			}
			StringBuilder builder = new StringBuilder();
			for (char character : string.toCharArray()) {
				builder.append(character >= '0' && character <= '9' ? (char) (config.zero + character - '0') : character);
			}

			return builder.toString();
		}

		// the number of characters other than grouping separators before the caret, the minus sign and its marks as one,
		// negative for a caret among them
		private int plainCaret(String text, int caret) {
			String prefix = config.negativePrefix;
			if (prefix.length() > 1 && text.startsWith(prefix) && caret > 0) {
				return caret < prefix.length() ? -caret : plainLength(text.substring(prefix.length(), caret)) + 1;
			}

			return plainLength(text.substring(0, caret));
		}

		private int plainLength(String text) {
			int length = 0;
			for (char character : text.toCharArray()) {
				if (character != config.groupingSeparator) {
					length++;
				}
			}

			return length;
		}

		private void type(NumberField<?> numberField, char character) {
			numberField.getKeymap().getDefaultAction().actionPerformed(new ActionEvent(numberField, ActionEvent.ACTION_PERFORMED, String.valueOf(character)));
		}

		private void key(NumberField<?> numberField, int keyCode, String action) {
			try {
				numberField.getActionMap().get(action).actionPerformed(new ActionEvent(numberField, ActionEvent.ACTION_PERFORMED, ""));
			}
			finally {
				KeyEvent released = new KeyEvent(numberField, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), 0, keyCode, KeyEvent.CHAR_UNDEFINED);
				for (KeyListener listener : numberField.getKeyListeners()) {
					listener.keyReleased(released);
				}
			}
		}
	}

	private static String show(String text) {
		StringBuilder builder = new StringBuilder();
		for (char c : text.toCharArray()) {
			if (c >= 32 && c < 127) {
				builder.append(c);
			}
			else {
				builder.append(String.format("\\u%04X", (int) c));
			}
		}

		return builder.toString();
	}
}
