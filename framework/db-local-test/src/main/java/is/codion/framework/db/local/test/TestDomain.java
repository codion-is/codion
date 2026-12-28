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

import is.codion.common.db.exception.DatabaseException;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.DomainModel;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.Column.Generator;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.query.EntitySelectQuery;
import is.codion.framework.domain.operation.DatabaseProcedure;
import is.codion.framework.domain.operation.ProcedureType;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.UUID;

import static is.codion.framework.db.local.test.Difference.BACKTICKS;
import static is.codion.framework.db.local.test.Difference.EXCLUSION_CONSTRAINTS;
import static is.codion.framework.db.local.test.TestDatabase.DATABASE;
import static is.codion.framework.domain.DomainType.domainType;
import static is.codion.framework.domain.operation.ProcedureType.procedureType;

/**
 * The tables each database's script creates, named for what they test
 */
final class TestDomain extends DomainModel {

	static final DomainType DOMAIN = domainType("test");

	static final ProcedureType<LocalEntityConnection, String> FAILING = procedureType("failing");

	static final TestDomain INSTANCE = new TestDomain();

	private TestDomain() {
		super(DOMAIN);
		add(typeValue(), bigIntegerValue(), uuidValue(),
						identityKey(), sequenceKey(), automaticKey(), defaultKey(), defaultValue(), generatedKey(), compositeKey(), quotedKey(),
						parent(), child(), childCount(), amountCount(), compositeChild(), slowQuery(), missingTable(), missingColumn(), mistypedColumn());
		if (DATABASE.has(EXCLUSION_CONSTRAINTS)) {
			add(exclusion());
		}
		add(FAILING, new Failing());
	}

	/**
	 * Fails by the statement given, or once executed, throwing an exception without its error
	 */
	private static final class Failing implements DatabaseProcedure<LocalEntityConnection, String> {

		@Override
		public void execute(LocalEntityConnection connection, String sql) {
			try (Statement statement = connection.connection().createStatement()) {
				statement.execute(sql);
			}
			catch (SQLException e) {
				throw new DatabaseException("failing");
			}
			throw new DatabaseException("failing");
		}
	}

	/**
	 * A column of each type
	 */
	interface TypeValue {
		EntityType TYPE = DOMAIN.entityType("type_value");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Long> LONG = TYPE.longColumn("long_value");
		Column<Integer> INTEGER = TYPE.integerColumn("integer_value");
		Column<Short> SHORT = TYPE.shortColumn("short_value");
		Column<Double> DOUBLE = TYPE.doubleColumn("double_value");
		Column<BigDecimal> DECIMAL = TYPE.bigDecimalColumn("decimal_value");
		Column<String> STRING = TYPE.stringColumn("string_value");
		Column<Character> CHARACTER = TYPE.characterColumn("character_value");
		Column<Size> ENUM = TYPE.column("enum_value", Size.class);
		Column<Boolean> BOOLEAN = TYPE.booleanColumn("boolean_value");
		Column<LocalDate> DATE = TYPE.localDateColumn("date_value");
		Column<LocalTime> TIME = TYPE.localTimeColumn("time_value");
		Column<LocalDateTime> DATE_TIME = TYPE.localDateTimeColumn("date_time_value");
		Column<OffsetDateTime> OFFSET_DATE_TIME = TYPE.offsetDateTimeColumn("offset_date_time_value");
		Column<Instant> INSTANT = TYPE.instantColumn("instant_value");
		Column<byte[]> BYTES = TYPE.byteArrayColumn("bytes_value");
		Column<String> TEXT = TYPE.stringColumn("text_value");

		enum Size {
			SMALL, LARGE
		}
	}

	private static EntityDefinition typeValue() {
		return TypeValue.TYPE.as()
						.attributes(
										TypeValue.ID.as()
														.primaryKey()
														.generator(Generator.identity()),
										TypeValue.LONG.as()
														.column(),
										TypeValue.INTEGER.as()
														.column(),
										TypeValue.SHORT.as()
														.column(),
										TypeValue.DOUBLE.as()
														.column()
														.fractionDigits(15),
										TypeValue.DECIMAL.as()
														.column()
														.fractionDigits(4),
										TypeValue.STRING.as()
														.column()
														.trim(false),
										TypeValue.CHARACTER.as()
														.column(),
										TypeValue.ENUM.as()
														.column(),
										TypeValue.BOOLEAN.as()
														.column(),
										TypeValue.DATE.as()
														.column(),
										TypeValue.TIME.as()
														.column(),
										TypeValue.DATE_TIME.as()
														.column(),
										TypeValue.OFFSET_DATE_TIME.as()
														.column(),
										TypeValue.INSTANT.as()
														.column(),
										TypeValue.BYTES.as()
														.column(),
										TypeValue.TEXT.as()
														.column()
														.trim(false))
						.build();
	}

