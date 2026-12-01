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
package is.codion.common.rmi.server;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.rmi.ssl.SslRMIServerSocketFactory;
import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.rmi.server.RMIServerSocketFactory;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Objects;

import static is.codion.common.rmi.server.ServerConfiguration.*;
import static is.codion.common.utilities.Text.nullOrEmpty;
import static java.util.Objects.requireNonNull;

/**
 * The server socket factory of a server with ssl enabled, serving with the keystore specified by
 * {@link ServerConfiguration#KEYSTORE}, in the filesystem, or {@link ServerConfiguration#CLASSPATH_KEYSTORE},
 * as the configuration is built, read when the first server socket is created, or with the default context
 * in case neither is specified. Otherwise as {@link SslRMIServerSocketFactory}.
 */
final class SslServerSocketFactory implements RMIServerSocketFactory {

	private static final Logger LOG = LoggerFactory.getLogger(SslServerSocketFactory.class);

	private static final String JAVAX_NET_KEYSTORE_TYPE = "javax.net.ssl.keyStoreType";

	private final @Nullable String keyStore;
	private final @Nullable String classpathKeyStore;
	private final @Nullable String password;

	private @Nullable RMIServerSocketFactory socketFactory;

	SslServerSocketFactory() {
		this.keyStore = nullOrEmpty(KEYSTORE.get()) ? null : KEYSTORE.get();
		this.classpathKeyStore = nullOrEmpty(CLASSPATH_KEYSTORE.get()) ? null : CLASSPATH_KEYSTORE.get();
		this.password = KEYSTORE_PASSWORD.get();
		if (keyStore != null && classpathKeyStore != null) {
			throw new IllegalStateException("Classpath keystore (" + classpathKeyStore + ") can not be specified when "
							+ JAVAX_NET_KEYSTORE + " is already set to " + keyStore);
		}
	}

	@Override
	public ServerSocket createServerSocket(int port) throws IOException {
		return socketFactory().createServerSocket(port);
	}

	/**
	 * Equal for the same keystore, RMI then sharing a port between objects exported with equal factories,
	 * a server restarted on a port in the same JVM included, the connections of its clients being reused.
	 */
	@Override
	public boolean equals(@Nullable Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof SslServerSocketFactory)) {
			return false;
		}
		SslServerSocketFactory that = (SslServerSocketFactory) object;

		return Objects.equals(keyStore, that.keyStore)
						&& Objects.equals(classpathKeyStore, that.classpathKeyStore)
						&& Objects.equals(password, that.password);
	}

	@Override
	public int hashCode() {
		return Objects.hash(keyStore, classpathKeyStore, password);
	}

	private synchronized RMIServerSocketFactory socketFactory() throws IOException {
		if (socketFactory == null) {
			socketFactory = createSocketFactory();
		}

		return socketFactory;
	}

	private RMIServerSocketFactory createSocketFactory() throws IOException {
		if (keyStore == null && classpathKeyStore == null) {
			LOG.warn("No keystore specified via {} or {}, the default ssl context serving", JAVAX_NET_KEYSTORE, CLASSPATH_KEYSTORE.name());

			return new SslRMIServerSocketFactory();
		}

		return new SslRMIServerSocketFactory(sslContext(), null, null, false);
	}

	private SSLContext sslContext() throws IOException {
		char[] passwordCharacters = password == null ? null : password.toCharArray();
		try (InputStream inputStream = openKeyStore()) {
			KeyStore store = KeyStore.getInstance(System.getProperty(JAVAX_NET_KEYSTORE_TYPE, KeyStore.getDefaultType()));
			store.load(inputStream, passwordCharacters);
			KeyManagerFactory keyManagerFactory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
			keyManagerFactory.init(store, passwordCharacters);
			SSLContext sslContext = SSLContext.getInstance("TLS");
			sslContext.init(keyManagerFactory.getKeyManagers(), null, null);

			return sslContext;
		}
		catch (IOException | GeneralSecurityException e) {
			throw new IOException("The keystore " + (keyStore == null ? classpathKeyStore : keyStore) + ", specified by "
							+ (keyStore == null ? CLASSPATH_KEYSTORE.name() : JAVAX_NET_KEYSTORE) + ", can not be read: " + e.getMessage(), e);
		}
	}

	private InputStream openKeyStore() throws IOException {
		if (keyStore != null) {
			return Files.newInputStream(Paths.get(keyStore));
		}
		InputStream inputStream = SslServerSocketFactory.class.getClassLoader().getResourceAsStream(requireNonNull(classpathKeyStore));
		if (inputStream == null) {
			throw new IOException("not found on the classpath");
		}

		return inputStream;
	}
}
