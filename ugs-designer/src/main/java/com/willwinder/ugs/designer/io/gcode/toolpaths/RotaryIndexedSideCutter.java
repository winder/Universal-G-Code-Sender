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

import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.entities.cuttable.RotaryAxis;
import com.willwinder.ugs.designer.io.gcode.path.GcodePath;
import com.willwinder.ugs.designer.io.gcode.path.Segment;
import com.willwinder.ugs.designer.io.gcode.path.SegmentType;
import com.willwinder.ugs.designer.model.Settings;
import com.willwinder.universalgcodesender.model.PartialPosition;
import com.willwinder.universalgcodesender.model.UnitUtils;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.abortIfInterrupted;
import static com.willwinder.ugs.designer.io.gcode.toolpaths.RotarySampling.surfacePath;

import java.util.ArrayList;
import java.util.List;

/**
 * Cuts one side of the stock on a rotary axis, turned to face the tool and held still, with the
 * tool running back and forth along the rotary axis and stepping across it.
 *
 * @author Joacim Breiler
 */
final class RotaryIndexedSideCutter {
    private static final double PATH_TOLERANCE = 0.01;

    private final MeshModel source;
    private final Settings settings;
    private final double safeHeight;

    /**
     * @param safeHeight the height above the stock where the tool can move freely and the stock can be turned
     */
    RotaryIndexedSideCutter(MeshModel source, Settings settings, double safeHeight) {
        this.source = source;
        this.settings = settings;
        this.safeHeight = safeHeight;
    }

    /**
     * Cuts a side line by line, going back and forth. Along each line only the parts that are cut
     * are followed, riding over the model where it stands higher. The tool follows the model on to
     * the next part of the line, or of the next line, when that is faster than lifting over to it at
     * the safe height above what is in between and plunging back down. Lines with nothing to cut are
     * travelled over the same way, and the tool only lifts out above the stock when the side is done.
     */
    void cutSide(GcodePath gcodePath, Side side) {
        boolean reverse = false;
        Span previous = null;
        for (int line = 0; line < side.lines.length; line++) {
            abortIfInterrupted();
            List<Span> spans = engagedSpans(side, line, reverse);
            if (spans.isEmpty()) {
                continue;
            }
            for (Span span : spans) {
                cutSpan(gcodePath, side, span, previous);
                previous = span;
            }
            reverse = !reverse;
        }
        if (previous != null) {
            gcodePath.addSegment(SegmentType.MOVE, height(safeHeight));
        }
    }

    private void cutSpan(GcodePath gcodePath, Side side, Span span, Span previous) {
        int line = span.line;
        double startHeight = side.heights[line][span.first];
        if (previous != null) {
            List<double[]> link = previous.line >= line - 1 ? linkPath(side, previous, span) : null;
            double travelHeight = Math.min(safeHeight, highestClearance(side, previous, span) + settings.getSafeHeight());
            if (link != null && isFasterToFeed(side, previous, span, link, travelHeight)) {
                feedLink(gcodePath, side, previous, span, link);
            } else {
                gcodePath.addSegment(SegmentType.MOVE, height(travelHeight));
                gcodePath.addSegment(SegmentType.MOVE, position(side.positions[span.first], side.lines[line], travelHeight));
                plunge(gcodePath, side, span, travelHeight);
            }
        } else {
            moveTo(gcodePath, side, line, span.first);
            plunge(gcodePath, side, span, safeHeight);
        }

        List<double[]> path = surfacePath(side.positions, side.heights[line], span.first, span.last, PATH_TOLERANCE);
        for (int i = 1; i < path.size(); i++) {
            feed(gcodePath, position(path.get(i)[0], side.lines[line], path.get(i)[1]));
        }
    }

    /**
     * Goes down to the start of a part, quickly to the safe height above what stands there and then
     * at the plunge speed.
     */
    private void plunge(GcodePath gcodePath, Side side, Span span, double fromHeight) {
        double approachHeight = side.clearance[span.line][span.first] + settings.getSafeHeight();
        if (approachHeight < fromHeight) {
            gcodePath.addSegment(SegmentType.MOVE, height(approachHeight));
        }
        gcodePath.addSegment(new Segment(SegmentType.POINT, height(side.heights[span.line][span.first]), null, null, source.getFeedRate()));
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

    /**
     * The highest the tool tip has to be to clear everything between the end of one part and the
     * start of the next, on the lines from the one to the other.
     */
    private static double highestClearance(Side side, Span previous, Span span) {
        int from = Math.min(previous.last, span.first);
        int to = Math.max(previous.last, span.first);
        double highest = Double.NEGATIVE_INFINITY;
        for (int line = previous.line; line <= span.line; line++) {
            for (int i = from; i <= to; i++) {
                highest = Math.max(highest, side.clearance[line][i]);
            }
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
        double approachHeight = Math.min(travelHeight, side.clearance[span.line][span.first] + settings.getSafeHeight());
        double plungeDepth = approachHeight - side.heights[span.line][span.first];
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

    private void moveTo(GcodePath gcodePath, Side side, int line, int position) {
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

    static PartialPosition height(double height) {
        return PartialPosition.builder(UnitUtils.Units.MM).setZ(height).build();
    }

    /**
     * What to cut on one side: how low the tool tip goes for each line across the rotary axis and
     * each position along it, where the tool cuts, and how high the tool tip has to be to clear
     * what stands there when travelling over it.
     */
    record Side(double angle, double[] positions, double[] lines, double[][] heights, boolean[][] cut, double[][] clearance) {
    }

    /**
     * The part of a line that is cut, from the first to the last position in the direction it is cut.
     */
    private record Span(int line, int first, int last) {
    }
}
