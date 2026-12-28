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
package is.codion.framework.db;

import is.codion.common.db.database.Database.Lock;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.utilities.exceptions.Exceptions;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.common.utilities.user.User;
import is.codion.common.utilities.version.Version;
import is.codion.framework.db.DefaultSelect.DefaultBuilder;
import is.codion.framework.db.exception.DeleteEntityException;
import is.codion.framework.db.exception.EntityModifiedException;
import is.codion.framework.db.exception.EntityNotFoundException;
import is.codion.framework.db.exception.InsertEntityException;
import is.codion.framework.db.exception.MultipleEntitiesFoundException;
import is.codion.framework.db.exception.UpdateEntityException;
import is.codion.framework.domain.Domain;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKeyDefinition;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.entity.exception.EntityValidationException;
import is.codion.framework.domain.entity.exception.UncheckedEntityValidationException;
import is.codion.framework.domain.operation.FunctionType;
import is.codion.framework.domain.operation.ProcedureType;
import is.codion.framework.domain.report.Report;
import is.codion.framework.domain.report.ReportType;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.UUID;
import java.util.function.Supplier;

import static is.codion.common.utilities.Configuration.longValue;
import static is.codion.common.utilities.Configuration.stringValue;
import static java.util.Objects.requireNonNull;
import static java.util.stream.StreamSupport.stream;

/**
 * A connection to a database for querying and manipulating {@link Entity} instances.
 * <p>
 * The EntityConnection interface provides comprehensive database access with:
 * <ul>
 *   <li>Type-safe querying with the {@link Select} API</li>
 *   <li>CRUD operations with automatic transaction management</li>
 *   <li>Support for database functions and procedures</li>
 *   <li>Configurable foreign key fetching depth</li>
 *   <li>Query result caching</li>
 * </ul>
 *
 * <p>Transaction Management</p>
 * All insert, update, and delete operations automatically commit unless run within an explicit transaction.
 * {@link #execute(FunctionType)} and {@link #execute(ProcedureType)} do not perform transaction control.
 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "transactions":
 * // Automatic transaction management // @start region=transactions
 * Entity artist = connection.insertSelect(newArtist);
 *
 * // Explicit transaction for multiple operations
 * EntityConnection.transaction(connection, () -> {
 *   connection.insert(album);
 *   connection.update(tracks);
 * }); // @end}
 * <p>Within a transaction, a savepoint allows undoing part of the work without ending the transaction,
 * see {@link #savepoint()} and {@link #savepoint(EntityConnection, Transactional)}.
 *
 * <p>Thread Safety</p>
 * Instances are safe to use from multiple threads, and typically are, since a client shares a single
 * connection between its models. Each connection guards its statements with a private monitor, so
 * operations from different threads never interleave. Note that this <i>serializes</i> rather than
 * parallelizes: concurrent callers queue up, and a slow operation delays every other caller on the same
 * connection. Connections do not synchronize against each other, apart from a local connection joined to another,
 * which shares its JDBC connection.
 * <p>Two pieces of state belong to the connection rather than to the calling thread, and are therefore
 * shared by every thread using it:
 * <ul>
 *   <li>The transaction. One opened via {@link #startTransaction()} spans all threads using the connection
 *   until it is committed or rolled back, and suspends the automatic commit their operations would otherwise
 *   perform. Do not run a transaction on a connection other threads are using.</li>
 *   <li>The query cache, see {@link #cacheQueries()}.</li>
 * </ul>
 * <p>{@link #iterator(Select)} is a further exception, driving a live result set outside the monitor.
 *
 * <p>Entity Ownership</p>
 * Entities returned by a connection are fresh instances, owned by the caller. A select creates new instances on
 * every call, a connection keeps no identity map and returns no instance twice, so modifying a returned entity
 * affects nothing but that instance. Returned entities are mutable, with one exception: results served from an
 * active query cache are shared between callers and therefore {@link Entity#immutable() immutable}, see
 * {@link #cacheQueries()}.
 * <p>The referenced entities a select populates, the values of the foreign keys, are shared as well: entities
 * referencing the same key hold the same instance, selected once per referenced entity type rather than once per
 * row, and that instance is therefore {@link Entity#immutable() immutable}, along with everything it references
 * in turn. A referenced entity not found, deleted or filtered out of a view, is represented by an immutable
 * empty entity wrapping its key. A referenced entity set by the caller is stored as given.
 * <p>Entities passed to a connection are read, not modified, with one exception: inserting writes generated key
 * values into the given entity, via its column {@link is.codion.framework.domain.entity.attribute.Column.Generator
 * generators}. Updating leaves the given entity as it was, its modified state included. {@link #insertSelect(Entity)}
 * and {@link #updateSelect(Entity)} return freshly selected instances rather than the ones given.
 *
 * <p>Basic Usage</p>
 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "usage":
 * EntityConnection connection = EntityConnection.builder() // @start region=usage
 *         .domain(Chinook.DOMAIN)
 *         .user(User.parse("scott:tiger"))
 *         .build();
 *
 * // Select entities
 * List<Entity> albums = connection.select(Album.ARTIST_FK.equalTo(artist));
 *
 * // Insert with returned key
 * Entity.Key albumKey = connection.insert(album);
 *
 * // Update modified entity
 * album.set(Album.TITLE, "New Title");
 * connection.update(album);
 *
 * // Delete by condition
 * connection.delete(Track.ALBUM_FK.equalTo(album)); // @end}
 * @see EntityConnection
 * @see #transaction(EntityConnection, Transactional)
 * @see #transaction(EntityConnection, TransactionalResult)
 * @see Select
 * @see Update
 * @see Count
 */
public interface EntityConnection extends AutoCloseable {

	/**
	 * Indicates a local database connection
	 * @see #CLIENT_CONNECTION_TYPE
	 */
	String CONNECTION_TYPE_LOCAL = "local";

	/**
	 * Indicates a remote database connection
	 * @see #CLIENT_CONNECTION_TYPE
	 */
	String CONNECTION_TYPE_REMOTE = "remote";

	/**
	 * Indicates a http database connection
	 * @see #CLIENT_CONNECTION_TYPE
	 */
	String CONNECTION_TYPE_HTTP = "http";

	/**
	 * Specifies whether the client should connect locally, via rmi or http,
	 * accepted values: local, remote, http
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: {@link #CONNECTION_TYPE_LOCAL}
	 * </ul>
	 * @see #CONNECTION_TYPE_LOCAL
	 * @see #CONNECTION_TYPE_REMOTE
	 * @see #CONNECTION_TYPE_HTTP
	 * @see #builder()
	 */
	PropertyValue<String> CLIENT_CONNECTION_TYPE = stringValue("codion.client.connectionType", CONNECTION_TYPE_LOCAL);

	/**
	 * Specifies a connection description, overriding the default one
	 * which usually provides a hostname or other connection based information.
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: null
	 * </ul>
	 * @see #description()
	 */
	PropertyValue<String> DESCRIPTION = stringValue(EntityConnection.class.getName() + ".description");

	/**
	 * Specifies the minimum time between connection validity checks, in milliseconds.
	 * <p>A self-managing connection, see {@link #builder()}, whose transport validates the underlying connection, a
	 * local one, verifies that it is still alive before an operation, a round trip to the database for most drivers.
	 * A connection validated within this interval is used unchecked. The RMI and HTTP connections do not validate,
	 * see {@link AbstractEntityConnection#validates()}.
	 * <p>A connection dying within the interval is therefore not detected until it elapses, until then
	 * operations fail as they would on any broken connection. Specify 0 to check before every operation.
	 * <ul>
	 * <li>Value type: Long
	 * <li>Default value: 1000
	 * </ul>
	 */
	PropertyValue<Long> VALIDITY_CHECK_INTERVAL = longValue("codion.client.validityCheckInterval", 1_000L);

	/**
	 * <p>Creates a connection builder based on system configuration, for the connection type specified by
	 * {@link EntityConnection#CLIENT_CONNECTION_TYPE}.
	 * <p>The resulting connection manages itself: it validates before each operation and re-establishes the
	 * underlying connection when it has gone bad, so it can be held on to for the lifetime of a client rather
	 * than fetched again for each operation. Contrast with {@code LocalEntityConnection.localEntityConnection},
	 * which wraps a connection supplied by the caller and hands it back on {@link #close()}, for scoped use such
	 * as a pooled connection on a server.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "builder":
	 * // Configure connection type // @start region=builder
	 * System.setProperty("codion.client.connectionType", "remote");
	 *
	 * EntityConnection connection = EntityConnection.builder()
	 *         .domain(Chinook.DOMAIN)
	 *         .user(User.parse("scott:tiger"))
	 *         .build(); // @end}
	 * @return a new {@link Builder} instance
	 * @throws IllegalStateException in case no connection is available for the configured connection type
	 * @see #CLIENT_CONNECTION_TYPE
	 */
	static Builder<?, ?> builder() {
		String connectionType = CLIENT_CONNECTION_TYPE.getOrThrow();
		try {
			return stream(ServiceLoader.load(Builder.class).spliterator(), false)
							.filter(builder -> builder.supports(connectionType))
							.findFirst()
							.orElseThrow(() -> new IllegalStateException("No connection builder available for requested client connection type: " + connectionType));
		}
		catch (ServiceConfigurationError e) {
			throw Exceptions.runtime(e, ServiceConfigurationError.class);
		}
	}

	/**
	 * Builds a self-managing {@link EntityConnection}.
	 * @param <T> the connection type
	 * @param <B> the builder type
	 * @see EntityConnection#builder()
	 */
	interface Builder<T extends EntityConnection, B extends Builder<T, B>> {

