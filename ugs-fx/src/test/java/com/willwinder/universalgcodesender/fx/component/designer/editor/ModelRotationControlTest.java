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

import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.entities.cuttable.ModelRotation;
import com.willwinder.ugs.designer.entities.cuttable.Rectangle;
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.ugs.designer.logic.Controller;
import com.willwinder.universalgcodesender.fx.component.visualizer.input.PointerEvent;
import com.willwinder.universalgcodesender.fx.component.visualizer.scene.Camera;
import com.willwinder.universalgcodesender.model.Axis;
import javafx.geometry.Point2D;
import javafx.geometry.Point3D;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.junit.Before;
import org.junit.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

public class ModelRotationControlTest {
    private Controller controller;
    private Camera camera;
    private EditorState state;
    private ModelRotationControl control;
    private MeshModel model;

    @Before
    public void setUp() {
        controller = EditorTestSupport.freshController();
        camera = EditorTestSupport.topDownCamera();
        state = new EditorState();
        control = new ModelRotationControl(EditorTestSupport.toolContext(controller, camera, state));
        model = new MeshModel(new StlMesh(new float[]{
                0, 0, 5, 20, 0, 5, 20, 10, 5, 0, 0, 5, 20, 10, 5, 0, 10, 5,
                0, 0, 0, 20, 10, 0, 20, 0, 0, 0, 0, 0, 0, 10, 0, 20, 10, 0}));
        controller.getModel().insertEntity(model);
        controller.getSelectionManager().setSelection(List.of(model));
        controller.getUndoManager().clear();
        state.setRingedModel(model);
        // Straight above the model, where the perspective shows the X and Y rings as lines
        camera.targetXProperty().set(model.getCenter().getX());
        camera.targetYProperty().set(model.getCenter().getY());
    }

    private PointerEvent pointer(Point2D pixel, boolean shift) {
        return PointerEvent.of(new MouseEvent(MouseEvent.MOUSE_DRAGGED, pixel.getX(), pixel.getY(), pixel.getX(), pixel.getY(),
                MouseButton.PRIMARY, 1, shift, false, false, false, true, false, false, false, false, true, null), camera);
    }

    private RotationRing ring(Axis axis) {
        return control.rings().stream().filter(ring -> ring.axis() == axis).findFirst().orElseThrow();
    }

    private Point2D pixelOn(RotationRing ring, double degrees) {
        double radians = Math.toRadians(degrees);
        Point3D direction = ring.first().multiply(Math.cos(radians)).add(ring.second().multiply(Math.sin(radians)));
        return camera.project(ring.center().add(direction.multiply(ring.radius()))).orElseThrow();
    }

    private void dragAlong(RotationRing ring, double from, double to, boolean shift) {
        control.begin(ring, pointer(pixelOn(ring, from), shift));
        for (int i = 1; i <= 20; i++) {
            control.drag(pointer(pixelOn(ring, from + (to - from) * i / 20), shift));
        }
        control.end();
    }

    @Test
    public void rings_shouldOnlySurroundASingleSelected3DModel() {
        assertThat(control.rings()).extracting(RotationRing::axis).containsExactly(Axis.X, Axis.Y, Axis.Z);

        Rectangle rectangle = new Rectangle(0, 0, 10, 10);
        controller.getModel().insertEntity(rectangle);
        controller.getSelectionManager().setSelection(List.of(rectangle));
        assertThat(control.rings()).isEmpty();

        controller.getSelectionManager().setSelection(List.of(model, rectangle));
        assertThat(control.rings()).isEmpty();
    }

    @Test
    public void rings_shouldNotReturnWhenTheModelIsSelectedAgain() {
        controller.getSelectionManager().clearSelection();
        control.onSelectionChanged();
        controller.getSelectionManager().setSelection(List.of(model));
        control.onSelectionChanged();

        assertThat(control.rings()).isEmpty();
    }

    @Test
    public void drag_shouldTurnTheModelWithTheCursorAndBeUndoneAsOne() {
        dragAlong(ring(Axis.Z), 10, 40, false);

        assertThat(model.getModelRotation()).isEqualTo(new ModelRotation(0, 0, 30));

        controller.getUndoManager().undo();
        assertThat(model.getModelRotation()).isEqualTo(new ModelRotation(0, 0, 0));
        assertThat(model.getSize().getWidth()).isCloseTo(20, within(1e-3));
        assertThat(model.getTargetDepth()).isCloseTo(5, within(1e-3));
        assertThat(controller.getUndoManager().canUndo()).isFalse();
    }

