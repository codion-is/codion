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
 * Copyright (c) 2010 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.common.ui.component.table;

import is.codion.common.i18n.Messages;
import is.codion.common.model.component.table.FilterTableModel.TableColumns;
import is.codion.common.model.component.table.FilterTableSort.ColumnSortOrder;
import is.codion.common.model.condition.ConditionModel;
import is.codion.common.model.filter.SortOrder;
import is.codion.common.model.summary.SummaryModel.SummaryValues;
import is.codion.common.model.summary.TableSummaryModel;
import is.codion.common.reactive.event.Event;
import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.sensor.Sensor;
import is.codion.common.reactive.signal.Signal;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.Text;
import is.codion.common.utilities.item.Item;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.common.utilities.resource.MessageBundle;
import is.codion.swing.common.model.component.list.FilterListSelection;
import is.codion.swing.common.model.component.table.SwingFilterTableModel;
import is.codion.swing.common.model.component.text.DocumentAdapter;
import is.codion.swing.common.ui.Utilities;
import is.codion.swing.common.ui.ancestor.Ancestor;
import is.codion.swing.common.ui.border.Borders;
import is.codion.swing.common.ui.component.Components;
import is.codion.swing.common.ui.component.builder.AbstractComponentBuilder;
import is.codion.swing.common.ui.component.builder.ComponentBuilder;
import is.codion.swing.common.ui.component.table.ColumnConditionPanel.ConditionComponents;
import is.codion.swing.common.ui.component.table.ConditionPanel.ConditionView;
import is.codion.swing.common.ui.component.table.FilterTableColumn.DefaultFilterTableColumnBuilder;
import is.codion.swing.common.ui.component.table.FilterTableSearchModel.Results;
import is.codion.swing.common.ui.component.table.FilterTableSearchModel.RowColumn;
import is.codion.swing.common.ui.component.value.ComponentValue;
import is.codion.swing.common.ui.control.CommandControl;
import is.codion.swing.common.ui.control.Control;
import is.codion.swing.common.ui.control.Control.ActionCommand;
import is.codion.swing.common.ui.control.ControlKey;
import is.codion.swing.common.ui.control.ControlMap;
import is.codion.swing.common.ui.control.Controls;
import is.codion.swing.common.ui.control.ToggleControl;
import is.codion.swing.common.ui.dialog.Dialogs;
import is.codion.swing.common.ui.key.KeyEvents;

import org.jspecify.annotations.Nullable;

import javax.swing.Action;
import javax.swing.DefaultCellEditor;
import javax.swing.DefaultListSelectionModel;
import javax.swing.DropMode;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.LayoutFocusTraversalPolicy;
import javax.swing.ListSelectionModel;
import javax.swing.RepaintManager;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.ChangeEvent;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableColumn;
import javax.swing.table.TableColumnModel;
import javax.swing.table.TableModel;
import javax.swing.text.JTextComponent;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FocusTraversalPolicy;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.text.Format;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EventObject;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static is.codion.common.model.summary.TableSummaryModel.tableSummaryModel;
import static is.codion.common.utilities.Configuration.*;
import static is.codion.common.utilities.item.Item.item;
import static is.codion.common.utilities.resource.MessageBundle.messageBundle;
import static is.codion.swing.common.ui.component.Components.borderLayoutPanel;
import static is.codion.swing.common.ui.component.Components.itemComboBox;
import static is.codion.swing.common.ui.component.table.DefaultFilterTableCellRenderer.paintBackground;
import static is.codion.swing.common.ui.component.table.FilterTable.ControlKeys.*;
import static is.codion.swing.common.ui.control.Control.command;
import static is.codion.swing.common.ui.control.ControlMap.controlMap;
import static is.codion.swing.common.ui.key.KeyEvents.MENU_SHORTCUT_MASK;
import static is.codion.swing.common.ui.key.KeyEvents.keyStroke;
import static java.awt.event.ActionEvent.ACTION_PERFORMED;
import static java.awt.event.InputEvent.ALT_DOWN_MASK;
import static java.awt.event.InputEvent.SHIFT_DOWN_MASK;
import static java.awt.event.KeyEvent.*;
import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;
import static java.util.ResourceBundle.getBundle;
import static java.util.stream.Collectors.toList;
import static javax.swing.KeyStroke.getKeyStrokeForEvent;

/**
 * A JTable implementation for {@link SwingFilterTableModel}.
 * Note that for the table header to display you must add this table to a JScrollPane.
 * Use {@link #builder()} for {@link Builder} instances.
 * @param <R> the type representing rows
 * @param <C> the type used to identify columns
 * @see #builder()
 */
public final class FilterTable<R, C> extends JTable {

	private static final MessageBundle MESSAGES =
					messageBundle(FilterTable.class, getBundle(FilterTable.class.getName()));

	/**
	 * Specifies the default table column resize mode for tables in the application
	 * <ul>
	 * <li>Value type: Integer (JTable.AUTO_RESIZE_*)
	 * <li>Default value: {@link JTable#AUTO_RESIZE_OFF}
	 * </ul>
	 */
	public static final PropertyValue<Integer> AUTO_RESIZE_MODE =
					integerValue(FilterTable.class.getName() + ".autoResizeMode", AUTO_RESIZE_OFF);

	/**
	 * Specifies whether columns can be rearranged
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	public static final PropertyValue<Boolean> COLUMN_REORDERING =
					booleanValue(FilterTable.class.getName() + ".columnReordering", true);

	/**
	 * Specifies whether columns can be resized
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	public static final PropertyValue<Boolean> COLUMN_RESIZING =
					booleanValue(FilterTable.class.getName() + ".columnResizing", true);

	/**
	 * Specifies whether column tooltips should be enabled
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	public static final PropertyValue<Boolean> COLUMN_TOOL_TIPS =
					booleanValue(FilterTable.class.getName() + ".columnToolTips", true);

	/**
	 * Specifies whether or not tables are always made large enough to fill the height of an enclosing viewport
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	public static final PropertyValue<Boolean> FILLS_VIEWPORT_HEIGHT =
					booleanValue(FilterTable.class.getName() + ".fillsViewportHeight", true);

	/**
	 * Specifies whether alternating row backgrounds are painted below the table data to fill the viewport.
	 * Note that this relies on tables filling their viewport height, see {@link #FILLS_VIEWPORT_HEIGHT}
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 * @see Builder#fillsViewportHeight(boolean)
	 */
	public static final PropertyValue<Boolean> ROWS_FILL_VIEWPORT =
					booleanValue(FilterTable.class.getName() + ".rowsFillViewport", false);

	/**
	 * Specifies whether the table resizes the row being edited to fit the editor component. Only applicable to {@link FilterTableCellEditor}.
	 * <p>Note that once such an edit ends every row is set to the table row height, any row height set otherwise included.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	public static final PropertyValue<Boolean> RESIZE_ROW_TO_FIT_EDITOR =
					booleanValue(FilterTable.class.getName() + ".resizeRowToFitEditor", true);

	/**
	 * Specifies whether tables set their initial rowHeight according to the table font size.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 * @see #ROW_HEIGHT_FONT_PADDING
	 */
	public static final PropertyValue<Boolean> ROW_HEIGHT_FROM_FONT_SIZE =
					booleanValue(FilterTable.class.getName() + ".rowHeightFromFontSize", true);

	/**
	 * Specifies the number of pixels to add to the table font size to use as the initial table rowHeight.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 4
	 * </ul>
	 * @see #ROW_HEIGHT_FROM_FONT_SIZE
	 */
	public static final PropertyValue<Integer> ROW_HEIGHT_FONT_PADDING =
					integerValue(FilterTable.class.getName() + ".rowHeightFontPadding", 4);

	/**
	 * Specifies whether the table should stop and commit editing when it loses focus.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	public static final PropertyValue<Boolean> STOP_EDIT_ON_FOCUS_LOST =
					booleanValue(FilterTable.class.getName() + ".stopEditOnFocusLost", true);

	/**
	 * Specifies whether and where the table displays its filter panel, in the column header of its enclosing scroll pane.
	 * <ul>
	 * <li>Value type: {@link Filters}
	 * <li>Default value: {@link Filters#NONE}
	 * </ul>
	 * @see Builder#filters(Filters)
	 */
	public static final PropertyValue<Filters> FILTERS =
					enumValue(FilterTable.class.getName() + ".filters", Filters.class, Filters.NONE);

	/**
	 * The controls.
	 * <p>Note: CTRL in key stroke descriptions represents the platform menu shortcut key (CTRL on Windows/Linux, ⌘ on macOS).
	 */
	public static final class ControlKeys {

		/**
		 * Moves the selected column to the left.<br>
		 * Default key stroke: CTRL-SHIFT-LEFT
		 */
		public static final ControlKey<CommandControl> MOVE_COLUMN_LEFT = CommandControl.key("moveColumnLeft", keyStroke(VK_LEFT, MENU_SHORTCUT_MASK | SHIFT_DOWN_MASK));
		/**
		 * Moves the selected column to the right.<br>
		 * Default key stroke: CTRL-SHIFT-RIGHT
		 */
		public static final ControlKey<CommandControl> MOVE_COLUMN_RIGHT = CommandControl.key("moveColumnRight", keyStroke(VK_RIGHT, MENU_SHORTCUT_MASK | SHIFT_DOWN_MASK));
		/**
		 * Decreases the size of the selected column.<br>
		 * Default key stroke: ALT-LEFT
		 */
		public static final ControlKey<CommandControl> DECREASE_COLUMN_SIZE = CommandControl.key("decreaseColumnSize", keyStroke(VK_LEFT, ALT_DOWN_MASK));
		/**
		 * Increases the size of the selected column.<br>
		 * Default key stroke: ALT-RIGHT
		 */
		public static final ControlKey<CommandControl> INCREASE_COLUMN_SIZE = CommandControl.key("increaseColumnSize", keyStroke(VK_RIGHT, ALT_DOWN_MASK));
		/**
		 * Copy the selected cell contents to the clipboard.<br>
		 * Default key stroke: CTRL-ALT-C
		 */
		public static final ControlKey<CommandControl> COPY_CELL = CommandControl.key("copyCell", keyStroke(VK_C, MENU_SHORTCUT_MASK | ALT_DOWN_MASK));
		/**
		 * Copy the selected column contents to the clipboard.<br>
		 * Default key stroke: CTRL-ALT-SHIFT-C
		 */
		public static final ControlKey<CommandControl> COPY_COLUMN = CommandControl.key("copyColumn", keyStroke(VK_C, MENU_SHORTCUT_MASK | ALT_DOWN_MASK | SHIFT_DOWN_MASK));
		/**
		 * Toggles the sort on the selected column from {@link SortOrder#ASCENDING} to {@link SortOrder#DESCENDING} to {@link SortOrder#UNSORTED}.<br>
		 * Default key stroke: ALT-DOWN ARROW
		 */
		public static final ControlKey<CommandControl> TOGGLE_NEXT_SORT_ORDER = CommandControl.key("toggleNextSortOrder", keyStroke(VK_DOWN, ALT_DOWN_MASK));
		/**
		 * Toggles the sort on the selected column from {@link SortOrder#ASCENDING} to {@link SortOrder#UNSORTED} to {@link SortOrder#DESCENDING}.<br>
		 * Default key stroke: ALT-UP ARROW
		 */
		public static final ControlKey<CommandControl> TOGGLE_PREVIOUS_SORT_ORDER = CommandControl.key("togglePreviousSortOrder", keyStroke(VK_UP, ALT_DOWN_MASK));
		/**
		 * Toggles the sort on the selected column from {@link SortOrder#ASCENDING} to {@link SortOrder#DESCENDING} to {@link SortOrder#UNSORTED}, adding it to any already sorted columns.<br>
		 * Default key stroke: SHIFT-ALT-DOWN ARROW
		 */
		public static final ControlKey<CommandControl> TOGGLE_NEXT_SORT_ORDER_ADD = CommandControl.key("toggleNextSortOrderAdd", keyStroke(VK_DOWN, SHIFT_DOWN_MASK | ALT_DOWN_MASK));
		/**
		 * Toggles the sort on the selected column from {@link SortOrder#ASCENDING} to {@link SortOrder#UNSORTED} to {@link SortOrder#DESCENDING}, adding it to any already sorted columns.<br>
		 * Default key stroke: SHIFT-ALT-UP ARROW
		 */
		public static final ControlKey<CommandControl> TOGGLE_PREVIOUS_SORT_ORDER_ADD = CommandControl.key("togglePreviousSortOrderAdd", keyStroke(VK_UP, SHIFT_DOWN_MASK | ALT_DOWN_MASK));
		/**
		 * Moves the focus to the search field, if one is available.<br>
		 * Default key stroke: CTRL-F
		 * @see #createSearchField()
		 */
		public static final ControlKey<CommandControl> FOCUS_SEARCH_FIELD = CommandControl.key("focusSearchField", keyStroke(VK_F, MENU_SHORTCUT_MASK));

