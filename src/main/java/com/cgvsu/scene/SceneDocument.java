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
    private boolean busy;
    private EditSession editing;
    private Model.ReadLease saveLease;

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
        return busy;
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
        if (isEditing()) throw new IllegalStateException("Finish editing before loading a model.");
        Objects.requireNonNull(loaded, "Model");
        Path absolutePath = Objects.requireNonNull(path, "Path").toAbsolutePath().normalize();
        CameraFraming framing = calculateFraming(loaded, aspectRatio);
        camera.setPose(framing.position(), framing.target());
        model = loaded;
        modelPath = absolutePath;
        transform.reset();
    }

    public void setModelPath(Path path) {
        if (model == null) throw new IllegalStateException("An empty scene cannot be saved.");
        modelPath = Objects.requireNonNull(path).toAbsolutePath().normalize();
    }

    public void beginFileOperation() {
        if (busy || isEditing())
            throw new IllegalStateException("Scene is already editing or performing a file operation.");
        busy = true;
    }

    public void finishFileOperation() {
        busy = false;
    }

    /**
     * Lock live geometry before starting a background save; release only when the writer actually returns.
     */
    public void beginSave() {
        if (model == null) throw new IllegalStateException("An empty scene cannot be saved.");
        beginFileOperation();
        try {
            saveLease = model.acquireReadLease();
        } catch (RuntimeException exception) {
            busy = false;
            throw exception;
        }
    }

    public void finishSave() {
        if (saveLease == null) throw new IllegalStateException("No save is running.");
        saveLease.close();
        saveLease = null;
        finishFileOperation();
    }

    /**
     * Edit a detached draft; commit applies all validated geometry atomically.
     */
    public EditSession beginEditing() {
        if (model == null) throw new IllegalStateException("An empty scene cannot be edited.");
        if (busy || isEditing())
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
