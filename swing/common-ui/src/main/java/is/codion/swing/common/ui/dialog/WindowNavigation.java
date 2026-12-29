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

import is.codion.swing.common.ui.dialog.Dialogs.ControlKeys;

import org.jspecify.annotations.Nullable;

import java.awt.Component;
import java.awt.Dialog;
import java.awt.Frame;
import java.awt.KeyEventPostProcessor;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

import static java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager;
import static javax.swing.KeyStroke.getKeyStrokeForEvent;

/**
 * Moves the focus between a window and the dialogs it owns.
 * A post processor receives only the keys no component has consumed, so any other binding takes precedence.
 */
final class WindowNavigation implements KeyEventPostProcessor {

	private WindowNavigation() {}

	static void initialize() {
		getCurrentKeyboardFocusManager().addKeyEventPostProcessor(new WindowNavigation());
	}

	@Override
	public boolean postProcessKeyEvent(KeyEvent event) {
		Window active = getCurrentKeyboardFocusManager().getActiveWindow();
		if (event.isConsumed() || active == null) {
			return false;
		}
		Window window = null;
		if (getKeyStrokeForEvent(event).equals(ControlKeys.NEXT_WINDOW.defaultKeystroke().get())) {
			window = next(active, 1);
		}
		else if (getKeyStrokeForEvent(event).equals(ControlKeys.PREVIOUS_WINDOW.defaultKeystroke().get())) {
			window = next(active, -1);
		}
		if (window == null) {
			return false;
		}
		event.consume();
		focus(window);

		return true;
	}

	/**
	 * @param active the active window
	 * @param offset 1 for the next window, -1 for the previous one
	 * @return the window to focus, null in case there is no other
	 */
	static @Nullable Window next(Window active, int offset) {
		List<Window> windows = new ArrayList<>();
		addWindows(root(active), windows);
		if (windows.size() < 2) {
			return null;
		}

		return windows.get(Math.floorMod(windows.indexOf(active) + offset, windows.size()));
	}

	// The windows behind a modal dialog are blocked, so those available start with it
	private static Window root(Window window) {
		Window owner = window.getOwner();
		if (owner == null || (window instanceof Dialog && ((Dialog) window).isModal())) {
			return window;
		}

		return root(owner);
	}

	private static void addWindows(Window window, List<Window> windows) {
		if ((window instanceof Frame || window instanceof Dialog) && window.isShowing() && window.isFocusableWindow()) {
			windows.add(window);
		}
		for (Window owned : window.getOwnedWindows()) {
			addWindows(owned, windows);
		}
	}

	private static void focus(Window window) {
		window.toFront();
		// Requesting focus for the window itself would leave the component without it
		Component focusOwner = window.getMostRecentFocusOwner();
		(focusOwner == null ? window : focusOwner).requestFocus();
	}
}