		private ControlKeys() {}
	}

	/**
	 * Specifies whether and where the table displays its filter panel, in the column header of its enclosing scroll pane.
	 * Note that a position below the table is not available, a scroll pane having no column footer.
	 * @see Builder#filters(Filters)
	 */
	public enum Filters {
		/**
		 * The table does not display the filter panel, lay out {@link FilterTable#filters()} manually.
		 */
		NONE,
		/**
		 * The filter panel is displayed above the table header.
		 */
		ABOVE_HEADER,
		/**
		 * The filter panel is displayed below the table header.
		 */
		BELOW_HEADER
	}

	/**
	 * Specifies whether to center the scrolled to row and or column.
	 */
	public enum CenterOnScroll {
		/**
		 * Centers the selected column, if possible.
		 */
		COLUMN,
		/**
		 * Centers the selected row, if possible.
		 */
		ROW,
		/**
		 * Centers both the selected column and row, if possible.
		 */
		BOTH,
		/**
		 * Centers neither the selected column nor row.
		 */
		NEITHER
	}

	private static final String SELECT = "select";
	//the JTable action bound to Escape
	private static final String CANCEL = "cancel";
	private static final String SELECT_COLUMNS = "select_columns";
	private static final String RESET = "reset";
	private static final String RESET_COLUMNS_DESCRIPTION = "reset_columns_description";
	private static final String SINGLE_SELECTION = "single_selection";
	private static final String AUTO_RESIZE = "auto_resize";
	private static final String TABLE_CELL_EDITOR = "tableCellEditor";
	private static final FocusTraversalPolicy EDITOR_FOCUS_TRAVERSAL_POLICY = new LayoutFocusTraversalPolicy();
	private static final List<Item<Integer>> AUTO_RESIZE_MODES = asList(
					item(AUTO_RESIZE_OFF, MESSAGES.getString("resize_off")),
					item(AUTO_RESIZE_NEXT_COLUMN, MESSAGES.getString("resize_next_column")),
					item(AUTO_RESIZE_SUBSEQUENT_COLUMNS, MESSAGES.getString("resize_subsequent_columns")),
					item(AUTO_RESIZE_LAST_COLUMN, MESSAGES.getString("resize_last_column")),
					item(AUTO_RESIZE_ALL_COLUMNS, MESSAGES.getString("resize_all_columns")));
	private static final int SEARCH_FIELD_MINIMUM_WIDTH = 100;
	private static final int COLUMN_RESIZE_AMOUNT = 10;
	private static final int MINIMUM_COLUMN_WIDTH = 75;
	private static final int HEADER_WIDTH_PADDING = 20;
	private static final ConditionComponents FILTER_COMPONENTS = new ConditionComponents() {};

	private final SwingFilterTableModel<R, C> tableModel;
	private final FilterTableSearchModel searchModel;
	private final TableSummaryModel<C> summaryModel;

	private final TableConditionPanel.Factory<C> filterPanelFactory;
	private final Map<C, ConditionPanel<?>> filterPanels;
	private final Signal<MouseEvent> doubleClicked = Signal.signal();
	private final Copy copy = new Copy();
	private final ScrollTo scrollTo = new ScrollTo();
	private final Value<Action> doubleClick;
	private final BiPredicate<? super R, ? super C> cellEditable;
	private final State sortable;
	private final State scrollToSelected;
	private final Value<CenterOnScroll> centerOnScroll;
	private final boolean scrollToAdded;
	private final boolean rowsFillViewport;
	private final int visibleRows;
	private final boolean fitColumnHeaders;
	private final Filters filters;
	final boolean columnToolTips;

	private final ControlMap controlMap;

	private @Nullable TableConditionPanel<C> filterPanel;
	private @Nullable JTextField searchField;
	//the row being edited, JTable keeping an edit by its index, see cancelMovedEdit()
	private @Nullable R edited;
	private boolean stoppingEdit = false;
	//a press ending an edit moved by as much as the rows the edit moved, with the rest of its clicks, see stopEditBeforePress()
	private int pressTranslation = 0;
	//the states of the auto resize mode toggle controls, shared by them, created on first use
	private @Nullable List<State> autoResizeModeStates;
	private @Nullable JPanel columnHeader;

	private FilterTable(DefaultBuilder<R, C> builder) {
		super(builder.tableModel, createColumnModel(builder), builder.tableModel.selection());
		this.tableModel = builder.tableModel;
		this.searchModel = new DefaultFilterTableSearchModel<>(tableModel, columns());
		this.summaryModel = tableSummaryModel(builder.summaryValuesFactory == null ?
						new DefaultSummaryValuesFactory() : builder.summaryValuesFactory);
		this.filterPanelFactory = builder.filterPanelFactory;
		this.filterPanels = ColumnConditionPanel.panels(tableModel.filters(), columns(), FILTER_COMPONENTS, builder.filterPanels);
		this.filterPanels.forEach(this::configureFilterPanel);
		this.filters = builder.filters;
		this.centerOnScroll = Value.builder()
						.nonNull(CenterOnScroll.NEITHER)
						.value(builder.centerOnScroll)
						.build();
		this.doubleClick = Value.nullable(builder.doubleClick);
		this.cellEditable = builder.cellEditable;
		this.scrollToSelected = State.state(builder.scrollToSelected);
		this.scrollToAdded = builder.scrollToAdded;
		this.columnToolTips = builder.columnToolTips;
		this.rowsFillViewport = builder.rowsFillViewport;
		this.visibleRows = builder.visibleRows;
		this.fitColumnHeaders = builder.fitColumnHeaders;
		this.sortable = State.state(builder.sortable);
		this.controlMap = builder.controlMap;
		this.controlMap.control(COPY_CELL).set(createCopyCellControl());
		this.controlMap.control(COPY_COLUMN).set(createCopyColumnControl());
		this.controlMap.control(TOGGLE_PREVIOUS_SORT_ORDER).set(createToggleSortOrderControl(true));
		this.controlMap.control(TOGGLE_NEXT_SORT_ORDER).set(createToggleSortOrderControl(false));
		this.controlMap.control(TOGGLE_PREVIOUS_SORT_ORDER_ADD).set(createToggleSortOrderAddControl(true));
		this.controlMap.control(TOGGLE_NEXT_SORT_ORDER_ADD).set(createToggleSortOrderAddControl(false));
		this.controlMap.control(FOCUS_SEARCH_FIELD).set(createFocusSearchFieldControl());
		CommandControl startEditing = Control.action(new StartEditing());
		builder.startEditKeyStrokes.forEach(keyStroke -> KeyEvents.builder()
						.keyStroke(keyStroke)
						.action(startEditing)
						.enable(this));
		if (builder.autoStartsEdit != null) {
			autoStartsEdit(builder.autoStartsEdit);
		}
		if (builder.surrendersFocusOnKeystroke != null) {
			setSurrendersFocusOnKeystroke(builder.surrendersFocusOnKeystroke);
		}
		if (builder.stopEditOnFocusLost) {
			putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
		}
		setFillsViewportHeight(builder.fillsViewportHeight);
		setSelectionMode(builder.selectionMode);
		setAutoResizeMode(builder.autoResizeMode);
		configureColumns(builder);
		configureTableHeader(builder);
		filters().view().set(builder.filterView);
		bindEvents(builder);
		addPropertyChangeListener(TABLE_CELL_EDITOR, new ResizeRowToFitEditor(builder.resizeRowToFitEditor));
		//once a change of the rows has completed, the events along the way showing the rows part way
		tableModel.items().included().addListener(this::cancelMovedEdit);
		if (builder.rowSelection != null) {
			setRowSelectionAllowed(builder.rowSelection);
		}
		if (builder.columnSelection != null) {
			setColumnSelectionAllowed(builder.columnSelection);
		}
		if (builder.cellSelection != null) {
			setCellSelectionEnabled(builder.cellSelection);
		}
		if (builder.rowHeight != null) {
			setRowHeight(builder.rowHeight);
		}
		if (builder.rowMargin != null) {
			setRowMargin(builder.rowMargin);
		}
		if (builder.intercellSpacing != null) {
			setIntercellSpacing(builder.intercellSpacing);
		}
		if (builder.gridColor != null) {
			setGridColor(builder.gridColor);
		}
		if (builder.showGrid != null) {
			setShowGrid(builder.showGrid);
		}
		if (builder.showHorizontalLines != null) {
			setShowHorizontalLines(builder.showHorizontalLines);
		}
		if (builder.showVerticalLines != null) {
			setShowVerticalLines(builder.showVerticalLines);
		}
		if (builder.dragEnabled != null) {
			setDragEnabled(builder.dragEnabled);
		}
		if (builder.dropMode != null) {
			setDropMode(builder.dropMode);
		}
	}

	@Override
	public void updateUI() {
		super.updateUI();
		Utilities.updateUI(getTableHeader(), searchField, filterPanel, columnHeader);
		Utilities.updateUI(columns().hidden().columns().stream()
						.flatMap(FilterTable::columnComponents)
						.collect(toList()));
		updateCellEditorUI();
	}

	/**
	 * Configures the enclosing scroll pane, displaying the filter panel below the table header
	 * in the column header of the scroll pane, in case this table displays its filters.
	 * @see Builder#filters(Filters)
	 */
	@Override
	protected void configureEnclosingScrollPane() {
		super.configureEnclosingScrollPane();
		if (filters != Filters.NONE) {
			Container parent = SwingUtilities.getUnwrappedParent(this);
			if (parent instanceof JViewport && parent.getParent() instanceof JScrollPane) {
				JScrollPane scrollPane = (JScrollPane) parent.getParent();
				JViewport viewport = scrollPane.getViewport();
				if (viewport != null && SwingUtilities.getUnwrappedView(viewport) == this) {
					scrollPane.setColumnHeaderView(columnHeader());
				}
			}
		}
	}

	@Override
	public SwingFilterTableModel<R, C> getModel() {
		return (SwingFilterTableModel<R, C>) super.getModel();
	}

	/**
	 * @return the table model
	 */
	public SwingFilterTableModel<R, C> model() {
		return getModel();
	}

	@Override
	public FilterTableColumnModel<C> getColumnModel() {
		return (FilterTableColumnModel<C>) super.getColumnModel();
	}

	/**
	 * @return the column model
	 */
	public FilterTableColumnModel<C> columns() {
		return getColumnModel();
	}

	@Override
	public void setModel(TableModel dataModel) {
		if (this.tableModel != null) {
			throw new IllegalStateException("Table model has already been set");
		}
		if (!(dataModel instanceof SwingFilterTableModel)) {
			throw new IllegalArgumentException("FilterTable model must be a SwingFilterTableModel instance");
		}
		List<R> selection = ((SwingFilterTableModel<R, C>) dataModel).selection().items().get();
		super.setModel(dataModel);
		if (!selection.isEmpty()) {
			((SwingFilterTableModel<R, C>) dataModel).selection().items().set(selection);
		}
	}

	@Override
	public boolean isCellEditable(int row, int column) {
		return super.isCellEditable(row, column) &&
						cellEditable.test(model().items().included().get(row),
										columns().columnAt(column).identifier());
	}

	@Override
	public boolean editCellAt(int row, int column, @Nullable EventObject event) {
		boolean editing = super.editCellAt(row, column, event);
		if (editing) {
			edited = tableModel.items().included().get(row);
			JComponent input = event instanceof KeyEvent ? inputComponent() : null;
			if (input instanceof JTextComponent) {
				//what is typed replaces the value
				((JTextComponent) input).selectAll();
			}
		}

		return editing;
	}

	@Override
	public void removeEditor() {
		edited = null;
		super.removeEditor();
	}

