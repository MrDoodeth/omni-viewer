package com.cgvsu.editing;

import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;

import java.util.*;

/**
 * Ear clipping of simple planar polygons for picking only; original faces stay intact.
 * Degenerate or non-simple faces which cannot be triangulated are not pickable as surfaces.
 */
public final class MeshTriangles {
    public record Triangle(int face, int a, int b, int c) {
    }

    private MeshTriangles() {
    }

    public static List<Triangle> build(Model model) {
        var vertices = model.getVertices();
        var polygons = model.getPolygons();
        List<Triangle> result = new ArrayList<>();
        double[] x = new double[vertices.size()], y = new double[vertices.size()];
        for (int face = 0; face < polygons.size(); face++) {
            var ring = new ArrayList<>(polygons.get(face).getVertexIndices());
            // Newell normal: project onto the plane with largest signed area.
            double nx = 0, ny = 0, nz = 0;
            for (int i = 0; i < ring.size(); i++) {
                Vector3f a = vertices.get(ring.get(i)), b = vertices.get(ring.get((i + 1) % ring.size()));
                nx += ((double) a.y - b.y) * ((double) a.z + b.z);
                ny += ((double) a.z - b.z) * ((double) a.x + b.x);
                nz += ((double) a.x - b.x) * ((double) a.y + b.y);
            }
            int drop = Math.abs(nx) >= Math.abs(ny) && Math.abs(nx) >= Math.abs(nz) ? 0
                    : Math.abs(ny) >= Math.abs(nz) ? 1 : 2;
            double extent = 0;
            Vector3f origin = vertices.get(ring.getFirst());
            for (int index : ring) {
                var v = vertices.get(index);
                x[index] = drop == 0 ? (double) v.y - origin.y : (double) v.x - origin.x;
                y[index] = drop == 2 ? (double) v.y - origin.y : (double) v.z - origin.z;
                extent = Math.max(extent, Math.max(Math.abs(x[index]), Math.abs(y[index])));
            }
            double epsilon = extent * extent * 1e-12;
            double area = 0;
            for (int i = 0; i < ring.size(); i++) {
                int a = ring.get(i), b = ring.get((i + 1) % ring.size());
                area += x[a] * y[b] - x[b] * y[a];
            }
            if (Math.abs(area) <= epsilon) continue;
            double sign = Math.signum(area);
            List<Triangle> faceTriangles = new ArrayList<>();
            boolean failed = false;
            while (ring.size() > 3) {
                boolean clipped = false;
                for (int i = 0; i < ring.size(); i++) {
                    int a = ring.get((i + ring.size() - 1) % ring.size());
                    int b = ring.get(i), c = ring.get((i + 1) % ring.size());
                    double cross = cross(x[a], y[a], x[b], y[b], x[c], y[c]) * sign;
                    if (Math.abs(cross) <= epsilon) {
                        ring.remove(i);
                        clipped = true;
                        break;
                    }
                    if (cross < 0) continue;
                    boolean occupied = false;
                    for (int p : ring) {
                        if (p == a || p == b || p == c) continue;
                        if (cross(x[a], y[a], x[b], y[b], x[p], y[p]) * sign >= -epsilon
                                && cross(x[b], y[b], x[c], y[c], x[p], y[p]) * sign >= -epsilon
                                && cross(x[c], y[c], x[a], y[a], x[p], y[p]) * sign >= -epsilon) {
                            occupied = true;
                            break;
                        }
                    }
                    if (!occupied) {
                        faceTriangles.add(new Triangle(face, a, b, c));
                        ring.remove(i);
                        clipped = true;
                        break;
                    }
                }
                if (!clipped) {
                    failed = true;
                    break;
                }
            }
            if (!failed && ring.size() == 3) {
                faceTriangles.add(new Triangle(face, ring.get(0), ring.get(1), ring.get(2)));
                result.addAll(faceTriangles);
            }
        }
        return List.copyOf(result);
    }

    private static double cross(double ax, double ay, double bx, double by, double cx, double cy) {
        return (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
    }
}
