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
 * Copyright (c) 2008 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.model.condition;

import is.codion.common.reactive.event.Event;
import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.reactive.value.ValueSet;
import is.codion.common.utilities.Operator;
import is.codion.common.utilities.format.LocaleDateTimePattern;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.text.Format;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static java.time.temporal.ChronoField.*;
import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.joining;

final class DefaultConditionModel<T> implements ConditionModel<T> {

	private static final String REGEX_WILDCARD = ".*";

	private final Event conditionChanged = Event.event();
	private final State locked = State.builder()
					.consumer(this::locked)
					.build();

	private final Value.Validator<Set<T>> inOperandsValidator = new InOperandsValidator();

	private final Value<Operator> operator;
	private final DefaultOperands<T> operands;
	private final SetCondition<T> setCondition = new DefaultSetCondition();
	private final State caseSensitive;

	private final State autoEnable;
	private final State enabled = State.builder()
					.listener(this::valueChanged)
					.build();

	private final Class<T> valueType;
	private final @Nullable Format format;
	private final @Nullable String dateTimePattern;
	private final @Nullable ChronoUnit precision;
	// the zone an offset date and time or an instant is displayed in, the JVM's
	private final ZoneId zone = ZoneId.systemDefault();
	private final List<Operator> operators;
	private final @Nullable String caption;

	// The mutations in progress, a set(), change(), clear() or a value changed on its own, nested when a value's listener mutates
	private int mutations = 0;
	// The condition as it was when changed() was last notified
	private Snapshot notified;
	// The in operands as compared, for the operands and case sensitivity they were created from
	private @Nullable InOperands inOperands;
	// The pattern of the equal operand with wildcards, for the operand it was created from
	private @Nullable WildcardPattern wildcardPattern;

	private DefaultConditionModel(DefaultBuilder<T> builder) {
		this.operators = unmodifiableList(builder.operators);
		this.operator = Value.builder()
						.nonNull(builder.initialOperator())
						.validator(this::validateOperator)
						.listener(this::operatorOrOperandChanged)
						.build();
		this.operands = new DefaultOperands<>(builder.operands);
		this.operands.equal.addListener(this::operatorOrOperandChanged);
		this.operands.wildcard.addListener(this::valueChanged);
		this.operands.in.addValidator(inOperandsValidator);
		this.operands.in.addListener(this::operatorOrOperandChanged);
		this.operands.upper.addListener(this::operatorOrOperandChanged);
		this.operands.lower.addListener(this::operatorOrOperandChanged);
		this.valueType = builder.valueType;
		this.format = builder.format;
		this.dateTimePattern = builder.dateTimePattern;
		this.precision = precision(builder.dateTimePattern);
		this.caption = builder.caption;
		this.caseSensitive = State.builder()
						.value(builder.caseSensitive)
						.listener(this::valueChanged)
						.build();
		this.autoEnable = State.builder()
						.value(builder.autoEnable)
						.listener(() -> mutate(this::enableByOperands))
						.build();
		this.notified = new Snapshot(this);
	}

	@Override
	public State caseSensitive() {
		return caseSensitive;
	}

	@Override
	public Optional<Format> format() {
		return Optional.ofNullable(format);
	}

	@Override
	public Optional<String> dateTimePattern() {
		return Optional.ofNullable(dateTimePattern);
	}

	@Override
	public Optional<String> caption() {
		return Optional.ofNullable(caption);
	}

	@Override
	public State locked() {
		return locked;
	}

	@Override
	public Class<T> type() {
		return valueType;
	}

	@Override
	public Value<Operator> operator() {
		return operator;
	}

	@Override
	public List<Operator> operators() {
		return operators;
	}

	@Override
	public Operands<T> operands() {
		return operands;
	}

	@Override
	public SetCondition<T> set() {
		return setCondition;
	}

	@Override
	public boolean change(Runnable changes) {
		return mutate(requireNonNull(changes));
	}

	@Override
	public State enabled() {
		return enabled;
	}

	@Override
	public State autoEnable() {
		return autoEnable;
	}

	@Override
	public void clear() {
		mutate(() -> {
			operands.clear();
			operator.clear();
			enabled.set(false);
		});
	}

