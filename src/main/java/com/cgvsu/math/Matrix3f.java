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

    public double getMinor(int excludedRow, int excludedCol) {
        int y1 = excludedRow == 0 ? 1 : 0;
        int y2 = excludedRow == 2 ? 1 : 2;
        int x1 = excludedCol == 0 ? 1 : 0;
        int x2 = excludedCol == 2 ? 1 : 2;

        return (
                  this.at(y1, x1) * this.at(y2, x2)
                - this.at(y2, x1) * this.at(y1, x2)
        );
    }

    public double getCofactor(int excludedRow, int excludedCol) {
        return Math.pow(-1, excludedRow + excludedCol) * getMinor(excludedRow, excludedCol);
    }

    public double det() {
        return (
                  this.at(0, 0) * this.getCofactor(0, 0)
                + this.at(0, 1) * this.getCofactor(0, 1)
                + this.at(0, 2) * this.getCofactor(0, 2)
        );
    }

    public Matrix3f cofactorMatrix() {
        return new Matrix3f(
                getCofactor(0, 0), getCofactor(0, 1), getCofactor(0, 2),
                getCofactor(1, 0), getCofactor(1, 1), getCofactor(1, 2),
                getCofactor(2, 0), getCofactor(2, 1), getCofactor(2, 2)
        );
    }

    public Matrix3f inverted() {
        double det = this.det();
        if (det == 0) throw new ArithmeticException("Обратной матрицы не существует");
        return cofactorMatrix()
                .transpose()
                .divideByScalar(det);
    }

    @Override
    public Matrix3f transpose() {
        return new Matrix3f(super.transpose());
    }

    @Override
    public Matrix3f multiply(Matrix other) {
        if (other.rows != 3 || other.cols != 3) {
            throw new MatrixMathException("Можно умножить только матрицы 3х3");
        }
        return new Matrix3f(super.multiply(other));
    }

    @Override
    public Matrix3f divideByScalar(double other) {
        return new Matrix3f(super.divideByScalar(other));
    }

    @Override
    public Vector3f multiply(Vector other) {
        return new Vector3f(super.multiply(other));
    }
}
