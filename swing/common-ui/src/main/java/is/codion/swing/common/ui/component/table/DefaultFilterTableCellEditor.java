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
 * Copyright (c) 2019 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.common.ui.component.table;

import is.codion.swing.common.model.component.combobox.SwingFilterComboBoxModel;
import is.codion.swing.common.ui.component.text.NumberField;
import is.codion.swing.common.ui.component.text.TemporalField;
import is.codion.swing.common.ui.component.text.TemporalInput;
import is.codion.swing.common.ui.component.text.TextInput;
import is.codion.swing.common.ui.component.value.ComponentValue;

import org.jspecify.annotations.Nullable;

import javax.swing.AbstractCellEditor;
import javax.swing.Action;
import javax.swing.CellEditor;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JFormattedTextField.AbstractFormatter;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.table.TableCellRenderer;
import javax.swing.text.JTextComponent;
import javax.swing.text.MaskFormatter;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.text.ParseException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.EventObject;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import static is.codion.swing.common.ui.component.Components.*;
import static is.codion.swing.common.ui.component.table.DefaultFilterTableCellEditor.DefaultBuilder.COMPONENT_STEP;
import static java.awt.event.InputEvent.*;
import static java.awt.event.KeyEvent.VK_ENTER;
import static java.awt.event.MouseEvent.MOUSE_DRAGGED;
import static java.util.Arrays.asList;
import static java.util.Objects.requireNonNull;

final class DefaultFilterTableCellEditor<C extends JComponent, T> extends AbstractCellEditor implements FilterTableCellEditor<C, T> {

	static final Factory<Object, Object> DEFAULT_FACTORY = new DefaultFactory<>();

	private final Supplier<ComponentValue<C, T>> inputComponent;
	private final Function<EventObject, Boolean> cellEditable;
	private final Function<EventObject, Boolean> shouldSelectCell;
	private final @Nullable Function<? super @Nullable T, Boolean> stopCellEditing;
	private final @Nullable Boolean resizeRow;
	private final Consumer<FilterTableCellEditor<C, T>> configuration;

	private @Nullable ComponentValue<C, T> componentValue;

	int editedRow = -1;

	DefaultFilterTableCellEditor(DefaultBuilder<C, T> builder) {
		this.inputComponent = builder.component;
		this.cellEditable = builder.cellEditable();
		this.shouldSelectCell = builder.shouldSelectCell == null ? new DefaultShouldSelectCell() : builder.shouldSelectCell;
		this.stopCellEditing = builder.stopCellEditing;
		this.resizeRow = builder.resizeRow;
		this.configuration = builder.configuration == null ? new DefaultCellEditorConfiguration<>() : builder.configuration;
	}

	@Override
	public ComponentValue<C, T> componentValue() {
		synchronized (inputComponent) {
			if (componentValue == null) {
				componentValue = inputComponent.get();
				configuration.accept(this);
			}

			return componentValue;
		}
	}

	@Override
	public Component getTableCellEditorComponent(JTable table, Object value, boolean isSelected, int row, int column) {
		this.editedRow = row;
		componentValue().set((T) value);

		// The editor is prepared before the selection is actually changed, see table.editCellAt in BasicTableUI.adjustSelection()
		// so isSelected may be false here, but the row is about to be selected (we are editing it, after all), so we set it
		// to true for the editor configuration, in order for JCheckBox to display the selection background correctly.
		return configure(componentValue().component(), table, value, true, row, column);
	}

	private static JComponent configure(JComponent component, JTable table, Object value, boolean isSelected, int row, int column) {
		TableCellRenderer renderer = table.getCellRenderer(row, column);
		if (component instanceof JCheckBox) {
			JComponent rendererComponent = (JComponent) renderer.getTableCellRendererComponent(table, value, isSelected, true, row, column);
			((JCheckBox) component).setHorizontalAlignment(SwingConstants.CENTER);
			component.setBackground(rendererComponent.getBackground());
			component.setBorder(rendererComponent.getBorder());
			component.setOpaque(true);
			component.setRequestFocusEnabled(false);
		}
		if (component instanceof JTextField && renderer instanceof FilterTableCellRenderer) {
			((JTextField) component).setHorizontalAlignment(((FilterTableCellRenderer<?, ?, ?>) renderer).horizontalAlignment());
		}

		return component;
	}

