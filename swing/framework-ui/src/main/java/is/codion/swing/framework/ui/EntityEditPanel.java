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
 * Copyright (c) 2009 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.framework.ui;

import is.codion.common.db.exception.Operation;
import is.codion.common.db.exception.ReferentialIntegrityException;
import is.codion.common.i18n.Messages;
import is.codion.common.model.CancelException;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.Text;
import is.codion.common.utilities.item.Item;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.common.utilities.resource.MessageBundle;
import is.codion.framework.db.exception.EntityModifiedException;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.AttributeDefinition;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.exception.AttributeValidationException;
import is.codion.framework.domain.entity.exception.EntityValidationException;
import is.codion.framework.domain.entity.exception.UncheckedEntityValidationException;
import is.codion.framework.i18n.FrameworkMessages;
import is.codion.framework.model.EntityEditModel;
import is.codion.framework.model.EntityEditor;
import is.codion.framework.model.EntityEditor.EditorEntity;
import is.codion.framework.model.EntityEditor.EditorTask;
import is.codion.framework.model.EntityEditor.EditorTask.Result;
import is.codion.framework.model.EntityMerge;
import is.codion.swing.common.ui.Utilities;
import is.codion.swing.common.ui.ancestor.Ancestor;
import is.codion.swing.common.ui.control.CommandControl;
import is.codion.swing.common.ui.control.Control;
import is.codion.swing.common.ui.control.Control.Command;
import is.codion.swing.common.ui.control.ControlKey;
import is.codion.swing.common.ui.control.ControlMap;
import is.codion.swing.common.ui.control.Controls;
import is.codion.swing.common.ui.dialog.Dialogs;
import is.codion.swing.framework.model.SwingEntityEditModel;
import is.codion.swing.framework.model.SwingEntityEditor;
import is.codion.swing.framework.ui.EditorComponents.ComponentEntry;
import is.codion.swing.framework.ui.EditorComponents.ComponentFactory;
import is.codion.swing.framework.ui.EditorComponents.EditorComponent;
import is.codion.swing.framework.ui.icon.FrameworkIcons;

import org.json.JSONObject;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.KeyStroke;
import javax.swing.LayoutFocusTraversalPolicy;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Dimension;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.prefs.Preferences;
import java.util.stream.Collectors;

import static is.codion.common.utilities.Configuration.booleanValue;
import static is.codion.common.utilities.item.Item.item;
import static is.codion.common.utilities.resource.MessageBundle.messageBundle;
import static is.codion.framework.db.EntityConnection.Select.where;
import static is.codion.framework.domain.entity.condition.Condition.key;
import static is.codion.swing.common.ui.border.Borders.emptyBorder;
import static is.codion.swing.common.ui.component.Components.borderLayoutPanel;
import static is.codion.swing.common.ui.control.Control.command;
import static is.codion.swing.common.ui.control.ControlMap.controlMap;
import static is.codion.swing.common.ui.key.KeyEvents.MENU_SHORTCUT_MASK;
import static is.codion.swing.common.ui.key.KeyEvents.keyStroke;
import static is.codion.swing.framework.ui.EntityEditPanel.ControlKeys.*;
import static java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager;
import static java.awt.event.InputEvent.ALT_DOWN_MASK;
import static java.awt.event.KeyEvent.*;
import static java.util.Arrays.asList;
import static java.util.Collections.*;
import static java.util.Objects.requireNonNull;
import static java.util.ResourceBundle.getBundle;
import static java.util.stream.Collectors.*;
import static javax.swing.JOptionPane.showConfirmDialog;
import static javax.swing.JOptionPane.showMessageDialog;

/**
 * An abstract UI component for editing a single entity, based on a {@link SwingEntityEditModel}.
 * <p>
 * The edit model is a thin context-carrier; the panel's working surface is the {@link SwingEntityEditor}
 * (accessible via {@link #editor()}) — it holds the edited values, the validation state and the
 * insert/update/delete tasks. Subclasses implement {@link #initializeUI()} to create and lay out
 * the input components.
 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityEditPanelSnippets" region = "usage":
 * class CustomerEditPanel extends EntityEditPanel { // @start region=usage
 *
 *   CustomerEditPanel(SwingEntityEditModel editModel) {
 *     super(editModel);
 *   }
 *
 *   @Override
 *   protected void initializeUI() {
 *     create().textField(Customer.FIRSTNAME);
 *     create().textField(Customer.LASTNAME);
 *
 *     setLayout(gridLayout(2, 1));
 *
 *     addInputPanel(Customer.FIRSTNAME);
 *     addInputPanel(Customer.LASTNAME);
 *   }
 * } // @end}
 * @see #editor()
 * @see #initializeUI()
 */
public abstract class EntityEditPanel extends JPanel {

	static final EditorPanelFocusTraversalPolicy LAYOUT_FOCUS_TRAVERSAL_POLICY = new EditorPanelFocusTraversalPolicy();

	private static final Logger LOG = LoggerFactory.getLogger(EntityEditPanel.class);

	private static final MessageBundle MESSAGES =
					messageBundle(EntityEditPanel.class, getBundle(EntityEditPanel.class.getName()));
	private static final FrameworkIcons ICONS = FrameworkIcons.instance();
	private static final Consumer<?> EMPTY_CONSUMER = value -> {};
	private static final String FOCUS_OWNER = "focusOwner";
	private static final String PERSIST_KEY = "persist";

	/**
	 * The controls available for {@link EntityEditPanel}s.
	 * <p>A control given a key stroke is available while the edit panel, or a component within it, has the focus.
	 * Two controls can not have the same key stroke, the panel throwing an {@link IllegalStateException} when initialized.
	 * Note that changing the shortcut keystroke after a panel
	 * has been initialized has no effect on its controls.
	 * <p>Note: CTRL in key stroke descriptions represents the platform menu shortcut key (CTRL on Windows/Linux, ⌘ on macOS).
	 */
	public static final class ControlKeys {

		/**
		 * Performs an insert.
		 */
		public static final ControlKey<CommandControl> INSERT = CommandControl.key("insert");
		/**
		 * Performs an update.
		 */
		public static final ControlKey<CommandControl> UPDATE = CommandControl.key("update");
		/**
		 * Performs a delete.
		 */
		public static final ControlKey<CommandControl> DELETE = CommandControl.key("delete");
		/**
		 * Clears the input fields.
		 */
		public static final ControlKey<CommandControl> CLEAR = CommandControl.key("clear");
		/**
		 * Displays a dialog for selecting an input field.<br>
		 * Default key stroke: CTRL-I
		 */
		public static final ControlKey<CommandControl> SELECT_INPUT_FIELD = CommandControl.key("selectInputField", keyStroke(VK_I, MENU_SHORTCUT_MASK));
		/**
		 * Displays the entity viewer, if available.<br>
		 * Default key stroke: CTRL-ALT-V
		 * @see Config#INCLUDE_ENTITY_VIEWER
		 */
		public static final ControlKey<CommandControl> VIEW_ENTITY = CommandControl.key("viewEntity", keyStroke(VK_V, MENU_SHORTCUT_MASK | ALT_DOWN_MASK));
		/**
		 * Displays the editor inspector.<br>
		 * Default key stroke: CTRL-ALT-R
		 */
		public static final ControlKey<CommandControl> INSPECT_EDITOR = CommandControl.key("inspectEditor", keyStroke(VK_R, MENU_SHORTCUT_MASK | ALT_DOWN_MASK));
		/**
		 * Toggles whether the value of the component with the focus persists when the editor is reset to its defaults,
		 * for the attributes given a persist toggle. Unlike the other controls, available only while one of those
		 * components has the focus, so the key stroke may also serve as a label mnemonic elsewhere in the panel.
		 * Only the key stroke is used, bound on each of those components, a control set for this key not being bound.<br>
		 * Default key stroke: ALT-P
		 * @see EditorComponents#persistToggle()
		 */
		public static final ControlKey<CommandControl> PERSIST = CommandControl.key("persist", keyStroke(VK_P, ALT_DOWN_MASK));

		private ControlKeys() {}
	}

	// Held weakly, so that it does not keep a removed component, or a closed window, from being collected
	private static WeakReference<JComponent> lastFocusedComponent = new WeakReference<>(null);

	static {
		getCurrentKeyboardFocusManager().addPropertyChangeListener(FOCUS_OWNER, new EditFocusListener());
	}

	private static final String ALT_PREFIX = " (ALT-";

	/**
	 * The mechanism for restricting a single active EntityEditPanel at a time
	 */
	private static final State.Group ACTIVE_STATE_GROUP = State.group();

	private static final Consumer<Config> NO_CONFIGURATION = (Consumer<Config>) EMPTY_CONSUMER;

	private final SwingEntityEditModel model;
	private final EditorComponents components;
	private final EditPanelCommands commands = new EditPanelCommands();
	private final Map<EntityType, Preferences> dependencyPanelPreferences = new HashMap<>();
	private final AtomicReference<Dimension> dependenciesDialogSize = new AtomicReference<>();
	private final FocusedListener focusedListener = new FocusedListener(this);
	private final Controls.Layout controlsLayout;
	private final InputFocus inputFocus;
	private final State active;

	private @Nullable EditorInspector inspector;
	private @Nullable PersistToggles persistToggles;
	private @Nullable JSONObject restoredPersist;

	final Config configuration;

	private boolean initialized = false;
	private boolean initializing = false;

	/**
	 * Instantiates a new EntityEditPanel based on the given {@link EntityEditModel}
	 * @param model the {@link EntityEditModel} instance to base this EntityEditPanel on
	 */
	protected EntityEditPanel(SwingEntityEditModel model) {
		this(model, NO_CONFIGURATION);
	}

	/**
	 * Instantiates a new EntityEditPanel based on the given {@link EntityEditModel}
	 * @param model the {@link EntityEditModel} instance to base this EntityEditPanel on
	 * @param config provides access to the panel configuration
	 */
	protected EntityEditPanel(SwingEntityEditModel model, Consumer<Config> config) {
		this.model = requireNonNull(model);
		this.configuration = configure(config, model.entityDefinition());
		this.components = createEditorComponents(model.editor());
		this.active = State.state(!configuration.focusActivation);
		this.controlsLayout = createControlsLayout();
		this.inputFocus = new InputFocus();
		createControls();
		if (model.editor().entity().exists().not().is()) {
			model.editor().entity().defaults();
		}
	}

