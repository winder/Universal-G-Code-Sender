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
    private static final double MAX_CELL_SIZE = 0.25;
    private static final int CELLS_PER_TOOL_RADIUS = 6;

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
     * The cells covered by the tool, as column and row offsets from the cell under the center of the
     * tool together with how far the tool edge is lifted above the tip at that offset.
     */
    static double[][] footprint(double toolRadius, double cellSize, boolean isBall) {
        int extent = (int) Math.ceil(toolRadius / cellSize);
        List<double[]> offsets = new ArrayList<>();
        for (int row = -extent; row <= extent; row++) {
            for (int column = -extent; column <= extent; column++) {
                double distance = Math.hypot(column * cellSize, row * cellSize);
                if (distance <= toolRadius + EPSILON) {
                    double lift = isBall ? toolRadius - Math.sqrt(Math.max(0, toolRadius * toolRadius - distance * distance)) : 0;
                    offsets.add(new double[]{column, row, lift});
                }
            }
        }
        return offsets.toArray(new double[0][]);
    }

    /**
     * The lowest the tool tip can go without cutting into the model: the highest point of the model
     * under the tool, less how far the edge of a round tip is lifted above the tip.
     *
     * @return the height, or negative infinity if there is nothing of the model under the tool
     */
    static double toolTipHeight(float[] grid, int columns, int rows, double centerColumn, double centerRow, double[][] footprint) {
        double height = Double.NEGATIVE_INFINITY;
        for (double[] offset : footprint) {
            int column = (int) Math.round(centerColumn + offset[0]);
            int row = (int) Math.round(centerRow + offset[1]);
            if (column < 0 || column >= columns || row < 0 || row >= rows) {
                continue;
            }

            float surface = grid[row * columns + column];
            if (surface != Float.NEGATIVE_INFINITY) {
                height = Math.max(height, surface - offset[2]);
            }
        }
        return height;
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
