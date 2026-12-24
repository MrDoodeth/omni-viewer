package com.cgvsu.render_engine;

import com.cgvsu.math.Matrix4f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneModel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ViewportFrameTest {
    @Test
    void capturesProjectionSnapshotATCapture() {
        SceneDocument scene = new SceneDocument();
        SceneModel object = new SceneModel("Model");
        object.getTransform().setTranslation(new Vector3f(2, 3, 4));
        ViewportFrame frame = ViewportFrame.capture(scene, object, null, 800, 400);
        assertNull(frame.model());
        assertEquals(800, frame.width());
        assertEquals(400, frame.height());
        var projection = scene.getCamera().getProjectionMatrix();
        assertEquals(2, projection.at(1, 1) / projection.at(0, 0), 1e-5);
        Matrix4f captured = frame.modelViewProjection();
        Matrix4f expected = projection.multiply(scene.getCamera().getViewMatrix())
                .multiply(object.getTransform().toMatrix());
        assertTrue(expected.approxEquals(captured));
        object.getTransform().reset();
        scene.getCamera().translate(new Vector3f(2, 0, 0));
        assertTrue(captured.approxEquals(frame.modelViewProjection()));
        assertEquals(2, frame.modelMatrix().at(0, 3));
        assertEquals(new com.cgvsu.math.Vector3f(0, 0, 100), frame.cameraPosition());
    }

    @Test
    void capturesDisplaySettingsAndTextureWithoutLiveUiReferences() {
        var scene = new SceneDocument();
        var object = scene.addModel(com.cgvsu.objreader.ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"), java.nio.file.Path.of("a.obj"), 1);
        var settings = new com.cgvsu.scene.RenderSettings(true, false, true, 0xabcdef);
        object.setRenderSettings(settings);
        var texture = new com.cgvsu.scene.TextureData(java.nio.file.Path.of("texture.png"), 1, 1, new int[]{0xffabcdef});
        object.setTexture(texture);
        var frame = ViewportFrame.capture(scene, object, object.getModel(), 800, 400);
        object.setRenderSettings(com.cgvsu.scene.RenderSettings.DEFAULT);
        object.removeTexture();
        assertEquals(settings, frame.settings());
        assertSame(texture, frame.texture());
        assertEquals(0xffabcdef, frame.texture().argb(0, 0));
    }

    @Test
    void zeroSizedViewportKeepsLastValidCameraAspectRatio() {
        SceneDocument scene = new SceneDocument();
        var projection = scene.getCamera().getProjectionMatrix();
        double verticalScale = projection.at(1, 1);
        double horizontalScale = projection.at(0, 0);
        assertDoesNotThrow(() -> ViewportFrame.capture(scene, new SceneModel("Model"), null, 0, 0));
        var after = scene.getCamera().getProjectionMatrix();
        assertEquals(verticalScale, after.at(1, 1));
        assertEquals(horizontalScale, after.at(0, 0));
    }

    @Test
    void capturesEnabledColoredLightsWithoutRetainingMutableSettings() {
        var scene = new SceneDocument();
        var object = new SceneModel("Object");
        var following = scene.getLights().getFirst();
        var fixed = scene.addLight();
        fixed.setPosition(new Vector3f(1, 2, 3));
        fixed.setColorRgb(0xff0000);
        var disabled = scene.addLight();
        disabled.setEnabled(false);
        var frame = ViewportFrame.capture(scene, object, null, 100, 100);
        assertEquals(2, frame.lights().size());
        assertEquals(frame.cameraPosition(), frame.lights().getFirst().position());
        assertEquals(0xff0000, frame.lights().getLast().colorRgb());
        fixed.setPosition(new Vector3f(4, 5, 6));
        fixed.setColorRgb(0x0000ff);
        scene.getCamera().translate(new Vector3f(10, 0, 0));
        var next = ViewportFrame.capture(scene, object, null, 100, 100);
        assertEquals(new Vector3f(1, 2, 3), frame.lights().getLast().position());
        assertEquals(new Vector3f(4, 5, 6), next.lights().getLast().position());
        assertNotEquals(frame.lights().getFirst().position(), next.lights().getFirst().position());
        assertTrue(following.isFollowCamera());
    }
}
