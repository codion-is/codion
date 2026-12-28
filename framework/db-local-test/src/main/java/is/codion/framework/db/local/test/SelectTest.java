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
package is.codion.framework.db.local.test;

import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.EntityConnection.Values;
import is.codion.framework.db.EntityResultIterator;
import is.codion.framework.db.local.test.TestDomain.AmountCount;
import is.codion.framework.db.local.test.TestDomain.Child;
import is.codion.framework.db.local.test.TestDomain.ChildCount;
import is.codion.framework.db.local.test.TestDomain.CompositeKey;
import is.codion.framework.db.local.test.TestDomain.Parent;
import is.codion.framework.db.local.test.TestDomain.TypeValue;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.OrderBy.NullOrder;
import is.codion.framework.domain.entity.attribute.Column;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static is.codion.framework.db.local.test.Difference.NULLS_LAST;
import static is.codion.framework.db.local.test.TestDatabase.DATABASE;
import static is.codion.framework.domain.entity.OrderBy.ascending;
import static is.codion.framework.domain.entity.OrderBy.descending;
import static is.codion.framework.domain.entity.condition.Condition.all;
import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Which rows a select returns and in what order, and what it computes from them
 */
public final class SelectTest extends AbstractDatabaseTest {

	@Test
	void limitOffset() {
		insertParents(1, 2, 3, 4, 5);
		OrderBy byCode = ascending(Parent.CODE);
		assertEquals(List.of("1", "2"), codes(Select.all(Parent.TYPE).orderBy(byCode).limit(2)));
		assertEquals(List.of("4", "5"), codes(Select.all(Parent.TYPE).orderBy(byCode).offset(3)));
		assertEquals(List.of("2", "3"), codes(Select.all(Parent.TYPE).orderBy(byCode).limit(2).offset(1)));
		assertEquals(List.of("4", "3"), codes(Select.all(Parent.TYPE).orderBy(descending(Parent.CODE)).limit(2).offset(1)));
		assertEquals(List.of("5"), codes(Select.where(Parent.CODE.greaterThan("1")).orderBy(byCode).limit(10).offset(3)));
		assertEquals(List.of(), codes(Select.all(Parent.TYPE).orderBy(byCode).offset(5)));
		// in no order, any of them
		assertEquals(2, codes(Select.all(Parent.TYPE).limit(2)).size());
		assertEquals(2, codes(Select.all(Parent.TYPE).offset(3)).size());
		assertEquals(1, codes(Select.where(Parent.CODE.lessThan("4")).limit(2).offset(2)).size());

		assertEquals(List.of("2", "3"), connection.values(Values.of(Parent.CODE).limit(2).offset(1)));
		assertEquals(2, connection.values(Values.of(Parent.CODE).distinct(false).limit(2)).size());
	}

	@Test
	void order() {
		insertParents(3, 1, 2, 1);
		assertEquals(asList(1, 1, 2, 3), amounts(ascending(Parent.AMOUNT)));
		assertEquals(asList(3, 2, 1, 1), amounts(descending(Parent.AMOUNT)));
		assertEquals(List.of("3", "2", "1", "1"), names(OrderBy.builder().descending(Parent.AMOUNT).ascending(Parent.NAME).build()));
	}

	@Test
	void nullOrderByDefault() {
		insertParents(1, null, 2);
		assertEquals(DATABASE.has(NULLS_LAST) ? asList(1, 2, null) : asList(null, 1, 2), amounts(ascending(Parent.AMOUNT)));
	}

	@Test
	void nullOrder() {
		insertParents(1, null, 2);
		assertEquals(asList(null, 1, 2), amounts(OrderBy.builder().ascending(NullOrder.NULLS_FIRST, Parent.AMOUNT).build()));
		assertEquals(asList(1, 2, null), amounts(OrderBy.builder().ascending(NullOrder.NULLS_LAST, Parent.AMOUNT).build()));
		assertEquals(asList(null, 2, 1), amounts(OrderBy.builder().descending(NullOrder.NULLS_FIRST, Parent.AMOUNT).build()));
		assertEquals(asList(2, 1, null), amounts(OrderBy.builder().descending(NullOrder.NULLS_LAST, Parent.AMOUNT).build()));

		connection.delete(all(Parent.TYPE));
		insertParents(1, null, 2, null, 2);
		assertEquals(asList(1, 2, 2, null, null), amounts(OrderBy.builder().ascending(NullOrder.NULLS_LAST, Parent.AMOUNT).descending(Parent.CODE).build()));
		assertEquals(asList(null, 2, 2), connection.select(Select.all(Parent.TYPE)
						.orderBy(OrderBy.builder().descending(NullOrder.NULLS_FIRST, Parent.AMOUNT).build())
						.offset(1)
						.limit(3)
						.build()).stream()
						.map(parent -> parent.get(Parent.AMOUNT))
						.toList());
	}

