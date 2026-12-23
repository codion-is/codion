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
package is.codion.framework.json.domain;

import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.entity.condition.CustomCondition;
import is.codion.framework.domain.operation.FunctionType;
import is.codion.framework.domain.operation.ProcedureType;
import is.codion.framework.domain.report.ReportType;
import is.codion.framework.json.TestDomain;
import is.codion.framework.json.TestDomain.Department;
import is.codion.framework.json.TestDomain.Employee;
import is.codion.framework.json.TestDomain.TestEntity;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static is.codion.framework.domain.entity.condition.Condition.and;
import static is.codion.framework.domain.entity.condition.Condition.or;
import static is.codion.framework.domain.operation.FunctionType.functionType;
import static is.codion.framework.domain.operation.ProcedureType.procedureType;
import static is.codion.framework.domain.report.ReportType.reportType;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static java.util.Objects.requireNonNull;
import static org.junit.jupiter.api.Assertions.*;

public final class EntityObjectMapperTest {

	private final Entities entities = new TestDomain().entities();
	private final EntityObjectMapper mapper = EntityObjectMapper.builder()
					.entities(entities)
					.build();

	@Test
	void r8RulesKeepTypeReferences() throws IOException {
		//Jackson reads a TypeReference's type argument from its subclass's generic signature, kept by the module's R8 rules
		String rules;
		try (InputStream input = EntityObjectMapper.class.getResourceAsStream("/META-INF/proguard/codion-framework-json-domain.pro")) {
			rules = new String(requireNonNull(input).readAllBytes(), UTF_8);
		}
		// whole lines, the file checked out with Windows line endings on Windows
		assertTrue(rules.lines().anyMatch(line -> line.equals("-keep,allowobfuscation,allowshrinking class " + TypeReference.class.getName())));
		assertTrue(rules.lines()
						.anyMatch(line -> line.equals("-keep,allowobfuscation,allowshrinking class * extends " + TypeReference.class.getName())));
	}

	@Test
	void entity() throws JsonProcessingException {
		Entity dept = entities.entity(Department.TYPE)
						.with(Department.DEPTNO, 1)
						.with(Department.NAME, "Name")
						.with(Department.LOCATION, "Location")
						.build();
		dept.set(Department.LOCATION, "New Location");
		byte[] logoBytes = new byte[20];
		new Random().nextBytes(logoBytes);
		dept.set(Department.LOGO, logoBytes);
		dept = dept.immutable();

		String jsonString = mapper.writeValueAsString(dept);
		Entity readDept = mapper.readValue(jsonString, Entity.class);
		assertTrue(dept.valuesEqual(readDept));

		Entity entity = entities.entity(TestEntity.TYPE)
						.with(TestEntity.DECIMAL, BigDecimal.valueOf(1234L))
						.with(TestEntity.DATE_TIME, LocalDateTime.now())
						.with(TestEntity.OFFSET_DATE_TIME, OffsetDateTime.now())
						.with(TestEntity.BLOB, logoBytes)
						.with(TestEntity.READ_ONLY, "readOnly")
						.with(TestEntity.BOOLEAN, true)
						.with(TestEntity.TIME, LocalTime.now())
						.with(TestEntity.ENTITY, dept)
						.build();

		jsonString = mapper.writeValueAsString(entity);

		assertTrue(entity.valuesEqual(mapper.readValue(jsonString, Entity.class)));

		entity.set(TestEntity.BOOLEAN, false);
		jsonString = mapper.writeValueAsString(entity);
		Entity entityModified = mapper.readValue(jsonString, Entity.class);
		assertTrue(entityModified.modified());
		assertTrue(entityModified.modified(TestEntity.BOOLEAN));
		assertFalse(entityModified.get(TestEntity.ENTITY).mutable());
	}

