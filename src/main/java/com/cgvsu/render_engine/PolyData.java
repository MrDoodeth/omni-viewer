package com.cgvsu.render_engine;

import com.cgvsu.math.Vector3f;
import com.cgvsu.render_engine.raster_tri.Point;
import javafx.scene.paint.Color;

import javax.vecmath.Point2f;
import javax.vecmath.Point3f;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

public class PolyData {
    private List<Point3f> pointsABC;
    private List<Point3f> points;
    private List<Point3f> normals;
    private List<Point2f> pointsTextures;
    private List<Color> colors;
    private List<Integer> order = new ArrayList<>();
    private Texture texture;
    private int mode;
    public PolyData(List<Point3f> points) {
        this.points = points;
        order.add(0);
        order.add(1);
        order.add(2);
    }
    public void setNormals(List<Point3f> normals) {
        this.normals = new ArrayList<Point3f>(List.of((Point3f) normals.get(0).clone(), (Point3f)normals.get(1).clone(), (Point3f)normals.get(2).clone()));
    }
    public void setPointsTextures(List<Point2f> pointsTextures) {
        this.pointsTextures = pointsTextures;
    }
    public void setColors(List<Color> colors) {
        this.colors = colors;
    }
    public List<Point3f> getPoints() {
        return new ArrayList<>(List.of(points.get(order.get(0)),points.get(order.get(1)),points.get(order.get(2))));
    }
    public List<Point3f> getNormals() {
        return new ArrayList<>(List.of(normals.get(order.get(0)),normals.get(order.get(1)),normals.get(order.get(2))));
    }
    public List<Point2f> getPointsTextures() {
        return new ArrayList<>(List.of(pointsTextures.get(order.get(0)),pointsTextures.get(order.get(1)), pointsTextures.get(order.get(2))));
    }
    public List<Color> getColors() {
        return new ArrayList<>(List.of(colors.get(order.get(0)),colors.get(order.get(1)),colors.get(order.get(2))));
    }
    public Texture getTexture() {
        return texture;
    }
    public void setTexture(Texture texture) {
        this.texture = texture;
    }
    public List<Integer> getOrder() {
        return order;
    }
    public void setOrder(List<Integer> order) {
        this.order = order;
    }
    public void swapOrder(int i, int j) {
        Collections.swap(order, i, j);
    }
    public Point3f getPoint(int i) {
        return points.get(order.get(i));
    }
    public Point3f getNormal(int i) {
        return normals.get(order.get(i));
    }
    public Point2f getPointTexture(int i) {
        return pointsTextures.get(order.get(i));
    }
    public Color getColor(int i) {
        return colors.get(order.get(i));
    }
    public PolyData copy(){
        PolyData p = new PolyData(points);
        p.setNormals(normals);
        p.setPointsTextures(new ArrayList<>(List.copyOf(pointsTextures)));
        p.setColors(new ArrayList<>(List.copyOf(colors)));
        p.setOrder(new ArrayList<>(List.copyOf(order)));
        p.setTexture(texture);
        p.setMode(mode);
        p.setPointsABC(new ArrayList<>(List.copyOf(pointsABC)));
        return p;
    }
    public void swapPoint(Point3f p , Point2f pTexture, Point3f pNormal, Color pColor, Point3f PointABC, int pOrder) {
        points.set(order.get(pOrder), p);
        pointsTextures.set(order.get(pOrder), pTexture);
        normals.set(order.get(pOrder), pNormal);
        colors.set(order.get(pOrder), pColor);
        pointsABC.set(order.get(pOrder), PointABC);
    }
    public void setMode(int mode) {
        this.mode = mode;
    }
    public int getMode() {
        return mode;
    }
    public void setPointsABC(List<Point3f> pointsABC) {
        this.pointsABC = pointsABC;
    }
    public List<Point3f> getPointsABC() {
        return new ArrayList<>(List.of(pointsABC.get(order.get(0)),pointsABC.get(order.get(1)),pointsABC.get(order.get(2))));
    }
    public Point3f getPointABC(int i) {
        return pointsABC.get(order.get(i));
    }
    @Override
    public String toString() {
        StringBuilder str = new StringBuilder();
        str.append("Texture points: ");
        for (Point2f p: getPointsTextures()){
            str.append(p.toString()).append(" ");
        }
        str.append("\nPoints: ");
        for (Point3f p: getPoints()){
            str.append(p.toString()).append(" ");
        }
        str.append("\n");
        return str.toString();
    }
}
