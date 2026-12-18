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
package is.codion.swing.common.ui.component.table;

import org.junit.jupiter.api.Test;

import javax.swing.JTable;
import javax.swing.JTextField;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;

import static is.codion.swing.common.ui.component.Components.stringField;
import static java.awt.event.InputEvent.*;
import static java.awt.event.KeyEvent.KEY_PRESSED;
import static java.awt.event.KeyEvent.VK_A;
import static java.awt.event.MouseEvent.MOUSE_PRESSED;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class DefaultFilterTableCellEditorTest {

	private final JTable table = new JTable();

	@Test
	void cellEditable() {
		FilterTableCellEditor<JTextField, String> editor = FilterTableCellEditor.builder()
						.component(() -> stringField().buildValue())
						.build();
		// a key typed begins an edit, a capital included
		assertTrue(editor.isCellEditable(keyPressed(0, 'a')));
		assertTrue(editor.isCellEditable(keyPressed(SHIFT_DOWN_MASK, 'A')));
		// a shortcut does not
		assertFalse(editor.isCellEditable(keyPressed(CTRL_DOWN_MASK, 'a')));
		assertFalse(editor.isCellEditable(keyPressed(ALT_DOWN_MASK, 'a')));
		assertFalse(editor.isCellEditable(keyPressed(META_DOWN_MASK, 'a')));
		assertFalse(editor.isCellEditable(keyPressed(CTRL_DOWN_MASK | SHIFT_DOWN_MASK, 'A')));
		// a double click begins an edit, unless it extends or toggles the selection
		assertTrue(editor.isCellEditable(pressed(0, 2)));
		assertFalse(editor.isCellEditable(pressed(0, 1)));
		assertFalse(editor.isCellEditable(pressed(SHIFT_DOWN_MASK, 2)));
		assertFalse(editor.isCellEditable(pressed(CTRL_DOWN_MASK, 2)));
	}

	private KeyEvent keyPressed(int modifiers, char character) {
		return new KeyEvent(table, KEY_PRESSED, 0, modifiers, VK_A, character);
	}

	private MouseEvent pressed(int modifiers, int clickCount) {
		return new MouseEvent(table, MOUSE_PRESSED, 0, modifiers | BUTTON1_DOWN_MASK, 0, 0, clickCount, false, MouseEvent.BUTTON1);
	}
}
