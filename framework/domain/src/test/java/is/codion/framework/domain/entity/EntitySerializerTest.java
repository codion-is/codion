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
package is.codion.framework.domain.entity;

import is.codion.common.utilities.Serializer;
import is.codion.framework.domain.DomainModel;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.TestDomain;
import is.codion.framework.domain.TestDomain.CompositeMaster;
import is.codion.framework.domain.TestDomain.Employee;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.DerivedValue;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.Property;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamClass;
import java.io.Serial;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

public final class EntitySerializerTest {

	private static final Entities ENTITIES = new TestDomain().entities();

	@Test
	void defaultSerializer() throws IOException, ClassNotFoundException {
		ENTITIES.definitions().forEach(EntitySerializer::register);
		testSerializer();
	}

	@Test
	void mismatch() throws IOException, ClassNotFoundException {
		SerialDomain domain1 = new SerialDomain(TestTable.TYPE.as()
						.attributes(
										TestTable.ID.as()
														.primaryKey(),
										TestTable.NAME.as()
														.column())
						.build());
		SerialDomain domain2 = new SerialDomain(TestTable.TYPE.as()
						.attributes(
										TestTable.ID.as()
														.primaryKey(),
										TestTable.NAME.as()
														.column(),
										TestTable.EXTRA.as()
														.column())
						.build());

		// Read by the first domain, by the second, and by the first with unknown attributes dropped
		Runnable strict1 = () -> readBy(domain1, true);
		Runnable strict2 = () -> readBy(domain2, true);
		Runnable lenient1 = () -> readBy(domain1, false);

		DefaultEntity entity = (DefaultEntity) domain1.entities().entity(TestTable.TYPE)
						.with(TestTable.ID, 1)
						.with(TestTable.NAME, "name")
						.build();
		DefaultEntity deserialized = (DefaultEntity) domain2.entities().entity(TestTable.TYPE).build();
		assertFalse(deserialized.contains(TestTable.EXTRA));

		serializeDeserialize(strict2, entity, deserialized);

		entity = (DefaultEntity) domain2.entities().entity(TestTable.TYPE)
						.with(TestTable.ID, 1)
						.with(TestTable.NAME, "name")
						.with(TestTable.EXTRA, "extra")
						.build();
		deserialized = (DefaultEntity) domain1.entities().entity(TestTable.TYPE).build();

		DefaultEntity toSerialize = entity;
		DefaultEntity toDeserialize = deserialized;

		try {
			assertThrows(IOException.class, () -> serializeDeserialize(strict1, toSerialize, toDeserialize));

			serializeDeserialize(lenient1, toSerialize, toDeserialize);
			assertFalse(deserialized.contains(TestTable.EXTRA));

			deserialized = (DefaultEntity) domain2.entities().entity(TestTable.TYPE).build();
			serializeDeserialize(strict2, entity, deserialized);
			assertTrue(deserialized.contains(TestTable.EXTRA));
		}
		finally {
			Entities.STRICT_DESERIALIZATION.set(true);
		}
	}

	// Registers the definition an entity is read by, the last one registered for its type, and how strictly
	private static void readBy(SerialDomain domain, boolean strict) {
		EntitySerializer.register(domain.entities().definition(TestTable.TYPE));
		Entities.STRICT_DESERIALIZATION.set(strict);
	}

	@Test
	void composedDomain() throws IOException, ClassNotFoundException {
		Entities entities = new ComposingDomain().entities();
		Entity composed = entities.entity(Composed.TYPE)
						.with(Composed.ID, 1)
						.build();
		Entity composing = entities.entity(Composing.TYPE)
						.with(Composing.ID, 2)
						.with(Composing.COMPOSED_FK, composed)
						.build();
		byte[] serializedKey = Serializer.serialize(composed.primaryKey());
		byte[] serializedComposed = Serializer.serialize(composed);
		byte[] serializedComposing = Serializer.serialize(composing);
		// What a client has, the entities of the composing domain, received, those of the composed domain being
		// part of them. An entity of the composed domain is of a type of that domain, and is read by the definition
		// received, as one of the composing domain is
		Entities received = Serializer.deserialize(Serializer.serialize(entities));
		Entity.Key key = Serializer.deserialize(serializedKey);
		assertSame(received.definition(Composed.TYPE), key.definition());
		composed = Serializer.deserialize(serializedComposed);
		assertSame(received.definition(Composed.TYPE), composed.definition());
		composing = Serializer.deserialize(serializedComposing);
		assertSame(received.definition(Composing.TYPE), composing.definition());
		assertSame(received.definition(Composed.TYPE), composing.entity(Composing.COMPOSED_FK).definition());
	}

