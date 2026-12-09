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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.BiConsumer;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;

/**
 * Coordinates asynchronous file operations; callbacks run on the JavaFX application thread.
 */
final class SceneFileOperations {
    static final class OperationTask<T> extends Task<T> {
        private final Callable<T> operation;
        private final CompletableFuture<Void> completion = new CompletableFuture<>();

        private OperationTask(Callable<T> operation) {
            this.operation = operation;
        }

        @Override
        protected T call() throws Exception {
            return operation.call();
        }

        CompletionStage<Void> completion() {
            return completion.minimalCompletionStage();
        }
    }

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

    OperationTask<Model> load(SceneDocument scene, Path file) {
        return run(scene, false, "Cannot load model", file, operation -> () -> ObjReader.readFile(file),
                (operation, model) -> scene.installModel(operation, model, file, (float) aspectRatio.getAsDouble()));
    }

    OperationTask<Path> save(SceneDocument scene, Path file) {
        return run(scene, true, "Cannot save model", file,
                operation -> () -> {
                    ObjWriter.writeFile(file, operation.getModelToSave());
                    return file;
                }, (operation, savedPath) -> scene.setModelPath(operation, savedPath));
    }

    <T> OperationTask<T> run(SceneDocument scene, boolean saving, String title, Path file,
                             Function<SceneDocument.FileOperation, Callable<T>> operationFactory,
                             BiConsumer<SceneDocument.FileOperation, T> onSuccess) {
        if (disposed || closing || !workspace.contains(scene))
            throw new IllegalStateException("Scene is no longer available for file operations.");
        SceneDocument.FileOperation operation = scene.beginFileOperation(saving);
        active.add(scene);
        AtomicReference<Throwable> workerFailure = new AtomicReference<>();
        AtomicReference<Throwable> operationFailure = new AtomicReference<>();
        Callable<T> operationCall;
        try {
            operationCall = operationFactory.apply(operation);
        } catch (RuntimeException failure) {
            operation.close();
            active.remove(scene);
            stateChanged.run();
            throw failure;
        }
        OperationTask<T> task = new OperationTask<>(() -> {
            try {
                return operationCall.call();
            } catch (Exception | Error failure) {
                workerFailure.set(failure);
                throw failure;
            }
        });
        task.setOnSucceeded(event -> {
            try {
                if (!disposed && workspace.contains(scene)) onSuccess.accept(operation, task.getValue());
            } catch (RuntimeException exception) {
                operationFailure.set(exception);
                cancelPendingClose();
                ErrorReport.rethrowFatal(exception);
                errorHandler.accept(title, scene, file, exception);
            }
        });
        task.setOnFailed(event -> {
            if (!disposed) {
                cancelPendingClose();
                operationFailure.set(task.getException());
                ErrorReport.rethrowFatal(task.getException());
                errorHandler.accept(title, scene, file, task.getException());
            } else {
                operationFailure.set(task.getException());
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
                                operationFailure.compareAndSet(null, failure);
                                cancelPendingClose();
                                ErrorReport.rethrowFatal(failure);
                                errorHandler.accept(title, scene, file, failure);
                            }
                        } finally {
                            finish(scene, operation, title, file, operationFailure, task);
                        }
                    });
                }
            });
        } catch (RuntimeException startFailure) {
            // No worker was started: don't leave a scene or its save lease locked.
            cancelPendingClose();
            try {
                operation.close();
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

    <T> OperationTask<T> run(SceneDocument scene, boolean saving, String title, Path file,
                             Callable<T> operation, Consumer<T> onSuccess) {
        return run(scene, saving, title, file, ignored -> operation,
                (ignored, result) -> onSuccess.accept(result));
    }

    private void finish(SceneDocument scene, SceneDocument.FileOperation operation, String title, Path file,
                        AtomicReference<Throwable> operationFailure, OperationTask<?> task) {
        RuntimeException failure = null;
        try {
            operation.close();
        } catch (RuntimeException exception) {
            failure = exception;
        } finally {
            active.remove(scene);
        }
        try {
            if (!disposed) {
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
        } catch (RuntimeException completionFailure) {
            if (failure == null) failure = completionFailure;
            else if (failure != completionFailure) failure.addSuppressed(completionFailure);
        } finally {
            if (failure != null) operationFailure.compareAndSet(null, failure);
            Throwable resultFailure = operationFailure.get();
            if (resultFailure == null) task.completion.complete(null);
            else task.completion.completeExceptionally(resultFailure);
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
