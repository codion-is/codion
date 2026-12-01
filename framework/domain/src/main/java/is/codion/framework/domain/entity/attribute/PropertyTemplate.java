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
package is.codion.framework.domain.entity.attribute;

/**
 * Specifies a reusable property configuration.
 * See {@link ColumnTemplate} for template usage examples.
 * @param <T> the property type
 * @see Property#as(PropertyTemplate)
 * @see ColumnTemplate
 */
@FunctionalInterface
public interface PropertyTemplate<T> {

	/**
	 * Applies this template to the given property
	 * @param property the property
	 * @return a {@link AttributeDefinition.Builder} for the given property
	 */
	AttributeDefinition.Builder<T, ?> apply(Property<T> property);
}
