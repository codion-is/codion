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
package is.codion.swing.common.ui.component.table;

import is.codion.common.model.component.table.FilterTableModel.TableColumns;
import is.codion.common.utilities.format.LocaleDateTimePattern;
import is.codion.swing.common.model.component.table.SwingFilterTableModel;
import is.codion.swing.common.ui.component.Components;

import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.plaf.ColorUIResource;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.Color;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Consumer;

import static is.codion.swing.common.ui.component.table.FilterTableCellRenderer.*;
import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

public final class DefaultFilterTableCellRendererTest {

	@Test
	void horizontalAlignment() {
		assertEquals(BOOLEAN_HORIZONTAL_ALIGNMENT.get(),
						FilterTableCellRenderer.builder()
										.type(Boolean.class)
										.build()
										.horizontalAlignment());
		assertEquals(TEMPORAL_HORIZONTAL_ALIGNMENT.get(),
						FilterTableCellRenderer.builder()
										.type(LocalDate.class)
										.build()
										.horizontalAlignment());
		assertEquals(NUMERICAL_HORIZONTAL_ALIGNMENT.get(),
						FilterTableCellRenderer.builder()
										.type(Double.class)
										.build()
										.horizontalAlignment());
	}

	@Test
	void selectedForeground() {
		FilterTable<String, Integer> table = createTable();
		table.setRowSelectionInterval(0, 0);
		// the selection foreground wins over the cell foreground
		assertEquals(table.getSelectionForeground(), foreground(table, 0));
		assertEquals(Color.RED, foreground(table, 1));
	}

	@Test
	void selectionColors() {
		FilterTable<String, Integer> table = createTable();
		// selection colors set on the table
		table.setSelectionBackground(Color.GREEN);
		table.setSelectionForeground(Color.MAGENTA);
		table.setRowSelectionInterval(0, 1);
		assertEquals(Color.GREEN, background(table, 0));
		assertEquals(Color.MAGENTA, foreground(table, 0));
		// a darker shade on the alternate rows
		Color alternate = background(table, 1);
		assertEquals(0, alternate.getRed());
		assertTrue(alternate.getGreen() < Color.GREEN.getGreen());
		assertEquals(0, alternate.getBlue());
	}

	@Test
	void inactiveSelection() {
		// selection colors set by the look and feel, as FlatLaf's inactive ones, give way to the default ones
		Color inactive = new ColorUIResource(Color.GRAY);
		FilterTable<String, Integer> table = createTable();
		table.setSelectionBackground(inactive);
		table.setRowSelectionInterval(0, 0);
		assertEquals(UIManager.getColor("Table.selectionBackground"), background(table, 0));
		INACTIVE_SELECTION.set(true);
		try {
			// unless enabled
			table = createTable();
			table.setSelectionBackground(inactive);
			table.setRowSelectionInterval(0, 0);
			assertEquals(inactive, background(table, 0));
		}
		finally {
			INACTIVE_SELECTION.set(false);
		}
	}

	@Test
	void alternateRowShading() {
		FilterTable<String, Integer> table = createTable();
		// shaded from the table background, darker when light
		Color light = new Color(250, 250, 240);
		table.setBackground(light);
		assertEquals(light, background(table, 0));
		assertShaded(light, background(table, 1), false);
		// and lighter when dark
		Color dark = new Color(70, 73, 75);
		table.setBackground(dark);
		assertEquals(dark, background(table, 0));
		assertShaded(dark, background(table, 1), true);
	}

	@Test
	void customizers() {
		Customizer<String, Integer> red = (table, row, identifier, component) -> component.setBackground(Color.RED);
		Customizer<String, Integer> blue = (table, row, identifier, component) -> component.setBackground(Color.BLUE);
		FilterTable<String, Integer> table = createTable(renderer -> renderer.customizer(red).customizer(blue));
		//run in the order added, each seeing what the ones before it did
		assertEquals(Color.BLUE, background(table, 0));
		List<?> customizers = ((FilterTableCellRenderer<?, ?, ?>) table.getCellRenderer(0, 0)).customizers();
		//after the filter indicator, unmodifiable
		assertEquals(3, customizers.size());
		assertSame(red, customizers.get(1));
		assertSame(blue, customizers.get(2));
		assertThrows(UnsupportedOperationException.class, customizers::clear);
	}

