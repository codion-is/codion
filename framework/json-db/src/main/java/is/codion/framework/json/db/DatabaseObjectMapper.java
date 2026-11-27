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

import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.EntityConnection.Savepoint;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.EntityConnection.Update;
import is.codion.framework.json.domain.EntityObjectMapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;

import java.io.Serial;

import static java.util.Objects.requireNonNull;

/**
 * ObjectMapper implementation for {@link Select}, {@link Update}, {@link Count} and {@link Savepoint},
 * configured as the {@link EntityObjectMapper} it is based on, its modules and features included.
 * For instances use the {@link #databaseObjectMapper(EntityObjectMapper)} factory method.
 */
public final class DatabaseObjectMapper extends ObjectMapper {

	@Serial
	private static final long serialVersionUID = 1;

	private final EntityObjectMapper entityObjectMapper;

	private DatabaseObjectMapper(EntityObjectMapper entityObjectMapper) {
		//a copy of the entity object mapper, its configuration, java.time handling and
		//decimal reading included, which a mapper of its serializers alone lacks
		super(requireNonNull(entityObjectMapper));
		this.entityObjectMapper = entityObjectMapper;
		SimpleModule module = new SimpleModule();
		module.addSerializer(Select.class, new SelectSerializer(entityObjectMapper));
		module.addDeserializer(Select.class, new SelectDeserializer(entityObjectMapper));
		module.addSerializer(Update.class, new UpdateSerializer(entityObjectMapper));
		module.addDeserializer(Update.class, new UpdateDeserializer(entityObjectMapper));
		module.addSerializer(Count.class, new CountSerializer(entityObjectMapper));
		module.addDeserializer(Count.class, new CountDeserializer(entityObjectMapper));
		module.addSerializer(Savepoint.class, new SavepointSerializer());
		module.addDeserializer(Savepoint.class, new SavepointDeserializer());
		registerModule(module);
	}

	/**
	 * @return the underlying {@link EntityObjectMapper}
	 */
	public EntityObjectMapper entityObjectMapper() {
		return entityObjectMapper;
	}

	/**
	 * Instantiates a new {@link DatabaseObjectMapper}, configured as the given {@link EntityObjectMapper}
	 * @param entityObjectMapper the {@link EntityObjectMapper} to base the mapper on
	 * @return a new {@link DatabaseObjectMapper} instance
	 */
	public static DatabaseObjectMapper databaseObjectMapper(EntityObjectMapper entityObjectMapper) {
		return new DatabaseObjectMapper(entityObjectMapper);
	}
}
