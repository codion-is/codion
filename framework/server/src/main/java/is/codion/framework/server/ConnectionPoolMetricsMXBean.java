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
package is.codion.framework.server;

/**
 * Exposes a single connection pool's metrics as a JMX MXBean, registered as
 * {@code is.codion:type=ConnectionPool,username=<username>} on the platform MBean server when
 * {@link EntityServerConfiguration#JMX} is enabled.
 * <p>
 * The counters ({@link #getRequests()}, {@link #getFailedRequests()}, {@link #getCreated()},
 * {@link #getDestroyed()} and {@link #getCheckOutTime()}) are cumulative from the pool's creation, a consumer
 * deriving rates and averages from them, with the Prometheus {@code rate()} function for example.
 */
public interface ConnectionPoolMetricsMXBean {

	/**
	 * @return the number of connections in the pool ({@link #getInUse()} + {@link #getAvailable()})
	 */
	int getSize();

	/**
	 * @return the number of available connections
	 */
	int getAvailable();

	/**
	 * @return the number of connections currently in use
	 */
	int getInUse();

	/**
	 * @return the cumulative number of connection requests, failed ones included
	 */
	long getRequests();

	/**
	 * @return the cumulative number of failed connection requests
	 */
	long getFailedRequests();

	/**
	 * @return the cumulative number of connections created
	 */
	long getCreated();

	/**
	 * @return the cumulative number of connections destroyed
	 */
	long getDestroyed();

	/**
	 * The cumulative time spent checking out connections, over all {@link #getRequests()}, the average check-out
	 * time over an interval being the increase in this over the increase in {@link #getRequests()}.
	 * @return the total check-out time in seconds
	 */
	double getCheckOutTime();
}