		/**
		 * @param connectionType the connection type
		 * @return true if this builder supports the given connection type, e.g. "local", "remote" or "http"
		 */
		boolean supports(String connectionType);

		/**
		 * @param user the user
		 * @return this builder instance
		 */
		B user(User user);

		/**
		 * <p>Sets the domain by type, leaving a connection needing the domain in-process to resolve an instance
		 * via {@link java.util.ServiceLoader}.
		 * <p>Discards an instance previously set via {@link #domain(Domain)} unless it is of this type.
		 * @param domainType the domain type to base this connection on
		 * @return this builder instance
		 * @see #domain(Domain)
		 */
		B domain(DomainType domainType);

		/**
		 * <p>Sets the domain by instance, and thereby its type. Connections which run the domain in-process (a
		 * local connection for example) use the given instance directly, instead of resolving one via
		 * {@link java.util.ServiceLoader} from its {@link Domain#type()}.
		 * <p>Supplying an instance keeps the {@link java.util.ServiceLoader} out of the picture entirely.
		 * @param domain the domain instance to base this connection on
		 * @return this builder instance
		 * @see #domain(DomainType)
		 */
		B domain(Domain domain);

		/**
		 * If no client type is specified, {@link DomainType#name()} is used.
		 * @param clientType a String identifying the client type for this connection
		 * @return this builder instance
		 * @see #domain(DomainType)
		 */
		B clientType(String clientType);

		/**
		 * @param clientVersion the client version
		 * @return this builder instance
		 */
		B clientVersion(@Nullable Version clientVersion);

		/**
		 * <p>Each call establishes a connection of its own, with an id of its own, so a builder may be
		 * reused to give a single client more than one connection.
		 * @return a new {@link EntityConnection} instance
		 * @see EntityConnection#id()
		 */
		T build();
	}

	/**
	 * @return the underlying domain entities
	 */
	Entities entities();

	/**
	 * @return the user being used by this connection
	 */
	User user();

	/**
	 * <p>Identifies this connection.
	 * <p>A new id is assigned to each connection, so building two connections from the same
	 * {@link Builder} yields two distinct connections, not two handles to one.
	 * @return the id of this connection
	 */
	UUID id();

	/**
	 * @return the client type
	 * @see Builder#clientType(String)
	 */
	String clientType();

	/**
	 * Returns a description of this connection, a database or server name for example.
	 * <p>Empty unless this connection manages itself, see {@link #builder()}, a raw connection
	 * knowing nothing of how it was configured.
	 * @return a description of this connection, an empty {@link Optional} if none is available
	 */
	default Optional<String> description() {
		return Optional.empty();
	}

	/**
	 * Returns the version of the client this connection belongs to, as reported to the server.
	 * <p>Empty unless this connection manages itself, see {@link #builder()}.
	 * @return the client version, an empty {@link Optional} if none was specified
	 */
	default Optional<Version> clientVersion() {
		return Optional.empty();
	}

	/**
	 * @return true if the connection has been established and is valid
	 */
	boolean connected();

	/**
	 * Performs a rollback and disconnects this connection
	 */
	void close();

	/**
	 * @return true if a transaction is open, false otherwise
	 */
	boolean transactionOpen();

	/**
	 * Starts a transaction on this connection.
	 * <p>
	 * A deadlock fails the transaction, see {@link is.codion.common.db.exception.ErrorType#DEADLOCK}, most databases having
	 * rolled it back, as does any other failure the database has rolled back what came before it for: a lock timeout on Db2
	 * and Derby, a value which can not be converted, or an error in a trigger, on SQL Server. Until it is ended by
	 * {@link #rollbackTransaction()} everything else throws the failure again, {@link #commitTransaction()} included,
	 * so that what follows the failure is not committed without what came before it.
	 * <p>
	 * On PostgreSQL any failing statement aborts the transaction. Unless rolled back to a savepoint set before the failure,
	 * see {@link #rollback(Savepoint)}, everything else then fails, {@link #commitTransaction()} throwing the failure again.
	 * <p>
	 * NOTE: A transaction should ALWAYS be used in conjunction with a try/catch block,<br>
	 * in order for the transaction to be properly ended in case of an exception.<br>
	 * A transaction should always be started OUTSIDE the try/catch block.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "startTransaction":
	 * // Very important, should NOT be inside the try block // @start region=startTransaction
	 * connection.startTransaction();
	 * try {
	 *   connection.insert(entity);
	 *
	 *   connection.commitTransaction();
	 * }
	 * catch (DatabaseException e) {
	 *   connection.rollbackTransaction();
	 *   throw e;
	 * }
	 * catch (Exception e) { // Very important to catch Exception
	 *   connection.rollbackTransaction();
	 *   throw new RuntimeException(e);
	 * } // @end}
	 * @throws IllegalStateException if a transaction is already open
	 * @see #transaction(EntityConnection, Transactional)
	 * @see #transaction(EntityConnection, TransactionalResult)
	 */
	void startTransaction();

	/**
	 * Performs a rollback and ends the current transaction
	 * @throws DatabaseException in case the rollback failed
	 * @throws IllegalStateException in case a transaction is not open
	 * @see #transaction(EntityConnection, Transactional)
	 * @see #transaction(EntityConnection, TransactionalResult)
	 */
	void rollbackTransaction();

	/**
	 * Performs a commit and ends the current transaction
	 * @throws DatabaseException in case the commit failed, or the transaction already has, see {@link #startTransaction()}
	 * @throws IllegalStateException in case a transaction is not open
	 * @see #transaction(EntityConnection, Transactional)
	 * @see #transaction(EntityConnection, TransactionalResult)
	 */
	void commitTransaction();

	/**
	 * <p>Sets a savepoint in the open transaction, for undoing the work done after it without ending
	 * the transaction, see {@link #rollback(Savepoint)} and {@link #release(Savepoint)}.
	 * <p>Savepoints nest, and end with the transaction, committed or rolled back. Note that on a remote
	 * connection each savepoint call is a round trip, so a loop of savepoints belongs in a function.
	 * <p>A deadlock fails the transaction, savepoints included, see {@link #startTransaction()}, as does a rollback to a
	 * savepoint which fails.
	 * @return the savepoint
	 * @throws IllegalStateException in case a transaction is not open
	 * @throws DatabaseException in case setting the savepoint failed
	 * @see #savepoint(EntityConnection, Transactional)
	 * @see #savepoint(EntityConnection, TransactionalResult)
	 */
	Savepoint savepoint();

	/**
	 * Undoes the work done after the given savepoint, leaving the transaction open. The savepoint ends,
	 * along with every savepoint set after it.
	 * @param savepoint the savepoint to roll back to
	 * @throws IllegalStateException in case a transaction is not open, or the savepoint has ended
	 * or belongs to another connection
	 * @throws DatabaseException in case the rollback failed, the transaction having failed with it, see {@link #startTransaction()}
	 */
	void rollback(Savepoint savepoint);

	/**
	 * <p>Ends the given savepoint, keeping the work done after it, along with every savepoint set after it.
	 * <p>Note that some databases, such as Oracle and SQL Server, do not release savepoints, in which case
	 * they remain in the database until the transaction ends, see
	 * {@link is.codion.common.db.database.Database#releasesSavepoints()}.
	 * @param savepoint the savepoint to release
	 * @throws IllegalStateException in case a transaction is not open, or the savepoint has ended
	 * or belongs to another connection
	 * @throws DatabaseException in case the release failed
	 */
	void release(Savepoint savepoint);

	/**
	 * Enables query result caching on this connection until the returned {@link QueryCache} is closed.
	 * <p>While active, entity select results are cached and identical selects (by {@link Select} equality)
	 * return the cached result. Intended for short-lived, read-only scopes, such as application or model
	 * initialization, where the same lookup entities would otherwise be selected repeatedly:
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "cacheQueries":
	 * try (QueryCache cache = connection.cacheQueries()) { // @start region=cacheQueries
	 *   // initialize application models
	 * } // @end}
	 * <p><b>Contract:</b>
	 * <ul>
	 * <li>Cached results are shared instances, the same {@code List} is returned for every cache hit.
	 *     The list is unmodifiable and its entities are {@link Entity#immutable() immutable}, along with
	 *     their foreign key references, so that no caller can modify what the next one receives.
	 *     Use {@link Entity#copy()}{@code .mutable()} to obtain a modifiable copy.
	 * <li>The cache is <b>not</b> invalidated by inserts, updates, deletes or transaction rollback on this
	 *     connection, a select performed inside a transaction and cached may represent uncommitted or
	 *     rolled-back data.
	 * <li>{@link Select#forUpdate()} selects always bypass the cache and return mutable entities.
	 * <li>Scopes do not nest, calling this method while a cache is active throws {@link IllegalStateException}.
	 * </ul>
	 * @return a new active {@link QueryCache}
	 * @throws IllegalStateException in case a query cache is already active
	 */
	QueryCache cacheQueries();

	/**
	 * Executes the function with the given type with no parameter, null as its parameter, so only a function whose
	 * parameter type is nullable, {@code FunctionType<EntityConnection, @Nullable Void, Integer>} for example.
	 * @param functionType the function type
	 * @param <C> the connection type
	 * @param <P> the parameter type
	 * @param <R> the return value type, nullable only where the function's is
	 * @return the function return value
	 * @throws DatabaseException in case anything goes wrong during the execution
	 * @see FunctionType
	 */
	<C extends EntityConnection, P extends @Nullable Object, R extends @Nullable Object> R execute(FunctionType<C, @Nullable P, R> functionType);

