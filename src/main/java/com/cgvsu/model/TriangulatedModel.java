package com.cgvsu.model;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;

import java.util.List;

/**
 * Detached render data, not a subclass/replacement of the editable and exportable Model.
 */
public final class TriangulatedModel {
    private final List<Vector3f> vertices;
    private final List<Vector2f> textureVertices;
    private final List<Vector3f> normals;
    private final List<Polygon> triangles;

    public TriangulatedModel(Model originalModel) {
        vertices = originalModel.getVertices();
        textureVertices = originalModel.getTextureVertices();
        var polygons = originalModel.getPolygons();
        normals = NormalCalc.calculateVertexNormals(vertices, polygons);
        // The returned normal indices address recalculated vertex normals, not imported OBJ normals.
        triangles = Triangulator.triangulatePolygons(polygons, vertices).stream()
                .map(p -> new Polygon(p.getVertexIndices(), p.getTextureVertexIndices(), p.getVertexIndices())).toList();
    }

    public List<Vector3f> getVertices() {
        return vertices;
    }

    public List<Vector2f> getTextureVertices() {
        return textureVertices;
    }

    public List<Vector3f> getNormals() {
        return normals;
    }

    public List<Polygon> getTriangles() {
        return triangles.stream().map(Polygon::copy).toList();
    }
}
