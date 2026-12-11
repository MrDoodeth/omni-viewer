package com.cgvsu.render_engine;

import com.cgvsu.math.Matrix4f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ViewportFrameTest {
    @Test
    void capturesProjectionSnapshotATCapture() {
        SceneDocument scene = new SceneWorkspace().getActiveDocument();
        scene.getTransform().setTranslation(new Vector3f(2, 3, 4));
        ViewportFrame frame = ViewportFrame.capture(scene, null, 800, 400);
        assertNull(frame.model());
        assertEquals(800, frame.width());
        assertEquals(400, frame.height());
        var projection = scene.getCamera().getProjectionMatrix();
        assertEquals(2, projection.at(1, 1) / projection.at(0, 0), 1e-5);
        Matrix4f captured = frame.modelViewProjection();
        Matrix4f expected = projection.multiply(scene.getCamera().getViewMatrix())
                .multiply(scene.getTransform().toMatrix());
        assertTrue(expected.approxEquals(captured));
        scene.getTransform().reset();
        scene.getCamera().translate(new Vector3f(2, 0, 0));
        assertTrue(captured.approxEquals(frame.modelViewProjection()));
        assertEquals(2, frame.modelMatrix().at(0, 3));
        assertEquals(new com.cgvsu.math.Vector3f(0, 0, 100), frame.cameraPosition());
    }

    @Test
    void capturesDisplaySettingsAndTextureWithoutLiveUiReferences() {
        var scene = new SceneWorkspace().getActiveDocument();
        scene.installModel(com.cgvsu.objreader.ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"), java.nio.file.Path.of("a.obj"), 1);
        var settings = new com.cgvsu.scene.RenderSettings(true, false, true, 0xabcdef);
        scene.setRenderSettings(settings);
        var texture = new com.cgvsu.scene.TextureData(java.nio.file.Path.of("texture.png"), 1, 1, new int[]{0xffabcdef});
        scene.setTexture(texture);
        var frame = ViewportFrame.capture(scene, scene.getModel(), 800, 400);
        scene.setRenderSettings(com.cgvsu.scene.RenderSettings.DEFAULT);
        scene.removeTexture();
        assertEquals(settings, frame.settings());
        assertSame(texture, frame.texture());
        assertEquals(0xffabcdef, frame.texture().argb(0, 0));
    }

    @Test
    void zeroSizedViewportKeepsLastValidCameraAspectRatio() {
        SceneDocument scene = new SceneWorkspace().getActiveDocument();
        var projection = scene.getCamera().getProjectionMatrix();
        double verticalScale = projection.at(1, 1);
        double horizontalScale = projection.at(0, 0);
        assertDoesNotThrow(() -> ViewportFrame.capture(scene, null, 0, 0));
        var after = scene.getCamera().getProjectionMatrix();
        assertEquals(verticalScale, after.at(1, 1));
        assertEquals(horizontalScale, after.at(0, 0));
    }
}
