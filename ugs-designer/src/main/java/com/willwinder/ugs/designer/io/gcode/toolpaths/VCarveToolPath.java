/*
    Copyright 2026 Will Winder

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
import com.willwinder.ugs.designer.entities.cuttable.Direction;
import com.willwinder.ugs.designer.io.gcode.path.GcodePath;
import com.willwinder.ugs.designer.model.Settings;
import com.willwinder.universalgcodesender.model.PartialPosition;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.LineSegment;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.operation.distance.IndexedFacetDistance;

import java.awt.geom.Area;
import java.util.ArrayList;
import java.util.List;

/**
 * Carves a shape with a V-shaped bit by running the tool along the centre line of the shape and
 * varying its height. A V-shaped bit cuts a wider line the deeper it is lowered, so following the
 * centre line at the depth where the bit is exactly as wide as the shape reproduces the shape
 * itself: strokes taper as they narrow and corners come to a point.
 * <p>
 * The target depth is the deepest the tool is allowed to go, which limits how wide a line the bit
 * can open up. Wherever the shape is wider than that, the centre line cannot describe it any more,
 * and the part that is out of reach is cleared as a flat bottomed pocket at the target depth
 * instead.
 * <p>
 * The tool is never plunged straight down into the material, see {@link VCarveSequencer}.
 *
 * @author Joacim Breiler
 */
public class VCarveToolPath extends AbstractToolPath {
    private final Cuttable source;

    public VCarveToolPath(Settings settings, Cuttable source) {
        super(settings);
        this.source = source;
    }

    @Override
    protected boolean supportsRamping() {
        return false;
    }

    @Override
    public void appendGcodePath(GcodePath gcodePath, Settings settings) {
        if (getTargetDepth() <= getStartDepth()) {
            return;
        }

        Geometry shape = ToolPathUtils.convertAreaToGeometry(new Area(source.getShape()), getGeometryFactory(), settings.getFlatnessPrecision());
        if (shape.isEmpty() || shape.getArea() <= 0) {
            return;
        }

        // How much wider the carved line gets for every millimeter the tool is lowered
        double widthPerDepth = Math.tan(Math.toRadians(settings.getVBitAngle() / 2d));
        double maxCarveRadius = (getTargetDepth() - getStartDepth()) * widthPerDepth;

        List<List<PartialPosition>> carves = new ArrayList<>();
        addCentreLines(carves, shape, settings, widthPerDepth, maxCarveRadius);

        List<List<PartialPosition>> pockets = new ArrayList<>();
        Geometry pocketArea = shape.buffer(-maxCarveRadius);
        addPocket(pockets, pocketArea, settings, maxCarveRadius);

        // The contours of the pockets have been simplified and may be off by as much as the precision
        double precision = settings.getFlatnessPrecision();
        double ringSpacing = calculatePocketCuttingDiameter(settings, maxCarveRadius) * clampedStepOver(settings);
        VCarveSequencer sequencer = new VCarveSequencer(carves, pockets, pocketArea.buffer(precision), getStartDepth(),
                precision * 1.5, ringSpacing + precision * 2);
        addToGcodePath(gcodePath, sequencer.sequence(), source);
    }

    private void addCentreLines(List<List<PartialPosition>> coordinateList, Geometry shape, Settings settings, double widthPerDepth, double maxCarveRadius) {
        IndexedFacetDistance outlineDistance = new IndexedFacetDistance(shape.getBoundary());
        double resolution = calculateResolution(settings, widthPerDepth);

        for (LineString centreLine : MedialAxis.compute(shape, resolution, settings.getFlatnessPrecision())) {
            List<PartialPosition> carve = new ArrayList<>();
            Coordinate previous = null;
            double previousRadius = 0;
            for (Coordinate coordinate : centreLine.getCoordinates()) {
                double radius = outlineDistance.distance(ToolPathUtils.GEOMETRY_FACTORY.createPoint(coordinate));
                if (previous != null && (radius > maxCarveRadius) != (previousRadius > maxCarveRadius)) {
                    // Carve all the way up to the edge of the pocket, so that it can be entered from there
                    double ratio = (maxCarveRadius - previousRadius) / (radius - previousRadius);
                    Coordinate pocketEdge = new LineSegment(previous, coordinate).pointAlong(ratio);
                    carve.add(ToolPathUtils.toPartialPosition(pocketEdge, getTargetDepth()));
                }

                if (radius > maxCarveRadius) {
                    // Out of reach of the bit, so the pocket takes over from here
                    addCarve(coordinateList, carve);
                    carve = new ArrayList<>();
                } else {
                    double depth = getStartDepth() + (radius / widthPerDepth);
                    carve.add(ToolPathUtils.toPartialPosition(coordinate, depth));
                }
                previous = coordinate;
                previousRadius = radius;
            }
            addCarve(coordinateList, carve);
        }
    }

    /**
     * Clears what the bit could not open up wide enough to reach, at the target depth. The
     * outermost ring is the contour where the flank of the bit still just touches the outline of
     * the shape, and the rings inside it clear the flat bottom that is left within.
     */
    private void addPocket(List<List<PartialPosition>> coordinateList, Geometry core, Settings settings, double maxCarveRadius) {
        if (core.isEmpty()) {
            return;
        }

        double cuttingDiameter = calculatePocketCuttingDiameter(settings, maxCarveRadius);
        List<Geometry> rings = ToolPathUtils.bufferAndCollectGeometries(core, 0, cuttingDiameter, clampedStepOver(settings), settings.getFlatnessPrecision());
        rings.sort(new GeometrySizeComparator());

        ToolPathUtils.addGeometriesToCoordinatesList(core, rings, coordinateList, getTargetDepth(), source.getDirection() == Direction.CLIMB);
    }

    /**
     * At the target depth the bit is only as wide as the cone it has opened up, unless it is buried
     * past its full diameter. Stepping over by less than the contours are accurate to would only add
     * passes that cannot clear anything, so that is as narrow as it gets.
     */
    private static double calculatePocketCuttingDiameter(Settings settings, double maxCarveRadius) {
        return Math.max(settings.getFlatnessPrecision() / clampedStepOver(settings),
                Math.min(settings.getToolDiameter(), maxCarveRadius * 2));
    }

    /**
     * How finely to follow the centre line. Moving sideways by more than the tool step over would
     * engage more of the bit than intended, while moving down by more than the depth per pass
     * would turn the sloping wall into visible steps — so the tighter of the two wins.
     */
    private double calculateResolution(Settings settings, double widthPerDepth) {
        double sideways = settings.getToolDiameter() * clampedStepOver(settings);
        double downwards = settings.getDepthPerPass() * widthPerDepth;
        return Math.max(0.01, Math.min(sideways, downwards));
    }

    private static double clampedStepOver(Settings settings) {
        return Math.clamp(Math.abs(settings.getToolStepOver()), 0.01, 1.0);
    }

    private static void addCarve(List<List<PartialPosition>> coordinateList, List<PartialPosition> carve) {
        if (carve.size() > 1) {
            coordinateList.add(carve);
        }
    }
}
