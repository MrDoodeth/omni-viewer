package com.cgvsu;

import com.cgvsu.objreader.ObjReader;
import com.cgvsu.scene.SceneDocument;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.concurrent.WorkerStateEvent;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Side;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.event.ActionEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import javax.vecmath.Vector3f;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

/** Run on a desktop or with xvfb-run: exercises real FXML, controls and background file tasks. */
@EnabledIfEnvironmentVariable(named = "DISPLAY", matches = ".+")
class ApplicationStartupTest {
    @BeforeAll static void startToolkit() throws Exception {
        CompletableFuture<Void> ready = new CompletableFuture<>();
        Platform.startup(() -> {
            Platform.setImplicitExit(false);
            ready.complete(null);
        });
        ready.get(20, TimeUnit.SECONDS);
    }

    @AfterAll static void stopToolkit() { Platform.exit(); }

    private static <T> T onFx(Callable<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { result.complete(action.call()); }
            catch (Throwable exception) { result.completeExceptionally(exception); }
        });
        return result.get(20, TimeUnit.SECONDS);
    }

    @Test void startsWindowAndWiresSaveAction() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            Simple3DViewer application = new Simple3DViewer();
            try {
                application.start(stage);
                assertTrue(stage.isShowing());
                assertEquals("Omni Viewer", stage.getTitle());
                var menus = (MenuBar) ((BorderPane) stage.getScene().getRoot()).getTop();
                var save = menus.getMenus().getFirst().getItems().stream()
                        .filter(item -> "saveModelMenuItem".equals(item.getId())).findFirst().orElseThrow();
                assertTrue(save.isDisable());
                assertNotNull(save.getOnAction());
                assertEquals(new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN), save.getAccelerator());
            } finally {
                application.stop();
                stage.close();
            }
            return null;
        });
    }

    @Test void bottomTabsCreateSelectAndCloseIndependentScenes() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                assertEquals(Side.BOTTOM, view.tabs().getSide());
                assertEquals(1, view.tabs().getTabs().size());
                assertFalse(view.tabs().getTabs().getFirst().isClosable());
                SceneDocument first = document(view.tabs().getTabs().getFirst());
                com.cgvsu.render_engine.CameraNavigation.move(first.getCamera(), 1, 0, 0, .5f);
                Vector3f firstPosition = new Vector3f(first.getCamera().getPosition());
                view.add().fire();
                assertEquals(2, view.tabs().getTabs().size());
                assertTrue(view.tabs().getTabs().getFirst().isClosable());
                Tab secondTab = view.tabs().getSelectionModel().getSelectedItem();
                SceneDocument second = document(secondTab);
                assertNull(second.getModel());
                assertTrue(view.save().isDisable());
                assertEquals(new Vector3f(0, 0, 100), second.getCamera().getPosition());
                com.cgvsu.render_engine.CameraNavigation.move(second.getCamera(), 0, -1, 0, .5f);
                view.tabs().getSelectionModel().selectFirst();
                assertEquals(firstPosition, first.getCamera().getPosition());
                com.cgvsu.render_engine.CameraNavigation.move(first.getCamera(), 0, 0, 1, .5f);
                assertEquals(0, second.getCamera().getPosition().y);
                view.tabs().getSelectionModel().select(secondTab);
                Event.fireEvent(secondTab, new Event(Tab.TAB_CLOSE_REQUEST_EVENT));
                assertEquals(1, view.tabs().getTabs().size());
                assertSame(first, document(view.tabs().getSelectionModel().getSelectedItem()));
                assertFalse(view.tabs().getTabs().getFirst().isClosable());
                Event.fireEvent(view.tabs().getTabs().getFirst(), new Event(Tab.TAB_CLOSE_REQUEST_EVENT));
                assertEquals(1, view.tabs().getTabs().size());
                assertSame(first, document(view.tabs().getTabs().getFirst()));
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test void viewportInputMovesOnlySelectedSceneAndResetStopsMovement() throws Exception {
        onFx(() -> {
            var workspace = new com.cgvsu.scene.SceneWorkspace();
            SceneDocument first = workspace.getActiveDocument();
            var viewport = new javafx.scene.layout.StackPane();
            var input = new CameraInput(viewport, workspace);
            try {
                Event.fireEvent(viewport, new KeyEvent(KeyEvent.KEY_PRESSED, "w", "w", KeyCode.W,
                        false, false, false, false));
                input.update(.1);
                assertTrue(first.getCamera().getPosition().z < 100);
                float stoppedAt = first.getCamera().getPosition().z;
                input.reset();
                input.update(.1);
                assertEquals(stoppedAt, first.getCamera().getPosition().z);
                SceneDocument second = workspace.createScene();
                Event.fireEvent(viewport, new KeyEvent(KeyEvent.KEY_PRESSED, "w", "w", KeyCode.W,
                        false, true, false, false)); // Ctrl+W is not movement
                input.update(.1);
                assertEquals(100, second.getCamera().getPosition().z);
                assertEquals(stoppedAt, first.getCamera().getPosition().z);
            } finally {
                input.dispose();
            }
            return null;
        });
    }

    @Test void transformPanelEditsOnlySelectedSceneAndRejectsInvalidInput() throws Exception {
        onFx(() -> {
            var workspace = new com.cgvsu.scene.SceneWorkspace();
            var first = workspace.getActiveDocument();
            var pane = new javafx.scene.layout.VBox();
            var panel = new TransformPanel(pane, () -> {});
            panel.showScene(first, false);
            assertTrue(pane.isDisabled());
            first.installModel(ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"), Path.of("one.obj"), 1);
            panel.showScene(first, false);
            assertFalse(pane.isDisabled());
            var scale = (TextField) pane.lookup("#scaleX");
            var rotation = (TextField) pane.lookup("#rotationY");
            var position = (TextField) pane.lookup("#positionZ");
            assertNotNull(scale);
            scale.setText("-2.5");
            scale.fireEvent(new ActionEvent());
            rotation.setText("90");
            rotation.fireEvent(new ActionEvent());
            position.setText("3.25");
            position.fireEvent(new ActionEvent());
            assertEquals(-2.5f, first.getTransform().getScale().x);
            assertEquals(Math.PI / 2, first.getTransform().getRotation().y, 1e-6);
            assertEquals(3.25f, first.getTransform().getTranslation().z);
            position.setText("NaN");
            position.fireEvent(new ActionEvent());
            assertEquals(3.25f, first.getTransform().getTranslation().z);
            assertFalse(position.getStyle().isEmpty());
            var second = workspace.createScene();
            second.installModel(ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"), Path.of("two.obj"), 1);
            panel.showScene(second, false);
            assertEquals("1.0", scale.getText());
            assertEquals("0.0", position.getText());
            scale.setText("0");
            scale.fireEvent(new ActionEvent());
            assertEquals(0, second.getTransform().getScale().x);
            assertEquals(-2.5f, first.getTransform().getScale().x);
            panel.showScene(first, false);
            assertEquals("-2.5", scale.getText());
            assertEquals("3.25", position.getText());
            panel.showScene(first, true);
            assertTrue(pane.isDisabled());
            return null;
        });
    }

    @Test void backgroundLoadAndSaveStayWithOriginatingTab(@TempDir Path directory) throws Exception {
        Path input = directory.resolve("triangle.obj");
        Path output = directory.resolve("saved.obj");
        Files.writeString(input, "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3");
        View view = onFx(ApplicationStartupTest::openView);
        try {
            CompletableFuture<Void> loaded = onFx(() -> {
                SceneDocument first = document(view.tabs().getTabs().getFirst());
                var task = view.controller().loadModel(first, input);
                var completion = observe(task);
                assertFalse(view.tabs().getTabs().getFirst().isClosable());
                assertTrue(view.load().isDisable());
                view.add().fire(); // Switch before the queued completion callback can run.
                assertFalse(view.load().isDisable());
                assertTrue(view.save().isDisable());
                return completion;
            });
            loaded.get(20, TimeUnit.SECONDS);
            CompletableFuture<Void> saved = onFx(() -> {
                SceneDocument first = document(view.tabs().getTabs().getFirst());
                SceneDocument second = document(view.tabs().getTabs().get(1));
                assertNotNull(first.getModel());
                assertEquals(input, first.getModelPath());
                assertFalse(first.isBusy());
                assertNull(second.getModel());
                assertNull(second.getModelPath());
                assertTrue(view.save().isDisable());
                view.tabs().getSelectionModel().selectFirst();
                assertFalse(view.save().isDisable());
                var task = view.controller().saveModel(first, output);
                var completion = observe(task);
                view.tabs().getSelectionModel().selectLast();
                return completion;
            });
            saved.get(20, TimeUnit.SECONDS);
            assertEquals(3, ObjReader.readFile(output).getVertexCount());
            onFx(() -> {
                assertEquals(output, document(view.tabs().getTabs().getFirst()).getModelPath());
                assertNull(document(view.tabs().getTabs().getLast()).getModelPath());
                assertTrue(view.save().isDisable());
                assertFalse(view.load().isDisable());
                assertTrue(view.tabs().getTabs().getFirst().isClosable());
                return null;
            });
        } finally {
            onFx(() -> { closeView(view); return null; });
        }
    }

    @Test void closeWaitsForActualWorkerEvenWhenTaskIsCancelled() throws Exception {
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        CompletableFuture<Void> closed = new CompletableFuture<>();
        var workspace = new com.cgvsu.scene.SceneWorkspace();
        SceneDocument scene = workspace.getActiveDocument();
        scene.installModel(ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"), Path.of("input.obj"), 1);
        var operations = new SceneFileOperations(workspace, () -> 1, () -> {},
                (title, doc, file, error) -> closed.completeExceptionally(error));
        try {
            Task<Void> task = onFx(() -> operations.run(scene, true, "save", Path.of("out.obj"), () -> {
                entered.countDown();
                // Simulate I/O that cannot be interrupted by Task.cancel().
                boolean done = false;
                while (!done) {
                    try { done = release.await(10, TimeUnit.SECONDS); }
                    catch (InterruptedException ignored) { }
                }
                return null;
            }, result -> {}));
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            onFx(() -> {
                task.cancel(true);
                assertFalse(operations.requestClose(() -> closed.complete(null)));
                assertTrue(operations.isClosing());
                assertTrue(scene.isBusy());
                assertThrows(IllegalStateException.class, () -> scene.getModel().setVertex(0, new com.cgvsu.math.Vector3f(4, 0, 0)));
                assertFalse(closed.isDone());
                return null;
            });
            release.countDown();
            closed.get(10, TimeUnit.SECONDS);
            onFx(() -> {
                assertFalse(scene.isBusy());
                scene.getModel().setVertex(0, new com.cgvsu.math.Vector3f(4, 0, 0));
                operations.dispose();
                return null;
            });
        } finally {
            release.countDown();
        }
    }

    @Test void fileFailureCancelsPendingCloseAndReleasesOnlyOriginatingScene() throws Exception {
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        CompletableFuture<Throwable> failure = new CompletableFuture<>();
        CompletableFuture<Void> finished = new CompletableFuture<>();
        AtomicBoolean closed = new AtomicBoolean();
        var workspace = new com.cgvsu.scene.SceneWorkspace();
        SceneDocument first = workspace.getActiveDocument();
        var operations = new SceneFileOperations(workspace, () -> 1,
                () -> { if (!first.isBusy()) finished.complete(null); },
                (title, scene, file, error) -> failure.complete(error));
        try {
            onFx(() -> {
                operations.run(first, false, "load", Path.of("bad.obj"), () -> {
                    entered.countDown();
                    release.await(10, TimeUnit.SECONDS);
                    throw new IOException("test failure");
                }, result -> fail("Failure must not install a model"));
                return null;
            });
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            onFx(() -> {
                SceneDocument second = workspace.createScene();
                assertFalse(second.isBusy());
                assertFalse(operations.requestClose(() -> closed.set(true)));
                return null;
            });
            release.countDown();
            assertInstanceOf(IOException.class, failure.get(10, TimeUnit.SECONDS));
            finished.get(10, TimeUnit.SECONDS);
            onFx(() -> {
                assertFalse(closed.get());
                assertFalse(operations.isClosing());
                assertFalse(first.isBusy());
                assertNull(first.getModel());
                assertTrue(operations.requestClose(() -> fail("No callback when already idle")));
                operations.dispose();
                return null;
            });
        } finally {
            release.countDown();
        }
    }

    private static CompletableFuture<Void> observe(Task<?> task) {
        CompletableFuture<Void> completion = new CompletableFuture<>();
        task.addEventHandler(WorkerStateEvent.WORKER_STATE_SUCCEEDED, event -> completion.complete(null));
        task.addEventHandler(WorkerStateEvent.WORKER_STATE_FAILED, event -> completion.completeExceptionally(task.getException()));
        return completion;
    }

    private static View openView() throws Exception {
        FXMLLoader loader = new FXMLLoader(Simple3DViewer.class.getResource("fxml/gui.fxml"));
        BorderPane root = loader.load();
        Stage stage = new Stage();
        stage.setScene(new Scene(root, 1000, 700));
        stage.show();
        root.applyCss();
        root.layout();
        return new View(stage, loader.getController(), (TabPane) loader.getNamespace().get("sceneTabs"),
                (Button) loader.getNamespace().get("newSceneButton"),
                (MenuItem) loader.getNamespace().get("loadModelMenuItem"),
                (MenuItem) loader.getNamespace().get("saveModelMenuItem"));
    }

    private static SceneDocument document(Tab tab) { return (SceneDocument) tab.getUserData(); }
    private static void closeView(View view) { view.controller().dispose(); view.stage().close(); }
    private record View(Stage stage, GuiController controller, TabPane tabs, Button add, MenuItem load, MenuItem save) { }
}
