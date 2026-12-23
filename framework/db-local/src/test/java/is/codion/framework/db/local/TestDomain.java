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
package is.codion.framework.db.local;

import is.codion.common.db.database.Database;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.domain.DomainModel;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.Column.Generator;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.Property;
import is.codion.framework.domain.entity.condition.ConditionType;
import is.codion.framework.domain.entity.query.EntitySelectQuery;
import is.codion.framework.domain.operation.FunctionType;
import is.codion.framework.domain.operation.ProcedureType;
import is.codion.framework.domain.report.AbstractReport;
import is.codion.framework.domain.report.Report;
import is.codion.framework.domain.report.ReportType;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static is.codion.common.utilities.item.Item.item;
import static is.codion.framework.domain.entity.attribute.Column.Generator.*;
import static java.util.Arrays.asList;

public final class TestDomain extends DomainModel {

	static final DomainType DOMAIN = DomainType.domainType(TestDomain.class);

	public static final ReportType<Map<String, Object>, String> REPORT = ReportType.reportType("report");

	public static final ProcedureType<EntityConnection, Object> PROCEDURE_ID = ProcedureType.procedureType("procedureId");
	public static final FunctionType<EntityConnection, Object, List<Object>> FUNCTION_ID = FunctionType.functionType("functionId");
	public static final FunctionType<EntityConnection, Object, Object> FUNCTION_LEAK_TRANSACTION = FunctionType.functionType("functionLeakTransaction");

	public TestDomain() {
		super(DOMAIN);
		department();
		employee();
		departmentFk();
		employeeFk();
		employeeNoDepartment();
		uuidTestDefaultValue();
		instantTest();
		preservingUuidTestDefaultValue();
		defaultingValue();
		preservingDefaultingValue();
		uuidTestNoDefaultValue();
		operations();
		empnoDeptno();
		job();
		nextSalary();
		noPkEntity();
		Report.REPORT_PATH.set("path/to/reports");
		add(REPORT, new AbstractReport<Object, Map<String, Object>, String>("report.path", false) {
			@Override
			public String fill(Connection connection, Map<String, Object> parameters) {
				return "result";
			}

			@Override
			public Object load() {
				return null;
			}
		});
		query();
		queryColumnsWhereClause();
		queryFromClause();
		queryFromWhereClause();
		queryWhereOrClause();
		master();
		detail();
		masterFk();
		detailFk();
		quoted();
		quotedQuery();
		employeeNonOpt();
		nullConverter();
		generatorTestWithPk();
		generatorTestWithoutPk();
		generatorNonPk();
		noPkIdentical();
		mixedGenerated();
		partialGeneratedPk();
		partialReference();
		employeeReferences();
		preservingIdentity();
		preservingSequence();
		queryWithCte();
		queryWithRecursiveCte();
		queryWithMultipleCtes();
		queryReference();
		employeeTitle();
	}

	public interface EmployeeTitle {
		EntityType TYPE = DOMAIN.entityType("employees.employee_title");

		Column<Integer> ID = TYPE.integerColumn("empno");
		Column<Title> JOB = TYPE.column("job", Title.class);

		enum Title {
			ANALYST, CLERK, MANAGER, PRESIDENT, SALESMAN
		}
	}

	// The employee's job as an enum, held by the name of its constant, without a converter
	private void employeeTitle() {
		add(EmployeeTitle.TYPE.as()
						.attributes(
										EmployeeTitle.ID.as()
														.primaryKey(),
										EmployeeTitle.JOB.as()
														.column())
						.table("employees.employee")
						.build());
	}

	public interface Department {
		EntityType TYPE = DOMAIN.entityType("employees.department");

		Column<Integer> DEPTNO = TYPE.integerColumn("deptno");
		Column<String> DNAME = TYPE.stringColumn("dname");
		Column<String> LOC = TYPE.stringColumn("loc");
		Property<Boolean> ACTIVE = TYPE.booleanProperty("active");
		Property<byte[]> DATA = TYPE.byteArrayProperty("data");

		ConditionType DEPARTMENT_CONDITION_TYPE = TYPE.conditionType("condition");
		ConditionType DEPARTMENT_CONDITION_SALES_TYPE = TYPE.conditionType("conditionSalesId");
		ConditionType DEPARTMENT_CONDITION_INVALID_COLUMN_TYPE = TYPE.conditionType("conditionInvalidColumnId");
	}