	@Override
	protected void processMouseEvent(MouseEvent event) {
		if (event.getID() == MouseEvent.MOUSE_PRESSED) {
			if (event.getClickCount() == 1) {
				pressTranslation = 0;
			}
			if (isEditing() && SwingUtilities.isLeftMouseButton(event)) {
				stopEditBeforePress(event);
			}
		}
		if (pressTranslation != 0 && event.getID() != MouseEvent.MOUSE_ENTERED && event.getID() != MouseEvent.MOUSE_EXITED) {
			event.translatePoint(0, pressTranslation);
		}
		super.processMouseEvent(event);
	}

	@Override
	protected boolean processKeyBinding(KeyStroke keyStroke, KeyEvent event, int condition, boolean pressed) {
		if (pressed && condition == WHEN_ANCESTOR_OF_FOCUSED_COMPONENT) {
			Object action = getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(keyStroke);
			if (isEditing()) {
				//the JDK actions read the lead cell before they end the edit, which may move the rows, so the edit is ended first
				if (action != null && !CANCEL.equals(action) && !getCellEditor().stopCellEditing()) {
					return true;
				}
			}
			else if (CANCEL.equals(action)) {
				//nothing to cancel, the action disabled, which the JTable takes as a key not bound and begins an edit with
				return false;
			}
		}

		if (super.processKeyBinding(keyStroke, event, condition, pressed)) {
			return true;
		}

		return condition == WHEN_ANCESTOR_OF_FOCUSED_COMPONENT && isEditing() && isFocusOwner() && processInputKeyBinding(keyStroke, event);
	}

	/**
	 * While keeping the focus during an edit, a {@link JTable} hands each key to the editor component, which does nothing
	 * with it when containing the one receiving the input, as a spinner or an input panel does, losing what is typed.
	 */
	private boolean processInputKeyBinding(KeyStroke keyStroke, KeyEvent event) {
		JComponent input = inputComponent();
		if (input == null || input == getEditorComponent()) {
			return false;
		}
		Object key = input.getInputMap(WHEN_FOCUSED).get(keyStroke);
		Action action = key == null ? null : input.getActionMap().get(key);

		return action != null && SwingUtilities.notifyAction(action, keyStroke, event, input, event.getModifiers());
	}

	/**
	 * @return the component receiving the input during an edit, the editor component or the one in it which would get the focus
	 */
	private @Nullable JComponent inputComponent() {
		Component component = EDITOR_FOCUS_TRAVERSAL_POLICY.getDefaultComponent((Container) getEditorComponent());

		return component instanceof JComponent ? (JComponent) component : null;
	}

	@Override
	public void editingStopped(@Nullable ChangeEvent event) {
		//the value set in the row being edited, the changes that causes not cancelling anything
		stoppingEdit = true;
		try {
			super.editingStopped(event);
		}
		finally {
			stoppingEdit = false;
		}
	}

	@Override
	public void setColumnModel(TableColumnModel columnModel) {
		if (this.columnModel != null) {
			throw new IllegalStateException("Column model has already been set");
		}
		if (!(columnModel instanceof FilterTableColumnModel)) {
			throw new IllegalArgumentException("FilterTable column model must be a FilterTableColumnModel instance");
		}
		super.setColumnModel(columnModel);
	}

	@Override
	public void setSelectionModel(ListSelectionModel selectionModel) {
		if (this.selectionModel != null) {
			throw new IllegalStateException("Selection model has already been set");
		}
		super.setSelectionModel(selectionModel);
	}

	@Override
	public Dimension getPreferredScrollableViewportSize() {
		Dimension preferred = super.getPreferredScrollableViewportSize();
		int preferredWidth = preferred.width;
		int preferredHeight = preferred.height;
		if (visibleRows > 0) {
			//the row height including the row margin
			preferredHeight = getRowHeight() * visibleRows;
		}
		if (fitColumnHeaders) {
			preferredWidth = super.getPreferredSize().width;
		}

		return new Dimension(preferredWidth, preferredHeight);
	}

	/**
	 * Selects what is under the mouse before the popup menu is shown, so that the popup menu actions apply to what
	 * was clicked, where a {@link JTable} leaves the selection as is: the cell under the mouse, unless already selected,
	 * the row when right of the last column, and nothing below the last row, clearing the selection.
	 * @param event the mouse event triggering the popup menu, null when triggered via the keyboard
	 * @return the popup menu location, null for the default one
	 */
	@Override
	public @Nullable Point getPopupLocation(@Nullable MouseEvent event) {
		if (event != null) {
			int row = rowAtPoint(event.getPoint());
			int column = columnAtPoint(event.getPoint());
			if (row < 0) {
				clearSelection();
			}
			else if (column < 0) {
				if (!isRowSelected(row)) {
					setRowSelectionInterval(row, row);
				}
			}
			else if (!isCellSelected(row, column)) {
				changeSelection(row, column, false, false);
			}
		}

		return super.getPopupLocation(event);
	}

	/**
	 * @return the filter {@link TableConditionPanel}
	 */
	public TableConditionPanel<C> filters() {
		if (filterPanel == null) {
			filterPanel = filterPanelFactory.create(tableModel.filters(), filterPanels, columns());
		}

		return filterPanel;
	}

	/**
	 * @return the search model
	 */
	public FilterTableSearchModel search() {
		return searchModel;
	}

	/**
	 * @return the summary model
	 */
	public TableSummaryModel<C> summaries() {
		return summaryModel;
	}

	/**
	 * @return the search field
	 */
	public JTextField searchField() {
		if (searchField == null) {
			searchField = createSearchField();
		}

		return searchField;
	}

	/**
	 * @return the {@link JViewport} parent of this table, an empty {@link Optional} if none exists
	 */
	public Optional<JViewport> viewport() {
		return Ancestor.ofType(JViewport.class).of(this).optional();
	}

	/**
	 * <p>The {@link Action} is only triggered if enabled.
	 * <p>The {@link ActionEvent} propagated when this action is performed, contains the associated {@link MouseEvent} as source.
	 * {@snippet class = "is.codion.manual.javadoc.FilterTableSnippets" region = "doubleClick":
	 * @Override // @start region=doubleClick
	 * public void actionPerformed(ActionEvent event) {
	 *   MouseEvent mouseEvent = (MouseEvent) event.getSource();
	 *   Point location = mouseEvent.getLocationOnScreen();
	 *   // ...
	 * } // @end}
	 * @return the {@link Value} controlling the action to perform when a double click is performed on the table
	 */
	public Value<Action> doubleClick() {
		return doubleClick;
	}

	/**
	 * @return the {@link State} controlling whether sorting via the table header is enabled
	 */
	public State sortable() {
		return sortable;
	}

	@Override
	public void setSelectionMode(int selectionMode) {
		tableModel.selection().setSelectionMode(selectionMode);
		columnModel.getSelectionModel().setSelectionMode(selectionMode);
	}

	/**
	 * Shows a dialog for selecting which columns to display
	 */
	public void selectColumns() {
		ColumnSelectionPanel<C> columnSelectionPanel = new ColumnSelectionPanel<>(columns());
		Dialogs.okCancel()
						.component(columnSelectionPanel)
						.owner(getParent())
						.title(MESSAGES.getString(SELECT_COLUMNS))
						.onShown(dialog -> columnSelectionPanel.requestColumnPanelFocus())
						.onOk(columnSelectionPanel::applyChanges)
						.show();
	}

	/**
	 * Displays a dialog for selecting the column auto-resize mode
	 */
	public void selectAutoResizeMode() {
		ComponentValue<JComboBox<Item<Integer>>, Integer> componentValue = itemComboBox()
						.items(AUTO_RESIZE_MODES)
						.value(getAutoResizeMode())
						.buildValue();
		Dialogs.okCancel()
						.component(borderLayoutPanel()
										.center(componentValue.component())
										.border(Borders.emptyBorder()))
						.owner(getParent())
						.title(MESSAGES.getString(AUTO_RESIZE))
						.onOk(() -> setAutoResizeMode(componentValue.getOrThrow()))
						.show();
	}

	/**
	 * Returns true if the given cell is visible.
	 * @param row the row
	 * @param column the column
	 * @return true if this table is contained in a scrollpanel and the cell with the given coordinates is visible.
	 */
	public boolean cellVisible(int row, int column) {
		return viewport().map(viewport -> cellVisible(viewport, row, column)).orElse(false);
	}

	/**
	 * @return the {@link Copy}
	 */
	public Copy copy() {
		return copy;
	}

	/**
	 * @return the {@link ScrollTo}
	 */
	public ScrollTo scrollTo() {
		return scrollTo;
	}

	/**
	 * @return a control for showing the column selection dialog
	 */
	public CommandControl createSelectColumnsControl() {
		return Control.builder()
						.command(this::selectColumns)
						.caption(MESSAGES.getString(SELECT) + "...")
						.enabled(columns().locked().not())
						.description(MESSAGES.getString(SELECT_COLUMNS))
						.build();
	}

	/**
	 * @return Controls containing {@link ToggleControl}s for showing/hiding columns.
	 */
	public Controls createToggleColumnsControls() {
		return Controls.builder()
						.caption(MESSAGES.getString(SELECT))
						.enabled(columns().locked().not())
						.controls(columns().all().stream()
										.sorted(new ColumnComparator())
										.map(this::createToggleColumnControl)
										.collect(toList()))
						.build();
	}

	/**
	 * @return a Control for resetting the columns to their original location and visibility
	 */
	public CommandControl createResetColumnsControl() {
		return Control.builder()
						.command(columns()::reset)
						.caption(MESSAGES.getString(RESET))
						.enabled(columns().locked().not())
						.description(MESSAGES.getString(RESET_COLUMNS_DESCRIPTION))
						.build();
	}

	/**
	 * @return a Control for selecting the auto-resize mode
	 */
	public CommandControl createSelectAutoResizeModeControl() {
		return Control.builder()
						.command(this::selectAutoResizeMode)
						.caption(MESSAGES.getString(AUTO_RESIZE) + "...")
						.build();
	}

	/**
	 * @return Controls containing {@link ToggleControl}s for choosing the auto resize mode.
	 */
	public Controls createToggleAutoResizeModeControls() {
		return Controls.builder()
						.caption(MESSAGES.getString(AUTO_RESIZE))
						.controls(createAutoResizeModeControls())
						.build();
	}

	/**
	 * @return a ToggleControl controlling whether single selection mode is enabled
	 */
	public ToggleControl createSingleSelectionControl() {
		return Control.builder()
						.toggle(tableModel.selection().singleSelection())
						.caption(MESSAGES.getString(SINGLE_SELECTION))
						.build();
	}

	/**
	 * @return a Control for copying the contents of the selected cell
	 */
	public CommandControl createCopyCellControl() {
		return Control.builder()
						.command(copy::cell)
						.caption(MESSAGES.getString("copy_cell"))
						.enabled(State.and(tableModel.selection().present(), columns().selection().lead().present()))
						.build();
	}

	/**
	 * @return a Control for copying the contents of the selected column
	 */
	public CommandControl createCopyColumnControl() {
		return Control.builder()
						.command(copy::column)
						.caption(MESSAGES.getString("copy_column"))
						.enabled(State.and(tableModel.selection().present(), columns().selection().lead().present()))
						.build();
	}

	/**
	 * @return a Control for requesting search field focus
	 * @see #createSearchField()
	 */
	public CommandControl createFocusSearchFieldControl() {
		return Control.builder()
						.command(this::requestSearchFieldFocus)
						.build();
	}

	/**
	 * A convenience method for setting the client property 'JTable.autoStartsEdit'.
	 * @param autoStartsEdit the value
	 */
	public void autoStartsEdit(boolean autoStartsEdit) {
		putClientProperty("JTable.autoStartsEdit", autoStartsEdit);
	}

	/**
	 * @return an observer notified each time the table is double-clicked
	 */
	public Observer<MouseEvent> doubleClicked() {
		return doubleClicked.observer();
	}

	/**
	 * Instantiates a new {@link SummaryValues} instance.
	 * @param identifier the column identifier
	 * @param tableModel the table model
	 * @param format the format
	 * @param <T> the column value type
	 * @param <C> the column identifier type
	 * @return a new {@link SummaryValues} instance
	 */
	public static <T extends Number, C> SummaryValues<T> summaryValues(C identifier, SwingFilterTableModel<?, C> tableModel, Format format) {
		return new DefaultSummaryValues<>(identifier, tableModel, format);
	}