	/**
	 * Executes the function with the given type
	 * @param functionType the function type
	 * @param parameter the function parameter
	 * @param <C> the connection type
	 * @param <P> the parameter type, nullable only where the function's is
	 * @param <R> the return value type, nullable only where the function's is
	 * @return the function return value
	 * @throws DatabaseException in case anything goes wrong during the execution
	 * @see FunctionType
	 */
	<C extends EntityConnection, P extends @Nullable Object, R extends @Nullable Object> R execute(FunctionType<C, P, R> functionType, P parameter);

	/**
	 * Executes the procedure with the given type with no parameter, null as its parameter, so only a procedure whose
	 * parameter type is nullable, {@code ProcedureType<EntityConnection, @Nullable Void>} for example.
	 * @param procedureType the procedure type
	 * @param <C> the connection type
	 * @param <P> the procedure parameter type
	 * @throws DatabaseException in case anything goes wrong during the execution
	 * @see ProcedureType
	 */
	<C extends EntityConnection, P extends @Nullable Object> void execute(ProcedureType<C, @Nullable P> procedureType);

	/**
	 * Executes the procedure with the given type
	 * @param procedureType the procedure type
	 * @param parameter the procedure parameter
	 * @param <C> the connection type
	 * @param <P> the parameter type, nullable only where the procedure's is
	 * @throws DatabaseException in case anything goes wrong during the execution
	 * @see ProcedureType
	 */
	<C extends EntityConnection, P extends @Nullable Object> void execute(ProcedureType<C, P> procedureType, P parameter);

	/**
	 * Inserts the given entity, returning the primary key.
	 * Performs a commit unless a transaction is open.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "insert":
	 * Entities entities = connection.entities(); // @start region=insert
	 *
	 * Entity artist = entities.entity(Artist.TYPE)
	 *         .with(Artist.NAME, "The Beatles")
	 *         .build();
	 *
	 * Entity.Key artistKey = connection.insert(artist); // @end}
	 * @param entity the entity to insert
	 * @return the primary key of the inserted entity
	 * @throws DatabaseException in case of a database exception
	 */
	Entity.Key insert(Entity entity);

	/**
	 * Inserts the given entity, returning the inserted entity.
	 * Performs a commit unless a transaction is open.
	 * <p>
	 * The returned entity includes any lazy-loaded attributes (defined with
	 * {@link ColumnDefinition.Builder#selected(boolean)}) that were contained in the entity being inserted.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "insertSelect":
	 * Entity album = entities.entity(Album.TYPE) // @start region=insertSelect
	 *         .with(Album.ARTIST_FK, artist)
	 *         .with(Album.TITLE, "Abbey Road")
	 *         .build();
	 *
	 * // Insert and get the entity with generated ID
	 * album = connection.insertSelect(album);
	 * Long generatedId = album.get(Album.ID); // @end}
	 * @param entity the entity to insert
	 * @return the inserted entity
	 * @throws DatabaseException in case of a database exception
	 * @throws InsertEntityException in case of no insertable values or if there is a mismatch between expected and actual number of inserted rows
	 */
	Entity insertSelect(Entity entity);

	/**
	 * Inserts the given entities, returning the primary keys in the same order as they were received.
	 * Performs a commit unless a transaction is open.
	 * @param entities the entities to insert
	 * @return the primary keys of the inserted entities, in the same order as they were received
	 * @throws DatabaseException in case of a database exception
	 */
	Collection<Entity.Key> insert(Collection<Entity> entities);

	/**
	 * Inserts the given entities, returning the inserted entities.
	 * Performs a commit unless a transaction is open.
	 * <p>
	 * The returned entities include any lazy-loaded attributes (defined with
	 * {@link ColumnDefinition.Builder#selected(boolean)}) that were contained in the entities being inserted.
	 * <p>
	 * <b>Note:</b> When inserting multiple entities, if a lazy attribute is contained in <i>any</i> of the entities,
	 * it will be included in the select for <i>all</i> of them. This means that if one entity has a lazy attribute
	 * with a value, that attribute will be loaded for all entities in the batch, even those where it wasn't contained.
	 * @param entities the entities to insert
	 * @return the inserted entities, in no particular order
	 * @throws DatabaseException in case of a database exception
	 * @throws InsertEntityException in case of no insertable values or if there is a mismatch between expected and actual number of inserted rows
	 */
	Collection<Entity> insertSelect(Collection<Entity> entities);

	/**
	 * Updates the given entity based on its attribute values.
	 * Throws an exception if the given entity is unmodified.
	 * Performs a commit unless a transaction is open.
	 * @param entity the entity to update
	 * @throws DatabaseException in case of a database exception
	 * @throws UpdateEntityException in case of an unmodified entity or if there is a mismatch between expected and actual number of updated rows
	 * @throws EntityModifiedException in case the entity has been modified or deleted by another user
	 */
	void update(Entity entity);

	/**
	 * Updates the given entity based on its attribute values. Returns the updated entity.
	 * Throws an exception if the given entity is unmodified.
	 * Performs a commit unless a transaction is open.
	 * <p>
	 * The returned entity includes any lazy-loaded attributes (defined with
	 * {@link ColumnDefinition.Builder#selected(boolean)}) that were contained in the entity being updated,
	 * preventing lazy-loaded values from being lost during updates.
	 * @param entity the entity to update
	 * @return the updated entity
	 * @throws DatabaseException in case of a database exception
	 * @throws UpdateEntityException in case of an unmodified entity or if there is a mismatch between expected and actual number of updated rows
	 * @throws EntityModifiedException in case the entity has been modified or deleted by another user
	 */
	Entity updateSelect(Entity entity);

	/**
	 * Updates the given entities based on their attribute values.
	 * Throws an exception if any of the given entities is unmodified.
	 * Performs a commit unless a transaction is open.
	 * @param entities the entities to update
	 * @throws DatabaseException in case of a database exception
	 * @throws UpdateEntityException in case of an unmodified entity or if there is a mismatch between expected and actual number of updated rows
	 * @throws EntityModifiedException in case an entity has been modified or deleted by another user
	 */
	void update(Collection<Entity> entities);

	/**
	 * Updates the given entities based on their attribute values. Returns the updated entities, in no particular order.
	 * Throws an exception if any of the given entities is unmodified.
	 * Performs a commit unless a transaction is open.
	 * <p>
	 * The returned entities include any lazy-loaded attributes (defined with
	 * {@link ColumnDefinition.Builder#selected(boolean)}) that were contained in the entities being updated,
	 * preventing lazy-loaded values from being lost during updates.
	 * <p>
	 * <b>Note:</b> When updating multiple entities, if a lazy attribute is contained in <i>any</i> of the entities,
	 * it will be included in the select for <i>all</i> of them. This means that if one entity has a lazy attribute
	 * loaded, that attribute will be loaded for all entities in the batch, even those where it wasn't originally loaded.
	 * @param entities the entities to update
	 * @return the updated entities, in no particular order
	 * @throws DatabaseException in case of a database exception
	 * @throws UpdateEntityException in case of an unmodified entity or if there is a mismatch between expected and actual number of updated rows
	 * @throws EntityModifiedException in case an entity has been modified or deleted by another user
	 */
	Collection<Entity> updateSelect(Collection<Entity> entities);

	/**
	 * Performs an update based on the given update, updating the columns found
	 * in the {@link Update#values()} map, using the associated value.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "update":
	 * // Update all customers without email // @start region=update
	 * int updatedCount = connection.update(
	 *         Update.where(Customer.EMAIL.isNull())
	 *                 .set(Customer.EMAIL, "noemail@example.com")
	 *                 .set(Customer.SUPPORTREP_ID, supportRepId));
	 *
	 * // Bulk price increase
	 * int tracksUpdated = connection.update(
	 *         Update.where(Track.GENRE_FK.equalTo(genre))
	 *                 .set(Track.UNITPRICE, newPrice)); // @end}
	 * @param update the update to perform
	 * @return the number of affected rows
	 * @throws DatabaseException in case of a database exception
	 */
	int update(Update update);

	/**
	 * Convenience overload accepting an {@link Update.Builder} or any {@link Supplier} of {@link Update},
	 * removing the need for a trailing {@link Update.Builder#build()} call.
	 * @param update the update supplier, typically an {@link Update.Builder}
	 * @return the number of affected rows
	 * @throws DatabaseException in case of a database exception
	 * @see #update(Update)
	 */
	default int update(Supplier<Update> update) {
		return update(requireNonNull(update).get());
	}

	/**
	 * Deletes the entity with the given primary key.
	 * Performs a commit unless a transaction is open.
	 * @param key the primary key of the entity to delete
	 * @throws DatabaseException in case of a database exception
	 * @throws DeleteEntityException in case no row or multiple rows were deleted
	 */
	void delete(Entity.Key key);

	/**
	 * Deletes the entities with the given primary keys.
	 * This method respects the iteration order of the given collection by first deleting all
	 * entities of the first entityType encountered, then all entities of the next entityType encountered and so on.
	 * This allows the deletion of multiple entities forming a master detail hierarchy, by having the detail
	 * entities appear before their master entities in the collection.
	 * Performs a commit unless a transaction is open.
	 * @param keys the primary keys of the entities to delete
	 * @throws DatabaseException in case of a database exception
	 * @throws DeleteEntityException in case the number of deleted rows does not match the number of keys
	 */
	void delete(Collection<Entity.Key> keys);

	/**
	 * Deletes the entities specified by the given condition.
	 * Performs a commit unless a transaction is open.
	 * @param condition the condition specifying the entities to delete
	 * @return the number of deleted rows
	 * @throws DatabaseException in case of a database exception
	 */
	int delete(Condition condition);

