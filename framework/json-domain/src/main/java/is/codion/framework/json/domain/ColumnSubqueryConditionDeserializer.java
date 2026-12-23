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
 * Copyright (c) 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.json.domain;

import is.codion.common.utilities.Operator;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.condition.ColumnSubqueryCondition;
import is.codion.framework.domain.entity.condition.Condition;

import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;

import static java.util.Objects.requireNonNull;

final class ColumnSubqueryConditionDeserializer implements Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private final ConditionDeserializer conditionDeserializer;
	private final Entities entities;

	ColumnSubqueryConditionDeserializer(ConditionDeserializer conditionDeserializer, Entities entities) {
		this.conditionDeserializer = requireNonNull(conditionDeserializer);
		this.entities = requireNonNull(entities);
	}

	<T> ColumnSubqueryCondition<T> deserialize(EntityDefinition definition, JsonNode conditionNode,
																						 DeserializationContext context) throws IOException {
		Condition condition = conditionDeserializer.deserialize(conditionNode.get("condition"), context);
		Column<T> column = column(definition, conditionNode.get("column"));
		Column<T> source = column(entities.definition(condition.entityType()), conditionNode.get("source"));
		Operator operator = Operator.valueOf(conditionNode.get("operator").asText());
		switch (operator) {
			case IN:
				return column.in(source, condition);
			case NOT_IN:
				return column.notIn(source, condition);
			default:
				throw new IllegalArgumentException("Unsupported column subquery condition operator: " + operator);
		}
	}

	private static <T> Column<T> column(EntityDefinition definition, JsonNode columnNode) {
		Attribute<T> attribute = definition.attributes().getOrThrow(columnNode.asText());

		return (Column<T>) attribute;
	}
}
