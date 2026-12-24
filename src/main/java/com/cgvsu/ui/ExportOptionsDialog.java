package com.cgvsu.ui;

import com.cgvsu.scene.ExportMode;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneModel;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.*;
import javafx.stage.Window;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;

public final class ExportOptionsDialog {
    @FXML
    private CheckBox applyTransforms;
    @FXML
    private ComboBox<SceneModel> models;
    @FXML
    private Label status;

    public record Choice(SceneModel model, ExportMode mode) {
    }

    static Optional<Choice> show(Window owner, SceneDocument scene) {
        FXMLLoader loader = new FXMLLoader(ExportOptionsDialog.class.getResource("/com/cgvsu/fxml/export-options.fxml"));
        try {
            DialogPane pane = loader.load();
            ExportOptionsDialog controller = loader.getController();
            Dialog<Choice> dialog = new Dialog<>();
            dialog.initOwner(owner);
            dialog.setTitle("Export Model");
            dialog.setDialogPane(pane);
            controller.models.getItems().setAll(scene.getModels());
            controller.models.getSelectionModel().select(scene.getActiveModel());
            Runnable validate = () -> {
                var model = controller.models.getValue();
                boolean ready = model != null && !model.isBusy() && !model.isEditing();
                pane.lookupButton(ButtonType.OK).setDisable(!ready);
                controller.status.setText(model == null ? "Select a model" : model.isEditing()
                        ? "Apply or cancel edits first" : model.isBusy() ? "A file operation is running" : "");
            };
            controller.models.valueProperty().addListener((o, old, selected) -> validate.run());
            validate.run();
            dialog.setResultConverter(button -> button == ButtonType.OK
                    ? new Choice(controller.models.getValue(), controller.applyTransforms.isSelected()
                    ? ExportMode.APPLY_TRANSFORMS : ExportMode.LOCAL_COORDINATES)
                    : null);
            UiTheme.apply(dialog);
            return dialog.showAndWait();
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot load export options.", failure);
        }
    }
}
