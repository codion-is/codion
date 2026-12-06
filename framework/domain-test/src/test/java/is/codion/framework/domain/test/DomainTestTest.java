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

import org.junit.jupiter.api.Test;

import java.sql.Statement;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static is.codion.framework.domain.DomainType.domainType;

public final class DomainTestTest {

	@Test
	void offsetDateTimeComparedByInstant() {
		// a database keeping the instant alone returns it in an offset of its own
		try (DomainTest domainTest = new DomainTest(new TestDomain())) {
			domainTest.test(Reading.TYPE);
		}
	}

	private static final DomainType DOMAIN = domainType(DomainTestTest.class);

	interface Reading {
		EntityType TYPE = DOMAIN.entityType("domain_test.reading");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<OffsetDateTime> TAKEN = TYPE.offsetDateTimeColumn("taken");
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
