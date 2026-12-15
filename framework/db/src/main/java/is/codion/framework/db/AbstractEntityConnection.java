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
package is.codion.framework.db;

import is.codion.common.utilities.user.User;
import is.codion.common.utilities.version.Version;
import is.codion.framework.domain.Domain;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.operation.FunctionType;
import is.codion.framework.domain.operation.ProcedureType;
import is.codion.framework.domain.report.ReportType;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

import static java.util.Objects.requireNonNull;
import static java.util.concurrent.TimeUnit.MILLISECONDS;

/**
 * <p>An abstract self-managing {@link EntityConnection}, one which establishes the underlying connection on
 * demand and re-establishes it when it has gone bad: found by validating it before an operation, or, where the
 * transport tells an operation which failed for that reason without having run, by running the operation again on
 * a new one, see {@link #retryable(RuntimeException)}. The same instance therefore serves for the lifetime of a
 * client, there being no need to fetch a connection per operation.
 * <p>It is a connection <i>going bad</i> that is healed: {@link #close()} is terminal, subsequent
 * operations throw {@link IllegalStateException}, an explicit close being a decision, not a mishap.
 * <p>The transaction state lives on this instance rather than being asked of the underlying connection,
 * which, once it has gone bad, can no longer answer: a connection with an open transaction is never validated
 * nor replaced, so that an operation on one which has gone bad fails loudly instead of the transaction being
 * silently discarded, and {@link #transactionOpen()} answers without a round trip. See
 * {@link #commitTransaction()} and {@link #rollbackTransaction()} for how ending a transaction on a
 * connection which has gone bad behaves.
 * <p>A transaction this instance did not start is not one its caller knows of, and is rolled back where found:
 * on a connection just established, a server handing a client the session it holds for it back, along with a
 * transaction left open in it, and after a failed {@link #startTransaction()}.
 * <p>Subclasses supply the transport by implementing {@link #connect()}, and reach the current underlying
 * connection via {@link #delegate()} should they need to serve methods of their own.
 * @see EntityConnection#builder()
 */
public abstract class AbstractEntityConnection implements EntityConnection {

	private static final Logger LOG = LoggerFactory.getLogger(AbstractEntityConnection.class);

	private final Lock lock = new Lock() {};

	private final User user;
	private final DomainType domainType;
	private final @Nullable Domain domain;
	private final UUID id = UUID.randomUUID();
	private final String clientType;
	private final @Nullable Version clientVersion;

	private @Nullable Domain resolvedDomain;
	private boolean domainResolved;

	private volatile @Nullable EntityConnection connection;
	private volatile @Nullable EntityConnection transactionConnection;
	private volatile @Nullable Entities entities;
	private volatile long validated;
	private volatile boolean closed;

	/**
	 * @param builder the builder
	 */
	protected AbstractEntityConnection(AbstractBuilder<?, ?> builder) {
		requireNonNull(builder);
		this.user = requireNonNull(builder.user, "A user must be specified");
		this.domainType = requireNonNull(builder.domainType, "A domain must be specified");
		this.domain = builder.domain;
		this.clientType = builder.clientType == null ? domainType.name() : builder.clientType;
		this.clientVersion = builder.clientVersion;
	}

