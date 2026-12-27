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
package is.codion.swing.common.ui;

import org.junit.jupiter.api.Test;

import javax.swing.UIDefaults;
import javax.swing.UIManager;
import javax.swing.plaf.metal.MetalLookAndFeel;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Properties;
import java.util.ResourceBundle;

import static java.util.ResourceBundle.getBundle;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class UIManagerDefaultsTest {

	private static final String MNEMONIC = "Mnemonic";

	@Test
	void onlyTranslated() throws IOException {
		Properties english = messages("");
		ResourceBundle messages = getBundle(UIManagerDefaults.class.getName());
		UIManagerDefaults.initialize();
		english.stringPropertyNames().forEach(key -> {
			String message = messages.getString(key);
			assertEquals(message.equals(english.getProperty(key)) ? UIManager.getLookAndFeelDefaults().get(key) : message, UIManager.get(key), key);
		});
	}

	@Test
	void icelandic() throws IOException {
		Properties english = messages("");
		Properties icelandic = messages("_is_IS");
		assertEquals(english.stringPropertyNames(), icelandic.stringPropertyNames());
		UIDefaults swing = new MetalLookAndFeel().getDefaults();
		icelandic.forEach((key, message) -> {
			if (message.equals(english.get(key))) {
				// Regarded as not translated, so it must be what Swing has
				Object swingMessage = swing.get(key, Locale.ENGLISH);
				assertEquals(message, swingMessage == null ? "0" : swingMessage, key.toString());
			}
		});
	}

	@Test
	void mnemonics() throws IOException {
		for (Properties messages : new Properties[] {messages(""), messages("_is_IS")}) {
			messages.stringPropertyNames().stream()
							.filter(key -> key.endsWith(MNEMONIC))
							.forEach(key -> {
								int mnemonic = Integer.parseInt(messages.getProperty(key));
								String prefix = key.replace(MNEMONIC, "");
								String text = messages.getProperty(prefix + "Text", messages.getProperty(prefix + "NameText"));
								assertTrue(mnemonic == 0 || text.toUpperCase().indexOf(mnemonic) >= 0, key);
							});
		}
	}

	private static Properties messages(String locale) throws IOException {
		Properties properties = new Properties();
		try (InputStream stream = UIManagerDefaults.class.getResourceAsStream("UIManagerDefaults" + locale + ".properties")) {
			properties.load(stream);
		}

		return properties;
	}
}
