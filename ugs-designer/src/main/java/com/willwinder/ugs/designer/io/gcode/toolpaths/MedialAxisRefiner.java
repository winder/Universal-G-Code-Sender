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

import org.locationtech.jts.algorithm.locate.IndexedPointInAreaLocator;
import org.locationtech.jts.algorithm.locate.PointOnGeometryLocator;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.LineSegment;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Location;
import org.locationtech.jts.geom.Triangle;
import org.locationtech.jts.math.Vector2D;
import org.locationtech.jts.operation.distance.IndexedFacetDistance;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Moves lines running close to the middle of a shape to the exact middle of it, where they are as far
 * from the outline on both sides. This straightens out lines that zigzag around the middle.
 *
 * @author Joacim Breiler
 */
class MedialAxisRefiner {
    /**
     * How close to the exact middle in millimeters the points are placed
     */
    private static final double CENTRE_TOLERANCE = 0.0001;
    private static final double COINCIDING_DISTANCE = CENTRE_TOLERANCE * 10;
    private static final double MINIMUM_PRECISION = 0.005;
    private static final int MAX_ITERATIONS = 50;
    private static final int MAX_SUBDIVISIONS = 10;

    private final IndexedFacetDistance outline;
    private final PointOnGeometryLocator shape;
    private final double maximumRadius;
    private final double precision;
    private final double maximumSpacing;

    /**
     * @param polygon        the shape to find the middle of
     * @param precision      how far the lines may stray from the middle in between their points
     * @param maximumSpacing how far apart the points of the lines may be
     */
    MedialAxisRefiner(Geometry polygon, double precision, double maximumSpacing) {
        this.outline = new IndexedFacetDistance(polygon.getBoundary());
        this.shape = new IndexedPointInAreaLocator(polygon);
        this.maximumRadius = polygon.getEnvelopeInternal().getDiameter();
        this.precision = Math.max(precision, MINIMUM_PRECISION);
        this.maximumSpacing = maximumSpacing;
    }

    /**
     * @param lines     the lines to move to the middle
     * @param junctions the points where lines meet, with the points on the outline surrounding each
     * @return the lines through the middle, still meeting each other in the same points
     */
    List<LineString> refine(List<LineString> lines, Map<Coordinate, Coordinate[]> junctions) {
        List<LineString> refined = new ArrayList<>();
        for (LineString line : lines) {
            List<Coordinate> centred = new ArrayList<>();
            for (Coordinate coordinate : line.getCoordinates()) {
                centred.add(junctions.containsKey(coordinate)
                        ? centreOfJunction(coordinate, junctions.get(coordinate))
                        : centre(coordinate));
            }
            removeCoincidingPoints(centred);

            if (centred.size() > 2 || centred.getFirst().distance(centred.getLast()) > COINCIDING_DISTANCE) {
                refined.add(ToolPathUtils.GEOMETRY_FACTORY.createLineString(subdivide(centred).toArray(Coordinate[]::new)));
            }
        }
        return refined;
    }

    /**
     * Finds the centre of the largest circle that fits within the outline while touching it at the
     * point closest to the given coordinate. Starting out too large, the circle is shrunk to touch
     * whatever part of the outline that is within it until nothing is.
     */
    private Coordinate centre(Coordinate coordinate) {
        Coordinate touching = nearestOnOutline(coordinate);
        double distance = coordinate.distance(touching);
        if (distance < CENTRE_TOLERANCE) {
            return coordinate;
        }

        LineSegment outwards = new LineSegment(touching, coordinate);
        Vector2D direction = Vector2D.create(touching, coordinate).normalize();
        double radius = maximumRadius;
        for (int i = 0; i < MAX_ITERATIONS; i++) {
            Coordinate centre = outwards.pointAlong(radius / distance);
            Coordinate nearest = nearestOnOutline(centre);
            if (centre.distance(nearest) >= radius - CENTRE_TOLERANCE) {
                return centre;
            }

            double reach = touching.distance(nearest);
            radius = (reach * reach) / (2 * Vector2D.create(touching, nearest).dot(direction));
            if (!(radius > distance)) {
                return coordinate;
            }
        }
        return coordinate;
    }