	/**
	 * In a table of its own, not every database reading it
	 */
	interface BigIntegerValue {
		EntityType TYPE = DOMAIN.entityType("big_integer_value");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<BigInteger> BIG_INTEGER = TYPE.bigIntegerColumn("big_integer_value");
	}

	private static EntityDefinition bigIntegerValue() {
		return BigIntegerValue.TYPE.as()
						.attributes(
										BigIntegerValue.ID.as()
														.primaryKey()
														.generator(Generator.identity()),
										BigIntegerValue.BIG_INTEGER.as()
														.column())
						.build();
	}

	/**
	 * In a table of its own, a type for it being the exception, see {@link Difference#UUID_TYPE}
	 */
	interface UuidValue {
		EntityType TYPE = DOMAIN.entityType("uuid_value");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<UUID> UUID = TYPE.column("uuid_value", UUID.class);
	}

	private static EntityDefinition uuidValue() {
		return UuidValue.TYPE.as()
						.attributes(
										UuidValue.ID.as()
														.primaryKey()
														.generator(Generator.identity()),
										UuidValue.UUID.as()
														.column())
						.build();
	}

	interface IdentityKey {
		EntityType TYPE = DOMAIN.entityType("identity_key");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
	}

	private static EntityDefinition identityKey() {
		return IdentityKey.TYPE.as()
						.attributes(
										IdentityKey.ID.as()
														.primaryKey()
														.generator(Generator.preserving(Generator.identity())),
										IdentityKey.NAME.as()
														.column())
						.build();
	}

	interface SequenceKey {
		EntityType TYPE = DOMAIN.entityType("sequence_key");

		Column<Long> ID = TYPE.longColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
	}

	private static EntityDefinition sequenceKey() {
		return SequenceKey.TYPE.as()
						.attributes(
										SequenceKey.ID.as()
														.primaryKey()
														.generator(Generator.sequence("sequence_key_seq")),
										SequenceKey.NAME.as()
														.column())
						.build();
	}

	/**
	 * A key generated as the row is inserted, by an identity or a sequence, queried for afterwards
	 */
	interface AutomaticKey {
		EntityType TYPE = DOMAIN.entityType("automatic_key");

		Column<Long> ID = TYPE.longColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
	}

	private static EntityDefinition automaticKey() {
		return AutomaticKey.TYPE.as()
						.attributes(
										AutomaticKey.ID.as()
														.primaryKey()
														.generator(Generator.automatic("automatic_key_seq")),
										AutomaticKey.NAME.as()
														.column())
						.build();
	}

	/**
	 * A key made by the default of its column
	 */
	interface DefaultKey {
		EntityType TYPE = DOMAIN.entityType("default_key");

		Column<Long> ID = TYPE.longColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
	}

	private static EntityDefinition defaultKey() {
		return DefaultKey.TYPE.as()
						.attributes(
										DefaultKey.ID.as()
														.primaryKey()
														.generator(Generator.defaulting()),
										DefaultKey.NAME.as()
														.column())
						.build();
	}

	/**
	 * Columns having a default, a value given or not, and never given
	 */
	interface DefaultValue {
		EntityType TYPE = DOMAIN.entityType("default_value");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
		Column<String> STATUS = TYPE.stringColumn("status");
		Column<LocalDateTime> CREATED = TYPE.localDateTimeColumn("created");
	}

	private static EntityDefinition defaultValue() {
		return DefaultValue.TYPE.as()
						.attributes(
										DefaultValue.ID.as()
														.primaryKey()
														.generator(Generator.identity()),
										DefaultValue.NAME.as()
														.column(),
										DefaultValue.STATUS.as()
														.column()
														.withDefault(true),
										DefaultValue.CREATED.as()
														.column()
														.generator(Generator.defaulting()))
						.build();
	}

