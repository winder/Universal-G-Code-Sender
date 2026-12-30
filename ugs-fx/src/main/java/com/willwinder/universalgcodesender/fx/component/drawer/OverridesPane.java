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
package com.willwinder.universalgcodesender.fx.component.drawer;

import com.willwinder.universalgcodesender.IController;
import com.willwinder.universalgcodesender.fx.component.OverrideSlider;
import com.willwinder.universalgcodesender.listeners.ControllerState;
import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.model.UGSEvent;
import com.willwinder.universalgcodesender.model.events.ControllerStateEvent;
import com.willwinder.universalgcodesender.model.events.ControllerStatusEvent;
import com.willwinder.universalgcodesender.services.LookupService;
import javafx.geometry.Orientation;
import javafx.scene.layout.HBox;

/**
 * Shows sliders for adjusting the feed and spindle overrides. It is hidden while connected to a
 * controller that does not support overrides.
 */
public class OverridesPane extends HBox {
    private final BackendAPI backend;

    public OverridesPane() {
        super(8);
        getStyleClass().add("overrides-pane");
        setMinWidth(USE_PREF_SIZE);
        getChildren().addAll(
                OverrideSlider.forFeed(Orientation.VERTICAL),
                OverrideSlider.forSpindle(Orientation.VERTICAL));

        managedProperty().bind(visibleProperty());
        backend = LookupService.lookup(BackendAPI.class);
        backend.addUGSEventListener(this::onEvent);
        setVisible(isSupported(backend));
    }

    private void onEvent(UGSEvent event) {
        // The capabilities may be detected after the state has changed, so follow the status as well
        if (event instanceof ControllerStateEvent || event instanceof ControllerStatusEvent) {
            setVisible(isSupported(backend));
        }
    }

    static boolean isSupported(BackendAPI backend) {
        IController controller = backend.getController();
        ControllerState state = backend.getControllerState();
        if (controller == null || state == ControllerState.DISCONNECTED || state == ControllerState.CONNECTING) {
            return true;
        }

        return controller.getCapabilities().hasOverrides()
                && !controller.getOverrideManager().getSliderTypes().isEmpty();
    }
}
