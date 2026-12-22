package com.cgvsu.ui;

import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.scene.ModelTransform;
import com.cgvsu.scene.SceneModel;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.TextField;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;

/**
 * Edits only the active object's transform, without modifying local mesh vertices.
 */
public final class TransformPanel {
    private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");
    @FXML
    private VBox container;
    @FXML
    private TextField scaleX;
    @FXML
    private TextField scaleY;
    @FXML
    private TextField scaleZ;
    @FXML
    private TextField rotationX;
    @FXML
    private TextField rotationY;
    @FXML
    private TextField rotationZ;
    @FXML
    private TextField positionX;
    @FXML
    private TextField positionY;
    @FXML
    private TextField positionZ;
    private Runnable changed;
    private TextField[][] fields;
    private String[][] displayedValues = new String[3][3];
    private SceneModel document;
    private Model model;
    private boolean updating;

    void setOnChanged(Runnable changed) {
        this.changed = changed;
    }

    @FXML
    private void initialize() {
        fields = new TextField[][]{
                {scaleX, scaleY, scaleZ},
                {rotationX, rotationY, rotationZ},
                {positionX, positionY, positionZ}
        };
        for (int group = 0; group < fields.length; group++) {
            for (int axis = 0; axis < fields[group].length; axis++) {
                TextField field = fields[group][axis];
                int selectedGroup = group, selectedAxis = axis;
                field.setOnAction(event -> apply(selectedGroup, selectedAxis, false));
                field.addEventFilter(ScrollEvent.SCROLL, event -> scroll(selectedGroup, selectedAxis, event));
                field.focusedProperty().addListener((observable, wasFocused, focused) -> {
                    if (!focused && wasFocused) apply(selectedGroup, selectedAxis, true);
                });
                field.textProperty().addListener((observable, oldValue, newValue) -> {
                    if (!updating) field.pseudoClassStateChanged(INVALID, false);
                });
            }
        }
    }

    /**
     * Switches the bound scene or refreshes after its model is replaced.
     */
    void showModel(SceneModel selected, boolean locked) {
        Model selectedModel = selected == null ? null : selected.getModel();
        boolean rebind = document != selected || model != selectedModel;
        if (rebind) {
            updating = true;
            try {
                document = selected;
                model = selectedModel;
                for (int group = 0; group < 3; group++) {
                    for (int axis = 0; axis < 3; axis++) {
                        if (selected == null) {
                            fields[group][axis].clear();
                            displayedValues[group][axis] = null;
                        }
                        else showValue(group, axis);
                    }
                }
            } finally {
                updating = false;
            }
        }
        container.setDisable(selectedModel == null || locked);
    }

    private void scroll(int group, int axis, ScrollEvent event) {
        TextField field = fields[group][axis];
        if (!field.isFocused() || field.isDisabled() || updating || document == null || model == null
                || event.isControlDown() || event.isAltDown() || event.isMetaDown()
                || event.isInertia() || event.isDirect()) return;
        // Some platforms turn Shift+wheel into horizontal scroll.
        double delta = event.getDeltaY() != 0 ? event.getDeltaY() : event.isShiftDown() ? event.getDeltaX() : 0;
        if (!Double.isFinite(delta) || delta == 0) return;
        event.consume(); // Step the value instead of scrolling the surrounding panel.
        String nextText;
        try {
            double value = field.getText().equals(displayedValues[group][axis])
                    ? displayedValue(group, axis) : Double.parseDouble(field.getText().trim());
            if (!Double.isFinite(value)) throw new NumberFormatException();
            BigDecimal step = BigDecimal.valueOf(group == 1 ? 1 : .1);
            if (event.isShiftDown()) step = step.multiply(BigDecimal.TEN);
            if (delta < 0) step = step.negate();
            BigDecimal next = new BigDecimal(Double.toString(value)).add(step);
            if (!Double.isFinite(next.doubleValue())) throw new NumberFormatException();
            nextText = next.stripTrailingZeros().toPlainString();
        } catch (NumberFormatException exception) {
            // Preserve invalid input for correction, never replace it with an arbitrary value.
            field.pseudoClassStateChanged(INVALID, true);
            return;
        }
        field.setText(nextText);
        apply(group, axis, false);
    }

    private void apply(int group, int axis, boolean revertOnFailure) {
        if (updating || document == null || model == null || container.isDisabled()) return;
        TextField field = fields[group][axis];
        if (field.getText().equals(displayedValues[group][axis])) return;
        double value;
        try {
            value = Double.parseDouble(field.getText().trim());
            if (!Double.isFinite(value)) throw new NumberFormatException();
            if (group == 1) value = Math.toRadians(value);
            if (!Double.isFinite(value)) throw new NumberFormatException();
        } catch (NumberFormatException exception) {
            field.pseudoClassStateChanged(INVALID, true);
            if (revertOnFailure) {
                updating = true;
                try {
                    showValue(group, axis);
                } finally {
                    updating = false;
                }
            }
            return;
        }
        ModelTransform transform = document.getTransform();
        Vector3f vector = vectorFor(group, transform);
        switch (axis) {
            case 0 -> vector = new Vector3f(value, vector.y, vector.z);
            case 1 -> vector = new Vector3f(vector.x, value, vector.z);
            case 2 -> vector = new Vector3f(vector.x, vector.y, value);
            default -> throw new IllegalArgumentException("Invalid axis");
        }
        switch (group) {
            case 0 -> transform.setScale(vector);
            case 1 -> transform.setRotation(vector);
            case 2 -> transform.setTranslation(vector);
            default -> throw new IllegalArgumentException("Invalid transform");
        }
        updating = true;
        try {
            showValue(group, axis);
        } finally {
            updating = false;
        }
        changed.run();
    }

    private void showValue(int group, int axis) {
        String text = DecimalDisplay.format(displayedValue(group, axis));
        displayedValues[group][axis] = text;
        fields[group][axis].setText(text);
        fields[group][axis].pseudoClassStateChanged(INVALID, false);
    }

    private double displayedValue(int group, int axis) {
        Vector3f vector = vectorFor(group, document.getTransform());
        double value = axis == 0 ? vector.x : axis == 1 ? vector.y : vector.z;
        return group == 1 ? Math.toDegrees(value) : value;
    }

    @FXML
    private void onResetTransform() {
        if (document == null || container.isDisabled()) return;
        document.getTransform().reset();
        updating = true;
        try {
            for (int group = 0; group < fields.length; group++) {
                for (int axis = 0; axis < fields[group].length; axis++) showValue(group, axis);
            }
        } finally {
            updating = false;
        }
        changed.run();
    }

    private static Vector3f vectorFor(int group, ModelTransform transform) {
        return switch (group) {
            case 0 -> transform.getScale();
            case 1 -> transform.getRotation();
            case 2 -> transform.getTranslation();
            default -> throw new IllegalArgumentException("Invalid transform");
        };
    }
}
