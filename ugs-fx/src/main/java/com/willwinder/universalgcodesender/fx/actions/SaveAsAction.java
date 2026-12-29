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

import com.willwinder.ugs.designer.io.gcode.GcodeDesignWriter;
import com.willwinder.ugs.designer.logic.ControllerFactory;
import com.willwinder.universalgcodesender.fx.helper.FileChooserHelper;
import com.willwinder.universalgcodesender.fx.helper.WindowHelper;
import com.willwinder.universalgcodesender.fx.model.UgsdWorkspaceContext;
import com.willwinder.universalgcodesender.fx.model.WorkspaceContext;
import com.willwinder.universalgcodesender.fx.service.WorkspaceManager;
import com.willwinder.universalgcodesender.i18n.Localization;
import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.services.LookupService;
import com.willwinder.universalgcodesender.utils.ThreadHelper;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Saves the design to a new file, or exports its G-code. Which one is decided by the file type
 * chosen in the dialog, or by the extension typed into the file name.
 */
public class SaveAsAction extends BaseAction {
    private static final Logger LOGGER = Logger.getLogger(SaveAsAction.class.getName());
    private static final String ICON_BASE = "icons/save.svg";
    private static final String TITLE = "Save as...";
    private static final List<String> GCODE_EXTENSIONS = List.of("gcode", "nc", "ngc", "tap");

    public SaveAsAction() {
        super(TITLE, TITLE, Localization.getString("actions.category.file"), ICON_BASE);
        setMenuVisible(true);
        setMenuOrder(125);
        setDefaultShortcut("SHORTCUT+SHIFT+S");
        enabledProperty().set(false);

        WorkspaceManager.getInstance().addListener(new WorkspaceManager.WorkspaceListener() {
            @Override
            public void onWorkspaceOpened(WorkspaceContext workspace) {
                enabledProperty().set(workspace instanceof UgsdWorkspaceContext);
            }

            @Override
            public void onWorkspaceClosed() {
                enabledProperty().set(false);
            }

            @Override
            public void onWorkspaceDirtyStateChanged(WorkspaceContext workspace, boolean dirty) {
                // Saving as a new file is possible whether or not the design has changes
            }
        });
    }

    @Override
    public void handleAction(ActionEvent event) {
        WorkspaceContext workspace = WorkspaceManager.getInstance().getActiveWorkspace().orElse(null);
        if (!(workspace instanceof UgsdWorkspaceContext)) {
            return;
        }

        BackendAPI backend = LookupService.lookup(BackendAPI.class);
        FileChooser.ExtensionFilter designFilter = new FileChooser.ExtensionFilter("UGS design files", "*." + UgsdWorkspaceContext.FILE_EXTENSION);
        FileChooser.ExtensionFilter gcodeFilter = new FileChooser.ExtensionFilter("G-code files",
                GCODE_EXTENSIONS.stream().map(extension -> "*." + extension).toList());

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(TITLE);
        fileChooser.setInitialDirectory(FileChooserHelper.resolveInitialDirectory(backend.getSettings().getLastWorkingDirectory()));
        fileChooser.setInitialFileName(baseName(workspace) + "." + UgsdWorkspaceContext.FILE_EXTENSION);
        fileChooser.getExtensionFilters().addAll(designFilter, gcodeFilter);
        fileChooser.setSelectedExtensionFilter(designFilter);

        Window owner = WindowHelper.resolveWindow(event);
        File selectedFile = fileChooser.showSaveDialog(owner);
        if (selectedFile == null) {
            return;
        }

        Target target = resolveTarget(selectedFile, fileChooser.getSelectedExtensionFilter() == gcodeFilter);
        backend.getSettings().setLastWorkingDirectory(target.file().getParent());
        if (target.isGcode()) {
            ThreadHelper.invokeLater(() -> exportGcode(owner, target.file()));
        } else {
            workspace.setFile(target.file());
            SaveAction.writeDesign(workspace);
        }
    }

    private static String baseName(WorkspaceContext workspace) {
        return workspace.getFile() == null ? "design" : FilenameUtils.getBaseName(workspace.getFile().getName());
    }

    /**
     * A file name typed with a G-code extension is exported as G-code even if the design file type
     * was chosen, since not every platform reports the chosen type. A name without a known
     * extension gets the extension of the chosen type.
     *
     * @param selectedFile        the file chosen in the dialog
     * @param gcodeFilterSelected if the G-code file type was chosen in the dialog
     * @return the file to write and whether it is G-code
     */
    static Target resolveTarget(File selectedFile, boolean gcodeFilterSelected) {
        String extension = FilenameUtils.getExtension(selectedFile.getName()).toLowerCase(Locale.ROOT);
        if (GCODE_EXTENSIONS.contains(extension)) {
            return new Target(selectedFile, true);
        }
        if (extension.equals(UgsdWorkspaceContext.FILE_EXTENSION)) {
            return new Target(selectedFile, false);
        }

        String suffix = gcodeFilterSelected ? GCODE_EXTENSIONS.getFirst() : UgsdWorkspaceContext.FILE_EXTENSION;
        return new Target(new File(selectedFile.getParentFile(), selectedFile.getName() + "." + suffix), gcodeFilterSelected);
    }

    /**
     * Generating the G-code of a large design takes a while, so it is written off the JavaFX thread.
     */
    private static void exportGcode(Window owner, File file) {
        try {
            new GcodeDesignWriter().write(file, ControllerFactory.getController());
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Could not export the G-code to " + file, e);
            Platform.runLater(() -> {
                Alert alert = new Alert(Alert.AlertType.WARNING, "Could not export the G-code to " + file.getName(), ButtonType.OK);
                alert.setHeaderText(null);
                alert.setTitle(TITLE);
                alert.initOwner(owner);
                alert.showAndWait();
            });
        }
    }

    record Target(File file, boolean isGcode) {
    }
}
