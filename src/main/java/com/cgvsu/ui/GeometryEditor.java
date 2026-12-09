package com.cgvsu.ui;

import com.cgvsu.editing.MeshPicker;
import com.cgvsu.editor.MeshEditState;
import com.cgvsu.model.Model;
import com.cgvsu.render_engine.ViewportFrame;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import com.cgvsu.ui.state.SceneUiState;
import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * Viewport tools and detached edit sessions, retained independently for each tab.
 */
final class GeometryEditor {
    private final SceneWorkspace workspace;
    private final StackPane viewport;
    private final Canvas canvas;
    private final Runnable changed;
    private final Map<SceneDocument, MeshEditState> edits = new HashMap<>();
    private final Button start = new Button("Edit Mode"), apply = new Button("Apply"), cancel = new Button("Cancel");
    private final Label status = new Label();
    private final ToggleGroup modes = new ToggleGroup();
    private final Map<MeshPicker.Mode, ToggleButton> modeButtons = new EnumMap<>(MeshPicker.Mode.class);
    private final EventHandler<MouseEvent> click = this::clicked;
    private final EventHandler<KeyEvent> key = this::keyPressed;
    private SceneUiState uiState;

    GeometryEditor(VBox toolbar, StackPane viewport, Canvas canvas, SceneWorkspace workspace, Runnable changed) {
        this.workspace = workspace;
        this.viewport = viewport;
        this.canvas = canvas;
        this.changed = changed;
        toolbar.setSpacing(4);
        toolbar.getStyleClass().add("geometry-toolbar");
        status.getStyleClass().add("geometry-status");
        start.getStyleClass().add("primary");
        apply.getStyleClass().add("primary");
        start.setId("editMode");
        apply.setId("applyGeometry");
        cancel.setId("cancelGeometry");
        status.setId("geometryStatus");
        FlowPane tools = new FlowPane(6, 4);
        tools.getChildren().add(start);
        for (var mode : MeshPicker.Mode.values()) {
            String title = switch (mode) {
                case VERTICES -> "Vertices";
                case EDGES -> "Edges";
                case FACES -> "Faces";
            };
            ToggleButton button = new ToggleButton(title);
            button.setId("select" + title);
            button.setToggleGroup(modes);
            button.setTooltip(new Tooltip(switch (mode) {
                case VERTICES -> "X removes selected vertices and all incident faces";
                case EDGES -> "X removes incident faces; edge endpoints remain (not dissolve)";
                case FACES -> "X removes selected faces; vertices remain";
            }));
            button.setOnAction(event -> {
                MeshEditState edit = active();
                if (edit == null || uiState == null || !uiState.canEditGeometry()) return;
                edit.setMode(mode);
                button.setSelected(true);
                changed.run();
                viewport.requestFocus();
            });
            modeButtons.put(mode, button);
            tools.getChildren().add(button);
        }
        tools.getChildren().addAll(apply, cancel);
        toolbar.getChildren().addAll(tools, status);
        status.setWrapText(true);
        start.setOnAction(event -> {
            SceneDocument document = workspace.getActiveDocument();
            if (uiState == null || !uiState.canBeginEditing()) return;
            edits.put(document, new MeshEditState(document));
            changed.run();
            viewport.requestFocus();
        });
        apply.setOnAction(event -> finish(true));
        cancel.setOnAction(event -> finish(false));
        viewport.addEventHandler(MouseEvent.MOUSE_CLICKED, click);
        viewport.addEventHandler(KeyEvent.KEY_PRESSED, key);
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
        if (edit == null) status.setText("Edit Mode: select geometry in the viewport");
        else status.setText("LMB select · Shift+LMB toggle · X delete · " + edit.selectionSize() + " selected · "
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
        viewport.removeEventHandler(MouseEvent.MOUSE_CLICKED, click);
        viewport.removeEventHandler(KeyEvent.KEY_PRESSED, key);
    }
}
