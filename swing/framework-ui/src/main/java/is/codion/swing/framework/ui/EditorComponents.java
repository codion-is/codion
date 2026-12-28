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
package is.codion.swing.framework.ui;

import is.codion.common.reactive.observable.Observable;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.AbstractValueSet;
import is.codion.common.reactive.value.Value;
import is.codion.common.reactive.value.ValueSet;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.AttributeDefinition;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.ColumnDefinition;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.model.EntityEditor;
import is.codion.framework.model.EntityEditor.EditorValue;
import is.codion.swing.common.model.component.combobox.SwingFilterComboBoxModel;
import is.codion.swing.common.model.component.list.SwingFilterListModel;
import is.codion.swing.common.ui.component.Components;
import is.codion.swing.common.ui.component.builder.ComponentBuilder;
import is.codion.swing.common.ui.component.builder.ComponentValueBuilder;
import is.codion.swing.common.ui.component.button.CheckBoxBuilder;
import is.codion.swing.common.ui.component.button.NullableCheckBoxBuilder;
import is.codion.swing.common.ui.component.combobox.ComboBoxBuilder;
import is.codion.swing.common.ui.component.combobox.ItemComboBoxBuilder;
import is.codion.swing.common.ui.component.label.LabelBuilder;
import is.codion.swing.common.ui.component.list.FilterList;
import is.codion.swing.common.ui.component.panel.AbstractFormBuilder;
import is.codion.swing.common.ui.component.panel.FormBuilder;
import is.codion.swing.common.ui.component.panel.InputPanelBuilder;
import is.codion.swing.common.ui.component.slider.SliderBuilder;
import is.codion.swing.common.ui.component.spinner.ItemSpinnerBuilder;
import is.codion.swing.common.ui.component.spinner.ListSpinnerBuilder;
import is.codion.swing.common.ui.component.spinner.NumberSpinnerBuilder;
import is.codion.swing.common.ui.component.text.MaskedTextFieldBuilder;
import is.codion.swing.common.ui.component.text.NumberField;
import is.codion.swing.common.ui.component.text.TemporalField;
import is.codion.swing.common.ui.component.text.TemporalInput;
import is.codion.swing.common.ui.component.text.TextAreaBuilder;
import is.codion.swing.common.ui.component.text.TextFieldBuilder;
import is.codion.swing.common.ui.component.text.TextInput;
import is.codion.swing.common.ui.component.value.ComponentValue;
import is.codion.swing.framework.model.SwingEntityEditor;
import is.codion.swing.framework.model.component.SwingEntityComboBoxModel;
import is.codion.swing.framework.ui.component.EntityComboBox;
import is.codion.swing.framework.ui.component.EntityComboBoxInput;
import is.codion.swing.framework.ui.component.EntityComponents;
import is.codion.swing.framework.ui.component.EntitySearchField;
import is.codion.swing.framework.ui.component.EntitySearchInput;

import org.jspecify.annotations.Nullable;

import javax.swing.ComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SpinnerListModel;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.temporal.Temporal;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static is.codion.common.utilities.Configuration.booleanValue;
import static is.codion.common.utilities.Configuration.integerValue;
import static is.codion.common.utilities.Text.nullOrEmpty;
import static is.codion.swing.framework.ui.component.EntityComponents.entityComponents;
import static java.util.Arrays.asList;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toList;

/**
 * Manages the components for a {@link SwingEntityEditor}
 */
public final class EditorComponents {

	/**
	 * Specifies the default number of text field columns, applying to text fields,
	 * search fields, text inputs and temporal inputs, masked text fields excluded,
	 * 0 disabling the default, the fields then sizing to their contents
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 12
	 * </ul>
	 * @see ComponentDefaults#textFieldColumns()
	 */
	public static final PropertyValue<Integer> TEXT_FIELD_COLUMNS =
					integerValue(EditorComponents.class.getName() + ".textFieldColumns", 12);

	/**
	 * Specifies whether every field gets a persist toggle by default, the {@link #persistToggle()} set of each
	 * instance, detail instances included, then containing every attribute it accepts when the instance is created,
	 * as by {@link PersistToggle#all()}, an attribute removed opting its field out.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 * @see #persistToggle()
	 */
	public static final PropertyValue<Boolean> PERSIST_TOGGLE =
					booleanValue(EditorComponents.class.getName() + ".persistToggle", false);

	private final Map<Attribute<?>, EditorComponent<?>> components = new HashMap<>();
	private final Map<Attribute<?>, ComponentValueBuilder<?, ?, ?>> componentBuilders = new HashMap<>();
	private final DetailEditorComponents detail = new DetailEditorComponents();
	private final DefaultPersistToggle persistToggle;

	private final ComponentDefaults defaults;
	private final ComponentFactory create;
	private final SwingEntityEditor editor;

	private EditorComponents(SwingEntityEditor editor) {
		this(editor, new ComponentDefaults(), null);
	}

	/**
	 * @param editor the editor
	 * @param defaults the component defaults
	 * @param linkForeignKey the foreign key linking a detail editor to its master, null for the master and non-foreign key links
	 */
	private EditorComponents(SwingEntityEditor editor, ComponentDefaults defaults, @Nullable ForeignKey linkForeignKey) {
		this.editor = requireNonNull(editor);
		this.defaults = defaults;
		this.create = new ComponentFactory(this);
		this.persistToggle = new DefaultPersistToggle(linkForeignKey);
		if (PERSIST_TOGGLE.getOrThrow()) {
			this.persistToggle.all();
		}
		this.editor.entity().addListener(this::clearUnfinished);
	}

	/**
	 * @return the underlying editor
	 */
	public SwingEntityEditor editor() {
		return editor;
	}

	/**
	 * @return the component defaults, shared with the detail {@link EditorComponents} instances
	 * @see #detail()
	 */
	public ComponentDefaults defaults() {
		return defaults;
	}