	/**
	 * Selects the distinct non-null values of the given column, ordered by the column.
	 * @param column the column
	 * @param <T> the value type
	 * @return the values of the given column
	 * @throws DatabaseException in case of a database exception
	 * @see #values(Values)
	 */
	default <T> List<T> values(Column<T> column) {
		return values(Values.of(column).build());
	}

	/**
	 * Selects the distinct non-null values of the given column in the rows matching the given condition,
	 * ordered by the column.
	 * @param column the column
	 * @param condition the WHERE condition
	 * @param <T> the value type
	 * @return the values of the given column
	 * @throws DatabaseException in case of a database exception
	 * @throws IllegalArgumentException in case the condition is based on another entity type than the column
	 * @see #values(Values)
	 */
	default <T> List<T> values(Column<T> column, Condition condition) {
		return values(Values.of(column)
						.where(condition)
						.build());
	}

	/**
	 * Selects the values of a column, those in the rows {@link #select(Select)} would return with the same WHERE and
	 * HAVING conditions, the entity's select query and GROUP BY included, so aggregate columns are supported.
	 * Unless specified, the values are distinct, unless ordered by another column, and without nulls, see
	 * {@link Values#distinct()} and {@link Values#nulls()}.
	 * @param values the values to select
	 * @param <T> the value type
	 * @return the values of the column, null included in case nulls are, see {@link Values#nulls()}
	 * @throws DatabaseException in case of a database exception
	 * @see Values
	 * @see #value(Values)
	 */
	<T> List<@Nullable T> values(Values<T> values);

	/**
	 * Convenience overload accepting a {@link Values.Builder} or any {@link Supplier} of {@link Values},
	 * removing the need for a trailing {@link Values.Builder#build()} call.
	 * @param values the values supplier, typically a {@link Values.Builder}
	 * @param <T> the value type
	 * @return the values of the column, null included in case nulls are, see {@link Values.Builder#nulls(boolean)}
	 * @throws DatabaseException in case of a database exception
	 * @see #values(Values)
	 */
	default <T> List<@Nullable T> values(Supplier<Values<T>> values) {
		return values(requireNonNull(values).get());
	}

	/**
	 * Selects the value of the given column in the only row there is, an aggregate column of an entity which does not
	 * group, for example, or a column of a table holding a single row.
	 * @param column the column
	 * @param <T> the value type
	 * @return the value, null in case the value is null
	 * @throws DatabaseException in case of a database exception
	 * @throws EntityNotFoundException in case there is no row
	 * @throws MultipleEntitiesFoundException in case there is more than one row
	 * @see #value(Values)
	 */
	default <T> @Nullable T value(Column<T> column) {
		return value(Values.of(column).build());
	}

	/**
	 * Selects the value of the given column in the single row matching the given condition, as
	 * {@link #selectSingle(Condition)} selects the row, so a null value is told apart from a missing row.
	 * @param column the column
	 * @param condition the WHERE condition
	 * @param <T> the value type
	 * @return the value, null in case the value is null
	 * @throws DatabaseException in case of a database exception
	 * @throws EntityNotFoundException in case no row matches the condition
	 * @throws MultipleEntitiesFoundException in case more than one row matches the condition
	 * @throws IllegalArgumentException in case the condition is based on another entity type than the column
	 * @see #value(Values)
	 */
	default <T> @Nullable T value(Column<T> column, Condition condition) {
		return value(Values.of(column)
						.where(condition)
						.build());
	}

	/**
	 * Selects a single value, as {@link #selectSingle(Select)} selects a single entity: the one value
	 * {@link #values(Values)} selects, the defaults aside. Unless specified, the values are those in each row, not
	 * made distinct, two rows of the same value being two rows, and null included, so a null value is told apart from a
	 * missing row, see {@link Values#distinct()} and {@link Values#nulls()}. Values not distinct are not ordered,
	 * unless an order is specified, so the value of a LOB column can be selected on any database.
	 * <p>
	 * Specified as distinct, the value is the one the rows share, and ordered with a limit of one, the first.
	 * @param values the value to select
	 * @param <T> the value type
	 * @return the value, null in case the value is null
	 * @throws DatabaseException in case of a database exception
	 * @throws EntityNotFoundException in case no value is selected
	 * @throws MultipleEntitiesFoundException in case more than one value is selected
	 * @see #values(Values)
	 */
	default <T> @Nullable T value(Values<T> values) {
		List<@Nullable T> selected = values(DefaultValues.single(requireNonNull(values)));
		if (selected.isEmpty()) {
			throw new EntityNotFoundException();
		}
		if (selected.size() > 1) {
			throw new MultipleEntitiesFoundException();
		}

		return selected.get(0);
	}

	/**
	 * Convenience overload accepting a {@link Values.Builder} or any {@link Supplier} of {@link Values},
	 * removing the need for a trailing {@link Values.Builder#build()} call.
	 * @param values the values supplier, typically a {@link Values.Builder}
	 * @param <T> the value type
	 * @return the value, null in case the value is null
	 * @throws DatabaseException in case of a database exception
	 * @throws EntityNotFoundException in case no value is selected
	 * @throws MultipleEntitiesFoundException in case more than one value is selected
	 * @see #value(Values)
	 */
	default <T> @Nullable T value(Supplier<Values<T>> values) {
		return value(requireNonNull(values).get());
	}

	/**
	 * Selects an entity by key
	 * @param key the key of the entity to select
	 * @return an entity having the key {@code key}
	 * @throws DatabaseException in case of a database exception
	 * @throws EntityNotFoundException in case the entity was not found
	 * @throws MultipleEntitiesFoundException in case multiple entities were found
	 */
	Entity select(Entity.Key key);

	/**
	 * Selects a single entity based on the specified condition
	 * @param condition the condition specifying the entity to select
	 * @return the entity based on the given condition
	 * @throws DatabaseException in case of a database exception
	 * @throws EntityNotFoundException in case the entity was not found
	 * @throws MultipleEntitiesFoundException in case multiple entities were found
	 */
	Entity selectSingle(Condition condition);

	/**
	 * Selects a single entity based on the specified select
	 * @param select the select to perform
	 * @return the entity based on the given select
	 * @throws DatabaseException in case of a database exception
	 * @throws EntityNotFoundException in case the entity was not found
	 * @throws MultipleEntitiesFoundException in case multiple entities were found
	 */
	Entity selectSingle(Select select);

	/**
	 * Convenience overload accepting a {@link Select.Builder} or any {@link Supplier} of {@link Select},
	 * removing the need for a trailing {@link Select.Builder#build()} call.
	 * @param select the select supplier, typically a {@link Select.Builder}
	 * @return the entity based on the given select
	 * @throws DatabaseException in case of a database exception
	 * @throws EntityNotFoundException in case the entity was not found
	 * @throws MultipleEntitiesFoundException in case multiple entities were found
	 * @see #selectSingle(Select)
	 */
	default Entity selectSingle(Supplier<Select> select) {
		return selectSingle(requireNonNull(select).get());
	}

	/**
	 * Selects entities based on the given {@code keys}
	 * @param keys the keys used in the condition
	 * @return entities based on {@code keys}
	 * @throws DatabaseException in case of a database exception
	 */
	Collection<Entity> select(Collection<Entity.Key> keys);

	/**
	 * Selects entities based on the given condition
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "selectCondition":
	 * // Select all jazz tracks // @start region=selectCondition
	 * Entity jazz = connection.selectSingle(Genre.NAME.equalTo("Jazz"));
	 * List<Entity> jazzTracks = connection.select(Track.GENRE_FK.equalTo(jazz));
	 *
	 * // Select with composite condition
	 * List<Entity> longExpensiveTracks = connection.select(and(
	 *         Track.UNITPRICE.greaterThan(BigDecimal.valueOf(0.99)),
	 *         Track.MILLISECONDS.greaterThan(300_000))); // @end}
	 * @param condition the condition specifying which entities to select
	 * @return entities based on the given condition
	 * @throws DatabaseException in case of a database exception
	 */
	List<Entity> select(Condition condition);

	/**
	 * Selects entities based on the given select
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "select":
	 * // Select with ordering and limit // @start region=select
	 * List<Entity> recentInvoices = connection.select(
	 *         Select.where(Invoice.CUSTOMER_FK.equalTo(customer))
	 *                 .orderBy(OrderBy.descending(Invoice.DATE))
	 *                 .limit(10));
	 *
	 * // Select specific attributes only
	 * List<Entity> trackInfo = connection.select(
	 *         Select.where(Track.ALBUM_FK.equalTo(album))
	 *                 .attributes(Track.NAME, Track.MILLISECONDS));
	 *
	 * // Control foreign key fetching depth, not fetching any
	 * List<Entity> tracks = connection.select(
	 *         Select.where(Track.GENRE_FK.equalTo(genre))
	 *                 .referenceDepth(0)); // @end}
	 * @param select the select to perform
	 * @return entities based on the given select
	 * @throws DatabaseException in case of a database exception
	 */
	List<Entity> select(Select select);

	/**
	 * Convenience overload accepting a {@link Select.Builder} or any {@link Supplier} of {@link Select},
	 * removing the need for a trailing {@link Select.Builder#build()} call.
	 * @param select the select supplier, typically a {@link Select.Builder}
	 * @return entities based on the given select
	 * @throws DatabaseException in case of a database exception
	 * @see #select(Select)
	 */
	default List<Entity> select(Supplier<Select> select) {
		return select(requireNonNull(select).get());
	}

	/**
	 * Selects the entities that depend on the given entities via (non-soft) foreign keys, mapped to corresponding entityTypes
	 * @param entities the entities for which to retrieve dependencies, must be of same type
	 * @return the entities that depend on {@code entities}
	 * @throws IllegalArgumentException in case the entities are not of the same type
	 * @throws DatabaseException in case of a database exception
	 * @see ForeignKeyDefinition#soft()
	 */
	Map<EntityType, Collection<Entity>> dependencies(Collection<Entity> entities);

