package com.cgvsu;

import com.cgvsu.model.Model;
import com.cgvsu.objreader.ObjReader;
import com.cgvsu.objwriter.ObjWriter;
import com.cgvsu.render_engine.RenderEngine;
import com.cgvsu.render_engine.RenderStateTracker;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import javax.vecmath.Vector3f;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

public class GuiController {
    private static final float TRANSLATION = .5f;

    @FXML private StackPane viewport;
    @FXML private Canvas canvas;
    @FXML private Label emptySceneHint;
    @FXML private TabPane sceneTabs;
    @FXML private MenuItem loadModelMenuItem;
    @FXML private MenuItem saveModelMenuItem;

    private final SceneWorkspace workspace = new SceneWorkspace();
    private final Map<SceneDocument, Tab> tabs = new HashMap<>();
    private final Map<SceneDocument, Task<?>> fileOperations = new HashMap<>();
    private final RenderStateTracker renderState = new RenderStateTracker();
    private Timeline timeline;
    private boolean synchronizingTabs;
    private boolean disposed;

    void dispose() {
        disposed = true;
        if (timeline != null) timeline.stop();
        // Do not cancel active writers: Task cancellation does not stop blocking I/O.
        // Their leases are released only after the worker returns.
        fileOperations.clear();
    }

    @FXML
    private void initialize() {
        canvas.widthProperty().bind(viewport.widthProperty());
        canvas.heightProperty().bind(viewport.heightProperty());
        sceneTabs.getSelectionModel().selectedItemProperty().addListener((observable, previous, selected) -> {
            if (synchronizingTabs || selected == null) return;
            workspace.select((SceneDocument) selected.getUserData());
            refreshSceneControls();
        });
        refreshSceneControls();
        timeline = new Timeline(new KeyFrame(Duration.millis(15), event -> renderActiveScene()));
        timeline.setCycleCount(Animation.INDEFINITE);
        timeline.play();
    }

    private void renderActiveScene() {
        double width = canvas.getWidth(), height = canvas.getHeight();
        if (width <= 0 || height <= 0) {
            renderState.invalidate();
            return;
        }
        SceneDocument document = workspace.getActiveDocument();
        int pixelWidth = (int) width, pixelHeight = (int) height;
        if (!renderState.needsRender(document, width, height)) return;
        canvas.getGraphicsContext2D().clearRect(0, 0, width, height);
        document.getCamera().setAspectRatio((float) (width / height));
        if (document.getModel() != null) {
            RenderEngine.render(canvas.getGraphicsContext2D(), document.getCamera(), document.getModel(),
                    document.getTransform().toMatrix(), pixelWidth, pixelHeight);
        }
        renderState.markRendered(document, width, height);
    }

    @FXML
    private void onNewSceneMenuItemClick() {
        workspace.createScene();
        refreshSceneControls();
    }

    private Tab createTab(SceneDocument document) {
        Tab tab = new Tab();
        tab.setUserData(document);
        tab.setOnCloseRequest(event -> {
            event.consume(); // Selection and the last-tab invariant belong to the workspace.
            if (!document.isBusy() && !document.isEditing()) {
                workspace.close(document);
                refreshSceneControls();
            }
        });
        return tab;
    }

    private void refreshSceneControls() {
        synchronizingTabs = true;
        try {
            List<SceneDocument> documents = workspace.getDocuments();
            tabs.keySet().removeIf(document -> !workspace.contains(document));
            List<Tab> orderedTabs = documents.stream().map(document -> {
                Tab tab = tabs.computeIfAbsent(document, this::createTab);
                tab.setText(document.getDisplayName() + (document.isBusy() ? " …" : ""));
                tab.setClosable(!document.isBusy() && !document.isEditing());
                tab.setTooltip(new Tooltip(document.getModelPath() == null ? "Empty scene" : document.getModelPath().toString()));
                return tab;
            }).toList();
            if (!sceneTabs.getTabs().equals(orderedTabs)) sceneTabs.getTabs().setAll(orderedTabs);
            sceneTabs.getSelectionModel().select(tabs.get(workspace.getActiveDocument()));
        } finally {
            synchronizingTabs = false;
        }
        SceneDocument active = workspace.getActiveDocument();
        loadModelMenuItem.setDisable(active.isBusy() || active.isEditing());
        saveModelMenuItem.setDisable(active.isBusy() || active.isEditing() || active.getModel() == null);
        emptySceneHint.setVisible(active.getModel() == null);
        emptySceneHint.setText(active.isBusy() ? "Loading model…" : "Empty scene — load an OBJ model to begin");
        renderActiveScene(); // Switching tabs clears the old frame immediately.
    }

    @FXML
    private void onOpenModelMenuItemClick() {
        SceneDocument document = workspace.getActiveDocument();
        if (document.isBusy() || document.isEditing()) return;
        FileChooser chooser = modelFileChooser("Load Model into " + document.getName());
        setInitialDirectory(chooser, document.getModelPath());
        File file = chooser.showOpenDialog(canvas.getScene().getWindow());
        if (file != null) loadModel(document, file.toPath());
    }

