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
package is.codion.framework.domain;

import is.codion.common.utilities.item.Item;
import is.codion.framework.domain.TestDomain.Detail;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.condition.ConditionType;
import is.codion.framework.domain.operation.DatabaseFunction;
import is.codion.framework.domain.operation.DatabaseProcedure;
import is.codion.framework.domain.operation.FunctionType;
import is.codion.framework.domain.operation.ProcedureType;
import is.codion.framework.domain.report.AbstractReport;
import is.codion.framework.domain.report.Report;
import is.codion.framework.domain.report.ReportType;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;

import static is.codion.framework.domain.TestDomain.DOMAIN;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Arrays.asList;
import static java.util.Objects.requireNonNull;
import static org.junit.jupiter.api.Assertions.*;

public class DomainTest {

	private final TestDomain domain = new TestDomain();

	@Test
	void r8RulesKeepDomainTypeClasses() throws IOException {
		//domainType(Class) names the domain type for the class, the module's R8 rules keeping the names of the classes
		//declaring a static DomainType field, which a rule naming another type would leave renamed
		String rules;
		try (InputStream input = DomainType.class.getResourceAsStream("/META-INF/proguard/codion-framework-domain.pro")) {
			rules = new String(requireNonNull(input).readAllBytes(), UTF_8).replaceAll("\\s+", " ");
		}
		assertTrue(rules.contains("-keepclasseswithmembers,allowshrinking,allowoptimization class * { static "
						+ DomainType.class.getName() + " *; }"));
	}

	@Test
	void keyWithSameIndex() {
		assertThrows(IllegalArgumentException.class, () -> {
			EntityType entityType = DOMAIN.entityType("keyWithSameIndex");
			domain.add(entityType.as()
							.attributes(
											entityType.column("1", Integer.class).as().primaryKey(0),
											entityType.column("2", Integer.class).as().primaryKey(1),
											entityType.column("3", Integer.class).as().primaryKey(1))
							.build());
		});
	}

	@Test
	void keyWithSameIndex2() {
		assertThrows(IllegalArgumentException.class, () -> {
			EntityType entityType = DOMAIN.entityType("keyWithSameIndex2");
			domain.add(entityType.as()
							.attributes(
											entityType.column("1", Integer.class).as().primaryKey(),
											entityType.column("2", Integer.class).as().primaryKey(),
											entityType.column("3", Integer.class).as().primaryKey())
							.build());
		});
	}

	@Test
	void redefine() {
		EntityType entityType = DOMAIN.entityType("redefine");
		Column<Integer> column = entityType.integerColumn("column");
		domain.add(entityType.as()
						.attributes(column.as().primaryKey()).build());
		assertThrows(IllegalArgumentException.class, () -> domain.add(entityType.as()
						.attributes(column.as().primaryKey()).build()));
	}

	@Test
	void foreignKeyReferencingUndefinedColumn() {
		EntityType entityType = DOMAIN.entityType("test.entity");
		Column<Integer> fkId = entityType.column("fk_id", Integer.class);
		EntityType referencedEntityType = DOMAIN.entityType("test.referenced_entity");
		Column<Integer> refId = referencedEntityType.column("id", Integer.class);
		Column<Integer> refIdNotPartOfEntity = referencedEntityType.column("id_none", Integer.class);
		ForeignKey foreignKey = entityType.foreignKey("fk_id_fk", fkId, refIdNotPartOfEntity);
		domain.add(referencedEntityType.as()
						.attributes(refId.as().primaryKey()).build());

		assertThrows(IllegalArgumentException.class, () -> domain.add(entityType.as()
						.attributes(
										entityType.column("id", Integer.class).as().primaryKey(),
										fkId.as().column(),
										foreignKey.as()
														.foreignKey()
														.caption("caption"))
						.build()));
	}

	@Test
	void foreignKeyReferencingUndefinedEntity() {
		assertThrows(IllegalArgumentException.class, () -> {
			EntityType entityType = DOMAIN.entityType("test.entity");
			Column<Integer> fkId = entityType.column("fk_id", Integer.class);
			EntityType referencedEntityType = DOMAIN.entityType("test.referenced_entity");
			Column<Integer> refId = referencedEntityType.column("id", Integer.class);
			ForeignKey foreignKey = entityType.foreignKey("fk_id_fk", fkId, refId);
			domain.add(entityType.as()
							.attributes(
											entityType.column("id", Integer.class).as().primaryKey(),
											fkId.as().column(),
											foreignKey.as()
															.foreignKey()
															.caption("caption"))
							.build());
		});
	}

