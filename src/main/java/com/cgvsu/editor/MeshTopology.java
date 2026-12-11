package com.cgvsu.editor;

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
     * Explicit face deletion also removes its vertices no longer used by surviving faces.
     * Pre-existing loose vertices and UV/normal arrays are preserved.
     */
    public static void delete(Model model, Set<Integer> vertices, Set<Edge> edges, Set<Integer> faces) {
        if (vertices.isEmpty() && edges.isEmpty() && faces.isEmpty()) return;
        for (int index : vertices) Objects.checkIndex(index, model.getVertexCount());
        for (int index : faces) Objects.checkIndex(index, model.getPolygonCount());
        if (!edges.isEmpty() && !edges(model).containsAll(edges)) throw new IllegalArgumentException("Unknown edge.");
        var oldVertices = model.getVertices();
        var oldPolygons = model.getPolygons();
        List<Polygon> surviving = new ArrayList<>();
        Set<Integer> orphanCandidates = new HashSet<>();
        for (int i = 0; i < oldPolygons.size(); i++) {
            Polygon polygon = oldPolygons.get(i);
            if (faces.contains(i)) orphanCandidates.addAll(polygon.getVertexIndices());
            if (faces.contains(i) || polygon.getVertexIndices().stream().anyMatch(vertices::contains)
                    || edges(polygon).stream().anyMatch(edges::contains)) continue;
            surviving.add(polygon);
        }
        for (Polygon polygon : surviving) orphanCandidates.removeAll(polygon.getVertexIndices());
        var remaining = new ArrayList<com.cgvsu.math.Vector3f>();
        int[] mapping = new int[oldVertices.size()];
        Arrays.fill(mapping, -1);
        for (int i = 0; i < oldVertices.size(); i++) {
            if (!vertices.contains(i) && !orphanCandidates.contains(i)) {
                mapping[i] = remaining.size();
                remaining.add(oldVertices.get(i));
            }
        }
        List<Polygon> polygons = new ArrayList<>();
        for (Polygon polygon : surviving) {
            polygons.add(new Polygon(polygon.getVertexIndices().stream().map(index -> mapping[index]).toList(),
                    polygon.getTextureVertexIndices(), polygon.getNormalIndices()));
        }
        model.setGeometry(remaining, model.getTextureVertices(), model.getNormals(), polygons);
    }
}
