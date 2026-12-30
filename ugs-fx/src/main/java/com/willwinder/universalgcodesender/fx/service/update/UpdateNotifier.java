/*
    Copyright 2026 Joacim Breiler

    This file is part of Universal Gcode Sender (UGS).

    UGS is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    UGS is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with UGS.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.willwinder.universalgcodesender.fx.service.update;

import com.willwinder.universalgcodesender.fx.helper.BrowserHelper;
import com.willwinder.universalgcodesender.fx.service.ToastService;
import com.willwinder.universalgcodesender.i18n.Localization;
import javafx.application.Platform;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Checks for updates in the background and tells the user about the result.
 */
public final class UpdateNotifier {
    private static final Logger LOGGER = Logger.getLogger(UpdateNotifier.class.getName());

    private UpdateNotifier() {
    }

    /**
     * Checks for updates and only shows a toast if there is one.
     */
    public static void checkSilently() {
        check(status -> {
            if (status.update().isPresent()) {
                showToast(status);
            }
        });
    }

    /**
     * Checks for updates and always shows a toast with the outcome.
     */
    public static void checkAndReport() {
        check(UpdateNotifier::showToast);
    }

    /**
     * Checks for updates in the background.
     *
     * @param onFinished receives the outcome on the JavaFX application thread
     */
    public static void check(Consumer<UpdateStatus> onFinished) {
        Thread.ofVirtual().start(() -> {
            UpdateStatus status = fetchStatus();
            Platform.runLater(() -> onFinished.accept(status));
        });
    }

    private static UpdateStatus fetchStatus() {
        try {
            UpdateService updateService = new UpdateService();
            if (!updateService.isPublishedBuild()) {
                return new UpdateStatus(Localization.getString("update.developmentBuild"), Optional.empty(), false);
            }

            Optional<AvailableUpdate> update = updateService.findUpdate();
            String message = update
                    .map(available -> Localization.getString("update.available").formatted(available.version()))
                    .orElseGet(() -> Localization.getString("update.upToDate"));
            return new UpdateStatus(message, update, false);
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Could not check for updates", e);
            return new UpdateStatus(Localization.getString("update.failed"), Optional.empty(), true);
        }
    }

    private static void showToast(UpdateStatus status) {
        ToastService toastService = ToastService.getInstance();
        if (status.failed()) {
            toastService.showError(status.message());
        } else {
            toastService.showInfo(status.message(), () -> status.update().map(AvailableUpdate::downloadUrl).ifPresent(BrowserHelper::open));
        }
    }
}
