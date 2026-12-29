/*
    Copyright 2026 Damian Nikodem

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
package com.willwinder.ugs.designer.model.toollibrary;

import com.willwinder.universalgcodesender.i18n.Localization;

public enum EndmillShape {
    UPCUT("Upcut", "designer.endmill-shape.upcut"),
    DOWNCUT("Downcut", "designer.endmill-shape.downcut"),
    V_BIT("V-bit", "designer.endmill-shape.v-bit"),
    BALL("Ball", "designer.endmill-shape.ball"),
    COMPRESSION("Compression", "designer.endmill-shape.compression"),
    STRAIGHT("Straight", "designer.endmill-shape.straight"),
    CUSTOM("Custom", "designer.endmill-shape.custom");

    private final String displayName;
    private final String labelKey;

    EndmillShape(String displayName, String labelKey) {
        this.displayName = displayName;
        this.labelKey = labelKey;
    }

    /**
     * The name in English, which is what is written in the comments of generated programs.
     */
    public String getDisplayName() {
        return displayName;
    }

    /**
     * The name in the language of the user interface.
     */
    public String getLabel() {
        return Localization.getString(labelKey);
    }

    public boolean requiresAngle() {
        return this == V_BIT;
    }

    /**
     * Whether the tool can get wider above its tip, as a tapered ball nose does.
     */
    public boolean supportsTaper() {
        return this == BALL;
    }
}
