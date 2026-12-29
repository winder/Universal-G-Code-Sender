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

import com.willwinder.ugs.designer.entities.cuttable.Cuttable;
import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.entities.cuttable.RotaryAxis;
import com.willwinder.ugs.designer.io.gcode.path.GcodePath;
import com.willwinder.ugs.designer.io.gcode.path.Segment;
import com.willwinder.ugs.designer.io.gcode.path.SegmentType;
import com.willwinder.ugs.designer.io.stl.StlDepthMapRasterizer;
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.ugs.designer.model.Settings;
import com.willwinder.universalgcodesender.model.PartialPosition;
import com.willwinder.universalgcodesender.model.UnitUtils;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.abortIfInterrupted;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.cellSize;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.footprint;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.positionStep;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.positions;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.surfacePath;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.toRotaryFrame;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.turn;
import static com.willwinder.universalgcodesender.utils.MathUtils.clamp;

import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * Carves a {@link MeshModel} from all sides by turning the stock around a rotary axis. The tool
 * runs in lines along the rotary axis, and the stock is turned a step between the lines so that the
 * lines wrap all the way around the model.
 * <p>
 * Z zero is the center of the rotary axis, so the height of the tool is the distance from the
 * rotary axis. For every turn of the stock the model is seen from above along each line, and the
 * height of the tool is compensated for its radius so that it never cuts into the model. A ball
 * nose tool is compensated for its round tip, any other tool as a flat end mill.
 * <p>
 * When roughing is enabled the round stock is cleared in layers, stopping the stock-to-leave
 * amount from the model, otherwise a single finishing pass follows the surface of the model.
 *
 * @author Joacim Breiler
 */
public class RotaryHeightMapToolPath extends AbstractToolPath {
    private static final double EPSILON = 1e-6;
    private static final double PATH_TOLERANCE = 0.01;
    private static final int MIN_ANGLE_STEPS = 8;

    private final MeshModel source;

    public RotaryHeightMapToolPath(Settings settings, Cuttable source) {
        super(settings);
        if (!(source instanceof MeshModel meshModel) || !meshModel.isRotary()) {
            throw new IllegalArgumentException("Source is not a 3D model with a rotary axis");
        }
        this.source = meshModel;
    }

    @Override
    public void appendGcodePath(GcodePath gcodePath, Settings settings) {
        StlMesh mesh = toRotaryFrame(source.getPlacedMesh(), source.getRotaryAxis());
        if (mesh.isEmpty()) {
            return;
        }

        double lineSpacing = Math.max(0.1, settings.getToolDiameter() * clamp(settings.getToolStepOver(), 0.01, 1.0));
        double stockRadius = Math.max(source.getStockDiameter(), source.getModelDiameter()) / 2;
        int angleSteps = Math.max(MIN_ANGLE_STEPS, (int) Math.ceil(2 * Math.PI * stockRadius / lineSpacing));
        Surface surface = sampleSurface(mesh, angleSteps, stockRadius);

        int spindleSpeed = (int) Math.round(settings.getMaxSpindleSpeed() * (source.getSpindleSpeed() / 100d));
        gcodePath.addSegment(new Segment(SegmentType.SEAM, null, null, spindleSpeed, source.getFeedRate()));

        double safeHeight = stockRadius + settings.getSafeHeight();
        if (source.isRoughing()) {
            generateRoughingPasses(gcodePath, surface, stockRadius, safeHeight);
        } else {
            generateFinishingPass(gcodePath, surface, safeHeight);
        }
        gcodePath.addSegment(SegmentType.MOVE, PartialPosition.builder(UnitUtils.Units.MM).setZ(safeHeight).build());
    }

