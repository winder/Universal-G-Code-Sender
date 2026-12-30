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
package com.willwinder.universalgcodesender.fx.service;

import org.junit.Test;

import java.io.File;
import java.util.Optional;

import static org.junit.Assert.assertEquals;

public class MacOpenFileHandlerTest {

    @Test
    public void toFileShouldDecodeSpacesAndInternationalCharacters() {
        assertEquals(Optional.of(new File("/tmp/my file å.gcode")), MacOpenFileHandler.toFile("file:///tmp/my%20file%20%C3%A5.gcode"));
    }

    @Test
    public void toFileShouldIgnoreOtherSchemes() {
        assertEquals(Optional.empty(), MacOpenFileHandler.toFile("https://example.com/file.gcode"));
    }

    @Test
    public void toFileShouldIgnoreInvalidUrls() {
        assertEquals(Optional.empty(), MacOpenFileHandler.toFile("file:///not valid"));
    }
}
