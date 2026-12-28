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
 * Copyright (c) 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.db.local.test;

import is.codion.common.db.exception.DatabaseException;
import is.codion.framework.db.local.test.TestDomain.BigIntegerValue;
import is.codion.framework.db.local.test.TestDomain.TypeValue;
import is.codion.framework.db.local.test.TestDomain.TypeValue.Size;
import is.codion.framework.db.local.test.TestDomain.UuidValue;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.attribute.Column;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.function.BiConsumer;

import static is.codion.framework.db.local.test.Difference.*;
import static is.codion.framework.db.local.test.TestDatabase.DATABASE;
import static is.codion.framework.domain.entity.Entity.primaryKeys;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Values of each type, and null, inserted, selected, found by a condition and updated
 */
public final class ValuesTest extends AbstractDatabaseTest {

	@Test
	void longs() {
		values(TypeValue.LONG, List.of(Long.MIN_VALUE, -1L, 0L, 9_007_199_254_740_993L, Long.MAX_VALUE));
	}

	@Test
	void integers() {
		values(TypeValue.INTEGER, List.of(Integer.MIN_VALUE, -1, 0, Integer.MAX_VALUE));
	}

	@Test
	void shorts() {
		values(TypeValue.SHORT, List.of(Short.MIN_VALUE, (short) -1, (short) 0, Short.MAX_VALUE));
	}

	@Test
	void doubles() {
		values(TypeValue.DOUBLE, List.of(-1234.5678, 0d, 0.1, Math.PI, 1.0E15));
	}