    /**
     * Finds how far from the rotary axis the tool tip can go at each position along each line
     * without cutting into the model.
     */
    private Surface sampleSurface(StlMesh mesh, int angleSteps, double stockRadius) {
        double toolRadius = Math.max(0, settings.getToolDiameter() / 2);
        double cellSize = cellSize(toolRadius);
        RotarySampling.Footprint footprint = footprint(settings, cellSize, stockRadius);

        Rectangle2D.Double bounds = mesh.getBounds();
        double[] positions = positions(bounds.x, bounds.getMaxX(), positionStep(settings, cellSize));
        int positionCount = positions.length;

        int margin = (int) Math.ceil(footprint.radius() / cellSize) + 1;
        double originX = bounds.x - margin * cellSize;
        double originY = -(margin + 0.5) * cellSize;
        int columns = (int) Math.ceil(bounds.width / cellSize) + 2 * margin;
        int rows = 2 * margin + 1;

        float[] coordinates = mesh.getCoordinates();
        float[] turned = new float[coordinates.length];
        double[] angles = new double[angleSteps];
        double[][] heights = new double[angleSteps][positionCount];
        for (int angleIndex = 0; angleIndex < angleSteps; angleIndex++) {
            abortIfInterrupted();
            angles[angleIndex] = 360d * angleIndex / angleSteps;
            turn(coordinates, turned, Math.toRadians(angles[angleIndex]));
            RotarySampling.HeightField field = new RotarySampling.HeightField(
                    StlDepthMapRasterizer.sampleHeights(turned, originX, originY, cellSize, columns, rows), columns, rows);

            for (int i = 0; i < positionCount; i++) {
                double column = (positions[i] - originX) / cellSize - 0.5;
                // Where there is nothing of the model under the tool it may go all the way to the rotary axis
                heights[angleIndex][i] = Math.max(0, field.toolTipHeight(column, margin, footprint));
            }
        }
        return new Surface(angles, positions, heights);
    }

    /**
     * Follows the surface in one line along the rotary axis for each turn of the stock, going back
     * and forth so that the tool stays in the material between the lines.
     */
    private void generateFinishingPass(GcodePath gcodePath, Surface surface, double safeHeight) {
        double previousHeight = Double.NaN;
        for (int angleIndex = 0; angleIndex < surface.angles.length; angleIndex++) {
            double angle = surface.angles[angleIndex];
            double[] heights = surface.heights[angleIndex];
            boolean reverse = angleIndex % 2 == 1;
            int first = reverse ? heights.length - 1 : 0;

            if (Double.isNaN(previousHeight)) {
                moveTo(gcodePath, surface.positions[first], angle, safeHeight);
                gcodePath.addSegment(new Segment(SegmentType.POINT, height(heights[first]), null, null, source.getFeedRate()));
            } else {
                // Lift before turning the stock so the tool does not drag through the model
                if (heights[first] > previousHeight) {
                    feed(gcodePath, height(heights[first]));
                }
                feed(gcodePath, angle(angle));
                feed(gcodePath, height(heights[first]));
            }

            List<double[]> path = surfacePath(surface.positions, heights, first, reverse ? 0 : heights.length - 1, PATH_TOLERANCE);
            for (int i = 1; i < path.size(); i++) {
                feed(gcodePath, position(path.get(i)[0], path.get(i)[1]));
            }
            previousHeight = heights[reverse ? 0 : heights.length - 1];
        }
    }

