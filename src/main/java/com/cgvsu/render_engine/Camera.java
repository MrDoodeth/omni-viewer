package com.cgvsu.render_engine;

import com.cgvsu.math.Matrix4f;
import com.cgvsu.math.Vector3f;

public class Camera {

    private Vector3f position;
    private Vector3f target;
    private final double fov;
    private double aspectRatio;
    private final double nearPlane;
    private final double farPlane;

    public Camera(
            final Vector3f position,
            final Vector3f target,
            final double fov,
            final double aspectRatio,
            final double nearPlane,
            final double farPlane) {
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

    public void setAspectRatio(final double aspectRatio) {
        if (!Double.isFinite(aspectRatio) || aspectRatio <= 0)
            throw new IllegalArgumentException("Invalid aspect ratio.");
        this.aspectRatio = aspectRatio;
    }

    public Vector3f getPosition() {
        return position;
    }

    public Vector3f getTarget() {
        return target;
    }

    public Vector3f getForwardDirection() {
        return target.subtract(position);
    }

    public void movePosition(final Vector3f translation) {
        Vector3f result = position.add(translation);
        setPose(result, target);
    }

    public void moveTarget(final Vector3f translation) {
        Vector3f result = target.add(translation);
        setPose(position, result);
    }

    /**
     * Validates the complete pose before replacing either mutable vector.
     */
    public void setPose(Vector3f position, Vector3f target) {
        Vector3f.throwIfNonFinite(position, "Position");
        Vector3f.throwIfNonFinite(target, "Target");
        Vector3f direction = target.subtract(position);
        if (!Double.isFinite(direction.lengthSquared()) || direction.lengthSquared() == 0) {
            throw new IllegalArgumentException("Camera direction must have finite nonzero length.");
        }
        if (new Vector3f(0, 1, 0).cross(direction.normalize()).lengthSquared() < 1e-12f)
            throw new IllegalArgumentException("Up must not be parallel to the view direction.");
        this.position = position;
        this.target = target;
    }

    public void translate(Vector3f translation) {
        Vector3f nextPosition = position.add(translation);
        Vector3f nextTarget = target.add(translation);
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

}
