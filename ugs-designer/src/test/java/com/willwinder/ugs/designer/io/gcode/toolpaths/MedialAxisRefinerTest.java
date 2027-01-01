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

import org.junit.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Point;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MedialAxisRefinerTest {
    private static final double TOLERANCE = 0.001;
    private static final double PRECISION = 0.01;

    @Test
    public void refine_shouldStraightenLinesZigzaggingAroundTheMiddle() {
        // Given
        LineString zigzag = createLine(5, 1.8, 6, 2.3, 7, 1.7, 8, 2.1);
        MedialAxisRefiner refiner = new MedialAxisRefiner(createRectangle(0, 0, 20, 4), PRECISION, 1);

        // When
        List<LineString> refined = refiner.refine(List.of(zigzag), Map.of());

        // Then
        assertEquals(1, refined.size());
        for (Coordinate coordinate : refined.getFirst().getCoordinates()) {
            assertEquals(2, coordinate.y, TOLERANCE);
        }
    }

    @Test
    public void refine_shouldFollowTheDiagonalOutOfACorner() {
        // Given
        LineString stairs = createLine(0, 0, 0.5, 0.5, 0.5, 1, 1, 1, 1, 1.5, 1.5, 1.5);
        MedialAxisRefiner refiner = new MedialAxisRefiner(createRectangle(0, 0, 20, 10), PRECISION, 1);

        // When
        List<LineString> refined = refiner.refine(List.of(stairs), Map.of());

        // Then
        assertEquals(1, refined.size());
        assertEquals(new Coordinate(0, 0), refined.getFirst().getCoordinateN(0));
        for (Coordinate coordinate : refined.getFirst().getCoordinates()) {
            assertEquals(coordinate.x, coordinate.y, TOLERANCE);
        }
    }

    @Test
    public void refine_shouldPlaceJunctionsAsFarFromAllSides() {
        // Given
        Coordinate junction = new Coordinate(1.8, 2.1);
        Coordinate[] surrounding = {new Coordinate(0, 2.3), new Coordinate(1.7, 0), new Coordinate(2.4, 4)};
        LineString line = createLine(junction.x, junction.y, 5, 2);
        MedialAxisRefiner refiner = new MedialAxisRefiner(createRectangle(0, 0, 20, 4), PRECISION, 10);

        // When
        List<LineString> refined = refiner.refine(List.of(line), Map.of(junction, surrounding));

        // Then
        Coordinate start = refined.getFirst().getCoordinateN(0);
        assertEquals(2, start.x, TOLERANCE);
        assertEquals(2, start.y, TOLERANCE);
    }

    @Test
    public void refine_shouldAddPointsWhereTheMiddleIsCurved() {
        // Given
        Geometry shape = createRectangle(0, 0, 20, 20).difference(createRectangle(4, 0, 20, 16));
        LineString shortcut = createLine(2, 16, 4, 18);
        MedialAxisRefiner refiner = new MedialAxisRefiner(shape, PRECISION, 10);

        // When
        List<LineString> refined = refiner.refine(List.of(shortcut), Map.of());

        // Then
        Coordinate[] coordinates = refined.getFirst().getCoordinates();
        assertTrue("Expected points to be added, got " + refined, coordinates.length > 2);
        for (int i = 1; i < coordinates.length; i++) {
            Point middle = createLine(coordinates[i - 1].x, coordinates[i - 1].y, coordinates[i].x, coordinates[i].y).getCentroid();
            double expected = (distanceToOutline(shape, coordinates[i - 1]) + distanceToOutline(shape, coordinates[i])) / 2;
            assertEquals(expected, distanceToOutline(shape, middle.getCoordinate()), PRECISION * 2);
        }
    }

    @Test
    public void refine_shouldNotSpacePointsFurtherApartThanAllowed() {
        // Given
        LineString line = createLine(4, 2, 16, 2);
        MedialAxisRefiner refiner = new MedialAxisRefiner(createRectangle(0, 0, 20, 4), PRECISION, 1);

        // When
        List<LineString> refined = refiner.refine(List.of(line), Map.of());

        // Then
        Coordinate[] coordinates = refined.getFirst().getCoordinates();
        for (int i = 1; i < coordinates.length; i++) {
            assertTrue(coordinates[i].distance(coordinates[i - 1]) <= 1 + TOLERANCE);
        }
    }

    @Test
    public void refine_shouldRemoveLinesCollapsingIntoAPoint() {
        // Given
        LineString acrossTheMiddle = createLine(10, 1.5, 10, 2.5);
        MedialAxisRefiner refiner = new MedialAxisRefiner(createRectangle(0, 0, 20, 4), PRECISION, 1);

        // When
        List<LineString> refined = refiner.refine(List.of(acrossTheMiddle), Map.of());

        // Then
        assertTrue(refined.isEmpty());
    }

    private static double distanceToOutline(Geometry shape, Coordinate coordinate) {
        return shape.getBoundary().distance(ToolPathUtils.GEOMETRY_FACTORY.createPoint(coordinate));
    }

    private static LineString createLine(double... ordinates) {
        Coordinate[] coordinates = new Coordinate[ordinates.length / 2];
        for (int i = 0; i < coordinates.length; i++) {
            coordinates[i] = new Coordinate(ordinates[i * 2], ordinates[i * 2 + 1]);
        }
        return ToolPathUtils.GEOMETRY_FACTORY.createLineString(coordinates);
    }

    private static Geometry createRectangle(double minX, double minY, double maxX, double maxY) {
        return ToolPathUtils.GEOMETRY_FACTORY.toGeometry(new Envelope(minX, maxX, minY, maxY));
    }
}