	@Test
	void nullOrderIgnoringCase() {
		for (String string : asList("b", null, "A", "c")) {
			connection.insert(ENTITIES.entity(TypeValue.TYPE)
							.with(TypeValue.STRING, string)
							.with(TypeValue.INTEGER, 1)
							.build());
		}
		assertOrder(asList("A", "b", "c", null), OrderBy.builder().ascendingIgnoreCase(NullOrder.NULLS_LAST, TypeValue.STRING).build(), TypeValue.STRING);
		assertOrder(asList(null, "c", "b", "A"), OrderBy.builder().descendingIgnoreCase(NullOrder.NULLS_FIRST, TypeValue.STRING).build(), TypeValue.STRING);
	}

	@Test
	void nullOrderBySubquery() {
		insertParents(1, null, 2);
		connection.select(all(Parent.TYPE)).forEach(parent -> connection.insert(child(parent.get(Parent.ID))));
		assertOrder(asList(1, 2, null), OrderBy.builder().ascending(NullOrder.NULLS_LAST, Child.PARENT_AMOUNT).build(), Child.PARENT_AMOUNT);
		assertOrder(asList(null, 2, 1), OrderBy.builder().descending(NullOrder.NULLS_FIRST, Child.PARENT_AMOUNT).build(), Child.PARENT_AMOUNT);
	}

	@Test
	void nullOrderGrouped() {
		insertParents(1, null, 2, 2, null);
		assertOrder(asList(null, 1, 2), OrderBy.builder().ascending(NullOrder.NULLS_FIRST, AmountCount.AMOUNT).build(), AmountCount.AMOUNT);
		assertOrder(asList(1, 2, null), OrderBy.builder().ascending(NullOrder.NULLS_LAST, AmountCount.AMOUNT).build(), AmountCount.AMOUNT);
		assertOrder(asList(null, 2, 1), OrderBy.builder().descending(NullOrder.NULLS_FIRST, AmountCount.AMOUNT).build(), AmountCount.AMOUNT);
		assertOrder(asList(2, 1, null), OrderBy.builder().descending(NullOrder.NULLS_LAST, AmountCount.AMOUNT).build(), AmountCount.AMOUNT);
		// by an aggregate
		connection.delete(all(Parent.TYPE));
		insertFamilies(1, 3, 2);
		assertOrder(List.of(1L, 2L, 3L), OrderBy.builder().ascending(NullOrder.NULLS_LAST, ChildCount.CHILDREN).build(), ChildCount.CHILDREN);
	}

	@Test
	void orderBySubquery() {
		insertParents(3, 1, 2);
		connection.select(all(Parent.TYPE)).forEach(parent -> connection.insert(child(parent.get(Parent.ID))));
		assertOrder(List.of(1, 2, 3), ascending(Child.PARENT_AMOUNT), Child.PARENT_AMOUNT);
		assertOrder(List.of(3, 2, 1), descending(Child.PARENT_AMOUNT), Child.PARENT_AMOUNT);
		assertOrder(List.of("1", "2", "3"), OrderBy.builder().ascendingIgnoreCase(Child.PARENT_CODE).build(), Child.PARENT_CODE);

		// not among the columns selected
		List<Entity> children = connection.select(Select.all(Child.TYPE)
						.attributes(Child.PARENT_ID)
						.orderBy(OrderBy.builder().descending(Child.PARENT_AMOUNT).ascending(Child.ID).build())
						.limit(2)
						.build());
		assertFalse(children.get(0).contains(Child.PARENT_AMOUNT));
		List<Integer> parentIds = connection.values(Values.of(Parent.ID).distinct(false).orderBy(descending(Parent.AMOUNT)).limit(2));
		assertEquals(parentIds, children.stream().map(child -> child.get(Child.PARENT_ID)).toList());
		assertEquals(parentIds, connection.values(Values.of(Child.PARENT_ID).distinct(false).orderBy(descending(Child.PARENT_AMOUNT)).limit(2)));
	}

