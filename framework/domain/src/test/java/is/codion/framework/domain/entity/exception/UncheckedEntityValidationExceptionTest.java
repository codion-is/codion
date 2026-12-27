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

import is.codion.framework.domain.TestDomain.Employee;

import org.junit.jupiter.api.Test;

import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

public final class UncheckedEntityValidationExceptionTest {

	@Test
	void test() {
		UncheckedEntityValidationException general = new UncheckedEntityValidationException("Already booked");
		assertEquals("Already booked", general.getMessage());
		assertEquals("Already booked", general.getCause().getMessage());
		assertTrue(general.getCause().exceptions().isEmpty());

		EntityValidationException cause = new EntityValidationException(singletonList(
						new AttributeValidationException(Employee.NAME, "name", "Already taken")));
		UncheckedEntityValidationException attribute = new UncheckedEntityValidationException(cause);
		assertEquals("Already taken", attribute.getMessage());
		assertSame(cause, attribute.getCause());

		assertThrows(NullPointerException.class, () -> new UncheckedEntityValidationException((String) null));
		assertThrows(NullPointerException.class, () -> new UncheckedEntityValidationException((EntityValidationException) null));
	}
}
