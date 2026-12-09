package com.cgvsu.render_engine;

import com.cgvsu.math.Vector3f;
import com.cgvsu.objreader.ObjReader;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class RenderStateTrackerTest {
    private static final String TRIANGLE = "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n";

    @Test
    void redrawsOnlyAfterRelevantStateChanges() {
        var workspace = new SceneWorkspace();
        var first = workspace.getActiveDocument();
        var tracker = new RenderStateTracker();
        assertTrue(tracker.needsRender(first, 100, 100));
        tracker.markRendered(first, 100, 100);
        assertFalse(tracker.needsRender(first, 100, 100));
        assertTrue(tracker.needsRender(first, 100.5, 100));
        assertTrue(tracker.needsRender(first, 100, 101));
        first.getCamera().movePosition(new javax.vecmath.Vector3f(1, 0, 0));
        assertTrue(tracker.needsRender(first, 100, 100));
        tracker.markRendered(first, 100, 100);
        first.getCamera().moveTarget(new javax.vecmath.Vector3f(0, 1, 0));
        assertTrue(tracker.needsRender(first, 100, 100));
        tracker.markRendered(first, 100, 100);
        first.getTransform().setTranslation(new javax.vecmath.Vector3f(0, 0, 2));
        assertTrue(tracker.needsRender(first, 100, 100));
        tracker.markRendered(first, 100, 100);
        first.installModel(ObjReader.read(TRIANGLE), Path.of("a.obj"), 1);
        assertTrue(tracker.needsRender(first, 100, 100));
        tracker.markRendered(first, 100, 100);
        first.getModel().setVertex(0, new Vector3f(3, 0, 0));
        assertTrue(tracker.needsRender(first, 100, 100));
        tracker.markRendered(first, 100, 100);
        SceneDocument second = workspace.createScene();
        assertTrue(tracker.needsRender(second, 100, 100));
        tracker.markRendered(second, 100, 100);
        assertTrue(tracker.needsRender(first, 100, 100));
        tracker.invalidate();
        assertTrue(tracker.needsRender(second, 100, 100));
    }

    @Test
    void settingsTextureActiveCameraAndProjectionInvalidateFrame() {
        var scene = new SceneWorkspace().getActiveDocument();
        scene.installModel(ObjReader.read(TRIANGLE), Path.of("a.obj"), 1);
        var tracker = new RenderStateTracker();
        tracker.markRendered(scene, 500, 400);
        scene.addCamera(); // Same pose, different active camera.
        assertTrue(tracker.needsRender(scene, 500, 400));
        tracker.markRendered(scene, 500, 400);
        scene.getCamera().setAspectRatio(2);
        assertTrue(tracker.needsRender(scene, 500, 400));
        tracker.markRendered(scene, 500, 400);
        scene.setRenderSettings(new com.cgvsu.scene.RenderSettings(true, false, false, 0xabcdef));
        assertTrue(tracker.needsRender(scene, 500, 400));
        tracker.markRendered(scene, 500, 400);
        scene.setTexture(new com.cgvsu.scene.TextureData(Path.of("texture.png"), 1, 1, new int[]{0xffabcdef}));
        assertTrue(tracker.needsRender(scene, 500, 400));
        tracker.markRendered(scene, 500, 400);
        scene.removeTexture();
        assertTrue(tracker.needsRender(scene, 500, 400));
    }

    @Test
    void failedGeometryChangeDoesNotTriggerRedraw() {
        var scene = new SceneWorkspace().getActiveDocument();
        scene.installModel(ObjReader.read(TRIANGLE), Path.of("a.obj"), 1);
        var tracker = new RenderStateTracker();
        tracker.markRendered(scene, 500, 400);
        assertThrows(IllegalArgumentException.class, () -> scene.getModel().setVertex(0, new Vector3f(Float.NaN, 0, 0)));
        assertFalse(tracker.needsRender(scene, 500, 400));
    }
}
