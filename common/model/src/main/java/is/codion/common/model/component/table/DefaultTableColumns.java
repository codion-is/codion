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
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;

final class DefaultTableColumns<R, C> implements TableColumns<R, C> {

	private final Map<C, Column<R, ?>> columns;
	private final Map<C, String> descriptions;
	private final Map<C, Function<? super R, String>> formatters;
	private final Map<C, Comparator<?>> comparators;
	private final List<C> identifiers;

	private DefaultTableColumns(DefaultBuilder<R, C> builder) {
		this.columns = new HashMap<>(builder.columns);
		this.descriptions = new HashMap<>(builder.descriptions);
		this.formatters = new HashMap<>(builder.formatters);
		this.comparators = new HashMap<>(builder.comparators);
		this.identifiers = unmodifiableList(new ArrayList<>(builder.columns.keySet()));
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

	@Override
	public Optional<String> description(C identifier) {
		return Optional.ofNullable(descriptions.get(requireNonNull(identifier)));
	}

	@Override
	public String formatted(R row, C identifier) {
		Function<? super R, String> formatter = formatters.get(requireNonNull(identifier));
		if (formatter == null) {
			return TableColumns.super.formatted(row, identifier);
		}

		return value(row, identifier) == null ? "" : formatter.apply(row);
	}

	@Override
	public Comparator<?> comparator(C identifier) {
		Comparator<?> comparator = comparators.get(requireNonNull(identifier));

		return comparator == null ? TableColumns.super.comparator(identifier) : comparator;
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
		private final Function<? super R, ? extends @Nullable T> value;
		private final String caption;

		private Column(Class<T> type, Function<? super R, ? extends @Nullable T> value, String caption) {
			this.type = requireNonNull(type);
			this.value = requireNonNull(value);
			this.caption = requireNonNull(caption);
		}
	}

	private static final class DefaultColumnStep implements Builder.ColumnStep {

		@Override
		public <R, C, T> Builder<R, C> column(C identifier, Class<T> type, Function<? super R, ? extends @Nullable T> value) {
			return new DefaultBuilder<R, C>().column(identifier, type, value);
		}

		@Override
		public <R, C, T> Builder<R, C> column(C identifier, Class<T> type, Function<? super R, ? extends @Nullable T> value, String caption) {
			return new DefaultBuilder<R, C>().column(identifier, type, value, caption);
		}
	}

	static final class DefaultBuilder<R, C> implements Builder<R, C> {

		static final ColumnStep COLUMN = new DefaultColumnStep();

		private final Map<C, Column<R, ?>> columns = new LinkedHashMap<>();
		private final Map<C, String> descriptions = new HashMap<>();
		private final Map<C, Function<? super R, String>> formatters = new HashMap<>();
		private final Map<C, Comparator<?>> comparators = new HashMap<>();

		@Override
		public <T> Builder<R, C> column(C identifier, Class<T> type, Function<? super R, ? extends @Nullable T> value) {
			return column(identifier, type, value, requireNonNull(identifier).toString());
		}

		@Override
		public <T> Builder<R, C> column(C identifier, Class<T> type, Function<? super R, ? extends @Nullable T> value, String caption) {
			if (columns.putIfAbsent(requireNonNull(identifier), new Column<>(type, value, caption)) != null) {
				throw new IllegalArgumentException("Column has already been specified: " + identifier);
			}

			return this;
		}

		@Override
		public Builder<R, C> description(C identifier, String description) {
			descriptions.put(validate(identifier), requireNonNull(description));
			return this;
		}

		@Override
		public Builder<R, C> formatter(C identifier, Function<? super R, String> formatter) {
			formatters.put(validate(identifier), requireNonNull(formatter));
			return this;
		}

		@Override
		public <T> Builder<R, C> comparator(C identifier, Comparator<T> comparator) {
			comparators.put(validate(identifier), requireNonNull(comparator));
			return this;
		}

		@Override
		public TableColumns<R, C> build() {
			return new DefaultTableColumns<>(this);
		}

		private C validate(C identifier) {
			if (!columns.containsKey(requireNonNull(identifier))) {
				throw new IllegalArgumentException("Column has not been specified: " + identifier);
			}

			return identifier;
		}
	}
}
