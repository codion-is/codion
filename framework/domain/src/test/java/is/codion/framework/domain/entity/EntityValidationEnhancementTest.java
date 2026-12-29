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
 * Copyright (c) 2025 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity;

import is.codion.common.utilities.Text;
import is.codion.framework.domain.DomainModel;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.EntityValidator.Operation;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.Column.Generator;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.Property;
import is.codion.framework.domain.entity.exception.AttributeValidationException;
import is.codion.framework.domain.entity.exception.EntityValidationException;
import is.codion.framework.domain.entity.exception.InvalidItemException;
import is.codion.framework.domain.entity.exception.NullValueException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import static is.codion.common.utilities.item.Item.item;
import static is.codion.framework.domain.DomainType.domainType;
import static is.codion.framework.domain.entity.EntityValidator.Operation.INSERT;
import static is.codion.framework.domain.entity.EntityValidator.Operation.UPDATE;
import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive tests for entity validation functionality
 */
@DisplayName("EntityValidationEnhancement")
public final class EntityValidationEnhancementTest {

	private static final DomainType DOMAIN_TYPE = domainType("validation_test");

	private Entities entities;

	interface Customer {
		EntityType TYPE = DOMAIN_TYPE.entityType("customer");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
		Column<String> EMAIL = TYPE.stringColumn("email");
		Column<String> PHONE = TYPE.stringColumn("phone");
		Column<LocalDate> BIRTH_DATE = TYPE.localDateColumn("birth_date");
		Column<BigDecimal> CREDIT_LIMIT = TYPE.bigDecimalColumn("credit_limit");
		Column<String> STATUS = TYPE.stringColumn("status");
		Column<String> COUNTRY_CODE = TYPE.stringColumn("country_code");
		Column<Integer> LOYALTY_POINTS = TYPE.integerColumn("loyalty_points");

		// Derived attribute for validation
		Property<Integer> AGE = TYPE.integerProperty("age");
	}

	interface Product {
		EntityType TYPE = DOMAIN_TYPE.entityType("product");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> CODE = TYPE.stringColumn("code");
		Column<String> NAME = TYPE.stringColumn("name");
		Column<BigDecimal> PRICE = TYPE.bigDecimalColumn("price");
		Column<Integer> STOCK_QUANTITY = TYPE.integerColumn("stock_quantity");
		Column<String> CATEGORY = TYPE.stringColumn("category");
		Column<LocalDateTime> EXPIRY_DATE = TYPE.localDateTimeColumn("expiry_date");
		Column<Boolean> ACTIVE = TYPE.booleanColumn("active");
		Column<Double> WEIGHT = TYPE.doubleColumn("weight");
		Column<String> BARCODE = TYPE.stringColumn("barcode");
	}

	interface Order {
		EntityType TYPE = DOMAIN_TYPE.entityType("order");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> CUSTOMER_ID = TYPE.integerColumn("customer_id");
		Column<LocalDateTime> ORDER_DATE = TYPE.localDateTimeColumn("order_date");
		Column<String> STATUS = TYPE.stringColumn("status");
		Column<BigDecimal> TOTAL = TYPE.bigDecimalColumn("total");
		Column<String> NOTES = TYPE.stringColumn("notes");

		ForeignKey CUSTOMER_FK = TYPE.foreignKey("customer_fk", CUSTOMER_ID, Customer.ID);
	}

	interface OrderItem {
		EntityType TYPE = DOMAIN_TYPE.entityType("order_item");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> ORDER_ID = TYPE.integerColumn("order_id");
		Column<Integer> PRODUCT_ID = TYPE.integerColumn("product_id");
		Column<Integer> QUANTITY = TYPE.integerColumn("quantity");
		Column<BigDecimal> UNIT_PRICE = TYPE.bigDecimalColumn("unit_price");
		Column<BigDecimal> DISCOUNT = TYPE.bigDecimalColumn("discount");

		ForeignKey ORDER_FK = TYPE.foreignKey("order_fk", ORDER_ID, Order.ID);
		ForeignKey PRODUCT_FK = TYPE.foreignKey("product_fk", PRODUCT_ID, Product.ID);

		// Derived for cross-entity validation
		Property<BigDecimal> LINE_TOTAL = TYPE.bigDecimalProperty("line_total");
	}

	interface Ticket {
		EntityType TYPE = DOMAIN_TYPE.entityType("ticket");

		Column<Integer> ID = TYPE.integerColumn("id");
		// required, each, and given a value on insert by a generator, by the database, or by neither
		Column<String> NUMBER = TYPE.stringColumn("number");
		Column<String> CODE = TYPE.stringColumn("code");
		Column<String> NAME = TYPE.stringColumn("name");
	}

	interface Draft {
		EntityType TYPE = DOMAIN_TYPE.entityType("draft");

		// a key entered, not generated
		Column<String> CODE = TYPE.stringColumn("code");
		// required, each, and given a value on insert by the database
		Column<String> STATUS = TYPE.stringColumn("status");
		Column<LocalDate> CREATED = TYPE.localDateColumn("created");
		Column<Integer> VERSION = TYPE.integerColumn("version");
		// required, and given a value by the database alone
		Column<Integer> OWNER_ID = TYPE.integerColumn("owner_id");
		ForeignKey OWNER_FK = TYPE.foreignKey("owner_fk", OWNER_ID, Customer.ID);
		// required, and given a value by no one but the user
		Property<String> NOTE = TYPE.stringProperty("note");
	}

	// As Draft, existing once it has a version, not once it has a key
	interface Versioned {
		EntityType TYPE = DOMAIN_TYPE.entityType("versioned");

		Column<String> CODE = TYPE.stringColumn("code");
		Column<LocalDate> CREATED = TYPE.localDateColumn("created");
		Column<Integer> VERSION = TYPE.integerColumn("version");
	}

	private static final class TestDomain extends DomainModel {

		private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9+_.-]+@(.+)$");
		private static final Pattern PHONE_PATTERN = Pattern.compile("^\\+?[0-9]{10,15}$");
		private static final Pattern BARCODE_PATTERN = Pattern.compile("^[0-9]{12,13}$");

