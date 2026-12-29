package com.willwinder.universalgcodesender.fx.component.jog;

import com.willwinder.universalgcodesender.model.Axis;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class DirectionalPadPane extends GridPane {

    private static final int XY_COLUMN_COUNT = 3;
    private static final int MIN_COLUMN_COUNT = 4;
    private static final int XY_GAP = 30;
    private static final int XY_COMPACT_GAP = 12;
    private static final int AXIS_GAP = 4;
    private static final int MIN_WIDTH_FOR_ICON_AND_LABEL = 60;

    List<JogButton> buttons = new ArrayList<>();
    private final Map<Axis, List<JogButton>> axisColumns = new EnumMap<>(Axis.class);
    private final IntegerProperty visibleAxisColumns = new SimpleIntegerProperty();
    private final DoubleBinding columnWidth = Bindings.createDoubleBinding(this::calculateColumnWidth, widthProperty(), visibleAxisColumns);

    public DirectionalPadPane() {
        setAlignment(Pos.CENTER);
        setHgap(0);
        setVgap(0);


        JogButton yPosButton = new JogButton(JogButtonEnum.BUTTON_YPOS);
        yPosButton.setStyle("-fx-border-width: 1 1 0 1; -fx-border-radius: 8 8 0 0");
        buttons.add(yPosButton);

        JogButton xNegButton = new JogButton(JogButtonEnum.BUTTON_XNEG);
        xNegButton.setStyle("-fx-border-width: 1 0 1 1; -fx-border-radius: 8 0 0 8");
        buttons.add(xNegButton);

        JogButton xPosButton = new JogButton(JogButtonEnum.BUTTON_XPOS);
        xPosButton.setStyle("-fx-border-width: 1 1 1 0; -fx-border-radius: 0 8 8 0");
        buttons.add(xPosButton);

        JogButton yNegButton = new JogButton(JogButtonEnum.BUTTON_YNEG);
        yNegButton.setStyle("-fx-border-width: 0 1 1 1; -fx-border-radius: 0 0 8 8");
        buttons.add(yNegButton);

        JogButton diagXnegYposButton = new JogButton(JogButtonEnum.BUTTON_DIAG_XNEG_YPOS);
        diagXnegYposButton.setStyle("-fx-border-radius: 50%; -fx-background-radius: 50%;");
        buttons.add(diagXnegYposButton);

        JogButton diagXnegYnegButton = new JogButton(JogButtonEnum.BUTTON_DIAG_XNEG_YNEG);
        diagXnegYnegButton.setStyle("-fx-border-radius: 50%; -fx-background-radius: 50%;");
        buttons.add(diagXnegYnegButton);

        JogButton diagXposYposButton = new JogButton(JogButtonEnum.BUTTON_DIAG_XPOS_YPOS);
        diagXposYposButton.setStyle("-fx-border-radius: 50%; -fx-background-radius: 50%;");
        buttons.add(diagXposYposButton);

        JogButton diagXposYnegButton = new JogButton(JogButtonEnum.BUTTON_DIAG_XPOS_YNEG);
        diagXposYnegButton.setStyle("-fx-border-radius: 50%; -fx-background-radius: 50%;");
        buttons.add(diagXposYnegButton);

        JogButton cancel = new JogButton(JogButtonEnum.BUTTON_CANCEL);
        cancel.setStyle("-fx-border-color: transparent");
        buttons.add(cancel);

        bindButtonSize(yPosButton);
        bindButtonSize(yNegButton);
        bindButtonSize(xNegButton);
        bindButtonSize(xPosButton);
        hideLabelWhenNarrow(xNegButton);
        hideLabelWhenNarrow(xPosButton);
        bindButtonSize(cancel);

        bindDiagonalButtonSize(diagXnegYposButton);
        bindDiagonalButtonSize(diagXnegYnegButton);
        bindDiagonalButtonSize(diagXposYposButton);
        bindDiagonalButtonSize(diagXposYnegButton);

        add(yPosButton, 1, 0);
        add(xNegButton, 0, 1);
        add(cancel, 1, 1);
        add(xPosButton, 2, 1);
        add(yNegButton, 1, 2);

        add(diagXnegYposButton, 0, 0);
        GridPane.setValignment(diagXnegYposButton, VPos.CENTER);
        GridPane.setHalignment(diagXnegYposButton, HPos.CENTER);

        add(diagXnegYnegButton, 0, 2);
        GridPane.setValignment(diagXnegYnegButton, VPos.CENTER);
        GridPane.setHalignment(diagXnegYnegButton, HPos.CENTER);

        add(diagXposYposButton, 2, 0);
        GridPane.setValignment(diagXposYposButton, VPos.CENTER);
        GridPane.setHalignment(diagXposYposButton, HPos.CENTER);

        add(diagXposYnegButton, 2, 2);
        GridPane.setValignment(diagXposYnegButton, VPos.CENTER);
        GridPane.setHalignment(diagXposYnegButton, HPos.CENTER);

        addAxisColumn(Axis.Z, JogButtonEnum.BUTTON_ZPOS, JogButtonEnum.BUTTON_ZNEG);
        addAxisColumn(Axis.A, JogButtonEnum.BUTTON_APOS, JogButtonEnum.BUTTON_ANEG);
        addAxisColumn(Axis.B, JogButtonEnum.BUTTON_BPOS, JogButtonEnum.BUTTON_BNEG);
        addAxisColumn(Axis.C, JogButtonEnum.BUTTON_CPOS, JogButtonEnum.BUTTON_CNEG);
        setVisibleAxes(Set.of(Axis.Z));
    }

    /**
     * Shows the jog buttons for the given axes next to the XY pad and hides the others. The remaining
     * buttons are resized to make room for them. The XY pad itself is always shown.
     *
     * @param axes the axes to show buttons for
     */
    public void setVisibleAxes(Set<Axis> axes) {
        int visibleColumns = 0;
        int xyGap = axes.stream().anyMatch(Axis::isRotation) ? XY_COMPACT_GAP : XY_GAP;
        for (Map.Entry<Axis, List<JogButton>> column : axisColumns.entrySet()) {
            boolean visible = axes.contains(column.getKey());
            Insets margin = new Insets(0, 0, 0, visibleColumns == 0 ? xyGap : AXIS_GAP);
            column.getValue().forEach(button -> {
                button.setVisible(visible);
                button.setManaged(visible);
                GridPane.setMargin(button, margin);
            });
            if (visible) {
                visibleColumns++;
            }
        }
        visibleAxisColumns.set(visibleColumns);
    }

    private double calculateColumnWidth() {
        int axisColumnCount = visibleAxisColumns.get();
        int columnCount = Math.max(MIN_COLUMN_COUNT, XY_COLUMN_COUNT + axisColumnCount);
        if (columnCount == MIN_COLUMN_COUNT) {
            return getWidth() / MIN_COLUMN_COUNT;
        }

        double gaps = XY_COMPACT_GAP + (axisColumnCount - 1.0) * AXIS_GAP;
        return Math.max(0, getWidth() - gaps) / columnCount;
    }

    private void hideLabelWhenNarrow(JogButton button) {
        button.contentDisplayProperty().bind(Bindings.when(columnWidth.lessThan(MIN_WIDTH_FOR_ICON_AND_LABEL))
                .then(ContentDisplay.GRAPHIC_ONLY)
                .otherwise(button.getButton().getContentDisplay()));
    }

    private void addAxisColumn(Axis axis, JogButtonEnum positive, JogButtonEnum negative) {
        int column = XY_COLUMN_COUNT + axisColumns.size();
        JogButton positiveButton = createAxisButton(positive);
        JogButton negativeButton = createAxisButton(negative);
        add(positiveButton, column, 0);
        add(negativeButton, column, 2);
        axisColumns.put(axis, List.of(positiveButton, negativeButton));
    }

    private JogButton createAxisButton(JogButtonEnum buttonEnum) {
        JogButton button = new JogButton(buttonEnum);
        bindButtonSize(button);
        button.setMaxHeight(Double.MAX_VALUE);
        buttons.add(button);
        return button;
    }

    private void bindDiagonalButtonSize(Button button) {
        button.prefWidthProperty().bind(columnWidth.divide(1.5));
        button.prefHeightProperty().bind(columnWidth.divide(1.5));
    }

    private void bindButtonSize(Region button) {
        button.prefWidthProperty().bind(columnWidth);
        button.prefHeightProperty().bind(columnWidth);
    }
}
