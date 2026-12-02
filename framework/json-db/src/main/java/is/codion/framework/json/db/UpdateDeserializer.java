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
 * Copyright (c) 2020 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.json.db;

import is.codion.framework.db.EntityConnection.Update;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.condition.Condition;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;

import java.io.IOException;
import java.io.Serial;
import java.util.Map;

final class UpdateDeserializer extends StdDeserializer<Update> {

	@Serial
	private static final long serialVersionUID = 1;

	private final Entities entities;

	UpdateDeserializer(Entities entities) {
		super(Update.class);
		this.entities = entities;
	}

	@Override
	public Update deserialize(JsonParser parser, DeserializationContext ctxt)
					throws IOException {
		JsonNode jsonNode = ctxt.readTree(parser);
		Condition condition = ctxt.readTreeAsValue(jsonNode.get("condition"), Condition.class);
		EntityDefinition definition = entities.definition(condition.entityType());

		Update.Builder updateBuilder = Update.where(condition);
		JsonNode values = jsonNode.get("values");
		for (Map.Entry<String, JsonNode> field : values.properties()) {
			set(updateBuilder, (Column<?>) definition.attributes().getOrThrow(field.getKey()), field.getValue(), ctxt);
		}

		return updateBuilder.build();
	}

	private static <T> void set(Update.Builder updateBuilder, Column<T> column, JsonNode value,
															DeserializationContext context) throws IOException {
		updateBuilder.set(column, context.readTreeAsValue(value, column.type().get()));
	}
}
