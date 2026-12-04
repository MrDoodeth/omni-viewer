package com.cgvsu.scene;

import com.cgvsu.render_engine.GraphicConveyor;

import javax.vecmath.Matrix4f;
import javax.vecmath.Vector3f;

/**
 * Per-document local-to-world transform. Angles are radians; M = T * Rz * Ry * Rx * S.
 */
public final class ModelTransform {
    private Vector3f scale = new Vector3f(1, 1, 1);
    private Vector3f rotation = new Vector3f();
    private Vector3f translation = new Vector3f();

    public Vector3f getScale() {
        return new Vector3f(scale);
    }

    public Vector3f getRotation() {
        return new Vector3f(rotation);
    }

    public Vector3f getTranslation() {
        return new Vector3f(translation);
    }

    public void setScale(Vector3f value) {
        scale = copyFinite(value);
    }

    public void setRotation(Vector3f value) {
        rotation = copyFinite(value);
    }

    public void setTranslation(Vector3f value) {
        translation = copyFinite(value);
    }

    public Matrix4f toMatrix() {
        return GraphicConveyor.rotateScaleTranslate(scale, rotation, translation);
    }

    public void reset() {
        scale.set(1, 1, 1);
        rotation.set(0, 0, 0);
        translation.set(0, 0, 0);
    }

    private static Vector3f copyFinite(Vector3f value) {
        if (value == null || !Float.isFinite(value.x) || !Float.isFinite(value.y) || !Float.isFinite(value.z)) {
            throw new IllegalArgumentException("Transform coordinates must be finite.");
        }
        return new Vector3f(value);
    }
}
