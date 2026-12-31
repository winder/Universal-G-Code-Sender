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
package com.willwinder.universalgcodesender.fx.actions;

/**
 * An action that can be kept active for as long as its shortcut is held down. A short press
 * triggers the action once through {@link #handle(javafx.event.Event)}, a long press calls
 * {@link #activate()} and then {@link #deactivate()} when the shortcut is released.
 */
public interface ContinuousAction extends Action {

    /**
     * Whether a long press should activate this action continuously. If not, the action is
     * triggered as soon as the shortcut is pressed.
     *
     * @return true if the action can be activated continuously
     */
    default boolean isContinuous() {
        return true;
    }

    /**
     * Starts the continuous execution of the action.
     */
    void activate();

    /**
     * Stops the continuous execution of the action.
     */
    void deactivate();
}
