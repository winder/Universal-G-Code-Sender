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
import com.willwinder.ugs.designer.io.stl.StlDepthMapRasterizer;
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.ugs.designer.model.Settings;
import com.willwinder.ugs.designer.model.toollibrary.EndmillShape;
import static com.willwinder.universalgcodesender.utils.MathUtils.clamp;

import java.util.ArrayList;
import java.util.Arrays;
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
    // Going a little past the center lets the cuts from opposite sides overlap instead of leaving a ridge there
    static final double PAST_CENTER = 1;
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
     * The shape of the tool as the model is sampled for it, see {@link Footprint}. A tapered tool
     * is as wide as it gets at the depth it goes into the stock.
     *
     * @param depth how far into the stock the tool tip goes at most
     */
    static Footprint footprint(Settings settings, double cellSize, double depth) {
        double toolRadius = Math.max(0, settings.getToolDiameter() / 2);
        double coneSlope = 1 / Math.tan(Math.toRadians(settings.getVBitAngle() / 2));
        double taperAngle = settings.getToolShape().supportsTaper() ? Math.toRadians(settings.getToolTaperAngle()) : 0;
        if (taperAngle <= 0 || toolRadius <= 0) {
            return new Footprint(toolRadius, settings.getToolShape(), coneSlope, cellSize);
        }

        double radius = toolRadius + Math.max(0, depth) * Math.tan(taperAngle);
        return new Footprint(radius, settings.getToolShape(), coneSlope, cellSize, Taper.of(toolRadius, 1 / Math.tan(taperAngle)));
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
        return toolTipHeight(grid, columns, firstColumn, lastColumn, firstRow, lastRow, centerColumn, centerRow, footprint, Double.NEGATIVE_INFINITY);
    }

    /**
     * Raises the height of the tool tip to clear the model in some of the cells under the tool.
     */
    private static double toolTipHeight(float[] grid, int columns, int firstColumn, int lastColumn, int firstRow, int lastRow,
                                        double centerColumn, double centerRow, Footprint footprint, double lowest) {
        double height = lowest;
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
     * The model seen from above as the highest surface in each cell, see
     * {@link StlDepthMapRasterizer#sampleHeights}. The highest surface in each block of cells is
     * kept as well. Far from its center a tapered tool only touches the model where it stands much
     * higher than under the tip, so most of the cells under a wide tool can be passed over a block
     * at a time.
     */
    static final class HeightField {
        private static final int BLOCK_SIZE = 8;

        private final float[] heights;
        private final int columns;
        private final int rows;
        private final float[] blockHeights;
        private final int blockColumns;

        HeightField(float[] heights, int columns, int rows) {
            this.heights = heights;
            this.columns = columns;
            this.rows = rows;
            this.blockColumns = (columns + BLOCK_SIZE - 1) / BLOCK_SIZE;
            this.blockHeights = new float[blockColumns * ((rows + BLOCK_SIZE - 1) / BLOCK_SIZE)];
            Arrays.fill(blockHeights, Float.NEGATIVE_INFINITY);
            for (int row = 0; row < rows; row++) {
                for (int column = 0; column < columns; column++) {
                    int block = (row / BLOCK_SIZE) * blockColumns + column / BLOCK_SIZE;
                    blockHeights[block] = Math.max(blockHeights[block], heights[row * columns + column]);
                }
            }
        }

        /**
         * The lowest the tool tip can go without cutting into the model, see
         * {@link RotarySampling#toolTipHeight}.
         */
        double toolTipHeight(double centerColumn, double centerRow, Footprint footprint) {
            double extent = footprint.radius() / footprint.cellSize() + 0.5;
            int firstColumn = Math.max(0, (int) Math.ceil(centerColumn - extent));
            int lastColumn = Math.min(columns - 1, (int) Math.floor(centerColumn + extent));
            int firstRow = Math.max(0, (int) Math.ceil(centerRow - extent));
            int lastRow = Math.min(rows - 1, (int) Math.floor(centerRow + extent));
            if (firstColumn > lastColumn || firstRow > lastRow) {
                return Double.NEGATIVE_INFINITY;
            }

            Window window = new Window(firstColumn, lastColumn, firstRow, lastRow, centerColumn, centerRow);
            // The model under the tip most often decides the height, which lets the blocks further out be passed over
            int centerBlockColumn = (int) clamp(Math.round(centerColumn), firstColumn, lastColumn) / BLOCK_SIZE;
            int centerBlockRow = (int) clamp(Math.round(centerRow), firstRow, lastRow) / BLOCK_SIZE;
            double height = toolTipHeight(centerBlockColumn, centerBlockRow, window, footprint, Double.NEGATIVE_INFINITY);
            for (int blockRow = firstRow / BLOCK_SIZE; blockRow <= lastRow / BLOCK_SIZE; blockRow++) {
                for (int blockColumn = firstColumn / BLOCK_SIZE; blockColumn <= lastColumn / BLOCK_SIZE; blockColumn++) {
                    height = toolTipHeight(blockColumn, blockRow, window, footprint, height);
                }
            }
            return height;
        }

        private double toolTipHeight(int blockColumn, int blockRow, Window window, Footprint footprint, double lowest) {
            float highest = blockHeights[blockRow * blockColumns + blockColumn];
            if (highest == Float.NEGATIVE_INFINITY || highest <= lowest) {
                return lowest;
            }

            int firstColumn = Math.max(window.firstColumn, blockColumn * BLOCK_SIZE);
            int lastColumn = Math.min(window.lastColumn, (blockColumn + 1) * BLOCK_SIZE - 1);
            int firstRow = Math.max(window.firstRow, blockRow * BLOCK_SIZE);
            int lastRow = Math.min(window.lastRow, (blockRow + 1) * BLOCK_SIZE - 1);
            double dx = Math.max(0, Math.max(firstColumn - window.centerColumn, window.centerColumn - lastColumn) - 0.5) * footprint.cellSize();
            double dy = Math.max(0, Math.max(firstRow - window.centerRow, window.centerRow - lastRow) - 0.5) * footprint.cellSize();
            double nearest = Math.sqrt(dx * dx + dy * dy);
            if (nearest > footprint.radius() + EPSILON || highest - footprint.lift(nearest) <= lowest) {
                return lowest;
            }
            return RotarySampling.toolTipHeight(heights, columns, firstColumn, lastColumn, firstRow, lastRow,
                    window.centerColumn, window.centerRow, footprint, lowest);
        }

        private record Window(int firstColumn, int lastColumn, int firstRow, int lastRow, double centerColumn, double centerRow) {
        }
    }

    /**
     * The tool as seen from below: how far its edge is lifted above the tip at a distance from its
     * center, not at all for a flat tool, along a quarter circle for a ball and along the cone of a
     * V-bit. A tapered ball goes on from its round tip along the cone of its taper.
     *
     * @param radius    how far from its center the tool reaches
     * @param coneSlope how much the cone of a V-bit rises for each step out from its center
     * @param cellSize  the size of the cells the model is sampled in
     * @param taper     the taper of a tapered ball, or null for a straight tool
     */
    record Footprint(double radius, EndmillShape shape, double coneSlope, double cellSize, Taper taper) {
        Footprint(double radius, EndmillShape shape, double coneSlope, double cellSize) {
            this(radius, shape, coneSlope, cellSize, null);
        }

        double lift(double distance) {
            return switch (shape) {
                case BALL -> taper == null ? ballLift(radius, distance) : taper.lift(distance);
                case V_BIT -> Math.min(distance, radius) * coneSlope;
                default -> 0;
            };
        }

        /**
         * The radius of the tip of the tool, which a tapered tool is wider than further up.
         */
        double tipRadius() {
            return taper == null ? radius : taper.tipRadius;
        }

        /**
         * The tool made larger all around, which keeps the tool that far from what it is sampled
         * against once its tip is lifted as much, or by the slant of the cone for a V-bit.
         */
        Footprint grown(double by) {
            return new Footprint(radius + by, shape, coneSlope, cellSize, taper == null ? null : Taper.of(taper.tipRadius + by, taper.slope));
        }

        private static double ballLift(double radius, double distance) {
            return radius - Math.sqrt(Math.max(0, radius * radius - distance * distance));
        }
    }

    /**
     * The cone of a tapered ball, which goes on from where it touches the round tip.
     *
     * @param slope     how much the cone rises for each step out from the center of the tool
     * @param start     how far from the center of the tool the cone takes over from the round tip
     * @param startLift how far above the tip the cone takes over
     */
    record Taper(double tipRadius, double slope, double start, double startLift) {
        static Taper of(double tipRadius, double slope) {
            double slant = Math.sqrt(1 + slope * slope);
            return new Taper(tipRadius, slope, tipRadius * slope / slant, tipRadius * (1 - 1 / slant));
        }

        double lift(double distance) {
            return distance <= start ? Footprint.ballLift(tipRadius, distance) : startLift + (distance - start) * slope;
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
     * How low the tool tip may go without touching the model, seen from above, at each position
     * along the rotary axis on each line across it, see {@link #toolTipHeight}.
     *
     * @return the heights by line and position, negative infinity where nothing of the model is under the tool
     */
    static double[][] tipHeights(StlMesh mesh, double[] positions, double[] lines, Footprint footprint) {
        double cellSize = footprint.cellSize();
        int margin = (int) Math.ceil(footprint.radius() / cellSize) + 1;
        double originX = positions[0] - margin * cellSize;
        double originY = lines[0] - margin * cellSize;
        int columns = (int) Math.ceil((positions[positions.length - 1] - positions[0]) / cellSize) + 2 * margin;
        int rows = (int) Math.ceil((lines[lines.length - 1] - lines[0]) / cellSize) + 2 * margin;
        HeightField field = new HeightField(StlDepthMapRasterizer.sampleHeights(mesh.getCoordinates(), originX, originY, cellSize, columns, rows), columns, rows);

        double[][] heights = new double[lines.length][positions.length];
        for (int line = 0; line < lines.length; line++) {
            abortIfInterrupted();
            double row = (lines[line] - originY) / cellSize - 0.5;
            for (int i = 0; i < positions.length; i++) {
                double column = (positions[i] - originX) / cellSize - 0.5;
                heights[line][i] = field.toolTipHeight(column, row, footprint);
            }
        }
        return heights;
    }

    /**
     * The highest the round stock reaches under a tool held above it at a distance across the
     * rotary axis, which is where the side of the stock nearest the rotary axis is.
     */
    static double stockTopUnderTool(double across, double stockRadius, double toolRadius) {
        double nearest = Math.max(0, Math.abs(across) - toolRadius);
        return Math.sqrt(Math.max(0, stockRadius * stockRadius - nearest * nearest));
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
