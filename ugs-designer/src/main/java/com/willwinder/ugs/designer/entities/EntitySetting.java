/*
    Copyright 2024 Will Winder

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

package com.willwinder.ugs.designer.entities;


import java.util.List;

/**
 * What settings that is possible to set on an entity.
 *
 * @author Joacim Breiler
 */
public enum EntitySetting {
    POSITION_X("X"),
    POSITION_Y("Y"),
    WIDTH("Width"),
    HEIGHT("Height"),
    ANCHOR("Anchor"),
    ROTATION("Rotation"),
    LOCK_RATIO("Lock ratio"),
    CUT_TYPE("Cut type"),
    TEXT("Text"),
    FONT_FAMILY("Font"),
    START_DEPTH("Start depth"),
    TARGET_DEPTH("Target depth"),
    SPINDLE_SPEED("Spindle speed"),
    PASSES("Passes"),
    FEED_RATE("Feed rate"),
    LEAD_IN_PERCENT("Lead in percent"),
    INCLUDE_IN_EXPORT("Include in export"),
    TOOL_PATH_ANGLE("Tool path angle"),
    LINE_SPACING("Line spacing"),
    TOOL_PATH_DIRECTION("Tool path direction"),
    DIRECTION("Cut direction"),
    PLUNGE_TYPE("Plunge type"),
    CORNER_RADIUS("Corner radius"),
    RASTER_INVERT("Invert"),
    RASTER_LEVELS("Levels"),
    RASTER_POWER_CURVE("Power curve"),
    RASTER_DEPTH_MAPPING("Depth mapping"),
    RASTER_DEPTH_DETAIL("Detail"),
    RASTER_DEPTH_SMOOTHING("Smoothing"),
    RASTER_DEPTH_CONTRAST("Contrast"),
    RASTER_DEPTH_EMPHASIS("Subject emphasis"),
    ROUGHING("Roughing"),
    FINISHING_PASS("Finishing pass"),
    STOCK_TO_LEAVE("Stock to leave"),
    FINISHING_PASS_DIRECTION("Finishing pass direction"),
    TABS("Tabs"),
    TAB_COUNT("Number of tabs"),
    MODEL_ROTATION_X("Rotate X"),
    MODEL_ROTATION_Y("Rotate Y"),
    MODEL_ROTATION_Z("Rotate Z"),
    ROTARY_AXIS("Rotary axis"),
    ROTARY_STOCK_DIAMETER("Stock diameter"),
    MESH_STRATEGY("Strategy"),
    ROTARY_INDEXED_SIDES("Indexed sides"),
    ROTARY_TOOL_REACH("Tool reach");

    public static final List<EntitySetting> TRANSFORMATION_SETTINGS = List.of(
            EntitySetting.POSITION_X,
            EntitySetting.POSITION_Y,
            EntitySetting.WIDTH,
            EntitySetting.HEIGHT,
            EntitySetting.ROTATION,
            EntitySetting.ANCHOR,
            EntitySetting.LOCK_RATIO
    );

    public static final List<EntitySetting> DEFAULT_ENDMILL_SETTINGS = List.of(
            EntitySetting.CUT_TYPE,
            EntitySetting.START_DEPTH,
            EntitySetting.TARGET_DEPTH,
            EntitySetting.SPINDLE_SPEED,
            EntitySetting.FEED_RATE,
            EntitySetting.INCLUDE_IN_EXPORT);

    /**
     * The settings for the cut operations following the outline of a shape with an endmill
     */
    public static final List<EntitySetting> DEFAULT_PROFILE_SETTINGS = List.of(
            EntitySetting.CUT_TYPE,
            EntitySetting.PLUNGE_TYPE,
            EntitySetting.START_DEPTH,
            EntitySetting.TARGET_DEPTH,
            EntitySetting.SPINDLE_SPEED,
            EntitySetting.FEED_RATE,
            EntitySetting.TABS,
            EntitySetting.TAB_COUNT,
            EntitySetting.INCLUDE_IN_EXPORT);

