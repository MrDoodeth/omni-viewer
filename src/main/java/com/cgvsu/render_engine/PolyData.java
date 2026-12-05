package com.cgvsu.render_engine;

import com.cgvsu.math.Vector3f;
import javafx.scene.paint.Color;

import javax.vecmath.Point2f;
import javax.vecmath.Point3f;
import java.util.ArrayList;
import java.util.List;

public class PolyData {
    private List<Point3f> points;
    private List<Vector3f> normals;
    private List<Point2f> pointsTextures;
    private List<Color> colors;
    private Texture texture;
    public PolyData(List<Point3f> points) {
        this.points = points;
    }
    public void setNormals(List<Vector3f> normals) {
        this.normals = normals;
    }
    public void setPointsTextures(List<Point2f> pointsTextures) {
        this.pointsTextures = pointsTextures;
    }
    public void setColors(List<Color> colors) {
        this.colors = colors;
    }
    public List<Point3f> getPoints() {
        return points;
    }
    public List<Vector3f> getNormals() {
        return normals;
    }
    public List<Point2f> getPointsTextures() {
        return pointsTextures;
    }
    public List<Color> getColors() {
        return colors;
    }
    public Texture getTexture() {
        return texture;
    }
    public void setTexture(Texture texture) {
        this.texture = texture;
    }
}
