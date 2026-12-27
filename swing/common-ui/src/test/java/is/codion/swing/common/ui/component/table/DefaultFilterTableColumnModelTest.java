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
 * Copyright (c) 2013 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.common.ui.component.table;

import is.codion.common.reactive.observable.Change;
import is.codion.swing.common.ui.component.table.FilterTableColumn.DefaultFilterTableColumnBuilder;
import is.codion.swing.common.ui.component.table.FilterTableColumnModel.ColumnSelection;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import static java.util.Arrays.asList;
import static java.util.Collections.*;
import static java.util.stream.Collectors.toList;
import static org.junit.jupiter.api.Assertions.*;

public class DefaultFilterTableColumnModelTest {

	@Test
	void testModel() {
		FilterTableColumnModel<Integer> testModel = createTestModel();
		Collection<Object> hidden = new ArrayList<>();
		Collection<Object> shown = new ArrayList<>();
		Consumer<Integer> hideConsumer = hidden::add;
		Consumer<Integer> showConsumer = shown::add;
		testModel.columnHidden().addConsumer(hideConsumer);
		testModel.columnShown().addConsumer(showConsumer);

		assertEquals(1, testModel.getColumnCount());
		assertNotNull(testModel.columnAt(0));

		testModel.visible(0).set(false);
		assertEquals(1, hidden.size());
		assertEquals(1, testModel.hidden().getOrThrow().size());
		testModel.visible(0).set(true);
		assertEquals(1, shown.size());

		testModel.columnHidden().removeConsumer(hideConsumer);
		testModel.columnShown().removeConsumer(showConsumer);

		assertTrue(testModel.contains(0));
		assertFalse(testModel.contains(1));
	}

	@Test
	void tableColumnNotFound() {
		FilterTableColumnModel<Integer> testModel = createTestModel();
		assertThrows(IllegalArgumentException.class, () -> testModel.get(42));
	}

	@Test
	void constructorNullColumns() {
		assertThrows(NullPointerException.class, () -> new DefaultFilterTableColumnModel<>(null));
	}

	@Test
	void constructorNoColumns() {
		assertThrows(IllegalArgumentException.class, () -> new DefaultFilterTableColumnModel<>(new ArrayList<>()));
	}

	@Test
	void setColumns() {
		FilterTableColumn<Integer> column0 = new DefaultFilterTableColumnBuilder<>(0, 0).build();
		FilterTableColumn<Integer> column1 = new DefaultFilterTableColumnBuilder<>(1, 1).build();
		FilterTableColumn<Integer> column2 = new DefaultFilterTableColumnBuilder<>(2, 2).build();
		FilterTableColumn<Integer> column3 = new DefaultFilterTableColumnBuilder<>(3, 3).build();

		DefaultFilterTableColumnModel<Integer> columnModel =
						new DefaultFilterTableColumnModel<>(asList(column0, column1, column2, column3));

		columnModel.visible().set(1, 3);
		assertEquals(-1, columnModel.getSelectionModel().getLeadSelectionIndex());
		assertTrue(columnModel.visible(1).is());
		assertTrue(columnModel.visible(3).is());
		assertFalse(columnModel.visible(0).is());
		assertFalse(columnModel.visible(2).is());
		assertEquals(0, columnModel.indexOf(1));
		assertEquals(1, columnModel.indexOf(3));
		columnModel.visible().set(0, 1);
		assertEquals(-1, columnModel.getSelectionModel().getLeadSelectionIndex());
		assertTrue(columnModel.visible(0).is());
		assertTrue(columnModel.visible(0).is());
		assertTrue(columnModel.visible(1).is());
		assertFalse(columnModel.visible(2).is());
		assertFalse(columnModel.visible(2).is());
		assertFalse(columnModel.visible(3).is());
		assertEquals(0, columnModel.indexOf(0));
		assertEquals(1, columnModel.indexOf(1));
		columnModel.visible().set(3);
		assertEquals(-1, columnModel.getSelectionModel().getLeadSelectionIndex());
		assertTrue(columnModel.visible(3).is());
		assertFalse(columnModel.visible(2).is());
		assertFalse(columnModel.visible(1).is());
		assertFalse(columnModel.visible(0).is());
		assertEquals(0, columnModel.indexOf(3));
		columnModel.visible().set();
		assertFalse(columnModel.visible(3).is());
		assertFalse(columnModel.visible(2).is());
		assertFalse(columnModel.visible(1).is());
		assertFalse(columnModel.visible(0).is());
		columnModel.visible().set(3, 2, 1, 0);
		assertEquals(-1, columnModel.getSelectionModel().getLeadSelectionIndex());
		assertTrue(columnModel.visible(3).is());
		assertTrue(columnModel.visible(2).is());
		assertTrue(columnModel.visible(1).is());
		assertTrue(columnModel.visible(0).is());
		assertEquals(0, columnModel.indexOf(3));
		assertEquals(1, columnModel.indexOf(2));
		assertEquals(2, columnModel.indexOf(1));
		assertEquals(3, columnModel.indexOf(0));
	}

