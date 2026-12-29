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
 * Copyright (c) 2011 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity.attribute;

import is.codion.common.utilities.Serializer;
import is.codion.common.utilities.Text;
import is.codion.common.utilities.format.LocaleDateTimePattern;
import is.codion.common.utilities.item.Item;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.exception.AttributeValidationException;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.sql.Types;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import static is.codion.framework.domain.entity.EntityValidator.Operation.INSERT;
import static java.util.Collections.emptyMap;
import static org.junit.jupiter.api.Assertions.*;

public final class AttributeDefinitionTest {

	private static final DomainType DOMAIN_TYPE = DomainType.domainType("domainType");
	private static final EntityType ENTITY_TYPE = DOMAIN_TYPE.entityType("entityType", AttributeDefinitionTest.class.getName());
	private static final EntityType ENTITY_TYPE2 = DOMAIN_TYPE.entityType("entityType2");

	@Test
	void functionVariance() {
		// A validator of a supertype validates the values of a subtype
		AttributeValidator<Number> notNegative = value -> {
			if (value.doubleValue() < 0) {
				throw new IllegalArgumentException("Negative");
			}
		};
		ENTITY_TYPE.integerColumn("count").as()
						.column()
						.validator(notNegative)
						.build();
		ENTITY_TYPE.doubleColumn("amount").as()
						.column()
						.validator(notNegative)
						.build();
		// A default value and a derived value of a subtype supply a value of the supertype
		AttributeDefinition.DefaultValue<Integer> one = () -> 1;
		ValueAttributeDefinition<Number> number = ENTITY_TYPE.column("number", Number.class).as()
						.column()
						.defaultValue(one)
						.build();
		assertEquals(1, number.defaultValue());
		DerivedValue<Integer> two = values -> 2;
		Property<Number> derived = ENTITY_TYPE.property("derived", Number.class);
		DerivedPropertyDefinition<Number> definition = (DerivedPropertyDefinition<Number>) derived.as()
						.derived()
						.from()
						.with(two)
						.build();
		assertEquals(2, definition.value().from(DerivedValue.sourceValues(derived, emptyMap())));
	}

