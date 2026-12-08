package com.cgvsu.model;

import javax.vecmath.Point3f;
import java.util.ArrayList;
import java.util.List;


public class TriangulatedModel extends Model {

    public TriangulatedModel(Model originalModel) {
        if (originalModel == null) {
            throw new IllegalArgumentException("Original model cannot be null");
        }
        this.vertices = new ArrayList<>(originalModel.vertices);
        this.textureVertices = new ArrayList<>(originalModel.textureVertices);
        this.normals = new ArrayList<>(originalModel.normals);
        this.polygons = Triangulator.triangulatePolygons(originalModel.polygons);
    }
    public List<Point3f> getNormalsOfPolygon(int polygonId) {
        List<Point3f> normals = new ArrayList<>();
        Polygon polygon = polygons.get(polygonId);
        for(int i: polygon.getNormalIndices()){
            normals.add(this.normals.get(i).toPoint3f());
        }
        return normals;
    }
}
