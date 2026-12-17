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
package is.codion.framework.db.http;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Flow;

import static org.junit.jupiter.api.Assertions.assertEquals;

public final class StreamingTest {

	@Test
	void failureWhileSubscribing() {
		// the writer failing while the client is inside onSubscribe(), its onError() delivered once that returns
		Streaming streaming = new Streaming("http://localhost/", 0);
		IOException failure = new IOException("The writer failed");
		List<String> signals = new CopyOnWriteArrayList<>();
		streaming.subscribe(new Flow.Subscriber<ByteBuffer>() {
			@Override
			public void onSubscribe(Flow.Subscription subscription) {
				signals.add("onSubscribe");
				subscription.request(1);
				Thread writer = new Thread(() -> streaming.fail(failure));
				writer.start();
				try {
					writer.join();
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
				signals.add("onSubscribe returns");
			}

			@Override
			public void onNext(ByteBuffer item) {
				signals.add("onNext");
			}

			@Override
			public void onError(Throwable throwable) {
				signals.add("onError " + throwable.getMessage());
			}

			@Override
			public void onComplete() {
				signals.add("onComplete");
			}
		});
		assertEquals(List.of("onSubscribe", "onSubscribe returns", "onError The writer failed"), signals);
	}
}