	/**
	 * @return a {@link Builder.ModelStep} instance
	 */
	public static Builder.ModelStep builder() {
		return DefaultBuilder.MODEL;
	}

	@Override
	protected void paintComponent(Graphics graphics) {
		super.paintComponent(graphics);
		if (rowsFillViewport) {
			fillViewportRows(graphics);
		}
	}

	/**
	 * Paints the remaining rows, below the rows available in the table model, filling the viewport
	 * @param graphics the graphics
	 */
	private void fillViewportRows(Graphics graphics) {
		int rowCount = getRowCount();
		int remainingRows = (getHeight() - (rowCount * getRowHeight())) / getRowHeight();
		for (int i = 0; i <= remainingRows; i++) {
			int row = rowCount + i;
			for (int column = 0; column < columnModel.getColumnCount(); column++) {
				paintBackground(this, row, column, graphics, getCellRenderer(row, column));
			}
		}
	}

	/**
	 * Creates a JTextField for searching through this table.
	 * @return a search field
	 */
	private JTextField createSearchField() {
		Control navigateToNextResult = command(() -> navigateToSearchResult(true));
		Control navigateToPreviousResult = command(() -> navigateToSearchResult(false));
		Control selectNextResult = command(() -> selectSearchResult(false, true));
		Control addNextResultToSelection = command(() -> selectSearchResult(true, true));
		Control selectPreviousResult = command(() -> selectSearchResult(false, false));
		Control addPreviousResultToSelection = command(() -> selectSearchResult(true, false));
		Control toggleCurrentSearchSelection = command(this::toggleCurrentSearchResultSelection);
		Control requestTableFocus = command(this::requestFocusInWindow);

		return Components.stringField()
						.link(searchModel.searchString())
						.minimumWidth(SEARCH_FIELD_MINIMUM_WIDTH)
						.preferredWidth(SEARCH_FIELD_MINIMUM_WIDTH)
						.selectAllOnFocusGained(true)
						.keyEvent(KeyEvents.builder()
										.keyCode(VK_ENTER)
										.action(navigateToNextResult))
						.keyEvent(KeyEvents.builder()
										.keyCode(VK_ENTER)
										.modifiers(MENU_SHORTCUT_MASK)
										.action(selectNextResult))
						.keyEvent(KeyEvents.builder()
										.keyCode(VK_ENTER)
										.modifiers(SHIFT_DOWN_MASK)
										.action(addNextResultToSelection))
						.keyEvent(KeyEvents.builder()
										.keyCode(VK_DOWN)
										.action(navigateToNextResult))
						.keyEvent(KeyEvents.builder()
										.keyCode(VK_DOWN)
										.modifiers(MENU_SHORTCUT_MASK)
										.action(selectNextResult))
						.keyEvent(KeyEvents.builder()
										.keyCode(VK_DOWN)
										.modifiers(SHIFT_DOWN_MASK)
										.action(addNextResultToSelection))
						.keyEvent(KeyEvents.builder()
										.keyCode(VK_UP)
										.action(navigateToPreviousResult))
						.keyEvent(KeyEvents.builder()
										.keyCode(VK_UP)
										.modifiers(MENU_SHORTCUT_MASK)
										.action(selectPreviousResult))
						.keyEvent(KeyEvents.builder()
										.keyCode(VK_UP)
										.modifiers(SHIFT_DOWN_MASK)
										.action(addPreviousResultToSelection))
						.keyEvent(KeyEvents.builder()
										.keyCode(VK_SPACE)
										.modifiers(MENU_SHORTCUT_MASK)
										.action(toggleCurrentSearchSelection))
						.keyEvent(KeyEvents.builder()
										.keyCode(VK_ESCAPE)
										.action(requestTableFocus))
						.popupControls(field -> searchFieldPopupMenuControls())
						.hint(Messages.find() + "...")
						.documentListener(field -> (DocumentAdapter) e ->
										onSearchTextChanged(field.getText()))
						.build();
	}

	private void navigateToSearchResult(boolean next) {
		searchResult(next).ifPresent(rowColumn ->
						scrollTo.rowColumn(rowColumn.row(), rowColumn.column()));
	}

	private void selectSearchResult(boolean addToSelection, boolean next) {
		selectedSearchResult(addToSelection, next).ifPresent(rowColumn -> {
			focusCell(rowColumn);
			scrollTo.rowColumn(rowColumn.row(), rowColumn.column());
		});
	}

	// The cell becomes the focused one, its row and column the anchor and lead, the selection as it is.
	// Not changeSelection(), which extends the selection from the anchor, left elsewhere where the row was selected.
	private void focusCell(RowColumn rowColumn) {
		focus(selectionModel, rowColumn.row());
		focus(columnModel.getSelectionModel(), rowColumn.column());
	}

	private static void focus(ListSelectionModel model, int index) {
		model.setAnchorSelectionIndex(index);
		if (model instanceof DefaultListSelectionModel) {
			// setLeadSelectionIndex() extends the selection from the anchor
			((DefaultListSelectionModel) model).moveLeadSelectionIndex(index);
		}
	}

	private void toggleCurrentSearchResultSelection() {
		searchModel.results().current().optional().ifPresent(rowColumn -> {
			if (tableModel.selection().isSelectedIndex(rowColumn.row())) {
				tableModel.selection().indexes().remove(rowColumn.row());
			}
			else {
				tableModel.selection().indexes().add(rowColumn.row());
			}
			focusCell(rowColumn);
		});
	}

	private Optional<RowColumn> searchResult(boolean next) {
		return next ? searchModel.results().next() : searchModel.results().previous();
	}

	private Optional<RowColumn> selectedSearchResult(boolean add, boolean next) {
		Results.SelectResult select = searchModel.results().select();
		if (next) {
			return add ? select.addNext() : select.next();
		}

		return add ? select.addPrevious() : select.previous();
	}

	private void onSearchTextChanged(String searchText) {
		if (!searchText.isEmpty()) {
			navigateToSearchResult(true);
		}
	}

	private void requestSearchFieldFocus() {
		if (searchField != null) {
			searchField.requestFocus();
		}
	}

	private void toggleColumnSort(int selectedColumn, boolean previous, boolean add) {
		if (sortable.is() && selectedColumn != -1) {
			C identifier = columns().columnAt(selectedColumn).identifier();
			if (!tableModel.sort().order(identifier).locked().is()) {
				toggleColumnSort(identifier, previous, add);
			}
		}
	}

	private void toggleColumnSort(C identifier, boolean previous, boolean add) {
		ColumnSortOrder<C> columnSortOrder = tableModel.sort().columns().get(identifier);
		if (add) {
			tableModel.sort().order(identifier).add(previous ? previous(columnSortOrder.sortOrder()) : next(columnSortOrder.sortOrder()));
		}
		else {
			tableModel.sort().order(identifier).set(previous ? previous(columnSortOrder.sortOrder()) : next(columnSortOrder.sortOrder()));
		}
	}

	private Controls searchFieldPopupMenuControls() {
		return Controls.builder()
						.control(Control.builder()
										.toggle(searchModel.caseSensitive())
										.caption(MESSAGES.getString("case_sensitive_search")))
						.control(Control.builder()
										.toggle(searchModel.regularExpression())
										.caption(MESSAGES.getString("regular_expression_search")))
						.build();
	}

	private boolean cellVisible(JViewport viewport, int row, int column) {
		Rectangle cellRect = getCellRect(row, column, true);
		Point viewPosition = viewport.getViewPosition();
		cellRect.setLocation(cellRect.x - viewPosition.x, cellRect.y - viewPosition.y);

		return new Rectangle(viewport.getExtentSize()).contains(cellRect);
	}

	private ToggleControl createToggleColumnControl(FilterTableColumn<C> column) {
		return Control.builder()
						.toggle(columns().visible(column.identifier()))
						.caption(String.valueOf(column.getHeaderValue()))
						.description(column.toolTipText().orElse(null))
						.build();
	}

	private void configureColumns(DefaultBuilder<R, C> builder) {
		columns().all().stream()
						.filter(column -> column.getCellRenderer() == null)
						.forEach(column -> {
							FilterTableCellRenderer<R, C, ?> cellRenderer = builder.cellRenderers.get(column.identifier());
							column.setCellRenderer(cellRenderer == null ? builder.cellRendererFactory.create(column.identifier(), this) : cellRenderer);
						});
		columns().all().stream()
						.filter(column -> column.getHeaderRenderer() == null)
						.forEach(column -> column.setHeaderRenderer(builder.headerRendererFactory.create(column.identifier(), this)));
		columns().all().stream()
						.filter(column -> column.getCellEditor() == null)
						.forEach(column -> {
							FilterTableCellEditor<?, ?> cellEditor = builder.cellEditors.get(column.identifier());
							if (cellEditor != null) {
								column.setCellEditor(cellEditor);
							}
							else {
								builder.cellEditorFactory.create(column.identifier(), this).ifPresent(column::setCellEditor);
							}
						});
	}

	private void configureTableHeader(DefaultBuilder<R, C> builder) {
		if (builder.headerless) {
			setTableHeader(null);
		}
		else {
			JTableHeader header = getTableHeader();
			header.setFocusable(false);
			header.setReorderingAllowed(builder.columnReordering);
			header.setResizingAllowed(builder.columnResizing);
			header.setAutoscrolls(true);
			header.addMouseMotionListener(new ColumnDragMouseHandler());
			header.addMouseListener(new MouseSortHandler());
		}
	}

	private List<ToggleControl> createAutoResizeModeControls() {
		List<State> states = autoResizeModeStates();
		List<ToggleControl> controls = new ArrayList<>(states.size());
		for (int i = 0; i < AUTO_RESIZE_MODES.size(); i++) {
			controls.add(Control.builder()
							.toggle(states.get(i))
							.caption(AUTO_RESIZE_MODES.get(i).caption())
							.build());
		}

		return controls;
	}

	private List<State> autoResizeModeStates() {
		if (autoResizeModeStates == null) {
			List<State> states = new ArrayList<>(AUTO_RESIZE_MODES.size());
			State.Group group = State.group();
			for (Item<Integer> resizeMode : AUTO_RESIZE_MODES) {
				State state = State.builder()
								.value(resizeMode.getOrThrow().equals(getAutoResizeMode()))
								.when(true, () -> setAutoResizeMode(resizeMode.getOrThrow()))
								.group(group)
								.build();
				states.add(state);
				if (resizeMode.getOrThrow().equals(AUTO_RESIZE_OFF)) {
					group.fallback(state);
				}
			}
			addPropertyChangeListener("autoResizeMode", changeEvent ->
							states.get((Integer) changeEvent.getNewValue()).set(true));
			autoResizeModeStates = states;
		}

		return autoResizeModeStates;
	}

	private void bindEvents(DefaultBuilder<R, C> builder) {
		columns().columnHidden().addConsumer(this::onColumnHidden);
		//as when set via setSelectionMode()
		tableModel.selection().singleSelection().addListener(() ->
						columnModel.getSelectionModel().setSelectionMode(tableModel.selection().getSelectionMode()));
		if (getTableHeader() != null) {
			Runnable repaintHeader = getTableHeader()::repaint;
			columns().selection().lead().addListener(repaintHeader);
			tableModel.selection().indexes().addListener(repaintHeader);
			tableModel.filters().changed().addListener(repaintHeader);
			tableModel.sort().observer().addListener(repaintHeader);
			searchModel.results().current().addListener(repaintHeader);
		}
		tableModel.selection().indexes().added().addConsumer(scrollTo::onSelectionAdded);
		tableModel.items().included().added().addConsumer(scrollTo::onItemsAdded);
		searchModel.results().addListener(this::repaint);
		searchModel.results().current().addListener(this::repaint);
		addMouseListener(new FilterTableMouseListener());
		addKeyListener(new MoveResizeColumnKeyListener(builder.columnReordering, builder.columnResizing));
		controlMap.keyEvent(COPY_CELL).ifPresent(keyEvent -> keyEvent.enable(this));
		controlMap.keyEvent(COPY_COLUMN).ifPresent(keyEvent -> keyEvent.enable(this));
		controlMap.keyEvent(TOGGLE_PREVIOUS_SORT_ORDER_ADD).ifPresent(keyEvent -> keyEvent.enable(this));
		controlMap.keyEvent(TOGGLE_NEXT_SORT_ORDER_ADD).ifPresent(keyEvent -> keyEvent.enable(this));
		controlMap.keyEvent(TOGGLE_PREVIOUS_SORT_ORDER).ifPresent(keyEvent -> keyEvent.enable(this));
		controlMap.keyEvent(TOGGLE_NEXT_SORT_ORDER).ifPresent(keyEvent -> keyEvent.enable(this));
		controlMap.keyEvent(FOCUS_SEARCH_FIELD).ifPresent(keyEvent -> keyEvent.enable(this));
	}

