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
 * Copyright (c) 2010 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.model.component.table;

import is.codion.common.model.condition.ConditionModel;
import is.codion.common.model.condition.TableConditions;
import is.codion.common.model.filter.FilterModel;
import is.codion.common.model.selection.MultiSelection;
import is.codion.common.utilities.Text;
import is.codion.common.utilities.format.LocaleDateTimePattern;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static is.codion.common.model.component.table.DefaultFilterTableModel.*;
import static java.util.Objects.requireNonNull;

/**
 * <p>A UI-agnostic table model based on {@link FilterModel}, supporting selection, filtering and sorting.
 * A {@link FilterTableModel} can not contain null items.
 * <p>The Swing-specific {@code is.codion.swing.common.model.component.table.SwingFilterTableModel} extends this with
 * {@code javax.swing.table.TableModel}, adding cell editing and the {@code fireTableXxx} surface.
 * @param <R> the type representing the rows in this table model
 * @param <C> the type used to identify columns in this table model, Integer for indexed identification for example
 * @see #builder()
 */
public interface FilterTableModel<R, C> extends FilterModel<R> {

	/**
	 * @return the table columns
	 */
	TableColumns<R, C> columns();

	/**
	 * Provides access to column values
	 * @return the {@link ColumnValues}
	 */
	ColumnValues<C> values();

	/**
	 * @return the {@link MultiSelection} instance used by this table model
	 */
	@Override
	MultiSelection<R> selection();

	/**
	 * @return the {@link TableConditions} used to filter this table model
	 */
	TableConditions<C> filters();

	/**
	 * @return the sort
	 */
	@Override
	FilterTableSort<R, C> sort();

	/**
	 * @return a {@link Export} instance for exporting the table model data
	 */
	Export<C> export();

	/**
	 * @return a {@link Builder.ColumnsStep} instance
	 */
	static Builder.ColumnsStep builder() {
		return DefaultFilterTableModel.DefaultBuilder.COLUMNS;
	}

	/**
	 * Provides access to table column values
	 * @param <C> the column identifier type
	 */
	interface ColumnValues<C> {

		/**
		 * @param identifier the identifier of the column for which to retrieve the values
		 * @param <T> the value type
		 * @return the values (including nulls) of the column identified by the given identifier from the included rows in the table model
		 * @throws IllegalArgumentException in case of an unknown identifier
		 */
		<T> List<T> get(C identifier);

		/**
		 * @param identifier the identifier of the column for which to retrieve the selected values
		 * @param <T> the value type
		 * @return the values (including nulls) of the column identified by the given identifier from the selected rows in the table model
		 * @throws IllegalArgumentException in case of an unknown identifier
		 */
		<T> List<T> selected(C identifier);

		/**
		 * Returns the value for the given row and column.
		 * @param rowIndex the row index
		 * @param identifier the column identifier
		 * @return the value
		 * @see TableColumns#value(Object, Object)
		 */
		@Nullable Object value(int rowIndex, C identifier);

		/**
		 * Returns a string representation of the value for the given row and column, an empty string in case of null.
		 * @param rowIndex the row index
		 * @param identifier the column identifier
		 * @return the string value or an empty string in case of null
		 * @see TableColumns#formatted(Object, Object)
		 */
		String formatted(int rowIndex, C identifier);
	}

	/**
	 * A builder for a {@link FilterTableModel}.
	 * @param <R> the row type
	 * @param <C> the column identifier type
	 * @param <B> the builder type
	 * @see AbstractFilterTableModelBuilder
	 */
	interface Builder<R, C, B extends Builder<R, C, B>> {

		/**
		 * Provides a {@link Builder} instance
		 */
		interface ColumnsStep {

			/**
			 * @param <R> the type representing rows
			 * @param <C> the type used to identify columns
			 * @param columns the columns
			 * @return a {@link Builder} based on the given columns
			 * @throws NullPointerException in case {@code columns} is null
			 * @throws IllegalArgumentException in case the columns specify no identifiers, non-unique ones, or a primitive column type
			 */
			<R, C> Builder<R, C, ?> columns(TableColumns<R, C> columns);
		}

		/**
		 * Configures the column filters, the builder received providing a filter for each filterable column,
		 * initialized with its defaults. Replaces any previous configuration.
		 * @param filters configures the filters
		 * @return this builder instance
		 * @see TableColumns#filter(Object)
		 */
		B filters(Consumer<TableConditions.Builder<C>> filters);

