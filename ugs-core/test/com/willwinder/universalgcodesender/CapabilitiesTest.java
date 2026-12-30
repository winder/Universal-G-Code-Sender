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
package com.willwinder.universalgcodesender;

import org.assertj.core.api.Assertions;
import org.junit.Test;

import java.util.SortedSet;

public class CapabilitiesTest {
    @Test
    public void getAll_shouldReturnTheCapabilitiesSorted() {
        Capabilities capabilities = new Capabilities();
        capabilities.addCapability(CapabilitiesConstants.OVERRIDES);
        capabilities.addCapability(CapabilitiesConstants.HOMING);

        SortedSet<String> result = capabilities.getAll();

        Assertions.assertThat(result).containsExactly(CapabilitiesConstants.HOMING, CapabilitiesConstants.OVERRIDES);
    }
}
