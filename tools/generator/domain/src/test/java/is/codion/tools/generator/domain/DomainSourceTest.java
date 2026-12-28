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
package is.codion.tools.generator.domain;

import is.codion.common.db.database.Database;
import is.codion.common.utilities.user.User;
import is.codion.framework.domain.DomainModel;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.db.SchemaDomain;
import is.codion.framework.domain.db.SchemaDomain.SchemaSettings;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.AttributeDefinition;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ForeignKey;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;

import static is.codion.framework.domain.DomainType.domainType;
import static is.codion.framework.domain.entity.attribute.Column.Generator.identity;
import static java.util.Arrays.asList;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.*;

public final class DomainSourceTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	@Test
	void petstore() throws Exception {
		try (Connection connection = Database.instance().createConnection(UNIT_TEST_USER)) {
			SchemaSettings schemaSettings = SchemaSettings.builder()
							.primaryKeyColumnSuffix("_id")
							.auditColumnNames("insert_user", "insert_time")
							.hideAuditColumns(true)
							.build();
			SchemaDomain schemaDomain = SchemaDomain.schemaDomain(connection.getMetaData(), "PETSTORE", schemaSettings);
			String domainPackage = "is.codion.petstore.domain";
			Set<EntityType> dtos = schemaDomain.entities().definitions().stream()
							.map(EntityDefinition::type)
							.collect(toSet());
			dtos.removeIf(entityType ->
							entityType.name().equalsIgnoreCase("petstore.tag") ||
											entityType.name().equalsIgnoreCase("petstore.tag_item") ||
											entityType.name().equalsIgnoreCase("petstore.address"));
			DomainSource domainSource = DomainSource.builder()
							.domain(schemaDomain)
							.domainPackage(domainPackage)
							.dtos(dtos)
							.i18n(true)
							.auditColumnNames(schemaSettings.auditColumnNames())
							.build();
			String petstoreApi = textFileContents(DomainSourceTest.class, "PetstoreAPI.java");
			assertEquals(petstoreApi, domainSource.api());
			String petstoreImpl = textFileContents(DomainSourceTest.class, "PetstoreImpl.java");
			assertEquals(petstoreImpl, domainSource.implementation());
			domainSource = DomainSource.builder()
							.domain(schemaDomain)
							.domainPackage(domainPackage)
							.dtos(dtos)
							.auditColumnNames(schemaSettings.auditColumnNames())
							.build();
			String petstoreCombined = textFileContents(DomainSourceTest.class, "Petstore.java");
			assertEquals(petstoreCombined, domainSource.combined());
			String productProperties = textFileContents(DomainSourceTest.class, "petstore_product.properties");
			assertEquals(productProperties, domainSource.i18n(schemaDomain.entities().definition("petstore.product").type()));
			String petstoreTest = textFileContents(DomainSourceTest.class, "PetstoreTest.java");
			assertEquals(petstoreTest, domainSource.testCombined());
		}
	}

	@Test
	void chinook() throws Exception {
		try (Connection connection = Database.instance().createConnection(UNIT_TEST_USER)) {
			SchemaDomain schemaDomain = SchemaDomain.schemaDomain(connection.getMetaData(), "CHINOOK");
			String domainPackage = "is.codion.chinook.domain";
			DomainSource domainSource = DomainSource.builder()
							.domain(schemaDomain)
							.domainPackage(domainPackage)
							.dtos(entityTypes(schemaDomain))
							.build();
			String chinookApi = textFileContents(DomainSourceTest.class, "ChinookAPI.java");
			assertEquals(chinookApi, domainSource.api());
			String chinookImpl = textFileContents(DomainSourceTest.class, "ChinookImpl.java");
			assertEquals(chinookImpl, domainSource.implementation());
			String chinookCombined = textFileContents(DomainSourceTest.class, "Chinook.java");
			assertEquals(chinookCombined, domainSource.combined());
		}
	}

	@Test
	void world() throws Exception {
		try (Connection connection = Database.instance().createConnection(UNIT_TEST_USER)) {
			SchemaDomain schemaDomain = SchemaDomain.schemaDomain(connection.getMetaData(), "WORLD", SchemaSettings.builder()
							.viewSuffix("_v")
							.build());
			String domainPackage = "is.codion.world.domain";
			DomainSource domainSource = DomainSource.builder()
							.domain(schemaDomain)
							.domainPackage(domainPackage)
							.dtos(entityTypes(schemaDomain))
							.build();
			String worldApi = textFileContents(DomainSourceTest.class, "WorldAPI.java");
			assertEquals(worldApi, domainSource.api());
			String worldImpl = textFileContents(DomainSourceTest.class, "WorldImpl.java");
			assertEquals(worldImpl, domainSource.implementation());
			String worldCombined = textFileContents(DomainSourceTest.class, "World.java");
			assertEquals(worldCombined, domainSource.combined());
		}
	}

	@Test
	void sharedForeignKeyColumns() throws Exception {
		try (Connection connection = Database.instance().createConnection(UNIT_TEST_USER)) {
			SchemaDomain schemaDomain = SchemaDomain.schemaDomain(connection.getMetaData(), "SAMPLES");
			String source = DomainSource.builder()
							.domain(schemaDomain)
							.domainPackage("is.codion.samples.domain")
							.build()
							.combined()
							.lines()
							.map(String::strip)
							.collect(joining("\n"));
			// the maturity reading the species column the species sets, and one of the measure's two foreign keys on its key
			// reading it, the two named by the tables they reference
			assertEquals(1, occurrences(source, ".readOnly(Otolith.SPECIES_NO)"), source);
			assertEquals(1, occurrences(source, ".readOnly(Measure.ID)"), source);
			assertTrue(source.contains("ForeignKey ID_LABEL_FK = TYPE.foreignKey(\"id_label_fk\""), source);
			assertTrue(source.contains("ForeignKey ID_REMARK_FK = TYPE.foreignKey(\"id_remark_fk\""), source);
		}
	}

	@Test
	void namesNotIdentifiers(@TempDir Path directory) throws Exception {
		try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:names"); Statement statement = connection.createStatement()) {
			statement.execute("create schema \"MY-SCHEMA\"");
			statement.execute("set schema \"MY-SCHEMA\"");
			statement.execute("create table package (id integer primary key, class varchar(10))");
			statement.execute("create table \"2ND TABLE\" (id integer primary key, \"2ND\" integer, \"PER CENT\" integer, \"PACKAGE-ID\" integer references package)");
			statement.execute("create view \"A-VIEW\" as select 1 as id");
			SchemaDomain schemaDomain = SchemaDomain.schemaDomain(connection.getMetaData(), "MY-SCHEMA");
			DomainSource domainSource = DomainSource.builder()
							.domain(schemaDomain)
							.domainPackage("")
							.dtos(schemaDomain.entities().definitions().stream()
											.map(EntityDefinition::type)
											.collect(toSet()))
							.build();
			String source = domainSource.combined();
			assertTrue(source.contains("interface _2ndTable "), source);
			assertTrue(source.contains("Column<Integer> PER_CENT = TYPE.integerColumn(\"per cent\")"), source);
			assertTrue(source.contains("ForeignKey PACKAGE_ID_FK = "), source);
			assertTrue(source.contains("EntityDefinition package_()"), source);

			Path file = directory.resolve("MySchema.java");
			Files.write(file, source.getBytes(StandardCharsets.UTF_8));
			JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
			StringWriter output = new StringWriter();
			String classPath = System.getProperty("java.class.path") + File.pathSeparator + System.getProperty("jdk.module.path", "");
			try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(null, null, null)) {
				assertTrue(compiler.getTask(output, fileManager, null, asList("-d", directory.toString(), "-cp", classPath),
								null, fileManager.getJavaFileObjects(file.toFile())).call(), output::toString);
			}

			Properties properties = new Properties();
			properties.load(new StringReader(domainSource.i18n(schemaDomain.entities().definitions().stream()
							.map(EntityDefinition::type)
							.filter(entityType -> entityType.name().endsWith("2nd table"))
							.findFirst()
							.orElseThrow())));
			assertEquals("Per cent", properties.getProperty("per cent"));
			assertNotNull(properties.getProperty("my-schema.2nd table"));
		}
	}

	@Test
	void identifiersNotLowerCase() throws Exception {
		try (Connection connection = Database.instance().createConnection(UNIT_TEST_USER)) {
			SchemaDomain schemaDomain = SchemaDomain.schemaDomain(connection.getMetaData(), "SAMPLES", SchemaSettings.builder()
							.lowerCaseIdentifiers(false)
							.build());
			String source = DomainSource.builder()
							.domain(schemaDomain)
							.domainPackage("is.codion.samples.domain")
							.build()
							.combined();
			// H2 holds the names in upper case, written as the schema domain gives them
			assertTrue(source.contains("EntityType TYPE = DOMAIN.entityType(\"SAMPLES.SPECIES\");"), source);
			assertTrue(source.contains("Column<Integer> SPECIES_NO = TYPE.integerColumn(\"SPECIES_NO\");"), source);
			assertTrue(source.contains("ForeignKey ID_LABEL_FK = TYPE.foreignKey(\"ID_LABEL_FK\""), source);
		}
	}

	@Test
	void caseSensitiveNames() throws Exception {
		try (Connection connection = Database.instance().createConnection(UNIT_TEST_USER)) {
			SchemaDomain schemaDomain = SchemaDomain.schemaDomain(connection.getMetaData(), "GBIF");
			String source = DomainSource.builder()
							.domain(schemaDomain)
							.domainPackage("is.codion.gbif.domain")
							.dtos(entityTypes(schemaDomain))
							.build()
							.combined()
							.lines()
							.map(String::strip)
							.collect(joining("\n"));
			// the names keep their case, the camel case splitting the java names
			assertTrue(source.contains("interface Occurrence {"), source);
			assertTrue(source.contains("EntityType TYPE = DOMAIN.entityType(\"gbif.Occurrence\");"), source);
			assertTrue(source.contains("Column<String> VERBATIM_LOCALITY = TYPE.stringColumn(\"verbatimLocality\");"), source);
			assertTrue(source.contains("ForeignKey DATASET_ID_FK = TYPE.foreignKey(\"datasetID_fk\", DATASET_ID, Dataset.DATASET_ID);"), source);
			assertTrue(source.contains("interface OccurrenceExportView {"), source);
			assertTrue(source.contains("String verbatimLocality"), source);
			// quoted in SQL
			assertTrue(source.contains(".table(\"gbif.\\\"Occurrence\\\"\")"), source);
			assertTrue(source.contains("Occurrence.VERBATIM_LOCALITY.as()\n.column()\n.name(\"\\\"verbatimLocality\\\"\")\n.caption(\"Verbatim locality\")"), source);
			// the folded ones not
			assertTrue(source.contains("Column<String> REMARKS = TYPE.stringColumn(\"remarks\");"), source);
			assertFalse(source.contains(".name(\"remarks\")"), source);
		}
	}

	private static int occurrences(String source, String text) {
		return source.split(Pattern.quote(text), -1).length - 1;
	}

	@Test
	void templates() {
		// the formatting is verified by the schema based tests above
		String source = DomainSource.builder()
						.domain(new TemplateDomain())
						.domainPackage("is.codion.templates.domain")
						.auditColumnNames(List.of("INSERT_TIME"))
						.build()
						.combined()
						.lines()
						.map(String::strip)
						.collect(joining("\n"));
		// identity keys of different types, a template for each type
		assertTrue(source.contains("private static final ColumnTemplate<Long> LONG_IDENTITY_KEY"));
		assertTrue(source.contains("private static final ColumnTemplate<Integer> INTEGER_IDENTITY_KEY"));
		assertTrue(source.contains("First.ID.as(LONG_IDENTITY_KEY),"));
		assertTrue(source.contains("Fourth.ID.as(INTEGER_IDENTITY_KEY),"));
		// a single column is not templated
		assertFalse(source.contains("ColumnTemplate<Short>"));
		assertTrue(source.contains("""
						Fifth.ID.as()
						.primaryKey()
						.generator(identity()))"""));
		// an audit column, the most common type templated, holding the calls its columns have in common
		assertTrue(source.contains("""
						private static final ColumnTemplate<LocalDateTime> INSERT_TIME = column -> column.as()
						.column()
						.caption("Inserted")
						.readOnly(true);"""));
		assertTrue(source.contains("First.INSERT_TIME.as(INSERT_TIME))"));
		// the rest following the template
		assertTrue(source.contains("""
						Second.INSERT_TIME.as(INSERT_TIME)
						.description("Inserted by a trigger"))"""));
		// a less common type is not templated
		assertTrue(source.contains("""
						Third.INSERT_TIME.as()
						.column()
						.caption("Inserted")
						.readOnly(true))"""));
	}

	private static final class TemplateDomain extends DomainModel {

		private static final DomainType DOMAIN = domainType("templates");

		private static final EntityType FIRST = DOMAIN.entityType("first");
		private static final Column<Long> FIRST_ID = FIRST.longColumn("id");
		private static final Column<LocalDateTime> FIRST_INSERT_TIME = FIRST.localDateTimeColumn("insert_time");

		private static final EntityType SECOND = DOMAIN.entityType("second");
		private static final Column<Long> SECOND_ID = SECOND.longColumn("id");
		private static final Column<LocalDateTime> SECOND_INSERT_TIME = SECOND.localDateTimeColumn("insert_time");

		private static final EntityType THIRD = DOMAIN.entityType("third");
		private static final Column<Integer> THIRD_ID = THIRD.integerColumn("id");
		private static final Column<LocalDate> THIRD_INSERT_TIME = THIRD.localDateColumn("insert_time");

		private static final EntityType FOURTH = DOMAIN.entityType("fourth");
		private static final Column<Integer> FOURTH_ID = FOURTH.integerColumn("id");
		private static final Column<String> FOURTH_NAME = FOURTH.stringColumn("name");

		private static final EntityType FIFTH = DOMAIN.entityType("fifth");
		private static final Column<Short> FIFTH_ID = FIFTH.shortColumn("id");

		private TemplateDomain() {
			super(DOMAIN);
			add(FIRST.as()
							.attributes(
											FIRST_ID.as()
															.primaryKey()
															.generator(identity()),
											FIRST_INSERT_TIME.as()
															.column()
															.caption("Inserted")
															.readOnly(true))
							.build());
			add(SECOND.as()
							.attributes(
											SECOND_ID.as()
															.primaryKey()
															.generator(identity()),
											SECOND_INSERT_TIME.as()
															.column()
															.caption("Inserted")
															.readOnly(true)
															.description("Inserted by a trigger"))
							.build());
			add(THIRD.as()
							.attributes(
											THIRD_ID.as()
															.primaryKey()
															.generator(identity()),
											THIRD_INSERT_TIME.as()
															.column()
															.caption("Inserted")
															.readOnly(true))
							.build());
			add(FOURTH.as()
							.attributes(
											FOURTH_ID.as()
															.primaryKey()
															.generator(identity()),
											FOURTH_NAME.as()
															.column()
															.caption("Name"))
							.build());
			add(FIFTH.as()
							.attributes(
											FIFTH_ID.as()
															.primaryKey()
															.generator(identity()))
							.build());
		}
	}

	@Test
	void typeColumns() {
		// TYPE being the entity type, a column or foreign key named type is prefixed by the name of its entity
		String source = DomainSource.builder()
						.domain(new TypeDomain())
						.domainPackage("is.codion.types.domain")
						.dtos(Set.of(TypeDomain.KIND, TypeDomain.PROGRESS))
						.build()
						.combined();
		assertTrue(source.contains("Column<String> KIND_TYPE = TYPE.stringColumn(\"type\");"), source);
		assertTrue(source.contains("Column<String> PROGRESS_TYPE = TYPE.stringColumn(\"type\");"), source);
		// both ends of a reference
		assertTrue(source.contains("ForeignKey TYPE_FK = TYPE.foreignKey(\"type_fk\", PROGRESS_TYPE, Kind.KIND_TYPE);"), source);
		assertTrue(source.contains("Progress.PROGRESS_TYPE.as()"), source);
		// the dtos, the foreign key's columns left out of its entity's
		assertTrue(source.contains("new Dto(kind.get(KIND_TYPE))"), source);
		assertTrue(source.contains(".with(KIND_TYPE, type)"), source);
		assertFalse(source.contains(" TYPE = TYPE."), source);
	}

	private static final class TypeDomain extends DomainModel {

		private static final DomainType DOMAIN = domainType("types");

		private static final EntityType KIND = DOMAIN.entityType("kind");
		private static final Column<String> KIND_TYPE = KIND.stringColumn("type");

		private static final EntityType PROGRESS = DOMAIN.entityType("progress");
		private static final Column<Integer> PROGRESS_ID = PROGRESS.integerColumn("id");
		private static final Column<String> PROGRESS_TYPE = PROGRESS.stringColumn("type");
		private static final ForeignKey PROGRESS_TYPE_FK = PROGRESS.foreignKey("type_fk", PROGRESS_TYPE, KIND_TYPE);

		private TypeDomain() {
			super(DOMAIN);
			add(KIND.as()
							.attributes(
											KIND_TYPE.as()
															.primaryKey())
							.build());
			add(PROGRESS.as()
							.attributes(
											PROGRESS_ID.as()
															.primaryKey(),
											PROGRESS_TYPE.as()
															.column(),
											PROGRESS_TYPE_FK.as()
															.foreignKey())
							.build());
		}
	}

	@Test
	void dependencyOrder() {
		// an entity after the ones it references, eleven of them referencing others, where the order once failed
		LibraryDomain domain = new LibraryDomain();
		String source = DomainSource.builder()
						.domain(domain)
						.domainPackage("is.codion.library.domain")
						.build()
						.combined();
		for (EntityDefinition definition : domain.entities().definitions()) {
			int index = source.indexOf(DomainSource.apiSearchString(definition));
			definition.foreignKeys().get().forEach(foreignKey -> {
				EntityDefinition referenced = domain.entities().definition(foreignKey.referencedType());
				assertTrue(source.indexOf(DomainSource.apiSearchString(referenced)) < index,
								referenced.type() + " after " + definition.type() + ", which references it");
			});
		}
	}

	private static final class LibraryDomain extends DomainModel {

		private static final DomainType DOMAIN = domainType("library");

		private LibraryDomain() {
			super(DOMAIN);
			validateForeignKeys(false);
			entity("albums");
			entity("contributors");
			entity("genres");
			entity("comments", "tracks");
			entity("contributor_album", "contributors", "albums");
			entity("contributor_track", "contributors", "tracks");
			entity("genre_track", "genres", "tracks");
			entity("library_album", "albums");
			entity("library_contributor", "contributors");
			entity("library_genre", "genres");
			entity("library_track", "tracks");
			entity("playlist_track", "tracks");
			entity("tracks", "albums");
			entity("works", "contributors");
		}

		private void entity(String name, String... referencedNames) {
			EntityType entityType = DOMAIN.entityType(name);
			List<AttributeDefinition.Builder<?, ?>> attributes = new ArrayList<>();
			attributes.add(entityType.integerColumn("id").as().primaryKey());
			for (String referencedName : referencedNames) {
				Column<Integer> column = entityType.integerColumn(referencedName + "_id");
				attributes.add(column.as().column());
				attributes.add(entityType.foreignKey(referencedName + "_fk", column,
								DOMAIN.entityType(referencedName).integerColumn("id")).as().foreignKey());
			}
			add(entityType.as().attributes(attributes).build());
		}
	}

	private static String textFileContents(Class<?> resourceClass, String resourceName) throws IOException {
		try (BufferedReader input = new BufferedReader(new InputStreamReader(resourceClass.getResourceAsStream(resourceName)))) {
			return input.lines().collect(joining("\n"));
		}
	}

	@Test
	void underscoreToCamelCase() {
		Assertions.assertEquals("", DomainSource.underscoreToCamelCase(""));
		Assertions.assertEquals("noOfSpeakers", DomainSource.underscoreToCamelCase("noOfSpeakers"));
		Assertions.assertEquals("noOfSpeakers", DomainSource.underscoreToCamelCase("no_of_speakers"));
		Assertions.assertEquals("noOfSpeakers", DomainSource.underscoreToCamelCase("No_OF_speakeRS"));
		Assertions.assertEquals("helloWorld", DomainSource.underscoreToCamelCase("hello_World"));
		Assertions.assertEquals("", DomainSource.underscoreToCamelCase("_"));
		Assertions.assertEquals("aB", DomainSource.underscoreToCamelCase("a_b"));
		Assertions.assertEquals("aB", DomainSource.underscoreToCamelCase("a_b_"));
		Assertions.assertEquals("aBC", DomainSource.underscoreToCamelCase("a_b_c"));
		Assertions.assertEquals("aBaC", DomainSource.underscoreToCamelCase("a_ba_c"));
		Assertions.assertEquals("a", DomainSource.underscoreToCamelCase("a__"));
		Assertions.assertEquals("a", DomainSource.underscoreToCamelCase("__a"));
		Assertions.assertEquals("a", DomainSource.underscoreToCamelCase("__A"));
	}

	private static Set<EntityType> entityTypes(SchemaDomain schemaDomain) {
		return schemaDomain.entities().definitions().stream()
						.map(EntityDefinition::type)
						.collect(toSet());
	}
}
