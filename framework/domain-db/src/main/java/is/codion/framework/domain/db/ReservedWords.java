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
package is.codion.framework.domain.db;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import static java.util.Arrays.asList;

/**
 * The words not usable as the name of a column without quoting it on at least four of the ten databases supported,
 * as measured by selecting from a column of each name. Most are syntax errors, others silently another value,
 * {@code user} the name of the user on seven of them.
 */
final class ReservedWords {

	private static final Set<String> WORDS = new HashSet<>(asList(
					"add", "all", "alter", "and", "any", "as", "asc", "authorization", "between", "both", "by", "call", "cascade",
					"case", "cast", "char", "check", "collate", "column", "constraint", "continue", "convert", "create", "cross",
					"current", "current_date", "current_role", "current_schema", "current_time", "current_timestamp",
					"current_user", "cursor", "decimal", "declare", "default", "delete", "desc", "distinct", "double", "drop",
					"else", "end", "except", "exists", "false", "fetch", "float", "for", "foreign", "from", "full", "grant",
					"group", "having", "if", "in", "index", "inner", "insert", "integer", "intersect", "into", "is", "join",
					"key", "leading", "left", "like", "limit", "localtime", "localtimestamp", "natural", "not", "null", "of",
					"on", "option", "or", "order", "outer", "primary", "procedure", "read", "references", "restrict", "revoke",
					"right", "row", "rows", "select", "session_user", "set", "smallint", "some", "system_user", "table", "then",
					"to", "trailing", "trigger", "true", "union", "unique", "update", "user", "using", "values", "varchar",
					"varying", "when", "where", "window", "with"));

	private ReservedWords() {}

	/**
	 * @param identifier the identifier
	 * @return true if the given identifier is a reserved word, in upper or lower case
	 */
	static boolean reserved(String identifier) {
		return WORDS.contains(identifier.toLowerCase(Locale.ROOT));
	}
}