	@Override
	public boolean accepts(@Nullable T value) {
		return valueAccepted(value);
	}

	@Override
	public Sensor changed() {
		return conditionChanged.sensor();
	}

	private boolean valueAccepted(@Nullable T comparable) {
		if (!caseSensitive.is()) {
			comparable = stringOrCharacterToLowerCase(comparable);
		}
		if (comparable instanceof Temporal) {
			comparable = (T) sameOffset(adjustTemporal((Temporal) comparable));
		}
		switch (operator.getOrThrow()) {
			case EQUAL:
				return isEqual(comparable);
			case NOT_EQUAL:
				return isNotEqual(comparable);
			case LESS_THAN:
				return isLessThan(comparable);
			case LESS_THAN_OR_EQUAL:
				return isLessThanOrEqual(comparable);
			case GREATER_THAN:
				return isGreaterThan(comparable);
			case GREATER_THAN_OR_EQUAL:
				return isGreaterThanOrEqual(comparable);
			case BETWEEN_EXCLUSIVE:
				return isBetweenExclusive(comparable);
			case BETWEEN:
				return isBetween(comparable);
			case NOT_BETWEEN_EXCLUSIVE:
				return isNotBetweenExclusive(comparable);
			case NOT_BETWEEN:
				return isNotBetween(comparable);
			case IN:
				return isIn(comparable);
			case NOT_IN:
				return isNotIn(comparable);
			default:
				throw new IllegalArgumentException("Unknown operator: " + operator.get());
		}
	}

	private boolean isEqual(@Nullable T comparable) {
		T equalOperand = equalOperand();
		if (comparable == null) {
			return equalOperand == null;
		}
		if (equalOperand == null) {
			return comparable == null;
		}
		if (equalOperand instanceof String) {
			equalOperand = (T) operands.equalWithWildcards();
		}
		if (!caseSensitive.is()) {
			equalOperand = stringOrCharacterToLowerCase(equalOperand);
		}
		if (comparable instanceof String && ((String) equalOperand).contains(WILDCARD_CHARACTER)) {
			return isEqualWildcard((String) comparable, (String) equalOperand);
		}

		return compare(comparable, equalOperand) == 0;
	}

	private boolean isNotEqual(@Nullable T comparable) {
		T equalOperand = equalOperand();
		if (comparable == null) {
			return equalOperand != null;
		}
		if (equalOperand == null) {
			return comparable != null;
		}
		if (equalOperand instanceof String) {
			equalOperand = (T) operands.equalWithWildcards();
		}
		if (!caseSensitive.is()) {
			equalOperand = stringOrCharacterToLowerCase(equalOperand);
		}
		if (comparable instanceof String && ((String) equalOperand).contains(WILDCARD_CHARACTER)) {
			return !isEqualWildcard((String) comparable, (String) equalOperand);
		}

		return compare(comparable, equalOperand) != 0;
	}

	static String addWildcard(String operand, Wildcard wildcard) {
		requireNonNull(operand);
		switch (wildcard) {
			case PREFIX:
				operand = addWildcardPrefix(operand);
				break;
			case POSTFIX:
				operand = addWildcardPostfix(operand);
				break;
			case PREFIX_AND_POSTFIX:
				operand = addWildcardPrefix(operand);
				operand = addWildcardPostfix(operand);
				break;
			default:
				break;
		}

		return operand;
	}

	static String addWildcardPrefix(String operand) {
		if (!operand.startsWith(WILDCARD_CHARACTER)) {
			return WILDCARD_CHARACTER + operand;
		}

		return operand;
	}

	static String addWildcardPostfix(String operand) {
		if (!operand.endsWith(WILDCARD_CHARACTER)) {
			return operand + WILDCARD_CHARACTER;
		}

		return operand;
	}

