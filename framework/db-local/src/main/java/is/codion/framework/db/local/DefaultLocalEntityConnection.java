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
package is.codion.framework.db.local;

import is.codion.common.db.database.Database;
import is.codion.common.db.database.Database.Lock;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.ErrorType;
import is.codion.common.db.exception.Operation;
import is.codion.common.utilities.exceptions.Exceptions;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityResultIterator;
import is.codion.framework.db.exception.DeleteEntityException;
import is.codion.framework.db.exception.EntityModifiedException;
import is.codion.framework.db.exception.EntityNotFoundException;
import is.codion.framework.db.exception.InsertEntityException;
import is.codion.framework.db.exception.MultipleEntitiesFoundException;
import is.codion.framework.db.exception.UpdateEntityException;
import is.codion.framework.db.local.tracer.MethodTracer;
import is.codion.framework.domain.Domain;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKey.Reference;
import is.codion.framework.domain.entity.attribute.ForeignKeyDefinition;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.operation.FunctionType;
import is.codion.framework.domain.operation.ProcedureType;
import is.codion.framework.domain.report.ReportType;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BinaryOperator;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static is.codion.common.db.exception.DatabaseException.SQL_STATE_NO_DATA;
import static is.codion.common.db.exception.Operation.*;
import static is.codion.framework.db.EntityConnection.Select.where;
import static is.codion.framework.db.local.Queries.*;
import static is.codion.framework.domain.entity.Entity.Key;
import static is.codion.framework.domain.entity.Entity.Key.groupByType;
import static is.codion.framework.domain.entity.Entity.groupByType;
import static is.codion.framework.domain.entity.Entity.originalPrimaryKeys;
import static is.codion.framework.domain.entity.Entity.primaryKeys;
import static is.codion.framework.domain.entity.attribute.ForeignKeyDefinition.REFERENCE_DEPTH;
import static is.codion.framework.domain.entity.condition.Condition.*;
import static java.lang.String.format;
import static java.util.Collections.*;
import static java.util.Objects.requireNonNull;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.*;

final class DefaultLocalEntityConnection implements LocalEntityConnection, ConnectionHolder, MethodTracer.Traceable {

	private static final Logger LOG = LoggerFactory.getLogger(DefaultLocalEntityConnection.class);
	// A function's parameter may be all of its data
	static final int MAX_LOGGED_VALUES_LENGTH = 4096;

	private static final Map<String, User> META_DATA_USERS = new ConcurrentHashMap<>();
	private static final String EXECUTE_UPDATE = "executeUpdate";
	private static final String EXECUTE_QUERY = "executeQuery";
	private static final String ENTITIES = "entities may not be null";
	private static final String ENTITY = "entity may not be null";
	private static final String SELECT_MAY_NOT_BE_NULL = "select may not be null";
	private static final String PACK_RESULT = "packResult";
	private static final String[] NO_GENERATED_KEYS = new String[0];
	private static final String EXECUTE = "execute";
	private static final String REPORT = "report";
	private static final String CONNECTION_IS_CLOSED = "Connection is closed";
	private static final String TRANSACTION_IS_NOT_OPEN = "Transaction is not open";
	private static final Function<Entity, Entity> IMMUTABLE = Entity::immutable;

	private final Domain domain;
	private final User user;
	private final Database database;
	private final Session session;
	//the connection a joined connection calls the transaction methods of, null for one not joined
	private final @Nullable LocalEntityConnection parent;
	private final SelectQueries selectQueries;
	private final Map<EntityType, String[]> generatedKeysCache = new HashMap<>();
	private final Map<EntityType, List<ColumnDefinition<?>>> generatedColumnsCache = new HashMap<>();
	private final Map<EntityType, List<ColumnDefinition<?>>> insertableColumnsCache = new HashMap<>();
	private final Map<EntityType, List<ColumnDefinition<?>>> updatableColumnsCache = new HashMap<>();
	private final Map<EntityType, List<Column<?>>> lazyColumnsCache = new HashMap<>();
	private final Map<EntityType, List<ForeignKeyDefinition>> hardForeignKeyReferenceCache = new HashMap<>();
	private final Map<EntityType, List<Attribute<?>>> primaryKeyAndWritableSelectedColumnsCache = new HashMap<>();

	private boolean optimisticLocking = OPTIMISTIC_LOCKING.getOrThrow();
	private boolean limitReferenceDepth = LIMIT_REFERENCE_DEPTH.getOrThrow();
	private int iteratorBufferSize = ITERATOR_BUFFER_SIZE.getOrThrow();
	private int queryTimeout = QUERY_TIMEOUT.getOrThrow();

	private @Nullable DefaultQueryCache queryCache;
	private @Nullable UUID id;
	//a joined connection's own: the attachment it configured the JDBC connection for, see verifyOpenConnection()
	private long configured = -1;
	//the failure last logged, see logFailure()
	private @Nullable Exception loggedFailure;
	private volatile boolean closed = false;

	/**
	 * Constructs a new LocalEntityConnection instance
	 * @param database the Database instance
	 * @param domain the domain model
	 * @param user the user used for connecting to the database
	 * @throws DatabaseException in case there is a problem connecting to the database
	 * @throws is.codion.common.db.exception.AuthenticationException in case of an authentication error
	 */
	DefaultLocalEntityConnection(Database database, Domain domain, User user) {
		this(requireNonNull(domain), configureDatabase(requireNonNull(database), domain), database.createConnection(requireNonNull(user)), user, true);
	}

	/**
	 * Constructs a new LocalEntityConnection instance
	 * @param database the Database instance
	 * @param domain the domain model
	 * @param connection the Connection object to base this EntityConnection on, it is assumed to be in a valid state
	 */
	DefaultLocalEntityConnection(Database database, Domain domain, Connection connection) {
		this(requireNonNull(domain), configureDatabase(requireNonNull(database), domain), requireNonNull(connection), user(connection), false);
	}

	/**
	 * @param created true if the connection was created for this instance, which then closes it should it fail
	 * to be constructed, false if it is the caller's
	 */
	private DefaultLocalEntityConnection(Domain domain, Database database, Connection connection, User user, boolean created) {
		this.domain = domain;
		this.database = database;
		try {
			disableAutoCommit(connection);
			domain.configure(connection);
		}
		catch (RuntimeException e) {
			if (created) {
				closeSilently(connection);
			}
			throw e;
		}
		this.session = new Session(connection);
		this.parent = null;
		this.user = user;
		this.selectQueries = new SelectQueries(database, domain.entities());
	}

	/**
	 * Constructs a new LocalEntityConnection instance, joined to the given connection
	 * @param domain the domain model
	 * @param connection the connection to join
	 * @param joined the connection whose session to share, the delegate of a self-managing one
	 */
	DefaultLocalEntityConnection(Domain domain, LocalEntityConnection connection, DefaultLocalEntityConnection joined) {
		this.domain = requireNonNull(domain);
		this.database = configureDatabase(joined.database, domain);
		this.session = joined.session;
		//a self-managing connection keeps its own transaction state, so it is the one called, rather than its delegate
		this.parent = joined.parent == null ? connection : joined.parent;
		this.user = connection.user();
		this.selectQueries = new SelectQueries(database, domain.entities());
		this.optimisticLocking = connection.optimisticLocking();
		this.limitReferenceDepth = connection.limitReferenceDepth();
		this.iteratorBufferSize = connection.iteratorBufferSize();
		this.queryTimeout = connection.queryTimeout();
	}

	@Override
	public Entities entities() {
		return domain.entities();
	}

	@Override
	public User user() {
		return user;
	}

	/**
	 * A raw connection has no server to be known by, so this id identifies nothing beyond the instance;
	 * a self-managing connection carries its own and never asks. Assigned on first use, so that a
	 * connection which is never asked never pays for one.
	 */
	@Override
	public UUID id() {
		synchronized (session) {
			if (id == null) {
				id = UUID.randomUUID();
			}

			return id;
		}
	}

	/**
	 * Likewise, a raw connection knows nothing of how it was configured, so it reports the domain name,
	 * which is what a self-managing connection defaults to when no client type is specified.
	 */
	@Override
	public String clientType() {
		return domain.type().name();
	}

	@Override
	public boolean connected() {
		synchronized (session) {
			return !closed && connectionValid();
		}
	}

	/**
	 * A joined connection leaves the JDBC connection, and any open transaction, to its parent.
	 */
	@Override
	public void close() {
		synchronized (session) {
			if (parent == null) {
				closeConnection();
			}
			else {
				closed = true;
			}
		}
	}

	@Override
	public void startTransaction() {
		if (parent != null) {
			joinedParent().startTransaction();
			if (!joined()) {
				//a self-managing parent validates its connection when starting a transaction, and re-establishes
				//one which has gone bad, so the transaction is on a connection this one is not joined to
				DatabaseException exception = new DatabaseException(CONNECTION_IS_CLOSED);
				try {
					parent.rollbackTransaction();
				}
				catch (Exception e) {
					exception.addSuppressed(e);
				}
				throw exception;
			}
			return;
		}
		synchronized (session) {
			session.tracer.enter("startTransaction");
			SQLException exception = null;
			try {
				if (session.transactionOpen) {
					throw new IllegalStateException("Transaction already open");
				}
				database.startTransaction(verifyOpenConnection());
				session.transactionOpen = true;
			}
			catch (SQLException e) {
				exception = e;
				LOG.error("Exception when starting transaction", e);
				throw new DatabaseException(e);
			}
			finally {
				session.tracer.exit("startTransaction", exception);
			}
		}
	}

	@Override
	public boolean transactionOpen() {
		if (parent != null) {
			return joined() && parent.transactionOpen();
		}
		synchronized (session) {
			return session.transactionOpen;
		}
	}

	@Override
	public void rollbackTransaction() {
		if (parent != null) {
			parent().rollbackTransaction();
			return;
		}
		synchronized (session) {
			session.tracer.enter("rollbackTransaction");
			SQLException exception = null;
			try {
				if (!session.transactionOpen) {
					throw new IllegalStateException(TRANSACTION_IS_NOT_OPEN);
				}
				openConnection().rollback();
				session.transactionEnded();
			}
			catch (SQLException e) {
				exception = e;
				LOG.error("Exception during transaction rollback", e);
				throw new DatabaseException(e);
			}
			finally {
				session.tracer.exit("rollbackTransaction", exception);
			}
		}
	}

	@Override
	public void commitTransaction() {
		if (parent != null) {
			parent().commitTransaction();
			return;
		}
		synchronized (session) {
			session.tracer.enter("commitTransaction");
			SQLException exception = null;
			try {
				if (!session.transactionOpen) {
					throw new IllegalStateException(TRANSACTION_IS_NOT_OPEN);
				}
				Connection connection = verifyOpenConnection();
				verifyNotAborted(connection);
				connection.commit();
				session.transactionEnded();
			}
			catch (SQLException e) {
				exception = e;
				LOG.error("Exception during transaction commit", e);
				throw new DatabaseException(e);
			}
			finally {
				session.tracer.exit("commitTransaction", exception);
			}
		}
	}

	@Override
	public Savepoint savepoint() {
		if (parent != null) {
			return joinedParent().savepoint();
		}
		synchronized (session) {
			session.tracer.enter("savepoint");
			SQLException exception = null;
			try {
				if (!session.transactionOpen) {
					throw new IllegalStateException(TRANSACTION_IS_NOT_OPEN);
				}
				Savepoint savepoint = Savepoint.savepoint(UUID.randomUUID());
				session.savepoints.put(savepoint, verifyOpenConnection().setSavepoint());

				return savepoint;
			}
			catch (SQLException e) {
				exception = e;
				LOG.error("Exception when setting a savepoint", e);
				throw new DatabaseException(e);
			}
			finally {
				session.tracer.exit("savepoint", exception);
			}
		}
	}

