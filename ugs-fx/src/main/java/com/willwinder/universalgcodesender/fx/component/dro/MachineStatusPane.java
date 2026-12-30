package com.willwinder.universalgcodesender.fx.component.dro;

import com.willwinder.universalgcodesender.fx.settings.Settings;
import com.willwinder.universalgcodesender.CapabilitiesConstants;
import com.willwinder.universalgcodesender.model.Unit;
import com.willwinder.universalgcodesender.model.UnitUtils;
import com.willwinder.universalgcodesender.model.UnitValue;
import com.willwinder.universalgcodesender.model.events.SettingChangedEvent;
import com.willwinder.universalgcodesender.services.LookupService;
import com.willwinder.universalgcodesender.fx.component.OverrideSlider;
import com.willwinder.universalgcodesender.i18n.Localization;
import com.willwinder.universalgcodesender.listeners.ControllerState;
import com.willwinder.universalgcodesender.listeners.OverridePercents;
import com.willwinder.universalgcodesender.model.Axis;
import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.model.Position;
import com.willwinder.universalgcodesender.model.UGSEvent;
import com.willwinder.universalgcodesender.model.events.ControllerStatusEvent;
import com.willwinder.universalgcodesender.utils.GUIHelpers;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.text.Font;

import java.util.EnumMap;
import java.util.List;
import java.text.DecimalFormat;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class MachineStatusPane extends GridPane {

    private static final int AXIS_START_ROW = 1;
    private static final int ICON_SIZE = 24;
    private static final int SPACING = 10;
    private static final double MIN_SCALE = 0.6;

    private final BackendAPI backend;
    private final StateLabel state;
    private final Map<Axis, AxisRow> axisLabels = new EnumMap<>(Axis.class);
    private final HighlightableLabel feedRate;
    private final HighlightableLabel spindleSpeed;
    private final Icon feedRateIcon = new Icon("icons/gauge.svg", ICON_SIZE);
    private final Icon spindleSpeedIcon = new Icon("icons/tool.svg", ICON_SIZE);
    private double scale = 1;
    private double fullSizeHeight;
    private double smallestHeight;
    private boolean heightsMeasured;
    private final DecimalFormat decimalFormatter = new DecimalFormat("0.000");

    public MachineStatusPane() {
        int row = 0;
        getStylesheets().add(Objects.requireNonNull(getClass().getResource("/styles/dro.css")).toExternalForm());
        backend = LookupService.lookup(BackendAPI.class);
        backend.addUGSEventListener(this::onUGSEvent);
        setMaxWidth(Double.MAX_VALUE);

        setColumnConstraints();

        setPadding(new Insets(SPACING));
        state = new StateLabel();
        add(state, row++, 0, 2, 1);

        feedRate = new HighlightableLabel("0", feedRateIcon);
        spindleSpeed = new HighlightableLabel("0", spindleSpeedIcon);
        OverridePopup feedPopup = new OverridePopup(Localization.getString("overrides.feed"), OverrideSlider.forFeed(Orientation.HORIZONTAL));
        feedRate.setOnClicked(() -> feedPopup.showBelow(feedRate));
        OverridePopup spindlePopup = new OverridePopup(Localization.getString("overrides.spindle"), OverrideSlider.forSpindle(Orientation.HORIZONTAL));
        spindleSpeed.setOnClicked(() -> spindlePopup.showBelow(spindleSpeed));
        add(feedRate, 0, row);
        add(spindleSpeed, 1, row);

        Settings.getInstance().showMachinePositionProperty().addListener((_, _, _) -> invalidateHeights());
        feedRate.visibleProperty().addListener((_, _, _) -> invalidateHeights());
        spindleSpeed.visibleProperty().addListener((_, _, _) -> invalidateHeights());
        feedRate.overriddenProperty().addListener((_, _, _) -> invalidateHeights());
        spindleSpeed.overriddenProperty().addListener((_, _, _) -> invalidateHeights());

        updateState();
    }

    /**
     * Returns the height needed to show everything without scaling it down
     */
    public double getFullSizeHeight() {
        measureHeights();
        return fullSizeHeight;
    }

    /**
     * Returns the height needed when everything is scaled down as far as it can be while still being readable
     */
    public double getSmallestHeight() {
        measureHeights();
        return smallestHeight;
    }

    @Override
    protected void layoutChildren() {
        measureHeights();
        double sizeRatio = Math.clamp((getHeight() - smallestHeight) / (fullSizeHeight - smallestHeight), 0, 1);
        setScale(Math.floor(100 * (MIN_SCALE + sizeRatio * (1 - MIN_SCALE))) / 100);
        super.layoutChildren();
    }

    private void measureHeights() {
        if (heightsMeasured) {
            return;
        }

        double currentScale = scale;
        setScale(MIN_SCALE);
        applyCss();
        smallestHeight = computeMinHeight(-1);
        setScale(1);
        applyCss();
        fullSizeHeight = computePrefHeight(-1);
        setScale(currentScale);
        heightsMeasured = true;
    }

    private void invalidateHeights() {
        heightsMeasured = false;
        requestLayout();
    }

    private void setScale(double newScale) {
        if (scale == newScale) {
            return;
        }

        scale = newScale;
        // The style sheet uses sizes relative to this font size
        setStyle("-fx-font-size: " + Font.getDefault().getSize() * scale + "px");
        double verticalSpacing = Math.floor(SPACING * scale);
        setPadding(new Insets(verticalSpacing, SPACING, verticalSpacing, SPACING));
        setVgap(verticalSpacing);
        feedRateIcon.setTargetSize(ICON_SIZE * scale);
        spindleSpeedIcon.setTargetSize(ICON_SIZE * scale);
        applyCss();
    }

    private void setColumnConstraints() {
        ColumnConstraints c0 = new ColumnConstraints();
        c0.setHgrow(Priority.ALWAYS);
        c0.setFillWidth(true);
        c0.setPercentWidth(50);

        ColumnConstraints c1 = new ColumnConstraints();
        c1.setHgrow(Priority.ALWAYS);
        c1.setFillWidth(true);
        c1.setPercentWidth(50);
        getColumnConstraints().setAll(c0, c1);

        setHgap(SPACING);
        setVgap(SPACING);
    }

    private void onUGSEvent(UGSEvent event) {
        if (event instanceof ControllerStatusEvent || event instanceof SettingChangedEvent) {
            updateState();
        }
    }

    private boolean containsAxis(Position position, Axis axis) {
        if (position == null) {
            return false;
        }

        double value = position.get(axis);
        return Double.isFinite(value);
    }

    private boolean shouldShowAxis(Axis axis, Position workPosition, Position machinePosition) {
        return backend.getSettings().isAxisEnabled(axis) &&
                (containsAxis(workPosition, axis) || containsAxis(machinePosition, axis));
    }

    private void syncAxisRows(Position workPosition, Position machinePosition) {
        for (Axis axis : Axis.values()) {
            boolean shouldShow = shouldShowAxis(axis, workPosition, machinePosition);
            AxisRow axisRow = axisLabels.get(axis);

            if (shouldShow && axisRow == null) {
                axisRow = new AxisRow(axis, this::showWorkCoordinatePopup);
                axisLabels.put(axis, axisRow);
                add(axisRow, 0, AXIS_START_ROW, 2, 1);
                invalidateHeights();
            } else if (!shouldShow && axisRow != null) {
                getChildren().remove(axisRow);
                axisLabels.remove(axis);
                invalidateHeights();
            }
        }

        int row = AXIS_START_ROW;
        for (Axis axis : Axis.values()) {
            AxisRow axisRow = axisLabels.get(axis);
            if (axisRow != null) {
                GridPane.setRowIndex(axisRow, row++);
            }
        }

        GridPane.setRowIndex(feedRate, row);
        GridPane.setRowIndex(spindleSpeed, row);
    }

    private void showWorkCoordinatePopup(AxisRow axisRow) {
        if (!backend.isConnected() || backend.getControllerState() != ControllerState.IDLE) {
            return;
        }

        Axis axis = axisRow.getAxis();
        UnitUtils.Units preferredUnits = backend.getSettings().getPreferredUnits();
        String currentValue = decimalFormatter.format(backend.getWorkPosition().getPositionIn(preferredUnits).get(axis));

        WorkCoordinatePopup popup = new WorkCoordinatePopup(
                "Set " + axis + " work position",
                currentValue,
                value -> {
                    try {
                        backend.setWorkPositionUsingExpression(axis, value);
                    } catch (Exception ex) {
                        GUIHelpers.displayErrorDialog(ex.getLocalizedMessage());
                    }
                });

        popup.showBelow(axisRow.getWorkCoordinateLabel());
    }

    private void updateState() {
        UnitUtils.Units preferredUnits = backend.getSettings().getPreferredUnits();
        Position workPosition = backend.getWorkPosition().getPositionIn(backend.getSettings().getPreferredUnits());
        Position machinePosition = backend.getMachinePosition().getPositionIn(backend.getSettings().getPreferredUnits());
        ControllerState controllerState = backend.getControllerState();

        state.setState(controllerState);

        Platform.runLater(() -> {
            syncAxisRows(workPosition, machinePosition);
            UnitValue feedSpeedWithUnit = new UnitValue(Unit.MM_PER_MINUTE, Optional.ofNullable(backend.getController()).map(c -> c.getControllerStatus().getFeedSpeed()).orElse(0.0));

            axisLabels.values().forEach(label -> {
                label.updatePosition(controllerState, workPosition, machinePosition);
                label.setDisable(controllerState != ControllerState.IDLE);
            });

            OverridePercents overrides = Optional.ofNullable(backend.getController())
                    .map(c -> c.getControllerStatus().getOverrides())
                    .orElse(OverridePercents.EMTPY_OVERRIDE_PERCENTS);
            feedRate.setOverridePercent(overrides.feed());
            spindleSpeed.setOverridePercent(overrides.spindle());

            if (backend.getController() == null) return;
            feedRate.setVisible(backend.getController().getCapabilities().hasCapability(CapabilitiesConstants.REPORT_FEED_RATE));
            feedRate.setText(String.format("%d", Math.round(feedSpeedWithUnit.convertTo(preferredUnits == UnitUtils.Units.MM ? Unit.MM_PER_MINUTE : Unit.INCHES_PER_MINUTE).doubleValue())));
            spindleSpeed.setVisible(backend.getController().getCapabilities().hasCapability(CapabilitiesConstants.REPORT_SPINDLE_SPEED));
            spindleSpeed.setText(String.format("%d", Math.round(backend.getController().getControllerStatus().getSpindleSpeed())));
        });

        // The overrides can also be adjusted while a program is running
        boolean canOverride = backend.isConnected() && backend.getController().getOverrideManager().isAvailable();
        for (HighlightableLabel label : List.of(feedRate, spindleSpeed)) {
            label.setClickable(canOverride);
            label.setDimmed(controllerState != ControllerState.IDLE);
            label.setDisable(!canOverride && controllerState != ControllerState.IDLE);
        }
    }
}
