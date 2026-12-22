package com.cgvsu.ui.state;

import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.model.Polygon;
import com.cgvsu.scene.SceneModel;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SceneUiStateTest {
    private SceneModel sceneWithModel() {
        SceneModel scene = new SceneModel("Model 1");
        scene.installModel(new Model(List.of(new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0)),
                List.of(), List.of(), List.of(new Polygon(List.of(0, 1, 2)))), Path.of("triangle.obj"));
        return scene;
    }

    @Test
    void actionAvailabilityIsDerivedFromOneSceneSnapshot() {
        SceneModel empty = null;
        SceneUiState emptyState = SceneUiState.capture(empty);
        assertTrue(emptyState.canLoad());
        assertFalse(emptyState.canSave());
        assertFalse(emptyState.canTransform());
        assertFalse(emptyState.canBeginEditing());

        SceneModel scene = sceneWithModel();
        SceneUiState ready = SceneUiState.capture(scene);
        assertTrue(ready.canLoad());
        assertTrue(ready.canSave());
        assertTrue(ready.canTransform());
        assertTrue(ready.canBeginEditing());

        scene.setBusy(true);
        try {
            SceneUiState busy = SceneUiState.capture(scene);
            assertFalse(busy.canLoad());
            assertFalse(busy.canSave());
            assertFalse(busy.canTransform());
        } finally {
            scene.setBusy(false);
        }

        try (var edit = scene.beginEditing()) {
            SceneUiState editing = SceneUiState.capture(scene);
            assertFalse(editing.canLoad());
            assertFalse(editing.canSave());
            assertTrue(editing.canEditGeometry());
        }
    }
}
