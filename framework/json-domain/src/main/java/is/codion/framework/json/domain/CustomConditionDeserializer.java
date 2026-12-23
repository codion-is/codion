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
package is.codion.framework.json.domain;

import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.condition.CustomCondition;

import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import static java.util.Objects.requireNonNull;

final class CustomConditionDeserializer implements Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private final Entities entities;

	CustomConditionDeserializer(Entities entities) {
		this.entities = requireNonNull(entities);
	}

	CustomCondition deserialize(EntityDefinition definition, JsonNode conditionNode,
															DeserializationContext context) throws IOException {
		String conditionTypeName = conditionNode.get("conditionType").asText();
		List<Column<?>> columns = new ArrayList<>();
		for (JsonNode columnNode : conditionNode.get("columns")) {
			columns.add((Column<?>) entities.definition(columnNode.get("entityType").asText())
							.attributes().getOrThrow(columnNode.get("column").asText()));
		}
		JsonNode valuesNode = conditionNode.get("values");
		List<Object> values = new ArrayList<>();
		int columnIndex = 0;
		for (JsonNode valueNode : valuesNode) {
			values.add(context.readTreeAsValue(valueNode, columns.get(columnIndex++).type().get()));
		}

		return definition.type().conditionType(conditionTypeName).get(columns, values);
	}
}
