package com.cgvsu.ui;

import com.cgvsu.app.Simple3DViewer;
import com.cgvsu.error.ErrorDialogs;
import com.cgvsu.error.ErrorReport;
import com.cgvsu.io.SceneFileOperations;
import com.cgvsu.math.Vector3f;
import com.cgvsu.objreader.ObjReader;
import com.cgvsu.scene.SceneDocument;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.concurrent.WorkerStateEvent;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "DISPLAY", matches = ".+")
class ApplicationStartupTest {
    private static final String TRIANGLE = "v -1 -1 0\nv 1 -1 0\nv 0 1 0\nf 1 2 3\n";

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

    private record View(Stage stage, GuiController controller, TabPane tabs, Button add, MenuItem save) {
        SceneDocument active() {
            return (SceneDocument) tabs.getSelectionModel().getSelectedItem().getUserData();
        }

        @SuppressWarnings("unchecked")
        <T> T node(String id) {
            return (T) stage.getScene().getRoot().lookup("#" + id);
        }
    }

    private static View openView() throws Exception {
        FXMLLoader loader = new FXMLLoader(Simple3DViewer.class.getResource("/com/cgvsu/fxml/gui.fxml"));
        BorderPane root = loader.load();
        Stage stage = new Stage();
        stage.setScene(new Scene(root, 1000, 700));
        stage.show();
        root.applyCss();
        root.layout();
        return new View(stage, loader.getController(), (TabPane) loader.getNamespace().get("sceneTabs"),
                (Button) loader.getNamespace().get("newSceneButton"),
                (MenuItem) loader.getNamespace().get("saveModelMenuItem"));
    }

    private static void closeView(View view) {
        view.controller.dispose();
        view.stage.close();
    }

    @Test
    void fileMenuKeepsOnlyModelCommandsWhileTextureLoadingStaysInWorkspace() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                MenuBar menuBar = (MenuBar) view.stage.getScene().getRoot().lookup(".menu-bar");
                Menu file = menuBar.getMenus().getFirst();
                assertEquals(3, file.getItems().size());
                assertTrue(file.getItems().stream().noneMatch(item -> item.getText().toLowerCase().contains("texture")));
                assertNotNull(view.<Button>node("loadTexture"));
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void viewportWireframeUsesThemeColorAndCanBeHidden() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                view.active().installModel(ObjReader.read(TRIANGLE), Path.of("wireframe.obj"), 1);
                view.add.fire();
                view.tabs.getSelectionModel().selectFirst();
                Canvas canvas = view.node("canvas");
                for (boolean visible : new boolean[]{true, false}) {
                    CheckBox wireframe = view.node("renderWireframe");
                    if (wireframe.isSelected() != visible) wireframe.fire();
                    var image = canvas.snapshot(null, null);
                    int count = 0;
                    for (int y = 0; y < (int) image.getHeight(); y++) {
                        for (int x = 0; x < (int) image.getWidth(); x++) {
                            if (image.getPixelReader().getColor(x, y).equals(UiTheme.WIREFRAME)) count++;
                        }
                    }
                    if (visible) assertTrue(count > 0, "Polygon contours must use the theme color");
                    else assertEquals(0, count);
                }
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void sceneSettingsExposeOnlyImplementedRenderFeaturesAndResetTransforms() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                assertTrue(view.<Button>node("loadTexture").isDisabled());
                assertTrue(view.<Button>node("deleteCamera").isDisabled());
                view.active().installModel(ObjReader.read(TRIANGLE), Path.of("model.obj"), 1);
                view.add.fire();
                view.tabs.getSelectionModel().selectFirst();
                assertFalse(view.<Button>node("loadTexture").isDisabled());
                assertTrue(view.<CheckBox>node("renderWireframe").isSelected());
                for (String id : new String[]{"renderTexture"}) {
                    assertTrue(view.<javafx.scene.Node>node(id).isDisabled(), id);
                }
                assertFalse(view.<CheckBox>node("renderWireframe").isDisabled());
                assertFalse(view.<ColorPicker>node("baseColor").isDisabled());
                assertFalse(view.<CheckBox>node("renderLighting").isDisabled());
                assertEquals("Show polygon edges", view.<CheckBox>node("renderWireframe").getTooltip().getText());
                TextField scale = view.node("scaleX");
                scale.setText("2");
                scale.fireEvent(new ActionEvent());
                assertTrue(view.active().hasUnsavedChanges());
                view.<Button>node("resetTransform").fire();
                assertEquals(1, view.active().getTransform().getScale().x);
                assertEquals(1, Float.parseFloat(scale.getText()));
                assertFalse(view.active().hasUnsavedChanges());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void filledRendererUsesUiColorWithoutChangingGeometryOrSavedState() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                var scene = view.active();
                scene.installModel(ObjReader.read(TRIANGLE), Path.of("model.obj"), 1);
                long revision = scene.getModel().getRevision();
                view.add.fire();
                view.tabs.getSelectionModel().selectFirst();
                view.<CheckBox>node("renderWireframe").fire();
                assertFalse(scene.getRenderSettings().wireframe());
                var color = view.<ColorPicker>node("baseColor");
                color.setValue(javafx.scene.paint.Color.web("#123456"));
                color.fireEvent(new ActionEvent());
                Canvas canvas = view.node("canvas");
                var image = canvas.snapshot(null, null);
                assertEquals(0xff123456, image.getPixelReader().getArgb((int) canvas.getWidth() / 2, (int) canvas.getHeight() / 2));
                assertEquals(revision, scene.getModel().getRevision());
                assertFalse(scene.hasUnsavedChanges());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void allEightRenderModesUseLoadedTextureAndSmoothLightingWithoutChangingGeometry() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                var scene = view.active();
                // One UV for three different vertices catches accidental use of vertex indices as UV indices.
                scene.installModel(ObjReader.read(TRIANGLE.replace("f 1 2 3", "vt 0 0\nf 1/1 2/1 3/1")), Path.of("uv.obj"), 1);
                scene.setTexture(new com.cgvsu.scene.TextureData(Path.of("loaded.png"), 2, 1, new int[]{0xffc86432, 0xffc86432}));
                String original = com.cgvsu.objwriter.ObjWriter.write(scene.getModel());
                long revision = scene.getModel().getRevision();
                view.add.fire();
                view.tabs.getSelectionModel().selectFirst();
                var rotation = view.<TextField>node("rotationY");
                rotation.setText("60");
                rotation.fireEvent(new ActionEvent());
                var color = view.<ColorPicker>node("baseColor");
                color.setValue(javafx.scene.paint.Color.web("#80a0c0"));
                color.fireEvent(new ActionEvent());
                int[] centers = new int[8];
                for (int mask = 0; mask < 8; mask++) {
                    int bit = 1;
                    for (String id : new String[]{"renderWireframe", "renderTexture", "renderLighting"}) {
                        CheckBox box = view.node(id);
                        assertFalse(box.isDisabled(), id);
                        if (box.isSelected() != ((mask & bit) != 0)) box.fire();
                        bit <<= 1;
                    }
                    Canvas canvas = view.node("canvas");
                    centers[mask] = canvas.snapshot(null, null).getPixelReader().getArgb((int) canvas.getWidth() / 2, (int) canvas.getHeight() / 2);
                }
                assertEquals(0xff80a0c0, centers[0]);
                assertEquals(0xffc86432, centers[2]);
                assertEquals(centers[0], centers[1]);
                assertEquals(centers[2], centers[3]);
                assertEquals(centers[4], centers[5]);
                assertEquals(centers[6], centers[7]);
                for (int mask : new int[]{4, 6}) {
                    int base = centers[mask & 2];
                    for (int shift : new int[]{0, 8, 16}) {
                        int before = (base >> shift) & 255, after = (centers[mask] >> shift) & 255;
                        assertTrue(after > before * .5 && after < before, "Lighting should shade the tilted face");
                    }
                }
                assertEquals(original, com.cgvsu.objwriter.ObjWriter.write(scene.getModel()));
                assertEquals(revision, scene.getModel().getRevision());
                assertTrue(scene.hasUnsavedChanges()); // Only the explicit rotation is unsaved, not rendering preparation.
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void rendererPreservesSeparateUvIndicesAtSharedGeometrySeams() throws Exception {
        onFx(() -> {
            var scene = new com.cgvsu.scene.SceneWorkspace().getActiveDocument();
            scene.installModel(ObjReader.read("v -1 -1 0\nv 1 -1 0\nv 1 1 0\nv -1 1 0\nvt 0 0\nvt 1 1\nf 1/1 2/1 3/1\nf 1/2 3/2 4/2"), Path.of("seam.obj"), 1);
            scene.setTexture(new com.cgvsu.scene.TextureData(Path.of("seam.png"), 2, 2,
                    new int[]{0xffff0000, 0xff00ff00, 0xff0000ff, 0xffffffff}));
            scene.setRenderSettings(new com.cgvsu.scene.RenderSettings(false, true, false, 0));
            Canvas canvas = new Canvas(80, 80);
            var frame = com.cgvsu.render_engine.ViewportFrame.capture(scene, scene.getModel(), 80, 80);
            com.cgvsu.render_engine.RenderEngine.render(canvas.getGraphicsContext2D(), frame, 0x7697e8);
            var image = canvas.snapshot(null, null);
            for (int face = 0; face < 2; face++) {
                var centroid = new Vector3f(face == 0 ? 1f / 3 : -1f / 3, face == 0 ? -1f / 3 : 1f / 3, 0);
                var ndc = com.cgvsu.render_engine.GraphicConveyor.multiplyMatrix4ByVector3(frame.modelViewProjection(), centroid);
                var pixel = com.cgvsu.render_engine.GraphicConveyor.vertexToPoint(ndc, 80, 80);
                assertEquals(face == 0 ? 0xff0000ff : 0xff00ff00,
                        image.getPixelReader().getArgb((int) Math.round(pixel.x), (int) Math.round(pixel.y)));
            }
            return null;
        });
    }

