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
package com.willwinder.universalgcodesender.fx.component.designer.editor;

import com.willwinder.universalgcodesender.fx.component.visualizer.scene.Camera;
import com.willwinder.universalgcodesender.fx.component.visualizer.scene.Ray;
import com.willwinder.universalgcodesender.model.Axis;
import javafx.geometry.Point2D;
import javafx.geometry.Point3D;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * A ring around a 3D model that turns it around one axis. Angles on the ring go from the first
 * direction towards the second, which is the way the model turns for a positive rotation.
 *
 * @param axis   the axis of the model that the ring turns it around
 * @param center the centre of the ring in world coordinates
 * @param first  the unit vector pointing at the start of the ring
 * @param second the unit vector pointing a quarter turn into the ring
 * @param radius the radius in world units
 */
public record RotationRing(Axis axis, Point3D center, Point3D first, Point3D second, double radius) {
    /**
     * The part of the rings this close to the centre of the model on screen is left out, so the
     * model can always be grabbed there. Seen from above two of the rings are lines crossing it.
     */
    static final double CENTER_GAP_PX = 14;
    private static final int SEGMENTS = 96;
    /**
     * How far behind the centre a part of the ring may be, relative to the radius, before it
     * counts as being behind the model. Leaves a ring facing the camera whole.
     */
    private static final double BEHIND_LIMIT = 0.1;
    /**
     * Below this the ring is seen too much from the side to tell where on it the cursor points.
     */
    private static final double MIN_FACING = 0.25;

    /**
     * A straight piece of the ring as it is drawn.
     *
     * @param behind whether the piece is on the far side of the model
     */
    public record Segment(Point3D from, Point3D to, boolean behind) {
    }

    /**
     * The pieces of the ring to draw, without the gap around the centre.
     */
    public List<Segment> segments(Camera camera) {
        List<Segment> segments = new ArrayList<>(SEGMENTS);
        Optional<Point2D> centerPixel = camera.project(center);
        if (centerPixel.isEmpty()) {
            return segments;
        }
        Point3D sight = lineOfSight(camera, centerPixel.get());
        for (int i = 0; i < SEGMENTS; i++) {
            double middle = 2 * Math.PI * (i + 0.5) / SEGMENTS;
            boolean inGap = camera.project(pointAt(middle))
                    .map(pixel -> pixel.distance(centerPixel.get()) < CENTER_GAP_PX)
                    .orElse(true);
            if (!inGap) {
                boolean behind = directionAt(middle).dotProduct(sight) > BEHIND_LIMIT;
                segments.add(new Segment(pointAt(2 * Math.PI * i / SEGMENTS), pointAt(2 * Math.PI * (i + 1) / SEGMENTS), behind));
            }
        }
        return segments;
    }

    /**
     * How many pixels a screen position is from the part of the ring in front of the model, or
     * empty when no part of the ring can be grabbed.
     */
    OptionalDouble distanceTo(Point2D pixel, Camera camera) {
        Optional<Point2D> centerPixel = camera.project(center);
        if (centerPixel.isEmpty() || centerPixel.get().distance(pixel) < CENTER_GAP_PX) {
            return OptionalDouble.empty();
        }
        return segments(camera).stream()
                .filter(segment -> !segment.behind())
                .mapToDouble(segment -> distanceToSegment(pixel, segment, camera))
                .min();
    }

    private static double distanceToSegment(Point2D pixel, Segment segment, Camera camera) {
        Optional<Point2D> from = camera.project(segment.from());
        Optional<Point2D> to = camera.project(segment.to());
        if (from.isEmpty() || to.isEmpty()) {
            return Double.POSITIVE_INFINITY;
        }
        Point2D along = to.get().subtract(from.get());
        double lengthSquared = along.dotProduct(along);
        double t = lengthSquared == 0 ? 0 : pixel.subtract(from.get()).dotProduct(along) / lengthSquared;
        return pixel.distance(from.get().add(along.multiply(Math.clamp(t, 0, 1))));
    }

    /**
     * Whether the ring is seen enough from the front for {@link #angleAt} to follow the cursor.
     */
    boolean isFacing(Camera camera) {
        return camera.project(center)
                .map(pixel -> Math.abs(lineOfSight(camera, pixel).dotProduct(normal())) >= MIN_FACING)
                .orElse(false);
    }

    /**
     * The angle in degrees on the ring that a screen position points at.
     */
    OptionalDouble angleAt(Point2D pixel, Camera camera) {
        Ray ray = camera.unproject(pixel.getX(), pixel.getY());
        double along = ray.direction().dotProduct(normal());
        if (Math.abs(along) < 1e-9) {
            return OptionalDouble.empty();
        }
        Point3D point = ray.pointAt(center.subtract(ray.origin()).dotProduct(normal()) / along).subtract(center);
        return OptionalDouble.of(Math.toDegrees(Math.atan2(point.dotProduct(second), point.dotProduct(first))));
    }

    /**
     * How far in degrees the ring turns when its front is dragged between two screen positions,
     * for a ring seen from the side.
     */
    double angleOfDrag(Point2D from, Point2D to, Camera camera) {
        Optional<Point2D> centerPixel = camera.project(center);
        if (centerPixel.isEmpty()) {
            return 0;
        }
        Point3D sight = lineOfSight(camera, centerPixel.get());
        double front = Math.atan2(-sight.dotProduct(second), -sight.dotProduct(first));
        Point3D point = pointAt(front);
        Point3D tangent = first.multiply(-Math.sin(front)).add(second.multiply(Math.cos(front)));
        double step = radius / 100;
        Optional<Point2D> start = camera.project(point);
        Optional<Point2D> end = camera.project(point.add(tangent.multiply(step)));
        if (start.isEmpty() || end.isEmpty()) {
            return 0;
        }
        Point2D pixelsPerUnit = end.get().subtract(start.get()).multiply(1 / step);
        double scale = pixelsPerUnit.magnitude();
        if (scale < 1e-9) {
            return 0;
        }
        double moved = to.subtract(from).dotProduct(pixelsPerUnit.normalize()) / scale;
        return Math.toDegrees(moved / radius);
    }

    private Point3D normal() {
        return first.crossProduct(second);
    }

    private Point3D directionAt(double radians) {
        return first.multiply(Math.cos(radians)).add(second.multiply(Math.sin(radians)));
    }

    private Point3D pointAt(double radians) {
        return center.add(directionAt(radians).multiply(radius));
    }

    private static Point3D lineOfSight(Camera camera, Point2D pixel) {
        return camera.unproject(pixel.getX(), pixel.getY()).direction();
    }
}
