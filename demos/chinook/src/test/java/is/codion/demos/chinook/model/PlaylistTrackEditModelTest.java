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
package is.codion.demos.chinook.model;

import is.codion.common.utilities.user.User;
import is.codion.demos.chinook.domain.ChinookImpl;
import is.codion.demos.chinook.domain.api.Chinook.Playlist;
import is.codion.demos.chinook.domain.api.Chinook.PlaylistTrack;
import is.codion.demos.chinook.domain.api.Chinook.Track;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.EntityConnection.Count;
import is.codion.framework.db.local.LocalEntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.model.EntitySearchModel;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public final class PlaylistTrackEditModelTest {

	@Test
	void trackCondition() {
		try (EntityConnection connection = createConnection()) {
			PlaylistTrackEditModel editModel = new PlaylistTrackEditModel(connection);
			EntitySearchModel trackModel = editModel.editor().searchModels().get(PlaylistTrack.TRACK_FK);
			int trackCount = connection.count(Count.all(Track.TYPE));

			// No playlist, every track offered
			assertEquals(trackCount, connection.count(Count.where(condition(trackModel))));

			// Only those not already in the playlist
			Entity grunge = connection.selectSingle(Playlist.NAME.equalTo("Grunge"));
			editModel.editor().value(PlaylistTrack.PLAYLIST_FK).set(grunge);
			Set<Long> inPlaylist = new HashSet<>(connection.values(PlaylistTrack.TRACK_ID, PlaylistTrack.PLAYLIST_FK.equalTo(grunge)));
			assertFalse(inPlaylist.isEmpty());
			List<Long> offered = connection.values(Track.ID, condition(trackModel));
			assertEquals(trackCount - inPlaylist.size(), offered.size());
			assertTrue(offered.stream().noneMatch(inPlaylist::contains));
		}
	}

	private static Condition condition(EntitySearchModel searchModel) {
		return searchModel.condition().getOrThrow().get();
	}

	private static EntityConnection createConnection() {
		return LocalEntityConnection.builder()
						.domain(new ChinookImpl())
						.user(User.parse("scott:tiger"))
						.build();
	}
}
