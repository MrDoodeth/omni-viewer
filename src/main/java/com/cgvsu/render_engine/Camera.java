package com.cgvsu.render_engine;

import javax.vecmath.Matrix4f;
import javax.vecmath.Vector3f;

public class Camera {

    public Camera(
            final Vector3f position,
            final Vector3f target,
            final float fov,
            final float aspectRatio,
            final float nearPlane,
            final float farPlane) {
        setPose(position, target);
        GraphicConveyor.perspective(fov, aspectRatio, nearPlane, farPlane);
        this.fov = fov;
        this.aspectRatio = aspectRatio;
        this.nearPlane = nearPlane;
        this.farPlane = farPlane;
    }

    public void setPosition(final Vector3f position) {
        setPose(position, target);
    }

    public void setTarget(final Vector3f target) {
        setPose(position, target);
    }

    public void setAspectRatio(final float aspectRatio) {
        if (!Float.isFinite(aspectRatio) || aspectRatio <= 0)
            throw new IllegalArgumentException("Invalid aspect ratio.");
        this.aspectRatio = aspectRatio;
    }

    public Vector3f getPosition() {
        return new Vector3f(position);
    }

    public Vector3f getTarget() {
        return new Vector3f(target);
    }

    public void movePosition(final Vector3f translation) {
        Vector3f result = new Vector3f(position);
        result.add(translation);
        setPose(result, target);
    }

    public void moveTarget(final Vector3f translation) {
        Vector3f result = new Vector3f(target);
        result.add(translation);
        setPose(position, result);
    }

    /**
     * Validates the complete pose before replacing either mutable vector.
     */
    public void setPose(Vector3f position, Vector3f target) {
        if (position == null || target == null || !Float.isFinite(position.x) || !Float.isFinite(position.y)
                || !Float.isFinite(position.z) || !Float.isFinite(target.x) || !Float.isFinite(target.y)
                || !Float.isFinite(target.z)) throw new IllegalArgumentException("Camera coordinates must be finite.");
        Vector3f direction = new Vector3f();
        direction.sub(target, position);
        if (!Float.isFinite(direction.lengthSquared()) || direction.lengthSquared() == 0) {
            throw new IllegalArgumentException("Camera direction must have finite nonzero length.");
        }
        GraphicConveyor.lookAt(position, target);
        this.position = new Vector3f(position);
        this.target = new Vector3f(target);
    }

    public void translate(Vector3f translation) {
        Vector3f nextPosition = new Vector3f(position);
        Vector3f nextTarget = new Vector3f(target);
        nextPosition.add(translation);
        nextTarget.add(translation);
        setPose(nextPosition, nextTarget);
    }

    public Matrix4f getViewMatrix() {
        return GraphicConveyor.lookAt(position, target);
    }

    public Matrix4f getProjectionMatrix() {
        return GraphicConveyor.perspective(fov, aspectRatio, nearPlane, farPlane);
    }

    public Camera copy() {
        return new Camera(position, target, fov, aspectRatio, nearPlane, farPlane);
    }

    private Vector3f position;
    private Vector3f target;
    private float fov;
    private float aspectRatio;
    private float nearPlane;
    private float farPlane;
}
