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

import com.willwinder.universalgcodesender.firmware.IOverrideManager;
import com.willwinder.universalgcodesender.fx.actions.Action;
import com.willwinder.universalgcodesender.fx.actions.OverrideFeedResetAction;
import com.willwinder.universalgcodesender.fx.actions.OverrideSpindleResetAction;
import com.willwinder.universalgcodesender.fx.control.ActionButton;
import com.willwinder.universalgcodesender.fx.service.ActionRegistry;
import com.willwinder.universalgcodesender.listeners.ControllerStatus;
import com.willwinder.universalgcodesender.listeners.OverridePercents;
import com.willwinder.universalgcodesender.listeners.OverrideType;
import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.model.UGSEvent;
import com.willwinder.universalgcodesender.model.events.ControllerStateEvent;
import com.willwinder.universalgcodesender.model.events.ControllerStatusEvent;
import com.willwinder.universalgcodesender.services.LookupService;
import javafx.css.PseudoClass;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.Objects;
import java.util.function.ToIntFunction;

/**
 * A slider for one of the overrides. The thumb shows the value that is asked for while the
 * label shows the value reported by the controller, which may take a moment to catch up.
 */
public class OverrideSlider extends VBox {
    private static final PseudoClass OVERRIDDEN = PseudoClass.getPseudoClass("overridden");
    private static final int NORMAL_PERCENT = 100;
    private static final int MAX_PERCENT = 200;
    private static final int STEP_PERCENT = 5;
    private static final String UNKNOWN_VALUE = "-";

    private final BackendAPI backend;
    private final OverrideType type;
    private final ToIntFunction<OverridePercents> reportedPercent;
    private final Label valueLabel = new Label(UNKNOWN_VALUE);
    private final Slider slider;
    private boolean synchronizing = false;

    /**
     * Creates a slider for the feed override. The vertical slider is narrow and has the name of the
     * override on top, the horizontal is wide and leaves the naming to its surroundings.
     */
    public static OverrideSlider forFeed(Orientation orientation) {
        return new OverrideSlider(OverrideType.FEED_SPEED, OverridePercents::feed, OverrideFeedResetAction.class, orientation);
    }

    /**
     * Creates a slider for the spindle override, see {@link #forFeed(Orientation)}
     */
    public static OverrideSlider forSpindle(Orientation orientation) {
        return new OverrideSlider(OverrideType.SPINDLE_SPEED, OverridePercents::spindle, OverrideSpindleResetAction.class, orientation);
    }

    private OverrideSlider(OverrideType type, ToIntFunction<OverridePercents> reportedPercent,
                           Class<? extends Action> resetAction, Orientation orientation) {
        super(4);
        this.type = type;
        this.reportedPercent = reportedPercent;
        getStylesheets().add(Objects.requireNonNull(getClass().getResource("/styles/override-slider.css")).toExternalForm());
        getStyleClass().add("override-slider");
        setAlignment(Pos.TOP_CENTER);
        valueLabel.getStyleClass().add("override-value");

        slider = createSlider(orientation);
        ActionButton resetButton = createResetButton(ActionRegistry.getInstance()
                .getAction(resetAction.getCanonicalName())
                .orElseThrow());
        if (orientation == Orientation.VERTICAL) {
            layoutVertically(resetButton);
        } else {
            layoutHorizontally(resetButton);
        }

        backend = LookupService.lookup(BackendAPI.class);
        backend.addUGSEventListener(this::onEvent);
        update();
    }

    private void layoutVertically(ActionButton resetButton) {
        getStyleClass().add("vertical");
        slider.setMinHeight(0);
        slider.setPrefHeight(0);
        VBox.setVgrow(slider, Priority.ALWAYS);
        getChildren().addAll(new Label(type.getLabel()), valueLabel, slider, resetButton);
    }

    private void layoutHorizontally(ActionButton resetButton) {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox valueRow = new HBox(valueLabel, spacer, resetButton);
        valueRow.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(slider, valueRow);
    }

    private Slider createSlider(Orientation orientation) {
        Slider result = new Slider(0, MAX_PERCENT, NORMAL_PERCENT);
        result.setOrientation(orientation);
        result.setMajorTickUnit(NORMAL_PERCENT);
        result.setMinorTickCount(0);
        result.setShowTickMarks(true);

        // The arrow keys may be mapped to jogging and must not adjust the override as well
        result.setFocusTraversable(false);
        result.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode().isNavigationKey()) {
                event.consume();
            }
        });

        result.valueProperty().addListener((_, _, value) -> onSliderMoved(value.doubleValue()));
        result.setOnMouseReleased(_ -> update());
        return result;
    }

    private static ActionButton createResetButton(Action action) {
        ActionButton button = new ActionButton(action, 14, false);
        button.getStyleClass().add("override-reset-button");
        button.setContentDisplay(ContentDisplay.TEXT_ONLY);
        button.setText(action.getLabel());
        return button;
    }

    private void onSliderMoved(double value) {
        if (synchronizing || !canOverride()) {
            return;
        }

        IOverrideManager manager = backend.getController().getOverrideManager();
        int percent = roundToStep(value);
        if (percent != manager.getSliderTargetValue(type)) {
            manager.setSliderTarget(type, percent);
        }
    }

    static int roundToStep(double percent) {
        return (int) Math.round(percent / STEP_PERCENT) * STEP_PERCENT;
    }

    private void onEvent(UGSEvent event) {
        if (event instanceof ControllerStateEvent || event instanceof ControllerStatusEvent) {
            update();
        }
    }

    private void update() {
        boolean available = canOverride();
        slider.setDisable(!available);
        showReportedPercent();
        if (!slider.isValueChanging()) {
            moveThumb(available ? backend.getController().getOverrideManager().getSliderTargetValue(type) : NORMAL_PERCENT);
        }
    }

    private void moveThumb(int percent) {
        synchronizing = true;
        slider.setValue(percent);
        synchronizing = false;
    }

    private void showReportedPercent() {
        ControllerStatus status = backend.isConnected() ? backend.getController().getControllerStatus() : null;
        if (status == null || status.getOverrides() == null) {
            valueLabel.setText(UNKNOWN_VALUE);
            valueLabel.pseudoClassStateChanged(OVERRIDDEN, false);
            return;
        }

        int percent = reportedPercent.applyAsInt(status.getOverrides());
        valueLabel.setText(percent + "%");
        valueLabel.pseudoClassStateChanged(OVERRIDDEN, percent != NORMAL_PERCENT);
    }

    private boolean canOverride() {
        return backend.isConnected() && backend.getController().getOverrideManager().isAvailable();
    }
}
