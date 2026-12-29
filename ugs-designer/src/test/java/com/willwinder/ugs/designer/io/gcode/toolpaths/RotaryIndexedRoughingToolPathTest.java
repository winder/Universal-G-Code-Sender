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

import com.willwinder.ugs.designer.entities.cuttable.IndexedSides;
import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.entities.cuttable.MeshStrategy;
import com.willwinder.ugs.designer.entities.cuttable.RotaryAxis;
import com.willwinder.ugs.designer.io.gcode.path.Segment;
import com.willwinder.ugs.designer.io.gcode.path.SegmentType;
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.ugs.designer.io.stl.StlTestFiles;
import com.willwinder.ugs.designer.model.Settings;
import com.willwinder.ugs.designer.model.toollibrary.EndmillShape;
import com.willwinder.universalgcodesender.model.Axis;
import org.junit.Test;

import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class RotaryIndexedRoughingToolPathTest {
    private static final double STOCK_RADIUS = 10;
    private static final double TOOL_RADIUS = 1;
    private static final double BLOCK_HALF_SIZE = 3;
    private static final double TOLERANCE = 0.05;

    private static Settings createSettings() {
        Settings settings = new Settings();
        settings.setMaxSpindleSpeed(10000);
        settings.setToolDiameter(2 * TOOL_RADIUS);
        settings.setToolStepOver(0.5);
        settings.setDepthPerPass(1);
        settings.setSafeHeight(5);
        return settings;
    }

    /**
     * A 20 long block centered on the rotary axis, 6 across, which looks the same from every side
     * when carved from four sides.
     */
    private static MeshModel createBlock() {
        float size = (float) BLOCK_HALF_SIZE;
        MeshModel model = new MeshModel(new StlMesh(StlTestFiles.box(0, -size, -size, 20, size, size)));
        model.setPosition(new Point2D.Double(0, 0));
        model.setRotaryAxis(RotaryAxis.A);
        model.setStockDiameter(2 * STOCK_RADIUS);
        model.setStrategy(MeshStrategy.INDEXED_ROUGHING);
        model.setIndexedSides(IndexedSides.FOUR);
        return model;
    }

    /**
     * The tool tip of each cut as the angle of the stock, the position along and across the rotary
     * axis and the height.
     */
    private static List<double[]> cuts(List<Segment> segments) {
        List<double[]> cuts = new ArrayList<>();
        double[] at = {0, 0, 0, 0};
        for (Segment segment : segments) {
            if (segment.point == null) {
                continue;
            }
            at = new double[]{segment.point.hasAxis(Axis.A) ? segment.point.getAxis(Axis.A) : at[0],
                    segment.point.hasX() ? segment.point.getX() : at[1],
                    segment.point.hasY() ? segment.point.getY() : at[2],
                    segment.point.hasZ() ? segment.point.getZ() : at[3]};
            if (segment.type == SegmentType.LINE || segment.type == SegmentType.POINT) {
                cuts.add(at);
            }
        }
        return cuts;
    }

    @Test
    public void appendGcodePath_shouldLeaveTheStockToLeaveOnTheModel() {
        MeshModel model = createBlock();

        List<Segment> segments = new RotaryIndexedRoughingToolPath(createSettings(), model).toGcodePath().getSegments();

        double stockToLeave = model.getStockToLeave();
        assertFalse("The tool should keep the stock to leave from the block", cuts(segments).stream()
                .anyMatch(cut -> cut[1] > -TOOL_RADIUS && cut[1] < 20 + TOOL_RADIUS
                        && Math.abs(cut[2]) < BLOCK_HALF_SIZE + TOOL_RADIUS + stockToLeave - TOLERANCE
                        && cut[3] < BLOCK_HALF_SIZE + stockToLeave - TOLERANCE));
    }

    @Test
    public void appendGcodePath_shouldKeepTheTaperOfTheToolFromTheSidesOfTheModel() {
        MeshModel model = createBlock();
        model.setIndexedSides(IndexedSides.TWO);
        Settings settings = createSettings();
        settings.setToolShape(EndmillShape.BALL);
        settings.setToolTaperAngle(10);

        List<Segment> segments = new RotaryIndexedRoughingToolPath(settings, model).toGcodePath().getSegments();

        double stockToLeave = model.getStockToLeave();
        List<double[]> besideTheBlock = cuts(segments).stream()
                .filter(cut -> cut[1] > 1 && cut[1] < 19 && Math.abs(cut[2]) > BLOCK_HALF_SIZE && cut[3] < BLOCK_HALF_SIZE - TOOL_RADIUS)
                .toList();
        assertFalse(besideTheBlock.isEmpty());
        assertTrue("The tool should stay further from the block the deeper it goes", besideTheBlock.stream().allMatch(cut -> {
            double toolRadiusAtTheTopOfTheBlock = TOOL_RADIUS + (BLOCK_HALF_SIZE - cut[3] - TOOL_RADIUS) * Math.tan(Math.toRadians(10));
            return Math.abs(cut[2]) - BLOCK_HALF_SIZE > toolRadiusAtTheTopOfTheBlock + stockToLeave - TOLERANCE;
        }));
    }

    @Test
    public void appendGcodePath_shouldCutInLayersOfTheDepthPerPass() {
        MeshModel model = createBlock();

        List<Segment> segments = new RotaryIndexedRoughingToolPath(createSettings(), model).toGcodePath().getSegments();

        // Above the block the tool only cuts at the height of a layer
        Set<Double> heights = cuts(segments).stream()
                .map(cut -> cut[3])
                .filter(height -> height > BLOCK_HALF_SIZE + 0.5)
                .collect(Collectors.toSet());
        assertTrue("The first layer should be a depth per pass into the stock", heights.contains(STOCK_RADIUS - 1));
        assertTrue(heights.containsAll(Set.of(8d, 7d, 6d, 5d, 4d)));
        assertFalse("The layers should be a depth per pass apart", heights.stream().anyMatch(height -> Math.abs(height - Math.rint(height)) > TOLERANCE));
    }

    @Test
    public void appendGcodePath_shouldNotCutWhereAnotherSideHasClearedTheStock() {
        MeshModel model = createBlock();

        List<Segment> segments = new RotaryIndexedRoughingToolPath(createSettings(), model).toGcodePath().getSegments();

        // Turned a quarter, the stock beside the tool there was above the block on the first side,
        // which that side cleared in its own, earlier layers
        assertFalse("The tool should not cut the air another side has left", cuts(segments).stream()
                .anyMatch(cut -> cut[0] == 90 && cut[3] < BLOCK_HALF_SIZE && cut[2] < -(BLOCK_HALF_SIZE + 2 * TOOL_RADIUS + 1)));
    }

    @Test
    public void constructor_shouldRefuseAModelWithAnotherStrategy() {
        MeshModel model = createBlock();
        model.setStrategy(MeshStrategy.INDEXED_FINISH);
        Settings settings = createSettings();

        assertThrows(IllegalArgumentException.class, () -> new RotaryIndexedRoughingToolPath(settings, model));
    }
}