	@Override
	public void rollback(Savepoint savepoint) {
		requireNonNull(savepoint);
		if (parent != null) {
			joinedParent().rollback(savepoint);
			return;
		}
		synchronized (session) {
			session.tracer.enter("rollbackSavepoint", savepoint);
			SQLException exception = null;
			try {
				java.sql.Savepoint jdbcSavepoint = session.savepoint(savepoint);
				verifyOpenConnection().rollback(jdbcSavepoint);
				session.end(savepoint);
				session.statementFailure = null;
			}
			catch (SQLException e) {
				exception = e;
				session.transactionFailure = e;
				LOG.error("Exception during savepoint rollback", e);
				throw new DatabaseException(e);
			}
			finally {
				session.tracer.exit("rollbackSavepoint", exception);
			}
		}
	}

	@Override
	public void release(Savepoint savepoint) {
		requireNonNull(savepoint);
		if (parent != null) {
			joinedParent().release(savepoint);
			return;
		}
		synchronized (session) {
			session.tracer.enter("releaseSavepoint", savepoint);
			SQLException exception = null;
			try {
				java.sql.Savepoint jdbcSavepoint = session.savepoint(savepoint);
				Connection connection = verifyOpenConnection();
				//one which does not, keeps it until the transaction ends
				if (database.releasesSavepoints()) {
					connection.releaseSavepoint(jdbcSavepoint);
				}
				session.end(savepoint);
			}
			catch (SQLException e) {
				exception = e;
				LOG.error("Exception during savepoint release", e);
				throw new DatabaseException(e);
			}
			finally {
				session.tracer.exit("releaseSavepoint", exception);
			}
		}
	}

	@Override
	public QueryCache cacheQueries() {
		synchronized (session) {
			if (queryCache != null) {
				throw new IllegalStateException("A query cache is already active on this connection");
			}

			return queryCache = new DefaultQueryCache();
		}
	}

	@Override
	public Key insert(Entity entity) {
		return insert(singletonList(requireNonNull(entity, ENTITY))).iterator().next();
	}

	@Override
	public Entity insertSelect(Entity entity) {
		return insertSelect(singletonList(requireNonNull(entity, ENTITY))).iterator().next();
	}

	@Override
	public Collection<Key> insert(Collection<Entity> entities) {
		if (requireNonNull(entities, ENTITIES).isEmpty()) {
			return emptyList();
		}

		return insert(entities, null);
	}

	@Override
	public Collection<Entity> insertSelect(Collection<Entity> entities) {
		if (requireNonNull(entities, ENTITIES).isEmpty()) {
			return emptyList();
		}
		List<Entity> insertedEntities = new ArrayList<>(entities.size());
		insert(entities, insertedEntities);

		return unmodifiableList(insertedEntities);
	}

	@Override
	public void update(Entity entity) {
		update(singletonList(requireNonNull(entity, ENTITY)));
	}

	@Override
	public Entity updateSelect(Entity entity) {
		return updateSelect(singletonList(requireNonNull(entity, ENTITY))).iterator().next();
	}

	@Override
	public void update(Collection<Entity> entities) {
		update(entities, null);
	}

	@Override
	public Collection<Entity> updateSelect(Collection<Entity> entities) {
		if (requireNonNull(entities, ENTITIES).isEmpty()) {
			return emptyList();
		}
		List<Entity> updatedEntities = new ArrayList<>(entities.size());
		update(entities, updatedEntities);

		return unmodifiableList(updatedEntities);
	}

	@Override
	public int update(Update update) {
		if (requireNonNull(update, "update may not be null").values().isEmpty()) {
			throw new IllegalArgumentException("Update requires one or more values");
		}
		throwIfReadOnly(update.where().entityType());

		List<Object> statementValues = new ArrayList<>();
		List<ColumnDefinition<?>> statementColumns = new ArrayList<>();
		String updateQuery = createUpdateQuery(update, statementColumns, statementValues);
		synchronized (session) {
			try (PreparedStatement statement = prepareStatement(updateQuery)) {
				startIfTransactionIsNotOpen();
				int updatedRows = executeUpdate(statement, updateQuery, statementColumns, statementValues, UPDATE);
				commitIfTransactionIsNotOpen();

				return updatedRows;
			}
			catch (Exception e) {
				rollbackQuietlyIfTransactionIsNotOpen();
				logFailure(updateQuery, statementValues, statementColumns, e, UPDATE);
				throwDatabaseException(e, UPDATE);
				throw Exceptions.runtime(e);
			}
		}
	}

	@Override
	public int delete(Condition condition) {
		throwIfReadOnly(requireNonNull(condition, "Delete condition may not be null").entityType());

		EntityDefinition entityDefinition = definition(condition.entityType());
		List<?> statementValues = condition.values();
		List<ColumnDefinition<?>> statementColumns = definitions(condition.columns());
		String deleteQuery = deleteQuery(entityDefinition.table(), condition.string(entities()));
		synchronized (session) {
			try (PreparedStatement statement = prepareStatement(deleteQuery)) {
				startIfTransactionIsNotOpen();
				int deleteCount = executeUpdate(statement, deleteQuery, statementColumns, statementValues, DELETE);
				commitIfTransactionIsNotOpen();

				return deleteCount;
			}
			catch (Exception e) {
				rollbackQuietlyIfTransactionIsNotOpen();
				logFailure(deleteQuery, statementValues, statementColumns, e, DELETE);
				throwDatabaseException(e, DELETE);
				throw Exceptions.runtime(e);
			}
		}
	}

	@Override
	public void delete(Key key) {
		delete(singletonList(requireNonNull(key, "key may not be null")));
	}

	@Override
	public void delete(Collection<Key> keys) {
		if (requireNonNull(keys, "keys may not be null").isEmpty()) {
			return;
		}
		Collection<Key> distinctKeys = keys instanceof Set ? keys : new LinkedHashSet<>(keys);
		Map<EntityType, List<Key>> keysByEntityType = groupByType(distinctKeys);
		throwIfReadOnly(keysByEntityType.keySet());

		List<?> statementValues = emptyList();
		List<ColumnDefinition<?>> statementColumns = emptyList();
		Condition condition = null;
		String deleteQuery = null;
		synchronized (session) {
			try {
				startIfTransactionIsNotOpen();
				int deleteCount = 0;
				for (Map.Entry<EntityType, List<Key>> entityTypeKeys : keysByEntityType.entrySet()) {
					EntityDefinition entityDefinition = definition(entityTypeKeys.getKey());
					List<Key> keysToDelete = entityTypeKeys.getValue();
					int keysPerStatement = keysPerStatement(keysToDelete.get(0));
					for (int i = 0; i < keysToDelete.size(); i += keysPerStatement) {
						condition = keys(keysToDelete.subList(i, Math.min(i + keysPerStatement, keysToDelete.size())));
						statementValues = condition.values();
						statementColumns = definitions(condition.columns());
						deleteQuery = deleteQuery(entityDefinition.table(), condition.string(entities()));
						try (PreparedStatement statement = prepareStatement(deleteQuery)) {
							deleteCount += executeUpdate(statement, deleteQuery, statementColumns, statementValues, DELETE);
						}
					}
				}
				if (distinctKeys.size() != deleteCount) {
					throw new DeleteEntityException(deleteCount + " rows deleted, expected " + distinctKeys.size());
				}
				commitIfTransactionIsNotOpen();
			}
			catch (Exception exception) {
				rollbackQuietlyIfTransactionIsNotOpen();
				logFailure(deleteQuery, statementValues, statementColumns, exception, DELETE);
				throwDatabaseException(exception, DELETE);
				throw Exceptions.runtime(exception);
			}
		}
	}

	@Override
	public Entity select(Key key) {
		return selectSingle(key(key));
	}

	@Override
	public Entity selectSingle(Condition condition) {
		return selectSingle(where(condition).build());
	}

	@Override
	public Entity selectSingle(Select select) {
		List<Entity> entities = select(select);
		if (entities.isEmpty()) {
			throw new EntityNotFoundException();
		}
		if (entities.size() > 1) {
			throw new MultipleEntitiesFoundException();
		}

		return entities.get(0);
	}

	@Override
	public Collection<Entity> select(Collection<Key> keys) {
		if (requireNonNull(keys, "keys may not be null").isEmpty()) {
			return emptyList();
		}

		synchronized (session) {
			try {
				List<Entity> result = new ArrayList<>();
				for (List<Key> entityTypeKeys : groupByType(keys).values()) {
					int keysPerStatement = keysPerStatement(entityTypeKeys.get(0));
					for (int i = 0; i < entityTypeKeys.size(); i += keysPerStatement) {
						result.addAll(query(where(keys(entityTypeKeys.subList(i, Math.min(i + keysPerStatement, entityTypeKeys.size())))).build()));
					}
				}
				commitIfTransactionIsNotOpen();

				return unmodifiableList(result);
			}
			catch (Exception exception) {
				rollbackQuietlyIfTransactionIsNotOpen();
				throwDatabaseException(exception, SELECT);
				throw Exceptions.runtime(exception);
			}
		}
	}

	@Override
	public List<Entity> select(Condition condition) {
		return select(where(condition).build());
	}

	@Override
	public List<Entity> select(Select select) {
		requireNonNull(select, SELECT_MAY_NOT_BE_NULL);
		synchronized (session) {
			try {
				List<Entity> result = query(select);
				if (!select.forUpdate().isPresent()) {
					commitIfTransactionIsNotOpen();
				}

				return result;
			}
			catch (Exception exception) {
				rollbackQuietlyIfTransactionIsNotOpen();
				throwDatabaseException(exception, SELECT);
				throw Exceptions.runtime(exception);
			}
		}
	}

	@Override
	public <T> List<@Nullable T> values(Values<T> values) {
		Column<T> column = requireNonNull(values, "values may not be null").column();
		EntityDefinition entityDefinition = definition(column.entityType());
		ColumnDefinition<T> columnDefinition = entityDefinition.columns().definition(column);
		Condition where = values.where();
		Condition having = values.having();
		if (!values.nulls().orElse(false)) {
			// an aggregate can only be tested in the HAVING clause
			if (columnDefinition.aggregate()) {
				having = and(having, column.isNotNull());
			}
			else {
				where = and(where, column.isNotNull());
			}
		}
		String selectQuery = selectQueries.builder(entityDefinition)
						.values(values, columnDefinition, distinct(values), where, having)
						.build();
		List<Object> statementValues = statementValues(where, having);
		List<ColumnDefinition<?>> statementColumns = statementColumns(where, having);
		synchronized (session) {
			try {
				List<@Nullable T> result;
				try (PreparedStatement statement = prepareStatement(selectQuery, NO_GENERATED_KEYS, values.timeout().orElse(queryTimeout));
						 ResultSet resultSet = executeQuery(statement, selectQuery, statementColumns, statementValues)) {
					result = packResult(columnDefinition, resultSet);
				}
				// committed once the statement is closed, see count()
				commitIfTransactionIsNotOpen();

				return result;
			}
			catch (Exception exception) {
				rollbackQuietlyIfTransactionIsNotOpen();
				logFailure(selectQuery, statementValues, statementColumns, exception, SELECT);
				throwDatabaseException(exception, SELECT);
				throw Exceptions.runtime(exception);
			}
		}
	}

