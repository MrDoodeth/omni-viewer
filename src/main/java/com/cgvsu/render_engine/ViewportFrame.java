package com.cgvsu.render_engine;

import com.cgvsu.math.Matrix4f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.scene.RenderSettings;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.TextureData;

import java.util.Objects;

/**
 * Immutable camera/model projection context shared by drawing and viewport picking.
 */
public final class ViewportFrame {
    private final Model model;
    private final Matrix4f modelViewProjection;
    private final Matrix4f modelMatrix;
    private final Vector3f cameraPosition;
    private final double width;
    private final double height;
    private final RenderSettings settings;
    private final TextureData texture;

    private ViewportFrame(Model model, Matrix4f modelMatrix, Matrix4f modelViewProjection, Vector3f cameraPosition,
                          double width, double height,
                          RenderSettings settings, TextureData texture) {
        this.model = model;
        this.modelMatrix = modelMatrix;
        this.modelViewProjection = modelViewProjection;
        this.cameraPosition = cameraPosition;
        this.width = width;
        this.height = height;
        this.settings = settings;
        this.texture = texture;
    }

    public static ViewportFrame capture(SceneDocument document, Model model, double width, double height) {
        Objects.requireNonNull(document, "document");
        if (!Double.isFinite(width) || !Double.isFinite(height) || width < 0 || height < 0)
            throw new IllegalArgumentException("Viewport dimensions must be finite and non-negative.");
        if (width > 0 && height > 0) document.getCamera().setAspectRatio((float) (width / height));
        Matrix4f modelMatrix = document.getTransform().toMatrix();
        Matrix4f mvp = document.getCamera().getProjectionMatrix()
                .multiply(document.getCamera().getViewMatrix())
                .multiply(modelMatrix);
        return new ViewportFrame(model, modelMatrix, mvp, document.getCamera().getPosition(), width, height,
                document.getRenderSettings(), document.getTexture());
    }

    public Model model() {
        return model;
    }

    public RenderSettings settings() {
        return settings;
    }

    public TextureData texture() {
        return texture;
    }

    public Matrix4f modelViewProjection() {
        return modelViewProjection;
    }

    /**
     * Local-to-world matrix for rasterizer positions and inverse-transpose normal transforms.
     */
    public Matrix4f modelMatrix() {
        return modelMatrix;
    }

    /**
     * World-space eye position, also usable as the camera-attached light position.
     */
    public Vector3f cameraPosition() {
        return cameraPosition;
    }

    public double width() {
        return width;
    }

    public double height() {
        return height;
    }
}
