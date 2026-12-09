package com.cgvsu.render_engine;

import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import org.junit.jupiter.api.Test;

import javax.vecmath.Vector3f;

import static org.junit.jupiter.api.Assertions.*;

class ViewportFrameTest {
    @Test
    void capturesAndProtectsSharedProjectionContext() {
        SceneDocument scene = new SceneWorkspace().getActiveDocument();
        scene.getTransform().setTranslation(new Vector3f(2, 3, 4));
        ViewportFrame frame = ViewportFrame.capture(scene, null, 800, 400);
        assertNull(frame.model());
        assertEquals(800, frame.width());
        assertEquals(400, frame.height());
        var projection = scene.getCamera().getProjectionMatrix();
        assertEquals(2, projection.m11 / projection.m00, 1e-5);
        var copy = frame.modelViewProjection();
        copy.setIdentity();
        assertNotEquals(1, frame.modelViewProjection().m03);
    }

    @Test
    void zeroSizedViewportKeepsLastValidCameraAspectRatio() {
        SceneDocument scene = new SceneWorkspace().getActiveDocument();
        var projection = scene.getCamera().getProjectionMatrix();
        float verticalScale = projection.m11;
        float horizontalScale = projection.m00;
        assertDoesNotThrow(() -> ViewportFrame.capture(scene, null, 0, 0));
        var after = scene.getCamera().getProjectionMatrix();
        assertEquals(verticalScale, after.m11);
        assertEquals(horizontalScale, after.m00);
    }
}
