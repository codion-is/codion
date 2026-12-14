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
 * Copyright (c) 2020 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.common.ui.component.text;

import is.codion.common.reactive.value.Value;

import org.junit.jupiter.api.Test;

import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import javax.swing.plaf.metal.MetalLookAndFeel;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultEditorKit;
import java.awt.Component;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.text.ChoiceFormat;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static java.awt.event.KeyEvent.*;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

public final class NumberFieldTest {

	@Test
	void integerFieldTest() {
		NumberField<Integer> integerField = NumberField.builder()
						.type(Integer.class)
						.grouping(false)
						.build();
		integerField.set(42);
		assertEquals("42", integerField.getText());
		integerField.setText("22");
		assertEquals(Integer.valueOf(22), integerField.get());

		integerField.set(10000000);
		assertEquals("10000000", integerField.getText());
		integerField.set(100000000);
		assertEquals("100000000", integerField.getText());

		NumberField<Integer> zeroToTen = NumberField.builder()
						.type(Integer.class)
						.range(0, 10)
						.build();

		assertThrows(IllegalArgumentException.class, () -> zeroToTen.set(100));
		assertEquals("", zeroToTen.getText());
		zeroToTen.set(9);
		assertEquals("9", zeroToTen.getText());
		assertThrows(IllegalArgumentException.class, () -> zeroToTen.set(-1));
		assertEquals("9", zeroToTen.getText());
		assertThrows(IllegalArgumentException.class, () -> zeroToTen.set(-10));
		assertEquals("9", zeroToTen.getText());

		NumberField<Integer> zeroToMax = NumberField.builder()
						.type(Integer.class)
						.range(0, Integer.MAX_VALUE)
						.decimalSeparator(',')
						.groupingSeparator('.')
						.build();

		DecimalFormat decimalFormat = (DecimalFormat) ((NumberDocument<Integer>) zeroToMax.getDocument()).format();
		decimalFormat.setGroupingSize(3);
		decimalFormat.setGroupingUsed(true);
		zeroToMax.setText("100.000.000");
		assertEquals(100000000, (int) zeroToMax.get());
		// a grouping separator out of place
		assertThrows(IllegalArgumentException.class, () -> zeroToMax.setText("10.00.000"));
		assertEquals("100.000.000", zeroToMax.getText());
		assertEquals(100000000, (int) zeroToMax.get());
		zeroToMax.set(123456789);
		assertEquals("123.456.789", zeroToMax.getText());
		zeroToMax.setText("987654321");
		assertEquals(987654321, (int) zeroToMax.get());

		zeroToMax.set(null);
		zeroToMax.observable().addConsumer(value -> assertEquals(42, value));
		zeroToMax.set(42);
	}

	@Test
	void skipGroupingSeparator() {
		NumberField<Integer> integerField = NumberField.builder()
						.type(Integer.class)
						.decimalSeparator(',')
						.groupingSeparator('.')
						.grouping(true)
						.build();
		KeyListener keyListener = integerField.getKeyListeners()[0];
		integerField.set(123456);
		assertEquals("123.456", integerField.getText());
		integerField.setCaretPosition(3);
		keyListener.keyReleased(new KeyEvent(integerField, KEY_RELEASED, System.currentTimeMillis(), 0,
						VK_DELETE, CHAR_UNDEFINED));
		assertEquals(4, integerField.getCaretPosition());
		keyListener.keyReleased(new KeyEvent(integerField, KEY_RELEASED, System.currentTimeMillis(), 0,
						VK_BACK_SPACE, CHAR_UNDEFINED));
		assertEquals(3, integerField.getCaretPosition());
	}

	@Test
	void longFieldTest() {
		NumberField<Long> longField = NumberField.builder()
						.type(Long.class)
						.grouping(false)
						.build();
		longField.set(42L);
		assertEquals("42", longField.getText());
		longField.setText("22");
		assertEquals(Long.valueOf(22), longField.get());

		longField.set(10000000000000L);
		assertEquals("10000000000000", longField.getText());
		longField.set(1000000000000L);
		assertEquals("1000000000000", longField.getText());

		longField = NumberField.builder()
						.type(Long.class)
						.grouping(true)
						.groupingSeparator(',')
						.build();
		longField.set(1_000_000_000L);
		assertEquals("1,000,000,000", longField.getText());

		NumberField<Long> rangedField = NumberField.builder()
						.type(Long.class)
						.range(0, 10)
						.build();

		rangedField.setText("");
		assertThrows(IllegalArgumentException.class, () -> rangedField.set(100L));
		assertEquals("", rangedField.getText());
		rangedField.set(9L);
		assertEquals("9", rangedField.getText());
		rangedField.setText("");
		assertThrows(IllegalArgumentException.class, () -> rangedField.set(-1L));
		assertEquals("", rangedField.getText());
	}

	@Test
	void bigIntegerFieldTest() {
		NumberField<BigInteger> bigIntegerField = NumberField.builder()
						.type(BigInteger.class)
						.build();
		BigInteger value = new BigInteger("123456789012345678901234567890");
		bigIntegerField.set(value);
		assertEquals("123456789012345678901234567890", bigIntegerField.getText());
		assertEquals(value, bigIntegerField.get());
		bigIntegerField.setText("-98765432109876543210");
		assertEquals(new BigInteger("-98765432109876543210"), bigIntegerField.get());
	}

	@Test
	void set() {
		NumberField<Integer> integerField = NumberField.builder()
						.type(Integer.class)
						.build();
		integerField.set(3);
		List<Integer> values = new ArrayList<>();
		integerField.observable().addConsumer(values::add);
		integerField.set(5);
		assertEquals(singletonList(5), values);
	}

	@Test
	void validator() throws BadLocationException {
		Value<Integer> value = Value.nullable();
		NumberField<Integer> integerField = NumberField.builder()
						.type(Integer.class)
						.validator(number -> {
							if (number != null && number == 13) {
								throw new IllegalArgumentException();
							}
						})
						.link(value)
						.build();
		integerField.getDocument().insertString(0, "1", null);
		assertThrows(IllegalArgumentException.class, () -> integerField.getDocument().insertString(1, "3", null));
		assertEquals("1", integerField.getText());
		assertEquals(1, value.get());
	}

	@Test
	void range() {
		NumberField<Integer> integerField = NumberField.builder()
						.type(Integer.class)
						.range(0, 10)
						.range(20, 30)
						.build();
		assertThrows(IllegalArgumentException.class, () -> integerField.set(10));
		integerField.set(25);
		assertEquals(25, integerField.get());
		assertThrows(IllegalArgumentException.class, () -> NumberField.builder()
						.type(Integer.class)
						.range(30, 20));
	}

	@Test
	void exactRange() {
		// 2^53 + 1 equals 2^53 as a double
		NumberField<Long> longField = NumberField.builder()
						.type(Long.class)
						.maximum(9007199254740992L)
						.build();
		longField.set(9007199254740992L);
		assertThrows(IllegalArgumentException.class, () -> longField.set(9007199254740993L));
		assertThrows(IllegalArgumentException.class, () -> NumberField.builder()
						.type(Long.class)
						.range(9007199254740993L, 9007199254740992L));

		NumberField<BigDecimal> bigDecimalField = NumberField.builder()
						.type(BigDecimal.class)
						.range(0.1, new BigDecimal("1.00000000000000001"))
						.build();
		bigDecimalField.set(new BigDecimal("0.1"));
		bigDecimalField.set(new BigDecimal("1.00000000000000001"));
		assertThrows(IllegalArgumentException.class, () -> bigDecimalField.set(new BigDecimal("1.00000000000000002")));
	}

