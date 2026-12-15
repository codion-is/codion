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
package is.codion.framework.db.rmi;

import is.codion.common.db.exception.AuthenticationException;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.rmi.client.Clients;
import is.codion.common.rmi.client.ConnectionRequest;
import is.codion.common.rmi.server.Server;
import is.codion.common.rmi.server.ServerAdmin;
import is.codion.common.rmi.server.exception.ServerAuthenticationException;
import is.codion.common.rmi.server.exception.ServerException;
import is.codion.common.utilities.exceptions.Exceptions;
import is.codion.framework.db.AbstractEntityConnection;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityResultIterator;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.condition.Condition;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Serial;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.rmi.ConnectException;
import java.rmi.NoSuchObjectException;
import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.UnmarshalException;
import java.rmi.registry.LocateRegistry;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static is.codion.framework.db.EntityConnection.Select.where;
import static is.codion.framework.domain.entity.condition.Condition.key;
import static java.lang.reflect.InvocationHandler.invokeDefault;
import static java.util.Collections.singletonList;
import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toList;

/**
 * A self-managing {@link RemoteEntityConnection}, connecting on demand and reconnecting
 * when the underlying connection has gone bad.
 * @see RemoteEntityConnection#builder()
 */
final class ManagedRemoteEntityConnection extends AbstractEntityConnection
				implements RemoteEntityConnection {

	private static final Logger LOG = LoggerFactory.getLogger(ManagedRemoteEntityConnection.class);

	//volatile since these are written during connect(), under the base class lock, but read
	//by close(EntityConnection) and description(), which are not synchronized against it
	private volatile @Nullable Server<ServerEntityConnection, ServerAdmin> server;
	private volatile @Nullable String serverName;

	private final Lock lock = new Lock() {};

	//the connection holding this client's session on the server, guarded by the lock
	private @Nullable EntityConnection current;

	private final String hostname;
	private final int port;
	private final int registryPort;
	private final String namePrefix;

	ManagedRemoteEntityConnection(DefaultRemoteEntityConnectionBuilder builder) {
		super(builder);
		this.hostname = requireNonNull(builder.hostname, "hostname must be specified");
		this.port = builder.port;
		this.registryPort = builder.registryPort;
		this.namePrefix = builder.namePrefix;
	}

	/**
	 * @return a string describing the server connection
	 */
	@Override
	public Optional<String> description() {
		String serverName = this.serverName;

		return Optional.of(DESCRIPTION.optional()
						.orElse(serverName == null ? hostname : serverName + "@" + hostname));
	}

	@Override
	protected EntityConnection connect() {
		//a truststore which can not be read fails here, with the reason, rather than in the socket factory,
		//the server then being reported as unreachable
		Clients.sslContext();
		synchronized (lock) {
			//the server hands the session it holds for an id back to a client connecting with it, exempt from its
			//connection limit, so the session of a connection being replaced is not ended first, which would leave
			//its place for another client to take. AbstractEntityConnection rolls back a transaction left open in it
			try {
				LOG.debug("Initializing connection for {}", user());
				EntityConnection connection = (EntityConnection) Proxy.newProxyInstance(EntityConnection.class.getClassLoader(),
								new Class[] {EntityConnection.class}, new ServerEntityConnectionHandler(
												server().connect(ConnectionRequest.builder()
																.user(user())
																.clientType(clientType())
																.connectionId(id())
																.version(clientVersion().orElse(null))
																.parameter(ServerEntityConnection.REMOTE_CLIENT_DOMAIN_TYPE, domainType().name())
																.build())));
				current = connection;

				return connection;
			}
			catch (ServerAuthenticationException e) {
				throw authenticationException(e);
			}
			catch (ServerException e) {
				//any other refusal, a server not accepting more connections or shutting down, as the http connections
				//throw it, rather than the server's checked exception
				throw new DatabaseException(e.getMessage());
			}
			catch (Exception e) {
				throw Exceptions.runtime(e);
			}
		}
	}

	/**
	 * Disconnects from the server, ending this client's session there, should the given connection hold the session,
	 * the server knowing a client by its id alone. A connection which has been replaced does not, the server having
	 * handed the session to its replacement, and disconnecting would end the session of its replacement.
	 * @param connection the connection to close
	 */
	@Override
	protected void close(EntityConnection connection) {
		synchronized (lock) {
			if (connection == current) {
				current = null;
				try {
					server.disconnect(id());
				}
				catch (RemoteException e) {
					throw new RuntimeException(e);
				}
			}
		}
	}

	/**
	 * False, a validity check being a round trip, the connection re-established once an operation fails for it having
	 * gone bad instead, see {@link #retryable(RuntimeException)}.
	 * @return false
	 */
	@Override
	protected boolean validates() {
		return false;
	}

	/**
	 * @param exception the exception an operation failed with
	 * @return true if this connection's remote call failed for the server no longer knowing the connection, restarted or
	 * having ended its session, or for the server not being reachable, the call never having run
	 */
	@Override
	protected boolean retryable(RuntimeException exception) {
		return exception instanceof RemoteCallFailed && ((RemoteCallFailed) exception).gone();
	}

	// A remote call failing for the server no longer having the connection's object, or no connection to the server
	// being made, the call never having run
	private static boolean gone(@Nullable Throwable exception) {
		return exception instanceof NoSuchObjectException || exception instanceof ConnectException;
	}

	// A refused login as the http connections throw it, the AuthenticationException the database refused it with, or
	// one with the message of an authenticator's refusal, rather than the server's checked ServerAuthenticationException
	private static AuthenticationException authenticationException(ServerAuthenticationException exception) {
		return exception.getCause() instanceof AuthenticationException ?
						(AuthenticationException) exception.getCause() :
						new AuthenticationException(exception.getMessage());
	}

	/**
	 * @return connects to and returns the Server instance
	 * @throws java.rmi.NotBoundException if no server is reachable or if the servers found are not using the specified port
	 * @throws java.rmi.RemoteException in case of remote exceptions
	 */
	private Server<ServerEntityConnection, ServerAdmin> server() throws RemoteException, NotBoundException {
		boolean unreachable = false;
		try {
			if (server != null) {
				server.connectionsAvailable();
			}//just to check the connection
		}
		catch (RemoteException e) {
			LOG.info("{} was unreachable, {} - {} reconnecting...", serverName, user(), id());
			unreachable = true;
		}
		if (server == null) {
			connectToServer();
			LOG.info("Connection: {}, {} connected to server: {}", user(), id(), serverName);
		}
		else if (unreachable) {
			//if server is not reachable, try to reconnect once and return
			reconnectToServer();
			LOG.info("Connection: {}, {} connected to server: {}", user(), id(), serverName);
		}

		return this.server;
	}

	/**
	 * A server holding this client's live session accepts it back even when full, since existing
	 * connections are exempt from the connection limit. Server discovery filters out servers with no
	 * connections available, hiding exactly that server, so look it up by name and let connect() decide.
	 */
	private void reconnectToServer() throws RemoteException, NotBoundException {
		if (serverName != null) {
			try {
				Server<ServerEntityConnection, ServerAdmin> namedServer = (Server<ServerEntityConnection, ServerAdmin>)
								LocateRegistry.getRegistry(hostname, registryPort).lookup(serverName);
				namedServer.information();//just to check the connection
				server = namedServer;

				return;
			}
			catch (Exception e) {
				LOG.info("Unable to reconnect to {} by name, searching for a server", serverName, e);
			}
		}
		connectToServer();
	}

	private void connectToServer() throws RemoteException, NotBoundException {
		server = Server.Locator.builder()
						.hostname(hostname)
						.namePrefix(namePrefix)
						.registryPort(registryPort)
						.port(port)
						.locate();
		serverName = server.information().name();
	}

	private static final class ServerEntityConnectionHandler implements InvocationHandler {

		private static final String CONNECTED = "connected";
		private static final String ENTITIES = "entities";
		private static final String ITERATOR = "iterator";
		private static final String CACHE_QUERIES = "cacheQueries";
		private static final String SELECT = "select";
		private static final String SELECT_SINGLE = "selectSingle";

		private final Map<Method, Method> methodCache = new HashMap<>();
		private final ServerEntityConnection serverConnection;

		private @Nullable Entities entities;
		private @Nullable ProxyQueryCache queryCache;

		private ServerEntityConnectionHandler(ServerEntityConnection serverConnection) {
			this.serverConnection = serverConnection;
		}

		@Override
		public synchronized Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
			try {
				return handle(proxy, method, args);
			}
			catch (RemoteException e) {
				//checked, and declared by no EntityConnection method, so the proxy would throw it
				//wrapped in an UndeclaredThrowableException, which has no message
				throw remoteCallFailed(e);
			}
		}

		private Object handle(Object proxy, Method method, Object[] args) throws Throwable {
			String methodName = method.getName();
			if (methodName.equals(CONNECTED)) {
				return connected();
			}
			if (methodName.equals(ENTITIES)) {
				return entities();
			}
			if (methodName.equals(CACHE_QUERIES)) {
				return cacheQueries();
			}
			if (method.isDefault()) {
				return invokeDefault(proxy, method, args);
			}
			Select cacheKey = cacheKey(methodName, args);
			boolean singleResult = cacheKey != null && singleResult(methodName, args);
			Object cached = cachedResult(cacheKey, singleResult);
			if (cached != null) {
				//served without a round-trip to the server
				return cached;
			}

			Object result = invokeRemote(method, args);
			if (methodName.equals(ITERATOR)) {
				return new ServerEntityResultIteratorWrapper((ServerEntityResultIterator) result);
			}
			if (cacheKey != null) {
				return cacheResult(cacheKey, singleResult, result);
			}

			return result;
		}

		/**
		 * @return the cached result for the given invocation, or null if it must be forwarded to the server,
		 * there being no query cache, no cached result, or a single result requested but not exactly one cached
		 */
		private @Nullable Object cachedResult(@Nullable Select cacheKey, boolean singleResult) {
			if (cacheKey == null) {
				return null;
			}
			List<Entity> cached = queryCache.cached.get(cacheKey);
			if (cached == null) {
				return null;
			}
			if (!singleResult) {
				return cached;
			}
			if (cached.size() == 1) {
				return cached.get(0);
			}
			//zero or multiple rows cached, forward and let the server throw
			//EntityNotFoundException/MultipleEntitiesFoundException with its own messages
			return null;
		}

		private Object cacheResult(Select cacheKey, boolean singleResult, Object result) {
			//the cached result is shared by every hit, immutable entities in an unmodifiable
			//list keep a single caller from modifying what the next one receives
			if (singleResult) {
				Entity entity = ((Entity) result).immutable();
				queryCache.cached.put(cacheKey, singletonList(entity));

				return entity;
			}
			List<Entity> cached = immutable((List<Entity>) result);
			queryCache.cached.put(cacheKey, cached);

			return cached;
		}

		private Object invokeRemote(Method method, Object[] args) throws Throwable {
			Method remoteMethod = methodCache.computeIfAbsent(method, ServerEntityConnectionHandler::remoteMethod);
			try {
				return remoteMethod.invoke(serverConnection, args);
			}
			catch (InvocationTargetException e) {
				Throwable cause = e.getCause();
				if (!(cause instanceof RemoteException)) {
					// the server's, logged there, where it failed, at the level of what failed: a database refusing a write
					// is an outcome, not a fault
					LOG.debug(cause.getMessage(), cause);
				}
				else if (!gone(cause)) {
					// a connection gone is retried on a new one, see retryable()
					LOG.error(cause.getMessage(), cause);
				}
				throw cause instanceof Exception ? (Exception) cause : e;
			}
			catch (Exception e) {
				LOG.error(e.getMessage(), e);
				throw e;
			}
		}

		private QueryCache cacheQueries() {
			if (queryCache != null) {
				throw new IllegalStateException("A query cache is already active on this connection");
			}

			return queryCache = new ProxyQueryCache();
		}

		/**
		 * @return the cache key for the given invocation or null if it is not a cacheable select
		 * or no query cache is active
		 */
		private @Nullable Select cacheKey(String methodName, Object @Nullable [] args) {
			if (queryCache == null || args == null || args.length != 1
							|| (!methodName.equals(SELECT) && !methodName.equals(SELECT_SINGLE))) {
				return null;
			}
			Select select = null;
			if (args[0] instanceof Select) {
				select = (Select) args[0];
			}
			else if (args[0] instanceof Condition) {
				select = where((Condition) args[0]).build();
			}
			else if (args[0] instanceof Entity.Key) {
				//select(Key) is selectSingle(key(key)) in the local and http tiers, share their cache key
				select = where(key((Entity.Key) args[0])).build();
			}

			return select == null || select.forUpdate().isPresent() ? null : select;
		}

		/**
		 * @return true if the given invocation returns a single Entity rather than a List
		 */
		private static boolean singleResult(String methodName, Object[] args) {
			return methodName.equals(SELECT_SINGLE) || args[0] instanceof Entity.Key;
		}

		private static List<Entity> immutable(List<Entity> entities) {
			return unmodifiableList(entities.stream()
							.map(Entity::immutable)
							.collect(toList()));
		}

		private final class ProxyQueryCache implements QueryCache {

			private final Map<Select, List<Entity>> cached = new HashMap<>();

			@Override
			public void close() {
				synchronized (ServerEntityConnectionHandler.this) {
					cached.clear();
					if (queryCache == this) {
						queryCache = null;
					}
				}
			}
		}

		private Object connected() throws RemoteException {
			try {
				return serverConnection.connected();
			}
			catch (RemoteException e) {
				if (gone(e)) {
					return false;
				}
				throw e;
			}
		}

		private Entities entities() throws RemoteException {
			if (entities == null) {
				entities = serverConnection.entities();
			}

			return entities;
		}

		private static DatabaseException remoteCallFailed(RemoteException exception) {
			return new RemoteCallFailed(failed("Remote call failed", exception), exception);
		}

		private static Method remoteMethod(Method method) {
			try {
				return ServerEntityConnection.class.getMethod(method.getName(), method.getParameterTypes());
			}
			catch (NoSuchMethodException e) {
				throw new RuntimeException(e);
			}
		}
	}

	private static final class ServerEntityResultIteratorWrapper implements EntityResultIterator {

		private final ServerEntityResultIterator iterator;

		private ServerEntityResultIteratorWrapper(ServerEntityResultIterator iterator) {
			this.iterator = iterator;
		}

		@Override
		public boolean hasNext() {
			try {
				return iterator.hasNext();
			}
			catch (RemoteException e) {
				throw iteratorCallFailed(e);
			}
		}

		@Override
		public Entity next() {
			try {
				return iterator.next();
			}
			catch (RemoteException e) {
				throw iteratorCallFailed(e);
			}
		}

		@Override
		public void close() {
			try {
				iterator.close();
			}
			catch (RemoteException e) {
				LOG.error(e.getMessage(), e);
			}
		}

		private static DatabaseException iteratorCallFailed(RemoteException exception) {
			LOG.error(exception.getMessage(), exception);
			DatabaseException databaseException = new DatabaseException(failed("Remote iterator call failed", exception));
			//DatabaseException only chains a SQLException cause, without this the client side trace dead-ends here
			databaseException.initCause(exception);

			return databaseException;
		}
	}

	/**
	 * An answer which can not be read, a class it holds not on the classpath for example, is the server having answered,
	 * not the call failing, so its reason goes in the message, which is what an exception dialog shows, the rest of the
	 * chain behind its details.
	 */
	private static String failed(String message, RemoteException exception) {
		if (exception instanceof UnmarshalException && exception.getCause() != null) {
			String reason = exception.getCause().getMessage();
			if (reason != null) {
				return message + ", its result could not be read: " + reason;
			}
		}

		return message;
	}

	/**
	 * A remote call of this connection failing, told from an exception the server answered with, which may be the same, a
	 * server calling another through a connection of its own, the flag transient, false where it arrived from a server.
	 */
	static final class RemoteCallFailed extends DatabaseException {

		@Serial
		private static final long serialVersionUID = 1;

		// not final, which would make it a constant, true after deserialization as well
		private transient boolean own = true;

		RemoteCallFailed(String message, RemoteException cause) {
			super(message);
			//DatabaseException only chains a SQLException cause, without this the client side trace dead-ends here
			initCause(cause);
		}

		/**
		 * @return true if this connection's call failed for the server no longer knowing the connection, or not being
		 * reachable, the call never having run
		 */
		boolean gone() {
			return own && ManagedRemoteEntityConnection.gone(getCause());
		}
	}

	private interface Lock {}
}
