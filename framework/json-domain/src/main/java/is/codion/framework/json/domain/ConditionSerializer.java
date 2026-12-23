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

import is.codion.framework.domain.entity.condition.ColumnCondition;
import is.codion.framework.domain.entity.condition.ColumnSubqueryCondition;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.entity.condition.Condition.All;
import is.codion.framework.domain.entity.condition.Condition.Combination;
import is.codion.framework.domain.entity.condition.CustomCondition;
import is.codion.framework.domain.entity.condition.ForeignKeySubqueryCondition;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;

import java.io.IOException;
import java.io.Serial;

final class ConditionSerializer extends StdSerializer<Condition> {

	@Serial
	private static final long serialVersionUID = 1;

	private final ColumnConditionSerializer columnConditionSerializer;
	private final ConditionCombinationSerializer conditionCombinationSerializer;
	private final ColumnSubqueryConditionSerializer columnSubqueryConditionSerializer;
	private final ForeignKeySubqueryConditionSerializer foreignKeySubqueryConditionSerializer;
	private final CustomConditionSerializer customConditionSerializer;

	ConditionSerializer() {
		super(Condition.class);
		this.columnConditionSerializer = new ColumnConditionSerializer();
		this.conditionCombinationSerializer = new ConditionCombinationSerializer(this);
		this.columnSubqueryConditionSerializer = new ColumnSubqueryConditionSerializer(this);
		this.foreignKeySubqueryConditionSerializer = new ForeignKeySubqueryConditionSerializer(this);
		this.customConditionSerializer = new CustomConditionSerializer();
	}

	@Override
	public void serialize(Condition condition, JsonGenerator generator,
												SerializerProvider provider) throws IOException {
		generator.writeStartObject();
		generator.writeStringField("entityType", condition.entityType().name());
		generator.writeFieldName("condition");
		serializeCondition(condition, generator, provider);
		generator.writeEndObject();
	}

	void serializeCondition(Condition condition, JsonGenerator generator, SerializerProvider provider) throws IOException {
		if (condition instanceof Combination) {
			Combination combination = (Combination) condition;
			conditionCombinationSerializer.serialize(combination, generator, provider);
		}
		else if (condition instanceof ColumnCondition) {
			ColumnCondition<?> columnCondition = (ColumnCondition<?>) condition;
			columnConditionSerializer.serialize(columnCondition, generator, provider);
		}
		else if (condition instanceof ColumnSubqueryCondition) {
			ColumnSubqueryCondition<?> columnSubqueryCondition = (ColumnSubqueryCondition<?>) condition;
			columnSubqueryConditionSerializer.serialize(columnSubqueryCondition, generator, provider);
		}
		else if (condition instanceof ForeignKeySubqueryCondition) {
			ForeignKeySubqueryCondition foreignKeySubqueryCondition = (ForeignKeySubqueryCondition) condition;
			foreignKeySubqueryConditionSerializer.serialize(foreignKeySubqueryCondition, generator, provider);
		}
		else if (condition instanceof CustomCondition) {
			CustomCondition customCondition = (CustomCondition) condition;
			customConditionSerializer.serialize(customCondition, generator, provider);
		}
		else if (condition instanceof All) {
			generator.writeStartObject();
			generator.writeStringField("type", "all");
			generator.writeStringField("entityType", condition.entityType().name());
			generator.writeEndObject();
		}
		else {
			throw new IllegalArgumentException("Unknown condition type: " + condition.getClass());
		}
	}
}