    /**
     * Where lines meet they are equally far from three parts of the outline, which is the centre of the
     * circle through a point on each. Those points are moved along the outline to where the circle only
     * just touches it. Looking for them from halfway to the centre keeps them on their own part.
     */
    private Coordinate centreOfJunction(Coordinate junction, Coordinate[] surrounding) {
        Coordinate[] touching = Arrays.copyOf(surrounding, 3);
        Coordinate centre = Triangle.circumcentre(touching[0], touching[1], touching[2]);
        for (int i = 0; i < MAX_ITERATIONS && shape.locate(centre) == Location.INTERIOR; i++) {
            for (int corner = 0; corner < touching.length; corner++) {
                touching[corner] = nearestOnOutline(LineSegment.midPoint(centre, touching[corner]));
            }

            Coordinate previous = centre;
            centre = Triangle.circumcentre(touching[0], touching[1], touching[2]);
            if (centre.distance(previous) < CENTRE_TOLERANCE) {
                boolean isTouchingAll = distanceToOutline(centre) >= centre.distance(touching[0]) - precision;
                return isTouchingAll && shape.locate(centre) == Location.INTERIOR ? centre : centre(junction);
            }
        }
        return centre(junction);
    }

    /**
     * Points from either side of the middle often end up in the same place. The ends are left alone, as
     * those are what connects the line to the others.
     */
    private static void removeCoincidingPoints(List<Coordinate> coordinates) {
        for (int i = coordinates.size() - 2; i > 0; i--) {
            Coordinate coordinate = coordinates.get(i);
            if (coordinate.distance(coordinates.get(i + 1)) < COINCIDING_DISTANCE
                    || coordinate.distance(coordinates.getFirst()) < COINCIDING_DISTANCE) {
                coordinates.remove(i);
            }
        }
    }

    /**
     * The middle curves where a corner sticks into the shape, which takes more points to follow.
     */
    private List<Coordinate> subdivide(List<Coordinate> coordinates) {
        List<Coordinate> result = new ArrayList<>();
        result.add(coordinates.getFirst());
        for (int i = 1; i < coordinates.size(); i++) {
            addSubdivided(result, coordinates.get(i - 1), coordinates.get(i), MAX_SUBDIVISIONS);
        }
        return result;
    }

    private void addSubdivided(List<Coordinate> result, Coordinate from, Coordinate to, int subdivisionsLeft) {
        double length = from.distance(to);
        if (subdivisionsLeft > 0 && length > precision) {
            LineSegment segment = new LineSegment(from, to);
            Coordinate middle = centre(segment.midPoint());
            boolean isBetween = middle.distance(from) < length && middle.distance(to) < length;
            if (isBetween && (length > maximumSpacing || isStraying(segment, middle))) {
                addSubdivided(result, from, middle, subdivisionsLeft - 1);
                addSubdivided(result, middle, to, subdivisionsLeft - 1);
                return;
            }
        }
        result.add(to);
    }

    private boolean isStraying(LineSegment segment, Coordinate middle) {
        double ratio = segment.segmentFraction(middle);
        double expectedDistance = distanceToOutline(segment.p0) * (1 - ratio) + distanceToOutline(segment.p1) * ratio;
        return segment.distance(middle) > precision || Math.abs(distanceToOutline(middle) - expectedDistance) > precision;
    }

    private double distanceToOutline(Coordinate coordinate) {
        return coordinate.distance(nearestOnOutline(coordinate));
    }

    private Coordinate nearestOnOutline(Coordinate coordinate) {
        return outline.nearestPoints(ToolPathUtils.GEOMETRY_FACTORY.createPoint(coordinate))[0];
    }
}
