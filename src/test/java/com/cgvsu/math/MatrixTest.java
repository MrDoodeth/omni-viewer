package com.cgvsu.math;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MatrixTest {
    @Test void storesValuesAndDimensions() {
        Matrix m = new Matrix(new double[][]{{1, 2, 3}, {4, 5, 6}});
        assertEquals(2, m.rows);
        assertEquals(3, m.cols);
        assertEquals(1, m.at(0, 0));
        assertEquals(3, m.at(0, 2));
        assertEquals(4, m.at(1, 0));
        assertEquals(6, m.at(1, 2));
    }

    @Test void copiesConstructorArray() {
        double[][] values = {{1, 2}, {3, 4}};
        Matrix m = new Matrix(values);
        values[0][0] = 99;
        assertEquals(1, m.at(0, 0));
    }

    @Test void multipliesMatrices() {
        Matrix a = new Matrix(new double[][]{{1, 2, 3}, {4, 5, 6}});
        Matrix b = new Matrix(new double[][]{{7, 8}, {9, 10}, {11, 12}});
        Matrix product = a.multiply(b);
        assertEquals(2, product.rows);
        assertEquals(2, product.cols);
        assertTrue(new Matrix(new double[][]{{58, 64}, {139, 154}}).approxEquals(product));
    }

    @Test void multiplyOrderMatters() {
        Matrix a = new Matrix(new double[][]{{1, 2, 3}, {4, 5, 6}});
        Matrix b = new Matrix(new double[][]{{7, 8}, {9, 10}, {11, 12}});
        Matrix product = b.multiply(a);
        assertEquals(3, product.rows);
        assertEquals(3, product.cols);
        assertTrue(new Matrix(new double[][]{{39, 54, 69}, {49, 68, 87}, {59, 82, 105}}).approxEquals(product));
    }

    @Test void multiplyByIdentityKeepsMatrix() {
        Matrix m = new Matrix(new double[][]{{1, 2}, {3, 4}});
        Matrix id = new Matrix(new double[][]{{1, 0}, {0, 1}});
        assertTrue(m.approxEquals(m.multiply(id)));
        assertTrue(m.approxEquals(id.multiply(m)));
    }

    @Test void rejectsIncompatibleDimensions() {
        Matrix a = new Matrix(new double[][]{{1, 2, 3}, {4, 5, 6}});
        Matrix b = new Matrix(new double[][]{{1, 2}, {3, 4}});
        assertThrows(MatrixMathException.class, () -> a.multiply(a));
        assertThrows(MatrixMathException.class, () -> a.multiply(b));
    }

    @Test void multipliesSquareByRectangular() {
        Matrix a = new Matrix(new double[][]{{1, 2, 3}, {4, 5, 6}});
        Matrix b = new Matrix(new double[][]{{1, 2}, {3, 4}});
        Matrix product = b.multiply(a);
        assertEquals(2, product.rows);
        assertEquals(3, product.cols);
        assertTrue(new Matrix(new double[][]{{9, 12, 15}, {19, 26, 33}}).approxEquals(product));
    }

    @Test void doesNotMutateOperands() {
        Matrix a = new Matrix(new double[][]{{1, 2}, {3, 4}});
        Matrix b = new Matrix(new double[][]{{5, 6}, {7, 8}});
        a.multiply(b);
        assertTrue(new Matrix(new double[][]{{1, 2}, {3, 4}}).approxEquals(a));
        assertTrue(new Matrix(new double[][]{{5, 6}, {7, 8}}).approxEquals(b));
    }

    @Test void equalsAndHashCode() {
        Matrix a = new Matrix(new double[][]{{1, 2}, {3, 4}});
        Matrix b = new Matrix(new double[][]{{1, 2}, {3, 4}});
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(new Matrix(new double[][]{{1, 2}, {3, 5}}), a);
        assertNotEquals(new Matrix(new double[][]{{1, 2, 3}}), a);
        assertNotEquals(null, a);
    }

    @Test void approxEqualsToleratesSmallError() {
        Matrix m = new Matrix(new double[][]{{1, 2}, {3, 4}});
        assertTrue(m.approxEquals(new Matrix(new double[][]{{1 + 5e-8f, 2}, {3, 4}})));
        assertFalse(m.approxEquals(new Matrix(new double[][]{{1.001f, 2}, {3, 4}})));
        assertFalse(m.approxEquals(new Matrix(new double[][]{{1, 2, 3}})));
    }
}
