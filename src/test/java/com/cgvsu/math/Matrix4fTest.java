package com.cgvsu.math;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class Matrix4fTest {
    @Test void constructsFrom16ValuesRowMajor() {
        Matrix4f m = new Matrix4f(
                1, 2, 3, 4,
                5, 6, 7, 8,
                9, 10, 11, 12,
                13, 14, 15, 16);
        assertEquals(4, m.rows);
        assertEquals(4, m.cols);
        assertEquals(1, m.at(0, 0));
        assertEquals(4, m.at(0, 3));
        assertEquals(5, m.at(1, 0));
        assertEquals(16, m.at(3, 3));
    }

    @Test void identityIsNeutral() {
        Matrix4f id = Matrix4f.identity();
        assertEquals(1, id.at(0, 0));
        assertEquals(0, id.at(0, 1));
        assertEquals(1, id.at(3, 3));
        Matrix4f m = new Matrix4f(
                2, 0, 0, 1,
                0, 3, 0, 2,
                0, 0, 4, 3,
                0, 0, 0, 1);
        assertTrue(m.approxEquals(m.multiply(id)));
        assertTrue(m.approxEquals(id.multiply(m)));
        assertTrue(new Vector3f(1, 2, 3).approxEquals(id.multiply(new Vector3f(1, 2, 3))));
    }

    @Test void multiplyReturnsMatrix4f() {
        Matrix4f scale = new Matrix4f(
                2, 0, 0, 0,
                0, 3, 0, 0,
                0, 0, 4, 0,
                0, 0, 0, 1);
        Matrix4f translation = new Matrix4f(
                1, 0, 0, 10,
                0, 1, 0, 20,
                0, 0, 1, 30,
                0, 0, 0, 1);
        Matrix4f ts = translation.multiply(scale);
        assertTrue(new Matrix4f(
                2, 0, 0, 10,
                0, 3, 0, 20,
                0, 0, 4, 30,
                0, 0, 0, 1).approxEquals(ts));
        Matrix4f st = scale.multiply(translation);
        assertTrue(new Matrix4f(
                2, 0, 0, 20,
                0, 3, 0, 60,
                0, 0, 4, 120,
                0, 0, 0, 1).approxEquals(st));
    }

    @Test void mvpChainIsAssociative() {
        Matrix4f model = new Matrix4f(
                1, 2, 3, 4,
                5, 6, 7, 8,
                9, 10, 11, 12,
                13, 14, 15, 16);
        Matrix4f view = new Matrix4f(
                16, 15, 14, 13,
                12, 11, 10, 9,
                8, 7, 6, 5,
                4, 3, 2, 1);
        Matrix4f projection = new Matrix4f(
                1, 0, 0, 10,
                0, 1, 0, 20,
                0, 0, 1, 30,
                0, 0, 0, 1);
        Matrix4f lhs = model.multiply(view).multiply(projection);
        Matrix4f rhs = model.multiply(view.multiply(projection));
        assertTrue(lhs.approxEquals(rhs));
    }

    @Test void transformsVectorAsColumn() {
        Matrix4f translation = new Matrix4f(
                1, 0, 0, 10,
                0, 1, 0, 20,
                0, 0, 1, 30,
                0, 0, 0, 1);
        assertTrue(new Vector3f(11, 22, 33).approxEquals(translation.multiply(new Vector3f(1, 2, 3))));
        Matrix4f scale = new Matrix4f(
                2, 0, 0, 0,
                0, 3, 0, 0,
                0, 0, 4, 0,
                0, 0, 0, 1);
        assertTrue(new Vector3f(2, 6, 12).approxEquals(scale.multiply(new Vector3f(1, 2, 3))));
    }

    @Test void dividesByW() {
        Matrix4f projection = new Matrix4f(
                1, 0, 0, 5,
                0, 1, 0, 7,
                0, 0, 1, 0,
                0, 0, 1, 0);
        assertTrue(new Vector3f(3, 5, 1).approxEquals(projection.multiply(new Vector3f(1, 3, 2))));
    }

    @Test void rejectsZeroW() {
        Matrix4f singular = new Matrix4f(
                1, 0, 0, 0,
                0, 1, 0, 0,
                0, 0, 1, 0,
                0, 0, 0, 0);
        assertThrows(ArithmeticException.class, () -> singular.multiply(new Vector3f(1, 2, 3)));
    }

    @Test void multipliesBaseMatrix4x4() {
        Matrix base = new Matrix(new double[][]{
                {2, 0, 0, 0},
                {0, 2, 0, 0},
                {0, 0, 2, 0},
                {0, 0, 0, 1}});
        Matrix4f result = Matrix4f.identity().multiply(base);
        assertTrue(new Matrix4f(
                2, 0, 0, 0,
                0, 2, 0, 0,
                0, 0, 2, 0,
                0, 0, 0, 1).approxEquals(result));
    }

    @Test void rejectsNon4x4Matrix() {
        Matrix4f m = Matrix4f.identity();
        Matrix small = new Matrix(new double[][]{{1, 2}, {3, 4}});
        assertThrows(MatrixMathException.class, () -> m.multiply(small));
    }
}
