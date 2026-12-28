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
package is.codion.framework.domain.db;

import is.codion.common.utilities.proxy.ProxyBuilder;
import is.codion.common.utilities.proxy.ProxyBuilder.ProxyMethod;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static is.codion.framework.domain.db.MetaDataColumn.columnType;
import static java.util.Collections.emptyList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

// The type codes, names, sizes and digits as reported by the drivers, measured 2026-09-26, with the product names
public final class MetaDataColumnTest {

	private static final String DB2 = "DB2/LINUXX8664";
	private static final String H2 = "H2";
	private static final String MARIADB = "MariaDB";
	private static final String MYSQL = "MySQL";
	private static final String ORACLE = "Oracle";
	private static final String POSTGRESQL = "PostgreSQL";
	private static final String SQL_SERVER = "Microsoft SQL Server";
	private static final String SQLITE = "SQLite";

	@Test
	void floatingPoint() {
		assertEquals(Double.class, columnType(Types.DOUBLE, "DOUBLE PRECISION", 53, 0, H2));
		assertEquals(Double.class, columnType(Types.REAL, "REAL", 24, 0, H2));
		assertEquals(Double.class, columnType(Types.DOUBLE, "DOUBLE", 22, 0, MYSQL));
		assertEquals(Double.class, columnType(Types.REAL, "FLOAT", 12, 0, MYSQL));
		assertEquals(Double.class, columnType(100, "BINARY_FLOAT", 4, -1, ORACLE));
	}

	@Test
	void wholeNumbers() {
		assertEquals(Short.class, columnType(Types.TINYINT, "tinyint", 3, 0, SQL_SERVER));// MySQL too
		assertEquals(Integer.class, columnType(Types.NUMERIC, "NUMBER", 5, 0, ORACLE));// number(5)
		assertEquals(Integer.class, columnType(Types.NUMERIC, "NUMBER", 9, 0, ORACLE));
		assertEquals(Long.class, columnType(Types.NUMERIC, "NUMBER", 10, 0, ORACLE));// number(10), beyond an Integer
		assertEquals(Long.class, columnType(Types.NUMERIC, "NUMERIC", 18, 0, H2));
		assertEquals(Long.class, columnType(Types.NUMERIC, "numeric", 19, 0, SQL_SERVER));// as a bigint
		assertEquals(BigInteger.class, columnType(Types.NUMERIC, "numeric", 20, 0, SQL_SERVER));
		assertEquals(BigInteger.class, columnType(Types.NUMERIC, "numeric", 38, 0, POSTGRESQL));
		assertEquals(BigInteger.class, columnType(Types.NUMERIC, "NUMBER", 30, 0, ORACLE));
		assertEquals(Long.class, columnType(Types.NUMERIC, "NUMBER", 38, 0, ORACLE));// integer
		assertEquals(BigDecimal.class, columnType(Types.NUMERIC, "NUMBER", 0, -127, ORACLE));// number, unconstrained
		assertEquals(BigDecimal.class, columnType(Types.DECIMAL, "DECIMAL", 10, 2, H2));
	}

	@Test
	void strings() {
		assertEquals(Character.class, columnType(Types.CHAR, "CHARACTER", 1, 0, H2));
		assertEquals(String.class, columnType(Types.CHAR, "CHARACTER", 10, 0, H2));
		assertEquals(Character.class, columnType(Types.NCHAR, "nchar", 1, -1, SQL_SERVER));
		assertEquals(String.class, columnType(Types.NVARCHAR, "nvarchar", 50, -1, SQL_SERVER));
		assertEquals(String.class, columnType(Types.CLOB, "CLOB", 2147483647, -1, H2));
		assertEquals(String.class, columnType(Types.CHAR, "uniqueidentifier", 36, -1, SQL_SERVER));
	}

	@Test
	void binary() {
		assertEquals(byte[].class, columnType(Types.BINARY, "bytea", 2147483647, 0, POSTGRESQL));
		assertEquals(byte[].class, columnType(Types.LONGVARBINARY, "LONGBLOB", 2147483647, -1, MYSQL));
		assertEquals(byte[].class, columnType(Types.VARBINARY, "varbinary", 2147483647, -1, SQL_SERVER));
	}

	// The types keeping the instant alone, measured 2026-12-06: PostgreSQL 18, Oracle 23, MySQL 8.4, MariaDB 11.8
	@Test
	void instants() {
		assertEquals(Instant.class, columnType(Types.TIMESTAMP, "timestamptz", 35, 6, POSTGRESQL));
		assertEquals(Instant.class, columnType(-102, "TIMESTAMP(6) WITH LOCAL TIME ZONE", 11, 6, ORACLE));
		assertEquals(Instant.class, columnType(Types.TIMESTAMP, "TIMESTAMP", 26, 0, MYSQL));
		assertEquals(Instant.class, columnType(Types.TIMESTAMP, "TIMESTAMP", 26, 0, MARIADB));
		// a datetime a date and time, as a timestamp is elsewhere
		assertEquals(LocalDateTime.class, columnType(Types.TIMESTAMP, "DATETIME", 26, 0, MYSQL));
		assertEquals(LocalDateTime.class, columnType(Types.TIMESTAMP, "DATETIME", 26, 0, MARIADB));
		assertEquals(LocalDateTime.class, columnType(Types.TIMESTAMP, "timestamp", 29, 6, POSTGRESQL));
		assertEquals(LocalDateTime.class, columnType(Types.TIMESTAMP, "TIMESTAMP(6)", 11, 6, ORACLE));
		// an offset kept
		assertEquals(OffsetDateTime.class, columnType(-101, "TIMESTAMP(6) WITH TIME ZONE", 13, 6, ORACLE));
	}

