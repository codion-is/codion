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
package is.codion.common.model.component.combobox;

import is.codion.common.model.CancelException;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.item.Item;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static is.codion.common.utilities.item.Item.item;
import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

public final class DefaultFilterComboBoxModelTest {

	private FilterComboBoxModel<String> testModel;

	private static final String NULL = "nullitem";
	private static final String ANNA = "anna";
	private static final String KALLI = "kalli";
	private static final String SIGGI = "siggi";
	private static final String TOMAS = "tomas";
	private static final String BJORN = "björn";

	private static final List<String> ITEMS = asList(ANNA, KALLI, SIGGI, TOMAS, BJORN);

	@Test
	void validation() {
		assertThrows(IllegalArgumentException.class, () -> FilterComboBoxModel.builder()
						.items(asList(ANNA, TOMAS, BJORN))
						.validator(value -> !value.equals(ANNA))
						.build());

		FilterComboBoxModel<String> comboBoxModel = FilterComboBoxModel.builder()
						.items(asList(ANNA, TOMAS, BJORN))
						.validator(value -> !value.equals(SIGGI))
						.build();
		assertThrows(IllegalArgumentException.class, () -> comboBoxModel.items().add(SIGGI));
		// Validated before any is added: KALLI is not in
		assertThrows(IllegalArgumentException.class, () -> comboBoxModel.items().add(asList(KALLI, SIGGI)));
		assertFalse(comboBoxModel.items().contains(KALLI));
		// The selection likewise
		assertThrows(IllegalArgumentException.class, () -> comboBoxModel.selection().item().set(SIGGI));
		comboBoxModel.selection().item().set(KALLI);
		assertEquals(KALLI, comboBoxModel.selection().item().get());

		Map<String, String> replace = new HashMap<>();
		replace.put(ANNA, SIGGI);

		assertThrows(IllegalArgumentException.class, () -> comboBoxModel.items().replace(replace));
	}

	@Test
	void sorting() {
		String first = "ari";
		String second = "ári";
		String third = "eg";
		String fourth = "ég";
		String fifth = "inn";
		String sixth = "ínn";
		String seventh = "oli";
		String eigtht = "óli";

		FilterComboBoxModel<String> comboBoxModel = FilterComboBoxModel.builder()
						.items(asList(eigtht, fourth, seventh, second, first, fifth, sixth, third))
						.build();

		assertEquals(0, comboBoxModel.items().included().indexOf(first));
		assertEquals(1, comboBoxModel.items().included().indexOf(second));
		assertEquals(2, comboBoxModel.items().included().indexOf(third));
		assertEquals(3, comboBoxModel.items().included().indexOf(fourth));
		assertEquals(4, comboBoxModel.items().included().indexOf(fifth));
		assertEquals(5, comboBoxModel.items().included().indexOf(sixth));
		assertEquals(6, comboBoxModel.items().included().indexOf(seventh));
		assertEquals(7, comboBoxModel.items().included().indexOf(eigtht));
	}

	@Test
	void testRefreshClear() {
		testModel.items().refresh();
		assertEquals(5, testModel.items().included().size());
		testModel.items().clear();
		assertEquals(0, testModel.items().included().size());
		assertTrue(testModel.items().nullable());
		assertTrue(testModel.items().cleared());
	}

	@Test
	void testSelection() {
		AtomicInteger selectionChangedCounter = new AtomicInteger();
		Consumer<String> selectionConsumer = selectedItem -> selectionChangedCounter.incrementAndGet();
		testModel.selection().item().addConsumer(selectionConsumer);
		testModel.selection().item().set(BJORN);
		assertEquals(1, selectionChangedCounter.get());
		testModel.selection().item().set(null);
		assertEquals(2, selectionChangedCounter.get());
		testModel.selection().item().set(NULL);
		assertEquals(2, selectionChangedCounter.get());
		testModel.selection().item().set(BJORN);
		assertEquals(3, selectionChangedCounter.get());
		assertEquals(BJORN, testModel.selectedItem());
		assertEquals(BJORN, testModel.selection().item().get());
		assertTrue(testModel.selection().present().is());
		testModel.selection().item().set(null);
		assertFalse(testModel.selection().present().is());
		assertEquals(4, selectionChangedCounter.get());
		assertEquals(NULL, testModel.selectedItem());
		assertFalse(testModel.selection().present().is());
		assertNull(testModel.selection().item().get());
		testModel.selection().item().set(SIGGI);
		testModel.items().clear();
		assertEquals(6, selectionChangedCounter.get());
		testModel.selection().item().removeConsumer(selectionConsumer);
	}

