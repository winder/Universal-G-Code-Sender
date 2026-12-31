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
package com.willwinder.universalgcodesender.fx.control;

import com.willwinder.universalgcodesender.fx.actions.Action;
import com.willwinder.universalgcodesender.fx.service.ActionRegistry;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.css.PseudoClass;
import javafx.scene.control.ButtonBase;

/**
 * Makes a button look pressed while the shortcut of its action is held down.
 */
public class ShortcutPressedFeedback {
    private static final PseudoClass PRESSED = PseudoClass.getPseudoClass("pressed");

    private ShortcutPressedFeedback() {
    }

    /**
     * Shows the button as pressed while the shortcut for the action is held down.
     *
     * @param button the button to show as pressed
     * @param action the action that the button triggers
     */
    public static void install(ButtonBase button, Action action) {
        // Shortcuts trigger the registered action, which may be another instance than the one of the button
        Action registeredAction = ActionRegistry.getInstance().getAction(action.getId()).orElse(action);
        ChangeListener<Boolean> listener = (_, _, isPressed) ->
                button.pseudoClassStateChanged(PRESSED, isPressed && !button.isDisabled());

        // The actions outlive the buttons, so the listener is only kept alive by the button
        button.getProperties().put(listener, listener);
        registeredAction.pressedProperty().addListener(new WeakChangeListener<>(listener));
    }
}
