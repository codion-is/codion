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
 * Copyright (c) 2024 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.demos.world.model;

import is.codion.common.model.worker.ProgressWorker.ProgressReporter;
import is.codion.common.utilities.user.User;
import is.codion.demos.world.domain.WorldImpl;
import is.codion.demos.world.domain.api.World.Country;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.local.LocalEntityConnection;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

public final class CountryTableModelTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	@Test
	void fillCountryReport() {
		try (EntityConnection connection = createConnection()) {
			CountryTableModel tableModel = new CountryTableModel(connection);
			tableModel.query().conditions().get(Country.CODE).set().equalTo("ISL");
			tableModel.items().refresh();
			tableModel.selection().index().set(0);
			tableModel.fillCountryReport(new ProgressReporter<Void>() {
				@Override
				public void report(int progress) {}
				@Override
				public void maximum(int maximum) {}
				@Override
				public void message(@Nullable String message) {}
				@Override
				public void publish(Void... chunks) {}
				@Override
				public void cancellable(boolean cancellable) {}
				@Override
				public boolean cancelled() {
					return false;
				}
			});
		}
	}

	private static EntityConnection createConnection() {
		return LocalEntityConnection.builder()
						.domain(new WorldImpl())
						.user(UNIT_TEST_USER)
						.build();
	}
}
