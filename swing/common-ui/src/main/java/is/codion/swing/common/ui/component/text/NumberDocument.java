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
package is.codion.swing.common.ui.component.text;

import is.codion.common.reactive.observable.Observable;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.resource.MessageBundle;
import is.codion.swing.common.ui.component.text.NumberDocument.NumberParser.NumberParseResult;

import org.jspecify.annotations.Nullable;

import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.DocumentFilter;
import javax.swing.text.JTextComponent;
import javax.swing.text.PlainDocument;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.util.Objects;

import static is.codion.common.utilities.resource.MessageBundle.messageBundle;
import static java.util.Objects.requireNonNull;
import static java.util.ResourceBundle.getBundle;

/**
 * A Document implementation for numerical values
 */
class NumberDocument<T extends Number> extends PlainDocument {

	NumberDocument(NumberFormat format, Class<T> clazz) {
		this(new NumberParsingDocumentFilter<>(new NumberParser<>(format, clazz)));
	}

	protected NumberDocument(NumberParsingDocumentFilter<T> documentFilter) {
		super.setDocumentFilter(documentFilter);
	}

	/**
	 * @param filter the filter
	 * @throws UnsupportedOperationException always
	 */
	@Override
	public final void setDocumentFilter(DocumentFilter filter) {
		throw new UnsupportedOperationException("Changing the DocumentFilter of NumberDocument and its descendants is not allowed");
	}

	@Override
	public final NumberParsingDocumentFilter<T> getDocumentFilter() {
		return (NumberParsingDocumentFilter<T>) super.getDocumentFilter();
	}

	protected final NumberFormat format() {
		return ((NumberParser<T>) getDocumentFilter().parser()).format();
	}

	protected final void set(@Nullable T number) {
		if (number == null || !finite(number)) {
			// NaN and infinity, which the parser refuses, are shown as no text
			setText("");
			return;
		}
		getDocumentFilter().validateRange(number);
		setText(format().format(number));
	}

	protected final @Nullable T get() {
		try {
			return getDocumentFilter().parser().parse(getText(0, getLength())).value();
		}
		catch (BadLocationException e) {
			throw new RuntimeException(e);
		}
	}

	protected final void setText(String text) {
		try {
			if (!Objects.equals(getText(0, getLength()), text)) {
				replace(0, getLength(), text, null);
			}
		}
		catch (BadLocationException e) {
			throw new RuntimeException(e);
		}
	}

	final Observable<T> observable() {
		return getDocumentFilter().value.observable();
	}

	void setTextComponent(JTextComponent textComponent) {
		getDocumentFilter().setTextComponent(textComponent);
	}

	void setGroupingUsed(boolean groupingUsed) {
		T value = get();
		format().setGroupingUsed(groupingUsed);
		set(value);
	}

	void setDecimalSeparator(char decimalSeparator) {
		DecimalFormatSymbols symbols = ((DecimalFormat) format()).getDecimalFormatSymbols();
		if (decimalSeparator == symbols.getGroupingSeparator()) {
			symbols.setGroupingSeparator(symbols.getDecimalSeparator());
		}
		symbols.setDecimalSeparator(decimalSeparator);
		T value = get();
		((DecimalFormat) format()).setDecimalFormatSymbols(symbols);
		set(value);
	}

	void setGroupingSeparator(char groupingSeparator) {
		DecimalFormatSymbols symbols = ((DecimalFormat) format()).getDecimalFormatSymbols();
		if (groupingSeparator == symbols.getDecimalSeparator()) {
			symbols.setDecimalSeparator(symbols.getGroupingSeparator());
		}
		symbols.setGroupingSeparator(groupingSeparator);
		T value = get();
		((DecimalFormat) format()).setDecimalFormatSymbols(symbols);
		set(value);
	}

	/**
	 * Compares two numbers exactly, regardless of their types, unlike comparing their double values,
	 * which loses precision for large Long, BigInteger and BigDecimal values
	 * @param first the first number
	 * @param second the second number
	 * @return a negative integer, zero, or a positive integer as the first number is less than, equal to, or greater than the second
	 */
	static int compare(Number first, Number second) {
		if (finite(first) && finite(second)) {
			return bigDecimal(first).compareTo(bigDecimal(second));
		}

		return Double.compare(first.doubleValue(), second.doubleValue());
	}

