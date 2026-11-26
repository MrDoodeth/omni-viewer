package com.cgvsu.math;

// Это заготовка для собственной библиотеки для работы с линейной алгеброй
public class Vector2f extends Vector {
    public final float x, y;

    public Vector2f(float x, float y) {
        super(x, y);
        this.x = x;
        this.y = y;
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
