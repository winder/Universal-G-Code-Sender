/*
    Copyright 2023-2026 Will Winder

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
package com.willwinder.ugs.platform.surfacescanner.actions;

import com.willwinder.ugs.nbm.visualizer.shared.RenderableUtils;
import com.willwinder.ugs.platform.surfacescanner.renderable.AutoLevelPreview;
import com.willwinder.universalgcodesender.i18n.Localization;
import org.openide.util.ImageUtilities;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.SwingUtilities;
import java.awt.event.ActionEvent;

public class ToggleErrorPlaneAction extends AbstractAction {
    public static final String ICON_BASE_ENABLED = "com/willwinder/ugs/platform/surfacescanner/icons/eye.svg";
    public static final String ICON_BASE_DISABLED = "com/willwinder/ugs/platform/surfacescanner/icons/eyeoff.svg";

    private final AutoLevelPreview preview;

    public ToggleErrorPlaneAction(AutoLevelPreview preview) {
        this.preview = preview;
        preview.addListener(this::updateState);
        updateState();
    }

    private void updateState() {
        SwingUtilities.invokeLater(() -> {
            String title = Localization.getString("autoleveler.panel.error-plane");
            String icon = preview.isErrorPlaneVisible() ? ICON_BASE_ENABLED : ICON_BASE_DISABLED;
            putValue(NAME, title);
            putValue("menuText", title);
            putValue(Action.SHORT_DESCRIPTION, title);
            putValue("iconBase", icon);
            putValue(SMALL_ICON, ImageUtilities.loadImageIcon(icon, false));
            putValue(Action.SELECTED_KEY, preview.isErrorPlaneVisible());
        });
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        SwingUtilities.invokeLater(() -> {
            boolean enabled = !preview.isErrorPlaneVisible();
            preview.setErrorPlaneVisible(enabled);
            // Re-register when enabling so the preview still appears if the
            // Visualizer was closed and reopened while AutoLeveler stayed open.
            if (preview.isEnabled()) {
                RenderableUtils.registerRenderable(preview);
            }
        });
    }
}
