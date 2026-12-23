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
package is.codion.framework.domain.entity.attribute;

import is.codion.common.utilities.Serializer;
import is.codion.framework.domain.DomainModel;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Column.Converter;
import is.codion.framework.domain.entity.query.EntitySelectQuery;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.*;

public final class ReferencedValueTest {

	private static final DomainType DOMAIN = DomainType.domainType("referencedValueTest");

	interface Rank {
		EntityType TYPE = DOMAIN.entityType("rank");
		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
		Column<Boolean> EXTINCT = TYPE.booleanColumn("extinct");
	}

	interface Taxon {
		EntityType TYPE = DOMAIN.entityType("taxon");
		Column<Integer> ID = TYPE.integerColumn("taxon_id");
		Column<Integer> LANGUAGE = TYPE.integerColumn("language_id");
		Column<String> NAME = TYPE.stringColumn("name");
		Column<Integer> RANK_ID = TYPE.integerColumn("rank_id");
		Column<String> RANK_NAME = TYPE.stringColumn("rank_name");
		ForeignKey RANK_FK = TYPE.foreignKey("rank_fk", RANK_ID, Rank.ID);
	}

	interface Observation {
		EntityType TYPE = DOMAIN.entityType("observation");
		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> TAXON_ID = TYPE.integerColumn("taxon_id");
		Column<Integer> LANGUAGE = TYPE.integerColumn("language_id");
		Column<String> TAXON_NAME = TYPE.stringColumn("taxon_name");
		Column<Integer> RANK_ID = TYPE.integerColumn("rank_id");
		Column<String> RANK_NAME = TYPE.stringColumn("rank_name");
		Column<Boolean> EXTINCT = TYPE.booleanColumn("extinct");
		ForeignKey TAXON_FK = TYPE.foreignKey("taxon_fk", TAXON_ID, Taxon.ID);
		ForeignKey TAXON_LANGUAGE_FK = TYPE.foreignKey("taxon_language_fk", TAXON_ID, Taxon.ID, LANGUAGE, Taxon.LANGUAGE);
		ForeignKey RANK_FK = TYPE.foreignKey("rank_fk", RANK_ID, Rank.ID);
	}

	interface Employee {
		EntityType TYPE = DOMAIN.entityType("employee");
		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> MANAGER_ID = TYPE.integerColumn("manager_id");
		Column<String> NAME = TYPE.stringColumn("name");
		Column<String> OTHER_NAME = TYPE.stringColumn("other_name");
		ForeignKey MANAGER_FK = TYPE.foreignKey("manager_fk", MANAGER_ID, ID);
	}

	@Test
	void expression() {
		// the referenced column renamed, both having the same name
		assertEquals("(SELECT codion_s.codion_v FROM (SELECT name AS codion_v, taxon_id AS codion_1 FROM taxon) codion_s WHERE codion_s.codion_1 = taxon_id)",
						expression(observation(Observation.TAXON_NAME.as().subquery(Observation.TAXON_FK, Taxon.NAME)), Observation.TAXON_NAME));
		// a key of more than one column
		assertEquals("(SELECT codion_s.codion_v FROM (SELECT name AS codion_v, taxon_id AS codion_1, language_id AS codion_2 FROM taxon) codion_s "
										+ "WHERE codion_s.codion_1 = taxon_id AND codion_s.codion_2 = language_id)",
						expression(observation(Observation.TAXON_NAME.as().subquery(Observation.TAXON_LANGUAGE_FK, Taxon.NAME)), Observation.TAXON_NAME));
	}

	@Test
	void selectQuery() {
		Domain domain = new Domain(model -> {
			model.define(rank());
			model.define(Taxon.TYPE.as()
							.attributes(
											Taxon.ID.as().primaryKey().expression("t.taxon_id"),
											Taxon.LANGUAGE.as().column(),
											Taxon.NAME.as().column().expression("t.name"))
							.selectQuery(EntitySelectQuery.builder()
											.from("taxon t JOIN rank r ON t.rank_id = r.id")
											.where("r.id > 1")
											.build())
							.build());
			model.define(observation(Observation.TAXON_NAME.as().subquery(Observation.TAXON_FK, Taxon.NAME)));
		});
		assertEquals("(SELECT codion_s.codion_v FROM (SELECT t.name AS codion_v, t.taxon_id AS codion_1 FROM taxon t JOIN rank r ON t.rank_id = r.id "
						+ "WHERE r.id > 1) codion_s WHERE codion_s.codion_1 = taxon_id)", domain.expression(Observation.TAXON_NAME));
	}

