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
package is.codion.framework.db.local;

import is.codion.common.db.result.ResultPacker;
import is.codion.framework.db.EntityResultIterator;
import is.codion.framework.domain.entity.Entity;

import org.jspecify.annotations.Nullable;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.NoSuchElementException;

import static is.codion.common.db.exception.Operation.SELECT;

final class DefaultEntityResultIterator implements EntityResultIterator {

	private final Statement statement;
	private final ResultSet resultSet;
	private final ResultPacker<Entity> resultPacker;
	private final DefaultLocalEntityConnection connection;
	private final @Nullable Runnable onClosed;

	private boolean hasNext;
	private boolean hasNextCalled;
	private boolean closed;

	/**
	 * @param statement the statement
	 * @param resultSet the result set
	 * @param resultPacker the result packer
	 * @param connection the connection
	 * @param onClosed called once, when this iterator has been closed, null for none
	 */
	DefaultEntityResultIterator(Statement statement, ResultSet resultSet, ResultPacker<Entity> resultPacker,
															DefaultLocalEntityConnection connection, @Nullable Runnable onClosed) {
		this.statement = statement;
		this.resultSet = resultSet;
		this.resultPacker = resultPacker;
		this.connection = connection;
		this.onClosed = onClosed;
	}

	@Override
	public boolean hasNext() {
		if (hasNextCalled) {
			return hasNext;
		}
		try {
			hasNext = resultSet.next();
			hasNextCalled = true;

			return hasNext;
		}
		catch (SQLException e) {
			throw connection.databaseException(e, SELECT);
		}
	}

	@Override
	public Entity next() {
		if (!hasNext()) {
			throw new NoSuchElementException();
		}
		hasNextCalled = false;

		try {
			return resultPacker.get(resultSet);
		}
		catch (SQLException e) {
			throw connection.databaseException(e, SELECT);
		}
	}

	@Override
	public void close() {
		closeSilently(resultSet);
		closeSilently(statement);
		if (!closed) {
			closed = true;
			if (onClosed != null) {
				onClosed.run();
			}
		}
	}

	private static void closeSilently(AutoCloseable closeable) {
		try {
			closeable.close();
		}
		catch (Exception ignored) {/*ignored*/}
	}
}