	@Test
	void definitionReferencingMissingClass() throws IOException {
		// a client with the domain API only, the class defining a lambda a definition holds not on its classpath,
		// on JDK 21 the lambda left unresolved, a ClassCastException naming neither the class nor the entity,
		// on JDK 25 a ClassNotFoundException naming the class
		byte[] lambda = Serializer.serialize(new LambdaDomain().entities());
		InvalidObjectException exception = assertThrows(InvalidObjectException.class,
						() -> deserializeWithout(lambda, LambdaDomain.class));
		assertTrue(exception.getMessage().startsWith("Entity lambda of domain EntitySerializerTest.lambda"), exception.getMessage());

		// nor a class a definition references
		byte[] value = Serializer.serialize(new ValueDomain().entities());
		exception = assertThrows(InvalidObjectException.class, () -> deserializeWithout(value, Shout.class));
		assertTrue(exception.getMessage().startsWith("Entity value of domain EntitySerializerTest.value"), exception.getMessage());
		assertTrue(exception.getMessage().endsWith(Shout.class.getName()), exception.getMessage());
		assertInstanceOf(ClassNotFoundException.class, exception.getCause());
	}

	private static Entities deserializeWithout(byte[] bytes, Class<?> missing) throws IOException, ClassNotFoundException {
		try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes)) {
			@Override
			protected Class<?> resolveClass(ObjectStreamClass desc) throws IOException, ClassNotFoundException {
				if (desc.getName().equals(missing.getName())) {
					throw new ClassNotFoundException(desc.getName());
				}

				return super.resolveClass(desc);
			}
		}) {
			return (Entities) in.readObject();
		}
	}

	private static void testSerializer() throws IOException, ClassNotFoundException {
		Runnable serializer = () -> {};
		DefaultEntity entity = createTestEntity();
		DefaultEntity deserializedEntity = (DefaultEntity) ENTITIES.entity(Employee.TYPE).build();
		serializeDeserialize(serializer, entity, deserializedEntity);
		assertTrue(deserializedEntity.modified(Employee.NAME));
		assertTrue(entity.valuesEqual(deserializedEntity));
		assertTrue(entity.entity(Employee.DEPARTMENT_FK).valuesEqual(deserializedEntity.entity(Employee.DEPARTMENT_FK)));
		assertFalse(deserializedEntity.get(Employee.DEPARTMENT_FK).mutable());
		Entity manager = entity.entity(Employee.MANAGER_FK);
		Entity deserializedManager = deserializedEntity.entity(Employee.MANAGER_FK);
		assertTrue(manager.valuesEqual(deserializedManager));
		assertTrue(manager.entity(Employee.DEPARTMENT_FK).valuesEqual(deserializedManager.entity(Employee.DEPARTMENT_FK)));

		CompositeColumnKey key = createTestKey();
		CompositeColumnKey deserializedKey = (CompositeColumnKey) ENTITIES.key(CompositeMaster.TYPE).build();
		serializeDeserialize(serializer, key, deserializedKey);
		assertEquals(key.values, deserializedKey.values);
	}

	private static void serializeDeserialize(Runnable readBy, DefaultEntity toSerialize, DefaultEntity toDeserialize)
					throws IOException, ClassNotFoundException {
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		try (ObjectOutputStream out = new ObjectOutputStream(bos)) {
			EntitySerializer.serialize(toSerialize, out);
		}
		ByteArrayInputStream bis = new ByteArrayInputStream(bos.toByteArray());
		try (ObjectInputStream in = new ObjectInputStream(bis)) {
			readBy.run();
			EntitySerializer.deserialize(toDeserialize, in);
		}
	}

	private static void serializeDeserialize(Runnable readBy, CompositeColumnKey toSerialize, CompositeColumnKey toDeserialize)
					throws IOException, ClassNotFoundException {
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		try (ObjectOutputStream out = new ObjectOutputStream(bos)) {
			EntitySerializer.serialize(toSerialize, out);
		}
		ByteArrayInputStream bis = new ByteArrayInputStream(bos.toByteArray());
		try (ObjectInputStream in = new ObjectInputStream(bis)) {
			readBy.run();
			EntitySerializer.deserialize(toDeserialize, in);
		}
	}

	private static DefaultEntity createTestEntity() {
		return createTestEntity(1);
	}

	private static DefaultEntity createTestEntity(int id) {
		Entity department = ENTITIES.entity(TestDomain.Department.TYPE)
						.with(TestDomain.Department.ID, 2)
						.with(TestDomain.Department.NAME, "Dept")
						.build()
						.immutable();

		DefaultEntity entity = (DefaultEntity) ENTITIES.entity(Employee.TYPE)
						.with(Employee.ID, id)
						.with(Employee.NAME, "Björn")
						.with(Employee.HIREDATE, LocalDateTime.now())
						.with(Employee.DEPARTMENT_FK, department)
						.with(Employee.MANAGER_FK, ENTITIES.entity(Employee.TYPE)
										.with(Employee.ID, -id)
										.with(Employee.NAME, "Darri")
										.with(Employee.DEPARTMENT_FK, department)
										.build())
						.build();
		//make it modified
		entity.set(Employee.NAME, "Björn Darri");

		return entity;
	}

	private static CompositeColumnKey createTestKey() {
		return (CompositeColumnKey) ENTITIES.key(CompositeMaster.TYPE)
						.with(CompositeMaster.COMPOSITE_MASTER_ID, 1)
						.with(CompositeMaster.COMPOSITE_MASTER_ID_2, 2)
						.with(CompositeMaster.COMPOSITE_MASTER_ID_3, 3)
						.build();
	}

	private static final DomainType DOMAIN = DomainType.domainType("EntitySerializerTest");

	interface TestTable {
		EntityType TYPE = DOMAIN.entityType("test");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
		Column<String> EXTRA = TYPE.stringColumn("extra");
	}

	private static final class SerialDomain extends DomainModel {

		private SerialDomain(EntityDefinition definition) {
			super(DOMAIN);
			add(definition);
		}
	}

	interface Composed {
		DomainType DOMAIN = DomainType.domainType("EntitySerializerTest.composed");
		EntityType TYPE = DOMAIN.entityType("composed");

		Column<Integer> ID = TYPE.integerColumn("id");
	}

	interface Composing {
		DomainType DOMAIN = DomainType.domainType("EntitySerializerTest.composing");
		EntityType TYPE = DOMAIN.entityType("composing");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> COMPOSED_ID = TYPE.integerColumn("composed_id");

		ForeignKey COMPOSED_FK = TYPE.foreignKey("composed_fk", COMPOSED_ID, Composed.ID);
	}

	private static final class ComposedDomain extends DomainModel {

		private ComposedDomain() {
			super(Composed.DOMAIN);
			add(Composed.TYPE.as()
							.attributes(
											Composed.ID.as()
															.primaryKey())
							.build());
		}
	}

	private static final class ComposingDomain extends DomainModel {

		private ComposingDomain() {
			super(Composing.DOMAIN);
			add(new ComposedDomain());
			add(Composing.TYPE.as()
							.attributes(
											Composing.ID.as()
															.primaryKey(),
											Composing.COMPOSED_ID.as()
															.column(),
											Composing.COMPOSED_FK.as()
															.foreignKey())
							.build());
		}
	}

	interface LambdaShout {
		DomainType DOMAIN = DomainType.domainType("EntitySerializerTest.lambda");
		EntityType TYPE = DOMAIN.entityType("lambda");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
		Property<String> SHOUT = TYPE.stringProperty("shout");
	}

	private static final class LambdaDomain extends DomainModel {

		private LambdaDomain() {
			super(LambdaShout.DOMAIN);
			add(LambdaShout.TYPE.as()
							.attributes(
											LambdaShout.ID.as()
															.primaryKey(),
											LambdaShout.NAME.as()
															.column(),
											LambdaShout.SHOUT.as()
															.derived()
															.from(LambdaShout.NAME)
															.with(values -> values.optional(LambdaShout.NAME)
																			.map(String::toUpperCase)
																			.orElse(null)))
							.build());
		}
	}

	interface ValueShout {
		DomainType DOMAIN = DomainType.domainType("EntitySerializerTest.value");
		EntityType TYPE = DOMAIN.entityType("value");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
		Property<String> SHOUT = TYPE.stringProperty("shout");
	}

	private static final class ValueDomain extends DomainModel {

		private ValueDomain() {
			super(ValueShout.DOMAIN);
			add(ValueShout.TYPE.as()
							.attributes(
											ValueShout.ID.as()
															.primaryKey(),
											ValueShout.NAME.as()
															.column(),
											ValueShout.SHOUT.as()
															.derived()
															.from(ValueShout.NAME)
															.with(new Shout()))
							.build());
		}
	}

	private static final class Shout implements DerivedValue<String> {

		@Serial
		private static final long serialVersionUID = 1;

		@Override
		public @Nullable String from(SourceValues values) {
			return values.optional(ValueShout.NAME)
							.map(String::toUpperCase)
							.orElse(null);
		}
	}
}
