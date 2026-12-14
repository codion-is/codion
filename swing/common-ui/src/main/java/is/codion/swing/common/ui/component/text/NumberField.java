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
 * Copyright (c) 2015 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.common.ui.component.text;

import is.codion.common.reactive.observable.Observable;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.swing.common.ui.component.text.NumberDocument.DecimalDocument;
import is.codion.swing.common.ui.component.text.NumberDocument.NumberParsingDocumentFilter;
import is.codion.swing.common.ui.component.value.ComponentValue;

import org.jspecify.annotations.Nullable;

import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.JTextComponent;
import javax.swing.text.NavigationFilter;
import javax.swing.text.Position;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.text.DecimalFormat;
import java.text.Format;
import java.text.NumberFormat;
import java.util.Optional;

import static is.codion.common.utilities.Configuration.booleanValue;
import static java.awt.event.KeyEvent.VK_BACK_SPACE;
import static java.awt.event.KeyEvent.VK_DELETE;
import static java.util.Objects.requireNonNull;

/**
 * A text field for numbers.
 * Use {@link #builder()} for {@link Builder} instances.
 * <p>The field reads and writes its text itself, a {@link DecimalFormat} given to the builder supplying the symbols
 * and the settings: whether and how the digits are grouped, the separators, the digits, the minimum integer digits,
 * the maximum fraction digits, the prefix and suffix of a positive and a negative number, a percent or a currency
 * sign among them, and the multiplier of a percent format. The prefix and suffix are written by the field, as the
 * grouping separators are, a minus sign typed in front making the number negative whatever the format writes.
 * <p>A number set is rounded to the maximum fraction digits with the rounding mode of the format, as the format
 * rounds it, and shown with at least its minimum fraction digits. A number being typed is shown as typed, with
 * the fraction digits beyond the maximum dropped.
 * <p>A scientific format, and a format which is not a {@link DecimalFormat}, is refused when the field is built.
 * <p>A text pasted is read with the separators of the format, so a decimal with exactly three fraction digits from
 * a source using the other separators can not be told from a grouped number, {@code 1.234} being 1234 where a
 * period groups.
 * @param <T> the Number type
 */
public final class NumberField<T extends Number> extends HintTextField {

	/**
	 * Specifies whether NumberFields take a period, a comma or the grouping separator as the decimal
	 * separator when typed. The decimal key of a numeric keypad is a period or a comma depending on the keyboard
	 * layout, this makes it the decimal separator whatever the locale of the format. A text pasted is not converted.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	public static final PropertyValue<Boolean> LENIENT_DECIMAL_SEPARATOR =
					booleanValue(NumberField.class.getName() + ".lenientDecimalSeparator", true);

	/**
	 * Specifies whether NumberFields give error feedback when a character typed is not taken: one refused, a letter
	 * or a digit taking the number outside the range, or one which leaves the text as it was, a decimal separator in
	 * a field without fraction digits or a fraction digit beyond the maximum, {@code 12.5} typed then being 125.
	 * A text pasted which is refused without an exception gives it as well. The feedback is that of the look and feel,
	 * a beep by default, see {@link javax.swing.LookAndFeel#provideErrorFeedback(java.awt.Component)}.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	public static final PropertyValue<Boolean> ERROR_FEEDBACK =
					booleanValue(NumberField.class.getName() + ".errorFeedback", true);

	private NumberField(AbstractNumberFieldBuilder<T> builder) {
		super(builder.createDocument());
		NumberDocument<T> document = document();
		document.setTextComponent(this);
		NumberParsingDocumentFilter<T> documentFilter = document.getDocumentFilter();
		documentFilter.setMinimumValue(builder.minimum);
		documentFilter.setMaximumValue(builder.maximum);
		documentFilter.setLenientDecimalSeparator(builder.lenientDecimalSeparator);
		documentFilter.setErrorFeedback(builder.errorFeedback);
		addKeyListener(new GroupingSkipAdapter());
		if (document.minusSignWithMarks()) {
			setNavigationFilter(new SignNavigationFilter());
		}
		if (builder.grouping != null) {
			document.setGroupingUsed(builder.grouping);
		}
		if (builder.groupingSeparator != 0) {
			document.setGroupingSeparator(builder.groupingSeparator);
		}
		if (document instanceof DecimalDocument) {
			if (builder.fractionDigits != -1) {
				((DecimalDocument<?>) document).setMaximumFractionDigits(builder.fractionDigits);
			}
			if (builder.decimalSeparator != 0) {
				document.setDecimalSeparator(builder.decimalSeparator);
			}
		}
	}

	@Override
	public void setDocument(Document doc) {
		if (getDocument() instanceof NumberDocument) {
			throw new UnsupportedOperationException("NumberField document can not be set");
		}
		super.setDocument(doc);
	}

	/**
	 * @return the value currently being displayed or an empty Optional in case of null
	 */
	public Optional<T> optional() {
		return document().observable().optional();
	}

