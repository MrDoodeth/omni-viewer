package com.cgvsu.render_engine;

import com.cgvsu.math.Matrix4f;
import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.math.Vector4f;
import com.cgvsu.model.Model;
import com.cgvsu.model.Polygon;
import com.cgvsu.model.TriangulatedModel;
import com.cgvsu.render_engine.raster_tri.Raster;
import com.cgvsu.render_engine.raster_tri.RasterVertex;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.PixelWriter;

import java.util.Arrays;
import java.util.List;

import static com.cgvsu.render_engine.GraphicConveyor.rotateScaleTranslate;
import static com.cgvsu.render_engine.GraphicConveyor.vertexToPoint;
import static com.cgvsu.render_engine.raster_tri.Raster.drawLineBresenham;

public class RenderEngine {
    private static final MeshPreparationCache preparedMeshes = new MeshPreparationCache();
    private static final Raster raster = new Raster();
    private static float[][] depthBuffer = new float[0][0];

    /**
     * Compatibility overloads keep their original wireframe-only behavior.
     */
    public static void render(GraphicsContext graphics, Camera camera, Model mesh, int width, int height) {
        render(graphics, camera, mesh, rotateScaleTranslate(), width, height);
    }

    public static void render(GraphicsContext graphics, Camera camera, Model mesh, Matrix4f modelMatrix, int width, int height) {
        if (width <= 0 || height <= 0) return;
        Matrix4f mvp = camera.getProjectionMatrix().multiply(camera.getViewMatrix()).multiply(modelMatrix);
        var points = mesh.getVertices().stream().map(v -> projectVertex(mvp, v, width, height)).toList();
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
    public static void render(GraphicsContext graphics, ViewportFrame frame, int wireframeRgb) {
        int width = (int) frame.width(), height = (int) frame.height();
        if (frame.model() == null || width <= 0 || height <= 0) return;
        TriangulatedModel mesh = preparedMeshes.prepare(frame.model());//triangulate
        List<Vector3f> vertices = mesh.getVertices();
        List<Vector3f> normals = mesh.getNormals();
        Matrix4f modelMatrix = frame.modelMatrix();
        Matrix4f mvp = frame.modelViewProjection();
        NormalTransform normalMatrix = new NormalTransform(modelMatrix);
        ClipVertex[] projected = new ClipVertex[vertices.size()];
        for (int i = 0; i < vertices.size(); i++) {
            Vector3f v = vertices.get(i);
            Vector3f world = transformPosition(modelMatrix, v);//into world coordinates
            projected[i] = new ClipVertex(row(mvp, 0, v), row(mvp, 1, v), row(mvp, 2, v), row(mvp, 3, v),
                    world, normalMatrix.apply(normals.get(i)), null);
        }
        float[][] depth = depth(width, height);//z_buffer
        Texture texture = frame.texture() == null ? null : new Texture(frame.texture());
        PixelWriter pixels = graphics.getPixelWriter();
        for (Polygon triangle : mesh.getTriangles()) {
            List<Integer> corners = triangle.getVertexIndices();
            List<Integer> uvIndices = triangle.getTextureVertexIndices();
            ClipVertex[] points = new ClipVertex[3];
            for (int corner = 0; corner < 3; corner++) {
                points[corner] = projected[corners.get(corner)];
                if (uvIndices.size() == 3)
                    points[corner] = points[corner].withUv(mesh.getTextureVertices().get(uvIndices.get(corner)));//texture
            }
            List<ClipVertex> polygon = HomogeneousClipper.triangle(points[0], points[1], points[2]);//clip
            if (polygon.size() < 3) continue;
            RasterVertex a = polygon.getFirst().project(width, height);
            for (int i = 1; i < polygon.size() - 1; i++)
                raster.drawTriangle(pixels, depth, a, polygon.get(i).project(width, height), polygon.get(i + 1).project(width, height),
                        frame.settings(), texture, frame.cameraPosition());
        }

        if (frame.settings().wireframe()) {
            for (Polygon polygon : frame.model().getPolygons()) {
                List<Integer> corners = polygon.getVertexIndices();
                int size = corners.size();
                for (int i = 0; i < size; i++) {
                    ClipVertex start = projected[corners.get(i)];
                    ClipVertex end = projected[corners.get((i + 1) % size)];

                    List<ClipVertex> segment = HomogeneousClipper.line(start, end);
                    if (segment.isEmpty()) continue;

                    RasterVertex a = segment.get(0).project(width, height);
                    RasterVertex b = segment.get(1).project(width, height);
                    if (a != null && b != null) {
                        drawLineBresenham(pixels, depth, a, b, wireframeRgb);
                    }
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
        return (double) m.at(row, 0) * v.x + (double) m.at(row, 1) * v.y
                + (double) m.at(row, 2) * v.z + m.at(row, 3);
    }

    static Vector2f projectVertex(Matrix4f matrix, Vector3f vertex, int width, int height) {
        Vector4f clip = new Vector4f(vertex.x, vertex.y, vertex.z, 1);
        clip = new Vector4f(matrix.multiply(clip));
        if (!Float.isFinite(clip.w) || clip.w <= 0) return null;
        Vector3f ndc = new Vector3f(clip.x / clip.w, clip.y / clip.w, clip.z / clip.w);
        if (!Float.isFinite(ndc.x) || !Float.isFinite(ndc.y) || !Float.isFinite(ndc.z)) return null;
        Vector2f point = vertexToPoint(ndc, width, height);
        return Float.isFinite(point.x) && Float.isFinite(point.y) ? point : null;
    }
}
