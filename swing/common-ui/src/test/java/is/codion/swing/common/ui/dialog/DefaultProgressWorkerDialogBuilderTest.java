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
package is.codion.swing.common.ui.dialog;

import is.codion.common.model.worker.Worker.Task;
import is.codion.swing.common.ui.control.Control;
import is.codion.swing.common.ui.dialog.DefaultProgressWorkerDialogBuilder.InputBlocker;
import is.codion.swing.common.ui.key.KeyEvents;

import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLayeredPane;
import javax.swing.JRootPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.Container;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowFocusListener;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;

import static java.util.Arrays.asList;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;

public final class DefaultProgressWorkerDialogBuilderTest {

	private static final int BLOCKING_LAYER = JLayeredPane.DRAG_LAYER + 1;

	@Test
	void inputBlocker() throws Exception {
		// input reached the owner of a modal progress dialog until the dialog showed, after SHOW_DELAY
		SwingUtilities.invokeAndWait(() -> {
			KeyboardFocusManager focusManager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
			List<Character> reached = new ArrayList<>();
			// a key reaches a component only while it is showing, so the dispatchers after the blockers tell
			KeyEventDispatcher last = event -> {
				reached.add(event.getKeyChar());
				return false;
			};
			JTextField field = new JTextField();
			// never made visible
			JFrame frame = new JFrame();
			try {
				frame.add(field);
				JRootPane rootPane = frame.getRootPane();
				rootPane.setSize(200, 100);
				rootPane.doLayout();
				frame.getContentPane().doLayout();
				JLayeredPane layeredPane = frame.getLayeredPane();
				focusManager.addKeyEventDispatcher(last);
				type(field, 'a');
				assertSame(field, SwingUtilities.getDeepestComponentAt(rootPane, 50, 20));

				InputBlocker first = new InputBlocker(frame);
				InputBlocker second = new InputBlocker(frame);
				first.block();
				second.block();
				// moved behind the blockers, the dispatchers called in the order added
				focusManager.removeKeyEventDispatcher(last);
				focusManager.addKeyEventDispatcher(last);
				type(field, 'b');
				assertEquals(2, layeredPane.getComponentsInLayer(BLOCKING_LAYER).length);
				assertNotSame(field, SwingUtilities.getDeepestComponentAt(rootPane, 50, 20));

				// unblocked out of order, each removing only its own
				first.unblock();
				assertFalse(first.blocking());
				assertEquals(1, layeredPane.getComponentsInLayer(BLOCKING_LAYER).length);
				type(field, 'c');
				assertNotSame(field, SwingUtilities.getDeepestComponentAt(rootPane, 50, 20));

				second.unblock();
				assertEquals(0, layeredPane.getComponentsInLayer(BLOCKING_LAYER).length);
				type(field, 'd');
				assertSame(field, SwingUtilities.getDeepestComponentAt(rootPane, 50, 20));
				// a second unblock does nothing
				second.unblock();
				assertEquals(asList('a', 'd'), reached);
			}
			finally {
				focusManager.removeKeyEventDispatcher(last);
				frame.dispose();
			}
		});
	}

	@Test
	void mouseBlockedInEveryWindow() throws Exception {
		// a modal dialog in front of the owner took clicks until the progress dialog showed
		SwingUtilities.invokeAndWait(() -> {
			// none of them made visible
			JFrame owner = new JFrame();
			JDialog showing = new JDialog(owner) {
				@Override
				public boolean isShowing() {
					return true;
				}
			};
			JDialog hidden = new JDialog(owner);
			InputBlocker blocker = new InputBlocker(owner);
			try {
				blocker.block();
				assertEquals(1, owner.getLayeredPane().getComponentsInLayer(BLOCKING_LAYER).length);
				assertEquals(1, showing.getLayeredPane().getComponentsInLayer(BLOCKING_LAYER).length);
				assertEquals(0, hidden.getLayeredPane().getComponentsInLayer(BLOCKING_LAYER).length);
				blocker.unblock();
				assertEquals(0, owner.getLayeredPane().getComponentsInLayer(BLOCKING_LAYER).length);
				assertEquals(0, showing.getLayeredPane().getComponentsInLayer(BLOCKING_LAYER).length);
			}
			finally {
				blocker.unblock();
				owner.dispose();
			}
		});
	}

