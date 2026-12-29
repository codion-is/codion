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
package is.codion.swing.framework.ui;

import is.codion.common.db.exception.ReferentialIntegrityException;
import is.codion.common.i18n.Messages;
import is.codion.common.model.condition.ConditionModel;
import is.codion.common.model.selection.MultiSelection;
import is.codion.common.model.summary.SummaryModel.SummaryValues;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.reactive.value.ValueSet;
import is.codion.common.utilities.Text;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.common.utilities.resource.MessageBundle;
import is.codion.framework.db.EntityQueries;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.AttributeDefinition;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ValueAttributeDefinition;
import is.codion.framework.domain.entity.exception.UncheckedEntityValidationException;
import is.codion.framework.i18n.FrameworkMessages;
import is.codion.framework.model.EntityConditions;
import is.codion.framework.model.EntityEditModel;
import is.codion.framework.model.EntityEditor.EditorTask.Result;
import is.codion.framework.model.EntityPersistence;
import is.codion.framework.model.EntityTableModel;
import is.codion.swing.common.model.action.DelayedAction;
import is.codion.swing.common.model.component.table.SwingFilterTableModel;
import is.codion.swing.common.ui.Utilities;
import is.codion.swing.common.ui.ancestor.Ancestor;
import is.codion.swing.common.ui.component.Components;
import is.codion.swing.common.ui.component.combobox.ComboBoxBuilder;
import is.codion.swing.common.ui.component.multi.MultiInput;
import is.codion.swing.common.ui.component.table.ColumnConditionPanel;
import is.codion.swing.common.ui.component.table.ConditionPanel;
import is.codion.swing.common.ui.component.table.ConditionPanel.ConditionView;
import is.codion.swing.common.ui.component.table.FilterTable;
import is.codion.swing.common.ui.component.table.FilterTable.Filters;
import is.codion.swing.common.ui.component.table.FilterTableCellEditor;
import is.codion.swing.common.ui.component.table.FilterTableCellRenderer;
import is.codion.swing.common.ui.component.table.FilterTableColumn;
import is.codion.swing.common.ui.component.table.FilterTableColumnComponentPanel;
import is.codion.swing.common.ui.component.table.FilterTableConditionPanel;
import is.codion.swing.common.ui.component.table.FilterTableHeaderRenderer;
import is.codion.swing.common.ui.component.table.TableConditionPanel;
import is.codion.swing.common.ui.component.text.TemporalField;
import is.codion.swing.common.ui.control.CommandControl;
import is.codion.swing.common.ui.control.Control;
import is.codion.swing.common.ui.control.ControlKey;
import is.codion.swing.common.ui.control.ControlMap;
import is.codion.swing.common.ui.control.Controls;
import is.codion.swing.common.ui.control.Controls.ControlsKey;
import is.codion.swing.common.ui.control.ControlsBuilder;
import is.codion.swing.common.ui.control.ToggleControl;
import is.codion.swing.common.ui.dialog.Dialogs;
import is.codion.swing.common.ui.key.KeyEvents;
import is.codion.swing.framework.model.SwingEntityTableModel;
import is.codion.swing.framework.ui.EntityEditPanel.Confirmer;
import is.codion.swing.framework.ui.EntityTableCellRenderers.ConditionIndicator;
import is.codion.swing.framework.ui.component.EditComponent;
import is.codion.swing.framework.ui.icon.FrameworkIcons;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.Action;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.Format;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.prefs.Preferences;

import static is.codion.common.reactive.value.ValueSet.valueSet;
import static is.codion.common.utilities.Configuration.*;
import static is.codion.common.utilities.resource.MessageBundle.messageBundle;
import static is.codion.swing.common.model.action.DelayedAction.delayedAction;
import static is.codion.swing.common.ui.Utilities.updateComponentTreeUI;
import static is.codion.swing.common.ui.component.Components.*;
import static is.codion.swing.common.ui.component.table.ColumnSummaryPanel.columnSummaryPanel;
import static is.codion.swing.common.ui.component.table.ConditionPanel.ConditionView.*;
import static is.codion.swing.common.ui.component.table.FilterTableColumnComponentPanel.filterTableColumnComponentPanel;
import static is.codion.swing.common.ui.control.Control.command;
import static is.codion.swing.common.ui.key.KeyEvents.MENU_SHORTCUT_MASK;
import static is.codion.swing.common.ui.key.KeyEvents.keyStroke;
import static is.codion.swing.framework.ui.EntityDialogs.*;
import static is.codion.swing.framework.ui.EntityTablePanel.ControlKeys.*;
import static is.codion.swing.framework.ui.ReferentialIntegrityErrorHandling.HANDLING;
import static is.codion.swing.framework.ui.component.EditComponent.editComponent;
import static java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager;
import static java.awt.event.InputEvent.ALT_DOWN_MASK;
import static java.awt.event.KeyEvent.*;
import static java.util.Arrays.asList;
import static java.util.Objects.requireNonNull;
import static java.util.ResourceBundle.getBundle;
import static java.util.stream.Collectors.toList;
import static javax.swing.JOptionPane.showMessageDialog;
import static javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER;
import static javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER;
import static javax.swing.SwingUtilities.isLeftMouseButton;

/**
 * The EntityTablePanel is a UI class based on the EntityTableModel class.
 * It consists of a JTable as well as filtering/searching and summary panels.
 * The default layout is as follows
 * <pre>
 *  ____________________________________________________
 * |                conditionPanel                      |
 * |____________________________________________________|
 * |                                                    |
 * |                                                    |
 * |                                                    |
 * |                                                    |
 * |                entityTable (FilterTable)           |
 * |                                                    |
 * |                                                    |
 * |                                                    |
 * |                                                    |
 * |____________________________________________________|
 * |                summaryPanel                        |
 * |____________________________________________________|
 * |                southPanel                          |
 * |____________________________________________________|
 * </pre>
 * The condition and summary panels can be hidden
 * Note that {@link #initialize()} must be called to initialize this panel before displaying it.
 * @see EntityTableModel
 */
public class EntityTablePanel extends JPanel {

	private static final Logger LOG = LoggerFactory.getLogger(EntityTablePanel.class);

	private static final MessageBundle MESSAGES =
					messageBundle(EntityTablePanel.class, getBundle(EntityTablePanel.class.getName()));
	private static final MessageBundle EDIT_PANEL_MESSAGES =
					messageBundle(EntityEditPanel.class, getBundle(EntityEditPanel.class.getName()));
	private static final FrameworkIcons ICONS = FrameworkIcons.instance();
	private static final Set<ControlKey<?>> TABLE_CONTROL_KEYS = new HashSet<>(asList(
					ADD, EDIT, EDIT_ATTRIBUTE, DELETE, DECREMENT_SELECTION, INCREMENT_SELECTION, INSPECT_QUERY,
					VIEW_ENTITY, POPUP_MENU, CLEAR_SELECTION, COPY_CELL, COPY_COLUMN, COPY_ROWS, VIEW_DEPENDENCIES));

	/**
	 * The Controls available in a {@link EntityTablePanel}
	 * <p>A control given a key stroke is available while the table panel, or a component within it, has the focus,
	 * apart from the ones acting on the table, available while the table has the focus:
	 * {@link #ADD}, {@link #EDIT}, {@link #EDIT_ATTRIBUTE}, {@link #DELETE}, {@link #DECREMENT_SELECTION},
	 * {@link #INCREMENT_SELECTION}, {@link #INSPECT_QUERY}, {@link #VIEW_ENTITY}, {@link #POPUP_MENU},
	 * {@link #CLEAR_SELECTION}, {@link #COPY_CELL}, {@link #COPY_COLUMN}, {@link #COPY_ROWS} and {@link #VIEW_DEPENDENCIES}.
	 * Two controls available in the same place can not have the same key stroke, the panel throwing an
	 * {@link IllegalStateException} when initialized.
	 * <p>Note: CTRL in key stroke descriptions represents the platform menu shortcut key (CTRL on Windows/Linux, ⌘ on macOS).
	 */
	public static final class ControlKeys {

		/**
		 * Add a new entity instance.<br>
		 * Default key stroke: INSERT
		 * @see EntityTablePanel#EntityTablePanel(SwingEntityTableModel, EntityEditPanel)
		 * @see EntityTablePanel#EntityTablePanel(SwingEntityTableModel, EntityEditPanel, Consumer)
		 */
		public static final ControlKey<CommandControl> ADD = CommandControl.key("add", keyStroke(VK_INSERT));
		/**
		 * Edit the selected entity instance.<br>
		 * Default key stroke: CTRL-INSERT
		 * @see EntityTablePanel#EntityTablePanel(SwingEntityTableModel, EntityEditPanel)
		 * @see EntityTablePanel#EntityTablePanel(SwingEntityTableModel, EntityEditPanel, Consumer)
		 */
		public static final ControlKey<CommandControl> EDIT = CommandControl.key("edit", keyStroke(VK_INSERT, MENU_SHORTCUT_MASK));
		/**
		 * Select and edit a single attribute value for the selected entity instances.<br>
		 * Default key stroke: SHIFT-INSERT
		 * @see Config#editAttributeSelection(SelectionView)
		 */
		public static final ControlKey<CommandControl> EDIT_ATTRIBUTE = CommandControl.key("editAttribute", keyStroke(VK_INSERT, SHIFT_DOWN_MASK));
		/**
		 * Requests focus for the table.<br>
		 * Default key stroke: CTRL-T
		 */
		public static final ControlKey<CommandControl> FOCUS_TABLE = CommandControl.key("focusTable", keyStroke(VK_T, MENU_SHORTCUT_MASK));
		/**
		 * Toggles the condition panel between the hidden, simple and advanced views.<br>
		 * Default key stroke: CTRL-ALT-S
		 * @see TableConditionPanel#view()
		 */
		public static final ControlKey<CommandControl> TOGGLE_CONDITION_VIEW = CommandControl.key("toggleConditionView", keyStroke(VK_S, MENU_SHORTCUT_MASK | ALT_DOWN_MASK));
		/**
		 * Displays a dialog for selecting a column condition panel.<br>
		 * Default key stroke: CTRL-S
		 */
		public static final ControlKey<CommandControl> SELECT_CONDITION = CommandControl.key("selectCondition", keyStroke(VK_S, MENU_SHORTCUT_MASK));
		/**
		 * Toggles the filter panel between the hidden, simple and advanced views.<br>
		 * Default key stroke: CTRL-ALT-F
		 * @see TableConditionPanel#view()
		 */
		public static final ControlKey<CommandControl> TOGGLE_FILTER_VIEW = CommandControl.key("toggleFilterView", keyStroke(VK_F, MENU_SHORTCUT_MASK | ALT_DOWN_MASK));
		/**
		 * Displays a dialog for selecting a column filter panel.<br>
		 * Default key stroke: CTRL-SHIFT-F
		 */
		public static final ControlKey<CommandControl> SELECT_FILTER = CommandControl.key("selectFilter", keyStroke(VK_F, MENU_SHORTCUT_MASK | SHIFT_DOWN_MASK));
		/**
		 * Decrements the selected indexes, moving the selection up.<br>
		 * Default key stroke: CTRL-SHIFT-UP
		 * @see MultiSelection.Indexes#decrement()
		 */
		public static final ControlKey<CommandControl> DECREMENT_SELECTION = CommandControl.key("decrementSelection", keyStroke(VK_UP, MENU_SHORTCUT_MASK | SHIFT_DOWN_MASK));
		/**
		 * Increments the selected indexes, moving the selection down.<br>
		 * Default key stroke: CTRL-SHIFT-DOWN
		 * @see MultiSelection.Indexes#increment()
		 */
		public static final ControlKey<CommandControl> INCREMENT_SELECTION = CommandControl.key("incrementSelection", keyStroke(VK_DOWN, MENU_SHORTCUT_MASK | SHIFT_DOWN_MASK));
		/**
		 * The main print action<br>
		 * Default key stroke: CTRL-P
		 */
		public static final ControlKey<CommandControl> PRINT = CommandControl.key("print", keyStroke(VK_P, MENU_SHORTCUT_MASK));
		/**
		 * Triggers the {@link ControlKeys#DELETE} control.<br>
		 * Default key stroke: DELETE
		 */
		public static final ControlKey<CommandControl> DELETE = CommandControl.key("delete", keyStroke(VK_DELETE));
		/**
		 * Displays the table popup menu, if one is available.<br>
		 * Default key stroke: CTRL-G
		 */
		public static final ControlKey<CommandControl> POPUP_MENU = CommandControl.key("popupMenu", keyStroke(VK_G, MENU_SHORTCUT_MASK));
		/**
		 * Displays the query inspector, if one is available.<br>
		 * Default key stroke: CTRL-ALT-Q
		 */
		public static final ControlKey<CommandControl> INSPECT_QUERY = CommandControl.key("inspectQuery", keyStroke(VK_Q, MENU_SHORTCUT_MASK | ALT_DOWN_MASK));
		/**
		 * Displays the entity viewer, if one is available.<br>
		 * Default key stroke: CTRL-ALT-V
		 * @see Config#INCLUDE_ENTITY_VIEWER
		 */
		public static final ControlKey<CommandControl> VIEW_ENTITY = CommandControl.key("viewEntity", keyStroke(VK_V, MENU_SHORTCUT_MASK | ALT_DOWN_MASK));
		/**
		 * A {@link Controls} instance containing controls for printing.
		 */
		public static final ControlKey<Controls> PRINT_CONTROLS = Controls.key("printControls");
		/**
		 * A {@link Controls} instance containing any additional popup menu controls.
		 * @see #addPopupMenuControls(Controls)
		 */
		public static final ControlKey<Controls> ADDITIONAL_POPUP_MENU_CONTROLS = Controls.key("additionalPopupMenuControls");
		/**
		 * A {@link Controls} instance containing any additional toolbar controls.
		 * @see #addToolBarControls(Controls)
		 */
		public static final ControlKey<Controls> ADDITIONAL_TOOLBAR_CONTROLS = Controls.key("additionalToolBarControls");
		/**
		 * A {@link Control} for viewing the dependencies of the selected entities.
		 */
		public static final ControlKey<CommandControl> VIEW_DEPENDENCIES = CommandControl.key("viewDependencies");
		/**
		 * A {@link Controls} instance containing edit controls for all editable attributes.
		 * @see Config#editAttributeSelection(SelectionView)
		 */
		public static final ControlKey<Controls> EDIT_ATTRIBUTE_CONTROLS = Controls.key("editAttributeControls");
		/**
		 * A {@link Control} for displaying a dialog for selecting the visible table columns.
		 * <p>Available with {@link SelectionView#DIALOG} column selection.
		 * @see Config#columnSelection(SelectionView)
		 */
		public static final ControlKey<CommandControl> SELECT_COLUMNS = CommandControl.key("selectColumns");
		/**
		 * A {@link Controls} instance containing a {@link ToggleControl} for each columns' visibility.
		 * <p>Available with {@link SelectionView#MENU} column selection.
		 * @see Config#columnSelection(SelectionView)
		 */
		public static final ControlKey<Controls> TOGGLE_COLUMN_CONTROLS = Controls.key("toggleColumnControls");
		/**
		 * A {@link Control} for resetting the columns to the arrangement the panel came with, the columns visible and
		 * their order as they were at the first of {@link EntityTablePanel#restore(Preferences)} and {@link EntityTablePanel#initialize()}.
		 */
		public static final ControlKey<CommandControl> RESET_COLUMNS = CommandControl.key("resetColumns");
		/**
		 * A {@link Control} for displaying a dialog for configuring the column auto-resize-mode.
		 * <p>Available with {@link SelectionView#DIALOG} auto-resize-mode selection.
		 * @see JTable#setAutoResizeMode(int)
		 * @see Config#autoResizeModeSelection(SelectionView)
		 */
		public static final ControlKey<CommandControl> SELECT_AUTO_RESIZE_MODE = CommandControl.key("selectAutoResizeMode");
		/**
		 * A {@link Controls} instance containing a {@link ToggleControl} for each auto-resize-mode.
		 * <p>Available with {@link SelectionView#MENU} auto-resize-mode selection.
		 * @see JTable#setAutoResizeMode(int)
		 * @see Config#autoResizeModeSelection(SelectionView)
		 */
		public static final ControlKey<Controls> TOGGLE_AUTO_RESIZE_MODE_CONTROLS = Controls.key("toggleAutoResizeModeControls");
		/**
		 * A {@link Control} for toggling between single and multi selection mode.
		 */
		public static final ControlKey<ToggleControl> SINGLE_SELECTION = ToggleControl.key("singleSelection");
		/**
		 * A {@link Control} for clearing the data from the table.
		 * @see SwingFilterTableModel.Items#clear()
		 */
		public static final ControlKey<CommandControl> CLEAR = CommandControl.key("clear");
		/**
		 * A {@link Control} for refreshing the table items.<br>
		 * Default key stroke: ALT-R
		 */
		public static final ControlKey<CommandControl> REFRESH = CommandControl.key("refresh", keyStroke(VK_R, ALT_DOWN_MASK));
		/**
		 * A {@link ToggleControl} for showing/hiding the summary panel.
		 */
		public static final ControlKey<ToggleControl> TOGGLE_SUMMARIES = ToggleControl.key("toggleSummaries");
		/**
		 * A {@link Controls} instance containing the condition panel controls.
		 */
		public static final ControlKey<Controls> CONDITION_CONTROLS = Controls.key("conditionControls");
		/**
		 * A {@link Controls} instance containing the filter panel controls.
		 */
		public static final ControlKey<Controls> FILTER_CONTROLS = Controls.key("filterControls");
		/**
		 * A {@link Control} for clearing the table selection.
		 */
		public static final ControlKey<CommandControl> CLEAR_SELECTION = CommandControl.key("clearSelection");
		/**
		 * A {@link Control} for copying the selected cell data.<br>
		 * Default key stroke: CTRL-ALT-C
		 * <p>Replaces {@link FilterTable.ControlKeys#COPY_CELL}, which has no key stroke in a table panel.
		 */
		public static final ControlKey<CommandControl> COPY_CELL = CommandControl.key("copyCell", keyStroke(VK_C, MENU_SHORTCUT_MASK | ALT_DOWN_MASK));
		/**
		 * A {@link Control} for copying the selected column data.<br>
		 * Default key stroke: CTRL-ALT-SHIFT-C
		 * <p>Replaces {@link FilterTable.ControlKeys#COPY_COLUMN}, which has no key stroke in a table panel.
		 */
		public static final ControlKey<CommandControl> COPY_COLUMN = CommandControl.key("copyColumn", keyStroke(VK_C, MENU_SHORTCUT_MASK | ALT_DOWN_MASK | SHIFT_DOWN_MASK));
		/**
		 * A {@link Control} for copying the table rows with header.
		 */
		public static final ControlKey<CommandControl> COPY_ROWS = CommandControl.key("copyRows");
		/**
		 * A {@link Control} for exporting the table data.
		 */
		public static final ControlKey<CommandControl> EXPORT = CommandControl.key("export");
		/**
		 * A {@link Controls} instance containing controls for copying either cell or table data.
		 * <ul>
		 * <li>{@link ControlKeys#COPY_CELL ControlKeys#COPY_CELL}
		 * <li>{@link ControlKeys#COPY_COLUMN ControlKeys#COPY_COLUMN}
		 * <li>{@link ControlKeys#COPY_ROWS ControlKeys#COPY_ROWS}
		 * </ul>
		 * @see #COPY_CELL
		 * @see #COPY_COLUMN
		 * @see #COPY_ROWS
		 */
		public static final ControlsKey COPY_CONTROLS = Controls.key("copyControls", Controls.layout(asList(COPY_CELL, COPY_COLUMN, COPY_ROWS)));
		/**
		 * A {@link Controls} instance containing controls for configuring columns.
		 * <ul>
		 * <li>{@link ControlKeys#SELECT_COLUMNS ControlKeys#SELECT_COLUMNS} or {@link ControlKeys#TOGGLE_COLUMN_CONTROLS ControlKeys#TOGGLE_COLUMN_CONTROLS}
		 * <li>{@link ControlKeys#RESET_COLUMNS ControlKeys#RESET_COLUMNS}
		 * <li>{@link ControlKeys#SELECT_AUTO_RESIZE_MODE ControlKeys#SELECT_AUTO_RESIZE_MODE} or {@link ControlKeys#TOGGLE_AUTO_RESIZE_MODE_CONTROLS ControlKeys#TOGGLE_AUTO_RESIZE_MODE_CONTROLS}
		 * </ul>
		 * @see #SELECT_COLUMNS
		 * @see #TOGGLE_COLUMN_CONTROLS
		 * @see #RESET_COLUMNS
		 * @see #SELECT_AUTO_RESIZE_MODE
		 * @see #TOGGLE_AUTO_RESIZE_MODE_CONTROLS
		 */
		public static final ControlsKey COLUMN_CONTROLS = Controls.key("columnControls", Controls.layout(asList(SELECT_COLUMNS, TOGGLE_COLUMN_CONTROLS, RESET_COLUMNS, SELECT_AUTO_RESIZE_MODE, TOGGLE_AUTO_RESIZE_MODE_CONTROLS)));
		/**
		 * Requests focus for the table search field, if one is available.<br>
		 * Default key stroke: CTRL-F
		 * <p>Replaces {@link FilterTable.ControlKeys#FOCUS_SEARCH_FIELD}, which has no key stroke in a table panel.
		 */
		public static final ControlKey<CommandControl> FOCUS_SEARCH_FIELD = CommandControl.key("focusSearchField", keyStroke(VK_F, MENU_SHORTCUT_MASK));