	@Test
	void foreignKeyNonUniqueReferencedAttribute() {
		Column<Integer> attribute = ENTITY_TYPE.integerColumn("attr");
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.foreignKey("attribute", attribute, attribute));
	}

	@Test
	void foreignKeyDifferentReferenceEntities() {
		Column<Integer> integerAttribute = ENTITY_TYPE2.integerColumn("test");
		Column<Integer> attribute1 = ENTITY_TYPE.integerColumn("attribute1");
		Column<Integer> attribute2 = ENTITY_TYPE.integerColumn("attribute2");
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.foreignKey("attribute", attribute1, attribute1, attribute2, integerAttribute));
	}

	@Test
	void foreignKeyDifferentReferenceEntities2() {
		Column<Integer> integerAttribute = ENTITY_TYPE2.integerColumn("test");
		Column<Integer> attribute1 = ENTITY_TYPE.integerColumn("attribute1");
		Column<Integer> attribute2 = ENTITY_TYPE.integerColumn("attribute2");
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.foreignKey("attribute", attribute1, attribute1, integerAttribute, attribute2));
	}

	@Test
	void foreignKeyAttributeFromOtherEntity() {
		Column<Integer> attribute1 = ENTITY_TYPE2.integerColumn("attribute1");
		Column<Integer> attribute2 = ENTITY_TYPE.integerColumn("attribute2");
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.foreignKey("attribute", attribute1, attribute2));
	}

	@Test
	void foreignKeyDuplicateAttribute() {
		Column<Integer> attribute1 = ENTITY_TYPE.integerColumn("attribute1");
		Column<Integer> attribute2 = ENTITY_TYPE.integerColumn("attribute2");
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.foreignKey("attribute", attribute1, attribute2, attribute1, attribute2));
	}

	@Test
	void foreignKeyWithoutReferencedAttribute() {
		Column<Integer> attribute = ENTITY_TYPE.integerColumn("attribute");
		assertThrows(NullPointerException.class, () -> ENTITY_TYPE.foreignKey("attribute", attribute, null));
	}

	@Test
	void foreignKeyWithoutReference() {
		Column<Integer> attribute = ENTITY_TYPE.integerColumn("attribute");
		assertThrows(NullPointerException.class, () -> ENTITY_TYPE.foreignKey("attribute", null, attribute));
	}

	@Test
	void intColumnWithDateFormat() {
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.integerColumn("attribute").as().column()
						.format(new SimpleDateFormat(LocaleDateTimePattern.builder().yearTwoDigits().build().datePattern())));
	}

	@Test
	void doubleColumnWithDateFormat() {
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.doubleColumn("attribute").as().column()
						.format(new SimpleDateFormat(LocaleDateTimePattern.builder().yearTwoDigits().build().datePattern())));
	}

	@Test
	void nonTemporalColumnWithFormatPatter() {
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.integerColumn("attribute").as().column().dateTimePattern("dd-MM-yy"));
	}

	@Test
	void nonDecimalWithRoundingMode() {
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.integerColumn("attribute")
						.as()
						.column()
						.roundingMode(RoundingMode.CEILING));
	}

	@Test
	void dateColumnWithNumberFormat() {
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.localDateColumn("attribute")
						.as()
						.column()
						.format(NumberFormat.getIntegerInstance()));
	}

	@Test
	void timestampColumnWithNumberFormat() {
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.localDateTimeColumn("attribute")
						.as()
						.column()
						.format(NumberFormat.getIntegerInstance()));
	}

	@Test
	void setFractionDigitsNotNumerical() {
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.localDateColumn("attribute").as().column().fractionDigits(5));
	}

	@Test
	void fractionDigitsNotNumerical() {
		assertEquals(-1, ENTITY_TYPE.localDateColumn("attribute").as().column().build().fractionDigits());
	}

	@Test
	void setNumberGroupingNotNumerical() {
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.localDateColumn("attribute").as().column().numberGrouping(false));
	}

	@Test
	void setRangeNonNumerical() {
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.localDateColumn("attribute").as().column().range(5, 6));
	}

	@Test
	void setMaximumLengthNonString() {
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.stringColumn("attribute").as().column().fractionDigits(5));
	}

	@Test
	void minimumMaximum() {
		ColumnDefinition.Builder<Double, ?> builder = ENTITY_TYPE.doubleColumn("attribute").as().column();
		assertThrows(IllegalArgumentException.class, () -> builder.range(5, 4));
		// minimum and maximum are independent, neither one resets the other
		ColumnDefinition<Double> definition = (ColumnDefinition<Double>) ENTITY_TYPE.doubleColumn("attribute").as().column()
						.minimum(1)
						.maximum(10)
						.build();
		assertEquals(1, definition.minimum().orElseThrow());
		assertEquals(10, definition.maximum().orElseThrow());
		definition = (ColumnDefinition<Double>) ENTITY_TYPE.doubleColumn("attribute").as().column()
						.maximum(10)
						.minimum(1)
						.build();
		assertEquals(1, definition.minimum().orElseThrow());
		assertEquals(10, definition.maximum().orElseThrow());
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.doubleColumn("attribute").as().column().minimum(5).maximum(4));
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.doubleColumn("attribute").as().column().maximum(4).minimum(5));
	}

	@Test
	void description() {
		final String description = "Here is a description";
		AttributeDefinition<Integer> attributeDefinition = ENTITY_TYPE.integerColumn("attribute")
						.as()
						.column()
						.description(description)
						.build();
		assertEquals(description, attributeDefinition.description().orElse(""));
	}

	@Test
	void mnemonic() {
		final char mnemonic = 'M';
		AttributeDefinition<Integer> attributeDefinition = ENTITY_TYPE.integerColumn("attribute").as().column().mnemonic(mnemonic).build();
		assertEquals(mnemonic, attributeDefinition.mnemonic());
		attributeDefinition = ENTITY_TYPE.integerColumn("attribute").as().column().build();
		assertEquals(0, attributeDefinition.mnemonic());
	}

	@Test
	void stringColumnNegativeMaxLength() {
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.stringColumn("attribute").as().column().maximumLength(-4));
	}

	@Test
	void i18n() throws IOException, ClassNotFoundException {
		AttributeDefinition<Integer> attributeDefinition =
						ENTITY_TYPE.integerColumn("test").as().column().build();

		Locale.setDefault(new Locale("en", "EN"));
		assertEquals("Test", attributeDefinition.caption());
		assertEquals('T', attributeDefinition.mnemonic());
		assertEquals("Description", attributeDefinition.description().orElse(null));

		attributeDefinition = Serializer.deserialize(Serializer.serialize(attributeDefinition));

		Locale.setDefault(new Locale("is", "IS"));
		assertEquals("Prufa", attributeDefinition.caption());
		assertEquals('P', attributeDefinition.mnemonic());
		assertEquals("Lysing", attributeDefinition.description().orElse(null));

		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE2.integerColumn("i18n").as().column()
						.captionResource("key"));
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE2.integerColumn("i18n").as().column()
						.mnemonicResource("key.mnemonic"));

		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.integerColumn("i18n").as().column()
						.captionResource("invalid_key"));
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.integerColumn("i18n").as().column()
						.mnemonicResource("invalid_key.mnemonic"));
	}

	@Test
	void dateTimePatternSerialized() throws IOException, ClassNotFoundException {
		LocalDate date = LocalDate.of(2026, 11, 30);
		Locale locale = Locale.getDefault();
		try {
			Locale.setDefault(new Locale("en", "US"));
			LocaleDateTimePattern localePattern = LocaleDateTimePattern.builder()
							.delimiterDot()
							.yearFourDigits()
							.build();
			AttributeDefinition<LocalDate> given = ENTITY_TYPE.localDateColumn("given").as().column()
							.dateTimePattern("yyyy/MM")
							.build();
			AttributeDefinition<LocalDate> byLocale = ENTITY_TYPE.localDateColumn("by_locale").as().column()
							.dateTimePattern(localePattern)
							.build();
			assertEquals("yyyy/MM", given.dateTimePattern().orElse(null));
			assertEquals("2026/11", given.formatted(date));
			assertEquals("MM.dd.yyyy", byLocale.dateTimePattern().orElse(null));
			assertEquals("11.30.2026", byLocale.formatted(date));

			byte[] serializedGiven = Serializer.serialize(given);
			byte[] serializedByLocale = Serializer.serialize(byLocale);
			// As received by a client of another locale
			Locale.setDefault(new Locale("is", "IS"));
			given = Serializer.deserialize(serializedGiven);
			byLocale = Serializer.deserialize(serializedByLocale);
			// A pattern given is the pattern received
			assertEquals("yyyy/MM", given.dateTimePattern().orElse(null));
			assertEquals("2026/11", given.formatted(date));
			// One by locale is resolved by the locale of the one receiving it
			assertEquals("dd.MM.yyyy", byLocale.dateTimePattern().orElse(null));
			assertEquals("30.11.2026", byLocale.formatted(date));
		}
		finally {
			Locale.setDefault(locale);
		}
	}

	@Test
	void offsetDateTimeShownInTheDisplayZone() throws IOException, ClassNotFoundException {
		OffsetDateTime tokyo = OffsetDateTime.parse("2026-01-15T12:00+09:00");
		AttributeDefinition<OffsetDateTime> definition = ENTITY_TYPE.offsetDateTimeColumn("taken").as().column()
						.dateTimePattern("dd-MM-yyyy HH:mm")
						.build();
		TimeZone timeZone = TimeZone.getDefault();
		try {
			// the zone of the JVM showing it
			TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
			assertEquals("14-01-2026 22:00", definition.formatted(tokyo));
			assertEquals("14-01-2026 22:00", definition.dateTimeFormatter().orElseThrow().format(tokyo));
			byte[] serialized = Serializer.serialize(definition);
			// as received by a client in another zone
			TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
			definition = Serializer.deserialize(serialized);
			assertEquals("15-01-2026 08:30", definition.formatted(tokyo));
		}
		finally {
			TimeZone.setDefault(timeZone);
		}
		// an offset in the pattern, shown in its own offset
		AttributeDefinition<OffsetDateTime> recorded = ENTITY_TYPE.offsetDateTimeColumn("recorded").as().column()
						.dateTimePattern("dd-MM-yyyy HH:mm XXX")
						.build();
		assertEquals("15-01-2026 12:00 +09:00", recorded.formatted(tokyo));
	}

	@Test
	void instant() throws SQLException {
		Instant instant = Instant.parse("2026-01-15T03:00:00Z");
		Column<Instant> column = ENTITY_TYPE.instantColumn("instant");
		assertTrue(column.type().isInstant());
		assertTrue(column.type().isTemporal());
		assertFalse(column.type().isOffsetDateTime());
		ColumnDefinition<Instant> definition = (ColumnDefinition<Instant>) column.as().column()
						.dateTimePattern("dd-MM-yyyy HH:mm")
						.build();
		// read and written as an offset date and time in UTC
		Column.Converter<Instant, OffsetDateTime> converter = definition.converter();
		assertEquals(OffsetDateTime.parse("2026-01-15T03:00Z"), converter.toColumn(instant, null));
		assertEquals(instant, converter.fromColumn(OffsetDateTime.parse("2026-01-15T12:00+09:00")));
		assertEquals(Types.TIMESTAMP_WITH_TIMEZONE, definition.sqlType());
		TimeZone timeZone = TimeZone.getDefault();
		try {
			// shown in the zone of the JVM showing it, an offset in the pattern being that zone's
			TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
			assertEquals("14-01-2026 22:00", definition.formatted(instant));
			assertEquals("14-01-2026 22:00 -05:00", ENTITY_TYPE.instantColumn("instant_offset").as().column()
							.dateTimePattern("dd-MM-yyyy HH:mm XXX")
							.build()
							.formatted(instant));
			assertEquals(LocaleDateTimePattern.DATE_TIME_PATTERN.getOrThrow(), ENTITY_TYPE.instantColumn("instant_default").as().column()
							.build()
							.dateTimePattern().orElseThrow());
		}
		finally {
			TimeZone.setDefault(timeZone);
		}
	}

	@Test
	void dateTimePatternReplaced() {
		LocaleDateTimePattern dots = LocaleDateTimePattern.builder()
						.delimiterDot()
						.build();
		LocaleDateTimePattern dashes = LocaleDateTimePattern.builder()
						.delimiterDash()
						.build();
		// Calling it again replaces
		AttributeDefinition<LocalDate> definition = ENTITY_TYPE.localDateColumn("date").as().column()
						.dateTimePattern(dots)
						.dateTimePattern(dashes)
						.build();
		assertEquals(dashes.dateTimePattern(), definition.dateTimePattern().orElse(null));
		definition = ENTITY_TYPE.localDateColumn("date").as().column()
						.dateTimePattern("yyyy/MM")
						.dateTimePattern("yyyy")
						.build();
		assertEquals("yyyy", definition.dateTimePattern().orElse(null));
		// The two are mutually exclusive
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.localDateColumn("date").as().column()
						.dateTimePattern(dots)
						.dateTimePattern("yyyy"));
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.localDateColumn("date").as().column()
						.dateTimePattern("yyyy")
						.dateTimePattern(dots));
	}

	@Test
	void captionPrecedence() {
		Locale.setDefault(new Locale("en", "EN"));
		// An explicit caption wins over the auto-discovered entity resource bundle,
		// even when a matching bundle key ("test") is available
		AttributeDefinition<Integer> explicitCaption =
						ENTITY_TYPE.integerColumn("test").as().column().caption("Explicit").build();
		assertEquals("Explicit", explicitCaption.caption());

		// No caption and no matching bundle key falls back to the attribute name
		AttributeDefinition<Integer> noResource =
						ENTITY_TYPE.integerColumn("noResource").as().column().build();
		assertEquals("noResource", noResource.caption());

		// caption and captionResource are mutually exclusive, in both directions
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.integerColumn("test").as().column()
						.caption("Explicit")
						.captionResource("test"));
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.integerColumn("test").as().column()
						.captionResource("test")
						.caption("Explicit"));
	}

	@Test
	void descriptionAndMnemonicPrecedence() {
		Locale.setDefault(new Locale("en", "EN"));
		// A description and a mnemonic given win over the entity resource bundle,
		// even when matching bundle keys ("test.description", "test.mnemonic") are available, as a caption does
		AttributeDefinition<Integer> explicit = ENTITY_TYPE.integerColumn("test").as().column()
						.description("Explicit")
						.mnemonic('X')
						.build();
		assertEquals("Explicit", explicit.description().orElse(null));
		assertEquals('X', explicit.mnemonic());

		// None given falls back to the bundle
		AttributeDefinition<Integer> bundle = ENTITY_TYPE.integerColumn("test").as().column().build();
		assertEquals("Description", bundle.description().orElse(null));
		assertEquals('T', bundle.mnemonic());

		// None given and no matching bundle key
		AttributeDefinition<Integer> noResource = ENTITY_TYPE.integerColumn("noResource").as().column().build();
		assertFalse(noResource.description().isPresent());
		assertEquals(0, noResource.mnemonic());

		// each is mutually exclusive with its resource, in both directions
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.integerColumn("test").as().column()
						.description("Explicit")
						.descriptionResource("test.description"));
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.integerColumn("test").as().column()
						.descriptionResource("test.description")
						.description("Explicit"));
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.integerColumn("test").as().column()
						.mnemonic('X')
						.mnemonicResource("test.mnemonic"));
		assertThrows(IllegalStateException.class, () -> ENTITY_TYPE.integerColumn("test").as().column()
						.mnemonicResource("test.mnemonic")
						.mnemonic('X'));
		// no description and no mnemonic are none given
		assertEquals("Description", ENTITY_TYPE.integerColumn("test").as().column()
						.descriptionResource("test.description")
						.description(null)
						.build().description().orElse(null));
		assertEquals('T', ENTITY_TYPE.integerColumn("test").as().column()
						.mnemonicResource("test.mnemonic")
						.mnemonic((char) 0)
						.build().mnemonic());
	}

	@Test
	void comparatorSerialized() throws IOException, ClassNotFoundException {
		// The default comparator is the one of the JVM using the definition, a client's, collating by its locale,
		// and not one received with the definition, the server having asked for it or not
		AttributeDefinition<String> defaultComparator = ENTITY_TYPE.stringColumn("default").as().column().build();
		assertSame(Text.collator(), defaultComparator.comparator());
		defaultComparator = Serializer.deserialize(Serializer.serialize(defaultComparator));
		assertSame(Text.collator(), defaultComparator.comparator());
		// A comparator given is received with the definition
		AttributeDefinition<String> givenComparator = ENTITY_TYPE.stringColumn("given").as().column()
						.comparator(new ByLength())
						.build();
		assertInstanceOf(ByLength.class, givenComparator.comparator());
		givenComparator = Serializer.deserialize(Serializer.serialize(givenComparator));
		assertInstanceOf(ByLength.class, givenComparator.comparator());
	}

	private static final class ByLength implements java.util.Comparator<String>, java.io.Serializable {

		@Override
		public int compare(String string1, String string2) {
			return Integer.compare(string1.length(), string2.length());
		}
	}

	@Test
	void builtDefinitionIndependentOfBuilder() {
		ValueAttributeDefinition.Builder<Double, ?> builder = ENTITY_TYPE.doubleColumn("decimal").as().column()
						.fractionDigits(2);
		AttributeDefinition<Double> definition = builder.build();
		assertEquals(2, definition.fractionDigits());
		// the builder used further, for another definition
		builder.fractionDigits(4).numberGrouping(true);
		assertEquals(2, definition.fractionDigits());
		assertEquals(4, builder.build().fractionDigits());
		// a format given is the definition's own
		NumberFormat format = NumberFormat.getNumberInstance();
		format.setMaximumFractionDigits(3);
		definition = ENTITY_TYPE.doubleColumn("decimal").as().column()
						.format(format)
						.build();
		format.setMaximumFractionDigits(1);
		assertEquals(3, definition.fractionDigits());
	}

	@Test
	void rangeExact() {
		// one past what a double holds exactly, and a decimal a double rounds to the maximum
		long maximum = 9_007_199_254_740_992L;
		EntityType entityType = DOMAIN_TYPE.entityType("rangeExact");
		Column<Long> longRange = entityType.longColumn("long_range");
		Column<BigDecimal> decimalRange = entityType.bigDecimalColumn("decimal_range");
		Column<Double> doubleRange = entityType.doubleColumn("double_range");
		Entities.Configurable configurable = Entities.configurable(DOMAIN_TYPE);
		configurable.add(entityType.as()
						.attributes(
										entityType.integerColumn("id").as().primaryKey(),
										longRange.as().column().range(0, maximum),
										decimalRange.as().column().range(0, new BigDecimal("0.1")).fractionDigits(25),
										doubleRange.as().column().range(0.5, 1.5))
						.build());
		EntityDefinition definition = configurable.entities().definition(entityType);
		Entity entity = definition.entity();
		entity.set(longRange, maximum);
		entity.set(decimalRange, new BigDecimal("0.1"));
		entity.set(doubleRange, 1.5);
		assertDoesNotThrow(() -> definition.validator().validate(entity, longRange, INSERT));
		assertDoesNotThrow(() -> definition.validator().validate(entity, decimalRange, INSERT));
		assertDoesNotThrow(() -> definition.validator().validate(entity, doubleRange, INSERT));
		entity.set(longRange, maximum + 1);
		entity.set(decimalRange, new BigDecimal("0.10000000000000000001"));
		entity.set(doubleRange, 1.6);
		assertThrows(AttributeValidationException.class, () -> definition.validator().validate(entity, longRange, INSERT));
		assertThrows(AttributeValidationException.class, () -> definition.validator().validate(entity, decimalRange, INSERT));
		assertThrows(AttributeValidationException.class, () -> definition.validator().validate(entity, doubleRange, INSERT));
		// the minimum above the maximum, by one a double does not see
		assertThrows(IllegalArgumentException.class, () -> entityType.longColumn("long_range").as().column()
						.range(maximum + 1, maximum));
	}

	@Test
	void rangeNotANumber() {
		EntityType entityType = DOMAIN_TYPE.entityType("rangeNotANumber");
		Column<Double> minimum = entityType.doubleColumn("minimum");
		Column<Double> maximum = entityType.doubleColumn("maximum");
		Column<Double> unbounded = entityType.doubleColumn("unbounded");
		Entities.Configurable configurable = Entities.configurable(DOMAIN_TYPE);
		configurable.add(entityType.as()
						.attributes(
										entityType.integerColumn("id").as().primaryKey(),
										minimum.as().column().minimum(0),
										maximum.as().column().maximum(1),
										unbounded.as().column())
						.build());
		EntityDefinition definition = configurable.entities().definition(entityType);
		Entity entity = definition.entity();
		entity.set(minimum, Double.NaN);
		entity.set(maximum, Double.NaN);
		entity.set(unbounded, Double.NaN);
		// within no range, every comparison with it being false
		assertThrows(AttributeValidationException.class, () -> definition.validator().validate(entity, minimum, INSERT));
		assertThrows(AttributeValidationException.class, () -> definition.validator().validate(entity, maximum, INSERT));
		// without one, valid
		assertDoesNotThrow(() -> definition.validator().validate(entity, unbounded, INSERT));
		// the infinities refused by the bound on their side only
		entity.set(minimum, Double.POSITIVE_INFINITY);
		entity.set(maximum, Double.NEGATIVE_INFINITY);
		assertDoesNotThrow(() -> definition.validator().validate(entity, minimum, INSERT));
		assertDoesNotThrow(() -> definition.validator().validate(entity, maximum, INSERT));
	}

	@Test
	void rangeBoundNotANumber() {
		// a NaN bound refusing nothing
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.doubleColumn("bound").as().column().minimum(Double.NaN));
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.doubleColumn("bound").as().column().maximum(Float.NaN));
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.doubleColumn("bound").as().column().range(Double.NaN, 1));
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.doubleColumn("bound").as().column().range(0, Double.NaN));
		// the infinities bound
		assertDoesNotThrow(() -> ENTITY_TYPE.doubleColumn("bound").as().column().range(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY));
	}

	@Test
	void itemAttribute() {
		List<Item<Integer>> itemsDuplicate = Arrays.asList(Item.item(null), Item.item(1), Item.item(2), Item.item(1));
		assertThrows(IllegalArgumentException.class, () -> ENTITY_TYPE.integerColumn("item").as().column().items(itemsDuplicate));

		List<Item<Integer>> items = Arrays.asList(Item.item(null), Item.item(1), Item.item(2), Item.item(3));
		ValueAttributeDefinition<Integer> attribute = ENTITY_TYPE.integerProperty("item").as().property().items(items).build();
		assertFalse(attribute.validItem(4));
		assertTrue(attribute.validItem(null));
		assertTrue(attribute.validItem(2));
	}

	@Test
	void booleanAttribute() {
		Property<Boolean> attribute = ENTITY_TYPE.booleanProperty("booleanAttribute");
		ValueAttributeDefinition<Boolean> definition = attribute.as()
						.property()
						.build();
		assertNull(definition.defaultValue());
		definition = attribute.as()
						.property()
						.nullable(false)
						.build();
		assertFalse(definition.defaultValue());
		definition = attribute.as()
						.property()
						.nullable(false)
						.defaultValue(true)
						.build();
		assertTrue(definition.defaultValue());
	}
}
