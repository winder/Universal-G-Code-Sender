package com.willwinder.universalgcodesender.fx.component.dro;

import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import java.util.function.Consumer;

public class WorkCoordinatePopup extends DroPopup {
    private final TextField textField;

    public WorkCoordinatePopup(String title, String initialValue, Consumer<String> onSubmit) {
        this(title, new TextField(initialValue), new Button("Set"), onSubmit);
    }

    private WorkCoordinatePopup(String title, TextField textField, Button setButton, Consumer<String> onSubmit) {
        super(title, createContent(textField, setButton));
        this.textField = textField;

        Runnable submit = () -> {
            onSubmit.accept(textField.getText());
            hide();
        };

        setButton.setOnAction(_ -> submit.run());
        textField.setOnAction(_ -> submit.run());
        textField.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                hide();
            }
        });
    }

    private static HBox createContent(TextField textField, Button setButton) {
        textField.getStyleClass().add("dro-popup-field");
        HBox.setHgrow(textField, Priority.ALWAYS);

        setButton.getStyleClass().add("dro-popup-button");
        setButton.setDefaultButton(true);
        setButton.setMaxHeight(Double.MAX_VALUE);

        HBox content = new HBox(8, textField, setButton);
        content.setFillHeight(true);
        return content;
    }

    @Override
    public void showBelow(Region anchor) {
        super.showBelow(anchor);
        textField.requestFocus();
        textField.selectAll();
    }
}
