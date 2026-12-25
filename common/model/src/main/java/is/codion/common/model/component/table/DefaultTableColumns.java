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
package is.codion.common.model.component.table;

import is.codion.common.model.component.table.FilterTableModel.TableColumns;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;

final class DefaultTableColumns<R, C> implements TableColumns<R, C> {

	private final Map<C, Column<R, ?>> columns;
	private final List<C> identifiers;

	private DefaultTableColumns(Map<C, Column<R, ?>> columns) {
		this.columns = new LinkedHashMap<>(columns);
		this.identifiers = unmodifiableList(new ArrayList<>(columns.keySet()));
	}

	@Override
	public List<C> identifiers() {
		return identifiers;
	}

	@Override
	public Class<?> type(C identifier) {
		return column(identifier).type;
	}

	@Override
	public @Nullable Object value(R row, C identifier) {
		return column(identifier).value.apply(row);
	}

	@Override
	public String caption(C identifier) {
		return column(identifier).caption;
	}

	private Column<R, ?> column(C identifier) {
		Column<R, ?> column = columns.get(requireNonNull(identifier));
		if (column == null) {
			throw new IllegalArgumentException("Unknown column: " + identifier);
		}

		return column;
	}

	private static final class Column<R, T> {

		private final Class<T> type;
		private final String caption;
		private final Function<? super R, ? extends @Nullable T> value;

		private Column(Class<T> type, String caption, Function<? super R, ? extends @Nullable T> value) {
			this.type = requireNonNull(type);
			this.caption = requireNonNull(caption);
			this.value = requireNonNull(value);
		}
	}

	private static final class DefaultColumnStep implements Builder.ColumnStep {

		@Override
		public <R, C, T> Builder<R, C> column(C identifier, Class<T> type, Function<R, ? extends @Nullable T> value) {
			return new DefaultBuilder<R, C>().column(identifier, type, value);
		}

		@Override
		public <R, C, T> Builder<R, C> column(C identifier, Class<T> type, String caption, Function<R, ? extends @Nullable T> value) {
			return new DefaultBuilder<R, C>().column(identifier, type, caption, value);
		}
	}

	static final class DefaultBuilder<R, C> implements Builder<R, C> {

		static final ColumnStep COLUMN = new DefaultColumnStep();

		private final Map<C, Column<R, ?>> columns = new LinkedHashMap<>();

		@Override
		public <T> Builder<R, C> column(C identifier, Class<T> type, Function<? super R, ? extends @Nullable T> value) {
			return column(identifier, type, requireNonNull(identifier).toString(), value);
		}

		@Override
		public <T> Builder<R, C> column(C identifier, Class<T> type, String caption, Function<? super R, ? extends @Nullable T> value) {
			if (columns.putIfAbsent(requireNonNull(identifier), new Column<>(type, caption, value)) != null) {
				throw new IllegalArgumentException("Column has already been specified: " + identifier);
			}

			return this;
		}

		@Override
		public TableColumns<R, C> build() {
			return new DefaultTableColumns<>(columns);
		}
	}
}
