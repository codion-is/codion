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

import is.codion.framework.domain.entity.condition.ForeignKeySubqueryCondition;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.SerializerProvider;

import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;

import static java.util.Objects.requireNonNull;

final class ForeignKeySubqueryConditionSerializer implements Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private final ConditionSerializer conditionSerializer;

	ForeignKeySubqueryConditionSerializer(ConditionSerializer conditionSerializer) {
		this.conditionSerializer = requireNonNull(conditionSerializer);
	}

	void serialize(ForeignKeySubqueryCondition condition, JsonGenerator generator, SerializerProvider provider) throws IOException {
		generator.writeStartObject();
		generator.writeStringField("type", "foreignKeySubquery");
		generator.writeStringField("foreignKey", condition.foreignKey().name());
		generator.writeStringField("operator", condition.operator().name());
		generator.writeFieldName("condition");
		conditionSerializer.serializeCondition(condition.condition(), generator, provider);
		generator.writeEndObject();
	}
}