	@Test
	void foreignKeyReferencingUndefinedEntityNonStrict() {
		domain.validateForeignKeys(false);
		EntityType entityType = DOMAIN.entityType("test.entity");
		Column<Integer> fkId = entityType.column("fk_id", Integer.class);
		EntityType referencedEntityType = DOMAIN.entityType("test.referenced_entity");
		Column<Integer> refId = referencedEntityType.column("id", Integer.class);
		ForeignKey foreignKey = entityType.foreignKey("fk_id_fk", fkId, refId);
		domain.add(entityType.as()
						.attributes(
										entityType.column("id", Integer.class).as().primaryKey(),
										fkId.as().column(),
										foreignKey.as()
														.foreignKey()
														.caption("caption"))
						.build());
		domain.validateForeignKeys(true);
	}

	@Test
	void foreignKeyReferencingUndefinedColumnNonStrict() {
		domain.validateForeignKeys(false);
		try {
			EntityType entityType = DOMAIN.entityType("test.late_entity");
			Column<Integer> fkId = entityType.column("fk_id", Integer.class);
			EntityType referencedEntityType = DOMAIN.entityType("test.late_referenced_entity");
			Column<Integer> refId = referencedEntityType.column("id", Integer.class);
			ForeignKey foreignKey = entityType.foreignKey("fk_id_fk", fkId, refId);
			domain.add(entityType.as()
							.attributes(
											entityType.column("id", Integer.class).as().primaryKey(),
											fkId.as().column(),
											foreignKey.as()
															.foreignKey()
															.caption("caption"))
							.build());
			// the referenced entity arriving later, without the column referenced, is where it can be said
			assertThrows(IllegalArgumentException.class, () -> domain.add(referencedEntityType.as()
							.attributes(
											referencedEntityType.column("other_id", Integer.class).as().primaryKey())
							.build()));
			assertFalse(domain.entities().contains(referencedEntityType));
			domain.add(referencedEntityType.as()
							.attributes(
											refId.as().primaryKey())
							.build());
			assertSame(domain.entities().definition(referencedEntityType),
							domain.entities().definition(entityType).foreignKeys().referencedBy(foreignKey));
		}
		finally {
			domain.validateForeignKeys(true);
		}
	}

	@Test
	void foreignKeyIncludingUndefinedAttribute() {
		EntityType referencedEntityType = DOMAIN.entityType("test.included_entity");
		Column<Integer> refId = referencedEntityType.column("id", Integer.class);
		Column<String> refName = referencedEntityType.column("name", String.class);
		Column<String> refUndefined = referencedEntityType.column("undefined", String.class);
		domain.add(referencedEntityType.as()
						.attributes(
										refId.as().primaryKey(),
										refName.as().column())
						.build());
		EntityType entityType = DOMAIN.entityType("test.including_entity");
		Column<Integer> fkId = entityType.column("fk_id", Integer.class);
		ForeignKey foreignKey = entityType.foreignKey("fk_id_fk", fkId, refId);
		assertThrows(IllegalArgumentException.class, () -> domain.add(entityType.as()
						.attributes(
										entityType.column("id", Integer.class).as().primaryKey(),
										fkId.as().column(),
										foreignKey.as()
														.foreignKey()
														.include(refName, refUndefined))
						.build()));
		assertFalse(domain.entities().contains(entityType));
		domain.add(entityType.as()
						.attributes(
										entityType.column("id", Integer.class).as().primaryKey(),
										fkId.as().column(),
										foreignKey.as()
														.foreignKey()
														.include(refName))
						.build());
	}

	@Test
	void entityTypeResourceBundle() {
		DomainType domainType = DomainType.domainType("entityTypeResourceBundle");
		String bundle = "is.codion.framework.domain.entity.DefaultEntityDefinitionTest";
		String otherBundle = "is.codion.framework.domain.entity.attribute.AttributeDefinitionTest";
		EntityType withBundle = domainType.entityType("with_bundle", bundle);
		// the type as defined, when asked for by name, or defined again the same
		assertSame(withBundle, domainType.entityType("with_bundle"));
		assertSame(withBundle, domainType.entityType("with_bundle", bundle));
		assertEquals(bundle, domainType.entityType("with_bundle").resourceBundleName().orElse(null));
		// a type defined is not defined again with another bundle, or with one where it had none
		assertThrows(IllegalArgumentException.class, () -> domainType.entityType("with_bundle", otherBundle));
		EntityType withoutBundle = domainType.entityType("without_bundle");
		assertThrows(IllegalArgumentException.class, () -> domainType.entityType("without_bundle", bundle));
		assertThrows(IllegalArgumentException.class, () -> domainType.entityType("without_bundle", DomainTest.class));
		assertSame(withoutBundle, domainType.entityType("without_bundle"));
		assertFalse(withoutBundle.resourceBundleName().isPresent());
	}

