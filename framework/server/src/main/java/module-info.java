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
 * RMI application server.
 * <ul>
 * <li>{@link is.codion.framework.server.EntityServer}
 * <li>{@link is.codion.framework.server.EntityServerAdmin}
 * <li>{@link is.codion.framework.server.EntityServerConfiguration}
 * </ul>
 */
@org.jspecify.annotations.NullMarked
module is.codion.framework.server {
	requires java.management;
	requires org.slf4j;
	requires is.codion.tools.jul.classpath;
	requires transitive is.codion.common.rmi;
	requires transitive is.codion.framework.db;
	requires is.codion.framework.db.local;
	requires is.codion.framework.db.rmi;

	exports is.codion.framework.server;

	uses is.codion.common.db.database.SessionContext;
}