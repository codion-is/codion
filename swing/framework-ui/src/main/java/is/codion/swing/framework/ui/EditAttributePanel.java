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
package is.codion.swing.framework.ui;

import is.codion.common.i18n.Messages;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.resource.MessageBundle;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityValidator;
import is.codion.framework.domain.entity.EntityValidator.Operation;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.exception.AttributeValidationException;
import is.codion.framework.domain.entity.exception.EntityValidationException;
import is.codion.framework.domain.entity.exception.UncheckedEntityValidationException;
import is.codion.framework.model.EntityEditor.EditorTask;
import is.codion.framework.model.EntityEditor.EditorTask.Result;
import is.codion.swing.common.ui.ancestor.Ancestor;
import is.codion.swing.common.ui.component.panel.BorderLayoutPanelBuilder;
import is.codion.swing.common.ui.component.value.ComponentValue;
import is.codion.swing.common.ui.control.Control;
import is.codion.swing.common.ui.dialog.Dialogs;
import is.codion.swing.framework.model.SwingEntityEditor;
import is.codion.swing.framework.ui.EntityEditPanel.Confirmer;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextField;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ExecutionException;

import static is.codion.common.model.worker.Worker.worker;
import static is.codion.common.utilities.resource.MessageBundle.messageBundle;
import static is.codion.swing.common.ui.border.Borders.emptyBorder;
import static is.codion.swing.common.ui.component.Components.borderLayoutPanel;
import static is.codion.swing.common.ui.component.Components.label;
import static is.codion.swing.common.ui.layout.Layouts.GAP;
import static is.codion.swing.common.ui.layout.Layouts.borderLayout;
import static java.awt.BorderLayout.CENTER;
import static java.util.ResourceBundle.getBundle;
import static java.util.stream.Collectors.toList;
import static javax.swing.BorderFactory.createEmptyBorder;
import static javax.swing.JOptionPane.showMessageDialog;

final class EditAttributePanel<T> extends JPanel {

	private static final Logger LOG = LoggerFactory.getLogger(EditAttributePanel.class);

	private static final MessageBundle EDIT_PANEL_MESSAGES =
					messageBundle(EntityEditPanel.class, getBundle(EntityEditPanel.class.getName()));

	private final ComponentValue<? extends JComponent, T> componentValue;
	private final SwingEntityEditor editor;
	private final Collection<Entity> entities;
	private final Attribute<T> attribute;
	private final State valid = State.state(true);
	private final State modified = State.state();
	private final Value<String> message = Value.nonNull("");
	private final State updating = State.state();
	private final JPanel componentPanel;
	private final JProgressBar progressBar;
	private final @Nullable Confirmer confirmer;

	EditAttributePanel(SwingEntityEditor editor, Collection<Entity> entities, Attribute<T> attribute,
										 ComponentValue<?, T> componentValue, @Nullable String caption, @Nullable Confirmer confirmer) {
		setLayout(borderLayout());
		setBorder(createEmptyBorder(GAP.getOrThrow(), GAP.getOrThrow(), 0, GAP.getOrThrow()));
		this.editor = editor;
		this.attribute = attribute;
		this.entities = entities;
		this.componentValue = componentValue;
		this.confirmer = confirmer;
		this.componentPanel = createComponentPanel(caption);
		this.progressBar = createProgressBar();
		configureComponent(componentValue);
		updateStates();
		add(componentPanel, CENTER);
	}

	Control update() {
		return Control.builder()
						.command(this::performUpdate)
						.caption(Messages.ok())
						.enabled(State.and(modified, valid, updating.not()))
						.build();
	}

	Control cancel() {
		return Control.builder()
						.command(this::closeDialog)
						.caption(Messages.cancel())
						.enabled(updating.not())
						.build();
	}