		/**
		 * Replaces any {@link #source(ItemSource) item source}.
		 * @param items supplies the items, called in the background when refreshing asynchronously,
		 * see {@link ItemSource} for a fetch based on things as they were when the refresh was asked for
		 * @return this builder instance
		 */
		B items(Supplier<Collection<R>> items);

		/**
		 * Replaces any {@link #items(Supplier) items supplier}.
		 * @param source the item source, prepared where the refresh is asked for and then fetched
		 * @return this builder instance
		 * @see ItemSource
		 */
		B source(ItemSource<R> source);

		/**
		 * Items failing validation can not be added to the model.
		 * @param validator the item validator
		 * @return this builder instance
		 */
		B validator(Predicate<? super R> validator);

		/**
		 * By default, exceptions during refresh are rethrown,
		 * use this method to handle async exceptions differently
		 * @param onRefreshException the exception handler to use during refresh
		 * @return this builder instance
		 */
		B onRefreshException(Consumer<Exception> onRefreshException);

		/**
		 * @param included the {@link Predicate} controlling which items should be included
		 * @return this builder instance
		 */
		B included(Predicate<? super R> included);

		/**
		 * @param refresh true if the model items should be refreshed on initialization, false by default
		 * @return this builder instance
		 */
		B refresh(boolean refresh);

		/**
		 * @param listener the selection listener
		 * @return this builder instance
		 */
		B onSelectionChanged(Runnable listener);

		/**
		 * @param item receives the selected item
		 * @return this builder instance
		 */
		B onSelectedItem(Consumer<? super R> item);

		/**
		 * @param items receives the selected items
		 * @return this builder instance
		 */
		B onSelectedItems(Consumer<List<R>> items);

		/**
		 * @param index receives the selected index
		 * @return this builder instance
		 */
		B onSelectedIndex(Consumer<Integer> index);

		/**
		 * @param indexes receives the selected indexes
		 * @return this builder instance
		 */
		B onSelectedIndexes(Consumer<List<Integer>> indexes);

		/**
		 * @return a new {@link FilterTableModel} instance.
		 * @throws IllegalArgumentException in case an excluded or configured filter is not a filterable column, or is
		 * both excluded and configured, or in case a filter type is neither String nor the column type
		 * @see #filters(Consumer)
		 */
		FilterTableModel<R, C> build();
	}

	/**
	 * Specifies the columns for a table model, their identifiers,
	 * their class and how to extract their value from a row instance.
	 * @param <R> the row type
	 * @param <C> the column identifier type
	 * @see #builder()
	 */
	interface TableColumns<R, C> {

		/**
		 * This method gets called quite often, so it is recommended to return
		 * a constant List instance, instead of creating one each time.
		 * @return the column identifiers
		 */
		List<C> identifiers();

		/**
		 * @param identifier the column identifier
		 * @return the class representing the type of the given column, the boxed type in case of a primitive one,
		 * {@code Integer.class} rather than {@code int.class}
		 */
		Class<?> type(C identifier);

		/**
		 * Returns a value for the given row and identifier
		 * @param row the object representing a given row
		 * @param identifier the column identifier
		 * @return a value for the given row and column
		 */
		@Nullable Object value(R row, C identifier);

		/**
		 * The default implementation simply returns {@code identifier.toString()}
		 * @param identifier the column identifier
		 * @return the caption for the given column
		 */
		default String caption(C identifier) {
			return requireNonNull(identifier).toString();
		}

		/**
		 * The default implementation returns an empty {@link Optional}.
		 * @param identifier the column identifier
		 * @return the description for the given column
		 */
		default Optional<String> description(C identifier) {
			requireNonNull(identifier);

			return Optional.empty();
		}

		/**
		 * @param index the identifier index
		 * @return the identifier at the given index
		 */
		default C identifier(int index) {
			return identifiers().get(index);
		}

