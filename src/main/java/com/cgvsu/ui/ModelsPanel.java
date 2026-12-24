package com.cgvsu.ui;

import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneModel;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;

/**
 * Selection and visibility of objects; does not own scene data.
 */
public final class ModelsPanel {
    @FXML
    private ListView<SceneModel> models;
    @FXML
    private CheckBox visible;
    @FXML
    private Button addModel;
    @FXML
    private Button removeModel;
    private SceneDocument scene;
    private Runnable changed;
    private Runnable add;
    private Runnable remove;
    private boolean updating;

    @FXML
    private void initialize() {
        models.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(SceneModel item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getDisplayName()
                        + (item.hasUnsavedChanges() || item.isEditing() ? " *" : "")
                        + (item.isVisible() ? "" : " (hidden)"));
            }
        });
        models.getSelectionModel().selectedItemProperty().addListener((o, old, selected) -> {
            if (updating || selected == null) return;
            scene.selectModel(selected);
            changed.run();
        });
    }

    void attach(SceneDocument scene, Runnable changed, Runnable add, Runnable remove) {
        this.scene = scene;
        this.changed = changed;
        this.add = add;
        this.remove = remove;
    }

    void refresh(boolean loading) {
        updating = true;
        try {
            if (!models.getItems().equals(scene.getModels())) models.getItems().setAll(scene.getModels());
            models.getSelectionModel().select(scene.getActiveModel());
            models.refresh();
            var active = scene.getActiveModel();
            visible.setSelected(active != null && active.isVisible());
            visible.setDisable(active == null);
            removeModel.setDisable(active == null);
            addModel.setDisable(loading);
        } finally {
            updating = false;
        }
    }

    @FXML
    private void onAdd() {
        if (!addModel.isDisabled()) add.run();
    }

    @FXML
    private void onRemove() {
        if (!removeModel.isDisabled()) remove.run();
    }

    @FXML
    private void onVisible() {
        if (updating || scene.getActiveModel() == null) return;
        scene.getActiveModel().setVisible(visible.isSelected());
        changed.run();
    }
}
