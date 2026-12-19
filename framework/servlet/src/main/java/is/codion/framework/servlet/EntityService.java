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
 * Copyright (c) 2023 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.servlet;

import is.codion.common.db.exception.AuthenticationException;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.db.exception.QueryTimeoutException;
import is.codion.common.db.exception.ReferentialIntegrityException;
import is.codion.common.db.exception.UniqueConstraintException;
import is.codion.common.rmi.client.ConnectionRequest;
import is.codion.common.rmi.server.AuxiliaryServer;
import is.codion.common.rmi.server.Server;
import is.codion.common.rmi.server.ServerAdmin;
import is.codion.common.rmi.server.exception.ConnectionNotAvailableException;
import is.codion.common.rmi.server.exception.ServerAuthenticationException;
import is.codion.common.rmi.server.exception.ServerException;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.common.utilities.user.User;
import is.codion.common.utilities.version.Version;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.EntityConnection.Savepoint;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.EntityConnection.Update;
import is.codion.framework.db.EntityConnection.Values;
import is.codion.framework.db.exception.DeleteEntityException;
import is.codion.framework.db.exception.EntityModifiedException;
import is.codion.framework.db.exception.EntityNotFoundException;
import is.codion.framework.db.exception.InsertEntityException;
import is.codion.framework.db.exception.MultipleEntitiesFoundException;
import is.codion.framework.db.exception.UpdateEntityException;
import is.codion.framework.db.rmi.ServerEntityConnection;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.operation.FunctionType;
import is.codion.framework.domain.operation.ProcedureType;
import is.codion.framework.domain.report.ReportException;
import is.codion.framework.domain.report.ReportType;
import is.codion.framework.json.db.EntityConnectionSerializers;
import is.codion.framework.json.db.ErrorEnvelope;
import is.codion.framework.json.db.ErrorKind;
import is.codion.framework.json.domain.EntityObjectMapper;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.javalin.Javalin;
import io.javalin.community.ssl.SslConfig;
import io.javalin.community.ssl.SslPlugin;
import io.javalin.config.JavalinConfig;
import io.javalin.http.ContentType;
import io.javalin.http.Context;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.eclipse.jetty.http.HttpStatus;
import org.eclipse.jetty.io.EofException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.io.Serial;
import java.io.UncheckedIOException;
import java.rmi.RemoteException;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

import static is.codion.common.utilities.Configuration.*;
import static is.codion.common.utilities.Serializer.serialize;
import static is.codion.common.utilities.Text.nullOrEmpty;
import static is.codion.framework.json.db.ErrorEnvelope.*;
import static is.codion.framework.json.domain.EntityObjectMapper.ENTITY_LIST_REFERENCE;
import static is.codion.framework.json.domain.EntityObjectMapper.KEY_LIST_REFERENCE;
import static java.lang.Boolean.parseBoolean;
import static java.lang.Math.max;
import static java.lang.Math.min;
import static java.util.Objects.requireNonNull;

/**
 * An {@link AuxiliaryServer} implementation providing HTTP based entity services.
 */
public final class EntityService implements AuxiliaryServer {

	private static final Logger LOG = LoggerFactory.getLogger(EntityService.class);

	/**
	 * The port on which the http server is made available to clients, unless {@link #SECURE} is enabled.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 8080
	 * </ul>
	 * @see #SECURE
	 */
	public static final PropertyValue<Integer> PORT = integerValue("codion.server.http.port", 8080);

	/**
	 * The port on which the https server is made available to clients.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 4443
	 * </ul>
	 * @see #SECURE
	 */
	public static final PropertyValue<Integer> SECURE_PORT = integerValue("codion.server.http.securePort", 4443);

	/**
	 * Specifies whether https should be used.
	 * <p>Note that when enabled the service listens on {@link #SECURE_PORT} only, {@link #PORT} is not bound.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	public static final PropertyValue<Boolean> SECURE = booleanValue("codion.server.http.secure", true);

	/**
	 * The https keystore to use, on the classpath, read when the server starts, with the password specified
	 * by {@link #KEYSTORE_PASSWORD}, not to be combined with {@link #KEYSTORE_PATH}
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: null
	 * </ul>
	 */
	public static final PropertyValue<String> CLASSPATH_KEYSTORE = stringValue("codion.server.http.classpathKeyStore");

	/**
	 * Specifies the keystore to use for securing http connections.
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: null
	 * </ul>
	 * @see #CLASSPATH_KEYSTORE
	 */
	public static final PropertyValue<String> KEYSTORE_PATH = stringValue("codion.server.http.keyStore");

	/**
	 * Specifies the password for the keystore used for securing http connections.
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: null
	 * </ul>
	 */
	public static final PropertyValue<String> KEYSTORE_PASSWORD =
					stringValue("codion.server.http.keyStorePassword");

	/**
	 * Specifies whether the HTTP server handles requests on virtual threads.
	 * <p>Use JDK 24 or later with virtual threads. Before JDK 24 a virtual thread blocking inside a {@code synchronized}
	 * block pins its carrier thread (JEP 491), and a connection makes each database call inside one, so under load every
	 * carrier thread may end up pinned waiting on the database, stalling the server.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 */
	public static final PropertyValue<Boolean> VIRTUAL_THREADS =
					booleanValue("codion.server.http.virtualThreads", false);

	/**
	 * Specifies whether java serialization based services should be enabled.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 */
	public static final PropertyValue<Boolean> SERIALIZATION = booleanValue("codion.server.http.serialization", false);

