package com.cgvsu.math;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class Vector2fTest {
    @Test void exposesFields() {
        Vector2f v = new Vector2f(1.5f, -2);
        assertEquals(1.5f, v.x);
        assertEquals(-2f, v.y);
        assertEquals(v.x, v.at(0));
        assertEquals(v.y, v.at(1));
    }

    @Test void operationsReturnVector2f() {
        Vector2f a = new Vector2f(1, 2);
        Vector2f b = new Vector2f(3, 4);
        Vector2f sum = a.add(b);
        Vector2f diff = a.subtract(b);
        Vector2f scaled = a.multiply(2);
        Vector2f divided = a.divide(2);
        assertTrue(new Vector2f(4, 6).approxEquals(sum));
        assertTrue(new Vector2f(-2, -2).approxEquals(diff));
        assertTrue(new Vector2f(2, 4).approxEquals(scaled));
        assertTrue(new Vector2f(0.5f, 1).approxEquals(divided));
    }

    @Test void normalizeReturnsUnitVector2f() {
        Vector2f n = new Vector2f(3, 4).normalize();
        assertEquals(1f, n.length(), 1e-6f);
        assertTrue(new Vector2f(0.6f, 0.8f).approxEquals(n));
    }

    @Test void inheritsDotAndLength() {
        assertEquals(11f, new Vector2f(1, 2).dot(new Vector2f(3, 4)));
        assertEquals(5f, new Vector2f(3, 4).length());
    }

    @Test void rejectsWrongDimension() {
        Vector2f v = new Vector2f(1, 2);
        assertThrows(VectorMathException.class, () -> v.add(new Vector3f(1, 2, 3)));
    }
}
