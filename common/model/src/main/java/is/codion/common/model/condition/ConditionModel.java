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
package is.codion.common.model.condition;

import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.reactive.value.Value.Notify;
import is.codion.common.reactive.value.ValueSet;
import is.codion.common.utilities.Operator;
import is.codion.common.utilities.property.PropertyValue;

import org.jspecify.annotations.Nullable;

import java.text.Format;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static is.codion.common.model.condition.DefaultConditionModel.addWildcard;
import static is.codion.common.utilities.Configuration.booleanValue;
import static is.codion.common.utilities.Configuration.enumValue;
import static is.codion.common.utilities.resource.MessageBundle.messageBundle;
import static java.util.ResourceBundle.getBundle;

/**
 * Specifies a condition with an operator and operands as well as relevant events and states.
 * For instances create a {@link Builder} via {@link #builder()}.
 * @param <T> the condition value type
 */
public interface ConditionModel<T> {

	/**
	 * The wildcard character, standing for any number of characters, none included, in a String equal operand.
	 * Every other character of the operand is itself.
	 */
	String WILDCARD_CHARACTER = "%";

	/**
	 * Specifies whether wildcards are added to string values
	 * <ul>
	 * <li>Value type: {@link Wildcard}
	 * <li>Default value: {@link Wildcard#PREFIX_AND_POSTFIX}
	 * </ul>
	 * @see Operands#wildcard()
	 */
	PropertyValue<Wildcard> WILDCARD =
					enumValue(ConditionModel.class.getName() + ".wildcard",
									Wildcard.class, Wildcard.PREFIX_AND_POSTFIX);

	/**
	 * Specifies whether string based conditions are case-sensitive by default
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 * @see #caseSensitive()
	 */
	PropertyValue<Boolean> CASE_SENSITIVE =
					booleanValue(ConditionModel.class.getName() + ".caseSensitive", false);

	/**
	 * Specifies whether conditions auto-enable by default.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 * @see #autoEnable()
	 */
	PropertyValue<Boolean> AUTO_ENABLE =
					booleanValue(ConditionModel.class.getName() + ".autoEnable", true);

	/**
	 * The possible wildcard types
	 */
	enum Wildcard {
		/**
		 * No wildcard
		 */
		NONE,
		/**
		 * Wildcard added at front
		 */
		PREFIX,
		/**
		 * Wildcard added at end
		 */
		POSTFIX,
		/**
		 * Wildcard added at front and at end
		 */
		PREFIX_AND_POSTFIX;

		private final String description;

		Wildcard() {
			this.description = messageBundle(Wildcard.class, getBundle(Wildcard.class.getName())).getString(this.toString());
		}

		/**
		 * Note that the description is resolved from a resource bundle when this enum is loaded,
		 * so a {@link java.util.Locale} change afterwards has no effect.
		 * @return a description
		 */
		public String description() {
			return description;
		}
	}

	/**
	 * Controls whether the condition is case-sensitive, for strings and characters. When it is not,
	 * {@link #accepts(Object)} compares the value and the operands in lower case, by every operator.
	 * <p>Note that a condition translated to a query may cover fewer operators: the query conditions of the entity
	 * framework compare without regard to case for the equal and in operators, a less than, greater than or between
	 * operator on text being compared by the database, in the order of its collation, whatever this state.
	 * @return the {@link State} controlling whether this model is case-sensitive, when working with strings
	 */
	State caseSensitive();

	/**
	 * @return the {@link Format} to use when presenting a value, an empty {@link Optional} in case none is available
	 */
	Optional<Format> format();

	/**
	 * @return the date/time format pattern to use when presenting a temporal value, an empty {@link Optional} in case none is available
	 */
	Optional<String> dateTimePattern();

	/**
	 * @return the {@link State} controlling whether this model is enabled automatically when a condition value is specified
	 */
	State autoEnable();

	/**
	 * @return the caption associated with this condition model
	 */
	Optional<String> caption();

	/**
	 * A locked condition can not be changed: {@link #enabled()}, the {@link #operator()}, the {@link #operands()},
	 * their wildcard included, {@link #caseSensitive()} and {@link #autoEnable()} each refuse a change with an
	 * {@link IllegalStateException}, as {@link #set()}, {@link #change(Runnable)} and {@link #clear()} then do.
	 * @return the {@link State} controlling the locked status
	 */
	State locked();

	/**
	 * @return the value type this condition model is based on
	 */
	Class<T> type();

	/**
	 * @return the operators available in this condition model
	 */
	List<Operator> operators();

