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
package is.codion.tools.monitor.model;

import is.codion.common.model.component.table.FilterTableModel.TableColumns;
import is.codion.common.reactive.event.Event;
import is.codion.common.reactive.observable.Observable;
import is.codion.common.reactive.value.Value;
import is.codion.common.rmi.server.Server;
import is.codion.common.rmi.server.ServerAdmin;
import is.codion.common.rmi.server.ServerAdmin.ServerStatistics;
import is.codion.common.rmi.server.ServerInformation;
import is.codion.common.rmi.server.exception.ServerAuthenticationException;
import is.codion.common.utilities.format.LocaleDateTimePattern;
import is.codion.common.utilities.logging.LoggerProxy;
import is.codion.common.utilities.scheduler.TaskScheduler;
import is.codion.common.utilities.user.User;
import is.codion.framework.server.EntityServerAdmin;
import is.codion.framework.server.EntityServerAdmin.DomainEntityDefinition;
import is.codion.framework.server.EntityServerAdmin.DomainOperation;
import is.codion.framework.server.EntityServerAdmin.DomainReport;
import is.codion.swing.common.model.component.table.SwingFilterTableModel;

import org.jfree.data.xy.XYDataset;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.SwingUtilities;
import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.text.Format;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static is.codion.common.utilities.Text.nullOrEmpty;
import static java.util.Arrays.asList;
import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;

/**
 * A ServerMonitor.
 * <p>The service requests per second charted are derived from two consecutive readings of the server's cumulative
 * request count, over this monitor's own update interval.
 * <p>The statistics are read on the update thread and the chart datasets updated on the Event Dispatch Thread.
 */
public final class ServerMonitor {

	private static final Logger LOG = LoggerFactory.getLogger(ServerMonitor.class);
	private static final Format MEMORY_USAGE_FORMAT = NumberFormat.getIntegerInstance();
	private static final long GB = 1073741824;
	private static final double K = 1024;
	private static final double THOUSAND = 1_000d;
	private static final String GC_EVENT_PREFIX = "GC ";
	private static final String DOMAIN = "Domain";
	private static final String REACHABLE = "Reachable";
	private static final String UNREACHABLE = "Unreachable";

	private final Event serverShutDownEvent = Event.event();
	private final Value<Integer> connectionLimitValue;
	private final LoggerProxy loggerProxy = new ServerLoggerProxy();
	private final Value<String> status = Value.nonNull("");

	private final String hostname;
	private final ServerInformation serverInformation;
	private final int registryPort;
	private final EntityServerAdmin server;
	private final User serverAdminUser;

	private final TaskScheduler updateScheduler;

	private final DatabaseMonitor databaseMonitor;
	private final SessionUserMonitor sessionUserMonitor;

	private boolean shutdown = false;

	private final Value<Integer> connectionCountValue = Value.nullable(0);
	private final Value<String> memoryUsageValue = Value.nullable("");
	private final SwingFilterTableModel<DomainEntityDefinition, String> domainTableModel =
					SwingFilterTableModel.builder()
									.columns(new DomainColumns())
									.items(new DomainTableItems())
									.build();
	private final SwingFilterTableModel<DomainReport, String> reportTableModel =
					SwingFilterTableModel.builder()
									.columns(new ReportColumns())
									.items(new ReportTableItems())
									.build();
	private final SwingFilterTableModel<DomainOperation, String> operationTableModel =
					SwingFilterTableModel.builder()
									.columns(new OperationColumns())
									.items(new OperationTableItems())
									.build();
	private final XYSeries connectionRequestsPerSecondSeries = new XYSeries("Service requests per second");
	private final XYSeriesCollection connectionRequestsPerSecondCollection = new XYSeriesCollection();

	private final XYSeries totalMemorySeries = new XYSeries("Total memory");
	private final XYSeries usedMemorySeries = new XYSeries("Used memory");
	private final XYSeries maxMemorySeries = new XYSeries("Maximum memory");
	private final XYSeriesCollection memoryUsageCollection = new XYSeriesCollection();