	/**
	 * @return the {@link ComponentFactory} instance
	 */
	public ComponentFactory create() {
		return create;
	}

	/**
	 * @param <T> the value type
	 * @param attribute the attribute
	 * @return the {@link EditorComponent} containing the component associated with the given attribute
	 */
	public <T> EditorComponent<T> component(Attribute<T> attribute) {
		ComponentValueBuilder<?, ?, ?> componentBuilder = componentBuilders.get(requireNonNull(attribute));
		if (componentBuilder != null) {
			componentBuilder.build();
		}

		return (EditorComponent<T>) components.computeIfAbsent(attribute, k -> new EditorComponent<>(editor.value(attribute)));
	}

	/**
	 * @return the {@link DetailEditorComponents} instance
	 * @see EntityEditor#detail()
	 */
	public DetailEditorComponents detail() {
		return detail;
	}

	/**
	 * Specifies the attributes which components have a persist toggle, letting the user choose whether their values
	 * persist when the editor is reset to its defaults, after an insert or on clear.
	 * <p>A pin following the caption of the component's label shows the state, dimmed while the value does not
	 * persist. Clicking the pin toggles it, as does the {@link EntityEditPanel.ControlKeys#PERSIST} key stroke while
	 * the component has the focus. A component without a label gets the key stroke alone.
	 * <p>The pin shows, and the toggle is enabled, only while the edit panel can insert, its editor being neither
	 * read-only nor insert disabled, a persisted value applying when a new entity is started.
	 * <p>The {@link EntityEditPanel} applies the persist toggles of its {@link EditorComponents}, and of their
	 * {@link #detail()} instances, when initialized, locking this set. The states the user changes are stored with
	 * the edit panel preferences.
	 * <p>{@link PersistToggle#all()} adds every attribute this set accepts, an attribute removed opting its field out,
	 * and those without a component being skipped on initialization. With {@link #PERSIST_TOGGLE} set, the set
	 * contains them when the instance is created. An attribute added otherwise must have a component.
	 * <p>Adding an attribute throws {@link IllegalArgumentException} in case it is not found in the underlying entity,
	 * is derived, or is a read-only column or a foreign key based on read-only columns, having no value for the user
	 * to set, or, for a detail instance, in case it is the foreign key linking the detail editor to its master.
	 * @return the {@link PersistToggle} specifying the attributes which components have a persist toggle
	 * @see EntityEditor.EditorValue#persist()
	 * @see EntityEditPanel#store(java.util.prefs.Preferences)
	 * @see EntityEditPanel#restore(java.util.prefs.Preferences)
	 */
	public PersistToggle persistToggle() {
		return persistToggle;
	}

	/**
	 * @param attribute the attribute
	 * @return true in case {@link PersistToggle#all()} put the attribute in the persist toggle set, rather than it
	 * being added explicitly
	 */
	boolean persistToggleAll(Attribute<?> attribute) {
		return persistToggle.addedByAll(attribute);
	}

	/**
	 * <p>Yields a slot-aware view of all components, one entry per (editor, attribute) pair.
	 * The master is emitted with {@code detailCaption == null}; each detail editor's components are
	 * emitted with {@code detailCaption} set to the link's caption.
	 * Multi-slot detail editors sharing the same attribute produce one entry per slot.
	 * <p>Recurses through nested detail editors. For nested levels the {@code detailCaption} is a
	 * dot-joined path of captions.
	 */
	Stream<ComponentEntry> entries() {
		return entries(null);
	}

	private Stream<ComponentEntry> entries(@Nullable String captionPrefix) {
		Stream<ComponentEntry> ownEntries = components.entrySet().stream()
						.filter(entry -> entry.getValue().present())
						.map(entry -> new ComponentEntry(this, captionPrefix, entry.getKey(), entry.getValue()));
		Stream<ComponentEntry> detailEntries = detail.components().stream()
						.flatMap(d -> d.components.entries(captionPrefix == null ? d.caption : captionPrefix + "." + d.caption));

		return Stream.concat(ownEntries, detailEntries);
	}

	@Nullable JComponent editorComponent(Attribute<?> attribute) {
		requireNonNull(attribute);
		EditorComponent<?> editorComponent = components.get(attribute);
		if (editorComponent != null && editorComponent.present()) {
			return editorComponent.get();
		}
		for (DetailComponents detailComponents : detail.components()) {
			JComponent component = detailComponents.components.editorComponent(attribute);
			if (component != null) {
				return component;
			}
		}

		return null;
	}

	/**
	 * @param editor the editor
	 * @return a new {@link EditorComponents} instance
	 */
	public static EditorComponents editorComponents(SwingEntityEditor editor) {
		return new EditorComponents(editor);
	}

	// those of the detail editors as well, which do not notify that their entity has changed when reset along with this one
	private void clearUnfinished() {
		components.values().forEach(EditorComponent::clearUnfinished);
		detail.components().forEach(detailComponents -> detailComponents.components.clearUnfinished());
	}

	private static boolean searchPending(JComponent component) {
		if (component instanceof EntitySearchInput) {
			return ((EntitySearchInput) component).searchField().pending().is();
		}

		return component instanceof EntitySearchField && ((EntitySearchField) component).pending().is();
	}

	/**
	 * Manages detail {@link EditorComponents}.
	 * @see EntityEditor#detail()
	 */
	public final class DetailEditorComponents {

		private final Map<LinkKey, DetailComponents> components = new LinkedHashMap<>();

		private DetailEditorComponents() {}