	/**
	 * A value is compared as it is displayed, at the precision of the pattern: what the pattern does not show is left out
	 * of values and operands alike, 10:15:30 being 10:15 with a pattern to the minute.
	 * @param value the value
	 * @return the value at the precision of the pattern
	 */
	private Temporal adjustTemporal(Temporal value) {
		if (precision == null) {
			return value;
		}
		if (value instanceof OffsetDateTime) {
			return displayed(((OffsetDateTime) value).atZoneSameInstant(zone), precision).toOffsetDateTime();
		}
		if (value instanceof Instant) {
			return displayed(((Instant) value).atZone(zone), precision).toInstant();
		}
		// a date has no time to leave out, whatever the pattern
		if (!value.isSupported(NANO_OF_DAY)) {
			return value;
		}
		switch (precision) {
			case SECONDS:
				return value.with(NANO_OF_SECOND, 0);
			case MINUTES:
				return value.with(SECOND_OF_MINUTE, 0)
								.with(NANO_OF_SECOND, 0);
			case HOURS:
				return value.with(MINUTE_OF_HOUR, 0)
								.with(SECOND_OF_MINUTE, 0)
								.with(NANO_OF_SECOND, 0);
			case DAYS:
				// a date and time displayed as a date, a time displayed as none at all is left as it is
				return value.isSupported(EPOCH_DAY) ? value.with(NANO_OF_DAY, 0) : value;
			default:
				return value;
		}
	}

	/**
	 * An offset date and time or an instant is displayed in the display zone, the JVM's, so it is left out of there,
	 * a day starting at the start of the zone's day, an hour of a repeated hour the one it is in.
	 * @param displayed the value in the display zone
	 * @param precision the precision
	 * @return the start of the period the value is displayed in
	 */
	private ZonedDateTime displayed(ZonedDateTime displayed, ChronoUnit precision) {
		if (precision == ChronoUnit.DAYS) {
			return displayed.toLocalDate().atStartOfDay(zone);
		}

		return displayed.truncatedTo(precision);
	}

	private <V> @Nullable V atPrecision(@Nullable V value) {
		if (value instanceof Temporal) {
			return (V) adjustTemporal((Temporal) value);
		}

		return value;
	}

	/**
	 * Note that {@code DefaultEntityConditions} in the framework reads a pattern the same way, for a query condition.
	 * @param dateTimePattern the pattern
	 * @return the smallest unit of time the pattern displays, days if it displays no time,
	 * null if there is no pattern or it displays fractions of a second, nothing then being left out
	 */
	private static @Nullable ChronoUnit precision(@Nullable String dateTimePattern) {
		if (dateTimePattern == null) {
			return null;
		}
		// without the quoted literals, which may contain any letter
		String letters = dateTimePattern.replaceAll("'[^']*'", "");
		if (containsAny(letters, "SnN")) {
			return null;
		}
		if (containsAny(letters, "s")) {
			return ChronoUnit.SECONDS;
		}
		if (containsAny(letters, "m")) {
			return ChronoUnit.MINUTES;
		}
		if (containsAny(letters, "HhKk")) {
			return ChronoUnit.HOURS;
		}

		return ChronoUnit.DAYS;
	}

	private static boolean containsAny(String string, String characters) {
		for (int i = 0; i < characters.length(); i++) {
			if (string.indexOf(characters.charAt(i)) >= 0) {
				return true;
			}
		}

		return false;
	}

	private boolean isEqualWildcard(String value, String equalOperand) {
		if (equalOperand.equals(WILDCARD_CHARACTER)) {
			return true;
		}
		WildcardPattern current = wildcardPattern;
		if (current == null || !current.operand.equals(equalOperand)) {
			current = new WildcardPattern(equalOperand);
			wildcardPattern = current;
		}

		return current.pattern.matcher(value).matches();
	}

	private boolean isLessThan(@Nullable T comparable) {
		T upper = upperOperand();

		return upper == null || comparable != null && compare(comparable, upper) < 0;
	}

	private boolean isLessThanOrEqual(@Nullable T comparable) {
		T upper = upperOperand();

		return upper == null || comparable != null && compare(comparable, upper) <= 0;
	}

	private boolean isGreaterThan(@Nullable T comparable) {
		T lower = lowerOperand();

		return lower == null || comparable != null && compare(comparable, lower) > 0;
	}

