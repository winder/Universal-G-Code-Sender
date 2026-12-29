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

import com.willwinder.universalgcodesender.fx.helper.SvgLoader;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.paint.Color;

/**
 * A box with a message the user should take note of, such as a setting that is missing or a
 * selection that does not fit, shown with an information icon in front of the text.
 */
public class InfoBox extends HBox {
    private static final int ICON_SIZE = 20;
    private static final double SPACING = 8;

    public InfoBox(String text) {
        super(SPACING);
        getStyleClass().add("info-box");
        setAlignment(Pos.CENTER_LEFT);
        setMaxWidth(Double.MAX_VALUE);

        SvgLoader.loadImageIcon("icons/info.svg", ICON_SIZE, Color.WHITE).ifPresent(icon -> getChildren().add(icon));

        Label label = new Label(text);
        label.setWrapText(true);
        // Without a minimum of its own the label is free to wrap instead of pushing the box wider
        label.setMinWidth(0);
        HBox.setHgrow(label, Priority.ALWAYS);
        getChildren().add(label);
    }

    /**
     * Makes the box clickable, for a message that points to where its cause can be dealt with.
     */
    public void setOnAction(Runnable action) {
        setCursor(Cursor.HAND);
        setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                action.run();
            }
        });
    }
}
