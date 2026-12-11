package com.cgvsu.math;

import java.util.Arrays;
import java.util.Objects;

import static com.cgvsu.math.Const.EPS;

public class Matrix {
    public final int rows, cols;
    private final double[][] values;

    public Matrix(double[][] values) {
        this.rows = values.length;
        this.cols = values[0].length;
        this.values = new double[rows][cols];
        for (int y = 0; y < rows; y++) {
            System.arraycopy(values[y], 0, this.values[y], 0, cols);
        }
    }

    public double at(int y, int x) {
        return values[y][x];
    }

    public static Matrix zero(int size) {
        double[][] values = new double[size][size];
        for (int y = 0; y < size; y++) {
            Arrays.fill(values[y], 0);
        }
        return new Matrix(values);
    }

    public static Matrix identity(int size) {
        double[][] values = new double[size][size];
        for (int y = 0; y < size; y++) {
            Arrays.fill(values[y], 0);
        }
        for (int y = 0; y < size; y++) {
            values[y][y] = 1;
        }
        return new Matrix(values);
    }

    public Matrix transpose() {
        double[][] values = new double[this.cols][this.rows];
        for (int y = 0; y < this.rows; y++) {
            for (int x = 0; x < this.cols; x++) {
                values[x][y] = this.values[y][x];
            }
        }
        return new Matrix(values);
    }

    private Vector getRowAsVector(int y) {
        return new Vector(this.values[y]);
    }

    private Vector getColumnAsVector(int x) {
        double[] values = new double[this.rows];
        for (int y = 0; y < this.rows; y++) {
            values[y] = this.values[y][x];
        }
        return new Vector(values);
    }

    public Matrix multiply(Matrix other) {
        if (this.cols != other.rows) {
            throw new MatrixMathException(
                    "Количество столбцов в первой матрице должно совпадать с количеством строк во второй"
            );
        }
        double[][] values = new double[this.rows][other.cols];
        for (int y = 0; y < values.length; y++) {
            for (int x = 0; x < values[0].length; x++) {
                values[y][x] = this.getRowAsVector(y).dot(other.getColumnAsVector(x));
            }
        }
        return new Matrix(values);
    }

    public Vector multiply(Vector other) {
        if (this.cols != other.size) {
            throw new MatrixMathException(
                    "Вектор имеет размерность, отличную от количества столбцов матрицы"
            );
        }
        double[] values = new double[this.rows];
        for (int y = 0; y < this.rows; y++) {
            values[y] = this.getRowAsVector(y).dot(other);
        }
        return new Vector(values);
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        Matrix matrix = (Matrix) o;
        return rows == matrix.rows && cols == matrix.cols &&
                Objects.deepEquals(values, matrix.values);
    }

    public boolean approxEquals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        Matrix matrix = (Matrix) o;
        if (rows != matrix.rows || cols != matrix.cols) return false;
        for (int y = 0; y < this.rows; y++) {
            for (int x = 0; x < this.cols; x++) {
                if (Math.abs(this.at(y, x) - matrix.at(y, x)) > EPS) return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        return Objects.hash(rows, cols, Arrays.deepHashCode(values));
    }
}