    /**
     * Clears the stock from the outside in, one layer at a time. Each layer goes once around the
     * stock, turning the other way than the layer before so the rotary axis never has to unwind.
     */
    private void generateRoughingPasses(GcodePath gcodePath, Surface surface, double stockRadius, double safeHeight) {
        double stockToLeave = source.getStockToLeave();
        double lowestHeight = Double.POSITIVE_INFINITY;
        for (double[] heights : surface.heights) {
            for (double height : heights) {
                lowestHeight = Math.min(lowestHeight, height + stockToLeave);
            }
        }

        double depthPerPass = Math.max(0.01, settings.getDepthPerPass());
        double previousLayer = stockRadius;
        int layerIndex = 0;
        RoughingLine previous = null;
        while (previousLayer > lowestHeight + EPSILON) {
            double layer = Math.max(lowestHeight, previousLayer - depthPerPass);
            boolean reverseTurn = layerIndex % 2 == 1;
            boolean reverse = false;
            for (int step = 0; step < surface.angles.length; step++) {
                abortIfInterrupted();
                int angleIndex = reverseTurn ? surface.angles.length - 1 - step : step;
                RoughingLine line = roughingLine(surface, angleIndex, layerIndex, reverse, layer, previousLayer, stockToLeave);
                if (line != null) {
                    cutRoughingLine(gcodePath, surface, line, previous, previousLayer, safeHeight);
                    previous = line;
                    reverse = !reverse;
                }
            }
            previousLayer = layer;
            layerIndex++;
        }
    }

    /**
     * The part of a line where material is left above this layer. Within it the tool rides over the
     * model where the model stands above the layer instead of lifting out.
     *
     * @return the line, or null if the tool does not engage the material anywhere along it
     */
    private static RoughingLine roughingLine(Surface surface, int angleIndex, int layerIndex, boolean reverse,
                                             double layer, double previousLayer, double stockToLeave) {
        double[] surfaceHeights = surface.heights[angleIndex];
        double[] heights = new double[surfaceHeights.length];
        int firstEngaged = -1;
        int lastEngaged = -1;
        for (int i = 0; i < surfaceHeights.length; i++) {
            heights[i] = Math.max(layer, surfaceHeights[i] + stockToLeave);
            if (surfaceHeights[i] + stockToLeave < previousLayer - EPSILON) {
                if (firstEngaged < 0) {
                    firstEngaged = i;
                }
                lastEngaged = i;
            }
        }

        if (firstEngaged < 0) {
            return null;
        }
        return reverse
                ? new RoughingLine(angleIndex, layerIndex, lastEngaged, firstEngaged, heights)
                : new RoughingLine(angleIndex, layerIndex, firstEngaged, lastEngaged, heights);
    }

    /**
     * Cuts a line, coming from the line before it. On to a line next to the one before it in the
     * same layer the tool follows the model to where the line starts and turns the stock there, when
     * that is faster than lifting out and plunging back down. Otherwise it lifts out above the stock
     * to turn it, and goes quickly down to the safe height above the layer before plunging.
     */
    private void cutRoughingLine(GcodePath gcodePath, Surface surface, RoughingLine line, RoughingLine previous,
                                 double previousLayer, double safeHeight) {
        double angle = surface.angles[line.angleIndex];
        double startHeight = line.heights[line.first];
        double approachHeight = Math.min(safeHeight, previousLayer + settings.getSafeHeight());
        List<double[]> link = isNextTo(previous, line, surface) ? linkPath(surface, previous, line) : null;
        if (link != null && isFasterToFeed(surface, previous, line, link, approachHeight)) {
            if (link.getFirst()[1] > previous.heights[previous.last]) {
                feed(gcodePath, height(link.getFirst()[1]));
            }
            for (int i = 1; i < link.size(); i++) {
                feed(gcodePath, position(link.get(i)[0], link.get(i)[1]));
            }
            feed(gcodePath, angle(angle));
            if (startHeight < link.getLast()[1]) {
                feed(gcodePath, height(startHeight));
            }
        } else {
            moveTo(gcodePath, surface.positions[line.first], angle, safeHeight);
            gcodePath.addSegment(SegmentType.MOVE, height(approachHeight));
            gcodePath.addSegment(new Segment(SegmentType.POINT, height(startHeight), null, null, source.getFeedRate()));
        }

        List<double[]> path = surfacePath(surface.positions, line.heights, line.first, line.last, PATH_TOLERANCE);
        for (int i = 1; i < path.size(); i++) {
            feed(gcodePath, position(path.get(i)[0], path.get(i)[1]));
        }
    }

