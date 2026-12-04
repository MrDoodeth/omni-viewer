package com.cgvsu;

import com.cgvsu.render_engine.RenderEngine;
import com.cgvsu.render_engine.RenderStateTracker;
import com.cgvsu.model.Model;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.canvas.Canvas;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Owns the shared canvas and redraw lifecycle, not scene or tab state.
 */
final class SceneViewport {
    private final Canvas canvas;
    private final SceneWorkspace workspace;
    private final RenderStateTracker renderState = new RenderStateTracker();
    private final Timeline timeline;
    private GeometryEditor editor;
    private final Consumer<RuntimeException> onError;
    private final Runnable drawing;
    private final Map<SceneDocument, FailedModel> paused = new HashMap<>();

    private record FailedModel(Model model, long revision) {
    }

    void setEditor(GeometryEditor editor) {
        this.editor = editor;
    }

    void invalidate() {
        renderState.invalidate();
    }

    void retryPreview() {
        paused.remove(workspace.getActiveDocument());
        renderState.invalidate();
    }

    boolean isPaused() {
        Model model = workspace.getActiveDocument().getModel();
        FailedModel failed = paused.get(workspace.getActiveDocument());
        return failed != null && failed.model == model && failed.revision == (model == null ? -1 : model.getRevision());
    }

    SceneViewport(Canvas canvas, StackPane viewport, SceneWorkspace workspace, Consumer<RuntimeException> onError) {
        this(canvas, viewport, workspace, onError, null);
    }

    SceneViewport(Canvas canvas, StackPane viewport, SceneWorkspace workspace, Consumer<RuntimeException> onError, Runnable drawing) {
        this.canvas = canvas;
        this.workspace = workspace;
        this.onError = onError;
        this.drawing = drawing == null ? this::drawFrame : drawing;
        canvas.widthProperty().bind(viewport.widthProperty());
        canvas.heightProperty().bind(viewport.heightProperty());
        timeline = new Timeline(new KeyFrame(Duration.millis(15), event -> render()));
        timeline.setCycleCount(Animation.INDEFINITE);
        timeline.play();
    }

    void render() {
        paused.keySet().removeIf(document -> !workspace.contains(document));
        if (isPaused()) return;
        try {
            drawing.run();
        } catch (RuntimeException exception) {
            Model model = workspace.getActiveDocument().getModel();
            paused.put(workspace.getActiveDocument(), new FailedModel(model, model == null ? -1 : model.getRevision()));
            renderState.invalidate();
            onError.accept(exception);
        }
    }

    private void drawFrame() {
        double width = canvas.getWidth(), height = canvas.getHeight();
        if (width <= 0 || height <= 0) {
            renderState.invalidate();
            return;
        }
        var document = workspace.getActiveDocument();
        if (!renderState.needsRender(document, width, height)) return;
        canvas.getGraphicsContext2D().clearRect(0, 0, width, height);
        document.getCamera().setAspectRatio((float) (width / height));
        var model = editor == null ? document.getModel() : editor.displayedModel();
        if (model != null) {
            canvas.getGraphicsContext2D().setStroke(UiTheme.WIREFRAME);
            RenderEngine.render(canvas.getGraphicsContext2D(), document.getCamera(), model,
                    document.getTransform().toMatrix(), (int) width, (int) height);
        }
        if (editor != null) editor.draw(canvas.getGraphicsContext2D());
        renderState.markRendered(document, width, height);
    }

    float aspectRatio() {
        return canvas.getWidth() > 0 && canvas.getHeight() > 0 ? (float) (canvas.getWidth() / canvas.getHeight()) : 1;
    }

    void dispose() {
        timeline.stop();
        paused.clear();
        canvas.widthProperty().unbind();
        canvas.heightProperty().unbind();
    }
}
