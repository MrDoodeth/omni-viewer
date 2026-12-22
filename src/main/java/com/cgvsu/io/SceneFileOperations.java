package com.cgvsu.io;

import com.cgvsu.error.ErrorReport;
import com.cgvsu.math.Matrix4f;
import com.cgvsu.model.Model;
import com.cgvsu.objreader.ObjReader;
import com.cgvsu.objwriter.ObjWriter;
import com.cgvsu.objwriter.ObjWriterException;
import com.cgvsu.scene.ExportMode;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneModel;
import com.cgvsu.scene.TextureData;
import javafx.concurrent.Task;

import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

/**
 * Background import/export of detached data, tied to the originating object, not UI selection.
 */
public final class SceneFileOperations {
    @FunctionalInterface
    public interface ErrorHandler {
        void accept(String title, SceneModel model, Path path, Throwable error);
    }

    private final SceneDocument scene;
    private final DoubleSupplier aspectRatio;
    private final Runnable stateChanged;
    private final ErrorHandler errorHandler;
    private boolean disposed;
    private boolean loading;

    public SceneFileOperations(SceneDocument scene, DoubleSupplier aspectRatio, Runnable stateChanged, ErrorHandler errorHandler) {
        this.scene = scene;
        this.aspectRatio = aspectRatio;
        this.stateChanged = stateChanged;
        this.errorHandler = errorHandler;
    }

    public boolean isLoading() {
        return loading;
    }

    public Task<Model> load(Path file) {
        if (disposed || loading) throw new IllegalStateException("A model import is already running.");
        Task<Model> task = new Task<>() {
            @Override
            protected Model call() throws Exception {
                return ObjReader.readFile(file);
            }
        };
        task.setOnSucceeded(event -> {
            loading = false;
            if (disposed) return;
            try {
                scene.addModel(task.getValue(), file, aspectRatio.getAsDouble());
            } catch (RuntimeException failure) {
                errorHandler.accept("Cannot load model", null, file, failure);
            } finally {
                stateChanged.run();
            }
        });
        task.setOnFailed(event -> {
            loading = false;
            if (disposed) return;
            stateChanged.run();
            ErrorReport.rethrowFatal(task.getException());
            errorHandler.accept("Cannot load model", null, file, task.getException());
        });
        task.setOnCancelled(event -> {
            loading = false;
            if (!disposed) stateChanged.run();
        });
        loading = true;
        try {
            stateChanged.run();
            Thread.ofVirtual().name("obj-import").start(task);
        } catch (RuntimeException failure) {
            loading = false;
            throw failure;
        }
        return task;
    }

    public Task<Path> save(SceneModel scene, Path file) {
        return save(scene, file, ExportMode.APPLY_TRANSFORMS);
    }

    public Task<TextureData> loadTexture(SceneModel scene, Path file) {
        requireAvailable(scene);
        Model model = scene.getModel();
        if (model == null) throw new IllegalStateException("Load a model before attaching a texture.");
        return run(scene, "Cannot load texture", file, () -> TextureReader.read(file), texture -> {
            if (scene.getModel() == model) scene.setTexture(texture);
        });
    }

    public Task<Path> save(SceneModel scene, Path file, ExportMode mode) {
        requireAvailable(scene);
        java.util.Objects.requireNonNull(mode, "mode");
        if (scene.getModel() == null) throw new IllegalStateException("An empty scene cannot be exported.");
        Model model = scene.getModel();
        long revision = model.getRevision();
        Matrix4f transform = Matrix4f.identity();
        Model snapshot;
        if (mode == ExportMode.APPLY_TRANSFORMS) {
            transform = scene.getTransform().toMatrix();
            snapshot = scene.getTransform().applyTo(model);
        } else {
            snapshot = new Model(model.getVertices(), model.getTextureVertices(), model.getNormals(), model.getPolygons());
        }
        Matrix4f exportedTransform = transform;
        Path source = scene.getModelPath();
        return run(scene, "Cannot export model", file, () -> {
            if (file.toAbsolutePath().normalize().equals(source))
                throw new ObjWriterException("Export requires a new path, different from the source OBJ.");
            ObjWriter.writeFile(file, snapshot);
            return file;
        }, saved -> {
            if (scene.getModel() == model) scene.markExported(revision, exportedTransform);
        }); // Export does not change the source path or bake the live transform twice.
    }

    private void requireAvailable(SceneModel model) {
        if (disposed || !scene.contains(model) || model.isBusy() || model.isEditing())
            throw new IllegalStateException("Scene is not available for a file operation.");
    }

    private <T> Task<T> run(SceneModel scene, String title, Path file, Callable<T> operation, Consumer<T> success) {
        requireAvailable(scene);
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return operation.call();
            }
        };
        task.setOnSucceeded(event -> {
            scene.setBusy(false);
            if (disposed || !this.scene.contains(scene)) return;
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
            if (disposed || !this.scene.contains(scene)) return;
            stateChanged.run();
            ErrorReport.rethrowFatal(task.getException());
            errorHandler.accept(title, scene, file, task.getException());
        });
        task.setOnCancelled(event -> {
            scene.setBusy(false);
            if (!disposed && this.scene.contains(scene)) stateChanged.run();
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
