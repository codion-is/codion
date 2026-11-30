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
 * Copyright (c) 2009 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity;

import is.codion.common.utilities.Text;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.AttributeDefinition;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.DerivedAttributeDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKey.Reference;
import is.codion.framework.domain.entity.attribute.ForeignKeyDefinition;
import is.codion.framework.domain.entity.attribute.ValueAttributeDefinition;
import is.codion.framework.domain.entity.condition.ConditionString;
import is.codion.framework.domain.entity.condition.ConditionType;
import is.codion.framework.domain.entity.query.EntitySelectQuery;

import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

import static is.codion.common.utilities.Text.nullOrEmpty;
import static java.util.Arrays.asList;
import static java.util.Collections.*;
import static java.util.Comparator.comparingInt;
import static java.util.Objects.requireNonNull;
import static java.util.ResourceBundle.getBundle;
import static java.util.stream.Collectors.*;

/**
 * A class encapsulating an entity definition, such as table name, order by clause and attributes.
 */
final class DefaultEntityDefinition implements EntityDefinition, Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private static final String ATTRIBUTE = "attribute";
	private static final String COLUMN = "column";
	private static final String COLUMN_CAPITALIZED = "Column";

	private final EntityType entityType;
	private final @Nullable String caption;
	private final String captionResource;
	private transient @Nullable String resourceCaption;
	private final @Nullable String description;
	private final String descriptionResource;
	private transient @Nullable String resourceDescription;
	private final @Nullable OrderBy orderBy;
	private final boolean readOnly;
	private final boolean smallDataset;
	private final Function<Entity, String> formatter;
	private final boolean cacheToString;
	private final EntityValidator validator;
	private final Predicate<Entity> exists;
	// The comparator as given, part of a definition a client receives from a server
	private final @Nullable Comparator<Entity> comparator;
	// Transient, and thereby false in a definition a client receives from a server,
	// the transient fields below staying on the server, null or false in such a definition
	private final transient boolean local;
	private final transient String table;
	private final transient @Nullable String selectTable;
	private final transient boolean optimisticLocking;
	private final transient @Nullable EntitySelectQuery selectQuery;
	private final transient @Nullable Map<ConditionType, ConditionString> conditionStrings;
	// The default one as resolved, by the collator locale of the JVM using this definition, hence transient
	private transient @Nullable Comparator<Entity> defaultComparator;
	private final Map<ForeignKey, EntityDefinition> referencedEntities = new HashMap<>();
	private final EntityAttributes entityAttributes;
	private final PrimaryKey primaryKey = new DefaultPrimaryKey();
	private final Attributes attributes = new DefaultAttributes();
	private final Columns columns = new DefaultColumns();
	private final ForeignKeys foreignKeys = new DefaultForeignKeys();

	private DefaultEntityDefinition(DefaultBuilder builder) {
		this.entityType = builder.attributes.entityType;
		this.caption = builder.caption;
		this.captionResource = builder.captionResource;
		this.description = builder.description;
		this.descriptionResource = builder.descriptionResource;
		this.orderBy = builder.orderBy;
		this.readOnly = builder.readOnly;
		this.smallDataset = builder.smallDataset;
		this.optimisticLocking = builder.optimisticLocking;
		this.formatter = builder.formatter;
		this.cacheToString = builder.cacheToString;
		this.comparator = builder.comparator;
		this.validator = builder.validator;
		this.exists = builder.exists;
		this.local = true;
		this.table = builder.table;
		this.selectTable = builder.selectTable;
		this.selectQuery = builder.selectQuery;
		this.conditionStrings = builder.conditionStrings == null ? null : new HashMap<>(builder.conditionStrings);
		this.entityAttributes = builder.attributes;
	}

	@Override
	public EntityType type() {
		return entityType;
	}

	@Override
	public String table() {
		requireLocal("table");

		return table;
	}

	@Override
	public ConditionString condition(ConditionType conditionType) {
		requireNonNull(conditionType);
		requireLocal("condition string");
		if (conditionStrings != null) {
			ConditionString conditionString = conditionStrings.get(conditionType);
			if (conditionString != null) {
				return conditionString;
			}
		}

		throw new IllegalArgumentException("ConditionString for condition " + conditionType + " not found");
	}

	@Override
	public String caption() {
		if (caption != null) {
			return caption;
		}
		String resourceBundleName = entityType.resourceBundleName().orElse(null);
		if (resourceBundleName != null) {
			if (resourceCaption == null) {
				ResourceBundle bundle = getBundle(resourceBundleName);
				resourceCaption = bundle.containsKey(captionResource) ? bundle.getString(captionResource) : "";
			}

			if (!resourceCaption.isEmpty()) {
				return resourceCaption;
			}
		}

		return entityType.name();
	}

	@Override
	public Optional<String> description() {
		if (description != null) {
			return Optional.of(description);
		}
		String resourceBundleName = entityType.resourceBundleName().orElse(null);
		if (resourceBundleName != null) {
			if (resourceDescription == null) {
				ResourceBundle bundle = getBundle(resourceBundleName);
				resourceDescription = bundle.containsKey(descriptionResource) ? bundle.getString(descriptionResource) : "";
			}

			if (!resourceDescription.isEmpty()) {
				return Optional.of(resourceDescription);
			}
		}

		return Optional.empty();
	}

	@Override
	public boolean smallDataset() {
		return smallDataset;
	}

	@Override
	public boolean readOnly() {
		return readOnly;
	}

	@Override
	public boolean optimisticLocking() {
		requireLocal("optimistic locking setting");

		return optimisticLocking;
	}

	@Override
	public Optional<OrderBy> orderBy() {
		return Optional.ofNullable(orderBy);
	}

	@Override
	public String selectTable() {
		requireLocal("select table");

		return selectTable == null ? table : selectTable;
	}

	@Override
	public Optional<EntitySelectQuery> selectQuery() {
		requireLocal("select query");

		return Optional.ofNullable(selectQuery);
	}

	private void requireLocal(String description) {
		if (!local) {
			throw new IllegalStateException("The " + description + " of " + entityType +
							" is not available in an entity definition received from a server");
		}
	}

	@Override
	public Function<Entity, String> formatter() {
		return formatter;
	}

	@Override
	public boolean cacheToString() {
		return cacheToString;
	}

	@Override
	public Comparator<Entity> comparator() {
		if (comparator != null) {
			return comparator;
		}
		if (defaultComparator == null) {
			defaultComparator = Text.collator();
		}

		return defaultComparator;
	}

	@Override
	public PrimaryKey primaryKey() {
		return primaryKey;
	}

	@Override
	public Attributes attributes() {
		return attributes;
	}

	@Override
	public Columns columns() {
		return columns;
	}

	@Override
	public ForeignKeys foreignKeys() {
		return foreignKeys;
	}

	@Override
	public String toString() {
		return entityType.name();
	}

	@Override
	public EntityValidator validator() {
		return validator;
	}

	@Override
	public Predicate<Entity> exists() {
		return exists;
	}

	@Override
	public Entity entity() {
		return entity(EMPTY_MAP);
	}

	@Override
	public Entity entity(Map<? extends Attribute<?>, ?> values) {
		return entity(values, EMPTY_MAP);
	}

	@Override
	public Entity entity(Map<? extends Attribute<?>, ?> values, Map<? extends Attribute<?>, ?> originalValues) {
		return new DefaultEntity(this, values, originalValues);
	}

	@Override
	public Entity entity(String caption) {
		return new EmptyEntity(this, caption);
	}

	Entity.Key primaryKey(@Nullable Object value) {
		if (primaryKey.columns().isEmpty()) {
			throw new IllegalArgumentException("Entity '" + entityType + "' has no primary key");
		}
		if (primaryKey.columns().size() > 1) {
			throw new IllegalStateException(entityType + " has a composite primary key");
		}
		Column<Object> column = (Column<Object>) primaryKey.columns().get(0);
		column.type().validate(value);

		return new SingleColumnKey(this, column, value, true);
	}

	/**
	 * Returns true if an entity definition has been associated with the given foreign key.
	 * @param foreignKey the foreign key
	 * @return true if the referenced entity definition has been set for the given foreign key
	 */
	boolean hasReferencedEntityDefinition(ForeignKey foreignKey) {
		return referencedEntities.containsKey(foreignKey);
	}

	/**
	 * Associates the given definition with the given foreign key.
	 * @param foreignKey the foreign key attribute
	 * @param definition the entity definition referenced by the given foreign key
	 * @throws IllegalStateException in case the foreign definition has already been set
	 * @throws IllegalArgumentException in case the definition does not match the foreign key
	 */
	void setReferencedEntityDefinition(ForeignKey foreignKey, EntityDefinition definition) {
		if (referencedEntities.containsKey(foreignKey)) {
			throw new IllegalStateException("Foreign definition has already been set for " + foreignKey);
		}
		if (!foreignKey.referencedType().equals(definition.type())) {
			throw new IllegalArgumentException("Definition for entity " + foreignKey.referencedType() +
							" expected for " + foreignKey);
		}
		referencedEntities.put(foreignKey, definition);
	}

	final class DefaultAttributes implements Attributes, Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		@Override
		public Collection<Attribute<?>> get() {
			return unmodifiableList(entityAttributes.attributeDefinitions.stream()
							.map(AttributeDefinition::attribute)
							.collect(toList()));
		}

		@Override
		public Collection<AttributeDefinition<?>> definitions() {
			return entityAttributes.attributeDefinitions;
		}

		@Override
		public Collection<Attribute<?>> derivedFrom(Attribute<?> attribute) {
			return entityAttributes.derivedAttributes.getOrDefault(requireNonNull(attribute, ATTRIBUTE), emptySet());
		}

		@Override
		public boolean contains(Attribute<?> attribute) {
			return entityAttributes.attributeMap.containsKey(requireNonNull(attribute));
		}

		@Override
		public <T> Attribute<T> get(String attributeName) {
			return (Attribute<T>) entityAttributes.attributeNameMap.get(requireNonNull(attributeName));
		}

		@Override
		public <T> Attribute<T> getOrThrow(String attributeName) {
			Attribute<T> attribute = get(attributeName);
			if (attribute == null) {
				throw new IllegalArgumentException("Attribute " + attributeName + " not found in entity: " + entityType);
			}

			return attribute;
		}

		@Override
		public Collection<Attribute<?>> selected() {
			return entityAttributes.defaultSelectAttributes;
		}

		@Override
		public <T> AttributeDefinition<T> definition(Attribute<T> attribute) {
			AttributeDefinition<T> definition = (AttributeDefinition<T>) entityAttributes.attributeMap.get(requireNonNull(attribute, ATTRIBUTE));
			if (definition == null) {
				throw new IllegalArgumentException("Attribute " + attribute + " not found in entity: " + entityType);
			}

			return definition;
		}
	}

	final class DefaultColumns implements Columns, Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		@Override
		public Collection<Column<?>> get() {
			return entityAttributes.columns;
		}

		@Override
		public Collection<ColumnDefinition<?>> definitions() {
			return entityAttributes.columnDefinitions;
		}

		@Override
		public Collection<Column<String>> searchable() {
			return unmodifiableList(entityAttributes.columnDefinitions.stream()
							.filter(ColumnDefinition::searchable)
							.map(column -> ((ColumnDefinition<String>) column).attribute())
							.collect(toList()));
		}

		@Override
		public <T> ColumnDefinition<T> definition(Column<T> column) {
			AttributeDefinition<T> definition = (AttributeDefinition<T>) entityAttributes.attributeMap.get(requireNonNull(column, COLUMN));
			if (definition == null) {
				throw new IllegalArgumentException(COLUMN_CAPITALIZED + " " + column + " not found in entity: " + entityType);
			}
			if (!(definition instanceof ColumnDefinition)) {
				throw new IllegalArgumentException(COLUMN_CAPITALIZED + " " + column + " has not been defined as a column");
			}

			return (ColumnDefinition<T>) definition;
		}
	}

	final class DefaultForeignKeys implements ForeignKeys, Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		@Override
		public Collection<ForeignKeyDefinition> definitions() {
			return entityAttributes.foreignKeyDefinitions;
		}

		@Override
		public Collection<ForeignKey> get() {
			return entityAttributes.foreignKeyDefinitionMap.keySet();
		}

		@Override
		public EntityDefinition referencedBy(ForeignKey foreignKey) {
			definition(foreignKey);
			EntityDefinition definition = referencedEntities.get(foreignKey);
			if (definition == null) {
				throw new IllegalArgumentException("Referenced entity definition not found for foreign key: " + foreignKey);
			}

			return definition;
		}

		@Override
		public boolean updatable(ForeignKey foreignKey) {
			definition(foreignKey);
			return foreignKey.references().stream()
							.map(reference -> columns.definition(reference.column()))
							.allMatch(ColumnDefinition::updatable);
		}

		@Override
		public boolean nullable(ForeignKey foreignKey) {
			return foreignKey.references().stream()
							.map(ForeignKey.Reference::column)
							.map(columns()::definition)
							.anyMatch(ValueAttributeDefinition::nullable);
		}

		@Override
		public boolean contains(Column<?> column) {
			attributes.definition(column);
			return entityAttributes.foreignKeyColumns.contains(column);
		}

		@Override
		public Collection<ForeignKey> get(EntityType referencedEntityType) {
			requireNonNull(referencedEntityType);
			return unmodifiableList(get().stream()
							.filter(foreignKey -> foreignKey.referencedType().equals(referencedEntityType))
							.collect(toList()));
		}

		@Override
		public ForeignKeyDefinition definition(ForeignKey foreignKey) {
			ForeignKeyDefinition definition = entityAttributes.foreignKeyDefinitionMap.get(requireNonNull(foreignKey));
			if (definition == null) {
				throw new IllegalArgumentException("Foreign key: " + foreignKey + " not found in entity of type: " + entityType);
			}

			return definition;
		}

		@Override
		public Collection<ForeignKeyDefinition> definitions(Column<?> column) {
			return entityAttributes.columnForeignKeyDefinitions
							.getOrDefault(requireNonNull(column, COLUMN), emptyList());
		}
	}

	final class DefaultPrimaryKey implements PrimaryKey, Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		@Override
		public List<Column<?>> columns() {
			return entityAttributes.primaryKeyColumns;
		}

		@Override
		public List<ColumnDefinition<?>> definitions() {
			return entityAttributes.primaryKeyColumnDefinitions;
		}
	}

	private static final class EntityAttributes implements Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		private final EntityType entityType;
		private final Map<String, Attribute<?>> attributeNameMap;
		private final Map<Attribute<?>, AttributeDefinition<?>> attributeMap;
		private final List<AttributeDefinition<?>> attributeDefinitions;
		private final List<ColumnDefinition<?>> columnDefinitions;
		private final Collection<Column<?>> columns;
		private final List<Column<?>> primaryKeyColumns;
		private final List<ColumnDefinition<?>> primaryKeyColumnDefinitions;
		private final List<ForeignKeyDefinition> foreignKeyDefinitions;
		private final Map<ForeignKey, ForeignKeyDefinition> foreignKeyDefinitionMap;
		private final Map<Column<?>, Collection<ForeignKeyDefinition>> columnForeignKeyDefinitions;
		private final Set<Column<?>> foreignKeyColumns = new HashSet<>();
		private final Map<Attribute<?>, Set<Attribute<?>>> derivedAttributes;
		private final List<Attribute<?>> defaultSelectAttributes;

		private EntityAttributes(EntityType entityType, List<AttributeDefinition<?>> attributeDefinitions) {
			this.entityType = requireNonNull(entityType);
			if (requireNonNull(attributeDefinitions).isEmpty()) {
				throw new IllegalArgumentException("One or more attribute definition builder must be specified when defining an entity");
			}
			List<EntityType> attributeEntityTypes = attributeDefinitions.stream()
							.map(attributeDefinition -> attributeDefinition.attribute().entityType())
							.distinct()
							.collect(toList());
			if (attributeEntityTypes.size() > 1) {
				throw new IllegalArgumentException("Multiple entity types found among attribute definitions: " +
								attributeEntityTypes + " when defining entity: " + entityType);
			}
			if (!entityType.equals(attributeEntityTypes.get(0))) {
				throw new IllegalArgumentException("Entity definition: " + entityType + ", " + attributeEntityTypes.get(0) + " found in attribute definitions");
			}
			this.attributeMap = unmodifiableMap(attributeMap(attributeDefinitions));
			this.attributeNameMap = unmodifiableMap(attributeNameMap(attributeMap));
			this.attributeDefinitions = unmodifiableList(new ArrayList<>(attributeMap.values()));
			this.columnDefinitions = unmodifiableList(columnDefinitions());
			this.columns = unmodifiableList(columnDefinitions.stream()
							.map(ColumnDefinition::attribute)
							.collect(toList()));
			this.primaryKeyColumnDefinitions = unmodifiableList(primaryKeyColumnDefinitions());
			this.primaryKeyColumns = unmodifiableList(primaryKeyColumns());
			this.foreignKeyDefinitions = unmodifiableList(foreignKeyDefinitions());
			this.foreignKeyDefinitionMap = unmodifiableMap(foreignKeyDefinitionMap());
			this.columnForeignKeyDefinitions = unmodifiableMap(columnForeignKeyDefinitions());
			validateSharedColumns(columnForeignKeyDefinitions, entityType);
			this.derivedAttributes = unmodifiableMap(derivedAttributes());
			this.defaultSelectAttributes = unmodifiableList(defaultSelectAttributes());
		}

		private Map<Attribute<?>, AttributeDefinition<?>> attributeMap(List<AttributeDefinition<?>> attributeDefinitions) {
			preventDuplicateAttributeNames(attributeDefinitions);
			Map<Attribute<?>, AttributeDefinition<?>> attributes = new HashMap<>(attributeDefinitions.size());
			for (AttributeDefinition<?> attributeDefinition : attributeDefinitions) {
				if (!(attributeDefinition instanceof ForeignKeyDefinition)) {
					validateAndAddAttribute(attributeDefinition, attributes, entityType);
				}
			}
			validatePrimaryKeyAttributes(attributes, entityType);

			configureForeignKeyColumns(attributeDefinitions.stream()
							.filter(ForeignKeyDefinition.class::isInstance)
							.map(ForeignKeyDefinition.class::cast)
							.collect(toList()), attributes);
			for (AttributeDefinition<?> attributeDefinition : attributeDefinitions) {
				if (attributeDefinition instanceof ForeignKeyDefinition) {
					validateAndAddAttribute(attributeDefinition, attributes, entityType);
				}
			}
			Map<Attribute<?>, AttributeDefinition<?>> ordereredMap = new LinkedHashMap<>(attributeDefinitions.size());
			//retain the original attribute order
			for (AttributeDefinition<?> attributeDefinition : attributeDefinitions) {
				ordereredMap.put(attributeDefinition.attribute(), attributes.get(attributeDefinition.attribute()));
			}

			return ordereredMap;
		}

		private Map<Column<?>, Collection<ForeignKeyDefinition>> columnForeignKeyDefinitions() {
			Map<Column<?>, Collection<ForeignKeyDefinition>> foreignKeyMap = new HashMap<>();
			foreignKeyDefinitions.forEach(foreignKeyDefinition ->
							foreignKeyDefinition.references().forEach(reference ->
											foreignKeyMap.computeIfAbsent(reference.column(),
															columnAttribute -> new ArrayList<>()).add(foreignKeyDefinition)));

			return foreignKeyMap;
		}

		private void configureForeignKeyColumns(List<ForeignKeyDefinition> foreignKeyDefinitions,
																						Map<Attribute<?>, AttributeDefinition<?>> attributeMap) {
			Map<ForeignKey, List<ColumnDefinition<?>>> foreignKeyColumnDefinitions = foreignKeyDefinitions.stream()
							.map(ForeignKeyDefinition::attribute)
							.collect(toMap(Function.identity(), foreignKey -> foreignKeyColumnDefinitions(foreignKey, attributeMap)));
			foreignKeyColumns.addAll(foreignKeyColumnDefinitions.values().stream()
							.flatMap(definitions -> definitions.stream().map(ColumnDefinition::attribute))
							.collect(toSet()));
		}

		private List<ForeignKeyDefinition> foreignKeyDefinitions() {
			return attributeDefinitions.stream()
							.filter(ForeignKeyDefinition.class::isInstance)
							.map(ForeignKeyDefinition.class::cast)
							.collect(toList());
		}

		private List<ColumnDefinition<?>> columnDefinitions() {
			return attributeDefinitions.stream()
							.filter(ColumnDefinition.class::isInstance)
							.map(column -> (ColumnDefinition<?>) column)
							.collect(toList());
		}

		private List<Attribute<?>> defaultSelectAttributes() {
			List<Attribute<?>> selectableAttributes = columnDefinitions.stream()
							.filter(ColumnDefinition::selected)
							.map(AttributeDefinition::attribute)
							.collect(toList());
			selectableAttributes.addAll(foreignKeyDefinitions.stream()
							.map(ForeignKeyDefinition::attribute)
							.filter(this::basedOnSelectedColumns)
							.collect(toList()));

			return selectableAttributes;
		}

		private boolean basedOnSelectedColumns(ForeignKey foreignKey) {
			return Collections.disjoint(foreignKey.references().stream()
							.map(Reference::column)
							.collect(toSet()), columnDefinitions.stream()
							.filter(column -> !column.selected())
							.map(ColumnDefinition::attribute)
							.collect(toSet()));
		}

		private Map<Attribute<?>, Set<Attribute<?>>> derivedAttributes() {
			Map<Attribute<?>, Set<Attribute<?>>> derivedAttributeMap = new HashMap<>();
			preventDerivedAttributeCycle(attributeMap);
			attributeDefinitions.stream()
							.filter(DerivedAttributeDefinition.class::isInstance)
							.map(DerivedAttributeDefinition.class::cast)
							.forEach(derived -> {
								List<Attribute<?>> sources = derived.sources();
								validateSourceAttributes(derived.attribute(), sources);
								for (Attribute<?> source : sources) {
									derivedAttributeMap.computeIfAbsent(source, attribute -> new HashSet<>()).add(derived.attribute());
								}
							});

			return derivedAttributeMap;
		}

		private List<ColumnDefinition<?>> primaryKeyColumnDefinitions() {
			return attributeDefinitions.stream()
							.filter(ColumnDefinition.class::isInstance)
							.map(column -> (ColumnDefinition<?>) column)
							.filter(ColumnDefinition::primaryKey)
							.sorted(comparingInt(ColumnDefinition::keyIndex))
							.collect(toList());
		}

		private List<Column<?>> primaryKeyColumns() {
			return primaryKeyColumnDefinitions.stream()
							.map(ColumnDefinition::attribute)
							.collect(toList());
		}

		private void validateSourceAttributes(Attribute<?> derivedAttribute, List<Attribute<?>> sourceAttributes) {
			sourceAttributes.forEach(sourceAttribute -> {
				if (!attributeMap.containsKey(sourceAttribute)) {
					throw new IllegalArgumentException("Source attribute " + sourceAttribute + " of derived attribute "
									+ derivedAttribute + " is not part of entity " + entityType);
				}
			});
		}

		private static void preventDuplicateAttributeNames(List<AttributeDefinition<?>> attributeDefinitions) {
			Set<String> attributeNames = new HashSet<>();
			for (AttributeDefinition<?> attributeDefinition : attributeDefinitions) {
				if (attributeNames.contains(attributeDefinition.attribute().name())) {
					throw new IllegalArgumentException("Duplicate attribute name: " + attributeDefinition.attribute());
				}
				attributeNames.add(attributeDefinition.attribute().name());
			}
		}

		private static void preventDerivedAttributeCycle(Map<Attribute<?>, AttributeDefinition<?>> attributes) {
			attributes.values().stream()
							.filter(DerivedAttributeDefinition.class::isInstance)
							.map(DerivedAttributeDefinition.class::cast)
							.forEach(derivedDefinition -> checkForCycle(derivedDefinition, attributes, new LinkedHashSet<>()));
		}

		private static void checkForCycle(DerivedAttributeDefinition<?> derivedDefinition,
																			Map<Attribute<?>, AttributeDefinition<?>> attributes,
																			Set<Attribute<?>> path) {
			Attribute<?> attribute = derivedDefinition.attribute();
			if (!path.add(attribute)) {
				throw new IllegalStateException("Derived attribute cycle detected: " + path);
			}
			derivedDefinition.sources().stream()
							.map(attributes::get)
							.filter(DerivedAttributeDefinition.class::isInstance)
							.map(DerivedAttributeDefinition.class::cast)
							.forEach(sourceDefinition -> checkForCycle(sourceDefinition, attributes, path));
			path.remove(attribute);
		}

		// A column shared by foreign keys, set by more than one of them, each one setting or clearing it for the others
		private static void validateSharedColumns(Map<Column<?>, Collection<ForeignKeyDefinition>> columnForeignKeyDefinitions,
																							EntityType entityType) {
			columnForeignKeyDefinitions.forEach((column, foreignKeyDefinitions) -> {
				List<ForeignKey> setting = foreignKeyDefinitions.stream()
								.filter(foreignKeyDefinition -> !foreignKeyDefinition.readOnly(column))
								.map(ForeignKeyDefinition::attribute)
								.collect(toList());
				if (setting.size() > 1) {
					throw new IllegalArgumentException(COLUMN_CAPITALIZED + " " + column + " is set by more than one foreign key " + setting +
									" in entity: " + entityType + ", it must be read-only in all of them but one at most");
				}
			});
		}

		private static Map<String, Attribute<?>> attributeNameMap(Map<Attribute<?>, AttributeDefinition<?>> attributeDefinitions) {
			return attributeDefinitions.keySet().stream()
							.collect(toMap(Attribute::name, Function.identity()));
		}

		private static void validateAndAddAttribute(AttributeDefinition<?> definition, Map<Attribute<?>,
						AttributeDefinition<?>> attributeDefinitions, EntityType entityType) {
			validate(definition, attributeDefinitions, entityType);
			attributeDefinitions.put(definition.attribute(), definition);
		}

		private static void validatePrimaryKeyAttributes(Map<Attribute<?>, AttributeDefinition<?>> attributeDefinitions, EntityType entityType) {
			Set<Integer> usedPrimaryKeyIndexes = new LinkedHashSet<>();
			for (AttributeDefinition<?> definition : attributeDefinitions.values()) {
				if (definition instanceof ColumnDefinition && ((ColumnDefinition<?>) definition).primaryKey()) {
					Integer index = ((ColumnDefinition<?>) definition).keyIndex();
					if (usedPrimaryKeyIndexes.contains(index)) {
						throw new IllegalArgumentException("Primary key index " + index + " of column " + definition.attribute()
										+ " has already been used in entity " + entityType);
					}
					usedPrimaryKeyIndexes.add(index);
				}
			}
			usedPrimaryKeyIndexes.stream()
							.min(Integer::compareTo)
							.ifPresent(minPrimaryKeyIndex -> {
								if (minPrimaryKeyIndex != 0) {
									throw new IllegalArgumentException("Minimum primary key index is "
													+ minPrimaryKeyIndex + " for entity " + entityType + ", when it should be 0");
								}
							});
			usedPrimaryKeyIndexes.stream()
							.max(Integer::compareTo)
							.ifPresent(maxPrimaryKeyIndex -> {
								if (usedPrimaryKeyIndexes.size() != maxPrimaryKeyIndex + 1) {
									throw new IllegalArgumentException("Expecting " + (maxPrimaryKeyIndex + 1)
													+ " primary key columns for entity " + entityType + ", but found only "
													+ usedPrimaryKeyIndexes.size() + " distinct primary key indexes "
													+ usedPrimaryKeyIndexes.stream().sorted().collect(toList()));
								}
							});
		}

		private static void validate(AttributeDefinition<?> definition, Map<Attribute<?>, AttributeDefinition<?>> attributeDefinitions, EntityType entityType) {
			if (!entityType.equals(definition.entityType())) {
				throw new IllegalArgumentException("Attribute entityType (" +
								definition.entityType() + ") in attribute " + definition.attribute() +
								" does not match the definition entityType: " + entityType);
			}
			if (attributeDefinitions.containsKey(definition.attribute())) {
				throw new IllegalArgumentException("Attribute " + definition.attribute() + " (" + definition.caption() + ")"
								+ " has already been defined as: " + attributeDefinitions.get(definition.attribute()) + " in entity: " + entityType);
			}
		}

		private Map<ForeignKey, ForeignKeyDefinition> foreignKeyDefinitionMap() {
			return foreignKeyDefinitions.stream()
							.collect(toMap(ForeignKeyDefinition::attribute, Function.identity()));
		}

		private static List<ColumnDefinition<?>> foreignKeyColumnDefinitions(ForeignKey foreignKey, Map<Attribute<?>,
						AttributeDefinition<?>> attributeDefinitions) {
			return foreignKey.references().stream()
							.map(reference -> foreignKeyColumnDefinition(reference, attributeDefinitions, foreignKey))
							.collect(toList());
		}

		private static ColumnDefinition<?> foreignKeyColumnDefinition(Reference<?> reference, Map<Attribute<?>,
						AttributeDefinition<?>> attributeMap, ForeignKey foreignKey) {
			ColumnDefinition<?> definition = (ColumnDefinition<?>) attributeMap.get(reference.column());
			if (definition == null) {
				throw new IllegalArgumentException("Column: " + reference.column()
								+ " not found when initializing foreign key: " + foreignKey);
			}

			return definition;
		}
	}

	static final class DefaultAttributesStep implements Builder.AttributesStep {

		private final EntityType entityType;

		DefaultAttributesStep(EntityType entityType) {
			this.entityType = entityType;
		}

		@Override
		public Builder attributes(AttributeDefinition.Builder<?, ?> definitionBuilder, AttributeDefinition.Builder<?, ?>... additional) {
			List<AttributeDefinition.Builder<?, ?>> attributeDefinitions = new ArrayList<>(requireNonNull(additional).length + 1);
			attributeDefinitions.add(definitionBuilder);
			attributeDefinitions.addAll(asList(additional));

			return attributes(attributeDefinitions);
		}

		@Override
		public Builder attributes(List<? extends AttributeDefinition.Builder<?, ?>> definitionBuilders) {
			return new DefaultBuilder(entityType, requireNonNull(definitionBuilders).stream()
							.map(AttributeDefinition.Builder::build)
							.collect(toList()));
		}
	}

	static final class DefaultBuilder implements Builder {

		private final EntityAttributes attributes;

		private String table;
		private @Nullable Map<ConditionType, ConditionString> conditionStrings;
		private @Nullable String caption;
		private String captionResource;
		private boolean captionResourceRequested;
		private @Nullable String description;
		private String descriptionResource;
		private boolean descriptionResourceRequested;
		private boolean smallDataset;
		private boolean readOnly;
		private boolean optimisticLocking = OPTIMISTIC_LOCKING.getOrThrow();
		private @Nullable OrderBy orderBy;
		private @Nullable String selectTable;
		private @Nullable EntitySelectQuery selectQuery;
		private Function<Entity, String> formatter = DefaultEntity.DEFAULT_FORMATTER;
		private boolean cacheToString = true;
		private @Nullable Comparator<Entity> comparator;
		private EntityValidator validator = DefaultEntity.DEFAULT_VALIDATOR;
		private Predicate<Entity> exists = DefaultEntity.DEFAULT_EXISTS;

		DefaultBuilder(EntityType entityType, List<AttributeDefinition<?>> attributeDefinitions) {
			this.attributes = new EntityAttributes(entityType, attributeDefinitions);
			this.table = attributes.entityType.name();
			this.captionResource = attributes.entityType.name();
			this.descriptionResource = attributes.entityType.name() + ".description";
		}

		@Override
		public Builder table(String table) {
			if (nullOrEmpty(table)) {
				throw new IllegalArgumentException("Table name must be non-empty");
			}
			this.table = table;
			return this;
		}

		@Override
		public Builder condition(ConditionType conditionType, ConditionString conditionString) {
			requireNonNull(conditionType);
			requireNonNull(conditionString);
			if (this.conditionStrings == null) {
				this.conditionStrings = new HashMap<>();
			}
			if (this.conditionStrings.containsKey(conditionType)) {
				throw new IllegalStateException("ConditionString for condition " + conditionType + " has already been added");
			}
			this.conditionStrings.put(conditionType, conditionString);
			return this;
		}

		@Override
		public Builder caption(String caption) {
			if (captionResourceRequested) {
				throw new IllegalStateException("Caption resource key has already been set for entity: " + attributes.entityType);
			}
			this.caption = requireNonNull(caption);
			return this;
		}

		@Override
		public Builder captionResource(String captionResource) {
			if (this.caption != null) {
				throw new IllegalStateException("Caption has already been set for entity: " + attributes.entityType);
			}
			this.captionResource = requireNonNull(captionResource);
			this.captionResourceRequested = true;
			return this;
		}

		@Override
		public Builder descriptionResource(String descriptionResource) {
			if (this.description != null) {
				throw new IllegalStateException("Description has already been set for entity: " + attributes.entityType);
			}
			this.descriptionResource = requireNonNull(descriptionResource);
			this.descriptionResourceRequested = true;
			return this;
		}

		@Override
		public Builder description(@Nullable String description) {
			if (description != null && descriptionResourceRequested) {
				throw new IllegalStateException("Description resource key has already been set for entity: " + attributes.entityType);
			}
			this.description = description;
			return this;
		}

		@Override
		public Builder smallDataset(boolean smallDataset) {
			this.smallDataset = smallDataset;
			return this;
		}

		@Override
		public Builder readOnly(boolean readOnly) {
			this.readOnly = readOnly;
			return this;
		}

		@Override
		public Builder optimisticLocking(boolean optimisticLocking) {
			this.optimisticLocking = optimisticLocking;
			return this;
		}

		@Override
		public Builder orderBy(OrderBy orderBy) {
			for (OrderBy.OrderByColumn orderByColumn : requireNonNull(orderBy).columns()) {
				if (!(attributes.attributeMap.get(orderByColumn.column()) instanceof ColumnDefinition)) {
					throw new IllegalArgumentException("Order by column " + orderByColumn.column()
									+ " is not a column of entity: " + attributes.entityType);
				}
			}
			this.orderBy = orderBy;
			return this;
		}

		@Override
		public Builder selectTable(String selectTable) {
			this.selectTable = requireNonNull(selectTable);
			return this;
		}

		@Override
		public Builder selectQuery(EntitySelectQuery selectQuery) {
			this.selectQuery = requireNonNull(selectQuery);
			return this;
		}

		@Override
		public Builder comparator(Comparator<Entity> comparator) {
			this.comparator = requireNonNull(comparator);
			return this;
		}

		@Override
		public Builder formatter(Attribute<?> attribute) {
			if (!attributes.attributeMap.containsKey(requireNonNull(attribute))) {
				throw new IllegalArgumentException("Attribute " + attribute + " not found in entity: " + attributes.entityType);
			}
			return formatter(EntityFormatter.builder()
							.value(attribute)
							.build());
		}

		@Override
		public Builder formatter(Function<Entity, String> formatter) {
			this.formatter = requireNonNull(formatter);
			return this;
		}

		@Override
		public Builder formatter(EntityFormatter formatter) {
			return formatter((Function<Entity, String>) formatter);
		}

		@Override
		public Builder cacheToString(boolean cacheToString) {
			this.cacheToString = cacheToString;
			return this;
		}

		@Override
		public Builder validator(EntityValidator validator) {
			this.validator = requireNonNull(validator);
			return this;
		}

		@Override
		public Builder exists(Predicate<Entity> exists) {
			this.exists = requireNonNull(exists);
			return this;
		}

		@Override
		public EntityDefinition build() {
			return new DefaultEntityDefinition(this);
		}
	}
}
