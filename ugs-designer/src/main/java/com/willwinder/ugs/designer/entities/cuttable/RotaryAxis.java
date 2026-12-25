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
package com.willwinder.ugs.designer.entities.cuttable;

/**
 * The rotary axis that a 3D model is turned around while it is carved, letting it be carved from
 * all sides. The rotary axis is assumed to lie at Y=0 and Z=0 for {@link #A}, and at X=0 and Z=0
 * for {@link #B}.
 *
 * @author Joacim Breiler
 */
public enum RotaryAxis {
    NONE("None"),
    A("A (around X)"),
    B("B (around Y)");

    private final String label;

    RotaryAxis(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