	/**
	 * Nothing but a generated key
	 */
	interface GeneratedKey {
		EntityType TYPE = DOMAIN.entityType("generated_key");

		Column<Integer> ID = TYPE.integerColumn("id");
	}

	private static EntityDefinition generatedKey() {
		return GeneratedKey.TYPE.as()
						.attributes(
										GeneratedKey.ID.as()
														.primaryKey()
														.generator(Generator.identity()))
						.build();
	}

	interface CompositeKey {
		EntityType TYPE = DOMAIN.entityType("composite_key");

		Column<Integer> FIRST_ID = TYPE.integerColumn("first_id");
		Column<String> SECOND_ID = TYPE.stringColumn("second_id");
		Column<String> NAME = TYPE.stringColumn("name");
	}

	private static EntityDefinition compositeKey() {
		return CompositeKey.TYPE.as()
						.attributes(
										CompositeKey.FIRST_ID.as()
														.primaryKey(0)
														.updatable(true),
										CompositeKey.SECOND_ID.as()
														.primaryKey(1)
														.updatable(true),
										CompositeKey.NAME.as()
														.column())
						.build();
	}

	/**
	 * Names in mixed case, with a space and reserved, quoted
	 */
	interface QuotedKey {
		EntityType TYPE = DOMAIN.entityType(quoted("Quoted Key"));

		Column<Integer> ID = TYPE.integerColumn(quoted("Id"));
		Column<String> ORDER = TYPE.stringColumn(quoted("order"));

		private static String quoted(String name) {
			return DATABASE.has(BACKTICKS) ? "`" + name + "`" : "\"" + name + "\"";
		}
	}

	private static EntityDefinition quotedKey() {
		return QuotedKey.TYPE.as()
						.attributes(
										QuotedKey.ID.as()
														.primaryKey()
														.generator(Generator.identity()),
										QuotedKey.ORDER.as()
														.column())
						.build();
	}

	/**
	 * A row of which can violate each kind of constraint
	 */
	interface Parent {
		EntityType TYPE = DOMAIN.entityType("parent");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
		Column<String> CODE = TYPE.stringColumn("code");
		Column<Integer> AMOUNT = TYPE.integerColumn("amount");
		Column<BigDecimal> PERCENTAGE = TYPE.bigDecimalColumn("percentage");
	}

	private static EntityDefinition parent() {
		return Parent.TYPE.as()
						.attributes(
										Parent.ID.as()
														.primaryKey()
														.updatable(true),
										Parent.NAME.as()
														.column(),
										Parent.CODE.as()
														.column(),
										Parent.AMOUNT.as()
														.column(),
										Parent.PERCENTAGE.as()
														.column())
						.build();
	}

	interface Child {
		EntityType TYPE = DOMAIN.entityType("child");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> PARENT_ID = TYPE.integerColumn("parent_id");

		ForeignKey PARENT_FK = TYPE.foreignKey("parent_fk", PARENT_ID, Parent.ID);

		// from the row referenced
		Column<String> PARENT_CODE = TYPE.stringColumn("parent_code");
		Column<Integer> PARENT_AMOUNT = TYPE.integerColumn("parent_amount");
	}

	private static EntityDefinition child() {
		return Child.TYPE.as()
						.attributes(
										Child.ID.as()
														.primaryKey()
														.generator(Generator.identity()),
										Child.PARENT_ID.as()
														.column(),
										Child.PARENT_FK.as()
														.foreignKey(),
										Child.PARENT_CODE.as()
														.subquery(Child.PARENT_FK, Parent.CODE),
										Child.PARENT_AMOUNT.as()
														.subquery(Child.PARENT_FK, Parent.AMOUNT))
						.build();
	}

	/**
	 * A row for each parent having children, with their number
	 */
	interface ChildCount {
		EntityType TYPE = DOMAIN.entityType("child_count");

		Column<Integer> PARENT_ID = TYPE.integerColumn("parent_id");
		Column<Long> CHILDREN = TYPE.longColumn("children");
	}

	private static EntityDefinition childCount() {
		return ChildCount.TYPE.as()
						.attributes(
										ChildCount.PARENT_ID.as()
														.primaryKey()
														.groupBy(true),
										ChildCount.CHILDREN.as()
														.column()
														.expression("count(*)")
														.aggregate(true))
						.table("child")
						.readOnly(true)
						.build();
	}

