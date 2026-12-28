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
 * Copyright (c) 2021 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.common.ui.component;

import is.codion.common.model.filter.FilterModel.IncludedItems;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.reactive.value.ValueList;
import is.codion.common.utilities.item.Item;
import is.codion.swing.common.model.component.combobox.SwingFilterComboBoxModel;
import is.codion.swing.common.model.component.list.SwingFilterListModel;
import is.codion.swing.common.ui.component.button.NullableCheckBox;
import is.codion.swing.common.ui.component.button.ToggleButtonType;
import is.codion.swing.common.ui.component.combobox.Completion;
import is.codion.swing.common.ui.component.list.FilterList;
import is.codion.swing.common.ui.component.multi.MultiInput;
import is.codion.swing.common.ui.component.panel.InputPanelLayout;
import is.codion.swing.common.ui.component.spinner.NumberSpinnerBuilder;
import is.codion.swing.common.ui.component.spinner.SpinnerBuilder;
import is.codion.swing.common.ui.component.text.FileInput;
import is.codion.swing.common.ui.component.text.NumberField;
import is.codion.swing.common.ui.component.text.TemporalField;
import is.codion.swing.common.ui.component.text.TemporalInput;
import is.codion.swing.common.ui.component.text.TextAreaBuilder;
import is.codion.swing.common.ui.component.text.TextComponentBuilder.CaretPosition;
import is.codion.swing.common.ui.component.text.TextFieldBuilder;
import is.codion.swing.common.ui.component.text.TextInput;
import is.codion.swing.common.ui.component.value.ComponentValue;
import is.codion.swing.common.ui.control.Control;
import is.codion.swing.common.ui.control.Controls;
import is.codion.swing.common.ui.control.ControlsBuilder;
import is.codion.swing.common.ui.control.ToggleControl;
import is.codion.swing.common.ui.dialog.Dialogs;

import org.junit.jupiter.api.Test;

import javax.swing.AbstractAction;
import javax.swing.Box;
import javax.swing.ButtonGroup;
import javax.swing.DefaultBoundedRangeModel;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuBar;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButton;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.SpinnerListModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicToolBarUI;
import javax.swing.plaf.basic.ComboPopup;
import javax.swing.tree.DefaultTreeModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.ComponentOrientation;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.text.DecimalFormatSymbols;
import java.text.ParseException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

import static is.codion.common.utilities.item.Item.item;
import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;

public final class ComponentsTest {

	private final Controls controls = Controls.builder()
					.caption("SubMenu")
					.controls(Control.builder()
													.command(() -> {})
													.caption("one"),
									Control.builder()
													.command(() -> {})
													.caption("two"),
									Control.builder()
													.toggle(State.state())
													.caption("three"))
					.build();

	@Test
	void testDoubleLink() {
		Value<Long> value = Value.nullable();
		ComponentValue<NumberField<Long>, Long> componentValue = Components.longField()
						.link(value)
						.buildValue();
		assertThrows(IllegalStateException.class, () -> componentValue.link(value));
	}

	@Test
	void onBuildValue() {
		Value<String> value = Value.nullable("value");
		List<ComponentValue<JTextField, String>> built = new ArrayList<>();
		TextFieldBuilder<JTextField, String, ?> builder = Components.stringField()
						.link(value)
						.name("name")
						.onBuildValue(componentValue -> {
							// linked, and the component configured
							assertEquals("value", componentValue.get());
							assertEquals("name", componentValue.component().getName());
							built.add(componentValue);
						});
		JTextField textField = builder.build();
		assertEquals(1, built.size());
		assertSame(textField, built.get(0).component());
		ComponentValue<JTextField, String> componentValue = builder.buildValue();
		assertEquals(2, built.size());
		assertSame(componentValue, built.get(1));
	}

	@Test
	void validationIndicator() {
		ObservableState[] states = new ObservableState[2];
		State valid = State.state(true);
		State warned = State.state();
		Components.stringField()
						.validationIndicator((component, invalidState, warnedState) -> {
							states[0] = invalidState;
							states[1] = warnedState;
						})
						.valid(valid)
						.warned(warned)
						.build();
		// the indicator receives an invalid state, the reverse of the valid one
		assertFalse(states[0].is());
		assertFalse(states[1].is());
		valid.set(false);
		warned.set(true);
		assertTrue(states[0].is());
		assertTrue(states[1].is());
		// a validator, invalid while it returns false
		ComponentValue<JTextField, String> componentValue = Components.stringField()
						.validationIndicator((component, invalidState, warnedState) -> {
							states[0] = invalidState;
							states[1] = warnedState;
						})
						.valid(string -> string != null)
						.buildValue();
		assertTrue(states[0].is());
		assertFalse(states[1].is());
		componentValue.set("valid");
		assertFalse(states[0].is());
		// warned only, never invalid
		Components.stringField()
						.validationIndicator((component, invalidState, warnedState) -> states[0] = invalidState)
						.warned(warned)
						.build();
		assertFalse(states[0].is());
	}

	@Test
	void shortField() {
		Value<Short> value = Value.nullable((short) 42);
		ComponentValue<NumberField<Short>, Short> componentValue = Components.shortField()
						.range(0, 100)
						.font(Font.getFont("arial"))
						.minimumHeight(10)
						.minimumWidth(10)
						.foreground(Color.WHITE)
						.background(Color.BLACK)
						.link(value)
						.buildValue();
		assertEquals("42", componentValue.component().getText());
	}

	@Test
	void integerField() {
		Value<Integer> value = Value.nullable(42);
		ComponentValue<NumberField<Integer>, Integer> componentValue = Components.integerField()
						.range(0, 100)
						.font(Font.getFont("arial"))
						.minimumHeight(10)
						.minimumWidth(10)
						.foreground(Color.WHITE)
						.background(Color.BLACK)
						.link(value)
						.buildValue();
		assertEquals("42", componentValue.component().getText());
	}

	@Test
	void longField() {
		Value<Long> value = Value.nullable(42L);
		ComponentValue<NumberField<Long>, Long> componentValue = Components.longField()
						.range(0, 100)
						.groupingSeparator('.')
						.maximumHeight(10)
						.maximumWidth(10)
						.link(value)
						.buildValue();
		assertEquals("42", componentValue.component().getText());
	}

	@Test
	void doubleField() {
		Value<Double> value = Value.nullable(42.2);
		ComponentValue<NumberField<Double>, Double> componentValue = Components.doubleField()
						.range(0, 100)
						.fractionDigits(2)
						.groupingSeparator('.')
						.decimalSeparator(',')
						.minimumSize(new Dimension(10, 10))
						.maximumSize(new Dimension(10, 10))
						.link(value)
						.buildValue();
		assertEquals(componentValue.component().get(), value.get());
	}

	@Test
	void bigIntegerField() {
		Value<BigInteger> value = Value.nullable(BigInteger.valueOf(42));
		ComponentValue<NumberField<BigInteger>, BigInteger> componentValue = Components.bigIntegerField()
						.fractionDigits(2)
						.groupingSeparator('.')
						.maximumSize(new Dimension(10, 10))
						.link(value)
						.buildValue();
		assertEquals(componentValue.component().get(), value.get());
	}