	@Test
	void instant() throws JsonProcessingException {
		// ISO text in UTC, read back as the instant, in an entity and in a condition
		Instant instant = Instant.parse("2026-01-15T03:00:15.123456789Z");
		Entity entity = entities.entity(TestEntity.TYPE)
						.with(TestEntity.DECIMAL, BigDecimal.ONE)
						.with(TestEntity.DATE_TIME, LocalDateTime.of(2026, 1, 15, 12, 0))
						.with(TestEntity.INSTANT, instant)
						.build();
		String jsonString = mapper.writeValueAsString(entity);
		assertTrue(jsonString.contains("\"2026-01-15T03:00:15.123456789Z\""), jsonString);
		assertEquals(instant, mapper.readValue(jsonString, Entity.class).get(TestEntity.INSTANT));
		Condition condition = TestEntity.INSTANT.between(instant, instant.plusSeconds(1));
		assertEquals(condition.values(), mapper.readValue(mapper.writeValueAsString(condition), Condition.class).values());
	}

	@Test
	void entityTypeLast() throws IOException {
		// written first, read from the stream; arriving after the values, which are then read into a tree until it is known
		byte[] logo = new byte[100];
		new Random().nextBytes(logo);
		Entity dept = entities.entity(Department.TYPE)
						.with(Department.DEPTNO, 1)
						.with(Department.NAME, "Name")
						.with(Department.LOGO, logo)
						.build();
		dept.set(Department.NAME, "New name");
		dept = dept.immutable();
		ObjectNode written = (ObjectNode) mapper.readTree(mapper.writeValueAsString(dept));
		ObjectNode reordered = mapper.createObjectNode();
		reordered.set("values", written.get("values"));
		reordered.set("original", written.get("original"));
		reordered.set("immutable", written.get("immutable"));
		reordered.set("entityType", written.get("entityType"));
		Entity read = mapper.readValue(mapper.writeValueAsString(reordered), Entity.class);
		assertTrue(dept.valuesEqual(read));
		assertArrayEquals(logo, read.get(Department.LOGO));
		assertEquals("Name", read.original(Department.NAME));
		assertFalse(read.mutable());
	}

	@Test
	void entityTypeMissing() {
		assertThrows(MismatchedInputException.class, () -> mapper.readValue("{\"values\":{\"deptno\":1}}", Entity.class));
	}

	@Test
	void byteArrayOver15MB() throws IOException {
		// past Jackson's default limit of 20,000,000 characters to a string, a byte array read as one in base64
		byte[] logo = new byte[15_000_003];
		new Random().nextBytes(logo);
		Entity dept = entities.entity(Department.TYPE)
						.with(Department.DEPTNO, 1)
						.with(Department.LOGO, logo)
						.build();
		assertArrayEquals(logo, mapper.readValue(mapper.writeValueAsBytes(dept), Entity.class).get(Department.LOGO));
	}

	@Test
	void decimalsExact() throws JsonProcessingException {
		// more digits than a double holds
		BigDecimal decimal = new BigDecimal("12345678901234567890.1234567891");
		LocalDateTime dateTime = LocalDateTime.now();
		Entity entity = entities.entity(TestEntity.TYPE)
						.with(TestEntity.DECIMAL, decimal)
						.with(TestEntity.DATE_TIME, dateTime)
						.build();
		assertEquals(decimal, mapper.readValue(mapper.writeValueAsString(entity), Entity.class).get(TestEntity.DECIMAL));

		BigDecimal salary = new BigDecimal("12345678901234567890.12");
		Entity employee = entities.entity(Employee.TYPE)
						.with(Employee.SALARY, salary)
						.build();
		employee.set(Employee.SALARY, BigDecimal.ONE);
		assertEquals(salary, mapper.readValue(mapper.writeValueAsString(employee), Entity.class).original(Employee.SALARY));

		Entity.Key key = entities.key(TestEntity.TYPE)
						.with(TestEntity.DECIMAL, decimal)
						.with(TestEntity.DATE_TIME, dateTime)
						.build();
		assertEquals(decimal, mapper.readValue(mapper.writeValueAsString(key), Entity.Key.class).get(TestEntity.DECIMAL));

		Condition condition = TestEntity.DECIMAL.equalTo(decimal);
		assertEquals(condition, mapper.readValue(mapper.writeValueAsString(condition), Condition.class));

		Condition custom = TestEntity.CONDITION_TYPE.get(TestEntity.DECIMAL, decimal);
		assertEquals(custom.values(), mapper.readValue(mapper.writeValueAsString(custom), Condition.class).values());

		// as a database reads it, trailing zeros stripped, an exponent read back as written
		BigDecimal hundred = new BigDecimal("100").stripTrailingZeros();
		entity = entities.entity(TestEntity.TYPE)
						.with(TestEntity.DECIMAL, hundred)
						.with(TestEntity.DATE_TIME, dateTime)
						.build();
		assertEquals(hundred, mapper.readValue(mapper.writeValueAsString(entity), Entity.class).get(TestEntity.DECIMAL));

		// a number read into no particular type
		assertEquals(new BigDecimal("1.5"), mapper.readValue("1.5", Object.class));
	}

