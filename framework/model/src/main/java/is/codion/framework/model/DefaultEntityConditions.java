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
 * Copyright (c) 2016 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.model;

import is.codion.common.model.condition.ConditionModel;
import is.codion.common.model.condition.ConditionModel.Operands;
import is.codion.common.model.condition.TableConditions;
import is.codion.common.reactive.event.Event;
import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.AbstractValue;
import is.codion.common.reactive.value.Value;
import is.codion.common.reactive.value.Value.Validator;
import is.codion.common.reactive.value.ValueSet;
import is.codion.common.utilities.Conjunction;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.condition.ColumnCondition;
import is.codion.framework.domain.entity.condition.Condition;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import static is.codion.common.model.condition.ConditionModel.WILDCARD_CHARACTER;
import static is.codion.common.model.condition.TableConditions.tableConditions;
import static is.codion.framework.domain.entity.condition.ColumnConditions.pattern;
import static is.codion.framework.domain.entity.condition.Condition.all;
import static is.codion.framework.domain.entity.condition.Condition.combination;
import static java.util.Arrays.asList;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toList;

final class DefaultEntityConditions implements EntityConditions {

	private static final Logger LOG = LoggerFactory.getLogger(DefaultEntityConditions.class);

	private final EntityDefinition entityDefinition;
	private final EntityConnection connection;
	private final Set<Attribute<?>> negationIncludesNull = new HashSet<>();
	private final TableConditions<Attribute<?>> conditions;
	private final Value<Conjunction> conjunction = Value.builder()
					.nonNull(Conjunction.AND)
					.build();
	private final Event changed = Event.event();
	private final DefaultRequired required = new DefaultRequired();
	private final DefaultAdditional additional;
	private final Predicate<Attribute<?>> aggregateColumn = new AggregateColumn();
	private final Predicate<Attribute<?>> notAggregateColumn = aggregateColumn.negate();
	private final ModifiedState modified;
	// the zone an offset date and time or an instant is displayed in, the JVM's, its periods those displayed
	private final ZoneId zone = ZoneId.systemDefault();

	DefaultEntityConditions(DefaultBuilder builder) {
		this.entityDefinition = builder.connection.entities().definition(builder.entityType);
		this.connection = builder.connection;
		this.additional = new DefaultAdditional(entityDefinition.type());
		this.conditions = tableConditions(createConditions(builder));
		this.modified = new ModifiedState();
		bindEvents();
	}

	@Override
	public EntityType entityType() {
		return entityDefinition.type();
	}

	@Override
	public EntityConnection connection() {
		return connection;
	}

	@Override
	public Required required() {
		return required;
	}

	@Override
	public Condition where() {
		return createCondition(notAggregateColumn, additional.where);
	}

	@Override
	public Condition having() {
		return createCondition(aggregateColumn, additional.having);
	}

	@Override
	public Value<Conjunction> conjunction() {
		return conjunction;
	}

	@Override
	public Map<Attribute<?>, ConditionModel<?>> get() {
		return conditions.get();
	}

	@Override
	public <T> ConditionModel<T> get(Attribute<?> attribute) {
		entityDefinition.attributes().definition(attribute);

		return conditions.get(attribute);
	}

	@Override
	public <T> ColumnConditionModel<T> get(Column<T> column) {
		entityDefinition.columns().definition(column);
		ConditionModel<T> model = conditions.get(column);
		if (!(model instanceof ColumnConditionModel)) {
			throw new IllegalArgumentException("Condition model for column " + column
							+ " is not a " + ColumnConditionModel.class.getSimpleName() + ": " + model.getClass().getName());
		}

		return (ColumnConditionModel<T>) model;
	}

	@Override
	public ForeignKeyConditionModel get(ForeignKey foreignKey) {
		entityDefinition.foreignKeys().definition(foreignKey);
		ConditionModel<Entity> model = conditions.get(foreignKey);
		if (!(model instanceof ForeignKeyConditionModel)) {
			throw new IllegalArgumentException("Condition model for foreign key " + foreignKey
							+ " is not a " + ForeignKeyConditionModel.class.getSimpleName() + ": " + model.getClass().getName());
		}

		return (ForeignKeyConditionModel) model;
	}

	@Override
	public Sensor changed() {
		return changed.sensor();
	}

	@Override
	public ValueSet<Attribute<?>> persist() {
		return conditions.persist();
	}

	@Override
	public void clear() {
		conditions.clear();
	}

	@Override
	public AdditionalConditions additional() {
		return additional;
	}

	@Override
	public ObservableState modified() {
		return modified.state.observable();
	}

