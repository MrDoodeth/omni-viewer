package com.cgvsu.math;

public class Vector3f extends Vector {
    public final double x, y, z;

    public Vector3f(double x, double y, double z) {
        super(x, y, z);
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public Vector3f(Vector v) {
        if (v.size != 3) throw new VectorMathException("Ошибка при конвертации 3-вектора");
        this(v.at(0), v.at(1), v.at(2));
    }

    public static Vector3f zero() {
        return new Vector3f(Vector.zero(3));
    }

    public Vector3f cross(Vector3f other) {
        return new Vector3f(
                this.at(1) * other.at(2) - this.at(2) * other.at(1),
                this.at(2) * other.at(0) - this.at(0) * other.at(2),
                this.at(0) * other.at(1) - this.at(1) * other.at(0)
        );
    }

    @Override
    public Vector3f add(Vector other) {
        Vector v = super.add(other);
        return new Vector3f(v.at(0), v.at(1), v.at(2));
    }

    @Override
    public Vector3f subtract(Vector other) {
        Vector v = super.subtract(other);
        return new Vector3f(v.at(0), v.at(1), v.at(2));
    }

    @Override
    public Vector3f multiply(double other) {
        Vector v = super.multiply(other);
        return new Vector3f(v.at(0), v.at(1), v.at(2));
    }

    @Override
    public Vector3f divide(double other) {
        Vector v = super.divide(other);
        return new Vector3f(v.at(0), v.at(1), v.at(2));
    }

    @Override
    public Vector3f normalize() {
        Vector v = super.normalize();
        return new Vector3f(v.at(0), v.at(1), v.at(2));
    }
}
