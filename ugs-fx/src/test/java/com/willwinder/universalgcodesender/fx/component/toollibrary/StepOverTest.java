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
package com.willwinder.universalgcodesender.fx.component.toollibrary;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class StepOverTest {

    @Test
    public void toPercent_shouldConvertTheStoredFraction() {
        assertThat(StepOver.toPercent(0.4)).isEqualTo(40);
        assertThat(StepOver.toPercent(0.125)).isEqualTo(12.5);
    }

    @Test
    public void toFraction_shouldConvertTheEditedPercentage() {
        assertThat(StepOver.toFraction(40)).isEqualTo(0.4);
        assertThat(StepOver.toFraction(12.5)).isEqualTo(0.125);
    }

    @Test
    public void toFraction_shouldGiveBackExactlyTheStoredFraction() {
        for (int i = 1; i <= 1000; i++) {
            double fraction = i / 1000d;
            assertThat(StepOver.toFraction(StepOver.toPercent(fraction))).isEqualTo(fraction);
        }
    }
}
