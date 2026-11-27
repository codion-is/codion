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
 * Copyright (c) 2025 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.demos.chinook.manual;

import is.codion.demos.chinook.domain.api.Chinook.Customer;
import is.codion.demos.chinook.domain.api.Chinook.Employee;
import is.codion.demos.chinook.domain.api.Chinook.Invoice;
import is.codion.demos.chinook.domain.api.Chinook.MediaType;
import is.codion.demos.chinook.domain.api.Chinook.Track;
import is.codion.demos.chinook.ui.CustomerEditPanel;
import is.codion.demos.chinook.ui.MediaTypeEditPanel;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.model.EntityMerge;
import is.codion.framework.model.EntityMerge.Side;
import is.codion.framework.model.EntitySearchModel;
import is.codion.framework.model.ForeignKeyConditionModel;
import is.codion.swing.common.ui.ancestor.Ancestor;
import is.codion.swing.common.ui.component.Components;
import is.codion.swing.common.ui.component.multi.MultiInput;
import is.codion.swing.common.ui.component.tree.FilterTree;
import is.codion.swing.common.ui.component.value.AbstractComponentValue;
import is.codion.swing.common.ui.component.value.ComponentValue;
import is.codion.swing.common.ui.control.Control;
import is.codion.swing.common.ui.control.Controls;
import is.codion.swing.common.ui.dialog.Dialogs;
import is.codion.swing.common.ui.key.KeyEvents;
import is.codion.swing.framework.model.SwingEntityEditModel;
import is.codion.swing.framework.model.SwingEntityModel;
import is.codion.swing.framework.model.SwingEntityTableModel;
import is.codion.swing.framework.model.component.SwingEntityTableTreeModel;
import is.codion.swing.framework.model.component.SwingEntityTreeModel;
import is.codion.swing.framework.ui.EntityEditPanel;
import is.codion.swing.framework.ui.EntityMergePanel;
import is.codion.swing.framework.ui.EntityPanel;
import is.codion.swing.framework.ui.EntityTablePanel;
import is.codion.swing.framework.ui.component.EntitySearchField;
import is.codion.swing.framework.ui.component.EntitySearchField.SearchIndicator;

import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.util.List;
import java.util.function.Function;

import static is.codion.swing.common.ui.key.KeyEvents.MENU_SHORTCUT_MASK;
import static java.awt.event.KeyEvent.VK_SPACE;

final class FrameworkUIDemo {

	void basicSearchField(EntityConnection connection) {
		// tag::basicSearchField[]
		EntitySearchModel searchModel = EntitySearchModel.builder()
						.entityType(Customer.TYPE)
						.connection(connection)
						.search(Customer.FIRSTNAME, Customer.EMAIL)
						.build();

		EntitySearchField searchField = EntitySearchField.builder()
						.model(searchModel)
						.columns(20)
						.build();
		// end::basicSearchField[]
	}

	void entityTree(EntityConnection connection) {
		// tag::entityTree[]
		SwingEntityTreeModel treeModel = SwingEntityTreeModel.builder()
						.roots(Employee.TYPE)
						.connection(connection)
						.children(Employee.REPORTSTO_FK)
						.children(Customer.SUPPORTREP_FK)
						.refresh(true)
						.build();

		FilterTree<Entity> tree = FilterTree.builder()
						.model(treeModel)
						.build();
		// end::entityTree[]
	}

	// tag::tableTreeDialog[]
	static final class EmployeeTablePanel extends EntityTablePanel {

		private JScrollPane hierarchy;

		EmployeeTablePanel(SwingEntityTableModel tableModel) {
			super(tableModel);
			configurePopupMenu(layout -> layout
							.separator()
							.control(Control.builder()
											.command(this::displayHierarchy)
											.caption("Hierarchy")));
		}

		private void displayHierarchy() {
			if (hierarchy == null) {
				// Built once, keeping its expansion and selection between dialogs
				hierarchy = FilterTree.builder()
								.model(SwingEntityTableTreeModel.builder()
												.tableModel(model())
												.parent(Employee.REPORTSTO_FK)
												.build())
								.scrollPane()
								.preferredWidth(250)
								.build();
			}
			if (hierarchy.isShowing()) {
				Ancestor.window().of(hierarchy).toFront();
			}
			else {
				Dialogs.builder()
								.component(hierarchy)
								.owner(this)
								.title("Hierarchy")
								.modal(false)
								.show();
			}
		}
	}
	// end::tableTreeDialog[]

	void multiValueSearchField(ForeignKeyConditionModel customerCondition) {
		// tag::multiValueSearchField[]
		MultiInput<EntitySearchField, Entity> customers = Components.multiInput()
						.component(EntitySearchField.builder()
										.model(customerCondition.models().in().searchModel())
										.buildValue())
						// The entities collected, here the IN operand of a foreign key condition
						.link(customerCondition.operands().in())
						.caption(customerCondition.caption().orElse(null))
						.build();
		// end::multiValueSearchField[]
	}

