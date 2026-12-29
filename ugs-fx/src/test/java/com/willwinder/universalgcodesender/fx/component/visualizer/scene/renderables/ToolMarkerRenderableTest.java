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
package com.willwinder.universalgcodesender.fx.component.visualizer.scene.renderables;

import com.willwinder.universalgcodesender.model.Position;
import com.willwinder.universalgcodesender.model.UnitUtils;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

public class ToolMarkerRenderableTest {

    private static double[] transform(float[] matrix, double x, double y, double z, double w) {
        double[] result = new double[3];
        for (int row = 0; row < 3; row++) {
            result[row] = matrix[row] * x + matrix[4 + row] * y + matrix[8 + row] * z + matrix[12 + row] * w;
        }
        return result;
    }

    @Test
    public void modelMatrix_shouldPlaceTheTipWhereTheToolpathIsDrawn() {
        Position expected = new Position(12, 3, 20, 35, -50, 0, UnitUtils.Units.MM).getCartesian();

        float[] matrix = ToolMarkerRenderable.modelMatrix(12, 3, 20, 35, -50);

        double[] tip = transform(matrix, 0, 0, 0, 1);
        assertThat(tip[0]).isCloseTo(expected.getX(), within(1e-4));
        assertThat(tip[1]).isCloseTo(expected.getY(), within(1e-4));
        assertThat(tip[2]).isCloseTo(expected.getZ(), within(1e-4));
    }

    @Test
    public void modelMatrix_shouldPointTheToolAtTheRotaryAxis() {
        float[] matrix = ToolMarkerRenderable.modelMatrix(5, 0, 10, 90, 0);

        double[] tip = transform(matrix, 0, 0, 0, 1);
        double[] axis = transform(matrix, 0, 0, 1, 0);

        assertThat(tip[0]).isCloseTo(5, within(1e-4));
        assertThat(axis[0]).isCloseTo(0, within(1e-6));
        assertThat(axis[1]).isCloseTo(tip[1] / 10, within(1e-6));
        assertThat(axis[2]).isCloseTo(tip[2] / 10, within(1e-6));
    }
}
