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
package com.willwinder.universalgcodesender.fx.actions;

import org.junit.Test;

import java.io.File;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SaveAsActionTest {

    @Test
    public void resolveTarget_shouldSaveTheDesignWhenTheDesignTypeIsChosen() {
        SaveAsAction.Target target = SaveAsAction.resolveTarget(new File("/tmp/part"), false);

        assertFalse(target.isGcode());
        assertEquals(new File("/tmp/part.ugsd"), target.file());
    }

    @Test
    public void resolveTarget_shouldExportGcodeWhenTheGcodeTypeIsChosen() {
        SaveAsAction.Target target = SaveAsAction.resolveTarget(new File("/tmp/part"), true);

        assertTrue(target.isGcode());
        assertEquals(new File("/tmp/part.gcode"), target.file());
    }

    @Test
    public void resolveTarget_shouldExportGcodeWhenTheNameHasAGcodeExtension() {
        SaveAsAction.Target target = SaveAsAction.resolveTarget(new File("/tmp/part.NC"), false);

        assertTrue(target.isGcode());
        assertEquals(new File("/tmp/part.NC"), target.file());
    }

    @Test
    public void resolveTarget_shouldSaveTheDesignWhenTheNameHasTheDesignExtension() {
        SaveAsAction.Target target = SaveAsAction.resolveTarget(new File("/tmp/part.ugsd"), true);

        assertFalse(target.isGcode());
        assertEquals(new File("/tmp/part.ugsd"), target.file());
    }

    @Test
    public void resolveTarget_shouldKeepOtherExtensionsAsPartOfTheName() {
        SaveAsAction.Target target = SaveAsAction.resolveTarget(new File("/tmp/part.v2"), true);

        assertTrue(target.isGcode());
        assertEquals(new File("/tmp/part.v2.gcode"), target.file());
    }
}