		private ControlKeys() {}
	}

	/**
	 * Specifies the refresh button visibility.
	 */
	public enum RefreshButtonVisible {
		/**
		 * Refresh button should always be visible
		 */
		ALWAYS,
		/**
		 * Refresh button should only be visible when the table condition panel is visible
		 */
		WHEN_CONDITION_PANEL_IS_VISIBLE
	}

	/**
	 * Specifies how a selection is presented.
	 */
	public enum SelectionView {
		/**
		 * Display a dialog.
		 */
		DIALOG,
		/**
		 * Display a menu.
		 */
		MENU
	}

	private static final Consumer<Config> NO_CONFIGURATION = c -> {};

	private final State summaryPanelVisibleState = State.state(Config.SUMMARY_PANEL_VISIBLE.getOrThrow());

	private final FilterTable<Entity, Attribute<?>> table;
	private final JScrollPane tableScrollPane = new JScrollPane();
	private final TablePanel tablePanel = new TablePanel();
	private final @Nullable EntityEditPanel editPanel;
	private final @Nullable TableConditionPanel<Attribute<?>> tableConditionPanel;
	private final Controls.Layout popupMenuLayout;
	private final Controls.Layout toolBarLayout;
	private final SwingEntityTableModel model;
	private final @Nullable EntityTableExportModel exportModel;
	private final Control conditionRefreshControl;
	private final JToolBar refreshButtonToolBar;
	private final List<Controls> additionalPopupControls = new ArrayList<>();
	private final List<Controls> additionalToolBarControls = new ArrayList<>();
	private final State tableFocused = State.state();

	private final Map<EntityType, Preferences> dependencyPanelPreferences = new HashMap<>();
	private final AtomicReference<Dimension> dependenciesDialogSize = new AtomicReference<>();
	private final AtomicReference<Dimension> exportDialogSize = new AtomicReference<>();

	private @Nullable EntityTableExportPanel exportPanel;
	private @Nullable JScrollPane conditionPanelScrollPane;
	private @Nullable JScrollPane filterPanelScrollPane;
	private @Nullable StatusPanel statusPanel;
	private @Nullable FilterTableColumnComponentPanel<Attribute<?>> summaryPanel;
	private @Nullable JScrollPane summaryPanelScrollPane;
	private @Nullable SelectQueryInspector queryInspector;

	final Config configuration;

	private boolean initialized = false;
	private boolean initializing = false;
	//see columnArrangement()
	private @Nullable List<Attribute<?>> columnArrangement;

	/**
	 * Instantiates a new EntityTablePanel instance
	 * @param model the SwingEntityTableModel instance
	 */
	public EntityTablePanel(SwingEntityTableModel model) {
		this(model, NO_CONFIGURATION);
	}

	/**
	 * Instantiates a new EntityTablePanel instance
	 * @param model the SwingEntityTableModel instance
	 * @param config provides access to the table panel configuration
	 */
	public EntityTablePanel(SwingEntityTableModel model, Consumer<Config> config) {
		this(model, config, null);
	}

	/**
	 * Instantiates a new EntityTablePanel instance
	 * @param model the SwingEntityTableModel instance
	 * @param editPanel the edit panel
	 */
	public EntityTablePanel(SwingEntityTableModel model, EntityEditPanel editPanel) {
		this(model, editPanel, NO_CONFIGURATION);
	}

	/**
	 * Instantiates a new EntityTablePanel instance
	 * @param model the SwingEntityTableModel instance
	 * @param editPanel the edit panel
	 * @param config provides access to the table panel configuration
	 */
	public EntityTablePanel(SwingEntityTableModel model, EntityEditPanel editPanel, Consumer<Config> config) {
		this(model, config, requireNonNull(editPanel));
	}

	private EntityTablePanel(SwingEntityTableModel model, Consumer<Config> config, @Nullable EntityEditPanel editPanel) {
		this.model = requireNonNull(model);
		this.editPanel = validateEditModel(editPanel);
		this.conditionRefreshControl = createConditionRefreshControl();
		this.configuration = configure(config);
		this.table = configuration.buildTable();
		this.tableConditionPanel = createTableConditionPanel();
		this.refreshButtonToolBar = createRefreshButtonToolBar();
		this.popupMenuLayout = createPopupMenuLayout();
		this.toolBarLayout = createToolBarLayout();
		this.exportModel = configuration.includeExport ?
						new EntityTableExportModel(model, () -> table.columns().visible().get()) : null;
		initializeConditionsAndFilters();
		createControls();
		configureExcludedColumns();
	}

	@Override
	public void updateUI() {
		super.updateUI();
		Utilities.updateUI(conditionPanelScrollPane, filterPanelScrollPane, tableConditionPanel, editPanel, queryInspector, exportPanel);
	}

	/**
	 * @return the table
	 * @throws IllegalStateException in case this method is called during configuration
	 */
	public final FilterTable<Entity, Attribute<?>> table() {
		if (table == null) {
			throw new IllegalStateException("The table is not available until configuration has finished");
		}

		return table;
	}

	/**
	 * @return the SwingEntityTableModel used by this EntityTablePanel
	 */
	public final SwingEntityTableModel model() {
		return model;
	}

	/**
	 * @return the condition panel
	 * @throws IllegalStateException in case a condition panel is not available
	 * @see Config#includeConditions(boolean)
	 */
	public final TableConditionPanel<Attribute<?>> conditions() {
		if (tableConditionPanel == null) {
			throw new IllegalStateException("No condition panel is available");
		}

		return tableConditionPanel;
	}

	/**
	 * @return true if a condition panel is available
	 * @see #conditions()
	 * @see Config#includeConditions(boolean)
	 */
	public final boolean containsConditions() {
		return tableConditionPanel != null;
	}

	/**
	 * @return the {@link State} controlling whether the summary panel is visible
	 */
	public final State summaryPanelVisible() {
		return summaryPanelVisibleState;
	}

	/**
	 * @param additionalPopupMenuControls a set of controls to add to the table popup menu
	 * @throws IllegalStateException in case this panel has already been initialized
	 */
	public final void addPopupMenuControls(Controls additionalPopupMenuControls) {
		throwIfInitialized();
		this.additionalPopupControls.add(requireNonNull(additionalPopupMenuControls));
	}

	/**
	 * @param additionalToolBarControls a set of controls to add to the table toolbar menu
	 * @throws IllegalStateException in case this panel has already been initialized
	 */
	public final void addToolBarControls(Controls additionalToolBarControls) {
		throwIfInitialized();
		this.additionalToolBarControls.add(requireNonNull(additionalToolBarControls));
	}

	@Override
	public final String toString() {
		return getClass().getSimpleName() + ": " + model.entityType();
	}

	/**
	 * Returns a {@link Value} containing the control associated with {@code controlKey},
	 * an empty {@link Value} if no such control is available.
	 * @param <T> the control type
	 * @param controlKey the control key
	 * @return the {@link Value} containing the control associated with {@code controlKey}
	 */
	public final <T extends Control> Value<T> control(ControlKey<T> controlKey) {
		return configuration.controlMap.control(requireNonNull(controlKey));
	}

	/**
	 * Displays a selection dialog for selecting an attribute to edit and
	 * retrieves a new value via input dialog and performs an update on the selected entities
	 * assigning the value to the attribute
	 * <p>If update confirmation is enabled, confirmation is requested first using
	 * the {@link Confirmer} specified via {@link Config#updateConfirmer(Confirmer)}.
	 * @see Config#editComponent(Attribute, EditComponent)
	 * @see Config#confirmUpdate(boolean)
	 */
	public final void editAttribute() {
		List<AttributeDefinition<?>> sortedDefinitions = configuration.editable.get().stream()
						.map(attribute -> model.entityDefinition().attributes().definition(attribute))
						.sorted(Text.collator())
						.collect(toList());
		Dialogs.select()
						.list(sortedDefinitions)
						.owner(this)
						.select()
						.single()
						.map(AttributeDefinition::attribute)
						.ifPresent(this::editAttribute);
	}

	/**
	 * Retrieves a new value via input dialog and performs an update on the selected entities
	 * assigning the value to the attribute
	 * <p>If update confirmation is enabled, confirmation is requested first using
	 * the {@link Confirmer} specified via {@link Config#updateConfirmer(Confirmer)}.
	 * @param attribute the attribute which value to edit
	 * @see Config#editComponent(Attribute, EditComponent)
	 * @see Config#confirmUpdate(boolean)
	 */
	public final void editAttribute(Attribute<?> attribute) {
		requireNonNull(attribute);
		if (model.selection().present().is()) {
			editDialogBuilder(attribute)
							.edit(model.selection().items().get());
		}
	}

	/**
	 * Displays a dialog containing tables of entities depending on the selected entities via non-soft foreign keys
	 */
	public final void viewDependencies() {
		if (model.selection().present().is()) {
			displayDependencies(false);
		}
	}

	/**
	 * <p>Performs delete on the selected entities.
	 * <p>If delete confirmation is enabled, confirmation is requested first using
	 * the {@link Confirmer} specified via {@link Config#deleteConfirmer(Confirmer)}.
	 * @see Config#confirmDelete(boolean)
	 * @see Config#deleteConfirmer(Confirmer)
	 */
	public final void deleteSelected() {
		List<Entity> entities = model.selection().items().get()
						.stream()
						.map(Entity::immutable)
						.collect(toList());
		if (!configuration.confirmDelete || confirmDelete(entities)) {
			Dialogs.progressWorker()
						.task(model.editor().tasks().delete(entities)::perform)
						.title(EDIT_PANEL_MESSAGES.getString("deleting"))
						.owner(this)
						.onResult(Result::handle)
						.onException(this::onDeleteException)
						.execute();
		}
	}

