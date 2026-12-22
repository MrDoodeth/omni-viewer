package com.cgvsu.ui;

import com.cgvsu.scene.RenderSettings;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneModel;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.paint.Color;


/**
 * UI adapter only: renderer capabilities, scene data and commands remain separate.
 */
public final class SceneSettingsPanel {
    @FXML
    private CheckBox wireframe;
    @FXML
    private CheckBox texture;
    @FXML
    private CheckBox lighting;
    @FXML
    private ColorPicker baseColor;
    @FXML
    private Label textureName;
    @FXML
    private Button loadTexture;
    @FXML
    private Button removeTexture;
    private SceneModel model;
    private Runnable changed;
    private Runnable openTexture;
    private boolean updating;

    void attach(Runnable changed, Runnable openTexture) {
        this.changed = changed;
        this.openTexture = openTexture;
    }

    void showScene(SceneDocument scene) {
        updating = true;
        try {
            model = scene.getActiveModel();
            var settings = model == null ? RenderSettings.DEFAULT : model.getRenderSettings();
            wireframe.setSelected(settings.wireframe());
            texture.setSelected(settings.texture());
            lighting.setSelected(settings.lighting());
            int rgb = settings.baseColorRgb();
            baseColor.setValue(Color.rgb((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255));
            boolean available = model != null && !model.isBusy() && !model.isEditing();
            boolean hasUv = model != null && model.hasTextureCoordinates();
            wireframe.setDisable(!available);
            lighting.setDisable(!available);
            baseColor.setDisable(!available);
            texture.setDisable(!available || model.getTexture() == null || !hasUv);
            wireframe.setTooltip(new Tooltip("Show polygon edges"));
            texture.setTooltip(new Tooltip("Requires an image and UVs on every face"));
            lighting.setTooltip(new Tooltip("Use scene lights"));
            baseColor.setTooltip(new Tooltip("Color without texture"));
            var image = model == null ? null : model.getTexture();
            textureName.setText(image == null ? "No texture" : image.path().getFileName().toString());
            textureName.setTooltip(image == null ? null : new Tooltip(image.path().toString()));
            loadTexture.setDisable(!available);
            removeTexture.setDisable(!available || image == null);
        } finally {
            updating = false;
        }
    }

    @FXML
    private void onRenderSettingsChanged() {
        if (updating || model == null) return;
        Color color = baseColor.getValue();
        int rgb = ((int) Math.round(color.getRed() * 255) << 16)
                | ((int) Math.round(color.getGreen() * 255) << 8) | (int) Math.round(color.getBlue() * 255);
        model.setRenderSettings(new RenderSettings(wireframe.isSelected(), texture.isSelected(), lighting.isSelected(), rgb));
        changed.run();
    }

    @FXML
    private void onLoadTexture() {
        if (!loadTexture.isDisabled()) openTexture.run();
    }

    @FXML
    private void onRemoveTexture() {
        if (removeTexture.isDisabled()) return;
        model.removeTexture();
        changed.run();
    }


}
