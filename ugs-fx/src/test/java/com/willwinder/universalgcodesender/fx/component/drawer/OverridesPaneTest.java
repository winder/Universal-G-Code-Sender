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
package com.willwinder.universalgcodesender.fx.component.drawer;

import com.willwinder.universalgcodesender.Capabilities;
import com.willwinder.universalgcodesender.CapabilitiesConstants;
import com.willwinder.universalgcodesender.IController;
import com.willwinder.universalgcodesender.firmware.IOverrideManager;
import com.willwinder.universalgcodesender.listeners.ControllerState;
import com.willwinder.universalgcodesender.listeners.OverrideType;
import com.willwinder.universalgcodesender.model.BackendAPI;
import org.junit.Before;
import org.junit.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class OverridesPaneTest {
    private final BackendAPI backend = mock(BackendAPI.class);
    private final IController controller = mock(IController.class);
    private final IOverrideManager overrideManager = mock(IOverrideManager.class);
    private final Capabilities capabilities = new Capabilities();

    @Before
    public void setUp() {
        when(backend.getController()).thenReturn(controller);
        when(backend.getControllerState()).thenReturn(ControllerState.IDLE);
        when(controller.getCapabilities()).thenReturn(capabilities);
        when(controller.getOverrideManager()).thenReturn(overrideManager);
        when(overrideManager.getSliderTypes()).thenReturn(List.of(OverrideType.FEED_SPEED, OverrideType.SPINDLE_SPEED));
    }

    @Test
    public void isSupported_shouldBeTrueWhenTheControllerHasOverrides() {
        capabilities.addCapability(CapabilitiesConstants.OVERRIDES);

        boolean supported = OverridesPane.isSupported(backend);

        assertThat(supported).isTrue();
    }

    @Test
    public void isSupported_shouldBeFalseWhenTheCapabilityIsMissing() {
        boolean supported = OverridesPane.isSupported(backend);

        assertThat(supported).isFalse();
    }

    @Test
    public void isSupported_shouldBeFalseWhenThereIsNothingToAdjust() {
        capabilities.addCapability(CapabilitiesConstants.OVERRIDES);
        when(overrideManager.getSliderTypes()).thenReturn(List.of());

        boolean supported = OverridesPane.isSupported(backend);

        assertThat(supported).isFalse();
    }

    @Test
    public void isSupported_shouldBeTrueWhenDisconnected() {
        when(backend.getController()).thenReturn(null);
        when(backend.getControllerState()).thenReturn(ControllerState.DISCONNECTED);

        boolean supported = OverridesPane.isSupported(backend);

        assertThat(supported).isTrue();
    }

    @Test
    public void isSupported_shouldBeTrueWhileTheCapabilitiesAreBeingDetected() {
        when(backend.getControllerState()).thenReturn(ControllerState.CONNECTING);

        boolean supported = OverridesPane.isSupported(backend);

        assertThat(supported).isTrue();
    }
}
