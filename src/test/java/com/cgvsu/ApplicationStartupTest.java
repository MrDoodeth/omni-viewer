package com.cgvsu;

import com.cgvsu.objreader.ObjReader;
import com.cgvsu.scene.SceneDocument;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.concurrent.WorkerStateEvent;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Side;
import javafx.scene.Scene;
import javafx.scene.control.*;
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
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Run on a desktop or with xvfb-run: exercises real FXML, controls and background file tasks.
 */
@EnabledIfEnvironmentVariable(named = "DISPLAY", matches = ".+")
class ApplicationStartupTest {
    @BeforeAll
    static void startToolkit() throws Exception {
        CompletableFuture<Void> ready = new CompletableFuture<>();
        Platform.startup(() -> {
            Platform.setImplicitExit(false);
            ready.complete(null);
        });
        ready.get(20, TimeUnit.SECONDS);
    }

    @AfterAll
    static void stopToolkit() {
        Platform.exit();
    }

    private static <T> T onFx(Callable<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.call());
            } catch (Throwable exception) {
                result.completeExceptionally(exception);
            }
        });
        return result.get(20, TimeUnit.SECONDS);
    }

    @Test
    void startsWindowAndWiresSaveAction() throws Exception {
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

    @Test
    void bottomTabsCreateSelectAndCloseIndependentScenes() throws Exception {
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

    @Test
    void viewportInputMovesOnlySelectedSceneAndResetStopsMovement() throws Exception {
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

    @Test
    void transformPanelEditsOnlySelectedSceneAndRejectsInvalidInput() throws Exception {
        onFx(() -> {
            var workspace = new com.cgvsu.scene.SceneWorkspace();
            var first = workspace.getActiveDocument();
            var pane = new javafx.scene.layout.VBox();
            var panel = new TransformPanel(pane, () -> {
            });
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
            assertTrue(position.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("invalid")));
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

    @Test
    void backgroundLoadAndSaveStayWithOriginatingTab(@TempDir Path directory) throws Exception {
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
            onFx(() -> {
                closeView(view);
                return null;
            });
        }
    }

    @Test
    void closeWaitsForActualWorkerEvenWhenTaskIsCancelled() throws Exception {
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        CompletableFuture<Void> closed = new CompletableFuture<>();
        var workspace = new com.cgvsu.scene.SceneWorkspace();
        SceneDocument scene = workspace.getActiveDocument();
        scene.installModel(ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"), Path.of("input.obj"), 1);
        var operations = new SceneFileOperations(workspace, () -> 1, () -> {
        },
                (title, doc, file, error) -> closed.completeExceptionally(error));
        try {
            SceneFileOperations.OperationTask<Void> task = onFx(() -> operations.run(scene, true, "save", Path.of("out.obj"), () -> {
                entered.countDown();
                // Simulate I/O that cannot be interrupted by Task.cancel().
                boolean done = false;
                while (!done) {
                    try {
                        done = release.await(10, TimeUnit.SECONDS);
                    } catch (InterruptedException ignored) {
                    }
                }
                return null;
            }, result -> {
            }));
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
            task.completion().toCompletableFuture().get(10, TimeUnit.SECONDS);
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

    @Test
    void fileFailureCancelsPendingCloseAndReleasesOnlyOriginatingScene() throws Exception {
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        CompletableFuture<Throwable> failure = new CompletableFuture<>();
        CompletableFuture<Void> finished = new CompletableFuture<>();
        CompletableFuture<SceneFileOperations.OperationTask<Object>> operationTask = new CompletableFuture<>();
        AtomicBoolean closed = new AtomicBoolean();
        var workspace = new com.cgvsu.scene.SceneWorkspace();
        SceneDocument first = workspace.getActiveDocument();
        var operations = new SceneFileOperations(workspace, () -> 1,
                () -> {
                    if (!first.isBusy()) finished.complete(null);
                },
                (title, scene, file, error) -> failure.complete(error));
        try {
            onFx(() -> {
                SceneFileOperations.OperationTask<Object> task = operations.run(first, false, "load", Path.of("bad.obj"), () -> {
                    entered.countDown();
                    release.await(10, TimeUnit.SECONDS);
                    throw new IOException("test failure");
                }, result -> fail("Failure must not install a model"));
                operationTask.complete(task);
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
            assertThrows(java.util.concurrent.ExecutionException.class,
                    () -> operationTask.get(10, TimeUnit.SECONDS).completion().toCompletableFuture().get(10, TimeUnit.SECONDS));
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

    @Test
    void editModePicksOnCanvasDeletesOnlyOnXAndCancelRestoresOriginal() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                SceneDocument first = document(view.tabs().getTabs().getFirst());
                first.installModel(ObjReader.read("v -1 -1 0\nv 1 -1 0\nv 0 1 0\nf 1 2 3"), Path.of("edit.obj"), 1);
                view.add().fire();
                view.tabs().getSelectionModel().selectFirst();
                var root = view.stage().getScene().getRoot();
                root.applyCss();
                root.layout();
                var viewport = (javafx.scene.layout.StackPane) root.lookup("#viewport");
                var canvas = (javafx.scene.canvas.Canvas) root.lookup("#canvas");
                ((Button) root.lookup("#editMode")).fire();
                assertTrue(first.isEditing());
                assertTrue(view.save().isDisable());
                assertTrue(view.load().isDisable());
                assertFalse(view.tabs().getTabs().getFirst().isClosable());
                var point = projected(first, canvas, 0);
                clickCanvas(canvas, point.x(), point.y(), false);
                assertTrue(((javafx.scene.control.Label) root.lookup("#geometryStatus")).getText().contains("1 selected"));
                press(viewport, KeyCode.DELETE);
                assertTrue(((javafx.scene.control.Label) root.lookup("#geometryStatus")).getText().contains("3 vertices / 1 faces"));
                viewport.requestFocus();
                assertTrue(viewport.isFocused());
                press(viewport, KeyCode.X);
                assertTrue(((javafx.scene.control.Label) root.lookup("#geometryStatus")).getText().contains("2 vertices / 0 faces"));
                assertEquals(3, first.getModel().getVertexCount());
                assertEquals(1, first.getModel().getPolygonCount());
                ((Button) root.lookup("#cancelGeometry")).fire();
                assertFalse(first.isEditing());
                assertTrue(first.getModel().isObjSourceCurrent());
                assertFalse(view.save().isDisable());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void editSelectionAndDraftStayWithTabAndApplyCommitsAtomically() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                SceneDocument first = document(view.tabs().getTabs().getFirst());
                first.installModel(ObjReader.read("v -1 -1 0\nv 1 -1 0\nv 0 1 0\nf 1 2 3"), Path.of("edit.obj"), 1);
                view.add().fire();
                SceneDocument second = document(view.tabs().getTabs().getLast());
                second.installModel(ObjReader.read("v -1 -1 0\nv 1 -1 0\nv 0 1 0\nf 1 2 3"), Path.of("second.obj"), 1);
                view.tabs().getSelectionModel().selectFirst();
                var root = view.stage().getScene().getRoot();
                root.applyCss();
                root.layout();
                var viewport = (javafx.scene.layout.StackPane) root.lookup("#viewport");
                var canvas = (javafx.scene.canvas.Canvas) root.lookup("#canvas");
                ((Button) root.lookup("#editMode")).fire();
                var p0 = projected(first, canvas, 0);
                var p1 = projected(first, canvas, 1);
                clickCanvas(canvas, p0.x(), p0.y(), false);
                clickCanvas(canvas, p1.x(), p1.y(), true);
                assertTrue(((javafx.scene.control.Label) root.lookup("#geometryStatus")).getText().contains("2 selected"));
                clickCanvas(canvas, p1.x(), p1.y(), true);
                assertTrue(((javafx.scene.control.Label) root.lookup("#geometryStatus")).getText().contains("1 selected"));
                view.tabs().getSelectionModel().selectLast();
                assertFalse(view.save().isDisable());
                ((Button) root.lookup("#editMode")).fire();
                assertTrue(second.isEditing());
                ((Button) root.lookup("#applyGeometry")).fire();
                assertTrue(second.getModel().isObjSourceCurrent()); // No-op Apply doesn't invalidate OBJ provenance.
                view.tabs().getSelectionModel().selectFirst();
                assertTrue(((javafx.scene.control.Label) root.lookup("#geometryStatus")).getText().contains("1 selected"));
                viewport.requestFocus();
                press(viewport, KeyCode.X);
                ((Button) root.lookup("#applyGeometry")).fire();
                assertFalse(first.isEditing());
                assertEquals(2, first.getModel().getVertexCount());
                assertEquals(0, first.getModel().getPolygonCount());
                assertFalse(first.getModel().isObjSourceCurrent());
                assertEquals(3, second.getModel().getVertexCount());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void faceModeAndFocusGuardWorkAndDisposalCancelsDraft() throws Exception {
        onFx(() -> {
            View view = openView();
            SceneDocument first = document(view.tabs().getTabs().getFirst());
            try {
                first.installModel(ObjReader.read("v -1 -1 0\nv 1 -1 0\nv 0 1 0\nf 1 2 3"), Path.of("edit.obj"), 1);
                view.add().fire();
                view.tabs().getSelectionModel().selectFirst();
                var root = view.stage().getScene().getRoot();
                root.applyCss();
                root.layout();
                var viewport = (javafx.scene.layout.StackPane) root.lookup("#viewport");
                var canvas = (javafx.scene.canvas.Canvas) root.lookup("#canvas");
                ((Button) root.lookup("#editMode")).fire();
                ((javafx.scene.control.ToggleButton) root.lookup("#selectFaces")).fire();
                clickCanvas(canvas, (canvas.getWidth() - 1) / 2, (canvas.getHeight() - 1) / 2, false);
                assertTrue(((javafx.scene.control.Label) root.lookup("#geometryStatus")).getText().contains("1 selected"));
                view.add().requestFocus();
                press(viewport, KeyCode.X);
                assertTrue(((javafx.scene.control.Label) root.lookup("#geometryStatus")).getText().contains("3 vertices / 1 faces"));
                viewport.requestFocus();
                press(viewport, KeyCode.X);
                assertTrue(((javafx.scene.control.Label) root.lookup("#geometryStatus")).getText().contains("3 vertices / 0 faces"));
            } finally {
                closeView(view);
            }
            assertFalse(first.isEditing());
            assertTrue(first.getModel().isObjSourceCurrent());
            return null;
        });
    }

    @Test
    void edgeModeDeletesIncidentFaceButPreservesVerticesAndBlankClickClearsSelection() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                SceneDocument first = document(view.tabs().getTabs().getFirst());
                first.installModel(ObjReader.read("v -1 -1 0\nv 1 -1 0\nv 0 1 0\nf 1 2 3"), Path.of("edit.obj"), 1);
                view.add().fire();
                view.tabs().getSelectionModel().selectFirst();
                var root = view.stage().getScene().getRoot();
                root.applyCss();
                root.layout();
                var viewport = (javafx.scene.layout.StackPane) root.lookup("#viewport");
                var canvas = (javafx.scene.canvas.Canvas) root.lookup("#canvas");
                ((Button) root.lookup("#editMode")).fire();
                ((javafx.scene.control.ToggleButton) root.lookup("#selectEdges")).fire();
                var a = projected(first, canvas, 0);
                var b = projected(first, canvas, 1);
                clickCanvas(canvas, (a.x() + b.x()) / 2, (a.y() + b.y()) / 2, false);
                var status = (javafx.scene.control.Label) root.lookup("#geometryStatus");
                assertTrue(status.getText().contains("1 selected"));
                clickCanvas(canvas, 1, 1, false);
                assertTrue(status.getText().contains("0 selected"));
                clickCanvas(canvas, (a.x() + b.x()) / 2, (a.y() + b.y()) / 2, false);
                viewport.requestFocus();
                press(viewport, KeyCode.X);
                assertTrue(status.getText().contains("3 vertices / 0 faces"));
                ((Button) root.lookup("#applyGeometry")).fire();
                assertEquals(3, first.getModel().getVertexCount());
                assertEquals(0, first.getModel().getPolygonCount());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void focusedTransformFieldStepsWithWheelAndShiftWithoutChangingOtherAxes() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                SceneDocument first = document(view.tabs().getTabs().getFirst());
                first.installModel(ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"), Path.of("wheel.obj"), 1);
                view.add().fire();
                view.tabs().getSelectionModel().selectFirst();
                var root = view.stage().getScene().getRoot();
                root.applyCss();
                root.layout();
                var scale = (TextField) root.lookup("#scaleX");
                var rotation = (TextField) root.lookup("#rotationY");
                var position = (TextField) root.lookup("#positionZ");
                scale.requestFocus();
                wheel(scale, 40, false);
                wheel(scale, 40, false);
                assertEquals(1.2f, first.getTransform().getScale().x);
                wheel(scale, -40, true);
                assertEquals(.2f, first.getTransform().getScale().x);
                assertEquals(1, first.getTransform().getScale().y);
                rotation.requestFocus();
                wheel(rotation, 40, false);
                wheel(rotation, 40, true);
                assertEquals(Math.toRadians(11), first.getTransform().getRotation().y, 1e-6);
                wheel(scale, 40, false); // Hovering an inactive field does not edit it.
                assertEquals(.2f, first.getTransform().getScale().x);
                position.requestFocus();
                wheel(position, 40, false);
                wheel(position, -40, true);
                assertEquals(-.9f, first.getTransform().getTranslation().z);
                position.setText("invalid");
                wheel(position, 40, false);
                assertEquals(-.9f, first.getTransform().getTranslation().z);
                assertEquals("invalid", position.getText());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    private static void wheel(TextField field, double delta, boolean shift) {
        Event.fireEvent(field, new javafx.scene.input.ScrollEvent(javafx.scene.input.ScrollEvent.SCROLL,
                0, 0, 0, 0, shift, false, false, false, false, false,
                0, delta, 0, delta,
                javafx.scene.input.ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                javafx.scene.input.ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
    }

    @Test
    void malformedObjShowsAnOkDialogAndPreservesTheExistingModel(@TempDir Path directory) throws Exception {
        Path bad = directory.resolve("bad.obj");
        Files.writeString(bad, "v 0 0 0\nv invalid 0 0\nf 1 1 1\n");
        View view = onFx(ApplicationStartupTest::openView);
        var original = ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3");
        var dialogShown = new CompletableFuture<javafx.scene.control.DialogPane>();
        javafx.collections.ListChangeListener<javafx.stage.Window> windows = change -> {
            while (change.next()) {
                for (var window : change.getAddedSubList()) {
                    if (window instanceof Stage stage && stage.getOwner() == view.stage()) {
                        var node = stage.getScene().getRoot().lookup(".dialog-pane");
                        if (node instanceof javafx.scene.control.DialogPane pane) dialogShown.complete(pane);
                    }
                }
            }
        };
        try {
            var failure = new CompletableFuture<Throwable>();
            onFx(() -> {
                javafx.stage.Window.getWindows().addListener(windows);
                var scene = document(view.tabs().getTabs().getFirst());
                scene.installModel(original, directory.resolve("original.obj"), 1);
                var task = view.controller().loadModel(scene, bad);
                task.addEventHandler(WorkerStateEvent.WORKER_STATE_FAILED, event -> failure.complete(task.getException()));
                return null;
            });
            assertInstanceOf(com.cgvsu.objreader.ObjReaderException.class, failure.get(10, TimeUnit.SECONDS));
            var shownPane = dialogShown.get(10, TimeUnit.SECONDS);
            onFx(() -> {
                var scene = document(view.tabs().getTabs().getFirst());
                assertSame(original, scene.getModel());
                assertFalse(scene.isBusy());
                var pane = shownPane;
                assertEquals("Invalid OBJ file", pane.getHeaderText());
                assertTrue(pane.getContentText().contains("Line 2"));
                assertTrue(pane.getContentText().contains("bad.obj"));
                assertNotNull(pane.getExpandableContent());
                ((Button) pane.lookupButton(javafx.scene.control.ButtonType.OK)).fire();
                return null;
            });
        } finally {
            onFx(() -> {
                javafx.stage.Window.getWindows().removeListener(windows);
                closeView(view);
                return null;
            });
        }
    }

    @Test
    void renderFailurePausesOnlyTheFailingSceneUntilExplicitRetry() throws Exception {
        onFx(() -> {
            var workspace = new com.cgvsu.scene.SceneWorkspace();
            var first = workspace.getActiveDocument();
            var pane = new javafx.scene.layout.StackPane();
            pane.resize(400, 300);
            var canvas = new javafx.scene.canvas.Canvas();
            var failures = new java.util.concurrent.atomic.AtomicInteger();
            var attempts = new java.util.concurrent.atomic.AtomicInteger();
            var viewport = new SceneViewport(canvas, pane, workspace, failure -> failures.incrementAndGet(), () -> {
                attempts.incrementAndGet();
                if (workspace.getActiveDocument() == first)
                    throw new IllegalStateException("synthetic drawing failure");
            });
            try {
                viewport.render();
                viewport.render();
                viewport.render();
                assertEquals(1, failures.get());
                assertEquals(1, attempts.get());
                assertTrue(viewport.isPaused());
                workspace.createScene();
                viewport.render();
                assertFalse(viewport.isPaused());
                assertEquals(2, attempts.get());
                workspace.select(first);
                viewport.render();
                assertEquals(1, failures.get());
                viewport.invalidate();
                viewport.render();
                assertEquals(1, failures.get());
                viewport.retryPreview();
                viewport.render();
                assertEquals(2, failures.get());
            } finally {
                viewport.dispose();
            }
            return null;
        });
    }

    @Test
    void failureBeforeStartingAWorkerReleasesTheSaveLease() throws Exception {
        onFx(() -> {
            var workspace = new com.cgvsu.scene.SceneWorkspace();
            var scene = workspace.getActiveDocument();
            scene.installModel(ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"), Path.of("source.obj"), 1);
            var operations = new SceneFileOperations(workspace, () -> 1,
                    () -> {
                        throw new IllegalStateException("synthetic UI refresh failure");
                    },
                    (title, document, file, failure) -> fail("No worker was started"));
            try {
                assertThrows(IllegalStateException.class, () -> operations.save(scene, Path.of("unused.obj")));
                assertFalse(scene.isBusy());
                scene.getModel().setVertex(0, new com.cgvsu.math.Vector3f(2, 0, 0));
                assertTrue(operations.requestClose(() -> fail("Already idle")));
            } finally {
                operations.dispose();
            }
            return null;
        });
    }

    @Test
    void ioFailureAfterTaskCancellationIsReportedAndCancelsPendingClose() throws Exception {
        var workspace = new com.cgvsu.scene.SceneWorkspace();
        var scene = workspace.getActiveDocument();
        scene.installModel(ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"), Path.of("source.obj"), 1);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var reported = new CompletableFuture<Throwable>();
        var finished = new CompletableFuture<Void>();
        var closed = new AtomicBoolean();
        var problem = new IOException("synthetic late I/O failure");
        var operations = new SceneFileOperations(workspace, () -> 1,
                () -> {
                    if (!scene.isBusy()) finished.complete(null);
                },
                (title, document, file, failure) -> reported.complete(failure));
        try {
            var task = onFx(() -> operations.run(scene, true, "save", Path.of("unused.obj"), () -> {
                entered.countDown();
                boolean ready = false;
                while (!ready) {
                    try {
                        ready = release.await(10, TimeUnit.SECONDS);
                    } catch (InterruptedException ignored) { /* Model I/O which ignores cancellation. */ }
                }
                throw problem;
            }, result -> fail("Cancelled worker must not publish a result")));
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            onFx(() -> {
                task.cancel(true);
                assertFalse(operations.requestClose(() -> closed.set(true)));
                return null;
            });
            release.countDown();
            assertSame(problem, reported.get(10, TimeUnit.SECONDS));
            finished.get(10, TimeUnit.SECONDS);
            onFx(() -> {
                assertFalse(closed.get());
                assertFalse(operations.isClosing());
                assertFalse(scene.isBusy());
                scene.getModel().setVertex(0, new com.cgvsu.math.Vector3f(2, 0, 0));
                return null;
            });
        } finally {
            release.countDown();
            onFx(() -> {
                operations.dispose();
                return null;
            });
        }
    }

    @Test
    void failureApplyingWorkerResultIsReportedAndReleasesScene() throws Exception {
        var workspace = new com.cgvsu.scene.SceneWorkspace();
        var scene = workspace.getActiveDocument();
        var reported = new CompletableFuture<Throwable>();
        var finished = new CompletableFuture<Void>();
        var problem = new IllegalArgumentException("synthetic result validation failure");
        var operations = new SceneFileOperations(workspace, () -> 1,
                () -> {
                    if (!scene.isBusy()) finished.complete(null);
                },
                (title, document, file, failure) -> reported.complete(failure));
        try {
            onFx(() -> operations.run(scene, false, "load", Path.of("unused.obj"), () -> 1,
                    result -> {
                        throw problem;
                    }));
            assertSame(problem, reported.get(10, TimeUnit.SECONDS));
            finished.get(10, TimeUnit.SECONDS);
            onFx(() -> {
                assertFalse(scene.isBusy());
                assertNull(scene.getModel());
                return null;
            });
        } finally {
            onFx(() -> {
                operations.dispose();
                return null;
            });
        }
    }

    private static com.cgvsu.editing.MeshPicker.Screen projected(SceneDocument document, javafx.scene.canvas.Canvas canvas, int index) {
        document.getCamera().setAspectRatio((float) (canvas.getWidth() / canvas.getHeight()));
        var mvp = document.getCamera().getProjectionMatrix();
        mvp.mul(document.getCamera().getViewMatrix());
        mvp.mul(document.getTransform().toMatrix());
        return new com.cgvsu.editing.MeshPicker(document.getModel()).frame(mvp, canvas.getWidth(), canvas.getHeight()).vertex(index);
    }

    private static void clickCanvas(javafx.scene.canvas.Canvas canvas, double x, double y, boolean shift) {
        var scene = canvas.localToScene(x, y);
        Event.fireEvent(canvas, new javafx.scene.input.MouseEvent(javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                scene.getX(), scene.getY(), scene.getX(), scene.getY(), javafx.scene.input.MouseButton.PRIMARY, 1,
                shift, false, false, false, false, false, false, false, false, true,
                new javafx.scene.input.PickResult(canvas, x, y)));
    }

    private static void press(javafx.scene.Node target, KeyCode code) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static SceneDocument document(Tab tab) {
        return (SceneDocument) tab.getUserData();
    }

    private static void closeView(View view) {
        view.controller().dispose();
        view.stage().close();
    }

    private record View(Stage stage, GuiController controller, TabPane tabs, Button add, MenuItem load, MenuItem save) {
    }
}
