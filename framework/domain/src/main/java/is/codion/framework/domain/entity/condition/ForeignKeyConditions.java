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
package is.codion.framework.domain.entity.condition;

import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.attribute.ForeignKey;

import org.jspecify.annotations.Nullable;

import java.util.Collection;

/**
 * A ForeignKey based condition for filtering entities by their relationships.
 * <p>
 * ForeignKeyConditions enable querying entities based on their references to other entities.
 * They provide type-safe filtering using entity instances or collections of entities,
 * automatically handling primary key extraction and null value cases.
 * <p>
 * Foreign key conditions are typically created through the ForeignKeyConditions interface,
 * which all ForeignKey instances implement:
 * {@snippet class = "is.codion.demos.chinook.javadoc.ForeignKeyConditionsSnippets" region = "usage":
 * // Find albums by specific artist // @start region=usage
 * Entity aliceInChains = connection.selectSingle(
 *         Artist.NAME.equalTo("Alice In Chains"));
 *
 * List<Entity> aliceInChainsAlbums = connection.select(
 *         Album.ARTIST_FK.equalTo(aliceInChains));
 *
 * // Find tracks by genre
 * Entity metal = connection.selectSingle(
 *         Genre.NAME.equalToIgnoreCase("metal"));
 *
 * List<Entity> metalTracks = connection.select(
 *         Track.GENRE_FK.equalTo(metal));
 *
 * // Find albums by multiple artists
 * List<Entity> theArtists = connection.select(
 *         Artist.NAME.like("The %"));
 *
 * List<Entity> albumsByTheArtists = connection.select(
 *         Album.ARTIST_FK.in(theArtists));
 *
 * // The same, without selecting the artists first
 * albumsByTheArtists = connection.select(
 *         Album.ARTIST_FK.in(Artist.NAME.like("The %")));
 *
 * // Find tracks on those albums
 * List<Entity> tracksByTheArtists = connection.select(
 *         Track.ALBUM_FK.in(Album.ARTIST_FK.in(Artist.NAME.like("The %"))));
 *
 * // Find tracks without a genre
 * List<Entity> uncategorizedTracks = connection.select(
 *         Track.GENRE_FK.isNull());
 *
 * // Find tracks with a genre
 * List<Entity> categorizedTracks = connection.select(
 *         Track.GENRE_FK.isNotNull());
 *
 * // Complex query with foreign key conditions
 * List<Entity> albums = connection.select(and(
 *         Album.ARTIST_FK.in(theArtists),
 *         Album.ARTIST_FK.notEqualTo(excludedArtist)));
 *
 * // Using with Select for more control
 * List<Entity> rockTracks = connection.select(
 *         Select.where(Track.GENRE_FK.equalTo(rock))
 *                 .attributes(Track.NAME, Track.ALBUM_FK)
 *                 .orderBy(ascending(Track.NAME)));
 *
 * // Foreign key conditions with null handling
 * List<Entity> metalOrUncategorized = connection.select(or(
 *         Track.GENRE_FK.equalTo(metal),
 *         Track.GENRE_FK.isNull())); // @end}
 * @see #conditions(ForeignKey)
 * @see ForeignKey
 * @see Entity
 */
public sealed interface ForeignKeyConditions permits ForeignKey, DefaultForeignKeyConditions {

	/**
	 * Returns an 'equalTo' {@link Condition} or 'isNull' in case {@code value} is null.
	 * @param value the value to use in the condition
	 * @return a {@link Condition}
	 */
	Condition equalTo(@Nullable Entity value);

	/**
	 * Returns a 'notEqualTo' {@link Condition} or 'isNotNull' in case {@code value} is null.
	 * <p>For a foreign key based on more than one column, the reference differs when any of its columns does.
	 * One missing any of them references nothing, and is not included, see {@link #isNull()}.
	 * @param value the value to use in the condition
	 * @return a {@link Condition}
	 */
	Condition notEqualTo(@Nullable Entity value);

	/**
	 * Returns an 'in' {@link Condition}.
	 * @param values the values to use in the condition
	 * @return a {@link Condition}
	 * @throws NullPointerException in case {@code values} is null or an entity provides no value for a
	 * non-nullable referenced column, as one which has not been inserted does not
	 * @throws IllegalArgumentException in case {@code values} is empty
	 */
	Condition in(Entity... values);

	/**
	 * Returns a 'notIn' {@link Condition}.
	 * <p>An entity referencing nothing is not included, see {@link #isNull()}.
	 * @param values the values to use in the condition
	 * @return a {@link Condition}
	 * @throws NullPointerException in case {@code values} is null or an entity provides no value for a
	 * non-nullable referenced column, as one which has not been inserted does not
	 * @throws IllegalArgumentException in case {@code values} is empty
	 */
	Condition notIn(Entity... values);

	/**
	 * Returns an 'in' {@link Condition}.
	 * @param values the values to use in the condition
	 * @return a {@link Condition}
	 * @throws NullPointerException in case {@code values} is null or an entity provides no value for a
	 * non-nullable referenced column, as one which has not been inserted does not
	 * @throws IllegalArgumentException in case {@code values} is empty
	 */
	Condition in(Collection<Entity> values);

	/**
	 * Returns a 'notIn' condition.
	 * <p>An entity referencing nothing is not included, see {@link #isNull()}.
	 * @param values the values to use in the condition
	 * @return a {@link Condition}
	 * @throws NullPointerException in case {@code values} is null or an entity provides no value for a
	 * non-nullable referenced column, as one which has not been inserted does not
	 * @throws IllegalArgumentException in case {@code values} is empty
	 */
	Condition notIn(Collection<Entity> values);

	/**
	 * Returns a condition specifying the entities referencing one the given condition applies to, as
	 * {@link #in(Collection)} does given the entities it selects, without selecting them first.
	 * @param condition the condition specifying the referenced entities
	 * @return a {@link ForeignKeySubqueryCondition}
	 * @throws IllegalArgumentException in case the condition is not based on the entity type the foreign key references
	 */
	ForeignKeySubqueryCondition in(Condition condition);

	/**
	 * Returns a condition specifying the entities referencing one the given condition does not apply to.
	 * <p>An entity referencing nothing, its foreign key null, is not included, see {@link #isNull()}.
	 * @param condition the condition specifying the referenced entities to exclude
	 * @return a {@link ForeignKeySubqueryCondition}
	 * @throws IllegalArgumentException in case the condition is not based on the entity type the foreign key references
	 */
	ForeignKeySubqueryCondition notIn(Condition condition);

	/**
	 * Returns an 'isNull' {@link Condition}.
	 * <p>For a foreign key based on more than one column, the reference is null when any of its columns is,
	 * referencing nothing, the complement of {@link #isNotNull()}.
	 * @return a {@link Condition}
	 */
	Condition isNull();

	/**
	 * Returns an 'isNotNull' {@link Condition}.
	 * <p>For a foreign key based on more than one column, the reference is not null when none of its columns is.
	 * @return a {@link Condition}
	 */
	Condition isNotNull();

	/**
	 * Instantiates a new {@link ForeignKeyConditions} instance
	 * <p>Used by {@link ForeignKey}, which provides these conditions itself, applications create them from the foreign key.
	 * @param foreignKey the foreign key
	 * @return a new {@link ForeignKeyConditions} instance
	 */
	static ForeignKeyConditions conditions(ForeignKey foreignKey) {
		return new DefaultForeignKeyConditions(foreignKey);
	}
}
