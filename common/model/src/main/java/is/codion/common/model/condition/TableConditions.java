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

import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.value.ValueSet;

import java.util.Map;
import java.util.function.Consumer;

import static java.util.Objects.requireNonNull;

/**
 * Manages a set of {@link ConditionModel}s for table columns.
 * @param <C> the condition identifier type
 * @see #tableConditions(Map)
 */
public interface TableConditions<C> {

	/**
	 * @return an unmodifiable view of the available condition models
	 */
	Map<C, ConditionModel<?>> get();

	/**
	 * The condition model associated with {@code identifier}
	 * @param <T> the condition value type
	 * @param identifier the identifier for which to retrieve the {@link ConditionModel}
	 * @return the {@link ConditionModel} associated with the given identifier
	 * @throws IllegalArgumentException in case no condition model exists for the given identifier
	 */
	<T> ConditionModel<T> get(C identifier);

	/**
	 * Clears the search state of all non-persistent condition models, disables them and
	 * resets the operator to its initial one. A {@link ConditionModel#locked() locked} condition model
	 * is left as it is, as a persistent one.
	 * @see #persist()
	 */
	void clear();

	/**
	 * @return an {@link ObservableState} enabled when any of the underlying condition models are enabled
	 */
	ObservableState enabled();

	/**
	 * Notified each time one of the condition models changes, and once for a {@link #clear()},
	 * when the condition models have all been cleared, if any of them changed.
	 * @return a sensor notified each time the condition changes
	 */
	Sensor changed();

	/**
	 * @return a {@link ValueSet} controlling the identifiers of conditions which should persist when this condition model is cleared
	 * @see #clear()
	 */
	ValueSet<C> persist();

	/**
	 * Instantiates a new {@link TableConditions}
	 * @param conditionModels the condition models mapped to their respective column identifiers
	 * @param <C> the condition identifier type
	 * @return a new {@link TableConditions}
	 */
	static <C> TableConditions<C> tableConditions(Map<? extends C, ? extends ConditionModel<?>> conditionModels) {
		return new DefaultTableConditions<>(requireNonNull(conditionModels));
	}

	/**
	 * Builds a {@link TableConditions}, providing a condition model for each identifier, initialized with its defaults.
	 * @param <C> the condition identifier type
	 */
	interface Builder<C> {

		/**
		 * Excludes the given conditions, no condition model being created for them, replacing those excluded before.
		 * @param identifiers the identifiers of the conditions to exclude
		 * @return this builder
		 */
		Builder<C> exclude(C... identifiers);

		/**
		 * Configures the condition model for the given identifier, the builder received being initialized with its
		 * defaults. Replaces any previous configuration of the given identifier.
		 * @param identifier the condition identifier
		 * @param condition configures the condition model builder
		 * @param <T> the condition value type
		 * @return this builder
		 */
		<T> Builder<C> condition(C identifier, Consumer<ConditionModel.Builder<T>> condition);

		/**
		 * @return a new {@link TableConditions} instance
		 * @throws IllegalArgumentException in case an excluded or configured identifier has no condition model,
		 * or is both excluded and configured
		 */
		TableConditions<C> build();
	}
}
