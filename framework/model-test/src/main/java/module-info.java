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
/**
 * Base classes for unit testing framework application model classes:
 * <ul>
 * <li>{@link is.codion.framework.model.test.AbstractEntityModelTest}
 * <li>{@link is.codion.framework.model.test.AbstractEntityTableModelTest}
 * <li>{@link is.codion.framework.model.test.AbstractEntityApplicationModelTest}
 * </ul>
 */
@org.jspecify.annotations.NullMarked
module is.codion.framework.model.test {
	requires transitive org.junit.jupiter.api;
	requires is.codion.framework.db.local;
	requires transitive is.codion.framework.model;

	exports is.codion.framework.model.test;
}