	void customTableSelector(EntitySearchModel searchModel) {
		// tag::customTableSelector[]
		EntitySearchField searchField = EntitySearchField.builder()
						.model(searchModel)
						.selector(new CustomerSelector())
						.build();
		// end::customTableSelector[]
	}

	void searchFieldWithAddEdit(EntitySearchModel searchModel, EntityConnection connection) {
		// tag::searchFieldWithAddEdit[]
		SwingEntityEditModel editModel = new SwingEntityEditModel(Customer.TYPE, connection);

		EntitySearchField searchField = EntitySearchField.builder()
						.model(searchModel)
						.editPanel(() -> new CustomerEditPanel(editModel))
						.confirmAdd(true)     // Confirm before adding
						.confirmEdit(true)    // Confirm before editing
						.build();

		// Access controls
		searchField.addControl();   // INSERT key by default
		searchField.editControl();  // CTRL+INSERT by default
		// end::searchFieldWithAddEdit[]
	}

	void searchFieldConfiguration(EntitySearchModel searchModel) {
		// tag::searchFieldConfiguration[]
		EntitySearchField searchField = EntitySearchField.builder()
						.model(searchModel)
						.columns(20)                      // Field width
						.upperCase(true)                  // Force uppercase
						.searchHintEnabled(true)          // Show "Search..." hint
						.searchOnFocusLost(true)          // Auto-search when focus lost
						.selectionToolTip(true)           // Show the selection as a tooltip
						.editable(false)                  // Make read-only
						.formatter(entity ->        // Custom display text
										entity.get(Customer.LASTNAME) + " - " + entity.get(Customer.CITY))
						.build();
		// end::searchFieldConfiguration[]
	}

	void searchFieldProgrammaticControl(EntitySearchModel searchModel) {
		// tag::searchFieldProgrammaticControl[]
		EntitySearchField searchField = EntitySearchField.builder()
						.model(searchModel)
						.build();

		// Get search control
		Control searchControl = searchField.searchControl();

		// Use in toolbar or menu
		Controls.builder()
						.control(searchControl)
						.build();
		// end::searchFieldProgrammaticControl[]
	}

	void searchFieldReactiveBinding(EntitySearchModel searchModel, EntityConnection connection) {
		// tag::searchFieldReactiveBinding[]
		SwingEntityEditModel editModel = new SwingEntityEditModel(Invoice.TYPE, connection);

		ComponentValue<EntitySearchField, Entity> searchFieldValue =
						EntitySearchField.builder()
										.model(searchModel)
										.buildValue();

		EntitySearchField searchField = searchFieldValue.component();
		// React to selection changes
		searchField.model().selection().entity().addConsumer(selectedEntity ->
						System.out.println("Selected: " + selectedEntity));

		// Link to edit model
		editModel.editor().value(Invoice.CUSTOMER_FK).link(searchFieldValue);
		// end::searchFieldReactiveBinding[]
	}

	void searchFieldProgressBar(EntitySearchModel searchModel) {
		// tag::searchFieldProgressBar[]
		EntitySearchField searchField = EntitySearchField.builder()
						.model(searchModel)
						.searchIndicator(SearchIndicator.PROGRESS_BAR)
						.build();
		// end::searchFieldProgressBar[]
	}

	// EntityEditPanel examples
	void editPanelConfiguration(EntityConnection connection) {
		// tag::editPanelConfiguration[]
		class InvoiceEditPanel extends EntityEditPanel {
			public InvoiceEditPanel(SwingEntityEditModel editModel) {
				super(editModel, config ->
								// Keep displaying newly inserted invoice since we'll continue
								// working with it by adding invoice lines
								config.clearAfterInsert(false));
			}

			@Override
			protected void initializeUI() {
				// UI setup
			}
		}
		// end::editPanelConfiguration[]
	}

	void editPanelMergeModified() {
		// tag::editPanelMergeModified[]
		class TrackEditPanel extends EntityEditPanel {
			public TrackEditPanel(SwingEntityEditModel editModel) {
				// Display the error, rather than offering to merge
				super(editModel, config -> config.mergeModified(false));
			}

			@Override
			protected void initializeUI() {
				// UI setup
			}
		}
		// end::editPanelMergeModified[]
	}

	void editPanelPersistToggle() {
		// tag::editPanelPersistToggle[]
		class TrackEditPanel extends EntityEditPanel {
			public TrackEditPanel(SwingEntityEditModel editModel) {
				super(editModel);
			}

			@Override
			protected void initializeUI() {
				// Let the user choose whether the genre, media type
				// and unit price carry over to the next track
				components().persistToggle().set(List.of(Track.GENRE_FK, Track.MEDIATYPE_FK, Track.UNITPRICE));
				// UI setup
			}
		}
		// end::editPanelPersistToggle[]
	}

