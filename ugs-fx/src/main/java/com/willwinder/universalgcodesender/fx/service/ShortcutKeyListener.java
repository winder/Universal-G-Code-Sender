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
package com.willwinder.universalgcodesender.fx.service;

import com.willwinder.universalgcodesender.fx.actions.Action;
import com.willwinder.universalgcodesender.fx.actions.ContinuousAction;
import com.willwinder.universalgcodesender.fx.helper.ShortcutConverter;
import com.willwinder.universalgcodesender.fx.model.ShortcutEvent;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Window;
import org.apache.commons.lang3.StringUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Function;

/**
 * Listens for key events and triggers the actions mapped to them. Ordinary actions are triggered
 * when the shortcut is pressed, while a {@link ContinuousAction} is triggered once by a short press
 * and kept active for as long as the shortcut is held by a long press.
 */
class ShortcutKeyListener {
    private final Function<String, Optional<Action>> actionLookup;
    private final ContinuousActionExecutor continuousActionExecutor;
    private final Executor eventExecutor;

    // Tracked by key rather than by shortcut, as the modifiers may be released before the key
    private final Map<KeyCode, Optional<Action>> pressedKeys = new HashMap<>();
    private KeyCode continuousKey;

    ShortcutKeyListener(Function<String, Optional<Action>> actionLookup, ContinuousActionExecutor continuousActionExecutor, Executor eventExecutor) {
        this.actionLookup = actionLookup;
        this.continuousActionExecutor = continuousActionExecutor;
        this.eventExecutor = eventExecutor;
    }

    void register(Scene scene) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> keyPressed(event, scene.getFocusOwner()));
        scene.addEventFilter(KeyEvent.KEY_RELEASED, this::keyReleased);
        scene.windowProperty()
                .flatMap(Window::focusedProperty)
                .orElse(false)
                .addListener((_, _, isFocused) -> {
                    if (!isFocused) {
                        focusLost();
                    }
                });
    }

    void keyPressed(KeyEvent event, Node focusOwner) {
        if (pressedKeys.containsKey(event.getCode())) {
            if (event.getCode() == continuousKey) {
                event.consume();
            }
            return;
        }

        String shortcut = ShortcutConverter.toString(event);
        if (StringUtils.isEmpty(shortcut) || isSuppressedWhileTyping(shortcut, focusOwner)) {
            return;
        }

        Optional<Action> action = actionLookup.apply(shortcut);
        if (action.isPresent() && action.get() instanceof ContinuousAction continuousAction && continuousAction.isContinuous()) {
            pressedKeys.put(event.getCode(), Optional.empty());
            event.consume();
            pressContinuousAction(event.getCode(), continuousAction);
            return;
        }

        pressedKeys.put(event.getCode(), action);
        action.ifPresent(a -> {
            a.setPressed(true);
            eventExecutor.execute(() -> a.handle(new ShortcutEvent(ShortcutEvent.SHORTCUT_PRESSED)));
        });
    }

    void keyReleased(KeyEvent event) {
        if (event.getCode() == continuousKey || event.getCode().isModifierKey()) {
            continuousKey = null;
            continuousActionExecutor.release();
        }

        // A suppressed press is never tracked, so its release is ignored here as well
        Optional<Action> action = pressedKeys.getOrDefault(event.getCode(), Optional.empty());
        pressedKeys.remove(event.getCode());
        action.ifPresent(a -> {
            a.setPressed(false);
            eventExecutor.execute(() -> a.handle(new ShortcutEvent(ShortcutEvent.SHORTCUT_RELEASED)));
        });
    }

    /**
     * The key releases are sent to another window once the focus is lost, so everything that is
     * pressed has to be let go of here.
     */
    void focusLost() {
        continuousKey = null;
        pressedKeys.values().forEach(action -> action.ifPresent(a -> a.setPressed(false)));
        pressedKeys.clear();
        continuousActionExecutor.cancel();
    }

    private void pressContinuousAction(KeyCode key, ContinuousAction action) {
        if (continuousActionExecutor.isBusy()) {
            return;
        }

        continuousKey = key;
        continuousActionExecutor.press(action);
    }

    /**
     * Single keys such as "R" or "Delete" are letters and editing keys while a text field has the
     * focus, so they are left to the field. Shortcuts with a command modifier still apply.
     */
    static boolean isSuppressedWhileTyping(String shortcut, Node focusOwner) {
        return focusOwner instanceof TextInputControl && !ShortcutConverter.hasCommandModifier(shortcut);
    }
}
