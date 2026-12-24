package com.cgvsu.ui;

import com.cgvsu.scene.SceneCamera;
import com.cgvsu.scene.SceneDocument;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;

/**
 * Shared scene cameras, independent of the selected model's display settings.
 */
public final class CamerasPanel {
    @FXML
    private ComboBox<SceneCamera> cameras;
    @FXML
    private Button deleteCamera;
    private SceneDocument scene;
    private Runnable changed;
    private boolean updating;

    void attach(SceneDocument scene, Runnable changed) {
        this.scene = scene;
        this.changed = changed;
        refresh();
    }

    void refresh() {
        updating = true;
        try {
            if (!cameras.getItems().equals(scene.getCameras())) cameras.getItems().setAll(scene.getCameras());
            cameras.getSelectionModel().select(scene.getActiveCamera());
            deleteCamera.setDisable(scene.getCameras().size() == 1);
        } finally {
            updating = false;
        }
    }

    @FXML
    private void onSelectCamera() {
        if (updating || cameras.getValue() == null) return;
        scene.selectCamera(cameras.getValue());
        changed.run();
    }

    @FXML
    private void onAddCamera() {
        scene.addCamera();
        changed.run();
    }

    @FXML
    private void onDeleteCamera() {
        if (deleteCamera.isDisabled()) return;
        scene.removeActiveCamera();
        changed.run();
    }
}