	@Test
	void lock() {
		FilterTableColumn<Integer> column0 = new DefaultFilterTableColumnBuilder<>(0, 0).build();
		FilterTableColumn<Integer> column1 = new DefaultFilterTableColumnBuilder<>(1, 1).build();
		FilterTableColumn<Integer> column2 = new DefaultFilterTableColumnBuilder<>(2, 2).build();
		FilterTableColumn<Integer> column3 = new DefaultFilterTableColumnBuilder<>(3, 3).build();

		FilterTableColumnModel<Integer> columnModel =
						new DefaultFilterTableColumnModel<>(asList(column0, column1, column2, column3));

		columnModel.locked().set(true);
		assertThrows(IllegalArgumentException.class, () -> columnModel.visible(0).set(false));
		columnModel.locked().set(false);
		columnModel.visible(0).set(false);
		columnModel.locked().set(true);
		assertThrows(IllegalArgumentException.class, () -> columnModel.visible(0).set(true));
		assertThrows(IllegalArgumentException.class, () -> columnModel.visible().set(0));

		columnModel.locked().set(false);
		columnModel.visible().set(3, 2, 1);
		columnModel.locked().set(true);
		assertThrows(IllegalArgumentException.class, () -> columnModel.visible().set(1, 0, 2));
	}

	@Test
	void visibleColumns() {
		FilterTableColumnModel<Integer> testModel = createTestModel();
		assertThrows(IllegalArgumentException.class, () -> testModel.visible().set(0, 1));
		assertThrows(IllegalArgumentException.class, () -> testModel.visible(1));
	}

	@Test
	void nonUniqueColumns() {
		assertThrows(IllegalArgumentException.class, () -> new DefaultFilterTableColumnModel<>(asList(
						new DefaultFilterTableColumnBuilder<>(0, 0).build(),
						new DefaultFilterTableColumnBuilder<>(1, 0).build())));
		assertThrows(IllegalArgumentException.class, () -> new DefaultFilterTableColumnModel<>(asList(
						new DefaultFilterTableColumnBuilder<>(0, 0).build(),
						new DefaultFilterTableColumnBuilder<>(0, 1).build())));
	}

	@Test
	void events() {
		FilterTableColumn<Integer> column0 = new DefaultFilterTableColumnBuilder<>(0, 0).build();
		FilterTableColumn<Integer> column1 = new DefaultFilterTableColumnBuilder<>(1, 1).build();
		FilterTableColumn<Integer> column2 = new DefaultFilterTableColumnBuilder<>(2, 2).build();
		FilterTableColumn<Integer> column3 = new DefaultFilterTableColumnBuilder<>(3, 3).build();

		DefaultFilterTableColumnModel<Integer> columnModel =
						new DefaultFilterTableColumnModel<>(asList(column0, column1, column2, column3));

		Set<Integer> hidden = new HashSet<>();
		columnModel.hidden().addConsumer(identifiers -> {
			hidden.clear();
			hidden.addAll(identifiers);
		});
		columnModel.visible().set(1, 2);
		assertEquals(hidden, new HashSet<>(asList(0, 3)));

		columnModel.visible(1).set(false);
		assertEquals(hidden, new HashSet<>(asList(0, 1, 3)));

		columnModel.visible(2).set(false);
		assertEquals(hidden, new HashSet<>(asList(0, 1, 2, 3)));

		columnModel.visible(0).set(true);
		assertEquals(hidden, new HashSet<>(asList(1, 2, 3)));

		columnModel.visible().set(0, 1, 2, 3);
		assertTrue(hidden.isEmpty());

		//the columns hidden before the change, not a view of those hidden now
		List<Change<Collection<Integer>>> changes = new ArrayList<>();
		columnModel.hidden().changed().addConsumer(changes::add);
		columnModel.visible(1).set(false);
		columnModel.visible(3).set(false);
		assertEquals(2, changes.size());
		assertEquals(emptySet(), changes.get(0).previous());
		assertEquals(singleton(1), changes.get(0).current());
		assertEquals(singleton(1), changes.get(1).previous());
		assertEquals(new HashSet<>(asList(1, 3)), changes.get(1).current());
	}

