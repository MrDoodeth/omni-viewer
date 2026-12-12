package com.cgvsu.model;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ModelTest {
    private static List<Vector3f> vertices() {
        return List.of(new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0));
    }

    private static Model triangle() {
        return new Model(vertices(), List.of(new Vector2f(0, 0)), List.of(new Vector3f(0, 0, 1)),
                List.of(new Polygon(List.of(0, 1, 2), List.of(0, 0, 0), List.of(0, 0, 0))));
    }

    @Test
    void defaultModelIsValidEmptyGeometry() {
        Model model = new Model();
        assertEquals(0, model.getVertexCount());
        assertEquals(0, model.getTextureVertexCount());
        assertEquals(0, model.getNormalCount());
        assertEquals(0, model.getPolygonCount());
        assertEquals(0, model.getRevision());
    }

    @Test
    void constructorDoesNotRetainCallerOwnedGeometry() {
        var vertices = new ArrayList<>(vertices());
        var textures = new ArrayList<>(List.of(new Vector2f(0, 0)));
        var normals = new ArrayList<>(List.of(new Vector3f(0, 0, 1)));
        Polygon polygon = new Polygon(List.of(0, 1, 2), List.of(0, 0, 0), List.of(0, 0, 0));
        var polygons = new ArrayList<>(List.of(polygon));
        Model model = new Model(vertices, textures, normals, polygons);
        vertices.set(0, new Vector3f(Double.NaN, 0, 0));
        vertices.clear();
        textures.set(0, new Vector2f(99, 0));
        normals.set(0, new Vector3f(0, 0, 99));
        polygon.setVertexIndices(List.of(9, 8, 7));
        polygons.clear();
        assertEquals(3, model.getVertexCount());
        assertEquals(0, model.getVertex(0).x);
        assertEquals(0, model.getTextureVertex(0).x);
        assertEquals(1, model.getNormal(0).z);
        assertEquals(List.of(0, 1, 2), model.getPolygon(0).getVertexIndices());
    }

    @Test
    void gettersCannotModifyStoredCollectionsOrNestedData() {
        Model model = triangle();
        long revision = model.getRevision();
        assertThrows(UnsupportedOperationException.class, () -> model.getVertices().clear());
        assertThrows(UnsupportedOperationException.class, () -> model.getTextureVertices().clear());
        assertThrows(UnsupportedOperationException.class, () -> model.getNormals().clear());
        assertThrows(UnsupportedOperationException.class, () -> model.getPolygons().clear());
        assertThrows(UnsupportedOperationException.class,
                () -> model.getVertices().set(0, new Vector3f(99, 0, 0)));
        assertThrows(UnsupportedOperationException.class,
                () -> model.getTextureVertices().set(0, new Vector2f(99, 0)));
        assertThrows(UnsupportedOperationException.class,
                () -> model.getNormals().set(0, new Vector3f(0, 0, 99)));
        // Vector operations return new values rather than changing the model's coordinates.
        assertEquals(new Vector3f(0, 99, 0), model.getVertex(0).add(new Vector3f(0, 99, 0)));
        assertEquals(new Vector2f(0, 99), model.getTextureVertex(0).add(new Vector2f(0, 99)));
        assertEquals(new Vector3f(99, 0, 1), model.getNormal(0).add(new Vector3f(99, 0, 0)));
        model.getPolygons().getFirst().setVertexIndices(List.of(9, 8, 7));
        model.getPolygon(0).setNormalIndices(List.of());
        assertEquals(0, model.getVertex(0).x);
        assertEquals(0, model.getVertex(0).y);
        assertEquals(0, model.getTextureVertex(0).x);
        assertEquals(0, model.getTextureVertex(0).y);
        assertEquals(1, model.getNormal(0).z);
        assertEquals(0, model.getNormal(0).x);
        assertEquals(List.of(0, 1, 2), model.getPolygon(0).getVertexIndices());
        assertEquals(List.of(0, 0, 0), model.getPolygon(0).getNormalIndices());
        assertEquals(revision, model.getRevision());
    }

    @Test
    void bulkReplacementIsTransactionalIncludingRevision() {
        Model model = triangle();
        long revision = model.getRevision();
        assertThrows(IllegalArgumentException.class, () -> model.setGeometry(
                List.of(new Vector3f(99, 99, 99)), List.of(), List.of(), List.of(new Polygon(List.of(0, 1, 2)))));
        assertEquals(3, model.getVertexCount());
        assertEquals(1, model.getTextureVertexCount());
        assertEquals(1, model.getNormalCount());
        assertEquals(1, model.getPolygonCount());
        assertEquals(0, model.getVertex(0).x);
        assertEquals(revision, model.getRevision());
        // Deletion/reindexing is expressed as one complete replacement, not partial invalid setters.
        model.setGeometry(List.of(new Vector3f(2, 2, 2)), List.of(), List.of(), List.of());
        assertEquals(1, model.getVertexCount());
        assertEquals(0, model.getPolygonCount());
        assertEquals(0, model.getTextureVertexCount());
        assertEquals(0, model.getNormalCount());
        assertEquals(revision + 1, model.getRevision());
    }

    @Test
    void settersRejectRemovingReferencedDataWithoutChangingAnything() {
        Model model = triangle();
        long revision = model.getRevision();
        assertThrows(IllegalArgumentException.class, () -> model.setVertices(List.of()));
        assertThrows(IllegalArgumentException.class, () -> model.setTextureVertices(List.of()));
        assertThrows(IllegalArgumentException.class, () -> model.setNormals(List.of()));
        assertThrows(IllegalArgumentException.class, () -> model.setPolygons(List.of(new Polygon(List.of(0, 1, 3)))));
        assertEquals(3, model.getVertexCount());
        assertEquals(1, model.getTextureVertexCount());
        assertEquals(1, model.getNormalCount());
        assertEquals(1, model.getPolygonCount());
        assertEquals(revision, model.getRevision());
    }

    @Test
    void allIndexKindsAreValidatedWhenAddingOrReplacingPolygons() {
        Model model = triangle();
        long revision = model.getRevision();
        for (Polygon invalid : List.of(
                new Polygon(List.of(0, 1, 3)),
                new Polygon(List.of(0, 1, 2), List.of(0, 0, 1), List.of()),
                new Polygon(List.of(0, 1, 2), List.of(), List.of(0, 0, 1)))) {
            assertThrows(IllegalArgumentException.class, () -> model.addPolygon(invalid));
            assertThrows(IllegalArgumentException.class, () -> model.setPolygon(0, invalid));
        }
        assertThrows(IllegalArgumentException.class, () -> model.addPolygon(null));
        assertThrows(IllegalArgumentException.class, () -> model.setPolygon(0, null));
        assertEquals(1, model.getPolygonCount());
        assertEquals(revision, model.getRevision());
    }

    @Test
    void rejectsNullCollectionsAndElements() {
        Model model = triangle();
        long revision = model.getRevision();
        assertThrows(IllegalArgumentException.class, () -> model.setVertices(null));
        assertThrows(IllegalArgumentException.class, () -> model.setTextureVertices(null));
        assertThrows(IllegalArgumentException.class, () -> model.setNormals(null));
        assertThrows(IllegalArgumentException.class, () -> model.setPolygons(null));
        assertThrows(IllegalArgumentException.class, () -> model.setVertices(Arrays.asList((Vector3f) null)));
        assertThrows(IllegalArgumentException.class, () -> model.setTextureVertices(Arrays.asList((Vector2f) null)));
        assertThrows(IllegalArgumentException.class, () -> model.setNormals(Arrays.asList((Vector3f) null)));
        assertThrows(IllegalArgumentException.class, () -> model.setPolygons(Arrays.asList((Polygon) null)));
        assertEquals(revision, model.getRevision());
    }

    @Test
    void rejectsNonFiniteCoordinatesAndFailedIndexUpdates() {
        Model model = triangle();
        long revision = model.getRevision();
        for (double bad : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> model.addVertex(new Vector3f(bad, 0, 0)));
            assertThrows(IllegalArgumentException.class, () -> model.setVertex(0, new Vector3f(0, bad, 0)));
            assertThrows(IllegalArgumentException.class, () -> model.addTextureVertex(new Vector2f(0, bad)));
            assertThrows(IllegalArgumentException.class, () -> model.setTextureVertex(0, new Vector2f(bad, 0)));
            assertThrows(IllegalArgumentException.class, () -> model.addNormal(new Vector3f(0, 0, bad)));
            assertThrows(IllegalArgumentException.class, () -> model.setNormal(0, new Vector3f(bad, 0, 0)));
        }
        assertThrows(IllegalArgumentException.class, () -> model.addVertex(null));
        assertThrows(IllegalArgumentException.class, () -> model.addTextureVertex(null));
        assertThrows(IllegalArgumentException.class, () -> model.addNormal(null));
        assertThrows(IndexOutOfBoundsException.class, () -> model.setVertex(99, new Vector3f(0, 0, 0)));
        assertThrows(IndexOutOfBoundsException.class, () -> model.setTextureVertex(-1, new Vector2f(0, 0)));
        assertThrows(IndexOutOfBoundsException.class, () -> model.setNormal(99, new Vector3f(0, 0, 1)));
        assertThrows(IndexOutOfBoundsException.class, () -> model.setPolygon(99, new Polygon(List.of(0, 1, 2))));
        assertEquals(revision, model.getRevision());
    }

    @Test
    void successfulEditsAdvanceRevisionAndOwnTheirArguments() {
        Model model = triangle();
        long revision = model.getRevision();
        Vector3f vertex = new Vector3f(2, 3, 4);
        Vector2f uv = new Vector2f(2, -1);
        Vector3f normal = new Vector3f(1, 0, 0);
        Polygon polygon = new Polygon(List.of(2, 1, 0));
        model.setVertex(0, vertex);
        model.setTextureVertex(0, uv);
        model.setNormal(0, normal);
        model.setPolygon(0, polygon);
        assertEquals(new Vector3f(4, 6, 8), vertex.multiply(2));
        assertEquals(new Vector2f(4, -2), uv.multiply(2));
        assertEquals(new Vector3f(2, 0, 0), normal.multiply(2));
        polygon.setVertexIndices(List.of(9, 8, 7));
        assertEquals(2, model.getVertex(0).x);
        assertEquals(2, model.getTextureVertex(0).x);
        assertEquals(1, model.getNormal(0).x);
        assertEquals(List.of(2, 1, 0), model.getPolygon(0).getVertexIndices());
        assertEquals(revision + 4, model.getRevision());
    }

    @Test
    void additionsAndBulkSettersOwnTheirArguments() {
        Model model = new Model();
        Vector3f vertex = new Vector3f(0, 0, 0);
        Vector2f texture = new Vector2f(0, 0);
        Vector3f normal = new Vector3f(0, 0, 1);
        model.addVertex(vertex);
        model.addTextureVertex(texture);
        model.addNormal(normal);
        Polygon face = new Polygon(List.of(0, 0, 0), List.of(0, 0, 0), List.of(0, 0, 0));
        model.addPolygon(face);
        assertEquals(new Vector3f(99, 0, 0), vertex.add(new Vector3f(99, 0, 0)));
        assertEquals(new Vector2f(99, 0), texture.add(new Vector2f(99, 0)));
        assertEquals(new Vector3f(0, 0, 99), normal.multiply(99));
        face.setVertexIndices(List.of(9, 9, 9));
        assertEquals(0, model.getVertex(0).x);
        assertEquals(0, model.getTextureVertex(0).x);
        assertEquals(1, model.getNormal(0).z);
        assertEquals(List.of(0, 0, 0), model.getPolygon(0).getVertexIndices());

        var replacement = new ArrayList<>(vertices());
        var textures = new ArrayList<>(List.of(new Vector2f(2, 3)));
        var normals = new ArrayList<>(List.of(new Vector3f(1, 0, 0)));
        Polygon replacementFace = new Polygon(List.of(0, 1, 2));
        var faces = new ArrayList<>(List.of(replacementFace));
        model.setVertices(replacement);
        model.setTextureVertices(textures);
        model.setNormals(normals);
        model.setPolygons(faces);
        replacement.set(0, new Vector3f(99, 0, 0));
        replacement.clear();
        textures.set(0, new Vector2f(99, 3));
        normals.set(0, new Vector3f(99, 0, 0));
        replacementFace.setVertexIndices(List.of(9, 9, 9));
        faces.clear();
        assertEquals(3, model.getVertexCount());
        assertEquals(0, model.getVertex(0).x);
        assertEquals(2, model.getTextureVertex(0).x);
        assertEquals(1, model.getNormal(0).x);
        assertEquals(List.of(0, 1, 2), model.getPolygon(0).getVertexIndices());
    }

    @Test
    void returnedCollectionsAreStableSnapshotsNotLiveViews() {
        Model model = triangle();
        var oldVertices = model.getVertices();
        var oldPolygons = model.getPolygons();
        model.setVertex(0, new Vector3f(5, 0, 0));
        model.setPolygons(List.of());
        assertEquals(0, oldVertices.getFirst().x);
        assertEquals(1, oldPolygons.size());
        assertEquals(5, model.getVertex(0).x);
        assertEquals(0, model.getPolygonCount());
    }
}