	@Test
	void filterWithSelection() {
		Predicate<String> hideBjorn = item -> !item.equals(BJORN);

		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(ITEMS)
						.nullItem(NULL)
						.filterSelected(true)
						.selectedItem(BJORN)
						.build();
		assertTrue(model.selection().item().is(BJORN));
		model.items().included().predicate().set(hideBjorn);
		assertEquals(NULL, model.selectedItem());
		assertNull(model.selection().item().get());

		model = FilterComboBoxModel.builder()
						.items(ITEMS)
						.nullItem(NULL)
						.filterSelected(false)
						.selectedItem(BJORN)
						.build();
		model.items().included().predicate().set(hideBjorn);
		assertNotNull(model.selectedItem());
		assertEquals(BJORN, model.selection().item().get());
	}

	@Test
	void includePredicate() {
		testModel.items().included().predicate().set(item -> false);
		assertEquals(0, testModel.items().included().size());
		testModel.items().included().predicate().set(item -> true);
		assertEquals(5, testModel.items().included().size());
		testModel.items().included().predicate().set(item -> !item.equals(ANNA));
		assertEquals(4, testModel.items().included().size());
		assertFalse(testModel.items().included().contains(ANNA));
		assertTrue(testModel.items().excluded().contains(ANNA));
		testModel.items().included().predicate().set(item -> item.equals(ANNA));
		assertEquals(1, testModel.items().included().size());
		assertTrue(testModel.items().included().contains(ANNA));

		assertEquals(1, testModel.items().included().size());
		assertEquals(4, testModel.items().excluded().size());
		assertEquals(5, testModel.items().get().size());

		testModel.items().add(BJORN);//already contained
		assertEquals(4, testModel.items().excluded().size());

		assertFalse(testModel.items().included().contains(BJORN));
		assertTrue(testModel.items().contains(BJORN));
	}

	@Test
	void remove() {
		//remove excluded item
		testModel.items().included().predicate().set(item -> !item.equals(BJORN));
		testModel.items().remove(BJORN);
		testModel.items().included().predicate().clear();
		assertFalse(testModel.items().included().contains(BJORN));

		testModel.selection().item().set(SIGGI);
		//remove included item
		testModel.items().remove(asList(KALLI, SIGGI));
		assertNull(testModel.selection().item().get());
		assertFalse(testModel.items().included().contains(KALLI));
		assertFalse(testModel.items().included().contains(SIGGI));
	}

	@Test
	void removeByPredicate() {
		testModel.items().included().predicate().set(item -> !item.startsWith("t"));
		//the null item is no item, the predicate never sees it
		testModel.items().remove(item -> item.contains("n"));
		assertEquals(3, testModel.items().size());
		assertEquals(1, testModel.items().excluded().size());
		assertEquals(2, testModel.items().included().size());
	}

	@Test
	void add() {
		testModel.items().clear();
		//add excluded item
		testModel.items().included().predicate().set(item -> !item.equals(BJORN));
		testModel.items().add(BJORN);
		assertFalse(testModel.items().included().contains(BJORN));

		//add included items
		testModel.items().add(asList(KALLI, SIGGI));
		assertTrue(testModel.items().included().contains(KALLI));
		assertTrue(testModel.items().included().contains(SIGGI));

		testModel.items().included().predicate().clear();
		assertTrue(testModel.items().included().contains(BJORN));
	}

