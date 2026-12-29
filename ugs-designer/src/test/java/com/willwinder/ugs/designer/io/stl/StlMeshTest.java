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

import org.junit.Test;

import java.awt.geom.Rectangle2D;
import java.util.OptionalDouble;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class StlMeshTest {

    @Test
    public void rotate_shouldTurnCounterClockwiseAroundTheXAxis() {
        StlMesh mesh = new StlMesh(new float[]{0, 1, 0, 0, 1, 0, 0, 1, 0});

        StlMesh rotated = mesh.rotate(90, 0, 0);

        assertArrayEquals(new float[]{0, 0, 1, 0, 0, 1, 0, 0, 1}, rotated.getCoordinates(), 0.0001f);
    }

    @Test
    public void rotate_shouldTurnAroundXThenYThenZ() {
        StlMesh mesh = new StlMesh(new float[]{0, 1, 0, 0, 1, 0, 0, 1, 0});

        StlMesh rotated = mesh.rotate(90, 90, 90);

        assertArrayEquals(new float[]{0, 1, 0, 0, 1, 0, 0, 1, 0}, rotated.getCoordinates(), 0.0001f);
    }

    @Test
    public void rotate_shouldUpdateTheBounds() {
        StlMesh mesh = new StlMesh(StlTestFiles.box(0, 0, 0, 20, 10, 4));

        StlMesh rotated = mesh.rotate(90, 0, 0);

        Rectangle2D.Double bounds = rotated.getBounds();
        assertEquals(20, bounds.width, 0.0001);
        assertEquals(4, bounds.height, 0.0001);
        assertEquals(10, rotated.getHeight(), 0.0001);
    }

    @Test
    public void toBinaryStl_shouldBeReadBackAsTheSameMesh() {
        StlMesh mesh = new StlMesh(StlTestFiles.box(0, 1, 2, 3, 4, 5));

        StlMesh read = new StlParser().parse(mesh.toBinaryStl());

        assertArrayEquals(mesh.getCoordinates(), read.getCoordinates(), 0);
    }

    @Test
    public void intersectRay_shouldReturnTheDistanceToTheClosestTriangle() {
        StlMesh mesh = new StlMesh(new float[]{
                0, 0, 5, 10, 0, 5, 0, 10, 5,
                0, 0, 2, 10, 0, 2, 0, 10, 2});

        OptionalDouble distance = mesh.intersectRay(new double[]{2, 2, 20}, new double[]{0, 0, -2});

        assertEquals(7.5, distance.orElseThrow(), 1e-9);
    }

    @Test
    public void intersectRay_shouldMissWhenPassingBesideTheMesh() {
        StlMesh mesh = new StlMesh(new float[]{0, 0, 5, 10, 0, 5, 0, 10, 5});

        OptionalDouble distance = mesh.intersectRay(new double[]{8, 8, 20}, new double[]{0, 0, -1});

        assertTrue(distance.isEmpty());
    }

    @Test
    public void intersectRay_shouldIgnoreTrianglesBehindTheOrigin() {
        StlMesh mesh = new StlMesh(new float[]{0, 0, 5, 10, 0, 5, 0, 10, 5});

        OptionalDouble distance = mesh.intersectRay(new double[]{2, 2, 0}, new double[]{0, 0, -1});

        assertTrue(distance.isEmpty());
    }
}