	@Test
	void nestedChange() {
		//a listener hiding another column, those after it hearing the columns now visible, or hidden, alone
		FilterTableColumnModel<Integer> columnModel = createThreeColumnModel();
		columnModel.visible().addListener(() -> columnModel.visible(1).set(false));
		List<List<Integer>> visible = new ArrayList<>();
		columnModel.visible().addConsumer(visible::add);
		columnModel.visible(0).set(false);
		assertEquals(singletonList(singletonList(2)), visible);

		FilterTableColumnModel<Integer> hiddenModel = createThreeColumnModel();
		hiddenModel.hidden().addListener(() -> hiddenModel.visible(1).set(false));
		List<Collection<Integer>> hidden = new ArrayList<>();
		hiddenModel.hidden().addConsumer(hidden::add);
		hiddenModel.visible(0).set(false);
		assertEquals(singletonList(new HashSet<>(asList(0, 1))), hidden);
	}

	@Test
	void selection() {
		FilterTableColumnModel<String> columnModel = new DefaultFilterTableColumnModel<>(asList(
						new DefaultFilterTableColumnBuilder<>("0", 0).build(),
						new DefaultFilterTableColumnBuilder<>("1", 1).build(),
						new DefaultFilterTableColumnBuilder<>("2", 2).build()));
		ColumnSelection<String> selection = columnModel.selection();
		assertFalse(selection.present().is());
		assertFalse(selection.anchor().present().is());
		assertFalse(selection.lead().present().is());
		assertSame(selection.anchor().changed(), selection.anchor().changed());
		assertSame(selection.lead().changed(), selection.lead().changed());

		selection.setSelectionInterval(1, 2);
		assertTrue(selection.present().is());
		assertTrue(selection.anchor().present().is());
		assertTrue(selection.lead().present().is());
		assertEquals(1, selection.anchor().get());
		assertEquals(2, selection.lead().get());
		selection.setSelectionInterval(2, 1);
		assertEquals(1, selection.lead().get());
		selection.setSelectionInterval(0, 2);
		assertEquals(asList(0, 1, 2), selection.indexes().get());
		assertEquals(asList("0", "1", "2"), selection.identifiers().get());
		selection.removeSelectionInterval(1, 2);
		assertEquals(asList(0), selection.indexes().get());
		assertEquals(asList("0"), selection.identifiers().get());
		assertEquals(1, selection.anchor().get());
		assertEquals(2, selection.lead().get());
		selection.addSelectionInterval(2, 2);
		assertEquals(asList(0, 2), selection.indexes().get());
		assertEquals(asList("0", "2"), selection.identifiers().get());
		selection.clearSelection();
		assertFalse(selection.present().is());
	}

	@Test
	void selectedIdentifiersFollowTheVisibleOrder() {
		FilterTableColumnModel<String> columnModel = new DefaultFilterTableColumnModel<>(asList(
						new DefaultFilterTableColumnBuilder<>("0", 0).build(),
						new DefaultFilterTableColumnBuilder<>("1", 1).build(),
						new DefaultFilterTableColumnBuilder<>("2", 2).build(),
						new DefaultFilterTableColumnBuilder<>("3", 3).build()));
		// Hide one and reorder, so that a column's position among the visible columns no longer coincides with
		// its model index - the selection indexes are the former, and the identifiers must follow them.
		columnModel.visible().set("3", "2", "0");

		ColumnSelection<String> selection = columnModel.selection();
		selection.setSelectionInterval(0, 0);
		assertEquals(asList("3"), selection.identifiers().get());
		selection.setSelectionInterval(2, 2);
		assertEquals(asList("0"), selection.identifiers().get());
		selection.setSelectionInterval(0, 2);
		assertEquals(asList("3", "2", "0"), selection.identifiers().get());
	}