	@Test
	void bigDecimalField() {
		Value<BigDecimal> value = Value.nullable(BigDecimal.valueOf(42.2));
		ComponentValue<NumberField<BigDecimal>, BigDecimal> componentValue = Components.bigDecimalField()
						.fractionDigits(2)
						.groupingSeparator('.')
						.decimalSeparator(',')
						.maximumSize(new Dimension(10, 10))
						.link(value)
						.buildValue();
		assertEquals(componentValue.component().get(), value.get());
	}

	@Test
	void localTimeField() {
		Value<LocalTime> value = Value.nullable(LocalTime.now());
		ComponentValue<TemporalField<LocalTime>, LocalTime> componentValue =
						Components.localTimeField()
										.dateTimePattern("HH:mm")
										.focusLostBehaviour(JFormattedTextField.COMMIT)
										.link(value)
										.buildValue();
		assertEquals(componentValue.get(), value.get());
	}

	@Test
	void localDateField() {
		Value<LocalDate> value = Value.nullable(LocalDate.now());
		ComponentValue<TemporalField<LocalDate>, LocalDate> componentValue =
						Components.localDateField()
										.dateTimePattern("dd-MM-yyyy")
										.focusLostBehaviour(JFormattedTextField.COMMIT)
										.link(value)
										.buildValue();
		assertEquals(componentValue.get(), value.get());
	}

	@Test
	void localDateTimeField() {
		Value<LocalDateTime> value = Value.nullable(LocalDateTime.now());
		ComponentValue<TemporalField<LocalDateTime>, LocalDateTime> componentValue =
						Components.localDateTimeField()
										.dateTimePattern("dd-MM-yyyy HH:mm")
										.focusLostBehaviour(JFormattedTextField.COMMIT)
										.link(value)
										.buildValue();
		assertEquals(componentValue.get(), value.get());
	}

	@Test
	void offsetDateTimeField() {
		OffsetDateTime now = OffsetDateTime.now();
		Value<OffsetDateTime> value = Value.nullable(now);
		ComponentValue<TemporalField<OffsetDateTime>, OffsetDateTime> componentValue =
						Components.offsetDateTimeField()
										.dateTimePattern("dd-MM-yyyy HH:mm.ss")
										.focusLostBehaviour(JFormattedTextField.COMMIT)
										.link(value)
										.buildValue();
		assertEquals(now, componentValue.get());
	}

	@Test
	void instantField() {
		Instant now = Instant.now();
		Value<Instant> value = Value.nullable(now);
		ComponentValue<TemporalField<Instant>, Instant> componentValue =
						Components.instantField()
										.dateTimePattern("dd-MM-yyyy HH:mm.ss")
										.focusLostBehaviour(JFormattedTextField.COMMIT)
										.link(value)
										.buildValue();
		assertEquals(now, componentValue.get());
	}

	@Test
	void temporalInput() {
		LocalDate date = LocalDate.now();

		Value<LocalDate> value = Value.nullable();
		ComponentValue<TemporalInput<LocalDate>, LocalDate> componentValue =
						Components.temporalInput()
										.type(LocalDate.class)
										.link(value)
										.dateTimePattern("dd-MM-yyyy")
										.columns(8)
										.selectAllOnFocusGained(true)
										.buildValue();
		assertNull(componentValue.get());

		componentValue.component().set(date);

		assertEquals(value.get(), date);

		componentValue.component().temporalField().setText(DateTimeFormatter.ofPattern("dd-MM-yyyy").format(date));
		assertEquals(date, componentValue.get());

		// the calendar, through the date and time displayed
		Instant instant = Instant.parse("2026-01-15T03:00:00Z");
		ComponentValue<TemporalInput<Instant>, Instant> instantValue = Components.temporalInput()
						.type(Instant.class)
						.dateTimePattern("dd-MM-yyyy HH:mm")
						.buildValue();
		instantValue.set(instant);
		assertEquals(instant, instantValue.get());
		ComponentValue<TemporalInput<OffsetDateTime>, OffsetDateTime> offsetValue = Components.temporalInput()
						.type(OffsetDateTime.class)
						.dateTimePattern("dd-MM-yyyy HH:mm")
						.buildValue();
		offsetValue.set(instant.atOffset(ZoneOffset.ofHours(9)));
		assertEquals(instant.atOffset(ZoneOffset.ofHours(9)), offsetValue.get());
	}

	@Test
	void button() {
		Components.button()
						.iconTextGap(5)
						.action(Control.command(() -> {}))
						.preferredSize(new Dimension(10, 10))
						.borderPainted(false)
						.focusPainted(false)
						.rolloverEnabled(true)
						.multiClickThreshold(10)
						.contentAreaFilled(false)
						.buildValue();
	}

	@Test
	void checkBox() throws Exception {
		Value<Boolean> value = Value.builder()
						.nonNull(false)
						.value(true)
						.build();
		ComponentValue<JCheckBox, Boolean> componentValue = Components.checkBox()
						.link(value)
						.text("caption")
						.horizontalAlignment(SwingConstants.CENTER)
						.includeText(true)
						.transferFocusOnEnter(true)
						.buildValue();
		JCheckBox button = componentValue.component();
		assertTrue(button.isSelected());
		assertTrue(value.getOrThrow());

		button.doClick();

		assertFalse(button.isSelected());
		assertFalse(value.getOrThrow());

		value.set(true);
		assertTrue(button.isSelected());

		State enabledState = State.state(true);
		State state = State.state();
		ToggleControl toggleControl = Control.builder()
						.toggle(state)
						.enabled(enabledState)
						.build();
		JCheckBox checkBox = Components.checkBox()
						.toggle(toggleControl)
						.build();
		state.set(true);
		assertTrue(toggleControl.value().getOrThrow());
		toggleControl.value().set(false);
		assertFalse(state.is());

		SwingUtilities.invokeAndWait(() -> {
			enabledState.set(false);
			assertFalse(checkBox.isEnabled());
			enabledState.set(true);
			assertTrue(checkBox.isEnabled());
		});

		assertThrows(IllegalArgumentException.class, () -> Components.checkBox()
						.link(Value.nullable()));
	}

	@Test
	void checkBoxLinkState() {
		State state = State.state(true);
		JCheckBox checkBox = Components.checkBox()
						.link(state)
						.build();
		assertTrue(state.is());
		assertTrue(checkBox.isSelected());

		checkBox = Components.checkBox()
						.link(state.observable())
						.build();
		assertTrue(state.is());
		assertTrue(checkBox.isSelected());
		state.set(false);
		assertFalse(checkBox.isSelected());
	}

