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
 * Copyright (c) 2016 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.common.ui.component.table;

import is.codion.common.model.condition.ConditionModel;
import is.codion.swing.common.ui.component.multi.MultiInput;
import is.codion.swing.common.ui.component.text.TemporalField;

import org.junit.jupiter.api.Test;

import javax.swing.JComboBox;
import java.awt.Component;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;

import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.*;

public class ColumnConditionPanelTest {

	@Test
	void test() {
		ConditionModel<String> model = ConditionModel.builder()
						.type(String.class)
						.build();
		ColumnConditionPanel<String> panel = ColumnConditionPanel.builder()
						.model(model)
						.build();
		assertSame(model, panel.model());
		assertNotNull(panel.operands().equal());
		assertNotNull(panel.operands().upper());
		assertNotNull(panel.operands().lower());
		assertThrows(NullPointerException.class, () -> ColumnConditionPanel.<String>builder().model(null));
	}

	@Test
	void componentNames() {
		ConditionModel<String> model = ConditionModel.builder()
						.type(String.class)
						.build();
		ColumnConditionPanel<String> panel = ColumnConditionPanel.builder()
						.model(model)
						.name("test.column")
						.build();
		panel.operands().equal();//triggers lazy component creation

		//each input component is named by its role, so a tool driving the UI, such as the Swing MCP server,
		//identifies the focused condition field and its column via Component.getName()
		Set<String> names = panel.components().stream()
						.map(Component::getName)
						.filter(Objects::nonNull)
						.collect(toSet());
		assertTrue(names.contains("test.column:operator"), names::toString);
		assertTrue(names.contains("test.column:equal"), names::toString);
		assertTrue(names.stream().allMatch(name -> name.startsWith("test.column:")), names::toString);
	}

	@Test
	void unnamedByDefault() {
		ConditionModel<String> model = ConditionModel.builder()
						.type(String.class)
						.build();
		ColumnConditionPanel<String> panel = ColumnConditionPanel.builder()
						.model(model)
						.build();
		//no name provided, the components keep their default null name
		assertTrue(panel.operands().equal().isPresent());
		assertNull(panel.operands().equal().get().getName());

		//a null name replacing one specified, unnamed again
		ColumnConditionPanel<String> reset = ColumnConditionPanel.builder()
						.model(model)
						.name("test.column")
						.name(null)
						.build();
		assertNull(reset.operands().equal().get().getName());
	}

	@Test
	void enumOperands() {
		ConditionModel<Ordered> model = ConditionModel.builder()
						.type(Ordered.class)
						.build();
		assertTrue(new ColumnConditionPanel.ConditionComponents() {}.supports(Ordered.class));
		ColumnConditionPanel<Ordered> panel = ColumnConditionPanel.builder()
						.model(model)
						.build();
		// a combo box, with a null item for clearing the operand
		JComboBox<Ordered> equal = (JComboBox<Ordered>) panel.operands().equal().orElseThrow();
		assertEquals(4, equal.getItemCount());
		assertNull(equal.getItemAt(0));
		assertEquals(Ordered.ONE, equal.getItemAt(1));
		equal.setSelectedItem(Ordered.TWO);
		assertEquals(Ordered.TWO, model.operands().equal().get());
		assertTrue(model.enabled().is());
		equal.setSelectedItem(null);
		assertNull(model.operands().equal().get());
		assertFalse(model.enabled().is());
		assertInstanceOf(MultiInput.class, panel.operands().in().orElseThrow());
		// no range operators
		assertFalse(panel.operands().upper().isPresent());
		assertFalse(panel.operands().lower().isPresent());
	}

	private enum Ordered {
		ONE, TWO, THREE
	}

	@Test
	void instantOperands() {
		ConditionModel<Instant> model = ConditionModel.builder()
						.type(Instant.class)
						.build();
		assertTrue(new ColumnConditionPanel.ConditionComponents() {}.supports(Instant.class));
		ColumnConditionPanel<Instant> panel = ColumnConditionPanel.builder()
						.model(model)
						.build();
		TemporalField<Instant> equal = (TemporalField<Instant>) panel.operands().equal().orElseThrow();
		Instant instant = Instant.parse("2026-01-15T03:00:00Z");
		model.operands().equal().set(instant);
		assertEquals(instant, equal.get());
	}

	@Test
	void lockedModel() {
		ConditionModel<String> model = ConditionModel.builder()
						.type(String.class)
						.build();
		model.locked().set(true);
		ColumnConditionPanel.builder().model(model).build();
	}
}
