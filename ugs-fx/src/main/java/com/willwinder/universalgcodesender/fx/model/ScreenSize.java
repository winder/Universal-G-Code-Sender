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
package com.willwinder.universalgcodesender.fx.model;

/**
 * Sizes of common screens to try the main window at.
 */
public enum ScreenSize {
    RASPBERRY_PI_5_INCH("Raspberry Pi 5 inch", 800, 480),
    RASPBERRY_PI_7_INCH("Raspberry Pi 7 inch", 1024, 600),
    FULL_HD("", 1920, 1080),
    LAPTOP_SCALED("", 1536, 864),
    LAPTOP("", 1366, 768),
    HD("", 1280, 720);

    private final String name;
    private final int width;
    private final int height;

    ScreenSize(String name, int width, int height) {
        this.name = name;
        this.width = width;
        this.height = height;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    @Override
    public String toString() {
        String resolution = width + "x" + height;
        return name.isEmpty() ? resolution : name + " (" + resolution + ")";
    }
}
