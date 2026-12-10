package com.cgvsu.render_engine;

import org.junit.jupiter.api.Test;

import com.cgvsu.math.Vector3f;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CameraTest {
    @Test
    void movesTargetByTranslation() {
        Camera camera = new Camera(new Vector3f(0, 0, 5), new Vector3f(1, 2, 3), 1, 1, .1f, 100);
        camera.moveTarget(new Vector3f(2, -1, 4));
        assertEquals(new Vector3f(3, 1, 7), camera.getTarget());
    }

    @Test
    void translateMovesEyeAndTargetTogetherAcrossTheTargetPoint() {
        Camera camera = new Camera(new Vector3f(0, 0, 5), Vector3f.zero(), 1, 1, .1f, 100);
        // t = target - position: a stepwise translate would momentarily place the eye on the target.
        camera.translate(new Vector3f(0, 0, -5));
        assertEquals(Vector3f.zero(), camera.getPosition());
        assertEquals(new Vector3f(0, 0, -5), camera.getTarget());
    }

    @Test
    void translateMovesEyeAndTargetTogetherThroughUpParallelDirection() {
        Camera camera = new Camera(new Vector3f(0, 0, 5), Vector3f.zero(), 1, 1, .1f, 100);
        // The intermediate view direction (0,1,0) is parallel to world up; the final one is not.
        camera.translate(new Vector3f(0, -1, -5));
        assertEquals(new Vector3f(0, -1, 0), camera.getPosition());
        assertEquals(new Vector3f(0, -1, -5), camera.getTarget());
    }

    @Test
    void mapsViewportCornersAndCenter() {
        var topLeft = GraphicConveyor.vertexToPoint(new Vector3f(-1, 1, 0), 101, 51);
        var bottomRight = GraphicConveyor.vertexToPoint(new Vector3f(1, -1, 0), 101, 51);
        var center = GraphicConveyor.vertexToPoint(new Vector3f(0, 0, 0), 101, 51);
        assertEquals(0, topLeft.x);
        assertEquals(0, topLeft.y);
        assertEquals(100, bottomRight.x);
        assertEquals(50, bottomRight.y);
        assertEquals(50, center.x);
        assertEquals(25, center.y);
    }
}