	/**
	 * Sets the number, a Double which is not a number or is infinite being shown as no text, as null is.
	 * @param number the number to set
	 * @throws IllegalArgumentException in case the number is outside the range
	 * @see Builder#range(Number, Number)
	 */
	public void set(@Nullable T number) {
		document().set(number);
	}

	/**
	 * @return the number
	 */
	public @Nullable T get() {
		return document().get();
	}

	/**
	 * @return an {@link Observable} based on the number
	 */
	public Observable<T> observable() {
		return document().observable();
	}

	/**
	 * @return a {@link Builder.NumberTypeStep}
	 */
	public static Builder.NumberTypeStep builder() {
		return AbstractNumberFieldBuilder.VALUE_CLASS;
	}

	/**
	 * Can't override getDocument() with type cast since it's called before setting the document with a class cast exception.
	 * @return the typed document.
	 */
	NumberDocument<T> document() {
		return (NumberDocument<T>) super.getDocument();
	}

	/**
	 * Builds a NumberField
	 * @param <T> the value type
	 */
	public interface Builder<T extends Number> extends TextFieldBuilder<NumberField<T>, T, Builder<T>> {

		/**
		 * Provides a {@link Builder}
		 */
		interface NumberTypeStep {

			/**
			 * @param type the number type class
			 * @param <T> the value type
			 * @return a {@link Builder}
			 */
			<T extends Number> Builder<T> type(Class<T> type);
		}

		/**
		 * Specifies whether the {@link ComponentValue} created by this builder is nullable, default true.
		 * Note that setting this to false does not prevent the field from containing no value.
		 * @param nullable if false then the {@link ComponentValue} returns 0 when the field contains no value
		 * @return this builder instance
		 */
		Builder<T> nullable(boolean nullable);

		/**
		 * <p>Specifies the range of valid values, a Short, Integer or Long based field is always limited
		 * to the range of its type.
		 * <p>Typing is rejected silently when it results in a value outside the range, while a longer edit,
		 * such as a paste, or setting a value outside the range throws {@link IllegalArgumentException}.
		 * <p>Note that a value is typed one digit at a time, starting from zero, so a typed value may be
		 * between zero and the range, such as 5 on the way to 50 in a field with the range 10 to 100.
		 * @param minimum the minimum value
		 * @param maximum the maximum value
		 * @return this builder instance
		 */
		Builder<T> range(@Nullable Number minimum, @Nullable Number maximum);

		/**
		 * @param minimum the minimum numerical value
		 * @return this builder instance
		 * @see #range(Number, Number)
		 */
		Builder<T> minimum(@Nullable Number minimum);

		/**
		 * @param maximum the maximum numerical value
		 * @return this builder instance
		 * @see #range(Number, Number)
		 */
		Builder<T> maximum(@Nullable Number maximum);

		/**
		 * @param groupingSeparator the grouping separator
		 * @return this builder instance
		 */
		Builder<T> groupingSeparator(char groupingSeparator);

		/**
		 * Note that this is overridden by {@link #format(java.text.Format)}.
		 * @param grouping true if grouping should be used
		 * @return this builder instance
		 * @see NumberFormat#setGroupingUsed(boolean)
		 */
		Builder<T> grouping(boolean grouping);

		/**
		 * @param fractionDigits the maximum fraction digits
		 * @return this builder instance
		 */
		Builder<T> fractionDigits(int fractionDigits);

