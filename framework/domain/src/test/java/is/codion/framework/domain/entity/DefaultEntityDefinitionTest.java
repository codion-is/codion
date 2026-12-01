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
 * Copyright (c) 2020 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity;

import is.codion.common.utilities.Serializer;
import is.codion.common.utilities.Text;
import is.codion.framework.domain.Domain;
import is.codion.framework.domain.DomainModel;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.TestDomain;
import is.codion.framework.domain.TestDomain.CompositeDetail;
import is.codion.framework.domain.TestDomain.CompositeMaster;
import is.codion.framework.domain.TestDomain.Department;
import is.codion.framework.domain.TestDomain.Detail;
import is.codion.framework.domain.TestDomain.Employee;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.ForeignKeyDefinition;
import is.codion.framework.domain.entity.attribute.Property;
import is.codion.framework.domain.entity.query.EntitySelectQuery;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Collection;
import java.util.Comparator;
import java.util.Locale;
import java.util.function.Function;

import static is.codion.framework.domain.DomainType.domainType;
import static is.codion.framework.domain.entity.attribute.Column.Generator.automatic;
import static java.util.Collections.emptyList;
import static org.junit.jupiter.api.Assertions.*;

public class DefaultEntityDefinitionTest {

	static final DomainType DOMAIN_TYPE = domainType("domainType");

