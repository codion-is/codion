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
package is.codion.framework.db.http;

import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.json.domain.EntityObjectMapper;

import com.fasterxml.jackson.core.type.TypeReference;

import java.time.LocalDate;

public final class TestObjectMapperConfigurer implements EntityObjectMapper.Configurer {

	@Override
	public DomainType domainType() {
		return TestDomain.DOMAIN;
	}

	@Override
	public void configure(EntityObjectMapper.Builder builder) {
		builder.parameter(TestDomain.FUNCTION, new TypeReference<>() {})
						.parameter(TestDomain.PROCEDURE, new TypeReference<>() {})
						.parameter(TestDomain.REPORT, String.class)
						.returnType(TestDomain.REPORT, String.class)
						.parameter(TestDomain.BYTE_ARRAY_REPORT, String.class)
						.returnType(TestDomain.BYTE_ARRAY_REPORT, byte[].class)
						//UNREGISTERED_RETURN_REPORT has a parameter type but no return type, on purpose
						.parameter(TestDomain.UNREGISTERED_RETURN_REPORT, String.class)
						.returnType(TestDomain.FUNCTION, new TypeReference<>() {})
						.parameter(TestDomain.ENTITY_FUNCTION, Long.class)
						.returnType(TestDomain.ENTITY_FUNCTION, Entity.class)
						.returnType(TestDomain.ENTITIES_FUNCTION, new TypeReference<>() {})
						.parameter(TestDomain.DTO_FUNCTION, new TypeReference<>() {})
						.returnType(TestDomain.DTO_FUNCTION, new TypeReference<>() {})
						.parameter(TestDomain.INTEGER_FUNCTION, Integer.class)
						.returnType(TestDomain.INTEGER_FUNCTION, Integer.class)
						.parameter(TestDomain.DATE_FUNCTION, LocalDate.class)
						.returnType(TestDomain.DATE_FUNCTION, LocalDate.class)
						.returnType(TestDomain.NULL_FUNCTION, Entity.class)
						//UNREGISTERED_RETURN_FUNCTION has no return type and UNREGISTERED_PARAMETER_FUNCTION no parameter type, on purpose
						.returnType(TestDomain.UNREGISTERED_PARAMETER_FUNCTION, Integer.class)
						.parameter(TestDomain.STRINGS_FUNCTION, Integer.class)
						.returnType(TestDomain.STRINGS_FUNCTION, new TypeReference<>() {})
						.parameter(TestDomain.UNSERIALIZABLE_FUNCTION, Integer.class)
						.returnType(TestDomain.UNSERIALIZABLE_FUNCTION, new TypeReference<>() {});
	}
}
