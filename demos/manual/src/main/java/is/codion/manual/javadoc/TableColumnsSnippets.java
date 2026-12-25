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
package is.codion.manual.javadoc;

import is.codion.common.model.component.table.FilterTableModel.TableColumns;
import is.codion.manual.swing.common.model.component.table.FilterTableModelDemo.Person;

import static is.codion.manual.swing.common.model.component.table.FilterTableModelDemo.Person.AGE;
import static is.codion.manual.swing.common.model.component.table.FilterTableModelDemo.Person.NAME;

/**
 * The {@link TableColumns} javadoc snippets, each the region of the same name.
 */
final class TableColumnsSnippets {

  void builder() {
    TableColumns<Person, String> columns = TableColumns.builder() // @start region=builder
            .column(NAME, String.class, Person::name)
            .column(AGE, Integer.class, "Age in years", Person::age)
            .comparator(NAME, String.CASE_INSENSITIVE_ORDER)
            .build(); // @end
  }
}
