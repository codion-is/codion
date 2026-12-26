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

import is.codion.common.model.worker.ProgressWorker;
import is.codion.common.model.worker.ProgressWorker.ProgressResultTask;
import is.codion.common.model.worker.ProgressWorker.ProgressResultTaskHandler;
import is.codion.common.model.worker.ProgressWorker.ProgressTask;
import is.codion.common.model.worker.ProgressWorker.ProgressTaskHandler;
import is.codion.common.model.worker.ProgressWorker.ResultTask;
import is.codion.common.model.worker.ProgressWorker.ResultTaskHandler;
import is.codion.common.model.worker.ProgressWorker.Task;
import is.codion.common.model.worker.ProgressWorker.TaskHandler;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.swing.common.ui.control.Control;

import org.jspecify.annotations.Nullable;

import javax.swing.JComponent;
import javax.swing.border.Border;
import java.awt.Dimension;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static is.codion.common.utilities.Configuration.integerValue;

/**
 * A builder for a {@link ProgressWorker} implementation which displays a progress bar in a modal dialog
 * while background work is being performed.
 * The progress bar is indeterminate for a task without progress, and follows a progress task's
 * {@link ProgressWorker.Progress}: determinate from 0 to its maximum, indeterminate while its maximum is 0,
 * its message on the bar where {@link #stringPainted(boolean) painted}.
 * <p>
 * By default, the progress dialog uses a delayed show/hide mechanism to prevent flickering
 * for fast operations:
 * <ul>
 * <li>The dialog is only shown if the operation takes longer than {@link ProgressWorkerDialogBuilder#SHOW_DELAY} milliseconds (default: 350ms)
 * <li>If shown, the dialog remains visible for at least {@link ProgressWorkerDialogBuilder#HIDE_DELAY} milliseconds (default: 350ms)
 * </ul>
 * <p>A dialog with an {@link #owner(java.awt.Window) owner} is modal, and blocks input from when the operation
 * starts, before it shows: keys application wide, as its modality does, and the mouse within the owner.
 * These delays can be customized via {@link #delay(int, int)} or the system properties.
 * @param <T> the type of result this {@link ProgressWorker} produces.
 * @param <V> the type of intermediate result this {@link ProgressWorker} produces.
 * @see ProgressResultTask#execute(ProgressWorker.ProgressReporter) to indicate work progress
 * @see #delay(int, int)
 */
public interface ProgressWorkerDialogBuilder<T extends @Nullable Object, V> extends DialogBuilder<ProgressWorkerDialogBuilder<T, V>> {

	/**
	 * Specifies the delay in milliseconds before showing a progress dialog.
	 * Progress dialogs are only shown if the operation takes longer than this delay,
	 * preventing dialog flicker for fast operations.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 350
	 * </ul>
	 * @see #HIDE_DELAY
	 */
	PropertyValue<Integer> SHOW_DELAY =
					integerValue(ProgressWorkerDialogBuilder.class.getName() + ".showDelay", 350);

	/**
	 * Specifies the minimum duration in milliseconds that a progress dialog should remain visible.
	 * If a progress dialog is shown, it will remain visible for at least this duration
	 * even if the operation completes faster, preventing dialog flicker.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 350
	 * </ul>
	 * @see #SHOW_DELAY
	 */
	PropertyValue<Integer> HIDE_DELAY =
					integerValue(ProgressWorkerDialogBuilder.class.getName() + ".hideDelay", 350);

	/**
	 * <p>Provides builders for a given task type.
	 * <p>If the task also implements the corresponding handler interface, its handler methods
	 * are automatically wired first. Additional handlers can then be added via the returned builder,
	 * and are called after the handler interface methods, in the order they were added.
	 * @see ProgressWorker.Handler
	 */
	interface BuilderFactory {

		/**
		 * @param task the task to run, if it implements {@link TaskHandler} its handler methods are wired automatically
		 * @return a new indeterminate {@link ProgressWorkerDialogBuilder} instance
		 */
		ProgressWorkerDialogBuilder<?, ?> task(Task task);

		/**
		 * @param task the task to run, if it implements {@link ResultTaskHandler} its handler methods are wired automatically
		 * @param <T> the worker result type
		 * @return a new indeterminate {@link ProgressWorkerDialogBuilder} instance
		 */
		<T extends @Nullable Object> ProgressWorkerDialogBuilder<T, ?> task(ResultTask<T> task);

		/**
		 * @param task the task to run, if it implements {@link ProgressTaskHandler} its handler methods are wired automatically
		 * @param <V> the worker intermediate result type
		 * @return a new {@link ProgressWorkerDialogBuilder} instance, its progress bar determinate at
		 * {@link ProgressWorker#DEFAULT_MAXIMUM} until the task sets its own maximum
		 */
		<V> ProgressWorkerDialogBuilder<?, V> task(ProgressTask<V> task);

		/**
		 * @param task the task to run, if it implements {@link ProgressResultTaskHandler} its handler methods are wired automatically
		 * @param <T> the worker result type
		 * @param <V> the worker intermediate result type
		 * @return a new {@link ProgressWorkerDialogBuilder} instance, its progress bar determinate at
		 * {@link ProgressWorker#DEFAULT_MAXIMUM} until the task sets its own maximum
		 */
		<T extends @Nullable Object, V> ProgressWorkerDialogBuilder<T, V> task(ProgressResultTask<T, V> task);
	}

