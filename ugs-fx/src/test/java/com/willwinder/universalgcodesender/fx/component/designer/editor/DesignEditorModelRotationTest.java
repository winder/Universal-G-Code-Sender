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
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.ugs.designer.logic.Controller;
import com.willwinder.universalgcodesender.fx.component.visualizer.input.PointerEvent;
import com.willwinder.universalgcodesender.fx.component.visualizer.scene.Camera;
import com.willwinder.universalgcodesender.fx.model.UgsdWorkspaceContext;
import javafx.geometry.Point2D;
import javafx.geometry.Point3D;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class DesignEditorModelRotationTest {
    private Controller controller;
    private Camera camera;
    private DesignEditor editor;
    private MeshModel model;

    @Before
    public void setUp() {
        controller = EditorTestSupport.freshController();
        camera = EditorTestSupport.topDownCamera();
        editor = new DesignEditor(camera, () -> {
        }, _ -> {
        }, (_, _) -> {
        }, _ -> true);
        model = new MeshModel(new StlMesh(new float[]{
                0, 0, 5, 20, 0, 5, 20, 10, 5, 0, 0, 0, 20, 10, 0, 20, 0, 0,
                0, 0, 5, 20, 0, 0, 20, 0, 5, 0, 0, 5, 0, 0, 0, 20, 0, 0}));
        controller.getModel().insertEntity(model);
        controller.getSelectionManager().setSelection(List.of(model));
        camera.targetXProperty().set(model.getCenter().getX());
        camera.targetYProperty().set(model.getCenter().getY());
        // Bound last, as the editor follows changes of the selection on the JavaFX thread
        editor.bind(new UgsdWorkspaceContext(null));
    }

    @After
    public void tearDown() {
        editor.dispose();
        controller.newDrawing();
    }

    private PointerEvent pointer(Point2D pixel) {
        return PointerEvent.of(new MouseEvent(MouseEvent.MOUSE_DRAGGED, pixel.getX(), pixel.getY(), pixel.getX(), pixel.getY(),
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, false, false, true, null), camera);
    }

    private void drag(Point2D from, Point2D to) {
        PointerEvent pressed = pointer(from);
        assertThat(editor.onPressed(pressed)).isTrue();
        editor.onDragged(pointer(to), pressed);
        editor.onReleased(pointer(to), pressed);
    }

    private Point2D centerPixel() {
        return camera.project(new Point3D(model.getCenter().getX(), model.getCenter().getY(), 0)).orElseThrow();
    }

    private void click(Point2D pixel) {
        drag(pixel, pixel);
    }

    private List<RotationRing> rings() {
        return editor.modelRotation().orElseThrow().rings();
    }

    @Test
    public void click_onTheSelectedModelShouldShowAndHideTheRings() {
        assertThat(rings()).isEmpty();

        click(centerPixel());
        assertThat(rings()).hasSize(3);

        click(centerPixel());
        assertThat(rings()).isEmpty();
        assertThat(controller.getSelectionManager().getSelection()).containsExactly(model);
    }

    @Test
    public void click_onTheSelectedModelInAViewFromTheSideShouldShowTheRings() {
        camera.pitchProperty().set(0);
        Point2D front = camera.project(new Point3D(model.getCenter().getX(), model.getCenter().getY(), -1)).orElseThrow();

        click(front);

        assertThat(rings()).hasSize(3);
    }

    @Test
    public void drag_onARingShouldTurnTheModelInAViewFromTheSide() {
        click(centerPixel());
        camera.pitchProperty().set(0);
        RotationRing ring = rings().get(1);
        Point2D from = camera.project(ring.center().add(ring.first().multiply(ring.radius()))).orElseThrow();
        Point2D to = camera.project(ring.center().add(ring.second().multiply(ring.radius()))).orElseThrow();

        drag(from, to);

        assertThat(model.getRotationY()).isEqualTo(90);
    }

    @Test
    public void drag_inTheCenterShouldMoveTheModelWithoutTurningIt() {
        click(centerPixel());
        double x = model.getCenter().getX();

        drag(centerPixel(), centerPixel().add(60, 0));

        assertThat(model.getCenter().getX()).isGreaterThan(x + 1);
        assertThat(rings()).hasSize(3);
        assertThat(model.getRotationX()).isZero();
        assertThat(model.getRotationY()).isZero();
    }

    @Test
    public void drag_onTheRotateHandleShouldRotateInTheDesignEvenWhenARingPassesUnderIt() {
        click(centerPixel());
        java.awt.geom.Point2D handle = editor.handles().stream()
                .filter(h -> h.kind() == HandleSet.Kind.ROTATE).findFirst().orElseThrow().center();
        Point2D from = camera.project(new Point3D(handle.getX(), handle.getY(), 0)).orElseThrow();

        drag(from, from.add(80, 0));

        assertThat(model.getRotation()).isNotZero();
        assertThat(model.getRotationX()).isZero();
        assertThat(model.getRotationZ()).isZero();
    }
}
