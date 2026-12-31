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
package com.willwinder.universalgcodesender.fx.component.visualizer.scene.renderables;

import com.willwinder.universalgcodesender.fx.component.visualizer.scene.Bounds3;
import com.willwinder.universalgcodesender.fx.component.visualizer.scene.LineMeshBuilder;
import com.willwinder.universalgcodesender.fx.settings.VisualizerSettings;
import com.willwinder.universalgcodesender.gcode.DefaultCommandCreator;
import com.willwinder.universalgcodesender.gcode.util.GcodeParserException;
import com.willwinder.universalgcodesender.model.Position;
import com.willwinder.universalgcodesender.model.UnitUtils;
import com.willwinder.universalgcodesender.utils.GcodeStreamReader;
import com.willwinder.universalgcodesender.utils.IGcodeStreamReader;
import com.willwinder.universalgcodesender.visualizer.GcodeViewParse;
import com.willwinder.universalgcodesender.visualizer.LineSegment;
import com.willwinder.universalgcodesender.visualizer.VisualizerUtils;
import javafx.scene.paint.Color;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static com.willwinder.universalgcodesender.fx.helper.Colors.blend;
import static com.willwinder.universalgcodesender.fx.helper.Colors.interpolate;

/**
 * Parses a program into a {@link com.willwinder.universalgcodesender.fx.component.visualizer.scene.VertexLayout#LINE}
 * vertex array, one segment per motion, coloured by motion type, feed and spindle speed and
 * tagged with the number of the command that produced it.
 */
public final class GcodeLines {
    private static final double ARC_TOLERANCE = 0.02;
    private static final double MIN_SHADED_LENGTH = 1e-9;
    private static final Position UP = new Position(0, 0, 1);
    private static final double AMBIENT_LIGHT = 0.45;
    // The light comes from above, in front and to the right of the work, as a vector of length one
    private static final double LIGHT_X = 0.35;
    private static final double LIGHT_Y = -0.45;
    private static final double LIGHT_Z = 0.821;
    private static final double LEVEL_BRIGHTNESS = AMBIENT_LIGHT + (1 - AMBIENT_LIGHT) * wrappedLight(LIGHT_Z);

    private GcodeLines() {
    }

    public record Model(float[] vertices, int vertexCount, int maxCommandNumber, Bounds3 bounds) {
    }

    /**
     * The colours the toolpath is drawn with. Snapshotted on the JavaFX application thread so
     * the vertices can be built on a background thread without touching the settings properties.
     */
    public record Palette(Color rapid, Color arc, Color plunge, Color feedMin, Color feedMax,
                          Color spindleMin, Color spindleMax, boolean shaded) {
        public static Palette fromSettings() {
            VisualizerSettings settings = VisualizerSettings.getInstance();
            return new Palette(
                    Color.web(settings.colorRapidProperty().getValue()),
                    Color.web(settings.colorArcProperty().getValue()),
                    Color.web(settings.colorPlungeProperty().getValue()),
                    Color.web(settings.colorFeedMinProperty().getValue()),
                    Color.web(settings.colorFeedMaxProperty().getValue()),
                    Color.web(settings.colorSpindleMinProperty().getValue()),
                    Color.web(settings.colorSpindleMaxProperty().getValue()),
                    settings.shadeGcodeModelProperty().get());
        }
    }

    /**
     * A parsed program: its segments with arcs expanded, and the fastest feed and spindle speed
     * in it, which the toolpath colours are scaled by.
     */
    public record ParsedProgram(List<LineSegment> segments, double maxFeedRate, double maxSpindleSpeed) {
    }

    private static final Object CACHE_LOCK = new Object();
    private static File cachedFile;
    private static long cachedLength;
    private static long cachedModified;
    private static ParsedProgram cachedProgram;

    /**
     * Parses the program, or returns the previous result when the same unchanged file is asked
     * for again. The toolpath, the stock simulation and the tool listing all read the loaded
     * program, and a large one takes a while to parse.
     */
    public static ParsedProgram parseProgram(File file) throws IOException, GcodeParserException {
        long length = file.length();
        long modified = file.lastModified();
        synchronized (CACHE_LOCK) {
            if (cachedProgram != null && file.equals(cachedFile) && cachedLength == length && cachedModified == modified) {
                return cachedProgram;
            }
        }
        GcodeViewParse parser = new GcodeViewParse();
        List<LineSegment> segments = Collections.unmodifiableList(new ArrayList<>(parse(parser, file)));
        ParsedProgram program = new ParsedProgram(segments, parser.getMaxFeedRate(), parser.getMaxSpindleSpeed());
        synchronized (CACHE_LOCK) {
            cachedFile = file;
            cachedLength = length;
            cachedModified = modified;
            cachedProgram = program;
        }
        return program;
    }

    /**
     * Parses the program into line segments with arcs expanded, the same way {@link #load} does.
     */
    public static List<LineSegment> parseSegments(File file) throws IOException, GcodeParserException {
        return parseProgram(file).segments();
    }

    public static Model load(File file, Palette palette) throws IOException, GcodeParserException {
        ParsedProgram program = parseProgram(file);
        return toModel(program.segments(), program, palette);
    }

