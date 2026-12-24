package com.cgvsu.scene;

import com.cgvsu.math.Matrix4f;
import com.cgvsu.model.Model;

import java.nio.file.Path;
import java.util.Objects;

/**
 * One independently editable object in the shared scene, with no JavaFX dependency.
 * Mutations belong to the UI thread; background file operations return data to it.
 */
public final class SceneModel {
    private final String name;
    private boolean visible = true;
    private final ModelTransform transform = new ModelTransform();
    private Model model;
    private Path modelPath;
    private boolean busy;
    private EditSession editing;
    private long exportedRevision;
    private Matrix4f exportedTransform;
    private RenderSettings renderSettings = RenderSettings.DEFAULT;
    private TextureData texture;

    public SceneModel(String name) {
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

    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean value) {
        visible = value;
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

    @Override
    public String toString() {
        return getDisplayName();
    }

    /**
     * Installs detached geometry, without changing scene cameras or other objects.
     */
    public void installModel(Model loaded, Path path) {
        if (isEditing()) throw new IllegalStateException("Finish editing before loading a model.");
        Objects.requireNonNull(loaded, "Model");
        Path absolutePath = Objects.requireNonNull(path, "Path").toAbsolutePath().normalize();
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

}