	private boolean isGreaterThanOrEqual(@Nullable T comparable) {
		T lower = lowerOperand();

		return lower == null || comparable != null && compare(comparable, lower) >= 0;
	}

	private boolean isBetweenExclusive(@Nullable T comparable) {
		T lower = lowerOperand();
		T upper = upperOperand();
		if (lower == null && upper == null) {
			return true;
		}

		if (comparable == null) {
			return false;
		}

		if (lower == null) {
			return compare(comparable, upper) < 0;
		}

		if (upper == null) {
			return compare(comparable, lower) > 0;
		}

		int lowerCompareResult = compare(comparable, lower);
		int upperCompareResult = compare(comparable, upper);

		return lowerCompareResult > 0 && upperCompareResult < 0;
	}

	private boolean isBetween(@Nullable T comparable) {
		T lower = lowerOperand();
		T upper = upperOperand();
		if (lower == null && upper == null) {
			return true;
		}

		if (comparable == null) {
			return false;
		}

		if (lower == null) {
			return compare(comparable, upper) <= 0;
		}

		if (upper == null) {
			return compare(comparable, lower) >= 0;
		}

		int lowerCompareResult = compare(comparable, lower);
		int upperCompareResult = compare(comparable, upper);

		return lowerCompareResult >= 0 && upperCompareResult <= 0;
	}

	private boolean isNotBetweenExclusive(@Nullable T comparable) {
		T lower = lowerOperand();
		T upper = upperOperand();
		if (lower == null && upper == null) {
			return true;
		}

		if (comparable == null) {
			return true;// the complement of the between operators, which never accept null
		}

		if (lower == null) {
			return compare(comparable, upper) >= 0;
		}

		if (upper == null) {
			return compare(comparable, lower) <= 0;
		}

		int lowerCompareResult = compare(comparable, lower);
		int upperCompareResult = compare(comparable, upper);

		return lowerCompareResult <= 0 || upperCompareResult >= 0;
	}

	private boolean isNotBetween(@Nullable T comparable) {
		T lower = lowerOperand();
		T upper = upperOperand();
		if (lower == null && upper == null) {
			return true;
		}

		if (comparable == null) {
			return true;// the complement of the between operators, which never accept null
		}

		if (lower == null) {
			return compare(comparable, upper) > 0;
		}

		if (upper == null) {
			return compare(comparable, lower) < 0;
		}

		int lowerCompareResult = compare(comparable, lower);
		int upperCompareResult = compare(comparable, upper);

		return lowerCompareResult < 0 || upperCompareResult > 0;
	}

	private boolean isIn(@Nullable T comparable) {
		// No operands, as no equal operand, means null
		if (operands.in.isEmpty()) {
			return comparable == null;
		}

		return inOperands().contains(sameScale(comparable));
	}

	private int compare(T value, T operand) {
		if (!(value instanceof Comparable)) {
			throw new IllegalStateException("A value of type " + valueType.getName() + " is not Comparable, and can not be compared to an operand");
		}

		return ((Comparable<T>) value).compareTo(operand);
	}

	/**
	 * @return the in operands as they are compared, kept until the operands or the case sensitivity change,
	 * a filter otherwise creating them for every value it is asked about
	 */
	private Set<Object> inOperands() {
		Set<T> in = operands.in.get();
		boolean sensitive = caseSensitive.is();
		InOperands current = inOperands;
		if (current == null || current.in != in || current.caseSensitive != sensitive) {
			current = new InOperands(in, sensitive);
			inOperands = current;
		}

		return current.comparable;
	}

	private boolean isNotIn(@Nullable T comparable) {
		if (operands.in.isEmpty()) {
			return comparable != null;
		}

		return !isIn(comparable);
	}

	private @Nullable T equalOperand() {
		return sameOffset(atPrecision(operands.equal.get()));
	}

	private @Nullable T upperOperand() {
		return boundOperand(operands.upper.get());
	}

	private @Nullable T lowerOperand() {
		return boundOperand(operands.lower.get());
	}

	// A bound is compared with a value in lower case when the condition is not case sensitive, so in lower case as well
	private @Nullable T boundOperand(@Nullable T bound) {
		return sameOffset(atPrecision(caseSensitive.is() ? bound : stringOrCharacterToLowerCase(bound)));
	}