	/**
	 * @return the edit model this panel is based on
	 */
	public final SwingEntityEditModel model() {
		return model;
	}

	@Override
	public void updateUI() {
		super.updateUI();
		Utilities.updateUI(inspector);
	}

	@Override
	public final String toString() {
		return model.toString();
	}

	/**
	 * @return the input focus manager
	 */
	public final InputFocus focus() {
		return inputFocus;
	}

	/**
	 * Clears the underlying edit model and requests the initial focus.
	 * @see EntityEditor.EditorEntity#defaults()
	 * @see #focus()
	 */
	public final void clearAndRequestFocus() {
		components.editor().entity().defaults();
		inputFocus.initial().request();
	}

	/**
	 * @return a {@link State} controlling whether this panel is active, enabled and ready to receive input
	 */
	public final State active() {
		return active;
	}

	/**
	 * <p>Displays a dialog allowing the user to select an input component which should receive the keyboard focus.
	 * <p>Both master and detail editor components are included in the selection.
	 * <p>If only one input component is available, that component is selected automatically without displaying a dialog.
	 * <p>If no component is available, f.ex. when the panel is not visible or none of the available components is focusable, this method does nothing.
	 * <p>Input components can be excluded from this selection using {@link Config#excludeFromSelection(Collection)}.
	 * @see InputFocus#request(Attribute)
	 * @see EditorComponents#detail()
	 */
	public final void selectInputField() {
		Collection<ComponentEntry> entries = selectComponentEntries();
		if (entries.size() == 1) {
			inputFocus.request(entries.iterator().next().component().get());
		}
		else if (!entries.isEmpty()) {
			List<Item<ComponentEntry>> sortedItems = disambiguate(entries).stream()
							.sorted(Text.collator())
							.collect(toList());
			Dialogs.select()
							.list(sortedItems)
							.owner(this)
							.title(FrameworkMessages.selectInputField())
							.select()
							.single()
							.ifPresent(item -> inputFocus.request(item.get().component().get()));
		}
	}

	/**
	 * Initializes this EntityEditPanel.
	 * This method marks this panel as initialized which prevents it from running again,
	 * whether an exception occurs or not. A call made while the initialization is in progress is ignored.
	 * @return this EntityEditPanel instance
	 */
	public final EntityEditPanel initialize() {
		if (!initialized && !initializing) {
			initializing = true;
			LOG.debug("{} - initializing", this);
			try {
				setupControls();
				initializeUI();
				setupPersistToggles();
				setupKeyboardActions();
			}
			finally {
				initializing = false;
				initialized = true;
			}
		}

		return this;
	}

	/**
	 * Restores preferences for this panel. Override to restore panel specific preferences.
	 * <p>Restores the persist states the user changed via the persist toggles, the attributes
	 * not stored returning to their defaults, once the panel has been initialized, in case it has not.
	 * <p>Remember to call {@code super.restore(preferences)} when overriding.
	 * @param preferences the preferences instance from which to restore
	 * @see EditorComponents#persistToggle()
	 */
	public void restore(Preferences preferences) {
		requireNonNull(preferences);
		restoredPersist = PersistToggles.parse(preferences.get(PERSIST_KEY, "{}"));
		if (persistToggles != null) {
			persistToggles.restore(restoredPersist);
		}
	}

	/**
	 * Stores preferences for this panel.
	 * Override to store panel specific preferences.
	 * <p>Stores the persist states the user changed via the persist toggles, under the key {@code persist}, which
	 * custom preferences must therefore not use.
	 * <p>Remember to call {@code super.store(preferences)} when overriding.
	 * <p>The given node is reserved for the edit panel, nothing else is stored in it.
	 * @param preferences the preferences instance to write to
	 * @see EditorComponents#persistToggle()
	 */
	public void store(Preferences preferences) {
		requireNonNull(preferences);
		storePersist(preferences);
	}

	/**
	 * <p>Refreshes the active entity.
	 * @throws IllegalStateException in case the active entity does not exist (thrown synchronously)
	 */
	public final void refresh() {
		commands.refresh().execute();
	}

	/**
	 * <p>Performs insert on the active entity.
	 * <p>If insert confirmation is enabled, confirmation is requested first using
	 * the {@link Confirmer} specified via {@link Config#insertConfirmer(Confirmer)}.
	 * @throws EntityValidationException in case of validation failure
	 * @see Config#confirmInsert(boolean)
	 * @see Config#insertConfirmer(Confirmer)
	 */
	public final void insert() throws EntityValidationException {
		commands.insert().execute();
	}

	/**
	 * <p>Performs delete on the active entity.
	 * <p>If delete confirmation is enabled, confirmation is requested first using
	 * the {@link Confirmer} specified via {@link Config#deleteConfirmer(Confirmer)}.
	 * @see Config#confirmDelete(boolean)
	 * @see Config#deleteConfirmer(Confirmer)
	 */
	public final void delete() {
		commands.delete().execute();
	}

	/**
	 * <p>Performs update on the active entity.
	 * <p>If update confirmation is enabled, confirmation is requested first using
	 * the {@link Confirmer} specified via {@link Config#updateConfirmer(Confirmer)}.
	 * @throws EntityValidationException in case of validation failure
	 * @throws IllegalStateException in case the active entity is unmodified (thrown synchronously)
	 * @see Config#confirmUpdate(boolean)
	 * @see Config#updateConfirmer(Confirmer)
	 */
	public final void update() throws EntityValidationException {
		commands.update().execute();
	}

	/**
	 * @return true if this panel has been initialized
	 * @see #initialize()
	 */
	public final boolean initialized() {
		return initialized;
	}

	/**
	 * @return the underlying {@link SwingEntityEditor}
	 */
	public final SwingEntityEditor editor() {
		return model.editor();
	}

	/**
	 * @return the {@link EditPanelCommands} instance
	 */
	public final EditPanelCommands commands() {
		return commands;
	}

	/**
	 * Returns a {@link Value} containing the control associated with {@code controlKey},
	 * an empty {@link Value} if no such control is available.
	 * @param <T> the control type
	 * @param controlKey the control key
	 * @return the {@link Value} containing the control associated with {@code controlKey}
	 */
	public final <T extends Control> Value<T> control(ControlKey<T> controlKey) {
		return configuration.controlMap.control(requireNonNull(controlKey));
	}

	/**
	 * Displays the exception in a dialog, with the dialog owner as the current focus owner
	 * or this panel if none is available.
	 * @param exception the exception to display
	 */
	public final void displayException(Exception exception) {
		Component focusOwner = getCurrentKeyboardFocusManager().getFocusOwner();
		if (focusOwner == null) {
			focusOwner = EntityEditPanel.this;
		}
		Dialogs.exception()
						.owner(Ancestor.window().of(focusOwner).get())
						.show(exception);
	}

	/**
	 * @param entities the entities to be inserted
	 * @return true if confirmed
	 * @see Config#insertConfirmer(Confirmer)
	 */
	protected final boolean confirmInsert(Collection<Entity> entities) {
		return configuration.insertConfirmer.confirm(requireNonNull(entities), this);
	}

	/**
	 * @param entities the entities to be updated
	 * @return true if confirmed
	 * @see Config#updateConfirmer(Confirmer)
	 */
	protected final boolean confirmUpdate(Collection<Entity> entities) {
		return configuration.updateConfirmer.confirm(requireNonNull(entities), this);
	}

	/**
	 * @param entities the entities to be deleted
	 * @return true if confirmed
	 * @see Config#deleteConfirmer(Confirmer)
	 */
	protected final boolean confirmDelete(Collection<Entity> entities) {
		return configuration.deleteConfirmer.confirm(requireNonNull(entities), this);
	}

	/**
	 * @return the {@link ComponentFactory} instance
	 */
	protected final ComponentFactory create() {
		return components.create();
	}

	/**
	 * @return the {@link EditorComponents} instance
	 */
	protected final EditorComponents components() {
		return components;
	}

	/**
	 * @param <T> the value type
	 * @param attribute the attribute
	 * @return the {@link EditorComponent} containing the component associated with the given attribute
	 */
	protected final <T> EditorComponent<T> component(Attribute<T> attribute) {
		return components.component(attribute);
	}

	/**
	 * Adds a panel for the given attribute to this panel
	 * @param attribute the attribute
	 * @see ComponentFactory#inputPanel(Attribute)
	 */
	protected final void addInputPanel(Attribute<?> attribute) {
		add(components.create().inputPanel(attribute));
	}

	/**
	 * Adds a panel for the given attribute to this panel using the given layout constraints
	 * @param attribute the attribute
	 * @param constraints the layout constraints
	 * @see ComponentFactory#inputPanel(Attribute)
	 */
	protected final void addInputPanel(Attribute<?> attribute, Object constraints) {
		add(components.create().inputPanel(attribute), constraints);
	}

	/**
	 * @param component the component to add
	 * @see #add(Component)
	 */
	protected final void add(Supplier<? extends JComponent> component) {
		super.add(requireNonNull(component).get());
	}

	/**
	 * @param component the component to add
	 * @param constraints the constraints
	 * @see #add(Component, Object)
	 */
	protected final void add(Supplier<? extends JComponent> component, Object constraints) {
		super.add(requireNonNull(component).get(), constraints);
	}

	/**
	 * Propagates the exception, an {@link UncheckedEntityValidationException} by the one it wraps, to
	 * {@link #onValidationException(EntityValidationException)},
	 * {@link #onReferentialIntegrityException(ReferentialIntegrityException)} or
	 * {@link #onEntityModifiedException(EntityModifiedException)} depending on type, otherwise displays it.
	 * @param exception the exception to handle
	 */
	protected void onException(Exception exception) {
		if (exception instanceof EntityValidationException) {
			onValidationException((EntityValidationException) exception);
		}
		else if (exception instanceof UncheckedEntityValidationException) {
			onValidationException(((UncheckedEntityValidationException) exception).getCause());
		}
		else if (exception instanceof ReferentialIntegrityException) {
			onReferentialIntegrityException((ReferentialIntegrityException) exception);
		}
		else if (exception instanceof EntityModifiedException) {
			onEntityModifiedException((EntityModifiedException) exception);
		}
		else if (!(exception instanceof CancelException)) {
			displayException(exception);
		}
	}