	@Test
	void offsetDateTimeShownInTheDisplayZone() {
		// the JVM's zone, the tests running in America/St_Johns, -03:30
		OffsetDateTime tokyo = OffsetDateTime.parse("2026-01-15T12:00+09:00");
		SwingFilterTableModel<OffsetDateTime, Integer> model = SwingFilterTableModel.<OffsetDateTime, Integer>builder()
						.columns(new TableColumns<OffsetDateTime, Integer>() {
							@Override
							public List<Integer> identifiers() {
								return singletonList(0);
							}

							@Override
							public Class<?> type(Integer identifier) {
								return OffsetDateTime.class;
							}

							@Override
							public Object value(OffsetDateTime row, Integer identifier) {
								return row;
							}
						})
						.items(() -> singletonList(tokyo))
						.build();
		model.items().refresh();
		FilterTable<OffsetDateTime, Integer> table = FilterTable.builder()
						.model(model)
						.build();
		JLabel cell = (JLabel) table.prepareRenderer(table.getCellRenderer(0, 0), 0, 0);
		assertEquals(tokyo.atZoneSameInstant(ZoneId.systemDefault())
						.format(DateTimeFormatter.ofPattern(LocaleDateTimePattern.DATE_TIME_PATTERN.getOrThrow())), cell.getText());
	}

	@Test
	void instantShownInTheDisplayZone() {
		// the JVM's zone, the tests running in America/St_Johns, -03:30
		Instant instant = Instant.parse("2026-01-15T03:00:00Z");
		SwingFilterTableModel<Instant, Integer> model = SwingFilterTableModel.<Instant, Integer>builder()
						.columns(new TableColumns<Instant, Integer>() {
							@Override
							public List<Integer> identifiers() {
								return singletonList(0);
							}

							@Override
							public Class<?> type(Integer identifier) {
								return Instant.class;
							}

							@Override
							public Object value(Instant row, Integer identifier) {
								return row;
							}
						})
						.items(() -> singletonList(instant))
						.build();
		model.items().refresh();
		FilterTable<Instant, Integer> table = FilterTable.builder()
						.model(model)
						.build();
		JLabel cell = (JLabel) table.prepareRenderer(table.getCellRenderer(0, 0), 0, 0);
		assertEquals(instant.atZone(ZoneId.systemDefault())
						.format(DateTimeFormatter.ofPattern(LocaleDateTimePattern.DATE_TIME_PATTERN.getOrThrow())), cell.getText());
	}

	@Test
	void textFromTheModel() {
		LocalDate date = LocalDate.of(2026, 12, 18);
		// the default, the search finding what is shown
		FilterTable<LocalDate, Integer> table = createDateTable(new DateColumns(), renderer -> {});
		String text = cellText(table);
		assertEquals(table.model().values().formatted(0, 0), text);
		assertNotEquals(date.toString(), text);
		table.search().searchString().set(text);
		assertEquals(1, table.search().results().get().size());
		// formatted by the model
		assertEquals("day " + date, cellText(createDateTable(new DateColumns() {
			@Override
			public String formatted(LocalDate row, Integer identifier) {
				return "day " + row;
			}
		}, renderer -> {})));
		// a formatter given
		assertEquals("formatted " + date, cellText(createDateTable(new DateColumns(),
						renderer -> renderer.formatter(value -> "formatted " + value))));
	}

	private static String cellText(FilterTable<?, ?> table) {
		return ((JLabel) table.prepareRenderer(table.getCellRenderer(0, 0), 0, 0)).getText();
	}

	private static FilterTable<LocalDate, Integer> createDateTable(DateColumns columns,
																																	Consumer<FilterTableCellRenderer.Builder<LocalDate, Integer, LocalDate>> renderer) {
		SwingFilterTableModel<LocalDate, Integer> model = SwingFilterTableModel.<LocalDate, Integer>builder()
						.columns(columns)
						.build();
		model.items().set(singletonList(LocalDate.of(2026, 12, 18)));

		return FilterTable.builder()
						.model(model)
						.cellRenderer(0, LocalDate.class, renderer::accept)
						.build();
	}

	private static class DateColumns implements TableColumns<LocalDate, Integer> {

		@Override
		public List<Integer> identifiers() {
			return singletonList(0);
		}

		@Override
		public Class<?> type(Integer identifier) {
			return LocalDate.class;
		}

