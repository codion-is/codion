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
package is.codion.common.model.filter;

import is.codion.common.model.filter.FilterModel.ItemSource;
import is.codion.common.model.filter.FilterModel.Refresher;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.*;

public final class DefaultRefresherTest {

	@Test
	void withoutAnItemsSupplierNothingHappens() {
		//an ordinary configuration rather than a mis-built one, a combo box model built from a fixed
		//collection has no supplier - so a refresh is silent, not a failure
		AtomicInteger results = new AtomicInteger();
		AtomicInteger callbacks = new AtomicInteger();
		AtomicInteger exceptions = new AtomicInteger();
		Refresher<String> refresher = Refresher.<String>builder()
						.onResult(items -> results.incrementAndGet())
						.onException(exception -> exceptions.incrementAndGet())
						.build();
		refresher.result().addListener(results::incrementAndGet);

		assertDoesNotThrow(() -> refresher.refresh(items -> callbacks.incrementAndGet()));
		assertEquals(0, results.get());
		assertEquals(0, callbacks.get());
		assertEquals(0, exceptions.get());
		assertFalse(refresher.active().is());

		//and the same asynchronously, where it does not even reach the delay
		refresher.delay().set(60_000);
		assertDoesNotThrow(() -> refresher.refresh());
		assertFalse(refresher.active().is());
	}

	@Test
	void delayDefaultsToTheConfiguredValue() {
		assertEquals(0, Refresher.builder().items(() -> Collections.emptyList()).build().delay().getOrThrow());

		FilterModel.REFRESH_DELAY.set(250);
		try {
			assertEquals(250, Refresher.builder().items(() -> Collections.emptyList()).build().delay().getOrThrow());
		}
		finally {
			FilterModel.REFRESH_DELAY.set(0);
		}
	}

	@Test
	void delayRejectsNegative() {
		Refresher<String> refresher = Refresher.<String>builder().items(() -> Collections.emptyList()).build();
		assertThrows(IllegalArgumentException.class, () -> refresher.delay().set(-1));
		assertEquals(0, refresher.delay().getOrThrow());
		//null reverts to no delay rather than failing
		refresher.delay().clear();
		assertEquals(0, refresher.delay().getOrThrow());
	}

	@Test
	void syncRefreshIgnoresTheDelay() {
		//a synchronous refresh exists to be immediate and predictable, so it does not wait
		AtomicInteger supplierCalls = new AtomicInteger();
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> {
							supplierCalls.incrementAndGet();

							return asList("a", "b");
						})
						.build();
		refresher.async().set(false);
		refresher.delay().set(60_000);

		refresher.refresh();
		assertEquals(1, supplierCalls.get());
		assertFalse(refresher.active().is());
	}

	@Test
	void syncRefreshResultConsumerExceptionPropagatesNotRoutedToOnException() {
		//on the sync path a result consumer throwing must propagate to the caller, as it does on the
		//async path, rather than being caught and reported as a refresh failure via onException
		AtomicInteger onExceptionCalls = new AtomicInteger();
		RuntimeException consumerException = new RuntimeException("boom");
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> asList("a", "b"))
						.onResult(result -> {
							throw consumerException;
						})
						.onException(exception -> onExceptionCalls.incrementAndGet())
						.build();
		refresher.async().set(false);

		RuntimeException thrown = assertThrows(RuntimeException.class, refresher::refresh);
		assertSame(consumerException, thrown);
		assertEquals(0, onExceptionCalls.get());
		assertFalse(refresher.active().is());
	}

	@Test
	void syncRefreshItemsSupplierExceptionRoutedToOnException() {
		//an exception from the refresh itself (the items supplier) is a refresh failure and must reach onException
		AtomicInteger onExceptionCalls = new AtomicInteger();
		Refresher<String> refresher = Refresher.<String>builder()
						.items((Supplier<Collection<String>>) () -> {
							throw new RuntimeException();
						})
						.onException(exception -> onExceptionCalls.incrementAndGet())
						.build();
		refresher.async().set(false);

		assertDoesNotThrow(() -> refresher.refresh());
		assertEquals(1, onExceptionCalls.get());
		assertFalse(refresher.active().is());
	}

	@Test
	void itemSourcePreparedByEachRefresh() {
		List<String> steps = new ArrayList<>();
		AtomicInteger prepared = new AtomicInteger();
		ItemSource<String> source = () -> {
			//what the fetch is based on is read here
			int number = prepared.incrementAndGet();
			steps.add("prepare " + number);

			return () -> {
				steps.add("fetch " + number);

				return asList("item " + number);
			};
		};
		List<Collection<String>> results = new ArrayList<>();
		Refresher<String> refresher = Refresher.<String>builder()
						.source(source)
						.onResult(results::add)
						.build();
		refresher.async().set(false);
		refresher.refresh();
		refresher.refresh();
		assertEquals(asList("prepare 1", "fetch 1", "prepare 2", "fetch 2"), steps);
		assertEquals(asList(asList("item 1"), asList("item 2")), results);
		assertEquals(asList("item 3"), source.prepare().get());
	}

	@Test
	void itemSourcePrepareExceptionRoutedToOnException() {
		//a refresh which can not be prepared has failed, as one which can not be fetched
		List<Exception> exceptions = new ArrayList<>();
		AtomicInteger results = new AtomicInteger();
		ItemSource<String> source = () -> {
			throw new IllegalStateException("prepare failed");
		};
		Refresher<String> refresher = Refresher.<String>builder()
						.source(source)
						.onResult(result -> results.incrementAndGet())
						.onException(exceptions::add)
						.build();
		refresher.async().set(false);
		List<Exception> signalled = new ArrayList<>();
		refresher.exception().addConsumer(signalled::add);

		assertDoesNotThrow(() -> refresher.refresh());
		assertEquals(1, exceptions.size());
		assertEquals("prepare failed", exceptions.get(0).getMessage());
		assertEquals(exceptions, signalled);
		assertEquals(0, results.get());
		assertFalse(refresher.active().is());
		//rethrown by default, as an exception from the supplier is
		Refresher<String> rethrowing = Refresher.<String>builder()
						.source(source)
						.build();
		rethrowing.async().set(false);
		assertThrows(IllegalStateException.class, rethrowing::refresh);
		assertFalse(rethrowing.active().is());
	}
}
