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
package is.codion.framework.domain.entity.attribute;

import is.codion.common.utilities.format.LocaleDateTimePattern;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.AbstractAttributeDefinition.AbstractAttributeDefinitionBuilder;
import is.codion.framework.domain.entity.attribute.DerivedPropertyDefinition.DenormalizedBuilder;
import is.codion.framework.domain.entity.attribute.DerivedPropertyDefinition.DerivedBuilder;

import org.jspecify.annotations.Nullable;

import java.io.Serializable;
import java.math.RoundingMode;
import java.text.DecimalFormatSymbols;
import java.text.Format;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Optional;

import static is.codion.common.utilities.Configuration.*;

/**
 * Defines an Attribute configuration including validation, formatting, and behavior settings.
 * <p>
 * AttributeDefinition instances specify how attributes behave within entities, including:
 * <ul>
 *   <li>Display properties (caption, description, format patterns)
 *   <li>Validation rules (nullable, min/max values, length constraints)
 *   <li>Default values and value generation
 *   <li>UI behavior (items for combo boxes, comparators for sorting)
 *   <li>Data conversion and formatting
 * </ul>
 * <p>
 * AttributeDefinitions are created using the builder pattern through attribute definers:
 * {@snippet class = "is.codion.demos.world.javadoc.AttributeDefinitionSnippets" region = "usage":
 * interface Country { // @start region=usage
 *   EntityType TYPE = DOMAIN.entityType("world.country");
 *
 *   Column<String> CODE = TYPE.stringColumn("code");
 *   Column<String> NAME = TYPE.stringColumn("name");
 *   Column<String> CONTINENT = TYPE.stringColumn("continent");
 *   Column<Double> SURFACEAREA = TYPE.doubleColumn("surfacearea");
 *   Column<Integer> POPULATION = TYPE.integerColumn("population");
 *   Column<Double> LIFE_EXPECTANCY = TYPE.doubleColumn("lifeexpectancy");
 * }
 *
 * EntityDefinition country() {
 *   return Country.TYPE.as()
 *           .attributes(
 *                   Country.CODE.as()
 *                           .primaryKey()
 *                           .caption("Code")
 *                           .updatable(true)
 *                           .maximumLength(3),
 *
 *                   Country.NAME.as()
 *                           .column()
 *                           .caption("Name")
 *                           .description("The name of the country")
 *                           .nullable(false)
 *                           .maximumLength(52),
 *
 *                   Country.CONTINENT.as()
 *                           .column()
 *                           .caption("Continent")
 *                           .nullable(false)
 *                           .items(List.of(
 *                                   item("Africa"), item("Antarctica"), item("Asia"),
 *                                   item("Europe"), item("North America"), item("Oceania"),
 *                                   item("South America"))),
 *
 *                   Country.SURFACEAREA.as()
 *                           .column()
 *                           .caption("Surface area")
 *                           .nullable(false)
 *                           .numberGrouping(true)
 *                           .fractionDigits(2),
 *
 *                   Country.POPULATION.as()
 *                           .column()
 *                           .caption("Population")
 *                           .nullable(false)
 *                           .numberGrouping(true)
 *                           .defaultValue(0),
 *
 *                   Country.LIFE_EXPECTANCY.as()
 *                           .column()
 *                           .caption("Life expectancy")
 *                           .fractionDigits(1)
 *                           .range(0, 99))
 *           .build();
 * } // @end}
 * @param <T> the underlying type
 * @see Column#as()
 * @see ForeignKey#as()
 * @see Property#as()
 * @see Builder
 */
