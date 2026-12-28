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
import java.util.ArrayList;
import java.util.List;

/**
 * Carves the {@link MeshStrategy#INDEXED_FINISH} of a {@link MeshModel} on a rotary axis from a
 * number of fixed sides, see {@link IndexedSides}. For each side the stock is turned to face the tool and held still while the
 * tool runs back and forth along the rotary axis, stepping across it, as when carving a height map
 * from above. Seen from a fixed side the tool comes straight down instead of pointing at the rotary
 * axis, which lets it reach the parts of a model off the rotary axis that face the axis.
 * <p>
 * Z zero is the center of the rotary axis. The tool goes no more than a millimeter beyond the center
 * of the stock, as the half beyond it is carved from the opposite side, and never deeper below the
 * round stock than the reach of the tool, see {@link Settings#getToolReach()}. When the reach is not
 * known only the center of the stock limits the depth. It is meant to follow a roughing and finish
 * of the model while turning, which leave little stock for it. It therefore only cuts where the round stock
 * could be left and the tool touches the model or is near enough to clean along its sides. Where
 * the tool would only go down to its lowest without touching the model the roughing has already
 * cleared the stock, and the tool travels over it at the safe height above the model.
 *
 * @author Joacim Breiler
 */
public class RotaryIndexedToolPath extends AbstractToolPath {
    private static final double EPSILON = 1e-6;
    private static final double PATH_TOLERANCE = 0.01;
    // Going a little past the center lets the cuts from opposite sides overlap instead of leaving a ridge there
    private static final double PAST_CENTER = 1;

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
     * where it would touch the model, but no deeper than the tool reaches into the stock and no
     * further beyond the center of the stock than allowed.
     */
    private Side sampleSide(StlMesh mesh, double angle, double stockRadius) {
        double toolRadius = Math.max(0, settings.getToolDiameter() / 2);
        double cellSize = cellSize(toolRadius);
        RotarySampling.Footprint footprint = footprint(settings, cellSize);
        double lineSpacing = Math.max(0.1, settings.getToolDiameter() * clamp(settings.getToolStepOver(), 0.01, 1.0));

        Rectangle2D.Double bounds = mesh.getBounds();
        double[] positions = positions(bounds.x, bounds.getMaxX(), positionStep(settings, cellSize));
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
        boolean[][] touching = new boolean[lines.length][positions.length];
        for (int line = 0; line < lines.length; line++) {
            abortIfInterrupted();
            stockTops[line] = stockTopUnderTool(lines[line], stockRadius, toolRadius);
            double row = (lines[line] - originY) / cellSize - 0.5;
            double lowest = Math.max(-PAST_CENTER, stockTops[line] - reach);
            for (int i = 0; i < positions.length; i++) {
                double column = (positions[i] - originX) / cellSize - 0.5;
                double toolTip = toolTipHeight(grid, columns, rows, column, row, footprint);
                heights[line][i] = Math.max(lowest, toolTip);
                touching[line][i] = toolTip > lowest + EPSILON;
            }
        }

        double cleaningDistance = Math.max(2 * toolRadius, EPSILON);
        boolean[][] cut = new boolean[lines.length][positions.length];
        for (int line = 0; line < lines.length; line++) {
            for (int i = 0; i < positions.length; i++) {
                cut[line][i] = heights[line][i] < stockTops[line] - EPSILON
                        && isNearModel(touching, lines, positions, line, i, cleaningDistance);
            }
        }
        return new Side(angle, positions, lines, heights, cut);
    }

