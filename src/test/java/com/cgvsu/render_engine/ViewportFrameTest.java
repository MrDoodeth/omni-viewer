package com.cgvsu.render_engine;

import com.cgvsu.math.Matrix4f;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import org.junit.jupiter.api.Test;

import com.cgvsu.math.Vector3f;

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
        Matrix4f expected = projection
                .multiply(scene.getCamera().getViewMatrix())
                .multiply(scene.getTransform().toMatrix());
        assertTrue(expected.approxEquals(captured));

        scene.getTransform().setTranslation(new Vector3f(9, 9, 9));
        assertTrue(captured.approxEquals(frame.modelViewProjection()));
    }

    @Test
    void zeroSizedViewportKeepsLastValidCameraAspectRatio() {
        SceneDocument scene = new SceneWorkspace().getActiveDocument();
        var projection = scene.getCamera().getProjectionMatrix();
        float verticalScale = projection.at(1, 1);
        float horizontalScale = projection.at(0, 0);
        assertDoesNotThrow(() -> ViewportFrame.capture(scene, null, 0, 0));
        var after = scene.getCamera().getProjectionMatrix();
        assertEquals(verticalScale, after.at(1, 1));
        assertEquals(horizontalScale, after.at(0, 0));
    }
}
