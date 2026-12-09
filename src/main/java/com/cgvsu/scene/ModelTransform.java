package com.cgvsu.scene;

import com.cgvsu.model.Model;
import com.cgvsu.model.Polygon;
import com.cgvsu.render_engine.GraphicConveyor;

import com.cgvsu.math.Matrix3f;
import com.cgvsu.math.Matrix4f;
import com.cgvsu.math.Vector3f;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Per-document local-to-world transform. Angles are radians; M = T * Rz * Ry * Rx * S.
 */
public final class ModelTransform {
    private Vector3f scale = new Vector3f(1, 1, 1);
    private Vector3f rotation = Vector3f.zero();
    private Vector3f translation = Vector3f.zero();

    public Vector3f getScale() {
        return scale;
    }

    public Vector3f getRotation() {
        return rotation;
    }

    public Vector3f getTranslation() {
        return translation;
    }

    public void setScale(Vector3f value) {
        scale = copyFinite(value);
    }

    public void setRotation(Vector3f value) {
        rotation = copyFinite(value);
    }

    public void setTranslation(Vector3f value) {
        translation = copyFinite(value);
    }

    public Matrix4f toMatrix() {
        return GraphicConveyor.rotateScaleTranslate(scale, rotation, translation);
    }

    /**
     * Detached export geometry: transforms are baked in, the displayed model is not changed.
     */
    public Model applyTo(Model model) {
        Matrix4f matrix = toMatrix();
        List<com.cgvsu.math.Vector3f> vertices = new ArrayList<>(model.getVertexCount());
        for (var vertex : model.getVertices()) {
            Vector3f transformed = GraphicConveyor.multiplyMatrix4ByVector3(matrix,
                    new Vector3f(vertex.x, vertex.y, vertex.z));
            vertices.add(new com.cgvsu.math.Vector3f(transformed.x, transformed.y, transformed.z));
        }
        Matrix3f linear = new Matrix3f(
                matrix.at(0, 0), matrix.at(0, 1), matrix.at(0, 2),
                matrix.at(1, 0), matrix.at(1, 1), matrix.at(1, 2),
                matrix.at(2, 0), matrix.at(2, 1), matrix.at(2, 2)
        );
        boolean mirrored = linear.det() < 0;
        List<com.cgvsu.math.Vector3f> normals = new ArrayList<>(model.getNormalCount());
        try {
            linear = new Matrix3f(linear.inverted().transpose());
            for (Vector3f normal : model.getNormals()) {
                Vector3f transformed = linear.multiply(normal);
                double length = Math.sqrt((double) transformed.x * transformed.x
                        + (double) transformed.y * transformed.y + (double) transformed.z * transformed.z);
                if (!Double.isFinite(length)) throw new IllegalArgumentException("Transformed normal is not finite.");
                normals.add(new com.cgvsu.math.Vector3f(
                        length == 0 ? 0 : (float) (transformed.x / length),
                        length == 0 ? 0 : (float) (transformed.y / length),
                        length == 0 ? 0 : (float) (transformed.z / length)));
            }
        } catch (ArithmeticException collapsed) {
            normals = List.of(); // A zero scale has no inverse normal transform.
        }
        List<Polygon> polygons = new ArrayList<>();
        for (var polygon : model.getPolygons()) {
            polygons.add(new Polygon(ordered(polygon.getVertexIndices(), mirrored),
                    ordered(polygon.getTextureVertexIndices(), mirrored),
                    normals.isEmpty() ? List.of() : ordered(polygon.getNormalIndices(), mirrored)));
        }
        return new Model(vertices, model.getTextureVertices(), normals, polygons);
    }

    private static List<Integer> ordered(List<Integer> indices, boolean reverse) {
        if (!reverse) return indices;
        List<Integer> result = new ArrayList<>(indices);
        Collections.reverse(result);
        return result;
    }

    public void reset() {
        scale = new Vector3f(1, 1, 1);
        rotation = Vector3f.zero();
        translation = Vector3f.zero();
    }

    private static Vector3f copyFinite(Vector3f value) {
        if (value == null || !Float.isFinite(value.x) || !Float.isFinite(value.y) || !Float.isFinite(value.z)) {
            throw new IllegalArgumentException("Transform coordinates must be finite.");
        }
        return new Vector3f(value);
    }
}