		/**
		 * Set the decimal separator for this field
		 * @param decimalSeparator the decimal separator
		 * @return this builder instance
		 * @throws IllegalArgumentException in case the decimal separator is the same as the grouping separator
		 */
		Builder<T> decimalSeparator(char decimalSeparator);

		/**
		 * Specifies whether the number field takes a period, a comma or the grouping separator as the decimal
		 * separator when typed. The decimal key of a numeric keypad is a period or a comma depending on the keyboard
		 * layout, this makes it the decimal separator whatever the locale of the format. A text pasted is not converted.
		 * @param lenientDecimalSeparator true if a period, a comma or the grouping separator should be
		 * taken as the decimal separator when typed
		 * @return this builder instance
		 * @see #LENIENT_DECIMAL_SEPARATOR
		 */
		Builder<T> lenientDecimalSeparator(boolean lenientDecimalSeparator);

		/**
		 * Specifies whether the number field gives error feedback when a character typed is not taken, one refused
		 * or one which leaves the text as it was, or a text pasted is refused without an exception. The feedback is
		 * that of the look and feel, a beep by default.
		 * @param errorFeedback true if error feedback should be given
		 * @return this builder instance
		 * @see #ERROR_FEEDBACK
		 * @see javax.swing.LookAndFeel#provideErrorFeedback(java.awt.Component)
		 */
		Builder<T> errorFeedback(boolean errorFeedback);
	}

	private final class GroupingSkipAdapter extends KeyAdapter {
		@Override
		public void keyReleased(KeyEvent e) {
			switch (e.getKeyCode()) {
				case VK_BACK_SPACE:
					skipGroupingSeparator(false);
					break;
				case VK_DELETE:
					skipGroupingSeparator(true);
					break;
				default:
					break;
			}
		}

		private void skipGroupingSeparator(boolean forward) {
			NumberDocument<?> numberDocument = document();
			char groupingSeparator = numberDocument.groupingSeparator();
			try {
				int caretPosition = getCaretPosition();
				if (forward && caretPosition < getDocument().getLength() - 1) {
					char afterCaret = numberDocument.getText(caretPosition, 1).charAt(0);
					if (groupingSeparator == afterCaret) {
						setCaretPosition(caretPosition + 1);
					}
				}
				else if (!forward && caretPosition > 0) {
					char beforeCaret = numberDocument.getText(caretPosition - 1, 1).charAt(0);
					if (groupingSeparator == beforeCaret) {
						setCaretPosition(caretPosition - 1);
					}
				}
			}
			catch (BadLocationException ignored) {/*Not happening*/}
		}
	}

	/**
	 * The minus sign of some formats has direction marks, which have no width, so that the caret has places among
	 * them where it does not seem to move and a digit typed is refused. Keeps the caret before or after them.
	 */
	private final class SignNavigationFilter extends NavigationFilter {

		@Override
		public void setDot(FilterBypass filterBypass, int dot, Position.Bias bias) {
			filterBypass.setDot(outsideSign(dot), bias);
		}

		@Override
		public void moveDot(FilterBypass filterBypass, int dot, Position.Bias bias) {
			filterBypass.moveDot(outsideSign(dot), bias);
		}

		@Override
		public int getNextVisualPositionFrom(JTextComponent text, int position, Position.Bias bias, int direction,
																				 Position.Bias[] biasReturn) throws BadLocationException {
			int next = super.getNextVisualPositionFrom(text, position, bias, direction, biasReturn);
			int signLength = document().signWithMarks().length();
			if (next > 0 && next < signLength) {
				// an arrow key steps over the sign and its marks, whichever way it goes
				return next < position ? 0 : signLength;
			}

			return next;
		}

		/**
		 * @return the position, or the one following the sign and its marks in case it is among them
		 * and after the minus sign, the one before them in case it is before it
		 */
		private int outsideSign(int position) {
			String sign = document().signWithMarks();
			if (position <= 0 || position >= sign.length()) {
				return position;
			}

			return position > sign.indexOf(document().format().getDecimalFormatSymbols().getMinusSign()) ? sign.length() : 0;
		}
	}