		/**
		 * @param foreignKey the foreign key
		 * @return a detail {@link EditorComponents} instance based on the given foreign key
		 * @throws IllegalStateException if no detail editor is registered for the foreign key, or if
		 * multiple detail editors are registered for it (use {@link #get(String)} with an
		 * explicit name in that case)
		 * @see EntityEditor#detail()
		 */
		public EditorComponents get(ForeignKey foreignKey) {
			SwingEntityEditor detailEditor = editor.detail().get(requireNonNull(foreignKey));
			String name = editor.detail().name(foreignKey);

			return components.computeIfAbsent(new LinkKey(foreignKey, name),
							k -> new DetailComponents(new EditorComponents(detailEditor, defaults, foreignKey),
											name, editor.detail().caption(foreignKey))).components;
		}

		/**
		 * @param name the detail editor name
		 * @return a detail {@link EditorComponents} instance based on the given name
		 * @throws IllegalStateException in case no detail editor has been set for the given name
		 * @see EntityEditor#detail()
		 */
		public EditorComponents get(String name) {
			SwingEntityEditor detailEditor = editor.detail().get(requireNonNull(name));
			ForeignKey foreignKey = editor.detail().foreignKey(name);

			return components.computeIfAbsent(new LinkKey(foreignKey, name),
							k -> new DetailComponents(new EditorComponents(detailEditor, defaults, foreignKey),
											name, editor.detail().caption(name))).components;
		}

		/**
		 * Removes the detail components associated with the given foreign key from this {@link EditorComponents} instance.
		 * @param foreignKey the foreign key
		 * @throws IllegalStateException if no detail components are associated with the given foreign key,
		 * or if multiple detail components are associated with it (use {@link #remove(String)} with an
		 * explicit name in that case)
		 * @see EntityEditor.DetailEditors#remove(ForeignKey)
		 */
		public void remove(ForeignKey foreignKey) {
			requireNonNull(foreignKey);
			List<LinkKey> matches = components.keySet().stream()
							.filter(key -> foreignKey.equals(key.foreignKey))
							.collect(toList());
			if (matches.isEmpty()) {
				throw new IllegalStateException("No detail components associated with foreign key " + foreignKey);
			}
			if (matches.size() > 1) {
				throw new IllegalStateException("Multiple detail components are associated with foreign key " +
								foreignKey + "; use remove(String) with one of: " + matches.stream()
								.map(key -> key.name)
								.collect(toList()));
			}
			components.remove(matches.get(0));
		}

		/**
		 * Removes the detail components associated with the given name from this {@link EditorComponents} instance.
		 * @param name the name
		 * @throws IllegalStateException in case no detail components are associated with the given name
		 * @see EntityEditor.DetailEditors#remove(String)
		 */
		public void remove(String name) {
			requireNonNull(name);
			components.remove(components.keySet().stream()
							.filter(key -> name.equals(key.name))
							.findFirst()
							.orElseThrow(() -> new IllegalStateException("No detail components associated with name " + name)));
		}

		Collection<DetailComponents> components() {
			return components.values();
		}
	}

	private static final class LinkKey {

		private final @Nullable ForeignKey foreignKey;
		private final String name;

		private LinkKey(@Nullable ForeignKey foreignKey, String name) {
			this.foreignKey = foreignKey;
			this.name = name;
		}

		@Override
		public boolean equals(Object object) {
			if (this == object) {
				return true;
			}
			if (!(object instanceof LinkKey)) {
				return false;
			}
			LinkKey key = (LinkKey) object;

			return Objects.equals(foreignKey, key.foreignKey) && name.equals(key.name);
		}

		@Override
		public int hashCode() {
			return Objects.hash(foreignKey, name);
		}

		@Override
		public String toString() {
			return foreignKey == null ? "name=" + name : "foreignKey=" + foreignKey + ", name=" + name;
		}
	}

	/**
	 * A detail registration: the link name and caption (taken from the link at registration time) and the
	 * {@link EditorComponents} that manages the detail editor's components. These are properties
	 * of the parent-child relationship, not of the child instance, so they live here rather than on
	 * {@link EditorComponents} itself.
	 */
	static final class DetailComponents {

		private final EditorComponents components;
		private final String name;
		private final String caption;

		private DetailComponents(EditorComponents components, String name, String caption) {
			this.components = components;
			this.name = name;
			this.caption = caption;
		}

		EditorComponents components() {
			return components;
		}

		/**
		 * @return the link name, unique among the detail editors of the master
		 */
		String name() {
			return name;
		}

		String caption() {
			return caption;
		}
	}

	/**
	 * A slot-aware view of a single (editor, attribute, component) entry.
	 */
	static final class ComponentEntry {

		private final EditorComponents source;
		private final @Nullable String detailCaption;
		private final Attribute<?> attribute;
		private final EditorComponent<?> component;

		private ComponentEntry(EditorComponents source, @Nullable String detailCaption,
													 Attribute<?> attribute, EditorComponent<?> component) {
			this.source = source;
			this.detailCaption = detailCaption;
			this.attribute = attribute;
			this.component = component;
		}

		EditorComponents source() {
			return source;
		}

		@Nullable String detailCaption() {
			return detailCaption;
		}

		Attribute<?> attribute() {
			return attribute;
		}

		EditorComponent<?> component() {
			return component;
		}
	}

	/**
	 * The attributes which components have a persist toggle, see {@link EditorComponents#persistToggle()}.
	 */
	public interface PersistToggle extends ValueSet<Attribute<?>> {

		/**
		 * Adds every attribute this set accepts, giving every field a persist toggle, an attribute removed then opting
		 * its field out, and those without a component being skipped on initialization, as {@link #PERSIST_TOGGLE}
		 * does when the instance is created. An attribute removed and added back must have a component.
		 */
		void all();
	}

	/**
	 * Defaults applied to a component builder when set, changing these
	 * has no effect on previously created components.
	 * A detail {@link EditorComponents} instance shares the defaults of its parent.
	 * @see EditorComponent#set(ComponentValueBuilder)
	 * @see EditorComponents#detail()
	 */
	public static final class ComponentDefaults {

