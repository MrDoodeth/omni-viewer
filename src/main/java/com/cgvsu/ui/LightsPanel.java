package com.cgvsu.ui;

import com.cgvsu.math.Vector3f;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneLight;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

public final class LightsPanel {
    private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");
    @FXML
    private ComboBox<SceneLight> lights;
    @FXML
    private Button removeLight;
    @FXML
    private VBox properties;
    @FXML
    private CheckBox enabled;
    @FXML
    private CheckBox followCamera;
    @FXML
    private ColorPicker color;
    @FXML
    private TextField intensity;
    @FXML
    private TextField positionX;
    @FXML
    private TextField positionY;
    @FXML
    private TextField positionZ;
    private SceneDocument scene;
    private SceneLight selected;
    private Runnable changed;
    private boolean updating;

    @FXML
    private void initialize() {
        for (TextField field : new TextField[]{intensity, positionX, positionY, positionZ}) {
            field.setOnAction(event -> applyNumber(field, false));
            field.focusedProperty().addListener((o, was, focused) -> {
                if (was && !focused) applyNumber(field, true);
            });
            field.textProperty().addListener((o, old, value) -> {
                if (!updating) field.pseudoClassStateChanged(INVALID, false);
            });
        }
    }

    void attach(SceneDocument scene, Runnable changed) {
        this.scene = scene;
        this.changed = changed;
        selected = scene.getLights().isEmpty() ? null : scene.getLights().getFirst();
        refresh();
    }

    void refresh() {
        updating = true;
        try {
            if (!lights.getItems().equals(scene.getLights())) lights.getItems().setAll(scene.getLights());
            if (selected == null || !scene.getLights().contains(selected))
                selected = scene.getLights().isEmpty() ? null : scene.getLights().getFirst();
            lights.getSelectionModel().select(selected);
            properties.setDisable(selected == null);
            removeLight.setDisable(selected == null);
            if (selected == null) return;
            enabled.setSelected(selected.isEnabled());
            followCamera.setSelected(selected.isFollowCamera());
            int rgb = selected.getColorRgb();
            color.setValue(Color.rgb((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255));
            showNumbers();
        } finally {
            updating = false;
        }
    }

    private void showNumbers() {
        boolean wasUpdating = updating;
        updating = true;
        try {
            intensity.setText(Double.toString(selected.getIntensity()));
            var position = selected.getPosition();
            positionX.setText(Double.toString(position.x));
            positionY.setText(Double.toString(position.y));
            positionZ.setText(Double.toString(position.z));
            for (var field : new TextField[]{intensity, positionX, positionY, positionZ}) {
                field.pseudoClassStateChanged(INVALID, false);
                if (field != intensity) field.setDisable(selected.isFollowCamera());
            }
        } finally {
            updating = wasUpdating;
        }
    }

    private void applyNumber(TextField field, boolean revert) {
        if (updating || selected == null || field.isDisabled()) return;
        try {
            double value = Double.parseDouble(field.getText().trim());
            if (!Double.isFinite(value)) throw new IllegalArgumentException();
            if (field == intensity) selected.setIntensity(value);
            else {
                var p = selected.getPosition();
                selected.setPosition(new Vector3f(field == positionX ? value : p.x,
                        field == positionY ? value : p.y, field == positionZ ? value : p.z));
            }
            showNumbers();
            changed.run();
        } catch (IllegalArgumentException failure) {
            field.pseudoClassStateChanged(INVALID, true);
            if (revert) showNumbers();
        }
    }

    @FXML
    private void onSelect() {
        if (updating) return;
        selected = lights.getValue();
        refresh();
    }

    @FXML
    private void onAdd() {
        selected = scene.addLight();
        refresh();
        changed.run();
    }

    @FXML
    private void onRemove() {
        if (selected == null) return;
        scene.removeLight(selected);
        selected = null;
        refresh();
        changed.run();
    }

    @FXML
    private void onChanged() {
        if (updating || selected == null) return;
        selected.setEnabled(enabled.isSelected());
        if (selected.isFollowCamera() && !followCamera.isSelected())
            selected.setPosition(scene.getCamera().getPosition());
        selected.setFollowCamera(followCamera.isSelected());
        Color c = color.getValue();
        selected.setColorRgb(((int) Math.round(c.getRed() * 255) << 16)
                | ((int) Math.round(c.getGreen() * 255) << 8) | (int) Math.round(c.getBlue() * 255));
        showNumbers();
        changed.run();
    }
}