public sealed interface AttributeDefinition<T>
				permits AbstractAttributeDefinition, DerivedPropertyDefinition, ForeignKeyDefinition, ValueAttributeDefinition {

	/**
	 * Specifies the default maximum number of fraction digits for double attribute values<br>
	 * Note that values are rounded when set.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 10
	 * </ul>
	 * @see #ROUNDING_MODE
	 */
	PropertyValue<Integer> FRACTION_DIGITS = integerValue("codion.domain.fractionDigits", 10);

	/**
	 * Specifies the default rounding mode used for decimal attribute values
	 * <ul>
	 * <li>Value type: {@link RoundingMode}
	 * <li>Default value: {@link RoundingMode#HALF_EVEN}
	 * </ul>
	 * @see #FRACTION_DIGITS
	 * @see ValueAttributeDefinition.Builder#roundingMode(RoundingMode)
	 */
	PropertyValue<RoundingMode> ROUNDING_MODE = enumValue("codion.domain.roundingMode", RoundingMode.class, RoundingMode.HALF_EVEN);

	/**
	 * Specifies whether number grouping is used by default
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 */
	PropertyValue<Boolean> NUMBER_GROUPING = booleanValue("codion.domain.numberGrouping", false);

	/**
	 * Specifies the default number grouping separator
	 * <p>Note that the default is resolved when this interface is loaded, so an application setting
	 * {@link java.util.Locale#setDefault(java.util.Locale)} must do so before anything touches the domain.
	 * <ul>
	 * <li>Value type: Character
	 * <li>Default value: The grouping separator for the default locale
	 * </ul>
	 */
	PropertyValue<Character> GROUPING_SEPARATOR = characterValue("codion.domain.groupingSeparator",
					DecimalFormatSymbols.getInstance().getGroupingSeparator());

	/**
	 * Specifies the default number decimal separator.
	 * <p>Note that the default is resolved when this interface is loaded, so an application setting
	 * {@link java.util.Locale#setDefault(java.util.Locale)} must do so before anything touches the domain.
	 * <ul>
	 * <li>Value type: Character
	 * <li>Default value: The decimal separator for the default locale
	 * </ul>
	 */
	PropertyValue<Character> DECIMAL_SEPARATOR = characterValue("codion.domain.decimalSeparator",
					DecimalFormatSymbols.getInstance().getDecimalSeparator());

	/**
	 * Specifies whether String values should use a lexical comparator by default
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	PropertyValue<Boolean> LEXICAL_STRING_COMPARATOR = booleanValue("codion.domain.lexicalStringComparator", true);

	/**
	 * The {@link Attribute} this definition is based on, should be unique within an Entity.
	 * By default, the {@link Attribute#name()} serves as column name for database columns.
	 * @return the attribute this definition is based on
	 */
	Attribute<T> attribute();

	/**
	 * @return the type of the entity this attribute is associated with
	 */
	EntityType entityType();

	/**
	 * Returns the caption, resolved in the following order of precedence:
	 * <ol>
	 *   <li>the caption specified via {@link Builder#caption(String)}, if any
	 *   <li>the caption from the entity resource bundle, if a matching key is available
	 *   <li>the attribute name ({@link Attribute#name()})
	 * </ol>
	 * @return the caption
	 * @see Attribute#name()
	 * @see Builder#caption(String)
	 * @see Builder#captionResource(String)
	 */
	String caption();

	/**
	 * Returns the description, resolved in the following order of precedence:
	 * <ol>
	 *   <li>the description specified via {@link Builder#description(String)}, if any
	 *   <li>the description from the entity resource bundle, if a matching key is available
	 * </ol>
	 * @return a String describing this attribute or an empty Optional if none is available
	 * @see Builder#description(String)
	 * @see Builder#descriptionResource(String)
	 */
	Optional<String> description();

	/**
	 * Returns a string representation of the given value formatted with this attributes format.
	 * If no format is available {@link Object#toString()} is used. By default, null values result in an empty string.
	 * A temporal value is formatted with {@link #dateTimeFormatter()}.
	 * @param value the value to format.
	 * @return the value formatted as a string
	 */
	String formatted(@Nullable T value);

	/**
	 * @return true if this attribute should be hidden in table views
	 */
	boolean hidden();

	/**
	 * Returns the mnemonic associated with this attribute, resolved in the following order of precedence:
	 * <ol>
	 *   <li>the mnemonic specified via {@link Builder#mnemonic(char)}, if any
	 *   <li>the mnemonic from the entity resource bundle, if a matching key is available
	 * </ol>
	 * @return the mnemonic to use when creating a label for this attribute, 0 meaning no mnemonic
	 * @see Builder#mnemonic(char)
	 * @see Builder#mnemonicResource(String)
	 */
	char mnemonic();

	/**
	 * @return the Comparator to use when comparing values associated with this attribute
	 */
	Comparator<T> comparator();

	/**
	 * The value of a derived attribute can not be set, as its value is derived from other values
	 * @return true if the value of this attribute is derived from one or more values
	 */
	boolean derived();

	/**
	 * @return the maximum number of fraction digits to use for this attribute value,
	 * -1 if this attribute is not based on Types.DOUBLE or Types.DECIMAL
	 * @see #roundingMode()
	 */
	int fractionDigits();

	/**
	 * @return the rounding mode to use when working with decimal values
	 * @see AttributeDefinition#ROUNDING_MODE
	 * @see #fractionDigits()
	 */
	RoundingMode roundingMode();

	/**
	 * Returns the Format used when presenting values for this attribute, an empty Optional if none has been specified.
	 * @return the Format object used to format the value of attributes when being presented
	 */
	Optional<Format> format();

	/**
	 * Returns the date time format pattern used when presenting and inputting values for this attribute.
	 * @return the date/time format pattern
	 */
	Optional<String> dateTimePattern();

	/**
	 * Returns the date time formatter used when presenting and inputting values for this attribute.
	 * An {@link java.time.OffsetDateTime} is shown in the zone of the JVM using this definition, unless the pattern
	 * shows an offset, the value then shown in its own offset, see
	 * {@link LocaleDateTimePattern#dateTimeFormatter(String, java.time.ZoneId)}. An {@link java.time.Instant} is
	 * always shown in that zone, having no offset of its own.
	 * @return the DateTimeFormatter for this attribute or an empty Optional if this is not a date/time based attribute
	 */
	Optional<DateTimeFormatter> dateTimeFormatter();

	/**
	 * Supplies a default value.
	 * @param <T> the value type
	 */
	@FunctionalInterface
	interface DefaultValue<T> extends Serializable {

		/**
		 * @return the value
		 */
		@Nullable T get();
	}

	/**
	 * Builds an attribute definition instance
	 * @param <T> the value type
	 * @param <B> the builder type
	 */
	sealed interface Builder<T, B extends Builder<T, B>>
					permits AbstractAttributeDefinitionBuilder, DenormalizedBuilder,
					DerivedBuilder, ForeignKeyDefinition.Builder, ValueAttributeDefinition.Builder {

		/**
		 * @return the underlying attribute
		 */
		Attribute<T> attribute();

		/**
		 * Specifies the caption to use for this attribute. A caption specified via this method takes
		 * precedence over any caption available from the entity resource bundle, and is mutually
		 * exclusive with {@link #captionResource(String)}.
		 * <p>Note that this method has a side effect, when setting the caption to a null value
		 * this attribute is automatically hidden via {@link #hidden(boolean)}, when
		 * a non-null value is used it is automatically made visible (as in, not hidden).
		 * @param caption the caption
		 * @return this builder instance
		 * @throws IllegalStateException in case a non-null caption is specified after a caption resource has been specified via {@link #captionResource(String)}
		 * @see #hidden(boolean)
		 * @see #captionResource(String)
		 */
		B caption(@Nullable String caption);

		/**
		 * Specifies the key to use when retrieving the caption for this attribute from the entity resource bundle,
		 * in case it differs from the attribute name ({@link Attribute#name()}), which is the default value.
		 * Note that this configures the attribute to not be hidden, and is mutually exclusive with {@link #caption(String)}.
		 * @param captionResourceKey the caption resource bundle key
		 * @return this builder instance
		 * @throws IllegalStateException in case the caption has already been set
		 * @throws IllegalStateException in case no resource bundle is specified for the entity
		 * @throws IllegalArgumentException in case the caption resource is not found in the entity resource bundle
		 * @see EntityType#resourceBundleName()
		 * @see #caption(String)
		 */
		B captionResource(String captionResourceKey);

		/**
		 * Specifies the key to use when retrieving the caption for this attribute from the given resource bundle.
		 * Note that this configures the attribute to not be hidden, and is mutually exclusive with {@link #caption(String)}.
		 * @param resourceBundleName the resource bundle name
		 * @param captionResourceKey the caption resource bundle key
		 * @return this builder instance
		 * @throws IllegalStateException in case the caption has already been set
		 * @throws IllegalArgumentException in case the caption resource is not found in the given resource bundle
		 * @see #caption(String)
		 */
		B captionResource(String resourceBundleName, String captionResourceKey);

		/**
		 * Specifies the key to use when retrieving the mnemonic for this attribute from the entity resource bundle,
		 * in case it differs from {@link Attribute#name()} + {@code .mnemonic}, which is the default value,
		 * {@code name.mnemonic=N} for an attribute named {@code name}.
		 * @param mnemonicResourceKey the mnemonic resource bundle key
		 * @return this builder instance
		 * @throws IllegalStateException in case the mnemonic has already been set
		 * @throws IllegalStateException in case no resource bundle is specified for the entity
		 * @throws IllegalArgumentException in case the mnemonic resource is not found in the entity resource bundle
		 * @see EntityType#resourceBundleName()
		 */
		B mnemonicResource(String mnemonicResourceKey);

		/**
		 * Specifies the key to use when retrieving the mnemonic for this attribute from the given resource bundle.
		 * @param resourceBundleName the resource bundle name
		 * @param mnemonicResourceKey the mnemonic resource bundle key
		 * @return this builder instance
		 * @throws IllegalStateException in case the mnemonic has already been set
		 * @throws IllegalArgumentException in case the mnemonic resource is not found in the given resource bundle
		 */
		B mnemonicResource(String resourceBundleName, String mnemonicResourceKey);

		/**
		 * Sets the maximum fraction digits to show for this attribute, only applicable to attributes based on decimal types.
		 * This setting is overridden during subsequent calls to {@link #format(Format)}.
		 * Note that values associated with this attribute are automatically rounded to {@link #fractionDigits()} digits.
		 * @param fractionDigits the maximum fraction digits
		 * @return this builder instance
		 * @throws IllegalStateException in case this is not a decimal attribute
		 * @see #roundingMode(RoundingMode)
		 */
		B fractionDigits(int fractionDigits);

		/**
		 * Sets the rounding mode to use when working with decimals
		 * @param roundingMode the rounding mode
		 * @return this builder instance
		 * @throws IllegalStateException in case this is not a decimal attribute
		 * @see #fractionDigits(int)
		 */
		B roundingMode(RoundingMode roundingMode);

		/**
		 * Specifies whether to use number grouping when presenting the value associated with this attribute.
		 * i.e. 1234567 shown as 1.234.567 or 1,234,567 depending on locale.
		 * By default, grouping is not used.
		 * Only applicable to numerical attributes.
		 * This setting is overridden during subsequent calls to {@link #format(Format)}
		 * @param numberGrouping if true then number grouping is used
		 * @return this builder instance
		 * @throws IllegalStateException in case this is not a numerical attribute
		 */
		B numberGrouping(boolean numberGrouping);

		/**
		 * Sets the Format to use when presenting attribute values
		 * @param format the format to use
		 * @return this builder instance
		 * @throws NullPointerException in case format is null
		 * @throws IllegalArgumentException in case this is a numerical attribute and the given format is not a NumberFormat.
		 * @throws IllegalStateException if the underlying attribute is temporal, in which case
		 * {@link #dateTimePattern(String)} or {@link #dateTimePattern(LocaleDateTimePattern)} should be used.
		 */
		B format(Format format);

		/**
		 * Sets the date/time format pattern used when presenting and inputting values
		 * @param dateTimePattern the format pattern
		 * @return this builder instance
		 * @throws IllegalArgumentException in case the pattern is invalid
		 * @throws IllegalStateException in case this is not a temporal attribute
		 * @throws IllegalStateException in case {@link #dateTimePattern(LocaleDateTimePattern)} has been set
		 */
		B dateTimePattern(String dateTimePattern);

		/**
		 * Sets the locale aware date/time format pattern used when presenting and inputting values
		 * @param dateTimePattern the format pattern
		 * @return this builder instance
		 * @throws IllegalStateException in case this is not a temporal attribute
		 * @throws IllegalStateException in case {@link #dateTimePattern(String)} has been set
		 */
		B dateTimePattern(LocaleDateTimePattern dateTimePattern);

		/**
		 * Specifies whether this attribute should be hidden in table views
		 * @param hidden true if this attribute should be hidden
		 * @return this builder instance
		 */
		B hidden(boolean hidden);

		/**
		 * Sets the mnemonic to use when creating a label for this attribute. A mnemonic specified via this method
		 * takes precedence over any mnemonic available from the entity resource bundle, and is mutually
		 * exclusive with {@link #mnemonicResource(String)}.
		 * @param mnemonic the mnemonic character, 0 for none
		 * @return this builder instance
		 * @throws IllegalStateException in case a mnemonic is specified after a mnemonic resource has been specified via {@link #mnemonicResource(String)}
		 * @see #mnemonicResource(String)
		 */
		B mnemonic(char mnemonic);

		/**
		 * Sets the description for this attribute, used for tooltips, e.g. A description specified via this method
		 * takes precedence over any description available from the entity resource bundle, and is mutually
		 * exclusive with {@link #descriptionResource(String)}.
		 * @param description a String describing this attribute, null for none
		 * @return this builder instance
		 * @throws IllegalStateException in case a non-null description is specified after a description resource has been specified via {@link #descriptionResource(String)}
		 * @see #descriptionResource(String)
		 */
		B description(@Nullable String description);

		/**
		 * Specifies the key to use when retrieving the description for this attribute from the entity resource bundle,
		 * in case it differs from {@link Attribute#name()} + {@code .description}, which is the default value,
		 * {@code name.description=The customer name} for an attribute named {@code name}.
		 * @param descriptionResourceKey the description resource bundle key
		 * @return this builder instance
		 * @throws IllegalStateException in case the description has already been set
		 * @throws IllegalStateException in case no resource bundle is specified for the entity
		 * @throws IllegalArgumentException in case the description resource is not found in the entity resource bundle
		 * @see EntityType#resourceBundleName()
		 */
		B descriptionResource(String descriptionResourceKey);

		/**
		 * Specifies the key to use when retrieving the description for this attribute from the given resource bundle,
		 * in case it differs from {@link Attribute#name()} + {@code .description}, which is the default value,
		 * {@code name.description=The customer name} for an attribute named {@code name}.
		 * @param resourceBundleName the resource bundle name
		 * @param descriptionResourceKey the description resource bundle key
		 * @return this builder instance
		 * @throws IllegalStateException in case the description has already been set
		 * @throws IllegalArgumentException in case the description resource is not found in the given resource bundle
		 */
		B descriptionResource(String resourceBundleName, String descriptionResourceKey);

		/**
		 * <p>Must be serializable where clients fetch the entity definitions from a server,
		 * see {@link is.codion.framework.domain.entity.EntityDefinition.Builder}.
		 * @param comparator the Comparator to use when comparing values for this attribute
		 * @return this builder instance
		 * @throws UnsupportedOperationException in case of a foreign key, its values being compared
		 * using the comparator of the referenced entity
		 */
		B comparator(Comparator<? super T> comparator);

		/**
		 * Builds a new attribute definition instance
		 * @return a new attribute definition instance based on this builder
		 */
		AttributeDefinition<T> build();
	}
}
