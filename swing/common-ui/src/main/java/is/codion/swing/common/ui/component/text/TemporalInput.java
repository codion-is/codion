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
package is.codion.swing.common.ui.component.text;

import is.codion.common.reactive.state.ObservableState;
import is.codion.swing.common.ui.component.Components;
import is.codion.swing.common.ui.component.builder.AbstractComponentValueBuilder;
import is.codion.swing.common.ui.component.builder.ComponentValueBuilder;
import is.codion.swing.common.ui.component.calendar.CalendarPanel;
import is.codion.swing.common.ui.component.indicator.ValidationIndicator;
import is.codion.swing.common.ui.component.value.AbstractComponentValue;
import is.codion.swing.common.ui.component.value.ComponentValue;
import is.codion.swing.common.ui.key.TransferFocusOnEnter;

import org.jspecify.annotations.Nullable;

import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.time.temporal.Temporal;
import java.util.Optional;

import static is.codion.swing.common.ui.component.Components.panel;
import static java.util.Objects.requireNonNull;

/**
 * A panel for a TemporalField with button for displaying a calendar
 * @param <T> the Temporal type supplied by this panel
 * @see CalendarPanel#supports(Class)
 */
public final class TemporalInput<T extends Temporal> extends JPanel {

	private final TemporalField<T> temporalField;
	private final JButton button;

	TemporalInput(DefaultBuilder<T> builder) {
		temporalField = requireNonNull(builder.createTemporalField());
		button = createButton(builder);
		initializeUI();
	}

	/**
	 * @return the temporal input field
	 */
	public TemporalField<T> temporalField() {
		return temporalField;
	}

	// The baseline of the field, which spans the full height of this panel, the button beside it
	@Override
	public int getBaseline(int width, int height) {
		return temporalField.getBaseline(width, height);
	}

	@Override
	public BaselineResizeBehavior getBaselineResizeBehavior() {
		return temporalField.getBaselineResizeBehavior();
	}

	/**
	 * @return the calendar button
	 */
	public JButton calendarButton() {
		return button;
	}

	/**
	 * @return the Temporal value currently being displayed, an empty Optional in case of an incomplete/unparseable date
	 */
	public Optional<T> optional() {
		return temporalField.optional();
	}

	/**
	 * @return the Temporal value currently being displayed, null in case of an incomplete/unparseable date
	 */
	public @Nullable T get() {
		return temporalField.get();
	}

	/**
	 * Sets the date in the input field, clears the field if {@code date} is null.
	 * @param temporal the temporal value to set
	 */
	public void set(@Nullable Temporal temporal) {
		temporalField.set(temporal);
	}

	@Override
	public void setEnabled(boolean enabled) {
		super.setEnabled(enabled);
		temporalField.setEnabled(enabled);
	}

	@Override
	public void setToolTipText(@Nullable String text) {
		temporalField.setToolTipText(text);
	}

	/**
	 * @return a {@link Builder.TemporalTypeStep}
	 */
	public static Builder.TemporalTypeStep builder() {
		return DefaultBuilder.TEMPORAL_TYPE;
	}

	/**
	 * Builds a {@link TemporalInput}
	 * <p>
	 * A {@link #validator(is.codion.common.reactive.value.Value.Validator)} validates a value being set. A value typed
	 * is not refused by the field, its text passing through other dates and times on the way: the field shows it and
	 * holds it as its value, a linked value refusing it, the exception thrown as its last character is typed.
	 * @param <T> the temporal type
	 */
	public interface Builder<T extends Temporal> extends ComponentValueBuilder<TemporalInput<T>, T, Builder<T>> {

		/**
		 * Provides a {@link TemporalInput.Builder}
		 */
		interface TemporalTypeStep {

			/**
			 * @param <T> the value type
			 * @param type the temporal type class
			 * @return a builder for a temporal panel
			 */
			<T extends Temporal> Builder<T> type(Class<T> type);
		}

		/**
		 * @param dateTimePattern the date time pattern
		 * @return this builder instance
		 */
		Builder<T> dateTimePattern(String dateTimePattern);

		/**
		 * @param selectAllOnFocusGained if true the component will select contents on focus gained
		 * @return this builder instance
		 */
		Builder<T> selectAllOnFocusGained(boolean selectAllOnFocusGained);

		/**
		 * @param columns the number of colums in the temporal field
		 * @return this builder instance
		 */
		Builder<T> columns(int columns);

		/**
		 * @param updateOn specifies when the underlying value should be updated
		 * @return this builder instance
		 */
		Builder<T> updateOn(UpdateOn updateOn);

		/**
		 * Default false.
		 * @param buttonFocusable true if the calendar button should be focusable
		 * @return this builder instance
		 */
		Builder<T> buttonFocusable(boolean buttonFocusable);

		/**
		 * @param focusLostBehaviour the focus lost behaviour, JFormattedTextField.COMMIT by default
		 * @return this builder instance
		 * @see JFormattedTextField#COMMIT
		 * @see JFormattedTextField#COMMIT_OR_REVERT
		 * @see JFormattedTextField#REVERT
		 * @see JFormattedTextField#PERSIST
		 */
		Builder<T> focusLostBehaviour(int focusLostBehaviour);

		/**
		 * @param calendarIcon the calendar icon, null for none
		 * @return this builder instance
		 */
		Builder<T> calendarIcon(@Nullable ImageIcon calendarIcon);

		/**
		 * @param adjustable whether the date can be adjusted using the keyboard
		 * (UP/DOWN arrows by default) to increment/decrement the date component under cursor
		 * @return this builder instance
		 * @see TemporalField#ADJUSTABLE
		 */
		Builder<T> adjustable(boolean adjustable);
	}

