package com.cgvsu.scene;

import com.cgvsu.model.Model;
import com.cgvsu.render_engine.Camera;

import javax.vecmath.Vector3f;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Independent scene document, with no dependency on JavaFX widgets.
 * Mutations belong to the UI thread; background file operations return data to it.
 */
public final class SceneDocument {
    private final String name;
    private final Camera camera = new Camera(new Vector3f(0, 0, 100), new Vector3f(), 1, 1, .01f, 100000);
    private final ModelTransform transform = new ModelTransform();
    private Model model;
    private Path modelPath;
    private FileOperation fileOperation;
    private EditSession editing;

    SceneDocument(String name) {
        this.name = Objects.requireNonNull(name);
    }

    public String getName() {
        return name;
    }

    public Model getModel() {
        return model;
    }

    public Path getModelPath() {
        return modelPath;
    }

    public Camera getCamera() {
        return camera;
    }

    public ModelTransform getTransform() {
        return transform;
    }

    public boolean isBusy() {
        return fileOperation != null;
    }

    public boolean isEditing() {
        return editing != null;
    }

    public String getDisplayName() {
        return modelPath == null ? name : name + " — " + modelPath.getFileName();
    }

    /**
     * Installs loaded geometry only after framing succeeds, leaving old state intact on failure.
     */
    public void installModel(Model loaded, Path path, float aspectRatio) {
        if (fileOperation != null) throw new IllegalStateException("A file operation must own model replacement.");
        installModelContents(loaded, path, aspectRatio);
    }

    public void installModel(FileOperation operation, Model loaded, Path path, float aspectRatio) {
        requireOperation(operation, FileOperation.Kind.LOAD);
        installModelContents(loaded, path, aspectRatio);
    }

    private void installModelContents(Model loaded, Path path, float aspectRatio) {
        if (isEditing()) throw new IllegalStateException("Finish editing before loading a model.");
        Objects.requireNonNull(loaded, "Model");
        Path absolutePath = Objects.requireNonNull(path, "Path").toAbsolutePath().normalize();
        CameraFraming framing = calculateFraming(loaded, aspectRatio);
        camera.setPose(framing.position(), framing.target());
        model = loaded;
        modelPath = absolutePath;
        transform.reset();
    }

    public void setModelPath(FileOperation operation, Path path) {
        requireOperation(operation, FileOperation.Kind.SAVE);
        if (operation.model != model) throw new IllegalStateException("The saved model is no longer installed.");
        if (model == null) throw new IllegalStateException("An empty scene cannot be saved.");
        modelPath = Objects.requireNonNull(path).toAbsolutePath().normalize();
    }

    public void setModelPath(Path path) {
        if (fileOperation != null) throw new IllegalStateException("A file operation must own the model path update.");
        if (model == null) throw new IllegalStateException("An empty scene cannot be saved.");
        modelPath = Objects.requireNonNull(path).toAbsolutePath().normalize();
    }

    public FileOperation beginFileOperation(boolean saving) {
        if (fileOperation != null || isEditing())
            throw new IllegalStateException("Scene is already editing or performing a file operation.");
        if (saving && model == null) throw new IllegalStateException("An empty scene cannot be saved.");
        Model operationModel = model;
        Model.ReadLease lease = saving ? operationModel.acquireReadLease() : null;
        FileOperation operation = new FileOperation(saving ? FileOperation.Kind.SAVE : FileOperation.Kind.LOAD,
                operationModel, lease);
        fileOperation = operation;
        return operation;
    }

    private void requireOperation(FileOperation operation, FileOperation.Kind kind) {
        if (operation == null || operation != fileOperation || operation.closed || operation.kind != kind)
            throw new IllegalStateException("Invalid or inactive file operation.");
    }

    /** Owns the scene lock and, for saves, the exact model lease until the worker has returned. */
    public final class FileOperation implements AutoCloseable {
        private enum Kind { LOAD, SAVE }

        private final Kind kind;
        private final Model model;
        private final Model.ReadLease lease;
        private boolean closed;