	private static BigDecimal bigDecimal(Number number) {
		if (number instanceof BigDecimal) {
			return (BigDecimal) number;
		}
		if (number instanceof BigInteger) {
			return new BigDecimal((BigInteger) number);
		}
		if (number instanceof Double || number instanceof Float) {
			return BigDecimal.valueOf(number.doubleValue());
		}

		return BigDecimal.valueOf(number.longValue());
	}

	private static boolean finite(Number number) {
		return !(number instanceof Double || number instanceof Float) || Double.isFinite(number.doubleValue());
	}

	static class NumberParser<T extends Number> implements Parser<T> {

		private static final String MINUS_SIGN = "-";

		private final NumberFormat format;
		private final Class<T> clazz;

		protected NumberParser(NumberFormat format, Class<T> clazz) {
			this.format = requireNonNull(format);
			this.format.setRoundingMode(RoundingMode.DOWN);
			this.clazz = requireNonNull(clazz);
			if (clazz.equals(BigInteger.class) && format instanceof DecimalFormat) {
				// a Long or Double can not hold every BigInteger
				((DecimalFormat) format).setParseBigDecimal(true);
			}
		}

		@Override
		public NumberParseResult<T> parse(String text) {
			String string = withNegativePrefix(text);
			if (string.isEmpty()) {
				return new DefaultNumberParseResult<>(string, null);
			}
			if (string.equals(negativePrefix())) {
				// the start of a negative number
				return new DefaultNumberParseResult<>(string, null);
			}

			Number number = parseFormat(string);
			T parsedNumber = number == null ? null : (T) toType(clazz, number);
			if (parsedNumber != null) {
				String formattedNumber = format.format(parsedNumber);
				if (negativeZero(string, parsedNumber)) {
					// BigDecimal has no negative zero, format the Double one
					formattedNumber = format.format(-0d);
				}
				//handle trailing decimal symbol and trailing decimal zeros, within the maximum fraction digits
				if (format instanceof DecimalFormat && format.getMaximumFractionDigits() > 0) {
					String decimalSeparator =
									String.valueOf(((DecimalFormat) format).getDecimalFormatSymbols().getDecimalSeparator());
					int decimalSeparatorIndex = string.indexOf(decimalSeparator);
					// the fraction digits beyond the maximum are dropped, the trailing zeros are those of the ones kept
					String kept = decimalSeparatorIndex >= 0 && fractionDigits(string, decimalSeparator) > format.getMaximumFractionDigits() ?
									string.substring(0, decimalSeparatorIndex + 1 + format.getMaximumFractionDigits()) : string;
					if (!formattedNumber.contains(decimalSeparator) && kept.endsWith(decimalSeparator)) {
						formattedNumber += decimalSeparator;
					}
					if (decimalSeparatorIndex >= 0 && zero(kept.charAt(kept.length() - 1))) {
						formattedNumber += (formattedNumber.contains(decimalSeparator) ? "" : decimalSeparator) +
										trailingDecimalZeros(kept, decimalSeparatorIndex,
														format.getMaximumFractionDigits() - fractionDigits(formattedNumber, decimalSeparator),
														((DecimalFormat) format).getDecimalFormatSymbols().getZeroDigit());
					}
				}

				// the value of the formatted text, which may have dropped fraction digits
				return new DefaultNumberParseResult<>(formattedNumber, parseNumber(formattedNumber), true);
			}
			if (number != null) {
				// exceeds the range of the number type
				return DefaultNumberParseResult.overflow(string, number);
			}

			return new DefaultNumberParseResult<>(string, null, false);
		}

		/**
		 * @return the underlying format
		 */
		protected final NumberFormat format() {
			return format;
		}

