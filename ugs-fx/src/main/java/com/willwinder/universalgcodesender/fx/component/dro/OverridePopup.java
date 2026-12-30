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
package com.willwinder.universalgcodesender.fx.component.dro;

import com.willwinder.universalgcodesender.fx.component.OverrideSlider;

/**
 * Lets the user adjust an override from its DRO panel
 */
public class OverridePopup extends DroPopup {
    public OverridePopup(String title, OverrideSlider slider) {
        super(title, slider);
        // A popup has its own scene, which does not get the style sheets of the main window
        addStylesheet("/styles/root.css");
    }
}
