package com.cgvsu.editor;

import com.cgvsu.editing.MeshPicker;
import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.model.Polygon;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MeshEditStateTest {
    private SceneDocument scene() {
        SceneDocument scene = new SceneWorkspace().getActiveDocument();
        Model model = new Model(List.of(new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0)),
                List.of(), List.of(), List.of(new Polygon(List.of(0, 1, 2))));
        scene.installModel(model, Path.of("triangle.obj"), 1);
        return scene;
    }

    @Test
    void selectionAndModeTransitionsAreIndependentOfJavaFx() {
        SceneDocument scene = scene();
        try (MeshEditState edit = new MeshEditState(scene)) {
            var vertex = MeshPicker.Hit.vertex(0);
            edit.select(vertex, false);
            edit.select(MeshPicker.Hit.vertex(1), true);
            assertEquals(2, edit.selectionSize());
            edit.setMode(MeshPicker.Mode.EDGES);
            assertTrue(edit.selected().isEmpty());
            edit.select(null, false);
            assertTrue(edit.selected().isEmpty());
            edit.setXray(true);
            assertTrue(edit.xray());
        }
        assertFalse(scene.isEditing());
    }

    @Test
    void deletionChangesOnlyDraftUntilApply() {
        SceneDocument scene = scene();
        Model live = scene.getModel();
        try (MeshEditState edit = new MeshEditState(scene)) {
            edit.select(MeshPicker.Hit.vertex(0), false);
            assertTrue(edit.deleteSelection());
            assertEquals(2, edit.model().getVertexCount());
            assertEquals(0, edit.model().getPolygonCount());
            assertEquals(3, live.getVertexCount());
            edit.apply();
        }
        assertEquals(2, live.getVertexCount());
        assertEquals(0, live.getPolygonCount());
        assertFalse(scene.isEditing());
    }
}
