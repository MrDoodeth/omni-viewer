package com.cgvsu.model;

import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.model.Polygon;

import java.util.ArrayList;

public class NormalCalc {
    public static ArrayList<Vector3f> calculateVertexNormals(Model model) {
        int n = model.vertices.size();
        ArrayList<Vector3f> sums = new ArrayList<>(n);
        for (int i = 0; i < n; i++) sums.add(new Vector3f(0, 0, 0));

        for (Polygon p : model.polygons) {
            Vector3f faceNormal = calculateFaceNormal(p, model.vertices);
            for (int vi : p.getVertexIndices()) {
                sums.get(vi).add(faceNormal);
            }
        }

        ArrayList<Vector3f> result = new ArrayList<>(n);
        for (Vector3f s : sums) result.add(s.normalize());
        return result;
    }

    private static Vector3f calculateFaceNormal(Polygon polygon, ArrayList<Vector3f> vertices) {
        ArrayList<Integer> idx = polygon.getVertexIndices();

        if (idx.size() < 3) {
            return new Vector3f(0, 0, 0);
        }

        Vector3f v0 = vertices.get(idx.get(0));
        Vector3f sum = new Vector3f(0, 0, 0);

        for (int i = 0; i < idx.size() - 1; i++) {
            Vector3f first = vertices.get(idx.get(i)).subtract(v0);
            Vector3f second = vertices.get(idx.get(i + 1)).subtract(v0);
            sum.add(first.cross(second));
        }

        return sum.normalize();
    }
}