    private static boolean isNextTo(RoughingLine previous, RoughingLine line, Surface surface) {
        if (previous == null || previous.layerIndex != line.layerIndex) {
            return false;
        }
        int steps = Math.abs(previous.angleIndex - line.angleIndex);
        return steps == 1 || steps == surface.angles.length - 1;
    }

    /**
     * The path along the line before, from its end to where the next line starts, high enough to
     * clear the model along both lines so that the stock can be turned at the end of it. The tool
     * is wide enough to cover the stock between two lines next to each other, so the model that
     * passes under it while turning is within what was sampled for the two lines.
     */
    private static List<double[]> linkPath(Surface surface, RoughingLine previous, RoughingLine line) {
        double[] heights = new double[surface.positions.length];
        for (int i = Math.min(previous.last, line.first); i <= Math.max(previous.last, line.first); i++) {
            heights[i] = Math.max(previous.heights[i], line.heights[i]);
        }
        return surfacePath(surface.positions, heights, previous.last, line.first, PATH_TOLERANCE);
    }

    /**
     * Whether following the model to the next line and turning the stock there takes less time than
     * lifting out and plunging back down, which is mostly the time it takes to plunge.
     */
    private boolean isFasterToFeed(Surface surface, RoughingLine previous, RoughingLine line, List<double[]> link, double approachHeight) {
        double angleStep = Math.toRadians(360d / surface.angles.length);
        double length = Math.abs(link.getFirst()[1] - previous.heights[previous.last])
                + link.getLast()[1] * angleStep
                + Math.abs(link.getLast()[1] - line.heights[line.first]);
        for (int i = 1; i < link.size(); i++) {
            length += Math.hypot(link.get(i)[0] - link.get(i - 1)[0], link.get(i)[1] - link.get(i - 1)[1]);
        }
        double plungeDepth = approachHeight - line.heights[line.first];
        return length / Math.max(source.getFeedRate(), 1) <= plungeDepth / Math.max(settings.getPlungeSpeed(), 1);
    }

    private void moveTo(GcodePath gcodePath, double position, double angle, double safeHeight) {
        gcodePath.addSegment(SegmentType.MOVE, height(safeHeight));
        PartialPosition.Builder builder = PartialPosition.builder(UnitUtils.Units.MM);
        if (source.getRotaryAxis() == RotaryAxis.A) {
            builder.setX(position).setY(0d).setA(angle);
        } else {
            builder.setX(0d).setY(position).setB(angle);
        }
        gcodePath.addSegment(SegmentType.MOVE, builder.build());
    }

    private void feed(GcodePath gcodePath, PartialPosition position) {
        gcodePath.addSegment(new Segment(SegmentType.LINE, position, null, null, source.getFeedRate()));
    }

    private PartialPosition position(double position, double height) {
        PartialPosition.Builder builder = PartialPosition.builder(UnitUtils.Units.MM).setZ(height);
        if (source.getRotaryAxis() == RotaryAxis.A) {
            builder.setX(position);
        } else {
            builder.setY(position);
        }
        return builder.build();
    }

    private PartialPosition angle(double angle) {
        PartialPosition.Builder builder = PartialPosition.builder(UnitUtils.Units.MM);
        if (source.getRotaryAxis() == RotaryAxis.A) {
            builder.setA(angle);
        } else {
            builder.setB(angle);
        }
        return builder.build();
    }

    private static PartialPosition height(double height) {
        return PartialPosition.builder(UnitUtils.Units.MM).setZ(height).build();
    }

    /**
     * How far from the rotary axis the tool tip can go, for each turn of the stock and each position
     * along the rotary axis.
     */
    private record Surface(double[] angles, double[] positions, double[][] heights) {
    }

    /**
     * The part of a line cut in a layer, from the first to the last position in the direction it is
     * cut, and the height of the tool tip at each position along the line.
     */
    private record RoughingLine(int angleIndex, int layerIndex, int first, int last, double[] heights) {
    }
}