	@Test
	void toggleButton() throws Exception {
		Value<Boolean> value = Value.builder()
						.nonNull(false)
						.value(true)
						.build();
		ComponentValue<JToggleButton, Boolean> componentValue = Components.toggleButton()
						.link(value)
						.text("caption")
						.includeText(true)
						.transferFocusOnEnter(true)
						.buildValue();
		JToggleButton button = componentValue.component();
		assertTrue(button.isSelected());
		assertTrue(value.getOrThrow());

		button.doClick();

		assertFalse(button.isSelected());
		assertFalse(value.getOrThrow());

		value.set(true);
		assertTrue(button.isSelected());

		State enabledState = State.state(true);
		State state = State.state();
		ToggleControl toggleControl = Control.builder()
						.toggle(state)
						.enabled(enabledState)
						.build();
		JToggleButton toggleButton = Components.toggleButton()
						.toggle(toggleControl)
						.buildValue()
						.component();
		state.set(true);
		assertTrue(toggleControl.value().getOrThrow());
		toggleControl.value().set(false);
		assertFalse(state.is());

		SwingUtilities.invokeAndWait(() -> {
			enabledState.set(false);
			assertFalse(toggleButton.isEnabled());
			enabledState.set(true);
			assertTrue(toggleButton.isEnabled());
		});

		state.set(true);
		JToggleButton toggleButton2 = Components.toggleButton()
						.link(state.observable())
						.buildValue()
						.component();
		assertTrue(state.is());
		assertTrue(toggleButton2.isSelected());
		state.set(false);
		assertFalse(toggleButton2.isSelected());
	}

	@Test
	void radioButton() throws Exception {
		assertThrows(IllegalArgumentException.class, () -> Components.radioButton()
						.link((Value.nullable())));

		Value<Boolean> value = Value.builder()
						.nonNull(false)
						.value(true)
						.build();
		ComponentValue<JRadioButton, Boolean> componentValue = Components.radioButton()
						.link(value)
						.text("caption")
						.includeText(true)
						.transferFocusOnEnter(true)
						.buildValue();
		JRadioButton button = componentValue.component();
		assertTrue(button.isSelected());
		assertTrue(value.getOrThrow());

		button.doClick();

		assertFalse(button.isSelected());
		assertFalse(value.getOrThrow());

		value.set(true);
		assertTrue(button.isSelected());

		State enabledState = State.state(true);
		State state = State.state();
		ToggleControl toggleControl = Control.builder()
						.toggle(state)
						.enabled(enabledState)
						.build();
		JRadioButton radioButton = Components.radioButton()
						.toggle(toggleControl)
						.buildValue()
						.component();
		state.set(true);
		assertTrue(toggleControl.value().getOrThrow());
		toggleControl.value().set(false);
		assertFalse(state.is());

		SwingUtilities.invokeAndWait(() -> {
			enabledState.set(false);
			assertFalse(radioButton.isEnabled());
			enabledState.set(true);
			assertTrue(radioButton.isEnabled());
		});
	}

	@Test
	void menuItem() {
		Components.menuItem();
		Control control = Control.command(() -> {});
		Components.menuItem().control(control).buildValue();
	}

	@Test
	void menuItemAccelerator() {
		KeyStroke accelerator = KeyStroke.getKeyStroke("ctrl alt C");
		KeyStroke actionAccelerator = KeyStroke.getKeyStroke("ctrl alt D");
		// set after the action, which sets the accelerator
		assertEquals(accelerator, Components.menuItem()
						.control(Control.command(() -> {}))
						.accelerator(accelerator)
						.build()
						.getAccelerator());
		// in place of the one of the action
		Control control = Control.builder()
						.command(() -> {})
						.keyStroke(actionAccelerator)
						.build();
		assertEquals(accelerator, Components.menuItem()
						.control(control)
						.accelerator(accelerator)
						.build()
						.getAccelerator());
		assertEquals(actionAccelerator, Components.menuItem()
						.control(control)
						.accelerator(null)
						.build()
						.getAccelerator());
		// toggle menu items
		ToggleControl toggleControl = Control.builder()
						.toggle(State.state())
						.build();
		assertEquals(accelerator, Components.checkBoxMenuItem()
						.toggle(toggleControl)
						.accelerator(accelerator)
						.build()
						.getAccelerator());
		assertEquals(accelerator, Components.radioButtonMenuItem()
						.toggle(toggleControl)
						.accelerator(accelerator)
						.build()
						.getAccelerator());
	}

	@Test
	void checkBoxMenuItem() throws Exception {
		assertThrows(IllegalArgumentException.class, () -> Components.checkBoxMenuItem().link(Value.nullable()));

		State enabledState = State.state(true);
		State state = State.state(true);
		ToggleControl toggleControl = Control.builder()
						.toggle(state)
						.enabled(enabledState)
						.build();
		JCheckBoxMenuItem checkBox = Components.checkBoxMenuItem()
						.toggle(toggleControl)
						.build();
		assertTrue(toggleControl.value().getOrThrow());
		toggleControl.value().set(false);
		assertFalse(state.is());
		checkBox.setSelected(true);
		assertTrue(state.is());

		SwingUtilities.invokeAndWait(() -> {
			enabledState.set(false);
			assertFalse(checkBox.isEnabled());
			enabledState.set(true);
			assertTrue(checkBox.isEnabled());
		});

		JCheckBoxMenuItem menuItem = Components.checkBoxMenuItem()
						.link(state.observable())
						.build();
		assertTrue(menuItem.isSelected());
		state.set(false);
		assertFalse(menuItem.isSelected());
	}

	@Test
	void radioButtonMenuItem() throws Exception {
		assertThrows(IllegalArgumentException.class, () -> Components.radioButtonMenuItem()
						.link(Value.nullable()));

		State enabledState = State.state(true);
		State state = State.state(true);
		ToggleControl toggleControl = Control.builder()
						.toggle(state)
						.enabled(enabledState)
						.build();
		JRadioButtonMenuItem button = Components.radioButtonMenuItem()
						.toggle(toggleControl)
						.buildValue()
						.component();
		assertTrue(toggleControl.value().getOrThrow());
		toggleControl.value().set(false);
		assertFalse(state.is());
		button.setSelected(true);
		assertTrue(state.is());

		SwingUtilities.invokeAndWait(() -> {
			enabledState.set(false);
			assertFalse(button.isEnabled());
			enabledState.set(true);
			assertTrue(button.isEnabled());
		});
	}

