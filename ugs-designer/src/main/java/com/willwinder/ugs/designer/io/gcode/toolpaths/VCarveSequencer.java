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
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.prep.PreparedGeometry;
import org.locationtech.jts.geom.prep.PreparedGeometryFactory;
import org.locationtech.jts.operation.distance.DistanceOp;
import org.locationtech.jts.operation.distance.GeometryLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Orders the runs of a V-carve so that the tool never has to be plunged straight down into the
 * material, which would leave burn marks where it stands still while descending.
 * <p>
 * A centre line rises to the surface wherever the shape comes to a point, so the carving starts there
 * and follows the centre lines onwards for as long as they connect. Where nothing reaches the surface
 * the tool instead ramps down once along the longest run there is.
 * <p>
 * Pockets, and centre lines too short to ramp along, are reached by a detour from a neighbouring run
 * that is already being cut at that depth.
 *
 * @author Joacim Breiler
 */
class VCarveSequencer {
    /**
     * Differences in depth in millimeters smaller than this are not worth ramping or travelling for
     */
    private static final double DEPTH_TOLERANCE = 0.01;

    private static final double POSITION_TOLERANCE = 0.0001;

    /**
     * Runs too short to descend along within the ramp angle are followed back and forth, but only
     * this many times as the tool would otherwise burn the material by rubbing against it instead.
     */
    private static final int MAX_RAMP_PASSES = 20;

    private final double surfaceDepth;
    private final double pocketTolerance;
    private final double maxCrossing;
    private final PreparedGeometry pocketArea;
    private final List<List<PartialPosition>> carves;
    private final List<List<PartialPosition>> pockets;
    private final List<List<PartialPosition>> detours = new ArrayList<>();
    private final List<List<PartialPosition>> sequence = new ArrayList<>();

    /**
     * @param carves          the runs along the centre lines, with varying depth
     * @param pockets         the runs clearing the flat bottomed pockets
     * @param pocketArea      the area that the tool may move freely within at the depth of the pockets
     * @param surfaceDepth    the positive depth in millimeters where the material begins
     * @param pocketTolerance how far apart two runs may be for the tool to cross over between them outside of that area
     * @param maxCrossing     how far apart two runs may be for the tool to cross over between them within that area
     */
    VCarveSequencer(List<List<PartialPosition>> carves, List<List<PartialPosition>> pockets, Geometry pocketArea, double surfaceDepth, double pocketTolerance, double maxCrossing) {
        this.carves = new LinkedList<>(carves);
        this.pockets = pockets;
        this.pocketArea = PreparedGeometryFactory.prepare(pocketArea);
        this.surfaceDepth = surfaceDepth;
        this.pocketTolerance = pocketTolerance;
        this.maxCrossing = Math.max(pocketTolerance, maxCrossing);
    }

    /**
     * @return the runs in the order to cut them, where a run starting at the exact position that the
     * previous one ended is meant to be continued on without lifting the tool
     */
    List<List<PartialPosition>> sequence() {
        List<List<PartialPosition>> remaining = new ArrayList<>(pockets);
        List<List<PartialPosition>> surfacing = new ArrayList<>();
        for (List<PartialPosition> line : connectCarves()) {
            if (isAtSurface(line.getFirst())) {
                surfacing.add(line);
            } else {
                remaining.add(line);
            }
        }

        remaining.stream().filter(this::isReachedByDetour).forEach(detours::add);
        surfacing.forEach(this::addRun);

        // The longest first, as they have room for a ramp and lead on to the shorter ones
        remaining.sort(Comparator.comparingDouble(VCarveSequencer::length).reversed());
        for (List<PartialPosition> run : remaining) {
            if (!detours.contains(run) && isReachedByDetour(run)) {
                continue;
            }
            detours.remove(run);
            addRamp(run);
            addRun(run);
        }
        return sequence;
    }

    /**
     * Joins the carves into as long lines as possible, each starting from its shallowest end.
     */
    private List<List<PartialPosition>> connectCarves() {
        List<List<PartialPosition>> lines = new ArrayList<>();
        PartialPosition toolPosition = null;
        while (!carves.isEmpty()) {
            List<PartialPosition> line = new ArrayList<>(takeShallowestCarve(toolPosition));
            Optional<List<PartialPosition>> next = takeConnectedCarve(line.getLast());
            while (next.isPresent()) {
                line.addAll(next.get().subList(1, next.get().size()));
                next = takeConnectedCarve(line.getLast());
            }
            lines.add(line);
            toolPosition = line.getLast();
        }
        return lines;
    }

    private boolean isAtSurface(PartialPosition position) {
        return -position.getZ() - surfaceDepth <= DEPTH_TOLERANCE;
    }

    /**
     * Pockets with several rings are cleared from the inside and out and can not be entered from their
     * contour. Lines are only cut by a detour, which follows them twice, when they lack room for a ramp.
     */
    private boolean isReachedByDetour(List<PartialPosition> run) {
        return isSingleRing(run) || (!isPocket(run) && length(run) < rampLength(run));
    }

