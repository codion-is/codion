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

import is.codion.common.model.component.table.FilterTableModel.TableColumns;
import is.codion.common.model.component.table.FilterTableSort;
import is.codion.common.model.condition.ConditionModel;
import is.codion.common.model.filter.SortOrder;
import is.codion.common.reactive.observable.Change;
import is.codion.common.reactive.observable.Observable;
import is.codion.swing.common.model.component.list.FilterListSelection;
import is.codion.swing.common.model.component.table.SwingFilterTableModel;
import is.codion.swing.common.model.component.table.SwingFilterTableModel.RowEditor;
import is.codion.swing.common.ui.component.table.ColumnConditionPanel.ConditionComponents;
import is.codion.swing.common.ui.component.table.ConditionPanel.ConditionView;
import is.codion.swing.common.ui.component.table.DefaultFilterTableSearchModel.DefaultRowColumn;
import is.codion.swing.common.ui.component.table.FilterTable.CenterOnScroll;
import is.codion.swing.common.ui.component.table.FilterTable.Filters;
import is.codion.swing.common.ui.component.table.FilterTableSearchModel.RowColumn;
import is.codion.swing.common.ui.component.text.NumberField;
import is.codion.swing.common.ui.component.value.AbstractComponentValue;
import is.codion.swing.common.ui.control.Controls;
import is.codion.swing.common.ui.control.ToggleControl;
import is.codion.swing.common.ui.key.KeyEvents;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.table.JTableHeader;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.ComponentOrientation;
import java.awt.DefaultKeyboardFocusManager;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static is.codion.swing.common.ui.component.table.FilterTable.ControlKeys.*;
import static is.codion.swing.common.ui.control.Control.command;
import static java.awt.event.KeyEvent.CHAR_UNDEFINED;
import static java.awt.event.KeyEvent.KEY_PRESSED;
import static java.util.Arrays.asList;
import static java.util.Collections.*;
import static java.util.stream.Collectors.toList;
import static org.junit.jupiter.api.Assertions.*;

public class FilterTableTest {

	private static final TestRow A = new TestRow("a");
	private static final TestRow B = new TestRow("b");
	private static final TestRow C = new TestRow("c");
	private static final TestRow D = new TestRow("d");
	private static final TestRow E = new TestRow("e");
	private static final TestRow NULL = new TestRow(null);

	private static final List<TestRow> ITEMS = unmodifiableList(asList(A, B, C, D, E));

	private static final class TestRow {
		private final String value;

		private TestRow(String value) {
			this.value = value;
		}

		@Override
		public String toString() {
			return value;
		}
	}

	private static FilterTable<TestRow, Integer> createTestTable() {
		return createTestTable(null);
	}

	private static FilterTable<TestRow, Integer> createTestTable(Comparator<String> customComparator) {
		return FilterTable.builder().model(createTestModel(customComparator)).build();
	}

	private static SwingFilterTableModel<TestRow, Integer> createTestModel(Comparator<String> customComparator) {
		return SwingFilterTableModel.builder()
						.columns(new TableColumns<TestRow, Integer>() {
							@Override
							public List<Integer> identifiers() {
								return singletonList(0);
							}

							@Override
							public Class<?> type(Integer integer) {
								return String.class;
							}

							@Override
							public Object value(TestRow row, Integer integer) {
								if (integer == 0) {
									return row.value;
								}

								throw new IllegalArgumentException();
							}

							@Override
							public Comparator<?> comparator(Integer integer) {
								if (customComparator != null) {
									return customComparator;
								}

								return TableColumns.super.comparator(integer);
							}
						})
						.items(() -> ITEMS)
						.build();
	}

	@Test
	void filterPanels() {
		// a panel for each filter the default components support, none for the BigInteger one
		FilterTable<List<Object>, Integer> table = FilterTable.builder()
						.model(createFilterPanelsModel())
						.build();
		assertEquals(new HashSet<>(asList(0, 1)), table.filters().get().keySet());
		// excluded, the filter itself unaffected
		table = FilterTable.builder()
						.model(createFilterPanelsModel())
						.filters(filters -> filters.exclude(1))
						.build();
		assertEquals(singleton(0), table.filters().get().keySet());
		assertNotNull(table.model().filters().get(1));
		//the last call wins
		table = FilterTable.builder()
						.model(createFilterPanelsModel())
						.filters(filters -> filters
										.exclude(0)
										.exclude(1))
						.build();
		assertEquals(singleton(0), table.filters().get().keySet());
		// configured, with components supporting the BigInteger filter
		ConditionComponents bigIntegerComponents = new ConditionComponents() {
			@Override
			public boolean supports(Class<?> type) {
				return type == BigInteger.class;
			}

			@Override
			public <T> JComponent equal(ConditionModel<T> conditionModel) {
				return new JTextField();
			}
		};
		table = FilterTable.builder()
						.model(createFilterPanelsModel())
						.filters(filters -> filters
										.condition(2, bigInteger -> bigInteger.components(bigIntegerComponents)))
						.build();
		assertEquals(new HashSet<>(asList(0, 1, 2)), table.filters().get().keySet());
	}

	@Test
	void filterPanelsInvalid() {
		// not a column
		assertThrows(IllegalArgumentException.class, () -> FilterTable.builder()
						.model(createFilterPanelsModel())
						.filters(filters -> filters.exclude(3))
						.build());
		// both excluded and configured
		assertThrows(IllegalArgumentException.class, () -> FilterTable.builder()
						.model(createFilterPanelsModel())
						.filters(filters -> filters
										.exclude(0)
										.condition(0, condition -> {}))
						.build());
		// configured, without components supporting the BigInteger filter
		assertThrows(IllegalArgumentException.class, () -> FilterTable.builder()
						.model(createFilterPanelsModel())
						.filters(filters -> filters.condition(2, condition -> {}))
						.build());
	}

	private static SwingFilterTableModel<List<Object>, Integer> createFilterPanelsModel() {
		return SwingFilterTableModel.builder()
						.columns(new TableColumns<List<Object>, Integer>() {
							@Override
							public List<Integer> identifiers() {
								return asList(0, 1, 2);
							}

							@Override
							public Class<?> type(Integer identifier) {
								return asList(String.class, Integer.class, BigInteger.class).get(identifier);
							}

							@Override
							public Object value(List<Object> row, Integer identifier) {
								return row.get(identifier);
							}
						})
						.build();
	}

	@Test
	void filters() {
		FilterTable<TestRow, Integer> table = FilterTable.builder()
						.model(createTestModel(null))
						.filterView(ConditionView.SIMPLE)
						.filters(Filters.ABOVE_HEADER)
						.build();
		JScrollPane scrollPane = new JScrollPane(table);
		// what addNotify() does
		table.configureEnclosingScrollPane();
		JComponent columnHeader = (JComponent) scrollPane.getColumnHeader().getView();
		// the table header with the filter panel above it
		assertSame(columnHeader, table.getTableHeader().getParent());
		assertSame(columnHeader, table.filters().getParent());
		assertEquals(BorderLayout.NORTH, ((BorderLayout) columnHeader.getLayout()).getConstraints(table.filters()));
		// removed, the scroll pane is released
		table.removeNotify();
		assertNull(scrollPane.getColumnHeader().getView());
		// the column header is reused, the table header and the filter panel reclaimed, when added again
		table.configureEnclosingScrollPane();
		assertSame(columnHeader, scrollPane.getColumnHeader().getView());
		assertSame(columnHeader, table.getTableHeader().getParent());
		assertSame(columnHeader, table.filters().getParent());

		// below the header
		FilterTable<TestRow, Integer> below = FilterTable.builder()
						.model(createTestModel(null))
						.filters(Filters.BELOW_HEADER)
						.build();
		JScrollPane belowScrollPane = new JScrollPane(below);
		below.configureEnclosingScrollPane();
		JComponent belowColumnHeader = (JComponent) belowScrollPane.getColumnHeader().getView();
		assertSame(belowColumnHeader, below.getTableHeader().getParent());
		assertEquals(BorderLayout.SOUTH, ((BorderLayout) belowColumnHeader.getLayout()).getConstraints(below.filters()));

		// none by default, the table header alone
		FilterTable<TestRow, Integer> plain = FilterTable.builder()
						.model(createTestModel(null))
						.build();
		JScrollPane plainScrollPane = new JScrollPane(plain);
		plain.configureEnclosingScrollPane();
		assertSame(plain.getTableHeader(), plainScrollPane.getColumnHeader().getView());
		assertNull(plain.filters().getParent());

		// headerless, the filter panel alone
		FilterTable<TestRow, Integer> headerless = FilterTable.builder()
						.model(createTestModel(null))
						.headerless(true)
						.filters(Filters.BELOW_HEADER)
						.build();
		JScrollPane headerlessScrollPane = new JScrollPane(headerless);
		headerless.configureEnclosingScrollPane();
		assertSame(headerlessScrollPane.getColumnHeader().getView(), headerless.filters().getParent());
	}

