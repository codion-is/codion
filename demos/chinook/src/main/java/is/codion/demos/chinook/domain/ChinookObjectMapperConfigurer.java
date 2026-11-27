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
package is.codion.demos.chinook.domain;

import is.codion.demos.chinook.domain.api.Chinook;
import is.codion.demos.chinook.domain.api.Chinook.Customer;
import is.codion.demos.chinook.domain.api.Chinook.Invoice;
import is.codion.demos.chinook.domain.api.Chinook.Playlist;
import is.codion.demos.chinook.domain.api.Chinook.Playlist.RandomPlaylistParameters;
import is.codion.demos.chinook.domain.api.Chinook.Track;
import is.codion.demos.chinook.domain.api.Chinook.Track.RaisePriceParameters;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.json.domain.EntityObjectMapper;

import com.fasterxml.jackson.core.type.TypeReference;

// tag::procedureFunction[]
public final class ChinookObjectMapperConfigurer extends EntityObjectMapper.AbstractConfigurer {

	public ChinookObjectMapperConfigurer() {
		super(Chinook.DOMAIN);
	}

	@Override
	public void configure(EntityObjectMapper.Builder builder) {
		builder.parameter(Invoice.UPDATE_TOTALS, new TypeReference<>() {})
						.parameter(Track.RAISE_PRICE, RaisePriceParameters.class)
						.parameter(Playlist.RANDOM_PLAYLIST, RandomPlaylistParameters.class)
						.parameter(Customer.REPORT, new TypeReference<>() {})
						.returnType(Customer.REPORT, new TypeReference<>() {})
						.returnType(Track.RAISE_PRICE, new TypeReference<>() {})
						.returnType(Playlist.RANDOM_PLAYLIST, Entity.class);
	}
}
// end::procedureFunction[]