	/**
	 * Called when a {@link ReferentialIntegrityException} occurs. If a {@link Operation#DELETE} operation is being
	 * performed and the referential integrity error handling is {@link ReferentialIntegrityErrorHandling#DEPENDENCIES},
	 * the dependencies of the entity involved are displayed to the user, otherwise {@link #onException(Exception)} is called.
	 * @param exception the exception
	 * @see Config#referentialIntegrityErrorHandling(ReferentialIntegrityErrorHandling)
	 */
	protected void onReferentialIntegrityException(ReferentialIntegrityException exception) {
		requireNonNull(exception);
		if (exception.operation() == Operation.DELETE && configuration.referentialIntegrityErrorHandling == ReferentialIntegrityErrorHandling.DEPENDENCIES) {
			EntityDependenciesPanel.displayDependencies(singletonList(editor().entity().get()), model.connection(),
							this, dependenciesDialogSize, dependencyPanelPreferences, true);
		}
		else {
			displayException(exception);
		}
	}

	/**
	 * Called when an update fails with an {@link EntityModifiedException}, the entity having been modified by someone
	 * else since it was loaded. With merging enabled, the entity as modified is selected and merged with the one being
	 * edited, in a dialog displaying a {@link EntityMergePanel}. The merge result is put into the editor, modified over
	 * theirs, for the user to review and update, or theirs is taken instead, the edit discarded. Otherwise, in case the
	 * entity has been deleted, or the exception concerns another entity, one of a detail editor for example, the
	 * exception is displayed.
	 * @param exception the exception
	 * @see Config#mergeModified(boolean)
	 */
	protected void onEntityModifiedException(EntityModifiedException exception) {
		requireNonNull(exception);
		if (merges(exception)) {
			Dialogs.progressWorker()
							.task(() -> merge(exception))
							.owner(this)
							.title(MESSAGES.getString("refreshing"))
							.onResult(merge -> {
								if (merge.isPresent()) {
									displayMerge(merge.get());
								}
								else {
									displayException(exception);
								}
							})
							.onException(this::displayException)
							.execute();
		}
		else {
			displayException(exception);
		}
	}

	/**
	 * Displays the exception message after which the first invalid component receives the focus.
	 * In multi-slot detail editor configurations the source slot is identified by walking each
	 * editor's per-attribute valid state — the focused component is the first invalid one in
	 * focus traversal order, not just the first registered for the attribute.
	 * @param exception the validation exception
	 */
	protected void onValidationException(EntityValidationException exception) {
		requireNonNull(exception);
		Collection<AttributeValidationException> exceptions = exception.exceptions();
		if (exceptions.isEmpty()) {
			showMessageDialog(this, exception.getMessage(), Messages.error(), JOptionPane.ERROR_MESSAGE);
		}
		else {
			Optional<ComponentEntry> firstInvalid = firstInvalid(exceptions);
			Attribute<?> chosenAttribute = firstInvalid.map(ComponentEntry::attribute)
							.orElseGet(() -> exceptions.iterator().next().attribute());
			AttributeValidationException invalidAttribute = exceptions.stream()
							.filter(invalid -> invalid.attribute().equals(chosenAttribute))
							.findFirst()
							.orElseThrow(IllegalStateException::new);
			showMessageDialog(this, invalidAttribute.getMessage(), Messages.error(), JOptionPane.ERROR_MESSAGE);
			if (firstInvalid.isPresent()) {
				inputFocus.request(firstInvalid.get().component().get());
			}
			else {
				inputFocus.request(invalidAttribute.attribute());
			}
		}
	}

	/**
	 * Override to set up any custom controls. This default implementation is empty.
	 * This method is called after all standard controls have been initialized.
	 * @see #control(ControlKey)
	 */
	protected void setupControls() {}

	/**
	 * Initializes this EntityEditPanel UI, that is, creates and lays out the components
	 * required for editing the underlying entity type.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityEditPanelSnippets" region = "initializeUI":
	 * @Override // @start region=initializeUI
	 * protected void initializeUI() {
	 *   create().textField(Employee.FIRSTNAME);
	 *   create().textField(Employee.LASTNAME);
	 *
	 *   setLayout(gridLayout(2, 1));
	 *
	 *   addInputPanel(Employee.FIRSTNAME);
	 *   addInputPanel(Employee.LASTNAME);
	 * } // @end}
	 */
	protected abstract void initializeUI();

	/**
	 * Configures the controls.
	 * <p>
	 * Note that the {@link Controls.Layout} instance has pre-configured defaults,
	 * which must be cleared in order to start with an empty configuration.
	 * {@snippet class = "is.codion.demos.chinook.javadoc.EntityEditPanelSnippets" region = "configureControls":
	 * configureControls(layout -> layout // @start region=configureControls
	 *         .separator()
	 *         .control(createCustomControl())); // @end}
	 * Defaults:
	 * <ul>
	 *   <li>{@link ControlKeys#INSERT ControlKeys#INSERT}
	 *   <li>{@link ControlKeys#UPDATE ControlKeys#UPDATE}
	 *   <li>{@link ControlKeys#DELETE ControlKeys#DELETE}
	 *   <li>{@link ControlKeys#CLEAR ControlKeys#CLEAR}
	 * </ul>
	 * @param controlsConfig provides access to the controls configuration
	 * @throws IllegalStateException in case the panel has already been initialized
	 * @see Controls.Layout#clear()
	 */
	protected final void configureControls(Consumer<Controls.Layout> controlsConfig) {
		if (initialized) {
			throw new IllegalStateException("Method must be called before the panel is initialized");
		}
		requireNonNull(controlsConfig).accept(controlsLayout);
	}

	/**
	 * Returns a {@link Controls} instance containing all the controls configured via {@link #configureControls(Consumer)}.
	 * @return the {@link Controls} provided by this edit panel
	 * @throws IllegalStateException in case the panel has not been initialized
	 * @see #initialized()
	 * @see #configureControls(Consumer)
	 */
	protected final Controls controls() {
		if (!initialized()) {
			throw new IllegalStateException("Method must be called after the panel is initialized");
		}

		return controlsLayout.create(configuration.controlMap);
	}

	ObservableState focused() {
		return focusedListener.focused.observable();
	}

	private void createControls() {
		Value.Validator<Control> controlValueValidator = control -> {
			if (initialized) {
				throw new IllegalStateException("Controls must be configured before the panel is initialized");
			}
		};
		ControlMap controlMap = configuration.controlMap;
		controlMap.controls().forEach(control -> control.addValidator(controlValueValidator));
		if (!editor().settings().readOnly().is()) {
			if (editor().settings().insertEnabled().is()) {
				controlMap.control(INSERT).set(createInsertControl());
			}
			if (editor().settings().updateEnabled().is()) {
				controlMap.control(UPDATE).set(createUpdateControl());
			}
			if (editor().settings().deleteEnabled().is()) {
				controlMap.control(DELETE).set(createDeleteControl());
			}
		}
		controlMap.control(CLEAR).set(createClearControl());
		controlMap.control(SELECT_INPUT_FIELD).set(createSelectInputFieldControl());
		if (configuration.includeInspector) {
			controlMap.control(INSPECT_EDITOR).set(command(this::inspectEditor));
		}
		if (configuration.includeEntityViewer) {
			controlMap.control(VIEW_ENTITY).set(command(this::viewEntity));
		}
	}

	private CommandControl createDeleteControl() {
		return Control.builder()
						.command(this::delete)
						.caption(FrameworkMessages.delete())
						.enabled(State.and(active,
										editor().settings().deleteEnabled(),
										editor().entity().exists()))
						.description(FrameworkMessages.deleteCurrentTip() + ALT_PREFIX + FrameworkMessages.deleteMnemonic() + ")")
						.mnemonic(FrameworkMessages.deleteMnemonic())
						.icon(ICONS.delete())
						.onException(this::onException)
						.build();
	}

	private CommandControl createClearControl() {
		return Control.builder()
						.command(this::clearAndRequestFocus)
						.caption(Messages.clear())
						.enabled(active)
						.description(Messages.clearTip() + ALT_PREFIX + Messages.clearMnemonic() + ")")
						.mnemonic(Messages.clearMnemonic())
						.icon(ICONS.clear())
						.onException(this::onException)
						.build();
	}

	private CommandControl createSelectInputFieldControl() {
		return command(this::selectInputField);
	}

	private void inspectEditor() {
		if (inspector == null) {
			inspector = new EditorInspector(components);
		}
		if (inspector.isShowing()) {
			Ancestor.window().of(inspector).toFront();
		}
		else {
			Dialogs.builder()
							.component(inspector)
							.owner(this)
							.title(model.entityDefinition().caption())
							.modal(false)
							.show();
		}
	}

	private CommandControl createUpdateControl() {
		return Control.builder()
						.command(this::update)
						.caption(FrameworkMessages.update())
						.enabled(State.and(active,
										editor().settings().updateEnabled(),
										editor().entity().modified()))
						.description(FrameworkMessages.updateTip() + ALT_PREFIX + FrameworkMessages.updateMnemonic() + ")")
						.mnemonic(FrameworkMessages.updateMnemonic())
						.icon(ICONS.update())
						.onException(this::onException)
						.build();
	}

	private CommandControl createInsertControl() {
		return Control.builder()
						.command(this::insert)
						.caption(FrameworkMessages.insert())
						.enabled(State.and(active, editor().settings().insertEnabled()))
						.description(FrameworkMessages.insertTip() + ALT_PREFIX + FrameworkMessages.insertMnemonic() + ")")
						.mnemonic(FrameworkMessages.insertMnemonic())
						.icon(ICONS.add())
						.onException(this::onException)
						.build();
	}

