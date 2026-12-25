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
package com.willwinder.ugs.designer.io.ugsd.v1;

import com.google.gson.annotations.Expose;
import com.willwinder.ugs.designer.entities.Entity;
import com.willwinder.ugs.designer.entities.cuttable.IndexedSides;
import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.entities.cuttable.MeshStrategy;
import com.willwinder.ugs.designer.entities.cuttable.RotaryAxis;
import com.willwinder.ugs.designer.io.stl.StlParser;

import java.util.Base64;

/**
 * A 3D model with the mesh stored as a Base64 encoded binary STL.
 *
 * @author Joacim Breiler
 */
public class EntityMeshV1 extends CuttableEntityV1 {
    @Expose
    private String mesh;

    @Expose
    private double rotationX;

    @Expose
    private double rotationY;

    @Expose
    private double rotationZ;

    @Expose
    private RotaryAxis rotaryAxis = RotaryAxis.NONE;

    @Expose
    private double stockDiameter;

    @Expose
    private boolean roughing;

    @Expose
    private MeshStrategy strategy;

    @Expose
    private IndexedSides indexedSides = IndexedSides.FOUR;

    @Expose
    private double toolReach;

    public EntityMeshV1() {
        super(EntityTypeV1.MESH);
    }

    public void setMesh(byte[] stl) {
        this.mesh = Base64.getEncoder().encodeToString(stl);
    }

    public void setRotation(double rotationX, double rotationY, double rotationZ) {
        this.rotationX = rotationX;
        this.rotationY = rotationY;
        this.rotationZ = rotationZ;
    }

    public void setRotaryAxis(RotaryAxis rotaryAxis) {
        this.rotaryAxis = rotaryAxis;
    }

    public void setStockDiameter(double stockDiameter) {
        this.stockDiameter = stockDiameter;
    }

    public void setRoughing(boolean roughing) {
        this.roughing = roughing;
    }

    public void setStrategy(MeshStrategy strategy) {
        this.strategy = strategy;
    }

    public void setIndexedSides(IndexedSides indexedSides, double toolReach) {
        this.indexedSides = indexedSides;
        this.toolReach = toolReach;
    }

    @Override
    public Entity toInternal() {
        MeshModel model = new MeshModel(new StlParser().parse(Base64.getDecoder().decode(mesh)), rotationX, rotationY, rotationZ);
        applyCommonAttributes(model);
        model.setRoughing(roughing);
        model.setStockDiameter(stockDiameter);
        model.setRotaryAxis(rotaryAxis);
        model.setToolReach(toolReach);
        model.setIndexedSides(indexedSides);
        // Designs saved before there was a strategy only stored whether the model was roughed
        if (strategy != null) {
            model.setStrategy(strategy);
        }
        return model;
    }
}
