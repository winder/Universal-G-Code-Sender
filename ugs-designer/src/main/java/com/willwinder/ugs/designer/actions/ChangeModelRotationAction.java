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
package com.willwinder.ugs.designer.actions;

import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.entities.cuttable.ModelRotation;

/**
 * Changes how a 3D model is aligned.
 *
 * @author Joacim Breiler
 */
public class ChangeModelRotationAction implements UndoableAction {
    private final MeshModel model;
    private final ModelRotation previousRotation;
    private final ModelRotation newRotation;

    public ChangeModelRotationAction(MeshModel model, ModelRotation previousRotation, ModelRotation newRotation) {
        this.model = model;
        this.previousRotation = previousRotation;
        this.newRotation = newRotation;
    }

    @Override
    public void redo() {
        model.setModelRotation(newRotation);
    }

    @Override
    public void undo() {
        model.setModelRotation(previousRotation);
    }

    @Override
    public String toString() {
        return "rotate 3D model";
    }
}
