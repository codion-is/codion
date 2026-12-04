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
 * Copyright (c) 2023 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.model.condition;

import is.codion.common.reactive.event.Event;
import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.reactive.value.ValueSet;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static java.util.Collections.unmodifiableMap;
import static java.util.Objects.requireNonNull;

final class DefaultTableConditions<C> implements TableConditions<C> {

	private final Map<C, ConditionModel<?>> conditions;
	private final ValueSet<C> persist;
	private final ObservableState enabled;
	private final Event changed = Event.event();

	private boolean clearing = false;
	private boolean changedWhileClearing = false;

	DefaultTableConditions(Map<? extends C, ? extends ConditionModel<?>> conditionModels) {
		this.conditions = unmodifiableMap(new HashMap<>(requireNonNull(conditionModels)));
		this.persist = ValueSet.<C>builder()
						.validator(new PersistValidator())
						.build();
		this.enabled = State.or(conditions.values().stream()
						.map(ConditionModel::enabled)
						.collect(Collectors.toList()));
		this.conditions.values().forEach(condition ->
						condition.changed().addListener(this::conditionChanged));
	}

	@Override
	public void clear() {
		clearing = true;
		changedWhileClearing = false;
		try {
			conditions.entrySet().stream()
							.filter(entry -> !persist.contains(entry.getKey()))
							.map(Map.Entry::getValue)
							// a locked condition refuses to be cleared, which would leave the ones after it as they were
							.filter(condition -> !condition.locked().is())
							.forEach(ConditionModel::clear);
		}
		finally {
			clearing = false;
			if (changedWhileClearing) {
				changed.run();
			}
		}
	}

	// A clear is one change, notified when all the conditions have been cleared
	private void conditionChanged() {
		if (clearing) {
			changedWhileClearing = true;
		}
		else {
			changed.run();
		}
	}

	@Override
	public ObservableState enabled() {
		return enabled;
	}

	@Override
	public Map<C, ConditionModel<?>> get() {
		return conditions;
	}

	@Override
	public <T> ConditionModel<T> get(C identifier) {
		ConditionModel<T> condition = (ConditionModel<T>) conditions.get(requireNonNull(identifier));
		if (condition == null) {
			throw new IllegalArgumentException("No condition available for identifier: " + identifier);
		}

		return condition;
	}

	@Override
	public Sensor changed() {
		return changed.sensor();
	}

	@Override
	public ValueSet<C> persist() {
		return persist;
	}

	private final class PersistValidator implements Value.Validator<Set<C>> {

		@Override
		public void validate(Set<C> identifiers) {
			if (!conditions.keySet().containsAll(identifiers)) {
				Set<C> missing = new HashSet<>(identifiers);
				missing.removeAll(conditions.keySet());

				throw new IllegalArgumentException("Unknown condition identifier(s): " + missing);
			}
		}
	}
}
