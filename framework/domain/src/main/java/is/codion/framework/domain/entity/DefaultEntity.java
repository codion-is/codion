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
 * Copyright (c) 2008 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity;

import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.AttributeDefinition;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.DerivedPropertyDefinition;
import is.codion.framework.domain.entity.attribute.DerivedValue;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKeyDefinition;
import is.codion.framework.domain.entity.attribute.Property;
import is.codion.framework.domain.entity.attribute.PropertyDefinition;
import is.codion.framework.domain.entity.attribute.ValueAttributeDefinition;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import static java.util.Collections.*;
import static java.util.Objects.requireNonNull;

sealed class DefaultEntity implements Entity, Serializable permits ImmutableEntity {

	@Serial
	private static final long serialVersionUID = 1;

	static final DefaultFormatter DEFAULT_FORMATTER = new DefaultFormatter();
	static final EntityValidator DEFAULT_VALIDATOR = new DefaultEntityValidator();
	static final Predicate<Entity> DEFAULT_EXISTS = new DefaultEntityExists();

	protected EntityDefinition definition;
	protected Map<Attribute<?>, @Nullable Object> values = EMPTY_MAP;
	protected @Nullable Map<Attribute<?>, @Nullable Object> originalValues;

	private @Nullable String toStringCache;
	private @Nullable Map<ForeignKey, Key> foreignKeyCache;
	private @Nullable Key primaryKey;
	// the hash code of an entity without a primary key, null until computed and after a column value changes
	private @Nullable Integer pseudoKeyHashCode;

	protected DefaultEntity(EntityDefinition definition) {
		this.definition = requireNonNull(definition);
	}

	DefaultEntity(Key key) {
		this(requireNonNull(key).definition(), createValueMap(key), EMPTY_MAP);
		if (key.primary()) {
			this.primaryKey = key;
		}
	}

	DefaultEntity(EntityDefinition definition, Map<? extends Attribute<?>, ?> values, Map<? extends Attribute<?>, ?> originalValues) {
		this(definition);
		this.values = validate(new HashMap<>(requireNonNull(values)));
		this.originalValues = requireNonNull(originalValues).isEmpty() ? null : validate(new HashMap<>(originalValues));
	}

	@Override
	public final EntityType type() {
		return definition.type();
	}

	@Override
	public final EntityDefinition definition() {
		return definition;
	}

	@Override
	public final Key primaryKey() {
		if (keyless()) {
			// not kept, a copy of every column value, equals() and hashCode() doing without it
			return createPseudoPrimaryKey(false);
		}
		if (primaryKey == null) {
			primaryKey = createPrimaryKey(false);
		}

		return primaryKey;
	}

	@Override
	public final Key originalPrimaryKey() {
		return createPrimaryKey(true);
	}

	@Override
	public final boolean modified() {
		if (originalValues != null) {
			for (Attribute<?> attribute : originalValues.keySet()) {
				AttributeDefinition<?> attributeDefinition = definition.attributes().definition(attribute);
				if (attributeDefinition instanceof ColumnDefinition &&
								(((ColumnDefinition<?>) attributeDefinition).updatable())) {
					return true;
				}
				if (attributeDefinition instanceof PropertyDefinition &&
								((PropertyDefinition<?>) attributeDefinition).modifies()) {
					return true;
				}
			}
		}

		return false;
	}

	@Override
	public final @Nullable <T> T get(Attribute<T> attribute) {
		return cached(definition.attributes().definition(attribute));
	}

	@Override
	public final <T> Optional<T> optional(Attribute<T> attribute) {
		return Optional.ofNullable(get(attribute));
	}

	@Override
	public final @Nullable <T> T original(Attribute<T> attribute) {
		return original(definition.attributes().definition(attribute));
	}

	@Override
	public final boolean present(Attribute<?> attribute) {
		return !isNull(definition.attributes().definition(attribute));
	}

	@Override
	public final boolean modified(Attribute<?> attribute) {
		definition.attributes().definition(attribute);
		return isModified(attribute);
	}

	@Override
	public final boolean exists() {
		return definition.exists().test(this);
	}

	@Override
	public final @Nullable Entity entity(ForeignKey foreignKey) {
		Entity entity = (Entity) values.get(requireNonNull(foreignKey));
		if (entity == null) {//possibly not loaded
			Key key = key(foreignKey);
			if (key != null) {
				return new DefaultEntity(key);
			}
		}

		return entity;
	}

	@Override
	public final String formatted(Attribute<?> attribute) {
		return formatted(definition.attributes().definition(attribute));
	}

