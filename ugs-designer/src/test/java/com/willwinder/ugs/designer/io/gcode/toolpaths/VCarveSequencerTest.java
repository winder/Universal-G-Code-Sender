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

import com.willwinder.universalgcodesender.model.PartialPosition;
import com.willwinder.universalgcodesender.model.UnitUtils;
import org.junit.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VCarveSequencerTest {
    private static final double TOLERANCE = 0.0001;
    private static final double POCKET_TOLERANCE = 0.15;
    private static final double MAX_CROSSING = 1;
    private static final Geometry NO_POCKET_AREA = ToolPathUtils.GEOMETRY_FACTORY.createPolygon();

    @Test
    public void sequence_shouldBeEmptyWhenThereIsNothingToCut() {
        // Given
        VCarveSequencer sequencer = createSequencer(List.of(), List.of(), NO_POCKET_AREA);

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        assertTrue(sequence.isEmpty());
    }

    @Test
    public void sequence_shouldStartFromTheEndReachingTheSurface() {
        // Given
        List<PartialPosition> carve = List.of(at(0, 0, -2), at(10, 0, 0));
        VCarveSequencer sequencer = createSequencer(List.of(carve), List.of(), NO_POCKET_AREA);

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        assertEquals(1, sequence.size());
        assertPosition(at(10, 0, 0), sequence.getFirst().getFirst());
        assertPosition(at(0, 0, -2), sequence.getFirst().getLast());
    }

    @Test
    public void sequence_shouldContinueThroughConnectedCarves() {
        // Given
        List<PartialPosition> first = List.of(at(0, 0, 0), at(5, 0, -1));
        List<PartialPosition> second = List.of(at(10, 0, 0), at(5, 0, -1));
        VCarveSequencer sequencer = createSequencer(List.of(first, second), List.of(), NO_POCKET_AREA);

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        assertEquals(1, sequence.size());
        assertEquals(3, sequence.getFirst().size());
        assertPosition(at(0, 0, 0), sequence.getFirst().getFirst());
        assertPosition(at(5, 0, -1), sequence.getFirst().get(1));
        assertPosition(at(10, 0, 0), sequence.getFirst().getLast());
    }

    @Test
    public void sequence_shouldContinueOnTheCarveThatDoesNotReachTheSurface() {
        // Given
        List<PartialPosition> start = List.of(at(0, 0, 0), at(5, 0, -1));
        List<PartialPosition> surfacing = List.of(at(5, 0, -1), at(10, 0, 0));
        List<PartialPosition> deep = List.of(at(5, 0, -1), at(5, 5, -2));
        VCarveSequencer sequencer = createSequencer(List.of(start, surfacing, deep), List.of(), NO_POCKET_AREA);

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        assertEquals(2, sequence.size());
        assertPosition(at(5, 5, -2), sequence.getFirst().getLast());
        assertPosition(at(10, 0, 0), sequence.getLast().getFirst());
    }

    @Test
    public void sequence_shouldContinueWithTheClosestCarve() {
        // Given
        List<PartialPosition> first = List.of(at(0, 0, 0), at(1, 0, -1), at(2, 0, 0));
        List<PartialPosition> farAway = List.of(at(50, 0, 0), at(51, 0, -1), at(52, 0, 0));
        List<PartialPosition> close = List.of(at(5, 0, 0), at(4, 0, -1), at(3, 0, 0));
        VCarveSequencer sequencer = createSequencer(List.of(first, farAway, close), List.of(), NO_POCKET_AREA);

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        assertEquals(3, sequence.size());
        assertPosition(at(3, 0, 0), sequence.get(1).getFirst());
        assertPosition(at(50, 0, 0), sequence.get(2).getFirst());
    }

    @Test
    public void sequence_shouldRampIntoCarvesNotReachingTheSurface() {
        // Given
        List<PartialPosition> carve = List.of(at(0, 0, -1), at(20, 0, -1));
        VCarveSequencer sequencer = createSequencer(List.of(carve), List.of(), NO_POCKET_AREA);

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        assertEquals(2, sequence.size());
        assertPosition(at(LinearRamp.rampLength(1), 0, 0), sequence.getFirst().getFirst());
        assertPosition(at(0, 0, -1), sequence.getFirst().getLast());
        assertEquals(carve, sequence.getLast());
    }

    @Test
    public void sequence_shouldNotRampDeeperThanTheCarve() {
        // Given
        List<PartialPosition> carve = List.of(at(0, 0, -1), at(1, 0, -0.2), at(20, 0, -1));
        VCarveSequencer sequencer = createSequencer(List.of(carve), List.of(), NO_POCKET_AREA);

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        List<PartialPosition> ramp = sequence.getFirst();
        assertEquals(3, ramp.size());
        assertPosition(at(1, 0, -0.2), ramp.get(1));
    }

    @Test
    public void sequence_shouldRampFromTheSurfaceDepth() {
        // Given
        List<PartialPosition> carve = List.of(at(0, 0, -3), at(20, 0, -3));
        VCarveSequencer sequencer = new VCarveSequencer(List.of(carve), List.of(), NO_POCKET_AREA, 2, POCKET_TOLERANCE, MAX_CROSSING);

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        assertEquals(2, sequence.size());
        assertPosition(at(LinearRamp.rampLength(1), 0, -2), sequence.getFirst().getFirst());
    }

    @Test
    public void sequence_shouldEnterPocketFromThePassingCarve() {
        // Given
        List<PartialPosition> carve = List.of(at(0, 0, 0), at(5, 0, -2), at(10, 0, 0));
        List<PartialPosition> pocket = List.of(at(5, 0.05, -2), at(6, 1, -2), at(4, 1, -2), at(5, 0.05, -2));
        VCarveSequencer sequencer = createSequencer(List.of(carve), List.of(pocket), NO_POCKET_AREA);

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        assertEquals(1, countEntries(sequence));
        assertPosition(at(0, 0, 0), sequence.getFirst().getFirst());
        assertPosition(at(10, 0, 0), sequence.getLast().getLast());
        assertVisitsAll(sequence, pocket);
    }

    @Test
    public void sequence_shouldDescendAlongThePocketWhenTheCarveIsShallower() {
        // Given
        List<PartialPosition> carve = List.of(at(0, 0, 0), at(5, 0, -1.8), at(10, 0, 0));
        List<PartialPosition> pocket = List.of(at(5, 0, -2), at(6, 1, -2), at(4, 1, -2), at(5, 0, -2));
        VCarveSequencer sequencer = createSequencer(List.of(carve), List.of(pocket), NO_POCKET_AREA);

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        assertEquals(1, countEntries(sequence));
        assertVisitsAll(sequence, pocket);
        assertNeverDescendsStraightDown(sequence);
    }

    @Test
    public void sequence_shouldReachShortCarvesFromTheLongestRun() {
        // Given
        List<PartialPosition> stub = List.of(at(10, 5, -2), at(10.2, 5, -1.8));
        List<PartialPosition> pocket = createSquare(0, 0, 10);
        VCarveSequencer sequencer = createSequencer(List.of(stub), List.of(pocket), createArea(0, 0, 10, 10));

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        assertEquals(1, countEntries(sequence));
        assertEquals(0, sequence.getFirst().getFirst().getZ(), TOLERANCE);
        assertVisitsAll(sequence, stub);
        assertVisitsAll(sequence, pocket);
    }

    @Test
    public void sequence_shouldCrossBetweenPocketsWithinThePocketArea() {
        // Given
        List<List<PartialPosition>> pockets = List.of(createSquare(0, 0, 10), createSquare(0.5, 0.5, 9));
        VCarveSequencer sequencer = createSequencer(List.of(), pockets, createArea(0, 0, 10, 10));

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        assertEquals(1, countEntries(sequence));
        pockets.forEach(pocket -> assertVisitsAll(sequence, pocket));
    }

    @Test
    public void sequence_shouldNotCrossBetweenPocketsOutsideOfThePocketArea() {
        // Given
        List<List<PartialPosition>> pockets = List.of(createSquare(0, 0, 10), createSquare(10.5, 0, 10));
        Geometry pocketArea = createArea(0, 0, 10, 10).union(createArea(10.5, 0, 10, 10));
        VCarveSequencer sequencer = createSequencer(List.of(), pockets, pocketArea);

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        assertEquals(2, countEntries(sequence));
        pockets.forEach(pocket -> assertVisitsAll(sequence, pocket));
    }

    @Test
    public void sequence_shouldNotCrossFurtherThanAllowedWithinThePocketArea() {
        // Given
        List<List<PartialPosition>> pockets = List.of(createSquare(0, 0, 10), createSquare(2, 2, 6));
        VCarveSequencer sequencer = createSequencer(List.of(), pockets, createArea(0, 0, 10, 10));

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        assertEquals(2, countEntries(sequence));
        pockets.forEach(pocket -> assertVisitsAll(sequence, pocket));
    }

    @Test
    public void sequence_shouldRampIntoPocketsWithSeveralRings() {
        // Given
        List<PartialPosition> carve = List.of(at(-10, 0, 0), at(0, 0, -2));
        List<PartialPosition> pocket = Stream.concat(createSquare(1, 1, 8).stream(), createSquare(0, 0, 10).stream()).toList();
        VCarveSequencer sequencer = createSequencer(List.of(carve), List.of(pocket), createArea(0, 0, 10, 10));

        // When
        List<List<PartialPosition>> sequence = sequencer.sequence();

        // Then
        assertEquals(3, sequence.size());
        assertEquals(carve, sequence.getFirst());
        assertEquals(0, sequence.get(1).getFirst().getZ(), TOLERANCE);
        assertPosition(pocket.getFirst(), sequence.get(1).getLast());
        assertEquals(pocket, sequence.getLast());
    }

    private static VCarveSequencer createSequencer(List<List<PartialPosition>> carves, List<List<PartialPosition>> pockets, Geometry pocketArea) {
        return new VCarveSequencer(carves, pockets, pocketArea, 0, POCKET_TOLERANCE, MAX_CROSSING);
    }

    private static PartialPosition at(double x, double y, double z) {
        return new PartialPosition(x, y, z, UnitUtils.Units.MM);
    }

    private static List<PartialPosition> createSquare(double x, double y, double size) {
        return List.of(at(x, y, -2), at(x + size, y, -2), at(x + size, y + size, -2), at(x, y + size, -2), at(x, y, -2));
    }

    private static Geometry createArea(double x, double y, double width, double height) {
        return ToolPathUtils.GEOMETRY_FACTORY.toGeometry(new Envelope(new Coordinate(x, y), new Coordinate(x + width, y + height)));
    }

    /**
     * The number of times the tool has to be lifted and moved to enter the material somewhere else
     */
    private static int countEntries(List<List<PartialPosition>> sequence) {
        int entries = 0;
        PartialPosition previous = null;
        for (List<PartialPosition> run : sequence) {
            if (previous == null || !isSamePosition(previous, run.getFirst())) {
                entries++;
            }
            previous = run.getLast();
        }
        return entries;
    }

    private static boolean isSamePosition(PartialPosition first, PartialPosition second) {
        return Math.abs(first.getX() - second.getX()) < TOLERANCE
                && Math.abs(first.getY() - second.getY()) < TOLERANCE
                && Math.abs(first.getZ() - second.getZ()) < TOLERANCE;
    }

    private static void assertPosition(PartialPosition expected, PartialPosition actual) {
        assertTrue("Expected " + expected + " but was " + actual, isSamePosition(expected, actual));
    }

    private static void assertVisitsAll(List<List<PartialPosition>> sequence, List<PartialPosition> positions) {
        positions.forEach(position -> assertTrue("The tool never reached " + position,
                sequence.stream().flatMap(List::stream).anyMatch(visited -> isSamePosition(visited, position))));
    }

    private static void assertNeverDescendsStraightDown(List<List<PartialPosition>> sequence) {
        for (List<PartialPosition> run : sequence) {
            for (int i = 1; i < run.size(); i++) {
                PartialPosition from = run.get(i - 1);
                PartialPosition to = run.get(i);
                boolean isStandingStill = Math.hypot(to.getX() - from.getX(), to.getY() - from.getY()) < TOLERANCE;
                assertFalse("The tool was plunged down to " + to, isStandingStill && from.getZ() - to.getZ() > TOLERANCE);
            }
        }
    }
}