	@Test
	void byTypeName() {
		assertEquals(OffsetTime.class, columnType(Types.TIME, "timetz", 21, 6, POSTGRESQL));
		assertEquals(OffsetDateTime.class, columnType(-155, "datetimeoffset", 34, 7, SQL_SERVER));
		assertEquals(UUID.class, columnType(Types.BINARY, "UUID", 16, 0, H2));
		assertEquals(UUID.class, columnType(Types.OTHER, "uuid", 2147483647, 0, POSTGRESQL));
		assertEquals(LocalDateTime.class, columnType(Types.TIMESTAMP, "DATE", 7, -1, ORACLE));// date, with a time
		assertEquals(BigDecimal.class, columnType(Types.NUMERIC, "DECFLOAT", 100000, 0, H2));
		assertEquals(BigDecimal.class, columnType(Types.OTHER, "DECFLOAT", 34, -1, DB2));
	}

	@Test
	void sqliteDeclaredTypes() {
		assertEquals(Long.class, columnType(Types.INTEGER, "BIGINT", 2000000000, 0, SQLITE));
		assertEquals(Short.class, columnType(Types.INTEGER, "SMALLINT", 2000000000, 0, SQLITE));
		assertEquals(Boolean.class, columnType(Types.INTEGER, "BOOLEAN", 2000000000, 0, SQLITE));
		assertEquals(LocalDate.class, columnType(Types.VARCHAR, "DATE", 2000000000, 10, SQLITE));
		assertEquals(LocalDateTime.class, columnType(Types.VARCHAR, "TIMESTAMP", 2000000000, 10, SQLITE));
		assertEquals(LocalDateTime.class, columnType(Types.VARCHAR, "DATETIME", 2000000000, 10, SQLITE));
		assertEquals(byte[].class, columnType(Types.VARCHAR, "BLOB", 2000000000, 0, SQLITE));
		assertEquals(Character.class, columnType(Types.VARCHAR, "CHAR", 1, 0, SQLITE));
		assertEquals(String.class, columnType(Types.VARCHAR, "TEXT", 2000000000, 0, SQLITE));
		assertEquals(Long.class, columnType(Types.FLOAT, "NUMERIC(18,0)", 18, 0, SQLITE));
		assertEquals(BigDecimal.class, columnType(Types.FLOAT, "DECIMAL(10,2)", 12, 2, SQLITE));
		// not readable by the driver, left as reported
		assertEquals(String.class, columnType(Types.VARCHAR, "TIMESTAMP WITH TIME ZONE", 2000000000, 10, SQLITE));
	}

	@Test
	void generatedColumnNotReported() throws SQLException {
		// IS_GENERATEDCOLUMN was added in JDBC 4.1, mssql-jdbc 6.4 for one does not report it
		Map<String, Object> row = new LinkedHashMap<>();
		row.put("COLUMN_NAME", "id");
		row.put("DATA_TYPE", Types.INTEGER);
		row.put("TYPE_NAME", "int");
		row.put("COLUMN_SIZE", 10);
		row.put("DECIMAL_DIGITS", 0);
		row.put("ORDINAL_POSITION", 1);
		row.put("NULLABLE", 0);
		row.put("COLUMN_DEF", null);
		row.put("REMARKS", null);
		row.put("IS_AUTOINCREMENT", "NO");
		List<String> columnNames = new ArrayList<>(row.keySet());
		ResultSetMetaData metaData = ProxyBuilder.of(ResultSetMetaData.class)
						.method("getColumnCount", parameters -> columnNames.size())
						.method("getColumnLabel", int.class, parameters -> columnNames.get((int) parameters.arguments().get(0) - 1))
						.build();
		ProxyMethod<ResultSet> columnValue = parameters -> {
			Object columnName = parameters.arguments().get(0);
			if (!row.containsKey(columnName)) {
				throw new SQLException("The column name " + columnName + " is not valid.");
			}
			return row.get(columnName);
		};
		ResultSet resultSet = ProxyBuilder.of(ResultSet.class)
						.method("getMetaData", parameters -> metaData)
						.method("wasNull", parameters -> false)
						.method("getInt", String.class, columnValue)
						.method("getString", String.class, columnValue)
						.build();
		MetaDataColumn column = new MetaDataColumn.ColumnPacker(emptyList(), emptyList(), SQL_SERVER).get(resultSet);
		assertEquals(Integer.class, column.type());
		assertFalse(column.generated());
	}
}
