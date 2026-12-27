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
package is.codion.common.reactive.observable;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

public final class AbstractObservableTest {

	@Test
	void changed() {
		Counter counter = new Counter();
		assertSame(counter.changed(), counter.changed());
		AtomicInteger changes = new AtomicInteger();
		Runnable listener = changes::incrementAndGet;
		assertTrue(counter.changed().addListener(listener));
		//already added
		assertFalse(counter.changed().addListener(listener));
		counter.set(1);
		assertEquals(1, changes.get());
		//notified, but not changed
		counter.set(1);
		assertEquals(1, changes.get());
		assertTrue(counter.changed().removeListener(listener));
		counter.set(2);
		assertEquals(1, changes.get());
	}

	@Test
	void nestedChange() {
		//a listener changing the value again, those after it hearing the new value alone
		Counter counter = new Counter();
		List<Integer> before = new ArrayList<>();
		List<Integer> after = new ArrayList<>();
		counter.addConsumer(before::add);
		counter.addConsumer(count -> {
			if (count == 1) {
				counter.set(2);
			}
		});
		counter.addConsumer(after::add);
		counter.set(1);
		assertEquals(asList(1, 2), before);
		assertEquals(singletonList(2), after);
	}

	private static final class Counter extends AbstractObservable<Integer> {

		private int count = 0;

		@Override
		public Integer get() {
			return count;
		}

		private void set(int count) {
			this.count = count;
			notifyListeners(count);
		}
	}
}
