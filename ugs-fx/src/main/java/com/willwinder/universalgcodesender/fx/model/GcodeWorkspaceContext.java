package com.willwinder.universalgcodesender.fx.model;

import com.willwinder.universalgcodesender.gcode.GcodeStats;
import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.model.Position;
import com.willwinder.universalgcodesender.services.LookupService;

import java.io.File;
import java.util.Optional;

public class GcodeWorkspaceContext extends WorkspaceContext {
    public GcodeWorkspaceContext(File file) {
        super(file);
    }

    /**
     * Hands the file to the backend. Called on the JavaFX thread, the JavaFX backend loads it on
     * its loader thread and reports progress and completion through the file events, so a large
     * program does not freeze the UI.
     */
    @Override
    public void open() {
        if (!file.exists()) {
            throw new IllegalArgumentException("File does not exist: " + file.getAbsolutePath());
        }

        try {
            BackendAPI backend = LookupService.lookup(BackendAPI.class);
            backend.getSettings().setLastWorkingDirectory(file.getParent());
            backend.setGcodeFile(file);
        } catch (Exception e) {
            throw new IllegalArgumentException("Not a valid gcode file: " + file.getAbsolutePath(), e);
        }
    }

    @Override
    public String getFileExtension() {
        return "gcode";
    }

    /**
     * The workspace size is the bounding box of the loaded gcode. Only available once the file has
     * been parsed (i.e. after a {@code FILE_LOADED} event).
     */
    @Override
    public Optional<WorkspaceBounds> getBounds() {
        BackendAPI backend = LookupService.lookup(BackendAPI.class);
        GcodeStats stats = backend.getGcodeStats();
        if (stats == null || stats.getMin() == null || stats.getMax() == null) {
            return Optional.empty();
        }

        Position min = stats.getMin();
        Position max = stats.getMax();
        boolean hasX = hasExtent(min.getX(), max.getX());
        boolean hasY = hasExtent(min.getY(), max.getY());
        if (!hasX && !hasY) {
            return Optional.empty();
        }
        return Optional.of(new WorkspaceBounds(
                hasX ? min.getX() : 0,
                hasY ? min.getY() : 0,
                hasX ? max.getX() : 0,
                hasY ? max.getY() : 0));
    }

    // The stats start out with the minimum above the maximum, and an axis the program never moves
    // is left that way
    private static boolean hasExtent(double min, double max) {
        return min <= max;
    }
}
