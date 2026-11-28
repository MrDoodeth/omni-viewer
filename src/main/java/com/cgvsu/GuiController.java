package com.cgvsu;

import com.cgvsu.model.Model;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TabPane;
import javafx.scene.layout.StackPane;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javax.vecmath.Vector3f;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public class GuiController {
    private static final float TRANSLATION = .5f;

    @FXML private StackPane viewport;
    @FXML private Canvas canvas;
    @FXML private Label emptySceneHint;
    @FXML private Label shutdownHint;
    @FXML private TabPane sceneTabs;
    @FXML private MenuItem loadModelMenuItem;
    @FXML private MenuItem saveModelMenuItem;

    private final SceneWorkspace workspace = new SceneWorkspace();
    private SceneTabs tabs;
    private SceneViewport sceneViewport;
    private SceneFileOperations fileOperations;

    /** Called by the window close handler on the JavaFX thread. */
    boolean requestClose(Runnable onReady) {
        return fileOperations == null || fileOperations.requestClose(onReady);
    }

    void dispose() {
        if (fileOperations != null) fileOperations.dispose();
        if (sceneViewport != null) sceneViewport.dispose();
        if (tabs != null) tabs.dispose();
    }

    @FXML
    private void initialize() {
        sceneViewport = new SceneViewport(canvas, viewport, workspace);
        tabs = new SceneTabs(sceneTabs, workspace, this::refreshSceneControls);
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
        emptySceneHint.setVisible(active.getModel() == null);
        emptySceneHint.setText(active.isBusy() ? "Loading model…" : "Empty scene — load an OBJ model to begin");
        sceneViewport.render(); // Switching tabs clears the old frame immediately.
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
            if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        }
        saveModel(document, destination.toPath());
    }

    Task<Path> saveModel(SceneDocument document, Path file) {
        return fileOperations.save(document, file);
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

    private void showFileError(String title, SceneDocument document, Path file, Throwable exception) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.initOwner(canvas.getScene().getWindow());
        alert.initModality(Modality.NONE);
        alert.setTitle(title);
        alert.setHeaderText(document.getName() + " — " + file.getFileName());
        alert.setContentText(exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage());
        alert.show(); // Non-modal: a failure in a background scene must not block the active scene.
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
