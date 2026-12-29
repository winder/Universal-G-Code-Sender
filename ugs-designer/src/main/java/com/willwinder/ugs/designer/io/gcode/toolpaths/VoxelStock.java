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

import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.abortIfInterrupted;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.toolTipHeight;

import java.util.Arrays;

/**
 * The stock left on a rotary axis, as a grid of small cubes that are either material or cut away.
 * It is kept in the frame of {@link RotarySampling#toRotaryFrame}, with the rotary axis along X,
 * and seen from a side the way {@link RotarySampling#turn} turns the model to face the tool.
 * <p>
 * A cube is cut away when its center is inside the tool, so at most a sliver thinner than half a
 * cube is left unnoticed where the tool passed. Seen from a side a cube reaches as high as any
 * corner of it could.
 *
 * @author Joacim Breiler
 */
final class VoxelStock {
    private static final long MAX_VOXELS = 16_000_000L;

    private final double originX;
    private final double originAcross;
    private final double voxelSize;
    private final int sizeX;
    private final int sizeAcross;
    private final int words;
    private final long[] bits;
    private final double[] centers;

    private VoxelStock(double originX, double originAcross, double voxelSize, int sizeX, int sizeAcross) {
        this.originX = originX;
        this.originAcross = originAcross;
        this.voxelSize = voxelSize;
        this.sizeX = sizeX;
        this.sizeAcross = sizeAcross;
        this.words = (sizeAcross + 63) / 64;
        this.bits = new long[sizeX * sizeAcross * words];
        this.centers = new double[sizeAcross];
        for (int i = 0; i < sizeAcross; i++) {
            centers[i] = originAcross + (i + 0.5) * voxelSize;
        }
    }

    /**
     * Round stock around the rotary axis from one position along it to another. The cubes are made
     * larger than asked for where the stock would otherwise need too many of them.
     */
    static VoxelStock cylinder(double startX, double endX, double radius, double voxelSize) {
        double length = Math.max(endX - startX, 0);
        double size = voxelSize;
        while (Math.ceil(length / size) * Math.pow(Math.ceil(2 * radius / size), 2) > MAX_VOXELS) {
            size *= 1.25;
        }
        int sizeX = Math.max(1, (int) Math.ceil(length / size));
        int sizeAcross = Math.max(1, (int) Math.ceil(2 * radius / size));
        VoxelStock stock = new VoxelStock(startX, -sizeAcross * size / 2, size, sizeX, sizeAcross);
        for (int x = 0; x < sizeX; x++) {
            for (int y = 0; y < sizeAcross; y++) {
                for (int z = 0; z < sizeAcross; z++) {
                    double centerY = stock.centers[y];
                    double centerZ = stock.centers[z];
                    if (centerY * centerY + centerZ * centerZ <= radius * radius) {
                        stock.set(x, y, z);
                    }
                }
            }
        }
        return stock;
    }

    double getVoxelSize() {
        return voxelSize;
    }

    /**
     * Whether there is material at a point, in the frame of the stock before it is turned.
     */
    boolean contains(double x, double y, double z) {
        int ix = (int) Math.floor((x - originX) / voxelSize);
        int iy = (int) Math.floor((y - originAcross) / voxelSize);
        int iz = (int) Math.floor((z - originAcross) / voxelSize);
        if (ix < 0 || iy < 0 || iz < 0 || ix >= sizeX || iy >= sizeAcross || iz >= sizeAcross) {
            return false;
        }
        return (bits[index(ix, iy, iz)] & (1L << (iz & 63))) != 0;
    }

    /**
     * The material as seen from a side, to find where the tool cuts on that side line by line.
     *
     * @param angle     the angle in degrees the stock is turned to face the tool
     * @param footprint the tool, sampled in cells as large as the cubes of the stock
     */
    SideView view(double angle, double[] positions, double[] lines, RotarySampling.Footprint footprint) {
        Grid grid = Grid.covering(positions, lines, footprint.radius(), voxelSize);
        return new SideView(grid, tops(angle, grid), positions, lines, footprint);
    }

    /**
     * Cuts away the material the tool passes through on one side, where it cuts.
     *
     * @param angle     the angle in degrees the stock is turned to face the tool
     * @param heights   the height of the tool tip, by line and position
     * @param cut       where the tool cuts, by line and position
     * @param footprint the tool
     */
    void cut(double angle, double[] positions, double[] lines, double[][] heights, boolean[][] cut, RotarySampling.Footprint footprint) {
        Grid grid = Grid.covering(positions, lines, footprint.radius(), voxelSize / 2);
        float[] floors = new float[grid.columns * grid.rows];
        Arrays.fill(floors, Float.POSITIVE_INFINITY);
        // The center of a cube may be anywhere in its cell
        double margin = grid.cellSize * Math.sqrt(0.5);
        int extent = (int) Math.ceil(footprint.radius() / grid.cellSize) + 1;
        for (int line = 0; line < lines.length; line++) {
            abortIfInterrupted();
            for (int i = 0; i < positions.length; i++) {
                if (cut[line][i]) {
                    stamp(floors, grid, positions[i], lines[line], heights[line][i], footprint, margin, extent);
                }
            }
        }

        forEachVoxel(angle, grid, (index, bit, cell, height) -> {
            if (height >= floors[cell]) {
                bits[index] &= ~bit;
            }
        });
    }