	/**
	 * @return true unless a condition is required and the conditions do not satisfy its predicate
	 */
	boolean satisfied() {
		return !required.is() || required.predicate.getOrThrow().test(this);
	}

	/**
	 * A query has been prepared from the given conditions and is under way from here on,
	 * {@link #modified()} being relative to it until it is {@link #delivered(ConditionState) delivered},
	 * has {@link #failed(ConditionState) failed} or another one is prepared.
	 * @param where the where condition of the query
	 * @param having the having condition of the query
	 * @return the condition state of the query, identifying it when delivered or failed
	 */
	ConditionState prepared(Condition where, Condition having) {
		ConditionState conditionState = new ConditionState(where, having);
		modified.prepared(conditionState);

		return conditionState;
	}

	/**
	 * The result of the query the given state was {@link #prepared(Condition, Condition) prepared} for is the one presented,
	 * {@link #modified()} being relative to it from here on, unless a later query is under way.
	 * @param conditionState the condition state of the query delivered
	 */
	void delivered(ConditionState conditionState) {
		modified.delivered(conditionState);
	}

	/**
	 * The query the given state was {@link #prepared(Condition, Condition) prepared} for has failed,
	 * {@link #modified()} being relative to the query last delivered again, unless a later query is under way.
	 * @param conditionState the condition state of the query which failed
	 */
	void failed(ConditionState conditionState) {
		modified.failed(conditionState);
	}

	private Condition createCondition(Predicate<Attribute<?>> columnType, ConditionValue additionalCondition) {
		List<Condition> conditions = this.conditions.get().entrySet().stream()
						.filter(entry -> columnType.test(entry.getKey()))
						.filter(entry -> entry.getValue().enabled().is())
						.map(entry -> condition(entry.getValue(), entry.getKey()))
						.collect(toList());
		// With none enabled the additional condition is the only one, whatever the conjunction
		boolean additionalOnly = conditions.isEmpty();
		// A condition missing the operand it compares to is no condition, every row matching it:
		// left out where all the conditions must hold, and all there is where any of them may
		if (conditions.stream().anyMatch(Condition.All.class::isInstance)) {
			if (conjunction.is(Conjunction.OR)) {
				conditions.clear();
			}
			else {
				conditions.removeIf(Condition.All.class::isInstance);
			}
		}
		Condition tableCondition;
		switch (conditions.size()) {
			case 0:
				tableCondition = all(entityDefinition.type());
				break;
			case 1:
				tableCondition = conditions.get(0);
				break;
			default:
				tableCondition = combination(conjunction.getOrThrow(), conditions);
				break;
		}

		return additionalCondition.optional()
						.map(condition -> additionalOnly ?
										combination(additionalCondition.conjunction().getOrThrow(), condition) :
										combination(additionalCondition.conjunction().getOrThrow(), tableCondition, condition))
						.map(Condition.class::cast)
						.orElse(tableCondition);
	}

	private void bindEvents() {
		conditions.changed().addListener(changed);
		additional.where.addListener(changed);
		additional.where.conjunction().addListener(changed);
		additional.having.addListener(changed);
		additional.having.conjunction().addListener(changed);
		conjunction.addListener(changed);
		changed.addListener(modified::set);
	}

	private Condition condition(ConditionModel<?> conditionModel, Attribute<?> identifier) {
		if (identifier instanceof ForeignKey) {
			return foreignKeyCondition((ConditionModel<Entity>) conditionModel, (ForeignKey) identifier);
		}

		return columnCondition(conditionModel, identifier);
	}

	private Condition foreignKeyCondition(ConditionModel<Entity> conditionModel, ForeignKey foreignKey) {
		Entity equalOperand = conditionModel.operands().equal().get();
		Collection<Entity> inOperands = conditionModel.operands().in().get();
		switch (conditionModel.operator().getOrThrow()) {
			case EQUAL:
				return equalOperand == null ? foreignKey.isNull() : foreignKey.equalTo(equalOperand);
			case IN:
				return inOperands.isEmpty() ? foreignKey.isNull() : foreignKey.in(inOperands);
			case NOT_EQUAL:
				return equalOperand == null ? foreignKey.isNotNull() : negation(foreignKey.notEqualTo(equalOperand), foreignKey);
			case NOT_IN:
				return inOperands.isEmpty() ? foreignKey.isNotNull() : negation(foreignKey.notIn(inOperands), foreignKey);
			default:
				throw new IllegalArgumentException("Unsupported operator: " + conditionModel.operator().get() + " for foreign key condition");
		}
	}