	void entityMerge(Entity mine, Entity theirs, Entity base) {
		// tag::entityMerge[]
		// Two versions of a customer, each changed since the base
		EntityMerge merge = EntityMerge.builder()
						.mine(mine)
						.theirs(theirs)
						.base(base)
						.build();

		// The attributes whose values differ, each with a side pre-selected
		// where only one version changed the value, here taking mine for the rest
		merge.attributes().stream()
						.filter(attribute -> attribute.side().isNull())
						.forEach(attribute -> attribute.side().set(Side.MINE));

		// Theirs, with the values of mine chosen,
		// modified where those differ, updatable over theirs
		Entity merged = merge.merged();

		// Or let the user choose
		EntityMergePanel mergePanel = EntityMergePanel.builder()
						.merge(merge)
						.mineCaption("This device")
						.theirsCaption("The server")
						.build();
		// end::entityMerge[]
	}

	void editPanelFocusManagement(EntityConnection connection) {
		// tag::editPanelFocusManagement[]
		class CustomerEditPanel extends EntityEditPanel {
			public CustomerEditPanel(SwingEntityEditModel editModel) {
				super(editModel);
			}

			@Override
			protected void initializeUI() {
				focus().initial().set(Customer.FIRSTNAME);
				focus().afterInsert().set(Customer.ADDRESS);

				// Create your input components...
			}
		}
		// end::editPanelFocusManagement[]
	}

	void editPanelComboBoxPanel(EntityConnection connection) {
		// tag::editPanelComboBoxPanel[]
		class TrackEditPanel extends EntityEditPanel {
			public TrackEditPanel(SwingEntityEditModel editModel) {
				super(editModel);
			}

			@Override
			protected void initializeUI() {
				create().comboBoxInput(Track.MEDIATYPE_FK, this::createMediaTypeEditPanel)
								.preferredWidth(160)
								.includeAddButton(true)
								.includeEditButton(true);

				create().searchInput(Track.MEDIATYPE_FK, this::createMediaTypeEditPanel)
								.preferredWidth(160)
								.includeAddButton(true)
								.includeEditButton(true);
			}

			private EntityEditPanel createMediaTypeEditPanel() {
				return new MediaTypeEditPanel(new SwingEntityEditModel(MediaType.TYPE, model().connection()));
			}
		}
		// end::editPanelComboBoxPanel[]
	}

	void editPanelCustomComponent(EntityConnection connection) {
		// tag::editPanelCustomComponent[]
		class TrackEditPanel extends EntityEditPanel {
			public TrackEditPanel(SwingEntityEditModel editModel) {
				super(editModel);
			}

			@Override
			protected void initializeUI() {
				// Create a custom component and set it as the attribute
				// component, it is automatically linked to the editor value
				component(Track.MILLISECONDS).set(new DurationComponentValue());
			}
		}
		// end::editPanelCustomComponent[]
	}

	void editPanelKeyboardShortcuts(EntityConnection connection) {
		// tag::editPanelKeyboardShortcuts[]
		class CustomerEditPanel extends EntityEditPanel {
			public CustomerEditPanel(SwingEntityEditModel editModel) {
				super(editModel);
			}

			@Override
			protected void initializeUI() {
				create().textField(Customer.STATE)
								.keyEvent(KeyEvents.builder()
												.keyCode(VK_SPACE)
												.modifiers(MENU_SHORTCUT_MASK)
												.action(Control.action(this::selectStateFromExistingValues)));
			}

			private void selectStateFromExistingValues(ActionEvent event) {
				JTextField stateField = (JTextField) event.getSource();

				Dialogs.select()
								.list(model().connection().select(Customer.STATE))
								.owner(stateField)
								.select()
								.single()
								.ifPresent(stateField::setText);
			}
		}
		// end::editPanelKeyboardShortcuts[]
	}

	void editPanelDetailIntegration(EntityConnection connection) {
		// tag::editPanelDetailIntegration[]
		class InvoiceEditPanel extends EntityEditPanel {
			private final EntityPanel invoiceLinePanel;

			public InvoiceEditPanel(SwingEntityEditModel editModel, SwingEntityModel invoiceLineModel) {
				super(editModel, config -> config.clearAfterInsert(false));
				this.invoiceLinePanel = createInvoiceLinePanel(invoiceLineModel);
			}

			@Override
			protected void initializeUI() {
				// Initialize main edit controls...

				// Add detail panel
				add(invoiceLinePanel, BorderLayout.SOUTH);
			}

			private EntityPanel createInvoiceLinePanel(SwingEntityModel invoiceLineModel) {
				// Create and return invoice line panel
				return new EntityPanel(invoiceLineModel);
			}
		}
		// end::editPanelDetailIntegration[]
	}

	static class DurationComponentValue extends AbstractComponentValue<JPanel, Integer> {

		DurationComponentValue() {
			super(new JPanel());
		}

		@Override
		protected Integer getComponentValue() {
			return 0;
		}

		@Override
		protected void setComponentValue(Integer value) {}
	}

	private class CustomerSelector implements Function<EntitySearchField, EntitySearchField.Selector> {
		@Override
		public EntitySearchField.Selector apply(EntitySearchField entitySearchField) {
			return null;
		}
	}
}