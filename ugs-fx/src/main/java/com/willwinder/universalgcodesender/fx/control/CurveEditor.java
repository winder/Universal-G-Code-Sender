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
package com.willwinder.universalgcodesender.fx.control;

import com.willwinder.ugs.designer.entities.cuttable.MonotoneCubicSpline;
import javafx.geometry.Point2D;
import javafx.geometry.VPos;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;

import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * An editor for a curve mapping an input (X, 0–255) to an output (Y, 0–255) through a smooth
 * spline defined by control points. Click to add a point, drag to move it, and double-click or
 * ctrl+click to remove it. The endpoints keep their X-positions at 0 and 255.
 * <p>
 */
public class CurveEditor extends Region {
    private static final int MAX = 255;
    private static final double POINT_RADIUS = 5;
    private static final double HIT_THRESHOLD = 12;
    private static final double DEFAULT_SIZE = 200;
    /** Keeps the control points at the edges of the plot fully visible. */
    private static final double MARGIN = POINT_RADIUS + 2;

    private static final Color BACKGROUND_COLOR = Color.WHITE;
    private static final Color BORDER_COLOR = Color.web("#c2c2c2");
    private static final Color GRID_COLOR = Color.web("#e4e4e4");
    private static final Color REFERENCE_COLOR = Color.web("#c2c2c2");
    private static final Color CURVE_COLOR = Color.rgb(79, 158, 176);
    private static final Color AREA_COLOR = Color.rgb(79, 158, 176, 0.18);
    private static final Color POINT_COLOR = Color.rgb(79, 158, 176);
    private static final Color LABEL_COLOR = Color.web("#8a8a8a");
    private static final Font LABEL_FONT = Font.font(10);

    private final Canvas canvas = new Canvas();
    private final List<int[]> controlPoints = new ArrayList<>();
    private final String xAxisLabel;
    private final String yAxisLabel;
    private Consumer<int[][]> onCurveChanged = _ -> {
    };
    private int draggingIndex = -1;
    private boolean draggedSincePress;

    public CurveEditor(String xAxisLabel, String yAxisLabel) {
        this.xAxisLabel = xAxisLabel;
        this.yAxisLabel = yAxisLabel;
        getChildren().add(canvas);
        setMinSize(DEFAULT_SIZE, DEFAULT_SIZE);
        setPrefSize(DEFAULT_SIZE, DEFAULT_SIZE);
        setMaxSize(DEFAULT_SIZE, DEFAULT_SIZE);
        setControlPoints(MonotoneCubicSpline.defaultControlPoints());

        canvas.setOnMouseMoved(this::updateCursor);
        canvas.setOnMousePressed(this::onMousePressed);
        canvas.setOnMouseDragged(this::onMouseDragged);
        canvas.setOnMouseReleased(this::onMouseReleased);
        canvas.setOnMouseClicked(this::onMouseClicked);
    }

    public void setTooltipText(String text) {
        Tooltip tooltip = new Tooltip(text);
        tooltip.setShowDelay(Duration.seconds(1));
        Tooltip.install(canvas, tooltip);
    }

    /**
     * @param onCurveChanged receives the control points when a point is added, removed or released
     *                       after being dragged
     */
    public void setOnCurveChanged(Consumer<int[][]> onCurveChanged) {
        this.onCurveChanged = onCurveChanged;
    }

    public void setControlPoints(int[][] points) {
        controlPoints.clear();
        for (int[] point : points) {
            controlPoints.add(new int[]{point[0], point[1]});
        }
        draw();
    }

    public int[][] getControlPoints() {
        return controlPoints.stream()
                .map(int[]::clone)
                .toArray(int[][]::new);
    }

    public void resetToLinear() {
        setControlPoints(MonotoneCubicSpline.defaultControlPoints());
        fireCurveChanged();
    }

