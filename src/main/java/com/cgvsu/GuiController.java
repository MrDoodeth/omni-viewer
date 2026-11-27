package com.cgvsu;

import com.cgvsu.render_engine.RenderEngine;
import javafx.fxml.FXML;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.event.ActionEvent;
import javafx.scene.canvas.Canvas;
import javafx.scene.layout.StackPane;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.MenuItem;
import javafx.concurrent.Task;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import java.nio.file.Files;
import java.io.File;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javax.vecmath.Vector3f;

import com.cgvsu.model.Model;
import com.cgvsu.objreader.ObjReader;
import com.cgvsu.objwriter.ObjWriter;
import com.cgvsu.render_engine.Camera;

public class GuiController {

    private static final float TRANSLATION = 0.5F;

    @FXML
    private StackPane viewport;

    @FXML
    private Canvas canvas;

    @FXML
    private MenuItem loadModelMenuItem;

    @FXML
    private MenuItem saveModelMenuItem;

    private Model mesh;
    private File modelFile;

    private final Camera camera = new Camera(
            new Vector3f(0, 0, 100),
            new Vector3f(0, 0, 0),
            1.0F, 1, 0.01F, 100000);

    private Timeline timeline;

    void dispose() {
        if (timeline != null) timeline.stop();
    }

    @FXML
    private void initialize() {
        canvas.widthProperty().bind(viewport.widthProperty());
        canvas.heightProperty().bind(viewport.heightProperty());

        timeline = new Timeline();
        timeline.setCycleCount(Animation.INDEFINITE);

        KeyFrame frame = new KeyFrame(Duration.millis(15), event -> {
            double width = canvas.getWidth();
            double height = canvas.getHeight();

            canvas.getGraphicsContext2D().clearRect(0, 0, width, height);
            if (width <= 0 || height <= 0) return;
            camera.setAspectRatio((float) (width / height));

            if (mesh != null) {
                RenderEngine.render(canvas.getGraphicsContext2D(), camera, mesh, (int) width, (int) height);
            }
        });

        timeline.getKeyFrames().add(frame);
        timeline.play();
    }

    @FXML
    private void onOpenModelMenuItemClick() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Model (*.obj)", "*.obj"));
        fileChooser.setTitle("Load Model");

        File file = fileChooser.showOpenDialog(canvas.getScene().getWindow());
        if (file == null) {
            return;
        }

        runFileOperation("Cannot load model", file, () -> ObjReader.readFile(file.toPath()), loaded -> {
            frameModel(loaded);
            mesh = loaded;
            modelFile = file;
        });
    }

    @FXML
    private void onSaveModelMenuItemClick() {
        if (mesh == null) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Model As (geometry only)");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Model (*.obj)", "*.obj"));
        chooser.setInitialFileName(modelFile == null ? "model.obj" : modelFile.getName());
        if (modelFile != null && modelFile.getParentFile().isDirectory()) chooser.setInitialDirectory(modelFile.getParentFile());
        File selected = chooser.showSaveDialog(canvas.getScene().getWindow());
        if (selected == null) return;
        File destination = selected.getName().toLowerCase(Locale.ROOT).endsWith(".obj")
                ? selected : new File(selected.getPath() + ".obj");
        // The native dialog may not have checked the path after adding the extension.
        if (!destination.equals(selected) && Files.exists(destination.toPath())) {
            Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                    "Replace " + destination.getName() + "?", ButtonType.OK, ButtonType.CANCEL);
            confirmation.initOwner(canvas.getScene().getWindow());
            confirmation.setTitle("Confirm overwrite");
            confirmation.setHeaderText("The destination already exists");
            if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        }
        Model modelToSave = mesh;
        runFileOperation("Cannot save model", destination, () -> {
            ObjWriter.writeFile(destination.toPath(), modelToSave);
            return destination;
        }, saved -> modelFile = saved);
    }

    private <T> void runFileOperation(String errorTitle, File file, Callable<T> operation, Consumer<T> onSuccess) {
        loadModelMenuItem.setDisable(true);
        saveModelMenuItem.setDisable(true);
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return operation.call();
            }
        };
        task.setOnSucceeded(event -> {
            try {
                onSuccess.accept(task.getValue());
            } catch (RuntimeException exception) {
                showFileError(errorTitle, file, exception);
            } finally {
                finishFileOperation();
            }
        });
        task.setOnFailed(event -> {
            finishFileOperation();
            showFileError(errorTitle, file, task.getException());
        });
        Thread.ofVirtual().name("obj-file-operation").start(task);
    }

    private void finishFileOperation() {
        loadModelMenuItem.setDisable(false);
        saveModelMenuItem.setDisable(mesh == null);
    }

    private void showFileError(String title, File file, Throwable exception) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.initOwner(canvas.getScene().getWindow());
        alert.setTitle(title);
        alert.setHeaderText(file.getName());
        alert.setContentText(exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage());
        alert.showAndWait();
    }

    private void frameModel(Model model) {
        float minX = Float.POSITIVE_INFINITY, minY = minX, minZ = minX;
        float maxX = Float.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;
        for (var vertex : model.vertices) {
            minX = Math.min(minX, vertex.x); maxX = Math.max(maxX, vertex.x);
            minY = Math.min(minY, vertex.y); maxY = Math.max(maxY, vertex.y);
            minZ = Math.min(minZ, vertex.z); maxZ = Math.max(maxZ, vertex.z);
        }
        float x = (minX + maxX) / 2, y = (minY + maxY) / 2, z = (minZ + maxZ) / 2;
        float size = Math.max(maxX - minX, Math.max(maxY - minY, maxZ - minZ));
        float aspect = (float) (canvas.getHeight() > 0 ? canvas.getWidth() / canvas.getHeight() : 1);
        float distance = Math.max(0.1f, size * 1.8f / Math.min(1, Math.max(aspect, 0.1f)));
        camera.setTarget(new Vector3f(x, y, z));
        camera.setPosition(new Vector3f(x, y, z + distance));
    }

    @FXML
    public void handleCameraForward(ActionEvent actionEvent) {
        camera.movePosition(new Vector3f(0, 0, -TRANSLATION));
    }

    @FXML
    public void handleCameraBackward(ActionEvent actionEvent) {
        camera.movePosition(new Vector3f(0, 0, TRANSLATION));
    }

    @FXML
    public void handleCameraLeft(ActionEvent actionEvent) {
        camera.movePosition(new Vector3f(TRANSLATION, 0, 0));
    }

    @FXML
    public void handleCameraRight(ActionEvent actionEvent) {
        camera.movePosition(new Vector3f(-TRANSLATION, 0, 0));
    }

    @FXML
    public void handleCameraUp(ActionEvent actionEvent) {
        camera.movePosition(new Vector3f(0, TRANSLATION, 0));
    }

    @FXML
    public void handleCameraDown(ActionEvent actionEvent) {
        camera.movePosition(new Vector3f(0, -TRANSLATION, 0));
    }
}