	private <T> Condition columnCondition(ConditionModel<T> conditionModel, Attribute<?> identifier) {
		Column<T> column = (Column<T>) identifier;
		if (comparisonMissingOperand(conditionModel)) {
			return all(entityDefinition.type());
		}
		ChronoUnit precision = precision(conditionModel, column);
		if (precision != null) {
			return temporalCondition(conditionModel, column, precision);
		}
		Operands<T> operands = conditionModel.operands();
		switch (conditionModel.operator().getOrThrow()) {
			case EQUAL:
				return equalCondition(conditionModel, column);
			case NOT_EQUAL:
				return notEqualCondition(conditionModel, column);
			case LESS_THAN:
				return column.lessThan(operands.upper().getOrThrow());
			case LESS_THAN_OR_EQUAL:
				return column.lessThanOrEqualTo(operands.upper().getOrThrow());
			case GREATER_THAN:
				return column.greaterThan(operands.lower().getOrThrow());
			case GREATER_THAN_OR_EQUAL:
				return column.greaterThanOrEqualTo(operands.lower().getOrThrow());
			case BETWEEN_EXCLUSIVE:
				return betweenExclusiveCondition(operands.lower().get(), operands.upper().get(), column);
			case BETWEEN:
				return betweenCondition(operands.lower().get(), operands.upper().get(), column);
			case NOT_BETWEEN_EXCLUSIVE:
				return negation(notBetweenExclusiveCondition(operands.lower().get(), operands.upper().get(), column), column);
			case NOT_BETWEEN:
				return negation(notBetweenCondition(operands.lower().get(), operands.upper().get(), column), column);
			case IN:
				return inCondition(conditionModel, column);
			case NOT_IN:
				return notInCondition(conditionModel, column);
			default:
				throw new IllegalArgumentException("Unknown operator: " + conditionModel.operator().get());
		}
	}

	/**
	 * A comparison without the operand it compares to, a between without either bound, compares to nothing,
	 * as in {@link ConditionModel#accepts(Object)}, where a missing equal or in operand means null.
	 */
	private static boolean comparisonMissingOperand(ConditionModel<?> conditionModel) {
		Operands<?> operands = conditionModel.operands();
		switch (conditionModel.operator().getOrThrow()) {
			case LESS_THAN:
			case LESS_THAN_OR_EQUAL:
				return operands.upper().isNull();
			case GREATER_THAN:
			case GREATER_THAN_OR_EQUAL:
				return operands.lower().isNull();
			case BETWEEN:
			case BETWEEN_EXCLUSIVE:
			case NOT_BETWEEN:
			case NOT_BETWEEN_EXCLUSIVE:
				return operands.lower().isNull() && operands.upper().isNull();
			default:
				return false;
		}
	}

	private static <T> Condition equalCondition(ConditionModel<T> conditionModel, Column<T> column) {
		T equalOperand = conditionModel.operands().equal().get();
		if (equalOperand == null) {
			return column.isNull();
		}
		if (column.type().isString()) {
			return singleStringEqualCondition(conditionModel, column, conditionModel.operands().equalWithWildcards());
		}
		if (column.type().isCharacter()) {
			return singleCharacterEqualCondition(conditionModel, column, (Character) equalOperand);
		}
		return column.equalTo(equalOperand);
	}

	private <T> Condition notEqualCondition(ConditionModel<T> conditionModel, Column<T> column) {
		T equalOperand = conditionModel.operands().equal().get();
		if (equalOperand == null) {
			return column.isNotNull();
		}
		if (column.type().isString()) {
			return negation(singleStringNotEqualCondition(conditionModel, column, conditionModel.operands().equalWithWildcards()), column);
		}
		if (column.type().isCharacter()) {
			return negation(singleCharacterNotEqualCondition(conditionModel, column, (Character) equalOperand), column);
		}
		return negation(column.notEqualTo(equalOperand), column);
	}

	private static <T> ColumnCondition<T> singleStringEqualCondition(ConditionModel<T> conditionModel,
																																	 Column<T> column, @Nullable String value) {
		boolean caseSensitive = conditionModel.caseSensitive().is();
		if (containsWildcard(value)) {
			String pattern = pattern(value);

			return (ColumnCondition<T>) (caseSensitive ? column.like(pattern) : column.likeIgnoreCase(pattern));
		}

		return caseSensitive ? column.equalTo((T) value) : (ColumnCondition<T>) column.equalToIgnoreCase(value);
	}

	private static <T> ColumnCondition<T> singleCharacterEqualCondition(ConditionModel<T> conditionModel,
																																			Column<T> column, Character value) {
		return conditionModel.caseSensitive().is() ? column.equalTo((T) value) : (ColumnCondition<T>) column.equalToIgnoreCase(value);
	}

