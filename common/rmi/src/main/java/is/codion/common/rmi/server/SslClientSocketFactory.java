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

import is.codion.common.rmi.client.Clients;

import org.jspecify.annotations.Nullable;

import javax.net.SocketFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;
import java.net.Socket;
import java.rmi.server.RMIClientSocketFactory;

import static java.lang.Boolean.parseBoolean;

/**
 * The client socket factory of a server with ssl enabled, creating its sockets, in the JVM of the client,
 * with {@link Clients#sslContext()}, or the default context in case no truststore is specified.
 * Otherwise as {@link javax.rmi.ssl.SslRMIClientSocketFactory}, honouring the same system properties,
 * {@code jdk.rmi.ssl.client.enableEndpointIdentification}, true by default,
 * {@code javax.rmi.ssl.client.enabledCipherSuites} and {@code javax.rmi.ssl.client.enabledProtocols}.
 */
final class SslClientSocketFactory implements RMIClientSocketFactory, Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	private static final String ENABLE_ENDPOINT_IDENTIFICATION = "jdk.rmi.ssl.client.enableEndpointIdentification";
	private static final String ENABLED_CIPHER_SUITES = "javax.rmi.ssl.client.enabledCipherSuites";
	private static final String ENABLED_PROTOCOLS = "javax.rmi.ssl.client.enabledProtocols";

	@Override
	public Socket createSocket(String host, int port) throws IOException {
		SSLSocket socket = (SSLSocket) socketFactory().createSocket(host, port);
		try {
			if (parseBoolean(System.getProperty(ENABLE_ENDPOINT_IDENTIFICATION, "true"))) {
				SSLParameters parameters = socket.getSSLParameters();
				parameters.setEndpointIdentificationAlgorithm("HTTPS");
				socket.setSSLParameters(parameters);
			}
			String cipherSuites = System.getProperty(ENABLED_CIPHER_SUITES);
			if (cipherSuites != null) {
				socket.setEnabledCipherSuites(cipherSuites.split(","));
			}
			String protocols = System.getProperty(ENABLED_PROTOCOLS);
			if (protocols != null) {
				socket.setEnabledProtocols(protocols.split(","));
			}

			return socket;
		}
		catch (IllegalArgumentException e) {
			socket.close();
			throw new IOException(e.getMessage(), e);
		}
	}

	@Override
	public boolean equals(@Nullable Object object) {
		return object instanceof SslClientSocketFactory;
	}

	@Override
	public int hashCode() {
		return SslClientSocketFactory.class.hashCode();
	}

	private static SocketFactory socketFactory() {
		return Clients.sslContext()
						.<SocketFactory>map(SSLContext::getSocketFactory)
						.orElseGet(SSLSocketFactory::getDefault);
	}
}