	@Override
	public @Nullable <T> T set(Attribute<T> attribute, @Nullable T value) {
		return set(definition.attributes().definition(attribute), value);
	}

	@Override
	public void save(Attribute<?> attribute) {
		removeOriginalValue(requireNonNull(attribute));
	}

	@Override
	public void save() {
		originalValues = null;
	}

	@Override
	public void revert(Attribute<?> attribute) {
		AttributeDefinition<?> attributeDefinition = definition.attributes().definition(attribute);
		if (isModified(attribute)) {
			set((AttributeDefinition<Object>) attributeDefinition, original(attributeDefinition));
		}
	}

	@Override
	public void revert() {
		if (originalValues != null) {
			for (Attribute<?> attribute : new ArrayList<>(originalValues.keySet())) {
				revert(attribute);
			}
		}
	}

	@Override
	public @Nullable <T> T remove(Attribute<T> attribute) {
		AttributeDefinition<T> attributeDefinition = definition.attributes().definition(attribute);
		T value = null;
		if (values.containsKey(attribute)) {
			value = (T) values.remove(attribute);
			removeOriginalValue(attribute);
			if (attributeDefinition instanceof ColumnDefinition && ((ColumnDefinition<?>) attributeDefinition).primaryKey()) {
				primaryKey = null;
			}
			if (attribute instanceof Column) {
				pseudoKeyHashCode = null;
				definition.foreignKeys().definitions((Column<?>) attribute)
								.forEach(foreignKeyDefinition -> {
									//the cached key is derived from the reference column, invalidate it and drop any now-invalid entity value
									removeCachedKey(foreignKeyDefinition.attribute());
									remove(foreignKeyDefinition.attribute());
								});
			}
			clearDerivedCache(attribute);
			toStringCache = null;
		}

		return value;
	}

	@Override
	public Map<Attribute<?>, Object> set(@Nullable Entity entity) {
		if (entity == this) {
			return EMPTY_MAP;
		}
		if (entity != null && !definition.type().equals(entity.type())) {
			throw new IllegalArgumentException("Entity of type: " + definition.type() + " expected, got: " + entity.type());
		}

		return populateValues(entity);
	}

	@Override
	public final Copy copy() {
		return new DefaultCopy(this);
	}

	@Override
	public final Entity immutable() {
		if (!mutable()) {
			return this;
		}

		return new ImmutableEntity(this);
	}

	@Override
	public final boolean mutable() {
		return !(this instanceof ImmutableEntity);
	}

	@Override
	public final boolean valuesEqual(Entity entity) {
		return valuesEqual(entity, definition.attributes().get());
	}

	@Override
	public final boolean valuesEqual(Entity entity, Collection<? extends Attribute<?>> attributes) {
		if (!definition.type().equals(requireNonNull(entity).type())) {
			throw new IllegalArgumentException("Entity of type: " + definition.type() + " expected, got: " + entity.type());
		}

		return requireNonNull(attributes).stream()
						.allMatch(attribute -> valueEqual(entity, attribute));
	}

	/**
	 * An entity without a primary key equals another when their pseudo keys are equal, compared here without building
	 * them: the same columns present, holding equal values, an array compared by its contents.
	 * @param obj the object to compare with
	 * @return true if the given object is an Entity and its primary key is equal to this ones
	 * @see #valuesEqual(Entity)
	 */
	@Override
	public final boolean equals(Object obj) {
		if (this == obj) {
			return true;
		}
		if (!(obj instanceof DefaultEntity)) {
			return false;
		}
		if (keyless()) {
			return pseudoKeyEqual((DefaultEntity) obj);
		}

		return primaryKey().equals(((Entity) obj).primaryKey());
	}

	/**
	 * @param entity the entity to compare with
	 * @return the compare result from comparing {@code entity} with this Entity instance
	 * @see EntityDefinition.Builder#comparator(java.util.Comparator)
	 */
	@Override
	public final int compareTo(Entity entity) {
		return definition.comparator().compare(this, entity);
	}

	/**
	 * Returns the hash code of the primary key, of an entity without one the hash code its pseudo key has, computed
	 * without building it and kept until a column value changes
	 */
	@Override
	public final int hashCode() {
		if (keyless()) {
			Integer hashCode = pseudoKeyHashCode;
			if (hashCode == null) {
				Integer computed = CompositeColumnKey.computeHashCode(definition, presentColumns(), values::get);
				hashCode = computed == null ? 0 : computed;
				pseudoKeyHashCode = hashCode;
			}

			return hashCode;
		}

		return primaryKey().hashCode();
	}