		private final Value<Integer> textFieldColumns = Value.nonNull(TEXT_FIELD_COLUMNS.getOrThrow());
		private final State modifiedIndicator = State.state(true);
		private final State validIndicator = State.state(true);
		private final State warningIndicator = State.state(true);
		private final State transferFocusOnEnter = State.state(true);

		private ComponentDefaults() {}

		/**
		 * Applies to text fields, search fields, text inputs and temporal inputs,
		 * masked text fields excluded, since the mask determines the width.
		 * 0 disables the default, the fields then sizing to their contents.
		 * @return a {@link Value} controlling the default text field columns for created components
		 * @see EditorComponents#TEXT_FIELD_COLUMNS
		 */
		public Value<Integer> textFieldColumns() {
			return textFieldColumns;
		}

		/**
		 * @return a {@link State} controlling whether created components have a modified indicator
		 */
		public State modifiedIndicator() {
			return modifiedIndicator;
		}

		/**
		 * @return a {@link State} controlling whether created components have a valid indicator
		 */
		public State validIndicator() {
			return validIndicator;
		}

		/**
		 * @return a {@link State} controlling whether created components indicate a warning — the soft validation severity
		 * @see is.codion.framework.domain.entity.EntityValidator#warning
		 */
		public State warningIndicator() {
			return warningIndicator;
		}

		/**
		 * @return a {@link State} controlling whether created components transfer focus on enter
		 */
		public State transferFocusOnEnter() {
			return transferFocusOnEnter;
		}
	}

	public final class EditorComponent<T> {

		private final EditorValue<T> value;

		private @Nullable JComponent component;
		private @Nullable ComponentValue<? extends JComponent, T> componentValue;

		private EditorComponent(EditorValue<T> value) {
			this.value = value;
		}

		/**
		 * @return the component
		 * @throws IllegalStateException in case no component has been set
		 */
		public JComponent get() {
			if (component == null) {
				throw new IllegalStateException("Component has not been set for: " + value.attribute());
			}

			return component;
		}

		/**
		 * Note that when setting the component directly using this method, no value linking is performed.
		 * @param component the component
		 * @throws IllegalStateException in case the component has already been set
		 * @see EntityEditor#value(Attribute)
		 */
		public void set(JComponent component) {
			requireNonNull(component);
			if (componentBuilders.containsKey(value.attribute()) || this.component != null) {
				throw new IllegalStateException("Component has already been set for: " + value.attribute());
			}
			this.component = component;
		}

		/**
		 * Sets the component and links the value with the underlying editor value
		 * @param componentValue the component value
		 */
		public void set(ComponentValue<? extends JComponent, T> componentValue) {
			set(requireNonNull(componentValue).component());
			componentValue.link(value);
			this.componentValue = componentValue;
		}

		/**
		 * Associates the given component builder with this attribute, configuring it
		 * with standard defaults (caption, mnemonic, enabled state, focus transfer, tooltips,
		 * and valid/modified indicators) and linking it to the underlying editor value.
		 * <p>
		 * This method enables integration of custom or third-party components by extending
		 * {@link is.codion.swing.common.ui.component.builder.AbstractComponentValueBuilder}.
		 * @param componentBuilder the component builder providing the component for the attribute
		 * @param <C> the component type
		 * @param <B> the component builder type
		 * @return the component builder
		 * @throws IllegalStateException in case a component or a component builder has already been associated with the attribute
		 */
		public <C extends JComponent, B extends ComponentValueBuilder<C, T, B>> B set(B componentBuilder) {
			requireNonNull(componentBuilder);
			if (componentBuilders.containsKey(value.attribute()) || component != null) {
				throw new IllegalStateException("Component has already been set for attribute: " + value.attribute());
			}
			AttributeDefinition<T> attributeDefinition = editor.entities()
							.definition(value.attribute().entityType()).attributes().definition(value.attribute());
			componentBuilders.put(value.attribute(), componentBuilder
							.link(value)
							.name(value.attribute().toString())
							.toolTipText(toolTip(value, attributeDefinition))
							.label(label -> label
											.text(attributeDefinition.caption())
											.displayedMnemonic(attributeDefinition.mnemonic()))
							.transferFocusOnEnter(defaults.transferFocusOnEnter().is())
							.valid(defaults.validIndicator().is() ? value.valid() : null)
							.warned(defaults.warningIndicator().is() ? value.warned() : null)
							.modified(defaults.modifiedIndicator().is() ? value.modified() : null)
							.onBuild(this::setComponent));
			if (attributeDefinition.derived()) {
				componentBuilder.enabled(false);
			}
			columns(componentBuilder);

			return componentBuilder;
		}

		/**
		 * Replaces an already set component.
		 * Note that when replacing the component using this method, no value linking is performed.
		 * @param component the component
		 * @throws IllegalStateException in case no component has been previously set
		 * @see EntityEditor#value(Attribute)
		 */
		public void replace(JComponent component) {
			requireNonNull(component);
			if (this.component == null) {
				throw new IllegalStateException("No component has been set for: " + value.attribute());
			}
			this.component = component;
		}

		/**
		 * @return the component or an empty Optional in case none has been set
		 */
		public Optional<JComponent> optional() {
			return Optional.ofNullable(component);
		}

		/**
		 * @return the label associated with the component
		 * @throws IllegalStateException in case no component has been set or if no label is associated with it
		 * @see ComponentBuilder#label(String)
		 * @see ComponentBuilder#label(JLabel)
		 * @see ComponentBuilder#label(java.util.function.Consumer)
		 */
		public JLabel label() {
			JLabel label = (JLabel) get().getClientProperty(ComponentFactory.LABELED_BY);
			if (label == null) {
				throw new IllegalStateException("No label associated with component: " + value.attribute());
			}

			return label;
		}

