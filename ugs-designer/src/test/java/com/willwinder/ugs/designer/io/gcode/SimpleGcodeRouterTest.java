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
package com.willwinder.ugs.designer.io.gcode;

import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.entities.cuttable.MeshStrategy;
import com.willwinder.ugs.designer.entities.cuttable.RotaryAxis;
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.ugs.designer.io.stl.StlTestFiles;
import com.willwinder.ugs.designer.model.Settings;
import org.junit.Test;

import java.io.IOException;
import java.io.StringWriter;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SimpleGcodeRouterTest {
    private static final Pattern A_WORD = Pattern.compile("A(-?[\\d.]+)");

    private static Set<Double> rotaryAngles(MeshStrategy strategy) throws IOException {
        MeshModel model = new MeshModel(new StlMesh(StlTestFiles.cylinderAlongX(20, 5, 36)));
        model.setRotaryAxis(RotaryAxis.A);
        model.setStockDiameter(14);
        model.setStrategy(strategy);
        Settings settings = new Settings();
        settings.setToolDiameter(2);
        settings.setToolStepOver(0.5);

        StringWriter writer = new StringWriter();
        new SimpleGcodeRouter(settings).toGcode(List.of(model), writer);

        Matcher matcher = A_WORD.matcher(writer.toString());
        return matcher.results().map(result -> Double.parseDouble(result.group(1))).collect(Collectors.toSet());
    }

    @Test
    public void toGcode_shouldOnlyCarveTheIndexedSidesForAnIndexedFinish() throws IOException {
        Set<Double> angles = rotaryAngles(MeshStrategy.INDEXED_FINISH);

        assertEquals(Set.of(0d, 90d, 180d, 270d), angles);
    }

    @Test
    public void toGcode_shouldTurnTheStockAllTheWayAroundForAFinish() throws IOException {
        Set<Double> angles = rotaryAngles(MeshStrategy.FINISH);

        assertTrue(angles.size() > 4);
    }
}