	@Test
	void messagesNameWhatIsWrong() {
		EntityType entityType = DOMAIN.entityType("test.messages");
		EntityType otherType = DOMAIN.entityType("test.messages_other");
		EntityType thirdType = DOMAIN.entityType("test.messages_third");
		Column<Integer> id = entityType.integerColumn("id");
		Column<String> name = entityType.stringColumn("name");
		Column<Integer> otherId = entityType.integerColumn("other_id");
		Column<Integer> otherTypeId = otherType.integerColumn("id");
		Column<Integer> thirdTypeId = thirdType.integerColumn("id");
		Attribute<String> derived = entityType.stringAttribute("derived");
		ForeignKey foreignKey = entityType.foreignKey("other_fk", otherId, otherTypeId);

		assertMessage(() -> name.as().column().range(0, 1), "test.messages.name");
		assertMessage(() -> derived.as().derived().from(otherTypeId).with(values -> ""),
						"test.messages.derived", "test.messages_other.id");
		assertMessage(() -> derived.as().derived().from(derived).with(values -> ""), "test.messages.derived");
		assertMessage(() -> derived.as().denormalized().from(otherType.entityAttribute("entity")).using(name),
						"test.messages.derived", "test.messages_other.entity");
		assertMessage(() -> entityType.entityAttribute("entity").as().denormalized().from(entityType.entityAttribute("entity"))
						.using(otherType.entityAttribute("entity")), "test.messages.entity");
		assertMessage(() -> derived.as().denormalized().from(foreignKey).using(name),
						"test.messages.name", "entity test.messages_other");
		assertMessage(() -> foreignKey.as().foreignKey().include(name),
						"test.messages.name", "test.messages.other_fk", "test.messages_other");
		assertMessage(() -> otherType.foreignKey("stray_fk", otherId, otherTypeId), "stray_fk", "test.messages.other_id");
		assertMessage(() -> entityType.foreignKey("two_fk", asList(
										ForeignKey.reference(id, otherTypeId),
										ForeignKey.reference(otherId, thirdTypeId))),
						"two_fk", "test.messages_other", "test.messages_third");
		assertMessage(() -> ForeignKey.reference(id, id), "test.messages.id");
		assertMessage(() -> entityType.as().attributes(id.as().primaryKey(), name.as().primaryKey()),
						"test.messages.name", "entity test.messages");
		assertMessage(() -> name.as().column().items(asList(Item.item("A", "One"), Item.item("B", "Two"), Item.item("A", "Three"))),
						"test.messages.name", "[A]");
		assertMessage(() -> entityType.as().attributes(id.as().primaryKey(),
										derived.as().derived().from(name).with(values -> "")),
						"test.messages.name", "test.messages.derived", "entity test.messages");
		assertMessage(() -> domain.add(entityType.as().attributes(id.as().primaryKey(), otherId.as().column(),
										foreignKey.as().foreignKey()).build()),
						"test.messages_other", "validateForeignKeys");
	}

	private static void assertMessage(org.junit.jupiter.api.function.Executable executable, String... parts) {
		String message = assertThrows(RuntimeException.class, executable).getMessage();
		for (String part : parts) {
			assertTrue(message.contains(part), "'" + part + "' not in: " + message);
		}
	}

	@Test
	void defineProcedureExisting() {
		ProcedureType<Connection, Object> procedureType = ProcedureType.procedureType("operationId");
		DatabaseProcedure<Connection, Object> operation = (connection, parameter) -> {};
		domain.add(procedureType, operation);
		assertThrows(IllegalArgumentException.class, () -> domain.add(procedureType, operation));
	}

	@Test
	void defineFunctionExisting() {
		FunctionType<Connection, Object, Object> functionType = FunctionType.functionType("operationId");
		DatabaseFunction<Connection, Object, Object> function = (connection, parameter) -> null;
		domain.add(functionType, function);
		assertThrows(IllegalArgumentException.class, () -> domain.add(functionType, function));
	}

	@Test
	void functionNonExisting() {
		FunctionType<?, ?, ?> functionType = FunctionType.functionType("nonexisting");
		assertThrows(IllegalArgumentException.class, () -> domain.function(functionType));
	}

	@Test
	void procedureNonExisting() {
		ProcedureType<?, ?> procedureType = ProcedureType.procedureType("nonexisting");
		assertThrows(IllegalArgumentException.class, () -> domain.procedure(procedureType));
	}

	@Test
	void reportNonExisting() {
		ReportType<?, ?> reportType = ReportType.reportType("nonexisting");
		assertThrows(IllegalArgumentException.class, () -> domain.report(reportType));
	}

