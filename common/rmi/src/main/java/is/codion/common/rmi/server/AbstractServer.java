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
 * Copyright (c) 2010 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.rmi.server;

import is.codion.common.reactive.event.Event;
import is.codion.common.rmi.client.ConnectionRequest;
import is.codion.common.rmi.server.exception.ConnectionNotAvailableException;
import is.codion.common.rmi.server.exception.LoginException;
import is.codion.common.rmi.server.exception.ServerAuthenticationException;
import is.codion.common.utilities.exceptions.Exceptions;
import is.codion.common.utilities.scheduler.TaskScheduler;
import is.codion.common.utilities.user.User;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ObjectInputFilter;
import java.rmi.NoSuchObjectException;
import java.rmi.Remote;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.RemoteServer;
import java.rmi.server.ServerNotActiveException;
import java.rmi.server.UnicastRemoteObject;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static java.lang.Runtime.getRuntime;
import static java.lang.System.currentTimeMillis;
import static java.util.Arrays.asList;
import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;
import static java.util.concurrent.Executors.newSingleThreadExecutor;
import static java.util.stream.Collectors.*;

/**
 * A base Server implementation, constructed and then {@link #start() started}.
 * @param <T> the type of remote interface served by this server
 * @param <A> the type of the admin interface this server provides
 */
public abstract class AbstractServer<T extends Remote, A extends ServerAdmin> implements Server<T, A> {

	private static final Logger LOG = LoggerFactory.getLogger(AbstractServer.class);

	private final Map<UUID, SessionConnection<T>> connections = new ConcurrentHashMap<>();
	private final Map<String, Authenticator> authenticators = new HashMap<>();
	private final Collection<Authenticator> sharedAuthenticators = new ArrayList<>();
	private final List<AuxiliaryServer> auxiliaryServers = new ArrayList<>();
	private final TaskScheduler connectionMaintenanceScheduler;
	private final Thread shutdownHook;

	private final ServerConfiguration configuration;
	private final boolean exported;
	private final ServerInformation serverInformation;
	private final Event shutdownEvent = Event.event();
	private final AtomicBoolean started = new AtomicBoolean();
	private final AtomicBoolean shuttingDown = new AtomicBoolean();
	private final Lock creating = new Lock() {};
	private volatile int connectionLimit = -1;
	private volatile long lastMaintenance;

	private @Nullable Registry registry;
	private @Nullable A admin;

	/**
	 * Instantiates a new AbstractServer, which publishes nothing until {@link #start() started}.
	 * @param configuration the configuration
	 */
	protected AbstractServer(ServerConfiguration configuration) {
		this.configuration = requireNonNull(configuration);
		//the server object is exported for RMI data connections or for the admin/monitor interface (which the
		//monitor reaches through the registry-bound server); when neither is enabled no RMI object is exported at all
		this.exported = configuration.rmi() || configuration.adminPort() > 0;
		this.serverInformation = new DefaultServerInformation(UUID.randomUUID(),
						configuration.serverName(), configuration.port(), ZonedDateTime.now());
		this.connectionMaintenanceScheduler = TaskScheduler.builder()
						.task(new MaintenanceTask())
						.interval(configuration.connectionMaintenanceInterval(), TimeUnit.MILLISECONDS)
						.initialDelay(configuration.connectionMaintenanceInterval())
						.name("Connection maintenance")
						.onException((scheduler, exception) -> LOG.error("Exception while maintaining connections", exception))
						.build();
		connectionLimit(configuration.connectionLimit());
		this.shutdownHook = new Thread(this::shutdown);
		try {
			configureObjectInputFilter(configuration);
			loadAuthenticators(configuration.authenticators());
			if (!configuration.authenticatorExemptions().isEmpty()) {
				LOG.info("Client types exempt from authentication by an authenticator: {}", configuration.authenticatorExemptions());
			}
		}
		catch (Throwable exception) {
			throw logShutdownAndReturn(new RuntimeException(exception));
		}
	}

	/**
	 * @return a map containing the current connections
	 */
	public final Map<RemoteSession, T> connections() {
		return connections.values().stream().collect(toMap(SessionConnection::session, SessionConnection::connection));
	}