    public static final List<EntitySetting> DEFAULT_POCKET_SETTINGS = List.of(
            EntitySetting.CUT_TYPE,
            EntitySetting.DIRECTION,
            EntitySetting.PLUNGE_TYPE,
            EntitySetting.START_DEPTH,
            EntitySetting.TARGET_DEPTH,
            EntitySetting.SPINDLE_SPEED,
            EntitySetting.FEED_RATE,
            EntitySetting.INCLUDE_IN_EXPORT);

    public static final List<EntitySetting> DEFAULT_VCARVE_SETTINGS = List.of(
            EntitySetting.CUT_TYPE,
            EntitySetting.DIRECTION,
            EntitySetting.START_DEPTH,
            EntitySetting.TARGET_DEPTH,
            EntitySetting.SPINDLE_SPEED,
            EntitySetting.FEED_RATE,
            EntitySetting.INCLUDE_IN_EXPORT);

    public static final List<EntitySetting> DEFAULT_SURFACE_SETTINGS = List.of(
            EntitySetting.CUT_TYPE,
            EntitySetting.DIRECTION,
            EntitySetting.TOOL_PATH_DIRECTION,
            EntitySetting.START_DEPTH,
            EntitySetting.TARGET_DEPTH,
            EntitySetting.SPINDLE_SPEED,
            EntitySetting.FEED_RATE,
            EntitySetting.LEAD_IN_PERCENT,
            EntitySetting.FINISHING_PASS,
            EntitySetting.STOCK_TO_LEAVE,
            EntitySetting.FINISHING_PASS_DIRECTION,
            EntitySetting.INCLUDE_IN_EXPORT);

    public static final List<EntitySetting> DEFAULT_LASER_SETTINGS = List.of(
            EntitySetting.CUT_TYPE,
            EntitySetting.SPINDLE_SPEED,
            EntitySetting.PASSES,
            EntitySetting.FEED_RATE,
            EntitySetting.TABS,
            EntitySetting.TAB_COUNT,
            EntitySetting.INCLUDE_IN_EXPORT);

    /**
     * A plotter draws with a pen that is either down or up, so it has neither a depth nor a
     * spindle speed to set on the shape itself. How the pen is moved is a property of the machine
     * and is configured in the tool settings instead.
     */
    public static final List<EntitySetting> DEFAULT_PLOTTER_SETTINGS = List.of(
            EntitySetting.CUT_TYPE,
            EntitySetting.FEED_RATE,
            EntitySetting.INCLUDE_IN_EXPORT);

    /**
     * The settings for filling a shape with a plotter, where the lines drawn are what covers the
     * shape and how far apart they are is up to the pen and the look that is wanted.
     */
    public static final List<EntitySetting> DEFAULT_PLOTTER_FILL_SETTINGS = List.of(
            EntitySetting.CUT_TYPE,
            EntitySetting.TOOL_PATH_ANGLE,
            EntitySetting.LINE_SPACING,
            EntitySetting.FEED_RATE,
            EntitySetting.INCLUDE_IN_EXPORT);

    public static final List<EntitySetting> DEFAULT_LASER_FILL_SETTINGS = List.of(
            EntitySetting.CUT_TYPE,
            EntitySetting.TOOL_PATH_ANGLE,
            EntitySetting.SPINDLE_SPEED,
            EntitySetting.PASSES,
            EntitySetting.FEED_RATE,
            EntitySetting.INCLUDE_IN_EXPORT);

    public static final List<EntitySetting> DEFAULT_HEIGHT_MAP_SETTINGS = List.of(
            EntitySetting.CUT_TYPE,
            EntitySetting.TOOL_PATH_ANGLE,
            EntitySetting.START_DEPTH,
            EntitySetting.TARGET_DEPTH,
            EntitySetting.SPINDLE_SPEED,
            EntitySetting.FEED_RATE,
            EntitySetting.ROUGHING,
            EntitySetting.STOCK_TO_LEAVE,
            EntitySetting.INCLUDE_IN_EXPORT);

    private final String label;

    EntitySetting(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