	@Test
	void builderNullTableModel() {
		assertThrows(Exception.class, () -> FilterTable.builder().model(null));
	}

	@Test
	void doubleClick() {
		AtomicInteger performed = new AtomicInteger();
		AtomicInteger doubleClicked = new AtomicInteger();
		FilterTable<TestRow, Integer> table = FilterTable.builder()
						.model(createTestModel(null))
						.doubleClick(command(performed::incrementAndGet))
						.build();
		table.doubleClicked().addListener(doubleClicked::incrementAndGet);
		// the left button only
		for (int button : new int[] {MouseEvent.BUTTON1, MouseEvent.BUTTON2, MouseEvent.BUTTON3}) {
			table.dispatchEvent(new MouseEvent(table, MouseEvent.MOUSE_CLICKED, 0, 0, 5, 5, 2, false, button));
		}
		assertEquals(1, performed.get());
		assertEquals(1, doubleClicked.get());
	}

	@Test
	void popupSelection() {
		FilterTable<TestRow, Integer> table = createTestTable();
		table.model().items().refresh();
		table.setRowSelectionInterval(0, 0);
		// the row under the mouse is selected
		assertNull(table.getPopupLocation(popupTrigger(table, 2)));
		assertArrayEquals(new int[] {2}, table.getSelectedRows());
		// unless it is already part of the selection
		table.setRowSelectionInterval(1, 3);
		table.getPopupLocation(popupTrigger(table, 2));
		assertArrayEquals(new int[] {1, 2, 3}, table.getSelectedRows());
		// the row, when right of the last column
		table.getPopupLocation(popupTrigger(table, 4, table.getColumnModel().getTotalColumnWidth() + 10));
		assertArrayEquals(new int[] {4}, table.getSelectedRows());
		// the selection is left as is when triggered via the keyboard
		table.getPopupLocation(null);
		assertArrayEquals(new int[] {4}, table.getSelectedRows());
		// and cleared below the last row
		table.getPopupLocation(popupTrigger(table, table.getRowCount()));
		assertArrayEquals(new int[0], table.getSelectedRows());
	}

	private static MouseEvent popupTrigger(FilterTable<?, ?> table, int row) {
		return popupTrigger(table, row, 5);
	}

	private static MouseEvent popupTrigger(FilterTable<?, ?> table, int row, int x) {
		return new MouseEvent(table, MouseEvent.MOUSE_PRESSED, 0, MouseEvent.BUTTON3_DOWN_MASK,
						x, row * table.getRowHeight() + 1, 1, true, MouseEvent.BUTTON3);
	}

	@Test
	void searchField() {
		SwingFilterTableModel.TableColumns<List<String>, Integer> columns = new SwingFilterTableModel.TableColumns<List<String>, Integer>() {
			@Override
			public List<Integer> identifiers() {
				return asList(0, 1);
			}

			@Override
			public Class<?> type(Integer integer) {
				return String.class;
			}

			@Override
			public Object value(List<String> row, Integer integer) {
				return row.get(integer);
			}
		};

		SwingFilterTableModel<List<String>, Integer> tableModel =
						SwingFilterTableModel.builder()
										.columns(columns)
										.items(() -> asList(
														asList("darri", "hidden"),
														asList("dac", "hidden"),
														asList("dansinn", "hidden"),
														asList("dlabo", "hidden")))
										.refresh(true)
										.build();

		FilterTable<List<String>, Integer> filterTable = FilterTable.builder()
						.model(tableModel)
						.build();
		filterTable.columns().visible(1).set(false);

		new JScrollPane(filterTable);

		JTextField searchField = filterTable.searchField();

		searchField.setText("d");
		Observable<RowColumn> searchResult = filterTable.search().results().current();
		assertEquals(0, searchResult.getOrThrow().row());
		searchField.setText("da");
		assertEquals(0, searchResult.getOrThrow().row());
		searchField.setText("dac");
		assertEquals(1, searchResult.getOrThrow().row());
		searchField.setText("dar");
		assertEquals(0, searchResult.getOrThrow().row());
		searchField.setText("dan");
		assertEquals(2, searchResult.getOrThrow().row());
		searchField.setText("dl");
		assertEquals(3, searchResult.getOrThrow().row());
		searchField.setText("darri");
		assertEquals(0, searchResult.getOrThrow().row());
		searchField.setText("dac");
		assertEquals(1, searchResult.getOrThrow().row());
		searchField.setText("dl");
		assertEquals(3, searchResult.getOrThrow().row());
		searchField.setText("dans");
		assertEquals(2, searchResult.getOrThrow().row());
		searchField.setText("dansu");
		assertTrue(searchResult.isNull());

		searchField.setText("");
	}

	@Test
	void selectSearchResult() {
		SwingFilterTableModel.TableColumns<List<String>, Integer> columns = new SwingFilterTableModel.TableColumns<List<String>, Integer>() {
			@Override
			public List<Integer> identifiers() {
				return asList(0, 1);
			}

			@Override
			public Class<?> type(Integer integer) {
				return String.class;
			}

			@Override
			public Object value(List<String> row, Integer integer) {
				return row.get(integer);
			}
		};
		SwingFilterTableModel<List<String>, Integer> tableModel =
						SwingFilterTableModel.builder()
										.columns(columns)
										.items(() -> IntStream.range(0, 12)
														.mapToObj(i -> asList("row" + i, i == 2 || i == 9 ? "hit" : ""))
														.collect(toList()))
										.refresh(true)
										.build();
		FilterTable<List<String>, Integer> table = FilterTable.builder()
						.model(tableModel)
						.build();
		new JScrollPane(table);
		JTextField searchField = table.searchField();

		searchField.setText("hit");
		// a cell in the first column clicked, rows 2 and 9 selected, the anchor at 9, the last one added
		table.getColumnModel().getSelectionModel().setSelectionInterval(0, 0);
		tableModel.selection().indexes().set(asList(2, 9));
		perform(searchField, KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0));
		assertEquals(9, table.search().results().current().getOrThrow().row());

		// the previous result added to the selection, its row already selected
		perform(searchField, KeyStroke.getKeyStroke(KeyEvent.VK_UP, InputEvent.SHIFT_DOWN_MASK));
		assertEquals(asList(2, 9), tableModel.selection().indexes().get());
		// its cell the focused one
		assertEquals(2, table.getSelectionModel().getAnchorSelectionIndex());
		assertEquals(2, table.getSelectionModel().getLeadSelectionIndex());
		assertEquals(1, table.getColumnModel().getSelectionModel().getLeadSelectionIndex());

