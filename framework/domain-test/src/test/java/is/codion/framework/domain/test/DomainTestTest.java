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
package is.codion.framework.domain.test;

import is.codion.framework.domain.DomainModel;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.query.EntitySelectQuery;

import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;

import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static is.codion.framework.domain.DomainType.domainType;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class DomainTestTest {

	@Test
	void offsetDateTimeComparedByInstant() {
		// a database keeping the instant alone returns it in an offset of its own
		try (DomainTest domainTest = new DomainTest(new TestDomain())) {
			domainTest.test(Reading.TYPE);
		}
	}

	@Test
	void columnTypes() {
		try (DomainTest domainTest = new DomainTest(new TestDomain())) {
			// a type of each kind on a database type of the same kind
			domainTest.test(InstantReading.TYPE);
			domainTest.test(LocalReading.TYPE);
			// and on one of the other kind
			assertTrue(assertThrows(AssertionFailedError.class, () -> domainTest.test(ZonelessOffset.TYPE))
							.getMessage().contains("written with a zone, is of a database type without one, TIMESTAMP"));
			assertTrue(assertThrows(AssertionFailedError.class, () -> domainTest.test(ZonelessInstant.TYPE))
							.getMessage().contains("written with a zone, is of a database type without one, TIMESTAMP"));
			assertTrue(assertThrows(AssertionFailedError.class, () -> domainTest.test(ZonedLocal.TYPE))
							.getMessage().contains("written without a zone, is of a database type with one, TIMESTAMP WITH TIME ZONE"));
			// a read-only entity, only selected, its columns not written, a query based one not selecting from its table
			domainTest.test(LatestReading.TYPE);
		}
	}

	private static final DomainType DOMAIN = domainType(DomainTestTest.class);

	interface Reading {
		EntityType TYPE = DOMAIN.entityType("domain_test.reading");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<OffsetDateTime> TAKEN = TYPE.offsetDateTimeColumn("taken");
	}

	interface InstantReading {
		EntityType TYPE = DOMAIN.entityType("instant_reading");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Instant> TAKEN = TYPE.instantColumn("taken");
	}

	interface LocalReading {
		EntityType TYPE = DOMAIN.entityType("domain_test.local_reading");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<LocalDateTime> TAKEN = TYPE.localDateTimeColumn("taken");
	}

	interface LatestReading {
		EntityType TYPE = DOMAIN.entityType("latest_reading");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<LocalDateTime> LATEST = TYPE.localDateTimeColumn("latest");
	}

	interface ZonelessOffset {
		EntityType TYPE = DOMAIN.entityType("zoneless_offset");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<OffsetDateTime> TAKEN = TYPE.offsetDateTimeColumn("taken");
	}

	interface ZonelessInstant {
		EntityType TYPE = DOMAIN.entityType("zoneless_instant");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Instant> TAKEN = TYPE.instantColumn("taken");
	}

	interface ZonedLocal {
		EntityType TYPE = DOMAIN.entityType("zoned_local");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<LocalDateTime> TAKEN = TYPE.localDateTimeColumn("taken");
	}

	private static final class TestDomain extends DomainModel {

		private TestDomain() {
			super(DOMAIN);
			add(Reading.TYPE.as()
							.attributes(
											Reading.ID.as()
															.primaryKey(),
											Reading.TAKEN.as()
															.column()
															.converter(OffsetDateTime.class, new InUTC()))
							.build());
			add(InstantReading.TYPE.as()
							.attributes(
											InstantReading.ID.as()
															.primaryKey(),
											InstantReading.TAKEN.as()
															.column())
							.table("domain_test.reading")
							.build());
			add(LocalReading.TYPE.as()
							.attributes(
											LocalReading.ID.as()
															.primaryKey(),
											LocalReading.TAKEN.as()
															.column())
							.build());
			add(LatestReading.TYPE.as()
							.attributes(
											LatestReading.ID.as()
															.primaryKey()
															.groupBy(true),
											LatestReading.LATEST.as()
															.column()
															.expression("max(taken)")
															.aggregate(true))
							.selectQuery(EntitySelectQuery.builder()
											.from("domain_test.local_reading")
											.build())
							.readOnly(true)
							.build());
			add(ZonelessOffset.TYPE.as()
							.attributes(
											ZonelessOffset.ID.as()
															.primaryKey(),
											ZonelessOffset.TAKEN.as()
															.column())
							.table("domain_test.local_reading")
							.build());
			add(ZonelessInstant.TYPE.as()
							.attributes(
											ZonelessInstant.ID.as()
															.primaryKey(),
											ZonelessInstant.TAKEN.as()
															.column())
							.table("domain_test.local_reading")
							.build());
			add(ZonedLocal.TYPE.as()
							.attributes(
											ZonedLocal.ID.as()
															.primaryKey(),
											ZonedLocal.TAKEN.as()
															.column())
							.table("domain_test.reading")
							.build());
		}
	}

	// as PostgreSQL returns a timestamp with time zone, H2 keeping the offset written
	private static final class InUTC implements Column.Converter<OffsetDateTime, OffsetDateTime> {

		@Override
		public OffsetDateTime toColumn(OffsetDateTime value, Statement statement) {
			return value;
		}

		@Override
		public OffsetDateTime fromColumn(OffsetDateTime columnValue) {
			return columnValue.withOffsetSameInstant(ZoneOffset.UTC);
		}
	}
}
