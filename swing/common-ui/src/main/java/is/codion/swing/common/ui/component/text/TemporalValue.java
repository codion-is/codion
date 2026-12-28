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
 * Copyright (c) 2022 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.common.ui.component.text;

import is.codion.swing.common.ui.component.value.AbstractComponentValue;

import org.jspecify.annotations.Nullable;

import javax.swing.JComponent;
import java.time.temporal.Temporal;

import static javax.swing.SwingUtilities.invokeLater;

/**
 * The value of a {@link TemporalField}, or of a component containing one.
 */
final class TemporalValue<C extends JComponent, T extends Temporal> extends AbstractComponentValue<C, T> {

	private final TemporalField<T> temporalField;

	TemporalValue(C component, TemporalField<T> temporalField) {
		super(component);
		this.temporalField = temporalField;
		this.temporalField.observable().addListener(this::onChanged);
	}

	@Override
	protected @Nullable T getComponentValue() {
		return temporalField.get();
	}

	/**
	 * Edited as text, passing through intermediate values, so a rejected one is not restored, see {@link #onChanged()}
	 */
	@Override
	protected boolean validateChanges() {
		return false;
	}

	@Override
	protected void setComponentValue(@Nullable T value) {
		temporalField.set(value);
	}

	private void onChanged() {
		try {
			validate(get());
		}
		catch (IllegalArgumentException e) {
			// not while the text is being edited, which would keep the caret from moving on, the next character typed
			// then replacing the one just typed, 2019 typed as 2093
			invokeLater(() -> {
				throw e;
			});
			return;
		}
		notifyObserver();
	}
}
