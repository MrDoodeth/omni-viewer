package com.cgvsu.render_engine;

import com.cgvsu.math.Matrix4f;
import com.cgvsu.math.Vector2f;
import com.cgvsu.math.Vector3f;

public class GraphicConveyor {

    /**
     * Column vectors: local -> world is T * Rz * Ry * Rx * S.
     */
    public static Matrix4f rotateScaleTranslate() {
        return rotateScaleTranslate(new Vector3f(1, 1, 1), Vector3f.zero(), Vector3f.zero());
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
        Matrix4f translationMatrix = new Matrix4f(
                1, 0, 0, translation.x,
                0, 1, 0, translation.y,
                0, 0, 1, translation.z,
                0, 0, 0, 1
        );
        Matrix4f rotationMatrixZ = new Matrix4f(
                cz, sz, 0, 0,
                -sz, cz, 0, 0,
                0, 0, 1, 0,
                0, 0, 0, 1
        );
        Matrix4f rotationMatrixY = new Matrix4f(
                cy, 0, sy, 0,
                0, 1, 0, 0,
                -sy, 0, cy, 0,
                0, 0, 0, 1
        );
        Matrix4f rotationMatrixX = new Matrix4f(
                1, 0, 0, 0,
                0, cx, sx, 0,
                0, -sx, cx, 0,
                0, 0, 0, 1
        );
        Matrix4f scaleMatrix = new Matrix4f(
                scale.x, 0, 0, 0,
                0, scale.y, 0, 0,
                0, 0, scale.z, 0,
                0, 0, 0, 1
        );
        return translationMatrix
                .multiply(rotationMatrixZ)
                .multiply(rotationMatrixY)
                .multiply(rotationMatrixX)
                .multiply(scaleMatrix);
    }

    public static Matrix4f lookAt(Vector3f eye, Vector3f target) {
        return lookAt(eye, target, new Vector3f(0F, 1.0F, 0F));
    }

    public static Matrix4f lookAt(Vector3f eye, Vector3f target, Vector3f up) {
        requireFinite(eye, "Eye");
        requireFinite(target, "Target");
        requireFinite(up, "Up");
        Vector3f resultZ = target.subtract(eye);
        if (resultZ.lengthSquared() == 0) {
            throw new IllegalArgumentException("Eye and target must differ.");
        }
        resultZ = resultZ.normalize();
        if (up.lengthSquared() == 0) {
            throw new IllegalArgumentException("Up must be nonzero.");
        }
        Vector3f normalizedUp = up.normalize();
        Vector3f resultX = normalizedUp.cross(resultZ);
        if (resultX.lengthSquared() < 1e-12f)
            throw new IllegalArgumentException("Up must not be parallel to the view direction.");
        Vector3f resultY = resultZ.cross(resultX);

        resultX = resultX.normalize();
        resultY = resultY.normalize();
        resultZ = resultZ.normalize();

        return new Matrix4f(
                resultX.x, resultX.y, resultX.z, -resultX.dot(eye),
                resultY.x, resultY.y, resultY.z, -resultY.dot(eye),
                resultZ.x, resultZ.y, resultZ.z, -resultZ.dot(eye),
                0, 0, 0, 1
        );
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
        float tgA = (float) (1.0F / (Math.tan(fov * 0.5F)));
        float m00 = tgA / aspectRatio;
        float m22 = (farPlane + nearPlane) / (farPlane - nearPlane);
        float m23 = 2 * (nearPlane * farPlane) / (nearPlane - farPlane);
        float m32 = 1.0F;
        return new Matrix4f(
                m00, 0,   0,   0,
                0,   tgA, 0,   0,
                0,   0,   m22, m23,
                0,   0,   m32, 0
        );
    }

    public static Vector3f multiplyMatrix4ByVector3(final Matrix4f matrix, final Vector3f vertex) {
        requireFinite(vertex, "Vertex");
        Vector3f result = matrix.multiply(vertex);
        requireFinite(result, "Transformed vertex");
        return result;
    }

    public static void requireFinite(Vector3f vector, String name) {
        if (vector == null || !Float.isFinite(vector.x) || !Float.isFinite(vector.y) || !Float.isFinite(vector.z)) {
            throw new IllegalArgumentException(name + " must have finite coordinates.");
        }
    }

    public static Vector2f vertexToPoint(final Vector3f vertex, final int width, final int height) {
        return new Vector2f((vertex.x + 1) * (width - 1) / 2.0F, (1 - vertex.y) * (height - 1) / 2.0F);
    }

    public static Vector2f Point3ToPoint2(final Vector3f point) {
        return new Vector2f(point.x, point.y);
    }

    public static Vector2f vertex2ToPoint2(final Vector2f vertex) {
        if (vertex == null) {
            return null;
        }
        return vertex;
    }

    public static Vector3f vertexToPoint3(final Vector3f vertex) {
        return vertex;
    }

    public static Vector3f pointToVertex3(final Vector3f point) {
        return point;
    }
}
