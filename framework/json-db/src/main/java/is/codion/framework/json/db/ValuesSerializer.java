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
import is.codion.framework.domain.entity.OrderBy;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;

import java.io.IOException;
import java.io.Serial;

final class ValuesSerializer extends StdSerializer<Values> {

	@Serial
	private static final long serialVersionUID = 1;

	ValuesSerializer() {
		super(Values.class);
	}

	@Override
	public void serialize(Values values, JsonGenerator generator, SerializerProvider provider) throws IOException {
		generator.writeStartObject();
		generator.writeStringField("column", values.column().name());
		generator.writeFieldName("where");
		provider.defaultSerializeValue(values.where(), generator);
		generator.writeFieldName("having");
		provider.defaultSerializeValue(values.having(), generator);
		Boolean distinct = (Boolean) values.distinct().orElse(null);
		if (distinct != null) {
			generator.writeBooleanField("distinct", distinct);
		}
		Boolean nulls = (Boolean) values.nulls().orElse(null);
		if (nulls != null) {
			generator.writeBooleanField("nulls", nulls);
		}
		OrderBy orderBy = (OrderBy) values.orderBy().orElse(null);
		if (orderBy != null) {
			SelectSerializer.writeOrderBy(generator, orderBy);
		}
		int limit = values.limit().orElse(-1);
		if (limit != -1) {
			generator.writeNumberField("limit", limit);
		}
		int offset = values.offset().orElse(-1);
		if (offset != -1) {
			generator.writeNumberField("offset", offset);
		}
		int timeout = values.timeout().orElse(-1);
		if (timeout != -1) {
			generator.writeNumberField("timeout", timeout);
		}
		generator.writeEndObject();
	}
}
