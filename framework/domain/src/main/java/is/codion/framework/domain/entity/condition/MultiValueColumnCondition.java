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

import java.io.Serial;
import java.util.Collection;

import static java.util.Objects.requireNonNull;

final class MultiValueColumnCondition<T> extends AbstractColumnCondition<T> {

	@Serial
	private static final long serialVersionUID = 1;

	// The most Oracle accepts in one list. Not fewer, H2 reading the whole table for lists joined by OR,
	// where it uses the index for one, and other databases taking longer the more lists there are
	private static final int IN_CLAUSE_LIMIT = 1_000;
	private static final String IN_PREFIX = " IN (";
	private static final String NOT_IN_PREFIX = " NOT IN (";

	MultiValueColumnCondition(Column<T> column, Collection<? extends T> values, Operator operator) {
		this(column, values, operator, true);
	}

	MultiValueColumnCondition(Column<T> column, Collection<? extends T> values, Operator operator,
														boolean caseSensitive) {
		super(column, operator, values, caseSensitive, false);
		if (values.isEmpty()) {
			throw new IllegalArgumentException("IN and NOT_IN conditions require at least one value");
		}
		for (Object value : values) {
			requireNonNull(value, "IN or NOT_IN condition values may not be null");
		}
		validateOperator(operator);
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) {
			return true;
		}
		if (!(object instanceof MultiValueColumnCondition)) {
			return false;
		}

		return super.equals(object);
	}

	@Override
	public int hashCode() {
		return super.hashCode();
	}

	@Override
	public String toString() {
		return "MultiValueColumnCondition{" +
						"column=" + column() +
						", operator=" + operator() +
						", values=" + values() +
						", caseSensitive=" + caseSensitive() + "}";
	}

	@Override
	protected String string(String columnExpression) {
		boolean notIn = operator() == Operator.NOT_IN;
		String identifier = columnExpression;
		boolean caseInsensitive = !caseSensitive() && (column().type().isString() || column().type().isCharacter());
		if (caseInsensitive) {
			identifier = "UPPER(" + identifier + ")";
		}
		String valuePlaceholder = caseInsensitive ? "UPPER(?)" : "?";

		return createInList(identifier, valuePlaceholder, values().size(), notIn);
	}

	private static String createInList(String columnIdentifier, String valuePlaceholder, int valueCount, boolean negated) {
		boolean exceedsLimit = valueCount > IN_CLAUSE_LIMIT;
		StringBuilder stringBuilder = new StringBuilder(exceedsLimit ? "(" : "")
						.append(columnIdentifier).append(negated ? NOT_IN_PREFIX : IN_PREFIX);
		int cnt = 1;
		for (int i = 0; i < valueCount; i++) {
			stringBuilder.append(valuePlaceholder);
			if (cnt++ == IN_CLAUSE_LIMIT && i < valueCount - 1) {
				stringBuilder.append(negated ? ") AND " : ") OR ").append(columnIdentifier).append(negated ? NOT_IN_PREFIX : IN_PREFIX);
				cnt = 1;
			}
			else if (i < valueCount - 1) {
				stringBuilder.append(", ");
			}
		}
		stringBuilder.append(")").append(exceedsLimit ? ")" : "");

		return stringBuilder.toString();
	}

	private static void validateOperator(Operator operator) {
		switch (operator) {
			case IN:
			case NOT_IN:
				break;
			default:
				throw new IllegalArgumentException("Unsupported multi value operator: " + operator);
		}
	}
}