    @Test
    void rendererKeepsVisiblePartOfTriangleCrossingCameraPlane() throws Exception {
        onFx(() -> {
            var scene = new com.cgvsu.scene.SceneWorkspace().getActiveDocument();
            scene.installModel(ObjReader.read("v -.5 -.5 0\nv .5 -.5 0\nv 0 .5 1.1\nf 1 2 3"), Path.of("crossing.obj"), 1);
            scene.getCamera().setPose(new Vector3f(0, 0, 1), Vector3f.zero());
            scene.setRenderSettings(new com.cgvsu.scene.RenderSettings(false, false, false, 0x123456));
            Canvas canvas = new Canvas(80, 80);
            var frame = com.cgvsu.render_engine.ViewportFrame.capture(scene, scene.getModel(), 80, 80);
            com.cgvsu.render_engine.RenderEngine.render(canvas.getGraphicsContext2D(), frame, 0x7697e8);
            assertEquals(0xff123456, canvas.snapshot(null, null).getPixelReader().getArgb(40, 40));
            return null;
        });
    }

    @Test
    void cameraPanelCreatesSwitchesDeletesAndKeepsCamerasLocalToTabs() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                var scene = view.active();
                var first = scene.getActiveCamera();
                view.<Button>node("addCamera").fire();
                var second = scene.getActiveCamera();
                assertEquals(2, scene.getCameras().size());
                assertEquals(first.camera().getPosition(), second.camera().getPosition());
                second.camera().translate(new Vector3f(2, 0, 0));
                ComboBox<com.cgvsu.scene.SceneCamera> selector = view.node("cameraSelector");
                selector.getSelectionModel().select(first);
                assertSame(first, scene.getActiveCamera());
                assertNotEquals(first.camera().getPosition(), second.camera().getPosition());
                view.add.fire();
                assertEquals(1, selector.getItems().size());
                assertTrue(view.<Button>node("deleteCamera").isDisabled());
                view.tabs.getSelectionModel().selectFirst();
                assertEquals(2, selector.getItems().size());
                assertSame(first, selector.getValue());
                view.<Button>node("deleteCamera").fire();
                assertSame(second, scene.getActiveCamera());
                assertTrue(view.<Button>node("deleteCamera").isDisabled());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void settingsPanelBindsIndependentOptions() throws Exception {
        onFx(() -> {
            FXMLLoader loader = new FXMLLoader(Simple3DViewer.class.getResource("/com/cgvsu/fxml/scene-settings.fxml"));
            loader.load();
            SceneSettingsPanel panel = loader.getController();
            var scene = new com.cgvsu.scene.SceneWorkspace().getActiveDocument();
            scene.installModel(ObjReader.read("v 0 0 0\nv 1 0 0\nv 0 1 0\nvt 0 0\nf 1/1 2/1 3/1"), Path.of("uv.obj"), 1);
            scene.setTexture(new com.cgvsu.scene.TextureData(Path.of("a.png"), 1, 1, new int[]{0xffabcdef}));
            int[] changes = {0};
            panel.attach(() -> changes[0]++, () -> {
            }, () -> {
            });
            panel.showScene(scene);
            var wireframe = (CheckBox) loader.getNamespace().get("wireframe");
            var texture = (CheckBox) loader.getNamespace().get("texture");
            var lighting = (CheckBox) loader.getNamespace().get("lighting");
            assertFalse(texture.isDisabled());
            texture.fire();
            lighting.fire();
            wireframe.fire();
            assertEquals(new com.cgvsu.scene.RenderSettings(false, true, true,
                    com.cgvsu.scene.RenderSettings.DEFAULT.baseColorRgb()), scene.getRenderSettings());
            assertEquals(3, changes[0]);
            var color = (ColorPicker) loader.getNamespace().get("baseColor");
            color.setValue(javafx.scene.paint.Color.web("#123456"));
            color.fireEvent(new ActionEvent());
            assertEquals(0x123456, scene.getRenderSettings().baseColorRgb());
            assertEquals(4, changes[0]);
            scene.removeTexture();
            panel.showScene(scene);
            assertTrue(texture.isDisabled());
            assertFalse(texture.isSelected());
            var other = new com.cgvsu.scene.SceneWorkspace().getActiveDocument();
            panel.showScene(other);
            assertTrue(wireframe.isSelected());
            assertFalse(texture.isSelected());
            assertFalse(lighting.isSelected());
            assertEquals(4, changes[0]); // Rebinding must not write into either scene.
            return null;
        });
    }

