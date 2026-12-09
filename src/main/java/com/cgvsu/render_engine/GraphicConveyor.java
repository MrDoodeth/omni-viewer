package com.cgvsu.render_engine;

import javax.vecmath.*;

public class GraphicConveyor {

    /**
     * Column vectors: local -> world is T * Rz * Ry * Rx * S.
     */
    public static Matrix4f rotateScaleTranslate() {
        return rotateScaleTranslate(new Vector3f(1, 1, 1), new Vector3f(), new Vector3f());
    }

    /**
     * Angles are in radians; rotation matrices follow chapter 3 of CGBook 1.7.
     * Rotation order is X, then Y, then Z; translation is applied last.
     * Input vectors are never modified. Zero scale is allowed (a collapsed model).
     */
    public static Matrix4f rotateScaleTranslate(Vector3f scale, Vector3f rotation, Vector3f translation) {
        requireFinite(scale, "Scale");
        requireFinite(rotation, "Rotation");
        requireFinite(translation, "Translation");
        float cx = (float) Math.cos(rotation.x), sx = (float) Math.sin(rotation.x);
        float cy = (float) Math.cos(rotation.y), sy = (float) Math.sin(rotation.y);
        float cz = (float) Math.cos(rotation.z), sz = (float) Math.sin(rotation.z);
        Matrix4f result = new Matrix4f(new float[]{
                1, 0, 0, translation.x,
                0, 1, 0, translation.y,
                0, 0, 1, translation.z,
                0, 0, 0, 1});
        result.mul(new Matrix4f(new float[]{
                cz, sz, 0, 0,
                -sz, cz, 0, 0,
                0, 0, 1, 0,
                0, 0, 0, 1}));
        result.mul(new Matrix4f(new float[]{
                cy, 0, sy, 0,
                0, 1, 0, 0,
                -sy, 0, cy, 0,
                0, 0, 0, 1}));
        result.mul(new Matrix4f(new float[]{
                1, 0, 0, 0,
                0, cx, sx, 0,
                0, -sx, cx, 0,
                0, 0, 0, 1}));
        result.mul(new Matrix4f(new float[]{
                scale.x, 0, 0, 0,
                0, scale.y, 0, 0,
                0, 0, scale.z, 0,
                0, 0, 0, 1}));
        return result;
    }

    public static Matrix4f lookAt(Vector3f eye, Vector3f target) {
        return lookAt(eye, target, new Vector3f(0F, 1.0F, 0F));
    }

    public static Matrix4f lookAt(Vector3f eye, Vector3f target, Vector3f up) {
        requireFinite(eye, "Eye");
        requireFinite(target, "Target");
        requireFinite(up, "Up");
        Vector3f resultX = new Vector3f();
        Vector3f resultY = new Vector3f();
        Vector3f resultZ = new Vector3f();

        resultZ.sub(target, eye);
        if (resultZ.lengthSquared() == 0) throw new IllegalArgumentException("Eye and target must differ.");
        resultZ.normalize();
        Vector3f normalizedUp = new Vector3f(up);
        if (normalizedUp.lengthSquared() == 0) throw new IllegalArgumentException("Up must be nonzero.");
        normalizedUp.normalize();
        resultX.cross(normalizedUp, resultZ);
        if (resultX.lengthSquared() < 1e-12f)
            throw new IllegalArgumentException("Up must not be parallel to the view direction.");
        resultY.cross(resultZ, resultX);

        resultX.normalize();
        resultY.normalize();
        resultZ.normalize();

        float[] matrix = new float[]{
                resultX.x, resultX.y, resultX.z, -resultX.dot(eye),
                resultY.x, resultY.y, resultY.z, -resultY.dot(eye),
                resultZ.x, resultZ.y, resultZ.z, -resultZ.dot(eye),
                0, 0, 0, 1};
        return new Matrix4f(matrix);
    }

    /**
     * Full vertical FOV in radians, aspect = width / height, forward = +Z, NDC depth [-1, 1].
     * The book uses a half horizontal FOV; this equivalent convention preserves the existing camera API.
     */
    public static Matrix4f perspective(
            final float fov,
            final float aspectRatio,
            final float nearPlane,
            final float farPlane) {
        if (!Float.isFinite(fov) || fov <= 0 || fov >= Math.PI
                || !Float.isFinite(aspectRatio) || aspectRatio <= 0
                || !Float.isFinite(nearPlane) || !Float.isFinite(farPlane)
                || nearPlane <= 0 || farPlane <= nearPlane) {
            throw new IllegalArgumentException("Invalid perspective parameters.");
        }
        Matrix4f result = new Matrix4f();
        float tangentMinusOnDegree = (float) (1.0F / (Math.tan(fov * 0.5F)));
        result.m00 = tangentMinusOnDegree / aspectRatio;
        result.m11 = tangentMinusOnDegree;
        result.m22 = (farPlane + nearPlane) / (farPlane - nearPlane);
        result.m32 = 1.0F;
        result.m23 = 2 * (nearPlane * farPlane) / (nearPlane - farPlane);
        return result;
    }

    public static Vector3f multiplyMatrix4ByVector3(final Matrix4f matrix, final Vector3f vertex) {
        requireFinite(vertex, "Vertex");
        Vector4f result = new Vector4f(vertex.x, vertex.y, vertex.z, 1);
        matrix.transform(result);
        if (!Float.isFinite(result.w) || result.w == 0) {
            throw new IllegalArgumentException("Cannot divide by a zero or non-finite homogeneous coordinate.");
        }
        Vector3f point = new Vector3f(result.x / result.w, result.y / result.w, result.z / result.w);
        requireFinite(point, "Transformed vertex");
        return point;
    }

    private static void requireFinite(Vector3f vector, String name) {
        if (vector == null || !Float.isFinite(vector.x) || !Float.isFinite(vector.y) || !Float.isFinite(vector.z)) {
            throw new IllegalArgumentException(name + " must have finite coordinates.");
        }
    }

    public static Point3f vertexToPoint3(final Vector3f vertex, final int width, final int height) {
        return new Point3f((vertex.x + 1) * (width - 1) / 2.0F, (1 - vertex.y) * (height - 1) / 2.0F, vertex.z);
    }

    public static Point2f vertexToPoint(final Vector3f vertex, final int width, final int height) {
        return new Point2f((vertex.x + 1) * (width - 1) / 2.0F, (1 - vertex.y) * (height - 1) / 2.0F);
    }

    public static Point2f Point3ToPoint2(final Vector3f point) {
        return new Point2f(point.x, point.y);
    }

    public static Point2f vertex2ToPoint2(final com.cgvsu.math.Vector2f vertex) {
        if (vertex == null) {
            return null;
        }
        return new Point2f(vertex.x, vertex.y);
    }

    public static Point3f vertexToPoint3(final Vector3f vertex) {
        return new Point3f(vertex.x, vertex.y, vertex.z);
    }

    public static Vector3f pointToVertex3(final Point3f point) {
        return new Vector3f(point.x, point.y, point.z);
    }
}
