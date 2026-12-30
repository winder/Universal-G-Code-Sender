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

import com.willwinder.universalgcodesender.utils.SemanticVersion;
import com.willwinder.universalgcodesender.utils.Version;

import java.io.IOException;
import java.text.ParseException;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds newer versions of the application. Nightly builds are only updated to newer nightly builds
 * and released versions only to newer releases.
 */
public class UpdateService {
    private static final String LATEST_RELEASE = "latest";
    private static final String NIGHTLY_RELEASE = "tags/nightly";
    private static final String NIGHTLY_SUFFIX = "-SNAPSHOT";

    // Local builds have a version like 2.1-SNAPSHOT, only the published ones have a third number
    private static final Pattern PUBLISHED_VERSION = Pattern.compile("\\d+\\.\\d+\\.\\d+(" + NIGHTLY_SUFFIX + ")?");

    private final GithubReleaseClient releaseClient;
    private final InstallerType installerType;
    private final String currentVersion;

    public UpdateService() {
        this(new GithubReleaseClient(), InstallerType.current(), Version.getVersion());
    }

    UpdateService(GithubReleaseClient releaseClient, InstallerType installerType, String currentVersion) {
        this.releaseClient = releaseClient;
        this.installerType = installerType;
        this.currentVersion = currentVersion.trim();
    }

    /**
     * Returns whether the running application is a published build, local development builds have no
     * version that can be compared.
     */
    public boolean isPublishedBuild() {
        return PUBLISHED_VERSION.matcher(currentVersion).matches();
    }

    /**
     * Looks for an installer that is newer than the running version. This does a blocking network
     * request and should not be called from the UI thread.
     *
     * @return the newest update or empty if the application is up to date
     * @throws IOException if the release information could not be fetched
     */
    public Optional<AvailableUpdate> findUpdate() throws IOException, InterruptedException {
        if (!isPublishedBuild()) {
            return Optional.empty();
        }

        SemanticVersion current = parseVersion(currentVersion);
        String releasePath = currentVersion.endsWith(NIGHTLY_SUFFIX) ? NIGHTLY_RELEASE : LATEST_RELEASE;
        return releaseClient.fetchRelease(releasePath).assets().stream()
                .map(this::toUpdate)
                .filter(Objects::nonNull)
                .filter(update -> update.version().compareTo(current) > 0)
                .max(Comparator.comparing(AvailableUpdate::version));
    }

    private AvailableUpdate toUpdate(GithubRelease.Asset asset) {
        Matcher matcher = installerType.fileNamePattern().matcher(asset.name());
        return matcher.matches() ? new AvailableUpdate(parseVersion(matcher.group(1)), asset.downloadUrl()) : null;
    }

    private static SemanticVersion parseVersion(String version) {
        try {
            return new SemanticVersion(version);
        } catch (ParseException e) {
            throw new IllegalArgumentException("Could not parse version " + version, e);
        }
    }
}
