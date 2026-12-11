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
package is.codion.swing.common.model.component.combobox;

import is.codion.common.model.CancelException;
import is.codion.common.model.component.combobox.FilterComboBoxModel;
import is.codion.common.model.filter.FilterModel.IncludedItems;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import javax.swing.JComboBox;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import java.awt.event.ItemEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * The combo box model against a reference: random sequences of item, filter, sort and selection operations, run
 * against a real model and against a naive one holding the rules as the javadoc states them, comparing after every
 * step the items, the selection, what was notified, what each listener saw of the other half of the model, and the
 * list data events, for the common model and its Swing counterpart, alone and with a {@link JComboBox}.
 * <p>Run {@link #main(String[])} for a longer run: {@code [sequences] [steps] [seed]}.
 */
public final class FilterComboBoxModelReferenceTest {

	private static final int SEQUENCES = 300;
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
				harness.initialize();
				for (; step < steps; step++) {
					harness.step();
				}
			}
			catch (RuntimeException | AssertionError e) {
				List<String> log = harness.log;
				return tier + ", seed " + seed + ", sequence " + sequence + ", step " + step + " " + harness.configuration()
								+ ": " + e.getMessage() + "\nthe last steps:\n  " + String.join("\n  ", log.subList(Math.max(0, log.size() - 10), log.size()));
			}
		}

		return null;
	}

	enum Tier {
		/** {@link FilterComboBoxModel}, no view, as on Android and Vaadin */
		COMMON,
		/** {@link SwingFilterComboBoxModel}, its list data events counted */
		SWING,
		/** {@link SwingFilterComboBoxModel} with a {@link JComboBox}, its selected item, index and item events compared */
		JCOMBO
	}

	private static final int KEYS = 12;
	private static final int INVALID = 13;
	private static final String LETTERS = "abcd";
	private static final Comparator<Row> BY_LETTER = Comparator.comparing(row -> row.letter);

	/**
	 * A row equal to another by its key, sorted by its letter, equal rows of different instances common, as are ties.
	 */
	private static final class Row {

		private final int key;
		private final char letter;
		private final int version;

		private Row(int key, char letter, int version) {
			this.key = key;
			this.letter = letter;
			this.version = version;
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
			return key < 0 ? "NULL" : key + "" + letter + "." + version;
		}
	}

	private static final Row NULL_ROW = new Row(-1, '-', 0);

	/**
	 * The rules, naively, the items as a plain list in their order.
	 */
	private static final class Reference {

		private final List<Row> items = new ArrayList<>();

		private boolean sorted;
		private boolean nullable;
		private boolean filterSelected;
		private Row nullItem;
		private Set<Character> excludedLetters;
		private Row selected;
		private boolean cleared = true;

		private boolean passes(Row row) {
			return excludedLetters == null || !excludedLetters.contains(row.letter);
		}

		// the items passing the predicate, in their order, sorted stably when sorting, ties in their order
		private List<Row> included() {
			List<Row> included = new ArrayList<>();
			for (Row row : items) {
				if (passes(row)) {
					included.add(row);
				}
			}
			if (sorted) {
				included.sort(BY_LETTER);
			}

			return included;
		}

		private List<Row> excluded() {
			List<Row> excluded = new ArrayList<>();
			for (Row row : items) {
				if (!passes(row)) {
					excluded.add(row);
				}
			}

			return excluded;
		}

		private Row selectedItem() {
			return selected == null ? nullItem : selected;
		}

		// as the Swing model lists them, the null item first
		private List<Row> elements() {
			List<Row> elements = new ArrayList<>();
			if (nullable) {
				elements.add(nullItem);
			}
			elements.addAll(included());

			return elements;
		}

		private Row find(Row row) {
			for (Row item : items) {
				if (item.equals(row)) {
					return item;
				}
			}

			return null;
		}

		private Row translate(Row row) {
			return Objects.equals(nullItem, row) ? null : row;
		}

		// set() and a refresh: the first of equal items, filterSelected applied, a selected item still present
		// selected as its refreshed instance
		private void set(Collection<Row> rows) {
			items.clear();
			items.addAll(new LinkedHashSet<>(rows));
			if (filterSelected && selected != null && !included().contains(selected)) {
				selected = null;
			}
			if (selected != null) {
				Row refreshed = find(selected);
				if (refreshed != null) {
					selected = refreshed;
				}
			}
			cleared = rows.isEmpty();
		}

		// of equal items given the first, a new item appended, one equal to an item in the model replacing it
		private void add(List<Row> rows) {
			Map<Row, Row> replacements = new LinkedHashMap<>();
			for (Row row : new LinkedHashSet<>(rows)) {
				if (find(row) == null) {
					items.add(row);
				}
				else {
					replacements.put(row, row);
				}
			}
			if (!replacements.isEmpty()) {
				replace(replacements);
			}
		}

		// the selected item removed from the included ones: the null item selected, or the first item left, or none
		private void remove(Collection<Row> rows) {
			boolean selectedRemoved = selected != null && rows.contains(selected) && included().contains(selected);
			items.removeIf(rows::contains);
			if (selectedRemoved) {
				List<Row> included = included();
				selected = nullable || included.isEmpty() ? null : included.get(0);
			}
		}

		// in place, the selected item replaced, or dropped with filterSelected and the replacement excluded
		private void replace(Map<Row, Row> replacements) {
			for (int i = 0; i < items.size(); i++) {
				Row replacement = replacements.get(items.get(i));
				if (replacement != null) {
					items.set(i, replacement);
				}
			}
			if (selected != null && replacements.containsKey(selected)) {
				selected = replacements.get(selected);
				if (filterSelected && !included().contains(selected)) {
					selected = null;
				}
			}
		}

		private void filter() {
			if (!items.isEmpty() && filterSelected && selected != null && !included().contains(selected)) {
				selected = null;
			}
		}

		private void select(Row row) {
			Row toSelect = translate(row);
			if (!Objects.equals(selected, toSelect)) {
				selected = toSelect;
			}
		}
	}

	private static final class Harness {

		private final Tier tier;
		private final Random random;
		private final Reference reference = new Reference();
		private final FilterComboBoxModel<Row> model;
		private final SwingFilterComboBoxModel<Row> swingModel;
		private final Combo comboBox;
		private final List<String> log = new ArrayList<>();

		private List<Row> refreshResult = new ArrayList<>();
		private int version = 0;

		// the notifications of the current step, and what the listeners saw
		private int included;
		private int excluded;
		private int added;
		private int item;
		private int changing;
		private int contentsEvents;
		private int selectionEvents;
		private int itemSelected;
		private int itemDeselected;
		private final List<Row> addedItems = new ArrayList<>();
		private final List<String> errors = new ArrayList<>();
		private final List<List<Row>> itemSaw = new ArrayList<>();
		private final List<Row> includedSawSelection = new ArrayList<>();
		private final List<List<Row>> includedSaw = new ArrayList<>();
		private boolean vetoNext = false;

		private Harness(Tier tier, long seed) {
			this.tier = tier;
			//scrambled, consecutive seeds giving java.util.Random nearly the same first draws
			this.random = new Random(seed * 0x9E3779B97F4A7C15L);
			reference.sorted = random.nextBoolean();
			int nullMode = random.nextInt(3);
			reference.nullable = nullMode > 0;
			reference.nullItem = nullMode == 2 ? NULL_ROW : null;
			reference.filterSelected = random.nextBoolean();
			if (tier == Tier.COMMON) {
				FilterComboBoxModel.Builder<Row, ?> builder = FilterComboBoxModel.builder()
								.<Row>items(() -> refreshResult)
								.comparator(reference.sorted ? BY_LETTER : null)
								.validator(row -> row.key != INVALID)
								.filterSelected(reference.filterSelected);
				if (nullMode == 1) {
					builder.nullable(true);
				}
				else if (nullMode == 2) {
					builder.nullItem(NULL_ROW);
				}
				model = builder.build();
				swingModel = null;
				comboBox = null;
			}
			else {
				SwingFilterComboBoxModel.Builder<Row> builder = SwingFilterComboBoxModel.builder()
								.<Row>items(() -> refreshResult)
								.comparator(reference.sorted ? BY_LETTER : null)
								.validator(row -> row.key != INVALID)
								.filterSelected(reference.filterSelected);
				if (nullMode == 1) {
					builder.nullable(true);
				}
				else if (nullMode == 2) {
					builder.nullItem(NULL_ROW);
				}
				swingModel = builder.build();
				swingModel.addListDataListener(new ListEvents());
				model = swingModel;
				if (tier == Tier.JCOMBO) {
					comboBox = new Combo(swingModel);
					comboBox.addItemListener(event -> {
						if (event.getStateChange() == ItemEvent.SELECTED) {
							itemSelected++;
						}
						else {
							itemDeselected++;
						}
					});
				}
				else {
					comboBox = null;
				}
			}
			model.items().refresher().async().set(false);
			model.selection().item().addConsumer(row -> {
				item++;
				if (row != model.selection().item().get()) {
					errors.add("item() notified with " + row + ", not the current " + model.selection().item().get());
				}
				itemSaw.add(model.items().included().get());
			});
			model.selection().changing().addListener(() -> {
				changing++;
				if (vetoNext) {
					vetoNext = false;
					throw new CancelException();
				}
			});
			model.items().included().addListener(() -> {
				included++;
				includedSawSelection.add(model.selection().item().get());
				includedSaw.add(model.items().included().get());
			});
			model.items().included().added().addConsumer(rows -> {
				added++;
				addedItems.addAll(rows);
			});
			model.items().excluded().addListener(() -> excluded++);
		}

		private String configuration() {
			return "[sorted " + reference.sorted + ", nullable " + reference.nullable + (reference.nullItem != null ? " (null item)" : "")
							+ ", filterSelected " + reference.filterSelected + "]";
		}

		private void initialize() {
			List<Row> initial = randomRows(random.nextInt(8));
			perform("set(" + initial + ")", () -> model.items().set(initial), () -> reference.set(initial));
		}

		private Row fresh(int key) {
			return new Row(key, LETTERS.charAt(random.nextInt(LETTERS.length())), ++version);
		}

		private Row randomRow() {
			return fresh(random.nextInt(KEYS));
		}

		private List<Row> randomRows(int count) {
			List<Row> rows = new ArrayList<>();
			for (int i = 0; i < count; i++) {
				rows.add(randomRow());
			}

			return rows;
		}

		// an item of the model, the same instance, null if none
		private Row modelRow() {
			return reference.items.isEmpty() ? null : reference.items.get(random.nextInt(reference.items.size()));
		}

		// a key not in the model, -1 if none
		private int newKey() {
			List<Integer> free = new ArrayList<>();
			for (int key = 0; key < KEYS; key++) {
				if (reference.find(new Row(key, 'a', 0)) == null) {
					free.add(key);
				}
			}

			return free.isEmpty() ? -1 : free.get(random.nextInt(free.size()));
		}

		private void step() {
			int choice = random.nextInt(100);
			if (choice < 6) {
				List<Row> rows = randomRows(random.nextInt(10));
				perform("set(" + rows + ")", () -> model.items().set(rows), () -> reference.set(rows));
			}
			else if (choice < 10) {
				List<Row> rows = randomRows(random.nextInt(10));
				refreshResult = rows;
				perform("refresh(" + rows + ")", () -> model.items().refresh(), () -> reference.set(rows));
			}
			else if (choice < 17) {
				Row row = random.nextBoolean() && modelRow() != null ? fresh(modelRow().key) : randomRow();
				perform("add(" + row + ")", () -> model.items().add(row), () -> reference.add(singletonList(row)));
			}
			else if (choice < 22) {
				List<Row> rows = randomRows(1 + random.nextInt(4));
				perform("addAll(" + rows + ")", () -> model.items().add(rows), () -> reference.add(rows));
			}
			else if (choice < 28) {
				Row row = random.nextInt(4) > 0 && modelRow() != null ? (random.nextBoolean() ? modelRow() : fresh(modelRow().key)) : randomRow();
				perform("remove(" + row + ")", () -> model.items().remove(row), () -> reference.remove(singletonList(row)));
			}
			else if (choice < 32) {
				List<Row> rows = new ArrayList<>();
				int count = 1 + random.nextInt(3);
				for (int i = 0; i < count; i++) {
					rows.add(modelRow() != null && random.nextBoolean() ? modelRow() : randomRow());
				}
				perform("removeAll(" + rows + ")", () -> model.items().remove(rows), () -> reference.remove(rows));
			}
			else if (choice < 35) {
				char letter = LETTERS.charAt(random.nextInt(LETTERS.length()));
				Predicate<Row> predicate = row -> row.letter == letter;
				List<Row> matching = new ArrayList<>();
				for (Row row : reference.items) {
					if (predicate.test(row)) {
						matching.add(row);
					}
				}
				perform("removeIf(" + letter + ")", () -> model.items().remove(predicate), () -> reference.remove(matching));
			}
			else if (choice < 45) {
				Map<Row, Row> replacements = replacements(1);
				Map.Entry<Row, Row> entry = replacements.entrySet().iterator().next();
				perform("replace(" + entry.getKey() + " -> " + entry.getValue() + ")",
								() -> model.items().replace(entry.getKey(), entry.getValue()), () -> reference.replace(replacements));
			}
			else if (choice < 50) {
				Map<Row, Row> replacements = replacements(1 + random.nextInt(3));
				perform("replaceAll(" + replacements + ")", () -> model.items().replace(replacements), () -> reference.replace(replacements));
			}
			else if (choice < 52) {
				perform("clear()", () -> model.items().clear(), () -> {
					reference.select(null);
					reference.set(emptyList());
				});
			}
			else if (choice < 60) {
				Set<Character> letters = new HashSet<>();
				for (char letter : LETTERS.toCharArray()) {
					if (random.nextInt(3) == 0) {
						letters.add(letter);
					}
				}
				boolean clear = random.nextInt(4) == 0;
				perform("predicate(" + (clear ? "null" : letters) + ")",
								() -> model.items().included().predicate().set(clear ? null : row -> !letters.contains(row.letter)), () -> {
									reference.excludedLetters = clear ? null : letters;
									reference.filter();
								});
			}
			else if (choice < 63) {
				perform("filter()", () -> model.items().filter(), reference::filter);
			}
			else if (choice < 66) {
				perform("sort()", () -> model.items().included().sort(), () -> {});
			}
			else if (choice < 85) {
				select();
			}
			else if (choice < 88) {
				perform("selection().clear()", () -> model.selection().clear(), () -> reference.select(null));
			}
			else if (choice < 92) {
				Row row = selectTarget();
				boolean changes = !Objects.equals(reference.selected, reference.translate(row));
				perform("vetoed select(" + row + ")", () -> {
					vetoNext = changes;
					try {
						model.selection().item().set(row);
						if (changes) {
							errors.add("the veto did not throw");
						}
					}
					catch (CancelException expected) {/*vetoed*/}
					vetoNext = false;
				}, () -> {});
			}
			else {
				invalid();
			}
		}

		private void select() {
			if (tier == Tier.JCOMBO && random.nextInt(3) == 0) {
				//through the combo box, which selects only what it lists, its own element
				List<Row> elements = reference.elements();
				int index = random.nextInt(elements.size() + 1) - 1;
				perform("comboBox.setSelectedIndex(" + index + ")", () -> comboBox.setSelectedIndex(index),
								() -> reference.select(index == -1 ? null : elements.get(index)));
			}
			else {
				Row row = selectTarget();
				perform("select(" + row + ")", () -> model.selection().item().set(row), () -> reference.select(row));
			}
		}

		// an invalid item, or a replacement equal to another item in the model, refused, the model left as it was
		private void invalid() {
			Row invalid = fresh(INVALID);
			int which = random.nextInt(5);
			Row row = modelRow();
			Row other = modelRow();
			perform("invalid " + which + " (" + invalid + ")", () -> {
				try {
					if (which == 4 && row != null && other != null && !row.equals(other)) {
						model.items().replace(row, fresh(other.key));
					}
					else if (which == 0) {
						model.items().set(asList(randomRow(), invalid));
					}
					else if (which == 1) {
						model.items().add(asList(randomRow(), invalid));
					}
					else if (which == 2 && row != null) {
						model.items().replace(row, invalid);
					}
					else {
						model.selection().item().set(invalid);
					}
					errors.add("an invalid item accepted");
				}
				catch (IllegalArgumentException expected) {/*refused*/}
			}, () -> {});
		}

		// an included item, the same instance or an equal one, an excluded one, one not in the model, the null item or null
		private Row selectTarget() {
			int which = random.nextInt(6);
			List<Row> includedRows = reference.included();
			List<Row> excludedRows = reference.excluded();
			if (which == 0 && !includedRows.isEmpty()) {
				return includedRows.get(random.nextInt(includedRows.size()));
			}
			if (which == 1 && !includedRows.isEmpty()) {
				return fresh(includedRows.get(random.nextInt(includedRows.size())).key);
			}
			if (which == 2 && !excludedRows.isEmpty()) {
				return excludedRows.get(random.nextInt(excludedRows.size()));
			}
			if (which == 3) {
				int key = newKey();
				if (key >= 0) {
					return fresh(key);
				}
			}
			if (which == 4 && reference.nullItem != null) {
				return NULL_ROW;
			}

			return null;
		}

		// rows of the model, or not, replaced mostly by an equal instance, sometimes by a key not in the model, never by
		// the key of another row in the model, which would make two equal items
		private Map<Row, Row> replacements(int count) {
			Map<Row, Row> replacements = new LinkedHashMap<>();
			Set<Integer> used = new HashSet<>();
			for (int i = 0; i < count; i++) {
				Row original = modelRow() != null && random.nextInt(8) > 0 ? (random.nextBoolean() ? modelRow() : fresh(modelRow().key)) : randomRow();
				if (random.nextInt(6) == 0 && reference.selected != null) {
					original = random.nextBoolean() ? reference.selected : fresh(reference.selected.key);
				}
				if (!replacements.containsKey(original) && !used.contains(original.key)) {
					Row replacement = null;
					if (random.nextInt(20) < 14) {
						replacement = fresh(original.key);
					}
					else {
						int key = newKey();
						if (key >= 0 && !used.contains(key)) {
							replacement = fresh(key);
						}
					}
					if (replacement != null) {
						used.add(original.key);
						used.add(replacement.key);
						replacements.put(original, replacement);
					}
				}
			}
			if (replacements.isEmpty()) {
				replacements.put(randomRow(), randomRow());
			}

			return replacements;
		}

		private void perform(String name, Runnable operation, Runnable rule) {
			log.add(name);
			List<Row> includedBefore = reference.included();
			List<Row> excludedBefore = reference.excluded();
			List<Row> itemsBefore = new ArrayList<>(reference.items);
			Row selectedBefore = reference.selected;
			Row selectedItemBefore = reference.selectedItem();
			rule.run();
			included = excluded = added = item = changing = contentsEvents = selectionEvents = itemSelected = itemDeselected = 0;
			addedItems.clear();
			errors.clear();
			itemSaw.clear();
			includedSaw.clear();
			includedSawSelection.clear();
			operation.run();
			if (!errors.isEmpty()) {
				throw new AssertionError(errors.get(0));
			}
			checkListeners(name);
			checkItems();
			checkSelection();
			checkNotifications(name, includedBefore, excludedBefore, itemsBefore, selectedBefore);
			if (swingModel != null) {
				checkSwing();
			}
			if (comboBox != null) {
				checkComboBox(selectedItemBefore);
			}
		}

		// what a listener saw, the mutation complete and the selection updated, against what the step left
		private void checkListeners(String name) {
			List<Row> finalIncluded = model.items().included().get();
			Row finalSelected = model.selection().item().get();
			if (included == 1) {
				if (includedSawSelection.get(0) != finalSelected) {
					throw new AssertionError("included() notified with the selection " + includedSawSelection.get(0) + ", then " + finalSelected);
				}
				if (!same(includedSaw.get(0), finalIncluded)) {
					throw new AssertionError("included() notified with " + includedSaw.get(0) + ", then " + finalIncluded);
				}
			}
			//clear() clears the selection first, so that a veto stops it before anything changes
			if (!name.startsWith("clear")) {
				for (List<Row> saw : itemSaw) {
					if (!same(saw, finalIncluded)) {
						throw new AssertionError("item() notified with the included " + saw + ", then " + finalIncluded);
					}
				}
			}
		}

		private void checkItems() {
			if (!same(new ArrayList<>(model.items().get()), reference.items)) {
				throw new AssertionError("items " + model.items().get() + ", expected " + reference.items);
			}
			List<Row> expectedIncluded = reference.included();
			IncludedItems<Row> modelIncluded = model.items().included();
			if (!same(modelIncluded.get(), expectedIncluded)) {
				throw new AssertionError("included " + modelIncluded.get() + ", expected " + expectedIncluded);
			}
			if (modelIncluded.size() != expectedIncluded.size()) {
				throw new AssertionError("included size " + modelIncluded.size() + ", expected " + expectedIncluded.size());
			}
			for (int i = 0; i < expectedIncluded.size(); i++) {
				if (modelIncluded.get(i) != expectedIncluded.get(i) || modelIncluded.indexOf(expectedIncluded.get(i)) != i) {
					throw new AssertionError("included get(" + i + ") " + modelIncluded.get(i) + ", indexOf " + modelIncluded.indexOf(expectedIncluded.get(i)));
				}
			}
			//no order promised for the excluded items
			if (!sameMembers(new ArrayList<>(model.items().excluded().get()), reference.excluded())) {
				throw new AssertionError("excluded " + model.items().excluded().get() + ", expected " + reference.excluded());
			}
			if (model.items().size() != reference.items.size()) {
				throw new AssertionError("size " + model.items().size() + ", expected " + reference.items.size());
			}
			if (model.items().cleared() != reference.cleared) {
				throw new AssertionError("cleared " + model.items().cleared() + ", expected " + reference.cleared);
			}
		}

		private void checkSelection() {
			if (model.selection().item().get() != reference.selected) {
				throw new AssertionError("selected " + model.selection().item().get() + ", expected " + reference.selected);
			}
			if (model.selection().present().is() != (reference.selected != null)) {
				throw new AssertionError("present " + model.selection().present().is());
			}
			if (model.selectedItem() != reference.selectedItem()) {
				throw new AssertionError("selectedItem() " + model.selectedItem() + ", expected " + reference.selectedItem());
			}
		}

		private void checkNotifications(String name, List<Row> includedBefore, List<Row> excludedBefore,
																		List<Row> itemsBefore, Row selectedBefore) {
			List<Row> includedAfter = reference.included();
			List<Row> excludedAfter = reference.excluded();
			if (included > 1 || excluded > 1 || added > 1 || item > 1 || changing > 1) {
				throw new AssertionError("notified more than once: included() " + included + ", excluded() " + excluded
								+ ", added() " + added + ", item() " + item + ", changing() " + changing);
			}
			if (!same(includedBefore, includedAfter) && included == 0) {
				throw new AssertionError("included() not notified, " + includedBefore + " to " + includedAfter);
			}
			if (!sameMembers(excludedBefore, excludedAfter) && excluded == 0) {
				throw new AssertionError("excluded() not notified, " + excludedBefore + " to " + excludedAfter);
			}
			//the new items included by add(), an item replacing an equal one not an addition
			List<Row> expectedAdded = new ArrayList<>();
			if (name.startsWith("add")) {
				for (Row row : reference.items) {
					if (!itemsBefore.contains(row) && reference.passes(row)) {
						expectedAdded.add(row);
					}
				}
			}
			if (!sameMembers(addedItems, expectedAdded)) {
				throw new AssertionError("added() with " + addedItems + ", expected " + expectedAdded);
			}
			if (selectedBefore != reference.selected && item == 0) {
				throw new AssertionError("item() not notified, " + selectedBefore + " to " + reference.selected);
			}
			boolean selectionChanges = !Objects.equals(selectedBefore, reference.selected);
			if (selectionChanges && changing == 0) {
				throw new AssertionError("changing() not notified, " + selectedBefore + " to " + reference.selected);
			}
			//another instance of the selected item is no change of the selection
			if (!selectionChanges && changing > 0 && !name.startsWith("vetoed")) {
				throw new AssertionError("changing() notified, the selection " + selectedBefore + " as it was, " + reference.selected);
			}
		}

		private void checkSwing() {
			List<Row> elements = reference.elements();
			if (swingModel.getSize() != elements.size()) {
				throw new AssertionError("getSize() " + swingModel.getSize() + ", expected " + elements.size());
			}
			for (int i = 0; i < elements.size(); i++) {
				if (swingModel.getElementAt(i) != elements.get(i)) {
					throw new AssertionError("getElementAt(" + i + ") " + swingModel.getElementAt(i) + ", expected " + elements.get(i));
				}
			}
			if (swingModel.getSelectedItem() != reference.selectedItem()) {
				throw new AssertionError("getSelectedItem() " + swingModel.getSelectedItem() + ", expected " + reference.selectedItem());
			}
			if (contentsEvents != included || selectionEvents != item) {
				throw new AssertionError(contentsEvents + " contents events for " + included + " included() notifications, "
								+ selectionEvents + " selection events for " + item + " item() notifications");
			}
		}

		private void checkComboBox(Row selectedItemBefore) {
			Row selectedItem = reference.selectedItem();
			if (comboBox.getSelectedItem() != selectedItem) {
				throw new AssertionError("comboBox.getSelectedItem() " + comboBox.getSelectedItem() + ", expected " + selectedItem);
			}
			if (!Objects.equals(comboBox.reminder(), selectedItem)) {
				throw new AssertionError("the combo box remembers " + comboBox.reminder() + " selected, the model " + selectedItem);
			}
			int expectedIndex = selectedItem == null ? -1 : reference.elements().indexOf(selectedItem);
			if (comboBox.getSelectedIndex() != expectedIndex) {
				throw new AssertionError("comboBox.getSelectedIndex() " + comboBox.getSelectedIndex() + ", expected " + expectedIndex);
			}
			boolean changed = !Objects.equals(selectedItemBefore, selectedItem);
			int expectedDeselected = changed && selectedItemBefore != null ? 1 : 0;
			int expectedSelected = changed && selectedItem != null ? 1 : 0;
			if (itemSelected != expectedSelected || itemDeselected != expectedDeselected) {
				throw new AssertionError(itemDeselected + " DESELECTED and " + itemSelected + " SELECTED item events, expected "
								+ expectedDeselected + " and " + expectedSelected + ", " + selectedItemBefore + " to " + selectedItem);
			}
		}

		private final class ListEvents implements ListDataListener {

			@Override
			public void intervalAdded(ListDataEvent event) {
				errors.add("intervalAdded " + event);
			}

			@Override
			public void intervalRemoved(ListDataEvent event) {
				errors.add("intervalRemoved " + event);
			}

			@Override
			public void contentsChanged(ListDataEvent event) {
				if (event.getIndex0() == -1 && event.getIndex1() == -1) {
					selectionEvents++;
				}
				else if (event.getIndex0() == 0 && event.getIndex1() == Integer.MAX_VALUE) {
					contentsEvents++;
				}
				else {
					errors.add("contentsChanged " + event.getIndex0() + ".." + event.getIndex1());
				}
			}
		}
	}

	/**
	 * A combo box revealing the item it remembers as selected, which its item events are based on.
	 */
	private static final class Combo extends JComboBox<Row> {

		private Combo(SwingFilterComboBoxModel<Row> model) {
			super(model);
		}

		private Object reminder() {
			return selectedItemReminder;
		}
	}

	private static boolean same(List<Row> first, List<Row> second) {
		if (first.size() != second.size()) {
			return false;
		}
		for (int i = 0; i < first.size(); i++) {
			if (first.get(i) != second.get(i)) {
				return false;
			}
		}

		return true;
	}

	private static boolean sameMembers(List<Row> first, List<Row> second) {
		if (first.size() != second.size()) {
			return false;
		}
		Set<Row> identity = Collections.newSetFromMap(new IdentityHashMap<>());
		identity.addAll(first);
		for (Row row : second) {
			if (!identity.contains(row)) {
				return false;
			}
		}

		return true;
	}
}