	@Test
	void decimals() {
		// without trailing zeros, which an entity does not keep
		values(TypeValue.DECIMAL, List.of(new BigDecimal("-1234.5678"), BigDecimal.ZERO, new BigDecimal("0.1"),
						new BigDecimal("1E+3"), new BigDecimal("123456789.1234")));
	}

	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "sqlite",
					disabledReason = "A decimal is read as text, which has 17 digits of the double it is stored as, 12345678901.234501")
	void decimalsOfFifteenDigits() {
		values(TypeValue.DECIMAL, List.of(new BigDecimal("12345678901.2345"), new BigDecimal("99999999999.9999")));
	}

	@Test
	void exactDecimals() {
		BigDecimal exact = new BigDecimal("1234567890123456.7891");
		if (DATABASE.has(EXACT_DECIMALS)) {
			values(TypeValue.DECIMAL, List.of(exact));
		}
		else {
			assertNotEquals(exact, insertSelect(TypeValue.DECIMAL, exact));
		}
	}

	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "hsqldb|derby|sqlite|postgresql|sqlserver|db2",
					disabledReason = "Read by getObject(index, BigInteger.class), which the driver does not support, Db2's not taking one written either")
	void bigIntegers() {
		values(BigIntegerValue.BIG_INTEGER, List.of(BigInteger.valueOf(-1), BigInteger.ZERO, new BigInteger("123456789012345678901234567890")));
	}

	@Test
	void strings() {
		values(TypeValue.STRING, List.of("a", " a b ", "It's 100%_\\", "Þórður 日本 😀", "line\nline\ttab"));
	}

	@Test
	void emptyString() {
		if (DATABASE.has(EMPTY_NULL)) {
			assertNull(insertSelect(TypeValue.STRING, ""));
		}
		else {
			values(TypeValue.STRING, List.of(""));
		}
	}

	@Test
	void characters() {
		values(TypeValue.CHARACTER, List.of('a', 'Þ', '日', '\''));
	}

	@Test
	void spaceCharacter() {
		if (DATABASE.has(SPACE_LOST)) {
			assertNull(insertSelect(TypeValue.CHARACTER, ' '));
		}
		else {
			values(TypeValue.CHARACTER, List.of(' '));
		}
	}

	@Test
	void enums() {
		values(TypeValue.ENUM, List.of(Size.values()));
	}

	@Test
	void booleans() {
		values(TypeValue.BOOLEAN, List.of(true, false));
	}

	@Test
	void dates() {
		values(TypeValue.DATE, List.of(LocalDate.of(1582, 10, 15), LocalDate.of(1970, 1, 1), LocalDate.of(2026, 3, 29), LocalDate.of(9999, 12, 31)));
	}

	@Test
	void dateTimes() {
		values(TypeValue.DATE_TIME, List.of(LocalDateTime.of(1969, 12, 31, 23, 59, 59, 999_999_000),
						LocalDateTime.of(2026, 3, 29, 0, 0),
						LocalDateTime.of(2026, 3, 29, 13, 45, 30, 123_456_000)));
	}

	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "hsqldb|db2",
					disabledReason = "The driver writes a LocalDate from before the Gregorian calendar ten days off")
	void datesBeforeGregorianCalendar() {
		values(TypeValue.DATE, List.of(LocalDate.of(1500, 6, 15)));
	}

	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "hsqldb",
					disabledReason = "The driver writes a LocalDateTime from before the Gregorian calendar ten days off")
	void dateTimesBeforeGregorianCalendar() {
		values(TypeValue.DATE_TIME, List.of(LocalDateTime.of(1500, 6, 15, 12, 0)));
	}

	/**
	 * A time skipped in the zone the tests run in, the clocks going forward, and one it has twice, them going back
	 */
	@Test
	void dateTimesByDaylightSaving() {
		values(TypeValue.DATE_TIME, List.of(LocalDateTime.of(2026, 3, 8, 2, 30), LocalDateTime.of(2026, 11, 1, 1, 30)));
	}

	@Test
	void offsetDateTimes() {
		values(TypeValue.OFFSET_DATE_TIME, List.of(OffsetDateTime.of(2026, 3, 29, 13, 45, 30, 123_456_000, ZoneOffset.UTC),
										OffsetDateTime.of(2026, 3, 29, 13, 45, 30, 0, ZoneOffset.ofHoursMinutes(5, 30)),
										OffsetDateTime.of(2026, 7, 1, 12, 0, 0, 0, ZoneOffset.ofHours(-8))),
						(expected, value) -> assertEquals(expected.toInstant(), value.toInstant()));
	}

	@Test
	void offsetKept() {
		OffsetDateTime value = OffsetDateTime.of(2026, 3, 29, 13, 45, 30, 0, ZoneOffset.ofHoursMinutes(5, 30));
		assertEquals(DATABASE.has(OFFSET_KEPT), value.equals(insertSelect(TypeValue.OFFSET_DATE_TIME, value)));
	}

	@Test
	void instants() {
		values(TypeValue.INSTANT, List.of(Instant.parse("1999-12-31T23:59:59Z"), Instant.parse("2026-03-29T13:45:30.123456Z")));
	}

	/**
	 * Two instants an hour apart, both half past one in the zone the tests run in, the clocks going back between them
	 */
	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "mysql",
					disabledReason = "The driver writes the first of the two as the second, by the time in the zone of the JVM")
	void instantsByDaylightSaving() {
		values(TypeValue.INSTANT, List.of(Instant.parse("2026-11-01T04:00:00Z"), Instant.parse("2026-11-01T05:00:00Z")));
	}

	@Test
	void times() {
		values(TypeValue.TIME, List.of(LocalTime.MIDNIGHT, LocalTime.of(2, 30), LocalTime.of(13, 45, 30), LocalTime.of(23, 59, 59)));
	}

	@Test
	void timeFractions() {
		LocalTime fraction = LocalTime.of(13, 45, 30, 123_456_000);
		if (DATABASE.has(TIME_FRACTIONS)) {
			values(TypeValue.TIME, List.of(fraction));
		}
		else {
			assertEquals(fraction.truncatedTo(ChronoUnit.SECONDS), insertSelect(TypeValue.TIME, fraction));
		}
	}

	@Test
	void uuids() {
		if (DATABASE.has(UUID_TYPE)) {
			values(UuidValue.UUID, List.of(UUID.randomUUID(), new UUID(0, 0)));
		}
		else {
			assertThrows(DatabaseException.class, () -> insertSelect(UuidValue.UUID, UUID.randomUUID()));
		}
	}

	@Test
	void bytes() {
		byte[] large = new byte[100_000];
		new Random(42).nextBytes(large);
		largeValues(TypeValue.BYTES, List.of(new byte[] {1, 2, 3, 0, -1}, large), Assertions::assertArrayEquals);
	}

	@Test
	void emptyBytes() {
		if (DATABASE.has(EMPTY_NULL)) {
			assertNull(insertSelect(TypeValue.BYTES, new byte[0]));
		}
		else {
			largeValues(TypeValue.BYTES, List.of(new byte[0]), Assertions::assertArrayEquals);
		}
	}

	@Test
	void text() {
		largeValues(TypeValue.TEXT, List.of("text", "Þórður 日本 ".repeat(10_000)), Assertions::assertEquals);
	}

	/**
	 * Characters of two chars each, the first at an odd index, so that dividing the text anywhere even splits one
	 */
	@Test
	@DisabledIfSystemProperty(named = "codion.test.database", matches = "oracle",
					disabledReason = "The driver's setString() divides a text of more than 32,768 chars there, damaging a character split")
	void textOfSupplementaryCharacters() {
		largeValues(TypeValue.TEXT, List.of("a" + "😀".repeat(50_000)), Assertions::assertEquals);
	}

	private <T> void values(Column<T> column, List<T> values) {
		values(column, values, Assertions::assertEquals);
	}

	private <T> void values(Column<T> column, List<T> values, BiConsumer<T, T> verify) {
		for (T value : values) {
			Entity entity = entity(column, value);
			connection.insert(entity);
			assertEquals(List.of(entity.primaryKey()), primaryKeys(connection.select(column.equalTo(value))), () -> column + " = " + value);
			connection.delete(entity.primaryKey());
		}
		largeValues(column, values, verify);
		assertEquals(1, connection.select(column.isNull()).size());
	}

	/**
	 * Without a condition on the value, which a large one does not support
	 */
	private <T> void largeValues(Column<T> column, List<T> values, BiConsumer<T, T> verify) {
		Entity updated = connection.insertSelect(entity(column, null));
		assertNull(updated.get(column));
		for (T value : values) {
			verify.accept(value, insertSelect(column, value));
			// the value there before is compared with the one the entity holds, selected here
			updated.set(column, value);
			updated = connection.updateSelect(updated);
			verify.accept(value, updated.get(column));
			// and here as it was inserted
			Entity inserted = entity(column, value);
			connection.insert(inserted);
			inserted.set(column, null);
			connection.delete(connection.updateSelect(inserted).primaryKey());
		}
		updated.set(column, null);
		assertNull(connection.updateSelect(updated).get(column));
	}

	private <T> T insertSelect(Column<T> column, T value) {
		return connection.insertSelect(entity(column, value)).get(column);
	}

	private static <T> Entity entity(Column<T> column, T value) {
		return ENTITIES.entity(column.entityType())
						.with(column, value)
						.build();
	}
}
