package com.willwinder.universalgcodesender.fx.actions;

import javafx.stage.FileChooser;
import org.junit.Test;

import java.io.File;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class OpenFileActionTest {

    @Test
    public void createExtensionFilters_shouldStartWithAllSupportedFilesIncludingTheImportFormats() {
        List<FileChooser.ExtensionFilter> filters = OpenFileAction.createExtensionFilters();

        assertThat(filters.getFirst().getExtensions())
                .contains("*.nc", "*.gcode", "*.ugsd", "*.stl", "*.svg", "*.dxf", "*.png")
                .doesNotHaveDuplicates();
    }

    @Test
    public void createExtensionFilters_shouldNotRepeatTheDesignFormatAmongTheImportFormats() {
        List<FileChooser.ExtensionFilter> filters = OpenFileAction.createExtensionFilters();

        assertThat(filters).filteredOn(filter -> filter.getExtensions().contains("*.ugsd")).hasSize(2);
    }

    @Test
    public void isImportedFile_shouldBeTrueForImportFormatsRegardlessOfCase() {
        boolean model = OpenFileAction.isImportedFile(new File("Part.STL"));
        boolean drawing = OpenFileAction.isImportedFile(new File("part.svg"));

        assertThat(model).isTrue();
        assertThat(drawing).isTrue();
    }

    @Test
    public void isImportedFile_shouldBeFalseForDesignAndGcodeFiles() {
        boolean design = OpenFileAction.isImportedFile(new File("part.ugsd"));
        boolean gcode = OpenFileAction.isImportedFile(new File("part.stl.nc"));

        assertThat(design).isFalse();
        assertThat(gcode).isFalse();
    }
}
