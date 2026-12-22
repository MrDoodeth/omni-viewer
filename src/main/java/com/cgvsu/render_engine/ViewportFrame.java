package com.cgvsu.render_engine;

import com.cgvsu.math.Matrix4f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.scene.RenderSettings;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneModel;
import com.cgvsu.scene.TextureData;

import java.util.List;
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
    private final List<Lighting.Point> lights;

    private ViewportFrame(Model model, Matrix4f modelMatrix, Matrix4f modelViewProjection, Vector3f cameraPosition,
                          double width, double height,
                          RenderSettings settings, TextureData texture, List<Lighting.Point> lights) {
        this.model = model;
        this.modelMatrix = modelMatrix;
        this.modelViewProjection = modelViewProjection;
        this.cameraPosition = cameraPosition;
        this.width = width;
        this.height = height;
        this.settings = settings;
        this.texture = texture;
        this.lights = lights;
    }

    public static ViewportFrame capture(SceneDocument document, SceneModel object, Model model, double width, double height) {
        Objects.requireNonNull(document, "document");
        if (!Double.isFinite(width) || !Double.isFinite(height) || width < 0 || height < 0)
            throw new IllegalArgumentException("Viewport dimensions must be finite and non-negative.");
        Objects.requireNonNull(object, "object");
        if (width > 0 && height > 0) document.getCamera().setAspectRatio(width / height);
        Matrix4f modelMatrix = object.getTransform().toMatrix();
        Matrix4f mvp = document.getCamera().getProjectionMatrix()
                .multiply(document.getCamera().getViewMatrix())
                .multiply(modelMatrix);
        return new ViewportFrame(model, modelMatrix, mvp, document.getCamera().getPosition(), width, height,
                object.getRenderSettings(), object.getTexture(), document.getLights().stream()
                .filter(light -> light.isEnabled() && light.getIntensity() > 0)
                .map(light -> new Lighting.Point(light.isFollowCamera() ? document.getCamera().getPosition() : light.getPosition(),
                        light.getColorRgb(), light.getIntensity())).toList());
    }

    public List<Lighting.Point> lights() {
        return lights;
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