	@Override
	public final Entities entities() {
		Entities entities = this.entities;
		if (entities == null) {
			synchronized (lock) {
				if (this.entities == null) {
					verifyOpen();
					doConnect();
				}
				entities = this.entities;
			}
		}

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
	public final Optional<Version> clientVersion() {
		return Optional.ofNullable(clientVersion);
	}

	/**
	 * Reports the state of the underlying connection without healing it, this being the question
	 * a connection is asked, not a request to establish one.
	 * @return true if the underlying connection has been established and is valid
	 */
	@Override
	public final boolean connected() {
		EntityConnection connection = this.connection;

		return connection != null && valid(connection);
	}

	/**
	 * <p>Closes this connection, rolling back any open transaction with it. Closing is terminal:
	 * subsequent operations throw {@link IllegalStateException}. It is a connection <i>going bad</i>
	 * that is healed by re-establishment, not one explicitly closed.
	 * <p>Closing does not wait for an underlying connection being established by another thread,
	 * an attempt which may take as long as an unreachable server takes to time out. One established
	 * after the close is closed in turn, and the operation which established it refused.
	 * <p>A failure to close the underlying connection is thrown, unless it has gone bad, a connection which has gone bad
	 * being closed best effort, see {@link #close(EntityConnection)}. Whether it has is asked only when closing it fails,
	 * so a close which works costs no validity check, a round trip on some transports.
	 * <p>Closing an already closed connection has no effect.
	 */
	@Override
	public final void close() {
		//without the lock, which a thread establishing a connection holds for as long as that takes,
		//doConnect() closing a connection it establishes after this
		closed = true;
		EntityConnection connection = this.connection;
		this.connection = null;
		this.transactionConnection = null;
		if (connection != null) {
			try {
				close(connection);
			}
			catch (RuntimeException e) {
				//one which has gone bad closed best effort, as when one is replaced or discarded, a transport releasing what
				//it holds for the connection, a session on a server which is still there for example
				if (valid(connection)) {
					throw e;
				}
			}
		}
	}

	/**
	 * Answered from the transaction state maintained by this instance, without consulting,
	 * or establishing, the underlying connection.
	 * @return true if a transaction is open
	 */
	@Override
	public final boolean transactionOpen() {
		return transactionConnection != null;
	}

	/**
	 * <p>Starts a transaction on the underlying connection. Should the call fail without having run, the underlying
	 * connection having gone bad, see {@link #retryable(RuntimeException)}, it runs again once on a new one. Should it
	 * fail otherwise, the underlying connection is asked whether a transaction is open, and one found is rolled back:
	 * a call failing on its way back from a server has started the transaction, without this instance knowing, in
	 * which subsequent operations would go uncommitted. A connection which can not be asked is discarded, and the next
	 * operation establishes a fresh one.
	 */
	@Override
	public final void startTransaction() {
		if (transactionConnection != null) {
			throw new IllegalStateException("Transaction already open");
		}
		EntityConnection connection = delegate();
		try {
			start(connection);
		}
		catch (RuntimeException exception) {
			if (!retryable(exception)) {
				throw exception;
			}
			LOG.info("Connection gone bad, reconnecting and starting the transaction again: {}", exception.getMessage());
			connection = replace(connection);
			start(connection);
		}
		transactionConnection = connection;
	}

	/**
	 * <p>Rolls back the open transaction. Should the rollback call itself fail, the underlying connection
	 * is discarded and the failure logged rather than propagated - the disconnect rolls the transaction
	 * back, which is the outcome the caller asked for, and the exception which caused the caller to roll
	 * back remains the one being reported. The next operation establishes a fresh connection.
	 */
	@Override
	public final void rollbackTransaction() {
		EntityConnection connection = transactionConnection();
		try {
			connection.rollbackTransaction();
			transactionConnection = null;
		}
		catch (Exception e) {
			LOG.warn("Rollback failed, discarding the connection - the disconnect rolls the transaction back", e);
			discard(connection);
		}
	}

	/**
	 * <p>Commits the open transaction. A failed commit leaves the transaction open, whether or not the connection
	 * is still valid, the caller deciding whether to retry or roll back, {@link #rollbackTransaction()} being
	 * what ends a transaction on a connection which has gone bad, by discarding the connection.
	 */
	@Override
	public final void commitTransaction() {
		EntityConnection connection = transactionConnection();
		connection.commitTransaction();
		transactionConnection = null;
	}

	/**
	 * Set on the connection of the open transaction, a savepoint dying with it should that connection be discarded.
	 */
	@Override
	public final Savepoint savepoint() {
		return transactionConnection().savepoint();
	}

	@Override
	public final void rollback(Savepoint savepoint) {
		transactionConnection().rollback(savepoint);
	}

	@Override
	public final void release(Savepoint savepoint) {
		transactionConnection().release(savepoint);
	}

	@Override
	public final QueryCache cacheQueries() {
		return call(connection -> connection.cacheQueries());
	}

	@Override
	public final <C extends EntityConnection, P extends @Nullable Object, R extends @Nullable Object> R execute(FunctionType<C, @Nullable P, R> functionType) {
		return call(connection -> connection.execute(functionType));
	}

	@Override
	public final <C extends EntityConnection, P extends @Nullable Object, R extends @Nullable Object> R execute(FunctionType<C, P, R> functionType, P parameter) {
		return call(connection -> connection.execute(functionType, parameter));
	}

	@Override
	public final <C extends EntityConnection, P extends @Nullable Object> void execute(ProcedureType<C, @Nullable P> procedureType) {
		run(connection -> connection.execute(procedureType));
	}

	@Override
	public final <C extends EntityConnection, P extends @Nullable Object> void execute(ProcedureType<C, P> procedureType, P parameter) {
		run(connection -> connection.execute(procedureType, parameter));
	}

	@Override
	public final Entity.Key insert(Entity entity) {
		return call(connection -> connection.insert(entity));
	}

	@Override
	public final Entity insertSelect(Entity entity) {
		return call(connection -> connection.insertSelect(entity));
	}

	@Override
	public final Collection<Entity.Key> insert(Collection<Entity> entities) {
		return call(connection -> connection.insert(entities));
	}

	@Override
	public final Collection<Entity> insertSelect(Collection<Entity> entities) {
		return call(connection -> connection.insertSelect(entities));
	}

	@Override
	public final void update(Entity entity) {
		run(connection -> connection.update(entity));
	}

	@Override
	public final Entity updateSelect(Entity entity) {
		return call(connection -> connection.updateSelect(entity));
	}

	@Override
	public final void update(Collection<Entity> entities) {
		run(connection -> connection.update(entities));
	}

	@Override
	public final Collection<Entity> updateSelect(Collection<Entity> entities) {
		return call(connection -> connection.updateSelect(entities));
	}

	@Override
	public final int update(Update update) {
		return call(connection -> connection.update(update));
	}

	@Override
	public final void delete(Entity.Key key) {
		run(connection -> connection.delete(key));
	}

	@Override
	public final void delete(Collection<Entity.Key> keys) {
		run(connection -> connection.delete(keys));
	}

	@Override
	public final int delete(Condition condition) {
		return call(connection -> connection.delete(condition));
	}

	@Override
	public final <T> List<@Nullable T> values(Values<T> values) {
		return call(connection -> connection.values(values));
	}

	@Override
	public final Entity select(Entity.Key key) {
		return call(connection -> connection.select(key));
	}

	@Override
	public final Entity selectSingle(Condition condition) {
		return call(connection -> connection.selectSingle(condition));
	}

	@Override
	public final Entity selectSingle(Select select) {
		return call(connection -> connection.selectSingle(select));
	}

	@Override
	public final Collection<Entity> select(Collection<Entity.Key> keys) {
		return call(connection -> connection.select(keys));
	}

	@Override
	public final List<Entity> select(Condition condition) {
		return call(connection -> connection.select(condition));
	}

	@Override
	public final List<Entity> select(Select select) {
		return call(connection -> connection.select(select));
	}

	@Override
	public final Map<EntityType, Collection<Entity>> dependencies(Collection<Entity> entities) {
		return call(connection -> connection.dependencies(entities));
	}

	@Override
	public final int count(Count count) {
		return call(connection -> connection.count(count));
	}

	@Override
	public final <P extends @Nullable Object, R> R report(ReportType<P, R> reportType, P parameter) {
		return call(connection -> connection.report(reportType, parameter));
	}

	@Override
	public final EntityResultIterator iterator(Condition condition) {
		return call(connection -> connection.iterator(condition));
	}

	@Override
	public final EntityResultIterator iterator(Select select) {
		return call(connection -> connection.iterator(select));
	}

	@Override
	public final String toString() {
		return getClass().getSimpleName() + ": " + user;
	}

	/**
	 * @return the domain type this connection is based on
	 * @see Builder#domain(DomainType)
	 */
	protected final DomainType domainType() {
		return domainType;
	}

	/**
	 * <p>Returns a domain model instance running in this process, the one supplied via
	 * {@link Builder#domain(Domain)} or, when none was, one registered for {@link #domainType()} with
	 * {@link java.util.ServiceLoader}. Empty when neither is available.
	 * <p>Note that a supplied instance is returned without consulting the {@link java.util.ServiceLoader} at
	 * all, which is the point of supplying one: {@link Domain#domains()} resolves every registered domain, not
	 * only this one, instantiating each, and throws in the presence of an ambiguity among any of them.
	 * <p>A lookup happens at most once per connection, on the first call, so a transport asking on each
	 * connect does not pay for it again when re-establishing.
	 * @return a local domain model, if available
	 * @see Builder#domain(Domain)
	 */
	protected final Optional<Domain> domain() {
		if (domain != null) {
			return Optional.of(domain);
		}
		synchronized (lock) {
			if (!domainResolved) {
				resolvedDomain = serviceLoadedDomain();
				domainResolved = true;
			}

			return Optional.ofNullable(resolvedDomain);
		}
	}

	/**
	 * <p>Returns the underlying connection, establishing it if this is the first use and re-establishing it if
	 * it has been found to have gone bad, by a validity check, at most once within
	 * {@link EntityConnection#VALIDITY_CHECK_INTERVAL}, unless the transport does not validate, see {@link #validates()}.
	 * <p>Note that a connection with an open transaction is returned as is, without validation, so that an
	 * operation on one which has gone bad fails rather than the transaction being discarded without the
	 * caller ever hearing about it, see {@link #startTransaction()}.
	 * @return the underlying connection
	 * @throws IllegalStateException in case this connection has been closed
	 */
	protected final EntityConnection delegate() {
		verifyOpen();
		// during an open transaction the connection is used as is - replacing it would silently
		// discard the transaction, and validating it would be a wasted round trip ahead of an
		// operation which must go to this connection regardless of the answer
		EntityConnection transactionConnection = this.transactionConnection;
		if (transactionConnection != null) {
			return transactionConnection;
		}
		// the validity check blocks for the duration of any operation in progress
		// on the connection, so it must not be performed while holding the lock
		EntityConnection connection = this.connection;
		if (connection != null && (!validates() || validated(connection))) {
			return connection;
		}

		return replace(connection);
	}

	/**
	 * <p>Returns true if the underlying connection is validated before an operation, at most once within
	 * {@link EntityConnection#VALIDITY_CHECK_INTERVAL}, and re-established should it have gone bad. True by default.
	 * <p>A transport whose validity check costs a round trip, and which tells an operation which failed for the
	 * connection having gone bad without having run, see {@link #retryable(RuntimeException)}, returns false,
	 * re-establishing the connection only once an operation fails.
	 * @return true if the underlying connection is validated before an operation
	 */
	protected boolean validates() {
		return true;
	}

	/**
	 * <p>Returns true if the given exception, which an operation on the underlying connection failed with, shows
	 * that the operation never ran, the underlying connection having gone bad: a server no longer knowing it, or not
	 * reachable, for example. Such an operation, outside a transaction, runs again once, on a new underlying
	 * connection, as does a failed {@link #startTransaction()}. False by default.
	 * <p>Note that an exception which does not show the operation never ran must not be retryable, the operation
	 * possibly having run, an insert for example.
	 * @param exception the exception an operation failed with
	 * @return true if the operation never ran, and can run again on a new underlying connection
	 * @see #validates()
	 */
	protected boolean retryable(RuntimeException exception) {
		return false;
	}

	/**
	 * @return a new underlying connection
	 */
	protected abstract EntityConnection connect();

	/**
	 * <p>Closes the given connection, called when this connection is closed and, best effort, when
	 * a bad connection is being replaced or discarded. Transports override this to release any
	 * related resources, deregistering with a server for example.
	 * <p>Called without holding the lock, so a connection being replaced or discarded may be closed after another
	 * has been established in its place. A transport whose close reaches beyond the given connection, a server
	 * session identified by {@link #id()} for example, must not let the close of a replaced connection reach its
	 * replacement.
	 * @param connection the connection to close
	 */
	protected void close(EntityConnection connection) {
		connection.close();
	}

	/**
	 * <p>Returns the underlying connection should one be established, without validating it,
	 * establishing one or throwing in case this connection has been closed. For subclasses
	 * needing to configure the current underlying connection, should one exist -
	 * {@link #connect()} being where a new one gets configured.
	 * @return the established underlying connection, or an empty {@link Optional} if none exists
	 */
	protected final Optional<EntityConnection> established() {
		return Optional.ofNullable(connection);
	}

	private @Nullable Domain serviceLoadedDomain() {
		return Domain.domains().stream()
						.filter(domain -> domain.type().equals(domainType))
						.findAny()
						.orElse(null);
	}

	private void verifyOpen() {
		if (closed) {
			throw new IllegalStateException("Connection has been closed");
		}
	}

	// Replaces the given underlying connection, null before the first, with a new one, unless another thread has
	// replaced it already
	private EntityConnection replace(@Nullable EntityConnection connection) {
		EntityConnection invalid = null;
		try {
			synchronized (lock) {
				//so a close while we were validating can not be followed by a re-establishment
				verifyOpen();
				//read once, close() clearing it without the lock
				EntityConnection current = this.connection;
				if (current != null && current != connection) {
					return current; //re-established by another thread while we were validating
				}
				if (current != null) {
					LOG.info("Previous connection invalid, reconnecting");
					invalid = current;
					this.connection = null;
				}

				return doConnect();
			}
		}
		finally {
			if (invalid != null) {
				//closed without holding the lock, as by close() and discard(): closing takes the connection's own
				//monitor, which a thread inside a function on it holds, while that function may be reaching for the lock.
				//So after the replacement has connected, which a transport closing by id guards against, see close()
				closeSilently(invalid);
			}
		}
	}

	// An operation on the underlying connection, run again once on a new one should it fail outside a transaction
	// without having run, the underlying connection having gone bad, see retryable()
	private <T extends @Nullable Object> T call(Function<EntityConnection, T> operation) {
		EntityConnection connection = delegate();
		try {
			return operation.apply(connection);
		}
		catch (RuntimeException exception) {
			if (connection == transactionConnection || !retryable(exception)) {
				throw exception;
			}
			LOG.info("Connection gone bad, reconnecting and running the operation again: {}", exception.getMessage());

			return operation.apply(replace(connection));
		}
	}

	private void run(Consumer<EntityConnection> operation) {
		call(connection -> {
			operation.accept(connection);

			return null;
		});
	}

	// Starts a transaction on the given connection, one found open after a failure rolled back, unless the failure shows
	// that the call never ran, see retryable()
	private void start(EntityConnection connection) {
		try {
			connection.startTransaction();
		}
		catch (RuntimeException exception) {
			if (!retryable(exception)) {
				rollbackUnknownTransaction(connection);
			}
			throw exception;
		}
	}

	private void closeSilently(EntityConnection connection) {
		try {
			close(connection);
		}
		catch (Exception ignored) {/*ignored*/}
	}

	private EntityConnection transactionConnection() {
		EntityConnection connection = transactionConnection;
		if (connection == null) {
			throw new IllegalStateException("Transaction is not open");
		}

		return connection;
	}

	/**
	 * Discards the given connection, along with any transaction state, closing it best effort.
	 * The next operation establishes a fresh connection.
	 */
	private void discard(EntityConnection connection) {
		synchronized (lock) {
			if (this.connection == connection) {
				this.connection = null;
			}
			this.transactionConnection = null;
		}
		closeSilently(connection);
	}

	/**
	 * Rolls back a transaction open on the given connection after a failed start, discarding the
	 * connection in case it can not tell whether one is, or roll it back.
	 */
	private void rollbackUnknownTransaction(EntityConnection connection) {
		try {
			if (connection.transactionOpen()) {
				LOG.warn("Transaction started by a call which failed, rolling back");
				connection.rollbackTransaction();
			}
		}
		catch (Exception e) {
			LOG.warn("Unable to tell whether a failed call started a transaction, discarding the connection", e);
			discard(connection);
		}
	}

	private void establish() {
		synchronized (lock) {
			if (connection == null) {
				doConnect();
			}
		}
	}

	private EntityConnection doConnect() {
		EntityConnection connection = connect();
		try {
			if (connection.transactionOpen()) {
				//a server hands a client connecting with a known id the session it holds for it, along with a transaction
				//left open in it should ending the session have failed, in which operations would go uncommitted
				LOG.warn("Transaction open on a newly established connection, rolling back");
				connection.rollbackTransaction();
			}
			entities = connection.entities();
			this.connection = connection;
			validated = System.nanoTime();
			//after publishing the connection, close() setting the flag before taking it, so either it has
			//the connection, or the flag is seen here, and the connection closed below
			if (closed) {
				this.connection = null;
				verifyOpen();
			}

			return connection;
		}
		catch (Exception e) {
			closeSilently(connection);
			throw e;
		}
	}

	/**
	 * Note that the timestamp records the last successful <i>check</i>, not the last use, so that a connection
	 * dying during continuous use is still rechecked once the interval elapses. Stamping on each call would
	 * refresh the interval indefinitely, leaving a broken connection to fail every operation forever.
	 * @param connection the connection to validate
	 * @return true if the connection was validated within the interval or is valid
	 */
	private boolean validated(EntityConnection connection) {
		long now = System.nanoTime();
		if (now - validated < MILLISECONDS.toNanos(VALIDITY_CHECK_INTERVAL.getOrThrow())) {
			return true;
		}
		if (valid(connection)) {
			validated = now;

			return true;
		}

		return false;
	}

	private static boolean valid(EntityConnection connection) {
		try {
			return connection.connected();
		}
		catch (Exception e) {
			LOG.debug("Connection deemed invalid", e);
			return false;
		}
	}

	/**
	 * An abstract {@link EntityConnection.Builder}.
	 * @param <T> the {@link EntityConnection} type built by this builder
	 * @param <B> the builder type
	 */
	public abstract static class AbstractBuilder<T extends EntityConnection,
					B extends Builder<T, B>> implements Builder<T, B> {

		private final String connectionType;

		private @Nullable User user;
		private @Nullable DomainType domainType;
		private @Nullable Domain domain;
		private @Nullable String clientType;
		private @Nullable Version clientVersion;

		/**
		 * @param connectionType a string describing the connection type
		 */
		protected AbstractBuilder(String connectionType) {
			this.connectionType = requireNonNull(connectionType);
		}

		@Override
		public final boolean supports(String connectionType) {
			return this.connectionType.equalsIgnoreCase(requireNonNull(connectionType));
		}

		@Override
		public final B user(User user) {
			this.user = requireNonNull(user);
			return self();
		}

		@Override
		public final B domain(DomainType domainType) {
			this.domainType = requireNonNull(domainType);
			// an instance of another type would no longer be this connection's domain, one of this type still is
			if (domain != null && !domain.type().equals(domainType)) {
				domain = null;
			}
			return self();
		}

		@Override
		public final B domain(Domain domain) {
			this.domainType = requireNonNull(domain).type();
			this.domain = domain;
			return self();
		}

		@Override
		public final B clientType(String clientType) {
			this.clientType = requireNonNull(clientType);
			return self();
		}

		@Override
		public final B clientVersion(@Nullable Version clientVersion) {
			this.clientVersion = clientVersion;
			return self();
		}

		/**
		 * Builds the connection and establishes the underlying one, so that one which can not be
		 * established is reported here rather than on first use, which login flows rely on.
		 * @return a new connected {@link EntityConnection} instance
		 */
		@Override
		public final T build() {
			T connection = createConnection();
			//safe by construction, every connection built by this builder extends AbstractEntityConnection
			((AbstractEntityConnection) connection).establish();

			return connection;
		}

		/**
		 * @return a new, as yet unconnected, {@link AbstractEntityConnection} based on this builder
		 */
		protected abstract T createConnection();

		private B self() {
			return (B) this;
		}
	}

	private interface Lock {}
}
