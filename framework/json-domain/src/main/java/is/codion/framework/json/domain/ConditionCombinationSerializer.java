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

import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.entity.condition.Condition.Combination;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.SerializerProvider;

import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;

import static java.util.Objects.requireNonNull;

final class ConditionCombinationSerializer implements Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private final ConditionSerializer conditionSerializer;

	ConditionCombinationSerializer(ConditionSerializer conditionSerializer) {
		this.conditionSerializer = requireNonNull(conditionSerializer);
	}

	void serialize(Combination combination, JsonGenerator generator, SerializerProvider provider) throws IOException {
		generator.writeStartObject();
		generator.writeStringField("type", "combination");
		generator.writeStringField("conjunction", combination.conjunction().name());
		generator.writeArrayFieldStart("conditions");
		for (Condition condition : combination.conditions()) {
			conditionSerializer.serializeCondition(condition, generator, provider);
		}
		generator.writeEndArray();
		generator.writeEndObject();
	}
}
