package com.willwinder.universalgcodesender.fx.component.dro;

import com.willwinder.universalgcodesender.fx.helper.SvgLoader;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

public class Icon extends StackPane {
    private final SVGPath icon;

    public Icon(String iconPath, double targetSize) {
        icon = SvgLoader.loadSvgPath(iconPath).orElseThrow();
        icon.getStyleClass().add("icon");
        getChildren().add(icon);
        setTargetSize(targetSize);
    }

    public void setTargetSize(double targetSize) {
        double scale = targetSize / Math.max(icon.prefWidth(-1), icon.prefHeight(-1));
        icon.setScaleX(scale);
        icon.setScaleY(scale);

        setMinSize(targetSize, targetSize);
        setPrefSize(targetSize, targetSize);
        setMaxSize(targetSize, targetSize);
    }
}
