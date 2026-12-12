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
 * Copyright (c) 2023 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.framework.ui.component;

import is.codion.common.reactive.state.ObservableState;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.swing.common.ui.component.builder.AbstractComponentValueBuilder;
import is.codion.swing.common.ui.component.builder.ComponentValueBuilder;
import is.codion.swing.common.ui.component.indicator.ValidationIndicator;
import is.codion.swing.common.ui.component.text.TextFieldBuilder;
import is.codion.swing.common.ui.component.value.AbstractComponentValue;
import is.codion.swing.common.ui.component.value.ComponentValue;
import is.codion.swing.common.ui.key.KeyEvents;
import is.codion.swing.common.ui.key.TransferFocusOnEnter;
import is.codion.swing.framework.model.component.SwingEntityComboBoxModel;
import is.codion.swing.framework.ui.EntityEditPanel;

import org.jspecify.annotations.Nullable;

import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static is.codion.swing.common.ui.control.Control.command;
import static is.codion.swing.framework.ui.component.EntityComponents.entityComponents;
import static is.codion.swing.framework.ui.component.EntityControls.*;
import static java.awt.ComponentOrientation.getOrientation;
import static java.awt.event.KeyEvent.VK_ENTER;
import static java.util.Objects.requireNonNull;

/**
 * A {@link EntityComboBox} based input component, with optional buttons for adding and editing items
 * and an optional selector field.
 * @see Builder#selectorField(Attribute)
 */
public final class EntityComboBoxInput extends JPanel {

	private final EntityComboBox comboBox;
	private final @Nullable JTextField selectorField;
	private final List<AbstractButton> buttons = new ArrayList<>(0);

	private EntityComboBoxInput(DefaultBuilder builder) {
		comboBox = builder.createComboBox();
		selectorField = builder.createSelectorField();
		List<Action> actions = new ArrayList<>();
		if (builder.includeAddButton) {
			comboBox.addControl().ifPresent(actions::add);
		}
		if (builder.includeEditButton) {
			comboBox.editControl().ifPresent(actions::add);
		}
		setLayout(new BorderLayout());
		add(createButtonPanel(comboBox, builder.buttonsFocusable, builder.buttonLocation,
						buttons, actions.toArray(new Action[0])), BorderLayout.CENTER);
		if (selectorField != null) {
			add(selectorField, selectorFieldLocation());
			comboBox.enableKeyStrokes(selectorField);
		}
		addFocusListener(new InputFocusAdapter(selectorField == null ? comboBox : selectorField));
	}

	/**
	 * @return the {@link EntityComboBox}
	 */
	public EntityComboBox comboBox() {
		return comboBox;
	}

	/**
	 * @return the selector field, an empty {@link Optional} in case none was included
	 * @see Builder#selectorField(Attribute)
	 */
	public Optional<JTextField> selectorField() {
		return Optional.ofNullable(selectorField);
	}

	// The baseline of the combo box, which spans the full height of this panel, the buttons beside it
	@Override
	public int getBaseline(int width, int height) {
		return comboBox.getBaseline(width, height);
	}

	@Override
	public BaselineResizeBehavior getBaselineResizeBehavior() {
		return comboBox.getBaselineResizeBehavior();
	}

	@Override
	public void setEnabled(boolean enabled) {
		super.setEnabled(enabled);
		comboBox.setEnabled(enabled);
		if (selectorField != null) {
			selectorField.setEnabled(enabled);
		}
	}

	@Override
	public void setToolTipText(@Nullable String text) {
		comboBox.setToolTipText(text);
		if (selectorField != null) {
			selectorField.setToolTipText(text);
		}
	}

	/**
	 * @return a {@link Builder.ModelStep}
	 */
	public static Builder.ModelStep builder() {
		return DefaultBuilder.MODEL;
	}

	/**
	 * A builder for a {@link EntityComboBoxInput}
	 */
	public interface Builder extends ComponentValueBuilder<EntityComboBoxInput, Entity, Builder> {

		/**
		 * Provides a {@link Builder}
		 */
		interface ModelStep {

			/**
			 * @param model the combo box model
			 * @return a new builder instance
			 */
			Builder model(SwingEntityComboBoxModel model);
		}

		/**
		 * An edit panel is required for the add and edit buttons.
		 * @param editPanel the edit panel supplier
		 * @return this builder instance
		 */
		Builder editPanel(Supplier<EntityEditPanel> editPanel);

		/**
		 * Includes a selector field before the combo box, for selecting an item by a value, such as a code, typed into it.
		 * <ul>
		 * <li>The field is based on the attribute, its type, format and maximum length, and displays its value in the item selected.
		 * <li>Typing a value selects the first item with an equal one, a value no item has clearing the selection.
		 * <li>The input passes the focus on to the field, Enter in it transferring the focus past the combo box, the item selected,
		 * given {@link #transferFocusOnEnter(boolean)}.
		 * <li>The add and edit key strokes of the combo box are enabled in the field as well, as is the validation indicator.
		 * </ul>
		 * @param attribute the attribute of the combo box entity which value to select by
		 * @param <T> the value type
		 * @return this builder instance
		 * @throws IllegalArgumentException in case the attribute is not one of the combo box entity
		 * @see SwingEntityComboBoxModel#selector(Attribute)
		 */
		<T> Builder selectorField(Attribute<T> attribute);