	@Override
	public int count(Count count) {
		EntityDefinition entityDefinition = definition(requireNonNull(count, "count may not be null").where().entityType());
		String selectQuery = selectQueries.builder(entityDefinition)
						.count(count)
						.build();
		List<Object> statementValues = statementValues(count.where(), count.having());
		List<ColumnDefinition<?>> statementColumns = statementColumns(count.where(), count.having());
		synchronized (session) {
			try {
				int result;
				try (PreparedStatement statement = prepareStatement(selectQuery);
						 ResultSet resultSet = executeQuery(statement, selectQuery, statementColumns, statementValues)) {
					if (!resultSet.next()) {
						throw new SQLException("Row count query returned no value", SQL_STATE_NO_DATA);
					}
					result = resultSet.getInt(1);
				}
				// committed once the statement is closed, SQLite otherwise keeping the read lock of a statement still open,
				// in the transaction its driver begins at once
				commitIfTransactionIsNotOpen();

				return result;
			}
			catch (Exception exception) {
				rollbackQuietlyIfTransactionIsNotOpen();
				logFailure(selectQuery, statementValues, statementColumns, exception, SELECT);
				throwDatabaseException(exception, SELECT);
				throw Exceptions.runtime(exception);
			}
		}
	}

	@Override
	public Map<EntityType, Collection<Entity>> dependencies(Collection<Entity> entities) {
		Set<EntityType> entityTypes = requireNonNull(entities, ENTITIES).stream()
						.map(Entity::type)
						.collect(toSet());
		if (entityTypes.isEmpty()) {
			return emptyMap();//no entities
		}
		if (entityTypes.size() > 1) {
			throw new IllegalArgumentException("All entities must be of the same type when selecting dependencies");
		}

		Map<EntityType, Collection<Entity>> dependencyMap = new HashMap<>();
		synchronized (session) {
			try {
				List<Entity> entityList = new ArrayList<>(entities);
				for (ForeignKeyDefinition foreignKeyReference : hardForeignKeyReferences(entityTypes.iterator().next())) {
					int entitiesPerStatement = entitiesPerStatement(foreignKeyReference.attribute().references().size());
					for (int i = 0; i < entityList.size(); i += entitiesPerStatement) {
						List<Entity> batch = entityList.subList(i, Math.min(i + entitiesPerStatement, entityList.size()));
						List<Entity> dependencies = query(where(foreignKeyReference.attribute().in(batch)).build(), 0);//bypass caching
						if (!dependencies.isEmpty()) {
							dependencyMap.computeIfAbsent(foreignKeyReference.entityType(), k -> new HashSet<>()).addAll(dependencies);
						}
					}
				}
				commitIfTransactionIsNotOpen();

				dependencyMap.entrySet().forEach(entry ->
								entry.setValue(unmodifiableSet(new HashSet<>(entry.getValue()))));

				return unmodifiableMap(dependencyMap);
			}
			catch (Exception exception) {
				rollbackQuietlyIfTransactionIsNotOpen();
				throwDatabaseException(exception, SELECT);
				throw Exceptions.runtime(exception);
			}
		}
	}

	@Override
	public <C extends EntityConnection, P extends @Nullable Object, R extends @Nullable Object> R execute(FunctionType<C, @Nullable P, R> functionType) {
		return execute(functionType, null);
	}

	@Override
	public <C extends EntityConnection, P extends @Nullable Object, R extends @Nullable Object> R execute(FunctionType<C, P, R> functionType, P parameter) {
		requireNonNull(functionType, "functionType may not be null");
		Exception exception = null;
		session.tracer.enter(EXECUTE, functionType, parameter);
		try {
			synchronized (session) {
				boolean transactionWasOpen = session.transactionOpen;
				try {
					verifyOpenConnection();
					R result = domain.function(functionType).execute((C) this, parameter);
					commitIfTransactionIsNotOpen();
					if (!transactionWasOpen && session.transactionOpen) {
						throw new IllegalStateException("Function " + functionType.name() + " returned without closing the transaction it opened");
					}

					return result;
				}
				catch (Exception e) {
					exception = e;
					rollbackOnFailure(transactionWasOpen);
					logFailure(functionType.name(), parameter instanceof List ? (List<?>) parameter : singletonList(parameter), emptyList(), e, OTHER);
					throwDatabaseException(e, OTHER);
					throw Exceptions.runtime(e);
				}
			}
		}
		finally {
			session.tracer.exit(EXECUTE, exception);
		}
	}

	@Override
	public <C extends EntityConnection, P extends @Nullable Object> void execute(ProcedureType<C, @Nullable P> procedureType) {
		execute(procedureType, null);
	}

	@Override
	public <C extends EntityConnection, P extends @Nullable Object> void execute(ProcedureType<C, P> procedureType, P parameter) {
		requireNonNull(procedureType, "procedureType may not be null");
		Exception exception = null;
		session.tracer.enter(EXECUTE, procedureType, parameter);
		try {
			synchronized (session) {
				boolean transactionWasOpen = session.transactionOpen;
				try {
					verifyOpenConnection();
					domain.procedure(procedureType).execute((C) this, parameter);
					commitIfTransactionIsNotOpen();
					if (!transactionWasOpen && session.transactionOpen) {
						throw new IllegalStateException("Procedure " + procedureType.name() + " returned without closing the transaction it opened");
					}
				}
				catch (Exception e) {
					exception = e;
					rollbackOnFailure(transactionWasOpen);
					logFailure(procedureType.name(), parameter instanceof List ? (List<?>) parameter : singletonList(parameter), emptyList(), e, OTHER);
					throwDatabaseException(e, OTHER);
					throw Exceptions.runtime(e);
				}
			}
		}
		finally {
			session.tracer.exit(EXECUTE, exception);
		}
	}

	@Override
	public <P extends @Nullable Object, R> R report(ReportType<P, R> reportType, P parameter) {
		requireNonNull(reportType, "reportType may not be null");
		Exception exception = null;
		session.tracer.enter(REPORT, reportType, parameter);
		synchronized (session) {
			try {
				R result = domain.report(reportType).fill(verifyOpenConnection(), parameter);
				commitIfTransactionIsNotOpen();

				return result;
			}
			catch (Exception e) {
				exception = e;
				rollbackQuietlyIfTransactionIsNotOpen();
				logFailure(reportType.name(), emptyList(), emptyList(), e, SELECT);
				throwDatabaseException(e, SELECT);
				throw Exceptions.runtime(e);
			}
			finally {
				session.tracer.exit(REPORT, exception);
			}
		}
	}

	@Override
	public EntityResultIterator iterator(Condition condition) {
		return iterator(where(condition).build());
	}

	@Override
	public EntityResultIterator iterator(Select select) {
		synchronized (session) {
			try {
				boolean forUpdate = requireNonNull(select, SELECT_MAY_NOT_BE_NULL).forUpdate().isPresent();
				EntityResultIterator iterator = resultIterator(select, () -> iteratorClosed(forUpdate));
				session.openIterators++;
				try {
					if (noForeignKeysToPopulate(select)) {
						return iterator;
					}

					return new BufferedEntityResultIterator(this, iterator, select, iteratorBufferSize);
				}
				catch (RuntimeException e) {
					iterator.close();
					throw e;
				}
			}
			catch (SQLException e) {
				rollbackQuietlyIfTransactionIsNotOpen();
				throw databaseException(e, SELECT);
			}
		}
	}

	@Override
	public Connection connection() {
		synchronized (session) {
			try {
				Connection connection = verifyOpenConnection();
				session.handedOut = true;

				return connection;
			}
			catch (SQLException e) {
				throw new DatabaseException(e);
			}
		}
	}

	@Override
	public Database database() {
		return database;
	}

	@Override
	public boolean optimisticLocking() {
		synchronized (session) {
			return optimisticLocking;
		}
	}

	@Override
	public void optimisticLocking(boolean optimisticLocking) {
		synchronized (session) {
			this.optimisticLocking = optimisticLocking;
		}
	}

	@Override
	public int iteratorBufferSize() {
		synchronized (session) {
			return iteratorBufferSize;
		}
	}

	@Override
	public void iteratorBufferSize(int iteratorBufferSize) {
		if (iteratorBufferSize < 1) {
			throw new IllegalArgumentException("iteratorBufferSize must be >= 1");
		}
		synchronized (session) {
			this.iteratorBufferSize = iteratorBufferSize;
		}
	}

	@Override
	public boolean limitReferenceDepth() {
		synchronized (session) {
			return limitReferenceDepth;
		}
	}

	@Override
	public void limitReferenceDepth(boolean limitReferenceDepth) {
		synchronized (session) {
			this.limitReferenceDepth = limitReferenceDepth;
		}
	}

	@Override
	public int queryTimeout() {
		synchronized (session) {
			return queryTimeout;
		}
	}

	@Override
	public void queryTimeout(int queryTimeout) {
		if (queryTimeout < 0) {
			throw new IllegalArgumentException("queryTimeout must be >= 0");
		}
		synchronized (session) {
			this.queryTimeout = queryTimeout;
		}
	}

	@Override
	public LocalEntityConnection join(Domain domain) {
		return new DefaultLocalEntityConnection(domain, this, this);
	}

	/**
	 * The tracer is shared by a connection and those joined to it.
	 */
	@Override
	public void tracer(MethodTracer tracer) {
		requireNonNull(tracer);
		synchronized (session) {
			session.tracer = tracer;
		}
	}

	@Override
	public void attach(Connection connection) {
		requireNonNull(connection);
		throwIfJoined();
		synchronized (session) {
			//a connection this domain has not configured is not one it can be used with, and with a pool
			//attaching is where a connection first arrives, the constructor having seen only the first one
			domain.configure(connection);
			session.connection = connection;
			session.uncommitted = true;
			session.attached++;
		}
	}

	@Override
	public @Nullable Connection detach() {
		throwIfJoined();
		synchronized (session) {
			Connection connection = session.connection;
			session.connection = null;

			return connection;
		}
	}