	@Test
	void doublesExact() throws JsonProcessingException {
		double[] doubles = {0.1, 1d / 3d, -21.8765432109876, 1e300, Double.MIN_VALUE, Double.MAX_VALUE};
		for (double value : doubles) {
			assertEquals(value, mapper.readValue(mapper.writeValueAsString(value), Double.class));
			assertEquals(value, mapper.treeToValue(mapper.readTree(mapper.writeValueAsString(value)), Double.class));
		}
	}

	@Test
	void strictDeserialization() throws Exception {
		Entity dept = entities.entity(Department.TYPE)
						.with(Department.DEPTNO, 1)
						.with(Department.NAME, "Name")
						.build();
		// Inject an attribute the domain does not know into the serialized values.
		ObjectNode node = (ObjectNode) mapper.readTree(mapper.writeValueAsString(dept));
		((ObjectNode) node.get("values")).put("unknown_attribute", 42);
		String json = mapper.writeValueAsString(node);

		// Strict (the default) rejects the unknown attribute, mirroring the java-serialization path.
		assertThrows(Exception.class, () -> mapper.readValue(json, Entity.class));

		// Lenient drops the unknown attribute and deserializes the rest. STRICT_DESERIALIZATION is read at deserializer
		// construction, so the mapper is built after flipping it.
		Entities.STRICT_DESERIALIZATION.set(false);
		try {
			Entity lenient = EntityObjectMapper.builder()
							.entities(entities)
							.build()
							.readValue(json, Entity.class);
			assertEquals(1, lenient.get(Department.DEPTNO));
			assertEquals("Name", lenient.get(Department.NAME));
		}
		finally {
			Entities.STRICT_DESERIALIZATION.set(true);
		}
	}

	@Test
	void entityForeignKeys() throws JsonProcessingException {
		EntityObjectMapper mapper = EntityObjectMapper.builder().entities(entities).includeForeignKeyValues(true).build();

		Entity dept = entities.entity(Department.TYPE)
						.with(Department.DEPTNO, 1)
						.with(Department.NAME, "Name")
						.with(Department.LOCATION, "Location")
						.with(Department.LOCATION, "New Location")
						.build();

		Entity emp = entities.entity(Employee.TYPE)
						.with(Employee.EMPNO, 2)
						.with(Employee.NAME, "Emp")
						.with(Employee.COMMISSION, 134.34)
						.with(Employee.DEPARTMENT_FK, dept)
						.with(Employee.HIREDATE, LocalDate.now())
						.build();

		String jsonString = mapper.writeValueAsString(emp);
		Entity readEmp = mapper.readValue(jsonString, Entity.class);
		assertTrue(emp.valuesEqual(readEmp));

		Entity readDept = readEmp.entity(Employee.DEPARTMENT_FK);
		assertTrue(dept.valuesEqual(readDept));
	}

	@Test
	void key() throws JsonProcessingException {
		Entity.Key deptKey1 = entities.primaryKey(Department.TYPE, 1);
		Entity.Key deptKey2 = entities.primaryKey(Department.TYPE, 2);

		String jsonString = mapper.writeValueAsString(asList(deptKey1, deptKey2));

		List<Entity.Key> keys = mapper.deserializeKeys(jsonString);
		assertEquals(Department.TYPE, keys.get(0).type());
		assertEquals(Integer.valueOf(1), keys.get(0).value());
		assertEquals(Integer.valueOf(2), keys.get(1).value());

		Entity.Key entityKey = entities.key(TestEntity.TYPE)
						.with(TestEntity.DECIMAL, BigDecimal.valueOf(1234L))
						.with(TestEntity.DATE_TIME, LocalDateTime.now())
						.build();

		jsonString = mapper.writeValueAsString(entityKey);

		Entity.Key readKey = mapper.readValue(jsonString, Entity.Key.class);

		assertEquals(entityKey, readKey);
	}

