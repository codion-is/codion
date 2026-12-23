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
package is.codion.framework.domain.internal;

import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;

/**
 * A column definition based on a value from the row a foreign key references, its expression involving the definition of
 * the entity referenced, which may be defined after the one the column belongs to.
 */
public interface ReferencedValue {

	/**
	 * @return the foreign key
	 */
	ForeignKey foreignKey();

	/**
	 * Called once, when both entities have been defined.
	 * @param definition the definition of the entity the column belongs to
	 * @param referenced the definition of the entity the foreign key references
	 * @throws IllegalArgumentException in case the entity referenced does not contain the column, or its SQL type differs
	 * @throws IllegalStateException in case the value is based on itself
	 */
	void referenced(EntityDefinition definition, EntityDefinition referenced);
}