	@Test
	void infinityAndNaN() throws BadLocationException {
		NumberField<BigDecimal> bigDecimalField = NumberField.builder()
						.type(BigDecimal.class)
						.build();
		DecimalFormatSymbols bigDecimalSymbols = ((DecimalFormat) bigDecimalField.document().format()).getDecimalFormatSymbols();
		bigDecimalField.getDocument().insertString(0, bigDecimalSymbols.getInfinity(), null);
		assertEquals("", bigDecimalField.getText());
		bigDecimalField.getDocument().insertString(0, bigDecimalSymbols.getNaN(), null);
		assertEquals("", bigDecimalField.getText());

		NumberField<Double> doubleField = NumberField.builder()
						.type(Double.class)
						.build();
		DecimalFormatSymbols doubleSymbols = ((DecimalFormat) doubleField.document().format()).getDecimalFormatSymbols();
		doubleField.getDocument().insertString(0, doubleSymbols.getInfinity(), null);
		assertEquals("", doubleField.getText());
		doubleField.getDocument().insertString(0, doubleSymbols.getNaN(), null);
		assertEquals("", doubleField.getText());

		// set, shown as no text, the field being unable to show it
		for (Double notFinite : new Double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
			doubleField.set(5d);
			assertEquals("5", doubleField.getText());
			doubleField.set(notFinite);
			assertEquals("", doubleField.getText());
			assertNull(doubleField.get());
			assertFalse(doubleField.optional().isPresent());
		}
		NumberField<Double> rangeField = NumberField.builder()
						.type(Double.class)
						.range(0, 10)
						.build();
		rangeField.set(5d);
		rangeField.set(Double.NaN);
		assertEquals("", rangeField.getText());
		rangeField.set(5d);
		rangeField.set(Double.POSITIVE_INFINITY);
		assertEquals("", rangeField.getText());
	}

	@Test
	void exponent() throws BadLocationException {
		NumberField<Integer> integerField = NumberField.builder()
						.type(Integer.class)
						.build();
		String exponent = ((DecimalFormat) integerField.document().format()).getDecimalFormatSymbols().getExponentSeparator();
		integerField.set(51);
		integerField.getDocument().insertString(1, exponent, null);
		assertEquals("51", integerField.getText());
		assertEquals(51, integerField.get());

		NumberField<BigDecimal> bigDecimalField = NumberField.builder()
						.type(BigDecimal.class)
						.build();
		bigDecimalField.getDocument().insertString(0, "1" + exponent + "5", null);
		assertEquals("", bigDecimalField.getText());
		bigDecimalField.getDocument().insertString(0, "1" + exponent + "2000", null);
		assertEquals("", bigDecimalField.getText());
		assertNull(bigDecimalField.get());

		NumberField<Double> doubleField = NumberField.builder()
						.type(Double.class)
						.build();
		doubleField.getDocument().insertString(0, "1" + exponent + "-2", null);
		assertEquals("", doubleField.getText());

		NumberField<BigInteger> bigIntegerField = NumberField.builder()
						.type(BigInteger.class)
						.grouping(false)
						.build();
		bigIntegerField.set(BigInteger.valueOf(12345));
		bigIntegerField.getDocument().insertString(1, exponent, null);
		assertEquals("12345", bigIntegerField.getText());
		assertEquals(BigInteger.valueOf(12345), bigIntegerField.get());

		// a scientific format is not supported
		DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
		assertThrows(IllegalArgumentException.class, () -> NumberField.builder()
						.type(Double.class)
						.format(new DecimalFormat("0.###E0", symbols))
						.build());
		// the exponent separator in a suffix is not one
		NumberField<Double> suffixField = NumberField.builder()
						.type(Double.class)
						.format(new DecimalFormat("#,##0.## 'E'", symbols))
						.build();
		suffixField.set(1234.5);
		assertEquals("1,234.5 E", suffixField.getText());
		assertEquals(1234.5, suffixField.get());
		// in its prefix or suffix only, not in the number
		NumberField<Integer> suffixIntegerField = NumberField.builder()
						.type(Integer.class)
						.format(new DecimalFormat("#,##0 'E'", symbols))
						.build();
		suffixIntegerField.set(12);
		assertEquals("12 E", suffixIntegerField.getText());
		suffixIntegerField.getDocument().insertString(1, "E", null);
		assertEquals("12 E", suffixIntegerField.getText());
		assertEquals(12, suffixIntegerField.get());
		NumberField<Integer> prefixField = NumberField.builder()
						.type(Integer.class)
						.format(new DecimalFormat("'SEK'#,##0", symbols))
						.build();
		prefixField.set(12);
		assertEquals("SEK12", prefixField.getText());
		prefixField.getDocument().insertString(4, "E", null);
		assertEquals("SEK12", prefixField.getText());
		assertEquals(12, prefixField.get());
		prefixField.getDocument().insertString(5, "0", null);
		assertEquals("SEK120", prefixField.getText());
		prefixField.set(-12);
		assertEquals("-SEK12", prefixField.getText());
		prefixField.getDocument().insertString(5, "E", null);
		assertEquals("-SEK12", prefixField.getText());
	}

	@Test
	void minusSign() throws BadLocationException {
		NumberField<Integer> integerField = NumberField.builder()
						.type(Integer.class)
						.build();
		integerField.getDocument().insertString(0, "-", null);
		assertEquals(minus("-"), integerField.getText());
		assertNull(integerField.get());
		assertNull(integerField.observable().get());
		integerField.getDocument().insertString(1, "5", null);
		assertEquals(-5, integerField.get());

		NumberField<Integer> nonNegative = NumberField.builder()
						.type(Integer.class)
						.range(0, 100)
						.build();
		nonNegative.getDocument().insertString(0, "-", null);
		assertEquals("", nonNegative.getText());

		NumberField<Integer> swedish = NumberField.builder()
						.type(Integer.class)
						.format(NumberFormat.getIntegerInstance(Locale.forLanguageTag("sv-SE")))
						.build();
		swedish.getDocument().insertString(0, "-", null);
		assertEquals("\u2212", swedish.getText());
		swedish.getDocument().insertString(1, "5", null);
		assertEquals(-5, swedish.get());
		swedish.setText("-12");
		assertEquals(-12, swedish.get());
	}

	@Test
	void errorFeedback() throws Exception {
		LookAndFeel lookAndFeel = UIManager.getLookAndFeel();
		AtomicInteger feedback = new AtomicInteger();
		UIManager.setLookAndFeel(new MetalLookAndFeel() {
			@Override
			public void provideErrorFeedback(Component component) {
				feedback.incrementAndGet();
			}
		});
		try {
			DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
			NumberField<Integer> integerField = NumberField.builder()
							.type(Integer.class)
							.format(new DecimalFormat("#,##0", symbols))
							.range(0, 100)
							.build();
			// a character refused: a letter, a decimal separator in an integer field, a minus sign with a minimum of zero
			type(integerField, 'x');
			assertEquals(1, feedback.get());
			type(integerField, '.');
			assertEquals(2, feedback.get());
			type(integerField, '-');
			assertEquals(3, feedback.get());
			// taken
			type(integerField, '1');
			type(integerField, '2');
			assertEquals("12", integerField.getText());
			assertEquals(3, feedback.get());
			// outside the range
			type(integerField, '3');
			assertEquals("12", integerField.getText());
			assertEquals(4, feedback.get());
			// a character which leaves the text as it was: a zero in front, a grouping separator
			integerField.setCaretPosition(0);
			type(integerField, '0');
			assertEquals("12", integerField.getText());
			assertEquals(5, feedback.get());
			NumberField<Integer> strictField = NumberField.builder()
							.type(Integer.class)
							.format(new DecimalFormat("#,##0", symbols))
							.lenientDecimalSeparator(false)
							.build();
			strictField.set(1234);
			type(strictField, ',');
			assertEquals("1,234", strictField.getText());
			assertEquals(6, feedback.get());
			// not a selection typed over with the same
			integerField.selectAll();
			type(integerField, '1');
			assertEquals("1", integerField.getText());
			integerField.selectAll();
			type(integerField, '1');
			assertEquals("1", integerField.getText());
			assertEquals(6, feedback.get());
			// nor a selection removed, or a value set
			integerField.selectAll();
			backspace(integerField);
			integerField.set(50);
			integerField.set(null);
			assertEquals(6, feedback.get());

			// a decimal separator and a digit in a field without fraction digits, 12.5 typed being 125
			NumberField<Double> doubleField = NumberField.builder()
							.type(Double.class)
							.format(new DecimalFormat("#,##0.##", symbols))
							.fractionDigits(0)
							.build();
			type(doubleField, '1');
			type(doubleField, '2');
			assertEquals(6, feedback.get());
			type(doubleField, '.');
			assertEquals("12", doubleField.getText());
			assertEquals(7, feedback.get());
			// a fraction digit beyond the maximum
			doubleField = NumberField.builder()
							.type(Double.class)
							.format(new DecimalFormat("#,##0.##", symbols))
							.build();
			for (char character : "1.25".toCharArray()) {
				type(doubleField, character);
			}
			assertEquals(7, feedback.get());
			type(doubleField, '7');
			assertEquals("1.25", doubleField.getText());
			assertEquals(8, feedback.get());
			// a text pasted which is not a number, refused without an exception
			doubleField.replaceSelection("abc");
			assertEquals("1.25", doubleField.getText());
			assertEquals(9, feedback.get());
			// one refused with an exception gives none, the exception being it
			NumberField<Double> pasteField = doubleField;
			assertThrows(IllegalArgumentException.class, () -> pasteField.replaceSelection("1,2,3"));
			assertEquals(9, feedback.get());

			// none
			NumberField<Integer> silentField = NumberField.builder()
							.type(Integer.class)
							.errorFeedback(false)
							.build();
			type(silentField, 'x');
			assertEquals(9, feedback.get());
			assertTrue(NumberField.ERROR_FEEDBACK.getOrThrow());
		}
		finally {
			UIManager.setLookAndFeel(lookAndFeel);
		}
	}