	private static <T> ColumnCondition<T> singleStringNotEqualCondition(ConditionModel<T> conditionModel,
																																			Column<T> column, @Nullable String value) {
		boolean caseSensitive = conditionModel.caseSensitive().is();
		if (containsWildcard(value)) {
			String pattern = pattern(value);

			return (ColumnCondition<T>) (caseSensitive ? column.notLike(pattern) : column.notLikeIgnoreCase(pattern));
		}

		return caseSensitive ? column.notEqualTo((T) value) : (ColumnCondition<T>) column.notEqualToIgnoreCase(value);
	}

	private static <T> ColumnCondition<T> singleCharacterNotEqualCondition(ConditionModel<T> conditionModel,
																																				 Column<T> column, Character value) {
		return conditionModel.caseSensitive().is() ? column.notEqualTo((T) value) : (ColumnCondition<T>) column.notEqualToIgnoreCase(value);
	}

	/**
	 * A time or a date and time displayed in a pattern coarser than its values is compared as it is displayed, the way
	 * {@link ConditionModel#accepts(Object)} compares it: what the pattern does not show is left out of the operands,
	 * and a value matches an operand when it is within the period the operand stands for, a minute for a pattern to the
	 * minute, the period of an offset date and time or an instant being that of the display zone. Each operator is written in terms
	 * of the start and the end of the periods of its operands.
	 */
	private <T> Condition temporalCondition(ConditionModel<T> conditionModel, Column<T> column, ChronoUnit precision) {
		Operands<T> operands = conditionModel.operands();
		switch (conditionModel.operator().getOrThrow()) {
			case EQUAL:
				return operands.equal().optional()
								.map(equal -> period(column, equal, precision).within())
								.orElseGet(column::isNull);
			case NOT_EQUAL:
				return operands.equal().optional()
								.map(equal -> negation(period(column, equal, precision).outside(), column))
								.orElseGet(column::isNotNull);
			case LESS_THAN:
				return period(column, operands.upper().getOrThrow(), precision).before();
			case LESS_THAN_OR_EQUAL:
				return period(column, operands.upper().getOrThrow(), precision).through();
			case GREATER_THAN:
				return period(column, operands.lower().getOrThrow(), precision).after();
			case GREATER_THAN_OR_EQUAL:
				return period(column, operands.lower().getOrThrow(), precision).from();
			case BETWEEN:
			case BETWEEN_EXCLUSIVE:
			case NOT_BETWEEN:
			case NOT_BETWEEN_EXCLUSIVE:
				return temporalBetweenCondition(conditionModel, column, precision);
			case IN:
				return temporalInCondition(conditionModel, column, precision);
			case NOT_IN:
				return temporalNotInCondition(conditionModel, column, precision);
			default:
				throw new IllegalArgumentException("Unknown operator: " + conditionModel.operator().get());
		}
	}

	private <T> Condition temporalBetweenCondition(ConditionModel<T> conditionModel, Column<T> column, ChronoUnit precision) {
		T lowerOperand = conditionModel.operands().lower().get();
		T upperOperand = conditionModel.operands().upper().get();
		Period<T> lower = lowerOperand == null ? null : period(column, lowerOperand, precision);
		Period<T> upper = upperOperand == null ? null : period(column, upperOperand, precision);
		switch (conditionModel.operator().getOrThrow()) {
			case BETWEEN:
				if (lower == null || upper == null) {
					return lower == null && upper == null ? column.between(null, null) : lower == null ? upper.through() : lower.from();
				}
				return Condition.and(lower.from(), upper.through());
			case BETWEEN_EXCLUSIVE:
				if (lower == null || upper == null) {
					return lower == null && upper == null ? column.betweenExclusive(null, null) : lower == null ? upper.before() : lower.after();
				}
				return Condition.and(lower.after(), upper.before());
			case NOT_BETWEEN:
				// the complement of BETWEEN, a missing bound included
				if (lower == null || upper == null) {
					return negation(lower == null && upper == null ? column.notBetween(null, null) : lower == null ? upper.after() : lower.before(), column);
				}
				return negation(Condition.or(lower.before(), upper.after()), column);
			default:
				// the complement of BETWEEN_EXCLUSIVE, a missing bound included
				if (lower == null || upper == null) {
					return negation(lower == null && upper == null ? column.notBetweenExclusive(null, null) : lower == null ? upper.from() : lower.through(), column);
				}
				return negation(Condition.or(lower.through(), upper.from()), column);
		}
	}