	private static final class DefaultNumberTypeStep implements Builder.NumberTypeStep {

		@Override
		public <T extends Number> Builder<T> type(Class<T> type) {
			requireNonNull(type);
			if (type.equals(Short.class)) {
				return (Builder<T>) new DefaultShortFieldBuilder();
			}
			if (type.equals(Integer.class)) {
				return (Builder<T>) new DefaultIntegerFieldBuilder();
			}
			if (type.equals(BigInteger.class)) {
				return (Builder<T>) new DefaultBigIntegerFieldBuilder();
			}
			if (type.equals(Long.class)) {
				return (Builder<T>) new DefaultLongFieldBuilder();
			}
			if (type.equals(Double.class)) {
				return (Builder<T>) new DefaultDoubleFieldBuilder();
			}
			if (type.equals(BigDecimal.class)) {
				return (Builder<T>) new DefaultBigDecimalFieldBuilder();
			}

			throw new IllegalArgumentException("Unsupported number type: " + type);
		}
	}

	private abstract static class AbstractNumberFieldBuilder<T extends Number>
					extends DefaultTextFieldBuilder<NumberField<T>, T, Builder<T>> implements Builder<T> {

		private static final NumberTypeStep VALUE_CLASS = new DefaultNumberTypeStep();

		protected boolean nullable = true;

		private @Nullable Number maximum;
		private @Nullable Number minimum;
		private char groupingSeparator = 0;
		private @Nullable Boolean grouping;
		private char decimalSeparator = 0;
		private int fractionDigits = -1;
		private boolean lenientDecimalSeparator = LENIENT_DECIMAL_SEPARATOR.getOrThrow();
		private boolean errorFeedback = ERROR_FEEDBACK.getOrThrow();

		protected AbstractNumberFieldBuilder(Class<T> type) {
			super(type);
		}

		@Override
		public final Builder<T> maximumLength(int maximumLength) {
			throw new UnsupportedOperationException("NumberField uses numerical ranges, not text length to restrict its input");
		}

		@Override
		public final Builder<T> nullable(boolean nullable) {
			this.nullable = nullable;
			return this;
		}

		@Override
		public final Builder<T> range(@Nullable Number minimum, @Nullable Number maximum) {
			if (minimum != null && maximum != null && NumberDocument.compare(minimum, maximum) > 0) {
				throw new IllegalArgumentException("minimum can't be greater than maximum");
			}
			this.minimum = minimum;
			this.maximum = maximum;
			return this;
		}

		@Override
		public final Builder<T> minimum(@Nullable Number minimum) {
			if (maximum != null && minimum != null && NumberDocument.compare(minimum, maximum) > 0) {
				throw new IllegalArgumentException("minimum can't be greater than maximum");
			}
			this.minimum = minimum;
			return this;
		}

		@Override
		public final Builder<T> maximum(@Nullable Number maximum) {
			if (maximum != null && minimum != null && NumberDocument.compare(maximum, minimum) < 0) {
				throw new IllegalArgumentException("maximum can't be less than minimum");
			}
			this.maximum = maximum;
			return this;
		}

		@Override
		public final Builder<T> groupingSeparator(char groupingSeparator) {
			if (groupingSeparator == decimalSeparator) {
				throw new IllegalArgumentException("Grouping separator must not be the same as decimal separator");
			}
			this.groupingSeparator = groupingSeparator;
			return this;
		}

		@Override
		public final Builder<T> grouping(boolean grouping) {
			this.grouping = grouping;
			return this;
		}

		@Override
		public final Builder<T> fractionDigits(int fractionDigits) {
			this.fractionDigits = fractionDigits;
			return this;
		}

		@Override
		public final Builder<T> decimalSeparator(char decimalSeparator) {
			if (decimalSeparator == groupingSeparator) {
				throw new IllegalArgumentException("Decimal separator must not be the same as grouping separator");
			}
			this.decimalSeparator = decimalSeparator;
			return this;
		}

		@Override
		public final Builder<T> lenientDecimalSeparator(boolean lenientDecimalSeparator) {
			this.lenientDecimalSeparator = lenientDecimalSeparator;
			return this;
		}

		@Override
		public final Builder<T> errorFeedback(boolean errorFeedback) {
			this.errorFeedback = errorFeedback;
			return this;
		}

		@Override
		protected final NumberField<T> createTextField() {
			return new NumberField<>(this);
		}

		protected abstract NumberDocument<T> createDocument();

		protected final NumberFormat initializeFormat(NumberFormat defaultFormat) {
			Format given = format();
			if (given != null) {
				if (!(given instanceof DecimalFormat)) {
					throw new IllegalArgumentException("A number field requires a DecimalFormat: " + given.getClass().getName());
				}
				NumberFormat format = (NumberFormat) given;
				NumberFormat cloned = (NumberFormat) format.clone();
				cloned.setGroupingUsed(format.isGroupingUsed());
				cloned.setMaximumIntegerDigits(format.getMaximumIntegerDigits());
				cloned.setMaximumFractionDigits(format.getMaximumFractionDigits());
				cloned.setMinimumFractionDigits(format.getMinimumFractionDigits());
				cloned.setRoundingMode(format.getRoundingMode());
				cloned.setCurrency(format.getCurrency());
				cloned.setParseIntegerOnly(format.isParseIntegerOnly());

				return cloned;
			}

			return defaultFormat;
		}
	}

