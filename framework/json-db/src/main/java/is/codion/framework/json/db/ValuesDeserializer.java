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
package is.codion.framework.json.db;

import is.codion.framework.db.EntityConnection.Values;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.condition.Condition;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;

import java.io.IOException;
import java.io.Serial;

final class ValuesDeserializer extends StdDeserializer<Values> {

	@Serial
	private static final long serialVersionUID = 1;

	ValuesDeserializer() {
		super(Values.class);
	}

	@Override
	public Values deserialize(JsonParser parser, DeserializationContext ctxt) throws IOException {
		JsonNode jsonNode = ctxt.readTree(parser);
		Condition where = ctxt.readTreeAsValue(jsonNode.get("where"), Condition.class);
		EntityDefinition definition = ((Entities) ctxt.getAttribute(Entities.class)).definition(where.entityType());
		Attribute<?> attribute = definition.attributes().getOrThrow(jsonNode.get("column").asText());
		if (!(attribute instanceof Column)) {
			throw new IllegalArgumentException("Attribute " + attribute + " is not a column");
		}
		Values.Builder<?> builder = Values.of((Column<?>) attribute).where(where);
		JsonNode having = jsonNode.get("having");
		if (having != null) {
			builder.having(ctxt.readTreeAsValue(having, Condition.class));
		}
		JsonNode distinct = jsonNode.get("distinct");
		if (distinct != null && !distinct.isNull()) {
			builder.distinct(distinct.asBoolean());
		}
		JsonNode nulls = jsonNode.get("nulls");
		if (nulls != null && !nulls.isNull()) {
			builder.nulls(nulls.asBoolean());
		}
		JsonNode orderBy = jsonNode.get("orderBy");
		if (orderBy != null && !orderBy.isNull()) {
			builder.orderBy(SelectDeserializer.deserializeOrderBy(definition, orderBy));
		}
		JsonNode limit = jsonNode.get("limit");
		if (limit != null && !limit.isNull()) {
			builder.limit(limit.asInt());
		}
		JsonNode offset = jsonNode.get("offset");
		if (offset != null && !offset.isNull()) {
			builder.offset(offset.asInt());
		}
		JsonNode timeout = jsonNode.get("timeout");
		if (timeout != null && !timeout.isNull()) {
			builder.timeout(timeout.asInt());
		}

		return builder.build();
	}
}
