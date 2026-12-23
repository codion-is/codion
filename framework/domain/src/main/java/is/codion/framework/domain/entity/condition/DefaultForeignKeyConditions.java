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
package is.codion.framework.domain.entity.condition;

import is.codion.common.utilities.Operator;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKey.Reference;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static is.codion.common.utilities.Conjunction.AND;
import static is.codion.common.utilities.Conjunction.OR;
import static is.codion.common.utilities.Operator.EQUAL;
import static is.codion.common.utilities.Operator.NOT_EQUAL;
import static java.util.Arrays.asList;
import static java.util.Objects.requireNonNull;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;

final class DefaultForeignKeyConditions implements ForeignKeyConditions {

	private final ForeignKey foreignKey;

	DefaultForeignKeyConditions(ForeignKey foreignKey) {
		this.foreignKey = requireNonNull(foreignKey);
	}

	@Override
	public Condition equalTo(@Nullable Entity value) {
		if (value == null) {
			return isNull();
		}
		List<Reference<?>> references = foreignKey.references();
		if (references.size() == 1) {
			Reference<Object> reference = (Reference<Object>) references.get(0);

			return new DefaultColumnConditions<>(reference.column()).equalTo(value.get(reference.referenced()));
		}

		List<Condition> conditions = references.stream()
						.map(reference -> (Reference<Object>) reference)
						.map(reference -> new DefaultColumnConditions<>(reference.column()).equalTo(value.get(reference.referenced())))
						.collect(toList());

		return new DefaultConditionCombination(AND, conditions);
	}

	@Override
	public Condition notEqualTo(@Nullable Entity value) {
		if (value == null) {
			return isNotNull();
		}

		List<Reference<?>> references = foreignKey.references();
		if (references.size() == 1) {
			Reference<Object> reference = (Reference<Object>) references.get(0);

			return new DefaultColumnConditions<>(reference.column()).notEqualTo(value.get(reference.referenced()));
		}

		List<Condition> conditions = references.stream()
						.map(reference -> (Reference<Object>) reference)
						.map(reference -> new DefaultColumnConditions<>(reference.column()).notEqualTo(value.get(reference.referenced())))
						.collect(toList());

		// different in any of the columns
		return referencing(new DefaultConditionCombination(OR, conditions));
	}

	@Override
	public Condition in(Entity... values) {
		return in(asList(requireNonNull(values)));
	}

	@Override
	public Condition notIn(Entity... values) {
		return notIn(asList(requireNonNull(values)));
	}

	@Override
	public Condition in(Collection<Entity> values) {
		return foreignKeyCondition(foreignKey, EQUAL, createValueMaps(values));
	}

	@Override
	public Condition notIn(Collection<Entity> values) {
		Condition notIn = foreignKeyCondition(foreignKey, NOT_EQUAL, createValueMaps(values));

		return foreignKey.references().size() == 1 ? notIn : referencing(notIn);
	}

	@Override
	public ForeignKeySubqueryCondition in(Condition condition) {
		return new DefaultForeignKeySubqueryCondition(foreignKey, Operator.IN, condition);
	}

	@Override
	public ForeignKeySubqueryCondition notIn(Condition condition) {
		return new DefaultForeignKeySubqueryCondition(foreignKey, Operator.NOT_IN, condition);
	}

	@Override
	public Condition isNull() {
		List<Column<?>> columns = foreignKey.references().stream()
						.map(Reference::column)
						.collect(toList());
		if (columns.size() == 1) {
			Column<Object> column = (Column<Object>) columns.get(0);

			return new DefaultColumnConditions<>(column).isNull();
		}

		List<Condition> conditions = columns.stream()
						.map(column -> (Column<Object>) column)
						.map(column -> new DefaultColumnConditions<>(column).isNull())
						.collect(toList());

		// a reference missing any of its columns references nothing
		return new DefaultConditionCombination(OR, conditions);
	}

	@Override
	public Condition isNotNull() {
		List<Column<?>> columns = foreignKey.references().stream()
						.map(Reference::column)
						.collect(toList());
		if (columns.size() == 1) {
			Column<Object> column = (Column<Object>) columns.get(0);

			return new DefaultColumnConditions<>(column).isNotNull();
		}

		List<Condition> conditions = columns.stream()
						.map(column -> (Column<Object>) column)
						.map(column -> new DefaultColumnConditions<>(column).isNotNull())
						.collect(toList());

		return new DefaultConditionCombination(AND, conditions);
	}

	// A reference missing any of its columns references nothing, where another of its columns may differ
	private Condition referencing(Condition different) {
		return new DefaultConditionCombination(AND, asList(isNotNull(), different));
	}