    Task<Model> loadModel(SceneDocument document, Path file) {
        return runFileOperation(document, false, "Cannot load model", file, () -> ObjReader.readFile(file),
                model -> document.installModel(model, file, viewportAspectRatio()));
    }

    @FXML
    private void onSaveModelMenuItemClick() {
        SceneDocument document = workspace.getActiveDocument();
        if (document.isBusy() || document.isEditing() || document.getModel() == null) return;
        FileChooser chooser = modelFileChooser("Save " + document.getName() + " As (geometry only)");
        Path modelPath = document.getModelPath();
        chooser.setInitialFileName(modelPath == null ? "model.obj" : modelPath.getFileName().toString());
        setInitialDirectory(chooser, modelPath);
        File selected = chooser.showSaveDialog(canvas.getScene().getWindow());
        if (selected == null) return;
        File destination = selected.getName().toLowerCase(Locale.ROOT).endsWith(".obj")
                ? selected : new File(selected.getPath() + ".obj");
        if (!destination.equals(selected) && Files.exists(destination.toPath())) {
            Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                    "Replace " + destination.getName() + "?", ButtonType.OK, ButtonType.CANCEL);
            confirmation.initOwner(canvas.getScene().getWindow());
            confirmation.setTitle("Confirm overwrite");
            confirmation.setHeaderText("The destination already exists");
            if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        }
        saveModel(document, destination.toPath());
    }

    Task<Path> saveModel(SceneDocument document, Path file) {
        Model model = document.getModel();
        if (model == null) throw new IllegalStateException("An empty scene cannot be saved.");
        return runFileOperation(document, true, "Cannot save model", file, () -> {
            ObjWriter.writeFile(file, model);
            return file;
        }, document::setModelPath);
    }

    private static FileChooser modelFileChooser(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Model (*.obj)", "*.obj", "*.OBJ"));
        return chooser;
    }

    private static void setInitialDirectory(FileChooser chooser, Path modelPath) {
        if (modelPath != null && Files.isDirectory(modelPath.getParent())) chooser.setInitialDirectory(modelPath.getParent().toFile());
    }

    private float viewportAspectRatio() {
        return canvas.getWidth() > 0 && canvas.getHeight() > 0 ? (float) (canvas.getWidth() / canvas.getHeight()) : 1;
    }

    private <T> Task<T> runFileOperation(SceneDocument document, boolean saving, String errorTitle, Path file,
                                        Callable<T> operation, Consumer<T> onSuccess) {
        if (disposed || !workspace.contains(document)) throw new IllegalStateException("Scene is no longer open.");
        if (saving) document.beginSave(); else document.beginFileOperation();
        refreshSceneControls();
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return operation.call(); }
        };
        task.setOnSucceeded(event -> {
            try {
                // Never resolve the active tab here: the user may have selected a different scene.
                if (!disposed && workspace.contains(document)) onSuccess.accept(task.getValue());
            } catch (RuntimeException exception) {
                showFileError(errorTitle, document, file, exception);
            }
        });
        task.setOnFailed(event -> {
            if (!disposed) showFileError(errorTitle, document, file, task.getException());
        });
        fileOperations.put(document, task);
        Thread.ofVirtual().name("obj-file-operation").start(() -> {
            try {
                task.run();
            } finally {
                // Task.cancel can post its event before I/O finishes. Never unlock from that event.
                javafx.application.Platform.runLater(() -> finishFileOperation(document, saving));
            }
        });
        return task;
    }

    private void finishFileOperation(SceneDocument document, boolean saving) {
        fileOperations.remove(document);
        if (saving) document.finishSave(); else document.finishFileOperation();
        if (!disposed) refreshSceneControls();
    }

    private void showFileError(String title, SceneDocument document, Path file, Throwable exception) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.initOwner(canvas.getScene().getWindow());
        alert.setTitle(title);
        alert.setHeaderText(document.getName() + " — " + file.getFileName());
        alert.setContentText(exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage());
        alert.showAndWait();
    }

    private void moveActiveCamera(Vector3f translation) {
        workspace.getActiveDocument().getCamera().movePosition(translation);
    }

    @FXML public void handleCameraForward(ActionEvent event) { moveActiveCamera(new Vector3f(0, 0, -TRANSLATION)); }
    @FXML public void handleCameraBackward(ActionEvent event) { moveActiveCamera(new Vector3f(0, 0, TRANSLATION)); }
    @FXML public void handleCameraLeft(ActionEvent event) { moveActiveCamera(new Vector3f(TRANSLATION, 0, 0)); }
    @FXML public void handleCameraRight(ActionEvent event) { moveActiveCamera(new Vector3f(-TRANSLATION, 0, 0)); }
    @FXML public void handleCameraUp(ActionEvent event) { moveActiveCamera(new Vector3f(0, TRANSLATION, 0)); }
    @FXML public void handleCameraDown(ActionEvent event) { moveActiveCamera(new Vector3f(0, -TRANSLATION, 0)); }
}