	@Test
	void keyOld() throws Exception {
		Entity.Key key = entities.primaryKey(Department.TYPE, 42);

		String keyJSON = mapper.writeValueAsString(singletonList(key));
		assertEquals("[{\"entityType\":\"employees.department\",\"values\":{\"deptno\":42}}]", keyJSON);
		Entity.Key keyParsed = mapper.deserializeKeys(keyJSON).get(0);
		assertEquals(key.type(), keyParsed.type());
		assertEquals(key.column(), keyParsed.column());
		assertEquals((Integer) key.value(), keyParsed.value());
	}

	@Test
	void entityOld() throws Exception {
		DateTimeFormatter format = DateTimeFormatter.ofPattern("yyyy-MM-dd");
		LocalDate hiredate = LocalDate.parse("2001-12-20", format);

		Entity dept10 = entities.entity(Department.TYPE)
						.with(Department.DEPTNO, -10)
						.with(Department.NAME, "DEPTNAME")
						.with(Department.LOCATION, "LOCATION")
						.build();

		String jsonString = mapper.writeValueAsString(singletonList(dept10));
		assertTrue(dept10.valuesEqual(mapper.deserializeEntities(jsonString).get(0)));

		Entity dept20 = entities.entity(Department.TYPE)
						.with(Department.DEPTNO, -20)
						.with(Department.NAME, null)
						.with(Department.LOCATION, "ALOC")
						.build();

		jsonString = mapper.writeValueAsString(singletonList(dept20));
		assertTrue(dept20.valuesEqual(mapper.deserializeEntities(jsonString).get(0)));

		String twoDepts = mapper.writeValueAsString(asList(dept10, dept20));
		mapper.deserializeEntities(twoDepts);

		Entity mgr30 = entities.entity(Employee.TYPE)
						.with(Employee.COMMISSION, 500.5)
						.with(Employee.DEPARTMENT_FK, dept20)
						.with(Employee.HIREDATE, hiredate)
						.with(Employee.EMPNO, -30)
						.with(Employee.JOB, "MANAGER")
						.with(Employee.NAME, "MGR NAME")
						.with(Employee.SALARY, BigDecimal.valueOf(2500.5))
						.build();

		Entity mgr50 = entities.entity(Employee.TYPE)
						.with(Employee.COMMISSION, 500.5)
						.with(Employee.DEPARTMENT_FK, dept20)
						.with(Employee.HIREDATE, hiredate)
						.with(Employee.EMPNO, -50)
						.with(Employee.JOB, "MANAGER")
						.with(Employee.NAME, "MGR2 NAME")
						.with(Employee.SALARY, BigDecimal.valueOf(2500.5))
						.build();

		Entity emp1 = entities.entity(Employee.TYPE)
						.with(Employee.COMMISSION, 500.5)
						.with(Employee.DEPARTMENT_FK, dept10)
						.with(Employee.HIREDATE, hiredate)
						.with(Employee.EMPNO, -500)
						.with(Employee.JOB, "CLERK")
						.with(Employee.MGR_FK, mgr30)
						.with(Employee.NAME, "A NAME")
						.with(Employee.SALARY, BigDecimal.valueOf(2500.55))
						.build();

		jsonString = mapper.writeValueAsString(singletonList(emp1));
		assertTrue(emp1.valuesEqual(mapper.deserializeEntities(jsonString).get(0)));

		jsonString = mapper.writeValueAsString(singletonList(emp1));
		Entity emp1Deserialized = mapper.deserializeEntities(jsonString).get(0);
		assertTrue(emp1.valuesEqual(emp1Deserialized));
		assertTrue(emp1.entity(Employee.DEPARTMENT_FK).valuesEqual(emp1Deserialized.entity(Employee.DEPARTMENT_FK)));
		assertTrue(emp1.entity(Employee.MGR_FK).valuesEqual(emp1Deserialized.entity(Employee.MGR_FK)));

		LocalDate newHiredate = LocalDate.parse("2002-11-21", format);
		emp1.set(Employee.COMMISSION, 550.55);
		emp1.set(Employee.DEPARTMENT_FK, dept20);
		emp1.set(Employee.JOB, "ANALYST");
		emp1.set(Employee.MGR_FK, mgr50);
		emp1.set(Employee.NAME, "ANOTHER NAME");
		emp1.set(Employee.SALARY, BigDecimal.valueOf(3500.5));
		emp1.set(Employee.HIREDATE, newHiredate);

		jsonString = mapper.writeValueAsString(singletonList(emp1));
		emp1Deserialized = mapper.deserializeEntities(jsonString).get(0);
		assertTrue(emp1.valuesEqual(emp1Deserialized));

		assertEquals(500.5, emp1Deserialized.original(Employee.COMMISSION));
		assertEquals(dept10, emp1Deserialized.original(Employee.DEPARTMENT_FK));
		assertEquals("CLERK", emp1Deserialized.original(Employee.JOB));
		assertEquals(mgr30, emp1Deserialized.original(Employee.MGR_FK));
		assertEquals(hiredate, emp1Deserialized.original(Employee.HIREDATE));
		assertEquals("A NAME", emp1Deserialized.original(Employee.NAME));
		assertEquals(BigDecimal.valueOf(2500.55), emp1Deserialized.original(Employee.SALARY));

		assertTrue(emp1Deserialized.original(Employee.DEPARTMENT_FK).valuesEqual(dept10));
		assertTrue(emp1Deserialized.original(Employee.MGR_FK).valuesEqual(mgr30));

		Entity emp2 = entities.entity(Employee.TYPE)
						.with(Employee.COMMISSION, 300.5)
						.with(Employee.DEPARTMENT_FK, dept10)
						.with(Employee.HIREDATE, hiredate)
						.with(Employee.EMPNO, -200)
						.with(Employee.JOB, "CLERK")
						.with(Employee.MGR_FK, mgr50)
						.with(Employee.NAME, "NAME")
						.with(Employee.SALARY, BigDecimal.valueOf(3500.5))
						.build();

		List<Entity> entityList = asList(emp1, emp2);
		jsonString = mapper.writeValueAsString(entityList);
		List<Entity> parsedEntities = mapper.deserializeEntities(jsonString);
		for (Entity entity : entityList) {
			Entity parsed = parsedEntities.get(parsedEntities.indexOf(entity));
			assertTrue(parsed.valuesEqual(entity));
		}

		List<Entity> readEntities = mapper.deserializeEntities(mapper.writeValueAsString(singletonList(emp1)));
		assertEquals(1, readEntities.size());
		Entity parsedEntity = readEntities.iterator().next();
		assertTrue(emp1.valuesEqual(parsedEntity));
		assertTrue(parsedEntity.modified());
		assertTrue(parsedEntity.modified(Employee.COMMISSION));
		assertTrue(parsedEntity.modified(Employee.DEPARTMENT));
		assertTrue(parsedEntity.modified(Employee.JOB));
		assertTrue(parsedEntity.modified(Employee.MGR));
		assertTrue(parsedEntity.modified(Employee.NAME));
		assertTrue(parsedEntity.modified(Employee.SALARY));
		assertTrue(parsedEntity.modified(Employee.HIREDATE));

		Entity emp3 = entities.entity(Employee.TYPE)
						.with(Employee.COMMISSION, 300.5)
						.with(Employee.DEPARTMENT_FK, dept10)
						.with(Employee.HIREDATE, null)
						.with(Employee.EMPNO, -200)
						.with(Employee.JOB, "CLERK")
						.with(Employee.MGR_FK, mgr50)
						.with(Employee.NAME, "NAME")
						.with(Employee.SALARY, null)
						.build();

		EntityObjectMapper excluding = EntityObjectMapper.builder().entities(entities)
						.includeForeignKeyValues(false)
						.includeNullValues(false)
						.build();

		Entity emp3Parsed = excluding.deserializeEntities(excluding.writeValueAsString(singletonList(emp3))).get(0);
		assertFalse(emp3Parsed.contains(Employee.HIREDATE));
		assertFalse(emp3Parsed.contains(Employee.SALARY));
	}

