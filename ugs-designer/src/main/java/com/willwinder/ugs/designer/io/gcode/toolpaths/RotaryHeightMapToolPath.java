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
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.toolTipHeight;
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
        Surface surface = sampleSurface(mesh, angleSteps);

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
    private Surface sampleSurface(StlMesh mesh, int angleSteps) {
        double toolRadius = Math.max(0, settings.getToolDiameter() / 2);
        double cellSize = cellSize(toolRadius);
        RotarySampling.Footprint footprint = footprint(settings, cellSize);

        Rectangle2D.Double bounds = mesh.getBounds();
        double[] positions = positions(bounds.x, bounds.getMaxX(), positionStep(settings, cellSize));
        int positionCount = positions.length;

        int margin = (int) Math.ceil(toolRadius / cellSize) + 1;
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
            float[] grid = StlDepthMapRasterizer.sampleHeights(turned, originX, originY, cellSize, columns, rows);

            for (int i = 0; i < positionCount; i++) {
                double column = (positions[i] - originX) / cellSize - 0.5;
                // Where there is nothing of the model under the tool it may go all the way to the rotary axis
                heights[angleIndex][i] = Math.max(0, toolTipHeight(grid, columns, rows, column, margin, footprint));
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
        while (previousLayer > lowestHeight + EPSILON) {
            double layer = Math.max(lowestHeight, previousLayer - depthPerPass);
            boolean reverseTurn = layerIndex % 2 == 1;
            boolean reverse = false;
            for (int step = 0; step < surface.angles.length; step++) {
                abortIfInterrupted();
                int angleIndex = reverseTurn ? surface.angles.length - 1 - step : step;
                if (addRoughingLine(gcodePath, surface, angleIndex, reverse, layer, previousLayer, stockToLeave, safeHeight)) {
                    reverse = !reverse;
                }
            }
            previousLayer = layer;
            layerIndex++;
        }
    }

    /**
     * Cuts along the part of a line where material is left above this layer. Within it the tool
     * rides over the model where the model stands above the layer instead of lifting out.
     *
     * @return true if the tool engaged the material anywhere along the line
     */
    private boolean addRoughingLine(GcodePath gcodePath, Surface surface, int angleIndex, boolean reverse,
                                    double layer, double previousLayer, double stockToLeave, double safeHeight) {
        double[] heights = surface.heights[angleIndex];
        int firstEngaged = -1;
        int lastEngaged = -1;
        for (int step = 0; step < heights.length; step++) {
            int i = reverse ? heights.length - 1 - step : step;
            if (heights[i] + stockToLeave < previousLayer - EPSILON) {
                if (firstEngaged < 0) {
                    firstEngaged = step;
                }
                lastEngaged = step;
            }
        }

        if (firstEngaged < 0) {
            return false;
        }

        double angle = surface.angles[angleIndex];
        for (int step = firstEngaged; step <= lastEngaged; step++) {
            int i = reverse ? heights.length - 1 - step : step;
            double height = Math.max(layer, heights[i] + stockToLeave);
            if (step == firstEngaged) {
                moveTo(gcodePath, surface.positions[i], angle, safeHeight);
                gcodePath.addSegment(new Segment(SegmentType.POINT, height(height), null, null, source.getFeedRate()));
            } else {
                feed(gcodePath, position(surface.positions[i], height));
            }
        }
        gcodePath.addSegment(SegmentType.MOVE, height(safeHeight));
        return true;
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
}
