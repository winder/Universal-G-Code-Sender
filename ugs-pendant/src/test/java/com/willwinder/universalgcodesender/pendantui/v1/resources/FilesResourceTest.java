/*
    Copyright 2027 Will Winder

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

import com.willwinder.universalgcodesender.services.FileLoader;
import com.willwinder.universalgcodesender.services.LookupService;
import com.willwinder.universalgcodesender.services.SendProgressService;
import jakarta.ws.rs.BadRequestException;
import org.assertj.core.api.Assertions;
import org.glassfish.jersey.media.multipart.FormDataContentDisposition;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

public class FilesResourceTest {
    private static final String UPLOADED_CONTENT = "G0 X1";

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    private final FileLoader fileLoader = mock(FileLoader.class);
    private MockedStatic<LookupService> lookupService;
    private FilesResource filesResource;
    private Path uploadDirectory;

    @Before
    public void setUp() throws IOException {
        lookupService = Mockito.mockStatic(LookupService.class);
        lookupService.when(() -> LookupService.lookup(SendProgressService.class)).thenReturn(mock(SendProgressService.class));
        lookupService.when(() -> LookupService.lookupOptional(FileLoader.class)).thenReturn(Optional.of(fileLoader));
        filesResource = new FilesResource();
        uploadDirectory = temporaryFolder.newFolder("uploads").toPath();
    }

    @After
    public void tearDown() {
        lookupService.close();
    }

    @Test
    public void open_shouldLoadUploadedFileWithOriginalName() throws Exception {
        File upload = createUpload();

        filesResource.open(dispositionFor("my part.gcode"), upload);

        Path openedFile = getOpenedFiles(1).getValue().toPath();
        Assertions.assertThat(openedFile).hasFileName("my part.gcode").hasContent(UPLOADED_CONTENT);
        Assertions.assertThat(upload).doesNotExist();
    }

    @Test
    public void open_shouldNotWriteOutsideUploadDirectoryOnPathTraversal() throws Exception {
        Path target = temporaryFolder.newFile(".test").toPath();
        Files.writeString(target, "original");

        filesResource.open(dispositionFor("../.test"), createUpload());

        Assertions.assertThat(target).hasContent("original");
        Assertions.assertThat(getOpenedFiles(1).getValue()).hasName(".test").hasContent(UPLOADED_CONTENT);
    }

    @Test
    public void open_shouldStripBackslashSeparatedDirectories() throws Exception {
        File upload = createUpload();

        filesResource.open(dispositionFor("..\\..\\part.gcode"), upload);

        Assertions.assertThat(getOpenedFiles(1).getValue()).hasName("part.gcode").hasContent(UPLOADED_CONTENT);
    }

    @Test
    public void open_shouldNotOverwriteFileNextToUpload() throws Exception {
        Path existingFile = Files.writeString(uploadDirectory.resolve("part.gcode"), "original");

        filesResource.open(dispositionFor("part.gcode"), createUpload());

        Assertions.assertThat(existingFile).hasContent("original");
    }

    @Test
    public void open_shouldKeepUploadsWithSameNameSeparate() throws Exception {
        filesResource.open(dispositionFor("part.gcode"), createUpload());
        filesResource.open(dispositionFor("part.gcode"), createUpload());

        Assertions.assertThat(getOpenedFiles(2).getAllValues()).doesNotHaveDuplicates().allMatch(File::exists);
    }

    @Test
    public void open_shouldRejectInvalidFileNames() throws Exception {
        File upload = createUpload();

        for (String fileName : new String[]{null, "", " ", "directory/ ", " .. ", ".", "..", "../..", "..\\..", "directory/"}) {
            Assertions.assertThatThrownBy(() -> filesResource.open(dispositionFor(fileName), upload))
                    .as("File name '%s'", fileName)
                    .isInstanceOf(BadRequestException.class);
        }
        verify(fileLoader, never()).openFile(any());
    }

    private File createUpload() throws IOException {
        return Files.writeString(Files.createTempFile(uploadDirectory, "rep", "tmp"), UPLOADED_CONTENT).toFile();
    }

    private FormDataContentDisposition dispositionFor(String fileName) {
        return FormDataContentDisposition.name("file").fileName(fileName).build();
    }

    private ArgumentCaptor<File> getOpenedFiles(int expectedCount) throws Exception {
        ArgumentCaptor<File> openedFile = ArgumentCaptor.forClass(File.class);
        verify(fileLoader, times(expectedCount)).openFile(openedFile.capture());
        return openedFile;
    }
}
