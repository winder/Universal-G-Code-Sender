package com.willwinder.ugs.designer.io.stl;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Builds STL files in both flavours from a flat list of triangle coordinates.
 */
public final class StlTestFiles {

    private StlTestFiles() {
    }

    static byte[] ascii(float... coordinates) {
        StringBuilder builder = new StringBuilder("solid test\n");
        for (int i = 0; i < coordinates.length; i += StlMesh.COORDINATES_PER_TRIANGLE) {
            builder.append("facet normal 0 0 1\n  outer loop\n");
            for (int vertex = 0; vertex < 3; vertex++) {
                int offset = i + vertex * 3;
                builder.append("    vertex ")
                        .append(coordinates[offset]).append(' ')
                        .append(coordinates[offset + 1]).append(' ')
                        .append(coordinates[offset + 2]).append('\n');
            }
            builder.append("  endloop\nendfacet\n");
        }
        builder.append("endsolid test\n");
        return builder.toString().getBytes(StandardCharsets.US_ASCII);
    }

    public static byte[] binary(float... coordinates) {
        int triangleCount = coordinates.length / StlMesh.COORDINATES_PER_TRIANGLE;
        ByteBuffer buffer = ByteBuffer.allocate(80 + 4 + triangleCount * 50).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put(new byte[80]);
        buffer.putInt(triangleCount);

        for (int i = 0; i < coordinates.length; i += StlMesh.COORDINATES_PER_TRIANGLE) {
            buffer.putFloat(0).putFloat(0).putFloat(1);
            for (int offset = 0; offset < StlMesh.COORDINATES_PER_TRIANGLE; offset++) {
                buffer.putFloat(coordinates[i + offset]);
            }
            buffer.putShort((short) 0);
        }

        return buffer.array();
    }

    /**
     * A quad spanning the given footprint lying on the plane {@code z = height * x / width}.
     */
    static float[] rampAlongX(float width, float height, float depth) {
        return new float[]{
                0, 0, 0,
                width, 0, depth,
                width, height, depth,

                0, 0, 0,
                width, height, depth,
                0, height, 0
        };
    }

    /**
     * A quad spanning the given footprint lying on the plane {@code z = depth * y / height}.
     */
    static float[] rampAlongY(float width, float height, float depth) {
        return new float[]{
                0, 0, 0,
                width, 0, 0,
                width, height, depth,

                0, 0, 0,
                width, height, depth,
                0, height, depth
        };
    }

    static float[] flatQuad(float minX, float minY, float maxX, float maxY, float z) {
        return new float[]{
                minX, minY, z,
                maxX, minY, z,
                maxX, maxY, z,

                minX, minY, z,
                maxX, maxY, z,
                minX, maxY, z
        };
    }

    static float[] concat(float[] first, float[] second) {
        float[] result = new float[first.length + second.length];
        System.arraycopy(first, 0, result, 0, first.length);
        System.arraycopy(second, 0, result, first.length, second.length);
        return result;
    }

    /**
     * A closed box with its triangles wound counter-clockwise when seen from outside.
     */
    public static float[] box(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        float[][] corners = {
                {minX, minY, minZ}, {maxX, minY, minZ}, {maxX, maxY, minZ}, {minX, maxY, minZ},
                {minX, minY, maxZ}, {maxX, minY, maxZ}, {maxX, maxY, maxZ}, {minX, maxY, maxZ}
        };
        int[][] faces = {
                {0, 3, 2, 1}, {4, 5, 6, 7}, {0, 1, 5, 4}, {2, 3, 7, 6}, {1, 2, 6, 5}, {0, 4, 7, 3}
        };

        float[] coordinates = new float[faces.length * 2 * StlMesh.COORDINATES_PER_TRIANGLE];
        int index = 0;
        for (int[] face : faces) {
            for (int corner : new int[]{face[0], face[1], face[2], face[0], face[2], face[3]}) {
                System.arraycopy(corners[corner], 0, coordinates, index, 3);
                index += 3;
            }
        }
        return coordinates;
    }

    /**
     * The mantle of a cylinder lying along the X axis, centered on the X axis.
     */
    public static float[] cylinderAlongX(float length, float radius, int segments) {
        float[] coordinates = new float[segments * 2 * StlMesh.COORDINATES_PER_TRIANGLE];
        int index = 0;
        for (int segment = 0; segment < segments; segment++) {
            double angle0 = 2 * Math.PI * segment / segments;
            double angle1 = 2 * Math.PI * (segment + 1) / segments;
            float y0 = (float) (Math.cos(angle0) * radius);
            float z0 = (float) (Math.sin(angle0) * radius);
            float y1 = (float) (Math.cos(angle1) * radius);
            float z1 = (float) (Math.sin(angle1) * radius);
            float[] triangles = {
                    0, y0, z0, length, y0, z0, length, y1, z1,
                    0, y0, z0, length, y1, z1, 0, y1, z1
            };
            System.arraycopy(triangles, 0, coordinates, index, triangles.length);
            index += triangles.length;
        }
        return coordinates;
    }
}