	/**
	 * Displays the exception in a dialog, with the dialog owner as the current focus owner
	 * or this panel if none is available.
	 * @param exception the exception to display
	 */
	public final void displayException(Exception exception) {
		Component focusOwner = getCurrentKeyboardFocusManager().getFocusOwner();
		if (focusOwner == null) {
			focusOwner = EntityTablePanel.this;
		}
		Dialogs.exception()
						.owner(Ancestor.window().of(focusOwner).get())
						.show(exception);
	}

	/**
	 * Restores the preferences for this panel.
	 * Override to apply panel specific preferences.
	 * <p>Remember to call {@code super.restore(preferences)} when overriding.
	 * @param preferences the preferences instance containing the preferences to restore
	 */
	public void restore(Preferences preferences) {
		//as arranged before any preferences are applied
		columnArrangement();
		EntityTablePanelPreferences.restore(preferences, this);
	}

	/**
	 * Stores preferences for this panel.
	 * Override to store panel specific preferences.
	 * <p>Remember to call {@code super.store(preferences)} when overriding.
	 * <p>The keys {@code settings}, {@code columns} and {@code export} are stored in the given node,
	 * so custom preferences need other names.
	 * @param preferences the preferences instance to write to
	 */
	public void store(Preferences preferences) {
		EntityTablePanelPreferences.store(preferences, this);
	}

	/**
	 * Initializes the UI. Calling this method more than once has no effect, nor has a call made
	 * while the initialization is in progress.
	 * @return this EntityTablePanel instance
	 */
	public final EntityTablePanel initialize() {
		if (!initialized && !initializing) {
			initializing = true;
			LOG.debug("{} - initializing", this);
			columnArrangement();
			try {
				setupComponents();
				setupControls();
				setupStandardControls();
				addTablePopupMenu();
				addDoubleClickAction();
				layoutPanel(tablePanel, configuration.includeSouthPanel ? initializeSouthPanel() : null);
				setSummaryPanelVisible(summaryPanelVisibleState.is());
				bindEvents();
				setupKeyboardActions();
				updateComponentTreeUI(this);
			}
			finally {
				initializing = false;
				initialized = true;
			}
		}

		return this;
	}

	/**
	 * Override to set up any custom controls. This default implementation is empty.
	 * This method is called after all standard controls have been initialized.
	 * @see #control(ControlKey)
	 */
	protected void setupControls() {}

	/**
	 * Initializes the south panel, override and return null for no south panel.
	 * Not called if the south panel has been disabled via {@link Config#includeSouthPanel(boolean)}.
	 * @return the south panel, or null if no south panel should be included
	 * @see Config#includeSouthPanel(boolean)
	 */
	protected @Nullable JPanel initializeSouthPanel() {
		return new SouthPanel();
	}


	/**
	 * Configures the toolbar controls layout.<br>
	 * Note that the {@link Controls.Layout} instance has pre-configured defaults, which can be edited in place, see
	 * {@link Controls.Layout#after(ControlKey)} and {@link Controls.Layout#remove(ControlKey)}, or cleared in order to
	 * start with an empty configuration.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityTablePanelSnippets" region = "configureToolBar":
	 * configureToolBar(layout -> layout // @start region=configureToolBar
	 *         .after(ControlKeys.TOGGLE_FILTER_VIEW)
	 *         .separator()
	 *         .control(createCustomControl())
	 *         .remove(ControlKeys.PRINT)); // @end}
	 * Defaults:
	 * <ul>
	 *   <li>{@link ControlKeys#TOGGLE_SUMMARIES ControlKeys#TOGGLE_SUMMARIES}
	 * 	 <li>{@link ControlKeys#TOGGLE_CONDITION_VIEW ControlKeys#TOGGLE_CONDITION_VIEW}
	 * 	 <li>{@link ControlKeys#TOGGLE_FILTER_VIEW ControlKeys#TOGGLE_FILTER_VIEW}
	 * 	 <li>Separator
	 * 	 <li>{@link ControlKeys#ADD ControlKeys#ADD} (If an EditPanel is available)
	 * 	 <li>{@link ControlKeys#EDIT ControlKeys#EDIT} (If an EditPanel is available)
	 * 	 <li>{@link ControlKeys#DELETE ControlKeys#DELETE}
	 * 	 <li>Separator
	 * 	 <li>{@link ControlKeys#EDIT_ATTRIBUTE ControlKeys#EDIT_ATTRIBUTE}
	 * 	 <li>Separator
	 * 	 <li>{@link ControlKeys#PRINT ControlKeys#PRINT}
	 * 	 <li>Separator
	 * 	 <li>{@link ControlKeys#ADDITIONAL_TOOLBAR_CONTROLS ControlKeys#ADDITIONAL_TOOLBAR_CONTROLS}
	 * </ul>
	 * @param toolBarLayout provides access to the toolbar configuration
	 * @see Controls.Layout#clear()
	 */
	protected final void configureToolBar(Consumer<Controls.Layout> toolBarLayout) {
		throwIfInitialized();
		requireNonNull(toolBarLayout).accept(this.toolBarLayout);
	}

	/**
	 * Configures the popup menu controls layout.<br>
	 * Note that the {@link Controls.Layout} instance has pre-configured defaults, which can be edited in place, see
	 * {@link Controls.Layout#after(ControlKey)} and {@link Controls.Layout#remove(ControlKey)}, or cleared in order to
	 * start with an empty configuration.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityTablePanelSnippets" region = "configurePopupMenu":
	 * configurePopupMenu(layout -> layout // @start region=configurePopupMenu
	 *         .after(ControlKeys.REFRESH)
	 *         .control(createCustomControl())
	 *         .controls(ControlKeys.COPY_CONTROLS, copy -> copy
	 *                 .remove(ControlKeys.COPY_COLUMN))
	 *         .remove(ControlKeys.VIEW_DEPENDENCIES)); // @end}
	 * Defaults:
	 * <ul>
	 *   <li>{@link ControlKeys#REFRESH ControlKeys#REFRESH}
	 *   <li>{@link ControlKeys#CLEAR ControlKeys#CLEAR}
	 *   <li>Separator
	 *   <li>{@link ControlKeys#ADD ControlKeys#ADD} (If an EditPanel is available)
	 *   <li>{@link ControlKeys#EDIT ControlKeys#EDIT} (If an EditPanel is available)
	 *   <li>{@link ControlKeys#DELETE ControlKeys#DELETE}
	 *   <li>Separator
	 *   <li>{@link ControlKeys#EDIT_ATTRIBUTE ControlKeys#EDIT_ATTRIBUTE} or {@link ControlKeys#EDIT_ATTRIBUTE_CONTROLS ControlKeys#EDIT_ATTRIBUTE_CONTROLS}
	 *   <li>Separator
	 *   <li>{@link ControlKeys#VIEW_DEPENDENCIES ControlKeys#VIEW_DEPENDENCIES}
	 *   <li>Separator
	 *   <li>{@link ControlKeys#ADDITIONAL_POPUP_MENU_CONTROLS ControlKeys#ADDITIONAL_POPUP_MENU_CONTROLS}
	 *   <li>Separator
	 *   <li>{@link ControlKeys#PRINT_CONTROLS ControlKeys#PRINT_CONTROLS}
	 *   <li>Separator
	 *   <li>{@link ControlKeys#COLUMN_CONTROLS ControlKeys#COLUMN_CONTROLS}
	 *   <li>Separator
	 *   <li>{@link ControlKeys#SINGLE_SELECTION ControlKeys#SINGLE_SELECTION}
	 *   <li>Separator
	 *   <li>{@link ControlKeys#CONDITION_CONTROLS ControlKeys#CONDITION_CONTROLS}
	 *   <li>Separator
	 *   <li>{@link ControlKeys#FILTER_CONTROLS ControlKeys#FILTER_CONTROLS}
	 *   <li>Separator
	 *   <li>{@link ControlKeys#EXPORT ControlKeys#EXPORT}
	 *   <li>Separator
	 *   <li>{@link ControlKeys#COPY_CONTROLS ControlKeys#COPY_CONTROLS}
	 * </ul>
	 * @param popupMenuLayout provides access to the popup menu layout
	 * @see Controls.Layout#clear()
	 */
	protected final void configurePopupMenu(Consumer<Controls.Layout> popupMenuLayout) {
		throwIfInitialized();
		requireNonNull(popupMenuLayout).accept(this.popupMenuLayout);
	}

	/**
	 * @return the edit panel
	 * @throws IllegalStateException in case no edit panel is available
	 */
	protected final EntityEditPanel editPanel() {
		if (editPanel == null) {
			throw new IllegalStateException("No editPanel is available");
		}

		return editPanel;
	}

	/**
	 * This method simply adds {@code tablePanel} at location BorderLayout.CENTER and,
	 * if non-null, the given {@code southPanel} to the {@code BorderLayout.SOUTH} location.
	 * By overriding this method you can override the default layout.
	 * @param tableComponent the component containing the table, condition and summary panel
	 * @param southPanel the south toolbar panel, null if not required
	 * @see #initializeSouthPanel()
	 */
	protected void layoutPanel(JComponent tableComponent, @Nullable JPanel southPanel) {
		requireNonNull(tableComponent);
		setLayout(new BorderLayout());
		add(tableComponent, BorderLayout.CENTER);
		if (southPanel != null) {
			add(southPanel, BorderLayout.SOUTH);
		}
	}

	/**
	 * Propagates a {@link ReferentialIntegrityException} to
	 * {@link #onReferentialIntegrityException(ReferentialIntegrityException)}, displays the message of an
	 * {@link UncheckedEntityValidationException}, the {@link EntityPersistence} refusing, otherwise displays the exception.
	 * @param exception the exception to handle
	 * @see #displayException(Exception)
	 */
	protected void onException(Exception exception) {
		if (exception instanceof ReferentialIntegrityException) {
			onReferentialIntegrityException((ReferentialIntegrityException) exception);
		}
		else if (exception instanceof UncheckedEntityValidationException) {
			showMessageDialog(this, exception.getMessage(), Messages.error(), JOptionPane.ERROR_MESSAGE);
		}
		else {
			displayException(exception);
		}
	}

	/**
	 * Called when a {@link ReferentialIntegrityException} occurs during a delete operation on the selected entities.
	 * If the referential error handling is {@link ReferentialIntegrityErrorHandling#DEPENDENCIES},
	 * the dependencies of the entities involved are displayed to the user, otherwise {@link #displayException(Exception)} is called.
	 * @param exception the exception
	 * @see Config#referentialIntegrityErrorHandling(ReferentialIntegrityErrorHandling)
	 */
	protected void onReferentialIntegrityException(ReferentialIntegrityException exception) {
		requireNonNull(exception);
		if (configuration.referentialIntegrityErrorHandling == ReferentialIntegrityErrorHandling.DEPENDENCIES) {
			displayDependencies(true);
		}
		else {
			displayException(exception);
		}
	}

	/**
	 * Override to customize the edit dialog used when multiple entities are edited.
	 * @param attribute the attribute to edit
	 * @param <T> the attribute type
	 * @return a edit dialog builder
	 */
	protected <T> EditAttributeDialogBuilder<T> editDialogBuilder(Attribute<T> attribute) {
		EditAttributeDialogBuilder<T> builder = editAttributeDialog(model.editor(), attribute)
						.owner(this)
						.component((EditComponent<?, T>) configuration.editComponents
										.getOrDefault(attribute, editComponent(attribute)));
		if (configuration.confirmUpdate) {
			builder.confirmer(configuration.updateConfirmer);
		}

		return builder;
	}

	/**
	 * @param entities the entities to be deleted
	 * @return true if confirmed
	 * @see Config#deleteConfirmer(Confirmer)
	 */
	protected final boolean confirmDelete(Collection<Entity> entities) {
		return configuration.deleteConfirmer.confirm(requireNonNull(entities), this);
	}

	final @Nullable EntityTableExportPanel exportPanel() {
		if (exportPanel == null) {
			exportPanel = createExportPanel();
		}

		return exportPanel;
	}

	final @Nullable EntityTableExportModel exportModel() {
		return exportModel;
	}

	final AtomicReference<Dimension> exportDialogSize() {
		return exportDialogSize;
	}

	/**
	 * @return the columns visible, in order, as arranged before any preferences were applied, remembered at the first of
	 * {@link #restore(Preferences)} and {@link #initialize()}
	 */
	List<Attribute<?>> columnArrangement() {
		if (columnArrangement == null) {
			columnArrangement = table.columns().visible().get();
		}

		return columnArrangement;
	}

	private void resetColumns() {
		table.columns().visible().set(columnArrangement());
	}

	/**
	 * Creates a {@link Control} for adding a new entity via the available edit panel.
	 * @return the add control
	 */
	private CommandControl createAddControl() {
		return Control.builder()
						.command(new AddCommand())
						.caption(FrameworkMessages.add())
						.icon(ICONS.add())
						.description(FrameworkMessages.addTip())
						.build();
	}

	/**
	 * Creates a {@link Control} for editing the selected entity via the edit panel.
	 * @return the edit control
	 */
	private CommandControl createEditControl() {
		return Control.builder()
						.command(new EditCommand())
						.caption(FrameworkMessages.edit())
						.enabled(model.selection().single())
						.icon(ICONS.edit())
						.description(FrameworkMessages.editSelectedTip())
						.build();
	}

	/**
	 * Creates a {@link Control} for editing the value of a single attribute
	 * for the selected entities, enabled as long as the selection is not empty
	 * and {@link EntityEditModel#updateEnabled()} is enabled.
	 * @return the edit control
	 * @see Config#editable(Consumer)
	 * @see EntityEditModel#updateEnabled()
	 */
	private CommandControl createEditAttributeControl() {
		return Control.builder()
						.command(this::editAttribute)
						.caption(FrameworkMessages.edit())
						.enabled(createEditAttributeEnabledState())
						.icon(ICONS.edit())
						.description(FrameworkMessages.editAttributeTip())
						.build();
	}

	/**
	 * Creates a {@link Controls} containing controls for editing the value of a single attribute
	 * for the selected entities. These controls are enabled as long as the selection is not empty
	 * and {@link EntityEditModel#updateEnabled()} is enabled.
	 * @return the edit controls
	 * @see Config#editable(Consumer)
	 * @see EntityEditModel#updateEnabled()
	 */
	private @Nullable Controls createEditAttributeControls() {
		ObservableState enabled = createEditAttributeEnabledState();
		ControlsBuilder builder = Controls.builder()
						.caption(FrameworkMessages.edit())
						.enabled(enabled)
						.icon(ICONS.edit())
						.description(FrameworkMessages.editAttributeTip());
		configuration.editable.get().stream()
						.map(attribute -> model.entityDefinition().attributes().definition(attribute))
						.sorted(Text.collator())
						.forEach(definition ->
										builder.control(createEditAttributeControl(definition, enabled)));
		Controls editControls = builder.build();

		return editControls.size() == 0 ? null : editControls;
	}

	private ObservableState createEditAttributeEnabledState() {
		ObservableState selectionPresent = model.selection().present();
		ObservableState updateEnabled = model.editor().settings().updateEnabled();
		ObservableState updateMultipleEnabledOrSingleSelection =
						State.or(model.editor().settings().updateMultipleEnabled(),
										model.selection().single());

		return State.and(selectionPresent, updateEnabled, updateMultipleEnabledOrSingleSelection);
	}

	private Control createEditAttributeControl(AttributeDefinition<?> definition, ObservableState enabled) {
		return Control.builder()
						.command(new EditAttributeCommand(definition.attribute()))
						.caption(definition.caption())
						.enabled(enabled)
						.build();
	}

	/**
	 * @return a control for showing the dependencies dialog
	 */
	private CommandControl createViewDependenciesControl() {
		return Control.builder()
						.command(this::viewDependencies)
						.caption(FrameworkMessages.dependencies())
						.enabled(model.selection().present())
						.description(FrameworkMessages.dependenciesTip())
						.icon(ICONS.dependencies())
						.build();
	}

