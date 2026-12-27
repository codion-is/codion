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
package is.codion.framework.domain.entity.exception;

import java.io.Serial;

import static java.util.Objects.requireNonNull;

/**
 * Wraps an {@link EntityValidationException}, for throwing it where a checked exception can not be, as when persisting
 * an entity turns out not to be possible, for a reason found in the database for example.
 */
public final class UncheckedEntityValidationException extends RuntimeException {

	@Serial
	private static final long serialVersionUID = 1;

	/**
	 * Wraps a new {@link EntityValidationException}, a general validation failure with the given message.
	 * @param message the message
	 */
	public UncheckedEntityValidationException(String message) {
		this(new EntityValidationException(message));
	}

	/**
	 * @param cause the exception to wrap
	 */
	public UncheckedEntityValidationException(EntityValidationException cause) {
		super(requireNonNull(cause).getMessage(), cause);
	}

	/**
	 * @return the {@link EntityValidationException} wrapped by this exception
	 */
	@Override
	public EntityValidationException getCause() {
		return (EntityValidationException) super.getCause();
	}
}