    private static void stamp(float[] floors, Grid grid, double x, double y, double tip, RotarySampling.Footprint footprint, double margin, int extent) {
        int centerColumn = (int) Math.floor((x - grid.originX) / grid.cellSize);
        int centerRow = (int) Math.floor((y - grid.originY) / grid.cellSize);
        for (int row = Math.max(0, centerRow - extent); row <= Math.min(grid.rows - 1, centerRow + extent); row++) {
            double dy = grid.originY + (row + 0.5) * grid.cellSize - y;
            for (int column = Math.max(0, centerColumn - extent); column <= Math.min(grid.columns - 1, centerColumn + extent); column++) {
                double dx = grid.originX + (column + 0.5) * grid.cellSize - x;
                double reach = Math.sqrt(dx * dx + dy * dy) + margin;
                if (reach <= footprint.radius()) {
                    int cell = row * grid.columns + column;
                    floors[cell] = (float) Math.min(floors[cell], tip + footprint.lift(reach));
                }
            }
        }
    }

    private float[] tops(double angle, Grid grid) {
        float[] tops = new float[grid.columns * grid.rows];
        Arrays.fill(tops, Float.NEGATIVE_INFINITY);
        float halfDiagonal = (float) (voxelSize * Math.sqrt(0.75));
        forEachVoxel(angle, grid, (_, _, cell, height) -> tops[cell] = Math.max(tops[cell], (float) height + halfDiagonal));
        return tops;
    }

    /**
     * Visits every cube of material whose center falls in a cell of the grid, with the stock turned
     * to face the tool, see {@link RotarySampling#turn}.
     */
    private void forEachVoxel(double angle, Grid grid, VoxelVisitor visitor) {
        double sin = Math.sin(Math.toRadians(angle));
        double cos = Math.cos(Math.toRadians(angle));
        for (int x = 0; x < sizeX; x++) {
            abortIfInterrupted();
            int column = (int) Math.floor((originX + (x + 0.5) * voxelSize - grid.originX) / grid.cellSize);
            if (column < 0 || column >= grid.columns) {
                continue;
            }
            for (int y = 0; y < sizeAcross; y++) {
                double centerY = centers[y];
                int first = index(x, y, 0);
                for (int word = 0; word < words; word++) {
                    long value = bits[first + word];
                    while (value != 0) {
                        long bit = Long.lowestOneBit(value);
                        value &= ~bit;
                        double centerZ = centers[word * 64 + Long.numberOfTrailingZeros(bit)];
                        double across = centerY * cos - centerZ * sin;
                        double height = centerY * sin + centerZ * cos;
                        int row = (int) Math.floor((across - grid.originY) / grid.cellSize);
                        if (row >= 0 && row < grid.rows) {
                            visitor.visit(first + word, bit, row * grid.columns + column, height);
                        }
                    }
                }
            }
        }
    }

    private void set(int x, int y, int z) {
        bits[index(x, y, z)] |= 1L << (z & 63);
    }

    private int index(int x, int y, int z) {
        return (x * sizeAcross + y) * words + (z >> 6);
    }

    /**
     * The highest material in each cell seen from a side. As the lines are cut the material under
     * the tool is lowered to where the tool passed, so that a line does not cut what the line before
     * it on the same side has already cut away.
     * <p>
     * The stock includes the model, which the tool always keeps the stock to leave away from. Seen
     * through the cells partly under the tool the model beside it could look like material above the
     * tool, so only the cells wholly under the tool tell where there is material to cut.
     */
    static final class SideView {
        private final Grid grid;
        private final float[] tops;
        private final double[] positions;
        private final double[] lines;
        private final RotarySampling.Footprint footprint;

        private SideView(Grid grid, float[] tops, double[] positions, double[] lines, RotarySampling.Footprint footprint) {
            this.grid = grid;
            this.tops = tops;
            this.positions = positions;
            this.lines = lines;
            this.footprint = footprint;
        }

