package com.cgvsu.editor;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.model.Polygon;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MeshTopologyTest {
    private Model mesh() {
        return new Model(List.of(new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(1, 1, 0),
                new Vector3f(0, 1, 0), new Vector3f(2, 1, 0)),
                List.of(new Vector2f(0, 0)), List.of(new Vector3f(0, 0, 1)),
                List.of(new Polygon(List.of(0, 1, 2), List.of(0, 0, 0), List.of(0, 0, 0)),
                        new Polygon(List.of(0, 2, 3)), new Polygon(List.of(2, 3, 4))));
    }

    @Test
    void vertexDeletionRemovesIncidentFacesAndRemapsOtherIndicesAndKeepsAttributes() {
        Model model = mesh();
        MeshTopology.delete(model, Set.of(3, 4), Set.of(), Set.of());
        assertEquals(3, model.getVertexCount());
        assertEquals(1, model.getPolygonCount());
        assertEquals(List.of(0, 1, 2), model.getPolygon(0).getVertexIndices());
        assertEquals(List.of(0, 0, 0), model.getPolygon(0).getTextureVertexIndices());
        assertEquals(List.of(0, 0, 0), model.getPolygon(0).getNormalIndices());
        model = mesh();
        MeshTopology.delete(model, Set.of(0, 1), Set.of(), Set.of());
        assertEquals(List.of(0, 1, 2), model.getPolygon(0).getVertexIndices());
        assertEquals(1, model.getPolygonCount());
    }

    @Test
    void sharedEdgeDeletionRemovesBothIncidentFacesButNotVertices() {
        Model model = mesh();
        MeshTopology.delete(model, Set.of(), Set.of(new MeshTopology.Edge(2, 0)), Set.of());
        assertEquals(5, model.getVertexCount());
        assertEquals(1, model.getPolygonCount());
        assertEquals(List.of(2, 3, 4), model.getPolygon(0).getVertexIndices());
    }

    @Test
    void faceDeletionPreservesAllVertexAndAttributeLists() {
        Model model = mesh();
        MeshTopology.delete(model, Set.of(), Set.of(), Set.of(0, 2));
        assertEquals(5, model.getVertexCount());
        assertEquals(1, model.getTextureVertexCount());
        assertEquals(1, model.getNormalCount());
        assertEquals(List.of(0, 2, 3), model.getPolygon(0).getVertexIndices());
    }

    @Test
    void supportsEmptyResultsAndRejectsBadSelectionTransactionally() {
        Model model = mesh();
        long revision = model.getRevision();
        assertThrows(IndexOutOfBoundsException.class, () -> MeshTopology.delete(model, Set.of(7), Set.of(), Set.of()));
        assertThrows(IllegalArgumentException.class, () -> MeshTopology.delete(model, Set.of(), Set.of(new MeshTopology.Edge(1, 4)), Set.of()));
        assertEquals(revision, model.getRevision());
        MeshTopology.delete(model, Set.of(), Set.of(), Set.of());
        assertEquals(revision, model.getRevision());
        MeshTopology.delete(model, Set.of(0, 1, 2, 3, 4), Set.of(), Set.of());
        assertEquals(0, model.getVertexCount());
        assertEquals(0, model.getPolygonCount());
    }

    @Test
    void edgesAreUndirectedUniqueAndIncludeClosingEdge() {
        assertEquals(new MeshTopology.Edge(0, 2), new MeshTopology.Edge(2, 0));
        assertEquals(3, MeshTopology.edges(new Polygon(List.of(0, 1, 2))).size());
        assertEquals(7, MeshTopology.edges(mesh()).size());
    }
}