	@Test
	void nullableCheckBox() {
		Value<Boolean> value = Value.nullable(true);
		ComponentValue<NullableCheckBox, Boolean> componentValue = Components.nullableCheckBox()
						.link(value)
						.transferFocusOnEnter(true)
						.buildValue();
		NullableCheckBox box = componentValue.component();
		assertTrue(box.isSelected());
		assertTrue(value.getOrThrow());

		box.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				box.toggle();
			}
		});
		box.getMouseListeners()[1].mouseClicked(null);

		assertFalse(box.get());
		assertNotNull(value.get());

		value.set(false);
		assertFalse(box.isSelected());
	}

	@Test
	void booleanComboBox() {
		Value<Boolean> value = Value.nullable(true);
		ComponentValue<JComboBox<Item<Boolean>>, Boolean> componentValue =
						Components.booleanComboBox()
										.maximumRowCount(5)
										.transferFocusOnEnter(true)
										.link(value)
										.buildValue();
		SwingFilterComboBoxModel<Item<Boolean>> boxModel =
						(SwingFilterComboBoxModel<Item<Boolean>>) componentValue.component().getModel();
		assertTrue(boxModel.selection().item().getOrThrow().getOrThrow());
		boxModel.setSelectedItem(null);
		assertNull(value.get());

		value.set(false);
		assertFalse(boxModel.selection().item().getOrThrow().getOrThrow());

		assertFalse(componentValue.getOrThrow());
		componentValue.component().getModel().setSelectedItem(true);
		assertTrue(componentValue.getOrThrow());
		componentValue.component().getModel().setSelectedItem(null);
		assertNull(componentValue.get());
	}

	@Test
	void listCellRenderers() {
		// a DefaultListCellRenderer, a ListCellRenderer<Object>, which JList and JComboBox accept
		DefaultListCellRenderer renderer = new DefaultListCellRenderer();
		assertSame(renderer, FilterList.builder()
						.model(SwingFilterListModel.builder()
										.items(asList("one", "two"))
										.build())
						.items()
						.cellRenderer(renderer)
						.build()
						.getCellRenderer());
		assertSame(renderer, Components.comboBox()
						.model(new DefaultComboBoxModel<>(new String[] {"one", "two"}))
						.renderer(renderer)
						.build()
						.getRenderer());
		assertSame(renderer, Components.itemComboBox()
						.items(asList(item(0, "0"), item(1, "1")))
						.renderer(renderer)
						.build()
						.getRenderer());
	}

	@Test
	void itemComboBox() {
		List<Item<Integer>> items = asList(item(0, "0"), item(1, "1"),
						item(2, "2"), item(3, "3"));
		Value<Integer> value = Value.nullable();
		ComponentValue<JComboBox<Item<Integer>>, Integer> componentValue = Components.itemComboBox()
						.items(items)
						.mouseWheelScrollingWithWrapAround(true)
						.transferFocusOnEnter(true)
						.sorted(true)
						.link(value)
						.nullable(true)
						.buildValue();
		JComboBox<Item<Integer>> comboBox = componentValue.component();
		SwingFilterComboBoxModel<Item<Integer>> model = (SwingFilterComboBoxModel<Item<Integer>>) comboBox.getModel();
		//the null item first, not among the included items
		assertSame(model.items().nullItem(), model.getElementAt(0));
		assertEquals(-1, model.items().included().indexOf(null));
		assertTrue(model.items().nullable());

		assertNull(value.get());
		comboBox.setSelectedItem(1);
		assertEquals(1, value.get());
		comboBox.setSelectedItem(2);
		assertEquals(2, value.get());
		comboBox.setSelectedItem(3);
		assertEquals(3, value.get());
		comboBox.setSelectedItem(4);//does not exist
		assertNull(value.get());
	}

	@Test
	void comboBoxEditorNamed() {
		JComboBox<String> comboBox = Components.comboBox()
						.model(new DefaultComboBoxModel<>(new String[] {"0", "1"}))
						.editable(true)
						.name("combo.name")
						.build();
		assertEquals("combo.name", comboBox.getEditor().getEditorComponent().getName());
		//a look and feel change replaces the editor, the new one must be named as well
		comboBox.updateUI();
		assertEquals("combo.name", comboBox.getEditor().getEditorComponent().getName());
		comboBox.setName("renamed");
		assertEquals("renamed", comboBox.getEditor().getEditorComponent().getName());
	}

	@Test
	void comboBoxPopupFollowsSelection() {
		SwingFilterComboBoxModel<String> model = SwingFilterComboBoxModel.builder()
						.items(asList("delta", "echo", "foxtrot"))
						.build();
		JComboBox<String> comboBox = Components.comboBox()
						.model(model)
						.build();
		comboBox.setSelectedItem("echo");
		JList<?> list = ((ComboPopup) comboBox.getUI().getAccessibleChild(comboBox, 0)).getList();
		assertEquals(1, list.getSelectedIndex());
		//items sorted before the selected one, the popup highlighting it still, not the item now in its row
		model.items().add(asList("alpha", "bravo"));
		assertEquals(3, list.getSelectedIndex());
		model.items().set(asList("echo", "zulu"));
		assertEquals(0, list.getSelectedIndex());

		JComboBox<Item<Integer>> itemComboBox = Components.itemComboBox()
						.items(asList(item(3, "c"), item(4, "d")))
						.sorted(true)
						.build();
		itemComboBox.setSelectedIndex(1);
		JList<?> itemList = ((ComboPopup) itemComboBox.getUI().getAccessibleChild(itemComboBox, 0)).getList();
		assertEquals(1, itemList.getSelectedIndex());
		((SwingFilterComboBoxModel<Item<Integer>>) itemComboBox.getModel()).items().add(item(1, "a"));
		assertEquals(2, itemList.getSelectedIndex());
	}

	@Test
	void comboBox() {
		DefaultComboBoxModel<String> boxModel = new DefaultComboBoxModel<>(new String[] {"0", "1", "2", "3"});
		Value<String> value = Value.nullable();
		ComponentValue<JComboBox<String>, String> componentValue = Components.comboBox()
						.model(boxModel)
						.completionMode(Completion.Mode.NONE)//otherwise, a non-existing element can be selected, last test fails
						.editable(true)
						.componentOrientation(ComponentOrientation.RIGHT_TO_LEFT)
						.maximumRowCount(5)
						.link(value)
						.mouseWheelScrollingWithWrapAround(true)
						.transferFocusOnEnter(true)
						.buildValue();
		JComboBox<String> box = componentValue.component();

		assertNull(value.get());
		box.setSelectedItem("1");
		assertEquals("1", value.get());
		box.setSelectedItem("2");
		assertEquals("2", value.get());
		box.setSelectedItem("3");
		assertEquals("3", value.get());
		box.setSelectedItem("4");//does not exist, but editable
		assertEquals("4", value.get());
	}

	@Test
	void stringField() {
		Value<String> value = Value.nullable();
		ComponentValue<JTextField, String> componentValue = Components.stringField()
						.columns(10)
						.upperCase(true)
						.selectAllOnFocusGained(true)
						.action(Control.command(() -> {}))
						.format(null)
						.horizontalAlignment(SwingConstants.CENTER)
						.link(value)
						.buildValue();
		JTextField field = componentValue.component();
		field.setText("hello");
		assertEquals("HELLO", value.get());
	}

	@Test
	void autoscrolls() {
		// the text UI default, as for a plain text component
		assertTrue(Components.textArea().build().getAutoscrolls());
		assertTrue(Components.textPane().build().getAutoscrolls());
		assertFalse(Components.textArea().autoscrolls(false).build().getAutoscrolls());
		assertFalse(Components.textPane().autoscrolls(false).build().getAutoscrolls());
	}

	@Test
	void textArea() {
		Value<String> value = Value.nullable();
		TextAreaBuilder builder = Components.textArea()
						.transferFocusOnEnter(true)
						.autoscrolls(true)
						.rowsColumns(4, 2)
						.lineWrap(true)
						.wrapStyleWord(true)
						.link(value);
		ComponentValue<JTextArea, String> componentValue = builder
						.buildValue();
		JTextArea textArea = componentValue.component();
		textArea.setText("hello");
		assertEquals("hello", value.get());
		builder.scrollPane().build();

		// initial caret position
		builder = Components.textArea()
						.value("hello there")
						.caretPosition(CaretPosition.START);
		textArea = builder.build();
		assertEquals(0, textArea.getCaretPosition());

		builder.caretPosition(CaretPosition.END);
		textArea = builder.build();
		assertEquals(textArea.getDocument().getLength(), textArea.getCaretPosition());

		Value<String> stringValue = Value.nullable("hello there");
		builder = Components.textArea()
						.link(stringValue)
						.caretPosition(CaretPosition.START);
		textArea = builder.build();
		assertEquals(0, textArea.getCaretPosition());

		builder.caretPosition(CaretPosition.END);
		textArea = builder.build();
		assertEquals(textArea.getDocument().getLength(), textArea.getCaretPosition());
	}

	@Test
	void textInput() {
		Value<String> value = Value.nullable();
		ComponentValue<TextInput, String> componentValue = Components.textInput()
						.transferFocusOnEnter(true)
						.columns(10)
						.buttonFocusable(true)
						.upperCase(false)
						.lowerCase(true)
						.selectAllOnFocusGained(true)
						.textAreaSize(new Dimension(100, 100))
						.maximumLength(10)
						.caption("caption")
						.dialogTitle("title")
						.link(value)
						.buildValue();
		TextInput textInput = componentValue.component();
		textInput.setText("hello");
		assertEquals("hello", value.get());

		assertEquals(value.get(), componentValue.get());

		textInput.setText("");

		assertNull(componentValue.get());

		componentValue.component().setText("tester");
		assertEquals("tester", componentValue.get());

		componentValue.component().setText("");
		assertNull(componentValue.get());

		assertThrows(IllegalArgumentException.class, () -> textInput.textField().setText("asdfasdfasdfasdfasdf"));
	}

	@Test
	void formattedTextField() {
		Value<String> value = Value.nullable();
		ComponentValue<JFormattedTextField, String> componentValue = Components.maskedTextField()
						.mask("##:##")
						.valueContainsLiteralCharacters(true)
						.columns(6)
						.commitsOnValidEdit(true)
						.placeholderCharacter('_')
						.validCharacters("12345")
						.invalidCharacters("6789")
						.focusLostBehaviour(JFormattedTextField.COMMIT)
						.emptyStringToNullValue(true)
						.link(value)
						.buildValue();
		JFormattedTextField field = componentValue.component();
		field.setText("1234");
		assertEquals("12:34", value.get());
		field.setText("");
		assertNull(value.get());
	}

	@Test
	void integerSpinnerRange() {
		SpinnerNumberModel model = (SpinnerNumberModel) Components.integerSpinner()
						.range(1, 5)
						.build()
						.getModel();
		assertEquals(1, model.getMinimum());
		assertEquals(5, model.getMaximum());
		// one sided
		model = (SpinnerNumberModel) Components.integerSpinner()
						.range(null, 5)
						.build()
						.getModel();
		assertNull(model.getMinimum());
		assertEquals(5, model.getMaximum());
	}

	@Test
	void integerSpinner() {
		Value<Integer> value = Value.nullable(10);
		ComponentValue<JSpinner, Integer> componentValue = Components.integerSpinner()
						.minimum(0)
						.maximum(100)
						.stepSize(10)
						.mouseWheelScrolling(true)
						.transferFocusOnEnter(true)
						.link(value)
						.buildValue();
		assertEquals(10, componentValue.get());
		value.set(50);
		assertEquals(50, componentValue.get());
		componentValue.set(null);
		assertEquals(0, value.get());
		value.set(null);
		assertEquals(0, componentValue.get());

		Components.integerSpinner()
						.minimum(10)
						.value(10)
						.build();
		componentValue = Components.integerSpinner()
						.maximum(10)
						.value(10)
						.buildValue();
		assertEquals(10, componentValue.get());
		assertThrows(IllegalArgumentException.class, () -> Components.integerSpinner()
						.minimum(10)
						.value(9)
						.build());
		assertThrows(IllegalArgumentException.class, () -> Components.integerSpinner()
						.maximum(10)
						.value(11)
						.build());
	}

	@Test
	void doubleSpinner() {
		Value<Double> value = Value.nullable(10d);
		ComponentValue<JSpinner, Double> componentValue = Components.doubleSpinner()
						.minimum(0d)
						.maximum(100d)
						.stepSize(10d)
						.columns(5)
						.mouseWheelScrollingReversed(true)
						.transferFocusOnEnter(true)
						.link(value)
						.buildValue();
		assertEquals(10d, componentValue.get());
		value.set(50d);
		assertEquals(50d, componentValue.get());

		componentValue = Components.doubleSpinner()
						.minimum(0d)
						.value(null)
						.buildValue();
		assertEquals(0d, componentValue.get());
		componentValue = Components.doubleSpinner()
						.buildValue();
		assertEquals(0d, componentValue.get());

		Components.doubleSpinner()
						.minimum(10d)
						.value(10d)
						.build();
		componentValue = Components.doubleSpinner()
						.maximum(10d)
						.value(10d)
						.buildValue();
		assertEquals(10d, componentValue.get());
		assertThrows(IllegalArgumentException.class, () -> Components.doubleSpinner()
						.minimum(10d)
						.value(9d)
						.build());
		assertThrows(IllegalArgumentException.class, () -> Components.doubleSpinner()
						.maximum(10d)
						.value(11d)
						.build());
	}

	@Test
	void editableSpinnerRequestFocus() {
		JSpinner spinner = Components.integerSpinner().build();
		List<String> requests = new ArrayList<>();
		spinner.setEditor(new JSpinner.DefaultEditor(spinner) {

			private final JFormattedTextField textField = new JFormattedTextField() {
				@Override
				public void requestFocus() {
					requests.add("requestFocus");
				}

				@Override
				public boolean requestFocusInWindow() {
					return requests.add("requestFocusInWindow");
				}
			};

			@Override
			public JFormattedTextField getTextField() {
				return textField;
			}
		});
		// the text field, not the editor, which is a panel
		spinner.requestFocus();
		assertTrue(spinner.requestFocusInWindow());
		assertEquals(asList("requestFocus", "requestFocusInWindow"), requests);
	}

	@Test
	void doubleSpinnerTyped() throws ParseException {
		assertDoubleTyped(Components.doubleSpinner());
		assertDoubleTyped(Components.doubleSpinner()
						.range(0d, 1d));
		assertDoubleTyped(Components.doubleSpinner()
						.minimum(0d));
		assertDoubleTyped(Components.doubleSpinner()
						.commitOnValidEdit(false)
						.maximum(1d));
		assertDoubleTyped(Components.doubleSpinner()
						.model(new SpinnerNumberModel(0, null, null, 1)));
		assertDoubleTyped(Components.doubleSpinner()
						.decimalFormatPattern("0.00"));
	}

	private static void assertDoubleTyped(NumberSpinnerBuilder<Double> builder) throws ParseException {
		Value<Double> value = Value.nullable(0.5);
		JSpinner spinner = builder.link(value).build();
		JFormattedTextField textField = ((JSpinner.NumberEditor) spinner.getEditor()).getTextField();
		textField.setText("0" + DecimalFormatSymbols.getInstance().getDecimalSeparator() + "75");
		spinner.commitEdit();
		assertEquals(0.75, value.get());
		// a whole number
		textField.setText("1");
		spinner.commitEdit();
		assertEquals(1d, value.get());
	}

	@Test
	void listSpinner() {
		Value<String> value = Value.nullable();
		ComponentValue<JSpinner, String> componentValue = Components.<String>listSpinner()
						.model(new SpinnerListModel(asList("One", "Two")))
						.columns(5)
						.horizontalAlignment(SwingConstants.CENTER)
						.mouseWheelScrolling(true)
						.editable(false)
						.transferFocusOnEnter(true)
						.link(value)
						.buildValue();
		assertEquals("One", componentValue.get());
		value.set("Two");
		assertEquals("Two", componentValue.get());
	}

	@Test
	void itemSpinner() {
		Value<Integer> value = Value.nullable();
		SpinnerListModel spinnerModel = new SpinnerListModel(asList(item(1, "One"), item(2, "Two")));
		ComponentValue<JSpinner, Integer> componentValue = Components.<Integer>itemSpinner()
						.model(spinnerModel)
						.columns(5)
						.mouseWheelScrolling(true)
						.editable(false)
						.transferFocusOnEnter(true)
						.link(value)
						.buildValue();
		assertEquals(1, componentValue.get());
		value.set(2);
		assertEquals(2, componentValue.get());
	}

	@Test
	void listSpinnersTyped() throws ParseException {
		assertListTyped(Components.<Integer>itemSpinner()
						.model(new SpinnerListModel(asList(item(1, "One"), item(2, "Two")))), "Two", 1, 2);
		assertListTyped(Components.<Month>listSpinner()
						.model(new SpinnerListModel(Month.values())), "MARCH", Month.JANUARY, Month.MARCH);
		assertListTyped(Components.<String>listSpinner()
						.model(new SpinnerListModel(asList("One", "Two"))), "Two", "One", "Two");
	}

	private static <T> void assertListTyped(SpinnerBuilder<T, ?> builder, String text, T initial, T typed) throws ParseException {
		ComponentValue<JSpinner, T> componentValue = builder.buildValue();
		JSpinner spinner = componentValue.component();
		JFormattedTextField textField = ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
		assertEquals(initial, componentValue.get());
		textField.setText(text);
		spinner.commitEdit();
		assertEquals(typed, componentValue.get());
		assertEquals(text, textField.getText());
		// not in the list
		textField.setText("None");
		spinner.commitEdit();
		assertEquals(typed, componentValue.get());
		assertEquals(text, textField.getText());
	}

	@Test
	void slider() {
		Value<Integer> value = Value.nullable(10);
		ComponentValue<JSlider, Integer> componentValue = Components.slider()
						.model(new DefaultBoundedRangeModel(0, 0, 0, 100))
						.snapToTicks(true)
						.paintTrack(true)
						.paintTicks(true)
						.paintLabels(true)
						.inverted(false)
						.minorTickSpacing(1)
						.majorTickSpacing(10)
						.mouseWheelScrollingReversed(true)
						.link(value)
						.orientation(SwingConstants.VERTICAL)
						.buildValue();
		assertEquals(10, componentValue.get());
		value.set(50);
		assertEquals(50, componentValue.get());
	}

	@Test
	void label() {
		Value<String> textValue = Value.nullable("label");
		ComponentValue<JLabel, String> componentValue = Components.<String>label()
						.text(textValue)
						.iconTextGap(5)
						.displayedMnemonic('l')
						.labelFor(new JButton())
						.buildValue();
		assertEquals("label", componentValue.component().getText());
		textValue.set("hello");
		assertEquals("hello", componentValue.component().getText());
		//the JLabel defaults
		assertEquals(SwingConstants.LEADING, componentValue.component().getHorizontalAlignment());
		assertEquals(SwingConstants.CENTER, componentValue.component().getVerticalAlignment());

		//a label beside a tall input component
		JLabel top = Components.<String>label()
						.text("label")
						.verticalAlignment(SwingConstants.TOP)
						.horizontalAlignment(SwingConstants.TRAILING)
						.build();
		assertEquals(SwingConstants.TOP, top.getVerticalAlignment());
		assertEquals(SwingConstants.TRAILING, top.getHorizontalAlignment());
	}

	@Test
	void labelSpecifications() {
		//label(String) and label(Consumer) add to the same label, in either order
		JTextField field = Components.stringField()
						.label("Title")
						.label(label -> label.horizontalAlignment(SwingConstants.TRAILING))
						.build();
		JLabel label = (JLabel) field.getClientProperty("labeledBy");
		assertEquals("Title", label.getText());
		assertEquals(SwingConstants.TRAILING, label.getHorizontalAlignment());
		assertSame(field, label.getLabelFor());

		JTextField reversed = Components.stringField()
						.label(label1 -> label1.horizontalAlignment(SwingConstants.TRAILING))
						.label("Title")
						.build();
		JLabel reversedLabel = (JLabel) reversed.getClientProperty("labeledBy");
		assertEquals("Title", reversedLabel.getText());
		assertEquals(SwingConstants.TRAILING, reversedLabel.getHorizontalAlignment());

		//label(JLabel) replaces, and is replaced in turn
		JLabel given = new JLabel("Given");
		JTextField replaced = Components.stringField()
						.label("Title")
						.label(given)
						.build();
		assertSame(given, replaced.getClientProperty("labeledBy"));

		JTextField replacedInTurn = Components.stringField()
						.label(given)
						.label("Title")
						.build();
		assertNotSame(given, replacedInTurn.getClientProperty("labeledBy"));
		assertEquals("Title", ((JLabel) replacedInTurn.getClientProperty("labeledBy")).getText());
	}

	@Test
	void functionsOfSupertypes() {
		Function<JComponent, JPopupMenu> popupMenu = component -> new JPopupMenu();
		Consumer<JComponent> onBuild = component -> component.setName("built");
		JTextField field = Components.stringField()
						.popupMenu(popupMenu)
						.onBuild(onBuild)
						.build();
		assertEquals("built", field.getName());
		Function<Object, String> formatter = Object::toString;
		Function<Object, Color> background = item -> Color.RED;
		FilterList<String> list = FilterList.builder()
						.model(SwingFilterListModel.builder()
										.items(asList("one", "two"))
										.build())
						.selectedItems()
						.formatter(formatter)
						.background(background)
						.build();
		assertEquals(2, list.getModel().getSize());
	}

	@Test
	void listSelectedItems() {
		SwingFilterListModel<String> listModel = SwingFilterListModel.builder()
						.items(asList("one", "two", "three"))
						.build();

		ValueList<String> textValue = ValueList.valueList(singletonList("two"));
		FilterList.Builder.SelectedItems<String> listBuilder = FilterList.builder()
						.model(listModel)
						.selectedItems()
						.visibleRowCount(4)
						.layoutOrientation(JList.VERTICAL)
						.fixedCellHeight(10)
						.fixedCellWidth(10)
						.link(textValue);
		ComponentValue<FilterList<String>, List<String>> componentValue = listBuilder
						.buildValue();
		IncludedItems<String> includedItems = listModel.items().included();
		assertTrue(componentValue.component().isSelectedIndex(includedItems.indexOf("two")));
		assertEquals(singletonList("two"), componentValue.get());
		textValue.add("three");
		assertTrue(componentValue.component().isSelectedIndex(includedItems.indexOf("two")));
		assertTrue(componentValue.component().isSelectedIndex(includedItems.indexOf("three")));
		assertEquals(asList("two", "three"), componentValue.get());
		listModel.selection().clear();
		assertNotNull(componentValue.get());
		listBuilder.scrollPane().build();

		componentValue = FilterList.builder()
						.model(SwingFilterListModel.builder()
										.items(asList("one", "two", "three"))
										.build())
						.selectedItems()
						.nullable(true)
						.buildValue();
		assertNull(componentValue.get());
		componentValue.set(asList("one", "two"));
		assertNotNull(componentValue.get());
		componentValue.set(emptyList());
		assertNull(componentValue.get());
	}

	@Test
	void listSelectedItem() {
		SwingFilterListModel<String> listModel = SwingFilterListModel.builder()
						.items(asList("one", "two", "three"))
						.build();

		Value<String> textValue = Value.nullable("two");
		FilterList.Builder.SelectedItem<String> listBuilder = FilterList.builder()
						.model(listModel)
						.selectedItem()
						.visibleRowCount(4)
						.layoutOrientation(JList.VERTICAL)
						.fixedCellHeight(10)
						.fixedCellWidth(10)
						.link(textValue);
		ComponentValue<FilterList<String>, String> componentValue = listBuilder
						.buildValue();
		IncludedItems<String> includedItems = listModel.items().included();
		assertTrue(componentValue.component().isSelectedIndex(includedItems.indexOf("two")));
		assertEquals("two", componentValue.get());
		textValue.set("three");
		assertFalse(componentValue.component().isSelectedIndex(includedItems.indexOf("two")));
		assertTrue(componentValue.component().isSelectedIndex(includedItems.indexOf("three")));
		assertEquals("three", componentValue.get());
		componentValue.set("one");
		assertTrue(componentValue.component().isSelectedIndex(includedItems.indexOf("one")));
		assertFalse(componentValue.component().isSelectedIndex(includedItems.indexOf("two")));
		assertFalse(componentValue.component().isSelectedIndex(includedItems.indexOf("three")));
		listBuilder.scrollPane().build();
	}

	@Test
	void listItems() {
		ValueList<String> textValue = ValueList.valueList(asList("one", "two", "three"));
		FilterList.Builder.Items<String> listBuilder = FilterList.builder()
						.model(SwingFilterListModel.builder()
										.items(asList("one", "two", "three"))
										.build())
						.items()
						.visibleRowCount(4)
						.layoutOrientation(JList.VERTICAL)
						.fixedCellHeight(10)
						.fixedCellWidth(10)
						.link(textValue);
		ComponentValue<FilterList<String>, List<String>> componentValue = listBuilder.buildValue();
		assertEquals(asList("one", "two", "three"), componentValue.get());
		textValue.add("four");
		assertEquals(asList("one", "two", "three", "four"), componentValue.get());
		SwingFilterListModel<String> listModel = componentValue.component().getModel();
		listModel.items().remove("two");
		assertEquals(asList("one", "three", "four"), componentValue.get());
		listModel.items().remove("one");
		assertEquals(asList("three", "four"), componentValue.get());
		listModel.items().clear();
		assertNotNull(componentValue.get());
		listBuilder.scrollPane().build();

		// Nullable
		componentValue = FilterList.builder()
						.model(SwingFilterListModel.builder()
										.<String>items()
										.build())
						.items()
						.nullable(true)
						.buildValue();
		assertNull(componentValue.get());
		componentValue.set(asList("one", "two", "three"));
		assertNotNull(componentValue.get());
		componentValue.set(emptyList());
		assertNull(componentValue.get());
	}

	@Test
	void multipleLinkedValues() {
		Value<String> firstValue = Value.nullable();
		Value<String> secondValue = Value.nullable();
		Value<String> thirdValue = Value.nullable();
		firstValue.link(thirdValue);
		JTextField textField = Components.stringField()
						.link(thirdValue)
						.link(secondValue.observable())
						.build();
		textField.setText("1");
		assertEquals("1", firstValue.get());
		assertEquals("1", thirdValue.get());
		assertTrue(secondValue.isNull());// read only
		firstValue.set("2");
		assertEquals("2", textField.getText());
		assertTrue(secondValue.isNull());
		secondValue.set("3");
		assertEquals("3", firstValue.get());
		assertEquals("3", thirdValue.get());
		assertEquals("3", textField.getText());
	}

	@Test
	void multiInput() {
		Set<String> items = new HashSet<>(asList("one", "two", "three"));
		ComponentValue<MultiInput<JTextField, String>, Set<String>> componentValue =
						Components.multiInput()
										.component(Components.stringField().buildValue())
										.value(items)
										.buildValue();
		assertEquals(items, componentValue.get());
	}

	@Test
	void validatorInvalidValue() {
		Value.Validator<String> validator = value -> {
			if ("test".equals(value)) {
				throw new IllegalArgumentException();
			}
		};
		assertThrows(IllegalArgumentException.class, () -> Components.textField()
						.type(String.class)
						.value("test")
						.validator(validator)
						.build());

		Value<String> stringValue = Value.nullable("test");
		assertThrows(IllegalArgumentException.class, () -> Components.textField()
						.type(String.class)
						.link(stringValue)
						.validator(validator)
						.build());
		assertThrows(IllegalArgumentException.class, () -> Components.textField()
						.type(String.class)
						.link(stringValue.observable())
						.validator(validator)
						.build());
	}

	@Test
	void addConstraintsComponent() {
		assertThrows(IllegalArgumentException.class, () -> Components.panel()
						.flowLayout(FlowLayout.LEFT)
						.add(new JLabel(), new JLabel()));
	}

	@Test
	void progressBarBorderPainted() {
		// the JProgressBar default, without which some look and feels, such as Metal, paint no track
		assertTrue(Components.progressBar().build().isBorderPainted());
		assertFalse(Components.progressBar().borderPainted(false).build().isBorderPainted());
	}

	@Test
	void toolBarDefaults() {
		Object rollover = UIManager.get("ToolBar.isRollover");
		try {
			// the look and feel defaults, rollover enabled as by Metal and FlatLaf
			UIManager.put("ToolBar.isRollover", true);
			JToolBar toolBar = Components.toolBar()
							.controls(Controls.builder().build())
							.build();
			assertTrue(((BasicToolBarUI) toolBar.getUI()).isRolloverBorders());
			toolBar = Components.toolBar()
							.controls(Controls.builder().build())
							.rollover(false)
							.floatable(false)
							.borderPainted(false)
							.build();
			assertFalse(((BasicToolBarUI) toolBar.getUI()).isRolloverBorders());
			assertFalse(toolBar.isFloatable());
			assertFalse(toolBar.isBorderPainted());
		}
		finally {
			UIManager.put("ToolBar.isRollover", rollover);
		}
	}

	@Test
	void toolBar() {
		Components.toolBar()
						.action(new AbstractAction() {
							@Override
							public void actionPerformed(ActionEvent e) {}
						})
						.borderPainted(true)
						.floatable(true)
						.rollover(true)
						.orientation(SwingConstants.VERTICAL)
						.build();
	}

	@Test
	void toolBarContent() {
		JTextField field = new JTextField();
		JButton added = new JButton("Added");
		JToolBar toolBar = Components.toolBar()
						.separator()
						.control(Control.builder()
										.command(() -> {})
										.caption("Control"))
						.separator()
						.separator()
						.add(field)
						.glue()
						.add(added)
						.separator()
						.buttonsFocusable(false)
						.build();
		// in order, leading, trailing and duplicate separators removed
		assertEquals(5, toolBar.getComponentCount());
		assertInstanceOf(JButton.class, toolBar.getComponent(0));
		assertInstanceOf(JToolBar.Separator.class, toolBar.getComponent(1));
		assertSame(field, toolBar.getComponent(2));
		assertInstanceOf(Box.Filler.class, toolBar.getComponent(3));
		assertSame(added, toolBar.getComponent(4));
		// the button configuration only applies to the buttons based on controls
		assertFalse(toolBar.getComponent(0).isFocusable());
		assertTrue(added.isFocusable());
		assertEquals("Added", added.getText());

		// the glue follows the orientation, even when specified after the glue is added
		Box.Filler glue = (Box.Filler) Components.toolBar()
						.glue()
						.orientation(SwingConstants.VERTICAL)
						.build()
						.getComponent(0);
		assertEquals(0, glue.getMaximumSize().width);
		assertEquals(Short.MAX_VALUE, glue.getMaximumSize().height);

		// empty controls are left out, leaving no adjacent separators
		toolBar = Components.toolBar()
						.control(Control.command(() -> {}))
						.separator()
						.control(Controls.builder().build())
						.separator()
						.control(Control.command(() -> {}))
						.build();
		assertEquals(3, toolBar.getComponentCount());

		assertEquals(0, Components.toolBar().build().getComponentCount());
	}

	@Test
	void buttonPanelContent() {
		JLabel label = new JLabel();
		JToggleButton added = new JToggleButton();
		ButtonGroup buttonGroup = new ButtonGroup();
		JPanel panel = Components.buttonPanel()
						.separator()
						.control(Control.toggle(Value.nonNull(false)))
						.separator()
						.separator()
						.add(label)
						.add(added)
						.separator()
						.controls(Controls.builder()
										.control(Control.toggle(Value.nonNull(false))))
						.separator()
						.buttonGroup(buttonGroup)
						.build();
		// in order, leading, trailing and duplicate separators removed, a separator being a panel
		assertEquals(6, panel.getComponentCount());
		assertInstanceOf(JToggleButton.class, panel.getComponent(0));
		assertInstanceOf(JPanel.class, panel.getComponent(1));
		assertSame(label, panel.getComponent(2));
		assertSame(added, panel.getComponent(3));
		assertInstanceOf(JPanel.class, panel.getComponent(4));
		assertInstanceOf(JToggleButton.class, panel.getComponent(5));
		// the button group only contains the buttons based on controls
		assertEquals(2, buttonGroup.getButtonCount());
	}

	@Test
	void menuBar() {
		ControlsBuilder base = Controls.builder();
		base.control(controls);

		JMenuBar menu = Components.menu()
						.controls(base)
						.buildMenuBar();
		assertEquals(1, menu.getMenuCount());
		assertEquals("SubMenu", menu.getMenu(0).getText());
		assertEquals(3, menu.getMenu(0).getItemCount());
		assertEquals("one", menu.getMenu(0).getItem(0).getText());
		assertEquals("two", menu.getMenu(0).getItem(1).getText());
		assertEquals("three", menu.getMenu(0).getItem(2).getText());
	}

	@Test
	void popupMenu() {
		Controls base = Controls.builder()
						.control(controls)
						.build();

		Components.menu()
						.controls(base)
						.buildPopupMenu();
	}

	@Test
	void buttonPanel() {
		JPanel base = new JPanel();
		base.add(Components.buttonPanel()
						.controls(Controls.builder()
										.caption("SubMenu")
										.controls(Control.builder()
																		.command(() -> {})
																		.caption("one"),
														Control.builder()
																		.command(() -> {})
																		.caption("two"),
														Control.builder()
																		.toggle(State.state())
																		.caption("three"))
										.controls(Controls.builder()
														.control(Control.builder()
																		.command(() -> {})
																		.caption("four")))
										.build())
						.orientation(SwingConstants.VERTICAL)
						.build());

		// Regression v0.18.43, shared button builders in AbstractControlPanelBuilder
		ToggleControl toggle1 = Control.toggle(Value.nonNull(false));
		ToggleControl toggle2 = Control.toggle(Value.nonNull(false));
		ToggleControl toggle3 = Control.toggle(Value.nonNull(false));

		Components.buttonPanel()
						.controls(Controls.builder()
										.actions(toggle1, toggle2, toggle3)
										.build())
						.toggleButtonType(ToggleButtonType.CHECKBOX)
						.build();
	}

	@Test
	void inputPanel() {
		assertThrows(IllegalArgumentException.class, () -> InputPanelLayout.border()
						.labelConstraints(BorderLayout.WEST)
						.componentConstraints(BorderLayout.WEST));
		assertThrows(IllegalArgumentException.class, () -> InputPanelLayout.border()
						.componentConstraints(BorderLayout.WEST)
						.labelConstraints(BorderLayout.WEST));
	}

	@Test
	void builderNullability() {
		// declared non-null, rejected rather than silently accepted
		assertThrows(NullPointerException.class, () -> Components.stringField().actionListener(null));
		assertThrows(NullPointerException.class, () -> Components.tabbedPane().tab("title", (JComponent) null));
		assertThrows(NullPointerException.class, () -> Dialogs.builder().component((JComponent) null));

		// null for none, or the default
		Components.button()
						.control((Control) null)
						.build();
		Components.localDateField()
						.calendarIcon(null)
						.build();
		Components.localDateInput()
						.calendarIcon(null)
						.build();
		FileInput.builder()
						.byteArray()
						.buttonIcon(null)
						.build();
		Components.tree()
						.model(new DefaultTreeModel(null))
						.cellRenderer(null)
						.build();
	}
}
