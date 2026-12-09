package com.cgvsu.render_engine;

import com.cgvsu.model.Model;
import com.cgvsu.scene.SceneDocument;

import com.cgvsu.math.Matrix4f;
import java.util.Objects;

/**
 * Immutable camera/model projection context shared by drawing and viewport picking.
 */
public final class ViewportFrame {
    private final Model model;
    private final Matrix4f modelViewProjection;
    private final double width;
    private final double height;

    private ViewportFrame(Model model, Matrix4f modelViewProjection, double width, double height) {
        this.model = model;
        this.modelViewProjection = modelViewProjection;
        this.width = width;
        this.height = height;
    }

    public static ViewportFrame capture(SceneDocument document, Model model, double width, double height) {
        Objects.requireNonNull(document, "document");
        if (!Double.isFinite(width) || !Double.isFinite(height) || width < 0 || height < 0)
            throw new IllegalArgumentException("Viewport dimensions must be finite and non-negative.");
        if (width > 0 && height > 0) document.getCamera().setAspectRatio((float) (width / height));
        Matrix4f mvp = document.getCamera().getProjectionMatrix();
        mvp = mvp.multiply(document.getCamera().getViewMatrix());
        mvp = mvp.multiply(document.getTransform().toMatrix());
        return new ViewportFrame(model, mvp, width, height);
    }

    public Model model() {
        return model;
    }

    public com.cgvsu.math.Matrix4f modelViewProjection() {
        return new Matrix4f(modelViewProjection);
    }

    public double width() {
        return width;
    }

    public double height() {
        return height;
    }
}
