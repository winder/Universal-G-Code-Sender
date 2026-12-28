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
package com.willwinder.ugs.designer.io.gcode.toolpaths;

import com.willwinder.ugs.designer.entities.cuttable.RotaryAxis;
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.ugs.designer.model.Settings;
import com.willwinder.ugs.designer.model.toollibrary.EndmillShape;
import static com.willwinder.universalgcodesender.utils.MathUtils.clamp;

import java.util.ArrayList;
import java.util.List;

import java.util.concurrent.CancellationException;

/**
 * Samples a 3D model for the tool paths that carve it on a rotary axis. The model is handled in a
 * frame where the rotary axis runs along X, and turned the way the rotary axis turns the stock, so
 * that the model as seen by the tool is the part on top.
 *
 * @author Joacim Breiler
 */
final class RotarySampling {
    private static final double EPSILON = 1e-6;
    private static final double MIN_CELL_SIZE = 0.05;
    private static final double MAX_CELL_SIZE = 0.125;
    private static final int CELLS_PER_TOOL_RADIUS = 12;
    private static final int MAX_POINTS_PER_MOVE = 200;
    // A rise of five for each step along, about 80 degrees
    private static final double WALL_SLOPE = 5;

    private RotarySampling() {
    }

    /**
     * Moves the model so that the rotary axis runs along X, which lets both rotary axes be carved
     * the same way. Turning around the B axis is turning around X in this frame, and machine X is
     * the negated Y of this frame.
     */
    static StlMesh toRotaryFrame(StlMesh mesh, RotaryAxis rotaryAxis) {
        if (rotaryAxis == RotaryAxis.A) {
            return mesh;
        }

        return mesh.transform(vertex -> {
            double x = vertex[0];
            vertex[0] = vertex[1];
            vertex[1] = -x;
        });
    }

    /**
     * Turns the model the way the rotary axis turns the stock, so that the part of the model facing
     * the tool ends up on top.
     */
    static void turn(float[] coordinates, float[] turned, double radians) {
        float sin = (float) Math.sin(radians);
        float cos = (float) Math.cos(radians);
        for (int i = 0; i < coordinates.length; i += 3) {
            float y = coordinates[i + 1];
            float z = coordinates[i + 2];
            turned[i] = coordinates[i];
            turned[i + 1] = y * cos - z * sin;
            turned[i + 2] = y * sin + z * cos;
        }
    }

    /**
     * The size of the cells the model is sampled in, fine enough to follow the shape of the tool.
     */
    static double cellSize(double toolRadius) {
        return clamp(toolRadius / CELLS_PER_TOOL_RADIUS, MIN_CELL_SIZE, MAX_CELL_SIZE);
    }

    /**
     * The shape of the tool as the model is sampled for it, see {@link Footprint}.
     */
    static Footprint footprint(Settings settings, double cellSize) {
        double toolRadius = Math.max(0, settings.getToolDiameter() / 2);
        double coneSlope = 1 / Math.tan(Math.toRadians(settings.getVBitAngle() / 2));
        return new Footprint(toolRadius, settings.getToolShape(), coneSlope, cellSize);
    }

    /**
     * The lowest the tool tip can go without cutting into the model: the highest point of the model
     * under the tool, less how far the edge of the tool is lifted above the tip there. Each cell
     * counts at its point nearest the center of the tool, as the model may reach anywhere in it.
     *
     * @param centerColumn the column of the tool center, where the center of a cell is at its index
     * @param centerRow    the row of the tool center, where the center of a cell is at its index
     * @return the height, or negative infinity if there is nothing of the model under the tool
     */
    static double toolTipHeight(float[] grid, int columns, int rows, double centerColumn, double centerRow, Footprint footprint) {
        double extent = footprint.radius() / footprint.cellSize() + 0.5;
        int firstColumn = Math.max(0, (int) Math.ceil(centerColumn - extent));
        int lastColumn = Math.min(columns - 1, (int) Math.floor(centerColumn + extent));
        int firstRow = Math.max(0, (int) Math.ceil(centerRow - extent));
        int lastRow = Math.min(rows - 1, (int) Math.floor(centerRow + extent));
        double height = Double.NEGATIVE_INFINITY;
        for (int row = firstRow; row <= lastRow; row++) {
            double dy = Math.max(0, Math.abs(row - centerRow) - 0.5) * footprint.cellSize();
            for (int column = firstColumn; column <= lastColumn; column++) {
                float surface = grid[row * columns + column];
                if (surface == Float.NEGATIVE_INFINITY || surface <= height) {
                    continue;
                }

                double dx = Math.max(0, Math.abs(column - centerColumn) - 0.5) * footprint.cellSize();
                double distance = Math.sqrt(dx * dx + dy * dy);
                if (distance <= footprint.radius() + EPSILON) {
                    height = Math.max(height, surface - footprint.lift(distance));
                }
            }
        }
        return height;
    }

