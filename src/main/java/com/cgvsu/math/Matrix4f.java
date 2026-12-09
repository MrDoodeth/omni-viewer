package com.cgvsu.math;

public class Matrix4f extends Matrix {
    public Matrix4f(
            float m11, float m12, float m13, float m14,
            float m21, float m22, float m23, float m24,
            float m31, float m32, float m33, float m34,
            float m41, float m42, float m43, float m44
    ) {
        super(new float[][] {
                {m11, m12, m13, m14},
                {m21, m22, m23, m24},
                {m31, m32, m33, m34},
                {m41, m42, m43, m44}
        });
    }

    private Matrix4f(Matrix m) {
        if (m.rows != 4 || m.cols != 4) {
            throw new MatrixMathException("Ошибка при конвертации матрицы в матрицу 4х4");
        }
        this(
                m.at(0, 0), m.at(0, 1), m.at(0, 2), m.at(0, 3),
                m.at(1, 0), m.at(1, 1), m.at(1, 2), m.at(1, 3),
                m.at(2, 0), m.at(2, 1), m.at(2, 2), m.at(2, 3),
                m.at(3, 0), m.at(3, 1), m.at(3, 2), m.at(3, 3)
        );
    }

    public static Matrix4f zero() {
        return new Matrix4f(Matrix.zero(4));
    }

    public static Matrix4f identity() {
        return new Matrix4f(Matrix.identity(4));
    }

    public Matrix4f multiply(Matrix other) {
        if (other.rows != 4 || other.cols != 4) {
            throw new MatrixMathException(
                    "Можно умножить только матрицы 4х4"
            );
        }
        return new Matrix4f(super.multiply(other));
    }

    public Vector3f multiply(Vector3f other) {
        Vector v = super.multiply(new Vector(other.x, other.y, other.z, 1));
        v = v.divide(v.at(3));
        return new Vector3f(v.at(0), v.at(1), v.at(2));
    }
}