		public TestDomain() {
			super(DOMAIN_TYPE);

			// Customer entity
			add(Customer.TYPE.as()
							.attributes(
											Customer.ID.as().primaryKey(),
											Customer.NAME.as()
															.column()
															.nullable(false)
															.maximumLength(100),
											Customer.EMAIL.as()
															.column()
															.nullable(false)
															.maximumLength(255),
											Customer.PHONE.as()
															.column()
															.maximumLength(20),
											Customer.BIRTH_DATE.as()
															.column(),
											Customer.CREDIT_LIMIT.as()
															.column()
															.nullable(false)
															.range(BigDecimal.ZERO, new BigDecimal("1000000")),
											Customer.STATUS.as()
															.column()
															.nullable(false)
															.items(asList(item("ACTIVE"), item("INACTIVE"), item("SUSPENDED"))),
											Customer.COUNTRY_CODE.as()
															.column()
															.nullable(false)
															.maximumLength(2),
											Customer.LOYALTY_POINTS.as()
															.column()
															.nullable(false)
															.defaultValue(0)
															.minimum(0),
											Customer.AGE.as()
															.derived()
															.from(Customer.BIRTH_DATE)
															.with(values -> {
																LocalDate birthDate = values.get(Customer.BIRTH_DATE);
																if (birthDate != null) {
																	return LocalDate.now().getYear() - birthDate.getYear();
																}
																return null;
															}))
							.validator(new CustomerValidator()).build());

			// Product entity
			add(Product.TYPE.as()
							.attributes(
											Product.ID.as().primaryKey(),
											Product.CODE.as()
															.column()
															.nullable(false)
															.maximumLength(20),
											Product.NAME.as()
															.column()
															.nullable(false)
															.maximumLength(200),
											Product.PRICE.as()
															.column()
															.nullable(false)
															.minimum(BigDecimal.ZERO),
											Product.STOCK_QUANTITY.as()
															.column()
															.nullable(false)
															.minimum(0),
											Product.CATEGORY.as()
															.column()
															.nullable(false)
															.items(asList(item("ELECTRONICS"), item("CLOTHING"), item("FOOD"), item("BOOKS"), item("OTHER"))),
											Product.EXPIRY_DATE.as()
															.column(),
											Product.ACTIVE.as()
															.column()
															.nullable(false)
															.defaultValue(true),
											Product.WEIGHT.as()
															.column()
															.range(0.0, 1000.0),
											Product.BARCODE.as()
															.column()
															.maximumLength(13))
							.validator(new ProductValidator()).build());

			// Order entity
			add(Order.TYPE.as()
							.attributes(
											Order.ID.as().primaryKey(),
											Order.CUSTOMER_ID.as()
															.column()
															.nullable(false),
											Order.ORDER_DATE.as()
															.column()
															.nullable(false),
											Order.STATUS.as()
															.column()
															.nullable(false)
															.items(asList(item("PENDING"), item("PROCESSING"), item("SHIPPED"), item("DELIVERED"), item("CANCELLED"))),
											Order.TOTAL.as()
															.column()
															.nullable(false)
															.minimum(BigDecimal.ZERO),
											Order.NOTES.as()
															.column()
															.maximumLength(1000),
											Order.CUSTOMER_FK.as()
															.foreignKey())
							.validator(new OrderValidator()).build());

			// OrderItem entity
			add(OrderItem.TYPE.as()
							.attributes(
											OrderItem.ID.as().primaryKey(),
											OrderItem.ORDER_ID.as()
															.column()
															.nullable(false),
											OrderItem.PRODUCT_ID.as()
															.column()
															.nullable(false),
											OrderItem.QUANTITY.as()
															.column()
															.nullable(false)
															.range(1, 1000),
											OrderItem.UNIT_PRICE.as()
															.column()
															.nullable(false)
															.minimum(BigDecimal.ZERO),
											OrderItem.DISCOUNT.as()
															.column()
															.nullable(false)
															.defaultValue(BigDecimal.ZERO)
															.range(BigDecimal.ZERO, new BigDecimal("100")),
											OrderItem.ORDER_FK.as()
															.foreignKey(),
											OrderItem.PRODUCT_FK.as()
															.foreignKey()
															.include(Product.STOCK_QUANTITY, Product.ACTIVE),
											OrderItem.LINE_TOTAL.as()
															.derived()
															.from(OrderItem.QUANTITY, OrderItem.UNIT_PRICE, OrderItem.DISCOUNT)
															.with(values -> {
																Integer quantity = values.get(OrderItem.QUANTITY);
																BigDecimal unitPrice = values.get(OrderItem.UNIT_PRICE);
																BigDecimal discount = values.get(OrderItem.DISCOUNT);
																if (quantity != null && unitPrice != null && discount != null) {
																	BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(quantity));
																	BigDecimal discountAmount = subtotal.multiply(discount.divide(new BigDecimal("100")));
																	return subtotal.subtract(discountAmount);
																}
																return null;
															}))
							.validator(new OrderItemValidator()).build());

			add(Ticket.TYPE.as()
							.attributes(
											Ticket.ID.as()
															.primaryKey()
															.generator(Generator.identity()),
											Ticket.NUMBER.as()
															.column()
															.nullable(false)
															.generator(new Generator<String>() {}),
											Ticket.CODE.as()
															.column()
															.nullable(false)
															.withDefault(true),
											Ticket.NAME.as()
															.column()
															.nullable(false))
							.build());

			add(Draft.TYPE.as()
							.attributes(
											Draft.CODE.as()
															.primaryKey(),
											Draft.STATUS.as()
															.column()
															.items(asList(item("A", "Active"), item("I", "Inactive")))
															.nullable(false)
															.withDefault(true),
											Draft.CREATED.as()
															.column()
															.nullable(false)
															.withDefault(true),
											Draft.VERSION.as()
															.column(),
											Draft.OWNER_ID.as()
															.column()
															.nullable(false)
															.readOnly(true),
											Draft.OWNER_FK.as()
															.foreignKey(),
											Draft.NOTE.as()
															.property()
															.nullable(false))
							.build());

