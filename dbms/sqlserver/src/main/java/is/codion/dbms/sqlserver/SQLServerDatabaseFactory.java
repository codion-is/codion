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
package is.codion.dbms.sqlserver;

import is.codion.common.db.database.Database;
import is.codion.common.db.database.DatabaseFactory;

import static java.util.Objects.requireNonNull;

/**
 * Provides sql server database implementations
 * <p>The driver sends text as {@code nvarchar} by default, for which SQL Server does not use an index on a {@code varchar}
 * column properly, looking up a thousand such values taking around a second instead of ten milliseconds or so. Adding
 * {@code sendStringParametersAsUnicode=false} to the URL solves that, for a database with no {@code nvarchar} columns,
 * those otherwise losing the characters outside the server's code page, without an error.
 */
public final class SQLServerDatabaseFactory implements DatabaseFactory {

	private static final String DRIVER_PACKAGE = "com.microsoft.sqlserver.jdbc";
	private static final String JTDS_DRIVER_PACKAGE = "net.sourceforge.jtds.jdbc";

	@Override
	public boolean supports(String driverClassName) {
		return requireNonNull(driverClassName).startsWith(DRIVER_PACKAGE) || driverClassName.startsWith(JTDS_DRIVER_PACKAGE);
	}

	@Override
	public Database create(String url) {
		return new SQLServerDatabase(url);
	}
}
