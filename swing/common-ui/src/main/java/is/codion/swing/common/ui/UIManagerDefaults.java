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
 * Copyright (c) 2015 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.common.ui;

import org.jspecify.annotations.Nullable;

import javax.swing.UIDefaults;
import javax.swing.UIDefaults.LazyValue;
import javax.swing.UIManager;
import java.awt.Insets;
import java.util.Locale;
import java.util.ResourceBundle;

import static is.codion.common.utilities.resource.MessageBundle.messageBundle;
import static java.util.ResourceBundle.getBundle;

/**
 * Translates the texts of Swing's own components, such as {@link javax.swing.JOptionPane} and {@link javax.swing.JFileChooser}.
 * <p>
 * Each text is looked up when first used, according to the default locale at that time. One without a translation
 * is left to the look and feel, which comes with a few languages of its own. One the application has already set,
 * using {@link UIManager#put(Object, Object)}, is not replaced.
 */
public final class UIManagerDefaults {

	// Swing's own texts, only used to recognize the ones without a translation
	private static final ResourceBundle ENGLISH = getBundle(UIManagerDefaults.class.getName(), Locale.ROOT);

	static {
		// Those set by the application are left as they are
		UIDefaults uiDefaults = UIManager.getDefaults();
		ENGLISH.keySet().forEach(key -> uiDefaults.putIfAbsent(key, (LazyValue) defaults -> translated(key)));
		//otherwise, a hierarchy of tabbed panes looks crappy
		uiDefaults.putIfAbsent("TabbedPane.contentBorderInsets", new Insets(2, 0, 0, 0));
	}

	private UIManagerDefaults() {}

	/**
	 * Initializes the {@link UIManager} defaults, on the first call only. Called when the first component or dialog builder is created,
	 * so this is only required for using Swing's own components before that.
	 */
	public static void initialize() {/*Just for loading the class*/}

	private static @Nullable String translated(String key) {
		// Not a constant, since the default locale may be set after this class is loaded
		String text = messageBundle(UIManagerDefaults.class, getBundle(UIManagerDefaults.class.getName())).getString(key);

		return text.equals(ENGLISH.getString(key)) ? null : text;
	}
}
