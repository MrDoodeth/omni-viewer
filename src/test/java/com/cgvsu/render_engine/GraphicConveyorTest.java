package com.cgvsu.render_engine;

import org.junit.jupiter.api.Test;

import javax.vecmath.Matrix4f;
import javax.vecmath.Vector3f;
import javax.vecmath.Vector4f;

import static com.cgvsu.render_engine.GraphicConveyor.*;
import static org.junit.jupiter.api.Assertions.*;

class GraphicConveyorTest {
    private static final float EPS = 1e-5f;
    private static final Vector3f ONE = new Vector3f(1, 1, 1);
    private static final Vector3f ZERO = new Vector3f();

    private static void assertVector(Vector3f expected, Vector3f actual) {
        assertEquals(expected.x, actual.x, EPS);
        assertEquals(expected.y, actual.y, EPS);
        assertEquals(expected.z, actual.z, EPS);
    }

    @Test
    void identityPreservesPoint() {
        assertVector(new Vector3f(2, -3, 4), multiplyMatrix4ByVector3(rotateScaleTranslate(), new Vector3f(2, -3, 4)));
    }

    @Test
    void translationUsesLastColumnAndDoesNotTranslateDirections() {
        Matrix4f matrix = rotateScaleTranslate(ONE, ZERO, new Vector3f(3, 4, 5));
        assertVector(new Vector3f(4, 6, 8), multiplyMatrix4ByVector3(matrix, new Vector3f(1, 2, 3)));
        Vector4f direction = new Vector4f(1, 2, 3, 0);
        matrix.transform(direction);
        assertEquals(new Vector4f(1, 2, 3, 0), direction);
    }

    @Test
    void supportsNonuniformNegativeAndZeroScale() {
        Matrix4f matrix = rotateScaleTranslate(new Vector3f(2, -3, 0), ZERO, ZERO);
        assertVector(new Vector3f(2, -6, 0), multiplyMatrix4ByVector3(matrix, new Vector3f(1, 2, 3)));
    }

    @Test
    void rotationsFollowBookMatrices() {
        float angle = (float) (Math.PI / 2);
        assertVector(new Vector3f(0, 0, -1), multiplyMatrix4ByVector3(
                rotateScaleTranslate(ONE, new Vector3f(angle, 0, 0), ZERO), new Vector3f(0, 1, 0)));
        assertVector(new Vector3f(1, 0, 0), multiplyMatrix4ByVector3(
                rotateScaleTranslate(ONE, new Vector3f(0, angle, 0), ZERO), new Vector3f(0, 0, 1)));
        assertVector(new Vector3f(0, -1, 0), multiplyMatrix4ByVector3(
                rotateScaleTranslate(ONE, new Vector3f(0, 0, angle), ZERO), new Vector3f(1, 0, 0)));
    }

    @Test
    void scaleThenRotateThenTranslate() {
        Matrix4f matrix = rotateScaleTranslate(new Vector3f(2, 3, 4),
                new Vector3f(0, 0, (float) (Math.PI / 2)), new Vector3f(10, 20, 30));
        assertVector(new Vector3f(16, 18, 42), multiplyMatrix4ByVector3(matrix, new Vector3f(1, 2, 3)));
    }

    @Test
    void combinedRotationsApplyXThenYThenZ() {
        Vector3f angles = new Vector3f(.3f, -.6f, .8f);
        Vector3f point = new Vector3f(2, -3, 4);
        Vector3f expected = multiplyMatrix4ByVector3(rotateScaleTranslate(ONE, new Vector3f(angles.x, 0, 0), ZERO), point);
        expected = multiplyMatrix4ByVector3(rotateScaleTranslate(ONE, new Vector3f(0, angles.y, 0), ZERO), expected);
        expected = multiplyMatrix4ByVector3(rotateScaleTranslate(ONE, new Vector3f(0, 0, angles.z), ZERO), expected);
        assertVector(expected, multiplyMatrix4ByVector3(rotateScaleTranslate(ONE, angles, ZERO), point));
        assertVector(new Vector3f(2, -3, 4), point);
        assertVector(new Vector3f(.3f, -.6f, .8f), angles);
    }

