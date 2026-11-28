package com.cgvsu;

import com.cgvsu.model.Model;
import com.cgvsu.scene.ModelTransform;
import com.cgvsu.scene.SceneDocument;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javax.vecmath.Vector3f;
import java.util.Locale;

/** Edits only the selected scene's transform, without modifying local mesh vertices. */
final class TransformPanel {
    private static final String INVALID_STYLE = "-fx-border-color: #c74343; -fx-border-radius: 3;";
    private final VBox container;
    private final Runnable changed;
    private final TextField[][] fields = new TextField[3][3];
    private SceneDocument document;
    private Model model;
    private boolean updating;

    TransformPanel(VBox container, Runnable changed) {
        this.container = container;
        this.changed = changed;
        container.setSpacing(10);
        container.setPadding(new Insets(12));
        Label heading = new Label("Transform");
        heading.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
        Label hint = new Label("Selected scene · Enter to apply");
        hint.setWrapText(true);
        hint.setStyle("-fx-text-fill: #777; -fx-font-size: 11px;");
        container.getChildren().addAll(heading, hint);
        addGroup("Scale", 0, "Scale factor");
        addGroup("Rotation (°)", 1, "Rotation in degrees");
        addGroup("Position", 2, "Translation in scene coordinates");
        Label note = new Label("OBJ export uses local geometry; transforms are not applied.");
        note.setWrapText(true);
        note.setStyle("-fx-text-fill: #777; -fx-font-size: 10px;");
        container.getChildren().add(note);
    }

    private void addGroup(String name, int group, String description) {
        Label title = new Label(name);
        title.setStyle("-fx-font-weight: bold;");
        GridPane grid = new GridPane();
        grid.setHgap(6);
        grid.setVgap(6);
        ColumnConstraints axisColumn = new ColumnConstraints();
        axisColumn.setMinWidth(16);
        ColumnConstraints inputColumn = new ColumnConstraints();
        inputColumn.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(axisColumn, inputColumn);
        for (int axis = 0; axis < 3; axis++) {
            String axisName = "XYZ".substring(axis, axis + 1);
            TextField field = new TextField();
            field.setId(new String[]{"scale", "rotation", "position"}[group] + axisName);
            field.setAccessibleText(name + " " + axisName);
            field.setTooltip(new Tooltip(description + " — " + axisName));
            field.setPrefColumnCount(8);
            int selectedAxis = axis;
            field.setOnAction(event -> apply(group, selectedAxis, false));
            field.focusedProperty().addListener((observable, wasFocused, focused) -> {
                if (!focused && wasFocused) apply(group, selectedAxis, true);
            });
            field.textProperty().addListener((observable, oldValue, newValue) -> {
                if (!updating) field.setStyle("");
            });
            fields[group][axis] = field;
            grid.add(new Label(axisName), 0, axis);
            grid.add(field, 1, axis);
        }
        container.getChildren().addAll(title, grid);
    }

    /** Switches the bound scene or refreshes after its model is replaced. */
    void showScene(SceneDocument selected, boolean locked) {
        Model selectedModel = selected.getModel();
        boolean rebind = document != selected || model != selectedModel;
        if (rebind) {
            updating = true;
            try {
                document = selected;
                model = selectedModel;
                for (int group = 0; group < 3; group++) {
                    for (int axis = 0; axis < 3; axis++) showValue(group, axis);
                }
            } finally {
                updating = false;
            }
        }
        container.setDisable(selectedModel == null || locked);
    }

    private void apply(int group, int axis, boolean revertOnFailure) {
        if (updating || document == null || model == null || container.isDisabled()) return;
        TextField field = fields[group][axis];
        try {
            float value = Float.parseFloat(field.getText().trim());
            if (!Float.isFinite(value)) throw new NumberFormatException();
            if (group == 1) value = (float) Math.toRadians(value);
            if (!Float.isFinite(value)) throw new NumberFormatException();
            ModelTransform transform = document.getTransform();
            Vector3f vector = vectorFor(group, transform);
            switch (axis) {
                case 0 -> vector.x = value;
                case 1 -> vector.y = value;
                case 2 -> vector.z = value;
                default -> throw new IllegalArgumentException("Invalid axis");
            }
            switch (group) {
                case 0 -> transform.setScale(vector);
                case 1 -> transform.setRotation(vector);
                case 2 -> transform.setTranslation(vector);
                default -> throw new IllegalArgumentException("Invalid transform");
            }
            updating = true;
            try { showValue(group, axis); } finally { updating = false; }
            changed.run();
        } catch (NumberFormatException exception) {
            field.setStyle(INVALID_STYLE);
            if (revertOnFailure) {
                updating = true;
                try { showValue(group, axis); } finally { updating = false; }
            }
        }
    }

    private void showValue(int group, int axis) {
        Vector3f vector = vectorFor(group, document.getTransform());
        float value = axis == 0 ? vector.x : axis == 1 ? vector.y : vector.z;
        double displayed = group == 1 ? Math.toDegrees(value) : value;
        // Remove float-to-radian conversion noise without imposing a fixed display precision.
        String text = group == 1 ? String.format(Locale.ROOT, "%.7g", displayed) : Float.toString(value);
        fields[group][axis].setText(text);
        fields[group][axis].setStyle("");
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