		/**
		 * The negative prefix of some formats is a minus sign with direction marks, the minus sign alone being what is typed.
		 * @param text the text
		 * @return the text starting with the negative prefix, in case it starts with the minus sign and not the prefix
		 */
		final String withNegativePrefix(String text) {
			if (minusSignWithMarks() && !text.isEmpty() && !text.startsWith(negativePrefix())
							&& text.charAt(0) == ((DecimalFormat) format).getDecimalFormatSymbols().getMinusSign()) {
				return negativePrefix() + text.substring(1);
			}

			return text;
		}

		/**
		 * @return true if the negative prefix is a minus sign along with direction marks, which are not visible
		 */
		final boolean minusSignWithMarks() {
			String negativePrefix = negativePrefix();
			if (negativePrefix.length() < 2 || !(format instanceof DecimalFormat)) {
				return false;
			}
			char minusSign = ((DecimalFormat) format).getDecimalFormatSymbols().getMinusSign();
			boolean minus = false;
			for (int i = 0; i < negativePrefix.length(); i++) {
				if (negativePrefix.charAt(i) == minusSign) {
					minus = true;
				}
				else if (Character.getType(negativePrefix.charAt(i)) != Character.FORMAT) {
					return false;
				}
			}

			return minus;
		}

		/**
		 * @return the prefix of a negative number
		 */
		final String negativePrefix() {
			return format instanceof DecimalFormat ? ((DecimalFormat) format).getNegativePrefix() : MINUS_SIGN;
		}

		/**
		 * @param string the parsed string
		 * @param number the parsed number
		 * @return true if the string represents a negative zero, which a BigDecimal can not hold
		 */
		private boolean negativeZero(String string, T number) {
			if (number instanceof BigDecimal && ((BigDecimal) number).signum() == 0 && format instanceof DecimalFormat) {
				String negativePrefix = ((DecimalFormat) format).getNegativePrefix();

				return !negativePrefix.isEmpty() && string.startsWith(negativePrefix);
			}

			return false;
		}

		/**
		 * @param text the text to parse
		 * @return a number if the format can parse it and it fits the number type, null otherwise
		 */
		private @Nullable T parseNumber(String text) {
			Number number = parseFormat(text);

			return number == null ? null : (T) toType(clazz, number);
		}

		/**
		 * @param text the text to parse
		 * @return the number parsed by the format, null if it can not parse the text or in case of NaN, infinity or an exponent
		 */
		private @Nullable Number parseFormat(String text) {
			if (text.isEmpty() || exponent(text)) {
				return null;
			}

			ParsePosition position = new ParsePosition(0);
			Number number = format.parse(text, position);
			if (position.getIndex() != text.length() || position.getErrorIndex() != -1 || !finite(number)) {
				return null;
			}

			return number;
		}

		/**
		 * A {@link DecimalFormat} reads an exponent whatever its pattern.
		 * @param text the text to parse
		 * @return true if the number in the text, between the prefix and suffix of the format, contains the
		 * exponent separator and the format does not write a number with it
		 */
		private boolean exponent(String text) {
			if (format instanceof DecimalFormat) {
				String exponentSeparator = ((DecimalFormat) format).getDecimalFormatSymbols().getExponentSeparator();

				return number(text).contains(exponentSeparator) && !number(format.format(1)).contains(exponentSeparator);
			}

			return false;
		}

		/**
		 * @return the string without the prefix and suffix of the format
		 */
		private String number(String string) {
			int numberStart = numberStart(string);

			return string.substring(numberStart, numberEnd(string, numberStart));
		}

		/**
		 * @return the index following the prefix of the format the string starts with, if any
		 */
		private int numberStart(String string) {
			DecimalFormat decimalFormat = (DecimalFormat) format;
			int start = 0;
			for (String prefix : new String[] {decimalFormat.getPositivePrefix(), decimalFormat.getNegativePrefix()}) {
				if (prefix.length() > start && string.startsWith(prefix)) {
					start = prefix.length();
				}
			}

			return start;
		}

		/**
		 * @return the index of the suffix of the format the string ends with, if any, otherwise its length
		 */
		private int numberEnd(String string, int numberStart) {
			DecimalFormat decimalFormat = (DecimalFormat) format;
			int end = string.length();
			for (String suffix : new String[] {decimalFormat.getPositiveSuffix(), decimalFormat.getNegativeSuffix()}) {
				if (string.length() - suffix.length() >= numberStart && string.length() - suffix.length() < end && string.endsWith(suffix)) {
					end = string.length() - suffix.length();
				}
			}

			return end;
		}