	/**
	 * @return a control for deleting the selected entities
	 * @throws IllegalStateException in case the underlying model is read only or if deleting is not enabled
	 */
	private CommandControl createDeleteControl() {
		return Control.builder()
						.command(new DeleteCommand())
						.caption(FrameworkMessages.delete())
						.enabled(State.and(
										model.editor().settings().deleteEnabled(),
										model.selection().present()))
						.description(FrameworkMessages.deleteSelectedTip())
						.icon(ICONS.delete())
						.build();
	}

	/**
	 * @return a Control for refreshing the underlying table data
	 */
	private CommandControl createRefreshControl() {
		return Control.builder()
						.command(model.items()::refresh)
						.caption(Messages.refresh())
						.description(Messages.refreshTip())
						.mnemonic(Messages.refreshMnemonic())
						.icon(ICONS.refresh())
						.enabled(model.items().refresher().active().not())
						.build();
	}

	/**
	 * @return a Control for clearing the underlying table model, that is, removing all rows
	 */
	private CommandControl createClearControl() {
		return Control.builder()
						.command(model.items()::clear)
						.caption(Messages.clear())
						.description(Messages.clearTip())
						.mnemonic(Messages.clearMnemonic())
						.icon(ICONS.clear())
						.build();
	}

	private @Nullable Controls createPrintControls() {
		ControlsBuilder builder = Controls.builder()
						.caption(Messages.print())
						.mnemonic(Messages.printMnemonic())
						.icon(ICONS.print());
		control(PRINT).optional().ifPresent(builder::control);

		Controls printControls = builder.build();

		return printControls.size() == 0 ? null : printControls;
	}

	private @Nullable Controls createAdditionalPopupControls() {
		ControlsBuilder builder = Controls.builder();
		additionalPopupControls.forEach(additionalControls -> {
			if (!additionalControls.caption().isPresent()) {
				builder.actions(additionalControls.actions());
			}
			else {
				builder.control(additionalControls);
			}
		});
		Controls additionalControls = builder.build();

		return additionalControls.size() == 0 ? null : additionalControls;
	}

	private @Nullable Controls createAdditionalToolbarControls() {
		ControlsBuilder builder = Controls.builder();
		additionalToolBarControls.forEach(additionalControls -> {
			if (!additionalControls.caption().isPresent()) {
				builder.actions(additionalControls.actions());
			}
			else {
				builder.control(additionalControls);
			}
		});
		Controls additionalControls = builder.build();

		return additionalControls.size() == 0 ? null : additionalControls;
	}

	private CommandControl createToggleConditionViewControl() {
		return Control.builder()
						.command(this::toggleConditionView)
						.icon(ICONS.search())
						.description(MESSAGES.getString("show_condition_panel"))
						.build();
	}

	private CommandControl createSelectConditionControl() {
		return command(() -> conditions().select(this));
	}

	private @Nullable Controls createConditionControls() {
		if (!configuration.includeConditions || tableConditionPanel == null) {
			return null;
		}

		return tableConditionPanel.controls().copy()
						.caption(FrameworkMessages.searchNoun())
						.icon(ICONS.search())
						.separator()
						.control(Control.builder()
										.toggle(model.query().conditions().required())
										.caption(MESSAGES.getString("condition_required"))
										.description(MESSAGES.getString("condition_required_description")))
						.build();
	}

	private CommandControl createToggleFilterViewControl() {
		return Control.builder()
						.command(this::toggleFilterView)
						.icon(ICONS.filter())
						.description(MESSAGES.getString("show_filter_panel"))
						.build();
	}

	private CommandControl createSelectFilterControl() {
		return command(() -> table.filters().select(this));
	}

	private void toggleConditionView() {
		toggleView(conditions().view(), conditionPanelScrollPane);
	}

	private void toggleFilterView() {
		toggleView(table.filters().view(), filterPanelScrollPane);
	}

	private void toggleView(Value<ConditionView> conditionView, JScrollPane conditionScrollPane) {
		switch (conditionView.getOrThrow()) {
			case HIDDEN:
				conditionView.set(SIMPLE);
				break;
			case SIMPLE:
				conditionView.set(ADVANCED);
				break;
			case ADVANCED:
				setConditionViewHidden(conditionScrollPane, conditionView);
				break;
		}
	}

	private @Nullable Controls createFilterControls() {
		if (!configuration.includeFilters) {
			return null;
		}
		ControlsBuilder builder = Controls.builder()
						.caption(FrameworkMessages.filterNoun())
						.icon(ICONS.filter());
		Controls filterPanelControls = table.filters().controls();
		if (filterPanelControls.size() > 0) {
			builder.actions(filterPanelControls.actions());
		}
		Controls filterControls = builder.build();

		return filterControls.size() == 0 ? null : filterControls;
	}

	private ToggleControl createToggleSummariesControl() {
		return Control.builder()
						.toggle(summaryPanelVisibleState)
						.icon(ICONS.summary())
						.description(MESSAGES.getString("toggle_summary_tip"))
						.build();
	}

	private CommandControl createClearSelectionControl() {
		return Control.builder()
						.command(model.selection()::clear)
						.enabled(model.selection().present())
						.icon(ICONS.clearSelection())
						.description(MESSAGES.getString("clear_selection_tip"))
						.build();
	}

	private CommandControl createIncrementSelectionControl() {
		return Control.builder()
						.command(model.selection().indexes()::increment)
						.icon(ICONS.down())
						.description(MESSAGES.getString("increment_selection_tip"))
						.build();
	}

	private CommandControl createDecrementSelectionControl() {
		return Control.builder()
						.command(model.selection().indexes()::decrement)
						.icon(ICONS.up())
						.description(MESSAGES.getString("decrement_selection_tip"))
						.build();
	}

	private CommandControl createFocusTableControl() {
		return Control.builder()
						.command(table::requestFocus)
						.enabled(tableFocused.not())
						.build();
	}

	private @Nullable Controls createColumnControls() {
		return createFromLayout(COLUMN_CONTROLS, Controls.builder()
						.caption(MESSAGES.getString("columns"))
						.icon(ICONS.columns()));
	}

	private @Nullable Controls createCopyControls() {
		return createFromLayout(COPY_CONTROLS, Controls.builder()
						.caption(Messages.copy())
						.icon(ICONS.copy()));
	}

	// Laid out by the key's default layout, the one source of their contents, as a configured layout lays them out, null when empty
	private @Nullable Controls createFromLayout(ControlsKey controlsKey, ControlsBuilder controls) {
		List<Action> actions = controlsKey.defaultLayout()
						.orElseThrow(IllegalStateException::new)
						.create(configuration.controlMap)
						.actions();

		return actions.isEmpty() ? null : controls.actions(actions).build();
	}

	private CommandControl createCopyRowsControl() {
		return Control.builder()
						.command(table.copy()::rows)
						.caption(MESSAGES.getString("copy_table_with_header"))
						.build();
	}

	private CommandControl createExportControl() {
		return Control.builder()
						.command(this::export)
						.caption(MESSAGES.getString("export") + "...")
						.icon(ICONS.export())
						.build();
	}

	private void export() {
		EntityTableExportPanel panel = exportPanel();
		if (panel != null) {
			panel.show(this);
		}
	}

	private boolean includeAddControl() {
		return editPanel != null && configuration.includeAddControl &&
						!model.editor().settings().readOnly().is() &&
						model.editor().settings().insertEnabled().is();
	}

	private boolean includeEditControl() {
		return editPanel != null && updatable() &&
						configuration.includeEditControl;
	}

	private boolean includeEditAttributeControls() {
		return !configuration.editable.isEmpty() && updatable() &&
						configuration.includeEditAttributeControl;
	}

	private boolean updatable() {
		return !model.editor().settings().readOnly().is() &&
						model.editor().settings().updateEnabled().is();
	}

	private boolean includeDeleteControl() {
		return !model.editor().settings().readOnly().is() && model.editor().settings().deleteEnabled().is();
	}

	private boolean includeViewDependenciesControl() {
		return model.entities().definitions().stream()
						.flatMap(entityDefinition -> entityDefinition.foreignKeys().definitions().stream())
						.filter(foreignKeyDefinition -> !foreignKeyDefinition.soft())
						.anyMatch(foreignKeyDefinition -> foreignKeyDefinition.attribute().referencedType().equals(model.entityType()));
	}

	private boolean includeToggleSummaryPanelControl() {
		return configuration.includeSummaries && containsSummaryModels(table);
	}

	private Control createConditionRefreshControl() {
		return Control.builder()
						.command(model.items()::refresh)
						.enabled(model.query().conditions().modified())
						.icon(ICONS.refresh())
						.build();
	}

	private void setupKeyboardActions() {
		ControlMap controlMap = configuration.controlMap;
		ControlKeyBindings tableBindings = new ControlKeyBindings();
		ControlKeyBindings panelBindings = new ControlKeyBindings();
		controlMap.keys().forEach(controlKey -> {
			if (TABLE_CONTROL_KEYS.contains(controlKey)) {
				tableBindings.bind(controlMap, controlKey, keyEvent -> keyEvent.enable(table));
			}
			else {
				panelBindings.bind(controlMap, controlKey, keyEvent ->
								keyEvent.condition(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).enable(this));
			}
		});
	}

	private JToolBar createRefreshButtonToolBar() {
		return toolBar()
						.action(conditionRefreshControl)
						.floatable(false)
						.rollover(false)
						.visible(configuration.refreshButtonVisible == RefreshButtonVisible.ALWAYS ||
										(tableConditionPanel != null && tableConditionPanel.view().isNot(HIDDEN)))
						.build();
	}

	private @Nullable EntityTableExportPanel createExportPanel() {
		if (exportModel == null) {
			return null;
		}

		return new EntityTableExportPanel(exportModel, exportDialogSize);
	}

