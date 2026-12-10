package com.cgvsu.math;

import java.util.Arrays;
import java.util.Objects;

import static com.cgvsu.math.Const.EPS;

public class Vector {
    public final int size;
    private final float[] values;

    public Vector(float... values) {
        this.values = values.clone();
        this.size = this.values.length;
    }

    public static Vector zero(int size) {
        float[] values = new float[size];
        Arrays.fill(values, 0);
        return new Vector(values);
    }

    public float at(int i) {
        return values[i];
    }

    public Vector add(Vector other) {
        if (this.size != other.size) {
            throw new VectorMathException("Векторы должны быть одной и того же размерности");
        }
        float[] result = new float[this.size];
        for (int i = 0; i < this.size; i++) {
            result[i] = this.at(i) + other.at(i);
        }
        return new Vector(result);
    }

    public Vector subtract(Vector other) {
        return this.add(other.multiply(-1));
    }

    public Vector multiply(float other) {
        float[] result = new float[this.size];
        for (int i = 0; i < this.size; i++) {
            result[i] = this.at(i) * other;
        }
        return new Vector(result);
    }

    public Vector divide(float other) {
        if (other == 0) {
            throw new ArithmeticException("Попытка деления на ноль");
        }
        if (!Float.isFinite(other)) {
            throw new ArithmeticException("Попытка деления на бесконечность");
        }
        return this.multiply(1.0f / other);
    }

    public float dot(Vector other) {
        if (this.size != other.size) {
            throw new VectorMathException("Векторы должны быть одной и той же размерности");
        }
        float result = 0;
        for (int i = 0; i < this.size; i++) {
            result += this.at(i) * other.at(i);
        }
        return result;
    }

    public float length() {
        return (float) Math.sqrt(lengthSquared());
    }

    public float lengthSquared() {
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