	@Test
	void replace() {
		String bjorninn = "bjorninn";
		testModel.selection().item().set(BJORN);
		testModel.items().replace(BJORN, bjorninn);
		assertSame(bjorninn, testModel.selection().item().get());

		String test = "test";
		testModel.items().replace("none", test);
		assertFalse(testModel.items().included().contains(test));

		testModel.items().refresh();
		testModel.selection().item().set(bjorninn);
		testModel.items().included().predicate().set(item -> !item.equals(bjorninn));
		assertFalse(testModel.items().included().contains(bjorninn));
		testModel.items().replace(bjorninn, BJORN);
		assertSame(BJORN, testModel.selection().item().get());
		assertTrue(testModel.items().contains(BJORN));
		assertTrue(testModel.items().included().contains(BJORN));

		testModel.items().refresh();
		//ANNA, KALLI, SIGGI, TOMAS, BJORN
		String karl = "karl";
		String bjorn = "bjorn";
		//replace KALLI with karl and BJORN with bjorn
		Map<String, String> replacements = new HashMap<>();
		replacements.put(KALLI, karl);
		replacements.put(BJORN, bjorn);

		testModel.items().replace(replacements);
		assertFalse(testModel.items().contains(KALLI));
		assertTrue(testModel.items().contains(karl));
		assertFalse(testModel.items().contains(BJORN));
		assertTrue(testModel.items().contains(bjorn));
		//the replace(Map) overload must also update the selected item (BJORN was selected, replaced with bjorn)
		assertSame(bjorn, testModel.selection().item().get());

		//filter karl and BJORN and replace karl and bjorn with KALLI an BJORN
		testModel.items().included().predicate().set(testRow -> testRow != karl && testRow != BJORN);
		replacements.clear();
		replacements.put(karl, KALLI);
		replacements.put(bjorn, BJORN);

		testModel.items().replace(replacements);
		assertTrue(testModel.items().contains(KALLI));
		assertTrue(testModel.items().included().contains(KALLI));
		assertFalse(testModel.items().contains(karl));
		assertTrue(testModel.items().contains(BJORN));
		assertTrue(testModel.items().excluded().contains(BJORN));
		assertFalse(testModel.items().contains(bjorn));
	}

	@Test
	void events() {
		AtomicInteger includedCounter = new AtomicInteger();

		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(ITEMS)
						.nullItem(NULL)
						.build();
		model.items().included().addListener(includedCounter::incrementAndGet);
		model.items().included().predicate().set(item -> !item.equals(BJORN));

		assertEquals(1, includedCounter.get());

		model.items().clear();
		assertEquals(2, includedCounter.get());

		model.items().add(BJORN);//excluded
		assertEquals(2, includedCounter.get());

		model.items().add(ANNA);//included
		assertEquals(3, includedCounter.get());

		model.items().add(asList(KALLI, SIGGI));//included, notified once
		assertEquals(4, includedCounter.get());

		model.items().remove(BJORN);//excluded
		assertEquals(4, includedCounter.get());

		model.items().add(asList(BJORN, TOMAS));//excluded and included
		assertEquals(5, includedCounter.get());

		model.items().included().predicate().clear();
		assertEquals(6, includedCounter.get());
	}

	@Test
	void setNullValueString() {
		assertTrue(testModel.items().nullable());
		assertFalse(testModel.items().included().contains(null));
		testModel.items().refresh();
		assertEquals(5, testModel.items().included().size());
		testModel.selection().item().set(null);
		assertEquals(NULL, testModel.selectedItem());
		assertNull(testModel.selection().item().get());
		testModel.selection().item().set(NULL);
		assertEquals(NULL, testModel.selectedItem());
		assertNull(testModel.selection().item().get());
	}

	@Test
	void nullItem() {
		List<String> strings = emptyList();
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(strings)
						.build();
		assertFalse(model.items().contains(null));
		model = FilterComboBoxModel.builder()
						.items(strings)
						.nullable(true)
						.build();
		assertTrue(model.items().nullable());
		assertFalse(model.items().contains(null));
		model = FilterComboBoxModel.builder()
						.items(strings)
						.nullItem("-")
						.build();
		assertTrue(model.items().nullable());
		assertFalse(model.items().contains(null));
		assertEquals("-", model.selectedItem());
		model.selection().item().set("-");
		assertNull(model.selection().item().get());
	}