	private Collection<ComponentEntry> selectComponentEntries() {
		return components.entries()
						.filter(entry -> !configuration.excludeFromSelection.contains(entry.attribute()))
						.filter(entry -> componentSelectable(entry.component().get()))
						.collect(toList());
	}

	@Override
	public void addNotify() {
		super.addNotify();
		if (configuration.focusActivation) {
			//join the active-panel group only while displayable, so a discarded panel
			//(e.g. a cancelled dialog edit panel) does not linger in the static group forever
			ACTIVE_STATE_GROUP.add(active);
		}
	}

	@Override
	public void removeNotify() {
		super.removeNotify();
		if (configuration.focusActivation) {
			ACTIVE_STATE_GROUP.remove(active);
		}
	}

	private void setupPersistToggles() {
		// Shown and enabled only while a new entity can be inserted, which is when a persisted value applies
		ObservableState insertable = State.and(editor().settings().insertEnabled(), editor().settings().readOnly().not());
		persistToggles = PersistToggles.enable(components, insertable,
						configuration.controlMap.keyStroke(PERSIST).get(), MESSAGES.getString("persist_value"));
		if (restoredPersist != null) {
			persistToggles.restore(restoredPersist);
		}
	}

	// Only the states differing from their defaults, so that an untouched panel stores nothing and a later change to
	// a default isn't held back by a stored copy of it. A panel not yet initialized, its persist toggles not yet
	// specified, stores what it restored, leaving the preferences as they were in case it restored nothing.
	private void storePersist(Preferences preferences) {
		JSONObject changed = persistToggles == null ? restoredPersist : persistToggles.changed();
		if (changed != null) {
			if (changed.isEmpty()) {
				preferences.remove(PERSIST_KEY);
			}
			else {
				preferences.put(PERSIST_KEY, changed.toString());
			}
		}
	}