	@Test
	void operationAndReportMessages() {
		// The same two errors, worded the same way for the three kinds
		ProcedureType<Connection, Object> procedureType = ProcedureType.procedureType("procedure");
		FunctionType<Connection, Object, Object> functionType = FunctionType.functionType("function");
		ReportType<Object, Object> reportType = ReportType.reportType("report");
		assertEquals("Procedure not found: procedure",
						assertThrows(IllegalArgumentException.class, () -> domain.procedure(procedureType)).getMessage());
		assertEquals("Function not found: function",
						assertThrows(IllegalArgumentException.class, () -> domain.function(functionType)).getMessage());
		assertEquals("Report not found: report",
						assertThrows(IllegalArgumentException.class, () -> domain.report(reportType)).getMessage());
		DatabaseProcedure<Connection, Object> procedure = (connection, parameter) -> {};
		DatabaseFunction<Connection, Object, Object> function = (connection, parameter) -> null;
		Report<Object, Object, Object> report = new AbstractReport<Object, Object, Object>("report", false) {
			@Override
			public Object fill(Connection connection, Object parameters) {
				return "filled";
			}

			@Override
			public Object load() {
				return "loaded";
			}
		};
		domain.add(procedureType, procedure);
		domain.add(functionType, function);
		domain.add(reportType, report);
		assertEquals("Procedure already defined: procedure",
						assertThrows(IllegalArgumentException.class, () -> domain.add(procedureType, procedure)).getMessage());
		assertEquals("Function already defined: function",
						assertThrows(IllegalArgumentException.class, () -> domain.add(functionType, function)).getMessage());
		assertEquals("Report already defined: report",
						assertThrows(IllegalArgumentException.class, () -> domain.add(reportType, report)).getMessage());
	}

	@Test
	void condition() {
		EntityType nullConditionString1 = DOMAIN.entityType("nullConditionString1");
		assertThrows(NullPointerException.class, () ->
						domain.add(nullConditionString1.as()
										.attributes(nullConditionString1.integerColumn("id").as().primaryKey())
										.condition(null, (columns, values) -> null)
										.build()));
		EntityType nullConditionString2 = DOMAIN.entityType("nullConditionString2");
		assertThrows(NullPointerException.class, () ->
						domain.add(nullConditionString2.as()
										.attributes(nullConditionString2.integerColumn("id").as().primaryKey())
										.condition(nullConditionString2.conditionType("id"), null)
										.build()));
		EntityType nullConditionString3 = DOMAIN.entityType("nullConditionString3");
		ConditionType nullConditionType = nullConditionString3.conditionType("id");
		assertThrows(IllegalStateException.class, () ->
						domain.add(nullConditionString3.as()
										.attributes(nullConditionString3.integerColumn("id").as().primaryKey())
										.condition(nullConditionType, (columns, values) -> null)
										.condition(nullConditionType, (columns, values) -> null)
										.build()));
	}

	@Test
	void missingForeignKeyReference() {
		assertThrows(IllegalArgumentException.class, () -> new TestKeysDomain().testForeignKeys());
	}

	@Test
	void misconfiguredPrimaryKeyColumnIndexes() {
		assertThrows(IllegalArgumentException.class, () -> new TestKeysDomain().testPrimaryKeyIndexes1());
		assertThrows(IllegalArgumentException.class, () -> new TestKeysDomain().testPrimaryKeyIndexes2());
		assertThrows(IllegalArgumentException.class, () -> new TestKeysDomain().testPrimaryKeyIndexes3());
		assertThrows(IllegalArgumentException.class, () -> new TestKeysDomain().testPrimaryKeyIndexes4());
	}

	@Test
	void foreignKeyComparator() {
		EntityType ref = DOMAIN.entityType("fkCompRef");
		Column<Integer> id = ref.integerColumn("id");

		EntityType entityType = DOMAIN.entityType("fkComp");
		Column<Integer> ref_id = entityType.integerColumn("ref_id");
		ForeignKey foreignKey = entityType.foreignKey("fk", ref_id, id);
		assertThrows(UnsupportedOperationException.class, () -> foreignKey.as()
						.foreignKey().comparator((o1, o2) -> 0));
	}

	@Test
	void itemComparator() {
		List<Integer> integers = new ArrayList<>();
		integers.add(0);
		integers.add(1);
		integers.add(2);
		integers.add(3);
		//Sorts by item caption
		integers.sort(domain.entities().definition(Detail.TYPE)
						.attributes().definition(Detail.INT_ITEMS).comparator());
		assertEquals(0, integers.indexOf(1));
		assertEquals(1, integers.indexOf(3));
		assertEquals(2, integers.indexOf(2));
		assertEquals(3, integers.indexOf(0));
	}
}
