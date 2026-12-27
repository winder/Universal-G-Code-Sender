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
package com.willwinder.universalgcodesender.fx.component.designer.editor;

import com.willwinder.ugs.designer.actions.MoveAction;
import com.willwinder.ugs.designer.constraint.ConstraintListener;
import com.willwinder.ugs.designer.constraint.ConstraintManager;
import com.willwinder.ugs.designer.constraint.DimensionLine;
import com.willwinder.ugs.designer.constraint.DistanceConstraint;
import com.willwinder.ugs.designer.entities.Entity;
import com.willwinder.ugs.designer.entities.cuttable.Text;
import com.willwinder.ugs.designer.entities.selection.SelectionListener;
import com.willwinder.ugs.designer.logic.Controller;
import com.willwinder.ugs.designer.logic.ControllerEventType;
import com.willwinder.ugs.designer.logic.ControllerFactory;
import com.willwinder.ugs.designer.logic.ControllerListener;
import com.willwinder.ugs.designer.logic.Tool;
import com.willwinder.universalgcodesender.fx.component.visualizer.input.InputHandler;
import com.willwinder.universalgcodesender.fx.component.visualizer.input.MouseMapping;
import com.willwinder.universalgcodesender.fx.component.visualizer.input.PointerEvent;
import com.willwinder.universalgcodesender.fx.component.visualizer.overlay.OverlayPainter;
import com.willwinder.universalgcodesender.fx.component.visualizer.scene.Camera;
import com.willwinder.universalgcodesender.fx.dialog.ConstraintDistanceDialog;
import com.willwinder.universalgcodesender.fx.helper.WindowHelper;
import com.willwinder.universalgcodesender.fx.model.UgsdWorkspaceContext;
import com.willwinder.universalgcodesender.fx.model.WorkspaceContext;
import com.willwinder.universalgcodesender.fx.service.WorkspaceManager;
import com.willwinder.universalgcodesender.fx.settings.VisualizerSettings.ModifierKey;
import com.willwinder.universalgcodesender.fx.settings.VisualizerSettings;
import javafx.application.Platform;
import javafx.geometry.Point3D;
import javafx.geometry.VPos;
import javafx.scene.Cursor;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Predicate;

/**
 * Edits the design of the active {@code .ugsd} workspace with the mouse. Sits in the input
 * stack before the camera navigation and claims the primary button's presses over the work
 * plane, handing them to the tool the designer {@link Controller} says is current. Modifiers
 * such as Shift and Alt are passed on to the tools, unless the combination is what pans or
 * rotates the view. Anything else falls through so the view still pans and rotates.
 * <p>
 * The rings that align a 3D model are handled here rather than by a tool, as they can be grabbed
 * in views from the side where the cursor does not point at the work plane.
 */
public final class DesignEditor implements InputHandler, OverlayPainter {
    private static final Font READOUT_FONT = Font.font(11);
    private static final Color READOUT_COLOR = Color.web("#303030");
    private static final Color READOUT_BACKGROUND = Color.rgb(255, 255, 255, 0.85);

    private final Camera camera;
    private final Runnable requestRender;
    private final Consumer<Text> textEditor;
    private final BiConsumer<Double, Double> contextMenu;
    private final Predicate<MouseEvent> claimsPress;
    private final EditorState state = new EditorState();
    private final Map<Tool, EditorTool> tools = new EnumMap<>(Tool.class);
    private final BooleanSupplier deleteHandler = this::deleteInCurrentTool;
    private final ControllerListener controllerListener = event -> {
        if (event == ControllerEventType.TOOL_SELECTED || event == ControllerEventType.NEW_DRAWING) {
            Platform.runLater(this::syncTool);
        }
    };
    private final SelectionListener selectionListener = _ -> Platform.runLater(this::onSelectionChanged);
    private final ConstraintListener constraintListener = this::onConstraintsChanged;
    private final WorkspaceManager.WorkspaceListener workspaceListener = new WorkspaceManager.WorkspaceListener() {
        @Override
        public void onWorkspaceOpened(WorkspaceContext workspace) {
            Platform.runLater(() -> bind(workspace));
        }

        @Override
        public void onWorkspaceClosed() {
            Platform.runLater(() -> bind(null));
        }

        @Override
        public void onWorkspaceDirtyStateChanged(WorkspaceContext workspace, boolean dirty) {
        }
    };