	private static NumberFormat nonGroupingIntegerFormat() {
		NumberFormat format = NumberFormat.getIntegerInstance();
		format.setGroupingUsed(false);

		return format;
	}

	private static DecimalFormat decimalFormat() {
		DecimalFormat decimalFormat = new DecimalFormat();
		decimalFormat.setMaximumFractionDigits(DecimalDocument.MAXIMUM_FRACTION_DIGITS);

		return decimalFormat;
	}

	private static final class DefaultBigIntegerFieldBuilder extends AbstractNumberFieldBuilder<BigInteger> {

		private DefaultBigIntegerFieldBuilder() {
			super(BigInteger.class);
		}

		@Override
		protected NumberDocument<BigInteger> createDocument() {
			return new NumberDocument<>(initializeFormat(nonGroupingIntegerFormat()), BigInteger.class);
		}

		@Override
		protected ComponentValue<NumberField<BigInteger>, BigInteger> createValue(NumberField<BigInteger> component) {
			return new BigIntegerFieldValue(component, nullable);
		}
	}

	private static final class DefaultBigDecimalFieldBuilder extends AbstractNumberFieldBuilder<BigDecimal> {

		private DefaultBigDecimalFieldBuilder() {
			super(BigDecimal.class);
		}

		@Override
		protected NumberDocument<BigDecimal> createDocument() {
			return new DecimalDocument<>((DecimalFormat) initializeFormat(decimalFormat()), true);
		}

		@Override
		protected ComponentValue<NumberField<BigDecimal>, BigDecimal> createValue(NumberField<BigDecimal> component) {
			return new BigDecimalFieldValue(component, nullable);
		}
	}

	private static final class DefaultDoubleFieldBuilder extends AbstractNumberFieldBuilder<Double> {

		private DefaultDoubleFieldBuilder() {
			super(Double.class);
		}

		@Override
		protected NumberDocument<Double> createDocument() {
			return new DecimalDocument<>((DecimalFormat) initializeFormat(decimalFormat()), false);
		}

		@Override
		protected ComponentValue<NumberField<Double>, Double> createValue(NumberField<Double> component) {
			return new DoubleFieldValue(component, nullable);
		}
	}

	private static final class DefaultShortFieldBuilder extends AbstractNumberFieldBuilder<Short> {

		private DefaultShortFieldBuilder() {
			super(Short.class);
		}

		@Override
		protected NumberDocument<Short> createDocument() {
			return new NumberDocument<>(initializeFormat(nonGroupingIntegerFormat()), Short.class);
		}

		@Override
		protected ComponentValue<NumberField<Short>, Short> createValue(NumberField<Short> component) {
			return new ShortFieldValue(component, nullable);
		}
	}

	private static final class DefaultIntegerFieldBuilder extends AbstractNumberFieldBuilder<Integer> {

		private DefaultIntegerFieldBuilder() {
			super(Integer.class);
		}

