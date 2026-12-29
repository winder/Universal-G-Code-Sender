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
package com.willwinder.ugs.designer.io.stl;

import java.awt.geom.Rectangle2D;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.OptionalDouble;

/**
 * An immutable triangle soup read from an STL file. Coordinates are stored flat, nine floats per
 * triangle, as {@code x0, y0, z0, x1, y1, z1, x2, y2, z2}.
 *
 * @author Joacim Breiler
 */
public class StlMesh {
    public static final int COORDINATES_PER_TRIANGLE = 9;
    private static final double RAY_EPSILON = 1e-12;

    private final float[] coordinates;
    private final Rectangle2D.Double bounds;
    private final double minZ;
    private final double maxZ;

    public StlMesh(float[] coordinates) {
        if (coordinates.length % COORDINATES_PER_TRIANGLE != 0) {
            throw new IllegalArgumentException("The number of coordinates must be a multiple of " + COORDINATES_PER_TRIANGLE);
        }
        this.coordinates = coordinates;

        double minX = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double lowestZ = Double.POSITIVE_INFINITY;
        double highestZ = Double.NEGATIVE_INFINITY;

        for (int i = 0; i < coordinates.length; i += 3) {
            minX = Math.min(minX, coordinates[i]);
            maxX = Math.max(maxX, coordinates[i]);
            minY = Math.min(minY, coordinates[i + 1]);
            maxY = Math.max(maxY, coordinates[i + 1]);
            lowestZ = Math.min(lowestZ, coordinates[i + 2]);
            highestZ = Math.max(highestZ, coordinates[i + 2]);
        }

        if (coordinates.length == 0) {
            this.bounds = new Rectangle2D.Double();
            this.minZ = 0;
            this.maxZ = 0;
        } else {
            this.bounds = new Rectangle2D.Double(minX, minY, maxX - minX, maxY - minY);
            this.minZ = lowestZ;
            this.maxZ = highestZ;
        }
    }

    public boolean isEmpty() {
        return coordinates.length == 0;
    }

    public int getTriangleCount() {
        return coordinates.length / COORDINATES_PER_TRIANGLE;
    }

    public float[] getCoordinates() {
        return coordinates;
    }

    /**
     * Returns the extents of the mesh projected onto the XY plane.
     *
     * @return the bounds in the XY plane
     */
    public Rectangle2D.Double getBounds() {
        return (Rectangle2D.Double) bounds.clone();
    }

    public double getMinZ() {
        return minZ;
    }

    public double getMaxZ() {
        return maxZ;
    }

    public double getHeight() {
        return maxZ - minZ;
    }

    /**
     * Finds where a ray first hits the mesh.
     *
     * @param origin    the start of the ray as x, y and z
     * @param direction the direction of the ray as x, y and z, of any length
     * @return how far along the ray, in lengths of the direction, the closest triangle in front
     * of the origin is hit, or empty if the ray misses the mesh
     */
    public OptionalDouble intersectRay(double[] origin, double[] direction) {
        if (isEmpty() || !isBoxHitByRay(origin, direction)) {
            return OptionalDouble.empty();
        }

        double closest = Double.POSITIVE_INFINITY;
        for (int i = 0; i < coordinates.length; i += COORDINATES_PER_TRIANGLE) {
            double distance = intersectTriangle(i, origin, direction);
            if (distance < closest) {
                closest = distance;
            }
        }
        return closest == Double.POSITIVE_INFINITY ? OptionalDouble.empty() : OptionalDouble.of(closest);
    }