		/**
		 * Includes a selector field before the combo box, configured by the given consumer.
		 * @param attribute the attribute of the combo box entity which value to select by
		 * @param field configures the selector field, columns(2) and selectAllOnFocusGained(true) by default
		 * @param <T> the value type
		 * @return this builder instance
		 * @throws IllegalArgumentException in case the attribute is not one of the combo box entity
		 * @see #selectorField(Attribute)
		 */
		<T> Builder selectorField(Attribute<T> attribute, Consumer<TextFieldBuilder<?, T, ?>> field);

		/**
		 * @param includeAddButton true if an 'Add' button should be included, given an edit panel
		 * @return this builder instance
		 * @see #editPanel(Supplier)
		 */
		Builder includeAddButton(boolean includeAddButton);

		/**
		 * @param includeEditButton true if an 'Edit' button should be included, given an edit panel
		 * @return this builder instance
		 * @see #editPanel(Supplier)
		 */
		Builder includeEditButton(boolean includeEditButton);

		/**
		 * @param confirmAdd true if adding an item should be confirmed
		 * @return this builder instance
		 */
		Builder confirmAdd(boolean confirmAdd);

		/**
		 * @param confirmEdit true if editing an item should be confirmed
		 * @return this builder instance
		 */
		Builder confirmEdit(boolean confirmEdit);

		/**
		 * Default false
		 * @param buttonsFocusable true if the buttons should be focusable
		 * @return this builder instance
		 */
		Builder buttonsFocusable(boolean buttonsFocusable);

		/**
		 * Must be one of {@link BorderLayout#WEST} or {@link BorderLayout#EAST}.
		 * @param buttonLocation the button location
		 * @return this builder instance
		 * @throws IllegalArgumentException in case the value is not one of {@link BorderLayout#WEST} or {@link BorderLayout#EAST}
		 */
		Builder buttonLocation(String buttonLocation);

		/**
		 * @param preferredComboBoxWidth the preferred combo box width
		 * @return this builder instance
		 */
		Builder preferredComboBoxWidth(int preferredComboBoxWidth);

		/**
		 * @return a new {@link EntityComboBoxInput} based on this builder
		 */
		EntityComboBoxInput build();
	}

	// The leading side, opposite the buttons by default
	private static String selectorFieldLocation() {
		return getOrientation(Locale.getDefault()).isLeftToRight() ? BorderLayout.WEST : BorderLayout.EAST;
	}

	private static final class InputFocusAdapter extends FocusAdapter {

		private final JComponent component;

		private InputFocusAdapter(JComponent component) {
			this.component = component;
		}

		@Override
		public void focusGained(FocusEvent e) {
			component.requestFocusInWindow();
		}
	}

	private static final class DefaultModelStep implements Builder.ModelStep {

		@Override
		public Builder model(SwingEntityComboBoxModel model) {
			return new DefaultBuilder(requireNonNull(model));
		}
	}

	private static final class DefaultBuilder extends AbstractComponentValueBuilder<EntityComboBoxInput, Entity, Builder> implements Builder {

		private static final ModelStep MODEL = new DefaultModelStep();

		private final SwingEntityComboBoxModel comboBoxModel;
		private final EntityComboBox.Builder entityComboBoxBuilder;

		private boolean includeAddButton;
		private boolean includeEditButton;
		private boolean buttonsFocusable;
		private String buttonLocation = defaultButtonLocation();
		private @Nullable SelectorField<?> selectorField;

		private DefaultBuilder(SwingEntityComboBoxModel comboBoxModel) {
			this.comboBoxModel = comboBoxModel;
			this.entityComboBoxBuilder = EntityComboBox.builder()
							.model(comboBoxModel);
		}

		@Override
		public Builder editPanel(Supplier<EntityEditPanel> editPanel) {
			this.entityComboBoxBuilder.editPanel(editPanel);
			return this;
		}

		@Override
		public <T> Builder selectorField(Attribute<T> attribute) {
			return selectorField(attribute, field -> {});
		}

		@Override
		public <T> Builder selectorField(Attribute<T> attribute, Consumer<TextFieldBuilder<?, T, ?>> field) {
			comboBoxModel.entityDefinition().attributes().definition(requireNonNull(attribute));
			this.selectorField = new SelectorField<>(attribute, requireNonNull(field));
			return this;
		}

		@Override
		public Builder includeAddButton(boolean includeAddButton) {
			this.includeAddButton = includeAddButton;
			return this;
		}

