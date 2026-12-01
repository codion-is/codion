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
package is.codion.framework.domain.entity.attribute;

import is.codion.common.utilities.Text;
import is.codion.common.utilities.item.Item;
import is.codion.common.utilities.resource.MessageBundle;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.attribute.DefaultColumnDefinition.DefaultColumnDefinitionBuilder;
import is.codion.framework.domain.entity.attribute.DefaultPropertyDefinition.DefaultPropertyDefinitionBuilder;
import is.codion.framework.domain.entity.exception.AttributeValidationException;
import is.codion.framework.domain.entity.exception.InvalidItemException;
import is.codion.framework.domain.entity.exception.NullValueException;

import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import static is.codion.common.utilities.resource.MessageBundle.messageBundle;
import static java.util.Collections.emptyList;
import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;
import static java.util.ResourceBundle.getBundle;
import static java.util.stream.Collectors.toMap;

abstract sealed class AbstractValueAttributeDefinition<T> extends AbstractAttributeDefinition<T> implements ValueAttributeDefinition<T>
				permits DefaultColumnDefinition, DefaultPropertyDefinition {

	@Serial
	private static final long serialVersionUID = 1;

	private static final MessageBundle MESSAGES =
					messageBundle(AbstractValueAttributeDefinition.class, getBundle(AbstractValueAttributeDefinition.class.getName()));

	private static final String INVALID_ITEM_SUFFIX = MESSAGES.getString("invalid_item_suffix");
	private static final DefaultValue<Object> NULL = new NullDefaultValue();
	private static final DefaultValue<Boolean> FALSE = new FalseDefaultValue();

	private final Collection<AttributeValidator<T>> validators;
	private final boolean nullable;
	private final int maximumLength;
	private final boolean trim;
	private final @Nullable Number maximum;
	private final @Nullable Number minimum;
	private final @Nullable List<Item<T>> items;
	private final @Nullable Map<T, Item<T>> itemMap;
	private final DefaultValue<T> defaultValue;

	protected AbstractValueAttributeDefinition(AbstractValueAttributeDefinitionBuilder<T, ?> builder) {
		super(builder);
		this.nullable = builder.nullable;
		this.maximumLength = builder.maximumLength;
		this.trim = builder.trim;
		this.maximum = builder.maximum;
		this.minimum = builder.minimum;
		this.items = builder.items;
		this.itemMap = items == null ? null : items.stream()
						.collect(toMap(Item::get, Function.identity()));
		this.defaultValue = builder.defaultValue();
		this.validators = initializeValidators(builder);
	}

	@Override
	public final boolean nullable() {
		return nullable;
	}

	@Override
	public final boolean derived() {
		return false;
	}

	@Override
	public final int maximumLength() {
		return maximumLength;
	}

	@Override
	public final boolean trim() {
		return trim;
	}

	@Override
	public final Optional<Number> maximum() {
		return Optional.ofNullable(maximum);
	}

	@Override
	public final Optional<Number> minimum() {
		return Optional.ofNullable(minimum);
	}

	@Override
	public final boolean validItem(@Nullable T value) {
		return itemMap == null || itemMap.containsKey(value);
	}

	@Override
	public final List<Item<T>> items() {
		return items == null ? emptyList() : items;
	}

	@Override
	public final void validate(Entity entity, boolean nullable) throws AttributeValidationException {
		requireNonNull(entity);
		if (!(attribute() instanceof Column) || !entity.definition().foreignKeys().contains((Column<?>) attribute())) {
			validateNull(entity, nullable);
		}
		T value = entity.get(attribute());
		if (!items().isEmpty()) {
			validateItem(value);
		}
		if (value != null) {
			for (AttributeValidator<T> validator : validators) {
				validate(validator, value);
			}
		}
	}

	@Override
	public final String formatted(T value) {
		if (itemMap != null) {
			Item<T> item = itemMap.get(value);

			return item == null ? invalidItemString(value) : item.caption();
		}

		return super.formatted(value);
	}

	@Override
	public final boolean hasDefaultValue() {
		return !(defaultValue instanceof NullDefaultValue);
	}

	@Override
	public final @Nullable T defaultValue() {
		return defaultValue.get();
	}

	private String invalidItemString(T value) {
		if (value == null && nullable()) {
			//technically valid
			return "";
		}
		//mark invalid values
		return value + " <" + INVALID_ITEM_SUFFIX + ">";
	}

	private void validateNull(Entity entity, boolean nullable) throws AttributeValidationException {
		//an entity being inserted may leave a value null which it is given on insert
		if (!nullable && !entity.present(attribute()) && !(inserting(entity) && valueGivenOnInsert())) {
			throw createNullValidationException(attribute(), caption());
		}
	}

	// An entity which does not exist, or one without a primary key, such as a copy of a row with its key set to null
	private static boolean inserting(Entity entity) {
		return !entity.exists() || !entity.primaryKey().present();
	}

	private <T> Collection<AttributeValidator<T>> initializeValidators(AbstractValueAttributeDefinitionBuilder<T, ?> builder) {
		List<AttributeValidator<T>> list = new ArrayList<>();
		if (attribute().type().isNumeric() && (minimum != null || maximum != null)) {
			list.add((AttributeValidator<T>) new RangeValidator());
		}
		if (attribute().type().isString() && maximumLength != -1) {
			list.add((AttributeValidator<T>) new MaximumLengthValidator());
		}
		list.addAll(builder.validators);

		return unmodifiableList(new ArrayList<>(list));
	}

	static AttributeValidationException createNullValidationException(Attribute<?> attribute, String caption) {
		return new NullValueException(attribute, MessageFormat.format(MESSAGES.getString("value_is_required"), caption));
	}

	// A column given a value when a row is inserted, by a generator, or by the database for a column with a default
	// which is not a key column. No one gives a value to an attribute which is not a column.
	private boolean valueGivenOnInsert() {
		if (!(this instanceof ColumnDefinition)) {
			return false;
		}
		ColumnDefinition<?> column = (ColumnDefinition<?>) this;

		return column.generated() || (!column.primaryKey() && column.withDefault());
	}

	// A null value is not an invalid item, whether it is allowed being the null validation's to say
	private void validateItem(@Nullable T value) throws AttributeValidationException {
		if (value != null && !validItem(value)) {
			throw new InvalidItemException(attribute(), value,
							caption() + ": " + MESSAGES.getString("invalid_item_value") + ": " + value);
		}
	}

	private void validate(AttributeValidator<T> validator, T value) throws AttributeValidationException {
		try {
			validator.validate(value);
		}
		catch (IllegalArgumentException e) {
			throw new AttributeValidationException(attribute(), value, caption() + ": " + e.getMessage());
		}
	}

	@Override
	protected Comparator<T> defaultComparator(Attribute<T> attribute) {
		if (!items().isEmpty()) {
			return new ItemComparator<>(items());
		}

		return super.defaultComparator(attribute);
	}

	private static final class ItemComparator<T> implements Comparator<T>, Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		private final Map<T, String> captions;

		private ItemComparator(List<Item<T>> items) {
			this.captions = items.stream()
							.collect(toMap(Item::get, Item::caption));
		}

		@Override
		public int compare(T o1, T o2) {
			return Text.collator().compare(captions.getOrDefault(o1, ""), captions.getOrDefault(o2, ""));
		}
	}

	// Exactly where both are exact, a long past 2^53 and a decimal past the digits of a double being equal as doubles
	private static boolean lessThan(Number number, Number other) {
		if (exact(number) && exact(other)) {
			return toBigDecimal(number).compareTo(toBigDecimal(other)) < 0;
		}

		return number.doubleValue() < other.doubleValue();
	}

	private static boolean notANumber(@Nullable Number number) {
		return number != null && Double.isNaN(number.doubleValue());
	}

	private static boolean exact(Number number) {
		return number instanceof Long || number instanceof Integer || number instanceof Short
						|| number instanceof BigDecimal || number instanceof BigInteger;
	}

	private static BigDecimal toBigDecimal(Number number) {
		if (number instanceof BigDecimal) {
			return (BigDecimal) number;
		}
		if (number instanceof BigInteger) {
			return new BigDecimal((BigInteger) number);
		}

		return BigDecimal.valueOf(number.longValue());
	}

	private final class RangeValidator implements AttributeValidator<T> {

		@Serial
		private static final long serialVersionUID = 1;

		@Override
		public void validate(T value) {
			Number number = (Number) value;
			// within no range, every comparison with it being false
			if (notANumber(number)) {
				throw new IllegalArgumentException(MESSAGES.getString("value_not_a_number"));
			}
			if (minimum != null && lessThan(number, minimum)) {
				throw new IllegalArgumentException(MESSAGES.getString("value_too_small") + " " + minimum);
			}
			if (maximum != null && lessThan(maximum, number)) {
				throw new IllegalArgumentException(MESSAGES.getString("value_too_large") + " " + maximum);
			}
		}
	}

	private final class MaximumLengthValidator implements AttributeValidator<T> {

		@Serial
		private static final long serialVersionUID = 1;

		@Override
		public void validate(T value) {
			String string = (String) value;
			if (maximumLength != -1 && string.length() > maximumLength) {
				throw new IllegalArgumentException(MESSAGES.getString("value_too_long") + " " + maximumLength + "\n:'" + string + "'");
			}
		}
	}

	private static final class NullDefaultValue extends DefaultAttributeValue<Object> {

		@Serial
		private static final long serialVersionUID = 1;

		private NullDefaultValue() {
			super(null);
		}
	}

	private static final class FalseDefaultValue extends DefaultAttributeValue<Boolean> {

		@Serial
		private static final long serialVersionUID = 1;

		private FalseDefaultValue() {
			super(false);
		}
	}

	abstract static sealed class AbstractValueAttributeDefinitionBuilder<T, B extends ValueAttributeDefinition.Builder<T, B>>
					extends AbstractAttributeDefinitionBuilder<T, B> implements ValueAttributeDefinition.Builder<T, B>
					permits DefaultColumnDefinitionBuilder, DefaultPropertyDefinitionBuilder {

		private final List<AttributeValidator<T>> validators = new ArrayList<>();

		private boolean nullable;
		private int maximumLength;
		private boolean trim;
		private @Nullable Number maximum;
		private @Nullable Number minimum;
		private @Nullable List<Item<T>> items;
		private DefaultValue<T> defaultValue;

		AbstractValueAttributeDefinitionBuilder(Attribute<T> attribute, boolean nullable) {
			super(attribute);
			this.nullable = nullable;
			maximumLength = -1;
			trim = TRIM_STRINGS.getOrThrow();
			defaultValue = (DefaultValue<T>) NULL;
		}

		@Override
		public final B nullable(boolean nullable) {
			this.nullable = nullable;
			return self();
		}

		@Override
		public final B maximumLength(int maximumLength) {
			if (!attribute().type().isString()) {
				throw new IllegalStateException("maximumLength is only applicable to string attributes: " + attribute());
			}
			if (maximumLength <= 0) {
				throw new IllegalArgumentException("maximumLength must be a positive integer: " + attribute());
			}
			this.maximumLength = maximumLength;
			return self();
		}

		@Override
		public final B trim(boolean trim) {
			if (!attribute().type().isString()) {
				throw new IllegalStateException("trim is only applicable to string attributes: " + attribute());
			}
			this.trim = trim;
			return self();
		}

		@Override
		public final B minimum(Number minimum) {
			return range(requireNonNull(minimum), maximum);
		}

		@Override
		public final B maximum(Number maximum) {
			return range(minimum, requireNonNull(maximum));
		}

		@Override
		public final B range(@Nullable Number minimum, @Nullable Number maximum) {
			if (!attribute().type().isNumeric()) {
				throw new IllegalStateException("range is only applicable to numerical attributes: " + attribute());
			}
			// a NaN bound refusing nothing
			if (notANumber(minimum) || notANumber(maximum)) {
				throw new IllegalArgumentException("minimum and maximum values must be numbers, not NaN: " + attribute());
			}
			if (maximum != null && minimum != null && lessThan(maximum, minimum)) {
				throw new IllegalArgumentException("minimum value must be smaller than maximum value: " + attribute());
			}
			this.minimum = minimum;
			this.maximum = maximum;
			return self();
		}

		@Override
		public final B validator(AttributeValidator<? super T> validator) {
			//a validator only consumes values, so one of a supertype validates them as well
			validators.add((AttributeValidator<T>) requireNonNull(validator));
			return self();
		}

		@Override
		public final B items(List<Item<T>> items) {
			this.items = validateItems(items, attribute());
			return self();
		}

		@Override
		public final B defaultValue(T defaultValue) {
			return defaultValue(new DefaultAttributeValue<>(defaultValue));
		}

		@Override
		public final B defaultValue(DefaultValue<? extends T> defaultValue) {
			if (defaultValue != null) {
				attribute().type().validate(defaultValue.get());
			}
			//a default value only supplies values, so one of a subtype supplies them as well
			this.defaultValue = defaultValue == null ? (DefaultValue<T>) NULL : (DefaultValue<T>) defaultValue;
			return self();
		}

		private static <T> List<Item<T>> validateItems(List<Item<T>> items, Attribute<T> attribute) {
			Set<T> values = new HashSet<>();
			Set<T> duplicates = new LinkedHashSet<>();
			for (Item<T> item : requireNonNull(items)) {
				if (!values.add(item.get())) {
					duplicates.add(item.get());
				}
			}
			if (!duplicates.isEmpty()) {
				throw new IllegalArgumentException("Item list for attribute " + attribute + " contains duplicate values: " + duplicates);
			}

			return unmodifiableList(new ArrayList<>(items));
		}

		private <T> DefaultValue<T> defaultValue() {
			if (defaultValue == NULL && attribute().type().isBoolean() && !nullable) {
				return (DefaultValue<T>) FALSE;
			}

			return (DefaultValue<T>) defaultValue;
		}
	}
}
