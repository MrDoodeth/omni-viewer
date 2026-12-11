package com.cgvsu.math;

public class Matrix3f extends Matrix {
    public Matrix3f(
            double m11, double m12, double m13,
            double m21, double m22, double m23,
            double m31, double m32, double m33
    ) {
        super(new double[][] {
                {m11, m12, m13},
                {m21, m22, m23},
                {m31, m32, m33}
        });
    }

    public Matrix3f(Matrix m) {
        if (m.rows != 3 || m.cols != 3) {
            throw new MatrixMathException("Ошибка при конвертации матрицы 3x3");
        }
        this(
                m.at(0, 0), m.at(0, 1), m.at(0, 2),
                m.at(1, 0), m.at(1, 1), m.at(1, 2),
                m.at(2, 0), m.at(2, 1), m.at(2, 2)
        );
    }

    public static Matrix3f zero() {
        return new Matrix3f(Matrix.zero(3));
    }

    public double det() {
        return (
                  this.at(0, 0) * this.at(1, 1) * this.at(2, 2)
                + this.at(0, 1) * this.at(1, 2) * this.at(2, 0)
                + this.at(0, 2) * this.at(1, 0) * this.at(2, 1)
                - this.at(0, 2) * this.at(1, 1) * this.at(2, 0)
                - this.at(0, 1) * this.at(1, 0) * this.at(2, 2)
                - this.at(0, 0) * this.at(1, 2) * this.at(2, 1)
        );
    }

    public Matrix3f inverted() {
        double det = this.det();
        if (det == 0) {
            throw new ArithmeticException("Обратной матрицы не существует");
        }
        return new Matrix3f(
                (this.at(1, 1) * this.at(2, 2) - this.at(1, 2) * this.at(2, 1)) / det,
                (this.at(0, 2) * this.at(2, 1) - this.at(0, 1) * this.at(2, 2)) / det,
                (this.at(0, 1) * this.at(1, 2) - this.at(0, 2) * this.at(1, 1)) / det,
                (this.at(1, 2) * this.at(2, 0) - this.at(1, 0) * this.at(2, 2)) / det,
                (this.at(0, 0) * this.at(2, 2) - this.at(0, 2) * this.at(2, 0)) / det,
                (this.at(0, 2) * this.at(1, 0) - this.at(0, 0) * this.at(1, 2)) / det,
                (this.at(1, 0) * this.at(2, 1) - this.at(1, 1) * this.at(2, 0)) / det,
                (this.at(0, 1) * this.at(2, 0) - this.at(0, 0) * this.at(2, 1)) / det,
                (this.at(0, 0) * this.at(1, 1) - this.at(0, 1) * this.at(1, 0)) / det
        );
    }

    public Matrix3f multiply(Matrix other) {
        if (other.rows != 3 || other.cols != 3) {
            throw new MatrixMathException(
                    "Можно умножить только матрицы 3х3"
            );
        }
        return new Matrix3f(super.multiply(other));
    }

    public Vector3f multiply(Vector3f other) {
        return new Vector3f(super.multiply(new Vector(other.x, other.y, other.z)));
    }
}