	/**
	 * @param connectionId the connection id
	 * @return the connection with the given id
	 * @throws IllegalArgumentException in case no such connection exists
	 */
	public final T connection(UUID connectionId) {
		SessionConnection<T> sessionConnection = connections.get(requireNonNull(connectionId));
		if (sessionConnection != null) {
			return sessionConnection.connection();
		}

		throw new IllegalArgumentException("Connection not found: " + connectionId);
	}

	/**
	 * @return the current number of connections
	 */
	public final int connectionCount() {
		return connections.size();
	}

	/**
	 * @return the maximum number of concurrent connections accepted by this server,
	 * a negative number means no limit while 0 means the server is closed.
	 */
	public final int connectionLimit() {
		return connectionLimit;
	}

	/**
	 * @param connectionLimit the maximum number of concurrent connections accepted by this server,
	 * a negative number means no limit while 0 means the server is closed.
	 */
	public final void connectionLimit(int connectionLimit) {
		this.connectionLimit = connectionLimit;
	}

	/**
	 * @return the maintenance check interval in ms
	 */
	public final int maintenanceInterval() {
		return connectionMaintenanceScheduler.interval().getOrThrow();
	}

	/**
	 * @param maintenanceInterval the new maintenance interval in ms
	 */
	public final void maintenanceInterval(int maintenanceInterval) {
		connectionMaintenanceScheduler.interval().set(maintenanceInterval);
	}

	@Override
	public final ServerInformation information() {
		return serverInformation;
	}

	@Override
	public final boolean connectionsAvailable() {
		return !maximumNumberOfConnectionsReached();
	}

	@Override
	public final T connect(ConnectionRequest connectionRequest) throws RemoteException, ConnectionNotAvailableException, LoginException {
		if (shuttingDown.get()) {
			//a server shutting down is one not accepting more connections, not a login failing
			throw new ConnectionNotAvailableException();
		}
		//with RMI disabled the server may still be exported for the admin interface, but it hands out no
		//data connections over RMI; an in-process (HTTP auxiliary server) call has no active RMI client host
		if (!configuration.rmi() && remoteCall()) {
			throw new LoginException("RMI connections are disabled on this server, use an HTTP connection");
		}
		requireNonNull(connectionRequest);
		requireNonNull(connectionRequest.user(), "user must be specified");
		requireNonNull(connectionRequest.connectionId(), "connectionId must be specified");
		requireNonNull(connectionRequest.clientType(), "clientType must be specified");
		SessionConnection<T> sessionConnection = existingConnection(connectionRequest);
		if (sessionConnection != null) {
			return sessionConnection.connection();
		}
		//created outside the connections' monitor, which an http client takes with every request, a client in a
		//transaction otherwise waiting for a connection being created, which waits for the pooled database connection
		//that client holds, until the pool's check out timeout
		synchronized (creating) {
			//re-check within the monitor, shutdown() snapshots the connections while holding it,
			//so a connection created here can not escape the disconnect sweep
			if (shuttingDown.get()) {
				throw new ConnectionNotAvailableException();
			}
			//one created meanwhile, for a request with the same connection id
			sessionConnection = existingConnection(connectionRequest);
			if (sessionConnection != null) {
				return sessionConnection.connection();
			}
			if (maximumNumberOfConnectionsReached()) {
				LOG.warn("Maximum number of connections reached {}", connectionLimit);
				throw new ConnectionNotAvailableException();
			}
			LOG.trace("No active connection found for client {}, establishing a new connection", connectionRequest);
			sessionConnection = createConnection(connectionRequest);
			synchronized (connections) {
				connections.put(sessionConnection.session().id(), sessionConnection);
			}

			return sessionConnection.connection();
		}
	}

