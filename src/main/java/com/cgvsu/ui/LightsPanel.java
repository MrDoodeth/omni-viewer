package com.cgvsu.ui;

import com.cgvsu.math.Vector3f;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneLight;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.math.BigDecimal;
import java.util.IdentityHashMap;
import java.util.Map;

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
    private final Map<TextField, String> displayedValues = new IdentityHashMap<>();

    @FXML
    private void initialize() {
        for (TextField field : new TextField[]{intensity, positionX, positionY, positionZ}) {
            field.setOnAction(event -> applyNumber(field, false));
            field.addEventFilter(ScrollEvent.SCROLL, event -> scroll(field, event));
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
            showNumber(intensity, selected.getIntensity());
            var position = selected.getPosition();
            showNumber(positionX, position.x);
            showNumber(positionY, position.y);
            showNumber(positionZ, position.z);
            for (var field : new TextField[]{intensity, positionX, positionY, positionZ}) {
                field.pseudoClassStateChanged(INVALID, false);
                if (field != intensity) field.setDisable(selected.isFollowCamera());
            }
        } finally {
            updating = wasUpdating;
        }
    }

    private void showNumber(TextField field, double value) {
        String text = DecimalDisplay.format(value);
        displayedValues.put(field, text);
        field.setText(text);
    }

    private double valueOf(TextField field) {
        if (field == intensity) return selected.getIntensity();
        var position = selected.getPosition();
        return field == positionX ? position.x : field == positionY ? position.y : position.z;
    }

    private void scroll(TextField field, ScrollEvent event) {
        if (!field.isFocused() || field.isDisabled() || updating || selected == null
                || event.isControlDown() || event.isAltDown() || event.isMetaDown()
                || event.isInertia() || event.isDirect()) return;
        double delta = event.getDeltaY() != 0 ? event.getDeltaY() : event.isShiftDown() ? event.getDeltaX() : 0;
        if (!Double.isFinite(delta) || delta == 0) return;
        event.consume();
        try {
            double value = field.getText().equals(displayedValues.get(field))
                    ? valueOf(field) : Double.parseDouble(field.getText().trim());
            if (!Double.isFinite(value)) throw new NumberFormatException();
            BigDecimal step = BigDecimal.valueOf(event.isShiftDown() ? 1 : .1);
            BigDecimal next = BigDecimal.valueOf(value).add(delta > 0 ? step : step.negate());
            if (field == intensity) next = next.max(BigDecimal.ZERO).min(BigDecimal.TEN);
            if (!Double.isFinite(next.doubleValue())) throw new NumberFormatException();
            field.setText(next.stripTrailingZeros().toPlainString());
            applyNumber(field, false);
        } catch (NumberFormatException failure) {
            field.pseudoClassStateChanged(INVALID, true);
        }
    }

    private void applyNumber(TextField field, boolean revert) {
        if (updating || selected == null || field.isDisabled()) return;
        if (field.getText().equals(displayedValues.get(field))) return;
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
