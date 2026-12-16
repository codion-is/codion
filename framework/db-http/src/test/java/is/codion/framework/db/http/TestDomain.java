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
 * Copyright (c) 2009 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.db.http;

import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.domain.DomainModel;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.Property;
import is.codion.framework.domain.operation.FunctionType;
import is.codion.framework.domain.operation.ProcedureType;
import is.codion.framework.domain.report.AbstractReport;
import is.codion.framework.domain.report.ReportType;

import java.io.Serializable;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static is.codion.common.utilities.item.Item.item;
import static is.codion.framework.domain.entity.OrderBy.ascending;
import static is.codion.framework.domain.entity.attribute.Column.Generator.sequence;
import static java.util.Arrays.asList;

public final class TestDomain extends DomainModel {

	static final DomainType DOMAIN = DomainType.domainType(TestDomain.class);

	public static final ReportType<String, String> REPORT = ReportType.reportType("report");
	//a report producing bytes, a PDF for one, the case exporting a report to bytes serves, over JSON
	public static final ReportType<String, byte[]> BYTE_ARRAY_REPORT = ReportType.reportType("byteArrayReport");
	public static final ReportType<String, byte[]> UNREGISTERED_RETURN_REPORT = ReportType.reportType("unregisteredReturnReport");

	public TestDomain() {
		super(DOMAIN);
		department();
		employee();
		operations();
		add(new Locations());
		add(REPORT, new AbstractReport<Object, String, String>("report.path", false) {
			@Override
			public String fill(Connection connection, String parameters) {
				return "result";
			}

			@Override
			public Object load() {
				return null;
			}
		});
		add(BYTE_ARRAY_REPORT, byteArrayReport("byteArray.path"));
		add(UNREGISTERED_RETURN_REPORT, byteArrayReport("unregisteredReturn.path"));
	}

	private static AbstractReport<Object, String, byte[]> byteArrayReport(String path) {
		return new AbstractReport<Object, String, byte[]>(path, false) {
			@Override
			public byte[] fill(Connection connection, String parameters) {
				return new byte[] {'%', 'P', 'D', 'F'};
			}

			@Override
			public Object load() {
				return null;
			}
		};
	}

	public interface Department {
		EntityType TYPE = DOMAIN.entityType("employees.department");

		Column<Long> ID = TYPE.longColumn("deptno");
		Column<String> NAME = TYPE.stringColumn("dname");
		Column<String> LOCATION = TYPE.stringColumn("loc");
	}

	void department() {
		add(Department.TYPE.as()
						.attributes(
										Department.ID.as()
														.primaryKey()
														.caption(Department.ID.name())
														.updatable(true)
														.nullable(false),
										Department.NAME.as()
														.column()
														.caption(Department.NAME.name())
														.searchable(true)
														.maximumLength(14)
														.nullable(false),
										Department.LOCATION.as()
														.column()
														.caption(Department.LOCATION.name())
														.maximumLength(13))
						.smallDataset(true)
						.orderBy(ascending(Department.NAME))
						.formatter(Department.NAME)
						.caption("Department")
						.build());
	}

	public interface Employee {
		EntityType TYPE = DOMAIN.entityType("employees.employee");

		Column<Integer> ID = TYPE.integerColumn("empno");
		Column<String> NAME = TYPE.stringColumn("ename");
		Column<String> JOB = TYPE.stringColumn("job");
		Column<Integer> MGR = TYPE.integerColumn("mgr");
		Column<LocalDate> HIREDATE = TYPE.localDateColumn("hiredate");
		Column<Double> SALARY = TYPE.doubleColumn("sal");
		Column<Double> COMMISSION = TYPE.doubleColumn("comm");
		Column<Long> DEPARTMENT = TYPE.longColumn("deptno");
		Property<String> DEPARTMENT_LOCATION = TYPE.stringProperty("location");
		Column<byte[]> DATA = TYPE.byteArrayColumn("data");

		ForeignKey DEPARTMENT_FK = TYPE.foreignKey("dept_fk", DEPARTMENT, Department.ID);
		ForeignKey MGR_FK = TYPE.foreignKey("mgr_fk", MGR, ID);
	}

