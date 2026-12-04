package com.cgvsu.scene;

import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.objreader.ObjReader;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SceneEditingTest {
    private static SceneDocument loaded(SceneWorkspace workspace) {
        SceneDocument scene = workspace.getActiveDocument();
        scene.installModel(ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"), Path.of("a.obj"), 1);
        return scene;
    }

    @Test
    void savingAndEditingAreMutuallyExclusiveAndSceneLocal() {
        SceneWorkspace workspace = new SceneWorkspace();
        SceneDocument first = loaded(workspace);
        Model live = first.getModel();
        try (var edit = first.beginEditing()) {
            assertTrue(first.isEditing());
            assertThrows(IllegalStateException.class, () -> first.beginFileOperation(true));
            assertThrows(IllegalStateException.class, () -> first.beginFileOperation(false));
            assertThrows(IllegalStateException.class, () -> live.setVertex(0, new Vector3f(9, 0, 0)));
            assertThrows(IllegalStateException.class, () -> workspace.close(first));
            edit.getDraft().setVertex(0, new Vector3f(2, 0, 0));
            SceneDocument second = loadedAfterCreate(workspace);
            try (var save = second.beginFileOperation(true)) {
                assertSame(second.getModel(), save.getModelToSave());
            }
            assertFalse(second.isBusy());
        }
        assertFalse(first.isEditing());
        assertEquals(0, live.getVertex(0).x); // close without commit cancels
        var save = first.beginFileOperation(true);
        assertThrows(IllegalStateException.class, first::beginEditing);
        assertThrows(IllegalStateException.class, () -> live.setVertex(0, new Vector3f(9, 0, 0)));
        save.close();
        live.setVertex(0, new Vector3f(3, 0, 0));
        assertEquals(3, live.getVertex(0).x);
    }

    @Test
    void commitIsAtomicAndDetachedDraftDoesNotEscapeIntoLiveModel() {
        SceneDocument scene = loaded(new SceneWorkspace());
        Model live = scene.getModel();
        long revision = live.getRevision();
        var edit = scene.beginEditing();
        Model draft = edit.getDraft();
        draft.setVertex(0, new Vector3f(5, 6, 7));
        assertEquals(0, live.getVertex(0).x);
        edit.commit();
        assertFalse(scene.isEditing());
        assertEquals(5, live.getVertex(0).x);
        assertEquals(revision + 1, live.getRevision());
        draft.setVertex(0, new Vector3f(8, 0, 0));
        assertEquals(5, live.getVertex(0).x);
        assertThrows(IllegalStateException.class, edit::commit);
        assertThrows(IllegalStateException.class, edit::getDraft);
        edit.close();
    }

    @Test
    void errorsAndCancellationReleaseEditLock() {
        SceneDocument scene = loaded(new SceneWorkspace());
        assertThrows(IllegalArgumentException.class, () -> {
            try (var edit = scene.beginEditing()) {
                edit.getDraft().setVertex(0, new Vector3f(Float.NaN, 0, 0));
            }
        });
        assertFalse(scene.isEditing());
        var save = scene.beginFileOperation(true);
        assertThrows(IllegalStateException.class, () -> scene.beginFileOperation(true));
        save.close();
        assertThrows(IllegalStateException.class, save::close);
    }

    @Test
    void replacingModelIsForbiddenDuringEditAndEmptySceneCannotEdit() {
        SceneWorkspace workspace = new SceneWorkspace();
        SceneDocument scene = workspace.getActiveDocument();
        assertThrows(IllegalStateException.class, scene::beginEditing);
        assertThrows(IllegalStateException.class, () -> scene.beginFileOperation(true));
        loaded(workspace);
        Model old = scene.getModel();
        try (var edit = scene.beginEditing()) {
            assertThrows(IllegalStateException.class, () -> scene.installModel(old, Path.of("new.obj"), 1));
            assertSame(old, scene.getModel());
        }
    }

    @Test
    void fileOperationTokenOwnsUpdatesAndCannotBeReused() {
        SceneDocument scene = loaded(new SceneWorkspace());
        Model original = scene.getModel();
        var saving = scene.beginFileOperation(true);
        assertSame(original, saving.getModelToSave());
        assertThrows(IllegalStateException.class,
                () -> scene.installModel(saving, new Model(), Path.of("wrong.obj"), 1));
        assertThrows(IllegalStateException.class,
                () -> scene.installModel(new Model(), Path.of("wrong.obj"), 1));
        saving.close();

        var loading = scene.beginFileOperation(false);
        assertThrows(IllegalStateException.class,
                () -> scene.installModel(saving, new Model(), Path.of("stale.obj"), 1));
        Model replacement = ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3");
        scene.installModel(loading, replacement, Path.of("new.obj"), 1);
        loading.close();
        assertSame(replacement, scene.getModel());
        assertThrows(IllegalStateException.class,
                () -> scene.installModel(loading, original, Path.of("stale.obj"), 1));
    }

    private static SceneDocument loadedAfterCreate(SceneWorkspace workspace) {
        workspace.createScene();
        return loaded(workspace);
    }
}