	@Test
	void dependencyMap() throws JsonProcessingException {
		Entity dept = entities.entity(Department.TYPE)
						.with(Department.DEPTNO, 1)
						.with(Department.NAME, "Name")
						.with(Department.LOCATION, "Location")
						.with(Department.LOCATION, "New Location")
						.build();

		Map<String, Collection<Entity>> map = new HashMap<>();

		map.put(Department.TYPE.name(), singletonList(dept));

		String string = mapper.writeValueAsString(map);

		mapper.readValue(string, new TypeReference<Map<String, Collection<Entity>>>() {});
	}

	@Test
	void configurer() throws JsonProcessingException {
		//CustomEntityObjectMapperConfigurer, a service configuring the test domain's mappers, configures every builder
		Custom custom = new Custom("a value");
		assertEquals("{\"value\":\"a value\"}", mapper.writeValueAsString(custom));
		assertEquals(custom.value, mapper.readValue(mapper.writeValueAsString(custom), Custom.class).value);

		EntityObjectMapper replaced = EntityObjectMapper.builder().entities(entities)
						.serializer(Custom.class, new StdSerializer<Custom>(Custom.class) {
							@Override
							public void serialize(Custom value, JsonGenerator generator, SerializerProvider provider) throws IOException {
								generator.writeString(value.value);
							}
						})
						.build();
		assertEquals("\"a value\"", replaced.writeValueAsString(custom));
	}

