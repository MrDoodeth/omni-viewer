package com.cgvsu.ui;

import com.cgvsu.render_engine.RenderEngine;
import com.cgvsu.render_engine.ViewportFrame;
import com.cgvsu.scene.SceneDocument;
import javafx.animation.AnimationTimer;
import javafx.scene.canvas.Canvas;
import javafx.scene.layout.StackPane;

import java.util.ArrayList;
import java.util.function.Consumer;

/**
 * Owns the shared canvas, depth buffer and redraw lifecycle, not scene data.
 */
final class SceneViewport {
    private final Canvas canvas;
    private final SceneDocument scene;
    private double[][] depth = new double[0][0];
    private final AnimationTimer timer;
    private GeometryEditor editor;
    private final Consumer<RuntimeException> onError;

    void setEditor(GeometryEditor editor) {
        this.editor = editor;
    }

    SceneViewport(Canvas canvas, StackPane viewport, SceneDocument scene, Consumer<RuntimeException> onError) {
        this.canvas = canvas;
        this.scene = scene;
        this.onError = onError;
        canvas.widthProperty().bind(viewport.widthProperty());
        canvas.heightProperty().bind(viewport.heightProperty());
        timer = new AnimationTimer() {
            private long lastFrame;

            @Override
            public void handle(long now) {
                if (now - lastFrame < 1_000_000_000L / 60) return;
                lastFrame = now;
                render();
            }
        };
        timer.start();
    }

    void render() {
        try {
            drawFrame();
            timer.start();
        } catch (RuntimeException exception) {
            // Resume on the next successful explicit render, without repeating error dialogs each frame.
            timer.stop();
            onError.accept(exception);
        }
    }

    private void drawFrame() {
        double width = canvas.getWidth(), height = canvas.getHeight();
        if (width <= 0 || height <= 0) return;
        canvas.getGraphicsContext2D().clearRect(0, 0, width, height);
        var frames = new ArrayList<ViewportFrame>();
        ViewportFrame activeFrame = null;
        for (var object : scene.getModels()) {
            if (!object.isVisible()) continue;
            var model = editor == null ? object.getModel() : editor.displayedModel(object);
            ViewportFrame frame = ViewportFrame.capture(scene, object, model, width, height);
            frames.add(frame);
            if (object == scene.getActiveModel()) activeFrame = frame;
        }
        int wireframeRgb = ((int) Math.round(UiTheme.WIREFRAME.getRed() * 255) << 16)
                | ((int) Math.round(UiTheme.WIREFRAME.getGreen() * 255) << 8)
                | (int) Math.round(UiTheme.WIREFRAME.getBlue() * 255);
        depth = RenderEngine.renderScene(canvas.getGraphicsContext2D(), frames, (int) width, (int) height, wireframeRgb);
        if (editor != null && activeFrame != null) editor.draw(canvas.getGraphicsContext2D(), activeFrame);
    }

    double depthAt(double x, double y) {
        // Raster samples are at pixel centres. Interpolate depth at the actual pick position,
        // otherwise tilted surfaces can incorrectly hide their own vertices/edges.
        double sx = x - .5, sy = y - .5;
        int ix = (int) Math.floor(sx), iy = (int) Math.floor(sy);
        double tx = sx - ix, ty = sy - iy, result = 0;
        for (int dx = 0; dx <= 1; dx++)
            for (int dy = 0; dy <= 1; dy++) {
                double weight = (dx == 0 ? 1 - tx : tx) * (dy == 0 ? 1 - ty : ty);
                if (weight <= 1e-12) continue;
                int px = ix + dx, py = iy + dy;
                if (px < 0 || py < 0 || px >= depth.length || py >= depth[px].length
                        || !Double.isFinite(depth[px][py])) return Double.POSITIVE_INFINITY;
                result += weight * depth[px][py];
            }
        return result;
    }

    double aspectRatio() {
        return canvas.getWidth() > 0 && canvas.getHeight() > 0 ? canvas.getWidth() / canvas.getHeight() : 1;
    }

    void dispose() {
        timer.stop();
        canvas.widthProperty().unbind();
        canvas.heightProperty().unbind();
    }
}