	private <T> Condition temporalInCondition(ConditionModel<T> conditionModel, Column<T> column, ChronoUnit precision) {
		List<Condition> within = periods(conditionModel, column, precision).stream()
						.map(Period::within)
						.collect(toList());
		if (within.isEmpty()) {
			return column.isNull();
		}

		return within.size() == 1 ? within.get(0) : Condition.or(within);
	}

	private <T> Condition temporalNotInCondition(ConditionModel<T> conditionModel, Column<T> column, ChronoUnit precision) {
		List<Condition> outside = periods(conditionModel, column, precision).stream()
						.map(Period::outside)
						.collect(toList());
		if (outside.isEmpty()) {
			return column.isNotNull();
		}

		return negation(outside.size() == 1 ? outside.get(0) : Condition.and(outside), column);
	}

	// The periods of the in operands, those of the same period once
	private <T> Collection<Period<T>> periods(ConditionModel<T> conditionModel, Column<T> column, ChronoUnit precision) {
		Map<Object, Period<T>> periods = new LinkedHashMap<>();
		for (T operand : conditionModel.operands().in().get()) {
			Period<T> period = period(column, operand, precision);
			periods.putIfAbsent(period.start, period);
		}

		return periods.values();
	}

	private <T> Period<T> period(Column<T> column, T operand, ChronoUnit precision) {
		if (operand instanceof OffsetDateTime) {
			return displayedPeriod(column, ((OffsetDateTime) operand).atZoneSameInstant(zone), precision, ZonedDateTime::toOffsetDateTime);
		}
		if (operand instanceof Instant) {
			return displayedPeriod(column, ((Instant) operand).atZone(zone), precision, ZonedDateTime::toInstant);
		}
		Temporal start = truncate((Temporal) operand, precision);
		Temporal end = start.plus(1, precision);
		// A time is the only temporal type reaching here which wraps around on plus(), 23:59 plus a minute being 00:00,
		// its period then being the last of the day, with no end
		boolean lastOfDay = start instanceof LocalTime && !((LocalTime) end).isAfter((LocalTime) start);

		return new Period<>(column, (T) start, lastOfDay ? null : (T) end);
	}

	/**
	 * The period an offset date and time or an instant is displayed in, in the display zone, a day there being from its
	 * start to the start of the next one, 23 or 25 hours on the days of a change, an hour of a repeated hour being the
	 * one it is in.
	 * @param displayed the operand in the display zone
	 * @param type the operand's type from its value in the display zone
	 */
	private <T> Period<T> displayedPeriod(Column<T> column, ZonedDateTime displayed, ChronoUnit precision,
																				Function<ZonedDateTime, ?> type) {
		if (precision == ChronoUnit.DAYS) {
			LocalDate date = displayed.toLocalDate();

			return new Period<>(column, (T) type.apply(date.atStartOfDay(zone)),
							(T) type.apply(date.plusDays(1).atStartOfDay(zone)));
		}
		ZonedDateTime start = displayed.truncatedTo(precision);

		return new Period<>(column, (T) type.apply(start), (T) type.apply(start.plus(1, precision)));
	}

	private static Temporal truncate(Temporal temporal, ChronoUnit precision) {
		if (temporal instanceof LocalTime) {
			return ((LocalTime) temporal).truncatedTo(precision);
		}

		return ((LocalDateTime) temporal).truncatedTo(precision);
	}

	/**
	 * @return the unit of the periods the given condition compares by, null if it compares the values as they are,
	 * not being a time or a date and time, or its pattern displaying all of the value
	 */
	private static <T> @Nullable ChronoUnit precision(ConditionModel<T> conditionModel, Column<T> column) {
		if (!containsTime(column.type())) {
			return null;
		}
		ChronoUnit precision = precision(conditionModel.dateTimePattern().orElse(null));
		// a time displayed as none at all is left as it is, a date and time displayed as a date compared as one
		return precision == ChronoUnit.DAYS && column.type().isLocalTime() ? null : precision;
	}