    private static boolean isNearModel(boolean[][] touching, double[] lines, double[] positions, int line, int position, double distance) {
        if (touching[line][position]) {
            return true;
        }
        double positionStep = positions.length > 1 ? positions[1] - positions[0] : distance;
        int window = (int) Math.ceil(distance / positionStep);
        for (int otherLine = 0; otherLine < lines.length; otherLine++) {
            double across = lines[otherLine] - lines[line];
            if (Math.abs(across) > distance) {
                continue;
            }
            for (int other = Math.max(0, position - window); other <= Math.min(positions.length - 1, position + window); other++) {
                double along = positions[other] - positions[position];
                if (touching[otherLine][other] && across * across + along * along <= distance * distance) {
                    return true;
                }
            }
        }
        return false;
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
     * Cuts a side line by line, going back and forth. Along each line only the parts that are cut
     * are followed, riding over the model where it stands higher. The tool follows the model on to
     * the next part of the line, or of the next line, when that is faster than lifting over to it at
     * the safe height above the model and plunging back down. It lifts out above the stock only when
     * a line has nothing to cut.
     */
    private void cutSide(GcodePath gcodePath, Side side, double safeHeight) {
        boolean reverse = false;
        Span previous = null;
        for (int line = 0; line < side.lines.length; line++) {
            abortIfInterrupted();
            List<Span> spans = engagedSpans(side, line, reverse);
            if (spans.isEmpty()) {
                if (previous != null) {
                    gcodePath.addSegment(SegmentType.MOVE, height(safeHeight));
                    previous = null;
                }
                continue;
            }
            for (Span span : spans) {
                cutSpan(gcodePath, side, span, previous, safeHeight);
                previous = span;
            }
            reverse = !reverse;
        }
        if (previous != null) {
            gcodePath.addSegment(SegmentType.MOVE, height(safeHeight));
        }
    }

    private void cutSpan(GcodePath gcodePath, Side side, Span span, Span previous, double safeHeight) {
        int line = span.line;
        double startHeight = side.heights[line][span.first];
        if (previous != null && previous.line >= line - 1) {
            List<double[]> link = linkPath(side, previous, span);
            double travelHeight = Math.min(safeHeight, highestBetween(link) + settings.getSafeHeight());
            if (isFasterToFeed(side, previous, span, link, travelHeight)) {
                feedLink(gcodePath, side, previous, span, link);
            } else {
                gcodePath.addSegment(SegmentType.MOVE, height(travelHeight));
                gcodePath.addSegment(SegmentType.MOVE, position(side.positions[span.first], side.lines[line], travelHeight));
                gcodePath.addSegment(new Segment(SegmentType.POINT, height(startHeight), null, null, source.getFeedRate()));
            }
        } else {
            if (previous != null) {
                gcodePath.addSegment(SegmentType.MOVE, height(safeHeight));
            }
            moveTo(gcodePath, side, line, span.first, safeHeight);
            gcodePath.addSegment(new Segment(SegmentType.POINT, height(startHeight), null, null, source.getFeedRate()));
        }

        List<double[]> path = surfacePath(side.positions, side.heights[line], span.first, span.last, PATH_TOLERANCE);
        for (int i = 1; i < path.size(); i++) {
            feed(gcodePath, position(path.get(i)[0], side.lines[line], path.get(i)[1]));
        }
    }

    /**
     * The path along the line of the previous part, from its end to where the next part starts,
     * high enough to clear the model on both lines so that the tool can step straight over at the end.
     */
    private static List<double[]> linkPath(Side side, Span previous, Span span) {
        double[] heights = new double[side.positions.length];
        for (int i = Math.min(previous.last, span.first); i <= Math.max(previous.last, span.first); i++) {
            heights[i] = Math.max(side.heights[previous.line][i], side.heights[span.line][i]);
        }
        return surfacePath(side.positions, heights, previous.last, span.first, PATH_TOLERANCE);
    }

    private static double highestBetween(List<double[]> link) {
        double highest = Double.NEGATIVE_INFINITY;
        for (double[] point : link) {
            highest = Math.max(highest, point[1]);
        }
        return highest;
    }

    /**
     * Whether following the model to the next part takes less time than lifting over it, which
     * is mostly the time it takes to plunge back down.
     */
    private boolean isFasterToFeed(Side side, Span previous, Span span, List<double[]> link, double travelHeight) {
        double length = Math.abs(link.getFirst()[1] - side.heights[previous.line][previous.last])
                + Math.abs(side.lines[span.line] - side.lines[previous.line])
                + Math.abs(link.getLast()[1] - side.heights[span.line][span.first]);
        for (int i = 1; i < link.size(); i++) {
            length += Math.hypot(link.get(i)[0] - link.get(i - 1)[0], link.get(i)[1] - link.get(i - 1)[1]);
        }
        double plungeDepth = travelHeight - side.heights[span.line][span.first];
        return length / Math.max(source.getFeedRate(), 1) <= plungeDepth / Math.max(settings.getPlungeSpeed(), 1);
    }

    private void feedLink(GcodePath gcodePath, Side side, Span previous, Span span, List<double[]> link) {
        double previousLine = side.lines[previous.line];
        if (link.getFirst()[1] > side.heights[previous.line][previous.last]) {
            feed(gcodePath, height(link.getFirst()[1]));
        }
        for (int i = 1; i < link.size(); i++) {
            feed(gcodePath, position(link.get(i)[0], previousLine, link.get(i)[1]));
        }
        if (span.line != previous.line) {
            feed(gcodePath, position(side.positions[span.first], side.lines[span.line], link.getLast()[1]));
        }
        double startHeight = side.heights[span.line][span.first];
        if (startHeight < link.getLast()[1]) {
            feed(gcodePath, height(startHeight));
        }
    }

    /**
     * The parts of a line where the tool cuts.
     *
     * @return the first and last position of each part, in the direction the line is cut
     */
    private static List<Span> engagedSpans(Side side, int line, boolean reverse) {
        boolean[] cut = side.cut[line];
        List<Span> spans = new ArrayList<>();
        int first = -1;
        int last = -1;
        for (int i = 0; i < cut.length; i++) {
            if (!cut[i]) {
                continue;
            }
            if (first >= 0 && i > last + 1) {
                spans.add(new Span(line, first, last));
                first = -1;
            }
            if (first < 0) {
                first = i;
            }
            last = i;
        }
        if (first >= 0) {
            spans.add(new Span(line, first, last));
        }
        if (reverse) {
            List<Span> reversed = new ArrayList<>(spans.size());
            for (int i = spans.size() - 1; i >= 0; i--) {
                Span span = spans.get(i);
                reversed.add(new Span(line, span.last, span.first));
            }
            return reversed;
        }
        return spans;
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
     * position along it, together with where the tool cuts.
     */
    private record Side(double angle, double[] positions, double[] lines, double[][] heights, boolean[][] cut) {
    }

    /**
     * The part of a line that is cut, from the first to the last position in the direction it is cut.
     */
    private record Span(int line, int first, int last) {
    }
}
