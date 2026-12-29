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
package is.codion.swing.common.ui.dialog;

import is.codion.common.reactive.observable.Observable;
import is.codion.common.reactive.value.Value;
import is.codion.swing.common.ui.UIManagerDefaults;
import is.codion.swing.common.ui.ancestor.Ancestor;
import is.codion.swing.common.ui.key.KeyEvents;

import org.jspecify.annotations.Nullable;

import javax.swing.ImageIcon;
import javax.swing.JDialog;
import javax.swing.JFrame;
import java.awt.Component;
import java.awt.Image;
import java.awt.Point;
import java.awt.Window;
import java.awt.event.WindowFocusListener;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static java.util.Objects.requireNonNull;

/**
 * A base class for Dialog builders.
 * @param <B> the builder type
 */
public abstract class AbstractDialogBuilder<B extends DialogBuilder<B>> implements DialogBuilder<B> {

	static {
		UIManagerDefaults.initialize();
		WindowNavigation.initialize();
	}

	protected final List<KeyEvents.Builder> keyEventBuilders = new ArrayList<>(1);
	protected final List<Consumer<JDialog>> onBuildConsumers = new ArrayList<>(1);
	protected final List<WindowFocusListener> windowFocusListeners = new ArrayList<>(0);

	protected @Nullable Window owner;
	protected @Nullable Component locationRelativeTo;
	protected @Nullable Point location;
	protected @Nullable Observable<String> title;
	protected @Nullable ImageIcon icon;
	protected boolean undecorated;

	@Override
	public final B owner(@Nullable Window owner) {
		this.owner = owner;
		if (locationRelativeTo == null) {
			locationRelativeTo = owner;
		}
		if (icon == null && owner instanceof JFrame) {
			Image iconImage = ((JFrame) owner).getIconImage();
			if (iconImage != null) {
				icon = new ImageIcon(iconImage);
			}
		}

		return self();
	}

	@Override
	public final B owner(@Nullable Component owner) {
		this.owner = owner == null ? null : Ancestor.window().of(owner).get();
		if (locationRelativeTo == null) {
			locationRelativeTo = owner;
		}
		return self();
	}

	@Override
	public final B locationRelativeTo(@Nullable Component locationRelativeTo) {
		this.locationRelativeTo = locationRelativeTo;
		return self();
	}

	@Override
	public final B location(@Nullable Point location) {
		this.location = location;
		return self();
	}

	@Override
	public final B title(@Nullable String title) {
		return title(title == null ? null : Value.nullable(title));
	}

	@Override
	public final B title(@Nullable Observable<String> title) {
		this.title = title;
		return self();
	}

	@Override
	public final B icon(@Nullable ImageIcon icon) {
		this.icon = icon;
		return self();
	}

	@Override
	public final B keyEvent(KeyEvents.Builder keyEventBuilder) {
		this.keyEventBuilders.add(requireNonNull(keyEventBuilder));
		return self();
	}

	@Override
	public final B undecorated(boolean undecorated) {
		this.undecorated = undecorated;
		return self();
	}

	@Override
	public final B windowFocusListener(WindowFocusListener windowFocusListener) {
		this.windowFocusListeners.add(requireNonNull(windowFocusListener));
		return self();
	}

	@Override
	public final B onBuild(Consumer<JDialog> onBuild) {
		this.onBuildConsumers.add(requireNonNull(onBuild));
		return self();
	}

	/**
	 * Configures the given builder with the options this builder holds, the ones of {@link DialogBuilder}: the owner,
	 * the location, the title, the icon, undecorated, the key events, the window focus listeners and the on-build
	 * consumers, for a builder that has another build its dialog. Null options are left to the builder given, whose
	 * own settings, chained after this, override.
	 * @param builder the builder building the dialog
	 * @param <T> the builder type
	 * @return the builder given
	 */
	protected final <T extends DialogBuilder<?>> T configure(T builder) {
		requireNonNull(builder);
		if (owner != null) {
			builder.owner(owner);
		}
		if (locationRelativeTo != null) {
			builder.locationRelativeTo(locationRelativeTo);
		}
		if (location != null) {
			builder.location(location);
		}
		if (title != null) {
			builder.title(title);
		}
		if (icon != null) {
			builder.icon(icon);
		}
		builder.undecorated(undecorated);
		keyEventBuilders.forEach(builder::keyEvent);
		windowFocusListeners.forEach(builder::windowFocusListener);
		onBuildConsumers.forEach(builder::onBuild);

		return builder;
	}

	protected final B self() {
		return (B) this;
	}
}