    @Test
    public void drag_shouldTurnPastTheStartOfTheRing() {
        dragAlong(ring(Axis.Z), 100, 265, false);

        assertThat(model.getModelRotation()).isEqualTo(new ModelRotation(0, 0, 165));
    }

    @Test
    public void drag_shouldTurnInStepsOfFifteenDegreesAndInWholeDegreesWithShift() {
        dragAlong(ring(Axis.Z), 10, 47, false);
        assertThat(model.getModelRotation()).isEqualTo(new ModelRotation(0, 0, 30));

        model.setModelRotation(0, 0, 0);
        dragAlong(ring(Axis.Z), 10, 47, true);
        assertThat(model.getModelRotation()).isEqualTo(new ModelRotation(0, 0, 37));
    }

    @Test
    public void drag_shouldFollowTheCursorOnEveryRingInATiltedView() {
        camera.pitchProperty().set(35);
        camera.yawProperty().set(40);

        for (Axis axis : List.of(Axis.X, Axis.Y, Axis.Z)) {
            model.setModelRotation(0, 0, 0);

            dragAlong(ring(axis), 20, 50, false);

            assertThat(model.getModelRotation()).isEqualTo(new ModelRotation(0, 0, 0).turn(axis, 30));
        }
    }

    @Test
    public void drag_shouldFollowTheCursorWhenTheModelIsRotatedInTheDesign() {
        controller.getSelectionManager().rotate(65);

        dragAlong(ring(Axis.Z), 10, 40, false);

        assertThat(model.getModelRotation()).isEqualTo(new ModelRotation(0, 0, 30));
    }

    @Test
    public void drag_onARingSeenFromTheSideShouldRollTheFrontOfTheModelWithTheCursor() {
        RotationRing ring = ring(Axis.X);
        Point2D start = camera.project(ring.center()).orElseThrow().add(0, 40);
        // From above, the top of the model moves towards negative Y when it is turned around X
        Point3D moved = ring.center().add(0, -ring.radius() * Math.toRadians(30), ring.radius());
        Point2D end = start.add(camera.project(moved).orElseThrow()
                .subtract(camera.project(ring.center().add(0, 0, ring.radius())).orElseThrow()));

        control.begin(ring, pointer(start, false));
        control.drag(pointer(end, false));
        control.end();

        assertThat(model.getModelRotation()).isEqualTo(new ModelRotation(30, 0, 0));
    }

    @Test
    public void ringAt_shouldFindTheRingUnderTheCursorButLeaveTheCenterOfTheModelFree() {
        Point2D center = camera.project(ring(Axis.Z).center()).orElseThrow();

        assertThat(control.ringAt(pointer(pixelOn(ring(Axis.Z), 30), false))).map(RotationRing::axis).contains(Axis.Z);
        assertThat(control.ringAt(pointer(center.add(0, 30), false))).map(RotationRing::axis).contains(Axis.X);
        assertThat(control.ringAt(pointer(center.add(30, 0), false))).map(RotationRing::axis).contains(Axis.Y);
        assertThat(control.ringAt(pointer(center, false))).isEmpty();
        assertThat(control.ringAt(pointer(center.add(30, 30), false))).isEmpty();
    }

    @Test
    public void rings_shouldBeGrabbableInAViewFromTheSide() {
        camera.pitchProperty().set(0);

        dragAlong(ring(Axis.Y), 20, 50, false);

        assertThat(control.ringAt(pointer(pixelOn(ring(Axis.Y), 30), false))).map(RotationRing::axis).contains(Axis.Y);
        assertThat(model.getModelRotation()).isEqualTo(new ModelRotation(0, 30, 0));
    }

    @Test
    public void click_shouldNotRotateTheModel() {
        RotationRing ring = ring(Axis.Z);

        control.begin(ring, pointer(pixelOn(ring, 10), false));
        control.end();

        assertThat(controller.getUndoManager().canUndo()).isFalse();
        assertThat(state.readout()).isNull();
    }
}
