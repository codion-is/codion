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
 * Copyright (c) 2020 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity;

import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.ForeignKey;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static java.util.Arrays.asList;
import static java.util.Collections.unmodifiableCollection;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toSet;

/**
 * A default {@link Entities} implementation.
 */
final class DefaultEntities implements Entities, Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private final DomainType domainType;
	// written by writeObject(), each definition after the name of its entity type, so one which can not be read is named
	private transient Map<String, DefaultEntityDefinition> entityDefinitions = new LinkedHashMap<>();

	private transient boolean validateForeignKeys = VALIDATE_FOREIGN_KEYS.getOrThrow();

	/**
	 * Instantiates a new DefaultEntities for the given domainType
	 * @param domainType the domainType
	 */
	DefaultEntities(DomainType domainType) {
		this.domainType = requireNonNull(domainType);
	}

	@Override
	public DomainType domainType() {
		return domainType;
	}

	@Override
	public EntityDefinition definition(EntityType entityType) {
		return definitionInternal(requireNonNull(entityType).name());
	}

	@Override
	public EntityDefinition definition(String entityTypeName) {
		return definitionInternal(requireNonNull(entityTypeName));
	}

	@Override
	public boolean contains(EntityType entityType) {
		return entityDefinitions.containsKey(requireNonNull(entityType).name());
	}

	@Override
	public Collection<EntityDefinition> definitions() {
		return unmodifiableCollection(entityDefinitions.values());
	}

	@Override
	public Entity.Builder entity(EntityType entityType) {
		return new DefaultEntityBuilder(definition(entityType));
	}

	@Override
	public Entity.Key.Builder key(EntityType entityType) {
		return new DefaultKeyBuilder(definition(entityType));
	}

	@Override
	public Entity.Key primaryKey(EntityType entityType, @Nullable Object value) {
		return definitionInternal(requireNonNull(entityType).name()).primaryKey(value);
	}

	@Override
	public List<Entity.Key> primaryKeys(EntityType entityType, Object... values) {
		return primaryKeys(entityType, asList(values));
	}

	@Override
	public List<Entity.Key> primaryKeys(EntityType entityType, Collection<?> values) {
		DefaultEntityDefinition definition = definitionInternal(requireNonNull(entityType).name());

		return requireNonNull(values).stream()
						.map(definition::primaryKey)
						.collect(toList());
	}

	@Override
	public String toString() {
		return getClass().getSimpleName() + ": " + domainType;
	}

	void validateForeignKeys(boolean validateForeignKeys) {
		this.validateForeignKeys = validateForeignKeys;
	}

	void add(EntityDefinition definition) {
		if (entityDefinitions.containsKey(definition.type().name())) {
			throw new IllegalArgumentException("Entity has already been defined: " +
							definition.type() + ", for table: " + definition.table());
		}
		validateForeignKeys(definition);
		validateForeignKeysReferencing(definition);
		entityDefinitions.put(definition.type().name(), (DefaultEntityDefinition) definition);
		populateForeignDefinitions();
		EntitySerializer.register(definition);
	}

	void add(Entities entities) {
		add(entities, entities.definitions().stream()
						.map(EntityDefinition::type)
						.collect(toSet()));
	}

	void add(Entities entities, Collection<EntityType> entityTypes) {
		boolean isValidate = validateForeignKeys;
		// The entities are coming from an existing domain model,
		// and we guarantee that all required references will be added
		validateForeignKeys = false;
		try {
			entities.definitions().stream()
							.filter(definition -> entityTypes.contains(definition.type()))
							.flatMap(definition -> includingDependencies(definition, entities))
							.filter(definition -> !contains(definition.type()))
							.forEach(this::add);
		}
		finally {
			validateForeignKeys = isValidate;
		}
	}

	private static Stream<EntityDefinition> includingDependencies(EntityDefinition definition, Entities entities) {
		return Stream.concat(dependencies(definition, entities, new HashSet<>()), Stream.of(definition));
	}

	private static Stream<EntityDefinition> dependencies(EntityDefinition definition, Entities entities, Set<EntityType> visited) {
		if (definition.foreignKeys().get().isEmpty()) {
			return Stream.empty();
		}

		return definition.foreignKeys().get().stream()
						.map(ForeignKey::referencedType)
						.filter(visited::add) // Only process each type once, returns false if already in set
						.flatMap(referencedType -> {
							EntityDefinition referencedDefinition = entities.definition(referencedType);
							// Recursively get dependencies of the referenced entity, then the entity itself
							return Stream.concat(
											dependencies(referencedDefinition, entities, visited),
											Stream.of(referencedDefinition));
						});
	}

	private DefaultEntityDefinition definitionInternal(String entityTypeName) {
		DefaultEntityDefinition definition = entityDefinitions.get(entityTypeName);
		if (definition == null) {
			throw new IllegalArgumentException("Undefined entity: " + entityTypeName);
		}

		return definition;
	}

	private void validateForeignKeys(EntityDefinition definition) {
		EntityType entityType = definition.type();
		for (ForeignKey foreignKey : definition.foreignKeys().get()) {
			EntityType referencedType = foreignKey.referencedType();
			EntityDefinition referencedEntity = referencedType.equals(entityType) ?
							definition : entityDefinitions.get(referencedType.name());
			if (referencedEntity == null && validateForeignKeys) {
				throw new IllegalArgumentException("Entity '" + referencedType
								+ "' referenced by entity '" + entityType + "' via foreign key '"
								+ foreignKey + "' has not been defined. A referenced entity is added before the entity referencing it, "
								+ "entities referencing each other being added with foreign key validation off, see DomainModel.validateForeignKeys()");
			}
			if (referencedEntity != null) {
				validateReferences(definition, foreignKey, referencedEntity);
			}
		}
	}

	// The foreign keys already defined, referencing the given entity, which was not defined when they were,
	// foreign key validation being off: they are linked to it when it is added, see populateForeignDefinitions()
	private void validateForeignKeysReferencing(EntityDefinition referencedEntity) {
		for (DefaultEntityDefinition definition : entityDefinitions.values()) {
			for (ForeignKey foreignKey : definition.foreignKeys().get()) {
				if (foreignKey.referencedType().name().equals(referencedEntity.type().name())
								&& !definition.hasReferencedEntityDefinition(foreignKey)) {
					validateReferences(definition, foreignKey, referencedEntity);
				}
			}
		}
	}

	private void populateForeignDefinitions() {
		for (DefaultEntityDefinition definition : entityDefinitions.values()) {
			for (ForeignKey foreignKey : definition.foreignKeys().get()) {
				EntityDefinition referencedDefinition = entityDefinitions.get(foreignKey.referencedType().name());
				if (referencedDefinition != null && !definition.hasReferencedEntityDefinition(foreignKey)) {
					definition.setReferencedEntityDefinition(foreignKey, referencedDefinition);
				}
			}
		}
	}

	@Serial
	private void writeObject(ObjectOutputStream stream) throws IOException {
		stream.defaultWriteObject();
		stream.writeInt(entityDefinitions.size());
		for (Map.Entry<String, DefaultEntityDefinition> entry : entityDefinitions.entrySet()) {
			stream.writeUTF(entry.getKey());
			stream.writeObject(entry.getValue());
		}
	}

	@Serial
	private void readObject(ObjectInputStream stream) throws IOException, ClassNotFoundException {
		stream.defaultReadObject();
		int size = stream.readInt();
		entityDefinitions = new LinkedHashMap<>();
		for (int i = 0; i < size; i++) {
			String entityTypeName = stream.readUTF();
			entityDefinitions.put(entityTypeName, readDefinition(stream, entityTypeName));
		}
		entityDefinitions.values().forEach(EntitySerializer::register);
	}

	/**
	 * A class the definition references not being on the classpath, a client having the domain API only, is a
	 * {@link ClassNotFoundException} naming the class, or for the class defining a lambda, on JDK 21, a
	 * {@link ClassCastException} naming neither, the lambda left unresolved. Either way the entity and the domain
	 * are named here, in an {@link InvalidObjectException}, a {@link ClassNotFoundException} thrown from
	 * {@code readObject()} being deferred by the stream, which then throws the one it already has.
	 */
	private DefaultEntityDefinition readDefinition(ObjectInputStream stream, String entityTypeName)
					throws IOException, ClassNotFoundException {
		try {
			return (DefaultEntityDefinition) stream.readObject();
		}
		catch (ClassNotFoundException | ClassCastException e) {
			InvalidObjectException exception = new InvalidObjectException("Entity " + entityTypeName + " of domain "
							+ domainType.name() + " can not be deserialized, a class its definition references not being on the"
							+ " classpath, or the class defining a lambda it holds, a derived value or a converter for example,"
							+ " classes which belong in the domain API: " + e.getMessage());
			exception.initCause(e);

			throw exception;
		}
	}

	private static void validateReferences(EntityDefinition definition, ForeignKey foreignKey, EntityDefinition referencedEntity) {
		for (ForeignKey.Reference<?> reference : foreignKey.references()) {
			if (!referencedEntity.attributes().contains(reference.referenced())) {
				throw new IllegalArgumentException("Attribute " + reference.referenced() + " referenced by foreign key "
								+ foreignKey + " not found in referenced entity");
			}
		}
		for (Attribute<?> included : definition.foreignKeys().definition(foreignKey).include()) {
			if (!referencedEntity.attributes().contains(included)) {
				throw new IllegalArgumentException("Attribute " + included + " included by foreign key "
								+ foreignKey + " not found in referenced entity");
			}
		}
	}
}