	@Test
	void selector() {
		Value<Character> selectorValue = testModel.selector(item -> item.charAt(0));
		assertNull(selectorValue.get());
		testModel.selection().item().set(ANNA);
		assertEquals('a', selectorValue.get());
		selectorValue.set('k');
		assertEquals(KALLI, testModel.selectedItem());
		selectorValue.clear();
		assertNull(testModel.selection().item().get());
		selectorValue.set('k');
		// no item has the value
		selectorValue.set('x');
		assertNull(testModel.selection().item().get());
		assertNull(selectorValue.get());
		testModel.selection().item().set(BJORN);
		assertEquals('b', selectorValue.get());
		testModel.selection().item().set(null);
		assertNull(selectorValue.get());
		// a filtered item
		testModel.items().included().predicate().set(item -> !item.equals(SIGGI));
		selectorValue.set('s');
		assertEquals(SIGGI, testModel.selectedItem());
		assertEquals('s', selectorValue.get());
	}

	@Test
	void setContentsSelectedItem() {
		class Data {
			final int id;
			final String data;

			Data(int id, String data) {
				this.id = id;
				this.data = data;
			}

			@Override
			public boolean equals(Object o) {
				if (this == o) {
					return true;
				}
				if (o == null || getClass() != o.getClass()) {
					return false;
				}

				return id == ((Data) o).id;
			}
		}
		List<Data> items = asList(new Data(1, "1"), new Data(2, "2"), new Data(3, "3"));

		FilterComboBoxModel<Data> model = FilterComboBoxModel.builder()
						.items(items)
						.selectedItem(items.get(1))
						.build();
		assertEquals("2", model.selection().item().getOrThrow().data);

		items = asList(new Data(1, "1"), new Data(2, "22"), new Data(3, "3"));

		model.items().set(items);
		assertEquals("22", model.selection().item().getOrThrow().data);
	}

	@Test
	void items() {
		List<Integer> values = asList(0, 1, 2);
		FilterComboBoxModel<Integer> model = FilterComboBoxModel.builder()
						.items(() -> values)
						.refresh(true)
						.build();
		assertEquals(values.size(), model.items().get().size());
		assertTrue(values.containsAll(model.items().get()));
	}

	@Test
	void testItemComboBox() {
		Item<Integer> nullItem = item(null, "");
		Item<Integer> aOne = item(1, "AOne");
		Item<Integer> bTwo = item(2, "BTwo");
		Item<Integer> cThree = item(3, "CThree");
		Item<Integer> dFour = item(4, "DFour");

		List<Item<Integer>> items = asList(nullItem, cThree, bTwo, aOne, dFour);

		assertThrows(IllegalArgumentException.class, () -> FilterComboBoxModel.builder()
						.items(items)
						.selectedValue(5));

		FilterComboBoxModel<Item<Integer>> model = FilterComboBoxModel.builder()
						.items(items)
						.sorted(true)
						.selectedValue(3)
						.build();

		assertEquals(-1, model.items().included().indexOf(null));
		assertEquals(0, model.items().included().indexOf(aOne));
		assertEquals(1, model.items().included().indexOf(bTwo));
		assertEquals(2, model.items().included().indexOf(cThree));
		assertEquals(3, model.items().included().indexOf(dFour));
		assertEquals(3, model.selection().item().get().get());

		model.items().refresh();

		assertEquals(-1, model.items().included().indexOf(null));
		assertEquals(0, model.items().included().indexOf(aOne));
		assertEquals(1, model.items().included().indexOf(bTwo));
		assertEquals(2, model.items().included().indexOf(cThree));
		assertEquals(3, model.items().included().indexOf(dFour));

		FilterComboBoxModel<Item<Integer>> unsortedModel = FilterComboBoxModel.builder()
						.items(items)
						.build();

		assertEquals(-1, unsortedModel.items().included().indexOf(null));
		assertEquals(0, unsortedModel.items().included().indexOf(cThree));
		assertEquals(1, unsortedModel.items().included().indexOf(bTwo));
		assertEquals(2, unsortedModel.items().included().indexOf(aOne));
		assertEquals(3, unsortedModel.items().included().indexOf(dFour));
	}

	@Test
	void itemComboBoxNoSelection() {
		Item<Integer> nullItem = item(null, "-");
		Item<Integer> one = item(1, "One");
		// null for none, replacing a selection set before
		FilterComboBoxModel<Item<Integer>> model = FilterComboBoxModel.builder()
						.items(asList(one))
						.selectedItem(one)
						.selectedItem(null)
						.build();
		assertNull(model.selection().item().get());
		model = FilterComboBoxModel.builder()
						.items(asList(one))
						.selectedValue(1)
						.selectedValue(null)
						.build();
		assertNull(model.selection().item().get());
		// the null item representing none, if any
		model = FilterComboBoxModel.builder()
						.items(asList(nullItem, one))
						.selectedValue(1)
						.selectedValue(null)
						.build();
		assertNull(model.selection().item().get());
		assertEquals(nullItem, model.selectedItem());
	}

