package com.cgvsu.scene;

import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.objreader.ObjReader;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SceneDocumentTest {
    private Model triangle() {
        return ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3");
    }

    private SceneModel add(SceneDocument scene) {
        return scene.addModel(triangle(), Path.of("model.obj"), 1);
    }

    @Test
    void startsEmptyWithOneCameraAndCameraLight() {
        var scene = new SceneDocument();
        assertTrue(scene.getModels().isEmpty());
        assertNull(scene.getActiveModel());
        assertEquals(1, scene.getCameras().size());
        assertEquals(1, scene.getLights().size());
        assertTrue(scene.getLights().getFirst().isFollowCamera());
    }

    @Test
    void modelsHaveIndependentGeometryTransformsPathsAndVisibility() {
        var scene = new SceneDocument();
        var first = add(scene);
        first.getTransform().setTranslation(new Vector3f(4, 5, 6));
        first.setVisible(false);
        var second = scene.addModel(triangle(), Path.of("second.obj"), 1);
        second.getModel().setVertex(0, new Vector3f(42, 0, 0));
        assertSame(second, scene.getActiveModel());
        scene.selectModel(first);
        assertEquals(0, first.getModel().getVertex(0).x);
        assertEquals(new Vector3f(4, 5, 6), first.getTransform().getTranslation());
        assertEquals(Vector3f.zero(), second.getTransform().getTranslation());
        assertTrue(second.isVisible());
        assertEquals(Path.of("second.obj").toAbsolutePath(), second.getModelPath());
    }

    @Test
    void onlyFirstImportFramesTheSharedCamera() {
        var scene = new SceneDocument();
        add(scene);
        scene.getCamera().translate(new Vector3f(7, 0, 0));
        var position = scene.getCamera().getPosition();
        add(scene);
        assertEquals(position, scene.getCamera().getPosition());
    }

    @Test
    void removingActiveModelSelectsNeighbourAndLastCanBeRemoved() {
        var scene = new SceneDocument();
        var first = add(scene);
        var second = add(scene);
        var third = add(scene);
        var position = scene.getCamera().getPosition();
        scene.selectModel(second);
        scene.removeModel(second);
        assertSame(third, scene.getActiveModel());
        scene.removeModel(third);
        assertSame(first, scene.getActiveModel());
        scene.removeModel(first);
        assertNull(scene.getActiveModel());
        assertTrue(scene.getModels().isEmpty());
        assertEquals(position, scene.getCamera().getPosition());
    }

    @Test
    void removingInactiveBusyModelDoesNotChangeSelection() {
        var scene = new SceneDocument();
        var first = add(scene);
        var second = add(scene);
        first.setBusy(true);
        assertFalse(second.isBusy());
        scene.removeModel(first);
        assertSame(second, scene.getActiveModel());
        assertFalse(scene.contains(first));
    }

    @Test
    void selectionKeepsIndependentOpenDrafts() {
        var scene = new SceneDocument();
        var first = add(scene);
        var second = add(scene);
        try (var a = first.beginEditing(); var b = second.beginEditing()) {
            a.getDraft().setVertex(0, new Vector3f(3, 0, 0));
            b.getDraft().setVertex(0, new Vector3f(4, 0, 0));
            scene.selectModel(first);
            assertEquals(3, a.getDraft().getVertex(0).x);
            assertEquals(4, b.getDraft().getVertex(0).x);
            assertEquals(0, first.getModel().getVertex(0).x);
            assertThrows(IllegalStateException.class, () -> scene.removeModel(first));
        }
    }

    @Test
    void rejectsForeignModelsAndCollectionsAreReadOnly() {
        var scene = new SceneDocument();
        var foreign = add(new SceneDocument());
        assertThrows(IllegalArgumentException.class, () -> scene.selectModel(foreign));
        assertThrows(IllegalArgumentException.class, () -> scene.removeModel(foreign));
        assertThrows(UnsupportedOperationException.class, () -> scene.getModels().clear());
    }

    @Test
    void failedFirstImportLeavesSceneAndCameraUntouched() {
        var scene = new SceneDocument();
        var position = scene.getCamera().getPosition();
        assertThrows(IllegalArgumentException.class, () -> scene.addModel(new Model(), Path.of("bad.obj"), 1));
        assertThrows(IllegalArgumentException.class, () -> scene.addModel(triangle(), Path.of("bad.obj"), 0));
        Model large = triangle();
        large.setVertex(0, new Vector3f(Double.MAX_VALUE, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> scene.addModel(large, Path.of("large.obj"), 1));
        assertTrue(scene.getModels().isEmpty());
        assertEquals(position, scene.getCamera().getPosition());
    }

    @Test
    void removingObjectsDoesNotReuseNamesOrRemoveSceneResources() {
        var scene = new SceneDocument();
        var first = add(scene);
        scene.removeModel(first);
        assertEquals("Model 2", add(scene).getName());
        assertEquals(1, scene.getCameras().size());
        assertEquals(1, scene.getLights().size());
    }

    @Test
    void lightsCanAllBeRemovedAndNewLightsAreIndependent() {
        var scene = new SceneDocument();
        var first = scene.getLights().getFirst();
        var second = scene.addLight();
        second.setColorRgb(0xff0000);
        second.setIntensity(2);
        assertEquals(0xffffff, first.getColorRgb());
        assertEquals(1, first.getIntensity());
        scene.removeLight(first);
        scene.removeLight(second);
        assertTrue(scene.getLights().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> scene.removeLight(first));
        assertThrows(UnsupportedOperationException.class, () -> scene.getLights().clear());
        assertThrows(IllegalArgumentException.class, () -> second.setIntensity(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> second.setIntensity(-1));
        assertThrows(IllegalArgumentException.class, () -> second.setColorRgb(0xff000000));
    }
}
