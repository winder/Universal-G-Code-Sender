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
import com.willwinder.universalgcodesender.fx.model.ShortcutEvent;
import javafx.event.EventType;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.Before;
import org.junit.Test;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;

public class ShortcutKeyListenerTest {
    private final ContinuousAction jogRight = mock(ContinuousAction.class);
    private final ContinuousAction jogLeft = mock(ContinuousAction.class);
    private final Action save = mock(Action.class);
    private final FakeTimer timer = new FakeTimer();
    private ShortcutKeyListener listener;

    @Before
    public void setUp() {
        when(jogRight.isContinuous()).thenReturn(true);
        when(jogLeft.isContinuous()).thenReturn(true);
        Map<String, Action> actions = Map.of("CTRL+RIGHT", jogRight, "CTRL+LEFT", jogLeft, "CTRL+S", save);
        listener = new ShortcutKeyListener(
                shortcut -> Optional.ofNullable(actions.get(shortcut)),
                new ContinuousActionExecutor(timer),
                Runnable::run);
    }

    @Test
    public void keyPressed_shouldTriggerOrdinaryActionOnceWhileHeld() {
        press(KeyCode.S);
        press(KeyCode.S);

        verifyTriggered(save, 1);
    }

    @Test
    public void keyPressed_shouldTriggerOrdinaryActionAgainWhenModifierWasReleasedFirst() {
        press(KeyCode.S);
        release(KeyCode.CONTROL, false);
        release(KeyCode.S, false);

        press(KeyCode.S);

        verifyTriggered(save, 2);
    }

    @Test
    public void keyPressed_shouldTriggerImmediatelyWhenActionIsNotContinuous() {
        when(jogRight.isContinuous()).thenReturn(false);

        press(KeyCode.RIGHT);

        verifyTriggered(jogRight, 1);
    }

    @Test
    public void keyPressed_shouldActivateContinuousActionAfterLongPress() {
        press(KeyCode.RIGHT);

        timer.elapse();

        verify(jogRight).activate();
        verifyTriggered(jogRight, 0);
    }

    @Test
    public void keyPressed_shouldConsumeRepeatedEventsForContinuousAction() {
        press(KeyCode.RIGHT);

        KeyEvent repeatedEvent = press(KeyCode.RIGHT);

        assertThat(repeatedEvent.isConsumed()).isTrue();
    }

    @Test
    public void keyPressed_shouldIgnoreOtherContinuousActionWhileOneIsHeld() {
        press(KeyCode.RIGHT);
        timer.elapse();

        press(KeyCode.LEFT);
        release(KeyCode.LEFT, true);

        verify(jogLeft, never()).activate();
        verifyTriggered(jogLeft, 0);
        verify(jogRight, never()).deactivate();
    }

    @Test
    public void keyReleased_shouldTriggerContinuousActionOnceAfterShortPress() {
        press(KeyCode.RIGHT);

        release(KeyCode.RIGHT, true);
        timer.elapse();

        verifyTriggered(jogRight, 1);
        verify(jogRight, never()).activate();
        verify(jogRight, never()).deactivate();
    }

    @Test
    public void keyReleased_shouldDeactivateContinuousActionAfterLongPress() {
        press(KeyCode.RIGHT);
        timer.elapse();

        release(KeyCode.RIGHT, true);

        verify(jogRight).deactivate();
        verifyTriggered(jogRight, 0);
    }

    @Test
    public void keyReleased_shouldDeactivateContinuousActionWhenModifierIsReleasedFirst() {
        press(KeyCode.RIGHT);
        timer.elapse();

        release(KeyCode.CONTROL, false);

        verify(jogRight).deactivate();
    }

    @Test
    public void focusLost_shouldDeactivateContinuousAction() {
        press(KeyCode.RIGHT);
        timer.elapse();

        listener.focusLost();

        verify(jogRight).deactivate();
    }

    @Test
    public void focusLost_shouldNotTriggerContinuousActionBeforeLongPress() {
        press(KeyCode.RIGHT);

        listener.focusLost();
        timer.elapse();

        verify(jogRight, never()).activate();
        verifyTriggered(jogRight, 0);
    }

    @Test
    public void focusLost_shouldAllowTheShortcutToBePressedAgain() {
        press(KeyCode.S);

        listener.focusLost();
        press(KeyCode.S);

        verifyTriggered(save, 2);
    }

    @Test
    public void keyPressed_shouldMarkOrdinaryActionAsPressedUntilReleased() {
        press(KeyCode.S);
        verify(save).setPressed(true);
        verify(save, never()).setPressed(false);

        release(KeyCode.S, true);

        verify(save).setPressed(false);
    }

    @Test
    public void keyPressed_shouldMarkContinuousActionAsPressedUntilReleased() {
        press(KeyCode.RIGHT);
        timer.elapse();
        verify(jogRight).setPressed(true);
        verify(jogRight, never()).setPressed(false);

        release(KeyCode.CONTROL, false);

        verify(jogRight).setPressed(false);
    }

    @Test
    public void focusLost_shouldNoLongerMarkActionsAsPressed() {
        press(KeyCode.S);
        press(KeyCode.RIGHT);

        listener.focusLost();

        verify(save).setPressed(false);
        verify(jogRight).setPressed(false);
    }

    private KeyEvent press(KeyCode code) {
        KeyEvent event = createEvent(KeyEvent.KEY_PRESSED, code, true);
        listener.keyPressed(event, null);
        return event;
    }

    private void release(KeyCode code, boolean isControlDown) {
        listener.keyReleased(createEvent(KeyEvent.KEY_RELEASED, code, isControlDown));
    }

    private static KeyEvent createEvent(EventType<KeyEvent> type, KeyCode code, boolean isControlDown) {
        return new KeyEvent(type, "", "", code, false, isControlDown, false, false);
    }

    private static void verifyTriggered(Action action, int times) {
        verify(action, times(times)).handle(argThat(event -> event.getEventType() == ShortcutEvent.SHORTCUT_PRESSED));
    }

    private static class FakeTimer implements ContinuousActionExecutor.LongPressTimer {
        private Runnable onFinished;

        @Override
        public void start(Runnable onFinished) {
            this.onFinished = onFinished;
        }

        @Override
        public void stop() {
            onFinished = null;
        }

        void elapse() {
            if (onFinished != null) {
                onFinished.run();
            }
        }
    }
}
