package com.cgvsu.app;

import com.cgvsu.error.ErrorDialogs;
import com.cgvsu.error.ErrorReport;
import com.cgvsu.error.UncaughtErrors;
import com.cgvsu.ui.GuiController;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.util.Objects;

public class Simple3DViewer extends Application {

    private GuiController controller;
    private UncaughtErrors uncaughtErrors;
    private ErrorDialogs startupErrors;
    private volatile boolean started;

    @Override
    public void start(Stage stage) {
        startupErrors = new ErrorDialogs(() -> stage);
        uncaughtErrors = new UncaughtErrors((thread, failure) -> {
            if (started) controller.showUnexpectedError(thread, failure);
            else startupErrors.show(ErrorReport.unexpected("Thread: " + thread.getName(), failure));
        });
        FXMLLoader loader = new FXMLLoader();
        try {
            loader.setLocation(Objects.requireNonNull(getClass().getResource("/com/cgvsu/fxml/gui.fxml")));
            Parent viewport = loader.load();
            controller = loader.getController();

            Scene scene = new Scene(viewport, 1000, 700);
            stage.setMinWidth(640);
            stage.setMinHeight(480);

            stage.setTitle("Omni Viewer");
            stage.getIcons().add(new Image(Objects.requireNonNull(getClass().getResourceAsStream("/com/cgvsu/icon.png"))));
            stage.setScene(scene);
            stage.setOnCloseRequest(event -> {
                try {
                    if (controller.requestClose()) controller.dispose();
                    else event.consume();
                } catch (RuntimeException failure) {
                    event.consume(); // A failed close check must not accidentally discard the document.
                    controller.showUnexpectedError(Thread.currentThread(), failure);
                }
            });
            stage.show();
            started = true;
        } catch (Exception failure) {
            // FXML initialization may already have started timers before the loader failed.
            controller = loader.getController();
            try {
                if (controller != null) controller.dispose();
            } catch (RuntimeException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            startupErrors.show(ErrorReport.startup(failure), Platform::exit);
        }
    }

    @Override
    public void stop() {
        try {
            if (controller != null) controller.dispose();
        } finally {
            started = false;
            if (startupErrors != null) startupErrors.close();
            if (uncaughtErrors != null) uncaughtErrors.close();
        }
    }

    public static void main(String[] args) {
        launch(Simple3DViewer.class, args);
    }
}
