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
 * Copyright (c) 2019 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity.condition;

import is.codion.common.utilities.Conjunction;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.condition.Condition.Combination;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import static java.util.Collections.emptyList;
import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toList;

final class DefaultConditionCombination extends AbstractCondition implements Combination, Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private final List<Condition> conditions;
	private final Conjunction conjunction;

	DefaultConditionCombination(Conjunction conjunction, Collection<Condition> conditions) {
		super(entityType(conditions), columns(conjunction, conditions), values(conjunction, conditions));
		this.conjunction = requireNonNull(conjunction);
		this.conditions = unmodifiableList(new ArrayList<>(conditions));
	}

	@Override
	public Collection<Condition> conditions() {
		return conditions;
	}

	@Override
	public Conjunction conjunction() {
		return conjunction;
	}

	@Override
	public String string(Entities entities) {
		requireNonNull(entities);
		if (all(this)) {
			return "";
		}
		List<String> strings = conditions.stream()
						.map(condition -> string(condition, entities))
						.filter(string -> !string.isEmpty())
						.collect(toList());
		if (strings.isEmpty()) {
			return "";
		}
		if (strings.size() == 1) {
			return strings.get(0);
		}

		return strings.stream().collect(joining(toString(conjunction), "(", ")"));
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof DefaultConditionCombination)) {
			return false;
		}
		if (!super.equals(object)) {
			return false;
		}
		DefaultConditionCombination that = (DefaultConditionCombination) object;
		return conjunction == that.conjunction &&
						conditions.equals(that.conditions);
	}

	@Override
	public int hashCode() {
		return Objects.hash(super.hashCode(), conditions, conjunction);
	}

	@Override
	public String toString() {
		return "DefaultConditionCombination{" +
						"conditions=" + conditions +
						", conjunction=" + conjunction + "}";
	}

	private String string(Condition condition, Entities entities) {
		String string = condition.string(entities);
		if (string.isEmpty()) {
			// A custom condition specifying all entities, in an OR the others are kept, their values being bound
			return conjunction == Conjunction.OR ? "1 = 1" : "";
		}

		// The only one which may contain an OR not in parentheses
		return condition instanceof CustomCondition ? "(" + string + ")" : string;
	}

	private static String toString(Conjunction conjunction) {
		switch (conjunction) {
			case AND:
				return " AND ";
			case OR:
				return " OR ";
			default:
				throw new IllegalArgumentException("Unknown conjunction: " + conjunction);
		}
	}

	private static EntityType entityType(Collection<Condition> conditions) {
		if (requireNonNull(conditions).isEmpty()) {
			throw new IllegalArgumentException("One or more conditions must be specified for a condition combination");
		}
		EntityType entityType = conditions.iterator().next().entityType();
		for (Condition condition : conditions) {
			if (!condition.entityType().equals(entityType)) {
				throw new IllegalArgumentException("Conditions based on different entity types can not be combined: " +
								entityType + ", " + condition.entityType());
			}
		}

		return entityType;
	}

	private static List<?> values(Conjunction conjunction, Collection<Condition> conditions) {
		if (all(conjunction, conditions)) {
			return emptyList();
		}

		return conditions.stream()
						.flatMap(condition -> condition.values().stream())
						.collect(toList());
	}

	private static List<Column<?>> columns(Conjunction conjunction, Collection<Condition> conditions) {
		if (all(conjunction, conditions)) {
			return emptyList();
		}

		return conditions.stream()
						.flatMap(condition -> condition.columns().stream())
						.collect(toList());
	}

	// True if the condition specifies all entities, its string empty and without values: an OR one if any of its
	// conditions does, an AND one if all of them do
	private static boolean all(Condition condition) {
		if (condition instanceof Combination) {
			Combination combination = (Combination) condition;

			return all(combination.conjunction(), combination.conditions());
		}

		return condition instanceof All;
	}

	private static boolean all(Conjunction conjunction, Collection<Condition> conditions) {
		return conjunction == Conjunction.OR ?
						conditions.stream().anyMatch(DefaultConditionCombination::all) :
						conditions.stream().allMatch(DefaultConditionCombination::all);
	}
}
