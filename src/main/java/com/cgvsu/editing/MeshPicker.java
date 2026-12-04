package com.cgvsu.editing;

import com.cgvsu.model.Model;

import javax.vecmath.Matrix4f;
import javax.vecmath.Vector4f;
import javax.vecmath.SingularMatrixException;
import java.util.*;

/**
 * CPU picking in local space, with pixel-sized vertex/edge tolerances. No Z-buffer required.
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

    public record Point(double x, double y, double z) {
        Point minus(Point b) {
            return new Point(x - b.x, y - b.y, z - b.z);
        }

        Point plus(Point b) {
            return new Point(x + b.x, y + b.y, z + b.z);
        }

        Point scale(double n) {
            return new Point(x * n, y * n, z * n);
        }

        double dot(Point b) {
            return x * b.x + y * b.y + z * b.z;
        }

        Point cross(Point b) {
            return new Point(y * b.z - z * b.y, z * b.x - x * b.z, x * b.y - y * b.x);
        }
    }

    public record Screen(double x, double y, double depth, double w) {
    }

    private final List<Point> vertices;
    private final Set<MeshTopology.Edge> edges;
    private final List<MeshTriangles.Triangle> triangles;
    private final Node surfaces;

    /**
     * Local-space bounding hierarchy, rebuilt only when the draft geometry changes.
     */
    private record Node(Point min, Point max, Node left, Node right, List<MeshTriangles.Triangle> leaf) {
    }

    public MeshPicker(Model model) {
        vertices = model.getVertices().stream().map(v -> new Point(v.x, v.y, v.z)).toList();
        edges = MeshTopology.edges(model);
        triangles = MeshTriangles.build(model);
        surfaces = buildNode(new ArrayList<>(triangles));
    }

    public Set<MeshTopology.Edge> edges() {
        return edges;
    }

    public List<MeshTriangles.Triangle> triangles() {
        return triangles;
    }

    public int vertexCount() {
        return vertices.size();
    }

    public Frame frame(Matrix4f mvp, double width, double height) {
        return new Frame(mvp, width, height);
    }

    public final class Frame {
        private final Matrix4f mvp;
        private final Matrix4f inverse;
        private final double width, height;
        private final Screen[] projected;

        private Frame(Matrix4f mvp, double width, double height) {
            this.mvp = new Matrix4f(mvp);
            this.width = width;
            this.height = height;
            Matrix4f inv = new Matrix4f(mvp);
            try {
                inv.invert();
            } catch (SingularMatrixException exception) {
                inv = null;
            }
            inverse = inv;
            projected = new Screen[vertices.size()];
            for (int i = 0; i < projected.length; i++) projected[i] = project(vertices.get(i));
        }

        public Screen vertex(int index) {
            return projected[index];
        }

        public boolean inDepth(Screen s) {
            return s != null && s.depth >= -1 && s.depth <= 1;
        }

        private Screen project(Point p) {
            Vector4f clip = new Vector4f((float) p.x, (float) p.y, (float) p.z, 1);
            mvp.transform(clip);
            if (!(clip.w > 0) || !Float.isFinite(clip.w)) return null;
            double x = clip.x / (double) clip.w, y = clip.y / (double) clip.w, z = clip.z / (double) clip.w;
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return null;
            return new Screen((x + 1) * (width - 1) / 2, (1 - y) * (height - 1) / 2, z, clip.w);
        }

        private Point unproject(double x, double y, double depth) {
            if (inverse == null || width <= 1 || height <= 1) return null;
            Vector4f p = new Vector4f((float) (2 * x / (width - 1) - 1),
                    (float) (1 - 2 * y / (height - 1)), (float) depth, 1);
            inverse.transform(p);
            if (p.w == 0 || !Float.isFinite(p.w)) return null;
            Point result = new Point(p.x / (double) p.w, p.y / (double) p.w, p.z / (double) p.w);
            return Double.isFinite(result.x + result.y + result.z) ? result : null;
        }

        public boolean visibleVertex(int index) {
            return visible(vertices.get(index));
        }

        private boolean visible(Point point) {
            Screen s = project(point);
            if (!inDepth(s)) return false;
            Point start = unproject(s.x, s.y, -1);
            if (start == null) return false;
            Point direction = point.minus(start);
            // Relative tolerance excludes hits on the candidate's own surface.
            return !occluded(surfaces, start, direction, 1 - 1e-5);
        }

        public Hit pick(Mode mode, double x, double y, boolean xray) {
            if (width <= 1 || height <= 1 || x < 0 || y < 0 || x >= width || y >= height) return null;
            if (mode == Mode.FACES) return pickFace(x, y);
            Hit best = null;
            double bestDistance = Double.POSITIVE_INFINITY, bestDepth = Double.POSITIVE_INFINITY;
            if (mode == Mode.VERTICES) {
                for (int i = 0; i < projected.length; i++) {
                    Screen s = projected[i];
                    if (!inDepth(s)) continue;
                    double distance = squared(s.x - x, s.y - y);
                    if (distance > 64 || (!xray && !visibleVertex(i))) continue;
                    if (better(distance, s.depth, bestDistance, bestDepth)) {
                        best = Hit.vertex(i);
                        bestDistance = distance;
                        bestDepth = s.depth;
                    }
                }
            } else {
                for (var edge : edges) {
                    Screen a = projected[edge.a()], b = projected[edge.b()];
                    if (a == null || b == null) continue;
                    double dx = b.x - a.x, dy = b.y - a.y, length = squared(dx, dy);
                    double t = length == 0 ? 0 : Math.max(0, Math.min(1, ((x - a.x) * dx + (y - a.y) * dy) / length));
                    double distance = squared(a.x + t * dx - x, a.y + t * dy - y);
                    double depth = a.depth + t * (b.depth - a.depth);
                    if (distance > 64 || depth < -1 || depth > 1) continue;
                    // Convert the screen-space interpolation to perspective-correct local space.
                    double localT = (t / b.w) / ((1 - t) / a.w + t / b.w);
                    Point point = vertices.get(edge.a()).scale(1 - localT).plus(vertices.get(edge.b()).scale(localT));
                    if (!xray && !visible(point)) continue;
                    if (better(distance, depth, bestDistance, bestDepth)) {
                        best = Hit.edge(edge);
                        bestDistance = distance;
                        bestDepth = depth;
                    }
                }
            }
            return best;
        }

        private Hit pickFace(double x, double y) {
            Point start = unproject(x, y, -1), next = unproject(x, y, 0);
            if (start == null || next == null) return null;
            Point direction = next.minus(start);
            FaceHit hit = nearestFace(this, surfaces, start, direction, null);
            return hit == null ? null : Hit.face(hit.face());
        }
    }

    private record FaceHit(double distance, int face) {
    }

    private FaceHit nearestFace(Frame frame, Node node, Point origin, Point direction, FaceHit best) {
        double limit = best == null ? Double.POSITIVE_INFINITY : best.distance();
        if (node == null || !intersectsBounds(node, origin, direction, limit)) return best;
        if (node.left != null) {
            best = nearestFace(frame, node.left, origin, direction, best);
            return nearestFace(frame, node.right, origin, direction, best);
        }
        for (var triangle : node.leaf) {
            double distance = intersection(origin, direction, triangle);
            if (distance < 0 || !Double.isFinite(distance)
                    || !frame.inDepth(frame.project(origin.plus(direction.scale(distance))))) continue;
            FaceHit candidate = new FaceHit(distance, triangle.face());
            if (best == null || candidate.distance() < best.distance()
                    || candidate.distance() == best.distance() && candidate.face() < best.face()) best = candidate;
        }
        return best;
    }

    private double intersection(Point origin, Point direction, MeshTriangles.Triangle triangle) {
        Point a = vertices.get(triangle.a());
        Point e1 = vertices.get(triangle.b()).minus(a), e2 = vertices.get(triangle.c()).minus(a);
        Point p = direction.cross(e2);
        double det = e1.dot(p);
        double scale = Math.sqrt(e1.dot(e1) * p.dot(p));
        if (scale == 0 || Math.abs(det) <= scale * 1e-12) return -1;
        Point t = origin.minus(a);
        double u = t.dot(p) / det;
        if (u < -1e-8 || u > 1 + 1e-8) return -1;
        Point q = t.cross(e1);
        double v = direction.dot(q) / det;
        if (v < -1e-8 || u + v > 1 + 1e-8) return -1;
        return e2.dot(q) / det;
    }

    private Node buildNode(List<MeshTriangles.Triangle> items) {
        if (items.isEmpty()) return null;
        double minX = Double.POSITIVE_INFINITY, minY = minX, minZ = minX;
        double maxX = Double.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;
        for (var triangle : items) {
            for (int index : new int[]{triangle.a(), triangle.b(), triangle.c()}) {
                Point p = vertices.get(index);
                minX = Math.min(minX, p.x);
                minY = Math.min(minY, p.y);
                minZ = Math.min(minZ, p.z);
                maxX = Math.max(maxX, p.x);
                maxY = Math.max(maxY, p.y);
                maxZ = Math.max(maxZ, p.z);
            }
        }
        Point min = new Point(minX, minY, minZ), max = new Point(maxX, maxY, maxZ);
        if (items.size() <= 8) return new Node(min, max, null, null, List.copyOf(items));
        double x = maxX - minX, y = maxY - minY, z = maxZ - minZ;
        int axis = x >= y && x >= z ? 0 : y >= z ? 1 : 2;
        items.sort(Comparator.comparingDouble(t -> (coordinate(vertices.get(t.a()), axis)
                + coordinate(vertices.get(t.b()), axis) + coordinate(vertices.get(t.c()), axis)) / 3));
        int middle = items.size() / 2;
        return new Node(min, max, buildNode(new ArrayList<>(items.subList(0, middle))),
                buildNode(new ArrayList<>(items.subList(middle, items.size()))), List.of());
    }

    private boolean occluded(Node node, Point origin, Point direction, double limit) {
        if (node == null || !intersectsBounds(node, origin, direction, limit)) return false;
        if (node.left != null)
            return occluded(node.left, origin, direction, limit) || occluded(node.right, origin, direction, limit);
        for (var triangle : node.leaf) {
            double t = intersection(origin, direction, triangle);
            if (t >= 0 && t < limit) return true;
        }
        return false;
    }

    private static boolean intersectsBounds(Node node, Point origin, Point direction, double limit) {
        double near = 0, far = limit;
        for (int axis = 0; axis < 3; axis++) {
            double start = coordinate(origin, axis), delta = coordinate(direction, axis);
            double min = coordinate(node.min, axis), max = coordinate(node.max, axis);
            // Expand zero-thickness bounds for boundary rays; triangle tests remain authoritative.
            double epsilon = Math.max(Math.abs(min), Math.max(Math.abs(max), max - min)) * 1e-10 + 1e-15;
            min -= epsilon;
            max += epsilon;
            if (delta == 0) {
                if (start < min || start > max) return false;
            } else {
                double a = (min - start) / delta, b = (max - start) / delta;
                near = Math.max(near, Math.min(a, b));
                far = Math.min(far, Math.max(a, b));
                if (near > far) return false;
            }
        }
        return true;
    }

    private static double coordinate(Point point, int axis) {
        return axis == 0 ? point.x : axis == 1 ? point.y : point.z;
    }

    private static double squared(double x, double y) {
        return x * x + y * y;
    }

    private static boolean better(double distance, double depth, double bestDistance, double bestDepth) {
        return distance < bestDistance - 1e-6 || (Math.abs(distance - bestDistance) <= 1e-6 && depth < bestDepth);
    }
}