	@Test
	void test() {
		EntityType entityType = DOMAIN_TYPE.entityType("test");
		Column<Integer> id = entityType.integerColumn("id");
		Column<String> name = entityType.stringColumn("name");
		Function<Entity, String> formatter = EntityFormatter.builder().value(name).build();
		Comparator<Entity> comparator = (o1, o2) -> 0;
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				add(entityType.as()
								.attributes(
												id.as()
																.primaryKey(),
												name.as()
																.column()
																.groupBy(true))
								.table("tableName")
								.selectQuery(EntitySelectQuery.builder()
												.columns("*")
												.from("dual")
												.groupBy("name")
												.build())
								.orderBy(OrderBy.descending(name))
								.readOnly(true)
								.selectTable("selectTableName")
								.formatter(formatter)
								.comparator(comparator)
								.build());
			}
		}
		Domain domain = new TestDomain();
		EntityDefinition definition = domain.entities().definition(entityType);
		assertEquals(entityType.name(), definition.toString());
		assertEquals(entityType, definition.type());
		assertEquals("tableName", definition.table());
		assertThrows(IllegalStateException.class, () -> definition.columns().definition(id).generator());
		assertFalse(definition.columns().definition(id).generated());
		EntitySelectQuery query = definition.selectQuery().orElseThrow(IllegalStateException::new);
		assertEquals("*", query.columns());
		assertEquals("dual", query.from());
		assertEquals("name", query.groupBy());
		assertFalse(definition.smallDataset());
		assertTrue(definition.readOnly());
		assertEquals("selectTableName", definition.selectTable());
		assertEquals(formatter, definition.formatter());
		assertEquals(comparator, definition.comparator());
	}

	@Test
	void selectAttributes() {
		Domain domain = new TestDomain();

		Collection<Attribute<?>> defaultSelectAttributes = domain.entities()
						.definition(Employee.TYPE).attributes().selected();
		assertTrue(defaultSelectAttributes.contains(Employee.ID));
		assertTrue(defaultSelectAttributes.contains(Employee.NAME));
		assertTrue(defaultSelectAttributes.contains(Employee.JOB));
		assertTrue(defaultSelectAttributes.contains(Employee.MGR));
		assertTrue(defaultSelectAttributes.contains(Employee.HIREDATE));
		assertTrue(defaultSelectAttributes.contains(Employee.SALARY));
		assertTrue(defaultSelectAttributes.contains(Employee.COMMISSION));
		assertTrue(defaultSelectAttributes.contains(Employee.DEPARTMENT_NO));
		assertTrue(defaultSelectAttributes.contains(Employee.DEPARTMENT_FK));
		assertTrue(defaultSelectAttributes.contains(Employee.MANAGER_FK));
		assertTrue(defaultSelectAttributes.contains(Employee.DATA));
		assertFalse(defaultSelectAttributes.contains(Employee.DEPARTMENT_LOCATION));
		assertFalse(defaultSelectAttributes.contains(Employee.DEPARTMENT_NAME));

		defaultSelectAttributes = domain.entities()
						.definition(Department.TYPE).attributes().selected();
		assertTrue(defaultSelectAttributes.contains(Department.ID));
		assertTrue(defaultSelectAttributes.contains(Department.NAME));
		assertTrue(defaultSelectAttributes.contains(Department.LOCATION));
		assertTrue(defaultSelectAttributes.contains(Department.ACTIVE));
		assertFalse(defaultSelectAttributes.contains(Department.DATA));

		defaultSelectAttributes = domain.entities()
						.definition(Detail.TYPE).attributes().selected();
		assertTrue(defaultSelectAttributes.contains(Detail.ID));
		assertTrue(defaultSelectAttributes.contains(Detail.INT));
		assertTrue(defaultSelectAttributes.contains(Detail.DOUBLE));
		assertFalse(defaultSelectAttributes.contains(Detail.STRING));
		assertTrue(defaultSelectAttributes.contains(Detail.TIMESTAMP));
		assertTrue(defaultSelectAttributes.contains(Detail.BOOLEAN));
		assertTrue(defaultSelectAttributes.contains(Detail.BOOLEAN_NULLABLE));
		assertTrue(defaultSelectAttributes.contains(Detail.MASTER_ID));
		assertTrue(defaultSelectAttributes.contains(Detail.MASTER_FK));
		assertFalse(defaultSelectAttributes.contains(Detail.MASTER_NAME));
		assertTrue(defaultSelectAttributes.contains(Detail.MASTER_CODE_NON_DENORM));
		assertFalse(defaultSelectAttributes.contains(Detail.MASTER_CODE));
		assertTrue(defaultSelectAttributes.contains(Detail.MASTER_VIA_CODE_FK));
		assertTrue(defaultSelectAttributes.contains(Detail.INT_ITEMS));
		assertFalse(defaultSelectAttributes.contains(Detail.INT_DERIVED));
		assertFalse(defaultSelectAttributes.contains(Detail.BYTES));
	}

	@Test
	void entityWithoutAttributes() {
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				EntityType entityType = DOMAIN_TYPE.entityType("entityWithoutAttributes");
				add(entityType.as()
								.attributes(emptyList())
								.table("tableName")
								.build());
			}
		}
		assertThrows(IllegalArgumentException.class, () -> new TestDomain());
	}

	@Test
	void duplicateAttributes() {
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				EntityType entityType = DOMAIN_TYPE.entityType("duplicateAttributes");
				add(entityType.as()
								.attributes(
												entityType.integerColumn("id").as().primaryKey(),
												entityType.stringColumn("name").as().column(),
												entityType.integerColumn("id").as().column())
								.build());
			}
		}
		assertThrows(IllegalArgumentException.class, () -> new TestDomain());

		class TestDomain2 extends DomainModel {
			public TestDomain2() {
				super(DOMAIN_TYPE);
				EntityType entityType = DOMAIN_TYPE.entityType("duplicateAttributes");
				add(entityType.as()
								.attributes(
												entityType.integerColumn("id").as().primaryKey(),
												entityType.stringColumn("name").as().column(),
												entityType.integerProperty("id").as().property())
								.build());
			}
		}
		assertThrows(IllegalArgumentException.class, () -> new TestDomain2());
	}

	@Test
	void testDerivedAttribute() {
		EntityType entityType = DOMAIN_TYPE.entityType("derivedAttribute");
		Column<Integer> name = entityType.integerColumn("name");
		Column<String> info = entityType.stringColumn("info");
		Property<String> derived = entityType.stringProperty("derived");
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				add(entityType.as()
								.attributes(
												entityType.integerColumn("id").as().primaryKey(),
												name.as().column(),
												info.as().column(),
												derived.as()
																.derived()
																.from(name, info)
																.with(values ->
																				values.get(name).toString() + values.get(info)))
								.build());
			}
		}
		Domain domain = new TestDomain();

		EntityDefinition definition = domain.entities().definition(entityType);
		Collection<Property<?>> linked = definition.attributes().derivedFrom(name);
		assertTrue(linked.contains(derived));
		assertEquals(1, linked.size());
		linked = definition.attributes().derivedFrom(info);
		assertTrue(linked.contains(derived));
		assertEquals(1, linked.size());
		// the collection returned is the definition's own, so it can not be modified
		assertThrows(UnsupportedOperationException.class, linked::clear);
		assertTrue(definition.attributes().derivedFrom(info).contains(derived));
	}

	@Test
	void invalidDerivedAttribute() {
		EntityType entityType = DOMAIN_TYPE.entityType("invalidDerivedAttribute");
		Column<Integer> name = entityType.integerColumn("name");
		Column<String> info = entityType.stringColumn("info");
		Property<String> derived = entityType.stringProperty("derived");
		assertThrows(IllegalArgumentException.class, () -> entityType.as()
						.attributes(
										entityType.integerColumn("id").as().primaryKey(),
										//name.as().column(), <- the problem
										info.as().column(),
										derived.as()
														.derived()
														.from(name, info)
														.with(values -> null))
						.build());
	}

	@Test
	void invalidForeignKey() {
		assertThrows(IllegalArgumentException.class, () -> Employee.TYPE.as()
						.attributes(
										Employee.ID.as()
														.primaryKey(),
//										Employee.DEPARTMENT_NO.as() <- the problem
//														.column(),
										Employee.DEPARTMENT_FK.as()
														.foreignKey())
						.build());
	}

	@Test
	void sharedForeignKeyColumn() {
		EntityType parent = DOMAIN_TYPE.entityType("sharedColumnParent");
		EntityType line = DOMAIN_TYPE.entityType("sharedColumnLine");
		EntityType entityType = DOMAIN_TYPE.entityType("sharedForeignKeyColumn");
		Column<Integer> id = entityType.integerColumn("id");
		Column<Integer> parentId = entityType.integerColumn("parent_id");
		Column<Integer> lineNo = entityType.integerColumn("line_no");
		ForeignKey parentFk = entityType.foreignKey("parent_fk", parentId, parent.integerColumn("id"));
		ForeignKey lineFk = entityType.foreignKey("line_fk",
						parentId, line.integerColumn("parent_id"),
						lineNo, line.integerColumn("line_no"));

		// both setting parent_id
		assertThrows(IllegalArgumentException.class, () -> entityType.as()
						.attributes(
										id.as().primaryKey(),
										parentId.as().column(),
										lineNo.as().column(),
										parentFk.as().foreignKey(),
										lineFk.as().foreignKey())
						.build());
		// the parent setting it, the line reading it
		entityType.as()
						.attributes(
										id.as().primaryKey(),
										parentId.as().column(),
										lineNo.as().column(),
										parentFk.as().foreignKey(),
										lineFk.as().foreignKey().readOnly(parentId))
						.build();
		// neither setting it, the column set on its own
		EntityDefinition definition = entityType.as()
						.attributes(
										id.as().primaryKey(),
										parentId.as().column(),
										lineNo.as().column(),
										parentFk.as().foreignKey().readOnly(parentId),
										lineFk.as().foreignKey().readOnly(parentId))
						.build();
		// the foreign keys each column belongs to, the collection the definition's own, so it can not be modified
		Collection<ForeignKeyDefinition> parentIdForeignKeys = definition.foreignKeys().definitions(parentId);
		assertEquals(2, parentIdForeignKeys.size());
		assertThrows(UnsupportedOperationException.class, parentIdForeignKeys::clear);
		assertEquals(2, definition.foreignKeys().definitions(parentId).size());
		assertEquals(1, definition.foreignKeys().definitions(lineNo).size());
		assertTrue(definition.foreignKeys().definitions(id).isEmpty());
	}

	@Test
	void invalidDenormalizedAttribute() {
		Property<String> denormalized = Employee.TYPE.stringProperty("denormalized");
		assertThrows(IllegalArgumentException.class, () -> Employee.TYPE.as()
						.attributes(
										Employee.ID.as()
														.primaryKey(),
										Employee.DEPARTMENT_NO.as()
														.column(),
										Employee.DEPARTMENT_FK.as()
														.foreignKey(),
										denormalized.as()
														.denormalized()
														.from(Employee.DEPARTMENT_FK)
														.using(Employee.JOB))// <- the problem
						.build());
	}

	@Test
	void testGroupByColumns() {
		EntityType entityType = DOMAIN_TYPE.entityType("testGroupByColumns");
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				add(entityType.as()
								.attributes(
												entityType.integerColumn("p0").as().primaryKey().aggregate(true),
												entityType.integerColumn("p1").as().column().groupBy(true),
												entityType.integerColumn("p2").as().column().groupBy(true))
								.build());
			}
		}
		Domain domain = new TestDomain();

		EntityDefinition definition = domain.entities().definition(entityType);

		assertTrue(definition.columns().definition((Column<?>) definition.attributes().get("p0")).aggregate());
		assertFalse(definition.columns().definition((Column<?>) definition.attributes().get("p0")).groupBy());

		assertFalse(definition.columns().definition((Column<?>) definition.attributes().get("p1")).aggregate());
		assertTrue(definition.columns().definition((Column<?>) definition.attributes().get("p1")).groupBy());

		assertFalse(definition.columns().definition((Column<?>) definition.attributes().get("p2")).aggregate());
		assertTrue(definition.columns().definition((Column<?>) definition.attributes().get("p2")).groupBy());
	}

	@Test
	void testSetHavingClause() {
		final String havingClause = "p1 > 1";
		EntityType entityType = DOMAIN_TYPE.entityType("testSetHavingClause");
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				add(entityType.as()
								.attributes(entityType.integerColumn("p0").as().primaryKey())
								.selectQuery(EntitySelectQuery.builder()
												.having(havingClause)
												.build())
								.build());
			}
		}
		Domain domain = new TestDomain();

		EntityDefinition definition = domain.entities().definition(entityType);
		assertEquals(havingClause, definition.selectQuery().orElseThrow(IllegalStateException::new).having());
	}

	@Test
	void testForeignKeyNullability() {
		Domain domain = new TestDomain();
		EntityValidator validator = new EntityValidator() {};
		Entity entity = domain.entities().entity(CompositeDetail.TYPE).build();
		assertFalse(validator.nullable(entity, CompositeDetail.COMPOSITE_DETAIL_MASTER_FK));
		entity = domain.entities().entity(Detail.TYPE).build();
		assertTrue(validator.nullable(entity, Detail.MASTER_FK));
	}

	@Test
	void testForeignPrimaryKey() {
		EntityType parent = DOMAIN_TYPE.entityType("parent");
		EntityType entityType = DOMAIN_TYPE.entityType("testForeignPrimaryKey");
		Column<Integer> integerColumn = entityType.integerColumn("column");
		ForeignKey foreignKey = entityType.foreignKey("fkColumn", integerColumn, parent.integerColumn("test"));
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				validateForeignKeys(false);
				add(entityType.as()
								.attributes(
												integerColumn.as().primaryKey(),
												foreignKey.as()
																.foreignKey()
																.caption("caption"))
								.build());
				validateForeignKeys(true);
			}
		}
		new TestDomain();
	}

	@Test
	void testAttributeConflict() {
		EntityType entityType = DOMAIN_TYPE.entityType("testAttributeConflict");
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				Column<Integer> integerColumn = entityType.integerColumn("col");
				add(entityType.as()
								.attributes(
												entityType.integerColumn("pk").as().primaryKey(),
												integerColumn.as().column(),
												integerColumn.as().column())
								.build());
			}
		}
		assertThrows(IllegalArgumentException.class, () -> new TestDomain());
	}

	@Test
	void testLinkedAttributes() {
		EntityType entityType = DOMAIN_TYPE.entityType("testLinkedAttributes");
		Column<Integer> pk = entityType.integerColumn("pk");
		Column<Integer> column1 = entityType.integerColumn("1");
		Column<Integer> column2 = entityType.integerColumn("2");
		Property<Integer> der = entityType.integerProperty("der");
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				add(entityType.as()
								.attributes(
												pk.as().primaryKey(),
												column1.as().column(),
												column2.as().column(),
												der.as()
																.derived()
																.from(column1, column2)
																.with(values -> null))
								.build());
			}
		}
		Domain domain = new TestDomain();

		EntityDefinition definition = domain.entities().definition(entityType);
		assertFalse(definition.attributes().derivedFrom(column1).isEmpty());
		assertFalse(definition.attributes().derivedFrom(column2).isEmpty());
	}

	@Test
	void testDefaultStringProvider() {
		EntityType entityType = DOMAIN_TYPE.entityType("testDefaultStringProvider");
		Column<Integer> attribute = entityType.integerColumn("attribute");
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				add(entityType.as()
								.attributes(attribute.as().primaryKey()).build());
			}
		}
		Entities entities = new TestDomain().entities();

		Entity entity = entities.entity(entityType).build();
		entity.set(attribute, 1);
		assertEquals("testDefaultStringProvider: attribute: 1", entity.toString());
	}

	@Test
	void nullFormatter() {
		EntityType entityType = DOMAIN_TYPE.entityType("nullFormatter");
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				add(entityType.as()
								.attributes(entityType.integerColumn("attribute").as().primaryKey())
								.formatter((Function<Entity, String>) null)
								.build());
			}
		}
		assertThrows(NullPointerException.class, () -> new TestDomain());
	}

	@Test
	void formatter() {
		EntityType entityType = DOMAIN_TYPE.entityType("formatter");
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				add(entityType.as()
								.attributes(entityType.integerColumn("attribute").as().primaryKey())
								.formatter(entity -> "test")
								.build());
			}
		}
		Entities entities = new TestDomain().entities();

		Entity entity = entities.entity(entityType).build();
		assertEquals("test", entity.toString());
	}

	@Test
	void orderByColumnNotInEntity() {
		EntityType entityType = DOMAIN_TYPE.entityType("orderByColumn");
		EntityType otherType = DOMAIN_TYPE.entityType("orderByColumnOther");
		Column<Integer> id = entityType.integerColumn("id");
		Column<String> name = entityType.stringColumn("name");
		// a column of another entity
		assertThrows(IllegalArgumentException.class, () -> entityType.as()
						.attributes(id.as().primaryKey(), name.as().column())
						.orderBy(OrderBy.ascending(otherType.stringColumn("name"))));
		// a column of this one, not defined
		assertThrows(IllegalArgumentException.class, () -> entityType.as()
						.attributes(id.as().primaryKey())
						.orderBy(OrderBy.ascending(name)));
		EntityDefinition definition = entityType.as()
						.attributes(id.as().primaryKey(), name.as().column())
						.orderBy(OrderBy.ascending(name))
						.build();
		assertEquals(name, definition.orderBy().orElseThrow(IllegalStateException::new).columns().get(0).column());
	}

	@Test
	void formatterAttributeNotInEntity() {
		EntityType entityType = DOMAIN_TYPE.entityType("formatterAttribute");
		EntityType otherType = DOMAIN_TYPE.entityType("formatterAttributeOther");
		Column<Integer> id = entityType.integerColumn("id");
		Column<String> name = entityType.stringColumn("name");
		// an attribute of another entity
		assertThrows(IllegalArgumentException.class, () -> entityType.as()
						.attributes(id.as().primaryKey(), name.as().column())
						.formatter(otherType.stringColumn("name")));
		// one of this entity, not defined
		assertThrows(IllegalArgumentException.class, () -> entityType.as()
						.attributes(id.as().primaryKey())
						.formatter(name));
		EntityDefinition definition = entityType.as()
						.attributes(id.as().primaryKey(), name.as().column())
						.formatter(name)
						.build();
		assertEquals("name", definition.entity(java.util.Collections.singletonMap(name, "name")).toString());
	}

	@Test
	void nullKeyGenerator() {
		EntityType entityType = DOMAIN_TYPE.entityType("nullKeyGenerator");
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				add(entityType.as()
								.attributes(entityType.integerColumn("attribute").as()
												.primaryKey()
												.generator(null))
								.build());
			}
		}
		assertThrows(NullPointerException.class, () -> new TestDomain());
	}

	@Test
	void keyGenerator() {
		EntityType entityType = DOMAIN_TYPE.entityType("keyGenerator");
		Column<Integer> idColumn = entityType.integerColumn("attribute");
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				add(entityType.as()
								.attributes(idColumn.as()
												.primaryKey().generator(automatic("table")))
								.build());
			}
		}
		Domain domain = new TestDomain();

		EntityDefinition definition = domain.entities().definition(entityType);
		ColumnDefinition<Integer> columnDefinition = definition.columns().definition(idColumn);
		assertNotNull(columnDefinition.generator());
		assertTrue(columnDefinition.generated());
		assertFalse(columnDefinition.generator().inserted());
	}

	@Test
	void compositeKeySingleValueConstructor() {
		assertThrows(IllegalStateException.class, () -> new TestDomain().entities()
						.primaryKey(CompositeMaster.TYPE, 1L));
	}

	@Test
	void singleValueConstructorWrongType() {
		assertThrows(IllegalArgumentException.class, () -> new TestDomain().entities()
						.primaryKey(Department.TYPE, 1L));
	}

	@Test
	void i18n() throws IOException, ClassNotFoundException {
		EntityType entityType = DOMAIN_TYPE.entityType("i18n", DefaultEntityDefinitionTest.class.getName());
		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				add(entityType.as()
								.attributes(entityType.integerColumn("attribute").as().primaryKey())
								.captionResource("test")
								.descriptionResource("test.description")
								.build());
			}
		}
		Domain domain = new TestDomain();

		EntityDefinition definition = domain.entities().definition(entityType);

		Locale.setDefault(new Locale("en", "EN"));
		assertEquals("Test", definition.caption());
		assertEquals("Description", definition.description().orElse(null));

		definition = Serializer.deserialize(Serializer.serialize(definition));

		Locale.setDefault(new Locale("is", "IS"));
		assertEquals("Prufa", definition.caption());
		assertEquals("Lysing", definition.description().orElse(null));
	}

	@Test
	void captionPrecedence() {
		EntityType entityType = DOMAIN_TYPE.entityType("test", DefaultEntityDefinitionTest.class.getName());

		Locale.setDefault(new Locale("en", "EN"));
		// An explicit caption wins over the entity resource bundle,
		// even when a matching bundle key ("test") is available
		EntityDefinition explicitCaption = entityType.as()
						.attributes(entityType.integerColumn("attribute").as().primaryKey())
						.caption("Explicit")
						.build();
		assertEquals("Explicit", explicitCaption.caption());

		// No explicit caption falls back to the bundle
		EntityDefinition bundleCaption = entityType.as()
						.attributes(entityType.integerColumn("attribute").as().primaryKey())
						.build();
		assertEquals("Test", bundleCaption.caption());

		// caption and captionResource are mutually exclusive, in both directions
		assertThrows(IllegalStateException.class, () -> entityType.as()
						.attributes(entityType.integerColumn("attribute").as().primaryKey())
						.caption("Explicit")
						.captionResource("test"));
		assertThrows(IllegalStateException.class, () -> entityType.as()
						.attributes(entityType.integerColumn("attribute").as().primaryKey())
						.captionResource("test")
						.caption("Explicit"));
	}

	@Test
	void descriptionPrecedence() {
		EntityType entityType = DOMAIN_TYPE.entityType("test", DefaultEntityDefinitionTest.class.getName());

		Locale.setDefault(new Locale("en", "EN"));
		// A description given wins over the entity resource bundle,
		// even when a matching bundle key ("test.description") is available, as a caption does
		EntityDefinition explicitDescription = entityType.as()
						.attributes(entityType.integerColumn("attribute").as().primaryKey())
						.description("Explicit")
						.build();
		assertEquals("Explicit", explicitDescription.description().orElse(null));

		// None given falls back to the bundle
		EntityDefinition bundleDescription = entityType.as()
						.attributes(entityType.integerColumn("attribute").as().primaryKey())
						.build();
		assertEquals("Description", bundleDescription.description().orElse(null));

		// description and descriptionResource are mutually exclusive, in both directions
		assertThrows(IllegalStateException.class, () -> entityType.as()
						.attributes(entityType.integerColumn("attribute").as().primaryKey())
						.description("Explicit")
						.descriptionResource("test.description"));
		assertThrows(IllegalStateException.class, () -> entityType.as()
						.attributes(entityType.integerColumn("attribute").as().primaryKey())
						.descriptionResource("test.description")
						.description("Explicit"));
	}

	@Test
	void comparatorSerialized() throws IOException, ClassNotFoundException {
		EntityType entityType = DOMAIN_TYPE.entityType("comparator");
		// The default comparator is the one of the JVM using the definition, a client's, collating by its locale,
		// and not one received with the definition, the server having asked for it or not
		EntityDefinition defaultComparator = entityType.as()
						.attributes(entityType.integerColumn("attribute").as().primaryKey())
						.build();
		assertSame(Text.collator(), defaultComparator.comparator());
		defaultComparator = Serializer.deserialize(Serializer.serialize(defaultComparator));
		assertSame(Text.collator(), defaultComparator.comparator());
		// A comparator given is received with the definition
		EntityDefinition givenComparator = entityType.as()
						.attributes(entityType.integerColumn("attribute").as().primaryKey())
						.comparator(new ByKey())
						.build();
		assertInstanceOf(ByKey.class, givenComparator.comparator());
		givenComparator = Serializer.deserialize(Serializer.serialize(givenComparator));
		assertInstanceOf(ByKey.class, givenComparator.comparator());
	}

	private static final class ByKey implements Comparator<Entity>, java.io.Serializable {

		@Override
		public int compare(Entity entity1, Entity entity2) {
			return Integer.compare(entity1.primaryKey().hashCode(), entity2.primaryKey().hashCode());
		}
	}

	@Test
	void selectTableEmpty() {
		EntityType entityType = DOMAIN_TYPE.entityType("selectTableEmpty");
		assertThrows(IllegalArgumentException.class, () -> entityType.as()
						.attributes(entityType.integerColumn("attribute").as().primaryKey())
						.selectTable(""));
		assertThrows(IllegalArgumentException.class, () -> entityType.as()
						.attributes(entityType.integerColumn("attribute").as().primaryKey())
						.table(""));
	}

	@Test
	void foreignKeyDefinitionIndependentOfBuilder() {
		EntityType entityType = DOMAIN_TYPE.entityType("independentOfBuilder");
		EntityType referencedType = DOMAIN_TYPE.entityType("independentOfBuilderReferenced");
		Column<Integer> first = entityType.integerColumn("first");
		Column<Integer> second = entityType.integerColumn("second");
		ForeignKey foreignKey = entityType.foreignKey("fk",
						first, referencedType.integerColumn("first"),
						second, referencedType.integerColumn("second"));
		ForeignKeyDefinition.Builder builder = foreignKey.as().foreignKey().readOnly(first);
		ForeignKeyDefinition definition = (ForeignKeyDefinition) builder.build();
		// the builder used further, for another definition
		builder.readOnly(second);
		assertTrue(definition.readOnly(first));
		assertFalse(definition.readOnly(second));
	}

	@Test
	void entityTypeMismatch() {
		EntityType entityType1 = DOMAIN_TYPE.entityType("mismatch1");
		EntityType entityType2 = DOMAIN_TYPE.entityType("mismatch2");

		class TestDomain extends DomainModel {
			public TestDomain() {
				super(DOMAIN_TYPE);
				add(entityType1.as()
								.attributes(entityType2.integerColumn("attribute").as().primaryKey()).build());
			}
		}
		assertThrows(IllegalArgumentException.class, () -> new TestDomain());

		class TestDomain2 extends DomainModel {
			public TestDomain2() {
				super(DOMAIN_TYPE);
				add(entityType1.as()
								.attributes(
												entityType1.integerColumn("attribute").as().primaryKey(),
												entityType2.integerColumn("attribute").as().column())
								.build());
			}
		}

		assertThrows(IllegalArgumentException.class, () -> new TestDomain2());
	}
}