	@Test
	void moreThanOneConfigurer() {
		//DuplicateConfigurers.First and Second, both services for the one domain
		IllegalStateException exception = assertThrows(IllegalStateException.class,
						() -> EntityObjectMapper.builder().entities(new DuplicateConfigurers().entities()));
		assertEquals("More than one EntityObjectMapper.Configurer registered for domain: duplicateConfigurers, "
						+ DuplicateConfigurers.First.class.getName() + ", " + DuplicateConfigurers.Second.class.getName(), exception.getMessage());
	}

	@Test
	void parameterAndReturnTypes() {
		FunctionType<Object, List<String>, Integer> function = functionType("function");
		ProcedureType<Object, String> procedure = procedureType("procedure");
		ReportType<Integer, byte[]> report = reportType("report");

		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> mapper.parameter(function));
		assertEquals("No json parameter type for function: function registered, "
						+ "register one via EntityObjectMapper.Builder.parameter(functionType, type)", exception.getMessage());
		exception = assertThrows(IllegalStateException.class, () -> mapper.returnType(function));
		assertEquals("No json return type for function: function registered, "
						+ "register one via EntityObjectMapper.Builder.returnType(functionType, type)", exception.getMessage());
		exception = assertThrows(IllegalStateException.class, () -> mapper.parameter(procedure));
		assertEquals("No json parameter type for procedure: procedure registered, "
						+ "register one via EntityObjectMapper.Builder.parameter(procedureType, type)", exception.getMessage());
		exception = assertThrows(IllegalStateException.class, () -> mapper.parameter(report));
		assertEquals("No json parameter type for report: report registered, "
						+ "register one via EntityObjectMapper.Builder.parameter(reportType, type)", exception.getMessage());
		exception = assertThrows(IllegalStateException.class, () -> mapper.returnType(report));
		assertEquals("No json return type for report: report registered, "
						+ "register one via EntityObjectMapper.Builder.returnType(reportType, type)", exception.getMessage());

