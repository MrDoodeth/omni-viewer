package com.cgvsu.ui;

import com.cgvsu.scene.ExportMode;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.stage.Window;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;

public final class ExportOptionsDialog {
    @FXML
    private CheckBox applyTransforms;

    static Optional<ExportMode> show(Window owner) {
        FXMLLoader loader = new FXMLLoader(ExportOptionsDialog.class.getResource("/com/cgvsu/fxml/export-options.fxml"));
        try {
            DialogPane pane = loader.load();
            ExportOptionsDialog controller = loader.getController();
            Dialog<ExportMode> dialog = new Dialog<>();
            dialog.initOwner(owner);
            dialog.setTitle("Export Model");
            dialog.setDialogPane(pane);
            dialog.setResultConverter(button -> button == ButtonType.OK
                    ? (controller.applyTransforms.isSelected() ? ExportMode.APPLY_TRANSFORMS : ExportMode.LOCAL_COORDINATES)
                    : null);
            UiTheme.apply(dialog);
            return dialog.showAndWait();
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot load export options.", failure);
        }
    }
}