		@Override
		protected NumberDocument<Integer> createDocument() {
			return new NumberDocument<>(initializeFormat(nonGroupingIntegerFormat()), Integer.class);
		}

		@Override
		protected ComponentValue<NumberField<Integer>, Integer> createValue(NumberField<Integer> component) {
			return new IntegerFieldValue(component, nullable);
		}
	}

	private static final class DefaultLongFieldBuilder extends AbstractNumberFieldBuilder<Long> {

		private DefaultLongFieldBuilder() {
			super(Long.class);
		}

		@Override
		protected NumberDocument<Long> createDocument() {
			return new NumberDocument<>(initializeFormat(nonGroupingIntegerFormat()), Long.class);
		}

		@Override
		protected ComponentValue<NumberField<Long>, Long> createValue(NumberField<Long> component) {
			return new LongFieldValue(component, nullable);
		}
	}

	private static final class ShortFieldValue extends AbstractTextComponentValue<NumberField<Short>, Short> {

		private ShortFieldValue(NumberField<Short> shortField, boolean nullable) {
			super(shortField, nullable ? null : (short) 0);
		}

		@Override
		protected Short getComponentValue() {
			Number number = component().get();
			if (number == null) {
				return isNullable() ? null : (short) 0;
			}

			return number.shortValue();
		}

		@Override
		protected void setComponentValue(Short value) {
			component().set(value);
		}
	}

	private static final class DoubleFieldValue extends AbstractTextComponentValue<NumberField<Double>, Double> {

		private DoubleFieldValue(NumberField<Double> doubleField, boolean nullable) {
			super(doubleField, nullable ? null : 0d);
		}

		@Override
		protected Double getComponentValue() {
			Number number = component().get();
			if (number == null) {
				return isNullable() ? null : 0d;
			}

			return number.doubleValue();
		}

		@Override
		protected void setComponentValue(Double value) {
			component().set(value);
		}
	}

	private static final class IntegerFieldValue extends AbstractTextComponentValue<NumberField<Integer>, Integer> {

		private IntegerFieldValue(NumberField<Integer> integerField, boolean nullable) {
			super(integerField, nullable ? null : 0);
		}

		@Override
		protected Integer getComponentValue() {
			Number number = component().get();
			if (number == null) {
				return isNullable() ? null : 0;
			}

			return number.intValue();
		}

		@Override
		protected void setComponentValue(Integer value) {
			component().set(value);
		}
	}

	private static final class BigIntegerFieldValue extends AbstractTextComponentValue<NumberField<BigInteger>, BigInteger> {

		private BigIntegerFieldValue(NumberField<BigInteger> integerField, boolean nullable) {
			super(integerField, nullable ? null : BigInteger.ZERO);
		}

		@Override
		protected BigInteger getComponentValue() {
			BigInteger number = component().get();
			if (number == null) {
				return isNullable() ? null : BigInteger.ZERO;
			}

			return number;
		}

		@Override
		protected void setComponentValue(BigInteger value) {
			component().set(value);
		}
	}

	private static final class LongFieldValue extends AbstractTextComponentValue<NumberField<Long>, Long> {

		private LongFieldValue(NumberField<Long> longField, boolean nullable) {
			super(longField, nullable ? null : 0L);
		}

		@Override
		protected Long getComponentValue() {
			Number number = component().get();
			if (number == null) {
				return isNullable() ? null : 0L;
			}

			return number.longValue();
		}

		@Override
		protected void setComponentValue(Long value) {
			component().set(value);
		}
	}

	private static final class BigDecimalFieldValue extends AbstractTextComponentValue<NumberField<BigDecimal>, BigDecimal> {

		private BigDecimalFieldValue(NumberField<BigDecimal> doubleField, boolean nullable) {
			super(doubleField, nullable ? null : BigDecimal.ZERO);
		}

		@Override
		protected BigDecimal getComponentValue() {
			BigDecimal number = component().get();
			if (number == null) {
				return isNullable() ? null : BigDecimal.ZERO;
			}

			return number;
		}

		@Override
		protected void setComponentValue(BigDecimal value) {
			component().set(value);
		}
	}
}
