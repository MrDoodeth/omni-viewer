package com.cgvsu.editor;

import com.cgvsu.editing.MeshPicker;
import com.cgvsu.editing.MeshTopology;
import com.cgvsu.model.Model;
import com.cgvsu.scene.SceneDocument;

import javax.vecmath.Matrix4f;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Editing draft, selection and cached picking geometry for one scene.
 */
public final class MeshEditState implements AutoCloseable {
    private final SceneDocument.EditSession session;
    private final Set<MeshPicker.Hit> selected = new LinkedHashSet<>();
    private MeshPicker.Mode mode = MeshPicker.Mode.VERTICES;
    private boolean xray;
    private boolean dirty;
    private long pickerRevision = -1;
    private MeshPicker picker;

    public MeshEditState(SceneDocument document) {
        session = document.beginEditing();
    }

    public Model model() {
        return session.getDraft();
    }

    public MeshPicker.Mode mode() {
        return mode;
    }

    public void setMode(MeshPicker.Mode mode) {
        this.mode = java.util.Objects.requireNonNull(mode);
        selected.clear();
    }

    public boolean xray() {
        return xray;
    }

    public void setXray(boolean xray) {
        this.xray = xray;
    }

    public Set<MeshPicker.Hit> selected() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(selected));
    }

    public void select(MeshPicker.Hit hit, boolean additive) {
        if (!additive) selected.clear();
        if (hit != null && !selected.add(hit)) selected.remove(hit);
    }

    public boolean deleteSelection() {
        if (selected.isEmpty()) return false;
        Set<Integer> vertices = new LinkedHashSet<>(), faces = new LinkedHashSet<>();
        Set<MeshTopology.Edge> edges = new LinkedHashSet<>();
        for (MeshPicker.Hit hit : selected) {
            switch (hit.mode()) {
                case VERTICES -> vertices.add(hit.index());
                case EDGES -> edges.add(hit.edge());
                case FACES -> faces.add(hit.index());
            }
        }
        MeshTopology.delete(model(), vertices, edges, faces);
        dirty = true;
        selected.clear();
        return true;
    }

    public MeshPicker picker() {
        long revision = model().getRevision();
        if (picker == null || pickerRevision != revision) {
            picker = new MeshPicker(model());
            pickerRevision = revision;
        }
        return picker;
    }

    public MeshPicker.Frame frame(Matrix4f mvp, double width, double height) {
        return picker().frame(mvp, width, height);
    }

    public int selectionSize() {
        return selected.size();
    }

    public void apply() {
        if (dirty) session.commit();
        else session.close();
    }

    @Override
    public void close() {
        session.close();
    }
}
