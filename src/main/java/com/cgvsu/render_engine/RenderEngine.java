package com.cgvsu.render_engine;

import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.render_engine.raster_tri.Raster;
import javafx.scene.canvas.GraphicsContext;

import javax.vecmath.Matrix4f;
import javax.vecmath.Point2f;
import javax.vecmath.Vector4f;
import java.util.Arrays;

import static com.cgvsu.render_engine.GraphicConveyor.rotateScaleTranslate;
import static com.cgvsu.render_engine.GraphicConveyor.vertexToPoint;

public class RenderEngine {
    private static final MeshPreparationCache preparedMeshes = new MeshPreparationCache();
    private static final Raster raster = new Raster();
    private static float[][] depthBuffer = new float[0][0];

    public static RenderCapabilities capabilities() {
        return new RenderCapabilities(true, true, true);
    }

    /**
     * Compatibility overloads keep their original wireframe-only behavior.
     */
    public static void render(GraphicsContext graphics, Camera camera, Model mesh, int width, int height) {
        render(graphics, camera, mesh, rotateScaleTranslate(), width, height);
    }

    public static void render(GraphicsContext graphics, Camera camera, Model mesh, Matrix4f modelMatrix, int width, int height) {
        if (width <= 0 || height <= 0) return;
        Matrix4f mvp = new Matrix4f(camera.getProjectionMatrix());
        mvp.mul(camera.getViewMatrix());
        mvp.mul(modelMatrix);
        var points = mesh.getVertices().stream().map(v -> projectVertex(mvp,
                new javax.vecmath.Vector3f(v.x, v.y, v.z), width, height)).toList();
        for (var polygon : mesh.getPolygons()) {
            var indices = polygon.getVertexIndices();
            for (int i = 0; i < indices.size(); i++) {
                var a = points.get(indices.get(i));
                var b = points.get(indices.get((i + 1) % indices.size()));
                if (a != null && b != null) graphics.strokeLine(a.x, a.y, b.x, b.y);
            }
        }
    }

    /**
     * Shared column-vector frame: geometry, picking, model transform and the active camera agree.
     */
    public static void render(GraphicsContext graphics, ViewportFrame frame) {
        int width = (int) frame.width(), height = (int) frame.height();
        if (frame.model() == null || width <= 0 || height <= 0) return;
        var mesh = preparedMeshes.prepare(frame.model());
        var vertices = mesh.getVertices();
        var normals = mesh.getNormals();
        var modelMatrix = frame.modelMatrix();
        var mvp = frame.modelViewProjection();
        var normalMatrix = new NormalTransform(modelMatrix);
        ClipVertex[] projected = new ClipVertex[vertices.size()];
        for (int i = 0; i < vertices.size(); i++) {
            var v = vertices.get(i);
            Vector3f world = transformPosition(modelMatrix, v);
            projected[i] = new ClipVertex(row(mvp, 0, v), row(mvp, 1, v), row(mvp, 2, v), row(mvp, 3, v),
                    world, normalMatrix.apply(normals.get(i)), null);
        }
        float[][] depth = depth(width, height);
        Texture texture = frame.texture() == null ? null : new Texture(frame.texture());
        var pixels = graphics.getPixelWriter();
        for (var triangle : mesh.getTriangles()) {
            var corners = triangle.getVertexIndices();
            var uvIndices = triangle.getTextureVertexIndices();
            ClipVertex[] points = new ClipVertex[3];
            for (int corner = 0; corner < 3; corner++) {
                points[corner] = projected[corners.get(corner)];
                if (uvIndices.size() == 3)
                    points[corner] = points[corner].withUv(mesh.getTextureVertices().get(uvIndices.get(corner)));
            }
            var polygon = HomogeneousClipper.triangle(points[0], points[1], points[2]);
            if (polygon.size() < 3) continue;
            var a = polygon.getFirst().project(width, height);
            for (int i = 1; i < polygon.size() - 1; i++)
                raster.drawTriangle(pixels, depth, a, polygon.get(i).project(width, height), polygon.get(i + 1).project(width, height),
                        frame.settings(), texture, frame.cameraPosition());
        }
        // The book makes depth-tested lines optional. Draw original contours, never triangulation diagonals.
        if (frame.settings().wireframe()) {
            for (var polygon : frame.model().getPolygons()) {
                var corners = polygon.getVertexIndices();
                for (int i = 0; i < corners.size(); i++) {
                    var segment = HomogeneousClipper.line(projected[corners.get(i)], projected[corners.get((i + 1) % corners.size())]);
                    if (segment.isEmpty()) continue;
                    var a = segment.get(0).project(width, height);
                    var b = segment.get(1).project(width, height);
                    if (a != null && b != null) graphics.strokeLine(a.x(), a.y(), b.x(), b.y());
                }
            }
        }
    }

    private static float[][] depth(int width, int height) {
        if (depthBuffer.length != width || depthBuffer[0].length != height) depthBuffer = new float[width][height];
        for (var column : depthBuffer) Arrays.fill(column, Float.POSITIVE_INFINITY);
        return depthBuffer;
    }

    private static Vector3f transformPosition(Matrix4f matrix, Vector3f v) {
        return new Vector3f((float) row(matrix, 0, v), (float) row(matrix, 1, v), (float) row(matrix, 2, v));
    }

    private static double row(Matrix4f m, int row, Vector3f v) {
        return (double) m.getElement(row, 0) * v.x + (double) m.getElement(row, 1) * v.y
                + (double) m.getElement(row, 2) * v.z + m.getElement(row, 3);
    }

    static Point2f projectVertex(Matrix4f matrix, javax.vecmath.Vector3f vertex, int width, int height) {
        Vector4f clip = new Vector4f(vertex.x, vertex.y, vertex.z, 1);
        matrix.transform(clip);
        if (!Float.isFinite(clip.w) || clip.w <= 0) return null;
        javax.vecmath.Vector3f ndc = new javax.vecmath.Vector3f(clip.x / clip.w, clip.y / clip.w, clip.z / clip.w);
        if (!Float.isFinite(ndc.x) || !Float.isFinite(ndc.y) || !Float.isFinite(ndc.z)) return null;
        Point2f point = vertexToPoint(ndc, width, height);
        return Float.isFinite(point.x) && Float.isFinite(point.y) ? point : null;
    }
}