	private void onColumnHidden(C columnIdentifier) {
		//disable the filter model for the column to be hidden, to prevent confusion
		ConditionModel<?> condition = tableModel.filters().get().get(columnIdentifier);
		if (condition != null) {
			condition.enabled().set(false);
		}
	}

	private CommandControl createToggleSortOrderAddControl(boolean previous) {
		return command(() -> toggleColumnSort(columnModel.getSelectionModel().getLeadSelectionIndex(), previous, true));
	}

	private CommandControl createToggleSortOrderControl(boolean previous) {
		return command(() -> toggleColumnSort(columnModel.getSelectionModel().getLeadSelectionIndex(), previous, false));
	}

	private static Stream<JComponent> columnComponents(FilterTableColumn<?> column) {
		Collection<JComponent> components = new ArrayList<>(3);
		addIfComponent(components, column.getCellRenderer());
		addIfComponent(components, column.getHeaderRenderer());

		return components.stream();
	}

	// The table header, which the scroll pane was just handed as its column header view, with the filter panel above
	// or below it. The panel is reused, the table being configured each time it is added to a scroll pane,
	// the header and the filter panel each time reclaimed from wherever they were.
	private JPanel columnHeader() {
		if (columnHeader == null) {
			columnHeader = new JPanel(new BorderLayout());
		}
		JTableHeader header = getTableHeader();
		if (header != null) {
			columnHeader.add(header, BorderLayout.CENTER);
		}
		columnHeader.add(filters(), filters == Filters.ABOVE_HEADER ? BorderLayout.NORTH : BorderLayout.SOUTH);

		return columnHeader;
	}

	private void configureFilterPanel(C identifier, ConditionPanel<?> filterPanel) {
		filterPanel.focusGained().ifPresent(focusGained ->
						focusGained.addListener(() -> scrollTo.column(identifier)));
	}

	private void updateCellEditorUI() {
		columns().all().forEach(column -> {
			TableCellEditor columnCellEditor = column.getCellEditor();
			if (columnCellEditor instanceof DefaultFilterTableCellEditor) {
				((DefaultFilterTableCellEditor<?, ?>) columnCellEditor).updateUI();
			}
			else if (columnCellEditor instanceof DefaultCellEditor) {
				((JComponent) ((DefaultCellEditor) columnCellEditor).getComponent()).updateUI();
			}
			else if (columnCellEditor instanceof JComponent) {
				((JComponent) columnCellEditor).updateUI();
			}
		});
	}

	private static void addIfComponent(Collection<JComponent> components, Object object) {
		if (object instanceof JComponent) {
			components.add((JComponent) object);
		}
	}

	private static SortOrder next(SortOrder sortOrder) {
		switch (sortOrder) {
			case UNSORTED:
				return SortOrder.ASCENDING;
			case ASCENDING:
				return SortOrder.DESCENDING;
			case DESCENDING:
				return SortOrder.UNSORTED;
			default:
				throw new IllegalStateException();
		}
	}

	private static SortOrder previous(SortOrder sortOrder) {
		switch (sortOrder) {
			case UNSORTED:
				return SortOrder.DESCENDING;
			case ASCENDING:
				return SortOrder.UNSORTED;
			case DESCENDING:
				return SortOrder.ASCENDING;
			default:
				throw new IllegalStateException();
		}
	}

	private static <R, C> TableColumnModel createColumnModel(DefaultBuilder<R, C> builder) {
		FilterTableColumnModel<C> model = new DefaultFilterTableColumnModel<>(createColumns(builder.columns, builder.tableModel));
		builder.hiddenColumns.forEach(identifier -> model.visible(identifier).set(false));

		return model;
	}

	private static <R, C> List<FilterTableColumn<C>> createColumns(Consumer<FilterTableColumn.Builder<C>> configure,
																																 SwingFilterTableModel<R, C> tableModel) {
		TableColumns<R, C> tableColumns = tableModel.columns();
		List<C> identifiers = tableColumns.identifiers();
		List<FilterTableColumn<C>> columns = new ArrayList<>(identifiers.size());
		JLabel label = new JLabel();
		Font font = UIManager.getDefaults().getFont("TableHeader.font");
		FontMetrics metrics = label.getFontMetrics(font == null ? label.getFont() : font);
		for (int i = 0; i < identifiers.size(); i++) {
			C identifier = identifiers.get(i);
			DefaultFilterTableColumnBuilder<C> builder = new DefaultFilterTableColumnBuilder<>(identifier, i);
			String caption = tableColumns.caption(identifier);
			builder.headerValue(caption)
							.preferredWidth(Math.max(MINIMUM_COLUMN_WIDTH, metrics.stringWidth(caption) + HEADER_WIDTH_PADDING));
			tableColumns.description(identifier).ifPresent(builder::toolTipText);
			configure.accept(builder);
			columns.add(builder.build());
		}

		return unmodifiableList(columns);
	}

	/**
	 * Provides copy to clipboard actions
	 */
	public final class Copy {

		private Copy() {}

		/**
		 * Copies the contents of the focused cell, the lead row and column, to the clipboard, in case a row is selected.
		 */
		public void cell() {
			int row = selectionModel.getLeadSelectionIndex();
			int column = columnModel.getSelectionModel().getLeadSelectionIndex();
			if (!selectionModel.isSelectionEmpty() && row >= 0 && row < getRowCount() && column >= 0) {
				Utilities.setClipboard(model().values().formatted(row, columns().columnAt(column).identifier()));
			}
		}

		/**
		 * Copies the contents of the selected column cells to the clipboard.
		 * <p>If the selection is empty, values from all rows are included, otherwise only selected ones.
		 */
		public void column() {
			int selectedColumn = columnModel.getSelectionModel().getLeadSelectionIndex();
			if (selectedColumn >= 0) {
				Utilities.setClipboard(tableModel.export()
								.columns(singletonList(columns().columnAt(selectedColumn).identifier()))
								.header(false)
								.selected(!selectionModel.isSelectionEmpty())
								.get());
			}
		}

		/**
		 * <p>Copies the table data as a TAB delimited string, with header, to the clipboard.
		 * <p>If the selection is empty, all rows are included, otherwise only selected ones.
		 * <p>If column selection is enabled, only selected columns are included, otherwise all visible columns.
		 * @see #getColumnSelectionAllowed()
		 */
		public void rows() {
			Utilities.setClipboard(tableModel.export()
							.columns(getColumnSelectionAllowed() ?
											columns().selection().identifiers().getOrThrow() :
											columns().visible().get())
							.delimiter('\t')
							.selected(!selectionModel.isSelectionEmpty())
							.get());
		}
	}

	/**
	 * Provides scrolling actions
	 */
	public final class ScrollTo {

		private ScrollTo() {}

		/**
		 * @return the {@link State} controlling whether the table scrolls vertically to the rows added to the selection,
		 * in case none of them is visible, as when a sort moves the selected rows, not when rows are removed from the selection
		 * @see is.codion.common.model.selection.MultiSelection.Indexes#added()
		 */
		public State selected() {
			return scrollToSelected;
		}

		/**
		 * @return the {@link Value} controlling the scrolling behaviour when scrolling to the selected row/column
		 */
		public Value<CenterOnScroll> centerOn() {
			return centerOnScroll;
		}

		/**
		 * Scrolls horizontally so that the column identified by the given identifier becomes visible.
		 * Has no effect if this table is not contained in a scrollpanel.
		 * @param identifier the column identifier
		 */
		public void column(C identifier) {
			requireNonNull(identifier);
			if (viewport().isPresent()) {
				scrollToColumn(columns().indexOf(identifier));
			}
		}

		/**
		 * Scrolls to the given coordinate. Has no effect if this table is not contained in a scrollpanel.
		 * @param row the row
		 * @param column the column
		 * @see #centerOn()
		 */
		public void rowColumn(int row, int column) {
			rowColumn(row, column, centerOnScroll.getOrThrow());
		}

		/**
		 * Scrolls to the given coordinate. Has no effect if this table is not contained in a scrollpanel.
		 * @param row the row
		 * @param column the column
		 * @param centerOnScroll specifies whether to center the selected row and or column
		 */
		public void rowColumn(int row, int column, CenterOnScroll centerOnScroll) {
			requireNonNull(centerOnScroll);
			viewport().ifPresent(viewport ->
							scrollToRowColumn(viewport, row, column, centerOnScroll));
		}

		private void scrollToRowColumn(JViewport viewport, int row, int column, CenterOnScroll centerOnScroll) {
			scrollToRectangle(viewport, getCellRect(row, column, true), centerOnScroll);
		}

		private void scrollToRectangle(JViewport viewport, Rectangle cellRectangle, CenterOnScroll centerOnScroll) {
			Rectangle viewRectangle = viewport.getViewRect();
			cellRectangle.setLocation(cellRectangle.x - viewRectangle.x, cellRectangle.y - viewRectangle.y);
			int x = 0;
			int y = 0;
			if (centerOnScroll != CenterOnScroll.NEITHER) {
				if (centerOnScroll == CenterOnScroll.COLUMN || centerOnScroll == CenterOnScroll.BOTH) {
					x = (viewRectangle.width - cellRectangle.width) / 2;
					if (cellRectangle.x < x) {
						x = -x;
					}
				}
				if (centerOnScroll == CenterOnScroll.ROW || centerOnScroll == CenterOnScroll.BOTH) {
					y = (viewRectangle.height - cellRectangle.height) / 2;
					if (cellRectangle.y < y) {
						y = -y;
					}
				}
				cellRectangle.translate(x, y);
			}
			viewport.scrollRectToVisible(cellRectangle);
		}

		private void onSelectionAdded(List<Integer> indexes) {
			if (scrollToSelected.is()) {
				viewport().ifPresent(viewport -> {
					if (noRowVisible(viewport, indexes)) {
						scrollToRow(viewport, indexes.get(0));
					}
				});
			}
		}

		private void onItemsAdded(Collection<R> items) {
			if (scrollToAdded && !items.isEmpty()) {
				viewport().ifPresent(viewport -> {
					Set<R> distinct = new HashSet<>(items);
					List<R> includedItems = tableModel.items().included().get();
					for (int row = 0; row < includedItems.size(); row++) {
						if (distinct.contains(includedItems.get(row))) {
							scrollToAddedRow(viewport, row);
							return;
						}
					}
				});
			}
		}

		private boolean noRowVisible(JViewport viewport, List<Integer> rows) {
			Rectangle viewRectangle = viewport.getViewRect();

			return rows.stream()
							.map(row -> getCellRect(row, 0, true))
							.noneMatch(rowRectangle -> rowRectangle.y >= viewRectangle.y &&
											rowRectangle.y + rowRectangle.height <= viewRectangle.y + viewRectangle.height);
		}

		// spanning the view horizontally, so that only the vertical position changes
		private void scrollToRow(JViewport viewport, int row) {
			Rectangle rowRectangle = getCellRect(row, 0, true);
			Rectangle viewRectangle = viewport.getViewRect();
			rowRectangle.x = viewRectangle.x;
			rowRectangle.width = viewRectangle.width;
			scrollToRectangle(viewport, rowRectangle, centerOnScroll.getOrThrow());
		}

		private void scrollToAddedRow(JViewport viewport, int row) {
			Rectangle cellRectangle = getCellRect(row, 0, true);
			Rectangle viewRectangle = viewport.getViewRect();
			cellRectangle.setLocation(0, cellRectangle.y - viewRectangle.y);
			cellRectangle.height = viewRectangle.height;
			viewport.scrollRectToVisible(cellRectangle);
		}
	}

	private final class FilterTableMouseListener extends MouseAdapter {

		@Override
		public void mouseClicked(MouseEvent event) {
			if (event.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(event)) {
				doubleClick.optional()
								.filter(Action::isEnabled)
								.ifPresent(action -> action.actionPerformed(new ActionEvent(event, ACTION_PERFORMED, "doubleClick")));
				doubleClicked.accept(event);
			}
		}
	}

