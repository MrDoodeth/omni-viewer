package com.cgvsu.scene;

import java.util.ArrayList;
import java.util.List;

/**
 * Owns open scene documents and selection, independent of the tab widget.
 */
public final class SceneWorkspace {
    private final List<SceneDocument> documents = new ArrayList<>();
    private SceneDocument activeDocument;
    private int nextNumber = 1;

    public SceneWorkspace() {
        createScene();
    }

    public List<SceneDocument> getDocuments() {
        return List.copyOf(documents);
    }

    public SceneDocument getActiveDocument() {
        return activeDocument;
    }

    public boolean contains(SceneDocument document) {
        return documents.contains(document);
    }

    public SceneDocument createScene() {
        SceneDocument document = new SceneDocument("Scene " + nextNumber++);
        documents.add(document);
        activeDocument = document;
        return document;
    }

    public void select(SceneDocument document) {
        if (!contains(document)) throw new IllegalArgumentException("Scene does not belong to this workspace.");
        activeDocument = document;
    }

    /**
     * The final scene and scenes with open edit sessions cannot be closed.
     */
    public void close(SceneDocument document) {
        int index = documents.indexOf(document);
        if (index < 0) throw new IllegalArgumentException("Scene does not belong to this workspace.");
        if (document.isEditing())
            throw new IllegalStateException("Finish editing before closing the scene.");
        if (documents.size() == 1) throw new IllegalStateException("The last scene cannot be closed.");
        documents.remove(index);
        if (activeDocument == document) {
            activeDocument = documents.get(Math.min(index, documents.size() - 1));
        }
    }
}