	/**
	 * @param stringPainted the string painted status of the progress bar
	 * @return this Builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> stringPainted(boolean stringPainted);

	/**
	 * Offers a cancel, a button cancelling the worker, enabled while the task's progress is cancellable, see
	 * {@link ProgressWorker.ProgressReporter#cancellable(boolean)}. The task notices it by
	 * {@link ProgressWorker.ProgressReporter#cancelled()}, or by its thread being interrupted, see
	 * {@link #interruptible(boolean)}.
	 * @param cancellable true if the dialog offers a cancel, false by default
	 * @return this Builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> cancellable(boolean cancellable);

	/**
	 * Whether a cancel interrupts the task's thread, for a task blocked waiting, on a network say, to notice it at once.
	 * Not for a task whose database connection an interrupt harms, nor for one in a transaction on an HTTP connection,
	 * which can not roll it back once interrupted, see {@link ProgressWorker.Builder#interruptible(boolean)}.
	 * @param interruptible true if a cancel interrupts the task's thread, false by default
	 * @return this Builder instance
	 * @see #cancellable(boolean)
	 */
	ProgressWorkerDialogBuilder<T, V> interruptible(boolean interruptible);

	/**
	 * @param border the border to add around the progress bar
	 * @return this Builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> border(@Nullable Border border);

	/**
	 * @param northComponent if specified this component will be added to the BorderLayout.NORTH position of the dialog
	 * @return this Builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> northComponent(@Nullable JComponent northComponent);

	/**
	 * @param westComponent if specified this component will be added to the BorderLayout.WEST position of the dialog
	 * @return this Builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> westComponent(@Nullable JComponent westComponent);

	/**
	 * @param eastComponent if specified this component will be added to the BorderLayout.EAST position of the dialog
	 * @return this Builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> eastComponent(@Nullable JComponent eastComponent);

	/**
	 * @param control the control to be added to the dialog as a button
	 * @return this Builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> control(Supplier<? extends Control> control);

	/**
	 * @param control this control will be added to the dialog as a button
	 * @return this Builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> control(Control control);

	/**
	 * @param progressBarSize the size of the progress bar
	 * @return this Builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> progressBarSize(@Nullable Dimension progressBarSize);

	/**
	 * Configures dialog delay settings to prevent flicker for fast operations.
	 * The dialog will only be shown if the operation takes longer than {@code show} milliseconds.
	 * If the dialog is shown, it will remain visible for at least {@code hide} milliseconds
	 * even if the operation completes faster.
	 * <p>Setting the {@code show} delay to 0 guarantees that the dialog is shown for at least {@code hide} milliseconds.
	 * @param show the delay in milliseconds before showing the dialog
	 * @param hide the minimum duration in milliseconds to keep the dialog visible once shown
	 * @return this Builder instance
	 * @see ProgressWorkerDialogBuilder#SHOW_DELAY
	 * @see ProgressWorkerDialogBuilder#HIDE_DELAY
	 */
	ProgressWorkerDialogBuilder<T, V> delay(int show, int hide);

	/**
	 * Adds a handler called on the Event Dispatch Thread with {@code true} when the task is about to start and with
	 * {@code false} once it is done, before the result, exception or cancellation is handled, convenient for a state
	 * indicating that work is being performed: {@code onWorking(working::set)}.
	 * @param onWorking the handler to add
	 * @return this builder instance
	 * @see ProgressWorker.Builder#onWorking(Consumer)
	 */
	ProgressWorkerDialogBuilder<T, V> onWorking(Consumer<Boolean> onWorking);

	/**
	 * Adds a handler called on the Event Dispatch Thread when chunks are available for publishing.
	 * @param onPublish the handler to add
	 * @return this builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> onPublish(Consumer<List<V>> onPublish);

	/**
	 * Adds a handler called on the Event Dispatch Thread after a successful run,
	 * after any {@link #onResult(Consumer)} handlers.
	 * @param onSuccess the handler to add
	 * @return this Builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> onSuccess(Runnable onSuccess);

	/**
	 * Adds a handler called on the Event Dispatch Thread when the result of a successful run is available,
	 * before any {@link #onSuccess(Runnable)} handlers.
	 * @param onResult the handler to add
	 * @return this Builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> onResult(Consumer<? super T> onResult);

	/**
	 * Adds a handler that displays a message dialog after a successful run,
	 * after any {@link #onResult(Consumer)} handlers.
	 * @param title the dialog title
	 * @param message the message to display
	 * @return this Builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> onSuccess(String title, String message);

	/**
	 * Adds a handler called on the Event Dispatch Thread if an exception occurred.
	 * @param onException the handler to add
	 * @return this Builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> onException(Consumer<Exception> onException);

	/**
	 * Adds a handler that displays an exception dialog with the given title.
	 * @param exceptionTitle the title of the exception dialog
	 * @return this Builder instance
	 */
	ProgressWorkerDialogBuilder<T, V> onException(String exceptionTitle);

	/**
	 * Builds and executes a new {@link ProgressWorker} based on this builder
	 * @return a {@link ProgressWorker} based on this builder
	 */
	ProgressWorker<T, V> execute();

	/**
	 * @return a {@link ProgressWorker} based on this builder
	 */
	ProgressWorker<T, V> build();
}