	/**
	 * Note that {@code DefaultConditionModel} reads a pattern the same way, for {@link ConditionModel#accepts(Object)}.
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

	private static <T> boolean containsTime(Attribute.DataType<T> type) {
		return type.isLocalTime() || type.isLocalDateTime() || type.isOffsetDateTime() || type.isInstant();
	}

	private static <T> ColumnCondition<T> betweenExclusiveCondition(@Nullable T lower, @Nullable T upper, Column<T> column) {
		if (lower == null && upper != null) {
			return column.lessThan(upper);
		}
		if (upper == null && lower != null) {
			return column.greaterThan(lower);
		}

		return column.betweenExclusive(lower, upper);
	}

	private static <T> ColumnCondition<T> betweenCondition(@Nullable T lower, @Nullable T upper, Column<T> column) {
		if (lower == null && upper != null) {
			return column.lessThanOrEqualTo(upper);
		}
		if (upper == null && lower != null) {
			return column.greaterThanOrEqualTo(lower);
		}

		return column.between(lower, upper);
	}

	// the complement of betweenExclusiveCondition(), a missing bound included
	private static <T> ColumnCondition<T> notBetweenExclusiveCondition(@Nullable T lower, @Nullable T upper, Column<T> column) {
		if (lower == null && upper != null) {
			return column.greaterThanOrEqualTo(upper);
		}
		if (upper == null && lower != null) {
			return column.lessThanOrEqualTo(lower);
		}

		return column.notBetweenExclusive(lower, upper);
	}

	// the complement of betweenCondition(), a missing bound included
	private static <T> ColumnCondition<T> notBetweenCondition(@Nullable T lower, @Nullable T upper, Column<T> column) {
		if (lower == null && upper != null) {
			return column.greaterThan(upper);
		}
		if (upper == null && lower != null) {
			return column.lessThan(lower);
		}

		return column.notBetween(lower, upper);
	}

	private static <T> ColumnCondition<T> inCondition(ConditionModel<T> conditionModel, Column<T> column) {
		Set<T> operands = conditionModel.operands().in().get();
		if (operands.isEmpty()) {
			return column.isNull();
		}
		if (caseInsensitive(conditionModel, column)) {
			return column.inIgnoreCase(operands);
		}

		return column.in(operands);
	}

	private <T> Condition notInCondition(ConditionModel<T> conditionModel, Column<T> column) {
		Set<T> operands = conditionModel.operands().in().get();
		if (operands.isEmpty()) {
			return column.isNotNull();
		}
		if (caseInsensitive(conditionModel, column)) {
			return negation(column.notInIgnoreCase(operands), column);
		}

		return negation(column.notIn(operands), column);
	}

	private static boolean caseInsensitive(ConditionModel<?> conditionModel, Column<?> column) {
		return !conditionModel.caseSensitive().is() && (column.type().isString() || column.type().isCharacter());
	}

	/**
	 * A negation matches what its positive counterpart does not, null values included, whereas SQL excludes them.
	 * @return the given condition, also accepting null values in case the attribute is nullable
	 * @see EntityConditions#NEGATION_INCLUDES_NULL
	 */
	private Condition negation(Condition condition, Attribute<?> attribute) {
		if (!negationIncludesNull.contains(attribute)) {
			return condition;
		}
		if (attribute instanceof ForeignKey) {
			ForeignKey foreignKey = (ForeignKey) attribute;

			return entityDefinition.foreignKeys().nullable(foreignKey) ? Condition.or(condition, foreignKey.isNull()) : condition;
		}
		Column<?> column = (Column<?>) attribute;

		return entityDefinition.columns().definition(column).nullable() ? Condition.or(condition, column.isNull()) : condition;
	}

	private static boolean containsWildcard(@Nullable String value) {
		return value != null && value.contains(WILDCARD_CHARACTER);
	}

	/**
	 * The period an operand stands for, from its start up to its end, which the last period of the day of a time does not have.
	 * A value is at the operand when it is within the period, before it when before its start and after it when at or after its end.
	 */
	private static final class Period<T> {

		private final Column<T> column;
		private final T start;
		private final @Nullable T end;

		private Period(Column<T> column, T start, @Nullable T end) {
			this.column = column;
			this.start = start;
			this.end = end;
		}

		// before the operand
		private Condition before() {
			return column.lessThan(start);
		}

		// at the operand or after it
		private Condition from() {
			return column.greaterThanOrEqualTo(start);
		}

		// at the operand or before it, which every value is at the last period of the day
		private Condition through() {
			return end == null ? column.isNotNull() : column.lessThan(end);
		}

		// after the operand, which no value is at the last period of the day
		private Condition after() {
			return end == null ? Condition.and(column.lessThan(start), column.greaterThan(start)) : column.greaterThanOrEqualTo(end);
		}

		// at the operand
		private Condition within() {
			return end == null ? from() : Condition.and(from(), column.lessThan(end));
		}

		// not at the operand
		private Condition outside() {
			return end == null ? before() : Condition.or(before(), column.greaterThanOrEqualTo(end));
		}
	}

	static final class DefaultBuilder implements Builder {

		static final EntityTypeStep ENTITY_TYPE_STEP = new DefaultEntityTypeStep();

		private final EntityType entityType;
		private final EntityConnection connection;

		private final Set<Attribute<?>> excluded = new HashSet<>();
		private final Map<Column<?>, Consumer<?>> columnConditions = new HashMap<>();
		private final Map<ForeignKey, Consumer<ForeignKeyConditionModel.Builder>> foreignKeyConditions = new HashMap<>();