	private Collection<Key> insert(Collection<Entity> entities, @Nullable Collection<Entity> insertedEntities) {
		throwIfReadOnly(entities);

		List<Key> insertedKeys = new ArrayList<>(entities.size());
		List<Object> statementValues = new ArrayList<>();
		List<ColumnDefinition<?>> statementColumns = new ArrayList<>();
		Map<EntityType, Set<Column<?>>> lazyColumns = new HashMap<>();
		String insertQuery = null;
		synchronized (session) {
			try {
				startIfTransactionIsNotOpen();
				for (Entity entity : entities) {
					EntityDefinition entityDefinition = definition(entity.type());
					List<ColumnDefinition<?>> generatedColumns = generatedColumns(entityDefinition);
					for (ColumnDefinition<?> column : generatedColumns) {
						generateBeforeInsert(entity, column);
					}
					populateColumnsAndValues(entity, insertableColumns(entityDefinition),
									statementColumns, statementValues, column -> entity.contains(column.attribute()));
					lazyColumns.computeIfAbsent(entity.type(), k -> new HashSet<>()).addAll(lazyColumns(entity));
					if (generatedColumns.isEmpty() && statementColumns.isEmpty()) {
						throw new InsertEntityException("Unable to insert entity " + entity.type() + ", no values to insert");
					}
					insertQuery = statementColumns.isEmpty() ?
									insertQuery(entityDefinition.table(), database.defaultValuesClause(generatedColumns.get(0).name())) :
									insertQuery(entityDefinition.table(), statementColumns);
					try (PreparedStatement statement = prepareStatement(insertQuery, generatedKeys(entityDefinition, generatedColumns))) {
						int insertedRows = executeUpdate(statement, insertQuery, statementColumns, statementValues, INSERT);
						if (insertedRows != 1) {
							throw new InsertEntityException(format("Single row insert affected %d rows, entityType: %s", insertedRows, entityDefinition.type()));
						}
						for (ColumnDefinition<?> column : generatedColumns) {
							generateAfterInsert(entity, column, statement);
						}
					}

					insertedKeys.add(entity.primaryKey());
					statementColumns.clear();
					statementValues.clear();
				}
				if (insertedEntities != null) {
					for (Map.Entry<EntityType, List<Key>> entry : groupByType(insertedKeys).entrySet()) {
						Set<Column<?>> include = lazyColumns.get(entry.getKey());
						List<Entity> selected = queryByKeys(entry.getValue(), select -> select.include(include));
						if (selected.size() != entry.getValue().size()) {
							throw new InsertEntityException(entry.getValue().size() + " inserted rows expected, query returned " +
											selected.size() + ", entityType: " + entry.getKey());
						}
						insertedEntities.addAll(selected);
					}
				}
				commitIfTransactionIsNotOpen();

				return unmodifiableList(insertedKeys);
			}
			catch (Exception exception) {
				rollbackQuietlyIfTransactionIsNotOpen();
				logFailure(insertQuery, statementValues, statementColumns, exception, INSERT);
				throwDatabaseException(exception, INSERT);
				throw Exceptions.runtime(exception);
			}
		}
	}

	private <T> void generateBeforeInsert(Entity entity, ColumnDefinition<T> column) throws SQLException {
		column.generator().beforeInsert(entity, column.attribute(), database, verifyOpenConnection());
	}

	private <T> void generateAfterInsert(Entity entity, ColumnDefinition<T> column, PreparedStatement statement) throws SQLException {
		column.generator().afterInsert(entity, column.attribute(), database, statement);
	}

	private String[] generatedKeys(EntityDefinition entityDefinition, List<ColumnDefinition<?>> generated) throws SQLException {
		String[] generatedKeys = generatedKeysCache.get(entityDefinition.type());
		if (generatedKeys == null) {
			generatedKeys = generatedKeys(generated);
			generatedKeysCache.put(entityDefinition.type(), generatedKeys);
		}

		return generatedKeys;
	}

	/**
	 * The generated columns are asked for by name, Oracle otherwise returning the row's ROWID, in the case the database
	 * stores an unquoted name in, as a driver may quote them, PostgreSQL's for example, a quoted name as it is, without
	 * the quotes unless the driver requires them, see {@link Database#quotedGeneratedKeys()}.
	 * @param generated the generated columns
	 * @return the names of the columns the insert returns the values of
	 */
	private String[] generatedKeys(List<ColumnDefinition<?>> generated) throws SQLException {
		List<String> names = generated.stream()
						.filter(DefaultLocalEntityConnection::returnedByInsert)
						.map(ColumnDefinition::name)
						.collect(toList());
		if (names.isEmpty()) {
			return NO_GENERATED_KEYS;
		}
		DatabaseMetaData metaData = verifyOpenConnection().getMetaData();
		boolean upperCase = metaData.storesUpperCaseIdentifiers();
		boolean lowerCase = metaData.storesLowerCaseIdentifiers();

		return names.stream()
						.map(name -> generatedKey(name, upperCase, lowerCase))
						.toArray(String[]::new);
	}

	private static <T> boolean returnedByInsert(ColumnDefinition<T> column) {
		return column.generator().generatedKeys(column);
	}

	private String generatedKey(String name, boolean upperCase, boolean lowerCase) {
		if (name.length() > 1 && name.startsWith("\"") && name.endsWith("\"")) {
			return database.quotedGeneratedKeys() ? name : name.substring(1, name.length() - 1);
		}
		if (upperCase) {
			return name.toUpperCase(Locale.ROOT);
		}
		if (lowerCase) {
			return name.toLowerCase(Locale.ROOT);
		}

		return name;
	}

	private void update(Collection<Entity> entities, @Nullable Collection<Entity> updatedEntities) {
		Map<EntityType, List<Entity>> entitiesByEntityType = groupByType(entities);
		throwIfReadOnly(entitiesByEntityType.keySet());

		List<Object> statementValues = new ArrayList<>();
		List<ColumnDefinition<?>> statementColumns = new ArrayList<>();
		String updateQuery = null;
		synchronized (session) {
			try {
				startIfTransactionIsNotOpen();
				if (optimisticLocking) {
					performOptimisticLocking(entitiesByEntityType);
				}

				for (Map.Entry<EntityType, List<Entity>> entityTypeEntities : entitiesByEntityType.entrySet()) {
					EntityDefinition entityDefinition = definition(entityTypeEntities.getKey());
					List<ColumnDefinition<?>> updatableColumns = updatableColumns(entityDefinition);

					List<Entity> entitiesToUpdate = entityTypeEntities.getValue();
					for (Entity entity : entitiesToUpdate) {
						populateColumnsAndValues(entity, updatableColumns, statementColumns, statementValues,
										columnDefinition -> entity.modified(columnDefinition.attribute()));
						if (statementColumns.isEmpty()) {
							throw new UpdateEntityException("Unable to update entity " + entity.type() + ", no modified values found");
						}

						Condition condition = key(entity.originalPrimaryKey());
						updateQuery = updateQuery(entityDefinition.table(), statementColumns, condition.string(entities()));
						try (PreparedStatement statement = prepareStatement(updateQuery)) {
							statementColumns.addAll(definitions(condition.columns()));
							statementValues.addAll(condition.values());
							int updatedRows = executeUpdate(statement, updateQuery, statementColumns, statementValues, UPDATE);
							if (updatedRows != 1) {
								throw new UpdateEntityException(format("Single row update affected %d rows, entityType: %s", updatedRows, entityDefinition.type()));
							}
						}

						statementColumns.clear();
						statementValues.clear();
					}
					if (updatedEntities != null) {
						Set<Column<?>> include = lazyColumns(entitiesToUpdate, entityDefinition);
						List<Entity> selected = queryByKeys(primaryKeys(entitiesToUpdate), select -> select.include(include));
						if (selected.size() != entitiesToUpdate.size()) {
							throw new UpdateEntityException(entitiesToUpdate.size() + " updated rows expected, query returned " +
											selected.size() + ", entityType: " + entityTypeEntities.getKey());
						}
						updatedEntities.addAll(selected);
					}
				}
				commitIfTransactionIsNotOpen();
			}
			catch (Exception exception) {
				rollbackQuietlyIfTransactionIsNotOpen();//releases the select for update lock
				if (exception instanceof EntityModifiedException) {
					LOG.debug(exception.getMessage(), exception);
					throw (EntityModifiedException) exception;
				}
				logFailure(updateQuery, statementValues, statementColumns, exception, UPDATE);
				throwDatabaseException(exception, UPDATE);
				throw Exceptions.runtime(exception);
			}
		}
	}

	/**
	 * Selects the given entities for update (if that is supported by the underlying dbms)
	 * and checks if they have been modified by comparing the attribute values to the current values in the database.
	 * Note that read-only columns are excluded, and lazily loaded columns (such as BLOBs) are only compared
	 * when they have been loaded into the entities being checked.
	 * The calling method is responsible for releasing the select for update lock.
	 * @param entitiesByEntityType the entities to check, mapped to entityType
	 * @throws SQLException in case of exception
	 * @throws EntityModifiedException in case an entity has been modified or deleted,
	 * the {@code modifiedRow} provided by the exception is null
	 */
	private void performOptimisticLocking(Map<EntityType, List<Entity>> entitiesByEntityType) throws SQLException, EntityModifiedException {
		for (Map.Entry<EntityType, List<Entity>> entitiesByEntityTypeEntry : entitiesByEntityType.entrySet()) {
			EntityDefinition definition = definition(entitiesByEntityTypeEntry.getKey());
			if (definition.optimisticLocking()) {
				checkIfMissingOrModified(entitiesByEntityTypeEntry.getKey(), entitiesByEntityTypeEntry.getValue());
			}
		}
	}

	private void checkIfMissingOrModified(EntityType entityType, List<Entity> entities) throws SQLException, EntityModifiedException {
		List<Attribute<?>> attributes = primaryKeyAndWritableSelectedColumns(entityType);
		Set<Column<?>> include = lazyColumns(entities, entities().definition(entityType));
		Map<Key, Entity> currentEntitiesByKey = primaryKeyMap(queryByKeys(originalPrimaryKeys(entities), select -> select
						.attributes(attributes)
						.include(include)
						.forUpdate(Lock.NOWAIT)));// a row locked elsewhere may well be held by a person, the update failing at once rather than waiting
		for (Entity entity : entities) {
			Entity current = currentEntitiesByKey.get(entity.originalPrimaryKey());
			if (current == null) {
				throw new EntityModifiedException(entity, null, emptyList());
			}
			Collection<Column<?>> modifiedColumns = modifiedColumns(entity, current);
			if (!modifiedColumns.isEmpty()) {
				throw new EntityModifiedException(entity, current, modifiedColumns);
			}
		}
	}

	private String createUpdateQuery(Update update, List<ColumnDefinition<?>> statementColumns,
																	 List<@Nullable Object> statementValues) throws UpdateEntityException {
		EntityDefinition entityDefinition = definition(update.where().entityType());
		for (Map.Entry<Column<?>, Object> columnValue : update.values().entrySet()) {
			ColumnDefinition<Object> columnDefinition = entityDefinition.columns().definition((Column<Object>) columnValue.getKey());
			if (!columnDefinition.updatable()) {
				throw new UpdateEntityException("Column is not updatable: " + columnDefinition.attribute());
			}
			statementColumns.add(columnDefinition);
			statementValues.add(columnDefinition.attribute().type().validate(columnValue.getValue()));
		}
		String updateQuery = updateQuery(entityDefinition.table(), statementColumns, update.where().string(entities()));
		statementColumns.addAll(definitions(update.where().columns()));
		statementValues.addAll(update.where().values());

		return updateQuery;
	}

	private List<Entity> query(Select select) throws SQLException {
		List<Entity> result = cachedResult(select);
		if (result != null) {
			LOG.debug("Returning cached result for select {}", select);
			return result;
		}

		return cacheResult(select, query(select, 0));
	}

	/**
	 * Selects the entities with the given keys, bypassing the query cache, the keys divided between statements
	 * according to the maximum number of parameters to use in one, see {@link Database#maximumParameters()}.
	 * @param keys the keys, of a single entity type, not empty
	 * @param select configures the select of each statement
	 * @return the entities found, in no particular order
	 * @throws SQLException in case of a database exception
	 */
	private List<Entity> queryByKeys(Collection<Key> keys, Consumer<Select.Builder> select) throws SQLException {
		// distinct, a key in two statements otherwise returning its row twice
		List<Key> distinctKeys = new ArrayList<>(keys instanceof Set ? keys : new LinkedHashSet<>(keys));
		List<Entity> result = new ArrayList<>(distinctKeys.size());
		int keysPerStatement = keysPerStatement(distinctKeys.get(0));
		for (int i = 0; i < distinctKeys.size(); i += keysPerStatement) {
			Select.Builder builder = where(keys(distinctKeys.subList(i, Math.min(i + keysPerStatement, distinctKeys.size()))));
			select.accept(builder);
			result.addAll(query(builder.build(), 0));
		}

		return result;
	}