    private boolean isBoxHitByRay(double[] origin, double[] direction) {
        double[] min = {bounds.getMinX(), bounds.getMinY(), minZ};
        double[] max = {bounds.getMaxX(), bounds.getMaxY(), maxZ};
        double near = 0;
        double far = Double.POSITIVE_INFINITY;
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(direction[axis]) < RAY_EPSILON) {
                if (origin[axis] < min[axis] || origin[axis] > max[axis]) {
                    return false;
                }
                continue;
            }
            double t1 = (min[axis] - origin[axis]) / direction[axis];
            double t2 = (max[axis] - origin[axis]) / direction[axis];
            near = Math.max(near, Math.min(t1, t2));
            far = Math.min(far, Math.max(t1, t2));
            if (near > far) {
                return false;
            }
        }
        return true;
    }

    // Möller–Trumbore, giving positive infinity for a miss so the closest hit is a plain minimum
    private double intersectTriangle(int offset, double[] origin, double[] direction) {
        double ax = coordinates[offset];
        double ay = coordinates[offset + 1];
        double az = coordinates[offset + 2];
        double e1x = coordinates[offset + 3] - ax;
        double e1y = coordinates[offset + 4] - ay;
        double e1z = coordinates[offset + 5] - az;
        double e2x = coordinates[offset + 6] - ax;
        double e2y = coordinates[offset + 7] - ay;
        double e2z = coordinates[offset + 8] - az;

        double px = direction[1] * e2z - direction[2] * e2y;
        double py = direction[2] * e2x - direction[0] * e2z;
        double pz = direction[0] * e2y - direction[1] * e2x;
        double determinant = e1x * px + e1y * py + e1z * pz;
        if (Math.abs(determinant) < RAY_EPSILON) {
            return Double.POSITIVE_INFINITY;
        }

        double inverse = 1 / determinant;
        double tx = origin[0] - ax;
        double ty = origin[1] - ay;
        double tz = origin[2] - az;
        double u = (tx * px + ty * py + tz * pz) * inverse;
        if (u < 0 || u > 1) {
            return Double.POSITIVE_INFINITY;
        }

        double qx = ty * e1z - tz * e1y;
        double qy = tz * e1x - tx * e1z;
        double qz = tx * e1y - ty * e1x;
        double v = (direction[0] * qx + direction[1] * qy + direction[2] * qz) * inverse;
        if (v < 0 || u + v > 1) {
            return Double.POSITIVE_INFINITY;
        }

        double distance = (e2x * qx + e2y * qy + e2z * qz) * inverse;
        return distance >= 0 ? distance : Double.POSITIVE_INFINITY;
    }

    /**
     * Creates a new mesh with every vertex moved by the given transform.
     *
     * @param transform the transform to apply to each vertex
     * @return a new transformed mesh
     */
    public StlMesh transform(VertexTransform transform) {
        float[] transformed = new float[coordinates.length];
        double[] vertex = new double[3];
        for (int i = 0; i < coordinates.length; i += 3) {
            vertex[0] = coordinates[i];
            vertex[1] = coordinates[i + 1];
            vertex[2] = coordinates[i + 2];
            transform.apply(vertex);
            transformed[i] = (float) vertex[0];
            transformed[i + 1] = (float) vertex[1];
            transformed[i + 2] = (float) vertex[2];
        }
        return new StlMesh(transformed);
    }

    /**
     * Creates a new mesh rotated around the origin, first around the X axis, then around the Y axis
     * and last around the Z axis. All rotations are counter-clockwise when looking from the positive
     * end of the axis towards the origin.
     *
     * @param degreesX the rotation around the X axis in degrees
     * @param degreesY the rotation around the Y axis in degrees
     * @param degreesZ the rotation around the Z axis in degrees
     * @return a new rotated mesh
     */
    public StlMesh rotate(double degreesX, double degreesY, double degreesZ) {
        double sinX = Math.sin(Math.toRadians(degreesX));
        double cosX = Math.cos(Math.toRadians(degreesX));
        double sinY = Math.sin(Math.toRadians(degreesY));
        double cosY = Math.cos(Math.toRadians(degreesY));
        double sinZ = Math.sin(Math.toRadians(degreesZ));
        double cosZ = Math.cos(Math.toRadians(degreesZ));

        return transform(vertex -> {
            double y = vertex[1] * cosX - vertex[2] * sinX;
            double z = vertex[1] * sinX + vertex[2] * cosX;

            double x = vertex[0] * cosY + z * sinY;
            z = -vertex[0] * sinY + z * cosY;

            vertex[0] = x * cosZ - y * sinZ;
            vertex[1] = x * sinZ + y * cosZ;
            vertex[2] = z;
        });
    }

    /**
     * Writes the mesh as a binary STL file. The facet normals are left as zero as they are derived
     * from the winding when read.
     *
     * @return the mesh as binary STL
     */
    public byte[] toBinaryStl() {
        int triangleCount = getTriangleCount();
        ByteBuffer buffer = ByteBuffer.allocate(80 + 4 + triangleCount * 50).order(ByteOrder.LITTLE_ENDIAN);
        buffer.position(80);
        buffer.putInt(triangleCount);
        for (int triangle = 0; triangle < triangleCount; triangle++) {
            buffer.position(buffer.position() + 12);
            for (int i = 0; i < COORDINATES_PER_TRIANGLE; i++) {
                buffer.putFloat(coordinates[triangle * COORDINATES_PER_TRIANGLE + i]);
            }
            buffer.position(buffer.position() + 2);
        }
        return buffer.array();
    }

    /**
     * Moves a single vertex, given as {@code x, y, z}, in place.
     */
    @FunctionalInterface
    public interface VertexTransform {
        void apply(double[] vertex);
    }
}
