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
package com.willwinder.universalgcodesender.fx.component.designer.render;

import com.willwinder.ugs.designer.entities.Entity;
import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.entities.cuttable.RotaryAxis;
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.universalgcodesender.fx.component.visualizer.scene.Mat4;
import com.willwinder.universalgcodesender.fx.component.visualizer.scene.MeshHandle;
import com.willwinder.universalgcodesender.fx.component.visualizer.scene.RenderContext;
import com.willwinder.universalgcodesender.fx.component.visualizer.scene.VertexLayout;
import com.willwinder.universalgcodesender.fx.settings.VisualizerSettings;
import javafx.scene.paint.Color;

import java.awt.geom.AffineTransform;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws the 3D models of the design shaded, aligned and placed where they will be carved, which
 * is what lets a model be aligned before it is carved. A model carved with a rotary axis is shown
 * centered on that axis.
 */
final class MeshModelPreview {
    private static final float[] IDENTITY = Mat4.identity();

    /**
     * Everything the placement of a model depends on, so that the mesh is only rebuilt when the
     * model has actually changed.
     */
    private record Placement(StlMesh mesh, double rotationX, double rotationY, double rotationZ,
                             RotaryAxis rotaryAxis, AffineTransform transform, double startDepth, double targetDepth) {
        static Placement of(MeshModel model) {
            return new Placement(model.getMesh(), model.getRotationX(), model.getRotationY(), model.getRotationZ(),
                    model.getRotaryAxis(), new AffineTransform(model.getTransform()), model.getStartDepth(), model.getTargetDepth());
        }
    }

    private record PlacedMesh(Placement placement, MeshHandle handle) {
    }

    private final Map<MeshModel, PlacedMesh> cache = new IdentityHashMap<>();

    void refresh(RenderContext context, List<Entity> entities) {
        Map<MeshModel, PlacedMesh> previous = new IdentityHashMap<>(cache);
        cache.clear();
        for (Entity entity : entities) {
            if (!(entity instanceof MeshModel model) || model.isHidden()) {
                continue;
            }

            Placement placement = Placement.of(model);
            PlacedMesh existing = previous.remove(model);
            if (existing != null && existing.placement().equals(placement)) {
                cache.put(model, existing);
                continue;
            }

            if (existing != null) {
                context.release(existing.handle());
            }
            float[] vertices = toVertices(model.getPlacedMesh());
            if (vertices.length > 0) {
                cache.put(model, new PlacedMesh(placement, context.upload(vertices, VertexLayout.MESH)));
            }
        }
        previous.values().forEach(placedMesh -> context.release(placedMesh.handle()));
    }

    void render(RenderContext context) {
        // The model is drawn after the toolpath, so through a translucent color the cuts behind and below it stay visible
        Color color = Color.web(VisualizerSettings.getInstance().colorDesignModelProperty().get());
        float[] rgba = {(float) color.getRed(), (float) color.getGreen(), (float) color.getBlue(), (float) color.getOpacity()};
        cache.values().forEach(placedMesh -> context.drawTriangles(placedMesh.handle(), IDENTITY, rgba, true));
    }

    void releaseAll(RenderContext context) {
        if (context != null) {
            cache.values().forEach(placedMesh -> context.release(placedMesh.handle()));
        }
        cache.clear();
    }

    static float[] toVertices(StlMesh mesh) {
        float[] coordinates = mesh.getCoordinates();
        int floatsPerVertex = VertexLayout.MESH.floatsPerVertex();
        float[] vertices = new float[coordinates.length / 3 * floatsPerVertex];
        int target = 0;
        for (int i = 0; i < coordinates.length; i += StlMesh.COORDINATES_PER_TRIANGLE) {
            float ux = coordinates[i + 3] - coordinates[i];
            float uy = coordinates[i + 4] - coordinates[i + 1];
            float uz = coordinates[i + 5] - coordinates[i + 2];
            float vx = coordinates[i + 6] - coordinates[i];
            float vy = coordinates[i + 7] - coordinates[i + 1];
            float vz = coordinates[i + 8] - coordinates[i + 2];
            float nx = uy * vz - uz * vy;
            float ny = uz * vx - ux * vz;
            float nz = ux * vy - uy * vx;
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (length > 0) {
                nx /= length;
                ny /= length;
                nz /= length;
            }

            for (int vertex = 0; vertex < 3; vertex++) {
                vertices[target++] = coordinates[i + vertex * 3];
                vertices[target++] = coordinates[i + vertex * 3 + 1];
                vertices[target++] = coordinates[i + vertex * 3 + 2];
                vertices[target++] = nx;
                vertices[target++] = ny;
                vertices[target++] = nz;
            }
        }
        return vertices;
    }
}