		private DefaultBuilder(EntityType entityType, EntityConnection connection) {
			this.entityType = entityType;
			this.connection = connection;
		}

		private static final class DefaultEntityTypeStep implements EntityTypeStep {

			@Override
			public ConnectionStep entityType(EntityType entityType) {
				return new DefaultConnectionStep(requireNonNull(entityType));
			}
		}

		private static final class DefaultConnectionStep implements ConnectionStep {

			private final EntityType entityType;

			private DefaultConnectionStep(EntityType entityType) {
				this.entityType = entityType;
			}

			@Override
			public Builder connection(EntityConnection connection) {
				return new DefaultBuilder(entityType, requireNonNull(connection));
			}
		}

		@Override
		public Builder exclude(Attribute<?>... attributes) {
			requireNonNull(attributes);
			excluded.clear();
			excluded.addAll(asList(attributes));
			return this;
		}

		@Override
		public <T> Builder condition(Column<T> column, Consumer<ColumnConditionModel.Builder<T>> condition) {
			columnConditions.put(requireNonNull(column), requireNonNull(condition));
			return this;
		}

		@Override
		public Builder condition(ForeignKey foreignKey, Consumer<ForeignKeyConditionModel.Builder> condition) {
			foreignKeyConditions.put(requireNonNull(foreignKey), requireNonNull(condition));
			return this;
		}

		@Override
		public EntityConditions build() {
			return new DefaultEntityConditions(this);
		}
	}

	private final class AggregateColumn implements Predicate<Attribute<?>> {

		@Override
		public boolean test(Attribute<?> attribute) {
			return (attribute instanceof Column) &&
							entityDefinition.columns().definition((Column<?>) attribute).aggregate();
		}
	}

	private static final class DefaultRequired implements Required {

		private final State required = State.state();
		private final Value<Predicate<EntityConditions>> predicate = Value.nonNull(conditions ->
						conditions.get().values().stream()
										.anyMatch(condition -> condition.enabled().is()));

		@Override
		public Value<Predicate<EntityConditions>> predicate() {
			return predicate;
		}

		@Override
		public boolean is() {
			return required.is();
		}

		@Override
		public void set(boolean value) {
			required.set(value);
		}

		@Override
		public void toggle() {
			required.toggle();
		}

		@Override
		public ObservableState not() {
			return required.not();
		}

		@Override
		public ObservableState observable() {
			return required.observable();
		}

		@Override
		public Observer<Boolean> observer() {
			return required.observer();
		}

		@Override
		public Value<Boolean> value() {
			return required.value();
		}

		@Override
		public void link(State originalState) {
			required.link(originalState);
		}

		@Override
		public void unlink(State originalState) {
			required.unlink(originalState);
		}

		@Override
		public boolean addValidator(Validator<? super Boolean> validator) {
			return required.addValidator(validator);
		}

		@Override
		public boolean removeValidator(Validator<? super Boolean> validator) {
			return required.removeValidator(validator);
		}

		@Override
		public String toString() {
			return required.toString();
		}
	}

	/**
	 * Whether the conditions differ from those of the query under way, or of the query last delivered when none is.
	 */
	private final class ModifiedState {

		private final State state = State.state();

		// Of the query last delivered, the conditions as created until there is one, null in case
		// the conditions could not be evaluated, in which case there is nothing to compare with
		private @Nullable ConditionState delivered;
		// Of the query under way, null when none is
		private @Nullable ConditionState pending;

		private ModifiedState() {
			this.delivered = conditionState();
		}

		private void set() {
			// The query under way is the one about to be presented
			ConditionState queried = pending == null ? delivered : pending;
			ConditionState current = conditionState();
			state.set(queried == null || current == null || !queried.equals(current));
		}

		private void prepared(ConditionState conditionState) {
			pending = conditionState;
			set();
		}

		private void delivered(ConditionState conditionState) {
			delivered = conditionState;
			if (pending == conditionState) {
				pending = null;
			}
			set();
		}

		private void failed(ConditionState conditionState) {
			// A query superseded before failing is no longer the one under way
			if (pending == conditionState) {
				pending = null;
				set();
			}
		}

		/**
		 * This runs on every condition change event, whereas the conditions themselves are only
		 * evaluated at query time. A condition which can not be evaluated is a state which is not comparable
		 * and therefore reported as modified, never thrown from here.
		 * @return the current condition state or null in case it can not be evaluated
		 */
		private @Nullable ConditionState conditionState() {
			try {
				return new ConditionState(where(), having());
			}
			catch (Exception e) {
				LOG.debug("Unable to create condition state", e);

				return null;
			}
		}
	}