	private final class MouseSortHandler extends MouseAdapter {
		@Override
		public void mouseClicked(MouseEvent e) {
			if (!sortable.is() || e.getButton() != MouseEvent.BUTTON1 || e.isControlDown()) {
				return;
			}

			//the header's, right to left mirrored
			int index = getTableHeader().columnAtPoint(e.getPoint());
			if (index >= 0) {
				C identifier = columns().columnAt(index).identifier();
				if (!tableModel.sort().order(identifier).locked().is()) {
					toggleColumnSort(identifier, e.isShiftDown(), e.isAltDown());
				}
			}
		}
	}

	private final class ColumnDragMouseHandler extends MouseMotionAdapter {
		@Override
		public void mouseDragged(MouseEvent e) {
			scrollRectToVisible(new Rectangle(e.getX(), getVisibleRect().y, 1, 1));
		}
	}

	private final class StartEditing implements ActionCommand {

		private static final String START_EDITING = "startEditing";

		@Override
		public void execute(ActionEvent actionEvent) throws Exception {
			Action startEditing = getActionMap().get(START_EDITING);
			if (startEditing != null) {
				startEditing.actionPerformed(actionEvent);
			}
		}
	}

	/**
	 * A builder for a {@link FilterTable}
	 * @param <R> the type representing rows
	 * @param <C> the type used to identify columns
	 */
	public interface Builder<R, C> extends ComponentBuilder<FilterTable<R, C>, Builder<R, C>> {

		/**
		 * Provides a {@link Builder} instance based on a given table model
		 */
		interface ModelStep {

			/**
			 * @param model the table model
			 * @return a {@link Builder} based on the given columns
			 */
			<R, C> Builder<R, C> model(SwingFilterTableModel<R, C> model);
		}

		/**
		 * @param columns called to configure each column builder
		 * @return this builder instance
		 */
		Builder<R, C> columns(Consumer<FilterTableColumn.Builder<C>> columns);

		/**
		 * @param columns the columns to hide initially
		 * @return this builder instance
		 */
		Builder<R, C> hideColumns(C... columns);

		/**
		 * @param summaryValues the column summary values factory
		 * @return this builder instance
		 */
		Builder<R, C> summaryValues(SummaryValues.Factory<C> summaryValues);

		/**
		 * The cell renderer for the given column, overrides {@link #cellRenderers(FilterTableCellRenderer.Factory)}.
		 * @param identifier the column identifier
		 * @param type the column type
		 * @param renderer provided with the cell renderer to for the given column
		 * @param <T> the column type
		 * @return this builder instance
		 */
		<T> Builder<R, C> cellRenderer(C identifier, Class<T> type, Consumer<FilterTableCellRenderer.Builder<R, C, T>> renderer);

		/**
		 * Note that this factory is only used to create cell renderers for columns which do not already have a cell renderer
		 * and is overridden by any renderer set via {@link #cellRenderer(Object, Class, Consumer)}.
		 * @param cellRenderers the table cell renderer factory
		 * @return this builder instance
		 */
		Builder<R, C> cellRenderers(FilterTableCellRenderer.Factory<R, C> cellRenderers);

		/**
		 * Note that this factory is only used to create header renderers for columns which do not already have a header renderer
		 * @param headerRenderers the header renderer factory
		 * @return this builder instance
		 */
		Builder<R, C> headerRenderers(FilterTableHeaderRenderer.Factory<R, C> headerRenderers);

		/**
		 * Sets the cell editor for the given column, overriding {@link #cellEditors(FilterTableCellEditor.Factory)}.
		 * @param identifier the column identifier
		 * @param cellEditor the cell editor to use for the given column
		 * @return this builder instance
		 */
		Builder<R, C> cellEditor(C identifier, FilterTableCellEditor<?, ?> cellEditor);

		/**
		 * Note that this factory is only used to create cell editors for columns which do not already have a cell editor
		 * and is overridden by any editor set via {@link #cellEditor(Object, FilterTableCellEditor)}.
		 * @param cellEditors the table cell editor factory
		 * @return this builder instance
		 */
		Builder<R, C> cellEditors(FilterTableCellEditor.Factory<R, C> cellEditors);

		/**
		 * @param cellEditable called to see if the given cell in the given row is editable,
		 * after the model has been queried
		 * @return this builder instance
		 * @see JTable#isCellEditable(int, int)
		 */
		Builder<R, C> cellEditable(BiPredicate<? super R, ? super C> cellEditable);

		/**
		 * Associates the given keyStroke with the action associated with the 'startEditing' key in the table action map.
		 * @param keyStroke a keyStroke for triggering the 'startEditing' action
		 * @return this builder instance
		 */
		Builder<R, C> startEditing(KeyStroke keyStroke);

		/**
		 * @param autoStartsEdit true if editing should start automatically
		 * @return this builder instance
		 */
		Builder<R, C> autoStartsEdit(boolean autoStartsEdit);

		/**
		 * @param surrendersFocusOnKeystroke true if the table should surrenders focus on keystroke
		 * @return this builder instance
		 * @see JTable#setSurrendersFocusOnKeystroke(boolean)
		 */
		Builder<R, C> surrendersFocusOnKeystroke(boolean surrendersFocusOnKeystroke);

		/**
		 * @param stopEditOnFocusLost whether the table should stop and commit editing when it loses focus
		 * @return this builder instance
		 * @see #STOP_EDIT_ON_FOCUS_LOST
		 */
		Builder<R, C> stopEditOnFocusLost(boolean stopEditOnFocusLost);

		/**
		 * @param centerOnScroll the center on scroll behaviour
		 * @return this builder instance
		 */
		Builder<R, C> centerOnScroll(CenterOnScroll centerOnScroll);

		/**
		 * @param doubleClick the action to perform on a double-click
		 * @return this builder instance
		 */
		Builder<R, C> doubleClick(Action doubleClick);

		/**
		 * @param scrollToSelected true if this table should scroll to the rows added to the selection
		 * @return this builder instance
		 * @see FilterTable.ScrollTo#selected()
		 */
		Builder<R, C> scrollToSelected(boolean scrollToSelected);

		/**
		 * <p>Specifies whether the table should scroll when items are added, so that the topmost added item appears at the top of the table view.
		 * <p>Applies to items added to the ones already there, not to a wholesale replacement - refreshing does not
		 * scroll, see {@link is.codion.common.model.filter.FilterModel.IncludedItems#added()}.
		 * <p>Turn this off for a table appended to continuously while being read, where following each arrival
		 * would keep pulling the view away from the reader.
		 * <p>Default: true.
		 * @param scrollToAdded true if this table should scroll to the topmost added item
		 * @return this builder instance
		 */
		Builder<R, C> scrollToAdded(boolean scrollToAdded);

		/**
		 * <p>Specifies whether the table should display the column tooltips when the mouse hovers over the table header
		 * <p>Default: true.
		 * @param columnToolTips true if column tool tips should be shown
		 * @return this builder instance
		 * @see FilterTableColumn#toolTipText()
		 * @see TableColumns#description(Object)
		 */
		Builder<R, C> columnToolTips(boolean columnToolTips);

		/**
		 * Specifies whether the table fills the viewport height, default true.
		 * @param fillsViewportHeight whether this table is always made large enough to fill the height of an enclosing viewport
		 * @return this builder instance
		 * @see #FILLS_VIEWPORT_HEIGHT
		 * @see #setFillsViewportHeight(boolean)
		 */
		Builder<R, C> fillsViewportHeight(boolean fillsViewportHeight);

		/**
		 * Specifies whether the remaining rows below the ones available in the table model are painted.
		 * <p>Note that this requires {@link JTable#setFillsViewportHeight(boolean)} to be enabled,
		 * and relies on that remaining so. This is true by default, see {@link #fillsViewportHeight(boolean)}.
		 * @param rowsFillViewport true if the remaining rows should be painted to fill the viewport
		 * @return this builder instance
		 * @see #ROWS_FILL_VIEWPORT
		 * @see #fillsViewportHeight(boolean)
		 */
		Builder<R, C> rowsFillViewport(boolean rowsFillViewport);

		/**
		 * Specifies the preferred number of rows to display in a scrollable viewport.
		 * @param visibleRows the preferred number of visible rows to display
		 * @return this builder instance
		 * @see JTable#getPreferredScrollableViewportSize()
		 */
		Builder<R, C> visibleRows(int visibleRows);

		/**
		 * <p>If true, the preferred scrollable viewport width is sized to the table's preferred width,
		 * so that all columns are visible without a horizontal scrollbar.
		 * <p>Since columns default to the width of their header, this fits all column headers initially;
		 * cell content wider than its header may still be clipped.
		 * <p>Only applies when {@link #autoResizeMode(int)} is {@link JTable#AUTO_RESIZE_OFF}, since the
		 * other resize modes force the table to the viewport width.
		 * @param fitColumnHeaders true if the initial preferred viewport width should fit all columns
		 * @return this builder instance
		 */
		Builder<R, C> fitColumnHeaders(boolean fitColumnHeaders);

		/**
		 * @param headerless true if the table should be headerless
		 * @return this builder instance
		 */
		Builder<R, C> headerless(boolean headerless);

		/**
		 * @param sortable true if sorting via clicking the header should be enabled
		 * @return this builder instance
		 */
		Builder<R, C> sortable(boolean sortable);

		/**
		 * @param selectionMode the table selection mode
		 * @return this builder instance
		 * @see JTable#setSelectionMode(int)
		 */
		Builder<R, C> selectionMode(int selectionMode);

		/**
		 * @param rowSelection true if row selection should be enabled
		 * @return this builder instance
		 * @see JTable#setRowSelectionAllowed(boolean)
		 */
		Builder<R, C> rowSelection(boolean rowSelection);

		/**
		 * @param columnSelection true if column selection should be enabled
		 * @return this builder instance
		 * @see JTable#setColumnSelectionAllowed(boolean)
		 */
		Builder<R, C> columnSelection(boolean columnSelection);

		/**
		 * @param cellSelection true if cell selection should be enabled
		 * @return this builder instance
		 * @see JTable#setCellSelectionEnabled(boolean)
		 */
		Builder<R, C> cellSelection(boolean cellSelection);

		/**
		 * @param columnReordering true if column reordering should be allowed
		 * @return this builder instance
		 */
		Builder<R, C> columnReordering(boolean columnReordering);

		/**
		 * @param columnResizing true if column resizing should be allowed
		 * @return this builder instance
		 */
		Builder<R, C> columnResizing(boolean columnResizing);

		/**
		 * @param autoResizeMode the table auto column resizing mode
		 * @return this builder instance
		 */
		Builder<R, C> autoResizeMode(int autoResizeMode);

		/**
		 * Only applicable to {@link FilterTableCellEditor}
		 * <p>Note that once such an edit ends every row is set to the table row height, any row height set otherwise included.
		 * @param resizeRowToFitEditor true if the row should be resized to fit the editor
		 * @return this builder instance
		 */
		Builder<R, C> resizeRowToFitEditor(boolean resizeRowToFitEditor);

		/**
		 * @param filterView the initial filter condition view
		 * @return this builder instance
		 */
		Builder<R, C> filterView(ConditionView filterView);

		/**
		 * Specifies whether and where the table displays its filter panel itself, in the column header of its enclosing
		 * scroll pane, above or below the table header, where it follows the horizontal scrolling of the table.
		 * <p>Only applies when the table is the view of a {@link javax.swing.JScrollPane}. Below the table
		 * is not available, a scroll pane having no column footer, in which case lay out {@link FilterTable#filters()}
		 * manually, see {@link is.codion.swing.common.ui.component.scrollpane.ScrollPaneBuilder#followHorizontal(javax.swing.JScrollPane)}.
		 * <p>Note that unless {@link Filters#NONE}, the table lays claim to the filter panel each time it is added to a scroll
		 * pane, so {@link FilterTable#filters()} must not be laid out manually as well, a component having a single parent.
		 * <p>Whether the filter panel is visible is controlled separately, see {@link #filterView(ConditionView)}.
		 * @param filters specifies whether and where the table displays its filter panel
		 * @return this builder instance
		 * @see #FILTERS
		 * @see #filterView(ConditionView)
		 */
		Builder<R, C> filters(Filters filters);

