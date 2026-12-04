package com.cgvsu.editing;

import com.cgvsu.model.Model;
import com.cgvsu.model.Polygon;

import java.util.*;

/**
 * Topological deletion, independent of picking and JavaFX.
 */
public final class MeshTopology {
    private MeshTopology() {
    }

    public record Edge(int a, int b) {
        public Edge {
            if (a < 0 || b < 0) throw new IllegalArgumentException("Negative vertex index.");
            if (a > b) {
                int swap = a;
                a = b;
                b = swap;
            }
        }
    }

    public static Set<Edge> edges(Polygon polygon) {
        var indices = polygon.getVertexIndices();
        Set<Edge> result = new LinkedHashSet<>();
        for (int i = 0; i < indices.size(); i++) {
            int a = indices.get(i), b = indices.get((i + 1) % indices.size());
            if (a != b) result.add(new Edge(a, b));
        }
        return result;
    }

    public static Set<Edge> edges(Model model) {
        Set<Edge> result = new LinkedHashSet<>();
        for (var polygon : model.getPolygons()) result.addAll(edges(polygon));
        return Collections.unmodifiableSet(result);
    }

    /**
     * Delete vertices and incident faces, or edges and incident faces, or just faces.
     * UVs/normals and unused vertices are deliberately not garbage-collected.
     */
    public static void delete(Model model, Set<Integer> vertices, Set<Edge> edges, Set<Integer> faces) {
        if (vertices.isEmpty() && edges.isEmpty() && faces.isEmpty()) return;
        for (int index : vertices) Objects.checkIndex(index, model.getVertexCount());
        for (int index : faces) Objects.checkIndex(index, model.getPolygonCount());
        if (!edges.isEmpty() && !edges(model).containsAll(edges)) throw new IllegalArgumentException("Unknown edge.");
        var oldVertices = model.getVertices();
        var remaining = new ArrayList<com.cgvsu.math.Vector3f>();
        int[] mapping = new int[oldVertices.size()];
        Arrays.fill(mapping, -1);
        for (int i = 0; i < oldVertices.size(); i++) {
            if (!vertices.contains(i)) {
                mapping[i] = remaining.size();
                remaining.add(oldVertices.get(i));
            }
        }
        List<Polygon> polygons = new ArrayList<>();
        var oldPolygons = model.getPolygons();
        for (int i = 0; i < oldPolygons.size(); i++) {
            Polygon polygon = oldPolygons.get(i);
            if (faces.contains(i) || polygon.getVertexIndices().stream().anyMatch(vertices::contains)
                    || edges(polygon).stream().anyMatch(edges::contains)) continue;
            polygons.add(new Polygon(polygon.getVertexIndices().stream().map(index -> mapping[index]).toList(),
                    polygon.getTextureVertexIndices(), polygon.getNormalIndices()));
        }
        model.setGeometry(remaining, model.getTextureVertices(), model.getNormals(), polygons);
    }
}