	@Override
	public @Nullable Object getCellEditorValue() {
		return componentValue().get();
	}

	@Override
	public boolean isCellEditable(EventObject event) {
		return cellEditable.apply(event);
	}

	@Override
	public boolean shouldSelectCell(EventObject event) {
		return shouldSelectCell.apply(event);
	}

	@Override
	public boolean stopCellEditing() {
		if (componentValue != null) {
			boolean committed = commit(componentValue.component());
			T value = componentValue.get();
			if (!committed || (value == null && incomplete(componentValue.component()))) {
				UIManager.getLookAndFeel().provideErrorFeedback(componentValue.component());

				return false;
			}
			if (stopCellEditing != null && !stopCellEditing.apply(value)) {
				return false;
			}
		}

		return super.stopCellEditing();
	}

	void updateUI() {
		if (componentValue != null) {
			componentValue.component().updateUI();
		}
	}

	boolean resizeRow(boolean resizeRowToFitEditor) {
		return resizeRow == null ? resizeRowToFitEditor : resizeRow;
	}

	// text typed but not yet the value, which in a form it becomes when the component loses the focus,
	// text left as it was not being committed, since it may show less than the value, a decimal number rounded
	private static boolean commit(JComponent component) {
		if (component instanceof JSpinner && ((JSpinner) component).getEditor() instanceof JSpinner.DefaultEditor) {
			JFormattedTextField textField = ((JSpinner.DefaultEditor) ((JSpinner) component).getEditor()).getTextField();
			try {
				if (!textField.getText().equals(textField.getFormatter().valueToString(textField.getValue()))) {
					textField.commitEdit();
				}
			}
			catch (ParseException e) {
				return false;
			}
		}
		else if (component instanceof JComboBox<?> && ((JComboBox<?>) component).isEditable()) {
			JComboBox<?> comboBox = (JComboBox<?>) component;
			Object item = comboBox.getEditor().getItem();
			Object selectedItem = comboBox.getSelectedItem();
			if (item != null && !item.equals(selectedItem == null ? "" : selectedItem)) {
				comboBox.setSelectedItem(item);
			}
		}

		return true;
	}

	// text which is no value, a date half typed or a number's sign alone
	private static boolean incomplete(JComponent component) {
		JTextComponent textComponent = textComponent(component);
		if (textComponent == null) {
			return false;
		}
		String text = textComponent.getText();
		if (textComponent instanceof JFormattedTextField) {
			AbstractFormatter formatter = ((JFormattedTextField) textComponent).getFormatter();
			if (formatter instanceof MaskFormatter) {
				try {
					// a mask shows its placeholders when empty
					return !text.equals(formatter.valueToString(null));
				}
				catch (ParseException e) {
					return false;
				}
			}
		}

		return !text.isEmpty();
	}

	private static @Nullable JTextComponent textComponent(JComponent component) {
		if (component instanceof TemporalInput<?>) {
			return ((TemporalInput<?>) component).temporalField();
		}
		if (component instanceof JTextComponent) {
			return (JTextComponent) component;
		}

		return null;
	}

	private final class DefaultShouldSelectCell implements Function<EventObject, Boolean> {

		@Override
		public Boolean apply(EventObject event) {
			if (componentValue().component() instanceof JComboBox<?> && event instanceof MouseEvent) {
				return ((MouseEvent) event).getID() != MOUSE_DRAGGED;
			}

			return true;
		}
	}

	private static final class DefaultCellEditorConfiguration<C extends JComponent, T> implements Consumer<FilterTableCellEditor<C, T>> {

