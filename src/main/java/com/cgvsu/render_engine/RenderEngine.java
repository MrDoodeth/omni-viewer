package com.cgvsu.render_engine;

import com.cgvsu.math.Vector3f;
import com.cgvsu.model.Model;
import com.cgvsu.render_engine.raster_tri.Raster;
import javafx.scene.canvas.GraphicsContext;

import javax.vecmath.Matrix4f;
import javax.vecmath.Point2f;
import javax.vecmath.Point3f;
import javax.vecmath.Vector4f;
import java.util.Arrays;

import static com.cgvsu.render_engine.GraphicConveyor.rotateScaleTranslate;
import static com.cgvsu.render_engine.GraphicConveyor.vertexToPoint;

public class RenderEngine {
    private static final MeshPreparationCache preparedMeshes = new MeshPreparationCache();
    private static final Raster raster = new Raster();

    public static RenderCapabilities capabilities() {
        return new RenderCapabilities(true, false, false);
    }

    public static void render(
            final GraphicsContext graphicsContext,
            final Camera camera,
            final Model mesh,
            final int width,
            final int height) {
        render(graphicsContext, camera, mesh, rotateScaleTranslate(), width, height);
    }

    /**
     * Renders local geometry using a column-vector model matrix, without changing the mesh.
     */
    public static void render(
            final GraphicsContext graphicsContext,
            final Camera camera,
            final Model mesh,
            final Matrix4f modelMatrix,
            final int width,
            final int height) {
        if (width <= 0 || height <= 0) return;
        Matrix4f modelViewProjectionMatrix = new Matrix4f(camera.getProjectionMatrix());
        modelViewProjectionMatrix.mul(camera.getViewMatrix());
        modelViewProjectionMatrix.mul(modelMatrix);
        render(graphicsContext, mesh, modelViewProjectionMatrix, width, height);
    }

    /**
     * Renders the model from the same immutable projection context used for picking.
     */
    public static void render(GraphicsContext graphicsContext, ViewportFrame frame) {
        if (frame.model() == null) return;
        if (frame.settings().texture() || frame.settings().lighting())
            throw new UnsupportedOperationException("Texture and lighting integration is not finished yet.");
        int width = (int) frame.width(), height = (int) frame.height();
        if (width <= 0 || height <= 0) return;
        var mesh = preparedMeshes.prepare(frame.model());
        var vertices = mesh.getVertices();
        Point3f[] projected = new Point3f[vertices.size()];
        var mvp = frame.modelViewProjection();
        for (int i = 0; i < vertices.size(); i++) {
            var vertex = vertices.get(i);
            Vector4f clip = new Vector4f(vertex.x, vertex.y, vertex.z, 1);
            mvp.transform(clip);
            if (!Float.isFinite(clip.w) || clip.w <= 0) continue;
            projected[i] = new Point3f((clip.x / clip.w + 1) * (width - 1) / 2,
                    (1 - clip.y / clip.w) * (height - 1) / 2, clip.z / clip.w);
        }
        float[][] depth = new float[width][height];
        for (var column : depth) Arrays.fill(column, Float.POSITIVE_INFINITY);
        var pixelWriter = graphicsContext.getPixelWriter();
        for (var triangle : mesh.getTriangles()) {
            var corners = triangle.getVertexIndices();
            var a = projected[corners.get(0)];
            var b = projected[corners.get(1)];
            var c = projected[corners.get(2)];
            if (a != null && b != null && c != null)
                raster.drawSolidTriangle(pixelWriter, depth, a, b, c, frame.settings().baseColorRgb());
        }
        // Overlay original polygon boundaries, not triangulation diagonals. Depth-tested lines remain optional future work.
        if (frame.settings().wireframe())
            render(graphicsContext, frame.model(), mvp, width, height);
    }

    private static void render(GraphicsContext graphicsContext, Model mesh, Matrix4f modelViewProjectionMatrix,
                               int width, int height) {
        if (width <= 0 || height <= 0) return;

        // Read detached collections once per render, never once per polygon corner.
        var vertices = mesh.getVertices();
        var polygons = mesh.getPolygons();
        // Each model vertex is projected at most once per frame, even if many faces share it.
        Point2f[] projected = new Point2f[vertices.size()];
        for (int i = 0; i < vertices.size(); i++) {
            Vector3f vertex = vertices.get(i);
            projected[i] = projectVertex(modelViewProjectionMatrix,
                    new javax.vecmath.Vector3f(vertex.x, vertex.y, vertex.z), width, height);
        }
        final int nPolygons = polygons.size();
        for (int polygonInd = 0; polygonInd < nPolygons; ++polygonInd) {
            var indices = polygons.get(polygonInd).getVertexIndices();
            final int nVerticesInPolygon = indices.size();

            for (int vertexInPolygonInd = 1; vertexInPolygonInd < nVerticesInPolygon; ++vertexInPolygonInd) {
                Point2f previous = projected[indices.get(vertexInPolygonInd - 1)];
                Point2f current = projected[indices.get(vertexInPolygonInd)];
                if (previous == null || current == null) continue;
                graphicsContext.strokeLine(
                        previous.x, previous.y, current.x, current.y);
            }

            Point2f last = projected[indices.get(nVerticesInPolygon - 1)];
            Point2f first = projected[indices.get(0)];
            if (last != null && first != null) graphicsContext.strokeLine(last.x, last.y, first.x, first.y);
        }
    }

    // Guard undefined projections without throwing from the UI render loop.
    // Edges crossing the camera plane still require full clipping in the rasterizer.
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
