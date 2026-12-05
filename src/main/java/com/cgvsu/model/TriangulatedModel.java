package com.cgvsu.model;

import java.util.ArrayList;

public class TriangulatedModel extends Model {

    public TriangulatedModel(Model originalModel) {
        if (originalModel == null) {
            throw new IllegalArgumentException("Исходная модель не может быть null");
        }
        this.vertices = new ArrayList<>(originalModel.vertices);
        this.textureVertices = new ArrayList<>(originalModel.textureVertices);
        this.normals = new ArrayList<>(originalModel.normals);
        this.polygons = Triangulator.triangulatePolygons(originalModel.polygons);
    }
}
