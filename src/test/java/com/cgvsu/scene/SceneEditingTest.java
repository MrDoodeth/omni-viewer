package com.cgvsu.scene;

import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.objreader.ObjReader;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SceneEditingTest {
    private SceneDocument loaded() {
        SceneDocument scene = new SceneWorkspace().getActiveDocument();
        scene.installModel(ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"), Path.of("a.obj"), 1);
        return scene;
    }

    @Test
    void cancelDiscardsDraftWithoutLockingLiveGeometry() {
        SceneDocument scene = loaded();
        Model live = scene.getModel();
        try (var edit = scene.beginEditing()) {
            edit.getDraft().setVertex(0, new Vector3f(2, 0, 0));
            assertEquals(0, live.getVertex(0).x);
            live.setVertex(1, new Vector3f(3, 0, 0)); // No geometry leases or locks.
            assertThrows(IllegalStateException.class, scene::beginEditing);
        }
        assertFalse(scene.isEditing());
        assertEquals(0, live.getVertex(0).x);
        assertEquals(3, live.getVertex(1).x);
    }

    @Test
    void commitAppliesDetachedGeometryAndClosesSession() {
        SceneDocument scene = loaded();
        Model live = scene.getModel();
        var edit = scene.beginEditing();
        Model draft = edit.getDraft();
        draft.setVertex(0, new Vector3f(5, 6, 7));
        edit.commit();
        assertSame(live, scene.getModel());
        assertFalse(scene.isEditing());
        assertEquals(5, live.getVertex(0).x);
        draft.setVertex(0, new Vector3f(8, 0, 0));
        assertEquals(5, live.getVertex(0).x);
        assertThrows(IllegalStateException.class, edit::commit);
        assertThrows(IllegalStateException.class, edit::getDraft);
        edit.close();
    }

    @Test
    void editingRequiresLoadedIdleSceneAndPreventsReplacement() {
        SceneDocument scene = new SceneWorkspace().getActiveDocument();
        assertThrows(IllegalStateException.class, scene::beginEditing);
        scene = loaded();
        scene.setBusy(true);
        assertThrows(IllegalStateException.class, scene::beginEditing);
        scene.setBusy(false);
        SceneDocument selected = scene;
        try (var edit = scene.beginEditing()) {
            assertThrows(IllegalStateException.class,
                    () -> selected.installModel(selected.getModel(), Path.of("other.obj"), 1));
        }
    }
}