    private Controller controller;
    private ToolContext toolContext;
    private EditorTool currentTool;
    private Tool currentToolType;
    private Point2D lastDesignPoint;
    private ModelRotationControl modelRotation;

    /**
     * @param camera        the visualizer camera, for pixel to millimeter conversions
     * @param requestRender asks the visualizer for a frame
     * @param textEditor    opens the inline editor for a text entity
     * @param contextMenu   shows the design context menu at the given screen position
     */
    public DesignEditor(Camera camera, Runnable requestRender, Consumer<Text> textEditor,
                        BiConsumer<Double, Double> contextMenu) {
        this(camera, requestRender, textEditor, contextMenu, DesignEditor::isEditingPress);
    }

    /**
     * @param claimsPress decides whether a press belongs to the editor rather than the view
     */
    DesignEditor(Camera camera, Runnable requestRender, Consumer<Text> textEditor,
                 BiConsumer<Double, Double> contextMenu, Predicate<MouseEvent> claimsPress) {
        this.camera = camera;
        this.requestRender = requestRender;
        this.textEditor = textEditor;
        this.contextMenu = contextMenu;
        this.claimsPress = claimsPress;
        WorkspaceManager.getInstance().addListener(workspaceListener);
        bind(WorkspaceManager.getInstance().getActiveWorkspace().orElse(null));
        DeleteHandlers.add(deleteHandler);
    }

    public void dispose() {
        DeleteHandlers.remove(deleteHandler);
        WorkspaceManager.getInstance().removeListener(workspaceListener);
        bind(null);
    }

    /**
     * Whether a design workspace is open and shown, so the editor takes input.
     */
    public boolean isActive() {
        return controller != null && VisualizerSettings.getInstance().showDesignProperty().get();
    }

    public EditorState state() {
        return state;
    }

    public Optional<Controller> controller() {
        return Optional.ofNullable(controller);
    }

    public Tool currentToolType() {
        return currentToolType;
    }

    /**
     * The handles around the selection at the current zoom, empty unless the select tool is
     * active.
     */
    public List<HandleSet.Handle> handles() {
        if (!isActive() || currentToolType != Tool.SELECT) {
            return List.of();
        }
        return HandleSet.handles(controller.getSelectionManager(),
                point -> camera.worldUnitsPerPixelAt(new Point3D(point.getX(), point.getY(), 0)));
    }

    /**
     * The control that aligns the selected 3D model, empty unless the select tool is active.
     */
    public Optional<ModelRotationControl> modelRotation() {
        return isActive() && currentToolType == Tool.SELECT ? Optional.ofNullable(modelRotation) : Optional.empty();
    }

    /**
     * The ring of a 3D model under the cursor. The handles for resizing and rotating go first.
     */
    private Optional<RotationRing> modelRingAt(PointerEvent event) {
        return modelRotation()
                .flatMap(control -> control.ringAt(event))
                .filter(_ -> toDesign(event).flatMap(design -> HandleSet.handleAt(handles(), design)).isEmpty());
    }

    private static boolean isEditingPress(MouseEvent event) {
        VisualizerSettings settings = VisualizerSettings.getInstance();
        MouseMapping primary = MouseMapping.parse(settings.primaryMouseButtonProperty().get(),
                settings.primaryModifierKeyProperty().get(), MouseButton.PRIMARY, ModifierKey.NONE);
        MouseMapping pan = MouseMapping.parse(settings.panMouseButtonProperty().get(),
                settings.panModifierKeyProperty().get(), MouseButton.SECONDARY, ModifierKey.NONE);
        MouseMapping rotate = MouseMapping.parse(settings.rotateMouseButtonProperty().get(),
                settings.rotateModifierKeyProperty().get(), MouseButton.SECONDARY, ModifierKey.SHIFT);
        return primary.matchesPressWithExtraModifiers(event) && !pan.matchesPress(event) && !rotate.matchesPress(event);
    }