	private final XYSeries connectionCountSeries = new XYSeries("Connection count");
	private final XYSeries connectionLimitSeries = new XYSeries("Connection limit");
	private final XYSeriesCollection connectionCountCollection = new XYSeriesCollection();

	private final Map<String, XYSeries> gcTypeSeries = new HashMap<>();
	private final XYSeriesCollection gcEventsCollection = new XYSeriesCollection();

	private final XYSeries threadCountSeries = new XYSeries("Threads");
	private final XYSeries daemonThreadCountSeries = new XYSeries("Daemon Threads");
	private final Map<Thread.State, XYSeries> threadStateSeries = new EnumMap<>(Thread.State.class);
	private final XYSeriesCollection threadCountCollection = new XYSeriesCollection();

	private final XYSeries systemLoadSeries = new XYSeries("System Load");
	private final XYSeries processLoadSeries = new XYSeries("Process Load");
	private final XYSeriesCollection systemLoadCollection = new XYSeriesCollection();

	private long lastStatisticsUpdateTime = System.currentTimeMillis();
	private @Nullable ServerStatistics previousStatistics;

	/**
	 * Instantiates a new {@link ServerMonitor}
	 * @param hostname the hostname
	 * @param serverInformation the server information
	 * @param registryPort the registry port
	 * @param serverAdminUser the admin user
	 * @param updateRate the initial statistics update rate in seconds
	 * @throws RemoteException in case of an exception
	 * @throws ServerAuthenticationException in case the admin user credentials are incorrect
	 */
	public ServerMonitor(String hostname, ServerInformation serverInformation, int registryPort,
											 User serverAdminUser, int updateRate)
					throws RemoteException, ServerAuthenticationException {
		this.hostname = requireNonNull(hostname);
		this.serverInformation = requireNonNull(serverInformation);
		this.registryPort = registryPort;
		this.serverAdminUser = requireNonNull(serverAdminUser);
		this.server = connectServer(serverInformation.name());
		this.connectionLimitValue = Value.builder()
						.nonNull(-1)
						.value(getConnectionLimit())
						.consumer(this::setConnectionLimit)
						.build();
		this.connectionRequestsPerSecondCollection.addSeries(connectionRequestsPerSecondSeries);
		this.memoryUsageCollection.addSeries(maxMemorySeries);
		this.memoryUsageCollection.addSeries(totalMemorySeries);
		this.memoryUsageCollection.addSeries(usedMemorySeries);
		this.connectionCountCollection.addSeries(connectionCountSeries);
		this.connectionCountCollection.addSeries(connectionLimitSeries);
		this.threadCountCollection.addSeries(threadCountSeries);
		this.threadCountCollection.addSeries(daemonThreadCountSeries);
		this.systemLoadCollection.addSeries(systemLoadSeries);
		this.systemLoadCollection.addSeries(processLoadSeries);
		this.databaseMonitor = new DatabaseMonitor(server, updateRate);
		this.sessionUserMonitor = new SessionUserMonitor(server, serverInformation.timeZone(), updateRate);
		this.updateScheduler = TaskScheduler.builder()
						.task(this::updateStatistics)
						.interval(updateRate, TimeUnit.SECONDS)
						.start();
		refreshDomainList();
		refreshReportList();
		refreshOperationList();
	}

	/**
	 * Shuts down this server monitor
	 */
	public void shutdown() {
		shutdown = true;
		updateScheduler.stop();
		databaseMonitor.shutdown();
		sessionUserMonitor.shutdown();
	}

	/**
	 * @return the server being monitored
	 */
	public EntityServerAdmin server() {
		return server;
	}

	/**
	 * @return an {@link Observable} indicating the server status
	 */
	public Observable<String> status() {
		return status.observable();
	}

	/**
	 * @return the server information
	 */
	public ServerInformation serverInformation() {
		return serverInformation;
	}