	/**
	 * Counts the number of rows returned based on the given count conditions
	 * @param count the count conditions
	 * @return the number of rows fitting the given count conditions
	 * @throws DatabaseException in case of a database exception
	 */
	int count(Count count);

	/**
	 * Convenience overload accepting a {@link Count.Builder} or any {@link Supplier} of {@link Count},
	 * removing the need for a trailing {@link Count.Builder#build()} call.
	 * @param count the count supplier, typically a {@link Count.Builder}
	 * @return the number of rows fitting the given count conditions
	 * @throws DatabaseException in case of a database exception
	 * @see #count(Count)
	 */
	default int count(Supplier<Count> count) {
		return count(requireNonNull(count).get());
	}

	/**
	 * Takes a ReportType object using a JDBC datasource and returns an initialized report result object
	 * @param reportType the report to fill
	 * @param parameter the report parameter
	 * @param <P> the report parameters type, nullable only where the report's is
	 * @param <R> the report result type
	 * @return the filled result object
	 * @throws DatabaseException in case of a database exception
	 * @throws is.codion.framework.domain.report.ReportException in case of a report exception
	 * @see Report#fill(java.sql.Connection, Object)
	 */
	<P extends @Nullable Object, R> R report(ReportType<P, R> reportType, P parameter);

	/**
	 * Returns a result set iterator based on the given query condition.
	 * <p><b>Remote Connection Performance:</b> When using remote connections, each call to
	 * {@link EntityResultIterator#hasNext()} and {@link EntityResultIterator#next()} involves
	 * a network round-trip. For large result sets, consider using {@link #select(Condition)}
	 * instead to load entities in a single batch.
	 * <p><b>Remote Connection Resource Management:</b> Iterators over remote connections that
	 * remain idle for longer than the configured timeout ({@code codion.server.connection.iteratorTimeout},
	 * default 5 minutes) are automatically closed server-side.
	 * <p><b>Local Connection Sharing:</b> A local iterator drives a live result set outside the connection
	 * monitor, so do not perform other operations on the same connection while iterating, and on databases whose
	 * cursors do not survive a commit (such as PostgreSQL) wrap the iteration in a transaction to keep the cursor open.
	 * Closing a local iterator commits, once no other iterator is open on the connection, unless a transaction is open
	 * or the select is for update.
	 * <p>Always use try-with-resources to ensure proper cleanup:
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "iteratorCondition":
	 * try (EntityResultIterator iterator = connection.iterator(condition)) { // @start region=iteratorCondition
	 *   while (iterator.hasNext()) {
	 *     Entity entity = iterator.next();
	 *     // process entity
	 *   }
	 * } // @end}
	 * @param condition the query condition
	 * @return an iterator for the given query condition
	 * @throws DatabaseException in case of a database exception, or in case of a communication exception with remote connections
	 * @throws UnsupportedOperationException in case of an HTTP connection, which does not support iteration
	 * @see #select(Condition)
	 */
	EntityResultIterator iterator(Condition condition);

	/**
	 * Returns a result set iterator based on the given select.
	 * <p><b>Remote Connection Performance:</b> When using remote connections, each call to
	 * {@link EntityResultIterator#hasNext()} and {@link EntityResultIterator#next()} involves
	 * a network round-trip. For large result sets, consider using {@link #select(Select)}
	 * instead to load entities in a single batch.
	 * <p><b>Remote Connection Resource Management:</b> Iterators over remote connections that
	 * remain idle for longer than the configured timeout ({@code codion.server.connection.iteratorTimeout},
	 * default 5 minutes) are automatically closed server-side.
	 * <p><b>Local Connection Sharing:</b> A local iterator drives a live result set outside the connection
	 * monitor, so do not perform other operations on the same connection while iterating, and on databases whose
	 * cursors do not survive a commit (such as PostgreSQL) wrap the iteration in a transaction to keep the cursor open.
	 * Closing a local iterator commits, once no other iterator is open on the connection, unless a transaction is open
	 * or the select is for update.
	 * <p>Always use try-with-resources to ensure proper cleanup:
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "iteratorSelect":
	 * try (EntityResultIterator iterator = connection.iterator(select)) { // @start region=iteratorSelect
	 *   while (iterator.hasNext()) {
	 *     Entity entity = iterator.next();
	 *     // process entity
	 *   }
	 * } // @end}
	 * @param select the query select
	 * @return an iterator for the given query select
	 * @throws DatabaseException in case of a database exception, or in case of a communication exception with remote connections
	 * @throws UnsupportedOperationException in case of an HTTP connection, which does not support iteration
	 * @see #select(Select)
	 */
	EntityResultIterator iterator(Select select);

	/**
	 * Convenience overload accepting a {@link Select.Builder} or any {@link Supplier} of {@link Select},
	 * removing the need for a trailing {@link Select.Builder#build()} call.
	 * @param select the select supplier, typically a {@link Select.Builder}
	 * @return an iterator for the given query select
	 * @throws DatabaseException in case of a database exception, or in case of a communication exception with remote connections
	 * @see #iterator(Select)
	 */
	default EntityResultIterator iterator(Supplier<Select> select) {
		return iterator(requireNonNull(select).get());
	}

	/**
	 * Executes the given {@link Transactional} instance within a transaction on the given connection, committing on success and rolling back on exception.
	 * Any {@link DatabaseException}s, {@link RuntimeException}s or {@link Error}s encountered are rethrown, other exceptions are rethrown wrapped in a {@link RuntimeException},
	 * an {@link EntityValidationException} in an {@link UncheckedEntityValidationException}.
	 * Should the rollback fail, its exception is added to the one rethrown as a suppressed exception.
	 * A deadlock fails the transaction even if its exception is caught, see {@link #startTransaction()}.
	 * <p>
	 * If a transaction is already open on the connection, the code is executed within the existing transaction
	 * without starting a new one. The outermost caller controls the transaction boundary (commit/rollback).
	 * This allows nested calls without requiring explicit transaction state checks.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "transaction":
	 * EntityConnection.transaction(connection, () -> { // @start region=transaction
	 *   // Delete the playlist tracks
	 *   connection.delete(PlaylistTrack.PLAYLIST_FK.in(playlists));
	 *   // Then delete the playlists
	 *   connection.delete(primaryKeys(playlists));
	 * }); // @end}
	 * @param connection the connection to use
	 * @param transactional the transactional to run
	 * @throws DatabaseException in case of a database exception
	 * @throws RuntimeException in case of exceptions other than {@link DatabaseException}
	 */
	static void transaction(EntityConnection connection, Transactional transactional) {
		requireNonNull(connection);
		requireNonNull(transactional);
		transaction(connection, () -> {
			transactional.execute();
			return null;
		});
	}

	/**
	 * Executes the given {@link TransactionalResult} instance within a transaction on the given connection, committing on success and rolling back on exception.
	 * Any {@link DatabaseException}s, {@link RuntimeException}s or {@link Error}s encountered are rethrown, other exceptions are rethrown wrapped in a {@link RuntimeException},
	 * an {@link EntityValidationException} in an {@link UncheckedEntityValidationException}.
	 * Should the rollback fail, its exception is added to the one rethrown as a suppressed exception.
	 * A deadlock fails the transaction even if its exception is caught, see {@link #startTransaction()}.
	 * <p>
	 * If a transaction is already open on the connection, the code is executed within the existing transaction
	 * without starting a new one. The outermost caller controls the transaction boundary (commit/rollback).
	 * This allows nested calls without requiring explicit transaction state checks.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "transactionResult":
	 * Entity randomPlaylist = EntityConnection.transaction(connection, () -> // @start region=transactionResult
	 *         connection.execute(Playlist.RANDOM_PLAYLIST, parameters)); // @end}
	 * @param <T> the result type, nullable only where the transactional's is
	 * @param connection the connection to use
	 * @param transactional the transactional to run
	 * @return the result of the transactional
	 * @throws DatabaseException in case of a database exception
	 * @throws RuntimeException in case of exceptions other than {@link DatabaseException}
	 */
	static <T extends @Nullable Object> T transaction(EntityConnection connection, TransactionalResult<T> transactional) {
		requireNonNull(connection);
		requireNonNull(transactional);
		if (connection.transactionOpen()) {
			try {
				return transactional.execute();
			}
			catch (Throwable e) {
				throw Rollback.unchecked(e);
			}
		}
		connection.startTransaction();
		try {
			T result = transactional.execute();
			connection.commitTransaction();

			return result;
		}
		catch (Throwable e) {
			throw Rollback.after(e, connection::rollbackTransaction);
		}
	}

	/**
	 * Executes the given {@link Transactional} instance in a savepoint, in the transaction open on the given connection,
	 * releasing the savepoint on success and rolling back to it on exception, a failing release included, the transaction
	 * remaining open either way, although one failed by a deadlock can only be rolled back, see {@link #startTransaction()}.
	 * Any {@link DatabaseException}s, {@link RuntimeException}s or {@link Error}s encountered are rethrown, other exceptions
	 * are rethrown wrapped in a {@link RuntimeException}, an {@link EntityValidationException} in an
	 * {@link UncheckedEntityValidationException}. Should the rollback fail, its exception is added to the one rethrown
	 * as a suppressed exception.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "savepoint":
	 * EntityConnection.transaction(connection, () -> { // @start region=savepoint
	 *   for (Entity playlistTrack : playlistTracks) {
	 *     try {
	 *       // Rolled back on failure, the transaction carrying on
	 *       EntityConnection.savepoint(connection, () -> connection.insert(playlistTrack));
	 *     }
	 *     catch (UniqueConstraintException e) {
	 *       // Already on the playlist, skipped
	 *     }
	 *   }
	 * }); // @end}
	 * @param connection the connection to use
	 * @param transactional the transactional to run
	 * @throws IllegalStateException in case a transaction is not open
	 * @throws DatabaseException in case of a database exception
	 * @throws RuntimeException in case of exceptions other than {@link DatabaseException}
	 * @see #savepoint()
	 */
	static void savepoint(EntityConnection connection, Transactional transactional) {
		requireNonNull(connection);
		requireNonNull(transactional);
		savepoint(connection, () -> {
			transactional.execute();
			return null;
		});
	}