	/**
	 * Specifies whether json based services should be enabled.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	public static final PropertyValue<Boolean> JSON = booleanValue("codion.server.http.json", true);

	static final String DOMAIN_TYPE = "domainType";
	static final String CLIENT_TYPE = "clientType";
	static final String CONNECTION_ID = "connectionId";
	static final String CLIENT_VERSION = "clientVersion";
	static final String CLIENT_LOCALE = "clientLocale";
	static final String CLIENT_TIME_ZONE = "clientTimeZone";
	static final String TRANSACTION_OPEN = "transactionOpen";

	private static final String AUTHORIZATION = "Authorization";
	private static final String BASIC_PREFIX = "basic ";
	private static final String X_FORWARDED_FOR = "X-Forwarded-For";
	private static final int BASIC_PREFIX_LENGTH = BASIC_PREFIX.length();

	private static final String URL_SERIAL = "entities/serial/";
	private static final String URL_JSON = "entities/json/";
	private static final String PARAMETER = "parameter";
	private static final String INTERNAL_ERROR = "Internal server error";
	private static final String TRANSACTION_LOST = "The transaction has been rolled back, the session it was open in having been lost";
	private static final int DISCARD_BUFFER_SIZE = 8192;
	private static final String AUTHENTICATED = "authenticated";

	private final EntitiesHandler entitiesHandler = new EntitiesHandler();
	private final CloseHandler closeHandler = new CloseHandler();
	private final StartTransactionHandler startTransactionHandler = new StartTransactionHandler();
	private final CommitTransactionHandler commitTransactionHandler = new CommitTransactionHandler();
	private final RollbackTransactionHandler rollbackTransactionHandler = new RollbackTransactionHandler();
	private final IsTransactionOpenHandler isTransactionOpenHandler = new IsTransactionOpenHandler();
	private final SavepointHandler savepointHandler = new SavepointHandler();
	private final RollbackSavepointHandler rollbackSavepointHandler = new RollbackSavepointHandler();
	private final ReleaseSavepointHandler releaseSavepointHandler = new ReleaseSavepointHandler();
	private final SelectHandler selectHandler = new SelectHandler();
	private final SelectByKeyHandler selectByKeyHandler = new SelectByKeyHandler();
	private final InsertHandler insertHandler = new InsertHandler();
	private final InsertSelectHandler insertSelectHandler = new InsertSelectHandler();
	private final UpdateHandler updateHandler = new UpdateHandler();
	private final UpdateSelectHandler updateSelectHandler = new UpdateSelectHandler();
	private final UpdateByConditionHandler updateByConditionHandler = new UpdateByConditionHandler();
	private final DeleteHandler deleteHandler = new DeleteHandler();
	private final DeleteByKeyHandler deleteByKeyHandler = new DeleteByKeyHandler();
	private final ValuesHandler valuesHandler = new ValuesHandler();
	private final CountHandler countHandler = new CountHandler();
	private final DependenciesHandler dependenciesHandler = new DependenciesHandler();
	private final ProcedureHandler procedureHandler = new ProcedureHandler();
	private final FunctionHandler functionHandler = new FunctionHandler();
	private final ReportHandler reportHandler = new ReportHandler();

	private final Server<ServerEntityConnection, ? extends ServerAdmin> server;
	private final Javalin javalin;
	private final int port;
	private final int securePort;
	private final boolean serialization = SERIALIZATION.getOrThrow();
	private final boolean json = JSON.getOrThrow();
	private final boolean sslEnabled;
	private final boolean virtualThreads;

	//keyed by the name of the domain a client connects with, the one a request names in its header
	private final Map<String, EntityObjectMapper> domainObjectMappers = new ConcurrentHashMap<>();

	EntityService(Server<ServerEntityConnection, ? extends ServerAdmin> server) {
		this.server = requireNonNull(server);
		this.port = PORT.getOrThrow();
		this.securePort = SECURE_PORT.getOrThrow();
		this.sslEnabled = SECURE.getOrThrow();
		this.virtualThreads = VIRTUAL_THREADS.getOrThrow();
		this.javalin = Javalin.create(new JavalinConfigurer());
	}

	@Override
	public void start() {
		javalin.start(sslEnabled ? securePort : port);
	}

	@Override
	public void stop() {
		if (javalin != null) {
			javalin.stop();
		}
	}

	@Override
	public String information() {
		return "Entity Service " + Version.version()
						+ (sslEnabled ? " started on securePort: " + securePort : " started on port: " + port)
						+ ", sslEnabled: " + sslEnabled;
	}

	private final class EntitiesHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				context.status(HttpStatus.OK_200);
				writeSerial(context, connection.entities());
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class CloseHandler {

		private void handle(Context context) {
			try {
				//not a transaction's operation, closed whatever the client believes of it
				connect(context).close();
				context.req().getSession().invalidate();
				context.status(HttpStatus.OK_200);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class IsTransactionOpenHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_OCTET_STREAM);
				writeSerial(context, connection.transactionOpen());
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_JSON);
				writeJson(context, objectMapper.writer(), connection.transactionOpen());
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class StartTransactionHandler {

		private void handle(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				connection.startTransaction();
				context.status(HttpStatus.OK_200);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class RollbackTransactionHandler {

		private void handle(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				connection.rollbackTransaction();
				context.status(HttpStatus.OK_200);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class CommitTransactionHandler {

		private void handle(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				connection.commitTransaction();
				context.status(HttpStatus.OK_200);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class SavepointHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_OCTET_STREAM);
				writeSerial(context, connection.savepoint());
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_JSON);
				writeJson(context, objectMapper.writer(), connection.savepoint());
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class RollbackSavepointHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				connection.rollback((Savepoint) deserialize(context.req()));
				context.status(HttpStatus.OK_200);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				connection.rollback(objectMapper.readValue(context.req().getInputStream(), Savepoint.class));
				context.status(HttpStatus.OK_200);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class ReleaseSavepointHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				connection.release((Savepoint) deserialize(context.req()));
				context.status(HttpStatus.OK_200);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				connection.release(objectMapper.readValue(context.req().getInputStream(), Savepoint.class));
				context.status(HttpStatus.OK_200);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	/**
	 * An operation's json request, {@code {"<typeName>": name, "parameter": value}}, read as it arrives. The parameter
	 * is deserialized from the stream once the operation's type is known, as the client writes it, without a copy of it
	 * in between; where it comes before the type's name it is read as a tree first, converted once the name is known.
	 * Other fields are skipped.
	 */
	private static <T> Operation<T> operation(Context context, EntityObjectMapper objectMapper, String typeName,
																						Function<String, T> type, Function<T, JavaType> parameterType) throws IOException {
		try (JsonParser parser = objectMapper.createParser(context.req().getInputStream())) {
			if (parser.nextToken() != JsonToken.START_OBJECT) {
				throw new IllegalArgumentException("The request is not a json object");
			}
			T operationType = null;
			Object parameter = null;
			JsonNode parameterFirst = null;
			while (parser.nextToken() == JsonToken.FIELD_NAME) {
				String field = parser.currentName();
				JsonToken value = parser.nextToken();
				if (typeName.equals(field)) {
					if (value != JsonToken.VALUE_STRING) {
						throw new IllegalArgumentException("The request's " + typeName + " is not a string");
					}
					operationType = type.apply(parser.getText());
				}
				else if (PARAMETER.equals(field)) {
					if (operationType == null) {
						parameterFirst = objectMapper.readTree(parser);
					}
					else {
						parameter = objectMapper.readValue(parser, parameterType.apply(operationType));
					}
				}
				else {
					parser.skipChildren();
				}
			}
			if (operationType == null) {
				throw new IllegalArgumentException("The request has no " + typeName);
			}
			if (parameterFirst != null) {
				parameter = objectMapper.treeToValue(parameterFirst, parameterType.apply(operationType));
			}

			return new Operation<>(operationType, parameter);
		}
	}