	private List<Entity> query(Select select, int referenceDepth) throws SQLException {
		List<Entity> result;
		try (EntityResultIterator iterator = resultIterator(select, null)) {
			result = packResult(iterator);
		}
		if (!result.isEmpty()) {
			populateForeignKeys(result, select, referenceDepth);
		}

		return result;
	}

	/**
	 * Synchronized entry point for {@link BufferedEntityResultIterator}, whose iteration runs outside the
	 * connection monitor. Serializes the foreign key population queries against other operations sharing the connection.
	 * @param entities the entities for which to set the foreign key entity values
	 * @param select the select
	 * @throws SQLException in case of a database exception
	 */
	void populateForeignKeysLocked(List<Entity> entities, Select select) throws SQLException {
		synchronized (session) {
			populateForeignKeys(entities, select, 0);
		}
	}

	/**
	 * Selects the entities referenced by the given entities via foreign keys and sets those
	 * as their respective foreign key values. This is done recursively for the entities referenced
	 * by the foreign keys as well, until we reach the select reference depth limit.
	 * @param entities the entities for which to set the foreign key entity values
	 * @param select the select
	 * @param referenceDepth the current foreign key reference depth
	 * @throws SQLException in case of a database exception
	 * @see #limitReferenceDepth(boolean)
	 * @see Select.Builder#referenceDepth(int)
	 */
	void populateForeignKeys(List<Entity> entities, Select select, int referenceDepth) throws SQLException {
		Collection<ForeignKeyDefinition> foreignKeysToSet =
						foreignKeysToPopulate(select, definition(entities.get(0).type()));
		for (ForeignKeyDefinition foreignKeyDefinition : foreignKeysToSet) {
			ForeignKey foreignKey = foreignKeyDefinition.attribute();
			int referenceDepthLimit = referenceDepthLimit(foreignKeyDefinition, select);
			if (withinReferenceDepthLimit(referenceDepth, referenceDepthLimit)
							&& containsReferencedColumns(entities.get(0), foreignKey.references())) {
				session.tracer.enter("populateForeignKeys", foreignKeyDefinition);
				Exception exception = null;
				try {
					Collection<Key> referencedKeys = Entity.keys(foreignKey, entities);
					if (referencedKeys.isEmpty()) {
						entities.forEach(entity -> entity.set(foreignKey, null));
					}
					else {
						Map<Key, Entity> referencedEntitiesMappedByKey = queryReferencedEntities(foreignKeyDefinition,
										new ArrayList<>(referencedKeys), referenceDepth, referenceDepthLimit,
										select.foreignKeyReferenceDepths());
						entities.forEach(entity -> entity.set(foreignKey,
										entity(entity.key(foreignKey), referencedEntitiesMappedByKey)));
					}
				}
				catch (Exception e) {
					exception = e;
					throw e;
				}
				finally {
					session.tracer.exit("populateForeignKeys", exception);
				}
			}
		}
	}

	private boolean noForeignKeysToPopulate(Select select) {
		EntityDefinition entityDefinition = domain.entities().definition(select.where().entityType());
		Set<Attribute<?>> attributes = new HashSet<>(SelectQueries.attributes(select, entityDefinition));
		Set<ForeignKeyDefinition> foreignKeys = new HashSet<>(foreignKeysToPopulate(select, entityDefinition));
		foreignKeys.removeIf(foreignKeyDefinition ->
						!withinReferenceDepthLimit(0, referenceDepthLimit(foreignKeyDefinition, select)) ||
										missingReferenceColumn(foreignKeyDefinition, attributes));

		return foreignKeys.isEmpty();
	}

	/**
	 * Resolves the reference depth to apply when populating the given foreign key, in order of precedence:
	 * <ol>
	 * <li>the depth specified for this foreign key by the select, which overrides everything
	 * <li>0 if the foreign key specifies a reference depth of 0, meaning it is never populated automatically,
	 * which a depth inherited from a foreign key closer to the root does not override
	 * <li>the select level depth, which for a select fetching referenced entities is the depth of the foreign
	 * key being populated, propagated down the graph, overriding the depth the foreign keys along the way specify
	 * (this is what makes a depth greater than 1 fetch more than one level)
	 * <li>the depth specified by the foreign key, or {@link ForeignKeyDefinition#REFERENCE_DEPTH} if it specifies none
	 * </ol>
	 * @param foreignKeyDefinition the definition of the foreign key being populated
	 * @param select the select being executed
	 * @return the reference depth to apply
	 */
	private static int referenceDepthLimit(ForeignKeyDefinition foreignKeyDefinition, Select select) {
		Integer selectReferenceDepth = select.foreignKeyReferenceDepths().get(foreignKeyDefinition.attribute());
		if (selectReferenceDepth != null) {
			return selectReferenceDepth;
		}
		OptionalInt referenceDepth = foreignKeyDefinition.referenceDepth();
		if (referenceDepth.isPresent() && referenceDepth.getAsInt() == 0) {
			return 0;
		}
		if (select.referenceDepth().isPresent()) {
			return select.referenceDepth().getAsInt();
		}

		return referenceDepth.orElseGet(REFERENCE_DEPTH::getOrThrow);
	}

	private boolean withinReferenceDepthLimit(int currentReferenceDepth, int referenceDepthLimit) {
		return !limitReferenceDepth || referenceDepthLimit == -1 || currentReferenceDepth < referenceDepthLimit;
	}

	private Map<Key, Entity> queryReferencedEntities(ForeignKeyDefinition foreignKeyDefinition, List<Key> referencedKeys,
																									 int referenceDepth, int referenceDepthLimit,
																									 Map<ForeignKey, Integer> foreignKeyReferenceDepths) throws SQLException {
		Key referencedKey = referencedKeys.get(0);
		Collection<Column<?>> keyColumns = referencedKey.columns();
		List<Entity> referencedEntities = new ArrayList<>(referencedKeys.size());
		int keysPerStatement = keysPerStatement(referencedKeys.get(0));
		for (int i = 0; i < referencedKeys.size(); i += keysPerStatement) {
			List<Key> keys = referencedKeys.subList(i, Math.min(i + keysPerStatement, referencedKeys.size()));
			Select.Builder referencedEntitiesSelect = where(keys(keys))
							.referenceDepth(referenceDepthLimit)
							.attributes(attributesToSelect(foreignKeyDefinition, keyColumns));
			// Carry any depths specified per foreign key along, so they apply throughout the graph and not
			// merely at the root, a foreign key belonging to a single entity type so the ones which do not
			// apply here are simply never looked up
			foreignKeyReferenceDepths.forEach(referencedEntitiesSelect::referenceDepth);
			Select referencedEntitiesCondition = referencedEntitiesSelect.build();
			referencedEntities.addAll(query(referencedEntitiesCondition, referenceDepth + 1).stream()
							.map(IMMUTABLE)
							.collect(toList()));
		}

		if (referencedKey.primary()) {
			return primaryKeyMap(referencedEntities);
		}

		Map<Key, Entity> referencedEntitiesByKey = new HashMap<>(referencedEntities.size());
		for (Entity referencedEntity : referencedEntities) {
			Key key = createKey(referencedEntity, keyColumns);
			if (referencedEntitiesByKey.put(key, referencedEntity) != null) {
				// The foreign key references columns which are not the primary key, and not unique either
				throw new IllegalStateException("Foreign key " + foreignKeyDefinition.attribute() + " references a key which is not unique in "
								+ referencedEntity.type() + ", " + key);
			}
		}

		return referencedEntitiesByKey;
	}

	private int keysPerStatement(Key key) {
		return valuesPerStatement(key.columns().size());
	}

	private int entitiesPerStatement(int referencesPerEntity) {
		return valuesPerStatement(referencesPerEntity);
	}

	private int valuesPerStatement(int columnsPerValue) {
		int valuesPerStatement = Integer.MAX_VALUE;
		if (database.maximumParameters() != Integer.MAX_VALUE) {
			if (columnsPerValue == 0) {
				throw new IllegalArgumentException("Can not batch statements for a keyless entity");
			}
			valuesPerStatement = Math.max(1, database.maximumParameters() / columnsPerValue);
		}
		if (columnsPerValue > 1) {
			// a condition on composite keys is one branch a key, of which a database may handle fewer than parameters
			valuesPerStatement = Math.min(valuesPerStatement, Math.max(1, database.maximumCompositeKeys()));
		}

		return valuesPerStatement;
	}

	private Key createKey(Entity entity, Collection<Column<?>> keyColumns) {
		Key.Builder keyBuilder = entities().key(entity.type());
		keyColumns.forEach(column -> keyBuilder.with((Column<Object>) column, entity.get(column)));

		return keyBuilder.build();
	}

	private EntityResultIterator resultIterator(Select select, @Nullable Runnable onClosed) throws SQLException {
		requireNonNull(select, SELECT_MAY_NOT_BE_NULL);
		PreparedStatement statement = null;
		ResultSet resultSet = null;
		EntityDefinition entityDefinition = definition(select.where().entityType());
		SelectQueries.Builder queryBuilder = selectQueries.builder(entityDefinition)
						.select(select);
		String selectQuery = queryBuilder.build();
		List<Object> statementValues = statementValues(select.where(), select.having());
		List<ColumnDefinition<?>> statementColumns = statementColumns(select.where(), select.having());
		try {
			statement = prepareStatement(selectQuery, NO_GENERATED_KEYS, select.timeout().orElse(queryTimeout));
			resultSet = executeQuery(statement, selectQuery, statementColumns, statementValues);

			return new DefaultEntityResultIterator(statement, resultSet,
							new EntityResultPacker(entityDefinition, queryBuilder.selectedColumns(), database), this, onClosed);
		}
		catch (SQLException e) {
			closeSilently(resultSet);
			closeSilently(statement);
			logFailure(selectQuery, statementValues, statementColumns, e, SELECT);
			throw e;
		}
	}

	private int executeUpdate(PreparedStatement statement, String query,
														List<ColumnDefinition<?>> statementColumns, List<?> statementValues,
														Operation operation) throws SQLException {
		SQLException exception = null;
		int affectedRows = 0;
		session.tracer.enter(EXECUTE_UPDATE, statementValues);
		try {
			affectedRows = setParameterValues(statement, statementColumns, statementValues, database).executeUpdate();

			return affectedRows;
		}
		catch (SQLException e) {
			exception = e;
			throw e;
		}
		finally {
			session.tracer.exit(EXECUTE_UPDATE, exception, "affected rows: " + affectedRows);
			countQuery(operation);
			if (LOG.isDebugEnabled()) {
				LOG.debug(logMessage(user(), query, createValueString(statementValues, statementColumns), exception));
			}
		}
	}

	private ResultSet executeQuery(PreparedStatement statement, String query,
																 List<ColumnDefinition<?>> statementColumns, List<?> statementValues) throws SQLException {
		SQLException exception = null;
		session.tracer.enter(EXECUTE_QUERY, statementValues);
		try {
			return setParameterValues(statement, statementColumns, statementValues, database).executeQuery();
		}
		catch (SQLException e) {
			exception = e;
			throw e;
		}
		finally {
			session.tracer.exit(EXECUTE_QUERY, exception);
			countQuery(SELECT);
			if (LOG.isDebugEnabled()) {
				LOG.debug(logMessage(user(), query, createValueString(statementValues, statementColumns), exception));
			}
		}
	}

