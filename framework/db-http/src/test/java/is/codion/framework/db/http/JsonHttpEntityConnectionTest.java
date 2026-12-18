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
import is.codion.common.db.exception.ReferentialIntegrityException;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.exception.UpdateEntityException;
import is.codion.framework.db.http.TestDomain.Department;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.report.ReportException;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.SocketTimeoutException;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

import static is.codion.framework.domain.entity.condition.Condition.key;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Arrays.stream;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

public final class JsonHttpEntityConnectionTest extends AbstractHttpEntityConnectionTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	public JsonHttpEntityConnectionTest() {
		super(builder());
	}

	@Test
	void serializationFailsEarly() {
		//within the part of the response held back, nothing sent, answered with the server's internal error, the response
		//failing to be written being its fault, a value json has no serializer for, rather than the client's bad request
		try (EntityConnection connection = createConnection()) {
			assertThrowsExactly(DatabaseException.class, () -> connection.execute(TestDomain.UNSERIALIZABLE_FUNCTION, 0));
		}
	}

	@Test
	void serverStackFramesDoNotCrossTheWire() {
		EntityConnection connection = createConnection();
		Entity department = connection.selectSingle(Department.NAME.equalTo("SALES"));
		ReferentialIntegrityException exception = assertThrows(ReferentialIntegrityException.class,
						() -> connection.delete(key(department.primaryKey())));
		//the exception is constructed client side from the envelope, the server's frames stay on the server
		assertTrue(stream(exception.getStackTrace())
						.map(StackTraceElement::getClassName)
						.noneMatch(className -> className.startsWith("is.codion.framework.db.local")
										|| className.startsWith("is.codion.framework.servlet")
										|| className.startsWith("org.eclipse.jetty")
										|| className.startsWith("org.h2")));
		assertNull(exception.getCause());
	}

	@Test
	void unregisteredReturnType() {
		//the client resolves the return type before the request, so the function never runs
		IllegalStateException exception = assertThrows(IllegalStateException.class,
						() -> createConnection().execute(TestDomain.UNREGISTERED_RETURN_FUNCTION, null));
		assertEquals("No json return type for function: unregisteredReturnFunction registered, "
						+ "register one via EntityObjectMapper.Builder.returnType(functionType, type)", exception.getMessage());
	}

	@Test
	void unregisteredParameterType() {
		//the server resolves the parameter type, so this message crosses the wire in an error envelope
		IllegalStateException exception = assertThrows(IllegalStateException.class,
						() -> createConnection().execute(TestDomain.UNREGISTERED_PARAMETER_FUNCTION, "a parameter"));
		assertEquals("No json parameter type for function: unregisteredParameterFunction registered, "
						+ "register one via EntityObjectMapper.Builder.parameter(functionType, type)", exception.getMessage());
	}

	@Test
	void unregisteredReportReturnType() {
		//the client resolves the return type before the request, so the report never runs
		IllegalStateException exception = assertThrows(IllegalStateException.class,
						() -> createConnection().report(TestDomain.UNREGISTERED_RETURN_REPORT, "a parameter"));
		assertEquals("No json return type for report: unregisteredReturnReport registered, "
						+ "register one via EntityObjectMapper.Builder.returnType(reportType, type)", exception.getMessage());
	}

	@Test
	void unknownErrorKind() {
		//a client older than the server, an unknown kind must be inert rather than resolved by name
		String envelope = "{\"kind\":\"KIND_FROM_THE_FUTURE\",\"message\":\"something happened\","
						+ "\"correlationId\":\"abc\",\"fieldFromTheFuture\":42}";
		Exception exception = decodeError(500, envelope);
		assertEquals(DatabaseException.class, exception.getClass());
		assertEquals("something happened", exception.getMessage());
	}

	@Test
	void unknownReferentialOperation() {
		//an Operation named by a newer server; decoding must return an exception, not throw one
		String envelope = "{\"kind\":\"CONFLICT_REFERENTIAL\",\"message\":\"blocked\",\"correlationId\":\"abc\","
						+ "\"detail\":{\"operation\":\"MERGE\"}}";
		Exception exception = decodeError(409, envelope);
		assertEquals(DatabaseException.class, exception.getClass());
		assertEquals("blocked", exception.getMessage());

		//and a missing operation detail
		exception = decodeError(409, "{\"kind\":\"CONFLICT_REFERENTIAL\",\"message\":\"blocked\",\"correlationId\":\"abc\"}");
		assertEquals(DatabaseException.class, exception.getClass());
	}

	@Test
	void unknownModifiedColumn() {
		//a column named by a newer server's domain, reached through columns(), which the
		//IOException catch did not cover; degrade to the supertype like a missing detail does
		String envelope = "{\"kind\":\"CONFLICT_MODIFIED\",\"message\":\"changed\",\"correlationId\":\"abc\","
						+ "\"detail\":{\"entity\":{\"entityType\":\"employees.department\",\"values\":{\"deptno\":10}},"
						+ "\"modified\":null,\"columns\":[\"employees.department.columnFromTheFuture\"]}}";
		Exception exception = decodeError(409, envelope);
		assertEquals(UpdateEntityException.class, exception.getClass());
		assertEquals("changed", exception.getMessage());
	}

	@Test
	void unknownModifiedColumnEntityType() {
		//an entity type named by a newer server's domain, looked up, not defined in the domain type,
		//where a class defining it, initialized later, would fail, the entity type already defined
		String envelope = "{\"kind\":\"CONFLICT_MODIFIED\",\"message\":\"changed\",\"correlationId\":\"abc\","
						+ "\"detail\":{\"entity\":{\"entityType\":\"employees.department\",\"values\":{\"deptno\":10}},"
						+ "\"modified\":null,\"columns\":[\"employees.typeFromTheFuture.column\"]}}";
		Exception exception = decodeError(409, envelope);
		assertEquals(UpdateEntityException.class, exception.getClass());
		assertFalse(TestDomain.DOMAIN.contains(EntityType.entityType("employees.typeFromTheFuture", TestDomain.DOMAIN)));
	}

	@Test
	void dependencyTypesLookedUp() {
		//the entity types are the connection's own, looked up among its definitions, not via the domain type, which
		//defines the ones not yet defined, a class defining one, initialized later, then failing, already defined
		try (EntityConnection connection = createConnection()) {
			Entity department = connection.selectSingle(Department.NAME.equalTo("SALES"));
			Map<EntityType, Collection<Entity>> dependencies = connection.dependencies(singletonList(department));
			assertFalse(dependencies.isEmpty());
			dependencies.keySet().forEach(entityType ->
							assertSame(connection.entities().definition(entityType).type(), entityType));
		}
	}

	@Test
	void reportError() {
		//a report failure crosses as ErrorKind.REPORT, its message already stripped of engine
		//types by the plugin, and is reconstructed as a ReportException, which lives in common-db
		String envelope = "{\"kind\":\"REPORT\",\"message\":\"PDF exporter extension not found\",\"correlationId\":\"abc\"}";
		Exception exception = decodeError(500, envelope);
		assertEquals(ReportException.class, exception.getClass());
		assertEquals("PDF exporter extension not found", exception.getMessage());
	}

	@Test
	void errorBodyIsNotAnEnvelope() {
		//a proxy error page or an unmatched route
		Exception exception = decodeError(502, "<html>Bad Gateway</html>");
		assertEquals(DatabaseException.class, exception.getClass());
		assertTrue(exception.getMessage().contains("502"), exception.getMessage());
	}

	@Test
	void errorBodyEmpty() {
		//a proxy's answer without a body, failing with the status
		Exception exception = decodeError(502, "");
		assertEquals(DatabaseException.class, exception.getClass());
		assertEquals("HTTP 502", exception.getMessage());
		//the server's 401, an authentication failure, its body dropped by HttpURLConnection, which does so for a request
		//it streams
		exception = decodeError(401, "");
		assertEquals(AuthenticationException.class, exception.getClass());
		assertEquals("HTTP 401", exception.getMessage());
	}

	@Test
	void errorBodyNotRead() {
		//reading the error response failing, a timeout here, is not the server's failure, thrown for the caller to tell
		assertThrows(SocketTimeoutException.class, () -> decodeError(500, new TimingOut()));
	}

	@Test
	void unauthorizedWithABody() throws Exception {
		try (HttpTransport.Response response = AbstractHttpEntityConnectionTest.unauthorizedWithABody("json")) {
			assertEquals(401, response.statusCode());
			assertEquals(AuthenticationException.class, decodeError(response.statusCode(), response.body()).getClass());
		}
	}

	private static Exception decodeError(int status, String body) {
		try {
			return decodeError(status, new ByteArrayInputStream(body.getBytes(UTF_8)));
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static Exception decodeError(int status, InputStream body) throws IOException {
		//a raw connection, HttpEntityConnection.builder() building a self-managing one,
		//which is not a JsonHttpEntityConnection but delegates to one
		return ((JsonHttpEntityConnection) new AbstractHttpEntityConnection.DefaultBuilder()
						.json(true)
						.domain(TestDomain.DOMAIN)
						.user(UNIT_TEST_USER)
						.clientType("JsonHttpEntityConnectionTest")
						.connectionId(UUID.randomUUID())
						.build())
						.decodeError(new HttpTransport.Response(status, body));
	}

	static final class TimingOut extends InputStream {

		@Override
		public int read() throws IOException {
			throw new SocketTimeoutException("timeout");
		}
	}

	private static EntityConnection createConnection() {
		return builder().build();
	}

	private static HttpEntityConnection.Builder builder() {
		return HttpEntityConnection.builder()
						.json(true)
						.domain(TestDomain.DOMAIN)
						.user(UNIT_TEST_USER)
						.clientType("JsonHttpEntityConnectionTest");
	}
}