		String caption() {
			JLabel label = (JLabel) get().getClientProperty(ComponentFactory.LABELED_BY);
			if (label != null && label.isShowing()) {
				return label.getText();
			}

			return editor.entities().definition(value.attribute().entityType())
							.attributes()
							.definition(value.attribute())
							.caption();
		}

		private boolean present() {
			return component != null;
		}

		/**
		 * Text which is no value yet, a date half typed for example, leaves the value null, and a search not performed
		 * leaves the entity selected, if any, so the component is not notified when the entity edited changes to one with
		 * the same value, and would go on showing it.
		 */
		private void clearUnfinished() {
			if (componentValue != null && (value.isNull() || searchPending(componentValue.component()))) {
				componentValue.set(value.get());
			}
		}

		/**
		 * Applies the default text field columns to the builders providing a columns setting,
		 * masked text fields excluded, since the mask determines the width.
		 * @param componentBuilder the component builder
		 * @see ComponentDefaults#textFieldColumns()
		 */
		private void columns(ComponentValueBuilder<?, ?, ?> componentBuilder) {
			int columns = defaults.textFieldColumns().getOrThrow();
			if (columns == 0) {
				return;
			}
			if (componentBuilder instanceof TextFieldBuilder<?, ?, ?>) {
				((TextFieldBuilder<?, ?, ?>) componentBuilder).columns(columns);
			}
			else if (componentBuilder instanceof EntitySearchField.Builder) {
				((EntitySearchField.Builder) componentBuilder).columns(columns);
			}
			else if (componentBuilder instanceof EntitySearchInput.Builder) {
				((EntitySearchInput.Builder) componentBuilder).columns(columns);
			}
			else if (componentBuilder instanceof TextInput.Builder) {
				((TextInput.Builder) componentBuilder).columns(columns);
			}
			else if (componentBuilder instanceof TemporalInput.Builder) {
				((TemporalInput.Builder<?>) componentBuilder).columns(columns);
			}
		}

		private static Observable<String> toolTip(EditorValue<?> value, AttributeDefinition<?> definition) {
			String description = definition.description().orElse(null);
			Observable<String> error = value.error();
			Observable<String> warning = value.warning();
			Value<String> toolTip = Value.nullable(toolTip(description, error.get(), warning.get()));
			error.addConsumer(message -> toolTip.set(toolTip(description, message, warning.get())));
			warning.addConsumer(message -> toolTip.set(toolTip(description, error.get(), message)));

			return toolTip.observable();
		}

		private static @Nullable String toolTip(@Nullable String description, @Nullable String error, @Nullable String warning) {
			List<String> lines = Stream.of(error, warning, description)
							.filter(line -> !nullOrEmpty(line))
							.collect(toList());
			if (lines.isEmpty()) {
				return null;
			}
			if (lines.size() == 1) {
				return lines.get(0);
			}

			return lines.stream()
							.map(EditorComponent::escape)
							.collect(joining("<br>", "<html>", "</html>"));
		}

		// & first, the others introducing it
		private static String escape(String line) {
			return line.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
		}

		private void setComponent(JComponent comp) {
			componentBuilders.remove(value.attribute());
			component = comp;
			componentValue = (ComponentValue<? extends JComponent, T>) comp.getClientProperty(ComponentValueBuilder.COMPONENT_VALUE);
		}
	}

	/**
	 * Creates {@link SwingEntityEditor} based components
	 */
	public static final class ComponentFactory {

		static final String LABELED_BY = "labeledBy";

		private final EntityComponents entityComponents;
		private final EditorComponents components;

		/**
		 * Instantiates a new {@link ComponentFactory}
		 * @param components the editor components
		 */
		ComponentFactory(EditorComponents components) {
			this.components = requireNonNull(components);
			this.entityComponents = entityComponents(components.editor().entityDefinition());
		}

		/**
		 * Creates a builder for text areas.
		 * @param attribute the attribute for which to build a text area
		 * @return a text area builder
		 */
		public TextAreaBuilder textArea(Attribute<String> attribute) {
			return components.component(attribute).set(entityComponents.textArea(attribute));
		}

		/**
		 * Creates a builder for text inputs.
		 * @param attribute the attribute for which to build a text input
		 * @return a text input builder
		 */
		public TextInput.Builder textInput(Attribute<String> attribute) {
			return components.component(attribute).set(entityComponents.textInput(attribute));
		}

		/**
		 * Creates a builder for temporal inputs.
		 * @param attribute the attribute for which to build a temporal input
		 * @param <T> the temporal type
		 * @return a temporal input builder
		 */
		public <T extends Temporal> TemporalInput.Builder<T> temporalInput(Attribute<T> attribute) {
			return components.component(attribute).set(entityComponents.temporalInput(attribute));
		}

		/**
		 * Creates a builder for text fields.
		 * @param attribute the attribute for which to build a text field
		 * @param <C> the text field type
		 * @param <T> the value type
		 * @param <B> the builder type
		 * @return a text field builder
		 */
		public <T, C extends JTextField, B extends TextFieldBuilder<C, T, B>> TextFieldBuilder<C, T, B> textField(Attribute<T> attribute) {
			return components.component(attribute).set((B) entityComponents.textField(attribute));
		}

		/**
		 * Creates a builder for temporal fields.
		 * @param attribute the attribute for which to build a temporal field
		 * @param <T> the temporal type
		 * @return an offset date time field builder
		 */
		public <T extends Temporal> TemporalField.Builder<T> temporalField(Attribute<T> attribute) {
			return components.component(attribute).set(entityComponents.temporalField(attribute));
		}

		/**
		 * Creates a builder for a slider
		 * @param attribute the attribute
		 * @return a slider builder
		 */
		public SliderBuilder slider(Attribute<Integer> attribute) {
			return components.component(attribute).set(entityComponents.slider(attribute));
		}