	/**
	 * <p>Returns a String representation of this entity.
	 * <p>Note that if this entitys {@link EntityFormatter} returns null for some reason, the default formatter is used instead.
	 * <p>The result of this method call is cached by default.
	 * @return a string representation of this entity
	 * @see EntityDefinition.Builder#formatter(java.util.function.Function)
	 * @see EntityDefinition.Builder#cacheToString(boolean)
	 * @see EntityDefinition#formatter()
	 * @see EntityDefinition#cacheToString()
	 */
	@Override
	public String toString() {
		if (definition.cacheToString()) {
			if (toStringCache == null) {
				toStringCache = createToString();
			}

			return toStringCache;
		}

		return createToString();
	}

	@Override
	public final @Nullable Key key(ForeignKey foreignKey) {
		definition.foreignKeys().definition(foreignKey);
		Key cachedReferencedKey = cachedKey(foreignKey);
		if (cachedReferencedKey != null) {
			return cachedReferencedKey;
		}

		return createAndCacheReferencedKey(foreignKey);
	}

	@Override
	public final boolean contains(Attribute<?> attribute) {
		if (values.containsKey(requireNonNull(attribute))) {
			return true;
		}
		// a derived value contained where its sources are, cached or not, the definition looked up only for a property,
		// the one kind of attribute which may be derived
		if (!(attribute instanceof Property) || !attribute.entityType().equals(definition.type())) {
			return false;
		}
		AttributeDefinition<?> attributeDefinition = definition.attributes().definition(attribute);

		return attributeDefinition.derived() && sourcesPresent((DerivedPropertyDefinition<?>) attributeDefinition);
	}

	@Override
	public final Set<Map.Entry<Attribute<?>, Object>> entrySet() {
		return unmodifiableSet(values.entrySet());
	}

	@Override
	public final Set<Map.Entry<Attribute<?>, Object>> originalEntrySet() {
		if (originalValues == null) {
			return emptySet();
		}

		return unmodifiableSet(originalValues.entrySet());
	}

	private <T> String formatted(AttributeDefinition<T> attributeDefinition) {
		Attribute<T> attribute = attributeDefinition.attribute();
		if (attribute instanceof ForeignKey && values.get(attribute) == null) {
			Key key = key((ForeignKey) attribute);
			if (key != null) {
				return key.toString();
			}
		}

		return attributeDefinition.formatted(cached(attributeDefinition));
	}

	private String createToString() {
		String string = definition.formatter().apply(this);
		if (string == null) {
			return DEFAULT_FORMATTER.apply(this);
		}

		return string;
	}

	private void clear() {
		values.clear();
		originalValues = null;
		primaryKey = null;
		pseudoKeyHashCode = null;
		foreignKeyCache = null;
		toStringCache = null;
	}

	private Map<Attribute<?>, Object> populateValues(@Nullable Entity entity) {
		Map<Attribute<?>, Object> previousValues = currentValues();
		clear();
		if (entity != null) {
			entity.entrySet().forEach(entry -> values.put(entry.getKey(), entry.getValue()));
			Set<Map.Entry<Attribute<?>, Object>> originalEntrySet = entity.originalEntrySet();
			if (!originalEntrySet.isEmpty()) {
				originalValues = new HashMap<>();
				originalEntrySet.forEach(entry -> originalValues.put(entry.getKey(), entry.getValue()));
			}
		}
		previousValues.entrySet().removeIf(new Unmodified());

		return unmodifiableMap(previousValues);
	}

	private Map<Attribute<?>, Object> currentValues() {
		return definition.attributes().definitions().stream()
						.collect(HashMap::new, (map, attributeDefinition) ->
										map.put(attributeDefinition.attribute(), get(attributeDefinition)), HashMap::putAll);
	}

	private @Nullable <T> T get(AttributeDefinition<T> attributeDefinition) {
		if (attributeDefinition.derived()) {
			return derived((DerivedPropertyDefinition<T>) attributeDefinition);
		}

		return (T) values.get(attributeDefinition.attribute());
	}

	private @Nullable <T> T cached(AttributeDefinition<T> attributeDefinition) {
		if (attributeDefinition instanceof DerivedPropertyDefinition<T>) {
			DerivedPropertyDefinition<T> derivedDefinition = (DerivedPropertyDefinition<T>) attributeDefinition;
			if (derivedDefinition.cached()) {
				return derivedCached(derivedDefinition);
			}

			return derived(derivedDefinition);
		}

		return (T) values.get(attributeDefinition.attribute());
	}

