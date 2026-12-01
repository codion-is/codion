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
package is.codion.framework.servlet;

import is.codion.common.db.database.Database;
import is.codion.common.rmi.client.Clients;
import is.codion.common.rmi.server.ServerConfiguration;
import is.codion.common.utilities.user.User;
import is.codion.framework.server.EntityServer;
import is.codion.framework.server.EntityServerConfiguration;

import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;

import static is.codion.framework.servlet.EntityServiceSecureTest.createHttpClient;
import static is.codion.framework.servlet.EntityServiceSecureTest.createRequest;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Verifies that the keystore securing http connections can be specified on the classpath.
 */
public class EntityServiceClasspathKeyStoreTest {

	private static final int OK = 200;

	@Test
	void classpathKeyStore() throws Exception {
		Clients.SERVER_HOSTNAME.set("localhost");
		EntityService.SERIALIZATION.set(false);
		EntityService.SECURE.set(true);
		EntityService.CLASSPATH_KEYSTORE.set("keystore.jks");
		EntityService.KEYSTORE_PASSWORD.set("crappypass");
		EntityServer server = null;
		try {
			server = EntityServer.startServer(EntityServerConfiguration.builder()
							.database(Database.instance())
							.port(3523)
							.registryPort(3521)
							.adminPort(3523)
							.adminUser(User.parse("scott:tiger"))
							.domainClasses(singletonList(TestDomain.class.getName()))
							.sslEnabled(false)
							.auxiliaryServerFactories(singletonList(EntityServiceFactory.class.getName()))
							.objectInputFilterFactoryRequired(false)
							.build());
			HttpResponse<byte[]> response = createHttpClient()
							.send(createRequest("https://localhost:" + EntityService.SECURE_PORT.get()), BodyHandlers.ofByteArray());
			assertEquals(OK, response.statusCode());
			//read from the classpath, not written to a temporary file and set as the keystore path
			assertNull(EntityService.KEYSTORE_PATH.get());
		}
		finally {
			if (server != null) {
				server.shutdown();
			}
			Clients.SERVER_HOSTNAME.set(null);
			ServerConfiguration.AUXILIARY_SERVER_FACTORIES.set(null);
			EntityService.CLASSPATH_KEYSTORE.set(null);
			EntityService.KEYSTORE_PATH.set(null);
			EntityService.KEYSTORE_PASSWORD.set(null);
		}
	}
}
