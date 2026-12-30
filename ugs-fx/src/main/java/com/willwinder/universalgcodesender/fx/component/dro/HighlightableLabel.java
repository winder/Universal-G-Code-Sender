package com.willwinder.universalgcodesender.fx.component.dro;

import javafx.animation.PauseTransition;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.apache.commons.lang3.StringUtils;


public class HighlightableLabel extends HBox {
    private static final PseudoClass DIMMED = PseudoClass.getPseudoClass("dimmed");
    private static final PseudoClass OVERRIDDEN = PseudoClass.getPseudoClass("overridden");
    private static final int NORMAL_PERCENT = 100;
    private static final Duration HIGHLIGHT_TIME = Duration.millis(500);
    private final Label label;
    private final PauseTransition highlightTimer;
    private final Label overridePercent = new Label();
    private boolean clickable = false;

    public HighlightableLabel(String text, Node icon) {
        getStyleClass().add("highlightable-label");

        setAlignment(Pos.CENTER_LEFT);
        setSpacing(10);
        setMaxWidth(Double.MAX_VALUE);

        managedProperty().bind(visibleProperty());

        label = new Label(text);
        HBox.setHgrow(label, Priority.ALWAYS);

        overridePercent.getStyleClass().add("override-percent");
        overridePercent.setMinWidth(USE_PREF_SIZE);
        overridePercent.setVisible(false);
        overridePercent.managedProperty().bind(overridePercent.visibleProperty());

        VBox iconBox = new VBox(icon, overridePercent);
        iconBox.setAlignment(Pos.CENTER);
        getChildren().add(iconBox);
        getChildren().add(label);

        highlightTimer = new PauseTransition(HIGHLIGHT_TIME);
        highlightTimer.setOnFinished(e -> getStyleClass().removeAll("highlight"));
        label.textProperty().addListener((observable, oldValue, newValue) -> {
            if (!StringUtils.equals(oldValue, newValue)) {
                flashHighlight();
            }
        });
    }


    private void flashHighlight() {
        getStyleClass().add("highlight");
        highlightTimer.playFromStart();
    }

    /**
     * Shows the percentage below the icon when it differs from the normal speed
     */
    public void setOverridePercent(int percent) {
        boolean overridden = percent != NORMAL_PERCENT;
        overridePercent.setText(percent + "%");
        overridePercent.setVisible(overridden);
        pseudoClassStateChanged(OVERRIDDEN, overridden);
    }

    public ReadOnlyBooleanProperty overriddenProperty() {
        return overridePercent.visibleProperty();
    }

    /**
     * Makes the panel react to clicks while it is clickable, see {@link #setClickable(boolean)}
     */
    public void setOnClicked(Runnable onClicked) {
        setOnMouseClicked(_ -> {
            if (clickable) {
                onClicked.run();
            }
        });
    }

    /**
     * Gives the panel the look of a disabled one while it can still be clicked
     */
    public void setDimmed(boolean dimmed) {
        pseudoClassStateChanged(DIMMED, dimmed);
    }

    public void setClickable(boolean clickable) {
        this.clickable = clickable;
        setCursor(clickable ? Cursor.HAND : null);
    }

    public void setText(String text) {
        label.setText(text);
    }
}
