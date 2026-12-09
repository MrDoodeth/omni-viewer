package com.cgvsu.ui.state;

import com.cgvsu.scene.SceneDocument;

import java.util.Objects;

/**
 * Immutable action-availability snapshot for the active scene and workspace lifecycle.
 */
public record SceneUiState(boolean busy, boolean editing, boolean hasModel) {
    public static SceneUiState capture(SceneDocument scene) {
        Objects.requireNonNull(scene, "scene");
        return new SceneUiState(scene.isBusy(), scene.isEditing(), scene.getModel() != null);
    }

    public boolean canLoad() {
        return !busy && !editing;
    }

    public boolean canSave() {
        return canLoad() && hasModel;
    }

    public boolean canTransform() {
        return canLoad() && hasModel;
    }

    public boolean canBeginEditing() {
        return canLoad() && hasModel;
    }

    public boolean canEditGeometry() {
        return editing;
    }
}