		@Override
		public Builder includeEditButton(boolean includeEditButton) {
			this.includeEditButton = includeEditButton;
			return this;
		}

		@Override
		public Builder confirmAdd(boolean confirmAdd) {
			this.entityComboBoxBuilder.confirmAdd(confirmAdd);
			return this;
		}

		@Override
		public Builder confirmEdit(boolean confirmEdit) {
			this.entityComboBoxBuilder.confirmEdit(confirmEdit);
			return this;
		}

		@Override
		public Builder buttonsFocusable(boolean buttonsFocusable) {
			this.buttonsFocusable = buttonsFocusable;
			return this;
		}

		@Override
		public Builder buttonLocation(String buttonLocation) {
			this.buttonLocation = validateButtonLocation(buttonLocation);
			return this;
		}

		@Override
		public Builder preferredComboBoxWidth(int preferredComboBoxWidth) {
			entityComboBoxBuilder.preferredWidth(preferredComboBoxWidth);
			return this;
		}

		@Override
		protected EntityComboBoxInput createComponent() {
			return new EntityComboBoxInput(this);
		}

		@Override
		protected ComponentValue<EntityComboBoxInput, Entity> createValue(EntityComboBoxInput component) {
			return new EntityComboBoxInputValue(component);
		}

		@Override
		protected void enable(TransferFocusOnEnter transferFocusOnEnter, EntityComboBoxInput component) {
			transferFocusOnEnter.enable(component.comboBox());
			transferFocusOnEnter.enable(component.buttons.toArray(new JComponent[0]));
			if (component.selectorField != null) {
				enable(transferFocusOnEnter, component.selectorField, component.comboBox);
			}
		}

		@Override
		protected void enable(ValidationIndicator validationIndicator, EntityComboBoxInput component, ObservableState invalid, ObservableState warned) {
			validationIndicator.enable(component.comboBox, invalid, warned);
			if (component.selectorField != null) {
				validationIndicator.enable(component.selectorField, invalid, warned);
			}
		}

		@Override
		protected JComponent input(EntityComboBoxInput component) {
			return component.comboBox;
		}

		@Override
		protected void setName(EntityComboBoxInput component, String name) {
			super.setName(component, name);
			component.comboBox.setName(name);
			component.comboBox.getEditor().getEditorComponent().setName(name);
			if (component.selectorField != null) {
				component.selectorField.setName(name + ":selector");
			}
		}

		private EntityComboBox createComboBox() {
			return entityComboBoxBuilder.build();
		}

		private @Nullable JTextField createSelectorField() {
			return selectorField == null ? null : selectorField.build(comboBoxModel);
		}

		// Enter in the selector field transfers the focus past the combo box, the item being selected
		private static void enable(TransferFocusOnEnter transferFocusOnEnter, JTextField selectorField, EntityComboBox comboBox) {
			if (transferFocusOnEnter != TransferFocusOnEnter.BACKWARD) {
				KeyEvents.builder()
								.keyCode(VK_ENTER)
								.action(command(() -> transferFocusPast(comboBox)))
								.enable(selectorField);
			}
			if (transferFocusOnEnter != TransferFocusOnEnter.FORWARD) {
				TransferFocusOnEnter.BACKWARD.enable(selectorField);
			}
		}

		// From the editor of an editable combo box, completion included, which follows the combo box itself
		private static void transferFocusPast(EntityComboBox comboBox) {
			(comboBox.isEditable() ? comboBox.getEditor().getEditorComponent() : comboBox).transferFocus();
		}

		private static final class SelectorField<T> {

			private final Attribute<T> attribute;
			private final Consumer<TextFieldBuilder<?, T, ?>> field;

			private SelectorField(Attribute<T> attribute, Consumer<TextFieldBuilder<?, T, ?>> field) {
				this.attribute = attribute;
				this.field = field;
			}

			private <C extends JTextField, B extends TextFieldBuilder<C, T, B>> JTextField build(SwingEntityComboBoxModel comboBoxModel) {
				TextFieldBuilder<C, T, B> builder = entityComponents(comboBoxModel.entityDefinition()).textField(attribute);
				builder.link(comboBoxModel.selector(attribute))
								.columns(2)
								.selectAllOnFocusGained(true);
				field.accept(builder);

				return builder.build();
			}
		}

		private static class EntityComboBoxInputValue extends AbstractComponentValue<EntityComboBoxInput, Entity> {

			private EntityComboBoxInputValue(EntityComboBoxInput component) {
				super(component);
				component.comboBox.getModel().selection().item().addListener(this::notifyObserver);
			}

			@Override
			protected @Nullable Entity getComponentValue() {
				return component().comboBox.model().selection().item().get();
			}

			@Override
			protected void setComponentValue(@Nullable Entity entity) {
				component().comboBox.model().selection().item().set(entity);
			}
		}
	}
}