	private List<ColumnDefinition<?>> statementColumns(Condition where, Condition having) {
		List<ColumnDefinition<?>> whereColumns = definitions(where.columns());
		if (having == null || having instanceof Condition.All) {
			return whereColumns;
		}

		List<ColumnDefinition<?>> havingColumns = definitions(having.columns());
		List<ColumnDefinition<?>> statementColumns = new ArrayList<>(whereColumns.size() + havingColumns.size());
		statementColumns.addAll(whereColumns);
		statementColumns.addAll(havingColumns);

		return statementColumns;
	}

	private List<ColumnDefinition<?>> definitions(List<Column<?>> columns) {
		return columns.stream()
						.map(column -> entities().definition(column.entityType()).columns().definition(column))
						.collect(toList());
	}

	private static List<Object> statementValues(Condition where, Condition having) {
		List<Object> whereValues = (List<Object>) where.values();
		if (having == null || having instanceof Condition.All) {
			return whereValues;
		}

		List<?> havingValues = having.values();
		List<Object> statementValues = new ArrayList<>(whereValues.size() + havingValues.size());
		statementValues.addAll(where.values());
		statementValues.addAll(havingValues);

		return statementValues;
	}

	private PreparedStatement prepareStatement(String query) throws SQLException {
		return prepareStatement(query, NO_GENERATED_KEYS);
	}

	private PreparedStatement prepareStatement(String query, String[] generatedKeys) throws SQLException {
		return prepareStatement(query, generatedKeys, queryTimeout);
	}

	private PreparedStatement prepareStatement(String query, String[] generatedKeys, int queryTimeout) throws SQLException {
		session.tracer.enter("prepareStatement", query);
		SQLException exception = null;
		try {
			PreparedStatement statement = generatedKeys.length > 0 ?
							verifyOpenConnection().prepareStatement(query, generatedKeys) :
							verifyOpenConnection().prepareStatement(query);
			// H2 holds the timeout per session, setting it running a command which clears every session's statement cache
			if (statement.getQueryTimeout() != queryTimeout) {
				statement.setQueryTimeout(queryTimeout);
			}

			return statement;
		}
		catch (SQLException e) {
			exception = e;
			throw e;
		}
		finally {
			session.tracer.exit("prepareStatement", exception);
		}
	}

	/**
	 * @param entityType the entityType
	 * @return all hard (non-soft) foreign keys in the domain referencing entities of type {@code entityType}
	 */
	private Collection<ForeignKeyDefinition> hardForeignKeyReferences(EntityType entityType) {
		return hardForeignKeyReferenceCache.computeIfAbsent(entityType, this::initializeHardForeignKeyReferences);
	}

	private List<ForeignKeyDefinition> initializeHardForeignKeyReferences(EntityType entityType) {
		return domain.entities().definitions().stream()
						.flatMap(entityDefinition -> entityDefinition.foreignKeys().definitions().stream())
						.filter(foreignKeyDefinition -> !foreignKeyDefinition.soft())
						.filter(foreignKeyDefinition -> foreignKeyDefinition.attribute().referencedType().equals(entityType))
						.collect(toList());
	}

	private List<Entity> packResult(EntityResultIterator iterator) {
		Exception packingException = null;
		List<Entity> result = new ArrayList<>();
		session.tracer.enter(PACK_RESULT);
		try {
			while (iterator.hasNext()) {
				result.add(iterator.next());
			}

			return unmodifiableList(result);
		}
		catch (Exception e) {
			packingException = e;
			throw e;
		}
		finally {
			session.tracer.exit(PACK_RESULT, packingException, "row count: " + result.size());
		}
	}

	private <T> List<@Nullable T> packResult(ColumnDefinition<T> columnDefinition, ResultSet resultSet) throws SQLException {
		SQLException packingException = null;
		List<@Nullable T> result = new ArrayList<>();
		session.tracer.enter(PACK_RESULT);
		try {
			while (resultSet.next()) {
				result.add(columnDefinition.get(resultSet, 1, database));
			}

			return unmodifiableList(result);
		}
		catch (SQLException e) {
			packingException = e;
			throw e;
		}
		finally {
			session.tracer.exit(PACK_RESULT, packingException, "row count: " + result.size());
		}
	}

	private List<ColumnDefinition<?>> generatedColumns(EntityDefinition entityDefinition) {
		return generatedColumnsCache.computeIfAbsent(entityDefinition.type(), k ->
						entityDefinition.columns().definitions().stream()
										.filter(ColumnDefinition::generated)
										.collect(toList()));
	}

	private List<ColumnDefinition<?>> insertableColumns(EntityDefinition entityDefinition) {
		return insertableColumnsCache.computeIfAbsent(entityDefinition.type(), k ->
						writableColumnDefinitions(entityDefinition, true, true));
	}

	private List<ColumnDefinition<?>> updatableColumns(EntityDefinition entityDefinition) {
		return updatableColumnsCache.computeIfAbsent(entityDefinition.type(), k ->
						writableColumnDefinitions(entityDefinition, true, false));
	}

	private List<Attribute<?>> primaryKeyAndWritableSelectedColumns(EntityType entityType) {
		return primaryKeyAndWritableSelectedColumnsCache.computeIfAbsent(entityType, k ->
						collectPrimaryKeyAndWritableSelectedColumns(entityType));
	}

	private List<Attribute<?>> collectPrimaryKeyAndWritableSelectedColumns(EntityType entityType) {
		EntityDefinition entityDefinition = definition(entityType);
		List<ColumnDefinition<?>> writableAndPrimaryKeyColumns =
						new ArrayList<>(writableColumnDefinitions(entityDefinition, true, true));
		entityDefinition.primaryKey().definitions().forEach(primaryKeyColumn -> {
			if (!writableAndPrimaryKeyColumns.contains(primaryKeyColumn)) {
				writableAndPrimaryKeyColumns.add(primaryKeyColumn);
			}
		});

		return writableAndPrimaryKeyColumns.stream()
						.filter(ColumnDefinition::selected)
						.map(ColumnDefinition::attribute)
						.collect(toList());
	}

	private void rollbackQuietly() {
		session.tracer.enter("rollback");
		SQLException exception = null;
		try {
			session.connection.rollback();
			session.uncommitted = false;
		}
		catch (SQLException e) {
			exception = e;
			LOG.warn("Exception while performing a quiet rollback", e);
		}
		finally {
			session.tracer.exit("rollback", exception);
		}
	}

	// a write outside a transaction starts one as a transaction does, SQLite's taking its write lock before anything is read
	private void startIfTransactionIsNotOpen() throws SQLException {
		if (!session.transactionOpen) {
			database.startTransaction(verifyOpenConnection());
		}
	}

	private void commitIfTransactionIsNotOpen() throws SQLException {
		if (!session.transactionOpen) {
			session.tracer.enter("commit");
			SQLException exception = null;
			try {
				session.connection.commit();
				session.uncommitted = false;
			}
			catch (SQLException e) {
				exception = e;
				throw e;
			}
			finally {
				session.tracer.exit("commit", exception);
			}
		}
		else {
			session.transactionUsed = true;
		}
	}

	/**
	 * Called when an iterator has been closed. Ends the transaction its select began, as a select does, once no
	 * iterator is open, the session otherwise left in a transaction until its next operation, holding what the
	 * database has a read hold: on SQLite the file's read lock, which keeps other connections from writing.
	 * Not for a select for update, the lock of which is the caller's to release, nor within a transaction.
	 * @param forUpdate true if the iterator was based on a select for update
	 */
	private void iteratorClosed(boolean forUpdate) {
		synchronized (session) {
			if (session.openIterators > 0) {
				session.openIterators--;
			}
			Connection connection = session.connection;
			if (forUpdate || session.openIterators > 0 || session.transactionOpen || connection == null) {
				return;
			}
			try {
				if (!connection.isClosed()) {
					commitIfTransactionIsNotOpen();
				}
			}
			catch (SQLException e) {
				LOG.warn("Exception while committing after closing an iterator", e);
				rollbackQuietly();
			}
		}
	}

	private void rollbackQuietlyIfTransactionIsNotOpen() {
		if (session.connection != null && !session.transactionOpen) {
			rollbackQuietly();
		}
	}

	private void rollbackOnFailure(boolean transactionWasOpen) {
		if (!transactionWasOpen && session.transactionOpen) {
			//the operation opened a transaction and abandoned it, roll it back
			//instead of leaving the connection stuck inside it for the next caller
			rollbackTransaction();
		}
		else {
			rollbackQuietlyIfTransactionIsNotOpen();
		}
	}

	// A failure is logged by what failed: what a database refuses is an outcome, not a fault, and the values, which may be
	// anyone's data, only with DEBUG enabled, where they are asked for. And once, where it failed: a select failing
	// within an insert or update is logged with its own statement, not again with theirs
	private void logFailure(@Nullable String statement, List<?> values, List<ColumnDefinition<?>> columnDefinitions, Exception exception, Operation operation) {
		if (exception == loggedFailure) {
			return;
		}
		loggedFailure = exception;
		String message = logMessage(user(), statement, LOG.isDebugEnabled() ? createValueString(values, columnDefinitions) : null, exception);
		switch (failureLevel(errorType(exception, operation))) {
			case DEBUG:
				LOG.debug(message, exception);
				break;
			case WARN:
				LOG.warn(message);
				break;
			default:
				LOG.error(message, exception);
				break;
		}
	}

	private @Nullable ErrorType errorType(Exception exception, Operation operation) {
		if (exception instanceof SQLException) {
			return database.exception((SQLException) exception, operation).errorType().orElse(null);
		}
		if (exception instanceof DatabaseException) {
			return ((DatabaseException) exception).errorType().orElse(null);
		}

		return null;
	}

	/**
	 * @param errorType the error type of a failure, null for one without a type
	 * @return the level to log the failure at: what a database refuses an outcome, DEBUG, a row locked, a deadlock or a
	 * timeout a matter of load, WARN, and the rest a fault, ERROR, a missing privilege or a table not found included
	 */
	static Level failureLevel(@Nullable ErrorType errorType) {
		if (errorType == null) {
			return Level.ERROR;
		}
		switch (errorType) {
			case UNIQUE_CONSTRAINT:
			case REFERENTIAL_INTEGRITY:
			case PARENT_MISSING:
			case CHILD_EXISTS:
			case NULL_VALUE:
			case CHECK_CONSTRAINT:
			case EXCLUSION_CONSTRAINT:
			case VALUE_TOO_LARGE:
				return Level.DEBUG;
			case ROW_LOCKED:
			case DEADLOCK:
			case TIMEOUT:
				return Level.WARN;
			default:
				return Level.ERROR;
		}
	}

	/**
	 * @param user the user
	 * @param statement the statement, or the name of the function, procedure or report, null for a failure before there was one
	 * @param values the values, null to leave them out, cut to {@link #MAX_LOGGED_VALUES_LENGTH}
	 * @param exception the exception, null for none
	 * @return the log message
	 */
	static String logMessage(User user, @Nullable String statement, @Nullable String values, @Nullable Exception exception) {
		StringBuilder message = new StringBuilder(user.toString()).append("\n").append(statement == null ? "no sql statement" : statement);
		if (values != null) {
			message.append(", [").append(values.length() > MAX_LOGGED_VALUES_LENGTH ?
							values.substring(0, MAX_LOGGED_VALUES_LENGTH) + "... " + values.length() + " characters" : values).append("]");
		}
		if (exception != null) {
			message.append("\n [Exception: ").append(exception.getMessage()).append("]");
		}

		return message.toString();
	}