	@Test
	void itemComboBoxCurrentItems() {
		FilterComboBoxModel<Item<Integer>> model = FilterComboBoxModel.builder()
						.items(asList(item(1, "one"), item(2, "two")))
						.selectedValue(2)
						.build();
		assertEquals("two", model.selection().item().getOrThrow().caption());
		//an item added after building
		Item<Integer> three = item(3, "three");
		model.items().add(three);
		model.selection().item().set(item(3, "drei"));
		assertSame(three, model.selection().item().get());
		//the items replaced, selected as they are now
		Item<Integer> uno = item(1, "uno");
		model.items().set(asList(item(4, "four"), uno));
		model.selection().item().set(item(1, "one"));
		assertSame(uno, model.selection().item().get());
		//an item not among them selects none
		model.selection().item().set(item(2, "two"));
		assertNull(model.selection().item().get());
	}

	@Test
	void addItemNotDuplicatedAcrossPartitions() {
		//F7g: an item lingering in excluded whose stateful predicate flips must not end up in both partitions
		boolean[] hideKalli = {true};
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(asList(ANNA, KALLI))
						.build();
		model.items().included().predicate().set(item -> !(hideKalli[0] && item.equals(KALLI)));
		assertTrue(model.items().excluded().contains(KALLI));

		//external state changes so KALLI now passes, without a predicate.set(), then re-add it
		hideKalli[0] = false;
		model.items().add(KALLI);
		assertTrue(model.items().included().contains(KALLI));
		assertFalse(model.items().excluded().contains(KALLI));
	}

	@Test
	void removeLastItemClearsSelection() {
		//F7h: removing the selected last item with no null item must clear the selection, not leave it stale
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(asList(ANNA))
						.build();
		model.selection().item().set(ANNA);
		assertEquals(ANNA, model.selectedItem());

		model.items().remove(ANNA);
		assertNull(model.selectedItem());
		assertNull(model.selection().item().get());
	}

	@Test
	void nullableFalseClearsNullItem() {
		//F7i: nullItem(x) followed by nullable(false) must not leave a phantom null item
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(ITEMS)
						.nullItem(NULL)
						.nullable(false)
						.build();
		assertFalse(model.items().nullable());
		assertNull(model.items().nullItem());
		assertNull(model.selectedItem());
	}

	@Test
	void nullableIndexes() {
		//the null item has no index, the included items indexed without it
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(asList(ANNA, KALLI))
						.nullable(true)
						.build();
		assertEquals(2, model.items().included().size());
		assertEquals(ANNA, model.items().included().get(0));
		assertEquals(KALLI, model.items().included().get(1));
		assertEquals(0, model.items().included().indexOf(ANNA));
		assertEquals(1, model.items().included().indexOf(KALLI));
		assertEquals(-1, model.items().included().indexOf(null));
		assertThrows(IndexOutOfBoundsException.class, () -> model.items().included().get(-1));
		assertThrows(IndexOutOfBoundsException.class, () -> model.items().included().get(2));
		//nor is it among the items, null being selectable is what nullable() says
		assertFalse(model.items().included().contains(null));
		assertFalse(model.items().contains(null));
	}

	@Test
	void filterKeepsNaturalOrder() {
		//an unsorted model keeps the order of its items through filtering, the included and excluded ones in natural order
		List<String> items = asList(TOMAS, ANNA, SIGGI, KALLI, BJORN);
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(items)
						.comparator(null)
						.nullable(true)
						.build();
		model.items().included().predicate().set(item -> !item.equals(ANNA) && !item.equals(KALLI));
		assertEquals(asList(TOMAS, SIGGI, BJORN), model.items().included().get());
		assertEquals(items, model.items().get());
		model.items().included().predicate().set(item -> !item.equals(TOMAS) && !item.equals(SIGGI));
		assertEquals(asList(ANNA, KALLI, BJORN), model.items().included().get());
		assertEquals(asList(TOMAS, SIGGI), model.items().excluded().get());
		model.items().included().predicate().clear();
		assertEquals(items, model.items().included().get());
	}