	@Override
	public final void disconnect(UUID connectionId) {
		requireNonNull(connectionId);
		SessionConnection<T> sessionConnection;
		//the removal and the close atomic with respect to connect(), since a connection may disconnect itself by its id
		//as it closes, as an EntityServer connection does, otherwise disconnecting a connection created meanwhile,
		//for a client reconnecting with the same id
		synchronized (connections) {
			sessionConnection = connections.remove(connectionId);
			if (sessionConnection == null) {
				return;
			}
			try {
				disconnect(sessionConnection.connection());
			}
			catch (Exception e) {
				LOG.debug("Error while disconnecting a connection: {}", connectionId, e);
			}
		}
		RemoteSession session = sessionConnection.session();
		for (Authenticator authenticator : sharedAuthenticators) {
			authenticator.logout(session);
		}
		Authenticator authenticator = authenticators.get(session.request().clientType());
		if (authenticator != null) {
			authenticator.logout(session);
		}
		LOG.debug("Session disconnected {}", session);
	}

	/**
	 * Starts this server, publishing it: exports it, when serving RMI connections or the admin interface, starts
	 * the auxiliary servers, binds it in the registry, when exported, starts the connection maintenance and
	 * registers a JVM shutdown hook.
	 * <p>Nothing is published before this is called, so a subclass is fully constructed, its own subclasses
	 * included, before a connection request can reach it. A server failing to start is shut down.
	 * @throws RemoteException in case of an exception
	 * @throws IllegalStateException in case this server has already been started or has been shut down
	 */
	public final void start() throws RemoteException {
		if (shuttingDown.get()) {
			throw new IllegalStateException("Server has been shut down: " + serverInformation.name());
		}
		if (!started.compareAndSet(false, true)) {
			throw new IllegalStateException("Server has already been started: " + serverInformation.name());
		}
		try {
			if (exported) {
				UnicastRemoteObject.exportObject(this, configuration.port(),
								configuration.rmiClientSocketFactory().orElse(null), configuration.rmiServerSocketFactory().orElse(null));
			}
			startAuxiliaryServers(configuration.auxiliaryServerFactories());
			if (exported) {
				registry().rebind(serverInformation.name(), this);
			}
			connectionMaintenanceScheduler.start();
			getRuntime().addShutdownHook(shutdownHook);
		}
		catch (Throwable exception) {
			logShutdownAndReturn(exception);
			throw exception;
		}
	}

	/**
	 * Shuts down this server, also one not started.
	 */
	public final void shutdown() {
		if (!shuttingDown.compareAndSet(false, true)) {
			return;
		}
		removeShutdownHook();
		connectionMaintenanceScheduler.stop();
		unexportSilently(exported ? asList(registry, this, admin) : asList(registry, admin));
		List<UUID> connectionIds;
		//snapshot within the monitor, a connect() in flight either completed before this
		//and is included, or observes shuttingDown and is rejected
		synchronized (creating) {
			connectionIds = new ArrayList<>(connections.keySet());
		}
		connectionIds.forEach(this::disconnect);
		sharedAuthenticators.forEach(AbstractServer::closeAuthenticator);
		authenticators.values().forEach(AbstractServer::closeAuthenticator);
		auxiliaryServers.forEach(AbstractServer::stopAuxiliaryServer);
		shutdownEvent.run();
	}

	/**
	 * @return info on all connected users
	 */
	final Collection<User> users() {
		return connections().keySet().stream()
						.map(RemoteSession::request)
						.map(ConnectionRequest::user)
						.map(User::copy)
						.map(User::clearPassword)
						.collect(toSet());
	}

	/**
	 * @return info on all sessions
	 */
	final Collection<RemoteSession> sessions() {
		return unmodifiableList(connections().keySet().stream()
						.map(RemoteSession::copy)
						.map(AbstractServer::clearPasswords)
						.collect(toList()));
	}

	/**
	 * Sets the admin instance for this server
	 * @param admin the admin instance
	 * @throws IllegalStateException in case an admin instance has already been set
	 */
	protected final void setAdmin(A admin) {
		requireNonNull(admin);
		if (this.admin != null) {
			throw new IllegalStateException("Admin has already been set for this server");
		}
		this.admin = admin;
	}

	/**
	 * @return the admin instance associated with this server
	 * @throws IllegalStateException in case no admin instance has been set
	 * @see #setAdmin(ServerAdmin)
	 */
	protected final A getAdmin() {
		if (admin == null) {
			throw new IllegalStateException("No admin instance available");
		}

		return admin;
	}

