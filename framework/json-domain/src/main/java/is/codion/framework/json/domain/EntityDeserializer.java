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
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.attribute.Attribute;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;

import java.io.IOException;
import java.io.Serial;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static java.util.Collections.emptyMap;

final class EntityDeserializer extends StdDeserializer<Entity> {

	@Serial
	private static final long serialVersionUID = 1;

	private final Entities entities;
	private final boolean strictDeserialization;
	private final Map<String, EntityDefinition> definitions = new ConcurrentHashMap<>();

	EntityDeserializer(Entities entities) {
		super(Entity.class);
		this.entities = entities;
		this.strictDeserialization = Entities.STRICT_DESERIALIZATION.getOrThrow();
	}

	@Override
	public Entity deserialize(JsonParser parser, DeserializationContext ctxt) throws IOException {
		JsonNode entityNode = ctxt.readTree(parser);
		EntityDefinition definition = definitions.computeIfAbsent(entityNode.get("entityType").asText(), entities::definition);

		Entity entity = definition.entity(valueMap(entityNode, definition, ctxt), originalValueMap(entityNode, definition, ctxt));
		JsonNode immutable = entityNode.get("immutable");
		if (immutable != null && immutable.booleanValue()) {
			entity = entity.immutable();
		}

		return entity;
	}

	private Map<Attribute<?>, Object> valueMap(JsonNode node, EntityDefinition definition,
																						 DeserializationContext context) throws IOException {
		return attributeValueMap(definition, node.get("values"), context);
	}

	private Map<Attribute<?>, Object> originalValueMap(JsonNode node, EntityDefinition definition,
																										 DeserializationContext context) throws IOException {
		JsonNode originalValues = node.get("original");
		if (originalValues != null) {
			return attributeValueMap(definition, originalValues, context);
		}

		return emptyMap();
	}

	private Map<Attribute<?>, Object> attributeValueMap(EntityDefinition definition, JsonNode values,
																											DeserializationContext context) throws IOException {
		Map<Attribute<?>, Object> valueMap = new HashMap<>();
		for (Map.Entry<String, JsonNode> field : values.properties()) {
			Attribute<?> attribute = attribute(definition, field.getKey());
			if (attribute != null) {
				valueMap.put(attribute, context.readTreeAsValue(field.getValue(), attribute.type().get()));
			}
		}

		return valueMap;
	}

	private Attribute<?> attribute(EntityDefinition definition, String attributeName) {
		if (strictDeserialization) {
			return definition.attributes().getOrThrow(attributeName);
		}

		return definition.attributes().get(attributeName);
	}
}