	void department() {
		add(Department.TYPE.as()
						.attributes(
										Department.DEPTNO.as()
														.primaryKey()
														.caption(Department.DEPTNO.name())
														.updatable(true)
														.nullable(false),
										Department.DNAME.as()
														.column()
														.caption(Department.DNAME.name())
														.searchable(true)
														.maximumLength(14)
														.nullable(false),
										Department.LOC.as()
														.column()
														.caption(Department.LOC.name())
														.maximumLength(13),
										Department.ACTIVE.as()
														.property(),
										Department.DATA.as()
														.property())
						.smallDataset(true)
						.formatter(Department.DNAME)
						.condition(Department.DEPARTMENT_CONDITION_TYPE, (attributes, values) -> {
							StringBuilder builder = new StringBuilder("deptno in (");
							values.forEach(value -> builder.append("?,"));
							builder.deleteCharAt(builder.length() - 1);

							return builder.append(")").toString();
						})
						.condition(Department.DEPARTMENT_CONDITION_SALES_TYPE, (attributes, values) -> "dname = 'SALES'")
						.condition(Department.DEPARTMENT_CONDITION_INVALID_COLUMN_TYPE, (attributes, values) -> "no_column is null")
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
		Column<OffsetDateTime> HIRETIME = TYPE.offsetDateTimeColumn("hiretime");
		Column<Double> SALARY = TYPE.doubleColumn("sal");
		Column<Double> COMMISSION = TYPE.doubleColumn("comm");
		Column<Integer> DEPARTMENT = TYPE.integerColumn("deptno");
		Property<String> DEPARTMENT_LOCATION = TYPE.stringProperty("location");
		Column<byte[]> DATA_LAZY = TYPE.byteArrayColumn("data_lazy");
		Column<byte[]> DATA_LAZY2 = TYPE.byteArrayColumn("data_lazy2");
		Column<byte[]> DATA = TYPE.byteArrayColumn("data");

		ForeignKey DEPARTMENT_FK = TYPE.foreignKey("dept_fk", DEPARTMENT, Department.DEPTNO);
		ForeignKey MGR_FK = TYPE.foreignKey("mgr_fk", MGR, ID);

		ConditionType NAME_IS_BLAKE_CONDITION = TYPE.conditionType("condition1Id");
		ConditionType MGR_GREATER_THAN_CONDITION = TYPE.conditionType("condition2Id");
		ConditionType DEPARTMENT_10_OR_20_CONDITION = TYPE.conditionType("condition3Id");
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
														.searchable(true).maximumLength(10).nullable(false),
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
														//not really soft, just for testing purposes
														.soft(true)
														.caption(Employee.MGR_FK.name()),
										Employee.HIREDATE.as()
														.column()
														.caption(Employee.HIREDATE.name())
														.nullable(false),
										Employee.HIRETIME.as()
														.column()
														.caption(Employee.HIRETIME.name()),
										Employee.DEPARTMENT_LOCATION.as()
														.denormalized()
														.from(Employee.DEPARTMENT_FK)
														.using(Department.LOC)
														.caption(Department.LOC.name()),
										Employee.DATA_LAZY.as()
														.column()
														.selected(false),
										Employee.DATA_LAZY2.as()
														.column()
														.selected(false),
										Employee.DATA.as()
														.column())
						.formatter(Employee.NAME)
						.condition(Employee.NAME_IS_BLAKE_CONDITION, (attributes, values) -> "ename = 'BLAKE'")
						.condition(Employee.MGR_GREATER_THAN_CONDITION, (attributes, values) -> "mgr > ?")
						.condition(Employee.DEPARTMENT_10_OR_20_CONDITION, (attributes, values) -> "deptno = 10 or deptno = 20")
						.caption("Employee")
						.build());
	}

	public interface DepartmentFk {
		EntityType TYPE = DOMAIN.entityType("employees.departmentfk");

		Column<Integer> DEPTNO = TYPE.integerColumn("deptno");
		Column<String> DNAME = TYPE.stringColumn("dname");
		Column<String> LOC = TYPE.stringColumn("loc");
	}

	void departmentFk() {
		add(DepartmentFk.TYPE.as()
						.attributes(
										DepartmentFk.DEPTNO.as()
														.primaryKey()
														.caption(Department.DEPTNO.name()),
										DepartmentFk.DNAME.as()
														.column()
														.caption(DepartmentFk.DNAME.name()),
										DepartmentFk.LOC.as()
														.column()
														.caption(DepartmentFk.LOC.name()))
						.table("employees.department")
						.formatter(DepartmentFk.DNAME)
						.build());
	}

	public interface EmployeeFk {
		EntityType TYPE = DOMAIN.entityType("employees.employeefk");

		Column<Integer> ID = TYPE.integerColumn("empno");
		Column<String> NAME = TYPE.stringColumn("ename");
		Column<String> JOB = TYPE.stringColumn("job");
		Column<Integer> MGR = TYPE.integerColumn("mgr");
		Column<LocalDate> HIREDATE = TYPE.localDateColumn("hiredate");
		Column<OffsetDateTime> HIRETIME = TYPE.offsetDateTimeColumn("hiretime");
		Column<Double> SALARY = TYPE.doubleColumn("sal");
		Column<Double> COMMISSION = TYPE.doubleColumn("comm");
		Column<Integer> DEPARTMENT = TYPE.integerColumn("deptno");

		ForeignKey DEPARTMENT_FK = TYPE.foreignKey("dept_fk", DEPARTMENT, DepartmentFk.DEPTNO);
		ForeignKey MGR_FK = TYPE.foreignKey("mgr_fk", MGR, ID);
	}

	void employeeFk() {
		add(EmployeeFk.TYPE.as()
						.attributes(
										EmployeeFk.ID.as()
														.primaryKey()
														.generator(sequence("employees.employee_seq"))
														.caption(EmployeeFk.ID.name()),
										EmployeeFk.NAME.as()
														.column()
														.caption(EmployeeFk.NAME.name())
														.nullable(false),
										EmployeeFk.DEPARTMENT.as()
														.column()
														.nullable(false),
										EmployeeFk.DEPARTMENT_FK.as()
														.foreignKey()
														.caption(EmployeeFk.DEPARTMENT_FK.name())
														.include(DepartmentFk.DNAME),
										EmployeeFk.JOB.as()
														.column()
														.caption(EmployeeFk.JOB.name()),
										EmployeeFk.SALARY.as()
														.column()
														.caption(EmployeeFk.SALARY.name())
														.fractionDigits(2),
										EmployeeFk.COMMISSION.as()
														.column()
														.caption(EmployeeFk.COMMISSION.name()),
										EmployeeFk.MGR.as()
														.column(),
										EmployeeFk.MGR_FK.as()
														.foreignKey()
														.soft(true)
														.caption(EmployeeFk.MGR_FK.name())
														.include(EmployeeFk.NAME, EmployeeFk.JOB, EmployeeFk.DEPARTMENT_FK),
										EmployeeFk.HIREDATE.as()
														.column()
														.caption(EmployeeFk.HIREDATE.name())
														.nullable(false),
										EmployeeFk.HIRETIME.as()
														.column()
														.caption(EmployeeFk.HIRETIME.name()))
						.table("employees.employee")
						.formatter(EmployeeFk.NAME)
						.caption("Employee")
						.build());
	}

	public interface UUIDTestDefault {
		EntityType TYPE = DOMAIN.entityType("employees.uuid_test_default");

		Column<UUID> ID = TYPE.column("id", UUID.class);
		Column<String> DATA = TYPE.stringColumn("data");
	}

	private void uuidTestDefaultValue() {
		add(UUIDTestDefault.TYPE.as()
						.attributes(
										UUIDTestDefault.ID.as()
														.primaryKey()
														.caption("Id")
														.generator(defaulting()),
										UUIDTestDefault.DATA.as()
														.column()
														.caption("Data"))
						.build());
	}

	public interface InstantTest {
		EntityType TYPE = DOMAIN.entityType("employees.instant_test");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Instant> TAKEN = TYPE.instantColumn("taken");
	}

	private void instantTest() {
		add(InstantTest.TYPE.as()
						.attributes(
										InstantTest.ID.as()
														.primaryKey(),
										InstantTest.TAKEN.as()
														.column())
						.build());
	}

	// the same table, a key given inserted as it is
	public interface PreservingUUIDTestDefault {
		EntityType TYPE = DOMAIN.entityType("employees.preserving_uuid_test_default");

		Column<UUID> ID = TYPE.column("id", UUID.class);
		Column<String> DATA = TYPE.stringColumn("data");
	}

	private void preservingUuidTestDefaultValue() {
		add(PreservingUUIDTestDefault.TYPE.as()
						.attributes(
										PreservingUUIDTestDefault.ID.as()
														.primaryKey()
														.generator(preserving(defaulting())),
										PreservingUUIDTestDefault.DATA.as()
														.column())
						.table("employees.uuid_test_default")
						.build());
	}

	public interface DefaultingValue {
		EntityType TYPE = DOMAIN.entityType("employees.defaulting_value");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<UUID> UUID = TYPE.column("uuid", java.util.UUID.class);
		Column<String> DATA = TYPE.stringColumn("data");
	}

	private void defaultingValue() {
		add(DefaultingValue.TYPE.as()
						.attributes(
										DefaultingValue.ID.as()
														.primaryKey()
														.generator(identity()),
										DefaultingValue.UUID.as()
														.column()
														.generator(defaulting()),
										DefaultingValue.DATA.as()
														.column())
						.build());
	}

	// the same table, a value given inserted as it is
	public interface PreservingDefaultingValue {
		EntityType TYPE = DOMAIN.entityType("employees.preserving_defaulting_value");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<UUID> UUID = TYPE.column("uuid", java.util.UUID.class);
		Column<String> DATA = TYPE.stringColumn("data");
	}

	private void preservingDefaultingValue() {
		add(PreservingDefaultingValue.TYPE.as()
						.attributes(
										PreservingDefaultingValue.ID.as()
														.primaryKey()
														.generator(identity()),
										PreservingDefaultingValue.UUID.as()
														.column()
														.generator(preserving(defaulting())),
										PreservingDefaultingValue.DATA.as()
														.column())
						.table("employees.defaulting_value")
						.build());
	}

	public interface UUIDTestNoDefault {
		EntityType TYPE = DOMAIN.entityType("employees.uuid_test_no_default");

		Column<UUID> ID = TYPE.column("id", UUID.class);
		Column<String> DATA = TYPE.stringColumn("data");
	}

	private void uuidTestNoDefaultValue() {
		Generator<UUID> uuidGenerator = new Generator<>() {
			@Override
			public void beforeInsert(Entity entity, Column<UUID> column, Database database, Connection connection) {
				entity.set(column, UUID.randomUUID());
			}
		};
		add(UUIDTestNoDefault.TYPE.as()
						.attributes(
										UUIDTestNoDefault.ID.as()
														.primaryKey()
														.generator(uuidGenerator)
														.caption("Id"),
										UUIDTestNoDefault.DATA.as()
														.column()
														.caption("Data"))
						.build());
	}

	private void operations() {
		add(PROCEDURE_ID, (connection, parameter) -> {});
		add(FUNCTION_ID, (connection, parameter) -> null);
		//opens a transaction and returns without closing it, to exercise leaked-transaction detection
		add(FUNCTION_LEAK_TRANSACTION, (connection, parameter) -> {
			connection.startTransaction();
			return null;
		});
	}

	public interface Job {
		EntityType TYPE = DOMAIN.entityType("job");

		Column<String> JOB = TYPE.stringColumn("job");
		Column<Double> MAX_SALARY = TYPE.doubleColumn("max_salary");
		Column<Double> MIN_SALARY = TYPE.doubleColumn("min_salary");
		Column<Double> MAX_COMMISSION = TYPE.doubleColumn("max_commission");
		Column<Double> MIN_COMMISSION = TYPE.doubleColumn("min_commission");
	}

	private void job() {
		add(Job.TYPE.as()
						.attributes(
										Job.JOB.as()
														.primaryKey()
														.groupBy(true),
										Job.MAX_SALARY.as()
														.column()
														.expression("max(sal)")
														.aggregate(true),
										Job.MIN_SALARY.as()
														.column()
														.expression("min(sal)")
														.aggregate(true),
										Job.MAX_COMMISSION.as()
														.column()
														.expression("max(comm)")
														.aggregate(true),
										Job.MIN_COMMISSION.as()
														.column()
														.expression("min(comm)")
														.aggregate(true))
						.table("employees.employee")
						.selectQuery(EntitySelectQuery.builder()
										.having("job <> 'PRESIDENT'")
										.build())
						.build());
	}

	// an aggregate entity which does not group, one row per select, the department only for the condition
	public interface NextSalary {
		EntityType TYPE = DOMAIN.entityType("next_salary");

		Column<Integer> DEPARTMENT = TYPE.integerColumn("deptno");
		Column<Double> SALARY = TYPE.doubleColumn("next_sal");
	}

	private void nextSalary() {
		add(NextSalary.TYPE.as()
						.attributes(
										NextSalary.DEPARTMENT.as()
														.column()
														.selected(false),
										NextSalary.SALARY.as()
														.column()
														.expression("coalesce(max(sal), 0) + 1")
														.aggregate(true))
						.table("employees.employee")
						.readOnly(true)
						.build());
	}

	public interface NoPrimaryKey {
		EntityType TYPE = DOMAIN.entityType("employees.no_pk_table");

		Column<Integer> COL_4 = TYPE.integerColumn("col4");
		Column<String> COL_3 = TYPE.stringColumn("col3");
		Column<String> COL_2 = TYPE.stringColumn("col2");
		Column<Integer> COL_1 = TYPE.integerColumn("col1");
	}

	private void noPkEntity() {
		add(NoPrimaryKey.TYPE.as()
						.attributes(
										NoPrimaryKey.COL_1.as()
														.column(),
										NoPrimaryKey.COL_2.as()
														.column(),
										NoPrimaryKey.COL_3.as()
														.column(),
										NoPrimaryKey.COL_4.as()
														.column())
						.build());
	}

	public interface EmpnoDeptno {
		EntityType TYPE = DOMAIN.entityType("joinedQueryEntityType");

		Column<Integer> DEPTNO = TYPE.integerColumn("deptno");
		Column<String> DEPARTMENT_NAME = TYPE.stringColumn("dname");
		Column<Integer> EMPNO = TYPE.integerColumn("empno");
		Column<String> EMPLOYEE_NAME = TYPE.stringColumn("ename");

		ConditionType CONDITION = EmpnoDeptno.TYPE.conditionType("condition");
	}

	private void empnoDeptno() {
		add(EmpnoDeptno.TYPE.as()
						.attributes(
										EmpnoDeptno.EMPLOYEE_NAME.as()
														.column(),
										EmpnoDeptno.DEPTNO.as()
														.column()
														.expression("d.deptno"),
										EmpnoDeptno.EMPNO.as()
														.primaryKey(),
										EmpnoDeptno.DEPARTMENT_NAME.as()
														.column())
						.selectQuery(EntitySelectQuery.builder()
										.columns("empno as empno, dname, d.deptno as deptno, ename")// different order than attribute definitions
										.from("employees.employee e, employees.department d")
										.where("e.deptno = d.deptno")
										.orderBy("e.deptno, e.ename")
										.build())
						.condition(EmpnoDeptno.CONDITION, (attributes, values) -> "d.deptno = 10")
						.build());
	}

	public interface Query {
		EntityType TYPE = DOMAIN.entityType("query");

		Column<Integer> EMPNO = TYPE.integerColumn("empno");
		Column<String> ENAME = TYPE.stringColumn("ename");
	}

	private void query() {
		add(Query.TYPE.as()
						.attributes(
										Query.EMPNO.as()
														.column(),
										Query.ENAME.as()
														.column())
						.table("employees.employee")
						.orderBy(OrderBy.descending(Query.ENAME))
						.selectTable("employees.employee e")
						.selectQuery(EntitySelectQuery.builder()
										.columns("empno, ename")
										.orderBy("ename")
										.build())
						.build());
	}

	public interface QueryColumnsWhereClause {
		EntityType TYPE = DOMAIN.entityType("query_where");

		Column<Integer> EMPNO = TYPE.integerColumn("empno");
		Column<String> ENAME = TYPE.stringColumn("ename");
	}

	private void queryColumnsWhereClause() {
		add(QueryColumnsWhereClause.TYPE.as()
						.attributes(
										QueryColumnsWhereClause.EMPNO.as()
														.column(),
										QueryColumnsWhereClause.ENAME.as()
														.column())
						.table("employees.employee e")
						.orderBy(OrderBy.descending(QueryColumnsWhereClause.ENAME))
						.selectQuery(EntitySelectQuery.builder()
										.columns("e.empno, e.ename")
										.where("e.deptno > 10")
										.build())
						.build());
	}

	public interface QueryFromClause {
		EntityType TYPE = DOMAIN.entityType("query_from");

		Column<Integer> EMPNO = TYPE.integerColumn("empno");
		Column<String> ENAME = TYPE.stringColumn("ename");
	}

	private void queryFromClause() {
		add(QueryFromClause.TYPE.as()
						.attributes(
										QueryFromClause.EMPNO.as()
														.column(),
										QueryFromClause.ENAME.as()
														.column())
						.orderBy(OrderBy.descending(QueryFromClause.ENAME))
						.selectQuery(EntitySelectQuery.builder()
										.from("employees.employee")
										.orderBy("ename")
										.build())
						.build());
	}

	public interface QueryFromWhereClause {
		EntityType TYPE = DOMAIN.entityType("query_from_where");

		Column<Integer> EMPNO = TYPE.integerColumn("empno");
		Column<String> ENAME = TYPE.stringColumn("ename");
	}

	private void queryFromWhereClause() {
		add(QueryFromWhereClause.TYPE.as()
						.attributes(
										QueryFromWhereClause.EMPNO.as()
														.column(),
										QueryFromWhereClause.ENAME.as()
														.column())
						.orderBy(OrderBy.descending(QueryFromWhereClause.ENAME))
						.selectQuery(EntitySelectQuery.builder()
										.from("employees.employee")
										.where("deptno > 10")
										.orderBy("deptno")
										.build())
						.build());
	}

	// A where clause with an or, which a condition must not join
	public interface QueryWhereOrClause {
		EntityType TYPE = DOMAIN.entityType("query_where_or");

		Column<Integer> EMPNO = TYPE.integerColumn("empno");
		Column<String> ENAME = TYPE.stringColumn("ename");
	}

	private void queryWhereOrClause() {
		add(QueryWhereOrClause.TYPE.as()
						.attributes(
										QueryWhereOrClause.EMPNO.as()
														.primaryKey(),
										QueryWhereOrClause.ENAME.as()
														.column())
						.table("employees.employee")
						.selectQuery(EntitySelectQuery.builder()
										.where("deptno = 10 or deptno = 20")
										.build())
						.build());
	}

	public interface Master {
		EntityType TYPE = DOMAIN.entityType("employees.master");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> DATA = TYPE.stringColumn("data");
	}

	void master() {
		add(Master.TYPE.as()
						.attributes(
										Master.ID.as()
														.primaryKey()
														.generator(identity()),
										Master.DATA.as()
														.column())
						.build());
	}

	public interface Detail {
		EntityType TYPE = DOMAIN.entityType("employees.detail");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> MASTER_1_ID = TYPE.integerColumn("master_1_id");
		Column<Integer> MASTER_2_ID = TYPE.integerColumn("master_2_id");

		ForeignKey MASTER_1_FK = TYPE.foreignKey("master_1_fk", MASTER_1_ID, Master.ID);
		ForeignKey MASTER_2_FK = TYPE.foreignKey("master_2_fk", MASTER_2_ID, Master.ID);
	}

	void detail() {
		add(Detail.TYPE.as()
						.attributes(
										Detail.ID.as()
														.primaryKey()
														.generator(identity()),
										Detail.MASTER_1_ID.as()
														.column(),
										Detail.MASTER_1_FK.as()
														.foreignKey(),
										Detail.MASTER_2_ID.as()
														.column(),
										Detail.MASTER_2_FK.as()
														.foreignKey())
						.build());
	}

	public interface Quoted {
		EntityType TYPE = DOMAIN.entityType("employees.quoted");

		Column<Integer> ID = TYPE.integerColumn("quotedId");
		Column<String> DATA = TYPE.stringColumn("quotedData");
	}

	void quoted() {
		add(Quoted.TYPE.as()
						.attributes(
										Quoted.ID.as()
														.primaryKey()
														.name("\"quotedId\"")
														.generator(identity()),
										Quoted.DATA.as()
														.column()
														.name("\"quotedData\""))
						.table("employees.\"Quoted\"")
						.build());
	}

	public interface QuotedQuery {
		EntityType TYPE = DOMAIN.entityType("employees.quoted_query");

		Column<Integer> ID = TYPE.integerColumn("quotedId");
		Column<String> DATA = TYPE.stringColumn("quotedData");
	}

	void quotedQuery() {
		add(QuotedQuery.TYPE.as()
						.attributes(
										QuotedQuery.ID.as()
														.primaryKey()
														.name("\"quotedId\""),
										QuotedQuery.DATA.as()
														.column()
														.name("\"quotedData\""))
						.table("employees.\"Quoted\"")
						.selectQuery(EntitySelectQuery.builder()
										//columns given, so each one is read by its name
										.columns("\"quotedData\", \"quotedId\"")
										.build())
						.readOnly(true)
						.build());
	}

	public interface MasterFk {
		EntityType TYPE = DOMAIN.entityType("employees.master_fk");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
	}

	void masterFk() {
		add(MasterFk.TYPE.as()
						.attributes(
										MasterFk.ID.as()
														.primaryKey(),
										MasterFk.NAME.as()
														.column())
						.build());
	}

	// Exercises the absolute nature of a specified reference depth of 0: DEPARTMENT_FK is never populated
	// automatically, not even one level down, where MGR_FK's depth of 2 would otherwise apply to it.
	public interface EmployeeNoDepartment {
		EntityType TYPE = DOMAIN.entityType("employees.employee_no_department");

		Column<Integer> ID = TYPE.integerColumn("empno");
		Column<String> NAME = TYPE.stringColumn("ename");
		Column<Integer> MGR = TYPE.integerColumn("mgr");
		Column<Integer> DEPARTMENT = TYPE.integerColumn("deptno");

		// References the DepartmentFk variant, as EmployeeFk does, so this entity does not turn up
		// as a dependency of Department
		ForeignKey DEPARTMENT_FK = TYPE.foreignKey("dept_fk", DEPARTMENT, DepartmentFk.DEPTNO);
		ForeignKey MGR_FK = TYPE.foreignKey("mgr_fk", MGR, ID);
	}

	void employeeNoDepartment() {
		add(EmployeeNoDepartment.TYPE.as()
						.attributes(
										EmployeeNoDepartment.ID.as()
														.primaryKey(),
										EmployeeNoDepartment.NAME.as()
														.column(),
										EmployeeNoDepartment.DEPARTMENT.as()
														.column(),
										EmployeeNoDepartment.DEPARTMENT_FK.as()
														.foreignKey()
														.referenceDepth(0),
										EmployeeNoDepartment.MGR.as()
														.column(),
										EmployeeNoDepartment.MGR_FK.as()
														.foreignKey()
														.soft(true)
														.referenceDepth(2))
						.table("employees.employee")
						.build());
	}

	public interface DetailFk {
		EntityType TYPE = DOMAIN.entityType("employees.detail_fk");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> MASTER_NAME = TYPE.stringColumn("master_name");

		ForeignKey MASTER_FK = TYPE.foreignKey("master_fk", MASTER_NAME, MasterFk.NAME);
	}

	void detailFk() {
		add(DetailFk.TYPE.as()
						.attributes(
										DetailFk.ID.as()
														.primaryKey(),
										DetailFk.MASTER_NAME.as()
														.column(),
										DetailFk.MASTER_FK.as()
														.foreignKey())
						.build());
	}

	public interface EmployeeNonOpt {
		EntityType TYPE = DOMAIN.entityType("empnonopt");

		Column<Integer> ID = TYPE.integerColumn("empno");
		Column<String> NAME = TYPE.stringColumn("ename");
	}

	void employeeNonOpt() {
		add(EmployeeNonOpt.TYPE.as()
						.attributes(
										EmployeeNonOpt.ID.as()
														.primaryKey(),
										EmployeeNonOpt.NAME.as()
														.column())
						.table("employees.employee")
						.optimisticLocking(false)
						.build());
	}

	public interface NullConverter {
		EntityType TYPE = DOMAIN.entityType("null_converter");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
	}

	void nullConverter() {
		class NullColumnConverter implements Column.Converter<String, String> {
			@Override
			public boolean handlesNull() {
				return true;
			}

			@Override
			public String toColumn(String value, Statement statement) throws SQLException {
				if (value == null) {
					return "null";
				}

				return value;
			}

			@Override
			public String fromColumn(String value) throws SQLException {
				if ("null".equals(value)) {
					return null;
				}

				return value;
			}
		}
		add(NullConverter.TYPE.as()
						.attributes(
										NullConverter.ID.as()
														.primaryKey(),
										NullConverter.NAME.as()
														.column()
														.converter(String.class, new NullColumnConverter()))
						.table("employees.master_fk")
						.build());
	}

	public interface GeneratorTestWithPk {
		EntityType TYPE = DOMAIN.entityType("employees.generator");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> SEQ = TYPE.integerColumn("seq");
		Column<UUID> UUID = TYPE.column("uuid", UUID.class);
		Column<String> DATA = TYPE.stringColumn("data");
	}

	void generatorTestWithPk() {
		add(GeneratorTestWithPk.TYPE.as()
						.attributes(
										GeneratorTestWithPk.ID.as()
														.primaryKey(0)
														.generator(identity()),
										GeneratorTestWithPk.SEQ.as()
														.primaryKey(1)
														.generator(sequence("employees.generator_test_seq")),
										GeneratorTestWithPk.UUID.as()
														.primaryKey(2)
														.generator(new Generator<UUID>() {
															@Override
															public void beforeInsert(Entity entity, Column<UUID> column, Database database, Connection connection) throws SQLException {
																entity.set(column, UUID.randomUUID());
															}
														}),
										GeneratorTestWithPk.DATA.as()
														.column()
														.maximumLength(10))
						.build());
	}

	public interface GeneratorTestWithoutPk {
		EntityType TYPE = DOMAIN.entityType("employees.generator_without_pk");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> SEQ = TYPE.integerColumn("seq");
		Column<UUID> UUID = TYPE.column("uuid", UUID.class);
		Column<String> DATA = TYPE.stringColumn("data");
	}

	void generatorTestWithoutPk() {
		add(GeneratorTestWithoutPk.TYPE.as()
						.attributes(
										GeneratorTestWithoutPk.ID.as()
														.column()
														.generator(identity()),
										GeneratorTestWithoutPk.SEQ.as()
														.column()
														.generator(sequence("employees.generator_test_seq")),
										GeneratorTestWithoutPk.UUID.as()
														.column()
														.generator(new Generator<UUID>() {
															@Override
															public void beforeInsert(Entity entity, Column<UUID> column, Database database, Connection connection) throws SQLException {
																entity.set(column, UUID.randomUUID());
															}
														}),
										GeneratorTestWithoutPk.DATA.as()
														.column()
														.maximumLength(10))
						.table("employees.generator")
						.build());
	}

	public interface GeneratorNonPk {
		EntityType TYPE = DOMAIN.entityType("employees.generator_non_pk");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> GENERATED_COL = TYPE.integerColumn("generated_col");
		Column<String> DATA = TYPE.stringColumn("data");
	}

	void generatorNonPk() {
		add(GeneratorNonPk.TYPE.as()
						.attributes(
										GeneratorNonPk.ID.as()
														.primaryKey(),
										GeneratorNonPk.GENERATED_COL.as()
														.column()
														.generator(identity()),
										GeneratorNonPk.DATA.as()
														.column()
														.maximumLength(10))
						.build());
	}

	public interface NoPkIdentical {
		EntityType TYPE = DOMAIN.entityType("employees.no_pk_identical");

		Column<String> DATA = TYPE.stringColumn("data");
	}

	void noPkIdentical() {
		add(NoPkIdentical.TYPE.as()
						.attributes(
										NoPkIdentical.DATA.as()
														.column()
														.maximumLength(10))
						.build());
	}

	public interface MixedGenerated {
		EntityType TYPE = DOMAIN.entityType("employees.mixed_generated");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> MANUAL_PK = TYPE.integerColumn("manual_pk");
		Column<Integer> GENERATED_COL = TYPE.integerColumn("generated_col");
		Column<String> DATA = TYPE.stringColumn("data");
	}

	void mixedGenerated() {
		add(MixedGenerated.TYPE.as()
						.attributes(
										MixedGenerated.ID.as()
														.primaryKey(0)
														.generator(identity()),
										MixedGenerated.MANUAL_PK.as()
														.primaryKey(1),
										MixedGenerated.GENERATED_COL.as()
														.column()
														.generator(sequence("employees.mixed_seq")),
										MixedGenerated.DATA.as()
														.column()
														.maximumLength(10))
						.build());
	}

	public interface PartialGeneratedPk {
		EntityType TYPE = DOMAIN.entityType("employees.partial_generated_pk");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> MANUAL_ID = TYPE.integerColumn("manual_id");
		Column<String> DATA = TYPE.stringColumn("data");
	}

	void partialGeneratedPk() {
		add(PartialGeneratedPk.TYPE.as()
						.attributes(
										PartialGeneratedPk.ID.as()
														.primaryKey(0)
														.generator(identity()),
										PartialGeneratedPk.MANUAL_ID.as()
														.primaryKey(1),
										PartialGeneratedPk.DATA.as()
														.column()
														.maximumLength(10))
						.build());
	}

	public interface PartialReference {
		EntityType TYPE = DOMAIN.entityType("employees.partial_reference");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<Integer> MASTER_ID = TYPE.integerColumn("master_id");
		Column<Integer> MASTER_MANUAL_ID = TYPE.integerColumn("master_manual_id");
		Column<String> DATA = TYPE.stringColumn("data");

		ForeignKey MASTER_FK = TYPE.foreignKey("master_fk",
						MASTER_ID, PartialGeneratedPk.ID,
						MASTER_MANUAL_ID, PartialGeneratedPk.MANUAL_ID);
	}

	void partialReference() {
		add(PartialReference.TYPE.as()
						.attributes(
										PartialReference.ID.as()
														.primaryKey(),
										PartialReference.MASTER_ID.as()
														.column(),
										PartialReference.MASTER_MANUAL_ID.as()
														.column(),
										PartialReference.MASTER_FK.as()
														.foreignKey(),
										PartialReference.DATA.as()
														.column()
														.maximumLength(10))
						.build());
	}

	// Columns containing values from the rows referenced, by keys of the same name in both tables
	public interface EmployeeReferences {
		EntityType TYPE = DOMAIN.entityType("employee_references");

		Column<Integer> ID = TYPE.integerColumn("empno");
		Column<Integer> MGR = TYPE.integerColumn("mgr");
		Column<Integer> DEPARTMENT = TYPE.integerColumn("deptno");
		Column<String> LOCATION = TYPE.stringColumn("location");
		Column<Integer> MGR_DEPARTMENT = TYPE.integerColumn("mgr_deptno");
		Column<String> MGR_LOCATION = TYPE.stringColumn("mgr_location");
		Column<String> MGR_DEPARTMENT_NAME = TYPE.stringColumn("mgr_dname");
		Column<LocalDate> MGR_HIREDATE = TYPE.localDateColumn("mgr_hiredate");

		ForeignKey DEPARTMENT_FK = TYPE.foreignKey("dept_fk", DEPARTMENT, Department.DEPTNO);
		ForeignKey MGR_FK = TYPE.foreignKey("mgr_fk", MGR, ID);
		ForeignKey MGR_EMPLOYEE_FK = TYPE.foreignKey("mgr_employee_fk", MGR, Employee.ID);
		ForeignKey MGR_DEPARTMENT_FK = TYPE.foreignKey("mgr_dept_fk", MGR_DEPARTMENT, Department.DEPTNO);
	}

	void employeeReferences() {
		add(EmployeeReferences.TYPE.as()
						.attributes(
										EmployeeReferences.ID.as()
														.primaryKey(),
										EmployeeReferences.MGR.as()
														.column(),
										EmployeeReferences.MGR_FK.as()
														.foreignKey(),
										EmployeeReferences.MGR_EMPLOYEE_FK.as()
														.foreignKey()
														.soft(true)
														.readOnly(EmployeeReferences.MGR),
										EmployeeReferences.DEPARTMENT.as()
														.column(),
										EmployeeReferences.DEPARTMENT_FK.as()
														.foreignKey()
														.soft(true),
										EmployeeReferences.LOCATION.as()
														.subquery(EmployeeReferences.DEPARTMENT_FK, Department.LOC),
										EmployeeReferences.MGR_HIREDATE.as()
														.subquery(EmployeeReferences.MGR_EMPLOYEE_FK, Employee.HIREDATE),
										// a value which is based on a reference itself
										EmployeeReferences.MGR_LOCATION.as()
														.subquery(EmployeeReferences.MGR_FK, EmployeeReferences.LOCATION),
										// a foreign key based on such a value
										EmployeeReferences.MGR_DEPARTMENT.as()
														.subquery(EmployeeReferences.MGR_FK, EmployeeReferences.DEPARTMENT),
										EmployeeReferences.MGR_DEPARTMENT_FK.as()
														.foreignKey()
														.soft(true),
										EmployeeReferences.MGR_DEPARTMENT_NAME.as()
														.subquery(EmployeeReferences.MGR_DEPARTMENT_FK, Department.DNAME))
						.table("employees.employee")
						.build());
	}

	public interface PreservingIdentity {
		EntityType TYPE = DOMAIN.entityType("employees.preserving_identity");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> DATA = TYPE.stringColumn("data");
	}

	void preservingIdentity() {
		add(PreservingIdentity.TYPE.as()
						.attributes(
										PreservingIdentity.ID.as()
														.primaryKey()
														.generator(preserving(identity())),
										PreservingIdentity.DATA.as()
														.column()
														.maximumLength(10))
						.build());
	}

	public interface PreservingSequence {
		EntityType TYPE = DOMAIN.entityType("employees.preserving_sequence");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> DATA = TYPE.stringColumn("data");
	}

	void preservingSequence() {
		add(PreservingSequence.TYPE.as()
						.attributes(
										PreservingSequence.ID.as()
														.primaryKey()
														.generator(preserving(sequence("employees.preserving_seq"))),
										PreservingSequence.DATA.as()
														.column()
														.maximumLength(10))
						.build());
	}

	public interface QueryWithCte {
		EntityType TYPE = DOMAIN.entityType("query_with_cte");

		Column<Integer> EMPNO = TYPE.integerColumn("empno");
		Column<String> ENAME = TYPE.stringColumn("ename");
		Column<Integer> DEPTNO = TYPE.integerColumn("deptno");
	}

	private void queryWithCte() {
		add(QueryWithCte.TYPE.as()
						.attributes(
										QueryWithCte.EMPNO.as()
														.column(),
										QueryWithCte.ENAME.as()
														.column(),
										QueryWithCte.DEPTNO.as()
														.column())
						.table("employees.employee")
						.selectQuery(EntitySelectQuery.builder()
										.with("high_earners")
										.as("SELECT empno, ename, deptno FROM employees.employee WHERE sal > 2000")
										.from("high_earners")
										.build())
						.build());
	}

	public interface QueryWithRecursiveCte {
		EntityType TYPE = DOMAIN.entityType("query_with_recursive_cte");

		Column<Integer> EMPNO = TYPE.integerColumn("empno");
		Column<String> ENAME = TYPE.stringColumn("ename");
		Column<Integer> MGR = TYPE.integerColumn("mgr");
		Column<Integer> LEVEL = TYPE.integerColumn("level");
	}

	private void queryWithRecursiveCte() {
		add(QueryWithRecursiveCte.TYPE.as()
						.attributes(
										QueryWithRecursiveCte.EMPNO.as()
														.column(),
										QueryWithRecursiveCte.ENAME.as()
														.column(),
										QueryWithRecursiveCte.MGR.as()
														.column(),
										QueryWithRecursiveCte.LEVEL.as()
														.column())
						.table("employees.employee")
						.selectQuery(EntitySelectQuery.builder()
										.with("emp_hierarchy (empno, ename, mgr, level)")
										.as("""
														SELECT empno, ename, mgr, 1 as level
														FROM employees.employee
														WHERE mgr IS NULL
														UNION ALL
														SELECT e.empno, e.ename, e.mgr, eh.level + 1
														FROM employees.employee e
														JOIN emp_hierarchy eh ON e.mgr = eh.empno""")
										.recursive()
										.from("emp_hierarchy")
										.build())
						.build());
	}

	public interface QueryWithMultipleCtes {
		EntityType TYPE = DOMAIN.entityType("query_with_multiple_ctes");

		Column<Integer> EMPNO = TYPE.integerColumn("empno");
		Column<String> ENAME = TYPE.stringColumn("ename");
		Column<String> DNAME = TYPE.stringColumn("dname");
	}

	private void queryWithMultipleCtes() {
		add(QueryWithMultipleCtes.TYPE.as()
						.attributes(
										QueryWithMultipleCtes.EMPNO.as()
														.column(),
										QueryWithMultipleCtes.ENAME.as()
														.column(),
										QueryWithMultipleCtes.DNAME.as()
														.column())
						.table("employees.employee")
						.selectQuery(EntitySelectQuery.builder()
										.with("high_earners")
										.as("SELECT empno, ename, deptno FROM employees.employee WHERE sal > 2000")
										.with("selected_depts")
										.as("SELECT deptno, dname FROM employees.department WHERE deptno IN (10, 20)")
										.from("high_earners he JOIN selected_depts sd ON he.deptno = sd.deptno")
										.build())
						.build());
	}

	// Foreign keys referencing entities with a select query of their own, a from and a where clause, a CTE and a group by
	public interface QueryReference {
		EntityType TYPE = DOMAIN.entityType("query_reference");

		Column<Integer> EMPNO = TYPE.integerColumn("empno");
		Column<Integer> MGR = TYPE.integerColumn("mgr");
		Column<String> JOB = TYPE.stringColumn("job");

		ForeignKey FROM_WHERE_FK = TYPE.foreignKey("from_where_fk", MGR, QueryFromWhereClause.EMPNO);
		ForeignKey CTE_FK = TYPE.foreignKey("cte_fk", MGR, QueryWithCte.EMPNO);
		ForeignKey JOB_FK = TYPE.foreignKey("job_fk", JOB, Job.JOB);
	}

	private void queryReference() {
		add(QueryReference.TYPE.as()
						.attributes(
										QueryReference.EMPNO.as()
														.primaryKey(),
										QueryReference.MGR.as()
														.column(),
										QueryReference.JOB.as()
														.column(),
										QueryReference.FROM_WHERE_FK.as()
														.foreignKey(),
										QueryReference.CTE_FK.as()
														.foreignKey()
														.readOnly(QueryReference.MGR),
										QueryReference.JOB_FK.as()
														.foreignKey())
						.table("employees.employee")
						.build());
	}
}
