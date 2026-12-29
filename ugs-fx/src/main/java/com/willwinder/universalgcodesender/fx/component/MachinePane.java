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
package com.willwinder.universalgcodesender.fx.component;

import com.willwinder.universalgcodesender.fx.component.dro.MachineStatusPane;
import com.willwinder.universalgcodesender.fx.component.jog.JogPane;
import com.willwinder.universalgcodesender.fx.helper.SplitPaneDividerPersistence;
import com.willwinder.universalgcodesender.fx.settings.Settings;
import javafx.application.Platform;
import javafx.geometry.Orientation;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.Region;

/**
 * The machine status and the jogging controls, stacked in a vertical split whose divider
 * position is persisted.
 */
public class MachinePane extends SplitPane {
    private final MachineStatusPane machineStatusPane = new MachineStatusPane();
    private final JogPane jogPane = new JogPane();
    private final ScrollPane jogScrollPane = createJogScrollPane(jogPane);
    private boolean dividerPersisted;

    public MachinePane() {
        getStyleClass().add("machine-pane");
        getItems().addAll(machineStatusPane, jogScrollPane);
        setOrientation(Orientation.VERTICAL);
        // Allows the pane to shrink with the window, the jog controls will scroll when they no longer fit
        setMinHeight(0);

        // The divider can only be positioned once the pane is in a scene, and the persistence
        // keeps following the divider afterwards even while the pane is collapsed away.
        sceneProperty().addListener((_, _, newScene) -> {
            if (newScene != null && !dividerPersisted) {
                dividerPersisted = true;
                Platform.runLater(() -> SplitPaneDividerPersistence.install(
                        this, machineStatusPane, Settings.getInstance().windowDividerLeftProperty()));
            }
        });
    }

    @Override
    protected void layoutChildren() {
        distributeHeight();
        super.layoutChildren();
    }

    private void distributeHeight() {
        double dividerHeight = lookupAll(".split-pane-divider").stream()
                .filter(divider -> divider.getParent() == this)
                .mapToDouble(divider -> divider.prefHeight(-1))
                .sum();
        double availableHeight = Math.max(0, getHeight() - snappedTopInset() - snappedBottomInset() - dividerHeight);
        double jogHeight = jogPane.minHeight(-1);

        // The machine status is scaled down first and when that isn't enough the jog controls will scroll
        double statusHeight = Math.clamp(availableHeight - jogHeight, machineStatusPane.getSmallestHeight(), machineStatusPane.getFullSizeHeight());
        updateMinHeight(machineStatusPane, statusHeight);
        updateMinHeight(jogScrollPane, Math.clamp(availableHeight - statusHeight, 0, jogHeight));
    }

    private static void updateMinHeight(Region region, double height) {
        if (region.getMinHeight() != height) {
            region.setMinHeight(height);
        }
    }

    private static ScrollPane createJogScrollPane(JogPane jogPane) {
        ScrollPane scrollPane = new ScrollPane(jogPane);
        scrollPane.setFitToWidth(true);
        scrollPane.setFitToHeight(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.getStyleClass().add("edge-to-edge");
        scrollPane.setStyle("-fx-background-color: transparent; -fx-background: -fx-base;");
        return scrollPane;
    }
}
