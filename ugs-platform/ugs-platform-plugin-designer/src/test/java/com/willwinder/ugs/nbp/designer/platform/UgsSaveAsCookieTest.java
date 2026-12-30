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
package com.willwinder.ugs.nbp.designer.platform;

import com.willwinder.ugs.designer.logic.ControllerFactory;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.openide.filesystems.FileObject;

import java.io.File;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class UgsSaveAsCookieTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void saveAs_shouldExportGcodeForNcFiles() {
        ControllerFactory.getController().newDrawing();
        FileObject folder = mock(FileObject.class);
        when(folder.getPath()).thenReturn(temporaryFolder.getRoot().getPath());
        UgsSaveAsCookie cookie = new UgsSaveAsCookie(mock(UgsDataObject.class));

        cookie.saveAs(folder, "part.nc");

        assertTrue(new File(temporaryFolder.getRoot(), "part.nc").exists());
        assertFalse(new File(temporaryFolder.getRoot(), "part.nc.ugsd").exists());
    }

    @Test
    public void isGcodeFile_shouldIgnoreCase() {
        assertTrue(UgsSaveAsCookie.isGcodeFile("part.NC"));
        assertTrue(UgsSaveAsCookie.isGcodeFile("part.gcode"));
    }

    @Test
    public void isGcodeFile_shouldBeFalseForDesigns() {
        assertFalse(UgsSaveAsCookie.isGcodeFile("part.ugsd"));
    }
}