	private void initializeUI() {
		setLayout(new BorderLayout());
		add(temporalField, BorderLayout.CENTER);
		add(panel()
						.layout(new GridLayout(1, 1, 0, 0))
						.add(button)
						.build(), BorderLayout.EAST);
		addFocusListener(new InputFocusAdapter(temporalField));
	}

	private static final class InputFocusAdapter extends FocusAdapter {

		private final JFormattedTextField inputField;

		private InputFocusAdapter(JFormattedTextField inputField) {
			this.inputField = inputField;
		}

		@Override
		public void focusGained(FocusEvent e) {
			inputField.requestFocusInWindow();
		}
	}

	private JButton createButton(DefaultBuilder<T> builder) {
		return Components.button()
						.control(temporalField.calendarControl().orElseThrow(() ->
										new IllegalArgumentException("TemporalField does not support a calendar for: " +
														temporalField.type())))
						.focusable(builder.buttonFocusable)
						.preferredSize(new Dimension(temporalField.getPreferredSize().height, temporalField.getPreferredSize().height))
						.build();
	}

	private static final class DefaultTemporalTypeStep implements Builder.TemporalTypeStep {

		@Override
		public <T extends Temporal> Builder<T> type(Class<T> type) {
			return new DefaultBuilder<>(type);
		}
	}

	private static final class DefaultBuilder<T extends Temporal>
					extends AbstractComponentValueBuilder<TemporalInput<T>, T, Builder<T>>
					implements Builder<T> {

		private static final TemporalTypeStep TEMPORAL_TYPE = new DefaultTemporalTypeStep();

		private final TemporalField.Builder<T> temporalFieldBuilder;

		private boolean buttonFocusable;
		private UpdateOn updateOn = UpdateOn.VALUE_CHANGE;

		private DefaultBuilder(Class<T> type) {
			if (!CalendarPanel.supports(type)) {
				throw new IllegalArgumentException("CalendarPanel does not support temporal type: " + type);
			}
			temporalFieldBuilder = TemporalField.builder().type(type);
		}

		@Override
		public Builder<T> dateTimePattern(String dateTimePattern) {
			temporalFieldBuilder.dateTimePattern(dateTimePattern);
			return this;
		}

		@Override
		public Builder<T> selectAllOnFocusGained(boolean selectAllOnFocusGained) {
			temporalFieldBuilder.selectAllOnFocusGained(selectAllOnFocusGained);
			return this;
		}

		@Override
		public Builder<T> columns(int columns) {
			temporalFieldBuilder.columns(columns);
			return this;
		}

		@Override
		public Builder<T> updateOn(UpdateOn updateOn) {
			this.updateOn = requireNonNull(updateOn);
			return this;
		}

		@Override
		public Builder<T> buttonFocusable(boolean buttonFocusable) {
			this.buttonFocusable = buttonFocusable;
			return this;
		}

		@Override
		public Builder<T> focusLostBehaviour(int focusLostBehaviour) {
			temporalFieldBuilder.focusLostBehaviour(focusLostBehaviour);
			return this;
		}

		@Override
		public Builder<T> calendarIcon(@Nullable ImageIcon calendarIcon) {
			temporalFieldBuilder.calendarIcon(calendarIcon);
			return this;
		}

		@Override
		public Builder<T> adjustable(boolean adjustable) {
			temporalFieldBuilder.adjustable(adjustable);
			return this;
		}

		@Override
		protected TemporalInput<T> createComponent() {
			return new TemporalInput<>(this);
		}

		@Override
		protected ComponentValue<TemporalInput<T>, T> createValue(TemporalInput<T> component) {
			return new TemporalInputValue<>(component, updateOn);
		}

		@Override
		protected void enable(TransferFocusOnEnter transferFocusOnEnter, TemporalInput<T> component) {
			transferFocusOnEnter.enable(component.temporalField);
			transferFocusOnEnter.enable(component.button);
		}

		@Override
		protected void enable(ValidationIndicator validationIndicator, TemporalInput<T> component, ObservableState invalid, ObservableState warned) {
			validationIndicator.enable(component.temporalField, invalid, warned);
		}

		@Override
		protected JComponent input(TemporalInput<T> component) {
			return component.temporalField;
		}

		@Override
		protected void setName(TemporalInput<T> component, String name) {
			super.setName(component, name);
			component.temporalField.setName(name);
		}

		private TemporalField<T> createTemporalField() {
			return temporalFieldBuilder.build();
		}
	}

	private static final class TemporalInputValue<T extends Temporal> extends AbstractComponentValue<TemporalInput<T>, T> {

		private TemporalInputValue(TemporalInput<T> temporalInput, UpdateOn updateOn) {
			super(temporalInput);
			if (updateOn == UpdateOn.VALUE_CHANGE) {
				temporalInput.temporalField().observable().addListener(this::notifyObserver);
			}
			else {
				NotifyOnFocusLost notifyOnFocusLost = new NotifyOnFocusLost();
				temporalInput.temporalField().addFocusListener(notifyOnFocusLost);
				// the calendar may be confirmed with the focus on the button
				temporalInput.calendarButton().addFocusListener(notifyOnFocusLost);
			}
		}

		@Override
		protected boolean validateChanges() {
			return false; //edited as text, passing through intermediate values
		}

		@Override
		protected @Nullable T getComponentValue() {
			return component().get();
		}

		@Override
		protected void setComponentValue(@Nullable T value) {
			component().set(value);
		}

		private final class NotifyOnFocusLost extends FocusAdapter {

			@Override
			public void focusLost(FocusEvent e) {
				if (!e.isTemporary()) {
					notifyObserver();
				}
			}
		}
	}
}