		private static @Nullable Number toType(Class<? extends Number> clazz, Number number) {
			if (clazz.equals(Short.class)) {
				return toShort(number);
			}
			if (clazz.equals(Integer.class)) {
				return toInteger(number);
			}
			else if (clazz.equals(BigInteger.class)) {
				return toBigInteger(number);
			}
			else if (clazz.equals(Long.class)) {
				return toLong(number);
			}
			else if (clazz.equals(Double.class)) {
				return toDouble(number);
			}
			else if (clazz.equals(BigDecimal.class)) {
				return toBigDecimal(number);
			}

			throw new IllegalArgumentException("Unsupported type class: " + clazz);
		}

		private static @Nullable Number toShort(Number number) {
			BigInteger integer = toBigInteger(number);

			return integer == null || integer.bitLength() >= Short.SIZE ? null : integer.shortValue();
		}

		private static @Nullable Number toInteger(Number number) {
			BigInteger integer = toBigInteger(number);

			return integer == null || integer.bitLength() >= Integer.SIZE ? null : integer.intValue();
		}

		private static @Nullable Number toLong(Number number) {
			BigInteger integer = toBigInteger(number);

			return integer == null || integer.bitLength() >= Long.SIZE ? null : integer.longValue();
		}

		private static Number toDouble(Number number) {
			if (number instanceof Double) {
				return number;
			}

			return Double.valueOf(number.doubleValue());
		}

		private static Number toBigDecimal(Number number) {
			if (number instanceof BigDecimal) {
				return number;
			}

			return BigDecimal.valueOf(number.doubleValue());
		}

		/**
		 * @param number the number
		 * @return the integer part of the given number, null in case of NaN or infinity
		 */
		private static @Nullable BigInteger toBigInteger(Number number) {
			if (number instanceof BigInteger) {
				return (BigInteger) number;
			}
			if (number instanceof BigDecimal) {
				return ((BigDecimal) number).toBigInteger();
			}
			if (number instanceof Double || number instanceof Float) {
				double value = number.doubleValue();

				return Double.isNaN(value) || Double.isInfinite(value) ? null : BigDecimal.valueOf(value).toBigInteger();
			}

			return BigInteger.valueOf(number.longValue());
		}

		/**
		 * @param string the string
		 * @param decimalSeparatorIndex the index of the decimal separator in the string
		 * @param maximum the maximum number of zeros
		 * @param zeroDigit the zero of the format
		 * @return the trailing decimal zeros of the given string, at most {@code maximum}, as the format writes them
		 */
		private static String trailingDecimalZeros(String string, int decimalSeparatorIndex, int maximum, char zeroDigit) {
			StringBuilder builder = new StringBuilder();
			int index = string.length() - 1;
			char c = string.charAt(index);
			while (zero(c) && index > decimalSeparatorIndex && builder.length() < maximum) {
				builder.append(zeroDigit);
				c = string.charAt(--index);
			}

			return builder.toString();
		}

		/**
		 * @return true if the character is a zero, the one of the keyboard or of the digits of a locale, a format reading both
		 */
		private static boolean zero(char character) {
			return Character.digit(character, 10) == 0;
		}

		private static int fractionDigits(String number, String decimalSeparator) {
			int decimalSeparatorIndex = number.indexOf(decimalSeparator);

			return decimalSeparatorIndex < 0 ? 0 : number.length() - decimalSeparatorIndex - 1;
		}

		protected interface NumberParseResult<T extends Number> extends ParseResult<T> {

			/**
			 * @return the parsed number in case it exceeds the range of the number type, otherwise null
			 */
			@Nullable Number overflow();
		}

