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
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RotaryIndexedToolPathTest {
    private static final double STOCK_RADIUS = 15;
    private static final double TOOL_RADIUS = 1;
    private static final double TOLERANCE = 0.05;

    private static Settings createSettings() {
        Settings settings = new Settings();
        settings.setMaxSpindleSpeed(10000);
        settings.setToolDiameter(2 * TOOL_RADIUS);
        settings.setToolStepOver(0.5);
        settings.setDepthPerPass(2);
        settings.setSafeHeight(5);
        return settings;
    }

    /**
     * Two 20 long blocks on either side of the rotary axis, with a gap between them that a tool
     * pointing at the rotary axis cannot carve the sides of. Centered on the rotary axis they lie
     * from -10 to -4 and from 7 to 10 across it.
     */
    private static MeshModel createBlocks(RotaryAxis rotaryAxis) {
        float[] first;
        float[] second;
        if (rotaryAxis == RotaryAxis.A) {
            first = StlTestFiles.box(0, -12, -3, 20, -6, 3);
            second = StlTestFiles.box(0, 5, -3, 20, 8, 3);
        } else {
            // Across the B axis is along negative X
            first = StlTestFiles.box(6, 0, -3, 12, 20, 3);
            second = StlTestFiles.box(-8, 0, -3, -5, 20, 3);
        }
        float[] coordinates = new float[first.length + second.length];
        System.arraycopy(first, 0, coordinates, 0, first.length);
        System.arraycopy(second, 0, coordinates, first.length, second.length);

        MeshModel model = new MeshModel(new StlMesh(coordinates));
        model.setPosition(new Point2D.Double(0, 0));
        model.setRotaryAxis(rotaryAxis);
        model.setStockDiameter(2 * STOCK_RADIUS);
        model.setStrategy(MeshStrategy.INDEXED_FINISH);
        model.setIndexedSides(IndexedSides.FOUR);
        return model;
    }

    /**
     * Two blocks one after the other along the rotary axis, from 0 to 6.2 and from 14 to 20, with a
     * gap between them. Centered on the rotary axis they lie from -3 to 3 across it.
     */
    private static MeshModel createBlocksAlongTheAxis() {
        float[] first = StlTestFiles.box(0, -12, -3, 6.2f, -6, 3);
        float[] second = StlTestFiles.box(14, -12, -3, 20, -6, 3);
        float[] coordinates = new float[first.length + second.length];
        System.arraycopy(first, 0, coordinates, 0, first.length);
        System.arraycopy(second, 0, coordinates, first.length, second.length);
        MeshModel model = new MeshModel(new StlMesh(coordinates));
        model.setPosition(new Point2D.Double(0, 0));
        model.setRotaryAxis(RotaryAxis.A);
        model.setStockDiameter(2 * STOCK_RADIUS);
        model.setStrategy(MeshStrategy.INDEXED_FINISH);
        model.setIndexedSides(IndexedSides.TWO);
        return model;
    }

    /**
     * A 20 long round bar of the given radius around the rotary axis.
     */
    private static MeshModel createCylinder(double radius, IndexedSides sides) {
        MeshModel model = new MeshModel(new StlMesh(StlTestFiles.cylinderAlongX(20, (float) radius, 360)));
        model.setPosition(new Point2D.Double(0, 0));
        model.setRotaryAxis(RotaryAxis.A);
        model.setStockDiameter(2 * STOCK_RADIUS);
        model.setStrategy(MeshStrategy.INDEXED_FINISH);
        model.setIndexedSides(sides);
        return model;
    }

    private static Settings createBallSettings() {
        Settings settings = createSettings();
        settings.setToolShape(EndmillShape.BALL);
        settings.setToolStepOver(0.1);
        return settings;
    }

    /**
     * How far the ball of the tool is from a round bar around the rotary axis at its nearest, for
     * each ten degrees around the bar, among the cuts away from the ends of the bar.
     */
    private static double[] distancesToCylinder(List<double[]> tipPath, double radius) {
        double[] distances = new double[36];
        Arrays.fill(distances, Double.POSITIVE_INFINITY);
        for (double[] tip : tipPath) {
            if (tip[1] < 2 || tip[1] > 18) {
                continue;
            }
            double centerHeight = tip[3] + TOOL_RADIUS;
            double degrees = Math.toDegrees(Math.atan2(centerHeight, tip[2])) + tip[0];
            int sector = (int) Math.floor(((degrees % 360) + 360) % 360 / 10);
            distances[sector] = Math.min(distances[sector], Math.hypot(tip[2], centerHeight) - TOOL_RADIUS - radius);
        }
        return distances;
    }

    /**
     * How far the tool center is from one of the blocks along the rotary axis, seen from above.
     */
    private static double distanceToBlock(double[] tip, double start, double end) {
        double along = Math.max(0, Math.max(start - tip[1], tip[1] - end));
        double across = Math.max(0, Math.abs(tip[2]) - 3);
        return Math.hypot(along, across);
    }

    /**
     * Where the tool tip passes while cutting on an A axis, every 0.05 along each cut, as the angle
     * of the stock, the position along and across the rotary axis and the height.
     */
    private static List<double[]> tipPath(List<Segment> segments) {
        List<double[]> path = new ArrayList<>();
        double[] at = {0, 0, 0, 0};
        for (Segment segment : segments) {
            if (segment.point == null) {
                continue;
            }
            double[] next = {segment.point.hasAxis(Axis.A) ? segment.point.getAxis(Axis.A) : at[0],
                    segment.point.hasX() ? segment.point.getX() : at[1],
                    segment.point.hasY() ? segment.point.getY() : at[2],
                    segment.point.hasZ() ? segment.point.getZ() : at[3]};
            if (segment.type == SegmentType.LINE || segment.type == SegmentType.POINT) {
                double length = Math.hypot(Math.hypot(next[1] - at[1], next[2] - at[2]), next[3] - at[3]);
                int steps = Math.max(1, (int) Math.ceil(length / 0.05));
                for (int step = 1; step <= steps; step++) {
                    double t = (double) step / steps;
                    path.add(new double[]{next[0], at[1] + (next[1] - at[1]) * t, at[2] + (next[2] - at[2]) * t, at[3] + (next[3] - at[3]) * t});
                }
            }
            at = next;
        }
        return path;
    }

    /**
     * The tool tip of each cut as the angle of the stock, the position along and across the rotary
     * axis and the height.
     */
    private static List<double[]> cuts(List<Segment> segments, RotaryAxis rotaryAxis) {
        List<double[]> cuts = new ArrayList<>();
        double x = 0;
        double y = 0;
        double z = 0;
        double angle = 0;
        Axis angleAxis = rotaryAxis == RotaryAxis.A ? Axis.A : Axis.B;
        for (Segment segment : segments) {
            if (segment.point == null) {
                continue;
            }
            x = segment.point.hasX() ? segment.point.getX() : x;
            y = segment.point.hasY() ? segment.point.getY() : y;
            z = segment.point.hasZ() ? segment.point.getZ() : z;
            angle = segment.point.hasAxis(angleAxis) ? segment.point.getAxis(angleAxis) : angle;
            if (segment.type == SegmentType.LINE || segment.type == SegmentType.POINT) {
                double along = rotaryAxis == RotaryAxis.A ? x : y;
                double across = rotaryAxis == RotaryAxis.A ? y : -x;
                cuts.add(new double[]{angle, along, across, z});
            }
        }
        return cuts;
    }

    /**
     * Whether the center of the tool, from its tip up out of the stock, passes through the blocks,
     * with the stock turned back to where the model is placed.
     */
    private static boolean cutsIntoBlocks(double[] cut) {
        double radians = Math.toRadians(cut[0]);
        for (double height = cut[3]; height < STOCK_RADIUS; height += 0.25) {
            double across = cut[2] * Math.cos(radians) + height * Math.sin(radians);
            double modelHeight = -cut[2] * Math.sin(radians) + height * Math.cos(radians);
            boolean insideAcross = (across > -10 + TOLERANCE && across < -4 - TOLERANCE)
                    || (across > 7 + TOLERANCE && across < 10 - TOLERANCE);
            if (cut[1] > TOLERANCE && cut[1] < 20 - TOLERANCE && insideAcross && Math.abs(modelHeight) < 3 - TOLERANCE) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the cone of a V-bit at a cut on the first side passes through the blocks.
     */
    private static boolean vBitCutsIntoBlocks(double[] cut, double angle) {
        if (cut[0] != 0) {
            return false;
        }
        double coneSlope = 1 / Math.tan(Math.toRadians(angle / 2));
        for (double offset = -TOOL_RADIUS; offset <= TOOL_RADIUS; offset += 0.05) {
            double across = cut[2] + offset;
            double coneHeight = cut[3] + Math.abs(offset) * coneSlope;
            boolean insideAcross = (across > -10 + TOLERANCE && across < -4 - TOLERANCE)
                    || (across > 7 + TOLERANCE && across < 10 - TOLERANCE);
            if (cut[1] > TOLERANCE && cut[1] < 20 - TOLERANCE && insideAcross && coneHeight < 3 - TOLERANCE) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void appendGcodePath_shouldCarveFromEachSide() {
        MeshModel model = createBlocks(RotaryAxis.A);

        List<Segment> segments = new RotaryIndexedToolPath(createSettings(), model).toGcodePath().getSegments();

        Set<Double> angles = new TreeSet<>();
        cuts(segments, RotaryAxis.A).forEach(cut -> angles.add(cut[0]));
        assertEquals(Set.of(0d, 90d, 180d, 270d), angles);
    }

    @Test
    public void appendGcodePath_shouldCarveFromOppositeSidesWithTwoSides() {
        MeshModel model = createBlocks(RotaryAxis.A);
        model.setIndexedSides(IndexedSides.TWO);

        List<Segment> segments = new RotaryIndexedToolPath(createSettings(), model).toGcodePath().getSegments();

        Set<Double> angles = new TreeSet<>();
        cuts(segments, RotaryAxis.A).forEach(cut -> angles.add(cut[0]));
        assertEquals(Set.of(0d, 180d), angles);
        assertFalse("The tool should never cut into the blocks", cuts(segments, RotaryAxis.A).stream().anyMatch(RotaryIndexedToolPathTest::cutsIntoBlocks));
    }

    @Test
    public void appendGcodePath_shouldReachBetweenTheBlocksWithoutCuttingIntoThem() {
        MeshModel model = createBlocks(RotaryAxis.A);
        Settings settings = createSettings();
        settings.setToolStepOver(0.1);

        List<Segment> segments = new RotaryIndexedToolPath(settings, model).toGcodePath().getSegments();

        List<double[]> cuts = cuts(segments, RotaryAxis.A);
        assertFalse("The tool should never cut into the blocks", cuts.stream().anyMatch(RotaryIndexedToolPathTest::cutsIntoBlocks));
        assertTrue("The tool should go down beside the inner sides of the blocks",
                cuts.stream().anyMatch(cut -> cut[0] == 0 && cut[3] < 1 && Math.abs(cut[2] - (7 - TOOL_RADIUS)) < 0.5));
    }

    @Test
    public void appendGcodePath_shouldLeaveTheSidesOfTheModelToTheSidesFacingThem() {
        MeshModel model = createCylinder(10, IndexedSides.FOUR);

        List<Segment> segments = new RotaryIndexedToolPath(createBallSettings(), model).toGcodePath().getSegments();

        List<double[]> cuts = cuts(segments, RotaryAxis.A);
        assertTrue("The tool should not go down along the sides of the bar",
                cuts.stream().allMatch(cut -> cut[3] > 4 && Math.abs(cut[2]) < 9.5));
    }

    @Test
    public void appendGcodePath_shouldCarveAllAroundTheModelWhenLeavingItsSidesToOtherSides() {
        MeshModel model = createCylinder(10, IndexedSides.FOUR);

        List<Segment> segments = new RotaryIndexedToolPath(createBallSettings(), model).toGcodePath().getSegments();

        double[] distances = distancesToCylinder(tipPath(segments), 10);
        assertTrue("The tool should touch the bar all the way around", Arrays.stream(distances).allMatch(distance -> distance < TOLERANCE));
        assertTrue("The tool should never cut into the bar", Arrays.stream(distances).allMatch(distance -> distance > -TOLERANCE));
    }

    @Test
    public void appendGcodePath_shouldCarveTheSidesOfTheModelWithTwoSides() {
        MeshModel model = createCylinder(10, IndexedSides.TWO);

        List<Segment> segments = new RotaryIndexedToolPath(createBallSettings(), model).toGcodePath().getSegments();

        double[] distances = distancesToCylinder(tipPath(segments), 10);
        assertTrue("The tool should come down along the sides of the bar", Arrays.stream(distances).allMatch(distance -> distance < 2 * TOLERANCE));
    }

    @Test
    public void appendGcodePath_shouldKeepTheTaperOfTheToolFromTheSidesOfTheModel() {
        MeshModel model = createBlocks(RotaryAxis.A);
        model.setIndexedSides(IndexedSides.TWO);
        Settings settings = createBallSettings();
        settings.setToolTaperAngle(10);

        List<Segment> segments = new RotaryIndexedToolPath(settings, model).toGcodePath().getSegments();

        // Beside the inner side of the first block, which ends 4 from the rotary axis and is 3 high
        List<double[]> besideTheBlock = cuts(segments, RotaryAxis.A).stream()
                .filter(cut -> cut[0] == 0 && cut[2] > -4 && cut[2] < 0 && cut[3] < 3 - TOOL_RADIUS)
                .toList();
        assertTrue("The tool should go down beside the block", besideTheBlock.stream().anyMatch(cut -> cut[3] < 0));
        assertTrue("The tool should stay further from the block the deeper it goes", besideTheBlock.stream().allMatch(cut -> {
            double toolRadiusAtTheTopOfTheBlock = TOOL_RADIUS + (3 - cut[3] - TOOL_RADIUS) * Math.tan(Math.toRadians(10));
            return cut[2] + 4 > toolRadiusAtTheTopOfTheBlock - TOLERANCE;
        }));
    }

    @Test
    public void appendGcodePath_shouldLiftOverTheStockClearedByTheRoughing() {
        MeshModel model = createBlocks(RotaryAxis.A);

        List<Segment> segments = new RotaryIndexedToolPath(createSettings(), model).toGcodePath().getSegments();

        assertFalse("The tool should not run along the bottom far from the blocks",
                cuts(segments, RotaryAxis.A).stream().anyMatch(cut -> cut[0] == 0 && cut[3] < 1 && cut[2] > 0 && cut[2] < 3));
    }

    @Test
    public void appendGcodePath_shouldTravelOverGapsAlongTheAxisJustAboveTheModel() {
        MeshModel model = createBlocksAlongTheAxis();
        Settings settings = createSettings();
        settings.setPlungeSpeed(10000);

        List<Segment> segments = new RotaryIndexedToolPath(settings, model).toGcodePath().getSegments();

        assertTrue("The tool should travel along the axis over the gap below the stock surface", segments.stream()
                .anyMatch(segment -> segment.type == SegmentType.MOVE && segment.point != null && segment.point.hasX() && segment.point.hasZ()
                        && segment.point.getX() > 6 && segment.point.getX() < 14 && segment.point.getZ() < STOCK_RADIUS));
    }

    @Test
    public void appendGcodePath_shouldFollowTheModelOverGapsWhenThatIsFasterThanPlungingBackDown() {
        MeshModel model = createBlocksAlongTheAxis();
        Settings settings = createSettings();
        settings.setPlungeSpeed(100);

        List<Segment> segments = new RotaryIndexedToolPath(settings, model).toGcodePath().getSegments();

        assertEquals("The tool should only plunge once on each side", 2, segments.stream().filter(segment -> segment.type == SegmentType.POINT).count());
        assertFalse("The bottom of the tool should never pass through the blocks",
                tipPath(segments).stream().anyMatch(tip -> Math.abs(tip[3]) < 3 - TOLERANCE
                        && (distanceToBlock(tip, 0, 6.2) < TOOL_RADIUS - TOLERANCE || distanceToBlock(tip, 14, 20) < TOOL_RADIUS - TOLERANCE)));
    }

    @Test
    public void appendGcodePath_shouldMoveQuicklyDownToTheSafeHeightAboveTheModelBeforePlunging() {
        MeshModel model = createBlocks(RotaryAxis.A);
        Settings settings = createSettings();

        List<Segment> segments = new RotaryIndexedToolPath(settings, model).toGcodePath().getSegments();

        List<Double> plungeDepths = new ArrayList<>();
        double z = Double.NaN;
        for (Segment segment : segments) {
            if (segment.point != null && segment.point.hasZ()) {
                if (segment.type == SegmentType.POINT) {
                    plungeDepths.add(z - segment.point.getZ());
                }
                z = segment.point.getZ();
            }
        }
        assertFalse(plungeDepths.isEmpty());
        assertTrue("The tool should plunge no further than the safe height", plungeDepths.stream().allMatch(depth -> depth <= settings.getSafeHeight() + 1e-9));
    }

    @Test
    public void appendGcodePath_shouldGoOneMillimeterPastTheCenterOfTheStock() {
        MeshModel model = createBlocks(RotaryAxis.A);

        List<Segment> segments = new RotaryIndexedToolPath(createSettings(), model).toGcodePath().getSegments();

        assertEquals(-1, cuts(segments, RotaryAxis.A).stream().mapToDouble(cut -> cut[3]).min().orElseThrow(), 1e-9);
    }

    @Test
    public void appendGcodePath_shouldGoNoFurtherPastTheCenterOfTheStockWithALongTool() {
        MeshModel model = createBlocks(RotaryAxis.A);
        Settings settings = createSettings();
        settings.setToolReach(2 * STOCK_RADIUS);

        List<Segment> segments = new RotaryIndexedToolPath(settings, model).toGcodePath().getSegments();

        assertEquals(-1, cuts(segments, RotaryAxis.A).stream().mapToDouble(cut -> cut[3]).min().orElseThrow(), 1e-9);
    }

    @Test
    public void appendGcodePath_shouldNotCutTheCornerOfAWallAlongTheLine() {
        MeshModel model = createBlocksAlongTheAxis();

        List<Segment> segments = new RotaryIndexedToolPath(createSettings(), model).toGcodePath().getSegments();

        assertFalse("The bottom of the tool should never pass through the blocks between the points of the path",
                tipPath(segments).stream().anyMatch(tip -> tip[0] == 0 && Math.abs(tip[3]) < 3 - TOLERANCE
                        && (distanceToBlock(tip, 0, 6.2) < TOOL_RADIUS - TOLERANCE || distanceToBlock(tip, 14, 20) < TOOL_RADIUS - TOLERANCE)));
    }

    @Test
    public void appendGcodePath_shouldNotCutDeeperThanTheToolReach() {
        MeshModel model = createBlocks(RotaryAxis.A);
        Settings settings = createSettings();
        settings.setToolReach(4);

        List<Segment> segments = new RotaryIndexedToolPath(settings, model).toGcodePath().getSegments();

        assertTrue(cuts(segments, RotaryAxis.A).stream().allMatch(cut -> {
            double nearest = Math.max(0, Math.abs(cut[2]) - TOOL_RADIUS);
            double stockTop = Math.sqrt(Math.max(0, STOCK_RADIUS * STOCK_RADIUS - nearest * nearest));
            return cut[3] >= stockTop - 4 - 1e-6;
        }));
    }

    @Test
    public void appendGcodePath_shouldLetAVBitGoDownBesideTheEdgeOfTheModel() {
        MeshModel model = createBlocks(RotaryAxis.A);
        Settings settings = createSettings();
        settings.setToolShape(EndmillShape.V_BIT);
        settings.setVBitAngle(60);
        settings.setToolStepOver(0.25);

        List<Segment> segments = new RotaryIndexedToolPath(settings, model).toGcodePath().getSegments();

        List<double[]> cuts = cuts(segments, RotaryAxis.A);
        assertTrue("The point of the V-bit should go below the top of the block beside its edge",
                cuts.stream().anyMatch(cut -> cut[0] == 0 && cut[2] > -3.9 && cut[2] < -3.1 && cut[3] < 2.5));
        assertFalse("The V-bit should never cut into the blocks", cuts.stream().anyMatch(cut -> vBitCutsIntoBlocks(cut, 60)));
    }

    @Test
    public void appendGcodePath_shouldKeepAFlatToolOnTopOfTheBlockBesideItsEdge() {
        MeshModel model = createBlocks(RotaryAxis.A);
        Settings settings = createSettings();
        settings.setToolStepOver(0.25);

        List<Segment> segments = new RotaryIndexedToolPath(settings, model).toGcodePath().getSegments();

        assertFalse(cuts(segments, RotaryAxis.A).stream()
                .anyMatch(cut -> cut[0] == 0 && cut[2] > -3.9 && cut[2] < -3.1 && cut[3] < 2.5));
    }

    @Test
    public void appendGcodePath_shouldMoveAcrossTheBAxisAlongX() {
        MeshModel model = createBlocks(RotaryAxis.B);

        List<Segment> segments = new RotaryIndexedToolPath(createSettings(), model).toGcodePath().getSegments();

        List<double[]> cuts = cuts(segments, RotaryAxis.B);
        assertFalse(segments.stream().anyMatch(s -> s.point != null && s.point.hasAxis(Axis.A)));
        assertFalse("The tool should never cut into the blocks", cuts.stream().anyMatch(RotaryIndexedToolPathTest::cutsIntoBlocks));
        assertTrue(cuts.stream().anyMatch(cut -> cut[0] == 0 && cut[3] < 1));
    }
}