	/**
	 * @return a state controlling the enabled status
	 */
	State enabled();

	/**
	 * Clears this condition model, that is, disables it, clears all operands and sets the operator to the initial one.
	 * @see #operators()
	 * @see Builder#operator(Operator)
	 */
	void clear();

	/**
	 * @return a {@link Value} controlling the operator
	 */
	Value<Operator> operator();

	/**
	 * @return the operands
	 */
	Operands<T> operands();

	/**
	 * @return the {@link SetCondition} instance
	 */
	SetCondition<T> set();

	/**
	 * <p>Performs the given changes to the operator, the operands and the states of this condition as a single change to it:
	 * {@link #changed()} is notified once, when they have all been made, if the condition changed.
	 * <p>The condition is not enabled or disabled by the operator or the operands set meanwhile, as it is by one set on
	 * its own when it {@link #autoEnable() auto enables}, it keeps its enabled state unless the changes set it.
	 * @param changes the changes to make
	 * @return true if the condition state changed
	 */
	boolean change(Runnable changes);

	/**
	 * <p>Returns true if the given value is accepted by this models condition.
	 * <p>A missing operand, a null {@link Operands#equal()} or an empty {@link Operands#in()}, means null:
	 * {@link Operator#EQUAL} and {@link Operator#IN} accept null alone, {@link Operator#NOT_EQUAL} and
	 * {@link Operator#NOT_IN} any value but null.
	 * <p>A comparison missing the operand it compares to compares to nothing, every value accepted, null included:
	 * the less than and greater than operators, and the between operators missing both bounds. A between operator
	 * missing one bound is the comparison with the other.
	 * @param value the value
	 * @return true if the given value is accepted by this models condition
	 * @throws IllegalStateException in case the value has to be compared to an operand and is not {@link Comparable}
	 */
	boolean accepts(@Nullable T value);

	/**
	 * <p>Notified once per change to the condition: a {@link #set()}, {@link #change(Runnable)} or {@link #clear()}, or an operand, the operator,
	 * {@link #enabled()}, {@link #caseSensitive()} or the wildcard changed on its own, along with the enabling or disabling
	 * it causes when the condition {@link #autoEnable() auto enables}.
	 * <p>Notified when the change has finished, so a listener sees the condition as set, never half set, and only when
	 * the condition differs from when it was last notified, an operand set to an equal value being no change.
	 * @return a sensor notified each time the condition changes
	 */
	Sensor changed();

	/**
	 * @return a {@link Builder.ValueTypeStep} instance
	 */
	static Builder.ValueTypeStep builder() {
		return DefaultConditionModel.DefaultBuilder.VALUE_CLASS;
	}

	/**
	 * Provides condition operands.
	 * <p>Note that each method is called exactly once, during model construction, and the returned
	 * instance becomes the model's operand; a reference retained and mutated afterwards is not seen by the model.
	 * @param <T> the value type
	 */
	interface Operands<T> {

		/**
		 * @return the {@link Value} controlling how wildcards are added to a String {@link #equal()} operand when accessed via {@link #equalWithWildcards()}
		 */
		default Value<Wildcard> wildcard() {
			return Value.builder()
							.nonNull(WILDCARD.getOrThrow())
							.build();
		}

		/**
		 * @return the {@link #equal()} operand, assuming it is a String, with wildcards added
		 * @see #wildcard()
		 */
		default @Nullable String equalWithWildcards() {
			String equalOperand = (String) equal().get();
			if (equalOperand != null) {
				return addWildcard(equalOperand, wildcard().getOrThrow());
			}

			return null;
		}

		/**
		 * @return a {@link Value} controlling the operand used for the {@link Operator#EQUAL} and {@link Operator#NOT_EQUAL} operators
		 */
		default Value<T> equal() {
			return Value.builder()
							.<T>nullable()
							.notify(Notify.SET)
							.build();
		}

		/**
		 * @return a {@link Value} controlling the upper bound operand used for range based operators
		 */
		default Value<T> upper() {
			return Value.builder()
							.<T>nullable()
							.notify(Notify.SET)
							.build();
		}

		/**
		 * @return a {@link Value} controlling the lower bound operand used for range based operators
		 */
		default Value<T> lower() {
			return Value.builder()
							.<T>nullable()
							.notify(Notify.SET)
							.build();
		}

		/**
		 * @return a {@link Value} controlling the operands used for the {@link Operator#IN} and {@link Operator#NOT_IN} operator
		 */
		default ValueSet<T> in() {
			return ValueSet.<T>builder()
							.notify(Notify.SET)
							.build();
		}
	}

