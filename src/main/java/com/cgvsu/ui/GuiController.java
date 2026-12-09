package com.cgvsu.ui;

import com.cgvsu.error.ErrorDialogs;
import com.cgvsu.error.ErrorReport;
import com.cgvsu.io.SceneFileOperations;
import com.cgvsu.model.Model;
import com.cgvsu.render_engine.RenderEngine;
import com.cgvsu.scene.ExportMode;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import com.cgvsu.scene.TextureData;
import com.cgvsu.ui.state.SceneUiState;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.layout.StackPane;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

public class GuiController {
    @FXML
    private StackPane viewport;
    @FXML
    private Canvas canvas;
    @FXML
    private Label emptySceneHint;
    @FXML
    private TabPane sceneTabs;
    @FXML
    private MenuItem loadModelMenuItem;
    @FXML
    private MenuItem saveModelMenuItem;
    @FXML
    private TransformPanel transformPanelController;
    @FXML
    private GeometryEditor geometryEditorController;
    @FXML
    private SceneSettingsPanel sceneSettingsController;
    @FXML
    private MenuItem loadTextureMenuItem;

    private final SceneWorkspace workspace = new SceneWorkspace();
    private SceneTabs tabs;
    private SceneViewport sceneViewport;
    private SceneFileOperations fileOperations;
    private CameraInput cameraInput;
    private volatile boolean disposed;
    private final ErrorDialogs errors = new ErrorDialogs(
            () -> canvas == null || canvas.getScene() == null ? null : canvas.getScene().getWindow());

    private void prepareErrorResponse() {
        if (cameraInput != null) cameraInput.reset();
    }

    /**
     * Called by the window close handler on the JavaFX thread.
     */
    public boolean requestClose() {
        List<SceneDocument> changed = workspace.getDocuments().stream()
                .filter(scene -> scene.hasUnsavedChanges() || scene.isEditing()).toList();
        if (!changed.isEmpty() && !confirmDiscard(changed, "close the window")) return false;
        if (geometryEditorController != null && geometryEditorController.hasEdits()) {
            geometryEditorController.discardAll();
            sceneViewport.invalidate();
            refreshSceneControls();
        }
        return true;
    }

    private boolean confirmDiscard(List<SceneDocument> documents, String action) {
        String names = String.join("\n", documents.stream().map(SceneDocument::getDisplayName).toList());
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "These scenes have unsaved changes or open geometry edits:\n\n" + names
                        + "\n\nExport the model first to keep your changes.\nDiscard changes and " + action + "?",
                ButtonType.OK, ButtonType.CANCEL);
        confirmation.initOwner(canvas.getScene().getWindow());
        confirmation.setTitle("Unsaved changes");
        confirmation.setHeaderText("Unsaved changes");
        UiTheme.apply(confirmation);
        return confirmation.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    public void dispose() {
        if (disposed) return;
        disposed = true;
        disposeSafely(errors::close);
        if (geometryEditorController != null) disposeSafely(geometryEditorController::dispose);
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
        transformPanelController.setOnChanged(() -> {
            sceneViewport.invalidate();
            sceneViewport.render();
        });
        cameraInput = new CameraInput(viewport, workspace);
        sceneSettingsController.attach(() -> {
            sceneViewport.invalidate();
            refreshSceneControls();
        }, () -> {
            cameraInput.reset();
            sceneViewport.invalidate();
            refreshSceneControls();
        }, this::onLoadTextureMenuItemClick, sceneViewport::aspectRatio);
        geometryEditorController.attach(viewport, canvas, workspace, () -> {
            sceneViewport.invalidate();
            refreshSceneControls();
        });
        sceneViewport.setEditor(geometryEditorController);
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
        SceneUiState state = SceneUiState.capture(active);
        loadModelMenuItem.setDisable(!state.canLoad());
        saveModelMenuItem.setDisable(!state.canSave());
        loadTextureMenuItem.setDisable(!state.canLoad() || !state.hasModel());
        transformPanelController.showScene(active, !state.canTransform());
        sceneSettingsController.showScene(active, RenderEngine.capabilities());
        geometryEditorController.refresh(state);
        emptySceneHint.setVisible(active.getModel() == null);
        emptySceneHint.setText(active.isBusy() ? "Loading model…" : "Empty scene — load an OBJ model to begin");
        sceneViewport.render(); // Switching tabs clears the old frame immediately.
    }

    private void showRenderError(RuntimeException failure) {
        prepareErrorResponse();
        errors.show(ErrorReport.rendering(workspace.getActiveDocument().getDisplayName(), failure));
    }

    public void showUnexpectedError(Thread thread, Throwable failure) {
        if (disposed) {
            failure.printStackTrace(System.err);
            return;
        }
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> showUnexpectedError(thread, failure));
            return;
        }
        prepareErrorResponse();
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

    Task<Model> loadModel(SceneDocument document, Path file) {
        if (document.hasUnsavedChanges() && !confirmDiscard(List.of(document), "load another model")) return null;
        return fileOperations.load(document, file);
    }

    @FXML
    private void onSaveModelMenuItemClick() {
        SceneDocument document = workspace.getActiveDocument();
        if (document.isBusy() || document.isEditing() || document.getModel() == null) return;
        var choice = ExportOptionsDialog.show(canvas.getScene().getWindow());
        if (choice.isEmpty()) return;
        ExportMode mode = choice.get();
        FileChooser chooser = modelFileChooser("Export " + document.getName() + " to a new OBJ ("
                + (mode == ExportMode.APPLY_TRANSFORMS ? "transforms applied" : "local coordinates") + ")");
        Path modelPath = document.getModelPath();
        String sourceName = modelPath == null ? "model.obj" : modelPath.getFileName().toString();
        chooser.setInitialFileName(sourceName.replaceFirst("(?i)\\.obj$", "") + "-export.obj");
        setInitialDirectory(chooser, modelPath);
        File selected = chooser.showSaveDialog(canvas.getScene().getWindow());
        if (selected == null) return;
        File destination = selected.getName().toLowerCase(Locale.ROOT).endsWith(".obj")
                ? selected : new File(selected.getPath() + ".obj");
        saveModel(document, destination.toPath(), mode);
    }

    Task<Path> saveModel(SceneDocument document, Path file) {
        return fileOperations.save(document, file);
    }

    Task<Path> saveModel(SceneDocument document, Path file, ExportMode mode) {
        return fileOperations.save(document, file, mode);
    }

    @FXML
    private void onLoadTextureMenuItemClick() {
        SceneDocument document = workspace.getActiveDocument();
        if (document.isBusy() || document.isEditing() || document.getModel() == null) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Load Texture into " + document.getName());
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Texture (*.png, *.jpg, *.jpeg)",
                "*.png", "*.PNG", "*.jpg", "*.JPG", "*.jpeg", "*.JPEG"));
        setInitialDirectory(chooser, document.getTexture() == null ? document.getModelPath() : document.getTexture().path());
        File file = chooser.showOpenDialog(canvas.getScene().getWindow());
        if (file != null) loadTexture(document, file.toPath());
    }

    Task<TextureData> loadTexture(SceneDocument document, Path file) {
        return fileOperations.loadTexture(document, file);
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
        prepareErrorResponse();
        errors.show(ErrorReport.file(title, document.getDisplayName(), file, exception));
    }

}
