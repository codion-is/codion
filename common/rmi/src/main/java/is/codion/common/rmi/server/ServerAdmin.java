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
package is.codion.common.rmi.server;

import is.codion.common.utilities.user.User;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Administration interface for a {@link java.rmi.server.RemoteServer}.
 */
public interface ServerAdmin extends Remote {

	/**
	 * Disconnects the given connection from the server
	 * @param connectionId the id of the connection to disconnect
	 * @throws RemoteException in case of a communication error
	 */
	void disconnect(UUID connectionId) throws RemoteException;

	/**
	 * @return the users currently connected to the server
	 * @throws RemoteException in case of a communication error
	 */
	Collection<User> users() throws RemoteException;

	/**
	 * @return all current server sessions
	 * @throws RemoteException in case of a communication error
	 */
	Collection<RemoteSession> sessions() throws RemoteException;

	/**
	 * Shuts down the server
	 * @throws RemoteException in case of a communication error
	 */
	void shutdown() throws RemoteException;

	/**
	 * @return static information about the server
	 * @throws RemoteException in case of an exception
	 */
	ServerInformation serverInformation() throws RemoteException;

	/**
	 * @return the number of active connections
	 * @throws RemoteException in case of a communication error
	 */
	int connectionCount() throws RemoteException;

	/**
	 * @return the timestamp of the last maintenance run
	 * @throws RemoteException in case of a communication error
	 */
	long lastMaintenance() throws RemoteException;

	/**
	 * @return the maximum number of concurrent connections this server accepts
	 * @throws RemoteException in case of a communication error
	 */
	int connectionLimit() throws RemoteException;

	/**
	 * @param connectionLimit the maximum number of concurrent connections this server accepts
	 * @throws RemoteException in case of a communication error
	 */
	void connectionLimit(int connectionLimit) throws RemoteException;

	/**
	 * @return the server system properties, or an empty string if system properties are not enabled
	 * @throws RemoteException in case of an exception
	 * @see ServerConfiguration#SYSTEM_PROPERTIES
	 * @see ServerConfiguration.Builder#systemProperties(boolean)
	 */
	String systemProperties() throws RemoteException;

	/**
	 * @return the active serialization filter patterns, or an empty string if serialization filtering is not configured
	 * @throws RemoteException in case of an exception
	 */
	String serializationFilterPatterns() throws RemoteException;

	/**
	 * @param since the time since from which to retrieve statistics
	 * @return current statistics for this server
	 * @throws RemoteException in case of an exception
	 */
	ServerStatistics statistics(long since) throws RemoteException;

	/**
	 * Basic server performance statistics.
	 */
	interface ServerStatistics {

		/**
		 * @return the timestamp
		 */
		long timestamp();

		/**
		 * @return the connection count
		 */
		int connectionCount();

		/**
		 * @return the connection limit
		 */
		int connectionLimit();

		/**
		 * @return used memory in bytes
		 */
		long usedMemory();

		/**
		 * @return maximum memory in bytes
		 */
		long maximumMemory();

		/**
		 * @return total memory in bytes
		 */
		long totalMemory();

		/**
		 * The number of service requests served since the server started. It only grows, so a reader derives the
		 * requests per second over its own interval from two of its own readings: the difference in this over the
		 * seconds between their {@link #timestamp()}s.
		 * @return the number of service requests served, or a negative value if the server does not count them
		 */
		long requestCount();

		/**
		 * @return the system cpu load, a fraction between 0.0 and 1.0, or a negative value if not available
		 */
		double systemCpuLoad();

		/**
		 * @return the process cpu load, a fraction between 0.0 and 1.0, or a negative value if not available
		 */
		double processCpuLoad();

		/**
		 * @return thread statistics
		 */
		ThreadStatistics threadStatistics();

		/**
		 * @return GC events
		 */
		List<GcEvent> gcEvents();
	}

	/**
	 * Thread statistics
	 */
	interface ThreadStatistics {

		/**
		 * @return the number of threads
		 */
		int threadCount();

		/**
		 * @return the number of daemon threads
		 */
		int daemonThreadCount();

		/**
		 * @return a map containing the number of threads mapped to each thread state
		 */
		Map<Thread.State, Integer> threadStateCount();
	}

	/**
	 * Garbage collection event
	 */
	interface GcEvent {

		/**
		 * @return event time stamp
		 */
		long timestamp();

		/**
		 * @return event gc name
		 */
		String gcName();

		/**
		 * @return the event duration in milliseconds
		 */
		long duration();
	}
}
