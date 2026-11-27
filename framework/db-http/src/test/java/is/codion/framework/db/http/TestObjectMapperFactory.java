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
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.json.domain.EntityObjectMapper;

import com.fasterxml.jackson.core.type.TypeReference;

import java.time.LocalDate;

public final class TestObjectMapperFactory implements EntityObjectMapper.Factory {

	@Override
	public boolean supports(DomainType domainType) {
		return TestDomain.DOMAIN.equals(domainType);
	}

	@Override
	public EntityObjectMapper entityObjectMapper(Entities entities) {
		EntityObjectMapper entityObjectMapper = EntityObjectMapper.Factory.super.entityObjectMapper(entities);
		entityObjectMapper.parameter(TestDomain.FUNCTION).set(new TypeReference<>() {});
		entityObjectMapper.parameter(TestDomain.PROCEDURE).set(new TypeReference<>() {});
		entityObjectMapper.parameter(TestDomain.REPORT).set(String.class);
		entityObjectMapper.returnType(TestDomain.REPORT).set(String.class);
		entityObjectMapper.parameter(TestDomain.BYTE_ARRAY_REPORT).set(String.class);
		entityObjectMapper.returnType(TestDomain.BYTE_ARRAY_REPORT).set(byte[].class);
		//UNREGISTERED_RETURN_REPORT has a parameter type but no return type, on purpose
		entityObjectMapper.parameter(TestDomain.UNREGISTERED_RETURN_REPORT).set(String.class);
		entityObjectMapper.returnType(TestDomain.FUNCTION).set(new TypeReference<>() {});
		entityObjectMapper.parameter(TestDomain.ENTITY_FUNCTION).set(Long.class);
		entityObjectMapper.returnType(TestDomain.ENTITY_FUNCTION).set(Entity.class);
		entityObjectMapper.returnType(TestDomain.ENTITIES_FUNCTION).set(new TypeReference<>() {});
		entityObjectMapper.parameter(TestDomain.DTO_FUNCTION).set(new TypeReference<>() {});
		entityObjectMapper.returnType(TestDomain.DTO_FUNCTION).set(new TypeReference<>() {});
		entityObjectMapper.parameter(TestDomain.INTEGER_FUNCTION).set(Integer.class);
		entityObjectMapper.returnType(TestDomain.INTEGER_FUNCTION).set(Integer.class);
		entityObjectMapper.parameter(TestDomain.DATE_FUNCTION).set(LocalDate.class);
		entityObjectMapper.returnType(TestDomain.DATE_FUNCTION).set(LocalDate.class);
		entityObjectMapper.returnType(TestDomain.NULL_FUNCTION).set(Entity.class);
		//UNREGISTERED_RETURN_FUNCTION has no return type and UNREGISTERED_PARAMETER_FUNCTION no parameter type, on purpose
		entityObjectMapper.returnType(TestDomain.UNREGISTERED_PARAMETER_FUNCTION).set(Integer.class);

		return entityObjectMapper;
	}
}
