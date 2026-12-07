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
 * Copyright (c) 2009 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.rmi.server;

import is.codion.common.utilities.property.PropertyStore;
import is.codion.common.utilities.user.User;

import com.sun.management.GarbageCollectionNotificationInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.management.Notification;
import javax.management.NotificationEmitter;
import javax.management.NotificationListener;
import javax.management.openmbean.CompositeData;
import java.io.Serial;
import java.io.Serializable;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static java.util.Collections.unmodifiableMap;
import static java.util.Objects.requireNonNull;

/**
 * A base server admin implementation.
 */
public abstract class AbstractServerAdmin extends UnicastRemoteObject implements ServerAdmin {

	private static final Logger LOG = LoggerFactory.getLogger(AbstractServerAdmin.class);

	@Serial
	private static final long serialVersionUID = 1;

	private static final int GC_INFO_MAX_LENGTH = 100;
	private static final Runtime RUNTIME = Runtime.getRuntime();

	private final transient AbstractServer<?, ? extends ServerAdmin> server;
	private final transient ServerConfiguration configuration;
	private final transient LinkedList<GcEvent> gcEventList = new LinkedList<>();

	/**
	 * Instantiates a new AbstractServerAdmin instance.
	 * @param server the server to administer
	 * @param configuration the server configuration
	 * @throws RemoteException in case of an exception
	 */
	protected AbstractServerAdmin(AbstractServer<?, ? extends ServerAdmin> server, ServerConfiguration configuration) throws RemoteException {
		super(requireNonNull(configuration).adminPort(),
						configuration.rmiClientSocketFactory().orElse(null), configuration.rmiServerSocketFactory().orElse(null));
		this.server = requireNonNull(server);
		this.configuration = configuration;
		initializeGarbageCollectionListener();
	}

	@Override
	public final ServerInformation serverInformation() {
		return server.information();
	}

	@Override
	public final String systemProperties() {
		return configuration.systemProperties() ? PropertyStore.systemProperties() : "";
	}

	@Override
	public final String serializationFilterPatterns() {
		if (configuration.objectInputFilterFactory().isPresent() &&
						SerializationFilterFactory.class.getName().equals(configuration.objectInputFilterFactory().get())) {
			return SerializationFilterFactory.createPatterns();
		}

		return "";
	}

	@Override
	public final Collection<User> users() {
		return server.users();
	}

	@Override
	public final Collection<RemoteSession> sessions() {
		return server.sessions();
	}

	@Override
	public final void disconnect(UUID connectionId) throws RemoteException {
		LOG.info("disconnect({})", connectionId);
		server.disconnect(connectionId);
	}

	@Override
	public final void shutdown() throws RemoteException {
		server.shutdown();
	}

	@Override
	public final ServerStatistics statistics(long since) throws RemoteException {
		return new DefaultServerStatistics(System.currentTimeMillis(), connectionCount(), connectionLimit(),
						usedMemory(), maxMemory(), totalMemory(), requestCount(), systemCpuLoad(),
						processCpuLoad(), threadStatistics(), gcEvents(since));
	}

	@Override
	public final int connectionCount() {
		return server.connectionCount();
	}

	@Override
	public long lastMaintenance() {
		return server.lastMaintenance();
	}

	@Override
	public final int connectionLimit() {
		return server.connectionLimit();
	}

	@Override
	public final void connectionLimit(int value) {
		LOG.info("connectionLimit({})", value);
		server.connectionLimit(value);
	}

	/**
	 * Returns -1 by default, for a server which does not count its service requests.
	 * @return the number of service requests served since the server started
	 * @see ServerStatistics#requestCount()
	 */
	protected long requestCount() {
		return -1;
	}

	private static long totalMemory() {
		return RUNTIME.totalMemory();
	}

	private static long usedMemory() {
		return RUNTIME.totalMemory() - RUNTIME.freeMemory();
	}

	private static long maxMemory() {
		return RUNTIME.maxMemory();
	}