    /**
     * The tool as seen from below: how far its edge is lifted above the tip at a distance from its
     * center, not at all for a flat tool, along a quarter circle for a ball and along the cone of a
     * V-bit.
     *
     * @param coneSlope how much the cone of a V-bit rises for each step out from its center
     * @param cellSize  the size of the cells the model is sampled in
     */
    record Footprint(double radius, EndmillShape shape, double coneSlope, double cellSize) {
        double lift(double distance) {
            return switch (shape) {
                case BALL -> radius - Math.sqrt(Math.max(0, radius * radius - distance * distance));
                case V_BIT -> Math.min(distance, radius) * coneSlope;
                default -> 0;
            };
        }
    }

    /**
     * How far apart to sample the model along a line: as finely as the model is sampled, so that a
     * straight move between two samples does not cut into the model, and twice as finely for the
     * point of a V-bit, which follows the model closely.
     */
    static double positionStep(Settings settings, double cellSize) {
        return settings.getToolShape() == EndmillShape.V_BIT ? cellSize / 2 : cellSize;
    }

    /**
     * The path of the tool tip along a line, from the first to the last position, given how low the
     * tip may go at each position. Where the height changes more steeply than a wall between two
     * positions the tool never goes below either of them: it rises before moving towards the higher
     * position or moves before going down to the lower one, so it does not cut the corner of the
     * wall between them. Points that lie within the
     * tolerance of a straight move, above or below it, are left out.
     *
     * @return the points of the path as the position along the line and the height of the tip
     */
    static List<double[]> surfacePath(double[] positions, double[] heights, int first, int last, double tolerance) {
        int direction = last >= first ? 1 : -1;
        List<double[]> points = new ArrayList<>();
        for (int i = first; ; i += direction) {
            points.add(new double[]{positions[i], heights[i]});
            if (i == last) {
                break;
            }
            int next = i + direction;
            boolean isWall = Math.abs(heights[next] - heights[i]) > WALL_SLOPE * Math.abs(positions[next] - positions[i]);
            if (isWall && heights[next] > heights[i]) {
                points.add(new double[]{positions[i], heights[next]});
            } else if (isWall) {
                points.add(new double[]{positions[next], heights[i]});
            }
        }

        List<double[]> path = new ArrayList<>();
        path.add(points.getFirst());
        int start = 0;
        while (start < points.size() - 1) {
            int end = start + 1;
            while (end + 1 < points.size() && end + 1 - start <= MAX_POINTS_PER_MOVE && isWithinTolerance(points, start, end + 1, tolerance)) {
                end++;
            }
            path.add(points.get(end));
            start = end;
        }
        return path;
    }

    private static boolean isWithinTolerance(List<double[]> points, int start, int end, double tolerance) {
        double[] from = points.get(start);
        double[] to = points.get(end);
        if (from[0] == to[0]) {
            return false;
        }
        for (int i = start + 1; i < end; i++) {
            double[] point = points.get(i);
            double height = from[1] + (to[1] - from[1]) * (point[0] - from[0]) / (to[0] - from[0]);
            if (Math.abs(height - point[1]) > tolerance) {
                return false;
            }
        }
        return true;
    }

    /**
     * Evenly spaced positions from the start to the end, both included, at most the step apart.
     */
    static double[] positions(double start, double end, double step) {
        int count = Math.max(1, (int) Math.ceil((end - start) / step)) + 1;
        double[] positions = new double[count];
        for (int i = 0; i < count; i++) {
            positions[i] = start + (end - start) * i / (count - 1);
        }
        return positions;
    }

    static void abortIfInterrupted() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("G-code generation was interrupted");
        }
    }
}