		/**
		 * Creates a builder for a spinner
		 * @param attribute the attribute
		 * @return a spinner builder
		 */
		public NumberSpinnerBuilder<Integer> integerSpinner(Attribute<Integer> attribute) {
			return components.component(attribute).set(entityComponents.integerSpinner(attribute));
		}

		/**
		 * Creates a builder for a spinner
		 * @param attribute the attribute
		 * @return a spinner builder
		 */
		public NumberSpinnerBuilder<Double> doubleSpinner(Attribute<Double> attribute) {
			return components.component(attribute).set(entityComponents.doubleSpinner(attribute));
		}

		/**
		 * Creates a builder for a list spinner
		 * @param attribute the attribute
		 * @param spinnerListModel the spinner model
		 * @param <T> the value type
		 * @return a spinner builder
		 */
		public <T> ListSpinnerBuilder<T> listSpinner(Attribute<T> attribute, SpinnerListModel spinnerListModel) {
			return components.component(attribute).set(entityComponents.listSpinner(attribute, spinnerListModel));
		}

		/**
		 * Creates a builder for a list spinner
		 * @param attribute the attribute
		 * @param <T> the value type
		 * @return a spinner builder
		 */
		public <T> ItemSpinnerBuilder<T> itemSpinner(Attribute<T> attribute) {
			return components.component(attribute).set(entityComponents.itemSpinner(attribute));
		}

		/**
		 * Creates a builder for integer fields.
		 * @param attribute the attribute for which to build a text field
		 * @return an integer field builder
		 */
		public NumberField.Builder<Integer> integerField(Attribute<Integer> attribute) {
			return components.component(attribute).set(entityComponents.integerField(attribute));
		}

		/**
		 * Creates a builder for long fields.
		 * @param attribute the attribute for which to build a text field
		 * @return a long field builder
		 */
		public NumberField.Builder<Long> longField(Attribute<Long> attribute) {
			return components.component(attribute).set(entityComponents.longField(attribute));
		}

		/**
		 * Creates a builder for big integer fields.
		 * @param attribute the attribute for which to build a text field
		 * @return a big integer field builder
		 */
		public NumberField.Builder<BigInteger> bigIntegerField(Attribute<BigInteger> attribute) {
			return components.component(attribute).set(entityComponents.bigIntegerField(attribute));
		}

		/**
		 * Creates a builder for double fields.
		 * @param attribute the attribute for which to build a text field
		 * @return a double field builder
		 */
		public NumberField.Builder<Double> doubleField(Attribute<Double> attribute) {
			return components.component(attribute).set(entityComponents.doubleField(attribute));
		}

		/**
		 * Creates a builder for big decimal fields.
		 * @param attribute the attribute for which to build a text field
		 * @return a big decimal field builder
		 */
		public NumberField.Builder<BigDecimal> bigDecimalField(Attribute<BigDecimal> attribute) {
			return components.component(attribute).set(entityComponents.bigDecimalField(attribute));
		}

		/**
		 * Creates a builder for formatted text fields.
		 * @param attribute the attribute for which to build a formatted text field
		 * @return a formatted text field builder
		 */
		public MaskedTextFieldBuilder maskedTextField(Attribute<String> attribute) {
			return components.component(attribute).set(entityComponents.maskedTextField(attribute));
		}

		/**
		 * Creates a builder for check boxes for non-nullable attributes.
		 * @param attribute the attribute for which to build a check-box
		 * @return a check-box builder
		 */
		public CheckBoxBuilder checkBox(Attribute<Boolean> attribute) {
			return components.component(attribute).set(entityComponents.checkBox(attribute));
		}

		/**
		 * Creates a builder for nullable check boxes.
		 * @param attribute the attribute for which to build a check-box
		 * @return a check-box builder
		 */
		public NullableCheckBoxBuilder nullableCheckBox(Attribute<Boolean> attribute) {
			return components.component(attribute).set(entityComponents.nullableCheckBox(attribute));
		}

		/**
		 * Creates a builder for boolean combo boxes.
		 * @param attribute the attribute for which to build boolean combo box
		 * @return a boolean combo box builder
		 */
		public ItemComboBoxBuilder<Boolean> booleanComboBox(Attribute<Boolean> attribute) {
			return components.component(attribute).set(entityComponents.booleanComboBox(attribute));
		}

		/**
		 * Creates a builder for combo boxes.
		 * @param attribute the attribute for which to build combo box
		 * @param comboBoxModel the combo box model
		 * @param <C> the component type
		 * @param <T> the value type
		 * @param <B> the builder type
		 * @return a combo box builder
		 */
		public <T, C extends JComboBox<T>, B extends ComboBoxBuilder<C, T, B>> ComboBoxBuilder<C, T, B> comboBox(Attribute<T> attribute, ComboBoxModel<T> comboBoxModel) {
			return components.component(attribute).set((B) entityComponents.comboBox(attribute, comboBoxModel));
		}

		/**
		 * Creates a builder for value item list combo boxes.
		 * @param attribute the attribute for which to build a value list combo box
		 * @param <T> the value type
		 * @return a value item list combo box builder
		 */
		public <T> ItemComboBoxBuilder<T> itemComboBox(Attribute<T> attribute) {
			return components.component(attribute).set(entityComponents.itemComboBox(attribute));
		}

		/**
		 * Creates a builder for labels.
		 * @param attribute the attribute for which to build a label
		 * @param <T> the value type
		 * @return a label builder
		 */
		public <T> LabelBuilder<T> label(Attribute<T> attribute) {
			return components.component(attribute).set(Components.label());
		}

		/**
		 * Creates a builder for a combo box, containing the values of the given column.
		 * @param column the column for which to build a combo box
		 * @param <C> the component type
		 * @param <T> the value type
		 * @param <B> the builder type
		 * @return a combo box builder
		 */
		public <T, C extends JComboBox<T>, B extends ComboBoxBuilder<C, T, B>> ComboBoxBuilder<C, T, B> comboBox(Column<T> column) {
			return components.component(column)
							.set((B) entityComponents.comboBox(column, components.editor().comboBoxModels().get(column)))
							.onSetVisible(ComponentFactory::refreshIfCleared);
		}

