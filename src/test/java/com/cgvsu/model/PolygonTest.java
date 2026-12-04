package com.cgvsu.model;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PolygonTest {
    @Test
    void ownsInputListsAndReturnsUnmodifiableIndices() {
        var vertices = new ArrayList<>(List.of(0, 1, 2));
        var textures = new ArrayList<>(List.of(2, 1, 0));
        var normals = new ArrayList<>(List.of(0, 0, 0));
        Polygon polygon = new Polygon(vertices, textures, normals);
        vertices.clear();
        textures.set(0, 99);
        normals.clear();
        assertEquals(List.of(0, 1, 2), polygon.getVertexIndices());
        assertEquals(List.of(2, 1, 0), polygon.getTextureVertexIndices());
        assertEquals(List.of(0, 0, 0), polygon.getNormalIndices());
        assertThrows(UnsupportedOperationException.class, () -> polygon.getVertexIndices().set(0, 42));
        assertThrows(UnsupportedOperationException.class, () -> polygon.getTextureVertexIndices().clear());
        assertThrows(UnsupportedOperationException.class, () -> polygon.getNormalIndices().add(1));
    }

    @Test
    void rejectsIncompleteNegativeAndNullIndices() {
        assertThrows(IllegalArgumentException.class, () -> new Polygon(List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Polygon(List.of(0, 1)));
        assertThrows(IllegalArgumentException.class, () -> new Polygon(List.of(0, -1, 2)));
        assertThrows(IllegalArgumentException.class, () -> new Polygon(Arrays.asList(0, null, 2)));
        assertThrows(IllegalArgumentException.class, () -> new Polygon(null));
        assertThrows(IllegalArgumentException.class, () -> new Polygon(List.of(0, 1, 2), null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Polygon(List.of(0, 1, 2), List.of(), null));
        assertThrows(IllegalArgumentException.class, () -> new Polygon(List.of(0, 1, 2), List.of(0, 1), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Polygon(List.of(0, 1, 2), List.of(), List.of(0, 0)));
        assertThrows(IllegalArgumentException.class, () -> new Polygon(List.of(0, 1, 2), List.of(-1, 1, 2), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Polygon(List.of(0, 1, 2), List.of(), Arrays.asList(0, null, 0)));
    }

    @Test
    void failedSetterLeavesAllAttributesIntact() {
        Polygon polygon = new Polygon(List.of(0, 1, 2), List.of(2, 1, 0), List.of(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> polygon.setVertexIndices(List.of(0, 1, 2, 3)));
        assertThrows(IllegalArgumentException.class, () -> polygon.setTextureVertexIndices(List.of(1)));
        assertThrows(IllegalArgumentException.class, () -> polygon.setNormalIndices(null));
        assertThrows(IllegalArgumentException.class,
                () -> polygon.setIndices(List.of(0, 1, 2, 3), List.of(), List.of(0)));
        assertEquals(List.of(0, 1, 2), polygon.getVertexIndices());
        assertEquals(List.of(2, 1, 0), polygon.getTextureVertexIndices());
        assertEquals(List.of(0, 0, 0), polygon.getNormalIndices());
    }

    @Test
    void replacesAllAttributesAtomicallyWhenVertexCountChanges() {
        Polygon polygon = new Polygon(List.of(0, 1, 2), List.of(0, 1, 2), List.of(0, 0, 0));
        polygon.setIndices(List.of(0, 1, 2, 3), List.of(0, 1, 2, 3), List.of(0, 0, 0, 0));
        assertEquals(4, polygon.getVertexIndices().size());
        polygon.setTextureVertexIndices(List.of());
        polygon.setNormalIndices(List.of());
        polygon.setVertexIndices(List.of(2, 1, 0));
        assertEquals(List.of(2, 1, 0), polygon.getVertexIndices());
    }

    @Test
    void settersCopyMutableInputAndCopiesAreIndependent() {
        Polygon polygon = new Polygon(List.of(0, 1, 2));
        var indices = new ArrayList<>(List.of(3, 2, 1));
        polygon.setVertexIndices(indices);
        indices.clear();
        Polygon copy = polygon.copy();
        copy.setVertexIndices(List.of(9, 8, 7));
        assertEquals(List.of(3, 2, 1), polygon.getVertexIndices());
        assertEquals(List.of(9, 8, 7), copy.getVertexIndices());
    }
}
