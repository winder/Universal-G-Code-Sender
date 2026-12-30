/*
    Copyright 2025 Joacim Breiler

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

import com.willwinder.ugs.designer.io.DesignFileImporter;
import com.willwinder.universalgcodesender.fx.helper.FileChooserHelper;
import com.willwinder.universalgcodesender.fx.model.UgsdWorkspaceContext;
import com.willwinder.universalgcodesender.fx.service.WorkspaceManager;
import com.willwinder.universalgcodesender.services.LookupService;
import com.willwinder.universalgcodesender.i18n.Localization;
import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.model.UGSEvent;
import com.willwinder.universalgcodesender.model.events.ControllerStateEvent;
import com.willwinder.universalgcodesender.model.events.FileStateEvent;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

public class OpenFileAction extends BaseAction {

    private static final String ICON_BASE = "icons/open.svg";
    private static final List<String> GCODE_PATTERNS = List.of("*.nc", "*.txt", "*.gcode", "*.ngc");
    private static final String DESIGN_EXTENSION = "ugsd";
    private static final String DESIGN_PATTERN = "*." + DESIGN_EXTENSION;
    private final BackendAPI backend;

    public OpenFileAction() {
        super(Localization.getString("platform.menu.open"), Localization.getString("platform.menu.open"), Localization.getString("actions.category.file"), ICON_BASE);
        setMenuVisible(true);
        setMenuOrder(110);
        setDefaultShortcut("SHORTCUT+O");
        backend = LookupService.lookup(BackendAPI.class);
        backend.addUGSEventListener(this::onEvent);
        enabledProperty().set(!backend.isConnected() || backend.isIdle());
    }

    private void onEvent(UGSEvent event) {
        if (event instanceof ControllerStateEvent || event instanceof FileStateEvent) {
            enabledProperty().set(!backend.isConnected() || backend.isIdle());
        }
    }

    @Override
    public void handleAction(ActionEvent event) {
        BackendAPI backend = LookupService.lookup(BackendAPI.class);
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Open Resource File");
        fileChooser.setInitialDirectory(FileChooserHelper.resolveInitialDirectory(backend.getSettings().getLastWorkingDirectory()));
        fileChooser.getExtensionFilters().addAll(createExtensionFilters());

        Window window = ((Node) event.getSource()).getScene().getWindow();

        File selectedFile = fileChooser.showOpenDialog(window);
        if (selectedFile == null) {
            return;
        }

        openFile(window, selectedFile);
    }

    /**
     * Opens the file as a workspace, or imports it to a design if it is a format that the designer reads
     */
    public static void openFile(Window window, File file) {
        try {
            if (isImportedFile(file)) {
                importToDesign(window, file);
            } else {
                WorkspaceManager.getInstance().open(file);
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static List<FileChooser.ExtensionFilter> createExtensionFilters() {
        List<FileChooser.ExtensionFilter> importFilters = importFormats()
                .map(format -> new FileChooser.ExtensionFilter(format.description(), patterns(format.extensions().stream())))
                .toList();
        List<String> allPatterns = Stream.concat(
                        Stream.concat(GCODE_PATTERNS.stream(), Stream.of(DESIGN_PATTERN)),
                        importFilters.stream().flatMap(filter -> filter.getExtensions().stream()))
                .toList();

        List<FileChooser.ExtensionFilter> filters = new ArrayList<>();
        filters.add(new FileChooser.ExtensionFilter("All supported files", allPatterns));
        filters.add(new FileChooser.ExtensionFilter("Gcode files", GCODE_PATTERNS));
        filters.add(new FileChooser.ExtensionFilter("UGS design files", DESIGN_PATTERN));
        filters.addAll(importFilters);
        return filters;
    }

    /**
     * A design file is opened as a workspace of its own, every other format the designer reads
     * is imported into a design.
     */
    static boolean isImportedFile(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        return importFormats()
                .flatMap(format -> format.extensions().stream())
                .anyMatch(extension -> name.endsWith("." + extension));
    }

    private static Stream<DesignFileImporter.FileFormat> importFormats() {
        return DesignFileImporter.FILE_FORMATS.stream()
                .filter(format -> !format.extensions().contains(DESIGN_EXTENSION));
    }

    private static List<String> patterns(Stream<String> extensions) {
        return extensions.map(extension -> "*." + extension).toList();
    }

    private static void importToDesign(Window window, File file) throws Exception {
        WorkspaceManager workspaceManager = WorkspaceManager.getInstance();
        boolean designIsOpen = workspaceManager.getActiveWorkspace()
                .filter(UgsdWorkspaceContext.class::isInstance)
                .isPresent();
        if (!designIsOpen) {
            workspaceManager.setWorkspace(new UgsdWorkspaceContext(null));
        }
        DesignImportAction.importFile(window, file);
    }
}