	@Test
	void prefixAndSuffix() {
		DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
		// written by the field, as the grouping separators are: a percent format typed into from empty
		NumberField<Double> percentField = NumberField.builder()
						.type(Double.class)
						.format(NumberFormat.getPercentInstance(Locale.US))
						.build();
		type(percentField, '5');
		assertEquals("5%", percentField.getText());
		assertEquals(1, percentField.getCaretPosition());
		assertEquals(0.05, percentField.get());
		type(percentField, '0');
		assertEquals("50%", percentField.getText());
		assertEquals(0.5, percentField.get());
		percentField.set(0.25);
		assertEquals("25%", percentField.getText());
		// the last digit removed leaves no text
		percentField.setCaretPosition(2);
		backspace(percentField);
		backspace(percentField);
		assertEquals("", percentField.getText());
		assertNull(percentField.get());
		// a negative number started
		type(percentField, '-');
		assertEquals("-%", percentField.getText());
		assertEquals(1, percentField.getCaretPosition());
		assertNull(percentField.get());
		type(percentField, '5');
		assertEquals("-5%", percentField.getText());
		assertEquals(-0.05, percentField.get());
		// the suffix can not be removed
		percentField.setCaretPosition(3);
		backspace(percentField);
		assertEquals("-5%", percentField.getText());

		NumberField<BigDecimal> currencyField = NumberField.builder()
						.type(BigDecimal.class)
						.format(NumberFormat.getCurrencyInstance(Locale.US))
						.build();
		for (char character : "1234.5".toCharArray()) {
			type(currencyField, character);
		}
		assertEquals("$1,234.5", currencyField.getText());
		assertEquals(new BigDecimal("1234.5"), currencyField.get());
		// a value set has the fraction digits of the format, at least
		currencyField.set(new BigDecimal("1234.5"));
		assertEquals("$1,234.50", currencyField.getText());
		assertEquals(0, new BigDecimal("1234.5").compareTo(currencyField.get()));
		// made negative with a minus sign typed in front
		currencyField.setCaretPosition(0);
		type(currencyField, '-');
		assertEquals("-$1,234.50", currencyField.getText());
		assertEquals(2, currencyField.getCaretPosition());
		assertEquals(0, new BigDecimal("-1234.5").compareTo(currencyField.get()));
		// and positive with it removed
		currencyField.setCaretPosition(1);
		backspace(currencyField);
		assertEquals("$1,234.50", currencyField.getText());

		// a negative number in parentheses
		NumberField<Integer> parenthesesField = NumberField.builder()
						.type(Integer.class)
						.format(new DecimalFormat("#,##0;(#,##0)", symbols))
						.build();
		parenthesesField.set(-1234);
		assertEquals("(1,234)", parenthesesField.getText());
		assertEquals(-1234, parenthesesField.get());
		parenthesesField.setCaretPosition(6);
		type(parenthesesField, '5');
		assertEquals("(12,345)", parenthesesField.getText());
		parenthesesField.set(null);
		type(parenthesesField, '-');
		assertEquals("()", parenthesesField.getText());
		type(parenthesesField, '7');
		assertEquals("(7)", parenthesesField.getText());
		assertEquals(-7, parenthesesField.get());
		// the opening one removed, positive
		parenthesesField.setCaretPosition(1);
		backspace(parenthesesField);
		assertEquals("7", parenthesesField.getText());
		assertEquals(7, parenthesesField.get());

		// a minus sign following the number
		NumberField<Integer> trailingField = NumberField.builder()
						.type(Integer.class)
						.format(new DecimalFormat("#,##0;#,##0-", symbols))
						.build();
		trailingField.set(-1234);
		assertEquals("1,234-", trailingField.getText());
		assertEquals(-1234, trailingField.get());
		trailingField.set(null);
		type(trailingField, '5');
		type(trailingField, '-');
		assertEquals("5-", trailingField.getText());
		assertEquals(-5, trailingField.get());
		// the caret stays by the number, the sign being removed from behind it
		assertEquals(1, trailingField.getCaretPosition());
		trailingField.setCaretPosition(2);
		backspace(trailingField);
		assertEquals("5", trailingField.getText());
		assertEquals(5, trailingField.get());
	}

	@Test
	void minimumDigits() {
		DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
		// the minimum fraction digits are those of a value set, typing shows what is typed
		NumberField<Double> field = NumberField.builder()
						.type(Double.class)
						.format(new DecimalFormat("#,##0.00", symbols))
						.build();
		field.set(1234.5);
		assertEquals("1,234.50", field.getText());
		assertEquals(1234.5, field.get());
		field.set(3d);
		assertEquals("3.00", field.getText());
		field.set(null);
		for (char character : "12.5".toCharArray()) {
			type(field, character);
		}
		assertEquals("12.5", field.getText());
		assertEquals(12.5, field.get());
		// no more than the maximum
		type(field, '7');
		type(field, '9');
		assertEquals("12.57", field.getText());

		// the minimum integer digits are always shown
		NumberField<Integer> integerField = NumberField.builder()
						.type(Integer.class)
						.format(new DecimalFormat("000", symbols))
						.build();
		type(integerField, '7');
		assertEquals("007", integerField.getText());
		assertEquals(7, integerField.get());
		type(integerField, '5');
		assertEquals("075", integerField.getText());
		assertEquals(75, integerField.get());
		integerField.set(12345);
		assertEquals("12345", integerField.getText());
	}

	@Test
	void formatNotSupported() {
		// a format which is not a DecimalFormat
		assertThrows(IllegalArgumentException.class, () -> NumberField.builder()
						.type(Double.class)
						.format(new ChoiceFormat("0#none|1#one"))
						.build());
		assertThrows(IllegalArgumentException.class, () -> NumberField.builder()
						.type(Integer.class)
						.format(new SimpleDateFormat("yyyy"))
						.build());
	}

