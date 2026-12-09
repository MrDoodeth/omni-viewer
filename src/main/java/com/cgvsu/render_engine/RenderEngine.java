package com.cgvsu.render_engine;

import com.cgvsu.model.Model;
import javafx.scene.canvas.GraphicsContext;

import com.cgvsu.math.Matrix4f;
import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.math.Vector4f;

import static com.cgvsu.render_engine.GraphicConveyor.rotateScaleTranslate;
import static com.cgvsu.render_engine.GraphicConveyor.vertexToPoint;

public class RenderEngine {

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
        Matrix4f modelViewProjectionMatrix = new Matrix4f(camera.getProjectionMatrix())
                .multiply(camera.getViewMatrix())
                .multiply(modelMatrix);
        render(graphicsContext, mesh, modelViewProjectionMatrix, width, height);
    }

    /**
     * Renders the model from the same immutable projection context used for picking.
     */
    public static void render(GraphicsContext graphicsContext, ViewportFrame frame) {
        if (frame.model() == null) return;
        render(graphicsContext, frame.model(), frame.modelViewProjection(), (int) frame.width(), (int) frame.height());
    }

    private static void render(GraphicsContext graphicsContext, Model mesh, Matrix4f modelViewProjectionMatrix,
                               int width, int height) {
        if (width <= 0 || height <= 0) return;

        // Read detached collections once per render, never once per polygon corner.
        var vertices = mesh.getVertices();
        var polygons = mesh.getPolygons();
        // Each model vertex is projected at most once per frame, even if many faces share it.
        Vector2f[] projected = new Vector2f[vertices.size()];
        for (int i = 0; i < vertices.size(); i++) {
            Vector3f vertex = vertices.get(i);
            projected[i] = projectVertex(modelViewProjectionMatrix,
                    vertex, width, height);
        }
        final int nPolygons = polygons.size();
        for (int polygonInd = 0; polygonInd < nPolygons; ++polygonInd) {
            var indices = polygons.get(polygonInd).getVertexIndices();
            final int nVerticesInPolygon = indices.size();

            for (int vertexInPolygonInd = 1; vertexInPolygonInd < nVerticesInPolygon; ++vertexInPolygonInd) {
                Vector2f previous = projected[indices.get(vertexInPolygonInd - 1)];
                Vector2f current = projected[indices.get(vertexInPolygonInd)];
                if (previous == null || current == null) continue;
                graphicsContext.strokeLine(
                        previous.x, previous.y, current.x, current.y);
            }

            Vector2f last = projected[indices.get(nVerticesInPolygon - 1)];
            Vector2f first = projected[indices.getFirst()];
            if (last != null && first != null) graphicsContext.strokeLine(last.x, last.y, first.x, first.y);
        }
    }

    // Guard undefined projections without throwing from the UI render loop.
    // Edges crossing the camera plane still require full clipping in the rasterizer.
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
