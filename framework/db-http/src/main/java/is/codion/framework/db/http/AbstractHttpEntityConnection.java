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
 * Copyright (c) 2020 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.db.http;

import is.codion.common.db.exception.AuthenticationException;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.utilities.exceptions.Exceptions;
import is.codion.common.utilities.user.User;
import is.codion.common.utilities.version.Version;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityResultIterator;
import is.codion.framework.db.exception.EntityNotFoundException;
import is.codion.framework.db.exception.MultipleEntitiesFoundException;
import is.codion.framework.domain.Domain;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.operation.FunctionType;
import is.codion.framework.domain.operation.ProcedureType;
import is.codion.framework.domain.report.ReportType;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.PushbackInputStream;
import java.io.Serial;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static is.codion.framework.domain.entity.condition.Condition.key;
import static java.util.Arrays.asList;
import static java.util.Arrays.copyOf;
import static java.util.Collections.singletonList;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toUnmodifiableList;

abstract class AbstractHttpEntityConnection implements HttpEntityConnection {

	private static final Logger LOG = LoggerFactory.getLogger(AbstractHttpEntityConnection.class);

	private static final String ITERATOR_ERROR_MESSAGE = "EntityConnection.iterator() is not supported on HTTP connections";
	private static final String AUTHORIZATION = "Authorization";
	private static final String BASIC = "Basic ";
	private static final String DOMAIN_TYPE = "domainType";
	private static final String CLIENT_TYPE = "clientType";
	private static final String CONNECTION_ID = "connectionId";
	private static final String CLIENT_VERSION = "clientVersion";
	private static final String CLIENT_LOCALE = "clientLocale";
	private static final String CLIENT_TIME_ZONE = "clientTimeZone";
	private static final String TRANSACTION_OPEN = "transactionOpen";
	private static final String HTTP = "http://";
	private static final String HTTPS = "https://";
	private static final int HTTP_STATUS_OK = 200;
	private static final int HTTP_STATUS_UNAUTHORIZED = 401;

	private final User user;
	private final UUID id;
	private final String clientType;
	protected final String baseurl;
	protected final HttpTransport transport;
	protected final Entities entities;
	protected final String[] headers;

	private boolean closed;
	//whether the server has answered a request of this connection, which only then holds a session there, as far as it
	//knows, guarded by the transport lock
	private boolean answered;
	//whether the server left the last request unanswered, out of reach or not answering in time, a close then sending
	//none, which would wait as long, guarded by the transport lock
	private boolean outOfReach;
	//whether this connection has a transaction open, as far as it knows, sent with each request, the server
	//creating the session a request does not find, and handing back one it holds, guarded by the transport lock
	private boolean transactionOpen;
	private @Nullable HttpQueryCache queryCache;

	/**
	 * Instantiates a new {@link DefaultHttpEntityConnection} instance
	 * @param builder the builder
	 * @param path the path
	 */
	AbstractHttpEntityConnection(DefaultBuilder builder, String path) {
		this.user = requireNonNull(builder.user, "user must be specified");
		this.baseurl = createBaseUrl(builder, path);
		this.transport = HttpTransport.instance(builder.connectTimeout, builder.socketTimeout);
		this.headers = initializeHeaders(builder, user);
		this.id = requireNonNull(builder.connectionId, "connectionId must be specified");
		this.clientType = requireNonNull(builder.clientType, "clientType must be specified");
		// An injected domain is used directly (built in-process), the connection established on the server by its first
		// request, the one AbstractEntityConnection makes at once, asking whether a transaction is open, which validates the
		// user's credentials. Otherwise the entity definitions are fetched from the server, the secure default, keeping the
		// domain implementation (table names, queries) off the client, that request establishing the connection.
		this.entities = builder.domain == null ? initializeEntities() : builder.domain.entities();
	}

	@Override
	public final Entities entities() {
		return entities;
	}

	@Override
	public final User user() {
		return user;
	}

	@Override
	public final UUID id() {
		return id;
	}

	@Override
	public final String clientType() {
		return clientType;
	}