		/**
		 * Returns a String representation of the value for the given row and column,
		 * an empty String in case of null.
		 * <p>The default implementation formats a {@link java.time.LocalTime}, {@link java.time.LocalDate} and
		 * {@link java.time.LocalDateTime} by the {@link LocaleDateTimePattern} patterns, an {@link java.time.OffsetDateTime}
		 * and an {@link java.time.Instant} by the date time pattern in the JVM's zone, and any other value by {@link Object#toString()}.
		 * @param row the row
		 * @param identifier the column identifier
		 * @return a String representation of the value for the given row and column, an empty String in case of null
		 * @see LocaleDateTimePattern#TIME_PATTERN
		 * @see LocaleDateTimePattern#DATE_PATTERN
		 * @see LocaleDateTimePattern#DATE_TIME_PATTERN
		 */
		default String formatted(R row, C identifier) {
			return DefaultFilterTableModel.formatted(value(row, identifier));
		}

		/**
		 * Returns a Comparable instance for the given row and column.
		 * <p>
		 * Null is returned if the underlying column value is not a {@link Comparable} instance.
		 * @param <T> the column value type
		 * @param row the object representing a given row
		 * @param identifier the column identifier
		 * @return a Comparable for the given row and column
		 */
		default <T> @Nullable Comparable<T> comparable(R row, C identifier) {
			Object value = value(row, identifier);
			if (value instanceof Comparable) {
				return (Comparable<T>) value;
			}

			return null;
		}

		/**
		 * Returns the comparator to use when comparing the values of the given column.
		 * <p>String columns are collated according to {@link Text#COLLATOR_LOCALE}, so that a column of names sorts the
		 * way the locale says names sort - {@link String#compareTo(String)} orders by code point, which puts every
		 * accented character after Z and every lower case letter after every upper case one. Other {@link Comparable}
		 * columns compare naturally, the rest by their string representation.
		 * <p>Override to compare a column some other way, code point order included.
		 * @param identifier the column identifier
		 * @return a Comparator for the given column
		 * @see Text#collator()
		 */
		default Comparator<?> comparator(C identifier) {
			if (String.class.equals(type(identifier))) {
				return LEXICAL_COMPARATOR;
			}
			if (Comparable.class.isAssignableFrom(type(identifier))) {
				return COMPARABLE_COMPARATOR;
			}

			return STRING_COMPARATOR;
		}

		/**
		 * Returns the filter for the given column, initialized with its defaults, or an empty Optional in case the
		 * column is not filterable. A {@link String} filter is applied to the {@link #formatted(Object, Object)} value,
		 * any other to the {@link #comparable(Object, Object)} value, so the filter type must be either String or the
		 * column {@link #type(Object)}.
		 * <p>The default implementation returns a filter of the column type, captioned by {@link #caption(Object)},
		 * for {@link Comparable} types, and an empty Optional for others.
		 * @param identifier the column identifier
		 * @return the filter for the given column, an empty Optional if the column is not filterable
		 * @see FilterTableModel.Builder#filters(Consumer)
		 */
		default Optional<ConditionModel.Builder<?>> filter(C identifier) {
			Class<?> type = type(requireNonNull(identifier));
			if (Comparable.class.isAssignableFrom(type)) {
				return Optional.of(ConditionModel.builder()
								.type(type)
								.caption(caption(identifier)));
			}

			return Optional.empty();
		}

		/**
		 * Specifies the columns one at a time, each by its identifier, type, caption and value, along with its description,
		 * formatting and comparator, where the defaults do not suffice. Implement {@link TableColumns} directly for further
		 * control.
		 * {@snippet class = "is.codion.manual.javadoc.TableColumnsSnippets" region = "builder":
		 * TableColumns<Person, String> columns = TableColumns.builder() // @start region=builder
		 *         .column(NAME, String.class, Person::name)
		 *         .column(AGE, Integer.class, Person::age, "Age in years")
		 *         .comparator(NAME, String.CASE_INSENSITIVE_ORDER)
		 *         .build(); // @end}
		 * @return a {@link Builder.ColumnStep}
		 */
		static Builder.ColumnStep builder() {
			return DefaultTableColumns.DefaultBuilder.COLUMN;
		}

		/**
		 * Builds a {@link TableColumns} instance, with the columns in the order they are added.
		 * @param <R> the row type
		 * @param <C> the column identifier type
		 */
		interface Builder<R, C> {

			/**
			 * Adds the first column, which determines the row and identifier types. The row type is inferred from a method
			 * reference, while a lambda must specify it, {@code (Person person) -> person.name()}.
			 */
			interface ColumnStep {

