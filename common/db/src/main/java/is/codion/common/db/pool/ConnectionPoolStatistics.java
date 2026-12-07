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
 * Copyright (c) 2008 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.db.pool;

import java.util.List;

/**
 * Database connection pool statistics.
 * <p>The counts only grow, from the pool's creation, and reading them changes nothing, so each reader derives a
 * rate or an average over its own interval from two of its own readings: the requests per second as the difference
 * in {@link #requests()} over the seconds between their {@link #timestamp()}s, the average check-out time as the
 * difference in {@link #checkOutTime()} over the difference in {@link #requests()}.
 */
public interface ConnectionPoolStatistics {

	/**
	 * Returns a list containing a snapshot of connection pool states.
	 * @return a snapshot of pool states associated with this statistics object
	 */
	List<ConnectionPoolState> snapshot();

	/**
	 * @return the number of connections being managed by the pool
	 */
	int size();

	/**
	 * @return the number of available connections
	 */
	int available();

	/**
	 * @return the number of connections in use
	 */
	int inUse();

	/**
	 * @return the statistics timestamp
	 */
	long timestamp();

	/**
	 * @return the number of connections created by the pool
	 */
	long created();

	/**
	 * @return the number of idle connections destroyed by the pool
	 */
	long destroyed();

	/**
	 * @return the number of connection requests, failed ones included
	 */
	long requests();

	/**
	 * @return the number of failed connection requests
	 */
	long failedRequests();

	/**
	 * The total time spent checking out connections, waiting for one included, over all {@link #requests()},
	 * failed ones included.
	 * @return the total check-out time in microseconds
	 */
	long checkOutTime();
}