	/**
	 * A row for each amount, null included, with the number of parents having it
	 */
	interface AmountCount {
		EntityType TYPE = DOMAIN.entityType("amount_count");

		Column<Integer> AMOUNT = TYPE.integerColumn("amount");
		Column<Long> PARENTS = TYPE.longColumn("parents");
	}

	private static EntityDefinition amountCount() {
		return AmountCount.TYPE.as()
						.attributes(
										AmountCount.AMOUNT.as()
														.column()
														.groupBy(true),
										AmountCount.PARENTS.as()
														.column()
														.expression("count(*)")
														.aggregate(true))
						.table("parent")
						.readOnly(true)
						.build();
	}

	interface CompositeChild {
		EntityType TYPE = DOMAIN.entityType("composite_child");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> FIRST_ID = TYPE.integerColumn("first_id");
		Column<String> SECOND_ID = TYPE.stringColumn("second_id");

		ForeignKey KEY_FK = TYPE.foreignKey("key_fk", FIRST_ID, CompositeKey.FIRST_ID, SECOND_ID, CompositeKey.SECOND_ID);
	}

	private static EntityDefinition compositeChild() {
		return CompositeChild.TYPE.as()
						.attributes(
										CompositeChild.ID.as()
														.primaryKey(),
										CompositeChild.FIRST_ID.as()
														.column(),
										CompositeChild.SECOND_ID.as()
														.column(),
										CompositeChild.KEY_FK.as()
														.foreignKey())
						.build();
	}

	interface Exclusion {
		EntityType TYPE = DOMAIN.entityType("exclusion");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> FROM = TYPE.integerColumn("from_value");
		Column<Integer> TO = TYPE.integerColumn("to_value");
	}

	private static EntityDefinition exclusion() {
		return Exclusion.TYPE.as()
						.attributes(
										Exclusion.ID.as()
														.primaryKey()
														.generator(Generator.identity()),
										Exclusion.FROM.as()
														.column(),
										Exclusion.TO.as()
														.column())
						.build();
	}

	/**
	 * As slow as there are parents, their number to the sixth power
	 */
	interface SlowQuery {
		EntityType TYPE = DOMAIN.entityType("slow_query");

		Column<Long> MAXIMUM = TYPE.longColumn("maximum");
	}

	private static EntityDefinition slowQuery() {
		return SlowQuery.TYPE.as()
						.attributes(
										SlowQuery.MAXIMUM.as()
														.column()
														.expression("max(a.id - b.id + c.id - d.id + e.id - f.id)")
														.aggregate(true))
						.selectQuery(EntitySelectQuery.builder()
										.from("parent a, parent b, parent c, parent d, parent e, parent f")
										.build())
						.table("parent")
						.readOnly(true)
						.build();
	}

	/**
	 * No such table
	 */
	interface MissingTable {
		EntityType TYPE = DOMAIN.entityType("missing_table");

		Column<Integer> ID = TYPE.integerColumn("id");
	}

	private static EntityDefinition missingTable() {
		return MissingTable.TYPE.as()
						.attributes(
										MissingTable.ID.as()
														.primaryKey())
						.readOnly(true)
						.build();
	}

	/**
	 * A column the table does not have
	 */
	interface MissingColumn {
		EntityType TYPE = DOMAIN.entityType("missing_column");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> MISSING = TYPE.stringColumn("missing");
	}

	private static EntityDefinition missingColumn() {
		return MissingColumn.TYPE.as()
						.attributes(
										MissingColumn.ID.as()
														.primaryKey(),
										MissingColumn.MISSING.as()
														.column())
						.table("parent")
						.readOnly(true)
						.build();
	}

	/**
	 * A column of text mapped as one of numbers
	 */
	interface MistypedColumn {
		EntityType TYPE = DOMAIN.entityType("mistyped_column");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> CODE = TYPE.integerColumn("code");
	}

	private static EntityDefinition mistypedColumn() {
		return MistypedColumn.TYPE.as()
						.attributes(
										MistypedColumn.ID.as()
														.primaryKey(),
										MistypedColumn.CODE.as()
														.column())
						.table("parent")
						.readOnly(true)
						.build();
	}
}
