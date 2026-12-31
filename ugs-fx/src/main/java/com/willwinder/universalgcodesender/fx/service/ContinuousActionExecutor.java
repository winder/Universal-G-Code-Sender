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

import com.willwinder.universalgcodesender.fx.actions.ContinuousAction;
import com.willwinder.universalgcodesender.fx.model.ShortcutEvent;
import javafx.animation.PauseTransition;
import javafx.util.Duration;

/**
 * Decides if a held shortcut should trigger its action once or continuously. If it is released
 * before the long press delay the action is triggered once, otherwise it is activated until the
 * shortcut is released. Must only be used from the JavaFX application thread.
 */
class ContinuousActionExecutor {
    private final LongPressTimer timer;
    private ContinuousAction action;
    private boolean activated;

    ContinuousActionExecutor(Duration longPressDelay) {
        this(new PauseTransitionTimer(longPressDelay));
    }

    ContinuousActionExecutor(LongPressTimer timer) {
        this.timer = timer;
    }

    boolean isBusy() {
        return action != null;
    }

    void press(ContinuousAction action) {
        if (isBusy()) {
            return;
        }

        this.action = action;
        action.setPressed(true);
        timer.start(this::onLongPress);
    }

    /**
     * Ends the press, triggering the action once if it was too short to be activated.
     */
    void release() {
        ContinuousAction releasedAction = action;
        boolean isShortPress = isBusy() && !activated;
        cancel();

        if (isShortPress) {
            releasedAction.handle(new ShortcutEvent(ShortcutEvent.SHORTCUT_PRESSED));
        }
    }

    /**
     * Ends the press without triggering the action, stopping it if it has been activated.
     */
    void cancel() {
        if (!isBusy()) {
            return;
        }

        timer.stop();
        ContinuousAction cancelledAction = action;
        boolean wasActivated = activated;
        action = null;
        activated = false;
        cancelledAction.setPressed(false);

        if (wasActivated) {
            cancelledAction.deactivate();
        }
    }

    private void onLongPress() {
        if (isBusy()) {
            activated = true;
            action.activate();
        }
    }

    interface LongPressTimer {
        void start(Runnable onFinished);

        void stop();
    }

    private static class PauseTransitionTimer implements LongPressTimer {
        private final PauseTransition transition;

        PauseTransitionTimer(Duration delay) {
            transition = new PauseTransition(delay);
        }

        @Override
        public void start(Runnable onFinished) {
            transition.setOnFinished(_ -> onFinished.run());
            transition.playFromStart();
        }

        @Override
        public void stop() {
            transition.stop();
        }
    }
}
