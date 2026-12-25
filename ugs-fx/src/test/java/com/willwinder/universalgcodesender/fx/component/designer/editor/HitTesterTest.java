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

import com.willwinder.ugs.designer.entities.Entity;
import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.ugs.designer.logic.Controller;
import com.willwinder.universalgcodesender.fx.component.visualizer.scene.Ray;
import javafx.geometry.Point3D;
import org.junit.Before;
import org.junit.Test;

import java.awt.geom.Point2D;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class HitTesterTest {
    private HitTester hitTester;
    private MeshModel model;

    @Before
    public void setUp() {
        Controller controller = EditorTestSupport.freshController();
        hitTester = new HitTester(controller);
        model = boxModel();
        controller.getModel().insertEntity(model);
    }

    @Test
    public void entitiesAt_shouldFindA3DModelWhoseSurfaceIsUnderThePointer() {
        hitTester.setPointerRay(new Ray(new Point3D(30, 55, 5), new Point3D(3, 0, -1)));

        List<Entity> entities = hitTester.entitiesAt(new Point2D.Double(45, 55), 0);

        assertThat(entities).containsExactly(model);
    }

    @Test
    public void entitiesAt_shouldNotFindA3DModelWhenThePointerRayMissesIt() {
        hitTester.setPointerRay(new Ray(new Point3D(30, 55, 5), new Point3D(1, 0, -1)));

        List<Entity> entities = hitTester.entitiesAt(new Point2D.Double(35, 55), 0);

        assertThat(entities).isEmpty();
    }

    @Test
    public void entitiesAt_shouldIgnoreThePointerRayWhenPickingAnotherPoint() {
        hitTester.setPointerRay(new Ray(new Point3D(30, 55, 5), new Point3D(3, 0, -1)));

        List<Entity> entities = hitTester.entitiesAt(new Point2D.Double(40, 55), 0);

        assertThat(entities).isEmpty();
    }

    /**
     * A 20 × 10 × 5 box with its top at Z0, placed at (50, 50).
     */
    private static MeshModel boxModel() {
        float[] top = {0, 0, 5, 20, 0, 5, 20, 10, 5, 0, 0, 5, 20, 10, 5, 0, 10, 5};
        float[] bottom = {0, 0, 0, 20, 10, 0, 20, 0, 0, 0, 0, 0, 0, 10, 0, 20, 10, 0};
        float[] coordinates = new float[top.length + bottom.length];
        System.arraycopy(top, 0, coordinates, 0, top.length);
        System.arraycopy(bottom, 0, coordinates, top.length, bottom.length);
        MeshModel model = new MeshModel(new StlMesh(coordinates));
        model.setPosition(new Point2D.Double(50, 50));
        return model;
    }
}
