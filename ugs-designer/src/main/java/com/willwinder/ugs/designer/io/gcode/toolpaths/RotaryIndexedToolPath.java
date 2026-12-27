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
import com.willwinder.ugs.designer.entities.cuttable.IndexedSides;
import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.entities.cuttable.MeshStrategy;
import com.willwinder.ugs.designer.entities.cuttable.RotaryAxis;
import com.willwinder.ugs.designer.io.gcode.path.GcodePath;
import com.willwinder.ugs.designer.io.gcode.path.Segment;
import com.willwinder.ugs.designer.io.gcode.path.SegmentType;
import com.willwinder.ugs.designer.io.stl.StlDepthMapRasterizer;
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.ugs.designer.model.Settings;
import com.willwinder.ugs.designer.model.toollibrary.EndmillShape;
import com.willwinder.universalgcodesender.model.PartialPosition;
import com.willwinder.universalgcodesender.model.UnitUtils;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.abortIfInterrupted;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.cellSize;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.footprint;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.positions;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.toRotaryFrame;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.toolTipHeight;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.turn;
import static com.willwinder.universalgcodesender.utils.MathUtils.clamp;

import java.awt.geom.Rectangle2D;

/**
 * Carves the {@link MeshStrategy#INDEXED_FINISH} of a {@link MeshModel} on a rotary axis from a
 * number of fixed sides, see {@link IndexedSides}. For each side the stock is turned to face the tool and held still while the
 * tool runs back and forth along the rotary axis, stepping across it, as when carving a height map
 * from above. Seen from a fixed side the tool comes straight down instead of pointing at the rotary
 * axis, which lets it reach the parts of a model off the rotary axis that face the axis.
 * <p>
 * Z zero is the center of the rotary axis. The tool never goes below the center of the stock, as
 * the half beyond it is carved from the opposite side, and never deeper below the round stock than
 * the reach of the tool, see {@link Settings#getToolReach()}. When the reach is not known only the
 * center of the stock limits the depth. It only cuts where the round stock could be left. It is
 * meant to follow a roughing and finish of the model while turning, which leave little stock for
 * it.
 *
 * @author Joacim Breiler
 */
public class RotaryIndexedToolPath extends AbstractToolPath {
    private static final double EPSILON = 1e-6;

    private final MeshModel source;

    public RotaryIndexedToolPath(Settings settings, Cuttable source) {
        super(settings);
        if (!(source instanceof MeshModel meshModel) || !meshModel.isRotary() || meshModel.getStrategy() != MeshStrategy.INDEXED_FINISH) {
            throw new IllegalArgumentException("Source is not a 3D model with a rotary axis and an indexed finish");
        }
        this.source = meshModel;
    }

    @Override
    public void appendGcodePath(GcodePath gcodePath, Settings settings) {
        StlMesh mesh = toRotaryFrame(source.getPlacedMesh(), source.getRotaryAxis());
        if (mesh.isEmpty()) {
            return;
        }

        double stockRadius = Math.max(source.getStockDiameter(), source.getModelDiameter()) / 2;
        double safeHeight = stockRadius + settings.getSafeHeight();
        int spindleSpeed = (int) Math.round(settings.getMaxSpindleSpeed() * (source.getSpindleSpeed() / 100d));
        gcodePath.addSegment(new Segment(SegmentType.SEAM, null, null, spindleSpeed, source.getFeedRate()));

        int sides = source.getIndexedSides().getCount();
        float[] turned = new float[mesh.getCoordinates().length];
        for (int side = 0; side < sides; side++) {
            abortIfInterrupted();
            double angle = 360d * side / sides;
            turn(mesh.getCoordinates(), turned, Math.toRadians(angle));
            cutSide(gcodePath, sampleSide(new StlMesh(turned), angle, stockRadius), safeHeight);
        }
        gcodePath.addSegment(SegmentType.MOVE, height(safeHeight));
    }

    /**
     * Finds how low the tool tip may go at each position along each line of one side, which is
     * where it would touch the model, but no deeper than the tool reaches into the stock and never
     * below the center of the stock.
     */
    private Side sampleSide(StlMesh mesh, double angle, double stockRadius) {
        double toolRadius = Math.max(0, settings.getToolDiameter() / 2);
        double cellSize = cellSize(toolRadius);
        double[][] footprint = footprint(toolRadius, cellSize, settings.getToolShape() == EndmillShape.BALL);
        double lineSpacing = Math.max(0.1, settings.getToolDiameter() * clamp(settings.getToolStepOver(), 0.01, 1.0));

        Rectangle2D.Double bounds = mesh.getBounds();
        double[] positions = positions(bounds.x, bounds.getMaxX(), Math.max(0.1, settings.getToolDiameter() * 0.25));
        double[] lines = positions(-stockRadius, stockRadius, lineSpacing);

        int margin = (int) Math.ceil(toolRadius / cellSize) + 1;
        double originX = bounds.x - margin * cellSize;
        double originY = -stockRadius - margin * cellSize;
        int columns = (int) Math.ceil(bounds.width / cellSize) + 2 * margin;
        int rows = (int) Math.ceil(2 * stockRadius / cellSize) + 2 * margin;
        float[] grid = StlDepthMapRasterizer.sampleHeights(mesh.getCoordinates(), originX, originY, cellSize, columns, rows);

        double reach = settings.hasToolReach() ? settings.getToolReach() : Double.POSITIVE_INFINITY;
        double[][] heights = new double[lines.length][positions.length];
        double[] stockTops = new double[lines.length];
        for (int line = 0; line < lines.length; line++) {
            abortIfInterrupted();
            stockTops[line] = stockTopUnderTool(lines[line], stockRadius, toolRadius);
            double row = (lines[line] - originY) / cellSize - 0.5;
            double lowest = Math.max(0, stockTops[line] - reach);
            for (int i = 0; i < positions.length; i++) {
                double column = (positions[i] - originX) / cellSize - 0.5;
                heights[line][i] = Math.max(lowest, toolTipHeight(grid, columns, rows, column, row, footprint));
            }
        }
        return new Side(angle, positions, lines, heights, stockTops);
    }

