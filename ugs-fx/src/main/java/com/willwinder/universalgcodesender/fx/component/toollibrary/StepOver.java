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
package com.willwinder.universalgcodesender.fx.component.toollibrary;

/**
 * Converts the step over of a tool between the fraction of the tool diameter it is stored as,
 * such as 0.4, and the percentage it is edited as, such as 40.
 */
public final class StepOver {
    private static final double PRECISION = 1e9;

    private StepOver() {
    }

    public static double toPercent(double fraction) {
        return round(fraction * 100);
    }

    public static double toFraction(double percent) {
        return round(percent / 100);
    }

    /**
     * Removes the floating point noise of the conversion, as a tool that is converted back and
     * forth would otherwise not match its own values in the library.
     */
    private static double round(double value) {
        return Math.round(value * PRECISION) / PRECISION;
    }
}
