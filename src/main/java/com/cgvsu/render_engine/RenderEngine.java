package com.cgvsu.render_engine;

import java.util.ArrayList;
import java.util.List;

import com.cgvsu.math.Vector3f;
import com.cgvsu.model.TriangulatedModel;
import com.cgvsu.render_engine.raster_tri.Raster;
import javafx.scene.canvas.GraphicsContext;
import javax.vecmath.*;
import com.cgvsu.model.Model;
import javafx.scene.paint.Color;

import static com.cgvsu.render_engine.GraphicConveyor.*;

public class RenderEngine {
    private static final Raster raster = new Raster();
    private static final Color BLUE = Color.BLUE;
    private static final List<Point2f> defTexturePoints = new ArrayList<>(List.of(new Point2f(0,0), new Point2f(0,100-1), new Point2f(100-1,0)));
    private static final Texture defTexture = new Texture("/assets/def_texture_1.png");
    public static void render(
            final GraphicsContext graphicsContext,
            final Camera camera,
            List<TriangulatedModel> meshes,
            final int width,
            final int height)
    {
        Vector3f sun = new Vector3f(0,10000,10000);
        float[][] z_buffer = new float[width][height];
        for(int z = 0; z < width; z++){
            for(int x = 0; x < height; x++){
                z_buffer[z][x]=10;
            }
        }
        for(TriangulatedModel mesh : meshes){

            Matrix4f modelMatrix = rotateScaleTranslate();
            Matrix4f viewMatrix = camera.getViewMatrix();
            Matrix4f projectionMatrix = camera.getProjectionMatrix();

            Matrix4f modelViewProjectionMatrix = modelMatrix;
            modelViewProjectionMatrix.mul(viewMatrix);
            modelViewProjectionMatrix.mul(projectionMatrix);

            final int nPolygons = mesh.polygons.size();

            for (int polygonInd = 0; polygonInd < nPolygons; ++polygonInd) {
                final int nVerticesInPolygon = mesh.polygons.get(polygonInd).getVertexIndices().size();

                ArrayList<Point3f> resultPoints = new ArrayList<>();
                ArrayList<Point2f> resultPointsTextures = new ArrayList<>();
                for (int vertexInPolygonInd = 0; vertexInPolygonInd < nVerticesInPolygon; ++vertexInPolygonInd) {
                    Vector3f vertex = mesh.vertices.get(mesh.polygons.get(polygonInd).getVertexIndices().get(vertexInPolygonInd));
                    Point2f vertexTexture = null;
                    if (mesh.textureVertices.isEmpty()){
                        vertexTexture = defTexturePoints.get(vertexInPolygonInd);
                    } else{
                        vertexTexture = vertex2ToPoint2(mesh.textureVertices.get(mesh.polygons.get(polygonInd).getVertexIndices().get(vertexInPolygonInd)));
                    }
                    resultPointsTextures.add(vertexTexture);
                    javax.vecmath.Vector3f vertexVecmath = new javax.vecmath.Vector3f(vertex.x, vertex.y, vertex.z);
                    javax.vecmath.Vector3f vecNew = multiplyMatrix4ByVector3(modelViewProjectionMatrix, vertexVecmath);
                    //System.out.println(vecNew.z);
                    Point3f resultPoint = vertexToPoint3(vecNew, width, height);
                    resultPoints.add(resultPoint);
                }

                PolyData polyData = new PolyData(resultPoints);
                polyData.setColors(new ArrayList<>(List.of(BLUE, Color.RED, Color.GREEN)));
                polyData.setPointsTextures(resultPointsTextures);
                polyData.setTexture(defTexture);
                polyData.setNormals(mesh.getNormalsOfPolygon(polygonInd));
                if(polyInView(resultPoints)){
                    raster.drawTriangle(graphicsContext.getPixelWriter(), z_buffer, polyData, sun);
                }
        }


//            for (int vertexInPolygonInd = 1; vertexInPolygonInd < resultPoints.size(); ++vertexInPolygonInd) {
//                graphicsContext.strokeLine(
//                        resultPoints.get(vertexInPolygonInd - 1).x,
//                        resultPoints.get(vertexInPolygonInd - 1).y,
//                        resultPoints.get(vertexInPolygonInd).x,
//                        resultPoints.get(vertexInPolygonInd).y);
//            }
//
//            if (nVerticesInPolygon > 0)
//                graphicsContext.strokeLine(
//                        resultPoints.get(nVerticesInPolygon - 1).x,
//                        resultPoints.get(nVerticesInPolygon - 1).y,
//                        resultPoints.get(0).x,
//                        resultPoints.get(0).y);
        }
    }
    private static boolean polyInView(List<Point3f> point3fs){
        for(Point3f point3f : point3fs){
            if(point3f.z<1&&point3f.z>-1){
                return true;
            }
        }
        return false;
    }
}