	@Test
	void addAndReplaceKeepNaturalOrder() {
		//a new item goes last, an item included again goes back to its natural position
		boolean[] hideSiggi = {true};
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(asList(ANNA, KALLI, SIGGI))
						.comparator(null)
						.build();
		model.items().add(TOMAS);
		assertEquals(asList(ANNA, KALLI, SIGGI, TOMAS), model.items().included().get());
		model.items().included().predicate().set(item -> !item.equals(KALLI) && !(hideSiggi[0] && item.equals(SIGGI)));
		assertEquals(asList(ANNA, TOMAS), model.items().included().get());

		//an excluded item replaced by one passing the predicate
		String karl = "karl";
		model.items().replace(KALLI, karl);
		assertEquals(asList(ANNA, karl, TOMAS), model.items().included().get());

		//an excluded item added again, its stateful predicate having flipped without predicate.set()
		hideSiggi[0] = false;
		model.items().add(SIGGI);
		assertEquals(asList(ANNA, karl, SIGGI, TOMAS), model.items().included().get());
		assertEquals(asList(ANNA, karl, SIGGI, TOMAS), model.items().get());

		model.items().remove(karl);
		model.items().included().predicate().clear();
		assertEquals(asList(ANNA, SIGGI, TOMAS), model.items().included().get());
	}

	@Test
	void sortedFilterCycle() {
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(asList(TOMAS, ANNA, SIGGI, KALLI))
						.build();
		model.items().included().predicate().set(item -> !item.equals(ANNA));
		model.items().add(BJORN);
		model.items().included().predicate().clear();
		assertEquals(asList(ANNA, BJORN, KALLI, SIGGI, TOMAS), model.items().included().get());
		assertEquals(asList(TOMAS, ANNA, SIGGI, KALLI, BJORN), model.items().get());
	}

	@Test
	void removeNotifiesWithTheSelectionMoved() {
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(asList(ANNA, KALLI, SIGGI))
						.build();
		model.selection().item().set(KALLI);
		List<String> selected = new ArrayList<>();
		model.items().included().addListener(() -> selected.add(model.selection().item().get()));
		model.items().remove(KALLI);
		//the selection moved to the first item left before the included items notify
		assertEquals(singletonList(ANNA), selected);
	}

	@Test
	void replaceSelectsTheItemsComplete() {
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(asList(ANNA, KALLI, SIGGI))
						.build();
		model.selection().item().set(SIGGI);
		List<List<String>> included = new ArrayList<>();
		model.selection().item().addListener(() -> included.add(model.items().included().get()));
		//not a name starting with aa, which Norwegian and Danish sort last, as the letter å
		model.items().replace(SIGGI, "adam");
		//the replacement sorted before the selection notifies
		assertEquals(singletonList(asList("adam", ANNA, KALLI)), included);
	}

	@Test
	void replaceExcludedFilterSelected() {
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(asList(ANNA, KALLI))
						.filterSelected(true)
						.build();
		model.items().included().predicate().set(item -> !item.startsWith("x"));
		model.selection().item().set(KALLI);
		model.items().replace(KALLI, "xkalli");
		assertTrue(model.items().excluded().contains("xkalli"));
		assertNull(model.selection().item().get());
	}

	@Test
	void refreshExcludedSelected() {
		List<Item<Integer>> items = new ArrayList<>(asList(item(1, "one"), item(2, "two")));
		FilterComboBoxModel<Item<Integer>> model = FilterComboBoxModel.builder()
						.<Item<Integer>>items(() -> new ArrayList<>(items))
						.build();
		model.items().refresher().async().set(false);
		model.items().refresh();
		model.selection().item().set(model.items().included().get(1));
		model.items().included().predicate().set(item -> !Integer.valueOf(2).equals(item.get()));
		Item<Integer> two = item(2, "deux");
		items.set(1, two);
		model.items().refresh();
		//still present, excluded, selected as the refreshed instance
		assertSame(two, model.selection().item().get());
	}