		@Override
		public void accept(FilterTableCellEditor<C, T> cellEditor) {
			C editorComponent = cellEditor.componentValue().component();
			StopEditingOnEnter stopEditingOnEnter = new StopEditingOnEnter(cellEditor);
			if (editorComponent instanceof JCheckBox) {
				((JCheckBox) editorComponent).addActionListener(e -> cellEditor.stopCellEditing());
			}
			else if (editorComponent instanceof JComboBox) {
				new ComboBoxStopEditingOnEnter(cellEditor, (JComboBox<?>) editorComponent);
			}
			else if (editorComponent instanceof TextInput) {
				((TextInput) editorComponent).textField().addKeyListener(stopEditingOnEnter);
			}
			else if (editorComponent instanceof TemporalInput<?>) {
				((TemporalInput<?>) editorComponent).temporalField().addKeyListener(stopEditingOnEnter);
			}
			else if (editorComponent instanceof JSpinner) {
				JComponent editor = ((JSpinner) editorComponent).getEditor();
				editor.addKeyListener(stopEditingOnEnter);
				if (editor instanceof JSpinner.DefaultEditor) {
					((JSpinner.DefaultEditor) editor).getTextField().addKeyListener(stopEditingOnEnter);
				}
			}
			else {
				editorComponent.addKeyListener(stopEditingOnEnter);
			}
		}
	}

	private static final class DefaultComponentStep implements Builder.ComponentStep {

		@Override
		public <C extends JComponent, T> Builder<C, T> component(Supplier<ComponentValue<C, T>> component) {
			return new DefaultBuilder<>(requireNonNull(component));
		}
	}

	static final class DefaultBuilder<C extends JComponent, T> implements Builder<C, T> {

		static final ComponentStep COMPONENT_STEP = new DefaultComponentStep();

		private final Supplier<ComponentValue<C, T>> component;

		private @Nullable Function<EventObject, Boolean> cellEditable;
		private @Nullable Function<EventObject, Boolean> shouldSelectCell;
		private @Nullable Function<? super @Nullable T, Boolean> stopCellEditing;
		private int clickCountToStart = CLICK_COUNT_TO_START.getOrThrow();
		private @Nullable Boolean resizeRow;
		private @Nullable Consumer<FilterTableCellEditor<C, T>> configuration;

		private DefaultBuilder(Supplier<ComponentValue<C, T>> component) {
			this.component = component;
		}

		@Override
		public Builder<C, T> cellEditable(Function<EventObject, Boolean> cellEditable) {
			this.cellEditable = requireNonNull(cellEditable);
			return this;
		}

		@Override
		public Builder<C, T> shouldSelectCell(Function<EventObject, Boolean> shouldSelectCell) {
			this.shouldSelectCell = requireNonNull(shouldSelectCell);
			return this;
		}

		@Override
		public Builder<C, T> stopCellEditing(Function<? super @Nullable T, Boolean> stopCellEditing) {
			this.stopCellEditing = requireNonNull(stopCellEditing);
			return this;
		}

		@Override
		public Builder<C, T> clickCountToStart(int clickCountToStart) {
			this.clickCountToStart = clickCountToStart;
			return this;
		}

		@Override
		public Builder<C, T> resizeRow(boolean resizeRow) {
			this.resizeRow = resizeRow;
			return this;
		}

		@Override
		public Builder<C, T> configure(Consumer<FilterTableCellEditor<C, T>> cellEditor) {
			this.configuration = requireNonNull(cellEditor);
			return this;
		}

		@Override
		public FilterTableCellEditor<C, T> build() {
			return new DefaultFilterTableCellEditor<>(this);
		}

		private Function<EventObject, Boolean> cellEditable() {
			return cellEditable == null ? new DefaultCellEditable(clickCountToStart) : cellEditable;
		}
	}

	private static class StopEditingOnEnter extends KeyAdapter {

		private final CellEditor editor;

		private StopEditingOnEnter(CellEditor editor) {
			this.editor = editor;
		}

		@Override
		public final void keyPressed(KeyEvent e) {
			if (e.getKeyCode() == VK_ENTER && !e.isConsumed()) {
				onEnter();
				e.consume();
			}
		}

		protected void onEnter() {
			editor.stopCellEditing();
		}
	}

	private static final class ComboBoxStopEditingOnEnter extends StopEditingOnEnter {

		private static final String ENTER_PRESSED = "enterPressed";

		private final JComboBox<?> comboBox;

		private ComboBoxStopEditingOnEnter(CellEditor editor, JComboBox<?> comboBox) {
			super(editor);
			this.comboBox = comboBox;
			comboBox.addKeyListener(this);
			if (comboBox.isEditable()) {
				comboBox.getEditor().getEditorComponent().addKeyListener(this);
			}
		}

