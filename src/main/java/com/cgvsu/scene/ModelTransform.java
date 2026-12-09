package com.cgvsu.scene;

import com.cgvsu.model.Model;
import com.cgvsu.model.Polygon;
import com.cgvsu.render_engine.GraphicConveyor;

import javax.vecmath.Matrix3f;
import javax.vecmath.Matrix4f;
import javax.vecmath.SingularMatrixException;
import javax.vecmath.Vector3f;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Per-document local-to-world transform. Angles are radians; M = T * Rz * Ry * Rx * S.
 */
public final class ModelTransform {
    private Vector3f scale = new Vector3f(1, 1, 1);
    private Vector3f rotation = new Vector3f();
    private Vector3f translation = new Vector3f();

    public Vector3f getScale() {
        return new Vector3f(scale);
    }

    public Vector3f getRotation() {
        return new Vector3f(rotation);
    }

    public Vector3f getTranslation() {
        return new Vector3f(translation);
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
        Matrix3f linear = new Matrix3f();
        matrix.getRotationScale(linear);
        boolean mirrored = linear.determinant() < 0;
        List<com.cgvsu.math.Vector3f> normals = new ArrayList<>(model.getNormalCount());
        try {
            linear.invert();
            linear.transpose();
            for (var normal : model.getNormals()) {
                Vector3f transformed = new Vector3f(normal.x, normal.y, normal.z);
                linear.transform(transformed);
                double length = Math.sqrt((double) transformed.x * transformed.x
                        + (double) transformed.y * transformed.y + (double) transformed.z * transformed.z);
                if (!Double.isFinite(length)) throw new IllegalArgumentException("Transformed normal is not finite.");
                normals.add(new com.cgvsu.math.Vector3f(
                        length == 0 ? 0 : (float) (transformed.x / length),
                        length == 0 ? 0 : (float) (transformed.y / length),
                        length == 0 ? 0 : (float) (transformed.z / length)));
            }
        } catch (SingularMatrixException collapsed) {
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
        scale.set(1, 1, 1);
        rotation.set(0, 0, 0);
        translation.set(0, 0, 0);
    }

    private static Vector3f copyFinite(Vector3f value) {
        if (value == null || !Float.isFinite(value.x) || !Float.isFinite(value.y) || !Float.isFinite(value.z)) {
            throw new IllegalArgumentException("Transform coordinates must be finite.");
        }
        return new Vector3f(value);
    }
}