    @Test
    void cameraMapsEyeToOriginAndTargetToPositiveZ() {
        Vector3f eye = new Vector3f(3, 4, 5), target = new Vector3f(-2, 1, 0);
        Matrix4f view = lookAt(eye, target);
        assertVector(ZERO, multiplyMatrix4ByVector3(view, eye));
        Vector3f difference = new Vector3f();
        difference.sub(target, eye);
        assertVector(new Vector3f(0, 0, difference.length()), multiplyMatrix4ByVector3(view, target));
        assertVector(new Vector3f(3, 4, 5), eye);
    }

    @Test
    void projectionMapsNearAndFarToNdcLimits() {
        Matrix4f projection = perspective(1, 2, 1, 100);
        assertVector(new Vector3f(0, 0, -1), multiplyMatrix4ByVector3(projection, new Vector3f(0, 0, 1)));
        assertVector(new Vector3f(0, 0, 1), multiplyMatrix4ByVector3(projection, new Vector3f(0, 0, 100)));
    }

    @Test
    void projectionUsesFullVerticalFovAndWidthOverHeightAspect() {
        Matrix4f projection = perspective((float) (Math.PI / 2), 2, 1, 10);
        assertVector(new Vector3f(1, 1, 1), multiplyMatrix4ByVector3(projection, new Vector3f(20, 10, 10)));
    }

    @Test
    void combinedPipelineEqualsSeparateStages() {
        Matrix4f model = rotateScaleTranslate(new Vector3f(2, 3, 4), new Vector3f(.2f, .3f, .4f), new Vector3f(1, 2, 3));
        Matrix4f view = lookAt(new Vector3f(0, 0, 100), ZERO);
        Matrix4f projection = perspective(1, 1.5f, .1f, 1000);
        Matrix4f combined = new Matrix4f(projection);
        combined.mul(view);
        combined.mul(model);
        Vector3f point = new Vector3f(2, -1, 3);
        assertVector(multiplyMatrix4ByVector3(projection, multiplyMatrix4ByVector3(view,
                multiplyMatrix4ByVector3(model, point))), multiplyMatrix4ByVector3(combined, point));
    }

    @Test
    void rejectsInvalidParametersAndUndefinedProjection() {
        assertThrows(IllegalArgumentException.class, () -> perspective(0, 1, 1, 10));
        assertThrows(IllegalArgumentException.class, () -> perspective(1, 0, 1, 10));
        assertThrows(IllegalArgumentException.class, () -> perspective(1, 1, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> perspective(1, 1, 10, 1));
        assertThrows(IllegalArgumentException.class, () -> lookAt(ZERO, ZERO));
        assertThrows(IllegalArgumentException.class, () -> lookAt(ZERO, new Vector3f(0, 1, 0)));
        assertThrows(IllegalArgumentException.class, () -> rotateScaleTranslate(new Vector3f(Float.NaN, 1, 1), ZERO, ZERO));
        assertThrows(IllegalArgumentException.class, () -> multiplyMatrix4ByVector3(perspective(1, 1, 1, 10), ZERO));
    }

    @Test
    void rendererSkipsUndefinedAndBehindCameraProjections() {
        Matrix4f projection = perspective(1, 1, .1f, 100);
        assertNull(RenderEngine.projectVertex(projection, ZERO, 101, 51));
        assertNull(RenderEngine.projectVertex(projection, new Vector3f(0, 0, -1), 101, 51));
        var center = RenderEngine.projectVertex(projection, new Vector3f(0, 0, 1), 101, 51);
        assertNotNull(center);
        assertEquals(50, center.x, EPS);
        assertEquals(25, center.y, EPS);
    }

    @Test
    void existingCameraKeepsItsScreenOrientation() {
        Matrix4f pipeline = perspective(1, 2, .01f, 100000);
        pipeline.mul(lookAt(new Vector3f(0, 0, 100), ZERO));
        // The original +Z-positioned camera looks towards -Z: world +X is screen-left.
        var origin = RenderEngine.projectVertex(pipeline, ZERO, 1001, 501);
        var right = RenderEngine.projectVertex(pipeline, new Vector3f(10, 0, 0), 1001, 501);
        var up = RenderEngine.projectVertex(pipeline, new Vector3f(0, 10, 0), 1001, 501);
        assertNotNull(origin);
        assertNotNull(right);
        assertNotNull(up);
        assertEquals(500, origin.x, EPS);
        assertEquals(250, origin.y, EPS);
        float expectedOffset = (float) (25 / Math.tan(.5));
        assertEquals(500 - expectedOffset, right.x, 1e-4f);
        assertEquals(250 - expectedOffset, up.y, 1e-4f);
    }
}
