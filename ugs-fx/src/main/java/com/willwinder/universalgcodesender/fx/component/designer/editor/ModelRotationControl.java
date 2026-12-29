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

import com.willwinder.ugs.designer.actions.ChangeModelRotationAction;
import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.entities.cuttable.ModelRotation;
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.universalgcodesender.fx.component.visualizer.input.PointerEvent;
import com.willwinder.universalgcodesender.fx.component.visualizer.scene.Camera;
import com.willwinder.universalgcodesender.model.Axis;
import javafx.geometry.Point2D;
import javafx.geometry.Point3D;

import java.awt.geom.AffineTransform;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Aligns the selected 3D model by dragging one of three rings around it, one for each axis. The
 * rings are shown by clicking the model once more when it is selected. The model is turned in
 * steps of 15 degrees, in whole degrees with Shift held and tenths of a degree with Alt. A drag
 * becomes one undoable {@link ChangeModelRotationAction}.
 * <p>
 * The rings follow the model when it is rotated in the design, as that is done after aligning it.
 */
public final class ModelRotationControl {
    private static final double RING_MARGIN_PX = 32;
    private static final double HIT_TOLERANCE_PX = 5;
    private static final double STEP_DEGREES = 15;
    private static final double SHIFT_STEP_DEGREES = 1;
    private static final double ALT_STEP_DEGREES = 0.1;

    private final ToolContext context;
    private Axis hoveredAxis;
    private Drag drag;
    private StlMesh measuredMesh;
    private double measuredRadius;

    /**
     * A ring being dragged. The rings stay as they were when the drag started, since the size and
     * height of the model change as it is turned.
     */
    private static final class Drag {
        private final MeshModel model;
        private final List<RotationRing> rings;
        private final RotationRing ring;
        private final ModelRotation startRotation;
        private final boolean facing;
        private Point2D lastPixel;
        private double degrees;

        private Drag(MeshModel model, List<RotationRing> rings, RotationRing ring, Point2D pixel, Camera camera) {
            this.model = model;
            this.rings = rings;
            this.ring = ring;
            this.startRotation = model.getModelRotation();
            this.facing = ring.isFacing(camera);
            this.lastPixel = pixel;
        }
    }

    ModelRotationControl(ToolContext context) {
        this.context = context;
    }

    /**
     * The rings around the selected 3D model, or none until it has been clicked again.
     */
    public List<RotationRing> rings() {
        if (drag != null) {
            return drag.rings;
        }
        return ringedModel().map(this::ringsAround).orElse(List.of());
    }

    /**
     * Whether the ring is being dragged, or would be by a press at the cursor.
     */
    public boolean isHighlighted(RotationRing ring) {
        return ring.axis() == (drag != null ? drag.ring.axis() : hoveredAxis);
    }

    boolean isDragging() {
        return drag != null;
    }

    Optional<RotationRing> ringAt(PointerEvent event) {
        RotationRing closest = null;
        double closestDistance = HIT_TOLERANCE_PX;
        for (RotationRing ring : rings()) {
            OptionalDouble distance = ring.distanceTo(event.screen(), context.camera());
            if (distance.isPresent() && distance.getAsDouble() <= closestDistance) {
                closest = ring;
                closestDistance = distance.getAsDouble();
            }
        }
        return Optional.ofNullable(closest);
    }

    /**
     * Highlights the given ring, or none of them with null.
     */
    void hover(RotationRing ring) {
        Axis axis = ring == null ? null : ring.axis();
        if (axis != hoveredAxis) {
            hoveredAxis = axis;
            context.render();
        }
    }

    void begin(RotationRing ring, PointerEvent event) {
        ringedModel().ifPresent(model -> drag = new Drag(model, rings(), ring, event.screen(), context.camera()));
    }

    void drag(PointerEvent event) {
        if (drag == null) {
            return;
        }
        drag.degrees += degreesMoved(event.screen());
        drag.lastPixel = event.screen();

        double degrees = snap(drag.degrees, event);
        drag.model.setModelRotation(degrees == 0 ? drag.startRotation : drag.startRotation.turn(drag.ring.axis(), degrees));
        context.state().setReadout("%s %.1f°".formatted(drag.ring.axis(), degrees), readoutPosition(event));
        context.render();
    }

    /**
     * Ends the drag, also when it is abandoned for another tool, and makes it undoable.
     */
    void end() {
        if (drag == null) {
            return;
        }
        ModelRotation rotation = drag.model.getModelRotation();
        if (!rotation.equals(drag.startRotation)) {
            // The rotation is already applied; the action only records it for undo.
            context.undoManager().addAction(new ChangeModelRotationAction(drag.model, drag.startRotation, rotation));
        }
        drag = null;
        context.state().setReadout(null, null);
        context.render();
    }

