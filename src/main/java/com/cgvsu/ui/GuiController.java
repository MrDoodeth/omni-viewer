package com.cgvsu.ui;

import com.cgvsu.error.ErrorDialogs;
import com.cgvsu.error.ErrorReport;
import com.cgvsu.io.SceneFileOperations;
import com.cgvsu.model.Model;
import com.cgvsu.scene.ExportMode;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneModel;
import com.cgvsu.scene.TextureData;
import com.cgvsu.ui.state.SceneUiState;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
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
    private Label activeModelOverlay;
    @FXML
    private ModelsPanel modelsController;
    @FXML
    private LightsPanel lightsController;
    @FXML
    private CamerasPanel camerasController;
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

    private final SceneDocument scene = new SceneDocument();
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
        List<SceneModel> changed = scene.getModels().stream()
                .filter(model -> model.hasUnsavedChanges() || model.isEditing()).toList();
        if (!changed.isEmpty() && !confirmDiscard(changed, "close the window")) return false;
        if (geometryEditorController != null && geometryEditorController.hasEdits()) {
            geometryEditorController.discardAll();
            refreshSceneControls();
        }
        return true;
    }

    private boolean confirmDiscard(List<SceneModel> documents, String action) {
        String names = String.join("\n", documents.stream().map(SceneModel::getDisplayName).toList());
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "Unsaved changes or open edits:\n\n" + names
                        + "\n\nDiscard changes and " + action + "?",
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
        sceneViewport = new SceneViewport(canvas, viewport, scene, this::showRenderError);
        transformPanelController.setOnChanged(() -> {
            modelsController.refresh(fileOperations != null && fileOperations.isLoading());
            sceneViewport.render();
        });
        cameraInput = new CameraInput(viewport, scene);
        sceneSettingsController.attach(this::refreshSceneControls, this::openTextureChooser);
        camerasController.attach(scene, () -> {
            cameraInput.reset();
            refreshSceneControls();
        });
        geometryEditorController.attach(viewport, canvas, scene, sceneViewport::depthAt, this::refreshSceneControls);
        sceneViewport.setEditor(geometryEditorController);
        modelsController.attach(scene, () -> {
            cameraInput.reset();
            refreshSceneControls();
        }, this::onOpenModelMenuItemClick, this::removeActiveModel);
        lightsController.attach(scene, sceneViewport::render);
        fileOperations = new SceneFileOperations(scene, sceneViewport::aspectRatio,
                this::refreshSceneControls, this::showFileError);
        refreshSceneControls();
    }

    SceneDocument getSceneDocument() {
        return scene;
    }

    private void removeActiveModel() {
        var object = scene.getActiveModel();
        if (object == null) return;
        if ((object.hasUnsavedChanges() || object.isEditing())
                && !confirmDiscard(List.of(object), "remove this model")) return;
        geometryEditorController.discard(object);
        scene.removeModel(object);
        refreshSceneControls();
    }

    void refreshSceneControls() {
        SceneModel active = scene.getActiveModel();
        activeModelOverlay.setText(active == null ? "" : "Active: " + active.getDisplayName());
        activeModelOverlay.setVisible(active != null);
        SceneUiState state = SceneUiState.capture(active);
        modelsController.refresh(fileOperations != null && fileOperations.isLoading());
        loadModelMenuItem.setDisable(fileOperations != null && fileOperations.isLoading());
        saveModelMenuItem.setDisable(scene.getModels().stream().noneMatch(model -> SceneUiState.capture(model).canSave()));
        transformPanelController.showModel(active, !state.canTransform());
        sceneSettingsController.showScene(scene);
        camerasController.refresh();
        geometryEditorController.refresh(state);
        emptySceneHint.setVisible(scene.getModels().stream().noneMatch(SceneModel::isVisible));
        emptySceneHint.setText(fileOperations != null && fileOperations.isLoading() ? "Loading model…"
                : scene.getModels().isEmpty() ? "Load an OBJ model" : "All models are hidden");
        sceneViewport.render();
    }

    private void showRenderError(RuntimeException failure) {
        prepareErrorResponse();
        errors.show(ErrorReport.rendering("Scene", failure));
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
        errors.show(ErrorReport.unexpected("Scene\nThread: " + thread.getName(), failure));
    }

    @FXML
    private void onOpenModelMenuItemClick() {
        if (fileOperations.isLoading()) return;
        SceneModel document = scene.getActiveModel();
        FileChooser chooser = modelFileChooser("Add Model");
        setInitialDirectory(chooser, document == null ? null : document.getModelPath());
        File file = chooser.showOpenDialog(canvas.getScene().getWindow());
        if (file != null) loadModel(file.toPath());
    }

    Task<Model> loadModel(Path file) {
        return fileOperations.load(file);
    }

    @FXML
    private void onSaveModelMenuItemClick() {
        var choice = ExportOptionsDialog.show(canvas.getScene().getWindow(), scene);
        if (choice.isEmpty()) return;
        SceneModel document = choice.get().model();
        ExportMode mode = choice.get().mode();
        FileChooser chooser = modelFileChooser("Export OBJ — " + document.getName());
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

    Task<Path> saveModel(SceneModel document, Path file) {
        return fileOperations.save(document, file);
    }

    Task<Path> saveModel(SceneModel document, Path file, ExportMode mode) {
        return fileOperations.save(document, file, mode);
    }

    /**
     * Texture selection belongs to the Texture section of the workspace settings panel.
     */
    private void openTextureChooser() {
        SceneModel document = scene.getActiveModel();
        if (document == null || document.isBusy() || document.isEditing()) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Load Texture — " + document.getName());
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Texture (*.png, *.jpg, *.jpeg)",
                "*.png", "*.PNG", "*.jpg", "*.JPG", "*.jpeg", "*.JPEG"));
        setInitialDirectory(chooser, document.getTexture() == null ? document.getModelPath() : document.getTexture().path());
        File file = chooser.showOpenDialog(canvas.getScene().getWindow());
        if (file != null) loadTexture(document, file.toPath());
    }

    Task<TextureData> loadTexture(SceneModel document, Path file) {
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

    private void showFileError(String title, SceneModel document, Path file, Throwable exception) {
        prepareErrorResponse();
        errors.show(ErrorReport.file(title, document == null ? "Scene" : document.getDisplayName(), file, exception));
    }

}