	private List<Map<Column<?>, ?>> createValueMaps(Collection<Entity> values) {
		List<Column<?>> referencedColumns = foreignKey.references().stream()
						.map(Reference::referenced)
						.collect(toList());

		return values.stream()
						.map(entity -> valueMap(entity, referencedColumns))
						.collect(toList());
	}

	static Condition compositeEqualCondition(Entity.Key firstKey, Collection<Entity.Key> keys) {
		return compositeKeyCondition(firstKey.columns().stream()
						.collect(toMap(identity(), identity())), EQUAL, keys.stream()
						.map(key -> {//can't use stream and toMap() due to possible null values
							Map<Column<?>, @Nullable Object> valueMap = new HashMap<>();
							key.columns().forEach(column -> valueMap.put(column, key.get(column)));

							return valueMap;
						})
						.collect(toList()));
	}

	static Condition compositeKeyCondition(Map<Column<?>, Column<?>> columnReferenceMap,
																				 Operator operator, List<Map<Column<?>, ?>> valueMaps) {
		if (valueMaps.size() == 1) {
			return compositeEqualCondition(columnReferenceMap, operator, valueMaps.get(0));
		}

		List<Condition> conditions = valueMaps.stream()
						.map(valueMap -> compositeEqualCondition(columnReferenceMap, operator, valueMap))
						.collect(toList());

		// equal to any of the keys, or different from each of them
		return new DefaultConditionCombination(operator == NOT_EQUAL ? AND : OR, conditions);
	}

	static Condition compositeEqualCondition(Map<Column<?>, Column<?>> columnReferenceMap,
																					 Operator operator, Map<Column<?>, ?> valueMap) {
		List<Condition> conditions = columnReferenceMap.entrySet().stream()
						.map(entry -> equalCondition(entry.getKey(), operator, valueMap.get(entry.getValue())))
						.collect(toList());

		// equal in each of the columns, or different in any of them
		return new DefaultConditionCombination(operator == NOT_EQUAL ? OR : AND, conditions);
	}

	private static Condition foreignKeyCondition(ForeignKey foreignKey, Operator operator,
																							 List<Map<Column<?>, ?>> valueMaps) {
		if (foreignKey.references().size() > 1) {
			return compositeKeyCondition(columnReferenceMap(foreignKey.references()), operator, valueMaps);
		}

		List<Object> values = valueMaps.stream()
						.map(map -> map.get(foreignKey.references().get(0).referenced()))
						.collect(toList());

		return inCondition(foreignKey.references().get(0), operator, values);
	}

	private static Map<Column<?>, Column<?>> columnReferenceMap(List<Reference<?>> references) {
		return references.stream()
						.collect(toMap(Reference::column, Reference::referenced, (column, column2) -> column, LinkedHashMap::new));
	}

	private static Map<Column<?>, @Nullable Object> valueMap(Entity entity, List<Column<?>> columns) {
		//can't use stream and toMap() due to possible null values
		Map<Column<?>, @Nullable Object> valueMap = new HashMap<>();
		columns.forEach(column -> valueMap.put(column, value(entity, column)));

		return valueMap;
	}

	/**
	 * <p>Returns the entity's value for the given referenced column, rejecting an entity which does not
	 * provide one for a non-nullable column - one which has not been inserted being the common case.
	 * <p>The rule mirrors {@link Entity.Key#present()}: a null in a <em>nullable</em> referenced column
	 * is a legitimate value, and is expressed as IS NULL, which a composite condition can do just as
	 * {@link #equalTo(Entity)} does. A single reference ends up in {@link ColumnConditions#in(Collection)},
	 * which rejects the null, an IN condition being unable to express one.
	 */
	private static @Nullable Object value(Entity entity, Column<?> column) {
		Object value = entity.get(column);
		if (value == null && !entity.definition().columns().definition(column).nullable()) {
			throw new NullPointerException("IN or NOT_IN condition values must exist: " + column + " is null");
		}

		return value;
	}

	private static ColumnCondition<Object> inCondition(Reference<?> reference, Operator operator, List<Object> values) {
		Column<Object> column = (Column<Object>) reference.column();
		switch (operator) {
			case EQUAL:
				return column.in(values);
			case NOT_EQUAL:
				return column.notIn(values);
			default:
				throw new IllegalArgumentException("Unsupported operator: " + operator);
		}
	}

	private static Condition equalCondition(Column<?> conditionColumn, Operator operator, Object value) {
		Column<Object> column = (Column<Object>) conditionColumn;
		switch (operator) {
			case EQUAL:
				return column.equalTo(value);
			case NOT_EQUAL:
				return column.notEqualTo(value);
			default:
				throw new IllegalArgumentException("Unsupported operator: " + operator);
		}
	}
}
