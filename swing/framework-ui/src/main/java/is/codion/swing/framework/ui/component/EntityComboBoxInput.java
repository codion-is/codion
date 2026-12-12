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
import is.codion.swing.common.ui.component.builder.AbstractComponentValueBuilder;
import is.codion.swing.common.ui.component.builder.ComponentValueBuilder;
import is.codion.swing.common.ui.component.indicator.ValidationIndicator;
import is.codion.swing.common.ui.component.value.AbstractComponentValue;
import is.codion.swing.common.ui.component.value.ComponentValue;
import is.codion.swing.common.ui.key.TransferFocusOnEnter;
import is.codion.swing.framework.model.component.SwingEntityComboBoxModel;
import is.codion.swing.framework.ui.EntityEditPanel;

import org.jspecify.annotations.Nullable;

import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static is.codion.swing.framework.ui.component.EntityControls.*;
import static java.util.Objects.requireNonNull;

/**
 * A {@link EntityComboBox} based input component, with optional buttons for adding and editing items.
 */
public final class EntityComboBoxInput extends JPanel {

	private final EntityComboBox comboBox;
	private final List<AbstractButton> buttons = new ArrayList<>(0);

	private EntityComboBoxInput(DefaultBuilder builder) {
		comboBox = builder.createComboBox();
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
		addFocusListener(new InputFocusAdapter(comboBox));
	}

	/**
	 * @return the {@link EntityComboBox}
	 */
	public EntityComboBox comboBox() {
		return comboBox;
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
	}

	@Override
	public void setToolTipText(@Nullable String text) {
		comboBox.setToolTipText(text);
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
		 * Provides a {@link EditPanelStep}
		 */
		interface ModelStep {

			/**
			 * @param model the search model
			 * @return a {@link EditPanelStep}
			 */
			EditPanelStep model(SwingEntityComboBoxModel model);
		}

		/**
		 * Provides a {@link Builder}
		 */
		interface EditPanelStep {

			/**
			 * @param editPanel the edit panel supplier
			 * @return a new builder instance
			 */
			Builder editPanel(Supplier<EntityEditPanel> editPanel);
		}

		/**
		 * @param includeAddButton true if an 'Add' button should be included
		 * @return this builder instance
		 */
		Builder includeAddButton(boolean includeAddButton);

		/**
		 * @param includeEditButton true if an 'Edit' button should be included
		 * @return this builder instance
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

	private static final class InputFocusAdapter extends FocusAdapter {

		private final EntityComboBox comboBox;

		private InputFocusAdapter(EntityComboBox comboBox) {
			this.comboBox = comboBox;
		}

		@Override
		public void focusGained(FocusEvent e) {
			comboBox.requestFocusInWindow();
		}
	}

	private static final class DefaultModelStep implements Builder.ModelStep {

		@Override
		public Builder.EditPanelStep model(SwingEntityComboBoxModel model) {
			return new DefaultEditPanelStep(requireNonNull(model));
		}
	}

	private static class DefaultEditPanelStep implements Builder.EditPanelStep {

		private final SwingEntityComboBoxModel comboBoxModel;

		private DefaultEditPanelStep(SwingEntityComboBoxModel comboBoxModel) {
			this.comboBoxModel = comboBoxModel;
		}

		@Override
		public Builder editPanel(Supplier<EntityEditPanel> editPanel) {
			return new DefaultBuilder(comboBoxModel, editPanel);
		}
	}

	private static final class DefaultBuilder extends AbstractComponentValueBuilder<EntityComboBoxInput, Entity, Builder> implements Builder {

		private static final ModelStep MODEL = new DefaultModelStep();

		private final EntityComboBox.Builder entityComboBoxBuilder;

		private boolean includeAddButton;
		private boolean includeEditButton;
		private boolean buttonsFocusable;
		private String buttonLocation = defaultButtonLocation();

		private DefaultBuilder(SwingEntityComboBoxModel comboBoxModel, Supplier<EntityEditPanel> editPanelSupplier) {
			this.entityComboBoxBuilder = EntityComboBox.builder()
							.model(comboBoxModel)
							.editPanel(editPanelSupplier);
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
		}

		@Override
		protected void enable(ValidationIndicator validationIndicator, EntityComboBoxInput component, ObservableState invalid, ObservableState warned) {
			validationIndicator.enable(component.comboBox, invalid, warned);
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
		}

		private EntityComboBox createComboBox() {
			return entityComboBoxBuilder.build();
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
