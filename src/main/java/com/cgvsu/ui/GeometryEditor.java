package com.cgvsu.ui;

import com.cgvsu.editor.MeshEditState;
import com.cgvsu.editor.MeshPicker;
import com.cgvsu.model.Model;
import com.cgvsu.render_engine.ViewportFrame;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import com.cgvsu.ui.state.SceneUiState;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.geometry.Point2D;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;

import java.util.HashMap;
import java.util.Map;

/**
 * Viewport tools and detached edit sessions, retained independently for each tab.
 */
public final class GeometryEditor {
    @FXML
    private Button start;
    @FXML
    private Button apply;
    @FXML
    private Button cancel;
    @FXML
    private Label status;
    @FXML
    private ToggleButton vertices;
    @FXML
    private ToggleButton edges;
    @FXML
    private ToggleButton faces;
    private SceneWorkspace workspace;
    private StackPane viewport;
    private Canvas canvas;
    private Runnable changed;
    private final Map<SceneDocument, MeshEditState> edits = new HashMap<>();
    private Map<MeshPicker.Mode, ToggleButton> modeButtons;
    private final EventHandler<MouseEvent> click = this::clicked;
    private final EventHandler<KeyEvent> key = this::keyPressed;
    private SceneUiState uiState;

    @FXML
    private void initialize() {
        modeButtons = Map.of(MeshPicker.Mode.VERTICES, vertices, MeshPicker.Mode.EDGES, edges,
                MeshPicker.Mode.FACES, faces);
    }

    void attach(StackPane viewport, Canvas canvas, SceneWorkspace workspace, Runnable changed) {
        this.workspace = workspace;
        this.viewport = viewport;
        this.canvas = canvas;
        this.changed = changed;
        viewport.addEventHandler(MouseEvent.MOUSE_CLICKED, click);
        viewport.addEventHandler(KeyEvent.KEY_PRESSED, key);
    }

    @FXML
    private void onBeginEditing() {
        if (uiState == null || !uiState.canBeginEditing()) return;
        SceneDocument document = workspace.getActiveDocument();
        edits.put(document, new MeshEditState(document));
        changed.run();
        viewport.requestFocus();
    }

    @FXML
    private void onSelectVertices() {
        selectMode(MeshPicker.Mode.VERTICES);
    }

    @FXML
    private void onSelectEdges() {
        selectMode(MeshPicker.Mode.EDGES);
    }

    @FXML
    private void onSelectFaces() {
        selectMode(MeshPicker.Mode.FACES);
    }

    private void selectMode(MeshPicker.Mode mode) {
        MeshEditState edit = active();
        if (edit == null || uiState == null || !uiState.canEditGeometry()) return;
        edit.setMode(mode);
        modeButtons.get(mode).setSelected(true);
        changed.run();
        viewport.requestFocus();
    }

    @FXML
    private void onApply() {
        finish(true);
    }

    @FXML
    private void onCancel() {
        finish(false);
    }

    private MeshEditState active() {
        return edits.get(workspace.getActiveDocument());
    }

    Model displayedModel() {
        MeshEditState edit = active();
        return edit == null ? workspace.getActiveDocument().getModel() : edit.model();
    }

    boolean hasEdits() {
        return !edits.isEmpty();
    }

    void refresh(SceneUiState uiState) {
        this.uiState = uiState;
        MeshEditState edit = active();
        start.setDisable(!uiState.canBeginEditing());
        for (var entry : modeButtons.entrySet()) {
            entry.getValue().setDisable(!uiState.canEditGeometry() || edit == null);
            entry.getValue().setSelected(edit != null && edit.mode() == entry.getKey());
        }
        apply.setDisable(!uiState.canEditGeometry() || edit == null);
        cancel.setDisable(!uiState.canEditGeometry() || edit == null);
        if (edit == null) status.setText("");
        else status.setText(edit.selectionSize() + " selected · "
                + edit.model().getVertexCount() + " vertices / " + edit.model().getPolygonCount() + " faces");
    }