	/**
	 * Executes the given {@link TransactionalResult} instance in a savepoint, in the transaction open on the given connection,
	 * releasing the savepoint on success and rolling back to it on exception, a failing release included, the transaction
	 * remaining open either way, although one failed by a deadlock can only be rolled back, see {@link #startTransaction()}.
	 * Any {@link DatabaseException}s, {@link RuntimeException}s or {@link Error}s encountered are rethrown, other exceptions
	 * are rethrown wrapped in a {@link RuntimeException}, an {@link EntityValidationException} in an
	 * {@link UncheckedEntityValidationException}. Should the rollback fail, its exception is added to the one rethrown
	 * as a suppressed exception.
	 * @param <T> the result type, nullable only where the transactional's is
	 * @param connection the connection to use
	 * @param transactional the transactional to run
	 * @return the result of the transactional
	 * @throws IllegalStateException in case a transaction is not open
	 * @throws DatabaseException in case of a database exception
	 * @throws RuntimeException in case of exceptions other than {@link DatabaseException}
	 * @see #savepoint()
	 */
	static <T extends @Nullable Object> T savepoint(EntityConnection connection, TransactionalResult<T> transactional) {
		requireNonNull(connection);
		requireNonNull(transactional);
		Savepoint savepoint = connection.savepoint();
		try {
			T result = transactional.execute();
			connection.release(savepoint);

			return result;
		}
		catch (Throwable e) {
			throw Rollback.after(e, () -> connection.rollback(savepoint));
		}
	}

	/**
	 * A scoped query cache. Closing clears the cache and disables caching.
	 * Closing an already closed instance has no effect.
	 * @see EntityConnection#cacheQueries()
	 */
	interface QueryCache extends AutoCloseable {

		@Override
		void close();
	}

	/**
	 * <p>A savepoint in the transaction it was set in, valid until rolled back to or released, or until the
	 * transaction ends, see {@link EntityConnection#savepoint()}.
	 * <p>A token, identifying the savepoint by its {@link #id()}: one set via a remote connection is set by the
	 * server, the token passed between the two, which is what {@link #savepoint(UUID)} is for.
	 */
	interface Savepoint {

		/**
		 * @return the id identifying this savepoint
		 */
		UUID id();

		/**
		 * Note that a savepoint identifies one set by a connection, which refuses any other.
		 * @param id the id
		 * @return a {@link Savepoint} with the given id
		 */
		static Savepoint savepoint(UUID id) {
			return new DefaultSavepoint(id);
		}
	}

	/**
	 * Specifies an action to be executed within a transaction.
	 */
	@FunctionalInterface
	interface Transactional {

		/**
		 * Executes this transactional.
		 * @throws Exception in case of an exception
		 */
		void execute() throws Exception;
	}

	/**
	 * Specifies an action to be executed within a transaction producing a result.
	 * <p>
	 * The result's nullness is the type argument's, carried through to the caller of
	 * {@link #transaction(EntityConnection, TransactionalResult)} and {@link #savepoint(EntityConnection, TransactionalResult)}:
	 * a lambda returning a non-null value yields a non-null result, one which may return null a nullable one.
	 * @param <T> the result type, nullable where the transactional may return null
	 */
	@FunctionalInterface
	interface TransactionalResult<T extends @Nullable Object> {

		/**
		 * Executes this transactional.
		 * @return the result
		 * @throws Exception in case of an exception
		 */
		T execute() throws Exception;
	}

	/**
	 * An interface encapsulating select query parameters.
	 * A factory for {@link Builder} instances via
	 * {@link Select#all(EntityType)}, {@link Select#where(Condition)} and {@link Select#having(Condition)}.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "selectInterface":
	 * // Simple select with condition // @start region=selectInterface
	 * List<Entity> metalTracks = connection.select(
	 *         Select.where(Track.GENRE_FK.equalTo(metal)));
	 *
	 * // Complex select with multiple options
	 * List<Entity> tracks = connection.select(
	 *         Select.where(Track.ALBUM_FK.equalTo(album))
	 *                 .orderBy(OrderBy.ascending(Track.NAME))
	 *                 .attributes(Track.NAME, Track.MILLISECONDS, Track.COMPOSER)
	 *                 .limit(50)
	 *                 .referenceDepth(Track.GENRE_FK, 0) // Don't fetch the genre
	 *                 .referenceDepth(Track.MEDIATYPE_FK, 1)); // Fetch the media type
	 *
	 * // Select for update, failing at once if another transaction holds the row
	 * Entity invoice = connection.selectSingle(
	 *         Select.where(Invoice.ID.equalTo(invoiceId))
	 *                 .forUpdate(Lock.NOWAIT)); // @end}
	 */
	interface Select {

		/**
		 * @return the WHERE condition
		 */
		Condition where();

		/**
		 * @return the HAVING condition
		 */
		Condition having();

		/**
		 * @return the {@link OrderBy} for this condition, an empty Optional if none is specified
		 */
		Optional<OrderBy> orderBy();

		/**
		 * @return the LIMIT to use for the given condition, an empty Optional for no limit
		 */
		OptionalInt limit();

		/**
		 * @return the OFFSET to use for the given condition, an empty Optional for no offset
		 */
		OptionalInt offset();

		/**
		 * @return how a row locked by another transaction is treated if this select locks the result FOR UPDATE,
		 * an empty Optional if it does not
		 * @see Builder#forUpdate(Lock)
		 */
		Optional<Lock> forUpdate();

		/**
		 * @return the query timeout in seconds, an empty {@link OptionalInt} if none has been
		 * specified, in which case the connection's default query timeout is used (only applicable to local connections)
		 * @see Builder#timeout(int)
		 */
		OptionalInt timeout();

		/**
		 * @return the global reference depth limit for this condition, an empty Optional if none has been specified
		 */
		OptionalInt referenceDepth();

		/**
		 * Returns the number of levels of foreign key values to fetch, with 0 meaning the referenced entity
		 * should not be fetched, -1 no limit and an empty Optional if the global limit should be used ({@link #referenceDepth()}).
		 * @param foreignKey the foreign key
		 * @return the number of levels of foreign key values to fetch
		 */
		OptionalInt referenceDepth(ForeignKey foreignKey);

		/**
		 * Returns a map containing the number of levels of foreign key values to fetch per foreign key,
		 * with 0 meaning no referenced entities should be fetched, -1 no limit.
		 * @return a map containing the number of levels of foreign key values to fetch for each foreign key
		 */
		Map<ForeignKey, Integer> foreignKeyReferenceDepths();

		/**
		 * Returns the explicit attributes specified for this select, if any.
		 * An empty collection indicates that default attributes should be used (those marked with {@code .selected(true)}).
		 * <p>
		 * The final set of attributes is computed as: {@code (attributes ∪ include) \ exclude},
		 * where {@code attributes} defaults to the entity's selected attributes when empty.
		 * @return the explicit attributes to include in the query result,
		 * an empty Collection if defaults should be used
		 * @see #include()
		 * @see #exclude()
		 */
		Collection<Attribute<?>> attributes();

		/**
		 * Returns the attributes to include in addition to those specified via {@link #attributes()}.
		 * If {@link #attributes()} is empty, these are added to the default selected attributes.
		 * <p>
		 * This is useful for including lazy-loaded attributes ({@code .selected(false)}) without
		 * having to explicitly list all default attributes.
		 * <p>
		 * Note that attributes required by included foreign keys cannot be excluded, even if listed
		 * in {@link #exclude()}, as foreign keys need their reference columns to function.
		 * {@snippet class = "is.codion.demos.world.javadoc.EntityConnectionSnippets" region = "include":
		 * // Include a lazy blob column along with all defaults // @start region=include
		 * List<Entity> countries = connection.select(
		 *         Select.all(Country.TYPE)
		 *                 .include(Country.FLAG)); // FLAG is .selected(false)
		 *
		 * // Include a lazy column with explicit attributes
		 * List<Entity> flags = connection.select(
		 *         Select.all(Country.TYPE)
		 *                 .attributes(Country.CODE, Country.NAME)
		 *                 .include(Country.FLAG)); // @end}
		 * @return the attributes to include in addition to the base set
		 * @see #attributes()
		 * @see #exclude()
		 */
		Collection<Attribute<?>> include();

		/**
		 * Returns the attributes to exclude from the query result.
		 * These are removed from the final attribute set after applying {@link #attributes()} and {@link #include()}.
		 * <p>
		 * Note that primary key attributes are always included regardless of exclusions,
		 * and attributes required by included foreign keys cannot be excluded.
		 * {@snippet class = "is.codion.demos.world.javadoc.EntityConnectionSnippets" region = "exclude":
		 * // Exclude an expensive subquery column // @start region=exclude
		 * List<Entity> countries = connection.select(
		 *         Select.all(Country.TYPE)
		 *                 .exclude(Country.NO_OF_CITIES));
		 *
		 * // Include a lazy column, exclude others
		 * List<Entity> flags = connection.select(
		 *         Select.all(Country.TYPE)
		 *                 .include(Country.FLAG)
		 *                 .exclude(Country.NO_OF_CITIES, Country.NO_OF_LANGUAGES)); // @end}
		 * @return the attributes to exclude from the query result
		 * @see #attributes()
		 * @see #include()
		 */
		Collection<Attribute<?>> exclude();