        /**
         * How low the tool tip may go without touching the material at each position along a line,
         * see {@link RotarySampling#toolTipHeight}.
         *
         * @return the heights, negative infinity where there is no material under the tool
         */
        double[] tipHeights(int line) {
            double row = (lines[line] - grid.originY) / grid.cellSize - 0.5;
            double[] heights = new double[positions.length];
            for (int i = 0; i < positions.length; i++) {
                double column = (positions[i] - grid.originX) / grid.cellSize - 0.5;
                heights[i] = toolTipHeight(tops, grid.columns, grid.rows, column, row, footprint);
            }
            return heights;
        }

        /**
         * How high the material stands above the surface of the tool, with its tip at height zero, at
         * each position along a line. Only the cells wholly under the tool count, which leaves out
         * the model beside the tool, see {@link #cut(int, double[], boolean[])}.
         *
         * @return the heights, negative infinity where there is no material wholly under the tool
         */
        double[] materialHeights(int line) {
            double row = (lines[line] - grid.originY) / grid.cellSize - 0.5;
            double radius = footprint.radius();
            int extent = (int) Math.ceil(radius / grid.cellSize) + 1;
            double[] heights = new double[positions.length];
            for (int i = 0; i < positions.length; i++) {
                double column = (positions[i] - grid.originX) / grid.cellSize - 0.5;
                double height = Double.NEGATIVE_INFINITY;
                for (int r = Math.max(0, (int) Math.floor(row) - extent); r <= Math.min(grid.rows - 1, (int) Math.ceil(row) + extent); r++) {
                    double dy = (Math.abs(r - row) + 0.5) * grid.cellSize;
                    for (int c = Math.max(0, (int) Math.floor(column) - extent); c <= Math.min(grid.columns - 1, (int) Math.ceil(column) + extent); c++) {
                        float top = tops[r * grid.columns + c];
                        if (top == Float.NEGATIVE_INFINITY || top <= height) {
                            continue;
                        }
                        double dx = (Math.abs(c - column) + 0.5) * grid.cellSize;
                        double farthest = Math.sqrt(dx * dx + dy * dy);
                        if (farthest <= radius) {
                            height = Math.max(height, top - footprint.lift(farthest));
                        }
                    }
                }
                heights[i] = height;
            }
            return heights;
        }

        /**
         * Lowers the material in the cells wholly under the tool where it cuts along a line, the
         * cells {@link #materialHeights(int)} counts. The cubes left in such a cell all have their
         * centers below the tool, so they reach no higher than half a cube above it.
         */
        void cut(int line, double[] heights, boolean[] cut) {
            double row = (lines[line] - grid.originY) / grid.cellSize - 0.5;
            double radius = footprint.radius();
            double halfDiagonal = grid.cellSize * Math.sqrt(0.75);
            int extent = (int) Math.ceil(radius / grid.cellSize) + 1;
            float[] surface = new float[tops.length];
            Arrays.fill(surface, Float.POSITIVE_INFINITY);
            for (int i = 0; i < positions.length; i++) {
                if (!cut[i]) {
                    continue;
                }
                double column = (positions[i] - grid.originX) / grid.cellSize - 0.5;
                for (int r = Math.max(0, (int) Math.floor(row) - extent); r <= Math.min(grid.rows - 1, (int) Math.ceil(row) + extent); r++) {
                    double dy = (Math.abs(r - row) + 0.5) * grid.cellSize;
                    for (int c = Math.max(0, (int) Math.floor(column) - extent); c <= Math.min(grid.columns - 1, (int) Math.ceil(column) + extent); c++) {
                        double dx = (Math.abs(c - column) + 0.5) * grid.cellSize;
                        double farthest = Math.sqrt(dx * dx + dy * dy);
                        if (farthest <= radius) {
                            int cell = r * grid.columns + c;
                            surface[cell] = (float) Math.min(surface[cell], heights[i] + footprint.lift(farthest) + halfDiagonal);
                        }
                    }
                }
            }
            for (int cell = 0; cell < tops.length; cell++) {
                tops[cell] = Math.min(tops[cell], surface[cell]);
            }
        }
    }

    private interface VoxelVisitor {
        void visit(int index, long bit, int cell, double height);
    }

    /**
     * Cells seen from a side, covering the positions and lines and as far beside them as the tool reaches.
     */
    private record Grid(double originX, double originY, double cellSize, int columns, int rows) {
        static Grid covering(double[] positions, double[] lines, double radius, double cellSize) {
            int margin = (int) Math.ceil(radius / cellSize) + 1;
            double originX = positions[0] - margin * cellSize;
            double originY = lines[0] - margin * cellSize;
            int columns = (int) Math.ceil((positions[positions.length - 1] - positions[0]) / cellSize) + 2 * margin;
            int rows = (int) Math.ceil((lines[lines.length - 1] - lines[0]) / cellSize) + 2 * margin;
            return new Grid(originX, originY, cellSize, columns, rows);
        }
    }
}
