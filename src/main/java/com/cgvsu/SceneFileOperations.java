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
import java.util.HashSet;
import java.util.Set;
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
    private boolean closing;
    private Runnable closeWhenFinished;
    private final Set<SceneDocument> active = new HashSet<>();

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

    <T> Task<T> run(SceneDocument scene, boolean saving, String title, Path file,
                            Callable<T> operation, Consumer<T> onSuccess) {
        if (disposed || closing || !workspace.contains(scene)) throw new IllegalStateException("Scene is no longer available for file operations.");
        if (saving) scene.beginSave(); else scene.beginFileOperation();
        active.add(scene);
        stateChanged.run();
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return operation.call(); }
        };
        task.setOnSucceeded(event -> {
            try {
                if (!disposed && workspace.contains(scene)) onSuccess.accept(task.getValue());
            } catch (RuntimeException exception) {
                cancelPendingClose();
                errorHandler.accept(title, scene, file, exception);
            }
        });
        task.setOnFailed(event -> {
            if (!disposed) {
                cancelPendingClose();
                errorHandler.accept(title, scene, file, task.getException());
            }
        });
        Thread.ofVirtual().name("obj-file-operation").start(() -> {
            try {
                task.run();
            } finally {
                // Do not release the lease on Task cancellation before the I/O worker returns.
                Platform.runLater(() -> {
                    if (saving) scene.finishSave(); else scene.finishFileOperation();
                    active.remove(scene);
                    if (!disposed) {
                        stateChanged.run();
                        if (closing && active.isEmpty()) {
                            Runnable close = closeWhenFinished;
                            closing = false;
                            closeWhenFinished = null;
                            close.run();
                        }
                    }
                });
            }
        });
        return task;
    }

    /** Returns true if the caller may close now; otherwise closes after actual worker completion.
     * No cancellation is attempted: in-flight writes must finish their safe replacement step.
     */
    boolean requestClose(Runnable onReady) {
        if (disposed || active.isEmpty()) return true;
        if (!closing) {
            closing = true;
            closeWhenFinished = onReady;
            stateChanged.run();
        }
        return false;
    }

    boolean isClosing() { return closing; }

    private void cancelPendingClose() {
        closing = false;
        closeWhenFinished = null;
    }

    void dispose() {
        disposed = true;
        closing = false;
        closeWhenFinished = null;
    }
}
