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
 * Copyright (c) 2017 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.db.http;

import is.codion.common.db.exception.DatabaseException;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.condition.Condition;

import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static is.codion.common.utilities.Serializer.serialize;
import static java.util.Objects.requireNonNull;

/**
 * A Http based {@link EntityConnection} implementation based on EntityService
 */
final class DefaultHttpEntityConnection extends AbstractHttpEntityConnection {

	DefaultHttpEntityConnection(DefaultBuilder builder) {
		super(builder, "/entities/serial/");
	}

	/**
	 * The serial routes respond with the serialized exception itself.
	 * <p>Note that this deserializes a server response, which is only safe because the serial channel is
	 * opt-in, off by default, and speaks Java serialization by definition, see
	 * {@code codion.server.http.serialization}. The json channel carries a typed error envelope instead.
	 */
	@Override
	protected Exception decodeError(HttpTransport.Response response) throws IOException {
		// read whole first, an error response being small, a failure reading it told from one deserializing it
		byte[] body = bytes(response.body());
		if (body.length == 0) {
			// not the server's answer, a proxy's, a 502 say, which deserializes as null
			return new DatabaseException("HTTP " + response.statusCode());
		}
		try {
			return deserialize(new ByteArrayInputStream(body));
		}
		catch (Exception exception) {
			return exception;
		}
	}

	@Override
	public boolean transactionOpen() {
		synchronized (transport) {
			try {
				return handleResponse(execute(createRequest("isTransactionOpen")));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public Savepoint savepoint() {
		synchronized (transport) {
			try {
				return handleResponse(execute(createRequest("savepoint")));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public void rollback(Savepoint savepoint) {
		requireNonNull(savepoint);
		synchronized (transport) {
			try {
				throwIfError(execute(createRequest("rollbackSavepoint", serialize(savepoint))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public void release(Savepoint savepoint) {
		requireNonNull(savepoint);
		synchronized (transport) {
			try {
				throwIfError(execute(createRequest("releaseSavepoint", serialize(savepoint))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public Collection<Entity.Key> insert(Collection<Entity> entities) {
		requireNonNull(entities);
		synchronized (transport) {
			try {
				return handleResponse(execute(createRequest("insert", serialize(entities))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public Collection<Entity> insertSelect(Collection<Entity> entities) {
		requireNonNull(entities);
		synchronized (transport) {
			try {
				return handleResponse(execute(createRequest("insertSelect", serialize(entities))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public void update(Collection<Entity> entities) {
		requireNonNull(entities);
		synchronized (transport) {
			try {
				handleResponse(execute(createRequest("update", serialize(entities))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public Collection<Entity> updateSelect(Collection<Entity> entities) {
		requireNonNull(entities);
		synchronized (transport) {
			try {
				return handleResponse(execute(createRequest("updateSelect", serialize(entities))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public int update(Update update) {
		requireNonNull(update);
		synchronized (transport) {
			try {
				return handleResponse(execute(createRequest("updateByCondition", serialize(update))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public void delete(Collection<Entity.Key> keys) {
		requireNonNull(keys);
		synchronized (transport) {
			try {
				throwIfError(execute(createRequest("deleteByKey", serialize(keys))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public int delete(Condition condition) {
		requireNonNull(condition);
		synchronized (transport) {
			try {
				return handleResponse(execute(createRequest("delete", serialize(condition))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public <T> List<@Nullable T> values(Values<T> values) {
		requireNonNull(values);
		synchronized (transport) {
			try {
				return handleResponse(execute(createRequest("values", serialize(values))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public Collection<Entity> select(Collection<Entity.Key> keys) {
		requireNonNull(keys);
		synchronized (transport) {
			try {
				return handleResponse(execute(createRequest("selectByKey", serialize(keys))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public List<Entity> select(Select select) {
		requireNonNull(select);
		synchronized (transport) {
			List<Entity> cached = cachedResult(select);
			if (cached != null) {
				return cached;
			}
			try {
				return cacheResult(select, handleResponse(execute(createRequest("select", serialize(select)))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public Map<EntityType, Collection<Entity>> dependencies(Collection<Entity> entities) {
		requireNonNull(entities);
		synchronized (transport) {
			try {
				return handleResponse(execute(createRequest("dependencies", serialize(entities))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public int count(Count count) {
		requireNonNull(count);
		synchronized (transport) {
			try {
				return handleResponse(execute(createRequest("count", serialize(count))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}
}