	private void countQuery(Operation operation) {
		switch (operation) {
			case SELECT:
				database.queryCounter().select();
				break;
			case INSERT:
				database.queryCounter().insert();
				break;
			case UPDATE:
				database.queryCounter().update();
				break;
			case DELETE:
				database.queryCounter().delete();
				break;
			default:
				break;
		}
	}

	/**
	 * @return the connection, for anything but ending the transaction by rolling it back, see {@link #openConnection()}
	 * @throws DatabaseException in case the open transaction has failed, its failure again, already logged
	 * @throws SQLException in case the connection is not open
	 */
	private Connection verifyOpenConnection() throws SQLException {
		if (session.transactionFailure != null) {
			DatabaseException failure = database.exception(session.transactionFailure, OTHER);
			loggedFailure = failure;
			throw failure;
		}

		return openConnection();
	}

	/**
	 * PostgreSQL aborts a transaction a statement fails in, and rolls it back when told to commit it, which its driver
	 * does not report. An aborted transaction does not accept a savepoint, and one more makes no difference to another.
	 * @param connection the connection
	 * @throws DatabaseException in case the open transaction has been aborted, the failure aborting it again
	 */
	private void verifyNotAborted(Connection connection) {
		if (session.statementFailure != null) {
			try {
				connection.setSavepoint();
			}
			catch (SQLException e) {
				LOG.error("Exception during transaction commit, the transaction having been aborted", e);
				throw database.exception(session.statementFailure, OTHER);
			}
		}
	}

	private Connection openConnection() throws SQLException {
		Connection connection = session.connection;
		if (closed || connection == null || connection.isClosed()) {
			throw new SQLException(CONNECTION_IS_CLOSED);
		}
		session.uncommitted = true;
		if (parent != null && configured != session.attached) {
			//the parent configures the connections attached to it for its own domain only, and on each attachment,
			//as Domain.configure(Connection) promises, so a joined domain configures on each attachment as well
			domain.configure(connection);
			configured = session.attached;
		}

		return connection;
	}

	private boolean connectionValid() {
		Connection connection = session.connection;

		return connection != null && database.connectionValid(connection);
	}

	private void closeConnection() {
		Connection connection = session.connection;
		try {
			if (connection != null && (session.uncommitted || session.handedOut) && !connection.isClosed()) {
				connection.rollback();
			}
		}
		catch (SQLException ex) {
			LOG.warn("Failed to rollback during connection close, connection may be invalid: {}", ex.getMessage());
		}
		try {
			if (connection != null) {
				connection.close();
				session.connection = null;
			}
		}
		catch (Exception ignored) {/*ignored*/}
		session.transactionEnded();
	}

	/**
	 * The parent, for ending a transaction through a joined connection, which it may do even after the parent has
	 * moved to another connection, see {@link #joined()}, since a caller recovering from the failure that follows
	 * needs to roll back, {@link EntityConnection#transaction(EntityConnection, Transactional)} for example.
	 * @return the parent
	 * @throws DatabaseException in case this joined connection is closed
	 */
	private LocalEntityConnection parent() {
		if (closed) {
			throw new DatabaseException(CONNECTION_IS_CLOSED);
		}

		return requireNonNull(parent);
	}

	/**
	 * The parent, for starting a transaction or setting, rolling back to or releasing a savepoint through a joined
	 * connection, which it can not take part in once the parent has moved to another connection.
	 * @return the parent
	 * @throws DatabaseException in case this joined connection is not {@link #joined()}
	 */
	private LocalEntityConnection joinedParent() {
		if (!joined()) {
			throw new DatabaseException(CONNECTION_IS_CLOSED);
		}

		return requireNonNull(parent);
	}

	/**
	 * @return false in case this joined connection is closed, or its JDBC connection is gone, closed by the parent or
	 * detached from it, in which case the parent may be on another connection, which this one is not joined to
	 */
	private boolean joined() {
		synchronized (session) {
			return !closed && session.connection != null;
		}
	}

	private void throwIfJoined() {
		if (parent != null) {
			throw new UnsupportedOperationException("The JDBC connection of a joined connection is the one it joined's");
		}
	}

	/**
	 * Returns a User with the username from the meta-data retrieved from the given connection
	 * @param connection the connection
	 * @return a user based on the information gleamed from the given connection
	 * @throws DatabaseException in case of an exception while retrieving the username from the connection meta-data
	 * @see java.sql.DatabaseMetaData#getUserName()
	 */
	private static User user(Connection connection) {
		validate(connection);
		try {
			String username = connection.getMetaData().getUserName();
			if (username == null) {
				throw new DatabaseException("The database did not provide a username via connection metadata");
			}

			return META_DATA_USERS.computeIfAbsent(username, User::user);
		}
		catch (SQLException e) {
			throw new DatabaseException(e, "Failed to retrieve database username from connection metadata. Connection may be invalid or database may not support getUserName()");
		}
	}

	private static void validate(Connection connection) {
		try {
			if (connection.isClosed()) {
				throw new DatabaseException(CONNECTION_IS_CLOSED);
			}
		}
		catch (SQLException exception) {
			throw new DatabaseException(exception, "Connection invalid");
		}
	}

	/**
	 * Disables auto-commit on the given connection and returns it.
	 * @param connection the connection
	 * @return the connection with auto-commit disabled
	 * @throws DatabaseException in case disabling auto-commit fails
	 */
	private static Connection disableAutoCommit(Connection connection) {
		requireNonNull(connection);
		try {
			connection.setAutoCommit(false);

			return connection;
		}
		catch (SQLException e) {
			LOG.error("Unable to disable auto commit on connection, assuming invalid state", e);
			throw new DatabaseException(e, "Failed to configure database connection: Unable to disable auto-commit");
		}
	}

	private Set<Column<?>> lazyColumns(Entity entity) {
		return lazyColumns(singletonList(entity), entity.definition());
	}

	private Set<Column<?>> lazyColumns(List<Entity> entities, EntityDefinition entityDefinition) {
		List<Column<?>> lazyColumns = lazyColumnsCache.computeIfAbsent(entityDefinition.type(), k ->
						entityDefinition.columns().definitions().stream()
										.filter(definition -> !definition.selected())
										.map(ColumnDefinition::attribute)
										.collect(toList()));
		if (lazyColumns.isEmpty()) {
			return emptySet();
		}
		Set<Column<?>> included = new HashSet<>();
		lazyColumns = new ArrayList<>(lazyColumns);
		for (Entity entity : entities) {
			if (lazyColumns.isEmpty()) {
				break;
			}
			for (Iterator<Column<?>> iterator = lazyColumns.iterator(); iterator.hasNext(); ) {
				Column<?> column = iterator.next();
				if (entity.contains(column)) {
					included.add(column);
					iterator.remove();
				}
			}
		}

		return included;
	}

	private void throwIfReadOnly(Collection<Entity> entities) {
		for (Entity entity : entities) {
			throwIfReadOnly(entity.type());
		}
	}

	private void throwIfReadOnly(Set<EntityType> entityTypes) {
		for (EntityType entityType : entityTypes) {
			throwIfReadOnly(entityType);
		}
	}

	private void throwIfReadOnly(EntityType entityType) {
		if (definition(entityType).readOnly()) {
			throw new DatabaseException("Entities of type: " + entityType + " are read only");
		}
	}

	private void throwDatabaseException(Exception exception, Operation operation) {
		if (exception instanceof SQLException) {
			throw databaseException((SQLException) exception, operation);
		}
		//by a function, procedure or report, possibly one of its own statements having failed
		statementFailed(new SQLException(exception.getMessage()));
	}

	private void statementFailed(SQLException exception) {
		synchronized (session) {
			if (!session.transactionOpen) {
				return;
			}
			if (session.statementFailure == null) {
				session.statementFailure = exception;
			}
			//without anything having come before it there is nothing to lose, nor has the transaction necessarily begun,
			//which on SQL Server looks the same as it having ended
			if (session.transactionFailure == null && session.connection != null && (session.transactionUsed || session.handedOut)
							&& database.transactionEnded(session.connection, exception)) {
				session.transactionFailure = exception;
			}
		}
	}

	/**
	 * What every statement failing goes through, for a deadlock to fail the open transaction, most databases having
	 * rolled it back, what follows it otherwise being committed without what came before it, as does any other failure
	 * the database has rolled it back for. The rest may have aborted it, see {@link #verifyNotAborted(Connection)}.
	 * @param exception the exception
	 * @param operation the operation
	 * @return the exception to throw
	 */
	DatabaseException databaseException(SQLException exception, Operation operation) {
		DatabaseException databaseException = database.exception(exception, operation);
		synchronized (session) {
			if (session.transactionOpen && databaseException.errorType().orElse(null) == ErrorType.DEADLOCK) {
				session.transactionFailure = exception;
			}
		}
		statementFailed(exception);

		return databaseException;
	}

	private EntityDefinition definition(EntityType entityType) {
		return domain.entities().definition(entityType);
	}

	private @Nullable List<Entity> cachedResult(Select select) {
		DefaultQueryCache cache = queryCache;
		if (cache != null && !select.forUpdate().isPresent()) {
			return cache.cached.get(select);
		}

		return null;
	}

