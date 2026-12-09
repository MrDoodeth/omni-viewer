package com.cgvsu.render_engine;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.render_engine.raster_tri.RasterVertex;
import javafx.scene.paint.Color;

import javax.vecmath.Point2f;
import javax.vecmath.Point3f;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Compatibility triangle payload. Position/normal lists are world-space; copies own their mutable points.
 */
public class PolyData {
    private List<Point3f> points;
    private List<Point3f> normals;
    private List<Point3f> pointsABC;
    private List<Point2f> pointsTextures;
    private List<Color> colors;
    private List<Double> reciprocalW = List.of(1.0, 1.0, 1.0);
    private List<Integer> order = new ArrayList<>(List.of(0, 1, 2));
    private Texture texture;
    private int mode;

    public PolyData(List<Point3f> points) {
        this.points = copy3(points);
    }

    public void setNormals(List<Point3f> value) {
        normals = copy3(value);
    }

    public void setPointsABC(List<Point3f> value) {
        pointsABC = copy3(value);
    }

    public void setPointsTextures(List<Point2f> value) {
        pointsTextures = copy2(value);
    }

    public void setColors(List<Color> value) {
        colors = new ArrayList<>(value);
    }

    public void setReciprocalW(List<Double> value) {
        reciprocalW = List.copyOf(value);
    }

    public void setTexture(Texture value) {
        texture = value;
    }

    public Texture getTexture() {
        return texture;
    }

    public void setMode(int value) {
        mode = value;
    }

    public int getMode() {
        return mode;
    }

    public List<Integer> getOrder() {
        return List.copyOf(order);
    }

    public void setOrder(List<Integer> value) {
        order = new ArrayList<>(value);
    }

    public void swapOrder(int a, int b) {
        Collections.swap(order, a, b);
    }

    public Point3f getPoint(int i) {
        return points.get(order.get(i));
    }

    public Point3f getNormal(int i) {
        return normals == null ? new Point3f() : normals.get(order.get(i));
    }

    public Point3f getPointABC(int i) {
        return pointsABC == null ? new Point3f() : pointsABC.get(order.get(i));
    }

    public Point2f getPointTexture(int i) {
        return pointsTextures == null ? null : pointsTextures.get(order.get(i));
    }

    public Color getColor(int i) {
        return colors == null ? Color.WHITE : colors.get(order.get(i));
    }

    public List<Point3f> getPoints() {
        return ordered(points);
    }

    public List<Point3f> getNormals() {
        return ordered(normals);
    }

    public List<Point3f> getPointsABC() {
        return ordered(pointsABC);
    }

    public List<Point2f> getPointsTextures() {
        return ordered(pointsTextures);
    }

    public List<Color> getColors() {
        return ordered(colors);
    }

    private <T> List<T> ordered(List<T> values) {
        return values == null ? null : order.stream().map(values::get).toList();
    }

    public PolyData copy() {
        var result = new PolyData(points);
        result.setNormals(normals);
        result.setPointsABC(pointsABC);
        result.setPointsTextures(pointsTextures);
        if (colors != null) result.setColors(colors);
        result.setOrder(order);
        result.setReciprocalW(reciprocalW);
        result.setTexture(texture);
        result.setMode(mode);
        return result;
    }

    public void swapPoint(Point3f point, Point2f uv, Point3f normal, Color color, int corner) {
        int index = order.get(corner);
        points.set(index, new Point3f(point));
        if (pointsTextures != null) pointsTextures.set(index, new Point2f(uv));
        if (normals != null) normals.set(index, new Point3f(normal));
        if (colors != null) colors.set(index, color);
    }

    public void swapPoint(Point3f point, Point2f uv, Point3f normal, Color color, Point3f position, int corner) {
        swapPoint(point, uv, normal, color, corner);
        if (pointsABC != null) pointsABC.set(order.get(corner), new Point3f(position));
    }

    public RasterVertex vertex(int corner) {
        var point = getPoint(corner);
        var position = getPointABC(corner);
        var normal = getNormal(corner);
        var uv = getPointTexture(corner);
        return new RasterVertex(point.x, point.y, point.z, reciprocalW.get(order.get(corner)),
                new Vector3f(position.x, position.y, position.z), new Vector3f(normal.x, normal.y, normal.z),
                uv == null ? null : new Vector2f(uv.x, uv.y));
    }

    private static List<Point3f> copy3(List<Point3f> values) {
        return values == null ? null : values.stream().map(Point3f::new).collect(Collectors.toCollection(ArrayList::new));
    }

    private static List<Point2f> copy2(List<Point2f> values) {
        return values == null ? null : values.stream().map(Point2f::new).collect(Collectors.toCollection(ArrayList::new));
    }
}