    @Override
    public boolean onPressed(PointerEvent event) {
        if (!isActive() || currentTool == null || !claimsPress.test(event.mouse())) {
            return false;
        }
        Optional<RotationRing> ring = modelRingAt(event);
        if (ring.isPresent()) {
            modelRotation.begin(ring.get(), event);
            requestRender.run();
            return true;
        }
        Optional<Point2D> design = toDesign(event);
        if (design.isEmpty()) {
            return clickModelAboveWorkPlane(event);
        }
        lastDesignPoint = design.get();
        currentTool.onPressed(event, design.get());
        requestRender.run();
        return true;
    }

    /**
     * Shows or hides the rings of the selected 3D model when it is pressed in a view from the
     * side, where the cursor does not point at the work plane and the tools can not be used.
     */
    private boolean clickModelAboveWorkPlane(PointerEvent event) {
        if (modelRotation().filter(control -> control.isOverSelectedModel(event)).isEmpty()) {
            return false;
        }
        toolContext.toggleModelRings();
        requestRender.run();
        return true;
    }

    @Override
    public void onDragged(PointerEvent event, PointerEvent pressed) {
        if (modelRotation != null && modelRotation.isDragging()) {
            modelRotation.drag(event);
            return;
        }
        if (currentTool == null) {
            return;
        }
        Point2D design = toDesign(event).orElse(lastDesignPoint);
        if (design != null) {
            lastDesignPoint = design;
            currentTool.onDragged(event, design);
        }
    }

    @Override
    public void onReleased(PointerEvent event, PointerEvent pressed) {
        if (modelRotation != null && modelRotation.isDragging()) {
            modelRotation.end();
            return;
        }
        if (currentTool == null) {
            return;
        }
        Point2D design = toDesign(event).orElse(lastDesignPoint);
        if (design != null) {
            currentTool.onReleased(event, design);
        }
        requestRender.run();
    }

    @Override
    public boolean onMoved(PointerEvent event) {
        if (isActive() && currentTool != null) {
            RotationRing ring = modelRingAt(event).orElse(null);
            modelRotation.hover(ring);
            if (ring != null) {
                state.setHoveredHandle(null);
                state.setHoveredEntity(null);
                state.setHoveredConstraint(null);
                return false;
            }
            toDesign(event).ifPresent(design -> currentTool.onMoved(event, design));
        }
        return false;
    }

    @Override
    public Optional<Cursor> cursorAt(PointerEvent event) {
        if (!isActive() || currentTool == null) {
            return Optional.empty();
        }
        if (modelRingAt(event).isPresent()) {
            return Optional.of(Cursor.HAND);
        }
        return toDesign(event).flatMap(design -> currentTool.cursorAt(event, design));
    }

    @Override
    public boolean onKeyPressed(KeyEvent event) {
        if (!isActive()) {
            return false;
        }
        if (event.getCode() == KeyCode.ESCAPE) {
            modelRotation.hide();
            requestRender.run();
            controller.setTool(Tool.SELECT);
            return true;
        }
        if (event.getCode().isArrowKey()) {
            return nudgeSelection(event);
        }
        return currentTool != null && currentTool.onKeyPressed(event);
    }

    /**
     * Lets the current tool delete what it has selected, such as a node in the vertex tool.
     */
    private boolean deleteInCurrentTool() {
        return isActive() && currentTool != null && currentTool.onDelete();
    }

    @Override
    public boolean onContextMenu(PointerEvent event) {
        if (!isActive()) {
            return false;
        }
        contextMenu.accept(event.mouse().getScreenX(), event.mouse().getScreenY());
        return true;
    }

