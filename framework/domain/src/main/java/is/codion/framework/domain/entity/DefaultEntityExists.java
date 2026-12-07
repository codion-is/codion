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

import is.codion.framework.domain.entity.attribute.ColumnDefinition;

import java.io.Serial;
import java.io.Serializable;
import java.util.function.Predicate;

/**
 * An entity exists if its original primary key is present. An entity without a primary key exists if its generated
 * columns, those the database fills on insert, all hold a value in their original state, and where it has none, if
 * its original pseudo key is present. A generated column not selected by default is left out, a row selected
 * lacking it as well.
 */
final class DefaultEntityExists implements Predicate<Entity>, Serializable {

	@Serial
	private static final long serialVersionUID = 1;

	@Override
	public boolean test(Entity entity) {
		EntityDefinition definition = entity.definition();
		if (definition.primaryKey().columns().isEmpty()) {
			boolean generated = false;
			for (ColumnDefinition<?> column : definition.columns().definitions()) {
				if (column.generated() && column.selected()) {
					if (entity.original(column.attribute()) == null) {
						return false;
					}
					generated = true;
				}
			}
			if (generated) {
				return true;
			}
		}

		return entity.originalPrimaryKey().present();
	}
}