		@Override
		public Object value(LocalDate row, Integer identifier) {
			return row;
		}
	}

	@Test
	void toolTip() {
		assertEquals("tip a", toolTip(createTable(renderer -> renderer
						.toolTip(value -> "tip " + value))));
		assertEquals("tip a", toolTip(createTable(renderer -> renderer
						.toolTip(value -> "tip " + value)
						.renderer(new DefaultTableCellRenderer()))));
		assertEquals("tip a", toolTip(createTable(renderer -> renderer
						.toolTip(value -> "tip " + value)
						.component(Components.stringField().buildValue()))));
		// a wrapped renderer's own tool tip is left alone where no tool tip is given
		DefaultTableCellRenderer ownToolTip = new DefaultTableCellRenderer();
		ownToolTip.setToolTipText("own");
		assertEquals("own", toolTip(createTable(renderer -> renderer.renderer(ownToolTip))));
	}

	@Test
	void searchBorderWithoutSetBorder() {
		SwingFilterTableModel<Object[], Integer> model = SwingFilterTableModel.<Object[], Integer>builder()
						.columns(new TableColumns<Object[], Integer>() {
							@Override
							public List<Integer> identifiers() {
								return asList(0, 1);
							}

							@Override
							public Class<?> type(Integer identifier) {
								return identifier == 0 ? String.class : Boolean.class;
							}

							@Override
							public Object value(Object[] row, Integer identifier) {
								return row[identifier];
							}
						})
						.build();
		model.items().set(asList(new Object[] {"x", true}, new Object[] {"y", false}));
		SET_BORDER.set(false);
		try {
			FilterTable<Object[], Integer> table = FilterTable.builder()
							.model(model)
							.cellRenderer(0, String.class, renderer -> renderer
											.component(Components.stringField().buildValue()))
							.build();
			for (int column = 0; column < 2; column++) {
				Border own = border(table, 1, column);
				table.search().searchString().set(column == 0 ? "x" : "true");
				assertNotSame(own, border(table, 0, column));
				// the cell after the result, its own border back
				assertSame(own, border(table, 1, column));
				table.search().searchString().clear();
			}
		}
		finally {
			SET_BORDER.set(true);
		}
	}

	private static Border border(FilterTable<?, ?> table, int row, int column) {
		return ((JComponent) table.prepareRenderer(table.getCellRenderer(row, column), row, column)).getBorder();
	}

	private static String toolTip(FilterTable<?, ?> table) {
		return ((JComponent) table.prepareRenderer(table.getCellRenderer(0, 0), 0, 0)).getToolTipText();
	}

	private static void assertShaded(Color color, Color shaded, boolean lighter) {
		int[] components = {color.getRed(), color.getGreen(), color.getBlue()};
		int[] shadedComponents = {shaded.getRed(), shaded.getGreen(), shaded.getBlue()};
		for (int i = 0; i < components.length; i++) {
			assertTrue(lighter ? shadedComponents[i] > components[i] : shadedComponents[i] < components[i]);
		}
	}

	private static FilterTable<String, Integer> createTable() {
		return createTable(renderer -> {});
	}

	private static FilterTable<String, Integer> createTable(Consumer<FilterTableCellRenderer.Builder<String, Integer, String>> renderer) {
		SwingFilterTableModel<String, Integer> model = SwingFilterTableModel.<String, Integer>builder()
						.columns(new TableColumns<String, Integer>() {
							@Override
							public List<Integer> identifiers() {
								return singletonList(0);
							}

							@Override
							public Class<?> type(Integer identifier) {
								return String.class;
							}

							@Override
							public Object value(String row, Integer identifier) {
								return row;
							}
						})
						.items(() -> asList("a", "b"))
						.build();
		model.items().refresh();

		return FilterTable.builder()
						.model(model)
						.cellRenderer(0, String.class, builder -> renderer.accept(builder
										.foreground((filterTable, row, identifier, value) -> Color.RED)))
						.build();
	}

	private static Color foreground(FilterTable<?, ?> table, int row) {
		return table.prepareRenderer(table.getCellRenderer(row, 0), row, 0).getForeground();
	}

	private static Color background(FilterTable<?, ?> table, int row) {
		return table.prepareRenderer(table.getCellRenderer(row, 0), row, 0).getBackground();
	}
}