				/**
				 * @param identifier the column identifier, its string representation being the caption
				 * @param type the column type
				 * @param value extracts the column value from a row
				 * @param <R> the row type
				 * @param <C> the column identifier type
				 * @param <T> the column value type
				 * @return a {@link Builder}
				 */
				<R, C, T> Builder<R, C> column(C identifier, Class<T> type, Function<? super R, ? extends @Nullable T> value);

				/**
				 * @param identifier the column identifier
				 * @param type the column type
				 * @param value extracts the column value from a row
				 * @param caption the column caption
				 * @param <R> the row type
				 * @param <C> the column identifier type
				 * @param <T> the column value type
				 * @return a {@link Builder}
				 */
				<R, C, T> Builder<R, C> column(C identifier, Class<T> type, Function<? super R, ? extends @Nullable T> value, String caption);
			}

			/**
			 * Adds a column
			 * @param identifier the column identifier, its string representation being the caption
			 * @param type the column type
			 * @param value extracts the column value from a row
			 * @param <T> the column value type
			 * @return this builder instance
			 * @throws IllegalArgumentException in case a column with the given identifier has already been added
			 */
			<T> Builder<R, C> column(C identifier, Class<T> type, Function<? super R, ? extends @Nullable T> value);

			/**
			 * Adds a column
			 * @param identifier the column identifier
			 * @param type the column type
			 * @param value extracts the column value from a row
			 * @param caption the column caption
			 * @param <T> the column value type
			 * @return this builder instance
			 * @throws IllegalArgumentException in case a column with the given identifier has already been added
			 */
			<T> Builder<R, C> column(C identifier, Class<T> type, Function<? super R, ? extends @Nullable T> value, String caption);

			/**
			 * @param identifier the identifier of a column already added
			 * @param description the column description
			 * @return this builder instance
			 * @throws IllegalArgumentException in case no column with the given identifier has been added
			 * @see TableColumns#description(Object)
			 */
			Builder<R, C> description(C identifier, String description);

			/**
			 * Specifies the formatter providing the string representation of a column value, wherever one is used: the value
			 * displayed, searched, copied, exported and filtered by a {@link String} filter, so a number rounded here is copied
			 * and exported rounded.
			 * @param identifier the identifier of a column already added
			 * @param formatter formats the column value of a row, not called for a null value, represented by an empty string
			 * @return this builder instance
			 * @throws IllegalArgumentException in case no column with the given identifier has been added
			 * @see TableColumns#formatted(Object, Object)
			 */
			Builder<R, C> formatter(C identifier, Function<? super R, String> formatter);

			/**
			 * Specifies the comparator to use when sorting by a column, a null value being less than any other, without the
			 * comparator being called.
			 * @param identifier the identifier of a column already added
			 * @param comparator the comparator, for values of the column type
			 * @param <T> the column value type
			 * @return this builder instance
			 * @throws IllegalArgumentException in case no column with the given identifier has been added
			 * @see TableColumns#comparator(Object)
			 */
			<T> Builder<R, C> comparator(C identifier, Comparator<T> comparator);

			/**
			 * @return a new {@link TableColumns} instance
			 */
			TableColumns<R, C> build();
		}
	}

	/**
	 * Exports the table model data as a String.
	 */
	interface Export<C> {

		/**
		 * @param columns the columns to export, default all
		 * @return this Export instance
		 */
		Export<C> columns(List<? extends C> columns);

		/**
		 * @param delimiter the column delimiter, TAB by default
		 * @return this Export instance
		 */
		Export<C> delimiter(char delimiter);

		/**
		 * @param header include a column header, default true
		 * @return this Export instance
		 */
		Export<C> header(boolean header);

		/**
		 * @param selected include only selected rows, default false
		 * @return this Export instance
		 */
		Export<C> selected(boolean selected);

		/**
		 * <p>Replaces newlines inside strings.
		 * <p>Note that strings are always trimmed, regardless of this setting, so newlines at the
		 * beginning and end of strings are removed before replacement is performed.
		 * <p>Default replacement is a single whitespace (" ").
		 * <p>Set to null to keep internal newlines in place.
		 * @param replacement the string to use when replacing newlines
		 * @return this Export instance
		 */
		Export<C> replaceNewline(@Nullable String replacement);

		/**
		 * @return the exported table data as a String
		 */
		String get();
	}
}