	private @Nullable TableConditionPanel<Attribute<?>> createTableConditionPanel() {
		if (!configuration.includeConditions || model.query().conditions().get().isEmpty()) {
			return null;
		}
		TableConditionPanel<Attribute<?>> conditionPanel = configuration.conditionPanelFactory
						.create(model.query().conditions(), createConditionPanels(), table.columns());
		KeyEvents.builder()
						.keyCode(VK_ENTER)
						.condition(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
						.action(conditionRefreshControl)
						.enable(conditionPanel);
		conditionPanel.view().addConsumer(tablePanel::conditionViewChanged);

		return conditionPanel;
	}

	private Map<Attribute<?>, ConditionPanel<?>> createConditionPanels() {
		Map<Attribute<?>, ConditionPanel<?>> conditionPanels = ColumnConditionPanel.panels(model.query().conditions(),
						table.columns(), new EntityConditionComponents(model.entityDefinition()), configuration.conditionPanels);
		conditionPanels.forEach(this::configureConditionPanel);

		return conditionPanels;
	}

	private void configureConditionPanel(Attribute<?> attribute, ConditionPanel<?> conditionPanel) {
		conditionPanel.focusGained().ifPresent(focusGained ->
						focusGained.addListener(() -> table.scrollTo().column(attribute)));
		conditionPanel.view().addListener(new EnableRefreshOnEnter(conditionPanel));
	}

	private void configureExcludedColumns() {
		if (configuration.excludeHiddenColumns) {
			ValueSet<Attribute<?>> excluded = model.query().attributes().excluded();
			table.columns().hidden().addConsumer(excluded::set);
			excluded.set(table.columns().hidden().get());
		}
	}

	private void bindEvents() {
		summaryPanelVisibleState.addConsumer(this::setSummaryPanelVisible);
		model.query().conditions().changed().addListener(this::onConditionChanged);
		model.editor().events().persisted().addListener(table::repaint);
	}

	private void enableConditionPanelRefreshOnEnter(JComponent component) {
		if (component instanceof MultiInput) {
			// The in operand: the component the values are added through is the one Enter is pressed in
			component = ((MultiInput<?, ?>) component).component();
		}
		if (component instanceof JComboBox) {
			// The editor of a combo box takes Enter before the condition panel's binding sees it
			ComboBoxBuilder.addEnterAction((JComboBox<?>) component, conditionRefreshControl);
		}
		else if (component instanceof TemporalField) {
			((TemporalField<?>) component).addActionListener(conditionRefreshControl);
		}
	}

	private void setSummaryPanelVisible(boolean visible) {
		if (summaryPanelScrollPane != null) {
			summaryPanelScrollPane.setVisible(visible);
			revalidate();
		}
	}

	private void setupComponents() {
		tableScrollPane.setViewportView(table());
		tablePanel.initialize();
		if (summaryPanel == null) {
			//a summary panel may be absent even when SUMMARY_PANEL_VISIBLE defaults to true,
			//downgrade before arming the validator, which validates the current value immediately
			summaryPanelVisibleState.set(false);
		}
		summaryPanelVisibleState.addValidator(new ComponentAvailableValidator(summaryPanel, "summary"));
	}

	private void initializeConditionsAndFilters() {
		if (tableConditionPanel != null) {
			tableConditionPanel.view().set(configuration.conditionView);
		}
		if (configuration.includeFilters) {
			table().filters().view().set(configuration.filterView);
		}
	}

	private void onDeleteException(Exception exception) {
		if (exception instanceof UncheckedEntityValidationException) {
			LOG.debug(exception.getMessage(), exception);
		}
		else {
			LOG.error(exception.getMessage(), exception);
		}
		onException(exception);
	}

	private void createControls() {
		Value.Validator<Control> controlValueValidator = control -> {
			if (initialized) {
				throw new IllegalStateException("Controls must be configured before the panel is initialized");
			}
		};
		ControlMap controlMap = configuration.controlMap;
		controlMap.controls().forEach(control -> control.addValidator(controlValueValidator));
		if (includeDeleteControl()) {
			controlMap.control(DELETE).set(createDeleteControl());
		}
		if (includeAddControl()) {
			controlMap.control(ADD).set(createAddControl());
		}
		if (includeEditControl()) {
			controlMap.control(EDIT).set(createEditControl());
		}
		if (includeEditAttributeControls()) {
			controlMap.control(EDIT_ATTRIBUTE_CONTROLS).set(createEditAttributeControls());
			controlMap.control(EDIT_ATTRIBUTE).set(createEditAttributeControl());
		}
		if (configuration.includeClearControl) {
			controlMap.control(CLEAR).set(createClearControl());
		}
		controlMap.control(REFRESH).set(createRefreshControl());
		// One of each alternative, by its selection mode, the column controls laid out by their key's layout listing both
		if (configuration.columnSelection == SelectionView.DIALOG) {
			controlMap.control(SELECT_COLUMNS).set(table.createSelectColumnsControl());
		}
		else {
			controlMap.control(TOGGLE_COLUMN_CONTROLS).set(table.createToggleColumnsControls());
		}
		controlMap.control(RESET_COLUMNS).set(table.createResetColumnsControl().copy(this::resetColumns).build());
		if (configuration.autoResizeModeSelection == SelectionView.DIALOG) {
			controlMap.control(SELECT_AUTO_RESIZE_MODE).set(table.createSelectAutoResizeModeControl());
		}
		else {
			controlMap.control(TOGGLE_AUTO_RESIZE_MODE_CONTROLS).set(table.createToggleAutoResizeModeControls());
		}
		if (includeViewDependenciesControl()) {
			controlMap.control(VIEW_DEPENDENCIES).set(createViewDependenciesControl());
		}
		if (includeToggleSummaryPanelControl()) {
			controlMap.control(TOGGLE_SUMMARIES).set(createToggleSummariesControl());
		}
		if (configuration.includeConditions) {
			controlMap.control(TOGGLE_CONDITION_VIEW).set(createToggleConditionViewControl());
			controlMap.control(SELECT_CONDITION).set(createSelectConditionControl());
		}
		if (configuration.includeFilters) {
			controlMap.control(TOGGLE_FILTER_VIEW).set(createToggleFilterViewControl());
			controlMap.control(SELECT_FILTER).set(createSelectFilterControl());
		}
		controlMap.control(CLEAR_SELECTION).set(createClearSelectionControl());
		controlMap.control(DECREMENT_SELECTION).set(createDecrementSelectionControl());
		controlMap.control(INCREMENT_SELECTION).set(createIncrementSelectionControl());
		controlMap.control(COPY_CELL).set(table.createCopyCellControl());
		controlMap.control(COPY_COLUMN).set(table.createCopyColumnControl());
		controlMap.control(COPY_ROWS).set(createCopyRowsControl());
		if (configuration.includeExport) {
			controlMap.control(EXPORT).set(createExportControl());
		}
		if (configuration.includeEntityViewer) {
			controlMap.control(VIEW_ENTITY).set(command(this::viewEntity));
		}
		if (configuration.includeInspector) {
			createQueries().ifPresent(queries ->
							controlMap.control(INSPECT_QUERY).set(command(() -> inspectQuery(queries))));
		}
		if (configuration.includePopupMenu) {
			controlMap.control(POPUP_MENU).set(command(this::showPopupMenu));
		}
		if (configuration.includeSingleSelectionControl) {
			controlMap.control(SINGLE_SELECTION).set(table.createSingleSelectionControl());
		}
		controlMap.control(FOCUS_TABLE).set(createFocusTableControl());
		if (configuration.includeSearchField) {
			controlMap.control(FOCUS_SEARCH_FIELD).set(table.createFocusSearchFieldControl());
		}
	}

	private void setupStandardControls() {
		control(ADDITIONAL_POPUP_MENU_CONTROLS).update(new ReplaceIfNull(this::createAdditionalPopupControls));
		control(ADDITIONAL_TOOLBAR_CONTROLS).update(new ReplaceIfNull(this::createAdditionalToolbarControls));
		control(PRINT_CONTROLS).update(new ReplaceIfNull(this::createPrintControls));
		control(CONDITION_CONTROLS).update(new ReplaceIfNull(this::createConditionControls));
		control(FILTER_CONTROLS).update(new ReplaceIfNull(this::createFilterControls));
		control(COLUMN_CONTROLS).update(new ReplaceIfNull(this::createColumnControls));
		control(COPY_CONTROLS).update(new ReplaceIfNull(this::createCopyControls));
	}

	private void addTablePopupMenu() {
		if (configuration.includePopupMenu) {
			Controls popupControls = popupMenuLayout.create(configuration.controlMap);
			if (popupControls == null || popupControls.size() == 0) {
				return;
			}

			Map<Control, KeyStroke> keyStrokes = controlKeyStrokes();
			JPopupMenu popupMenu = menu()
							.controls(popupControls)
							// displays the key strokes the table panel binds
							.controlMenuItem(control -> menuItem()
											.control(control)
											.accelerator(keyStrokes.get(control))
											.build())
							.toggleControlMenuItem(control -> checkBoxMenuItem()
											.toggle(control)
											.accelerator(keyStrokes.get(control))
											.build())
							.buildPopupMenu();
			table.setComponentPopupMenu(popupMenu);
			tableScrollPane.setComponentPopupMenu(popupMenu);
		}
	}

	private Map<Control, KeyStroke> controlKeyStrokes() {
		ControlMap controlMap = configuration.controlMap;
		Map<Control, KeyStroke> keyStrokes = new IdentityHashMap<>();
		controlMap.keys().forEach(controlKey -> {
			Control control = controlMap.control(controlKey).get();
			KeyStroke keyStroke = controlMap.keyStroke(controlKey).get();
			if (control != null && keyStroke != null) {
				keyStrokes.put(control, keyStroke);
			}
		});

		return keyStrokes;
	}

	private void addDoubleClickAction() {
		if (table.doubleClick().isNull()) {
			control(EDIT).optional().ifPresent(table.doubleClick()::set);
		}
	}

	private void viewEntity() {
		model.selection().item().optional().ifPresent(selected ->
						EntityViewer.view(selected.primaryKey(), model.connection(), this));
	}

	private Optional<EntityQueries> createQueries() {
		try {
			return EntityQueries.factory()
							.map(factory -> factory.create(model.connection()));
		}
		catch (Exception e) {
			LOG.debug("Unable to initialize EntityQueries", e);
			return Optional.empty();
		}
	}

	private void inspectQuery(EntityQueries queries) {
		if (queryInspector == null) {
			queryInspector = new SelectQueryInspector(queries, model.query());
		}
		if (queryInspector.isShowing()) {
			Ancestor.window().of(queryInspector).toFront();
		}
		else {
			Dialogs.builder()
							.component(queryInspector)
							.owner(this)
							.title(model.entityDefinition().caption() + " Query")
							.modal(false)
							.show();
		}
	}

	private void showPopupMenu() {
		Point location = popupLocation(table);
		table.getComponentPopupMenu().show(table, location.x, location.y);
	}

	private void onConditionChanged() {
		if (table.getTableHeader() != null) {
			table.getTableHeader().repaint();
		}
		table.repaint();
	}

	private void setConditionViewHidden(JScrollPane scrollPane, Value<ConditionView> conditionView) {
		KeyboardFocusManager focusManager = getCurrentKeyboardFocusManager();
		boolean conditionPanelHasFocus = Ancestor.ofType(JScrollPane.class).of(focusManager.getFocusOwner()).get() == scrollPane;
		if (conditionPanelHasFocus) {
			focusManager.clearFocusOwner();
		}
		conditionView.set(HIDDEN);
		if (conditionPanelHasFocus) {
			table.requestFocusInWindow();
		}
	}

	private @Nullable EntityEditPanel validateEditModel(@Nullable EntityEditPanel editPanel) {
		if (editPanel != null && editPanel.model() != model.editModel()) {
			throw new IllegalArgumentException("Edit panel model must be the same instance as the table model's edit model, expected "
							+ model.entityType() + ", got " + editPanel.model().entityType());
		}

		return editPanel;
	}

	private void displayDependencies(boolean dependenciesExpected) {
		EntityDependenciesPanel.displayDependencies(model.selection().items().get(), model.connection(),
						this, dependenciesDialogSize, dependencyPanelPreferences, dependenciesExpected);
	}

	private void throwIfInitialized() {
		if (initialized) {
			throw new IllegalStateException("Method must be called before the panel is initialized");
		}
	}

	private Config configure(Consumer<Config> configuration) {
		Config config = new Config(this);
		requireNonNull(configuration).accept(config);

		return new Config(config);
	}

	private Controls.Layout createPopupMenuLayout() {
		return Config.POPUP_MENU_LAYOUT.optional().map(Controls.Layout::copy).orElse(Controls.layout(asList(
						REFRESH,
						CLEAR,
						ControlKey.SEPARATOR,
						ADD,
						EDIT,
						DELETE,
						ControlKey.SEPARATOR,
						this.configuration.popupMenuEditAttributeControl(),
						ControlKey.SEPARATOR,
						VIEW_DEPENDENCIES,
						ControlKey.SEPARATOR,
						ADDITIONAL_POPUP_MENU_CONTROLS,
						ControlKey.SEPARATOR,
						PRINT_CONTROLS,
						ControlKey.SEPARATOR,
						COLUMN_CONTROLS,
						ControlKey.SEPARATOR,
						SINGLE_SELECTION,
						ControlKey.SEPARATOR,
						CONDITION_CONTROLS,
						ControlKey.SEPARATOR,
						FILTER_CONTROLS,
						ControlKey.SEPARATOR,
						EXPORT,
						ControlKey.SEPARATOR,
						COPY_CONTROLS
		)));
	}

	private Controls.Layout createToolBarLayout() {
		return Config.TOOLBAR_LAYOUT.optional().map(Controls.Layout::copy).orElse(Controls.layout(asList(
						TOGGLE_SUMMARIES,
						TOGGLE_CONDITION_VIEW,
						TOGGLE_FILTER_VIEW,
						ControlKey.SEPARATOR,
						ADD,
						EDIT,
						DELETE,
						ControlKey.SEPARATOR,
						editPanel == null ? EDIT_ATTRIBUTE : ControlKey.SEPARATOR,
						ControlKey.SEPARATOR,
						PRINT,
						ControlKey.SEPARATOR,
						ADDITIONAL_TOOLBAR_CONTROLS
		)));
	}

	// A condition panel creates its components when first shown, in response to the view changing, by a view
	// consumer added when it was instantiated, this listener, added later, being notified after the components exist
	private final class EnableRefreshOnEnter implements Runnable {

		private final ConditionPanel<?> conditionPanel;

		private EnableRefreshOnEnter(ConditionPanel<?> conditionPanel) {
			this.conditionPanel = conditionPanel;
		}

		@Override
		public void run() {
			if (conditionPanel.view().isNot(HIDDEN)) {
				conditionPanel.view().removeListener(this);
				conditionPanel.components().forEach(EntityTablePanel.this::enableConditionPanelRefreshOnEnter);
			}
		}
	}

	private final class AddCommand implements Control.Command {

		@Override
		public void execute() {
			addEntityDialog(editPanel())
							.owner(EntityTablePanel.this)
							.closeDialog(configuration.closeAddDialog)
							.show();
		}
	}

	private final class EditCommand implements Control.Command {

		@Override
		public void execute() {
			editEntityDialog(editPanel())
							.owner(EntityTablePanel.this)
							.show();
		}
	}

	private final class DeleteCommand implements Control.Command {

		@Override
		public void execute() {
			deleteSelected();
		}
	}

	private final class EditAttributeCommand implements Control.Command {

		private final Attribute<?> attribute;

		private EditAttributeCommand(Attribute<?> attribute) {
			this.attribute = attribute;
		}

		@Override
		public void execute() {
			editAttribute(attribute);
		}
	}

	private static GridBagConstraints createHorizontalFillConstraints() {
		GridBagConstraints constraints = new GridBagConstraints();
		constraints.fill = GridBagConstraints.HORIZONTAL;
		constraints.weightx = 1.0;

		return constraints;
	}

	private static Point popupLocation(JTable table) {
		Rectangle visibleRect = table.getVisibleRect();
		int x = visibleRect.x + visibleRect.width / 2;
		int y = table.getSelectionModel().isSelectionEmpty() ?
						visibleRect.y + visibleRect.height / 2 :
						table.getCellRect(table.getSelectedRow(), table.getSelectedColumn(), true).y;

		return new Point(x, y + table.getRowHeight() / 2);
	}

	private static boolean containsSummaryModels(FilterTable<Entity, Attribute<?>> table) {
		return table.columns().identifiers().stream()
						.map(table.summaries()::get)
						.anyMatch(Optional::isPresent);
	}

	private static final class DeleteConfirmer implements Confirmer {

		@Override
		public boolean confirm(Collection<Entity> entities, JComponent dialogOwner) {
			return confirm(dialogOwner, FrameworkMessages.confirmDelete(entities.size()), FrameworkMessages.delete());
		}
	}

	private static final class UpdateConfirmer implements Confirmer {

		@Override
		public boolean confirm(Collection<Entity> entities, JComponent dialogOwner) {
			return confirm(dialogOwner, FrameworkMessages.confirmUpdate(entities.size()), FrameworkMessages.update());
		}
	}

	private static final class ReplaceIfNull implements UnaryOperator<Controls> {

		private final Supplier<Controls> controls;

		private ReplaceIfNull(Supplier<@Nullable Controls> controls) {
			this.controls = controls;
		}

		@Override
		public Controls apply(@Nullable Controls control) {
			return control == null ? controls.get() : control;
		}
	}

	/**
	 * Contains configuration settings for a {@link EntityTablePanel} which must be set before the panel is initialized.
	 */
	public static final class Config {

		/**
		 * Specifies whether the values of hidden columns should be excluded in the underlying query
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: false
		 * </ul>
		 */
		public static final PropertyValue<Boolean> EXCLUDE_HIDDEN_COLUMNS = booleanValue(EntityTablePanel.class.getName() + ".excludeHiddenColumns", false);

		/**
		 * Specifies the default initial table condition panel view
		 * <ul>
		 * <li>Value type: {@link ConditionView}
		 * <li>Default value: {@link ConditionView#HIDDEN}
		 * </ul>
		 */
		public static final PropertyValue<ConditionView> CONDITION_VIEW =
						enumValue(EntityTablePanel.class.getName() + ".conditionView",
										ConditionView.class, HIDDEN);

		/**
		 * Specifies whether table columns should indicate enabled conditions
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 */
		public static final PropertyValue<Boolean> CONDITION_INDICATOR =
						booleanValue(EntityTablePanel.class.getName() + ".conditionIndicator", true);

		/**
		 * Specifies the default initial table filter panel view
		 * <ul>
		 * <li>Value type: {@link ConditionView}
		 * <li>Default value: {@link ConditionView#HIDDEN}
		 * </ul>
		 */
		public static final PropertyValue<ConditionView> FILTER_VIEW =
						enumValue(EntityTablePanel.class.getName() + ".filterView",
										ConditionView.class, HIDDEN);

		/**
		 * Specifies whether table summary panel should be visible or not by default
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: false
		 * </ul>
		 */
		public static final PropertyValue<Boolean> SUMMARY_PANEL_VISIBLE =
						booleanValue(EntityTablePanel.class.getName() + ".summaryPanelVisible", false);

		/**
		 * Specifies whether to include the default popup menu on entity tables
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 */
		public static final PropertyValue<Boolean> INCLUDE_POPUP_MENU =
						booleanValue(EntityTablePanel.class.getName() + ".includePopupMenu", true);

		/**
		 * Specifies whether to include a {@link EntityViewer} action on this table, triggered with CTRL-ALT-V.
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 */
		public static final PropertyValue<Boolean> INCLUDE_ENTITY_VIEWER =
						booleanValue(EntityTablePanel.class.getName() + ".includeEntityViewer", true);

		/**
		 * Specifies whether to include a Query Inspector on this table, triggered with CTRL-ALT-Q.
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: false
		 * </ul>
		 */
		public static final PropertyValue<Boolean> INCLUDE_INSPECTOR =
						booleanValue(EntityTablePanel.class.getName() + ".includeInspector", false);

		/**
		 * Specifies whether to include a 'Clear' control in the popup menu.
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: false
		 * </ul>
		 */
		public static final PropertyValue<Boolean> INCLUDE_CLEAR_CONTROL =
						booleanValue(EntityTablePanel.class.getName() + ".includeClearControl", false);

		/**
		 * Specifies whether to include an export panel, see {@link ControlKeys#EXPORT}.
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: false
		 * </ul>
		 */
		public static final PropertyValue<Boolean> INCLUDE_EXPORT =
						booleanValue(EntityTablePanel.class.getName() + ".includeExport", false);

		/**
		 * Specifies whether to include a condition panel.
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 */
		public static final PropertyValue<Boolean> INCLUDE_CONDITIONS =
						booleanValue(EntityTablePanel.class.getName() + ".includeConditions", true);

		/**
		 * Specifies whether to include a filter panel.
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: false
		 * </ul>
		 */
		public static final PropertyValue<Boolean> INCLUDE_FILTERS =
						booleanValue(EntityTablePanel.class.getName() + ".includeFilters", false);

		/**
		 * Specifies whether to include a summary panel.
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 */
		public static final PropertyValue<Boolean> INCLUDE_SUMMARIES =
						booleanValue(EntityTablePanel.class.getName() + ".includeSummaries", true);

		/**
		 * Specifies whether to include a popup menu for configuring the table model limit.
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: false
		 * </ul>
		 */
		public static final PropertyValue<Boolean> INCLUDE_LIMIT_MENU =
						booleanValue(EntityTablePanel.class.getName() + ".includeLimitMenu", false);

		/**
		 * Specifies whether to show an indeterminate progress bar while the model is refreshing.
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 */
		public static final PropertyValue<Boolean> REFRESH_PROGRESS_BAR =
						booleanValue(EntityTablePanel.class.getName() + ".refreshProgressBar", true);

		/**
		 * Specifies the number of milliseconds to delay showing the refresh progress bar, if enabled.
		 * <ul>
		 * <li>Value type: Integer
		 * <li>Default value: 350
		 * </ul>
		 * @see #REFRESH_PROGRESS_BAR
		 */
		public static final PropertyValue<Integer> REFRESH_PROGRESS_BAR_DELAY =
						integerValue(EntityTablePanel.class.getName() + ".refreshProgressBarDelay", 350);

		/**
		 * Specifies whether the refresh button should always be visible or only when the condition panel is visible
		 * <ul>
		 * <li>Value type: {@link RefreshButtonVisible}
		 * <li>Default value: {@link RefreshButtonVisible#WHEN_CONDITION_PANEL_IS_VISIBLE}
		 * </ul>
		 */
		public static final PropertyValue<RefreshButtonVisible> REFRESH_BUTTON_VISIBLE =
						enumValue(EntityTablePanel.class.getName() + ".refreshButtonVisible",
										RefreshButtonVisible.class, RefreshButtonVisible.WHEN_CONDITION_PANEL_IS_VISIBLE);

		/**
		 * Specifies how column selection is presented to the user.
		 * <ul>
		 * <li>Value type: {@link SelectionView}
		 * <li>Default value: {@link SelectionView#DIALOG}
		 * </ul>
		 */
		public static final PropertyValue<SelectionView> COLUMN_SELECTION =
						enumValue(EntityTablePanel.class.getName() + ".columnSelection", SelectionView.class, SelectionView.DIALOG);

		/**
		 * Specifies how the auto-resize-mode selection is presented to the user.
		 * <ul>
		 * <li>Value type: {@link SelectionView}
		 * <li>Default value: {@link SelectionView#DIALOG}
		 * </ul>
		 */
		public static final PropertyValue<SelectionView> AUTO_RESIZE_MODE_SELECTION =
						enumValue(EntityTablePanel.class.getName() + ".autoResizeModeSelection", SelectionView.class, SelectionView.DIALOG);

		/**
		 * Specifies how the edit an attribute action is presented to the user.
		 * <ul>
		 * <li>Value type: {@link SelectionView}
		 * <li>Default value: {@link SelectionView#MENU}
		 * </ul>
		 */
		public static final PropertyValue<SelectionView> EDIT_ATTRIBUTE_SELECTION =
						enumValue(EntityTablePanel.class.getName() + ".editAttributeSelection", SelectionView.class, SelectionView.MENU);

		/**
		 * Specifies the default popup menu layout.
		 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityTablePanelSnippets" region = "popupMenuLayout":
		 * EntityTablePanel.Config.POPUP_MENU_LAYOUT.set(Controls.layout(asList( // @start region=popupMenuLayout
		 *         EntityTablePanel.ControlKeys.REFRESH,
		 *         ControlKey.SEPARATOR,
		 *         EntityTablePanel.ControlKeys.ADDITIONAL_POPUP_MENU_CONTROLS,
		 *         ControlKey.SEPARATOR,
		 *         EntityTablePanel.ControlKeys.CONDITION_CONTROLS,
		 *         ControlKey.SEPARATOR,
		 *         EntityTablePanel.ControlKeys.COPY_CONTROLS))); // @end}
		 * <ul>
		 * <li>Value type: {@link Controls.Layout}
		 * <li>Default value: null
		 * </ul>
		 * Each panel gets a copy, which {@link EntityTablePanel#configurePopupMenu(Consumer)} configures.
		 * @see EntityTablePanel#configurePopupMenu(Consumer)
		 */
		public static final PropertyValue<Controls.Layout> POPUP_MENU_LAYOUT =
						value(EntityTablePanel.class.getName() + ".popupMenuLayout", string -> {
							throw new UnsupportedOperationException("Parsing the popup menu layout from a system property is not supported");
						});

		/**
		 * Specifies the default toolbar layout.
		 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityTablePanelSnippets" region = "toolBarLayout":
		 * EntityTablePanel.Config.TOOLBAR_LAYOUT.set(Controls.layout(asList( // @start region=toolBarLayout
		 *         EntityTablePanel.ControlKeys.TOGGLE_CONDITION_VIEW,
		 *         EntityTablePanel.ControlKeys.TOGGLE_FILTER_VIEW,
		 *         ControlKey.SEPARATOR,
		 *         EntityTablePanel.ControlKeys.ADDITIONAL_TOOLBAR_CONTROLS))); // @end}
		 * <ul>
		 * <li>Value type: {@link Controls.Layout}
		 * <li>Default value: null
		 * </ul>
		 * Each panel gets a copy, which {@link EntityTablePanel#configureToolBar(Consumer)} configures.
		 * @see EntityTablePanel#configureToolBar(Consumer)
		 */
		public static final PropertyValue<Controls.Layout> TOOLBAR_LAYOUT =
						value(EntityTablePanel.class.getName() + ".toolBarLayout", string -> {
							throw new UnsupportedOperationException("Parsing the toolbar layout from a system property is not supported");
						});

		/**
		 * Indicates whether the panel should ask for confirmation before deleting
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 */
		public static final PropertyValue<Boolean> CONFIRM_DELETE =
						booleanValue(EntityTablePanel.class.getName() + ".confirmDelete", true);

		/**
		 * Indicates whether the panel should ask for confirmation before updating the entities edited via
		 * {@link EntityTablePanel#editAttribute(Attribute)}
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: false
		 * </ul>
		 */
		public static final PropertyValue<Boolean> CONFIRM_UPDATE =
						booleanValue(EntityTablePanel.class.getName() + ".confirmUpdate", false);

		private static final Function<SwingEntityTableModel, String> DEFAULT_STATUS_MESSAGE = new DefaultStatusMessage();

		private final EntityTablePanel tablePanel;
		private final EntityDefinition entityDefinition;
		private final ValueSet<Attribute<?>> editable;
		private final Map<Attribute<?>, EditComponent<?, ?>> editComponents;
		private Consumer<TableConditionPanel.Panels<Attribute<?>>> conditionPanels = panels -> {};

		private FilterTable.@Nullable Builder<Entity, Attribute<?>> tableBuilder;
		private TableConditionPanel.Factory<Attribute<?>> conditionPanelFactory = FilterTableConditionPanel::filterTableConditionPanel;
		private boolean includeSouthPanel = true;
		private boolean includeExport = INCLUDE_EXPORT.getOrThrow();
		boolean includeConditions = INCLUDE_CONDITIONS.getOrThrow();
		private ConditionView conditionView = CONDITION_VIEW.getOrThrow();
		boolean includeFilters = INCLUDE_FILTERS.getOrThrow();
		private ConditionView filterView = FILTER_VIEW.getOrThrow();
		private boolean conditionIndicator = CONDITION_INDICATOR.getOrThrow();
		private boolean includeSummaries = INCLUDE_SUMMARIES.getOrThrow();
		private boolean includeClearControl = INCLUDE_CLEAR_CONTROL.getOrThrow();
		private boolean includeLimitMenu = INCLUDE_LIMIT_MENU.getOrThrow();
		private boolean includeEntityViewer = INCLUDE_ENTITY_VIEWER.getOrThrow();
		private boolean includeInspector = INCLUDE_INSPECTOR.getOrThrow();
		private boolean includePopupMenu = INCLUDE_POPUP_MENU.getOrThrow();
		private boolean includeSingleSelectionControl = false;
		private boolean includeAddControl = true;
		private boolean includeEditControl = true;
		private boolean includeEditAttributeControl = true;
		private boolean includeToolBar = true;
		private boolean excludeHiddenColumns = EXCLUDE_HIDDEN_COLUMNS.getOrThrow();
		private SelectionView columnSelection = COLUMN_SELECTION.getOrThrow();
		private SelectionView autoResizeModeSelection = AUTO_RESIZE_MODE_SELECTION.getOrThrow();
		private SelectionView editAttributeSelection = EDIT_ATTRIBUTE_SELECTION.getOrThrow();
		private ReferentialIntegrityErrorHandling referentialIntegrityErrorHandling = HANDLING.getOrThrow();
		private RefreshButtonVisible refreshButtonVisible = REFRESH_BUTTON_VISIBLE.getOrThrow();
		private Function<SwingEntityTableModel, String> statusMessage = DEFAULT_STATUS_MESSAGE;
		private boolean refreshProgressBar = REFRESH_PROGRESS_BAR.getOrThrow();
		private int refreshProgressBarDelay = REFRESH_PROGRESS_BAR_DELAY.getOrThrow();
		private boolean confirmDelete = CONFIRM_DELETE.getOrThrow();
		private Confirmer deleteConfirmer = new DeleteConfirmer();
		private boolean confirmUpdate = CONFIRM_UPDATE.getOrThrow();
		private Confirmer updateConfirmer = new UpdateConfirmer();
		private boolean includeSearchField = true;
		private boolean includeStatusPanel = true;
		private boolean closeAddDialog = false;

		final ControlMap controlMap;

		private Config(EntityTablePanel tablePanel) {
			this.tablePanel = tablePanel;
			this.entityDefinition = tablePanel.model.entityDefinition();
			this.tableBuilder = FilterTable.builder()
							.model(tablePanel.model)
							// replaced by the table panel controls
							.keyStroke(FilterTable.ControlKeys.COPY_CELL, null)
							.keyStroke(FilterTable.ControlKeys.COPY_COLUMN, null)
							.keyStroke(FilterTable.ControlKeys.FOCUS_SEARCH_FIELD, null)
							.name(entityDefinition.type().toString())
							.summaryValues(new EntitySummaryValuesFactory(entityDefinition, tablePanel.model))
							.cellRenderers(new EntityTableCellRenderers())
							.headerRenderers(new EntityTableHeaderRenderers())
							.cellEditors(new EntityTableCellEditors())
							.cellEditable(new EntityCellEditable(tablePanel.model.entities()))
							.autoStartsEdit(false);// an edit updates the database when it ends, so not begun by any key
			this.controlMap = ControlMap.controlMap(ControlKeys.class);
			this.editable = valueSet(editableAttributes());
			this.editable.addValidator(new EditMenuAttributeValidator(entityDefinition));
			this.editComponents = new HashMap<>();
		}

		private Config(Config config) {
			this.tablePanel = config.tablePanel;
			this.entityDefinition = config.entityDefinition;
			//transfer builder ownership to the copy, so a leaked original can no longer
			//mutate the builder after this copy has built and discarded it
			this.tableBuilder = config.tableBuilder;
			config.tableBuilder = null;
			this.controlMap = config.controlMap.copy();
			this.editable = valueSet(config.editable.get());
			this.editable.addValidator(new EditMenuAttributeValidator(entityDefinition));
			this.includeSouthPanel = config.includeSouthPanel;
			this.includeExport = config.includeExport;
			this.includeConditions = config.includeConditions;
			this.conditionView = config.conditionView;
			this.includeFilters = config.includeFilters;
			this.filterView = config.filterView;
			this.conditionIndicator = config.conditionIndicator;
			this.includeSummaries = config.includeSummaries;
			this.includeClearControl = config.includeClearControl;
			this.includeLimitMenu = config.includeLimitMenu;
			this.includeEntityViewer = config.includeEntityViewer;
			this.includeInspector = config.includeInspector;
			this.includePopupMenu = config.includePopupMenu;
			this.includeSingleSelectionControl = config.includeSingleSelectionControl;
			this.includeAddControl = config.includeAddControl;
			this.includeEditControl = config.includeEditControl;
			this.includeEditAttributeControl = config.includeEditAttributeControl;
			this.columnSelection = config.columnSelection;
			this.autoResizeModeSelection = config.autoResizeModeSelection;
			this.editAttributeSelection = config.editAttributeSelection;
			this.editComponents = new HashMap<>(config.editComponents);
			this.referentialIntegrityErrorHandling = config.referentialIntegrityErrorHandling;
			this.refreshButtonVisible = config.refreshButtonVisible;
			this.statusMessage = config.statusMessage;
			this.refreshProgressBar = config.refreshProgressBar;
			this.refreshProgressBarDelay = config.refreshProgressBarDelay;
			this.confirmDelete = config.confirmDelete;
			this.deleteConfirmer = config.deleteConfirmer;
			this.confirmUpdate = config.confirmUpdate;
			this.updateConfirmer = config.updateConfirmer;
			this.includeToolBar = config.includeToolBar;
			this.conditionPanelFactory = config.conditionPanelFactory;
			this.conditionPanels = config.conditionPanels;
			this.excludeHiddenColumns = config.excludeHiddenColumns;
			this.includeSearchField = config.includeSearchField;
			this.includeStatusPanel = config.includeStatusPanel;
			this.closeAddDialog = config.closeAddDialog;
		}

		/**
		 * @return the table panel
		 */
		public EntityTablePanel tablePanel() {
			return tablePanel;
		}

		/**
		 * Provides access to the builder for the underlying {@link FilterTable}
		 * <p>Note that {@link FilterTable.Builder#autoStartsEdit(boolean)} is false by default, typing in an editable cell
		 * not beginning an edit, which updates the database when it ends. F2 and a double click do, as does a key stroke
		 * specified via {@link FilterTable.Builder#startEditing(KeyStroke...)}.
		 * @param builder the table builder
		 * @return this Config instance
		 */
		public Config table(Consumer<FilterTable.Builder<Entity, Attribute<?>>> builder) {
			requireNonNull(builder).accept(this.tableBuilder);
			return this;
		}

		/**
		 * Specifies the factory creating the condition panel, {@link EntityTablePanel#conditions()},
		 * {@link FilterTableConditionPanel#filterTableConditionPanel} by default.
		 * @param conditions the factory creating the condition panel
		 * @return this Config instance
		 * @see #conditions(Consumer)
		 */
		public Config conditions(TableConditionPanel.Factory<Attribute<?>> conditions) {
			this.conditionPanelFactory = requireNonNull(conditions);
			return this;
		}

		/**
		 * Configures the condition panels, a {@link ColumnConditionPanel} for each condition model of a table column,
		 * the condition models themselves unaffected. Replaces any previous configuration, the configuration validated
		 * when the panel is instantiated.
		 * @param conditions configures the condition panels
		 * @return this Config instance
		 * @see ColumnConditionPanel#panels
		 * @see EntityTablePanel#conditions()
		 */
		public Config conditions(Consumer<TableConditionPanel.Panels<Attribute<?>>> conditions) {
			this.conditionPanels = requireNonNull(conditions);
			return this;
		}

		/**
		 * @param includeSouthPanel true if the south panel should be included
		 * @return this Config instance
		 */
		public Config includeSouthPanel(boolean includeSouthPanel) {
			this.includeSouthPanel = includeSouthPanel;
			return this;
		}

		/**
		 * @param includeExport true if an export panel should be included, see {@link ControlKeys#EXPORT}
		 * @return this Config instance
		 */
		public Config includeExport(boolean includeExport) {
			this.includeExport = includeExport;
			return this;
		}

		/**
		 * @param includeConditions true if the condition panel should be included
		 * @return this Config instance
		 */
		public Config includeConditions(boolean includeConditions) {
			this.includeConditions = includeConditions;
			return this;
		}

		/**
		 * @param conditionView the initial condition view
		 * @return this Config instance
		 */
		public Config conditionView(ConditionView conditionView) {
			this.conditionView = requireNonNull(conditionView);
			return this;
		}

		/**
		 * @param includeFilters true if the filter panel should be included
		 * @return this Config instance
		 */
		public Config includeFilters(boolean includeFilters) {
			this.includeFilters = includeFilters;
			return this;
		}

		/**
		 * @param filterView the initial filter view
		 * @return this Config instance
		 */
		public Config filterView(ConditionView filterView) {
			this.filterView = requireNonNull(filterView);
			return this;
		}

		/**
		 * @param conditionIndicator true if enabled conditions should be indicated
		 * @return this Config instance
		 */
		public Config conditionIndicator(boolean conditionIndicator) {
			this.conditionIndicator = conditionIndicator;
			return this;
		}

		/**
		 * @param includeSummaries true if the summary panel should be included
		 * @return this Config instance
		 */
		public Config includeSummaries(boolean includeSummaries) {
			this.includeSummaries = includeSummaries;
			return this;
		}

		/**
		 * @param includePopupMenu true if a popup menu should be included
		 * @return this Config instance
		 */
		public Config includePopupMenu(boolean includePopupMenu) {
			this.includePopupMenu = includePopupMenu;
			return this;
		}

		/**
		 * @param includeClearControl true if a 'Clear' control should be included in the popup menu
		 * @return this Config instance
		 * @throws IllegalStateException in case the panel has already been initialized
		 */
		public Config includeClearControl(boolean includeClearControl) {
			this.includeClearControl = includeClearControl;
			return this;
		}

		/**
		 * @param includeLimitMenu true if a popup menu for configuring the table model limit should be included
		 * @return this Config instance
		 */
		public Config includeLimitMenu(boolean includeLimitMenu) {
			this.includeLimitMenu = includeLimitMenu;
			return this;
		}

		/**
		 * @param includeEntityViewer true if a {@link EntityViewer} action should be available in this table, triggered with CTRL-ALT-V.
		 * @return this Config instance
		 */
		public Config includeEntityViewer(boolean includeEntityViewer) {
			this.includeEntityViewer = includeEntityViewer;
			return this;
		}

		/**
		 * @param includeInspector true if a Query Inspector should be available in this table, triggered with CTRL-ALT-Q.
		 * @return this Config instance
		 */
		public Config includeInspector(boolean includeInspector) {
			this.includeInspector = includeInspector;
			return this;
		}

		/**
		 * @param includeSingleSelectionControl true if a 'Single Selection' control should be included in the popup menu
		 * @return this Config instance
		 */
		public Config includeSingleSelectionControl(boolean includeSingleSelectionControl) {
			this.includeSingleSelectionControl = includeSingleSelectionControl;
			return this;
		}

		/**
		 * @param includeToolBar true if a toolbar should be included on the south panel
		 * @return this Config instance
		 */
		public Config includeToolBar(boolean includeToolBar) {
			this.includeToolBar = includeToolBar;
			return this;
		}

		/**
		 * @param includeAddControl true if an Add control should be included if an edit panel is available
		 * @return this Config instance
		 */
		public Config includeAddControl(boolean includeAddControl) {
			this.includeAddControl = includeAddControl;
			return this;
		}

		/**
		 * @param includeEditControl true if an Edit control should be included if an edit panel is available
		 * @return this Config instance
		 */
		public Config includeEditControl(boolean includeEditControl) {
			this.includeEditControl = includeEditControl;
			return this;
		}

		/**
		 * @param includeEditAttributeControl true if an 'Edit' attribute control should be included
		 * @return this Config instance
		 * @see #editAttributeSelection(SelectionView)
		 */
		public Config includeEditAttributeControl(boolean includeEditAttributeControl) {
			this.includeEditAttributeControl = includeEditAttributeControl;
			return this;
		}

		/**
		 * @param columnSelection specifies how columns are selected
		 * @return this Config instance
		 */
		public Config columnSelection(SelectionView columnSelection) {
			this.columnSelection = requireNonNull(columnSelection);
			return this;
		}

		/**
		 * @param autoResizeModeSelection specifies how auto-resize-mode is selected
		 * @return this Config instance
		 */
		public Config autoResizeModeSelection(SelectionView autoResizeModeSelection) {
			this.autoResizeModeSelection = requireNonNull(autoResizeModeSelection);
			return this;
		}

		/**
		 * @param editAttributeSelection specifies how attribute selection is presented selected when editing the selected records
		 * @return this Config instance
		 */
		public Config editAttributeSelection(SelectionView editAttributeSelection) {
			this.editAttributeSelection = requireNonNull(editAttributeSelection);
			return this;
		}

		/**
		 * @param controlKey the control key
		 * @param keyStroke provides access to the {@link Value} controlling the keyStroke for the given control
		 * @return this Config instance
		 */
		public Config keyStroke(ControlKey<?> controlKey, Consumer<Value<KeyStroke>> keyStroke) {
			requireNonNull(keyStroke).accept(controlMap.keyStroke(controlKey));
			return this;
		}

		/**
		 * By default, all attributes are editable via the table popup menu or the {@link ControlKeys#EDIT_ATTRIBUTE} control,
		 * use this method to exclude one or more attributes from being editable.
		 * @param attributes provides this tables editable attribute value set
		 * @return this Config instance
		 */
		public Config editable(Consumer<ValueSet<Attribute<?>>> attributes) {
			requireNonNull(attributes).accept(this.editable);
			return this;
		}

		/**
		 * @param confirmDelete whether to confirm before deleting
		 * @return this Config instance
		 * @see #deleteConfirmer(Confirmer)
		 * @see #CONFIRM_DELETE
		 */
		public Config confirmDelete(boolean confirmDelete) {
			this.confirmDelete = confirmDelete;
			return this;
		}

		/**
		 * @param deleteConfirmer the delete confirmer
		 * @return this Config instance
		 * @see #confirmDelete(boolean)
		 */
		public Config deleteConfirmer(Confirmer deleteConfirmer) {
			this.deleteConfirmer = requireNonNull(deleteConfirmer);
			return this;
		}

		/**
		 * @param confirmUpdate whether to confirm before updating the entities edited via {@link EntityTablePanel#editAttribute(Attribute)}
		 * @return this Config instance
		 * @see #updateConfirmer(Confirmer)
		 * @see #CONFIRM_UPDATE
		 */
		public Config confirmUpdate(boolean confirmUpdate) {
			this.confirmUpdate = confirmUpdate;
			return this;
		}

		/**
		 * @param updateConfirmer the update confirmer, receiving the entities the edit modifies
		 * @return this Config instance
		 * @see #confirmUpdate(boolean)
		 */
		public Config updateConfirmer(Confirmer updateConfirmer) {
			this.updateConfirmer = requireNonNull(updateConfirmer);
			return this;
		}

		/**
		 * Sets the component factory for the given attribute, used when editing entities via {@link EntityTablePanel#editAttribute(Attribute)}.
		 * @param attribute the attribute
		 * @param editComponent the edit component factory
		 * @param <C> the component type
		 * @param <T> the value type
		 * @param <A> the attribute type
		 * @return this Config instance
		 */
		public <C extends JComponent, T, A extends Attribute<T>> Config editComponent(A attribute,
																																									EditComponent<C, T> editComponent) {
			entityDefinition.attributes().definition(attribute);
			editComponents.put(attribute, requireNonNull(editComponent));
			return this;
		}

		/**
		 * Sets the cell editor for the given attribute
		 * @param attribute the attribute
		 * @param cellEditor the cell editor
		 * @param <T> the value type
		 * @param <A> the attribute type
		 * @return this Config instance
		 * @see FilterTable.Builder#cellEditor(Object, FilterTableCellEditor)
		 */
		public <T, A extends Attribute<T>> Config cellEditor(A attribute, FilterTableCellEditor<?, T> cellEditor) {
			entityDefinition.attributes().definition(attribute);
			tableBuilder.cellEditor(attribute, requireNonNull(cellEditor));
			return this;
		}

		/**
		 * Overridden by {@link #cellEditor(Attribute, FilterTableCellEditor)}.
		 * @param cellEditors the cell editor factory
		 * @return this Config instance
		 * @see FilterTable.Builder#cellRenderers(FilterTableCellRenderer.Factory)
		 */
		public Config cellEditors(FilterTableCellEditor.Factory<Entity, Attribute<?>> cellEditors) {
			tableBuilder.cellEditors(requireNonNull(cellEditors));
			return this;
		}

		/**
		 * Sets the cell renderer for the given attribute
		 * @param attribute the attribute
		 * @param renderer provided with the cell renderer builder for configuring
		 * @param <T> the value type
		 * @param <A> the attribute type
		 * @return this Config instance
		 * @see FilterTable.Builder#cellRenderer(Object, Class, Consumer)
		 */
		public <T, A extends Attribute<T>> Config cellRenderer(A attribute,
																													 Consumer<FilterTableCellRenderer.Builder<Entity, Attribute<?>, T>> renderer) {
			AttributeDefinition<T> attributeDefinition = entityDefinition.attributes().definition(attribute);
			requireNonNull(renderer);
			tableBuilder.cellRenderer(attribute, attribute.type().get(), builder -> {
				EntityTableCellRenderers.configure(attributeDefinition, builder);
				renderer.accept(builder);
			});
			return this;
		}

		/**
		 * Overridden by {@link #cellRenderer(Attribute, Consumer)}.
		 * @param cellRenderers the cell renderer factory
		 * @return this Config instance
		 * @see FilterTable.Builder#cellRenderers(FilterTableCellRenderer.Factory)
		 */
		public Config cellRenderers(EntityTableCellRenderers cellRenderers) {
			tableBuilder.cellRenderers(cellRenderers);
			return this;
		}

		/**
		 * @param columns called to configure each column builder
		 * @return this builder instance
		 */
		public Config columns(Consumer<FilterTableColumn.Builder<Attribute<?>>> columns) {
			tableBuilder.columns(columns);
			return this;
		}

		/**
		 * Configures the filter panels, a {@link ColumnConditionPanel} for each filter, the filters themselves unaffected.
		 * Replaces any previous configuration, the configuration validated when the panel is instantiated.
		 * @param filters configures the filter panels
		 * @return this Config instance
		 * @see FilterTable.Builder#filters(Consumer)
		 * @see FilterTable#filters()
		 * @see #filters(TableConditionPanel.Factory)
		 */
		public Config filters(Consumer<TableConditionPanel.Panels<Attribute<?>>> filters) {
			tableBuilder.filters(filters);
			return this;
		}

		/**
		 * Specifies the factory creating the filter panel, {@link FilterTable#filters()},
		 * {@link FilterTableConditionPanel#filterTableConditionPanel} by default.
		 * @param filters the factory creating the filter panel
		 * @return this Config instance
		 * @see #filters(Consumer)
		 * @see FilterTable.Builder#filters(TableConditionPanel.Factory)
		 */
		public Config filters(TableConditionPanel.Factory<Attribute<?>> filters) {
			tableBuilder.filters(filters);
			return this;
		}

		/**
		 * @param referentialIntegrityErrorHandling the action to take on a referential integrity error on delete
		 * @return this Config instance
		 */
		public Config referentialIntegrityErrorHandling(ReferentialIntegrityErrorHandling referentialIntegrityErrorHandling) {
			this.referentialIntegrityErrorHandling = requireNonNull(referentialIntegrityErrorHandling);
			return this;
		}

		/**
		 * @param refreshButtonVisible the refresh button visible setting
		 * @return this Config instance
		 */
		public Config refreshButtonVisible(RefreshButtonVisible refreshButtonVisible) {
			this.refreshButtonVisible = requireNonNull(refreshButtonVisible);
			return this;
		}

		/**
		 * @param statusMessage the function used for creating the table status message
		 * @return this Config instance
		 */
		public Config statusMessage(Function<SwingEntityTableModel, String> statusMessage) {
			this.statusMessage = requireNonNull(statusMessage);
			return this;
		}

		/**
		 * @param refreshProgressBar controls whether an indeterminate progress bar should be shown while the model is refreshing
		 * @return this Config instance
		 * @see #REFRESH_PROGRESS_BAR
		 */
		public Config refreshProgressBar(boolean refreshProgressBar) {
			this.refreshProgressBar = refreshProgressBar;
			return this;
		}

		/**
		 * @param refreshProgressBarDelay controls the delay before the refresh progress bar is shown, if enabled
		 * @return this Config instance
		 * @see #refreshProgressBar(boolean)
		 * @see #REFRESH_PROGRESS_BAR_DELAY
		 */
		public Config refreshProgressBarDelay(int refreshProgressBarDelay) {
			this.refreshProgressBarDelay = refreshProgressBarDelay;
			return this;
		}

		/**
		 * Specifies whether the values of hidden columns are excluded when querying data
		 * @return this Config instance
		 * @see #EXCLUDE_HIDDEN_COLUMNS
		 */
		public Config excludeHiddenColumns(boolean excludeHiddenColumns) {
			this.excludeHiddenColumns = excludeHiddenColumns;
			return this;
		}

		/**
		 * Specifies whether the table search field is included on the south panel.
		 * <p>Has no effect if south panel is not included.
		 * @return this Config instance
		 * @see #includeSouthPanel(boolean)
		 */
		public Config includeSearchField(boolean includeSearchField) {
			this.includeSearchField = includeSearchField;
			return this;
		}

		/**
		 * Specifies whether the status panel is included on the south panel,
		 * that is, the one displaying statistics on the number of rows in the table,
		 * selected, excluded etc.
		 * <p>Has no effect if south panel is not included.
		 * @return this Config instance
		 * @see #includeSouthPanel(boolean)
		 */
		public Config includeStatusPanel(boolean includeStatusPanel) {
			this.includeStatusPanel = includeStatusPanel;
			return this;
		}

		/**
		 * Specifies whether the add entity dialog is closed after each insert, or if it should stay open.
		 * <p>Default false.
		 * <p>Has no effect if the Add control is not enabled.
		 * @return this Config instance
		 * @see #includeAddControl(boolean)
		 * @see AddEntityDialogBuilder#closeDialog(boolean)
		 */
		public Config closeAddDialog(boolean closeAddDialog) {
			this.closeAddDialog = closeAddDialog;
			return this;
		}

		private ControlKey<?> popupMenuEditAttributeControl() {
			return editAttributeSelection == SelectionView.MENU ?
							EDIT_ATTRIBUTE_CONTROLS :
							EDIT_ATTRIBUTE;
		}

		private FilterTable<Entity, Attribute<?>> buildTable() {
			FilterTable<Entity, Attribute<?>> filterTable = tableBuilder
							// this panel lays out the filter panel itself, below the table
							.filters(Filters.NONE)
							.build();
			filterTable.addFocusListener(new TableFocusedListener(tablePanel));
			configureConditionIndicator(filterTable);
			tableBuilder = null;

			return filterTable;
		}

		private void configureConditionIndicator(FilterTable<Entity, Attribute<?>> filterTable) {
			filterTable.columns().all().stream()
							.map(TableColumn::getCellRenderer)
							.filter(FilterTableCellRenderer.class::isInstance)
							.map(renderer -> (FilterTableCellRenderer<?, ?, ?>) renderer)
							.flatMap(renderer -> renderer.customizers().stream())
							.filter(ConditionIndicator.class::isInstance)
							.map(ConditionIndicator.class::cast)
							.forEach(customizer -> customizer.enabled = conditionIndicator);
			filterTable.columns().all().stream()
							.map(TableColumn::getHeaderRenderer)
							.filter(EntityTableHeaderRenderer.class::isInstance)
							.map(EntityTableHeaderRenderer.class::cast)
							.forEach(renderer -> renderer.conditionIndicator = conditionIndicator);
		}

		private Collection<Attribute<?>> editableAttributes() {
			List<Column<?>> updatableColumns = entityDefinition.columns().definitions().stream()
							.filter(ColumnDefinition::updatable)
							.filter(ColumnDefinition::selected)// Required for modified() and optimistic locking
							.filter(column -> (!column.primaryKey() || !column.generated()))
							.map(ColumnDefinition::attribute)
							.collect(toList());
			EntityDefinition.ForeignKeys foreignKeys = entityDefinition.foreignKeys();
			updatableColumns.removeIf(foreignKeys::contains);
			List<Attribute<?>> updatable = new ArrayList<>(updatableColumns);
			for (ForeignKey foreignKey : entityDefinition.foreignKeys().get()) {
				if (foreignKeys.updatable(foreignKey)) {
					updatable.add(foreignKey);
				}
			}

			return updatable;
		}

		private static final class EditMenuAttributeValidator implements Value.Validator<Set<Attribute<?>>> {

			private final EntityDefinition entityDefinition;

			private EditMenuAttributeValidator(EntityDefinition entityDefinition) {
				this.entityDefinition = entityDefinition;
			}

			@Override
			public void validate(Set<Attribute<?>> attributes) {
				//validate that the attributes exists
				attributes.forEach(attribute -> entityDefinition.attributes().definition(attribute));
			}
		}
	}

	private static final class EntityTableHeaderRenderers implements FilterTableHeaderRenderer.Factory<Entity, Attribute<?>> {

		@Override
		public FilterTableHeaderRenderer create(Attribute<?> attribute, FilterTable<Entity, Attribute<?>> table) {
			return new EntityTableHeaderRenderer(requireNonNull(attribute), requireNonNull(table));
		}
	}

	private static final class EntityTableHeaderRenderer implements FilterTableHeaderRenderer {

		private static final FilterTableHeaderRenderer.Factory<Entity, Attribute<?>> DEFAULT_FACTORY = FilterTableHeaderRenderer.factory();

		private final TableCellRenderer wrappedRenderer;
		private final FilterTableColumn<Attribute<?>> tableColumn;
		private final EntityConditions conditions;

		private boolean conditionIndicator;

		private EntityTableHeaderRenderer(Attribute<?> attribute, FilterTable<Entity, Attribute<?>> table) {
			this.wrappedRenderer = DEFAULT_FACTORY.create(attribute, table);
			this.tableColumn = table.columns().get(attribute);
			this.conditions = ((SwingEntityTableModel) table.model()).query().conditions();
		}

		@Override
		public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
																									 boolean hasFocus, int row, int column) {
			Component component = wrappedRenderer.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
			boolean useBoldFont = false;
			if (conditionIndicator) {
				ConditionModel<?> conditionModel = conditions.get().get(tableColumn.identifier());
				if (conditionModel != null) {
					useBoldFont = conditionModel.enabled().is();
				}
			}
			Font defaultFont = component.getFont();
			component.setFont(useBoldFont ? defaultFont.deriveFont(defaultFont.getStyle() | Font.BOLD) : defaultFont);

			return component;
		}
	}

