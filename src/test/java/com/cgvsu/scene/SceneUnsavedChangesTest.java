package com.cgvsu.scene;

import com.cgvsu.editor.MeshEditState;
import com.cgvsu.editor.MeshPicker;
import com.cgvsu.objreader.ObjReader;
import org.junit.jupiter.api.Test;

import javax.vecmath.Vector3f;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SceneUnsavedChangesTest {
    private SceneDocument loaded() {
        SceneDocument scene = new SceneWorkspace().getActiveDocument();
        scene.installModel(ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"), Path.of("model.obj"), 1);
        return scene;
    }

    @Test
    void loadingAndCameraMovementDoNotCreateUnsavedChanges() {
        assertFalse(new SceneWorkspace().getActiveDocument().hasUnsavedChanges());
        SceneDocument scene = loaded();
        assertFalse(scene.hasUnsavedChanges());
        scene.getCamera().translate(new Vector3f(1, 2, 3));
        assertFalse(scene.hasUnsavedChanges());
    }

    @Test
    void scaleRotationAndTranslationAreTrackedAndReturningToBaselineIsClean() {
        SceneDocument scene = loaded();
        scene.getTransform().setScale(new Vector3f(2, 1, 1));
        assertTrue(scene.hasUnsavedChanges());
        scene.getTransform().reset();
        assertFalse(scene.hasUnsavedChanges());
        scene.getTransform().setRotation(new Vector3f(0, .5f, 0));
        assertTrue(scene.hasUnsavedChanges());
        scene.getTransform().reset();
        scene.getTransform().setTranslation(new Vector3f(1, 2, 3));
        assertTrue(scene.hasUnsavedChanges());
        scene.getTransform().reset();
        assertFalse(scene.hasUnsavedChanges());
    }

    @Test
    void cancelledAndUnchangedDraftsStayCleanButAppliedDeletionIsDirty() {
        SceneDocument scene = loaded();
        try (MeshEditState edit = new MeshEditState(scene)) {
            edit.select(MeshPicker.Hit.face(0), false);
            edit.deleteSelection();
        }
        assertFalse(scene.hasUnsavedChanges());
        try (MeshEditState edit = new MeshEditState(scene)) {
            edit.apply();
        }
        assertFalse(scene.hasUnsavedChanges());
        try (MeshEditState edit = new MeshEditState(scene)) {
            edit.select(MeshPicker.Hit.face(0), false);
            edit.deleteSelection();
            edit.apply();
        }
        assertTrue(scene.hasUnsavedChanges());
    }

    @Test
    void exportBaselineTracksOnlyTheWrittenStateAndCopiesTheMatrix() {
        SceneDocument scene = loaded();
        scene.getTransform().setTranslation(new Vector3f(3, 0, 0));
        var matrix = scene.getTransform().toMatrix();
        long revision = scene.getModel().getRevision();
        scene.markExported(revision, matrix);
        assertFalse(scene.hasUnsavedChanges());
        matrix.setZero();
        assertFalse(scene.hasUnsavedChanges());
        scene.getTransform().setTranslation(new Vector3f(4, 0, 0));
        assertTrue(scene.hasUnsavedChanges());
        scene.getModel().setVertex(0, new com.cgvsu.math.Vector3f(9, 0, 0));
        scene.markExported(revision, scene.getTransform().toMatrix());
        assertTrue(scene.hasUnsavedChanges());
    }

    @Test
    void successfulReplacementStartsCleanButFailedReplacementPreservesDirtyState() {
        SceneDocument scene = loaded();
        scene.getTransform().setTranslation(new Vector3f(1, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> scene.installModel(new com.cgvsu.model.Model(), Path.of("bad.obj"), 1));
        assertTrue(scene.hasUnsavedChanges());
        scene.installModel(loaded().getModel(), Path.of("new.obj"), 1);
        assertFalse(scene.hasUnsavedChanges());
    }
}