	@Test
	void refreshNotChanging() {
		List<Item<Integer>> items = new ArrayList<>(asList(item(1, "one"), item(2, "two")));
		FilterComboBoxModel<Item<Integer>> model = FilterComboBoxModel.builder()
						.<Item<Integer>>items(() -> new ArrayList<>(items))
						.build();
		model.items().refresher().async().set(false);
		model.items().refresh();
		model.selection().item().set(model.items().included().get(1));
		AtomicInteger itemNotified = new AtomicInteger();
		model.selection().item().addListener(itemNotified::incrementAndGet);
		//a veto, the selection not to change
		model.selection().changing().addListener(() -> {
			throw new CancelException();
		});
		Item<Integer> two = item(2, "deux");
		items.set(1, two);
		//the same item selected, another instance, not a change of the selection
		model.items().refresh();
		assertSame(two, model.selection().item().get());
		assertTrue(model.selection().present().is());
		assertEquals(1, itemNotified.get());
		Item<Integer> deux = item(2, "zwei");
		model.items().replace(two, deux);
		assertSame(deux, model.selection().item().get());
		assertEquals(2, itemNotified.get());
	}

	@Test
	void vetoedSelectionNotifiesTheItems() {
		List<String> items = new ArrayList<>(asList(ANNA, KALLI, SIGGI));
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.<String>items(() -> new ArrayList<>(items))
						.filterSelected(true)
						.build();
		model.items().refresher().async().set(false);
		model.items().refresh();
		AtomicInteger included = new AtomicInteger();
		model.items().included().addListener(included::incrementAndGet);
		AtomicInteger excluded = new AtomicInteger();
		model.items().excluded().addListener(excluded::incrementAndGet);
		AtomicBoolean veto = new AtomicBoolean();
		model.selection().changing().addListener(() -> {
			if (veto.get()) {
				throw new CancelException();
			}
		});
		//each mutation made and notified, the selection change following it vetoed
		model.selection().item().set(KALLI);
		veto.set(true);
		assertThrows(CancelException.class, () -> model.items().remove(KALLI));
		assertFalse(model.items().contains(KALLI));
		assertEquals(1, included.get());

		veto.set(false);
		model.selection().item().set(SIGGI);
		veto.set(true);
		assertThrows(CancelException.class, () -> model.items().replace(SIGGI, TOMAS));
		assertEquals(asList(ANNA, TOMAS), model.items().included().get());
		assertEquals(2, included.get());
		assertEquals(1, excluded.get());

		veto.set(false);
		model.selection().item().set(ANNA);
		veto.set(true);
		//filterSelected, the selected item excluded
		assertThrows(CancelException.class, () -> model.items().included().predicate().set(item -> !item.equals(ANNA)));
		assertEquals(singletonList(TOMAS), model.items().included().get());
		assertEquals(3, included.get());
		assertEquals(2, excluded.get());

		veto.set(false);
		model.items().included().predicate().clear();
		items.remove(ANNA);
		veto.set(true);
		//filterSelected, the selected item no longer among the items
		assertThrows(CancelException.class, () -> model.items().refresh());
		assertEquals(asList(KALLI, SIGGI), model.items().included().get());
		assertEquals(5, included.get());
		assertEquals(4, excluded.get());
	}

	@Test
	void addCollectionOnce() {
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(asList(KALLI, SIGGI))
						.build();
		model.items().included().predicate().set(item -> !item.startsWith("x"));
		AtomicInteger included = new AtomicInteger();
		model.items().included().addListener(included::incrementAndGet);
		AtomicInteger excluded = new AtomicInteger();
		model.items().excluded().addListener(excluded::incrementAndGet);
		List<Collection<String>> added = new ArrayList<>();
		model.items().included().added().addConsumer(added::add);
		model.items().add(asList(TOMAS, "xbob", ANNA, BJORN));
		assertEquals(asList(ANNA, BJORN, KALLI, SIGGI, TOMAS), model.items().included().get());
		assertEquals(1, included.get());
		assertEquals(1, excluded.get());
		assertEquals(singletonList(asList(TOMAS, ANNA, BJORN)), added);
	}

