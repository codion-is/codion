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
package is.codion.demos.chinook.javadoc;

import is.codion.demos.chinook.domain.api.Chinook.Invoice;
import is.codion.demos.chinook.domain.api.Chinook.InvoiceLine;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.condition.ConditionType;

import java.time.LocalDate;
import java.util.List;

import static is.codion.demos.chinook.domain.api.Chinook.DOMAIN;

/**
 * The {@link ConditionType} javadoc snippets, each the region of the same name.
 * <p>Each region declares its entity, mirroring a part of the Chinook domain API, in a holder class of its own.
 */
final class ConditionTypeSnippets {

  static final class SoldAtLeast {

    // Define a custom condition type for finding tracks by the quantity sold // @start region=soldAtLeast
    interface Track {
      EntityType TYPE = DOMAIN.entityType("chinook.track");

      Column<Long> ID = TYPE.longColumn("id");
      Column<String> NAME = TYPE.stringColumn("name");

      // Define a custom condition for complex subquery logic
      ConditionType SOLD_AT_LEAST = TYPE.conditionType("sold_at_least");
    }

    // In the entity definition, provide the SQL generation logic
    EntityDefinition track() {
      return Track.TYPE.as()
              .attributes(
                      Track.ID.as()
                              .primaryKey(),
                      Track.NAME.as()
                              .column()
                              .caption("Name"))
              .condition(Track.SOLD_AT_LEAST, (columns, values) ->
                      "track.id IN (SELECT track_id FROM chinook.invoiceline " +
                              "GROUP BY track_id HAVING SUM(quantity) >= ?)")
              .build();
    }

    // Usage - find tracks sold twice or more, the column used when binding the value
    List<Entity> tracks(EntityConnection connection) {
      return connection.select(Track.SOLD_AT_LEAST.get(InvoiceLine.QUANTITY, 2));
    } // @end
  }

  static final class MultipleColumns {

    interface Track { // @start region=multipleColumns
      EntityType TYPE = DOMAIN.entityType("chinook.track");

      Column<Long> ID = TYPE.longColumn("id");

      // Define a condition that uses multiple columns
      ConditionType SOLD_SINCE = TYPE.conditionType("sold_since");
    }

    // In the entity definition
    EntityDefinition track() {
      return Track.TYPE.as()
              .attributes(
                      Track.ID.as()
                              .primaryKey())
              .condition(Track.SOLD_SINCE, (columns, values) ->
                      "track.id IN (SELECT track_id FROM chinook.invoiceline " +
                              "JOIN chinook.invoice ON invoice.id = invoiceline.invoice_id " +
                              "WHERE invoicedate >= ? GROUP BY track_id HAVING SUM(quantity) >= ?)")
              .build();
    }

    // Usage - a column for each value, used when binding it
    List<Entity> tracks(EntityConnection connection, LocalDate since) {
      return connection.select(Track.SOLD_SINCE.get(
              List.of(Invoice.DATE, InvoiceLine.QUANTITY),
              List.of(since, 2)));
    } // @end
  }

  static final class NoValues {

    interface Track { // @start region=noValues
      EntityType TYPE = DOMAIN.entityType("chinook.track");

      Column<Long> ID = TYPE.longColumn("id");

      // Define a condition without columns or values
      ConditionType LONGER_THAN_AVERAGE = TYPE.conditionType("longer_than_average");
    }

    // In the entity definition
    EntityDefinition track() {
      return Track.TYPE.as()
              .attributes(
                      Track.ID.as()
                              .primaryKey())
              .condition(Track.LONGER_THAN_AVERAGE, (columns, values) ->
                      "track.milliseconds > (SELECT AVG(milliseconds) FROM chinook.track)")
              .build();
    }

    // Usage
    List<Entity> tracks(EntityConnection connection) {
      return connection.select(Track.LONGER_THAN_AVERAGE.get());
    } // @end
  }
}
