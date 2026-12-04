package com.cgvsu;

import com.cgvsu.editing.MeshPicker;
import com.cgvsu.editing.MeshTopology;
import com.cgvsu.model.Model;
import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;

import javax.vecmath.Matrix4f;
import java.util.*;

/**
 * Viewport tools and detached edit sessions, retained independently for each tab.
 */
final class GeometryEditor {
    private static final class Edit {
        final SceneDocument.EditSession session;
        final Set<MeshPicker.Hit> selected = new LinkedHashSet<>();
        MeshPicker.Mode mode = MeshPicker.Mode.VERTICES;
        boolean xray, dirty;
        long pickerRevision = -1;
        MeshPicker picker;

        Edit(SceneDocument document) {
            session = document.beginEditing();
        }

        Model model() {
            return session.getDraft();
        }

        MeshPicker picker() {
            if (picker == null || pickerRevision != model().getRevision()) {
                picker = new MeshPicker(model());
                pickerRevision = model().getRevision();
            }
            return picker;
        }
    }

    private final SceneWorkspace workspace;
    private final StackPane viewport;
    private final Canvas canvas;
    private final Runnable changed;
    private final Map<SceneDocument, Edit> edits = new HashMap<>();
    private final Button start = new Button("Edit Mode"), apply = new Button("Apply"), cancel = new Button("Cancel");
    private final CheckBox xray = new CheckBox("X-Ray");
    private final Label status = new Label();
    private final ToggleGroup modes = new ToggleGroup();
    private final Map<MeshPicker.Mode, ToggleButton> modeButtons = new EnumMap<>(MeshPicker.Mode.class);
    private final EventHandler<MouseEvent> click = this::clicked;
    private final EventHandler<KeyEvent> key = this::keyPressed;
    private boolean locked;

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
        xray.setId("geometryXRay");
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
                Edit edit = active();
                if (edit == null) return;
                edit.mode = mode;
                edit.selected.clear();
                button.setSelected(true);
                changed.run();
                viewport.requestFocus();
            });
            modeButtons.put(mode, button);
            tools.getChildren().add(button);
        }
        tools.getChildren().addAll(xray, apply, cancel);
        toolbar.getChildren().addAll(tools, status);
        status.setWrapText(true);
        start.setOnAction(event -> {
            SceneDocument document = workspace.getActiveDocument();
            if (locked || document.isBusy() || document.isEditing() || document.getModel() == null) return;
            edits.put(document, new Edit(document));
            changed.run();
            viewport.requestFocus();
        });
        apply.setOnAction(event -> finish(true));
        cancel.setOnAction(event -> finish(false));
        xray.setOnAction(event -> {
            Edit edit = active();
            if (edit != null) {
                edit.xray = xray.isSelected();
                changed.run();
                viewport.requestFocus();
            }
        });
        xray.setTooltip(new Tooltip("Allow picking hidden vertices and edges. Faces always choose the nearest surface."));
        viewport.addEventHandler(MouseEvent.MOUSE_CLICKED, click);
        viewport.addEventHandler(KeyEvent.KEY_PRESSED, key);
    }

    private Edit active() {
        return edits.get(workspace.getActiveDocument());
    }

    Model displayedModel() {
        Edit edit = active();
        return edit == null ? workspace.getActiveDocument().getModel() : edit.model();
    }

    boolean hasEdits() {
        return !edits.isEmpty();
    }

    void refresh(boolean locked) {
        this.locked = locked;
        var document = workspace.getActiveDocument();
        Edit edit = active();
        start.setDisable(locked || document.isBusy() || document.isEditing() || document.getModel() == null);
        for (var entry : modeButtons.entrySet()) {
            entry.getValue().setDisable(locked || edit == null);
            entry.getValue().setSelected(edit != null && edit.mode == entry.getKey());
        }
        xray.setDisable(locked || edit == null);
        xray.setSelected(edit != null && edit.xray);
        apply.setDisable(locked || edit == null);
        cancel.setDisable(locked || edit == null);
        if (edit == null) status.setText("Edit Mode: select geometry in the viewport");
        else status.setText("LMB select · Shift+LMB toggle · X delete · " + edit.selected.size() + " selected · "
                + edit.model().getVertexCount() + " vertices / " + edit.model().getPolygonCount() + " faces");
    }

    private void finish(boolean commit) {
        Edit edit = active();
        if (edit == null || locked) return;
        if (commit && edit.dirty) edit.session.commit();
        else edit.session.close();
        edits.remove(workspace.getActiveDocument());
        changed.run();
        viewport.requestFocus();
    }

    private MeshPicker.Frame frame(Edit edit) {
        var document = workspace.getActiveDocument();
        if (canvas.getHeight() > 0 && canvas.getWidth() > 0)
            document.getCamera().setAspectRatio((float) (canvas.getWidth() / canvas.getHeight()));
        Matrix4f mvp = document.getCamera().getProjectionMatrix();
        mvp.mul(document.getCamera().getViewMatrix());
        mvp.mul(document.getTransform().toMatrix());
        return edit.picker().frame(mvp, canvas.getWidth(), canvas.getHeight());
    }

    private void clicked(MouseEvent event) {
        Edit edit = active();
        if (edit == null || locked || event.getButton() != MouseButton.PRIMARY || !event.isStillSincePress()
                || event.isControlDown() || event.isAltDown() || event.isMetaDown()) return;
        Point2D point = canvas.sceneToLocal(event.getSceneX(), event.getSceneY());
        var hit = frame(edit).pick(edit.mode, point.getX(), point.getY(), edit.xray);
        if (!event.isShiftDown()) edit.selected.clear();
        if (hit != null && !edit.selected.add(hit)) edit.selected.remove(hit);
        changed.run();
        viewport.requestFocus();
        event.consume();
    }

    private void keyPressed(KeyEvent event) {
        Edit edit = active();
        if (edit == null || locked || !viewport.isFocused() || event.getCode() != KeyCode.X
                || event.isControlDown() || event.isAltDown() || event.isMetaDown() || event.isShiftDown()) return;
        event.consume();
        if (edit.selected.isEmpty()) return;
        Set<Integer> vertices = new HashSet<>(), faces = new HashSet<>();
        Set<MeshTopology.Edge> edges = new HashSet<>();
        for (var hit : edit.selected) {
            switch (hit.mode()) {
                case VERTICES -> vertices.add(hit.index());
                case EDGES -> edges.add(hit.edge());
                case FACES -> faces.add(hit.index());
            }
        }
        MeshTopology.delete(edit.model(), vertices, edges, faces);
        edit.dirty = true;
        edit.selected.clear();
        changed.run();
    }

    void draw(GraphicsContext graphics) {
        Edit edit = active();
        if (edit == null) return;
        var frame = frame(edit);
        graphics.save();
        try {
            graphics.setFill(UiTheme.FACE_SELECTION);
            for (var triangle : edit.picker().triangles()) {
                if (!edit.selected.contains(MeshPicker.Hit.face(triangle.face()))) continue;
                var a = frame.vertex(triangle.a());
                var b = frame.vertex(triangle.b());
                var c = frame.vertex(triangle.c());
                if (!frame.inDepth(a) || !frame.inDepth(b) || !frame.inDepth(c)) continue;
                graphics.fillPolygon(new double[]{a.x(), b.x(), c.x()}, new double[]{a.y(), b.y(), c.y()}, 3);
            }
            graphics.setStroke(UiTheme.SELECTION);
            graphics.setLineWidth(3);
            for (var edge : edit.picker().edges()) {
                if (!edit.selected.contains(MeshPicker.Hit.edge(edge))) continue;
                var a = frame.vertex(edge.a());
                var b = frame.vertex(edge.b());
                if (a != null && b != null) graphics.strokeLine(a.x(), a.y(), b.x(), b.y());
            }
            if (edit.mode == MeshPicker.Mode.VERTICES) {
                for (int i = 0; i < edit.picker().vertexCount(); i++) {
                    var point = frame.vertex(i);
                    if (!frame.inDepth(point) || (!edit.xray && !frame.visibleVertex(i))) continue;
                    boolean selected = edit.selected.contains(MeshPicker.Hit.vertex(i));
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
        for (Edit edit : edits.values()) edit.session.close();
        edits.clear();
    }

    void dispose() {
        discardAll();
        viewport.removeEventHandler(MouseEvent.MOUSE_CLICKED, click);
        viewport.removeEventHandler(KeyEvent.KEY_PRESSED, key);
    }
}
