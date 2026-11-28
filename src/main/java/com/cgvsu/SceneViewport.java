package com.cgvsu;

import com.cgvsu.render_engine.RenderEngine;
import com.cgvsu.render_engine.RenderStateTracker;
import com.cgvsu.scene.SceneWorkspace;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.canvas.Canvas;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/** Owns the shared canvas and redraw lifecycle, not scene or tab state. */
final class SceneViewport {
    private final Canvas canvas;
    private final SceneWorkspace workspace;
    private final RenderStateTracker renderState = new RenderStateTracker();
    private final Timeline timeline;

    SceneViewport(Canvas canvas, StackPane viewport, SceneWorkspace workspace) {
        this.canvas = canvas;
        this.workspace = workspace;
        canvas.widthProperty().bind(viewport.widthProperty());
        canvas.heightProperty().bind(viewport.heightProperty());
        timeline = new Timeline(new KeyFrame(Duration.millis(15), event -> render()));
        timeline.setCycleCount(Animation.INDEFINITE);
        timeline.play();
    }

    void render() {
        double width = canvas.getWidth(), height = canvas.getHeight();
        if (width <= 0 || height <= 0) {
            renderState.invalidate();
            return;
        }
        var document = workspace.getActiveDocument();
        if (!renderState.needsRender(document, width, height)) return;
        canvas.getGraphicsContext2D().clearRect(0, 0, width, height);
        document.getCamera().setAspectRatio((float) (width / height));
        if (document.getModel() != null) {
            RenderEngine.render(canvas.getGraphicsContext2D(), document.getCamera(), document.getModel(),
                    document.getTransform().toMatrix(), (int) width, (int) height);
        }
        renderState.markRendered(document, width, height);
    }

    float aspectRatio() {
        return canvas.getWidth() > 0 && canvas.getHeight() > 0 ? (float) (canvas.getWidth() / canvas.getHeight()) : 1;
    }

    void dispose() {
        timeline.stop();
        canvas.widthProperty().unbind();
        canvas.heightProperty().unbind();
    }
}
