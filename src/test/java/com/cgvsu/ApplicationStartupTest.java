package com.cgvsu;

import javafx.application.Platform;
import javafx.scene.control.MenuBar;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Run on a desktop or with xvfb-run to exercise actual FXML, controller and window creation. */
@EnabledIfEnvironmentVariable(named = "DISPLAY", matches = ".+")
class ApplicationStartupTest {
    @Test void startsWindowAndWiresSaveAction() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        Platform.startup(() -> {
            Platform.setImplicitExit(false);
            Platform.runLater(() -> checkWindow(started));
        });
        started.get(20, TimeUnit.SECONDS);
    }

    private static void checkWindow(CompletableFuture<Void> started) {
            Stage stage = new Stage();
            Simple3DViewer application = new Simple3DViewer();
            try {
                application.start(stage);
                assertTrue(stage.isShowing());
                assertEquals("Omni Viewer", stage.getTitle());
                var root = (BorderPane) stage.getScene().getRoot();
                var menus = (MenuBar) root.getTop();
                var save = menus.getMenus().getFirst().getItems().get(1);
                assertTrue(save.isDisable(), "Save must be disabled before loading a model");
                assertNotNull(save.getOnAction());
                assertEquals(new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN), save.getAccelerator());
                started.complete(null);
            } catch (Throwable exception) {
                started.completeExceptionally(exception);
            } finally {
                application.stop();
                stage.close();
                Platform.exit();
            }
    }
}