	void employee() {
		add(Employee.TYPE.as()
						.attributes(
										Employee.ID.as()
														.primaryKey()
														.generator(sequence("employees.employee_seq"))
														.caption(Employee.ID.name()),
										Employee.NAME.as()
														.column()
														.caption(Employee.NAME.name())
														.searchable(true)
														.maximumLength(10)
														.nullable(false),
										Employee.DEPARTMENT.as()
														.column()
														.nullable(false),
										Employee.DEPARTMENT_FK.as()
														.foreignKey()
														.caption(Employee.DEPARTMENT_FK.name()),
										Employee.JOB.as()
														.column()
														.items(asList(item("ANALYST"), item("CLERK"), item("MANAGER"), item("PRESIDENT"), item("SALESMAN")))
														.caption(Employee.JOB.name())
														.searchable(true),
										Employee.SALARY.as()
														.column()
														.caption(Employee.SALARY.name())
														.nullable(false)
														.range(1000, 10000)
														.fractionDigits(2),
										Employee.COMMISSION.as()
														.column()
														.caption(Employee.COMMISSION.name())
														.range(100, 2000)
														.fractionDigits(2),
										Employee.MGR.as()
														.column(),
										Employee.MGR_FK.as()
														.foreignKey()
														.caption(Employee.MGR_FK.name()),
										Employee.HIREDATE.as()
														.column()
														.caption(Employee.HIREDATE.name())
														.nullable(false),
										Employee.DEPARTMENT_LOCATION.as()
														.denormalized()
														.from(Employee.DEPARTMENT_FK)
														.using(Department.LOCATION)
														.caption(Department.LOCATION.name()),
										Employee.DATA.as()
														.column()
														.caption("Data"))
						.formatter(Employee.NAME)
						.orderBy(ascending(Employee.DEPARTMENT, Employee.NAME))
						.caption("Employee")
						.build());
	}

	//Serializable for the sake of the serial connection, the json one has no such requirement
	public record Dto(String name, int number) implements Serializable {}

	public static final FunctionType<EntityConnection, List<String>, List<Integer>> FUNCTION = FunctionType.functionType("functionId");
	public static final ProcedureType<EntityConnection, List<String>> PROCEDURE = ProcedureType.procedureType("procedureId");
	public static final FunctionType<EntityConnection, Long, Entity> ENTITY_FUNCTION = FunctionType.functionType("entityFunction");
	public static final FunctionType<EntityConnection, Void, List<Entity>> ENTITIES_FUNCTION = FunctionType.functionType("entitiesFunction");
	public static final FunctionType<EntityConnection, List<Dto>, List<Dto>> DTO_FUNCTION = FunctionType.functionType("dtoFunction");
	public static final FunctionType<EntityConnection, Integer, Integer> INTEGER_FUNCTION = FunctionType.functionType("integerFunction");
	public static final FunctionType<EntityConnection, LocalDate, LocalDate> DATE_FUNCTION = FunctionType.functionType("dateFunction");
	public static final FunctionType<EntityConnection, Void, Entity> NULL_FUNCTION = FunctionType.functionType("nullFunction");
	public static final FunctionType<EntityConnection, Void, Integer> UNREGISTERED_RETURN_FUNCTION = FunctionType.functionType("unregisteredReturnFunction");
	public static final FunctionType<EntityConnection, String, Integer> UNREGISTERED_PARAMETER_FUNCTION = FunctionType.functionType("unregisteredParameterFunction");
	//the given number of strings, a thousand characters each, a response as large as asked
	public static final FunctionType<EntityConnection, Integer, List<String>> STRINGS_FUNCTION = FunctionType.functionType("stringsFunction");
	//a string of the given length, then a value which neither the json nor the serial connection serializes
	public static final FunctionType<EntityConnection, Integer, List<Object>> UNSERIALIZABLE_FUNCTION = FunctionType.functionType("unserializableFunction");

	//not Serializable, and without properties, which json refuses
	public static final class Unserializable {}

	void operations() {
		add(PROCEDURE, (connection, parameter) -> {});
		add(FUNCTION, (connection, parameter) -> asList(1, 2, 3));
		add(ENTITY_FUNCTION, (connection, deptNo) -> connection.selectSingle(Department.ID.equalTo(deptNo)));
		add(ENTITIES_FUNCTION, (connection, parameter) -> connection.select(Select.all(Department.TYPE).build()));
		add(DTO_FUNCTION, (connection, parameter) -> parameter);
		add(INTEGER_FUNCTION, (connection, parameter) -> parameter + 1);
		add(DATE_FUNCTION, (connection, parameter) -> parameter.plusDays(1));
		add(NULL_FUNCTION, (connection, parameter) -> null);
		add(UNREGISTERED_RETURN_FUNCTION, (connection, parameter) -> 42);
		add(UNREGISTERED_PARAMETER_FUNCTION, (connection, parameter) -> 42);
		add(STRINGS_FUNCTION, (connection, count) -> strings(count));
		add(UNSERIALIZABLE_FUNCTION, (connection, length) -> asList("x".repeat(length), new Unserializable()));
	}

	public static List<String> strings(int count) {
		List<String> strings = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			strings.add(String.valueOf(i).repeat(1_000).substring(0, 1_000));
		}

		return strings;
	}

	/**
	 * A domain composed into this one, its entity type of a domain other than the one a client connects with
	 */
	public static final class Locations extends DomainModel {

		static final DomainType DOMAIN = DomainType.domainType(Locations.class);

		public interface Location {
			EntityType TYPE = DOMAIN.entityType("locations.location");

			Column<Long> ID = TYPE.longColumn("deptno");
			Column<String> NAME = TYPE.stringColumn("loc");
		}

		Locations() {
			super(DOMAIN);
			add(Location.TYPE.as()
							.attributes(
											Location.ID.as()
															.primaryKey(),
											Location.NAME.as()
															.column()
															.maximumLength(13))
							.table("employees.department")
							.build());
		}
	}
}
