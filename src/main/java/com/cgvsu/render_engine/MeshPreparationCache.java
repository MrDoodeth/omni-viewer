package com.cgvsu.render_engine;

import com.cgvsu.model.Model;
import com.cgvsu.model.TriangulatedModel;

import java.util.WeakHashMap;

/**
 * UI-thread cache: a draft and its committed model have separate identities and revisions.
 */
public final class MeshPreparationCache {
    private final WeakHashMap<Model, Entry> entries = new WeakHashMap<>();

    public TriangulatedModel prepare(Model model) {
        Entry entry = entries.get(model);
        if (entry == null || entry.revision() != model.getRevision()) {
            entry = new Entry(model.getRevision(), new TriangulatedModel(model));
            entries.put(model, entry);
        }
        return entry.mesh();
    }

    private record Entry(long revision, TriangulatedModel mesh) {
    }
}
