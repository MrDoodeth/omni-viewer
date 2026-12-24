package com.cgvsu.math;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VectorTest {
    @Test void storesCoordinatesAndSize() {
        Vector v = new Vector(1, 2, 3);
        assertEquals(3, v.size);
        assertEquals(1, v.at(0));
        assertEquals(2, v.at(1));
        assertEquals(3, v.at(2));
    }

    @Test void copiesConstructorArray() {
        double[] coords = {1, 2};
        Vector v = new Vector(coords);
        coords[0] = 99;
        assertEquals(1, v.at(0));
    }

    @Test void addsComponentWise() {
        assertTrue(new Vector(5, 7, 9).approxEquals(new Vector(1, 2, 3).add(new Vector(4, 5, 6))));
    }

    @Test void subtractsComponentWise() {
        assertTrue(new Vector(-3, -3, -3).approxEquals(new Vector(1, 2, 3).subtract(new Vector(4, 5, 6))));
    }

    @Test void multipliesByScalar() {
        assertTrue(new Vector(-2, 4, -6).approxEquals(new Vector(1, -2, 3).multiply(-2)));
        assertTrue(new Vector(0, 0, 0).approxEquals(new Vector(1, -2, 3).multiply(0)));
    }

    @Test void dividesByScalar() {
        assertTrue(new Vector(1, 2, 3).approxEquals(new Vector(2, 4, 6).divide(2)));
    }

    @Test void doesNotMutateOperands() {
        Vector a = new Vector(1, 2);
        Vector b = new Vector(3, 4);
        a.add(b);
        a.multiply(5);
        assertTrue(new Vector(1, 2).approxEquals(a));
        assertTrue(new Vector(3, 4).approxEquals(b));
    }

    @Test void computesDot() {
        assertEquals(32f, new Vector(1, 2, 3).dot(new Vector(4, 5, 6)));
        assertEquals(0f, new Vector(1, 0).dot(new Vector(0, 1)));
    }

    @Test void computesLength() {
        assertEquals(5f, new Vector(3, 4).length());
        assertEquals(0f, new Vector(0, 0, 0).length());
    }

    @Test void normalizeGivesUnitLength() {
        Vector n = new Vector(3, 4).normalize();
        assertEquals(1f, n.length(), 1e-6f);
        assertTrue(new Vector(0.6f, 0.8f).approxEquals(n));
    }

    @Test void rejectsDifferentDimensions() {
        Vector a = new Vector(1, 2);
        Vector b = new Vector(1, 2, 3);
        assertThrows(VectorMathException.class, () -> a.add(b));
        assertThrows(VectorMathException.class, () -> a.dot(b));
    }

    @Test void rejectsDivisionByZero() {
        Vector v = new Vector(1, 2);
        assertThrows(ArithmeticException.class, () -> v.divide(0));
        assertThrows(ArithmeticException.class, () -> new Vector(0, 0).normalize());
    }

    @Test void equalsAndHashCode() {
        Vector a = new Vector(1, 2, 3);
        Vector b = new Vector(1, 2, 3);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, new Vector(1, 2, 4));
        assertNotEquals(a, new Vector(1, 2));
        assertNotEquals(a, null);
    }

    @Test void approxEqualsToleratesSmallError() {
        assertTrue(new Vector(1, 2).approxEquals(new Vector(1 + 5e-8f, 2)));
        assertFalse(new Vector(1, 2).approxEquals(new Vector(1.001f, 2)));
        assertFalse(new Vector(1, 2).approxEquals(new Vector(1, 2, 3)));
    }
}