		/**
		 * Configures the filter panels, a {@link ColumnConditionPanel} for each filter, the filters themselves unaffected.
		 * Replaces any previous configuration, the configuration validated when the table is built.
		 * @param filters configures the filter panels
		 * @return this builder instance
		 * @see ColumnConditionPanel#panels
		 * @see FilterTable#filters()
		 */
		Builder<R, C> filters(Consumer<TableConditionPanel.Panels<C>> filters);

		/**
		 * Specifies the factory creating the filter panel, {@link FilterTable#filters()},
		 * {@link FilterTableConditionPanel#filterTableConditionPanel} by default.
		 * @param filters the factory creating the filter panel
		 * @return this builder instance
		 * @see #filters(Consumer)
		 */
		Builder<R, C> filters(TableConditionPanel.Factory<C> filters);

		/**
		 * @param controlKey the control key
		 * @param keyStroke the keyStroke to assign to the given control, null for none
		 * @return this builder instance
		 */
		Builder<R, C> keyStroke(ControlKey<?> controlKey, @Nullable KeyStroke keyStroke);

		/**
		 * Overrides {@link #rowHeightFromFontSize(boolean)}
		 * @param rowHeight the row height
		 * @return this builder instance
		 * @see JTable#setRowHeight(int)
		 */
		Builder<R, C> rowHeight(int rowHeight);

		/**
		 * Overridden by {@link #rowHeight(int)}
		 * @param rowHeightFromFontSize whether the table sets its initial rowHeight according to the table font.
		 * @return this builder instance
		 * @see #rowHeightFontPadding(int)
		 * @see JTable#setRowHeight(int)
		 * @see #ROW_HEIGHT_FROM_FONT_SIZE
		 */
		Builder<R, C> rowHeightFromFontSize(boolean rowHeightFromFontSize);

		/**
		 * Specifies the number of pixels to add to the table font size to use as the initial table rowHeight.
		 * @param rowHeightFontPadding the font size padding
		 * @return this builder instance
		 * @see JTable#setRowHeight(int)
		 * @see #ROW_HEIGHT_FONT_PADDING
		 */
		Builder<R, C> rowHeightFontPadding(int rowHeightFontPadding);

		/**
		 * @param rowMargin the row margin
		 * @return this builder instance
		 * @see JTable#setRowMargin(int)
		 */
		Builder<R, C> rowMargin(int rowMargin);

		/**
		 * @param intercellSpacing the intercell spacing, null for the look and feel default
		 * @return this builder instance
		 * @see JTable#setIntercellSpacing(Dimension)
		 */
		Builder<R, C> intercellSpacing(@Nullable Dimension intercellSpacing);

		/**
		 * @param gridColor the grid color, null for the look and feel default
		 * @return this builder instance
		 * @see JTable#setGridColor(Color)
		 */
		Builder<R, C> gridColor(@Nullable Color gridColor);

		/**
		 * @param showGrid the show grid value
		 * @return this builder instance
		 * @see JTable#setShowGrid(boolean)
		 */
		Builder<R, C> showGrid(boolean showGrid);

		/**
		 * @param showHorizontalLines the show horizontal lines value
		 * @return this builder instance
		 * @see JTable#setShowHorizontalLines(boolean)
		 */
		Builder<R, C> showHorizontalLines(boolean showHorizontalLines);

		/**
		 * @param showVerticalLines the show vertical lines value
		 * @return this builder instance
		 * @see JTable#setShowVerticalLines(boolean)
		 */
		Builder<R, C> showVerticalLines(boolean showVerticalLines);

		/**
		 * @param dragEnabled the drag enabled value
		 * @return this builder instance
		 * @see JTable#setDragEnabled(boolean)
		 */
		Builder<R, C> dragEnabled(boolean dragEnabled);

		/**
		 * @param dropMode the drop mode
		 * @return this builder instance
		 * @see JTable#setDropMode(DropMode)
		 */
		Builder<R, C> dropMode(DropMode dropMode);
	}

	private static class DefaultModelStep implements Builder.ModelStep {

		@Override
		public <R, C> Builder<R, C> model(SwingFilterTableModel<R, C> model) {
			return new DefaultBuilder<>(requireNonNull(model));
		}
	}

	private static final class DefaultBuilder<R, C>
					extends AbstractComponentBuilder<FilterTable<R, C>, Builder<R, C>>
					implements Builder<R, C> {

		private static final Builder.ModelStep MODEL = new DefaultModelStep();
		private static final BiPredicate<?, ?> CELL_EDITABLE = new DefaultCellEditable<>();

		private final SwingFilterTableModel<R, C> tableModel;
		private final ControlMap controlMap = controlMap(ControlKeys.class);
		private final Map<C, FilterTableCellRenderer<R, C, ?>> cellRenderers = new HashMap<>();
		private final Map<C, FilterTableCellEditor<?, ?>> cellEditors = new HashMap<>();
		private final Collection<KeyStroke> startEditKeyStrokes = new ArrayList<>();
		private final Set<C> hiddenColumns = new HashSet<>();

		private Consumer<FilterTableColumn.Builder<C>> columns = new EmptyConsumer<>();
		private Consumer<TableConditionPanel.Panels<C>> filterPanels = new EmptyConsumer<>();
		private SummaryValues.@Nullable Factory<C> summaryValuesFactory;
		private TableConditionPanel.Factory<C> filterPanelFactory = FilterTableConditionPanel::filterTableConditionPanel;
		private FilterTableHeaderRenderer.Factory<R, C> headerRendererFactory;
		private FilterTableCellRenderer.Factory<R, C> cellRendererFactory;
		private FilterTableCellEditor.Factory<R, C> cellEditorFactory;
		private BiPredicate<? super R, ? super C> cellEditable = (BiPredicate<R, C>) CELL_EDITABLE;
		private @Nullable Boolean autoStartsEdit;
		private @Nullable Boolean surrendersFocusOnKeystroke;
		private boolean stopEditOnFocusLost = STOP_EDIT_ON_FOCUS_LOST.getOrThrow();
		private CenterOnScroll centerOnScroll = CenterOnScroll.NEITHER;
		private @Nullable Action doubleClick;
		private boolean scrollToSelected = true;
		private boolean scrollToAdded = true;
		private boolean columnToolTips = COLUMN_TOOL_TIPS.getOrThrow();
		private boolean fillsViewportHeight = FILLS_VIEWPORT_HEIGHT.getOrThrow();
		private boolean rowsFillViewport = ROWS_FILL_VIEWPORT.getOrThrow();
		private int visibleRows = -1;
		private boolean fitColumnHeaders = false;
		private boolean sortable = true;
		private int selectionMode = ListSelectionModel.MULTIPLE_INTERVAL_SELECTION;
		private @Nullable Boolean rowSelection;
		private @Nullable Boolean columnSelection;
		private @Nullable Boolean cellSelection;
		private boolean columnReordering = COLUMN_REORDERING.getOrThrow();
		private boolean columnResizing = COLUMN_RESIZING.getOrThrow();
		private boolean headerless = false;
		private int autoResizeMode = AUTO_RESIZE_MODE.getOrThrow();
		private boolean resizeRowToFitEditor = RESIZE_ROW_TO_FIT_EDITOR.getOrThrow();
		private ConditionView filterView = ConditionView.HIDDEN;
		private Filters filters = FILTERS.getOrThrow();
		private @Nullable Integer rowHeight;
		private boolean rowHeightFromFontSize = ROW_HEIGHT_FROM_FONT_SIZE.getOrThrow();
		private int rowHeightFontPadding = ROW_HEIGHT_FONT_PADDING.getOrThrow();
		private @Nullable Integer rowMargin;
		private @Nullable Dimension intercellSpacing;
		private @Nullable Color gridColor;
		private @Nullable Boolean showGrid;
		private @Nullable Boolean showHorizontalLines;
		private @Nullable Boolean showVerticalLines;
		private @Nullable Boolean dragEnabled;
		private @Nullable DropMode dropMode;

		private DefaultBuilder(SwingFilterTableModel<R, C> tableModel) {
			this.tableModel = tableModel;
			this.cellRendererFactory = FilterTableCellRenderer.factory();
			this.headerRendererFactory = FilterTableHeaderRenderer.factory();
			this.cellEditorFactory = FilterTableCellEditor.factory();
		}

		@Override
		public Builder<R, C> columns(Consumer<FilterTableColumn.Builder<C>> columns) {
			this.columns = requireNonNull(columns);
			return this;
		}

		@Override
		public Builder<R, C> hideColumns(C... columns) {
			requireNonNull(columns);
			this.hiddenColumns.clear();
			this.hiddenColumns.addAll(asList(columns));
			return this;
		}

		@Override
		public Builder<R, C> summaryValues(SummaryValues.Factory<C> summaryValues) {
			this.summaryValuesFactory = requireNonNull(summaryValues);
			return this;
		}

		@Override
		public <T> Builder<R, C> cellRenderer(C identifier, Class<T> type, Consumer<FilterTableCellRenderer.Builder<R, C, T>> renderer) {
			requireNonNull(identifier);
			requireNonNull(type);
			requireNonNull(renderer);
			FilterTableCellRenderer.Builder<R, C, T> builder = FilterTableCellRenderer.<R, C>builder().type(type);
			renderer.accept(builder);
			this.cellRenderers.put(identifier, builder.build());
			return this;
		}

		@Override
		public Builder<R, C> cellRenderers(FilterTableCellRenderer.Factory<R, C> cellRenderers) {
			this.cellRendererFactory = requireNonNull(cellRenderers);
			return this;
		}

		@Override
		public Builder<R, C> headerRenderers(FilterTableHeaderRenderer.Factory<R, C> headerRenderers) {
			this.headerRendererFactory = requireNonNull(headerRenderers);
			return this;
		}

		@Override
		public Builder<R, C> cellEditor(C identifier, FilterTableCellEditor<?, ?> cellEditor) {
			this.cellEditors.put(requireNonNull(identifier), requireNonNull(cellEditor));
			return this;
		}

		@Override
		public Builder<R, C> cellEditors(FilterTableCellEditor.Factory<R, C> cellEditors) {
			this.cellEditorFactory = requireNonNull(cellEditors);
			return this;
		}

		@Override
		public Builder<R, C> cellEditable(BiPredicate<? super R, ? super C> cellEditable) {
			this.cellEditable = requireNonNull(cellEditable);
			return this;
		}

		@Override
		public Builder<R, C> startEditing(KeyStroke keyStroke) {
			this.startEditKeyStrokes.add(requireNonNull(keyStroke));
			return this;
		}

		@Override
		public Builder<R, C> autoStartsEdit(boolean autoStartsEdit) {
			this.autoStartsEdit = autoStartsEdit;
			return this;
		}

		@Override
		public Builder<R, C> surrendersFocusOnKeystroke(boolean surrendersFocusOnKeystroke) {
			this.surrendersFocusOnKeystroke = surrendersFocusOnKeystroke;
			return this;
		}

		@Override
		public Builder<R, C> stopEditOnFocusLost(boolean stopEditOnFocusLost) {
			this.stopEditOnFocusLost = stopEditOnFocusLost;
			return this;
		}

		@Override
		public Builder<R, C> centerOnScroll(CenterOnScroll centerOnScroll) {
			this.centerOnScroll = requireNonNull(centerOnScroll);
			return this;
		}

		@Override
		public Builder<R, C> doubleClick(Action doubleClick) {
			this.doubleClick = requireNonNull(doubleClick);
			return this;
		}

		@Override
		public Builder<R, C> scrollToSelected(boolean scrollToSelected) {
			this.scrollToSelected = scrollToSelected;
			return this;
		}

		@Override
		public Builder<R, C> scrollToAdded(boolean scrollToAdded) {
			this.scrollToAdded = scrollToAdded;
			return this;
		}

		@Override
		public Builder<R, C> columnToolTips(boolean columnToolTips) {
			this.columnToolTips = columnToolTips;
			return this;
		}

		@Override
		public Builder<R, C> fillsViewportHeight(boolean fillsViewportHeight) {
			this.fillsViewportHeight = fillsViewportHeight;
			return this;
		}

		@Override
		public Builder<R, C> rowsFillViewport(boolean rowsFillViewport) {
			this.rowsFillViewport = rowsFillViewport;
			return this;
		}

		@Override
		public Builder<R, C> visibleRows(int visibleRows) {
			this.visibleRows = visibleRows;
			return this;
		}

		@Override
		public Builder<R, C> fitColumnHeaders(boolean fitColumnHeaders) {
			this.fitColumnHeaders = fitColumnHeaders;
			return this;
		}

		@Override
		public Builder<R, C> headerless(boolean headerless) {
			this.headerless = headerless;
			return this;
		}

		@Override
		public Builder<R, C> sortable(boolean sortable) {
			this.sortable = sortable;
			return this;
		}

		@Override
		public Builder<R, C> selectionMode(int selectionMode) {
			this.selectionMode = selectionMode;
			return this;
		}

		@Override
		public Builder<R, C> rowSelection(boolean rowSelection) {
			this.rowSelection = rowSelection;
			return this;
		}

		@Override
		public Builder<R, C> columnSelection(boolean columnSelection) {
			this.columnSelection = columnSelection;
			return this;
		}

		@Override
		public Builder<R, C> cellSelection(boolean cellSelection) {
			this.cellSelection = cellSelection;
			return this;
		}

		@Override
		public Builder<R, C> columnReordering(boolean columnReordering) {
			this.columnReordering = columnReordering;
			return this;
		}

		@Override
		public Builder<R, C> columnResizing(boolean columnResizing) {
			this.columnResizing = columnResizing;
			return this;
		}

		@Override
		public Builder<R, C> autoResizeMode(int autoResizeMode) {
			this.autoResizeMode = autoResizeMode;
			return this;
		}

		@Override
		public Builder<R, C> resizeRowToFitEditor(boolean resizeRowToFitEditor) {
			this.resizeRowToFitEditor = resizeRowToFitEditor;
			return this;
		}

		@Override
		public Builder<R, C> filterView(ConditionView filterView) {
			this.filterView = requireNonNull(filterView);
			return this;
		}

		@Override
		public Builder<R, C> filters(Filters filters) {
			this.filters = requireNonNull(filters);
			return this;
		}

		@Override
		public Builder<R, C> filters(Consumer<TableConditionPanel.Panels<C>> filters) {
			this.filterPanels = requireNonNull(filters);
			return this;
		}

		@Override
		public Builder<R, C> filters(TableConditionPanel.Factory<C> filters) {
			this.filterPanelFactory = requireNonNull(filters);
			return this;
		}

		@Override
		public Builder<R, C> keyStroke(ControlKey<?> controlKey, @Nullable KeyStroke keyStroke) {
			controlMap.keyStroke(controlKey).set(keyStroke);
			return this;
		}

		@Override
		public Builder<R, C> rowHeight(int rowHeight) {
			this.rowHeight = rowHeight;
			return this;
		}

		@Override
		public Builder<R, C> rowHeightFromFontSize(boolean rowHeightFromFontSize) {
			this.rowHeightFromFontSize = rowHeightFromFontSize;
			return this;
		}

		@Override
		public Builder<R, C> rowHeightFontPadding(int rowHeightFontPadding) {
			this.rowHeightFontPadding = rowHeightFontPadding;
			return this;
		}

		@Override
		public Builder<R, C> rowMargin(int rowMargin) {
			this.rowMargin = rowMargin;
			return this;
		}

		@Override
		public Builder<R, C> intercellSpacing(@Nullable Dimension intercellSpacing) {
			this.intercellSpacing = intercellSpacing;
			return this;
		}

		@Override
		public Builder<R, C> gridColor(@Nullable Color gridColor) {
			this.gridColor = gridColor;
			return this;
		}

		@Override
		public Builder<R, C> showGrid(boolean showGrid) {
			this.showGrid = showGrid;
			return this;
		}

		@Override
		public Builder<R, C> showHorizontalLines(boolean showHorizontalLines) {
			this.showHorizontalLines = showHorizontalLines;
			return this;
		}

		@Override
		public Builder<R, C> showVerticalLines(boolean showVerticalLines) {
			this.showVerticalLines = showVerticalLines;
			return this;
		}

		@Override
		public Builder<R, C> dragEnabled(boolean dragEnabled) {
			this.dragEnabled = dragEnabled;
			return this;
		}

		@Override
		public Builder<R, C> dropMode(DropMode dropMode) {
			this.dropMode = requireNonNull(dropMode);
			return this;
		}

		@Override
		protected FilterTable<R, C> createComponent() {
			return new FilterTable<>(this);
		}

		@Override
		protected FilterTable<R, C> configureComponent(FilterTable<R, C> table) {
			super.configureComponent(table);
			if (rowHeight == null && rowHeightFromFontSize) {
				table.setRowHeight(table.getFont().getSize() + rowHeightFontPadding);
			}

			return table;
		}
	}

