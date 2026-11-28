package com.cgvsu;

import com.cgvsu.model.Model;
import com.cgvsu.objreader.ObjReader;
import com.cgvsu.objwriter.ObjWriter;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import javafx.application.Platform;
import javafx.concurrent.Task;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

/** Coordinates asynchronous file operations; callbacks run on the JavaFX application thread. */
final class SceneFileOperations {
    @FunctionalInterface interface ErrorHandler {
        void accept(String title, SceneDocument scene, Path path, Throwable error);
    }

    private final SceneWorkspace workspace;
    private final DoubleSupplier aspectRatio;
    private final Runnable stateChanged;
    private final ErrorHandler errorHandler;
    private boolean disposed;

    SceneFileOperations(SceneWorkspace workspace, DoubleSupplier aspectRatio, Runnable stateChanged, ErrorHandler errorHandler) {
        this.workspace = workspace;
        this.aspectRatio = aspectRatio;
        this.stateChanged = stateChanged;
        this.errorHandler = errorHandler;
    }

    Task<Model> load(SceneDocument scene, Path file) {
        return run(scene, false, "Cannot load model", file, () -> ObjReader.readFile(file),
                model -> scene.installModel(model, file, (float) aspectRatio.getAsDouble()));
    }

    Task<Path> save(SceneDocument scene, Path file) {
        Model model = scene.getModel();
        if (model == null) throw new IllegalStateException("An empty scene cannot be saved.");
        return run(scene, true, "Cannot save model", file, () -> {
            ObjWriter.writeFile(file, model);
            return file;
        }, scene::setModelPath);
    }

    private <T> Task<T> run(SceneDocument scene, boolean saving, String title, Path file,
                            Callable<T> operation, Consumer<T> onSuccess) {
        if (disposed || !workspace.contains(scene)) throw new IllegalStateException("Scene is no longer open.");
        if (saving) scene.beginSave(); else scene.beginFileOperation();
        stateChanged.run();
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return operation.call(); }
        };
        task.setOnSucceeded(event -> {
            try {
                if (!disposed && workspace.contains(scene)) onSuccess.accept(task.getValue());
            } catch (RuntimeException exception) {
                errorHandler.accept(title, scene, file, exception);
            }
        });
        task.setOnFailed(event -> {
            if (!disposed) errorHandler.accept(title, scene, file, task.getException());
        });
        Thread.ofVirtual().name("obj-file-operation").start(() -> {
            try {
                task.run();
            } finally {
                // Do not release the lease on Task cancellation before the I/O worker returns.
                Platform.runLater(() -> {
                    if (saving) scene.finishSave(); else scene.finishFileOperation();
                    if (!disposed) stateChanged.run();
                });
            }
        });
        return task;
    }

    void dispose() { disposed = true; }
}
