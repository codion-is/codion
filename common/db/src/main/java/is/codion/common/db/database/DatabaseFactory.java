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
package is.codion.common.db.database;

import is.codion.common.utilities.exceptions.Exceptions;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;

import static java.util.Objects.requireNonNull;
import static java.util.stream.StreamSupport.stream;

/**
 * Provides {@link Database} implementations
 * @see #instance()
 * @see #instance(String)
 * @see #create(String)
 */
public interface DatabaseFactory {

	/**
	 * @param driverClassName the driver class name
	 * @return true if this database factory supports the given driver
	 */
	boolean supports(String driverClassName);

	/**
	 * @param url the jdbc url
	 * @return a new {@link Database} implementation based on the given jdbc url.
	 */
	Database create(String url);

	/**
	 * @return a {@link DatabaseFactory} implementation for {@link Database#URL}
	 * @throws java.util.NoSuchElementException in case {@link Database#URL} ('codion.db.url') is not specified.
	 * @throws SQLException in case loading of the database driver failed, or no driver accepts the url
	 * @throws IllegalStateException in case no implementation exists for the configured jdbc url
	 */
	static DatabaseFactory instance() throws SQLException {
		return instance(Database.URL.getOrThrow("codion.db.url must be specified before discovering DatabaseFactories"));
	}

	/**
	 * @param url the jdbc url
	 * @return a {@link DatabaseFactory} implementation for the given jdbc url
	 * @throws SQLException in case loading of database driver failed, or no driver accepts the url
	 * @throws IllegalStateException in case no implementation exists for the given jdbc url
	 */
	static DatabaseFactory instance(String url) throws SQLException {
		String driver;
		try {
			driver = DriverManager.getDriver(requireNonNull(url)).getClass().getName();
		}
		catch (SQLException e) {
			// the driver manager's message, 'No suitable driver', names neither the url nor why
			throw new SQLException("No suitable driver found for url: " + url
							+ ", its driver not being on the classpath, or the url misspelled", e.getSQLState(), e);
		}
		try {
			return stream(ServiceLoader.load(DatabaseFactory.class).spliterator(), false)
							.filter(factory -> factory.supports(driver))
							.findFirst()
							.orElseThrow(() -> new IllegalStateException("No DatabaseFactory implementation available for driver: " + driver
											+ ", the codion-dbms module of the database not being on the classpath or module path,"
											+ " codion-dbms-postgresql for PostgreSQL for example"));
		}
		catch (ServiceConfigurationError e) {
			throw Exceptions.runtime(e, ServiceConfigurationError.class);
		}
	}
}