	@Test
	void caretOutsideMinusSignWithDirectionMarks() {
		DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
		// a mark before the minus sign, as in Hebrew and Arabic: no caret between the two, a digit typed there being refused
		NumberField<Integer> field = NumberField.builder()
						.type(Integer.class)
						.format(new DecimalFormat("#,##0;\u200E-#,##0", symbols))
						.build();
		field.set(-1234);
		assertEquals("\u200E-1,234", field.getText());
		field.setCaretPosition(1);
		assertEquals(0, field.getCaretPosition());
		field.setCaretPosition(2);
		assertEquals(2, field.getCaretPosition());
		type(field, '5');
		assertEquals("\u200E-51,234", field.getText());
		// nor a selection of a part of it
		field.select(1, 4);
		assertEquals(0, field.getSelectionStart());
		assertEquals(4, field.getSelectionEnd());
		field.setCaretPosition(4);
		field.moveCaretPosition(1);
		assertEquals(0, field.getSelectionStart());
		// a positive number has none
		field.set(1234);
		field.setCaretPosition(1);
		assertEquals(1, field.getCaretPosition());

		// marks on both sides, as in Pashto: after the minus sign is after its mark
		field = NumberField.builder()
						.type(Integer.class)
						.format(new DecimalFormat("#,##0;\u200E-\u200E#,##0", symbols))
						.build();
		field.set(-1234);
		field.setCaretPosition(1);
		assertEquals(0, field.getCaretPosition());
		field.setCaretPosition(2);
		assertEquals(3, field.getCaretPosition());
		type(field, '5');
		assertEquals("\u200E-\u200E51,234", field.getText());
		field.setCaretPosition(0);
		assertEquals(0, field.getCaretPosition());

		// a minus sign alone needs none of this
		field = NumberField.builder()
						.type(Integer.class)
						.build();
		assertNull(field.getNavigationFilter());
	}

	@Test
	void minusSignWithDirectionMarks() {
		// the negative prefix of Hebrew and Arabic, and of Persian and Pashto
		for (String prefix : new String[] {"\u200E-", "\u200E-\u200E"}) {
			NumberField<Integer> field = NumberField.builder()
							.type(Integer.class)
							.format(new DecimalFormat("#,##0;" + prefix + "#,##0", DecimalFormatSymbols.getInstance(Locale.US)))
							.build();
			// typed
			for (char character : "-1234".toCharArray()) {
				type(field, character);
			}
			assertEquals(prefix + "1,234", field.getText());
			assertEquals(-1234, field.get());
			// emptied with backspace, the sign and its marks removed as one
			for (int i = 0; i < 4; i++) {
				backspace(field);
			}
			assertEquals(prefix, field.getText());
			assertNull(field.get());
			backspace(field);
			assertEquals("", field.getText());
			// pasted
			field.replaceSelection("-5");
			assertEquals(prefix + "5", field.getText());
			assertEquals(-5, field.get());
			// the sign removed, with backspace and delete
			field.setCaretPosition(prefix.length());
			backspace(field);
			assertEquals("5", field.getText());
			assertEquals(5, field.get());
			field.set(-5);
			assertEquals(prefix + "5", field.getText());
			field.setCaretPosition(0);
			delete(field);
			assertEquals("5", field.getText());
			// and typed in front
			field.setCaretPosition(0);
			type(field, '-');
			assertEquals(prefix + "5", field.getText());
			assertEquals(prefix.length(), field.getCaretPosition());
			type(field, '7');
			assertEquals(-75, field.get());
			// selected and removed
			field.selectAll();
			backspace(field);
			assertEquals("", field.getText());
			assertNull(field.get());

			// a minus sign typed in place of the zero before the decimal separator, which gets its zero back
			NumberField<Double> doubleField = NumberField.builder()
							.type(Double.class)
							.format(new DecimalFormat("#,##0.###;" + prefix + "#,##0.###", DecimalFormatSymbols.getInstance(Locale.US)))
							.build();
			type(doubleField, '.');
			assertEquals("0.", doubleField.getText());
			doubleField.select(0, 1);
			type(doubleField, '-');
			assertEquals(prefix + "0.", doubleField.getText());
			doubleField.setCaretPosition(doubleField.getText().length());
			type(doubleField, '5');
			assertEquals(-0.5, doubleField.get());
			// as following the sign typed first
			doubleField.set(null);
			type(doubleField, '-');
			type(doubleField, '.');
			assertEquals(prefix + "0.", doubleField.getText());
		}
	}

	@Test
	void overflow() throws BadLocationException {
		NumberField<Short> shortField = NumberField.builder()
						.type(Short.class)
						.build();
		shortField.setText("3276");
		shortField.getDocument().insertString(4, "8", null);
		assertEquals("3276", shortField.getText());
		shortField.getDocument().insertString(4, "7", null);
		assertEquals(Short.MAX_VALUE, shortField.get());

		NumberField<Integer> integerField = NumberField.builder()
						.type(Integer.class)
						.build();
		integerField.setText("-2147483648");
		assertEquals(Integer.MIN_VALUE, integerField.get());
		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> integerField.setText("3000000000"));
		assertTrue(exception.getMessage().endsWith(": 2147483647"));
		assertEquals(minus("-2147483648"), integerField.getText());

