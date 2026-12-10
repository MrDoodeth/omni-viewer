package com.cgvsu.render_engine;

import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;
import com.cgvsu.render_engine.raster_tri.RasterVertex;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Compatibility triangle payload. World-space attributes use immutable native vectors.
 */
public class PolyData {
    private final List<Vector3f> points;
    private List<Vector3f> normals;
    private List<Vector3f> pointsABC;
    private List<Vector2f> pointsTextures;
    private List<Color> colors;
    private List<Double> reciprocalW = List.of(1.0, 1.0, 1.0);
    private List<Integer> order = new ArrayList<>(List.of(0, 1, 2));
    private Texture texture;
    private int mode;

    public PolyData(List<Vector3f> points) {
        this.points = copy(points);
    }

    public void setNormals(List<Vector3f> value) {
        normals = copy(value);
    }

    public void setPointsABC(List<Vector3f> value) {
        pointsABC = copy(value);
    }

    public void setPointsTextures(List<Vector2f> value) {
        pointsTextures = copy(value);
    }

    public void setColors(List<Color> value) {
        colors = copy(value);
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

    public Vector3f getPoint(int i) {
        return points.get(order.get(i));
    }

    public Vector3f getNormal(int i) {
        return normals == null ? Vector3f.zero() : normals.get(order.get(i));
    }

    public Vector3f getPointABC(int i) {
        return pointsABC == null ? Vector3f.zero() : pointsABC.get(order.get(i));
    }

    public Vector2f getPointTexture(int i) {
        return pointsTextures == null ? null : pointsTextures.get(order.get(i));
    }

    public Color getColor(int i) {
        return colors == null ? Color.WHITE : colors.get(order.get(i));
    }

    public List<Vector3f> getPoints() {
        return ordered(points);
    }

    public List<Vector3f> getNormals() {
        return ordered(normals);
    }

    public List<Vector3f> getPointsABC() {
        return ordered(pointsABC);
    }

    public List<Vector2f> getPointsTextures() {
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
        result.setColors(colors);
        result.setOrder(order);
        result.setReciprocalW(reciprocalW);
        result.setTexture(texture);
        result.setMode(mode);
        return result;
    }

    public void swapPoint(Vector3f point, Vector2f uv, Vector3f normal, Color color, int corner) {
        int index = order.get(corner);
        points.set(index, point);
        if (pointsTextures != null) pointsTextures.set(index, uv);
        if (normals != null) normals.set(index, normal);
        if (colors != null) colors.set(index, color);
    }

    public void swapPoint(Vector3f point, Vector2f uv, Vector3f normal, Color color, Vector3f position, int corner) {
        swapPoint(point, uv, normal, color, corner);
        if (pointsABC != null) pointsABC.set(order.get(corner), position);
    }

    public RasterVertex vertex(int corner) {
        var point = getPoint(corner);
        return new RasterVertex(point.x, point.y, point.z, reciprocalW.get(order.get(corner)),
                getPointABC(corner), getNormal(corner), getPointTexture(corner));
    }

    private static <T> List<T> copy(List<T> values) {
        return values == null ? null : new ArrayList<>(values);
    }
}