	@Test
	void hiddenColumnKeepsItsPlace() {
		FilterTableColumnModel<Integer> columnModel = createColumnModel(5);
		// hidden and shown in the same order
		columnModel.visible(4).set(false);
		columnModel.visible(3).set(false);
		columnModel.visible(4).set(true);
		columnModel.visible(3).set(true);
		assertEquals(asList(0, 1, 2, 3, 4), columnModel.visible().get());
		// a column moved first while another is hidden
		columnModel.visible(1).set(false);
		columnModel.moveColumn(3, 0);
		assertEquals(asList(4, 0, 2, 3), columnModel.visible().get());
		columnModel.visible(1).set(true);
		assertEquals(asList(4, 0, 1, 2, 3), columnModel.visible().get());
		// moved over a visible column only, not the hidden one beside it
		columnModel = createColumnModel(4);
		columnModel.visible(1).set(false);
		columnModel.moveColumn(2, 1);
		assertEquals(asList(0, 3, 2), columnModel.visible().get());
		columnModel.visible(1).set(true);
		assertEquals(asList(0, 1, 3, 2), columnModel.visible().get());
		// dragged across a hidden column, a move at a time, and back
		columnModel = createColumnModel(4);
		columnModel.visible(1).set(false);
		columnModel.moveColumn(2, 1);
		columnModel.moveColumn(1, 1);
		columnModel.moveColumn(1, 0);
		assertEquals(asList(3, 0, 2), columnModel.visible().get());
		columnModel.visible(1).set(true);
		assertEquals(asList(3, 0, 1, 2), columnModel.visible().get());
		columnModel.visible(1).set(false);
		columnModel.moveColumn(0, 1);
		columnModel.moveColumn(1, 2);
		columnModel.moveColumn(2, 2);
		assertEquals(asList(0, 2, 3), columnModel.visible().get());
		columnModel.visible(1).set(true);
		assertEquals(asList(0, 1, 2, 3), columnModel.visible().get());
	}

	private static FilterTableColumnModel<Integer> createColumnModel(int columnCount) {
		return new DefaultFilterTableColumnModel<>(IntStream.range(0, columnCount)
						.mapToObj(identifier -> new DefaultFilterTableColumnBuilder<>(identifier, identifier).build())
						.collect(toList()));
	}

	@Test
	void setKeepsTheColumnSelection() {
		FilterTableColumnModel<Integer> columnModel = createColumnModel(5);
		ColumnSelection<Integer> selection = columnModel.selection();
		selection.setSelectionInterval(1, 2);
		columnModel.visible().set(4, 3, 2, 1, 0);
		assertEquals(asList(2, 1), selection.identifiers().get());
		assertEquals(2, columnModel.columnAt(selection.lead().getOrThrow()).identifier());
		assertEquals(1, columnModel.columnAt(selection.anchor().getOrThrow()).identifier());
		columnModel.visible().set(0, 2, 4);
		assertEquals(singletonList(2), selection.identifiers().get());
		assertEquals(2, columnModel.columnAt(selection.lead().getOrThrow()).identifier());
		columnModel.reset();
		assertEquals(singletonList(2), selection.identifiers().get());
		assertEquals(2, columnModel.columnAt(selection.lead().getOrThrow()).identifier());
	}

