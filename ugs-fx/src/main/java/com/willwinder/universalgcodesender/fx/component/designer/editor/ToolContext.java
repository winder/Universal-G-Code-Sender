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

import com.willwinder.ugs.designer.actions.UndoManager;
import com.willwinder.ugs.designer.constraint.Constraint;
import com.willwinder.ugs.designer.constraint.ConstraintManager;
import com.willwinder.ugs.designer.constraint.DistanceConstraint;
import com.willwinder.ugs.designer.entities.Entity;
import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.entities.cuttable.Text;
import com.willwinder.ugs.designer.entities.selection.SelectionManager;
import com.willwinder.ugs.designer.logic.Controller;
import com.willwinder.ugs.designer.logic.Tool;
import com.willwinder.universalgcodesender.fx.component.visualizer.scene.Camera;
import javafx.geometry.Point3D;

import java.awt.geom.Point2D;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/**
 * What every editor tool works with: the designer controller, the camera for pixel to
 * millimeter conversions, picking, snapping, the shared {@link EditorState} and the callbacks
 * into the visualizer.
 *
 * @param requestRender  asks for a new frame after the tool changed something
 * @param textEditor     opens the inline editor for a text entity
 * @param distanceEditor asks for the distance a constraint should hold and passes it to the
 *                       given consumer, or does nothing when cancelled
 */
public record ToolContext(Controller controller, Camera camera, HitTester hitTester, Snapper snapper,
                          EditorState state, Runnable requestRender, Consumer<Text> textEditor,
                          BiConsumer<DistanceConstraint, DoubleConsumer> distanceEditor) {
    /** How close to an outline a click may land, in logical pixels. */
    public static final double PICK_TOLERANCE_PX = 4;

    public SelectionManager selection() {
        return controller.getSelectionManager();
    }

    public UndoManager undoManager() {
        return controller.getUndoManager();
    }

    public ConstraintManager constraintManager() {
        return controller.getModel().getConstraintManager();
    }

    /**
     * The world units one pixel covers at a design position, which in a perspective view
     * depends on how far that position is from the camera.
     */
    public double worldUnitsPerPixelAt(Point2D design) {
        return camera.worldUnitsPerPixelAt(new Point3D(design.getX(), design.getY(), 0));
    }

    public double pickTolerance(Point2D design) {
        return PICK_TOLERANCE_PX * worldUnitsPerPixelAt(design);
    }

    /**
     * The constraint whose dimension is under a design position, within the pick tolerance.
     */
    public Optional<Constraint> constraintAt(Point2D design) {
        return hitTester.constraintAt(design, constraint -> state.isHighlighted(constraint, constraintManager()), pickTolerance(design),
                worldUnitsPerPixelAt(design));
    }

    /**
     * The 3D model that is selected, when it is the only thing selected.
     */
    public Optional<MeshModel> selectedModel() {
        List<Entity> selected = selection().getSelection();
        return selected.size() == 1 && selected.getFirst() instanceof MeshModel model
                ? Optional.of(model)
                : Optional.empty();
    }

    /**
     * Shows the rings for rotating the selected 3D model after it was clicked again, or hides
     * them if they are already shown.
     *
     * @return true if the rings are now shown
     */
    public boolean toggleModelRings() {
        MeshModel model = selectedModel().filter(selected -> selected != state.ringedModel()).orElse(null);
        state.setRingedModel(model);
        return model != null;
    }

    public void selectTool(Tool tool) {
        controller.setTool(tool);
    }

    public void render() {
        requestRender.run();
    }
}
