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

import is.codion.swing.common.ui.component.Components;
import is.codion.swing.common.ui.component.text.NumberField;
import is.codion.swing.common.ui.component.text.TemporalField;
import is.codion.swing.common.ui.component.text.TemporalInput;

import org.junit.jupiter.api.Test;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SpinnerListModel;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.time.LocalDate;

import static is.codion.swing.common.ui.component.Components.*;
import static java.awt.event.InputEvent.*;
import static java.awt.event.KeyEvent.KEY_PRESSED;
import static java.awt.event.KeyEvent.VK_A;
import static java.awt.event.MouseEvent.MOUSE_PRESSED;
import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.*;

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

	@Test
	void typedTextCommittedOnStop() {
		// a spinner only taking what is typed when it loses the focus
		FilterTableCellEditor<JSpinner, Integer> integer = FilterTableCellEditor.builder()
						.component(() -> integerSpinner().commitOnValidEdit(false).value(5).buildValue())
						.build();
		JTextField integerField = textField(integer);
		integerField.setText("17");
		assertEquals(5, integer.getCellEditorValue());
		assertTrue(integer.stopCellEditing());
		assertEquals(17, integer.getCellEditorValue());
		// no number, the edit left as it is
		integerField.setText("x");
		assertFalse(integer.stopCellEditing());
		assertEquals("x", integerField.getText());

		FilterTableCellEditor<JSpinner, String> list = FilterTableCellEditor.builder()
						.component(() -> Components.<String>listSpinner()
										.model(new SpinnerListModel(asList("one", "two")))
										.buildValue())
						.build();
		textField(list).setText("two");
		assertTrue(list.stopCellEditing());
		assertEquals("two", list.getCellEditorValue());

		// showing fewer decimals than the value has, which are kept when nothing was typed
		FilterTableCellEditor<JSpinner, Double> decimal = FilterTableCellEditor.builder()
						.component(() -> doubleSpinner().commitOnValidEdit(false).value(0.12345).buildValue())
						.build();
		assertTrue(textField(decimal).getText().length() < 7);
		assertTrue(decimal.stopCellEditing());
		assertEquals(0.12345, decimal.getCellEditorValue());

		// an editable combo box, an item typed or something else
		FilterTableCellEditor<JComboBox<String>, String> combo = FilterTableCellEditor.builder()
						.component(() -> Components.<String, DefaultComboBoxModel<String>>comboBox()
										.model(new DefaultComboBoxModel<>(new String[] {"one", "two"}))
										.editable(true)
										.buildValue())
						.build();
		JTextField comboField = (JTextField) combo.componentValue().component().getEditor().getEditorComponent();
		comboField.setText("two");
		assertTrue(combo.stopCellEditing());
		assertEquals("two", combo.getCellEditorValue());
		comboField.setText("three");
		assertTrue(combo.stopCellEditing());
		assertEquals("three", combo.getCellEditorValue());
	}

	private static JTextField textField(FilterTableCellEditor<JSpinner, ?> cellEditor) {
		return ((JSpinner.DefaultEditor) cellEditor.componentValue().component().getEditor()).getTextField();
	}

	@Test
	void incompleteRefusesToStop() throws Exception {
		FilterTableCellEditor<TemporalField<LocalDate>, LocalDate> date = FilterTableCellEditor.builder()
						.component(() -> localDateField().buildValue())
						.build();
		TemporalField<LocalDate> dateField = date.componentValue().component();
		dateField.set(LocalDate.of(1985, 6, 15));
		assertTrue(date.stopCellEditing());
		// half typed
		dateField.getDocument().remove(dateField.getText().length() - 1, 1);
		assertNull(date.getCellEditorValue());
		assertFalse(date.stopCellEditing());
		// empty, the mask alone
		dateField.set(null);
		assertTrue(date.stopCellEditing());

		FilterTableCellEditor<TemporalInput<LocalDate>, LocalDate> input = FilterTableCellEditor.builder()
						.component(() -> localDateInput().buildValue())
						.build();
		TemporalField<LocalDate> inputField = input.componentValue().component().temporalField();
		inputField.set(LocalDate.of(1985, 6, 15));
		inputField.getDocument().remove(inputField.getText().length() - 1, 1);
		assertFalse(input.stopCellEditing());
		inputField.set(null);
		assertTrue(input.stopCellEditing());

		FilterTableCellEditor<NumberField<Integer>, Integer> integer = FilterTableCellEditor.builder()
						.component(() -> integerField().buildValue())
						.build();
		NumberField<Integer> integerField = integer.componentValue().component();
		// the sign alone
		integerField.getDocument().insertString(0, "-", null);
		assertNull(integer.getCellEditorValue());
		assertFalse(integer.stopCellEditing());
		integerField.setText("");
		assertTrue(integer.stopCellEditing());

		// a stop function still applies, given the value
		FilterTableCellEditor<NumberField<Integer>, Integer> positive = FilterTableCellEditor.builder()
						.component(() -> integerField().buildValue())
						.stopCellEditing(value -> value == null || value > 0)
						.build();
		positive.componentValue().set(-1);
		assertFalse(positive.stopCellEditing());
		positive.componentValue().set(1);
		assertTrue(positive.stopCellEditing());
	}

	private KeyEvent keyPressed(int modifiers, char character) {
		return new KeyEvent(table, KEY_PRESSED, 0, modifiers, VK_A, character);
	}

	private MouseEvent pressed(int modifiers, int clickCount) {
		return new MouseEvent(table, MOUSE_PRESSED, 0, modifiers | BUTTON1_DOWN_MASK, 0, 0, clickCount, false, MouseEvent.BUTTON1);
	}
}
