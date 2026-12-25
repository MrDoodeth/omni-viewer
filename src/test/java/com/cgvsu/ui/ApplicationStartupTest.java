package com.cgvsu.ui;

import com.cgvsu.app.Simple3DViewer;
import com.cgvsu.editor.MeshPicker;
import com.cgvsu.error.ErrorDialogs;
import com.cgvsu.error.ErrorReport;
import com.cgvsu.io.SceneFileOperations;
import com.cgvsu.math.Vector3f;
import com.cgvsu.objreader.ObjReader;
import com.cgvsu.render_engine.RenderEngine;
import com.cgvsu.render_engine.ViewportFrame;
import com.cgvsu.scene.*;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.concurrent.WorkerStateEvent;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end wiring of the shared scene, object panels and asynchronous file operations.
 */
@EnabledIfEnvironmentVariable(named = "DISPLAY", matches = ".+")
class ApplicationStartupTest {
    private static final String TRIANGLE = "v -1 -1 0\nv 1 -1 0\nv 0 1 0\nf 1 2 3\n";
    private static final String UV_TRIANGLE = "v -1 -1 0\nv 1 -1 0\nv 0 1 0\nvt 0 0\nf 1/1 2/1 3/1\n";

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
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(20, TimeUnit.SECONDS);
    }

    private record View(Stage stage, GuiController controller) implements AutoCloseable {
        SceneDocument scene() {
            return controller.getSceneDocument();
        }

        SceneModel active() {
            return scene().getActiveModel();
        }

        @SuppressWarnings("unchecked")
        <T> T node(String id) {
            return (T) stage.getScene().getRoot().lookup("#" + id);
        }

        SceneModel add(String geometry) {
            var model = scene().addModel(ObjReader.read(geometry), Path.of("model.obj"), 1);
            controller.refreshSceneControls();
            return model;
        }

        void select(SceneModel model) {
            this.<ListView<SceneModel>>node("modelSelector").getSelectionModel().select(model);
        }

        void button(String id) {
            this.<Button>node(id).fire();
        }

        @Override
        public void close() {
            controller.dispose();
            stage.close();
        }
    }

    private static View openView() throws Exception {
        FXMLLoader loader = new FXMLLoader(Simple3DViewer.class.getResource("/com/cgvsu/fxml/gui.fxml"));
        BorderPane root = loader.load();
        Stage stage = new Stage();
        stage.setScene(new Scene(root, 1100, 800));
        stage.show();
        root.applyCss();
        root.layout();
        return new View(stage, loader.getController());
    }

    private static CompletableFuture<Void> observe(Task<?> task) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        task.addEventHandler(WorkerStateEvent.WORKER_STATE_SUCCEEDED, e -> done.complete(null));
        task.addEventHandler(WorkerStateEvent.WORKER_STATE_FAILED, e -> done.completeExceptionally(task.getException()));
        return done;
    }

    private static void answerDialog(View view, ButtonType answer) {
        Platform.runLater(() -> {
            var window = Window.getWindows().stream().filter(w -> w instanceof Stage s && s.getOwner() == view.stage).findFirst().orElseThrow();
            var pane = (DialogPane) window.getScene().getRoot().lookup(".dialog-pane");
            ((Button) pane.lookupButton(answer)).fire();
        });
    }

    private static void press(View view, KeyCode code) {
        StackPane viewport = view.node("viewport");
        viewport.requestFocus();
        Event.fireEvent(viewport, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static void click(View view, double x, double y) {
        click(view, x, y, false);
    }

    private static void click(View view, double x, double y, boolean shift) {
        Canvas canvas = view.node("canvas");
        var p = canvas.localToScene(x, y);
        Event.fireEvent(canvas, new MouseEvent(MouseEvent.MOUSE_CLICKED, p.getX(), p.getY(), p.getX(), p.getY(),
                MouseButton.PRIMARY, 1, shift, false, false, false, false, false, false, false, false, true,
                new PickResult(canvas, x, y)));
    }

    private static void mouse(StackPane viewport, javafx.event.EventType<MouseEvent> type,
                              MouseButton button, double x, double y) {
        boolean held = type != MouseEvent.MOUSE_RELEASED;
        Event.fireEvent(viewport, new MouseEvent(type, x, y, x, y, button, 1,
                false, false, false, false,
                held && button == MouseButton.PRIMARY, held && button == MouseButton.MIDDLE,
                held && button == MouseButton.SECONDARY, false, false, false,
                new PickResult(viewport, x, y)));
    }

    @Test
    void middleMousePanPreservesTotalDisplacementAcrossEventCounts() throws Exception {
        onFx(() -> {
            for (int events : new int[]{1, 4, 20}) {
                var scene = new SceneDocument();
                var viewport = new StackPane();
                var input = new CameraInput(viewport, scene);
                try {
                    var camera = scene.getCamera();
                    var position = camera.getPosition();
                    var target = camera.getTarget();
                    mouse(viewport, MouseEvent.MOUSE_PRESSED, MouseButton.MIDDLE, 100, 100);
                    for (int i = 1; i <= events; i++)
                        mouse(viewport, MouseEvent.MOUSE_DRAGGED, MouseButton.MIDDLE,
                                100 + 40.0 * i / events, 100 + 20.0 * i / events);
                    mouse(viewport, MouseEvent.MOUSE_RELEASED, MouseButton.MIDDLE, 140, 120);
                    // Same 40×20-pixel gesture must preserve its length, not just its direction.
                    var expected = new Vector3f(4.8, 2.4, 0);
                    assertTrue(expected.approxEquals(camera.getPosition().subtract(position)), "Events: " + events);
                    assertTrue(expected.approxEquals(camera.getTarget().subtract(target)), "Events: " + events);
                } finally {
                    input.dispose();
                }
            }
            return null;
        });
    }

    @Test
    void mouseReleaseStopsMatchingDragForMiddleAndRightButtons() throws Exception {
        onFx(() -> {
            for (var button : List.of(MouseButton.MIDDLE, MouseButton.SECONDARY)) {
                var scene = new SceneDocument();
                var viewport = new StackPane();
                var input = new CameraInput(viewport, scene);
                try {
                    mouse(viewport, MouseEvent.MOUSE_PRESSED, button, 100, 100);
                    mouse(viewport, MouseEvent.MOUSE_DRAGGED, button, 120, 110);
                    mouse(viewport, MouseEvent.MOUSE_RELEASED, button, 120, 110);
                    var position = scene.getCamera().getPosition();
                    var target = scene.getCamera().getTarget();
                    mouse(viewport, MouseEvent.MOUSE_DRAGGED, MouseButton.NONE, 150, 140);
                    assertEquals(position, scene.getCamera().getPosition(), button.toString());
                    assertEquals(target, scene.getCamera().getTarget(), button.toString());
                } finally {
                    input.dispose();
                }
            }
            return null;
        });
    }

    @Test
    void middleMouseDragMovesSharedCameraAndRightMouseDragStillRotates() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                StackPane viewport = view.node("viewport");
                var camera = view.scene().getCamera();
                var position = camera.getPosition();
                var target = camera.getTarget();
                for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_DRAGGED, MouseEvent.MOUSE_RELEASED)) {
                    double x = type == MouseEvent.MOUSE_PRESSED ? 100 : 120;
                    Event.fireEvent(viewport, new MouseEvent(type, x, 100, x, 100,
                            MouseButton.MIDDLE, 1, false, false, false, false,
                            false, type != MouseEvent.MOUSE_RELEASED, false, false, false, false,
                            new PickResult(viewport, x, 100)));
                }
                var translation = camera.getPosition().subtract(position);
                assertTrue(translation.length() > 0);
                assertEquals(target.add(translation), camera.getTarget());
                position = camera.getPosition();
                target = camera.getTarget();
                for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_DRAGGED, MouseEvent.MOUSE_RELEASED)) {
                    double x = type == MouseEvent.MOUSE_PRESSED ? 100 : 120;
                    Event.fireEvent(viewport, new MouseEvent(type, x, 100, x, 100,
                            MouseButton.SECONDARY, 1, false, false, false, false,
                            false, false, type != MouseEvent.MOUSE_RELEASED, false, false, false,
                            new PickResult(viewport, x, 100)));
                }
                assertEquals(position, camera.getPosition());
                assertNotEquals(target, camera.getTarget());
            }
            return null;
        });
    }

    @Test
    void startsEmptyWithoutAnyTabOrNewSceneCommand() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                assertNull(view.active());
                assertTrue(view.scene().getModels().isEmpty());
                assertTrue(view.stage.getScene().getRoot().lookupAll(".tab-pane").isEmpty());
                assertNotNull(view.node("modelSelector"));
                assertNotNull(view.node("lightSelector"));
                assertTrue(view.<Label>node("emptySceneHint").isVisible());
                BorderPane root = (BorderPane) view.stage.getScene().getRoot();
                var menu = ((MenuBar) root.getTop()).getMenus().getFirst();
                assertEquals(2, menu.getItems().size());
                assertTrue(menu.getItems().get(1).isDisable());
                assertNotNull(menu.getItems().get(1).getAccelerator());
            }
            return null;
        });
    }

    @Test
    void modelsPanelSelectsIndependentTransformsAndTextureSettings() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var first = view.add(UV_TRIANGLE);
                first.getTransform().setTranslation(new Vector3f(2, 0, 0));
                first.setTexture(new TextureData(Path.of("first.png"), 1, 1, new int[]{0xffff0000}));
                first.setRenderSettings(new RenderSettings(true, true, true, 0xabcdef));
                var second = view.add(TRIANGLE);
                view.select(first);
                assertSame(first, view.active());
                assertEquals("2.00", view.<TextField>node("positionX").getText());
                assertEquals("first.png", view.<Label>node("textureName").getText());
                assertTrue(view.<CheckBox>node("renderTexture").isSelected());
                view.select(second);
                assertEquals("0.00", view.<TextField>node("positionX").getText());
                assertEquals("No texture", view.<Label>node("textureName").getText());
                assertTrue(view.<CheckBox>node("renderTexture").isDisabled());
            }
            return null;
        });
    }

    @Test
    void visibilityAndRemovalDoNotDeleteOtherObjectsOrCameras() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var first = view.add(TRIANGLE);
                var second = view.add(TRIANGLE);
                view.<CheckBox>node("modelVisible").fire();
                assertFalse(second.isVisible());
                assertTrue(first.isVisible());
                view.button("removeModel");
                assertSame(first, view.active());
                view.button("removeModel");
                assertNull(view.active());
                assertEquals(1, view.scene().getCameras().size());
                assertTrue(view.<Label>node("emptySceneHint").isVisible());
            }
            return null;
        });
    }

    @Test
    void changedModelRemovalAsksBeforeDiscarding() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var model = view.add(TRIANGLE);
                model.getTransform().setTranslation(new Vector3f(2, 0, 0));
                answerDialog(view, ButtonType.CANCEL);
                view.button("removeModel");
                assertSame(model, view.active());
                answerDialog(view, ButtonType.OK);
                view.button("removeModel");
                assertNull(view.active());
            }
            return null;
        });
    }

    @Test
    void camerasAreSharedAcrossObjectSelectionAndLastCannotBeRemoved() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var first = view.add(TRIANGLE);
                view.add(TRIANGLE);
                var original = view.scene().getActiveCamera();
                view.button("addCamera");
                var added = view.scene().getActiveCamera();
                assertNotSame(original, added);
                view.select(first);
                assertSame(added, view.scene().getActiveCamera());
                view.<ComboBox<SceneCamera>>node("cameraSelector").getSelectionModel().select(original);
                assertSame(original, view.scene().getActiveCamera());
                view.button("deleteCamera");
                assertSame(added, view.scene().getActiveCamera());
                assertTrue(view.<Button>node("deleteCamera").isDisabled());
            }
            return null;
        });
    }

    @Test
    void lightsPanelAddsColorsPositionsIntensityAndAllowsRemovingAll() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                assertTrue(view.<CheckBox>node("lightFollowCamera").isSelected());
                assertTrue(view.<TextField>node("lightX").isDisabled());
                view.button("addLight");
                var light = view.scene().getLights().getLast();
                var picker = view.<ColorPicker>node("lightColor");
                picker.setValue(Color.RED);
                Event.fireEvent(picker, new ActionEvent());
                assertEquals(0xff0000, light.getColorRgb());
                var x = view.<TextField>node("lightX");
                x.setText("1.23456789012345");
                Event.fireEvent(x, new ActionEvent());
                assertEquals(1.23456789012345, light.getPosition().x);
                var intensity = view.<TextField>node("lightIntensity");
                intensity.setText("2.5");
                Event.fireEvent(intensity, new ActionEvent());
                assertEquals(2.5, light.getIntensity());
                intensity.setText("NaN");
                Event.fireEvent(intensity, new ActionEvent());
                assertEquals(2.5, light.getIntensity());
                view.<CheckBox>node("lightEnabled").fire();
                assertFalse(light.isEnabled());
                view.button("removeLight");
                view.button("removeLight");
                assertTrue(view.scene().getLights().isEmpty());
                assertTrue(view.<Button>node("removeLight").isDisabled());
                view.button("addLight");
                assertEquals(1, view.scene().getLights().size());
            }
            return null;
        });
    }

    @Test
    void editModeDeletesOnlyOnXAndCancelRestoresGeometry() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var object = view.add(TRIANGLE);
                Canvas canvas = view.node("canvas");
                view.button("editMode");
                view.<ToggleButton>node("selectFaces").fire();
                click(view, canvas.getWidth() / 2, canvas.getHeight() / 2);
                assertTrue(view.<Label>node("geometryStatus").getText().startsWith("1 selected"));
                press(view, KeyCode.DELETE);
                assertTrue(view.<Label>node("geometryStatus").getText().contains("1 faces"));
                press(view, KeyCode.X);
                assertTrue(view.<Label>node("geometryStatus").getText().contains("0 faces"));
                assertEquals(1, object.getModel().getPolygonCount());
                view.button("cancelGeometry");
                assertFalse(object.isEditing());
                assertEquals(1, object.getModel().getPolygonCount());
                assertFalse(object.hasUnsavedChanges());
            }
            return null;
        });
    }

    @Test
    void switchingModelsKeepsDraftAndSelectionUntilApply() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var first = view.add(TRIANGLE);
                Canvas canvas = view.node("canvas");
                view.button("editMode");
                view.<ToggleButton>node("selectFaces").fire();
                click(view, canvas.getWidth() / 2, canvas.getHeight() / 2);
                var second = view.add(TRIANGLE);
                second.getTransform().setTranslation(new Vector3f(5, 0, 0));
                view.select(first);
                assertTrue(first.isEditing());
                assertTrue(view.<Label>node("geometryStatus").getText().startsWith("1 selected"));
                press(view, KeyCode.X);
                view.button("applyGeometry");
                assertEquals(0, first.getModel().getPolygonCount());
                assertEquals(1, second.getModel().getPolygonCount());
                assertTrue(first.hasUnsavedChanges());
            }
            return null;
        });
    }

    @Test
    void windowCloseIncludesInactiveOpenDraftAndCancelKeepsIt() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var first = view.add(TRIANGLE);
                view.button("editMode");
                view.add(TRIANGLE);
                answerDialog(view, ButtonType.CANCEL);
                assertFalse(view.controller.requestClose());
                assertTrue(first.isEditing());
                answerDialog(view, ButtonType.OK);
                assertTrue(view.controller.requestClose());
                assertFalse(first.isEditing());
            }
            return null;
        });
    }

    @Test
    void transformFieldsPreserveDoublePrecisionAndRejectInvalidInput() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var object = view.add(TRIANGLE);
                var x = view.<TextField>node("positionX");
                x.setText("1.23456789012345");
                Event.fireEvent(x, new ActionEvent());
                assertEquals(1.23456789012345, object.getTransform().getTranslation().x);
                x.setText("Infinity");
                Event.fireEvent(x, new ActionEvent());
                assertEquals(1.23456789012345, object.getTransform().getTranslation().x);
                view.button("resetTransform");
                assertEquals(Vector3f.zero(), object.getTransform().getTranslation());
            }
            return null;
        });
    }

    @Test
    void exportDialogDefaultsToActiveObjectAndCanSelectAnotherOrCancel() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var first = view.add(TRIANGLE);
                var second = view.add(TRIANGLE);
                Platform.runLater(() -> {
                    var window = Window.getWindows().stream().filter(w -> w instanceof Stage s && s.getOwner() == view.stage).findFirst().orElseThrow();
                    var pane = (DialogPane) window.getScene().getRoot().lookup(".dialog-pane");
                    @SuppressWarnings("unchecked") var selector = (ComboBox<SceneModel>) pane.lookup("#exportModelSelector");
                    assertSame(second, selector.getValue());
                    selector.getSelectionModel().select(first);
                    ((CheckBox) pane.lookup("#applyExportTransforms")).setSelected(false);
                    ((Button) pane.lookupButton(ButtonType.OK)).fire();
                });
                var choice = ExportOptionsDialog.show(view.stage, view.scene()).orElseThrow();
                assertSame(first, choice.model());
                assertEquals(ExportMode.LOCAL_COORDINATES, choice.mode());
                answerDialog(view, ButtonType.CANCEL);
                assertTrue(ExportOptionsDialog.show(view.stage, view.scene()).isEmpty());
            }
            return null;
        });
    }

    @Test
    void exportDialogBlocksObjectWithOpenDraft() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                view.add(TRIANGLE);
                view.button("editMode");
                Platform.runLater(() -> {
                    var window = Window.getWindows().stream().filter(w -> w instanceof Stage s && s.getOwner() == view.stage).findFirst().orElseThrow();
                    var pane = (DialogPane) window.getScene().getRoot().lookup(".dialog-pane");
                    assertTrue(pane.lookupButton(ButtonType.OK).isDisabled());
                    ((Button) pane.lookupButton(ButtonType.CANCEL)).fire();
                });
                assertTrue(ExportOptionsDialog.show(view.stage, view.scene()).isEmpty());
            }
            return null;
        });
    }

    @Test
    void importAddsInsteadOfReplacingAndDoesNotResetExistingTransform(@TempDir Path directory) throws Exception {
        Path input = directory.resolve("input.obj");
        Files.writeString(input, TRIANGLE);
        var view = onFx(ApplicationStartupTest::openView);
        try {
            var first = onFx(() -> {
                var model = view.add(TRIANGLE);
                model.getTransform().setTranslation(new Vector3f(4, 0, 0));
                return model;
            });
            onFx(() -> observe(view.controller.loadModel(input))).get(20, TimeUnit.SECONDS);
            onFx(() -> {
                assertEquals(2, view.scene().getModels().size());
                assertNotSame(first, view.active());
                assertEquals(4, first.getTransform().getTranslation().x);
                assertTrue(first.hasUnsavedChanges());
                assertEquals(1, first.getModel().getPolygonCount());
                return null;
            });
        } finally {
            onFx(() -> {
                view.close();
                return null;
            });
        }
    }

    @Test
    void transformedExportRemainsBoundToObjectAndSnapshot(@TempDir Path directory) throws Exception {
        var view = onFx(ApplicationStartupTest::openView);
        Path output = directory.resolve("export.obj");
        try {
            var first = onFx(() -> view.add(TRIANGLE));
            onFx(() -> {
                first.getTransform().setTranslation(new Vector3f(10, 0, 0));
                var done = observe(view.controller.saveModel(first, output));
                first.getTransform().setTranslation(new Vector3f(20, 0, 0));
                view.add(TRIANGLE);
                return done;
            }).get(20, TimeUnit.SECONDS);
            assertEquals(9, ObjReader.readFile(output).getVertex(0).x);
            onFx(() -> {
                assertEquals(-1, first.getModel().getVertex(0).x);
                assertEquals(20, first.getTransform().getTranslation().x);
                assertTrue(first.hasUnsavedChanges());
                assertFalse(view.active().hasUnsavedChanges());
                return null;
            });
        } finally {
            onFx(() -> {
                view.close();
                return null;
            });
        }
    }

    @Test
    void localExportPreservesGeometryEditsButDoesNotMarkTransformSaved(@TempDir Path directory) throws Exception {
        var view = onFx(ApplicationStartupTest::openView);
        Path output = directory.resolve("local.obj");
        try {
            onFx(() -> {
                var object = view.add(TRIANGLE);
                object.getModel().setVertex(2, new Vector3f(0, 3, 0));
                object.getTransform().setTranslation(new Vector3f(10, 0, 0));
                return observe(view.controller.saveModel(object, output, ExportMode.LOCAL_COORDINATES));
            }).get(20, TimeUnit.SECONDS);
            var exported = ObjReader.readFile(output);
            assertEquals(-1, exported.getVertex(0).x);
            assertEquals(3, exported.getVertex(2).y);
            onFx(() -> {
                assertTrue(view.active().hasUnsavedChanges());
                view.active().getTransform().reset();
                assertFalse(view.active().hasUnsavedChanges());
                return null;
            });
        } finally {
            onFx(() -> {
                view.close();
                return null;
            });
        }
    }

    @Test
    void textureWorkerKeepsOriginatingObjectAndRemoveWorks(@TempDir Path directory) throws Exception {
        Path image = directory.resolve("texture.png");
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB), "png", image.toFile());
        var view = onFx(ApplicationStartupTest::openView);
        try {
            var first = onFx(() -> view.add(UV_TRIANGLE));
            onFx(() -> {
                var done = observe(view.controller.loadTexture(first, image));
                view.add(TRIANGLE);
                return done;
            }).get(20, TimeUnit.SECONDS);
            onFx(() -> {
                assertNull(view.active().getTexture());
                assertNotNull(first.getTexture());
                view.select(first);
                assertEquals("texture.png", view.<Label>node("textureName").getText());
                view.button("removeTexture");
                assertNull(first.getTexture());
                return null;
            });
        } finally {
            onFx(() -> {
                view.close();
                return null;
            });
        }
    }

    @Test
    void malformedImportPreservesObjectsAndShowsOkDialog(@TempDir Path directory) throws Exception {
        Path bad = directory.resolve("bad.obj");
        Files.writeString(bad, "v invalid 0 0");
        var view = onFx(ApplicationStartupTest::openView);
        try {
            var first = onFx(() -> view.add(TRIANGLE));
            var failed = onFx(() -> observe(view.controller.loadModel(bad)));
            assertThrows(java.util.concurrent.ExecutionException.class, () -> failed.get(20, TimeUnit.SECONDS));
            onFx(() -> {
                assertSame(first, view.active());
                assertEquals(1, view.scene().getModels().size());
                var window = Window.getWindows().stream().filter(w -> w instanceof Stage s && s.getOwner() == view.stage).findFirst().orElseThrow();
                var pane = (DialogPane) window.getScene().getRoot().lookup(".dialog-pane");
                assertTrue(pane.getContentText().contains("Line 1"));
                ((Button) pane.lookupButton(ButtonType.OK)).fire();
                return null;
            });
        } finally {
            onFx(() -> {
                view.close();
                return null;
            });
        }
    }

    @Test
    void failedTextureAndSourceExportPreserveState(@TempDir Path directory) throws Exception {
        var scene = new SceneDocument();
        var object = scene.addModel(ObjReader.read(TRIANGLE), directory.resolve("source.obj"), 1);
        var previous = new TextureData(Path.of("previous.png"), 1, 1, new int[]{0xffabcdef});
        object.setTexture(previous);
        object.getTransform().setTranslation(new Vector3f(1, 0, 0));
        var reported = new CompletableFuture<Throwable>();
        var operations = new SceneFileOperations(scene, () -> 1, () -> {
        }, (title, model, path, error) -> reported.complete(error));
        try {
            var failed = onFx(() -> observe(operations.loadTexture(object, directory.resolve("missing.png"))));
            assertThrows(java.util.concurrent.ExecutionException.class, () -> failed.get(20, TimeUnit.SECONDS));
            reported.get(20, TimeUnit.SECONDS);
            assertSame(previous, object.getTexture());
            assertTrue(object.hasUnsavedChanges());
            var sourceExport = onFx(() -> observe(operations.save(object, object.getModelPath())));
            assertThrows(java.util.concurrent.ExecutionException.class, () -> sourceExport.get(20, TimeUnit.SECONDS));
            assertFalse(Files.exists(object.getModelPath()));
            assertTrue(object.hasUnsavedChanges());
        } finally {
            onFx(() -> {
                operations.dispose();
                return null;
            });
        }
    }

    @Test
    void removingModelDuringTextureLoadDiscardsLateResult(@TempDir Path directory) throws Exception {
        Path image = directory.resolve("texture.png");
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", image.toFile());
        var scene = new SceneDocument();
        var first = scene.addModel(ObjReader.read(TRIANGLE), Path.of("first.obj"), 1);
        var second = scene.addModel(ObjReader.read(TRIANGLE), Path.of("second.obj"), 1);
        var operations = new SceneFileOperations(scene, () -> 1, () -> {
        }, (t, m, p, e) -> fail(e));
        try {
            onFx(() -> {
                var done = observe(operations.loadTexture(first, image));
                scene.removeModel(first);
                return done;
            }).get(20, TimeUnit.SECONDS);
            assertNull(first.getTexture());
            assertNull(second.getTexture());
            assertSame(second, scene.getActiveModel());
        } finally {
            onFx(() -> {
                operations.dispose();
                return null;
            });
        }
    }

    @Test
    void closingDoesNotWaitForBusyObject() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                view.add(TRIANGLE).setBusy(true);
                assertTrue(view.controller.requestClose());
            }
            return null;
        });
    }

    @Test
    void errorDialogsAreImmediateAndIndependent() throws Exception {
        onFx(() -> {
            try (var view = openView(); var dialogs = new ErrorDialogs(() -> view.stage)) {
                var report = ErrorReport.unexpected("test", new IllegalArgumentException("synthetic"));
                dialogs.show(report);
                dialogs.show(report);
                assertEquals(2, Window.getWindows().stream().filter(w -> w instanceof Stage s && s.getOwner() == view.stage).count());
            }
            return null;
        });
    }

    @Test
    void twoModelsShareDepthRegardlessOfDrawOrderIncludingWireframe() throws Exception {
        onFx(() -> {
            var scene = new SceneDocument();
            var near = scene.addModel(ObjReader.read(TRIANGLE), Path.of("near.obj"), 1);
            var far = scene.addModel(ObjReader.read(TRIANGLE), Path.of("far.obj"), 1);
            scene.getCamera().setPose(new Vector3f(0, 0, 5), Vector3f.zero());
            near.getTransform().setTranslation(new Vector3f(0, 0, 1));
            near.setRenderSettings(new RenderSettings(false, false, false, 0xff0000));
            far.setRenderSettings(new RenderSettings(true, false, false, 0x0000ff));
            var a = ViewportFrame.capture(scene, near, near.getModel(), 100, 100);
            var b = ViewportFrame.capture(scene, far, far.getModel(), 100, 100);
            int[] reference = null;
            for (var order : List.of(List.of(a, b), List.of(b, a))) {
                Canvas canvas = new Canvas(100, 100);
                RenderEngine.renderScene(canvas.getGraphicsContext2D(), order, 100, 100, 0x00ff00);
                var image = canvas.snapshot(null, null);
                assertEquals(0xffff0000, image.getPixelReader().getArgb(50, 50));
                int[] pixels = new int[10000];
                image.getPixelReader().getPixels(0, 0, 100, 100, javafx.scene.image.PixelFormat.getIntArgbInstance(), pixels, 0, 100);
                if (reference == null) reference = pixels;
                else assertArrayEquals(reference, pixels);
            }
            return null;
        });
    }

    @Test
    void allEightModesRenderWithoutMutatingGeometry() throws Exception {
        onFx(() -> {
            var scene = new SceneDocument();
            var object = scene.addModel(ObjReader.read(UV_TRIANGLE), Path.of("a.obj"), 1);
            object.setTexture(new TextureData(Path.of("red.png"), 1, 1, new int[]{0xffff0000}));
            long revision = object.getModel().getRevision();
            for (int mask = 0; mask < 8; mask++) {
                object.setRenderSettings(new RenderSettings((mask & 1) != 0, (mask & 2) != 0, (mask & 4) != 0, 0xffffff));
                Canvas canvas = new Canvas(100, 100);
                RenderEngine.render(canvas.getGraphicsContext2D(), ViewportFrame.capture(scene, object, object.getModel(), 100, 100), 0x00ff00);
                int color = canvas.snapshot(null, null).getPixelReader().getArgb(50, 50);
                assertNotEquals(0xff000000, color);
                if ((mask & 2) != 0) assertEquals(0, color & 0x00ffff);
            }
            assertEquals(revision, object.getModel().getRevision());
            assertFalse(object.hasUnsavedChanges());
            return null;
        });
    }

    @Test
    void rendererKeepsTriangleCrossingCameraPlane() throws Exception {
        onFx(() -> {
            var scene = new SceneDocument();
            var object = scene.addModel(ObjReader.read("v -.5 -.5 0\nv .5 -.5 0\nv 0 .5 1.1\nf 1 2 3"), Path.of("clip.obj"), 1);
            scene.getCamera().setPose(new Vector3f(0, 0, 1), Vector3f.zero());
            object.setRenderSettings(new RenderSettings(false, false, false, 0xff0000));
            Canvas canvas = new Canvas(80, 80);
            RenderEngine.render(canvas.getGraphicsContext2D(), ViewportFrame.capture(scene, object, object.getModel(), 80, 80), 0);
            var pixels = canvas.snapshot(null, null).getPixelReader();
            int count = 0;
            for (int y = 0; y < 80; y++) for (int x = 0; x < 80; x++) if (pixels.getArgb(x, y) == 0xffff0000) count++;
            assertTrue(count > 0);
            return null;
        });
    }

    @Test
    void fxmlPanelsRemainStandaloneAndLayoutResizes() throws Exception {
        onFx(() -> {
            for (String file : List.of("models", "lights", "cameras", "geometry-editor", "transform-panel", "scene-settings", "export-options")) {
                FXMLLoader loader = new FXMLLoader(Simple3DViewer.class.getResource("/com/cgvsu/fxml/" + file + ".fxml"));
                assertNotNull(loader.load());
                assertNotNull(loader.getController());
            }
            try (var view = openView()) {
                for (double width : new double[]{700, 1400, 800}) {
                    view.stage.setWidth(width);
                    var root = view.stage.getScene().getRoot();
                    root.applyCss();
                    root.layout();
                    assertTrue(view.<Canvas>node("canvas").getWidth() > 0);
                    assertTrue(view.<Canvas>node("canvas").getHeight() > 0);
                }
            }
            return null;
        });
    }

    @Test
    void focusedTransformFieldStepsWithWheelAndShift() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var object = view.add(TRIANGLE);
                var field = view.<TextField>node("scaleX");
                field.requestFocus();
                for (boolean shift : new boolean[]{false, true}) {
                    Event.fireEvent(field, new ScrollEvent(ScrollEvent.SCROLL, 0, 0, 0, 0,
                            shift, false, false, false, false, false, 0, 40, 0, 40,
                            ScrollEvent.HorizontalTextScrollUnits.NONE, 0, ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
                }
                assertEquals(2.1, object.getTransform().getScale().x);
                assertEquals(1, object.getTransform().getScale().y);
            }
            return null;
        });
    }

    private static List<String> panelTitles(Parent container) {
        List<String> titles = new ArrayList<>();
        for (var child : container.getChildrenUnmodifiable()) {
            if (child instanceof TitledPane pane) titles.add(pane.getText());
            else if (child instanceof Parent nested) titles.addAll(panelTitles(nested));
        }
        return titles;
    }

    private static void wheel(TextField field, double dx, double dy, boolean shift, boolean control,
                              boolean direct, boolean inertia) {
        Event.fireEvent(field, new ScrollEvent(ScrollEvent.SCROLL, 0, 0, 0, 0,
                shift, control, false, false, direct, inertia, dx, dy, dx, dy,
                ScrollEvent.HorizontalTextScrollUnits.NONE, 0, ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
    }

    @Test
    void decimalFieldsShowTwoPlacesWithoutLosingStoredPrecision() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var object = view.add(TRIANGLE);
                var transform = view.<TextField>node("positionX");
                transform.requestFocus();
                transform.setText("1.23456789012345");
                Event.fireEvent(transform, new ActionEvent());
                assertEquals("1.23", transform.getText());
                assertEquals(1.23456789012345, object.getTransform().getTranslation().x);
                view.<TextField>node("positionY").requestFocus();
                assertEquals(1.23456789012345, object.getTransform().getTranslation().x);
                transform.requestFocus();
                wheel(transform, 0, 40, false, false, false, false);
                assertEquals("1.33", transform.getText());
                assertEquals(1.33456789012345, object.getTransform().getTranslation().x, 1e-14);

                view.button("addLight");
                var light = view.scene().getLights().getLast();
                var x = view.<TextField>node("lightX");
                x.requestFocus();
                x.setText("2.3456789012345");
                Event.fireEvent(x, new ActionEvent());
                assertEquals("2.35", x.getText());
                view.<TextField>node("lightY").requestFocus();
                assertEquals(2.3456789012345, light.getPosition().x);
                x.requestFocus();
                wheel(x, 0, 40, false, false, false, false);
                assertEquals("2.45", x.getText());
                assertEquals(2.4456789012345, light.getPosition().x, 1e-14);
                assertEquals("1.00", view.<TextField>node("lightIntensity").getText());
                assertEquals("0.00", view.<TextField>node("rotationX").getText());
            }
            return null;
        });
    }

    @Test
    void activeModelOverlayFollowsSelectionAndDoesNotInterceptMouse() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var label = view.<Label>node("activeModelOverlay");
                assertFalse(label.isVisible());
                assertTrue(label.isMouseTransparent());
                var first = view.add(TRIANGLE);
                assertTrue(label.isVisible());
                assertEquals("Active: " + first.getDisplayName(), label.getText());
                var second = view.add(TRIANGLE);
                assertEquals("Active: " + second.getDisplayName(), label.getText());
                view.select(first);
                assertEquals("Active: " + first.getDisplayName(), label.getText());
                view.button("removeModel");
                assertEquals("Active: " + second.getDisplayName(), label.getText());
                view.button("removeModel");
                assertFalse(label.isVisible());
            }
            return null;
        });
    }

    @Test
    void sidebarGroupsModelSettingsBeforeLightsAndCamerasWithoutFooterOrModelCaption() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                BorderPane root = (BorderPane) view.stage.getScene().getRoot();
                assertNull(root.getBottom());
                assertNull(view.node("activeModelName"));
                var sidebar = (Parent) ((ScrollPane) root.getRight()).getContent();
                assertEquals(List.of("Models", "Transform", "Texture", "Rendering", "Lights", "Cameras"), panelTitles(sidebar));
                var sceneGroup = (javafx.scene.layout.VBox) sidebar.getChildrenUnmodifiable().getLast();
                assertEquals(0, sceneGroup.getPadding().getTop());
                view.add(TRIANGLE);
                assertNull(view.node("activeModelName"));
            }
            return null;
        });
    }

    @Test
    void focusedLightCoordinatesStepWithWheelAndShiftIncludingHorizontalScroll() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                view.button("addLight");
                var light = view.scene().getLights().getLast();
                for (String id : List.of("lightX", "lightY", "lightZ")) {
                    var field = view.<TextField>node(id);
                    field.requestFocus();
                    field.setText("0");
                    Event.fireEvent(field, new ActionEvent());
                    wheel(field, 0, 40, false, false, false, false);
                    assertEquals(.1, Double.parseDouble(field.getText()));
                    wheel(field, 40, 0, true, false, false, false);
                    assertEquals(1.1, Double.parseDouble(field.getText()));
                    wheel(field, 0, -40, false, false, false, false);
                    assertEquals(1, Double.parseDouble(field.getText()));
                }
                assertEquals(new Vector3f(1, 1, 1), light.getPosition());
                var x = view.<TextField>node("lightX");
                x.requestFocus();
                x.setText("-2");
                Event.fireEvent(x, new ActionEvent());
                wheel(x, 0, 40, false, false, false, false);
                assertEquals(-1.9, light.getPosition().x);
            }
            return null;
        });
    }

    @Test
    void lightIntensityWheelClampsAtZeroAndTenAndKeepsInvalidInput() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var light = view.scene().getLights().getFirst();
                var field = view.<TextField>node("lightIntensity");
                field.requestFocus();
                wheel(field, 0, 40, false, false, false, false);
                assertEquals(1.1, light.getIntensity());
                wheel(field, 0, 40, true, false, false, false);
                assertEquals(2.1, light.getIntensity());
                field.setText("9.95");
                Event.fireEvent(field, new ActionEvent());
                wheel(field, 0, 40, false, false, false, false);
                assertEquals(10, light.getIntensity());
                wheel(field, 0, 40, true, false, false, false);
                assertEquals(10, light.getIntensity());
                field.setText("0.05");
                Event.fireEvent(field, new ActionEvent());
                wheel(field, 0, -40, false, false, false, false);
                assertEquals(0, light.getIntensity());
                wheel(field, 0, -40, true, false, false, false);
                assertEquals(0, light.getIntensity());
                field.setText("NaN");
                wheel(field, 0, 40, false, false, false, false);
                assertEquals("NaN", field.getText());
                assertEquals(0, light.getIntensity());
                assertTrue(field.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("invalid")));
            }
            return null;
        });
    }

    @Test
    void lightWheelIgnoresUnfocusedDisabledAndModifiedOrTouchScroll() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                view.button("addLight");
                var light = view.scene().getLights().getLast();
                var x = view.<TextField>node("lightX");
                var intensity = view.<TextField>node("lightIntensity");
                intensity.requestFocus();
                wheel(x, 0, 40, false, false, false, false);
                assertEquals(0, light.getPosition().x);
                x.requestFocus();
                wheel(x, 0, 40, false, true, false, false);
                wheel(x, 0, 40, false, false, true, false);
                wheel(x, 0, 40, false, false, false, true);
                assertEquals(0, light.getPosition().x);
                view.<CheckBox>node("lightFollowCamera").fire();
                assertTrue(x.isDisabled());
                var position = light.getPosition();
                wheel(x, 0, 40, false, false, false, false);
                assertEquals(position, light.getPosition());
            }
            return null;
        });
    }

    @Test
    void vertexMultiselectionFocusAndDraftAreLocalToObject() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var first = view.add(TRIANGLE);
                Canvas canvas = view.node("canvas");
                view.button("editMode");
                var capture = ViewportFrame.capture(view.scene(), first, first.getModel(), canvas.getWidth(), canvas.getHeight());
                var projected = new MeshPicker(first.getModel()).frame(capture.modelViewProjection(), canvas.getWidth(), canvas.getHeight());
                var a = projected.vertex(0);
                var b = projected.vertex(1);
                click(view, a.x(), a.y());
                click(view, b.x(), b.y(), true);
                assertTrue(view.<Label>node("geometryStatus").getText().startsWith("2 selected"));
                click(view, b.x(), b.y(), true);
                var second = view.add(TRIANGLE);
                second.getTransform().setTranslation(new Vector3f(5, 0, 0));
                view.select(first);
                assertTrue(view.<Label>node("geometryStatus").getText().startsWith("1 selected"));
                view.<ListView<SceneModel>>node("modelSelector").requestFocus();
                Event.fireEvent(view.<StackPane>node("viewport"), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.X, false, false, false, false));
                assertTrue(view.<Label>node("geometryStatus").getText().contains("3 vertices"));
                press(view, KeyCode.X);
                view.button("applyGeometry");
                assertEquals(2, first.getModel().getVertexCount());
                assertEquals(3, second.getModel().getVertexCount());
            }
            return null;
        });
    }

    @Test
    void hiddenObjectCannotBeDeletedUsingViewportShortcut() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var object = view.add(TRIANGLE);
                Canvas canvas = view.node("canvas");
                view.button("editMode");
                view.<ToggleButton>node("selectFaces").fire();
                click(view, canvas.getWidth() / 2, canvas.getHeight() / 2);
                view.<CheckBox>node("modelVisible").fire();
                press(view, KeyCode.X);
                assertTrue(view.<Label>node("geometryStatus").getText().contains("1 faces"));
                view.button("applyGeometry");
                assertEquals(1, object.getModel().getPolygonCount());
            }
            return null;
        });
    }

    @Test
    void otherModelOccludesSelectedFaceOverlayAndPicking() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var rear = view.add(TRIANGLE);
                Canvas canvas = view.node("canvas");
                view.button("editMode");
                view.<ToggleButton>node("selectFaces").fire();
                click(view, canvas.getWidth() / 2, canvas.getHeight() / 2);
                var front = view.add(TRIANGLE);
                front.getTransform().setTranslation(new Vector3f(0, 0, 1));
                front.setRenderSettings(new RenderSettings(false, false, false, 0x00ff00));
                view.select(rear);
                var image = canvas.snapshot(null, null);
                assertEquals(0xff00ff00, image.getPixelReader().getArgb((int) canvas.getWidth() / 2, (int) canvas.getHeight() / 2));
                click(view, canvas.getWidth() / 2, canvas.getHeight() / 2);
                assertTrue(view.<Label>node("geometryStatus").getText().startsWith("0 selected"));
            }
            return null;
        });
    }

    @Test
    void viewportWireframeUsesThemeColorAndToggleRemovesIt() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                view.add(TRIANGLE);
                Canvas canvas = view.node("canvas");
                int theme = 0xff000000 | ((int) Math.round(UiTheme.WIREFRAME.getRed() * 255) << 16)
                        | ((int) Math.round(UiTheme.WIREFRAME.getGreen() * 255) << 8) | (int) Math.round(UiTheme.WIREFRAME.getBlue() * 255);
                for (boolean visible : new boolean[]{true, false}) {
                    if (!visible) view.<CheckBox>node("renderWireframe").fire();
                    var image = canvas.snapshot(null, null);
                    boolean found = false;
                    for (int y = 0; y < (int) image.getHeight(); y++)
                        for (int x = 0; x < (int) image.getWidth(); x++)
                            if (image.getPixelReader().getArgb(x, y) == theme) found = true;
                    assertEquals(visible, found);
                }
            }
            return null;
        });
    }

    @Test
    void baseColorControlChangesOnlyActiveObjectDisplay() throws Exception {
        onFx(() -> {
            try (var view = openView()) {
                var first = view.add(TRIANGLE);
                var second = view.add(TRIANGLE);
                second.setVisible(false);
                view.select(first);
                long revision = first.getModel().getRevision();
                var color = view.<ColorPicker>node("baseColor");
                color.setValue(Color.web("#123456"));
                Event.fireEvent(color, new ActionEvent());
                Canvas canvas = view.node("canvas");
                assertEquals(0xff123456, canvas.snapshot(null, null).getPixelReader().getArgb((int) canvas.getWidth() / 2, (int) canvas.getHeight() / 2));
                assertEquals(RenderSettings.DEFAULT, second.getRenderSettings());
                assertEquals(revision, first.getModel().getRevision());
                assertFalse(first.hasUnsavedChanges());
            }
            return null;
        });
    }

    @Test
    void rendererPreservesSeparateUvIndicesAtSharedGeometrySeams() throws Exception {
        onFx(() -> {
            var scene = new SceneDocument();
            var object = scene.addModel(ObjReader.read("v -1 -1 0\nv 1 -1 0\nv 1 1 0\nv -1 1 0\nvt 0 0\nvt 1 1\nf 1/1 2/1 3/1\nf 1/2 3/2 4/2"), Path.of("seam.obj"), 1);
            object.setTexture(new TextureData(Path.of("seam.png"), 2, 2, new int[]{0xffff0000, 0xff00ff00, 0xff0000ff, 0xffffffff}));
            object.setRenderSettings(new RenderSettings(false, true, false, 0));
            Canvas canvas = new Canvas(80, 80);
            var frame = ViewportFrame.capture(scene, object, object.getModel(), 80, 80);
            RenderEngine.render(canvas.getGraphicsContext2D(), frame, 0);
            var image = canvas.snapshot(null, null);
            for (int face = 0; face < 2; face++) {
                var centroid = new Vector3f(face == 0 ? 1.0 / 3 : -1.0 / 3, face == 0 ? -1.0 / 3 : 1.0 / 3, 0);
                var ndc = com.cgvsu.render_engine.GraphicConveyor.multiplyMatrix4ByVector3(frame.modelViewProjection(), centroid);
                var pixel = com.cgvsu.render_engine.GraphicConveyor.vertexToPoint(ndc, 80, 80);
                assertEquals(face == 0 ? 0xff0000ff : 0xff00ff00, image.getPixelReader().getArgb((int) Math.round(pixel.x), (int) Math.round(pixel.y)));
            }
            return null;
        });
    }

    @Test
    void successfulExportMarksOnlyOriginCleanAndFailedOverwriteKeepsChanges(@TempDir Path directory) throws Exception {
        var scene = new SceneDocument();
        var first = scene.addModel(ObjReader.read(TRIANGLE), directory.resolve("first.obj"), 1);
        var second = scene.addModel(ObjReader.read(TRIANGLE), directory.resolve("second.obj"), 1);
        first.getTransform().setTranslation(new Vector3f(1, 0, 0));
        second.getTransform().setTranslation(new Vector3f(2, 0, 0));
        var reported = new CompletableFuture<Throwable>();
        var operations = new SceneFileOperations(scene, () -> 1, () -> {
        }, (t, m, p, e) -> reported.complete(e));
        try {
            Path output = directory.resolve("export.obj");
            onFx(() -> observe(operations.save(first, output))).get(20, TimeUnit.SECONDS);
            assertFalse(first.hasUnsavedChanges());
            assertTrue(second.hasUnsavedChanges());
            first.getTransform().setTranslation(new Vector3f(3, 0, 0));
            var failed = onFx(() -> observe(operations.save(first, output)));
            assertThrows(java.util.concurrent.ExecutionException.class, () -> failed.get(20, TimeUnit.SECONDS));
            assertInstanceOf(java.nio.file.FileAlreadyExistsException.class, reported.get(20, TimeUnit.SECONDS));
            assertTrue(first.hasUnsavedChanges());
            assertEquals(0, ObjReader.readFile(output).getVertex(0).x);
        } finally {
            onFx(() -> {
                operations.dispose();
                return null;
            });
        }
    }

    @Test
    void emptyEditedGeometryCanStillBeExportedAsBefore(@TempDir Path directory) throws Exception {
        var scene = new SceneDocument();
        var object = scene.addModel(ObjReader.read(TRIANGLE), Path.of("model.obj"), 1);
        object.getModel().setGeometry(List.of(), List.of(), List.of(), List.of());
        var operations = new SceneFileOperations(scene, () -> 1, () -> {
        }, (t, m, p, e) -> fail(e));
        try {
            Path output = directory.resolve("empty.obj");
            onFx(() -> observe(operations.save(object, output))).get(20, TimeUnit.SECONDS);
            assertEquals("", Files.readString(output));
            assertFalse(object.hasUnsavedChanges());
        } finally {
            onFx(() -> {
                operations.dispose();
                return null;
            });
        }
    }

    @Test
    void actualApplicationStartsAndDisposesWithoutTabControls() throws Exception {
        onFx(() -> {
            var app = new Simple3DViewer();
            var stage = new Stage();
            try {
                app.start(stage);
                assertTrue(stage.isShowing());
                assertNotNull(stage.getScene().getRoot().lookup("#modelSelector"));
                assertTrue(stage.getScene().getRoot().lookupAll(".tab-pane").isEmpty());
            } finally {
                app.stop();
                stage.close();
            }
            return null;
        });
    }

    @Test
    void sceneLightsTintBothObjectsButRespectPerObjectLightingToggle() throws Exception {
        onFx(() -> {
            var scene = new SceneDocument();
            var first = scene.addModel(ObjReader.read(TRIANGLE), Path.of("first.obj"), 1);
            var second = scene.addModel(ObjReader.read(TRIANGLE), Path.of("second.obj"), 1);
            scene.getCamera().setPose(new Vector3f(0, 0, 10), Vector3f.zero());
            first.getTransform().setTranslation(new Vector3f(-1.5, 0, 0));
            second.getTransform().setTranslation(new Vector3f(1.5, 0, 0));
            first.setRenderSettings(new RenderSettings(false, false, true, 0xffffff));
            second.setRenderSettings(new RenderSettings(false, false, true, 0xffffff));
            scene.getLights().getFirst().setColorRgb(0xff0000);
            var blue = scene.addLight();
            blue.setColorRgb(0x0000ff);
            blue.setFollowCamera(true);
            for (boolean lit : new boolean[]{true, false}) {
                second.setRenderSettings(new RenderSettings(false, false, lit, 0xffffff));
                var frames = scene.getModels().stream().map(object -> ViewportFrame.capture(scene, object, object.getModel(), 200, 100)).toList();
                Canvas canvas = new Canvas(200, 100);
                RenderEngine.renderScene(canvas.getGraphicsContext2D(), frames, 200, 100, 0);
                var image = canvas.snapshot(null, null);
                for (int i = 0; i < 2; i++) {
                    var ndc = com.cgvsu.render_engine.GraphicConveyor.multiplyMatrix4ByVector3(frames.get(i).modelViewProjection(), Vector3f.zero());
                    var p = com.cgvsu.render_engine.GraphicConveyor.vertexToPoint(ndc, 200, 100);
                    int color = image.getPixelReader().getArgb((int) Math.round(p.x), (int) Math.round(p.y));
                    assertTrue(((color >> 16) & 255) > 240);
                    assertTrue((color & 255) > 240);
                    assertEquals(i == 1 && !lit ? 255 : 128, (color >> 8) & 255);
                }
            }
            return null;
        });
    }
}
