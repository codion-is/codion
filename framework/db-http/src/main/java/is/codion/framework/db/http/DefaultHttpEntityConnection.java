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
import java.io.ObjectStreamConstants;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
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
			// which deserializes as null
			return bodiless(response.statusCode());
		}
		if (!serializationStream(body)) {
			// not the server's answer, a proxy's error page, a 413 or 502 say
			return new DatabaseException("HTTP " + response.statusCode() + ": " + new String(body, UTF_8));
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
				throwIfError(execute(createRequest("rollbackSavepoint", serialized(savepoint))));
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
				throwIfError(execute(createRequest("releaseSavepoint", serialized(savepoint))));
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
				return handleResponse(execute(createRequest("insert", serialized(entities))));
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
				return handleResponse(execute(createRequest("insertSelect", serialized(entities))));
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
				handleResponse(execute(createRequest("update", serialized(entities))));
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
				return handleResponse(execute(createRequest("updateSelect", serialized(entities))));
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
				return handleResponse(execute(createRequest("updateByCondition", serialized(update))));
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
				throwIfError(execute(createRequest("deleteByKey", serialized(keys))));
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
				return handleResponse(execute(createRequest("delete", serialized(condition))));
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
				return handleResponse(execute(createRequest("values", serialized(values))));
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
				return handleResponse(execute(createRequest("selectByKey", serialized(keys))));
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
				return cacheResult(select, handleResponse(execute(createRequest("select", serialized(select)))));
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
				return handleResponse(execute(createRequest("dependencies", serialized(entities))));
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
				return handleResponse(execute(createRequest("count", serialized(count))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	// A Java serialization stream, which starts with its magic number
	private static boolean serializationStream(byte[] body) {
		return body.length > 1 && (short) ((body[0] << 8) | (body[1] & 0xff)) == ObjectStreamConstants.STREAM_MAGIC;
	}
}
