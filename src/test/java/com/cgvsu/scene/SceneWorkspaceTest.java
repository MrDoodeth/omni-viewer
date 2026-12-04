package com.cgvsu.scene;

import com.cgvsu.model.Model;
import com.cgvsu.objreader.ObjReader;
import org.junit.jupiter.api.Test;

import javax.vecmath.Vector3f;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SceneWorkspaceTest {
    private static Model triangle() {
        return ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3");
    }

    @Test
    void startsWithAnActiveEmptyScene() {
        SceneWorkspace workspace = new SceneWorkspace();
        assertEquals(1, workspace.getDocuments().size());
        SceneDocument scene = workspace.getActiveDocument();
        assertSame(scene, workspace.getDocuments().getFirst());
        assertNull(scene.getModel());
        assertNull(scene.getModelPath());
        assertEquals("Scene 1", scene.getName());
        assertFalse(scene.isBusy());
    }

    @Test
    void documentsHaveIndependentCamerasTransformsModelsAndPaths() {
        SceneWorkspace workspace = new SceneWorkspace();
        SceneDocument first = workspace.getActiveDocument();
        first.installModel(triangle(), Path.of("first.obj"), 1);
        first.getCamera().movePosition(new Vector3f(1, 2, 3));
        Vector3f position = new Vector3f(first.getCamera().getPosition());
        first.getTransform().setTranslation(new Vector3f(4, 5, 6));

        SceneDocument second = workspace.createScene();
        assertNotSame(first.getCamera(), second.getCamera());
        assertNotSame(first.getTransform(), second.getTransform());
        assertNull(second.getModel());
        assertNull(second.getModelPath());
        assertEquals(new Vector3f(), second.getTransform().getTranslation());
        second.installModel(triangle(), Path.of("second.obj"), 2);
        second.getModel().setVertex(0, new com.cgvsu.math.Vector3f(42, 0, 0));
        second.getCamera().movePosition(new Vector3f(-3, 0, 0));
        second.getTransform().setScale(new Vector3f(2, 2, 2));

        workspace.select(first);
        assertEquals(position, first.getCamera().getPosition());
        assertEquals(new Vector3f(4, 5, 6), first.getTransform().getTranslation());
        assertEquals(new Vector3f(1, 1, 1), first.getTransform().getScale());
        assertEquals(0, first.getModel().getVertex(0).x);
        assertEquals(Path.of("first.obj").toAbsolutePath(), first.getModelPath());
    }

    @Test
    void replacingGeometryResetsOnlyTheOwningDocumentTransform() {
        SceneWorkspace workspace = new SceneWorkspace();
        SceneDocument first = workspace.getActiveDocument();
        SceneDocument second = workspace.createScene();
        first.getTransform().setTranslation(new Vector3f(1, 2, 3));
        second.getTransform().setTranslation(new Vector3f(4, 5, 6));
        first.installModel(triangle(), Path.of("loaded.obj"), 1);
        assertEquals(new Vector3f(), first.getTransform().getTranslation());
        assertEquals(new Vector3f(4, 5, 6), second.getTransform().getTranslation());
        assertSame(second, workspace.getActiveDocument());
    }

    @Test
    void failedInstallPreservesThePreviousDocumentState() {
        SceneDocument scene = new SceneWorkspace().getActiveDocument();
        Model original = triangle();
        scene.installModel(original, Path.of("original.obj"), 1);
        Vector3f position = new Vector3f(scene.getCamera().getPosition());
        scene.getTransform().setTranslation(new Vector3f(1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> scene.installModel(new Model(), Path.of("bad.obj"), 1));
        assertSame(original, scene.getModel());
        assertEquals(Path.of("original.obj").toAbsolutePath(), scene.getModelPath());
        assertEquals(position, scene.getCamera().getPosition());
        assertEquals(new Vector3f(1, 0, 0), scene.getTransform().getTranslation());
    }

    @Test
    void closingActiveSceneSelectsNeighbourWithoutResettingIt() {
        SceneWorkspace workspace = new SceneWorkspace();
        SceneDocument first = workspace.getActiveDocument();
        SceneDocument second = workspace.createScene();
        SceneDocument third = workspace.createScene();
        first.getCamera().movePosition(new Vector3f(7, 0, 0));
        workspace.select(second);
        workspace.close(second);
        assertSame(third, workspace.getActiveDocument());
        workspace.close(third);
        assertSame(first, workspace.getActiveDocument());
        assertEquals(7, first.getCamera().getPosition().x);
    }

    @Test
    void closingInactiveSceneDoesNotChangeSelection() {
        SceneWorkspace workspace = new SceneWorkspace();
        SceneDocument first = workspace.getActiveDocument();
        SceneDocument second = workspace.createScene();
        workspace.close(first);
        assertSame(second, workspace.getActiveDocument());
    }

    @Test
    void lastSceneCannotBeClosedOrReplaced() {
        SceneWorkspace workspace = new SceneWorkspace();
        SceneDocument original = workspace.getActiveDocument();
        assertThrows(IllegalStateException.class, () -> workspace.close(original));
        assertEquals(1, workspace.getDocuments().size());
        assertSame(original, workspace.getActiveDocument());
        assertEquals("Scene 1", workspace.getActiveDocument().getName());
        assertNull(workspace.getActiveDocument().getModel());
    }

    @Test
    void fileOperationsAreIndependentAndBusyScenesCannotBeClosed() {
        SceneWorkspace workspace = new SceneWorkspace();
        SceneDocument first = workspace.getActiveDocument();
        SceneDocument second = workspace.createScene();
        var operation = first.beginFileOperation(false);
        assertFalse(second.isBusy());
        assertThrows(IllegalStateException.class, () -> first.beginFileOperation(false));
        assertThrows(IllegalStateException.class, () -> workspace.close(first));
        assertSame(second, workspace.getActiveDocument());
        operation.close();
        workspace.close(first);
        assertFalse(workspace.contains(first));
    }

    @Test
    void rejectsForeignDocumentsAndDoesNotExposeMutableCollection() {
        SceneWorkspace workspace = new SceneWorkspace();
        SceneDocument foreign = new SceneWorkspace().getActiveDocument();
        assertThrows(IllegalArgumentException.class, () -> workspace.select(foreign));
        assertThrows(IllegalArgumentException.class, () -> workspace.close(foreign));
        assertThrows(UnsupportedOperationException.class, () -> workspace.getDocuments().clear());
    }

    @Test
    void rejectsSavingPathForAnEmptySceneAndInvalidFraming() {
        SceneDocument scene = new SceneWorkspace().getActiveDocument();
        assertThrows(IllegalStateException.class, () -> scene.setModelPath(Path.of("empty.obj")));
        assertThrows(IllegalArgumentException.class, () -> scene.installModel(triangle(), Path.of("bad.obj"), 0));
        Model large = triangle();
        large.setVertex(0, new com.cgvsu.math.Vector3f(Float.MAX_VALUE, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> scene.installModel(large, Path.of("large.obj"), 1));
        assertNull(scene.getModel());
    }
}