	private static final class EntitySummaryValuesFactory implements SummaryValues.Factory<Attribute<?>> {

		private final EntityDefinition entityDefinition;
		private final SwingFilterTableModel<?, Attribute<?>> tableModel;

		private EntitySummaryValuesFactory(EntityDefinition entityDefinition, SwingFilterTableModel<?, Attribute<?>> tableModel) {
			this.entityDefinition = requireNonNull(entityDefinition);
			this.tableModel = requireNonNull(tableModel);
		}

		@Override
		public <T extends Number> Optional<SummaryValues<T>> create(Attribute<?> identifier, Format format) {
			AttributeDefinition<?> definition = entityDefinition.attributes().definition(identifier);
			if (definition instanceof ValueAttributeDefinition<?>) {
				ValueAttributeDefinition<?> attributeDefinition = (ValueAttributeDefinition<?>) definition;
				if (identifier.type().isNumeric() && attributeDefinition.items().isEmpty()) {
					return Optional.of(FilterTable.summaryValues(identifier, tableModel, format));
				}
			}

			return Optional.empty();
		}
	}

	private static final class EntityCellEditable implements BiPredicate<Entity, Attribute<?>> {

		private final Entities entities;

		private EntityCellEditable(Entities entities) {
			this.entities = entities;
		}