    /**
     * The highest the round stock reaches under the tool, which is where the side of the stock
     * nearest the rotary axis is.
     */
    private static double stockTopUnderTool(double line, double stockRadius, double toolRadius) {
        double nearest = Math.max(0, Math.abs(line) - toolRadius);
        return Math.sqrt(Math.max(0, stockRadius * stockRadius - nearest * nearest));
    }

    /**
     * Cuts a side line by line, going back and forth. Along each line only the part below the round
     * stock is cut, riding over the model where it stands higher. The tool steps straight over to
     * the next line when it ends where the next line starts, otherwise it lifts out to the safe
     * height.
     */
    private void cutSide(GcodePath gcodePath, Side side, double safeHeight) {
        boolean reverse = false;
        Span previous = null;
        for (int line = 0; line < side.lines.length; line++) {
            abortIfInterrupted();
            Span span = engagedSpan(side, line, reverse);
            if (span == null) {
                if (previous != null) {
                    gcodePath.addSegment(SegmentType.MOVE, height(safeHeight));
                    previous = null;
                }
                continue;
            }

            double startHeight = side.heights[line][span.first];
            if (previous != null && previous.line == line - 1 && previous.last == span.first) {
                double previousHeight = side.heights[previous.line][previous.last];
                if (startHeight > previousHeight) {
                    feed(gcodePath, height(startHeight));
                }
                feed(gcodePath, position(side.positions[span.first], side.lines[line], Math.max(startHeight, previousHeight)));
                feed(gcodePath, height(startHeight));
            } else {
                if (previous != null) {
                    gcodePath.addSegment(SegmentType.MOVE, height(safeHeight));
                }
                moveTo(gcodePath, side, line, span.first, safeHeight);
                gcodePath.addSegment(new Segment(SegmentType.POINT, height(startHeight), null, null, source.getFeedRate()));
            }

            int direction = span.last >= span.first ? 1 : -1;
            for (int i = span.first + direction; i != span.last + direction; i += direction) {
                feed(gcodePath, position(side.positions[i], side.lines[line], side.heights[line][i]));
            }
            previous = span;
            reverse = !reverse;
        }
        if (previous != null) {
            gcodePath.addSegment(SegmentType.MOVE, height(safeHeight));
        }
    }

    /**
     * The part of a line where the tool would cut, which is where it goes below the round stock.
     *
     * @return the first and last position cut, in the direction the line is cut, or null if the
     * tool does not cut anywhere along the line
     */
    private static Span engagedSpan(Side side, int line, boolean reverse) {
        double[] heights = side.heights[line];
        double top = side.stockTops[line] - EPSILON;
        int first = -1;
        int last = -1;
        for (int i = 0; i < heights.length; i++) {
            if (heights[i] < top) {
                if (first < 0) {
                    first = i;
                }
                last = i;
            }
        }
        if (first < 0) {
            return null;
        }
        return reverse ? new Span(line, last, first) : new Span(line, first, last);
    }

    private void moveTo(GcodePath gcodePath, Side side, int line, int position, double safeHeight) {
        gcodePath.addSegment(SegmentType.MOVE, height(safeHeight));
        PartialPosition.Builder builder = PartialPosition.builder(UnitUtils.Units.MM);
        setPlanePosition(builder, side.positions[position], side.lines[line]);
        if (source.getRotaryAxis() == RotaryAxis.A) {
            builder.setA(side.angle);
        } else {
            builder.setB(side.angle);
        }
        gcodePath.addSegment(SegmentType.MOVE, builder.build());
    }

    private void feed(GcodePath gcodePath, PartialPosition position) {
        gcodePath.addSegment(new Segment(SegmentType.LINE, position, null, null, source.getFeedRate()));
    }

    private PartialPosition position(double along, double across, double height) {
        PartialPosition.Builder builder = PartialPosition.builder(UnitUtils.Units.MM).setZ(height);
        setPlanePosition(builder, along, across);
        return builder.build();
    }

    /**
     * Sets the machine X and Y of a position along and across the rotary axis, see
     * {@link RotarySampling#toRotaryFrame}.
     */
    private void setPlanePosition(PartialPosition.Builder builder, double along, double across) {
        if (source.getRotaryAxis() == RotaryAxis.A) {
            builder.setX(along).setY(across);
        } else {
            builder.setX(-across).setY(along);
        }
    }

    private static PartialPosition height(double height) {
        return PartialPosition.builder(UnitUtils.Units.MM).setZ(height).build();
    }

    /**
     * How low the tool tip may go on one side, for each line across the rotary axis and each
     * position along it, together with the highest the round stock reaches under the tool on each
     * line.
     */
    private record Side(double angle, double[] positions, double[] lines, double[][] heights, double[] stockTops) {
    }

    /**
     * The part of a line that is cut, from the first to the last position in the direction it is cut.
     */
    private record Span(int line, int first, int last) {
    }
}
