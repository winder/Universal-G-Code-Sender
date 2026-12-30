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

import com.willwinder.universalgcodesender.IController;
import com.willwinder.universalgcodesender.firmware.IOverrideManager;
import com.willwinder.universalgcodesender.listeners.ControllerState;
import com.willwinder.universalgcodesender.listeners.OverrideType;
import com.willwinder.universalgcodesender.listeners.UGSEventListener;
import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.model.Overrides;
import com.willwinder.universalgcodesender.model.events.ControllerStateEvent;
import javafx.event.ActionEvent;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class AbstractOverrideActionTest {
    private final BackendAPI backend = mock(BackendAPI.class);
    private final IOverrideManager overrideManager = mock(IOverrideManager.class);

    @Before
    public void setUp() {
        IController controller = mock(IController.class);
        when(controller.getOverrideManager()).thenReturn(overrideManager);
        when(backend.getController()).thenReturn(controller);
    }

    @Test
    public void handleAction_shouldApplyTheOverride() {
        givenConnected(true);
        AbstractOverrideAction action = createAction();

        action.handleAction(new ActionEvent());

        verify(overrideManager).sendOverrideCommand(Overrides.CMD_FEED_OVR_FINE_PLUS);
    }

    @Test
    public void adjustSlider_shouldMoveTheTargetRelativeToTheCurrentTarget() {
        when(overrideManager.getSliderTargetValue(OverrideType.FEED_SPEED)).thenReturn(150);

        AbstractOverrideAction.adjustSlider(overrideManager, OverrideType.FEED_SPEED, -10);

        verify(overrideManager).setSliderTarget(OverrideType.FEED_SPEED, 140);
    }

    @Test
    public void resetSlider_shouldResetBothTheTargetAndTheController() {
        when(overrideManager.getSliderDefault(OverrideType.FEED_SPEED)).thenReturn(100);

        AbstractOverrideAction.resetSlider(overrideManager, OverrideType.FEED_SPEED, Overrides.CMD_FEED_OVR_RESET);

        verify(overrideManager).setSliderTarget(OverrideType.FEED_SPEED, 100);
        verify(overrideManager).sendOverrideCommand(Overrides.CMD_FEED_OVR_RESET);
    }

    @Test
    public void handleAction_shouldNotSendWhenOverridesAreUnavailable() {
        givenConnected(false);
        AbstractOverrideAction action = createAction();

        action.handleAction(new ActionEvent());

        verify(overrideManager, never()).sendOverrideCommand(any());
    }

    @Test
    public void handleAction_shouldNotSendWhenDisconnected() {
        when(backend.isConnected()).thenReturn(false);
        when(backend.getController()).thenReturn(null);
        AbstractOverrideAction action = createAction();

        action.handleAction(new ActionEvent());

        assertThat(action.isEnabled()).isFalse();
        verify(overrideManager, never()).sendOverrideCommand(any());
    }

    @Test
    public void onEvent_shouldEnableTheActionWhenOverridesBecomeAvailable() {
        givenConnected(false);
        AbstractOverrideAction action = createAction();
        ArgumentCaptor<UGSEventListener> listener = ArgumentCaptor.forClass(UGSEventListener.class);
        verify(backend).addUGSEventListener(listener.capture());
        givenConnected(true);

        listener.getValue().UGSEvent(new ControllerStateEvent(ControllerState.IDLE, ControllerState.CONNECTING));

        assertThat(action.isEnabled()).isTrue();
    }

    private void givenConnected(boolean overridesAvailable) {
        when(backend.isConnected()).thenReturn(true);
        when(overrideManager.isAvailable()).thenReturn(overridesAvailable);
    }

    private AbstractOverrideAction createAction() {
        return new AbstractOverrideAction(backend, manager -> manager.sendOverrideCommand(Overrides.CMD_FEED_OVR_FINE_PLUS), "Feed override", "+1") {
        };
    }
}
