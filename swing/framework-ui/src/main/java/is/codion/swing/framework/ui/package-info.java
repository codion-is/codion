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
 * Copyright (c) 2023 - 2026, Björn Darri Sigurðsson.
 */
/**
 * Package configuration values:
 * <ul>
 * <li>{@link is.codion.swing.framework.ui.EditorComponents#TEXT_FIELD_COLUMNS}
 * <li>{@link is.codion.swing.framework.ui.EditorComponents#PERSIST_TOGGLE}
 * <li>{@link is.codion.swing.framework.ui.EntityApplication#USER}
 * <li>{@link is.codion.swing.framework.ui.EntityApplication#SAVE_DEFAULT_USERNAME}
 * <li>{@link is.codion.swing.framework.ui.EntityApplication#STARTUP_DIALOG}
 * <li>{@link is.codion.swing.framework.ui.EntityApplication#CONNECTION_INFO_UPPER_CASE}
 * <li>{@link is.codion.swing.framework.ui.EntityApplicationPanel#HELP_URL}
 * <li>{@link is.codion.swing.framework.ui.EntityApplicationPanel#CONFIRM_EXIT}
 * <li>{@link is.codion.swing.framework.ui.EntityApplicationPanel#CACHE_ENTITY_PANELS}
 * <li>{@link is.codion.swing.framework.ui.EntityApplicationPanel#SYSTEM_EXIT}
 * <li>{@link is.codion.swing.framework.ui.EntityApplicationPanel#DISPLAY_SYSTEM_PROPERTIES}
 * <li>{@link is.codion.swing.framework.ui.EntityApplicationPanel#SQL_TRACING}
 * <li>{@link is.codion.swing.framework.ui.EntityEditPanel.Config#VALID_INDICATOR}
 * <li>{@link is.codion.swing.framework.ui.EntityEditPanel.Config#WARNING_INDICATOR}
 * <li>{@link is.codion.swing.framework.ui.EntityEditPanel.Config#MODIFIED_INDICATOR}
 * <li>{@link is.codion.swing.framework.ui.EntityEditPanel.Config#MODIFIED_WARNING}
 * <li>{@link is.codion.swing.framework.ui.EntityEditPanel.Config#MERGE_MODIFIED}
 * <li>{@link is.codion.swing.framework.ui.EntityEditPanel.Config#FOCUS_ACTIVATION}
 * <li>{@link is.codion.swing.framework.ui.EntityEditPanel.Config#CONFIRM_INSERT}
 * <li>{@link is.codion.swing.framework.ui.EntityEditPanel.Config#CONFIRM_UPDATE}
 * <li>{@link is.codion.swing.framework.ui.EntityEditPanel.Config#CONFIRM_DELETE}
 * <li>{@link is.codion.swing.framework.ui.EntityEditPanel.Config#INCLUDE_ENTITY_VIEWER}
 * <li>{@link is.codion.swing.framework.ui.EntityEditPanel.Config#INCLUDE_INSPECTOR}
 * <li>{@link is.codion.swing.framework.ui.EntityEditPanel.Config#TRANSFER_FOCUS_ON_ENTER}
 * <li>{@link is.codion.swing.framework.ui.EntityPanel.Config#KEYBOARD_NAVIGATION}
 * <li>{@link is.codion.swing.framework.ui.EntityPanel.Config#CLOSE_EDIT_DIALOG_ON_ESCAPE}
 * <li>{@link is.codion.swing.framework.ui.EntityPanel.Config#INCLUDE_TOGGLE_EDIT_PANEL_CONTROL}
 * <li>{@link is.codion.swing.framework.ui.EntityPanel.Config#TOOLBAR_CONTROLS}
 * <li>{@link is.codion.swing.framework.ui.EntityPanel.Config#CONTROL_PANEL_CONSTRAINTS}
 * <li>{@link is.codion.swing.framework.ui.EntityPanel.Config#CONTROL_TOOLBAR_CONSTRAINTS}
 * <li>{@link is.codion.swing.framework.ui.EntityPanel.Config#WINDOW_TYPE}
 * <li>{@link is.codion.swing.framework.ui.EntityPanel.Config#EDIT_PANEL_CONSTRAINTS}
 * <li>{@link is.codion.swing.framework.ui.EntityPanel.Config#INCLUDE_CONTROLS}
 * <li>{@link is.codion.swing.framework.ui.EntityPanel.Config#FOCUS_CYCLE_ROOT}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#EXCLUDE_HIDDEN_COLUMNS}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#CONDITION_VIEW}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#CONDITION_INDICATOR}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#FILTER_VIEW}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#SUMMARY_PANEL_VISIBLE}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#INCLUDE_POPUP_MENU}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#INCLUDE_ENTITY_VIEWER}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#INCLUDE_INSPECTOR}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#INCLUDE_CLEAR_CONTROL}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#INCLUDE_EXPORT}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#INCLUDE_LIMIT_MENU}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#REFRESH_BUTTON_VISIBLE}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#COLUMN_SELECTION}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#AUTO_RESIZE_MODE_SELECTION}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#EDIT_ATTRIBUTE_SELECTION}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#INCLUDE_CONDITIONS}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#INCLUDE_FILTERS}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#INCLUDE_SUMMARIES}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#REFRESH_PROGRESS_BAR}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#REFRESH_PROGRESS_BAR_DELAY}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#POPUP_MENU_LAYOUT}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#TOOLBAR_LAYOUT}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#CONFIRM_DELETE}
 * <li>{@link is.codion.swing.framework.ui.EntityTablePanel.Config#CONFIRM_UPDATE}
 * <li>{@link is.codion.swing.framework.ui.ReferentialIntegrityErrorHandling#HANDLING}
 * <li>{@link is.codion.swing.framework.ui.TabbedApplicationLayout#TAB_PLACEMENT}
 * <li>{@link is.codion.swing.framework.ui.TabbedDetailLayout#INCLUDE_CONTROLS}
 * </ul>
 */
@org.jspecify.annotations.NullMarked
package is.codion.swing.framework.ui;