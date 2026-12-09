package com.cgvsu.model;

import com.cgvsu.math.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Triangulate simple planar polygons, preserving the original corner attributes.
 */
public final class Triangulator {
    private Triangulator() {
    }

    public static List<Polygon> triangulatePolygons(List<Polygon> polygons, List<Vector3f> vertices) {
        List<Polygon> triangles = new ArrayList<>();
        for (Polygon polygon : polygons) triangles.addAll(triangulatePolygon(polygon, vertices));
        return List.copyOf(triangles);
    }

    public static List<Polygon> triangulatePolygon(Polygon polygon, List<Vector3f> vertices) {
        var indices = polygon.getVertexIndices();
        int size = indices.size();
        double nx = 0, ny = 0, nz = 0;
        for (int i = 0; i < size; i++) {
            var a = vertices.get(indices.get(i));
            var b = vertices.get(indices.get((i + 1) % size));
            nx += ((double) a.y - b.y) * ((double) a.z + b.z);
            ny += ((double) a.z - b.z) * ((double) a.x + b.x);
            nz += ((double) a.x - b.x) * ((double) a.y + b.y);
        }
        int drop = Math.abs(nx) >= Math.abs(ny) && Math.abs(nx) >= Math.abs(nz) ? 0
                : Math.abs(ny) >= Math.abs(nz) ? 1 : 2;
        double[] x = new double[size], y = new double[size];
        double area = 0;
        var origin = vertices.get(indices.getFirst());
        for (int i = 0; i < size; i++) {
            var v = vertices.get(indices.get(i));
            x[i] = drop == 0 ? (double) v.y - origin.y : (double) v.x - origin.x;
            y[i] = drop == 2 ? (double) v.y - origin.y : (double) v.z - origin.z;
        }
        for (int i = 0; i < size; i++) area += x[i] * y[(i + 1) % size] - y[i] * x[(i + 1) % size];
        if (area == 0) return List.of(); // Degenerate geometry has no fill, but can still be edited/exported.
        double sign = Math.signum(area);
        double epsilon = Math.abs(area) * 1e-12;
        List<Integer> corners = new ArrayList<>();
        for (int i = 0; i < size; i++) corners.add(i);
        List<Polygon> triangles = new ArrayList<>();
        while (corners.size() > 3) {
            boolean removed = false;
            for (int i = 0; i < corners.size(); i++) {
                int a = corners.get((i + corners.size() - 1) % corners.size());
                int b = corners.get(i);
                int c = corners.get((i + 1) % corners.size());
                double turn = cross(x, y, a, b, c) * sign;
                if (Math.abs(turn) <= epsilon) {
                    corners.remove(i); // Collinear boundary corners do not contribute a triangle.
                    removed = true;
                    break;
                }
                if (turn < 0) continue;
                boolean contains = false;
                for (int p : corners) {
                    if (p != a && p != b && p != c && cross(x, y, a, b, p) * sign >= -epsilon
                            && cross(x, y, b, c, p) * sign >= -epsilon && cross(x, y, c, a, p) * sign >= -epsilon) {
                        contains = true;
                        break;
                    }
                }
                if (contains) continue;
                triangles.add(cornerTriangle(polygon, a, b, c));
                corners.remove(i);
                removed = true;
                break;
            }
            if (!removed) return List.of(); // Non-simple/non-planar input: do not invent outside triangles.
        }
        if (corners.size() == 3 && Math.abs(cross(x, y, corners.get(0), corners.get(1), corners.get(2))) > epsilon)
            triangles.add(cornerTriangle(polygon, corners.get(0), corners.get(1), corners.get(2)));
        return List.copyOf(triangles);
    }

    private static double cross(double[] x, double[] y, int a, int b, int c) {
        return (x[b] - x[a]) * (y[c] - y[a]) - (y[b] - y[a]) * (x[c] - x[a]);
    }

    private static Polygon cornerTriangle(Polygon polygon, int a, int b, int c) {
        return new Polygon(corners(polygon.getVertexIndices(), a, b, c),
                corners(polygon.getTextureVertexIndices(), a, b, c), corners(polygon.getNormalIndices(), a, b, c));
    }

    private static List<Integer> corners(List<Integer> indices, int a, int b, int c) {
        return indices.isEmpty() ? List.of() : List.of(indices.get(a), indices.get(b), indices.get(c));
    }
}
