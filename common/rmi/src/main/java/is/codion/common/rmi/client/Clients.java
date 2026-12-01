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
 * Copyright (c) 2015 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.rmi.client;

import is.codion.common.utilities.property.PropertyValue;

import nl.altindag.ssl.SSLFactory;
import nl.altindag.ssl.util.KeyStoreUtils;
import org.jspecify.annotations.Nullable;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.io.File;
import java.security.GeneralSecurityException;
import java.util.Optional;

import static is.codion.common.utilities.Configuration.stringValue;

/**
 * Utility methods for remote clients
 */
public final class Clients {

	/**
	 * The rmi ssl truststore to use, in the filesystem or on the classpath, its certificates trusted along with the ones
	 * trusted by default
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: null
	 * </ul>
	 * @see #sslContext()
	 */
	public static final PropertyValue<String> TRUSTSTORE = stringValue("codion.client.trustStore");

	/**
	 * The rmi ssl truststore password to use
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: null, changeit being used
	 * </ul>
	 */
	public static final PropertyValue<String> TRUSTSTORE_PASSWORD = stringValue("codion.client.trustStorePassword");

	/**
	 * The host on which to locate the server
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: localhost
	 * </ul>
	 */
	public static final PropertyValue<String> SERVER_HOSTNAME = stringValue("codion.client.hostname", "localhost");

	private static final String DEFAULT_TRUSTSTORE_PASSWORD = "changeit";

	private static @Nullable TrustStoreContext trustStoreContext;

	private Clients() {}

	/**
	 * Returns the {@link SSLContext} trusting the certificates in the truststore specified by {@link #TRUSTSTORE},
	 * along with the ones trusted by default, which the client socket factory of a server with ssl enabled creates
	 * its sockets with. The context is created once for a truststore and password, the default context
	 * and the {@code javax.net.ssl} system properties left as they are.
	 * @return the ssl context, an empty Optional in case no truststore is specified, the default context then applying
	 * @throws IllegalStateException in case the truststore can not be read, found neither in the filesystem
	 * nor on the classpath, or its password incorrect
	 * @see #TRUSTSTORE
	 * @see #TRUSTSTORE_PASSWORD
	 */
	public static synchronized Optional<SSLContext> sslContext() {
		String trustStore = TRUSTSTORE.get();
		if (trustStore == null || trustStore.isEmpty()) {
			return Optional.empty();
		}
		String password = TRUSTSTORE_PASSWORD.optional().orElse(DEFAULT_TRUSTSTORE_PASSWORD);
		if (trustStoreContext == null || !trustStoreContext.trustStore.equals(trustStore) || !trustStoreContext.password.equals(password)) {
			trustStoreContext = new TrustStoreContext(trustStore, password);
		}

		return Optional.of(trustStoreContext.sslContext);
	}

	private static final class TrustStoreContext {

		private final String trustStore;
		private final String password;
		private final SSLContext sslContext;

		private TrustStoreContext(String trustStore, String password) {
			this.trustStore = trustStore;
			this.password = password;
			this.sslContext = createSSLContext(trustStore, password);
		}

		private static SSLContext createSSLContext(String trustStore, String password) {
			SSLFactory.Builder builder = SSLFactory.builder()
							.withDefaultTrustMaterial();
			try {
				File file = new File(trustStore);
				if (file.exists()) {
					builder.withTrustMaterial(file.toPath(), password.toCharArray());
				}
				else {
					builder.withTrustMaterial(trustStore, password.toCharArray());
				}
				X509TrustManager combined = builder.build()
								.getTrustManager()
								.orElseThrow(() -> new IllegalStateException("No TrustManager available after combining truststores"));
				//combined into a single truststore, trusted by a trust manager of the JDK,
				//whose exceptions state the reason a certificate is not trusted
				TrustManagerFactory trustManagerFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
				trustManagerFactory.init(KeyStoreUtils.createTrustStore(combined));
				SSLContext sslContext = SSLContext.getInstance("TLS");
				sslContext.init(null, trustManagerFactory.getTrustManagers(), null);

				return sslContext;
			}
			catch (RuntimeException | GeneralSecurityException e) {
				throw new IllegalStateException("The truststore " + trustStore + ", specified by " + TRUSTSTORE.name()
								+ ", can not be read: " + e.getMessage(), e);
			}
		}
	}
}
