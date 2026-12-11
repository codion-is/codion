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
package is.codion.swing.common.model.component;

import is.codion.common.model.CancelException;
import is.codion.common.model.component.list.FilterListModel;
import is.codion.common.model.component.table.FilterTableModel;
import is.codion.common.model.component.table.FilterTableModel.TableColumns;
import is.codion.common.model.filter.FilterModel.Items;
import is.codion.common.model.filter.SortOrder;
import is.codion.common.model.selection.MultiSelection;
import is.codion.swing.common.model.component.list.FilterListSelection;
import is.codion.swing.common.model.component.list.SwingFilterListModel;
import is.codion.swing.common.model.component.table.SwingFilterTableModel;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import javax.swing.JList;
import javax.swing.JTable;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import javax.swing.event.TableModelEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static java.util.stream.Collectors.toCollection;
import static java.util.stream.Collectors.toList;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * The filter models against a reference: random sequences of item, filter, sort and selection operations, run against
 * a real model and against a naive one, plain lists holding the rules as the javadoc states them, comparing after every
 * step the items, the selection, what was notified, and the table and list model events, for the common table and list
 * models and their Swing counterparts, alone and with a {@link JTable} or {@link JList}, which adjust the selection on
 * their own.
 * <p>Run {@link #main(String[])} for a longer run: {@code [sequences] [steps] [seed]}.
 */
public final class FilterModelReferenceTest {

	private static final int SEQUENCES = 200;
	private static final int STEPS = 60;
	private static final long SEED = 1;

	@ParameterizedTest
	@EnumSource(Tier.class)
	void reference(Tier tier) {
		String failure = run(tier, SEQUENCES, STEPS, SEED);
		if (failure != null) {
			fail(failure);
		}
	}

	public static void main(String[] args) {
		int sequences = args.length > 0 ? Integer.parseInt(args[0]) : 1_000;
		int steps = args.length > 1 ? Integer.parseInt(args[1]) : STEPS;
		long seed = args.length > 2 ? Long.parseLong(args[2]) : SEED;
		for (Tier tier : Tier.values()) {
			String failure = run(tier, sequences, steps, seed);
			System.out.println(tier + ": " + (failure == null ? sequences + " sequences of " + steps + " steps" : failure));
		}
	}

	private static String run(Tier tier, int sequences, int steps, long seed) {
		for (int sequence = 0; sequence < sequences; sequence++) {
			Harness harness = new Harness(tier, seed * 1_000_003 + sequence);
			int step = 0;
			try {
				for (; step < steps; step++) {
					harness.step();
				}
			}
			catch (RuntimeException | AssertionError e) {
				List<String> log = harness.log;
				return tier + ", seed " + seed + ", sequence " + sequence + ", step " + step + ": " + e.getMessage()
								+ "\nthe last steps:\n  " + String.join("\n  ", log.subList(Math.max(0, log.size() - 10), log.size()));
			}
		}

		return null;
	}

	enum Tier {
		/** {@link FilterTableModel}, the common selection, no view, as on Android and Vaadin */
		TABLE,
		/** {@link SwingFilterTableModel}, alone, its own listener removing the selected indexes deleted */
		SWING_TABLE,
		/** {@link SwingFilterTableModel} with a {@link JTable}, which adjusts the selection on its own */
		JTABLE,
		/** {@link FilterListModel}, the common selection, no view */
		LIST,
		/** {@link SwingFilterListModel} with a {@link JList}, which adjusts the selection on its own */
		JLIST;

		private boolean list() {
			return this == LIST || this == JLIST;
		}

		private boolean swing() {
			return this == SWING_TABLE || this == JTABLE || this == JLIST;
		}
	}

	private static final int KEY = 0;
	private static final int A = 1;
	private static final int B = 2;
	private static final String[] LETTERS = {"a", "b", "c"};
	private static final Comparator<Row> BY_B = Comparator.comparing(row -> row.b);

	private static int nextId = 0;

	/**
	 * A row equal to another by its key, equal rows of different instances common, as are rows equal by a sort.
	 */
	private static final class Row {

		private final int key;
		private final int a;
		private final String b;
		private final int id = nextId++;

		private Row(int key, int a, String b) {
			this.key = key;
			this.a = a;
			this.b = b;
		}

		@Override
		public boolean equals(Object object) {
			return object instanceof Row && ((Row) object).key == key;
		}

		@Override
		public int hashCode() {
			return key;
		}

		@Override
		public String toString() {
			return "k" + key + "a" + a + b + "#" + id;
		}
	}

	private static final class Columns implements TableColumns<Row, Integer> {

		@Override
		public List<Integer> identifiers() {
			return asList(KEY, A, B);
		}

		@Override
		public Class<?> type(Integer identifier) {
			return identifier == B ? String.class : Integer.class;
		}

		@Override
		public Object value(Row row, Integer identifier) {
			return identifier == KEY ? row.key : identifier == A ? row.a : row.b;
		}
	}

	/**
	 * An item of the reference, which equal items are told apart by.
	 */
	private static final class Entry {

		private Row row;
		private boolean included;

		private Entry(Row row, boolean included) {
			this.row = row;
			this.included = included;
		}
	}

	/**
	 * The naive model: the items in their order, the included ones as shown, the selected indexes.
	 */
	private static final class Reference {

		private final List<Entry> entries = new ArrayList<>();
		private final List<int[]> sort = new ArrayList<>();// {column, 1 ascending or -1 descending}

		private List<Entry> view = new ArrayList<>();
		private TreeSet<Integer> selected = new TreeSet<>();
		private Predicate<Row> predicate = null;
		private Integer filterA = null;
		private boolean single = false;

		private boolean include(Row row) {
			return (predicate == null || predicate.test(row)) && (filterA == null || row.a == filterA);
		}

		private boolean sorted() {
			return !sort.isEmpty();
		}

		private int compare(Row row, Row other) {
			for (int[] order : sort) {
				int comparison = order[0] == KEY ? Integer.compare(row.key, other.key) :
								order[0] == A ? Integer.compare(row.a, other.a) : row.b.compareTo(other.b);
				if (comparison != 0) {
					return order[1] * comparison;
				}
			}

			return 0;
		}

		/** Sorts the view, rows equal by the sort in the order of the items */
		private void sortView() {
			if (sorted()) {
				Set<Entry> members = identitySet(view);
				view = entries.stream()
								.filter(members::contains)
								.collect(toCollection(ArrayList::new));
				view.sort((entry, other) -> compare(entry.row, other.row));
			}
		}

		/** The view in the order of the items */
		private void unsortView() {
			view = entries.stream()
							.filter(entry -> entry.included)
							.collect(toCollection(ArrayList::new));
		}

		private List<Row> rows(List<Entry> list) {
			return list.stream()
							.map(entry -> entry.row)
							.collect(toList());
		}

		private List<Entry> selectedEntries() {
			return selected.stream()
							.map(view::get)
							.collect(toList());
		}

		/**
		 * After a mutation keeping the entries: a selected entry still shown stays selected, one gone lands on a row nothing
		 * else claimed holding the same instance, then on an equal one, the first, otherwise it is dropped.
		 */
		private void track(List<Entry> before) {
			Map<Entry, Integer> indexes = new IdentityHashMap<>();
			for (int i = 0; i < view.size(); i++) {
				indexes.put(view.get(i), i);
			}
			TreeSet<Integer> target = new TreeSet<>();
			List<Row> lost = new ArrayList<>();
			for (Entry entry : before) {
				Integer index = indexes.get(entry);
				if (index != null) {
					target.add(index);
				}
				else {
					lost.add(entry.row);
				}
			}
			boolean[] found = new boolean[lost.size()];
			for (int pass = 0; pass < 2; pass++) {
				for (int l = 0; l < lost.size(); l++) {
					if (!found[l]) {
						Row row = lost.get(l);
						for (int i = 0; i < view.size(); i++) {
							if (!target.contains(i) && view.get(i).row.equals(row) && (pass == 1 || view.get(i).row == row)) {
								target.add(i);
								found[l] = true;
								break;
							}
						}
					}
				}
			}
			selected = single(target);
		}

		/**
		 * The indexes of the rows given to set(), add() and restore(), each an index of its own, the same instance first,
		 * then an equal row, a selected one first in either case when preferred, see MultiSelection.Items
		 */
		private List<Integer> indexesOf(List<Row> rows, boolean preferSelected) {
			Set<Integer> claimed = new TreeSet<>();
			List<Integer> indexes = new ArrayList<>();
			boolean[] found = new boolean[rows.size()];
			for (int preference = 0; preference < 4; preference++) {
				boolean sameInstance = preference < 2;
				boolean selectedOnly = preference % 2 == 0;
				for (int i = 0; i < rows.size(); i++) {
					if (!found[i]) {
						for (int index = 0; index < view.size(); index++) {
							Row candidate = view.get(index).row;
							if (!claimed.contains(index) && candidate.equals(rows.get(i))
											&& (!sameInstance || candidate == rows.get(i))
											&& (!selectedOnly || (preferSelected && selected.contains(index)))) {
								claimed.add(index);
								indexes.add(index);
								found[i] = true;
								break;
							}
						}
					}
				}
			}

			return indexes;
		}

		/** Under single selection the highest index */
		private TreeSet<Integer> single(Collection<Integer> indexes) {
			TreeSet<Integer> target = new TreeSet<>(indexes);
			if (single && target.size() > 1) {
				return new TreeSet<>(singletonList(target.last()));
			}

			return target;
		}
	}

	private static final class Harness {

		private final Tier tier;
		private final Random random;
		private final Reference reference = new Reference();
		private final FilterTableModel<Row, Integer> tableModel;
		private final FilterListModel<Row> listModel;
		private final Items<Row> items;
		private final MultiSelection<Row> selection;
		private final List<String> log = new ArrayList<>();
		// the rows the table and list model events add up to
		private final List<Row> events = new ArrayList<>();
		private final List<String> errors = new ArrayList<>();

		private List<Row> refreshResult = new ArrayList<>();
		// the notifications of the current step
		private int item;
		private int itemsCount;
		private int index;
		private int indexes;
		private int changing;
		private int included;
		private int excluded;
		private boolean vetoNext = false;

		private Harness(Tier tier, long seed) {
			this.tier = tier;
			//scrambled, consecutive seeds giving java.util.Random nearly the same first draws
			this.random = new Random(seed * 0x9E3779B97F4A7C15L);
			if (tier.list()) {
				tableModel = null;
				if (tier == Tier.LIST) {
					listModel = FilterListModel.builder()
									.<Row>items(() -> refreshResult)
									.comparator(BY_B)
									.build();
				}
				else {
					SwingFilterListModel<Row> swingListModel = SwingFilterListModel.builder()
									.<Row>items(() -> refreshResult)
									.comparator(BY_B)
									.build();
					swingListModel.addListDataListener(new ListEvents(swingListModel));
					JList<Row> list = new JList<>(swingListModel);
					list.setSelectionModel(swingListModel.selection());
					listModel = swingListModel;
				}
				//sorted ascending by default, given a comparator
				reference.sort.add(new int[] {B, 1});
			}
			else {
				listModel = null;
				if (tier == Tier.TABLE) {
					tableModel = FilterTableModel.builder()
									.columns(new Columns())
									.items(() -> refreshResult)
									.build();
				}
				else {
					SwingFilterTableModel<Row, Integer> swingTableModel = SwingFilterTableModel.builder()
									.columns(new Columns())
									.items(() -> refreshResult)
									.build();
					swingTableModel.addTableModelListener(event -> tableChanged(event, swingTableModel));
					if (tier == Tier.JTABLE) {
						JTable table = new JTable(swingTableModel);
						table.setSelectionModel(swingTableModel.selection());
					}
					tableModel = swingTableModel;
				}
			}
			items = tableModel == null ? listModel.items() : tableModel.items();
			selection = tableModel == null ? listModel.selection() : tableModel.selection();
			items.refresher().async().set(false);
			selection.item().addConsumer(row -> {
				item++;
				consistent("item()");
				if (row != selection.item().get()) {
					errors.add("item() notified with " + row + ", not the current " + selection.item().get());
				}
			});
			selection.items().addConsumer(rows -> {
				itemsCount++;
				consistent("items()");
			});
			selection.index().addConsumer(i -> {
				index++;
				consistent("index()");
			});
			selection.indexes().addConsumer(i -> {
				indexes++;
				consistent("indexes()");
			});
			selection.changing().addListener(() -> {
				changing++;
				if (vetoNext) {
					vetoNext = false;
					throw new CancelException();
				}
			});
			items.included().addConsumer(rows -> {
				included++;
				if (!sameInstances(rows, items.included().get())) {
					errors.add("included() notified with other than the included items");
				}
			});
			items.excluded().addConsumer(rows -> excluded++);
		}

		/** At a selection notification, every selected index is an index of the included items */
		private void consistent(String facade) {
			int size = items.included().size();
			List<Integer> selected = selection.indexes().get();
			if (selected.stream().anyMatch(i -> i >= size)) {
				errors.add(facade + " notified with a selected index beyond the " + size + " rows: " + selected);
			}
		}

		private void tableChanged(TableModelEvent event, SwingFilterTableModel<Row, Integer> model) {
			int first = event.getFirstRow();
			int last = event.getLastRow();
			if (event.getType() == TableModelEvent.INSERT) {
				inserted(first, last);
			}
			else if (event.getType() == TableModelEvent.DELETE) {
				deleted(first, last);
			}
			else if (first == TableModelEvent.HEADER_ROW || last == Integer.MAX_VALUE) {
				events.clear();
				events.addAll(items.included().get());
			}
			else {
				updated(first, last);
			}
			if (events.size() != model.getRowCount()) {
				errors.add("after " + event.getType() + " " + first + "-" + last + " the events add up to "
								+ events.size() + " rows, getRowCount() " + model.getRowCount());
			}
		}

		private void inserted(int first, int last) {
			if (first < 0 || first > events.size() || last < first) {
				errors.add("inserted " + first + "-" + last + " into " + events.size() + " rows");
				return;
			}
			List<Row> rows = new ArrayList<>();
			for (int i = first; i <= last && i < items.included().size(); i++) {
				rows.add(items.included().get(i));
			}
			events.addAll(first, rows);
		}

		private void deleted(int first, int last) {
			if (first < 0 || last >= events.size() || last < first) {
				errors.add("deleted " + first + "-" + last + " from " + events.size() + " rows");
				return;
			}
			events.subList(first, last + 1).clear();
		}

		private void updated(int first, int last) {
			if (first < 0 || last >= events.size() || last < first) {
				errors.add("updated " + first + "-" + last + " of " + events.size() + " rows");
				return;
			}
			for (int i = first; i <= last && i < items.included().size(); i++) {
				events.set(i, items.included().get(i));
			}
		}

		private final class ListEvents implements ListDataListener {

			private final SwingFilterListModel<Row> model;

			private ListEvents(SwingFilterListModel<Row> model) {
				this.model = model;
			}

			@Override
			public void intervalAdded(ListDataEvent event) {
				inserted(event.getIndex0(), event.getIndex1());
				check(event);
			}

			@Override
			public void intervalRemoved(ListDataEvent event) {
				deleted(event.getIndex0(), event.getIndex1());
				check(event);
			}

			@Override
			public void contentsChanged(ListDataEvent event) {
				updated(event.getIndex0(), event.getIndex1());
				check(event);
			}

			private void check(ListDataEvent event) {
				if (events.size() != model.getSize()) {
					errors.add("after " + event + " the events add up to " + events.size() + " rows, getSize() " + model.getSize());
				}
			}
		}

		private void step() {
			List<Entry> before = reference.selectedEntries();
			Before state = new Before();
			item = itemsCount = index = indexes = changing = included = excluded = 0;
			errors.clear();
			boolean selectionOperation = random.nextInt(100) < 40;
			Operation operation = selectionOperation ? selectionOperation() : itemOperation(before);
			log.add(operation.name);
			boolean vetoed = false;
			try {
				operation.call.run();
			}
			catch (CancelException e) {
				vetoed = true;
			}
			if (operation.vetoed != vetoed) {
				throw new AssertionError(operation.name + (vetoed ? " vetoed" : " not vetoed"));
			}
			check(operation, state);
		}

		private final class Before {

			private final List<Row> item = reference.selected.isEmpty() ? emptyList() :
							singletonList(reference.view.get(reference.selected.first()).row);
			private final List<Row> items = reference.rows(reference.selectedEntries());
			private final Integer index = reference.selected.isEmpty() ? null : reference.selected.first();
			private final List<Integer> indexes = new ArrayList<>(reference.selected);
			private final List<Row> included = reference.rows(reference.view);
			private final List<Row> excluded = excludedRows();
		}

		private static final class Operation {

			private final String name;
			private final Runnable call;
			private final boolean selection;
			private final boolean changing;
			private final boolean vetoed;

			private Operation(String name, Runnable call) {
				this(name, call, false, false, false);
			}

			private Operation(String name, Runnable call, boolean selection, boolean changing, boolean vetoed) {
				this.name = name;
				this.call = call;
				this.selection = selection;
				this.changing = changing;
				this.vetoed = vetoed;
			}
		}

		private Operation selectionOperation() {
			int size = reference.view.size();
			int kind = random.nextInt(19);
			if (size == 0 && kind < 13) {
				kind = 13 + random.nextInt(6);
			}
			int i = size == 0 ? 0 : random.nextInt(size);
			int j = size == 0 ? 0 : random.nextInt(size);
			int from = Math.min(i, j);
			int to = Math.max(i, j);
			TreeSet<Integer> target = new TreeSet<>(reference.selected);
			String name;
			Runnable call;
			switch (kind) {
				case 0:
					name = "index().set(" + i + ")";
					target = new TreeSet<>(singletonList(i));
					call = () -> selection.index().set(i);
					break;
				case 1: {
					List<Integer> list = new ArrayList<>(new TreeSet<>(asList(i, j)));
					name = "indexes().set(" + list + ")";
					target = new TreeSet<>(list);
					call = () -> selection.indexes().set(list);
					break;
				}
				case 2:
					name = "indexes().add(" + i + ")";
					target.add(i);
					call = () -> selection.indexes().add(i);
					break;
				case 3:
					name = "indexes().remove(" + i + ")";
					target.remove(i);
					call = () -> selection.indexes().remove(i);
					break;
				case 4:
					name = "indexes().add([" + i + ", " + j + "])";
					target.addAll(asList(i, j));
					call = () -> selection.indexes().add(asList(i, j));
					break;
				case 5:
					name = "indexes().remove([" + i + ", " + j + "])";
					target.removeAll(asList(i, j));
					call = () -> selection.indexes().remove(asList(i, j));
					break;
				case 6:
					name = "indexes().increment()";
					target = target.isEmpty() ? new TreeSet<>(singletonList(0)) : target.stream()
									.map(x -> x == size - 1 ? 0 : x + 1)
									.collect(toCollection(TreeSet::new));
					call = () -> selection.indexes().increment();
					break;
				case 7:
					name = "indexes().decrement()";
					target = target.isEmpty() ? new TreeSet<>(singletonList(size - 1)) : target.stream()
									.map(x -> x == 0 ? size - 1 : x - 1)
									.collect(toCollection(TreeSet::new));
					call = () -> selection.indexes().decrement();
					break;
				case 8:
					if (tier.swing() && !reference.single) {
						name = "setSelectionInterval(" + from + ", " + to + ")";
						target = range(from, to);
						call = () -> ((FilterListSelection<Row>) selection).setSelectionInterval(from, to);
					}
					else {
						name = "selectAll()";
						target = range(0, size - 1);
						call = selection::selectAll;
					}
					break;
				case 9:
					if (tier.swing() && !reference.single) {
						name = "addSelectionInterval(" + from + ", " + to + ")";
						target.addAll(range(from, to));
						call = () -> ((FilterListSelection<Row>) selection).addSelectionInterval(from, to);
					}
					else {
						int a = i % 4;
						name = "items().set(a == " + a + ")";
						target = indexes(row -> row.a == a);
						call = () -> selection.items().set((Predicate<Row>) row -> row.a == a);
					}
					break;
				case 10:
					if (tier.swing() && !reference.single) {
						name = "removeSelectionInterval(" + from + ", " + to + ")";
						target.removeAll(range(from, to));
						call = () -> ((FilterListSelection<Row>) selection).removeSelectionInterval(from, to);
					}
					else {
						int a = i % 4;
						name = "items().add(a == " + a + ")";
						target.addAll(indexes(row -> row.a == a));
						call = () -> selection.items().add((Predicate<Row>) row -> row.a == a);
					}
					break;
				case 11: {
					Row row = someRow();
					name = "item().set(" + row + ")";
					target = new TreeSet<>(reference.indexesOf(singletonList(row), true));
					call = () -> selection.item().set(row);
					break;
				}
				case 12: {
					Row row = someRow();
					name = "items().add(" + row + ")";
					target.addAll(reference.indexesOf(singletonList(row), true));
					call = () -> selection.items().add(row);
					break;
				}
				case 13: {
					List<Row> rows = someRows(3);
					name = "items().set(" + rows + ")";
					target = new TreeSet<>(reference.indexesOf(rows, true));
					call = () -> selection.items().set(rows);
					break;
				}
				case 14: {
					Row row = someRow();
					name = "items().remove(" + row + ")";
					target.removeIf(x -> reference.view.get(x).row.equals(row));
					call = () -> selection.items().remove(row);
					break;
				}
				case 15:
					name = "clear()";
					target.clear();
					call = selection::clear;
					break;
				case 16:
					name = "index().set(null)";
					target.clear();
					call = () -> selection.index().set(null);
					break;
				case 17: {
					boolean single = random.nextInt(3) == 0;
					name = "singleSelection().set(" + single + ")";
					reference.single = single;
					target = reference.single(target);
					call = () -> selection.singleSelection().set(single);
					break;
				}
				default: {
					// a changing() listener vetoing the change, which a no-op does not reach
					TreeSet<Integer> vetoed = size == 0 ? new TreeSet<>() : new TreeSet<>(singletonList(i));
					boolean changes = !reference.single(vetoed).equals(reference.selected);
					vetoNext = changes;
					name = "index().set(" + (size == 0 ? null : i) + "), vetoed";

					return new Operation(name, () -> {
						try {
							selection.index().set(size == 0 ? null : i);
						}
						finally {
							vetoNext = false;
						}
					}, true, changes, changes);
				}
			}
			target = reference.single(target);
			boolean changes = !target.equals(reference.selected);
			reference.selected = target;

			return new Operation(name, call, true, changes, false);
		}

		private Operation itemOperation(List<Entry> before) {
			int size = reference.view.size();
			switch (random.nextInt(20)) {
				case 0:
				case 1: {
					List<Row> rows = random.nextBoolean() ? newRows(10) : remix();
					set(rows, before);

					return new Operation("items().set(" + rows + ")", () -> items.set(rows));
				}
				case 2: {
					List<Row> rows = remix();
					refreshResult = rows;
					set(rows, before);

					return new Operation("items().refresh() " + rows, items::refresh);
				}
				case 3:
				case 4: {
					List<Row> rows = newRows(3);
					boolean includedAdded = false;
					for (Row row : rows) {
						Entry entry = new Entry(row, reference.include(row));
						reference.entries.add(entry);
						if (entry.included) {
							reference.view.add(entry);
							includedAdded = true;
						}
					}
					if (includedAdded) {
						reference.sortView();
					}
					reference.track(before);

					return new Operation("items().add(" + rows + ")", () -> items.add(rows));
				}
				case 5: {
					int at = random.nextInt(size + 1);
					List<Row> rows = newRows(3);
					int position = at < size ? reference.entries.indexOf(reference.view.get(at)) : reference.entries.size();
					List<Entry> added = rows.stream()
									.map(row -> new Entry(row, reference.include(row)))
									.collect(toList());
					reference.entries.addAll(position, added);
					List<Entry> includedAdded = added.stream()
									.filter(entry -> entry.included)
									.collect(toList());
					reference.view.addAll(at, includedAdded);
					if (!includedAdded.isEmpty()) {
						reference.sortView();
					}
					reference.track(before);

					return new Operation("included().add(" + at + ", " + rows + ")", () -> items.included().add(at, rows));
				}
				case 6: {
					if (size == 0) {
						return new Operation("nothing", () -> {});
					}
					int at = random.nextInt(size);
					Row row = random.nextBoolean() ? newRow(reference.view.get(at).row.key) : newRow();
					// the row at the index replaced, sorted when included, excluded otherwise
					Entry entry = reference.view.get(at);
					entry.row = row;
					if (reference.include(row)) {
						reference.sortView();
					}
					else {
						entry.included = false;
						reference.view.remove(at);
					}
					reference.track(before);

					return new Operation("included().set(" + at + ", " + row + ")", () -> items.included().set(at, row));
				}
				case 7: {
					if (size == 0) {
						return new Operation("nothing", () -> {});
					}
					int at = random.nextInt(size);
					Entry removed = reference.view.remove(at);
					reference.entries.remove(removed);
					reference.track(before);

					return new Operation("included().remove(" + at + ")", () -> items.included().remove(at));
				}
				case 8: {
					int from = size == 0 ? 0 : random.nextInt(size);
					int to = from + random.nextInt(size - from + 1);
					Set<Entry> removed = identitySet(reference.view.subList(from, to));
					reference.view.subList(from, to).clear();
					reference.entries.removeIf(removed::contains);
					reference.track(before);

					return new Operation("included().remove(" + from + ", " + to + ")", () -> items.included().remove(from, to));
				}
				case 9: {
					Row row = someRow();
					remove(row::equals, before);

					return new Operation("items().remove(" + row + ")", () -> items.remove(row));
				}
				case 10: {
					List<Row> rows = someRows(3);
					Set<Row> set = new HashSet<>(rows);
					remove(set::contains, before);

					return new Operation("items().remove(" + rows + ")", () -> items.remove(rows));
				}
				case 11: {
					StringBuilder name = new StringBuilder();
					Predicate<Row> predicate = somePredicate(name);
					remove(predicate, before);

					return new Operation("items().remove(" + name + ")", () -> items.remove(predicate));
				}
				case 12:
				case 13: {
					Map<Row, Row> replacements = new LinkedHashMap<>();
					for (Row row : someRows(3)) {
						replacements.put(row, newRow(row.key));
					}
					replace(replacements, before);

					return new Operation("items().replace(" + replacements + ")", () -> items.replace(replacements));
				}
				case 14:
					reference.entries.clear();
					reference.view.clear();
					reference.selected.clear();

					return new Operation("items().clear()", items::clear);
				case 15: {
					StringBuilder name = new StringBuilder();
					Predicate<Row> predicate = random.nextInt(3) == 0 ? null : somePredicate(name);
					reference.predicate = predicate;
					filter(before);

					return new Operation("included().predicate().set(" + (predicate == null ? "null" : name) + ")",
									() -> items.included().predicate().set(predicate));
				}
				case 16: {
					if (tier.list()) {
						reference.predicate = null;
						filter(before);

						return new Operation("included().predicate().set(null)", () -> items.included().predicate().set(null));
					}
					Integer value = random.nextInt(3) == 0 ? null : random.nextInt(4);
					// an unchanged condition does not filter
					if (!Objects.equals(value, reference.filterA)) {
						reference.filterA = value;
						filter(before);
					}

					return value == null ?
									new Operation("filters().get(A).clear()", () -> tableModel.filters().get(A).clear()) :
									new Operation("filters().get(A).set().equalTo(" + value + ")",
													() -> tableModel.filters().<Integer>get(A).set().equalTo(value));
				}
				default:
					return tier.list() ? listSort(before) : tableSort(before);
			}
		}

		private Operation listSort(List<Entry> before) {
			int choice = random.nextInt(3);
			int previous = reference.sort.isEmpty() ? 0 : reference.sort.get(0)[1];
			int next = choice == 0 ? 1 : choice == 1 ? -1 : 0;
			reference.sort.clear();
			if (next != 0) {
				reference.sort.add(new int[] {B, next});
			}
			// the order unchanged, nothing is sorted
			if (next != previous) {
				sorted(before);
			}
			if (choice == 0) {
				return new Operation("sort().ascending()", () -> listModel.sort().ascending());
			}
			if (choice == 1) {
				return new Operation("sort().descending()", () -> listModel.sort().descending());
			}

			return new Operation("sort().clear()", () -> listModel.sort().clear());
		}

		private Operation tableSort(List<Entry> before) {
			int column = random.nextInt(3);
			int choice = random.nextInt(6);
			String name = column == KEY ? "KEY" : column == A ? "A" : "B";
			Operation operation;
			if (choice == 0) {
				reference.sort.clear();
				reference.sort.add(new int[] {column, 1});
				operation = new Operation("sort().ascending(" + name + ")", () -> tableModel.sort().ascending(column));
			}
			else if (choice == 1) {
				reference.sort.clear();
				reference.sort.add(new int[] {column, -1});
				operation = new Operation("sort().descending(" + name + ")", () -> tableModel.sort().descending(column));
			}
			else if (choice == 5) {
				reference.sort.clear();
				operation = new Operation("sort().clear()", () -> tableModel.sort().clear());
			}
			else {
				SortOrder order = SortOrder.values()[random.nextInt(3)];
				boolean add = random.nextBoolean();
				if (add) {
					reference.sort.removeIf(columnOrder -> columnOrder[0] == column);
				}
				else {
					reference.sort.clear();
				}
				if (order != SortOrder.UNSORTED) {
					reference.sort.add(new int[] {column, order == SortOrder.ASCENDING ? 1 : -1});
				}
				operation = new Operation("sort().order(" + name + ")." + (add ? "add" : "set") + "(" + order + ")", () -> {
					if (add) {
						tableModel.sort().order(column).add(order);
					}
					else {
						tableModel.sort().order(column).set(order);
					}
				});
			}
			sorted(before);

			return operation;
		}

		private void sorted(List<Entry> before) {
			if (reference.sorted()) {
				reference.sortView();
			}
			else {
				reference.unsortView();
			}
			reference.track(before);
		}

		private void set(List<Row> rows, List<Entry> before) {
			List<Row> selected = reference.rows(before);
			reference.entries.clear();
			rows.forEach(row -> reference.entries.add(new Entry(row, reference.include(row))));
			reference.unsortView();
			reference.sortView();
			reference.selected = reference.single(reference.indexesOf(selected, false));
		}

		private void remove(Predicate<Row> predicate, List<Entry> before) {
			reference.entries.removeIf(entry -> predicate.test(entry.row));
			reference.view.removeIf(entry -> predicate.test(entry.row));
			reference.track(before);
		}

		private void filter(List<Entry> before) {
			for (Entry entry : reference.entries) {
				entry.included = reference.include(entry.row);
			}
			reference.unsortView();
			reference.sortView();
			reference.track(before);
		}

		private void replace(Map<Row, Row> replacements, List<Entry> before) {
			for (Entry entry : reference.entries) {
				Row replacement = replacements.get(entry.row);
				if (replacement != null) {
					entry.row = replacement;
					entry.included = reference.include(replacement);
				}
			}
			if (reference.sorted()) {
				Set<Entry> shown = identitySet(reference.view);
				reference.view.removeIf(entry -> !entry.included);
				for (Entry entry : reference.entries) {
					if (entry.included && !shown.contains(entry)) {
						reference.view.add(entry);
					}
				}
				reference.sortView();
			}
			else {
				reference.unsortView();
			}
			reference.track(before);
		}

		private void check(Operation operation, Before before) {
			List<Row> all = new ArrayList<>(items.get());
			assertSame("items().get()", reference.rows(reference.entries), all);
			List<Row> view = items.included().get();
			assertSame("included().get()", reference.rows(reference.view), view);
			List<Row> excludedRows = new ArrayList<>(items.excluded().get());
			assertSame("excluded().get()", excludedRows(), excludedRows);
			if (tier.swing()) {
				assertSame("the rows the events add up to", view, events);
			}
			if (!errors.isEmpty()) {
				throw new AssertionError(operation.name + ": " + errors);
			}
			List<Integer> indexesNow = selection.indexes().get();
			if (!indexesNow.equals(new ArrayList<>(reference.selected)) && identicals(view)
							&& sameRows(selection.items().get(), reference.rows(reference.selectedEntries()))) {
				// rows holding one instance, which a replace() of equal rows leaves, are told apart by index only
				reference.selected = new TreeSet<>(indexesNow);
			}
			List<Integer> referenceIndexes = new ArrayList<>(reference.selected);
			check("selection().indexes()", referenceIndexes.equals(indexesNow), referenceIndexes, indexesNow);
			List<Row> itemsNow = selection.items().get();
			assertSame("selection().items()", reference.rows(reference.selectedEntries()), itemsNow);
			Integer indexNow = selection.index().get();
			check("selection().count()", selection.count() == referenceIndexes.size(), referenceIndexes.size(), selection.count());
			check("selection().present()", selection.present().is() == !referenceIndexes.isEmpty(), !referenceIndexes.isEmpty(), selection.present().is());
			check("selection().single()", selection.single().is() == (referenceIndexes.size() == 1), referenceIndexes.size() == 1, selection.single().is());
			check("selection().multiple()", selection.multiple().is() == (referenceIndexes.size() > 1), referenceIndexes.size() > 1, selection.multiple().is());
			// notified once when changed, by identity for items, never otherwise
			List<Row> itemNow = referenceIndexes.isEmpty() ? emptyList() : singletonList(reference.view.get(referenceIndexes.get(0)).row);
			notified("item()", item, !sameInstances(before.item, itemNow));
			notified("items()", itemsCount, !sameInstances(before.items, itemsNow));
			notified("index()", index, !Objects.equals(before.index, indexNow));
			notified("indexes()", indexes, !before.indexes.equals(indexesNow));
			// before a change requested, never before a change by the items
			notified("changing()", changing, operation.selection && operation.changing);
			// once a mutation, at least when the items changed
			if (included > 1 || (included == 0 && !sameInstances(before.included, view))) {
				throw new AssertionError("included() notified " + included + " times, the included items " +
								(sameInstances(before.included, view) ? "unchanged" : "changed"));
			}
			if (excluded > 1 || (excluded == 0 && !sameInstances(before.excluded, excludedRows))) {
				throw new AssertionError("excluded() notified " + excluded + " times, the excluded items " +
								(sameInstances(before.excluded, excludedRows) ? "unchanged" : "changed"));
			}
		}

		private static void assertSame(String what, List<Row> expected, List<Row> actual) {
			check(what, sameInstances(expected, actual), expected, actual);
		}

		private static void check(String what, boolean agrees, Object expected, Object actual) {
			if (!agrees) {
				throw new AssertionError(what + "\n  expected " + expected + "\n  but was  " + actual);
			}
		}

		private static void notified(String what, int times, boolean changed) {
			if (times != (changed ? 1 : 0)) {
				throw new AssertionError(what + " notified " + times + " times, " + (changed ? "changed" : "unchanged"));
			}
		}

		private List<Row> excludedRows() {
			return reference.entries.stream()
							.filter(entry -> !entry.included)
							.map(entry -> entry.row)
							.collect(toList());
		}

		private TreeSet<Integer> range(int from, int to) {
			TreeSet<Integer> range = new TreeSet<>();
			for (int i = from; i <= to; i++) {
				range.add(i);
			}

			return range;
		}

		private TreeSet<Integer> indexes(Predicate<Row> predicate) {
			TreeSet<Integer> result = new TreeSet<>();
			for (int i = 0; i < reference.view.size(); i++) {
				if (predicate.test(reference.view.get(i).row)) {
					result.add(i);
				}
			}

			return result;
		}

		private Row newRow() {
			return newRow(random.nextInt(8));
		}

		private Row newRow(int key) {
			return new Row(key, random.nextInt(4), LETTERS[random.nextInt(LETTERS.length)]);
		}

		private List<Row> newRows(int max) {
			List<Row> rows = new ArrayList<>();
			int count = random.nextInt(max + 1);
			for (int i = 0; i < count; i++) {
				rows.add(newRow());
			}

			return rows;
		}

		/** A row in the model, an equal row of another instance, or a row not in it */
		private Row someRow() {
			List<Row> all = new ArrayList<>(items.get());
			int choice = random.nextInt(4);
			if (!all.isEmpty() && choice < 2) {
				return all.get(random.nextInt(all.size()));
			}
			if (!all.isEmpty() && choice == 2) {
				return newRow(all.get(random.nextInt(all.size())).key);
			}

			return newRow();
		}

		private List<Row> someRows(int max) {
			List<Row> rows = new ArrayList<>();
			int count = random.nextInt(max + 1);
			for (int i = 0; i < count; i++) {
				Row row = someRow();
				if (rows.stream().noneMatch(r -> r == row)) {
					rows.add(row);
				}
			}

			return rows;
		}

		private Predicate<Row> somePredicate(StringBuilder name) {
			int value = random.nextInt(4);
			switch (random.nextInt(4)) {
				case 0:
					name.append("a != ").append(value);
					return row -> row.a != value;
				case 1:
					name.append("key % 2 == ").append(value % 2);
					return row -> row.key % 2 == value % 2;
				case 2:
					// apart from equality, splitting equal rows
					name.append("id % 3 != ").append(value % 3);
					return row -> row.id % 3 != value % 3;
				default:
					name.append("b != ").append(LETTERS[value % 3]);
					return row -> !row.b.equals(LETTERS[value % 3]);
			}
		}

		/** For a refresh, some rows kept, some of other instances with the same or other values, some new, shuffled */
		private List<Row> remix() {
			List<Row> rows = new ArrayList<>();
			for (Row row : items.get()) {
				int choice = random.nextInt(4);
				if (choice == 0) {
					rows.add(row);
				}
				else if (choice == 1) {
					rows.add(new Row(row.key, row.a, row.b));
				}
				else if (choice == 2) {
					rows.add(newRow(row.key));
				}
			}
			rows.addAll(newRows(3));
			Collections.shuffle(rows, random);

			return rows;
		}
	}

	private static <T> Set<T> identitySet(Collection<T> items) {
		Set<T> set = Collections.newSetFromMap(new IdentityHashMap<>());
		set.addAll(items);

		return set;
	}

	private static boolean sameInstances(List<?> list, List<?> other) {
		if (list.size() != other.size()) {
			return false;
		}
		for (int i = 0; i < list.size(); i++) {
			if (list.get(i) != other.get(i)) {
				return false;
			}
		}

		return true;
	}

	private static boolean identicals(List<Row> rows) {
		return identitySet(rows).size() != rows.size();
	}

	private static boolean sameRows(List<Row> rows, List<Row> other) {
		Map<Row, Integer> counts = new IdentityHashMap<>();
		rows.forEach(row -> counts.merge(row, 1, Integer::sum));
		other.forEach(row -> counts.merge(row, -1, Integer::sum));

		return counts.values().stream().allMatch(count -> count == 0);
	}
}
