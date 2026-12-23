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

import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.condition.CustomCondition;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.SerializerProvider;

import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;

final class CustomConditionSerializer implements Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	void serialize(CustomCondition condition, JsonGenerator generator, SerializerProvider provider) throws IOException {
		generator.writeStartObject();
		generator.writeStringField("type", "custom");
		generator.writeStringField("conditionType", condition.conditionType().name());
		generator.writeArrayFieldStart("columns");
		for (Column<?> column : condition.columns()) {
			// with its entity type, a custom condition's columns not necessarily those of the entity it is on
			generator.writeStartObject();
			generator.writeStringField("entityType", column.entityType().name());
			generator.writeStringField("column", column.name());
			generator.writeEndObject();
		}
		generator.writeEndArray();
		generator.writeFieldName("values");
		provider.defaultSerializeValue(condition.values(), generator);
		generator.writeEndObject();
	}
}
