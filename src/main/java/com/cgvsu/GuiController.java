package com.cgvsu;

import com.cgvsu.model.Model;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public class GuiController {
    @FXML
    private StackPane viewport;
    @FXML
    private Canvas canvas;
    @FXML
    private Label emptySceneHint;
    @FXML
    private Label shutdownHint;
    @FXML
    private TabPane sceneTabs;
    @FXML
    private MenuItem loadModelMenuItem;
    @FXML
    private MenuItem saveModelMenuItem;
    @FXML
    private VBox transformPanel;
    @FXML
    private VBox geometryToolbar;
    @FXML
    private VBox renderFailureOverlay;

    private final SceneWorkspace workspace = new SceneWorkspace();
    private SceneTabs tabs;
    private SceneViewport sceneViewport;
    private SceneFileOperations fileOperations;
    private CameraInput cameraInput;
    private TransformPanel transforms;
    private GeometryEditor geometryEditor;
    private volatile boolean disposed;
    private final ErrorDialogs errors = new ErrorDialogs(
            () -> canvas == null || canvas.getScene() == null ? null : canvas.getScene().getWindow(),
            this::prepareErrorWindow);

    private void prepareErrorWindow() {
        if (cameraInput != null) cameraInput.reset();
        if (fileOperations != null) fileOperations.cancelPendingClose();
        if (shutdownHint != null) {
            shutdownHint.setVisible(false);
            shutdownHint.setManaged(false);
        }
    }

    /**
     * Called by the window close handler on the JavaFX thread.
     */
    boolean requestClose(Runnable onReady) {
        if (geometryEditor != null && geometryEditor.hasEdits()) {
            Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                    "Discard open geometry edit sessions and close?", ButtonType.OK, ButtonType.CANCEL);
            confirmation.initOwner(canvas.getScene().getWindow());
            confirmation.setHeaderText("Geometry editing is still open");
            UiTheme.apply(confirmation);
            if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return false;
            geometryEditor.discardAll();
            sceneViewport.invalidate();
            refreshSceneControls();
        }
        return fileOperations == null || fileOperations.requestClose(onReady);
    }

    void dispose() {
        if (disposed) return;
        disposed = true;
        disposeSafely(errors::close);
        if (geometryEditor != null) disposeSafely(geometryEditor::dispose);
        if (fileOperations != null) disposeSafely(fileOperations::dispose);
        if (sceneViewport != null) disposeSafely(sceneViewport::dispose);
        if (tabs != null) disposeSafely(tabs::dispose);
        if (cameraInput != null) disposeSafely(cameraInput::dispose);
    }

    private static void disposeSafely(Runnable cleanup) {
        try {
            cleanup.run();
        } catch (RuntimeException failure) {
            // Shutdown must still stop the remaining timers and listeners; no new windows are opened.
            failure.printStackTrace(System.err);
        }
    }

    @FXML
    private void initialize() {
        sceneViewport = new SceneViewport(canvas, viewport, workspace, this::showRenderError);
        transforms = new TransformPanel(transformPanel, () -> {
            sceneViewport.invalidate();
            sceneViewport.render();
            updateRenderFailureOverlay();
        });
        cameraInput = new CameraInput(viewport, workspace);
        geometryEditor = new GeometryEditor(geometryToolbar, viewport, canvas, workspace, () -> {
            sceneViewport.invalidate();
            refreshSceneControls();
        });
        sceneViewport.setEditor(geometryEditor);
        tabs = new SceneTabs(sceneTabs, workspace, this::refreshSceneControls);
        sceneTabs.getSelectionModel().selectedItemProperty().addListener((observable, oldTab, newTab) -> {
            if (oldTab != newTab) cameraInput.reset();
        });
        fileOperations = new SceneFileOperations(workspace, sceneViewport::aspectRatio,
                this::refreshSceneControls, this::showFileError);
        refreshSceneControls();
    }

    @FXML
    private void onNewSceneMenuItemClick() {
        tabs.createScene();
    }

    private void refreshSceneControls() {
        tabs.refresh();
        SceneDocument active = workspace.getActiveDocument();
        boolean closing = fileOperations.isClosing();
        shutdownHint.setVisible(closing);
        shutdownHint.setManaged(closing);
        loadModelMenuItem.setDisable(closing || active.isBusy() || active.isEditing());
        saveModelMenuItem.setDisable(closing || active.isBusy() || active.isEditing() || active.getModel() == null);
        transforms.showScene(active, closing || active.isBusy() || active.isEditing());
        geometryEditor.refresh(closing);
        emptySceneHint.setVisible(active.getModel() == null);
        emptySceneHint.setText(active.isBusy() ? "Loading model…" : "Empty scene — load an OBJ model to begin");
        sceneViewport.render(); // Switching tabs clears the old frame immediately.
        updateRenderFailureOverlay();
    }

    private void updateRenderFailureOverlay() {
        boolean paused = sceneViewport.isPaused();
        renderFailureOverlay.setVisible(paused);
        renderFailureOverlay.setManaged(paused);
    }

    @FXML
    private void onRetryPreview() {
        sceneViewport.invalidate();
        sceneViewport.render();
        updateRenderFailureOverlay();
    }

    private void showRenderError(RuntimeException failure) {
        if (cameraInput != null) cameraInput.reset();
        if (fileOperations != null) fileOperations.cancelPendingClose();
        updateRenderFailureOverlay();
        errors.show(ErrorReport.rendering(workspace.getActiveDocument().getDisplayName(), failure));
    }

    void showUnexpectedError(Thread thread, Throwable failure) {
        if (disposed) {
            failure.printStackTrace(System.err);
            return;
        }
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> showUnexpectedError(thread, failure));
            return;
        }
        prepareErrorWindow();
        errors.show(ErrorReport.unexpected("Scene: " + workspace.getActiveDocument().getDisplayName()
                + "\nThread: " + thread.getName(), failure));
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

    SceneFileOperations.OperationTask<Model> loadModel(SceneDocument document, Path file) {
        return fileOperations.load(document, file);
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
            UiTheme.apply(confirmation);
            if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        }
        saveModel(document, destination.toPath());
    }

    SceneFileOperations.OperationTask<Path> saveModel(SceneDocument document, Path file) {
        return fileOperations.save(document, file);
    }

    private static FileChooser modelFileChooser(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Model (*.obj)", "*.obj", "*.OBJ"));
        return chooser;
    }

    private static void setInitialDirectory(FileChooser chooser, Path modelPath) {
        if (modelPath != null && Files.isDirectory(modelPath.getParent()))
            chooser.setInitialDirectory(modelPath.getParent().toFile());
    }

    private void showFileError(String title, SceneDocument document, Path file, Throwable exception) {
        errors.show(ErrorReport.file(title, document.getDisplayName(), file, exception));
    }

}