	void performUpdate() {
		Collection<Entity> toUpdate = entities.stream()
						.map(Entity::copy)
						.map(Entity.Copy::mutable)
						.collect(toList());
		T value = componentValue.get();
		toUpdate.forEach(entity -> editor.value(attribute).set(entity, value));
		List<Entity> modified = toUpdate.stream()
						.filter(Entity::modified)
						.collect(toList());
		//confirmed before the task is created, which notifies the before-update consumers
		if (confirmer != null && !confirmer.confirm(modified.stream()
						.map(Entity::immutable)
						.collect(toList()), this)) {
			return;
		}
		EditorTask<Collection<Entity>> task;
		try {
			//the task is created before the updating state is armed, tasks().update() validates and
			//notifies the before-update consumers synchronously, before any worker exists. Both controls
			//of this modal dialog are disabled while updating, so a throw with the state armed would
			//leave no way of closing it
			task = editor.tasks().update(modified);
		}
		catch (EntityValidationException e) {
			handleValidationException(e);

			return;
		}
		updating.set(true);
		worker()
						.task(task::perform)
						.onStarted(this::showProgress)
						.onResult(this::onResult)
						.onException(this::onException)
						.execute();
	}

	private void onResult(Result<Collection<Entity>> result) {
		try {
			result.handle();
		}
		finally {
			//handle() notifies the persist event consumers, one of which throwing
			//would otherwise leave this dialog behind, its controls disabled
			closeDialog();
		}
	}

	/**
	 * Called on each edit of the component value, so it copies the selected entities and validates each one
	 * per keystroke. The validation is entity scoped, a validator may compare the edited attribute against
	 * the entity's other values, so a single representative would not do. Worth knowing when editing thousands.
	 */
	private void updateStates() {
		EntityValidator validator = editor.validator().getOrThrow();
		Collection<Entity> toUpdate = entities.stream()
						.map(Entity::copy)
						.map(Entity.Copy::mutable)
						.collect(toList());
		T value = componentValue.get();
		toUpdate.forEach(entity -> editor.value(attribute).set(entity, value));
		modified.set(toUpdate.stream().anyMatch(Entity::modified));
		try {
			componentValue.validate(value);
			for (Entity entity : toUpdate) {
				validator.validate(entity, attribute, Operation.UPDATE);
			}
			valid.set(true);
			message.clear();
		}
		catch (AttributeValidationException | IllegalArgumentException e) {
			valid.set(false);
			message.set(e.getMessage());
		}
	}

	private void onException(Exception exception) {
		updating.set(false);
		hideProgress();
		if (exception instanceof EntityValidationException) {
			handleValidationException((EntityValidationException) exception);
		}
		else if (exception instanceof UncheckedEntityValidationException) {
			handleValidationException(((UncheckedEntityValidationException) exception).getCause());
		}
		else if (exception instanceof ExecutionException) {
			Throwable cause = exception.getCause();
			LOG.error(cause.getMessage(), cause);
			if (cause instanceof Exception) {
				handleException((Exception) cause);
			}
			else {
				handleException(new RuntimeException(cause));
			}
		}
		else {
			handleException(exception);
		}
	}

	private void handleValidationException(EntityValidationException exception) {
		showMessageDialog(this, exception.getMessage(), Messages.error(), JOptionPane.ERROR_MESSAGE);
	}

	private void handleException(Exception exception) {
		Dialogs.exception()
						.owner(Ancestor.window().of(this).get())
						.show(exception);
	}

	private JPanel createComponentPanel(@Nullable String caption) {
		BorderLayoutPanelBuilder inputPanelBuilder = borderLayoutPanel();
		if (caption != null) {
			inputPanelBuilder.north(label(caption));
		}
		return inputPanelBuilder
						.center(componentValue.component())
						.border(emptyBorder())
						.build();
	}

	private static JProgressBar createProgressBar() {
		JProgressBar progressBar = new JProgressBar();
		progressBar.setIndeterminate(true);
		progressBar.setStringPainted(true);
		progressBar.setString(EDIT_PANEL_MESSAGES.getString("updating"));

		return progressBar;
	}

	private void configureComponent(ComponentValue<?, T> componentValue) {
		componentValue.addListener(this::updateStates);
		if (componentValue.component() instanceof JTextField) {
			((JTextField) componentValue.component()).selectAll();
		}
		message.addConsumer(componentValue.component()::setToolTipText);
	}

	private void closeDialog() {
		Ancestor.window().of(this).dispose();
	}

	private void showProgress() {
		remove(componentPanel);
		add(progressBar, CENTER);
		revalidate();
		repaint();
	}

	private void hideProgress() {
		remove(progressBar);
		add(componentPanel, CENTER);
		revalidate();
		repaint();
	}
}