	/**
	 * Forces every cached derived value into the values map, those whose sources are present, one with a source
	 * missing never cached. Called during {@link ImmutableEntity} construction (single-threaded) so that
	 * {@link #derivedCached} never has to write the map afterwards, keeping shared immutable instances genuinely
	 * read-only and therefore thread-safe.
	 */
	final void populateCachedDerivedValues() {
		for (AttributeDefinition<?> attributeDefinition : definition.attributes().definitions()) {
			if (attributeDefinition instanceof DerivedPropertyDefinition
							&& ((DerivedPropertyDefinition<?>) attributeDefinition).cached()) {
				cached(attributeDefinition);
			}
		}
	}

	private @Nullable <T> T original(AttributeDefinition<T> attributeDefinition) {
		if (attributeDefinition.derived()) {
			return derivedOriginal((DerivedPropertyDefinition<T>) attributeDefinition);
		}
		if (isModified(attributeDefinition.attribute())) {
			return (T) originalValues.get(attributeDefinition.attribute());
		}

		return get(attributeDefinition);
	}

	private @Nullable <T> T set(AttributeDefinition<T> attributeDefinition, @Nullable T value) {
		T newValue = validateAndAdjustValue(attributeDefinition, value);
		Attribute<T> attribute = attributeDefinition.attribute();
		boolean initialization = !values.containsKey(attribute);
		T previousValue = (T) values.put(attribute, newValue);
		if (!initialization && Objects.deepEquals(previousValue, newValue)) {
			return newValue;
		}
		if (!initialization) {
			updateOriginalValue(attribute, newValue, previousValue);
		}
		if (attributeDefinition instanceof ColumnDefinition) {
			updateRelatedKeys((ColumnDefinition<T>) attributeDefinition, newValue);
		}
		if (attributeDefinition instanceof ForeignKeyDefinition) {
			updateReferencedColumns((ForeignKeyDefinition) attributeDefinition, (Entity) newValue);
		}
		clearDerivedCache(attribute);
		toStringCache = null;

		return previousValue;
	}

	private void clearDerivedCache(Attribute<? extends Object> sourceAttribute) {
		Collection<Property<?>> derivedFrom = definition.attributes().derivedFrom(sourceAttribute);
		if (!derivedFrom.isEmpty()) {
			derivedFrom.forEach(values::remove);
			derivedFrom.forEach(this::clearDerivedCache);
		}
	}

	private <T> boolean isNull(AttributeDefinition<T> attributeDefinition) {
		if (attributeDefinition instanceof ForeignKeyDefinition) {
			return isReferenceNull(((ForeignKeyDefinition) attributeDefinition).attribute());
		}

		return cached(attributeDefinition) == null;
	}

	private boolean isReferenceNull(ForeignKey foreignKey) {
		List<ForeignKey.Reference<?>> references = foreignKey.references();
		if (references.size() == 1) {
			return !present(references.get(0).column());
		}
		EntityDefinition referencedEntity = definition.foreignKeys().referencedBy(foreignKey);
		for (int i = 0; i < references.size(); i++) {
			ForeignKey.Reference<?> reference = references.get(i);
			ColumnDefinition<?> referencedColumn = referencedEntity.columns().definition(reference.referenced());
			if (!referencedColumn.nullable() && !present(reference.column())) {
				return true;
			}
		}

		return false;
	}

	private @Nullable <T> T validateAndAdjustValue(AttributeDefinition<T> attributeDefinition, @Nullable T value) {
		if (attributeDefinition.derived()) {
			throw new IllegalArgumentException("Can not set the value of a derived property");
		}
		if (value == null) {
			return null;
		}
		if (attributeDefinition instanceof ValueAttributeDefinition) {
			ValueAttributeDefinition<T> valueAttrDef = (ValueAttributeDefinition<T>) attributeDefinition;
			if (!valueAttrDef.validItem(value)) {
				throw new IllegalArgumentException("Invalid item value: " + value + " for attribute " + attributeDefinition.attribute());
			}
		}
		attributeDefinition.attribute().type().validate(value);
		if (attributeDefinition instanceof ForeignKeyDefinition) {
			return (T) validateForeignKeyValue((ForeignKeyDefinition) attributeDefinition, (Entity) value);
		}
		if (attributeDefinition instanceof ValueAttributeDefinition) {
			ValueAttributeDefinition<T> valueAttrDef = (ValueAttributeDefinition<T>) attributeDefinition;
			if (attributeDefinition.attribute().type().isString() && valueAttrDef.trim()) {
				return (T) ((String) value).trim();
			}
		}

		return adjustDecimalFractionDigits(attributeDefinition, value);
	}

