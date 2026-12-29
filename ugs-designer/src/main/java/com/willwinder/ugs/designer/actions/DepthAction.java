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

import java.util.Map;

/**
 * Changes how deep 3D models are, see {@link MeshModel#getDepth()}. The depths are set on redo and
 * restored on undo.
 *
 * @author Joacim Breiler
 */
public class DepthAction implements UndoableAction {
    private final Map<MeshModel, Double> before;
    private final Map<MeshModel, Double> after;

    /**
     * @param before the depth of each model before the change
     * @param after  the depth of each model after the change
     */
    public DepthAction(Map<MeshModel, Double> before, Map<MeshModel, Double> after) {
        this.before = Map.copyOf(before);
        this.after = Map.copyOf(after);
    }

    @Override
    public void redo() {
        after.forEach(MeshModel::setDepth);
    }

    @Override
    public void undo() {
        before.forEach(MeshModel::setDepth);
    }

    @Override
    public String toString() {
        return "depth";
    }
}
