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

import org.junit.jupiter.api.Test;

import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JTextField;
import javax.swing.JWindow;
import java.awt.Window;

import static is.codion.swing.common.ui.dialog.WindowNavigation.next;
import static org.junit.jupiter.api.Assertions.*;

public final class WindowNavigationTest {

	@Test
	void next_frameAndDialogs() {
		Frame frame = new Frame();
		assertNull(next(frame, 1));
		Dialog first = new Dialog(frame, false);
		Dialog second = new Dialog(frame, false);
		Dialog nested = new Dialog(first, false);
		// another application window, available when switching between windows
		new Dialog(new Frame(), false);

		assertSame(first, next(frame, 1));
		assertSame(nested, next(first, 1));
		assertSame(second, next(nested, 1));
		assertSame(frame, next(second, 1));

		assertSame(second, next(frame, -1));
		assertSame(nested, next(second, -1));
		assertSame(first, next(nested, -1));
		assertSame(frame, next(first, -1));
	}

	@Test
	void next_unavailable() {
		Frame frame = new Frame();
		Dialog closed = new Dialog(frame, false);
		Dialog unfocusable = new Dialog(frame, false);
		unfocusable.setFocusableWindowState(false);
		Popup popup = new Popup(frame);
		popup.add(new JTextField());
		popup.pack();
		assertTrue(popup.isFocusableWindow());
		closed.showing = false;
		assertNull(next(frame, 1));

		Dialog open = new Dialog(frame, false);
		assertSame(open, next(frame, 1));
		assertSame(frame, next(open, 1));

		frame.showing = false;
		assertNull(next(open, 1));
		closed.showing = true;
		assertSame(closed, next(open, 1));
	}

	@Test
	void next_modal() {
		Frame frame = new Frame();
		new Dialog(frame, false);
		Dialog modal = new Dialog(frame, true);
		// the rest is blocked
		assertNull(next(modal, 1));

		Dialog owned = new Dialog(modal, false);
		assertSame(owned, next(modal, 1));
		assertSame(modal, next(owned, 1));
		assertSame(modal, next(owned, -1));
	}

	private static final class Frame extends JFrame {

		private boolean showing = true;

		@Override
		public boolean isShowing() {
			return showing;
		}
	}

	private static final class Popup extends JWindow {

		private Popup(Window owner) {
			super(owner);
		}

		@Override
		public boolean isShowing() {
			return true;
		}

		@Override
		public boolean isVisible() {
			return true;
		}
	}

	private static final class Dialog extends JDialog {

		private boolean showing = true;

		private Dialog(Window owner, boolean modal) {
			super(owner);
			setModal(modal);
		}

		@Override
		public boolean isShowing() {
			return showing;
		}
	}
}
