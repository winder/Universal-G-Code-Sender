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

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Fetches release information from the GitHub API.
 */
public class GithubReleaseClient {
    private static final String RELEASES_URL = "https://api.github.com/repos/winder/Universal-G-Code-Sender/releases/";
    private static final Duration TIMEOUT = Duration.ofSeconds(15);

    /**
     * Fetches a release.
     *
     * @param path the path of the release relative to the releases endpoint, e.g. {@code latest}
     * @return the release
     * @throws IOException if the release could not be fetched or parsed
     */
    public GithubRelease fetchRelease(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(RELEASES_URL + path))
                .header("Accept", "application/vnd.github+json")
                .timeout(TIMEOUT)
                .build();

        try (HttpClient client = HttpClient.newBuilder()
                .connectTimeout(TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build()) {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IOException("Unexpected response from " + request.uri() + ": " + response.statusCode());
            }
            return parse(response.body());
        }
    }

    private static GithubRelease parse(String json) throws IOException {
        try {
            GithubRelease release = new Gson().fromJson(json, GithubRelease.class);
            if (release == null || release.assets() == null) {
                throw new IOException("The release does not contain any assets");
            }
            return release;
        } catch (JsonParseException e) {
            throw new IOException("Could not parse the release", e);
        }
    }
}
