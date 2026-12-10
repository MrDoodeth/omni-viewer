package com.cgvsu.math;

public class Vector2f extends Vector {
    public final float x, y;

    public Vector2f(float x, float y) {
        super(x, y);
        this.x = x;
        this.y = y;
    }

    public Vector2f(Vector v) {
        if (v.size != 2) throw new VectorMathException("Ошибка при конвертации 2-вектора");
        this(v.at(0), v.at(1));
    }

    public static Vector2f zero() {
        return new Vector2f(Vector.zero(2));
    }

    @Override
    public Vector2f add(Vector other) {
        Vector v = super.add(other);
        return new Vector2f(v.at(0), v.at(1));
    }

    @Override
    public Vector2f subtract(Vector other) {
        Vector v = super.subtract(other);
        return new Vector2f(v.at(0), v.at(1));
    }

    @Override
    public Vector2f multiply(float other) {
        Vector v = super.multiply(other);
        return new Vector2f(v.at(0), v.at(1));
    }

    @Override
    public Vector2f divide(float other) {
        Vector v = super.divide(other);
        return new Vector2f(v.at(0), v.at(1));
    }

    @Override
    public Vector2f normalize() {
        Vector v = super.normalize();
        return new Vector2f(v.at(0), v.at(1));
    }
}
