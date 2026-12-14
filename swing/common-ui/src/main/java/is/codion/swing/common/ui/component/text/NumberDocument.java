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
import java.math.MathContext;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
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

	protected final DecimalFormat format() {
		return getDocumentFilter().parser.format();
	}

	/**
	 * @return the grouping separator the text is written with
	 */
	final char groupingSeparator() {
		return getDocumentFilter().parser.groupingSeparator();
	}

	/**
	 * @return true if the negative prefix of the format is a minus sign along with direction marks, which are not visible
	 */
	final boolean minusSignWithMarks() {
		return getDocumentFilter().parser.minusSignWithMarks();
	}

	/**
	 * @return the minus sign and its direction marks in case the text starts with them, otherwise an empty string
	 */
	final String signWithMarks() {
		String negativePrefix = format().getNegativePrefix();
		try {
			return minusSignWithMarks() && getText(0, getLength()).startsWith(negativePrefix) ? negativePrefix : "";
		}
		catch (BadLocationException e) {
			throw new RuntimeException(e);
		}
	}

	protected final void set(@Nullable T number) {
		if (number == null || !finite(number)) {
			// NaN and infinity, which the parser refuses, are shown as no text
			setText("");
			return;
		}
		getDocumentFilter().validateRange(number);
		setText(getDocumentFilter().parser.text(number));
	}

	protected final @Nullable T get() {
		try {
			return getDocumentFilter().parser.parse(getText(0, getLength())).value();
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
		DecimalFormatSymbols symbols = format().getDecimalFormatSymbols();
		if (decimalSeparator == symbols.getGroupingSeparator()) {
			symbols.setGroupingSeparator(symbols.getDecimalSeparator());
		}
		symbols.setDecimalSeparator(decimalSeparator);
		T value = get();
		format().setDecimalFormatSymbols(symbols);
		set(value);
	}

	void setGroupingSeparator(char groupingSeparator) {
		DecimalFormatSymbols symbols = format().getDecimalFormatSymbols();
		if (groupingSeparator == symbols.getDecimalSeparator()) {
			symbols.setDecimalSeparator(symbols.getGroupingSeparator());
		}
		symbols.setGroupingSeparator(groupingSeparator);
		T value = get();
		format().setDecimalFormatSymbols(symbols);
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

	/**
	 * Reads the text of a number field and writes it, the format giving the symbols and the settings: one pass over the
	 * text gives the sign, the integer digits and the fraction digits as typed, anything else being refused, the text
	 * then being written from those, grouped, with the prefix, suffix and digits of the format.
	 */
	static final class NumberParser<T extends Number> implements Parser<T> {

		private static final char CURRENCY_SIGN = '¤';
		private static final long ONES = 11_111_111_111L;

		private final DecimalFormat format;
		private final Class<T> clazz;
		private final boolean decimal;

		NumberParser(NumberFormat format, Class<T> clazz) {
			if (!(requireNonNull(format) instanceof DecimalFormat)) {
				throw new IllegalArgumentException("A number field requires a DecimalFormat: " + format.getClass().getName());
			}
			this.format = (DecimalFormat) format;
			this.clazz = requireNonNull(clazz);
			this.decimal = clazz.equals(Double.class) || clazz.equals(BigDecimal.class);
			if (number(this.format.format(ONES)).contains(this.format.getDecimalFormatSymbols().getExponentSeparator())) {
				throw new IllegalArgumentException("A number field does not support a scientific format: " + this.format.toPattern());
			}
		}

		/**
		 * @param text the text as edited
		 * @return the text as the field shows it along with its number, unsuccessful in case the text is not a number
		 */
		@Override
		public NumberParseResult<T> parse(String text) {
			String string = text;
			boolean negative = false;
			String positivePrefix = format.getPositivePrefix();
			String negativePrefix = format.getNegativePrefix();
			if (!negativePrefix.isEmpty() && !negativePrefix.equals(positivePrefix) && string.startsWith(negativePrefix)) {
				negative = true;
				string = string.substring(negativePrefix.length());
			}
			else {
				if (!string.isEmpty() && string.charAt(0) == format.getDecimalFormatSymbols().getMinusSign()) {
					// the minus sign alone, as typed, standing for the negative prefix and suffix
					negative = true;
					string = string.substring(1);
				}
				if (!positivePrefix.isEmpty() && string.startsWith(positivePrefix)) {
					string = string.substring(positivePrefix.length());
				}
			}
			String positiveSuffix = format.getPositiveSuffix();
			String negativeSuffix = format.getNegativeSuffix();
			int numberEnd = numberEnd(string, 0);
			if (numberEnd < string.length()) {
				if (negativePrefix.equals(positivePrefix) && !negativeSuffix.equals(positiveSuffix) && string.endsWith(negativeSuffix)) {
					// the suffix alone telling a negative number from a positive one
					negative = true;
				}
				string = string.substring(0, numberEnd);
			}
			StringBuilder integer = new StringBuilder();
			StringBuilder fraction = new StringBuilder();
			boolean separator = false;
			char decimalSeparator = decimalSeparator();
			char groupingSeparator = groupingSeparator();
			for (int i = 0; i < string.length(); i++) {
				char character = string.charAt(i);
				int digit = Character.digit(character, 10);
				if (digit >= 0) {
					(separator ? fraction : integer).append((char) ('0' + digit));
				}
				else if (character == decimalSeparator && decimal && !separator) {
					separator = true;
				}
				else if (character != groupingSeparator || !format.isGroupingUsed()) {
					// a second sign or separator, a letter, the exponent symbol among them, a grouping separator without grouping
					return new NumberParseResult<>(text, null, false, null);
				}
			}
			if (integer.length() == 0 && fraction.length() == 0 && !separator) {
				// no text, or the start of a negative number
				return new NumberParseResult<>(negative ? negativePrefix + negativeSuffix : "", null, true, null);
			}
			int maximumFractionDigits = decimal ? format.getMaximumFractionDigits() : 0;
			if (integer.length() == 0) {
				if (fraction.length() == 0 && maximumFractionDigits == 0) {
					return new NumberParseResult<>(text, null, false, null);
				}
				// a zero in front of the decimal separator
				integer.append('0');
			}
			while (integer.length() > 1 && integer.charAt(0) == '0') {
				integer.deleteCharAt(0);
			}
			if (fraction.length() > maximumFractionDigits) {
				// the fraction digits beyond the maximum are dropped
				fraction.setLength(maximumFractionDigits);
			}
			BigDecimal number = new BigDecimal((negative ? "-" : "") + integer + (fraction.length() == 0 ? "" : "." + fraction));
			if (negative && number.signum() == 0 && !decimal) {
				// an integer has no negative zero
				negative = false;
			}
			if (format.getMultiplier() != 1) {
				number = number.divide(BigDecimal.valueOf(format.getMultiplier()), MathContext.DECIMAL128);
			}
			T value = toType(number, negative);
			if (value == null) {
				// not finite, or exceeds the range of the number type
				return new NumberParseResult<>(text, null, false, decimal ? null : number);
			}

			return new NumberParseResult<>(text(negative, integer.toString(), fraction.toString(),
							separator && maximumFractionDigits > 0), value, true, null);
		}

		/**
		 * @param number the number, finite
		 * @return the text the field shows the number as, rounded to the maximum fraction digits of the format
		 * with its rounding mode, as the format rounds it, and with at least its minimum fraction digits
		 */
		String text(Number number) {
			BigDecimal shown = bigDecimal(number);
			if (format.getMultiplier() != 1) {
				shown = shown.multiply(BigDecimal.valueOf(format.getMultiplier()));
			}
			int maximumFractionDigits = decimal ? format.getMaximumFractionDigits() : 0;
			if (shown.scale() > maximumFractionDigits) {
				// a double by its exact value, as a format rounds it
				shown = (number instanceof Double && format.getMultiplier() == 1 ? new BigDecimal(number.doubleValue()) : shown)
								.setScale(maximumFractionDigits, format.getRoundingMode());
			}
			if (shown.scale() > 0) {
				shown = shown.stripTrailingZeros();
			}
			int minimumFractionDigits = decimal ? Math.min(format.getMinimumFractionDigits(), maximumFractionDigits) : 0;
			if (shown.scale() < minimumFractionDigits) {
				shown = shown.setScale(minimumFractionDigits);
			}
			// zero and less than zero: the negative zero of a double, and a negative number rounded to zero
			boolean negative = decimal && (number instanceof Double ?
							Double.compare(number.doubleValue(), 0d) < 0 : bigDecimal(number).signum() < 0) || shown.signum() < 0;
			String plain = shown.abs().toPlainString();
			int separator = plain.indexOf('.');

			return text(negative, separator < 0 ? plain : plain.substring(0, separator),
							separator < 0 ? "" : plain.substring(separator + 1), separator >= 0);
		}

		/**
		 * @return the format, the source of the symbols and settings
		 */
		DecimalFormat format() {
			return format;
		}

		/**
		 * @return the decimal separator, the monetary one for a currency format
		 */
		char decimalSeparator() {
			DecimalFormatSymbols symbols = format.getDecimalFormatSymbols();

			return currency() ? symbols.getMonetaryDecimalSeparator() : symbols.getDecimalSeparator();
		}

		/**
		 * @return the grouping separator, the one a currency format writes for a currency format, which may be another
		 */
		char groupingSeparator() {
			DecimalFormatSymbols symbols = format.getDecimalFormatSymbols();
			if (currency() && format.isGroupingUsed()) {
				char one = (char) (symbols.getZeroDigit() + 1);
				String ones = number(format.format(ONES));
				for (int i = 0; i < ones.length(); i++) {
					if (ones.charAt(i) != one) {
						return ones.charAt(i);
					}
				}
			}

			return symbols.getGroupingSeparator();
		}

		/**
		 * @return true if the negative prefix is a minus sign along with direction marks, which are not visible
		 */
		boolean minusSignWithMarks() {
			String negativePrefix = format.getNegativePrefix();
			if (negativePrefix.length() < 2) {
				return false;
			}
			char minusSign = format.getDecimalFormatSymbols().getMinusSign();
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
		 * @return the index following the prefix of the format the string starts with, if any
		 */
		int numberStart(String string) {
			int start = 0;
			for (String prefix : new String[] {format.getPositivePrefix(), format.getNegativePrefix()}) {
				if (prefix.length() > start && string.startsWith(prefix)) {
					start = prefix.length();
				}
			}

			return start;
		}

		/**
		 * @return the index of the suffix of the format the string ends with, if any, otherwise its length
		 */
		int numberEnd(String string, int numberStart) {
			int end = string.length();
			for (String suffix : new String[] {format.getPositiveSuffix(), format.getNegativeSuffix()}) {
				if (string.length() - suffix.length() >= numberStart && string.length() - suffix.length() < end && string.endsWith(suffix)) {
					end = string.length() - suffix.length();
				}
			}

			return end;
		}

		/**
		 * @return the string without the prefix and suffix of the format
		 */
		private String number(String string) {
			int numberStart = numberStart(string);

			return string.substring(numberStart, numberEnd(string, numberStart));
		}

		private boolean currency() {
			return format.toPattern().indexOf(CURRENCY_SIGN) >= 0;
		}

		/**
		 * @param negative true if the number is negative, a negative zero included
		 * @param integer the integer digits, without leading zeros
		 * @param fraction the fraction digits
		 * @param separator true if the decimal separator is shown
		 * @return the text: the prefix, the integer digits, at least as many as the minimum of the format and grouped,
		 * the decimal separator, the fraction digits and the suffix, the digits being those of the format
		 */
		private String text(boolean negative, String integer, String fraction, boolean separator) {
			DecimalFormatSymbols symbols = format.getDecimalFormatSymbols();
			char zeroDigit = symbols.getZeroDigit();
			StringBuilder builder = new StringBuilder(negative ? format.getNegativePrefix() : format.getPositivePrefix());
			int integerDigits = Math.max(integer.length(), format.getMinimumIntegerDigits());
			int groupingSize = format.isGroupingUsed() ? format.getGroupingSize() : 0;
			char groupingSeparator = groupingSize > 0 ? groupingSeparator() : 0;
			for (int i = 0; i < integerDigits; i++) {
				if (i > 0 && groupingSize > 0 && (integerDigits - i) % groupingSize == 0) {
					builder.append(groupingSeparator);
				}
				int index = i - (integerDigits - integer.length());
				builder.append((char) (zeroDigit + (index < 0 ? 0 : integer.charAt(index) - '0')));
			}
			if (separator) {
				builder.append(decimalSeparator());
				for (int i = 0; i < fraction.length(); i++) {
					builder.append((char) (zeroDigit + fraction.charAt(i) - '0'));
				}
			}

			return builder.append(negative ? format.getNegativeSuffix() : format.getPositiveSuffix()).toString();
		}

		/**
		 * @param number the number the text shows
		 * @param negative true if the text shows a negative number, a negative zero included
		 * @return the number as the type of the field, null if it is not finite or exceeds the range of the type
		 */
		private @Nullable T toType(BigDecimal number, boolean negative) {
			if (clazz.equals(BigDecimal.class)) {
				return (T) number;
			}
			if (clazz.equals(Double.class)) {
				double value = number.doubleValue();
				if (Double.isInfinite(value)) {
					return null;
				}

				return (T) Double.valueOf(negative && value == 0d ? -0d : value);
			}
			BigInteger integer = number.toBigInteger();
			if (clazz.equals(BigInteger.class)) {
				return (T) integer;
			}
			if (clazz.equals(Long.class)) {
				return integer.bitLength() >= Long.SIZE ? null : (T) Long.valueOf(integer.longValue());
			}
			if (clazz.equals(Integer.class)) {
				return integer.bitLength() >= Integer.SIZE ? null : (T) Integer.valueOf(integer.intValue());
			}
			if (clazz.equals(Short.class)) {
				return integer.bitLength() >= Short.SIZE ? null : (T) Short.valueOf(integer.shortValue());
			}

			throw new IllegalArgumentException("Unsupported type class: " + clazz);
		}

		static final class NumberParseResult<T extends Number> extends DefaultParseResult<T> {

			private final @Nullable Number overflow;

			private NumberParseResult(String text, @Nullable T value, boolean successful, @Nullable Number overflow) {
				super(text, value, successful);
				this.overflow = overflow;
			}

			/**
			 * @return the number in case it exceeds the range of the number type, otherwise null
			 */
			@Nullable Number overflow() {
				return overflow;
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
		 * The grouping separators are written by the field, so the text is read without them, a deletion leaving one last
		 * included. A string of more than one character, pasted or set, must have them where the field puts them.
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
				end = Math.max(end, parser.format().getNegativePrefix().length());
			}

			return withoutGrouping(text.substring(end));
		}

		/**
		 * The negative prefix of some formats is a minus sign with direction marks, which are not visible.
		 * @return true if the edit removes a part of such a prefix, which is then removed as one
		 */
		private boolean removesSign(String text, int offset, int length) {
			String negativePrefix = parser.format().getNegativePrefix();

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
			else if (!parseResult.text().isEmpty() && !rangeValidator.negativeAllowed()) {
				// the start of a negative number, a lone minus sign, when negative values are not allowed
				return false;
			}

			return super.validate(parseResult, singleCharacter);
		}

		/**
		 * Replaces the whole text with the one written from what was read, grouping separators included
		 */
		@Override
		protected void apply(FilterBypass filterBypass, int offset, int length, String string,
												 Parser.ParseResult<T> parseResult, @Nullable AttributeSet attributeSet) throws BadLocationException {
			Document document = filterBypass.getDocument();
			String text = document.getText(0, document.getLength());
			// as read
			String edited = edited(text, offset, length, string);
			int position = edited.length() - after(text, offset, length).length();
			filterBypass.replace(0, document.getLength(), parseResult.text(), attributeSet);
			value.set(parseResult.value());
			if (textComponent != null) {
				textComponent.getCaret().setDot(caretPosition(edited, position, parseResult.text()));
			}
		}

		private boolean grouping() {
			return parser.format().isGroupingUsed();
		}

		/**
		 * @return the string without the grouping separators of its number, a prefix and suffix of the format,
		 * which may contain the same character, left as they are
		 */
		private String withoutGrouping(String string) {
			if (!grouping()) {
				return string;
			}
			char groupingSeparator = parser.groupingSeparator();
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
			DecimalFormat format = parser.format();
			char groupingSeparator = parser.groupingSeparator();
			int numberStart = parser.numberStart(string);
			int numberEnd = parser.numberEnd(string, numberStart);
			int decimalSeparatorIndex = string.indexOf(parser.decimalSeparator(), numberStart);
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
		 * The text written may have gained or lost grouping separators, a leading zero, its sign, a prefix or a suffix,
		 * compared to the edited one, and lost fraction digits.
		 * @param edited the text as edited
		 * @param position the caret position in the edited text, after what was inserted
		 * @param written the text as written
		 * @return the caret position in the text written, after as many characters of the fraction part if within it,
		 * otherwise before as many digits of the integer part, and before a grouping separator rather than after it
		 */
		private int caretPosition(String edited, int position, String written) {
			int editedIntegerEnd = integerEnd(edited);
			int writtenIntegerEnd = integerEnd(written);
			if (position > editedIntegerEnd) {
				return Math.min(writtenIntegerEnd + position - editedIntegerEnd, parser.numberEnd(written, parser.numberStart(written)));
			}
			int digits = 0;
			for (int i = position; i < editedIntegerEnd; i++) {
				if (Character.isDigit(edited.charAt(i))) {
					digits++;
				}
			}
			char groupingSeparator = parser.groupingSeparator();
			int index = writtenIntegerEnd;
			while (index > 0) {
				char character = written.charAt(index - 1);
				if (Character.isDigit(character)) {
					if (digits == 0) {
						break;
					}
					digits--;
				}
				else if (character != groupingSeparator) {
					// the sign or a prefix
					break;
				}
				index--;
			}

			return index;
		}

		/**
		 * @return the index of the decimal separator, otherwise the index following the number, where a suffix starts, if any
		 */
		private int integerEnd(String text) {
			int numberStart = parser.numberStart(text);
			int numberEnd = parser.numberEnd(text, numberStart);
			int index = text.indexOf(parser.decimalSeparator(), numberStart);

			return index < 0 || index >= numberEnd ? numberEnd : index;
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
			if (lenientDecimalSeparator && text.length() == 1) {
				char character = text.charAt(0);
				if (character == parser.groupingSeparator() || character == '.' || character == ',') {
					return String.valueOf(parser.decimalSeparator());
				}
			}

			return text;
		}

		/**
		 * Some locales use a minus sign other than the hyphen-minus found on keyboards, such as U+2212,
		 * so interpret a hyphen-minus as the minus sign of the format.
		 */
		private String convertMinusSign(String text) {
			return text.replace('-', parser.format().getDecimalFormatSymbols().getMinusSign());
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

		DecimalDocument(DecimalFormat format, boolean bigDecimal) {
			super(new NumberParsingDocumentFilter<>(new NumberParser<>(format,
							bigDecimal ? (Class<T>) BigDecimal.class : (Class<T>) Double.class)));
		}

		void setMaximumFractionDigits(int maximumFractionDigits) {
			if (maximumFractionDigits < -1) {
				throw new IllegalArgumentException("Maximum fraction digits must be => 0, or -1 for no maximum");
			}
			format().setMaximumFractionDigits(maximumFractionDigits == -1 ? MAXIMUM_FRACTION_DIGITS : maximumFractionDigits);
			setText("");
		}
	}
}