	private record Operation<T>(T type, @Nullable Object parameter) {}

	private final class ProcedureHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				List<Object> parameters = deserialize(context.req());
				Object parameter = parameters.size() > 1 ? parameters.get(1) : null;
				connection.execute((ProcedureType<EntityConnection, @Nullable Object>) parameters.get(0), parameter);
				context.status(HttpStatus.OK_200);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				EntityObjectMapper objectMapper = objectMapper(connection.entities());
				Operation<ProcedureType<EntityConnection, @Nullable Object>> procedure =
								operation(context, objectMapper, "procedureType", ProcedureType::procedureType, objectMapper::parameter);

				connection.execute(procedure.type(), procedure.parameter());

				context.status(HttpStatus.OK_200);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class FunctionHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				List<Object> parameters = deserialize(context.req());
				FunctionType<EntityConnection, @Nullable Object, @Nullable Object> functionType =
								(FunctionType<EntityConnection, @Nullable Object, @Nullable Object>) parameters.get(0);
				Object parameter = parameters.size() > 1 ? parameters.get(1) : null;
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_OCTET_STREAM);
				writeSerial(context, connection.execute(functionType, parameter));
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				EntityObjectMapper objectMapper = objectMapper(connection.entities());
				Operation<FunctionType<EntityConnection, @Nullable Object, @Nullable Object>> function =
								operation(context, objectMapper, "functionType", FunctionType::functionType, objectMapper::parameter);
				//resolved before the function runs, an unregistered return type must not
				//fail after the fact, the function having already had its effect
				JavaType returnType = objectMapper.returnType(function.type());

				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_JSON);
				writeJson(context, objectMapper.writerFor(returnType), connection.execute(function.type(), function.parameter()));
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class ReportHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				List<Object> parameters = deserialize(context.req());
				ReportType<@Nullable Object, ?> reportType = (ReportType<@Nullable Object, ?>) parameters.get(0);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_OCTET_STREAM);
				writeSerial(context, connection.report(reportType, parameters.get(1)));
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				EntityObjectMapper objectMapper = objectMapper(connection.entities());
				Operation<ReportType<@Nullable Object, Object>> report =
								operation(context, objectMapper, "reportType", ReportType::reportType, objectMapper::parameter);
				//resolved before the report is filled, an unregistered return type must not
				//fail after the fact, the report having already been filled
				JavaType returnType = objectMapper.returnType(report.type());

				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_JSON);
				writeJson(context, objectMapper.writerFor(returnType), connection.report(report.type(), report.parameter()));
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class DependenciesHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_OCTET_STREAM);
				writeSerial(context, connection.dependencies(deserialize(context.req())));
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				List<Entity> entities = objectMapper.readValue(context.req().getInputStream(), ENTITY_LIST_REFERENCE);
				Map<EntityType, Collection<Entity>> dependencies = connection.dependencies(entities);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_JSON);
				writeJson(context, objectMapper.writer(), dependencies);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class CountHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				int rowCount = connection.count((Count) deserialize(context.req()));
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_OCTET_STREAM);
				writeSerial(context, rowCount);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				int rowCount = connection.count(objectMapper.readValue(context.req().getInputStream(), Count.class));
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_JSON);
				writeJson(context, objectMapper.writer(), rowCount);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class ValuesHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				Values<?> values = deserialize(context.req());
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_OCTET_STREAM);
				writeSerial(context, connection.values(values));
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				Values<?> values = objectMapper.readValue(context.req().getInputStream(), Values.class);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_JSON);
				writeJson(context, objectMapper.writer(), connection.values(values));
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class SelectByKeyHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				Collection<Entity.Key> keys = deserialize(context.req());
				Collection<Entity> selected = connection.select(keys);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_OCTET_STREAM);
				writeSerial(context, selected);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				List<Entity.Key> keys = objectMapper.readValue(context.req().getInputStream(), KEY_LIST_REFERENCE);
				Collection<Entity> selected = connection.select(keys);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_JSON);
				writeJson(context, objectMapper.writer(), selected);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class SelectHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				Select select = deserialize(context.req());
				List<Entity> selected = connection.select(select);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_OCTET_STREAM);
				writeSerial(context, selected);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				Select selectJson = objectMapper.readValue(context.req().getInputStream(), Select.class);
				List<Entity> selected = connection.select(selectJson);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_JSON);
				writeJson(context, objectMapper.writer(), selected);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class InsertHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				Collection<Entity.Key> keys = connection.insert((Collection<Entity>) deserialize(context.req()));
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_OCTET_STREAM);
				writeSerial(context, keys);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				Collection<Entity> entities = objectMapper.readValue(context.req().getInputStream(), ENTITY_LIST_REFERENCE);
				Collection<Entity.Key> keys = connection.insert(entities);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_JSON);
				writeJson(context, objectMapper.writer(), keys);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class InsertSelectHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				Collection<Entity> entities = connection.insertSelect((Collection<Entity>) deserialize(context.req()));
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_OCTET_STREAM);
				writeSerial(context, entities);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				Collection<Entity> entities = objectMapper.readValue(context.req().getInputStream(), ENTITY_LIST_REFERENCE);
				Collection<Entity> inserted = connection.insertSelect(entities);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_JSON);
				writeJson(context, objectMapper.writer(), inserted);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class UpdateHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				connection.update((List<Entity>) deserialize(context.req()));
				context.status(HttpStatus.OK_200);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				List<Entity> entities = objectMapper.readValue(context.req().getInputStream(), ENTITY_LIST_REFERENCE);
				connection.update(entities);
				context.status(HttpStatus.OK_200);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class UpdateSelectHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				Collection<Entity> updated = connection.updateSelect((Collection<Entity>) deserialize(context.req()));
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_OCTET_STREAM);
				writeSerial(context, updated);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				List<Entity> entities = objectMapper.readValue(context.req().getInputStream(), ENTITY_LIST_REFERENCE);
				Collection<Entity> updated = connection.updateSelect(entities);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_JSON);
				writeJson(context, objectMapper.writer(), updated);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class UpdateByConditionHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				int updateCount = connection.update((Update) deserialize(context.req()));
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_OCTET_STREAM);
				writeSerial(context, updateCount);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				Update update = objectMapper.readValue(context.req().getInputStream(), Update.class);
				int updateCount = connection.update(update);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_JSON);
				writeJson(context, objectMapper.writer(), updateCount);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class DeleteHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				Condition condition = deserialize(context.req());
				int deleteCount = connection.delete(condition);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_OCTET_STREAM);
				writeSerial(context, deleteCount);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				Condition deleteCondition = objectMapper.readValue(context.req().getInputStream(), Condition.class);
				int deleteCount = connection.delete(deleteCondition);
				context.status(HttpStatus.OK_200)
								.contentType(ContentType.APPLICATION_JSON);
				writeJson(context, objectMapper.writer(), deleteCount);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	private final class DeleteByKeyHandler {

		private void serial(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				Collection<Entity.Key> keys = deserialize(context.req());
				connection.delete(keys);
				context.status(HttpStatus.OK_200);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}

		private void json(Context context) {
			try {
				ServerEntityConnection connection = authenticate(context);
				ObjectMapper objectMapper = objectMapper(connection.entities());
				List<Entity.Key> keys = objectMapper.readValue(context.req().getInputStream(), KEY_LIST_REFERENCE);
				connection.delete(keys);
				context.status(HttpStatus.OK_200);
			}
			catch (Exception e) {
				handleException(context, e);
			}
		}
	}

	/**
	 * Returns the connection of the client making the request, see {@link #connect(Context)}, its transaction state
	 * the one the client states, in the {@value #TRANSACTION_OPEN} header, should it state one.
	 * <p>The server creates the session a request does not find, and a session outlives a request it failed to answer,
	 * so the two may disagree:
	 * <ul>
	 * <li>A client in a transaction the connection does not have open has lost its session, to the idle timeout
	 * or a restarted server, and the transaction with it. The request is refused, since it would otherwise run outside
	 * a transaction and be committed, what came before it having been rolled back.
	 * <li>A connection with a transaction open the client knows nothing of, the response to its start or the request
	 * ending it lost, has the transaction rolled back, since the client's operations would otherwise go uncommitted.
	 * </ul>
	 * @param context the request context
	 * @return the connection
	 * @throws DatabaseException in case the client is in a transaction which the connection does not have open
	 */
	private ServerEntityConnection authenticate(Context context) throws RemoteException, ServerException {
		ServerEntityConnection connection = connect(context);
		String transactionOpen = context.header(TRANSACTION_OPEN);
		if (!nullOrEmpty(transactionOpen)) {
			boolean open = connection.transactionOpen();
			if (parseBoolean(transactionOpen) && !open) {
				throw new DatabaseException(TRANSACTION_LOST);
			}
			if (!parseBoolean(transactionOpen) && open) {
				LOG.warn("Rolling back a transaction unknown to the client: {}", connection.id());
				connection.rollbackTransaction();
			}
		}

		return connection;
	}

	private ServerEntityConnection connect(Context context) throws RemoteException, ServerException {
		if (server == null) {
			throw new IllegalStateException("EntityServer has not been set for EntityService");
		}

		String domainTypeName = domainTypeName(context);
		String clientType = clientType(context);
		UUID connectionId = connectionId(context);
		User user = user(context);
		Version version = clientVersion(context);

		ConnectionRequest.Builder request = ConnectionRequest.builder()
						.user(user)
						.clientType(clientType)
						.connectionId(connectionId)
						.version(version)
						.parameter(ServerEntityConnection.REMOTE_CLIENT_DOMAIN_TYPE, domainTypeName)
						.parameter(Server.CLIENT_HOST, remoteHost(context.req()));
		// the request is built here, on the server, the locale and time zone otherwise being the server's
		clientLocale(context).ifPresent(request::locale);
		clientTimeZone(context).ifPresent(request::timeZone);

		ServerEntityConnection connection = server.connect(request.build());
		context.attribute(AUTHENTICATED, true);

		return connection;
	}

	private final class JavalinConfigurer implements Consumer<JavalinConfig> {

		@Override
		public void accept(JavalinConfig config) {
			config.concurrency.useVirtualThreads = virtualThreads;
			// Jetty caches the standard request headers it has parsed, for each connection while it stays open, in a table of
			// 96 KB, which only spares parsing a few headers a request
			config.jetty.modifyHttpConfiguration(httpConfiguration -> httpConfiguration.setHeaderCacheSize(0));
			if (sslEnabled) {
				config.registerPlugin(new SslPlugin(new SslPLuginConfigurer()));
			}
			if (serialization) {
				addSerializationHandlers(config);
			}
			if (json) {
				addJsonHandlers(config);
			}
		}

		private void addSerializationHandlers(JavalinConfig config) {
			config.routes.post(URL_SERIAL + "entities", entitiesHandler::serial);
			config.routes.post(URL_SERIAL + "close", closeHandler::handle);
			config.routes.post(URL_SERIAL + "isTransactionOpen", isTransactionOpenHandler::serial);
			config.routes.post(URL_SERIAL + "startTransaction", startTransactionHandler::handle);
			config.routes.post(URL_SERIAL + "rollbackTransaction", rollbackTransactionHandler::handle);
			config.routes.post(URL_SERIAL + "commitTransaction", commitTransactionHandler::handle);
			config.routes.post(URL_SERIAL + "savepoint", savepointHandler::serial);
			config.routes.post(URL_SERIAL + "rollbackSavepoint", rollbackSavepointHandler::serial);
			config.routes.post(URL_SERIAL + "releaseSavepoint", releaseSavepointHandler::serial);
			config.routes.post(URL_SERIAL + "procedure", procedureHandler::serial);
			config.routes.post(URL_SERIAL + "function", functionHandler::serial);
			config.routes.post(URL_SERIAL + "report", reportHandler::serial);
			config.routes.post(URL_SERIAL + "dependencies", dependenciesHandler::serial);
			config.routes.post(URL_SERIAL + "count", countHandler::serial);
			config.routes.post(URL_SERIAL + "values", valuesHandler::serial);
			config.routes.post(URL_SERIAL + "selectByKey", selectByKeyHandler::serial);
			config.routes.post(URL_SERIAL + "select", selectHandler::serial);
			config.routes.post(URL_SERIAL + "insert", insertHandler::serial);
			config.routes.post(URL_SERIAL + "insertSelect", insertSelectHandler::serial);
			config.routes.post(URL_SERIAL + "update", updateHandler::serial);
			config.routes.post(URL_SERIAL + "updateSelect", updateSelectHandler::serial);
			config.routes.post(URL_SERIAL + "updateByCondition", updateByConditionHandler::serial);
			config.routes.post(URL_SERIAL + "delete", deleteHandler::serial);
			config.routes.post(URL_SERIAL + "deleteByKey", deleteByKeyHandler::serial);
		}

		private void addJsonHandlers(JavalinConfig config) {
			// Note: the entities route replies with a serialized Entities instance in both modes; a json client
			// avoids the round trip altogether by injecting its domain, see HttpEntityConnection.Builder.domain().
			// The close and transaction routes carry no payload in either direction, hence the single handler.
			config.routes.post(URL_JSON + "entities", entitiesHandler::serial);
			config.routes.post(URL_JSON + "close", closeHandler::handle);
			config.routes.post(URL_JSON + "isTransactionOpen", isTransactionOpenHandler::json);
			config.routes.post(URL_JSON + "startTransaction", startTransactionHandler::handle);
			config.routes.post(URL_JSON + "rollbackTransaction", rollbackTransactionHandler::handle);
			config.routes.post(URL_JSON + "commitTransaction", commitTransactionHandler::handle);
			config.routes.post(URL_JSON + "savepoint", savepointHandler::json);
			config.routes.post(URL_JSON + "rollbackSavepoint", rollbackSavepointHandler::json);
			config.routes.post(URL_JSON + "releaseSavepoint", releaseSavepointHandler::json);
			config.routes.post(URL_JSON + "procedure", procedureHandler::json);
			config.routes.post(URL_JSON + "function", functionHandler::json);
			config.routes.post(URL_JSON + "report", reportHandler::json);
			config.routes.post(URL_JSON + "dependencies", dependenciesHandler::json);
			config.routes.post(URL_JSON + "count", countHandler::json);
			config.routes.post(URL_JSON + "values", valuesHandler::json);
			config.routes.post(URL_JSON + "selectByKey", selectByKeyHandler::json);
			config.routes.post(URL_JSON + "select", selectHandler::json);
			config.routes.post(URL_JSON + "insert", insertHandler::json);
			config.routes.post(URL_JSON + "insertSelect", insertSelectHandler::json);
			config.routes.post(URL_JSON + "update", updateHandler::json);
			config.routes.post(URL_JSON + "updateSelect", updateSelectHandler::json);
			config.routes.post(URL_JSON + "updateByCondition", updateByConditionHandler::json);
			config.routes.post(URL_JSON + "delete", deleteHandler::json);
			config.routes.post(URL_JSON + "deleteByKey", deleteByKeyHandler::json);
		}
	}

	private final class SslPLuginConfigurer implements Consumer<SslConfig> {

		@Override
		public void accept(SslConfig ssl) {
			String classpathKeyStore = CLASSPATH_KEYSTORE.get();
			if (nullOrEmpty(classpathKeyStore)) {
				ssl.keystoreFromPath(KEYSTORE_PATH.getOrThrow(), KEYSTORE_PASSWORD.getOrThrow());
			}
			else {
				keystoreFromClasspath(ssl, classpathKeyStore);
			}
			ssl.securePort = securePort;
			//the plugin adds an insecure connector alongside the secure one by default, which served
			//the whole api, basic authentication credentials included, in cleartext on PORT
			ssl.insecure = false;
		}

		private void keystoreFromClasspath(SslConfig ssl, String keyStore) {
			if (!KEYSTORE_PATH.isNull()) {
				throw new IllegalStateException("Classpath keystore (" + keyStore + ") can not be specified when "
								+ KEYSTORE_PATH.name() + " is already set to " + KEYSTORE_PATH.get());
			}
			try (InputStream inputStream = EntityService.class.getClassLoader().getResourceAsStream(keyStore)) {
				if (inputStream == null) {
					throw new IllegalStateException("The keystore " + keyStore + ", specified by "
									+ CLASSPATH_KEYSTORE.name() + ", is not found on the classpath");
				}
				ssl.keystoreFromInputStream(inputStream, KEYSTORE_PASSWORD.getOrThrow());
			}
			catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
	}

	private EntityObjectMapper objectMapper(Entities entities) {
		return domainObjectMappers.computeIfAbsent(entities.domainType().name(), domainName ->
						EntityObjectMapper.builder()
										.entities(entities)
										.configure(EntityConnectionSerializers::configure)
										.build());
	}

	/**
	 * Returns the remote host, the first value of the X-Forwarded-For header if present, the remote address otherwise.
	 * <p>Note that X-Forwarded-For is a client controlled header, a client with no reverse proxy in front of it, or
	 * one appending to the header rather than overwriting it, can report whichever host it likes. The remote host is
	 * used for display and logging only, never for authorization.
	 * @param request the request
	 * @return the remote host
	 */
	private static String remoteHost(HttpServletRequest request) {
		String forwardHeader = request.getHeader(X_FORWARDED_FOR);
		if (forwardHeader == null) {
			return request.getRemoteAddr();
		}

		return forwardHeader.split(",")[0];
	}

	private static String domainTypeName(Context context) throws ServerAuthenticationException {
		return checkHeaderParameter(context.header(DOMAIN_TYPE), DOMAIN_TYPE);
	}

	private static String clientType(Context context) throws ServerAuthenticationException {
		return checkHeaderParameter(context.header(CLIENT_TYPE), CLIENT_TYPE);
	}

	private static UUID connectionId(Context context) throws ServerAuthenticationException {
		UUID headerConnectionId = connectionId(checkHeaderParameter(context.header(CONNECTION_ID), CONNECTION_ID));
		HttpSession session = context.req().getSession();
		if (session.isNew()) {
			session.setAttribute(CONNECTION_ID, headerConnectionId);
		}
		else {
			UUID sessionConnectionId = (UUID) session.getAttribute(CONNECTION_ID);
			if (sessionConnectionId == null || !sessionConnectionId.equals(headerConnectionId)) {
				session.invalidate();

				throw new ServerAuthenticationException("Invalid connection id");
			}
		}

		return headerConnectionId;
	}

	/**
	 * A malformed connection id is an authentication failure, not a server fault, as is a missing one.
	 */
	private static UUID connectionId(String connectionId) throws ServerAuthenticationException {
		try {
			return UUID.fromString(connectionId);
		}
		catch (IllegalArgumentException e) {
			throw new ServerAuthenticationException("Invalid " + CONNECTION_ID + " header parameter");
		}
	}

	private static Optional<Locale> clientLocale(Context context) {
		String clientLocale = context.header(CLIENT_LOCALE);

		return nullOrEmpty(clientLocale) ? Optional.empty() : Optional.of(Locale.forLanguageTag(clientLocale));
	}

	/**
	 * Informational only, an unknown time zone, from a client with different time zone data for example, is ignored
	 */
	private static Optional<ZoneId> clientTimeZone(Context context) {
		String clientTimeZone = context.header(CLIENT_TIME_ZONE);
		if (nullOrEmpty(clientTimeZone)) {
			return Optional.empty();
		}
		try {
			return Optional.of(ZoneId.of(clientTimeZone));
		}
		catch (DateTimeException e) {
			LOG.debug("Unknown client time zone: {}", clientTimeZone);
			return Optional.empty();
		}
	}

	private static Version clientVersion(Context context) {
		String clientVersion = context.header(CLIENT_VERSION);

		return clientVersion == null ? null : Version.parse(clientVersion);
	}

	private static User user(Context context) throws ServerAuthenticationException {
		String basicAuth = context.header(AUTHORIZATION);
		if (nullOrEmpty(basicAuth)) {
			throw new ServerAuthenticationException("Authorization information missing");
		}

		if (basicAuth.length() > BASIC_PREFIX_LENGTH && BASIC_PREFIX.equalsIgnoreCase(basicAuth.substring(0, BASIC_PREFIX_LENGTH))) {
			return user(basicAuth.substring(BASIC_PREFIX_LENGTH));
		}

		throw new ServerAuthenticationException("Invalid authorization format");
	}

	/**
	 * Malformed credentials are an authentication failure, not a server fault, as are missing ones.
	 * <p>Note that the exception message must not echo the credentials back.
	 */
	private static User user(String credentials) throws ServerAuthenticationException {
		try {
			return User.parse(new String(Base64.getDecoder().decode(credentials)));
		}
		catch (IllegalArgumentException e) {
			throw new ServerAuthenticationException("Invalid authorization format");
		}
	}

	private static String checkHeaderParameter(String header, String headerParameter)
					throws ServerAuthenticationException {
		if (nullOrEmpty(header)) {
			throw new ServerAuthenticationException(headerParameter + " header parameter is missing");
		}

		return header;
	}

	/**
	 * <p>Responds with the given exception, as an {@link ErrorEnvelope} on the json routes and as a serialized
	 * exception on the serial ones, a refused connection as the exception a json client reconstructs. The
	 * {@link ErrorKind} decides the status, the log severity and, on the json routes, the envelope the client
	 * reconstructs the exception from.
	 * <p>Note that the mode is a property of the route, not of the handler; a few handlers serve both, the json
	 * routes for the operations which carry no payload being wired to the serial handler.
	 */
	private void handleException(Context context, Exception exception) {
		if (exception instanceof ResponseFailed) {
			responseFailed(context, (ResponseFailed) exception);
		}
		else if (requestBrokenOff(exception)) {
			// the client gone while sending the request, broken off or cancelled, nobody to answer
			LOG.debug("Request not received in full, the client gone", exception);
			context.status(HttpStatus.BAD_REQUEST_400);
		}
		else {
			respond(context, errorKind(exception), exception);
		}
	}

	// A request the client stopped sending fails to be read with Jetty's EofException, which a parser may wrap
	private static boolean requestBrokenOff(Throwable exception) {
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			if (cause instanceof EofException) {
				return true;
			}
		}

		return false;
	}

	// A response failing to be written is the server's fault whatever the exception, a value json has no serializer for
	// say, which errorKind() would take for the client's bad request. Answered with it where nothing has been sent;
	// otherwise, the status sent, which it can not replace, left broken off, which the client fails to read, a write
	// failing once part of it has gone being the client gone, as Javalin logs it
	private void responseFailed(Context context, ResponseFailed failed) {
		if (!failed.sent) {
			respond(context, ErrorKind.INTERNAL, failed.failure);
		}
		else if (failed.writeFailed) {
			LOG.debug("Response not sent in full, the client gone", failed.failure);
		}
		else {
			log(ErrorKind.INTERNAL, failed.failure, UUID.randomUUID().toString());
		}
	}

	private void respond(Context context, ErrorKind kind, Exception exception) {
		if (Boolean.TRUE.equals(context.attribute(AUTHENTICATED))) {
			discardRequestBody(context);
		}
		String correlationId = UUID.randomUUID().toString();
		log(kind, exception, correlationId);
		context.status(kind.status());
		if (json(context)) {
			context.contentType(ContentType.APPLICATION_JSON)
							.result(envelope(kind, exception, correlationId, context.header(DOMAIN_TYPE)));
		}
		else {
			context.result(exceptionResult(serial(exception)));
		}
	}

	/**
	 * Reads and discards what remains of the request body, a request refused before its body was read, its session
	 * lost for example, otherwise having its stream reset, which a client still sending the body reports as an
	 * IOException, the response refusing it discarded.
	 * <p>Only for an authenticated client, one refused before authenticating keeping the reset, so the server never
	 * waits on the body of a client it has not authenticated, one sending it slowly holding a request thread.
	 */
	private static void discardRequestBody(Context context) {
		try {
			InputStream input = context.req().getInputStream();
			byte[] buffer = new byte[DISCARD_BUFFER_SIZE];
			while (input.read(buffer) != -1) {
				//discarded
			}
		}
		catch (IOException | RuntimeException e) {
			LOG.debug("Exception while discarding the request body", e);
		}
	}

	/**
	 * A refused connection travels as the exception a json client reconstructs, rather than as one of the server's
	 * checked {@link ServerException}s, which a client would need the RMI module to read: a refused login as the
	 * {@link AuthenticationException} the database refused it with, or one with the message of an authenticator's
	 * refusal, and any other refusal, a server not accepting more connections or shutting down, as a
	 * {@link DatabaseException} with its message.
	 */
	private static Exception serial(Exception exception) {
		if (exception instanceof ServerAuthenticationException) {
			return exception.getCause() instanceof AuthenticationException ?
							(AuthenticationException) exception.getCause() :
							new AuthenticationException(exception.getMessage());
		}
		if (exception instanceof ServerException) {
			return new DatabaseException(exception.getMessage());
		}

		return exception;
	}

	/**
	 * The status categorizes by whose fault the request was, 4xx the client's, 5xx ours,
	 * and the severity by whether it is a fault at all.
	 */
	private static ErrorKind errorKind(Exception exception) {
		if (exception instanceof ServerAuthenticationException) {
			return ErrorKind.AUTHENTICATION;
		}
		if (exception instanceof ConnectionNotAvailableException) {
			return ErrorKind.CONNECTION_UNAVAILABLE;
		}
		if (exception instanceof IllegalArgumentException || exception instanceof JsonProcessingException) {
			return ErrorKind.BAD_REQUEST;
		}
		if (exception instanceof IllegalStateException) {
			return ErrorKind.ILLEGAL_STATE;
		}
		if (exception instanceof EntityModifiedException) {
			return ErrorKind.CONFLICT_MODIFIED;//before UpdateEntityException, its supertype
		}
		if (exception instanceof ReferentialIntegrityException) {
			return ErrorKind.CONFLICT_REFERENTIAL;
		}
		if (exception instanceof UniqueConstraintException) {
			return ErrorKind.CONFLICT_UNIQUE;
		}
		if (exception instanceof EntityNotFoundException) {
			return ErrorKind.NOT_FOUND;
		}
		if (exception instanceof MultipleEntitiesFoundException) {
			return ErrorKind.MULTIPLE_FOUND;
		}
		if (exception instanceof InsertEntityException) {
			return ErrorKind.INSERT;
		}
		if (exception instanceof UpdateEntityException) {
			return ErrorKind.UPDATE;
		}
		if (exception instanceof DeleteEntityException) {
			return ErrorKind.DELETE;
		}
		if (exception instanceof QueryTimeoutException) {
			return ErrorKind.QUERY_TIMEOUT;
		}
		if (exception instanceof ReportException) {
			return ErrorKind.REPORT;
		}
		if (exception instanceof DatabaseException) {
			return ErrorKind.DATABASE;
		}

		return ErrorKind.INTERNAL;
	}

	private static void log(ErrorKind kind, Exception exception, String correlationId) {
		switch (kind.severity()) {
			case DEBUG:
				LOG.debug("{} {}", correlationId, exception.getMessage(), exception);
				break;
			case WARN:
				LOG.warn("{} {}", correlationId, exception.getMessage(), exception);
				break;
			default:
				//the only trace of an INTERNAL error, whose message the client never receives
				LOG.error("{} {}", correlationId, exception.getMessage(), exception);
				break;
		}
	}

	private String envelope(ErrorKind kind, Exception exception, String correlationId, @Nullable String domainName) {
		try {
			return new ErrorEnvelope(kind.name(), message(kind, exception), correlationId, detail(kind, exception, domainName),
							errorType(exception), errorDetail(exception)).toJson();
		}
		catch (JsonProcessingException e) {
			LOG.error(e.getMessage(), e);

			return "{\"kind\":\"INTERNAL\",\"message\":\"" + INTERNAL_ERROR
							+ "\",\"correlationId\":\"" + correlationId + "\"}";
		}
	}

	/**
	 * The message of a known framework exception is already a user facing string and passes through verbatim.
	 * An unmatched exception's message is replaced, it names server internals; only the correlation id crosses.
	 */
	private static String message(ErrorKind kind, Exception exception) {
		if (kind == ErrorKind.INTERNAL) {
			return INTERNAL_ERROR;
		}
		String message = exception.getMessage();

		return message == null ? kind.name() : message;
	}

	/**
	 * With the error type the client puts the message together in its own language, the message being in ours.
	 */
	private static @Nullable String errorType(Exception exception) {
		return databaseException(exception)
						.flatMap(DatabaseException::errorType)
						.map(Enum::name)
						.orElse(null);
	}

	private static @Nullable String errorDetail(Exception exception) {
		return databaseException(exception)
						.filter(databaseException -> databaseException.errorType().isPresent())
						.flatMap(DatabaseException::detail)
						.orElse(null);
	}

	/**
	 * A login failure carries the database authentication error as its cause.
	 */
	private static Optional<DatabaseException> databaseException(Exception exception) {
		if (exception instanceof DatabaseException) {
			return Optional.of((DatabaseException) exception);
		}
		if (exception instanceof ServerAuthenticationException && exception.getCause() instanceof DatabaseException) {
			return Optional.of((DatabaseException) exception.getCause());
		}

		return Optional.empty();
	}

	private @Nullable JsonNode detail(ErrorKind kind, Exception exception, @Nullable String domainName) {
		if (kind == ErrorKind.CONFLICT_REFERENTIAL) {
			return referentialDetail((ReferentialIntegrityException) exception);
		}
		if (kind == ErrorKind.CONFLICT_MODIFIED) {
			return modifiedDetail((EntityModifiedException) exception, domainName);
		}

		return null;
	}

	private static JsonNode referentialDetail(ReferentialIntegrityException exception) {
		//EntityEditPanel.onReferentialIntegrityException branches on the operation
		return JsonNodeFactory.instance.objectNode()
						.put(OPERATION, exception.operation().name());
	}

	/**
	 * Returns the entity being updated, its current state and the modified columns, without which
	 * the client cannot reconstruct an {@link EntityModifiedException}, its entity being mandatory.
	 */
	private @Nullable JsonNode modifiedDetail(EntityModifiedException exception, @Nullable String domainName) {
		//the mapper of the domain the client connected with, the entity's type being of another domain when composed
		ObjectMapper objectMapper = domainName == null ? null : domainObjectMappers.get(domainName);
		if (objectMapper == null) {
			//every json handler resolves the mapper before performing the operation, so this cannot happen,
			//and the client falls back to an UpdateEntityException rather than failing, should it ever
			return null;
		}
		ObjectNode detail = JsonNodeFactory.instance.objectNode();
		detail.set(ENTITY, objectMapper.valueToTree(exception.entity()));
		detail.set(MODIFIED, exception.modified()
						.map(modified -> (JsonNode) objectMapper.valueToTree(modified))
						.orElse(NullNode.getInstance()));
		ArrayNode columns = detail.putArray(COLUMNS);
		exception.columns().forEach(column -> columns.add(column.entityType().name() + "." + column.name()));

		return detail;
	}

	/**
	 * The error format is a property of the route, not of the handler; the close and transaction
	 * routes are served by the same handler in both modes, carrying no payload either way.
	 */
	private static boolean json(Context context) {
		return context.path().contains(URL_JSON);
	}

	private static byte[] exceptionResult(Exception exception) {
		try {
			return serialize(exception);
		}
		catch (IOException e) {
			LOG.error(e.getMessage(), e);
			try {
				return serialize(e);
			}
			catch (IOException io) {
				LOG.error(e.getMessage(), io);
				return new byte[0];
			}
		}
	}

	private static <T> T deserialize(HttpServletRequest request) throws IOException, ClassNotFoundException {
		/*
		 * SECURITY NOTE (CodeQL warning about deserialization of user-controlled data):
		 *
		 * This deserialization is protected by JVM-wide ObjectInputFilter configuration.
		 * EntityService is an AuxiliaryServer that runs exclusively alongside EntityServer
		 * in the same JVM process, and cannot be deployed independently.
		 *
		 * EntityServer enforces deserialization filter configuration through the following mechanism:
		 *
		 * 1. By default, EntityServer REQUIRES an ObjectInputFilterFactory to be configured via:
		 *    codion.server.objectInputFilterFactory=my.filter.MyObjectInputFilterFactory
		 *
		 * 2. If no filter factory is configured, the server throws an exception on startup and
		 *    refuses to start. This prevents accidental deployment without deserialization filtering.
		 *
		 * 3. The requirement can only be explicitly disabled via system property:
		 *    codion.server.objectInputFilterFactoryRequired=false
		 *    (not recommended for production)
		 *
		 * 4. The configured ObjectInputFilter applies globally to ALL ObjectInputStream instances
		 *    in the JVM, including this deserialization call, providing defense against
		 *    deserialization attacks.
		 *
		 * See: documentation/src/docs/asciidoc/technical/server.adoc for complete details on
		 * serialization filtering configuration, including pattern-based filtering, resource
		 * exhaustion limits (maxbytes, maxdepth, maxarray, maxrefs), and whitelist management.
		 *
		 * This architecture ensures that EntityService inherits the same deserialization
		 * protections as the EntityServer RMI interface, making deployment without proper
		 * filtering configuration impossible (by default).
		 */
		return (T) new ObjectInputStream(request.getInputStream()).readObject();
	}

	// The value, Java serialized, null as an empty response, see Serializer.serialize(), written as it is serialized
	private static void writeSerial(Context context, @Nullable Object value) throws Exception {
		Answer answer = new Answer(context);
		try {
			if (value != null) {
				ObjectOutputStream output = new ObjectOutputStream(answer);
				output.writeObject(value);
				output.flush();
			}
			answer.close();
		}
		catch (IOException | RuntimeException e) {
			throw answer.failed(e);
		}
	}

	// The value as json, written as it is serialized. Jackson not closing the stream, which it does on failing as well,
	// passing on what is held, an early failure then answered as one sent in part
	private static void writeJson(Context context, ObjectWriter writer, @Nullable Object value) throws Exception {
		Answer answer = new Answer(context);
		try {
			writer.without(JsonGenerator.Feature.AUTO_CLOSE_TARGET).writeValue(answer, value);
			answer.close();
		}
		catch (IOException | RuntimeException e) {
			throw answer.failed(e);
		}
	}

	/**
	 * The response's stream, as it is serialized, Javalin compressing it as asked, so that a response is never held whole,
	 * a large one, a select or a sync carrying images, costing several times its size otherwise.
	 * <p>The first {@value #HELD} bytes are held back, so a response failing within them, or smaller, has sent nothing, and
	 * is answered with the exception instead. Once they have gone, the status with them, a failure leaves the response
	 * broken off, which the client fails to read, json or serialized, see {@link ResponseFailed}.
	 */
	private static final class Answer extends OutputStream {

		private static final int HELD = 32_768;

		private final Context context;

		// grown as it fills, most responses being far smaller than what may be held
		private byte[] held = new byte[0];

		private int count;
		private @Nullable OutputStream response;
		private boolean writeFailed;

		private Answer(Context context) {
			this.context = context;
		}

		@Override
		public void write(int b) throws IOException {
			write(new byte[] {(byte) b}, 0, 1);
		}

		@Override
		public void write(byte[] bytes, int offset, int length) throws IOException {
			if (response == null) {
				if (count + length <= HELD) {
					if (count + length > held.length) {
						held = Arrays.copyOf(held, min(HELD, max(held.length * 2, count + length)));
					}
					System.arraycopy(bytes, offset, held, count, length);
					count += length;

					return;
				}
				pass();
			}
			send(bytes, offset, length);
		}

		// nothing flushed before the response is complete, see close()
		@Override
		public void flush() {}

		// the response complete, what is held sent, the compression finished
		@Override
		public void close() throws IOException {
			if (response == null) {
				pass();
			}
			try {
				requireNonNull(response).close();
			}
			catch (IOException e) {
				writeFailed = true;
				throw e;
			}
		}

		private ResponseFailed failed(Exception exception) {
			return new ResponseFailed(exception, response != null, writeFailed);
		}

		private void pass() throws IOException {
			response = context.outputStream();
			send(held, 0, count);
		}

		private void send(byte[] bytes, int offset, int length) throws IOException {
			try {
				requireNonNull(response).write(bytes, offset, length);
			}
			catch (IOException e) {
				//the client gone, most likely
				writeFailed = true;
				throw e;
			}
		}
	}

	/**
	 * A response failing to be written, the server's fault, see {@link #responseFailed(Context, ResponseFailed)}.
	 */
	private static final class ResponseFailed extends RuntimeException {

		@Serial
		private static final long serialVersionUID = 1;

		private final Exception failure;
		//part of it sent, the status with it, so it can not be answered with the failure
		private final boolean sent;
		//writing to the response failing, the client gone most likely
		private final boolean writeFailed;

		private ResponseFailed(Exception failure, boolean sent, boolean writeFailed) {
			super(failure.getMessage(), failure, false, false);
			this.failure = failure;
			this.sent = sent;
			this.writeFailed = writeFailed;
		}
	}
}