		/**
		 * Creates a builder for an enum based combo box.
		 * @param column the column for which to build a combo box
		 * @param <C> the component type
		 * @param <T> the value type
		 * @param <B> the builder type
		 * @return a combo box builder
		 */
		public <T extends Enum<T>, C extends JComboBox<T>, B extends ComboBoxBuilder<C, T, B>> ComboBoxBuilder<C, T, B> enumComboBox(Column<T> column) {
			return components.component(column).set((B) entityComponents.comboBox(column, SwingFilterComboBoxModel.builder()
											.items(asList(column.type().get().getEnumConstants()))
											.nullable(components.editor().entityDefinition().columns().definition(column).nullable())
											.build()))
							.onSetVisible(ComponentFactory::refreshIfCleared);
		}

		/**
		 * Creates a builder for foreign key combo boxes.
		 * @param foreignKey the foreign key for which to build a combo box
		 * @return a foreign key combo box builder
		 */
		public EntityComboBox.Builder comboBox(ForeignKey foreignKey) {
			SwingEntityComboBoxModel comboBoxModel = components.editor().comboBoxModels().get(foreignKey);

			return components.component(foreignKey).set(entityComponents.comboBox(foreignKey, comboBoxModel))
							.onSetVisible(ComponentFactory::refreshIfCleared);
		}

		/**
		 * Creates a builder for a foreign key combo box input.
		 * @param foreignKey the foreign key
		 * @return a foreign key combo box input builder
		 */
		public EntityComboBoxInput.Builder comboBoxInput(ForeignKey foreignKey) {
			SwingEntityComboBoxModel comboBoxModel = components.editor().comboBoxModels().get(foreignKey);

			return components.component(foreignKey).set(entityComponents.comboBoxInput(foreignKey, comboBoxModel))
							.onSetVisible(entityComboBoxPanel -> refreshIfCleared(entityComboBoxPanel.comboBox()));
		}

		/**
		 * Creates a builder for a foreign key combo box input with optional buttons for adding and editing items.
		 * @param foreignKey the foreign key
		 * @param editPanel supplies the edit panel to use for the add and/or edit buttons
		 * @return a foreign key combo box input builder
		 */
		public EntityComboBoxInput.Builder comboBoxInput(ForeignKey foreignKey,
																										 Supplier<EntityEditPanel> editPanel) {
			return comboBoxInput(foreignKey)
							.editPanel(editPanel);
		}

		/**
		 * Creates a builder for foreign key search fields.
		 * @param foreignKey the foreign key for which to build a search field
		 * @return a foreign key search field builder
		 */
		public EntitySearchField.Builder searchField(ForeignKey foreignKey) {
			return components.component(foreignKey).set(entityComponents.searchField(foreignKey,
							components.editor().searchModels().get(foreignKey)));
		}

		/**
		 * Creates a builder for a foreign key search input.
		 * @param foreignKey the foreign key
		 * @return a foreign key search input builder
		 */
		public EntitySearchInput.Builder searchInput(ForeignKey foreignKey) {
			return components.component(foreignKey).set(entityComponents.searchInput(foreignKey,
							components.editor().searchModels().get(foreignKey)));
		}

		/**
		 * Creates a builder for a foreign key search input with optional buttons for adding and editing items.
		 * @param foreignKey the foreign key
		 * @param editPanel the edit panel supplier to use for the add and/or edit buttons
		 * @return a foreign key search input builder
		 */
		public EntitySearchInput.Builder searchInput(ForeignKey foreignKey, Supplier<EntityEditPanel> editPanel) {
			return searchInput(foreignKey)
							.editPanel(editPanel);
		}

		/**
		 * Creates a builder for a read-only, non-focusable foreign key text field.
		 * @param foreignKey the foreign key for which to build a text field
		 * @param <B> the builder type
		 * @return a foreign key text field builder
		 */
		public <B extends TextFieldBuilder<JTextField, Entity, B>> TextFieldBuilder<JTextField, Entity, B> textField(ForeignKey foreignKey) {
			return components.component(foreignKey).set((B) entityComponents.textField(foreignKey));
		}

		/**
		 * Creates a list builder factory
		 * @param listModel the list model to base the list on
		 * @param <T> the value type
		 * @return a list builder factory
		 */
		public <T> FilterListBuilderFactory<T> list(SwingFilterListModel<T> listModel) {
			return new FilterListBuilderFactory<>(listModel);
		}

		/**
		 * Creates a panel containing a label and the component associated with the given attribute.
		 * The label text is the caption defined for {@code attribute}.
		 * The default layout of the resulting panel is with the label on top and inputComponent below.
		 * @param attribute the attribute from which definition to retrieve the label caption
		 * @return a panel containing a label and a component
		 * @throws IllegalArgumentException in case no component has been associated with the given attribute
		 */
		public InputPanelBuilder inputPanel(Attribute<?> attribute) {
			JComponent component = components.component(attribute).get();

			return Components.inputPanel()
							.label(label(attribute, component))
							.component(component);
		}

		/**
		 * Creates a form containing the components associated with a set of attributes, one label/input pair each,
		 * the label text being the caption defined for the attribute.
		 * @return an attribute based form builder
		 * @see Components#form()
		 */
		public AttributeFormBuilder form() {
			return new AttributeFormBuilder();
		}

		// The label the component was built with, otherwise a caption based one
		private JComponent label(Attribute<?> attribute, JComponent component) {
			JComponent label = (JComponent) component.getClientProperty(LABELED_BY);
			if (label != null) {
				return label;
			}
			AttributeDefinition<?> attributeDefinition = components.editor().entities()
							.definition(attribute.entityType()).attributes().definition(attribute);

			return Components.label(attributeDefinition.caption())
							.displayedMnemonic(attributeDefinition.mnemonic())
							.labelFor(component)
							.build();
		}

