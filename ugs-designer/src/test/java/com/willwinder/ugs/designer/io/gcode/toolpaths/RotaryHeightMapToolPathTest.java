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

import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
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
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RotaryHeightMapToolPathTest {
    private static final float CYLINDER_RADIUS = 10;
    private static final float CYLINDER_LENGTH = 40;

    private static Settings createSettings() {
        Settings settings = new Settings();
        settings.setMaxSpindleSpeed(10000);
        settings.setToolDiameter(2);
        settings.setToolStepOver(0.5);
        settings.setDepthPerPass(2);
        settings.setSafeHeight(5);
        return settings;
    }

    private static MeshModel createCylinder(RotaryAxis rotaryAxis) {
        MeshModel model = new MeshModel(new StlMesh(StlTestFiles.cylinderAlongX(CYLINDER_LENGTH, CYLINDER_RADIUS, 72)));
        model.setPosition(new Point2D.Double(0, 0));
        model.setRotaryAxis(rotaryAxis);
        model.setRoughing(false);
        return model;
    }

    private static List<Segment> cuttingMoves(List<Segment> segments) {
        return segments.stream()
                .filter(segment -> segment.type == SegmentType.LINE && segment.point.hasZ())
                .toList();
    }

    private static double minZ(List<Segment> segments) {
        return cuttingMoves(segments).stream().mapToDouble(segment -> segment.point.getZ()).min().orElse(Double.NaN);
    }

    private static double maxZ(List<Segment> segments) {
        return cuttingMoves(segments).stream().mapToDouble(segment -> segment.point.getZ()).max().orElse(Double.NaN);
    }

    private static double averageZ(List<Segment> segments) {
        return cuttingMoves(segments).stream().mapToDouble(segment -> segment.point.getZ()).average().orElse(Double.NaN);
    }

    private static double maxAngle(List<Segment> segments, Axis axis) {
        return segments.stream()
                .filter(segment -> segment.point != null && segment.point.hasAxis(axis))
                .mapToDouble(segment -> segment.point.getAxis(axis))
                .max()
                .orElse(Double.NaN);
    }

    @Test
    public void appendGcodePath_shouldFollowTheSurfaceAllAroundTheModel() {
        MeshModel model = createCylinder(RotaryAxis.A);

        List<Segment> segments = new RotaryHeightMapToolPath(createSettings(), model).toGcodePath().getSegments();

        assertEquals("The tool should never cut into the cylinder", CYLINDER_RADIUS, minZ(segments), 0.05);
        assertEquals("The tool should follow the surface of the cylinder", CYLINDER_RADIUS, maxZ(segments), 0.05);
        assertTrue("The stock should be turned all the way around", maxAngle(segments, Axis.A) > 350);
    }

    @Test
    public void appendGcodePath_shouldRunTheLinesAlongTheModel() {
        MeshModel model = createCylinder(RotaryAxis.A);
        model.setPosition(new Point2D.Double(15, 30));

        List<Segment> segments = new RotaryHeightMapToolPath(createSettings(), model).toGcodePath().getSegments();

        double minX = segments.stream().filter(s -> s.point != null && s.point.hasX()).mapToDouble(s -> s.point.getX()).min().orElseThrow();
        double maxX = segments.stream().filter(s -> s.point != null && s.point.hasX()).mapToDouble(s -> s.point.getX()).max().orElseThrow();
        assertEquals(15, minX, 0.0001);
        assertEquals(15 + CYLINDER_LENGTH, maxX, 0.0001);
        assertTrue("The tool should stay on the rotary axis",
                segments.stream().filter(s -> s.point != null && s.point.hasY()).allMatch(s -> s.point.getY() == 0));
    }

    @Test
    public void appendGcodePath_shouldTurnTheBAxisAlongY() {
        MeshModel model = createCylinder(RotaryAxis.B);
        model.setRotationZ(90);

        List<Segment> segments = new RotaryHeightMapToolPath(createSettings(), model).toGcodePath().getSegments();

        assertEquals(CYLINDER_RADIUS, minZ(segments), 0.05);
        assertTrue(maxAngle(segments, Axis.B) > 350);
        assertFalse(segments.stream().anyMatch(s -> s.point != null && s.point.hasAxis(Axis.A)));
        assertTrue("The tool should stay on the rotary axis",
                segments.stream().filter(s -> s.point != null && s.point.hasX()).allMatch(s -> s.point.getX() == 0));
    }

    @Test
    public void appendGcodePath_shouldCompensateForTheRoundTipOfABallNose() {
        // A box with sharp edges lets the flat bottom of an end mill rest on its edges further out
        // than the round tip of a ball nose does
        MeshModel model = new MeshModel(new StlMesh(StlTestFiles.box(0, -5, -5, 20, 5, 5)));
        model.setRotaryAxis(RotaryAxis.A);
        model.setRoughing(false);
        Settings flatSettings = createSettings();
        flatSettings.setToolDiameter(6);
        Settings ballSettings = createSettings();
        ballSettings.setToolDiameter(6);
        ballSettings.setToolShape(EndmillShape.BALL);

        double flatAverage = averageZ(new RotaryHeightMapToolPath(flatSettings, model).toGcodePath().getSegments());
        double ballAverage = averageZ(new RotaryHeightMapToolPath(ballSettings, model).toGcodePath().getSegments());

        assertTrue("A ball nose should reach closer to the edges than a flat end mill", ballAverage < flatAverage - 0.1);
        assertEquals("No tool should cut into the flat sides of the box", 5, minZ(new RotaryHeightMapToolPath(ballSettings, model).toGcodePath().getSegments()), 0.05);
    }

    @Test
    public void appendGcodePath_shouldRoughFromTheStockDownToTheStockToLeave() {
        MeshModel model = createCylinder(RotaryAxis.A);
        model.setStockDiameter(30);
        model.setRoughing(true);
        model.setStockToLeave(0.5);

        List<Segment> segments = new RotaryHeightMapToolPath(createSettings(), model).toGcodePath().getSegments();

        double firstLayer = segments.stream()
                .filter(segment -> segment.type == SegmentType.POINT)
                .mapToDouble(segment -> segment.point.getZ())
                .findFirst()
                .orElseThrow();
        assertEquals("The first layer should be one depth per pass into the stock", 13, firstLayer, 0.0001);
        assertEquals("Roughing should leave the stock to leave on the model", CYLINDER_RADIUS + 0.5, minZ(segments), 0.05);
    }

    @Test
    public void appendGcodePath_shouldTurnTheStockToTheNextLineWithoutLiftingWhileRoughing() {
        MeshModel model = createCylinder(RotaryAxis.A);
        model.setStockDiameter(30);
        model.setRoughing(true);
        model.setStockToLeave(0.5);

        List<Segment> segments = new RotaryHeightMapToolPath(createSettings(), model).toGcodePath().getSegments();

        long plunges = segments.stream().filter(segment -> segment.type == SegmentType.POINT).count();
        assertEquals("The tool should only plunge at the start of each of the three layers", 3, plunges);
    }

    @Test
    public void appendGcodePath_shouldMoveQuicklyDownToTheSafeHeightAboveTheLayerBeforePlunging() {
        MeshModel model = createCylinder(RotaryAxis.A);
        model.setStockDiameter(30);
        model.setRoughing(true);
        Settings settings = createSettings();

        List<Segment> segments = new RotaryHeightMapToolPath(settings, model).toGcodePath().getSegments();

        double z = Double.NaN;
        double deepestPlunge = 0;
        for (Segment segment : segments) {
            if (segment.point != null && segment.point.hasZ()) {
                if (segment.type == SegmentType.POINT) {
                    deepestPlunge = Math.max(deepestPlunge, z - segment.point.getZ());
                }
                z = segment.point.getZ();
            }
        }
        assertEquals(settings.getDepthPerPass() + settings.getSafeHeight(), deepestPlunge, 0.0001);
    }

    @Test
    public void appendGcodePath_shouldRetractAboveTheStock() {
        MeshModel model = createCylinder(RotaryAxis.A);
        model.setStockDiameter(30);

        List<Segment> segments = new RotaryHeightMapToolPath(createSettings(), model).toGcodePath().getSegments();

        Segment last = segments.getLast();
        assertEquals(SegmentType.MOVE, last.type);
        assertEquals(15 + 5, last.point.getZ(), 0.0001);
    }
}