	/**
	 * Provides a way to set the condition, each method a single change to it: {@link ConditionModel#changed()} is notified
	 * once, when the method has set the operand, the operator and the enabled state, if the condition changed, its
	 * enabled state included, which is what the method returns.
	 * <p>A method setting an operator which is not one of the {@link ConditionModel#operators() available operators}
	 * throws {@link IllegalArgumentException}, the condition left as it was.
	 * @param <T> the value type
	 */
	interface SetCondition<T> {

		/**
		 * <p>Sets the operator to {@link Operator#EQUAL}, the operand to {@code null} and enables this condition.
		 * @return true if the condition state changed
		 */
		boolean isNull();

		/**
		 * <p>Sets the operator to {@link Operator#NOT_EQUAL}, the operand to {@code null} and enables this condition.
		 * @return true if the condition state changed
		 */
		boolean isNotNull();

		/**
		 * <p>Sets the operator to {@link Operator#EQUAL} and the operand to {@code value}.
		 * <p>Enables the condition if {@code value} is non-null, otherwise disables it.
		 * @param value the operand
		 * @return true if the condition state changed
		 */
		boolean equalTo(@Nullable T value);

		/**
		 * <p>Sets the operator to {@link Operator#NOT_EQUAL} and the operand to {@code value}.
		 * <p>Enables the condition if {@code value} is non-null, otherwise disables it.
		 * @param value the operand
		 * @return true if the condition state changed
		 */
		boolean notEqualTo(@Nullable T value);

		/**
		 * <p>Sets the operator to {@link Operator#GREATER_THAN} and the operand to {@code value}.
		 * <p>Enables the condition if {@code value} is non-null, otherwise disables it.
		 * @param value the operand
		 * @return true if the condition state changed
		 */
		boolean greaterThan(@Nullable T value);

		/**
		 * <p>Sets the operator to {@link Operator#GREATER_THAN_OR_EQUAL} and the operand to {@code value}.
		 * <p>Enables the condition if {@code value} is non-null, otherwise disables it.
		 * @param value the operand
		 * @return true if the condition state changed
		 */
		boolean greaterThanOrEqualTo(@Nullable T value);

		/**
		 * <p>Sets the operator to {@link Operator#LESS_THAN} and the operand to {@code value}.
		 * <p>Enables the condition if {@code value} is non-null, otherwise disables it.
		 * @param value the operand
		 * @return true if the condition state changed
		 */
		boolean lessThan(@Nullable T value);

		/**
		 * <p>Sets the operator to {@link Operator#LESS_THAN_OR_EQUAL} and the operand to {@code value}.
		 * <p>Enables the condition if {@code value} is non-null, otherwise disables it.
		 * @param value the operand
		 * @return true if the condition state changed
		 */
		boolean lessThanOrEqualTo(@Nullable T value);

		/**
		 * <p>Sets the operator to {@link Operator#IN} and the operands to {@code values}.
		 * <p>Enables the condition if {@code values} is not empty, otherwise disables it.
		 * @param values the operands
		 * @return true if the condition state changed
		 */
		boolean in(T... values);

		/**
		 * <p>Sets the operator to {@link Operator#IN} and the operands to {@code values}.
		 * <p>Enables the condition if {@code values} is not empty, otherwise disables it.
		 * @param values the operands
		 * @return true if the condition state changed
		 */
		boolean in(Collection<? extends T> values);

		/**
		 * <p>Sets the operator to {@link Operator#NOT_IN} and the operands to {@code values}.
		 * <p>Enables the condition if {@code values} is not empty, otherwise disables it.
		 * @param values the operands
		 * @return true if the condition state changed
		 */
		boolean notIn(T... values);

		/**
		 * <p>Sets the operator to {@link Operator#NOT_IN} and the operands to {@code values}.
		 * <p>Enables the condition if {@code values} is not empty, otherwise disables it.
		 * @param values the operands
		 * @return true if the condition state changed
		 */
		boolean notIn(Collection<? extends T> values);

		/**
		 * <p>Sets the operator to {@link Operator#BETWEEN_EXCLUSIVE} and the operands to {@code lower} and {@code upper}.
		 * <p>Enables the condition if both operands are non-null, otherwise disables it.
		 * @param lower the lower bound
		 * @param upper the upper bound
		 * @return true if the condition state changed
		 */
		boolean betweenExclusive(@Nullable T lower, @Nullable T upper);

