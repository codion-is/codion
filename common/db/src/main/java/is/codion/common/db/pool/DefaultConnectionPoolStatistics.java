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
 * Copyright (c) 2013 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.db.pool;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

import static java.util.Collections.emptyList;

/**
 * A default ConnectionPoolStatistics implementation
 */
final class DefaultConnectionPoolStatistics implements ConnectionPoolStatistics, Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private long timestamp;
	private int inUse;
	private int available;
	private long created;
	private long destroyed;

	private List<ConnectionPoolState> snapshot = emptyList();
	private long requests;
	private long failedRequests;
	private long checkOutTime;

	DefaultConnectionPoolStatistics() {}

	@Override
	public List<ConnectionPoolState> snapshot() {
		return snapshot;
	}

	@Override
	public int available() {
		return available;
	}

	@Override
	public int inUse() {
		return inUse;
	}

	@Override
	public long timestamp() {
		return timestamp;
	}

	@Override
	public long created() {
		return created;
	}

	@Override
	public long destroyed() {
		return destroyed;
	}

	@Override
	public long requests() {
		return requests;
	}

	@Override
	public long failedRequests() {
		return failedRequests;
	}

	@Override
	public long checkOutTime() {
		return checkOutTime;
	}

	@Override
	public int size() {
		return inUse + available;
	}

	void snapshot(List<ConnectionPoolState> snapshot) {
		this.snapshot = snapshot;
	}

	void available(int available) {
		this.available = available;
	}

	void inUse(int inUse) {
		this.inUse = inUse;
	}

	void timestamp(long timestamp) {
		this.timestamp = timestamp;
	}

	void created(long created) {
		this.created = created;
	}

	void destroyed(long destroyed) {
		this.destroyed = destroyed;
	}

	void requests(long requests) {
		this.requests = requests;
	}

	void failedRequests(long failedRequests) {
		this.failedRequests = failedRequests;
	}

	void checkOutTime(long checkOutTime) {
		this.checkOutTime = checkOutTime;
	}
}