    private boolean isPocket(List<PartialPosition> run) {
        return pockets.stream().anyMatch(pocket -> pocket == run);
    }

    /**
     * Adds the run together with everything that can be reached by a detour from it.
     */
    private void addRun(List<PartialPosition> run) {
        if (length(run) < POSITION_TOLERANCE) {
            return;
        }

        LineString runLine = toLineString(run);
        List<PartialPosition> nearest = null;
        DistanceOp nearestDistance = null;
        for (List<PartialPosition> candidate : detours) {
            LineString candidateLine = toLineString(candidate);
            double reach = nearest == null ? maxCrossing : nearestDistance.distance();
            if (runLine.getEnvelopeInternal().distance(candidateLine.getEnvelopeInternal()) > reach) {
                continue;
            }

            DistanceOp distance = new DistanceOp(runLine, candidateLine);
            if (distance.distance() <= reach && canCross(distance)) {
                nearest = candidate;
                nearestDistance = distance;
            }
        }

        if (nearest == null) {
            sequence.add(run);
            return;
        }

        detours.remove(nearest);
        GeometryLocation[] locations = nearestDistance.nearestLocations();
        PartialPosition exit = positionAt(run, locations[0]);
        int nextIndex = Math.min(locations[0].getSegmentIndex() + 1, run.size());
        addRun(runUpTo(run, exit, nextIndex));
        addDetour(nearest, exit, locations[1]);
        addRun(runOnwardsFrom(run, exit, nextIndex));
    }

    /**
     * If the tool can be moved straight between two runs at the depth they are cut at.
     */
    private boolean canCross(DistanceOp distance) {
        return distance.distance() <= pocketTolerance
                || pocketArea.covers(ToolPathUtils.GEOMETRY_FACTORY.createLineString(distance.nearestPoints()));
    }

    private void addDetour(List<PartialPosition> run, PartialPosition exit, GeometryLocation entry) {
        if (isSingleRing(run)) {
            addRun(detourAround(run, exit, entry));
            return;
        }

        PartialPosition entryPosition = positionAt(run, entry);
        int nextIndex = Math.min(entry.getSegmentIndex() + 1, run.size());
        addDetourAlong(runUpTo(run, entryPosition, nextIndex).reversed(), exit);
        addDetourAlong(runOnwardsFrom(run, entryPosition, nextIndex), exit);
    }

    private void addDetourAlong(List<PartialPosition> run, PartialPosition exit) {
        if (length(run) < POSITION_TOLERANCE) {
            return;
        }

        List<PartialPosition> outwards = new ArrayList<>();
        outwards.add(exit);
        outwards.addAll(run);
        addRun(outwards);
        sequence.add(outwards.reversed());
    }

    private static List<PartialPosition> runUpTo(List<PartialPosition> run, PartialPosition exit, int nextIndex) {
        List<PartialPosition> before = new ArrayList<>(run.subList(0, nextIndex));
        before.add(exit);
        return before;
    }

    private static List<PartialPosition> runOnwardsFrom(List<PartialPosition> run, PartialPosition exit, int nextIndex) {
        List<PartialPosition> after = new ArrayList<>();
        after.add(exit);
        after.addAll(run.subList(nextIndex, run.size()));
        return after;
    }

    private static List<PartialPosition> detourAround(List<PartialPosition> ring, PartialPosition exit, GeometryLocation entry) {
        List<PartialPosition> turned = turnedTo(ring, positionAt(ring, entry), entry.getSegmentIndex() + 1);
        List<PartialPosition> detour = new ArrayList<>();
        detour.add(exit);
        if (exit.getZ() - turned.getFirst().getZ() > DEPTH_TOLERANCE) {
            // Descend along the first stretch of the ring, which is then cut once more to clear it out
            detour.addAll(turned.subList(1, turned.size()));
            detour.add(turned.get(1));
        } else {
            detour.addAll(turned);
        }
        detour.add(exit);
        return detour;
    }

    private static PartialPosition positionAt(List<PartialPosition> run, GeometryLocation location) {
        PartialPosition from = run.get(location.getSegmentIndex());
        PartialPosition to = run.get(Math.min(location.getSegmentIndex() + 1, run.size() - 1));
        Coordinate coordinate = location.getCoordinate();
        double segmentLength = distance(from, to);
        double ratio = segmentLength > 0 ? Math.hypot(coordinate.x - from.getX(), coordinate.y - from.getY()) / segmentLength : 0;
        return ToolPathUtils.toPartialPosition(coordinate, -interpolate(from.getZ(), to.getZ(), ratio));
    }

    private static LineString toLineString(List<PartialPosition> run) {
        return ToolPathUtils.GEOMETRY_FACTORY.createLineString(run.stream()
                .map(ToolPathUtils::toCoordinate)
                .toArray(Coordinate[]::new));
    }