	private Entity validateForeignKeyValue(ForeignKeyDefinition foreignKeyDefinition, Entity foreignKeyValue) {
		EntityType referencedType = foreignKeyDefinition.attribute().referencedType();
		if (!Objects.equals(referencedType, foreignKeyValue.type())) {
			throw new IllegalArgumentException("Entity of type " + referencedType +
							" expected for foreign key " + foreignKeyDefinition + ", got: " + foreignKeyValue.type());
		}
		for (ForeignKey.Reference<?> reference : foreignKeyDefinition.references()) {
			throwIfModifiesReadOnlyReference(foreignKeyDefinition, foreignKeyValue, reference);
		}

		return foreignKeyValue;
	}

	private void throwIfModifiesReadOnlyReference(ForeignKeyDefinition foreignKeyDefinition, Entity foreignKeyValue,
																								ForeignKey.Reference<?> reference) {
		boolean readOnlyReference = foreignKeyDefinition.readOnly(reference.column());
		if (readOnlyReference) {
			boolean containsValue = contains(reference.column());
			if (containsValue) {
				Object currentReferenceValue = get(reference.column());
				Object newReferenceValue = foreignKeyValue.get(reference.referenced());
				// deepEquals not necessary, since we're comparing reference column values
				if (!Objects.equals(currentReferenceValue, newReferenceValue)) {
					throw new IllegalArgumentException("Foreign key " + foreignKeyDefinition + " is not allowed to modify read-only reference: " +
									reference.column() + " from " + currentReferenceValue + " to " + newReferenceValue);
				}
			}
		}
	}

	private <T> void updateRelatedKeys(ColumnDefinition<T> columnDefinition, @Nullable T newValue) {
		if (columnDefinition.primaryKey()) {
			primaryKey = null;
		}
		pseudoKeyHashCode = null;
		if (definition.foreignKeys().contains(columnDefinition.attribute())) {
			removeInvalidForeignKeyValues(columnDefinition.attribute(), newValue);
		}
	}

	private <T> void removeInvalidForeignKeyValues(Column<T> column, @Nullable T value) {
		for (ForeignKeyDefinition foreignKeyDefinition : definition.foreignKeys().definitions(column)) {
			ForeignKey foreignKey = foreignKeyDefinition.attribute();
			Entity foreignKeyEntity = get(foreignKeyDefinition);
			if (foreignKeyEntity != null &&
							//if the value isn't equal to the value in the foreign key,
							//that foreign key reference is invalid and is removed
							// deepEquals not necessary, since we're comparing reference column values
							!Objects.equals(value, foreignKeyEntity.get(foreignKey.reference(column).referenced()))) {
				remove(foreignKey);
			}
			//the cached key is derived from the reference column values, so it is stale once the column changes,
			//whether or not the foreign key entity value itself is loaded
			removeCachedKey(foreignKey);
		}
	}

	/**
	 * Sets the values of the columns used in the reference to the corresponding values found in {@code referencedEntity}.
	 * Example: EntityOne references EntityTwo via entityTwoId, after a call to this method the EntityOne.entityTwoId
	 * attribute has the value of EntityTwos primary key attribute. If {@code referencedEntity} is null then
	 * the corresponding reference values are set to null, unless the foreign key references nothing, a composite one
	 * with some of its columns null, the others then keeping their values: clearing a reference that isn't there
	 * changes nothing.
	 * @param foreignKeyDefinition the foreign key definition
	 * @param referencedEntity the referenced entity
	 */
	private void updateReferencedColumns(ForeignKeyDefinition foreignKeyDefinition, @Nullable Entity referencedEntity) {
		removeCachedKey(foreignKeyDefinition.attribute());
		boolean referencesNothing = referencedEntity == null && key(foreignKeyDefinition.attribute()) == null;
		List<ForeignKey.Reference<?>> references = foreignKeyDefinition.references();
		for (int i = 0; i < references.size(); i++) {
			ForeignKey.Reference<?> reference = references.get(i);
			if (!foreignKeyDefinition.readOnly(reference.column()) && !(referencesNothing && get(reference.column()) != null)) {
				AttributeDefinition<Object> columnDefinition = definition.columns().definition((Column<Object>) reference.column());
				set(columnDefinition, referencedEntity == null ? null : referencedEntity.get(reference.referenced()));
			}
		}
	}

