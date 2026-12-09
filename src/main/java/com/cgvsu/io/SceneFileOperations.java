package com.cgvsu.io;

import com.cgvsu.error.ErrorReport;
import com.cgvsu.math.Matrix4f;
import com.cgvsu.model.Model;
import com.cgvsu.objreader.ObjReader;
import com.cgvsu.objwriter.ObjWriter;
import com.cgvsu.objwriter.ObjWriterException;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import javafx.concurrent.Task;

import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

/**
 * Background import/export of detached data, with callbacks for the originating tab.
 */
public final class SceneFileOperations {
    @FunctionalInterface
    public interface ErrorHandler {
        void accept(String title, SceneDocument scene, Path path, Throwable error);
    }

    private final SceneWorkspace workspace;
    private final DoubleSupplier aspectRatio;
    private final Runnable stateChanged;
    private final ErrorHandler errorHandler;
    private boolean disposed;

    public SceneFileOperations(SceneWorkspace workspace, DoubleSupplier aspectRatio, Runnable stateChanged, ErrorHandler errorHandler) {
        this.workspace = workspace;
        this.aspectRatio = aspectRatio;
        this.stateChanged = stateChanged;
        this.errorHandler = errorHandler;
    }

    public Task<Model> load(SceneDocument scene, Path file) {
        return run(scene, "Cannot load model", file, () -> ObjReader.readFile(file),
                model -> scene.installModel(model, file, (float) aspectRatio.getAsDouble()));
    }

    public Task<Path> save(SceneDocument scene, Path file) {
        requireAvailable(scene);
        if (scene.getModel() == null) throw new IllegalStateException("An empty scene cannot be exported.");
        Model model = scene.getModel();
        long revision = model.getRevision();
        Matrix4f transform = scene.getTransform().toMatrix();
        Model snapshot = scene.getTransform().applyTo(model);
        Path source = scene.getModelPath();
        return run(scene, "Cannot export model", file, () -> {
            if (file.toAbsolutePath().normalize().equals(source))
                throw new ObjWriterException("Export requires a new path, different from the source OBJ.");
            ObjWriter.writeFile(file, snapshot);
            return file;
        }, saved -> {
            if (scene.getModel() == model) scene.markExported(revision, transform);
        }); // Export does not change the source path or bake the live transform twice.
    }

    private void requireAvailable(SceneDocument scene) {
        if (disposed || !workspace.contains(scene) || scene.isBusy() || scene.isEditing())
            throw new IllegalStateException("Scene is not available for a file operation.");
    }

    private <T> Task<T> run(SceneDocument scene, String title, Path file, Callable<T> operation, Consumer<T> success) {
        requireAvailable(scene);
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return operation.call();
            }
        };
        task.setOnSucceeded(event -> {
            scene.setBusy(false);
            if (disposed || !workspace.contains(scene)) return;
            try {
                success.accept(task.getValue());
            } catch (RuntimeException failure) {
                errorHandler.accept(title, scene, file, failure);
            } finally {
                stateChanged.run();
            }
        });
        task.setOnFailed(event -> {
            scene.setBusy(false);
            if (disposed || !workspace.contains(scene)) return;
            stateChanged.run();
            ErrorReport.rethrowFatal(task.getException());
            errorHandler.accept(title, scene, file, task.getException());
        });
        task.setOnCancelled(event -> {
            scene.setBusy(false);
            if (!disposed && workspace.contains(scene)) stateChanged.run();
        });
        scene.setBusy(true);
        try {
            stateChanged.run();
            Thread.ofVirtual().name("obj-file-operation").start(task);
        } catch (RuntimeException failure) {
            scene.setBusy(false);
            throw failure;
        }
        return task;
    }

    public void dispose() {
        disposed = true; // Closing never waits for a worker; no callback may update a closed window.
    }
}
