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
package is.codion.tools.monitor.model;

import is.codion.common.db.database.Database;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.scheduler.TaskScheduler;
import is.codion.framework.server.EntityServerAdmin;

import org.jfree.data.xy.XYDataset;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;
import org.jspecify.annotations.Nullable;

import javax.swing.SwingUtilities;
import java.rmi.RemoteException;
import java.util.concurrent.TimeUnit;

import static java.util.Objects.requireNonNull;

/**
 * A DatabaseMonitor.
 * <p>The query rates charted are derived from two consecutive readings of the database's cumulative statistics,
 * over this monitor's own update interval.
 * <p>The statistics are read on the update thread and the chart dataset updated on the Event Dispatch Thread.
 */
public final class DatabaseMonitor {

	private static final double THOUSAND = 1_000d;

	private final EntityServerAdmin server;
	private final PoolMonitor poolMonitor;
	private final XYSeries queriesPerSecond = new XYSeries("Queries per second");
	private final XYSeries selectsPerSecond = new XYSeries("Selects per second");
	private final XYSeries insertsPerSecond = new XYSeries("Inserts per second");
	private final XYSeries updatesPerSecond = new XYSeries("Updates per second");
	private final XYSeries deletesPerSecond = new XYSeries("Deletes per second");
	private final XYSeriesCollection queriesPerSecondCollection = new XYSeriesCollection();
	private final TaskScheduler updateScheduler;

	private Database.@Nullable Statistics previous;

	/**
	 * Instantiates a new {@link DatabaseMonitor} for the given server
	 * @param server the server
	 * @param updateRate the initial statistics update rate in seconds
	 * @throws RemoteException in case of an exception
	 */
	public DatabaseMonitor(EntityServerAdmin server, int updateRate) throws RemoteException {
		this.server = requireNonNull(server);
		this.poolMonitor = new PoolMonitor(server, updateRate);
		this.queriesPerSecondCollection.addSeries(queriesPerSecond);
		this.queriesPerSecondCollection.addSeries(selectsPerSecond);
		this.queriesPerSecondCollection.addSeries(insertsPerSecond);
		this.queriesPerSecondCollection.addSeries(updatesPerSecond);
		this.queriesPerSecondCollection.addSeries(deletesPerSecond);
		this.updateScheduler = TaskScheduler.builder()
						.task(this::doUpdateStatistics)
						.interval(updateRate, TimeUnit.SECONDS)
						.start();
	}

	/**
	 * @return the connection pool monitor
	 */
	public PoolMonitor connectionPoolMonitor() {
		return poolMonitor;
	}

	/**
	 * Shuts down this database monitor
	 */
	public void shutdown() {
		updateScheduler.stop();
		poolMonitor.shutdown();
	}

	/**
	 * Resets all collected statistics
	 */
	public void clearStatistics() {
		queriesPerSecond.clear();
		selectsPerSecond.clear();
		insertsPerSecond.clear();
		updatesPerSecond.clear();
		deletesPerSecond.clear();
	}

	/**
	 * Updates the database usage statistics, charting the rates since the previous update
	 * @throws RemoteException in case of an exception
	 */
	public synchronized void updateStatistics() throws RemoteException {
		Database.Statistics current = server.databaseStatistics();
		Database.Statistics last = previous;
		previous = current;
		if (last != null) {
			SwingUtilities.invokeLater(() -> addRates(last, current));
		}
	}

	/**
	 * @return the dataset for the number of queries per second
	 */
	public XYDataset queriesPerSecondDataset() {
		return queriesPerSecondCollection;
	}

	/**
	 * @return the {@link Value} controlling the update interval
	 */
	public Value<Integer> updateInterval() {
		return updateScheduler.interval();
	}

	private void addRates(Database.Statistics previous, Database.Statistics current) {
		double seconds = (current.timestamp() - previous.timestamp()) / THOUSAND;
		if (seconds > 0) {
			long timestamp = current.timestamp();
			queriesPerSecond.add(timestamp, (current.queries() - previous.queries()) / seconds);
			selectsPerSecond.add(timestamp, (current.selects() - previous.selects()) / seconds);
			insertsPerSecond.add(timestamp, (current.inserts() - previous.inserts()) / seconds);
			updatesPerSecond.add(timestamp, (current.updates() - previous.updates()) / seconds);
			deletesPerSecond.add(timestamp, (current.deletes() - previous.deletes()) / seconds);
		}
	}

	private void doUpdateStatistics() {
		try {
			updateStatistics();
		}
		catch (RemoteException ignored) {/*ignored*/}
	}
}