    private double degreesMoved(Point2D pixel) {
        if (!drag.facing) {
            return drag.ring.angleOfDrag(drag.lastPixel, pixel, context.camera());
        }
        OptionalDouble from = drag.ring.angleAt(drag.lastPixel, context.camera());
        OptionalDouble to = drag.ring.angleAt(pixel, context.camera());
        if (from.isEmpty() || to.isEmpty()) {
            return 0;
        }
        // The short way around, so passing the start of the ring does not turn the model back
        return Math.IEEEremainder(to.getAsDouble() - from.getAsDouble(), 360);
    }

    private static double snap(double degrees, PointerEvent event) {
        double step = STEP_DEGREES;
        if (event.isShiftDown()) {
            step = SHIFT_STEP_DEGREES;
        } else if (event.isAltDown()) {
            step = ALT_STEP_DEGREES;
        }
        return Math.round(degrees / step) * step;
    }

    /**
     * The readout is placed on the work plane, which the cursor may miss when seen from the side.
     */
    private java.awt.geom.Point2D readoutPosition(PointerEvent event) {
        return event.workPlanePoint()
                .<java.awt.geom.Point2D>map(point -> new java.awt.geom.Point2D.Double(point.getX(), point.getY()))
                .orElseGet(drag.model::getCenter);
    }

    /**
     * Whether the cursor is over the selected 3D model, also where it does not point at the work
     * plane.
     */
    boolean isOverSelectedModel(PointerEvent event) {
        Point3D origin = event.ray().origin();
        Point3D direction = event.ray().direction();
        return context.selectedModel()
                .filter(model -> !model.isHidden())
                .flatMap(model -> model.getPlacedMesh().intersectRay(
                        new double[]{origin.getX(), origin.getY(), origin.getZ()},
                        new double[]{direction.getX(), direction.getY(), direction.getZ()}).stream().boxed().findFirst())
                .isPresent();
    }

    /**
     * Hides the rings when another entity has been selected, so they are not shown when the model
     * is selected again.
     */
    void onSelectionChanged() {
        if (context.selectedModel().orElse(null) != context.state().ringedModel()) {
            hide();
        }
    }

    void hide() {
        context.state().setRingedModel(null);
        hover(null);
    }

    private Optional<MeshModel> ringedModel() {
        return context.selectedModel().filter(model -> model == context.state().ringedModel() && !model.isHidden());
    }

    private List<RotationRing> ringsAround(MeshModel model) {
        StlMesh mesh = model.getPlacedMesh();
        if (mesh.isEmpty()) {
            return List.of();
        }
        java.awt.geom.Point2D position = model.getCenter();
        Point3D center = new Point3D(position.getX(), position.getY(), (mesh.getMinZ() + mesh.getMaxZ()) / 2);
        double radius = radiusOf(mesh, center) + RING_MARGIN_PX * context.camera().worldUnitsPerPixelAt(center);

        Point3D x = designDirection(model.getTransform(), 1, 0);
        Point3D y = designDirection(model.getTransform(), 0, 1);
        Point3D z = new Point3D(0, 0, 1);
        return List.of(
                new RotationRing(Axis.X, center, y, z, radius),
                new RotationRing(Axis.Y, center, z, x, radius),
                new RotationRing(Axis.Z, center, x, y, radius));
    }

    private static Point3D designDirection(AffineTransform transform, double x, double y) {
        java.awt.geom.Point2D direction = transform.deltaTransform(new java.awt.geom.Point2D.Double(x, y), null);
        Point3D vector = new Point3D(direction.getX(), direction.getY(), 0);
        return vector.magnitude() > 0 ? vector.normalize() : new Point3D(x, y, 0);
    }

    /**
     * How far the model reaches from its centre. The rings are asked for on every render and mouse
     * move, so it is only measured again when the model has changed.
     */
    private double radiusOf(StlMesh mesh, Point3D center) {
        if (mesh != measuredMesh) {
            float[] coordinates = mesh.getCoordinates();
            double largest = 0;
            for (int i = 0; i < coordinates.length; i += 3) {
                double dx = coordinates[i] - center.getX();
                double dy = coordinates[i + 1] - center.getY();
                double dz = coordinates[i + 2] - center.getZ();
                largest = Math.max(largest, dx * dx + dy * dy + dz * dz);
            }
            measuredRadius = Math.sqrt(largest);
            measuredMesh = mesh;
        }
        return measuredRadius;
    }
}
