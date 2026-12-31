/*
    Copyright 2025 Joacim Breiler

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
package com.willwinder.universalgcodesender.fx.service;

import com.willwinder.universalgcodesender.fx.actions.Action;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableMap;
import javafx.scene.Scene;
import javafx.util.Duration;

import java.util.Optional;
import java.util.prefs.Preferences;

/**
 * Stores action shortcut mappings to a preferences file.
 */
public class ShortcutService {
    /**
     * How long a shortcut must be held before a continuous action is activated
     */
    private static final Duration LONG_PRESS_DELAY = Duration.millis(500);

    private static final Preferences preferences = Preferences.userNodeForPackage(ShortcutService.class);

    private static final ObservableMap<String, String> shortcuts =
            FXCollections.observableHashMap();

    static {
        loadFromPreferences();
    }

    private static void loadFromPreferences() {
        shortcuts.clear();

        ActionRegistry.getInstance().getActions().forEach(action -> {
            String stored = preferences.get(action.getId(), null);
            if (stored == null) {
                action.getDefaultShortcut().ifPresent(shortcut -> shortcuts.put(action.getId(), shortcut));
            } else if (!stored.isEmpty()) {
                shortcuts.put(action.getId(), stored);
            }
        });
    }

    public static ObservableMap<String, String> getShortcuts() {
        return shortcuts;
    }

    public static void setShortcut(String actionId, String shortcut) {
        preferences.put(actionId, shortcut);
        shortcuts.put(actionId, shortcut);
    }

    public static Optional<String> getShortcut(String actionId) {
        return Optional.ofNullable(shortcuts.getOrDefault(actionId, null));
    }

    public static void removeShortcut(String id) {
        // Persist an explicit "cleared" marker (empty string) so the default shortcut is not
        // restored on the next start. This distinguishes a user-cleared shortcut from one that
        // was never assigned.
        preferences.put(id, "");
        shortcuts.remove(id);
    }

    public static Optional<String> getActionId(String shortcut) {
        if (!shortcuts.containsValue(shortcut)) {
            return Optional.empty();
        }

        return shortcuts.keySet().stream()
                .filter(actionId -> {
                    String currentShortcut = shortcuts.getOrDefault(actionId, "");
                    return currentShortcut != null && currentShortcut.equals(shortcut);
                })
                .findFirst();
    }

    /**
     * Listens for shortcuts in the scene and triggers the actions mapped to them.
     *
     * @param scene the scene to listen for key events in
     */
    public static void registerListener(Scene scene) {
        new ShortcutKeyListener(ShortcutService::getActionByShortcut, new ContinuousActionExecutor(LONG_PRESS_DELAY), Platform::runLater)
                .register(scene);
    }

    private static Optional<Action> getActionByShortcut(String shortcut) {
        return getActionId(shortcut).flatMap(id -> ActionRegistry.getInstance().getAction(id));
    }
}