	/**
	 * Creates and caches the key referenced by the given foreign key
	 * @param foreignKey the foreign key
	 * @return the referenced key or null if a valid key can not be created (null values for non-nullable columns)
	 */
	private @Nullable Key createAndCacheReferencedKey(ForeignKey foreignKey) {
		EntityDefinition referencedEntity = definition.foreignKeys().referencedBy(foreignKey);
		List<ForeignKey.Reference<?>> references = foreignKey.references();
		if (references.size() > 1) {
			return createAndCacheCompositeReferenceKey(foreignKey, references, referencedEntity);
		}

		return createAndCacheSingleReferenceKey(foreignKey, references.get(0), referencedEntity);
	}

	private @Nullable Key createAndCacheCompositeReferenceKey(ForeignKey foreignKey,
																														List<ForeignKey.Reference<?>> references,
																														EntityDefinition referencedEntity) {
		Map<Column<?>, @Nullable Object> keyValues = new HashMap<>(references.size());
		for (int i = 0; i < references.size(); i++) {
			ForeignKey.Reference<?> reference = references.get(i);
			ColumnDefinition<?> referencedColumn = referencedEntity.columns().definition(reference.referenced());
			Object value = values.get(reference.column());
			if (value == null && !referencedColumn.nullable()) {
				return null;
			}
			keyValues.put(reference.referenced(), value);
		}
		Set<Column<?>> referencedColumns = keyValues.keySet();
		List<Column<?>> primaryKeyColumns = referencedEntity.primaryKey().columns();
		boolean isPrimaryKey = referencedColumns.size() == primaryKeyColumns.size() && referencedColumns.containsAll(primaryKeyColumns);

		return cacheKey(foreignKey, new CompositeColumnKey(referencedEntity, keyValues, isPrimaryKey));
	}

	private @Nullable Key createAndCacheSingleReferenceKey(ForeignKey foreignKey,
																												 ForeignKey.Reference<?> reference,
																												 EntityDefinition referencedEntityDefinition) {
		Object value = values.get(reference.column());
		if (value == null) {
			return null;
		}

		List<Column<?>> primaryKeyColumns = referencedEntityDefinition.primaryKey().columns();
		boolean isPrimaryKey = primaryKeyColumns.size() == 1 && reference.referenced().equals(primaryKeyColumns.get(0));

		return cacheKey(foreignKey, new SingleColumnKey(definition.foreignKeys()
						.referencedBy(foreignKey), reference.referenced(), value, isPrimaryKey));
	}

	private Key cacheKey(ForeignKey foreignKey, Key key) {
		if (foreignKeyCache == null) {
			foreignKeyCache = new HashMap<>();
		}
		foreignKeyCache.put(foreignKey, key);

		return key;
	}

	private @Nullable Key cachedKey(ForeignKey foreignKey) {
		if (foreignKeyCache == null) {
			return null;
		}

		return foreignKeyCache.get(foreignKey);
	}

	private void removeCachedKey(ForeignKey foreignKey) {
		if (foreignKeyCache != null) {
			foreignKeyCache.remove(foreignKey);
			if (foreignKeyCache.isEmpty()) {
				foreignKeyCache = null;
			}
		}
	}

	/**
	 * Creates a Key for this Entity instance
	 * @param originalValues if true then the original values of the columns involved are used
	 * @return a Key based on the values in this Entity instance
	 */
	private Key createPrimaryKey(boolean originalValues) {
		if (definition.primaryKey().columns().isEmpty()) {
			return createPseudoPrimaryKey(originalValues);
		}
		List<Column<?>> primaryKeyColumns = definition.primaryKey().columns();
		if (primaryKeyColumns.size() == 1) {
			return createSingleColumnPrimaryKey(primaryKeyColumns.get(0), originalValues);
		}

		return createCompositeColumnPrimaryKey(primaryKeyColumns, originalValues);
	}

	private CompositeColumnKey createPseudoPrimaryKey(boolean originalValues) {
		Map<Column<?>, @Nullable Object> allColumnValues = new HashMap<>();
		for (Column<?> column : presentColumns()) {
			allColumnValues.put(column, originalValues ? original(column) : values.get(column));
		}

		return new CompositeColumnKey(definition, allColumnValues, false);
	}

	private boolean keyless() {
		return definition.primaryKey().columns().isEmpty();
	}

	// the columns of a pseudo key, those present
	private List<Column<?>> presentColumns() {
		List<Column<?>> columns = new ArrayList<>();
		for (Column<?> column : definition.columns().get()) {
			if (values.containsKey(column)) {
				columns.add(column);
			}
		}

		return columns;
	}

