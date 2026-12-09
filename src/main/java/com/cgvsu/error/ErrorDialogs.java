package com.cgvsu.error;

import com.cgvsu.ui.UiTheme;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextArea;
import javafx.stage.Modality;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Displays each error directly in a non-modal OK dialog.
 */
public final class ErrorDialogs implements AutoCloseable {
    private final Supplier<Window> owner;
    private final List<Alert> dialogs = new ArrayList<>();
    private volatile boolean closed;

    public ErrorDialogs(Supplier<Window> owner) {
        this.owner = owner;
    }

    public void show(ErrorReport report) {
        show(report, () -> {
        });
    }

    public void show(ErrorReport report, Runnable onDismiss) {
        if (closed) return;
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> show(report, onDismiss));
            return;
        }
        System.err.println(report.details());
        Alert alert = new Alert(Alert.AlertType.ERROR, report.message(), ButtonType.OK);
        Window window = owner.get();
        if (window != null && window.isShowing()) alert.initOwner(window);
        alert.initModality(Modality.NONE);
        alert.setTitle(report.title());
        alert.setHeaderText(report.heading());
        TextArea details = new TextArea(report.details());
        details.setEditable(false);
        details.setPrefColumnCount(75);
        details.setPrefRowCount(12);
        alert.getDialogPane().setExpandableContent(details);
        alert.setResizable(true);
        UiTheme.apply(alert);
        alert.setOnHidden(event -> {
            dialogs.remove(alert);
            if (!closed) onDismiss.run();
        });
        dialogs.add(alert);
        alert.show();
    }

    @Override
    public void close() {
        closed = true;
        for (Alert alert : List.copyOf(dialogs)) alert.close();
        dialogs.clear();
    }
}
