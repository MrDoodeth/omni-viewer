package com.cgvsu.math;

import java.util.Arrays;
import java.util.Objects;

import static com.cgvsu.math.Const.EPS;

public class Vector {
    public final int size;
    private final double[] values;

    public Vector(double... values) {
        this.values = values.clone();
        this.size = this.values.length;
    }

    public static Vector zero(int size) {
        double[] values = new double[size];
        Arrays.fill(values, 0);
        return new Vector(values);
    }

    public static boolean checkFinite(Vector vector) {
        if (vector == null) return false;
        for (double v : vector.values) {
            if (!Double.isFinite(v)) return false;
        }
        return true;
    }

    public static void throwIfNonFinite(Vector vector, String name) {
        if (!Vector.checkFinite(vector)) {
            throw new InvalidVectorException(name + " must have finite coordinates.");
        }
    }

    public double at(int i) {
        return values[i];
    }

    public Vector add(Vector other) {
        if (this.size != other.size) {
            throw new VectorMathException("Векторы должны быть одной и того же размерности");
        }
        double[] result = new double[this.size];
        for (int i = 0; i < this.size; i++) {
            result[i] = this.at(i) + other.at(i);
        }
        return new Vector(result);
    }

    public Vector subtract(Vector other) {
        return this.add(other.multiply(-1));
    }

    public Vector multiply(double other) {
        double[] result = new double[this.size];
        for (int i = 0; i < this.size; i++) {
            result[i] = this.at(i) * other;
        }
        return new Vector(result);
    }

    public Vector divide(double other) {
        if (other == 0) {
            throw new ArithmeticException("Попытка деления на ноль");
        }
        if (!Double.isFinite(other)) {
            throw new ArithmeticException("Попытка деления на бесконечность");
        }
        return this.multiply(1.0f / other);
    }

    public double dot(Vector other) {
        if (this.size != other.size) {
            throw new VectorMathException("Векторы должны быть одной и той же размерности");
        }
        double result = 0;
        for (int i = 0; i < this.size; i++) {
            result += this.at(i) * other.at(i);
        }
        return result;
    }

    public double length() {
        return (double) Math.sqrt(lengthSquared());
    }

    public double lengthSquared() {
        return this.dot(this);
    }

    public Vector normalize() {
        return this.divide(this.length());
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        Vector vector = (Vector) o;
        return size == vector.size && Objects.deepEquals(values, vector.values);
    }

    public boolean approxEquals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        Vector vector = (Vector) o;
        if (size != vector.size) return false;
        for (int i = 0; i < this.size; i++) {
            if (Math.abs(this.at(i) - vector.at(i)) > EPS) return false;
        }
        return true;
    }

    @Override
    public int hashCode() {
        return Objects.hash(size, Arrays.hashCode(values));
    }
}
