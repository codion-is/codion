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

import is.codion.common.i18n.Messages;
import is.codion.common.model.worker.Worker;
import is.codion.common.model.worker.Worker.Progress;
import is.codion.common.model.worker.Worker.ProgressResultTask;
import is.codion.common.model.worker.Worker.ProgressTask;
import is.codion.common.model.worker.Worker.ResultTask;
import is.codion.common.model.worker.Worker.Task;
import is.codion.common.reactive.state.State;
import is.codion.swing.common.model.action.DelayedAction;
import is.codion.swing.common.ui.control.Control;

import org.jspecify.annotations.Nullable;

import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.RootPaneContainer;
import javax.swing.border.Border;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static is.codion.common.model.worker.Worker.worker;
import static is.codion.swing.common.model.action.DelayedAction.delayedAction;
import static java.lang.System.currentTimeMillis;
import static java.util.Collections.singleton;
import static java.util.Objects.requireNonNull;
import static javax.swing.JOptionPane.INFORMATION_MESSAGE;
import static javax.swing.JOptionPane.showMessageDialog;

final class DefaultProgressWorkerDialogBuilder<T extends @Nullable Object, V> extends AbstractDialogBuilder<ProgressWorkerDialogBuilder<T, V>>
				implements ProgressWorkerDialogBuilder<T, V> {

	static final ProgressWorkerDialogBuilder.BuilderFactory BUILDER_FACTORY = new DefaultBuilderFactory();

	private final Worker worker = worker();
	// Applied to new builders each time the task is executed
	private final Supplier<Worker.Builder<T, V>> workerBuilder;
	private final List<Consumer<Worker.Builder<T, V>>> workerOptions = new ArrayList<>();
	private final List<Consumer<ProgressDialog.Builder>> dialogOptions = new ArrayList<>();

	private final Consumer<Exception> displayExceptionInDialog = new DisplayExceptionInDialog();
	private final List<Consumer<Exception>> onException = new ArrayList<>(singleton(displayExceptionInDialog));
	private int showDelay = SHOW_DELAY.getOrThrow();
	private int hideDelay = HIDE_DELAY.getOrThrow();
	private boolean cancellable = false;

	DefaultProgressWorkerDialogBuilder(Task task) {
		this.workerBuilder = () -> (Worker.Builder<T, V>) worker.task(task);
	}

	DefaultProgressWorkerDialogBuilder(ResultTask<T> task) {
		this.workerBuilder = () -> (Worker.Builder<T, V>) worker.task(task);
	}

	// a progress task starts determinate, at the default maximum, until it sets its own
	DefaultProgressWorkerDialogBuilder(ProgressTask<V> task) {
		this.workerBuilder = () -> (Worker.Builder<T, V>) worker.task(task);
		this.dialogOptions.add(builder -> builder.maximum(Progress.DEFAULT_MAXIMUM));
	}

	DefaultProgressWorkerDialogBuilder(ProgressResultTask<T, V> task) {
		this.workerBuilder = () -> worker.task(task);
		this.dialogOptions.add(builder -> builder.maximum(Progress.DEFAULT_MAXIMUM));
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> stringPainted(boolean stringPainted) {
		dialogOptions.add(builder -> builder.stringPainted(stringPainted));
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> cancellable(boolean cancellable) {
		this.cancellable = cancellable;
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> interruptible(boolean interruptible) {
		workerOptions.add(builder -> builder.interruptible(interruptible));
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> border(@Nullable Border border) {
		dialogOptions.add(builder -> builder.border(border));
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> northComponent(@Nullable JComponent northComponent) {
		dialogOptions.add(builder -> builder.northComponent(northComponent));
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> westComponent(@Nullable JComponent westComponent) {
		dialogOptions.add(builder -> builder.westComponent(westComponent));
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> eastComponent(@Nullable JComponent eastComponent) {
		dialogOptions.add(builder -> builder.eastComponent(eastComponent));
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> control(Supplier<? extends Control> control) {
		return control(requireNonNull(control).get());
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> control(Control control) {
		requireNonNull(control);
		dialogOptions.add(builder -> builder.control(control));
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> progressBarSize(@Nullable Dimension progressBarSize) {
		dialogOptions.add(builder -> builder.progressBarSize(progressBarSize));
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> delay(int show, int hide) {
		if (show < 0) {
			throw new IllegalArgumentException("show delay must be non-negative");
		}
		if (hide < 0) {
			throw new IllegalArgumentException("hide delay must be non-negative");
		}
		this.showDelay = show;
		this.hideDelay = hide;
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> onWorking(Consumer<Boolean> onWorking) {
		requireNonNull(onWorking);
		workerOptions.add(builder -> builder.onWorking(onWorking));
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> onPublish(Consumer<List<V>> onPublish) {
		requireNonNull(onPublish);
		workerOptions.add(builder -> builder.onPublish(onPublish));
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> onSuccess(Runnable onSuccess) {
		requireNonNull(onSuccess);
		workerOptions.add(builder -> builder.onSuccess(onSuccess));
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> onResult(Consumer<? super T> onResult) {
		requireNonNull(onResult);
		workerOptions.add(builder -> builder.onResult(onResult));
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> onSuccess(String title, String message) {
		requireNonNull(title);
		requireNonNull(message);
		return onSuccess(() -> showMessageDialog(owner, message, title, INFORMATION_MESSAGE));
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> onException(Consumer<Exception> onException) {
		this.onException.add(requireNonNull(onException));
		// Make sure the default exception handler is removed, whenever a custom one is specified
		this.onException.remove(displayExceptionInDialog);
		return this;
	}

	@Override
	public ProgressWorkerDialogBuilder<T, V> onException(String exceptionTitle) {
		return onException(new DisplayExceptionInDialog(requireNonNull(exceptionTitle)));
	}

	@Override
	public Worker execute() {
		// the cancel enabled while the task's progress is cancellable
		State cancelEnabled = State.state(true);
		ProgressDialog progressDialog = progressDialog(cancelEnabled);
		DisplayDialog dialog = new DisplayDialog(progressDialog, owner == null ? null : new InputBlocker(owner));

		Worker.Builder<T, V> builder = workerBuilder.get();
		workerOptions.forEach(option -> option.accept(builder));
		onException.forEach(builder::onException);
		builder.onStarted(dialog::show)
						.onProgress(progress -> {
							display(progress, progressDialog);
							cancelEnabled.set(progress.cancellable());
						})
						.onDone(dialog::hide)
						.execute();
		// before the task starts, which it does behind any input queued already
		dialog.block();

		return worker;
	}

	private ProgressDialog progressDialog(State cancelEnabled) {
		ProgressDialog.Builder builder = configure(new ProgressDialog.DefaultBuilder());
		dialogOptions.forEach(option -> option.accept(builder));
		if (cancellable) {
			builder.control(Control.builder()
							.command(worker::cancel)
							.caption(Messages.cancel())
							.mnemonic(Messages.cancelMnemonic())
							.enabled(cancelEnabled));
		}

		return builder.build();
	}

	/**
	 * Shows the dialog once {@link #SHOW_DELAY} has passed, so a task that finishes before then never
	 * shows one, and keeps it up for {@link #HIDE_DELAY} once it has, so one that appears does not
	 * flash past. Both run on the dispatch thread, {@link Worker} calling this from
	 * {@code onStarted} and {@code onDone}.
	 * <p>A dialog with an owner, being modal, blocks input from the start, see {@link InputBlocker}.
	 */
	private final class DisplayDialog {

		private final ProgressDialog progressDialog;
		private final @Nullable InputBlocker inputBlocker;

		private @Nullable DelayedAction show;
		private long shownAt;//when the dialog went up, zero until it does, which is what tells hide() it never did

		private DisplayDialog(ProgressDialog progressDialog, @Nullable InputBlocker inputBlocker) {
			this.progressDialog = progressDialog;
			this.inputBlocker = inputBlocker;
		}

		private void block() {
			if (inputBlocker != null) {
				inputBlocker.block();
			}
		}

		private void show() {
			show = delayedAction(() -> {
				//the modality takes over, setVisible() blocking the windows before any further event is dispatched
				unblock();
				//before, a modal dialog only returning from setVisible() once hidden
				shownAt = currentTimeMillis();
				progressDialog.setVisible(true);
			}, showDelay);
		}

		private void hide() {
			cancel();
			//onDone, called before onResult and onException, so a dialog they show receives input
			unblock();
			//measured from when it went up rather than from when it was asked for, so the dialog is shown the full hideDelay
			long remaining = shownAt == 0 ? 0 : hideDelay - (currentTimeMillis() - shownAt);
			delayedAction(() -> {
				progressDialog.setVisible(false);
				progressDialog.dispose();
			}, (int) Math.max(0, remaining));
		}

		private void cancel() {
			if (show != null) {
				show.cancel();
				show = null;
			}
		}

		private void unblock() {
			if (inputBlocker != null) {
				inputBlocker.unblock();
			}
		}
	}

	/**
	 * Blocks input from when the task is executed until its dialog shows, the modality of the dialog then taking over, or
	 * until the task finishes, so that a modal dialog is modal from the start, the delay governing only when it shows.
	 * Input before then would otherwise reach the owner, a key typed into a form whose content the task then replaces,
	 * or a click moving it on to another row. Keys are discarded application wide, as the modality of the dialog does.
	 * The mouse is blocked within the owner and every other window showing, a modal dialog in front of the owner for
	 * example, by a transparent component covering its layered pane, menu bar included, a component of its own rather
	 * than the glass pane, which two blockers overlapping would restore out of order.
	 */
	static final class InputBlocker implements KeyEventDispatcher {

		private static final Integer BLOCKING_LAYER = JLayeredPane.DRAG_LAYER + 1;

		private final Window owner;
		private final Collection<JComponent> mouseBlockers = new ArrayList<>(1);

		private boolean blocking = false;

		InputBlocker(Window owner) {
			this.owner = owner;
		}

		void block() {
			if (!blocking) {
				blocking = true;
				KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(this);
				blockMouse(owner);
				for (Window window : Window.getWindows()) {
					if (window != owner && window.isShowing()) {
						blockMouse(window);
					}
				}
			}
		}

		void unblock() {
			if (blocking) {
				blocking = false;
				KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(this);
				for (JComponent mouseBlocker : mouseBlockers) {
					Container parent = mouseBlocker.getParent();
					if (parent != null) {
						parent.remove(mouseBlocker);
					}
				}
				mouseBlockers.clear();
			}
		}

		private void blockMouse(Window window) {
			if (window instanceof RootPaneContainer) {
				JLayeredPane layeredPane = ((RootPaneContainer) window).getLayeredPane();
				JComponent mouseBlocker = new MouseBlocker();
				mouseBlocker.setBounds(0, 0, layeredPane.getWidth(), layeredPane.getHeight());
				layeredPane.add(mouseBlocker, BLOCKING_LAYER);
				mouseBlockers.add(mouseBlocker);
			}
		}

		boolean blocking() {
			return blocking;
		}

		@Override
		public boolean dispatchKeyEvent(KeyEvent event) {
			//discarded
			return true;
		}

		/**
		 * Receives the mouse events within its bounds, having listeners, and does nothing with them
		 */
		private static final class MouseBlocker extends JComponent {

			private MouseBlocker() {
				MouseAdapter discard = new MouseAdapter() {};
				addMouseListener(discard);
				addMouseMotionListener(discard);
				addMouseWheelListener(discard);
			}
		}
	}

	private static class DefaultBuilderFactory implements BuilderFactory {

		@Override
		public ProgressWorkerDialogBuilder<?, ?> task(Task task) {
			return new DefaultProgressWorkerDialogBuilder<>(requireNonNull(task));
		}

		@Override
		public <T extends @Nullable Object> ProgressWorkerDialogBuilder<T, ?> task(ResultTask<T> task) {
			return new DefaultProgressWorkerDialogBuilder<>(requireNonNull(task));
		}

		@Override
		public <V> ProgressWorkerDialogBuilder<?, V> task(ProgressTask<V> task) {
			return new DefaultProgressWorkerDialogBuilder<>(requireNonNull(task));
		}

		@Override
		public <T extends @Nullable Object, V> ProgressWorkerDialogBuilder<T, V> task(ProgressResultTask<T, V> task) {
			return new DefaultProgressWorkerDialogBuilder<>(requireNonNull(task));
		}
	}

	private static void display(Progress progress, ProgressDialog progressDialog) {
		progressDialog.setMaximum(progress.maximum());
		progressDialog.setProgress(progress.value());
		progressDialog.setMessage(progress.message().orElse(null));
	}

	private class DisplayExceptionInDialog implements Consumer<Exception> {

		private final String dialogTitle;

		private DisplayExceptionInDialog() {
			this(Messages.error());
		}

		private DisplayExceptionInDialog(String dialogTitle) {
			this.dialogTitle = dialogTitle;
		}

		@Override
		public void accept(Exception exception) {
			new DefaultExceptionDialogBuilder()
							.owner(owner)
							.title(dialogTitle)
							.show(exception);
		}
	}
}