	/**
	 * @return the amount of memory being used by the server
	 */
	public Observable<String> memoryUsage() {
		return memoryUsageValue;
	}

	/**
	 * @return the number of connections
	 */
	public Observable<Integer> connectionCount() {
		return connectionCountValue;
	}

	/**
	 * @return the client monitor
	 */
	public SessionUserMonitor sessionUserMonitor() {
		return sessionUserMonitor;
	}

	/**
	 * @return the database monitor
	 */
	public DatabaseMonitor databaseMonitor() {
		return databaseMonitor;
	}

	/**
	 * @return the connection request dataset
	 */
	public XYDataset connectionRequestsDataset() {
		return connectionRequestsPerSecondCollection;
	}

	/**
	 * @return the memory usage dataset
	 */
	public XYDataset memoryUsageDataset() {
		return memoryUsageCollection;
	}

	/**
	 * @return the system load dataset
	 */
	public XYDataset systemLoadDataset() {
		return systemLoadCollection;
	}

	/**
	 * @return the connection count dataset
	 */
	public XYDataset connectionCountDataset() {
		return connectionCountCollection;
	}

	/**
	 * @return the garbage collection event dataset
	 */
	public XYDataset gcEventsDataset() {
		return gcEventsCollection;
	}

	/**
	 * @return the thread count dataset
	 */
	public XYDataset threadCountDataset() {
		return threadCountCollection;
	}

	/**
	 * @return the logger proxy
	 */
	public LoggerProxy loggerProxy() {
		return loggerProxy;
	}

	/**
	 * @return the server environment info
	 * @throws RemoteException in case of a communication error
	 */
	public String environmentInfo() throws RemoteException {
		StringBuilder contents = new StringBuilder();
		String startDate = LocaleDateTimePattern.builder()
						.delimiterDash().yearFourDigits().hoursMinutesSeconds()
						.build().formatter().format(serverInformation.startTime());
		contents.append("Server info:").append("\n");
		contents.append(serverInformation.name()).append(" (").append(startDate).append(")").append(
						" port: ").append(serverInformation.port()).append("\n").append("\n");
		contents.append("Server version:").append("\n");
		contents.append(serverInformation.version()).append("\n");
		contents.append("Database URL:").append("\n");
		contents.append(server.databaseUrl()).append("\n").append("\n");
		contents.append("Server locale: ").append("\n");
		contents.append(serverInformation.locale()).append("\n");
		contents.append("Server time zone: ").append("\n");
		contents.append(serverInformation.timeZone()).append("\n");
		String systemProperties = server.systemProperties();
		if (!nullOrEmpty(systemProperties)) {
			contents.append("System properties:").append("\n");
			contents.append(systemProperties);
		}

		return contents.toString();
	}

	/**
	 * @return the serialization filter patterns being used
	 * @throws RemoteException in case of a communication error
	 */
	public String serializationFilterPatterns() throws RemoteException {
		String patterns = server.serializationFilterPatterns();
		if (patterns != null) {
			return patterns.replace(';', '\n');
		}

		return "No serialization filter patterns configured";
	}

	/**
	 * Clears all collected statistics
	 */
	public void clearStatistics() {
		connectionRequestsPerSecondSeries.clear();
		totalMemorySeries.clear();
		usedMemorySeries.clear();
		maxMemorySeries.clear();
		connectionCountSeries.clear();
		connectionLimitSeries.clear();
		threadCountSeries.clear();
		daemonThreadCountSeries.clear();
		systemLoadSeries.clear();
		processLoadSeries.clear();
		gcTypeSeries.values().forEach(XYSeries::clear);
		threadStateSeries.values().forEach(XYSeries::clear);
	}

	/**
	 * Clears the server report cache
	 * @throws RemoteException in case of an exception
	 */
	public void clearReportCache() throws RemoteException {
		server.clearReportCache();
	}