		NumberField<Long> longField = NumberField.builder()
						.type(Long.class)
						.build();
		longField.setText("9223372036854775807");
		assertEquals(Long.MAX_VALUE, longField.get());
		assertThrows(IllegalArgumentException.class, () -> longField.setText("9223372036854775808"));
		assertEquals("9223372036854775807", longField.getText());
	}

	@Test
	void bigDecimalNegativeZero() throws BadLocationException {
		NumberField<BigDecimal> bigDecimalField = NumberField.builder()
						.type(BigDecimal.class)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.build();
		NumberDocument<BigDecimal> document = bigDecimalField.document();

		document.insertString(0, "-", null);
		document.insertString(1, "0", null);
		assertEquals(minus("-0"), bigDecimalField.getText());
		document.insertString(2, ".", null);
		assertEquals(minus("-0."), bigDecimalField.getText());
		document.insertString(3, "0", null);
		assertEquals(minus("-0.0"), bigDecimalField.getText());
		document.insertString(4, "5", null);
		assertEquals(minus("-0.05"), bigDecimalField.getText());
		assertEquals(new BigDecimal("-0.05"), bigDecimalField.get());
	}

	@Test
	void testNoGrouping() {
		NumberField<Double> doubleField = NumberField.builder()
						.type(Double.class)
						.decimalSeparator(',')
						.groupingSeparator('.')
						.grouping(false)
						.build();
		doubleField.setText(",");
		assertEquals("0,", doubleField.getText());
		doubleField.set(42.2);
		assertEquals("42,2", doubleField.getText());
		doubleField.setText("22,3");
		assertEquals(Double.valueOf(22.3), doubleField.get());
		doubleField.setText("22.5");//note this is a thousand separator
		assertEquals(Double.valueOf(22.3), doubleField.get());
		assertEquals("22,3", doubleField.getText());
		doubleField.setText("22.123.123,123");
		assertEquals("22,3", doubleField.getText());
		assertEquals(Double.valueOf(22.3), doubleField.get());

		doubleField = NumberField.builder()
						.type(Double.class)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.grouping(false)
						.build();

		doubleField.set(42.2);
		assertEquals("42.2", doubleField.getText());
		doubleField.setText("2,123,123.123");
		assertEquals("42.2", doubleField.getText());
		assertEquals(Double.valueOf(42.2), doubleField.get());

		doubleField.set(10000000d);
		assertEquals("10000000", doubleField.getText());
		doubleField.set(100000000.4d);
		assertEquals("100000000.4", doubleField.getText());
	}

	@Test
	void testGrouping() {
		DecimalFormat decimalFormat = new DecimalFormat();
		NumberField<Double> doubleField = NumberField.builder()
						.type(Double.class)
						.format(decimalFormat)
						.decimalSeparator(',')
						.groupingSeparator('.')
						.grouping(true)
						.build();
		assertEquals(0, doubleField.getCaretPosition());
		doubleField.setText(",");
		assertEquals("0,", doubleField.getText());
		assertEquals(2, doubleField.getCaretPosition());
		doubleField.set(42.2);
		assertEquals("42,2", doubleField.getText());
		assertEquals(4, doubleField.getCaretPosition());
		doubleField.setText("22,3");
		assertEquals(Double.valueOf(22.3), doubleField.get());
		// a grouping separator, out of place
		NumberField<Double> groupingField = doubleField;
		assertThrows(IllegalArgumentException.class, () -> groupingField.setText("22.3"));
		assertEquals(Double.valueOf(22.3), doubleField.get());
		assertEquals("22,3", doubleField.getText());
		doubleField.setText("22.123.123,123");
		assertEquals("22.123.123,123", doubleField.getText());
		assertEquals(Double.valueOf(22123123.123), doubleField.get());
		doubleField.setText("22123123,123");
		assertEquals("22.123.123,123", doubleField.getText());
		assertEquals(Double.valueOf(22123123.123), doubleField.get());

		doubleField = NumberField.builder()
						.type(Double.class)
						.format(decimalFormat)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.grouping(true)
						.build();

		doubleField.set(42.2);
		assertEquals("42.2", doubleField.getText());
		doubleField.setText("22,123,123.123");
		assertEquals("22,123,123.123", doubleField.getText());
		assertEquals(Double.valueOf(22123123.123), doubleField.get());
		doubleField.setText("22123123.123");
		assertEquals("22,123,123.123", doubleField.getText());
		assertEquals(Double.valueOf(22123123.123), doubleField.get());

		doubleField.set(10000000d);
		assertEquals("10,000,000", doubleField.getText());
		doubleField.set(100000000.4d);
		assertEquals("100,000,000.4", doubleField.getText());

		doubleField.setText("2.2.2");
		assertEquals("100,000,000.4", doubleField.getText());
		doubleField.setText("..22.2.2.2");
		assertEquals("100,000,000.4", doubleField.getText());
		doubleField.setText("22.2.2.2");
		assertEquals("100,000,000.4", doubleField.getText());
		doubleField.setText("2222.2.2.2");
		assertEquals("100,000,000.4", doubleField.getText());
	}

	@Test
	void caretPosition() throws BadLocationException {
		NumberField<Double> doubleField = NumberField.builder()
						.type(Double.class)
						.decimalSeparator(',')
						.groupingSeparator('.')
						.grouping(true)
						.build();
		NumberDocument<Double> document = doubleField.document();

		doubleField.setText("123456789");
		assertEquals("123.456.789", doubleField.getText());

		doubleField.setCaretPosition(3);
		doubleField.moveCaretPosition(8);
		assertEquals(".456.", doubleField.getSelectedText());

		Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(""), null);

		doubleField.paste();
		assertEquals("123.789", doubleField.getText());
		// before the grouping separator
		assertEquals(3, doubleField.getCaretPosition());

		document.insertString(3, "456", null);
		assertEquals("123.456.789", doubleField.getText());
		assertEquals(7, doubleField.getCaretPosition());

		doubleField.setCaretPosition(3);
		doubleField.moveCaretPosition(11);
		assertEquals(".456.789", doubleField.getSelectedText());

		doubleField.paste();
		assertEquals("123", doubleField.getText());
		assertEquals(3, doubleField.getCaretPosition());

		// a grouping separator in front, out of place
		Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(".456.789"), null);

		assertThrows(IllegalArgumentException.class, doubleField::paste);
		assertEquals("123", doubleField.getText());

		Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection("456.789"), null);

		doubleField.paste();
		assertEquals("123.456.789", doubleField.getText());
		assertEquals(11, doubleField.getCaretPosition());

		doubleField.setText("");

		document.insertString(0, ",", null);
		assertEquals("0,", doubleField.getText());
		assertEquals(2, doubleField.getCaretPosition());

		doubleField.setText("");
		document.insertString(0, "1", null);
		assertEquals("1", doubleField.getText());
		assertEquals(1, doubleField.getCaretPosition());

		document.insertString(1, "2", null);
		assertEquals("12", doubleField.getText());
		assertEquals(2, doubleField.getCaretPosition());

		document.insertString(2, "3", null);
		assertEquals("123", doubleField.getText());
		assertEquals(3, doubleField.getCaretPosition());

		document.insertString(3, "4", null);
		assertEquals("1.234", doubleField.getText());
		assertEquals(5, doubleField.getCaretPosition());

		document.insertString(5, "5", null);
		assertEquals("12.345", doubleField.getText());
		assertEquals(6, doubleField.getCaretPosition());

		document.insertString(6, "6", null);
		assertEquals("123.456", doubleField.getText());
		assertEquals(7, doubleField.getCaretPosition());

		document.insertString(7, "7", null);
		assertEquals("1.234.567", doubleField.getText());
		assertEquals(9, doubleField.getCaretPosition());
	}

	@Test
	void caretPositionAfterEdit() {
		NumberField<BigDecimal> decimalField = NumberField.builder()
						.type(BigDecimal.class)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.grouping(true)
						.build();
		// grouping separators added after the caret
		decimalField.setText("1234.5678");
		assertEquals("1,234.5678", decimalField.getText());
		decimalField.setCaretPosition(6);
		backspace(decimalField);
		assertEquals("12,345,678", decimalField.getText());
		assertEquals(5, decimalField.getCaretPosition());
		// and removed
		decimalField.setText("-6928");
		assertEquals(minus("-6,928"), decimalField.getText());
		decimalField.setCaretPosition(1);
		delete(decimalField);
		assertEquals(minus("-928"), decimalField.getText());
		assertEquals(1, decimalField.getCaretPosition());
		type(decimalField, '5');
		assertEquals(minus("-5,928"), decimalField.getText());
		assertEquals(2, decimalField.getCaretPosition());
		// a zero added in front
		decimalField.setText("25");
		decimalField.setCaretPosition(0);
		type(decimalField, '.');
		assertEquals("0.25", decimalField.getText());
		assertEquals(2, decimalField.getCaretPosition());
		type(decimalField, '1');
		assertEquals("0.125", decimalField.getText());
		decimalField.setText("1.5");
		decimalField.setCaretPosition(1);
		backspace(decimalField);
		assertEquals("0.5", decimalField.getText());
		assertEquals(1, decimalField.getCaretPosition());
		type(decimalField, '2');
		assertEquals("2.5", decimalField.getText());
		assertEquals(1, decimalField.getCaretPosition());
		// a zero typed in front
		decimalField.setText("123");
		decimalField.setCaretPosition(0);
		type(decimalField, '0');
		assertEquals("123", decimalField.getText());
		assertEquals(0, decimalField.getCaretPosition());
		type(decimalField, '5');
		assertEquals("5,123", decimalField.getText());
		assertEquals(1, decimalField.getCaretPosition());
		// before a grouping separator
		decimalField.setText("234");
		decimalField.setCaretPosition(0);
		type(decimalField, '1');
		assertEquals("1,234", decimalField.getText());
		assertEquals(1, decimalField.getCaretPosition());
		// within the fraction
		decimalField.setText("1234.58");
		decimalField.setCaretPosition(7);
		type(decimalField, '7');
		assertEquals("1,234.578", decimalField.getText());
		assertEquals(8, decimalField.getCaretPosition());

		// a minus sign typed in front of a zero, an integer having no negative zero
		NumberField<Integer> integerField = NumberField.builder()
						.type(Integer.class)
						.build();
		integerField.setText("0");
		integerField.setCaretPosition(0);
		type(integerField, '-');
		assertEquals("0", integerField.getText());
		assertEquals(0, integerField.getCaretPosition());
		type(integerField, '5');
		assertEquals("50", integerField.getText());
	}

	@Test
	void groupingSeparators() throws BadLocationException {
		NumberField<BigDecimal> field = NumberField.builder()
						.type(BigDecimal.class)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.grouping(true)
						.build();
		NumberDocument<BigDecimal> document = field.document();
		// a deletion leaving a grouping separator last
		field.setText("1234567");
		assertEquals("1,234,567", field.getText());
		field.select(6, 9);
		delete(field);
		assertEquals("1,234", field.getText());
		field.setText("1234567");
		field.select(6, 9);
		backspace(field);
		assertEquals("1,234", field.getText());
		// or last before the decimal separator
		field.setText("1234");
		field.select(2, 5);
		type(field, '.');
		assertEquals("1.", field.getText());
		// the decimal separator removed and typed again
		field.setText("1234.5678");
		field.setCaretPosition(6);
		backspace(field);
		assertEquals("12,345,678", field.getText());
		type(field, '.');
		assertEquals("1,234.5678", field.getText());
		assertEquals(6, field.getCaretPosition());

		// inserted with the grouping separators where the format puts them
		field.setText("");
		document.insertString(0, "1,234.56", null);
		assertEquals("1,234.56", field.getText());
		field.setText("-1,234,567");
		assertEquals(new BigDecimal("-1234567"), field.get());
		field.setText("1234.56");
		assertEquals("1,234.56", field.getText());
		field.setText("123");
		document.insertString(3, "456,789", null);
		assertEquals("123,456,789", field.getText());
		// and out of place
		field.setText("");
		for (String misplaced : new String[] {"1,5", "1234,56", ",456", "1,2345", "12,,345", "1.234,567", "-,123"}) {
			assertThrows(IllegalArgumentException.class, () -> document.insertString(0, misplaced, null), misplaced);
			assertEquals("", field.getText());
		}
		field.setText("123");
		assertThrows(IllegalArgumentException.class, () -> document.insertString(3, ",456", null));
		assertEquals("123", field.getText());

		// the same number where the separators are the other way around
		NumberField<BigDecimal> commaField = NumberField.builder()
						.type(BigDecimal.class)
						.decimalSeparator(',')
						.groupingSeparator('.')
						.grouping(true)
						.build();
		assertThrows(IllegalArgumentException.class, () -> commaField.document().insertString(0, "1234.56", null));
		assertThrows(IllegalArgumentException.class, () -> commaField.document().insertString(0, "1.5", null));
		assertEquals("", commaField.getText());

		// a single one typed, not converted, changes nothing
		NumberField<BigDecimal> notConverted = NumberField.builder()
						.type(BigDecimal.class)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.grouping(true)
						.lenientDecimalSeparator(false)
						.build();
		notConverted.setText("1234.5");
		for (int position = 0; position <= 7; position++) {
			notConverted.setCaretPosition(position);
			type(notConverted, ',');
			assertEquals("1,234.5", notConverted.getText());
		}

		// without grouping, refused
		NumberField<BigDecimal> notGrouping = NumberField.builder()
						.type(BigDecimal.class)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.grouping(false)
						.build();
		notGrouping.document().insertString(0, "1,234", null);
		assertEquals("", notGrouping.getText());
		notGrouping.document().insertString(0, "1,5", null);
		assertEquals("", notGrouping.getText());
	}

	@Test
	void groupingSeparatorInPrefixOrSuffix() throws BadLocationException {
		// the grouping separator of the Icelandic currency format, in its suffix as well
		DecimalFormatSymbols periodSymbols = DecimalFormatSymbols.getInstance(Locale.US);
		periodSymbols.setGroupingSeparator('.');
		periodSymbols.setDecimalSeparator(',');
		NumberField<BigDecimal> suffixField = NumberField.builder()
						.type(BigDecimal.class)
						.format(new DecimalFormat("#,##0.##\u00A0'kr.'", periodSymbols))
						.build();
		suffixField.set(new BigDecimal("1234.5"));
		assertEquals("1.234,5\u00A0kr.", suffixField.getText());
		assertEquals(new BigDecimal("1234.5"), suffixField.get());
		suffixField.setCaretPosition(1);
		type(suffixField, '7');
		assertEquals("17.234,5\u00A0kr.", suffixField.getText());
		assertEquals(new BigDecimal("17234.5"), suffixField.get());
		backspace(suffixField);
		assertEquals("1.234,5\u00A0kr.", suffixField.getText());
		assertThrows(IllegalArgumentException.class, () -> suffixField.setText("12.34,5\u00A0kr."));
		assertEquals("1.234,5\u00A0kr.", suffixField.getText());

		// a no-break space, grouping and before the percent sign, as in the Nordic languages
		DecimalFormatSymbols spaceSymbols = DecimalFormatSymbols.getInstance(Locale.US);
		spaceSymbols.setGroupingSeparator('\u00A0');
		spaceSymbols.setDecimalSeparator(',');
		NumberField<BigDecimal> percentField = NumberField.builder()
						.type(BigDecimal.class)
						.format(new DecimalFormat("#,##0\u00A0%", spaceSymbols))
						.build();
		percentField.set(new BigDecimal("0.5"));
		assertEquals("50\u00A0%", percentField.getText());
		assertEquals(0, new BigDecimal("0.5").compareTo(percentField.get()));
		percentField.set(new BigDecimal("12.5"));
		assertEquals("1\u00A0250\u00A0%", percentField.getText());
		percentField.setCaretPosition(1);
		type(percentField, '7');
		assertEquals("17\u00A0250\u00A0%", percentField.getText());
		assertEquals(0, new BigDecimal("172.5").compareTo(percentField.get()));

		// and after the currency, in front
		NumberField<BigDecimal> prefixField = NumberField.builder()
						.type(BigDecimal.class)
						.format(new DecimalFormat("'kr'\u00A0#,##0.00;-'kr'\u00A0#,##0.00", spaceSymbols))
						.build();
		prefixField.set(new BigDecimal("1234.5"));
		assertEquals("kr\u00A01\u00A0234,50", prefixField.getText());
		assertEquals(0, new BigDecimal("1234.5").compareTo(prefixField.get()));
		prefixField.setCaretPosition(3);
		delete(prefixField);
		assertEquals("kr\u00A0234,50", prefixField.getText());
		prefixField.set(new BigDecimal("-1234567.5"));
		assertEquals("-kr\u00A01\u00A0234\u00A0567,50", prefixField.getText());
		assertEquals(0, new BigDecimal("-1234567.5").compareTo(prefixField.get()));
		// the minus sign removed, the rest of the prefix left
		prefixField.setCaretPosition(1);
		backspace(prefixField);
		assertEquals("kr\u00A01\u00A0234\u00A0567,50", prefixField.getText());
		assertEquals(0, new BigDecimal("1234567.5").compareTo(prefixField.get()));
	}

	@Test
	void setSeparatorsSameCharacter() {
		assertThrows(IllegalArgumentException.class, () -> NumberField.builder()
						.type(Double.class)
						.decimalSeparator('.')
						.groupingSeparator('.'));
		assertThrows(IllegalArgumentException.class, () -> NumberField.builder()
						.type(Double.class)
						.groupingSeparator('.')
						.decimalSeparator('.'));
	}

	@Test
	void fractionDigits() throws BadLocationException {
		NumberField<Double> doubleField = NumberField.builder()
						.type(Double.class)
						.decimalSeparator(',')
						.groupingSeparator('.')
						.fractionDigits(2)
						.build();
		// a value set is rounded, as a format rounds it
		doubleField.set(5.1254);
		assertEquals("5,13", doubleField.getText());
		assertEquals(5.13, doubleField.get());
		doubleField.set(5.1234);
		assertEquals("5,12", doubleField.getText());
		// by its exact value, a little less than 1.015
		doubleField.set(1.015);
		assertEquals("1,01", doubleField.getText());
		// a text is cut
		doubleField.setText("5,129");
		assertEquals("5,12", doubleField.getText());
		doubleField.setText("5,123");
		assertEquals("5,12", doubleField.getText());
		assertEquals(Double.valueOf(5.12), doubleField.observable().get());
		doubleField.getDocument().insertString(3, "4", null);
		assertEquals("5,14", doubleField.getText());
		assertEquals(Double.valueOf(5.14), doubleField.observable().get());
		doubleField.getDocument().remove(3, 1);
		assertEquals("5,1", doubleField.getText());
		doubleField.setText("5,100");
		assertEquals("5,10", doubleField.getText());
		doubleField.setText("5,120");
		assertEquals("5,12", doubleField.getText());

		NumberField<BigDecimal> bigDecimalField = NumberField.builder()
						.type(BigDecimal.class)
						.decimalSeparator(',')
						.groupingSeparator('.')
						.fractionDigits(2)
						.build();
		bigDecimalField.setText("5,12000");
		assertEquals("5,12", bigDecimalField.getText());
		assertEquals(new BigDecimal("5.12"), bigDecimalField.get());

		doubleField = NumberField.builder()
						.type(Double.class)
						.decimalSeparator(',')
						.groupingSeparator('.')
						.fractionDigits(0)
						.build();
		doubleField.setText("5,");
		assertEquals("5", doubleField.getText());
		doubleField.setText("");
		doubleField.getDocument().insertString(0, ",", null);
		assertEquals("", doubleField.getText());

		doubleField = NumberField.builder()
						.type(Double.class)
						.decimalSeparator(',')
						.groupingSeparator('.')
						.fractionDigits(3)
						.build();
		doubleField.setText("5,12378");
		assertEquals("5,123", doubleField.getText());//no rounding should occur

		doubleField = NumberField.builder()
						.type(Double.class)
						.decimalSeparator(',')
						.groupingSeparator('.')
						.build();
		doubleField.setText("5,12378");
		assertEquals("5,12378", doubleField.getText());
	}

	@Test
	void decimalSeparators() {
		NumberField<Double> doubleField = NumberField.builder()
						.type(Double.class)
						.grouping(false)
						.decimalSeparator('.')
						.build();
		doubleField.setText("1.5");
		assertEquals(Double.valueOf(1.5), doubleField.get());
		doubleField.setText("123.34.56");
		assertEquals(Double.valueOf(1.5), doubleField.get());

		doubleField.setText("1,5");
		assertEquals(Double.valueOf(1.5), doubleField.get());
		doubleField.setText("1,4.5");
		assertEquals(Double.valueOf(1.5), doubleField.get());

		doubleField = NumberField.builder()
						.type(Double.class)
						.grouping(false)
						.decimalSeparator(',')
						.build();
		doubleField.setText("1,6");
		assertEquals(Double.valueOf(1.6), doubleField.get());
		doubleField.setText("123,34,56");
		assertEquals(Double.valueOf(1.6), doubleField.get());
	}

	@Test
	void periodAndCommaTypedAsDecimalSeparator() {
		// grouping with a no-break space, neither the period nor the comma of a numeric keypad a separator
		NumberField<BigDecimal> spaceField = NumberField.builder()
						.type(BigDecimal.class)
						.decimalSeparator(',')
						.groupingSeparator('\u00A0')
						.grouping(true)
						.build();
		for (char character : "-1234.5".toCharArray()) {
			type(spaceField, character);
		}
		assertEquals(minus("-1\u00A0234,5"), spaceField.getText());
		assertEquals(new BigDecimal("-1234.5"), spaceField.get());
		spaceField.setText("");
		for (char character : "1234,5".toCharArray()) {
			type(spaceField, character);
		}
		assertEquals(new BigDecimal("1234.5"), spaceField.get());
		// grouping with an apostrophe
		NumberField<BigDecimal> apostropheField = NumberField.builder()
						.type(BigDecimal.class)
						.decimalSeparator('.')
						.groupingSeparator('\'')
						.grouping(true)
						.build();
		for (char character : "1234,5".toCharArray()) {
			type(apostropheField, character);
		}
		assertEquals("1'234.5", apostropheField.getText());
		assertEquals(new BigDecimal("1234.5"), apostropheField.get());
		// a decimal separator which is neither
		NumberField<BigDecimal> arabicField = NumberField.builder()
						.type(BigDecimal.class)
						.decimalSeparator('\u066B')
						.groupingSeparator('\u066C')
						.grouping(true)
						.build();
		for (char character : "1234.5".toCharArray()) {
			type(arabicField, character);
		}
		assertEquals(new BigDecimal("1234.5"), arabicField.get());
		arabicField.setText("");
		for (char character : "1234,5".toCharArray()) {
			type(arabicField, character);
		}
		assertEquals(new BigDecimal("1234.5"), arabicField.get());
		// the grouping separator, as before
		NumberField<BigDecimal> periodField = NumberField.builder()
						.type(BigDecimal.class)
						.decimalSeparator(',')
						.groupingSeparator('.')
						.grouping(true)
						.build();
		for (char character : "1234.5".toCharArray()) {
			type(periodField, character);
		}
		assertEquals("1.234,5", periodField.getText());
		// typed only, not pasted
		spaceField.setText("");
		spaceField.replaceSelection("1234.5");
		assertEquals("", spaceField.getText());
		// not converted
		NumberField<BigDecimal> notConverted = NumberField.builder()
						.type(BigDecimal.class)
						.decimalSeparator(',')
						.groupingSeparator('\u00A0')
						.grouping(true)
						.lenientDecimalSeparator(false)
						.build();
		for (char character : "1234.5".toCharArray()) {
			type(notConverted, character);
		}
		assertEquals(new BigDecimal("12345"), notConverted.get());
	}

	@Test
	void trailingDecimalSeparator() throws BadLocationException {
		NumberField<Double> doubleField = NumberField.builder()
						.type(Double.class)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.build();
		NumberDocument<Double> document = doubleField.document();
		document.insertString(0, "1", null);
		assertEquals(Double.valueOf(1), doubleField.get());
		document.insertString(1, ".", null);
		assertEquals("1.", doubleField.getText());
		assertEquals(Double.valueOf(1), doubleField.get());
		document.insertString(2, "1", null);
		assertEquals("1.1", doubleField.getText());
		assertEquals(Double.valueOf(1.1), doubleField.get());
	}

	@Test
	void leadingDecimalSeparator() throws BadLocationException {
		NumberField<Double> doubleField = NumberField.builder()
						.type(Double.class)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.build();
		doubleField.document().insertString(0, ".", null);
		assertEquals("0.", doubleField.getText());
		assertEquals(2, doubleField.getCaretPosition());
		assertEquals(Double.valueOf(0), doubleField.observable().get());
		assertEquals(Optional.of(0d), doubleField.optional());
	}

	@Test
	void negativeLeadingDecimalSeparator() throws BadLocationException {
		NumberField<Double> doubleField = NumberField.builder()
						.type(Double.class)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.build();
		NumberDocument<Double> doubleDocument = doubleField.document();
		doubleDocument.insertString(0, "-", null);
		doubleDocument.insertString(1, ".", null);
		assertEquals(minus("-0."), doubleField.getText());
		assertEquals(3, doubleField.getCaretPosition());
		doubleDocument.insertString(3, "5", null);
		assertEquals(Double.valueOf(-0.5), doubleField.get());

		NumberField<BigDecimal> bigDecimalField = NumberField.builder()
						.type(BigDecimal.class)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.build();
		NumberDocument<BigDecimal> bigDecimalDocument = bigDecimalField.document();
		bigDecimalDocument.insertString(0, "-", null);
		bigDecimalDocument.insertString(1, ".", null);
		assertEquals(minus("-0."), bigDecimalField.getText());
		bigDecimalDocument.insertString(3, "5", null);
		assertEquals(new BigDecimal("-0.5"), bigDecimalField.get());
	}

	@Test
	void setSeparators() {
		NumberField<Double> doubleField = NumberField.builder()
						.type(Double.class)
						.grouping(true)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.build();
		doubleField.set(12345678.9);
		assertEquals("12,345,678.9", doubleField.getText());

		doubleField = NumberField.builder()
						.type(Double.class)
						.value(12345678.9)
						.grouping(true)
						.decimalSeparator(',')
						.groupingSeparator('.')
						.build();
		assertEquals("12.345.678,9", doubleField.getText());

		doubleField = NumberField.builder()
						.type(Double.class)
						.grouping(true)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.build();
		doubleField.set(12345678.9);

		assertEquals("12,345,678.9", doubleField.getText());
	}

	@Test
	void trailingDecimalZeros() throws BadLocationException {
		NumberField<Double> doubleField = NumberField.builder()
						.type(Double.class)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.build();
		NumberDocument<Double> document = doubleField.document();

		document.insertString(0, "1", null);
		document.insertString(1, ".", null);
		assertEquals("1.", doubleField.getText());

		document.insertString(2, "0", null);
		assertEquals("1.0", doubleField.getText());

		document.insertString(3, "0", null);
		assertEquals("1.00", doubleField.getText());

		document.insertString(4, "1", null);
		assertEquals("1.001", doubleField.getText());

		document.insertString(5, "0", null);
		assertEquals("1.0010", doubleField.getText());

		document.insertString(6, "0", null);
		assertEquals("1.00100", doubleField.getText());

		document.insertString(7, "2", null);
		assertEquals("1.001002", doubleField.getText());

		document.insertString(8, "0", null);
		assertEquals("1.0010020", doubleField.getText());

		doubleField.setText("");
		document.insertString(0, ".", null);
		assertEquals("0.", doubleField.getText());

		document.insertString(2, "0", null);
		assertEquals("0.0", doubleField.getText());

		document.insertString(3, "1", null);
		assertEquals("0.01", doubleField.getText());
	}

	@Test
	void trailingDecimalZerosOfTheLocale() {
		// Arabic as written in Egypt, with digits of its own
		DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
		symbols.setZeroDigit('\u0660');
		symbols.setDecimalSeparator('\u066B');
		NumberField<Double> field = NumberField.builder()
						.type(Double.class)
						.format(new DecimalFormat("#,##0.####", symbols))
						.build();
		type(field, '1');
		type(field, '\u066B');
		assertEquals("\u0661\u066B", field.getText());
		// a zero of the keyboard is shown as the format writes it
		type(field, '0');
		assertEquals("\u0661\u066B\u0660", field.getText());
		assertEquals(1d, field.get());
		// as is a zero of the locale
		type(field, '\u0660');
		assertEquals("\u0661\u066B\u0660\u0660", field.getText());
		type(field, '5');
		assertEquals("\u0661\u066B\u0660\u0660\u0665", field.getText());
		assertEquals(1.005, field.get());
		type(field, '0');
		assertEquals("\u0661\u066B\u0660\u0660\u0665\u0660", field.getText());
		// the zeros before a digit beyond the maximum are kept
		type(field, '7');
		assertEquals("\u0661\u066B\u0660\u0660\u0665\u0660", field.getText());
		// a zero following the separator added in front
		field.set(null);
		type(field, '\u066B');
		type(field, '0');
		assertEquals("\u0660\u066B\u0660", field.getText());
	}

	@Test
	void trailingDecimalZerosBeyondMaximumFractionDigits() throws BadLocationException {
		NumberField<Double> doubleField = NumberField.builder()
						.type(Double.class)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.fractionDigits(2)
						.build();
		NumberDocument<Double> document = doubleField.document();

		// a digit beyond the maximum is dropped, the trailing zeros before it kept
		document.insertString(0, "1.00", null);
		document.insertString(4, "5", null);
		assertEquals("1.00", doubleField.getText());
		assertEquals(1d, doubleField.get());
		document.insertString(4, "5", null);
		assertEquals("1.00", doubleField.getText());

		doubleField.setText("");
		document.insertString(0, "1.10", null);
		document.insertString(4, "5", null);
		assertEquals("1.10", doubleField.getText());
		assertEquals(1.1, doubleField.get());

		doubleField.setText("");
		document.insertString(0, "10.0", null);
		document.insertString(4, "0", null);
		document.insertString(5, "1", null);
		assertEquals("10.00", doubleField.getText());
		document.insertString(5, "5", null);
		assertEquals("10.00", doubleField.getText());
		assertEquals(10d, doubleField.get());

		// pasted
		doubleField.setText("");
		document.insertString(0, "1.0055", null);
		assertEquals("1.00", doubleField.getText());
		doubleField.setText("");
		document.insertString(0, "1.2000", null);
		assertEquals("1.20", doubleField.getText());
		doubleField.setText("");
		document.insertString(0, "1.2345", null);
		assertEquals("1.23", doubleField.getText());
	}

	@Test
	void rangeValidation() throws BadLocationException {
		NumberField<Integer> integerField = NumberField.builder()
						.type(Integer.class)
						.range(10, 100)
						.build();
		NumberDocument<Integer> document = integerField.document();
		// typed one digit at a time, passing through a value below the minimum
		document.insertString(0, "1", null);
		assertEquals(1, integerField.get());
		document.insertString(1, "5", null);
		assertEquals(15, integerField.get());
		// typing beyond the maximum is rejected silently
		document.insertString(2, "0", null);
		assertEquals(15, integerField.get());
		// a longer edit or setting a value outside the range throws, naming the bound exceeded
		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> integerField.setText("150"));
		assertTrue(exception.getMessage().endsWith(": 100"));
		exception = assertThrows(IllegalArgumentException.class, () -> integerField.set(5));
		assertTrue(exception.getMessage().endsWith(": 10"));
		assertThrows(IllegalArgumentException.class, () -> integerField.set(101));
		assertEquals(15, integerField.get());

		NumberField<Double> doubleField = NumberField.builder()
						.type(Double.class)
						.decimalSeparator('.')
						.groupingSeparator(',')
						.range(0.5, 1)
						.build();
		NumberDocument<Double> doubleDocument = doubleField.document();
		doubleDocument.insertString(0, "0", null);
		doubleDocument.insertString(1, ".", null);
		doubleDocument.insertString(2, "7", null);
		assertEquals(0.7, doubleField.get());
		exception = assertThrows(IllegalArgumentException.class, () -> doubleField.set(1.5));
		assertTrue(exception.getMessage().endsWith(": 1"));

		NumberField<Integer> negativeField = NumberField.builder()
						.type(Integer.class)
						.range(-100, -10)
						.build();
		NumberDocument<Integer> negativeDocument = negativeField.document();
		negativeDocument.insertString(0, "-", null);
		negativeDocument.insertString(1, "5", null);
		negativeDocument.insertString(2, "0", null);
		assertEquals(-50, negativeField.get());
		// a positive value can not become valid
		negativeField.setText("");
		negativeDocument.insertString(0, "5", null);
		assertEquals("", negativeField.getText());
	}

	// the minus sign as the default locale writes it
	private static String minus(String text) {
		return text.replace('-', DecimalFormatSymbols.getInstance().getMinusSign());
	}

	private static void type(NumberField<?> field, char character) {
		field.getKeymap().getDefaultAction().actionPerformed(new ActionEvent(field, ActionEvent.ACTION_PERFORMED, String.valueOf(character)));
	}

	private static void backspace(NumberField<?> field) {
		field.getActionMap().get(DefaultEditorKit.deletePrevCharAction).actionPerformed(new ActionEvent(field, ActionEvent.ACTION_PERFORMED, ""));
		released(field, VK_BACK_SPACE);
	}

	private static void delete(NumberField<?> field) {
		field.getActionMap().get(DefaultEditorKit.deleteNextCharAction).actionPerformed(new ActionEvent(field, ActionEvent.ACTION_PERFORMED, ""));
		released(field, VK_DELETE);
	}

	// the caret is moved past a grouping separator when the key is released
	private static void released(NumberField<?> field, int keyCode) {
		for (KeyListener keyListener : field.getKeyListeners()) {
			keyListener.keyReleased(new KeyEvent(field, KEY_RELEASED, System.currentTimeMillis(), 0, keyCode, CHAR_UNDEFINED));
		}
	}
}