		@Override
		public boolean test(Entity entity, Attribute<?> attribute) {
			if (attribute instanceof ForeignKey) {
				EntityDefinition entityDefinition = entities.definition(((ForeignKey) attribute).referencedType());
				if (entityDefinition.columns().searchable().isEmpty() && !entityDefinition.smallDataset()) {
					// Neither EntitySearchField nor EntityComboBox can be created for editing
					return false;
				}
			}

			return true;
		}
	}

	private static final class ComponentAvailableValidator implements Value.Validator<Boolean> {

		private final @Nullable JComponent component;
		private final String panelType;

		private ComponentAvailableValidator(@Nullable JComponent component, String panelType) {
			this.component = component;
			this.panelType = panelType;
		}

		@Override
		public void validate(Boolean visible) throws IllegalArgumentException {
			if (visible && component == null) {
				throw new IllegalArgumentException("No " + panelType + " panel available");
			}
		}
	}

	private static final class DefaultStatusMessage implements Function<SwingEntityTableModel, String> {

		private static final NumberFormat FORMAT = NumberFormat.getIntegerInstance();

		@Override
		public String apply(SwingEntityTableModel tableModel) {
			int rowCount = tableModel.items().included().size();
			int excludedCount = tableModel.items().excluded().size();
			if (rowCount == 0 && excludedCount == 0) {
				return "";
			}
			int selectionCount = tableModel.selection().count();
			int totalCount = rowCount + excludedCount;
			boolean limited = tableModel.query().limit().is(totalCount);
			StringBuilder builder = new StringBuilder();
			if (limited) {
				builder.append(MESSAGES.getString("limited_to")).append(" ");
			}
			builder.append(FORMAT.format(totalCount));
			if (selectionCount > 0 || excludedCount > 0) {
				builder.append(" (");
				if (excludedCount > 0) {
					if (rowCount > 0 && limited) {
						builder.append(FORMAT.format(rowCount)).append(" - ");
					}
					builder.append(FORMAT.format(excludedCount)).append(" ").append(MESSAGES.getString("filtered"));
				}
				if (selectionCount > 0) {
					if (excludedCount > 0) {
						builder.append(" - ");
					}
					builder.append(FORMAT.format(selectionCount)).append(" ").append(MESSAGES.getString("selected"));
				}
				builder.append(")");
			}

			return builder.toString();
		}
	}

