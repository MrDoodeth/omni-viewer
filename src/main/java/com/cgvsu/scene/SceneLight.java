package com.cgvsu.scene;

import com.cgvsu.math.Vector3f;

import java.util.Objects;

/**
 * RGB point light. No shadows or distance attenuation; intensity is independent of model units.
 */
public final class SceneLight {
    private final String name;
    private Vector3f position;
    private int colorRgb = 0xffffff;
    private double intensity = 1;
    private boolean enabled = true;
    private boolean followCamera;

    public SceneLight(String name, Vector3f position) {
        this.name = Objects.requireNonNull(name);
        setPosition(position);
    }

    public Vector3f getPosition() {
        return position;
    }

    public void setPosition(Vector3f value) {
        Vector3f.throwIfNonFinite(value, "Light position");
        position = value;
    }

    public int getColorRgb() {
        return colorRgb;
    }

    public void setColorRgb(int value) {
        if ((value & 0xff000000) != 0) throw new IllegalArgumentException("Expected RGB color.");
        colorRgb = value;
    }

    public double getIntensity() {
        return intensity;
    }

    public void setIntensity(double value) {
        if (!Double.isFinite(value) || value < 0 || value > 10)
            throw new IllegalArgumentException("Light intensity must be between 0 and 10.");
        intensity = value;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean value) {
        enabled = value;
    }

    public boolean isFollowCamera() {
        return followCamera;
    }

    public void setFollowCamera(boolean value) {
        followCamera = value;
    }

    @Override
    public String toString() {
        return name;
    }
}