	// As CompositeColumnKey.equals() compares the pseudo keys, without building them
	private boolean pseudoKeyEqual(DefaultEntity entity) {
		if (!definition.type().equals(entity.definition.type()) || hashCode() != entity.hashCode()) {
			return false;
		}
		List<Column<?>> columns = presentColumns();
		for (Column<?> column : definition.columns().get()) {
			boolean present = values.containsKey(column);
			if (present != entity.values.containsKey(column)
							|| present && !Objects.deepEquals(values.get(column), entity.values.get(column))) {
				return false;
			}
		}

		// a pseudo key which isn't present equals no other
		return CompositeColumnKey.computeHashCode(definition, columns, values::get) != null;
	}

	private SingleColumnKey createSingleColumnPrimaryKey(Column<?> column, boolean originalValues) {
		return new SingleColumnKey(definition, column, originalValues ? original(column) : values.get(column), true);
	}

	private CompositeColumnKey createCompositeColumnPrimaryKey(List<Column<?>> primaryKeyColumn, boolean originalValues) {
		Map<Column<?>, @Nullable Object> keyValues = new HashMap<>(primaryKeyColumn.size());
		for (int i = 0; i < primaryKeyColumn.size(); i++) {
			Column<?> column = primaryKeyColumn.get(i);
			keyValues.put(column, originalValues ? original(column) : values.get(column));
		}

		return new CompositeColumnKey(definition, keyValues, true);
	}

	// Cached only where the sources are present, contains() taking a cached value as present
	private <T> @Nullable T derivedCached(DerivedPropertyDefinition<T> attributeDefinition) {
		if (values.containsKey(attributeDefinition.attribute())) {
			return (T) values.get(attributeDefinition.attribute());
		}
		if (!sourcesPresent(attributeDefinition)) {
			return null;
		}
		T derivedValue = attributeDefinition.value().from(sourceValues(attributeDefinition, false));
		values.put(attributeDefinition.attribute(), derivedValue);

		return derivedValue;
	}

	// Null where a source value is missing, a missing value not being a null one, without calling the provider
	private @Nullable <T> T derived(DerivedPropertyDefinition<T> derivedDefinition) {
		return sourcesPresent(derivedDefinition) ? derivedDefinition.value().from(sourceValues(derivedDefinition, false)) : null;
	}

	private @Nullable <T> T derivedOriginal(DerivedPropertyDefinition<T> derivedDefinition) {
		return sourcesPresent(derivedDefinition) ? derivedDefinition.value().from(sourceValues(derivedDefinition, true)) : null;
	}

	private boolean sourcesPresent(DerivedPropertyDefinition<?> derivedDefinition) {
		for (Attribute<?> source : derivedDefinition.sources()) {
			if (!contains(source)) {
				return false;
			}
		}

		return true;
	}

	private DerivedValue.SourceValues sourceValues(DerivedPropertyDefinition<?> derivedDefinition,
																								 boolean originalValue) {
		List<Attribute<?>> sources = derivedDefinition.sources();
		if (sources.isEmpty()) {
			return DerivedValue.sourceValues(derivedDefinition.attribute(), EMPTY_MAP);
		}
		else if (sources.size() == 1) {
			return DerivedValue.sourceValues(derivedDefinition.attribute(), createSingleAttributeSourceValueMap(sources.get(0), originalValue));
		}

		return DerivedValue.sourceValues(derivedDefinition.attribute(), createMultiAttributeSourceValueMap(sources, originalValue));
	}

	private Map<Attribute<?>, @Nullable Object> createSingleAttributeSourceValueMap(Attribute<?> source, boolean originalValue) {
		return singletonMap(source, originalValue ? original(source) : get(source));
	}

	private Map<Attribute<?>, @Nullable Object> createMultiAttributeSourceValueMap(List<Attribute<?>> sources, boolean originalValue) {
		Map<Attribute<?>, @Nullable Object> valueMap = new HashMap<>(sources.size());
		for (int i = 0; i < sources.size(); i++) {
			Attribute<?> source = sources.get(i);
			valueMap.put(source, originalValue ? original(source) : get(source));
		}

		return valueMap;
	}

	private <T> void setOriginalValue(Attribute<T> attribute, @Nullable T originalValue) {
		if (originalValues == null) {
			originalValues = new HashMap<>();
		}
		originalValues.put(attribute, originalValue);
	}

	private <T> void removeOriginalValue(Attribute<T> attribute) {
		if (originalValues != null) {
			originalValues.remove(attribute);
			if (originalValues.isEmpty()) {
				originalValues = null;
			}
		}
	}

	private <T> void updateOriginalValue(Attribute<T> attribute, @Nullable T value, @Nullable T previousValue) {
		boolean modified = isModified(attribute);
		if (modified && Objects.deepEquals(originalValues.get(attribute), value)) {
			removeOriginalValue(attribute);//we're back to the original value
		}
		else if (!modified) {//only the first original value is kept
			setOriginalValue(attribute, previousValue);
		}
	}

