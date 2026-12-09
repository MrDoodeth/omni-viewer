package com.cgvsu.render_engine;

import com.cgvsu.math.Vector3f;

import javax.vecmath.Matrix4f;

/**
 * Direction of inverse-transpose(M) * n; translation never affects normals.
 */
public final class NormalTransform {
    private final double[] cofactor;
    private final double sign;

    public NormalTransform(Matrix4f matrix) {
        double a = matrix.m00, b = matrix.m01, c = matrix.m02;
        double d = matrix.m10, e = matrix.m11, f = matrix.m12;
        double g = matrix.m20, h = matrix.m21, i = matrix.m22;
        cofactor = new double[]{e * i - f * h, f * g - d * i, d * h - e * g,
                c * h - b * i, a * i - c * g, b * g - a * h,
                b * f - c * e, c * d - a * f, a * e - b * d};
        double determinant = a * cofactor[0] + b * cofactor[1] + c * cofactor[2];
        sign = Double.isFinite(determinant) ? Math.signum(determinant) : 0;
    }

    public Vector3f apply(Vector3f normal) {
        // A collapsed model has no inverse normal matrix: use ambient light instead of NaN.
        if (sign == 0) return new Vector3f(0, 0, 0);
        double x = sign * (cofactor[0] * normal.x + cofactor[1] * normal.y + cofactor[2] * normal.z);
        double y = sign * (cofactor[3] * normal.x + cofactor[4] * normal.y + cofactor[5] * normal.z);
        double z = sign * (cofactor[6] * normal.x + cofactor[7] * normal.y + cofactor[8] * normal.z);
        double length = Math.hypot(Math.hypot(x, y), z);
        return length == 0 || !Double.isFinite(length) ? new Vector3f(0, 0, 0)
                : new Vector3f((float) (x / length), (float) (y / length), (float) (z / length));
    }
}