			add(Versioned.TYPE.as()
							.attributes(
											Versioned.CODE.as()
															.primaryKey(),
											Versioned.CREATED.as()
															.column()
															.nullable(false)
															.withDefault(true),
											Versioned.VERSION.as()
															.column())
							.exists(new HasVersion())
							.build());
		}

		private static final class HasVersion implements java.util.function.Predicate<Entity>, java.io.Serializable {

			@Override
			public boolean test(Entity entity) {
				return entity.original(Versioned.VERSION) != null;
			}
		}

		private static class CustomerValidator implements EntityValidator {
			@Override
			public void validate(Entity entity, Attribute<?> attribute, Operation operation) throws AttributeValidationException {
				EntityValidator.super.validate(entity, attribute, operation);

				if (attribute.equals(Customer.EMAIL)) {
					String email = entity.get(Customer.EMAIL);
					if (email != null && !EMAIL_PATTERN.matcher(email).matches()) {
						throw new AttributeValidationException(Customer.EMAIL, email, "Invalid email format");
					}
				}

				if (attribute.equals(Customer.PHONE)) {
					String phone = entity.get(Customer.PHONE);
					if (phone != null && !PHONE_PATTERN.matcher(phone).matches()) {
						throw new AttributeValidationException(Customer.PHONE, phone, "Invalid phone format");
					}
				}

				if (attribute.equals(Customer.BIRTH_DATE)) {
					LocalDate birthDate = entity.get(Customer.BIRTH_DATE);
					if (birthDate != null) {
						if (birthDate.isAfter(LocalDate.now())) {
							throw new AttributeValidationException(Customer.BIRTH_DATE, birthDate, "Birth date cannot be in the future");
						}
						if (birthDate.isBefore(LocalDate.now().minusYears(150))) {
							throw new AttributeValidationException(Customer.BIRTH_DATE, birthDate, "Birth date too far in the past");
						}
					}
				}

				if (attribute.equals(Customer.COUNTRY_CODE)) {
					String countryCode = entity.get(Customer.COUNTRY_CODE);
					if (countryCode != null && !countryCode.matches("^[A-Z]{2}$")) {
						throw new AttributeValidationException(Customer.COUNTRY_CODE, countryCode, "Country code must be 2 uppercase letters");
					}
				}
			}
		}

		private static class ProductValidator implements EntityValidator {
			@Override
			public void validate(Entity entity, Attribute<?> attribute, Operation operation) throws AttributeValidationException {
				EntityValidator.super.validate(entity, attribute, operation);

				if (attribute.equals(Product.CODE)) {
					String code = entity.get(Product.CODE);
					if (code != null && !code.matches("^[A-Z0-9-]+$")) {
						throw new AttributeValidationException(Product.CODE, code, "Product code must contain only uppercase letters, numbers, and hyphens");
					}
				}

				if (attribute.equals(Product.EXPIRY_DATE)) {
					LocalDateTime expiryDate = entity.get(Product.EXPIRY_DATE);
					String category = entity.get(Product.CATEGORY);
					if ("FOOD".equals(category) && expiryDate == null) {
						throw new AttributeValidationException(Product.EXPIRY_DATE, null, "Food products must have an expiry date");
					}
				}

				if (attribute.equals(Product.BARCODE)) {
					String barcode = entity.get(Product.BARCODE);
					if (barcode != null && !BARCODE_PATTERN.matcher(barcode).matches()) {
						throw new AttributeValidationException(Product.BARCODE, barcode, "Barcode must be 12 or 13 digits");
					}
				}
			}
		}

		private static class OrderValidator implements EntityValidator {
			@Override
			public void validate(Entity entity, Attribute<?> attribute, Operation operation) throws AttributeValidationException {
				EntityValidator.super.validate(entity, attribute, operation);

				if (attribute.equals(Order.ORDER_DATE)) {
					LocalDateTime orderDate = entity.get(Order.ORDER_DATE);
					if (orderDate != null && orderDate.isAfter(LocalDateTime.now())) {
						throw new AttributeValidationException(Order.ORDER_DATE, orderDate, "Order date cannot be in the future");
					}
				}

				if (attribute.equals(Order.STATUS)) {
					String status = entity.get(Order.STATUS);
					String previousStatus = entity.original(Order.STATUS);

					// State transition validation
					if (previousStatus != null && status != null && !previousStatus.equals(status)) {
						if ("DELIVERED".equals(previousStatus) && !"CANCELLED".equals(status)) {
							throw new AttributeValidationException(Order.STATUS, status, "Delivered orders can only be cancelled");
						}
						if ("CANCELLED".equals(previousStatus)) {
							throw new AttributeValidationException(Order.STATUS, status, "Cancelled orders cannot be modified");
						}
					}
				}
			}
		}

		private static class OrderItemValidator implements EntityValidator {
			@Override
			public void validate(Entity entity, Attribute<?> attribute, Operation operation) throws AttributeValidationException {
				EntityValidator.super.validate(entity, attribute, operation);

				if (attribute.equals(OrderItem.QUANTITY)) {
					Integer quantity = entity.get(OrderItem.QUANTITY);
					Entity product = entity.get(OrderItem.PRODUCT_FK);

					if (quantity != null && product != null) {
						Integer stockQuantity = product.get(Product.STOCK_QUANTITY);
						if (stockQuantity != null && quantity > stockQuantity) {
							throw new AttributeValidationException(OrderItem.QUANTITY, quantity,
											"Quantity exceeds available stock (" + stockQuantity + ")");
						}

						Boolean active = product.get(Product.ACTIVE);
						if (Boolean.FALSE.equals(active)) {
							throw new AttributeValidationException(OrderItem.PRODUCT_FK, product,
											"Cannot order inactive product");
						}
					}
				}

				if (attribute.equals(OrderItem.DISCOUNT)) {
					BigDecimal discount = entity.get(OrderItem.DISCOUNT);
					BigDecimal unitPrice = entity.get(OrderItem.UNIT_PRICE);

					if (discount != null && unitPrice != null &&
									discount.compareTo(new BigDecimal("50")) > 0 &&
									unitPrice.compareTo(new BigDecimal("100")) < 0) {
						throw new AttributeValidationException(OrderItem.DISCOUNT, discount,
										"Discount cannot exceed 50% for items under $100");
					}
				}
			}
		}
	}

	@BeforeEach
	void setUp() {
		entities = new TestDomain().entities();
	}

	@Nested
	@DisplayName("Basic Validation")
	class BasicValidationTest {

		@Test
		@DisplayName("null validation catches missing required values")
		void nullValidation_missingRequiredValues_throwsException() {
			// First create a valid entity
			Entity customer = entities.entity(Customer.TYPE)
							.with(Customer.ID, 1)
							.with(Customer.NAME, "John Doe")
							.with(Customer.EMAIL, "test@example.com")
							.with(Customer.CREDIT_LIMIT, new BigDecimal("1000"))
							.with(Customer.LOYALTY_POINTS, 0)
							.with(Customer.STATUS, "ACTIVE")
							.with(Customer.COUNTRY_CODE, "US")
							.build();

			EntityValidator validator = new EntityValidator() {};
			assertDoesNotThrow(() -> validator.validate(customer, INSERT));

			// Now remove required field and expect validation to fail
			customer.set(Customer.NAME, null);
			EntityValidationException exception = assertThrows(EntityValidationException.class,
							() -> validator.validate(customer, UPDATE));
			assertEquals(Customer.NAME, exception.exceptions().iterator().next().attribute());
		}

		@Test
		@DisplayName("length validation enforces maximum length")
		void lengthValidation_exceedsMaxLength_throwsException() {
			// First create a valid entity
			Entity customer = entities.entity(Customer.TYPE)
							.with(Customer.ID, 1)
							.with(Customer.NAME, "Valid Name")
							.with(Customer.EMAIL, "test@example.com")
							.with(Customer.CREDIT_LIMIT, new BigDecimal("1000"))
							.with(Customer.LOYALTY_POINTS, 0)
							.with(Customer.STATUS, "ACTIVE")
							.with(Customer.COUNTRY_CODE, "US")
							.build();

			EntityValidator validator = new EntityValidator() {};
			assertDoesNotThrow(() -> validator.validate(customer, INSERT));

			// Now modify to violate length constraint and test validation
			customer.set(Customer.NAME, Text.leftPad("", 101, 'A')); // Exceeds 100 char limit
			EntityValidationException exception = assertThrows(EntityValidationException.class,
							() -> validator.validate(customer, UPDATE));
			assertEquals(Customer.NAME, exception.exceptions().iterator().next().attribute());
		}

		@Test
		@DisplayName("range validation enforces min and max values")
		void rangeValidation_outsideRange_throwsException() {
			// First create a valid entity
			Entity customer = entities.entity(Customer.TYPE)
							.with(Customer.ID, 1)
							.with(Customer.NAME, "Test Customer")
							.with(Customer.EMAIL, "test@example.com")
							.with(Customer.CREDIT_LIMIT, new BigDecimal("1000"))
							.with(Customer.LOYALTY_POINTS, 0)
							.with(Customer.STATUS, "ACTIVE")
							.with(Customer.COUNTRY_CODE, "US")
							.build();

			EntityValidator validator = new EntityValidator() {};
			assertDoesNotThrow(() -> validator.validate(customer, INSERT));

			// Now modify to violate range constraint and test validation
			customer.set(Customer.CREDIT_LIMIT, new BigDecimal("2000000")); // Exceeds max
			EntityValidationException exception = assertThrows(EntityValidationException.class,
							() -> validator.validate(customer, UPDATE));
			assertEquals(Customer.CREDIT_LIMIT, exception.exceptions().iterator().next().attribute());
		}

		@Test
		@DisplayName("item validation ensures value is in allowed list")
		void itemValidation_invalidItem_throwsException() {
			// Create entity with invalid item using entity(Map) to bypass immediate validation
			Map<Attribute<?>, Object> values = new HashMap<>();
			values.put(Customer.ID, 1);
			values.put(Customer.NAME, "Test Customer");
			values.put(Customer.EMAIL, "test@example.com");
			values.put(Customer.CREDIT_LIMIT, new BigDecimal("1000"));
			values.put(Customer.STATUS, "BLOCKED"); // Invalid status
			values.put(Customer.COUNTRY_CODE, "US");

			Entity customer = entities.definition(Customer.TYPE).entity(values);
			EntityValidator validator = new EntityValidator() {};
			AttributeValidationException exception = assertThrows(AttributeValidationException.class,
							() -> validator.validate(customer, Customer.STATUS, INSERT));
			assertEquals(Customer.STATUS, exception.attribute());
		}
	}

	@Nested
	@DisplayName("Custom Validation")
	class CustomValidationTest {

		@Test
		@DisplayName("email validation enforces format")
		void emailValidation_invalidFormat_throwsException() {
			// First create a valid entity
			Entity customer = entities.entity(Customer.TYPE)
							.with(Customer.ID, 1)
							.with(Customer.NAME, "Test Customer")
							.with(Customer.EMAIL, "valid@example.com")
							.with(Customer.CREDIT_LIMIT, new BigDecimal("1000"))
							.with(Customer.LOYALTY_POINTS, 0)
							.with(Customer.STATUS, "ACTIVE")
							.with(Customer.COUNTRY_CODE, "US")
							.build();

			TestDomain.CustomerValidator validator = new TestDomain.CustomerValidator();
			assertDoesNotThrow(() -> validator.validate(customer, INSERT));

			// Now modify to violate email format constraint and test validation
			customer.set(Customer.EMAIL, "invalid-email"); // Invalid format
			EntityValidationException exception = assertThrows(EntityValidationException.class,
							() -> validator.validate(customer, UPDATE));
			assertEquals(Customer.EMAIL, exception.exceptions().iterator().next().attribute());
			assertTrue(exception.getMessage().contains("Invalid email format"));
		}

		@ParameterizedTest
		@DisplayName("phone validation with various formats")
		@ValueSource(strings = {"+1234567890", "1234567890", "+123456789012345"})
		void phoneValidation_validFormats_passes(String phone) {
			Entity customer = entities.entity(Customer.TYPE)
							.with(Customer.ID, 1)
							.with(Customer.NAME, "Test Customer")
							.with(Customer.EMAIL, "test@example.com")
							.with(Customer.PHONE, phone)
							.with(Customer.CREDIT_LIMIT, new BigDecimal("1000"))
							.with(Customer.LOYALTY_POINTS, 0)
							.with(Customer.STATUS, "ACTIVE")
							.with(Customer.COUNTRY_CODE, "US")
							.build();

			TestDomain.CustomerValidator validator = new TestDomain.CustomerValidator();
			assertDoesNotThrow(() -> validator.validate(customer, INSERT));
		}

		@ParameterizedTest
		@DisplayName("phone validation with invalid formats")
		@ValueSource(strings = {"123", "abcd1234567890", "+12345678901234567890"})
		void phoneValidation_invalidFormats_throwsException(String phone) {
			// First create a valid entity
			Entity customer = entities.entity(Customer.TYPE)
							.with(Customer.ID, 1)
							.with(Customer.NAME, "Test Customer")
							.with(Customer.EMAIL, "test@example.com")
							.with(Customer.PHONE, "+1234567890") // Valid format initially
							.with(Customer.CREDIT_LIMIT, new BigDecimal("1000"))
							.with(Customer.LOYALTY_POINTS, 0)
							.with(Customer.STATUS, "ACTIVE")
							.with(Customer.COUNTRY_CODE, "US")
							.build();

			TestDomain.CustomerValidator validator = new TestDomain.CustomerValidator();
			assertDoesNotThrow(() -> validator.validate(customer, INSERT));

			// Now modify to violate phone format constraint and test validation
			customer.set(Customer.PHONE, phone);
			EntityValidationException exception = assertThrows(EntityValidationException.class,
							() -> validator.validate(customer, UPDATE));
			assertEquals(Customer.PHONE, exception.exceptions().iterator().next().attribute());
		}

		@Test
		@DisplayName("birth date validation prevents future dates")
		void birthDateValidation_futureDate_throwsException() {
			// First create a valid entity
			Entity customer = entities.entity(Customer.TYPE)
							.with(Customer.ID, 1)
							.with(Customer.NAME, "Test Customer")
							.with(Customer.EMAIL, "test@example.com")
							.with(Customer.BIRTH_DATE, LocalDate.now().minusYears(25))
							.with(Customer.CREDIT_LIMIT, new BigDecimal("1000"))
							.with(Customer.LOYALTY_POINTS, 0)
							.with(Customer.STATUS, "ACTIVE")
							.with(Customer.COUNTRY_CODE, "US")
							.build();

			TestDomain.CustomerValidator validator = new TestDomain.CustomerValidator();
			assertDoesNotThrow(() -> validator.validate(customer, INSERT));

			// Now modify to violate birth date constraint and test validation
			customer.set(Customer.BIRTH_DATE, LocalDate.now().plusDays(1));
			EntityValidationException exception = assertThrows(EntityValidationException.class,
							() -> validator.validate(customer, UPDATE));
			assertEquals(Customer.BIRTH_DATE, exception.exceptions().iterator().next().attribute());
			assertTrue(exception.getMessage().contains("future"));
		}

		@Test
		@DisplayName("country code validation enforces format")
		void countryCodeValidation_invalidFormat_throwsException() {
			// First create a valid entity
			Entity customer = entities.entity(Customer.TYPE)
							.with(Customer.ID, 1)
							.with(Customer.NAME, "Test Customer")
							.with(Customer.EMAIL, "test@example.com")
							.with(Customer.CREDIT_LIMIT, new BigDecimal("1000"))
							.with(Customer.LOYALTY_POINTS, 0)
							.with(Customer.STATUS, "ACTIVE")
							.with(Customer.COUNTRY_CODE, "US")
							.build();

			TestDomain.CustomerValidator validator = new TestDomain.CustomerValidator();
			assertDoesNotThrow(() -> validator.validate(customer, INSERT));

			// Now modify to violate country code format constraint and test validation
			customer.set(Customer.COUNTRY_CODE, "usa"); // Should be uppercase
			EntityValidationException exception = assertThrows(EntityValidationException.class,
							() -> validator.validate(customer, UPDATE));
			assertEquals(Customer.COUNTRY_CODE, exception.exceptions().iterator().next().attribute());
		}
	}

	@Nested
	@DisplayName("Cross-Entity Validation")
	class CrossEntityValidationTest {

		@Test
		@DisplayName("stock quantity validation prevents over-ordering")
		void stockQuantityValidation_exceedsStock_throwsException() {
			Entity product = entities.entity(Product.TYPE)
							.with(Product.ID, 1)
							.with(Product.NAME, "Test Product")
							.with(Product.CODE, "PROD-001")
							.with(Product.PRICE, new BigDecimal("50"))
							.with(Product.STOCK_QUANTITY, 5)
							.with(Product.CATEGORY, "OTHER")
							.with(Product.ACTIVE, true)
							.build();

			Entity order = entities.entity(Order.TYPE)
							.with(Order.ID, 1)
							.with(Order.CUSTOMER_ID, 1)
							.with(Order.ORDER_DATE, LocalDateTime.now())
							.with(Order.STATUS, "PENDING")
							.with(Order.TOTAL, new BigDecimal("500"))
							.build();

			Entity orderItem = entities.entity(OrderItem.TYPE)
							.with(OrderItem.ID, 1)
							.with(OrderItem.ORDER_FK, order)
							.with(OrderItem.PRODUCT_FK, product)
							.with(OrderItem.QUANTITY, 10) // Exceeds stock
							.with(OrderItem.UNIT_PRICE, new BigDecimal("50"))
							.with(OrderItem.DISCOUNT, BigDecimal.ZERO)
							.build();

			TestDomain.OrderItemValidator validator = new TestDomain.OrderItemValidator();
			AttributeValidationException exception = assertThrows(AttributeValidationException.class,
							() -> validator.validate(orderItem, OrderItem.QUANTITY, INSERT));
			assertEquals(OrderItem.QUANTITY, exception.attribute());
			assertTrue(exception.getMessage().contains("exceeds available stock"));
		}

		@Test
		@DisplayName("inactive product validation prevents ordering")
		void inactiveProductValidation_throwsException() {
			Entity product = entities.entity(Product.TYPE)
							.with(Product.ID, 1)
							.with(Product.NAME, "Test Product")
							.with(Product.CODE, "PROD-001")
							.with(Product.PRICE, new BigDecimal("50"))
							.with(Product.STOCK_QUANTITY, 100)
							.with(Product.CATEGORY, "OTHER")
							.with(Product.ACTIVE, false) // Inactive
							.build();

			Entity orderItem = entities.entity(OrderItem.TYPE)
							.with(OrderItem.ID, 1)
							.with(OrderItem.ORDER_ID, 1)
							.with(OrderItem.PRODUCT_FK, product)
							.with(OrderItem.QUANTITY, 1)
							.with(OrderItem.UNIT_PRICE, new BigDecimal("50"))
							.with(OrderItem.DISCOUNT, BigDecimal.ZERO)
							.build();

			TestDomain.OrderItemValidator validator = new TestDomain.OrderItemValidator();
			AttributeValidationException exception = assertThrows(AttributeValidationException.class,
							() -> validator.validate(orderItem, OrderItem.QUANTITY, INSERT));
			assertEquals(OrderItem.PRODUCT_FK, exception.attribute());
			assertTrue(exception.getMessage().contains("inactive product"));
		}

		@Test
		@DisplayName("discount validation based on unit price")
		void discountValidation_exceedsLimit_throwsException() {
			Entity orderItem = entities.entity(OrderItem.TYPE)
							.with(OrderItem.ID, 1)
							.with(OrderItem.ORDER_ID, 1)
							.with(OrderItem.PRODUCT_ID, 1)
							.with(OrderItem.QUANTITY, 1)
							.with(OrderItem.UNIT_PRICE, new BigDecimal("50")) // Under $100
							.with(OrderItem.DISCOUNT, new BigDecimal("60")) // Over 50%
							.build();

			TestDomain.OrderItemValidator validator = new TestDomain.OrderItemValidator();
			AttributeValidationException exception = assertThrows(AttributeValidationException.class,
							() -> validator.validate(orderItem, OrderItem.DISCOUNT, INSERT));
			assertEquals(OrderItem.DISCOUNT, exception.attribute());
			assertTrue(exception.getMessage().contains("cannot exceed 50%"));
		}

		@Test
		@DisplayName("discount validation allows high discount for expensive items")
		void discountValidation_highPriceHighDiscount_passes() {
			Entity orderItem = entities.entity(OrderItem.TYPE)
							.with(OrderItem.ID, 1)
							.with(OrderItem.ORDER_ID, 1)
							.with(OrderItem.PRODUCT_ID, 1)
							.with(OrderItem.QUANTITY, 1)
							.with(OrderItem.UNIT_PRICE, new BigDecimal("200")) // Over $100
							.with(OrderItem.DISCOUNT, new BigDecimal("75")) // High discount OK
							.build();

			TestDomain.OrderItemValidator validator = new TestDomain.OrderItemValidator();
			assertDoesNotThrow(() -> validator.validate(orderItem, INSERT));
		}
	}

	@Nested
	@DisplayName("Conditional Validation")
	class ConditionalValidationTest {

		@Test
		@DisplayName("food products require expiry date")
		void foodProductValidation_missingExpiryDate_throwsException() {
			// First create a valid entity with non-FOOD category
			Entity product = entities.entity(Product.TYPE)
							.with(Product.ID, 1)
							.with(Product.NAME, "Test Food")
							.with(Product.CODE, "FOOD-001")
							.with(Product.PRICE, new BigDecimal("10"))
							.with(Product.STOCK_QUANTITY, 100)
							.with(Product.CATEGORY, "OTHER")
							.with(Product.ACTIVE, true)
							.build();

			TestDomain.ProductValidator validator = new TestDomain.ProductValidator();
			assertDoesNotThrow(() -> validator.validate(product, INSERT));

			// Now change to FOOD category without expiry date and test validation
			product.set(Product.CATEGORY, "FOOD");
			AttributeValidationException exception = assertThrows(AttributeValidationException.class,
							() -> validator.validate(product, Product.EXPIRY_DATE, UPDATE));
			assertEquals(Product.EXPIRY_DATE, exception.attribute());
			assertTrue(exception.getMessage().contains("Food products must have an expiry date"));
		}

		@Test
		@DisplayName("non-food products can omit expiry date")
		void nonFoodProductValidation_noExpiryDate_passes() {
			Entity product = entities.entity(Product.TYPE)
							.with(Product.ID, 1)
							.with(Product.NAME, "Test Electronics")
							.with(Product.CODE, "ELEC-001")
							.with(Product.PRICE, new BigDecimal("100"))
							.with(Product.STOCK_QUANTITY, 50)
							.with(Product.CATEGORY, "ELECTRONICS")
							// No expiry date is OK
							.with(Product.ACTIVE, true)
							.build();

			TestDomain.ProductValidator validator = new TestDomain.ProductValidator();
			assertDoesNotThrow(() -> validator.validate(product, INSERT));
		}
	}

	@Nested
	@DisplayName("State Transition Validation")
	class StateTransitionValidationTest {

		@Test
		@DisplayName("delivered orders can only be cancelled")
		void orderStatusValidation_invalidTransition_throwsException() {
			Entity order = entities.entity(Order.TYPE)
							.with(Order.ID, 1)
							.with(Order.CUSTOMER_ID, 1)
							.with(Order.ORDER_DATE, LocalDateTime.now())
							.with(Order.STATUS, "DELIVERED")
							.with(Order.TOTAL, new BigDecimal("100"))
							.build();

			// Save to establish original state
			order.save();

			// Try to change to PROCESSING
			order.set(Order.STATUS, "PROCESSING");

			TestDomain.OrderValidator validator = new TestDomain.OrderValidator();
			EntityValidationException exception = assertThrows(EntityValidationException.class,
							() -> validator.validate(order, UPDATE));
			assertEquals(Order.STATUS, exception.exceptions().iterator().next().attribute());
			assertTrue(exception.getMessage().contains("Delivered orders can only be cancelled"));
		}

		@Test
		@DisplayName("cancelled orders cannot be modified")
		void cancelledOrderValidation_anyChange_throwsException() {
			Entity order = entities.entity(Order.TYPE)
							.with(Order.ID, 1)
							.with(Order.CUSTOMER_ID, 1)
							.with(Order.ORDER_DATE, LocalDateTime.now())
							.with(Order.STATUS, "CANCELLED")
							.with(Order.TOTAL, new BigDecimal("100"))
							.build();

			// Save to establish original state
			order.save();

			// Try to change to any other status
			order.set(Order.STATUS, "PENDING");

			TestDomain.OrderValidator validator = new TestDomain.OrderValidator();
			EntityValidationException exception = assertThrows(EntityValidationException.class,
							() -> validator.validate(order, UPDATE));
			assertEquals(Order.STATUS, exception.exceptions().iterator().next().attribute());
			assertTrue(exception.getMessage().contains("Cancelled orders cannot be modified"));
		}

		@Test
		@DisplayName("valid state transitions are allowed")
		void orderStatusValidation_validTransitions_pass() {
			Entity order = entities.entity(Order.TYPE)
							.with(Order.ID, 1)
							.with(Order.CUSTOMER_ID, 1)
							.with(Order.ORDER_DATE, LocalDateTime.now())
							.with(Order.STATUS, "PENDING")
							.with(Order.TOTAL, new BigDecimal("100"))
							.build();

			TestDomain.OrderValidator validator = new TestDomain.OrderValidator();

			// PENDING -> PROCESSING
			order.save();
			order.set(Order.STATUS, "PROCESSING");
			assertDoesNotThrow(() -> validator.validate(order, UPDATE));

			// PROCESSING -> SHIPPED
			order.save();
			order.set(Order.STATUS, "SHIPPED");
			assertDoesNotThrow(() -> validator.validate(order, UPDATE));

			// SHIPPED -> DELIVERED
			order.save();
			order.set(Order.STATUS, "DELIVERED");
			assertDoesNotThrow(() -> validator.validate(order, UPDATE));

			// DELIVERED -> CANCELLED
			order.save();
			order.set(Order.STATUS, "CANCELLED");
			assertDoesNotThrow(() -> validator.validate(order, UPDATE));
		}
	}

	@Nested
	@DisplayName("Validation Performance")
	class ValidationPerformanceTest {

		@Test
		@DisplayName("validation is not called for unmodified entities")
		void validation_unmodifiedEntity_notCalled() {
			AtomicInteger validationCount = new AtomicInteger(0);

			class CountingValidator implements EntityValidator {
				@Override
				public void validate(Entity entity, Attribute<?> attribute, Operation operation) throws AttributeValidationException {
					validationCount.incrementAndGet();
					EntityValidator.super.validate(entity, attribute, operation);
				}
			}

			Entity customer = entities.entity(Customer.TYPE)
							.with(Customer.ID, 1)
							.with(Customer.NAME, "Test")
							.with(Customer.EMAIL, "test@example.com")
							.with(Customer.CREDIT_LIMIT, new BigDecimal("1000"))
							.with(Customer.STATUS, "ACTIVE")
							.with(Customer.COUNTRY_CODE, "US")
							.with(Customer.LOYALTY_POINTS, 0)
							.build();

			// Simulate existing entity
			customer.save();
			customer.set(Customer.ID, 1); // Primary key indicates existing

			CountingValidator validator = new CountingValidator();
			assertDoesNotThrow(() -> validator.validate(customer, UPDATE));
			assertEquals(0, validationCount.get()); // No validation for unmodified
		}

		@Test
		@DisplayName("strict validation validates all values")
		void strictValidation_validatesAllValues() {
			AtomicInteger validationCount = new AtomicInteger(0);

			class CountingValidator implements EntityValidator {

				@Override
				public void validate(Entity entity, Attribute<?> attribute, Operation operation) throws AttributeValidationException {
					validationCount.incrementAndGet();
					EntityValidator.super.validate(entity, attribute, operation);
				}

				@Override
				public boolean strict() {
					return true;
				}
			}

			Entity customer = entities.entity(Customer.TYPE)
							.with(Customer.ID, 1)
							.with(Customer.NAME, "Test")
							.with(Customer.EMAIL, "test@example.com")
							.with(Customer.CREDIT_LIMIT, new BigDecimal("1000"))
							.with(Customer.STATUS, "ACTIVE")
							.with(Customer.COUNTRY_CODE, "US")
							.with(Customer.LOYALTY_POINTS, 0)
							.build();

			// Simulate existing entity
			customer.save();
			customer.set(Customer.ID, 1);

			CountingValidator validator = new CountingValidator();
			assertDoesNotThrow(() -> validator.validate(customer, UPDATE));
			assertTrue(validationCount.get() > 0); // Validates even unmodified
		}
	}

	@Nested
	@DisplayName("Null Value Handling")
	class NullValueHandlingTest {

		@ParameterizedTest
		@NullSource
		@DisplayName("optional fields accept null values")
		void optionalFields_nullValues_pass(String nullValue) {
			Entity customer = entities.entity(Customer.TYPE)
							.with(Customer.ID, 1)
							.with(Customer.NAME, "Test")
							.with(Customer.EMAIL, "test@example.com")
							.with(Customer.PHONE, nullValue) // Optional
							.with(Customer.BIRTH_DATE, null) // Optional
							.with(Customer.CREDIT_LIMIT, new BigDecimal("1000"))
							.with(Customer.LOYALTY_POINTS, 0)
							.with(Customer.STATUS, "ACTIVE")
							.with(Customer.COUNTRY_CODE, "US")
							.build();

			EntityValidator validator = new EntityValidator() {};
			assertDoesNotThrow(() -> validator.validate(customer, INSERT));
		}

		@Test
		@DisplayName("nullable false rejects null values")
		void nullableFalse_nullValue_throwsException() {
			// First create a valid entity
			Entity customer = entities.entity(Customer.TYPE)
							.with(Customer.ID, 1)
							.with(Customer.NAME, "Test Customer")
							.with(Customer.EMAIL, "test@example.com")
							.with(Customer.CREDIT_LIMIT, new BigDecimal("1000"))
							.with(Customer.LOYALTY_POINTS, 0)
							.with(Customer.STATUS, "ACTIVE")
							.with(Customer.COUNTRY_CODE, "US")
							.build();

			EntityValidator validator = new EntityValidator() {};
			assertDoesNotThrow(() -> validator.validate(customer, INSERT));

			// Now modify to violate null constraint and test validation
			customer.set(Customer.NAME, null); // Required field
			EntityValidationException exception = assertThrows(EntityValidationException.class,
							() -> validator.validate(customer, UPDATE));
			assertEquals(Customer.NAME, exception.exceptions().iterator().next().attribute());
			assertEquals(NullValueException.class, exception.exceptions().iterator().next().getClass());
		}

		@Test
		@DisplayName("a required column given a value on insert, by a generator or the database, may be null until then")
		void requiredColumnGivenAValueOnInsert_nullValue_passesWhenInserting() {
			EntityValidator validator = new EntityValidator() {};
			Entity ticket = entities.entity(Ticket.TYPE)
							.with(Ticket.NAME, "Ticket")
							.build();
			assertDoesNotThrow(() -> validator.validate(ticket, INSERT));

			ticket.set(Ticket.NAME, null);
			EntityValidationException exception = assertThrows(EntityValidationException.class,
							() -> validator.validate(ticket, INSERT));
			assertEquals(1, exception.exceptions().size());
			assertEquals(Ticket.NAME, exception.exceptions().iterator().next().attribute());
			assertEquals(NullValueException.class, exception.exceptions().iterator().next().getClass());

			// required as any other once the row exists
			ticket.set(Ticket.ID, 1);
			ticket.save();
			assertThrows(NullValueException.class, () -> validator.validate(ticket, Ticket.NUMBER, UPDATE));
			assertThrows(NullValueException.class, () -> validator.validate(ticket, Ticket.CODE, UPDATE));
		}

		@Test
		@DisplayName("a required is required when inserting, no one else giving it a value")
		void requiredProperty_nullValue_throwsWhenInserting() {
			EntityValidator validator = new EntityValidator() {};
			Entity draft = entities.entity(Draft.TYPE).build();
			draft.set(Draft.CODE, "A1");
			assertFalse(draft.exists());
			assertThrows(NullValueException.class, () -> validator.validate(draft, Draft.NOTE, INSERT));
			draft.set(Draft.NOTE, "note");
			assertDoesNotThrow(() -> validator.validate(draft, INSERT));
		}

		@Test
		@DisplayName("all values are validated for an insert, and the modified ones for an update, whether the entity exists or not")
		void operation_decidesWhatIsValidated() {
			EntityValidator validator = new EntityValidator() {};
			Entity existing = entities.entity(Ticket.TYPE)
							.with(Ticket.ID, 1)
							.build();
			assertTrue(existing.exists());
			Entity versioned = entities.entity(Versioned.TYPE).build();
			assertFalse(versioned.exists());
			// without a name, and without a code
			assertFalse(validator.valid(existing, INSERT));
			assertTrue(validator.valid(existing, UPDATE));
			assertFalse(validator.valid(versioned, INSERT));
			assertTrue(validator.valid(versioned, UPDATE));

			existing.set(Ticket.NAME, "Ticket");
			assertTrue(validator.valid(existing, INSERT));
			existing.set(Ticket.NAME, null);
			assertFalse(validator.valid(existing, UPDATE));
		}

		@Test
		@DisplayName("a required column with a default may be null when inserting, whatever the exists predicate says")
		void requiredColumnWithDefault_existsPredicate_passesWhenInserting() {
			EntityValidator validator = new EntityValidator() {};
			// The key present from the start, and not existing, having no version
			Entity versioned = entities.entity(Versioned.TYPE)
							.with(Versioned.CODE, "A1")
							.build();
			assertFalse(versioned.exists());
			assertDoesNotThrow(() -> validator.validate(versioned, INSERT));

			// required once it exists
			versioned.set(Versioned.VERSION, 1);
			versioned.save();
			assertTrue(versioned.exists());
			assertThrows(NullValueException.class, () -> validator.validate(versioned, Versioned.CREATED, UPDATE));
			assertDoesNotThrow(() -> validator.validate(versioned, INSERT));
		}

		@Test
		@DisplayName("a row copied with its key set to null is being inserted, having no row to update")
		void requiredColumnGivenAValueOnInsert_keySetToNull_passesWhenInserting() {
			EntityValidator validator = new EntityValidator() {};
			Entity ticket = entities.entity(Ticket.TYPE)
							.with(Ticket.ID, 1)
							.with(Ticket.NUMBER, "1")
							.with(Ticket.CODE, "code")
							.with(Ticket.NAME, "Ticket")
							.build();
			assertTrue(ticket.exists());
			Entity copy = ticket.copy().mutable();
			copy.set(Ticket.ID, null);
			copy.set(Ticket.NUMBER, null);
			copy.set(Ticket.CODE, null);
			// exists still, by its original key
			assertTrue(copy.exists());
			assertDoesNotThrow(() -> validator.validate(copy, INSERT));
			copy.set(Ticket.NAME, null);
			assertThrows(NullValueException.class, () -> validator.validate(copy, Ticket.NAME, INSERT));
		}

		@Test
		@DisplayName("a required item column given a value on insert by the database may be null until then")
		void requiredItemColumnWithDefault_nullValue_passesWhenInserting() {
			EntityValidator validator = new EntityValidator() {};
			Entity draft = entities.entity(Draft.TYPE).build();
			draft.set(Draft.CODE, "A1");
			assertDoesNotThrow(() -> validator.validate(draft, Draft.STATUS, INSERT));
			// a value which is no item is still invalid, the message naming the attribute, set() refusing such a value
			Map<Attribute<?>, Object> values = new HashMap<>();
			values.put(Draft.STATUS, "X");
			Entity invalid = entities.definition(Draft.TYPE).entity(values);
			InvalidItemException exception = assertThrows(InvalidItemException.class, () -> validator.validate(invalid, Draft.STATUS, INSERT));
			assertTrue(exception.getMessage().startsWith(entities.definition(Draft.TYPE).attributes().definition(Draft.STATUS).caption()));

			// required as any other once the row exists, and not as an invalid item
			draft.save();
			assertTrue(draft.exists());
			assertThrows(NullValueException.class, () -> validator.validate(draft, Draft.STATUS, UPDATE));
		}

		@Test
		@DisplayName("an item column is nullable when the validator says so")
		void itemColumn_nullableByValidator_passes() {
			EntityValidator validator = new EntityValidator() {
				@Override
				public boolean nullable(Entity entity, Attribute<?> attribute) {
					return attribute.equals(Draft.STATUS) || EntityValidator.super.nullable(entity, attribute);
				}
			};
			Entity draft = entities.entity(Draft.TYPE)
							.with(Draft.CODE, "A1")
							.with(Draft.STATUS, "A")
							.build();
			assertTrue(draft.exists());
			draft.set(Draft.STATUS, null);
			assertDoesNotThrow(() -> validator.validate(draft, Draft.STATUS, UPDATE));
		}

		@Test
		@DisplayName("a foreign key on read-only columns is not validated, as the columns are not")
		void foreignKeyOnReadOnlyColumns_notValidated() {
			EntityValidator validator = new EntityValidator() {};
			Entity draft = entities.entity(Draft.TYPE).build();
			for (Operation operation : Operation.values()) {
				assertFalse(validator.validated(draft, Draft.OWNER_ID, operation));
				assertFalse(validator.validated(draft, Draft.OWNER_FK, operation));
			}
			draft.set(Draft.CODE, "A1");
			draft.set(Draft.NOTE, "note");
			assertDoesNotThrow(() -> validator.validate(draft, INSERT));
		}
	}

	@Nested
	@DisplayName("Complex Validation Scenarios")
	class ComplexValidationScenariosTest {

		@Test
		@DisplayName("multiple validation errors on different attributes")
		void multipleValidationErrors_differentAttributes() {
			// Create entity with multiple invalid values using entity(Map) to bypass immediate validation
			Map<Attribute<?>, Object> values = new HashMap<>();
			values.put(Customer.NAME, Text.leftPad("", 101, 'A')); // Too long
			values.put(Customer.EMAIL, "invalid-email"); // Invalid format
			values.put(Customer.CREDIT_LIMIT, new BigDecimal("-1000")); // Negative
			values.put(Customer.STATUS, "INVALID"); // Invalid item
			values.put(Customer.COUNTRY_CODE, "usa"); // Lowercase

			Entity customer = entities.definition(Customer.TYPE).entity(values);
			TestDomain.CustomerValidator validator = new TestDomain.CustomerValidator();

			// Will throw on first validation error encountered
			// Test the email validation which should fail due to invalid format
			assertThrows(AttributeValidationException.class,
							() -> validator.validate(customer, Customer.EMAIL, INSERT));
			try {
				validator.validate(customer, INSERT);
				fail();
			}
			catch (EntityValidationException e) {
				assertEquals(7, e.exceptions().size());
				assertTrue(e.exceptions().stream()
								.anyMatch(InvalidItemException.class::isInstance));
				assertTrue(e.exceptions().stream()
								.anyMatch(NullValueException.class::isInstance));
			}
		}

		@Test
		@DisplayName("validation with derived attributes")
		void derivedAttributeValidation_worksCorrectly() {
			Entity customer = entities.entity(Customer.TYPE)
							.with(Customer.ID, 1)
							.with(Customer.NAME, "Test")
							.with(Customer.EMAIL, "test@example.com")
							.with(Customer.BIRTH_DATE, LocalDate.now().minusYears(25))
							.with(Customer.CREDIT_LIMIT, new BigDecimal("1000"))
							.with(Customer.STATUS, "ACTIVE")
							.with(Customer.COUNTRY_CODE, "US")
							.with(Customer.LOYALTY_POINTS, 0)
							.build();

			// Age is derived from birth date
			assertEquals(25, customer.get(Customer.AGE));

			// Validation should pass
			TestDomain.CustomerValidator validator = new TestDomain.CustomerValidator();
			assertDoesNotThrow(() -> validator.validate(customer, INSERT));
		}

		@Test
		@DisplayName("complex business rule validation")
		void complexBusinessRule_validation() {
			// Create a product with low price
			Entity product = entities.entity(Product.TYPE)
							.with(Product.ID, 1)
							.with(Product.NAME, "Cheap Product")
							.with(Product.CODE, "CHEAP-001")
							.with(Product.PRICE, new BigDecimal("50")) // Under $100
							.with(Product.STOCK_QUANTITY, 100)
							.with(Product.CATEGORY, "OTHER")
							.with(Product.ACTIVE, true)
							.build();

			// Try to apply high discount
			Entity orderItem = entities.entity(OrderItem.TYPE)
							.with(OrderItem.ID, 1)
							.with(OrderItem.ORDER_ID, 1)
							.with(OrderItem.PRODUCT_FK, product)
							.with(OrderItem.QUANTITY, 1)
							.with(OrderItem.UNIT_PRICE, new BigDecimal("50"))
							.with(OrderItem.DISCOUNT, new BigDecimal("60")) // Over 50% for cheap item
							.build();

			TestDomain.OrderItemValidator validator = new TestDomain.OrderItemValidator();
			AttributeValidationException exception = assertThrows(AttributeValidationException.class,
							() -> validator.validate(orderItem, OrderItem.DISCOUNT, INSERT));
			assertTrue(exception.getMessage().contains("cannot exceed 50%"));

			// Now with expensive product
			product.set(Product.PRICE, new BigDecimal("200"));
			orderItem.set(OrderItem.UNIT_PRICE, new BigDecimal("200"));

			// Same high discount now allowed
			assertDoesNotThrow(() -> validator.validate(orderItem, OrderItem.DISCOUNT, UPDATE));
		}
	}

	@Test
	void validationException() {
		assertThrows(IllegalArgumentException.class, () -> new EntityValidationException(asList(
						new AttributeValidationException(OrderItem.DISCOUNT, null, "test"),
						new AttributeValidationException(Order.STATUS, null, "test")
		)));
	}
}