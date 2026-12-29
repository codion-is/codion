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
 * Copyright (c) 2020 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.common.ui.dialog;

import is.codion.swing.common.ui.control.CommandControl;
import is.codion.swing.common.ui.control.ControlKey;
import is.codion.swing.common.ui.dialog.ActionDialogBuilder.ActionDialogComponentStep;
import is.codion.swing.common.ui.dialog.OkCancelDialogBuilder.OkCancelDialogComponentStep;

import static is.codion.swing.common.ui.key.KeyEvents.MENU_SHORTCUT_MASK;
import static is.codion.swing.common.ui.key.KeyEvents.keyStroke;
import static java.awt.event.InputEvent.SHIFT_DOWN_MASK;
import static java.awt.event.KeyEvent.VK_F6;

/**
 * A utility class for displaying Dialogs.
 * <p>{@link ControlKeys} moves the focus between a window and the non-modal dialogs it owns,
 * which are not always available when switching between windows using the keys of the desktop.
 * @see is.codion.swing.common.ui.component.Components
 */
public final class Dialogs {

	/**
	 * The keys for moving the focus between a window and the dialogs it owns, in the order they were created.
	 * Within a modal dialog these include only that dialog and the ones it owns.
	 * <p>The keys are available in every window, once a dialog has been built, unless the focused component
	 * or its window has another use for them. Changing a default key stroke takes effect immediately.
	 */
	public static final class ControlKeys {

		/**
		 * Moves the focus to the next window.<br>
		 * Default key stroke: CTRL-F6
		 */
		public static final ControlKey<CommandControl> NEXT_WINDOW = CommandControl.key("nextWindow", keyStroke(VK_F6, MENU_SHORTCUT_MASK));
		/**
		 * Moves the focus to the previous window.<br>
		 * Default key stroke: CTRL-SHIFT-F6
		 */
		public static final ControlKey<CommandControl> PREVIOUS_WINDOW = CommandControl.key("previousWindow", keyStroke(VK_F6, MENU_SHORTCUT_MASK | SHIFT_DOWN_MASK));

		private ControlKeys() {}
	}

	private Dialogs() {}

	/**
	 * @return a new {@link ComponentDialogBuilder} instance.
	 */
	public static ComponentDialogBuilder builder() {
		return new DefaultComponentDialogBuilder();
	}

	/**
	 * @return a new {@link ProgressDialog.Builder} instance.
	 */
	public static ProgressDialog.Builder progress() {
		return new ProgressDialog.DefaultBuilder();
	}

	/**
	 * @return a {@link ProgressWorkerDialogBuilder.BuilderFactory}
	 */
	public static ProgressWorkerDialogBuilder.BuilderFactory progressWorker() {
		return DefaultProgressWorkerDialogBuilder.BUILDER_FACTORY;
	}

	/**
	 * @return a new login dialog builder
	 */
	public static LoginDialogBuilder login() {
		return new DefaultLoginDialogBuilder();
	}

	/**
	 * @return a new exception dialog builder
	 */
	public static ExceptionDialogBuilder exception() {
		return new DefaultExceptionDialogBuilder();
	}

	/**
	 * @return a new {@link SelectionDialogBuilderFactory}
	 */
	public static SelectionDialogBuilderFactory select() {
		return DefaultSelectionDialogBuilderFactory.INSTANCE;
	}

	/**
	 * @return a {@link OkCancelDialogComponentStep} instance
	 */
	public static OkCancelDialogComponentStep okCancel() {
		return DefaultOkCancelDialogBuilder.OK_CANCEL_COMPONENT;
	}

	/**
	 * @return a {@link ActionDialogComponentStep} instance
	 */
	public static ActionDialogComponentStep action() {
		return DefaultActionDialogBuilder.ACTION_COMPONENT;
	}

	/**
	 * @return a new {@link CalendarDialogBuilder}
	 */
	public static CalendarDialogBuilder calendar() {
		return new DefaultCalendarDialogBuilder();
	}

	/**
	 * @return a {@link InputDialogBuilder.ComponentStep} for an input dialog
	 */
	public static InputDialogBuilder.ComponentStep input() {
		return DefaultInputDialogBuilder.COMPONENT;
	}
}