		/**
		 * A factory for list builders for list based attributes.
		 * @param <T> the value type
		 */
		public final class FilterListBuilderFactory<T> {

			private final FilterList.Builder.Factory<T> builderFactory;

			private FilterListBuilderFactory(SwingFilterListModel<T> listModel) {
				this.builderFactory = FilterList.builder().model(listModel);
			}

			/**
			 * A JList builder, where the value is represented by the list items.
			 * @param attribute the attribute
			 * @return a JList builder
			 */
			public FilterList.Builder.Items<T> items(Attribute<List<T>> attribute) {
				AttributeDefinition<List<T>> attributeDefinition = components.editor().entityDefinition().attributes().definition(attribute);

				return components.component(attribute).set(builderFactory.items()
								.toolTipText(attributeDefinition.description().orElse(null)));
			}

			/**
			 * A multi selection JList builder, where the value is represented by the selected items.
			 * @param attribute the attribute
			 * @return a JList builder
			 */
			public FilterList.Builder.SelectedItems<T> selectedItems(Attribute<List<T>> attribute) {
				AttributeDefinition<List<T>> attributeDefinition = components.editor().entityDefinition().attributes().definition(attribute);

				return components.component(attribute).set(builderFactory.selectedItems()
								.toolTipText(attributeDefinition.description().orElse(null)));
			}

			/**
			 * A single selection JList builder, where the value is represented by the selected item.
			 * @param attribute the attribute
			 * @return a JList builder
			 */
			public FilterList.Builder.SelectedItem<T> selectedItem(Attribute<T> attribute) {
				AttributeDefinition<T> attributeDefinition = components.editor().entityDefinition().attributes().definition(attribute);

				return components.component(attribute).set(builderFactory.selectedItem()
								.toolTipText(attributeDefinition.description().orElse(null)));
			}
		}

		/**
		 * An attribute based {@link FormBuilder} extension.
		 */
		public final class AttributeFormBuilder extends AbstractFormBuilder<AttributeFormBuilder> {

			private AttributeFormBuilder() {}

			/**
			 * Adds the components associated with the given attributes, one label/input pair each,
			 * the label text being the caption defined for the attribute.
			 * @param attributes the attributes which components to add
			 * @return this builder instance
			 * @throws IllegalStateException in case no component has been associated with one of the attributes
			 */
			public AttributeFormBuilder add(Attribute<?>... attributes) {
				for (Attribute<?> attribute : requireNonNull(attributes)) {
					JComponent component = components.component(attribute).get();
					add(ComponentFactory.this.label(attribute, component), component);
				}

				return this;
			}
		}

		private static void refreshIfCleared(JComboBox<?> comboBox) {
			ComboBoxModel<?> model = comboBox.getModel();
			if (model instanceof SwingFilterComboBoxModel) {
				SwingFilterComboBoxModel<?> comboBoxModel = (SwingFilterComboBoxModel<?>) model;
				if (comboBoxModel.items().cleared()) {
					comboBoxModel.items().refresh();
				}
			}
		}
	}

	private final class DefaultPersistToggle extends AbstractValueSet<Attribute<?>> implements PersistToggle {

		// The attributes all() added, those without a component skipped on initialization rather than throwing. One
		// leaving the set leaves this too, so that added back explicitly it must have a component.
		private final Set<Attribute<?>> addedByAll = new HashSet<>();
		private final @Nullable ForeignKey linkForeignKey;

		private DefaultPersistToggle(@Nullable ForeignKey linkForeignKey) {
			this.linkForeignKey = linkForeignKey;
			addValidator(attributes -> requireNonNull(attributes).forEach(this::validatePersistToggle));
			addConsumer(addedByAll::retainAll);
		}

		@Override
		public void all() {
			List<Attribute<?>> accepted = editor.entityDefinition().attributes().definitions().stream()
							.map(AttributeDefinition::attribute)
							.filter(this::accepts)
							.collect(toList());
			addAll(accepted);
			addedByAll.addAll(accepted);
		}

		private boolean addedByAll(Attribute<?> attribute) {
			return addedByAll.contains(attribute);
		}

		// One of the entity's own attributes, which the validator accepts
		private boolean accepts(Attribute<?> attribute) {
			EntityDefinition entityDefinition = editor.entityDefinition();
			AttributeDefinition<?> attributeDefinition = entityDefinition.attributes().definition(attribute);

			return !attributeDefinition.derived() && !readOnly(attributeDefinition, entityDefinition) && !attribute.equals(linkForeignKey);
		}

		private void validatePersistToggle(Attribute<?> attribute) {
			EntityDefinition entityDefinition = editor.entityDefinition();
			AttributeDefinition<?> attributeDefinition = entityDefinition.attributes().definition(attribute);
			if (attributeDefinition.derived() || readOnly(attributeDefinition, entityDefinition)) {
				throw new IllegalArgumentException("A persist toggle requires a value the user can set: " + attribute);
			}
			if (attribute.equals(linkForeignKey)) {
				throw new IllegalArgumentException("The foreign key linking a detail editor to its master can not have a persist toggle: " + attribute);
			}
		}
	}

	private static boolean readOnly(AttributeDefinition<?> attributeDefinition, EntityDefinition entityDefinition) {
		if (attributeDefinition.attribute() instanceof ForeignKey) {
			return ((ForeignKey) attributeDefinition.attribute()).references().stream()
							.allMatch(reference -> entityDefinition.columns().definition(reference.column()).readOnly());
		}

		return attributeDefinition instanceof ColumnDefinition<?> && ((ColumnDefinition<?>) attributeDefinition).readOnly();
	}
}