	/**
	 * An {@link OffsetDateTime} orders the same instant in two offsets by local date-time, and equals only one of the
	 * same offset, so values and operands are compared in one offset, by their instants, the way a query compares them.
	 * @param value the value
	 * @param <V> the value type
	 * @return the value in UTC if it's an OffsetDateTime, otherwise unchanged
	 */
	private static <V> @Nullable V sameOffset(@Nullable V value) {
		if (value instanceof OffsetDateTime) {
			return (V) ((OffsetDateTime) value).withOffsetSameInstant(ZoneOffset.UTC);
		}

		return value;
	}

	/**
	 * A {@link BigDecimal} equals only one of the same scale, 1.5 not being equal to 1.50, which matters where values
	 * are looked up in a set and not compared, the in operands.
	 * @param value the value
	 * @param <V> the value type
	 * @return the value without trailing zeros if it's a BigDecimal, otherwise unchanged
	 */
	private static <V> @Nullable V sameScale(@Nullable V value) {
		if (value instanceof BigDecimal) {
			return (V) ((BigDecimal) value).stripTrailingZeros();
		}

		return value;
	}

	private void locked(boolean locked) {
		enabled.value().locked().set(locked);
		operator.locked().set(locked);
		operands.equal.locked().set(locked);
		operands.in.locked().set(locked);
		operands.upper.locked().set(locked);
		operands.lower.locked().set(locked);
		operands.wildcard.locked().set(locked);
		caseSensitive.value().locked().set(locked);
		autoEnable.value().locked().set(locked);
	}

	/**
	 * Performs a mutation of this condition, {@link #changed()} notified once, when the outermost mutation ends, if the
	 * condition differs from when it was last notified. Within a mutation, a value changing only marks the condition as
	 * possibly changed, so a listener never sees it half set.
	 * @param mutation the mutation
	 * @return true if this mutation changed the condition
	 */
	private boolean mutate(Runnable mutation) {
		Snapshot before = new Snapshot(this);
		mutations++;
		try {
			mutation.run();

			return !before.equals(new Snapshot(this));
		}
		finally {
			if (--mutations == 0) {
				notifyIfChanged();
			}
		}
	}

	private void notifyIfChanged() {
		Snapshot current = new Snapshot(this);
		if (!current.equals(notified)) {
			notified = current;
			conditionChanged.run();
		}
	}

	// A value, the wildcard, case sensitivity or enabled, changed: within a mutation, the mutation notifies, otherwise
	// the change is a mutation of its own.
	private void valueChanged() {
		if (mutations == 0) {
			mutate(() -> {});
		}
	}

	// The operator or an operand changed: within a mutation, set(), change() or clear(), which enable the condition themselves,
	// the mutation notifies, otherwise the change is a mutation of its own, enabling the condition if it auto enables,
	// so the enabling is part of the change rather than a change of its own, notified first.
	private void operatorOrOperandChanged() {
		if (mutations == 0) {
			mutate(this::enableByOperands);
		}
	}

	// Enables the condition if it auto enables and its operator has the operands it needs, and disables it if not
	private void enableByOperands() {
		if (autoEnable.is()) {
			switch (operator.getOrThrow()) {
				case EQUAL:
				case NOT_EQUAL:
					enabled.set(!operands.equal.isNull());
					break;
				case LESS_THAN:
				case LESS_THAN_OR_EQUAL:
					enabled.set(!operands.upper.isNull());
					break;
				case GREATER_THAN:
				case GREATER_THAN_OR_EQUAL:
					enabled.set(!operands.lower.isNull());
					break;
				case BETWEEN:
				case BETWEEN_EXCLUSIVE:
				case NOT_BETWEEN:
				case NOT_BETWEEN_EXCLUSIVE:
					enabled.set(!operands.lower.isNull() && !operands.upper.isNull());
					break;
				case IN:
				case NOT_IN:
					enabled.set(!operands.in.isEmpty());
					break;
				default:
					throw new IllegalStateException("Unknown operator: " + operator.get());
			}
		}
	}

