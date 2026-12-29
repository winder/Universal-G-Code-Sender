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
import com.willwinder.ugs.designer.io.gcode.path.GcodePath;
import com.willwinder.ugs.designer.io.gcode.path.Segment;
import com.willwinder.ugs.designer.io.gcode.path.SegmentType;
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.ugs.designer.model.Settings;
import com.willwinder.ugs.designer.model.toollibrary.EndmillShape;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.PAST_CENTER;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.abortIfInterrupted;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.cellSize;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.footprint;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.positionStep;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.positions;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.stockTopUnderTool;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.tipHeights;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.toRotaryFrame;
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
 * Z zero is the center of the rotary axis. The tool goes no more than a millimeter beyond the center
 * of the stock, as the half beyond it is carved from the opposite side, and never deeper below the
 * round stock than the reach of the tool, see {@link Settings#getToolReach()}. When the reach is not
 * known only the center of the stock limits the depth. It is meant to follow a roughing and finish
 * of the model while turning, which leave little stock for it. It therefore only cuts where the round stock
 * could be left and the tool touches the model or is near enough to clean along its sides. Where
 * the tool would only go down to its lowest without touching the model the roughing has already
 * cleared the stock, and the tool travels over it at the safe height above the model.
 * <p>
 * Each side only carves what it faces best. Where the model slopes away from a side the tool would
 * cut it with its flank, deep down beside the model, while the side next to it carves the same
 * surface from above. Such a slope is left to the side next to it when the tool reaches it from
 * there, so the sides of the model are not carved over again from every side, and a tool that gets
 * wider above its tip is kept from going deep beside them.
 *
 * @author Joacim Breiler
 */
public class RotaryIndexedToolPath extends AbstractToolPath {
    private static final double EPSILON = 1e-6;
    // How much better the next side has to face a surface to have it left to it, which is how much the sides overlap
    private static final double SIDE_OVERLAP = Math.toRadians(6);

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

        Sides sides = sampleSides(mesh, stockRadius);
        RotaryIndexedSideCutter cutter = new RotaryIndexedSideCutter(source, settings, safeHeight);
        for (int side = 0; side < sides.count(); side++) {
            abortIfInterrupted();
            cutter.cutSide(gcodePath, cutsOfSide(sides, side));
        }
        gcodePath.addSegment(SegmentType.MOVE, RotaryIndexedSideCutter.height(safeHeight));
    }

    /**
     * Finds how low the tool tip may go at each position along each line of every side, which is
     * where it would touch the model.
     */
    private Sides sampleSides(StlMesh mesh, double stockRadius) {
        double toolRadius = Math.max(0, settings.getToolDiameter() / 2);
        double cellSize = cellSize(toolRadius);
        double lineSpacing = Math.max(0.1, settings.getToolDiameter() * clamp(settings.getToolStepOver(), 0.01, 1.0));
        double reach = settings.hasToolReach() ? settings.getToolReach() : Double.POSITIVE_INFINITY;
        RotarySampling.Footprint footprint = footprint(settings, cellSize, Math.min(reach, stockRadius + PAST_CENTER));

        Rectangle2D.Double bounds = mesh.getBounds();
        double[] positions = positions(bounds.x, bounds.getMaxX(), positionStep(settings, cellSize));
        double[] lines = positions(-stockRadius, stockRadius, lineSpacing);
        double[] stockTops = new double[lines.length];
        double[] lowest = new double[lines.length];
        for (int line = 0; line < lines.length; line++) {
            stockTops[line] = stockTopUnderTool(lines[line], stockRadius, toolRadius);
            lowest[line] = Math.max(-PAST_CENTER, stockTops[line] - reach);
        }

        int count = source.getIndexedSides().getCount();
        float[] turned = new float[mesh.getCoordinates().length];
        double[][][] tipHeights = new double[count][][];
        for (int side = 0; side < count; side++) {
            abortIfInterrupted();
            turn(mesh.getCoordinates(), turned, Math.toRadians(360d * side / count));
            tipHeights[side] = tipHeights(new StlMesh(turned), positions, lines, footprint);
        }

        // The center of a ball stays where it is however the tool is turned, which the tip of another tool does as well
        double centerHeight = settings.getToolShape() == EndmillShape.BALL ? toolRadius : 0;
        return new Sides(positions, lines, stockTops, lowest, tipHeights, centerHeight, Math.max(2 * toolRadius, EPSILON), cellSize);
    }

    /**
     * Finds where the tool cuts on one side: where it touches the model below the round stock, or
     * is near enough to clean along its sides, unless that is left to the side next to it.
     */
    private static RotaryIndexedSideCutter.Side cutsOfSide(Sides sides, int side) {
        double[] positions = sides.positions;
        double[] lines = sides.lines;
        double[][] tipHeights = sides.tipHeights[side];
        double[][] heights = new double[lines.length][positions.length];
        boolean[][] cut = new boolean[lines.length][positions.length];
        for (int line = 0; line < lines.length; line++) {
            abortIfInterrupted();
            for (int i = 0; i < positions.length; i++) {
                heights[line][i] = Math.max(sides.lowest[line], tipHeights[line][i]);
                if (heights[line][i] >= sides.stockTops[line] - EPSILON) {
                    continue;
                }

                double[] facing = sides.isTouching(side, line, i) ? facingOfModel(sides, side, line, i) : facingOfNearestSide(sides, side, line, i);
                cut[line][i] = facing != null && !isLeftToNextSide(sides, side, line, i, heights[line][i], facing);
            }
        }
        return new RotaryIndexedSideCutter.Side(360d * side / sides.count(), positions, lines, heights, cut, heights);
    }

    /**
     * Which way the model faces where the tool touches it, from how the height of the tool tip
     * changes around it. The gentler of the slopes on either side counts, so that the tool faces
     * the model as it does on the flat beside an edge all the way up to the edge.
     *
     * @return how far the model faces across the rotary axis and how far it faces up, of a length of one
     */
    private static double[] facingOfModel(Sides sides, int side, int line, int position) {
        double[][] tipHeights = sides.tipHeights[side];
        double height = tipHeights[line][position];
        double along = gentlestSlope(
                position > 0 ? tipHeights[line][position - 1] : Double.NEGATIVE_INFINITY, height,
                position < sides.positions.length - 1 ? tipHeights[line][position + 1] : Double.NEGATIVE_INFINITY, sides.positionStep());
        double across = gentlestSlope(
                line > 0 ? tipHeights[line - 1][position] : Double.NEGATIVE_INFINITY, height,
                line < sides.lines.length - 1 ? tipHeights[line + 1][position] : Double.NEGATIVE_INFINITY, sides.lineStep());
        double length = Math.sqrt(1 + along * along + across * across);
        return new double[]{-across / length, 1 / length};
    }

    private static double gentlestSlope(double before, double height, double after, double step) {
        double rising = (height - before) / step;
        double falling = (after - height) / step;
        if (rising > 0 && falling > 0) {
            return Math.min(rising, falling);
        }
        if (rising < 0 && falling < 0) {
            return Math.max(rising, falling);
        }
        return 0;
    }

    /**
     * Which way the side of the model faces where the tool goes down beside it without touching it,
     * which is from the nearest place it touches the model towards the tool.
     *
     * @return how far the side faces across the rotary axis and how far it faces up, which it does
     * not, or null if the tool is too far from the model to clean along its side
     */
    private static double[] facingOfNearestSide(Sides sides, int side, int line, int position) {
        double distance = sides.cleaningDistance;
        int lineWindow = (int) Math.ceil(distance / sides.lineStep());
        int positionWindow = (int) Math.ceil(distance / sides.positionStep());
        double nearest = distance * distance;
        double[] facing = null;
        for (int otherLine = Math.max(0, line - lineWindow); otherLine <= Math.min(sides.lines.length - 1, line + lineWindow); otherLine++) {
            double across = sides.lines[line] - sides.lines[otherLine];
            for (int other = Math.max(0, position - positionWindow); other <= Math.min(sides.positions.length - 1, position + positionWindow); other++) {
                double along = sides.positions[position] - sides.positions[other];
                double squaredDistance = across * across + along * along;
                if (squaredDistance <= nearest && sides.isTouching(side, otherLine, other)) {
                    nearest = squaredDistance;
                    facing = new double[]{squaredDistance > 0 ? across / Math.sqrt(squaredDistance) : 0, 0};
                }
            }
        }
        return facing;
    }

    /**
     * Whether what the tool cuts at a position is left to one of the sides next to this one: the
     * model there faces that side better than this one, and the tool reaches as far from there.
     *
     * @param height the height of the tool tip
     * @param facing how far the model faces across the rotary axis and how far it faces up
     */
    private static boolean isLeftToNextSide(Sides sides, int side, int line, int position, double height, double[] facing) {
        double angle = Math.acos(clamp(facing[1], -1, 1));
        double across = sides.lines[line];
        double centerHeight = height + sides.centerHeight;
        for (int direction = -1; direction <= 1; direction += 2) {
            double turn = direction * 2 * Math.PI / sides.count();
            double sin = Math.sin(turn);
            double cos = Math.cos(turn);
            double angleFromNextSide = Math.acos(clamp(facing[0] * sin + facing[1] * cos, -1, 1));
            if (angleFromNextSide > angle - SIDE_OVERLAP) {
                continue;
            }

            int nextSide = Math.floorMod(side + direction, sides.count());
            if (sides.reaches(nextSide, position, across * cos - centerHeight * sin, across * sin + centerHeight * cos - sides.centerHeight)) {
                return true;
            }
        }
        return false;
    }

    /**
     * How low the tool tip may go on every side, with the model turned to face the tool as in
     * {@link RotarySampling#turn}.
     *
     * @param positions        the positions along the rotary axis
     * @param lines            the lines across the rotary axis
     * @param stockTops        the highest the round stock reaches under the tool, by line
     * @param lowest           the lowest the tool tip goes, by line
     * @param tipHeights       how low the tool tip may go without touching the model, by side, line and position
     * @param centerHeight     how far above the tool tip the point is that tells where the tool is, seen from any side
     * @param cleaningDistance how far from where it touches the model the tool cleans along its sides
     * @param tolerance        how much the height of the tool tip may be off
     */
    private record Sides(double[] positions, double[] lines, double[] stockTops, double[] lowest, double[][][] tipHeights,
                         double centerHeight, double cleaningDistance, double tolerance) {
        int count() {
            return tipHeights.length;
        }

        double lineStep() {
            return lines.length > 1 ? lines[1] - lines[0] : cleaningDistance;
        }

        double positionStep() {
            return positions.length > 1 ? positions[1] - positions[0] : cleaningDistance;
        }

        boolean isTouching(int side, int line, int position) {
            return tipHeights[side][line][position] > lowest[line] + EPSILON;
        }

        /**
         * Whether the tool gets at least as low as a height on a side, where it touches the model
         * on the lines on both sides of it.
         */
        boolean reaches(int side, int position, double across, double height) {
            double line = (across - lines[0]) / lineStep();
            int before = (int) Math.floor(line);
            if (before < 0 || before >= lines.length - 1 || !isTouching(side, before, position) || !isTouching(side, before + 1, position)) {
                return false;
            }
            double tipHeight = tipHeights[side][before][position]
                    + (tipHeights[side][before + 1][position] - tipHeights[side][before][position]) * (line - before);
            return tipHeight <= height + tolerance;
        }
    }
}
