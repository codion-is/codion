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
package is.codion.swing.common.ui.icon;

import is.codion.common.reactive.value.Value;
import is.codion.swing.common.ui.scaler.Scaler;

import javax.swing.UIManager;
import java.awt.Color;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

import static java.util.Objects.requireNonNull;
import static javax.swing.UIManager.getColor;

final class DefaultSVGIcons implements SVGIcons {

	private final Map<String, SVGIcon> icons = new HashMap<>();

	private final OnLookAndFeelChanged onLookAndFeelChanged = new OnLookAndFeelChanged();
	private final OnScalingChanged onScalingChanged = new OnScalingChanged();

	private final int size;
	private final Value<Color> color = Value.builder()
					.nonNull(COLOR.optional().orElseGet(() -> getColor("Button.foreground")))
					.consumer(this::onColorChanged)
					.build();

	DefaultSVGIcons(int size) {
		this.size = size;
		UIManager.addPropertyChangeListener(onLookAndFeelChanged);
		Scaler.SCALING.addWeakListener(onScalingChanged);
	}

	@Override
	public Value<Color> color() {
		return color;
	}

	@Override
	public int size() {
		return size;
	}

	@Override
	public void put(String identifier, URL svgUrl) {
		put(identifier, SVGIcon.svgIcon(svgUrl, Scaler.scale(size), color.getOrThrow()));
	}

	@Override
	public void put(String identifier, SVGIcon icon) {
		if (icons.containsKey(requireNonNull(identifier))) {
			throw new IllegalArgumentException("Icon has already been added: " + identifier);
		}
		icons.put(identifier, requireNonNull(icon));
	}

	@Override
	public SVGIcon get(String identifier) {
		synchronized (icons) {
			if (!icons.containsKey(requireNonNull(identifier))) {
				throw new IllegalArgumentException("No icon found with identifier: " + identifier);
			}

			return icons.get(identifier);
		}
	}

	private void onColorChanged(Color color) {
		synchronized (icons) {
			icons.values().forEach(icon -> icon.color(color));
		}
	}

	private final class OnScalingChanged implements Runnable {

		@Override
		public void run() {
			synchronized (icons) {
				icons.replaceAll((identifier, svgIcon) -> svgIcon.derive(Scaler.scale(svgIcon.size())));
			}
		}
	}

	private final class OnLookAndFeelChanged implements PropertyChangeListener {

		private static final String LOOK_AND_FEEL_PROPERTY = "lookAndFeel";

		@Override
		public void propertyChange(PropertyChangeEvent propertyChangeEvent) {
			if (propertyChangeEvent.getPropertyName().equals(LOOK_AND_FEEL_PROPERTY)) {
				color.set(getColor("Button.foreground"));
			}
		}
	}
}
