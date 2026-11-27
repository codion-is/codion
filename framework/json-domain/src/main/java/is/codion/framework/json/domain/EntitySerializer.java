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

import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.AttributeDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKeyDefinition;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;

import java.io.IOException;
import java.io.Serial;
import java.util.Map;
import java.util.Set;

import static java.util.Objects.requireNonNull;

final class EntitySerializer extends StdSerializer<Entity> {

	@Serial
	private static final long serialVersionUID = 1;

	private final EntityObjectMapper mapper;
	private final boolean includeForeignKeyValues;
	private final boolean includeNullValues;

	EntitySerializer(EntityObjectMapper mapper, boolean includeForeignKeyValues, boolean includeNullValues) {
		super(Entity.class);
		this.mapper = mapper;
		this.includeForeignKeyValues = includeForeignKeyValues;
		this.includeNullValues = includeNullValues;
	}

	@Override
	public void serialize(Entity entity, JsonGenerator generator, SerializerProvider provider) throws IOException {
		requireNonNull(entity);
		generator.writeStartObject();
		generator.writeStringField("entityType", entity.type().name());
		generator.writeFieldName("values");
		writeValues(entity, generator, entity.entrySet());
		if (entity.modified()) {
			generator.writeFieldName("original");
			writeValues(entity, generator, entity.originalEntrySet());
		}
		if (!entity.mutable()) {
			generator.writeBooleanField("immutable", Boolean.TRUE);
		}
		generator.writeEndObject();
	}

	private void writeValues(Entity entity, JsonGenerator generator, Set<Map.Entry<Attribute<?>, Object>> entrySet) throws IOException {
		generator.writeStartObject();
		EntityDefinition definition = entity.definition();
		for (Map.Entry<Attribute<?>, Object> entry : entrySet) {
			AttributeDefinition<?> attributeDefinition = definition.attributes().definition(entry.getKey());
			if (include(attributeDefinition, entity)) {
				generator.writeFieldName(attributeDefinition.attribute().name());
				mapper.writeValue(generator, entry.getValue());
			}
		}
		generator.writeEndObject();
	}

	private boolean include(AttributeDefinition<?> attributeDefinition, Entity entity) {
		if (!includeForeignKeyValues && attributeDefinition instanceof ForeignKeyDefinition) {
			return false;
		}
		if (!includeNullValues && !entity.present(attributeDefinition.attribute())) {
			return false;
		}

		return true;
	}
}
