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
package is.codion.swing.framework.ui;

import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.swing.common.ui.component.table.FilterTableColumnModel;
import is.codion.swing.framework.model.SwingEntityTableModel;
import is.codion.swing.framework.ui.EntityTablePanel.ControlKeys;
import is.codion.swing.framework.ui.TestDomain.Detail;

import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JTable;
import javax.swing.table.TableColumn;
import java.awt.Dimension;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;

import static is.codion.common.model.preferences.JsonPreferences.jsonPreferences;
import static org.junit.jupiter.api.Assertions.*;

public class EntityTablePanelPreferencesTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	private static final EntityConnection CONNECTION = LocalEntityConnection.builder()
					.user(UNIT_TEST_USER)
					.domain(new TestDomain())
					.build();

	private Preferences preferences;
	private List<Entity> testEntities;

	@BeforeEach
	void setUp() {
		testEntities = initTestEntities(CONNECTION.entities());
		preferences = jsonPreferences();
	}

	@Test
	void columnVisibilityAndOrder() {
		SwingEntityTableModel tableModel = SwingEntityTableModel.of(testEntities, CONNECTION);
		EntityTablePanel tablePanel = new EntityTablePanel(tableModel);
		FilterTableColumnModel<Attribute<?>> columns = tablePanel.table().columns();

		// Verify initial state
		assertTrue(columns.visible(Detail.STRING).is());
		assertTrue(columns.visible(Detail.INT).is());

		// Modify column visibility and order
		columns.visible(Detail.STRING).set(false);
		columns.moveColumn(columns.indexOf(Detail.DOUBLE), 0);

		// Save and restore
		tablePanel.store(preferences);
		tablePanel = new EntityTablePanel(tableModel);
		tablePanel.restore(preferences);

		// Verify restored state
		columns = tablePanel.table().columns();
		assertFalse(columns.visible(Detail.STRING).is());
		assertEquals(0, columns.indexOf(Detail.DOUBLE));
	}

	@Test
	void newColumn() {
		SwingEntityTableModel tableModel = SwingEntityTableModel.of(testEntities, CONNECTION);
		EntityTablePanel tablePanel = new EntityTablePanel(tableModel);
		FilterTableColumnModel<Attribute<?>> columns = tablePanel.table().columns();
		columns.visible(Detail.STRING).set(false);
		columns.moveColumn(columns.indexOf(Detail.DOUBLE), 0);
		tablePanel.store(preferences);
		// INT new since the preferences were stored
		JSONObject stored = new JSONObject(preferences.get("columns", "{}"));
		stored.remove(Detail.INT.name());
		preferences.put("columns", stored.toString());

		// shown first, so that it is noticed
		tablePanel = new EntityTablePanel(tableModel);
		columns = tablePanel.table().columns();
		columns.visible(Detail.STRING).set(false);
		tablePanel.restore(preferences);
		assertEquals(0, columns.indexOf(Detail.INT));
		assertEquals(1, columns.indexOf(Detail.DOUBLE));
		assertFalse(columns.visible(Detail.STRING).is());

		// unless hidden as arranged in code
		tablePanel = new EntityTablePanel(tableModel);
		columns = tablePanel.table().columns();
		columns.visible(Detail.STRING).set(false);
		columns.visible(Detail.INT).set(false);
		tablePanel.restore(preferences);
		assertFalse(columns.visible(Detail.INT).is());
		assertFalse(columns.visible(Detail.STRING).is());
		assertEquals(0, columns.indexOf(Detail.DOUBLE));
	}

	@Test
	void resetColumns() {
		SwingEntityTableModel tableModel = SwingEntityTableModel.of(testEntities, CONNECTION);
		EntityTablePanel tablePanel = new EntityTablePanel(tableModel);
		FilterTableColumnModel<Attribute<?>> columns = tablePanel.table().columns();
		// arranged in code
		columns.visible(Detail.STRING).set(false);
		columns.moveColumn(columns.indexOf(Detail.BOOLEAN), 0);
		List<Attribute<?>> arranged = columns.visible().get();
		tablePanel.initialize();
		// rearranged by the user
		columns.visible(Detail.STRING).set(true);
		columns.visible(Detail.INT).set(false);
		columns.moveColumn(columns.indexOf(Detail.DOUBLE), 0);
		tablePanel.control(ControlKeys.RESET_COLUMNS).getOrThrow().actionPerformed(null);
		assertEquals(arranged, columns.visible().get());
	}

	@Test
	void columnWidth() {
		SwingEntityTableModel tableModel = SwingEntityTableModel.of(testEntities, CONNECTION);
		EntityTablePanel tablePanel = new EntityTablePanel(tableModel);
		FilterTableColumnModel<Attribute<?>> columns = tablePanel.table().columns();

		// Modify column widths
		TableColumn intColumn = columns.get(Detail.INT);
		TableColumn doubleColumn = columns.get(Detail.DOUBLE);
		intColumn.setWidth(150);
		intColumn.setPreferredWidth(150);
		doubleColumn.setWidth(200);
		doubleColumn.setPreferredWidth(200);

		// Save and restore
		tablePanel.store(preferences);
		tablePanel = new EntityTablePanel(tableModel);
		tablePanel.restore(preferences);

		// Verify restored widths
		columns = tablePanel.table().columns();
		assertEquals(150, columns.get(Detail.INT).getPreferredWidth());
		assertEquals(200, columns.get(Detail.DOUBLE).getPreferredWidth());
	}

	// Condition, filter and sort persistence is model-owned and covered by AbstractEntityTableModelTest.preferences()

	@Test
	void autoResizeMode() {
		SwingEntityTableModel tableModel = SwingEntityTableModel.of(testEntities, CONNECTION);
		EntityTablePanel tablePanel = new EntityTablePanel(tableModel);

		// Get initial value for comparison
		int initialMode = tablePanel.table().getAutoResizeMode();

		// Set a different auto-resize mode
		int newMode = initialMode == JTable.AUTO_RESIZE_LAST_COLUMN
						? JTable.AUTO_RESIZE_ALL_COLUMNS
						: JTable.AUTO_RESIZE_LAST_COLUMN;
		tablePanel.table().setAutoResizeMode(newMode);

		// Save and restore
		tablePanel.store(preferences);
		tablePanel = new EntityTablePanel(tableModel);

		// Verify it's back to default before applying
		assertEquals(initialMode, tablePanel.table().getAutoResizeMode());

		tablePanel.restore(preferences);

		// Verify restored auto-resize mode
		assertEquals(newMode, tablePanel.table().getAutoResizeMode());
	}

	@Test
	void exportDialogSize() {
		SwingEntityTableModel tableModel = SwingEntityTableModel.of(testEntities, CONNECTION);
		EntityTablePanel tablePanel = new EntityTablePanel(tableModel);
		tablePanel.exportDialogSize().set(new Dimension(800, 600));

		tablePanel.store(preferences);
		tablePanel = new EntityTablePanel(tableModel);
		assertNull(tablePanel.exportDialogSize().get());

		tablePanel.restore(preferences);
		assertEquals(new Dimension(800, 600), tablePanel.exportDialogSize().get());
	}

	@Test
	void emptyPreferences() {
		SwingEntityTableModel tableModel = SwingEntityTableModel.of(testEntities, CONNECTION);
		EntityTablePanel tablePanel = new EntityTablePanel(tableModel);
		FilterTableColumnModel<Attribute<?>> columns = tablePanel.table().columns();

		// Remember initial state
		boolean stringVisible = columns.visible(Detail.STRING).is();
		int intWidth = columns.get(Detail.INT).getPreferredWidth();

		// Apply empty preferences (nothing saved yet)
		tablePanel.restore(preferences);

		// Verify defaults are unchanged
		assertEquals(stringVisible, columns.visible(Detail.STRING).is());
		assertEquals(intWidth, columns.get(Detail.INT).getPreferredWidth());
	}

	@Test
	void preferencesForMissingColumn() {
		// Save preferences with current columns
		SwingEntityTableModel tableModel = SwingEntityTableModel.of(testEntities, CONNECTION);
		EntityTablePanel tablePanel = new EntityTablePanel(tableModel);
		FilterTableColumnModel<Attribute<?>> columns = tablePanel.table().columns();

		columns.get(Detail.INT).setWidth(175);
		tablePanel.store(preferences);

		// Manually inject a preference for a non-existent column
		String columnsKey = "columns";
		String currentJson = preferences.get(columnsKey, "{}");
		String modifiedJson = currentJson.replace("}", ",\"nonexistent\":{\"w\":100,\"i\":0}}");
		preferences.put(columnsKey, modifiedJson);

		// Apply preferences - should not throw, non-existent column preference is ignored
		EntityTablePanel newTablePanel = new EntityTablePanel(tableModel);
		assertDoesNotThrow(() -> newTablePanel.restore(preferences));

		// Verify valid preferences were still applied
		columns = newTablePanel.table().columns();
		assertEquals(175, columns.get(Detail.INT).getPreferredWidth());
	}

	@Test
	void newColumnNotHiddenByOldPreferences() {
		SwingEntityTableModel tableModel = SwingEntityTableModel.of(testEntities, CONNECTION);
		EntityTablePanel tablePanel = new EntityTablePanel(tableModel);
		FilterTableColumnModel<Attribute<?>> columns = tablePanel.table().columns();

		// Hide STRING column and save preferences
		columns.visible(Detail.STRING).set(false);
		tablePanel.store(preferences);

		// Remove STRING from saved preferences to simulate a "new" column
		// that wasn't in the preferences when they were saved
		String columnsKey = "columns";
		String currentJson = preferences.get(columnsKey, "{}");
		// Remove string entry from JSON
		String modifiedJson = currentJson.replaceAll(",?\"string\":\\{[^}]+\\}", "");
		// Clean up any leading comma after removal
		modifiedJson = modifiedJson.replace("{,", "{");
		preferences.put(columnsKey, modifiedJson);

		// Apply preferences - STRING should be visible since it's not in preferences
		tablePanel = new EntityTablePanel(tableModel);
		tablePanel.restore(preferences);

		columns = tablePanel.table().columns();
		// New columns (not in preferences) should remain visible
		assertTrue(columns.visible(Detail.STRING).is());
	}

	@Test
	void roundTrip() {
		// Comprehensive round-trip test
		SwingEntityTableModel tableModel = SwingEntityTableModel.of(testEntities, CONNECTION);
		EntityTablePanel tablePanel = new EntityTablePanel(tableModel);
		FilterTableColumnModel<Attribute<?>> columns = tablePanel.table().columns();

		// Configure everything
		columns.visible(Detail.STRING).set(false);
		columns.moveColumn(columns.indexOf(Detail.DOUBLE), 0);
		columns.get(Detail.INT).setWidth(155);
		columns.get(Detail.INT).setPreferredWidth(155);
		tablePanel.table().setAutoResizeMode(JTable.AUTO_RESIZE_OFF);

		// Save
		tablePanel.store(preferences);

		// Create fresh panel and restore
		tablePanel = new EntityTablePanel(tableModel);
		tablePanel.restore(preferences);

		// Verify everything
		columns = tablePanel.table().columns();
		assertFalse(columns.visible(Detail.STRING).is());
		assertEquals(0, columns.indexOf(Detail.DOUBLE));
		assertEquals(155, columns.get(Detail.INT).getPreferredWidth());
		assertEquals(JTable.AUTO_RESIZE_OFF, tablePanel.table().getAutoResizeMode());
	}

	@Test
	void exportConfigurationFilesCleared() throws IOException {
		// the export preferences were left as they were when there were none to store,
		// a list of configuration files the user had cleared coming back at the next start
		SwingEntityTableModel tableModel = SwingEntityTableModel.of(testEntities, CONNECTION);
		EntityTablePanel tablePanel = new EntityTablePanel(tableModel, config -> config.includeExport(true));
		EntityTableExportModel exportModel = tablePanel.exportModel();
		Path file = Files.createTempFile("export", ".json");
		try {
			exportModel.writeConfig(file.toFile());
			tablePanel.store(preferences);

			tablePanel = new EntityTablePanel(tableModel, config -> config.includeExport(true));
			tablePanel.restore(preferences);
			exportModel = tablePanel.exportModel();
			assertEquals(file.toFile(), exportModel.configurationFiles().selection().item().getOrThrow().file());

			exportModel.clearConfigurationFiles();
			tablePanel.store(preferences);

			tablePanel = new EntityTablePanel(tableModel, config -> config.includeExport(true));
			tablePanel.restore(preferences);
			assertTrue(tablePanel.exportModel().configurationFiles().selection().item().isNull());
		}
		finally {
			Files.deleteIfExists(file);
		}
	}

	private static List<Entity> initTestEntities(Entities entities) {
		List<Entity> testEntities = new ArrayList<>(5);
		String[] stringValues = new String[] {"a", "b", "c", "d", "e"};
		for (int i = 0; i < 5; i++) {
			testEntities.add(entities.entity(Detail.TYPE)
							.with(Detail.ID, (long) i + 1)
							.with(Detail.INT, i + 1)
							.with(Detail.STRING, stringValues[i])
							.build());
		}

		return testEntities;
	}
}
