package com.cgvsu.render_engine;

import com.cgvsu.math.Matrix3f;
import com.cgvsu.math.Matrix4f;
import com.cgvsu.math.Vector3f;

/**
 * Direction of inverse-transpose(M) * n; translation never affects normals.
 */
public final class NormalTransform {
    private final Matrix3f cofactors;
    private final double sign;

    public NormalTransform(Matrix4f matrix) {
        Matrix3f linear = matrix.linear();
        cofactors = linear.cofactorMatrix();
        double determinant = linear.det();
        sign = Double.isFinite(determinant) ? Math.signum(determinant) : 0;
    }

    public Vector3f apply(Vector3f normal) {
        if (sign == 0) return Vector3f.zero();
        Vector3f v = cofactors.multiply(normal).multiply(sign);
        double length = v.length();
        return length == 0 || !Double.isFinite(length) ? Vector3f.zero() : v.divide(length);
    }
}