		protected static final class DefaultNumberParseResult<T extends Number>
						extends DefaultParseResult<T> implements NumberParseResult<T> {

			private final @Nullable Number overflow;

			private DefaultNumberParseResult(String text, @Nullable T value) {
				this(text, value, true);
			}

			private DefaultNumberParseResult(String text, @Nullable T value, boolean successful) {
				this(text, value, successful, null);
			}

			private DefaultNumberParseResult(String text, @Nullable T value, boolean successful, @Nullable Number overflow) {
				super(text, value, successful);
				this.overflow = overflow;
			}

			@Override
			public @Nullable Number overflow() {
				return overflow;
			}

			private static <T extends Number> DefaultNumberParseResult<T> overflow(String text, Number number) {
				return new DefaultNumberParseResult<>(text, null, false, number);
			}
		}
	}

	static final class NumberParsingDocumentFilter<T extends Number> extends ParsingDocumentFilter<T> {

		private static final MessageBundle MESSAGES =
						messageBundle(NumberParsingDocumentFilter.class, getBundle(NumberParsingDocumentFilter.class.getName()));

		private final NumberRangeValidator rangeValidator;
		private final NumberParser<T> parser;
		private final Value<T> value = Value.nullable();

		private @Nullable JTextComponent textComponent;
		private boolean lenientDecimalSeparator = true;

		NumberParsingDocumentFilter(NumberParser<T> parser) {
			super(parser);
			this.parser = parser;
			this.rangeValidator = new NumberRangeValidator(parser.clazz);
		}

		@Override
		protected String transform(String string) {
			return convertMinusSign(convertDecimalSeparator(string));
		}

		/**
		 * The format adds the grouping separators, so the text is parsed without them, a deletion leaving one last
		 * included. A string of more than one character, pasted or set, must have them where the format puts them.
		 * @throws IllegalArgumentException in case the string inserted has a grouping separator out of place
		 */
		@Override
		protected String edited(String text, int offset, int length, String string) {
			if (string.length() > 1 && grouping()) {
				validateGrouping(string);
			}

			return before(text, offset, length) + withoutGrouping(string) + after(text, offset, length);
		}

		/**
		 * @return the text before the edit as parsed, none if the edit removes the sign
		 */
		private String before(String text, int offset, int length) {
			return removesSign(text, offset, length) ? "" : withoutGrouping(text.substring(0, offset));
		}

		/**
		 * @return the text after the edit as parsed, following the sign if the edit removes it
		 */
		private String after(String text, int offset, int length) {
			int end = offset + length;
			if (removesSign(text, offset, length)) {
				end = Math.max(end, parser.negativePrefix().length());
			}

			return withoutGrouping(text.substring(end));
		}

		/**
		 * The negative prefix of some formats is a minus sign with direction marks, which are not visible.
		 * @return true if the edit removes a part of such a prefix, which is then removed as one
		 */
		private boolean removesSign(String text, int offset, int length) {
			String negativePrefix = parser.negativePrefix();

			return parser.minusSignWithMarks() && length > 0 && offset < negativePrefix.length() && text.startsWith(negativePrefix);
		}

		/**
		 * A single character edit, typing, is checked against the range widened to include zero, since
		 * a value typed one digit at a time passes through it, and rejected silently, while a longer edit,
		 * such as a paste, is checked against the range itself, throwing in case of a value outside it.
		 */
		@Override
		protected boolean validate(Parser.ParseResult<T> parseResult, boolean singleCharacter) {
			// the parse result comes from the NumberParser
			Number overflow = ((NumberParseResult<T>) parseResult).overflow();
			if (overflow != null) {
				if (singleCharacter) {
					return false;
				}
				throw rangeValidator.outsideRange(overflow);
			}
			T number = parseResult.value();
			if (number != null) {
				if (singleCharacter) {
					if (!rangeValidator.withinTypingRange(number)) {
						return false;
					}
				}
				else {
					rangeValidator.validate(number);
				}
			}
			else if (parseResult.text().equals(parser.negativePrefix()) && !rangeValidator.negativeAllowed()) {
				// a lone minus sign, when negative values are not allowed
				return false;
			}

			return super.validate(parseResult, singleCharacter);
		}