	@Test
	void removeCollectionOnce() {
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(asList(ANNA, KALLI, SIGGI))
						.build();
		model.selection().item().set(KALLI);
		AtomicInteger included = new AtomicInteger();
		model.items().included().addListener(included::incrementAndGet);
		List<String> selected = new ArrayList<>();
		model.selection().item().addConsumer(selected::add);
		model.items().remove(asList(KALLI, ANNA));
		//the first item left selected, not the first one before the rest are removed
		assertEquals(singletonList(SIGGI), selected);
		assertEquals(singletonList(SIGGI), model.items().included().get());
		assertEquals(1, included.get());
	}

	@Test
	void addEqualReplaces() {
		FilterComboBoxModel<Item<Integer>> model = FilterComboBoxModel.builder()
						.<Item<Integer>>items(() -> emptyList())
						.comparator(null)
						.build();
		model.items().set(asList(item(1, "one"), item(2, "two")));
		model.items().included().predicate().set(item -> !item.caption().startsWith("x"));
		model.selection().item().set(model.items().included().get(0));
		AtomicInteger added = new AtomicInteger();
		model.items().included().added().addListener(added::incrementAndGet);
		//an item equal to one in the model replaces it, in its place, selected as it was
		Item<Integer> uno = item(1, "uno");
		model.items().add(uno);
		assertSame(uno, model.items().included().get(0));
		assertSame(uno, model.selection().item().get());
		Item<Integer> xtwo = item(2, "xtwo");
		model.items().add(xtwo);
		assertEquals(singletonList(uno), model.items().included().get());
		assertTrue(model.items().excluded().contains(xtwo));
		Item<Integer> dos = item(2, "dos");
		model.items().add(dos);
		assertEquals(asList(uno, dos), model.items().included().get());
		assertEquals(2, model.items().size());
		//replacements, not additions
		assertEquals(0, added.get());
	}

	@Test
	void replaceRefusesEqualItems() {
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(asList(ANNA, KALLI, SIGGI))
						.build();
		//a replacement equal to another item in the model, or to another replacement, the items distinct
		assertThrows(IllegalArgumentException.class, () -> model.items().replace(ANNA, KALLI));
		Map<String, String> twoEqual = new HashMap<>();
		twoEqual.put(ANNA, TOMAS);
		twoEqual.put(KALLI, TOMAS);
		assertThrows(IllegalArgumentException.class, () -> model.items().replace(twoEqual));
		assertEquals(asList(ANNA, KALLI, SIGGI), model.items().get());
		//swapped, distinct
		Map<String, String> swap = new HashMap<>();
		swap.put(ANNA, KALLI);
		swap.put(KALLI, ANNA);
		model.items().replace(swap);
		assertEquals(asList(KALLI, ANNA, SIGGI), model.items().get());
	}

	@Test
	void replaceTiesInOrder() {
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(singletonList("d1"))
						.comparator(Comparator.comparing(item -> item.charAt(0)))
						.build();
		model.items().add("a2");
		assertEquals(asList("a2", "d1"), model.items().included().get());
		model.items().replace("d1", "a3");
		//equal by the sort, in the order of the items, the replacement where the item it replaced was
		assertEquals(asList("a3", "a2"), model.items().included().get());
	}

	@Test
	void nestedChange() {
		//a listener changing the items again, those after it hearing the current ones alone
		FilterComboBoxModel<String> model = FilterComboBoxModel.builder()
						.items(asList("a", "b", "c"))
						.build();
		model.items().refresh();
		model.items().included().addListener(() -> model.items().remove("c"));
		List<List<String>> included = new ArrayList<>();
		model.items().included().addConsumer(included::add);
		model.items().remove("a");
		assertEquals(singletonList(singletonList("b")), included);

		FilterComboBoxModel<String> filtered = FilterComboBoxModel.builder()
						.items(asList("a", "b", "c"))
						.build();
		filtered.items().refresh();
		filtered.items().excluded().addListener(() -> filtered.items().remove("c"));
		List<Collection<String>> excluded = new ArrayList<>();
		filtered.items().excluded().addConsumer(excluded::add);
		filtered.items().included().predicate().set("a"::equals);
		assertEquals(singletonList(singletonList("b")), excluded);
	}

	@BeforeEach
	void setUp() {
		testModel = FilterComboBoxModel.builder()
						.items(ITEMS)
						.nullItem(NULL)
						.build();
	}

	@AfterEach
	void tearDown() {
		testModel = null;
	}
}
