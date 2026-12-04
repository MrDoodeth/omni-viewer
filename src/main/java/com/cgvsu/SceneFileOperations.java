package com.cgvsu;

import com.cgvsu.model.Model;
import com.cgvsu.objreader.ObjReader;
import com.cgvsu.objwriter.ObjWriter;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import javafx.application.Platform;
import javafx.concurrent.Task;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

/**
 * Coordinates asynchronous file operations; callbacks run on the JavaFX application thread.
 */
final class SceneFileOperations {
    @FunctionalInterface
    interface ErrorHandler {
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
        if (disposed || closing || !workspace.contains(scene))
            throw new IllegalStateException("Scene is no longer available for file operations.");
        if (saving) scene.beginSave();
        else scene.beginFileOperation();
        active.add(scene);
        AtomicReference<Throwable> workerFailure = new AtomicReference<>();
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                try {
                    return operation.call();
                } catch (Exception | Error failure) {
                    workerFailure.set(failure);
                    throw failure;
                }
            }
        };
        task.setOnSucceeded(event -> {
            try {
                if (!disposed && workspace.contains(scene)) onSuccess.accept(task.getValue());
            } catch (RuntimeException exception) {
                cancelPendingClose();
                ErrorReport.rethrowFatal(exception);
                errorHandler.accept(title, scene, file, exception);
            }
        });
        task.setOnFailed(event -> {
            if (!disposed) {
                cancelPendingClose();
                ErrorReport.rethrowFatal(task.getException());
                errorHandler.accept(title, scene, file, task.getException());
            }
        });
        try {
            stateChanged.run();
            Thread.ofVirtual().name("obj-file-operation").start(() -> {
                try {
                    task.run();
                } finally {
                    // Do not release the lease on Task cancellation before the I/O worker returns.
                    Platform.runLater(() -> {
                        try {
                            // Task cancellation suppresses its failure event, not necessarily the actual I/O error.
                            Throwable failure = workerFailure.get();
                            if (!disposed && task.isCancelled() && failure != null && !(failure instanceof InterruptedException)) {
                                cancelPendingClose();
                                ErrorReport.rethrowFatal(failure);
                                errorHandler.accept(title, scene, file, failure);
                            }
                        } finally {
                            finish(scene, saving, title, file);
                        }
                    });
                }
            });
        } catch (RuntimeException startFailure) {
            // No worker was started: don't leave a scene or its save lease locked.
            cancelPendingClose();
            try {
                release(scene, saving);
            } catch (RuntimeException cleanupFailure) {
                startFailure.addSuppressed(cleanupFailure);
            } finally {
                active.remove(scene);
            }
            try {
                stateChanged.run();
            } catch (RuntimeException refreshFailure) {
                if (startFailure != refreshFailure) startFailure.addSuppressed(refreshFailure);
            }
            throw startFailure;
        }
        return task;
    }

    private static void release(SceneDocument scene, boolean saving) {
        if (saving) scene.finishSave();
        else scene.finishFileOperation();
    }

    private void finish(SceneDocument scene, boolean saving, String title, Path file) {
        RuntimeException failure = null;
        try {
            release(scene, saving);
        } catch (RuntimeException exception) {
            failure = exception;
        } finally {
            active.remove(scene);
        }
        if (disposed) return;
        try {
            stateChanged.run();
        } catch (RuntimeException refreshFailure) {
            if (failure == null) failure = refreshFailure;
            else if (failure != refreshFailure) failure.addSuppressed(refreshFailure);
        }
        if (failure != null) {
            cancelPendingClose();
            errorHandler.accept(title, scene, file, failure);
        } else if (closing && active.isEmpty()) {
            Runnable close = closeWhenFinished;
            cancelPendingClose();
            close.run();
        }
    }

    /**
     * Returns true if the caller may close now; otherwise closes after actual worker completion.
     * No cancellation is attempted: in-flight writes must finish their safe replacement step.
     */
    boolean requestClose(Runnable onReady) {
        if (disposed || active.isEmpty()) return true;
        if (!closing) {
            closing = true;
            closeWhenFinished = onReady;
            try {
                stateChanged.run();
            } catch (RuntimeException failure) {
                cancelPendingClose();
                throw failure;
            }
        }
        return false;
    }

    boolean isClosing() {
        return closing;
    }

    void cancelPendingClose() {
        closing = false;
        closeWhenFinished = null;
    }

    void dispose() {
        disposed = true;
        closing = false;
        closeWhenFinished = null;
    }
}
