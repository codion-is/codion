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
package is.codion.framework.domain.entity;

import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static java.util.Collections.unmodifiableList;
import static java.util.Collections.unmodifiableMap;
import static java.util.Objects.requireNonNull;

/**
 * The serialized form of entities and keys: the name of the domain of the entity type and the name of the entity type,
 * then the values by attribute name. An entity or key being read finds its definition by its type, among the definitions
 * of the entities defined or received in this JVM, the one last registered for a type being the one used. By type, and not
 * by the domain holding the definition, an entity added from another domain being of a type of that domain.
 */
final class EntitySerializer {

	// By the name of the domain of the entity type, then by the name of the entity type
	private static final Map<String, Map<String, EntityDefinition>> DEFINITIONS = new ConcurrentHashMap<>();

	private EntitySerializer() {}

	/**
	 * Registers the given definition as the one entities and keys of its type are read by, replacing a previous one.
	 * @param definition the definition
	 */
	static void register(EntityDefinition definition) {
		EntityType type = requireNonNull(definition).type();
		DEFINITIONS.computeIfAbsent(type.domainType().name(), domainName -> new ConcurrentHashMap<>())
						.put(type.name(), definition);
	}

	static void serialize(DefaultEntity entity, ObjectOutputStream stream) throws IOException {
		serializeType(entity.definition, stream);
		serializeValues(entity, stream);
	}

	static void deserialize(DefaultEntity entity, ObjectInputStream stream) throws IOException, ClassNotFoundException {
		entity.definition = deserializeDefinition(stream);
		deserializeValues(entity, stream);
	}

	static void serialize(CompositeColumnKey key, ObjectOutputStream stream) throws IOException {
		serializeType(key.definition, stream);
		serializeValues(key, stream);
	}

	static void deserialize(CompositeColumnKey key, ObjectInputStream stream) throws IOException, ClassNotFoundException {
		key.definition = deserializeDefinition(stream);
		deserializeValues(key, stream);
	}

	static void serialize(SingleColumnKey key, ObjectOutputStream stream) throws IOException {
		serializeType(key.definition, stream);
		stream.writeObject(key.column().name());
		stream.writeObject(key.value);
		stream.writeBoolean(key.primaryKey);
	}

	static void deserialize(SingleColumnKey key, ObjectInputStream stream) throws IOException, ClassNotFoundException {
		key.definition = deserializeDefinition(stream);
		key.column = (Column<Object>) key.definition.attributes().getOrThrow((String) stream.readObject());
		key.value = stream.readObject();
		key.primaryKey = stream.readBoolean();
		//recompute rather than trust a stored hash, so the stored form can never diverge from the formula
		key.hashCode = SingleColumnKey.computeHashCode(key.value);
	}

	private static void serializeType(EntityDefinition definition, ObjectOutputStream stream) throws IOException {
		stream.writeObject(definition.type().domainType().name());
		stream.writeObject(definition.type().name());
	}

	private static EntityDefinition deserializeDefinition(ObjectInputStream stream) throws IOException, ClassNotFoundException {
		String domainName = (String) stream.readObject();
		String entityTypeName = (String) stream.readObject();
		Map<String, EntityDefinition> definitions = DEFINITIONS.get(domainName);
		EntityDefinition definition = definitions == null ? null : definitions.get(entityTypeName);
		if (definition == null) {
			throw new IllegalArgumentException("Entity '" + entityTypeName + "' of domain '" + domainName
							+ "' has neither been defined nor received");
		}

		return definition;
	}

	private static void deserializeValues(DefaultEntity entity, ObjectInputStream stream) throws IOException, ClassNotFoundException {
		entity.values = deserializeValues(entity.definition, stream.readInt(), stream);
		if (stream.readBoolean()) {
			entity.originalValues = deserializeValues(entity.definition, stream.readInt(), stream);
		}
	}

	private static Map<Attribute<?>, Object> deserializeValues(EntityDefinition definition, int valueCount,
																											ObjectInputStream stream) throws IOException, ClassNotFoundException {
		Map<Attribute<?>, @Nullable Object> map = new HashMap<>(valueCount);
		for (int i = 0; i < valueCount; i++) {
			Attribute<Object> attribute = attributeByName(definition, (String) stream.readObject());
			Object value = stream.readObject();
			if (attribute != null) {
				map.put(attribute, attribute.type().validate(value));
			}
		}

		return map;
	}

	private static void deserializeValues(CompositeColumnKey key, ObjectInputStream stream) throws IOException, ClassNotFoundException {
		key.primary = stream.readBoolean();
		int valueCount = stream.readInt();
		key.columns = new ArrayList<>(valueCount);
		key.values = new HashMap<>(valueCount);
		for (int i = 0; i < valueCount; i++) {
			Column<Object> attribute = (Column<Object>) key.definition.attributes().getOrThrow((String) stream.readObject());
			Object value = stream.readObject();
			key.columns.add(attribute);
			key.values.put(attribute, attribute.type().validate(value));
		}
		key.columns = unmodifiableList(key.columns);
		key.values = unmodifiableMap(key.values);
		key.singleIntegerKey = valueCount == 1 && singleIntegerKey(key);
		key.hashCodeDirty = true;
	}

	private static @Nullable Attribute<Object> attributeByName(EntityDefinition definition, String attributeName) throws IOException {
		Attribute<Object> attribute = definition.attributes().get(attributeName);
		if (attribute == null && Entities.STRICT_DESERIALIZATION.getOrThrow()) {
			throw new IOException("Attribute '" + attributeName + "' not found in entity '" + definition.type().name() + "'");
		}

		return attribute;
	}

	private static void serializeValues(DefaultEntity entity, ObjectOutputStream stream) throws IOException {
		serializeValues(entity.values, stream);
		boolean modified = entity.originalValues != null;
		stream.writeBoolean(modified);
		if (modified) {
			serializeValues(entity.originalValues, stream);
		}
	}

	private static void serializeValues(Map<Attribute<?>, Object> valueMap, ObjectOutputStream stream) throws IOException {
		stream.writeInt(valueMap.size());
		for (Map.Entry<Attribute<?>, Object> entry : valueMap.entrySet()) {
			stream.writeObject(entry.getKey().name());
			stream.writeObject(entry.getValue());
		}
	}

	private static void serializeValues(CompositeColumnKey key, ObjectOutputStream stream) throws IOException {
		stream.writeBoolean(key.primary);
		stream.writeInt(key.columns.size());
		for (int i = 0; i < key.columns.size(); i++) {
			Attribute<?> attribute = key.columns.get(i);
			stream.writeObject(attribute.name());
			stream.writeObject(key.values.get(attribute));
		}
	}

	private static boolean singleIntegerKey(CompositeColumnKey key) {
		return key.columns.size() == 1 && key.columns.get(0).type().isInteger();
	}
}