	private boolean valueEqual(Entity entity, Attribute<?> attribute) {
		if (contains(attribute) != entity.contains(attribute)) {
			return false;
		}

		return Objects.deepEquals(get(attribute), entity.get(attribute));
	}

	private boolean isModified(Attribute<?> attribute) {
		return originalValues != null && originalValues.containsKey(attribute);
	}

	@Serial
	private void writeObject(ObjectOutputStream stream) throws IOException {
		EntitySerializer.serialize(this, stream);
	}

	@Serial
	private void readObject(ObjectInputStream stream) throws IOException, ClassNotFoundException {
		EntitySerializer.deserialize(this, stream);
	}

	private Map<Attribute<?>, Object> validate(Map<Attribute<?>, Object> values) {
		if (values != null && !values.isEmpty()) {
			for (Map.Entry<Attribute<?>, Object> valueEntry : values.entrySet()) {
				Attribute<Object> attribute = (Attribute<Object>) valueEntry.getKey();
				if (!attribute.entityType().equals(definition.type())) {
					throw new IllegalArgumentException("Attribute " + attribute + " not found in entity: " + definition.type());
				}
				attribute.type().validate(valueEntry.getValue());
			}
		}

		return values;
	}

	private static Map<Attribute<?>, Object> createValueMap(Key key) {
		Collection<Column<?>> columns = key.columns();
		Map<Attribute<?>, @Nullable Object> values = new HashMap<>(columns.size());
		for (Column<?> column : columns) {
			values.put(column, key.get(column));
		}

		return values;
	}

	private static <T> T adjustDecimalFractionDigits(AttributeDefinition<T> attributeDefinition, T value) {
		if (attributeDefinition instanceof ValueAttributeDefinition) {
			ValueAttributeDefinition<T> valueAttrDef = (ValueAttributeDefinition<T>) attributeDefinition;
			if (value instanceof Double) {
				return (T) round((Double) value, valueAttrDef.fractionDigits(),
								valueAttrDef.roundingMode());
			}
			if (value instanceof BigDecimal) {
				//strip trailing zeros to match ColumnValues (common/db), which strips them on load; BigDecimal equality
				//is scale-sensitive, so both the set and load paths must normalize identically for valuesEqual() to work.
				//Note that the JSON/HTTP tier deserializes BigDecimals through neither path.
				return (T) ((BigDecimal) value).setScale(valueAttrDef.fractionDigits(),
												valueAttrDef.roundingMode())
								.stripTrailingZeros();
			}
		}

		return value;
	}

	private static Double round(Double value, int places, RoundingMode roundingMode) {
		//NaN and the infinities have no fraction digits to round, nor a BigDecimal to round them by
		if (!Double.isFinite(value)) {
			return value;
		}

		return new BigDecimal(Double.toString(value)).setScale(places, requireNonNull(roundingMode)).doubleValue();
	}

	private final class Unmodified implements Predicate<Map.Entry<Attribute<?>, Object>> {

		@Override
		public boolean test(Map.Entry<Attribute<?>, Object> entry) {
			return Objects.deepEquals(entry.getValue(), get(definition.attributes().definition(entry.getKey())));
		}
	}

	static final class DefaultCopy implements Copy {

		private final DefaultEntity entity;

		private DefaultCopy(DefaultEntity entity) {
			this.entity = entity;
		}

		@Override
		public Entity mutable() {
			DefaultEntity copy = new DefaultEntity(entity.definition(), EMPTY_MAP, EMPTY_MAP);
			copy.values.putAll(entity.values); // Bypass type validation, already validated
			if (entity.originalValues != null) {
				copy.originalValues = new HashMap<>(entity.originalValues);
			}

			return copy;
		}

		@Override
		public Builder builder() {
			return new DefaultEntityBuilder(entity.definition, entity.values, entity.originalValues);
		}
	}

	/**
	 * A column is given a value when a row is inserted, by a generator, or by the database for a column with a default
	 * which is not a key column. No one gives a value to an attribute which is not a column.
	 */
	static boolean valueGivenOnInsert(AttributeDefinition<?> definition) {
		if (!(definition instanceof ColumnDefinition)) {
			return false;
		}
		ColumnDefinition<?> column = (ColumnDefinition<?>) definition;

		return column.generated() || (!column.primaryKey() && column.withDefault());
	}

	private static final class DefaultEntityValidator implements EntityValidator, Serializable {

		@Serial
		private static final long serialVersionUID = 1;
	}
}