		@Override
		protected void onEnter() {
			if (comboBox.isPopupVisible()) {
				Action action = comboBox.getActionMap().get(ENTER_PRESSED);
				if (action != null) {
					action.actionPerformed(new ActionEvent(comboBox, 0, ""));
				}
			}
			super.onEnter();
		}
	}

	private static final class DefaultCellEditable implements Function<EventObject, Boolean> {

		// Shift or Ctrl with a click extends or toggles the selection
		private static final int MOUSE_MODIFIERS = CTRL_DOWN_MASK | SHIFT_DOWN_MASK | ALT_DOWN_MASK | META_DOWN_MASK;
		// Shift with a key types a capital
		private static final int KEY_MODIFIERS = CTRL_DOWN_MASK | ALT_DOWN_MASK | META_DOWN_MASK;

		private final int clickCountToStart;

		private DefaultCellEditable(int clickCountToStart) {
			this.clickCountToStart = clickCountToStart;
		}

		@Override
		public Boolean apply(EventObject event) {
			if (event instanceof KeyEvent) {
				return (((KeyEvent) event).getModifiersEx() & KEY_MODIFIERS) == 0;
			}
			if (event instanceof MouseEvent) {
				MouseEvent mouseEvent = (MouseEvent) event;

				return (mouseEvent.getModifiersEx() & MOUSE_MODIFIERS) == 0 && mouseEvent.getClickCount() >= clickCountToStart;
			}

			return true;
		}
	}

	private static final class DefaultFactory<R, C> implements Factory<R, C> {

		@Override
		public Optional<FilterTableCellEditor<?, ?>> create(C identifier, FilterTable<R, C> table) {
			Class<?> type = table.model().columns().type(identifier);
			FilterTableCellEditor<?, ?> cellEditor = null;
			if (type.equals(LocalTime.class)) {
				cellEditor = COMPONENT_STEP.component(new LocalTimeFieldSupplier()).build();
			}
			else if (type.equals(LocalDate.class)) {
				cellEditor = COMPONENT_STEP.component(new LocalDateFieldSupplier()).build();
			}
			else if (type.equals(LocalDateTime.class)) {
				cellEditor = COMPONENT_STEP.component(new LocalDateTimeFieldSupplier()).build();
			}
			else if (type.equals(OffsetDateTime.class)) {
				cellEditor = COMPONENT_STEP.component(new OffsetDateTimeFieldSupplier()).build();
			}
			else if (type.equals(Instant.class)) {
				cellEditor = COMPONENT_STEP.component(new InstantFieldSupplier()).build();
			}
			else if (type.equals(String.class)) {
				cellEditor = COMPONENT_STEP.component(new StringFieldSupplier()).build();
			}
			else if (type.equals(Character.class)) {
				cellEditor = COMPONENT_STEP.component(new CharacterFieldSupplier()).build();
			}
			else if (type.equals(Short.class)) {
				cellEditor = COMPONENT_STEP.component(new ShortFieldSupplier()).build();
			}
			else if (type.equals(Integer.class)) {
				cellEditor = COMPONENT_STEP.component(new IntegerFieldSupplier()).build();
			}
			else if (type.equals(Long.class)) {
				cellEditor = COMPONENT_STEP.component(new LongFieldSupplier()).build();
			}
			else if (type.equals(BigInteger.class)) {
				cellEditor = COMPONENT_STEP.component(new BigIntegerFieldSupplier()).build();
			}
			else if (type.equals(Double.class)) {
				cellEditor = COMPONENT_STEP.component(new DoubleFieldSupplier()).build();
			}
			else if (type.equals(BigDecimal.class)) {
				cellEditor = COMPONENT_STEP.component(new BigDecimalFieldSupplier()).build();
			}
			else if (type.equals(Boolean.class)) {
				cellEditor = COMPONENT_STEP.component(new CheckBoxSupplier()).build();
			}
			else if (type.isEnum()) {
				cellEditor = COMPONENT_STEP.component(new EnumComboBoxSupplier<>(type)).build();
			}

			return Optional.ofNullable(cellEditor);
		}

