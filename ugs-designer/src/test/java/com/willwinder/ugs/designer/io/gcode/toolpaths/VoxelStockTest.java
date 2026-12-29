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

import com.willwinder.ugs.designer.model.toollibrary.EndmillShape;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VoxelStockTest {
    private static final double STOCK_RADIUS = 10;
    private static final double VOXEL_SIZE = 0.5;
    private static final RotarySampling.Footprint TOOL = new RotarySampling.Footprint(1.5, EndmillShape.UPCUT, 0, VOXEL_SIZE);
    private static final double[] POSITIONS = RotarySampling.positions(0, 20, 0.25);
    private static final double[] LINES = RotarySampling.positions(-STOCK_RADIUS, STOCK_RADIUS, 1);

    private static VoxelStock createStock() {
        return VoxelStock.cylinder(-1.5, 21.5, STOCK_RADIUS, VOXEL_SIZE);
    }

    private static double[][] filled(double[] lines, double value) {
        double[][] values = new double[lines.length][POSITIONS.length];
        for (double[] row : values) {
            Arrays.fill(row, value);
        }
        return values;
    }

    private static boolean[][] everywhere(double[] lines) {
        boolean[][] cut = new boolean[lines.length][POSITIONS.length];
        for (boolean[] row : cut) {
            Arrays.fill(row, true);
        }
        return cut;
    }

    @Test
    public void cylinder_shouldFillTheRoundStock() {
        VoxelStock stock = createStock();

        boolean inside = stock.contains(10, 6, 7);
        boolean outside = stock.contains(10, 8, 7);

        assertTrue(inside);
        assertFalse(outside);
    }

    @Test
    public void cut_shouldRemoveTheMaterialAboveTheTool() {
        VoxelStock stock = createStock();

        stock.cut(0, POSITIONS, LINES, filled(LINES, 5), everywhere(LINES), TOOL);

        assertFalse(stock.contains(10, 0, 6));
        assertTrue(stock.contains(10, 0, 4));
    }

    @Test
    public void cut_shouldRemoveTheMaterialOnTheSideTheStockIsTurnedTo() {
        VoxelStock stock = createStock();

        stock.cut(90, POSITIONS, LINES, filled(LINES, 5), everywhere(LINES), TOOL);

        assertFalse(stock.contains(10, 6, 0));
        assertTrue(stock.contains(10, 0, 6));
    }

    @Test
    public void view_shouldSeeWhatAnotherSideHasCutAway() {
        VoxelStock stock = createStock();
        stock.cut(0, POSITIONS, LINES, filled(LINES, 5), everywhere(LINES), TOOL);

        double[] stockOnTheCutSide = stock.view(90, POSITIONS, new double[]{-8}, TOOL).tipHeights(0);
        double[] stockOnTheOtherSide = stock.view(90, POSITIONS, new double[]{8}, TOOL).tipHeights(0);

        assertEquals(Double.NEGATIVE_INFINITY, stockOnTheCutSide[40], 0);
        assertTrue(stockOnTheOtherSide[40] > 5);
    }

    @Test
    public void cut_shouldLowerTheMaterialWhollyUnderTheTool() {
        VoxelStock stock = createStock();
        double[] lines = {0};
        VoxelStock.SideView view = stock.view(0, POSITIONS, lines, TOOL);

        view.cut(0, filled(lines, 5)[0], everywhere(lines)[0]);
        double[] heights = view.materialHeights(0);

        assertEquals(5 + VOXEL_SIZE * Math.sqrt(0.75), heights[40], 0.001);
    }

    @Test
    public void materialHeights_shouldOnlyCountTheMaterialWhollyUnderTheTool() {
        VoxelStock stock = createStock();
        double[] cutLines = RotarySampling.positions(-STOCK_RADIUS, -0.5, VOXEL_SIZE);
        stock.cut(0, POSITIONS, cutLines, filled(cutLines, -STOCK_RADIUS), everywhere(cutLines), TOOL);
        VoxelStock.SideView view = stock.view(0, POSITIONS, new double[]{-0.5}, TOOL);

        double[] tipHeights = view.tipHeights(0);
        double[] materialHeights = view.materialHeights(0);

        assertTrue("The material at the edge of the tool should keep it from going down", tipHeights[40] > 9);
        assertEquals("No material is wholly under the tool", Double.NEGATIVE_INFINITY, materialHeights[40], 0);
    }
}
