package com.willwinder.ugs.designer.actions;

import com.willwinder.ugs.designer.entities.cuttable.MeshModel;
import com.willwinder.ugs.designer.io.stl.StlMesh;
import com.willwinder.ugs.designer.io.stl.StlTestFiles;
import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertEquals;

public class DepthActionTest {
    private static MeshModel createModel() {
        MeshModel model = new MeshModel(new StlMesh(StlTestFiles.box(0, 0, 0, 20, 10, 4)));
        model.setStartDepth(1);
        model.setDepth(4);
        return model;
    }

    @Test
    public void redo_shouldSetTheDepthFromTheStartDepth() {
        MeshModel model = createModel();
        DepthAction action = new DepthAction(Map.of(model, 4d), Map.of(model, 8d));

        action.redo();

        assertEquals(8, model.getDepth(), 1e-9);
        assertEquals(1, model.getStartDepth(), 1e-9);
        assertEquals(9, model.getTargetDepth(), 1e-9);
    }

    @Test
    public void undo_shouldRestoreTheDepth() {
        MeshModel model = createModel();
        DepthAction action = new DepthAction(Map.of(model, 4d), Map.of(model, 8d));
        action.redo();

        action.undo();

        assertEquals(4, model.getDepth(), 1e-9);
        assertEquals(5, model.getTargetDepth(), 1e-9);
    }
}
