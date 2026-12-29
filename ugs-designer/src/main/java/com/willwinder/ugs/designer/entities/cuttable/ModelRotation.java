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
package com.willwinder.ugs.designer.entities.cuttable;

import com.willwinder.ugs.designer.Utils;
import com.willwinder.universalgcodesender.model.Axis;

/**
 * How a {@link MeshModel} is aligned, as the degrees it is rotated first around the X axis, then
 * around the Y axis and last around the Z axis.
 *
 * @author Joacim Breiler
 */
public record ModelRotation(double x, double y, double z) {
    private static final double GIMBAL_LOCK_EPSILON = 1e-6;
    private static final int DECIMALS = 4;

    /**
     * Turns the already rotated model further around one of the fixed axes. This is not the same
     * as adding to the rotation of that axis, as the rotations of the later axes come after it.
     * <p>
     * The same alignment can be written in more than one way, the one closest to this rotation is
     * returned so the values do not jump while a model is being turned.
     *
     * @param axis    the X, Y or Z axis to turn around
     * @param degrees how far to turn, counter-clockwise seen from the positive end of the axis
     * @return the new rotation, with each angle from 0 up to 360 degrees
     */
    public ModelRotation turn(Axis axis, double degrees) {
        double[][] matrix = multiply(axisMatrix(axis, degrees),
                multiply(axisMatrix(Axis.Z, z), multiply(axisMatrix(Axis.Y, y), axisMatrix(Axis.X, x))));

        double cosY = Math.hypot(matrix[0][0], matrix[1][0]);
        double newY = Math.toDegrees(Math.atan2(-matrix[2][0], cosY));
        if (cosY < GIMBAL_LOCK_EPSILON) {
            // The X and Z rotations turn the model the same way, so Z is kept and X does the rest
            double newX = newY > 0
                    ? Math.toDegrees(Math.atan2(matrix[0][1], matrix[0][2])) + z
                    : Math.toDegrees(Math.atan2(-matrix[0][1], -matrix[0][2])) - z;
            return normalized(newX, newY, z);
        }

        double newX = Math.toDegrees(Math.atan2(matrix[2][1], matrix[2][2]));
        double newZ = Math.toDegrees(Math.atan2(matrix[1][0], matrix[0][0]));
        ModelRotation rotation = normalized(newX, newY, newZ);
        ModelRotation alternative = normalized(newX + 180, 180 - newY, newZ + 180);
        return distanceTo(alternative) < distanceTo(rotation) ? alternative : rotation;
    }

    private double distanceTo(ModelRotation other) {
        return angleBetween(x, other.x) + angleBetween(y, other.y) + angleBetween(z, other.z);
    }

    private static double angleBetween(double a, double b) {
        return Math.abs(Math.IEEEremainder(a - b, 360));
    }

    private static ModelRotation normalized(double x, double y, double z) {
        return new ModelRotation(normalize(x), normalize(y), normalize(z));
    }

    private static double normalize(double degrees) {
        // Rounded first, so an angle a hair below zero does not end up as 360
        return Utils.normalizeRotation(Utils.normalizeRotation(Utils.roundToDecimals(degrees, DECIMALS)));
    }

    private static double[][] axisMatrix(Axis axis, double degrees) {
        double sin = Math.sin(Math.toRadians(degrees));
        double cos = Math.cos(Math.toRadians(degrees));
        return switch (axis) {
            case X -> new double[][]{{1, 0, 0}, {0, cos, -sin}, {0, sin, cos}};
            case Y -> new double[][]{{cos, 0, sin}, {0, 1, 0}, {-sin, 0, cos}};
            case Z -> new double[][]{{cos, -sin, 0}, {sin, cos, 0}, {0, 0, 1}};
            default -> throw new IllegalArgumentException("A model can not be turned around the axis " + axis);
        };
    }

    private static double[][] multiply(double[][] a, double[][] b) {
        double[][] result = new double[3][3];
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                for (int i = 0; i < 3; i++) {
                    result[row][column] += a[row][i] * b[i][column];
                }
            }
        }
        return result;
    }
}