    @Override
    public void paint(GraphicsContext graphics, Camera camera, double width, double height) {
        if (!isActive()) {
            return;
        }
        paintDimensionLabels(graphics, camera);
        String readout = state.readout();
        Point2D position = state.readoutPosition();
        if (readout == null || position == null) {
            return;
        }
        camera.project(new Point3D(position.getX(), position.getY(), 0)).ifPresent(pixel -> {
            graphics.setFont(READOUT_FONT);
            graphics.setTextAlign(TextAlignment.LEFT);
            graphics.setTextBaseline(VPos.BOTTOM);
            double textWidth = DimensionLine.labelWidthPx(readout);
            graphics.setFill(READOUT_BACKGROUND);
            graphics.fillRoundRect(pixel.getX() + 12, pixel.getY() - 26, textWidth, DimensionLine.LABEL_HEIGHT_PX, 4, 4);
            graphics.setFill(READOUT_COLOR);
            graphics.fillText(readout, pixel.getX() + 16, pixel.getY() - 11);
        });
    }

    private void paintDimensionLabels(GraphicsContext graphics, Camera camera) {
        graphics.setFont(READOUT_FONT);
        graphics.setTextAlign(TextAlignment.CENTER);
        graphics.setTextBaseline(VPos.CENTER);
        ConstraintManager constraintManager = controller.getModel().getConstraintManager();
        for (DimensionLine.Drawn drawn : DimensionLine.allOf(constraintManager.getActiveConstraints(),
                constraint -> state.isHighlighted(constraint, constraintManager))) {
            DimensionLine dimension = drawn.dimension();
            boolean highlighted = drawn.highlighted();
            if (!dimension.hasLabel()) {
                continue;
            }
            Point2D start = dimension.anchor();
            double worldPerPixel = camera.worldUnitsPerPixelAt(new Point3D(start.getX(), start.getY(), 0));
            dimension.labelPositions(worldPerPixel).forEach(position -> camera.project(new Point3D(position.getX(), position.getY(), 0)).ifPresent(pixel -> {
                double textWidth = dimension.labelWidthPx();
                double textHeight = DimensionLine.LABEL_HEIGHT_PX;
                graphics.setFill(READOUT_BACKGROUND);
                graphics.fillRoundRect(pixel.getX() - textWidth / 2, pixel.getY() - textHeight / 2, textWidth, textHeight, 4, 4);
                graphics.setFill(DimensionStyle.labelColor(highlighted));
                graphics.fillText(dimension.label(), pixel.getX(), pixel.getY());
            }));
        }
    }

    private void onConstraintsChanged() {
        if (Platform.isFxApplicationThread()) {
            requestRender.run();
        } else {
            Platform.runLater(requestRender);
        }
    }

    // Opened after the mouse event is handled so the gesture finishes before the dialog takes the input.
    // The editor's window has the focus, as the click that asked for the distance was made in it.
    private static void editDistance(DistanceConstraint constraint, DoubleConsumer onDistance) {
        Platform.runLater(() -> new ConstraintDistanceDialog(WindowHelper.resolveWindow(null), Math.abs(constraint.getDistance()))
                .showAndWaitForDistance()
                .ifPresent(onDistance::accept));
    }

