package com.cgvsu.ui;

import com.cgvsu.render_engine.RenderEngine;
import com.cgvsu.render_engine.ViewportFrame;
import com.cgvsu.scene.SceneWorkspace;
import javafx.animation.AnimationTimer;
import javafx.scene.canvas.Canvas;
import javafx.scene.layout.StackPane;

import java.util.function.Consumer;

/**
 * Owns the shared canvas and redraw lifecycle, not scene or tab state.
 */
final class SceneViewport {
    private final Canvas canvas;
    private final SceneWorkspace workspace;
    private final AnimationTimer timer;
    private GeometryEditor editor;
    private final Consumer<RuntimeException> onError;

    void setEditor(GeometryEditor editor) {
        this.editor = editor;
    }

    SceneViewport(Canvas canvas, StackPane viewport, SceneWorkspace workspace, Consumer<RuntimeException> onError) {
        this.canvas = canvas;
        this.workspace = workspace;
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
        var document = workspace.getActiveDocument();
        canvas.getGraphicsContext2D().clearRect(0, 0, width, height);
        var model = editor == null ? document.getModel() : editor.displayedModel();
        ViewportFrame frame = ViewportFrame.capture(document, model, width, height);
        if (model != null) {
            int wireframeRgb = ((int) Math.round(UiTheme.WIREFRAME.getRed() * 255) << 16)
                    | ((int) Math.round(UiTheme.WIREFRAME.getGreen() * 255) << 8)
                    | (int) Math.round(UiTheme.WIREFRAME.getBlue() * 255);
            RenderEngine.render(canvas.getGraphicsContext2D(), frame, wireframeRgb);
        }
        if (editor != null) editor.draw(canvas.getGraphicsContext2D(), frame);
    }

    float aspectRatio() {
        return canvas.getWidth() > 0 && canvas.getHeight() > 0 ? (float) (canvas.getWidth() / canvas.getHeight()) : 1;
    }

    void dispose() {
        timer.stop();
        canvas.widthProperty().unbind();
        canvas.heightProperty().unbind();
    }
}
