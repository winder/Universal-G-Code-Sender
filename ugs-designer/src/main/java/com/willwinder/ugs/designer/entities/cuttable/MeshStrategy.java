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
 * How a 3D model is carved. Roughing clears the stock in layers down to the stock-to-leave amount
 * and finishing follows the surface of the model. On a rotary axis the indexed roughing and finish
 * carve the model from a number of fixed sides instead of while turning the stock, which reaches the
 * parts of the model facing the rotary axis, see {@link IndexedSides}.
 *
 * @author Joacim Breiler
 */
public enum MeshStrategy {
    ROUGHING("Roughing"),
    FINISH("Finish"),
    INDEXED_ROUGHING("Indexed roughing"),
    INDEXED_FINISH("Indexed finish");

    private final String label;

    MeshStrategy(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /**
     * Whether the model is carved from fixed sides, which needs a rotary axis.
     */
    public boolean isIndexed() {
        return this == INDEXED_ROUGHING || this == INDEXED_FINISH;
    }

    /**
     * Whether the stock is cleared in layers down to the stock to leave.
     */
    public boolean isRoughing() {
        return this == ROUGHING || this == INDEXED_ROUGHING;
    }
}
