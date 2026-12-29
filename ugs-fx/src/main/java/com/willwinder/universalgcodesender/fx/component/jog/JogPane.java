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
package com.willwinder.universalgcodesender.fx.component.jog;

import com.willwinder.universalgcodesender.services.LookupService;
import com.willwinder.universalgcodesender.i18n.Localization;
import com.willwinder.universalgcodesender.listeners.ControllerState;
import com.willwinder.universalgcodesender.model.Axis;
import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.model.UGSEvent;
import com.willwinder.universalgcodesender.model.events.ControllerStateEvent;
import com.willwinder.universalgcodesender.model.events.ControllerStatusEvent;
import com.willwinder.universalgcodesender.model.events.SettingChangedEvent;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

public class JogPane extends BorderPane {
    private static final int SETTING_FIELD_WIDTH = 120;
    private final DirectionalPadPane directionalPadPane;
    private final BackendAPI backend;

    private static final ObservableList<Integer> FEED_RATES = FXCollections.observableArrayList(10, 20, 50, 100, 200, 500, 1000, 2000, 5000);
    private static final ObservableList<Double> STEP_SIZES = FXCollections.observableArrayList(0.001, 0.01, 0.1, 1d, 10d, 100d);
    private final ComboBox<Integer> feedRate;
    private final ComboBox<Double> stepSizeXY;
    private final ComboBox<Double> stepSizeZ;
    private final ComboBox<Double> stepSizeABC;
    private final HBox stepSizeZRow;
    private final HBox stepSizeABCRow;

    public JogPane() {
        setPadding(new Insets(10, 10, 10, 10));

        backend = LookupService.lookup(BackendAPI.class);
        backend.addUGSEventListener(this::onEvent);

        directionalPadPane = new DirectionalPadPane();
        directionalPadPane.setDisable(!backend.isConnected());
        setCenter(directionalPadPane);

        feedRate = new ComboBox<>(FEED_RATES);
        feedRate.setEditable(true);
        feedRate.setValue((int) Math.round(backend.getSettings().getJogFeedRate()));
        feedRate.valueProperty().addListener((observable, oldValue, newValue) -> backend.getSettings().setJogFeedRate(newValue));
        feedRate.setConverter(new IntegerStringConverter());
        feedRate.setDisable(!backend.isConnected());

        stepSizeXY = new ComboBox<>(STEP_SIZES);
        stepSizeXY.setEditable(true);
        stepSizeXY.setValue(backend.getSettings().getManualModeStepSize());
        stepSizeXY.valueProperty().addListener((observable, oldValue, newValue) -> backend.getSettings().setManualModeStepSize(newValue));
        stepSizeXY.setConverter(new DoubleStringConverter());
        stepSizeXY.setDisable(!backend.isConnected());

        stepSizeZ = new ComboBox<>(STEP_SIZES);
        stepSizeZ.setEditable(true);
        stepSizeZ.setValue(backend.getSettings().getZJogStepSize());
        stepSizeZ.valueProperty().addListener((observable, oldValue, newValue) -> backend.getSettings().setZJogStepSize(newValue));
        stepSizeZ.setConverter(new DoubleStringConverter());
        stepSizeZ.setDisable(!backend.isConnected());

        stepSizeABC = new ComboBox<>(STEP_SIZES);
        stepSizeABC.setEditable(true);
        stepSizeABC.setValue(backend.getSettings().getABCJogStepSize());
        stepSizeABC.valueProperty().addListener((_, _, newValue) -> backend.getSettings().setABCJogStepSize(newValue));
        stepSizeABC.setConverter(new DoubleStringConverter());
        stepSizeABC.setDisable(!backend.isConnected());

        HBox feedRateRow = createSettingRow("platform.plugin.jog.feedRate", feedRate);
        HBox stepSizeXYRow = createSettingRow("platform.plugin.jog.stepSize", stepSizeXY);
        stepSizeZRow = createSettingRow("platform.plugin.jog.stepSizeZ", stepSizeZ);
        stepSizeABCRow = createSettingRow("platform.plugin.jog.stepSizeABC", stepSizeABC);

        VBox settings = new VBox(5, feedRateRow, stepSizeXYRow, stepSizeZRow, stepSizeABCRow);
        settings.setPadding(new Insets(10, 0, 0, 0));
        setBottom(settings);
        updateVisibleAxes(backend.isConnected());

        VerticalPad verticalPadPane = new VerticalPad();
        verticalPadPane.setDisable(!backend.isConnected());
    }

    private static HBox createSettingRow(String labelKey, ComboBox<?> comboBox) {
        Label label = new Label(Localization.getString(labelKey));
        label.setLabelFor(comboBox);
        label.disableProperty().bind(comboBox.disabledProperty());
        label.setMaxWidth(Double.MAX_VALUE);
        label.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(label, Priority.ALWAYS);

        comboBox.setPrefWidth(SETTING_FIELD_WIDTH);
        comboBox.setMinWidth(SETTING_FIELD_WIDTH);

        HBox row = new HBox(10, label, comboBox);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private void onEvent(UGSEvent event) {
        if (event instanceof ControllerStateEvent controllerStateEvent) {
            boolean canJog = !backend.isConnected() || !(controllerStateEvent.getState() == ControllerState.JOG ||
                    controllerStateEvent.getState() == ControllerState.IDLE);
            directionalPadPane.setDisable(canJog);
            feedRate.setDisable(canJog);
            stepSizeXY.setDisable(canJog);
            stepSizeZ.setDisable(canJog);
            stepSizeABC.setDisable(canJog);
            // The backend sends the disconnected event before it has closed the connection
            updateVisibleAxes(backend.isConnected() && controllerStateEvent.getState() != ControllerState.DISCONNECTED);
        } else if (event instanceof ControllerStatusEvent) {
            // The controllers discover their rotation axes from the status reports
            updateVisibleAxes(backend.isConnected());
        } else if (event instanceof SettingChangedEvent) {
            feedRate.setValue((int) Math.round(backend.getSettings().getJogFeedRate()));
            stepSizeXY.setValue(backend.getSettings().getManualModeStepSize());
            stepSizeZ.setValue(backend.getSettings().getZJogStepSize());
            stepSizeABC.setValue(backend.getSettings().getABCJogStepSize());
            updateVisibleAxes(backend.isConnected());
        }
    }

    private void updateVisibleAxes(boolean isConnected) {
        Set<Axis> visibleAxes = Arrays.stream(Axis.values())
                .filter(axis -> backend.getSettings().isAxisEnabled(axis))
                .filter(axis -> axis.isLinear() || (isConnected && backend.getController().getCapabilities().hasAxis(axis)))
                .collect(Collectors.toSet());
        directionalPadPane.setVisibleAxes(visibleAxes);

        boolean showStepSizeZ = visibleAxes.contains(Axis.Z);
        stepSizeZRow.setVisible(showStepSizeZ);
        stepSizeZRow.setManaged(showStepSizeZ);

        boolean showStepSizeABC = visibleAxes.stream().anyMatch(Axis::isRotation);
        stepSizeABCRow.setVisible(showStepSizeABC);
        stepSizeABCRow.setManaged(showStepSizeABC);
    }
}