	private void setupKeyboardActions() {
		ControlMap controlMap = configuration.controlMap;
		ControlKeyBindings bindings = new ControlKeyBindings();
		// PERSIST's key stroke is bound on each component with a persist toggle, see setupPersistToggles()
		controlMap.keys().stream()
						.filter(controlKey -> controlKey != PERSIST)
						.forEach(controlKey -> bindings.bind(controlMap, controlKey, keyEvent ->
										keyEvent.condition(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
														.enable(this)));
	}

	private void viewEntity() {
		EntityViewer.view(editor().entity().get(), model.connection(), this);
	}

	private static Config configure(Consumer<Config> configuration, EntityDefinition entityDefinition) {
		Config config = new Config(entityDefinition);
		requireNonNull(configuration).accept(config);

		return new Config(config);
	}

	private void handleException(Exception exception) {
		if (exception instanceof EntityValidationException ||
						exception instanceof UncheckedEntityValidationException ||
						exception instanceof ReferentialIntegrityException ||
						exception instanceof EntityModifiedException) {
			LOG.debug(exception.getMessage(), exception);
		}
		else {
			LOG.error(exception.getMessage(), exception);
		}
		onException(exception);
	}

	// The entity being edited, rather than one of a detail editor, which this editor can not take
	boolean merges(EntityModifiedException exception) {
		Entity editing = editor().entity().get();

		return configuration.mergeModified && exception.modified().isPresent()
						&& exception.entity().type().equals(editing.type())
						&& exception.entity().originalPrimaryKey().equals(editing.originalPrimaryKey());
	}

	// Theirs selected with the lazy columns mine has, empty in case the entity has been deleted by now
	Optional<EntityMerge> merge(EntityModifiedException exception) {
		Entity mine = exception.entity();
		List<Entity> theirs = model.connection().select(where(key(mine.originalPrimaryKey()))
						.include(model.entityDefinition().columns().definitions().stream()
										.filter(definition -> !definition.selected())
										.map(ColumnDefinition::attribute)
										.filter(mine::contains)
										.collect(toSet()))
						.build());
		if (theirs.isEmpty()) {
			return Optional.empty();
		}

		return Optional.of(EntityMerge.builder()
						.mine(mine)
						.theirs(theirs.get(0))
						.base(mine.copy().builder().original().build())
						.build());
	}

	private void displayMerge(EntityMerge merge) {
		EntityMergePanel mergePanel = EntityMergePanel.builder()
						.merge(merge)
						.build();
		Runnable dispose = () -> Ancestor.window().of(mergePanel).dispose();
		Dialogs.action()
						.component(borderLayoutPanel()
										.center(mergePanel)
										.border(emptyBorder()))
						.owner(this)
						.title(model.entityDefinition().caption() + " - " + MESSAGES.getString("modified"))
						.defaultAction(Control.builder()
										.command(() -> {
											// modified over theirs, for the user to review and update
											editor().entity().replace(merge.merged());
											dispose.run();
										})
										.caption(MESSAGES.getString("merge"))
										.mnemonic(MESSAGES.getString("merge_mnemonic").charAt(0))
										.enabled(merge.complete())
										.build())
						.action(Control.builder()
										.command(() -> {
											dispose.run();
											commands.refresh().execute();// refreshed rather than replaced, so that a table updates the row as well
										})
										.caption(MESSAGES.getString("use_theirs"))
										.mnemonic(MESSAGES.getString("use_theirs_mnemonic").charAt(0))
										.build())
						.escapeAction(Control.builder()
										.command(dispose::run)
										.caption(Messages.cancel())
										.mnemonic(Messages.cancelMnemonic())
										.build())
						.onShown(dialog -> mergePanel.requestFocusInWindow())
						.show();
	}

	private Optional<ComponentEntry> firstInvalid(Collection<AttributeValidationException> invalidAttributes) {
		// Primary path: identify the editor whose current value matches one of the rejected
		// values. In multi-slot configurations the same attribute may report invalid in several
		// detail editors (e.g., a non-present slot with a required attribute null); only the
		// editor whose validator actually fired holds the value the exception carries.
		Optional<ComponentEntry> matchedByValue = components.entries()
						.filter(entry -> invalidAttributes.stream()
										.anyMatch(invalid -> invalid.attribute().equals(entry.attribute()) &&
														Objects.equals(invalid.value(), entry.source().editor().value(entry.attribute()).get())))
						.min(EntityEditPanel::compareFocusOrder);
		if (matchedByValue.isPresent()) {
			return matchedByValue;
		}

		// Fallback: any editor reporting the attribute invalid. Covers cases where the value
		// doesn't disambiguate cleanly (exotic types with surprising equals semantics, or rare
		// timing where the editor's value mutated between throw and focus).
		Set<Attribute<?>> attributes = invalidAttributes.stream()
						.map(AttributeValidationException::attribute)
						.collect(toSet());

		return components.entries()
						.filter(entry -> attributes.contains(entry.attribute()))
						.filter(entry -> !entry.source().editor().value(entry.attribute()).valid().is())
						.min(EntityEditPanel::compareFocusOrder);
	}

	private List<Item<ComponentEntry>> disambiguate(Collection<ComponentEntry> entries) {
		Entities entities = model.entities();
		Map<String, Long> captionCounts = entries.stream()
						.collect(groupingBy(entry -> entry.component().caption(), counting()));

		return entries.stream()
						.map(entry -> item(entry, createLabel(entry, captionCounts, entry.component().caption(), entities)))
						.collect(toList());
	}

	private static String createLabel(ComponentEntry entry, Map<String, Long> captionCounts, String caption, Entities entities) {
		if (captionCounts.get(caption) > 1) {
			// In multi-slot configurations the same attribute appears in multiple detail editors;
			// disambiguate by the link's caption (which defaults to the link name). Master entries
			// fall back to the detail entity caption (different types sharing the same attribute caption).
			return entry.detailCaption() != null
							? caption + " " + entry.detailCaption()
							: caption + " (" + entities.definition(entry.attribute().entityType()).caption() + ")";
		}

		return caption;
	}

	private void onEntityChanging() {
		if (configuration.modifiedWarning && components.editor().entity().modified().is()) {
			Set<Attribute<?>> modified = components.editor().entity().modified().attributes().get();
			if (showConfirmDialog(this, createModifiedMessage(modified),
							FrameworkMessages.modifiedWarningTitle(), JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
				if (!modified.isEmpty()) {
					requestModifiedFocus(modified.iterator().next());
				}
				throw new CancelException();
			}
		}
	}

	void requestModifiedFocus(Attribute<?> attribute) {
		Optional<ComponentEntry> matched = components.entries()
						.filter(entry -> entry.attribute().equals(attribute) &&
										entry.source().editor().entity().exists().is() &&
										entry.source().editor().value(attribute).modified().is())
						.min(EntityEditPanel::compareFocusOrder);
		if (matched.isPresent()) {
			focus().request(matched.get().component().get());
		}
		else {
			focus().request(attribute);
		}
	}

	private String createModifiedMessage(Set<Attribute<?>> modified) {
		if (modified.isEmpty()) {
			return FrameworkMessages.modifiedWarning();
		}

		return modified.stream()
						.map(attribute -> components.editor().entities().definition(attribute.entityType()).attributes().definition(attribute))
						.map(AttributeDefinition::caption)
						.collect(Collectors.joining(", ", "", "\n\n" + FrameworkMessages.modifiedWarning()));
	}

	private EditorComponents createEditorComponents(SwingEntityEditor editor) {
		EditorComponents editorComponents = EditorComponents.editorComponents(editor);
		editorComponents.defaults().validIndicator().set(configuration.validIndicator);
		editorComponents.defaults().warningIndicator().set(configuration.warningIndicator);
		editorComponents.defaults().modifiedIndicator().set(configuration.modifiedIndicator);
		editorComponents.defaults().transferFocusOnEnter().set(configuration.transferFocusOnEnter);
		editorComponents.editor().entity().changing().addListener(this::onEntityChanging);

		return editorComponents;
	}

	private static int compareFocusOrder(ComponentEntry entry1, ComponentEntry entry2) {
		return LAYOUT_FOCUS_TRAVERSAL_POLICY.getComparator().compare(entry1.component().get(), entry2.component().get());
	}

	private static boolean componentSelectable(@Nullable JComponent component) {
		return component != null &&
						component.isDisplayable() &&
						component.isVisible() &&
						component.isEnabled() &&
						focusableComponent(component).isFocusable();
	}

	private static JComponent focusableComponent(JComponent component) {
		if (component instanceof JSpinner && ((JSpinner) component).getEditor() instanceof JSpinner.DefaultEditor) {
			JComponent textField = ((JSpinner.DefaultEditor) ((JSpinner) component).getEditor()).getTextField();
			if (textField.isFocusable()) {
				return textField;
			}
		}

		return component;
	}

	private static Controls.Layout createControlsLayout() {
		return Controls.layout(asList(
						INSERT,
						UPDATE,
						DELETE,
						CLEAR
		));
	}

	/**
	 * Contains configuration settings for a {@link EntityEditPanel} which must be set before the panel is initialized.
	 */
	public static final class Config {

		/**
		 * Specifies whether to include a {@link EntityViewer} action on this edit panel, triggered with CTRL-ALT-V by default.
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 */
		public static final PropertyValue<Boolean> INCLUDE_ENTITY_VIEWER =
						booleanValue(EntityEditPanel.class.getName() + ".includeEntityViewer", true);

		/**
		 * Specifies whether to include an Editor Inspector on this edit panel, triggered with CTRL-ALT-R.
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: false
		 * </ul>
		 */
		public static final PropertyValue<Boolean> INCLUDE_INSPECTOR =
						booleanValue(EntityEditPanel.class.getName() + ".includeInspector", false);

		/**
		 * Specifies whether edit panels should be activated when the panel (or its parent EntityPanel) receives focus
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 */
		public static final PropertyValue<Boolean> FOCUS_ACTIVATION =
						booleanValue(EntityEditPanel.class.getName() + ".focusActivation", true);

		/**
		 * Indicates whether the panel should ask for confirmation before inserting
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: false
		 * </ul>
		 */
		public static final PropertyValue<Boolean> CONFIRM_INSERT =
						booleanValue(EntityEditPanel.class.getName() + ".confirmInsert", false);

		/**
		 * Indicates whether the panel should ask for confirmation before updating
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 */
		public static final PropertyValue<Boolean> CONFIRM_UPDATE =
						booleanValue(EntityEditPanel.class.getName() + ".confirmUpdate", true);

		/**
		 * Indicates whether the panel should ask for confirmation before deleting
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 */
		public static final PropertyValue<Boolean> CONFIRM_DELETE =
						booleanValue(EntityEditPanel.class.getName() + ".confirmDelete", true);

		/**
		 * Indicates whether the panel should ask for confirmation before discarding unsaved modifications
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: false
		 * </ul>
		 */
		public static final PropertyValue<Boolean> MODIFIED_WARNING =
						booleanValue(EntityEditPanel.class.getName() + ".modifiedWarning", false);


		/**
		 * Specifies whether components should indicate the validity of their current value
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 * @see is.codion.swing.common.ui.component.indicator.ValidationIndicator
		 */
		public static final PropertyValue<Boolean> VALID_INDICATOR =
						booleanValue(EntityEditPanel.class.getName() + ".validIndicator", true);

		/**
		 * Specifies whether components should indicate that the value carries a warning — the soft validation severity,
		 * for a value that is permitted but implausible
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 * @see is.codion.swing.common.ui.component.indicator.ValidationIndicator
		 * @see is.codion.framework.domain.entity.EntityValidator#warning
		 */
		public static final PropertyValue<Boolean> WARNING_INDICATOR =
						booleanValue(EntityEditPanel.class.getName() + ".warningIndicator", true);

		/**
		 * Specifies whether components should indicate that the value is modified
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 * @see is.codion.swing.common.ui.component.indicator.ModifiedIndicator
		 */
		public static final PropertyValue<Boolean> MODIFIED_INDICATOR =
						booleanValue(EntityEditPanel.class.getName() + ".modifiedIndicator", true);

		/**
		 * Specifies whether components should transfer focus on enter
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 */
		public static final PropertyValue<Boolean> TRANSFER_FOCUS_ON_ENTER =
						booleanValue(EntityEditPanel.class.getName() + ".transferFocusOnEnter", true);

		/**
		 * Specifies whether an update failing because the entity has been modified by someone else since it was loaded
		 * offers to merge the two versions, rather than displaying the error
		 * <ul>
		 * <li>Value type: Boolean
		 * <li>Default value: true
		 * </ul>
		 * @see EntityEditPanel#onEntityModifiedException(EntityModifiedException)
		 */
		public static final PropertyValue<Boolean> MERGE_MODIFIED =
						booleanValue(EntityEditPanel.class.getName() + ".mergeModified", true);

		private static final Confirmer DEFAULT_INSERT_CONFIRMER = new InsertConfirmer();
		private static final Confirmer DEFAULT_UPDATE_CONFIRMER = new UpdateConfirmer();
		private static final Confirmer DEFAULT_DELETE_CONFIRMER = new DeleteConfirmer();

		private boolean clearAfterInsert = true;
		private boolean requestFocusAfterInsert = true;
		private boolean focusActivation = FOCUS_ACTIVATION.getOrThrow();
		private boolean includeEntityViewer = INCLUDE_ENTITY_VIEWER.getOrThrow();
		private boolean includeInspector = INCLUDE_INSPECTOR.getOrThrow();
		private ReferentialIntegrityErrorHandling referentialIntegrityErrorHandling =
						ReferentialIntegrityErrorHandling.HANDLING.getOrThrow();
		private boolean confirmInsert = CONFIRM_INSERT.getOrThrow();
		private boolean confirmUpdate = CONFIRM_UPDATE.getOrThrow();
		private boolean confirmDelete = CONFIRM_DELETE.getOrThrow();
		private Confirmer insertConfirmer = DEFAULT_INSERT_CONFIRMER;
		private Confirmer deleteConfirmer = DEFAULT_DELETE_CONFIRMER;
		private Confirmer updateConfirmer = DEFAULT_UPDATE_CONFIRMER;
		private Set<Attribute<?>> excludeFromSelection = emptySet();
		private boolean modifiedWarning = MODIFIED_WARNING.getOrThrow();
		private boolean mergeModified = MERGE_MODIFIED.getOrThrow();
		private boolean validIndicator = VALID_INDICATOR.getOrThrow();
		private boolean warningIndicator = WARNING_INDICATOR.getOrThrow();
		private boolean modifiedIndicator = MODIFIED_INDICATOR.getOrThrow();
		private boolean transferFocusOnEnter = TRANSFER_FOCUS_ON_ENTER.getOrThrow();

		final ControlMap controlMap;

		private final EntityDefinition entityDefinition;

		private Config(EntityDefinition entityDefinition) {
			this.entityDefinition = entityDefinition;
			this.controlMap = controlMap(ControlKeys.class);
		}

		private Config(Config config) {
			this.entityDefinition = config.entityDefinition;
			this.controlMap = config.controlMap.copy();
			this.clearAfterInsert = config.clearAfterInsert;
			this.requestFocusAfterInsert = config.requestFocusAfterInsert;
			this.referentialIntegrityErrorHandling = config.referentialIntegrityErrorHandling;
			this.focusActivation = config.focusActivation;
			this.confirmInsert = config.confirmInsert;
			this.confirmUpdate = config.confirmUpdate;
			this.confirmDelete = config.confirmDelete;
			this.insertConfirmer = config.insertConfirmer;
			this.updateConfirmer = config.updateConfirmer;
			this.deleteConfirmer = config.deleteConfirmer;
			this.includeEntityViewer = config.includeEntityViewer;
			this.includeInspector = config.includeInspector;
			this.excludeFromSelection = unmodifiableSet(new HashSet<>(config.excludeFromSelection));
			this.modifiedWarning = config.modifiedWarning;
			this.mergeModified = config.mergeModified;
			this.validIndicator = config.validIndicator;
			this.warningIndicator = config.warningIndicator;
			this.modifiedIndicator = config.modifiedIndicator;
			this.transferFocusOnEnter = config.transferFocusOnEnter;
		}

		/**
		 * @param controlKey the control key
		 * @param keyStroke provides access to the {@link Value} controlling the keyStroke for the given control
		 * @return this Config instance
		 */
		public Config keyStroke(ControlKey<?> controlKey, Consumer<Value<KeyStroke>> keyStroke) {
			requireNonNull(keyStroke).accept(controlMap.keyStroke(controlKey));
			return this;
		}

		/**
		 * @param clearAfterInsert controls whether the UI should be cleared after insert has been performed
		 * @return this Config instance
		 */
		public Config clearAfterInsert(boolean clearAfterInsert) {
			this.clearAfterInsert = clearAfterInsert;
			return this;
		}

		/**
		 * @param requestFocusAfterInsert controls whether the UI should request focus after insert has been performed
		 * @return this Config instance
		 * @see InputFocus#afterInsert()
		 */
		public Config requestFocusAfterInsert(boolean requestFocusAfterInsert) {
			this.requestFocusAfterInsert = requestFocusAfterInsert;
			return this;
		}

		/**
		 * @param referentialIntegrityErrorHandling controls which action to take on a referential integrity error on delete
		 * @return this Config instance
		 */
		public Config referentialIntegrityErrorHandling(ReferentialIntegrityErrorHandling referentialIntegrityErrorHandling) {
			this.referentialIntegrityErrorHandling = requireNonNull(referentialIntegrityErrorHandling);
			return this;
		}

		/**
		 * @param focusActivation true if the edit panel should be activated when it or its parent EntityPanel receives focus
		 * @return this Config instance
		 * @see #FOCUS_ACTIVATION
		 */
		public Config focusActivation(boolean focusActivation) {
			this.focusActivation = focusActivation;
			return this;
		}

		/**
		 * @param includeEntityViewer true if a {@link EntityViewer} action should be available in this panel, triggered with CTRL-ALT-V.
		 * @return this Config instance
		 * @see #INCLUDE_ENTITY_VIEWER
		 */
		public Config includeEntityViewer(boolean includeEntityViewer) {
			this.includeEntityViewer = includeEntityViewer;
			return this;
		}

		/**
		 * @param includeInspector true if an Editor Inspector should be available in this edit panel, triggered with CTRL-ALT-R.
		 * @return this Config instance
		 */
		public Config includeInspector(boolean includeInspector) {
			this.includeInspector = includeInspector;
			return this;
		}

		/**
		 * @param confirmInsert whether to confirm before inserting
		 * @return this Config instance
		 * @see #insertConfirmer(Confirmer)
		 * @see #CONFIRM_INSERT
		 */
		public Config confirmInsert(boolean confirmInsert) {
			this.confirmInsert = confirmInsert;
			return this;
		}

		/**
		 * @param confirmUpdate whether to confirm before updating
		 * @return this Config instance
		 * @see #updateConfirmer(Confirmer)
		 * @see #CONFIRM_UPDATE
		 */
		public Config confirmUpdate(boolean confirmUpdate) {
			this.confirmUpdate = confirmUpdate;
			return this;
		}

		/**
		 * @param confirmDelete whether to confirm before deleting
		 * @return this Config instance
		 * @see #deleteConfirmer(Confirmer)
		 * @see #CONFIRM_DELETE
		 */
		public Config confirmDelete(boolean confirmDelete) {
			this.confirmDelete = confirmDelete;
			return this;
		}

		/**
		 * @param insertConfirmer the insert confirmer
		 * @return this Config instance
		 * @see #confirmInsert(boolean)
		 */
		public Config insertConfirmer(Confirmer insertConfirmer) {
			this.insertConfirmer = requireNonNull(insertConfirmer);
			return this;
		}

		/**
		 * @param deleteConfirmer the delete confirmer
		 * @return this Config instance
		 * @see #confirmDelete(boolean)
		 */
		public Config deleteConfirmer(Confirmer deleteConfirmer) {
			this.deleteConfirmer = requireNonNull(deleteConfirmer);
			return this;
		}

		/**
		 * @param updateConfirmer the update confirmer
		 * @return this Config instance
		 * @see #confirmUpdate(boolean)
		 */
		public Config updateConfirmer(Confirmer updateConfirmer) {
			this.updateConfirmer = requireNonNull(updateConfirmer);
			return this;
		}

		/**
		 * Specifies the attributes that should be excluded when presenting a component selection list.
		 * @param excludeFromSelection a {@link Collection} containing the attributes to exclude from component selection
		 * @return this Config instance
		 * @throws IllegalArgumentException in case an attribute is not found in the underlying entity
		 * @see #selectInputField()
		 */
		public Config excludeFromSelection(Collection<? extends Attribute<?>> excludeFromSelection) {
			requireNonNull(excludeFromSelection).forEach(attribute -> entityDefinition.attributes().definition(attribute));
			this.excludeFromSelection = unmodifiableSet(new HashSet<>(excludeFromSelection));
			return this;
		}


		/**
		 * @param modifiedWarning specifies whether this edit panel presents a warning before discarding unsaved modifications
		 * @return this Config instance
		 * @see #MODIFIED_WARNING
		 * @see EditorEntity#modified()
		 * @see EditorEntity#set(Entity)
		 * @see EditorEntity#defaults()
		 */
		public Config modifiedWarning(boolean modifiedWarning) {
			this.modifiedWarning = modifiedWarning;
			return this;
		}

		/**
		 * @param mergeModified true if an update failing because the entity has been modified by someone else should
		 * offer to merge the two versions, false to display the error
		 * @return this Config instance
		 * @see #MERGE_MODIFIED
		 * @see EntityEditPanel#onEntityModifiedException(EntityModifiedException)
		 */
		public Config mergeModified(boolean mergeModified) {
			this.mergeModified = mergeModified;
			return this;
		}

		/**
		 * If set to true then components will indicate whether the current value is valid.
		 * This applies to all components created by this edit component panel as well as
		 * components set via {@link #component(Attribute)}
		 * @param validIndicator specifies whether components should indicate validity
		 * @return this Config instance
		 * @see #VALID_INDICATOR
		 * @see is.codion.swing.common.ui.component.indicator.ValidationIndicator
		 */
		public Config validIndicator(boolean validIndicator) {
			this.validIndicator = validIndicator;
			return this;
		}

		/**
		 * If set to true then components will indicate whether the current value carries a warning — the soft validation
		 * severity, for a value that is permitted but implausible. Independent of {@link #validIndicator(boolean)}; where
		 * a value is both invalid and warned, the invalid presentation wins.
		 * @param warningIndicator specifies whether components should indicate a warning
		 * @return this Config instance
		 * @see #WARNING_INDICATOR
		 * @see is.codion.swing.common.ui.component.indicator.ValidationIndicator
		 * @see is.codion.framework.domain.entity.EntityValidator#warning
		 */
		public Config warningIndicator(boolean warningIndicator) {
			this.warningIndicator = warningIndicator;
			return this;
		}

		/**
		 * If set to true then component labels will indicate that the value is modified.
		 * This applies to all components created by this edit component panel as well as
		 * components set via {@link #component(Attribute)} as long
		 * as the component has a JLabel associated with its 'labeledBy' client property.
		 * @param modifiedIndicator specifies whether components should indicate modification
		 * @return this Config instance
		 * @see #MODIFIED_INDICATOR
		 * @see JLabel#setLabelFor(Component)
		 */
		public Config modifiedIndicator(boolean modifiedIndicator) {
			this.modifiedIndicator = modifiedIndicator;
			return this;
		}

		/**
		 * @param transferFocusOnEnter specifies whether components will transfer focus on enter
		 * @return this Config instance
		 * @see #TRANSFER_FOCUS_ON_ENTER
		 */
		public Config transferFocusOnEnter(boolean transferFocusOnEnter) {
			this.transferFocusOnEnter = transferFocusOnEnter;
			return this;
		}
	}

	/**
	 * Handles displaying confirmation messages for common actions to the user.
	 */
	@FunctionalInterface
	public interface Confirmer {

		/**
		 * Returns true if the action is confirmed, presents a confirmation dialog to the user if required.
		 * <p>The entities are immutable copies of the ones to insert, update or delete, an updated one
		 * keeping its original values, so {@link Entity#modified(Attribute)} tells what the update changes.
		 * @param entities the entities to insert, update or delete
		 * @param dialogOwner the owner for the dialog
		 * @return true if the action is confirmed
		 */
		boolean confirm(Collection<Entity> entities, JComponent dialogOwner);

		/**
		 * Shows a confirmation dialog
		 * @param dialogOwner the dialog owner
		 * @param message the dialog message
		 * @param title the dialog title
		 * @return true if the action is confirmed
		 */
		default boolean confirm(JComponent dialogOwner, String message, String title) {
			return showConfirmDialog(dialogOwner, message, title, JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION;
		}
	}

	/**
	 * Provides async commands.
	 */
	public final class EditPanelCommands {

		private EditPanelCommands() {}

		/**
		 * Returns an async refresh command builder
		 * @return a new async refresh command builder
		 */
		public RefreshCommand.Builder refresh() {
			return new DefaultRefreshCommand.DefaultBuilder(EntityEditPanel.this);
		}

		/**
		 * Returns an async insert command builder
		 * @return a new async insert command builder
		 */
		public InsertCommand.Builder insert() {
			return new DefaultInsertCommand.DefaultBuilder(EntityEditPanel.this);
		}

		/**
		 * Returns an async update command builder
		 * @return a new async update command builder
		 */
		public UpdateCommand.Builder update() {
			return new DefaultUpdateCommand.DefaultBuilder(EntityEditPanel.this);
		}

		/**
		 * Returns an async delete command builder
		 * @return a new async delete command builder
		 */
		public DeleteCommand.Builder delete() {
			return new DefaultDeleteCommand.DefaultBuilder(EntityEditPanel.this);
		}
	}

	/**
	 * Performs a refresh.
	 */
	public interface RefreshCommand extends Command {

		@Override
		void execute();

		/**
		 * Builds an async refresh command
		 */
		interface Builder {

			/**
			 * @param onRefresh called after a successful refresh
			 * @return this builder instance
			 */
			Builder onRefresh(Runnable onRefresh);

			/**
			 * @param onRefresh called after a successful refresh
			 * @return this builder instance
			 */
			Builder onRefresh(Consumer<Entity> onRefresh);

			/**
			 * Builds and executes this command
			 */
			void execute();

			/**
			 * @return the command
			 */
			RefreshCommand build();
		}
	}

	/**
	 * Performs insert.
	 */
	public interface InsertCommand extends Command {

		/**
		 * @throws EntityValidationException in case of validation failure
		 */
		@Override
		void execute() throws EntityValidationException;

		/**
		 * Builds an async insert command
		 */
		interface Builder {

			/**
			 * @param confirm specifies whether confirmation should be requested, default false
			 * @return this builder instance
			 */
			Builder confirm(boolean confirm);

			/**
			 * @param requestFocus specifies whether focus is requested after the insert, default true
			 * @return this builder instance
			 * @see EntityEditPanel.Config#requestFocusAfterInsert(boolean)
			 */
			Builder requestFocus(boolean requestFocus);

			/**
			 * @param clear specifies whether the panel is cleared after insert, default true
			 * @return this builder instance
			 * @see EntityEditPanel.Config#clearAfterInsert(boolean)
			 */
			Builder clear(boolean clear);

			/**
			 * @param onInsert called after a successful insert
			 * @return this builder instance
			 */
			Builder onInsert(Runnable onInsert);

			/**
			 * @param onInsert called after a successful insert
			 * @return this builder instance
			 */
			Builder onInsert(Consumer<Entity> onInsert);

			/**
			 * Builds and executes this command
			 * @throws EntityValidationException in case of validation failure
			 */
			void execute() throws EntityValidationException;

			/**
			 * @return the command
			 */
			InsertCommand build();
		}
	}

	/**
	 * Performs update.
	 */
	public interface UpdateCommand extends Command {

		/**
		 * @throws EntityValidationException in case of validation failure
		 */
		@Override
		void execute() throws EntityValidationException;

		/**
		 * Builds an async update command
		 */
		interface Builder {

			/**
			 * @param confirm specifies whether confirmation should be requested, default true
			 * @return this builder instance
			 */
			Builder confirm(boolean confirm);

			/**
			 * @param requestFocus specifies whether focus is requested after the update, default true
			 * @return this builder instance
			 */
			Builder requestFocus(boolean requestFocus);

			/**
			 * @param onUpdate called after a successful update
			 * @return this builder instance
			 */
			Builder onUpdate(Runnable onUpdate);

			/**
			 * @param onUpdate called after a successful update
			 * @return this builder instance
			 */
			Builder onUpdate(Consumer<Entity> onUpdate);

			/**
			 * Builds and executes this command
			 * @throws EntityValidationException in case of validation failure
			 */
			void execute() throws EntityValidationException;

			/**
			 * @return the command
			 */
			UpdateCommand build();
		}
	}

	/**
	 * Performs delete.
	 */
	public interface DeleteCommand extends Command {

		@Override
		void execute();

		/**
		 * Builds an async delete command
		 */
		interface Builder {

			/**
			 * @param confirm specifies whether confirmation should be requested, default true
			 * @return this builder instance
			 */
			Builder confirm(boolean confirm);

			/**
			 * @param requestFocus specifies whether focus is requested after the delete, default true
			 * @return this builder instance
			 */
			Builder requestFocus(boolean requestFocus);

			/**
			 * @param onDelete called after a successful delete
			 * @return this builder instance
			 */
			Builder onDelete(Runnable onDelete);

			/**
			 * @param onDelete called after a successful delete
			 * @return this builder instance
			 */
			Builder onDelete(Consumer<Entity> onDelete);

			/**
			 * Builds and executes this command
			 */
			void execute();

			/**
			 * @return the command
			 */
			DeleteCommand build();
		}
	}

	/**
	 * <p>Manages the components that should receive the input focus.
	 * <p>Both master and detail editor components can be referenced by attribute,
	 * allowing focus to be directed to any component in the edit panel.
	 * <p>A disabled component does not receive the focus, since a disabled focus owner receives no key events,
	 * leaving the focus out of reach of the keyboard.
	 * @see EditorComponents#detail()
	 */
	public final class InputFocus {

		private final Initial initial = new Initial();
		private final AfterInsert afterInsert = new AfterInsert();

		private InputFocus() {}

		/**
		 * Request focus for the component associated with the given attribute.
		 * If no component is associated with the attribute, or it is disabled, calling this method has no effect.
		 * If the attribute appears in multiple detail editor slots (multi-slot configurations),
		 * the slot focused is unspecified — use {@link #request(JComponent)} with a slot-resolved
		 * component for deterministic targeting.
		 * Uses {@link JComponent#requestFocusInWindow()}.
		 * @param attribute the attribute of the component to select
		 */
		public void request(Attribute<?> attribute) {
			requireNonNull(attribute);
			JComponent component = components.editorComponent(attribute);
			if (component != null) {
				InputFocus.requestFocus(component);
			}
		}

		/**
		 * Request focus for the given component, bypassing attribute resolution.
		 * Useful for multi-slot detail editor configurations where a specific slot's component
		 * has been resolved by the caller and should receive focus deterministically.
		 * If the component is disabled, calling this method has no effect.
		 * Uses {@link JComponent#requestFocusInWindow()}.
		 * @param component the component to focus
		 */
		public void request(JComponent component) {
			InputFocus.requestFocus(requireNonNull(component));
		}

		/**
		 * @return the initial focus settings
		 */
		public Initial initial() {
			return initial;
		}

		/**
		 * @return the after insert focus settings
		 */
		public AfterInsert afterInsert() {
			return afterInsert;
		}

		/**
		 * Returns the focus to the component focused before an update or delete, in case it can still receive it,
		 * otherwise requests the initial focus.
		 * @param component the component focused before the operation
		 */
		private void restore(@Nullable JComponent component) {
			SwingUtilities.invokeLater(() -> {
				if (component != null && component.isShowing() && component.isEnabled() && component.isFocusable()) {
					focus(component);
				}
				else {
					initial.request();
				}
			});
		}

		private static void requestFocus(@Nullable JComponent component) {
			if (component != null) {
				SwingUtilities.invokeLater(() -> {
					if (focusableComponent(component).isFocusable() && component.isEnabled()) {
						focus(component);
					}
				});
			}
		}

		private static void focus(JComponent component) {
			Ancestor.window().of(component).toFront();
			focusableComponent(component).requestFocusInWindow();
		}

		/**
		 * Manages the component that should receive the initial focus when the panel is activated.
		 */
		public final class Initial {

			private Supplier<@Nullable JComponent> component = () -> null;

			private Initial() {}

			/**
			 * Returns the component which should receive the initial focus, which by default is
			 * the one specified via {@link #set(Supplier)} or {@link #set(JComponent)}.
			 * The fallback, in case none is specified or the one specified is disabled, is the default
			 * component as defined by the focus traversal policy, or if this panel contains no focusable
			 * components, the panel itself.
			 * @return the initial focus component
			 */
			public JComponent get() {
				JComponent initial = component.get();
				if (initial == null || !initial.isEnabled()) {
					Component defaultComponent = LAYOUT_FOCUS_TRAVERSAL_POLICY.getDefaultComponent(EntityEditPanel.this);
					if (defaultComponent instanceof JComponent) {
						return (JComponent) defaultComponent;
					}

					return EntityEditPanel.this;
				}

				return initial;
			}

			/**
			 * <p>Sets the component that should receive the focus when this edit panel is cleared or activated.
			 * @param component the component that should receive the focus when this edit panel is cleared or activated
			 */
			public void set(JComponent component) {
				requireNonNull(component);
				set(() -> component);
			}

			/**
			 * Sets the component associated with the given attribute as the component
			 * that should receive the initial focus in this edit panel.
			 * @param attribute the attribute which component should receive the focus this edit panel is cleared or activated
			 */
			public void set(Attribute<?> attribute) {
				requireNonNull(attribute);
				set(() -> components.editorComponent(attribute));
			}

			/**
			 * <p>Sets the {@link Supplier} supplying the component that should receive the focus when this edit panel is cleared or activated.
			 * @param component supplies the component that should receive the focus when this edit panel is cleared or activated
			 */
			public void set(Supplier<@Nullable JComponent> component) {
				this.component = requireNonNull(component);
			}

			/**
			 * <p>Requests the initial focus, using the component returned by {@link #get()}.
			 * <p>Note that if this panel is not visible then calling this method has no effect.
			 * @see #get()
			 */
			public void request() {
				if (EntityEditPanel.this.isVisible()) {
					requestFocus(get());
				}
			}
		}

		/**
		 * Manages the component that should receive focus after insert has been performed.
		 */
		public final class AfterInsert {

			private Supplier<@Nullable JComponent> component = () -> null;

			private AfterInsert() {}

			/**
			 * Sets the component that should receive the focus after an insert has been performed.
			 * @param component the component that should receive the focus after an insert has been performed
			 */
			public void set(JComponent component) {
				requireNonNull(component);
				set(() -> component);
			}

			/**
			 * Sets the component associated with the given attribute as the component
			 * that should receive the focus after an insert is performed in this edit panel.
			 * @param attribute the attribute which component should receive the focus after an insert has been performed
			 */
			public void set(Attribute<?> attribute) {
				requireNonNull(attribute);
				set(() -> components.editorComponent(attribute));
			}

			/**
			 * Sets the {@link Supplier} supplying the component that should receive the focus after an insert has been performed.
			 * @param component supplies the component that should receive the focus after an insert has been performed
			 */
			public void set(Supplier<@Nullable JComponent> component) {
				this.component = requireNonNull(component);
			}

			/**
			 * Request focus after an insert operation, falling back to the initial focus component,
			 * in case none is specified or the one specified is disabled.
			 * @see Initial#get()
			 */
			public void request() {
				requestFocus(get());
			}

			private JComponent get() {
				JComponent afterInsert = component.get();

				return afterInsert == null || !afterInsert.isEnabled() ? initial.get() : afterInsert;
			}
		}
	}

	private static final class DefaultRefreshCommand implements RefreshCommand {

		private final EntityEditPanel editPanel;
		private final Collection<Consumer<Entity>> onRefresh;

		private DefaultRefreshCommand(DefaultBuilder builder) {
			this.editPanel = builder.editPanel;
			this.onRefresh = builder.onRefresh;
		}

		@Override
		public void execute() {
			EditorTask<Entity> task = editPanel.editor().tasks().refresh();
			Dialogs.progressWorker()
							.task(task::perform)
							.title(MESSAGES.getString("refreshing"))
							.owner(editPanel)
							.onResult(this::handleResult)
							.onException(editPanel::handleException)
							.execute();
		}

		private void handleResult(Result<Entity> result) {
			Entity refreshed = result.handle();
			onRefresh.forEach(consumer -> consumer.accept(refreshed));
		}

		private static final class DefaultBuilder implements Builder {

			private final EntityEditPanel editPanel;
			private final Collection<Consumer<Entity>> onRefresh = new ArrayList<>(1);

			private DefaultBuilder(EntityEditPanel editPanel) {
				this.editPanel = editPanel;
			}

			@Override
			public Builder onRefresh(Runnable onRefresh) {
				requireNonNull(onRefresh);

				return onRefresh(refreshed -> onRefresh.run());
			}

			@Override
			public Builder onRefresh(Consumer<Entity> onRefresh) {
				this.onRefresh.add(requireNonNull(onRefresh));
				return this;
			}

			@Override
			public void execute() {
				build().execute();
			}

			@Override
			public RefreshCommand build() {
				return new DefaultRefreshCommand(this);
			}
		}
	}

	private static final class DefaultInsertCommand implements InsertCommand {

		private final EntityEditPanel editPanel;
		private final boolean confirm;
		private final boolean requestFocus;
		private final boolean clear;
		private final Collection<Consumer<Entity>> onInsert;

		private DefaultInsertCommand(DefaultBuilder builder) {
			this.editPanel = builder.editPanel;
			this.confirm = builder.confirm;
			this.requestFocus = builder.requestFocus;
			this.clear = builder.clear;
			this.onInsert = builder.onInsert;
		}

		@Override
		public void execute() throws EntityValidationException {
			if (!confirm || editPanel.confirmInsert(singleton(editPanel.editor().entity().get()))) {
				EditorTask<Entity> task = editPanel.editor().tasks().insert();
				Dialogs.progressWorker()
								.task(task::perform)
								.title(MESSAGES.getString("inserting"))
								.owner(editPanel)
								.onResult(this::handleResult)
								.onException(editPanel::handleException)
								.execute();
			}
		}

		private void handleResult(Result<Entity> result) {
			Entity inserted = result.handle();
			onInsert.forEach(consumer -> consumer.accept(inserted));
			if (clear) {
				editPanel.editor().entity().defaults();
			}
			if (requestFocus) {
				editPanel.inputFocus.afterInsert().request();
			}
		}

		private static final class DefaultBuilder implements Builder {

			private final EntityEditPanel editPanel;
			private final Collection<Consumer<Entity>> onInsert = new ArrayList<>(1);

			private boolean confirm;
			private boolean requestFocus;
			private boolean clear;

			private DefaultBuilder(EntityEditPanel editPanel) {
				this.editPanel = editPanel;
				this.confirm = editPanel.configuration.confirmInsert;
				this.requestFocus = editPanel.configuration.requestFocusAfterInsert;
				this.clear = editPanel.configuration.clearAfterInsert;
			}

			@Override
			public Builder confirm(boolean confirm) {
				this.confirm = confirm;
				return this;
			}

			@Override
			public Builder requestFocus(boolean requestFocus) {
				this.requestFocus = requestFocus;
				return this;
			}

			@Override
			public Builder clear(boolean clear) {
				this.clear = clear;
				return this;
			}

			@Override
			public Builder onInsert(Runnable onInsert) {
				requireNonNull(onInsert);

				return onInsert(inserted -> onInsert.run());
			}

			@Override
			public Builder onInsert(Consumer<Entity> onInsert) {
				this.onInsert.add(requireNonNull(onInsert));
				return this;
			}

			@Override
			public void execute() throws EntityValidationException {
				build().execute();
			}

			@Override
			public InsertCommand build() {
				return new DefaultInsertCommand(this);
			}
		}
	}

	private static final class DefaultUpdateCommand implements UpdateCommand {

		private final EntityEditPanel editPanel;
		private final boolean confirm;
		private final boolean requestFocus;
		private final Collection<Consumer<Entity>> onUpdate;

		private DefaultUpdateCommand(DefaultBuilder builder) {
			this.editPanel = builder.editPanel;
			this.confirm = builder.confirm;
			this.requestFocus = builder.requestFocus;
			this.onUpdate = builder.onUpdate;
		}

		@Override
		public void execute() throws EntityValidationException {
			if (!confirm || editPanel.confirmUpdate(singleton(editPanel.editor().entity().get()))) {
				EditorTask<Entity> task = editPanel.editor().tasks().update();
				Dialogs.progressWorker()
								.task(task::perform)
								.title(MESSAGES.getString("updating"))
								.owner(editPanel)
								.onResult(this::handleResult)
								.onException(editPanel::handleException)
								.execute();
			}
		}

		private void handleResult(Result<Entity> result) {
			Entity updated = result.handle();
			onUpdate.forEach(consumer -> consumer.accept(updated));
			if (requestFocus) {
				editPanel.inputFocus.restore(lastFocusedComponent.get());
			}
		}

		private static final class DefaultBuilder implements Builder {

			private final EntityEditPanel editPanel;
			private final Collection<Consumer<Entity>> onUpdate = new ArrayList<>(1);
			private boolean confirm;
			private boolean requestFocus = true;

			private DefaultBuilder(EntityEditPanel editPanel) {
				this.editPanel = editPanel;
				this.confirm = editPanel.configuration.confirmUpdate;
			}

			@Override
			public Builder confirm(boolean confirm) {
				this.confirm = confirm;
				return this;
			}

			@Override
			public Builder requestFocus(boolean requestFocus) {
				this.requestFocus = requestFocus;
				return this;
			}

			@Override
			public Builder onUpdate(Runnable onUpdate) {
				requireNonNull(onUpdate);

				return onUpdate(updated -> onUpdate.run());
			}

			@Override
			public Builder onUpdate(Consumer<Entity> onUpdate) {
				this.onUpdate.add(requireNonNull(onUpdate));
				return this;
			}

			@Override
			public void execute() throws EntityValidationException {
				build().execute();
			}

			@Override
			public UpdateCommand build() {
				return new DefaultUpdateCommand(this);
			}
		}
	}

	private static final class DefaultDeleteCommand implements DeleteCommand {

		private final EntityEditPanel editPanel;
		private final boolean confirm;
		private final boolean requestFocus;
		private final Collection<Consumer<Entity>> onDelete;

		private DefaultDeleteCommand(DefaultBuilder builder) {
			this.editPanel = builder.editPanel;
			this.confirm = builder.confirm;
			this.requestFocus = builder.requestFocus;
			this.onDelete = builder.onDelete;
		}

		@Override
		public void execute() {
			if (!confirm || editPanel.confirmDelete(singleton(editPanel.editor().entity().get()))) {
				Dialogs.progressWorker()
								.task(editPanel.editor().tasks().delete()::perform)
								.title(MESSAGES.getString("deleting"))
								.owner(editPanel)
								.onResult(this::handleResult)
								.onException(editPanel::handleException)
								.execute();
			}
		}

		private void handleResult(Result<Entity> result) {
			Entity deleted = result.handle();
			onDelete.forEach(consumer -> consumer.accept(deleted));
			if (requestFocus) {
				editPanel.inputFocus.restore(lastFocusedComponent.get());
			}
		}

		private static final class DefaultBuilder implements Builder {

			private final EntityEditPanel editPanel;
			private final Collection<Consumer<Entity>> onDelete = new ArrayList<>(1);
			private boolean confirm;
			private boolean requestFocus = true;

			private DefaultBuilder(EntityEditPanel editPanel) {
				this.editPanel = editPanel;
				this.confirm = editPanel.configuration.confirmDelete;
			}

			@Override
			public Builder confirm(boolean confirm) {
				this.confirm = confirm;
				return this;
			}

			@Override
			public Builder requestFocus(boolean requestFocus) {
				this.requestFocus = requestFocus;
				return this;
			}

			@Override
			public Builder onDelete(Runnable onDelete) {
				requireNonNull(onDelete);

				return onDelete(deleted -> onDelete.run());
			}

			@Override
			public Builder onDelete(Consumer<Entity> onDelete) {
				this.onDelete.add(requireNonNull(onDelete));
				return this;
			}

			@Override
			public void execute() {
				build().execute();
			}

			@Override
			public DeleteCommand build() {
				return new DefaultDeleteCommand(this);
			}
		}
	}

	static final class EditorPanelFocusTraversalPolicy extends LayoutFocusTraversalPolicy {

		@Override
		public Comparator<? super Component> getComparator() {
			return super.getComparator();
		}
	}

	private static class FocusedListener implements PropertyChangeListener {

		private final State focused = State.state();
		private final WeakReference<EntityEditPanel> reference;

		private FocusedListener(EntityEditPanel editPanel) {
			this.reference = new WeakReference<>(editPanel);
			getCurrentKeyboardFocusManager().addPropertyChangeListener(FOCUS_OWNER, this);
		}

		@Override
		public void propertyChange(PropertyChangeEvent changeEvent) {
			EntityEditPanel editPanel = reference.get();
			if (editPanel == null) {
				getCurrentKeyboardFocusManager().removePropertyChangeListener(FOCUS_OWNER, this);
				return;
			}
			Component focusedComponent = (Component) changeEvent.getNewValue();
			if (focusedComponent instanceof JComponent) {
				focused.set(Ancestor.ofType(EntityEditPanel.class).of(focusedComponent).get() == editPanel);
			}
		}
	}

	private static final class EditFocusListener implements PropertyChangeListener {

		@Override
		public void propertyChange(PropertyChangeEvent changeEvent) {
			Component focusedComponent = (Component) changeEvent.getNewValue();
			if (focusedComponent instanceof JComponent) {
				// A push button triggers an action, Update or Delete for one, receiving the focus when clicked
				// or via its mnemonic, and is no place to return the focus to after the action
				if (!(focusedComponent instanceof JButton)) {
					setLastFocusedComponent((JComponent) focusedComponent);
				}
				EntityEditPanel editPanel = null;
				EntityPanel entityPanel = entityPanel(focusedComponent);
				if (entityPanel != null) {
					if (entityPanel.containsEditPanel()) {
						editPanel = entityPanel.editPanel();
					}
				}
				else {
					editPanel = Ancestor.ofType(EntityEditPanel.class).of(focusedComponent).get();
				}
				if (editPanel != null && editPanel.configuration.focusActivation) {
					editPanel.active.set(true);
				}
			}
		}

		private static void setLastFocusedComponent(JComponent focusedComponent) {
			//only ever accessed on the EDT
			lastFocusedComponent = new WeakReference<>(focusedComponent);
		}

		private static @Nullable EntityPanel entityPanel(Component focusedComponent) {
			if (focusedComponent instanceof JTabbedPane) {
				Component selectedComponent = ((JTabbedPane) focusedComponent).getSelectedComponent();
				if (selectedComponent instanceof EntityPanel) {
					return (EntityPanel) selectedComponent;
				}
			}

			return Ancestor.ofType(EntityPanel.class).of(focusedComponent).get();
		}
	}

	private static final class InsertConfirmer implements Confirmer {

		@Override
		public boolean confirm(Collection<Entity> entities, JComponent dialogOwner) {
			return confirm(dialogOwner, FrameworkMessages.confirmInsert(), FrameworkMessages.insert());
		}
	}

	private static final class UpdateConfirmer implements Confirmer {

		@Override
		public boolean confirm(Collection<Entity> entities, JComponent dialogOwner) {
			return confirm(dialogOwner, FrameworkMessages.confirmUpdate(entities.size()), FrameworkMessages.update());
		}
	}

	private static final class DeleteConfirmer implements Confirmer {

		@Override
		public boolean confirm(Collection<Entity> entities, JComponent dialogOwner) {
			return confirm(dialogOwner, FrameworkMessages.confirmDelete(entities.size()), FrameworkMessages.delete());
		}
	}
}
