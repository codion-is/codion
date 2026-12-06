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
 * Copyright (c) 2020 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain.entity.condition;

import is.codion.common.utilities.Operator;
import is.codion.framework.domain.entity.attribute.Column;

import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.util.Objects;

import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static java.util.Objects.requireNonNull;

final class SingleValueColumnCondition<T> extends AbstractColumnCondition<T> {

	@Serial
	private static final long serialVersionUID = 1;

	// The one escape character every supported database takes as written, a backslash is not
	private static final char ESCAPE_CHAR = '!';
	private static final char WILDCARD_MULTIPLE = '%';
	private static final char WILDCARD_SINGLE = '_';

	private static final String IS_NULL = " IS NULL";
	private static final String IS_NOT_NULL = " IS NOT NULL";
	private static final String EQUAL = " = ";
	private static final String NOT_EQUAL = " <> ";
	private static final String LIKE = " LIKE ";
	private static final String NOT_LIKE = " NOT LIKE ";
	private static final String ESCAPE = " ESCAPE '" + ESCAPE_CHAR + "'";
	private static final String LESS_THAN = " < ";
	private static final String LESS_THAN_OR_EQUAL = " <= ";
	private static final String GREATER_THAN = " > ";
	private static final String GREATER_THAN_OR_EQUAL = " >= ";
	private static final String PLACEHOLDER = "?";
	private static final String PLACEHOLDER_UPPER = "UPPER(?)";

	private final @Nullable T value;

	SingleValueColumnCondition(Column<T> column, @Nullable T value, Operator operator) {
		this(column, value, operator, true, false);
	}

	SingleValueColumnCondition(Column<T> column, @Nullable T value, Operator operator,
														 boolean caseSensitive, boolean wildcard) {
		super(column, operator, value == null ? emptyList() : singletonList(value), caseSensitive, wildcard);
		validateOperator(operator);
		this.value = validateOperand(value);
		if (wildcard && value instanceof String) {
			validatePattern((String) value);
		}
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof SingleValueColumnCondition)) {
			return false;
		}
		if (!super.equals(object)) {
			return false;
		}
		SingleValueColumnCondition<?> that = (SingleValueColumnCondition<?>) object;
		return Objects.equals(value, that.value);
	}

	@Override
	public int hashCode() {
		return Objects.hash(super.hashCode(), value);
	}

	@Override
	public String toString() {
		return "SingleValueColumnCondition{" +
						"column=" + column() +
						", operator=" + operator() +
						", wildcard=" + wildcard() +
						", value=" + value +
						", caseSensitive=" + caseSensitive() + "}";
	}

	@Override
	protected String string(String columnExpression) {
		switch (operator()) {
			case EQUAL:
				return equalString(columnExpression);
			case NOT_EQUAL:
				return notEqualString(columnExpression);
			case LESS_THAN:
				return identifier(columnExpression) + LESS_THAN + placeholder();
			case LESS_THAN_OR_EQUAL:
				return identifier(columnExpression) + LESS_THAN_OR_EQUAL + placeholder();
			case GREATER_THAN:
				return identifier(columnExpression) + GREATER_THAN + placeholder();
			case GREATER_THAN_OR_EQUAL:
				return identifier(columnExpression) + GREATER_THAN_OR_EQUAL + placeholder();
			default:
				throw new IllegalStateException("Unsupported single value operator: " + operator());
		}
	}

	private String equalString(String columnExpression) {
		if (value == null) {
			return columnExpression + IS_NULL;
		}
		if (wildcard()) {
			return identifier(columnExpression) + LIKE + placeholder() + ESCAPE;
		}

		return identifier(columnExpression) + EQUAL + placeholder();
	}

	private String notEqualString(String columnExpression) {
		if (value == null) {
			return columnExpression + IS_NOT_NULL;
		}
		if (wildcard()) {
			return identifier(columnExpression) + NOT_LIKE + placeholder() + ESCAPE;
		}

		return identifier(columnExpression) + NOT_EQUAL + placeholder();
	}

	private String identifier(String columnExpression) {
		return caseInsensitiveStringOrCharacter() ? "UPPER(" + columnExpression + ")" : columnExpression;
	}

	private String placeholder() {
		return caseInsensitiveStringOrCharacter() ? PLACEHOLDER_UPPER : PLACEHOLDER;
	}

	private boolean caseInsensitiveStringOrCharacter() {
		return !caseSensitive() && (column().type().isString() || column().type().isCharacter());
	}

	private @Nullable T validateOperand(@Nullable T value) {
		if (value == null && operator() != Operator.EQUAL && operator() != Operator.NOT_EQUAL) {
			throw new IllegalArgumentException("Operator: " + operator() + " does not support a null value");
		}

		return value;
	}

	static String escape(String value) {
		requireNonNull(value);
		StringBuilder escaped = new StringBuilder(value.length());
		for (int i = 0; i < value.length(); i++) {
			char character = value.charAt(i);
			if (escapable(character)) {
				escaped.append(ESCAPE_CHAR);
			}
			escaped.append(character);
		}

		return escaped.toString();
	}

	static String pattern(String text) {
		requireNonNull(text);
		StringBuilder pattern = new StringBuilder(text.length());
		for (int i = 0; i < text.length(); i++) {
			char character = text.charAt(i);
			if (character != WILDCARD_MULTIPLE && escapable(character)) {
				pattern.append(ESCAPE_CHAR);
			}
			pattern.append(character);
		}

		return pattern.toString();
	}

	// Some databases refuse an escape character before any other character, others take that character as itself
	private static void validatePattern(String pattern) {
		for (int i = 0; i < pattern.length(); i++) {
			if (pattern.charAt(i) == ESCAPE_CHAR) {
				if (i == pattern.length() - 1 || !escapable(pattern.charAt(i + 1))) {
					throw new IllegalArgumentException("The escape character '" + ESCAPE_CHAR + "' must be followed by '" + WILDCARD_MULTIPLE +
									"', '" + WILDCARD_SINGLE + "' or '" + ESCAPE_CHAR + "' in a 'like' pattern: " + pattern);
				}
				i++;
			}
		}
	}

	private static boolean escapable(char character) {
		return character == WILDCARD_MULTIPLE || character == WILDCARD_SINGLE || character == ESCAPE_CHAR;
	}

	private static void validateOperator(Operator operator) {
		switch (operator) {
			case EQUAL:
			case NOT_EQUAL:
			case LESS_THAN:
			case LESS_THAN_OR_EQUAL:
			case GREATER_THAN:
			case GREATER_THAN_OR_EQUAL:
				break;
			default:
				throw new IllegalArgumentException("Unsupported single value operator: " + operator);
		}
	}
}