    @Override
    protected void layoutChildren() {
        double width = getWidth() - snappedLeftInset() - snappedRightInset();
        double height = getHeight() - snappedTopInset() - snappedBottomInset();
        if (canvas.getWidth() != width || canvas.getHeight() != height) {
            canvas.setWidth(width);
            canvas.setHeight(height);
            draw();
        }
        canvas.relocate(snappedLeftInset(), snappedTopInset());
    }

    private void onMousePressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }

        int[] logical = toLogical(event.getX(), event.getY());
        int nearestIndex = findNearPoint(logical);
        draggedSincePress = false;

        if (event.isShortcutDown()) {
            draggingIndex = -1;
            removePoint(nearestIndex);
            return;
        }

        draggingIndex = nearestIndex;
        if (draggingIndex < 0) {
            draggingIndex = insertControlPoint(logical);
            if (draggingIndex >= 0) {
                draw();
                fireCurveChanged();
            }
        }
    }

    private void onMouseDragged(MouseEvent event) {
        if (draggingIndex < 0) {
            return;
        }

        int[] logical = toLogical(event.getX(), event.getY());
        if (draggingIndex == 0) {
            logical[0] = 0;
        } else if (draggingIndex == controlPoints.size() - 1) {
            logical[0] = MAX;
        } else {
            int minX = Math.max(1, controlPoints.get(draggingIndex - 1)[0] + 1);
            int maxX = Math.min(MAX - 1, controlPoints.get(draggingIndex + 1)[0] - 1);
            logical[0] = Math.clamp(logical[0], minX, maxX);
        }

        controlPoints.set(draggingIndex, logical);
        draggedSincePress = true;
        draw();
    }

    private void onMouseReleased(MouseEvent event) {
        if (draggingIndex >= 0 && draggedSincePress) {
            fireCurveChanged();
        }
        draggingIndex = -1;
        updateCursor(event);
    }

    private void onMouseClicked(MouseEvent event) {
        if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
            removePoint(findNearPoint(toLogical(event.getX(), event.getY())));
        }
    }

    private void removePoint(int index) {
        if (index > 0 && index < controlPoints.size() - 1) {
            controlPoints.remove(index);
            draw();
            fireCurveChanged();
        }
    }

    private void updateCursor(MouseEvent event) {
        int index = findNearPoint(toLogical(event.getX(), event.getY()));
        boolean removable = index > 0 && index < controlPoints.size() - 1;
        if (index >= 0) {
            canvas.setCursor(event.isShortcutDown() && removable ? Cursor.DISAPPEAR : Cursor.MOVE);
        } else {
            canvas.setCursor(Cursor.CROSSHAIR);
        }
    }

    private void fireCurveChanged() {
        onCurveChanged.accept(getControlPoints());
    }

    private void draw() {
        double w = plotWidth();
        double h = plotHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());
        gc.save();
        gc.translate(MARGIN, MARGIN);
        gc.setFill(BACKGROUND_COLOR);
        gc.fillRect(0, 0, w, h);

        gc.setStroke(GRID_COLOR);
        gc.setLineWidth(1);
        for (int i = 1; i < 4; i++) {
            double x = Math.round(i / 4.0 * w) + 0.5;
            double y = Math.round(i / 4.0 * h) + 0.5;
            gc.strokeLine(x, 0, x, h);
            gc.strokeLine(0, y, w, y);
        }

        gc.setStroke(REFERENCE_COLOR);
        gc.setLineDashes(3, 3);
        gc.strokeLine(0, h, w, 0);
        gc.setLineDashes();

        gc.setStroke(BORDER_COLOR);
        gc.setLineWidth(1);
        gc.strokeRect(0.5, 0.5, w - 1, h - 1);

        drawAxisLabels(gc, w, h);
        drawCurve(gc, w, h);

        for (int[] point : controlPoints) {
            Point2D screen = toScreen(point);
            gc.setFill(POINT_COLOR);
            gc.fillOval(screen.getX() - POINT_RADIUS, screen.getY() - POINT_RADIUS, POINT_RADIUS * 2, POINT_RADIUS * 2);
            gc.setStroke(Color.WHITE);
            gc.setLineWidth(1.5);
            gc.strokeOval(screen.getX() - POINT_RADIUS, screen.getY() - POINT_RADIUS, POINT_RADIUS * 2, POINT_RADIUS * 2);
        }
        gc.restore();
    }

    private double plotWidth() {
        return canvas.getWidth() - MARGIN;
    }

    private double plotHeight() {
        return canvas.getHeight() - MARGIN;
    }

    private void drawCurve(GraphicsContext gc, double w, double h) {
        List<Point2D> curve = new ArrayList<>();
        PathIterator iterator = MonotoneCubicSpline.buildCurvePath(getControlPoints()).getPathIterator(null, 0.25);
        double[] coordinates = new double[6];
        while (!iterator.isDone()) {
            iterator.currentSegment(coordinates);
            curve.add(new Point2D(coordinates[0] / MAX * w, (1 - coordinates[1] / MAX) * h));
            iterator.next();
        }

        double[] xs = new double[curve.size() + 2];
        double[] ys = new double[curve.size() + 2];
        for (int i = 0; i < curve.size(); i++) {
            xs[i] = curve.get(i).getX();
            ys[i] = curve.get(i).getY();
        }
        xs[curve.size()] = w;
        ys[curve.size()] = h;
        xs[curve.size() + 1] = 0;
        ys[curve.size() + 1] = h;

        gc.setFill(AREA_COLOR);
        gc.fillPolygon(xs, ys, xs.length);

        gc.setStroke(CURVE_COLOR);
        gc.setLineWidth(2);
        gc.strokePolyline(xs, ys, curve.size());
    }

    private void drawAxisLabels(GraphicsContext gc, double w, double h) {
        gc.setFill(LABEL_COLOR);
        gc.setFont(LABEL_FONT);
        gc.setTextBaseline(VPos.BOTTOM);
        if (xAxisLabel != null) {
            gc.setTextAlign(TextAlignment.CENTER);
            gc.fillText(xAxisLabel, w / 2, h - 2);
        }
        if (yAxisLabel != null) {
            gc.save();
            gc.translate(0, h / 2);
            gc.rotate(-90);
            gc.setTextAlign(TextAlignment.CENTER);
            gc.setTextBaseline(VPos.TOP);
            gc.fillText(yAxisLabel, 0, 2);
            gc.restore();
        }
    }

    private int[] toLogical(double screenX, double screenY) {
        double w = Math.max(1, plotWidth());
        double h = Math.max(1, plotHeight());
        int x = (int) Math.round((screenX - MARGIN) / w * MAX);
        int y = (int) Math.round((1 - (screenY - MARGIN) / h) * MAX);
        return new int[]{Math.clamp(x, 0, MAX), Math.clamp(y, 0, MAX)};
    }

    private Point2D toScreen(int[] logical) {
        return new Point2D(
                logical[0] / (double) MAX * plotWidth(),
                (1 - logical[1] / (double) MAX) * plotHeight());
    }

    private int findNearPoint(int[] logical) {
        for (int i = 0; i < controlPoints.size(); i++) {
            int[] point = controlPoints.get(i);
            if (Math.hypot(point[0] - logical[0], point[1] - logical[1]) < HIT_THRESHOLD) {
                return i;
            }
        }
        return -1;
    }

    private int insertControlPoint(int[] logical) {
        int insertIndex = 0;
        while (insertIndex < controlPoints.size() && controlPoints.get(insertIndex)[0] < logical[0]) {
            insertIndex++;
        }

        int minX = insertIndex == 0 ? 1 : controlPoints.get(insertIndex - 1)[0] + 1;
        int maxX = insertIndex >= controlPoints.size() ? MAX - 1 : controlPoints.get(insertIndex)[0] - 1;
        if (minX > maxX) {
            return -1;
        }

        logical[0] = Math.clamp(logical[0], minX, maxX);
        controlPoints.add(insertIndex, logical);
        return insertIndex;
    }
}
