package com.cgvsu.math;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class Vector4fTest {
    @Test void exposesFields() {
        Vector4f v = new Vector4f(1.5f, -2, 3, 4);
        assertEquals(1.5f, v.x);
        assertEquals(-2f, v.y);
        assertEquals(3f, v.z);
        assertEquals(4f, v.w);
        assertEquals(v.x, v.at(0));
        assertEquals(v.y, v.at(1));
        assertEquals(v.z, v.at(2));
        assertEquals(v.w, v.at(3));
        assertEquals(4, v.size);
    }

    @Test void operationsReturnVector4f() {
        Vector4f a = new Vector4f(1, 2, 3, 4);
        Vector4f b = new Vector4f(4, 5, 6, 7);
        Vector4f sum = a.add(b);
        Vector4f diff = a.subtract(b);
        Vector4f scaled = a.multiply(2);
        Vector4f divided = a.divide(2);
        assertTrue(new Vector4f(5, 7, 9, 11).approxEquals(sum));
        assertTrue(new Vector4f(-3, -3, -3, -3).approxEquals(diff));
        assertTrue(new Vector4f(2, 4, 6, 8).approxEquals(scaled));
        assertTrue(new Vector4f(0.5f, 1, 1.5f, 2).approxEquals(divided));
    }

    @Test void normalizeReturnsUnitVector4f() {
        Vector4f n = new Vector4f(0, 0, 0, 5).normalize();
        assertEquals(1f, n.length(), 1e-6f);
        assertTrue(new Vector4f(0, 0, 0, 1).approxEquals(n));
    }

    @Test void operationChainKeepsType() {
        Vector4f n = new Vector4f(0, 0, 0, 5).multiply(2).normalize();
        assertTrue(new Vector4f(0, 0, 0, 1).approxEquals(n));
    }

    @Test void computesDotAndLength() {
        assertEquals(70f, new Vector4f(1, 2, 3, 4).dot(new Vector4f(5, 6, 7, 8)));
        assertEquals(5f, new Vector4f(1, 2, 2, 4).length());
        assertEquals(0f, new Vector4f(0, 0, 0, 0).length());
    }

    @Test void rejectsWrongDimension() {
        Vector4f v = new Vector4f(1, 2, 3, 4);
        assertThrows(VectorMathException.class, () -> v.add(new Vector3f(1, 2, 3)));
        assertThrows(VectorMathException.class, () -> v.add(new Vector2f(1, 2)));
    }

    @Test void rejectsDivisionByZero() {
        Vector4f v = new Vector4f(1, 2, 3, 4);
        assertThrows(ArithmeticException.class, () -> v.divide(0));
        assertThrows(ArithmeticException.class, () -> new Vector4f(0, 0, 0, 0).normalize());
    }

    @Test void matrixMultiplyKeepsWWithoutDividing() {
        Matrix4f m = new Matrix4f(
                1, 0, 0, 5,
                0, 1, 0, 7,
                0, 0, 1, 0,
                0, 0, 1, 0);
        Vector clip = m.multiply(new Vector4f(1, 3, 2, 1));
        assertEquals(4, clip.size);
        assertTrue(new Vector(6, 10, 2, 2).approxEquals(clip));
    }

    @Test void translationKeepsWEqualOne() {
        Matrix4f t = new Matrix4f(
                1, 0, 0, 10,
                0, 1, 0, 20,
                0, 0, 1, 30,
                0, 0, 0, 1);
        Vector clip = t.multiply(new Vector4f(1, 2, 3, 1));
        assertTrue(new Vector(11, 22, 33, 1).approxEquals(clip));
    }

    @Test void zeroWDoesNotThrowOnMatrixMultiply() {
        Matrix4f singular = new Matrix4f(
                1, 0, 0, 0,
                0, 1, 0, 0,
                0, 0, 1, 0,
                0, 0, 0, 0);
        Vector clip = singular.multiply(new Vector4f(1, 2, 3, 1));
        assertEquals(0f, clip.at(3));
    }
}
