package com.cgvsu.render_engine;

import org.junit.jupiter.api.Test;

import javax.vecmath.Vector3f;

import static org.junit.jupiter.api.Assertions.*;

class CameraNavigationTest {
    private static Camera camera() {
        return new Camera(new Vector3f(0, 0, 5), new Vector3f(0, 0, 0), 1, 1, .01f, 1000);
    }

    @Test
    void movementIsRelativeToViewAndMovesEyeAndTargetTogether() {
        Camera camera = camera();
        CameraNavigation.move(camera, 1, 0, 0, 2);
        assertEquals(new Vector3f(0, 0, 3), camera.getPosition());
        assertEquals(new Vector3f(0, 0, -2), camera.getTarget());
        CameraNavigation.move(camera, 0, 1, 0, 1);
        assertEquals(new Vector3f(-1, 0, 3), camera.getPosition());
        CameraNavigation.move(camera, 0, 0, 1, 1);
        assertEquals(new Vector3f(-1, 1, 3), camera.getPosition());
        GraphicConveyor.lookAt(camera.getPosition(), camera.getTarget());
    }

    @Test
    void diagonalMovementIsNotFasterAndZeroInputDoesNothing() {
        Camera camera = camera();
        CameraNavigation.move(camera, 1, 1, 0, 2);
        Vector3f delta = camera.getPosition();
        delta.sub(new Vector3f(0, 0, 5));
        assertEquals(2, delta.length(), 1e-5);
        Vector3f position = camera.getPosition();
        CameraNavigation.move(camera, 0, 0, 0, 2);
        assertEquals(position, camera.getPosition());
    }

    @Test
    void rotationPreservesEyeAndDistanceAndClampsPitch() {
        Camera camera = camera();
        CameraNavigation.rotate(camera, Math.PI / 2, 0);
        assertEquals(new Vector3f(0, 0, 5), camera.getPosition());
        assertEquals(-5, camera.getTarget().x, 1e-5);
        assertEquals(5, camera.getTarget().z, 1e-5);
        CameraNavigation.rotate(camera, 0, 1000);
        GraphicConveyor.lookAt(camera.getPosition(), camera.getTarget());
        Vector3f direction = camera.getTarget();
        direction.sub(camera.getPosition());
        assertEquals(5, direction.length(), 1e-5);
        assertTrue(direction.y > 0);
        CameraNavigation.rotate(camera, 0, -2000);
        GraphicConveyor.lookAt(camera.getPosition(), camera.getTarget());
        assertTrue(camera.getTarget().y < camera.getPosition().y);
    }

    @Test
    void timeScaledMovementIsEquivalentAcrossFrameRates() {
        Camera once = camera(), repeated = camera();
        CameraNavigation.move(once, 1, 0, 0, 1);
        for (int i = 0; i < 10; i++) CameraNavigation.move(repeated, 1, 0, 0, .1f);
        assertEquals(once.getPosition().z, repeated.getPosition().z, 1e-5);
        assertEquals(once.getTarget().z, repeated.getTarget().z, 1e-5);
    }

    @Test
    void cameraRejectsInvalidPoseAndDoesNotExposeMutableVectors() {
        Vector3f position = new Vector3f(0, 0, 5), target = new Vector3f();
        Camera camera = new Camera(position, target, 1, 1, .1f, 100);
        position.z = 0;
        target.y = 99;
        camera.getPosition().z = 0;
        camera.getTarget().x = 99;
        assertEquals(new Vector3f(0, 0, 5), camera.getPosition());
        assertEquals(new Vector3f(), camera.getTarget());
        assertThrows(IllegalArgumentException.class, () -> camera.setPosition(new Vector3f()));
        assertThrows(IllegalArgumentException.class, () -> camera.setTarget(new Vector3f(0, 0, 5)));
        assertThrows(IllegalArgumentException.class, () -> camera.setPose(new Vector3f(), new Vector3f(0, 1, 0)));
        assertThrows(IllegalArgumentException.class, () -> camera.setPosition(new Vector3f(Float.NaN, 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> camera.setAspectRatio(0));
        assertEquals(new Vector3f(0, 0, 5), camera.getPosition());
        assertEquals(new Vector3f(), camera.getTarget());
    }
}