	@Test
	void lockedReorders() {
		FilterTableColumnModel<Integer> columnModel = createColumnModel(4);
		columnModel.visible(3).set(false);
		columnModel.locked().set(true);
		// the same columns in another order
		columnModel.visible().set(2, 1, 0);
		assertEquals(asList(2, 1, 0), columnModel.visible().get());
		// a column shown or hidden refused, nothing changed
		assertThrows(IllegalArgumentException.class, () -> columnModel.visible().set(0, 1, 2, 3));
		assertThrows(IllegalArgumentException.class, () -> columnModel.visible().set(0, 1));
		assertEquals(asList(2, 1, 0), columnModel.visible().get());
		columnModel.locked().set(false);
		columnModel.visible(3).set(true);
		columnModel.locked().set(true);
		// reset() with nothing hidden, the order alone
		columnModel.reset();
		assertEquals(asList(0, 1, 2, 3), columnModel.visible().get());
	}

	@Test
	void noLeadWithAllColumnsHidden() {
		FilterTableColumnModel<Integer> columnModel = createColumnModel(3);
		ColumnSelection<Integer> selection = columnModel.selection();
		selection.setSelectionInterval(1, 1);
		columnModel.visible(0).set(false);
		columnModel.visible(1).set(false);
		assertEquals(0, selection.lead().get());
		columnModel.visible(2).set(false);
		assertEquals(-1, selection.getLeadSelectionIndex());
		assertEquals(-1, selection.getAnchorSelectionIndex());
		assertFalse(selection.lead().present().is());
		assertFalse(selection.anchor().present().is());
		columnModel.visible(2).set(true);
		assertFalse(selection.lead().present().is());
	}

	@Test
	void selectedIdentifiersAfterHide() {
		FilterTableColumnModel<String> columnModel = new DefaultFilterTableColumnModel<>(asList(
						new DefaultFilterTableColumnBuilder<>("0", 0).build(),
						new DefaultFilterTableColumnBuilder<>("1", 1).build(),
						new DefaultFilterTableColumnBuilder<>("2", 2).build(),
						new DefaultFilterTableColumnBuilder<>("3", 3).build()));
		ColumnSelection<String> selection = columnModel.selection();
		selection.setSelectionInterval(2, 3);
		columnModel.visible("0").set(false);
		assertEquals(asList(1, 2), selection.indexes().get());
		assertEquals(asList("2", "3"), selection.identifiers().get());
		columnModel.visible("0").set(true);
		assertEquals(asList(2, 3), selection.indexes().get());
		assertEquals(asList("2", "3"), selection.identifiers().get());
		// the selected column itself hidden
		columnModel.visible("2").set(false);
		assertEquals(asList(2), selection.indexes().get());
		assertEquals(asList("3"), selection.identifiers().get());
	}

	@Test
	void indexesAreVisiblePositions() {
		FilterTableColumnModel<String> columnModel = new DefaultFilterTableColumnModel<>(asList(
						new DefaultFilterTableColumnBuilder<>("0", 0).build(),
						new DefaultFilterTableColumnBuilder<>("1", 1).build(),
						new DefaultFilterTableColumnBuilder<>("2", 2).build(),
						new DefaultFilterTableColumnBuilder<>("3", 3).build()));
		columnModel.visible().set("3", "2", "0");

		// columnAt and indexOf are inverses, over the visible columns only.
		assertEquals(0, columnModel.indexOf("3"));
		assertEquals(2, columnModel.indexOf("0"));
		assertEquals("3", columnModel.columnAt(0).identifier());
		assertEquals("0", columnModel.columnAt(2).identifier());
		// A hidden column occupies no index, and no index reaches past the visible ones.
		assertThrows(IllegalArgumentException.class, () -> columnModel.indexOf("1"));
		assertThrows(ArrayIndexOutOfBoundsException.class, () -> columnModel.columnAt(3));
		// It is still a column of this model though.
		assertTrue(columnModel.contains("1"));
	}

	private static FilterTableColumnModel<Integer> createThreeColumnModel() {
		return new DefaultFilterTableColumnModel<>(asList(
						new DefaultFilterTableColumnBuilder<>(0, 0).build(),
						new DefaultFilterTableColumnBuilder<>(1, 1).build(),
						new DefaultFilterTableColumnBuilder<>(2, 2).build()));
	}

	private static FilterTableColumnModel<Integer> createTestModel() {
		return new DefaultFilterTableColumnModel<>(singletonList(new DefaultFilterTableColumnBuilder<>(0, 0).build()));
	}
}