	@Test
	void moreThanOneReferenceAway() {
		String taxonRankName = "(SELECT codion_s.codion_v FROM (SELECT name AS codion_v, id AS codion_1 FROM rank) codion_s WHERE codion_s.codion_1 = rank_id)";
		// the value one itself
		assertEquals("(SELECT codion_s.codion_v FROM (SELECT " + taxonRankName + " AS codion_v, taxon_id AS codion_1 FROM taxon) codion_s WHERE codion_s.codion_1 = taxon_id)",
						expression(observation(Observation.RANK_NAME.as().subquery(Observation.TAXON_FK, Taxon.RANK_NAME)), Observation.RANK_NAME));
		// a foreign key based on one
		String rankId = "(SELECT codion_s.codion_v FROM (SELECT rank_id AS codion_v, taxon_id AS codion_1 FROM taxon) codion_s WHERE codion_s.codion_1 = taxon_id)";
		assertEquals("(SELECT codion_s.codion_v FROM (SELECT name AS codion_v, id AS codion_1 FROM rank) codion_s WHERE codion_s.codion_1 = " + rankId + ")",
						expression(observation(
										Observation.RANK_ID.as().subquery(Observation.TAXON_FK, Taxon.RANK_ID),
										Observation.RANK_FK.as().foreignKey(),
										Observation.RANK_NAME.as().subquery(Observation.RANK_FK, Rank.NAME)), Observation.RANK_NAME));
	}

	@Test
	void referencedEntityDefinedLater() {
		EntityDefinition observation = observation(Observation.TAXON_NAME.as().subquery(Observation.TAXON_FK, Taxon.NAME));
		Domain domain = new Domain(model -> {
			model.withoutValidation();
			model.define(observation);
			// not available until the entity referenced has been defined
			assertTrue(assertThrows(IllegalStateException.class, () -> observation.columns().definition(Observation.TAXON_NAME).expression())
							.getMessage().contains(Observation.TAXON_FK.toString()));
			model.define(taxon());
			model.define(rank());
		});
		assertTrue(domain.expression(Observation.TAXON_NAME).contains("FROM taxon"));
	}

	@Test
	void columns() {
		ColumnDefinition<String> definition = definition(observation(Observation.TAXON_NAME.as()
						.subquery(Observation.TAXON_FK, Taxon.NAME)
						.caption("Taxon")), Observation.TAXON_NAME);
		assertTrue(definition.readOnly());
		assertTrue(definition.selected());
		assertEquals("Taxon", definition.caption());
		assertThrows(UnsupportedOperationException.class, () -> Observation.TAXON_NAME.as()
						.subquery(Observation.TAXON_FK, Taxon.NAME)
						.readOnly(false));
		assertThrows(UnsupportedOperationException.class, () -> Observation.TAXON_NAME.as()
						.subquery(Observation.TAXON_FK, Taxon.NAME)
						.expression("name"));
		// a foreign key from another entity, and a column from another one than the one referenced
		assertThrows(IllegalArgumentException.class, () -> Observation.TAXON_NAME.as().subquery(Taxon.RANK_FK, Rank.NAME));
		assertThrows(IllegalArgumentException.class, () -> Observation.TAXON_NAME.as().subquery(Observation.TAXON_FK, Rank.NAME));
		// a foreign key missing from the entity
		assertThrows(IllegalArgumentException.class, () -> Observation.TYPE.as()
						.attributes(
										Observation.ID.as().primaryKey(),
										Observation.TAXON_ID.as().column(),
										Observation.TAXON_NAME.as().subquery(Observation.TAXON_FK, Taxon.NAME))
						.build());
		// a column missing from the entity referenced
		assertThrows(IllegalArgumentException.class, () -> new Domain(model -> {
			model.define(Taxon.TYPE.as().attributes(Taxon.ID.as().primaryKey(), Taxon.LANGUAGE.as().column()).build());
			model.define(observation(Observation.TAXON_NAME.as().subquery(Observation.TAXON_FK, Taxon.NAME)));
		}));
	}

	@Test
	void converter() {
		Domain domain = new Domain(model -> {
			model.define(rank());
			model.define(taxon());
			model.define(observation(
							Observation.RANK_ID.as().column(),
							Observation.RANK_FK.as().foreignKey(),
							Observation.EXTINCT.as()
											.subquery(Observation.RANK_FK, Rank.EXTINCT)
											.converter(Integer.class, new BooleanConverter())));
		});
		assertTrue(domain.expression(Observation.EXTINCT).contains("extinct AS codion_v"));
		// missing from this one
		assertTrue(assertThrows(IllegalArgumentException.class, () -> new Domain(model -> {
			model.define(rank());
			model.define(taxon());
			model.define(observation(
							Observation.RANK_ID.as().column(),
							Observation.RANK_FK.as().foreignKey(),
							Observation.EXTINCT.as().subquery(Observation.RANK_FK, Rank.EXTINCT)));
		})).getMessage().contains(Rank.EXTINCT.toString()));
	}