		/**
		 * Returns a builder initialized with everything this {@link Select} specifies, both conditions included,
		 * so that building it as it is returns a {@link Select} equal to this one.
		 * This instance is unaffected by what is done with the builder.
		 * @return a {@link CopyBuilder} initialized from this {@link Select} instance
		 */
		CopyBuilder copy();

		/**
		 * Builds a {@link Select}.
		 */
		interface Builder extends Supplier<Select> {

			/**
			 * Sets the {@link OrderBy} for this condition
			 * @param orderBy the {@link OrderBy} to use when applying this condition
			 * @return this builder instance
			 */
			Builder orderBy(@Nullable OrderBy orderBy);

			/**
			 * @param limit the LIMIT to use for this condition, null for no limit
			 * @return this builder instance
			 */
			Builder limit(@Nullable Integer limit);

			/**
			 * @param offset the OFFSET to use for this condition, null for no offset
			 * @return this builder instance
			 */
			Builder offset(@Nullable Integer offset);

			/**
			 * Marks the Select instance as a FOR UPDATE query, this means the resulting rows
			 * will be locked by the given connection until unlocked by running another (non-select for update)
			 * query on the same connection or performing an update.
			 * Note that marking this Select instance as for update, sets the {@link #referenceDepth(int)} to zero, which can
			 * then be modified by setting it after setting forUpdate.
			 * @param lock how a row locked by another transaction is treated, {@link Lock#WAIT} waiting for it,
			 * {@link Lock#NOWAIT} failing at once, where the database supports it
			 * @return this builder instance
			 */
			Builder forUpdate(Lock lock);

			/**
			 * Limit the levels of foreign keys to fetch, for every foreign key encountered while fetching the
			 * referenced entities, overriding the depth the foreign keys themselves specify.
			 * <p>
			 * Note that a foreign key specifying a reference depth of 0 is never populated automatically and is
			 * therefore not affected, it must be asked for explicitly via {@link #referenceDepth(ForeignKey, int)}.
			 * <p>
			 * <b>Warning:</b> Using unlimited depth (-1) when the actual data contains circular references
			 * will cause infinite recursion and stack overflow errors. Self-referential foreign keys are safe
			 * with unlimited depth as long as the data forms a tree without cycles (e.g., hierarchical org charts).
			 * @param referenceDepth the foreign key reference depth limit, -1 for unlimited (use with caution)
			 * @return this builder instance
			 */
			Builder referenceDepth(int referenceDepth);

			/**
			 * Limits the levels of foreign key values to fetch for a specific foreign key,
			 * with 0 meaning the referenced entity should not be fetched and -1 unlimited depth.
			 * <p>
			 * Applies wherever the foreign key occurs while fetching the referenced entities, not merely to the
			 * entities being selected, and overrides both the depth the foreign key specifies and the depth
			 * specified for this select as a whole.
			 * <p>
			 * <b>Caution:</b> Unlimited depth (-1) can cause infinite recursion with self-referential
			 * or circular foreign key relationships. Use bounded depth for safety.
			 * @param foreignKey the foreign key
			 * @param referenceDepth the number of levels of foreign key values to fetch for the given key
			 * @return this builder instance
			 */
			Builder referenceDepth(ForeignKey foreignKey, int referenceDepth);

			/**
			 * Sets the attributes to include in the query result. An empty array means the default attributes
			 * should be used (those marked with {@code .selected(true)}).
			 * Note that primary key attribute values are always included.
			 * @param attributes the attributes to include
			 * @param <T> the attribute type
			 * @return this builder instance
			 */
			<T extends Attribute<?>> Builder attributes(T... attributes);

			/**
			 * Sets the attributes to include in the query result. An empty Collection means the default attributes
			 * should be used (those marked with {@code .selected(true)}).
			 * Note that primary key attribute values are always included.
			 * @param attributes the attributes to include
			 * @return this builder instance
			 */
			Builder attributes(Collection<? extends Attribute<?>> attributes);

			/**
			 * Specifies additional attributes to include in the query result beyond those in {@link #attributes()}.
			 * If {@link #attributes()} is empty, these are added to the default selected attributes.
			 * <p>
			 * This is particularly useful for including lazy-loaded attributes (defined with {@code .selected(false)})
			 * without having to explicitly list all default attributes.
			 * <p>
			 * The final attribute set is: {@code (attributes ∪ include) \ exclude}
			 * {@snippet class = "is.codion.demos.world.javadoc.EntityConnectionSnippets" region = "builderInclude":
			 * // Include the lazy FLAG column with all defaults // @start region=builderInclude
			 * Select.all(Country.TYPE)
			 *         .include(Country.FLAG);
			 *
			 * // Include the lazy column with specific attributes
			 * Select.all(Country.TYPE)
			 *         .attributes(Country.CODE, Country.NAME)
			 *         .include(Country.FLAG); // @end}
			 * @param attributes the attributes to include in addition to the base set
			 * @param <T> the attribute type
			 * @return this builder instance
			 * @see #attributes(Attribute[])
			 * @see #exclude(Attribute[])
			 */
			<T extends Attribute<?>> Builder include(T... attributes);

			/**
			 * Specifies additional attributes to include in the query result beyond those in {@link #attributes()}.
			 * If {@link #attributes()} is empty, these are added to the default selected attributes.
			 * <p>
			 * This is particularly useful for including lazy-loaded attributes (defined with {@code .selected(false)})
			 * without having to explicitly list all default attributes.
			 * <p>
			 * The final attribute set is: {@code (attributes ∪ include) \ exclude}
			 * @param attributes the attributes to include in addition to the base set
			 * @return this builder instance
			 * @see #attributes(Collection)
			 * @see #exclude(Collection)
			 */
			Builder include(Collection<? extends Attribute<?>> attributes);

			/**
			 * Specifies attributes to exclude from the query result.
			 * These are removed from the final attribute set after applying {@link #attributes()} and {@link #include()}.
			 * <p>
			 * Note that primary key attributes are always included regardless of exclusions.
			 * Additionally, attributes required by included foreign keys cannot be excluded,
			 * as foreign keys need their reference columns to function properly.
			 * <p>
			 * The final attribute set is: {@code (attributes ∪ include) \ exclude}
			 * {@snippet class = "is.codion.demos.world.javadoc.EntityConnectionSnippets" region = "builderExclude":
			 * // Exclude the expensive subquery columns // @start region=builderExclude
			 * Select.all(Country.TYPE)
			 *         .exclude(Country.NO_OF_CITIES, Country.NO_OF_LANGUAGES);
			 *
			 * // Include lazy, exclude others
			 * Select.all(Country.TYPE)
			 *         .include(Country.FLAG)
			 *         .exclude(Country.NO_OF_CITIES, Country.NO_OF_LANGUAGES); // @end}
			 * @param attributes the attributes to exclude from the query result
			 * @param <T> the attribute type
			 * @return this builder instance
			 * @see #attributes(Attribute[])
			 * @see #include(Attribute[])
			 */
			<T extends Attribute<?>> Builder exclude(T... attributes);

			/**
			 * Specifies attributes to exclude from the query result.
			 * These are removed from the final attribute set after applying {@link #attributes()} and {@link #include()}.
			 * <p>
			 * Note that primary key attributes are always included regardless of exclusions.
			 * Additionally, attributes required by included foreign keys cannot be excluded,
			 * as foreign keys need their reference columns to function properly.
			 * <p>
			 * The final attribute set is: {@code (attributes ∪ include) \ exclude}
			 * @param attributes the attributes to exclude from the query result
			 * @return this builder instance
			 * @see #attributes(Collection)
			 * @see #include(Collection)
			 */
			Builder exclude(Collection<? extends Attribute<?>> attributes);

			/**
			 * By default no per-select timeout is specified and the connection's query timeout is used.
			 * @param timeout the query timeout in seconds, 0 for no timeout
			 * @return this builder instance
			 */
			Builder timeout(int timeout);

			/**
			 * The HAVING condition. Note that this condition
			 * must be based on aggregate function columns
			 * @param having the HAVING condition
			 * @return this builder instance
			 * @throws IllegalArgumentException in case the condition is based on another entity type than the WHERE condition
			 * @see ColumnDefinition#aggregate()
			 */
			Builder having(Condition having);

			@Override
			default Select get() {
				return build();
			}

			/**
			 * @return a new {@link Select} instance based on this builder
			 */
			Select build();
		}

		/**
		 * Builds a {@link Select} based on another one, see {@link Select#copy()}.
		 * The only builder which replaces a WHERE condition, and it does so before anything else is specified:
		 * {@link #where(Condition)} is not available once a method of {@link Builder} has been called,
		 * those returning a {@link Builder}.
		 */
		interface CopyBuilder extends Builder {

			/**
			 * Replaces the WHERE condition of the {@link Select} being copied.
			 * @param where the WHERE condition
			 * @return this builder instance
			 * @throws IllegalArgumentException in case the condition is not based on the entity type of the {@link Select} being copied
			 */
			CopyBuilder where(Condition where);

			/**
			 * Replaces the HAVING condition of the {@link Select} being copied.
			 * @param having the HAVING condition
			 * @return this builder instance
			 * @throws IllegalArgumentException in case the condition is not based on the entity type of the {@link Select} being copied
			 */
			@Override
			CopyBuilder having(Condition having);
		}

