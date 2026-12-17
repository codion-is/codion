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

import is.codion.common.db.exception.AuthenticationException;
import is.codion.common.db.exception.DatabaseException;
import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.NotSerializableException;
import java.net.SocketTimeoutException;
import java.util.UUID;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

public final class DefaultHttpEntityConnectionTest extends AbstractHttpEntityConnectionTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	public DefaultHttpEntityConnectionTest() {
		super(HttpEntityConnection.builder()
						.json(false)
						.domain(TestDomain.DOMAIN)
						.user(UNIT_TEST_USER)
						.clientType("DefaultHttpEntityConnectionTest"));
	}

	@Test
	void serializationFailsEarly() {
		//within the part of the response held back, nothing sent, answered with the server's exception
		try (EntityConnection connection = HttpEntityConnection.builder()
						.json(false)
						.domain(TestDomain.DOMAIN)
						.user(UNIT_TEST_USER)
						.clientType("DefaultHttpEntityConnectionTest")
						.build()) {
			RuntimeException exception = assertThrows(RuntimeException.class, () -> connection.execute(TestDomain.UNSERIALIZABLE_FUNCTION, 0));
			assertInstanceOf(NotSerializableException.class, exception.getCause());
		}
	}

	@Test
	void errorBodyNotRead() {
		//reading the error response failing, a timeout here, is not the server's failure, thrown for the caller to tell
		DefaultHttpEntityConnection connection = rawConnection();
		assertThrows(SocketTimeoutException.class, () ->
						connection.decodeError(new HttpTransport.Response(500, new JsonHttpEntityConnectionTest.TimingOut())));
	}

	@Test
	void errorBodyEmpty() throws IOException {
		//a proxy's answer, a 502 say, without a body, failing with the status, as the json mode does
		Exception exception = rawConnection().decodeError(new HttpTransport.Response(502, new ByteArrayInputStream(new byte[0])));
		assertEquals(DatabaseException.class, exception.getClass());
		assertTrue(exception.getMessage().contains("502"), exception.getMessage());
	}

	@Test
	void unauthorizedBodyEmpty() throws IOException {
		//the server's 401, an authentication failure, its body dropped by HttpURLConnection, which does so for a request
		//it streams
		Exception exception = rawConnection().decodeError(new HttpTransport.Response(401, new ByteArrayInputStream(new byte[0])));
		assertEquals(AuthenticationException.class, exception.getClass());
		assertTrue(exception.getMessage().contains("401"), exception.getMessage());
	}

	@Test
	void unauthorizedWithABody() throws Exception {
		try (HttpTransport.Response response = AbstractHttpEntityConnectionTest.unauthorizedWithABody("serial")) {
			assertEquals(401, response.statusCode());
			assertEquals(AuthenticationException.class, rawConnection().decodeError(response).getClass());
		}
	}

	@Test
	void errorBodyIsNotSerialized() throws IOException {
		//a proxy's error page, nginx refusing a request over its client_max_body_size, failing with the status and the
		//page, as the json mode does, rather than deserialized
		String page = "<html>\r\n<head><title>413 Request Entity Too Large</title></head>\r\n<body>\r\n"
						+ "<center><h1>413 Request Entity Too Large</h1></center>\r\n<hr><center>nginx</center>\r\n</body>\r\n</html>\r\n";
		Exception exception = rawConnection().decodeError(new HttpTransport.Response(413, new ByteArrayInputStream(page.getBytes(UTF_8))));
		assertEquals(DatabaseException.class, exception.getClass());
		assertEquals("HTTP 413: " + page, exception.getMessage());
	}

	private static DefaultHttpEntityConnection rawConnection() {
		//a raw connection, HttpEntityConnection.builder() building a self-managing one
		return (DefaultHttpEntityConnection) new AbstractHttpEntityConnection.DefaultBuilder()
						.json(false)
						.domain(TestDomain.DOMAIN)
						.user(UNIT_TEST_USER)
						.clientType("DefaultHttpEntityConnectionTest")
						.connectionId(UUID.randomUUID())
						.build();
	}
}