	/**
	 * @param listener a listener notified when this server is shutting down.
	 */
	protected final void addShutdownListener(Runnable listener) {
		shutdownEvent.addListener(requireNonNull(listener));
	}

	/**
	 * Establishes the actual connection.
	 * @param session the remote session
	 * @return a connection for the given session
	 * @throws RemoteException in case of an exception
	 * @throws LoginException in case of an error during the login
	 */
	protected abstract T connect(RemoteSession session) throws RemoteException, LoginException;

	/**
	 * Disconnects the given connection.
	 * @param connection the connection to disconnect
	 * @throws RemoteException in case of an exception
	 */
	protected abstract void disconnect(T connection) throws RemoteException;

	/**
	 * Maintains the given connections, that is, disconnects inactive or invalid connections, if required.
	 * @param connections all current connections
	 * @throws RemoteException in case of an exception
	 */
	protected abstract void maintainConnections(Collection<SessionConnection<T>> connections) throws RemoteException;

	/**
	 * @return the Registry instance
	 * @throws RemoteException in case of an exception
	 */
	protected final Registry registry() throws RemoteException {
		if (registry == null) {
			registry = LocateRegistry.createRegistry(configuration.registryPort());
		}

		return registry;
	}

	/**
	 * Logs the given exception and shuts down this server
	 * @param exception the exception
	 * @param <T> the exception type
	 * @return the exception
	 */
	protected final <T extends Throwable> T logShutdownAndReturn(T exception) {
		LOG.error("Exception on server startup", exception);
		shutdown();

		return exception;
	}

	/**
	 * @return an unmodifiable view of the auxiliary servers running alongside this server
	 */
	protected final Collection<AuxiliaryServer> auxiliaryServers() {
		return unmodifiableList(auxiliaryServers);
	}

	/**
	 * Validates the given user credentials.
	 * <p>Usernames are compared case-insensitively, passwords byte-exactly.
	 * @param userToCheck the credentials to check
	 * @param requiredUser the required credentials
	 * @throws ServerAuthenticationException in case either User instance is null or if the username or password do not match
	 */
	protected static void validateUserCredentials(User userToCheck, User requiredUser) throws ServerAuthenticationException {
		if (userToCheck == null || requiredUser == null
						|| !userToCheck.username().equalsIgnoreCase(requiredUser.username())
						|| !Arrays.equals(userToCheck.password(), requiredUser.password())) {
			throw new ServerAuthenticationException("Wrong username or password");
		}
	}

	long lastMaintenance() {
		return lastMaintenance;
	}

	private void removeShutdownHook() {
		// Not when running in the hook itself (JVM shutting down), removeShutdownHook would throw
		if (Thread.currentThread() != shutdownHook) {
			try {
				getRuntime().removeShutdownHook(shutdownHook);
			}
			catch (IllegalStateException e) {/* JVM already shutting down */}
		}
	}

	private boolean maximumNumberOfConnectionsReached() {
		return connectionLimit > -1 && connectionCount() >= connectionLimit;
	}

	private SessionConnection<T> createConnection(ConnectionRequest connectionRequest) throws LoginException, RemoteException {
		RemoteSession session = RemoteSession.builder()
						.request(connectionRequest)
						.clientHost(clientHost((String) connectionRequest.parameters().get(CLIENT_HOST)))
						.build();
		for (Authenticator authenticator : sharedAuthenticators) {
			session = authenticator.login(session);
		}
		Authenticator clientAuthenticator = authenticators.get(connectionRequest.clientType());
		LOG.debug("Connecting {}, authenticator {}", connectionRequest, clientAuthenticator);
		if (clientAuthenticator != null) {
			session = clientAuthenticator.login(session);
		}
		else if (sharedAuthenticators.isEmpty() && authenticatorRequired(connectionRequest.clientType())) {
			//the client type being the client's own claim, one without an authenticator would otherwise be authenticated
			//by connect() alone, whatever the authenticators of the other client types require
			LOG.warn("Client type not accepted, it has no authenticator and is not exempt: '{}', host: {}",
							connectionRequest.clientType(), session.clientHost());
			throw new ServerAuthenticationException("Client type not accepted: " + connectionRequest.clientType());
		}
		if (!session.id().equals(connectionRequest.connectionId())) {
			throw new LoginException("Authenticator returned a session for a different connection: " + session.id() +
							", expected: " + connectionRequest.connectionId());
		}
		return new SessionConnection<>(session, connect(session));
	}