    /**
     * Arrow keys move the selection to the next line of the snap grid, or by a millimeter
     * without a grid, ten times that with Shift, as one undoable move each. The selection's
     * bottom left corner is what lands on the grid.
     */
    private boolean nudgeSelection(KeyEvent event) {
        List<Entity> selected = new ArrayList<>(controller.getSelectionManager().getSelection());
        if (selected.isEmpty()) {
            return false;
        }
        int steps = event.isShiftDown() ? 10 : 1;
        Snapper snapper = toolContext.snapper();
        Point2D position = controller.getSelectionManager().getPosition();
        Point2D delta = switch (event.getCode()) {
            case LEFT -> new Point2D.Double(snapper.nudge(position.getX(), -1, steps) - position.getX(), 0);
            case RIGHT -> new Point2D.Double(snapper.nudge(position.getX(), 1, steps) - position.getX(), 0);
            case UP -> new Point2D.Double(0, snapper.nudge(position.getY(), 1, steps) - position.getY());
            case DOWN -> new Point2D.Double(0, snapper.nudge(position.getY(), -1, steps) - position.getY());
            default -> null;
        };
        if (delta == null) {
            return false;
        }
        MoveAction action = new MoveAction(selected, delta);
        action.execute();
        controller.getUndoManager().addAction(action);
        requestRender.run();
        return true;
    }

    private void onSelectionChanged() {
        if (currentTool != null) {
            currentTool.onSelectionChanged();
        }
        if (modelRotation != null) {
            modelRotation.onSelectionChanged();
        }
        requestRender.run();
    }

    private Optional<Point2D> toDesign(PointerEvent event) {
        if (toolContext != null) {
            toolContext.hitTester().setPointerRay(event.ray());
        }
        return event.workPlanePoint().map(point -> new Point2D.Double(point.getX(), point.getY()));
    }

    /**
     * Edits the design of the workspace, or nothing when it is not a design.
     */
    void bind(WorkspaceContext workspace) {
        unbind();
        if (!(workspace instanceof UgsdWorkspaceContext)) {
            requestRender.run();
            return;
        }
        controller = ControllerFactory.getController();
        toolContext = new ToolContext(controller, camera, new HitTester(controller),
                new Snapper(() -> VisualizerSettings.getInstance().designSnapGrid()), state, requestRender, textEditor,
                DesignEditor::editDistance);
        modelRotation = new ModelRotationControl(toolContext);
        tools.put(Tool.SELECT, new SelectTool(toolContext));
        tools.put(Tool.RECTANGLE, CreateShapeTool.rectangle(toolContext));
        tools.put(Tool.CIRCLE, CreateShapeTool.ellipse(toolContext));
        tools.put(Tool.LINE, new LineTool(toolContext));
        tools.put(Tool.POINT, new PointTool(toolContext));
        tools.put(Tool.TEXT, new TextTool(toolContext));
        tools.put(Tool.VERTEX, new VertexTool(toolContext));
        for (Tool tool : Tool.values()) {
            tool.constraintKind().ifPresent(kind -> tools.put(tool, new ConstraintTool(toolContext, kind)));
        }
        controller.addListener(controllerListener);
        controller.getModel().getConstraintManager().addListener(constraintListener);
        controller.getSelectionManager().addSelectionListener(selectionListener);
        syncTool();
    }

    private void unbind() {
        if (modelRotation != null) {
            modelRotation.end();
            modelRotation.hide();
        }
        if (controller != null) {
            controller.removeListener(controllerListener);
            controller.getModel().getConstraintManager().removeListener(constraintListener);
            controller.getSelectionManager().removeSelectionListener(selectionListener);
        }
        if (currentTool != null) {
            currentTool.deactivate();
        }
        controller = null;
        toolContext = null;
        modelRotation = null;
        currentTool = null;
        currentToolType = null;
        tools.clear();
        state.clearTransient();
        state.setHoveredHandle(null);
        state.setHoveredEntity(null);
        state.setVertices(List.of());
    }

    /**
     * Follows the controller's tool, which the toolbar and the creation tools change.
     */
    private void syncTool() {
        if (controller == null) {
            return;
        }
        Tool tool = controller.getTool();
        if (tool == currentToolType && currentTool != null) {
            return;
        }
        modelRotation.end();
        modelRotation.hide();
        if (currentTool != null) {
            currentTool.deactivate();
        }
        currentToolType = tool;
        currentTool = tools.get(tool);
        if (currentTool != null) {
            currentTool.activate();
        }
        requestRender.run();
    }
}
