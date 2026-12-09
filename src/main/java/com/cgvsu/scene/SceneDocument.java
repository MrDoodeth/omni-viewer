package com.cgvsu.scene;

import com.cgvsu.model.Model;
import com.cgvsu.render_engine.Camera;

import javax.vecmath.Matrix4f;
import javax.vecmath.Vector3f;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Independent scene document, with no dependency on JavaFX widgets.
 * Mutations belong to the UI thread; background file operations return data to it.
 */
public final class SceneDocument {
    private final String name;
    private final List<SceneCamera> cameras = new ArrayList<>();
    private SceneCamera activeCamera;
    private int nextCameraNumber = 1;
    private final ModelTransform transform = new ModelTransform();
    private Model model;
    private Path modelPath;
    private boolean busy;
    private EditSession editing;
    private long exportedRevision;
    private Matrix4f exportedTransform;
    private RenderSettings renderSettings = RenderSettings.DEFAULT;
    private TextureData texture;

    SceneDocument(String name) {
        this.name = Objects.requireNonNull(name);
        activeCamera = new SceneCamera("Camera " + nextCameraNumber++,
                new Camera(new Vector3f(0, 0, 100), new Vector3f(), 1, 1, .01f, 100000));
        cameras.add(activeCamera);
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
        return activeCamera.camera();
    }

    public List<SceneCamera> getCameras() {
        return List.copyOf(cameras);
    }

    public SceneCamera getActiveCamera() {
        return activeCamera;
    }

    public SceneCamera addCamera() {
        SceneCamera added = new SceneCamera("Camera " + nextCameraNumber++, getCamera().copy());
        cameras.add(added);
        activeCamera = added;
        return added;
    }

    public void selectCamera(SceneCamera selected) {
        if (!cameras.contains(selected)) throw new IllegalArgumentException("Camera does not belong to this scene.");
        activeCamera = selected;
    }

    public void removeActiveCamera() {
        if (cameras.size() == 1) throw new IllegalStateException("A scene must keep at least one camera.");
        int index = cameras.indexOf(activeCamera);
        cameras.remove(index);
        activeCamera = cameras.get(Math.min(index, cameras.size() - 1));
    }

    public void frameModel(float aspectRatio) {
        if (model == null) throw new IllegalStateException("No model to frame.");
        CameraFraming framing = calculateFraming(transform.applyTo(model), aspectRatio);
        getCamera().setPose(framing.position(), framing.target());
        getCamera().setAspectRatio(aspectRatio);
    }

    public RenderSettings getRenderSettings() {
        return renderSettings;
    }

    public void setRenderSettings(RenderSettings value) {
        renderSettings = Objects.requireNonNull(value);
    }

    public TextureData getTexture() {
        return texture;
    }

    public void setTexture(TextureData value) {
        if (model == null) throw new IllegalStateException("Load a model before attaching a texture.");
        texture = Objects.requireNonNull(value);
    }

    public void removeTexture() {
        texture = null;
        renderSettings = new RenderSettings(renderSettings.wireframe(), false,
                renderSettings.lighting(), renderSettings.baseColorRgb());
    }

    public boolean hasTextureCoordinates() {
        if (model == null || model.getTextureVertexCount() == 0 || model.getPolygonCount() == 0) return false;
        return model.getPolygons().stream().allMatch(p -> p.getTextureVertexIndices().size() == p.getVertexIndices().size());
    }

    public ModelTransform getTransform() {
        return transform;
    }

    public boolean isBusy() {
        return busy;
    }

    public void setBusy(boolean busy) {
        this.busy = busy;
    }

    public boolean isEditing() {
        return editing != null;
    }

    public boolean hasUnsavedChanges() {
        return model != null && (model.getRevision() != exportedRevision
                || !transform.toMatrix().equals(exportedTransform));
    }

    /**
     * Remember the state actually written, not any later changes to the live model.
     */
    public void markExported(long revision, Matrix4f matrix) {
        exportedRevision = revision;
        exportedTransform = new Matrix4f(matrix);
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
        getCamera().setPose(framing.position(), framing.target());
        model = loaded;
        modelPath = absolutePath;
        transform.reset();
        removeTexture();
        markExported(model.getRevision(), transform.toMatrix());
    }

    /**
     * Edit a detached draft; commit applies all validated geometry atomically.
     */
    public EditSession beginEditing() {
        if (model == null) throw new IllegalStateException("An empty scene cannot be edited.");
        if (busy || isEditing())
            throw new IllegalStateException("Scene is already editing or performing a file operation.");
        Model draft = new Model(model.getVertices(), model.getTextureVertices(), model.getNormals(), model.getPolygons());
        editing = new EditSession(draft);
        return editing;
    }

    public final class EditSession implements AutoCloseable {
        private final Model draft;
        private boolean closed;

        private EditSession(Model draft) {
            this.draft = draft;
        }

        public Model getDraft() {
            requireOpen();
            return draft;
        }

        public void commit() {
            requireOpen();
            model.setGeometry(draft.getVertices(), draft.getTextureVertices(), draft.getNormals(), draft.getPolygons());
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