	private void validateOperator(@Nullable Operator operator) {
		if (operators != null && !operators.contains(requireNonNull(operator))) {
			throw new IllegalArgumentException("Operator " + operator + " not available");
		}
	}

	/**
	 * Converts String or Character values to lowercase, leaving other types unchanged.
	 * <p> The default locale rather than {@link java.util.Locale#ROOT}, deliberately. This folds the operand only for
	 * {@link #accepts(Object)}, which compares it against the formatted display value of an item, and folding
	 * display text by the rules of the locale it is displayed in is what a user filtering their own language expects.
	 * @param value the value to potentially convert to lowercase
	 * @param <V> the value type
	 * @return the value converted to lowercase if it's a String or Character, otherwise unchanged
	 */
	private static <V> @Nullable V stringOrCharacterToLowerCase(@Nullable V value) {
		if (value instanceof String) {
			return (V) ((String) value).toLowerCase();
		}
		if (value instanceof Character) {
			return (V) Character.valueOf(Character.toLowerCase((Character) value));
		}

		return value;
	}

	/**
	 * What the condition is, each part of it compared by equals(), so a value set to an equal one, which an operand
	 * notifies, is no change to the condition.
	 */
	private static final class Snapshot {

		private final Operator operator;
		private final boolean enabled;
		private final boolean caseSensitive;
		private final Wildcard wildcard;
		private final @Nullable Object equal;
		private final Set<?> in;
		private final @Nullable Object upper;
		private final @Nullable Object lower;

		private Snapshot(DefaultConditionModel<?> condition) {
			this.operator = condition.operator.getOrThrow();
			this.enabled = condition.enabled.is();
			this.caseSensitive = condition.caseSensitive.is();
			this.wildcard = condition.operands.wildcard.getOrThrow();
			this.equal = condition.operands.equal.get();
			this.in = new HashSet<>(condition.operands.in.get());
			this.upper = condition.operands.upper.get();
			this.lower = condition.operands.lower.get();
		}

		@Override
		public boolean equals(Object object) {
			if (!(object instanceof Snapshot)) {
				return false;
			}
			Snapshot snapshot = (Snapshot) object;

			return operator == snapshot.operator
							&& enabled == snapshot.enabled
							&& caseSensitive == snapshot.caseSensitive
							&& wildcard == snapshot.wildcard
							&& Objects.equals(equal, snapshot.equal)
							&& in.equals(snapshot.in)
							&& Objects.equals(upper, snapshot.upper)
							&& Objects.equals(lower, snapshot.lower);
		}

		@Override
		public int hashCode() {
			return Objects.hash(operator, enabled, caseSensitive, wildcard, equal, in, upper, lower);
		}
	}

	private static final class WildcardPattern {

		private final String operand;
		private final Pattern pattern;

		private WildcardPattern(String operand) {
			this.operand = operand;
			// A wildcard matches any characters, a line break included, as it does in a query
			this.pattern = Pattern.compile(Stream.of(operand.split(WILDCARD_CHARACTER))
							.map(Pattern::quote)
							.collect(joining(REGEX_WILDCARD, "", operand.endsWith(WILDCARD_CHARACTER) ? REGEX_WILDCARD : "")), Pattern.DOTALL);
		}
	}

	private final class InOperands {

		// the set the operands returned, the same one until they change
		private final Set<?> in;
		private final boolean caseSensitive;
		private final Set<Object> comparable;

		private InOperands(Set<?> in, boolean caseSensitive) {
			this.in = in;
			this.caseSensitive = caseSensitive;
			this.comparable = new HashSet<>(in.size());
			for (Object operand : in) {
				comparable.add(sameScale(sameOffset(atPrecision(caseSensitive ? operand : stringOrCharacterToLowerCase(operand)))));
			}
		}
	}

	private final class InOperandsValidator implements Value.Validator<Set<T>> {

		@Override
		public void validate(Set<T> values) {
			for (T value : values) {
				requireNonNull(value, "In operands must not be null");
			}
		}
	}

	private static final class DefaultOperands<T> implements Operands<T> {

		private final Value<Wildcard> wildcard;
		private final Value<T> equal;
		private final ValueSet<T> in;
		private final Value<T> upper;
		private final Value<T> lower;

