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

import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.universalgcodesender.model.Axis;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class ModelRotationTest {
    private static final StlMesh MESH = new StlMesh(new float[]{1, 0, 0, 0, 2, 0, 0, 0, 3});

    private static StlMesh rotate(StlMesh mesh, ModelRotation rotation) {
        return mesh.rotate(rotation.x(), rotation.y(), rotation.z());
    }

    @Test
    public void turn_shouldTurnTheAlignedModelAroundTheFixedAxis() {
        for (Axis axis : List.of(Axis.X, Axis.Y, Axis.Z)) {
            for (int x = 0; x < 360; x += 45) {
                for (int y = 0; y < 360; y += 45) {
                    for (int z = 0; z < 360; z += 45) {
                        for (int degrees = -170; degrees < 180; degrees += 35) {
                            ModelRotation rotation = new ModelRotation(x, y, z);
                            StlMesh expected = rotate(rotate(MESH, rotation), new ModelRotation(
                                    axis == Axis.X ? degrees : 0, axis == Axis.Y ? degrees : 0, axis == Axis.Z ? degrees : 0));

                            StlMesh turned = rotate(MESH, rotation.turn(axis, degrees));

                            assertArrayEquals(rotation + " turned " + degrees + " around " + axis,
                                    expected.getCoordinates(), turned.getCoordinates(), 1e-4f);
                        }
                    }
                }
            }
        }
    }

    @Test
    public void turn_shouldOnlyChangeTheAxisWhenTheOthersAreNotRotated() {
        for (int degrees = 0; degrees < 360; degrees += 15) {
            assertEquals(new ModelRotation(degrees, 0, 0), new ModelRotation(0, 0, 0).turn(Axis.X, degrees));
            assertEquals(new ModelRotation(0, 0, degrees), new ModelRotation(0, 0, 0).turn(Axis.Z, degrees));
        }
        for (int degrees = -165; degrees < 180; degrees += 15) {
            assertEquals(new ModelRotation(0, (degrees + 360) % 360, 0), new ModelRotation(0, 0, 0).turn(Axis.Y, degrees));
        }
    }

    @Test
    public void turn_shouldRejectOtherAxes() {
        ModelRotation rotation = new ModelRotation(0, 0, 0);

        assertThrows(IllegalArgumentException.class, () -> rotation.turn(Axis.A, 10));
    }
}