	/**
	 * Refreshes the domain model list
	 */
	public void refreshDomainList() {
		domainTableModel.items().refresh();
	}

	/**
	 * Refreshes the report model list
	 */
	public void refreshReportList() {
		reportTableModel.items().refresh();
	}

	/**
	 * Refreshes the report model list
	 */
	public void refreshOperationList() {
		operationTableModel.items().refresh();
	}

	/**
	 * @return the table model for viewing the domain models
	 */
	public SwingFilterTableModel<DomainEntityDefinition, String> domainTableModel() {
		return domainTableModel;
	}

	/**
	 * @return the table model for viewing reports
	 */
	public SwingFilterTableModel<DomainReport, String> reportTableModel() {
		return reportTableModel;
	}

	/**
	 * @return the table model for viewing operations
	 */
	public SwingFilterTableModel<DomainOperation, String> operationTableModel() {
		return operationTableModel;
	}

	/**
	 * Shuts down the server
	 */
	public void shutdownServer() {
		shutdown();
		try {
			server.shutdown();
		}
		catch (RemoteException ignored) {/*ignored*/}
		serverShutDownEvent.run();
	}

	/**
	 * @return true if the server is reachable
	 */
	public boolean serverReachable() {
		try {
			server.connectionCount();
			return true;
		}
		catch (Exception e) {
			return false;
		}
	}

	/**
	 * @return the {@link Value} controlling the update interval
	 */
	public Value<Integer> updateInterval() {
		return updateScheduler.interval();
	}

	/**
	 * @param listener a listener notified when the server is shut down
	 */
	public void addServerShutDownListener(Runnable listener) {
		serverShutDownEvent.addListener(listener);
	}

	/**
	 * @return a listener notified when the connection number limit is changed
	 */
	public Value<Integer> connectionLimit() {
		return connectionLimitValue;
	}

	private int getConnectionLimit() {
		try {
			return server.connectionLimit();
		}
		catch (RemoteException e) {
			throw new RuntimeException(e);
		}
	}

	/**
	 * @param value the connection number limit
	 */
	private void setConnectionLimit(Integer value) {
		if (value == null || value < -1) {
			throw new IllegalArgumentException("Connection limit must be -1 or above");
		}
		try {
			server.connectionLimit(value);
		}
		catch (RemoteException e) {
			throw new RuntimeException(e);
		}
	}

	private EntityServerAdmin connectServer(String serverName) throws RemoteException, ServerAuthenticationException {
		long time = System.currentTimeMillis();
		try {
			Server<?, EntityServerAdmin> theServer =
							(Server<?, EntityServerAdmin>) LocateRegistry.getRegistry(hostname, registryPort).lookup(serverName);
			EntityServerAdmin serverAdmin = theServer.admin(serverAdminUser);
			//just some simple call to validate the remote connection
			serverAdmin.connectionCount();
			LOG.info("ServerMonitor connected to server: {}", serverName);
			return serverAdmin;
		}
		catch (RemoteException e) {
			LOG.error("Server \"{}\" is unreachable, host: {}, registry port: {}", serverName, hostname, registryPort, e);
			throw e;
		}
		catch (NotBoundException e) {
			LOG.error(e.getMessage(), e);
			throw new RemoteException("Server " + serverName + " is not bound to registry on host: " + hostname + ", port: " + registryPort, e);
		}
		finally {
			LOG.debug("Registry.lookup(\"{}\"): {}", serverName, System.currentTimeMillis() - time);
		}
	}

	private void updateStatistics() {
		try {
			if (!shutdown) {
				ServerStatistics statistics = server.statistics(lastStatisticsUpdateTime);
				ServerStatistics previous = previousStatistics;
				previousStatistics = statistics;
				lastStatisticsUpdateTime = statistics.timestamp();
				connectionLimitValue.set(statistics.connectionLimit());
				connectionCountValue.set(statistics.connectionCount());
				memoryUsageValue.set(memoryUsageFormatted(statistics.usedMemory()));
				SwingUtilities.invokeLater(() -> addStatistics(previous, statistics));
				status.set(REACHABLE);
			}
		}
		catch (RemoteException ignored) {
			status.set(UNREACHABLE);
		}
	}

