package com.cgvsu.scene;

import com.cgvsu.render_engine.Camera;

import java.util.Objects;

/**
 * Stable camera entry owned by one document; the pose itself remains editable.
 */
public record SceneCamera(String name, Camera camera) {
    public SceneCamera {
        Objects.requireNonNull(name);
        Objects.requireNonNull(camera);
    }

    @Override
    public String toString() {
        return name;
    }
}