		private DefaultOperands(Operands<T> operands) {
			wildcard = operands.wildcard();
			equal = operands.equal();
			in = operands.in();
			upper = operands.upper();
			lower = operands.lower();
		}

		@Override
		public Value<Wildcard> wildcard() {
			return wildcard;
		}

		@Override
		public Value<T> equal() {
			return equal;
		}

		@Override
		public ValueSet<T> in() {
			return in;
		}

		@Override
		public Value<T> upper() {
			return upper;
		}

		@Override
		public Value<T> lower() {
			return lower;
		}

		private void clear() {
			equal.clear();
			in.clear();
			upper.clear();
			lower.clear();
		}
	}

	private static final class DefaultValueTypeStep implements Builder.ValueTypeStep {

		@Override
		public <T> Builder<T> type(Class<T> type) {
			return new DefaultBuilder<>(type);
		}
	}

	static final class DefaultBuilder<T> implements Builder<T> {

		static final ValueTypeStep VALUE_CLASS = new DefaultValueTypeStep();

		private static final List<Operator> DEFAULT_OPERATORS = asList(Operator.values());
		// An enum compares by declaration order, which means nothing to a user and generally does not match
		// the order of its database representation, a filter and a query condition then disagreeing
		private static final List<Operator> ENUM_OPERATORS =
						asList(Operator.EQUAL, Operator.NOT_EQUAL, Operator.IN, Operator.NOT_IN);

		private final Class<T> valueType;

		private List<Operator> operators;
		private @Nullable Operator operator;
		private Operands<T> operands = new Operands<T>() {};
		private @Nullable Format format;
		private @Nullable String dateTimePattern;
		private @Nullable String caption;
		private boolean caseSensitive = CASE_SENSITIVE.getOrThrow();
		private boolean autoEnable = AUTO_ENABLE.getOrThrow();

		private DefaultBuilder(Class<T> valueType) {
			this.valueType = requireNonNull(valueType);
			this.operators = defaultOperators(valueType);
			this.dateTimePattern = defaultDateTimePattern(valueType);
		}

		// The patterns a temporal value is displayed in by default, a value being compared as it is displayed
		private static @Nullable String defaultDateTimePattern(Class<?> valueType) {
			if (valueType.equals(LocalDate.class)) {
				return LocaleDateTimePattern.DATE_PATTERN.getOrThrow();
			}
			if (valueType.equals(LocalTime.class)) {
				return LocaleDateTimePattern.TIME_PATTERN.getOrThrow();
			}
			if (valueType.equals(LocalDateTime.class) || valueType.equals(OffsetDateTime.class) || valueType.equals(Instant.class)) {
				return LocaleDateTimePattern.DATE_TIME_PATTERN.getOrThrow();
			}

			return null;
		}

		private static List<Operator> defaultOperators(Class<?> valueType) {
			if (valueType.equals(Boolean.class)) {
				return singletonList(Operator.EQUAL);
			}
			if (valueType.isEnum()) {
				return ENUM_OPERATORS;
			}

			return DEFAULT_OPERATORS;
		}

		@Override
		public Builder<T> operators(List<Operator> operators) {
			if (requireNonNull(operators).isEmpty()) {
				throw new IllegalArgumentException("One or more operators must be specified");
			}
			this.operators = unmodifiableList(new ArrayList<>(operators));
			return this;
		}

		@Override
		public Builder<T> operator(Operator operator) {
			this.operator = requireNonNull(operator);
			return this;
		}

		@Override
		public Builder<T> operands(Operands<T> operands) {
			this.operands = requireNonNull(operands);
			return this;
		}

		@Override
		public Builder<T> format(@Nullable Format format) {
			this.format = format;
			return this;
		}

		@Override
		public Builder<T> dateTimePattern(@Nullable String dateTimePattern) {
			this.dateTimePattern = dateTimePattern;
			return this;
		}

		@Override
		public Builder<T> caption(@Nullable String caption) {
			this.caption = caption;
			return this;
		}

		@Override
		public Builder<T> caseSensitive(boolean caseSensitive) {
			this.caseSensitive = caseSensitive;
			return this;
		}