	@Test
	void nullOrderOfValues() {
		insertParents(1, null, 2, 2, null);
		assertEquals(asList(null, 1, 2), amountValues(OrderBy.builder().ascending(NullOrder.NULLS_FIRST, Parent.AMOUNT).build()));
		assertEquals(asList(1, 2, null), amountValues(OrderBy.builder().ascending(NullOrder.NULLS_LAST, Parent.AMOUNT).build()));
		assertEquals(asList(null, 2, 1), amountValues(OrderBy.builder().descending(NullOrder.NULLS_FIRST, Parent.AMOUNT).build()));
		assertEquals(asList(2, 1, null), amountValues(OrderBy.builder().descending(NullOrder.NULLS_LAST, Parent.AMOUNT).build()));
	}

	@Test
	void orderIgnoringCase() {
		for (String name : List.of("b", "A", "c", "B2")) {
			Entity parent = parent(name);
			parent.set(Parent.NAME, name);
			connection.insert(parent);
		}
		assertEquals(List.of("A", "b", "B2", "c"), names(OrderBy.builder().ascendingIgnoreCase(Parent.NAME).build()));
		assertEquals(List.of("c", "B2", "b", "A"), names(OrderBy.builder().descendingIgnoreCase(Parent.NAME).build()));
	}

	/**
	 * Distinct, ordered and without null, unless specified
	 */
	@Test
	void values() {
		insertParents(2, 1, null, 2, 3);
		assertEquals(List.of(1, 2, 3), connection.values(Parent.AMOUNT));
		assertEquals(List.of(3, 2, 1), connection.values(Values.of(Parent.AMOUNT).orderBy(descending(Parent.AMOUNT))));
		assertEquals(new HashSet<>(asList(null, 1, 2, 3)), new HashSet<>(connection.values(Values.of(Parent.AMOUNT).nulls(true))));
		assertEquals(4, connection.values(Values.of(Parent.AMOUNT).nulls(true)).size());
		assertEquals(List.of(2, 1, 2, 3), connection.values(Values.of(Parent.AMOUNT).distinct(false).orderBy(ascending(Parent.CODE))));
		assertEquals(List.of(2, 3), connection.values(Values.of(Parent.AMOUNT).where(Parent.AMOUNT.greaterThan(1))));
	}

	@Test
	void grouped() {
		List<Integer> ids = insertFamilies(1, 2, 2, 3);
		List<Entity> counts = connection.select(Select.all(ChildCount.TYPE).orderBy(ascending(ChildCount.PARENT_ID)).build());
		assertEquals(ids, counts.stream().map(count -> count.get(ChildCount.PARENT_ID)).toList());
		assertEquals(List.of(1L, 2L, 2L, 3L), counts.stream().map(count -> count.get(ChildCount.CHILDREN)).toList());
		assertEquals(3, connection.select(Select.having(ChildCount.CHILDREN.greaterThan(1L)).build()).size());
		assertEquals(List.of(3L), connection.select(Select.all(ChildCount.TYPE).orderBy(descending(ChildCount.CHILDREN)).limit(1).build()).stream()
						.map(count -> count.get(ChildCount.CHILDREN))
						.toList());

		assertEquals(4, connection.count(Count.all(ChildCount.TYPE)));
		assertEquals(3, connection.count(Count.having(ChildCount.CHILDREN.greaterThan(1L))));
		assertEquals(1, connection.count(Count.where(ChildCount.PARENT_ID.greaterThan(ids.get(1))).having(ChildCount.CHILDREN.greaterThan(2L))));
		assertEquals(List.of(1L, 2L, 3L), connection.values(ChildCount.CHILDREN));
		assertEquals(List.of(2L, 3L), connection.values(Values.of(ChildCount.CHILDREN).having(ChildCount.CHILDREN.notEqualTo(1L))));
	}