		EntityObjectMapper registered = EntityObjectMapper.builder().entities(entities)
						.parameter(function, new TypeReference<List<String>>() {})
						.returnType(function, Integer.class)
						.parameter(procedure, String.class)
						.parameter(report, Integer.class)
						.returnType(report, byte[].class)
						.build();
		//the type reference's type argument, not its raw type
		assertEquals(List.class, registered.parameter(function).getRawClass());
		assertEquals(String.class, registered.parameter(function).containedType(0).getRawClass());
		assertEquals(Integer.class, registered.returnType(function).getRawClass());
		assertEquals(String.class, registered.parameter(procedure).getRawClass());
		assertEquals(Integer.class, registered.parameter(report).getRawClass());
		assertEquals(byte[].class, registered.returnType(report).getRawClass());
	}

	@Test
	void entitiesAttribute() {
		assertSame(entities, mapper.getSerializationConfig().getAttributes().getAttribute(Entities.class));
		assertSame(entities, mapper.getDeserializationConfig().getAttributes().getAttribute(Entities.class));
	}

	@Test
	void condition() throws JsonProcessingException {
		Entity dept1 = entities.entity(Department.TYPE)
						.with(Department.DEPTNO, 1)
						.build();
		Entity dept2 = entities.entity(Department.TYPE)
						.with(Department.DEPTNO, 2)
						.build();

		Condition condition = and(
						Employee.DEPARTMENT_FK.notIn(dept1, dept2),
						Employee.NAME.likeIgnoreCase("Loc%"),
						Employee.EMPNO.between(10, 40),
						Employee.COMMISSION.isNotNull());

		String jsonString = mapper.writeValueAsString(condition);
		Condition readCondition = mapper.readValue(jsonString, Condition.class);

		assertEquals(condition, readCondition);
		assertEquals("(deptno NOT IN (?, ?) AND UPPER(ename) LIKE UPPER(?) ESCAPE '!' AND (empno >= ? AND empno <= ?) AND comm IS NOT NULL)",
						condition.string(entities));
	}

	@Test
	void characterCondition() throws JsonProcessingException {
		for (Condition condition : asList(
						TestEntity.CHARACTER.equalTo('a'),
						TestEntity.CHARACTER.notEqualTo('a'),
						TestEntity.CHARACTER.in('a', 'b'),
						TestEntity.CHARACTER.notIn('a', 'b'),
						TestEntity.CHARACTER.equalToIgnoreCase('a'),
						TestEntity.CHARACTER.notEqualToIgnoreCase('a'),
						TestEntity.CHARACTER.inIgnoreCase('a', 'b'),
						TestEntity.CHARACTER.notInIgnoreCase('a', 'b'),
						TestEntity.CHARACTER.equalToIgnoreCase((Character) null),
						TestEntity.CHARACTER.notEqualToIgnoreCase((Character) null))) {
			Condition read = mapper.readValue(mapper.writeValueAsString(condition), Condition.class);
			assertEquals(condition, read);
			assertEquals(condition.string(entities), read.string(entities));
			assertEquals(condition.values(), read.values());
		}
		assertEquals("UPPER(character) = UPPER(?)", TestEntity.CHARACTER.equalToIgnoreCase('a').string(entities));
		assertEquals("UPPER(character) IN (UPPER(?), UPPER(?))", TestEntity.CHARACTER.inIgnoreCase('a', 'b').string(entities));
	}

	@Test
	void nullCondition() throws JsonProcessingException {
		Condition condition = Employee.COMMISSION.isNotNull();

		String jsonString = mapper.writeValueAsString(condition);
		Condition readCondition = mapper.readValue(jsonString, Condition.class);

		assertEquals(condition.entityType(), readCondition.entityType());
		assertEquals(condition.columns(), readCondition.columns());
		assertEquals(condition.values(), readCondition.values());
	}

	@Test
	void unknownEntityTypeCondition() {
		//an entity type the domain lacks, looked up, not defined in the domain type, which keeps
		//every name defined, a server then keeping one for each such condition it receives
		assertThrows(IllegalArgumentException.class, () ->
						mapper.readValue("{\"entityType\":\"scott.unknown\",\"condition\":{\"type\":\"all\"}}", Condition.class));
		assertFalse(TestDomain.DOMAIN.contains(EntityType.entityType("scott.unknown", TestDomain.DOMAIN)));
	}

	@Test
	void custom() throws JsonProcessingException {
		CustomCondition customedCondition = TestEntity.CONDITION_TYPE.get(
						asList(TestEntity.DECIMAL, TestEntity.DATE_TIME),
						asList(BigDecimal.valueOf(123.4), LocalDateTime.now()));

		String jsonString = mapper.writeValueAsString(customedCondition);
		Condition readCondition = mapper.readValue(jsonString, Condition.class);
		CustomCondition readCustom = (CustomCondition) readCondition;

		assertEquals(customedCondition.conditionType(), readCustom.conditionType());
		assertEquals(customedCondition.columns(), readCustom.columns());
		assertEquals(customedCondition.values(), readCustom.values());
	}

	@Test
	void customOtherEntityColumns() throws JsonProcessingException {
		//the columns of other entities, a name the entity of the condition lacks, and one two of them share
		CustomCondition condition = TestEntity.CONDITION_TYPE.get(
						asList(Employee.HIREDATE, Employee.DEPARTMENT, Department.DEPTNO, TestEntity.DECIMAL),
						asList(LocalDate.of(2026, 12, 23), 10, null, BigDecimal.valueOf(123.4)));

		Condition readCondition = mapper.readValue(mapper.writeValueAsString(condition), Condition.class);

		assertEquals(condition, readCondition);

		//within a combination
		Condition combination = and(TestEntity.BOOLEAN.equalTo(true), condition);

		assertEquals(combination, mapper.readValue(mapper.writeValueAsString(combination), Condition.class));
	}

	@Test
	void subqueryConditions() throws JsonProcessingException {
		for (Condition condition : asList(
						Employee.DEPARTMENT_FK.in(Department.LOCATION.equalTo("NEW YORK")),
						Employee.DEPARTMENT_FK.notIn(Department.LOCATION.in("NEW YORK", "DALLAS")),
						Employee.DEPARTMENT_FK.in(Condition.all(Department.TYPE)),
						Employee.MGR_FK.in(Employee.DEPARTMENT_FK.notIn(Department.NAME.isNull())),
						Department.DEPTNO.in(Employee.DEPARTMENT),
						Department.DEPTNO.notIn(Employee.DEPARTMENT, Employee.HIREDATE.lessThan(LocalDate.of(2020, 1, 1))),
						Employee.EMPNO.in(Employee.MGR, Employee.MGR.notIn(Department.DEPTNO, Department.NAME.in("a", "b"))),
						and(Employee.NAME.like("A%"), Employee.MGR_FK.in(or(Employee.JOB.equalTo("CLERK"), Employee.HIREDATE.lessThan(LocalDate.now())))))) {
			Condition read = mapper.readValue(mapper.writeValueAsString(condition), Condition.class);
			assertEquals(condition, read);
			assertEquals(condition.string(entities), read.string(entities));
			assertEquals(condition.values(), read.values());
			assertEquals(condition.columns(), read.columns());
		}
	}

	@Test
	void allCondition() throws JsonProcessingException {
		Condition condition = Condition.all(Department.TYPE);

		String jsonString = mapper.writeValueAsString(condition);
		Condition readCondition = mapper.readValue(jsonString, Condition.class);

		assertEquals(condition, readCondition);
	}

	@Test
	void combinationOfCombinations() throws JsonProcessingException {
		Condition select = and(
						Employee.COMMISSION.equalTo(100d),
						or(Employee.JOB.notEqualTo("test"),
										Employee.JOB.isNotNull()));

		String jsonString = mapper.writeValueAsString(select);
		Condition readCondition = mapper.readValue(jsonString, Condition.class);

		assertEquals(select, readCondition);
	}

	@Test
	void combinationOfCustomAndAll() throws JsonProcessingException {
		Condition condition = and(
						TestEntity.DECIMAL.isNotNull(),
						TestEntity.CONDITION_TYPE.get(
										asList(TestEntity.DECIMAL, TestEntity.DATE_TIME),
										asList(BigDecimal.valueOf(123.4), LocalDateTime.now())),
						or(TestEntity.DECIMAL.isNull(),
										Condition.all(TestEntity.TYPE)));

		String jsonString = mapper.writeValueAsString(condition);
		Condition readCondition = mapper.readValue(jsonString, Condition.class);

		assertEquals(condition, readCondition);
	}

	@Test
	void inCondition() throws JsonProcessingException {
		Condition select = and(
						Employee.COMMISSION.in(100d, 200d),
						Employee.JOB.notInIgnoreCase("test"));

		String jsonString = mapper.writeValueAsString(select);
		Condition readCondition = mapper.readValue(jsonString, Condition.class);

		assertEquals(select, readCondition);
	}
}
