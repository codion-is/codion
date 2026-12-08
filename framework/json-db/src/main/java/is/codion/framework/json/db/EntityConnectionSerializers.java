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
 * Copyright (c) 2019 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.json.db;

import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.EntityConnection.Savepoint;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.EntityConnection.Update;
import is.codion.framework.db.EntityConnection.Values;
import is.codion.framework.json.domain.EntityObjectMapper;

import static java.util.Objects.requireNonNull;

/**
 * The serializers and deserializers of the {@link EntityConnection} operations, {@link Select}, {@link Update},
 * {@link Count}, {@link Values} and {@link Savepoint}, added to an {@link EntityObjectMapper} via {@link #configure(EntityObjectMapper.Builder)}.
 */
public final class EntityConnectionSerializers {

	private EntityConnectionSerializers() {}

	/**
	 * Adds the serializers and deserializers of {@link Select}, {@link Update}, {@link Count}, {@link Values} and
	 * {@link Savepoint} to the given builder.
	 * @param builder the builder to configure
	 */
	public static void configure(EntityObjectMapper.Builder builder) {
		requireNonNull(builder)
						.serializer(Select.class, new SelectSerializer())
						.deserializer(Select.class, new SelectDeserializer())
						.serializer(Update.class, new UpdateSerializer())
						.deserializer(Update.class, new UpdateDeserializer())
						.serializer(Count.class, new CountSerializer())
						.deserializer(Count.class, new CountDeserializer())
						.serializer(Values.class, new ValuesSerializer())
						.deserializer(Values.class, new ValuesDeserializer())
						.serializer(Savepoint.class, new SavepointSerializer())
						.deserializer(Savepoint.class, new SavepointDeserializer());
	}
}
