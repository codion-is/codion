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
package is.codion.dbms.mariadb;

import is.codion.common.db.database.Database;
import is.codion.common.db.database.DatabaseFactory;

import static java.util.Objects.requireNonNull;

/**
 * Provides mariadb database implementations
 * <p>
 * The URL gets a session in UTC, {@code preserveInstants=true&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true},
 * unless its parameters name a zone setting, which are then left as they are. Every instant is then written and read
 * as it is, whatever the zones of the JVMs and of the server, where with the driver's defaults an
 * {@link java.time.OffsetDateTime} is sent as the wall clock of the JVM writing it and read in the zone of the one reading it,
 * hours off across zones and an hour off in the hour a zone repeats. The session's clock is then UTC's, on a server in
 * another zone: a {@code timestamp} read as a {@link java.time.LocalDateTime} reads in UTC's wall clock, a value written
 * in the server's zone before shifted by its offset, and {@code now()} into a column without a zone and the date
 * functions of SQL follow UTC's clock. Naming a zone setting, {@code preserveInstants=false} for example, keeps
 * the driver's defaults.
 * {@code connectionTimeZone=SERVER} keeps the session as it is, but fails to connect to a server reporting a zone
 * Java does not know, {@code AEDT} or {@code CEST} for example, and loses the hour the server's zone repeats.
 */
public final class MariaDBDatabaseFactory implements DatabaseFactory {

	private static final String DRIVER_PACKAGE = "org.mariadb.jdbc";

	@Override
	public boolean supports(String driverClassName) {
		return requireNonNull(driverClassName).startsWith(DRIVER_PACKAGE);
	}

	@Override
	public Database create(String url) {
		return new MariaDBDatabase(url);
	}
}
