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
package com.willwinder.universalgcodesender.fx.service.update;

import org.apache.commons.lang3.SystemUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

/**
 * Identifies which of the installers in a release that fits a computer.
 *
 * @param architecture the architecture as written in the installer file names, e.g. {@code x64}
 * @param extension    the file extension of the installer, e.g. {@code msi}
 */
public record InstallerType(String architecture, String extension) {

    /**
     * Returns the installer type for the computer the application is running on.
     */
    public static InstallerType current() {
        return new InstallerType(currentArchitecture(), currentExtension());
    }

    /**
     * Returns a pattern matching the file name of the installer, with the version as the first group.
     */
    public Pattern fileNamePattern() {
        return Pattern.compile("ugs-(\\d+\\.\\d+\\.\\d+)-" + Pattern.quote(architecture + "." + extension));
    }

    private static String currentArchitecture() {
        return switch (SystemUtils.OS_ARCH) {
            case "amd64", "x86_64" -> "x64";
            case "arm64" -> "aarch64";
            default -> SystemUtils.OS_ARCH;
        };
    }

    private static String currentExtension() {
        if (SystemUtils.IS_OS_WINDOWS) {
            return "msi";
        } else if (SystemUtils.IS_OS_MAC) {
            return "dmg";
        }
        return Files.exists(Path.of("/etc/debian_version")) ? "deb" : "rpm";
    }
}
