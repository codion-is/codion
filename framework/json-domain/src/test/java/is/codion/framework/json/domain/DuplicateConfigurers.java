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
package is.codion.framework.json.domain;

import is.codion.framework.domain.DomainModel;
import is.codion.framework.domain.DomainType;

import static is.codion.framework.domain.DomainType.domainType;

/**
 * Two configurers registered for one domain, which EntityObjectMapper.Builder.EntitiesStep.entities() refuses
 */
public final class DuplicateConfigurers extends DomainModel {

	static final DomainType DOMAIN = domainType("duplicateConfigurers");

	public DuplicateConfigurers() {
		super(DOMAIN);
	}

	public static final class First extends EntityObjectMapper.AbstractConfigurer {

		public First() {
			super(DOMAIN);
		}

		@Override
		public void configure(EntityObjectMapper.Builder builder) {}
	}

	public static final class Second extends EntityObjectMapper.AbstractConfigurer {

		public Second() {
			super(DOMAIN);
		}

		@Override
		public void configure(EntityObjectMapper.Builder builder) {}
	}
}
