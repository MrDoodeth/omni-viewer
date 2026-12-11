package com.cgvsu.ui;

import com.cgvsu.scene.RenderSettings;
import com.cgvsu.scene.SceneCamera;
import com.cgvsu.scene.SceneDocument;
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
    private Label renderHint;
    @FXML
    private Label textureName;
    @FXML
    private Label textureHint;
    @FXML
    private Button loadTexture;
    @FXML
    private Button removeTexture;
    @FXML
    private ComboBox<SceneCamera> cameras;
    @FXML
    private Button addCamera;
    @FXML
    private Button deleteCamera;
    private SceneDocument document;
    private Runnable changed;
    private Runnable cameraChanged;
    private Runnable openTexture;
    private boolean updating;

    void attach(Runnable changed, Runnable cameraChanged, Runnable openTexture) {
        this.changed = changed;
        this.cameraChanged = cameraChanged;
        this.openTexture = openTexture;
    }

    void showScene(SceneDocument scene) {
        updating = true;
        try {
            document = scene;
            var settings = scene.getRenderSettings();
            wireframe.setSelected(settings.wireframe());
            texture.setSelected(settings.texture());
            lighting.setSelected(settings.lighting());
            int rgb = settings.baseColorRgb();
            baseColor.setValue(Color.rgb((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255));
            boolean available = scene.getModel() != null && !scene.isBusy() && !scene.isEditing();
            boolean hasUv = scene.hasTextureCoordinates();
            wireframe.setDisable(!available);
            lighting.setDisable(!available);
            baseColor.setDisable(!available);
            texture.setDisable(!available || scene.getTexture() == null || !hasUv);
            renderHint.setText("Wireframe overlays the filled model.");
            wireframe.setTooltip(new Tooltip("Overlay polygon boundaries"));
            texture.setTooltip(new Tooltip("Requires a loaded image and UV coordinates on every face"));
            lighting.setTooltip(new Tooltip("Use camera-relative lighting"));
            baseColor.setTooltip(new Tooltip("Color of the untextured filled model"));
            var image = scene.getTexture();
            textureName.setText(image == null ? "No texture" : image.path().getFileName() + " (" + image.width() + " × " + image.height() + ")");
            textureName.setTooltip(image == null ? null : new Tooltip(image.path().toString()));
            textureHint.setText(hasUv ? "PNG / JPEG · up to 16 megapixels"
                    : "Texture rendering requires UV coordinates on every face.");
            loadTexture.setDisable(!available);
            removeTexture.setDisable(!available || image == null);
            cameras.getItems().setAll(scene.getCameras());
            cameras.getSelectionModel().select(scene.getActiveCamera());
            cameras.setDisable(scene.isBusy());
            addCamera.setDisable(scene.isBusy());
            deleteCamera.setDisable(scene.isBusy() || scene.getCameras().size() == 1);
        } finally {
            updating = false;
        }
    }

    @FXML
    private void onRenderSettingsChanged() {
        if (updating || document == null) return;
        Color color = baseColor.getValue();
        int rgb = ((int) Math.round(color.getRed() * 255) << 16)
                | ((int) Math.round(color.getGreen() * 255) << 8) | (int) Math.round(color.getBlue() * 255);
        document.setRenderSettings(new RenderSettings(wireframe.isSelected(), texture.isSelected(), lighting.isSelected(), rgb));
        changed.run();
    }

    @FXML
    private void onLoadTexture() {
        if (!loadTexture.isDisabled()) openTexture.run();
    }

    @FXML
    private void onRemoveTexture() {
        if (removeTexture.isDisabled()) return;
        document.removeTexture();
        changed.run();
    }

    @FXML
    private void onSelectCamera() {
        if (updating || document == null || cameras.isDisabled() || cameras.getValue() == null) return;
        document.selectCamera(cameras.getValue());
        cameraChanged.run();
    }

    @FXML
    private void onAddCamera() {
        if (addCamera.isDisabled()) return;
        document.addCamera();
        cameraChanged.run();
    }

    @FXML
    private void onDeleteCamera() {
        if (deleteCamera.isDisabled()) return;
        document.removeActiveCamera();
        cameraChanged.run();
    }

}