	private static double systemCpuLoad() {
		return ((com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean()).getCpuLoad();
	}

	private static double processCpuLoad() {
		return ((com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean()).getProcessCpuLoad();
	}

	private List<GcEvent> gcEvents(long since) {
		List<GcEvent> gcEvents;
		synchronized (gcEventList) {
			gcEvents = new LinkedList<>(gcEventList);
		}
		gcEvents.removeIf(gcEvent -> gcEvent.timestamp() < since);

		return gcEvents;
	}

	private static ThreadStatistics threadStatistics() {
		ThreadMXBean bean = ManagementFactory.getThreadMXBean();
		Map<Thread.State, Integer> threadStateMap = new EnumMap<>(Thread.State.class);
		for (Long threadId : bean.getAllThreadIds()) {
			threadStateMap.compute(bean.getThreadInfo(threadId).getThreadState(), (threadState, value) -> value == null ? 1 : value + 1);
		}

		return new DefaultThreadStatistics(bean.getThreadCount(), bean.getDaemonThreadCount(), unmodifiableMap(threadStateMap));
	}

	private void initializeGarbageCollectionListener() {
		for (GarbageCollectorMXBean collectorMXBean : ManagementFactory.getGarbageCollectorMXBeans()) {
			((NotificationEmitter) collectorMXBean).addNotificationListener(new GcNotificationListener(), notification ->
							notification.getType().equals(GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION), null);
		}
	}

	private final class GcNotificationListener implements NotificationListener {
		@Override
		public void handleNotification(Notification notification, Object handback) {
			synchronized (gcEventList) {
				GarbageCollectionNotificationInfo notificationInfo =
								GarbageCollectionNotificationInfo.from((CompositeData) notification.getUserData());
				gcEventList.addLast(new DefaultGcEvent(notification.getTimeStamp(), notificationInfo.getGcName(),
								notificationInfo.getGcInfo().getDuration()));
				if (gcEventList.size() > GC_INFO_MAX_LENGTH) {
					gcEventList.removeFirst();
				}
			}
		}
	}

	private static final class DefaultServerStatistics implements ServerStatistics, Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		private final long timestamp;
		private final int connectionCount;
		private final int connectionLimit;
		private final long usedMemory;
		private final long maximumMemory;
		private final long totalMemory;
		private final long requestCount;
		private final double systemCpuLoad;
		private final double processCpuLoad;
		private final ThreadStatistics threadStatistics;
		private final List<GcEvent> gcEvents;

		private DefaultServerStatistics(long timestamp, int connectionCount, int connectionLimit,
																		long usedMemory, long maximumMemory, long totalMemory,
																		long requestCount, double systemCpuLoad, double processCpuLoad,
																		ThreadStatistics threadStatistics, List<GcEvent> gcEvents) {
			this.timestamp = timestamp;
			this.connectionCount = connectionCount;
			this.connectionLimit = connectionLimit;
			this.usedMemory = usedMemory;
			this.maximumMemory = maximumMemory;
			this.totalMemory = totalMemory;
			this.requestCount = requestCount;
			this.systemCpuLoad = systemCpuLoad;
			this.processCpuLoad = processCpuLoad;
			this.threadStatistics = threadStatistics;
			this.gcEvents = gcEvents;
		}

		@Override
		public long timestamp() {
			return timestamp;
		}

		@Override
		public int connectionCount() {
			return connectionCount;
		}

		@Override
		public int connectionLimit() {
			return connectionLimit;
		}

		@Override
		public long usedMemory() {
			return usedMemory;
		}

		@Override
		public long maximumMemory() {
			return maximumMemory;
		}

		@Override
		public long totalMemory() {
			return totalMemory;
		}

		@Override
		public long requestCount() {
			return requestCount;
		}

		@Override
		public double systemCpuLoad() {
			return systemCpuLoad;
		}

		@Override
		public double processCpuLoad() {
			return processCpuLoad;
		}

		@Override
		public ThreadStatistics threadStatistics() {
			return threadStatistics;
		}

		@Override
		public List<GcEvent> gcEvents() {
			return gcEvents;
		}
	}

	private static final class DefaultThreadStatistics implements ThreadStatistics, Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		private final int threadCount;
		private final int daemonThreadCount;
		private final Map<Thread.State, Integer> threadStateCount;

		private DefaultThreadStatistics(int threadCount, int daemonThreadCount,
																		Map<Thread.State, Integer> threadStateCount) {
			this.threadCount = threadCount;
			this.daemonThreadCount = daemonThreadCount;
			this.threadStateCount = threadStateCount;
		}

		@Override
		public int threadCount() {
			return threadCount;
		}

		@Override
		public int daemonThreadCount() {
			return daemonThreadCount;
		}

		@Override
		public Map<Thread.State, Integer> threadStateCount() {
			return threadStateCount;
		}
	}

	private static class DefaultGcEvent implements GcEvent, Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		private final long timestamp;
		private final String gcName;
		private final long duration;

		private DefaultGcEvent(long timestamp, String gcName, long duration) {
			this.timestamp = timestamp;
			this.gcName = gcName;
			this.duration = duration;
		}

		@Override
		public long timestamp() {
			return timestamp;
		}

		@Override
		public String gcName() {
			return gcName;
		}

		@Override
		public long duration() {
			return duration;
		}
	}
}
