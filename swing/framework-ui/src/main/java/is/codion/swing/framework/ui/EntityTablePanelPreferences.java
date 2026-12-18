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
 * Copyright (c) 2025 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.framework.ui;

import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.swing.common.ui.component.table.FilterTableColumn;
import is.codion.swing.common.ui.component.table.FilterTableColumnModel;
import is.codion.swing.framework.ui.EntityTableExportPanel.ExportPreferences;

import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.prefs.Preferences;

import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toList;

final class EntityTablePanelPreferences {

	private static final Logger LOG = LoggerFactory.getLogger(EntityTablePanelPreferences.class);

	private static final String AUTO_RESIZE_MODE = "auto-resize-mode";
	private static final String EXPORT_DIALOG_SIZE = "export-dialog-size";
	private static final String EMPTY_JSON_OBJECT = "{}";

	private static final String SETTINGS_KEY = "settings";
	private static final String EXPORT_KEY = "export";

	private static final String COLUMNS_KEY = "columns";
	private static final String WIDTH_KEY = "w";
	private static final String HEIGHT_KEY = "h";
	private static final String INDEX_KEY = "i";

	private EntityTablePanelPreferences() {}

	/**
	 * Stores all preferences for the given table panel to the given Preferences node.
	 * Uses JSONObject internally to store preferences as JSON strings.
	 * @param preferences the preferences node to store to
	 * @param tablePanel the table panel
	 */
	static void store(Preferences preferences, EntityTablePanel tablePanel) {
		requireNonNull(preferences);
		requireNonNull(tablePanel);
		try {
			preferences.put(SETTINGS_KEY, createSettingsPreferences(tablePanel).toString());
		}
		catch (Exception e) {
			LOG.error("Error while storing table settings preferences", e);
		}
		try {
			preferences.put(COLUMNS_KEY, createColumnPreferences(tablePanel.table().columns()).toString());
		}
		catch (Exception e) {
			LOG.error("Error while storing column preferences", e);
		}
		EntityTableExportModel exportModel = tablePanel.exportModel();
		if (exportModel != null) {
			try {
				String exportPreferences = new ExportPreferences(exportModel).preferences().toString();
				if (EMPTY_JSON_OBJECT.equals(exportPreferences)) {
					// none to store, the ones stored before no longer apply
					preferences.remove(EXPORT_KEY);
				}
				else {
					preferences.put(EXPORT_KEY, exportPreferences);
				}
			}
			catch (Exception e) {
				LOG.error("Error while storing export preferences", e);
			}
		}
	}

	/**
	 * Applies preferences from a Preferences node to the given table panel.
	 * Reads JSON strings from the node and applies using JSONObject internally.
	 * @param preferences the preferences node to read from
	 * @param tablePanel the table panel
	 */
	static void restore(Preferences preferences, EntityTablePanel tablePanel) {
		requireNonNull(preferences);
		requireNonNull(tablePanel);
		try {
			restoreSettingsPreferences(new JSONObject(preferences.get(SETTINGS_KEY, EMPTY_JSON_OBJECT)), tablePanel);
		}
		catch (Exception e) {
			LOG.error("Error while restoring table settings preferences", e);
		}
		try {
			JSONObject columnPrefs = new JSONObject(preferences.get(COLUMNS_KEY, EMPTY_JSON_OBJECT));
			if (!columnPrefs.isEmpty()) {
				restoreColumnPreferences(columnPrefs, tablePanel);
			}
		}
		catch (Exception e) {
			LOG.error("Error while restoring column preferences", e);
		}
		EntityTableExportModel exportModel = tablePanel.exportModel();
		if (exportModel != null) {
			try {
				String exportJson = preferences.get(EXPORT_KEY, EMPTY_JSON_OBJECT);
				if (!EMPTY_JSON_OBJECT.equals(exportJson)) {
					new ExportPreferences(exportJson).restore(exportModel);
				}
			}
			catch (Exception e) {
				LOG.error("Error while restoring export preferences", e);
			}
		}
	}

