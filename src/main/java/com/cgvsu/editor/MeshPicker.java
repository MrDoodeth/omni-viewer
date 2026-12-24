package com.cgvsu.editor;

import com.cgvsu.math.Matrix4f;
import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.math.Vector4f;
import com.cgvsu.model.Model;
import com.cgvsu.model.Polygon;
import com.cgvsu.render_engine.ClipVertex;
import com.cgvsu.render_engine.HomogeneousClipper;

import java.util.*;
import java.util.function.DoubleBinaryOperator;

/**
 * Direct screen-space selection of vertices, edges and planar polygons.
 */
public final class MeshPicker {
    public enum Mode {VERTICES, EDGES, FACES}

    public record Hit(Mode mode, int index, MeshTopology.Edge edge) {
        public Hit {
            Objects.requireNonNull(mode, "mode");
            switch (mode) {
                case VERTICES, FACES -> {
                    if (index < 0 || edge != null) throw new IllegalArgumentException("Invalid indexed mesh hit.");
                }
                case EDGES -> {
                    if (index != -1 || edge == null) throw new IllegalArgumentException("Invalid edge mesh hit.");
                }
            }
        }

        public static Hit vertex(int index) {
            return new Hit(Mode.VERTICES, index, null);
        }

        public static Hit edge(MeshTopology.Edge edge) {
            return new Hit(Mode.EDGES, -1, edge);
        }

        public static Hit face(int index) {
            return new Hit(Mode.FACES, index, null);
        }
    }

    public record Screen(double x, double y, double depth) {
    }

    private final List<com.cgvsu.math.Vector3f> vertices;
    private final List<List<Integer>> faces;
    private final Set<MeshTopology.Edge> edges;

    public MeshPicker(Model model) {
        vertices = model.getVertices();
        faces = model.getPolygons().stream().map(Polygon::getVertexIndices).toList();
        edges = MeshTopology.edges(model);
    }

    public Set<MeshTopology.Edge> edges() {
        return edges;
    }

    public int vertexCount() {
        return vertices.size();
    }

    public Frame frame(Matrix4f mvp, double width, double height) {
        return frame(mvp, width, height, null);
    }

    public Frame frame(Matrix4f mvp, double width, double height, DoubleBinaryOperator sceneDepth) {
        return new Frame(mvp, width, height, sceneDepth);
    }

    public final class Frame {
        private final double width, height;
        private final Screen[] projected;
        private final List<Surface> surfaces = new ArrayList<>();
        private final Surface[] surfacesByFace = new Surface[faces.size()];
        private final Map<MeshTopology.Edge, List<Screen>> segments = new HashMap<>();
        private final DoubleBinaryOperator sceneDepth;

        private Frame(Matrix4f mvp, double width, double height, DoubleBinaryOperator sceneDepth) {
            this.width = width;
            this.height = height;
            this.sceneDepth = sceneDepth;
            projected = new Screen[vertices.size()];
            ClipVertex[] clips = new ClipVertex[vertices.size()];
            for (int i = 0; i < projected.length; i++) {
                var vertex = vertices.get(i);
                Vector4f clip = new Vector4f(vertex.x, vertex.y, vertex.z, 1);
                clip = new Vector4f(mvp.multiply(clip));
                clips[i] = new ClipVertex(clip.x, clip.y, clip.z, clip.w, Vector3f.zero(), Vector3f.zero(), null);
                if (!(clip.w > 0) || !Double.isFinite(clip.w)) continue;
                double x = clip.x / clip.w, y = clip.y / clip.w, z = clip.z / clip.w;
                if (Vector3f.checkFinite(new Vector3f(x, y, z)))
                    projected[i] = new Screen((x + 1) * (width - 1) / 2, (1 - y) * (height - 1) / 2, z);
            }
            for (int i = 0; i < faces.size(); i++) {
                List<Screen> points = HomogeneousClipper.polygon(faces.get(i).stream().map(index -> clips[index]).toList())
                        .stream().map(this::screen).toList();
                if (points.size() < 3 || points.stream().anyMatch(Objects::isNull)) continue;
                Surface surface = surface(i, points);
                if (surface != null) {
                    surfaces.add(surface);
                    surfacesByFace[i] = surface;
                }
            }
            for (var edge : edges) {
                var points = HomogeneousClipper.line(clips[edge.a()], clips[edge.b()]).stream().map(this::screen).toList();
                if (points.size() == 2 && points.stream().noneMatch(Objects::isNull)) segments.put(edge, points);
            }
        }

        private Screen screen(ClipVertex v) {
            if (v.w() <= 0) return null;
            return new Screen((v.x() / v.w() + 1) * (width - 1) / 2,
                    (1 - v.y() / v.w()) * (height - 1) / 2, v.z() / v.w());
        }

        public List<Screen> edge(MeshTopology.Edge edge) {
            return segments.getOrDefault(edge, List.of());
        }

        public double faceDepth(int index, double x, double y) {
            var surface = surfacesByFace[index];
            return surface == null ? Double.POSITIVE_INFINITY : surface.depth(x, y);
        }

        public boolean containsFace(int index, double x, double y) {
            var surface = surfacesByFace[index];
            return surface != null && contains(surface.points, x, y);
        }

        public Screen vertex(int index) {
            return projected[index];
        }