    private static List<LineSegment> parse(GcodeViewParse parser, File file)
            throws IOException, GcodeParserException {
        try (IGcodeStreamReader reader = new GcodeStreamReader(file, new DefaultCommandCreator())) {
            return parser.toObjFromReaderWithArcTolerance(reader, ARC_TOLERANCE, 0);
        } catch (GcodeStreamReader.NotGcodeStreamFile e) {
            List<String> lines = VisualizerUtils.readFiletoArrayList(file.getAbsolutePath());
            return parser.toObjReduxWithArcTolerance(lines, ARC_TOLERANCE, 0);
        }
    }

    private static Model toModel(List<LineSegment> segments, ParsedProgram program, Palette palette) {
        LineMeshBuilder builder = new LineMeshBuilder(segments.size());
        Bounds3 bounds = null;
        int maxCommandNumber = 0;
        for (LineSegment segment : segments) {
            LineSegment cartesian = VisualizerUtils.toCartesian(segment);
            // A program may never set an axis, a laser program for instance often leaves out Z
            Position start = zeroIfNaN(cartesian.getStart().getPositionIn(UnitUtils.Units.MM));
            Position end = zeroIfNaN(cartesian.getEnd().getPositionIn(UnitUtils.Units.MM));
            Color color = color(cartesian, program, palette);
            if (palette.shaded() && !cartesian.isFastTraverse()) {
                color = shaded(color, brightness(start, end, toolAxis(segment.getEnd())));
            }
            int commandNumber = cartesian.getLineNumber();
            maxCommandNumber = Math.max(maxCommandNumber, commandNumber);

            builder.add(start.getX(), start.getY(), start.getZ(), end.getX(), end.getY(), end.getZ(), color, commandNumber);

            Bounds3 segmentBounds = Bounds3.ofPoint(start.getX(), start.getY(), start.getZ())
                    .include(end.getX(), end.getY(), end.getZ());
            bounds = bounds == null ? segmentBounds : bounds.union(segmentBounds);
        }
        if (bounds == null) {
            bounds = new Bounds3(0, 0, 0, 0, 0, 0);
        }
        return new Model(builder.build(), builder.vertexCount(), maxCommandNumber, bounds);
    }

    private static Color color(LineSegment segment, ParsedProgram program, Palette palette) {
        if (segment.isArc()) {
            return palette.arc();
        } else if (segment.isFastTraverse()) {
            return palette.rapid();
        } else if (segment.isZMovement()) {
            return palette.plunge();
        }
        return feedColor(segment.getFeedRate(), segment.getSpindleSpeed(), program, palette);
    }

    private static Color feedColor(double feedRate, double spindleSpeed, ParsedProgram program, Palette palette) {
        double maxFeedRate = program.maxFeedRate();
        double maxSpindleSpeed = program.maxSpindleSpeed();
        Color feed = maxFeedRate < 0.01
                ? palette.feedMax()
                : interpolate(palette.feedMin(), palette.feedMax(), Math.max(feedRate, 0.1) / maxFeedRate);
        Color spindle = maxSpindleSpeed < 0.1
                ? palette.spindleMax()
                : interpolate(palette.spindleMin(), palette.spindleMax(), Math.max(spindleSpeed, 0.1) / maxSpindleSpeed);
        return blend(spindle, feed);
    }

    /**
     * The direction the tool points away from the work at the position, which is straight up
     * unless a rotary axis has turned the work.
     */
    private static Position toolAxis(Position position) {
        if (!position.hasRotation()) {
            return UP;
        }
        return new Position(0, 0, 1, position.getA(), position.getB(), position.getC(), position.getUnits()).getCartesian();
    }

    /**
     * How brightly a cutting move is drawn, from 0 to 1. A program finishing a surface is a mass
     * of lines in one colour, so each line is lit as the surface it runs along: the surface is
     * taken to face the tool as far as the direction of the line allows. A level surface is as
     * bright as an unshaded line, which keeps flat programs in the colours of the settings.
     */
    static double brightness(Position start, Position end, Position toolAxis) {
        double tx = end.getX() - start.getX();
        double ty = end.getY() - start.getY();
        double tz = end.getZ() - start.getZ();
        double length = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (length < MIN_SHADED_LENGTH) {
            return 1;
        }
        tx /= length;
        ty /= length;
        tz /= length;

        double along = toolAxis.getX() * tx + toolAxis.getY() * ty + toolAxis.getZ() * tz;
        double nx = toolAxis.getX() - along * tx;
        double ny = toolAxis.getY() - along * ty;
        double nz = toolAxis.getZ() - along * tz;
        double normalLength = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (normalLength < MIN_SHADED_LENGTH) {
            return 1;
        }

        double light = wrappedLight((nx * LIGHT_X + ny * LIGHT_Y + nz * LIGHT_Z) / normalLength);
        return Math.min(1, (AMBIENT_LIGHT + (1 - AMBIENT_LIGHT) * light) / LEVEL_BRIGHTNESS);
    }

    /**
     * Lets the light reach around to the side facing away from it, so the shading fades all the
     * way around the work instead of leaving that half evenly dark.
     */
    private static double wrappedLight(double facing) {
        return 0.5 + 0.5 * facing;
    }

    private static Color shaded(Color color, double brightness) {
        return new Color(color.getRed() * brightness, color.getGreen() * brightness, color.getBlue() * brightness,
                color.getOpacity());
    }

    private static Position zeroIfNaN(Position position) {
        return new Position(zeroIfNaN(position.getX()), zeroIfNaN(position.getY()), zeroIfNaN(position.getZ()),
                position.getUnits());
    }

    private static double zeroIfNaN(double value) {
        return Double.isNaN(value) ? 0 : value;
    }
}
