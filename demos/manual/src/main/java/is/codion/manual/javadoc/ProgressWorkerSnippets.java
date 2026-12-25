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
package is.codion.manual.javadoc;

import is.codion.common.model.worker.ProgressWorker;
import is.codion.common.model.worker.ProgressWorker.Progress;
import is.codion.common.model.worker.ProgressWorker.ProgressReporter;

import java.util.List;

/**
 * The {@link ProgressWorker} javadoc snippets, each the region of the same name.
 */
final class ProgressWorkerSnippets {

  private int newestSearch = 0;

  void usage() {
    ProgressWorker.builder() // @start region=usage
            .task(this::performTask)
            .onStarted(this::displayDialog)
            .onDone(this::closeDialog)
            .onWorking(this::setBusy)
            .onSuccess(this::handleSuccess)
            .onResult(this::handleResult)
            .onProgress(this::displayProgress)
            .onPublish(this::displayChunks)
            .onCancelled(this::displayCancelledMessage)
            .onException(this::displayException)
            .execute(); // @end
  }

  private String performTask(ProgressReporter<String> progress) {
    return "";
  }

  void stages(ProgressReporter<Void> progress, int size) {
    progress.message("Downloading"); // @start region=stages
    progress.maximum(size);
    for (int downloaded = 0; downloaded < size; downloaded++) {
      if (progress.cancelled()) {
        return;
      }
      progress.report(downloaded);
    }
    progress.message("Installing");
    progress.maximum(0);
    progress.cancellable(false); // @end
  }

  void newest(String text) {
    int search = ++newestSearch; // @start region=newest
    ProgressWorker.builder()
            .task(() -> search(text))
            .onResult(result -> {
              if (search == newestSearch) {
                display(result);
              }
            })
            .execute(); // @end
  }

  private static List<String> search(String text) {
    return List.of(text);
  }

  private void display(List<String> result) {}

  private void setBusy(boolean busy) {}

  private void displayDialog() {}

  private void closeDialog() {}

  private void handleSuccess() {}

  private void handleResult(String result) {}

  private void displayProgress(Progress progress) {}

  private void displayChunks(List<String> chunks) {}

  private void displayCancelledMessage() {}

  private void displayException(Exception exception) {}
}