	@Test
	void dependencies() {
		List<Integer> ids = insertFamilies(2, 3, 1);
		List<Entity> parents = connection.select(Parent.ID.in(ids.subList(0, 2)));
		Map<EntityType, Collection<Entity>> dependencies = connection.dependencies(parents);
		assertEquals(Set.of(Child.TYPE), dependencies.keySet());
		assertEquals(5, dependencies.get(Child.TYPE).size());
	}

	/**
	 * The rows as they are read, in batches when their references are selected
	 */
	@Test
	void iterator() {
		insertFamilies(5, 5);
		connection.iteratorBufferSize(3);
		List<String> codes = new ArrayList<>();
		try (EntityResultIterator iterator = connection.iterator(Select.all(Child.TYPE).orderBy(ascending(Child.ID)).build())) {
			while (iterator.hasNext()) {
				codes.add(iterator.next().entity(Child.PARENT_FK).get(Parent.CODE));
			}
			assertFalse(iterator.hasNext());
		}
		assertEquals(10, codes.size());
		assertEquals(2, Set.copyOf(codes).size());
		// left before its end, the connection usable all the same
		try (EntityResultIterator iterator = connection.iterator(Child.ID.isNotNull())) {
			iterator.next();
		}
		assertEquals(10, connection.count(Count.all(Child.TYPE)));
	}

	/**
	 * Some columns only, along with the key
	 */
	@Test
	void attributes() {
		connection.insert(ENTITIES.entity(CompositeKey.TYPE)
						.with(CompositeKey.FIRST_ID, 1)
						.with(CompositeKey.SECOND_ID, "a")
						.with(CompositeKey.NAME, "name")
						.build());
		Entity selected = connection.selectSingle(Select.all(CompositeKey.TYPE).attributes(CompositeKey.NAME).build());
		assertEquals("name", selected.get(CompositeKey.NAME));
		assertEquals("a", selected.get(CompositeKey.SECOND_ID));
		assertFalse(connection.selectSingle(Select.all(CompositeKey.TYPE).exclude(CompositeKey.NAME).build()).contains(CompositeKey.NAME));
	}

	/**
	 * A parent for each amount, its code their order, its name the amount
	 */
	private void insertParents(Integer... amounts) {
		for (int i = 0; i < amounts.length; i++) {
			Entity parent = parent(String.valueOf(i + 1));
			parent.set(Parent.NAME, String.valueOf(amounts[i]));
			parent.set(Parent.AMOUNT, amounts[i]);
			connection.insert(parent);
		}
	}

	/**
	 * @return the ids of the parents, in ascending order, each having the number of children given
	 */
	private List<Integer> insertFamilies(int... children) {
		List<Integer> ids = new ArrayList<>();
		for (int i = 0; i < children.length; i++) {
			Integer id = connection.insert(parent(String.valueOf(i + 1))).get(Parent.ID);
			ids.add(id);
			for (int k = 0; k < children[i]; k++) {
				connection.insert(child(id));
			}
		}

		return ids;
	}

	private List<String> codes(Select.Builder select) {
		return connection.select(select.build()).stream()
						.map(parent -> parent.get(Parent.CODE))
						.toList();
	}

	/**
	 * By a select, and by the values, the nulls included
	 */
	private <T> void assertOrder(List<T> expected, OrderBy orderBy, Column<T> column) {
		assertEquals(expected, connection.select(Select.all(column.entityType())
						.include(column)
						.orderBy(orderBy)
						.build()).stream()
						.map(entity -> entity.get(column))
						.toList());
		assertEquals(expected, connection.values(Values.of(column)
						.nulls(true)
						.orderBy(orderBy)));
	}

	private List<Integer> amountValues(OrderBy orderBy) {
		return connection.values(Values.of(Parent.AMOUNT)
						.nulls(true)
						.orderBy(orderBy));
	}

	private List<Integer> amounts(OrderBy orderBy) {
		return connection.select(Select.all(Parent.TYPE).orderBy(orderBy).build()).stream()
						.map(parent -> parent.get(Parent.AMOUNT))
						.toList();
	}

	private List<String> names(OrderBy orderBy) {
		return connection.select(Select.all(Parent.TYPE).orderBy(orderBy).build()).stream()
						.map(parent -> parent.get(Parent.NAME))
						.toList();
	}
}
