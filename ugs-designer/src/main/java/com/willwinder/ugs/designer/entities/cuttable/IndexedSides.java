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
 * How many sides a 3D model on a rotary axis is carved from by the
 * {@link MeshStrategy#INDEXED_ROUGHING} and {@link MeshStrategy#INDEXED_FINISH}, with the stock held
 * still for each side. Seen from a fixed side the tool reaches the parts of the model that face the
 * rotary axis, which a tool pointing at the rotary axis cannot.
 *
 * @author Joacim Breiler
 */
public enum IndexedSides {
    TWO("2", 2),
    FOUR("4", 4),
    SIX("6", 6),
    EIGHT("8", 8);

    private final String label;
    private final int count;

    IndexedSides(String label, int count) {
        this.label = label;
        this.count = count;
    }

    public String getLabel() {
        return label;
    }

    public int getCount() {
        return count;
    }
}