		@Override
		public Builder<T> autoEnable(boolean autoEnable) {
			this.autoEnable = autoEnable;
			return this;
		}

		@Override
		public ConditionModel<T> build() {
			if (operator != null && !operators.contains(operator)) {
				throw new IllegalArgumentException("Operator " + operator + " is not one of the available operators: " + operators);
			}

			return new DefaultConditionModel<>(this);
		}

		// The first of the operators unless one is specified, the default operators starting with EQUAL
		private Operator initialOperator() {
			return operator == null ? operators.get(0) : operator;
		}
	}

	private final class DefaultSetCondition implements SetCondition<T> {

		@Override
		public boolean isNull() {
			return set(Operator.EQUAL, () -> operands.equal.set(null), true);
		}

		@Override
		public boolean isNotNull() {
			return set(Operator.NOT_EQUAL, () -> operands.equal.set(null), true);
		}

		@Override
		public boolean equalTo(@Nullable T value) {
			return set(Operator.EQUAL, () -> operands.equal.set(value), value != null);
		}

		@Override
		public boolean notEqualTo(@Nullable T value) {
			return set(Operator.NOT_EQUAL, () -> operands.equal.set(value), value != null);
		}

		@Override
		public boolean greaterThan(@Nullable T value) {
			return set(Operator.GREATER_THAN, () -> operands.lower.set(value), value != null);
		}

		@Override
		public boolean greaterThanOrEqualTo(@Nullable T value) {
			return set(Operator.GREATER_THAN_OR_EQUAL, () -> operands.lower.set(value), value != null);
		}

		@Override
		public boolean lessThan(@Nullable T value) {
			return set(Operator.LESS_THAN, () -> operands.upper.set(value), value != null);
		}

		@Override
		public boolean lessThanOrEqualTo(@Nullable T value) {
			return set(Operator.LESS_THAN_OR_EQUAL, () -> operands.upper.set(value), value != null);
		}

		@Override
		public boolean in(T... values) {
			return in(asList(requireNonNull(values)));
		}

		@Override
		public boolean in(Collection<? extends T> values) {
			requireNonNull(values);
			return set(Operator.IN, () -> operands.in.set(values), !values.isEmpty());
		}

		@Override
		public boolean notIn(T... values) {
			return notIn(asList(requireNonNull(values)));
		}

		@Override
		public boolean notIn(Collection<? extends T> values) {
			requireNonNull(values);
			return set(Operator.NOT_IN, () -> operands.in.set(values), !values.isEmpty());
		}

		@Override
		public boolean betweenExclusive(@Nullable T lower, @Nullable T upper) {
			return between(lower, upper, Operator.BETWEEN_EXCLUSIVE);
		}

		@Override
		public boolean notBetweenExclusive(@Nullable T lower, @Nullable T upper) {
			return between(lower, upper, Operator.NOT_BETWEEN_EXCLUSIVE);
		}

		@Override
		public boolean between(@Nullable T lower, @Nullable T upper) {
			return between(lower, upper, Operator.BETWEEN);
		}

		@Override
		public boolean notBetween(@Nullable T lower, @Nullable T upper) {
			return between(lower, upper, Operator.NOT_BETWEEN);
		}

		@Override
		public boolean equals(Object object) {
			throw new UnsupportedOperationException("equals() is not supported on SetCondition. Use equalTo() to set the equal operand");
		}

		@Override
		public int hashCode() {
			throw new UnsupportedOperationException("hashCode() is not supported on SetCondition");
		}

		private boolean between(@Nullable T lower, @Nullable T upper, Operator betweenOperator) {
			return set(betweenOperator, () -> {
				operands.lower.set(lower);
				operands.upper.set(upper);
			}, lower != null && upper != null);
		}

		private boolean set(Operator setOperator, Runnable setOperands, boolean enable) {
			// an operator not available is refused here, before the operands are set, a refused set() changing nothing
			validateOperator(setOperator);

			return mutate(() -> {
				setOperands.run();
				operator.set(setOperator);
				enabled.set(enable);
			});
		}
	}
}