		/**
		 * Replaces the whole text with the formatted one, grouping separators included
		 */
		@Override
		protected void apply(FilterBypass filterBypass, int offset, int length, String string,
												 Parser.ParseResult<T> parseResult, @Nullable AttributeSet attributeSet) throws BadLocationException {
			Document document = filterBypass.getDocument();
			String text = document.getText(0, document.getLength());
			// as parsed
			String edited = edited(text, offset, length, string);
			int position = edited.length() - after(text, offset, length).length();
			filterBypass.replace(0, document.getLength(), parseResult.text(), attributeSet);
			value.set(parseResult.value());
			if (textComponent != null) {
				textComponent.getCaret().setDot(caretPosition(edited, position, parseResult.text()));
			}
		}

		private boolean grouping() {
			return parser.format instanceof DecimalFormat && parser.format.isGroupingUsed();
		}

		/**
		 * @return the string without the grouping separators of its number, a prefix and suffix of the format,
		 * which may contain the same character, left as they are
		 */
		private String withoutGrouping(String string) {
			if (!grouping()) {
				return string;
			}
			char groupingSeparator = ((DecimalFormat) parser.format).getDecimalFormatSymbols().getGroupingSeparator();
			if (string.indexOf(groupingSeparator) < 0) {
				return string;
			}
			int numberStart = parser.numberStart(string);
			int numberEnd = parser.numberEnd(string, numberStart);
			StringBuilder builder = new StringBuilder(string.length());
			for (int i = 0; i < string.length(); i++) {
				if (i < numberStart || i >= numberEnd || string.charAt(i) != groupingSeparator) {
					builder.append(string.charAt(i));
				}
			}

			return builder.toString();
		}

		/**
		 * @param string the string
		 * @throws IllegalArgumentException in case the number of the string has a grouping separator where the format
		 * puts none: not between a digit and a group of digits, or after the decimal separator
		 */
		private void validateGrouping(String string) {
			DecimalFormat format = (DecimalFormat) parser.format;
			char groupingSeparator = format.getDecimalFormatSymbols().getGroupingSeparator();
			int numberStart = parser.numberStart(string);
			int numberEnd = parser.numberEnd(string, numberStart);
			int decimalSeparatorIndex = string.indexOf(format.getDecimalFormatSymbols().getDecimalSeparator(), numberStart);
			for (int index = string.indexOf(groupingSeparator, numberStart); index >= 0 && index < numberEnd;
					 index = string.indexOf(groupingSeparator, index + 1)) {
				int digits = 0;
				while (index + digits + 1 < numberEnd && Character.isDigit(string.charAt(index + digits + 1))) {
					digits++;
				}
				if (index == numberStart || !Character.isDigit(string.charAt(index - 1)) || digits != format.getGroupingSize()
								|| (decimalSeparatorIndex >= 0 && index > decimalSeparatorIndex)) {
					throw new IllegalArgumentException(MESSAGES.getString("grouping_separator_misplaced") + ": " + string);
				}
			}
		}

		/**
		 * The formatted text may have gained or lost grouping separators, a leading zero or its sign, compared to the
		 * edited one, and lost fraction digits.
		 * @param edited the text as edited
		 * @param position the caret position in the edited text, after what was inserted
		 * @param formatted the text as formatted
		 * @return the caret position in the formatted text, after as many characters of the fraction part if within it,
		 * otherwise before as many digits of the integer part, and before a grouping separator rather than after it
		 */
		private int caretPosition(String edited, int position, String formatted) {
			if (!(parser.format instanceof DecimalFormat)) {
				return Math.min(position, formatted.length());
			}
			DecimalFormatSymbols symbols = ((DecimalFormat) parser.format).getDecimalFormatSymbols();
			int editedIntegerEnd = integerEnd(edited, symbols.getDecimalSeparator());
			int formattedIntegerEnd = integerEnd(formatted, symbols.getDecimalSeparator());
			if (position > editedIntegerEnd) {
				return Math.min(formattedIntegerEnd + position - editedIntegerEnd, formatted.length());
			}
			int digits = 0;
			for (int i = position; i < editedIntegerEnd; i++) {
				if (Character.isDigit(edited.charAt(i))) {
					digits++;
				}
			}
			int index = formattedIntegerEnd;
			while (index > 0) {
				char character = formatted.charAt(index - 1);
				if (Character.isDigit(character)) {
					if (digits == 0) {
						break;
					}
					digits--;
				}
				else if (character != symbols.getGroupingSeparator()) {
					// the sign
					break;
				}
				index--;
			}

			return index;
		}

