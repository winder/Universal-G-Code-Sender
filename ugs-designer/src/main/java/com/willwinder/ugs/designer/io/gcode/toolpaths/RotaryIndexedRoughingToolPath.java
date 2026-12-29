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
import java.util.ArrayList;
import java.util.List;

/**
 * Clears the stock around a {@link MeshModel} on a rotary axis from a number of fixed sides, the
 * {@link MeshStrategy#INDEXED_ROUGHING}, see {@link IndexedSides}. It removes everything the tool can
 * reach from those sides down to the stock to leave, also where the model faces the rotary axis and
 * roughing while turning the stock can not reach.
 * <p>
 * The stock is cleared in layers from the outside in, every side for each layer before going
 * deeper, so that no cut is deeper than the depth per pass. What is left of the stock is kept in a
 * {@link VoxelStock}, and the tool only cuts where material is left, so it does not cut the air
 * where an earlier layer or another side has already cleared the stock.
 * <p>
 * Z zero is the center of the rotary axis. As for the indexed finish, the tool goes no more than a
 * millimeter beyond the center of the stock and never deeper below the round stock than the reach
 * of the tool, see {@link Settings#getToolReach()}.
 *
 * @author Joacim Breiler
 */
public class RotaryIndexedRoughingToolPath extends AbstractToolPath {
    private static final double MIN_VOXEL_SIZE = 0.2;
    private static final double MAX_VOXEL_SIZE = 0.5;

    private final MeshModel source;

    public RotaryIndexedRoughingToolPath(Settings settings, Cuttable source) {
        super(settings);
        if (!(source instanceof MeshModel meshModel) || !meshModel.isRotary() || meshModel.getStrategy() != MeshStrategy.INDEXED_ROUGHING) {
            throw new IllegalArgumentException("Source is not a 3D model with a rotary axis and an indexed roughing");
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

        double toolRadius = Math.max(0, settings.getToolDiameter() / 2);
        double cellSize = cellSize(toolRadius);
        double lineSpacing = Math.max(0.1, settings.getToolDiameter() * clamp(settings.getToolStepOver(), 0.01, 1.0));
        Rectangle2D.Double bounds = mesh.getBounds();
        double[] positions = positions(bounds.x, bounds.getMaxX(), positionStep(settings, cellSize));
        double[] lines = positions(-stockRadius, stockRadius, lineSpacing);

        double reach = settings.hasToolReach() ? settings.getToolReach() : Double.POSITIVE_INFINITY;
        double depth = Math.min(reach, stockRadius + PAST_CENTER);
        List<Side> sides = sampleSides(mesh, positions, lines, stockRadius, footprint(settings, cellSize, depth));
        VoxelStock stock = VoxelStock.cylinder(positions[0] - toolRadius, positions[positions.length - 1] + toolRadius,
                stockRadius, clamp(toolRadius / 2, MIN_VOXEL_SIZE, MAX_VOXEL_SIZE));
        // Above a layer the earlier layers have cleared the way, so no more of a tapered tool than a layer is deep takes away stock
        RotarySampling.Footprint tool = footprint(settings, stock.getVoxelSize(), Math.min(depth, Math.max(0.01, settings.getDepthPerPass())));
        double minimumCut = stock.getVoxelSize();

        RotaryIndexedSideCutter cutter = new RotaryIndexedSideCutter(source, settings, safeHeight);
        for (double level : levels(sides, stockRadius)) {
            for (Side side : sides) {
                abortIfInterrupted();
                VoxelStock.SideView view = stock.view(side.angle, positions, lines, tool);
                double[][] heights = new double[lines.length][positions.length];
                double[][] clearance = new double[lines.length][positions.length];
                boolean[][] cut = new boolean[lines.length][positions.length];
                boolean cutsAnything = false;
                for (int line = 0; line < lines.length; line++) {
                    double[] stockHeights = view.tipHeights(line);
                    double[] materialHeights = view.materialHeights(line);
                    for (int i = 0; i < positions.length; i++) {
                        heights[line][i] = Math.max(level, side.floors[line][i]);
                        clearance[line][i] = Math.max(heights[line][i], stockHeights[i]);
                        cut[line][i] = materialHeights[i] > heights[line][i] + minimumCut;
                        cutsAnything |= cut[line][i];
                    }
                    view.cut(line, heights[line], cut[line]);
                }
                if (cutsAnything) {
                    cutter.cutSide(gcodePath, new RotaryIndexedSideCutter.Side(side.angle, positions, lines, heights, cut, clearance));
                    stock.cut(side.angle, positions, lines, heights, cut, tool);
                }
            }
        }
        gcodePath.addSegment(SegmentType.MOVE, RotaryIndexedSideCutter.height(safeHeight));
    }

    /**
     * Finds how low the tool tip may go on each side, which is where it would come within the stock
     * to leave of the model, but no deeper than the tool reaches into the stock and no further beyond
     * the center of the stock than allowed.
     */
    private List<Side> sampleSides(StlMesh mesh, double[] positions, double[] lines, double stockRadius, RotarySampling.Footprint tool) {
        double toolRadius = Math.max(0, settings.getToolDiameter() / 2);
        double stockToLeave = Math.max(0, source.getStockToLeave());
        // A tool grown by the stock to leave, lifted for its tip to stay that far from the model
        RotarySampling.Footprint grown = tool.grown(stockToLeave);
        double lift = settings.getToolShape() == EndmillShape.V_BIT
                ? stockToLeave * Math.sqrt(1 + tool.coneSlope() * tool.coneSlope())
                : stockToLeave;

        double reach = settings.hasToolReach() ? settings.getToolReach() : Double.POSITIVE_INFINITY;
        int count = source.getIndexedSides().getCount();
        float[] turned = new float[mesh.getCoordinates().length];
        List<Side> sides = new ArrayList<>(count);
        for (int side = 0; side < count; side++) {
            abortIfInterrupted();
            double angle = 360d * side / count;
            turn(mesh.getCoordinates(), turned, Math.toRadians(angle));
            double[][] floors = tipHeights(new StlMesh(turned), positions, lines, grown);
            for (int line = 0; line < lines.length; line++) {
                double lowest = Math.max(-PAST_CENTER, stockTopUnderTool(lines[line], stockRadius, toolRadius) - reach);
                for (int i = 0; i < positions.length; i++) {
                    floors[line][i] = Math.max(lowest, floors[line][i] + lift);
                }
            }
            sides.add(new Side(angle, floors));
        }
        return sides;
    }

    /**
     * The heights of the layers, from the outside of the stock in by the depth per pass, down to the
     * lowest the tool goes on any side.
     */
    private List<Double> levels(List<Side> sides, double stockRadius) {
        double bottom = Double.POSITIVE_INFINITY;
        for (Side side : sides) {
            for (double[] floors : side.floors) {
                for (double floor : floors) {
                    bottom = Math.min(bottom, floor);
                }
            }
        }

        double depthPerPass = Math.max(0.01, settings.getDepthPerPass());
        List<Double> levels = new ArrayList<>();
        for (double level = stockRadius - depthPerPass; level > bottom; level -= depthPerPass) {
            levels.add(level);
        }
        levels.add(bottom);
        return levels;
    }

    /**
     * How low the tool tip may go on one side, for each line across the rotary axis and each
     * position along it.
     */
    private record Side(double angle, double[][] floors) {
    }
}
