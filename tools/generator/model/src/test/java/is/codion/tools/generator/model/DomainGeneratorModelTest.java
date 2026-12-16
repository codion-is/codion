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
 * Copyright (c) 2019 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.tools.generator.model;

import is.codion.common.db.database.Database;
import is.codion.common.model.worker.ProgressWorker.ProgressReporter;
import is.codion.common.utilities.user.User;
import is.codion.swing.common.model.component.table.SwingFilterTableModel;
import is.codion.tools.generator.model.DomainGeneratorModel.EntityColumns;
import is.codion.tools.generator.model.DomainGeneratorModel.SchemaColumns;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public final class DomainGeneratorModelTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final ProgressReporter<Void> PROGRESS = new ProgressReporter<>() {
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
	};

	@Test
	void petstore() throws Exception {
		DomainGeneratorModel model = DomainGeneratorModel.domainGeneratorModel(Database.instance(), UNIT_TEST_USER);
		model.schemaModel().sort().ascending(SchemaColumns.SCHEMA);
		model.schemaModel().items().refresh();
		model.schemaModel().selection().items().set(row -> row.schema().equals("PETSTORE"));
		model.populate().execute(PROGRESS);
		model.domainPackage().set("is.codion.petstore.domain");
		assertNotNull(model.domainApi().get());
		assertNotNull(model.domainImpl().get());
		assertNotNull(model.domainCombined().get());
	}

	@Test
	void chinook() throws Exception {
		DomainGeneratorModel model = DomainGeneratorModel.domainGeneratorModel(Database.instance(), UNIT_TEST_USER);
		model.schemaModel().sort().ascending(SchemaColumns.SCHEMA);
		model.schemaModel().items().refresh();
		model.schemaModel().selection().items().set(row -> row.schema().equals("CHINOOK"));
		model.populate().execute(PROGRESS);
		model.domainPackage().set("is.codion.chinook.domain");
		assertNotNull(model.domainApi().get());
		assertNotNull(model.domainImpl().get());
		assertNotNull(model.domainCombined().get());
	}

	@Test
	void dto() throws Exception {
		DomainGeneratorModel model = DomainGeneratorModel.domainGeneratorModel(Database.instance(), UNIT_TEST_USER);
		model.schemaModel().items().refresh();
		model.schemaModel().selection().items().set(row -> row.schema().equals("WORLD"));
		model.populate().execute(PROGRESS);
		SwingFilterTableModel<EntityRow, String> entities = model.entityModel();
		entities.items().refresh();
		model.dtos().set(true);
		assertFalse(model.domainApi().getOrThrow().contains("record Dto"));
		int index = entities.items().included().indexOf(entities.items().get().stream()
						.filter(row -> row.definition.type().name().equalsIgnoreCase("world.city"))
						.findFirst()
						.orElseThrow());
		entities.selection().index().set(index);
		EntityRow city = entities.selection().item().getOrThrow();
		int column = entities.columns().identifiers().indexOf(EntityColumns.DTO);

		// as the cell editor sets it
		entities.setValueAt(true, index, column);

		EntityRow replaced = entities.items().included().get(index);
		assertNotSame(city, replaced);
		assertTrue(replaced.dto);
		assertSame(replaced, entities.selection().item().get());
		assertTrue(model.domainApi().getOrThrow().contains("record Dto"));
	}

	@Test
	void world() throws Exception {
		DomainGeneratorModel model = DomainGeneratorModel.domainGeneratorModel(Database.instance(), UNIT_TEST_USER);
		model.schemaModel().sort().ascending(SchemaColumns.SCHEMA);
		model.schemaModel().items().refresh();
		model.schemaModel().selection().items().set(row -> row.schema().equals("WORLD"));
		model.populate().execute(PROGRESS);
		model.domainPackage().set("is.codion.world.domain");
		assertNotNull(model.domainApi().get());
		assertNotNull(model.domainImpl().get());
		assertNotNull(model.domainCombined().get());
	}
}