	private void addStatistics(@Nullable ServerStatistics previous, ServerStatistics statistics) {
		long timestamp = statistics.timestamp();
		if (previous != null) {
			addRequestsPerSecond(previous, statistics);
		}
		maxMemorySeries.add(timestamp, statistics.maximumMemory() / K / K);
		totalMemorySeries.add(timestamp, statistics.totalMemory() / K / K);
		usedMemorySeries.add(timestamp, statistics.usedMemory() / K / K);
		systemLoadSeries.add(timestamp, statistics.systemCpuLoad() * 100);
		processLoadSeries.add(timestamp, statistics.processCpuLoad() * 100);
		connectionCountSeries.add(timestamp, statistics.connectionCount());
		connectionLimitSeries.add(timestamp, statistics.connectionLimit());
		addThreadStatistics(timestamp, statistics.threadStatistics());
		addGCInfo(statistics.gcEvents());
	}

	private void addRequestsPerSecond(ServerStatistics previous, ServerStatistics statistics) {
		if (previous.requestCount() >= 0) {
			double seconds = (statistics.timestamp() - previous.timestamp()) / THOUSAND;
			long requests = statistics.requestCount() - previous.requestCount();
			if (seconds > 0 && requests >= 0) {
				connectionRequestsPerSecondSeries.add(statistics.timestamp(), requests / seconds);
			}
		}
	}

	private static String memoryUsageFormatted(long bytes) {
		if (bytes < GB) {
			return MEMORY_USAGE_FORMAT.format(bytes / K) + " KB";
		}

		return MEMORY_USAGE_FORMAT.format(bytes / K / K) + " MB";
	}

	private void addThreadStatistics(long timestamp, ServerAdmin.ThreadStatistics threadStatistics) {
		threadCountSeries.add(timestamp, threadStatistics.threadCount());
		daemonThreadCountSeries.add(timestamp, threadStatistics.daemonThreadCount());
		for (Map.Entry<Thread.State, Integer> entry : threadStatistics.threadStateCount().entrySet()) {
			XYSeries stateSeries = threadStateSeries.get(entry.getKey());
			if (stateSeries == null) {
				stateSeries = new XYSeries(entry.getKey());
				threadStateSeries.put(entry.getKey(), stateSeries);
				threadCountCollection.addSeries(stateSeries);
			}
			stateSeries.add(timestamp, entry.getValue());
		}
	}

	private void addGCInfo(List<ServerAdmin.GcEvent> gcEvents) {
		for (ServerAdmin.GcEvent event : gcEvents) {
			XYSeries typeSeries = gcTypeSeries.get(GC_EVENT_PREFIX + event.gcName());
			if (typeSeries == null) {
				typeSeries = new XYSeries(GC_EVENT_PREFIX + event.gcName());
				gcTypeSeries.put(GC_EVENT_PREFIX + event.gcName(), typeSeries);
				gcEventsCollection.addSeries(typeSeries);
			}
			typeSeries.add(event.timestamp(), event.duration());
		}
	}

	private final class OperationTableItems implements Supplier<Collection<DomainOperation>> {

		@Override
		public Collection<DomainOperation> get() {
			try {
				return server.domainOperations().values().stream()
								.flatMap(Collection::stream)
								.collect(Collectors.toList());
			}
			catch (RemoteException e) {
				throw new RuntimeException(e);
			}
		}
	}

	private final class ServerLoggerProxy implements LoggerProxy {

		@Override
		public @Nullable Object level(String logger) {
			try {
				return server.logLevel(logger);
			}
			catch (RemoteException e) {
				throw new RuntimeException(e);
			}
		}

