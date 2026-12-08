package com.cgvsu.math;

import javax.vecmath.Point3f;

// Это заготовка для собственной библиотеки для работы с линейной алгеброй
public class Vector3f {
    public Vector3f(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }
    public Vector3f(Point3f p) {
        this.x = p.x;
        this.y = p.y;
        this.z = p.z;
    }
    public boolean equals(Vector3f other) {
        // todo: желательно, чтобы это была глобальная константа
        final float eps = 1e-7f;
        return Math.abs(x - other.x) < eps && Math.abs(y - other.y) < eps && Math.abs(z - other.z) < eps;
    }

    public float x, y, z;

    public Vector3f subtract(Vector3f v) {
        return new Vector3f(x - v.x, y - v.y, z - v.z);
    }
    public Point3f toPoint3f() {
        return new Point3f(x,y,z);
    }
    public void add(Vector3f v) {
        x += v.x;
        y += v.y;
        z += v.z;
    }

    public Vector3f cross(Vector3f v) {
        return new Vector3f(
                y * v.z - z * v.y,
                z * v.x - x * v.z,
                x * v.y - y * v.x
        );
    }
    public float dot(Vector3f other) {
        return x * other.x + y * other.y + z * other.z;
    }
    public Vector3f normalize() {
        float vectorLen = this.length();
        if (vectorLen == 0) {
            return new Vector3f(0, 0, 0);
        }
        return new Vector3f(x / vectorLen, y / vectorLen, z / vectorLen);
    }
    public void mul(float s){
        x *= s;
        y *= s;
        z *= s;
    }
    public float getX() {
        return x;
    }

    public float getY() {
        return y;
    }

    public float getZ() {
        return z;
    }

    public float length() {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }
    @Override
    public String toString() {
        return "Vector3f [x=" + x + ", y=" + y + ", z=" + z + "]";
    }
}