		/**
		 * <p>Sets the operator to {@link Operator#NOT_BETWEEN_EXCLUSIVE} and the operands to {@code lower} and {@code upper}.
		 * <p>Enables the condition if both operands are non-null, otherwise disables it.
		 * @param lower the lower bound
		 * @param upper the upper bound
		 * @return true if the condition state changed
		 */
		boolean notBetweenExclusive(@Nullable T lower, @Nullable T upper);

		/**
		 * <p>Sets the operator to {@link Operator#BETWEEN} and the operands to {@code lower} and {@code upper}.
		 * <p>Enables the condition if both operands are non-null, otherwise disables it.
		 * @param lower the lower bound
		 * @param upper the upper bound
		 * @return true if the condition state changed
		 */
		boolean between(@Nullable T lower, @Nullable T upper);

		/**
		 * <p>Sets the operator to {@link Operator#NOT_BETWEEN} and the operands to {@code lower} and {@code upper}.
		 * <p>Enables the condition if both operands are non-null, otherwise disables it.
		 * @param lower the lower bound
		 * @param upper the upper bound
		 * @return true if the condition state changed
		 */
		boolean notBetween(@Nullable T lower, @Nullable T upper);
	}

	/**
	 * Builds a {@link ConditionModel} instance.
	 */
	interface Builder<T> {

		/**
		 * Provides a {@link Builder}
		 */
		interface ValueTypeStep {

			/**
			 * Returns a new {@link Builder} instance.
			 * @param type the value type
			 * @param <T> the condition value type
			 * @return a new {@link Builder} instance
			 */
			<T> Builder<T> type(Class<T> type);
		}

		/**
		 * Defaults to all operators, except for {@link Boolean}, which defaults to {@link Operator#EQUAL},
		 * and enums, which default to {@link Operator#EQUAL}, {@link Operator#NOT_EQUAL}, {@link Operator#IN}
		 * and {@link Operator#NOT_IN}, an enum comparing by declaration order.
		 * @param operators the conditional operators available to this condition model
		 * @return this builder instance
		 * @throws IllegalArgumentException in case of an empty list
		 * @see #operator(Operator)
		 */
		Builder<T> operators(List<Operator> operators);

		/**
		 * Sets the initial operator, the one {@link ConditionModel#clear()} reverts to.
		 * Defaults to the first of the available {@link #operators(List)}, which is {@link Operator#EQUAL} unless they are specified.
		 * @param operator the initial operator, must be one of the available operators
		 * @return this builder instance
		 * @see #operators(List)
		 */
		Builder<T> operator(Operator operator);

		/**
		 * @param operands provides the operands
		 * @return this builder instance
		 */
		Builder<T> operands(Operands<T> operands);

		/**
		 * @param format the format to use when presenting the values, numbers for example
		 * @return this builder instance
		 */
		Builder<T> format(@Nullable Format format);

		/**
		 * The pattern a date/time value is entered and displayed in, a value being compared at the precision of its pattern,
		 * 10:15:30 being equal to 10:15 with a pattern to the minute. An {@link java.time.OffsetDateTime} or an
		 * {@link java.time.Instant} is compared as it is displayed, in the JVM's zone, a day being that zone's day, 23 or 25
		 * hours on the days of a change. Defaults to
		 * {@link is.codion.common.utilities.format.LocaleDateTimePattern#DATE_PATTERN} for a {@link java.time.LocalDate},
		 * {@link is.codion.common.utilities.format.LocaleDateTimePattern#TIME_PATTERN} for a {@link java.time.LocalTime},
		 * {@link is.codion.common.utilities.format.LocaleDateTimePattern#DATE_TIME_PATTERN} for a {@link java.time.LocalDateTime},
		 * an {@link java.time.OffsetDateTime} and an {@link java.time.Instant}, and none for other types.
		 * @param dateTimePattern the date/time format pattern to use in case of a date/time value
		 * @return this builder instance
		 */
		Builder<T> dateTimePattern(@Nullable String dateTimePattern);

		/**
		 * @param caption the caption to associate with this condition model
		 * @return this builder instance
		 */
		Builder<T> caption(@Nullable String caption);

		/**
		 * @param caseSensitive true if the model should be case-sensitive, {@link ConditionModel#CASE_SENSITIVE} by default
		 * @return this builder instance
		 */
		Builder<T> caseSensitive(boolean caseSensitive);

		/**
		 * @param autoEnable true if the model should auto-enable, true by default
		 * @return this builder instance
		 */
		Builder<T> autoEnable(boolean autoEnable);

		/**
		 * @return a new {@link ConditionModel} instance based on this builder
		 * @throws IllegalArgumentException in case the operators don't contain the initial operator
		 */
		ConditionModel<T> build();
	}
}
