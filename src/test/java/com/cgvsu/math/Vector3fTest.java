package com.cgvsu.math;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class Vector3fTest {
    @Test void exposesFields() {
        Vector3f v = new Vector3f(1.5f, -2, 3);
        assertEquals(1.5f, v.x);
        assertEquals(-2f, v.y);
        assertEquals(3f, v.z);
        assertEquals(v.x, v.at(0));
        assertEquals(v.y, v.at(1));
        assertEquals(v.z, v.at(2));
    }

    @Test void crossOfBasisVectors() {
        Vector3f x = new Vector3f(1, 0, 0);
        Vector3f y = new Vector3f(0, 1, 0);
        Vector3f z = new Vector3f(0, 0, 1);
        assertTrue(z.approxEquals(x.cross(y)));
        assertTrue(x.approxEquals(y.cross(z)));
        assertTrue(y.approxEquals(z.cross(x)));
    }

    @Test void crossKnownExample() {
        assertTrue(new Vector3f(-3, 6, -3).approxEquals(new Vector3f(1, 2, 3).cross(new Vector3f(4, 5, 6))));
    }

    @Test void crossIsAnticommutative() {
        Vector3f a = new Vector3f(1, 2, 3);
        Vector3f b = new Vector3f(-4, 5, 0.5f);
        assertTrue(a.cross(b).multiply(-1).approxEquals(b.cross(a)));
    }

    @Test void crossIsOrthogonalToBoth() {
        Vector3f a = new Vector3f(1, 2, 3);
        Vector3f b = new Vector3f(4, 5, 6);
        Vector3f c = a.cross(b);
        assertEquals(0f, c.dot(a), 1e-6f);
        assertEquals(0f, c.dot(b), 1e-6f);
    }

    @Test void crossOfParallelVectorsIsZero() {
        assertTrue(new Vector3f(0, 0, 0).approxEquals(new Vector3f(1, 2, 3).cross(new Vector3f(2, 4, 6))));
    }

    @Test void operationsReturnVector3f() {
        Vector3f a = new Vector3f(1, 2, 3);
        Vector3f b = new Vector3f(4, 5, 6);
        Vector3f sum = a.add(b);
        Vector3f diff = a.subtract(b);
        Vector3f scaled = a.multiply(2);
        Vector3f divided = a.divide(2);
        assertTrue(new Vector3f(5, 7, 9).approxEquals(sum));
        assertTrue(new Vector3f(-3, -3, -3).approxEquals(diff));
        assertTrue(new Vector3f(2, 4, 6).approxEquals(scaled));
        assertTrue(new Vector3f(0.5f, 1, 1.5f).approxEquals(divided));
    }

    @Test void normalizeReturnsUnitVector3f() {
        Vector3f n = new Vector3f(0, 0, 5).normalize();
        assertEquals(1f, n.length(), 1e-6f);
        assertTrue(new Vector3f(0, 0, 1).approxEquals(n));
    }

    @Test void crossChainKeepsType() {
        Vector3f n = new Vector3f(1, 0, 0).cross(new Vector3f(0, 2, 0)).normalize();
        assertTrue(new Vector3f(0, 0, 1).approxEquals(n));
    }

    @Test void rejectsWrongDimension() {
        Vector3f v = new Vector3f(1, 2, 3);
        assertThrows(VectorMathException.class, () -> v.add(new Vector2f(1, 2)));
    }
}
