/*
    Copyright 2023 Will Winder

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
package com.willwinder.universalgcodesender.pendantui.v1.resources;

import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.services.SendProgressService;
import com.willwinder.universalgcodesender.pendantui.v1.model.FileStatus;
import com.willwinder.universalgcodesender.pendantui.v1.model.WorkspaceFileList;
import com.willwinder.universalgcodesender.services.BackendFileLoader;
import com.willwinder.universalgcodesender.services.FileLoader;
import com.willwinder.universalgcodesender.services.LookupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.apache.commons.io.FilenameUtils;
import org.apache.commons.lang3.StringUtils;
import org.glassfish.jersey.media.multipart.FormDataContentDisposition;
import org.glassfish.jersey.media.multipart.FormDataParam;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Optional;

@Tag(name = "Files", description = "Endpoints for loading files and handling files")
@Path("/files")
public class FilesResource {

    @Inject
    private BackendAPI backendAPI;

    private final SendProgressService sendProgress = LookupService.lookup(SendProgressService.class);

    @POST
    @Path("uploadAndOpen")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Operation(summary = "Upload a file and open it")
    public void open(
            @FormDataParam("file") FormDataContentDisposition disposition, @FormDataParam("file") File file) throws Exception {
        File uploadedFile = moveToUniqueDirectory(file, disposition.getFileName());

        FileLoader fileLoader = LookupService.lookupOptional(FileLoader.class)
                .orElseGet(() -> new BackendFileLoader(backendAPI));
        fileLoader.openFile(uploadedFile);
    }

    private static File moveToUniqueDirectory(File file, String clientFileName) throws IOException {
        String fileName = StringUtils.trimToEmpty(FilenameUtils.getName(clientFileName));
        java.nio.file.Path directory = Files.createTempDirectory("ugs-upload-");
        java.nio.file.Path target = directory.resolve(fileName).normalize();
        if (!directory.equals(target.getParent())) {
            throw new BadRequestException("Invalid file name");
        }
        return Files.move(file.toPath(), target).toFile();
    }

    @POST
    @Path("send")
    @Produces(MediaType.APPLICATION_JSON)
    public void send() throws Exception {
        if (backendAPI.isPaused()) {
            backendAPI.pauseResume();
        } else {
            backendAPI.send();
        }
    }

    @GET
    @Path("pause")
    @Produces(MediaType.APPLICATION_JSON)
    public void pause() throws Exception {
        if (!backendAPI.isPaused()) {
            backendAPI.pauseResume();
        }
    }

    @GET
    @Path("cancel")
    @Produces(MediaType.APPLICATION_JSON)
    public void cancel() throws Exception {
        backendAPI.cancel();
    }

    @GET
    @Path("getWorkspaceFileList")
    @Produces(MediaType.APPLICATION_JSON)
    public WorkspaceFileList getWorkspaceFileList() {
        List<String> workspaceFileList = backendAPI.getWorkspaceFileList();
        WorkspaceFileList result = new WorkspaceFileList();
        result.setFileList(workspaceFileList);
        return result;
    }

    @POST
    @Path("openWorkspaceFile")
    public void openWorkspaceFile(@QueryParam("file") String file) throws Exception {
        backendAPI.openWorkspaceFile(file);
    }

    @GET
    @Path("getFileStatus")
    @Produces(MediaType.APPLICATION_JSON)
    public FileStatus getFileStatus() {
        return new FileStatus(Optional.ofNullable(backendAPI.getGcodeFile()).map(File::getAbsolutePath).orElse(""),
                sendProgress.getNumRows(),
                sendProgress.getNumCompletedRows(),
                sendProgress.getNumRemainingRows(),
                sendProgress.getDuration(),
                sendProgress.getRemainingDuration());
    }
}