	@Override
	public final boolean connected() {
		synchronized (transport) {
			return !closed;
		}
	}

	@Override
	public final void close() {
		synchronized (transport) {
			try {
				//a connection the server has never answered has no session there to end; after a request it left unanswered
				//the close would wait as long, and on an interrupted thread, a cancel, it would wait on the server: no request
				//is sent then, the session left to the server's idle timeout
				if (answered && !outOfReach && !Thread.currentThread().isInterrupted()) {
					throwIfError(execute(createRequest("close")));
				}
				closed = true;
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public final void startTransaction() {
		synchronized (transport) {
			try {
				throwIfError(execute(createRequest("startTransaction")));
				transactionOpen = true;
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public final void rollbackTransaction() {
		synchronized (transport) {
			try {
				throwIfError(execute(createRequest("rollbackTransaction")));
				transactionOpen = false;
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public final void commitTransaction() {
		synchronized (transport) {
			try {
				throwIfError(execute(createRequest("commitTransaction")));
				transactionOpen = false;
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public final Entity select(Entity.Key key) {
		return selectSingle(key(key));
	}

	@Override
	public final Entity selectSingle(Condition condition) {
		return selectSingle(Select.where(condition).build());
	}

	@Override
	public final Entity selectSingle(Select select) {
		List<Entity> selected = select(select);
		if (selected.isEmpty()) {
			throw new EntityNotFoundException();
		}
		if (selected.size() > 1) {
			throw new MultipleEntitiesFoundException();
		}

		return selected.get(0);
	}

	@Override
	public final List<Entity> select(Condition condition) {
		return select(Select.where(condition).build());
	}

	@Override
	public final QueryCache cacheQueries() {
		synchronized (transport) {
			if (queryCache != null) {
				throw new IllegalStateException("A query cache is already active on this connection");
			}

			return queryCache = new HttpQueryCache();
		}
	}

	/**
	 * For use by {@link #select(Select)} implementations, must be called while holding the transport lock.
	 * @param select the select
	 * @return the cached result or null if absent, no cache is active or the select is for update
	 */
	protected final @Nullable List<Entity> cachedResult(Select select) {
		HttpQueryCache cache = queryCache;
		if (cache != null && !select.forUpdate().isPresent()) {
			return cache.cached.get(select);
		}

		return null;
	}

	/**
	 * For use by {@link #select(Select)} implementations, must be called while holding the transport lock.
	 * @param select the select
	 * @param result the result to cache
	 * @return the cached (immutable) result if it was cached, otherwise the given result
	 */
	protected final List<Entity> cacheResult(Select select, List<Entity> result) {
		HttpQueryCache cache = queryCache;
		if (cache != null && !select.forUpdate().isPresent()) {
			//the cached result is shared by every hit, immutable entities in an unmodifiable
			//list keep a single caller from modifying what the next one receives
			List<Entity> cached = immutable(result);
			cache.cached.put(select, cached);

			return cached;
		}

		return result;
	}

	private static List<Entity> immutable(List<Entity> entities) {
		return entities.stream()
						.map(Entity::immutable)
						.collect(toUnmodifiableList());
	}

	@Override
	public final Entity.Key insert(Entity entity) {
		return insert(singletonList(entity)).iterator().next();
	}

	@Override
	public final Entity insertSelect(Entity entity) {
		return insertSelect(singletonList(entity)).iterator().next();
	}

	@Override
	public final void update(Entity entity) {
		update(singletonList(requireNonNull(entity)));
	}

	@Override
	public final Entity updateSelect(Entity entity) {
		return updateSelect(singletonList(entity)).iterator().next();
	}

	@Override
	public final void delete(Entity.Key entityKey) {
		delete(singletonList(entityKey));
	}

	@Override
	public final <C extends EntityConnection, P extends @Nullable Object, R extends @Nullable Object> R execute(FunctionType<C, @Nullable P, R> functionType) {
		return execute(functionType, null);
	}

	@Override
	public <C extends EntityConnection, P extends @Nullable Object, R extends @Nullable Object> R execute(FunctionType<C, P, R> functionType, P parameter) {
		requireNonNull(functionType);
		synchronized (transport) {
			try {
				return handleResponse(execute(createRequest("function", serialized(asList(functionType, parameter)))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public final <C extends EntityConnection, P extends @Nullable Object> void execute(ProcedureType<C, @Nullable P> procedureType) {
		execute(procedureType, null);
	}

	@Override
	public <C extends EntityConnection, P extends @Nullable Object> void execute(ProcedureType<C, P> procedureType, P parameter) {
		requireNonNull(procedureType);
		synchronized (transport) {
			try {
				handleResponse(execute(createRequest("procedure", serialized(asList(procedureType, parameter)))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public <P extends @Nullable Object, R> R report(ReportType<P, R> reportType, P parameter) {
		requireNonNull(reportType);
		synchronized (transport) {
			try {
				return handleResponse(execute(createRequest("report", serialized(asList(reportType, parameter)))));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	@Override
	public EntityResultIterator iterator(Condition condition) {
		throw new UnsupportedOperationException(ITERATOR_ERROR_MESSAGE);
	}

	@Override
	public EntityResultIterator iterator(Select select) {
		throw new UnsupportedOperationException(ITERATOR_ERROR_MESSAGE);
	}

	private Entities initializeEntities() {
		synchronized (transport) {
			try {
				return handleResponse(execute(createRequest("entities")));
			}
			catch (Exception exception) {
				throw handleException(exception);
			}
		}
	}

	/**
	 * Must be called while holding the transport lock.
	 * @param request the request
	 * @return the response
	 * @throws IOException in case of an exception
	 */
	protected final HttpTransport.Response execute(Request request) throws IOException {
		String[] requestHeaders = copyOf(headers, headers.length + 2);
		requestHeaders[headers.length] = TRANSACTION_OPEN;
		requestHeaders[headers.length + 1] = String.valueOf(transactionOpen);
		HttpTransport.Response response = transport.post(request.url, requestHeaders, request.body);
		answered = true;
		outOfReach = false;

		return response;
	}

	protected final Request createRequest(String path) {
		return new Request(baseurl + path, null);
	}

	protected final Request createRequest(String path, HttpTransport.Body body) {
		return new Request(baseurl + path, body);
	}

	/**
	 * @param value the value
	 * @return a body writing the value serialized, as {@link is.codion.common.utilities.Serializer#serialize(Object)} does
	 */
	protected static HttpTransport.Body serialized(Object value) {
		requireNonNull(value);

		return output -> {
			ObjectOutputStream stream = new ObjectOutputStream(output);
			stream.writeObject(value);
			stream.flush();
		};
	}

	// The response's value, deserialized as it is read, the response closed
	protected final <T> T handleResponse(HttpTransport.Response response) throws Exception {
		try (HttpTransport.Response closed = response) {
			requireOk(closed);

			return deserialize(closed.body());
		}
	}

	// The response closed, throwing the exception it describes, should it describe one
	protected final void throwIfError(HttpTransport.Response response) throws Exception {
		try (HttpTransport.Response closed = response) {
			requireOk(closed);
		}
	}

	// Throws the exception the response describes, should it describe one, leaving it open, for the caller to read
	protected final void requireOk(HttpTransport.Response response) throws Exception {
		if (response.statusCode() != HTTP_STATUS_OK) {
			throw new ServerFailure(decodeError(response));
		}
	}

	/**
	 * @param input the serialized value, empty for null, see {@link is.codion.common.utilities.Serializer#serialize(Object)}
	 * @return the value, deserialized as it is read
	 */
	protected static <T> @Nullable T deserialize(InputStream input) throws IOException, ClassNotFoundException {
		PushbackInputStream stream = new PushbackInputStream(input);
		int first = stream.read();
		if (first == -1) {
			return null;
		}
		stream.unread(first);

		return (T) new ObjectInputStream(stream).readObject();
	}

	/**
	 * @param input the input, an error's body, small
	 * @return all its bytes, read by hand, InputStream.readAllBytes() being API 33+ on Android
	 */
	protected static byte[] bytes(InputStream input) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		byte[] buffer = new byte[8192];
		int read;
		while ((read = input.read(buffer)) != -1) {
			bytes.write(buffer, 0, read);
		}

		return bytes.toByteArray();
	}

	/**
	 * @param statusCode the status of an error response without a body
	 * @return the exception it describes: a 401 an authentication failure, the only failure the server answers with one,
	 * its body dropped by {@link java.net.HttpURLConnection}, which does so for a request it streams; any other status
	 * not the server's answer, a proxy's, a 502 say
	 */
	protected static Exception bodiless(int statusCode) {
		if (statusCode == HTTP_STATUS_UNAUTHORIZED) {
			return new AuthenticationException("HTTP " + statusCode);
		}

		return new DatabaseException("HTTP " + statusCode);
	}

	/**
	 * Returns the exception the given error response describes, the wire format of an error being mode specific.
	 * <p>Note that this is called from the constructor, via {@link #initializeEntities()}, where the entities are
	 * fetched from the server, so it must not depend on subclass state; that request is the only one made before
	 * the subclass is initialized.
	 * @param response the error response, its status being something other than 200
	 * @return the exception to throw
	 * @throws IOException in case the response can not be read, a timeout or an interrupt say, not the server's failure
	 */
	protected abstract Exception decodeError(HttpTransport.Response response) throws IOException;

	// The exception the server answered a request with, decoded, see throwIfError(), which handleException() unwraps,
	// without a stack trace of its own
	private static final class ServerFailure extends Exception {

		@Serial
		private static final long serialVersionUID = 1;

		private final Exception failure;

		private ServerFailure(Exception failure) {
			super(failure.getMessage(), failure, false, false);
			this.failure = failure;
		}
	}

	/**
	 * A http request: a url and an optional body.
	 */
	protected static final class Request {

		private final String url;
		private final HttpTransport.@Nullable Body body;

		private Request(String url, HttpTransport.@Nullable Body body) {
			this.url = url;
			this.body = body;
		}
	}

	protected final RuntimeException handleException(Exception exception) {
		if (exception instanceof ServerFailure) {
			// the server's, logged there, where it failed, at the level of what failed: a database refusing a write is
			// an outcome, not a fault
			Exception failure = ((ServerFailure) exception).failure;
			LOG.debug(failure.getMessage(), failure);

			return Exceptions.runtime(failure);
		}
		if (interrupted(exception)) {
			// a request cancelled rather than failed, not logged, the thread's interrupt status kept for the caller
			Thread.currentThread().interrupt();
		}
		else if (unanswered(exception)) {
			// an outcome rather than a fault, a device out of coverage for example, the local connection logging a timeout
			// at WARN as well; the exception named, the JDK's ConnectException having no message
			LOG.warn("No answer from {}: {}", baseurl, exception.toString());
			outOfReach = true;
		}
		else {
			LOG.error(exception.getMessage(), exception);
		}

		return Exceptions.runtime(exception);
	}

	// The server not reachable, or not answering in time: refused, not routing, an unknown host, a timeout, connecting
	// or waiting for the response, its causes searched as well, a parser wrapping a timeout reading the response
	static boolean unanswered(Exception exception) {
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			if (cause instanceof ConnectException || cause instanceof NoRouteToHostException ||
							cause instanceof UnknownHostException || cause instanceof SocketTimeoutException) {
				return true;
			}
		}

		return false;
	}

	// An interrupt, which a transport reports as an InterruptedIOException, a SocketTimeoutException extending it being a
	// failure, or, reading the response, the JDK's as an IOException caused by the InterruptedException, which a parser
	// wraps in turn, so the causes are searched as well
	static boolean interrupted(Exception exception) {
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			if (cause instanceof InterruptedException ||
							(cause instanceof InterruptedIOException && !(cause instanceof SocketTimeoutException))) {
				return true;
			}
		}

		return false;
	}

	private static String createBaseUrl(DefaultBuilder builder, String path) {
		return (builder.https ? HTTPS : HTTP) + requireNonNull(builder.hostname, "hostname must be specified") + ":" + (builder.https ? builder.securePort : builder.port) + path;
	}

	private static String[] initializeHeaders(DefaultBuilder builder, User user) {
		List<String> headerList = new ArrayList<>(asList(
						DOMAIN_TYPE, requireNonNull(builder.domainType, "domainType must be specified").name(),
						CLIENT_TYPE, requireNonNull(builder.clientType, "clientType must be specified"),
						CONNECTION_ID, requireNonNull(builder.connectionId, "connectionId must be specified").toString(),
						CLIENT_LOCALE, Locale.getDefault().toLanguageTag(),
						CLIENT_TIME_ZONE, ZoneId.systemDefault().getId(),
						AUTHORIZATION, createAuthorizationHeader(user)
		));
		if (builder.clientVersion != null) {
			headerList.add(CLIENT_VERSION);
			headerList.add(builder.clientVersion.toString());
		}

		return headerList.toArray(new String[0]);
	}

	private static String createAuthorizationHeader(User user) {
		return BASIC + Base64.getEncoder().encodeToString((user.username() + ":" + String.valueOf(user.password())).getBytes());
	}

	private final class HttpQueryCache implements QueryCache {

		private final Map<Select, List<Entity>> cached = new HashMap<>();

		@Override
		public void close() {
			synchronized (transport) {
				cached.clear();
				if (queryCache == this) {
					queryCache = null;
				}
			}
		}
	}

	/**
	 * Builds a raw {@link HttpEntityConnection}, one which does not manage itself,
	 * see {@link HttpEntityConnection#builder()}.
	 */
	static final class DefaultBuilder {

		private DomainType domainType;
		private Domain domain;
		private String hostname = HOSTNAME.get();
		private int port = PORT.getOrThrow();
		private int securePort = SECURE_PORT.getOrThrow();
		private boolean https = SECURE.getOrThrow();
		private boolean json = JSON.getOrThrow();
		private int socketTimeout = SOCKET_TIMEOUT.getOrThrow();
		private int connectTimeout = CONNECT_TIMEOUT.getOrThrow();
		private User user;
		private String clientType;
		private UUID connectionId;
		private @Nullable Version clientVersion;

		DefaultBuilder domain(DomainType domainType) {
			this.domainType = requireNonNull(domainType);
			return this;
		}

		DefaultBuilder domain(Domain domain) {
			this.domain = requireNonNull(domain);
			return domain(domain.type());
		}

		DefaultBuilder hostname(String hostname) {
			this.hostname = requireNonNull(hostname);
			return this;
		}

		DefaultBuilder port(int port) {
			this.port = port;
			return this;
		}

		DefaultBuilder securePort(int securePort) {
			this.securePort = securePort;
			return this;
		}

		DefaultBuilder https(boolean https) {
			this.https = https;
			return this;
		}

		DefaultBuilder json(boolean json) {
			this.json = json;
			return this;
		}

		DefaultBuilder socketTimeout(int socketTimeout) {
			this.socketTimeout = socketTimeout;
			return this;
		}

		DefaultBuilder connectTimeout(int connectTimeout) {
			this.connectTimeout = connectTimeout;
			return this;
		}

		DefaultBuilder user(User user) {
			this.user = requireNonNull(user);
			return this;
		}

		DefaultBuilder clientType(String clientType) {
			this.clientType = requireNonNull(clientType);
			return this;
		}

		DefaultBuilder connectionId(UUID connectionId) {
			this.connectionId = requireNonNull(connectionId);
			return this;
		}

		DefaultBuilder clientVersion(@Nullable Version clientVersion) {
			this.clientVersion = clientVersion;
			return this;
		}

		HttpEntityConnection build() {
			return json ? new JsonHttpEntityConnection(this) : new DefaultHttpEntityConnection(this);
		}
	}
}