	private static JSONObject createColumnPreferences(FilterTableColumnModel<Attribute<?>> columns) {
		JSONObject columnPreferences = new JSONObject();
		for (FilterTableColumn<Attribute<?>> column : columns.all()) {
			Attribute<?> attribute = column.identifier();
			int index = columns.visible(attribute).is() ? columns.indexOf(attribute) : -1;
			JSONObject columnJson = new JSONObject();
			columnJson.put(WIDTH_KEY, column.getWidth());
			columnJson.put(INDEX_KEY, index);
			columnPreferences.put(attribute.name(), columnJson);
		}

		return columnPreferences;
	}

	private static JSONObject createSettingsPreferences(EntityTablePanel tablePanel) {
		JSONObject json = new JSONObject();
		json.put(AUTO_RESIZE_MODE, tablePanel.table().getAutoResizeMode());
		Dimension exportDialogSize = tablePanel.exportDialogSize().get();
		if (exportDialogSize != null) {
			json.put(EXPORT_DIALOG_SIZE, new JSONObject()
							.put(WIDTH_KEY, exportDialogSize.width)
							.put(HEIGHT_KEY, exportDialogSize.height));
		}

		return json;
	}

	private static void restoreSettingsPreferences(JSONObject settingsPreferences, EntityTablePanel tablePanel) {
		if (settingsPreferences.has(AUTO_RESIZE_MODE)) {
			tablePanel.table().setAutoResizeMode(settingsPreferences.getInt(AUTO_RESIZE_MODE));
		}
		if (settingsPreferences.has(EXPORT_DIALOG_SIZE)) {
			JSONObject exportDialogSize = settingsPreferences.getJSONObject(EXPORT_DIALOG_SIZE);
			tablePanel.exportDialogSize().set(new Dimension(exportDialogSize.getInt(WIDTH_KEY), exportDialogSize.getInt(HEIGHT_KEY)));
		}
	}

	private static void restoreColumnPreferences(JSONObject columnPreferences, EntityTablePanel tablePanel) {
		FilterTableColumnModel<Attribute<?>> columns = tablePanel.table().columns();
		List<Attribute<?>> arrangement = tablePanel.columnArrangement();
		List<Attribute<?>> attributesWithoutPreferences = new ArrayList<>();
		List<AttributeIndex> attributesWithPreferences = new ArrayList<>();
		for (Attribute<?> attribute : columns.identifiers()) {
			if (columnPreferences.has(attribute.name())) {
				JSONObject json = columnPreferences.getJSONObject(attribute.name());
				int width = json.optInt(WIDTH_KEY, -1);
				int index = json.optInt(INDEX_KEY, -1);
				if (width > 0) {
					FilterTableColumn<Attribute<?>> column = columns.get(attribute);
					column.setPreferredWidth(width);
					column.setWidth(width);
				}
				if (index >= 0) {
					attributesWithPreferences.add(new AttributeIndex(attribute, index));
				}
			}
			else if (arrangement.contains(attribute)) {
				//new since the preferences were stored, shown first so that the user notices it, unless arranged hidden
				attributesWithoutPreferences.add(attribute);
			}
		}
		List<Attribute<?>> visibleAttributes = attributesWithPreferences.stream()
						.sorted(Comparator.comparingInt(AttributeIndex::index))
						.map(AttributeIndex::attribute)
						.collect(toList());
		visibleAttributes.addAll(0, attributesWithoutPreferences);
		columns.visible().set(visibleAttributes);
	}

	private static final class AttributeIndex {

		private final Attribute<?> attribute;
		private final int index;

		private AttributeIndex(Attribute<?> attribute, int index) {
			this.attribute = attribute;
			this.index = index;
		}

		private Attribute<?> attribute() {
			return attribute;
		}

		private int index() {
			return index;
		}
	}
}
