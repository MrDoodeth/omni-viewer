package com.cgvsu.render_engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Sutherland-Hodgman clipping against -w <= x,y,z <= w, before division by W.
 */
public final class HomogeneousClipper {
    private HomogeneousClipper() {
    }

    public static List<ClipVertex> triangle(ClipVertex a, ClipVertex b, ClipVertex c) {
        if (a == null || b == null || c == null || !a.finite() || !b.finite() || !c.finite()) return List.of();
        return polygon(List.of(a, b, c));
    }

    /**
     * Clip original polygon boundaries too, so picking agrees with rendering near the camera.
     */
    public static List<ClipVertex> polygon(List<ClipVertex> vertices) {
        if (vertices.stream().anyMatch(v -> v == null || !v.finite())) return List.of();
        List<ClipVertex> polygon = vertices;
        for (int plane = 0; plane < 6 && !polygon.isEmpty(); plane++) {
            List<ClipVertex> next = new ArrayList<>();
            ClipVertex previous = polygon.getLast();
            double previousDistance = distance(previous, plane);
            for (ClipVertex current : polygon) {
                double currentDistance = distance(current, plane);
                if ((previousDistance >= 0) != (currentDistance >= 0))
                    next.add(previous.interpolate(current, previousDistance / (previousDistance - currentDistance)));
                if (currentDistance >= 0) next.add(current);
                previous = current;
                previousDistance = currentDistance;
            }
            polygon = next;
        }
        return List.copyOf(polygon);
    }

    public static List<ClipVertex> line(ClipVertex a, ClipVertex b) {
        if (a == null || b == null || !a.finite() || !b.finite()) return List.of();
        for (int plane = 0; plane < 6; plane++) {
            double da = distance(a, plane), db = distance(b, plane);
            if (da < 0 && db < 0) return List.of();
            if ((da >= 0) != (db >= 0)) {
                ClipVertex intersection = a.interpolate(b, da / (da - db));
                if (da < 0) a = intersection;
                else b = intersection;
            }
        }
        return List.of(a, b);
    }

    private static double distance(ClipVertex vertex, int plane) {
        // Keep clip-space precision: float rounding can move intersections outside the viewport.
        return switch (plane) {
            case 0 -> vertex.w() + vertex.x();
            case 1 -> vertex.w() - vertex.x();
            case 2 -> vertex.w() + vertex.y();
            case 3 -> vertex.w() - vertex.y();
            case 4 -> vertex.w() + vertex.z();
            case 5 -> vertex.w() - vertex.z();
            default -> throw new IllegalArgumentException("Unknown clip plane.");
        };
    }
}
