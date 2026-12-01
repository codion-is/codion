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
package is.codion.framework.db.local;

import is.codion.common.utilities.user.User;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.db.local.TestDomain.Department;
import is.codion.framework.domain.DomainType;

import org.junit.jupiter.api.Test;

import static is.codion.framework.domain.entity.condition.Condition.all;
import static org.junit.jupiter.api.Assertions.*;

public final class EntityConnectionBuilderTest {

	private static final User UNIT_TEST_USER =
					User.parse(System.getProperty("codion.test.user", "scott:tiger"));

	@Test
	void builder() {
		EntityConnection.CLIENT_CONNECTION_TYPE.set(EntityConnection.CONNECTION_TYPE_LOCAL);
		try (EntityConnection connection = EntityConnection.builder()
						.domain(new TestDomain())
						.clientType(EntityConnectionBuilderTest.class.getSimpleName())
						.user(UNIT_TEST_USER)
						.build()) {
			assertTrue(connection.connected());
			assertNotNull(connection.entities().definition(Department.TYPE));
			assertFalse(connection.select(all(Department.TYPE)).isEmpty());

			//close is terminal, and closing again via try-with-resources has no effect
			connection.close();
			assertFalse(connection.connected());
			assertThrows(IllegalStateException.class, () -> connection.select(all(Department.TYPE)));
		}
		finally {
			EntityConnection.CLIENT_CONNECTION_TYPE.remove();
		}
	}

	@Test
	void domainNotFound() {
		// neither supplied nor registered, the domain's module not on the classpath for example
		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> LocalEntityConnection.builder()
						.domain(DomainType.domainType("EntityConnectionBuilderTest.unregistered"))
						.user(UNIT_TEST_USER)
						.build());
		assertTrue(exception.getMessage().contains("EntityConnectionBuilderTest.unregistered"), exception.getMessage());
		assertTrue(exception.getMessage().contains("META-INF/services/is.codion.framework.domain.Domain"), exception.getMessage());
	}

	@Test
	void invalidQueryTimeout() throws Exception {
		//so that the connection is re-established the moment it has gone bad
		EntityConnection.VALIDITY_CHECK_INTERVAL.set(0L);
		try (LocalEntityConnection connection = LocalEntityConnection.builder()
						.domain(new TestDomain())
						.user(UNIT_TEST_USER)
						.queryTimeout(30)
						.build()) {
			assertThrows(IllegalArgumentException.class, () -> connection.queryTimeout(-1));
			assertEquals(30, connection.queryTimeout());
			assertThrows(IllegalArgumentException.class, () -> connection.iteratorBufferSize(0));
			assertEquals(LocalEntityConnection.ITERATOR_BUFFER_SIZE.getOrThrow(), connection.iteratorBufferSize());
			//re-applied to each underlying connection, which a refused value kept would fail to establish
			connection.connection().close();
			assertFalse(connection.select(all(Department.TYPE)).isEmpty());
		}
		finally {
			EntityConnection.VALIDITY_CHECK_INTERVAL.remove();
		}
	}

	@Test
	void settings() throws Exception {
		EntityConnection.VALIDITY_CHECK_INTERVAL.set(0L);
		try (LocalEntityConnection connection = LocalEntityConnection.builder()
						.domain(new TestDomain())
						.user(UNIT_TEST_USER)
						.build()) {
			//a setting is kept for the underlying connections to come, establishing one is not needed in order to set it
			connection.connection().close();
			connection.queryTimeout(10);
			connection.optimisticLocking(false);
			connection.limitReferenceDepth(false);
			connection.iteratorBufferSize(10);
			assertFalse(connection.connected());

			//each applied to the connection established by the next operation
			assertFalse(connection.select(all(Department.TYPE)).isEmpty());
			assertTrue(connection.connected());
			LocalEntityConnection underlying = ((ManagedLocalEntityConnection) connection).local();
			assertEquals(10, underlying.queryTimeout());
			assertFalse(underlying.optimisticLocking());
			assertFalse(underlying.limitReferenceDepth());
			assertEquals(10, underlying.iteratorBufferSize());

			//and to the one established
			connection.queryTimeout(20);
			assertEquals(20, underlying.queryTimeout());

			//nor does setting one on a closed connection fail
			connection.close();
			connection.queryTimeout(30);
			assertEquals(30, connection.queryTimeout());
		}
		finally {
			EntityConnection.VALIDITY_CHECK_INTERVAL.remove();
		}
	}
}
