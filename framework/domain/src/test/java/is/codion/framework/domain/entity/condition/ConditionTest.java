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
package is.codion.framework.domain.entity.condition;

import is.codion.common.utilities.Conjunction;
import is.codion.common.utilities.Operator;
import is.codion.framework.domain.TestDomain;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static is.codion.framework.domain.TestDomain.*;
import static is.codion.framework.domain.entity.condition.Condition.Combination;
import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Condition")
public final class ConditionTest {

	private Entities entities;

	@BeforeEach
	void setUp() {
		entities = new TestDomain().entities();
	}

	@Test
	void conditionTypeToString() {
		assertEquals("domain.employees.department.condition", Department.CONDITION.toString());
		// The condition type is named in the message when no condition string is found
		ConditionType undefined = Department.TYPE.conditionType("undefined");
		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
						() -> entities.definition(Department.TYPE).condition(undefined));
		assertEquals("ConditionString for condition domain.employees.department.undefined not found", exception.getMessage());
	}

	@Test
	void subtypes() {
		//collections of subtypes: column conditions among conditions, columns among columns of any type
		List<ColumnCondition<String>> conditions = asList(Department.NAME.equalTo("a"), Department.LOCATION.equalTo("b"));
		assertEquals(2, Condition.and(conditions).conditions().size());
		assertEquals(2, Condition.or(conditions).conditions().size());
		List<Column<String>> columns = asList(Department.NAME, Department.LOCATION);
		assertEquals(columns, Department.CONDITION.get(columns, asList("a", "b")).columns());
		Map<Column<String>, String> values = new HashMap<>();
		values.put(Department.NAME, "Sales");
		Entity department = entities.definition(Department.TYPE).entity(values);
		assertEquals("Sales", department.get(Department.NAME));
	}

	@Nested
	@DisplayName("Custom Conditions")
	class CustomConditionsTest {

		@Test
		@DisplayName("custom condition has no default values or columns")
		void customCondition_noDefaultValuesOrColumns() {
			Condition condition = Department.NAME_NOT_NULL_CONDITION.get();

			assertTrue(condition.values().isEmpty());
			assertTrue(condition.columns().isEmpty());
		}

		@Test
		@DisplayName("custom condition with mismatched columns and values throws exception")
		void customCondition_mismatchedColumnsAndValues_throwsException() {
			assertThrows(IllegalArgumentException.class,
							() -> Department.NAME_NOT_NULL_CONDITION.get(singletonList(Department.NAME), asList("Test", "Test2")),
							"Column and value count must match");
		}

		@Test
		@DisplayName("custom condition is in parentheses when combined")
		void customCondition_combined_inParentheses() {
			Condition custom = Department.NAME_NOT_NULL_CONDITION.get();
			assertEquals("department name is not null", custom.string(entities));
			assertEquals("((department name is not null) AND deptno = ?)",
							Condition.and(custom, Department.ID.equalTo(10)).string(entities));
			assertEquals("(deptno = ? OR (department name is not null))",
							Condition.or(Department.ID.equalTo(10), Condition.and(custom)).string(entities));
			// An empty one is left out
			assertEquals("empno = ?", Condition.and(Employee.CONDITION.get(), Employee.ID.equalTo(1)).string(entities));
		}

		@Test
		@DisplayName("custom condition with values without columns throws exception")
		void customCondition_valuesWithoutColumns_throwsException() {
			assertThrows(IllegalArgumentException.class,
							() -> Department.NAME_NOT_NULL_CONDITION.get(emptyList(), asList("Test", "Test2")));
		}
	}

	@Nested
	@DisplayName("Conditions on the entities referenced by a foreign key")
	class ForeignKeySubqueryConditionTest {

		@Test
		@DisplayName("a single column is matched by IN, NOT_IN by NOT EXISTS")
		void singleColumn() {
			ForeignKeySubqueryCondition in = Employee.DEPARTMENT_FK.in(Department.NAME.equalTo("SALES"));
			assertEquals("deptno IN (SELECT deptno FROM employees.department WHERE dname = ?)", in.string(entities));
			assertEquals(Employee.TYPE, in.entityType());
			assertEquals(Employee.DEPARTMENT_FK, in.foreignKey());
			assertEquals(Operator.IN, in.operator());
			assertEquals(Department.NAME.equalTo("SALES"), in.condition());
			assertEquals(singletonList(Department.NAME), in.columns());
			assertEquals(singletonList("SALES"), in.values());

			ForeignKeySubqueryCondition notIn = Employee.DEPARTMENT_FK.notIn(Department.NAME.equalTo("SALES"));
			assertEquals("(deptno IS NOT NULL AND NOT EXISTS (SELECT 1 FROM (SELECT deptno AS codion_1 " +
							"FROM employees.department WHERE dname = ?) codion_s WHERE codion_s.codion_1 = deptno))", notIn.string(entities));
			assertEquals(Operator.NOT_IN, notIn.operator());

			assertEquals("deptno IN (SELECT deptno FROM employees.department)",
							Employee.DEPARTMENT_FK.in(Condition.all(Department.TYPE)).string(entities));
		}

		@Test
		@DisplayName("several columns are matched by EXISTS")
		void severalColumns() {
			assertEquals("EXISTS (SELECT 1 FROM (SELECT id AS codion_1, id2 AS codion_2 FROM db.master_entity WHERE code = ?) codion_s " +
											"WHERE codion_s.codion_1 = master_id AND codion_s.codion_2 = master_id_2)",
							Detail2.MASTER_FK.in(Master2.CODE.equalTo(3)).string(entities));
			assertEquals("(master_id IS NOT NULL AND master_id_2 IS NOT NULL AND " +
											"NOT EXISTS (SELECT 1 FROM (SELECT id AS codion_1, id2 AS codion_2 FROM db.master_entity WHERE code = ?) codion_s " +
											"WHERE codion_s.codion_1 = master_id AND codion_s.codion_2 = master_id_2))",
							Detail2.MASTER_FK.notIn(Master2.CODE.equalTo(3)).string(entities));
		}

		@Test
		@DisplayName("nested and combined, the values in the order they appear")
		void nested() {
			Condition condition = Condition.and(
							Employee.NAME.equalTo("Scott"),
							Employee.MANAGER_FK.in(Condition.and(
											Employee.DEPARTMENT_FK.in(Department.NAME.in("SALES", "RESEARCH")),
											Employee.NAME.notEqualTo("King"))),
							Employee.ID.greaterThan(1));
			assertEquals("(ename = ? AND mgr IN (SELECT empno FROM employees.employee WHERE " +
							"(deptno IN (SELECT deptno FROM employees.department WHERE dname IN (?, ?)) AND ename <> ?)) AND empno > ?)", condition.string(entities));
			assertEquals(asList("Scott", "SALES", "RESEARCH", "King", 1), condition.values());
			assertEquals(asList(Employee.NAME, Department.NAME, Department.NAME, Employee.NAME, Employee.ID), condition.columns());
		}

		@Test
		@DisplayName("a condition on another entity than the one referenced is refused")
		void entityType() {
			assertThrows(IllegalArgumentException.class, () -> Employee.DEPARTMENT_FK.in(Employee.NAME.equalTo("Scott")));
			assertThrows(IllegalArgumentException.class, () -> Employee.DEPARTMENT_FK.notIn(Condition.all(Employee.TYPE)));
			assertThrows(NullPointerException.class, () -> Employee.DEPARTMENT_FK.in((Condition) null));
		}

		@Test
		@DisplayName("equal when the foreign key, operator and condition are")
		void equality() {
			Condition condition = Employee.DEPARTMENT_FK.in(Department.NAME.equalTo("SALES"));
			assertEquals(condition, Employee.DEPARTMENT_FK.in(Department.NAME.equalTo("SALES")));
			assertEquals(condition.hashCode(), Employee.DEPARTMENT_FK.in(Department.NAME.equalTo("SALES")).hashCode());
			assertNotEquals(condition, Employee.DEPARTMENT_FK.notIn(Department.NAME.equalTo("SALES")));
			assertNotEquals(condition, Employee.DEPARTMENT_FK.in(Department.NAME.equalTo("RESEARCH")));
			assertNotEquals(condition, Employee.DEPARTMENT_FK.in(Condition.all(Department.TYPE)));
		}
	}

	@Nested
	@DisplayName("Conditions on the values of another column")
	class ColumnSubqueryConditionTest {

		@Test
		@DisplayName("IN and NOT EXISTS, with and without a condition")
		void string() {
			ColumnSubqueryCondition<Integer> in = Department.ID.in(Employee.DEPARTMENT_NO, Employee.NAME.equalTo("Scott"));
			assertEquals("deptno IN (SELECT deptno FROM employees.employee WHERE ename = ?)", in.string(entities));
			assertEquals(Department.TYPE, in.entityType());
			assertEquals(Department.ID, in.column());
			assertEquals(Operator.IN, in.operator());
			assertEquals(Employee.DEPARTMENT_NO, in.source());
			assertEquals(Employee.NAME.equalTo("Scott"), in.condition());
			assertEquals(singletonList(Employee.NAME), in.columns());
			assertEquals(singletonList("Scott"), in.values());

			assertEquals("(deptno IS NOT NULL AND NOT EXISTS (SELECT 1 FROM (SELECT deptno AS codion_1 " +
											"FROM employees.employee) codion_s WHERE codion_s.codion_1 = deptno))",
							Department.ID.notIn(Employee.DEPARTMENT_NO).string(entities));
			assertEquals(Department.ID.in(Employee.DEPARTMENT_NO, Condition.all(Employee.TYPE)), Department.ID.in(Employee.DEPARTMENT_NO));
		}

		@Test
		@DisplayName("a condition on another entity than the one providing the values is refused")
		void entityType() {
			assertThrows(IllegalArgumentException.class, () -> Department.ID.in(Employee.DEPARTMENT_NO, Department.NAME.equalTo("SALES")));
			assertThrows(IllegalArgumentException.class, () -> Department.ID.notIn(Employee.DEPARTMENT_NO, Condition.all(Department.TYPE)));
		}

		@Test
		@DisplayName("equal when the columns, operator and condition are")
		void equality() {
			Condition condition = Department.ID.in(Employee.DEPARTMENT_NO, Employee.NAME.equalTo("Scott"));
			assertEquals(condition, Department.ID.in(Employee.DEPARTMENT_NO, Employee.NAME.equalTo("Scott")));
			assertEquals(condition.hashCode(), Department.ID.in(Employee.DEPARTMENT_NO, Employee.NAME.equalTo("Scott")).hashCode());
			assertNotEquals(condition, Department.ID.notIn(Employee.DEPARTMENT_NO, Employee.NAME.equalTo("Scott")));
			assertNotEquals(condition, Department.ID.in(Employee.ID, Employee.NAME.equalTo("Scott")));
			assertNotEquals(condition, Department.ID.in(Employee.DEPARTMENT_NO, Employee.NAME.equalTo("King")));
		}
	}

	@Nested
	@DisplayName("Factory Methods")
	class FactoryMethodsTest {

		@Test
		@DisplayName("keys condition with empty list throws exception")
		void keys_emptyList_throwsException() {
			assertThrows(IllegalArgumentException.class,
							() -> Condition.keys(emptyList()),
							"Should not create condition from empty key list");
		}

		@Test
		@DisplayName("combination with no conditions throws exception")
		void combination_noConditions_throwsException() {
			assertThrows(IllegalArgumentException.class,
							() -> Condition.combination(Conjunction.AND),
							"Should not create empty combination");
		}

		@Test
		@DisplayName("combination of different entity types throws exception")
		void combination_differentEntityTypes_throwsException() {
			assertThrows(IllegalArgumentException.class,
							() -> Condition.and(Employee.NAME.equalTo("Smith"), Department.NAME.equalTo("Sales")));
			assertThrows(IllegalArgumentException.class,
							() -> Condition.or(Employee.NAME.isNull(), Condition.all(Department.TYPE)));
		}
	}

	@Nested
	@DisplayName("Foreign Key Conditions")
	class ForeignKeyConditionsTest {

		@Test
		@DisplayName("composite foreign key creates compound condition")
		void foreignKeyCondition_compositeForeignKey_createsCompoundCondition() {
			Entity master = entities.entity(Master2.TYPE)
							.with(Master2.ID_1, 1)
							.with(Master2.ID_2, 2)
							.with(Master2.CODE, 3)
							.build();

			Condition condition = Detail2.MASTER_FK.equalTo(master);

			assertEquals("(master_id = ? AND master_id_2 = ?)",
							condition.string(entities));
		}

		@Test
		@DisplayName("single column foreign key creates simple condition")
		void foreignKeyCondition_singleColumn_createsSimpleCondition() {
			Entity master = entities.entity(Master2.TYPE)
							.with(Master2.ID_1, 1)
							.with(Master2.ID_2, 2)
							.with(Master2.CODE, 3)
							.build();

			Condition condition = Detail2.MASTER_VIA_CODE_FK.equalTo(master);

			assertEquals("master_code = ?",
							condition.string(entities));
		}

		@Test
		@DisplayName("foreign key null conditions format correctly")
		void foreignKeyCondition_null_formatsCorrectly() {

			Condition nullCondition = Employee.DEPARTMENT_FK.isNull();
			assertEquals("deptno IS NULL", nullCondition.string(entities));

			Condition notNullCondition = Employee.DEPARTMENT_FK.isNotNull();
			assertEquals("deptno IS NOT NULL", notNullCondition.string(entities));
		}

		@Test
		@DisplayName("foreign key entity conditions format correctly")
		void foreignKeyCondition_entity_formatsCorrectly() {
			Entity department = entities.entity(Department.TYPE)
							.with(Department.ID, 10)
							.build();
			Entity department2 = entities.entity(Department.TYPE)
							.with(Department.ID, 11)
							.build();


			// Equality
			Condition condition = Employee.DEPARTMENT_FK.equalTo(department);
			assertEquals("deptno = ?", condition.string(entities));

			// IN
			condition = Employee.DEPARTMENT_FK.in(asList(department, department2));
			assertEquals("deptno IN (?, ?)", condition.string(entities));

			// NOT IN
			condition = Employee.DEPARTMENT_FK.notIn(asList(department, department2));
			assertEquals("deptno NOT IN (?, ?)", condition.string(entities));
		}

		@Test
		@DisplayName("composite foreign key conditions format correctly")
		void compositeForeignKey_formatsCorrectly() {
			Entity master1 = entities.entity(Master2.TYPE)
							.with(Master2.ID_1, 1)
							.with(Master2.ID_2, 2)
							.build();

			Entity master2 = entities.entity(Master2.TYPE)
							.with(Master2.ID_1, 3)
							.with(Master2.ID_2, 4)
							.build();


			// Equality
			Condition condition = Detail2.MASTER_FK.equalTo(master1);
			assertEquals("(master_id = ? AND master_id_2 = ?)", condition.string(entities));

			// Inequality, different in either column
			condition = Detail2.MASTER_FK.notEqualTo(master1);
			assertEquals("((master_id IS NOT NULL AND master_id_2 IS NOT NULL) AND (master_id <> ? OR master_id_2 <> ?))", condition.string(entities));

			// IN with single value
			condition = Detail2.MASTER_FK.in(singletonList(master1));
			assertEquals("(master_id = ? AND master_id_2 = ?)", condition.string(entities));

			// IN with multiple values
			condition = Detail2.MASTER_FK.in(asList(master1, master2));
			assertEquals("((master_id = ? AND master_id_2 = ?) OR (master_id = ? AND master_id_2 = ?))",
							condition.string(entities));

			// NOT IN with multiple values
			condition = Detail2.MASTER_FK.notIn(asList(master1, master2));
			assertEquals("((master_id IS NOT NULL AND master_id_2 IS NOT NULL) AND ((master_id <> ? OR master_id_2 <> ?) AND (master_id <> ? OR master_id_2 <> ?)))",
							condition.string(entities));

			// NOT IN with single value
			condition = Detail2.MASTER_FK.notIn(singletonList(master1));
			assertEquals("((master_id IS NOT NULL AND master_id_2 IS NOT NULL) AND (master_id <> ? OR master_id_2 <> ?))", condition.string(entities));

			// Null when either column is, not null when neither is
			condition = Detail2.MASTER_FK.isNull();
			assertEquals("(master_id IS NULL OR master_id_2 IS NULL)", condition.string(entities));
			condition = Detail2.MASTER_FK.isNotNull();
			assertEquals("(master_id IS NOT NULL AND master_id_2 IS NOT NULL)", condition.string(entities));
		}
	}

	@Nested
	@DisplayName("Combinations")
	class CombinationsTest {

		@Test
		@DisplayName("AND combination formats correctly")
		void combination_and_formatsCorrectly() {
			Combination combination = Condition.and(
							Detail.STRING.equalTo("value"),
							Detail.INT.equalTo(666));


			assertEquals("(string = ? AND int = ?)",
							combination.string(entities));
		}

		@Test
		@DisplayName("nested combinations format correctly")
		void combination_nested_formatsCorrectly() {
			Combination combination1 = Condition.and(
							Detail.STRING.equalTo("value"),
							Detail.INT.equalTo(666));

			Combination combination2 = Condition.and(
							Detail.DOUBLE.equalTo(666.666),
							Detail.STRING.likeIgnoreCase("valu%e2"));

			Combination combination3 = Condition.or(combination1, combination2);


			assertEquals("((string = ? AND int = ?) OR (double = ? AND UPPER(string) LIKE UPPER(?) ESCAPE '!'))",
							combination3.string(entities));
		}

		@Test
		@DisplayName("combinations of empty conditions produce no parentheses")
		void emptyCombinationsProduceNoParentheses() {
			//a combination of only all() conditions stringifies to empty, not "()"
			assertEquals("", Condition.and(Condition.all(Detail.TYPE), Condition.all(Detail.TYPE)).string(entities));
			//a nested empty combination must not poison the enclosing one (no "()" survives the parent filter)
			Combination nested = Condition.and(
							Condition.or(Condition.all(Detail.TYPE), Condition.all(Detail.TYPE)),
							Detail.STRING.equalTo("x"));
			assertEquals("string = ?", nested.string(entities));
		}

		@Test
		@DisplayName("all() makes an OR combination specify all entities, its values with it, and leaves an AND one as it is")
		void allInCombinations() {
			Condition string = Detail.STRING.equalTo("x");
			Condition all = Condition.all(Detail.TYPE);
			for (Combination everything : asList(
							Condition.or(all, string),
							Condition.or(string, all),
							Condition.or(string, Condition.or(string, all)),
							Condition.or(string, Condition.and(all, all)),
							Condition.and(all, Condition.or(string, all)))) {
				assertEquals("", everything.string(entities), everything::toString);
				assertEquals(emptyList(), everything.values(), everything::toString);
				assertEquals(emptyList(), everything.columns(), everything::toString);
			}
			for (Combination one : asList(
							Condition.and(all, string),
							Condition.or(string, Condition.and(string, all)),
							Condition.and(Condition.or(Detail.INT.equalTo(1), all), string))) {
				assertEquals(one.values().size(), one.string(entities).chars().filter(c -> c == '?').count(), one::toString);
				assertTrue(one.string(entities).contains("string = ?"), one::toString);
				assertFalse(one.string(entities).contains("int"), one::toString);
			}
			// the conditions as given
			assertEquals(asList(all, string), Condition.or(all, string).conditions());
		}

		@Test
		@DisplayName("a custom condition with an empty string specifies all entities, the values of the others still bound")
		void emptyCustomInCombinations() {
			Condition id = Employee.ID.equalTo(1);
			Condition empty = Employee.CONDITION.get();
			assertEquals("(1 = 1 OR empno = ?)", Condition.or(empty, id).string(entities));
			assertEquals("(empno = ? OR 1 = 1)", Condition.or(id, Condition.and(empty, Condition.all(Employee.TYPE))).string(entities));
			assertEquals(singletonList(1), Condition.or(empty, id).values());
		}
	}

	@Nested
	@DisplayName("Column Conditions")
	class ColumnConditionsTest {

		@Test
		@DisplayName("column equality condition formats correctly")
		void columnCondition_equality_formatsCorrectly() {
			Condition condition = Department.LOCATION.equalTo("New York");

			assertEquals("loc = ?",
							condition.string(entities));
			assertNotNull(condition);
		}

		@Test
		@DisplayName("case-insensitive order operator applies UPPER to both sides")
		void caseInsensitiveOrderOperatorAppliesUpper() {
			SingleValueColumnCondition<String> condition =
							new SingleValueColumnCondition<>(Detail.STRING, "x", Operator.LESS_THAN, false, false);
			assertEquals("UPPER(string) < UPPER(?)", condition.string(entities));
		}

		@Test
		@DisplayName("case-insensitive in applies to string and character columns")
		void inIgnoreCase() {
			ColumnCondition<String> names = Department.NAME.inIgnoreCase("a", "b");
			assertEquals("UPPER(dname) IN (UPPER(?), UPPER(?))", names.string(entities));
			assertEquals(asList("a", "b"), names.values());
			assertEquals("UPPER(dname) NOT IN (UPPER(?), UPPER(?))", Department.NAME.notInIgnoreCase(asList("a", "b")).string(entities));
			ColumnCondition<Character> codes = Department.CODE.inIgnoreCase('a', 'b');
			assertEquals("UPPER(code) IN (UPPER(?), UPPER(?))", codes.string(entities));
			assertEquals(asList('a', 'b'), codes.values());
			assertFalse(codes.caseSensitive());
			assertEquals("UPPER(code) NOT IN (UPPER(?), UPPER(?))", Department.CODE.notInIgnoreCase(asList('a', 'b')).string(entities));
			assertEquals("code IN (?, ?)", Department.CODE.in('a', 'b').string(entities));
			assertNotEquals(Department.CODE.in('a', 'b'), codes);
			// as the equal
			assertEquals("UPPER(code) = UPPER(?)", Department.CODE.equalToIgnoreCase('a').string(entities));
			// neither a string nor a character
			assertThrows(IllegalStateException.class, () -> Department.ID.inIgnoreCase(1, 2));
			assertThrows(IllegalStateException.class, () -> Department.ID.notInIgnoreCase(asList(1, 2)));
			assertThrows(IllegalArgumentException.class, () -> Department.CODE.inIgnoreCase(emptyList()));
			assertThrows(NullPointerException.class, () -> Department.CODE.inIgnoreCase('a', null));
		}

		@Test
		@DisplayName("a like pattern is escaped with an exclamation mark")
		void likeEscape() {
			// what is written is what is bound
			for (String pattern : asList("100!%", "a!_c", "wow!!", "!!!%", "%!_%", "C:\\dir\\%", "a[bc]%", "")) {
				ColumnCondition<String> condition = Department.LOCATION.like(pattern);
				assertEquals("loc LIKE ? ESCAPE '!'", condition.string(entities));
				assertEquals(singletonList(pattern), condition.values());
			}
			// an escape character before anything but a wildcard or itself is refused, by all four
			for (String pattern : asList("wow!", "a!c", "!", "!!!", "a! %", "!\\")) {
				assertThrows(IllegalArgumentException.class, () -> Department.LOCATION.like(pattern));
				assertThrows(IllegalArgumentException.class, () -> Department.LOCATION.notLike(pattern));
				assertThrows(IllegalArgumentException.class, () -> Department.LOCATION.likeIgnoreCase(pattern));
				assertThrows(IllegalArgumentException.class, () -> Department.LOCATION.notLikeIgnoreCase(pattern));
			}
			// which the other conditions do not mind
			assertEquals(singletonList("wow!"), Department.LOCATION.equalTo("wow!").values());

			assertEquals("100!%", ColumnConditions.escape("100%"));
			assertEquals("a!_c", ColumnConditions.escape("a_c"));
			assertEquals("wow!!", ColumnConditions.escape("wow!"));
			assertEquals("!!!%!_", ColumnConditions.escape("!%_"));
			assertEquals("C:\\dir", ColumnConditions.escape("C:\\dir"));
			assertEquals("a[bc]", ColumnConditions.escape("a[bc]"));
			assertEquals("", ColumnConditions.escape(""));
			assertThrows(NullPointerException.class, () -> ColumnConditions.escape(null));
			// an escaped value is always a pattern
			for (String value : asList("wow!", "a!c", "!", "!!!", "a! %", "!\\", "%_!")) {
				Department.LOCATION.like("%" + ColumnConditions.escape(value) + "%");
			}
		}

		@Test
		void pattern() {
			// text as typed, % the one wildcard
			assertEquals("100%", ColumnConditions.pattern("100%"));
			assertEquals("%a%b%", ColumnConditions.pattern("%a%b%"));
			assertEquals("%%", ColumnConditions.pattern("%%"));
			assertEquals("a!_c", ColumnConditions.pattern("a_c"));
			assertEquals("wow!!", ColumnConditions.pattern("wow!"));
			assertEquals("!!%!_", ColumnConditions.pattern("!%_"));
			assertEquals("50!!%", ColumnConditions.pattern("50!%"));
			assertEquals("C:\\dir\\%", ColumnConditions.pattern("C:\\dir\\%"));
			assertEquals("a[bc]%", ColumnConditions.pattern("a[bc]%"));
			assertEquals("", ColumnConditions.pattern(""));
			assertThrows(NullPointerException.class, () -> ColumnConditions.pattern(null));
			// without a wildcard, the value escaped
			for (String value : asList("wow!", "a!c", "!", "!!!", "a! ", "!\\", "_!", "a_c", "")) {
				assertEquals(ColumnConditions.escape(value), ColumnConditions.pattern(value));
			}
			// any text is a pattern
			for (String text : asList("wow!", "a!c", "!", "!!!", "a! %", "!\\", "%_!", "!%", "%!", "_%_")) {
				Department.LOCATION.like(ColumnConditions.pattern(text));
			}
		}
	}

	@Nested
	@DisplayName("Key Conditions")
	class KeyConditionsTest {

		@Test
		@DisplayName("composite primary key with null values creates valid condition")
		void compositePrimaryKeyCondition_withNullValues_createsValidCondition() {
			Entity.Key masterKey = entities.key(Master2.TYPE)
							.with(Master2.ID_1, 1)
							.with(Master2.ID_2, null)
							.with(Master2.CODE, 3)
							.build();

			// Should not throw exception
			assertDoesNotThrow(() -> Condition.key(masterKey));

			Entity.Key masterKey2 = entities.key(Master2.TYPE)
							.with(Master2.ID_1, null)
							.with(Master2.ID_2, null)
							.with(Master2.CODE, 42)
							.build();

			// Should not throw exception
			assertDoesNotThrow(() -> Condition.keys(Arrays.asList(masterKey, masterKey2)));
		}

		@Test
		@DisplayName("composite key conditions format correctly")
		void keyCondition_compositeKey_formatsCorrectly() {
			Entity master1 = entities.entity(Master2.TYPE)
							.with(Master2.ID_1, 1)
							.with(Master2.ID_2, 2)
							.build();

			Entity master2 = entities.entity(Master2.TYPE)
							.with(Master2.ID_1, 3)
							.with(Master2.ID_2, 4)
							.build();


			// Single key
			Condition condition = Condition.key(master1.primaryKey());
			assertEquals("(id = ? AND id2 = ?)", condition.string(entities));

			// Multiple keys
			condition = Condition.keys(asList(master1.primaryKey(), master2.primaryKey()));
			assertEquals("((id = ? AND id2 = ?) OR (id = ? AND id2 = ?))",
							condition.string(entities));
		}
	}

	@Nested
	@DisplayName("Null Handling")
	class NullHandlingTest {

		@Test
		@DisplayName("null arguments throw NullPointerException")
		void nullArguments_throwNullPointerException() {
			assertThrows(NullPointerException.class,
							() -> Employee.DEPARTMENT_FK.in((Entity[]) null));
			assertThrows(NullPointerException.class,
							() -> Employee.DEPARTMENT_FK.in((Collection<Entity>) null));
			assertThrows(NullPointerException.class,
							() -> Employee.DEPARTMENT_FK.notIn((Entity[]) null));
			assertThrows(NullPointerException.class,
							() -> Employee.DEPARTMENT_FK.notIn((Collection<Entity>) null));
		}

		@Test
		@DisplayName("entities missing a referenced value throw NullPointerException")
		void missingReferencedValue_throwNullPointerException() {
			Entity department = entities.entity(Department.TYPE).build();
			Entity master = entities.entity(Master2.TYPE).build();

			// A single reference
			assertThrows(NullPointerException.class,
							() -> Employee.DEPARTMENT_FK.in(department));
			assertThrows(NullPointerException.class,
							() -> Employee.DEPARTMENT_FK.notIn(department));

			// A composite reference
			assertThrows(NullPointerException.class,
							() -> Detail2.MASTER_FK.in(master));
			assertThrows(NullPointerException.class,
							() -> Detail2.MASTER_FK.notIn(master));

			// One good entity does not excuse the other
			Entity existing = entities.entity(Department.TYPE)
							.with(Department.ID, 1)
							.build();
			assertThrows(NullPointerException.class,
							() -> Employee.DEPARTMENT_FK.in(existing, department));

			// equalTo still accepts one, an EQUAL condition being able to express a null
			assertEquals("deptno IS NULL", Employee.DEPARTMENT_FK.equalTo(department).string(entities));
		}

		@Test
		@DisplayName("a null in a nullable referenced column is a value, not a missing one")
		void nullableReferencedColumn_isAValue() {
			// CompositeMaster.COMPOSITE_MASTER_ID is declared nullable, so this key is present
			Entity master = entities.entity(CompositeMaster.TYPE)
							.with(CompositeMaster.COMPOSITE_MASTER_ID_2, 2)
							.with(CompositeMaster.COMPOSITE_MASTER_ID_3, 3)
							.build();
			assertTrue(master.primaryKey().present());

			String expected = "(master_id IS NULL AND master_id2 = ? AND master_id3 = ?)";

			// in() expresses it exactly as equalTo() does
			assertEquals(expected,
							CompositeDetail.COMPOSITE_DETAIL_MASTER_FK.equalTo(master).string(entities));
			assertEquals(expected,
							CompositeDetail.COMPOSITE_DETAIL_MASTER_FK.in(master).string(entities));
		}

		@Test
		@DisplayName("empty collections throw IllegalArgumentException")
		void emptyCollections_throwIllegalArgumentException() {
			assertThrows(IllegalArgumentException.class,
							() -> Employee.DEPARTMENT_FK.in(emptyList()));
			assertThrows(IllegalArgumentException.class,
							() -> Employee.DEPARTMENT_FK.notIn(emptyList()));
		}

		@Test
		@DisplayName("null value conditions format as IS NULL")
		void nullValueConditions_formatAsIsNull() {

			// isNull()
			Condition condition = Employee.DEPARTMENT_FK.isNull();
			assertEquals("deptno IS NULL", condition.string(entities));

			// equalTo(null)
			condition = Employee.DEPARTMENT_FK.equalTo(null);
			assertEquals("deptno IS NULL", condition.string(entities));

			// isNotNull()
			condition = Employee.DEPARTMENT_FK.isNotNull();
			assertEquals("deptno IS NOT NULL", condition.string(entities));

			// notEqualTo(null)
			condition = Employee.DEPARTMENT_FK.notEqualTo(null);
			assertEquals("deptno IS NOT NULL", condition.string(entities));
		}

		@Test
		@DisplayName("composite foreign key with null values formats correctly")
		void compositeForeignKey_withNullValues_formatsCorrectly() {
			Entity master1 = entities.entity(Master2.TYPE)
							.with(Master2.ID_1, null)
							.with(Master2.ID_2, null)
							.build();


			// All null
			Condition condition = Detail2.MASTER_FK.equalTo(master1);
			assertEquals("(master_id IS NULL AND master_id_2 IS NULL)",
							condition.string(entities));

			// Partial null
			master1.set(Master2.ID_2, 1);
			condition = Detail2.MASTER_FK.equalTo(master1);
			assertEquals("(master_id IS NULL AND master_id_2 = ?)",
							condition.string(entities));
		}

		@Test
		@DisplayName("foreign key with entity value formats correctly")
		void foreignKey_withEntityValue_formatsCorrectly() {
			Entity dept = entities.entity(Department.TYPE)
							.with(Department.ID, 42)
							.build();

			Condition condition = Employee.DEPARTMENT_FK.equalTo(dept);
			assertEquals("deptno = ?", condition.string(entities));
		}
	}

	@Nested
	@DisplayName("Validation")
	class ValidationTest {

		@Test
		@DisplayName("keys from different entity types throws exception")
		void keyMismatch_differentEntityTypes_throwsException() {
			Entity master1 = entities.entity(Master2.TYPE)
							.with(Master2.ID_1, 1)
							.with(Master2.ID_2, 2)
							.build();
			Entity detail = entities.entity(Detail2.TYPE)
							.with(Detail2.ID, 3L)
							.build();

			assertThrows(IllegalArgumentException.class,
							() -> Condition.keys(Arrays.asList(master1.primaryKey(), detail.primaryKey())),
							"Keys from different entity types should not be combined");
		}
	}

	@Nested
	@DisplayName("General Conditions")
	class GeneralConditionsTest {

		@Test
		@DisplayName("various condition types format correctly")
		void conditionTest_variousTypes_formatCorrectly() {
			Entity entity = entities.entity(Department.TYPE)
							.with(Department.ID, 10)
							.build();


			// Key condition
			Condition condition = Condition.key(entity.primaryKey());
			assertDepartmentKeyCondition(condition, "deptno = ?");

			// Not equal
			condition = Department.NAME.notEqualTo("DEPT");
			assertDepartmentCondition(condition, "dname <> ?", 1);

			// NOT IN
			condition = Department.NAME.notIn("DEPT", "DEPT2");
			assertDepartmentCondition(condition, "dname NOT IN (?, ?)", 2);

			// Keys IN
			condition = Condition.keys(singletonList(entity.primaryKey()));
			assertDepartmentKeyCondition(condition, "deptno IN (?)");
		}

		@Test
		@DisplayName("all condition has no values or columns")
		void allCondition_hasNoValuesOrColumns() {
			Condition condition = Condition.all(Department.TYPE);

			assertTrue(condition.values().isEmpty());
			assertTrue(condition.columns().isEmpty());
		}

		@Test
		@DisplayName("null value arguments throw NullPointerException")
		void conditionNullValues_throwNullPointerException() {
			assertThrows(NullPointerException.class,
							() -> Department.NAME.in((String[]) null));
			assertThrows(NullPointerException.class,
							() -> Department.NAME.in((Collection<String>) null));
			assertThrows(NullPointerException.class,
							() -> Department.NAME.notIn((String[]) null));
			assertThrows(NullPointerException.class,
							() -> Department.NAME.notIn((Collection<String>) null));
		}

		@Test
		@DisplayName("where clause formatting respects column expressions")
		void whereClause_respectsColumnExpressions() {
			EntityDefinition departmentDefinition = entities.definition(Department.TYPE);
			ColumnDefinition<?> columnDefinition = departmentDefinition.columns().definition(Department.NAME);

			// Equality conditions
			Condition condition = Department.NAME.equalTo("upper");
			assertEquals(columnDefinition.expression() + " = ?", condition.string(entities));
			// Like conditions
			condition = Department.NAME.like("upper%");
			assertEquals(columnDefinition.expression() + " LIKE ? ESCAPE '!'", condition.string(entities));

			// NULL conditions
			condition = Department.NAME.isNull();
			assertEquals(columnDefinition.expression() + " IS NULL", condition.string(entities));
			condition = Department.NAME.equalTo(null);
			assertEquals(columnDefinition.expression() + " IS NULL", condition.string(entities));

			// Empty list validation
			assertThrows(IllegalArgumentException.class, () -> Department.NAME.in(emptyList()));

			// Not equal conditions
			condition = Department.NAME.notEqualTo("upper");
			assertEquals(columnDefinition.expression() + " <> ?", condition.string(entities));
			condition = Department.NAME.notLike("upper%");
			assertEquals(columnDefinition.expression() + " NOT LIKE ? ESCAPE '!'", condition.string(entities));

			// NOT NULL conditions
			condition = Department.NAME.isNotNull();
			assertEquals(columnDefinition.expression() + " IS NOT NULL", condition.string(entities));
			condition = Department.NAME.notEqualTo(null);
			assertEquals(columnDefinition.expression() + " IS NOT NULL", condition.string(entities));

			// Empty list validation for NOT IN
			assertThrows(IllegalArgumentException.class, () -> Department.NAME.notIn(emptyList()));

			// Comparison conditions
			condition = Department.NAME.greaterThan("upper");
			assertEquals(columnDefinition.expression() + " > ?", condition.string(entities));
			condition = Department.NAME.greaterThanOrEqualTo("upper");
			assertEquals(columnDefinition.expression() + " >= ?", condition.string(entities));
			condition = Department.NAME.lessThan("upper");
			assertEquals(columnDefinition.expression() + " < ?", condition.string(entities));
			condition = Department.NAME.lessThanOrEqualTo("upper");
			assertEquals(columnDefinition.expression() + " <= ?", condition.string(entities));

			// Between conditions
			condition = Department.NAME.betweenExclusive("upper", "lower");
			assertEquals("(" + columnDefinition.expression() + " > ? AND " + columnDefinition.expression() + " < ?)",
							condition.string(entities));
			condition = Department.NAME.between("upper", "lower");
			assertEquals("(" + columnDefinition.expression() + " >= ? AND " + columnDefinition.expression() + " <= ?)",
							condition.string(entities));

			// Not between conditions (true complements: notBetween excludes the bounds, notBetweenExclusive includes them)
			condition = Department.NAME.notBetweenExclusive("upper", "lower");
			assertEquals("(" + columnDefinition.expression() + " <= ? OR " + columnDefinition.expression() + " >= ?)",
							condition.string(entities));
			condition = Department.NAME.notBetween("upper", "lower");
			assertEquals("(" + columnDefinition.expression() + " < ? OR " + columnDefinition.expression() + " > ?)",
							condition.string(entities));

			// Case-sensitive vs case-insensitive
			columnDefinition = departmentDefinition.columns().definition(Department.CODE);
			condition = Department.CODE.equalTo('h');
			assertEquals(columnDefinition.expression() + " = ?", condition.string(entities));
			condition = Department.CODE.equalToIgnoreCase('h');
			assertEquals("UPPER(" + columnDefinition.expression() + ") = UPPER(?)",
							condition.string(entities));
			condition = Department.CODE.notEqualTo('h');
			assertEquals(columnDefinition.expression() + " <> ?", condition.string(entities));
			condition = Department.CODE.notEqualToIgnoreCase('h');
			assertEquals("UPPER(" + columnDefinition.expression() + ") <> UPPER(?)",
							condition.string(entities));
		}

		private void assertDepartmentKeyCondition(Condition condition, String conditionString) {
			assertEquals(conditionString, condition.string(entities));
			assertEquals(1, condition.values().size());
			assertEquals(1, condition.columns().size());
			assertEquals(10, condition.values().get(0));
			assertEquals(Department.ID, condition.columns().get(0));
		}

		private void assertDepartmentCondition(Condition condition, String conditionString, int valueCount) {
			assertEquals(conditionString, condition.string(entities));
			assertEquals(valueCount, condition.values().size());
			assertEquals(valueCount, condition.columns().size());
			assertEquals("DEPT", condition.values().get(0));
			assertEquals(Department.NAME, condition.columns().get(0));
		}
	}

	@Nested
	@DisplayName("Equality")
	class EqualityTest {

		@Test
		@DisplayName("condition equality test")
		void equals_conditions_compareCorrectly() {
			Condition condition1 = Condition.all(Department.TYPE);
			Condition condition2 = Condition.all(Department.TYPE);
			assertEquals(condition1, condition2);

			condition2 = Condition.all(Employee.TYPE);
			assertNotEquals(condition1, condition2);

			// Key conditions
			Entity.Key key1 = entities.primaryKey(Employee.TYPE, 1);
			Entity.Key key2 = entities.primaryKey(Employee.TYPE, 2);
			condition1 = Condition.key(key1);
			condition2 = Condition.key(key1);
			assertEquals(condition1, condition2);
			condition2 = Condition.key(key2);
			assertNotEquals(condition1, condition2);

			// Null conditions
			condition1 = Employee.DEPARTMENT_FK.isNull();
			condition2 = Employee.DEPARTMENT_FK.isNull();
			assertEquals(condition1, condition2);
			condition2 = Employee.DEPARTMENT_FK.isNotNull();
			assertNotEquals(condition1, condition2);

			condition1 = Employee.ID.equalTo(0);
			condition2 = Employee.ID.equalTo(0);
			assertEquals(condition1, condition2);
			condition2 = Employee.ID.equalTo(1);
			assertNotEquals(condition1, condition2);
			assertEquals(Employee.ID.equalTo(null), Employee.ID.isNull());

			condition1 = Employee.NAME.equalTo("Luke");
			condition2 = Employee.NAME.equalTo("Luke");
			assertEquals(condition1, condition2);
			condition2 = Employee.NAME.equalToIgnoreCase("Luke");
			assertNotEquals(condition1, condition2);

			condition1 = Employee.ID.notEqualTo(0);
			condition2 = Employee.ID.notEqualTo(0);
			assertEquals(condition1, condition2);
			condition2 = Employee.ID.equalTo(0);
			assertNotEquals(condition1, condition2);
			assertEquals(Employee.ID.notEqualTo(null), Employee.ID.isNotNull());

			condition1 = Employee.ID.notEqualTo(0);
			condition2 = Employee.ID.notEqualTo(0);
			assertEquals(condition1, condition2);
			condition2 = Employee.ID.notEqualTo(1);
			assertNotEquals(condition1, condition2);

			condition1 = Employee.ID.lessThan(0);
			condition2 = Employee.ID.lessThan(0);
			assertEquals(condition1, condition2);
			condition2 = Employee.ID.lessThan(1);
			assertNotEquals(condition1, condition2);
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.lessThan(null));

			condition1 = Employee.ID.lessThanOrEqualTo(0);
			condition2 = Employee.ID.lessThanOrEqualTo(0);
			assertEquals(condition1, condition2);
			condition2 = Employee.ID.lessThanOrEqualTo(1);
			assertNotEquals(condition1, condition2);
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.lessThanOrEqualTo(null));

			condition1 = Employee.ID.greaterThan(0);
			condition2 = Employee.ID.greaterThan(0);
			assertEquals(condition1, condition2);
			condition2 = Employee.ID.greaterThan(1);
			assertNotEquals(condition1, condition2);
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.greaterThan(null));

			condition1 = Employee.ID.greaterThanOrEqualTo(0);
			condition2 = Employee.ID.greaterThanOrEqualTo(0);
			assertEquals(condition1, condition2);
			condition2 = Employee.ID.greaterThanOrEqualTo(1);
			assertNotEquals(condition1, condition2);
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.greaterThanOrEqualTo(null));

			condition1 = Employee.ID.between(0, 1);
			condition2 = Employee.ID.between(0, 1);
			assertEquals(condition1, condition2);
			condition2 = Employee.ID.between(1, 0);
			assertNotEquals(condition1, condition2);
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.between(1, null));
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.between(null, 1));
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.between(null, null));

			condition1 = Employee.ID.betweenExclusive(0, 1);
			condition2 = Employee.ID.betweenExclusive(0, 1);
			assertEquals(condition1, condition2);
			condition2 = Employee.ID.betweenExclusive(1, 0);
			assertNotEquals(condition1, condition2);
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.betweenExclusive(1, null));
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.betweenExclusive(null, 1));
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.betweenExclusive(null, null));

			condition1 = Employee.ID.notBetween(0, 1);
			condition2 = Employee.ID.notBetween(0, 1);
			assertEquals(condition1, condition2);
			condition2 = Employee.ID.notBetween(1, 0);
			assertNotEquals(condition1, condition2);
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.notBetween(1, null));
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.notBetween(null, 1));
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.notBetween(null, null));

			condition1 = Employee.ID.notBetweenExclusive(0, 1);
			condition2 = Employee.ID.notBetweenExclusive(0, 1);
			assertEquals(condition1, condition2);
			condition2 = Employee.ID.notBetweenExclusive(1, 0);
			assertNotEquals(condition1, condition2);
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.notBetweenExclusive(1, null));
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.notBetweenExclusive(null, 1));
			assertThrows(IllegalArgumentException.class, () -> Employee.ID.notBetweenExclusive(null, null));

			condition1 = Department.CONDITION.get(Department.NAME, "Test");
			condition2 = Department.CONDITION.get(singletonList(Department.NAME), singletonList("Test"));
			assertEquals(condition1, condition2);

			condition1 = Condition.or(Employee.ID.equalTo(0),
							Employee.ID.equalTo(1));
			condition2 = Condition.or(Employee.ID.equalTo(0),
							Employee.ID.equalTo(1));
			assertEquals(condition1, condition2);
			condition2 = Condition.or(Employee.ID.equalTo(1),
							Employee.ID.equalTo(0));
			assertNotEquals(condition1, condition2);

			condition1 = Condition.or(Employee.ID.equalTo(0),
							Employee.NAME.equalTo("Luke"));
			condition2 = Condition.or(Employee.ID.equalTo(0),
							Employee.NAME.equalTo("Luke"));
			assertEquals(condition1, condition2);
			condition2 = Condition.or(Employee.ID.equalTo(0),
							Employee.NAME.equalTo("Lukas"));
			assertNotEquals(condition1, condition2);

			condition1 = Employee.NAME.equalTo("Luke");
			condition2 = condition1;
			assertEquals(condition1, condition2);

			condition2 = Employee.NAME.greaterThanOrEqualTo("Luke");
			assertNotEquals(condition1, condition2);
			assertNotEquals(condition2, condition1);

			condition1 = Employee.NAME.lessThanOrEqualTo("Luke");
			condition2 = condition1;
			assertEquals(condition1, condition2);

			condition2 = Employee.NAME.greaterThanOrEqualTo("Luke");
			assertNotEquals(condition1, condition2);
			assertNotEquals(condition2, condition1);

			condition1 = Employee.NAME.betweenExclusive("John", "Luke");
			condition2 = condition1;
			assertEquals(condition1, condition2);

			condition2 = Employee.NAME.greaterThanOrEqualTo("Luke");
			assertNotEquals(condition1, condition2);
			assertNotEquals(condition2, condition1);

			condition1 = Employee.NAME.notBetweenExclusive("John", "Luke");
			condition2 = condition1;
			assertEquals(condition1, condition2);

			condition2 = Employee.NAME.lessThanOrEqualTo("Luke");
			assertNotEquals(condition1, condition2);
			assertNotEquals(condition2, condition1);
		}
	}
}