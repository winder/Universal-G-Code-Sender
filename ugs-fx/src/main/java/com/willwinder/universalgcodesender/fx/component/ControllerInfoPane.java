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

import com.willwinder.universalgcodesender.Capabilities;
import com.willwinder.universalgcodesender.CapabilitiesConstants;
import com.willwinder.universalgcodesender.IController;
import com.willwinder.universalgcodesender.fx.helper.Colors;
import com.willwinder.universalgcodesender.fx.helper.SvgLoader;
import com.willwinder.universalgcodesender.i18n.Localization;
import com.willwinder.universalgcodesender.listeners.ControllerState;
import com.willwinder.universalgcodesender.listeners.UGSEventListener;
import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.model.UGSEvent;
import com.willwinder.universalgcodesender.model.events.ControllerStateEvent;
import com.willwinder.universalgcodesender.model.events.ControllerStatusEvent;
import com.willwinder.universalgcodesender.services.LookupService;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.apache.commons.lang3.StringUtils;

import java.util.Arrays;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Shows the firmware version of the connected controller and which capabilities it supports
 */
public class ControllerInfoPane extends StackPane {
    private static final int COLUMNS = 3;
    private static final int ICON_SIZE = 16;
    private static final double UNSUPPORTED_OPACITY = 0.5;

    private final BackendAPI backend = LookupService.lookup(BackendAPI.class);
    private final UGSEventListener listener = this::onEvent;
    private final Label notConnectedLabel = new Label(Localization.getString("about.controller.notConnected"));
    private final Label versionLabel = new Label();
    private final GridPane capabilitiesGrid = createCapabilitiesGrid();
    private final VBox content;
    private final ReadOnlyBooleanWrapper connected = new ReadOnlyBooleanWrapper(false);
    private Map<String, Boolean> shownCapabilities = Map.of();

    public ControllerInfoPane() {
        setPadding(new Insets(20));
        notConnectedLabel.setWrapText(true);

        ScrollPane scrollPane = new ScrollPane(capabilitiesGrid);
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background-color: transparent; -fx-padding: 0;");
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        content = new VBox(6,
                createHeading("about.firmwareVersion"), versionLabel,
                createHeading("about.capabilities"), scrollPane);
        VBox.setMargin(versionLabel, new Insets(0, 0, 10, 0));
        content.visibleProperty().bind(connected);
        notConnectedLabel.visibleProperty().bind(connected.not());
        getChildren().addAll(notConnectedLabel, content);
        update();
    }

    private static Label createHeading(String titleKey) {
        Label label = new Label(Localization.getString(titleKey));
        label.setStyle("-fx-font-weight: bold;");
        return label;
    }

    private static GridPane createCapabilitiesGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(6);
        for (int i = 0; i < COLUMNS; i++) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(100.0 / COLUMNS);
            grid.getColumnConstraints().add(column);
        }
        return grid;
    }

    /**
     * Starts following the connected controller, until {@link #stopListening()} is called
     */
    public void startListening() {
        backend.addUGSEventListener(listener);
        update();
    }

    public void stopListening() {
        backend.removeUGSEventListener(listener);
    }

    public ReadOnlyBooleanProperty connectedProperty() {
        return connected.getReadOnlyProperty();
    }

    /**
     * Returns the shown information as text, with the capabilities as a list of check boxes
     */
    public String getText() {
        return Localization.getString("about.firmwareVersion") + ": " + versionLabel.getText() + "\n"
                + Localization.getString("about.capabilities") + ":\n"
                + toCheckList(shownCapabilities);
    }

    static String toCheckList(Map<String, Boolean> capabilities) {
        return capabilities.entrySet().stream()
                .map(capability -> (capability.getValue() ? "[x] " : "[ ] ") + toReadableName(capability.getKey()))
                .collect(Collectors.joining("\n"));
    }

    private void onEvent(UGSEvent event) {
        // The capabilities may be detected after the state has changed, so follow the status as well
        if (event instanceof ControllerStateEvent || event instanceof ControllerStatusEvent) {
            update();
        }
    }

    private void update() {
        // The version is not known until the connection has been established
        connected.set(backend.isConnected() && backend.getControllerState() != ControllerState.CONNECTING);
        if (!connected.get()) {
            return;
        }

        IController controller = backend.getController();
        versionLabel.setText(controller.getFirmwareVersion());
        showCapabilities(findCapabilities(controller.getCapabilities()));
    }

    private void showCapabilities(SortedMap<String, Boolean> capabilities) {
        if (capabilities.equals(shownCapabilities)) {
            return;
        }

        shownCapabilities = capabilities;
        capabilitiesGrid.getChildren().clear();
        int rows = Math.ceilDiv(capabilities.size(), COLUMNS);
        int index = 0;
        for (Map.Entry<String, Boolean> capability : capabilities.entrySet()) {
            Label label = createCapabilityLabel(capability.getKey(), capability.getValue());
            capabilitiesGrid.add(label, index / rows, index % rows);
            index++;
        }
    }

    private static Label createCapabilityLabel(String capability, boolean supported) {
        StackPane icon = new StackPane();
        icon.setMinSize(ICON_SIZE, ICON_SIZE);
        if (supported) {
            SvgLoader.loadImageIcon("icons/check.svg", ICON_SIZE, Colors.GREEN).map(Node.class::cast).ifPresent(icon.getChildren()::add);
        }

        Label label = new Label(toReadableName(capability), icon);
        label.setOpacity(supported ? 1 : UNSUPPORTED_OPACITY);
        return label;
    }

    /**
     * Finds all generic capabilities and those that are specific for the controller, mapped to
     * whether the controller supports them.
     */
    static SortedMap<String, Boolean> findCapabilities(Capabilities supported) {
        SortedMap<String, Boolean> result = new TreeMap<>();
        CapabilitiesConstants.getAll().forEach(capability -> result.put(capability, false));
        supported.getAll().forEach(capability -> result.put(capability, true));
        return result;
    }

    static String toReadableName(String capability) {
        String name = Arrays.stream(capability.split("_"))
                .map(word -> isAxisLetter(word) ? word : word.toLowerCase())
                .collect(Collectors.joining(" "));
        return StringUtils.capitalize(name);
    }

    private static boolean isAxisLetter(String word) {
        return word.length() == 1;
    }
}