	private @Nullable SessionConnection<T> existingConnection(ConnectionRequest connectionRequest) throws ServerAuthenticationException {
		synchronized (connections) {
			SessionConnection<T> sessionConnection = connections.get(connectionRequest.connectionId());
			if (sessionConnection != null) {
				validateUserCredentials(connectionRequest.user(), sessionConnection.session().request().user());
				LOG.trace("Active connection exists {}", connectionRequest);
			}

			return sessionConnection;
		}
	}

	// A server with authenticators requires a connection to pass one, unless its client type is exempt
	private boolean authenticatorRequired(String clientType) {
		return !authenticators.isEmpty() && !configuration.authenticatorExemptions().contains(clientType);
	}

	private void startAuxiliaryServers(Collection<String> auxiliaryServerFactories) {
		try {
			for (String auxiliaryServerFactory : auxiliaryServerFactories) {
				AuxiliaryServerFactory<T, A, ?> auxiliaryServerFactoryInstance = AuxiliaryServerFactory.instance(auxiliaryServerFactory);
				AuxiliaryServer auxiliaryServer = auxiliaryServerFactoryInstance.create(this);
				auxiliaryServers.add(auxiliaryServer);
				Callable<?> starter = () -> {
					startAuxiliaryServer(auxiliaryServer);
					return null;
				};
				//the executor exists only to name the starting thread, it is of no use once the server has started
				try (ExecutorService executor = newSingleThreadExecutor(new DaemonThreadFactory(auxiliaryServer.getClass().getSimpleName()))) {
					executor.submit(starter).get();
				}
			}
		}
		catch (InterruptedException e) {
			LOG.error("Interrupted during auxiliary server startup", e);
			Thread.currentThread().interrupt();
		}
		catch (Exception e) {
			LOG.error("Starting auxiliary server", e);
			throw Exceptions.runtime(e);
		}
	}

	private static RemoteSession clearPasswords(RemoteSession session) {
		session.request().user().clearPassword();
		session.databaseUser().clearPassword();

		return session;
	}

	private static void configureObjectInputFilter(ServerConfiguration configuration) {
		if (configuration.objectInputFilterFactory().isPresent()) {
			ObjectInputFilterFactory inputFilterFactory = ObjectInputFilterFactory.instance(configuration.objectInputFilterFactory().get());
			ObjectInputFilter objectInputFilter = inputFilterFactory.create();
			ObjectInputFilter.Config.setSerialFilter(objectInputFilter);
			LOG.info("ObjectInputFilter {} enabled", objectInputFilter.getClass().getName());
		}
		else if (configuration.objectInputFilterFactoryRequired()) {
			throw new IllegalStateException("An ObjectInputFilterFactory is required, but none is specified. " +
							"Either configure codion.server.objectInputFilterFactory or set " +
							"codion.server.objectInputFilterFactoryRequired=false to disable this check");
		}
		else {
			LOG.warn("No ObjectInputFilterFactory specified");
		}
	}

	private static void closeAuthenticator(Authenticator authenticator) {
		try {
			authenticator.close();
		}
		catch (Exception e) {
			LOG.error("Exception while closing authenticator {} for client type: {}",
							authenticator.getClass(), authenticator.clientType().orElse(null), e);
		}
	}

	private static void startAuxiliaryServer(AuxiliaryServer server) throws Exception {
		try {
			server.start();
			LOG.info("Auxiliary server started: {}", server);
		}
		catch (Exception e) {
			LOG.error("Starting auxiliary server", e);
			throw e;
		}
	}

	private static void stopAuxiliaryServer(AuxiliaryServer server) {
		try {
			server.stop();
			LOG.info("Auxiliary server stopped: {}", server);
		}
		catch (Exception e) {
			LOG.error("Stopping auxiliary server", e);
		}
	}