		@Override
		public void level(String logger, Object level) {
			try {
				server.logLevel(logger, level);
			}
			catch (RemoteException e) {
				throw new RuntimeException(e);
			}
		}

		@Override
		public List<Object> levels() {
			try {
				return new ArrayList<>(server.logLevels());
			}
			catch (RemoteException e) {
				throw new RuntimeException(e);
			}
		}

		@Override
		public String root() {
			try {
				return server.rootLogger();
			}
			catch (RemoteException e) {
				throw new RuntimeException(e);
			}
		}

		@Override
		public Collection<String> loggers() {
			try {
				return server.loggers();
			}
			catch (RemoteException e) {
				throw new RuntimeException(e);
			}
		}
	}

	public static final class OperationColumns implements TableColumns<DomainOperation, String> {

		public static final String TYPE = "Type";
		public static final String OPERATION = "Operation";
		public static final String CLASS = "Class";

		private static final List<String> IDENTIFIERS = unmodifiableList(asList(DOMAIN, TYPE, OPERATION, CLASS));

		@Override
		public List<String> identifiers() {
			return IDENTIFIERS;
		}

		@Override
		public Class<?> type(String identifier) {
			return String.class;
		}

		@Override
		public Object value(DomainOperation row, String identifier) {
			switch (identifier) {
				case DOMAIN:
					return row.domain();
				case TYPE:
					return row.type();
				case OPERATION:
					return row.name();
				case CLASS:
					return row.className();
				default:
					throw new IllegalArgumentException();
			}
		}
	}

	private final class ReportTableItems implements Supplier<Collection<DomainReport>> {

		@Override
		public Collection<DomainReport> get() {
			try {
				return server.domainReports().values().stream()
								.flatMap(Collection::stream)
								.collect(Collectors.toList());
			}
			catch (RemoteException e) {
				throw new RuntimeException(e);
			}
		}
	}

	public static final class ReportColumns implements TableColumns<DomainReport, String> {

		public static final String REPORT = "Report";
		public static final String TYPE = "Type";
		public static final String PATH = "Path";
		public static final String CACHED = "Cached";

		private static final List<String> IDENTIFIERS = unmodifiableList(asList(DOMAIN, REPORT, TYPE, PATH, CACHED));

		@Override
		public List<String> identifiers() {
			return IDENTIFIERS;
		}

		@Override
		public Class<?> type(String identifier) {
			if (identifier.equals(CACHED)) {
				return Boolean.class;
			}

			return String.class;
		}

		@Override
		public Object value(DomainReport row, String identifier) {
			switch (identifier) {
				case DOMAIN:
					return row.domain();
				case REPORT:
					return row.name();
				case TYPE:
					return row.type();
				case PATH:
					return row.path();
				case CACHED:
					return row.cached();
				default:
					throw new IllegalArgumentException();
			}
		}
	}

	private final class DomainTableItems implements Supplier<Collection<DomainEntityDefinition>> {
		@Override
		public Collection<DomainEntityDefinition> get() {
			try {
				return server.domainEntityDefinitions().values().stream()
								.flatMap(Collection::stream)
								.collect(Collectors.toList());
			}
			catch (RemoteException e) {
				throw new RuntimeException(e);
			}
		}
	}

	public static final class DomainColumns implements TableColumns<DomainEntityDefinition, String> {

		public static final String ENTITY = "Entity";
		public static final String TABLE = "Table";

		private static final List<String> IDENTIFIERS = unmodifiableList(asList(DOMAIN, ENTITY, TABLE));

		@Override
		public List<String> identifiers() {
			return IDENTIFIERS;
		}

		@Override
		public Class<?> type(String identifier) {
			return String.class;
		}

		@Override
		public Object value(DomainEntityDefinition row, String identifier) {
			switch (identifier) {
				case DOMAIN:
					return row.domain();
				case ENTITY:
					return row.entity();
				case TABLE:
					return row.table();
				default:
					throw new IllegalArgumentException();
			}
		}
	}
}