		/**
		 * @param entityType the entity type
		 * @return a new {@link Builder} instance
		 */
		static Builder all(EntityType entityType) {
			Condition all = Condition.all(requireNonNull(entityType));

			return new DefaultBuilder(all, all);
		}

		/**
		 * @param condition the WHERE condition
		 * @return a new {@link Builder} instance
		 */
		static Builder where(Condition condition) {
			return new DefaultBuilder(requireNonNull(condition), Condition.all(condition.entityType()));
		}

		/**
		 * @param condition the HAVING condition
		 * @return a new {@link Builder} instance
		 */
		static Builder having(Condition condition) {
			return new DefaultBuilder(Condition.all(requireNonNull(condition).entityType()), condition);
		}
	}

	/**
	 * An interface encapsulating a where clause along with columns and their associated values for update.
	 * A factory for {@link Builder} instances via
	 * {@link Update#all(EntityType)}, {@link Update#where(Condition)}.
	 */
	interface Update {

		/**
		 * @return the WHERE condition
		 */
		Condition where();

		/**
		 * @return an unmodifiable view of the new values mapped to their respective columns
		 */
		Map<Column<?>, Object> values();

		/**
		 * Builds an {@link Update}.
		 */
		interface Builder extends Supplier<Update> {

			/**
			 * Adds a column value to update
			 * @param column the column
			 * @param value the new value
			 * @param <T> the value type
			 * @return this builder
			 * @throws IllegalStateException in case a value has already been added for the given column
			 * @throws IllegalArgumentException in case {@code value} is of a type incompatible with the column
			 */
			<T> Builder set(Column<T> column, @Nullable T value);

			@Override
			default Update get() {
				return build();
			}

			/**
			 * @return a new {@link Update} instance based on this builder
			 * @throws IllegalStateException in case no values have been specified
			 */
			Update build();
		}

		/**
		 * @param entityType the entity type
		 * @return a {@link Builder} instance
		 */
		static Builder all(EntityType entityType) {
			return new DefaultUpdate.DefaultBuilder(Condition.all(entityType));
		}

		/**
		 * @param condition the WHERE condition
		 * @return a {@link Builder} instance
		 */
		static Builder where(Condition condition) {
			return new DefaultUpdate.DefaultBuilder(condition);
		}
	}

	/**
	 * An interface encapsulating count query parameters.
	 * A factory for {@link Count.Builder} instances via {@link Count#all(EntityType)},
	 * {@link Count#where(Condition)} and {@link Count#having(Condition)}.
	 */
	interface Count {

		/**
		 * @return the WHERE condition
		 */
		Condition where();

		/**
		 * @return the HAVING condition
		 */
		Condition having();

		/**
		 * Builds a {@link Count} instance.
		 */
		interface Builder extends Supplier<Count> {

			/**
			 * The HAVING condition. Note that this condition
			 * must be based on aggregate function columns
			 * @param having the HAVING condition
			 * @return this builder instance
			 * @throws IllegalArgumentException in case the condition is based on another entity type than the WHERE condition
			 * @see ColumnDefinition#aggregate()
			 */
			Builder having(Condition having);

			@Override
			default Count get() {
				return build();
			}

			/**
			 * @return a new {@link Count} instance based on this builder
			 */
			Count build();
		}

		/**
		 * @param entityType the entity type
		 * @return a new {@link Builder} instance
		 */
		static Builder all(EntityType entityType) {
			Condition all = Condition.all(requireNonNull(entityType));

			return new DefaultCount.DefaultBuilder(all, all);
		}

		/**
		 * @param where the WHERE condition
		 * @return a new {@link Builder} instance
		 */
		static Builder where(Condition where) {
			return new DefaultCount.DefaultBuilder(requireNonNull(where), Condition.all(where.entityType()));
		}

		/**
		 * @param having the HAVING condition
		 * @return a new {@link Builder} instance
		 */
		static Builder having(Condition having) {
			return new DefaultCount.DefaultBuilder(Condition.all(requireNonNull(having).entityType()), having);
		}
	}

	/**
	 * An interface encapsulating the parameters of a column value query, see {@link EntityConnection#values(Values)}
	 * and {@link EntityConnection#value(Values)}.
	 * <p>
	 * The values are those of the column in the rows {@link EntityConnection#select(Select)} would return with the same
	 * WHERE and HAVING conditions: the entity's select query and GROUP BY apply as they are, so aggregate columns are
	 * supported. Unless specified, {@link EntityConnection#values(Values)} selects distinct values without nulls,
	 * ordered by the column, and {@link EntityConnection#value(Values)} the value in each row, null included. An
	 * aggregate column of an entity which does not group has a single value, none if the HAVING condition excludes it,
	 * neither made distinct nor ordered.
	 * <p>
	 * A factory for {@link Builder} instances via {@link Values#of(Column)}.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "valuesInterface":
	 * // The distinct states of the customers in the USA // @start region=valuesInterface
	 * List<String> states = connection.values(
	 *         Values.of(Customer.STATE)
	 *                 .where(Customer.COUNTRY.equalTo("USA")));
	 *
	 * // The dates of a customer's ten latest invoices, not distinct
	 * List<LocalDate> dates = connection.values(
	 *         Values.of(Invoice.DATE)
	 *                 .where(Invoice.CUSTOMER_FK.equalTo(customer))
	 *                 .distinct(false)
	 *                 .orderBy(OrderBy.descending(Invoice.DATE))
	 *                 .limit(10)); // @end}
	 * @param <T> the value type
	 */
	interface Values<T> {

		/**
		 * @return the column
		 */
		Column<T> column();

		/**
		 * @return the WHERE condition
		 */
		Condition where();

		/**
		 * @return the HAVING condition
		 */
		Condition having();

		/**
		 * @return true if only distinct values are selected, an empty Optional if not specified, in which case
		 * {@link EntityConnection#values(Values)} selects distinct values, unless ordered by another column, which
		 * distinct values can not be, and {@link EntityConnection#value(Values)} the value in each row
		 */
		Optional<Boolean> distinct();

		/**
		 * @return true if null values are included, an empty Optional if not specified, in which case
		 * {@link EntityConnection#values(Values)} leaves them out and {@link EntityConnection#value(Values)} includes them
		 */
		Optional<Boolean> nulls();

		/**
		 * @return the {@link OrderBy}, an empty Optional if none is specified, in which case distinct values are
		 * ordered by the column, ascending, and values not distinct are not ordered
		 */
		Optional<OrderBy> orderBy();

		/**
		 * @return the LIMIT, an empty Optional for no limit
		 */
		OptionalInt limit();

		/**
		 * @return the OFFSET, an empty Optional for no offset
		 */
		OptionalInt offset();

		/**
		 * @return the query timeout in seconds, an empty {@link OptionalInt} if none has been
		 * specified, in which case the connection's default query timeout is used (only applicable to local connections)
		 * @see Builder#timeout(int)
		 */
		OptionalInt timeout();

		/**
		 * Builds a {@link Values} instance.
		 * @param <T> the value type
		 */
		interface Builder<T> extends Supplier<Values<T>> {

			/**
			 * @param where the WHERE condition
			 * @return this builder instance
			 * @throws IllegalArgumentException in case the condition is based on another entity type than the column
			 */
			Builder<T> where(Condition where);

			/**
			 * The HAVING condition. Note that this condition
			 * must be based on aggregate function columns
			 * @param having the HAVING condition
			 * @return this builder instance
			 * @throws IllegalArgumentException in case the condition is based on another entity type than the column
			 * @see ColumnDefinition#aggregate()
			 */
			Builder<T> having(Condition having);

			/**
			 * Not specified by default, see {@link Values#distinct()}.
			 * <p>
			 * Note that the values of a LOB column, a {@code byte[]} column for example, should be selected by
			 * {@link EntityConnection#values(Values)} with {@code distinct(false)}, distinct values being ordered by
			 * default, and Oracle, Db2, Derby and HSQLDB refusing to compare LOBs, as DISTINCT and ORDER BY require.
			 * @param distinct true if only distinct values should be selected
			 * @return this builder instance
			 */
			Builder<T> distinct(boolean distinct);

			/**
			 * Not specified by default, see {@link Values#nulls()}.
			 * @param nulls true if null values should be included
			 * @return this builder instance
			 */
			Builder<T> nulls(boolean nulls);

			/**
			 * Distinct values can only be ordered by the column itself, most databases refusing to order
			 * distinct values by another column, so values ordered by another column are not made distinct,
			 * unless specified, see {@link #build()}.
			 * @param orderBy the {@link OrderBy}, null for the default, see {@link Values#orderBy()}
			 * @return this builder instance
			 */
			Builder<T> orderBy(@Nullable OrderBy orderBy);

			/**
			 * @param limit the LIMIT, null for no limit
			 * @return this builder instance
			 */
			Builder<T> limit(@Nullable Integer limit);

			/**
			 * @param offset the OFFSET, null for no offset
			 * @return this builder instance
			 */
			Builder<T> offset(@Nullable Integer offset);

			/**
			 * By default no per-query timeout is specified and the connection's query timeout is used.
			 * @param timeout the query timeout in seconds, 0 for no timeout
			 * @return this builder instance
			 */
			Builder<T> timeout(int timeout);

			@Override
			default Values<T> get() {
				return build();
			}

			/**
			 * @return a new {@link Values} instance based on this builder
			 * @throws IllegalStateException in case the values are specified as distinct and ordered by another column
			 */
			Values<T> build();
		}

		/**
		 * @param column the column
		 * @param <T> the value type
		 * @return a new {@link Builder} instance, selecting the values of the given column in all rows
		 */
		static <T> Builder<T> of(Column<T> column) {
			return new DefaultValues.DefaultBuilder<>(column);
		}
	}
}
