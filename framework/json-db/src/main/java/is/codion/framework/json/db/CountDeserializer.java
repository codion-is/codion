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
package is.codion.framework.json.db;

import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.domain.entity.condition.Condition;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;

import java.io.IOException;
import java.io.Serial;

final class CountDeserializer extends StdDeserializer<Count> {

	@Serial
	private static final long serialVersionUID = 1;

	CountDeserializer() {
		super(Count.class);
	}

	@Override
	public Count deserialize(JsonParser parser, DeserializationContext ctxt) throws IOException {
		JsonNode jsonNode = ctxt.readTree(parser);
		Condition where = ctxt.readTreeAsValue(jsonNode.get("where"), Condition.class);
		Condition having = ctxt.readTreeAsValue(jsonNode.get("having"), Condition.class);

		return Count.where(where)
						.having(having)
						.build();
	}
}