        public boolean inDepth(Screen point) {
            return point != null && point.depth >= -1 && point.depth <= 1;
        }

        public List<Screen> face(int index) {
            var surface = surfacesByFace[index];
            return surface == null ? List.of() : surface.points;
        }

        public boolean visibleVertex(int index) {
            return visible(projected[index]);
        }

        public boolean visible(Screen point) {
            if (!inDepth(point)) return false;
            return point.depth <= nearestDepth(point.x, point.y) + 1e-5;
        }

        private double nearestDepth(double x, double y) {
            if (sceneDepth != null) return sceneDepth.applyAsDouble(x, y);
            double nearest = Double.POSITIVE_INFINITY;
            for (Surface surface : surfaces) {
                if (contains(surface.points, x, y)) nearest = Math.min(nearest, surface.depth(x, y));
            }
            return nearest;
        }

        public Hit pick(Mode mode, double x, double y) {
            if (width <= 1 || height <= 1 || !Vector2f.checkFinite(new Vector2f(x, y))
                    || x < 0 || y < 0 || x >= width || y >= height) return null;
            if (mode == Mode.FACES) {
                Hit best = null;
                double depth = Double.POSITIVE_INFINITY;
                for (Surface surface : surfaces) {
                    double candidate = surface.depth(x, y);
                    if (candidate < depth && (sceneDepth == null || candidate <= sceneDepth.applyAsDouble(x, y) + 1e-5)
                            && contains(surface.points, x, y)) {
                        best = Hit.face(surface.face);
                        depth = candidate;
                    }
                }
                return best;
            }
            Hit best = null;
            double bestDistance = Double.POSITIVE_INFINITY, bestDepth = Double.POSITIVE_INFINITY;
            if (mode == Mode.VERTICES) {
                for (int i = 0; i < projected.length; i++) {
                    Screen point = projected[i];
                    if (!inDepth(point)) continue;
                    double distance = squared(point.x - x, point.y - y);
                    if (distance > 64 || !better(distance, point.depth, bestDistance, bestDepth) || !visible(point))
                        continue;
                    best = Hit.vertex(i);
                    bestDistance = distance;
                    bestDepth = point.depth;
                }
            } else {
                for (var edge : edges) {
                    var segment = segments.get(edge);
                    if (segment == null) continue;
                    Screen a = segment.getFirst(), b = segment.getLast();
                    double t = segmentParameter(a, b, x, y);
                    Screen point = new Screen(a.x + t * (b.x - a.x), a.y + t * (b.y - a.y),
                            a.depth + t * (b.depth - a.depth));
                    double distance = squared(point.x - x, point.y - y);
                    if (distance > 64 || !better(distance, point.depth, bestDistance, bestDepth) || !visible(point))
                        continue;
                    best = Hit.edge(edge);
                    bestDistance = distance;
                    bestDepth = point.depth;
                }
            }
            return best;
        }
    }

    /**
     * A polygon's projected depth plane, not a triangle mesh.
     */
    private record Surface(int face, List<Screen> points, double dx, double dy) {
        double depth(double x, double y) {
            Screen origin = points.getFirst();
            return origin.depth + dx * (x - origin.x) + dy * (y - origin.y);
        }
    }

    private static Surface surface(int face, List<Screen> points) {
        Screen a = points.getFirst();
        for (int i = 1; i < points.size() - 1; i++) {
            Screen b = points.get(i), c = points.get(i + 1);
            double bx = b.x - a.x, by = b.y - a.y, cx = c.x - a.x, cy = c.y - a.y;
            double determinant = bx * cy - by * cx;
            if (Math.abs(determinant) <= Math.max(squared(bx, by), squared(cx, cy)) * 1e-12) continue;
            double dx = ((b.depth - a.depth) * cy - (c.depth - a.depth) * by) / determinant;
            double dy = (bx * (c.depth - a.depth) - cx * (b.depth - a.depth)) / determinant;
            return new Surface(face, points, dx, dy);
        }
        return null;
    }

    /**
     * Even-odd polygon containment supports concave outlines without triangulation.
     */
    private static boolean contains(List<Screen> points, double x, double y) {
        boolean inside = false;
        for (int i = 0, j = points.size() - 1; i < points.size(); j = i++) {
            Screen a = points.get(j), b = points.get(i);
            double t = segmentParameter(a, b, x, y);
            if (squared(a.x + t * (b.x - a.x) - x, a.y + t * (b.y - a.y) - y) <= 1e-8) return true;
            if ((a.y > y) != (b.y > y) && x < (b.x - a.x) * (y - a.y) / (b.y - a.y) + a.x) inside = !inside;
        }
        return inside;
    }

    private static double segmentParameter(Screen a, Screen b, double x, double y) {
        double dx = b.x - a.x, dy = b.y - a.y, length = squared(dx, dy);
        return length == 0 ? 0 : Math.clamp(((x - a.x) * dx + (y - a.y) * dy) / length, 0, 1);
    }

    private static double squared(double x, double y) {
        return x * x + y * y;
    }

    private static boolean better(double distance, double depth, double bestDistance, double bestDepth) {
        return distance < bestDistance - 1e-6 || Math.abs(distance - bestDistance) <= 1e-6 && depth < bestDepth;
    }
}