	private final class TablePanel extends JPanel {

		private final JPanel tableSouthPanel = new JPanel(new BorderLayout());

		private TablePanel() {
			super(new BorderLayout());
			add(tableScrollPane, BorderLayout.CENTER);
			add(tableSouthPanel, BorderLayout.SOUTH);
		}

		private void initialize() {
			if (includeToggleSummaryPanelControl()) {
				summaryPanel = createSummaryPanel();
				if (summaryPanel != null) {
					summaryPanelScrollPane = createLinkedScrollPane(summaryPanel);
					summaryPanelScrollPane.setVisible(false);
					tableSouthPanel.add(summaryPanelScrollPane, BorderLayout.NORTH);
				}
			}
			if (configuration.includeFilters) {
				filterPanelScrollPane = createLinkedScrollPane(table.filters());
				table.filters().view().addConsumer(this::filterViewChanged);
				if (table.filters().view().isNot(HIDDEN)) {
					tableSouthPanel.add(filterPanelScrollPane, BorderLayout.SOUTH);
				}
			}
		}

		private void conditionViewChanged(ConditionView conditionView) {
			initializeConditionPanel();
			refreshButtonToolBar.setVisible(configuration.refreshButtonVisible == RefreshButtonVisible.ALWAYS
							|| conditionView != HIDDEN);
			if (conditionView == HIDDEN) {
				remove(conditionPanelScrollPane);
			}
			else {
				add(conditionPanelScrollPane, BorderLayout.NORTH);
			}
			revalidate();
		}

		private void initializeConditionPanel() {
			if (conditionPanelScrollPane == null) {
				conditionPanelScrollPane = createLinkedScrollPane(tableConditionPanel);
				if (tableConditionPanel.view().isNot(HIDDEN)) {
					tablePanel.add(conditionPanelScrollPane, BorderLayout.NORTH);
				}
				refreshButtonToolBar.setVisible(configuration.refreshButtonVisible == RefreshButtonVisible.ALWAYS
								|| tableConditionPanel.view().isNot(HIDDEN));
			}
		}

		private JScrollPane createLinkedScrollPane(JComponent componentToScroll) {
			return Components.scrollPane()
							.view(componentToScroll)
							.horizontalScrollBarPolicy(HORIZONTAL_SCROLLBAR_NEVER)
							.verticalScrollBarPolicy(VERTICAL_SCROLLBAR_NEVER)
							.followHorizontal(tableScrollPane)
							.build();
		}

		private void filterViewChanged(ConditionView conditionView) {
			if (conditionView == HIDDEN) {
				tableSouthPanel.remove(filterPanelScrollPane);
			}
			else {
				tableSouthPanel.add(filterPanelScrollPane, BorderLayout.SOUTH);
			}
			revalidate();
		}

		private @Nullable FilterTableColumnComponentPanel<Attribute<?>> createSummaryPanel() {
			Map<Attribute<?>, JComponent> columnSummaryPanels = createColumnSummaryPanels();
			if (columnSummaryPanels.isEmpty()) {
				return null;
			}

			return filterTableColumnComponentPanel(table.columns(), columnSummaryPanels);
		}

		private Map<Attribute<?>, JComponent> createColumnSummaryPanels() {
			Map<Attribute<?>, JComponent> components = new HashMap<>();
			table.columns().all().forEach(column ->
							table.summaries().get(column.identifier())
											.ifPresent(columnSummaryModel ->
															components.put(column.identifier(), columnSummaryPanel(columnSummaryModel,
																			horizontalAlignment(column.getCellRenderer())))));

			return components;
		}

		private int horizontalAlignment(TableCellRenderer cellRenderer) {
			if (cellRenderer instanceof DefaultTableCellRenderer) {
				return ((DefaultTableCellRenderer) cellRenderer).getHorizontalAlignment();
			}

			return SwingConstants.CENTER;
		}
	}

	private final class SouthPanel extends JPanel {

		private SouthPanel() {
			super(new BorderLayout());
			if (configuration.includeSearchField || configuration.includeStatusPanel) {
				add(centerComponent(), BorderLayout.CENTER);
			}
			add(refreshButtonToolBar, BorderLayout.WEST);
			if (configuration.includeToolBar) {
				JToolBar southToolBar = createToolBar();
				if (southToolBar != null) {
					add(southToolBar, BorderLayout.EAST);
				}
			}
		}

		@Override
		public void updateUI() {
			super.updateUI();
			Utilities.updateUI(statusPanel);
		}

		private JComponent centerComponent() {
			if (configuration.includeStatusPanel && configuration.includeSearchField) {
				return Components.splitPane()
								.continuousLayout(true)
								.leftComponent(Components.panel()
												.layout(new GridBagLayout())
												.add(table.searchField(), createHorizontalFillConstraints()))
								.rightComponent(statusPanel())
								.build();
			}
			if (configuration.includeStatusPanel) {
				return statusPanel();
			}

			return Components.splitPane()
							.continuousLayout(true)
							.leftComponent(Components.panel()
											.layout(new GridBagLayout())
											.add(table.searchField(), createHorizontalFillConstraints()))
							.rightComponent(new JLabel())
							.build();
		}

		private StatusPanel statusPanel() {
			if (statusPanel == null) {
				statusPanel = new StatusPanel();
			}

			return statusPanel;
		}

		private @Nullable JToolBar createToolBar() {
			Controls toolbarControls = toolBarLayout.create(configuration.controlMap);
			if (toolbarControls == null || toolbarControls.size() == 0) {
				return null;
			}

			return toolBar()
							.controls(toolbarControls)
							.floatable(false)
							.rollover(true)
							.build();
		}
	}

	private final class StatusPanel extends JPanel {

		private final Value<String> statusMessage = Value.builder()
						.nonNull("")
						.value(configuration.statusMessage.apply(model))
						.build();
		private final JLabel label = Components.label()
						.text(statusMessage)
						.horizontalAlignment(SwingConstants.CENTER)
						.build();
		private final JProgressBar progressBar = Components.progressBar()
						.indeterminate(true)
						.string(MESSAGES.getString("refreshing"))
						.stringPainted(true)
						.build();
		private final JPanel progressPanel = Components.panel()
						.layout(new GridBagLayout())
						.add(progressBar, createHorizontalFillConstraints())
						.build();
		private @Nullable DelayedAction showProgressBarAction;

		private StatusPanel() {
			super(new BorderLayout());
			add(label, BorderLayout.CENTER);
			model.items().refresher().active().addConsumer(this::refresherActive);
			model.selection().adjusting().addListener(this::updateStatusMessage);
			model.items().included().addListener(this::updateStatusMessage);
			model.items().excluded().addListener(this::updateStatusMessage);
			if (configuration.includeLimitMenu) {
				setComponentPopupMenu(menu()
								.control(Control.builder()
												.command(this::configureLimit)
												.caption(MESSAGES.getString("row_limit"))
												.build())
								.buildPopupMenu());
				addMouseListener(new ConfigureLimit());
			}
		}

		@Override
		public void updateUI() {
			super.updateUI();
			Utilities.updateUI(label, progressBar, progressPanel);
		}

		private void configureLimit() {
			model.query().limit().set(Dialogs.input()
							.component(integerField()
											.value(model.query().limit().get())
											.selectAllOnFocusGained(true)
											.grouping(true)
											.minimum(0)
											.columns(6))
							.title(MESSAGES.getString("row_limit"))
							.owner(EntityTablePanel.this)
							.validator(new LimitValidator())
							.show());
		}

		private void updateStatusMessage() {
			statusMessage.set(configuration.statusMessage.apply(model));
		}

		private void refresherActive(boolean refresherActive) {
			if (configuration.refreshProgressBar) {
				if (refresherActive) {
					showProgressBarDelayed();
				}
				else {
					hideProgressBar();
				}
			}
		}

		private void showProgressBarDelayed() {
			showProgressBarAction = delayedAction(() -> {
				removeAll();
				add(progressPanel, BorderLayout.CENTER);
				revalidate();
				repaint();
			}, configuration.refreshProgressBarDelay);
		}

		private void hideProgressBar() {
			cancelShowProgressBar();
			removeAll();
			add(label, BorderLayout.CENTER);
			revalidate();
			repaint();
		}

		private void cancelShowProgressBar() {
			if (showProgressBarAction != null) {
				showProgressBarAction.cancel();
				showProgressBarAction = null;
			}
		}

		private final class LimitValidator implements Predicate<Integer> {

			@Override
			public boolean test(Integer limit) {
				try {
					model.query().limit().validate(limit);
					return true;
				}
				catch (IllegalArgumentException e) {
					return false;
				}
			}
		}

		private final class ConfigureLimit extends MouseAdapter {

			@Override
			public void mouseClicked(MouseEvent e) {
				if (e.getClickCount() == 2 && isLeftMouseButton(e)) {
					configureLimit();
				}
			}
		}
	}

	private static class TableFocusedListener implements FocusListener {

		private final EntityTablePanel tablePanel;

		private TableFocusedListener(EntityTablePanel tablePanel) {
			this.tablePanel = tablePanel;
		}

		@Override
		public void focusGained(FocusEvent e) {
			tablePanel.tableFocused.set(true);
		}

		@Override
		public void focusLost(FocusEvent e) {
			tablePanel.tableFocused.set(false);
		}
	}
}