	private static void unexportSilently(List<Remote> remotes) {
		for (Remote remote : remotes) {
			if (remote != null) {
				try {
					UnicastRemoteObject.unexportObject(remote, true);
				}
				catch (NoSuchObjectException e) {
					//already unexported, nothing to do, hence 'silently'
					LOG.debug("Exception while unexporting {} on shutdown", remote, e);
				}
			}
		}
	}

	private static String clientHost(@Nullable String requestParameterHost) {
		if (requestParameterHost == null) {
			try {
				return RemoteServer.getClientHost();
			}
			catch (ServerNotActiveException ignored) {
				return RemoteSession.UNKNOWN_CLIENT_HOST;
			}
		}

		return requestParameterHost;
	}

	/**
	 * @return true if the calling thread is currently servicing a remote (RMI) method call, false for an
	 * in-process call such as one from the HTTP auxiliary server
	 */
	private static boolean remoteCall() {
		try {
			RemoteServer.getClientHost();

			return true;
		}
		catch (ServerNotActiveException e) {
			return false;
		}
	}

	private void loadAuthenticators(Collection<String> authenticatorClassNames) {
		Set<Class<?>> loaded = new HashSet<>();
		Authenticator.authenticators().forEach(authenticator -> {
			String clientType = authenticator.clientType().orElse(null);
			LOG.info("Server loading authenticator '{}' as service, {}", authenticator.getClass()
							.getName(), clientType == null ? "shared" : "clientType: '" + clientType + "'");
			addAuthenticator(authenticator);
			loaded.add(authenticator.getClass());
		});
		authenticatorClassNames.forEach(className -> {
			try {
				Class<?> authenticatorClass = Class.forName(className);
				// Skip if already loaded as a service, to avoid double registration
				if (loaded.add(authenticatorClass)) {
					Authenticator authenticator = (Authenticator) authenticatorClass.getDeclaredConstructor().newInstance();
					String clientType = authenticator.clientType().orElse(null);
					LOG.info("Server loading authenticator '{}' from classpath, {}", className,
									clientType == null ? "shared" : "clientType: '" + clientType + "'");
					addAuthenticator(authenticator);
				}
				else {
					LOG.info("Authenticator '{}' already loaded as a service, skipping", className);
				}
			}
			catch (Exception e) {
				LOG.error("Exception while instantiating authenticator: {}", className, e);
				throw Exceptions.runtime(e);
			}
		});
	}

	/**
	 * Adds a {@link Authenticator} instance to this server.
	 * If {@link Authenticator#clientType()} is empty, the authenticator
	 * is shared between all client types, otherwise it is only used for clients of the given type.
	 * @param authenticator the authenticator to add
	 * @throws IllegalStateException in case an authenticator with the same clientType has been added
	 */
	private void addAuthenticator(Authenticator authenticator) {
		requireNonNull(authenticator);
		if (authenticator.clientType().isPresent()) {
			String clientType = authenticator.clientType().get();
			if (authenticators.containsKey(clientType)) {
				throw new IllegalStateException("Authenticator for clientType '" + clientType + "' has already been added");
			}
			authenticators.put(clientType, authenticator);
		}
		else {
			sharedAuthenticators.add(authenticator);
		}
	}

	/**
	 * Represents a remote session connection.
	 * @param <T> the connection type
	 */
	protected static final class SessionConnection<T> {

		private final RemoteSession session;
		private final T connection;

		private SessionConnection(RemoteSession session, T connection) {
			this.session = session;
			this.connection = connection;
		}

		/**
		 * @return the remote session
		 */
		public RemoteSession session() {
			return session;
		}

		/**
		 * @return the connection
		 */
		public T connection() {
			return connection;
		}
	}

	private final class MaintenanceTask implements TaskScheduler.Task {

		@Override
		public void execute() throws Exception {
			lastMaintenance = currentTimeMillis();
			if (connectionCount() > 0) {
				maintainConnections(new ArrayList<>(connections.values()));
			}
		}
	}

	private static final class DaemonThreadFactory implements ThreadFactory {

		private final String name;

		private DaemonThreadFactory(String name) {
			this.name = name;
		}

		@Override
		public Thread newThread(Runnable runnable) {
			Thread thread = new Thread(runnable);
			thread.setDaemon(true);
			thread.setName(name);

			return thread;
		}
	}

	private interface Lock {}
}
