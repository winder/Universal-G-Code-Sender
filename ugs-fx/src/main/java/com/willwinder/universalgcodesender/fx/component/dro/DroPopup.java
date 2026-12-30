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
package com.willwinder.universalgcodesender.fx.component.dro;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

import java.util.Objects;

/**
 * A titled bubble that points at the DRO panel it was opened from
 */
public class DroPopup extends Popup {
    private final VBox root;

    public DroPopup(String title, Node content) {
        root = new VBox(0);
        root.getStyleClass().add("dro-popup-root");
        addStylesheet("/styles/dro-popup.css");

        Region arrow = new Region();
        arrow.getStyleClass().add("dro-popup-arrow");

        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("dro-popup-title");

        VBox bubble = new VBox(8, titleLabel, content);
        bubble.getStyleClass().add("dro-popup");
        root.getChildren().addAll(arrow, bubble);

        getContent().add(root);
        setAutoHide(true);
        setAutoFix(true);
        setHideOnEscape(true);
    }

    protected final void addStylesheet(String path) {
        root.getStylesheets().add(Objects.requireNonNull(getClass().getResource(path)).toExternalForm());
    }

    public void showBelow(Region anchor) {
        Bounds bounds = anchor.localToScreen(anchor.getBoundsInLocal());
        if (bounds != null) {
            show(anchor.getScene().getWindow(), bounds.getMinX(), bounds.getMaxY());
        }
    }
}