        private FileOperation(Kind kind, Model model, Model.ReadLease lease) {
            this.kind = kind;
            this.model = model;
            this.lease = lease;
        }

        public Model getModelToSave() {
            requireOperation(this, Kind.SAVE);
            return model;
        }

        @Override
        public void close() {
            requireOperation(this, kind);
            if (lease != null) lease.close();
            closed = true;
            fileOperation = null;
        }
    }

    /**
     * Edit a detached draft; commit applies all validated geometry atomically.
     */
    public EditSession beginEditing() {
        if (model == null) throw new IllegalStateException("An empty scene cannot be edited.");
        if (fileOperation != null || isEditing())
            throw new IllegalStateException("Scene is already editing or performing a file operation.");
        Model.ReadLease lease = model.acquireReadLease();
        try {
            Model draft = new Model(model.getVertices(), model.getTextureVertices(), model.getNormals(), model.getPolygons());
            editing = new EditSession(model, lease, draft);
            return editing;
        } catch (RuntimeException exception) {
            lease.close();
            throw exception;
        }
    }

    public final class EditSession implements AutoCloseable {
        private final Model original;
        private final Model.ReadLease lease;
        private final Model draft;
        private boolean closed;

        private EditSession(Model original, Model.ReadLease lease, Model draft) {
            this.original = original;
            this.lease = lease;
            this.draft = draft;
        }

        public Model getDraft() {
            requireOpen();
            return draft;
        }

        public void commit() {
            requireOpen();
            // The live model stays locked until the complete replacement has been prepared.
            var vertices = draft.getVertices();
            var textures = draft.getTextureVertices();
            var normals = draft.getNormals();
            var polygons = draft.getPolygons();
            original.replaceUnderLease(lease, vertices, textures, normals, polygons);
            close();
        }

        private void requireOpen() {
            if (closed || editing != this) throw new IllegalStateException("Edit session is already closed.");
        }

        /**
         * Closing without commit cancels the draft.
         */
        @Override
        public void close() {
            if (closed) return;
            closed = true;
            lease.close();
            if (editing == this) editing = null;
        }
    }

    private static CameraFraming calculateFraming(Model model, float aspectRatio) {
        if (model.getVertexCount() == 0) throw new IllegalArgumentException("Cannot frame a model without vertices.");
        if (!Float.isFinite(aspectRatio) || aspectRatio <= 0)
            throw new IllegalArgumentException("Invalid viewport aspect ratio.");
        double minX = Double.POSITIVE_INFINITY, minY = minX, minZ = minX;
        double maxX = Double.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;
        for (var vertex : model.getVertices()) {
            if (vertex == null || !Float.isFinite(vertex.x) || !Float.isFinite(vertex.y) || !Float.isFinite(vertex.z)) {
                throw new IllegalArgumentException("Model coordinates must be finite.");
            }
            minX = Math.min(minX, vertex.x);
            maxX = Math.max(maxX, vertex.x);
            minY = Math.min(minY, vertex.y);
            maxY = Math.max(maxY, vertex.y);
            minZ = Math.min(minZ, vertex.z);
            maxZ = Math.max(maxZ, vertex.z);
        }
        double x = (minX + maxX) / 2, y = (minY + maxY) / 2, z = (minZ + maxZ) / 2;
        double size = Math.max(maxX - minX, Math.max(maxY - minY, maxZ - minZ));
        double distance = Math.max(.1, size * 1.8 / Math.min(1, Math.max(aspectRatio, .1)));
        Vector3f target = new Vector3f((float) x, (float) y, (float) z);
        Vector3f position = new Vector3f((float) x, (float) y, (float) (z + distance));
        Vector3f direction = new Vector3f();
        direction.sub(target, position);
        if (!Float.isFinite(position.z) || !Float.isFinite(direction.lengthSquared()) || direction.lengthSquared() == 0) {
            throw new IllegalArgumentException("Model coordinates are too large for the current camera precision.");
        }
        return new CameraFraming(target, position);
    }

    private record CameraFraming(Vector3f target, Vector3f position) {
    }
}
