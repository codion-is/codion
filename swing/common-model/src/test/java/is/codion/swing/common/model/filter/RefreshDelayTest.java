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
package is.codion.swing.common.model.filter;

import is.codion.common.model.CancelException;
import is.codion.common.model.filter.FilterModel.Refresher;

import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static java.util.Collections.synchronizedList;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The asynchronous refresh path only runs where a dispatch context is bound, which in this build means
 * here, where SwingDispatcher is on the classpath - common-model's own tests resolve
 * Dispatcher.SYNCHRONOUS and take the synchronous path.
 */
public final class RefreshDelayTest {

	@Test
	void burstResultsInOneFetch() throws Exception {
		AtomicInteger fetches = new AtomicInteger();
		CountDownLatch refreshed = new CountDownLatch(1);
		AtomicReference<Collection<String>> result = new AtomicReference<>();
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> {
							fetches.incrementAndGet();

							return singletonList("a");
						})
						.onResult(items -> {
							result.set(items);
							refreshed.countDown();
						})
						.build();
		refresher.delay().set(100);

		SwingUtilities.invokeAndWait(() -> {
			//ten refreshes well inside the window, each replacing the one waiting
			for (int i = 0; i < 10; i++) {
				refresher.refresh();
			}
			//under way from the moment the first was asked for, not only once fetching
			assertTrue(refresher.active().is());
		});

