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
package com.willwinder.ugs.designer.entities.cuttable;

import com.willwinder.ugs.designer.entities.EntitySetting;
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.ugs.designer.io.stl.StlTestFiles;
import com.willwinder.ugs.designer.model.Size;
import org.junit.Test;

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MeshModelTest {

    private static MeshModel createBox() {
        return new MeshModel(new StlMesh(StlTestFiles.box(0, 0, 0, 20, 10, 4)));
    }

    @Test
    public void constructor_shouldSizeTheModelToItsFootprint() {
        MeshModel model = createBox();

        assertEquals(20, model.getSize().getWidth(), 0.0001);
        assertEquals(10, model.getSize().getHeight(), 0.0001);
        assertEquals(4, model.getTargetDepth(), 0.0001);
        assertEquals(CutType.HEIGHT_MAP, model.getCutType());
    }

    @Test
    public void setRotationX_shouldChangeTheFootprintAndTargetDepth() {
        MeshModel model = createBox();

        model.setRotationX(90);

        assertEquals(20, model.getSize().getWidth(), 0.0001);
        assertEquals(4, model.getSize().getHeight(), 0.0001);
        assertEquals(10, model.getTargetDepth(), 0.0001);
    }

    @Test
    public void setRotationZ_shouldKeepTheCenterOfTheModel() {
        MeshModel model = createBox();
        model.setPosition(new Point2D.Double(100, 50));
        Point2D center = model.getCenter();

        model.setRotationZ(90);

        assertEquals(center.getX(), model.getCenter().getX(), 0.0001);
        assertEquals(center.getY(), model.getCenter().getY(), 0.0001);
        assertEquals(10, model.getSize().getWidth(), 0.0001);
        assertEquals(20, model.getSize().getHeight(), 0.0001);
    }

    @Test
    public void setRotationX_shouldKeepTheScaleOfTheModel() {
        MeshModel model = createBox();
        model.setSize(new Size(40, 20));

        model.setRotationX(90);

        assertEquals(40, model.getSize().getWidth(), 0.0001);
        assertEquals(8, model.getSize().getHeight(), 0.0001);
    }

    @Test
    public void setRotaryAxis_shouldMakeTheStockLargeEnoughForTheModel() {
        MeshModel model = createBox();

        model.setRotaryAxis(RotaryAxis.A);

        // The diagonal of the 10x4 cross section around the rotary axis
        assertEquals(Math.hypot(10, 4), model.getModelDiameter(), 0.0001);
        assertEquals(11, model.getStockDiameter(), 0.0001);
    }

    @Test
    public void setRotaryAxis_shouldNotRoundUpTheStockForAModelThatIsAWholeNumberWide() {
        MeshModel model = new MeshModel(new StlMesh(StlTestFiles.cylinderAlongX(40, 10, 72)));

        model.setRotaryAxis(RotaryAxis.A);

        assertEquals(20, model.getStockDiameter(), 0.0001);
    }

    @Test
    public void setRotaryAxis_shouldMoveTheModelOntoTheRotaryAxis() {
        MeshModel model = createBox();
        model.setPosition(new Point2D.Double(100, 50));

        model.setRotaryAxis(RotaryAxis.B);

        assertEquals(0, model.getCenter().getX(), 0.0001);
        assertEquals(55, model.getCenter().getY(), 0.0001);
    }

    @Test
    public void move_shouldOnlyMoveARotaryModelAlongTheRotaryAxis() {
        MeshModel model = createBox();
        model.setRotaryAxis(RotaryAxis.A);
        Point2D center = model.getCenter();

        model.move(new Point2D.Double(5, 7));

        assertEquals(center.getX() + 5, model.getCenter().getX(), 0.0001);
        assertEquals(0, model.getCenter().getY(), 0.0001);
    }

    @Test
    public void applyTransform_shouldKeepARotaryModelCenteredOnTheRotaryAxis() {
        MeshModel model = createBox();
        model.setRotaryAxis(RotaryAxis.A);

        model.applyTransform(AffineTransform.getScaleInstance(2, 2));

        assertEquals(20, model.getSize().getHeight(), 0.0001);
        assertEquals(0, model.getCenter().getY(), 0.0001);
    }

    @Test
    public void setStrategy_shouldOfferTheIndexedSidesWithAnIndexedFinish() {
        MeshModel model = createBox();
        model.setRotaryAxis(RotaryAxis.A);
        model.setStockDiameter(30);

        model.setStrategy(MeshStrategy.INDEXED_FINISH);

        assertTrue(model.getSettings().contains(EntitySetting.ROTARY_INDEXED_SIDES));
    }

    @Test
    public void setStrategy_shouldOnlyRoughWithTheRoughingStrategy() {
        MeshModel model = createBox();

        model.setStrategy(MeshStrategy.ROUGHING);
        boolean roughing = model.isRoughing();
        model.setStrategy(MeshStrategy.FINISH);

        assertTrue(roughing);
        assertFalse(model.isRoughing());
        assertEquals(Boolean.FALSE, model.getEntitySetting(EntitySetting.ROUGHING).orElseThrow());
    }

    @Test
    public void setRotaryAxis_shouldFallBackToFinishingWithoutARotaryAxis() {
        MeshModel model = createBox();
        model.setRotaryAxis(RotaryAxis.A);
        model.setStrategy(MeshStrategy.INDEXED_FINISH);

        model.setRotaryAxis(RotaryAxis.NONE);

        assertEquals(MeshStrategy.FINISH, model.getStrategy());
    }

    @Test
    public void setStrategy_shouldRoughAndOfferTheIndexedSidesWithAnIndexedRoughing() {
        MeshModel model = createBox();
        model.setRotaryAxis(RotaryAxis.A);

        model.setStrategy(MeshStrategy.INDEXED_ROUGHING);

        assertTrue(model.isRoughing());
        assertTrue(model.getSettings().contains(EntitySetting.ROTARY_INDEXED_SIDES));
    }

    @Test
    public void setRoughing_shouldKeepTheIndexedRoughing() {
        MeshModel model = createBox();
        model.setRotaryAxis(RotaryAxis.A);
        model.setStrategy(MeshStrategy.INDEXED_ROUGHING);

        model.setRoughing(true);

        assertEquals(MeshStrategy.INDEXED_ROUGHING, model.getStrategy());
    }

    @Test
    public void setRotaryAxis_shouldFallBackToRoughingWithoutARotaryAxis() {
        MeshModel model = createBox();
        model.setRotaryAxis(RotaryAxis.A);
        model.setStrategy(MeshStrategy.INDEXED_ROUGHING);

        model.setRotaryAxis(RotaryAxis.NONE);

        assertEquals(MeshStrategy.ROUGHING, model.getStrategy());
    }

    @Test
    public void getPlacedMesh_shouldCenterTheModelOnTheRotaryAxis() {
        MeshModel model = createBox();
        model.setPosition(new Point2D.Double(100, 50));
        model.setRotaryAxis(RotaryAxis.A);

        StlMesh placed = model.getPlacedMesh();

        Rectangle2D.Double bounds = placed.getBounds();
        assertEquals(100, bounds.x, 0.0001);
        assertEquals(20, bounds.width, 0.0001);
        assertEquals(0, bounds.getCenterY(), 0.0001);
        assertEquals(-2, placed.getMinZ(), 0.0001);
        assertEquals(2, placed.getMaxZ(), 0.0001);
    }

    @Test
    public void getPlacedMesh_shouldMakeARotaryModelAsDeepAsFromItsStartDepthToItsTargetDepth() {
        MeshModel model = createBox();
        model.setRotaryAxis(RotaryAxis.A);
        model.setStartDepth(1);
        model.setTargetDepth(9);

        StlMesh placed = model.getPlacedMesh();

        assertEquals(-4, placed.getMinZ(), 0.0001);
        assertEquals(4, placed.getMaxZ(), 0.0001);
    }

    @Test
    public void getPlacedMesh_shouldPlaceTheTopOfTheModelAtTheStartDepth() {
        MeshModel model = createBox();
        model.setStartDepth(1);
        model.setTargetDepth(9);

        StlMesh placed = model.getPlacedMesh();

        assertEquals(-1, placed.getMaxZ(), 0.0001);
        assertEquals(-9, placed.getMinZ(), 0.0001);
    }

    @Test
    public void getSettings_shouldOnlyIncludeTheStockDiameterWithARotaryAxis() {
        MeshModel model = createBox();
        assertFalse(model.getSettings().contains(EntitySetting.ROTARY_STOCK_DIAMETER));

        model.setRotaryAxis(RotaryAxis.B);

        assertTrue(model.getSettings().contains(EntitySetting.ROTARY_STOCK_DIAMETER));
    }

    @Test
    public void copy_shouldKeepTheAlignmentAndRotaryAxis() {
        MeshModel model = createBox();
        model.setRotationX(90);
        model.setRotaryAxis(RotaryAxis.A);
        model.setStockDiameter(30);

        MeshModel copy = (MeshModel) model.copy();

        assertEquals(90, copy.getRotationX(), 0.0001);
        assertEquals(RotaryAxis.A, copy.getRotaryAxis());
        assertEquals(30, copy.getStockDiameter(), 0.0001);
        assertEquals(model.getSize().getWidth(), copy.getSize().getWidth(), 0.0001);
        assertEquals(model.getSize().getHeight(), copy.getSize().getHeight(), 0.0001);
    }
}