	@Test
	void inputBlockedOnceExecuted() throws Exception {
		// a second key press, queued before the task started, executed it again
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch done = new CountDownLatch(1);
		JLayeredPane[] layeredPane = new JLayeredPane[1];
		try {
			SwingUtilities.invokeAndWait(() -> {
				// never made visible, nor the dialog
				JFrame frame = new JFrame();
				layeredPane[0] = frame.getLayeredPane();
				Task task = release::await;
				new DefaultProgressWorkerDialogBuilder<>(task)
								.owner(frame)
								.delay(60_000, 0)
								.onSuccess(done::countDown)
								.execute();
				assertEquals(1, layeredPane[0].getComponentsInLayer(BLOCKING_LAYER).length);
			});
			SwingUtilities.invokeAndWait(() -> assertEquals(1, layeredPane[0].getComponentsInLayer(BLOCKING_LAYER).length));
		}
		finally {
			release.countDown();
		}
		assertTrue(done.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> assertEquals(0, layeredPane[0].getComponentsInLayer(BLOCKING_LAYER).length));
		// cancelled before it started
		SwingUtilities.invokeAndWait(() -> {
			Task task = () -> {};
			new DefaultProgressWorkerDialogBuilder<>(task)
							.owner(SwingUtilities.getWindowAncestor(layeredPane[0]))
							.delay(60_000, 0)
							.execute()
							.cancel();
		});
		SwingUtilities.invokeAndWait(() -> assertEquals(0, layeredPane[0].getComponentsInLayer(BLOCKING_LAYER).length));
	}

	@Test
	void executedAgain() throws Exception {
		List<JDialog> dialogs = new ArrayList<>();
		List<Exception> exceptions = new ArrayList<>();
		Semaphore handled = new Semaphore(0);
		Task task = () -> {
			throw new IllegalStateException("task");
		};
		// the dialog never shown
		ProgressWorkerDialogBuilder<?, ?> builder = new DefaultProgressWorkerDialogBuilder<>(task)
						.cancellable(true)
						.delay(60_000, 0)
						.onBuild(dialogs::add)
						.onException(exceptions::add)
						.onException(exception -> handled.release());
		for (int i = 1; i <= 2; i++) {
			int executed = i;
			SwingUtilities.invokeAndWait(builder::execute);
			assertTrue(handled.tryAcquire(10, SECONDS));
			SwingUtilities.invokeAndWait(() -> {
				assertEquals(executed, dialogs.size());
				assertEquals(executed, exceptions.size());
				assertEquals(1, buttons(dialogs.get(executed - 1).getContentPane()));
			});
		}
	}

	@Test
	void dialogOptions() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			List<JDialog> dialogs = new ArrayList<>();
			WindowFocusListener focusListener = new WindowAdapter() {};
			Task task = () -> {};
			// never shown
			new DefaultProgressWorkerDialogBuilder<>(task)
							.title("title")
							.location(new Point(42, 24))
							.undecorated(true)
							.windowFocusListener(focusListener)
							.keyEvent(KeyEvents.builder()
											.keyCode(KeyEvent.VK_F5)
											.condition(JComponent.WHEN_IN_FOCUSED_WINDOW)
											.action(Control.command(() -> {})))
							.delay(60_000, 0)
							.onBuild(dialogs::add)
							.execute();
			assertEquals(1, dialogs.size());
			JDialog dialog = dialogs.get(0);
			assertEquals("title", dialog.getTitle());
			assertEquals(new Point(42, 24), dialog.getLocation());
			assertTrue(dialog.isUndecorated());
			assertTrue(asList(dialog.getWindowFocusListeners()).contains(focusListener));
			assertNotNull(dialog.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0)));
		});
	}

	private static int buttons(Container container) {
		return Arrays.stream(container.getComponents())
						.mapToInt(component -> component instanceof JButton ? 1 : buttons((Container) component))
						.sum();
	}

	private static void type(JTextField field, char character) {
		field.dispatchEvent(new KeyEvent(field, KeyEvent.KEY_TYPED, System.currentTimeMillis(), 0, KeyEvent.VK_UNDEFINED, character));
	}
}
