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
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.Serial;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static java.util.Collections.emptyMap;

final class EntityDeserializer extends StdDeserializer<Entity> {

	@Serial
	private static final long serialVersionUID = 1;

	private static final String ENTITY_TYPE = "entityType";
	private static final String VALUES = "values";
	private static final String ORIGINAL = "original";
	private static final String IMMUTABLE = "immutable";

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
		// Read as it arrives, each value deserialized from the stream, a byte array decoded from its base64 rather than
		// read into a tree and a String first; values arriving before the entity type, which the serializer writes first,
		// are read into a tree until it is known
		EntityDefinition definition = null;
		Map<Attribute<?>, Object> values = emptyMap();
		Map<Attribute<?>, Object> originalValues = emptyMap();
		JsonNode valuesNode = null;
		JsonNode originalNode = null;
		boolean immutable = false;
		for (String field = firstField(parser, ctxt); field != null; field = parser.nextFieldName()) {
			parser.nextToken();
			switch (field) {
				case ENTITY_TYPE:
					definition = definitions.computeIfAbsent(parser.getText(), entities::definition);
					break;
				case VALUES:
					if (definition == null) {
						valuesNode = ctxt.readTree(parser);
					}
					else {
						values = attributeValueMap(definition, parser, ctxt);
					}
					break;
				case ORIGINAL:
					if (definition == null) {
						originalNode = ctxt.readTree(parser);
					}
					else {
						originalValues = attributeValueMap(definition, parser, ctxt);
					}
					break;
				case IMMUTABLE:
					immutable = parser.hasToken(JsonToken.VALUE_TRUE);
					break;
				default:
					parser.skipChildren();
			}
		}
		if (definition == null) {
			return ctxt.reportInputMismatch(this, "An entity without its entityType");
		}
		if (valuesNode != null) {
			values = attributeValueMap(definition, valuesNode, ctxt);
		}
		if (originalNode != null) {
			originalValues = attributeValueMap(definition, originalNode, ctxt);
		}
		Entity entity = definition.entity(values, originalValues);

		return immutable ? entity.immutable() : entity;
	}

	// The first field's name, the parser at the start of the object, or past it, the start consumed, as a tree reads either
	private static @Nullable String firstField(JsonParser parser, DeserializationContext ctxt) throws IOException {
		if (parser.isExpectedStartObjectToken()) {
			return parser.nextFieldName();
		}
		if (parser.hasToken(JsonToken.FIELD_NAME)) {
			return parser.currentName();
		}

		throw ctxt.wrongTokenException(parser, Entity.class, JsonToken.START_OBJECT, "An entity is an object");
	}

	private Map<Attribute<?>, Object> attributeValueMap(EntityDefinition definition, JsonParser parser,
																											DeserializationContext context) throws IOException {
		Map<Attribute<?>, Object> valueMap = new HashMap<>();
		if (parser.hasToken(JsonToken.VALUE_NULL)) {
			return valueMap;
		}
		if (!parser.isExpectedStartObjectToken()) {
			throw context.wrongTokenException(parser, Entity.class, JsonToken.START_OBJECT, "An entity's values are an object");
		}
		for (String field = parser.nextFieldName(); field != null; field = parser.nextFieldName()) {
			parser.nextToken();
			Attribute<?> attribute = attribute(definition, field);
			if (attribute == null) {
				parser.skipChildren();
			}
			else {
				valueMap.put(attribute, context.readValue(parser, attribute.type().get()));
			}
		}

		return valueMap;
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