		/**
		 * @return the index of the decimal separator, otherwise the index following the last digit, if any
		 */
		private static int integerEnd(String text, char decimalSeparator) {
			int index = text.indexOf(decimalSeparator);
			if (index < 0) {
				index = text.length();
				while (index > 0 && !Character.isDigit(text.charAt(index - 1))) {
					index--;
				}
				if (index == 0) {
					index = text.length();
				}
			}

			return index;
		}

		Parser<T> parser() {
			return parser;
		}

		void setMinimumValue(@Nullable Number minimumValue) {
			this.rangeValidator.minimumValue = minimumValue;
		}

		void setMaximumValue(@Nullable Number maximumValue) {
			this.rangeValidator.maximumValue = maximumValue;
		}

		void setLenientDecimalSeparator(boolean lenientDecimalSeparator) {
			this.lenientDecimalSeparator = lenientDecimalSeparator;
		}

		/**
		 * @param number the number to validate
		 * @throws IllegalArgumentException in case the number is outside the range
		 */
		void validateRange(Number number) {
			rangeValidator.validate(number);
		}

		/**
		 * Sets the text component, necessary for keeping the correct caret position when editing
		 * @param textComponent the text component
		 */
		void setTextComponent(JTextComponent textComponent) {
			this.textComponent = textComponent;
		}

		/**
		 * A number field adds the grouping separators itself, and the decimal key of a numeric keypad is a period
		 * or a comma depending on the keyboard layout, not the locale of the format. So a single period, comma or
		 * grouping separator, typed, is taken as the decimal separator.
		 */
		private String convertDecimalSeparator(String text) {
			if (lenientDecimalSeparator && text.length() == 1 && parser.format instanceof DecimalFormat) {
				DecimalFormatSymbols formatSymbols = ((DecimalFormat) parser.format).getDecimalFormatSymbols();
				char character = text.charAt(0);
				if (character == formatSymbols.getGroupingSeparator() || character == '.' || character == ',') {
					return String.valueOf(formatSymbols.getDecimalSeparator());
				}
			}

			return text;
		}

		/**
		 * Some locales use a minus sign other than the hyphen-minus found on keyboards, such as U+2212,
		 * so interpret a hyphen-minus as the minus sign of the format.
		 */
		private String convertMinusSign(String text) {
			if (parser.format instanceof DecimalFormat) {
				return text.replace('-', ((DecimalFormat) parser.format).getDecimalFormatSymbols().getMinusSign());
			}

			return text;
		}

		private static final class NumberRangeValidator {

			private final @Nullable Number typeMinimum;
			private final @Nullable Number typeMaximum;

			private @Nullable Number minimumValue;
			private @Nullable Number maximumValue;

			private NumberRangeValidator(Class<? extends Number> type) {
				this.typeMinimum = typeMinimum(type);
				this.typeMaximum = typeMaximum(type);
			}

			/**
			 * @param value the value to validate
			 * @throws IllegalArgumentException in case the value is outside the range
			 */
			private void validate(Number value) {
				Number minimum = minimum();
				if (minimum != null && compare(value, minimum) < 0) {
					throw belowMinimum(minimum);
				}
				Number maximum = maximum();
				if (maximum != null && compare(value, maximum) > 0) {
					throw aboveMaximum(maximum);
				}
			}

			/**
			 * @param value the value
			 * @return true if the value is within the range widened to include zero, which a value
			 * typed one digit at a time passes through on its way to a value within the range
			 */
			private boolean withinTypingRange(Number value) {
				Number minimum = minimum();
				Number maximum = maximum();
				if (minimum != null && compare(minimum, 0) > 0) {
					minimum = 0;
				}
				if (maximum != null && compare(maximum, 0) < 0) {
					maximum = 0;
				}

				return within(value, minimum, maximum);
			}

			private boolean negativeAllowed() {
				Number minimum = minimum();

				return minimum == null || compare(minimum, 0) < 0;
			}