	private List<Entity> cacheResult(Select select, List<Entity> result) {
		DefaultQueryCache cache = queryCache;
		if (cache != null && !select.forUpdate().isPresent()) {
			LOG.debug("Caching result for select {}, size {}", select, result.size());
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

	private static @Nullable Entity entity(@Nullable Key key, Map<Key, Entity> entityKeyMap) {
		if (key == null) {
			return null;
		}
		Entity entity = entityKeyMap.get(key);
		if (entity == null) {
			//if the referenced entity is not found (it's been deleted or has been filtered out of an underlying view for example),
			//we create an empty entity wrapping the key since that's the best we can do under the circumstances
			entity = Entity.entity(key).immutable();
		}

		return entity;
	}

	// distinct unless specified otherwise, or ordered by another column, which distinct values can not be
	private static boolean distinct(Values<?> values) {
		return values.distinct().orElseGet(() -> values.orderBy()
						.map(orderBy -> orderBy.columns().stream()
										.allMatch(orderByColumn -> orderByColumn.column().equals(values.column())))
						.orElse(true));
	}

	private static PreparedStatement setParameterValues(PreparedStatement statement, List<ColumnDefinition<?>> statementColumns,
																											List<?> statementValues, Database database) throws SQLException {
		if (statementColumns.isEmpty()) {
			return statement;
		}
		if (statementColumns.size() != statementValues.size()) {
			throw new SQLException("Parameter column value count mismatch: " +
							"expected: " + statementValues.size() + ", got: " + statementColumns.size());
		}

		for (int i = 0; i < statementColumns.size(); i++) {
			setParameterValue(statement, (ColumnDefinition<Object>) statementColumns.get(i), statementValues.get(i), i + 1, database);
		}

		return statement;
	}

	private static <T> void setParameterValue(PreparedStatement statement, ColumnDefinition<T> columnDefinition,
																						T value, int parameterIndex, Database database) throws SQLException {
		try {
			columnDefinition.set(statement, parameterIndex, value, database);
		}
		catch (SQLException e) {
			LOG.error("Unable to set parameter: {}, value class: {}", columnDefinition, value == null ? "null" : value.getClass(), e);
			LOG.debug("Unable to set parameter: {}, value: {}", columnDefinition, value);
			throw e;
		}
	}

	/**
	 * Returns all updatable {@link Column}s which original value differs from the one in the comparison entity,
	 * returns an empty Collection if all of {@code entity}s original values match the values found in {@code comparison}.
	 * Note that for non-selected columns, only values populated in both entities are included in this comparison.
	 * @param entity the entity instance to check
	 * @param comparison the entity instance to compare with
	 * @return the updatable columns which values differ from the ones in the comparison entity
	 * @see ColumnDefinition#selected()
	 */
	static Collection<Column<?>> modifiedColumns(Entity entity, Entity comparison) {
		return entity.entrySet().stream()
						.map(entry -> entity.definition().attributes().definition(entry.getKey()))
						.filter(ColumnDefinition.class::isInstance)
						.map(attributeDefinition -> (ColumnDefinition<?>) attributeDefinition)
						.filter(columnDefinition -> columnDefinition.updatable()
										&& (columnDefinition.selected() || (entity.contains(columnDefinition.attribute()) && comparison.contains(columnDefinition.attribute())))
										&& valueMissingOrModified(entity, comparison, columnDefinition.attribute()))
						.map(ColumnDefinition::attribute)
						.collect(toList());
	}

	/**
	 * @param entity the entity instance to check
	 * @param comparison the entity instance to compare with
	 * @param attribute the attribute to check
	 * @param <T> the attribute type
	 * @return true if the value is missing or the original value differs from the one in the comparison entity
	 */
	static <T> boolean valueMissingOrModified(Entity entity, Entity comparison, Attribute<T> attribute) {
		if (!comparison.contains(attribute)) {
			return true;
		}

		T originalValue = entity.original(attribute);
		T comparisonValue = comparison.get(attribute);
		if (attribute.type().isByteArray()) {
			return !Arrays.equals((byte[]) originalValue, (byte[]) comparisonValue);
		}
		if (attribute.type().isOffsetDateTime() && originalValue != null && comparisonValue != null) {
			// by instant, a database keeping the instant alone returning it in an offset of its own
			return !((OffsetDateTime) originalValue).isEqual((OffsetDateTime) comparisonValue);
		}

		return !Objects.equals(originalValue, comparisonValue);
	}

	/**
	 * Populates the given lists with applicable columns and values.
	 * @param entity the Entity instance
	 * @param columnDefinitions the columns the entity type is based on
	 * @param statementColumns the list to populate with the columns to use in the statement
	 * @param statementValues the list to populate with the values to be used in the statement
	 * @param includeIf the Predicate to apply when checking to see if the column should be included
	 */
	private static void populateColumnsAndValues(Entity entity,
																							 List<ColumnDefinition<?>> columnDefinitions,
																							 List<ColumnDefinition<?>> statementColumns,
																							 List<@Nullable Object> statementValues,
																							 Predicate<ColumnDefinition<?>> includeIf) {
		for (int i = 0; i < columnDefinitions.size(); i++) {
			ColumnDefinition<?> columnDefinition = columnDefinitions.get(i);
			if (includeIf.test(columnDefinition)) {
				statementColumns.add(columnDefinition);
				statementValues.add(entity.get(columnDefinition.attribute()));
			}
		}
	}

	private static boolean containsReferencedColumns(Entity entity, List<Reference<?>> references) {
		return references.stream()
						.map(Reference::column)
						.allMatch(entity::contains);
	}

	private static boolean missingReferenceColumn(ForeignKeyDefinition foreignKeyDefinition, Set<Attribute<?>> attributes) {
		return !foreignKeyDefinition.attribute().references().stream()
						.map(Reference::column)
						.allMatch(attributes::contains);
	}

	private static Collection<Attribute<?>> attributesToSelect(ForeignKeyDefinition foreignKeyDefinition,
																														 Collection<? extends Attribute<?>> referencedAttributes) {
		if (foreignKeyDefinition.include().isEmpty()) {
			return emptyList();
		}

		Set<Attribute<?>> selectAttributes = new HashSet<>(foreignKeyDefinition.include());
		selectAttributes.addAll(referencedAttributes);

		return selectAttributes;
	}

	private static Collection<ForeignKeyDefinition> foreignKeysToPopulate(Select select, EntityDefinition entityDefinition) {
		Collection<ForeignKeyDefinition> foreignKeyDefinitions = entityDefinition.foreignKeys().definitions();
		if (select.attributes().isEmpty()) {
			return foreignKeyDefinitions;
		}

		Set<Attribute<?>> selectAttributes = new HashSet<>(select.attributes());

		return foreignKeyDefinitions.stream()
						.filter(foreignKeyDefinition -> selectAttributes.contains(foreignKeyDefinition.attribute()))
						.collect(toList());
	}

	// package-private for the tests
	static String createValueString(List<?> values, List<ColumnDefinition<?>> columnDefinitions) {
		if (columnDefinitions.isEmpty() || columnDefinitions.size() != values.size()) {
			return values.stream()
							.map(Objects::toString)
							.collect(Collectors.joining(", "));
		}
		List<String> stringValues = new ArrayList<>(values.size());
		for (int i = 0; i < values.size(); i++) {
			ColumnDefinition<Object> columnDefinition = (ColumnDefinition<Object>) columnDefinitions.get(i);
			Object columnValue = columnValue(columnDefinition, values.get(i));
			stringValues.add(columnValue == null ? "null" : addSingleQuotes(columnDefinition.sqlType(), String.valueOf(columnValue)));
		}

		return String.join(", ", stringValues);
	}

	// The value as set in the statement, 1 for a boolean an integer column holds, so the logged values can be pasted
	// into it for debugging. A best effort, without the statement, which a converter rarely needs, the value as it is
	// where the converter fails, since creating a log message should never fail
	private static @Nullable Object columnValue(ColumnDefinition<Object> columnDefinition, @Nullable Object value) {
		try {
			Column.Converter<Object, Object> converter = columnDefinition.converter();

			return value != null || converter.handlesNull() ? converter.toColumn(value, null) : null;
		}
		catch (Exception e) {
			return value;
		}
	}

	private static String addSingleQuotes(int columnType, String string) {
		switch (columnType) {
			case Types.VARCHAR:
			case Types.CHAR:
			case Types.DATE:
			case Types.TIME:
			case Types.TIMESTAMP:
			case Types.TIMESTAMP_WITH_TIMEZONE:
				return "'" + string + "'";
			default:
				return string;
		}
	}

	private static void closeSilently(@Nullable AutoCloseable closeable) {
		try {
			if (closeable != null) {
				closeable.close();
			}
		}
		catch (Exception ignored) {/*ignored*/}
	}

	static Database configureDatabase(Database database, Domain domain) {
		new DatabaseConfiguration(domain, database).configure();

		return database;
	}

	private static Map<Key, Entity> primaryKeyMap(Collection<Entity> entities) {
		return entities.stream()
						.collect(toMap(Entity::primaryKey, identity(), ThrowIfNonUnique.INSTANCE));
	}

	private static final class ThrowIfNonUnique implements BinaryOperator<Entity> {

		private static final ThrowIfNonUnique INSTANCE = new ThrowIfNonUnique();

		@Override
		public Entity apply(Entity entity, Entity other) {
			throw new IllegalStateException("Non-unique primary key: " + entity.primaryKey());
		}
	}

	/**
	 * The JDBC connection with its transaction state and method tracer, shared by a connection and those
	 * joined to it, and the monitor guarding its statements, so that a connection shared between threads
	 * (such as a Swing worker and the EDT) does not interleave statements. Note that connections synchronize
	 * against each other only when joined.
	 */
	private static final class Session {

		//in the order set, tracked here rather than left to the database, since databases disagree on which
		//savepoints remain after a rollback or release, and some accept one whose transaction has ended
		private final Map<Savepoint, java.sql.Savepoint> savepoints = new LinkedHashMap<>();

		private @Nullable Connection connection;
		private boolean transactionOpen = false;
		//whether an operation has succeeded in the open transaction
		private boolean transactionUsed = false;
		//the failure leaving the open transaction with nothing but being rolled back, one the database has rolled it back
		//for, the next statement beginning another, or a failed rollback to a savepoint, null for none
		private @Nullable SQLException transactionFailure;
		//the first statement failure in the open transaction, since last rolled back to a savepoint, null for none
		private @Nullable SQLException statementFailure;
		//whether the connection may hold work neither committed nor rolled back, set on each use and on arrival, its
		//state unknown, so that closing rolls back only then, a rollback clearing H2's statement cache for the session
		private boolean uncommitted = true;
		//whether the connection has been handed out, see connection(), work done on it since being unseen here, so that
		//closing always rolls back, Oracle otherwise committing such work on close and Derby refusing to close
		private boolean handedOut = false;
		private MethodTracer tracer = MethodTracer.NO_OP;
		//the number of times a connection has been attached, for the connections joined to this one to configure each
		private long attached = 0;
		//the number of iterators open, the last one closed ending the transaction their selects began
		private int openIterators = 0;

		private Session(Connection connection) {
			this.connection = connection;
		}

		private java.sql.Savepoint savepoint(Savepoint savepoint) {
			if (!transactionOpen) {
				throw new IllegalStateException(TRANSACTION_IS_NOT_OPEN);
			}
			java.sql.Savepoint jdbcSavepoint = savepoints.get(savepoint);
			if (jdbcSavepoint == null) {
				throw new IllegalStateException("The savepoint has ended, or is not this connection's: " + savepoint);
			}

			return jdbcSavepoint;
		}

		/**
		 * Ends the given savepoint, along with the ones set after it
		 */
		private void end(Savepoint savepoint) {
			boolean ending = false;
			Iterator<Savepoint> iterator = savepoints.keySet().iterator();
			while (iterator.hasNext()) {
				if (iterator.next().equals(savepoint)) {
					ending = true;
				}
				if (ending) {
					iterator.remove();
				}
			}
		}

		private void transactionEnded() {
			transactionOpen = false;
			transactionUsed = false;
			transactionFailure = null;
			statementFailure = null;
			uncommitted = false;
			savepoints.clear();
		}
	}

	private final class DefaultQueryCache implements QueryCache {

		private final Map<Select, List<Entity>> cached = new HashMap<>();

		@Override
		public void close() {
			synchronized (session) {
				cached.clear();
				if (queryCache == this) {
					queryCache = null;
				}
			}
		}
	}

	private static final class DatabaseConfiguration {

		private static final Set<DatabaseConfiguration> CONFIGURED_DATABASES = new HashSet<>();

		private final Domain domain;
		private final Database database;
		private final int hashCode;

		private DatabaseConfiguration(Domain domain, Database database) {
			this.domain = domain;
			this.database = database;
			this.hashCode = Objects.hash(domain.type(), database);
		}

		@Override
		public boolean equals(Object object) {
			if (this == object) {
				return true;
			}
			if (!(object instanceof DatabaseConfiguration)) {
				return false;
			}

			DatabaseConfiguration that = (DatabaseConfiguration) object;

			return Objects.equals(domain.type(), that.domain.type()) && database == that.database;
		}

		@Override
		public int hashCode() {
			return hashCode;
		}

		private void configure() {
			synchronized (CONFIGURED_DATABASES) {
				if (!CONFIGURED_DATABASES.contains(this)) {
					domain.configure(database);
					CONFIGURED_DATABASES.add(this);
				}
			}
		}
	}
}