    private void finish(boolean commit) {
        MeshEditState edit = active();
        if (edit == null || uiState == null || !uiState.canEditGeometry()) return;
        if (commit) edit.apply();
        else edit.close();
        edits.remove(workspace.getActiveDocument());
        changed.run();
        viewport.requestFocus();
    }

    private MeshPicker.Frame frame(MeshEditState edit) {
        var document = workspace.getActiveDocument();
        ViewportFrame viewportFrame = ViewportFrame.capture(document, edit.model(), canvas.getWidth(), canvas.getHeight());
        return edit.frame(viewportFrame.modelViewProjection(), viewportFrame.width(), viewportFrame.height());
    }

    private void clicked(MouseEvent event) {
        MeshEditState edit = active();
        if (edit == null || uiState == null || !uiState.canEditGeometry()
                || event.getButton() != MouseButton.PRIMARY || !event.isStillSincePress()
                || event.isControlDown() || event.isAltDown() || event.isMetaDown()) return;
        Point2D point = canvas.sceneToLocal(event.getSceneX(), event.getSceneY());
        var hit = frame(edit).pick(edit.mode(), point.getX(), point.getY());
        edit.select(hit, event.isShiftDown());
        changed.run();
        viewport.requestFocus();
        event.consume();
    }

    private void keyPressed(KeyEvent event) {
        MeshEditState edit = active();
        if (edit == null || uiState == null || !uiState.canEditGeometry()
                || !viewport.isFocused() || event.getCode() != KeyCode.X
                || event.isControlDown() || event.isAltDown() || event.isMetaDown() || event.isShiftDown()) return;
        event.consume();
        if (!edit.deleteSelection()) return;
        changed.run();
    }

    void draw(GraphicsContext graphics, ViewportFrame viewportFrame) {
        MeshEditState edit = active();
        if (edit == null) return;
        var picker = edit.picker();
        var frame = edit.frame(viewportFrame.modelViewProjection(), viewportFrame.width(), viewportFrame.height());
        var selectedHits = edit.selected();
        graphics.save();
        try {
            graphics.setFill(UiTheme.FACE_SELECTION);
            graphics.setFillRule(javafx.scene.shape.FillRule.EVEN_ODD);
            for (var hit : selectedHits) {
                if (hit.mode() != MeshPicker.Mode.FACES) continue;
                var points = frame.face(hit.index());
                if (points.isEmpty()) continue;
                graphics.fillPolygon(points.stream().mapToDouble(MeshPicker.Screen::x).toArray(),
                        points.stream().mapToDouble(MeshPicker.Screen::y).toArray(), points.size());
            }
            graphics.setStroke(UiTheme.SELECTION);
            graphics.setLineWidth(3);
            for (var edge : picker.edges()) {
                if (!selectedHits.contains(MeshPicker.Hit.edge(edge))) continue;
                var a = frame.vertex(edge.a());
                var b = frame.vertex(edge.b());
                if (a != null && b != null) graphics.strokeLine(a.x(), a.y(), b.x(), b.y());
            }
            if (edit.mode() == MeshPicker.Mode.VERTICES) {
                for (int i = 0; i < picker.vertexCount(); i++) {
                    var point = frame.vertex(i);
                    if (!frame.visibleVertex(i)) continue;
                    boolean selected = selectedHits.contains(MeshPicker.Hit.vertex(i));
                    graphics.setFill(selected ? UiTheme.SELECTION : UiTheme.VERTEX);
                    double radius = selected ? 4 : 2.5;
                    graphics.fillOval(point.x() - radius, point.y() - radius, radius * 2, radius * 2);
                }
            }
        } finally {
            graphics.restore();
        }
    }

    void discardAll() {
        for (MeshEditState edit : edits.values()) edit.close();
        edits.clear();
    }

    void dispose() {
        discardAll();
        if (viewport == null) return;
        viewport.removeEventHandler(MouseEvent.MOUSE_CLICKED, click);
        viewport.removeEventHandler(KeyEvent.KEY_PRESSED, key);
    }
}
