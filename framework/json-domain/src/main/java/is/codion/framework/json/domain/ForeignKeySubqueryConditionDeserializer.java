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
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.entity.condition.ForeignKeySubqueryCondition;

import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;

import static java.util.Objects.requireNonNull;

final class ForeignKeySubqueryConditionDeserializer implements Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private final ConditionDeserializer conditionDeserializer;

	ForeignKeySubqueryConditionDeserializer(ConditionDeserializer conditionDeserializer) {
		this.conditionDeserializer = requireNonNull(conditionDeserializer);
	}

	ForeignKeySubqueryCondition deserialize(EntityDefinition definition, JsonNode conditionNode,
																					DeserializationContext context) throws IOException {
		Attribute<Entity> attribute = definition.attributes().getOrThrow(conditionNode.get("foreignKey").asText());
		ForeignKey foreignKey = (ForeignKey) attribute;
		Condition condition = conditionDeserializer.deserialize(definition.foreignKeys().referencedBy(foreignKey),
						conditionNode.get("condition"), context);
		Operator operator = Operator.valueOf(conditionNode.get("operator").asText());
		switch (operator) {
			case IN:
				return foreignKey.in(condition);
			case NOT_IN:
				return foreignKey.notIn(condition);
			default:
				throw new IllegalArgumentException("Unsupported foreign key subquery condition operator: " + operator);
		}
	}
}
