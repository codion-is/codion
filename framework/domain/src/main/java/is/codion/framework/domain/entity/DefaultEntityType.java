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

import is.codion.common.utilities.TypeReference;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.Property;
import is.codion.framework.domain.entity.condition.ConditionType;

import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static is.codion.common.utilities.Text.nullOrEmpty;
import static is.codion.framework.domain.entity.attribute.ForeignKey.reference;
import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static java.util.Objects.requireNonNull;
import static java.util.ResourceBundle.getBundle;

final class DefaultEntityType implements EntityType, Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private final DomainType domainType;
	private final String name;
	private final @Nullable String resourceBundleName;
	private final int hashCode;

	DefaultEntityType(DomainType domainType, String name, @Nullable String resourceBundleName) {
		this.domainType = requireNonNull(domainType);
		if (nullOrEmpty(name)) {
			throw new IllegalArgumentException("name must be a non-empty string");
		}
		this.name = name;
		if (resourceBundleName != null) {
			getBundle(resourceBundleName);
		}
		this.resourceBundleName = resourceBundleName;
		this.hashCode = Objects.hash(name, domainType);
	}

	@Override
	public DomainType domainType() {
		return domainType;
	}

	@Override
	public String name() {
		return name;
	}

	@Override
	public Optional<String> resourceBundleName() {
		return Optional.ofNullable(resourceBundleName);
	}

	@Override
	public EntityDefinition.Builder.AttributesStep as() {
		return new DefaultEntityDefinition.DefaultAttributesStep(this);
	}

	@Override
	public <T> Property<T> property(String name, Class<T> type) {
		return Property.property(this, name, type);
	}

	@Override
	public <T> Property<T> property(String name, TypeReference<T> typeReference) {
		return Property.property(this, name, requireNonNull(typeReference).rawType());
	}

	@Override
	public Property<Long> longProperty(String name) {
		return property(name, Long.class);
	}

	@Override
	public Property<Integer> integerProperty(String name) {
		return property(name, Integer.class);
	}

	@Override
	public Property<BigInteger> bigIntegerProperty(String name) {
		return property(name, BigInteger.class);
	}

	@Override
	public Property<Short> shortProperty(String name) {
		return property(name, Short.class);
	}

	@Override
	public Property<Double> doubleProperty(String name) {
		return property(name, Double.class);
	}

	@Override
	public Property<BigDecimal> bigDecimalProperty(String name) {
		return property(name, BigDecimal.class);
	}

	@Override
	public Property<LocalDate> localDateProperty(String name) {
		return property(name, LocalDate.class);
	}

	@Override
	public Property<LocalTime> localTimeProperty(String name) {
		return property(name, LocalTime.class);
	}

	@Override
	public Property<LocalDateTime> localDateTimeProperty(String name) {
		return property(name, LocalDateTime.class);
	}

	@Override
	public Property<OffsetDateTime> offsetDateTimeProperty(String name) {
		return property(name, OffsetDateTime.class);
	}

	@Override
	public Property<Instant> instantProperty(String name) {
		return property(name, Instant.class);
	}

	@Override
	public Property<String> stringProperty(String name) {
		return property(name, String.class);
	}

	@Override
	public Property<Character> characterProperty(String name) {
		return property(name, Character.class);
	}

	@Override
	public Property<Boolean> booleanProperty(String name) {
		return property(name, Boolean.class);
	}

	@Override
	public Property<Entity> entityProperty(String name) {
		return property(name, Entity.class);
	}

	@Override
	public Property<byte[]> byteArrayProperty(String name) {
		return property(name, byte[].class);
	}

	@Override
	public <T> Column<T> column(String name, Class<T> type) {
		return Column.column(this, name, type);
	}

	@Override
	public <T> Column<T> column(String name, TypeReference<T> typeReference) {
		return Column.column(this, name, requireNonNull(typeReference).rawType());
	}

	@Override
	public Column<Long> longColumn(String name) {
		return column(name, Long.class);
	}

	@Override
	public Column<Integer> integerColumn(String name) {
		return column(name, Integer.class);
	}

	@Override
	public Column<BigInteger> bigIntegerColumn(String name) {
		return column(name, BigInteger.class);
	}

	@Override
	public Column<Short> shortColumn(String name) {
		return column(name, Short.class);
	}

	@Override
	public Column<Double> doubleColumn(String name) {
		return column(name, Double.class);
	}

	@Override
	public Column<BigDecimal> bigDecimalColumn(String name) {
		return column(name, BigDecimal.class);
	}

	@Override
	public Column<LocalDate> localDateColumn(String name) {
		return column(name, LocalDate.class);
	}

	@Override
	public Column<LocalTime> localTimeColumn(String name) {
		return column(name, LocalTime.class);
	}

	@Override
	public Column<LocalDateTime> localDateTimeColumn(String name) {
		return column(name, LocalDateTime.class);
	}

	@Override
	public Column<OffsetDateTime> offsetDateTimeColumn(String name) {
		return column(name, OffsetDateTime.class);
	}

	@Override
	public Column<Instant> instantColumn(String name) {
		return column(name, Instant.class);
	}

	@Override
	public Column<String> stringColumn(String name) {
		return column(name, String.class);
	}

	@Override
	public Column<Character> characterColumn(String name) {
		return column(name, Character.class);
	}

	@Override
	public Column<Boolean> booleanColumn(String name) {
		return column(name, Boolean.class);
	}

	@Override
	public Column<byte[]> byteArrayColumn(String name) {
		return column(name, byte[].class);
	}

	@Override
	public <A> ForeignKey foreignKey(String name, Column<A> column, Column<A> referencedColumn) {
		return foreignKey(name, singletonList(reference(column, referencedColumn)));
	}

	@Override
	public <A, B> ForeignKey foreignKey(String name,
																			Column<A> firstColumn, Column<A> firstReferencedColumn,
																			Column<B> secondColumn, Column<B> secondReferencedColumn) {
		return foreignKey(name, asList(
						reference(firstColumn, firstReferencedColumn),
						reference(secondColumn, secondReferencedColumn)));
	}

	@Override
	public <A, B, C> ForeignKey foreignKey(String name,
																				 Column<A> firstColumn, Column<A> firstReferencedColumn,
																				 Column<B> secondColumn, Column<B> secondReferencedColumn,
																				 Column<C> thirdColumn, Column<C> thirdReferencedColumn) {
		return foreignKey(name, asList(
						reference(firstColumn, firstReferencedColumn),
						reference(secondColumn, secondReferencedColumn),
						reference(thirdColumn, thirdReferencedColumn)));
	}

	@Override
	public ForeignKey foreignKey(String name, List<ForeignKey.Reference<?>> references) {
		return ForeignKey.foreignKey(this, name, references);
	}

	@Override
	public ConditionType conditionType(String name) {
		return ConditionType.conditionType(this, name);
	}

	@Override
	public String toString() {
		return name;
	}

	@Override
	public int hashCode() {
		return hashCode;
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (object == null || getClass() != object.getClass()) {
			return false;
		}
		DefaultEntityType that = (DefaultEntityType) object;

		return hashCode == that.hashCode && name.equals(that.name) && domainType.equals(that.domainType);
	}
}
