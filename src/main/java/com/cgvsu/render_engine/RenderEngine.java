package com.cgvsu.render_engine;

import java.util.ArrayList;

import com.cgvsu.math.Vector3f;
import javafx.scene.canvas.GraphicsContext;
import javax.vecmath.*;
import com.cgvsu.model.Model;
import static com.cgvsu.render_engine.GraphicConveyor.*;

public class RenderEngine {

    public static void render(
            final GraphicsContext graphicsContext,
            final Camera camera,
            final Model mesh,
            final int width,
            final int height)
    {
        render(graphicsContext, camera, mesh, rotateScaleTranslate(), width, height);
    }

    /** Renders local geometry using a column-vector model matrix, without changing the mesh. */
    public static void render(
            final GraphicsContext graphicsContext,
            final Camera camera,
            final Model mesh,
            final Matrix4f modelMatrix,
            final int width,
            final int height)
    {
        if (width <= 0 || height <= 0) return;
        Matrix4f viewMatrix = camera.getViewMatrix();
        Matrix4f projectionMatrix = camera.getProjectionMatrix();

        Matrix4f modelViewProjectionMatrix = new Matrix4f(projectionMatrix);
        modelViewProjectionMatrix.mul(viewMatrix);
        modelViewProjectionMatrix.mul(modelMatrix);

        // Read detached collections once per render, never once per polygon corner.
        var vertices = mesh.getVertices();
        var polygons = mesh.getPolygons();
        final int nPolygons = polygons.size();
        for (int polygonInd = 0; polygonInd < nPolygons; ++polygonInd) {
            var indices = polygons.get(polygonInd).getVertexIndices();
            final int nVerticesInPolygon = indices.size();

            ArrayList<Point2f> resultPoints = new ArrayList<>();
            for (int vertexInPolygonInd = 0; vertexInPolygonInd < nVerticesInPolygon; ++vertexInPolygonInd) {
                Vector3f vertex = vertices.get(indices.get(vertexInPolygonInd));

                javax.vecmath.Vector3f vertexVecmath = new javax.vecmath.Vector3f(vertex.x, vertex.y, vertex.z);

                Point2f resultPoint = projectVertex(modelViewProjectionMatrix, vertexVecmath, width, height);
                resultPoints.add(resultPoint);
            }

            for (int vertexInPolygonInd = 1; vertexInPolygonInd < nVerticesInPolygon; ++vertexInPolygonInd) {
                if (resultPoints.get(vertexInPolygonInd - 1) == null || resultPoints.get(vertexInPolygonInd) == null) continue;
                graphicsContext.strokeLine(
                        resultPoints.get(vertexInPolygonInd - 1).x,
                        resultPoints.get(vertexInPolygonInd - 1).y,
                        resultPoints.get(vertexInPolygonInd).x,
                        resultPoints.get(vertexInPolygonInd).y);
            }

            if (nVerticesInPolygon > 0 && resultPoints.get(nVerticesInPolygon - 1) != null && resultPoints.get(0) != null)
                graphicsContext.strokeLine(
                        resultPoints.get(nVerticesInPolygon - 1).x,
                        resultPoints.get(nVerticesInPolygon - 1).y,
                        resultPoints.get(0).x,
                        resultPoints.get(0).y);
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
