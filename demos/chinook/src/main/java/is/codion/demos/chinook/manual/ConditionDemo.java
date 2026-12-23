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
package is.codion.demos.chinook.manual;

import is.codion.common.db.database.Database;
import is.codion.common.utilities.user.User;
import is.codion.demos.chinook.domain.api.Chinook.Album;
import is.codion.demos.chinook.domain.api.Chinook.Artist;
import is.codion.demos.chinook.domain.api.Chinook.InvoiceLine;
import is.codion.demos.chinook.domain.api.Chinook.Playlist;
import is.codion.demos.chinook.domain.api.Chinook.PlaylistTrack;
import is.codion.demos.chinook.domain.api.Chinook.Track;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.EntityConnection.Select;
import is.codion.framework.db.EntityConnection.Update;
import is.codion.framework.db.EntityConnection.Values;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.OrderBy;
import is.codion.framework.domain.entity.condition.Condition;

import java.util.List;

import static is.codion.demos.chinook.domain.api.Chinook.DOMAIN;

final class ConditionDemo {

	private static void condition(EntityConnection connection) {
		// tag::condition[]
		Condition allArtistsCondition =
						Condition.all(Artist.TYPE);

		List<Entity> artists =
						connection.select(allArtistsCondition);
		// end::condition[]
	}

	private static void columnCondition(EntityConnection connection) {
		// tag::columnCondition[]
		Condition liveAlbums =
						Album.TITLE.likeIgnoreCase("%Live%");

		List<Entity> albums =
						connection.select(liveAlbums);
		// end::columnCondition[]
	}

	private static void foreignKeyCondition(EntityConnection connection) {
		// tag::foreignKeyCondition[]
		Entity metallica =
						connection.selectSingle(
										Artist.NAME.equalTo("Metallica"));

		Condition albums =
						Album.ARTIST_FK.equalTo(metallica);
		// end::foreignKeyCondition[]
	}

	private static void foreignKeySubqueryCondition(EntityConnection connection) {
		// tag::foreignKeySubqueryCondition[]
		// Albums by the artists matching a condition
		Condition byTheArtists =
						Album.ARTIST_FK.in(
										Artist.NAME.like("The %"));

		// Nested, tracks on those albums
		Condition onAlbumsByTheArtists =
						Track.ALBUM_FK.in(byTheArtists);

		List<Entity> tracks =
						connection.select(onAlbumsByTheArtists);
		// end::foreignKeySubqueryCondition[]
	}

	private static void columnSubqueryCondition(EntityConnection connection) {
		// tag::columnSubqueryCondition[]
		// Tracks which have been sold
		Condition sold =
						Track.ID.in(InvoiceLine.TRACK_ID);

		// Tracks not in any of the classical playlists
		Condition notClassical =
						Track.ID.notIn(PlaylistTrack.TRACK_ID,
										PlaylistTrack.PLAYLIST_FK.in(
														Playlist.NAME.like("Classical%")));

		List<Entity> tracks =
						connection.select(Condition.and(sold, notClassical));
		// end::columnSubqueryCondition[]
	}

	private static void customCondition(EntityConnection connection) {
		// tag::custom[]
		Condition soldAtLeastTwice =
						Track.SOLD_AT_LEAST.get(
										InvoiceLine.QUANTITY, 2);

		List<Entity> tracks =
						connection.select(soldAtLeastTwice);
		// end::custom[]
	}

	private static void combinationCondition(EntityConnection connection,
																					 Condition liveAlbums, Condition metallicaAlbums) {
		// tag::combination[]
		Condition liveMetallicaAlbums =
						Condition.and(liveAlbums, metallicaAlbums);

		List<Entity> albums =
						connection.select(liveMetallicaAlbums);
		// end::combination[]
	}

	private static void select(EntityConnection connection, Condition liveMetallicaAlbums) {
		// tag::select[]
		List<Entity> albums =
						connection.select(Select.where(liveMetallicaAlbums)
										.orderBy(OrderBy.descending(Album.NUMBER_OF_TRACKS)));
		// end::select[]
	}

	private static void update(EntityConnection connection, Condition liveMetallicaAlbums) {
		// tag::update[]
		int updateCount =
						connection.update(Update.where(liveMetallicaAlbums)
										.set(Album.COVER, null));
		// end::update[]
	}

	private static void count(EntityConnection connection) {
		// tag::count[]
		int count = connection.count(Count.where(Album.COVER.isNotNull()));
		// end::count[]
	}

	private static void values(EntityConnection connection) {
		// tag::values[]
		List<String> composers = connection.values(Values.of(Track.COMPOSER)
						.where(Track.MILLISECONDS.greaterThan(600_000))
						.limit(10));
		// end::values[]
	}

	public static void main(String[] args) {
		Database.URL.set("jdbc:h2:mem:h2db");
		Database.INIT_SCRIPTS.set("src/main/sql/create_schema.sql");

		try (EntityConnection connection = LocalEntityConnection.builder()
						.domain(DOMAIN)
						.user(User.parse("scott:tiger"))
						.build()) {
			condition(connection);
			columnCondition(connection);
			foreignKeyCondition(connection);
			foreignKeySubqueryCondition(connection);
			columnSubqueryCondition(connection);
			customCondition(connection);

			Condition liveAlbums = Album.TITLE.likeIgnoreCase("%Live%");
			Condition metallicaAlbums = Album.ARTIST_FK.in(Artist.NAME.equalTo("Metallica"));
			combinationCondition(connection, liveAlbums, metallicaAlbums);
			select(connection, Condition.and(liveAlbums, metallicaAlbums));
			update(connection, Condition.and(liveAlbums, metallicaAlbums));
			count(connection);
			values(connection);
		}
	}
}
