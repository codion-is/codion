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
 * Copyright (c) 2025 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.model;

import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.Operator;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.condition.Condition;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

/**
 * A foreign key condition model, the operands being entities of the referenced type.
 * <p>The operand components are based on the models provided by {@link #models()}, a combo box model and
 * a search model per operand, each created on first access. The operands are plain values, independent of
 * these models, a component based on one must be linked to the operand it edits, {@link Operands#equal()}
 * or {@link Operands#in()}. Entities of the referenced type updated or deleted are replaced in, or removed
 * from, the operands, via {@link PersistenceEvents}. This leaves the condition enabled or disabled as it was,
 * as does a {@link #link(ForeignKeyConditionModel) link} dropping operands, unless the operator is left without
 * the operand it had, the condition then being disabled. A {@link #locked() locked} condition keeps its operands,
 * a deleted entity and one its master no longer refers to included, an updated entity being replaced regardless.
 * @see EntityConditions.Builder#condition(ForeignKey, java.util.function.Consumer)
 */
public interface ForeignKeyConditionModel extends AttributeConditionModel<Entity> {

	@Override
	ForeignKey attribute();

	/**
	 * @return the models the operand components are based on
	 */
	Models models();

	/**
	 * Links this condition to the given master condition, the referenced entities offered by the {@link #models()}
	 * restricted to those referring, via the given foreign key of the referenced entity, to the entities the master
	 * condition refers to, the EQUAL operand or the IN operands, none when the master condition is disabled or its
	 * operator negated. The operands of this condition no longer referred to are dropped.
	 * @param master the master condition
	 * @param foreignKey the foreign key of the referenced entity, referencing the referenced entity type of the master condition
	 * @return the link, controlling the strictness of the filtering
	 * @throws IllegalArgumentException in case the given foreign key is not one of the referenced entity or does not reference
	 * the referenced entity type of the master condition, or the master condition is this condition
	 * @throws IllegalStateException in case this condition is already linked on the given foreign key
	 * @see ForeignKeyFilter
	 */
	Link link(ForeignKeyConditionModel master, ForeignKey foreignKey);

	/**
	 * Links this condition to the given master condition, the referenced entity having exactly one foreign key
	 * referencing the referenced entity type of the master condition.
	 * @param master the master condition
	 * @return the link, controlling the strictness of the filtering
	 * @throws IllegalArgumentException in case the referenced entity has none or several foreign keys referencing
	 * the referenced entity type of the master condition, or the master condition is this condition
	 * @throws IllegalStateException in case this condition is already linked on the foreign key
	 * @see #link(ForeignKeyConditionModel, ForeignKey)
	 */
	Link link(ForeignKeyConditionModel master);

	/**
	 * A link to a master condition.
	 * @see ForeignKeyConditionModel#link(ForeignKeyConditionModel, ForeignKey)
	 */
	interface Link {

		/**
		 * Controls whether the filtering is strict, true by default, applied to the filters of all the models.
		 * @return the {@link State} controlling whether the filtering is strict
		 * @see ForeignKeyFilter#strict()
		 */
		State strict();
	}

	/**
	 * Provides the models the operand components are based on, each created on first access.
	 * <p>Note that the selection of these models is not the operand, a component based on one must be
	 * linked to the operand it edits. The EQUAL and IN operands have models of their own, since the
	 * components for both operands exist at the same time.
	 */
	interface Models {

		/**
		 * @return the models the EQUAL operand components are based on
		 */
		Operand equal();

		/**
		 * @return the models the IN operand components are based on
		 */
		Operand in();

		/**
		 * Restricts the referenced entities offered by the models, applied to each model, created or not.
		 * Note that a condition set directly on a model is left alone until this one is set.
		 * @return the {@link Value} controlling the condition restricting the referenced entities
		 * @see EntityComboBoxModel#condition()
		 * @see EntitySearchModel#condition()
		 */
		Value<Supplier<Condition>> condition();

		/**
		 * The models the components of an operand are based on, each created on first access.
		 */
		interface Operand {

			/**
			 * @return the combo box model, created on first access
			 * @throws IllegalStateException in case the model supplied is the one of the other operand
			 */
			EntityComboBoxModel comboBoxModel();

			/**
			 * @return the search model, created on first access
			 * @throws IllegalStateException in case the model supplied is the one of the other operand
			 */
			EntitySearchModel searchModel();
		}
	}

	/**
	 * A builder for a {@link ForeignKeyConditionModel}.
	 */
	interface Builder {

		/**
		 * Supplies the combo box models, called once per operand, on first access, a separate instance per operand.
		 * Defaults to a combo box model of the referenced entities, including null.
		 * @param comboBoxModel supplies the combo box models
		 * @return this builder
		 * @see Models.Operand#comboBoxModel()
		 */
		Builder comboBoxModel(Supplier<EntityComboBoxModel> comboBoxModel);

		/**
		 * Supplies the search models, called once per operand, on first access, a separate instance per operand.
		 * Defaults to a search model of the referenced entities.
		 * @param searchModel supplies the search models
		 * @return this builder
		 * @see Models.Operand#searchModel()
		 */
		Builder searchModel(Supplier<EntitySearchModel> searchModel);

		/**
		 * Sets the available operators, a subset of {@link Operator#EQUAL}, {@link Operator#NOT_EQUAL},
		 * {@link Operator#IN} and {@link Operator#NOT_IN}, which is the default.
		 * @param operators the available operators
		 * @return this builder
		 * @throws IllegalArgumentException in case of an empty list or an operator not supported by a foreign key condition
		 */
		Builder operators(List<Operator> operators);

		/**
		 * Sets the initial operator, the one {@link ForeignKeyConditionModel#clear()} reverts to.
		 * Defaults to the first of the available {@link #operators(List)}.
		 * @param operator the initial operator, must be one of the available operators
		 * @return this builder
		 */
		Builder operator(Operator operator);

		/**
		 * Specifies whether the negative operators include null values when translated to a query condition,
		 * matching exactly the rows their positive counterparts do not, instead of following SQL,
		 * only affecting a nullable foreign key, {@link EntityConditions#NEGATION_INCLUDES_NULL} by default.
		 * @param negationIncludesNull true if the negative operators should include null values
		 * @return this builder
		 */
		Builder negationIncludesNull(boolean negationIncludesNull);

		/**
		 * @param caption the caption to associate with the condition model, the foreign key caption for example
		 * @return this builder
		 * @see ForeignKeyConditionModel#caption()
		 */
		Builder caption(@Nullable String caption);

		/**
		 * @return a new {@link ForeignKeyConditionModel} instance
		 * @throws IllegalArgumentException in case the initial operator is not one of the available operators
		 */
		ForeignKeyConditionModel build();
	}
}