		// the next result selected
		perform(searchField, KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, KeyEvents.MENU_SHORTCUT_MASK));
		assertEquals(singletonList(9), tableModel.selection().indexes().get());
		assertEquals(9, table.getSelectionModel().getLeadSelectionIndex());
		assertEquals(1, table.getColumnModel().getSelectionModel().getLeadSelectionIndex());

		// the current result's selection toggled, a cell in the first column clicked meanwhile
		table.getColumnModel().getSelectionModel().setSelectionInterval(0, 0);
		perform(searchField, KeyStroke.getKeyStroke(KeyEvent.VK_UP, 0));
		assertEquals(2, table.search().results().current().getOrThrow().row());
		KeyStroke toggle = KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, KeyEvents.MENU_SHORTCUT_MASK);
		perform(searchField, toggle);
		assertEquals(asList(2, 9), tableModel.selection().indexes().get());
		assertEquals(2, table.getSelectionModel().getLeadSelectionIndex());
		assertEquals(1, table.getColumnModel().getSelectionModel().getLeadSelectionIndex());
		table.getColumnModel().getSelectionModel().setSelectionInterval(0, 0);
		perform(searchField, toggle);
		assertEquals(singletonList(9), tableModel.selection().indexes().get());
		assertEquals(2, table.getSelectionModel().getLeadSelectionIndex());
		assertEquals(1, table.getColumnModel().getSelectionModel().getLeadSelectionIndex());
	}

	/** Performs the action bound to the key stroke on the component */
	private static void perform(JComponent component, KeyStroke keyStroke) {
		component.getActionMap().get(component.getInputMap().get(keyStroke))
						.actionPerformed(new ActionEvent(component, ActionEvent.ACTION_PERFORMED, null));
	}

	@Test
	void searchTypedScrollsToTheFirstResult() {
		FilterTable<Integer, Integer> table = createWideTable(false);
		JViewport viewport = table.viewport().get();
		JTextField searchField = table.searchField();
		// the first result current and scrolled to
		searchField.setText("150");
		assertEquals(150, table.search().results().current().getOrThrow().row());
		assertEquals(0, table.search().results().current().getOrThrow().column());
		assertTrue(rowInView(table, viewport, 150));
		// Enter, the next one
		perform(searchField, KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0));
		assertEquals(1, table.search().results().current().getOrThrow().column());
	}

	@Test
	void searchModel() {
		final class Row implements Comparable<Row> {

			private final int id;
			private final String value;

			Row(int id, String value) {
				this.id = id;
				this.value = value;
			}

			@Override
			public int compareTo(Row o) {
				return value.compareTo(o.value);
			}
		}

		List<Row> items = asList(
						new Row(0, "a"),
						new Row(1, "b"),
						new Row(2, "c"),
						new Row(3, "d"),
						new Row(4, "e")
		);

		SwingFilterTableModel<Row, Integer> testModel =
						SwingFilterTableModel.builder()
										.columns(new SwingFilterTableModel.TableColumns<Row, Integer>() {
											@Override
											public List<Integer> identifiers() {
												return asList(0, 1);
											}

											@Override
											public Class<?> type(Integer identifier) {
												return String.class;
											}

											@Override
											public Object value(Row row, Integer identifier) {
												if (identifier == 0) {
													return row.id;
												}

												return row.value;
											}
										})
										.items(() -> items)
										.refresh(true)
										.build();

		FilterTable<Row, Integer> table = FilterTable.builder()
						.model(testModel)
						.build();

		FilterTableSearchModel searchModel = table.search();
		searchModel.searchString().set("b");
		RowColumn rowColumn = searchModel.results().next().orElse(null);
		assertEquals(new DefaultRowColumn(1, 1), rowColumn);
		searchModel.searchString().set("e");
		rowColumn = searchModel.results().next().orElse(null);
		assertEquals(new DefaultRowColumn(4, 1), rowColumn);
		searchModel.searchString().set("c");
		rowColumn = searchModel.results().previous().orElse(null);
		assertEquals(new DefaultRowColumn(2, 1), rowColumn);
		searchModel.searchString().set("x");
		rowColumn = searchModel.results().next().orElse(null);
		assertNull(rowColumn);

		table.model().sort().descending(1);

		searchModel.searchString().set("b");
		rowColumn = searchModel.results().next().orElse(null);
		assertEquals(new DefaultRowColumn(3, 1), rowColumn);
		searchModel.searchString().set("e");
		rowColumn = searchModel.results().previous().orElse(null);
		assertEquals(new DefaultRowColumn(0, 1), rowColumn);

		searchModel.regularExpression().set(true);
		searchModel.searchString().set("(?i)B");
		rowColumn = searchModel.results().next().orElse(null);
		assertEquals(new DefaultRowColumn(3, 1), rowColumn);

		Predicate<String> predicate = item -> item.equals("b") || item.equals("e");

		searchModel.predicate().set(predicate);
		rowColumn = searchModel.results().previous().orElse(null);
		assertEquals(new DefaultRowColumn(3, 1), rowColumn);
		rowColumn = searchModel.results().previous().orElse(null);
		assertEquals(new DefaultRowColumn(0, 1), rowColumn);

		assertEquals(asList(
						new DefaultRowColumn(0, 1),
						new DefaultRowColumn(3, 1)
		), searchModel.results().get());

		table.model().sort().ascending(1);
		table.columns().moveColumn(1, 0);

		testModel.items().refresh();
		searchModel.searchString().set("b");
		rowColumn = searchModel.results().next().orElse(null);
		assertEquals(new DefaultRowColumn(1, 0), rowColumn);
		searchModel.searchString().set("e");
		rowColumn = searchModel.results().next().orElse(null);
		assertEquals(new DefaultRowColumn(4, 0), rowColumn);
		searchModel.searchString().set("c");
		rowColumn = searchModel.results().previous().orElse(null);
		assertEquals(new DefaultRowColumn(2, 0), rowColumn);
		searchModel.searchString().set("x");
		rowColumn = searchModel.results().next().orElse(null);
		assertNull(rowColumn);

		table.model().sort().descending(0);

		searchModel.searchString().set("b");
		rowColumn = searchModel.results().next().orElse(null);
		assertEquals(new DefaultRowColumn(3, 0), rowColumn);
		searchModel.searchString().set("e");
		rowColumn = searchModel.results().previous().orElse(null);
		assertEquals(new DefaultRowColumn(0, 0), rowColumn);

		searchModel.regularExpression().set(true);
		searchModel.searchString().set("(?i)B");
		rowColumn = searchModel.results().next().orElse(null);
		assertEquals(new DefaultRowColumn(3, 0), rowColumn);

		predicate = item -> item.equals("b") || item.equals("e");

		searchModel.predicate().set(predicate);
		rowColumn = searchModel.results().previous().orElse(null);
		assertEquals(new DefaultRowColumn(3, 0), rowColumn);
		rowColumn = searchModel.results().previous().orElse(null);
		assertEquals(new DefaultRowColumn(0, 0), rowColumn);

		table.model().sort().ascending(0);
		searchModel.predicate().set(predicate);// clear

		assertTrue(testModel.selection().isSelectionEmpty());
		searchModel.results().select().next();
		assertEquals(singletonList(1), testModel.selection().indexes().get());
		searchModel.results().select().next();
		assertEquals(singletonList(4), testModel.selection().indexes().get());

		searchModel.predicate().set(predicate);// clear

		searchModel.results().select().previous();
		assertEquals(singletonList(4), testModel.selection().indexes().get());
		searchModel.results().select().addPrevious();
		assertEquals(asList(1, 4), testModel.selection().indexes().get());

		assertEquals(2, testModel.selection().count());

		// one notification per search
		AtomicInteger notifications = new AtomicInteger();
		searchModel.results().addListener(notifications::incrementAndGet);
		searchModel.predicate().set(item -> item.equals("b") || item.equals("e"));
		assertEquals(1, notifications.get());
		assertTrue(searchModel.results().contains(1, 0));
		assertTrue(searchModel.results().contains(4, 0));
		assertFalse(searchModel.results().contains(1, 1));
		assertFalse(searchModel.results().contains(0, 0));
		searchModel.searchString().set("x");
		assertEquals(2, notifications.get());
		assertFalse(searchModel.results().contains(1, 0));

		//the results before the change, not a view of the current ones
		List<Change<List<RowColumn>>> changes = new ArrayList<>();
		searchModel.results().changed().addConsumer(changes::add);
		searchModel.searchString().set("b");
		searchModel.searchString().set("c");
		assertEquals(2, changes.size());
		assertEquals(emptyList(), changes.get(0).previous());
		assertEquals(singletonList(new DefaultRowColumn(1, 0)), changes.get(0).current());
		assertEquals(singletonList(new DefaultRowColumn(1, 0)), changes.get(1).previous());
		assertEquals(singletonList(new DefaultRowColumn(2, 0)), changes.get(1).current());
		assertSame(searchModel.results().current().changed(), searchModel.results().current().changed());
	}

	@Test
	void sorting() {
		FilterTable<TestRow, Integer> table = createTestTable();
		SwingFilterTableModel<TestRow, Integer> tableModel = table.model();
		AtomicInteger actionsPerformed = new AtomicInteger();
		Runnable consumer = actionsPerformed::incrementAndGet;
		table.model().sort().observer().addListener(consumer);

		tableModel.items().refresh();
		FilterTableSort<TestRow, Integer> sortModel = table.model().sort();
		sortModel.order(0).set(SortOrder.DESCENDING);
		assertEquals(SortOrder.DESCENDING, sortModel.columns().get(0).sortOrder());
		assertEquals(E, tableModel.items().included().get(0));
		assertEquals(1, actionsPerformed.get());
		sortModel.order(0).set(SortOrder.ASCENDING);
		assertEquals(SortOrder.ASCENDING, sortModel.columns().get(0).sortOrder());
		assertEquals(A, tableModel.items().included().get(0));
		assertEquals(0, sortModel.columns().get().get(0).identifier());
		assertEquals(2, actionsPerformed.get());

		sortModel.order(0).set(SortOrder.DESCENDING);
		tableModel.items().refresh();
		assertEquals(A, tableModel.items().included().get(4));
		assertEquals(E, tableModel.items().included().get(0));
		sortModel.order(0).set(SortOrder.ASCENDING);

		List<TestRow> items = new ArrayList<>();
		items.add(NULL);
		tableModel.items().included().add(0, items);
		sortModel.order(0).set(SortOrder.ASCENDING);
		assertEquals(0, tableModel.items().included().indexOf(NULL));
		sortModel.order(0).set(SortOrder.DESCENDING);
		assertEquals(tableModel.items().included().size() - 1, tableModel.items().included().indexOf(NULL));

		tableModel.items().refresh();
		items.add(NULL);
		tableModel.items().included().add(0, items);
		sortModel.order(0).set(SortOrder.ASCENDING);
		assertEquals(0, tableModel.items().included().indexOf(NULL));
		sortModel.order(0).set(SortOrder.DESCENDING);
		assertEquals(tableModel.items().included().size() - 2, tableModel.items().included().indexOf(NULL));
		sortModel.order(0).set(SortOrder.UNSORTED);
		table.model().sort().observer().removeListener(consumer);
	}

	@Test
	void customSorting() {
		FilterTable<TestRow, Integer> table = createTestTable(Comparator.reverseOrder());
		SwingFilterTableModel<TestRow, Integer> tableModel = table.model();
		tableModel.items().refresh();
		FilterTableSort<TestRow, Integer> sortModel = table.model().sort();
		sortModel.order(0).set(SortOrder.ASCENDING);
		assertEquals(E, tableModel.items().included().get(0));
		sortModel.order(0).set(SortOrder.DESCENDING);
		assertEquals(A, tableModel.items().included().get(0));
	}

	@Test
	void selectionAndSorting() {
		FilterTable<TestRow, Integer> table = createTestTable();
		SwingFilterTableModel<TestRow, Integer> tableModel = table.model();
		tableModel.items().refresh();
		assertTrue(tableModelContainsAll(ITEMS, false, tableModel));

		//test selection and filtering together
		FilterListSelection<TestRow> selectionModel = tableModel.selection();
		tableModel.selection().index().set(3);
		assertEquals(3, selectionModel.index().get());

		tableModel.filters().get(0).operands().equal().set("d");
		tableModel.filters().get(0).enabled().set(false);

		selectionModel.indexes().set(singletonList(3));
		assertEquals(3, selectionModel.getMinSelectionIndex());
		// the filter cleared, the items are in their original order
		assertEquals(ITEMS.get(3), selectionModel.item().get());

		table.model().sort().ascending(0);
		assertEquals(ITEMS.get(3), selectionModel.item().get());
		assertEquals(3, selectionModel.getMinSelectionIndex());

		tableModel.selection().indexes().set(singletonList(0));
		assertEquals(ITEMS.get(0), selectionModel.item().get());
		table.model().sort().descending(0);
		assertEquals(4, selectionModel.getMinSelectionIndex());

		assertEquals(singletonList(4), selectionModel.indexes().get());
		assertEquals(ITEMS.get(0), selectionModel.item().get());
		assertEquals(4, selectionModel.getMinSelectionIndex());
		assertEquals(ITEMS.get(0), selectionModel.item().get());
	}

	@Test
	void columnModel() {
		FilterTableColumn<Integer> column = createTestTable().columns().columnAt(0);
		assertEquals(0, column.identifier());
	}

	@Test
	void cellRenderers() {
		final class Row {}

		SwingFilterTableModel.TableColumns<Row, Integer> columns = new SwingFilterTableModel.TableColumns<>() {
			@Override
			public List<Integer> identifiers() {
				return List.of(0, 1);
			}

			@Override
			public Class<?> type(Integer identifier) {
				return Integer.class;
			}

			@Override
			public Object value(Row row, Integer identifier) {
				return 1;
			}
		};

		SwingFilterTableModel<Row, Integer> model = SwingFilterTableModel.builder()
						.columns(columns)
						.build();
		model.items().add(new Row());

		FilterTableCellRenderer<Row, Integer, Integer> oneRenderer = FilterTableCellRenderer.<Row, Integer>builder()
						.type(Integer.class)
						.horizontalAlignment(SwingConstants.LEFT)
						.build();

		FilterTable<Row, Integer> table = FilterTable.builder()
						.model(model)
						.cellRenderer(0, Integer.class, renderer ->
										renderer.horizontalAlignment(SwingConstants.CENTER))
						.cellRenderers((identifier, tableModel) -> oneRenderer)
						// Trigger the condition panel to be built right away
						.filterView(ConditionView.SIMPLE)
						.build();

		assertSame(oneRenderer, table.columns().columnAt(1).getCellRenderer());
		assertSame(oneRenderer, table.getCellRenderer(0, 1));

		// Should follow cell renderer alignment
		NumberField<Integer> equalComponent = (NumberField<Integer>)
						((ColumnConditionPanel<Integer>) table.filters().get(0)).operands().equal().get();
		assertEquals(SwingConstants.CENTER, equalComponent.getHorizontalAlignment());
		equalComponent = (NumberField<Integer>) ((ColumnConditionPanel<Integer>) table.filters().get(1)).operands().equal().get();
		assertEquals(SwingConstants.LEFT, equalComponent.getHorizontalAlignment());
	}

	@Test
	void scrollToAdded() {
		FilterTable<TestRow, Integer> table = FilterTable.builder()
						.model(createTestModel(null))
						.scrollToAdded(true)
						.build();
		JScrollPane scrollPane = new JScrollPane(table);
		scrollPane.setPreferredSize(new Dimension(200, 200));
		SwingFilterTableModel<TestRow, Integer> model = table.model();
		List<TestRow> rows = IntStream.range(0, 100)
						.mapToObj(i -> new TestRow("" + i))
						.collect(toList());

		model.items().add(rows);
		model.sort().ascending(0);
		model.items().add(new TestRow("200"));

		JViewport viewport = table.viewport().get();
		int row = table.rowAtPoint(viewport.getViewPosition());
		TestRow testRow = model.items().included().get(row);
		assertEquals("200", testRow.value);

		rows = IntStream.range(301, 350)
						.mapToObj(i -> new TestRow("" + i))
						.collect(toList());

		model.items().add(rows);
		row = table.rowAtPoint(viewport.getViewPosition());
		testRow = model.items().included().get(row);
		assertEquals("301", testRow.value);

		model.sort().clear();

		model.items().included().add(0, new TestRow("400"));
		row = table.rowAtPoint(viewport.getViewPosition());
		testRow = model.items().included().get(row);
		assertEquals(0, row);
		assertEquals("400", testRow.value);

		model.items().included().add(20, new TestRow("401"));
		row = table.rowAtPoint(viewport.getViewPosition());
		testRow = model.items().included().get(row);
		assertEquals(20, row);
		assertEquals("401", testRow.value);
	}

	@Test
	void scrollToAddedDoesNotFollowAReplacement() {
		// A refresh replaces the items, which the model reports as a deletion of every row followed by an
		// addition of every row - scrolling to the topmost "added" one would drop the user back at the top
		// on every refresh, wherever they had scrolled to.
		// Deliberately not setting scrollToAddedItem here, so this also pins its default to true - without
		// which the added-row assertion at the end fails.
		FilterTable<TestRow, Integer> table = FilterTable.builder()
						.model(createTestModel(null))
						.build();
		JScrollPane scrollPane = new JScrollPane(table);
		scrollPane.setPreferredSize(new Dimension(200, 200));
		SwingFilterTableModel<TestRow, Integer> model = table.model();
		List<TestRow> rows = IntStream.range(0, 100)
						.mapToObj(i -> new TestRow("" + i))
						.collect(toList());
		model.items().add(rows);

		JViewport viewport = table.viewport().get();
		table.scrollTo().rowColumn(80, 0, CenterOnScroll.NEITHER);
		int scrolledTo = table.rowAtPoint(viewport.getViewPosition());
		assertTrue(scrolledTo > 0, "the table must be scrolled away from the top for this to mean anything");

		// the same rows arriving again, as an unchanged query returns them
		model.items().set(rows);
		assertEquals(scrolledTo, table.rowAtPoint(viewport.getViewPosition()));

		// a genuinely added row is still scrolled to
		model.items().included().add(0, new TestRow("added"));
		assertEquals(0, table.rowAtPoint(viewport.getViewPosition()));
		assertEquals("added", model.items().included().get(0).value);
	}

	@Test
	void nullIntercellSpacingAndGridColorForTheDefaults() {
		FilterTable<TestRow, Integer> defaults = FilterTable.builder()
						.model(createTestModel(null))
						.intercellSpacing(null)
						.gridColor(null)
						.build();
		assertEquals(UIManager.getColor("Table.gridColor"), defaults.getGridColor());
		FilterTable<TestRow, Integer> specified = FilterTable.builder()
						.model(createTestModel(null))
						.intercellSpacing(new Dimension(3, 3))
						.gridColor(Color.RED)
						.build();
		assertEquals(new Dimension(3, 3), specified.getIntercellSpacing());
		assertEquals(Color.RED, specified.getGridColor());
	}

	@Test
	void scrollToSelected() {
		// Deliberately not setting scrollToSelected, pinning its default to true
		FilterTable<TestRow, Integer> table = FilterTable.builder()
						.model(createTestModel(null))
						.build();
		JScrollPane scrollPane = new JScrollPane(table);
		SwingFilterTableModel<TestRow, Integer> model = table.model();
		model.items().add(IntStream.range(0, 100)
						.mapToObj(i -> new TestRow("" + i))
						.collect(toList()));
		scrollPane.setSize(200, 200);
		scrollPane.doLayout();
		JViewport viewport = table.viewport().get();
		assertTrue(visible(table, viewport, 0));
		assertFalse(visible(table, viewport, 60));

		// selected by set() as well as by add()
		model.selection().indexes().set(asList(70, 60));
		assertTrue(visible(table, viewport, 60));
		model.selection().indexes().add(90);
		assertTrue(visible(table, viewport, 90));

		// a row removed from the selection is no reason to scroll to those still selected
		table.scrollTo().rowColumn(30, 0, CenterOnScroll.NEITHER);
		Point position = viewport.getViewPosition();
		model.selection().indexes().remove(90);
		assertEquals(position, viewport.getViewPosition());

		// a sort moving the selected rows is
		model.sort().ascending(0);
		assertTrue(visible(table, viewport, model.selection().index().get()));
	}

	private static boolean visible(FilterTable<?, ?> table, JViewport viewport, int row) {
		return viewport.getViewRect().intersects(table.getCellRect(row, 0, true));
	}

	@Test
	void visibleRows() {
		SwingFilterTableModel<Integer, Integer> model = SwingFilterTableModel.builder()
						.columns(new TableColumns<Integer, Integer>() {
							@Override
							public List<Integer> identifiers() {
								return singletonList(0);
							}

							@Override
							public Class<?> type(Integer identifier) {
								return Integer.class;
							}

							@Override
							public Object value(Integer row, Integer identifier) {
								return row;
							}
						})
						.build();
		model.items().set(IntStream.range(0, 20).boxed().collect(toList()));
		FilterTable<Integer, Integer> table = FilterTable.builder()
						.model(model)
						.visibleRows(10)
						.build();
		assertTrue(table.getRowMargin() > 0, "a row margin for this to mean anything");
		// where the eleventh row begins
		assertEquals(table.getCellRect(10, 0, true).y, table.getPreferredScrollableViewportSize().height);
	}

	@Test
	void scrollToRowColumn() {
		FilterTable<Integer, Integer> table = createWideTable(false);
		JViewport viewport = table.viewport().get();
		Rectangle cell = table.getCellRect(100, 15, true);
		for (CenterOnScroll centerOn : CenterOnScroll.values()) {
			viewport.setViewPosition(new Point(0, 0));
			table.scrollTo().rowColumn(100, 15, centerOn);
			Rectangle view = viewport.getViewRect();
			assertTrue(view.contains(cell), centerOn.name());
			if (centerOn == CenterOnScroll.COLUMN || centerOn == CenterOnScroll.BOTH) {
				assertTrue(Math.abs(view.getCenterX() - cell.getCenterX()) <= 1, centerOn.name());
			}
			if (centerOn == CenterOnScroll.ROW || centerOn == CenterOnScroll.BOTH) {
				assertTrue(Math.abs(view.getCenterY() - cell.getCenterY()) <= 1, centerOn.name());
			}
		}
	}

	@Test
	void scrollToSelectedLeavesTheHorizontalPosition() {
		FilterTable<Integer, Integer> table = createWideTable(true);
		SwingFilterTableModel<Integer, Integer> model = table.model();
		JViewport viewport = table.viewport().get();
		// no lead column, a visible row and then one out of view
		viewport.setViewPosition(new Point(900, 0));
		model.selection().index().set(2);
		assertEquals(new Point(900, 0), viewport.getViewPosition());
		model.selection().index().set(100);
		assertEquals(900, viewport.getViewPosition().x);
		assertTrue(rowInView(table, viewport, 100));
		// the lead column out of view
		table.setColumnSelectionInterval(1, 2);
		viewport.setViewPosition(new Point(900, 0));
		model.selection().index().set(2);
		assertEquals(new Point(900, 0), viewport.getViewPosition());
		model.selection().index().set(150);
		assertEquals(900, viewport.getViewPosition().x);
		assertTrue(rowInView(table, viewport, 150));
		// a sort by a header click, moving the selected row, keeps the selected columns
		viewport.setViewPosition(new Point(900, 0));
		Rectangle header = table.getTableHeader().getHeaderRect(14);
		MouseEvent click = new MouseEvent(table.getTableHeader(), MouseEvent.MOUSE_CLICKED, 0, 0,
						header.x + 10, header.y + 5, 1, false, MouseEvent.BUTTON1);
		table.getTableHeader().dispatchEvent(click);
		table.getTableHeader().dispatchEvent(click);
		assertEquals(SortOrder.DESCENDING, model.sort().columns().get(14).sortOrder());
		assertEquals(49, model.selection().index().get());
		assertEquals(asList(1, 2), table.columns().selection().indexes().get());
		assertEquals(900, viewport.getViewPosition().x);
		assertTrue(rowInView(table, viewport, 49));
	}

	@Test
	void gestureEndingAnEditWhichMovesItsRow() {
		FilterTable<String[], Integer> table = createEditedTable();
		// a press on the row of 'c', the edit moving 'b' to the end
		click(table, 2, 1);
		assertEquals(asList("a", "c", "d", "e", "z"), names(table));
		assertEquals("c", table.model().selection().item().getOrThrow()[1]);
		// a double click, two presses
		table = createEditedTable();
		click(table, 2, 2);
		assertTrue(table.isEditing());
		assertEquals("c", table.model().items().included().get(table.getEditingRow())[1]);
		table.getCellEditor().cancelCellEditing();
		// a filter on the column edited, 'b' leaving
		table = createEditedTable();
		table.model().items().included().predicate().set(row -> !row[1].startsWith("z"));
		click(table, 2, 1);
		assertEquals(asList("a", "c", "d", "e"), names(table));
		assertEquals("c", table.model().selection().item().getOrThrow()[1]);
		// Tab in the editor, to the next column of the edited row
		table = createEditedTable();
		assertTrue(SwingUtilities.processKeyBindings(new KeyEvent(table.getEditorComponent(), KEY_PRESSED, 0, 0, KeyEvent.VK_TAB, '\t')));
		assertFalse(table.isEditing());
		assertEquals(4, table.getSelectionModel().getLeadSelectionIndex());
		assertEquals(2, table.getColumnModel().getSelectionModel().getLeadSelectionIndex());
	}

	@Test
	void rowHeightsAfterAnEditCancelledByARowInsertedAbove() {
		FilterTable<String[], Integer> table = createEditedTable();
		assertTrue(table.getRowHeight(1) > table.getRowHeight());
		// sorted first, the edit cancelled, the taller row moved down by one
		table.model().items().included().add(0, new String[] {"id 0", "0", "note of 0"});
		assertFalse(table.isEditing());
		for (int row = 0; row < table.getRowCount(); row++) {
			assertEquals(table.getRowHeight(), table.getRowHeight(row));
		}
	}

	@Test
	void rowsFillingTheViewportBelowATallerRow() {
		FilterTable<String[], Integer> table = FilterTable.builder()
						.model(createEditableModel())
						.rowsFillViewport(true)
						.cellRenderer(1, String.class, renderer -> renderer.background((filterTable, row, identifier, value) -> Color.RED))
						.build();
		JScrollPane scrollPane = new JScrollPane(table);
		scrollPane.setSize(300, 300);
		scrollPane.doLayout();
		scrollPane.getViewport().doLayout();
		table.editCellAt(0, 0);
		assertTrue(table.getRowHeight(0) > table.getRowHeight());
		table.doLayout();
		BufferedImage image = new BufferedImage(table.getWidth(), table.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics graphics = image.getGraphics();
		table.paint(graphics);
		graphics.dispose();
		// the last row red, but for its grid line, not painted over by the rows filling the viewport
		Rectangle last = table.getCellRect(4, 1, true);
		int red = 0;
		for (int y = last.y; y < last.y + last.height; y++) {
			if (image.getRGB(last.x + last.width / 2, y) == Color.RED.getRGB()) {
				red++;
			}
		}
		assertEquals(last.height - 1, red);
	}

	// 'b' being edited to 'z', the table sorted by the column edited
	private static FilterTable<String[], Integer> createEditedTable() {
		SwingFilterTableModel<String[], Integer> model = createEditableModel();
		model.sort().ascending(1);
		FilterTable<String[], Integer> table = FilterTable.builder()
						.model(model)
						.build();
		table.setSize(300, 200);
		table.changeSelection(1, 1, false, false);
		table.editCellAt(1, 1);
		((JTextField) table.getEditorComponent()).setText("z");

		return table;
	}

	// the rows a to e, editable
	private static SwingFilterTableModel<String[], Integer> createEditableModel() {
		SwingFilterTableModel<String[], Integer> model = SwingFilterTableModel.<String[], Integer>builder()
						.columns(new TableColumns<String[], Integer>() {
							@Override
							public List<Integer> identifiers() {
								return asList(0, 1, 2);
							}

							@Override
							public Class<?> type(Integer identifier) {
								return String.class;
							}

							@Override
							public Object value(String[] row, Integer identifier) {
								return row[identifier];
							}
						})
						.rowEditor(tableModel -> new RowEditor<String[], Integer>() {
							@Override
							public boolean editable(String[] row, Integer identifier) {
								return true;
							}

							@Override
							public void set(@Nullable Object value, int rowIndex, String[] row, Integer identifier) {
								String[] replacement = row.clone();
								replacement[identifier] = (String) value;
								tableModel.items().included().set(rowIndex, replacement);
							}
						})
						.build();
		model.items().set(Stream.of("a", "b", "c", "d", "e")
						.map(name -> new String[] {"id " + name, name, "note of " + name})
						.collect(toList()));

		return model;
	}

	private static List<String> names(FilterTable<String[], Integer> table) {
		return table.model().items().included().get().stream()
						.map(row -> row[1])
						.collect(toList());
	}

	// the presses and releases of a click on the given row, at the one point, as the rows were when the click began, the
	// row being edited taller while its edit lasts, as tall as the editor
	private static void click(FilterTable<?, ?> table, int row, int clickCount) {
		Rectangle cell = table.getCellRect(row, 1, false);
		int x = cell.x + cell.width / 2;
		int y = cell.y + cell.height / 2;
		for (int count = 1; count <= clickCount; count++) {
			table.dispatchEvent(new MouseEvent(table, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(),
							InputEvent.BUTTON1_DOWN_MASK, x, y, count, false, MouseEvent.BUTTON1));
			table.dispatchEvent(new MouseEvent(table, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(),
							0, x, y, count, false, MouseEvent.BUTTON1));
		}
	}

	private static boolean rowInView(FilterTable<?, ?> table, JViewport viewport, int row) {
		Rectangle view = viewport.getViewRect();
		Rectangle cell = table.getCellRect(row, 0, true);

		return cell.y >= view.y && cell.y + cell.height <= view.y + view.height;
	}

	private static FilterTable<Integer, Integer> createWideTable(boolean cellSelection) {
		List<Integer> columns = IntStream.range(0, 30).boxed().collect(toList());
		SwingFilterTableModel<Integer, Integer> model = SwingFilterTableModel.builder()
						.columns(new TableColumns<Integer, Integer>() {
							@Override
							public List<Integer> identifiers() {
								return columns;
							}

							@Override
							public Class<?> type(Integer identifier) {
								return Integer.class;
							}

							@Override
							public Object value(Integer row, Integer identifier) {
								return row;
							}
						})
						.build();
		model.items().set(IntStream.range(0, 200).boxed().collect(toList()));
		FilterTable<Integer, Integer> table = FilterTable.builder()
						.model(model)
						.cellSelection(cellSelection)
						.build();
		JScrollPane scrollPane = new JScrollPane(table);
		scrollPane.setSize(400, 300);
		scrollPane.doLayout();
		scrollPane.getViewport().doLayout();

		return table;
	}

	/**
	 * Note that this method be made static and called from a main() method, in order to play with table editing
	 */
	@Test
	void tableEditTest() {

		enum TestEnum {
			ONE, TWO, THREE;
		}

		class Row {
			private static final List<Class<?>> COLUMN_TYPES = asList(
							LocalTime.class, LocalDate.class, LocalDateTime.class, OffsetDateTime.class,
							String.class, Short.class, Integer.class, Long.class, Double.class, BigInteger.class,
							BigDecimal.class, Boolean.class, TestEnum.class, Character.class);

			private LocalTime localTime;
			private LocalDate localDate;
			private LocalDateTime localDateTime;
			private OffsetDateTime offsetDateTime;
			private String string;
			private Short shortValue;
			private Integer integer;
			private Long longValue;
			private Double doubleValue;
			private BigInteger bigInteger;
			private BigDecimal bigDecimal;
			private Boolean booleanValue;
			private TestEnum enumValue;
			private Character character;

			private Row(LocalTime localTime, LocalDate localDate, LocalDateTime localDateTime, OffsetDateTime offsetDateTime,
									String string, Short shortValue, Integer integer, Long longValue, Double doubleValue, BigInteger bigInteger,
									BigDecimal bigDecimal, Boolean booleanValue, TestEnum enumValue, Character character) {
				this.localTime = localTime;
				this.localDate = localDate;
				this.localDateTime = localDateTime;
				this.offsetDateTime = offsetDateTime;
				this.string = string;
				this.shortValue = shortValue;
				this.integer = integer;
				this.longValue = longValue;
				this.doubleValue = doubleValue;
				this.bigInteger = bigInteger;
				this.bigDecimal = bigDecimal;
				this.booleanValue = booleanValue;
				this.enumValue = enumValue;
				this.character = character;
			}
		}

		SwingFilterTableModel.TableColumns<Row, Integer> columns = new SwingFilterTableModel.TableColumns<Row, Integer>() {

			private static final List<Integer> IDENTIFIERS = IntStream.range(0, 14).boxed().collect(toList());

			@Override
			public List<Integer> identifiers() {
				return IDENTIFIERS;
			}

			@Override
			public Class<?> type(Integer identifier) {
				return Row.COLUMN_TYPES.get(identifier);
			}

			@Override
			public String caption(Integer identifier) {
				return Row.COLUMN_TYPES.get(identifier).getSimpleName();
			}

			@Override
			public Object value(Row row, Integer identifier) {
				switch (identifier) {
					case 0:
						return row.localTime;
					case 1:
						return row.localDate;
					case 2:
						return row.localDateTime;
					case 3:
						return row.offsetDateTime;
					case 4:
						return row.string;
					case 5:
						return row.shortValue;
					case 6:
						return row.integer;
					case 7:
						return row.longValue;
					case 8:
						return row.doubleValue;
					case 9:
						return row.bigInteger;
					case 10:
						return row.bigDecimal;
					case 11:
						return row.booleanValue;
					case 12:
						return row.enumValue;
					case 13:
						return row.character;
					default:
						throw new IllegalArgumentException();
				}
			}
		};
		SwingFilterTableModel.RowEditor<Row, Integer> rowEditor = new SwingFilterTableModel.RowEditor<Row, Integer>() {

			@Override
			public boolean editable(Row row, Integer identifier) {
				return true;
			}

			@Override
			public void set(Object value, int rowIndex, Row row, Integer identifier) {
				switch (identifier) {
					case 0:
						row.localTime = (LocalTime) value;
						break;
					case 1:
						row.localDate = (LocalDate) value;
						break;
					case 2:
						row.localDateTime = (LocalDateTime) value;
						break;
					case 3:
						row.offsetDateTime = (OffsetDateTime) value;
						break;
					case 4:
						row.string = (String) value;
						break;
					case 5:
						row.shortValue = (Short) value;
						break;
					case 6:
						row.integer = (Integer) value;
						break;
					case 7:
						row.longValue = (Long) value;
						break;
					case 8:
						row.doubleValue = (Double) value;
						break;
					case 9:
						row.bigInteger = (BigInteger) value;
						break;
					case 10:
						row.bigDecimal = (BigDecimal) value;
						break;
					case 11:
						row.booleanValue = (Boolean) value;
						break;
					case 12:
						row.enumValue = (TestEnum) value;
						break;
					case 13:
						row.character = (Character) value;
						break;
					default:
						throw new IllegalArgumentException();
				}
			}
		};

		SwingFilterTableModel<Row, Integer> model = SwingFilterTableModel.builder()
						.columns(columns)
						.rowEditor(m -> rowEditor)
						.items(() -> asList(
										new Row(LocalTime.now(), LocalDate.now(), LocalDateTime.now(), OffsetDateTime.now(), "Test",
														(short) 10, 42, 24345L, 12.456, BigInteger.valueOf(1200),
														BigDecimal.valueOf(499.999), false, TestEnum.ONE, 'a'),
										new Row(LocalTime.now(), LocalDate.now(), LocalDateTime.now(), OffsetDateTime.now(), "Best",
														(short) 11, 43, 2345L, 2124.456, BigInteger.valueOf(1202000),
														BigDecimal.valueOf(49900.999), true, TestEnum.TWO, 'B')
						))
						.build();

		FilterTable<Row, Integer> table = FilterTable.builder()
						.model(model)
						.build();

		model.items().refresh();

		for (int i = 0; i < columns.identifiers().size(); i++) {
			table.editCellAt(0, i);
			table.getCellEditor().stopCellEditing();
		}

//		Dialogs.builder()
//						.component(new JScrollPane(table))
//						.show();
	}

	@Test
	void moveResizeColumnWithoutKeyStroke() {
		// one direction unbound, the other still works
		FilterTable<List<Object>, Integer> table = FilterTable.builder()
						.model(createFilterPanelsModel())
						.keyStroke(MOVE_COLUMN_LEFT, null)
						.keyStroke(INCREASE_COLUMN_SIZE, null)
						.build();
		table.getColumnModel().getSelectionModel().setSelectionInterval(0, 0);
		assertTrue(press(table, MOVE_COLUMN_RIGHT.defaultKeystroke().getOrThrow()));
		assertEquals(0, table.columns().columnAt(1).identifier());
		assertFalse(press(table, MOVE_COLUMN_LEFT.defaultKeystroke().getOrThrow()));
		table.getColumnModel().getSelectionModel().setSelectionInterval(1, 1);
		int width = table.columns().columnAt(1).getWidth();
		assertTrue(press(table, DECREASE_COLUMN_SIZE.defaultKeystroke().getOrThrow()));
		assertTrue(table.columns().columnAt(1).getWidth() < width);
		assertFalse(press(table, INCREASE_COLUMN_SIZE.defaultKeystroke().getOrThrow()));
	}

	@Test
	void resizeColumnFromTheKeyboard() {
		FilterTable<List<Object>, Integer> table = FilterTable.builder()
						.model(createFilterPanelsModel())
						.build();
		table.getColumnModel().getSelectionModel().setSelectionInterval(1, 1);
		int width = table.columns().columnAt(1).getWidth();
		assertTrue(press(table, INCREASE_COLUMN_SIZE.defaultKeystroke().getOrThrow()));
		assertTrue(table.columns().columnAt(1).getWidth() > width);
		// no longer the header's resizing column, the table's next layout spreading a change of its width over them all
		assertNull(table.getTableHeader().getResizingColumn());
		FilterTable<List<Object>, Integer> headerless = FilterTable.builder()
						.model(createFilterPanelsModel())
						.headerless(true)
						.build();
		headerless.getColumnModel().getSelectionModel().setSelectionInterval(1, 1);
		width = headerless.columns().columnAt(1).getPreferredWidth();
		assertTrue(press(headerless, DECREASE_COLUMN_SIZE.defaultKeystroke().getOrThrow()));
		assertTrue(headerless.columns().columnAt(1).getPreferredWidth() < width);
	}

	@Test
	void moveColumnFromTheKeyboardScrollsSideways() {
		FilterTable<Integer, Integer> table = createWideTable(false);
		JViewport viewport = table.viewport().get();
		table.model().selection().index().set(3);
		viewport.setViewPosition(new Point(0, 1600));
		table.getColumnModel().getSelectionModel().setSelectionInterval(1, 1);
		assertTrue(press(table, MOVE_COLUMN_RIGHT.defaultKeystroke().getOrThrow()));
		assertEquals(1, table.columns().columnAt(2).identifier());
		assertEquals(new Point(0, 1600), viewport.getViewPosition());
		// the first column moved left, to the end, the view following it
		table.getColumnModel().getSelectionModel().setSelectionInterval(0, 0);
		assertTrue(press(table, MOVE_COLUMN_LEFT.defaultKeystroke().getOrThrow()));
		assertEquals(0, table.columns().columnAt(29).identifier());
		Rectangle view = viewport.getViewRect();
		Rectangle column = table.getCellRect(0, 29, true);
		assertTrue(column.x >= view.x && column.x + column.width <= view.x + view.width);
		assertEquals(1600, view.y);
	}

	@Test
	void scrollToColumnSideways() {
		FilterTable<Integer, Integer> table = createWideTable(false);
		JViewport viewport = table.viewport().get();
		// the row at the top cut
		int y = 100 * table.getRowHeight() + table.getRowHeight() / 2;
		viewport.setViewPosition(new Point(0, y));
		table.scrollTo().column(20);
		Rectangle view = viewport.getViewRect();
		Rectangle column = table.getCellRect(0, 20, true);
		assertTrue(column.x >= view.x && column.x + column.width <= view.x + view.width);
		assertEquals(y, view.y);
	}

	@Test
	void toggleAutoResizeModeControls() {
		FilterTable<TestRow, Integer> table = createTestTable();
		int listeners = table.getPropertyChangeListeners("autoResizeMode").length;
		Controls first = table.createToggleAutoResizeModeControls();
		Controls second = table.createToggleAutoResizeModeControls();
		table.createToggleAutoResizeModeControls();
		assertTrue(table.getPropertyChangeListeners("autoResizeMode").length <= listeners + 1);
		// the controls of each in step with the table
		((ToggleControl) first.actions().get(JTable.AUTO_RESIZE_ALL_COLUMNS)).value().set(true);
		assertEquals(JTable.AUTO_RESIZE_ALL_COLUMNS, table.getAutoResizeMode());
		assertEquals(true, ((ToggleControl) second.actions().get(JTable.AUTO_RESIZE_ALL_COLUMNS)).value().get());
		table.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
		assertEquals(true, ((ToggleControl) first.actions().get(JTable.AUTO_RESIZE_LAST_COLUMN)).value().get());
		assertEquals(false, ((ToggleControl) second.actions().get(JTable.AUTO_RESIZE_ALL_COLUMNS)).value().get());
	}

	@Test
	void singleSelectionReachesTheColumns() {
		FilterTable<Integer, Integer> table = createWideTable(true);
		table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		table.changeSelection(1, 1, false, false);
		table.changeSelection(3, 3, false, true);
		assertEquals(singletonList(3), table.model().selection().indexes().get());
		assertEquals(singletonList(3), table.columns().selection().indexes().get());
		// toggled via the selection model
		table.model().selection().singleSelection().set(false);
		assertEquals(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION, table.getColumnModel().getSelectionModel().getSelectionMode());
		table.model().selection().singleSelection().set(true);
		assertEquals(ListSelectionModel.SINGLE_SELECTION, table.getColumnModel().getSelectionModel().getSelectionMode());
	}

	@Test
	void rendererFactoryNotAskedForAColumnWithItsOwn() {
		AtomicInteger created = new AtomicInteger();
		FilterTable<TestRow, Integer> table = FilterTable.builder()
						.model(createTestModel(null))
						.cellRenderers((identifier, filterTable) -> {
							created.incrementAndGet();

							return FilterTableCellRenderer.<TestRow, Integer>factory().create(identifier, filterTable);
						})
						.cellRenderer(0, String.class, renderer -> {})
						.build();
		assertEquals(0, created.get());
		assertNotNull(table.columns().get(0).getCellRenderer());
	}

	@Test
	void sortByHeaderClickRightToLeft() {
		FilterTable<Integer, Integer> table = createWideTable(false);
		table.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
		JTableHeader header = table.getTableHeader();
		header.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
		header.setSize(table.getWidth(), 20);
		Rectangle column = header.getHeaderRect(0);
		header.dispatchEvent(new MouseEvent(header, MouseEvent.MOUSE_CLICKED, 0, 0,
						column.x + column.width / 2, column.y + 5, 1, false, MouseEvent.BUTTON1));
		assertEquals(SortOrder.ASCENDING, table.model().sort().columns().get(0).sortOrder());
	}

	@Test
	void moveColumnKeyStrokesSharingKeyCode() {
		// directions told apart by their modifiers
		KeyStroke left = KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, InputEvent.ALT_DOWN_MASK);
		KeyStroke right = KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, InputEvent.ALT_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK);
		FilterTable<List<Object>, Integer> table = FilterTable.builder()
						.model(createFilterPanelsModel())
						.keyStroke(MOVE_COLUMN_LEFT, left)
						.keyStroke(MOVE_COLUMN_RIGHT, right)
						.build();
		table.getColumnModel().getSelectionModel().setSelectionInterval(0, 0);
		assertTrue(press(table, right));
		assertEquals(0, table.columns().columnAt(1).identifier());
		table.getColumnModel().getSelectionModel().setSelectionInterval(1, 1);
		assertTrue(press(table, left));
		assertEquals(0, table.columns().columnAt(0).identifier());
	}

	/** Presses the key stroke through the component's key listeners, returning whether it was consumed */
	private static boolean press(JComponent component, KeyStroke keyStroke) {
		KeyEvent event = new KeyEvent(component, KEY_PRESSED, System.currentTimeMillis(),
						keyStroke.getModifiers(), keyStroke.getKeyCode(), CHAR_UNDEFINED);
		asList(component.getKeyListeners()).forEach(listener -> listener.keyPressed(event));

		return event.isConsumed();
	}

	@Test
	void typingReachesTheInputOfAnEditorComponent() throws Exception {
		// in a window not shown, displayable and showing as far as the focus traversal policy is concerned
		JTextField textField = new JTextField() {
			@Override
			public boolean isDisplayable() {
				return true;
			}
		};
		textField.setFocusable(true);
		JPanel panel = new JPanel(new BorderLayout()) {
			@Override
			public boolean isDisplayable() {
				return getParent() != null;
			}

			@Override
			public boolean isShowing() {
				return true;
			}
		};
		panel.add(textField);
		EditedRow row = new EditedRow(0, "a");
		FilterTable<EditedRow, Integer> table = FilterTable.builder()
						.model(editedModel(singletonList(row)))
						.cellEditor(0, FilterTableCellEditor.builder()
										.component(() -> new PanelValue(panel, textField))
										.build())
						.build();
		table.changeSelection(0, 0, false, false);
		new JFrame().add(table);
		KeyboardFocusManager focusManager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
		KeyboardFocusManager.setCurrentKeyboardFocusManager(new DefaultKeyboardFocusManager() {
			@Override
			public Component getFocusOwner() {
				return table;
			}
		});
		try {
			SwingUtilities.invokeAndWait(() -> {
				// the first key begins the edit, replacing the value, the table keeping the focus and handing the keys to the panel
				type(table, KeyEvent.VK_B, 'b');
				assertTrue(table.isEditing());
				assertEquals("b", textField.getText());
				type(table, KeyEvent.VK_C, 'c');
				type(table, KeyEvent.VK_D, 'd');
				assertEquals("bcd", textField.getText());
				type(table, KeyEvent.VK_BACK_SPACE, '\b');
				assertEquals("bc", textField.getText());
				assertTrue(table.getCellEditor().stopCellEditing());
				assertEquals("bc", row.name);
				// begun otherwise, the value is left as it is
				table.editCellAt(0, 0);
				assertNull(textField.getSelectedText());
				table.getCellEditor().cancelCellEditing();
				type(table, KeyEvent.VK_BACK_SPACE, '\b');
				assertEquals("", textField.getText());
			});
		}
		finally {
			KeyboardFocusManager.setCurrentKeyboardFocusManager(focusManager);
		}
	}

	private static void type(FilterTable<?, ?> table, int keyCode, char character) {
		table.processKeyBinding(KeyStroke.getKeyStroke(keyCode, 0),
						new KeyEvent(table, KeyEvent.KEY_PRESSED, 0, 0, keyCode, character),
						JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, true);
		table.processKeyBinding(KeyStroke.getKeyStroke(character),
						new KeyEvent(table, KeyEvent.KEY_TYPED, 0, 0, KeyEvent.VK_UNDEFINED, character),
						JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, false);
	}

	private static final class PanelValue extends AbstractComponentValue<JPanel, String> {

		private final JTextField textField;

		private PanelValue(JPanel panel, JTextField textField) {
			super(panel);
			this.textField = textField;
		}

		@Override
		protected String getComponentValue() {
			return textField.getText();
		}

		@Override
		protected void setComponentValue(String value) {
			textField.setText(value);
		}
	}

	@Test
	void editCancelledWhenItsRowMoves() {
		// the rows changed under an edit in progress, the edit of b, at index 1, cancelled when another row or none is
		// left at the index, where it was set in whichever row was there
		List<String> cancelled = asList("a", "b", "c", "d", "e");
		assertEquals(cancelled, editDuringChange(model -> model.items().included().predicate().set(row -> !row.name.equals("a"))));
		assertEquals(cancelled, editDuringChange(model -> model.items().included().predicate().set(row -> !row.name.equals("b"))));
		assertEquals(cancelled, editDuringChange(model -> model.sort().descending(0)));
		assertEquals(asList("a", "b", "c", "d", "e", "z"), editDuringChange(model -> model.items().included().add(0, new EditedRow(5, "z"))));
		assertEquals(cancelled, editDuringChange(model -> model.items().set(refreshed(model, true))));
		// b left at its index, the edit carrying on
		List<String> edited = asList("a", "EDITED", "c", "d", "e");
		assertEquals(edited, editDuringChange(model -> model.items().included().predicate().set(row -> !row.name.equals("e"))));
		assertEquals(edited, editDuringChange(model -> model.items().set(refreshed(model, false))));
	}

	// new instances, equal by id
	private static List<EditedRow> refreshed(SwingFilterTableModel<EditedRow, Integer> model, boolean reversed) {
		List<EditedRow> refreshed = model.items().get().stream()
						.map(row -> new EditedRow(row.id, row.name))
						.collect(toList());
		if (reversed) {
			reverse(refreshed);
		}

		return refreshed;
	}

	private static List<String> editDuringChange(Consumer<SwingFilterTableModel<EditedRow, Integer>> change) {
		List<EditedRow> rows = asList(new EditedRow(0, "a"), new EditedRow(1, "b"), new EditedRow(2, "c"),
						new EditedRow(3, "d"), new EditedRow(4, "e"));
		SwingFilterTableModel<EditedRow, Integer> model = editedModel(rows);
		FilterTable<EditedRow, Integer> table = FilterTable.builder()
						.model(model)
						.build();
		table.editCellAt(1, 0);
		((FilterTableCellEditor<?, String>) table.getCellEditor()).componentValue().set("EDITED");

		change.accept(model);

		if (table.isEditing()) {
			assertEquals(1, model.items().included().get(table.getEditingRow()).id);
			assertTrue(table.getCellEditor().stopCellEditing());
		}

		return model.items().get().stream()
						.sorted(Comparator.comparing(row -> row.id))
						.map(row -> row.name)
						.collect(toList());
	}

	private static SwingFilterTableModel<EditedRow, Integer> editedModel(List<EditedRow> rows) {
		return SwingFilterTableModel.builder()
						.columns(new TableColumns<EditedRow, Integer>() {
							@Override
							public List<Integer> identifiers() {
								return singletonList(0);
							}

							@Override
							public Class<?> type(Integer identifier) {
								return String.class;
							}

							@Override
							public Object value(EditedRow row, Integer identifier) {
								return row.name;
							}
						})
						.items(() -> rows)
						.rowEditor(tableModel -> new SwingFilterTableModel.RowEditor<EditedRow, Integer>() {
							@Override
							public boolean editable(EditedRow row, Integer identifier) {
								return true;
							}

							@Override
							public void set(Object value, int rowIndex, EditedRow row, Integer identifier) {
								row.name = (String) value;
							}
						})
						.refresh(true)
						.build();
	}

	private static final class EditedRow {

		private final int id;
		private String name;

		private EditedRow(int id, String name) {
			this.id = id;
			this.name = name;
		}

		@Override
		public boolean equals(Object object) {
			return object instanceof EditedRow && ((EditedRow) object).id == id;
		}

		@Override
		public int hashCode() {
			return id;
		}
	}

	private static boolean tableModelContainsAll(List<TestRow> rows, boolean includeExcluded,
																							 SwingFilterTableModel<TestRow, Integer> model) {
		for (TestRow row : rows) {
			if (includeExcluded) {
				if (!model.items().contains(row)) {
					return false;
				}
			}
			else if (!model.items().included().contains(row)) {
				return false;
			}
		}

		return true;
	}
}
