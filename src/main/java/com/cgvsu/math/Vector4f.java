package com.cgvsu.math;

public class Vector4f extends Vector {
    public final double x, y, z, w;

    public Vector4f(double x, double y, double z, double w) {
        super(x, y, z, w);
        this.x = x;
        this.y = y;
        this.z = z;
        this.w = w;
    }

    public Vector4f(Vector v) {
        if (v.size != 4) throw new VectorMathException("Ошибка при конвертации 4-вектора");
        this(v.at(0), v.at(1), v.at(2), v.at(3));
    }

    public static Vector4f zero() {
        return new Vector4f(Vector.zero(4));
    }

    @Override
    public Vector4f add(Vector other) {
        Vector v = super.add(other);
        return new Vector4f(v.at(0), v.at(1), v.at(2), v.at(3));
    }

    @Override
    public Vector4f subtract(Vector other) {
        Vector v = super.subtract(other);
        return new Vector4f(v.at(0), v.at(1), v.at(2), v.at(3));
    }

    @Override
    public Vector4f multiply(double other) {
        Vector v = super.multiply(other);
        return new Vector4f(v.at(0), v.at(1), v.at(2), v.at(3));
    }

    @Override
    public Vector4f divide(double other) {
        Vector v = super.divide(other);
        return new Vector4f(v.at(0), v.at(1), v.at(2), v.at(3));
    }

    @Override
    public Vector4f normalize() {
        Vector v = super.normalize();
        return new Vector4f(v.at(0), v.at(1), v.at(2), v.at(3));
    }
}
