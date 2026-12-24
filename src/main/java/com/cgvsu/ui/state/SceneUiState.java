package com.cgvsu.ui.state;

import com.cgvsu.scene.SceneModel;

/**
 * Immutable action-availability snapshot for the active model.
 */
public record SceneUiState(boolean busy, boolean editing, boolean hasModel) {
    public static SceneUiState capture(SceneModel scene) {
        if (scene == null) return new SceneUiState(false, false, false);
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
