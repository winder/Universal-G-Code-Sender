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
package com.willwinder.universalgcodesender.fx.component;

import com.willwinder.universalgcodesender.Capabilities;
import com.willwinder.universalgcodesender.CapabilitiesConstants;
import org.junit.Test;

import java.util.SortedMap;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

public class ControllerInfoPaneTest {
    @Test
    public void findCapabilities_shouldIncludeUnsupportedAndControllerSpecificCapabilities() {
        Capabilities supported = new Capabilities();
        supported.addCapability(CapabilitiesConstants.HOMING);
        supported.addCapability("SPECIFIC_FOR_CONTROLLER");

        SortedMap<String, Boolean> capabilities = ControllerInfoPane.findCapabilities(supported);

        assertThat(capabilities)
                .containsEntry(CapabilitiesConstants.HOMING, true)
                .containsEntry("SPECIFIC_FOR_CONTROLLER", true)
                .containsEntry(CapabilitiesConstants.FILE_SYSTEM, false);
    }

    @Test
    public void toCheckList_shouldMarkTheSupportedCapabilities() {
        SortedMap<String, Boolean> capabilities = new TreeMap<>();
        capabilities.put(CapabilitiesConstants.HOMING, true);
        capabilities.put(CapabilitiesConstants.OVERRIDES, false);

        String text = ControllerInfoPane.toCheckList(capabilities);

        assertThat(text).isEqualTo("[x] Homing\n[ ] Overrides");
    }

    @Test
    public void toReadableName_shouldTurnTheKeyIntoWords() {
        String name = ControllerInfoPane.toReadableName(CapabilitiesConstants.CONTINUOUS_JOGGING);

        assertThat(name).isEqualTo("Continuous jogging");
    }

    @Test
    public void toReadableName_shouldKeepAxisLettersInUpperCase() {
        String name = ControllerInfoPane.toReadableName(CapabilitiesConstants.DUAL_X_AXIS);

        assertThat(name).isEqualTo("Axis X dual");
    }
}