	@Test
	void containingItself() {
		// itself in the row referenced, by way of another, and by way of the foreign key
		assertThrows(IllegalStateException.class, () -> new Domain(model -> model.define(Employee.TYPE.as()
						.attributes(
										Employee.ID.as().primaryKey(),
										Employee.MANAGER_ID.as().column(),
										Employee.MANAGER_FK.as().foreignKey(),
										Employee.NAME.as().subquery(Employee.MANAGER_FK, Employee.NAME))
						.build())));
		assertThrows(IllegalStateException.class, () -> new Domain(model -> model.define(Employee.TYPE.as()
						.attributes(
										Employee.ID.as().primaryKey(),
										Employee.MANAGER_ID.as().column(),
										Employee.MANAGER_FK.as().foreignKey(),
										Employee.NAME.as().subquery(Employee.MANAGER_FK, Employee.OTHER_NAME),
										Employee.OTHER_NAME.as().subquery(Employee.MANAGER_FK, Employee.NAME))
						.build())));
		assertThrows(IllegalStateException.class, () -> new Domain(model -> model.define(Employee.TYPE.as()
						.attributes(
										Employee.ID.as().primaryKey(),
										Employee.MANAGER_ID.as().subquery(Employee.MANAGER_FK, Employee.ID),
										Employee.MANAGER_FK.as().foreignKey(),
										Employee.NAME.as().column())
						.build())));
		// the name of the manager, and of the manager's manager
		Domain domain = new Domain(model -> model.define(Employee.TYPE.as()
						.attributes(
										Employee.ID.as().primaryKey(),
										Employee.MANAGER_ID.as().column(),
										Employee.MANAGER_FK.as().foreignKey(),
										Employee.NAME.as().column(),
										Employee.OTHER_NAME.as().subquery(Employee.MANAGER_FK, Employee.NAME))
						.build()));
		assertTrue(domain.expression(Employee.OTHER_NAME).contains("FROM employee"));
	}

	@Test
	void receivedFromServer() throws IOException, ClassNotFoundException {
		Domain domain = domain(observation(Observation.TAXON_NAME.as()
						.subquery(Observation.TAXON_FK, Taxon.NAME)
						.caption("Taxon")));
		EntityDefinition received = Serializer.<Entities>deserialize(Serializer.serialize(domain.entities()))
						.definition(Observation.TYPE);
		ColumnDefinition<String> definition = received.columns().definition(Observation.TAXON_NAME);
		assertEquals("Taxon", definition.caption());
		assertTrue(definition.readOnly());
		assertThrows(IllegalStateException.class, definition::expression);
	}

	private static EntityDefinition rank() {
		return Rank.TYPE.as()
						.attributes(
										Rank.ID.as().primaryKey(),
										Rank.NAME.as().column(),
										Rank.EXTINCT.as().column().converter(Integer.class, new BooleanConverter()))
						.build();
	}

	private static EntityDefinition taxon() {
		return Taxon.TYPE.as()
						.attributes(
										Taxon.ID.as().primaryKey(),
										Taxon.LANGUAGE.as().column(),
										Taxon.NAME.as().column(),
										Taxon.RANK_ID.as().column(),
										Taxon.RANK_FK.as().foreignKey(),
										Taxon.RANK_NAME.as().subquery(Taxon.RANK_FK, Rank.NAME))
						.build();
	}

	private static EntityDefinition observation(AttributeDefinition.Builder<?, ?>... attributes) {
		List<AttributeDefinition.Builder<?, ?>> definitions = new ArrayList<>();
		definitions.add(Observation.ID.as().primaryKey());
		definitions.add(Observation.TAXON_ID.as().column());
		definitions.add(Observation.LANGUAGE.as().column());
		definitions.add(Observation.TAXON_FK.as().foreignKey());
		definitions.add(Observation.TAXON_LANGUAGE_FK.as().foreignKey().readOnly(Observation.TAXON_ID));
		definitions.addAll(asList(attributes));

		return Observation.TYPE.as()
						.attributes(definitions)
						.build();
	}

	private static Domain domain(EntityDefinition observation) {
		return new Domain(model -> {
			model.define(rank());
			model.define(taxon());
			model.define(observation);
		});
	}

	private static String expression(EntityDefinition observation, Column<?> column) {
		return domain(observation).expression(column);
	}

	private static <T> ColumnDefinition<T> definition(EntityDefinition observation, Column<T> column) {
		return domain(observation).entities().definition(Observation.TYPE).columns().definition(column);
	}

	private static final class Domain extends DomainModel {

		private Domain(Consumer<Domain> definer) {
			super(DOMAIN);
			definer.accept(this);
		}

		private void define(EntityDefinition definition) {
			add(definition);
		}

		private void withoutValidation() {
			validateForeignKeys(false);
		}

		private String expression(Column<?> column) {
			return entities().definition(column.entityType()).columns().definition(column).expression();
		}
	}

	private static final class BooleanConverter implements Converter<Boolean, Integer> {

		@Override
		public Integer toColumn(Boolean value, Statement statement) {
			return value ? 1 : 0;
		}

		@Override
		public Boolean fromColumn(Integer columnValue) {
			return columnValue == 1;
		}
	}
}