		assertTrue(refreshed.await(10, SECONDS));
		assertEquals(singletonList("a"), result.get());
		assertEquals(1, fetches.get());
		SwingUtilities.invokeAndWait(() -> assertFalse(refresher.active().is()));
	}

	@Test
	void oneFetchAtATime() throws Exception {
		CountDownLatch blocked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch refreshed = new CountDownLatch(1);
		AtomicInteger fetches = new AtomicInteger();
		AtomicBoolean interrupted = new AtomicBoolean();
		AtomicReference<Collection<String>> result = new AtomicReference<>();
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> {
							if (fetches.incrementAndGet() == 1) {
								blocked.countDown();
								try {
									release.await(10, SECONDS);
								}
								catch (InterruptedException e) {
									interrupted.set(true);
								}

								return singletonList("superseded");
							}

							return singletonList("latest");
						})
						.onResult(items -> {
							result.set(items);
							refreshed.countDown();
						})
						.build();
		SwingUtilities.invokeAndWait(refresher::refresh);
		assertTrue(blocked.await(10, SECONDS));
		//a burst while it runs, each replacing the one before, none fetching yet, each its own dispatch
		for (int i = 0; i < 5; i++) {
			SwingUtilities.invokeAndWait(refresher::refresh);
		}
		assertEquals(1, fetches.get());
		SwingUtilities.invokeAndWait(() -> assertTrue(refresher.active().is()));
		release.countDown();
		assertTrue(refreshed.await(10, SECONDS));
		//the one running left to finish, then the last, its result delivered, the one running's discarded
		assertFalse(interrupted.get());
		assertEquals(2, fetches.get());
		assertEquals(singletonList("latest"), result.get());
		SwingUtilities.invokeAndWait(() -> assertFalse(refresher.active().is()));
	}

	@Test
	void supersededBeforeFetchingDoesNotFetch() throws Exception {
		AtomicInteger fetches = new AtomicInteger();
		CountDownLatch refreshed = new CountDownLatch(1);
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> {
							fetches.incrementAndGet();

							return singletonList("a");
						})
						.onResult(items -> refreshed.countDown())
						.build();
		//both in one dispatch, the first unable to get past its start until this ends
		SwingUtilities.invokeAndWait(() -> {
			refresher.refresh();
			refresher.refresh();
		});
		assertTrue(refreshed.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> {});
		assertEquals(1, fetches.get());
	}

	@Test
	void waitingRefreshRunsAfterTheOneRunningFails() throws Exception {
		CountDownLatch blocked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch refreshed = new CountDownLatch(1);
		AtomicInteger fetches = new AtomicInteger();
		AtomicInteger exceptions = new AtomicInteger();
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> {
							if (fetches.incrementAndGet() == 1) {
								blocked.countDown();
								try {
									release.await(10, SECONDS);
								}
								catch (InterruptedException e) {
									Thread.currentThread().interrupt();
								}
								throw new IllegalStateException("Superseded, nothing to say");
							}

							return singletonList("latest");
						})
						.onResult(items -> refreshed.countDown())
						.onException(exception -> exceptions.incrementAndGet())
						.build();
		SwingUtilities.invokeAndWait(refresher::refresh);
		assertTrue(blocked.await(10, SECONDS));
		SwingUtilities.invokeAndWait(refresher::refresh);
		release.countDown();
		assertTrue(refreshed.await(10, SECONDS));
		assertEquals(2, fetches.get());
		assertEquals(0, exceptions.get());
	}

	@Test
	void restart() throws Exception {
		CountDownLatch blocked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch refreshed = new CountDownLatch(1);
		AtomicInteger prepared = new AtomicInteger();
		AtomicInteger fetches = new AtomicInteger();
		List<Collection<String>> results = synchronizedList(new ArrayList<>());
		List<Boolean> active = synchronizedList(new ArrayList<>());
		Refresher<String> refresher = Refresher.<String>builder()
						.source(() -> {
							String based = "prepared " + prepared.incrementAndGet();

							return () -> {
								int fetch = fetches.incrementAndGet();
								if (fetch == 1) {
									blocked.countDown();
									try {
										release.await(10, SECONDS);
									}
									catch (InterruptedException e) {
										Thread.currentThread().interrupt();
									}
								}

								return singletonList(based + ", fetch " + fetch);
							};
						})
						.build();
		refresher.active().addConsumer(active::add);
		//nothing under way
		SwingUtilities.invokeAndWait(refresher::restart);
		SwingUtilities.invokeAndWait(() -> refresher.refresh(items -> {
			results.add(items);
			refreshed.countDown();
		}));
		assertTrue(blocked.await(10, SECONDS));
		//more than once while the same fetch runs, which is fetching once more
		SwingUtilities.invokeAndWait(refresher::restart);
		SwingUtilities.invokeAndWait(refresher::restart);
		release.countDown();
		assertTrue(refreshed.await(10, SECONDS));
		//done, so nothing under way
		SwingUtilities.invokeAndWait(refresher::restart);
		Thread.sleep(100);
		SwingUtilities.invokeAndWait(() -> {});
		assertEquals(singletonList(singletonList("prepared 1, fetch 2")), results);
		assertEquals(2, fetches.get());
		assertEquals(List.of(true, false), active);
	}

	@Test
	void restartRefreshStartedByActiveListener() throws Exception {
		CountDownLatch blocked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch refreshed = new CountDownLatch(2);
		AtomicInteger fetches = new AtomicInteger();
		List<Collection<String>> results = synchronizedList(new ArrayList<>());
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> {
							int fetch = fetches.incrementAndGet();
							if (fetch == 2) {
								blocked.countDown();
								try {
									release.await(10, SECONDS);
								}
								catch (InterruptedException e) {
									Thread.currentThread().interrupt();
								}
							}

							return singletonList("fetch " + fetch);
						})
						.onResult(items -> {
							results.add(items);
							refreshed.countDown();
						})
						.build();
		//the next one started before the result of the first is delivered
		AtomicBoolean next = new AtomicBoolean(true);
		refresher.active().addConsumer(active -> {
			if (!active && next.getAndSet(false)) {
				refresher.refresh();
			}
		});
		SwingUtilities.invokeAndWait(refresher::refresh);
		assertTrue(blocked.await(10, SECONDS));
		SwingUtilities.invokeAndWait(refresher::restart);
		release.countDown();
		assertTrue(refreshed.await(10, SECONDS));
		assertEquals(asList(singletonList("fetch 1"), singletonList("fetch 3")), results);
	}

	@Test
	void restartWhereNoDispatchContextIsBound() throws Exception {
		CountDownLatch blocked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch refreshed = new CountDownLatch(1);
		AtomicInteger fetches = new AtomicInteger();
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> {
							fetches.incrementAndGet();
							blocked.countDown();
							try {
								release.await(10, SECONDS);
							}
							catch (InterruptedException e) {
								Thread.currentThread().interrupt();
							}

							return singletonList("a");
						})
						.onResult(items -> refreshed.countDown())
						.build();
		SwingUtilities.invokeAndWait(refresher::refresh);
		assertTrue(blocked.await(10, SECONDS));
		//on this thread, so the refresh carries on
		refresher.restart();
		release.countDown();
		assertTrue(refreshed.await(10, SECONDS));
		assertEquals(1, fetches.get());
	}

	@Test
	void fetchCancellingItself() throws Exception {
		CountDownLatch blocked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch refreshed = new CountDownLatch(1);
		AtomicInteger fetches = new AtomicInteger();
		AtomicInteger callbacks = new AtomicInteger();
		CountDownLatch inactive = new CountDownLatch(1);
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> {
							switch (fetches.incrementAndGet()) {
								case 1:
									throw new CancelException();
								case 2:
									blocked.countDown();
									try {
										release.await(10, SECONDS);
									}
									catch (InterruptedException e) {
										Thread.currentThread().interrupt();
									}
									throw new CancelException();
								default:
									return singletonList("latest");
							}
						})
						.onException(exception -> callbacks.incrementAndGet())
						.build();
		refresher.result().addListener(callbacks::incrementAndGet);
		refresher.exception().addListener(callbacks::incrementAndGet);
		refresher.active().addConsumer(active -> {
			if (!active) {
				inactive.countDown();
			}
		});
		SwingUtilities.invokeAndWait(refresher::refresh);
		//neither refreshed nor failed, but no longer under way
		assertTrue(inactive.await(10, SECONDS));
		assertEquals(0, callbacks.get());
		//superseded this time, so the one waiting is still under way once it has cancelled itself
		SwingUtilities.invokeAndWait(refresher::refresh);
		assertTrue(blocked.await(10, SECONDS));
		List<Boolean> active = synchronizedList(new ArrayList<>());
		SwingUtilities.invokeAndWait(() -> {
			refresher.active().addConsumer(active::add);
			refresher.refresh(items -> refreshed.countDown());
		});
		release.countDown();
		assertTrue(refreshed.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> assertEquals(singletonList(false), active));
		assertEquals(3, fetches.get());
	}

	@Test
	void syncRefreshSupersedesTheOneWaiting() throws Exception {
		CountDownLatch blocked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		AtomicInteger fetches = new AtomicInteger();
		AtomicInteger waitingCallbacks = new AtomicInteger();
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> {
							if (fetches.incrementAndGet() == 1) {
								blocked.countDown();
								try {
									release.await(10, SECONDS);
								}
								catch (InterruptedException e) {
									Thread.currentThread().interrupt();
								}
							}

							return singletonList("a");
						})
						.build();
		SwingUtilities.invokeAndWait(refresher::refresh);
		assertTrue(blocked.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> refresher.refresh(items -> waitingCallbacks.incrementAndGet()));
		//no dispatch context bound on this thread, so this one is synchronous, not waiting for the one running
		AtomicReference<Collection<String>> result = new AtomicReference<>();
		refresher.refresh(result::set);
		assertEquals(singletonList("a"), result.get());
		assertEquals(2, fetches.get());
		release.countDown();
		Thread.sleep(100);
		SwingUtilities.invokeAndWait(() -> {});
		//the one waiting never started
		assertEquals(2, fetches.get());
		assertEquals(0, waitingCallbacks.get());
		SwingUtilities.invokeAndWait(() -> assertFalse(refresher.active().is()));
		//nor is the next held up
		CountDownLatch next = new CountDownLatch(1);
		SwingUtilities.invokeAndWait(() -> refresher.refresh(items -> next.countDown()));
		assertTrue(next.await(10, SECONDS));
	}

	@Test
	void waitingRefreshIsActive() throws Exception {
		CountDownLatch blocked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		AtomicInteger fetches = new AtomicInteger();
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> {
							if (fetches.incrementAndGet() == 1) {
								blocked.countDown();
								try {
									release.await(10, SECONDS);
								}
								catch (InterruptedException e) {
									Thread.currentThread().interrupt();
								}
							}

							return singletonList("a");
						})
						.build();
		SwingUtilities.invokeAndWait(refresher::refresh);
		assertTrue(blocked.await(10, SECONDS));
		//superseded by a synchronous one, so inactive with its fetch still running
		refresher.refresh();
		SwingUtilities.invokeAndWait(() -> assertFalse(refresher.active().is()));
		CountDownLatch refreshed = new CountDownLatch(1);
		SwingUtilities.invokeAndWait(() -> {
			refresher.refresh(items -> refreshed.countDown());
			//waiting for that fetch to end, under way all the same
			assertTrue(refresher.active().is());
		});
		release.countDown();
		assertTrue(refreshed.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> assertFalse(refresher.active().is()));
	}

	@Test
	void refreshWithoutDelayIsUnchanged() throws Exception {
		AtomicInteger fetches = new AtomicInteger();
		CountDownLatch refreshed = new CountDownLatch(1);
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> {
							fetches.incrementAndGet();

							return List.of("a");
						})
						.onResult(items -> refreshed.countDown())
						.build();
		assertEquals(0, refresher.delay().getOrThrow());

		//no wait, so active only goes on once the worker starts, as it always has
		SwingUtilities.invokeAndWait(refresher::refresh);

		assertTrue(refreshed.await(10, SECONDS));
		assertEquals(1, fetches.get());
	}

	@Test
	void aScheduledRefreshCancelledTooLateDoesNotStart() throws Exception {
		//cancelling the schedule is the optimisation, the identity check is the correctness: a scheduled
		//refresh the scheduler already picked up hands its start to the dispatch context, where it may
		//arrive behind a refresh that replaced it. Forced here by holding the dispatch thread past the
		//wait, so the start is queued before the second refresh replaces the first
		AtomicInteger fetches = new AtomicInteger();
		CountDownLatch refreshed = new CountDownLatch(1);
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> {
							fetches.incrementAndGet();

							return singletonList("a");
						})
						.onResult(items -> refreshed.countDown())
						.build();
		refresher.delay().set(1);

		SwingUtilities.invokeAndWait(() -> {
			refresher.refresh();
			try {
				Thread.sleep(100);//the scheduler fires and queues its start behind this
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			refresher.refresh();//replaces it, too late to cancel
		});

		assertTrue(refreshed.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> {});//drain anything still queued
		assertEquals(1, fetches.get());
	}

	@Test
	void syncRefreshSupersedesAWaitingOne() throws Exception {
		AtomicInteger fetches = new AtomicInteger();
		AtomicInteger delayedCallbacks = new AtomicInteger();
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> {
							fetches.incrementAndGet();

							return singletonList("a");
						})
						.build();
		refresher.delay().set(500);

		SwingUtilities.invokeAndWait(() -> refresher.refresh(items -> delayedCallbacks.incrementAndGet()));
		//no dispatch context bound on this thread, so this refresh is synchronous - and it supersedes
		//the one waiting, rather than leaving it to fetch and deliver after it
		refresher.refresh();
		assertEquals(1, fetches.get());

		Thread.sleep(1_000);//long past the wait
		SwingUtilities.invokeAndWait(() -> {});//drain anything that should not be there
		assertEquals(1, fetches.get());
		assertEquals(0, delayedCallbacks.get());
		SwingUtilities.invokeAndWait(() -> assertFalse(refresher.active().is()));
	}

	@Test
	void syncRefreshSupersedesAFetchInFlight() throws Exception {
		//the no-delay half: the asynchronous fetch is already under way when the synchronous one runs,
		//so cancelling the schedule can not help - the task identity has the final say
		CountDownLatch fetching = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		AtomicBoolean firstFetch = new AtomicBoolean(true);
		AtomicInteger asyncCallbacks = new AtomicInteger();
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> {
							if (firstFetch.getAndSet(false)) {
								fetching.countDown();
								try {
									release.await(10, SECONDS);
								}
								catch (InterruptedException e) {
									Thread.currentThread().interrupt();
								}
							}

							return singletonList("a");
						})
						.build();

		SwingUtilities.invokeAndWait(() -> refresher.refresh(items -> asyncCallbacks.incrementAndGet()));
		assertTrue(fetching.await(10, SECONDS));
		refresher.refresh();//synchronous, supersedes the fetch in flight
		release.countDown();
		Thread.sleep(200);
		SwingUtilities.invokeAndWait(() -> {});
		assertEquals(0, asyncCallbacks.get());
	}

	@Test
	void theLastCallbackWins() throws Exception {
		//a refresh superseded while waiting invokes no callbacks, as one superseded while fetching does not
		CountDownLatch refreshed = new CountDownLatch(1);
		AtomicInteger firstCallbacks = new AtomicInteger();
		AtomicInteger lastCallbacks = new AtomicInteger();
		Refresher<String> refresher = Refresher.<String>builder()
						.items(() -> singletonList("a"))
						.build();
		refresher.delay().set(100);

		SwingUtilities.invokeAndWait(() -> {
			refresher.refresh(items -> firstCallbacks.incrementAndGet());
			refresher.refresh(items -> {
				lastCallbacks.incrementAndGet();
				refreshed.countDown();
			});
		});

		assertTrue(refreshed.await(10, SECONDS));
		assertEquals(0, firstCallbacks.get());
		assertEquals(1, lastCallbacks.get());
	}
}
