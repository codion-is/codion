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
package is.codion.swing.common.ui.component.combobox;

import javax.accessibility.Accessible;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.plaf.basic.ComboPopup;

/**
 * Keeps the row the popup of a combo box highlights on the selected item when the included items change, as the popup
 * does on opening. The model reporting a change of its contents, the popup list would otherwise keep highlighting the
 * row, then holding another item, which Enter selects.
 */
final class PopupSelection implements Runnable {

	private final JComboBox<?> comboBox;

	PopupSelection(JComboBox<?> comboBox) {
		this.comboBox = comboBox;
	}

	@Override
	public void run() {
		Accessible popup = comboBox.getUI().getAccessibleChild(comboBox, 0);
		if (popup instanceof ComboPopup) {
			JList<?> list = ((ComboPopup) popup).getList();
			int index = comboBox.getSelectedIndex();
			if (index < 0) {
				list.clearSelection();
			}
			else {
				list.setSelectedIndex(index);
				if (comboBox.isPopupVisible()) {
					list.ensureIndexIsVisible(index);
				}
			}
		}
	}
}