	private final class DefaultSummaryValuesFactory implements SummaryValues.Factory<C> {

		@Override
		public <T extends Number> Optional<SummaryValues<T>> create(C identifier, Format format) {
			Class<?> type = tableModel.columns().type(identifier);
			if (Number.class.isAssignableFrom(type)) {
				return Optional.of(new DefaultSummaryValues<>(identifier, tableModel, format));
			}

			return Optional.empty();
		}
	}

	private static final class EmptyConsumer<T> implements Consumer<T> {

		@Override
		public void accept(T result) {}
	}

	private static final class DefaultSummaryValues<T extends Number, C> implements SummaryValues<T> {

		private final C identifier;
		private final SwingFilterTableModel<?, C> tableModel;
		private final Format format;
		private final Event valuesChanged = Event.event();

		private DefaultSummaryValues(C identifier, SwingFilterTableModel<?, C> tableModel, Format format) {
			this.identifier = requireNonNull(identifier);
			this.tableModel = requireNonNull(tableModel);
			this.format = requireNonNull(format);
			this.tableModel.items().included().addListener(valuesChanged);
			this.tableModel.selection().indexes().addListener(valuesChanged);
		}

		@Override
		public String format(Object value) {
			return format.format(value);
		}

		@Override
		public Sensor valuesChanged() {
			return valuesChanged.sensor();
		}

		@Override
		public Collection<T> values() {
			return subset() ? tableModel.values().selected(identifier) : tableModel.values().get(identifier);
		}

		@Override
		public boolean subset() {
			FilterListSelection<?> selection = tableModel.selection();

			return selection.present().is() &&
							selection.count() != tableModel.items().included().size();
		}
	}

	// sideways only, as when a header is dragged
	private void scrollToColumn(int columnIndex) {
		Rectangle cell = getCellRect(0, columnIndex, true);
		scrollRectToVisible(new Rectangle(cell.x, getVisibleRect().y, cell.width, 1));
	}

	/**
	 * The JDK reads the row pressed before it ends the edit, which may move the rows, so the edit is ended first, and
	 * the press moved to where the row pressed went, or dropped where it is gone.
	 */
	private void stopEditBeforePress(MouseEvent event) {
		int row = rowAtPoint(event.getPoint());
		R pressed = row == -1 ? null : tableModel.items().included().get(row);
		R editedRow = edited;
		if (!getCellEditor().stopCellEditing()) {
			//refused, the editor keeping the focus
			event.consume();
		}
		else if (pressed != null) {
			int index = tableModel.items().included().indexOf(pressed);
			if (index == -1 && !pressed.equals(editedRow)) {
				event.consume();
			}
			else if (index != -1 && index != row) {
				Rectangle cell = getCellRect(index, 0, true);
				pressTranslation = cell.y + cell.height / 2 - event.getY();
			}
		}
	}

	/**
	 * Cancels an edit in progress once a change of the rows has left another row at its index, or none, since JTable
	 * keeps an edit by its index and would set the value in whichever row is there.
	 */
	private void cancelMovedEdit() {
		R row = edited;
		if (row != null && !stoppingEdit && isEditing()) {
			int editingRow = getEditingRow();
			if (editingRow >= tableModel.getRowCount() || !tableModel.items().included().get(editingRow).equals(row)) {
				TableCellEditor cellEditor = getCellEditor();
				if (cellEditor != null) {
					cellEditor.cancelCellEditing();
				}
				if (isEditing()) {
					removeEditor();
				}
			}
		}
	}

	private class ResizeRowToFitEditor implements PropertyChangeListener {

		private final boolean resizeRowToFitEditor;

		private boolean resized = false;

		private ResizeRowToFitEditor(boolean resizeRowToFitEditor) {
			this.resizeRowToFitEditor = resizeRowToFitEditor;
		}

		@Override
		public void propertyChange(PropertyChangeEvent event) {
			TableCellEditor editor = (TableCellEditor) event.getNewValue();
			if (editor instanceof DefaultFilterTableCellEditor<?, ?>) {
				DefaultFilterTableCellEditor<?, ?> filterTableCellEditor = (DefaultFilterTableCellEditor<?, ?>) editor;
				if (filterTableCellEditor.resizeRow(resizeRowToFitEditor)) {
					resized = true;
					setRowHeight(filterTableCellEditor.editedRow, filterTableCellEditor.componentValue().component().getPreferredSize().height);
				}
			}
			else if (editor == null && resized) {
				//every row, the rows inserted or removed above the one edited having moved it
				resized = false;
				setRowHeight(getRowHeight());
			}
		}
	}

	private final class MoveResizeColumnKeyListener extends KeyAdapter {

		private final boolean columnResizing;
		private final boolean columnReordering;

		private final @Nullable KeyStroke moveLeft;
		private final @Nullable KeyStroke moveRight;
		private final @Nullable KeyStroke increaseSize;
		private final @Nullable KeyStroke decreaseSize;

		private MoveResizeColumnKeyListener(boolean columnReordering, boolean columnResizing) {
			this.columnReordering = columnReordering;
			this.columnResizing = columnResizing;
			moveLeft = controlMap.keyStroke(MOVE_COLUMN_LEFT).get();
			moveRight = controlMap.keyStroke(MOVE_COLUMN_RIGHT).get();
			increaseSize = controlMap.keyStroke(INCREASE_COLUMN_SIZE).get();
			decreaseSize = controlMap.keyStroke(DECREASE_COLUMN_SIZE).get();
		}

		@Override
		public void keyPressed(KeyEvent e) {
			KeyStroke keyStroke = getKeyStrokeForEvent(e);
			if (columnReordering && (keyStroke.equals(moveLeft) || keyStroke.equals(moveRight))) {
				moveSelectedColumn(keyStroke.equals(moveLeft));
				e.consume();
			}
			else if (columnResizing && (keyStroke.equals(increaseSize) || keyStroke.equals(decreaseSize))) {
				resizeSelectedColumn(keyStroke.equals(increaseSize));
				e.consume();
			}
		}

		private void moveSelectedColumn(boolean left) {
			int selectedColumnIndex = columnModel.getSelectionModel().getLeadSelectionIndex();
			if (selectedColumnIndex != -1) {
				int columnCount = columns().getColumnCount();
				int newIndex;
				if (left) {
					if (selectedColumnIndex == 0) {
						newIndex = columnCount - 1;
					}
					else {
						newIndex = selectedColumnIndex - 1;
					}
				}
				else {
					if (selectedColumnIndex == columnCount - 1) {
						newIndex = 0;
					}
					else {
						newIndex = selectedColumnIndex + 1;
					}
				}
				moveColumn(selectedColumnIndex, newIndex);
				scrollToColumn(newIndex);
			}
		}

		private void resizeSelectedColumn(boolean enlarge) {
			int selectedColumnIndex = columnModel.getSelectionModel().getLeadSelectionIndex();
			if (selectedColumnIndex != -1) {
				TableColumn column = columns().columnAt(selectedColumnIndex);
				int width = column.getWidth() + (enlarge ? COLUMN_RESIZE_AMOUNT : -COLUMN_RESIZE_AMOUNT);
				JTableHeader header = getTableHeader();
				if (header == null) {
					//no resizing column without a header, the table lays out by the preferred widths
					column.setPreferredWidth(width);
				}
				else {
					//as when its header edge is dragged, the table laid out with it as the resizing column, then cleared
					header.setResizingColumn(column);
					column.setWidth(width);
					RepaintManager.currentManager(FilterTable.this).validateInvalidComponents();
					header.setResizingColumn(null);
				}
			}
		}
	}

	static final class ColumnComparator implements Comparator<TableColumn> {

		private final Comparator<String> collator = Text.collator();

		@Override
		public int compare(TableColumn col1, TableColumn col2) {
			return collator.compare(String.valueOf(col1.getHeaderValue()), String.valueOf(col2.getHeaderValue()));
		}
	}

	private static final class DefaultCellEditable<R, C> implements BiPredicate<R, C> {

		@Override
		public boolean test(R row, C column) {
			return true;
		}
	}
}
