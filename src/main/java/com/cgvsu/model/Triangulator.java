package com.cgvsu.model;

import java.util.ArrayList;
import java.util.List;

public class Triangulator {

    public static ArrayList<Polygon> triangulatePolygons(List<Polygon> polygons) {
        if (polygons == null) {
            throw new IllegalArgumentException("Список полигонов не может быть null");
        }

        ArrayList<Polygon> triangulated = new ArrayList<>();
        for (Polygon polygon : polygons) {
            triangulated.addAll(triangulatePolygon(polygon));
        }
        return triangulated;
    }

    public static List<Polygon> triangulatePolygon(Polygon polygon) {
        if (polygon == null) {
            throw new IllegalArgumentException("Полигон не может быть null");
        }

        ArrayList<Integer> vIndices = polygon.getVertexIndices();
        int vertexCount = vIndices.size();

        if (vertexCount < 3) {
            throw new IllegalArgumentException("Полигон должен содержать минимум 3 вершины");
        }

        ArrayList<Integer> vtIndices = polygon.getTextureVertexIndices();
        ArrayList<Integer> vnIndices = polygon.getNormalIndices();

        boolean hasTextures = vtIndices != null && vtIndices.size() == vertexCount;
        boolean hasNormals = vnIndices != null && vnIndices.size() == vertexCount;

        List<Polygon> triangles = new ArrayList<>(vertexCount - 2);

        for (int i = 1; i < vertexCount - 1; i++) {
            Polygon triangle = new Polygon();

            ArrayList<Integer> triV = new ArrayList<>(3);
            triV.add(vIndices.get(0));
            triV.add(vIndices.get(i));
            triV.add(vIndices.get(i + 1));
            triangle.setVertexIndices(triV);

            if (hasTextures) {
                ArrayList<Integer> triVt = new ArrayList<>(3);
                triVt.add(vtIndices.get(0));
                triVt.add(vtIndices.get(i));
                triVt.add(vtIndices.get(i + 1));
                triangle.setTextureVertexIndices(triVt);
            }

            if (hasNormals) {
                ArrayList<Integer> triVn = new ArrayList<>(3);
                triVn.add(vnIndices.get(0));
                triVn.add(vnIndices.get(i));
                triVn.add(vnIndices.get(i + 1));
                triangle.setNormalIndices(triVn);
            }

            triangles.add(triangle);
        }

        return triangles;
    }
}