			/**
			 * @param overflow a number exceeding the range of the number type
			 * @return an exception describing the bound exceeded
			 */
			private IllegalArgumentException outsideRange(Number overflow) {
				return compare(overflow, 0) < 0 ? belowMinimum(requireNonNull(minimum())) : aboveMaximum(requireNonNull(maximum()));
			}

			private static IllegalArgumentException belowMinimum(Number minimum) {
				return new IllegalArgumentException(MESSAGES.getString("value_below_minimum") + ": " + plain(minimum));
			}

			private static IllegalArgumentException aboveMaximum(Number maximum) {
				return new IllegalArgumentException(MESSAGES.getString("value_above_maximum") + ": " + plain(maximum));
			}

			/**
			 * @return the number without trailing zeros or an exponent, such as 100 for 1.0E2
			 */
			private static String plain(Number number) {
				return finite(number) ? bigDecimal(number).stripTrailingZeros().toPlainString() : number.toString();
			}

			/**
			 * @return the minimum value, the minimum of the number type in case none is specified
			 */
			private @Nullable Number minimum() {
				return minimumValue == null ? typeMinimum : minimumValue;
			}

			/**
			 * @return the maximum value, the maximum of the number type in case none is specified
			 */
			private @Nullable Number maximum() {
				return maximumValue == null ? typeMaximum : maximumValue;
			}

			private static boolean within(Number value, @Nullable Number minimum, @Nullable Number maximum) {
				return (minimum == null || compare(value, minimum) >= 0)
								&& (maximum == null || compare(value, maximum) <= 0);
			}

			private static @Nullable Number typeMinimum(Class<? extends Number> type) {
				if (type.equals(Short.class)) {
					return Short.MIN_VALUE;
				}
				if (type.equals(Integer.class)) {
					return Integer.MIN_VALUE;
				}
				if (type.equals(Long.class)) {
					return Long.MIN_VALUE;
				}

				return null;
			}

			private static @Nullable Number typeMaximum(Class<? extends Number> type) {
				if (type.equals(Short.class)) {
					return Short.MAX_VALUE;
				}
				if (type.equals(Integer.class)) {
					return Integer.MAX_VALUE;
				}
				if (type.equals(Long.class)) {
					return Long.MAX_VALUE;
				}

				return null;
			}
		}
	}

	static final class DecimalDocument<T extends Number> extends NumberDocument<T> {

		static final int MAXIMUM_FRACTION_DIGITS = 340;

		DecimalDocument(DecimalFormat format, boolean parseBigDecimal) {
			super(new NumberParsingDocumentFilter<>(new DecimalDocumentParser<>(format, parseBigDecimal)));
			if (parseBigDecimal) {
				format.setParseBigDecimal(true);
			}
		}

		void setMaximumFractionDigits(int maximumFractionDigits) {
			if (maximumFractionDigits < -1) {
				throw new IllegalArgumentException("Maximum fraction digits must be => 0, or -1 for no maximum");
			}
			format().setMaximumFractionDigits(maximumFractionDigits == -1 ? MAXIMUM_FRACTION_DIGITS : maximumFractionDigits);
			setText("");
		}

		/* Automatically adds a 0 in front of a decimal separator, when it's the first character entered or follows a leading minus sign */
		private static final class DecimalDocumentParser<T extends Number> extends NumberParser<T> {

			private DecimalDocumentParser(DecimalFormat format, boolean parseBigDecimal) {
				super(format, parseBigDecimal ? (Class<T>) BigDecimal.class : (Class<T>) Double.class);
			}

			@Override
			public NumberParseResult<T> parse(String text) {
				DecimalFormat format = (DecimalFormat) format();
				String decimalSeparator = String.valueOf(format.getDecimalFormatSymbols().getDecimalSeparator());
				// the minus sign typed standing for the negative prefix
				String string = withNegativePrefix(text);
				if (format.getMaximumFractionDigits() > 0 &&
								(string.equals(decimalSeparator) || string.equals(format.getNegativePrefix() + decimalSeparator))) {
					return super.parse(string.replace(decimalSeparator, "0" + decimalSeparator));
				}

				return super.parse(string);
			}
		}
	}
}