    @Test
    void exportOptionsDialogDefaultsToTransformsAllowsLocalCoordinatesAndCancel() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                for (int action = 0; action < 3; action++) {
                    int selectedAction = action;
                    var answered = new CompletableFuture<Void>();
                    Platform.runLater(() -> {
                        try {
                            var window = javafx.stage.Window.getWindows().stream()
                                    .filter(w -> w instanceof Stage stage && stage.getOwner() == view.stage).findFirst().orElseThrow();
                            var pane = (DialogPane) window.getScene().getRoot().lookup(".dialog-pane");
                            var apply = (CheckBox) pane.lookup("#applyExportTransforms");
                            assertTrue(apply.isSelected());
                            if (selectedAction == 1) apply.setSelected(false);
                            ((Button) pane.lookupButton(selectedAction == 2 ? ButtonType.CANCEL : ButtonType.OK)).fire();
                            answered.complete(null);
                        } catch (Throwable failure) {
                            for (var window : java.util.List.copyOf(javafx.stage.Window.getWindows())) {
                                if (window instanceof Stage stage && stage.getOwner() == view.stage) stage.hide();
                            }
                            answered.completeExceptionally(failure);
                        }
                    });
                    var result = ExportOptionsDialog.show(view.stage);
                    assertTrue(answered.isDone());
                    answered.join();
                    if (action == 2) assertTrue(result.isEmpty());
                    else assertEquals(action == 0 ? com.cgvsu.scene.ExportMode.APPLY_TRANSFORMS
                            : com.cgvsu.scene.ExportMode.LOCAL_COORDINATES, result.orElseThrow());
                }
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void localExportKeepsCommittedGeometryButDoesNotMarkTransformsSaved(@TempDir Path directory) throws Exception {
        View view = onFx(ApplicationStartupTest::openView);
        Path output = directory.resolve("local.obj");
        try {
            onFx(() -> {
                var scene = view.active();
                scene.installModel(ObjReader.read(TRIANGLE), directory.resolve("source.obj"), 1);
                scene.getModel().setVertex(2, new com.cgvsu.math.Vector3f(0, 3, 0));
                scene.getTransform().setTranslation(new Vector3f(10, 0, 0));
                return observe(view.controller.saveModel(scene, output, com.cgvsu.scene.ExportMode.LOCAL_COORDINATES));
            }).get(20, TimeUnit.SECONDS);
            var exported = ObjReader.readFile(output);
            assertEquals(-1, exported.getVertex(0).x);
            assertEquals(3, exported.getVertex(2).y);
            onFx(() -> {
                assertTrue(view.active().hasUnsavedChanges());
                assertEquals(10, view.active().getTransform().getTranslation().x);
                view.active().getTransform().reset();
                assertFalse(view.active().hasUnsavedChanges());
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
    void textureLoadStaysWithOriginatingTabAndCanBeRemoved(@TempDir Path directory) throws Exception {
        Path image = directory.resolve("texture.png");
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB),
                "png", image.toFile());
        View view = onFx(ApplicationStartupTest::openView);
        try {
            var original = view.active();
            onFx(() -> {
                original.installModel(ObjReader.read(TRIANGLE), directory.resolve("source.obj"), 1);
                var task = view.controller.loadTexture(original, image);
                var done = observe(task);
                view.add.fire();
                return done;
            }).get(20, TimeUnit.SECONDS);
            onFx(() -> {
                assertNull(view.active().getTexture());
                assertNotNull(original.getTexture());
                assertFalse(original.hasUnsavedChanges());
                view.tabs.getSelectionModel().selectFirst();
                assertTrue(view.<Label>node("textureName").getText().contains("texture.png"));
                assertEquals("Requires an image and UVs on every face", view.<CheckBox>node("renderTexture").getTooltip().getText());
                assertTrue(view.<CheckBox>node("renderTexture").isDisabled());
                view.<Button>node("removeTexture").fire();
                assertNull(original.getTexture());
                assertEquals("No texture", view.<Label>node("textureName").getText());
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
    void failedTextureLoadKeepsPreviousImageAndUnsavedState(@TempDir Path directory) throws Exception {
        var workspace = new com.cgvsu.scene.SceneWorkspace();
        var scene = workspace.getActiveDocument();
        var previous = new com.cgvsu.scene.TextureData(directory.resolve("previous.png"), 1, 1, new int[]{0xffabcdef});
        var reported = new CompletableFuture<Throwable>();
        var operations = new SceneFileOperations(workspace, () -> 1, () -> {
        },
                (title, document, file, failure) -> reported.complete(failure));
        try {
            var failed = onFx(() -> {
                scene.installModel(ObjReader.read(TRIANGLE), directory.resolve("source.obj"), 1);
                scene.getTransform().setTranslation(new Vector3f(1, 0, 0));
                scene.setTexture(previous);
                return observe(operations.loadTexture(scene, directory.resolve("missing.png")));
            });
            assertThrows(java.util.concurrent.ExecutionException.class, () -> failed.get(20, TimeUnit.SECONDS));
            assertInstanceOf(java.io.IOException.class, reported.get(20, TimeUnit.SECONDS));
            onFx(() -> {
                assertSame(previous, scene.getTexture());
                assertFalse(scene.isBusy());
                assertTrue(scene.hasUnsavedChanges());
                return null;
            });
        } finally {
            onFx(() -> {
                operations.dispose();
                return null;
            });
        }
    }

    private static CompletableFuture<DialogPane> answerUnsavedDialog(View view, ButtonType answer) {
        CompletableFuture<DialogPane> response = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                var window = javafx.stage.Window.getWindows().stream()
                        .filter(w -> w instanceof Stage stage && stage.getOwner() == view.stage).findFirst().orElseThrow();
                var pane = (DialogPane) window.getScene().getRoot().lookup(".dialog-pane");
                assertEquals("Unsaved changes", pane.getHeaderText());
                ((Button) pane.lookupButton(answer)).fire();
                response.complete(pane);
            } catch (Throwable failure) {
                for (var window : java.util.List.copyOf(javafx.stage.Window.getWindows())) {
                    if (window instanceof Stage stage && stage.getOwner() == view.stage) stage.hide();
                }
                response.completeExceptionally(failure);
            }
        });
        return response;
    }

    @Test
    void closingInactiveChangedTabRequiresConfirmationForGeometryAndTransforms() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                for (boolean geometry : new boolean[]{false, true}) {
                    SceneDocument changed = view.active();
                    changed.installModel(ObjReader.read(TRIANGLE), Path.of("changed.obj"), 1);
                    if (geometry) changed.getModel().setVertex(0, new Vector3f(-2, -1, 0));
                    else changed.getTransform().setTranslation(new Vector3f(2, 0, 0));
                    Tab tab = view.tabs.getSelectionModel().getSelectedItem();
                    view.add.fire();
                    SceneDocument active = view.active();
                    var cancel = answerUnsavedDialog(view, ButtonType.CANCEL);
                    Event.fireEvent(tab, new Event(Tab.TAB_CLOSE_REQUEST_EVENT));
                    assertTrue(cancel.isDone());
                    assertTrue(cancel.join().getContentText().contains("changed.obj"));
                    assertTrue(view.tabs.getTabs().contains(tab));
                    assertSame(active, view.active());
                    assertTrue(changed.hasUnsavedChanges());
                    var discard = answerUnsavedDialog(view, ButtonType.OK);
                    Event.fireEvent(tab, new Event(Tab.TAB_CLOSE_REQUEST_EVENT));
                    assertTrue(discard.isDone());
                    discard.join();
                    assertFalse(view.tabs.getTabs().contains(tab));
                    assertSame(active, view.active());
                }
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void windowCloseWarnsAboutInactiveSceneAndPreservesEditsOnCancel() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                SceneDocument first = view.active();
                first.installModel(ObjReader.read(TRIANGLE), Path.of("changed.obj"), 1);
                first.getTransform().setTranslation(new Vector3f(2, 0, 0));
                view.add.fire();
                var cancel = answerUnsavedDialog(view, ButtonType.CANCEL);
                assertFalse(view.controller.requestClose());
                assertTrue(cancel.isDone());
                assertTrue(cancel.join().getContentText().contains("changed.obj"));
                assertTrue(first.hasUnsavedChanges());
                assertEquals(2, first.getTransform().getTranslation().x);

                view.tabs.getSelectionModel().selectFirst();
                view.<Button>node("editMode").fire();
                var discard = answerUnsavedDialog(view, ButtonType.OK);
                assertTrue(view.controller.requestClose());
                assertTrue(discard.isDone());
                discard.join();
                assertFalse(first.isEditing());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void replacementCanBeCancelledAndOnlySuccessfulImportResetsUnsavedState(@TempDir Path directory) throws Exception {
        Path replacement = directory.resolve("new.obj");
        Files.writeString(replacement, TRIANGLE);
        View view = onFx(ApplicationStartupTest::openView);
        try {
            var loaded = onFx(() -> {
                SceneDocument scene = view.active();
                var original = ObjReader.read(TRIANGLE);
                scene.installModel(original, directory.resolve("old.obj"), 1);
                scene.getTransform().setScale(new Vector3f(2, 2, 2));
                var cancel = answerUnsavedDialog(view, ButtonType.CANCEL);
                assertNull(view.controller.loadModel(scene, replacement));
                assertTrue(cancel.isDone());
                cancel.join();
                assertSame(original, scene.getModel());
                assertFalse(scene.isBusy());
                assertTrue(scene.hasUnsavedChanges());

                var discard = answerUnsavedDialog(view, ButtonType.OK);
                var task = view.controller.loadModel(scene, replacement);
                assertTrue(discard.isDone());
                discard.join();
                return observe(task);
            });
            loaded.get(20, TimeUnit.SECONDS);
            onFx(() -> {
                assertEquals(replacement, view.active().getModelPath());
                assertEquals(1, view.active().getTransform().getScale().x);
                assertFalse(view.active().hasUnsavedChanges());
                assertTrue(view.controller.requestClose());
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
    void successfulExportMarksCleanButFailedExportDoesNot(@TempDir Path directory) throws Exception {
        var workspace = new com.cgvsu.scene.SceneWorkspace();
        SceneDocument scene = workspace.getActiveDocument();
        scene.installModel(ObjReader.read(TRIANGLE), directory.resolve("source.obj"), 1);
        scene.getTransform().setRotation(new Vector3f(0, .5f, 0));
        var reported = new CompletableFuture<Throwable>();
        var operations = new SceneFileOperations(workspace, () -> 1, () -> {
        },
                (title, document, file, failure) -> reported.complete(failure));
        Path exported = directory.resolve("export.obj");
        try {
            onFx(() -> observe(operations.save(scene, exported))).get(20, TimeUnit.SECONDS);
            onFx(() -> {
                assertFalse(scene.hasUnsavedChanges());
                scene.getTransform().setTranslation(new Vector3f(1, 0, 0));
                assertTrue(scene.hasUnsavedChanges());
                return null;
            });
            var failed = onFx(() -> observe(operations.save(scene, exported)));
            assertThrows(java.util.concurrent.ExecutionException.class, () -> failed.get(20, TimeUnit.SECONDS));
            assertInstanceOf(java.nio.file.FileAlreadyExistsException.class, reported.get(20, TimeUnit.SECONDS));
            onFx(() -> {
                assertTrue(scene.hasUnsavedChanges());
                return null;
            });
        } finally {
            onFx(() -> {
                operations.dispose();
                return null;
            });
        }
    }

    @Test
    void transformPanelFollowsRightEdgeAfterGrowingAndShrinkingWindowContent() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                BorderPane root = (BorderPane) view.stage.getScene().getRoot();
                StackPane viewport = view.node("viewport");
                Canvas canvas = view.node("canvas");
                var sidebar = (ScrollPane) root.getRight();
                view.active().installModel(ObjReader.read(TRIANGLE), Path.of("resize.obj"), 1);
                view.add.fire();
                view.tabs.getSelectionModel().selectFirst();
                for (boolean editing : new boolean[]{false, true}) {
                    if (editing) view.<Button>node("editMode").fire();
                    // Resize the scene root synchronously, without depending on window-manager timing.
                    for (int[] size : new int[][]{{1920, 1080}, {1000, 700}, {640, 480}, {1600, 900}, {800, 600}}) {
                        root.resize(size[0], size[1]);
                        for (int pass = 0; pass < 3; pass++) root.layout();
                        assertEquals(size[0], sidebar.getBoundsInParent().getMaxX(), .5,
                                "Sidebar must follow the current width, not the largest previous Canvas width");
                        assertEquals(root.getHeight() - root.getBottom().getBoundsInParent().getHeight(),
                                sidebar.getBoundsInParent().getMaxY(), 1);
                        assertEquals(sidebar.getLayoutX(), root.getCenter().getBoundsInParent().getMaxX(), .5);
                        assertEquals(viewport.getWidth(), canvas.getWidth(), .5);
                        assertEquals(viewport.getHeight(), canvas.getHeight(), .5);
                        assertTrue(viewport.getWidth() > 0);
                        assertTrue(viewport.getHeight() > 0);
                    }
                }
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    private static CompletableFuture<Void> observe(Task<?> task) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        task.addEventHandler(WorkerStateEvent.WORKER_STATE_SUCCEEDED, event -> done.complete(null));
        task.addEventHandler(WorkerStateEvent.WORKER_STATE_FAILED, event -> done.completeExceptionally(task.getException()));
        return done;
    }

    @Test
    void startsWindowAndWiresExportShortcut() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            Simple3DViewer app = new Simple3DViewer();
            try {
                app.start(stage);
                assertTrue(stage.isShowing());
                assertNull(stage.getScene().getRoot().lookup("#geometryXRay"));
                assertNull(stage.getScene().getRoot().lookup("#renderFailureOverlay"));
                var menus = (MenuBar) ((BorderPane) stage.getScene().getRoot()).getTop();
                var export = menus.getMenus().getFirst().getItems().get(2);
                assertEquals("Export Model As…", export.getText());
                assertTrue(export.isDisable());
                assertEquals(new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN), export.getAccelerator());
            } finally {
                app.stop();
                stage.close();
            }
            return null;
        });
    }

    @Test
    void editorPanelsAreDefinedInStandaloneFxmlLayouts() throws Exception {
        onFx(() -> {
            FXMLLoader geometryLoader = new FXMLLoader(Simple3DViewer.class.getResource(
                    "/com/cgvsu/fxml/geometry-editor.fxml"));
            javafx.scene.layout.HBox toolbar = geometryLoader.load();
            assertInstanceOf(GeometryEditor.class, geometryLoader.getController());
            assertEquals("geometryToolbar", toolbar.getId());
            assertEquals(2, toolbar.getChildren().size());
            var tools = (javafx.scene.layout.HBox) toolbar.getChildren().getFirst();
            assertEquals(6, tools.getChildren().size());
            var vertices = (ToggleButton) toolbar.lookup("#selectVertices");
            var edges = (ToggleButton) toolbar.lookup("#selectEdges");
            var faces = (ToggleButton) toolbar.lookup("#selectFaces");
            assertSame(vertices.getToggleGroup(), edges.getToggleGroup());
            assertSame(vertices.getToggleGroup(), faces.getToggleGroup());
            assertEquals(3, vertices.getToggleGroup().getToggles().size());
            assertEquals("X: delete vertices and connected faces", vertices.getTooltip().getText());
            assertNotNull(((Button) toolbar.lookup("#editMode")).getOnAction());
            assertNotNull(((Button) toolbar.lookup("#applyGeometry")).getOnAction());
            assertTrue(toolbar.lookup("#editMode").isDisabled());

            FXMLLoader transformLoader = new FXMLLoader(Simple3DViewer.class.getResource(
                    "/com/cgvsu/fxml/transform-panel.fxml"));
            javafx.scene.layout.VBox panel = transformLoader.load();
            assertInstanceOf(TransformPanel.class, transformLoader.getController());
            assertEquals("transformPanel", panel.getId());
            assertTrue(panel.isDisabled());
            assertEquals(9, panel.lookupAll(".text-field").size());
            for (String group : new String[]{"scale", "rotation", "position"}) {
                for (String axis : new String[]{"X", "Y", "Z"}) {
                    var field = (TextField) panel.lookup("#" + group + axis);
                    assertNotNull(field, group + axis);
                    assertNotNull(field.getTooltip());
                    assertNotNull(field.getOnAction());
                    assertEquals(8, field.getPrefColumnCount());
                }
            }
            return null;
        });
    }

    @Test
    void mainFxmlIncludesEditorControllersWithoutRebuildingTheirControls() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                Button editMode = view.node("editMode");
                TextField scale = view.node("scaleX");
                assertTrue(editMode.isDisabled());
                view.active().installModel(ObjReader.read(TRIANGLE), Path.of("model.obj"), 1);
                view.add.fire();
                view.tabs.getSelectionModel().selectFirst();
                assertFalse(editMode.isDisabled());
                assertSame(editMode, view.node("editMode"));
                assertSame(scale, view.node("scaleX"));
                assertEquals(9, view.stage.getScene().getRoot().lookupAll(".text-field").size());
                editMode.fire();
                assertTrue(scale.isDisabled());
                view.<Button>node("cancelGeometry").fire();
                assertFalse(scale.isDisabled());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void geometryCountersStayRightAlignedInTheButtonRowWithoutAnExtraStatusRow() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                var toolbar = view.<javafx.scene.layout.HBox>node("geometryToolbar");
                assertEquals(6, toolbar.getPadding().getTop());
                assertEquals(6, toolbar.getPadding().getBottom());
                view.stage.getScene().getRoot().applyCss();
                view.stage.getScene().getRoot().layout();
                // Region insets already include the border, snapped to the current display scale.
                double chrome = toolbar.getInsets().getTop() + toolbar.getInsets().getBottom();
                assertEquals(view.<Button>node("editMode").getHeight() + chrome, toolbar.getHeight(), 1);
                Label status = view.node("geometryStatus");
                assertEquals("", status.getText());
                double idleHeight = toolbar.getHeight();
                view.active().installModel(ObjReader.read(TRIANGLE), Path.of("model.obj"), 1);
                view.add.fire();
                view.tabs.getSelectionModel().selectFirst();
                view.<Button>node("editMode").fire();
                view.stage.getScene().getRoot().applyCss();
                view.stage.getScene().getRoot().layout();
                assertEquals("0 selected · 3 vertices / 1 faces", status.getText());
                assertFalse(status.isWrapText());
                assertEquals(javafx.geometry.Pos.CENTER_RIGHT, status.getAlignment());
                var statusBounds = status.getBoundsInParent();
                assertEquals(toolbar.getWidth() - toolbar.getInsets().getRight(), statusBounds.getMaxX(), .5);
                var button = view.<Button>node("applyGeometry");
                var buttonBounds = toolbar.sceneToLocal(button.localToScene(button.getBoundsInLocal()));
                assertEquals(buttonBounds.getCenterY(), statusBounds.getCenterY(), 1);
                assertEquals(idleHeight, toolbar.getHeight(), 1);
                view.<Button>node("cancelGeometry").fire();
                assertEquals("", status.getText());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void tabsKeepIndependentModelsCamerasAndTransforms() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                SceneDocument first = view.active();
                first.installModel(ObjReader.read(TRIANGLE), Path.of("one.obj"), 1);
                first.getTransform().setTranslation(new Vector3f(1, 2, 3));
                var pose = first.getCamera().getPosition();
                view.add.fire();
                assertNull(view.active().getModel());
                assertTrue(view.save.isDisable());
                assertEquals(0, view.active().getTransform().getTranslation().x);
                view.tabs.getSelectionModel().selectFirst();
                assertSame(first, view.active());
                assertEquals(pose, first.getCamera().getPosition());
                assertEquals(1, first.getTransform().getTranslation().x);
                view.tabs.getSelectionModel().selectLast();
                Event.fireEvent(view.tabs.getTabs().getLast(), new Event(Tab.TAB_CLOSE_REQUEST_EVENT));
                assertEquals(1, view.tabs.getTabs().size());
                assertFalse(view.tabs.getTabs().getFirst().isClosable());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void bottomTabsHaveRoundedScreenTopCorners() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                var tab = (javafx.scene.layout.Region) view.tabs.lookup(".tab");
                assertNotNull(tab);
                var corners = tab.getBackground().getFills().getFirst().getRadii();
                assertEquals(0, corners.getTopLeftHorizontalRadius());
                assertEquals(0, corners.getTopRightHorizontalRadius());
                assertEquals(5, corners.getBottomLeftHorizontalRadius());
                assertEquals(5, corners.getBottomRightHorizontalRadius());
                var stroke = tab.getBorder().getStrokes().getFirst();
                assertEquals(2, stroke.getWidths().getTop());
                assertEquals(0, stroke.getWidths().getBottom());
                // The header's local bottom edge is the visible top edge for Side.BOTTOM.
                assertTrue(tab.localToScene(0, 0).getY() > tab.localToScene(0, tab.getHeight()).getY());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void backgroundImportAndTransformedExportStayWithOriginatingTab(@TempDir Path directory) throws Exception {
        Path input = directory.resolve("input.obj"), output = directory.resolve("edited.obj");
        Files.writeString(input, TRIANGLE);
        View view = onFx(ApplicationStartupTest::openView);
        try {
            onFx(() -> {
                var done = observe(view.controller.loadModel(view.active(), input));
                view.add.fire();
                return done;
            }).get(20, TimeUnit.SECONDS);
            onFx(() -> {
                view.tabs.getSelectionModel().selectFirst();
                SceneDocument first = view.active();
                first.getTransform().setTranslation(new Vector3f(10, 0, 0));
                var done = observe(view.controller.saveModel(first, output));
                // Export owns a detached snapshot, not a locked live model.
                first.getModel().setVertex(0, new com.cgvsu.math.Vector3f(100, 0, 0));
                view.tabs.getSelectionModel().selectLast();
                return done;
            }).get(20, TimeUnit.SECONDS);
            assertEquals(9, ObjReader.readFile(output).getVertex(0).x);
            assertEquals(TRIANGLE, Files.readString(input));
            onFx(() -> {
                assertNull(view.active().getModel());
                view.tabs.getSelectionModel().selectFirst();
                assertEquals(input, view.active().getModelPath());
                assertEquals(10, view.active().getTransform().getTranslation().x);
                assertTrue(view.active().hasUnsavedChanges()); // Live geometry changed after the export snapshot.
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
    void editModeDeletesOnlyOnXAndApplyResultCanBeExported(@TempDir Path directory) throws Exception {
        Path output = directory.resolve("deleted.obj");
        View view = onFx(ApplicationStartupTest::openView);
        try {
            onFx(() -> {
                SceneDocument scene = view.active();
                scene.installModel(ObjReader.read(TRIANGLE), directory.resolve("source.obj"), 1);
                view.add.fire();
                view.tabs.getSelectionModel().selectFirst();
                view.<Button>node("editMode").fire();
                view.<ToggleButton>node("selectFaces").fire();
                Canvas canvas = view.node("canvas");
                click(canvas, (canvas.getWidth() - 1) / 2, (canvas.getHeight() - 1) / 2);
                assertTrue(view.<Label>node("geometryStatus").getText().contains("1 selected"));
                StackPane viewport = view.node("viewport");
                viewport.requestFocus();
                press(viewport, KeyCode.DELETE);
                assertTrue(view.<Label>node("geometryStatus").getText().contains("1 faces"));
                press(viewport, KeyCode.X);
                assertEquals(1, scene.getModel().getPolygonCount());
                view.<Button>node("applyGeometry").fire();
                assertEquals(0, scene.getModel().getPolygonCount());
                assertFalse(scene.isEditing());
                assertFalse(view.save.isDisable());
                return observe(view.controller.saveModel(scene, output));
            }).get(20, TimeUnit.SECONDS);
            assertFalse(Files.readString(output).contains("f "));
        } finally {
            onFx(() -> {
                closeView(view);
                return null;
            });
        }
    }

    @Test
    void cancelRestoresModelAndTransformFieldsRejectInvalidInput() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                SceneDocument scene = view.active();
                scene.installModel(ObjReader.read(TRIANGLE), Path.of("input.obj"), 1);
                view.add.fire();
                view.tabs.getSelectionModel().selectFirst();
                TextField scale = view.node("scaleX");
                scale.setText("-2.5");
                scale.fireEvent(new ActionEvent());
                assertEquals(-2.5f, scene.getTransform().getScale().x);
                scale.setText("NaN");
                scale.fireEvent(new ActionEvent());
                assertEquals(-2.5f, scene.getTransform().getScale().x);
                assertTrue(scale.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("invalid")));
                view.<Button>node("editMode").fire();
                assertTrue(view.save.isDisable());
                view.<Button>node("cancelGeometry").fire();
                assertEquals(3, scene.getModel().getVertexCount());
                assertEquals(1, scene.getModel().getPolygonCount());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void errorDialogsAreShownImmediatelyWithoutQueueOrDeduplication() throws Exception {
        onFx(() -> {
            Stage owner = new Stage();
            owner.setScene(new Scene(new StackPane(), 100, 100));
            owner.show();
            ErrorDialogs dialogs = new ErrorDialogs(() -> owner);
            try {
                var report = ErrorReport.unexpected("test", new IllegalArgumentException("synthetic"));
                dialogs.show(report);
                dialogs.show(report);
                assertEquals(2, javafx.stage.Window.getWindows().stream()
                        .filter(window -> window instanceof Stage stage && stage.getOwner() == owner).count());
            } finally {
                dialogs.close();
                owner.close();
            }
            return null;
        });
    }

    @Test
    void closingDoesNotWaitForBusyScene() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                view.active().setBusy(true);
                assertTrue(view.controller.requestClose());
                view.add.fire();
                Tab first = view.tabs.getTabs().getFirst();
                assertTrue(first.isClosable());
                Event.fireEvent(first, new Event(Tab.TAB_CLOSE_REQUEST_EVENT));
                assertEquals(1, view.tabs.getTabs().size());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void malformedImportPreservesOldModelAndShowsOkDialog(@TempDir Path directory) throws Exception {
        Path bad = directory.resolve("bad.obj");
        Files.writeString(bad, "v invalid 0 0");
        View view = onFx(ApplicationStartupTest::openView);
        try {
            var original = ObjReader.read(TRIANGLE);
            var failed = onFx(() -> {
                view.active().installModel(original, directory.resolve("original.obj"), 1);
                view.active().getTransform().setTranslation(new Vector3f(1, 0, 0));
                var discard = answerUnsavedDialog(view, ButtonType.OK);
                var task = view.controller.loadModel(view.active(), bad);
                assertTrue(discard.isDone());
                discard.join();
                return observe(task);
            });
            assertThrows(java.util.concurrent.ExecutionException.class, () -> failed.get(20, TimeUnit.SECONDS));
            onFx(() -> {
                assertSame(original, view.active().getModel());
                assertTrue(view.active().hasUnsavedChanges());
                assertFalse(view.active().isBusy());
                var window = javafx.stage.Window.getWindows().stream()
                        .filter(w -> w instanceof Stage stage && stage.getOwner() == view.stage).findFirst().orElseThrow();
                var pane = (DialogPane) window.getScene().getRoot().lookup(".dialog-pane");
                assertTrue(pane.getContentText().contains("Line 1"));
                ((Button) pane.lookupButton(ButtonType.OK)).fire();
                return null;
            });
        } finally {
            onFx(() -> {
                closeView(view);
                return null;
            });
        }
    }

    private static void click(Canvas canvas, double x, double y) {
        click(canvas, x, y, false);
    }

    private static void click(Canvas canvas, double x, double y, boolean shift) {
        var point = canvas.localToScene(x, y);
        Event.fireEvent(canvas, new MouseEvent(MouseEvent.MOUSE_CLICKED, point.getX(), point.getY(),
                point.getX(), point.getY(), MouseButton.PRIMARY, 1, shift, false, false, false,
                false, false, false, false, false, true, new PickResult(canvas, x, y)));
    }

    private static void press(StackPane viewport, KeyCode code) {
        Event.fireEvent(viewport, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    @Test
    void closingImportingTabDiscardsResultWithoutAffectingOtherScene(@TempDir Path directory) throws Exception {
        Path input = directory.resolve("input.obj");
        Files.writeString(input, TRIANGLE);
        View view = onFx(ApplicationStartupTest::openView);
        try {
            SceneDocument removed = onFx(view::active);
            onFx(() -> {
                var done = observe(view.controller.loadModel(removed, input));
                view.add.fire();
                Event.fireEvent(view.tabs.getTabs().getFirst(), new Event(Tab.TAB_CLOSE_REQUEST_EVENT));
                return done;
            }).get(20, TimeUnit.SECONDS);
            onFx(() -> {
                assertNull(removed.getModel());
                assertNull(view.active().getModel());
                assertFalse(view.active().isBusy());
                assertEquals(1, view.tabs.getTabs().size());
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
    void exportRejectsSourcePathEvenWhenSourceFileWasRemoved(@TempDir Path directory) throws Exception {
        Path source = directory.resolve("source.obj");
        var workspace = new com.cgvsu.scene.SceneWorkspace();
        SceneDocument scene = workspace.getActiveDocument();
        scene.installModel(ObjReader.read(TRIANGLE), source, 1);
        var reported = new CompletableFuture<Throwable>();
        var operations = new SceneFileOperations(workspace, () -> 1, () -> {
        },
                (title, document, file, failure) -> reported.complete(failure));
        try {
            var done = onFx(() -> observe(operations.save(scene, source)));
            assertThrows(java.util.concurrent.ExecutionException.class, () -> done.get(20, TimeUnit.SECONDS));
            assertInstanceOf(com.cgvsu.objwriter.ObjWriterException.class, reported.get(20, TimeUnit.SECONDS));
            assertFalse(Files.exists(source));
            onFx(() -> {
                assertFalse(scene.isBusy());
                return null;
            });
        } finally {
            onFx(() -> {
                operations.dispose();
                return null;
            });
        }
    }

    @Test
    void vertexSelectionDraftAndFocusRemainLocalToTab() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                SceneDocument first = view.active();
                first.installModel(ObjReader.read(TRIANGLE), Path.of("first.obj"), 1);
                view.add.fire();
                SceneDocument second = view.active();
                second.installModel(ObjReader.read(TRIANGLE), Path.of("second.obj"), 1);
                view.tabs.getSelectionModel().selectFirst();
                view.<Button>node("editMode").fire();
                Canvas canvas = view.node("canvas");
                var frame = com.cgvsu.render_engine.ViewportFrame.capture(first, first.getModel(), canvas.getWidth(), canvas.getHeight());
                var picker = new com.cgvsu.editor.MeshPicker(first.getModel()).frame(
                        frame.modelViewProjection(), frame.width(), frame.height());
                var a = picker.vertex(0);
                var b = picker.vertex(1);
                click(canvas, a.x(), a.y());
                click(canvas, b.x(), b.y(), true);
                assertTrue(view.<Label>node("geometryStatus").getText().contains("2 selected"));
                click(canvas, b.x(), b.y(), true);
                view.tabs.getSelectionModel().selectLast();
                view.<Button>node("editMode").fire();
                view.<Button>node("applyGeometry").fire();
                view.tabs.getSelectionModel().selectFirst();
                assertTrue(view.<Label>node("geometryStatus").getText().contains("1 selected"));
                StackPane viewport = view.node("viewport");
                view.add.requestFocus();
                press(viewport, KeyCode.X);
                assertTrue(view.<Label>node("geometryStatus").getText().contains("3 vertices"));
                viewport.requestFocus();
                press(viewport, KeyCode.X);
                view.<Button>node("applyGeometry").fire();
                assertEquals(2, first.getModel().getVertexCount());
                assertEquals(3, second.getModel().getVertexCount());
            } finally {
                closeView(view);
            }
            return null;
        });
    }

    @Test
    void focusedTransformFieldStillStepsWithWheelAndShift() throws Exception {
        onFx(() -> {
            View view = openView();
            try {
                SceneDocument first = view.active();
                first.installModel(ObjReader.read(TRIANGLE), Path.of("first.obj"), 1);
                view.add.fire();
                view.tabs.getSelectionModel().selectFirst();
                TextField scale = view.node("scaleX");
                scale.requestFocus();
                for (boolean shift : new boolean[]{false, true}) {
                    Event.fireEvent(scale, new ScrollEvent(ScrollEvent.SCROLL,
                            0, 0, 0, 0, shift, false, false, false, false, false,
                            0, 40, 0, 40, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                            ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
                }
                assertEquals(2.1f, first.getTransform().getScale().x);
                assertEquals(1, first.getTransform().getScale().y);
            } finally {
                closeView(view);
            }
            return null;
        });
    }
}