		private static final class LocalTimeFieldSupplier implements Supplier<ComponentValue<TemporalField<LocalTime>, LocalTime>> {
			@Override
			public ComponentValue<TemporalField<LocalTime>, LocalTime> get() {
				return localTimeField().buildValue();
			}
		}

		private static final class LocalDateFieldSupplier implements Supplier<ComponentValue<TemporalField<LocalDate>, LocalDate>> {
			@Override
			public ComponentValue<TemporalField<LocalDate>, LocalDate> get() {
				return localDateField().buildValue();
			}
		}

		private static final class LocalDateTimeFieldSupplier implements Supplier<ComponentValue<TemporalField<LocalDateTime>, LocalDateTime>> {
			@Override
			public ComponentValue<TemporalField<LocalDateTime>, LocalDateTime> get() {
				return localDateTimeField().buildValue();
			}
		}

		private static final class OffsetDateTimeFieldSupplier implements Supplier<ComponentValue<TemporalField<OffsetDateTime>, OffsetDateTime>> {
			@Override
			public ComponentValue<TemporalField<OffsetDateTime>, OffsetDateTime> get() {
				return offsetDateTimeField().buildValue();
			}
		}

		private static final class InstantFieldSupplier implements Supplier<ComponentValue<TemporalField<Instant>, Instant>> {
			@Override
			public ComponentValue<TemporalField<Instant>, Instant> get() {
				return instantField().buildValue();
			}
		}

		private static final class StringFieldSupplier implements Supplier<ComponentValue<JTextField, String>> {
			@Override
			public ComponentValue<JTextField, String> get() {
				return stringField().buildValue();
			}
		}

		private static final class CharacterFieldSupplier implements Supplier<ComponentValue<JTextField, Character>> {
			@Override
			public ComponentValue<JTextField, Character> get() {
				return characterField().buildValue();
			}
		}

		private static final class ShortFieldSupplier implements Supplier<ComponentValue<NumberField<Short>, Short>> {
			@Override
			public ComponentValue<NumberField<Short>, Short> get() {
				return shortField().buildValue();
			}
		}

		private static final class IntegerFieldSupplier implements Supplier<ComponentValue<NumberField<Integer>, Integer>> {
			@Override
			public ComponentValue<NumberField<Integer>, Integer> get() {
				return integerField().buildValue();
			}
		}

		private static final class LongFieldSupplier implements Supplier<ComponentValue<NumberField<Long>, Long>> {
			@Override
			public ComponentValue<NumberField<Long>, Long> get() {
				return longField().buildValue();
			}
		}

		private static final class BigIntegerFieldSupplier implements Supplier<ComponentValue<NumberField<BigInteger>, BigInteger>> {
			@Override
			public ComponentValue<NumberField<BigInteger>, BigInteger> get() {
				return bigIntegerField().buildValue();
			}
		}

		private static final class DoubleFieldSupplier implements Supplier<ComponentValue<NumberField<Double>, Double>> {
			@Override
			public ComponentValue<NumberField<Double>, Double> get() {
				return doubleField().buildValue();
			}
		}

		private static final class BigDecimalFieldSupplier implements Supplier<ComponentValue<NumberField<BigDecimal>, BigDecimal>> {
			@Override
			public ComponentValue<NumberField<BigDecimal>, BigDecimal> get() {
				return bigDecimalField().buildValue();
			}
		}

		private static final class CheckBoxSupplier implements Supplier<ComponentValue<JCheckBox, Boolean>> {
			@Override
			public ComponentValue<JCheckBox, Boolean> get() {
				return checkBox().buildValue();
			}
		}

		private static final class EnumComboBoxSupplier<T> implements Supplier<ComponentValue<JComboBox<T>, T>> {

			private final Class<T> type;

			private EnumComboBoxSupplier(Class<T> type) {
				this.type = type;
			}

			@Override
			public ComponentValue<JComboBox<T>, T> get() {
				return comboBox().model(SwingFilterComboBoxModel.builder()
								.items(asList(type.getEnumConstants()))
								.build()).buildValue();
			}
		}
	}
}