	/**
	 * The conditions of a query, or as they are, compared by {@link #modified()}
	 */
	static final class ConditionState {

		private final Condition where;
		private final Condition having;

		private ConditionState(Condition where, Condition having) {
			this.where = where;
			this.having = having;
		}

		@Override
		public boolean equals(Object object) {
			if (object == null || getClass() != object.getClass()) {
				return false;
			}
			ConditionState that = (ConditionState) object;

			return Objects.equals(where, that.where) && Objects.equals(having, that.having);
		}

		@Override
		public int hashCode() {
			return Objects.hash(where, having);
		}
	}

	private Map<Attribute<?>, ConditionModel<?>> createConditions(DefaultBuilder builder) {
		validate(builder);
		Map<Attribute<?>, ConditionModel<?>> conditions = new HashMap<>();
		for (Column<?> column : entityDefinition.columns().get()) {
			if (!builder.excluded.contains(column)) {
				conditions.put(column, columnCondition(column, builder.columnConditions.get(column)));
			}
		}
		for (ForeignKey foreignKey : entityDefinition.foreignKeys().get()) {
			if (!builder.excluded.contains(foreignKey)) {
				conditions.put(foreignKey, foreignKeyCondition(foreignKey, builder.foreignKeyConditions.get(foreignKey)));
			}
		}

		return conditions;
	}

	private <T> ColumnConditionModel<T> columnCondition(Column<T> column, @Nullable Consumer<?> configuration) {
		DefaultColumnConditionModel.DefaultBuilder<T> builder = DefaultColumnConditionModel.builder(entityDefinition.columns().definition(column));
		if (configuration != null) {
			((Consumer<ColumnConditionModel.Builder<T>>) configuration).accept(builder);
		}
		if (builder.negationIncludesNull()) {
			negationIncludesNull.add(column);
		}

		return builder.build();
	}

	private ForeignKeyConditionModel foreignKeyCondition(ForeignKey foreignKey,
																											 @Nullable Consumer<ForeignKeyConditionModel.Builder> configuration) {
		DefaultForeignKeyConditionModel.DefaultBuilder builder = DefaultForeignKeyConditionModel.builder(foreignKey, connection);
		builder.caption(entityDefinition.foreignKeys().definition(foreignKey).caption());
		if (configuration != null) {
			configuration.accept(builder);
		}
		if (builder.negationIncludesNull()) {
			negationIncludesNull.add(foreignKey);
		}

		return builder.build();
	}

	private void validate(DefaultBuilder builder) {
		builder.excluded.forEach(this::validate);
		builder.columnConditions.keySet().forEach(this::validate);
		builder.foreignKeyConditions.keySet().forEach(this::validate);
		for (Attribute<?> attribute : builder.excluded) {
			if (builder.columnConditions.containsKey(attribute) || builder.foreignKeyConditions.containsKey(attribute)) {
				throw new IllegalArgumentException("Attribute " + attribute + " is both excluded and configured");
			}
		}
	}

	private void validate(Attribute<?> attribute) {
		if (!(attribute instanceof Column || attribute instanceof ForeignKey) || !entityDefinition.attributes().contains(attribute)) {
			throw new IllegalArgumentException(attribute + " is not a column or foreign key of " + entityDefinition.type());
		}
	}

	private static final class DefaultAdditional implements AdditionalConditions {

		private final ConditionValue where;
		private final ConditionValue having;

		private DefaultAdditional(EntityType entityType) {
			this.where = new DefaultAdditionalCondition(entityType);
			this.having = new DefaultAdditionalCondition(entityType);
		}

		@Override
		public ConditionValue where() {
			return where;
		}

		@Override
		public ConditionValue having() {
			return having;
		}
	}

	private static final class DefaultAdditionalCondition extends AbstractValue<Condition> implements ConditionValue {

		private @Nullable Condition condition;

		private final Value<Conjunction> conjunction = Value.nonNull(Conjunction.AND);

		private DefaultAdditionalCondition(EntityType entityType) {
			super(Notify.CHANGED);
			addValidator(condition -> {
				if (condition != null && !condition.entityType().equals(entityType)) {
					throw new IllegalArgumentException("Condition entity type " + condition.entityType() + ", " + entityType + " expected");
				}
			});
		}

		@Override
		public Value<Conjunction> conjunction() {
			return conjunction;
		}

		@Override
		protected @Nullable Condition getValue() {
			return condition;
		}

		@Override
		protected void setValue(@Nullable Condition condition) {
			this.condition = condition;
		}
	}
}
