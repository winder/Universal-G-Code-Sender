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

import com.willwinder.universalgcodesender.firmware.IOverrideManager;
import com.willwinder.universalgcodesender.i18n.Localization;
import com.willwinder.universalgcodesender.listeners.OverrideType;
import com.willwinder.universalgcodesender.model.BackendAPI;
import com.willwinder.universalgcodesender.model.Overrides;
import com.willwinder.universalgcodesender.model.UGSEvent;
import com.willwinder.universalgcodesender.model.events.ControllerStateEvent;
import com.willwinder.universalgcodesender.model.events.ControllerStatusEvent;
import com.willwinder.universalgcodesender.services.LookupService;
import com.willwinder.universalgcodesender.utils.GUIHelpers;
import javafx.event.ActionEvent;

import java.util.function.Consumer;

/**
 * Base class for the actions that adjust the real time overrides of the controller.
 * <p>
 * The class name of an action is the key its shortcut is stored under, and the preferences only
 * accept keys up to 80 characters, so the names of the subclasses need to be kept short.
 */
public abstract class AbstractOverrideAction extends BaseAction {
    private static final String ICON_BASE = "icons/gauge.svg";
    private final BackendAPI backend;
    private final Consumer<IOverrideManager> override;

    protected AbstractOverrideAction(Consumer<IOverrideManager> override, String title, String label) {
        this(LookupService.lookup(BackendAPI.class), override, title, label);
    }

    AbstractOverrideAction(BackendAPI backend, Consumer<IOverrideManager> override, String title, String label) {
        super(label, title, Localization.getString("actions.category.machine"), ICON_BASE);
        this.override = override;
        this.backend = backend;
        backend.addUGSEventListener(this::onEvent);
        enabledProperty().set(canOverride());
    }

    private void onEvent(UGSEvent event) {
        // The capabilities may be detected after the state has changed, so follow the status as well
        if (event instanceof ControllerStateEvent || event instanceof ControllerStatusEvent) {
            enabledProperty().set(canOverride());
        }
    }

    private boolean canOverride() {
        return backend.isConnected() && backend.getController().getOverrideManager().isAvailable();
    }

    @Override
    public void handleAction(ActionEvent event) {
        if (!canOverride()) {
            return;
        }

        try {
            override.accept(backend.getController().getOverrideManager());
        } catch (Exception ex) {
            GUIHelpers.displayErrorDialog(ex.getLocalizedMessage());
        }
    }

    // The override manager keeps stepping towards its target until the controller has reached it, so
    // the target is moved instead of sending single commands that would be undone while it is settling
    protected static void adjustSlider(IOverrideManager manager, OverrideType type, int percent) {
        manager.setSliderTarget(type, manager.getSliderTargetValue(type) + percent);
    }

    protected static void resetSlider(IOverrideManager manager, OverrideType type, Overrides resetCommand) {
        manager.setSliderTarget(type, manager.getSliderDefault(type));
        // Restores the value at once instead of stepping there
        manager.sendOverrideCommand(resetCommand);
    }
}