    /**
     * Takes the carve which starts where the tool is at the shallowest, and the closest one of those
     * that are equally shallow.
     */
    private List<PartialPosition> takeShallowestCarve(PartialPosition toolPosition) {
        List<PartialPosition> best = null;
        for (List<PartialPosition> carve : carves) {
            for (List<PartialPosition> candidate : List.of(carve, carve.reversed())) {
                if (best == null || isBetterStart(candidate.getFirst(), best.getFirst(), toolPosition)) {
                    best = candidate;
                }
            }
        }
        return take(best);
    }

    private static boolean isBetterStart(PartialPosition candidate, PartialPosition best, PartialPosition toolPosition) {
        long candidateDepth = Math.round(-candidate.getZ() / DEPTH_TOLERANCE);
        long bestDepth = Math.round(-best.getZ() / DEPTH_TOLERANCE);
        if (candidateDepth != bestDepth) {
            return candidateDepth < bestDepth;
        }
        return toolPosition != null && distance(toolPosition, candidate) < distance(toolPosition, best);
    }

    /**
     * Carves that reach the surface can be started from there later on, so the ones that do not are
     * continued on first.
     */
    private Optional<List<PartialPosition>> takeConnectedCarve(PartialPosition position) {
        return carves.stream()
                .flatMap(carve -> Stream.of(carve, carve.reversed()))
                .filter(carve -> isSamePosition(carve.getFirst(), position))
                .min(Comparator.comparingDouble(carve -> carve.getLast().getZ()))
                .map(this::take);
    }

    private List<PartialPosition> take(List<PartialPosition> carve) {
        if (!carves.remove(carve)) {
            carves.remove(carve.reversed());
        }
        return carve;
    }

    private static boolean isSingleRing(List<PartialPosition> pocket) {
        if (length(pocket) < POSITION_TOLERANCE) {
            // A ring around something so narrow that it has been simplified into a single point
            return true;
        }

        PartialPosition start = pocket.getFirst();
        return pocket.size() > 2 && pocket.stream().skip(1).filter(point -> isSamePosition(point, start)).count() == 1
                && isSamePosition(pocket.getLast(), start);
    }

    private static List<PartialPosition> turnedTo(List<PartialPosition> ring, PartialPosition position, int nextIndex) {
        List<PartialPosition> turned = new ArrayList<>();
        turned.add(position);
        turned.addAll(ring.subList(nextIndex, ring.size()));
        turned.addAll(ring.subList(1, nextIndex));
        turned.add(position);
        return turned;
    }

    /**
     * Adds a run descending from the surface to the start of the given run. It follows the run without
     * ever going deeper than it does, so the ramp is cleared out once the run itself is cut.
     */
    private void addRamp(List<PartialPosition> run) {
        double startDepth = -run.getFirst().getZ();
        double runLength = length(run);
        if (isAtSurface(run.getFirst()) || runLength < POSITION_TOLERANCE) {
            return;
        }

        double rampLength = Math.min(rampLength(run), runLength * MAX_RAMP_PASSES);
        List<PartialPosition> ramp = new ArrayList<>();
        ramp.add(run.getFirst());

        List<PartialPosition> pass = run;
        double covered = 0;
        while (covered < rampLength - POSITION_TOLERANCE) {
            for (int i = 1; i < pass.size() && covered < rampLength - POSITION_TOLERANCE; i++) {
                PartialPosition from = pass.get(i - 1);
                PartialPosition to = pass.get(i);
                double distance = distance(from, to);
                if (distance <= 0) {
                    continue;
                }

                double ratio = Math.min(1, (rampLength - covered) / distance);
                covered += distance * ratio;
                double carveDepth = -interpolate(from.getZ(), to.getZ(), ratio);
                double rampDepth = interpolate(startDepth, surfaceDepth, Math.min(1, covered / rampLength));
                ramp.add(new PartialPosition(
                        interpolate(from.getX(), to.getX(), ratio),
                        interpolate(from.getY(), to.getY(), ratio),
                        -Math.min(carveDepth, rampDepth), UnitUtils.Units.MM));
            }
            pass = pass.reversed();
        }

        Collections.reverse(ramp);
        sequence.add(ramp);
    }

    private double rampLength(List<PartialPosition> run) {
        return LinearRamp.rampLength(-run.getFirst().getZ() - surfaceDepth);
    }

    private static double interpolate(double from, double to, double ratio) {
        return from + (to - from) * ratio;
    }

    private static double length(List<PartialPosition> run) {
        double length = 0;
        for (int i = 1; i < run.size(); i++) {
            length += distance(run.get(i - 1), run.get(i));
        }
        return length;
    }

    private static double distance(PartialPosition from, PartialPosition to) {
        return Math.hypot(to.getX() - from.getX(), to.getY() - from.getY());
    }

    private static boolean isSamePosition(PartialPosition first, PartialPosition second) {
        return distance(first, second) < POSITION_TOLERANCE;
    }
}
