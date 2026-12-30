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

import org.junit.Test;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

public class UpdateServiceTest {
    private static final InstallerType WINDOWS = new InstallerType("x64", "msi");
    private final GithubReleaseClient client = mock(GithubReleaseClient.class);

    @Test
    public void findUpdate_shouldReturnInstallerForPlatformFromLatestRelease() throws Exception {
        when(client.fetchRelease("latest")).thenReturn(release("ugs-2.1.30-aarch64.dmg", "ugs-2.1.30-x64.exe",
                "ugs-2.1.30-x64.msi", "win64-ugs-platform-app-2.1.30.zip"));
        UpdateService service = new UpdateService(client, WINDOWS, "2.1.27");

        Optional<AvailableUpdate> update = service.findUpdate();

        assertThat(update).get().extracting(AvailableUpdate::downloadUrl).isEqualTo("https://example.com/ugs-2.1.30-x64.msi");
        assertThat(update).get().extracting(result -> result.version().toString()).isEqualTo("2.1.30");
    }

    @Test
    public void findUpdate_shouldReturnNewestNightlyForNightlyBuilds() throws Exception {
        when(client.fetchRelease("tags/nightly")).thenReturn(release("ugs-2.0-x64.msi", "ugs-2.0.1001-x64.msi", "ugs-2.0.999-x64.msi"));
        UpdateService service = new UpdateService(client, WINDOWS, "2.0.998-SNAPSHOT");

        Optional<AvailableUpdate> update = service.findUpdate();

        assertThat(update).get().extracting(AvailableUpdate::downloadUrl).isEqualTo("https://example.com/ugs-2.0.1001-x64.msi");
    }

    @Test
    public void findUpdate_shouldReturnEmptyWhenVersionIsNotNewer() throws Exception {
        when(client.fetchRelease("latest")).thenReturn(release("ugs-2.1.30-x64.msi"));

        Optional<AvailableUpdate> sameVersion = new UpdateService(client, WINDOWS, "2.1.30").findUpdate();
        Optional<AvailableUpdate> newerVersion = new UpdateService(client, WINDOWS, "2.1.31").findUpdate();

        assertThat(sameVersion).isEmpty();
        assertThat(newerVersion).isEmpty();
    }

    @Test
    public void findUpdate_shouldReturnEmptyWhenInstallerIsMissingForPlatform() throws Exception {
        when(client.fetchRelease("latest")).thenReturn(release("ugs-2.1.30-x64.deb"));
        UpdateService service = new UpdateService(client, WINDOWS, "2.1.27");

        Optional<AvailableUpdate> update = service.findUpdate();

        assertThat(update).isEmpty();
    }

    @Test
    public void findUpdate_shouldNotFetchReleasesForDevelopmentBuilds() throws Exception {
        UpdateService service = new UpdateService(client, WINDOWS, "2.0-SNAPSHOT");

        Optional<AvailableUpdate> update = service.findUpdate();

        assertThat(update).isEmpty();
        verifyNoInteractions(client);
    }

    @Test
    public void findUpdate_shouldPropagateFetchErrors() throws Exception {
        when(client.fetchRelease(anyString())).thenThrow(new IOException("rate limited"));
        UpdateService service = new UpdateService(client, WINDOWS, "2.1.27");

        assertThatThrownBy(service::findUpdate).isInstanceOf(IOException.class);
    }

    private static GithubRelease release(String... names) {
        List<GithubRelease.Asset> assets = Stream.of(names)
                .map(name -> new GithubRelease.Asset(name, "https://example.com/" + name))
                .toList();
        return new GithubRelease(assets);
    }
}
